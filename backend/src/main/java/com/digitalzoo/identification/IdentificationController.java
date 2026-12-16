package com.digitalzoo.identification;

import com.digitalzoo.security.CurrentUser;
import java.util.Map;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/identification")
@PreAuthorize("hasAnyRole('VISITOR','ADMIN')")
public class IdentificationController {
    private final IdentificationService service;private final IdentificationCatalog catalog;private final GeneralAnimalReference reference;
    public IdentificationController(IdentificationService service,IdentificationCatalog catalog,GeneralAnimalReference reference){this.service=service;this.catalog=catalog;this.reference=reference;}
    @GetMapping("/status") public ResponseEntity<Map<String,Object>> status(){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.status());}
    @PostMapping(consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<IdentificationService.Result> identify(@RequestPart(value="file",required=false) MultipartFile file,@AuthenticationPrincipal CurrentUser user){
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.identify(user.id(),file));
    }
    @GetMapping("/zoo/{category}") public ResponseEntity<IdentificationCatalog.Result> zoo(@PathVariable String category){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(catalog.lookup(category));}
    @GetMapping("/general/{category}") public ResponseEntity<GeneralAnimalReference.Result> general(@PathVariable String category){return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(reference.get(category));}
}
