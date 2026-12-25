package dev.finledger.reconciliation;

import java.math.BigDecimal;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.OffsetDateTime;
import java.time.Duration;
import java.util.*;
import dev.finledger.common.ApiException;
import dev.finledger.identity.Actor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReconciliationService {
    private record External(BigDecimal amount,OffsetDateTime bookedAt) {}
    private final JdbcTemplate jdbc;
    public ReconciliationService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @Transactional(isolation=Isolation.REPEATABLE_READ)
    public UUID reconcile(Actor actor,byte[] bytes,OffsetDateTime start,OffsetDateTime end) {
        if(bytes.length>1048576) throw new ApiException(413,"FILE_TOO_LARGE","Maximum statement size is 1 MiB.");
        if(!start.isBefore(end) || Duration.between(start,end).toDays()>31) throw new ApiException(400,"INVALID_SCOPE","Choose a nonempty booking window of at most 31 days.");
        String text,digest;
        try {
            text=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString();
            digest=HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch(Exception ex) { throw new ApiException(400,"INVALID_CSV","Use a UTF-8 CSV file."); }
        String[] lines=text.replace("\r\n","\n").split("\n");
        if(lines.length<2 || lines.length>5001 || !lines[0].equals("reference,currency,amount,booked_at")) throw new ApiException(400,"INVALID_CSV","Expected reference,currency,amount,booked_at and 1 to 5000 data rows.");
        Map<String,List<External>> external=new TreeMap<>();
        for(int i=1;i<lines.length;i++) {
            String[] fields=lines[i].split(",",-1);
            try {
                if(fields.length!=4 || !fields[0].matches("[A-Za-z0-9][A-Za-z0-9-]{1,79}") || !fields[1].equals("EUR") || !fields[2].matches("(?:0|[1-9][0-9]{0,4})\\.[0-9]{2}")) throw new IllegalArgumentException();
                BigDecimal amount=new BigDecimal(fields[2]); OffsetDateTime booked=OffsetDateTime.parse(fields[3]);
                if(amount.signum()<=0 || amount.compareTo(new BigDecimal("10000.00"))>0 || booked.isBefore(start) || !booked.isBefore(end)) throw new IllegalArgumentException();
                external.computeIfAbsent(fields[0],ignored->new ArrayList<>()).add(new External(amount,booked));
            } catch(Exception ex) { throw new ApiException(400,"INVALID_CSV","Invalid statement row "+(i+1)+". Use canonical EUR amounts and timestamps inside the booking window."); }
        }
        var prior=jdbc.queryForList("SELECT id FROM reconciliation_runs WHERE scope_start=? AND scope_end=? AND digest=?",start,end,digest);
        if(!prior.isEmpty()) return (UUID)prior.getFirst().get("id");
        Map<String,Map<String,Object>> internal=new TreeMap<>();
        jdbc.queryForList("SELECT t.id,t.public_reference,t.amount FROM transfers t JOIN journal_batches b ON b.transfer_id=t.id WHERE b.booked_at>=? AND b.booked_at<? AND t.status='POSTED'",start,end)
            .forEach(row->internal.put((String)row.get("public_reference"),row));
        Set<String> references=new TreeSet<>(internal.keySet()); references.addAll(external.keySet());
        List<Map<String,Object>> exceptions=new ArrayList<>(); int matches=0;
        for(String ref:references) {
            var inside=internal.get(ref); var outside=external.get(ref);
            BigDecimal expected=inside==null?null:(BigDecimal)inside.get("amount");
            BigDecimal received=outside==null?null:outside.getFirst().amount();
            String category=outside!=null && outside.size()>1?"DUPLICATE_EXTERNAL":inside==null?"UNKNOWN_EXTERNAL":outside==null?"MISSING_EXTERNAL":expected.compareTo(received)!=0?"AMOUNT_MISMATCH":null;
            if(category==null) { matches++; continue; }
            Map<String,Object> exception=new HashMap<>(); exception.put("reference",ref); exception.put("category",category); exception.put("expected",expected); exception.put("received",received); exception.put("transfer",inside==null?null:inside.get("id")); exceptions.add(exception);
        }
        UUID id=UUID.randomUUID();
        jdbc.update("INSERT INTO reconciliation_runs VALUES(?,?,?,?,?,?,?,?,?)",id,start,end,digest,actor.id(),OffsetDateTime.now(java.time.ZoneOffset.UTC),references.size(),matches,exceptions.size());
        for(var exception:exceptions) jdbc.update("INSERT INTO reconciliation_exceptions VALUES(?,?,?,?,?,?,?)",UUID.randomUUID(),id,exception.get("reference"),exception.get("category"),exception.get("expected"),exception.get("received"),exception.get("transfer"));
        return id;
    }
}
