package com.digitalzoo.discovery;

import com.digitalzoo.animal.*;
import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.ApiException;
import com.digitalzoo.document.*;
import com.digitalzoo.enclosure.*;
import com.digitalzoo.map.*;
import com.digitalzoo.security.CurrentUser;
import com.digitalzoo.species.*;
import com.digitalzoo.user.persistence.jpa.RoleRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import java.io.IOException;
import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.*;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/admin/reference-collection")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('animal.write') and hasAuthority('species.write') and hasAuthority('enclosure.write') and hasAuthority('map.manage') and hasAuthority('educational.write')")
public class ReferenceCollectionController {
    public record Animal(String code,String name,String speciesCode,String commonName,String scientificName,String category,String diet,String gender,int age,String country,String habitat,String habitatType,int capacity,int x,int y,String asset,String description) { }
    private final List<Animal> collection;
    private final JdbcTemplate sql;private final RoleRepository roles;private final SpeciesService species;private final AnimalService animals;
    private final EnclosureService enclosures;private final MapLocationController locations;private final MapPathController paths;private final EducationController education;private final AuditService audit;
    private final EntityManager entities;

    public ReferenceCollectionController(ObjectMapper json,JdbcTemplate sql,RoleRepository roles,SpeciesService species,AnimalService animals,EnclosureService enclosures,MapLocationController locations,MapPathController paths,EducationController education,AuditService audit,EntityManager entities) throws IOException {
        this.sql=sql;this.roles=roles;this.species=species;this.animals=animals;this.enclosures=enclosures;this.locations=locations;this.paths=paths;this.education=education;this.audit=audit;this.entities=entities;
        try(var input=new ClassPathResource("reference/animals.json").getInputStream()) { collection=json.readValue(input,new TypeReference<>() { }); }
    }
    @GetMapping public Map<String,Object> preview() { return Map.of("animals",collection,"species",collection.stream().map(Animal::speciesCode).distinct().count(),"photos",3,"label","Reference demonstration collection"); }

    private String classification(Animal animal,CurrentUser actor) {
        var existing=sql.queryForList("SELECT id,active FROM species WHERE scientific_name=?",animal.scientificName());
        if(!existing.isEmpty()) {
            if(!Boolean.TRUE.equals(existing.getFirst().get("active"))) throw ApiException.conflict("An existing species is inactive; review it before importing "+animal.commonName());
            return (String)existing.getFirst().get("id");
        }
        String id=species.save(null,new SpeciesController.Save("REF-"+animal.speciesCode(),animal.commonName(),animal.scientificName(),animal.category(),animal.diet(),"NE","Reference demonstration classification; review against the zoo's own records.",true,null),actor.id());
        entities.find(com.digitalzoo.species.persistence.jpa.SpeciesEntity.class,id).isDemo=true;
        entities.flush();return id;
    }
    private String location(String code,String name,String kind,int x,int y,CurrentUser actor) {
        var existing=sql.queryForList("SELECT id,description FROM zoo_map_locations WHERE code=?",code);
        if(!existing.isEmpty()) {
            if(!Objects.toString(existing.getFirst().get("description"),"").startsWith("Reference demonstration")) throw ApiException.conflict("A reference location code is already in use");
            return (String)existing.getFirst().get("id");
        }
        return (String)locations.create(new MapLocationController.Save(code,name,kind,BigDecimal.valueOf(x),BigDecimal.valueOf(y),"Reference demonstration layout for the college project.",true,true,null),actor).get("id");
    }
    private String habitat(Animal animal,String classification,String entrance,CurrentUser actor) {
        String code="REF-"+animal.speciesCode();
        var existing=sql.queryForList("SELECT id,is_demo FROM enclosures WHERE code=?",code);
        if(!existing.isEmpty()) {
            if(!Boolean.TRUE.equals(existing.getFirst().get("is_demo"))) throw ApiException.conflict("A reference enclosure code is already in use");
            return (String)existing.getFirst().get("id");
        }
        String marker=location(code,animal.habitat(),"ENCLOSURE",animal.x(),animal.y(),actor);
        String habitat=enclosures.save(null,new EnclosureController.Save(code,animal.habitat(),animal.habitatType(),marker,animal.capacity(),"Reference demonstration habitat.","", "OPEN",true,Set.of(classification),null),actor.id());
        entities.find(com.digitalzoo.enclosure.persistence.jpa.EnclosureEntity.class,habitat).isDemo=true;
        entities.flush();
        paths.create(new MapPathController.Save(entrance,marker,BigDecimal.valueOf(100),true,true,null),actor);
        return habitat;
    }

    @PostMapping @Transactional(isolation=Isolation.READ_COMMITTED)
    public Map<String,Object> importCollection(@AuthenticationPrincipal CurrentUser actor) {
        roles.lockAdministration();int created=0;List<String> ids=new ArrayList<>();
        LocalDate today=LocalDate.now(ZoneId.of("Asia/Kolkata"));String entrance=null;
        for(var reference:collection) {
            String code="REF-"+reference.code();
            var existing=sql.queryForList("SELECT id,is_demo FROM animals WHERE animal_code=?",code);
            if(!existing.isEmpty()) {
                if(!Boolean.TRUE.equals(existing.getFirst().get("is_demo"))) throw ApiException.conflict("A reference animal code is already in use");
                ids.add((String)existing.getFirst().get("id"));continue;
            }
            if(entrance==null) entrance=location("REF-ENTRANCE","Reference collection entrance","ENTRANCE",10,85,actor);
            String classification=classification(reference,actor),habitat=habitat(reference,classification,entrance,actor);
            String id=animals.save(null,new AnimalController.Save(code,reference.name(),classification,reference.gender(),null,today.getYear()-reference.age(),today,reference.country(),"Reference demonstration record.",reference.description(),"HEALTHY",null,reference.country()),actor);
            var entity=entities.find(com.digitalzoo.animal.persistence.jpa.AnimalEntity.class,id);
            entity.isDemo=true;entity.referenceAsset=reference.asset();entities.flush();
            animals.move(id,new AnimalController.Movement(habitat,"Reference collection demonstration placement"),"reference-placement-"+reference.code(),actor);
            education.save(id,new EducationController.Save(Map.of("en",new EducationController.Language(reference.name()+" — "+reference.commonName(),reference.description(),List.of())),"Imported from the user-supplied reference project as clearly marked demonstration content. Conservation classifications and exact birthdays await operator review.",0L),"reference-education-"+reference.code(),actor);
            ids.add(id);created++;
        }
        if(created>0) audit.record(actor.id(),"REFERENCE_COLLECTION_IMPORTED","ANIMAL","REFERENCE_COLLECTION","supplied-reference-v1");
        return Map.of("createdAnimals",created,"animals",ids,"message","Reference demonstration collection is ready. Existing reference records were reused.");
    }
}
