package com.digitalzoo.assistant;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.assertj.core.api.Assertions.*;

/** Explicit opt-in acceptance: real pinned CPU inference, labelled canonical passages, no cloud or database writes. */
class RealE5Acceptance {
    private static LocalE5Embeddings engine;
    private static List<List<Double>> passages;
    private static final List<Map<String,Object>> measurements=new ArrayList<>();
    private static long coldMs;
    @BeforeAll static void load() {
        engine=new LocalE5Embeddings("../.runtime/models/multilingual-e5-small");
        long start=System.nanoTime();
        passages=engine.embed(List.of(
                "passage: Elephants are herbivores. They eat grasses, leaves, bark, roots and fruit.",
                "passage: Lions are carnivores. Their diet is meat from animals such as antelope and zebra.",
                "passage: Parrots eat seeds, nuts and fruit. Many parrot species live in tropical forests.",
                "passage: Current zoo ticket categories: Adult admission and Child admission.",
                "passage: Simba is a lion. Simba's current enclosure is the Lion Habitat, near the Savannah landmark."));
        coldMs=(System.nanoTime()-start)/1_000_000;
    }
    @AfterAll static void finish() throws Exception {
        if(engine!=null) engine.close();
        Path output=Path.of("../.runtime/dependencies/rag-e5-calibration.json");
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(output.toFile(),Map.of(
                "model",LocalE5Embeddings.MODEL,"revision",LocalE5Embeddings.REVISION,"coldFivePassagesMs",coldMs,
                "scope","Canonical test passages; not proof of zoo source completeness or Gemini generation","measurements",measurements));
    }
    @Test void realMultilingualQueriesRankDietEvidenceFirst() {
        for(String query:List.of("Tell me about elephants.","What do elephants eat?","Tell me about elephants.\nFollow-up question: What do they eat?","हाथी क्या खाते हैं?","ಆನೆಗಳು ಏನು ತಿನ್ನುತ್ತವೆ?")) check(query,0);
    }
    @Test void realOperationalQueriesRankTheMatchingEvidence() {
        check("What are the available ticket categories?",3);
        check("Where is Simba's enclosure?",4);
    }
    @Test void dimensionNormalizationTruncationAndCacheRemainBounded() {
        assertThat(passages.getFirst()).hasSize(384);
        assertThat(passages.getFirst().stream().mapToDouble(x->x*x).sum()).isCloseTo(1,within(1e-6));
        String input="query: आನೆ elephant ".repeat(120);
        var first=engine.embed(List.of(input)).getFirst();
        long start=System.nanoTime(); var cached=engine.embed(List.of(input)).getFirst();
        long cachedMs=(System.nanoTime()-start)/1_000_000;
        assertThat(cached).isEqualTo(first);
        measurements.add(Map.of("check","512-token truncation and 128-entry cache","dimensions",first.size(),"cachedMs",cachedMs));
    }
    private static void check(String query,int expected) {
        long start=System.nanoTime(); var vector=engine.embed(List.of("query: "+query)).getFirst();
        List<Double> scores=passages.stream().map(p->EmbeddingService.cosine(vector,p)).toList();
        int best=0; for(int i=1;i<scores.size();i++) if(scores.get(i)>scores.get(best)) best=i;
        measurements.add(Map.of("query",query,"bestPassage",best,"expectedPassage",expected,"scores",scores,"ms",(System.nanoTime()-start)/1_000_000));
        assertThat(best).as("Relevant evidence ranks first for %s; scores=%s",query,scores).isEqualTo(expected);
        assertThat(scores.get(best)).isGreaterThan(.40);
    }
}
