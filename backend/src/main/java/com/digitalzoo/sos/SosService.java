package com.digitalzoo.sos;
import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.auth.SessionStore;
import com.digitalzoo.inventory.InventoryService;
import com.digitalzoo.notification.NotificationService;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class SosService {
 private final JdbcTemplate sql;private final AuditService audit;private final NotificationService notifications;
 public SosService(JdbcTemplate sql,AuditService audit,NotificationService notifications){this.sql=sql;this.audit=audit;this.notifications=notifications;}
 public boolean operator(CurrentUser actor){return actor.roles().contains("ADMIN")||actor.roles().contains("STAFF");}
 public boolean monitor(CurrentUser actor){return operator(actor)&&(actor.has("sos.monitor")||actor.has("sos.assign"));}
 public Map<String,Object> assigned(String id){return sql.queryForList("SELECT a.id,a.staff_id,s.user_id FROM sos_assignments a JOIN staff_profiles s ON s.id=a.staff_id JOIN users u ON u.id=s.user_id WHERE a.sos_id=? AND a.ended_at IS NULL AND s.active=TRUE AND u.status='ACTIVE'",id).stream().findFirst().orElse(null);}
 public void view(CurrentUser actor,String id,String owner){var assignment=assigned(id);boolean historical=operator(actor)&&actor.has("sos.respond")&&sql.queryForObject("SELECT COUNT(*) FROM sos_assignments a JOIN staff_profiles sp ON sp.id=a.staff_id JOIN sos_requests s ON s.id=a.sos_id WHERE a.sos_id=? AND sp.user_id=? AND s.status='CLOSED'",Integer.class,id,actor.id())>0;if(!actor.id().equals(owner)&&!monitor(actor)&&!historical&&!(operator(actor)&&actor.has("sos.respond")&&assignment!=null&&actor.id().equals(assignment.get("user_id"))))throw ResourceAccess.denied();}
 @Transactional(isolation=Isolation.READ_COMMITTED) public String submit(SosController.Create body,String key,CurrentUser actor){
  InventoryService.key(key);sql.queryForList("SELECT id FROM users WHERE id=? AND status='ACTIVE' FOR UPDATE",String.class,actor.id()).stream().findFirst().orElseThrow(ResourceAccess::denied);byte[] hash=SessionStore.hash(body.toString());var prior=sql.queryForList("SELECT id,request_hash FROM sos_requests WHERE visitor_id=? AND operation_key=?",actor.id(),key);if(!prior.isEmpty()){if(!java.security.MessageDigest.isEqual((byte[])prior.getFirst().get("request_hash"),hash))throw ApiException.conflict("Operation key belongs to a different SOS request");return prior.getFirst().get("id").toString();}
  if(sql.queryForObject("SELECT COUNT(*) FROM sos_requests WHERE visitor_id=? AND status NOT IN('RESOLVED','CLOSED')",Integer.class,actor.id())>=3)throw ApiException.conflict("You already have three active requests; update an existing request or contact zoo staff");
  var location=sql.queryForList("SELECT x,y FROM zoo_map_locations WHERE id=? AND active=TRUE",body.locationId()).stream().findFirst().orElseThrow(()->ApiException.notFound("Active zoo landmark"));String id=UUID.randomUUID().toString(),reference="SOS-"+UUID.randomUUID().toString().substring(0,13).toUpperCase(Locale.ROOT);
  sql.update("INSERT INTO sos_requests(id,reference,visitor_id,category,location_id,location_details,x,y,description,submitted_at,operation_key,request_hash) VALUES(?,?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6),?,?)",id,reference,actor.id(),body.category(),body.locationId(),body.locationDetails(),location.get("x"),location.get("y"),body.description(),key,hash);
  history(id,null,actor.id(),null,"SUBMITTED","Visitor submitted the request",key,hash);notifications.targeted("sos-submitted:"+id,"SOS request submitted",reference+" is awaiting zoo staff acknowledgement. No external authority has been contacted automatically.","SOS",null,List.of(actor.id()));
  notifications.permissionGroup("sos-incoming:"+id,"Incoming SOS",reference+" requires dispatcher review.","SOS","sos.assign");audit.record(actor.id(),"SOS_SUBMITTED","SOS","SOS",id);return id;
 }
 private void history(String id,String assignment,String actor,String previous,String next,String note,String key,byte[] hash){sql.update("INSERT INTO sos_response_records(id,sos_id,assignment_id,actor_id,previous_status,new_status,note,occurred_at,operation_key,request_hash) VALUES(?,?,?,?,?,?,?,UTC_TIMESTAMP(6),?,?)",UUID.randomUUID().toString(),id,assignment,actor,previous,next,note,key,hash);}
 @Transactional(isolation=Isolation.READ_COMMITTED) public void action(String id,String action,SosController.Action body,String key,CurrentUser actor){
  InventoryService.key(key);if(!operator(actor))throw ResourceAccess.denied();var request=sql.queryForList("SELECT visitor_id,status,version,reference FROM sos_requests WHERE id=? FOR UPDATE",id).stream().findFirst().orElseThrow(()->ApiException.notFound("SOS request"));byte[] hash=SessionStore.hash(action+body.toString());var previous=sql.queryForList("SELECT request_hash FROM sos_response_records WHERE sos_id=? AND operation_key=?",id,key);if(!previous.isEmpty()){if(!java.security.MessageDigest.isEqual((byte[])previous.getFirst().get("request_hash"),hash))throw ApiException.conflict("Operation key belongs to a different response");return;}
  if(((Number)request.get("version")).longValue()!=body.version())throw ApiException.conflict("Request changed; reload before responding");String state=request.get("status").toString(),next=state;var assignment=assigned(id);String assignmentId=assignment==null?null:assignment.get("id").toString();
  boolean dispatcher=actor.has("sos.assign"),responder=actor.has("sos.respond")&&(actor.roles().contains("ADMIN")||assignment!=null&&actor.id().equals(assignment.get("user_id")));
  switch(action){
   case "acknowledge"->{if(!dispatcher)throw ResourceAccess.denied();if(!state.equals("SUBMITTED"))throw ApiException.conflict("Only submitted requests can be acknowledged");next="ACKNOWLEDGED";}
   case "assign"->{if(!dispatcher)throw ResourceAccess.denied();if(!Set.of("ACKNOWLEDGED","ASSIGNED","IN_PROGRESS").contains(state))throw ApiException.conflict("Acknowledge the request before assigning active response work");if(body.staffId()==null)throw new ApiException(400,"STAFF_REQUIRED","Choose a responder");
    var staff=sql.queryForList("SELECT s.user_id FROM staff_profiles s JOIN users u ON u.id=s.user_id WHERE s.id=? AND s.active=TRUE AND u.status='ACTIVE' FOR UPDATE",String.class,body.staffId()).stream().findFirst().orElseThrow(()->ApiException.notFound("Active responder"));
    if(sql.queryForObject("SELECT COUNT(*) FROM permissions p WHERE p.code='sos.respond' AND (EXISTS(SELECT 1 FROM user_permissions up WHERE up.user_id=? AND up.permission_id=p.id) OR EXISTS(SELECT 1 FROM user_roles ur JOIN role_permissions rp ON rp.role_id=ur.role_id WHERE ur.user_id=? AND rp.permission_id=p.id))",Integer.class,staff,staff)==0)throw new ApiException(400,"RESPONDER_GRANT_REQUIRED","Responder needs SOS response permission");
    if(sql.queryForObject("SELECT COUNT(*) FROM sos_assignments WHERE staff_id=? AND ended_at IS NULL AND sos_id<>?",Integer.class,body.staffId(),id)>=5)throw ApiException.conflict("This responder already has five open assignments");
    sql.update("UPDATE sos_assignments SET ended_at=UTC_TIMESTAMP(6),end_reason=? WHERE sos_id=? AND ended_at IS NULL",body.note(),id);assignmentId=UUID.randomUUID().toString();sql.update("INSERT INTO sos_assignments(id,sos_id,staff_id,assigned_by,assigned_at) VALUES(?,?,?,?,UTC_TIMESTAMP(6))",assignmentId,id,body.staffId(),actor.id());next=state.equals("IN_PROGRESS")?"IN_PROGRESS":"ASSIGNED";
    notifications.targeted("sos-assignment:"+assignmentId,"SOS assigned to you",request.get("reference")+" needs your response. Confirm the request details in your SOS workspace.","SOS","sos.respond",List.of(staff));
   }
   case "start"->{if(!responder)throw ResourceAccess.denied();if(!state.equals("ASSIGNED"))throw ApiException.conflict("Only assigned requests can start");next="IN_PROGRESS";}
   case "respond"->{if(!responder)throw ResourceAccess.denied();if(!Set.of("ASSIGNED","IN_PROGRESS","RESOLVED").contains(state))throw ApiException.conflict("Response notes require assigned active or resolved work");}
   case "resolve"->{if(!responder)throw ResourceAccess.denied();if(!state.equals("IN_PROGRESS"))throw ApiException.conflict("Start the response before resolving it");next="RESOLVED";}
   case "close"->{if(!dispatcher&&!responder)throw ResourceAccess.denied();if(!state.equals("RESOLVED"))throw ApiException.conflict("Resolve the request before closing it");next="CLOSED";sql.update("UPDATE sos_assignments SET ended_at=UTC_TIMESTAMP(6),end_reason=? WHERE sos_id=? AND ended_at IS NULL",body.note(),id);}
   default->throw ApiException.notFound("SOS action");
  }
  sql.update("UPDATE sos_requests SET status=?,version=version+1,resolved_at=CASE WHEN ?='RESOLVED' THEN UTC_TIMESTAMP(6) ELSE resolved_at END,closed_at=CASE WHEN ?='CLOSED' THEN UTC_TIMESTAMP(6) ELSE closed_at END WHERE id=?",next,next,next,id);history(id,assignmentId,actor.id(),state,next,body.note(),key,hash);
  notifications.targeted("sos-update:"+id+":"+(body.version()+1),"SOS update",request.get("reference")+": "+next.replace('_',' '),"SOS",null,List.of(request.get("visitor_id").toString()));audit.record(actor.id(),"SOS_"+action.toUpperCase(Locale.ROOT),"SOS","SOS",id);
 }
}
