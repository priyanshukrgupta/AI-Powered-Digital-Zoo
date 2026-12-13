package com.digitalzoo.discovery;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.auth.SessionStore;
import com.digitalzoo.common.*;
import com.digitalzoo.security.CurrentUser;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AdoptionService {
    private final JdbcTemplate sql;private final AuditService audit;private final Clock clock;private final ZoneId zone;
    public AdoptionService(JdbcTemplate sql,AuditService audit,Clock clock,@Value("${app.tickets.timezone:Asia/Kolkata}") String timezone) {
        this.sql=sql;this.audit=audit;this.clock=clock;zone=ZoneId.of(timezone);
    }
    private LocalDate today() { return LocalDate.now(clock.withZone(zone)); }
    private void operation(String key) {
        if(key==null||key.isBlank()||key.length()>120) throw new ApiException(400,"IDEMPOTENCY_KEY_REQUIRED","Provide an Idempotency-Key of at most 120 characters");
    }
    private void activeAnimal(String id) {
        var animals=sql.queryForList("SELECT lifecycle_status FROM animals WHERE id=? FOR UPDATE",String.class,id);
        if(animals.isEmpty()||!animals.getFirst().equals("ACTIVE")) throw ApiException.notFound("Active animal");
    }
    private Map<String,Object> locked(String id) {
        return sql.query("SELECT * FROM animal_adoptions WHERE id=? FOR UPDATE",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Adoption"));
    }
    private void version(Map<String,Object> row,long expected) {
        if(((Number)row.get("version")).longValue()!=expected) throw ApiException.conflict("Adoption changed; reload before saving");
    }
    private void sameRequest(byte[] expected,Object actual) {
        if(!java.security.MessageDigest.isEqual(expected,(byte[])actual)) throw ApiException.conflict("This operation key was already used for a different request");
    }

    @Transactional public String request(CurrentUser actor,AdoptionController.Request body,String key) {
        operation(key);
        sql.queryForObject("SELECT id FROM users WHERE id=? FOR UPDATE",String.class,actor.id());
        BigDecimal amount=body.supportAmount().setScale(2);
        byte[] hash=SessionStore.hash(body.animalId()+"\n"+body.durationMonths()+"\n"+amount+"\n"+Objects.toString(body.notes(),""));
        var previous=sql.queryForList("SELECT id,request_hash FROM animal_adoptions WHERE visitor_id=? AND operation_key=?",actor.id(),key);
        if(!previous.isEmpty()) { sameRequest(hash,previous.getFirst().get("request_hash"));return (String)previous.getFirst().get("id"); }
        activeAnimal(body.animalId());
        if(sql.queryForObject("SELECT COUNT(*) FROM animal_adoptions WHERE visitor_id=? AND animal_id=? AND status IN('PENDING','ACTIVE')",Integer.class,actor.id(),body.animalId())>0) {
            throw ApiException.conflict("You already have a pending or active adoption for this animal");
        }
        String id=UUID.randomUUID().toString();
        sql.update("INSERT INTO animal_adoptions(id,animal_id,visitor_id,adopter_name,adopter_email,duration_months,support_amount,currency,notes,created_at,updated_at,operation_key,request_hash) VALUES(?,?,?,?,?,?,?,'INR',?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6),?,?)",id,body.animalId(),actor.id(),actor.displayName(),actor.email(),body.durationMonths(),amount,body.notes(),key,hash);
        audit.record(actor.id(),"ADOPTION_REQUESTED","ADOPTION","ADOPTION",id);return id;
    }

    @Transactional public void review(String id,CurrentUser actor,AdoptionController.Review body) {
        var row=locked(id);version(row,body.version());String current=(String)row.get("status");
        boolean allowed=current.equals("PENDING")&&Set.of("ACTIVE","REJECTED").contains(body.status())
            ||current.equals("ACTIVE")&&Set.of("COMPLETED","CANCELLED").contains(body.status());
        if(!allowed) throw ApiException.conflict("This adoption transition is unavailable");
        if(body.status().equals("ACTIVE")) {
            activeAnimal((String)row.get("animal_id"));
            LocalDate start=today(),end=start.plusMonths(((Number)row.get("duration_months")).intValue());
            sql.update("UPDATE animal_adoptions SET certificate_number=?,starts_on=?,ends_on=? WHERE id=?","ADOPT-"+UUID.randomUUID().toString().toUpperCase(Locale.ROOT),start,end,id);
        }
        if(body.status().equals("COMPLETED")&&today().isBefore((LocalDate)row.get("ends_on"))) throw ApiException.conflict("The recorded adoption term has not ended");
        sql.update("UPDATE animal_adoptions SET status=?,review_note=?,reviewed_by=?,reviewed_at=UTC_TIMESTAMP(6),updated_at=UTC_TIMESTAMP(6),version=version+1 WHERE id=?",body.status(),body.note(),actor.id(),id);
        audit.record(actor.id(),"ADOPTION_"+body.status(),"ADOPTION","ADOPTION",id);
    }

    @Transactional public void cancel(String id,CurrentUser actor,long expected) {
        var row=locked(id);
        if(!row.get("visitor_id").equals(actor.id())) throw ApiException.notFound("Adoption");
        version(row,expected);
        if(!Set.of("PENDING","ACTIVE").contains(row.get("status"))) throw ApiException.conflict("This adoption can no longer be cancelled");
        sql.update("UPDATE animal_adoptions SET status='CANCELLED',updated_at=UTC_TIMESTAMP(6),version=version+1 WHERE id=?",id);
        audit.record(actor.id(),"ADOPTION_CANCELLED","ADOPTION","ADOPTION",id);
    }

    @Transactional public String payment(String id,CurrentUser actor,AdoptionController.Payment body,String key) {
        operation(key);var adoption=locked(id);BigDecimal amount=body.amount().setScale(2);
        byte[] hash=SessionStore.hash(body.entryType()+"\n"+amount+"\n"+Objects.toString(body.collectionId(),""));
        var prior=sql.queryForList("SELECT id,request_hash FROM adoption_payments WHERE adoption_id=? AND operation_key=?",id,key);
        if(!prior.isEmpty()) { sameRequest(hash,prior.getFirst().get("request_hash"));return (String)prior.getFirst().get("id"); }
        BigDecimal collected=sql.queryForObject("SELECT COALESCE(SUM(CASE WHEN entry_type='COLLECTION' THEN amount ELSE -amount END),0) FROM adoption_payments WHERE adoption_id=?",BigDecimal.class,id);
        if(body.entryType().equals("COLLECTION")) {
            if(!adoption.get("status").equals("ACTIVE")||body.collectionId()!=null) throw ApiException.conflict("Record collections for active adoptions");
            if(collected.add(amount).compareTo((BigDecimal)adoption.get("support_amount"))>0) throw ApiException.conflict("Collection exceeds the recorded support pledge");
        } else {
            if(!Set.of("CANCELLED","REJECTED").contains(adoption.get("status"))||body.collectionId()==null) throw ApiException.conflict("Refunds require a cancelled adoption and an actual collection");
            var collection=sql.queryForList("SELECT amount FROM adoption_payments WHERE id=? AND adoption_id=? AND entry_type='COLLECTION'",body.collectionId(),id);
            if(collection.isEmpty()) throw ApiException.notFound("Collection");
            BigDecimal refunded=sql.queryForObject("SELECT COALESCE(SUM(amount),0) FROM adoption_payments WHERE collection_id=? AND entry_type='REFUND'",BigDecimal.class,body.collectionId());
            if(amount.compareTo(collected)>0||amount.add(refunded).compareTo((BigDecimal)collection.getFirst().get("amount"))>0) throw ApiException.conflict("Refund exceeds the remaining actual collection");
        }
        String payment=UUID.randomUUID().toString();
        sql.update("INSERT INTO adoption_payments(id,adoption_id,entry_type,amount,currency,collection_id,recorded_by,occurred_at,operation_key,request_hash) VALUES(?,?,?,?,?,?,?,UTC_TIMESTAMP(6),?,?)",payment,id,body.entryType(),amount,adoption.get("currency"),body.collectionId(),actor.id(),key,hash);
        sql.update("UPDATE animal_adoptions SET updated_at=UTC_TIMESTAMP(6),version=version+1 WHERE id=?",id);
        audit.record(actor.id(),"ADOPTION_CASH_"+body.entryType(),"ADOPTION","ADOPTION",id);return payment;
    }
}
