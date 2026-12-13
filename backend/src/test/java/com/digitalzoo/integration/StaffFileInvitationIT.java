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

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties="app.auth.mail-mode=file")
@ActiveProfiles("integration") @ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class StaffFileInvitationIT extends IntegrationSupport {
    @Autowired AuthMailService mail;@Autowired AuthSettings settings;
    record Staff(String id,String email) { }
    Staff invite(Account admin) {
        String address="file-invite-"+UUID.randomUUID()+"@example.test";
        return new Staff(create("/admin/staff",Map.of("email",address,"displayName","Private file invitation fixture","staffNumber",code(),"designation","ANIMAL_KEEPER","employmentStart","2026-01-01","permissions",List.of()),admin).get("id").asText(),address);
    }
    com.fasterxml.jackson.databind.JsonNode status(Account admin,Staff staff) { return call(HttpMethod.GET,"/users?search="+staff.email(),null,admin).getBody().path("items").get(0).path("invitation"); }
    @Test void localFileIsNotReportedAsSmtpSentAndStillActivatesTheExistingWorkflow() throws Exception {
        var admin=account(true);var staff=invite(admin);
        var configuration=call(HttpMethod.GET,"/admin/staff/invitations/delivery",null,admin);
        assertThat(configuration.getBody().path("channel").asText()).isEqualTo("LOCAL_FILE");
        mail.deliverPending();var state=status(admin,staff);
        assertThat(state.path("status").asText()).isEqualTo("PENDING");assertThat(state.path("channel").asText()).isEqualTo("LOCAL_FILE");assertThat(state.path("delivery").asText()).isEqualTo("FILE_READY");
        String job=jdbc.queryForObject("SELECT id FROM auth_mail_outbox WHERE recipient=?",String.class,staff.email());
        String content=Files.readString(Path.of(settings.mailDirectory()).resolve(job+".txt"));
        assertThat(content).contains("not external email");var match=Pattern.compile("\\?token=([A-Za-z0-9_-]+)").matcher(content);assertThat(match.find()).isTrue();
        assertThat(call(HttpMethod.POST,"/auth/activate-staff",Map.of("token",match.group(1),"password","File-fixture-password-2026!"),null).getStatusCode().value()).isEqualTo(204);
        assertThat(status(admin,staff).path("status").asText()).isEqualTo("ACTIVATED");
        assertThat(jdbc.queryForObject("SELECT encrypted_payload FROM auth_mail_outbox WHERE id=?",String.class,job)).isNull();
        assertThat(call(HttpMethod.POST,"/admin/staff",Map.of("email",staff.email(),"displayName","Duplicate fixture","staffNumber",code(),"designation","ANIMAL_KEEPER","employmentStart","2026-01-01","permissions",List.of()),admin).getStatusCode().value()).isEqualTo(409);
    }
    @Test void competingMailWorkersClaimOnlyOneDelivery() {
        var admin=account(true);var staff=invite(admin);
        var first=CompletableFuture.runAsync(mail::deliverPending);var second=CompletableFuture.runAsync(mail::deliverPending);first.join();second.join();
        assertThat(jdbc.queryForObject("SELECT attempts FROM auth_mail_outbox WHERE recipient=?",Integer.class,staff.email())).isEqualTo(1);
        assertThat(status(admin,staff).path("delivery").asText()).isEqualTo("FILE_READY");
    }
    @Test void historicalUntrackedDeliveryIsNotInventedAsSentOrActivated() {
        var admin=account(true);var staff=invite(admin);mail.deliverPending();
        jdbc.update("UPDATE auth_mail_outbox SET action_token_id=NULL,delivery_channel=NULL,delivered_at=NULL WHERE recipient=?",staff.email());
        assertThat(status(admin,staff).path("status").asText()).isEqualTo("PENDING");assertThat(status(admin,staff).path("channel").asText()).isEqualTo("UNRECORDED");
        jdbc.update("UPDATE account_action_tokens SET consumed_at=UTC_TIMESTAMP(6) WHERE user_id=?",staff.id());
        assertThat(status(admin,staff).path("status").isNull()).isTrue();
    }
}
