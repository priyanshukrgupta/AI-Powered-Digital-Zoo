package com.digitalzoo.health;

import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.inventory.InventoryService;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HealthService {
    private final JdbcTemplate sql;private final ResourceAccess access;private final AuditService audit;private final InventoryService stock;
    public HealthService(JdbcTemplate sql,ResourceAccess access,AuditService audit,InventoryService stock) { this.sql=sql;this.access=access;this.audit=audit;this.stock=stock; }
    public void clinician(CurrentUser actor,String animal) {
        access.animal(actor,animal,"health.write");if(!access.administrator(actor)&&sql.queryForObject("SELECT COUNT(*) FROM staff_profiles WHERE user_id=? AND designation='VETERINARIAN' AND active=TRUE",Integer.class,actor.id())!=1) throw ResourceAccess.denied();
    }
    public void activeAnimal(String animal) { sql.queryForList("SELECT id FROM animals WHERE id=? AND lifecycle_status='ACTIVE' FOR UPDATE",String.class,animal).stream().findFirst().orElseThrow(()->ApiException.notFound("Active animal")); }
    @Transactional public String record(String id,HealthController.Record body,CurrentUser actor) {
        clinician(actor,body.animalId());activeAnimal(body.animalId());
        if(body.recordType().equals("VACCINATION")&&(body.vaccineName()==null||body.vaccineName().isBlank())) throw new ApiException(400,"VACCINE_REQUIRED","Vaccination records require a vaccine name");
        if(body.recordType().equals("WEIGHT")&&body.weightKg()==null) throw new ApiException(400,"WEIGHT_REQUIRED","Weight records require a measured weight");
        if(id==null) { id=UUID.randomUUID().toString();sql.update("INSERT INTO animal_health_records(id,animal_id,record_type,observed_at,recorded_by,weight_kg,temperature_c,observation,symptoms,diagnosis,health_status,follow_up_at,vaccine_name,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",id,body.animalId(),body.recordType(),java.sql.Timestamp.from(body.observedAt()),actor.id(),body.weightKg(),body.temperatureC(),body.observation(),body.symptoms(),body.diagnosis(),body.healthStatus(),body.followUpAt()==null?null:java.sql.Timestamp.from(body.followUpAt()),body.vaccineName()); }
        else if(body.version()==null||sql.update("UPDATE animal_health_records SET record_type=?,observed_at=?,weight_kg=?,temperature_c=?,observation=?,symptoms=?,diagnosis=?,health_status=?,follow_up_at=?,vaccine_name=?,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND animal_id=? AND version=?",body.recordType(),java.sql.Timestamp.from(body.observedAt()),body.weightKg(),body.temperatureC(),body.observation(),body.symptoms(),body.diagnosis(),body.healthStatus(),body.followUpAt()==null?null:java.sql.Timestamp.from(body.followUpAt()),body.vaccineName(),id,body.animalId(),body.version())!=1) throw ApiException.conflict("Medical record changed or belongs to another animal");
        // Historical corrections do not overwrite a newer observation's current animal state.
        String latest=sql.queryForObject("SELECT health_status FROM animal_health_records WHERE animal_id=? ORDER BY observed_at DESC,created_at DESC,id DESC LIMIT 1",String.class,body.animalId());
        sql.update("UPDATE animals SET health_status=?,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=?",latest,body.animalId());
        audit.record(actor.id(),body.version()==null?"HEALTH_RECORDED":"HEALTH_CORRECTED","HEALTH","HEALTH_RECORD",id);return id;
    }
    public String veterinarian(String staff,String animal) {
        if(sql.queryForObject("SELECT COUNT(*) FROM staff_profiles s JOIN users u ON u.id=s.user_id WHERE s.id=? AND s.designation='VETERINARIAN' AND s.active=TRUE AND u.status='ACTIVE'",Integer.class,staff)!=1) throw new ApiException(400,"INVALID_VETERINARIAN","Choose an active veterinarian");return staff;
    }
    @Transactional public String treatment(HealthController.Treatment body,CurrentUser actor) {
        clinician(actor,body.animalId());activeAnimal(body.animalId());veterinarian(body.veterinarianId(),body.animalId());
        if(sql.queryForObject("SELECT COUNT(*) FROM animal_health_records WHERE id=? AND animal_id=?",Integer.class,body.healthRecordId(),body.animalId())!=1) throw new ApiException(400,"HEALTH_RECORD_MISMATCH","The health record must concern this animal");
        if(body.endsOn()!=null&&body.endsOn().isBefore(body.startsOn())) throw new ApiException(400,"INVALID_DATES","Treatment end must follow start");
        String id=UUID.randomUUID().toString();sql.update("INSERT INTO animal_treatments(id,animal_id,health_record_id,veterinarian_id,diagnosis,treatment_plan,starts_on,ends_on,created_at) VALUES(?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",id,body.animalId(),body.healthRecordId(),body.veterinarianId(),body.diagnosis(),body.treatmentPlan(),body.startsOn(),body.endsOn());audit.record(actor.id(),"TREATMENT_CREATED","HEALTH","TREATMENT",id);return id;
    }
    @Transactional public String prescription(String treatment,HealthController.Prescription body,CurrentUser actor) {
        String animal=sql.queryForList("SELECT animal_id FROM animal_treatments WHERE id=? AND status='ACTIVE' FOR UPDATE",String.class,treatment).stream().findFirst().orElseThrow(()->ApiException.notFound("Active treatment"));clinician(actor,animal);
        if(sql.queryForObject("SELECT COUNT(*) FROM inventory_items WHERE id=? AND kind='MEDICINE' AND active=TRUE",Integer.class,body.medicationId())!=1) throw new ApiException(400,"INVALID_MEDICINE","Choose an active medicine item");
        String id=UUID.randomUUID().toString();sql.update("INSERT INTO treatment_prescriptions(id,treatment_id,medication_id,dose_quantity,route,frequency_notes,instructions) VALUES(?,?,?,?,?,?,?)",id,treatment,body.medicationId(),body.doseQuantity(),body.route(),body.frequencyNotes(),body.instructions());
        for(var due:body.doses()) {
            String user=sql.queryForList("SELECT s.user_id FROM staff_profiles s JOIN users u ON u.id=s.user_id WHERE s.id=? AND s.active=TRUE AND u.status='ACTIVE'",String.class,due.assignedStaffId()).stream().findFirst().orElseThrow(()->ApiException.notFound("Active staff"));
            if(sql.queryForObject("SELECT COUNT(*) FROM user_permissions up JOIN permissions p ON p.id=up.permission_id WHERE up.user_id=? AND p.code='medication.administer'",Integer.class,user)==0&&sql.queryForObject("SELECT COUNT(*) FROM user_roles ur JOIN role_permissions rp ON rp.role_id=ur.role_id JOIN permissions p ON p.id=rp.permission_id WHERE ur.user_id=? AND p.code='medication.administer'",Integer.class,user)==0) throw new ApiException(400,"MISSING_MEDICATION_GRANT","Dose assignee requires medication administration permission");
            sql.update("INSERT INTO treatment_schedules(id,prescription_id,due_at,assigned_staff_id) VALUES(?,?,?,?)",UUID.randomUUID().toString(),id,java.sql.Timestamp.from(due.dueAt()),due.assignedStaffId());
        }
        audit.record(actor.id(),"PRESCRIPTION_CREATED","HEALTH","PRESCRIPTION",id);return id;
    }
    @Transactional public String administer(String schedule,HealthController.Administration body,CurrentUser actor) {
        var row=sql.queryForList("SELECT s.status,s.due_at,p.dose_quantity,p.medication_id,t.animal_id,t.status AS treatment_status,sp.user_id FROM treatment_schedules s JOIN treatment_prescriptions p ON p.id=s.prescription_id JOIN animal_treatments t ON t.id=p.treatment_id JOIN staff_profiles sp ON sp.id=s.assigned_staff_id WHERE s.id=? FOR UPDATE",schedule).stream().findFirst().orElseThrow(()->ApiException.notFound("Dose"));
        String animal=row.get("animal_id").toString();access.animal(actor,animal,"medication.administer");if(!access.administrator(actor)&&!actor.id().equals(row.get("user_id"))) throw ResourceAccess.denied();
        if(!row.get("status").equals("PENDING")||!row.get("treatment_status").equals("ACTIVE")) throw ApiException.conflict("Dose or treatment is no longer pending");
        java.time.Instant due=((java.time.LocalDateTime)row.get("due_at")).toInstant(java.time.ZoneOffset.UTC);if(due.isAfter(java.time.Instant.now().plusSeconds(3600))) throw ApiException.conflict("This dose is not due within the next hour");
        String id=UUID.randomUUID().toString();java.math.BigDecimal dose=(java.math.BigDecimal)row.get("dose_quantity");var allocations=stock.consume(row.get("medication_id").toString(),dose,"DISPENSE",schedule,actor.id());
        sql.update("INSERT INTO treatment_administrations(id,schedule_id,administered_by,administered_at,quantity,notes) VALUES(?,?,?,UTC_TIMESTAMP(6),?,?)",id,schedule,actor.id(),dose,body.notes());
        for(var allocation:allocations) sql.update("INSERT INTO treatment_administration_stock(administration_id,stock_transaction_id,quantity) VALUES(?,?,?)",id,allocation.transactionId(),allocation.quantity());
        sql.update("UPDATE treatment_schedules SET status='ADMINISTERED' WHERE id=?",schedule);audit.record(actor.id(),"MEDICATION_ADMINISTERED","HEALTH","ADMINISTRATION",id);return id;
    }
}
