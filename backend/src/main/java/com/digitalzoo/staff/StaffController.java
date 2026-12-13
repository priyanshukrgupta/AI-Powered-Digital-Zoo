package com.digitalzoo.staff;

import com.digitalzoo.common.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/staff")
public class StaffController {
    public record Profile(@NotBlank @Size(min=2,max=120) String displayName,@Size(max=32) String phone,@NotBlank @Size(max=32) String staffNumber,@NotNull @Pattern(regexp="VETERINARIAN|ANIMAL_KEEPER|MAINTENANCE|VISITOR_GUIDE|SECURITY") String designation,@NotNull @PastOrPresent LocalDate employmentStart,LocalDate employmentEnd,@NotNull Long version) { }
    public record Assignment(@NotBlank String staffId,String animalId,String enclosureId,@NotNull @Pattern(regexp="KEEPER|VETERINARIAN|MAINTENANCE|GUIDE|SECURITY") String assignmentType,boolean primary) { }
    public record Shift(@NotBlank String staffId,@NotNull Instant startsAt,@NotNull Instant endsAt,@Size(max=1000) String notes,Long version) { }
    private final JdbcTemplate sql;private final AuditService audit;private final ResourceAccess access;
    public StaffController(JdbcTemplate sql,AuditService audit,ResourceAccess access) { this.sql=sql;this.audit=audit;this.access=access; }
    @GetMapping("/eligible") @PreAuthorize("hasAuthority('staff.manage') or hasAuthority('health.write') or hasAuthority('feeding.write') or hasAuthority('sos.assign') or hasAuthority('maintenance.write')")
    public List<Map<String,Object>> eligible(@RequestParam(defaultValue="") String designation) { return sql.query("SELECT s.id,u.display_name AS displayName,s.designation FROM staff_profiles s JOIN users u ON u.id=s.user_id WHERE s.active=TRUE AND u.status='ACTIVE' AND (?='' OR s.designation=?) ORDER BY u.display_name,s.id LIMIT 1000",SqlPage.row(),designation,designation); }
    @GetMapping @PreAuthorize("hasRole('ADMIN') and hasAuthority('staff.manage')")
    public SqlPage list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String search) {
        if(search.length()>120) throw new ApiException(400,"INVALID_SEARCH","Search is too long");
        return SqlPage.query(sql,"SELECT s.id,s.user_id AS userId,s.staff_number AS staffNumber,s.designation,s.employment_start AS employmentStart,s.employment_end AS employmentEnd,s.active,u.display_name AS displayName,u.email,u.phone,u.status,u.version"," FROM staff_profiles s JOIN users u ON u.id=s.user_id WHERE u.display_name LIKE ? OR s.staff_number LIKE ?","u.display_name,s.id",page,size,"%"+search+"%","%"+search+"%");
    }
    @PutMapping("/{id}") @PreAuthorize("hasRole('ADMIN') and hasAuthority('staff.manage')") @Transactional
    public void update(@PathVariable String id,@Valid @RequestBody Profile body,@AuthenticationPrincipal CurrentUser actor) {
        var row=sql.queryForList("SELECT u.id FROM users u JOIN staff_profiles s ON s.user_id=u.id WHERE s.id=? FOR UPDATE",String.class,id).stream().findFirst().orElseThrow(()->ApiException.notFound("Staff"));
        if(body.employmentEnd()!=null&&body.employmentEnd().isBefore(body.employmentStart())) throw new ApiException(400,"INVALID_DATES","Employment end must follow start");
        if(sql.update("UPDATE users SET display_name=?,phone=?,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND version=?",body.displayName(),body.phone(),row,body.version())!=1) throw ApiException.conflict("Profile changed; reload before saving");
        sql.update("UPDATE staff_profiles SET staff_number=?,designation=?,employment_start=?,employment_end=? WHERE id=?",body.staffNumber(),body.designation(),body.employmentStart(),body.employmentEnd(),id);audit.record(actor.id(),"STAFF_PROFILE_UPDATED","STAFF","STAFF",id);
    }
    @GetMapping("/assignments") @PreAuthorize("hasRole('STAFF') or hasRole('ADMIN')")
    public SqlPage assignments(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return SqlPage.query(sql,"SELECT a.id,a.staff_id AS staffId,u.display_name AS staffName,a.animal_id AS animalId,a.enclosure_id AS enclosureId,a.assignment_type AS assignmentType,a.is_primary AS isPrimary,a.starts_at AS startsAt,a.ends_at AS endsAt"," FROM staff_assignments a JOIN staff_profiles s ON s.id=a.staff_id JOIN users u ON u.id=s.user_id WHERE (?=TRUE OR s.user_id=?)","a.starts_at DESC,a.id",page,size,access.administrator(actor),actor.id());
    }
    @PostMapping("/assignments") @PreAuthorize("hasRole('ADMIN') and hasAuthority('animal.assign')") @Transactional @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String,Object> assign(@Valid @RequestBody Assignment body,@AuthenticationPrincipal CurrentUser actor) {
        if((body.animalId()==null)==(body.enclosureId()==null)) throw new ApiException(400,"INVALID_TARGET","Choose exactly one animal or enclosure");
        var designation=sql.queryForList("SELECT s.designation FROM staff_profiles s JOIN users u ON u.id=s.user_id WHERE s.id=? AND s.active=TRUE AND u.status='ACTIVE' FOR UPDATE",String.class,body.staffId()).stream().findFirst().orElseThrow(()->ApiException.notFound("Active staff"));
        String expected=Map.of("KEEPER","ANIMAL_KEEPER","VETERINARIAN","VETERINARIAN","MAINTENANCE","MAINTENANCE","GUIDE","VISITOR_GUIDE","SECURITY","SECURITY").get(body.assignmentType());
        if(!designation.equals(expected)) throw ApiException.conflict("Assignment must match the staff designation");
        if(body.animalId()!=null&&sql.queryForList("SELECT id FROM animals WHERE id=? AND lifecycle_status='ACTIVE' FOR UPDATE",String.class,body.animalId()).isEmpty()) throw ApiException.notFound("Active animal");
        if(body.enclosureId()!=null&&sql.queryForList("SELECT id FROM enclosures WHERE id=? AND active=TRUE FOR UPDATE",String.class,body.enclosureId()).isEmpty()) throw ApiException.notFound("Active enclosure");
        if(body.primary()&&(!body.assignmentType().equals("KEEPER")||body.animalId()==null)) throw new ApiException(400,"INVALID_PRIMARY","Primary assignment requires an animal keeper and one animal");
        String id=UUID.randomUUID().toString();sql.update("INSERT INTO staff_assignments(id,staff_id,animal_id,enclosure_id,assignment_type,is_primary,starts_at,assigned_by) VALUES(?,?,?,?,?,?,UTC_TIMESTAMP(6),?)",id,body.staffId(),body.animalId(),body.enclosureId(),body.assignmentType(),body.primary(),actor.id());audit.record(actor.id(),"STAFF_ASSIGNED","STAFF","ASSIGNMENT",id);return Map.of("id",id);
    }
    @PostMapping("/assignments/{id}/end") @PreAuthorize("hasRole('ADMIN') and hasAuthority('animal.assign')") @Transactional
    public void end(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) { if(sql.update("UPDATE staff_assignments SET ends_at=UTC_TIMESTAMP(6) WHERE id=? AND ends_at IS NULL",id)!=1) throw ApiException.conflict("Assignment is already ended or missing");audit.record(actor.id(),"STAFF_ASSIGNMENT_ENDED","STAFF","ASSIGNMENT",id); }
    @GetMapping("/shifts") @PreAuthorize("hasRole('STAFF') or hasRole('ADMIN')")
    public SqlPage shifts(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return SqlPage.query(sql,"SELECT s.id,s.staff_id AS staffId,u.display_name AS staffName,s.starts_at AS startsAt,s.ends_at AS endsAt,s.notes,s.version,a.checked_in_at AS checkedInAt,a.checked_out_at AS checkedOutAt"," FROM staff_shifts s JOIN staff_profiles p ON p.id=s.staff_id JOIN users u ON u.id=p.user_id LEFT JOIN staff_attendance a ON a.shift_id=s.id WHERE (?=TRUE OR p.user_id=?)","s.starts_at DESC,s.id",page,size,access.administrator(actor),actor.id());
    }
    @PostMapping("/shifts") @PreAuthorize("hasRole('ADMIN') and hasAuthority('staff.manage')") @Transactional @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String,Object> shift(@Valid @RequestBody Shift body,@AuthenticationPrincipal CurrentUser actor) {
        sql.queryForList("SELECT id FROM staff_profiles WHERE id=? AND active=TRUE FOR UPDATE",String.class,body.staffId()).stream().findFirst().orElseThrow(()->ApiException.notFound("Staff"));
        if(!body.endsAt().isAfter(body.startsAt())||Duration.between(body.startsAt(),body.endsAt()).compareTo(Duration.ofHours(24))>0) throw new ApiException(400,"INVALID_SHIFT","A shift must last between zero and 24 hours");
        if(sql.queryForObject("SELECT COUNT(*) FROM staff_shifts WHERE staff_id=? AND starts_at<? AND ends_at>?",Integer.class,body.staffId(),java.sql.Timestamp.from(body.endsAt()),java.sql.Timestamp.from(body.startsAt()))>0) throw ApiException.conflict("This shift overlaps an existing shift");
        String id=UUID.randomUUID().toString();sql.update("INSERT INTO staff_shifts(id,staff_id,starts_at,ends_at,notes,created_by) VALUES(?,?,?,?,?,?)",id,body.staffId(),java.sql.Timestamp.from(body.startsAt()),java.sql.Timestamp.from(body.endsAt()),body.notes(),actor.id());audit.record(actor.id(),"STAFF_SHIFT_CREATED","STAFF","SHIFT",id);return Map.of("id",id);
    }
    @PutMapping("/shifts/{id}") @PreAuthorize("hasRole('ADMIN') and hasAuthority('staff.manage')") @Transactional
    public void reschedule(@PathVariable String id,@Valid @RequestBody Shift body,@AuthenticationPrincipal CurrentUser actor){
        sql.queryForList("SELECT id FROM staff_profiles WHERE id=? FOR UPDATE",String.class,body.staffId()).stream().findFirst().orElseThrow(()->ApiException.notFound("Staff"));
        var current=sql.queryForList("SELECT staff_id FROM staff_shifts WHERE id=? FOR UPDATE",String.class,id).stream().findFirst().orElseThrow(()->ApiException.notFound("Shift"));if(!current.equals(body.staffId()))throw ApiException.conflict("The staff member of a shift is immutable");
        if(sql.queryForObject("SELECT COUNT(*) FROM staff_attendance WHERE shift_id=?",Integer.class,id)>0)throw ApiException.conflict("A shift with attendance cannot be rescheduled");
        if(!body.endsAt().isAfter(body.startsAt())||Duration.between(body.startsAt(),body.endsAt()).compareTo(Duration.ofHours(24))>0)throw new ApiException(400,"INVALID_SHIFT","A shift must last between zero and 24 hours");
        if(sql.queryForObject("SELECT COUNT(*) FROM staff_shifts WHERE staff_id=? AND id<>? AND starts_at<? AND ends_at>?",Integer.class,body.staffId(),id,java.sql.Timestamp.from(body.endsAt()),java.sql.Timestamp.from(body.startsAt()))>0)throw ApiException.conflict("This shift overlaps an existing shift");
        if(body.version()==null||sql.update("UPDATE staff_shifts SET starts_at=?,ends_at=?,notes=?,version=version+1 WHERE id=? AND version=?",java.sql.Timestamp.from(body.startsAt()),java.sql.Timestamp.from(body.endsAt()),body.notes(),id,body.version())!=1)throw ApiException.conflict("Shift changed; reload before saving");audit.record(actor.id(),"STAFF_SHIFT_RESCHEDULED","STAFF","SHIFT",id);
    }
    @PostMapping("/shifts/{id}/{action}") @PreAuthorize("hasRole('STAFF') or hasRole('ADMIN')") @Transactional
    public void attendance(@PathVariable String id,@PathVariable String action,@AuthenticationPrincipal CurrentUser actor) {
        String owner=sql.queryForList("SELECT p.user_id FROM staff_shifts s JOIN staff_profiles p ON p.id=s.staff_id WHERE s.id=? FOR UPDATE",String.class,id).stream().findFirst().orElseThrow(()->ApiException.notFound("Shift"));
        if(!access.administrator(actor)&&!actor.id().equals(owner)) throw ResourceAccess.denied();
        if(action.equals("check-in")) sql.update("INSERT INTO staff_attendance(id,shift_id,checked_in_at,recorded_by) VALUES(?,?,UTC_TIMESTAMP(6),?)",UUID.randomUUID().toString(),id,actor.id());
        else if(action.equals("check-out")) { if(sql.update("UPDATE staff_attendance SET checked_out_at=UTC_TIMESTAMP(6),recorded_by=? WHERE shift_id=? AND checked_out_at IS NULL",actor.id(),id)!=1) throw ApiException.conflict("Check in before checking out"); }
        else throw ApiException.notFound("Attendance action");audit.record(actor.id(),"STAFF_ATTENDANCE_RECORDED","STAFF","SHIFT",id);
    }
}
