package com.digitalzoo.integration;

import com.fasterxml.jackson.databind.JsonNode;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import static org.assertj.core.api.Assertions.*;

abstract class IntegrationSupport {
    @Autowired TestRestTemplate http; @Autowired JdbcTemplate jdbc;
    record Account(String id,String token) { }
    record StaffFixture(Account account,String profileId) { }
    StaffFixture staff(String designation,String...permissions) {
        Account actor=account(false);String id=UUID.randomUUID().toString();
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE code='STAFF'",actor.id());
        jdbc.update("INSERT INTO staff_profiles(id,user_id,staff_number,designation,employment_start) VALUES(?,?,?,?,'2026-01-01')",id,actor.id(),code(),designation);
        for(String permission:permissions) jdbc.update("INSERT INTO user_permissions(user_id,permission_id) SELECT ?,id FROM permissions WHERE code=?",actor.id(),permission);
        return new StaffFixture(actor,id);
    }
    String code() { return UUID.randomUUID().toString().substring(0,12); }
    Account account(boolean admin) {
        var result=call(HttpMethod.POST,"/auth/register",Map.of("email","workflow-"+UUID.randomUUID()+"@example.test","displayName","Workflow Fixture","password","Fixture-only-password-2026!"),null);
        assertThat(result.getStatusCode().value()).withFailMessage("Registration status %s",result.getStatusCode()).isEqualTo(201);
        String id=result.getBody().at("/user/id").asText();
        if(admin) jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE code='ADMIN'",id);
        return new Account(id,result.getBody().get("accessToken").asText());
    }
    ResponseEntity<JsonNode> call(HttpMethod method,String path,Object body,Account actor) {
        var headers=new HttpHeaders();headers.setContentType(MediaType.APPLICATION_JSON);headers.setOrigin("http://127.0.0.1:5173");headers.set("Idempotency-Key",UUID.randomUUID().toString());
        if(actor!=null) headers.setBearerAuth(actor.token());
        if(method!=HttpMethod.GET&&actor==null) {
            var csrf=http.getForEntity("/api/v1/auth/csrf",JsonNode.class);
            String cookie=csrf.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).stream().filter(value->value.startsWith("XSRF-TOKEN=")).findFirst().orElseThrow().split(";",2)[0];
            headers.set(HttpHeaders.COOKIE,cookie);headers.set("X-XSRF-TOKEN",cookie.substring("XSRF-TOKEN=".length()));
        }
        return http.exchange("/api/v1"+path,method,new HttpEntity<>(body,headers),JsonNode.class);
    }
    JsonNode create(String path,Object body,Account actor) {
        var result=call(HttpMethod.POST,path,body,actor);assertThat(result.getStatusCode().value()).withFailMessage("POST %s status %s code %s",path,result.getStatusCode(),result.getBody()==null?"":result.getBody().path("code")).isBetween(200,202);return result.getBody();
    }
    String species(Account admin) { return create("/species",Map.of("speciesCode",code(),"commonName","Fixture species "+code(),"scientificName","Fixture "+code(),"category","MAMMAL","dietType","HERBIVORE","conservationStatus","LC","description","Integration fixture","active",true),admin).get("id").asText(); }
    String animal(Account admin,String species) { return create("/animals",Map.of("animalCode",code(),"name","Fixture animal","speciesId",species,"gender","UNKNOWN","registrationDate","2026-01-01","healthStatus","HEALTHY"),admin).get("id").asText(); }
    String location(Account admin) { return create("/map/locations",Map.of("code",code(),"name","Fixture habitat","kind","ENCLOSURE","x",40,"y",50,"accessible",true,"active",true),admin).get("id").asText(); }
    String enclosure(Account admin,String species,int capacity) { return create("/enclosures",Map.of("code",code(),"name","Fixture habitat","enclosureType","PADDOCK","locationId",location(admin),"maxCapacity",capacity,"habitatDescription","Fixture habitat","maintenanceStatus","OPEN","active",true,"allowedSpeciesIds",List.of(species)),admin).get("id").asText(); }
}
