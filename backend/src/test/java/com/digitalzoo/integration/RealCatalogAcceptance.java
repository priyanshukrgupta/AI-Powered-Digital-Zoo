package com.digitalzoo.integration;

import com.digitalzoo.assistant.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.Path;
import java.util.*;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.*;
import org.springframework.test.context.*;
import static org.assertj.core.api.Assertions.*;

/** Explicit acceptance against existing isolated data. No fabricated zoo facts, cloud calls or authored writes. */
@SpringBootTest(webEnvironment=SpringBootTest.WebEnvironment.RANDOM_PORT,properties={
        "app.assistant.enabled=true", "app.assistant.embedding-url=http://127.0.0.1:8180/api/v1/internal/embeddings",
        "app.assistant.embedding-model=intfloat/multilingual-e5-small", "app.assistant.embedding-key=",
        "app.assistant.chat-key=", "app.assistant.auto-index=false", "app.assistant.poll-ms=3600000",
        "app.assistant.max-documents=500", "app.documents.worker-enabled=false", "app.auth.mail-worker-enabled=false"})
@ActiveProfiles("integration")
@ContextConfiguration(initializers=IsolatedDatabaseInitializer.class)
class RealCatalogAcceptance extends IntegrationSupport {
    @Autowired KnowledgeCatalog catalog;
    @Autowired KnowledgeIndex index;
    @Autowired RetrievalService retrieval;
    @Autowired MongoTemplate mongo;
    @Autowired AssistantSettings settings;
    @Autowired org.springframework.boot.test.web.client.TestRestTemplate http;
    @Autowired ObjectMapper json;

    @Test void indexesExistingPublishedSourcesAndMeasuresRealMultilingualRetrieval() throws Exception {
        List<Map<String,Object>> results=new ArrayList<>();
        Map<String,Integer> counts=new LinkedHashMap<>();
        var authored=mongo.getCollection("animal_educational_content").find().into(new ArrayList<>());
        long start=System.nanoTime();
        for(String group:KnowledgeIndex.GROUPS) { counts.put(group,catalog.load(group).size()); index.synchronize(group); }
        long indexingMs=(System.nanoTime()-start)/1_000_000;
        var before=mongo.getCollection("assistant_knowledge").find().into(new ArrayList<>());
        for(String group:KnowledgeIndex.GROUPS) index.synchronize(group);
        assertThat(mongo.getCollection("assistant_knowledge").find().into(new ArrayList<>())).containsExactlyElementsOf(before);
        for(String question:List.of("Tell me about elephants.","What do elephants eat?","What are the available ticket categories?",
                "Where is Simba's enclosure?","हाथी क्या खाते हैं?","चिड़ियाघर में कौन-कौन से जानवर हैं?",
                "ಆನೆಗಳು ಏನು ತಿನ್ನುತ್ತವೆ?","ಮೃಗಾಲಯದಲ್ಲಿ ಯಾವ ಯಾವ ಪ್ರಾಣಿಗಳಿವೆ?","What time does the zoo open?")) {
            long queryStart=System.nanoTime(); String group=RetrievalService.route(question);
            var evidence=retrieval.retrieve(question,group);
            Set<String> current=new HashSet<>(); catalog.load(group).forEach(source->current.add(source.id()));
            for(var item:evidence) {
                assertThat(current).contains(item.id().substring(0,item.id().lastIndexOf(':')));
                assertThat(item.score()).isBetween(.40,1.000001);
                assertThat(catalog.load(group).stream().anyMatch(source->source.text().contains(item.text()))).isTrue();
            }
            results.add(Map.of("question",question,"group",group,"language",RetrievalService.language(question),
                    "ms",(System.nanoTime()-queryStart)/1_000_000,"evidence",evidence,
                    "generation","NOT_TESTED_NO_GEMINI_KEY"));
            if(group.equals("hours")) assertThat(evidence).isEmpty();
        }
        assertThat(mongo.getCollection("animal_educational_content").find().into(new ArrayList<>())).containsExactlyElementsOf(authored);
        assertThat(settings.embeddingsConfigured()).isTrue(); assertThat(settings.configured()).isFalse();
        json.writerWithDefaultPrettyPrinter().writeValue(Path.of("../.runtime/dependencies/rag-existing-source-retrieval.json").toFile(),
                Map.of("sourceCounts",counts,"indexingMs",indexingMs,"queries",results,"authoredContentUnchanged",true,"unchangedIndexReused",true));
    }
    @Test void actualLocalHttpEndpointHasCompatibleVectorsAndRejectsBrowserRequests() {
        var headers=new HttpHeaders(); headers.setContentType(MediaType.APPLICATION_JSON);
        var payload=Map.of("model",LocalE5Embeddings.MODEL,"input",List.of("query: हाथी क्या खाते हैं?"),"encoding_format","float");
        // The bounded internal contract requires Content-Length (the existing Java client sends it).
        byte[] body;
        try { body=json.writeValueAsBytes(payload); } catch(Exception failure) { throw new AssertionError(failure); }
        headers.setContentLength(body.length);
        var response=http.postForEntity(LocalE5Embeddings.PATH,new HttpEntity<>(body,headers),Map.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        var data=(List<Map<String,Object>>) response.getBody().get("data");
        assertThat((List<?>)data.getFirst().get("embedding")).hasSize(384);
        headers.setOrigin("http://127.0.0.1:5173");
        assertThat(http.postForEntity(LocalE5Embeddings.PATH,new HttpEntity<>(body,headers),String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        headers.remove(HttpHeaders.ORIGIN);
        headers.remove(HttpHeaders.CONTENT_LENGTH);
        // Unknown-length requests are refused before JSON parsing/model work.
        assertThat(http.postForEntity(LocalE5Embeddings.PATH,new HttpEntity<>(payload,headers),String.class).getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
        byte[] invalid="{\"model\":\"other\",\"input\":[\"query: test\"]}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
        headers.setContentLength(invalid.length);
        assertThat(http.postForEntity(LocalE5Embeddings.PATH,new HttpEntity<>(invalid,headers),String.class).getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
    }
}
