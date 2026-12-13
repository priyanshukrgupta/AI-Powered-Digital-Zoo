package com.digitalzoo.integration;

import com.digitalzoo.assistant.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import org.bson.Document;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.HttpMethod;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;

/** Native isolated databases and a protocol fixture. No real AI provider or external email is used. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "app.assistant.enabled=true", "app.assistant.chat-model=fixture-chat", "app.assistant.chat-key=fixture-key",
        "app.assistant.embedding-model=fixture-embedding", "app.assistant.embedding-key=fixture-key",
        "app.assistant.auto-index=false", "app.assistant.poll-ms=3600000", "app.assistant.max-documents=500"})
@ActiveProfiles("integration")
@ContextConfiguration(initializers = IsolatedDatabaseInitializer.class)
class AssistantIT extends IntegrationSupport {
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String RUN = UUID.randomUUID().toString();
    private static final String MARKER = "Assistant acceptance evidence " + RUN;
    private static final AtomicInteger EMBEDDED = new AtomicInteger();
    private static final HttpServer PROVIDER = startProvider();
    @Autowired MongoTemplate mongo;
    @Autowired KnowledgeIndex index;
    @Autowired KnowledgeCatalog catalog;
    @Autowired RetrievalService retrieval;

    @DynamicPropertySource static void provider(DynamicPropertyRegistry registry) {
        String url = "http://127.0.0.1:" + PROVIDER.getAddress().getPort();
        registry.add("app.assistant.chat-url", () -> url + "/chat");
        registry.add("app.assistant.embedding-url", () -> url + "/embeddings");
        registry.add("app.assistant.embedding-model", () -> "fixture-embedding-" + RUN);
    }
    private static HttpServer startProvider() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                try {
                    var body = JSON.readTree(exchange.getRequestBody());
                    Object result;
                    if (exchange.getRequestURI().getPath().equals("/embeddings")) {
                        List<Map<String, Object>> data = new ArrayList<>();
                        int i = 0;
                        for (var text : body.path("input")) {
                            EMBEDDED.incrementAndGet();
                            data.add(Map.of("index", i++, "embedding", text.asText().contains(MARKER) ? List.of(1, 0) : List.of(0, 1)));
                        }
                        result = Map.of("data", data);
                    } else {
                        var input = JSON.readTree(body.path("messages").path(1).path("content").asText());
                        var evidence = input.path("evidence").path(0);
                        String question = input.path("question").asText();
                        String answer = switch (RetrievalService.language(question)) {
                            case "hi" -> "हाथी घास और पत्ते खाते हैं।";
                            case "kn" -> "ಆನೆಗಳು ಹುಲ್ಲು ಮತ್ತು ಎಲೆಗಳನ್ನು ತಿನ್ನುತ್ತವೆ.";
                            default -> "Elephants eat grass and leaves.";
                        };
                        String content = JSON.writeValueAsString(Map.of("answer", answer, "citations", List.of(Map.of(
                                "id", evidence.path("id").asText(), "quote", "Elephants eat grass and leaves."))));
                        result = Map.of("choices", List.of(Map.of("message", Map.of("content", content))));
                    }
                    byte[] bytes = JSON.writeValueAsBytes(result);
                    exchange.getResponseHeaders().set("Content-Type", "application/json");
                    exchange.sendResponseHeaders(200, bytes.length); exchange.getResponseBody().write(bytes);
                } finally { exchange.close(); }
            });
            server.start(); return server;
        } catch (Exception failure) { throw new IllegalStateException(failure); }
    }
    @AfterAll static void closeProvider() { PROVIDER.stop(0); }

    @Test void indexesRetrievesAndInvalidatesPublishedEvidenceWithMultilingualChat() {
        var admin = account(true);
        var visitor = account(false);
        String animal = animal(admin, species(admin));
        Date now = Date.from(Instant.now());
        Document content = new Document("_id", animal).append("animalId", animal).append("schemaVersion", 1)
                .append("sourceRevision", 1L).append("lifecycle", "PUBLISHED").append("isDemo", true)
                .append("createdAt", now).append("updatedAt", now).append("educationalSections", List.of())
                .append("sourceNotes", "Isolated protocol test fixture")
                .append("languages", new Document("en", new Document("title", MARKER)
                        .append("description", "Elephants eat grass and leaves.").append("funFacts", List.of())));
        mongo.getCollection("animal_educational_content").insertOne(content);
        index.synchronize("education");
        int first = EMBEDDED.get();
        index.synchronize("education");
        assertThat(EMBEDDED.get()).isEqualTo(first);
        String document = "education:" + animal + ":en";
        UUID conversation = UUID.randomUUID();
        for (String question : List.of(MARKER + " Tell me about elephants.",
                MARKER + " हाथी क्या खाते हैं?", MARKER + " ಆನೆಗಳು ಏನು ತಿನ್ನುತ್ತವೆ?")) {
            var answer = call(HttpMethod.POST, "/assistant/chat", Map.of("conversationId", conversation, "question", question), visitor);
            assertThat(answer.getStatusCode().value()).isEqualTo(200);
            assertThat(answer.getBody().path("status").asText()).isEqualTo("ANSWERED");
            assertThat(answer.getBody().path("language").asText()).isEqualTo(RetrievalService.language(question));
            assertThat(answer.getBody().path("sources").path(0).path("url").asText()).isEqualTo("/animals/" + animal);
        }
        mongo.getCollection("animal_educational_content").updateOne(new Document("_id", animal),
                new Document("$set", new Document("sourceRevision", 2L).append("languages.en.description", "Elephants eat grass and leaves. Updated acceptance fact.")));
        assertThat(retrieval.retrieve(MARKER, "education")).isEmpty();
        index.synchronize("education");
        assertThat(EMBEDDED.get()).isEqualTo(first + 5); // four query embeddings, one changed source
        assertThat(call(HttpMethod.POST, "/admin/assistant/exclusion", Map.of("id", document, "excluded", true), admin).getStatusCode().value()).isEqualTo(200);
        assertThat(retrieval.retrieve(MARKER, "education")).isEmpty();
        assertThat(call(HttpMethod.POST, "/admin/assistant/exclusion", Map.of("id", document, "excluded", false), admin).getStatusCode().value()).isEqualTo(200);
        index.synchronize("education");
        assertThat(retrieval.retrieve(MARKER, "education")).isNotEmpty();
        jdbc.update("UPDATE animals SET lifecycle_status='ARCHIVED' WHERE id=?", animal);
        assertThat(retrieval.retrieve(MARKER, "education")).isEmpty();
        index.synchronize("education");
        assertThat(mongo.getCollection("assistant_knowledge").find(new Document("_id", document)).first().getString("status")).isEqualTo("STALE");
        assertThat(mongo.getCollection("animal_educational_content").find(new Document("_id", animal)).first()).isNotNull();
    }
    @Test void protectsManagementAndRejectsInvalidQuestionsWithoutLeakingConfiguration() {
        var visitor = account(false);
        var staff = staff("ANIMAL_KEEPER").account();
        assertThat(call(HttpMethod.GET, "/assistant/status", null, null).getStatusCode().value()).isEqualTo(401);
        assertThat(call(HttpMethod.GET, "/admin/assistant/knowledge", null, visitor).getStatusCode().value()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/admin/assistant/index", Map.of(), staff).getStatusCode().value()).isEqualTo(403);
        assertThat(call(HttpMethod.POST, "/assistant/chat", Map.of("conversationId", UUID.randomUUID(), "question", "q".repeat(801)), visitor).getStatusCode().value()).isEqualTo(400);
        var status = call(HttpMethod.GET, "/assistant/status", null, visitor);
        assertThat(status.getStatusCode().value()).isEqualTo(200);
        assertThat(status.getBody().toString()).doesNotContain("fixture-key", "chat-url", "embedding-key");
        var absent = call(HttpMethod.POST, "/assistant/chat", Map.of("conversationId", UUID.randomUUID(), "question", "What time does the zoo open?"), visitor);
        assertThat(absent.getBody().path("status").asText()).isEqualTo("INSUFFICIENT_EVIDENCE");
        var admin = account(true);
        var knowledge = call(HttpMethod.GET, "/admin/assistant/knowledge", null, admin);
        assertThat(knowledge.getStatusCode().value()).isEqualTo(200);
        assertThat(knowledge.getBody().toString()).doesNotContain("fixture-key", "embedding-key");
        assertThat(call(HttpMethod.POST, "/admin/assistant/index", Map.of(), admin).getStatusCode().value()).isEqualTo(202);
        assertThat(call(HttpMethod.POST, "/admin/assistant/exclusion", Map.of("id", "education:invalid:en", "excluded", true), visitor).getStatusCode().value()).isEqualTo(403);
    }
    @Test void operationalSourcesReflectOnlyCurrentPublicColumns() {
        var admin = account(true);
        String animal = animal(admin, species(admin));
        var source = catalog.load("animals").stream().filter(value -> value.id().equals("animals:" + animal)).findFirst().orElseThrow();
        assertThat(source.text()).doesNotContain("healthStatus", "dietNotes", "operationalDescription", "email", "password");
        jdbc.update("UPDATE animals SET name=? WHERE id=?", "Updated operational fixture", animal);
        assertThat(catalog.load("animals").stream().filter(value -> value.id().equals(source.id())).findFirst().orElseThrow().text()).contains("Updated operational fixture");
        assertThat(catalog.load("hours")).isEmpty();
        assertThatCode(() -> { for (String group : List.of("inventory", "tickets", "visits", "events", "facilities")) catalog.load(group); }).doesNotThrowAnyException();
    }
}
