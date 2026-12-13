package com.digitalzoo.integration;

import com.digitalzoo.document.DocumentDelivery;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import javax.imageio.ImageIO;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.*;
import org.springframework.test.context.*;
import org.springframework.util.LinkedMultiValueMap;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class DocumentWorkflowIT extends IntegrationSupport {
    @Autowired DocumentDelivery delivery;@Autowired MongoTemplate mongo;
    @Autowired org.springframework.transaction.PlatformTransactionManager transactionManager;
    @Test void rollbackProducesNoJobAndExpiredLeaseReplayDoesNotDuplicateContent() {
        var admin=account(true);String animal=animal(admin,species(admin));
        new org.springframework.transaction.support.TransactionTemplate(transactionManager).executeWithoutResult(status->{delivery.enqueue(animal,"EDUCATION",Map.of("animalId",animal,"lifecycle","ARCHIVED"),0L);status.setRollbackOnly();});
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM outbox_events WHERE aggregate_id=?",Integer.class,animal)).isZero();
        new org.springframework.transaction.support.TransactionTemplate(transactionManager).executeWithoutResult(status->delivery.enqueue(animal,"EDUCATION",Map.of("animalId",animal,"lifecycle","ARCHIVED"),0L));
        delivery.deliverPending();jdbc.update("UPDATE outbox_events SET status='PROCESSING',lease_owner=?,lease_until=TIMESTAMPADD(SECOND,-5,UTC_TIMESTAMP(6)),completed_at=NULL WHERE aggregate_id=?",UUID.randomUUID().toString(),animal);
        delivery.deliverPending();assertThat(mongo.getCollection("animal_educational_content").countDocuments(new Document("_id",animal))).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT status FROM document_sync_states WHERE aggregate_id=?",String.class,animal)).isEqualTo("SYNCED");
    }
    @Test void durableHumanContentUsesRevisionGuardAndArchiveTombstone() {
        var admin=account(true);String animal=animal(admin,species(admin));var body=Map.of("languages",Map.of("en",Map.of("title","Keeper-authored story","description","A real integration fixture written by a human.","funFacts",List.of("A fixture fact"))),"sourceNotes","Test keeper","sourceRevision",0);
        assertThat(call(HttpMethod.PUT,"/animals/"+animal+"/education",body,admin).getStatusCode().value()).isEqualTo(202);
        assertThat(call(HttpMethod.GET,"/animals/"+animal+"/education",null,null).getBody().get("available").asBoolean()).isFalse();
        delivery.deliverPending();var stored=mongo.getCollection("animal_educational_content").find(new Document("_id",animal)).first();assertThat(stored).isNotNull();assertThat(stored.get("sourceRevision")).isInstanceOf(Long.class);assertThat(stored.getLong("sourceRevision")).isEqualTo(1L);
        assertThat(call(HttpMethod.GET,"/animals/"+animal+"/education",null,null).getBody().get("available").asBoolean()).isTrue();
        assertThat(call(HttpMethod.PUT,"/animals/"+animal+"/education",body,admin).getStatusCode().value()).isEqualTo(409);
        call(HttpMethod.DELETE,"/animals/"+animal,null,admin);delivery.deliverPending();
        assertThat(mongo.getCollection("animal_educational_content").find(new Document("_id",animal)).first().getString("lifecycle")).isEqualTo("ARCHIVED");
        assertThat(call(HttpMethod.GET,"/animals/"+animal+"/education",null,null).getStatusCode().value()).isEqualTo(404);
    }
    @Test void realImagesAreReencodedAndExecutableUploadsAreRejected() throws Exception {
        var admin=account(true);String animal=animal(admin,species(admin));var bytes=new ByteArrayOutputStream();ImageIO.write(new BufferedImage(10,10,BufferedImage.TYPE_INT_RGB),"png",bytes);
        var result=upload(animal,admin,bytes.toByteArray(),"../../unsafe.php");assertThat(result.getStatusCode().value()).isEqualTo(201);String id=result.getBody().get("id").asText();
        var file=http.getForEntity("/api/v1/files/"+id,byte[].class);assertThat(file.getStatusCode().value()).isEqualTo(200);assertThat(file.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
        assertThat(upload(animal,admin,"<script>alert(1)</script>".getBytes(),"pretend.png").getStatusCode().value()).isEqualTo(400);
        delivery.deliverPending();assertThat(mongo.getCollection("animal_media_metadata").find(new Document("_id",id)).first()).isNotNull();
        assertThat(call(HttpMethod.DELETE,"/animals/"+animal+"/images/"+id,null,admin).getStatusCode().value()).isEqualTo(204);
        assertThat(http.getForEntity("/api/v1/files/"+id,String.class).getStatusCode().value()).isEqualTo(404);
        var qr=http.getForEntity("/api/v1/animals/"+animal+"/qr",byte[].class);assertThat(qr.getStatusCode().value()).isEqualTo(200);assertThat(qr.getHeaders().getContentType()).isEqualTo(MediaType.IMAGE_PNG);
    }
    private ResponseEntity<JsonNode> upload(String animal,Account admin,byte[] bytes,String name) {
        var headers=new HttpHeaders();headers.setBearerAuth(admin.token());headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        var body=new LinkedMultiValueMap<String,Object>();body.add("file",new ByteArrayResource(bytes){@Override public String getFilename(){return name;}});body.add("altText","A test animal image");
        return http.exchange("/api/v1/animals/"+animal+"/images",HttpMethod.POST,new HttpEntity<>(body,headers),JsonNode.class);
    }
}
