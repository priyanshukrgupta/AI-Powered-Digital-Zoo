package com.digitalzoo.identification;

import jakarta.annotation.PreDestroy;
import java.time.*;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/** Registry-bounded in-memory cache, single-flight refresh, one external request at a time. */
@Service
public class GeneralAnimalReference {
    public record Result(String status,String category,String title,String text,String message,String sourceName,String sourceUrl,String license,String licenseUrl,
                         String attribution,Instant retrievedAt,long revisionId,Instant revisionAt,boolean cached) { }
    private final WikipediaReferenceClient source;private final Clock clock;private final Duration ttl,staleLimit;
    private final Map<String,WikipediaReferenceClient.Description> cache=new HashMap<>();
    private final Map<String,CompletableFuture<WikipediaReferenceClient.Description>> flights=new HashMap<>();
    private final Map<String,Instant> retryAt=new HashMap<>();
    private Instant nextRequest=Instant.MIN;private boolean closed;
    private final ExecutorService worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new ArrayBlockingQueue<>(4),task->{var t=new Thread(task,"animal-reference");t.setDaemon(true);return t;});
    @org.springframework.beans.factory.annotation.Autowired
    public GeneralAnimalReference(WikipediaReferenceClient source,@Value("${app.identification.reference.cache-seconds:21600}") long ttlSeconds,
                                 @Value("${app.identification.reference.stale-seconds:604800}") long staleSeconds){this(source,Clock.systemUTC(),Duration.ofSeconds(ttlSeconds),Duration.ofSeconds(staleSeconds));}
    GeneralAnimalReference(WikipediaReferenceClient source,Clock clock,Duration ttl,Duration staleLimit){
        if(ttl.isNegative()||ttl.isZero()||ttl.compareTo(Duration.ofDays(1))>0||staleLimit.compareTo(ttl)<0||staleLimit.compareTo(Duration.ofDays(7))>0)throw new IllegalArgumentException("Invalid bounded reference cache expiry");
        this.source=source;this.clock=clock;this.ttl=ttl;this.staleLimit=staleLimit;
    }
    public Result get(String category){
        WikipediaReferenceClient.article(category);
        CompletableFuture<WikipediaReferenceClient.Description> future;
        synchronized(this){
            Instant now=clock.instant();var previous=cache.get(category);
            if(previous!=null&&now.isBefore(previous.retrievedAt().plus(ttl)))return available(previous,"AVAILABLE",true);
            future=flights.get(category);
            if(future==null){
                if(closed||now.isBefore(retryAt.getOrDefault(category,Instant.MIN))||now.isBefore(nextRequest))return fallback(category,now);
                future=new CompletableFuture<>();flights.put(category,future);var target=future;
                try{worker.execute(()->refresh(category,target));}catch(RejectedExecutionException full){flights.remove(category);return fallback(category,now);}
            }
            if(previous!=null&&now.isBefore(previous.retrievedAt().plus(staleLimit)))return available(previous,"STALE",true);
        }
        try{var loaded=future.get(3400,TimeUnit.MILLISECONDS);if(loaded!=null)return available(loaded,"AVAILABLE",false);}
        catch(InterruptedException interrupted){Thread.currentThread().interrupt();}catch(ExecutionException|TimeoutException ignored){}
        synchronized(this){return fallback(category,clock.instant());}
    }
    private void refresh(String category,CompletableFuture<WikipediaReferenceClient.Description> target){
        WikipediaReferenceClient.Description loaded=null;
        try{
            synchronized(this){if(closed||clock.instant().isBefore(nextRequest))return;nextRequest=clock.instant().plusSeconds(2);}
            loaded=source.fetch(category,clock.instant());
            synchronized(this){cache.put(category,loaded);retryAt.remove(category);}
        }catch(WikipediaReferenceClient.Unavailable failure){
            synchronized(this){retryAt.put(category,failure.retryAt);if(failure.retryAt.isAfter(nextRequest))nextRequest=failure.retryAt;}
        }catch(RuntimeException failure){synchronized(this){retryAt.put(category,clock.instant().plusSeconds(60));}}
        finally{synchronized(this){flights.remove(category);target.complete(loaded);}}
    }
    private Result fallback(String category,Instant now){
        var previous=cache.get(category);
        if(previous!=null&&now.isBefore(previous.retrievedAt().plus(staleLimit)))return available(previous,"STALE",true);
        return new Result("UNAVAILABLE",category,"","","General information temporarily unavailable.","","","","","",null,0,null,false);
    }
    private static Result available(WikipediaReferenceClient.Description d,String status,boolean cached){
        return new Result(status,d.category(),d.article(),d.text(),status.equals("STALE")?"Previously retrieved reference; live information is temporarily unavailable or being refreshed.":"General reference information; it does not establish an individual animal or subspecies.",
                "Wikipedia",d.sourceUrl(),d.license(),d.licenseUrl(),"Wikipedia contributors. Plain-text introductory excerpt; shortened by the source API.",d.retrievedAt(),d.revisionId(),d.revisionAt(),cached);
    }
    @PreDestroy public synchronized void close(){closed=true;worker.shutdownNow();flights.values().forEach(f->f.complete(null));flights.clear();cache.clear();retryAt.clear();}
}
