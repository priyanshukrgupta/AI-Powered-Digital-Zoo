package com.digitalzoo.foundation;

import com.digitalzoo.config.SecurityConfiguration;
import com.digitalzoo.foundation.api.PlatformController;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import com.digitalzoo.security.IdentityService;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = PlatformController.class, properties = "springdoc.api-docs.enabled=false")
@Import(SecurityConfiguration.class)
class FoundationApiTest {
    @Autowired MockMvc mvc;
    @MockitoBean JwtDecoder decoder;
    @MockitoBean IdentityService identity;

    @Test void foundationEndpointIsPublicAndTruthful() throws Exception {
        mvc.perform(get("/api/v1/platform")).andExpect(status().isOk())
                .andExpect(jsonPath("$.phase").value("STAGE_1"))
                .andExpect(jsonPath("$.authenticationImplemented").value(true));
    }
    @Test void unimplementedBusinessAndDocumentationRoutesAreNotPublic() throws Exception {
        mvc.perform(get("/api/v1/unimplemented")).andExpect(status().isUnauthorized());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
    }
    @Test void unsafeRequestsRemainDenied() throws Exception {
        mvc.perform(post("/api/v1/platform")).andExpect(status().isForbidden());
    }
    @Test void untrustedOriginIsRejected() throws Exception {
        mvc.perform(options("/api/v1/platform").header("Origin", "https://untrusted.example")
                .header("Access-Control-Request-Method", "GET")).andExpect(status().isForbidden());
    }
    @Test void junitFiveRemainsTheRuntime() {
        org.assertj.core.api.Assertions.assertThat(Test.class.getPackage().getImplementationVersion()).startsWith("5.");
    }
}
