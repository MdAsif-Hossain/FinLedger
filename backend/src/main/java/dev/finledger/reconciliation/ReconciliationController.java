package dev.finledger.reconciliation;

import java.io.IOException;
import java.time.OffsetDateTime;
import java.util.*;
import dev.finledger.identity.Actor;
import dev.finledger.common.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/operations/reconciliations")
public class ReconciliationController {
    private final ReconciliationService service;
    private final JdbcTemplate jdbc;
    public ReconciliationController(ReconciliationService service,JdbcTemplate jdbc) { this.service=service; this.jdbc=jdbc; }
    @PostMapping Map<String,Object> upload(@AuthenticationPrincipal Actor actor,@RequestParam MultipartFile file,@RequestParam OffsetDateTime start,@RequestParam OffsetDateTime end) throws IOException {
        if(file.getSize()>1048576) throw new ApiException(413,"FILE_TOO_LARGE","Maximum statement size is 1 MiB.");
        return Map.of("id",service.reconcile(actor,file.getBytes(),start,end));
    }
    @GetMapping("/{id}") Map<String,Object> report(@PathVariable UUID id) {
        var rows=jdbc.queryForList("SELECT * FROM reconciliation_runs WHERE id=?",id);
        if(rows.isEmpty()) throw new ApiException(404,"NOT_FOUND","Report not found.");
        Map<String,Object> result=new LinkedHashMap<>(rows.getFirst());
        result.put("exceptions",jdbc.query("SELECT * FROM reconciliation_exceptions WHERE run_id=? ORDER BY reference",(rs,n)->{
            Map<String,Object> row=new LinkedHashMap<>(); row.put("reference",rs.getString("reference")); row.put("category",rs.getString("category"));
            row.put("expectedAmount",rs.getBigDecimal("expected_amount")==null?null:rs.getBigDecimal("expected_amount").toPlainString());
            row.put("receivedAmount",rs.getBigDecimal("received_amount")==null?null:rs.getBigDecimal("received_amount").toPlainString()); row.put("transferId",rs.getObject("transfer_id")); return row;
        },id));
        return result;
    }
}
