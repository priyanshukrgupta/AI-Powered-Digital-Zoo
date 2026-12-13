package com.digitalzoo.integration;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class MapPathsIT extends IntegrationSupport {
 @Test
 void landmarkPositionUpdatesRejectResponseOnlyFieldsAndPersistAcceptedPayload() {
     var admin = account(true);
     var original = create("/map/locations", Map.of(
             "code", code(), "name", "Position update fixture", "kind", "ENTRANCE",
             "x", 20, "y", 2, "description", "Isolated map-save regression",
             "accessible", true, "active", true), admin);
     String path = "/map/locations/" + original.get("id").asText();

     assertThat(call(HttpMethod.PUT, path, original, admin).getStatusCode().value()).isEqualTo(400);
     assertThat(call(HttpMethod.GET, path, null, admin).getBody()).isEqualTo(original);

     var update = (com.fasterxml.jackson.databind.node.ObjectNode) original.deepCopy();
     update.remove("id");
     update.put("x", 20.25);
     update.put("y", 3.5);
     var saved = call(HttpMethod.PUT, path, update, admin);
     assertThat(saved.getStatusCode().value()).isEqualTo(200);
     assertThat(saved.getBody().get("x").decimalValue()).isEqualByComparingTo("20.25");
     assertThat(saved.getBody().get("y").decimalValue()).isEqualByComparingTo("3.5");
     assertThat(saved.getBody().get("version").asLong()).isEqualTo(original.get("version").asLong() + 1);
     for (String field : List.of("id", "code", "name", "kind", "description", "accessible", "active")) {
         assertThat(saved.getBody().get(field)).isEqualTo(original.get(field));
     }
     assertThat(call(HttpMethod.GET, path, null, admin).getBody()).isEqualTo(saved.getBody());
     assertThat(call(HttpMethod.PUT, path, update, admin).getStatusCode().value()).isEqualTo(409);
     update.set("version", saved.getBody().get("version"));
     assertThat(call(HttpMethod.PUT, path, update, account(false)).getStatusCode().value()).isEqualTo(403);
 }
 @Test void realLandmarksAndPathsValidateCoordinatesAndAuthority(){var admin=account(true);String from=location(admin),to=location(admin);String path=create("/map/paths",Map.of("fromLocationId",from,"toLocationId",to,"lengthMeters",125.5,"accessible",true,"active",true),admin).get("id").asText();assertThat(call(HttpMethod.GET,"/map/paths/"+path,null,null).getStatusCode().value()).isEqualTo(200);assertThat(call(HttpMethod.POST,"/map/paths",Map.of("fromLocationId",from,"toLocationId",from,"lengthMeters",20,"accessible",true,"active",true),admin).getStatusCode().value()).isEqualTo(400);assertThat(call(HttpMethod.POST,"/map/locations",Map.of("code",code(),"name","Invalid coordinate","kind","OTHER","x",101,"y",50,"accessible",true,"active",true),admin).getStatusCode().value()).isEqualTo(400);assertThat(call(HttpMethod.POST,"/map/paths",Map.of("fromLocationId",from,"toLocationId",to,"lengthMeters",20,"accessible",true,"active",true),account(false)).getStatusCode().value()).isEqualTo(403);}
}
