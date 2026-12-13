package com.digitalzoo.discovery;

import com.digitalzoo.common.*;
import com.digitalzoo.security.CurrentUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.math.BigDecimal;
import java.util.*;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1")
public class AdoptionController {
    public record Request(@NotBlank String animalId,@Min(1) @Max(36) int durationMonths,@NotNull @DecimalMin("0") @Digits(integer=10,fraction=2) BigDecimal supportAmount,@Size(max=1000) String notes) { }
    public record Review(@NotNull @Pattern(regexp="ACTIVE|REJECTED|COMPLETED|CANCELLED") String status,@NotBlank @Size(max=1000) String note,@Min(0) long version) { }
    public record Cancel(@Min(0) long version) { }
    public record Payment(@NotNull @Pattern(regexp="COLLECTION|REFUND") String entryType,@NotNull @DecimalMin(value="0",inclusive=false) @Digits(integer=10,fraction=2) BigDecimal amount,String collectionId) { }
    private static final String MANAGER="hasRole('ADMIN') and hasAuthority('adoption.manage')";
    private static final String COLUMNS="SELECT d.id,d.animal_id AS animalId,a.name AS animalName,s.common_name AS speciesName,d.adopter_name AS adopterName,d.status,d.duration_months AS durationMonths,d.support_amount AS supportAmount,d.currency,d.notes,d.review_note AS reviewNote,d.certificate_number AS certificateNumber,d.starts_on AS startsOn,d.ends_on AS endsOn,d.created_at AS createdAt,d.version,(SELECT COALESCE(SUM(CASE WHEN p.entry_type='COLLECTION' THEN p.amount ELSE -p.amount END),0) FROM adoption_payments p WHERE p.adoption_id=d.id) AS netCollected";
    private static final String JOINS=" FROM animal_adoptions d JOIN animals a ON a.id=d.animal_id JOIN species s ON s.id=a.species_id";
    private final JdbcTemplate sql;private final AdoptionService service;
    public AdoptionController(JdbcTemplate sql,AdoptionService service) { this.sql=sql;this.service=service; }

    private Map<String,Object> owned(String id,CurrentUser actor,boolean manager) {
        var result=sql.query(COLUMNS+JOINS+" WHERE d.id=? AND (?=TRUE OR d.visitor_id=?)",SqlPage.row(),id,manager,actor.id()).stream().findFirst().orElseThrow(()->ApiException.notFound("Adoption"));
        result.put("payments",sql.query("SELECT id,entry_type AS entryType,amount,currency,collection_id AS collectionId,occurred_at AS occurredAt FROM adoption_payments WHERE adoption_id=? ORDER BY occurred_at,id",SqlPage.row(),id));
        return result;
    }
    @GetMapping("/visitor/adoptions") @PreAuthorize("hasRole('VISITOR')")
    public SqlPage mine(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size) {
        return SqlPage.query(sql,COLUMNS,JOINS+" WHERE d.visitor_id=?","d.created_at DESC,d.id",page,size,actor.id());
    }
    @GetMapping("/visitor/adoptions/{id}") @PreAuthorize("hasRole('VISITOR')")
    public Map<String,Object> mine(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) { return owned(id,actor,false); }
    @PostMapping("/visitor/adoptions") @PreAuthorize("hasRole('VISITOR')") @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> request(@Valid @RequestBody Request body,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal CurrentUser actor) { return owned(service.request(actor,body,key),actor,false); }
    @PostMapping("/visitor/adoptions/{id}/cancel") @PreAuthorize("hasRole('VISITOR')") @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable String id,@Valid @RequestBody Cancel body,@AuthenticationPrincipal CurrentUser actor) { service.cancel(id,actor,body.version()); }
    @GetMapping("/visitor/adoptions/{id}/certificate") @PreAuthorize("hasRole('VISITOR')")
    public Map<String,Object> certificate(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) {
        var adoption=owned(id,actor,false);
        if(!Set.of("ACTIVE","COMPLETED").contains(adoption.get("status"))) throw ApiException.conflict("Certificates are available after approval for active or completed adoptions");
        adoption.put("programme","Symbolic animal adoption");return adoption;
    }
    @GetMapping("/admin/adoptions") @PreAuthorize(MANAGER)
    public SqlPage all(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String status,@RequestParam(defaultValue="") String search) {
        if(search.length()>120||(!status.isEmpty()&&!Set.of("PENDING","ACTIVE","REJECTED","COMPLETED","CANCELLED").contains(status))) throw new ApiException(400,"INVALID_FILTER","Invalid adoption filter");
        return SqlPage.query(sql,COLUMNS+",d.adopter_email AS adopterEmail",JOINS+" JOIN users u ON u.id=d.visitor_id WHERE (?='' OR d.status=?) AND (a.name LIKE ? OR u.display_name LIKE ? OR u.email_normalized LIKE ?)","d.created_at DESC,d.id",page,size,status,status,"%"+search+"%","%"+search+"%","%"+search+"%");
    }
    @GetMapping("/admin/adoptions/{id}") @PreAuthorize(MANAGER)
    public Map<String,Object> one(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) { return owned(id,actor,true); }
    @GetMapping("/admin/adoptions/summary") @PreAuthorize(MANAGER)
    public Map<String,Object> summary() {
        var first=java.time.YearMonth.now(java.time.ZoneOffset.UTC).minusMonths(11);
        var counts=sql.query("SELECT DATE_FORMAT(created_at,'%Y-%m') AS month,COUNT(*) AS requests FROM animal_adoptions WHERE created_at>=? GROUP BY DATE_FORMAT(created_at,'%Y-%m') ORDER BY month",SqlPage.row(),first.atDay(1));
        Map<String,Object> byMonth=new HashMap<>();counts.forEach(row->byMonth.put((String)row.get("month"),row.get("requests")));
        List<Map<String,Object>> trend=new ArrayList<>();
        for(int index=0;index<12;index++) { String month=first.plusMonths(index).toString();trend.add(Map.of("month",month,"requests",byMonth.getOrDefault(month,0))); }
        return Map.of("months",trend,"statuses",sql.query("SELECT status,COUNT(*) AS requests FROM animal_adoptions GROUP BY status ORDER BY status",SqlPage.row()),"cash",sql.query("SELECT currency,SUM(CASE WHEN entry_type='COLLECTION' THEN amount ELSE -amount END) AS netCollected FROM adoption_payments GROUP BY currency ORDER BY currency",SqlPage.row()));
    }
    @PatchMapping("/admin/adoptions/{id}") @PreAuthorize(MANAGER)
    public Map<String,Object> review(@PathVariable String id,@Valid @RequestBody Review body,@AuthenticationPrincipal CurrentUser actor) { service.review(id,actor,body);return owned(id,actor,true); }
    @PostMapping("/admin/adoptions/{id}/payments") @PreAuthorize(MANAGER) @ResponseStatus(HttpStatus.CREATED)
    public Map<String,Object> payment(@PathVariable String id,@Valid @RequestBody Payment body,@RequestHeader("Idempotency-Key") String key,@AuthenticationPrincipal CurrentUser actor) { return Map.of("id",service.payment(id,actor,body,key)); }
}
