package com.digitalzoo.integration;

import com.digitalzoo.identification.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import org.bson.Document;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.*;
import org.springframework.test.context.*;
import org.springframework.test.context.bean.override.mockito.*;
import org.springframework.util.LinkedMultiValueMap;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

/** Real model/HTTP/native test DBs; catalogue view limited to newly owned fixtures, no external calls. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"app.assistant.auto-index=false"})
@ActiveProfiles("integration")
@ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class IdentificationInformationIT extends IntegrationSupport {
    @Autowired MongoTemplate mongo;
    @MockitoSpyBean IdentificationCatalog catalog;
    @MockitoBean GeneralAnimalReference reference;

    @Test void sameRealCattlePhotoKeepsPredictionAcrossAllFiveCatalogueStates()throws Exception{
        var admin=account(true);var visitor=account(false);String species=species(admin),animal=animal(admin,species);
        jdbc.update("UPDATE species SET scientific_name=? WHERE id=?","Bos taurus QA-"+code(),species);
        doAnswer(call->((List<IdentificationCatalog.Species>)call.callRealMethod()).stream().filter(s->s.id().equals(species)).toList()).when(catalog).species("cattle");
        doAnswer(call->((List<IdentificationCatalog.Animal>)call.callRealMethod()).stream().filter(a->a.id().equals(animal)).toList()).when(catalog).animals("cattle");
        when(reference.get("cattle")).thenReturn(new GeneralAnimalReference.Result("AVAILABLE","cattle","Cattle","Controlled general cattle reference.","","Wikipedia","https://en.wikipedia.org/wiki/Cattle","CC BY-SA 4.0","https://creativecommons.org/licenses/by-sa/4.0/","Wikipedia contributors",Instant.now(),1,Instant.now(),false));
        byte[] photo=Files.readAllBytes(Path.of("../.runtime/dependencies/identification-expansion/photos/cattle-taurine-2.jpg"));
        long uploads=jdbc.queryForObject("SELECT COUNT(*) FROM uploaded_files",Long.class);
        try{
            for(int state=0;state<5;state++){
                if(state==1)doReturn(List.of()).when(catalog).animals("cattle");
                if(state==2){jdbc.update("UPDATE animals SET lifecycle_status='ARCHIVED' WHERE id=?",animal);doAnswer(call->((List<IdentificationCatalog.Animal>)call.callRealMethod()).stream().filter(a->a.id().equals(animal)).toList()).when(catalog).animals("cattle");}
                if(state==3)jdbc.update("UPDATE species SET active=FALSE WHERE id=?",species);
                if(state==4)doThrow(new DataAccessResourceFailureException("Controlled SQL failure")).when(catalog).species("cattle");
                clearInvocations(catalog,reference);
                var body=new LinkedMultiValueMap<String,Object>();body.add("file",new ByteArrayResource(photo){@Override public String getFilename(){return "cattle.jpg";}});
                var headers=new HttpHeaders();headers.setBearerAuth(visitor.token());headers.setContentType(MediaType.MULTIPART_FORM_DATA);
                var result=http.exchange("/api/v1/identification",HttpMethod.POST,new HttpEntity<>(body,headers),JsonNode.class);
                assertThat(result.getStatusCode().value()).isEqualTo(200);assertThat(result.getBody().path("outcome").asText()).isEqualTo("IDENTIFIED");
                assertThat(result.getBody().path("label").asText()).isEqualTo("Cattle");assertThat(result.getBody().path("category").asText()).isEqualTo("cattle");
                assertThat(result.getBody().path("zooStatus").asText()).isEqualTo("NOT_REQUESTED");verifyNoInteractions(catalog,reference);
                var zoo=call(HttpMethod.GET,"/identification/zoo/cattle",null,visitor).getBody();
                assertThat(zoo.path("status").asText()).isEqualTo(state==0?"AVAILABLE":state==4?"UNAVAILABLE":"NO_MATCHES");
                if(state==3)assertThat(zoo.path("species").isEmpty()).isTrue();
                assertThat(call(HttpMethod.GET,"/identification/general/cattle",null,visitor).getBody().path("text").asText()).contains("general cattle");
            }
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM uploaded_files",Long.class)).isEqualTo(uploads);
        }finally{jdbc.update("UPDATE animals SET lifecycle_status='ARCHIVED' WHERE id=?",animal);jdbc.update("UPDATE species SET active=FALSE WHERE id=?",species);}
    }

    @Test void sameRealPhotoSurvivesActiveEmptyArchivedMissingSpeciesAndFailedCatalogue() throws Exception {
        var admin=account(true);var visitor=account(false);
        String species=species(admin),animal=animal(admin,species),enclosure=enclosure(admin,species,3);
        jdbc.update("UPDATE species SET scientific_name=? WHERE id=?","Panthera leo QA-"+code(),species);
        create("/animals/"+animal+"/movements",Map.of("enclosureId",enclosure,"reason","Owned identification fixture"),admin);
        Date now=Date.from(Instant.now());
        var doc=new Document("_id",animal).append("animalId",animal).append("schemaVersion",1).append("sourceRevision",1L)
                .append("lifecycle","PUBLISHED").append("isDemo",true).append("createdAt",now).append("updatedAt",now)
                .append("educationalSections",List.of()).append("sourceNotes","PRIVATE-NOTES-MUST-NOT-LEAK")
                .append("languages",new Document("en",new Document("title","Published fixture title")
                        .append("description","Published fixture education.").append("funFacts",List.of())));
        mongo.getCollection("animal_educational_content").insertOne(doc);
        // Filter real SQL results to this test's owned records; historical fixtures are never edited.
        doAnswer(call->((List<IdentificationCatalog.Species>)call.callRealMethod()).stream().filter(s->s.id().equals(species)).toList()).when(catalog).species("lion");
        doAnswer(call->((List<IdentificationCatalog.Animal>)call.callRealMethod()).stream().filter(a->a.id().equals(animal)).toList()).when(catalog).animals("lion");
        var general=new GeneralAnimalReference.Result("AVAILABLE","lion","Lion","Controlled sourced general description.","","Wikipedia","https://en.wikipedia.org/wiki/Lion","CC BY-SA 4.0","https://creativecommons.org/licenses/by-sa/4.0/","Wikipedia contributors",Instant.now(),1,Instant.now(),false);
        when(reference.get("lion")).thenReturn(general);
        byte[] photo=Files.readAllBytes(Path.of("../.runtime/dependencies/identification/photos/named-lion-4.jpg"));
        long uploads=jdbc.queryForObject("SELECT COUNT(*) FROM uploaded_files",Long.class);
        try {
            prediction(photo,visitor); // active catalogue
            var zoo=call(HttpMethod.GET,"/identification/zoo/lion",null,visitor);
            assertThat(zoo.getStatusCode().value()).isEqualTo(200);assertThat(zoo.getHeaders().getCacheControl()).contains("no-store");
            assertThat(zoo.getBody().path("status").asText()).isEqualTo("AVAILABLE");
            assertThat(zoo.getBody().at("/animals/0/id").asText()).isEqualTo(animal);
            assertThat(zoo.getBody().at("/animals/0/enclosureName").asText()).isEqualTo("Fixture habitat");
            assertThat(zoo.getBody().at("/animals/0/locationName").asText()).isEqualTo("Fixture habitat");
            assertThat(zoo.getBody().at("/education/0/description").asText()).isEqualTo("Published fixture education.");
            assertThat(zoo.getBody().toString()).doesNotContain("PRIVATE-NOTES","healthStatus","dietNotes","operationalDescription");
            mongo.getCollection("animal_educational_content").updateOne(new Document("_id",animal),new Document("$set",new Document("lifecycle","ARCHIVED")));
            assertThat(call(HttpMethod.GET,"/identification/zoo/lion",null,visitor).getBody().path("educationStatus").asText()).isEqualTo("NOT_PUBLISHED");

            doReturn(List.of()).when(catalog).animals("lion");
            prediction(photo,visitor); // species exists, no matching animal
            assertThat(call(HttpMethod.GET,"/identification/zoo/lion",null,visitor).getBody().path("status").asText()).isEqualTo("NO_MATCHES");
            assertThat(call(HttpMethod.GET,"/identification/general/lion",null,visitor).getBody().path("text").asText()).contains("Controlled sourced");

            jdbc.update("UPDATE animals SET lifecycle_status='ARCHIVED' WHERE id=?",animal);
            doAnswer(call->((List<IdentificationCatalog.Animal>)call.callRealMethod()).stream().filter(a->a.id().equals(animal)).toList()).when(catalog).animals("lion");
            prediction(photo,visitor); // real SQL excludes newly archived fixture
            assertThat(call(HttpMethod.GET,"/identification/zoo/lion",null,visitor).getBody().path("status").asText()).isEqualTo("NO_MATCHES");

            jdbc.update("UPDATE species SET active=FALSE WHERE id=?",species);
            prediction(photo,visitor); // no corresponding active catalogue species
            var absent=call(HttpMethod.GET,"/identification/zoo/lion",null,visitor).getBody();
            assertThat(absent.path("species").isEmpty()).isTrue();assertThat(absent.path("status").asText()).isEqualTo("NO_MATCHES");

            doThrow(new DataAccessResourceFailureException("Controlled SQL failure")).when(catalog).species("lion");
            prediction(photo,visitor);
            assertThat(call(HttpMethod.GET,"/identification/zoo/lion",null,visitor).getBody().path("status").asText()).isEqualTo("UNAVAILABLE");
            assertThat(call(HttpMethod.GET,"/identification/general/lion",null,visitor).getBody().path("status").asText()).isEqualTo("AVAILABLE");
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM uploaded_files",Long.class)).isEqualTo(uploads);
        } finally {
            // Retain only this run's owned test history in an archived state; no historical records deleted.
            jdbc.update("UPDATE animals SET lifecycle_status='ARCHIVED' WHERE id=?",animal);
            jdbc.update("UPDATE species SET active=FALSE WHERE id=?",species);
            mongo.getCollection("animal_educational_content").updateOne(new Document("_id",animal),new Document("$set",new Document("lifecycle","ARCHIVED")));
        }
    }
    private void prediction(byte[] photo,Account visitor) {
        clearInvocations(catalog,reference);
        var body=new LinkedMultiValueMap<String,Object>();body.add("file",new ByteArrayResource(photo){@Override public String getFilename(){return "animal.jpg";}});
        var headers=new HttpHeaders();headers.setBearerAuth(visitor.token());headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        var result=http.exchange("/api/v1/identification",HttpMethod.POST,new HttpEntity<>(body,headers),JsonNode.class);
        assertThat(result.getStatusCode().value()).isEqualTo(200);assertThat(result.getBody().path("outcome").asText()).isEqualTo("IDENTIFIED");
        assertThat(result.getBody().path("label").asText()).isEqualTo("Lion");assertThat(result.getBody().path("category").asText()).isEqualTo("lion");
        assertThat(result.getBody().path("zooStatus").asText()).isEqualTo("NOT_REQUESTED");verifyNoInteractions(catalog,reference);
    }
    @Test void protectsNewReadEndpointsAndRejectsUnreviewedCategories() {
        var visitor=account(false);var admin=account(true);var staff=account(false);
        jdbc.update("DELETE FROM user_roles WHERE user_id=?",staff.id());
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE code='STAFF'",staff.id());
        for(String endpoint:List.of("/identification/general/lion","/identification/zoo/lion")) {
            assertThat(call(HttpMethod.GET,endpoint,null,null).getStatusCode().value()).isEqualTo(401);
            assertThat(call(HttpMethod.GET,endpoint,null,staff).getStatusCode().value()).isEqualTo(403);
            assertThat(call(HttpMethod.GET,endpoint,null,visitor).getStatusCode().value()).isEqualTo(200);
            assertThat(call(HttpMethod.GET,endpoint,null,admin).getStatusCode().value()).isEqualTo(200);
        }
        assertThat(call(HttpMethod.GET,"/identification/zoo/arbitrary",null,visitor).getStatusCode().value()).isEqualTo(400);
    }
}
