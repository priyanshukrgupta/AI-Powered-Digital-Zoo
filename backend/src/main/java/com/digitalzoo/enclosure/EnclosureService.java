package com.digitalzoo.enclosure;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.*;
import com.digitalzoo.enclosure.persistence.jpa.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.*;

@Service
public class EnclosureService {
    private final EnclosureRepository repository;private final JdbcTemplate jdbc;private final AuditService audit;
    public EnclosureService(EnclosureRepository repository,JdbcTemplate jdbc,AuditService audit) { this.repository=repository;this.jdbc=jdbc;this.audit=audit; }
    public int occupancy(String id) { return jdbc.queryForObject("SELECT COUNT(*) FROM animal_enclosure_history WHERE enclosure_id=? AND exited_at IS NULL",Integer.class,id); }
    @Transactional(isolation=Isolation.READ_COMMITTED) public String save(String id,EnclosureController.Save body,String actor) {
        var enclosure=id==null?new EnclosureEntity():repository.lockById(id).orElseThrow(()->ApiException.notFound("Enclosure"));
        if(id!=null&&(body.version()==null||body.version()!=enclosure.version)) throw ApiException.conflict("Enclosure changed; reload before saving");
        if(jdbc.queryForList("SELECT id FROM zoo_map_locations WHERE id=? AND active=TRUE AND kind='ENCLOSURE' FOR UPDATE",String.class,body.locationId()).isEmpty()) throw new ApiException(400,"INVALID_LOCATION","Select an active enclosure map landmark");
        int count=id==null?0:occupancy(id);
        if(body.maxCapacity()<count||(!body.active()&&count>0)) throw ApiException.conflict("Move animals before reducing capacity below occupancy or archiving the enclosure");
        Set<String> species=body.allowedSpeciesIds();
        if(!species.isEmpty()) {
            String marks=String.join(",",Collections.nCopies(species.size(),"?"));
            if(jdbc.queryForObject("SELECT COUNT(*) FROM species WHERE active=TRUE AND id IN ("+marks+")",Integer.class,species.toArray())!=species.size()) throw new ApiException(400,"INVALID_SPECIES","Select existing active species");
        }
        if(id!=null) {
            var occupants=jdbc.queryForList("SELECT DISTINCT a.species_id FROM animals a JOIN animal_enclosure_history h ON h.animal_id=a.id WHERE h.enclosure_id=? AND h.exited_at IS NULL",String.class,id);
            if(!species.containsAll(occupants)) throw ApiException.conflict("Allowed species cannot exclude current occupants");
        }
        enclosure.code=body.code().strip();enclosure.name=body.name().strip();enclosure.enclosureType=body.enclosureType();enclosure.locationId=body.locationId();
        enclosure.maxCapacity=body.maxCapacity();enclosure.habitatDescription=body.habitatDescription();enclosure.environmentRequirements=body.environmentRequirements();
        enclosure.maintenanceStatus=body.maintenanceStatus();enclosure.active=body.active();repository.saveAndFlush(enclosure);
        jdbc.update("DELETE FROM enclosure_species_rules WHERE enclosure_id=?",enclosure.id);
        for(String speciesId:species) jdbc.update("INSERT INTO enclosure_species_rules(enclosure_id,species_id) VALUES(?,?)",enclosure.id,speciesId);
        if(!body.active()) jdbc.update("UPDATE staff_assignments SET ends_at=UTC_TIMESTAMP(6) WHERE enclosure_id=? AND ends_at IS NULL",enclosure.id);
        audit.record(actor,id==null?"ENCLOSURE_CREATED":"ENCLOSURE_UPDATED","ENCLOSURE","ENCLOSURE",enclosure.id);return enclosure.id;
    }
}
