package com.digitalzoo.animal;

import com.digitalzoo.common.*;
import com.digitalzoo.security.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.time.LocalDate;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class AnimalController {
    public record Save(@NotBlank @Size(max=32) String animalCode,@NotBlank @Size(max=120) String name,@NotBlank String speciesId,
            @NotNull @Pattern(regexp="MALE|FEMALE|UNKNOWN") String gender,@PastOrPresent LocalDate birthDate,@Min(1800) @Max(2200) Integer estimatedBirthYear,
            @NotNull @PastOrPresent LocalDate registrationDate,@Size(max=255) String origin,@Size(max=10000) String dietNotes,@Size(max=10000) String operationalDescription,
            @NotNull @Pattern(regexp="HEALTHY|UNDER_OBSERVATION|ILL|QUARANTINED|RECOVERING") String healthStatus,Long version,@Size(max=80) String originCountry) { }
    public record Movement(@NotBlank String enclosureId,@NotBlank @Size(max=500) String reason) { }
    private final JdbcTemplate jdbc;private final AnimalService service;private final ResourceAccess access;
    public AnimalController(JdbcTemplate jdbc,AnimalService service,ResourceAccess access) { this.jdbc=jdbc;this.service=service;this.access=access; }
    public static final String PUBLIC_COLUMNS="SELECT a.id,a.animal_code AS animalCode,a.name,a.species_id AS speciesId,a.gender,a.birth_date AS birthDate,a.estimated_birth_year AS estimatedBirthYear,a.registration_date AS registrationDate,a.lifecycle_status AS lifecycleStatus,a.is_demo AS isDemo,a.origin_country AS originCountry,a.version,s.common_name AS commonName,s.scientific_name AS scientificName,s.category,s.conservation_status AS conservationStatus,s.diet_type AS dietType,h.enclosure_id AS enclosureId,e.name AS enclosureName";
    public static final String JOINS=" FROM animals a JOIN species s ON s.id=a.species_id LEFT JOIN animal_enclosure_history h ON h.animal_id=a.id AND h.exited_at IS NULL LEFT JOIN enclosures e ON e.id=h.enclosure_id";
    @GetMapping("/animals") public SqlPage list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,
            @RequestParam(defaultValue="") String search,@RequestParam(defaultValue="") String speciesId,@RequestParam(defaultValue="") String category,@RequestParam(defaultValue="name") String sort,@RequestParam(defaultValue="") String conservationStatus) {
        if(search.length()>120||speciesId.length()>36||category.length()>32) throw new ApiException(400,"INVALID_FILTER","Search or filter is too long");
        if(!conservationStatus.isEmpty()&&!Set.of("NE","DD","LC","NT","VU","EN","CR","EW","EX").contains(conservationStatus)) throw new ApiException(400,"INVALID_FILTER","Choose a supported conservation status");
        String order=Map.of("name","a.name,a.id","registrationDate","a.registration_date DESC,a.id","species","s.common_name,a.id").get(sort);
        if(order==null) throw new ApiException(400,"INVALID_SORT","Unsupported sort field");
        return SqlPage.query(jdbc,PUBLIC_COLUMNS,JOINS+" WHERE a.lifecycle_status='ACTIVE' AND (a.name LIKE ? OR a.animal_code LIKE ? OR s.common_name LIKE ?) AND (?='' OR a.species_id=?) AND (?='' OR s.category=?) AND (?='' OR s.conservation_status=?)",order,page,size,"%"+search+"%","%"+search+"%","%"+search+"%",speciesId,speciesId,category,category,conservationStatus,conservationStatus);
    }
    @GetMapping("/animals/{id}") public Map<String,Object> get(@PathVariable String id) { return jdbc.query(PUBLIC_COLUMNS+JOINS+" WHERE a.id=? AND a.lifecycle_status='ACTIVE'",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Animal")); }
    @GetMapping("/operations/animals") @PreAuthorize("hasAuthority('animal.read')")
    public SqlPage operations(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="ACTIVE") String status) {
        if(search.length()>120||!Set.of("ACTIVE","ARCHIVED","DECEASED").contains(status)) throw new ApiException(400,"INVALID_FILTER","Invalid animal filter");
        String where=" WHERE a.lifecycle_status=? AND a.name LIKE ?";
        var args=new ArrayList<Object>(List.of(status,"%"+search+"%"));
        if(!access.administrator(actor)) { where+=" AND EXISTS(SELECT 1 FROM staff_assignments sa JOIN staff_profiles sp ON sp.id=sa.staff_id WHERE sp.user_id=? AND sp.active=TRUE AND sa.ends_at IS NULL AND sa.starts_at<=UTC_TIMESTAMP(6) AND (sa.animal_id=a.id OR sa.enclosure_id=h.enclosure_id))";args.add(actor.id()); }
        return SqlPage.query(jdbc,PUBLIC_COLUMNS+",a.health_status AS healthStatus",JOINS+where,"a.name,a.id",page,size,args.toArray());
    }
    @GetMapping("/animals/{id}/operations") @PreAuthorize("hasAuthority('animal.read')")
    public Map<String,Object> operations(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) {
        access.animal(actor,id,"animal.read");return jdbc.query(PUBLIC_COLUMNS+",a.health_status AS healthStatus,a.origin,a.diet_notes AS dietNotes,a.operational_description AS operationalDescription"+JOINS+" WHERE a.id=?",SqlPage.row(),id).stream().findFirst().orElseThrow(()->ApiException.notFound("Animal"));
    }
    @GetMapping("/animals/{id}/history") @PreAuthorize("hasAuthority('animal.read')")
    public SqlPage history(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        access.animal(actor,id,"animal.read");return SqlPage.query(jdbc,"SELECT h.id,h.enclosure_id AS enclosureId,e.name AS enclosureName,h.entered_at AS enteredAt,h.exited_at AS exitedAt,h.reason,u.display_name AS movedBy"," FROM animal_enclosure_history h JOIN enclosures e ON e.id=h.enclosure_id JOIN users u ON u.id=h.moved_by WHERE h.animal_id=?","h.entered_at DESC,h.id",page,size,id);
    }
    @PostMapping("/animals") @PreAuthorize("hasRole('ADMIN') and hasAuthority('animal.write')") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String,Object> create(@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor) { return operations(service.save(null,body,actor),actor); }
    @PutMapping("/animals/{id}") @PreAuthorize("hasAuthority('animal.write')")
    public Map<String,Object> update(@PathVariable String id,@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser actor) { return operations(service.save(id,body,actor),actor); }
    @PostMapping("/animals/{id}/movements") @PreAuthorize("hasAuthority('animal.assign')")
    public Map<String,Object> move(@PathVariable String id,@Valid @RequestBody Movement body,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal CurrentUser actor) { return service.move(id,body,key,actor); }
    @DeleteMapping("/animals/{id}") @PreAuthorize("hasAuthority('animal.write')") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT)
    public void archive(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) { service.archive(id,actor); }
}
