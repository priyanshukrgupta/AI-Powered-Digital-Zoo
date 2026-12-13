package com.digitalzoo.integration;

import com.digitalzoo.auth.AuthMailService;
import com.digitalzoo.security.AuthSettings;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;

/** Additive, fictional accounts in the guarded test schemas; private test mail only. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="app.auth.mail-mode=file")
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class AdminInvitationIT extends IntegrationSupport {
    static final String PASSWORD="Invited-admin-fixture-2026!";
    @Autowired AuthMailService mail;@Autowired AuthSettings settings;
    @Autowired com.digitalzoo.user.UserController controller;
    record Invite(String id,String email) { }
    Invite invite(Account actor) {
        String email="admin-invite-"+UUID.randomUUID()+"@example.test";
        var created=call(HttpMethod.POST,"/admin/admins",Map.of("email",email,"displayName","Invited Admin Fixture"),actor);
        assertThat(created.getStatusCode().value()).isEqualTo(201);
        assertThat(created.getBody().path("status").asText()).isEqualTo("PENDING_ACTIVATION");
        assertThat(created.getBody().path("roles").toString()).isEqualTo("[\"ADMIN\"]");
        assertThat(created.getBody().toString()).doesNotContain("token=","passwordHash",PASSWORD);
        return new Invite(created.getBody().path("id").asText(),email);
    }
    String token(Invite invite) throws Exception {
        mail.deliverPending();
        String job=jdbc.queryForObject("SELECT id FROM auth_mail_outbox WHERE recipient=? ORDER BY created_at DESC LIMIT 1",String.class,invite.email());
        String content=Files.readString(Path.of(settings.mailDirectory()).resolve(job+".txt"));
        assertThat(content).contains("Activate your Admin account","not external email").doesNotContain(PASSWORD);
        var matcher=Pattern.compile("\\?token=([A-Za-z0-9_-]+)").matcher(content);assertThat(matcher.find()).isTrue();return matcher.group(1);
    }
    com.fasterxml.jackson.databind.JsonNode invitation(Account actor,Invite invite) {
        return call(HttpMethod.GET,"/users?search="+invite.email(),null,actor).getBody().path("items").get(0).path("invitation");
    }
    @Test void secondAdminActivatesSignsInSearchesNamesEmailsAndRolesAndIsAudited() throws Exception {
        var first=account(true);String name="OriginalAdmin"+code();
        jdbc.update("UPDATE users SET display_name=? WHERE id=?",name,first.id());
        String firstEmail=jdbc.queryForObject("SELECT email FROM users WHERE id=?",String.class,first.id());
        var second=invite(first);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM staff_profiles WHERE user_id=?",Integer.class,second.id())).isZero();
        assertThat(call(HttpMethod.POST,"/auth/login",Map.of("email",second.email(),"password",PASSWORD),null).getStatusCode().value()).isEqualTo(401);
        assertThat(call(HttpMethod.PATCH,"/users/"+second.id()+"/status",Map.of("status","ACTIVE"),first).getStatusCode().value()).isEqualTo(409);
        String raw=token(second);var pending=invitation(first,second);
        assertThat(pending.path("status").asText()).isEqualTo("PENDING");assertThat(pending.path("delivery").asText()).isEqualTo("FILE_READY");
        var body=Map.of("token",raw,"password",PASSWORD);
        var a=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/auth/activate-staff",body,null).getStatusCode().value());
        var b=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/auth/activate-staff",body,null).getStatusCode().value());
        assertThat(List.of(a.join(),b.join())).containsExactlyInAnyOrder(204,400);
        var login=call(HttpMethod.POST,"/auth/login",Map.of("email",second.email(),"password",PASSWORD),null);
        assertThat(login.getStatusCode().value()).isEqualTo(200);
        assertThat(login.getBody().at("/user/permissions").toString()).contains("user.manage");
        var signedIn=new Account(second.id(),login.getBody().path("accessToken").asText());
        for(String search:List.of(name,firstEmail)) {
            var found=call(HttpMethod.GET,"/users?search="+search,null,signedIn);
            assertThat(found.getStatusCode().value()).isEqualTo(200);
            assertThat(found.getBody().path("items").size()).isEqualTo(1);
            assertThat(found.getBody().at("/items/0/displayName").asText()).isEqualTo(name);
            assertThat(found.getBody().at("/items/0/email").asText()).isEqualTo(firstEmail);
            assertThat(found.getBody().at("/items/0/roles").asText()).contains("ADMIN");
        }
        var admins=call(HttpMethod.GET,"/users?search=ADMIN&size=100",null,signedIn).getBody().path("items");
        assertThat(admins.size()).isPositive();admins.forEach(row->assertThat(row.path("roles").asText()).contains("ADMIN"));
        assertThat(invitation(first,second).path("status").asText()).isEqualTo("ACTIVATED");
        assertThat(call(HttpMethod.POST,"/admin/admins/"+second.id()+"/invitation",null,first).getStatusCode().value()).isEqualTo(409);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM activity_logs WHERE entity_id=? AND action='ADMIN_INVITED' AND actor_id=?",Integer.class,second.id(),first.id())).isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM activity_logs WHERE entity_id=? AND action='ADMIN_ACTIVATED'",Integer.class,second.id())).isEqualTo(1);
        assertThat(call(HttpMethod.GET,"/dashboards/admin",null,signedIn).getStatusCode().value()).isEqualTo(200);
    }
    @Test void unauthorizedUsersCannotInviteGrantOrDiscoverAdminsEvenWithDirectUserManage() {
        var manager=account(true);var visitor=account(false);var staff=staff("SECURITY","user.manage").account();
        jdbc.update("INSERT INTO user_permissions(user_id,permission_id) SELECT ?,id FROM permissions WHERE code='user.manage'",visitor.id());
        var body=Map.of("email","forbidden-"+UUID.randomUUID()+"@example.test","displayName","Forbidden Admin");
        for(Account actor:Arrays.asList(null,visitor,staff)) {
            int denied=actor==null?401:403;
            assertThat(call(HttpMethod.POST,"/admin/admins",body,actor).getStatusCode().value()).isEqualTo(denied);
            assertThat(call(HttpMethod.PUT,"/users/"+visitor.id()+"/roles",Map.of("codes",List.of("ADMIN")),actor).getStatusCode().value()).isEqualTo(denied);
            assertThat(call(HttpMethod.GET,"/users?search=ADMIN",null,actor).getStatusCode().value()).isEqualTo(denied);
            assertThat(call(HttpMethod.POST,"/admin/admins/"+manager.id()+"/invitation",null,actor).getStatusCode().value()).isEqualTo(denied);
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE email_normalized=?",Integer.class,body.get("email"))).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM user_roles ur JOIN roles r ON r.id=ur.role_id WHERE ur.user_id=? AND r.code='ADMIN'",Integer.class,visitor.id())).isZero();
    }
    @Test void adminRoleWithoutUserManageIsRejectedByBackendMethodSecurity() {
        var context=org.springframework.security.core.context.SecurityContextHolder.createEmptyContext();
        context.setAuthentication(org.springframework.security.authentication.UsernamePasswordAuthenticationToken.authenticated("fixture",null,List.of(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_ADMIN"))));
        org.springframework.security.core.context.SecurityContextHolder.setContext(context);
        try {
            assertThatThrownBy(()->controller.administrator(null,new com.digitalzoo.user.UserController.AdminRequest("blocked@example.test","Blocked Admin")))
                    .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
            assertThatThrownBy(()->controller.roles(null,"fixture",new com.digitalzoo.user.UserController.Grants(Set.of("ADMIN"))))
                    .isInstanceOf(org.springframework.security.access.AccessDeniedException.class);
        } finally { org.springframework.security.core.context.SecurityContextHolder.clearContext(); }
    }
    @Test void reissueInvalidatesOldLinkAndRejectsExpiryTamperingDuplicatesAndInjectedRoles() throws Exception {
        var actor=account(true);var invite=invite(actor);String old=token(invite);
        assertThat(call(HttpMethod.POST,"/auth/activate-staff",Map.of("token",old+"tampered","password",PASSWORD),null).getStatusCode().value()).isEqualTo(400);
        jdbc.update("UPDATE account_action_tokens SET expires_at=DATE_SUB(UTC_TIMESTAMP(6),INTERVAL 1 MINUTE) WHERE user_id=?",invite.id());
        assertThat(invitation(actor,invite).path("status").asText()).isEqualTo("EXPIRED");
        assertThat(call(HttpMethod.POST,"/auth/activate-staff",Map.of("token",old,"password",PASSWORD),null).getStatusCode().value()).isEqualTo(400);
        assertThat(call(HttpMethod.POST,"/admin/admins/"+invite.id()+"/invitation",null,actor).getStatusCode().value()).isEqualTo(202);
        String fresh=token(invite);assertThat(fresh).isNotEqualTo(old);
        assertThat(call(HttpMethod.POST,"/auth/activate-staff",Map.of("token",old,"password",PASSWORD),null).getStatusCode().value()).isEqualTo(400);
        assertThat(call(HttpMethod.POST,"/auth/activate-staff",Map.of("token",fresh,"password",PASSWORD),null).getStatusCode().value()).isEqualTo(204);
        assertThat(call(HttpMethod.POST,"/admin/admins",Map.of("email",invite.email().toUpperCase(Locale.ROOT),"displayName","Duplicate Admin"),actor).getStatusCode().value()).isEqualTo(409);
        assertThat(call(HttpMethod.POST,"/admin/admins",Map.of("email","injected-"+UUID.randomUUID()+"@example.test","displayName","Injected Admin","password",PASSWORD,"roles",List.of("VISITOR")),actor).getStatusCode().value()).isEqualTo(400);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM activity_logs WHERE entity_id=? AND action='ADMIN_INVITATION_REISSUED'",Integer.class,invite.id())).isEqualTo(1);
    }
}
