package com.digitalzoo.assistant;

import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Autowired;

@Service
public class EmbeddingService {
    private final AssistantSettings settings;
    private final ProviderTransport transport;
    private final LocalE5Embeddings local;
    @Autowired
    public EmbeddingService(AssistantSettings settings, ProviderTransport transport, LocalE5Embeddings local) { this.settings = settings; this.transport = transport; this.local = local; }
    public EmbeddingService(AssistantSettings settings, ProviderTransport transport) { this(settings, transport, null); }
    public List<List<Double>> passages(List<String> texts) {
        return embed(settings.embeddingModel().equals(LocalE5Embeddings.MODEL) ? texts.stream().map(text -> "passage: " + text).toList() : texts);
    }
    public List<Double> query(String text) { return embed(List.of(settings.embeddingModel().equals(LocalE5Embeddings.MODEL) ? "query: " + text : text)).getFirst(); }
    public List<List<Double>> embed(List<String> texts) {
        if (!settings.embeddingsConfigured()) throw ProviderTransport.unavailable();
        if (settings.localEmbeddings()) {
            if (local == null) throw ProviderTransport.unavailable();
            return local.embed(texts);
        }
        var result = transport.post(settings.embeddingUrl(), settings.embeddingKey(), Map.of(
                "model", settings.embeddingModel(), "input", texts, "encoding_format", "float"));
        var data = result.path("data");
        if (!data.isArray() || data.size() != texts.size()) throw ProviderTransport.unavailable();
        List<List<Double>> vectors = new ArrayList<>(Collections.nCopies(texts.size(), null));
        int dimensions = 0;
        for (var item : data) {
            int index = item.path("index").asInt(-1);
            if (index < 0 || index >= texts.size() || vectors.get(index) != null || !item.path("embedding").isArray()) throw ProviderTransport.unavailable();
            List<Double> vector = new ArrayList<>();
            for (var number : item.path("embedding")) {
                double value = number.asDouble(Double.NaN);
                if (!number.isNumber() || !Double.isFinite(value)) throw ProviderTransport.unavailable();
                vector.add(value);
            }
            if (vector.isEmpty() || vector.size() > 4096 || (dimensions != 0 && vector.size() != dimensions)
                    || vector.stream().mapToDouble(value -> value * value).sum() <= 0) throw ProviderTransport.unavailable();
            dimensions = vector.size(); vectors.set(index, vector);
        }
        return vectors;
    }
    public static double cosine(List<? extends Number> left, List<? extends Number> right) {
        if (left.size() != right.size() || left.isEmpty()) return -1;
        double dot = 0, a = 0, b = 0;
        for (int i = 0; i < left.size(); i++) {
            double x = left.get(i).doubleValue(), y = right.get(i).doubleValue();
            if (!Double.isFinite(x) || !Double.isFinite(y)) return -1;
            dot += x * y; a += x * x; b += y * y;
        }
        return a > 0 && b > 0 ? dot / Math.sqrt(a * b) : -1;
    }
}
