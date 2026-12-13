package com.digitalzoo.report;
import com.digitalzoo.common.SqlPage;
import com.digitalzoo.security.CurrentUser;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class DashboardService {
 private final JdbcTemplate sql;private final ZoneId zone;
 public DashboardService(JdbcTemplate sql,@Value("${app.tickets.timezone:Asia/Kolkata}")String timezone){this.sql=sql;zone=ZoneId.of(timezone);}
 private long count(String query,Object...args){return sql.queryForObject(query,Long.class,args);}
 private List<Map<String,Object>> rows(String query,Object...args){return sql.query(query,SqlPage.row(),args);}
 public Map<String,Object> data(String role,CurrentUser user){
  Map<String,Object> output=new LinkedHashMap<>(),metrics=new LinkedHashMap<>();output.put("metrics",metrics);output.put("asOf",Instant.now());output.put("timezone",zone.getId());LocalDate today=LocalDate.now(zone);
  if(role.equals("ADMIN")){
   if(user.has("animal.read")){metrics.put("totalAnimals",count("SELECT COUNT(*) FROM animals WHERE lifecycle_status='ACTIVE'"));output.put("speciesPopulation",rows("SELECT s.common_name AS name,COUNT(*) AS animals FROM animals a JOIN species s ON s.id=a.species_id WHERE a.lifecycle_status='ACTIVE' GROUP BY s.id,s.common_name ORDER BY animals DESC,s.common_name LIMIT 20"));output.put("occupancy",rows("SELECT e.id,e.name,e.max_capacity AS capacity,(SELECT COUNT(*) FROM animal_enclosure_history h WHERE h.enclosure_id=e.id AND h.exited_at IS NULL) AS occupancy FROM enclosures e WHERE e.active=TRUE ORDER BY e.name LIMIT 20"));}
   if(user.has("staff.manage"))metrics.put("activeStaff",count("SELECT COUNT(*) FROM staff_profiles s JOIN users u ON u.id=s.user_id WHERE s.active=TRUE AND u.status='ACTIVE'"));
   if(user.has("user.manage")){metrics.put("totalVisitors",count("SELECT COUNT(*) FROM visitor_profiles"));metrics.put("totalAccounts",count("SELECT COUNT(*) FROM users"));metrics.put("activeAccounts",count("SELECT COUNT(*) FROM users WHERE status='ACTIVE'"));}
   if(user.has("booking.manage")){metrics.put("todayBookings",count("SELECT COUNT(*) FROM ticket_bookings b JOIN zoo_visit_days d ON d.id=b.visit_day_id WHERE d.visit_date=? AND b.status='CONFIRMED'",today));output.put("bookingTrend",rows("SELECT d.visit_date AS date,SUM(b.visitor_count) AS people FROM ticket_bookings b JOIN zoo_visit_days d ON d.id=b.visit_day_id WHERE d.visit_date BETWEEN ? AND ? AND b.status='CONFIRMED' GROUP BY d.visit_date ORDER BY d.visit_date",today.minusDays(13),today));output.put("revenueByCurrency",rows("SELECT currency,SUM(CASE WHEN entry_type='COLLECTION' THEN amount ELSE -amount END) AS netCollected FROM booking_payments GROUP BY currency ORDER BY currency"));}
   if(user.has("event.manage"))metrics.put("upcomingEvents",count("SELECT COUNT(*) FROM zoo_events WHERE status='PUBLISHED' AND starts_at>=UTC_TIMESTAMP(6)"));
   if(user.has("sos.monitor")||user.has("sos.assign"))metrics.put("pendingSos",count("SELECT COUNT(*) FROM sos_requests WHERE status NOT IN('RESOLVED','CLOSED')"));
   if(user.has("inventory.read")){metrics.put("lowStockItems",count("SELECT COUNT(*) FROM inventory_items i WHERE i.active=TRUE AND i.minimum_quantity>=(SELECT COALESCE(SUM(b.available_quantity),0) FROM inventory_batches b WHERE b.item_id=i.id AND (b.expiry_date IS NULL OR b.expiry_date>=?))",today));output.put("inventoryAlerts",rows("SELECT id,message,kind FROM operational_alerts WHERE active=TRUE AND kind IN('LOW_STOCK','EXPIRING_STOCK') ORDER BY created_at DESC LIMIT 5"));}
   if(user.has("audit.read"))output.put("activities",rows("SELECT a.id,a.action,a.module,a.occurred_at AS occurredAt,u.display_name AS actorName FROM activity_logs a LEFT JOIN users u ON u.id=a.actor_id ORDER BY a.occurred_at DESC,a.id LIMIT 8"));
   if(user.has("document.sync.retry")){metrics.put("failedDocumentJobs",count("SELECT COUNT(*) FROM outbox_events WHERE status='FAILED' AND superseded_by IS NULL"));metrics.put("pendingDocumentJobs",count("SELECT COUNT(*) FROM outbox_events WHERE status IN('PENDING','PROCESSING') AND superseded_by IS NULL"));}
  }else if(role.equals("STAFF")){
   output.put("staffProfile",sql.query("SELECT id,staff_number AS staffNumber,designation,employment_start AS employmentStart,active FROM staff_profiles WHERE user_id=?",SqlPage.row(),user.id()).stream().findFirst().orElse(Map.of()));
   if(user.has("animal.read")){metrics.put("assignedAnimals",count("SELECT COUNT(*) FROM animals a WHERE a.lifecycle_status='ACTIVE' AND EXISTS(SELECT 1 FROM staff_assignments sa JOIN staff_profiles sp ON sp.id=sa.staff_id WHERE sp.user_id=? AND sp.active=TRUE AND sa.ends_at IS NULL AND sa.starts_at<=UTC_TIMESTAMP(6) AND (sa.animal_id=a.id OR sa.enclosure_id IN(SELECT enclosure_id FROM animal_enclosure_history WHERE animal_id=a.id AND exited_at IS NULL)))",user.id()));output.put("assignedAnimals",rows("SELECT a.id,a.name,a.health_status AS healthStatus FROM animals a WHERE a.lifecycle_status='ACTIVE' AND EXISTS(SELECT 1 FROM staff_assignments sa JOIN staff_profiles sp ON sp.id=sa.staff_id WHERE sp.user_id=? AND sp.active=TRUE AND sa.ends_at IS NULL AND (sa.animal_id=a.id OR sa.enclosure_id IN(SELECT enclosure_id FROM animal_enclosure_history WHERE animal_id=a.id AND exited_at IS NULL))) ORDER BY a.name LIMIT 8",user.id()));}
   if(user.has("feeding.complete")||user.has("feeding.write")){metrics.put("pendingFeeding",count("SELECT COUNT(*) FROM feeding_occurrences o JOIN staff_profiles sp ON sp.id=o.assigned_staff_id WHERE sp.user_id=? AND o.status IN('PENDING','MISSED')",user.id()));output.put("feedingTasks",rows("SELECT o.id,a.name AS animalName,o.due_at AS dueAt,o.status FROM feeding_occurrences o JOIN staff_profiles sp ON sp.id=o.assigned_staff_id JOIN animals a ON a.id=o.animal_id WHERE sp.user_id=? AND o.status IN('PENDING','MISSED') ORDER BY o.due_at LIMIT 5",user.id()));}
   if(user.has("health.read"))metrics.put("scheduledVisits",count("SELECT COUNT(*) FROM veterinary_visits v JOIN staff_profiles sp ON sp.id=v.veterinarian_id WHERE sp.user_id=? AND v.status='SCHEDULED'",user.id()));
   if(user.has("medication.administer"))metrics.put("pendingDoses",count("SELECT COUNT(*) FROM treatment_schedules s JOIN staff_profiles sp ON sp.id=s.assigned_staff_id WHERE sp.user_id=? AND s.status='PENDING'",user.id()));
   if(user.has("sos.respond")){metrics.put("assignedSos",count("SELECT COUNT(*) FROM sos_assignments a JOIN staff_profiles sp ON sp.id=a.staff_id WHERE sp.user_id=? AND a.ended_at IS NULL",user.id()));output.put("sosRequests",rows("SELECT s.id,s.reference,s.category,s.status FROM sos_requests s JOIN sos_assignments a ON a.sos_id=s.id JOIN staff_profiles sp ON sp.id=a.staff_id WHERE sp.user_id=? AND a.ended_at IS NULL ORDER BY s.submitted_at LIMIT 5",user.id()));}
   if(user.has("inventory.read"))output.put("inventoryAlerts",rows("SELECT id,message,kind FROM operational_alerts WHERE active=TRUE AND kind IN('LOW_STOCK','EXPIRING_STOCK') ORDER BY created_at DESC LIMIT 5"));
   if(user.has("maintenance.write"))metrics.put("pendingMaintenance",count("SELECT COUNT(*) FROM enclosure_maintenance m JOIN staff_profiles sp ON sp.id=m.assigned_staff_id WHERE sp.user_id=? AND m.status IN('OPEN','IN_PROGRESS')",user.id()));
   
  }else{
   metrics.put("upcomingBookings",count("SELECT COUNT(*) FROM ticket_bookings b JOIN zoo_visit_days d ON d.id=b.visit_day_id WHERE b.visitor_id=? AND b.status='CONFIRMED' AND d.visit_date>=?",user.id(),today));metrics.put("registeredEvents",count("SELECT COUNT(*) FROM event_registrations r JOIN zoo_events e ON e.id=r.event_id WHERE r.visitor_id=? AND r.status='ACTIVE' AND e.ends_at>=UTC_TIMESTAMP(6)",user.id()));
   output.put("upcomingBookings",rows("SELECT b.id,b.reference,d.visit_date AS visitDate,b.visitor_count AS visitorCount,b.payment_status AS paymentStatus FROM ticket_bookings b JOIN zoo_visit_days d ON d.id=b.visit_day_id WHERE b.visitor_id=? AND b.status='CONFIRMED' AND d.visit_date>=? ORDER BY d.visit_date,b.id LIMIT 5",user.id(),today));output.put("bookingHistory",rows("SELECT b.id,b.reference,d.visit_date AS visitDate,b.status,b.payment_status AS paymentStatus FROM ticket_bookings b JOIN zoo_visit_days d ON d.id=b.visit_day_id WHERE b.visitor_id=? ORDER BY b.confirmed_at DESC LIMIT 5",user.id()));output.put("registeredEvents",rows("SELECT e.id,e.title,e.starts_at AS startsAt,r.quantity FROM event_registrations r JOIN zoo_events e ON e.id=r.event_id WHERE r.visitor_id=? AND r.status='ACTIVE' ORDER BY e.starts_at DESC LIMIT 5",user.id()));
  }
  return output;
 }
}
