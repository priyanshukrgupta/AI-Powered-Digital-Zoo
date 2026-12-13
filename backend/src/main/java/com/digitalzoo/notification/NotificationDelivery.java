package com.digitalzoo.notification;
import com.digitalzoo.common.SqlPage;
import java.util.*;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class NotificationDelivery {
 private final JdbcTemplate sql;private final ObjectProvider<SimpMessagingTemplate> brokers;private final TransactionTemplate tx;private final boolean worker;private final NotificationService notifications;
 public NotificationDelivery(JdbcTemplate sql,ObjectProvider<SimpMessagingTemplate> brokers,PlatformTransactionManager manager,NotificationService notifications,@Value("${app.notifications.worker-enabled:true}") boolean worker){this.sql=sql;this.brokers=brokers;this.tx=new TransactionTemplate(manager);this.notifications=notifications;this.worker=worker;}
 @Scheduled(fixedDelayString="${app.notifications.poll-ms:2000}")public void tick(){if(worker)deliverPending();}
 public void deliverPending(){var broker=brokers.getIfAvailable();if(broker==null)return;
  for(int i=0;i<100;i++){String owner=UUID.randomUUID().toString();var job=tx.execute(status->{var rows=sql.query("SELECT id,notification_id,user_id,revision,attempts FROM notification_deliveries WHERE (status='PENDING' AND next_attempt_at<=UTC_TIMESTAMP(6)) OR (status='PROCESSING' AND lease_until<UTC_TIMESTAMP(6)) ORDER BY next_attempt_at,id LIMIT 1 FOR UPDATE SKIP LOCKED",SqlPage.row());if(rows.isEmpty())return null;var row=rows.getFirst();sql.update("UPDATE notification_deliveries SET status='PROCESSING',attempts=attempts+1,lease_owner=?,lease_until=TIMESTAMPADD(SECOND,30,UTC_TIMESTAMP(6)) WHERE id=?",owner,row.get("id"));return row;});if(job==null)return;
   try{int eligible=sql.queryForObject("SELECT COUNT(*) FROM notifications n JOIN notification_recipients r ON r.notification_id=n.id JOIN users u ON u.id=r.user_id WHERE n.id=? AND r.user_id=? AND n.version=? AND r.scope_revision=n.version AND n.status='PUBLISHED' AND u.status='ACTIVE' AND (n.expires_at IS NULL OR n.expires_at>UTC_TIMESTAMP(6))",Integer.class,job.get("notification_id"),job.get("user_id"),job.get("revision"));
    if(eligible==1)broker.convertAndSendToUser(job.get("user_id").toString(),"/queue/notifications",Map.of("notificationId",job.get("notification_id"),"revision",job.get("revision"),"event","CHANGED"));
    tx.executeWithoutResult(status->{int changed=sql.update("UPDATE notification_deliveries SET status='DELIVERED',lease_owner=NULL,lease_until=NULL WHERE id=? AND lease_owner=?",job.get("id"),owner);if(changed==1)sql.update("UPDATE notification_recipients SET delivered_at=UTC_TIMESTAMP(6) WHERE notification_id=? AND user_id=? AND scope_revision=?",job.get("notification_id"),job.get("user_id"),job.get("revision"));});
   }catch(RuntimeException unavailable){int attempt=((Number)job.get("attempts")).intValue()+1;sql.update("UPDATE notification_deliveries SET status=?,next_attempt_at=TIMESTAMPADD(SECOND,?,UTC_TIMESTAMP(6)),lease_owner=NULL,lease_until=NULL,last_error_code='BROKER_DELIVERY_FAILED' WHERE id=? AND lease_owner=?",attempt>=8?"FAILED":"PENDING",Math.min(900,5*(1<<attempt)),job.get("id"),owner);}
  }
 }
 @Scheduled(fixedDelay=60000)public void bridgeReminders(){if(!worker)return;tx.executeWithoutResult(status->{for(var alert:sql.queryForList("SELECT a.* FROM operational_alerts a LEFT JOIN notifications n ON n.deduplication_key=CONCAT('alert:',a.id) WHERE a.active=TRUE AND (n.id IS NULL OR n.resolved_at IS NOT NULL) ORDER BY a.created_at LIMIT 100"))notifications.reminder(alert);sql.update("UPDATE notifications n JOIN operational_alerts a ON n.deduplication_key=CONCAT('alert:',a.id) SET n.resolved_at=UTC_TIMESTAMP(6),n.expires_at=UTC_TIMESTAMP(6),n.updated_at=UTC_TIMESTAMP(6) WHERE a.active=FALSE AND n.resolved_at IS NULL");});}
}
