package com.digitalzoo.species;

import com.digitalzoo.common.*;
import com.digitalzoo.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/species")
public class SpeciesController {
    public record Save(@NotBlank @Size(max=32) String speciesCode,@NotBlank @Size(max=120) String commonName,
            @NotBlank @Size(max=180) String scientificName,@NotBlank @Size(max=32) String category,@NotBlank @Size(max=32) String dietType,
            @NotNull @Pattern(regexp="NE|DD|LC|NT|VU|EN|CR|EW|EX") String conservationStatus,@Size(max=10000) String description,boolean active,Long version) { }
    private final JdbcTemplate jdbc;private final SpeciesService service;
    public SpeciesController(JdbcTemplate jdbc,SpeciesService service) { this.jdbc=jdbc;this.service=service; }
    public static final String COLUMNS="SELECT id,species_code AS speciesCode,common_name AS commonName,scientific_name AS scientificName,category,diet_type AS dietType,conservation_status AS conservationStatus,description,active,is_demo AS isDemo,version";
    @GetMapping public SqlPage list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String search,@RequestParam(defaultValue="false") boolean includeInactive,@AuthenticationPrincipal CurrentUser user) {
        if(search.length()>120) throw new ApiException(400,"INVALID_SEARCH","Search is too long");
        if(includeInactive&&(user==null||!user.roles().contains("ADMIN"))) throw ResourceAccessDenied();
        return SqlPage.query(jdbc,COLUMNS," FROM species WHERE (?=TRUE OR active=TRUE) AND (common_name LIKE ? OR scientific_name LIKE ?)","common_name,id",page,size,includeInactive,"%"+search+"%","%"+search+"%");
    }
    private ApiException ResourceAccessDenied() { return new ApiException(403,"ACCESS_DENIED","Inactive species require administrator access"); }
    @GetMapping("/{id}") public Map<String,Object> get(@PathVariable String id,@AuthenticationPrincipal CurrentUser user) {
        return jdbc.query(COLUMNS+" FROM species WHERE id=? AND (active=TRUE OR ?=TRUE)",SqlPage.row(),id,user!=null&&user.roles().contains("ADMIN")).stream().findFirst().orElseThrow(()->ApiException.notFound("Species"));
    }
    @PostMapping @PreAuthorize("hasRole('ADMIN') and hasAuthority('species.write')") @ResponseStatus(org.springframework.http.HttpStatus.CREATED)
    public Map<String,Object> create(@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser user) { return get(service.save(null,body,user.id()),user); }
    @PutMapping("/{id}") @PreAuthorize("hasRole('ADMIN') and hasAuthority('species.write')")
    public Map<String,Object> update(@PathVariable String id,@Valid @RequestBody Save body,@AuthenticationPrincipal CurrentUser user) { return get(service.save(id,body,user.id()),user); }
}
