package com.digitalzoo.assistant;

import com.digitalzoo.common.ApiException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.net.URI;
import java.net.http.*;
import java.time.Duration;
import java.util.Map;
import java.nio.ByteBuffer;
import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.concurrent.*;
import org.springframework.stereotype.Component;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Bounded OpenAI-compatible JSON transport. Credentials and provider bodies never enter errors/logs. */
@Component
public class ProviderTransport {
    private static final Logger LOG = LoggerFactory.getLogger(ProviderTransport.class);
    private final ObjectMapper json;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER).build();
    public ProviderTransport(ObjectMapper json) { this.json = json; }
    public JsonNode post(String endpoint, String key, Map<String, Object> body) {
        try {
            URI uri = URI.create(endpoint);
            boolean local = "http".equals(uri.getScheme()) && ("127.0.0.1".equals(uri.getHost()) || "localhost".equals(uri.getHost()));
            if ((!"https".equals(uri.getScheme()) && !local) || uri.getUserInfo() != null
                    || uri.getHost() == null || uri.getQuery() != null || uri.getFragment() != null) {
                throw new IllegalArgumentException("Invalid provider endpoint");
            }
            if (key.isBlank() && !local) throw unavailable();
            var builder = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(20));
            if (!key.isBlank()) builder.header("Authorization", "Bearer " + key);
            var request = builder.header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build();
            var pending = client.sendAsync(request, ignored -> new BoundedBody());
            try {
                var response = pending.get(20, TimeUnit.SECONDS);
                if (response.statusCode() != 200) {
                    // Never log provider messages, headers, URLs or request/response bodies.
                    String category = "UNSPECIFIED";
                    try {
                        String status = json.readTree(response.body()).path("error").path("status").asText();
                        if (java.util.Set.of("INVALID_ARGUMENT", "UNAUTHENTICATED", "PERMISSION_DENIED", "NOT_FOUND",
                                "RESOURCE_EXHAUSTED", "INTERNAL", "UNAVAILABLE", "DEADLINE_EXCEEDED",
                                "FAILED_PRECONDITION").contains(status)) category = status;
                    } catch (Exception ignored) { /* Provider text is untrusted and remains private. */ }
                    LOG.warn("Assistant provider returned HTTP {} ({}).", response.statusCode(), category);
                    throw unavailable();
                }
                return json.readTree(response.body());
            } finally { if (!pending.isDone()) pending.cancel(true); }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt(); throw unavailable();
        } catch (Exception failure) { throw unavailable(); }
    }
    static ApiException unavailable() { return new ApiException(503, "AI_PROVIDER_UNAVAILABLE", "The assistant provider is unavailable. Please try again later."); }
    private static final class BoundedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> result = new CompletableFuture<>();
        private final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        private Flow.Subscription subscription;
        public CompletionStage<byte[]> getBody() { return result; }
        public void onSubscribe(Flow.Subscription value) { subscription = value; value.request(1); }
        public void onNext(List<ByteBuffer> parts) {
            for (var part : parts) {
                if (bytes.size() + part.remaining() > 2_000_000) {
                    subscription.cancel(); result.completeExceptionally(new IllegalArgumentException("Provider response limit")); return;
                }
                byte[] data = new byte[part.remaining()]; part.get(data); bytes.writeBytes(data);
            }
            subscription.request(1);
        }
        public void onError(Throwable failure) { result.completeExceptionally(failure); }
        public void onComplete() { result.complete(bytes.toByteArray()); }
    }
}
