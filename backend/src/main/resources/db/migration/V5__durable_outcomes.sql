ALTER TABLE risk_assessments ADD CONSTRAINT risk_result_score CHECK((result='SCORED')=(score IS NOT NULL));
CREATE FUNCTION complete_request() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE current_row requests;
BEGIN
 SELECT * INTO current_row FROM requests WHERE actor_id=NEW.actor_id AND operation=NEW.operation AND key=NEW.key;
 IF current_row.resource_id IS NULL OR current_row.original_status NOT IN (200,201,202) OR current_row.original_status IS NULL OR current_row.response_snapshot IS NULL THEN
   RAISE EXCEPTION 'incomplete durable outcome' USING ERRCODE='23514';
 END IF;
 RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER request_complete AFTER INSERT OR UPDATE ON requests DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION complete_request();
CREATE FUNCTION protect_request() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF OLD.response_snapshot IS NOT NULL THEN RAISE EXCEPTION 'immutable command outcome' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER requests_immutable BEFORE UPDATE ON requests FOR EACH ROW EXECUTE FUNCTION protect_request();
CREATE OR REPLACE FUNCTION protect_batch() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF TG_OP='DELETE' OR OLD.closed OR NEW.id<>OLD.id OR NEW.reference<>OLD.reference OR NEW.type<>OLD.type OR NEW.booked_at<>OLD.booked_at OR NEW.transfer_id IS DISTINCT FROM OLD.transfer_id THEN
  RAISE EXCEPTION 'immutable batch' USING ERRCODE='23514';
 END IF;
 RETURN NEW;
END $$;
