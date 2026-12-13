package com.digitalzoo.health;
import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.audit.AuditService;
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
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController @RequestMapping("/api/v1/health")
public class ClinicalAttachmentController {
 private final JdbcTemplate sql;private final HealthService service;private final ResourceAccess access;private final AuditService audit;private final Path root;
 public ClinicalAttachmentController(JdbcTemplate sql,HealthService service,ResourceAccess access,AuditService audit,@Value("${app.upload-directory:../.runtime/uploads}") String directory){this.sql=sql;this.service=service;this.access=access;this.audit=audit;root=Path.of(directory).toAbsolutePath().normalize();}
 private String animal(String record) { return sql.queryForList("SELECT animal_id FROM animal_health_records WHERE id=?",String.class,record).stream().findFirst().orElseThrow(()->ApiException.notFound("Health record")); }
 @GetMapping("/records/{id}/attachments") @PreAuthorize("hasAuthority('health.read')") public List<Map<String,Object>> list(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) { access.animal(actor,animal(id),"health.read");return sql.query("SELECT f.id,f.alt_text AS description,f.created_at AS createdAt FROM uploaded_files f JOIN health_record_attachments a ON a.file_id=f.id WHERE a.health_record_id=? AND f.active=TRUE ORDER BY f.created_at LIMIT 100",SqlPage.row(),id); }
 @PostMapping(value="/records/{id}/attachments",consumes=MediaType.MULTIPART_FORM_DATA_VALUE) @PreAuthorize("hasAuthority('health.write')") @Transactional @ResponseStatus(HttpStatus.CREATED)
 public Map<String,Object> upload(@PathVariable String id,@RequestPart MultipartFile file,@RequestParam String description,@AuthenticationPrincipal CurrentUser actor) throws Exception {
  String animal=animal(id);service.clinician(actor,animal);service.activeAnimal(animal);if(description.isBlank()||description.length()>500||file.isEmpty()||file.getSize()>5*1024*1024) throw new ApiException(400,"INVALID_ATTACHMENT","Provide an image under 5 MB and a description up to 500 characters");
  byte[] source=file.getBytes();boolean png=source.length>8&&source[0]==(byte)0x89&&source[1]=='P'&&source[2]=='N'&&source[3]=='G',jpeg=source.length>3&&source[0]==(byte)0xff&&source[1]==(byte)0xd8&&source[2]==(byte)0xff;if(!png&&!jpeg) throw new ApiException(400,"INVALID_ATTACHMENT","Only JPEG/PNG clinical scans and photographs are supported");
  java.awt.image.BufferedImage image;try(var input=ImageIO.createImageInputStream(new ByteArrayInputStream(source))) { var readers=ImageIO.getImageReaders(input);if(!readers.hasNext()) throw new ApiException(400,"INVALID_IMAGE","Cannot decode image");var reader=readers.next();try {reader.setInput(input,true,true);if((long)reader.getWidth(0)*reader.getHeight(0)>20000000) throw new ApiException(400,"INVALID_IMAGE","Choose an image below 20 megapixels");image=reader.read(0);}finally{reader.dispose();} }
  var bytes=new ByteArrayOutputStream();ImageIO.write(image,"png",bytes);byte[] safe=bytes.toByteArray();if(safe.length>10*1024*1024) throw new ApiException(400,"INVALID_IMAGE","Decoded image is too large");
  String key=UUID.randomUUID().toString();Files.createDirectories(root);Path target=root.resolve(key+".png");Files.write(target,safe,StandardOpenOption.CREATE_NEW);TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization(){@Override public void afterCompletion(int status){if(status!=STATUS_COMMITTED)try{Files.deleteIfExists(target);}catch(IOException ignored){}}});
  sql.update("INSERT INTO uploaded_files(id,animal_id,kind,storage_name,original_name,content_type,byte_size,checksum,alt_text,uploaded_by,created_at) VALUES(?,?,'MEDICAL',?,?,'image/png',?,?,?,?,UTC_TIMESTAMP(6))",key,animal,key+".png","clinical-scan.png",safe.length,java.security.MessageDigest.getInstance("SHA-256").digest(safe),description,actor.id());sql.update("INSERT INTO health_record_attachments(health_record_id,file_id) VALUES(?,?)",id,key);audit.record(actor.id(),"CLINICAL_ATTACHMENT_ADDED","HEALTH","FILE",key);return Map.of("id",key);
 }
 @GetMapping("/files/{id}") @PreAuthorize("hasAuthority('health.read')") public ResponseEntity<byte[]> download(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) throws IOException {
  var file=sql.queryForList("SELECT animal_id,storage_name FROM uploaded_files WHERE id=? AND kind='MEDICAL' AND active=TRUE",id).stream().findFirst().orElseThrow(()->ApiException.notFound("Clinical attachment"));access.animal(actor,file.get("animal_id").toString(),"health.read");Path path=root.resolve(file.get("storage_name").toString()).normalize();if(!path.startsWith(root)||!Files.isRegularFile(path)) throw ApiException.notFound("Clinical attachment");
  return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=clinical-scan.png").cacheControl(CacheControl.noStore()).body(Files.readAllBytes(path));
 }
}
