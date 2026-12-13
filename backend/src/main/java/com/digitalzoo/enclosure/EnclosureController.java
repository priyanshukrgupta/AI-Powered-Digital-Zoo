package com.digitalzoo.enclosure;

import com.digitalzoo.common.*;
import com.digitalzoo.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/enclosures")
public class EnclosureController {
    public record Save(@NotBlank @Size(max=32) String code,@NotBlank @Size(max=120) String name,@NotBlank @Size(max=40) String enclosureType,
            @NotBlank String locationId,@Min(1) @Max(10000) int maxCapacity,@NotBlank @Size(max=10000) String habitatDescription,@Size(max=10000) String environmentRequirements,
            @NotNull @Pattern(regexp="OPEN|RESTRICTED|CLOSED") String maintenanceStatus,boolean active,@NotNull @Size(max=100) Set<String> allowedSpeciesIds,Long version) { }
    private final JdbcTemplate jdbc;private final EnclosureService service;
    public EnclosureController(JdbcTemplate jdbc,EnclosureService service) { this.jdbc=jdbc;this.service=service; }
    public static final String COLUMNS="SELECT e.id,e.code,e.name,e.enclosure_type AS enclosureType,e.location_id AS locationId,e.max_capacity AS maxCapacity,e.habitat_description AS habitatDescription,e.environment_requirements AS environmentRequirements,e.maintenance_status AS maintenanceStatus,e.active,e.version,l.x,l.y,(SELECT COUNT(*) FROM animal_enclosure_history h WHERE h.enclosure_id=e.id AND h.exited_at IS NULL) AS occupancy";
    @GetMapping public SqlPage list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String search) {
        if(search.length()>120) throw new ApiException(400,"INVALID_SEARCH","Search is too long");
        return SqlPage.query(jdbc,COLUMNS," FROM enclosures e JOIN zoo_map_locations l ON l.id=e.location_id WHERE e.active=TRUE AND e.name LIKE ?","e.name,e.id",page,size,"%"+search+"%");
    }
    @GetMapping("/{id}") public Map<String,Object> get(@PathVariable String id) {
        var value=jdbc.query(COLUMNS+" FROM enclosures e JOIN zoo_map_locations l ON l.id=e.location_id WHERE e.id=?",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Enclosure"));
        value.put("allowedSpeciesIds",jdbc.queryForList("SELECT species_id FROM enclosure_species_rules WHERE enclosure_id=?",String.class,id));return value;
    }
    @PostMapping @PreAuthorize("hasRole('ADMIN') and hasAuthority('enclosure.write')") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String,Object> create(@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor) { return get(service.save(null,body,actor.id())); }
    @PutMapping("/{id}") @PreAuthorize("hasRole('ADMIN') and hasAuthority('enclosure.write')")
    public Map<String,Object> update(@PathVariable String id,@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor) { return get(service.save(id,body,actor.id())); }
}
