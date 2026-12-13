package com.digitalzoo.assistant;

import com.digitalzoo.common.ApiException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.*;
import org.springframework.context.annotation.*;
import org.springframework.core.annotation.Order;
import org.springframework.http.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.web.bind.annotation.*;

/** CLI/compatible-client access only. RAG uses the same session directly, without a second service. */
@RestController
@ConditionalOnWebApplication
public class LocalEmbeddingEndpoint {
    public record Request(@NotBlank String model, @NotEmpty @Size(max=8) List<@NotBlank @Size(max=4000) String> input,
                          String encoding_format) {
        @Override public String toString() { return "EmbeddingRequest[redacted]"; }
    }
    private final LocalE5Embeddings embeddings;
    private final AssistantSettings settings;
    private long window;
    private int requests;
    public LocalEmbeddingEndpoint(LocalE5Embeddings embeddings, AssistantSettings settings) { this.embeddings = embeddings; this.settings = settings; }
    static boolean allowed(HttpServletRequest request) {
        return "POST".equals(request.getMethod()) && ("127.0.0.1".equals(request.getRemoteAddr()) || "::1".equals(request.getRemoteAddr()))
                && request.getHeader("Origin") == null && request.getHeader("Sec-Fetch-Site") == null
                && request.getContentLengthLong() >= 0 && request.getContentLengthLong() <= 80000;
    }
    private synchronized void limit() {
        long now = System.currentTimeMillis() / 60000;
        if (now != window) { window = now; requests = 0; }
        if (++requests > 30) throw new ApiException(429, "EMBEDDING_BUSY", "Local embedding request limit reached. Retry in a minute.");
    }
    @PostMapping(value=LocalE5Embeddings.PATH, consumes=MediaType.APPLICATION_JSON_VALUE)
    public ResponseEntity<Map<String,Object>> embed(@Valid @RequestBody Request body) {
        if (!settings.embeddingsConfigured() || !settings.localEmbeddings()) throw ProviderTransport.unavailable();
        if (!LocalE5Embeddings.MODEL.equals(body.model()) || (body.encoding_format() != null && !body.encoding_format().equals("float"))) {
            throw new ApiException(400, "INVALID_EMBEDDING_MODEL", "Use the configured local model and float encoding.");
        }
        limit();
        var vectors = embeddings.embed(body.input());
        List<Map<String,Object>> data = new ArrayList<>();
        for (int i=0;i<vectors.size();i++) data.add(Map.of("object","embedding","index",i,"embedding",vectors.get(i)));
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("object","list","model",LocalE5Embeddings.MODEL,"data",data));
    }
    @Configuration(proxyBeanMethods=false)
    @ConditionalOnWebApplication
    static class LocalSecurity {
        @Bean @Order(1)
        SecurityFilterChain localEmbeddingSecurity(HttpSecurity http) throws Exception {
            return http.securityMatcher(LocalE5Embeddings.PATH).csrf(csrf -> csrf.disable())
                    .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                    .authorizeHttpRequests(a -> a.anyRequest().access((authentication, context) -> new AuthorizationDecision(allowed(context.getRequest()))))
                    .exceptionHandling(e -> e.authenticationEntryPoint((req,res,ex) -> res.setStatus(403))
                            .accessDeniedHandler((req,res,ex) -> res.setStatus(403)))
                    .build();
        }
    }
}
