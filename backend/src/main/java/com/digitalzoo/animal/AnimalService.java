package com.digitalzoo.animal;

import com.digitalzoo.animal.persistence.jpa.*;
import com.digitalzoo.enclosure.persistence.jpa.*;
import com.digitalzoo.species.persistence.jpa.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.auth.SessionStore;
import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class AnimalService {
    private final AnimalRepository repository;private final SpeciesRepository species;private final EnclosureRepository enclosures;
    private final JdbcTemplate jdbc;private final ResourceAccess access;private final AuditService audit;private final com.digitalzoo.document.DocumentDelivery documents;
    private final com.digitalzoo.discovery.CountryCatalog countries;
    public AnimalService(AnimalRepository repository,SpeciesRepository species,EnclosureRepository enclosures,JdbcTemplate jdbc,ResourceAccess access,AuditService audit,com.digitalzoo.document.DocumentDelivery documents,com.digitalzoo.discovery.CountryCatalog countries) {
        this.repository=repository;this.species=species;this.enclosures=enclosures;this.jdbc=jdbc;this.access=access;this.audit=audit;this.documents=documents;this.countries=countries;
    }
    @Transactional public String save(String id,AnimalController.Save body,CurrentUser actor) {
        if(id==null&&!access.administrator(actor)) throw ResourceAccess.denied();
        if(id!=null) access.animal(actor,id,"animal.write");
        var animal=id==null?new AnimalEntity():repository.lockById(id).orElseThrow(()->ApiException.notFound("Animal"));
        if(!animal.lifecycleStatus.equals("ACTIVE")) throw ApiException.conflict("Archived animals cannot be edited");
        if(id!=null&&(body.version()==null||body.version()!=animal.version)) throw ApiException.conflict("Animal changed; reload before saving");
        var classification=species.lockById(body.speciesId()).filter(value->value.active).orElseThrow(()->ApiException.notFound("Active species"));
        if(body.birthDate()!=null&&body.estimatedBirthYear()!=null) throw new ApiException(400,"INVALID_BIRTH_DATE","Provide an exact date or an estimated year, not both");
        if(body.birthDate()!=null&&body.birthDate().isAfter(body.registrationDate())) throw new ApiException(400,"INVALID_BIRTH_DATE","Birth date cannot be after arrival date");
        if(!countries.contains(body.originCountry())) throw new ApiException(400,"INVALID_COUNTRY","Choose a listed country of origin");
        if(id!=null&&!animal.speciesId.equals(classification.id)&&jdbc.queryForObject("SELECT COUNT(*) FROM animal_enclosure_history WHERE animal_id=? AND exited_at IS NULL",Integer.class,id)>0) throw ApiException.conflict("Move the animal out of its enclosure before reclassifying its species");
        animal.animalCode=body.animalCode().strip();animal.name=body.name().strip();animal.speciesId=classification.id;animal.gender=body.gender();
        animal.birthDate=body.birthDate();animal.estimatedBirthYear=body.estimatedBirthYear();animal.origin=body.origin();animal.dietNotes=body.dietNotes();
        animal.registrationDate=body.registrationDate();animal.operationalDescription=body.operationalDescription();animal.healthStatus=body.healthStatus();
        animal.originCountry=body.originCountry()==null||body.originCountry().isBlank()?null:body.originCountry();
        repository.saveAndFlush(animal);audit.record(actor.id(),id==null?"ANIMAL_CREATED":"ANIMAL_UPDATED","ANIMAL","ANIMAL",animal.id);return animal.id;
    }
    private String currentEnclosure(String animal) { return jdbc.queryForList("SELECT enclosure_id FROM animal_enclosure_history WHERE animal_id=? AND exited_at IS NULL",String.class,animal).stream().findFirst().orElse(null); }
    private void lockEnclosures(String first,String second) {
        var ids=new TreeSet<String>();if(first!=null) ids.add(first);if(second!=null) ids.add(second);
        ids.forEach(id->enclosures.lockById(id).orElseThrow(()->ApiException.notFound("Enclosure")));
    }
    @Transactional(isolation=Isolation.READ_COMMITTED) public Map<String,Object> move(String id,AnimalController.Movement body,String operation,CurrentUser actor) {
        access.animal(actor,id,"animal.assign");
        if(operation==null||operation.isBlank()||operation.length()>120) throw new ApiException(400,"IDEMPOTENCY_KEY_REQUIRED","Provide a bounded Idempotency-Key");
        byte[] hash=SessionStore.hash(body.enclosureId()+"\n"+body.reason());
        var previous=jdbc.queryForList("SELECT id,request_hash FROM animal_enclosure_history WHERE animal_id=? AND operation_key=?",id,operation);
        if(!previous.isEmpty()) { if(!java.security.MessageDigest.isEqual((byte[])previous.getFirst().get("request_hash"),hash)) throw ApiException.conflict("This operation key belongs to a different movement");return Map.of("historyId",previous.getFirst().get("id"),"alreadyApplied",true); }
        String candidate=currentEnclosure(id);lockEnclosures(candidate,body.enclosureId());
        var animal=repository.lockById(id).orElseThrow(()->ApiException.notFound("Animal"));
        previous=jdbc.queryForList("SELECT id,request_hash FROM animal_enclosure_history WHERE animal_id=? AND operation_key=?",id,operation);
        if(!previous.isEmpty()){if(!java.security.MessageDigest.isEqual((byte[])previous.getFirst().get("request_hash"),hash))throw ApiException.conflict("This operation key belongs to a different movement");return Map.of("historyId",previous.getFirst().get("id"),"alreadyApplied",true);}
        String current=currentEnclosure(id);if(!Objects.equals(candidate,current)) throw ApiException.conflict("Animal placement changed; reload before retrying");
        if(!animal.lifecycleStatus.equals("ACTIVE")) throw ApiException.conflict("Archived animals cannot be moved");
        if(Objects.equals(current,body.enclosureId())) return Map.of("alreadyApplied",true,"enclosureId",current);
        var target=enclosures.findById(body.enclosureId()).orElseThrow();
        if(!target.active||!target.maintenanceStatus.equals("OPEN")) throw ApiException.conflict("The destination enclosure is not open");
        if(jdbc.queryForObject("SELECT COUNT(*) FROM enclosure_species_rules WHERE enclosure_id=? AND species_id=?",Integer.class,target.id,animal.speciesId)!=1) throw ApiException.conflict("This species is not approved for the destination habitat");
        int occupancy=jdbc.queryForObject("SELECT COUNT(*) FROM animal_enclosure_history WHERE enclosure_id=? AND exited_at IS NULL",Integer.class,target.id);
        if(occupancy>=target.maxCapacity) throw ApiException.conflict("The destination enclosure is at capacity");
        jdbc.update("UPDATE animal_enclosure_history SET exited_at=UTC_TIMESTAMP(6) WHERE animal_id=? AND exited_at IS NULL",id);
        String history=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO animal_enclosure_history(id,animal_id,enclosure_id,entered_at,reason,moved_by,operation_key,request_hash) VALUES(?,?,?,UTC_TIMESTAMP(6),?,?,?,?)",history,id,target.id,body.reason(),actor.id(),operation,hash);
        animal.updatedAt=Instant.now();audit.record(actor.id(),"ANIMAL_MOVED","ANIMAL","ANIMAL",id);return Map.of("historyId",history,"enclosureId",target.id,"alreadyApplied",false);
    }
    @Transactional(isolation=Isolation.READ_COMMITTED) public void archive(String id,CurrentUser actor) {
        access.animal(actor,id,"animal.write");String candidate=currentEnclosure(id);lockEnclosures(candidate,null);
        var animal=repository.lockById(id).orElseThrow(()->ApiException.notFound("Animal"));
        if(!Objects.equals(candidate,currentEnclosure(id))) throw ApiException.conflict("Placement changed; reload before archiving");
        if(!animal.lifecycleStatus.equals("ACTIVE")) return;
        jdbc.update("UPDATE animal_enclosure_history SET exited_at=UTC_TIMESTAMP(6) WHERE animal_id=? AND exited_at IS NULL",id);
        jdbc.update("UPDATE staff_assignments SET ends_at=UTC_TIMESTAMP(6) WHERE animal_id=? AND ends_at IS NULL",id);
        jdbc.update("UPDATE feeding_schedules SET active=FALSE,version=version+1 WHERE animal_id=? AND active=TRUE",id);
        jdbc.update("UPDATE feeding_occurrences SET status='CANCELLED' WHERE animal_id=? AND status IN('PENDING','MISSED')",id);
        jdbc.update("UPDATE veterinary_visits SET status='CANCELLED' WHERE animal_id=? AND status='SCHEDULED'",id);
        jdbc.update("UPDATE animal_treatments SET status='CANCELLED',version=version+1 WHERE animal_id=? AND status='ACTIVE'",id);
        jdbc.update("UPDATE treatment_schedules SET status='CANCELLED' WHERE prescription_id IN(SELECT p.id FROM treatment_prescriptions p JOIN animal_treatments t ON t.id=p.treatment_id WHERE t.animal_id=?) AND status IN('PENDING','MISSED')",id);
        animal.lifecycleStatus="ARCHIVED";animal.archivedAt=Instant.now();documents.archiveAnimal(id);audit.record(actor.id(),"ANIMAL_ARCHIVED","ANIMAL","ANIMAL",id);
    }
}
