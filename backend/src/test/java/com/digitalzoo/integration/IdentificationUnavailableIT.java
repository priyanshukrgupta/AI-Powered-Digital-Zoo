package com.digitalzoo.integration;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.*;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={"app.assistant.auto-index=false","app.identification.model-directory=../.runtime/models/identification-deliberately-absent"})
@ActiveProfiles("integration")
@ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
@org.springframework.test.annotation.DirtiesContext(classMode=org.springframework.test.annotation.DirtiesContext.ClassMode.AFTER_CLASS)
class IdentificationUnavailableIT extends IntegrationSupport {
    @Test void missingVisionModelLeavesApplicationAndExistingCatalogueAvailable(){
        var visitor=account(false);
        var status=call(HttpMethod.GET,"/identification/status",null,visitor);
        assertThat(status.getStatusCode().value()).isEqualTo(200);
        assertThat(status.getBody().path("installed").asBoolean()).isFalse();
        assertThat(call(HttpMethod.GET,"/animals",null,null).getStatusCode().value()).isEqualTo(200);
        assertThat(http.getForEntity("/actuator/health",String.class).getStatusCode().value()).isEqualTo(200);
    }
}
