package com.digitalzoo.assistant;

import ai.djl.huggingface.tokenizers.HuggingFaceTokenizer;
import ai.onnxruntime.*;
import com.digitalzoo.common.ApiException;
import jakarta.annotation.PreDestroy;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** One lazy, CPU-only quantized session. No network model download at application startup. */
@Component
public class LocalE5Embeddings implements AutoCloseable {
    public static final String MODEL = "intfloat/multilingual-e5-small";
    public static final String REVISION = "614241f622f53c4eeff9890bdc4f31cfecc418b3:qint8:mean:l2:e5-prefix-v1";
    public static final String PATH = "/api/v1/internal/embeddings";
    private final Path directory;
    private final Semaphore slot = new Semaphore(1, true);
    private final Map<String, List<Double>> cache = new LinkedHashMap<>(128, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, List<Double>> entry) { return size() > 128; }
    };
    private final ScheduledExecutorService deadline = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "assistant-embedding-deadline"); thread.setDaemon(true); return thread;
    });
    private OrtSession session;
    private HuggingFaceTokenizer tokenizer;
    private boolean closed;
    public LocalE5Embeddings(@Value("${app.assistant.local-model-directory:../.runtime/models/multilingual-e5-small}") String directory) {
        this.directory = Path.of(directory).toAbsolutePath().normalize();
    }
    public static boolean endpoint(String endpoint) {
        try {
            var uri = java.net.URI.create(endpoint);
            return "http".equals(uri.getScheme()) && ("127.0.0.1".equals(uri.getHost()) || "localhost".equals(uri.getHost()))
                    && PATH.equals(uri.getPath()) && uri.getQuery() == null && uri.getFragment() == null && uri.getUserInfo() == null;
        } catch (RuntimeException invalid) { return false; }
    }
    public List<List<Double>> embed(List<String> input) {
        if (input == null || input.isEmpty() || input.size() > 8 || input.stream().anyMatch(text -> text == null
                || text.length() > 4000 || !(text.startsWith("query: ") || text.startsWith("passage: ")))
                || input.stream().mapToInt(String::length).sum() > 16000) {
            throw new ApiException(400, "INVALID_EMBEDDING_INPUT", "Use one to eight bounded E5 query or passage inputs.");
        }
        boolean acquired = false;
        try {
            acquired = slot.tryAcquire(2, TimeUnit.SECONDS);
            if (!acquired) throw new ApiException(429, "EMBEDDING_BUSY", "Local embeddings are busy. Please retry shortly.");
            long expires = System.nanoTime() + TimeUnit.SECONDS.toNanos(18);
            initialize();
            List<List<Double>> result = new ArrayList<>();
            // Each sequence runs separately, avoiding a padded 8 x 512 activation allocation.
            for (String text : input) {
                String key = KnowledgeIndex.hash(text);
                List<Double> vector = cache.get(key);
                if (vector == null) { vector = infer(text, expires); cache.put(key, vector); }
                result.add(vector);
            }
            return List.copyOf(result);
        } catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw ProviderTransport.unavailable(); }
        catch (ApiException failure) { throw failure; }
        catch (Exception | LinkageError failure) { throw ProviderTransport.unavailable(); }
        finally { if (acquired) slot.release(); }
    }
    private void initialize() throws Exception {
        if (closed) throw ProviderTransport.unavailable();
        if (session != null) return;
        verify("model.onnx", "dd476dd0c2514e9b9be83aeb3853fac0763e0bdf4a71645407587d77c48a2d88");
        verify("tokenizer.json", "0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39");
        // The CPU tokenizer DLL ships in its Maven JAR; extract into the private project cache.
        System.setProperty("DJL_CACHE_DIR", directory.resolve("native-cache").toString());
        System.setProperty("ai.djl.offline", "true");
        System.setProperty("OPT_OUT_TRACKING", "true");
        System.setProperty("RUST_FLAVOR", "cpu");
        System.setProperty("TOKENIZERS_PARALLELISM", "false");
        HuggingFaceTokenizer next = HuggingFaceTokenizer.newInstance(directory.resolve("tokenizer.json"),
                Map.of("maxLength", "512", "modelMaxLength", "512", "truncation", "longest_first", "padding", "false"));
        try (var options = new OrtSession.SessionOptions()) {
            options.setIntraOpNumThreads(2); options.setInterOpNumThreads(1);
            options.setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL);
            options.setCPUArenaAllocator(false); options.setMemoryPatternOptimization(false);
            session = OrtEnvironment.getEnvironment().createSession(directory.resolve("model.onnx").toString(), options);
            tokenizer = next;
        } catch (Exception | LinkageError failure) { next.close(); throw failure; }
    }
    private void verify(String file, String expected) throws Exception {
        try (var stream = Files.newInputStream(directory.resolve(file))) {
            var digest = MessageDigest.getInstance("SHA-256");
            byte[] block = new byte[65536]; int length;
            while ((length = stream.read(block)) != -1) digest.update(block, 0, length);
            if (!HexFormat.of().formatHex(digest.digest()).equals(expected)) throw ProviderTransport.unavailable();
        }
    }
    private List<Double> infer(String text, long expires) throws Exception {
        long remaining = expires - System.nanoTime();
        if (remaining <= 0) throw ProviderTransport.unavailable();
        var encoded = tokenizer.encode(text);
        long[] ids = encoded.getIds(), mask = encoded.getAttentionMask();
        if (ids.length < 1 || ids.length > 512) throw ProviderTransport.unavailable();
        var environment = OrtEnvironment.getEnvironment();
        try (var tokens = OnnxTensor.createTensor(environment, new long[][] { ids });
             var attention = OnnxTensor.createTensor(environment, new long[][] { mask });
             var types = OnnxTensor.createTensor(environment, new long[][] { encoded.getTypeIds() });
             var options = new OrtSession.RunOptions()) {
            Map<String, OnnxTensor> feeds = new HashMap<>();
            feeds.put("input_ids", tokens); feeds.put("attention_mask", attention);
            if (session.getInputNames().contains("token_type_ids")) feeds.put("token_type_ids", types);
            var timeout = deadline.schedule(() -> { try { options.setTerminate(true); } catch (OrtException ignored) { } }, Math.min(remaining, TimeUnit.SECONDS.toNanos(15)), TimeUnit.NANOSECONDS);
            try (var output = session.run(feeds, options)) {
                float[][][] hidden = (float[][][]) output.get(0).getValue();
                if (hidden[0][0].length != 384) throw ProviderTransport.unavailable();
                double[] mean = new double[384]; double count = 0;
                for (int token = 0; token < mask.length; token++) if (mask[token] != 0) {
                    count++; for (int dimension = 0; dimension < 384; dimension++) mean[dimension] += hidden[0][token][dimension];
                }
                double norm = 0;
                for (int i = 0; i < mean.length; i++) { mean[i] /= Math.max(count, 1); norm += mean[i] * mean[i]; }
                norm = Math.sqrt(norm);
                if (!Double.isFinite(norm) || norm == 0) throw ProviderTransport.unavailable();
                List<Double> vector = new ArrayList<>(384);
                for (double value : mean) vector.add(value / norm);
                return List.copyOf(vector);
            } finally { timeout.cancel(false); }
        }
    }
    @Override @PreDestroy public void close() {
        slot.acquireUninterruptibly();
        try {
            closed = true; cache.clear(); deadline.shutdownNow();
            if (tokenizer != null) tokenizer.close();
            if (session != null) { try { session.close(); } catch (OrtException ignored) { } }
            tokenizer = null; session = null;
        } finally { slot.release(); }
    }
}
