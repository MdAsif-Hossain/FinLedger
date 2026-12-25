package dev.finledger.transfers;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.finledger.common.ApiException;
import dev.finledger.identity.Actor;
import dev.finledger.ledger.PostingService;
import dev.finledger.risk.RiskClient;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class TransferService {
    public record Draft(UUID fromAccountId,UUID toAccountId,String amount,String currency) {}
    public record Receipt(UUID id,String reference,String status,String amount,String currency) {}
    public record Outcome(int status,Receipt receipt,boolean replay) {}
    private final JdbcTemplate jdbc;
    private final PostingService ledger;
    private final RiskClient risk;
    private final ObjectMapper json;
    private final TransactionTemplate tx;
    public TransferService(JdbcTemplate jdbc,PostingService ledger,RiskClient risk,ObjectMapper json,PlatformTransactionManager manager) {
        this.jdbc=jdbc; this.ledger=ledger; this.risk=risk; this.json=json;
        tx=new TransactionTemplate(manager); tx.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED); tx.setTimeout(10);
    }
    public Outcome submit(Actor actor,UUID key,Draft draft) {
        BigDecimal amount=validate(draft);
        if(!"CUSTOMER".equals(actor.role())) throw new ApiException(403,"FORBIDDEN","Customer access is required.");
        if(jdbc.queryForObject("SELECT count(*) FROM accounts WHERE id IN (?,?) AND owner_id=? AND kind='CUSTOMER' AND status='ACTIVE'",Integer.class,draft.fromAccountId(),draft.toAccountId(),actor.id())!=2)
            throw new ApiException(404,"NOT_FOUND","Account not found.");
        String hash=hash(draft.fromAccountId()+"|"+draft.toAccountId()+"|"+amount.toPlainString()+"|EUR");
        Outcome previous=existing(actor.id(),"TRANSFER",key,hash);
        if(previous!=null) return previous;
        int count=jdbc.queryForObject("SELECT count(*) FROM transfers WHERE sender=? AND created_at>=?",Integer.class,draft.fromAccountId(),OffsetDateTime.now(ZoneOffset.UTC).minusMinutes(10));
        var assessment=risk.score(amount,count);
        return tx.execute(status -> {
            jdbc.execute("SET LOCAL lock_timeout='3s'");
            Outcome replay=reserve(actor.id(),"TRANSFER",key,hash);
            if(replay!=null) return replay;
            ledger.lockAccounts(draft.fromAccountId(),draft.toAccountId(),actor.id(),amount,!assessment.held());
            UUID id=UUID.randomUUID(); String reference="FL-"+id; OffsetDateTime now=OffsetDateTime.now(ZoneOffset.UTC);
            String state=assessment.held()?"PENDING_REVIEW":"POSTED";
            jdbc.update("INSERT INTO transfers(id,public_reference,sender,recipient,amount,currency,status,created_by,created_at,posted_at) VALUES(?,?,?,?,?,'EUR',?,?,?,?)",
                id,reference,draft.fromAccountId(),draft.toAccountId(),amount,state,actor.id(),now,assessment.held()?null:now);
            jdbc.update("INSERT INTO risk_assessments VALUES(?,?,?,?,?,?)",id,assessment.result(),assessment.score(),String.join(",",assessment.reasonCodes()),assessment.ruleVersion(),now);
            if(!assessment.held()) ledger.post(id,reference,draft.fromAccountId(),draft.toAccountId(),amount,false,now);
            audit(actor.id(),"TRANSFER",id,state,now);
            return finish(actor.id(),"TRANSFER",key,new Receipt(id,reference,state,amount.toPlainString(),"EUR"),assessment.held()?202:201);
        });
    }
    public Outcome decision(Actor actor,UUID key,UUID id,String decision,String reason) {
        analyst(actor); reason(reason);
        if(!Set.of("APPROVE","REJECT").contains(decision==null?"":decision)) throw new ApiException(400,"INVALID_DECISION","Choose APPROVE or REJECT.");
        String hash=hash(id+"|"+decision+"|"+reason);
        return tx.execute(status -> {
            jdbc.execute("SET LOCAL lock_timeout='3s'");
            Outcome replay=reserve(actor.id(),"DECISION",key,hash); if(replay!=null) return replay;
            var row=locked(id);
            if(!"PENDING_REVIEW".equals(row.get("status"))) throw new ApiException(409,"ALREADY_DECIDED","This transfer already has a terminal outcome.");
            UUID from=(UUID)row.get("sender"),to=(UUID)row.get("recipient"); BigDecimal amount=(BigDecimal)row.get("amount");
            boolean approve="APPROVE".equals(decision); OffsetDateTime now=OffsetDateTime.now(ZoneOffset.UTC);
            if(approve) ledger.lockAccounts(from,to,(UUID)row.get("created_by"),amount,true);
            String state=approve?"POSTED":"REJECTED";
            jdbc.update("UPDATE transfers SET status=?,posted_at=? WHERE id=?",state,approve?now:null,id);
            if(approve) ledger.post(id,(String)row.get("public_reference"),from,to,amount,false,now);
            jdbc.update("INSERT INTO decisions VALUES(?,?,?,?,?)",id,actor.id(),decision,reason,now);
            audit(actor.id(),decision,id,state,now);
            return finish(actor.id(),"DECISION",key,new Receipt(id,(String)row.get("public_reference"),state,amount.toPlainString(),"EUR"),200);
        });
    }
    public Outcome reverse(Actor actor,UUID key,UUID original,String reason) {
        analyst(actor); reason(reason); String hash=hash(original+"|"+reason);
        return tx.execute(status -> {
            jdbc.execute("SET LOCAL lock_timeout='3s'");
            Outcome replay=reserve(actor.id(),"REVERSAL",key,hash); if(replay!=null) return replay;
            var row=locked(original);
            if(!"POSTED".equals(row.get("status")) || row.get("original_transfer_id")!=null) throw new ApiException(409,"NOT_REVERSIBLE","Only an original posted transfer can be reversed.");
            if(jdbc.queryForObject("SELECT count(*) FROM transfers WHERE original_transfer_id=?",Integer.class,original)>0) throw new ApiException(409,"ALREADY_REVERSED","This transfer already has a reversal.");
            UUID from=(UUID)row.get("recipient"),to=(UUID)row.get("sender"); BigDecimal amount=(BigDecimal)row.get("amount");
            ledger.lockAccounts(from,to,(UUID)row.get("created_by"),amount,true);
            UUID id=UUID.randomUUID(); String reference="FL-"+id; OffsetDateTime now=OffsetDateTime.now(ZoneOffset.UTC);
            jdbc.update("INSERT INTO transfers(id,public_reference,sender,recipient,amount,currency,status,created_by,created_at,posted_at,original_transfer_id) VALUES(?,?,?,?,?,'EUR','POSTED',?,?,?,?)",
                id,reference,from,to,amount,actor.id(),now,now,original);
            ledger.post(id,reference,from,to,amount,true,now); audit(actor.id(),"REVERSAL_"+reason,id,"POSTED",now);
            return finish(actor.id(),"REVERSAL",key,new Receipt(id,reference,"POSTED",amount.toPlainString(),"EUR"),201);
        });
    }
    private Map<String,Object> locked(UUID id) {
        var rows=jdbc.queryForList("SELECT * FROM transfers WHERE id=? FOR UPDATE",id);
        if(rows.isEmpty()) throw new ApiException(404,"NOT_FOUND","Transfer not found."); return rows.getFirst();
    }
    private Outcome reserve(UUID actor,String operation,UUID key,String hash) {
        int inserted=jdbc.update("INSERT INTO requests(actor_id,operation,key,canonical_request_hash) VALUES(?,?,?,?) ON CONFLICT DO NOTHING",actor,operation,key,hash);
        return inserted==1?null:existing(actor,operation,key,hash);
    }
    private Outcome existing(UUID actor,String operation,UUID key,String hash) {
        var rows=jdbc.queryForList("SELECT canonical_request_hash,original_status,response_snapshot FROM requests WHERE actor_id=? AND operation=? AND key=?",actor,operation,key);
        if(rows.isEmpty()) return null;
        var row=rows.getFirst();
        if(!hash.equals(row.get("canonical_request_hash"))) throw new ApiException(409,"KEY_REUSED","This key belongs to a different request.");
        try { return new Outcome((Integer)row.get("original_status"),json.readValue((String)row.get("response_snapshot"),Receipt.class),true); }
        catch(Exception ex) { throw new IllegalStateException("Stored command outcome invalid",ex); }
    }
    private Outcome finish(UUID actor,String operation,UUID key,Receipt receipt,int status) {
        try {
            jdbc.update("UPDATE requests SET resource_id=?,original_status=?,response_snapshot=? WHERE actor_id=? AND operation=? AND key=?",receipt.id(),status,json.writeValueAsString(receipt),actor,operation,key);
            return new Outcome(status,receipt,false);
        } catch(com.fasterxml.jackson.core.JsonProcessingException ex) { throw new IllegalStateException(ex); }
    }
    private void audit(UUID actor,String action,UUID target,String outcome,OffsetDateTime now) {
        String trace=org.slf4j.MDC.get("traceId");
        jdbc.update("INSERT INTO audit_events VALUES(?,?,?,?,?,?,?)",UUID.randomUUID(),actor,action,target,outcome,trace==null?UUID.randomUUID():UUID.fromString(trace),now);
    }
    static BigDecimal validate(Draft draft) {
        if(draft==null || draft.fromAccountId()==null || draft.toAccountId()==null || draft.amount()==null || !draft.amount().matches("(?:0|[1-9][0-9]{0,4})\\.[0-9]{2}"))
            throw new ApiException(400,"INVALID_AMOUNT","Use a decimal string with exactly two fractional digits.");
        var amount=new BigDecimal(draft.amount());
        if(!"EUR".equals(draft.currency()) || draft.fromAccountId().equals(draft.toAccountId()) || amount.signum()<=0 || amount.compareTo(new BigDecimal("10000.00"))>0)
            throw new ApiException(422,"INVALID_TRANSFER","Choose different accounts and an EUR amount between 0.01 and 10000.00.");
        return amount;
    }
    private void reason(String reason) { if(reason==null || !Set.of("CUSTOMER_REQUEST","DUPLICATE","REVIEW_ACCEPTED","REVIEW_DECLINED","OPERATOR_ERROR").contains(reason)) throw new ApiException(400,"INVALID_REASON","Select an allowed reason code."); }
    private void analyst(Actor actor) { if(!"ANALYST".equals(actor.role())) throw new ApiException(403,"FORBIDDEN","Analyst access is required."); }
    private String hash(String value) {
        try { return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8))); }
        catch(java.security.NoSuchAlgorithmException ex) { throw new IllegalStateException(ex); }
    }
}
