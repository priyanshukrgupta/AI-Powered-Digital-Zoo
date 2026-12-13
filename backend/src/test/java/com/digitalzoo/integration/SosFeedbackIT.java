package com.digitalzoo.integration;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class SosFeedbackIT extends IntegrationSupport {
 String request(Account visitor,Account admin){return create("/sos",Map.of("category","OTHER","locationId",location(admin),"locationDetails","Beside the fixture landmark","description","Integration assistance fixture, not an actual emergency"),visitor).get("id").asText();}
 Map<String,Object> action(long version){return Map.of("version",version,"note","Fixture response note");}
 @Test void sosRequiresOwnershipCorrectEdgesAndCurrentResponderThenPreservesClosedHistory(){
  var admin=account(true);var visitor=account(false);var other=account(false);var responder=staff("SECURITY","sos.respond");String id=request(visitor,admin);
  assertThat(call(HttpMethod.GET,"/sos/"+id,null,other).getStatusCode().value()).isEqualTo(403);assertThat(call(HttpMethod.POST,"/sos/"+id+"/resolve",action(0),admin).getStatusCode().value()).isEqualTo(409);
  assertThat(call(HttpMethod.POST,"/sos/"+id+"/acknowledge",action(0),visitor).getStatusCode().value()).isEqualTo(403);
  assertThat(call(HttpMethod.POST,"/sos/"+id+"/acknowledge",action(0),admin).getStatusCode().value()).isEqualTo(200);
  assertThat(call(HttpMethod.POST,"/sos/"+id+"/assign",Map.of("version",1,"note","Fixture dispatcher confirmed responder availability","staffId",responder.profileId()),admin).getStatusCode().value()).isEqualTo(200);
  assertThat(call(HttpMethod.POST,"/sos/"+id+"/start",action(2),responder.account()).getStatusCode().value()).isEqualTo(200);
  assertThat(call(HttpMethod.POST,"/sos/"+id+"/resolve",action(2),responder.account()).getStatusCode().value()).isEqualTo(409);
  assertThat(call(HttpMethod.POST,"/sos/"+id+"/resolve",action(3),responder.account()).getStatusCode().value()).isEqualTo(200);
  assertThat(call(HttpMethod.POST,"/sos/"+id+"/close",action(4),responder.account()).getStatusCode().value()).isEqualTo(200);
  assertThat(jdbc.queryForObject("SELECT status FROM sos_requests WHERE id=?",String.class,id)).isEqualTo("CLOSED");assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sos_response_records WHERE sos_id=?",Integer.class,id)).isEqualTo(6);
  assertThat(call(HttpMethod.GET,"/sos/"+id,null,responder.account()).getStatusCode().value()).isEqualTo(200);assertThat(call(HttpMethod.POST,"/sos/"+id+"/start",action(5),admin).getStatusCode().value()).isEqualTo(409);
 }
 @Test void concurrentSosAssignmentHasOneActiveResponderAndStaleUpdateFails(){
  var admin=account(true);var visitor=account(false);var first=staff("SECURITY","sos.respond");var second=staff("SECURITY","sos.respond");String id=request(visitor,admin);call(HttpMethod.POST,"/sos/"+id+"/acknowledge",action(0),admin);
  var one=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/sos/"+id+"/assign",Map.of("version",1,"note","First fixture dispatch","staffId",first.profileId()),admin));var two=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/sos/"+id+"/assign",Map.of("version",1,"note","Second fixture dispatch","staffId",second.profileId()),admin));assertThat(List.of(one.join().getStatusCode().value(),two.join().getStatusCode().value()).stream().sorted().toList()).containsExactly(200,409);assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM sos_assignments WHERE sos_id=? AND ended_at IS NULL",Integer.class,id)).isEqualTo(1);
 }
 @Test void feedbackOriginalIsImmutableAndResponsesAreAdminOnlyAndVersioned(){
  var admin=account(true);var visitor=account(false);var other=account(false);String id=create("/feedback",Map.of("category","FACILITIES","rating",4,"comments","Original fixture feedback, preserve exactly."),visitor).get("id").asText();
  assertThat(call(HttpMethod.GET,"/feedback/"+id,null,other).getStatusCode().value()).isEqualTo(403);assertThat(call(HttpMethod.POST,"/feedback",Map.of("category","GENERAL","rating",6,"comments","Invalid rating"),visitor).getStatusCode().value()).isEqualTo(400);
  var response=Map.of("moderationStatus","RESOLVED","responseText","An actual human fixture response","version",0);
  assertThat(call(HttpMethod.PUT,"/feedback/"+id+"/response",response,visitor).getStatusCode().value()).isEqualTo(403);assertThat(call(HttpMethod.PUT,"/feedback/"+id+"/response",response,admin).getStatusCode().value()).isEqualTo(200);assertThat(call(HttpMethod.PUT,"/feedback/"+id+"/response",response,admin).getStatusCode().value()).isEqualTo(409);
  assertThat(jdbc.queryForObject("SELECT comments FROM visitor_feedback WHERE id=?",String.class,id)).isEqualTo("Original fixture feedback, preserve exactly.");assertThat(call(HttpMethod.GET,"/feedback/"+id,null,visitor).getBody().get("responseText").asText()).isEqualTo("An actual human fixture response");
 }
}
