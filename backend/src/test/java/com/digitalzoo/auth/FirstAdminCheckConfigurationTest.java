package com.digitalzoo.auth;

import com.zaxxer.hikari.HikariDataSource;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.*;
import static org.assertj.core.api.Assertions.*;

class FirstAdminCheckConfigurationTest {
    @Test void checkLoadsSpringDatasourceOverridesWithoutApplicationOrMigrationBeans() {
        var application=new SpringApplication(FirstAdminCheck.class);
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setBannerMode(Banner.Mode.OFF);application.setLogStartupInfo(false);
        try(var context=application.run("--spring.profiles.active=dev,bootstrap-admin","--spring.datasource.url=jdbc:mysql://127.0.0.1:1/isolated_configuration_fixture","--spring.datasource.username=configuration-fixture","--spring.datasource.password=dummy-fixture-only","--logging.level.root=OFF","--debug=false")) {
            var pool=(HikariDataSource)context.getBean(DataSource.class);
            assertThat(pool.getJdbcUrl()).isEqualTo("jdbc:mysql://127.0.0.1:1/isolated_configuration_fixture");
            assertThat(pool.getUsername()).isEqualTo("configuration-fixture");
            assertThat(context.getBeansOfType(FirstAdminInitializer.class)).isEmpty();
            assertThat(context.getBeansOfType(AuthMailService.class)).isEmpty();
            assertThat(context.getBeansOfType(com.digitalzoo.user.UserAdministration.class)).isEmpty();
            assertThat(context.getBeansOfType(org.flywaydb.core.Flyway.class)).isEmpty();
            assertThat(context.getBeansOfType(jakarta.persistence.EntityManagerFactory.class)).isEmpty();
            assertThat(context.getBeansOfType(com.mongodb.client.MongoClient.class)).isEmpty();
        }
    }
}
