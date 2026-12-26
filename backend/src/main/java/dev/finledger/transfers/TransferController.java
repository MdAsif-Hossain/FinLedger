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
        result.put("timeline",jdbc.queryForList("SELECT e.action,e.outcome,e.occurred_at,coalesce(u.login,'System') AS actor FROM audit_events e LEFT JOIN users u ON u.id=e.actor_id WHERE e.target=? ORDER BY e.occurred_at,e.id",id));
        result.put("entries",jdbc.query("SELECT a.alias,e.signed_amount,e.currency FROM entries e JOIN journal_batches b ON b.id=e.batch_id JOIN accounts a ON a.id=e.account_id WHERE b.transfer_id=? ORDER BY e.signed_amount,e.id",(rs,n)->Map.of("accountAlias",rs.getString("alias"),"amount",rs.getBigDecimal("signed_amount").toPlainString(),"currency",rs.getString("currency")),id));
        return result;
    }
    @GetMapping("/transfers") List<Map<String,Object>> transfers(@AuthenticationPrincipal Actor actor,@RequestParam(defaultValue="20") int limit,
            @RequestParam(defaultValue="") String status,@RequestParam(required=false) String from,@RequestParam(required=false) String to,
            @RequestParam(required=false) String cursor) {
        limit(limit);
        if(!Set.of("","POSTED","PENDING_REVIEW","REJECTED").contains(status)) throw new ApiException(400,"INVALID_STATUS","Choose a valid transfer status.");
        java.time.OffsetDateTime start=java.time.OffsetDateTime.parse("0001-01-01T00:00:00Z"),end=java.time.OffsetDateTime.parse("9999-12-31T00:00:00Z"),before=end;
        UUID beforeId=UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
        try {
            if(from!=null) start=java.time.LocalDate.parse(from).atStartOfDay().atOffset(java.time.ZoneOffset.UTC);
            if(to!=null) end=java.time.LocalDate.parse(to).plusDays(1).atStartOfDay().atOffset(java.time.ZoneOffset.UTC);
            if(!start.isBefore(end) || start.getYear()<1 || end.getYear()>9999) throw new IllegalArgumentException();
        } catch(java.time.DateTimeException | IllegalArgumentException ex) { throw new ApiException(400,"INVALID_DATE_RANGE","Use valid UTC dates with the start on or before the end."); }
        if(cursor!=null) try { String[] parts=cursor.split("~"); if(parts.length!=2) throw new IllegalArgumentException(); before=java.time.OffsetDateTime.parse(parts[0]); beforeId=UUID.fromString(parts[1]); }
        catch(java.time.DateTimeException | IllegalArgumentException ex) { throw new ApiException(400,"INVALID_CURSOR","Invalid transfer cursor."); }
        return jdbc.query("SELECT t.* FROM transfers t JOIN accounts a ON a.id=t.sender WHERE (? OR a.owner_id=?) AND (?='' OR t.status=?) AND t.created_at>=? AND t.created_at<? AND (t.created_at,t.id)<(?,?) ORDER BY t.created_at DESC,t.id DESC LIMIT ?",(rs,n)->{
            var item=view(Map.of("id",rs.getObject("id"),"public_reference",rs.getString("public_reference"),"status",rs.getString("status"),"amount",rs.getBigDecimal("amount")));
            item.put("createdAt",rs.getObject("created_at",java.time.OffsetDateTime.class).toString()); return item;
        },"ANALYST".equals(actor.role()),actor.id(),status,status,start,end,before,beforeId,limit);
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
