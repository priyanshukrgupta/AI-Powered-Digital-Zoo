package com.digitalzoo.integration;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;

/** Runs before bean creation/Flyway: integration tests must never target a normal app DB. */
public class IsolatedDatabaseInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {
    @Override
    public void initialize(ConfigurableApplicationContext context) {
        var environment = context.getEnvironment();
        String mysql = environment.getRequiredProperty("TEST_MYSQL_DATABASE");
        String mongo = environment.getRequiredProperty("TEST_MONGODB_DATABASE");
        if (!"digital_zoo_test".equals(mysql) || !"digital_zoo_content_test".equals(mongo)
                || !environment.getRequiredProperty("spring.datasource.url").contains("/digital_zoo_test?")) {
            throw new IllegalStateException("Integration tests require the dedicated digital_zoo_test and digital_zoo_content_test databases");
        }
    }
}
