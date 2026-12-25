CREATE TABLE users (
 id uuid PRIMARY KEY, login text UNIQUE NOT NULL, password_hash text NOT NULL,
 role text NOT NULL CHECK (role IN ('CUSTOMER','ANALYST')), enabled boolean NOT NULL DEFAULT true
);
CREATE TABLE accounts (
 id uuid PRIMARY KEY, owner_id uuid REFERENCES users(id), alias text NOT NULL,
 kind text NOT NULL CHECK (kind IN ('CUSTOMER','SYSTEM')), currency text NOT NULL CHECK(currency='EUR'),
 balance numeric(19,2) NOT NULL DEFAULT 0, status text NOT NULL DEFAULT 'ACTIVE' CHECK(status IN ('ACTIVE','CLOSED')),
 CHECK (kind='SYSTEM' OR balance>=0), CHECK ((kind='SYSTEM')=(owner_id IS NULL))
);
CREATE TABLE journal_batches (
 id uuid PRIMARY KEY, reference text UNIQUE NOT NULL, type text NOT NULL CHECK(type IN ('OPENING','TRANSFER','REVERSAL')),
 booked_at timestamptz NOT NULL, closed boolean NOT NULL DEFAULT false
);
CREATE TABLE entries (
 id uuid PRIMARY KEY, batch_id uuid NOT NULL REFERENCES journal_batches(id),
 account_id uuid NOT NULL REFERENCES accounts(id), signed_amount numeric(19,2) NOT NULL CHECK(signed_amount<>0),
 currency text NOT NULL CHECK(currency='EUR'), created_at timestamptz NOT NULL,
 UNIQUE(batch_id, account_id)
);
CREATE INDEX entries_activity ON entries(account_id, created_at DESC, id DESC);
CREATE TABLE audit_events (
 id uuid PRIMARY KEY, actor_id uuid REFERENCES users(id), action text NOT NULL, target uuid,
 outcome text NOT NULL, trace_id uuid NOT NULL, occurred_at timestamptz NOT NULL
);
CREATE FUNCTION immutable_record() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'immutable history' USING ERRCODE='23514'; END $$;
CREATE TRIGGER entries_immutable BEFORE UPDATE OR DELETE ON entries FOR EACH ROW EXECUTE FUNCTION immutable_record();
CREATE TRIGGER audit_immutable BEFORE UPDATE OR DELETE ON audit_events FOR EACH ROW EXECUTE FUNCTION immutable_record();
CREATE FUNCTION protect_batch() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='DELETE' OR OLD.closed OR NEW.id<>OLD.id OR NEW.reference<>OLD.reference OR NEW.type<>OLD.type OR NEW.booked_at<>OLD.booked_at THEN
  RAISE EXCEPTION 'immutable batch' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER batches_immutable BEFORE UPDATE OR DELETE ON journal_batches FOR EACH ROW EXECUTE FUNCTION protect_batch();
CREATE FUNCTION require_open_batch() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 PERFORM 1 FROM journal_batches WHERE id=NEW.batch_id AND NOT closed FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'batch closed' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER entries_open BEFORE INSERT ON entries FOR EACH ROW EXECUTE FUNCTION require_open_batch();
CREATE FUNCTION verify_batch() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE bid uuid; n integer; total numeric; is_closed boolean;
BEGIN
 IF TG_TABLE_NAME='entries' THEN bid:=NEW.batch_id; ELSE bid:=NEW.id; END IF;
 SELECT closed INTO is_closed FROM journal_batches WHERE id=bid;
 SELECT count(*), sum(signed_amount) INTO n,total FROM entries WHERE batch_id=bid;
 IF NOT is_closed OR n<>2 OR total<>0 THEN RAISE EXCEPTION 'invalid journal batch' USING ERRCODE='23514'; END IF;
 IF EXISTS (SELECT 1 FROM accounts a WHERE a.id IN (SELECT account_id FROM entries WHERE batch_id=bid)
   AND a.balance<>(SELECT coalesce(sum(e.signed_amount),0) FROM entries e WHERE e.account_id=a.id)) THEN
   RAISE EXCEPTION 'projection mismatch' USING ERRCODE='23514';
 END IF;
 RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER batches_balanced AFTER INSERT OR UPDATE ON journal_batches DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verify_batch();
CREATE CONSTRAINT TRIGGER entries_balanced AFTER INSERT ON entries DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verify_batch();
INSERT INTO users VALUES
 ('00000000-0000-4000-8000-000000000001','mina','!UNSET','CUSTOMER',true),
 ('00000000-0000-4000-8000-000000000002','leo','!UNSET','CUSTOMER',true),
 ('00000000-0000-4000-8000-000000000003','sam','!UNSET','ANALYST',true),
 ('00000000-0000-4000-8000-000000000004','alex','!UNSET','ANALYST',true);
INSERT INTO accounts(id,owner_id,alias,kind,currency,balance) VALUES
 ('10000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000001','Everyday','CUSTOMER','EUR',1000),
 ('10000000-0000-4000-8000-000000000002','00000000-0000-4000-8000-000000000001','Reserve','CUSTOMER','EUR',250),
 ('10000000-0000-4000-8000-000000000003','00000000-0000-4000-8000-000000000002','Everyday','CUSTOMER','EUR',400),
 ('10000000-0000-4000-8000-000000000000',NULL,'Opening funding','SYSTEM','EUR',-1650);
INSERT INTO journal_batches(id,reference,type,booked_at) SELECT
 ('20000000-0000-4000-8000-00000000000'||n)::uuid,'OPENING-'||n,'OPENING','2026-01-01T00:00:00Z' FROM generate_series(1,3) n;
INSERT INTO entries(id,batch_id,account_id,signed_amount,currency,created_at) SELECT
 ('30000000-0000-4000-8000-00000000000'||n)::uuid,('20000000-0000-4000-8000-00000000000'||n)::uuid,
 ('10000000-0000-4000-8000-00000000000'||n)::uuid, CASE n WHEN 1 THEN 1000 WHEN 2 THEN 250 ELSE 400 END,'EUR','2026-01-01T00:00:00Z'
 FROM generate_series(1,3) n;
INSERT INTO entries(id,batch_id,account_id,signed_amount,currency,created_at) SELECT
 ('30000000-0000-4000-8000-00000000001'||n)::uuid,('20000000-0000-4000-8000-00000000000'||n)::uuid,
 '10000000-0000-4000-8000-000000000000', -(CASE n WHEN 1 THEN 1000 WHEN 2 THEN 250 ELSE 400 END),'EUR','2026-01-01T00:00:00Z'
 FROM generate_series(1,3) n;
UPDATE journal_batches SET closed=true;
GRANT SELECT ON users,accounts,journal_batches,entries,audit_events TO finledger_app;
GRANT UPDATE(password_hash) ON users TO finledger_app;
GRANT UPDATE(balance) ON accounts TO finledger_app;
GRANT INSERT ON journal_batches,entries,audit_events TO finledger_app;
GRANT UPDATE(closed) ON journal_batches TO finledger_app;
