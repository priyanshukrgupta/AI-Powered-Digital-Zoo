package com.digitalzoo.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.digitalzoo.auth.*;
import com.digitalzoo.discovery.ReferenceCollectionController;
import com.digitalzoo.security.CurrentUser;
import com.digitalzoo.user.UserAdministration;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.test.context.*;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.*;
import org.springframework.util.LinkedMultiValueMap;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class ReferenceExperienceIT extends IntegrationSupport {
    @Autowired AuthService auth;
    @Autowired UserAdministration administration;
    @Autowired ReferenceCollectionController referenceCollection;
    @Autowired EntityManager entities;
    private ResponseEntity<JsonNode> keyed(HttpMethod method,String path,Object body,Account actor,String key) {
        var headers=new HttpHeaders();headers.setContentType(MediaType.APPLICATION_JSON);headers.setBearerAuth(actor.token());headers.setOrigin("http://127.0.0.1:5173");headers.set("Idempotency-Key",key);
        return http.exchange("/api/v1"+path,method,new HttpEntity<>(body,headers),JsonNode.class);
    }
    private Map<String,Object> request(String animal,int months,int amount) { return Map.of("animalId",animal,"durationMonths",months,"supportAmount",amount,"notes","Fictional integration fixture"); }

    @Test void auditActivityIsExclusiveToAuthorizedAdminDashboards() {
        var admin=account(true);var visitor=account(false);var staff=staff("SECURITY").account();
        assertThat(call(HttpMethod.GET,"/dashboards/visitor",null,visitor).getBody().has("activities")).isFalse();
        assertThat(call(HttpMethod.GET,"/dashboards/staff",null,staff).getBody().has("activities")).isFalse();
        assertThat(call(HttpMethod.GET,"/dashboards/admin",null,admin).getBody().has("activities")).isTrue();
        assertThat(call(HttpMethod.GET,"/audit-logs",null,visitor).getStatusCode().value()).isEqualTo(403);
    }

    @Test void referenceCollectionImportIsProtectedIdempotentAndPublishesRealSuppliedPhotos() {
        var admin=account(true);var visitor=account(false);
        assertThat(call(HttpMethod.POST,"/admin/reference-collection",null,visitor).getStatusCode().value()).isEqualTo(403);
        int before=jdbc.queryForObject("SELECT COUNT(*) FROM animals",Integer.class);
        var first=call(HttpMethod.POST,"/admin/reference-collection",null,admin);
        assertThat(first.getStatusCode().value()).isEqualTo(200);
        assertThat(first.getBody().path("animals").size()).isEqualTo(6);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM animals",Integer.class)).isEqualTo(before+first.getBody().path("createdAnimals").asInt());
        var repeat=call(HttpMethod.POST,"/admin/reference-collection",null,admin);
        assertThat(repeat.getStatusCode().value()).isEqualTo(200);assertThat(repeat.getBody().path("createdAnimals").asInt()).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM animals WHERE animal_code IN('REF-SIMBA','REF-NALA','REF-RAJA','REF-JUMBO','REF-POLLY','REF-SPIKE') AND is_demo=TRUE",Integer.class)).isEqualTo(6);
        String lion=jdbc.queryForObject("SELECT id FROM animals WHERE animal_code='REF-SIMBA'",String.class);
        var images=call(HttpMethod.GET,"/animals/"+lion+"/images",null,null).getBody();
        assertThat(images.toString()).contains("/api/v1/discovery/reference-media/lion");
        var photo=http.getForEntity("/api/v1/discovery/reference-media/lion",byte[].class);
        assertThat(photo.getStatusCode().value()).isEqualTo(200);assertThat(photo.getHeaders().getContentType().toString()).isEqualTo("image/webp");
        assertThat(new String(photo.getBody(),0,4,StandardCharsets.US_ASCII)).isEqualTo("RIFF");
        assertThat(call(HttpMethod.GET,"/discovery/reference-media/unknown",null,null).getStatusCode().value()).isEqualTo(404);
        assertThat(call(HttpMethod.GET,"/species?search=African",null,null).getBody().path("totalElements").asLong()).isPositive();
        assertThat(call(HttpMethod.GET,"/discovery/zones",null,null).getBody().size()).isGreaterThanOrEqualTo(5);
    }

    @Test @Transactional(isolation=Isolation.READ_COMMITTED)
    void freshImportRetainsDemoMetadataAfterPlacementAndRetry() {
        // Everything in this test, including temporary fixture-code changes, rolls back.
        var fixture=auth.register(new AuthDtos.Register("reference-"+UUID.randomUUID()+"@example.test","Reference fixture","Fixture-only-password-2026!"));
        String actorId=fixture.response().user().id();
        var manager=administration.grants(actorId,actorId,Set.of("ADMIN"),null);
        var actor=new CurrentUser(actorId,manager.email(),manager.displayName(),manager.roles(),manager.permissions());
        var authorities=new ArrayList<SimpleGrantedAuthority>();
        manager.permissions().forEach(permission->authorities.add(new SimpleGrantedAuthority(permission)));
        authorities.add(new SimpleGrantedAuthority("ROLE_ADMIN"));
        var previous=SecurityContextHolder.getContext();
        var context=SecurityContextHolder.createEmptyContext();
        context.setAuthentication(new UsernamePasswordAuthenticationToken(actor,null,authorities));
        SecurityContextHolder.setContext(context);
        try {
            String prefix="ROLLBACK-"+code()+"-";
            jdbc.update("UPDATE animals SET animal_code=CONCAT(?,animal_code) WHERE is_demo=TRUE AND animal_code IN('REF-SIMBA','REF-NALA','REF-RAJA','REF-JUMBO','REF-POLLY','REF-SPIKE')",prefix);
            var first=referenceCollection.importCollection(actor);
            assertThat(first.get("createdAnimals")).isEqualTo(6);
            entities.flush();entities.clear();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM animals WHERE animal_code IN('REF-SIMBA','REF-NALA','REF-RAJA','REF-JUMBO','REF-POLLY','REF-SPIKE') AND is_demo=TRUE",Integer.class)).isEqualTo(6);
            assertThat(jdbc.queryForObject("SELECT reference_asset FROM animals WHERE animal_code='REF-SIMBA'",String.class)).isEqualTo("lion");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM animal_enclosure_history h JOIN animals a ON a.id=h.animal_id WHERE a.animal_code LIKE 'REF-%' AND h.exited_at IS NULL",Integer.class)).isEqualTo(6);
            assertThat(referenceCollection.importCollection(actor).get("createdAnimals")).isEqualTo(0);
        } finally { SecurityContextHolder.setContext(previous); }
    }

    @Test void newApiInventoryAndAdoptionSummaryAreProtected() {
        var admin=account(true);var visitor=account(false);
        assertThat(call(HttpMethod.GET,"/admin/adoptions/summary",null,visitor).getStatusCode().value()).isEqualTo(403);
        var summary=call(HttpMethod.GET,"/admin/adoptions/summary",null,admin);
        assertThat(summary.getStatusCode().value()).isEqualTo(200);
        assertThat(summary.getBody().toString()).doesNotContain("@example.test","password");
        var paths=http.getForEntity("/v3/api-docs",JsonNode.class).getBody().path("paths");
        assertThat(paths.has("/api/v1/admin/adoptions/summary")).isTrue();
        int operations=0;
        for(var path:paths) {
            for(String method:List.of("get","post","put","patch","delete","options","head","trace")) if(path.has(method)) operations++;
        }
        System.out.println("REFERENCE_API_INVENTORY paths="+paths.size()+" operations="+operations);
    }

    @Test void favouritesAndDailyVisitsAreOwnedDeduplicatedAndOnlyAggregateInPublicRankings() {
        var admin=account(true);var visitor=account(false);var other=account(false);String animal=animal(admin,species(admin));
        assertThat(call(HttpMethod.PUT,"/visitor/favourites/"+animal,null,visitor).getStatusCode().value()).isEqualTo(204);
        assertThat(call(HttpMethod.PUT,"/visitor/favourites/"+animal,null,visitor).getStatusCode().value()).isEqualTo(204);
        assertThat(call(HttpMethod.GET,"/visitor/animals/"+animal+"/engagement",null,other).getBody().path("favourite").asBoolean()).isFalse();
        call(HttpMethod.DELETE,"/visitor/favourites/"+animal,null,other);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM animal_favourites WHERE user_id=? AND animal_id=?",Integer.class,visitor.id(),animal)).isEqualTo(1);
        call(HttpMethod.PUT,"/visitor/animal-visits/"+animal,null,visitor);call(HttpMethod.PUT,"/visitor/animal-visits/"+animal,null,visitor);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM animal_profile_visits WHERE user_id=? AND animal_id=?",Integer.class,visitor.id(),animal)).isEqualTo(1);
        var leaderboard=call(HttpMethod.GET,"/discovery/leaderboard?ranking=visits",null,null);
        assertThat(leaderboard.getStatusCode().value()).isEqualTo(200);assertThat(leaderboard.getBody().toString()).doesNotContain(visitor.id(),"visitor_id","healthStatus","password");
        assertThat(call(HttpMethod.GET,"/discovery/leaderboard?ranking=unsafe",null,null).getStatusCode().value()).isEqualTo(400);
    }

    @Test void birthdaysAndCountryExplorerUseRecordedPublicFieldsAndRetainPrivateOrigin() {
        var admin=account(true);String classification=species(admin);LocalDate today=LocalDate.now(ZoneId.of("Asia/Kolkata"));
        String animal=create("/animals",Map.of("animalCode",code(),"name","Birthday fixture","speciesId",classification,"gender","UNKNOWN","registrationDate",today.toString(),"birthDate",today.minusYears(5).toString(),"healthStatus","HEALTHY","originCountry","India","origin","Private operational origin fixture"),admin).path("id").asText();
        var birthdays=call(HttpMethod.GET,"/discovery/birthdays?days=30",null,null);
        assertThat(birthdays.getStatusCode().value()).isEqualTo(200);
        var birthday=java.util.stream.StreamSupport.stream(birthdays.getBody().spliterator(),false).filter(row->row.path("id").asText().equals(animal)).findFirst().orElseThrow();
        assertThat(birthday.path("daysUntil").asInt()).isZero();assertThat(birthday.path("turningAge").asInt()).isEqualTo(5);
        var origins=call(HttpMethod.GET,"/discovery/origins/India/animals",null,null);
        assertThat(origins.getStatusCode().value()).isEqualTo(200);assertThat(origins.getBody().toString()).doesNotContain("Private operational origin fixture","operationalDescription","dietNotes");
        assertThat(call(HttpMethod.GET,"/discovery/birthdays?days=1000",null,null).getStatusCode().value()).isEqualTo(400);
        assertThat(call(HttpMethod.GET,"/discovery/origins/Unknown/animals",null,null).getStatusCode().value()).isEqualTo(404);
        assertThat(call(HttpMethod.GET,"/animals?conservationStatus=LC",null,null).getStatusCode().value()).isEqualTo(200);
        assertThat(call(HttpMethod.GET,"/animals?conservationStatus=unsafe",null,null).getStatusCode().value()).isEqualTo(400);
    }

    @Test void adoptionRequestsAreConcurrentSafeOwnedAndRequireAdminApprovalBeforeCertificate() {
        var admin=account(true);var visitor=account(false);var other=account(false);String animal=animal(admin,species(admin));String key=UUID.randomUUID().toString();var body=request(animal,12,100);
        var first=CompletableFuture.supplyAsync(()->keyed(HttpMethod.POST,"/visitor/adoptions",body,visitor,key));
        var second=CompletableFuture.supplyAsync(()->keyed(HttpMethod.POST,"/visitor/adoptions",body,visitor,key));
        var a=first.join();var b=second.join();assertThat(a.getStatusCode().value()).isEqualTo(201);assertThat(b.getStatusCode().value()).isEqualTo(201);
        String id=a.getBody().path("id").asText();assertThat(b.getBody().path("id").asText()).isEqualTo(id);
        assertThat(keyed(HttpMethod.POST,"/visitor/adoptions",request(animal,6,100),visitor,key).getStatusCode().value()).isEqualTo(409);
        assertThat(call(HttpMethod.GET,"/visitor/adoptions/"+id,null,other).getStatusCode().value()).isEqualTo(404);
        assertThat(call(HttpMethod.GET,"/visitor/adoptions/"+id+"/certificate",null,visitor).getStatusCode().value()).isEqualTo(409);
        assertThat(call(HttpMethod.PATCH,"/admin/adoptions/"+id,Map.of("status","ACTIVE","note","Fixture approval","version",0),visitor).getStatusCode().value()).isEqualTo(403);
        var approved=call(HttpMethod.PATCH,"/admin/adoptions/"+id,Map.of("status","ACTIVE","note","Fixture approval","version",0),admin);
        assertThat(approved.getStatusCode().value()).isEqualTo(200);assertThat(approved.getBody().path("certificateNumber").asText()).startsWith("ADOPT-");
        assertThat(call(HttpMethod.GET,"/visitor/adoptions/"+id+"/certificate",null,visitor).getStatusCode().value()).isEqualTo(200);
        assertThat(call(HttpMethod.PATCH,"/admin/adoptions/"+id,Map.of("status","CANCELLED","note","Stale fixture","version",0),admin).getStatusCode().value()).isEqualTo(409);
        assertThat(call(HttpMethod.GET,"/admin/adoptions",null,visitor).getStatusCode().value()).isEqualTo(403);
        assertThat(call(HttpMethod.PATCH,"/admin/adoptions/"+id,Map.of("status","COMPLETED","note","Too early","version",1),admin).getStatusCode().value()).isEqualTo(409);
    }

    @Test void cashCollectionAndRefundAreActualBoundedAndIdempotent() {
        var admin=account(true);var visitor=account(false);String animal=animal(admin,species(admin));String id=create("/visitor/adoptions",request(animal,12,100),visitor).path("id").asText();
        assertThat(call(HttpMethod.PATCH,"/admin/adoptions/"+id,Map.of("status","ACTIVE","note","Fixture approval","version",0),admin).getStatusCode().value()).isEqualTo(200);
        String key=UUID.randomUUID().toString();var collection=Map.of("entryType","COLLECTION","amount",50);
        var paid=keyed(HttpMethod.POST,"/admin/adoptions/"+id+"/payments",collection,admin,key);assertThat(paid.getStatusCode().value()).isEqualTo(201);
        String receipt=paid.getBody().path("id").asText();assertThat(keyed(HttpMethod.POST,"/admin/adoptions/"+id+"/payments",collection,admin,key).getBody().path("id").asText()).isEqualTo(receipt);
        assertThat(call(HttpMethod.POST,"/admin/adoptions/"+id+"/payments",Map.of("entryType","COLLECTION","amount",60),admin).getStatusCode().value()).isEqualTo(409);
        assertThat(call(HttpMethod.POST,"/visitor/adoptions/"+id+"/cancel",Map.of("version",2),visitor).getStatusCode().value()).isEqualTo(204);
        assertThat(call(HttpMethod.POST,"/admin/adoptions/"+id+"/payments",Map.of("entryType","REFUND","amount",51,"collectionId",receipt),admin).getStatusCode().value()).isEqualTo(409);
        String refundKey=UUID.randomUUID().toString();var refund=Map.of("entryType","REFUND","amount",50,"collectionId",receipt);
        assertThat(keyed(HttpMethod.POST,"/admin/adoptions/"+id+"/payments",refund,admin,refundKey).getStatusCode().value()).isEqualTo(201);
        assertThat(keyed(HttpMethod.POST,"/admin/adoptions/"+id+"/payments",refund,admin,refundKey).getStatusCode().value()).isEqualTo(201);
        var result=call(HttpMethod.GET,"/visitor/adoptions/"+id,null,visitor).getBody();assertThat(result.path("netCollected").decimalValue()).isEqualByComparingTo("0");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM adoption_payments WHERE adoption_id=?",Integer.class,id)).isEqualTo(2);
        assertThat(call(HttpMethod.GET,"/visitor/adoptions/"+id+"/certificate",null,visitor).getStatusCode().value()).isEqualTo(409);
    }

    private ResponseEntity<JsonNode> upload(String animal,Account actor,byte[] bytes) {
        var body=new LinkedMultiValueMap<String,Object>();
        body.add("file",new ByteArrayResource(bytes) { @Override public String getFilename() { return "fixture.mp4"; } });body.add("title","Recorded fixture clip");
        var headers=new HttpHeaders();headers.setContentType(MediaType.MULTIPART_FORM_DATA);headers.setBearerAuth(actor.token());headers.setOrigin("http://127.0.0.1:5173");
        return http.exchange("/api/v1/animals/"+animal+"/videos",HttpMethod.POST,new HttpEntity<>(body,headers),JsonNode.class);
    }
    @Test void videoTransportSupportsRangesRejectsInvalidFilesAndStopsServingArchivedClips() {
        var admin=account(true);var visitor=account(false);String animal=animal(admin,species(admin));
        byte[] mp4=new byte[64];System.arraycopy("ftyp".getBytes(StandardCharsets.US_ASCII),0,mp4,4,4);System.arraycopy("isom".getBytes(StandardCharsets.US_ASCII),0,mp4,8,4);
        assertThat(upload(animal,visitor,mp4).getStatusCode().value()).isEqualTo(403);
        assertThat(upload(animal,admin,"<script>fixture</script>".getBytes(StandardCharsets.UTF_8)).getStatusCode().value()).isEqualTo(400);
        var uploaded=upload(animal,admin,mp4);assertThat(uploaded.getStatusCode().value()).isEqualTo(201);String id=uploaded.getBody().path("id").asText();
        var headers=new HttpHeaders();headers.set(HttpHeaders.RANGE,"bytes=4-7");
        var range=http.exchange("/api/v1/videos/"+id+"/stream",HttpMethod.GET,new HttpEntity<>(headers),byte[].class);
        assertThat(range.getStatusCode().value()).isEqualTo(206);assertThat(new String(range.getBody(),StandardCharsets.US_ASCII)).isEqualTo("ftyp");
        assertThat(range.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(call(HttpMethod.DELETE,"/animals/"+animal+"/videos/"+id,null,admin).getStatusCode().value()).isEqualTo(204);
        assertThat(http.getForEntity("/api/v1/videos/"+id+"/stream",String.class).getStatusCode().value()).isEqualTo(404);
        assertThat(call(HttpMethod.GET,"/animals/"+animal+"/videos",null,null).getBody().size()).isZero();
    }
}
