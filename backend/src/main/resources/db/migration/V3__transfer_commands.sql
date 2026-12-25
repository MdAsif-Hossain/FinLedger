CREATE TABLE transfers (
 id uuid PRIMARY KEY, public_reference text UNIQUE NOT NULL,
 sender uuid NOT NULL REFERENCES accounts(id), recipient uuid NOT NULL REFERENCES accounts(id),
 amount numeric(19,2) NOT NULL CHECK(amount>0 AND amount<=10000), currency text NOT NULL CHECK(currency='EUR'),
 status text NOT NULL CHECK(status IN ('POSTED','PENDING_REVIEW','REJECTED')),
 created_by uuid NOT NULL REFERENCES users(id), created_at timestamptz NOT NULL, posted_at timestamptz,
 original_transfer_id uuid UNIQUE REFERENCES transfers(id), CHECK(sender<>recipient),
 CHECK((status='POSTED')=(posted_at IS NOT NULL))
);
ALTER TABLE journal_batches ADD COLUMN transfer_id uuid UNIQUE REFERENCES transfers(id);
CREATE TABLE requests (
 actor_id uuid NOT NULL REFERENCES users(id), operation text NOT NULL, key uuid NOT NULL,
 canonical_request_hash text NOT NULL, resource_id uuid REFERENCES transfers(id),
 original_status integer, response_snapshot text, PRIMARY KEY(actor_id,operation,key)
);
CREATE TABLE risk_assessments (
 transfer_id uuid PRIMARY KEY REFERENCES transfers(id), result text NOT NULL CHECK(result IN ('SCORED','UNAVAILABLE')),
 score integer CHECK(score BETWEEN 0 AND 100), reason_codes text NOT NULL, rule_version text NOT NULL, assessed_at timestamptz NOT NULL
);
CREATE TABLE decisions (
 transfer_id uuid PRIMARY KEY REFERENCES transfers(id), analyst_id uuid NOT NULL REFERENCES users(id),
 decision text NOT NULL CHECK(decision IN ('APPROVE','REJECT')), reason_code text NOT NULL, decided_at timestamptz NOT NULL
);
CREATE INDEX pending_reviews ON transfers(status,created_at,id);
CREATE INDEX transfers_actor_time ON transfers(created_by,created_at DESC,id DESC);
CREATE FUNCTION protect_transfer() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF OLD.status<>'PENDING_REVIEW' OR NEW.status NOT IN ('POSTED','REJECTED') OR
    ROW(NEW.id,NEW.public_reference,NEW.sender,NEW.recipient,NEW.amount,NEW.currency,NEW.created_by,NEW.created_at,NEW.original_transfer_id)
    IS DISTINCT FROM ROW(OLD.id,OLD.public_reference,OLD.sender,OLD.recipient,OLD.amount,OLD.currency,OLD.created_by,OLD.created_at,OLD.original_transfer_id)
 THEN RAISE EXCEPTION 'immutable transfer' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER transfers_state BEFORE UPDATE ON transfers FOR EACH ROW EXECUTE FUNCTION protect_transfer();
CREATE TRIGGER transfers_no_delete BEFORE DELETE ON transfers FOR EACH ROW EXECUTE FUNCTION immutable_record();
CREATE TRIGGER decisions_immutable BEFORE UPDATE OR DELETE ON decisions FOR EACH ROW EXECUTE FUNCTION immutable_record();
CREATE TRIGGER risks_immutable BEFORE UPDATE OR DELETE ON risk_assessments FOR EACH ROW EXECUTE FUNCTION immutable_record();
CREATE FUNCTION verify_transfer_posting() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE tid uuid; t transfers; bid uuid;
BEGIN
 IF TG_TABLE_NAME='transfers' THEN tid:=NEW.id; ELSE tid:=NEW.transfer_id; END IF;
 IF tid IS NULL THEN
   IF TG_TABLE_NAME='journal_batches' AND NEW.type<>'OPENING' THEN RAISE EXCEPTION 'transfer required' USING ERRCODE='23514'; END IF;
   RETURN NULL;
 END IF;
 SELECT * INTO t FROM transfers WHERE id=tid;
 SELECT id INTO bid FROM journal_batches WHERE transfer_id=tid;
 IF t.status='POSTED' THEN
  IF bid IS NULL OR NOT EXISTS(SELECT 1 FROM entries WHERE batch_id=bid AND account_id=t.sender AND signed_amount=-t.amount)
    OR NOT EXISTS(SELECT 1 FROM entries WHERE batch_id=bid AND account_id=t.recipient AND signed_amount=t.amount)
  THEN RAISE EXCEPTION 'posting does not match transfer' USING ERRCODE='23514'; END IF;
 ELSIF bid IS NOT NULL THEN RAISE EXCEPTION 'unposted transfer has entries' USING ERRCODE='23514';
 END IF;
 RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER transfer_posting AFTER INSERT OR UPDATE ON transfers DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verify_transfer_posting();
CREATE CONSTRAINT TRIGGER batch_transfer AFTER INSERT ON journal_batches DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verify_transfer_posting();
GRANT SELECT,INSERT ON transfers,requests,risk_assessments,decisions TO finledger_app;
GRANT UPDATE(status,posted_at) ON transfers TO finledger_app;
GRANT UPDATE(resource_id,original_status,response_snapshot) ON requests TO finledger_app;
CREATE FUNCTION verify_projection() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF (SELECT balance FROM accounts WHERE id=NEW.id)<>(SELECT coalesce(sum(signed_amount),0) FROM entries WHERE account_id=NEW.id) THEN
  RAISE EXCEPTION 'projection mismatch' USING ERRCODE='23514';
 END IF;
 RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER account_projection AFTER UPDATE ON accounts DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION verify_projection();
