package com.digitalzoo.animal;

import com.digitalzoo.common.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.document.DocumentDelivery;
import com.digitalzoo.security.*;
import jakarta.validation.constraints.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.imageio.ImageIO;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/api/v1") @Validated
public class AnimalMediaController {
    private final JdbcTemplate sql;private final ResourceAccess access;private final DocumentDelivery documents;private final AuditService audit;private final Path root;private final AuthSettings settings;
    public AnimalMediaController(JdbcTemplate sql,ResourceAccess access,DocumentDelivery documents,AuditService audit,AuthSettings settings,@Value("${app.upload-directory:../.runtime/uploads}") String directory) { this.sql=sql;this.access=access;this.documents=documents;this.audit=audit;this.settings=settings;root=Path.of(directory).toAbsolutePath().normalize(); }
    @GetMapping("/animals/{id}/qr") public ResponseEntity<byte[]> qr(@PathVariable String id) {
        requireActive(id);return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(QrCodes.png(settings.frontendUrl()+"/animals/"+id));
    }
    private void requireActive(String id) { if(sql.queryForObject("SELECT COUNT(*) FROM animals WHERE id=? AND lifecycle_status='ACTIVE'",Integer.class,id)!=1) throw ApiException.notFound("Animal"); }
    @GetMapping("/animals/{id}/images") public List<Map<String,Object>> images(@PathVariable String id) {
        requireActive(id);
        var images=sql.query("SELECT id,alt_text AS altText,created_at AS createdAt FROM uploaded_files WHERE animal_id=? AND kind='IMAGE' AND active=TRUE ORDER BY created_at,id LIMIT 100",SqlPage.row(),id);
        if(images.isEmpty()) {
            String asset=sql.queryForObject("SELECT reference_asset FROM animals WHERE id=?",String.class,id);
            if(asset!=null) {
                var image=new LinkedHashMap<>(com.digitalzoo.discovery.ReferenceAssets.image(asset));image.put("reference",true);images.add(image);
            }
        }
        return images;
    }
    @PostMapping(value="/animals/{id}/images",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasAuthority('animal.write')") @Transactional @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> upload(@PathVariable String id,@RequestPart MultipartFile file,@RequestParam @NotBlank @Size(max=500) String altText,@AuthenticationPrincipal CurrentUser actor) throws IOException {
        access.animal(actor,id,"animal.write");sql.queryForList("SELECT id FROM animals WHERE id=? AND lifecycle_status='ACTIVE' FOR UPDATE",String.class,id).stream().findFirst().orElseThrow(()->ApiException.notFound("Animal"));
        if(file.isEmpty()||file.getSize()>5*1024*1024) throw new ApiException(400,"INVALID_UPLOAD","Choose a PNG or JPEG under 5 MB");
        byte[] source=file.getBytes();boolean png=source.length>8&&source[0]==(byte)0x89&&source[1]=='P'&&source[2]=='N'&&source[3]=='G';boolean jpeg=source.length>3&&source[0]==(byte)0xff&&source[1]==(byte)0xd8&&source[2]==(byte)0xff;
        if(!png&&!jpeg) throw new ApiException(400,"INVALID_UPLOAD","Only real PNG and JPEG images are accepted");
        BufferedImage image;
        try(var stream=ImageIO.createImageInputStream(new ByteArrayInputStream(source))) {
            var readers=ImageIO.getImageReaders(stream);if(!readers.hasNext()) throw new ApiException(400,"INVALID_IMAGE","The image cannot be decoded");var reader=readers.next();
            try { reader.setInput(stream,true,true);int width=reader.getWidth(0),height=reader.getHeight(0);if(width<1||height<1||(long)width*height>20000000) throw new ApiException(400,"INVALID_IMAGE","Choose an image below 20 megapixels");image=reader.read(0); } finally { reader.dispose(); }
        }
        var bytes=new ByteArrayOutputStream();ImageIO.write(image,"png",bytes);byte[] safe=bytes.toByteArray();if(safe.length>10*1024*1024) throw new ApiException(400,"INVALID_IMAGE","Decoded image is too large");
        String key=UUID.randomUUID().toString();Files.createDirectories(root);Path target=root.resolve(key+".png").normalize();if(!target.startsWith(root)) throw new IllegalStateException("Invalid storage path");Files.write(target,safe,StandardOpenOption.CREATE_NEW);
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCompletion(int status){if(status!=STATUS_COMMITTED) try { Files.deleteIfExists(target); } catch(IOException ignored) { } }});
        sql.update("INSERT INTO uploaded_files(id,animal_id,kind,storage_name,original_name,content_type,byte_size,checksum,alt_text,uploaded_by,created_at) VALUES(?,?,'IMAGE',?,?,'image/png',?,?,?,?,UTC_TIMESTAMP(6))",key,id,key+".png","animal-image.png",safe.length,digest(safe),altText,actor.id());
        documents.enqueue(key,"MEDIA",Map.of("animalId",id,"lifecycle","PUBLISHED","altText",Map.of("en",altText)),null);audit.record(actor.id(),"ANIMAL_IMAGE_UPLOADED","ANIMAL","IMAGE",key);return Map.of("id",key,"altText",altText);
    }
    private byte[] digest(byte[] value) { try { return java.security.MessageDigest.getInstance("SHA-256").digest(value); } catch(java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); } }
    @GetMapping("/files/{id}") public ResponseEntity<byte[]> image(@PathVariable String id) throws IOException {
        var row=sql.queryForList("SELECT f.storage_name,f.content_type FROM uploaded_files f JOIN animals a ON a.id=f.animal_id WHERE f.id=? AND f.kind='IMAGE' AND f.active=TRUE AND a.lifecycle_status='ACTIVE'",id).stream().findFirst().orElseThrow(()->ApiException.notFound("Image"));
        Path path=root.resolve(row.get("storage_name").toString()).normalize();if(!path.startsWith(root)||!Files.isRegularFile(path)) throw ApiException.notFound("Image");
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).header("X-Content-Type-Options","nosniff").cacheControl(CacheControl.noCache()).body(Files.readAllBytes(path));
    }
    @DeleteMapping("/animals/{animal}/images/{id}") @PreAuthorize("hasAuthority('animal.write')") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable String animal,@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) {
        access.animal(actor,animal,"animal.write");sql.queryForList("SELECT id FROM animals WHERE id=? FOR UPDATE",String.class,animal);
        if(sql.update("UPDATE uploaded_files SET active=FALSE WHERE id=? AND animal_id=? AND kind='IMAGE' AND active=TRUE",id,animal)!=1) throw ApiException.notFound("Image");
        documents.enqueue(id,"MEDIA",Map.of("animalId",animal,"lifecycle","ARCHIVED"),null);audit.record(actor.id(),"ANIMAL_IMAGE_ARCHIVED","ANIMAL","IMAGE",id);
    }
}
