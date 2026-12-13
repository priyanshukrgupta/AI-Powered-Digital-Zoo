package com.digitalzoo.feeding;
import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.audit.AuditService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/feeding")
public class FeedingController {
    public record Schedule(@NotBlank String animalId,@NotBlank String assignedStaffId,@NotBlank String foodItemId,@NotNull @DecimalMin(value="0",inclusive=false) @Digits(integer=15,fraction=3) BigDecimal quantity,@NotNull LocalTime localTime,@NotNull @Pattern(regexp="DAILY|WEEKLY") String recurrence,@NotNull LocalDate startsOn,LocalDate endsOn,@NotBlank @Size(max=64) String timezone,@NotNull @Size(max=7) Set<@Min(1) @Max(7) Integer> weekdays) { }
    public record Completion(@NotNull @DecimalMin("0") @Digits(integer=15,fraction=3) BigDecimal actualQuantity,@NotBlank @Size(max=10000) String observation) { }
    private final JdbcTemplate sql;private final FeedingService service;private final ResourceAccess access;private final AuditService audit;
    public FeedingController(JdbcTemplate sql,FeedingService service,ResourceAccess access,AuditService audit) { this.sql=sql;this.service=service;this.access=access;this.audit=audit; }
    @GetMapping("/schedules") @PreAuthorize("hasAuthority('feeding.write') or hasAuthority('feeding.complete')") public SqlPage schedules(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) { return SqlPage.query(sql,"SELECT f.id,f.animal_id AS animalId,a.name AS animalName,f.assigned_staff_id AS assignedStaffId,u.display_name AS assignedTo,i.name AS foodName,f.quantity,i.unit,f.local_time AS localTime,f.recurrence,f.starts_on AS startsOn,f.ends_on AS endsOn,f.timezone,f.active,f.version"," FROM feeding_schedules f JOIN animals a ON a.id=f.animal_id JOIN inventory_items i ON i.id=f.food_item_id JOIN staff_profiles s ON s.id=f.assigned_staff_id JOIN users u ON u.id=s.user_id WHERE (?=TRUE OR s.user_id=?)","f.created_at DESC,f.id",page,size,access.administrator(actor),actor.id()); }
    @PostMapping("/schedules") @PreAuthorize("hasAuthority('feeding.write')") @ResponseStatus(org.springframework.http.HttpStatus.CREATED) public Map<String,Object> schedule(@Valid @RequestBody Schedule body,@AuthenticationPrincipal CurrentUser actor) { return Map.of("id",service.schedule(body,actor)); }
    @PostMapping("/schedules/{id}/stop") @PreAuthorize("hasAuthority('feeding.write')") @Transactional public void stop(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) { String animal=sql.queryForList("SELECT animal_id FROM feeding_schedules WHERE id=? AND active=TRUE FOR UPDATE",String.class,id).stream().findFirst().orElseThrow(()->ApiException.conflict("Schedule is already stopped or missing"));access.animal(actor,animal,"feeding.write");sql.update("UPDATE feeding_schedules SET active=FALSE,version=version+1 WHERE id=?",id);sql.update("UPDATE feeding_occurrences SET status='CANCELLED' WHERE schedule_id=? AND status IN('PENDING','MISSED')",id);audit.record(actor.id(),"FEEDING_SCHEDULE_STOPPED","FEEDING","SCHEDULE",id); }
    @GetMapping("/tasks") @PreAuthorize("hasAuthority('feeding.write') or hasAuthority('feeding.complete')") public SqlPage tasks(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String status) { return SqlPage.query(sql,"SELECT o.id,o.animal_id AS animalId,a.name AS animalName,i.name AS foodName,i.unit,o.expected_quantity AS expectedQuantity,o.due_at AS dueAt,o.status,o.missed_at AS missedAt,u.display_name AS assignedTo,l.actual_quantity AS actualQuantity,l.completed_at AS completedAt,l.observation"," FROM feeding_occurrences o JOIN animals a ON a.id=o.animal_id JOIN inventory_items i ON i.id=o.food_item_id JOIN staff_profiles s ON s.id=o.assigned_staff_id JOIN users u ON u.id=s.user_id LEFT JOIN feeding_logs l ON l.occurrence_id=o.id WHERE (?=TRUE OR s.user_id=?) AND (?='' OR o.status=?)","o.due_at DESC,o.id",page,size,access.administrator(actor),actor.id(),status,status); }
    @PostMapping("/tasks/{id}/complete") @PreAuthorize("hasAuthority('feeding.complete')") public Map<String,Object> complete(@PathVariable String id,@Valid @RequestBody Completion body,@AuthenticationPrincipal CurrentUser actor) { return Map.of("id",service.complete(id,body,actor)); }
    @GetMapping("/reminders") @PreAuthorize("hasAuthority('feeding.complete') or hasAuthority('feeding.write')") public List<Map<String,Object>> reminders(@AuthenticationPrincipal CurrentUser actor) { return sql.query("SELECT id,message,resource_id AS resourceId,created_at AS createdAt FROM operational_alerts WHERE active=TRUE AND kind='FEEDING_DUE' AND (?=TRUE OR recipient_user_id=?) ORDER BY created_at DESC LIMIT 100",SqlPage.row(),access.administrator(actor),actor.id()); }
}
