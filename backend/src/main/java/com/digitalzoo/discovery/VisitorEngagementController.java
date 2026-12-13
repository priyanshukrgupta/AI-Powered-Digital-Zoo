package com.digitalzoo.discovery;

import com.digitalzoo.animal.AnimalController;
import com.digitalzoo.common.*;
import com.digitalzoo.security.CurrentUser;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/visitor") @PreAuthorize("hasRole('VISITOR')")
public class VisitorEngagementController {
    private final JdbcTemplate sql;private final ZoneId zone;
    public VisitorEngagementController(JdbcTemplate sql,@Value("${app.tickets.timezone:Asia/Kolkata}") String timezone) { this.sql=sql;zone=ZoneId.of(timezone); }

    private void activeAnimal(String id) {
        if(sql.queryForObject("SELECT COUNT(*) FROM animals WHERE id=? AND lifecycle_status='ACTIVE'",Integer.class,id)!=1) throw ApiException.notFound("Animal");
    }
    @GetMapping("/favourites") public SqlPage favourites(@AuthenticationPrincipal CurrentUser actor,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="12") int size) {
        return SqlPage.query(sql,AnimalController.PUBLIC_COLUMNS,AnimalController.JOINS+" JOIN animal_favourites f ON f.animal_id=a.id WHERE f.user_id=? AND a.lifecycle_status='ACTIVE'","f.created_at DESC,a.id",page,size,actor.id());
    }
    @GetMapping("/animals/{id}/engagement") public Map<String,Object> engagement(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) {
        activeAnimal(id);
        return Map.of("favourite",sql.queryForObject("SELECT COUNT(*) FROM animal_favourites WHERE user_id=? AND animal_id=?",Integer.class,actor.id(),id)==1);
    }
    @PutMapping("/favourites/{id}") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT) @Transactional
    public void favourite(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) {
        activeAnimal(id);sql.update("INSERT IGNORE INTO animal_favourites(user_id,animal_id,created_at) VALUES(?,?,UTC_TIMESTAMP(6))",actor.id(),id);
    }
    @DeleteMapping("/favourites/{id}") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT) @Transactional
    public void unfavourite(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) { sql.update("DELETE FROM animal_favourites WHERE user_id=? AND animal_id=?",actor.id(),id); }
    @PutMapping("/animal-visits/{id}") @ResponseStatus(org.springframework.http.HttpStatus.NO_CONTENT) @Transactional
    public void visit(@PathVariable String id,@AuthenticationPrincipal CurrentUser actor) {
        activeAnimal(id);sql.update("INSERT IGNORE INTO animal_profile_visits(user_id,animal_id,visit_date,created_at) VALUES(?,?,?,UTC_TIMESTAMP(6))",actor.id(),id,LocalDate.now(zone));
    }
}
