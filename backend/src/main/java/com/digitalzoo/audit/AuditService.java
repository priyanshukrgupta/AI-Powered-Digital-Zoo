package com.digitalzoo.audit;

import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class AuditService {
    private final JdbcTemplate jdbc;
    public AuditService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    public void record(String actor,String action,String module,String type,String entity) {
        jdbc.update("INSERT INTO activity_logs(id,actor_id,actor_type,action,module,entity_type,entity_id,occurred_at,correlation_id) VALUES(?,?,?,?,?,?,?,UTC_TIMESTAMP(6),?)",
                UUID.randomUUID().toString(),actor,actor==null?"SYSTEM":"USER",action,module,type,entity,UUID.randomUUID().toString());
    }
}
