package com.digitalzoo.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class OpenApiConfiguration {
    @Bean
    OpenAPI foundationOpenApi() {
        return new OpenAPI().info(new Info().title("Digital Zoo Platform API").version("0.1.0")
                .description("AI-Powered Digital Zoo Stage 1. JWT access tokens, rotating refresh cookies and backend permissions protect operational APIs."));
    }
}
