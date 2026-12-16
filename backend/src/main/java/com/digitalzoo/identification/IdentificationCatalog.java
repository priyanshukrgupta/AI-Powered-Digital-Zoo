package com.digitalzoo.identification;

import java.util.*;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Read-only live catalogue mapping follows the existing public ACTIVE animal contract. */
@Component
public class IdentificationCatalog {
    public record Species(String id,String commonName,String scientificName) { }
    public record Animal(String id,String name,String commonName,String scientificName,String enclosureName,String locationId,String locationName) {
        public Animal(String id,String name,String commonName,String scientificName){this(id,name,commonName,scientificName,null,null,null);}
    }
    public record Education(String animalId,String title,String description) { }
    public record Result(String status,String message,List<Species> species,List<Animal> animals,String educationStatus,List<Education> education) { }
    private final JdbcTemplate sql;private final MongoTemplate mongo;
    public IdentificationCatalog(JdbcTemplate sql,MongoTemplate mongo){this.sql=sql;this.mongo=mongo;}
    public List<Species> species(String category){
        return sql.query("SELECT s.id,s.common_name,s.scientific_name FROM species s WHERE s.active=TRUE AND EXISTS(SELECT 1 FROM animals a WHERE a.species_id=s.id AND a.lifecycle_status='ACTIVE') ORDER BY s.common_name,s.id LIMIT 500",
                (r,n)->new Species(r.getString(1),r.getString(2),r.getString(3))).stream()
                .filter(s->IdentificationPolicy.catalogCategory(s.scientificName()).equals(category)).toList();
    }
    public List<Animal> animals(String category){
        return sql.query("SELECT a.id,a.name,s.common_name,s.scientific_name,e.name,l.id,l.name FROM animals a JOIN species s ON s.id=a.species_id LEFT JOIN animal_enclosure_history h ON h.animal_id=a.id AND h.exited_at IS NULL LEFT JOIN enclosures e ON e.id=h.enclosure_id LEFT JOIN zoo_map_locations l ON l.id=e.location_id AND l.active=TRUE WHERE a.lifecycle_status='ACTIVE' AND s.active=TRUE ORDER BY a.name,a.id LIMIT 1000",
                (r,n)->new Animal(r.getString(1),r.getString(2),r.getString(3),r.getString(4),r.getString(5),r.getString(6),r.getString(7))).stream()
                .filter(a->IdentificationPolicy.catalogCategory(a.scientificName()).equals(category)).limit(20).toList();
    }
    public Result lookup(String category){
        WikipediaReferenceClient.article(category);
        List<Species> species;List<Animal> animals;
        try{species=species(category);animals=animals(category);}
        catch(org.springframework.dao.DataAccessException failure){return new Result("UNAVAILABLE","Zoo information temporarily unavailable.",List.of(),List.of(),"UNAVAILABLE",List.of());}
        if(animals.isEmpty())return new Result("NO_MATCHES","No matching animal currently listed in this zoo.",species,List.of(),"NOT_APPLICABLE",List.of());
        var education=new ArrayList<Education>();String state="AVAILABLE";
        try{
            // Same collection/lifecycle/English fallback as the existing public education API; no writes/indexing.
            var ids=animals.stream().map(Animal::id).toList();
            for(var doc:mongo.getCollection("animal_educational_content").find(new Document("_id",new Document("$in",ids)).append("lifecycle","PUBLISHED"))
                    .projection(new Document("_id",1).append("languages.en.title",1).append("languages.en.description",1)).limit(20)){
                Document english=doc.get("languages",new Document()).get("en",new Document());
                String title=english.getString("title"),description=english.getString("description");
                if(description!=null&&!description.isBlank())education.add(new Education(doc.getString("_id"),bounded(title,160),bounded(description,700)));
            }
            if(education.isEmpty())state="NOT_PUBLISHED";
        }catch(com.mongodb.MongoException|org.springframework.dao.DataAccessException failure){state="UNAVAILABLE";}
        return new Result("AVAILABLE","Catalogue matches, not proof of which animal was photographed.",species,animals,state,List.copyOf(education));
    }
    private static String bounded(String text,int limit){if(text==null)return "";return text.length()<=limit?text:text.substring(0,limit)+"…";}
}
