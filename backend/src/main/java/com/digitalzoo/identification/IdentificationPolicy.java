package com.digitalzoo.identification;

import java.awt.image.BufferedImage;
import java.util.*;
import com.digitalzoo.identification.IdentificationCategories.Category;

/** Scores are internal ranking evidence, never probabilities exposed to visitors. */
final class IdentificationPolicy {
    static final List<Category> CATEGORIES=IdentificationCategories.ENABLED;
    record Decision(String outcome,Category category) { }
    static Category category(int index){return CATEGORIES.stream().filter(c->c.indexes().contains(index)).findFirst().orElse(null);}
    static String catalogCategory(String scientificName){
        return IdentificationCategories.catalogCategory(scientificName);
    }
    static Decision decide(float[][] views){
        Category accepted=null;
        int view=0;
        for(float[] logits:views){
            int best=0;double max=-Double.MAX_VALUE;
            for(int i=0;i<logits.length;i++)if(logits[i]>max){max=logits[i];best=i;}
            Category candidate=category(best);
            if(candidate==null)return new Decision("UNSUPPORTED",null);
            if(accepted!=null&&!accepted.equals(candidate))return new Decision("UNCERTAIN",null);
            double sum=0,inside=0,outside=0;
            for(int i=0;i<logits.length;i++){
                double score=Math.exp(logits[i]-max);sum+=score;
                if(candidate.indexes().contains(i))inside+=score;else outside=Math.max(outside,score);
            }
            // Category thresholds are frozen from calibration; all 1000 outputs remain competitors.
            if(inside/sum<(view==0?candidate.mainMass():candidate.corroborationMass()) ||
                    (inside-outside)/sum<(view==0?candidate.mainMargin():candidate.corroborationMargin()))return new Decision("UNCERTAIN",null);
            accepted=candidate;
            view++;
        }
        return accepted==null?new Decision("UNCERTAIN",null):new Decision("IDENTIFIED",accepted);
    }
    static boolean clearEnough(BufferedImage image){
        double sum=0,squares=0,edge=0;int count=0;
        int step=Math.max(1,Math.max(image.getWidth(),image.getHeight())/224);
        for(int y=step;y<image.getHeight()-step;y+=step)for(int x=step;x<image.getWidth()-step;x+=step){
            double v=luminance(image.getRGB(x,y));sum+=v;squares+=v*v;count++;
            edge+=Math.abs(4*v-luminance(image.getRGB(x-step,y))-luminance(image.getRGB(x+step,y))
                    -luminance(image.getRGB(x,y-step))-luminance(image.getRGB(x,y+step)));
        }
        return count>0 && squares/count-Math.pow(sum/count,2)>=100 && edge/count>=4;
    }
    private static double luminance(int pixel){return .299*((pixel>>16)&255)+.587*((pixel>>8)&255)+.114*(pixel&255);}
}
