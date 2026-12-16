package com.digitalzoo.identification;

import com.digitalzoo.common.ApiException;
import com.fasterxml.jackson.databind.*;
import com.sun.net.httpserver.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
import org.junit.jupiter.api.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class AnimalReferenceTest {
    private static final ObjectMapper JSON=new ObjectMapper();
    private static final Instant NOW=Instant.parse("2026-12-15T00:00:00Z");
    private HttpServer server;private WikipediaReferenceClient client;
    private final AtomicInteger requests=new AtomicInteger();
    private final AtomicReference<String> mode=new AtomicReference<>("ok");
    private final List<Map<String,String>> observed=new CopyOnWriteArrayList<>();
    @BeforeEach void start()throws Exception{
        server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        server.setExecutor(Executors.newCachedThreadPool(job->{var thread=new Thread(job);thread.setDaemon(true);return thread;}));
        server.createContext("/w/api.php",exchange->{
            requests.incrementAndGet();var record=new HashMap<String,String>();record.put("method",exchange.getRequestMethod());record.put("query",exchange.getRequestURI().getRawQuery());
            for(String header:List.of("Authorization","Cookie","Origin","X-XSRF-TOKEN","User-Agent"))record.put(header,Objects.toString(exchange.getRequestHeaders().getFirst(header),""));
            record.put("body",new String(exchange.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));observed.add(record);
            try{
                String current=mode.get();int status=200;
                String title=java.net.URLDecoder.decode(exchange.getRequestURI().getRawQuery(),StandardCharsets.UTF_8).split("titles=",2)[1].split("&",2)[0];
                String code=IdentificationCategories.ENABLED.stream().filter(c->c.article().equals(title)).map(IdentificationCategories.Category::code).findFirst().orElseThrow();
                String body=body(code);
                if(current.equals("timeout"))Thread.sleep(700);
                if(current.equals("429")){status=429;exchange.getResponseHeaders().set("Retry-After","120");}
                if(current.equals("503"))status=503;
                if(current.equals("redirect")){status=302;exchange.getResponseHeaders().set("Location","http://127.0.0.1:"+server.getAddress().getPort()+"/unapproved");}
                if(current.equals("malformed"))body="{broken";
                if(current.equals("large"))body="x".repeat(70000);
                if(current.equals("missing"))body="{\"query\":{\"pages\":[{\"missing\":true}]}}";
                if(current.equals("wrong-title"))body=body.replace("\"Tiger\"","\"Tiger (software)\"");
                if(current.equals("wrong-entity"))body=body.replace("Q19939","Q7378");
                if(current.equals("disambiguation"))body=body.replace("\"pageprops\":{","\"pageprops\":{\"disambiguation\":\"\",");
                if(current.equals("wrong-license"))body=body.replace("creativecommons.org","unapproved.example");
                byte[] bytes=body.getBytes(StandardCharsets.UTF_8);exchange.getResponseHeaders().set("Content-Type","application/json");exchange.sendResponseHeaders(status,bytes.length);exchange.getResponseBody().write(bytes);
            }catch(Exception ignored){}finally{exchange.close();}
        });
        server.start();client=new WikipediaReferenceClient(JSON,URI.create("http://127.0.0.1:"+server.getAddress().getPort()+"/w/api.php"),Duration.ofMillis(300));
    }
    @AfterEach void stop(){client.close();server.stop(0);}
    static String body(String code)throws Exception{
        var a=WikipediaReferenceClient.article(code);
        return JSON.writeValueAsString(Map.of("query",Map.of("rightsinfo",Map.of("text","Creative Commons Attribution-Share Alike 4.0","url","https://creativecommons.org/licenses/by-sa/4.0/deed.en"),
                "pages",List.of(Map.of("pageid",a.pageId(),"ns",0,"title",a.title(),"pageprops",Map.of("wikibase_item",a.entity()),
                        "extract",a.title()+" is an animal category. This controlled plain-text reference excerpt contains enough characters for the contract test; it is fictional test content.",
                        "revisions",List.of(Map.of("revid",12345,"timestamp","2026-12-14T00:00:00Z")))))));
    }
    @Test void usesOnlyReviewedGetAndRetainsAttributionWithoutPrivateData(){
        var result=client.fetch("tiger",NOW);assertThat(result.article()).isEqualTo("Tiger");assertThat(result.sourceUrl()).isEqualTo("https://en.wikipedia.org/wiki/Tiger");assertThat(result.revisionId()).isEqualTo(12345);
        assertThat(result.license()).contains("4.0");assertThat(result.retrievedAt()).isEqualTo(NOW);
        var sent=observed.getFirst();assertThat(sent.get("method")).isEqualTo("GET");assertThat(sent.get("body")).isEmpty();assertThat(sent.get("query")).contains("titles=Tiger","explaintext=1","maxlag=5");
        for(String key:List.of("Authorization","Cookie","Origin","X-XSRF-TOKEN"))assertThat(sent.get(key)).isEmpty();assertThat(sent.get("User-Agent")).isEqualTo(WikipediaReferenceClient.USER_AGENT);
        assertThatThrownBy(()->client.fetch("tiger?private=photo",NOW)).isInstanceOf(ApiException.class);assertThat(requests.get()).isEqualTo(1);
        assertThat(WikipediaReferenceClient.article("elephant").title()).isEqualTo("Elephant");assertThat(WikipediaReferenceClient.article("macaw").title()).isEqualTo("Macaw");
    }
    @Test void rejectsMalformedMissingDisambiguatedWrongTaxonomyOversizedAndRedirectedResponses(){
        for(String failure:List.of("malformed","missing","wrong-title","wrong-entity","disambiguation","wrong-license","large","redirect","503")){
            mode.set(failure);assertThatThrownBy(()->client.fetch("tiger",NOW)).as(failure).isInstanceOf(WikipediaReferenceClient.Unavailable.class);
        }
        assertThat(requests.get()).isEqualTo(9);
    }
    @Test void timesOutAndHonorsProviderRetryAfter(){
        mode.set("429");assertThatThrownBy(()->client.fetch("tiger",NOW)).isInstanceOfSatisfying(WikipediaReferenceClient.Unavailable.class,f->assertThat(f.retryAt).isEqualTo(NOW.plusSeconds(120)));
        mode.set("timeout");long start=System.nanoTime();assertThatThrownBy(()->client.fetch("tiger",NOW)).isInstanceOf(WikipediaReferenceClient.Unavailable.class);
        assertThat(Duration.ofNanos(System.nanoTime()-start)).isLessThan(Duration.ofSeconds(2));
        assertThat(WikipediaReferenceClient.retryAt("Wed, 16 Dec 2026 00:00:00 GMT",NOW)).isEqualTo(NOW.plusSeconds(86400));
    }
    @Test void everyEnabledCategoryFetchesItsReviewedBroadArticleWithAttribution(){
        for(var category:IdentificationCategories.ENABLED){
            var result=client.fetch(category.code(),NOW);
            assertThat(result.category()).isEqualTo(category.code());assertThat(result.article()).isEqualTo(category.article());
            assertThat(result.text()).startsWith(category.article());assertThat(result.license()).contains("4.0");
        }
        assertThat(requests.get()).isEqualTo(IdentificationCategories.ENABLED.size());
    }
    static final class MutableClock extends Clock {
        volatile Instant now=NOW;
        public ZoneId getZone(){return ZoneOffset.UTC;}public Clock withZone(ZoneId zone){return this;}public Instant instant(){return now;}
    }
    static WikipediaReferenceClient.Description description(String category,Instant now,long revision){var a=WikipediaReferenceClient.article(category);return new WikipediaReferenceClient.Description(category,a.title(),"Controlled reference excerpt",a.url(),"Creative Commons Attribution-Share Alike 4.0","https://creativecommons.org/licenses/by-sa/4.0/deed.en",revision,NOW,now);}
    @Test void deduplicatesConcurrentRequestsAndReusesFreshCache()throws Exception{
        var source=mock(WikipediaReferenceClient.class);var clock=new MutableClock();var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        when(source.fetch(eq("lion"),any())).thenAnswer(call->{entered.countDown();assertThat(release.await(2,TimeUnit.SECONDS)).isTrue();return description("lion",clock.instant(),11);});
        var reference=new GeneralAnimalReference(source,clock,Duration.ofSeconds(10),Duration.ofMinutes(1));
        try(var callers=Executors.newFixedThreadPool(3)){
            var first=callers.submit(()->reference.get("lion"));assertThat(entered.await(1,TimeUnit.SECONDS)).isTrue();
            var second=callers.submit(()->reference.get("lion"));var third=callers.submit(()->reference.get("lion"));release.countDown();
            assertThat(first.get().status()).isEqualTo("AVAILABLE");assertThat(second.get().status()).isEqualTo("AVAILABLE");assertThat(third.get().status()).isEqualTo("AVAILABLE");
            assertThat(reference.get("lion").cached()).isTrue();verify(source,times(1)).fetch(eq("lion"),any());
        }finally{release.countDown();reference.close();}
    }
    @Test void returnsLabelledStaleDuringFailureThenExpiresWithoutBreakingPrediction()throws Exception{
        var source=mock(WikipediaReferenceClient.class);var clock=new MutableClock();
        when(source.fetch(eq("lion"),any())).thenAnswer(call->description("lion",clock.instant(),11));
        var reference=new GeneralAnimalReference(source,clock,Duration.ofSeconds(5),Duration.ofSeconds(20));
        try{
            assertThat(reference.get("lion").status()).isEqualTo("AVAILABLE");clock.now=NOW.plusSeconds(6);
            when(source.fetch(eq("lion"),any())).thenThrow(new WikipediaReferenceClient.Unavailable(NOW.plusSeconds(120)));
            assertThat(reference.get("lion").status()).isEqualTo("STALE");
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(1);while(mockingDetails(source).getInvocations().size()<2&&System.nanoTime()<until)Thread.sleep(5);
            assertThat(reference.get("lion").text()).isEqualTo("Controlled reference excerpt");
            clock.now=NOW.plusSeconds(21);assertThat(reference.get("lion").status()).isEqualTo("UNAVAILABLE");
            verify(source,times(2)).fetch(eq("lion"),any());
        }finally{reference.close();}
    }
    @Test void refreshesExpiredCacheAndBoundsProviderRate()throws Exception{
        var source=mock(WikipediaReferenceClient.class);var clock=new MutableClock();var count=new AtomicInteger();
        when(source.fetch(anyString(),any())).thenAnswer(call->description(call.getArgument(0),clock.instant(),count.incrementAndGet()));
        var reference=new GeneralAnimalReference(source,clock,Duration.ofSeconds(5),Duration.ofSeconds(20));
        try{
            assertThat(reference.get("lion").revisionId()).isEqualTo(1);
            assertThat(reference.get("tiger").status()).isEqualTo("UNAVAILABLE");verify(source,never()).fetch(eq("tiger"),any());
            clock.now=NOW.plusSeconds(6);assertThat(reference.get("lion").status()).isEqualTo("STALE");
            long until=System.nanoTime()+TimeUnit.SECONDS.toNanos(1);GeneralAnimalReference.Result result;
            do{result=reference.get("lion");if(result.revisionId()==2)break;Thread.sleep(5);}while(System.nanoTime()<until);
            assertThat(result.revisionId()).isEqualTo(2);assertThat(result.status()).isEqualTo("AVAILABLE");
        }finally{reference.close();}
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="reference.live",matches="true")
    void verifiesSmallRealWikipediaLookup()throws Exception{
        try(var live=new WikipediaReferenceClient(JSON)){
            var result=live.fetch("cattle",Instant.now());assertThat(result.article()).isEqualTo("Cattle");assertThat(result.text()).containsIgnoringCase("cattle");
            var evidence=Map.of("category",result.category(),"article",result.article(),"source",result.sourceUrl(),"license",result.license(),"revision",result.revisionId(),"retrievedAt",result.retrievedAt().toString(),"characters",result.text().length());
            JSON.writerWithDefaultPrettyPrinter().writeValue(Path.of("../.runtime/dependencies/identification-expansion/real-reference.json").toFile(),evidence);
        }
    }
}
