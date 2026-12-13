package com.digitalzoo.integration;

import com.digitalzoo.foundation.persistence.jpa.PlatformMetadata;
import com.digitalzoo.foundation.persistence.jpa.PlatformMetadataRepository;
import com.digitalzoo.foundation.persistence.mongo.MongoMigrationRepository;
import com.mongodb.MongoCommandException;
import jakarta.persistence.EntityManager;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import org.bson.Document;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.ContextConfiguration;
import static org.assertj.core.api.Assertions.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration")
@ContextConfiguration(initializers = IsolatedDatabaseInitializer.class)
class FoundationDatabaseIT {
    @Autowired PlatformMetadataRepository mysqlRepository;
    @Autowired MongoMigrationRepository mongoRepository;
    @Autowired MongoTemplate mongo;
    @Autowired JdbcTemplate jdbc;
    @Autowired Flyway flyway;
    @Autowired EntityManager entityManager;
    @Autowired TestRestTemplate http;
    @Autowired ApplicationContext context;

    @Test void mysqlFlywayAndJpaUseTheRealMySqlSchema() {
        assertThat(jdbc.queryForObject("SELECT VERSION()", String.class)).startsWith("8.4.");
        assertThat(mysqlRepository.findById("foundation.phase")).get()
                .extracting(PlatformMetadata::getValue).isEqualTo("2");
        assertThat(entityManager.getMetamodel().entity(PlatformMetadata.class)).isNotNull();
        assertThat(jdbc.queryForObject("SELECT ENGINE FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='platform_metadata'", String.class)).isEqualTo("InnoDB");
        assertThatCode(() -> flyway.validate()).doesNotThrowAnyException();
    }

    @Test void mysqlApplicationUserDoesNotHaveSchemaManagementGrants() {
        String grants = String.join(" ", jdbc.queryForList("SHOW GRANTS FOR CURRENT_USER()", String.class));
        assertThat(grants).doesNotContain("ALL PRIVILEGES", "CREATE", "ALTER", "DROP", "GRANT OPTION");
        assertThat(grants).contains("SELECT", "INSERT", "UPDATE", "DELETE");
    }

    @Test void mongoAuthenticationMigrationChecksumAndStrictCollectionsAreVerified() throws Exception {
        assertThat(mongo.executeCommand(new Document("ping", 1)).getDouble("ok")).isEqualTo(1.0);
        byte[] migration = new ClassPathResource("db/mongodb/V001__content_collections.json").getInputStream().readAllBytes();
        String checksum = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(migration));
        assertThat(mongoRepository.findById("V001")).get()
                .satisfies(record -> {
                    assertThat(record.version()).isEqualTo(1);
                    assertThat(record.checksum()).isEqualTo(checksum);
                });
        for (String name : List.of("animal_educational_content", "animal_media_metadata", "zoo_knowledge_documents", "zoo_knowledge_chunks")) {
            Document collection = mongo.getDb().listCollections().filter(new Document("name", name)).first();
            assertThat(collection).isNotNull();
            Document options = collection.get("options", Document.class);
            assertThat(options.getString("validationLevel")).isEqualTo("strict");
            assertThat(options.getString("validationAction")).isEqualTo("error");
            assertThat(options.get("validator", Document.class)).isNotEmpty();
        }
    }

    @Test void mongoRejectsInvalidDocumentsAndApplicationCannotChangeValidators() {
        assertThatThrownBy(() -> mongo.getCollection("animal_educational_content")
                .insertOne(new Document("_id", "invalid-phase2-probe")))
                .hasMessageContaining("Document failed validation");
        assertThatThrownBy(() -> mongo.executeCommand(new Document("collMod", "animal_educational_content")
                .append("validationAction", "error")))
                .hasCauseInstanceOf(MongoCommandException.class)
                .satisfies(error -> assertThat(((MongoCommandException) error.getCause()).getErrorCode()).isEqualTo(13));
    }

    @Test void independentDatabaseHealthAndOpenApiAreReachableWithoutDetailsLeak() {
        for (String group : List.of("mysql", "mongodb", "readiness", "liveness")) {
            var response = http.getForEntity("/actuator/health/" + group, String.class);
            assertThat(response.getStatusCode().value()).isEqualTo(200);
            assertThat(response.getBody()).contains("\"status\":\"UP\"").doesNotContain("password", "components", "details", "jdbc:", "mongodb:");
        }
        var api = http.getForEntity("/v3/api-docs", String.class);
        assertThat(api.getStatusCode().value()).isEqualTo(200);
        assertThat(api.getBody()).contains("/api/v1/platform","/api/v1/auth/login","/api/v1/animals");
    }

    @Test void vulnerableSpringViewFeaturesAreNotConfiguredInThisRestFoundation() {
        assertThat(context.getBeansOfType(org.springframework.web.servlet.view.xslt.XsltView.class)).isEmpty();
        assertThat(context.getBeansOfType(org.springframework.web.servlet.view.xslt.XsltViewResolver.class)).isEmpty();
        var mappings = context.getBean("requestMappingHandlerMapping",
                org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping.class);
        var applicationHandlers = mappings.getHandlerMethods().values().stream()
                .filter(handler -> handler.getBeanType().getPackageName().startsWith("com.digitalzoo"));
        assertThat(applicationHandlers).allSatisfy(handler -> {
            Class<?> type = handler.getReturnType().getParameterType();
            assertThat(org.springframework.web.servlet.ModelAndView.class.isAssignableFrom(type)).isFalse();
            assertThat(org.springframework.web.servlet.mvc.method.annotation.SseEmitter.class.isAssignableFrom(type)).isFalse();
            assertThat(handler.getBeanType().isAnnotationPresent(org.springframework.web.bind.annotation.RestController.class)).isTrue();
        });
    }
}
