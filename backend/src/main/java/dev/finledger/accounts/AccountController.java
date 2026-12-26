package dev.finledger.accounts;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import dev.finledger.common.ApiException;
import dev.finledger.identity.Actor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {
    private final JdbcTemplate jdbc;
    public AccountController(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @GetMapping
    List<Map<String,Object>> accounts(@AuthenticationPrincipal Actor actor) {
        return jdbc.query("SELECT id,alias,balance,currency FROM accounts WHERE owner_id=? AND kind='CUSTOMER' ORDER BY id",
            (rs,n) -> Map.of("id",rs.getObject("id"),"alias",rs.getString("alias"),"balance",rs.getBigDecimal("balance").toPlainString(),"currency",rs.getString("currency")),actor.id());
    }
    @GetMapping("/{id}/entries")
    Map<String,Object> entries(@AuthenticationPrincipal Actor actor,@PathVariable UUID id,
            @RequestParam(defaultValue="20") int limit, @RequestParam(required=false) String cursor,
            @RequestParam(required=false) String from, @RequestParam(required=false) String to) {
        if (limit<1 || limit>100) throw new ApiException(400,"INVALID_PAGE","Page size must be between 1 and 100.");
        if (jdbc.queryForObject("SELECT count(*) FROM accounts WHERE id=? AND owner_id=? AND kind='CUSTOMER'",Integer.class,id,actor.id())!=1)
            throw new ApiException(404,"NOT_FOUND","Account not found.");
        OffsetDateTime time=OffsetDateTime.parse("9999-12-31T00:00:00Z");
        UUID entryId=UUID.fromString("ffffffff-ffff-ffff-ffff-ffffffffffff");
        if (cursor!=null) {
            try { String[] parts=cursor.split("~"); if(parts.length!=2) throw new IllegalArgumentException(); time=OffsetDateTime.parse(parts[0]); entryId=UUID.fromString(parts[1]); }
            catch (IllegalArgumentException | java.time.format.DateTimeParseException ex) { throw new ApiException(400,"INVALID_CURSOR","Invalid activity cursor."); }
        }
        OffsetDateTime start=OffsetDateTime.parse("0001-01-01T00:00:00Z"), end=OffsetDateTime.parse("9999-12-31T00:00:00Z");
        try {
            if(from!=null) start=java.time.LocalDate.parse(from).atStartOfDay().atOffset(java.time.ZoneOffset.UTC);
            if(to!=null) end=java.time.LocalDate.parse(to).plusDays(1).atStartOfDay().atOffset(java.time.ZoneOffset.UTC);
            if(!start.isBefore(end) || start.getYear()<1 || end.getYear()>9999) throw new IllegalArgumentException();
        } catch(java.time.DateTimeException | IllegalArgumentException ex) { throw new ApiException(400,"INVALID_DATE_RANGE","Use valid UTC dates with the start on or before the end."); }
        List<Map<String,Object>> rows=jdbc.query("SELECT e.*,b.reference,b.transfer_id FROM entries e JOIN journal_batches b ON b.id=e.batch_id WHERE e.account_id=? AND (e.created_at,e.id)<(?,?) AND e.created_at>=? AND e.created_at<? ORDER BY e.created_at DESC,e.id DESC LIMIT ?",
            (rs,n)-> { Map<String,Object> row=new java.util.LinkedHashMap<>(); row.put("id",rs.getObject("id")); row.put("reference",rs.getString("reference")); row.put("amount",rs.getBigDecimal("signed_amount").toPlainString()); row.put("createdAt",rs.getObject("created_at",OffsetDateTime.class).toString()); row.put("transferId",rs.getObject("transfer_id")); return row; },id,time,entryId,start,end,limit+1);
        boolean more=rows.size()>limit;
        var page=rows.subList(0,Math.min(rows.size(),limit));
        String next=more ? page.getLast().get("createdAt")+"~"+page.getLast().get("id") : "";
        return Map.of("items",page,"nextCursor",next);
    }
}
