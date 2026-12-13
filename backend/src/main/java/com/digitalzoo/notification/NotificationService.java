package com.digitalzoo.notification;

import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.audit.AuditService;
import java.time.Instant;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
 private final JdbcTemplate sql;private final AuditService audit;
 public NotificationService(JdbcTemplate sql,AuditService audit){this.sql=sql;this.audit=audit;}
 public void publisher(CurrentUser actor,String type,String severity){if(!actor.roles().contains("ADMIN")&&!actor.roles().contains("STAFF"))throw ResourceAccess.denied();if(type.equals("EMERGENCY")||severity.equals("CRITICAL")){if(!actor.has("emergency.publish"))throw ResourceAccess.denied();}else if(!actor.has("announcement.publish"))throw ResourceAccess.denied();}
 @Transactional public String save(String id,NotificationController.Save body,CurrentUser actor){
  publisher(actor,body.type(),body.severity());if(body.expiresAt()!=null&&!body.expiresAt().isAfter(Instant.now()))throw new ApiException(400,"INVALID_EXPIRY","Expiry must be in the future");
  if(body.audience().equals("TARGETED")&&body.recipientIds().isEmpty())throw new ApiException(400,"RECIPIENTS_REQUIRED","Choose recipients for a targeted notification");
  if(body.audience().equals("PUBLIC")&&body.requiredPermission()!=null&&!body.requiredPermission().isBlank())throw new ApiException(400,"INVALID_AUDIENCE","Public announcements cannot require private access");
  if(body.requiredPermission()!=null&&!body.requiredPermission().isBlank()&&sql.queryForObject("SELECT COUNT(*) FROM permissions WHERE code=?",Integer.class,body.requiredPermission())!=1)throw new ApiException(400,"INVALID_PERMISSION","Unknown notification permission");
  if(id==null){id=UUID.randomUUID().toString();sql.update("INSERT INTO notifications(id,title,body,type,severity,audience,status,published_by,published_at,expires_at,animal_id,enclosure_id,event_id,required_permission,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6),?,?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",id,body.title(),body.body(),body.type(),body.severity(),body.audience(),body.status(),actor.id(),body.expiresAt()==null?null:java.sql.Timestamp.from(body.expiresAt()),body.animalId(),body.enclosureId(),body.eventId(),body.requiredPermission()==null||body.requiredPermission().isBlank()?null:body.requiredPermission());}
  else{var old=sql.queryForList("SELECT type,severity FROM notifications WHERE id=? FOR UPDATE",id).stream().findFirst().orElseThrow(()->ApiException.notFound("Notification"));publisher(actor,old.get("type").toString(),old.get("severity").toString());
   if(body.version()==null||sql.update("UPDATE notifications SET title=?,body=?,type=?,severity=?,audience=?,status=?,expires_at=?,animal_id=?,enclosure_id=?,event_id=?,required_permission=?,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND version=?",body.title(),body.body(),body.type(),body.severity(),body.audience(),body.status(),body.expiresAt()==null?null:java.sql.Timestamp.from(body.expiresAt()),body.animalId(),body.enclosureId(),body.eventId(),body.requiredPermission()==null||body.requiredPermission().isBlank()?null:body.requiredPermission(),id,body.version())!=1)throw ApiException.conflict("Notification changed; reload before saving");
  }
  if(body.status().equals("PUBLISHED")) recipients(id,body.audience(),body.recipientIds());history(id,actor.id(),"SAVED",null);audit.record(actor.id(),"NOTIFICATION_SAVED","NOTIFICATION","NOTIFICATION",id);return id;
 }
 private void recipients(String id,String audience,Set<String> targets){
  long revision=sql.queryForObject("SELECT version FROM notifications WHERE id=?",Long.class,id);
  if(audience.equals("TARGETED"))for(String target:targets){if(sql.queryForObject("SELECT COUNT(*) FROM users WHERE id=? AND status='ACTIVE'",Integer.class,target)!=1)throw ApiException.notFound("Active recipient");sql.update("INSERT INTO notification_recipients(notification_id,user_id,scope_revision) VALUES(?,?,?) ON DUPLICATE KEY UPDATE scope_revision=VALUES(scope_revision),read_at=NULL",id,target,revision);}
  else{String role=audience.equals("STAFF")?"STAFF":audience.equals("ADMIN")?"ADMIN":"";sql.update("INSERT INTO notification_recipients(notification_id,user_id,scope_revision) SELECT ?,u.id,? FROM users u WHERE u.status='ACTIVE' AND (?='' OR EXISTS(SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.code=?)) ON DUPLICATE KEY UPDATE scope_revision=VALUES(scope_revision),read_at=NULL",id,revision,role,role);}
  enqueueDelivery(id,revision);
 }
 public void enqueueDelivery(String id,long revision){sql.update("INSERT IGNORE INTO notification_deliveries(id,notification_id,user_id,revision,next_attempt_at) SELECT UUID(),r.notification_id,r.user_id,?,UTC_TIMESTAMP(6) FROM notification_recipients r WHERE r.notification_id=? AND r.scope_revision=?",revision,id,revision);}
 public void history(String id,String actor,String action,String note){sql.update("INSERT INTO notification_history(id,notification_id,actor_id,action,note,occurred_at) VALUES(?,?,?,?,?,UTC_TIMESTAMP(6))",UUID.randomUUID().toString(),id,actor,action,note);}
 @Transactional public void resolve(String id,NotificationController.Resolve body,CurrentUser actor){var row=sql.queryForList("SELECT type,severity,resolved_at FROM notifications WHERE id=? FOR UPDATE",id).stream().findFirst().orElseThrow(()->ApiException.notFound("Notification"));publisher(actor,row.get("type").toString(),row.get("severity").toString());if(!row.get("type").equals("EMERGENCY"))throw ApiException.conflict("Only emergency alerts can be resolved");if(row.get("resolved_at")!=null)throw ApiException.conflict("This alert is already resolved");if(sql.update("UPDATE notifications SET resolved_at=UTC_TIMESTAMP(6),resolution_note=?,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND version=?",body.note(),id,body.version())!=1)throw ApiException.conflict("Alert changed; reload before resolving");
  long revision=sql.queryForObject("SELECT version FROM notifications WHERE id=?",Long.class,id);sql.update("UPDATE notification_recipients SET scope_revision=?,read_at=NULL WHERE notification_id=?",revision,id);enqueueDelivery(id,revision);history(id,actor.id(),"RESOLVED",body.note());audit.record(actor.id(),"EMERGENCY_RESOLVED","NOTIFICATION","NOTIFICATION",id);
 }
 /** Called inside a business SQL transaction. Deduplication ties a real event to one persistent notification. */
 public String targeted(String source,String title,String body,String type,String permission,Collection<String> recipients){
  var old=sql.queryForList("SELECT id FROM notifications WHERE deduplication_key=?",String.class,source);if(!old.isEmpty())return old.getFirst();String id=UUID.randomUUID().toString();
  sql.update("INSERT INTO notifications(id,title,body,type,severity,audience,status,published_at,required_permission,deduplication_key,created_at,updated_at) VALUES(?,?,?,?,'INFO','TARGETED','PUBLISHED',UTC_TIMESTAMP(6),?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",id,title,body,type,permission,source);
  for(String user:recipients)sql.update("INSERT INTO notification_recipients(notification_id,user_id,scope_revision) SELECT ?,id,1 FROM users WHERE id=? AND status='ACTIVE'",id,user);enqueueDelivery(id,1);return id;
 }
 public void reminder(Map<String,Object> alert){
  String source="alert:"+alert.get("id"),kind=alert.get("kind").toString(),permission=kind.equals("FEEDING_DUE")?"feeding.complete":"inventory.read";
  String type=kind.equals("FEEDING_DUE")?"FEEDING":"INVENTORY";var previous=sql.queryForList("SELECT id,resolved_at FROM notifications WHERE deduplication_key=? FOR UPDATE",source);
  String id;
  if(previous.isEmpty()){id=UUID.randomUUID().toString();sql.update("INSERT INTO notifications(id,title,body,type,severity,audience,status,published_at,required_permission,deduplication_key,created_at,updated_at) VALUES(?,?,?,?,'WARNING',?,'PUBLISHED',UTC_TIMESTAMP(6),?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",id,kind.equals("FEEDING_DUE")?"Feeding reminder":"Inventory alert",alert.get("message"),type,alert.get("recipient_user_id")==null?"STAFF":"TARGETED",permission,source);}
  else{if(previous.getFirst().get("resolved_at")==null)return;id=previous.getFirst().get("id").toString();sql.update("UPDATE notifications SET resolved_at=NULL,expires_at=NULL,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=?",id);}
  recipients(id,alert.get("recipient_user_id")==null?"STAFF":"TARGETED",alert.get("recipient_user_id")==null?Set.of():Set.of(alert.get("recipient_user_id").toString()));
 }
 public void permissionGroup(String source,String title,String body,String type,String permission){
  if(sql.queryForObject("SELECT COUNT(*) FROM notifications WHERE deduplication_key=?",Integer.class,source)>0)return;String id=UUID.randomUUID().toString();sql.update("INSERT INTO notifications(id,title,body,type,severity,audience,status,published_at,required_permission,deduplication_key,created_at,updated_at) VALUES(?,?,?,?,'INFO','TARGETED','PUBLISHED',UTC_TIMESTAMP(6),?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",id,title,body,type,permission,source);
  sql.update("INSERT INTO notification_recipients(notification_id,user_id,scope_revision) SELECT ?,u.id,1 FROM users u WHERE u.status='ACTIVE' AND EXISTS(SELECT 1 FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=u.id AND r.code IN('ADMIN','STAFF')) AND (EXISTS(SELECT 1 FROM user_permissions up JOIN permissions p ON p.id=up.permission_id WHERE up.user_id=u.id AND p.code=?) OR EXISTS(SELECT 1 FROM user_roles ur JOIN role_permissions rp ON rp.role_id=ur.role_id JOIN permissions p ON p.id=rp.permission_id WHERE ur.user_id=u.id AND p.code=?))",id,permission,permission);enqueueDelivery(id,1);
 }
}
