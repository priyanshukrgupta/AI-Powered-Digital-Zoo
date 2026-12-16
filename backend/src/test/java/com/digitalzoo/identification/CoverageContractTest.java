package com.digitalzoo.identification;

import java.util.*;
import org.junit.jupiter.api.Test;
import static org.assertj.core.api.Assertions.*;

class CoverageContractTest {
    @Test void registryKeepsEnabledModelStatusTaxonomyAndReferenceCoverageConsistent(){
        assertThat(IdentificationCategories.ENABLED).extracting(IdentificationCategories.Category::code)
                .containsExactly("lion","tiger","elephant","macaw","cattle","zebra","bear","crocodilian","ostrich");
        var seen=new HashSet<Integer>();
        for(var category:IdentificationCategories.ENABLED){
            assertThat(category.indexes()).isNotEmpty();assertThat(category.taxa()).isNotEmpty();
            for(int index:category.indexes()){assertThat(index).isBetween(0,999);assertThat(seen.add(index)).isTrue();assertThat(IdentificationPolicy.category(index)).isSameAs(category);}
            var source=WikipediaReferenceClient.article(category.code());assertThat(source.title()).isEqualTo(category.article());
            assertThat(source.pageId()).isEqualTo(category.pageId());assertThat(source.entity()).isEqualTo(category.entity());
        }
        var service=new IdentificationService(org.mockito.Mockito.mock(LocalVisionModel.class));
        try{assertThat(service.status().get("supportedCategories")).isEqualTo(IdentificationCategories.ENABLED.stream().map(IdentificationCategories.Category::label).toList());}
        finally{service.close();}
    }
    @Test void broadCattleMappingNeverIncludesBuffaloBisonOrOtherWildBovines(){
        for(String taxon:List.of("Bos taurus","Bos indicus","Bos taurus indicus","Bos primigenius taurus"))assertThat(IdentificationPolicy.catalogCategory(taxon)).isEqualTo("cattle");
        for(String taxon:List.of("Bubalus bubalis","Bison bison","Bos gaurus","Bos grunniens","Bos taurusFAKE","Bos javanicus"))assertThat(IdentificationPolicy.catalogCategory(taxon)).isEmpty();
        assertThat(IdentificationCategories.ENABLED.stream().filter(c->c.code().equals("cattle")).findFirst().orElseThrow().indexes()).containsExactly(345);
    }
    @Test void rejectsDisabledAndLookalikeModelLabelsWithoutRenormalizingOverAnimals(){
        for(int index:List.of(151,268,269,270,273,281,285,339,346,347,348,349,351,352,365,366,367,368,370,373,382,383,690,934)){
            float[] logits=new float[1000];Arrays.fill(logits,-20);logits[index]=20;
            assertThat(IdentificationPolicy.decide(new float[][]{logits,logits}).outcome()).as("Model label %s",index).isEqualTo("UNSUPPORTED");
        }
        float[] cattle=new float[1000],buffalo=new float[1000];Arrays.fill(cattle,-20);Arrays.fill(buffalo,-20);cattle[345]=20;buffalo[346]=20;
        assertThat(IdentificationPolicy.decide(new float[][]{cattle,buffalo}).outcome()).isEqualTo("UNSUPPORTED");
        cattle[345]=1;cattle[690]=3;assertThat(IdentificationPolicy.decide(new float[][]{cattle,cattle}).outcome()).isEqualTo("UNSUPPORTED");
    }
    @Test void taxonomyUsesReviewedWordBoundariesAndNeverLooseCommonNames(){
        var examples=Map.of("Equus quagga burchellii","zebra","Ursus maritimus","bear","Alligator mississippiensis","crocodilian","Crocodylus niloticus","crocodilian","Struthio camelus","ostrich");
        examples.forEach((taxon,category)->assertThat(IdentificationPolicy.catalogCategory(taxon)).isEqualTo(category));
        for(String taxon:List.of("Gorilla gorilla","Canis lupus","Felis catus","Macaca mulatta","Cercopithecus mitis","PapioFAKE","Lemur catta","cow","ostrich","Crocodylus porosus"))assertThat(IdentificationPolicy.catalogCategory(taxon)).isEmpty();
    }
}
