package com.digitalzoo.assistant;

import com.digitalzoo.common.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

/** Real loopback HTTP failures; no Gemini calls, credentials or billing. */
class ProviderFailureTest {
    private final ProviderTransport transport = new ProviderTransport(new ObjectMapper());
    private HttpServer server() throws Exception { return HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0); }
    private String url(HttpServer server) { return "http://127.0.0.1:" + server.getAddress().getPort() + "/chat"; }

    @Test void authenticationQuotaAndServerFailuresHaveTheSameSanitizedError() throws Exception {
        for (int status : new int[] {401, 429, 503}) {
            var server = server();
            server.createContext("/chat", exchange -> {
                byte[] bytes = "private-provider-diagnostic-and-key".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Retry-After", "60");
                exchange.sendResponseHeaders(status, bytes.length);
                try (var out = exchange.getResponseBody()) { out.write(bytes); }
            });
            server.start();
            try {
                assertThatThrownBy(() -> transport.post(url(server), "dummy-private-key", Map.of()))
                        .isInstanceOf(ApiException.class)
                        .hasMessage("The assistant provider is unavailable. Please try again later.");
            } finally { server.stop(0); }
        }
    }

    @Test void aStalledProviderReturnsWithinTheExistingTwentySecondBound() throws Exception {
        var server = server();
        var release = new CountDownLatch(1);
        server.createContext("/chat", exchange -> {
            try { release.await(30, TimeUnit.SECONDS); }
            catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); }
            finally { exchange.close(); }
        });
        server.start();
        long start = System.nanoTime();
        try {
            assertThatThrownBy(() -> transport.post(url(server), "dummy-private-key", Map.of()))
                    .isInstanceOf(ApiException.class)
                    .hasMessage("The assistant provider is unavailable. Please try again later.");
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isBetween(Duration.ofSeconds(18), Duration.ofSeconds(25));
        } finally { release.countDown(); server.stop(0); }
    }

    @Test void oversizedProviderBodiesAreBoundedAndNeverReturnedAsDiagnostics() throws Exception {
        var server = server();
        server.createContext("/chat", exchange -> {
            byte[] bytes = new byte[2_000_001];
            java.util.Arrays.fill(bytes, (byte) 'x');
            exchange.sendResponseHeaders(200, bytes.length);
            try (var out = exchange.getResponseBody()) { out.write(bytes); }
            catch (java.io.IOException expectedCancellation) { /* bounded subscriber cancels the stream */ }
        });
        server.start();
        try {
            assertThatThrownBy(() -> transport.post(url(server), "dummy-private-key", Map.of()))
                    .isInstanceOf(ApiException.class)
                    .hasMessage("The assistant provider is unavailable. Please try again later.");
        } finally { server.stop(0); }
    }
}
