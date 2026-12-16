package com.digitalzoo.identification;

import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.assertj.core.api.Assertions.*;

/** Explicit opt-in real-asset evaluation. No network, database, or training. */
class VisionEvaluationTest {
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="vision.shared",matches="true")
    void visionCleanupPreservesRealRagEnvironment() throws Exception {
        Path root=Path.of("..").toAbsolutePath().normalize();
        try(var e5=new com.digitalzoo.assistant.LocalE5Embeddings(root.resolve(".runtime/models/multilingual-e5-small").toString())){
            assertThat(e5.embed(List.of("query: elephant diet before vision"))).hasSize(1);
            try(var vision=new LocalVisionModel(root.resolve(".runtime/models/mobilenetv3-small").toString())){
                var image=IdentificationImage.decode(Files.readAllBytes(root.resolve(".runtime/dependencies/identification/photos/named-lion-4.jpg")));
                assertThat(IdentificationPolicy.decide(vision.classify(image)).outcome()).isEqualTo("IDENTIFIED");image.flush();
            }
            assertThat(e5.embed(List.of("query: elephant diet after vision cleanup")).getFirst()).hasSize(384);
        }
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="vision.augment",matches="true")
    void evaluatesDegradedAndMixedImagesAndBuildsReviewSheet() throws Exception {
        Path root=Path.of("..").toAbsolutePath().normalize(),directory=root.resolve(".runtime/dependencies/identification");var json=new ObjectMapper();
        var all=new ArrayList<JsonNode>();json.readTree(directory.resolve("evaluation-manifest.json").toFile()).forEach(all::add);json.readTree(directory.resolve("fresh-evaluation-manifest.json").toFile()).forEach(all::add);
        var sheet=new java.awt.image.BufferedImage(1200,((all.size()+5)/6)*170,java.awt.image.BufferedImage.TYPE_INT_RGB);var g=sheet.createGraphics();g.setColor(java.awt.Color.WHITE);g.fillRect(0,0,sheet.getWidth(),sheet.getHeight());
        int i=0;for(var entry:all){var image=javax.imageio.ImageIO.read(directory.resolve("photos/"+entry.path("file").asText()).toFile());int x=i%6*200,y=i/6*170;g.drawImage(image,x,y,200,140,null);g.setColor(java.awt.Color.BLACK);g.drawString(entry.path("file").asText(),x+3,y+155);i++;image.flush();}g.dispose();javax.imageio.ImageIO.write(sheet,"png",directory.resolve("contact-sheet.png").toFile());sheet.flush();
        var lion=IdentificationImage.decode(Files.readAllBytes(directory.resolve("photos/named-lion-3.jpg")));var tiger=IdentificationImage.decode(Files.readAllBytes(directory.resolve("photos/named-tiger-1.jpg")));
        var variants=new LinkedHashMap<String,java.awt.image.BufferedImage>();
        var tiny=new java.awt.image.BufferedImage(12,12,java.awt.image.BufferedImage.TYPE_INT_RGB);g=tiny.createGraphics();g.drawImage(tiger,0,0,12,12,null);g.dispose();
        var blurry=new java.awt.image.BufferedImage(480,480,java.awt.image.BufferedImage.TYPE_INT_RGB);g=blurry.createGraphics();g.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,java.awt.RenderingHints.VALUE_INTERPOLATION_BICUBIC);g.drawImage(tiny,0,0,480,480,null);g.dispose();variants.put("strong-blur",blurry);
        var obstructed=new java.awt.image.BufferedImage(480,480,java.awt.image.BufferedImage.TYPE_INT_RGB);g=obstructed.createGraphics();g.drawImage(tiger,0,0,480,480,null);g.setColor(java.awt.Color.GRAY);g.fillRect(0,0,430,480);g.dispose();variants.put("obstructed",obstructed);
        var partial=new java.awt.image.BufferedImage(480,480,java.awt.image.BufferedImage.TYPE_INT_RGB);g=partial.createGraphics();g.drawImage(tiger,0,0,480,480,0,0,Math.max(1,tiger.getWidth()/5),tiger.getHeight()/2,null);g.dispose();variants.put("partial",partial);
        var mixed=new java.awt.image.BufferedImage(800,480,java.awt.image.BufferedImage.TYPE_INT_RGB);g=mixed.createGraphics();g.drawImage(lion,0,0,400,480,null);g.drawImage(tiger,400,0,400,480,null);g.dispose();variants.put("mixed-lion-tiger",mixed);
        var rows=new ArrayList<Map<String,Object>>();
        try(var model=new LocalVisionModel(root.resolve(".runtime/models/mobilenetv3-small").toString())){
            for(var entry:variants.entrySet()){
                var image=entry.getValue();boolean clear=IdentificationPolicy.clearEnough(image);var decision=IdentificationPolicy.decide(model.classify(image));
                var row=Map.<String,Object>of("variant",entry.getKey(),"clear",clear,"outcome",clear?decision.outcome():"UNCERTAIN","predicted",decision.category()==null?"":decision.category().code());rows.add(row);System.out.println("DEGRADED "+json.writeValueAsString(row));
                javax.imageio.ImageIO.write(image,"png",directory.resolve(entry.getKey()+".png").toFile());image.flush();
            }
        }
        json.writerWithDefaultPrettyPrinter().writeValue(directory.resolve("degraded-evaluation.json").toFile(),rows);lion.flush();tiger.flush();
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="vision.compare",matches="true")
    void compareReference() throws Exception {
        Path root=Path.of("..").toAbsolutePath().normalize();var json=new ObjectMapper();
        var labels=json.readTree(root.resolve(".runtime/models/mobilenetv3-small/config.json").toFile()).path("id2label");
        try(var options=new ai.onnxruntime.OrtSession.SessionOptions()){
            options.setIntraOpNumThreads(2);options.setInterOpNumThreads(1);
            try(var session=ai.onnxruntime.OrtEnvironment.getEnvironment().createSession(root.resolve(".runtime/models/mobilenetv3-small/model.onnx").toString(),options)){
                System.out.println("INPUT "+session.getInputInfo());System.out.println("METADATA "+session.getMetadata());
                for(String file:List.of("named-lion-1.jpg","named-tiger-1.jpg","named-elephant-1.jpg","named-macaw-1.jpg")){
                    var image=IdentificationImage.decode(Files.readAllBytes(root.resolve(".runtime/dependencies/identification/photos/"+file)));
                    float[] pixels=IdentificationImage.tensor(image,false);image.flush();
                    try(var tensor=ai.onnxruntime.OnnxTensor.createTensor(ai.onnxruntime.OrtEnvironment.getEnvironment(),java.nio.FloatBuffer.wrap(pixels),new long[]{1,3,224,224});var output=session.run(Map.of(session.getInputNames().iterator().next(),tensor))){
                        float[] logits=((float[][])output.get(0).getValue())[0];int best=0;for(int i=0;i<1000;i++)if(logits[i]>logits[best])best=i;
                        System.out.println("REFERENCE "+file+" "+best+" "+labels.path(""+best).asText());
                    }
                }
            }
        }
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="vision.evaluate",matches="true")
    void evaluatePinnedRealModel() throws Exception {
        Path root=Path.of("..").toAbsolutePath().normalize();var json=new ObjectMapper();
        var labels=json.readTree(root.resolve(".runtime/models/mobilenetv3-small/config.json").toFile()).path("id2label");
        String manifestName=System.getProperty("vision.split","calibration").equals("fresh-held-out")?"fresh-evaluation-manifest.json":"evaluation-manifest.json";
        var manifest=json.readTree(root.resolve(".runtime/dependencies/identification/"+manifestName).toFile());
        var rows=new ArrayList<Map<String,Object>>();
        try(var model=new LocalVisionModel(root.resolve(".runtime/models/mobilenetv3-small").toString())){
            for(var entry:manifest){
                if(!entry.path("split").asText().equals(System.getProperty("vision.split","calibration")))continue;
                var image=IdentificationImage.decode(Files.readAllBytes(root.resolve(".runtime/dependencies/identification/photos").resolve(entry.path("file").asText())));
                boolean clear=IdentificationPolicy.clearEnough(image);
                long started=System.nanoTime();var outputs=model.classify(image);image.flush();
                var row=new LinkedHashMap<String,Object>();row.put("file",entry.path("file").asText());row.put("split",entry.path("split").asText());row.put("expected",entry.path("expected").asText());row.put("ms",(System.nanoTime()-started)/1_000_000);
                var decision=IdentificationPolicy.decide(outputs);row.put("clear",clear);row.put("outcome",clear?decision.outcome():"UNCERTAIN");row.put("predicted",decision.category()==null?"":decision.category().code());
                var views=new ArrayList<Object>();
                for(float[] logits:outputs){
                    double max=Arrays.stream(toDouble(logits)).max().orElseThrow(),sum=0;for(float n:logits)sum+=Math.exp(n-max);
                    var order=new ArrayList<Integer>();for(int i=0;i<logits.length;i++)order.add(i);order.sort((a,b)->Float.compare(logits[b],logits[a]));
                    var top=new ArrayList<Object>();for(int i:order.subList(0,5))top.add(Map.of("id",i,"label",labels.path(""+i).asText(),"score",Math.exp(logits[i]-max)/sum));views.add(top);
                }
                row.put("views",views);rows.add(row);
                System.out.println("VISION "+json.writeValueAsString(row));
            }
        }
        json.writerWithDefaultPrettyPrinter().writeValue(root.resolve(".runtime/dependencies/identification/"+System.getProperty("vision.split","calibration")+"-evaluation.json").toFile(),rows);
        assertThat(rows).isNotEmpty();
    }
    private static double[] toDouble(float[] values){double[] result=new double[values.length];for(int i=0;i<values.length;i++)result[i]=values[i];return result;}
}
