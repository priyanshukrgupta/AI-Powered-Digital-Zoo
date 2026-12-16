package com.digitalzoo.config;

import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.web.csrf.*;
import com.digitalzoo.security.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
@EnableMethodSecurity
@EnableConfigurationProperties({CorsProperties.class,AuthSettings.class})
public class SecurityConfiguration {
    @Bean
    SecurityFilterChain foundationSecurity(HttpSecurity http,
            @Value("${springdoc.api-docs.enabled:false}") boolean documentationEnabled,
            JwtDecoder decoder,IdentityService identity,AuthSettings settings,CorsProperties origins) throws Exception {
        var csrf=CookieCsrfTokenRepository.withHttpOnlyFalse();
        csrf.setCookieCustomizer(cookie->cookie.path("/").sameSite("Strict").secure(settings.cookieSecure()));
        http.cors(Customizer.withDefaults())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(config->config.csrfTokenRepository(csrf).csrfTokenRequestHandler(new SpaCsrfHandler())
                        .ignoringRequestMatchers(request->{
                            String auth=request.getHeader("Authorization");String path=request.getRequestURI();
                            return auth!=null&&auth.startsWith("Bearer ")&&!path.equals("/api/v1/auth/refresh")&&!path.equals("/api/v1/auth/logout");
                        }))
                .addFilterBefore(new AuthRequestGuard(settings,origins),CsrfFilter.class)
                .oauth2ResourceServer(server->server.jwt(config->config.decoder(decoder).jwtAuthenticationConverter(identity::authenticate)))
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers(HttpMethod.GET, "/api/v1/platform", "/actuator/health",
                            "/actuator/health/liveness", "/actuator/health/readiness",
                            "/actuator/health/mysql", "/actuator/health/mongodb").permitAll();
                    authorize.requestMatchers(HttpMethod.GET,"/api/v1/auth/csrf").permitAll();
                    authorize.requestMatchers(HttpMethod.GET,"/api/v1/animals","/api/v1/animals/*","/api/v1/species","/api/v1/species/*","/api/v1/enclosures","/api/v1/enclosures/*","/api/v1/map/locations","/api/v1/map/locations/*").permitAll();
                    authorize.requestMatchers(HttpMethod.GET,"/api/v1/animals/*/education","/api/v1/animals/*/images","/api/v1/animals/*/qr","/api/v1/files/*").permitAll();
                    authorize.requestMatchers(HttpMethod.GET,"/api/v1/ticket-categories","/api/v1/ticket-categories/*","/api/v1/visit-days","/api/v1/visit-days/*","/api/v1/events","/api/v1/events/*").permitAll();
                    authorize.requestMatchers(HttpMethod.GET,"/ws","/api/v1/announcements","/api/v1/map/paths","/api/v1/map/paths/*").permitAll();
                    authorize.requestMatchers(HttpMethod.GET,"/api/v1/discovery/**","/api/v1/animals/*/videos","/api/v1/videos/*/stream").permitAll();
                    authorize.requestMatchers(HttpMethod.POST,"/api/v1/auth/register","/api/v1/auth/login","/api/v1/auth/refresh","/api/v1/auth/logout",
                            "/api/v1/auth/forgot-password","/api/v1/auth/reset-password","/api/v1/auth/activate-staff").permitAll();
                    if (documentationEnabled) {
                        authorize.requestMatchers(HttpMethod.GET, "/v3/api-docs", "/v3/api-docs/**",
                                "/swagger-ui.html", "/swagger-ui/**").permitAll();
                    }
                    authorize.requestMatchers("/api/v1/admin/**","/api/v1/users","/api/v1/users/**","/api/v1/roles/**","/api/v1/permissions","/api/v1/audit-logs/**").hasRole("ADMIN");
                    authorize.requestMatchers("/api/v1/auth/me","/api/v1/auth/profile","/api/v1/auth/change-password","/api/v1/dashboards/**").authenticated();
                    authorize.requestMatchers("/api/v1/animals/**","/api/v1/species/**","/api/v1/enclosures/**","/api/v1/map/**","/api/v1/operations/**").authenticated();
                    authorize.requestMatchers("/api/v1/staff/**").authenticated();
                    authorize.requestMatchers("/api/v1/health/**","/api/v1/feeding/**","/api/v1/inventory/**").authenticated();
                    authorize.requestMatchers("/api/v1/bookings/**","/api/v1/tickets/**","/api/v1/ticket-categories/**","/api/v1/visit-days/**","/api/v1/events/**","/api/v1/event-registrations").authenticated();
                    authorize.requestMatchers("/api/v1/notifications/**").authenticated();
                    authorize.requestMatchers("/api/v1/sos/**","/api/v1/feedback/**").authenticated();
                    authorize.requestMatchers("/api/v1/maintenance/**","/api/v1/reports/**").authenticated();
                    authorize.requestMatchers("/api/v1/visitor/**").authenticated();
                    authorize.requestMatchers("/api/v1/assistant/**").authenticated();
                    authorize.requestMatchers("/api/v1/identification","/api/v1/identification/**").authenticated();
                    authorize.anyRequest().denyAll();
                })
                .exceptionHandling(errors -> errors
                        .authenticationEntryPoint((request, response, exception) -> {
                            response.setStatus(401);
                            response.setContentType("application/problem+json");
                            response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Authentication required\",\"status\":401,\"code\":\"AUTHENTICATION_REQUIRED\"}");
                        })
                        .accessDeniedHandler((request, response, exception) -> {
                            response.setStatus(403);
                            response.setContentType("application/problem+json");
                            response.getWriter().write("{\"type\":\"about:blank\",\"title\":\"Access denied\",\"status\":403,\"code\":\"ACCESS_DENIED\"}");
                        }));
        return http.build();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
        CorsConfiguration cors = new CorsConfiguration();
        cors.setAllowedOrigins(properties.allowedOrigins());
        cors.setAllowedMethods(List.of("GET","POST","PUT","PATCH","DELETE","OPTIONS"));
        cors.setAllowedHeaders(List.of("Accept","Content-Type","Authorization","X-XSRF-TOKEN","If-Match","Idempotency-Key"));
        cors.setAllowCredentials(true);
        cors.setMaxAge(600L);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", cors);
        return source;
    }
}
