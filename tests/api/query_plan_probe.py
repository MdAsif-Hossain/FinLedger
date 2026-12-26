import pathlib
import sys
import uuid

from test_transfers import FUNDING, sql

account = str(uuid.uuid4())
sql(f"""BEGIN;
SET LOCAL statement_timeout='150s';
INSERT INTO accounts(id,owner_id,alias,kind,currency,balance,status) VALUES('{account}','00000000-0000-4000-8000-000000000099','Query plan fixture','CUSTOMER','EUR',5000,'CLOSED');
UPDATE accounts SET balance=balance-5000 WHERE id='{FUNDING}';
CREATE TEMP TABLE probe_batches AS SELECT gen_random_uuid() AS id,n FROM generate_series(1,5000) n;
INSERT INTO journal_batches(id,reference,type,booked_at) SELECT id,'PLAN-'||id,'OPENING','2025-01-01T00:00:00Z'::timestamptz+n*interval '1 second' FROM probe_batches;
INSERT INTO entries SELECT gen_random_uuid(),id,'{account}'::uuid,1,'EUR','2025-01-01T00:00:00Z'::timestamptz+n*interval '1 second' FROM probe_batches;
INSERT INTO entries SELECT gen_random_uuid(),id,'{FUNDING}'::uuid,-1,'EUR','2025-01-01T00:00:00Z'::timestamptz+n*interval '1 second' FROM probe_batches;
UPDATE journal_batches SET closed=true WHERE id IN(SELECT id FROM probe_batches);
COMMIT; ANALYZE entries; ANALYZE journal_batches;""", timeout=180)
plan = sql(f"EXPLAIN (ANALYZE, BUFFERS) SELECT e.*,b.reference,b.transfer_id FROM entries e JOIN journal_batches b ON b.id=e.batch_id WHERE e.account_id='{account}' AND e.created_at>='2025-01-01T00:00:00Z' AND e.created_at<'2025-01-02T00:00:00Z' AND (e.created_at,e.id)<('9999-12-31T00:00:00Z','ffffffff-ffff-ffff-ffff-ffffffffffff') ORDER BY e.created_at DESC,e.id DESC LIMIT 20").stdout
assert "entries_activity" in plan, plan
pathlib.Path(sys.argv[1]).write_text("5000 independently funded opening batches; 10000 added entries.\n" + plan, encoding="utf-8")
print("PASS account activity query uses entries_activity with 10000 added entries")
