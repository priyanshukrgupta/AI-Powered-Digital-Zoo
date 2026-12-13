package com.digitalzoo.assistant;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

@ConfigurationProperties("app.assistant")
public record AssistantSettings(
        @DefaultValue("false") boolean enabled,
        @DefaultValue("") String chatUrl, @DefaultValue("") String chatModel,
        @DefaultValue("") String chatKey, @DefaultValue("") String embeddingUrl,
        @DefaultValue("") String embeddingModel, @DefaultValue("") String embeddingKey,
        @DefaultValue("1200") int chunkSize, @DefaultValue("150") int overlap,
        @DefaultValue("5") int topK, @DefaultValue("0.40") double minimumScore,
        @DefaultValue("200") int maxDocuments, @DefaultValue("true") boolean autoIndex) {
    public AssistantSettings {
        if (chunkSize < 300 || chunkSize > 3000 || overlap < 0 || overlap >= chunkSize / 2
                || topK < 1 || topK > 8 || minimumScore < 0 || minimumScore > 1
                || maxDocuments < 1 || maxDocuments > 500) {
            throw new IllegalArgumentException("Invalid assistant retrieval limits");
        }
    }
    public boolean configured() {
        return embeddingsConfigured() && !chatUrl.isBlank() && !chatModel.isBlank() && !chatKey.isBlank();
    }
    public boolean embeddingsConfigured() {
        return enabled && !embeddingUrl.isBlank() && !embeddingModel.isBlank()
                && (!embeddingKey.isBlank() || localEmbeddings());
    }
    public boolean localEmbeddings() { return LocalE5Embeddings.MODEL.equals(embeddingModel()) && LocalE5Embeddings.endpoint(embeddingUrl()); }
    @Override public String toString() { return "AssistantSettings[credentials redacted]"; }
}
