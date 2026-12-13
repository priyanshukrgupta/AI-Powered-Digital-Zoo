package com.digitalzoo.map;

import com.digitalzoo.audit.AuditService;
import com.digitalzoo.common.*;
import com.digitalzoo.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/map/locations")
public class MapLocationController {
    public record Save(@NotBlank @Size(max=32) String code,@NotBlank @Size(max=120) String name,
            @NotNull @Pattern(regexp="ENTRANCE|EXIT|ENCLOSURE|TOILET|FOOD|FIRST_AID|INFO|OTHER") String kind,
            @NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal x,@NotNull @DecimalMin("0") @DecimalMax("100") BigDecimal y,
            @Size(max=10000) String description,boolean accessible,boolean active,Long version) { }
    private final JdbcTemplate jdbc;private final AuditService audit;
    public MapLocationController(JdbcTemplate jdbc,AuditService audit) { this.jdbc=jdbc;this.audit=audit; }
    @GetMapping public List<Map<String,Object>> list(@RequestParam(defaultValue="") String kind) {
        return jdbc.query("SELECT id,code,name,kind,x,y,description,is_accessible AS `accessible`,active,version FROM zoo_map_locations WHERE active=TRUE AND (?='' OR kind=?) ORDER BY name LIMIT 1000",SqlPage.row(),kind,kind);
    }
    @PostMapping @PreAuthorize("hasRole('ADMIN') and hasAuthority('map.manage')") @Transactional
    @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String,Object> create(@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor) {
        String id=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO zoo_map_locations(id,code,name,kind,x,y,description,is_accessible,active,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,UTC_TIMESTAMP(6),UTC_TIMESTAMP(6))",id,body.code(),body.name(),body.kind(),body.x(),body.y(),body.description(),body.accessible(),body.active());
        audit.record(actor.id(),"MAP_LOCATION_CREATED","MAP","LOCATION",id);return get(id);
    }
    @GetMapping("/{id}") public Map<String,Object> get(@PathVariable String id) { return jdbc.query("SELECT id,code,name,kind,x,y,description,is_accessible AS `accessible`,active,version FROM zoo_map_locations WHERE id=? AND active=TRUE",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Location")); }
    @PutMapping("/{id}") @PreAuthorize("hasRole('ADMIN') and hasAuthority('map.manage')") @Transactional
    public Map<String,Object> update(@PathVariable String id,@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor) {
        if(body.version()==null) throw new ApiException(400,"VERSION_REQUIRED","Reload the record before editing");
        jdbc.queryForList("SELECT id FROM zoo_map_locations WHERE id=? FOR UPDATE",String.class,id).stream().findFirst().orElseThrow(()->ApiException.notFound("Location"));
        if((!body.active()||!body.kind().equals("ENCLOSURE"))&&jdbc.queryForObject("SELECT COUNT(*) FROM enclosures WHERE location_id=? AND active=TRUE",Integer.class,id)>0) throw ApiException.conflict("An active enclosure still uses this enclosure landmark");
        int changed=jdbc.update("UPDATE zoo_map_locations SET code=?,name=?,kind=?,x=?,y=?,description=?,is_accessible=?,active=?,version=version+1,updated_at=UTC_TIMESTAMP(6) WHERE id=? AND version=?",body.code(),body.name(),body.kind(),body.x(),body.y(),body.description(),body.accessible(),body.active(),id,body.version());
        if(changed!=1) throw ApiException.conflict("Location changed or no longer exists; reload before saving");
        audit.record(actor.id(),"MAP_LOCATION_UPDATED","MAP","LOCATION",id);
        return jdbc.query("SELECT id,code,name,kind,x,y,description,is_accessible AS `accessible`,active,version FROM zoo_map_locations WHERE id=?",SqlPage.row(),id).getFirst();
    }
}

