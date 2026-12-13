package com.digitalzoo.config;

import java.time.Duration;
import org.springframework.boot.autoconfigure.mongo.MongoClientSettingsBuilderCustomizer;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.data.mongodb.repository.config.EnableMongoRepositories;

@Configuration(proxyBeanMethods = false)
@EntityScan(basePackages = {"com.digitalzoo.foundation.persistence.jpa","com.digitalzoo.user.persistence.jpa","com.digitalzoo.species.persistence.jpa","com.digitalzoo.animal.persistence.jpa","com.digitalzoo.enclosure.persistence.jpa"})
@EnableJpaRepositories(basePackages = {"com.digitalzoo.foundation.persistence.jpa","com.digitalzoo.user.persistence.jpa","com.digitalzoo.species.persistence.jpa","com.digitalzoo.animal.persistence.jpa","com.digitalzoo.enclosure.persistence.jpa"},
        entityManagerFactoryRef = "entityManagerFactory", transactionManagerRef = "transactionManager")
@EnableMongoRepositories(basePackages = "com.digitalzoo.foundation.persistence.mongo")
public class PersistenceConfiguration {
    @Bean
    MongoClientSettingsBuilderCustomizer boundedMongoTimeouts() {
        return builder -> builder
                .applyToClusterSettings(cluster -> cluster.serverSelectionTimeout(3, java.util.concurrent.TimeUnit.SECONDS))
                .applyToSocketSettings(socket -> socket
                        .connectTimeout((int) Duration.ofSeconds(3).toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS)
                        .readTimeout((int) Duration.ofSeconds(5).toMillis(), java.util.concurrent.TimeUnit.MILLISECONDS));
    }
}
