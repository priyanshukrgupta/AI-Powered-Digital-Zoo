package com.digitalzoo.discovery;

import com.digitalzoo.common.ApiException;
import java.util.*;
import org.springframework.core.io.*;
import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;

@RestController
public class ReferenceAssets {
    public record Asset(String filename,String contentType,String altText) { }
    private static final Map<String,Asset> ASSETS=Map.of(
        "lion",new Asset("lion.webp","image/webp","Lion photograph from the supplied reference collection"),
        "elephant",new Asset("elephant.jpg","image/jpeg","Elephant photograph from the supplied reference collection"),
        "parrot",new Asset("parrot.webp","image/webp","Green parrot photograph from the supplied reference collection"));

    public static Map<String,Object> image(String key) {
        var asset=ASSETS.get(key);
        if(asset==null) throw ApiException.notFound("Reference image");
        return Map.of("id","reference-"+key,"url","/api/v1/discovery/reference-media/"+key,"altText",asset.altText());
    }

    @GetMapping("/api/v1/discovery/reference-media/{key}")
    public ResponseEntity<Resource> imageFile(@PathVariable String key) {
        var asset=ASSETS.get(key);
        if(asset==null) throw ApiException.notFound("Reference image");
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(asset.contentType()))
            .header("X-Content-Type-Options","nosniff")
            .cacheControl(CacheControl.maxAge(java.time.Duration.ofDays(7)))
            .body(new ClassPathResource("reference/media/"+asset.filename()));
    }
}
