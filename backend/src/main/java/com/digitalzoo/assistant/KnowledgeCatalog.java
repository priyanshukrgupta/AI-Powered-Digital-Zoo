package com.digitalzoo.assistant;

import com.digitalzoo.common.ApiException;
import com.digitalzoo.common.SqlPage;
import java.util.*;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

/** Only published education and explicitly selected public operational columns enter the assistant. */
@Service
public class KnowledgeCatalog {
    public record Source(String id, String group, String title, String url, String language, String text, long revision) { }
    private final MongoTemplate mongo;
    private final JdbcTemplate sql;
    private final AssistantSettings settings;
    public KnowledgeCatalog(MongoTemplate mongo, JdbcTemplate sql, AssistantSettings settings) { this.mongo = mongo; this.sql = sql; this.settings = settings; }
    public List<Source> load(String group) {
        List<Source> sources = new ArrayList<>();
        if (group.equals("education")) {
            Set<String> active = new HashSet<>(sql.queryForList("SELECT id FROM animals WHERE lifecycle_status='ACTIVE' LIMIT 10001", String.class));
            for (var doc : mongo.getCollection("animal_educational_content").find(new Document("lifecycle", "PUBLISHED")
                    .append("animalId", new Document("$in", active))).limit(settings.maxDocuments() + 1)) {
                String id = doc.getString("animalId");
                if (!active.contains(id)) continue;
                Document languages = doc.get("languages", Document.class);
                if (languages == null) continue;
                for (String language : List.of("en", "hi", "kn")) {
                    Document content = languages.get(language, Document.class);
                    if (content == null) continue;
                    String title = content.getString("title");
                    String text = title + "\n" + content.getString("description") + "\n" + String.join("\n", content.getList("funFacts", String.class, List.of()));
                    sources.add(new Source("education:" + id + ":" + language, group, title, "/animals/" + id, language, text, ((Number)doc.get("sourceRevision")).longValue()));
                }
            }
        } else {
            String query = switch (group) {
                case "inventory" -> "SELECT s.id,s.common_name AS name,s.scientific_name AS scientificName,COUNT(*) AS activeAnimals FROM animals a JOIN species s ON s.id=a.species_id WHERE a.lifecycle_status='ACTIVE' GROUP BY s.id,s.common_name,s.scientific_name ORDER BY s.id LIMIT " + (settings.maxDocuments() + 1);
                case "animals" -> "SELECT a.id,a.name,s.common_name AS species,s.scientific_name AS scientificName,e.name AS enclosure,e.maintenance_status AS enclosureAccess,l.name AS landmark,l.x,l.y FROM animals a JOIN species s ON s.id=a.species_id LEFT JOIN animal_enclosure_history h ON h.animal_id=a.id AND h.exited_at IS NULL LEFT JOIN enclosures e ON e.id=h.enclosure_id LEFT JOIN zoo_map_locations l ON l.id=e.location_id WHERE a.lifecycle_status='ACTIVE' ORDER BY a.id LIMIT " + (settings.maxDocuments() + 1);
                case "tickets" -> "SELECT id,name,description,price,currency FROM ticket_categories WHERE active=TRUE ORDER BY id LIMIT " + (settings.maxDocuments() + 1);
                case "visits" -> "SELECT id,visit_date AS visitDate,capacity-reserved_count AS remainingCapacity,booking_open AS bookingOpen,booking_closes_at AS bookingClosesAt,cancellation_cutoff_at AS cancellationCutoffAt FROM zoo_visit_days WHERE visit_date>=UTC_DATE() ORDER BY visit_date LIMIT " + (settings.maxDocuments() + 1);
                case "events" -> "SELECT id,title,description,starts_at AS startsAt,ends_at AS endsAt,registration_closes_at AS registrationClosesAt,capacity-registered_count AS remainingCapacity FROM zoo_events WHERE status='PUBLISHED' AND ends_at>=UTC_TIMESTAMP(6) ORDER BY starts_at LIMIT " + (settings.maxDocuments() + 1);
                case "facilities" -> "SELECT id,name,kind,x,y,description,is_accessible AS `accessible` FROM zoo_map_locations WHERE active=TRUE ORDER BY id LIMIT " + (settings.maxDocuments() + 1);
                default -> "";
            };
            if (!query.isEmpty()) for (var row : sql.query(query, SqlPage.row())) {
                String id = row.get("id").toString();
                String title = Objects.toString(row.getOrDefault("name", row.getOrDefault("title", "Visit date " + row.get("visitDate"))));
                String url = switch (group) { case "animals" -> "/animals/" + id; case "inventory" -> "/animals"; case "events" -> "/events/" + id; case "facilities" -> "/map"; default -> "/tickets"; };
                sources.add(new Source(group + ":" + id, group, title, url, "en", "Current zoo " + group + " record. " + row, 0));
            }
            if (group.equals("inventory")) sources.add(new Source("inventory:total", group, "Current total animal count", "/animals", "en",
                    "Current total active animals in this zoo: " + sql.queryForObject("SELECT COUNT(*) FROM animals WHERE lifecycle_status='ACTIVE'", Long.class), 0));
        }
        if (sources.size() > settings.maxDocuments()) throw new ApiException(409, "AI_KNOWLEDGE_LIMIT", "This source group exceeds the configured assistant document limit. An Admin must review the limit.");
        return sources;
    }
}
