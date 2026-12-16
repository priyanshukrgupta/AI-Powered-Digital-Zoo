package com.digitalzoo.identification;

import ai.onnxruntime.*;
import com.digitalzoo.common.ApiException;
import jakarta.annotation.PreDestroy;
import java.awt.image.BufferedImage;
import java.nio.FloatBuffer;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** One lazy CPU session; does not own or close the shared ORT environment. */
@Component
public class LocalVisionModel implements AutoCloseable {
    public static final String REVISION="b1a19675d33130739e56503b5bfd6534a0f9e01d";
    static final String HASH="d36eea8c3298d339c232581dff18beed6651eacd607d0a531b7bdb100f8dc713";
    private enum Corroboration { LEGACY, CATTLE, ALL }
    private final Path directory;private final long expectedBytes;private final String expectedHash;private final Corroboration corroboration;
    private OrtSession session;
    private boolean closed;
    private final ScheduledExecutorService deadline=Executors.newSingleThreadScheduledExecutor(job->{var t=new Thread(job,"animal-identification-deadline");t.setDaemon(true);return t;});
    @org.springframework.beans.factory.annotation.Autowired
    public LocalVisionModel(@Value("${app.identification.model-directory:../.runtime/models/mobilenetv3-small}") String directory){this(directory,10_204_519,HASH,Corroboration.CATTLE);}
    // Package-private evaluation seam; production callers use only the pinned public constructor.
    LocalVisionModel(String directory,long expectedBytes,String expectedHash){this(directory,expectedBytes,expectedHash,false);}
    LocalVisionModel(String directory,long expectedBytes,String expectedHash,boolean unpaddedCorroboration){this(directory,expectedBytes,expectedHash,unpaddedCorroboration?Corroboration.ALL:Corroboration.LEGACY);}
    private LocalVisionModel(String directory,long expectedBytes,String expectedHash,Corroboration corroboration){this.directory=Path.of(directory).toAbsolutePath().normalize();this.expectedBytes=expectedBytes;this.expectedHash=expectedHash;this.corroboration=corroboration;}
    public boolean installed(){return !closed && Files.isRegularFile(directory.resolve("model.onnx"));}
    private void initialize() throws Exception {
        if(closed)throw unavailable();
        if(session!=null)return;
        long started=System.nanoTime();
        if(Files.size(directory.resolve("model.onnx"))!=expectedBytes)throw unavailable();
        try(var input=Files.newInputStream(directory.resolve("model.onnx"))){
            if(!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(input.readNBytes(Math.toIntExact(expectedBytes+1)))).equals(expectedHash))throw unavailable();
        }
        try(var options=new OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1);
            options.setExecutionMode(OrtSession.SessionOptions.ExecutionMode.SEQUENTIAL);
            options.setCPUArenaAllocator(false);options.setMemoryPatternOptimization(false);
            OrtSession next=OrtEnvironment.getEnvironment().createSession(directory.resolve("model.onnx").toString(),options);
            if(next.getInputNames().size()!=1){next.close();throw unavailable();}
            session=next;
            org.slf4j.LoggerFactory.getLogger(LocalVisionModel.class).info("Animal identification CPU model verified and loaded in {} ms",TimeUnit.NANOSECONDS.toMillis(System.nanoTime()-started));
        }
    }
    synchronized float[][] classify(BufferedImage image){
        try{
            initialize();long expires=System.nanoTime()+TimeUnit.SECONDS.toNanos(8);
            float[] main=infer(IdentificationImage.tensor(image,false),expires);int best=0;
            for(int i=1;i<main.length;i++)if(main[i]>main[best])best=i;
            var category=IdentificationPolicy.category(best);
            boolean unpadded=corroboration==Corroboration.ALL || (corroboration==Corroboration.CATTLE&&category!=null&&category.code().equals("cattle"));
            // Only cattle uses the calibrated unpadded corroboration. Preserve legacy unknown/mixed rejection elsewhere.
            return new float[][] {main,infer(IdentificationImage.tensor(image,true,unpadded),expires)};
        }catch(ApiException failure){throw failure;}
        catch(Exception|LinkageError failure){throw unavailable();}
    }
    private float[] infer(float[] pixels,long expires)throws Exception{
        long remaining=expires-System.nanoTime();if(remaining<=0)throw unavailable();
        try(var tensor=OnnxTensor.createTensor(OrtEnvironment.getEnvironment(),FloatBuffer.wrap(pixels),new long[]{1,3,224,224});var options=new OrtSession.RunOptions()){
            var timeout=deadline.schedule(()->{try{options.setTerminate(true);}catch(OrtException ignored){}},remaining,TimeUnit.NANOSECONDS);
            try(var output=session.run(Map.of(session.getInputNames().iterator().next(),tensor),options)){
                float[] logits=((float[][])output.get(0).getValue())[0];
                if(logits.length!=1000)throw unavailable();
                for(float n:logits)if(!Float.isFinite(n))throw unavailable();
                return logits;
            }finally{timeout.cancel(false);}
        }
    }
    static ApiException unavailable(){return new ApiException(503,"IDENTIFICATION_UNAVAILABLE","Animal identification is temporarily unavailable. Please retry later or explore the animal directory.");}
    @Override @PreDestroy public synchronized void close(){closed=true;deadline.shutdownNow();if(session!=null)try{session.close();}catch(OrtException ignored){}session=null;}
}
