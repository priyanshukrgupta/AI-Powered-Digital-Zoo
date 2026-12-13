package com.digitalzoo.feeding;

import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.inventory.InventoryService;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.PlatformTransactionManager;

@Service
public class FeedingService {
    private final JdbcTemplate sql;private final ResourceAccess access;private final InventoryService stock;private final AuditService audit;private final TransactionTemplate tx;private final boolean worker;
    public FeedingService(JdbcTemplate sql,ResourceAccess access,InventoryService stock,AuditService audit,PlatformTransactionManager manager,@Value("${app.care.worker-enabled:true}") boolean worker) { this.sql=sql;this.access=access;this.stock=stock;this.audit=audit;this.tx=new TransactionTemplate(manager);this.worker=worker; }
    @Transactional public String schedule(FeedingController.Schedule body,CurrentUser actor) {
        access.animal(actor,body.animalId(),"feeding.write");
        if(sql.queryForObject("SELECT COUNT(*) FROM animals WHERE id=? AND lifecycle_status='ACTIVE'",Integer.class,body.animalId())!=1) throw ApiException.notFound("Active animal");
        if(body.endsOn()!=null&&body.endsOn().isBefore(body.startsOn())) throw new ApiException(400,"INVALID_DATES","Schedule end must follow start");
        try { ZoneId.of(body.timezone()); } catch(DateTimeException invalid) { throw new ApiException(400,"INVALID_TIMEZONE","Use an IANA timezone such as Asia/Kolkata"); }
        if(body.recurrence().equals("WEEKLY")&&body.weekdays().isEmpty()) throw new ApiException(400,"WEEKDAYS_REQUIRED","Select weekdays for a weekly schedule");
        String staffUser=sql.queryForList("SELECT s.user_id FROM staff_profiles s JOIN users u ON u.id=s.user_id WHERE s.id=? AND s.designation='ANIMAL_KEEPER' AND s.active=TRUE AND u.status='ACTIVE'",String.class,body.assignedStaffId()).stream().findFirst().orElseThrow(()->ApiException.notFound("Active animal keeper"));
        if(sql.queryForObject("SELECT COUNT(*) FROM staff_assignments sa WHERE sa.staff_id=? AND sa.ends_at IS NULL AND sa.starts_at<=UTC_TIMESTAMP(6) AND (sa.animal_id=? OR sa.enclosure_id IN(SELECT enclosure_id FROM animal_enclosure_history WHERE animal_id=? AND exited_at IS NULL))",Integer.class,body.assignedStaffId(),body.animalId(),body.animalId())==0) throw new ApiException(400,"KEEPER_ASSIGNMENT_REQUIRED","Assign this keeper to the animal or its enclosure first");
        if(sql.queryForObject("SELECT COUNT(*) FROM inventory_items WHERE id=? AND kind='FOOD' AND active=TRUE",Integer.class,body.foodItemId())!=1) throw new ApiException(400,"INVALID_FOOD","Choose an active food inventory item");
        String id=UUID.randomUUID().toString();sql.update("INSERT INTO feeding_schedules(id,animal_id,assigned_staff_id,food_item_id,quantity,local_time,recurrence,starts_on,ends_on,timezone,created_at) VALUES(?,?,?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",id,body.animalId(),body.assignedStaffId(),body.foodItemId(),body.quantity(),java.sql.Time.valueOf(body.localTime()),body.recurrence(),body.startsOn(),body.endsOn(),body.timezone());
        if(body.recurrence().equals("WEEKLY")) for(int day:body.weekdays()) sql.update("INSERT INTO feeding_schedule_weekdays(schedule_id,weekday) VALUES(?,?)",id,day);
        materialize(id);audit.record(actor.id(),"FEEDING_SCHEDULE_CREATED","FEEDING","SCHEDULE",id);return id;
    }
    private void materialize(String id) {
        var row=sql.queryForList("SELECT f.*,s.user_id FROM feeding_schedules f JOIN animals a ON a.id=f.animal_id JOIN staff_profiles s ON s.id=f.assigned_staff_id JOIN users u ON u.id=s.user_id WHERE f.id=? AND f.active=TRUE AND a.lifecycle_status='ACTIVE' AND s.active=TRUE AND u.status='ACTIVE' FOR UPDATE",id).stream().findFirst().orElse(null);if(row==null) return;
        ZoneId zone=ZoneId.of(row.get("timezone").toString());LocalDate today=LocalDate.now(zone),start=((java.sql.Date)row.get("starts_on")).toLocalDate(),end=row.get("ends_on")==null?today.plusDays(3):((java.sql.Date)row.get("ends_on")).toLocalDate();
        LocalDate from=start.isAfter(today.minusDays(1))?start:today.minusDays(1);LocalDate until=end.isBefore(today.plusDays(3))?end:today.plusDays(3);Set<Integer> days=new HashSet<>(sql.queryForList("SELECT weekday FROM feeding_schedule_weekdays WHERE schedule_id=?",Integer.class,id));
        for(LocalDate day=from;!day.isAfter(until);day=day.plusDays(1)) {
            if(row.get("recurrence").equals("WEEKLY")&&!days.contains(day.getDayOfWeek().getValue())) continue;
            Instant due=day.atTime(((java.sql.Time)row.get("local_time")).toLocalTime()).atZone(zone).toInstant();
            sql.update("INSERT IGNORE INTO feeding_occurrences(id,schedule_id,animal_id,assigned_staff_id,food_item_id,due_at,expected_quantity) VALUES(?,?,?,?,?,?,?)",UUID.randomUUID().toString(),id,row.get("animal_id"),row.get("assigned_staff_id"),row.get("food_item_id"),java.sql.Timestamp.from(due),row.get("quantity"));
        }
    }
    @Scheduled(fixedDelayString="${app.care.poll-ms:60000}") public void tick() { if(worker) refreshTasks(); }
    public void refreshTasks() {
        for(String id:sql.queryForList("SELECT id FROM feeding_schedules WHERE active=TRUE ORDER BY id LIMIT 10000",String.class)) tx.executeWithoutResult(status->materialize(id));
        tx.executeWithoutResult(status->{
            sql.update("UPDATE feeding_occurrences SET status='MISSED',missed_at=UTC_TIMESTAMP(6) WHERE status='PENDING' AND due_at<TIMESTAMPADD(HOUR,-2,UTC_TIMESTAMP(6))");
            sql.update("INSERT IGNORE INTO operational_alerts(id,source_key,kind,resource_id,recipient_user_id,message,created_at) SELECT UUID(),CONCAT('feed:',o.id),'FEEDING_DUE',o.id,s.user_id,CONCAT('Feeding due for ',a.name),UTC_TIMESTAMP(6) FROM feeding_occurrences o JOIN animals a ON a.id=o.animal_id JOIN staff_profiles s ON s.id=o.assigned_staff_id WHERE o.status IN('PENDING','MISSED') AND o.due_at<=TIMESTAMPADD(MINUTE,30,UTC_TIMESTAMP(6))");
            sql.update("UPDATE operational_alerts x JOIN feeding_occurrences o ON o.id=x.resource_id SET x.active=FALSE WHERE x.kind='FEEDING_DUE' AND o.status IN('COMPLETED','CANCELLED')");
            for(String item:sql.queryForList("SELECT id FROM inventory_items WHERE active=TRUE ORDER BY id LIMIT 10000",String.class)) stock.refreshAlert(item);
            sql.update("INSERT IGNORE INTO operational_alerts(id,source_key,kind,resource_id,message,created_at) SELECT UUID(),CONCAT('expiry:',b.id),'EXPIRING_STOCK',b.id,CONCAT('Stock expiry approaching: ',i.name,' / ',b.batch_number),UTC_TIMESTAMP(6) FROM inventory_batches b JOIN inventory_items i ON i.id=b.item_id WHERE b.available_quantity>0 AND b.expiry_date<=?",stock.currentDate().plusDays(30));
            sql.update("UPDATE operational_alerts x JOIN inventory_batches b ON b.id=x.resource_id SET x.active=FALSE WHERE x.kind='EXPIRING_STOCK' AND b.available_quantity=0");
        });
    }
    @Transactional public String complete(String id,FeedingController.Completion body,CurrentUser actor) {
        var row=sql.queryForList("SELECT o.*,s.user_id FROM feeding_occurrences o JOIN staff_profiles s ON s.id=o.assigned_staff_id WHERE o.id=? FOR UPDATE",id).stream().findFirst().orElseThrow(()->ApiException.notFound("Feeding task"));
        access.animal(actor,row.get("animal_id").toString(),"feeding.complete");if(!access.administrator(actor)&&!actor.id().equals(row.get("user_id"))) throw ResourceAccess.denied();
        if(!Set.of("PENDING","MISSED").contains(row.get("status").toString())) throw ApiException.conflict("This feeding task is already completed or cancelled");
        Instant due=((java.time.LocalDateTime)row.get("due_at")).toInstant(ZoneOffset.UTC);if(due.isAfter(Instant.now().plusSeconds(3600))) throw ApiException.conflict("Feeding is not due within the next hour");
        if(body.actualQuantity().signum()>0) stock.consume(row.get("food_item_id").toString(),body.actualQuantity(),"FEEDING",id,actor.id());
        String log=UUID.randomUUID().toString();sql.update("INSERT INTO feeding_logs(id,occurrence_id,completed_by,completed_at,actual_quantity,observation) VALUES(?,?,?,UTC_TIMESTAMP(6),?,?)",log,id,actor.id(),body.actualQuantity(),body.observation());sql.update("UPDATE feeding_occurrences SET status='COMPLETED' WHERE id=?",id);sql.update("UPDATE operational_alerts SET active=FALSE WHERE source_key=?","feed:"+id);audit.record(actor.id(),"FEEDING_COMPLETED","FEEDING","FEEDING_LOG",log);return log;
    }
}
