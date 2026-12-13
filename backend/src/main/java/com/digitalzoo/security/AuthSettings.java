package com.digitalzoo.security;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.auth")
public record AuthSettings(@DefaultValue("") String jwtSecret,@DefaultValue("") String encryptionKey,
        @DefaultValue("ai-powered-digital-zoo") String issuer,@DefaultValue("digital-zoo-web") String audience,
        @DefaultValue("600") long accessSeconds,@DefaultValue("14") int refreshDays,
        @DefaultValue("true") boolean cookieSecure,@DefaultValue("http://127.0.0.1:5173") String frontendUrl,
        @DefaultValue("disabled") String mailMode,@DefaultValue("../.runtime/mail") String mailDirectory,
        @DefaultValue("no-reply@digital-zoo.invalid") String mailFrom,
        @DefaultValue("30") int requestsPerMinute) { }
