package com.digitalzoo.discovery;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.*;
import com.digitalzoo.document.DocumentDelivery;
import com.digitalzoo.security.*;
import jakarta.validation.constraints.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/api/v1")
public class AnimalVideoController {
    private static final long MAX_BYTES=25L*1024*1024;
    private final JdbcTemplate sql;private final ResourceAccess access;private final DocumentDelivery documents;private final AuditService audit;private final Path root;
    public AnimalVideoController(JdbcTemplate sql,ResourceAccess access,DocumentDelivery documents,AuditService audit,@Value("${app.upload-directory:../.runtime/uploads}") String directory) {
        this.sql=sql;this.access=access;this.documents=documents;this.audit=audit;root=Path.of(directory).toAbsolutePath().normalize();
    }
    private void activeAnimal(String id) {
        if(sql.queryForObject("SELECT COUNT(*) FROM animals WHERE id=? AND lifecycle_status='ACTIVE'",Integer.class,id)!=1) throw ApiException.notFound("Animal");
    }
    @GetMapping("/animals/{id}/videos") public List<Map<String,Object>> videos(@PathVariable String id) {
        activeAnimal(id);
        return sql.query("SELECT id,title,content_type AS contentType,byte_size AS byteSize,created_at AS createdAt FROM animal_videos WHERE animal_id=? AND active=TRUE ORDER BY created_at,id LIMIT 100",SqlPage.row(),id);
    }
    private String container(MultipartFile file) throws IOException {
        byte[] header;
        try(var input=file.getInputStream()) { header=input.readNBytes(4096); }
        if(header.length>=12&&new String(header,4,4,StandardCharsets.US_ASCII).equals("ftyp")) return "video/mp4";
        if(header.length>=12&&(header[0]&255)==0x1a&&(header[1]&255)==0x45&&(header[2]&255)==0xdf&&(header[3]&255)==0xa3&&new String(header,StandardCharsets.ISO_8859_1).contains("webm")) return "video/webm";
        throw new ApiException(400,"INVALID_VIDEO","Choose an MP4 or WebM video under 25 MB");
    }
    @PostMapping(value="/animals/{id}/videos",consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize("hasAuthority('animal.write')") @Transactional @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> upload(@PathVariable String id,@RequestPart MultipartFile file,@RequestParam @NotBlank @Size(max=180) String title,@AuthenticationPrincipal CurrentUser actor) throws IOException,NoSuchAlgorithmException {
        access.animal(actor,id,"animal.write");
        var state=sql.queryForList("SELECT lifecycle_status FROM animals WHERE id=? FOR UPDATE",String.class,id);
        if(state.isEmpty()||!state.getFirst().equals("ACTIVE")) throw ApiException.notFound("Active animal");
        if(file.isEmpty()||file.getSize()>MAX_BYTES) throw new ApiException(400,"INVALID_VIDEO","Choose an MP4 or WebM video under 25 MB");
        if(title.isBlank()||title.length()>180) throw new ApiException(400,"INVALID_TITLE","Provide a video title of at most 180 characters");
        String contentType=container(file),idValue=UUID.randomUUID().toString();
        String storage=idValue+(contentType.equals("video/mp4")?".mp4":".webm");
        Files.createDirectories(root);Path target=root.resolve(storage).normalize();
        if(!target.startsWith(root)) throw new IllegalStateException("Invalid video storage path");
        var digest=MessageDigest.getInstance("SHA-256");long size=0;
        try(var input=new DigestInputStream(file.getInputStream(),digest);var output=Files.newOutputStream(target,StandardOpenOption.CREATE_NEW)) {
            byte[] buffer=new byte[8192];int read;
            while((read=input.read(buffer))!=-1) {
                size+=read;if(size>MAX_BYTES) throw new ApiException(400,"INVALID_VIDEO","Choose a video under 25 MB");output.write(buffer,0,read);
            }
        } catch(IOException|RuntimeException failure) { Files.deleteIfExists(target);throw failure; }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override public void afterCompletion(int status) { if(status!=STATUS_COMMITTED) try { Files.deleteIfExists(target); } catch(IOException ignored) { } }
        });
        sql.update("INSERT INTO animal_videos(id,animal_id,title,storage_name,content_type,byte_size,checksum,uploaded_by,created_at) VALUES(?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",idValue,id,title.strip(),storage,contentType,size,digest.digest(),actor.id());
        documents.enqueue(idValue,"MEDIA",Map.of("animalId",id,"lifecycle","PUBLISHED","altText",Map.of("en",title.strip())),null);
        audit.record(actor.id(),"ANIMAL_VIDEO_UPLOADED","ANIMAL","VIDEO",idValue);
        return Map.of("id",idValue,"title",title.strip(),"contentType",contentType,"byteSize",size);
    }
    @GetMapping("/videos/{id}/stream") public ResponseEntity<Resource> stream(@PathVariable String id) throws IOException {
        var row=sql.queryForList("SELECT v.storage_name,v.content_type,v.byte_size FROM animal_videos v JOIN animals a ON a.id=v.animal_id WHERE v.id=? AND v.active=TRUE AND a.lifecycle_status='ACTIVE'",id).stream().findFirst().orElseThrow(()->ApiException.notFound("Video"));
        Path path=root.resolve((String)row.get("storage_name")).normalize();
        if(!path.startsWith(root)||!Files.isRegularFile(path)) throw ApiException.notFound("Video");
        return ResponseEntity.ok().contentType(MediaType.parseMediaType((String)row.get("content_type")))
            .header("X-Content-Type-Options","nosniff").cacheControl(CacheControl.noCache())
            .contentLength(Files.size(path)).body(new FileSystemResource(path));
    }
    @DeleteMapping("/animals/{animal}/videos/{id}") @PreAuthorize("hasAuthority('animal.write')") @Transactional @ResponseStatus(HttpStatus.NO_CONTENT)
    public void archive(@PathVariable String animal,@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) {
        access.animal(actor,animal,"animal.write");
        sql.queryForList("SELECT id FROM animals WHERE id=? FOR UPDATE",String.class,animal);
        if(sql.update("UPDATE animal_videos SET active=FALSE WHERE id=? AND animal_id=? AND active=TRUE",id,animal)!=1) throw ApiException.notFound("Video");
        documents.enqueue(id,"MEDIA",Map.of("animalId",animal,"lifecycle","ARCHIVED"),null);
        audit.record(actor.id(),"ANIMAL_VIDEO_ARCHIVED","ANIMAL","VIDEO",id);
    }
}
