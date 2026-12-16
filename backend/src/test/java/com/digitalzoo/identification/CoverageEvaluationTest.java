package com.digitalzoo.identification;

import com.fasterxml.jackson.databind.*;
import java.nio.file.*;
import java.util.*;
import org.junit.jupiter.api.*;
import static org.assertj.core.api.Assertions.*;

/** Opt-in raw inference acquisition. Split/labels are registered before examining model results. */
class CoverageEvaluationTest {
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="coverage.smoke",matches="true")
    void realSelectedModelRecognizesEveryEnabledCategoryAndRejectsRetainedDegradedProbes()throws Exception{
        Path root=Path.of("..").toAbsolutePath().normalize();var examples=new LinkedHashMap<String,String>();
        examples.put("lion","identification/photos/named-lion-4.jpg");examples.put("tiger","identification/photos/named-tiger-1.jpg");
        examples.put("elephant","identification/photos/named-elephant-1.jpg");examples.put("macaw","identification/photos/named-macaw-1.jpg");
        examples.put("cattle","identification-expansion/photos/cattle-taurine-2.jpg");examples.put("zebra","identification-expansion/photos/named-zebra-2.jpg");
        examples.put("bear","identification-expansion/photos/bear-brown-2.jpg");
        examples.put("crocodilian","identification-expansion/photos/named-crocodilian-alligator-2.jpg");examples.put("ostrich","identification-expansion/photos/named-ostrich-natural-1.jpg");
        var rows=new ArrayList<Map<String,Object>>();
        try(var model=new LocalVisionModel(root.resolve(".runtime/models/mobilenetv3-small").toString())){
            for(var example:examples.entrySet()){
                var image=IdentificationImage.decode(Files.readAllBytes(root.resolve(".runtime/dependencies/"+example.getValue())));
                var prediction=IdentificationPolicy.decide(model.classify(image));assertThat(IdentificationPolicy.clearEnough(image)).isTrue();image.flush();
                assertThat(prediction.outcome()).as(example.getKey()).isEqualTo("IDENTIFIED");assertThat(prediction.category().code()).isEqualTo(example.getKey());
            }
            for(String file:List.of("strong-blur.png","obstructed.png","partial.png","mixed-lion-tiger.png")){
                var image=IdentificationImage.decode(Files.readAllBytes(root.resolve(".runtime/dependencies/identification/"+file)));
                var prediction=IdentificationPolicy.decide(model.classify(image));String outcome=IdentificationPolicy.clearEnough(image)?prediction.outcome():"UNCERTAIN";image.flush();
                assertThat(outcome).as(file).isNotEqualTo("IDENTIFIED");rows.add(Map.of("file",file,"outcome",outcome));
            }
        }
        new ObjectMapper().writerWithDefaultPrettyPrinter().writeValue(root.resolve(".runtime/dependencies/identification-expansion/degraded-regression.json").toFile(),rows);
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="coverage.evaluate",matches="true")
    void recordsRealOutputsForTheRequestedSplit() throws Exception {
        Path root=Path.of("..").toAbsolutePath().normalize(),directory=root.resolve(".runtime/dependencies/identification-expansion");
        var json=new ObjectMapper();String split=System.getProperty("coverage.split","calibration");
        var manifest=json.readTree(directory.resolve("reviewed-manifest.json").toFile());var rows=new ArrayList<Map<String,Object>>();
        boolean alternative=System.getProperty("coverage.model","small").equals("large");
        boolean unpadded=System.getProperty("coverage.view","legacy").equals("unpadded");
        boolean selected=System.getProperty("coverage.view","legacy").equals("selected");
        try(var model=alternative?new LocalVisionModel(root.resolve(".runtime/models/mobilenetv3-large").toString(),21_949_218,"a88a7545cb3fbafffeb6f09140d56c88f73cebf6a892cd80cf8c5ce4f2a0293d"):
                selected?new LocalVisionModel(root.resolve(".runtime/models/mobilenetv3-small").toString()):new LocalVisionModel(root.resolve(".runtime/models/mobilenetv3-small").toString(),10_204_519,LocalVisionModel.HASH,unpadded)){
            for(var entry:manifest){
                if(!entry.path("split").asText().equals(split))continue;
                Path path=root.resolve(entry.path("path").asText());byte[] bytes=Files.readAllBytes(path);
                assertThat(HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256").digest(bytes))).isEqualTo(entry.path("sha256").asText());
                var image=IdentificationImage.decode(bytes);boolean clear=IdentificationPolicy.clearEnough(image);
                long started=System.nanoTime();float[][] outputs=model.classify(image);image.flush();
                var row=new LinkedHashMap<String,Object>();row.put("file",entry.path("file").asText());row.put("expected",entry.path("expected").asText());row.put("split",split);
                row.put("clear",clear);row.put("ms",(System.nanoTime()-started)/1_000_000);row.put("logits",outputs);rows.add(row);
                var decision=IdentificationPolicy.decide(outputs);row.put("actualOutcome",clear?decision.outcome():"UNCERTAIN");row.put("actualCategory",decision.category()==null?"":decision.category().code());
            }
        }
        assertThat(rows).isNotEmpty();json.writerWithDefaultPrettyPrinter().writeValue(directory.resolve(split+(alternative?"-large":"")+(unpadded?"-unpadded":"")+(selected?"-selected":"")+"-raw.json").toFile(),rows);
        System.out.println("COVERAGE: "+rows.size()+" actual images evaluated for "+split+"; raw results retained privately.");
    }
}
