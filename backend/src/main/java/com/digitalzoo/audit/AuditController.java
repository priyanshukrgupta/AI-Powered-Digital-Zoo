package com.digitalzoo.audit;

import com.digitalzoo.common.ApiException;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController @RequestMapping("/api/v1/audit-logs")
@PreAuthorize("hasRole('ADMIN') and hasAuthority('audit.read')")
public class AuditController {
    private final JdbcTemplate jdbc;
    public AuditController(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @GetMapping public Map<String,Object> list(@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size,@RequestParam(defaultValue="") String module) {
        if(page<0||size<1||size>100||module.length()>48) throw new ApiException(400,"INVALID_PAGE","Invalid page or module filter");
        var items=jdbc.query("SELECT a.id,a.actor_id AS actorId,u.display_name AS actorName,a.action,a.module,a.entity_type AS entityType,a.entity_id AS entityId,a.occurred_at AS occurredAt FROM activity_logs a LEFT JOIN users u ON u.id=a.actor_id WHERE (?='' OR a.module=?) ORDER BY a.occurred_at DESC,a.id LIMIT ? OFFSET ?",com.digitalzoo.common.SqlPage.row(),module,module,size,(long)page*size);
        return Map.of("items",items,"page",page,"size",size,"totalElements",jdbc.queryForObject("SELECT COUNT(*) FROM activity_logs WHERE (?='' OR module=?)",Long.class,module,module));
    }
}
