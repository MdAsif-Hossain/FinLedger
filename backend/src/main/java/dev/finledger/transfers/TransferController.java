package dev.finledger.transfers;

import java.util.*;
import java.math.BigDecimal;
import dev.finledger.identity.Actor;
import dev.finledger.common.ApiException;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class TransferController {
    public record Decision(String decision,String reasonCode,String confirmedAmount) {}
    public record Reversal(String reasonCode) {}
    private final TransferService service;
    private final JdbcTemplate jdbc;
    private final io.micrometer.core.instrument.MeterRegistry meters;
    public TransferController(TransferService service,JdbcTemplate jdbc,io.micrometer.core.instrument.MeterRegistry meters) { this.service=service; this.jdbc=jdbc; this.meters=meters; }
    @PostMapping("/transfers") ResponseEntity<?> transfer(@AuthenticationPrincipal Actor actor,@RequestHeader("Idempotency-Key") UUID key,@RequestBody TransferService.Draft draft) {
        return response(service.submit(actor,key,draft));
    }
    @PostMapping("/transfers/{id}/decisions") ResponseEntity<?> decision(@AuthenticationPrincipal Actor actor,@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Decision decision) {
        var transfer=detail(actor,id);
        if(!transfer.get("amount").equals(decision.confirmedAmount())) throw new ApiException(422,"AMOUNT_CONFIRMATION","Confirm the exact transfer amount.");
        return response(service.decision(actor,key,id,decision.decision(),decision.reasonCode()));
    }
    @PostMapping("/transfers/{id}/reversals") ResponseEntity<?> reversal(@AuthenticationPrincipal Actor actor,@PathVariable UUID id,@RequestHeader("Idempotency-Key") UUID key,@RequestBody Reversal reversal) {
        return response(service.reverse(actor,key,id,reversal.reasonCode()));
    }
    @GetMapping("/transfer-requests/current") ResponseEntity<?> current(@AuthenticationPrincipal Actor actor,@RequestHeader("Idempotency-Key") UUID key) {
        var rows=jdbc.queryForList("SELECT resource_id FROM requests WHERE actor_id=? AND operation='TRANSFER' AND key=?",actor.id(),key);
        if(rows.isEmpty()) throw new ApiException(404,"NOT_FOUND","No committed request is visible. Keep the original key and retry safely.");
        return ResponseEntity.ok().header("Cache-Control","no-store").body(Map.of("id",rows.getFirst().get("resource_id")));
    }
    @GetMapping("/transfers/{id}") Map<String,Object> detail(@AuthenticationPrincipal Actor actor,@PathVariable UUID id) {
        var rows=jdbc.queryForList("SELECT t.* FROM transfers t JOIN accounts a ON a.id=t.sender WHERE t.id=? AND (? OR a.owner_id=?)",id,"ANALYST".equals(actor.role()),actor.id());
        if(rows.isEmpty()) throw new ApiException(404,"NOT_FOUND","Transfer not found.");
        var row=rows.getFirst(); var result=view(row);
        result.put("originalTransferId",row.get("original_transfer_id"));
        result.put("createdAt",((java.sql.Timestamp)row.get("created_at")).toInstant().toString());
        result.put("postedAt",row.get("posted_at")==null?null:((java.sql.Timestamp)row.get("posted_at")).toInstant().toString());
        result.put("reversals",jdbc.queryForList("SELECT id FROM transfers WHERE original_transfer_id=?",id));
        result.put("risk",jdbc.queryForList("SELECT result,score,reason_codes,rule_version FROM risk_assessments WHERE transfer_id=?",id));
        result.put("timeline",jdbc.queryForList("SELECT action,outcome,occurred_at FROM audit_events WHERE target=? ORDER BY occurred_at,id",id));
        return result;
    }
    @GetMapping("/transfers") List<Map<String,Object>> transfers(@AuthenticationPrincipal Actor actor,@RequestParam(defaultValue="20") int limit) {
        limit(limit);
        return jdbc.query("SELECT t.* FROM transfers t JOIN accounts a ON a.id=t.sender WHERE (? OR a.owner_id=?) ORDER BY t.created_at DESC,t.id DESC LIMIT ?",(rs,n)->view(Map.of("id",rs.getObject("id"),"public_reference",rs.getString("public_reference"),"status",rs.getString("status"),"amount",rs.getBigDecimal("amount"))),"ANALYST".equals(actor.role()),actor.id(),limit);
    }
    @GetMapping("/operations/reviews") List<Map<String,Object>> reviews(@RequestParam(defaultValue="20") int limit) {
        limit(limit);
        return jdbc.query("SELECT t.*,r.reason_codes FROM transfers t JOIN risk_assessments r ON r.transfer_id=t.id WHERE t.status='PENDING_REVIEW' ORDER BY t.created_at,t.id LIMIT ?",(rs,n)->{
            var result=view(Map.of("id",rs.getObject("id"),"public_reference",rs.getString("public_reference"),"status",rs.getString("status"),"amount",rs.getBigDecimal("amount")));
            result.put("reasonCodes",rs.getString("reason_codes")); return result;
        },limit);
    }
    private Map<String,Object> view(Map<String,Object> row) {
        Map<String,Object> result=new LinkedHashMap<>(); result.put("id",row.get("id")); result.put("reference",row.get("public_reference"));
        result.put("status",row.get("status")); result.put("amount",((BigDecimal)row.get("amount")).toPlainString()); result.put("currency","EUR"); return result;
    }
    private void limit(int limit) { if(limit<1 || limit>100) throw new ApiException(400,"INVALID_PAGE","Page size must be between 1 and 100."); }
    private ResponseEntity<?> response(TransferService.Outcome outcome) {
        meters.counter("finledger.command.outcomes","status",outcome.receipt().status()).increment();
        if(outcome.replay()) meters.counter("finledger.command.replays").increment();
        return ResponseEntity.status(outcome.status()).header("Location","/api/v1/transfers/"+outcome.receipt().id()).header("Idempotent-Replayed",Boolean.toString(outcome.replay())).header("Cache-Control","no-store").body(outcome.receipt());
    }
}
