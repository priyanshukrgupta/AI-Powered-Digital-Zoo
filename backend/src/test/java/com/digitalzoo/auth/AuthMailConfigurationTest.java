package com.digitalzoo.auth;

import com.digitalzoo.security.AuthSettings;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mock.env.MockEnvironment;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AuthMailConfigurationTest {
    AuthMailService service(String mode,MockEnvironment env) {
        var settings=new AuthSettings("0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef","abcdef0123456789abcdef0123456789abcdef0123456789abcdef0123456789","issuer","audience",600,14,false,"http://127.0.0.1:5173",mode,"../.runtime/test-mail","sender@example.test",1000);
        return new AuthMailService(mock(JdbcTemplate.class),settings,new ObjectMapper(),new StaticListableBeanFactory().getBeanProvider(JavaMailSender.class),false,env);
    }
    @Test void autoWithoutSmtpUsesPrivateFileFallback() {
        var info=service("auto",new MockEnvironment()).configuration();assertThat(info.channel()).isEqualTo("LOCAL_FILE");assertThat(info.configured()).isTrue();
    }
    @Test void partialSmtpSettingsNeverSilentlyFallBackToFile() {
        var service=service("auto",new MockEnvironment().withProperty("spring.mail.host","smtp.gmail.com"));
        assertThat(service.configuration().channel()).isEqualTo("SMTP");assertThat(service.configuration().configured()).isFalse();
        assertThatCode(service::requireConfigured).doesNotThrowAnyException(); // Persist the invitation, report delivery failure asynchronously.
    }
    @Test void explicitFileModeKeepsLocalDeliveryEvenWithSmtpSettings() {
        var info=service("file",new MockEnvironment().withProperty("spring.mail.host","smtp.gmail.com").withProperty("spring.mail.username","private@example.test").withProperty("spring.mail.password","private-fixture-password")).configuration();
        assertThat(info.channel()).isEqualTo("LOCAL_FILE");assertThat(info.configured()).isTrue();
        assertThat(info.toString()).doesNotContain("private@example.test","private-fixture-password");
    }
}
