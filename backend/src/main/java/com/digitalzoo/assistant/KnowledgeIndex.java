package com.digitalzoo.assistant;

import com.digitalzoo.common.ApiException;
import com.mongodb.client.model.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.*;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Each source is atomically replaced only after all new chunk vectors are ready. */
@Service
public class KnowledgeIndex {
    public static final List<String> GROUPS = List.of("education", "animals", "inventory", "tickets", "visits", "events", "facilities");
    static final String COLLECTION = "assistant_knowledge";
    private final KnowledgeCatalog catalog;
    private final MongoTemplate mongo;
    private final EmbeddingService embeddings;
    private final AssistantSettings settings;
    private final AtomicBoolean running = new AtomicBoolean();
    private final ScheduledExecutorService worker = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "assistant-index"); thread.setDaemon(true); return thread;
    });
    private final long pollMs;
    private volatile boolean requested;
    private volatile String status = "IDLE";
    public KnowledgeIndex(KnowledgeCatalog catalog, MongoTemplate mongo, EmbeddingService embeddings, AssistantSettings settings,
            @Value("${app.assistant.poll-ms:60000}") long pollMs) {
        this.catalog = catalog; this.mongo = mongo; this.embeddings = embeddings; this.settings = settings;
        if (pollMs < 1000) throw new IllegalArgumentException("Assistant polling must be at least one second");
        this.pollMs = pollMs;
    }
    @PostConstruct void startWorker() { worker.scheduleWithFixedDelay(this::tick, pollMs, pollMs, TimeUnit.MILLISECONDS); }
    @PreDestroy void stopWorker() { worker.shutdownNow(); }
    public void request() { requireEmbeddings(); requested = true; }
    public String status() { return status; }
    public void requireConfigured() {
        if (!settings.configured()) throw new ApiException(503, "AI_NOT_CONFIGURED", "The zoo assistant is awaiting provider configuration. Please contact the zoo team.");
    }
    private void requireEmbeddings() {
        if (!settings.embeddingsConfigured()) throw new ApiException(503, "AI_NOT_CONFIGURED", "Configure embeddings before indexing assistant knowledge.");
    }
    public static List<String> chunks(String text, int size, int overlap) {
        List<String> result = new ArrayList<>();
        for (int start = 0; start < text.length();) {
            int end = Math.min(start + size, text.length());
            if (end < text.length() && Character.isHighSurrogate(text.charAt(end - 1))) end--;
            result.add(text.substring(start, end));
            if (end == text.length()) break;
            start = end - overlap;
            if (Character.isLowSurrogate(text.charAt(start))) start++;
        }
        return result;
    }
    String fingerprint(KnowledgeCatalog.Source source) {
        return hash(settings.embeddingUrl() + "\n" + settings.embeddingModel() + "\n"
                + (LocalE5Embeddings.MODEL.equals(settings.embeddingModel()) ? LocalE5Embeddings.REVISION + "\n" : "") + settings.chunkSize()
                + ":" + settings.overlap() + "\n" + source.revision() + "\n" + source.text());
    }
    static String hash(String text) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8))); }
        catch (Exception failure) { throw new IllegalStateException("SHA-256 unavailable"); }
    }
    public void tick() {
        if (!settings.embeddingsConfigured() || (!settings.autoIndex() && !requested) || !running.compareAndSet(false, true)) return;
        requested = false; status = "PROCESSING";
        try {
            for (String group : GROUPS) synchronize(group);
            status = "READY";
        } catch (Exception failure) { status = "INDEXING_FAILED"; }
        finally { running.set(false); }
    }
    public void synchronize(String group) {
        requireEmbeddings();
        List<KnowledgeCatalog.Source> sources = catalog.load(group);
        var collection = mongo.getCollection(COLLECTION);
        Set<String> current = new HashSet<>();
        for (var source : sources) {
            current.add(source.id());
            var prior = collection.find(new Document("_id", source.id())).first();
            if (prior != null && (Boolean.TRUE.equals(prior.get("excluded"))
                    || (fingerprint(source).equals(prior.getString("fingerprint")) && "READY".equals(prior.getString("status"))))) continue;
            try {
                var parts = chunks(source.text(), settings.chunkSize(), settings.overlap());
                if (parts.size() > 64) throw new ApiException(409, "AI_DOCUMENT_TOO_LARGE", "Shorten this educational document before indexing.");
                List<Document> embedded = new ArrayList<>();
                for (int offset = 0; offset < parts.size(); offset += 8) {
                    var batch = parts.subList(offset, Math.min(offset + 8, parts.size()));
                    var vectors = embeddings.passages(batch);
                    for (int i = 0; i < batch.size(); i++) embedded.add(new Document("text", batch.get(i)).append("vector", vectors.get(i)));
                }
                Document next = new Document("_id", source.id()).append("group", group).append("title", source.title())
                        .append("url", source.url()).append("language", source.language()).append("sourceRevision", source.revision())
                        .append("fingerprint", fingerprint(source)).append("status", "READY").append("excluded", false)
                        .append("chunks", embedded).append("updatedAt", Date.from(Instant.now()));
                // Exclusion can be changed by an Admin while the provider request is in flight.
                var latest = collection.find(new Document("_id", source.id())).first();
                if (latest != null && Boolean.TRUE.equals(latest.get("excluded"))) continue;
                collection.replaceOne(new Document("_id", source.id()).append("excluded", new Document("$ne", true)), next, new ReplaceOptions().upsert(true));
            } catch (Exception failure) {
                collection.updateOne(new Document("_id", source.id()), new Document("$set", new Document("group", group)
                        .append("title", source.title()).append("url", source.url()).append("language", source.language())
                        .append("status", "FAILED").append("error", "INDEXING_FAILED").append("updatedAt", Date.from(Instant.now()))), new UpdateOptions().upsert(true));
                throw ProviderTransport.unavailable();
            }
        }
        // Only this derived collection is pruned. Authored documents remain managed by Stage 1.
        collection.updateMany(new Document("group", group).append("_id", new Document("$nin", current)),
                new Document("$set", new Document("status", "STALE")).append("$unset", new Document("chunks", "").append("fingerprint", "")));
    }
    public List<Map<String, Object>> documents() {
        List<Map<String, Object>> result = new ArrayList<>();
        for (String group : GROUPS) for (var source : catalog.load(group)) {
            var state = mongo.getCollection(COLLECTION).find(new Document("_id", source.id()))
                    .projection(new Document("chunks", 0)).first();
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", source.id()); row.put("title", source.title()); row.put("url", source.url());
            row.put("language", source.language()); row.put("group", group); row.put("revision", source.revision());
            row.put("status", state == null ? "NOT_INDEXED" : Boolean.TRUE.equals(state.get("excluded")) ? "EXCLUDED"
                    : !fingerprint(source).equals(state.getString("fingerprint")) && !"FAILED".equals(state.getString("status")) ? "STALE" : state.getString("status"));
            row.put("error", state == null ? "" : Objects.toString(state.get("error"), "")); result.add(row);
        }
        return result;
    }
    public void exclude(String id, boolean excluded) {
        var source = GROUPS.stream().flatMap(group -> catalog.load(group).stream()).filter(value -> value.id().equals(id))
                .findFirst().orElseThrow(() -> ApiException.notFound("Knowledge document"));
        mongo.getCollection(COLLECTION).updateOne(new Document("_id", id), new Document("$set",
                new Document("excluded", excluded).append("group", source.group()).append("status", excluded ? "EXCLUDED" : "NOT_INDEXED"))
                .append("$unset", new Document("chunks", "").append("fingerprint", "")), new UpdateOptions().upsert(true));
        if (!excluded) requested = true;
    }
}
