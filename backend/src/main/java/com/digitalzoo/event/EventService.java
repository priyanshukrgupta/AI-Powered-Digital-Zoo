package com.digitalzoo.event;
import com.digitalzoo.common.*;
import com.digitalzoo.security.CurrentUser;
import com.digitalzoo.audit.AuditService;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class EventService {
 private final JdbcTemplate sql;private final AuditService audit;
 public EventService(JdbcTemplate sql,AuditService audit){this.sql=sql;this.audit=audit;}
 @Transactional(isolation=Isolation.READ_COMMITTED) public String save(String id,EventController.Save body,CurrentUser actor){
  if(!body.endsAt().isAfter(body.startsAt())||body.registrationClosesAt().isAfter(body.startsAt())) throw new ApiException(400,"INVALID_DATES","Registration must close before the event starts; end must follow start");
  if(sql.queryForObject("SELECT COUNT(*) FROM zoo_map_locations WHERE id=? AND active=TRUE",Integer.class,body.locationId())!=1) throw ApiException.notFound("Active landmark");
  if(id==null){id=UUID.randomUUID().toString();sql.update("INSERT INTO zoo_events(id,title,description,location_id,starts_at,ends_at,registration_closes_at,capacity,status,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",id,body.title(),body.description(),body.locationId(),java.sql.Timestamp.from(body.startsAt()),java.sql.Timestamp.from(body.endsAt()),java.sql.Timestamp.from(body.registrationClosesAt()),body.capacity(),body.status());}
  else{var row=sql.queryForList("SELECT registered_count,status,version FROM zoo_events WHERE id=? FOR UPDATE",id).stream().findFirst().orElseThrow(()->ApiException.notFound("Event"));
   if(Set.of("CANCELLED","COMPLETED").contains(row.get("status"))) throw ApiException.conflict("Completed or cancelled events cannot be reopened");
   if(body.capacity()<((Number)row.get("registered_count")).intValue()) throw ApiException.conflict("Capacity cannot be below current registrations");
   if(body.status().equals("DRAFT")&&((Number)row.get("registered_count")).intValue()>0) throw ApiException.conflict("A registered event cannot return to draft");
   if(body.version()==null||sql.update("UPDATE zoo_events SET title=?,description=?,location_id=?,starts_at=?,ends_at=?,registration_closes_at=?,capacity=?,status=?,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND version=?",body.title(),body.description(),body.locationId(),java.sql.Timestamp.from(body.startsAt()),java.sql.Timestamp.from(body.endsAt()),java.sql.Timestamp.from(body.registrationClosesAt()),body.capacity(),body.status(),id,body.version())!=1) throw ApiException.conflict("Event changed; reload before saving");
   if(body.status().equals("CANCELLED")){sql.update("UPDATE event_registrations SET status='CANCELLED',cancelled_at=UTC_TIMESTAMP(6) WHERE event_id=? AND status='ACTIVE'",id);sql.update("UPDATE zoo_events SET registered_count=0 WHERE id=?",id);}
  }
  audit.record(actor.id(),"EVENT_SAVED","EVENT","EVENT",id);return id;
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public String register(String id,int quantity,CurrentUser actor){
  var event=sql.query("SELECT status,capacity,registered_count AS registeredCount,registration_closes_at AS closesAt,starts_at AS startsAt FROM zoo_events WHERE id=? FOR UPDATE",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Event"));
  var existing=sql.queryForList("SELECT id,quantity,status FROM event_registrations WHERE event_id=? AND visitor_id=? FOR UPDATE",id,actor.id());
  if(!existing.isEmpty()&&existing.getFirst().get("status").equals("ACTIVE")){if(((Number)existing.getFirst().get("quantity")).intValue()!=quantity) throw ApiException.conflict("Cancel the existing registration before changing its quantity");return existing.getFirst().get("id").toString();}
  if(!event.get("status").equals("PUBLISHED")||!((Instant)event.get("closesAt")).isAfter(Instant.now())||!((Instant)event.get("startsAt")).isAfter(Instant.now())) throw ApiException.conflict("Event registration is closed");
  if(((Number)event.get("registeredCount")).intValue()+quantity>((Number)event.get("capacity")).intValue()) throw ApiException.conflict("The event does not have enough places left");
  String registration=existing.isEmpty()?UUID.randomUUID().toString():existing.getFirst().get("id").toString();if(existing.isEmpty()) sql.update("INSERT INTO event_registrations(id,event_id,visitor_id,quantity,registered_at) VALUES(?,?,?,?,UTC_TIMESTAMP(6))",registration,id,actor.id(),quantity);else sql.update("UPDATE event_registrations SET quantity=?,status='ACTIVE',registered_at=UTC_TIMESTAMP(6),cancelled_at=NULL WHERE id=?",quantity,registration);
  sql.update("UPDATE zoo_events SET registered_count=registered_count+?,version=version+1 WHERE id=?",quantity,id);audit.record(actor.id(),"EVENT_REGISTERED","EVENT","REGISTRATION",registration);return registration;
 }
 @Transactional(isolation=Isolation.READ_COMMITTED) public void cancel(String id,CurrentUser actor){
  var event=sql.query("SELECT starts_at AS startsAt,status FROM zoo_events WHERE id=? FOR UPDATE",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Event"));if(!((Instant)event.get("startsAt")).isAfter(Instant.now())) throw ApiException.conflict("Registration cannot be cancelled after the event starts");
  var row=sql.queryForList("SELECT id,quantity,status FROM event_registrations WHERE event_id=? AND visitor_id=? FOR UPDATE",id,actor.id()).stream().findFirst().orElseThrow(()->ApiException.notFound("Own registration"));if(row.get("status").equals("CANCELLED")) return;
  sql.update("UPDATE event_registrations SET status='CANCELLED',cancelled_at=UTC_TIMESTAMP(6) WHERE id=?",row.get("id"));sql.update("UPDATE zoo_events SET registered_count=registered_count-?,version=version+1 WHERE id=?",row.get("quantity"),id);audit.record(actor.id(),"EVENT_REGISTRATION_CANCELLED","EVENT","REGISTRATION",row.get("id").toString());
 }
}
