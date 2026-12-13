package com.digitalzoo.staff;
import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.audit.AuditService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/staff")
public class CertificationController {
 public record Save(@NotBlank @Size(max=160) String title,@NotBlank @Size(max=160) String issuer,@NotNull @PastOrPresent LocalDate issuedOn,LocalDate expiresOn,Long version){}
 private final JdbcTemplate sql;private final ResourceAccess access;private final AuditService audit;
 public CertificationController(JdbcTemplate sql,ResourceAccess access,AuditService audit){this.sql=sql;this.access=access;this.audit=audit;}
 private void view(String staff,CurrentUser actor){String owner=sql.queryForList("SELECT user_id FROM staff_profiles WHERE id=?",String.class,staff).stream().findFirst().orElseThrow(()->ApiException.notFound("Staff profile"));if(!owner.equals(actor.id())&&!(access.administrator(actor)&&actor.has("staff.manage")))throw ResourceAccess.denied();}
 @GetMapping("/{id}/certifications") public SqlPage list(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){view(id,actor);return SqlPage.query(sql,"SELECT id,staff_id AS staffId,title,issuer,issued_on AS issuedOn,expires_on AS expiresOn,version"," FROM staff_certifications WHERE staff_id=?","issued_on DESC,id",page,size,id);}
 @PostMapping("/{staff}/certifications") @PreAuthorize("hasRole('ADMIN') and hasAuthority('staff.manage')") @Transactional @ResponseStatus(org.springframework.http.HttpStatus.CREATED) public Map<String,Object> create(@PathVariable String staff,@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor){view(staff,actor);if(body.expiresOn()!=null&&body.expiresOn().isBefore(body.issuedOn()))throw new ApiException(400,"INVALID_DATES","Certification expiry must follow issue date");String id=UUID.randomUUID().toString();sql.update("INSERT INTO staff_certifications(id,staff_id,title,issuer,issued_on,expires_on,created_at,updated_at) VALUES(?,?,?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",id,staff,body.title(),body.issuer(),body.issuedOn(),body.expiresOn());audit.record(actor.id(),"STAFF_CERTIFICATION_ADDED","STAFF","CERTIFICATION",id);return Map.of("id",id);}
 @PutMapping("/certifications/{id}") @PreAuthorize("hasRole('ADMIN') and hasAuthority('staff.manage')") @Transactional public void update(@PathVariable String id,@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor){if(body.expiresOn()!=null&&body.expiresOn().isBefore(body.issuedOn()))throw new ApiException(400,"INVALID_DATES","Certification expiry must follow issue date");if(body.version()==null||sql.update("UPDATE staff_certifications SET title=?,issuer=?,issued_on=?,expires_on=?,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND version=?",body.title(),body.issuer(),body.issuedOn(),body.expiresOn(),id,body.version())!=1)throw ApiException.conflict("Certification changed; reload before saving");audit.record(actor.id(),"STAFF_CERTIFICATION_UPDATED","STAFF","CERTIFICATION",id);}
}
