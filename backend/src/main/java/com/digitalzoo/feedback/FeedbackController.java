package com.digitalzoo.feedback;
import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.notification.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/feedback")
public class FeedbackController {
 public record Create(String bookingId,@NotNull @Pattern(regexp="GENERAL|ANIMAL_CARE|STAFF|FACILITIES|TICKETING|SAFETY|OTHER") String category,@Min(1) @Max(5) int rating,@NotBlank @Size(max=10000) String comments){}
 public record Response(@NotNull @Pattern(regexp="OPEN|IN_REVIEW|RESOLVED") String moderationStatus,@NotBlank @Size(max=10000) String responseText,@NotNull @Min(0) Long version){}
 private final JdbcTemplate sql;private final AuditService audit;private final NotificationService notifications;
 public FeedbackController(JdbcTemplate sql,AuditService audit,NotificationService notifications){this.sql=sql;this.audit=audit;this.notifications=notifications;}
 private boolean manager(CurrentUser actor){return actor.roles().contains("ADMIN")&&actor.has("feedback.manage");}
 private static final String COLUMNS="SELECT f.id,f.visitor_id AS visitorId,u.display_name AS visitorName,f.booking_id AS bookingId,f.category,f.rating,f.comments,f.submitted_at AS submittedAt,f.moderation_status AS moderationStatus,f.response_text AS responseText,f.responded_at AS respondedAt,f.version";
 @PostMapping @PreAuthorize("hasRole('VISITOR')") @Transactional @ResponseStatus(org.springframework.http.HttpStatus.CREATED) public Map<String,Object> create(@Valid @RequestBody Create body,@AuthenticationPrincipal CurrentUser actor){if(body.bookingId()!=null&&sql.queryForObject("SELECT COUNT(*) FROM ticket_bookings WHERE id=? AND visitor_id=?",Integer.class,body.bookingId(),actor.id())!=1)throw ResourceAccess.denied();String id=UUID.randomUUID().toString();sql.update("INSERT INTO visitor_feedback(id,visitor_id,booking_id,category,rating,comments,submitted_at) VALUES(?,?,?,?,?,?,UTC_TIMESTAMP(6))",id,actor.id(),body.bookingId(),body.category(),body.rating(),body.comments());audit.record(actor.id(),"FEEDBACK_SUBMITTED","FEEDBACK","FEEDBACK",id);return get(id,actor);}
 @GetMapping public SqlPage list(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String category,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="") String search){if(search.length()>120||category.length()>32||status.length()>24)throw new ApiException(400,"INVALID_FILTER","Invalid feedback filter");return SqlPage.query(sql,COLUMNS," FROM visitor_feedback f JOIN users u ON u.id=f.visitor_id WHERE (?=TRUE OR f.visitor_id=?) AND (?='' OR f.category=?) AND (?='' OR f.moderation_status=?) AND f.comments LIKE ?","f.submitted_at DESC,f.id",page,size,manager(actor),actor.id(),category,category,status,status,"%"+search+"%");}
 @GetMapping("/{id}") public Map<String,Object> get(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor){var row=sql.query(COLUMNS+" FROM visitor_feedback f JOIN users u ON u.id=f.visitor_id WHERE f.id=?",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Feedback"));if(!actor.id().equals(row.get("visitorId"))&&!manager(actor))throw ResourceAccess.denied();return row;}
 @PutMapping("/{id}/response") @PreAuthorize("hasRole('ADMIN') and hasAuthority('feedback.manage')") @Transactional public Map<String,Object> respond(@PathVariable String id,@Valid @RequestBody Response body,@AuthenticationPrincipal CurrentUser actor){var row=sql.queryForList("SELECT visitor_id,version FROM visitor_feedback WHERE id=? FOR UPDATE",id).stream().findFirst().orElseThrow(()->ApiException.notFound("Feedback"));if(((Number)row.get("version")).longValue()!=body.version())throw ApiException.conflict("Feedback changed; reload before responding");sql.update("UPDATE visitor_feedback SET moderation_status=?,response_text=?,responded_by=?,responded_at=UTC_TIMESTAMP(6),version=version+1 WHERE id=?",body.moderationStatus(),body.responseText(),actor.id(),id);notifications.targeted("feedback:"+id+":"+(body.version()+1),"Feedback response recorded","The zoo team has responded to your feedback. Open feedback history to read the response.","GENERAL",null,List.of(row.get("visitor_id").toString()));audit.record(actor.id(),"FEEDBACK_RESPONDED","FEEDBACK","FEEDBACK",id);return get(id,actor);}
}
