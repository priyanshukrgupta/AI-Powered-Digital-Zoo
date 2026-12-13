package com.digitalzoo.integration;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class StaffScopeIT extends IntegrationSupport {
 @Test void keeperAccessRequiresBothGrantAndCurrentAssignment() {
  var admin=account(true);var keeper=account(false);String species=species(admin),animal=animal(admin,species),other=animal(admin,species),staff=UUID.randomUUID().toString();
  jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE code='STAFF'",keeper.id());
  jdbc.update("INSERT INTO staff_profiles(id,user_id,staff_number,designation,employment_start) VALUES(?,?,?,'ANIMAL_KEEPER','2026-01-01')",staff,keeper.id(),code());
  jdbc.update("INSERT INTO user_permissions(user_id,permission_id) SELECT ?,id FROM permissions WHERE code='animal.read'",keeper.id());
  assertThat(call(HttpMethod.GET,"/animals/"+animal+"/operations",null,keeper).getStatusCode().value()).isEqualTo(403);
  String assignment=create("/staff/assignments",Map.of("staffId",staff,"animalId",animal,"assignmentType","KEEPER","primary",true),admin).get("id").asText();
  assertThat(call(HttpMethod.GET,"/animals/"+animal+"/operations",null,keeper).getStatusCode().value()).isEqualTo(200);
  assertThat(call(HttpMethod.GET,"/animals/"+other+"/operations",null,keeper).getStatusCode().value()).isEqualTo(403);
  assertThat(call(HttpMethod.POST,"/staff/assignments/"+assignment+"/end",null,admin).getStatusCode().value()).isEqualTo(200);
  assertThat(call(HttpMethod.GET,"/animals/"+animal+"/operations",null,keeper).getStatusCode().value()).isEqualTo(403);
 }
}
