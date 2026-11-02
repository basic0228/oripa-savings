SET LOCAL search_path TO oripa_mock,pg_catalog;
CREATE OR REPLACE FUNCTION record_collection_draw_policy() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE pid uuid;mass integer;denom integer;
BEGIN
 SELECT p.policy_id INTO pid FROM collection_probability_policy p JOIN opening o ON o.pack_version_id=p.pack_version_id AND o.catalog_pack_id=p.catalog_pack_id WHERE o.opening_id=NEW.opening_id;
 IF pid IS NOT NULL THEN
  IF NEW.algorithm_version<>'secure-random-group-v1' THEN RAISE EXCEPTION 'compatible grouped draw algorithm required' USING ERRCODE='23514'; END IF;
  SELECT c.group_mass,(SELECT sum(g.mass) FROM(SELECT max(group_mass) AS mass FROM collection_probability_candidate WHERE policy_id=pid GROUP BY group_code)g)*(SELECT count(*) FROM collection_probability_candidate m WHERE m.policy_id=pid AND m.group_code=c.group_code)
  INTO mass,denom FROM collection_probability_candidate c WHERE c.policy_id=pid AND c.card_id=NEW.card_id;
  IF mass IS NULL THEN RAISE EXCEPTION 'draw outside frozen policy' USING ERRCODE='23514'; END IF;
  INSERT INTO collection_draw_policy_evidence VALUES(NEW.draw_id,pid,NEW.card_id,mass,denom);
 END IF;RETURN NEW;
END $$;

-- Explicit client policy confirmation. A legacy server cannot commit new-policy finance.
CREATE TABLE collection_opening_policy(
 opening_id uuid PRIMARY KEY REFERENCES opening(opening_id),policy_id uuid NOT NULL REFERENCES collection_probability_policy(policy_id),confirmed_at timestamptz NOT NULL DEFAULT now()
);
CREATE TRIGGER collection_opening_policy_frozen BEFORE UPDATE OR DELETE ON collection_opening_policy FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE FUNCTION validate_collection_policy_confirmation() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF NOT EXISTS(SELECT 1 FROM opening o JOIN collection_probability_policy p ON p.pack_version_id=o.pack_version_id AND p.catalog_pack_id=o.catalog_pack_id WHERE o.opening_id=NEW.opening_id AND p.policy_id=NEW.policy_id) THEN RAISE EXCEPTION 'opening policy confirmation mismatch' USING ERRCODE='23514'; END IF;RETURN NEW;
END $$;
CREATE TRIGGER collection_opening_confirmation_valid BEFORE INSERT ON collection_opening_policy FOR EACH ROW EXECUTE FUNCTION validate_collection_policy_confirmation();
CREATE FUNCTION require_collection_policy_confirmation() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE pid uuid;
BEGIN
 SELECT policy_id INTO pid FROM collection_probability_policy WHERE pack_version_id=NEW.pack_version_id AND catalog_pack_id=NEW.catalog_pack_id;
 IF pid IS NOT NULL AND NOT EXISTS(SELECT 1 FROM collection_opening_policy c WHERE c.opening_id=NEW.opening_id AND c.policy_id=pid) THEN RAISE EXCEPTION 'new-policy opening requires explicit compatible confirmation' USING ERRCODE='23514'; END IF;RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER collection_opening_confirmation_required AFTER INSERT ON opening DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_collection_policy_confirmation();
