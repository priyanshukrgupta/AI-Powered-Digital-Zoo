package com.digitalzoo.identification;

import com.digitalzoo.common.ApiException;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.*;
import java.nio.file.*;
import java.util.*;
import java.util.List;
import java.util.concurrent.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class IdentificationTest {
    @TempDir Path directory;
    static byte[] photo() throws IOException {
        var image=new BufferedImage(128,96,BufferedImage.TYPE_INT_RGB);
        for(int y=0;y<96;y++)for(int x=0;x<128;x++)image.setRGB(x,y,new Color((x*17+y*3)%256,(x+y*11)%256,(x*3+y*5)%256).getRGB());
        var out=new ByteArrayOutputStream();ImageIO.write(image,"png",out);return out.toByteArray();
    }
    static float[][] lion(){float[] a=new float[1000];Arrays.fill(a,-20);a[291]=20;return new float[][]{a,a.clone()};}
    static MockMultipartFile upload()throws IOException{return new MockMultipartFile("file","untrusted.exe","text/plain",photo());}
    @Test void checksContentDimensionsAndBytesBeforeDecoding() throws Exception {
        assertThat(IdentificationImage.decode(photo()).getWidth()).isEqualTo(128);
        assertThatThrownBy(()->IdentificationImage.decode("not a photo, even with a .jpg name".getBytes())).isInstanceOf(ApiException.class);
        assertThatThrownBy(()->IdentificationImage.decode(new byte[IdentificationImage.MAX_BYTES+1])).isInstanceOf(ApiException.class);
        byte[] forged=photo();ByteBuffer.wrap(forged).putInt(16,100000).putInt(20,100000);
        assertThatThrownBy(()->IdentificationImage.decode(forged)).isInstanceOf(ApiException.class);
        byte[] damaged=Arrays.copyOf(photo(),40);
        assertThatThrownBy(()->IdentificationImage.decode(damaged)).isInstanceOf(ApiException.class);
    }
    @Test void appliesRgbNormalizationNchwAndExifOrientation() throws Exception {
        var red=new BufferedImage(64,96,BufferedImage.TYPE_INT_RGB);var g=red.createGraphics();g.setColor(Color.RED);g.fillRect(0,0,64,96);g.dispose();
        float[] tensor=IdentificationImage.tensor(red,false);
        assertThat(tensor).hasSize(3*224*224);
        assertThat(tensor[0]).isCloseTo((1-.485f)/.229f,within(.0001f));
        assertThat(tensor[224*224]).isCloseTo(-.456f/.224f,within(.0001f));
        assertThat(tensor[2*224*224]).isCloseTo(-.406f/.225f,within(.0001f));
        var oriented=IdentificationImage.orient(red,6);assertThat(oriented.getWidth()).isEqualTo(96);assertThat(oriented.getHeight()).isEqualTo(64);
        var exif=ByteBuffer.allocate(40).order(ByteOrder.BIG_ENDIAN);exif.put((byte)255).put((byte)216).put((byte)255).put((byte)225).putShort((short)34).put(new byte[]{'E','x','i','f',0,0});
        exif.order(ByteOrder.LITTLE_ENDIAN).put((byte)'I').put((byte)'I').putShort((short)42).putInt(8).putShort((short)1).putShort((short)274).putShort((short)3).putInt(1).putShort((short)6).putShort((short)0).putInt(0);
        assertThat(IdentificationImage.orientation(exif.array())).isEqualTo(6);
    }
    @Test void rejectsUniformImagesDisagreementAndNoncatalogClasses(){
        assertThat(IdentificationPolicy.clearEnough(new BufferedImage(224,224,BufferedImage.TYPE_INT_RGB))).isFalse();
        assertThat(IdentificationPolicy.decide(lion()).outcome()).isEqualTo("IDENTIFIED");
        float[][] mixed=lion();mixed[1][291]=-20;mixed[1][292]=20;
        assertThat(IdentificationPolicy.decide(mixed).outcome()).isEqualTo("UNCERTAIN");
        float[][] unknown=lion();unknown[0][291]=-20;unknown[0][48]=20; // Komodo remains outside evaluated coverage; zebra is now enabled.
        assertThat(IdentificationPolicy.decide(unknown).outcome()).isEqualTo("UNSUPPORTED");
        assertThat(IdentificationPolicy.catalogCategory("Panthera tigris tigris")).isEqualTo("tiger");
        assertThat(IdentificationPolicy.catalogCategory("Varanus komodoensis")).isEmpty();
        assertThat(IdentificationPolicy.catalogCategory("Panthera leoFAKE")).isEmpty();
    }
    @Test void missingOrCorruptAssetsDoNotPreventConstructionAndRemainUnavailable()throws Exception{
        try(var model=new LocalVisionModel(directory.toString())){
            assertThat(model.installed()).isFalse();
            assertThatThrownBy(()->model.classify(IdentificationImage.decode(photo()))).isInstanceOf(ApiException.class).extracting("status").isEqualTo(503);
            Files.write(directory.resolve("model.onnx"),new byte[12]);
            assertThatThrownBy(()->model.classify(IdentificationImage.decode(photo()))).isInstanceOf(ApiException.class);
        }
    }
    @Test void predictsIndependentlyOfCatalogueRecordsAndDoesNotRetainPhotos()throws Exception{
        var model=mock(LocalVisionModel.class);when(model.classify(any())).thenReturn(lion());
        var service=new IdentificationService(model);
        try{
            var result=service.identify("visitor",upload());
            assertThat(result.outcome()).isEqualTo("IDENTIFIED");assertThat(result.category()).isEqualTo("lion");
            assertThat(result.label()).isEqualTo("Lion");assertThat(result.animals()).isEmpty();assertThat(result.species()).isEmpty();
            assertThat(result.zooStatus()).isEqualTo("NOT_REQUESTED");assertThat(result.message()).contains("does not identify an individual");
        }finally{service.close();}
    }
    @Test void serializesFirstRequestsAndKeepsBusyAfterCallerTimeoutUntilNativeWorkEnds()throws Exception{
        var model=mock(LocalVisionModel.class);var catalog=mock(IdentificationCatalog.class);
        var entered=new CountDownLatch(1);var release=new CountDownLatch(1);
        when(model.classify(any())).thenAnswer(call->{entered.countDown();assertThat(release.await(3,TimeUnit.SECONDS)).isTrue();return lion();});
        when(catalog.species("lion")).thenReturn(List.of());when(catalog.animals("lion")).thenReturn(List.of());
        var service=new IdentificationService(model,100);
        try{
            assertThatThrownBy(()->service.identify("first",upload())).isInstanceOf(ApiException.class).extracting("status").isEqualTo(503);
            assertThat(entered.await(1,TimeUnit.SECONDS)).isTrue();
            assertThatThrownBy(()->service.identify("second",upload())).isInstanceOf(ApiException.class).extracting("status").isEqualTo(429);
            verify(model,times(1)).classify(any());release.countDown();
            long expires=System.nanoTime()+TimeUnit.SECONDS.toNanos(2);while(Boolean.TRUE.equals(service.status().get("busy"))&&System.nanoTime()<expires)Thread.sleep(10);
            assertThat(service.status().get("busy")).isEqualTo(false);
        }finally{release.countDown();service.close();}
    }
    @Test void limitsPerAccountAndRecoversAfterValidationFailures()throws Exception{
        var service=new IdentificationService(mock(LocalVisionModel.class));
        try{
            for(int i=0;i<6;i++)assertThatThrownBy(()->service.identify("one",new MockMultipartFile("file",new byte[0]))).isInstanceOf(ApiException.class).extracting("status").isEqualTo(400);
            assertThatThrownBy(()->service.identify("one",upload())).isInstanceOf(ApiException.class).extracting("status").isEqualTo(429);
            assertThatThrownBy(()->service.identify("another",new MockMultipartFile("file",new byte[0]))).isInstanceOf(ApiException.class).extracting("status").isEqualTo(400);
            assertThat(service.status().get("busy")).isEqualTo(false);
        }finally{service.close();}
    }
}
