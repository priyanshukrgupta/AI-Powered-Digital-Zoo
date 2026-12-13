package com.digitalzoo.integration;

import com.digitalzoo.auth.*;
import com.digitalzoo.security.AuthSettings;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.Pattern;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.boot.context.properties.bind.Binder;
import org.springframework.boot.autoconfigure.mail.MailProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.system.*;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpMethod;
import org.springframework.mail.javamail.*;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
    "app.auth.mail-mode=smtp","app.auth.mail-from=sender@example.test",
    "spring.mail.host=127.0.0.1","spring.mail.username=sender@example.test","spring.mail.password=fixture-smtp-password",
    // Only this loopback fixture omits TLS; a separate contract proves the
    // application's default mandatory TLS refuses this same plaintext server.
    "spring.mail.properties[mail.smtp.starttls.enable]=false","spring.mail.properties[mail.smtp.starttls.required]=false",
    "spring.mail.properties[mail.smtp.timeout]=15000"
})
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
@ExtendWith(OutputCaptureExtension.class)
class StaffSmtpInvitationIT extends IntegrationSupport {
    static final LocalSmtpServer server=new LocalSmtpServer();
    @DynamicPropertySource static void smtpPort(DynamicPropertyRegistry properties) { properties.add("spring.mail.port",server::port); }
    @Autowired AuthMailService mail;@Autowired AuthSettings settings;@Autowired ObjectMapper json;@Autowired Environment environment;
    final Map<String,String> fixtures=new LinkedHashMap<>();
    String invite(Account admin) {
        String address="mail-"+UUID.randomUUID()+"@example.test";
        String id=create("/admin/staff",Map.of("email",address,"displayName","SMTP invitation fixture","staffNumber",code(),"designation","ANIMAL_KEEPER","employmentStart","2026-01-01","permissions",List.of()),admin).get("id").asText();
        fixtures.put(id,address);return id;
    }
    com.fasterxml.jackson.databind.JsonNode status(Account admin,String id) {
        return call(HttpMethod.GET,"/users?search="+fixtures.get(id),null,admin).getBody().path("items").get(0).path("invitation");
    }
    String token(String id) { var match=Pattern.compile("\\?token=([A-Za-z0-9_-]+)").matcher(server.message(fixtures.get(id)).text());assertThat(match.find()).isTrue();return match.group(1); }
    void due(String id) { jdbc.update("UPDATE auth_mail_outbox m JOIN account_action_tokens t ON t.id=m.action_token_id SET m.next_attempt_at=UTC_TIMESTAMP(6) WHERE t.user_id=?",id); }
    AuthMailService transport(JavaMailSenderImpl sender) { return new AuthMailService(jdbc,settings,json,new StaticListableBeanFactory(Map.of("smtp",sender)).getBeanProvider(JavaMailSender.class),false,environment); }
    @AfterEach void retireOwnedFixtureMessages() {
        if(server.allowAcceptance!=null) server.allowAcceptance.countDown();
        server.allowAcceptance=null;server.waitingForAcceptance=null;server.rejectAuthentication=false;
        // Retire only messages made by this test, without deleting any account,
        // token or historical record and without touching another test's data.
        for(String id:fixtures.keySet()) jdbc.update("UPDATE auth_mail_outbox m JOIN account_action_tokens t ON t.id=m.action_token_id SET m.status='EXPIRED',m.encrypted_payload=NULL,m.lease_token=NULL,m.lease_until=NULL WHERE t.user_id=? AND m.status IN ('PENDING','FAILED')",id);
    }
    @AfterAll static void closeSmtp() throws Exception { server.close(); }

    @Test void smtpStatusWaitsForProviderAcceptanceThenActivationIsSingleUse(CapturedOutput output) throws Exception {
        var admin=account(true);String id=invite(admin);
        assertThat(status(admin,id).path("status").asText()).isEqualTo("PENDING");
        server.waitingForAcceptance=new CountDownLatch(1);server.allowAcceptance=new CountDownLatch(1);
        var sending=CompletableFuture.runAsync(mail::deliverPending);
        try {
            assertThat(server.waitingForAcceptance.await(10,TimeUnit.SECONDS)).isTrue();
            assertThat(status(admin,id).path("status").asText()).isEqualTo("PENDING");
            server.allowAcceptance.countDown();sending.get(15,TimeUnit.SECONDS);
        } finally { server.allowAcceptance.countDown(); }
        var delivered=status(admin,id);assertThat(delivered.path("status").asText()).isEqualTo("SENT");assertThat(delivered.path("channel").asText()).isEqualTo("SMTP");assertThat(delivered.path("deliveredAt").isNull()).isFalse();
        String raw=token(id);assertThat(server.message(fixtures.get(id)).text()).contains("/activate-staff?token=","This link expires at","can be used once").doesNotContain("Fixture-only-password-2026!");
        assertThat(call(HttpMethod.POST,"/auth/activate-staff",Map.of("token",raw+"invalid","password","Fixture-staff-password-2026!"),null).getStatusCode().value()).isEqualTo(400);
        var activation=Map.of("token",raw,"password","Fixture-staff-password-2026!");
        var first=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/auth/activate-staff",activation,null));
        var second=CompletableFuture.supplyAsync(()->call(HttpMethod.POST,"/auth/activate-staff",activation,null));
        assertThat(List.of(first.join().getStatusCode().value(),second.join().getStatusCode().value())).containsExactlyInAnyOrder(204,400);
        assertThat(status(admin,id).path("status").asText()).isEqualTo("ACTIVATED");
        assertThat(call(HttpMethod.POST,"/auth/login",Map.of("email",fixtures.get(id),"password","Fixture-staff-password-2026!"),null).getStatusCode().value()).isEqualTo(200);
        assertThat(delivered.toString()).doesNotContain(raw,"encrypted_payload",LocalSmtpServer.PASSWORD);
        assertThat(output.getAll()).doesNotContain(raw,LocalSmtpServer.PASSWORD);
    }
    @Test void authenticationFailureKeepsInvitationAndRetriesWithoutRecreatingAccount(CapturedOutput output) {
        var admin=account(true);String id=invite(admin);server.rejectAuthentication=true;mail.deliverPending();
        var failed=status(admin,id);assertThat(failed.path("status").asText()).isEqualTo("FAILED");assertThat(failed.path("errorCode").asText()).isEqualTo("SMTP_AUTHENTICATION_FAILED");assertThat(failed.path("deliveredAt").isNull()).isTrue();
        assertThat(jdbc.queryForObject("SELECT status FROM users WHERE id=?",String.class,id)).isEqualTo("PENDING_ACTIVATION");
        assertThat(jdbc.queryForObject("SELECT encrypted_payload FROM auth_mail_outbox WHERE recipient=?",String.class,fixtures.get(id))).isNotBlank().doesNotContain("token=");
        server.rejectAuthentication=false;due(id);mail.deliverPending();
        assertThat(status(admin,id).path("status").asText()).isEqualTo("SENT");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM users WHERE email_normalized=?",Integer.class,fixtures.get(id))).isEqualTo(1);
        assertThat(output.getAll()).doesNotContain(LocalSmtpServer.PASSWORD);
    }
    @Test void connectionFailureNeverClaimsSentOrFallsBackToAFile() throws Exception {
        var admin=account(true);String id=invite(admin);int unused;
        try(var socket=new ServerSocket(0,1,InetAddress.getLoopbackAddress())) { unused=socket.getLocalPort(); }
        var sender=new JavaMailSenderImpl();sender.setHost("127.0.0.1");sender.setPort(unused);sender.setUsername(LocalSmtpServer.USER);sender.setPassword(LocalSmtpServer.PASSWORD);sender.getJavaMailProperties().setProperty("mail.smtp.connectiontimeout","1000");
        transport(sender).deliverPending();
        var failed=status(admin,id);assertThat(failed.path("status").asText()).isEqualTo("FAILED");assertThat(failed.path("channel").asText()).isEqualTo("SMTP");assertThat(failed.path("errorCode").asText()).isEqualTo("SMTP_CONNECTION_OR_SEND_FAILED");
        String job=jdbc.queryForObject("SELECT id FROM auth_mail_outbox WHERE recipient=?",String.class,fixtures.get(id));
        assertThat(java.nio.file.Files.exists(java.nio.file.Path.of(settings.mailDirectory()).resolve(job+".txt"))).isFalse();
    }
    @Test void defaultGmailTlsConfigurationRefusesAPlaintextSmtpServer() throws Exception {
        var admin=account(true);String id=invite(admin);
        var defaults=new MockEnvironment();for(var source:new YamlPropertySourceLoader().load("application",new ClassPathResource("application.yml"))) defaults.getPropertySources().addLast(source);
        MailProperties properties=Binder.get(defaults).bind("spring.mail",MailProperties.class).get();
        assertThat(properties.getProperties()).containsEntry("mail.smtp.starttls.required","true").containsEntry("mail.smtp.ssl.checkserveridentity","true").containsEntry("mail.smtp.auth","true");
        var sender=new JavaMailSenderImpl();sender.setHost("127.0.0.1");sender.setPort(server.port());sender.setUsername(LocalSmtpServer.USER);sender.setPassword(LocalSmtpServer.PASSWORD);sender.getJavaMailProperties().putAll(properties.getProperties());
        transport(sender).deliverPending();
        assertThat(status(admin,id).path("status").asText()).isEqualTo("FAILED");
        assertThat(server.accepted.stream().filter(message->message.recipient().equals(fixtures.get(id)))).isEmpty();
    }
    @Test void expiredAndReplacedInvitationsCannotBeActivated() {
        var admin=account(true);String id=invite(admin);mail.deliverPending();String old=token(id);
        jdbc.update("UPDATE account_action_tokens SET expires_at=DATE_SUB(UTC_TIMESTAMP(6),INTERVAL 1 SECOND) WHERE user_id=?",id);
        assertThat(status(admin,id).path("status").asText()).isEqualTo("EXPIRED");
        assertThat(call(HttpMethod.POST,"/auth/activate-staff",Map.of("token",old,"password","Fixture-staff-password-2026!"),null).getStatusCode().value()).isEqualTo(400);
        assertThat(call(HttpMethod.POST,"/admin/staff/"+id+"/invitation",null,account(false)).getStatusCode().value()).isEqualTo(403);
        assertThat(call(HttpMethod.POST,"/admin/staff/"+id+"/invitation",null,admin).getStatusCode().value()).isEqualTo(202);
        assertThat(status(admin,id).path("status").asText()).isEqualTo("PENDING");mail.deliverPending();String replacement=token(id);assertThat(replacement.equals(old)).isFalse();
        assertThat(call(HttpMethod.POST,"/auth/activate-staff",Map.of("token",old,"password","Fixture-staff-password-2026!"),null).getStatusCode().value()).isEqualTo(400);
        assertThat(call(HttpMethod.POST,"/auth/activate-staff",Map.of("token",replacement,"password","Fixture-staff-password-2026!"),null).getStatusCode().value()).isEqualTo(204);
        assertThat(call(HttpMethod.POST,"/admin/staff/"+id+"/invitation",null,admin).getStatusCode().value()).isEqualTo(409);
    }
}
