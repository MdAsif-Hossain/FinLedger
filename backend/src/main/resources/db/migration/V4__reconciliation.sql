CREATE TABLE reconciliation_runs (
 id uuid PRIMARY KEY, scope_start timestamptz NOT NULL, scope_end timestamptz NOT NULL,
 digest text NOT NULL, actor_id uuid NOT NULL REFERENCES users(id), created_at timestamptz NOT NULL,
 reference_count integer NOT NULL, matched_count integer NOT NULL, exception_count integer NOT NULL,
 UNIQUE(scope_start,scope_end,digest), CHECK(scope_start<scope_end)
);
CREATE TABLE reconciliation_exceptions (
 id uuid PRIMARY KEY, run_id uuid NOT NULL REFERENCES reconciliation_runs(id), reference text NOT NULL,
 category text NOT NULL, expected_amount numeric(19,2), received_amount numeric(19,2), transfer_id uuid REFERENCES transfers(id),
 UNIQUE(run_id,reference)
);
GRANT SELECT,INSERT ON reconciliation_runs,reconciliation_exceptions TO finledger_app;
CREATE TRIGGER runs_immutable BEFORE UPDATE OR DELETE ON reconciliation_runs FOR EACH ROW EXECUTE FUNCTION immutable_record();
CREATE TRIGGER exceptions_immutable BEFORE UPDATE OR DELETE ON reconciliation_exceptions FOR EACH ROW EXECUTE FUNCTION immutable_record();

-- Independent reconciliation history; these closed accounts are not walkthrough accounts.
INSERT INTO users VALUES('00000000-0000-4000-8000-000000000099','statement-fixture','!DISABLED','CUSTOMER',false);
INSERT INTO accounts(id,owner_id,alias,kind,currency,balance,status) VALUES
 ('10000000-0000-4000-8000-000000000091','00000000-0000-4000-8000-000000000099','Closed statement source','CUSTOMER','EUR',0,'CLOSED'),
 ('10000000-0000-4000-8000-000000000092','00000000-0000-4000-8000-000000000099','Closed statement destination','CUSTOMER','EUR',0,'CLOSED');
DO $$
DECLARE bid uuid; tid uuid; n integer; amount numeric; ref text;
BEGIN
 bid:=gen_random_uuid();
 INSERT INTO journal_batches(id,reference,type,booked_at) VALUES(bid,'STATEMENT-FUND','OPENING','2026-01-01T00:00:00Z');
 INSERT INTO entries VALUES(gen_random_uuid(),bid,'10000000-0000-4000-8000-000000000000',-145,'EUR','2026-01-01T00:00:00Z'),
 (gen_random_uuid(),bid,'10000000-0000-4000-8000-000000000091',145,'EUR','2026-01-01T00:00:00Z');
 UPDATE journal_batches SET closed=true WHERE id=bid;
 FOR n IN 1..4 LOOP
  amount:=CASE n WHEN 1 THEN 75 WHEN 2 THEN 20 WHEN 3 THEN 40 ELSE 10 END;
  ref:=CASE n WHEN 4 THEN 'FL-105' ELSE 'FL-10'||n END;
  tid:=gen_random_uuid(); bid:=gen_random_uuid();
  INSERT INTO transfers(id,public_reference,sender,recipient,amount,currency,status,created_by,created_at,posted_at)
  VALUES(tid,ref,'10000000-0000-4000-8000-000000000091','10000000-0000-4000-8000-000000000092',amount,'EUR','POSTED','00000000-0000-4000-8000-000000000099','2026-01-02T12:00:00Z','2026-01-02T12:00:00Z');
  INSERT INTO journal_batches(id,reference,type,booked_at,transfer_id) VALUES(bid,ref,'TRANSFER','2026-01-02T12:00:00Z',tid);
  INSERT INTO entries VALUES(gen_random_uuid(),bid,'10000000-0000-4000-8000-000000000091',-amount,'EUR','2026-01-02T12:00:00Z'),
  (gen_random_uuid(),bid,'10000000-0000-4000-8000-000000000092',amount,'EUR','2026-01-02T12:00:00Z');
  UPDATE journal_batches SET closed=true WHERE id=bid;
 END LOOP;
 bid:=gen_random_uuid();
 INSERT INTO journal_batches(id,reference,type,booked_at) VALUES(bid,'STATEMENT-CLOSE','OPENING','2026-01-03T00:00:00Z');
 INSERT INTO entries VALUES(gen_random_uuid(),bid,'10000000-0000-4000-8000-000000000092',-145,'EUR','2026-01-03T00:00:00Z'),
 (gen_random_uuid(),bid,'10000000-0000-4000-8000-000000000000',145,'EUR','2026-01-03T00:00:00Z');
 UPDATE journal_batches SET closed=true WHERE id=bid;
END $$;
