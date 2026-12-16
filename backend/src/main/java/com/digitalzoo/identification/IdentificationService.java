package com.digitalzoo.identification;

import com.digitalzoo.common.ApiException;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

@Service
public class IdentificationService {
    // Legacy lists remain for older clients. Information is now loaded independently after recognition.
    public record Result(String outcome,String label,String message,List<IdentificationCatalog.Species> species,List<IdentificationCatalog.Animal> animals,String category,String zooStatus) { }
    private record Bucket(long minute,int count) { }
    private final Map<String,Bucket> buckets=new HashMap<>();
    private final LocalVisionModel model;private final long timeoutMillis;
    private final AtomicBoolean busy=new AtomicBoolean();
    private final ExecutorService worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,new SynchronousQueue<>(),task->{var t=new Thread(task,"animal-identification");t.setDaemon(true);return t;});
    @org.springframework.beans.factory.annotation.Autowired
    public IdentificationService(LocalVisionModel model){this(model,12000);}
    IdentificationService(LocalVisionModel model,long timeoutMillis){this.model=model;this.timeoutMillis=timeoutMillis;}
    public Map<String,Object> status(){return Map.of("installed",model.installed(),"busy",busy.get(),"supportedCategories",IdentificationCategories.ENABLED.stream().map(IdentificationCategories.Category::label).toList(),"maxBytes",IdentificationImage.MAX_BYTES);}
    private synchronized void rate(String user){
        long minute=System.currentTimeMillis()/60000;
        buckets.entrySet().removeIf(e->e.getValue().minute()!=minute);
        if(buckets.size()>=2048&&!buckets.containsKey(user))throw limited("Identification is busy. Please try again shortly.");
        Bucket old=buckets.get(user);int count=old==null?1:old.count()+1;
        if(count>6)throw limited("You can identify up to six photos per minute. Please wait before trying again.");
        buckets.put(user,new Bucket(minute,count));
    }
    public Result identify(String user,MultipartFile file){
        rate(user);
        if(!busy.compareAndSet(false,true))throw limited("Another photo is being analysed. Please try again shortly.");
        byte[] bytes;
        try{
            if(file==null||file.isEmpty()||file.getSize()>IdentificationImage.MAX_BYTES)throw new ApiException(400,"INVALID_IDENTIFICATION_IMAGE","Choose a JPEG or PNG photo up to 5 MiB.");
            bytes=file.getBytes();
        }catch(ApiException failure){busy.set(false);throw failure;}
        catch(Exception failure){busy.set(false);throw new ApiException(400,"INVALID_IDENTIFICATION_IMAGE","The photo could not be read. Choose another image.");}
        Future<Result> future;
        try{
            future=worker.submit(()->{
                try{
                    var image=IdentificationImage.decode(bytes);
                    try{
                        if(!IdentificationPolicy.clearEnough(image))return uncertain();
                        var decision=IdentificationPolicy.decide(model.classify(image));
                        if(!decision.outcome().equals("IDENTIFIED"))return decision.outcome().equals("UNSUPPORTED")?unsupported():uncertain();
                        return new Result("IDENTIFIED",decision.category().label(),"Predicted animal category. This does not identify an individual animal or subspecies. General and zoo information are looked up separately.",List.of(),List.of(),decision.category().code(),"NOT_REQUESTED");
                    }finally{image.flush();}
                }finally{Arrays.fill(bytes,(byte)0);busy.set(false);}
            });
        }catch(RejectedExecutionException rejected){Arrays.fill(bytes,(byte)0);busy.set(false);throw limited("Identification is busy. Please try again shortly.");}
        try{return future.get(timeoutMillis,TimeUnit.MILLISECONDS);}
        catch(TimeoutException timeout){throw LocalVisionModel.unavailable();}
        catch(InterruptedException interrupted){Thread.currentThread().interrupt();throw LocalVisionModel.unavailable();}
        catch(ExecutionException failure){if(failure.getCause() instanceof ApiException domain)throw domain;throw LocalVisionModel.unavailable();}
        // The worker alone releases the slot, even after a timeout/cancel. Native work never overlaps.
    }
    private static Result uncertain(){return new Result("UNCERTAIN","","Unable to identify confidently. Photograph one clearly visible animal in good light and try again.",List.of(),List.of(),"","NOT_APPLICABLE");}
    private static Result unsupported(){return new Result("UNSUPPORTED","","Species not currently supported, or the photo does not provide enough evidence. Try a supported animal or explore the directory.",List.of(),List.of(),"","NOT_APPLICABLE");}
    private static ApiException limited(String message){return new ApiException(429,"IDENTIFICATION_BUSY_OR_LIMITED",message);}
    @PreDestroy public void close(){worker.shutdown();try{if(!worker.awaitTermination(15,TimeUnit.SECONDS))worker.shutdownNow();}catch(InterruptedException interrupted){worker.shutdownNow();Thread.currentThread().interrupt();}}
}
