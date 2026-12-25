package dev.finledger.audit;

import java.util.*;
import dev.finledger.common.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/operations")
public class AuditController {
    private final JdbcTemplate jdbc;
    public AuditController(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @GetMapping("/audit")
    List<Map<String,Object>> audit(@RequestParam(defaultValue="") String reference,@RequestParam(required=false) UUID traceId,@RequestParam(defaultValue="20") int limit,@RequestParam(defaultValue="0") int offset) {
        if(limit<1 || limit>100 || offset<0 || offset>10000 || reference.length()>80) throw new ApiException(400,"INVALID_FILTER","Invalid audit filter.");
        return jdbc.queryForList("SELECT a.id,u.login AS actor,a.action,a.target,a.outcome,a.trace_id,a.occurred_at,t.public_reference AS reference FROM audit_events a LEFT JOIN users u ON u.id=a.actor_id LEFT JOIN transfers t ON t.id=a.target WHERE (?='' OR t.public_reference=?) AND (CAST(? AS uuid) IS NULL OR a.trace_id=?) ORDER BY a.occurred_at DESC,a.id DESC LIMIT ? OFFSET ?",reference,reference,traceId,traceId,limit,offset);
    }
    @GetMapping("/metrics")
    Map<String,Object> metrics() {
        return Map.of("reviewBacklog",jdbc.queryForObject("SELECT count(*) FROM transfers WHERE status='PENDING_REVIEW'",Integer.class),
            "riskUnavailable",jdbc.queryForObject("SELECT count(*) FROM risk_assessments WHERE result='UNAVAILABLE'",Integer.class),
            "reconciliationExceptions",jdbc.queryForObject("SELECT count(*) FROM reconciliation_exceptions",Integer.class));
    }
}
