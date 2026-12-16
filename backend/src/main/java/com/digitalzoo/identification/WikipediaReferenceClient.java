package com.digitalzoo.identification;

import com.digitalzoo.common.ApiException;
import com.fasterxml.jackson.databind.*;
import jakarta.annotation.PreDestroy;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.*;
import java.nio.ByteBuffer;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.stereotype.Component;

/** Independent GET client: no inbound headers, application credentials, photos or arbitrary searches. */
@Component
public class WikipediaReferenceClient implements AutoCloseable {
    record Article(String category,String title,String entity,long pageId) {
        String url(){return "https://en.wikipedia.org/wiki/"+title;}
    }
    static final Map<String,Article> ARTICLES=IdentificationCategories.ENABLED.stream().collect(java.util.stream.Collectors.toUnmodifiableMap(
            IdentificationCategories.Category::code,c->new Article(c.code(),c.article(),c.entity(),c.pageId())));
    static final String USER_AGENT="DigitalZooAnimalInfo/1.0 (+https://github.com/priyanshukrgupta/AI-Powered-Digital-Zoo; educational reference reader)";
    record Description(String category,String article,String text,String sourceUrl,String license,String licenseUrl,long revisionId,Instant revisionAt,Instant retrievedAt) { }
    static final class Unavailable extends RuntimeException {
        final Instant retryAt;
        Unavailable(Instant retryAt){super("General reference unavailable");this.retryAt=retryAt;}
    }
    private final ObjectMapper json;private final HttpClient client;private final URI endpoint;private final Duration timeout;
    @org.springframework.beans.factory.annotation.Autowired
    public WikipediaReferenceClient(ObjectMapper json){this(json,URI.create("https://en.wikipedia.org/w/api.php"),Duration.ofSeconds(3));}
    // Package-private, loopback-only test seam; no configurable production endpoint/redirect/credentials.
    WikipediaReferenceClient(ObjectMapper json,URI endpoint,Duration timeout){
        boolean production=endpoint.equals(URI.create("https://en.wikipedia.org/w/api.php"));
        boolean fixture="http".equals(endpoint.getScheme())&&"127.0.0.1".equals(endpoint.getHost())&&"/w/api.php".equals(endpoint.getPath());
        if((!production&&!fixture)||endpoint.getUserInfo()!=null||endpoint.getQuery()!=null||endpoint.getFragment()!=null)throw new IllegalArgumentException("Unapproved reference endpoint");
        this.json=json;this.endpoint=endpoint;this.timeout=timeout;
        client=HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).followRedirects(HttpClient.Redirect.NEVER).build();
    }
    static Article article(String category){var article=ARTICLES.get(category);if(article==null)throw new ApiException(400,"UNSUPPORTED_REFERENCE_CATEGORY","Choose a currently supported identification category.");return article;}
    Description fetch(String category,Instant now){
        Article article=article(category);
        URI uri=URI.create(endpoint+"?action=query&format=json&formatversion=2&prop=extracts%7Cinfo%7Cpageprops%7Crevisions&titles="+article.title()
                +"&exintro=1&explaintext=1&exchars=900&inprop=url&rvprop=ids%7Ctimestamp&meta=siteinfo&siprop=rightsinfo&maxlag=5");
        var request=HttpRequest.newBuilder(uri).timeout(timeout).header("User-Agent",USER_AGENT).header("Accept","application/json").GET().build();
        var pending=client.sendAsync(request,ignored->new BoundedBody());
        try{
            var response=pending.get(timeout.toMillis()+200,TimeUnit.MILLISECONDS);
            if(response.statusCode()!=200)throw new Unavailable(retryAt(response.headers().firstValue("Retry-After").orElse(""),now));
            if(!response.headers().firstValue("Content-Type").orElse("").toLowerCase(Locale.ROOT).startsWith("application/json"))throw new Unavailable(now.plusSeconds(60));
            JsonNode root=json.readTree(response.body());
            if(root.has("error"))throw new Unavailable(retryAt(response.headers().firstValue("Retry-After").orElse(""),now));
            JsonNode pages=root.path("query").path("pages"),rights=root.path("query").path("rightsinfo");
            if(!pages.isArray()||pages.size()!=1)throw new Unavailable(now.plusSeconds(60));
            JsonNode page=pages.get(0),revision=page.path("revisions").path(0);
            if(page.has("missing")||page.path("ns").asInt(-1)!=0||page.path("pageid").asLong()!=article.pageId()
                    ||!page.path("title").asText().equals(article.title())||page.path("pageprops").has("disambiguation")
                    ||!page.path("pageprops").path("wikibase_item").asText().equals(article.entity())||revision.path("revid").asLong()<=0)
                throw new Unavailable(now.plusSeconds(300));
            String text=page.path("extract").asText("").replaceAll("[\\p{Cntrl}&&[^\\n\\t]]","").replaceAll("\\s+"," ").strip();
            String licenseUrl=rights.path("url").asText(),license=rights.path("text").asText();
            if(text.length()<60||text.length()>2000||license.length()>120||!license.contains("4.0")||!license.contains("Creative Commons"))throw new Unavailable(now.plusSeconds(300));
            URI licenseUri=URI.create(licenseUrl);
            if(!"https".equals(licenseUri.getScheme())||!"creativecommons.org".equals(licenseUri.getHost())||licenseUri.getUserInfo()!=null
                    ||licenseUri.getQuery()!=null||licenseUri.getFragment()!=null||!licenseUri.getPath().startsWith("/licenses/by-sa/4.0/"))throw new Unavailable(now.plusSeconds(300));
            // Keep the provider's own bounded extract, without invented extra fact fields or HTML rendering.
            return new Description(category,article.title(),text,article.url(),license,licenseUrl,revision.path("revid").asLong(),Instant.parse(revision.path("timestamp").asText()),now);
        }catch(Unavailable failure){throw failure;}
        catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw new Unavailable(now.plusSeconds(60));}
        catch(Exception failure){throw new Unavailable(now.plusSeconds(60));}
        finally{if(!pending.isDone())pending.cancel(true);}
    }
    static Instant retryAt(String header,Instant now){
        try{long seconds=Long.parseLong(header.strip());if(seconds>=0)return now.plusSeconds(Math.max(60,seconds));}catch(RuntimeException ignored){}
        try{Instant date=ZonedDateTime.parse(header,DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();return date.isAfter(now.plusSeconds(60))?date:now.plusSeconds(60);}catch(RuntimeException ignored){}
        return now.plusSeconds(60);
    }
    @Override @PreDestroy public void close(){client.shutdownNow();}
    private static final class BoundedBody implements HttpResponse.BodySubscriber<byte[]> {
        private final CompletableFuture<byte[]> result=new CompletableFuture<>();private final ByteArrayOutputStream bytes=new ByteArrayOutputStream();private Flow.Subscription subscription;
        public CompletionStage<byte[]> getBody(){return result;}
        public void onSubscribe(Flow.Subscription value){subscription=value;value.request(1);}
        public void onNext(List<ByteBuffer> parts){for(var part:parts){if(bytes.size()+part.remaining()>65536){subscription.cancel();result.completeExceptionally(new IllegalArgumentException("Reference response too large"));return;}byte[] next=new byte[part.remaining()];part.get(next);bytes.writeBytes(next);}subscription.request(1);}
        public void onError(Throwable failure){result.completeExceptionally(failure);}
        public void onComplete(){result.complete(bytes.toByteArray());}
    }
}
