package com.digitalzoo.integration;

import com.digitalzoo.identification.*;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.*;
import org.springframework.test.context.*;
import org.springframework.util.LinkedMultiValueMap;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"app.assistant.auto-index=false"})
@ActiveProfiles("integration")
@ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class IdentificationIT extends IntegrationSupport {
    @Autowired IdentificationCatalog catalog;
    @Test void enforcesActualHttpAuthenticationRoleAndReadOnlyLiveMapping()throws Exception {
        var visitor=account(false);var admin=account(true);var staff=account(false);
        jdbc.update("DELETE FROM user_roles WHERE user_id=?",staff.id());
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE code='STAFF'",staff.id());
        assertThat(call(HttpMethod.GET,"/identification/status",null,null).getStatusCode().value()).isEqualTo(401);
        assertThat(call(HttpMethod.GET,"/identification/status",null,staff).getStatusCode().value()).isEqualTo(403);
        assertThat(call(HttpMethod.GET,"/identification/status",null,visitor).getStatusCode().value()).isEqualTo(200);
        assertThat(call(HttpMethod.GET,"/identification/status",null,admin).getStatusCode().value()).isEqualTo(200);
        byte[] lion=Files.readAllBytes(Path.of("../.runtime/dependencies/identification/photos/named-lion-4.jpg"));
        assertThat(upload(lion,staff).getStatusCode().value()).isEqualTo(403);
        String species=species(admin);String animal=animal(admin,species);
        // A unique, explicitly fictional test taxon avoids overwriting an existing lion species.
        jdbc.update("UPDATE species SET scientific_name=? WHERE id=?","Panthera leo QA-"+code(),species);
        long files=jdbc.queryForObject("SELECT COUNT(*) FROM uploaded_files",Long.class);
        var response=upload(lion,visitor);
        assertThat(response.getStatusCode().value()).isEqualTo(200);
        assertThat(response.getHeaders().getCacheControl()).contains("no-store");
        assertThat(response.getBody().path("outcome").asText()).isEqualTo("IDENTIFIED");
        assertThat(response.getBody().toString()).doesNotContain("confidence","probability","storage_name","password");
        assertThat(catalog.animals("lion")).anyMatch(a->a.id().equals(animal));
        assertThat(upload(lion,admin).getStatusCode().value()).isEqualTo(200);
        jdbc.update("UPDATE animals SET lifecycle_status='ARCHIVED' WHERE id=?",animal);
        assertThat(catalog.animals("lion")).noneMatch(a->a.id().equals(animal));
        jdbc.update("UPDATE species SET active=FALSE WHERE id=?",species);
        assertThat(catalog.species("lion")).noneMatch(s->s.id().equals(species));
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM uploaded_files",Long.class)).isEqualTo(files);
        assertThat(upload("not an image".getBytes(),visitor).getStatusCode().value()).isEqualTo(400);
        assertThat(upload(new byte[5*1024*1024+1],visitor).getStatusCode().value()).isEqualTo(400);
        assertThat(upload(new byte[0],visitor).getStatusCode().value()).isEqualTo(400);
        var headers=new HttpHeaders();headers.setContentType(MediaType.MULTIPART_FORM_DATA);headers.setBearerAuth(visitor.token());
        var missing=http.exchange("/api/v1/identification",HttpMethod.POST,new HttpEntity<>(new LinkedMultiValueMap<String,Object>(),headers),JsonNode.class);
        assertThat(missing.getStatusCode().value()).isEqualTo(400);
    }
    private ResponseEntity<JsonNode> upload(byte[] bytes,Account actor){
        var body=new LinkedMultiValueMap<String,Object>();body.add("file",new ByteArrayResource(bytes){@Override public String getFilename(){return "animal.jpg";}});
        var headers=new HttpHeaders();headers.setContentType(MediaType.MULTIPART_FORM_DATA);headers.setBearerAuth(actor.token());headers.setOrigin("http://127.0.0.1:5173");
        return http.exchange("/api/v1/identification",HttpMethod.POST,new HttpEntity<>(body,headers),JsonNode.class);
    }
}
