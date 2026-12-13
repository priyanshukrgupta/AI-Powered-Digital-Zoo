package com.digitalzoo.species;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.*;
import com.digitalzoo.species.persistence.jpa.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SpeciesService {
    private final SpeciesRepository repository;private final AuditService audit;private final JdbcTemplate jdbc;
    public SpeciesService(SpeciesRepository repository,AuditService audit,JdbcTemplate jdbc) { this.repository=repository;this.audit=audit;this.jdbc=jdbc; }
    @Transactional public String save(String id,SpeciesController.Save body,String actor) {
        var value=id==null?new SpeciesEntity():repository.lockById(id).orElseThrow(()->ApiException.notFound("Species"));
        if(id!=null&&(body.version()==null||body.version()!=value.version)) throw ApiException.conflict("Species changed; reload before saving");
        if(!body.active()&&id!=null&&jdbc.queryForObject("SELECT COUNT(*) FROM animals WHERE species_id=? AND lifecycle_status='ACTIVE'",Integer.class,id)>0) throw ApiException.conflict("Active animals still reference this species");
        value.speciesCode=body.speciesCode().strip();value.commonName=body.commonName().strip();value.scientificName=body.scientificName().strip();
        value.category=body.category();value.dietType=body.dietType();value.conservationStatus=body.conservationStatus();value.description=body.description();value.active=body.active();
        repository.saveAndFlush(value);audit.record(actor,id==null?"SPECIES_CREATED":"SPECIES_UPDATED","SPECIES","SPECIES",value.id);return value.id;
    }
}
