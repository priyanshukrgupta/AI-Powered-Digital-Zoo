package com.digitalzoo.discovery;

import com.digitalzoo.animal.AnimalController;
import com.digitalzoo.common.*;
import java.time.*;
import java.util.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/discovery")
public class PublicDiscoveryController {
    private final JdbcTemplate sql;
    private final CountryCatalog countries;
    private final Clock clock;
    private final ZoneId zone;

    public PublicDiscoveryController(JdbcTemplate sql,CountryCatalog countries,Clock clock,@Value("${app.tickets.timezone:Asia/Kolkata}") String timezone) {
        this.sql=sql;this.countries=countries;this.clock=clock;this.zone=ZoneId.of(timezone);
    }

    @GetMapping("/countries") public List<CountryCatalog.Country> countries() { return countries.all(); }

    @GetMapping("/birthdays") public List<Map<String,Object>> birthdays(@RequestParam(defaultValue="90") int days) {
        if(days<1||days>366) throw new ApiException(400,"INVALID_RANGE","Choose between 1 and 366 days");
        LocalDate today=LocalDate.now(clock.withZone(zone));
        var animals=sql.query(AnimalController.PUBLIC_COLUMNS+AnimalController.JOINS+" WHERE a.lifecycle_status='ACTIVE' AND a.birth_date IS NOT NULL ORDER BY a.name,a.id LIMIT 10001",SqlPage.row());
        if(animals.size()>10000) throw new ApiException(400,"CATALOG_TOO_LARGE","Narrow the animal collection before viewing birthdays");
        List<Map<String,Object>> upcoming=new ArrayList<>();
        for(var animal:animals) {
            LocalDate born=(LocalDate)animal.get("birthDate");
            LocalDate next=MonthDay.from(born).atYear(today.getYear());
            if(next.isBefore(today)) next=MonthDay.from(born).atYear(today.getYear()+1);
            long daysUntil=java.time.temporal.ChronoUnit.DAYS.between(today,next);
            if(daysUntil<=days) {
                animal.put("nextBirthday",next);animal.put("daysUntil",daysUntil);
                animal.put("turningAge",next.getYear()-born.getYear());upcoming.add(animal);
            }
        }
        upcoming.sort(Comparator.comparing(row->(LocalDate)row.get("nextBirthday")));
        return upcoming;
    }

    @GetMapping("/origins") public List<Map<String,Object>> origins() {
        var counts=sql.query("SELECT origin_country AS country,COUNT(*) AS animals FROM animals WHERE lifecycle_status='ACTIVE' AND origin_country IS NOT NULL GROUP BY origin_country ORDER BY origin_country",SqlPage.row());
        for(var row:counts) {
            countries.find((String)row.get("country")).ifPresent(country->{row.put("latitude",country.latitude());row.put("longitude",country.longitude());});
        }
        return counts;
    }

    @GetMapping("/origins/{country}/animals") public SqlPage countryAnimals(@PathVariable String country,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="12") int size) {
        if(countries.find(country).isEmpty()) throw ApiException.notFound("Country");
        return SqlPage.query(sql,AnimalController.PUBLIC_COLUMNS,AnimalController.JOINS+" WHERE a.lifecycle_status='ACTIVE' AND a.origin_country=?","a.name,a.id",page,size,country);
    }

    @GetMapping("/zones") public List<Map<String,Object>> zones() {
        return sql.query("SELECT e.id,e.name,e.enclosure_type AS enclosureType,e.habitat_description AS habitatDescription,l.x,l.y,(SELECT COUNT(*) FROM animal_enclosure_history h JOIN animals a ON a.id=h.animal_id WHERE h.enclosure_id=e.id AND h.exited_at IS NULL AND a.lifecycle_status='ACTIVE') AS animals FROM enclosures e JOIN zoo_map_locations l ON l.id=e.location_id WHERE e.active=TRUE ORDER BY e.name,e.id LIMIT 1000",SqlPage.row());
    }

    @GetMapping("/zones/{id}/animals") public SqlPage zoneAnimals(@PathVariable String id,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="12") int size) {
        return SqlPage.query(sql,AnimalController.PUBLIC_COLUMNS,AnimalController.JOINS+" WHERE a.lifecycle_status='ACTIVE' AND e.active=TRUE AND h.enclosure_id=?","a.name,a.id",page,size,id);
    }

    @GetMapping("/leaderboard") public SqlPage leaderboard(@RequestParam(defaultValue="favourites") String ranking,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="12") int size) {
        String score=switch(ranking) {
            case "favourites"->"(SELECT COUNT(*) FROM animal_favourites f WHERE f.animal_id=a.id)";
            case "adoptions"->"(SELECT COUNT(*) FROM animal_adoptions d WHERE d.animal_id=a.id AND d.status IN('ACTIVE','COMPLETED'))";
            case "visits"->"(SELECT COUNT(*) FROM animal_profile_visits v WHERE v.animal_id=a.id)";
            case "age"->"TIMESTAMPDIFF(YEAR,COALESCE(a.birth_date,MAKEDATE(a.estimated_birth_year,1)),CURDATE())";
            default->throw new ApiException(400,"INVALID_RANKING","Choose favourites, adoptions, visits or age");
        };
        String where=" WHERE a.lifecycle_status='ACTIVE'";
        if(ranking.equals("age")) where+=" AND (a.birth_date IS NOT NULL OR a.estimated_birth_year IS NOT NULL)";
        return SqlPage.query(sql,AnimalController.PUBLIC_COLUMNS+","+score+" AS score",AnimalController.JOINS+where,"score DESC,a.name,a.id",page,size);
    }
}
