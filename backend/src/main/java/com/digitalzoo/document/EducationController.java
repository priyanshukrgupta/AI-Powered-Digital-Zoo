package com.digitalzoo.document;

import com.digitalzoo.common.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class EducationController {
    public record Language(@NotBlank @Size(max=160) String title,@NotBlank @Size(max=20000) String description,@NotNull @Size(max=30) List<@NotBlank @Size(max=1000) String> funFacts) { }
    public record Save(@NotNull @Size(min=1,max=3) Map<@Pattern(regexp="en|hi|kn") String,@Valid Language> languages,@Size(max=2000) String sourceNotes,@NotNull @Min(0) Long sourceRevision) { }
    public record Replacement(@NotBlank String replacementId,@NotBlank @Size(max=1000) String note){}
    private final JdbcTemplate sql;private final MongoTemplate mongo;private final ResourceAccess access;private final DocumentDelivery delivery;private final AuditService audit;
    public EducationController(JdbcTemplate sql,MongoTemplate mongo,ResourceAccess access,DocumentDelivery delivery,AuditService audit) { this.sql=sql;this.mongo=mongo;this.access=access;this.delivery=delivery;this.audit=audit; }
    @GetMapping("/animals/{id}/education") public Map<String,Object> get(@PathVariable String id) {
        if(sql.queryForObject("SELECT COUNT(*) FROM animals WHERE id=? AND lifecycle_status='ACTIVE'",Integer.class,id)!=1) throw ApiException.notFound("Animal");
        var content=mongo.getCollection("animal_educational_content").find(new Document("_id",id).append("lifecycle","PUBLISHED")).first();
        return content==null?Map.of("available",false):Map.of("available",true,"content",content);
    }
    @GetMapping("/animals/{id}/education/status") @PreAuthorize("hasAuthority('educational.write')")
    public Map<String,Object> status(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) { access.animal(actor,id,"educational.write");return delivery.state(id,"EDUCATION"); }
    @PutMapping("/animals/{id}/education") @PreAuthorize("hasAuthority('educational.write')") @Transactional @ResponseStatus(org.springframework.http.HttpStatus.ACCEPTED)
    public Map<String,Object> save(@PathVariable String id,@Valid @RequestBody Save body,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal CurrentUser actor) {
        access.animal(actor,id,"educational.write");var animal=sql.queryForList("SELECT lifecycle_status FROM animals WHERE id=? FOR UPDATE",String.class,id).stream().findFirst().orElseThrow(()->ApiException.notFound("Animal"));
        if(!animal.equals("ACTIVE")) throw ApiException.conflict("Archived animals cannot publish content");if(!body.languages().containsKey("en")) throw new ApiException(400,"ENGLISH_REQUIRED","Provide the English fallback before publishing");
        var payload=new LinkedHashMap<String,Object>();payload.put("animalId",id);payload.put("lifecycle","PUBLISHED");payload.put("languages",body.languages());payload.put("educationalSections",List.of());payload.put("sourceNotes",body.sourceNotes()==null?"":body.sourceNotes());
        long revision=delivery.enqueueRequest(id,"EDUCATION",payload,body.sourceRevision(),key);audit.record(actor.id(),"EDUCATION_QUEUED","ANIMAL","ANIMAL",id);return Map.of("sourceRevision",revision,"status","PENDING");
    }
    @GetMapping("/admin/document-jobs") @PreAuthorize("hasRole('ADMIN') and hasAuthority('document.sync.retry')")
    public SqlPage jobs(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return SqlPage.query(sql,"SELECT e.id,e.aggregate_id AS aggregateId,e.document_type AS documentType,e.source_revision AS sourceRevision,CASE WHEN e.superseded_by IS NOT NULL THEN 'SUPERSEDED' ELSE e.status END AS status,e.attempts,e.next_attempt_at AS nextAttemptAt,e.last_error_code AS lastErrorCode,e.superseded_by AS supersededBy,(SELECT n.id FROM outbox_events n WHERE n.aggregate_id=e.aggregate_id AND n.document_type=e.document_type AND n.source_revision>e.source_revision AND n.status='PENDING' AND n.superseded_by IS NULL ORDER BY n.source_revision LIMIT 1) AS replacementJobId"," FROM outbox_events e","e.created_at DESC,e.id",page,size); }
    @PostMapping("/admin/document-jobs/{id}/retry") @PreAuthorize("hasRole('ADMIN') and hasAuthority('document.sync.retry')") @Transactional
    public Map<String,Object> retry(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) {
        int count=sql.update("UPDATE outbox_events SET status='PENDING',attempts=0,next_attempt_at=UTC_TIMESTAMP(6),last_error_code=NULL WHERE id=? AND status='FAILED' AND superseded_by IS NULL",id);
        if(count!=1) throw ApiException.conflict("Only unresolved failed jobs can be retried");sql.update("UPDATE document_sync_states s JOIN outbox_events e ON e.aggregate_id=s.aggregate_id AND e.document_type=s.document_type SET s.status='PENDING' WHERE e.id=? AND s.source_revision=e.source_revision",id);audit.record(actor.id(),"DOCUMENT_RETRY","DOCUMENT","OUTBOX",id);return Map.of("status","PENDING");
    }
    @PostMapping("/admin/document-jobs/{id}/supersede") @PreAuthorize("hasRole('ADMIN') and hasAuthority('document.sync.retry')") @Transactional
    public Map<String,Object> supersede(@PathVariable String id,@Valid @RequestBody Replacement body,@AuthenticationPrincipal CurrentUser actor){
        var old=sql.queryForList("SELECT aggregate_id,document_type,source_revision,status,superseded_by FROM outbox_events WHERE id=? FOR UPDATE",id).stream().findFirst().orElseThrow(()->ApiException.notFound("Failed document job"));
        var replacement=sql.queryForList("SELECT aggregate_id,document_type,source_revision,status,superseded_by FROM outbox_events WHERE id=? FOR UPDATE",body.replacementId()).stream().findFirst().orElseThrow(()->ApiException.notFound("Validated replacement job"));
        if(!old.get("status").equals("FAILED")||old.get("superseded_by")!=null||!replacement.get("status").equals("PENDING")||replacement.get("superseded_by")!=null||!old.get("aggregate_id").equals(replacement.get("aggregate_id"))||!old.get("document_type").equals(replacement.get("document_type"))||((Number)replacement.get("source_revision")).longValue()<=((Number)old.get("source_revision")).longValue())throw ApiException.conflict("Choose an unresolved failed job and a newer queued revision of the same document");
        sql.update("UPDATE outbox_events SET superseded_by=?,superseded_at=UTC_TIMESTAMP(6),supersede_note=?,superseded_by_actor=?,last_error_code='SUPERSEDED' WHERE id=?",body.replacementId(),body.note(),actor.id(),id);audit.record(actor.id(),"DOCUMENT_SUPERSEDED","DOCUMENT","OUTBOX",id);return Map.of("status","SUPERSEDED","replacementId",body.replacementId());
    }
}
