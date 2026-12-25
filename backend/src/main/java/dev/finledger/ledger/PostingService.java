package dev.finledger.ledger;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;
import dev.finledger.common.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PostingService {
    private final JdbcTemplate jdbc;
    public PostingService(JdbcTemplate jdbc) { this.jdbc=jdbc; }
    @Transactional(propagation=Propagation.MANDATORY)
    public void lockAccounts(UUID from,UUID to,UUID owner,BigDecimal amount,boolean checkFunds) {
        var rows=jdbc.queryForList("SELECT * FROM accounts WHERE id IN (?,?) ORDER BY id FOR UPDATE",from,to);
        if(rows.size()!=2) throw new ApiException(404,"NOT_FOUND","Account not found.");
        for(var row:rows) {
            if(!"CUSTOMER".equals(row.get("kind")) || !"ACTIVE".equals(row.get("status")) || (owner!=null && !owner.equals(row.get("owner_id"))))
                throw new ApiException(404,"NOT_FOUND","Account not found.");
            if(checkFunds && from.equals(row.get("id")) && ((BigDecimal)row.get("balance")).compareTo(amount)<0)
                throw new ApiException(409,"INSUFFICIENT_FUNDS","The source account has insufficient funds.");
        }
    }
    @Transactional(propagation=Propagation.MANDATORY)
    public void post(UUID transfer,String reference,UUID from,UUID to,BigDecimal amount,boolean reversal,OffsetDateTime now) {
        UUID batch=UUID.randomUUID();
        jdbc.update("INSERT INTO journal_batches(id,reference,type,booked_at,transfer_id) VALUES(?,?,?,?,?)",batch,reference,reversal?"REVERSAL":"TRANSFER",now,transfer);
        jdbc.update("INSERT INTO entries VALUES(?,?,?,?,?,?)",UUID.randomUUID(),batch,from,amount.negate(),"EUR",now);
        jdbc.update("INSERT INTO entries VALUES(?,?,?,?,?,?)",UUID.randomUUID(),batch,to,amount,"EUR",now);
        jdbc.update("UPDATE accounts SET balance=balance-? WHERE id=?",amount,from);
        jdbc.update("UPDATE accounts SET balance=balance+? WHERE id=?",amount,to);
        jdbc.update("UPDATE journal_batches SET closed=true WHERE id=?",batch);
    }
}
