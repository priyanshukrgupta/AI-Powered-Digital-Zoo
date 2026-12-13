package com.digitalzoo.map;
import com.digitalzoo.common.*;
import com.digitalzoo.audit.AuditService;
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

@RestController @RequestMapping("/api/v1/map/paths")
public class MapPathController {
 public record Save(@NotBlank String fromLocationId,@NotBlank String toLocationId,@NotNull @DecimalMin(value="0",inclusive=false) @DecimalMax("100000") BigDecimal lengthMeters,boolean accessible,boolean active,Long version){}
 private final JdbcTemplate sql;private final AuditService audit;
 public MapPathController(JdbcTemplate sql,AuditService audit){this.sql=sql;this.audit=audit;}
 private static final String COLUMNS="SELECT id,from_location_id AS fromLocationId,to_location_id AS toLocationId,length_meters AS lengthMeters,is_accessible AS `accessible`,active,version";
 @GetMapping public List<Map<String,Object>> list(){return sql.query(COLUMNS+" FROM zoo_map_paths WHERE active=TRUE ORDER BY id LIMIT 5000",SqlPage.row());}
 @GetMapping("/{id}") public Map<String,Object> get(@PathVariable String id){return sql.query(COLUMNS+" FROM zoo_map_paths WHERE id=?",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Map path"));}
 private void validate(Save body){if(body.fromLocationId().equals(body.toLocationId()))throw new ApiException(400,"INVALID_PATH","Choose two different landmarks");if(sql.queryForObject("SELECT COUNT(*) FROM zoo_map_locations WHERE id IN(?,?) AND active=TRUE",Integer.class,body.fromLocationId(),body.toLocationId())!=2)throw ApiException.notFound("Active landmarks");}
 @PostMapping @PreAuthorize("hasRole('ADMIN') and hasAuthority('map.manage')") @Transactional @ResponseStatus(org.springframework.http.HttpStatus.CREATED) public Map<String,Object> create(@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor){validate(body);String id=UUID.randomUUID().toString();sql.update("INSERT INTO zoo_map_paths(id,from_location_id,to_location_id,length_meters,is_accessible,active) VALUES(?,?,?,?,?,?)",id,body.fromLocationId(),body.toLocationId(),body.lengthMeters(),body.accessible(),body.active());audit.record(actor.id(),"MAP_PATH_CREATED","MAP","PATH",id);return get(id);}
 @PutMapping("/{id}") @PreAuthorize("hasRole('ADMIN') and hasAuthority('map.manage')") @Transactional public Map<String,Object> update(@PathVariable String id,@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor){validate(body);if(body.version()==null||sql.update("UPDATE zoo_map_paths SET from_location_id=?,to_location_id=?,length_meters=?,is_accessible=?,active=?,version=version+1 WHERE id=? AND version=?",body.fromLocationId(),body.toLocationId(),body.lengthMeters(),body.accessible(),body.active(),id,body.version())!=1)throw ApiException.conflict("Path changed; reload before saving");audit.record(actor.id(),"MAP_PATH_UPDATED","MAP","PATH",id);return get(id);}
}
