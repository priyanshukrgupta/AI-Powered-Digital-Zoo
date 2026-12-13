package com.digitalzoo.report;
import com.digitalzoo.security.CurrentUser;
import com.digitalzoo.audit.AuditService;
import java.time.LocalDate;
import java.util.*;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.*;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/reports") @PreAuthorize("hasAuthority('reports.read') and (hasRole('ADMIN') or hasRole('STAFF'))")
public class ReportController {
 private final ReportService service;private final AuditService audit;
 public ReportController(ReportService service,AuditService audit){this.service=service;this.audit=audit;}
 @GetMapping("/types")public List<Map<String,Object>> types(@AuthenticationPrincipal CurrentUser actor){return service.types(actor);}
 @GetMapping("/{type}")public Map<String,Object> page(@PathVariable String type,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE) LocalDate from,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE)LocalDate to,@RequestParam(defaultValue="0")int page,@RequestParam(defaultValue="20")int size,@AuthenticationPrincipal CurrentUser actor){return service.page(type,from,to,page,size,actor);}
 @GetMapping(value="/{type}/export",produces="text/csv")public ResponseEntity<String> csv(@PathVariable String type,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE)LocalDate from,@RequestParam @DateTimeFormat(iso=DateTimeFormat.ISO.DATE)LocalDate to,@AuthenticationPrincipal CurrentUser actor){String csv=service.csv(type,from,to,actor);audit.record(actor.id(),"REPORT_EXPORTED","REPORT","REPORT",null);return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8")).cacheControl(CacheControl.noStore()).header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=report-"+type+"-"+from+"-"+to+".csv").body(csv);}
}
