package com.digitalzoo.assistant;

import com.digitalzoo.common.ApiException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class LocalEmbeddingContractTest {
    static AssistantSettings settings(String url, String key) {
        return new AssistantSettings(true,"https://generativelanguage.googleapis.com/v1beta/openai/chat/completions","gemini-2.5-flash",key,
                url,LocalE5Embeddings.MODEL,"",1200,150,5,.4,200,false);
    }
    @Test void keylessEmbeddingsOnlyAllowTheExactLocalEndpointAndModel() {
        var local=settings("http://127.0.0.1:8180"+LocalE5Embeddings.PATH, "");
        assertThat(local.embeddingsConfigured()).isTrue(); assertThat(local.configured()).isFalse();
        for (String url:List.of("https://remote.invalid/embeddings","http://192.168.1.8"+LocalE5Embeddings.PATH,
                "http://localhost:8180"+LocalE5Embeddings.PATH+"?key=x", "http://localhost:8180/other")) {
            assertThat(settings(url, "").embeddingsConfigured()).isFalse();
        }
    }
    @Test void prefixesUseSameLocalSessionAndReturnStableContract() {
        var engine=mock(LocalE5Embeddings.class);
        when(engine.embed(anyList())).thenReturn(List.of(List.of(1d,0d)));
        var service=new EmbeddingService(settings("http://127.0.0.1:8180"+LocalE5Embeddings.PATH,""),mock(ProviderTransport.class),engine);
        service.passages(List.of("ಆನೆಗಳು ಸಸ್ಯಾಹಾರಿಗಳು.")); service.query("हाथी क्या खाते हैं?");
        verify(engine).embed(List.of("passage: ಆನೆಗಳು ಸಸ್ಯಾಹಾರಿಗಳು."));
        verify(engine).embed(List.of("query: हाथी क्या खाते हैं?"));
    }
    @Test void internalEndpointRejectsBrowserRemoteChunkedAndOversizedRequests() {
        var request=new MockHttpServletRequest("POST",LocalE5Embeddings.PATH);
        request.setRemoteAddr("127.0.0.1"); request.setContent(new byte[40]);
        assertThat(LocalEmbeddingEndpoint.allowed(request)).isTrue();
        request.addHeader("Origin","http://127.0.0.1:5173"); assertThat(LocalEmbeddingEndpoint.allowed(request)).isFalse();
        request.removeHeader("Origin"); request.addHeader("Sec-Fetch-Site","cross-site"); assertThat(LocalEmbeddingEndpoint.allowed(request)).isFalse();
        request.removeHeader("Sec-Fetch-Site"); request.setRemoteAddr("192.168.0.2"); assertThat(LocalEmbeddingEndpoint.allowed(request)).isFalse();
        request.setRemoteAddr("127.0.0.1"); request.setContent(new byte[80001]); assertThat(LocalEmbeddingEndpoint.allowed(request)).isFalse();
    }
    @Test void routingAndExplicitResponseLanguageAreIndependent() {
        assertThat(RetrievalService.route("चिड़ियाघर में कौन-कौन से जानवर हैं?")).isEqualTo("animals");
        assertThat(RetrievalService.route("ಮೃಗಾಲಯದಲ್ಲಿ ಯಾವ ಯಾವ ಪ್ರಾಣಿಗಳಿವೆ?")).isEqualTo("animals");
        assertThat(RetrievalService.answerLanguage("हाथी क्या खाते हैं? Answer in English.")).isEqualTo("en");
        assertThat(RetrievalService.answerLanguage("Tell me about elephants. Answer in Kannada.")).isEqualTo("kn");
    }
    @Test void geminiKeepsJsonAndTokenBudgetAndDisables25Thinking() throws Exception {
        var transport=mock(ProviderTransport.class); var json=new ObjectMapper();
        when(transport.post(anyString(),anyString(),anyMap())).thenReturn(json.readTree("{\"choices\":[{\"message\":{\"content\":\"{\\\"answer\\\":\\\"\\\",\\\"citations\\\":[]}\"}}]}"));
        new AnswerService(transport,settings("http://127.0.0.1:8180"+LocalE5Embeddings.PATH,"test-only"),json)
                .generate("Question","en",List.of(new RetrievalService.Evidence("x","title","/animals","en","Published evidence text.",.8)));
        var captor=org.mockito.ArgumentCaptor.forClass(Map.class);
        verify(transport).post(anyString(),eq("test-only"),captor.capture());
        assertThat(captor.getValue()).containsEntry("max_tokens",700).containsEntry("reasoning_effort","none")
                .containsEntry("response_format",Map.of("type","json_object"));
    }
    @Test void missingModelAndInvalidInputsFailWithoutDownloadsOrPrivatePaths() {
        try(var engine=new LocalE5Embeddings("target/missing-model-for-test")) {
            assertThatThrownBy(()->engine.embed(List.of("unprefixed"))).isInstanceOf(ApiException.class);
            assertThatThrownBy(()->engine.embed(List.of("query: example"))).isInstanceOf(ApiException.class).hasMessageNotContaining("target");
        }
    }
}
