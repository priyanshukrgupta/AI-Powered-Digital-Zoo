package com.digitalzoo.integration;

import com.digitalzoo.auth.*;
import com.digitalzoo.security.AuthSettings;
import com.fasterxml.jackson.databind.JsonNode;
import java.nio.file.*;
import java.time.Instant;
import java.util.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import static org.assertj.core.api.Assertions.*;

/** Additive fixtures only, restricted to the existing dedicated test databases. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration")
@ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class AuthenticationWorkflowIT {
    private static final String PASSWORD="Fixture-only-strong-password-2026!";
    @Autowired TestRestTemplate http;@Autowired JdbcTemplate jdbc;@Autowired AuthMailService mail;
    @Autowired AuthSettings settings;@Autowired JwtEncoder encoder;@Autowired JwtDecoder decoder;
    record Account(String id,String email,String access,String refresh) { }
    String email() { return "auth-"+UUID.randomUUID()+"@example.test"; }
    ResponseEntity<JsonNode> request(HttpMethod method,String path,Object body,String access,String refresh) {
        var headers=new HttpHeaders();headers.setContentType(MediaType.APPLICATION_JSON);headers.setOrigin("http://127.0.0.1:5173");
        if(access!=null) headers.setBearerAuth(access);
        var cookies=new ArrayList<String>();
        if(refresh!=null) cookies.add("ZOO_REFRESH="+refresh);
        if(method!=HttpMethod.GET) {
            var csrf=http.getForEntity("/api/v1/auth/csrf",JsonNode.class);
            String value=cookie(csrf,"XSRF-TOKEN");assertThat(value).isNotBlank();
            headers.set("X-XSRF-TOKEN",value);cookies.add("XSRF-TOKEN="+value);
        }
        if(!cookies.isEmpty()) headers.set(HttpHeaders.COOKIE,String.join("; ",cookies));
        return http.exchange(path,method,new HttpEntity<>(body,headers),JsonNode.class);
    }
    String cookie(ResponseEntity<?> result,String name) {
        return result.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).stream().filter(value->value.startsWith(name+"="))
                .map(value->value.substring(name.length()+1).split(";",2)[0]).findFirst().orElse("");
    }
    Account register() {
        String email=email();var result=request(HttpMethod.POST,"/api/v1/auth/register",Map.of("email",email,"displayName","Authentication Test Visitor","password",PASSWORD),null,null);
        assertThat(result.getStatusCode().value()).isEqualTo(201);
        return new Account(result.getBody().at("/user/id").asText(),email,result.getBody().get("accessToken").asText(),cookie(result,"ZOO_REFRESH"));
    }
    Account administrator() {
        Account account=register();jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE code='ADMIN'",account.id());return account;
    }
    ResponseEntity<JsonNode> login(String email,String password) { return request(HttpMethod.POST,"/api/v1/auth/login",Map.of("email",email,"password",password),null,null); }
    String deliveredToken(String recipient) throws Exception {
        mail.deliverPending();var row=jdbc.queryForMap("SELECT id,status,encrypted_payload FROM auth_mail_outbox WHERE recipient=? ORDER BY created_at DESC LIMIT 1",recipient);
        assertThat(row.get("status")).isEqualTo("SENT");assertThat(row.get("encrypted_payload")).isNull();
        String content=Files.readString(Path.of(settings.mailDirectory()).resolve(row.get("id")+".txt"));
        var match=Pattern.compile("\\?token=([A-Za-z0-9_-]+)").matcher(content);assertThat(match.find()).isTrue();return match.group(1);
    }
    @Test void registrationHashesPasswordsRejectsDuplicatesAndNeverGrantsElevatedRoles() {
        Account visitor=register();
        var view=request(HttpMethod.GET,"/api/v1/auth/me",null,visitor.access(),null);
        assertThat(view.getBody().get("roles").toString()).isEqualTo("[\"VISITOR\"]");
        assertThat(jdbc.queryForObject("SELECT password_hash FROM users WHERE id=?",String.class,visitor.id())).startsWith("$2").isNotEqualTo(PASSWORD);
        assertThat(login(visitor.email(),"incorrect-password").getStatusCode().value()).isEqualTo(401);
        assertThat(request(HttpMethod.POST,"/api/v1/auth/register",Map.of("email",visitor.email().toUpperCase(Locale.ROOT),"displayName","Duplicate Visitor","password",PASSWORD),null,null).getStatusCode().value()).isEqualTo(409);
        assertThat(request(HttpMethod.POST,"/api/v1/auth/register",Map.of("email",email(),"displayName","Injected Role","password",PASSWORD,"roles",List.of("ADMIN")),null,null).getStatusCode().value()).isEqualTo(400);
        assertThat(request(HttpMethod.GET,"/api/v1/users",null,visitor.access(),null).getStatusCode().value()).isEqualTo(403);
        assertThat(request(HttpMethod.GET,"/api/v1/dashboards/admin",null,visitor.access(),null).getStatusCode().value()).isEqualTo(403);
        assertThat(request(HttpMethod.GET,"/api/v1/dashboards/visitor",null,visitor.access(),null).getStatusCode().value()).isEqualTo(200);
    }
    @Test void refreshRotatesAndReplayRevokesTheEntireFamily() {
        Account account=register();var rotated=request(HttpMethod.POST,"/api/v1/auth/refresh",null,null,account.refresh());
        assertThat(rotated.getStatusCode().value()).isEqualTo(200);String next=cookie(rotated,"ZOO_REFRESH");
        assertThat(next.equals(account.refresh())).isFalse();
        assertThat(request(HttpMethod.POST,"/api/v1/auth/refresh",null,null,account.refresh()).getStatusCode().value()).isEqualTo(401);
        assertThat(request(HttpMethod.POST,"/api/v1/auth/refresh",null,null,next).getStatusCode().value()).isEqualTo(401);
        assertThat(request(HttpMethod.GET,"/api/v1/auth/me",null,rotated.getBody().get("accessToken").asText(),null).getStatusCode().value()).isEqualTo(401);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM refresh_tokens WHERE user_id=?",Integer.class,account.id())).isEqualTo(2);
    }
    @Test void concurrentRefreshCannotIssueTwoValidSuccessors() {
        Account account=register();
        var first=java.util.concurrent.CompletableFuture.supplyAsync(()->request(HttpMethod.POST,"/api/v1/auth/refresh",null,null,account.refresh()));
        var second=java.util.concurrent.CompletableFuture.supplyAsync(()->request(HttpMethod.POST,"/api/v1/auth/refresh",null,null,account.refresh()));
        var responses=List.of(first.join(),second.join());
        assertThat(responses.stream().map(response->response.getStatusCode().value()).sorted().toList()).containsExactly(200,401);
        var issued=responses.stream().filter(response->response.getStatusCode().value()==200).findFirst().orElseThrow();
        assertThat(request(HttpMethod.GET,"/api/v1/auth/me",null,issued.getBody().get("accessToken").asText(),null).getStatusCode().value()).isEqualTo(401);
    }
    @Test void logoutRevokesAccessAndRefreshAndCookieIsHttpOnly() {
        Account account=register();var loggedIn=login(account.email(),PASSWORD);
        String refresh=cookie(loggedIn,"ZOO_REFRESH");
        assertThat(loggedIn.getHeaders().getOrEmpty(HttpHeaders.SET_COOKIE).stream().filter(value->value.startsWith("ZOO_REFRESH=")).findFirst().orElseThrow())
                .contains("HttpOnly","SameSite=Strict","Path=/api/v1/auth");
        String access=loggedIn.getBody().get("accessToken").asText();
        assertThat(request(HttpMethod.POST,"/api/v1/auth/logout",null,null,refresh).getStatusCode().value()).isEqualTo(204);
        assertThat(request(HttpMethod.GET,"/api/v1/auth/me",null,access,null).getStatusCode().value()).isEqualTo(401);
        assertThat(request(HttpMethod.POST,"/api/v1/auth/refresh",null,null,refresh).getStatusCode().value()).isEqualTo(401);
    }
    @Test void cookieAuthRequiresCsrfAndTrustedOrigin() {
        Account account=register();var headers=new HttpHeaders();headers.setOrigin("http://127.0.0.1:5173");headers.set(HttpHeaders.COOKIE,"ZOO_REFRESH="+account.refresh());
        assertThat(http.exchange("/api/v1/auth/refresh",HttpMethod.POST,new HttpEntity<>(null,headers),String.class).getStatusCode().value()).isEqualTo(403);
        headers.setOrigin("https://untrusted.example");
        assertThat(http.exchange("/api/v1/auth/refresh",HttpMethod.POST,new HttpEntity<>(null,headers),String.class).getStatusCode().value()).isEqualTo(403);
    }
    @Test void profileIsSelfScopedAndCannotChangeRoles() {
        Account account=register(),other=register();
        var update=request(HttpMethod.PATCH,"/api/v1/auth/profile",Map.of("displayName","Updated Visitor","phone","1234567890","preferredLanguage","kn"),account.access(),null);
        assertThat(update.getStatusCode().value()).isEqualTo(200);assertThat(update.getBody().get("id").asText()).isEqualTo(account.id());
        assertThat(update.getBody().get("preferredLanguage").asText()).isEqualTo("kn");
        assertThat(request(HttpMethod.GET,"/api/v1/users/"+other.id(),null,account.access(),null).getStatusCode().value()).isEqualTo(403);
        assertThat(request(HttpMethod.PATCH,"/api/v1/auth/profile",Map.of("displayName","Bad Grant","roles",List.of("ADMIN")),account.access(),null).getStatusCode().value()).isEqualTo(400);
    }
    @Test void changingPasswordRevokesAllSessionsAndOldPassword() {
        Account account=register();String changed="Another-fixture-password-2026!";
        assertThat(request(HttpMethod.POST,"/api/v1/auth/change-password",Map.of("currentPassword",PASSWORD,"newPassword",changed),account.access(),null).getStatusCode().value()).isEqualTo(204);
        assertThat(request(HttpMethod.GET,"/api/v1/auth/me",null,account.access(),null).getStatusCode().value()).isEqualTo(401);
        assertThat(request(HttpMethod.POST,"/api/v1/auth/refresh",null,null,account.refresh()).getStatusCode().value()).isEqualTo(401);
        assertThat(login(account.email(),PASSWORD).getStatusCode().value()).isEqualTo(401);
        assertThat(login(account.email(),changed).getStatusCode().value()).isEqualTo(200);
    }
    @Test void forgotAndResetUseRealPrivateDeliveryAndOneUseTokens() throws Exception {
        Account account=register();
        var known=request(HttpMethod.POST,"/api/v1/auth/forgot-password",Map.of("email",account.email()),null,null);
        var unknown=request(HttpMethod.POST,"/api/v1/auth/forgot-password",Map.of("email",email()),null,null);
        assertThat(known.getStatusCode().value()).isEqualTo(202);assertThat(known.getBody()).isEqualTo(unknown.getBody());
        String encrypted=jdbc.queryForObject("SELECT encrypted_payload FROM auth_mail_outbox WHERE recipient=? ORDER BY created_at DESC LIMIT 1",String.class,account.email());
        assertThat(encrypted).doesNotContain("http",account.email(),"token=");
        String token=deliveredToken(account.email());
        var body=Map.of("token",token,"password","Reset-fixture-password-2026!");
        assertThat(request(HttpMethod.POST,"/api/v1/auth/reset-password",body,null,null).getStatusCode().value()).isEqualTo(204);
        assertThat(request(HttpMethod.POST,"/api/v1/auth/reset-password",body,null,null).getStatusCode().value()).isEqualTo(400);
        assertThat(request(HttpMethod.GET,"/api/v1/auth/me",null,account.access(),null).getStatusCode().value()).isEqualTo(401);
        assertThat(login(account.email(),"Reset-fixture-password-2026!").getStatusCode().value()).isEqualTo(200);
    }
    @Test void staffInvitationActivationPermissionsAndDeactivationWork() throws Exception {
        Account admin=administrator();String staffEmail=email();
        var created=request(HttpMethod.POST,"/api/v1/admin/staff",Map.of("email",staffEmail,"displayName","Invited Test Keeper","staffNumber","TEST-"+UUID.randomUUID().toString().substring(0,12),"designation","ANIMAL_KEEPER","employmentStart","2026-11-06","permissions",List.of("feeding.complete")),admin.access(),null);
        assertThat(created.getStatusCode().value()).isEqualTo(201);String id=created.getBody().get("id").asText();
        assertThat(created.getBody().get("status").asText()).isEqualTo("PENDING_ACTIVATION");
        assertThat(login(staffEmail,PASSWORD).getStatusCode().value()).isEqualTo(401);
        String token=deliveredToken(staffEmail);
        assertThat(request(HttpMethod.POST,"/api/v1/auth/activate-staff",Map.of("token",token,"password",PASSWORD),null,null).getStatusCode().value()).isEqualTo(204);
        var login=login(staffEmail,PASSWORD);assertThat(login.getStatusCode().value()).isEqualTo(200);
        String access=login.getBody().get("accessToken").asText();
        assertThat(login.getBody().at("/user/roles").toString()).isEqualTo("[\"STAFF\"]");
        assertThat(login.getBody().at("/user/permissions").toString()).contains("feeding.complete").doesNotContain("emergency.publish");
        assertThat(request(HttpMethod.GET,"/api/v1/users",null,access,null).getStatusCode().value()).isEqualTo(403);
        assertThat(request(HttpMethod.GET,"/api/v1/dashboards/staff",null,access,null).getStatusCode().value()).isEqualTo(200);
        assertThat(request(HttpMethod.PATCH,"/api/v1/users/"+id+"/status",Map.of("status","INACTIVE"),admin.access(),null).getStatusCode().value()).isEqualTo(200);
        assertThat(request(HttpMethod.GET,"/api/v1/auth/me",null,access,null).getStatusCode().value()).isEqualTo(401);
        assertThat(login(staffEmail,PASSWORD).getStatusCode().value()).isEqualTo(401);
    }
    @Test void changedGrantsTakeEffectForAlreadyIssuedTokens() {
        Account admin=administrator(),visitor=register();
        assertThat(request(HttpMethod.PUT,"/api/v1/users/"+visitor.id()+"/permissions",Map.of("codes",List.of("animal.read")),admin.access(),null).getStatusCode().value()).isEqualTo(200);
        assertThat(request(HttpMethod.GET,"/api/v1/auth/me",null,visitor.access(),null).getStatusCode().value()).isEqualTo(401);
        var login=login(visitor.email(),PASSWORD);assertThat(login.getBody().at("/user/directPermissions").toString()).contains("animal.read");
        assertThat(request(HttpMethod.GET,"/api/v1/audit-logs",null,admin.access(),null).getStatusCode().value()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM activity_logs WHERE entity_id=? AND action='ACCOUNT_GRANTS_UPDATED'",Integer.class,visitor.id())).isEqualTo(1);
    }
    @Test void expiredAndTamperedJwtAreRejected() {
        Account account=register();String[] parts=account.access().split("\\.");
        parts[2]=(parts[2].charAt(0)=='a'?"b":"a")+parts[2].substring(1);
        assertThat(request(HttpMethod.GET,"/api/v1/auth/me",null,String.join(".",parts),null).getStatusCode().value()).isEqualTo(401);
        var original=decoder.decode(account.access());
        var claims=JwtClaimsSet.builder().issuer(settings.issuer()).audience(List.of(settings.audience())).subject(account.id())
                .issuedAt(Instant.now().minusSeconds(1200)).expiresAt(Instant.now().minusSeconds(180)).claim("sid",original.getClaimAsString("sid")).claim("security_version",0).build();
        String expired=encoder.encode(JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(),claims)).getTokenValue();
        assertThat(request(HttpMethod.GET,"/api/v1/auth/me",null,expired,null).getStatusCode().value()).isEqualTo(401);
    }
    @Test void expiredResetAndOverlongUtf8PasswordsAreRejected() throws Exception {
        Account account=register();
        assertThat(request(HttpMethod.POST,"/api/v1/auth/forgot-password",Map.of("email",account.email()),null,null).getStatusCode().value()).isEqualTo(202);
        String expired=deliveredToken(account.email());
        jdbc.update("UPDATE account_action_tokens SET expires_at=DATE_SUB(UTC_TIMESTAMP(6),INTERVAL 1 MINUTE) WHERE user_id=?",account.id());
        assertThat(request(HttpMethod.POST,"/api/v1/auth/reset-password",Map.of("token",expired,"password",PASSWORD),null,null).getStatusCode().value()).isEqualTo(400);
        assertThat(request(HttpMethod.POST,"/api/v1/auth/register",Map.of("email",email(),"displayName","Unicode Password Test","password","界".repeat(30)),null,null).getStatusCode().value()).isEqualTo(400);
    }
}
