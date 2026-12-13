package com.digitalzoo.assistant;

import java.util.*;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

@Service
public class RetrievalService {
    public record Evidence(String id, String title, String url, String language, String text, double score) { }
    private final KnowledgeCatalog catalog;
    private final KnowledgeIndex index;
    private final MongoTemplate mongo;
    private final EmbeddingService embeddings;
    private final AssistantSettings settings;
    public RetrievalService(KnowledgeCatalog catalog, KnowledgeIndex index, MongoTemplate mongo, EmbeddingService embeddings, AssistantSettings settings) {
        this.catalog = catalog; this.index = index; this.mongo = mongo; this.embeddings = embeddings; this.settings = settings;
    }
    public List<Evidence> retrieve(String question, String group) {
        var sources = catalog.load(group);
        if (sources.isEmpty()) return List.of();
        var query = embeddings.query(question);
        List<Evidence> best = new ArrayList<>();
        Map<String, KnowledgeCatalog.Source> current = new HashMap<>();
        sources.forEach(source -> current.put(source.id(), source));
        for (var doc : mongo.getCollection(KnowledgeIndex.COLLECTION).find(new Document("_id", new Document("$in", current.keySet()))
                .append("status", "READY").append("excluded", false)).batchSize(1).limit(settings.maxDocuments())) {
            var source = current.get(doc.getString("_id"));
            if (source == null || !index.fingerprint(source).equals(doc.getString("fingerprint"))) continue;
            int chunk = 0;
            for (var part : doc.getList("chunks", Document.class, List.of())) {
                double score = EmbeddingService.cosine(query, part.getList("vector", Double.class));
                if (score >= settings.minimumScore()) {
                    best.add(new Evidence(source.id() + ":" + chunk, source.title(), source.url(), source.language(), part.getString("text"), score));
                    best.sort(Comparator.comparingDouble(Evidence::score).reversed());
                    if (best.size() > settings.topK()) best.removeLast();
                }
                chunk++;
            }
        }
        return best;
    }
    public static String language(String question) {
        if (question.codePoints().anyMatch(code -> code >= 0x0C80 && code <= 0x0CFF)) return "kn";
        if (question.codePoints().anyMatch(code -> code >= 0x0900 && code <= 0x097F)) return "hi";
        return "en";
    }
    public static String answerLanguage(String question) {
        String q = question.toLowerCase(Locale.ROOT);
        if (q.matches("(?s).*(answer|respond|reply).*in english.*|.*(अंग्रेजी|अंग्रेज़ी|ಇಂಗ್ಲಿಷ್).*(में|ನಲ್ಲಿ).*")) return "en";
        if (q.matches("(?s).*(answer|respond|reply).*in hindi.*|.*हिंदी में.*|.*ಹಿಂದಿಯಲ್ಲಿ.*")) return "hi";
        if (q.matches("(?s).*(answer|respond|reply).*in kannada.*|.*कन्नड़ में.*|.*ಕನ್ನಡದಲ್ಲಿ.*")) return "kn";
        return language(question);
    }
    public static String route(String question) {
        String q = question.toLowerCase(Locale.ROOT);
        if (q.matches("(?s).*(opening|closing|hours|what time.*open|when.*open|open time|खुलने|खुलता|ತೆರೆಯುವ|ತೆರೆಯುತ್ತದೆ).*") ) return "hours";
        if (q.matches("(?s).*(ticket|price|cost|admission|टिकट|कीमत|शुल्क|ಟಿಕೆಟ್|ಬೆಲೆ|ದರ).*") ) return "tickets";
        if (q.matches("(?s).*(event|कार्यक्रम|आयोजन|ಕಾರ್ಯಕ್ರಮ).*") ) return "events";
        if (q.matches("(?s).*(capacity|book.*date|visit date|reservation|बुकिंग|भ्रमण|ಸಾಮರ್ಥ್ಯ|ಬುಕಿಂಗ್).*") ) return "visits";
        if (q.matches("(?s).*(toilet|first aid|entrance|facility|restaurant|शौचालय|प्रवेश|सुविधा|ಶೌಚಾಲಯ|ಪ್ರವೇಶ|ಸೌಲಭ್ಯ).*") ) return "facilities";
        if (q.matches("(?s).*(naturally|in the wild|natural habitat|प्राकृतिक|जंगल में|ನೈಸರ್ಗಿಕ|ಕಾಡಿನಲ್ಲಿ).*") ) return "education";
        if (q.matches("(?s).*(how many|number of animals|कितने|संख्या|ಎಷ್ಟು|ಸಂಖ್ಯೆ).*") ) return "inventory";
        if (q.matches("(?s).*(which animals|what animals|कौन-कौन से जानवर|कौन से जानवर|ಯಾವ ಯಾವ ಪ್ರಾಣಿಗಳಿ|ಯಾವ ಪ್ರಾಣಿಗಳಿ).*") ) return "animals";
        if (q.matches("(?s).*(in this zoo|at this zoo|in the zoo|at the zoo|our zoo|enclosure|how many|इस चिड़ियाघर|बाड़े|कितने|ಈ ಮೃಗಾಲಯ|ಆವರಣ|ಎಷ್ಟು).*") ) return "animals";
        return "education";
    }
    public static String insufficient(String language) {
        return switch (language) {
            case "hi" -> "उपलब्ध सत्यापित स्रोतों में इस प्रश्न का पर्याप्त उत्तर नहीं है। कृपया चिड़ियाघर की टीम से पूछें।";
            case "kn" -> "ಲಭ್ಯವಿರುವ ಪರಿಶೀಲಿತ ಮೂಲಗಳಲ್ಲಿ ಈ ಪ್ರಶ್ನೆಗೆ ಸಾಕಷ್ಟು ಮಾಹಿತಿ ಇಲ್ಲ. ದಯವಿಟ್ಟು ಮೃಗಾಲಯದ ಸಿಬ್ಬಂದಿಯನ್ನು ಕೇಳಿ.";
            default -> "The available verified sources do not contain enough information to answer this question. Please ask the zoo team.";
        };
    }
}
