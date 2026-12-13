package com.digitalzoo.event;
import com.digitalzoo.common.*;
import com.digitalzoo.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class EventController {
 public record Save(@NotBlank @Size(max=160) String title,@NotBlank @Size(max=20000) String description,@NotBlank String locationId,@NotNull Instant startsAt,@NotNull Instant endsAt,@NotNull Instant registrationClosesAt,@Min(1) @Max(100000) int capacity,@NotNull @Pattern(regexp="DRAFT|PUBLISHED|CANCELLED|COMPLETED") String status,Long version){}
 public record Registration(@Min(1) @Max(20) int quantity){}
 private final JdbcTemplate sql;private final EventService service;
 public EventController(JdbcTemplate sql,EventService service){this.sql=sql;this.service=service;}
 private static final String COLUMNS="SELECT e.id,e.title,e.description,e.location_id AS locationId,l.name AS locationName,e.starts_at AS startsAt,e.ends_at AS endsAt,e.registration_closes_at AS registrationClosesAt,e.capacity,e.registered_count AS registeredCount,e.capacity-e.registered_count AS remainingCapacity,e.status,e.version";
 @GetMapping("/events") public SqlPage list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String search){if(search.length()>120)throw new ApiException(400,"INVALID_SEARCH","Search is too long");return SqlPage.query(sql,COLUMNS," FROM zoo_events e JOIN zoo_map_locations l ON l.id=e.location_id WHERE e.status='PUBLISHED' AND e.ends_at>=UTC_TIMESTAMP(6) AND e.title LIKE ?","e.starts_at,e.id",page,size,"%"+search+"%");}
 @GetMapping("/events/{id}") public Map<String,Object> get(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor){return sql.query(COLUMNS+" FROM zoo_events e JOIN zoo_map_locations l ON l.id=e.location_id WHERE e.id=? AND (e.status<>'DRAFT' OR ?=TRUE)",SqlPage.row(),id,actor!=null&&actor.has("event.manage")&&(actor.roles().contains("STAFF")||actor.roles().contains("ADMIN"))).stream().findFirst().orElseThrow(()->ApiException.notFound("Event"));}
 @GetMapping("/operations/events") @PreAuthorize("(hasRole('ADMIN') or hasRole('STAFF')) and hasAuthority('event.manage')") public SqlPage manage(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String search){return SqlPage.query(sql,COLUMNS," FROM zoo_events e JOIN zoo_map_locations l ON l.id=e.location_id WHERE e.title LIKE ?","e.starts_at DESC,e.id",page,size,"%"+search+"%");}
 @PostMapping("/events") @PreAuthorize("(hasRole('ADMIN') or hasRole('STAFF')) and hasAuthority('event.manage')") @ResponseStatus(org.springframework.http.HttpStatus.CREATED) public Map<String,Object> create(@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor){return get(service.save(null,body,actor),actor);}
 @PutMapping("/events/{id}") @PreAuthorize("(hasRole('ADMIN') or hasRole('STAFF')) and hasAuthority('event.manage')") public Map<String,Object> update(@PathVariable String id,@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor){return get(service.save(id,body,actor),actor);}
 @GetMapping("/events/{id}/registration") @PreAuthorize("hasRole('VISITOR')") public Map<String,Object> registration(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor){return sql.query("SELECT id,quantity,status,registered_at AS registeredAt FROM event_registrations WHERE event_id=? AND visitor_id=?",SqlPage.row(),id,actor.id()).stream().findFirst().orElse(Map.of("status","NOT_REGISTERED"));}
 @PostMapping("/events/{id}/registrations") @PreAuthorize("hasRole('VISITOR')") @ResponseStatus(org.springframework.http.HttpStatus.CREATED) public Map<String,Object> register(@PathVariable String id,@Valid @RequestBody Registration body,@AuthenticationPrincipal CurrentUser actor){return Map.of("id",service.register(id,body.quantity(),actor));}
 @PostMapping("/events/{id}/registration/cancel") @PreAuthorize("hasRole('VISITOR')") public void cancel(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor){service.cancel(id,actor);}
 @GetMapping("/event-registrations") @PreAuthorize("hasRole('VISITOR')") public SqlPage history(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return SqlPage.query(sql,"SELECT r.id,r.event_id AS eventId,e.title,e.starts_at AS startsAt,r.quantity,r.status,r.registered_at AS registeredAt"," FROM event_registrations r JOIN zoo_events e ON e.id=r.event_id WHERE r.visitor_id=?","r.registered_at DESC,r.id",page,size,actor.id());}
 @GetMapping("/events/{id}/registrations") @PreAuthorize("(hasRole('ADMIN') or hasRole('STAFF')) and hasAuthority('event.manage')") public SqlPage attendees(@PathVariable String id,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){return SqlPage.query(sql,"SELECT r.id,u.display_name AS displayName,r.quantity,r.status,r.registered_at AS registeredAt"," FROM event_registrations r JOIN users u ON u.id=r.visitor_id WHERE r.event_id=?","r.registered_at DESC,r.id",page,size,id);}
}
