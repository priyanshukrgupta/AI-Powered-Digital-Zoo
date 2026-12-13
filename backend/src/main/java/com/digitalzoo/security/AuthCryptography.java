package com.digitalzoo.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.security.SecureRandom;
import java.time.Clock;
import java.util.Base64;
import java.util.HexFormat;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;

@Configuration(proxyBeanMethods=false)
@EnableConfigurationProperties(AuthSettings.class)
public class AuthCryptography {
    @Bean Clock applicationClock() { return Clock.systemUTC(); }
    @Bean PasswordEncoder passwordEncoder() { return new BCryptPasswordEncoder(12); }
    @Bean SecretKeySpec jwtSecretKey(AuthSettings settings) {
        byte[] bytes=key(settings.jwtSecret()); return new SecretKeySpec(bytes,"HmacSHA256");
    }
    @Bean JwtEncoder jwtEncoder(SecretKeySpec jwtSecretKey) { return new NimbusJwtEncoder(new ImmutableSecret<>(jwtSecretKey)); }
    @Bean JwtDecoder jwtDecoder(SecretKeySpec jwtSecretKey,AuthSettings settings) {
        var decoder=NimbusJwtDecoder.withSecretKey(jwtSecretKey).macAlgorithm(MacAlgorithm.HS256).build();
        OAuth2TokenValidator<Jwt> audience=token->token.getAudience().contains(settings.audience())
                ? OAuth2TokenValidatorResult.success():OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token","Invalid audience",null));
        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(JwtValidators.createDefaultWithIssuer(settings.issuer()),audience));
        return decoder;
    }
    public static byte[] key(String secret) {
        try { byte[] value=HexFormat.of().parseHex(secret); if(value.length>=32) return value; } catch(IllegalArgumentException ignored) { }
        throw new IllegalStateException("Configure a random authentication key using scripts/Initialize-AuthSecrets.ps1");
    }
    public static String opaqueToken() { byte[] bytes=new byte[32]; new SecureRandom().nextBytes(bytes); return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }
}
