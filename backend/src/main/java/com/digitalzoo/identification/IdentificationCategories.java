package com.digitalzoo.identification;

import java.util.*;

/** Reviewed enabled coverage: model labels, public taxonomy and reference identity share one registry. */
final class IdentificationCategories {
    record Category(String code,String label,Set<Integer> indexes,List<String> taxa,String article,String entity,long pageId,
                    double mainMass,double mainMargin,double corroborationMass,double corroborationMargin) {
        Category(String code,String label,Set<Integer> indexes,List<String> taxa,String article,String entity,long pageId){
            this(code,label,indexes,taxa,article,entity,pageId,.60,.40,.25,.10);
        }
    }
    static final List<Category> ENABLED=List.of(
            new Category("lion","Lion",Set.of(291),List.of("panthera leo"),"Lion","Q140",36896),
            new Category("tiger","Tiger",Set.of(292),List.of("panthera tigris"),"Tiger","Q19939",30075),
            new Category("elephant","Elephant",Set.of(101,385,386),List.of("loxodonta africana","elephas maximus"),"Elephant","Q7378",9279),
            new Category("macaw","Macaw",Set.of(88),List.of("ara macao","ara chloropterus","ara ararauna","ara militaris","ara ambiguus","anodorhynchus hyacinthinus"),"Macaw","Q219035",62263),
            new Category("cattle","Cattle",Set.of(345),List.of("bos taurus","bos indicus","bos primigenius taurus","bos primigenius indicus"),"Cattle","Q830",26051975,.20,.03,.30,.10),
            new Category("zebra","Zebra",Set.of(340),List.of("equus quagga","equus zebra","equus grevyi"),"Zebra","Q32789",34460),
            new Category("bear","Bear",Set.of(294,295,296,297),List.of("ursus arctos","ursus americanus","ursus maritimus","melursus ursinus"),"Bear","Q11788",4400),
            new Category("crocodilian","Crocodilian",Set.of(49,50),List.of("crocodylus niloticus","alligator mississippiensis"),"Crocodylia","Q25363",196020),
            new Category("ostrich","Ostrich",Set.of(9),List.of("struthio camelus","struthio molybdophanes"),"Ostrich","Q2576337",985834));
    private IdentificationCategories() { }
    static String catalogCategory(String scientificName){
        String name=scientificName==null?"":scientificName.strip().toLowerCase(Locale.ROOT).replaceAll("\\s+"," ");
        return ENABLED.stream().filter(category->category.taxa().stream().anyMatch(taxon->name.equals(taxon)||name.startsWith(taxon+" ")))
                .map(Category::code).findFirst().orElse("");
    }
}
