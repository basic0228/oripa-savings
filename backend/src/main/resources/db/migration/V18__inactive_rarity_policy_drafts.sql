SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Intentionally isolated from active pack versions, openings, real draws and grants.
-- Every row is an INACTIVE PROVISIONAL draft, or SIMULATION_ONLY evidence.
CREATE TABLE inactive_rarity_policy_snapshot(
 policy_id uuid PRIMARY KEY,
 snapshot_hash text NOT NULL UNIQUE CHECK(snapshot_hash ~ '^[a-f0-9]{64}$'),
 status text NOT NULL DEFAULT 'INACTIVE' CHECK(status='INACTIVE'),
 provisional boolean NOT NULL DEFAULT true CHECK(provisional),
 purpose text NOT NULL DEFAULT 'DRAFT_SIMULATION_ONLY' CHECK(purpose='DRAFT_SIMULATION_ONLY'),
 canonical_snapshot text NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now(),
 CHECK(snapshot_hash=encode(sha256(convert_to(canonical_snapshot,'UTF8')),'hex')),
 CHECK(canonical_snapshot::jsonb->>'mode'='PER_CARD_RARITY_RATIO_2_V1'),
 CHECK(canonical_snapshot::jsonb->>'status'='INACTIVE'),
 CHECK(canonical_snapshot::jsonb->>'purpose'='DRAFT_SIMULATION_ONLY'),
 CHECK(canonical_snapshot::jsonb->>'provisional'='true')
);
CREATE TABLE inactive_rarity_simulation_evidence(
 simulation_id uuid PRIMARY KEY,
 policy_id uuid NOT NULL REFERENCES inactive_rarity_policy_snapshot(policy_id),
 evidence_hash text NOT NULL CHECK(evidence_hash ~ '^[a-f0-9]{64}$'),
 purpose text NOT NULL DEFAULT 'SIMULATION_ONLY' CHECK(purpose='SIMULATION_ONLY'),
 canonical_evidence text NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now(),
 CHECK(evidence_hash=encode(sha256(convert_to(canonical_evidence,'UTF8')),'hex')),
 CHECK(canonical_evidence::jsonb->>'purpose'='SIMULATION_ONLY'),
 CHECK(canonical_evidence::jsonb->>'status'='INACTIVE'),
 CHECK(canonical_evidence::jsonb->>'provisional'='true'),
 CHECK((canonical_evidence::jsonb->>'simulationId')::uuid=simulation_id),
 CHECK((canonical_evidence::jsonb->>'policyId')::uuid=policy_id)
);
CREATE TRIGGER inactive_rarity_snapshot_frozen BEFORE UPDATE OR DELETE ON inactive_rarity_policy_snapshot FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER inactive_rarity_simulation_frozen BEFORE UPDATE OR DELETE ON inactive_rarity_simulation_evidence FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE FUNCTION validate_inactive_rarity_snapshot() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE s jsonb;c jsonb;l jsonb;total numeric:=0;rank_value integer;levels integer;exponent integer;expected_weight numeric;
BEGIN
 s:=NEW.canonical_snapshot::jsonb;
 IF jsonb_typeof(s->'policyVersion') IS DISTINCT FROM 'number' OR jsonb_typeof(s->'ratio') IS DISTINCT FROM 'number' OR jsonb_typeof(s->'candidateCount') IS DISTINCT FROM 'number' OR jsonb_typeof(s->'levelCount') IS DISTINCT FROM 'number'
 OR (s->>'policyVersion') !~ '^[0-9]+$' OR (s->>'ratio') !~ '^[0-9]+$' OR (s->>'candidateCount') !~ '^[0-9]+$' OR (s->>'levelCount') !~ '^[0-9]+$'
 OR jsonb_typeof(s->'provisional') IS DISTINCT FROM 'boolean' OR jsonb_typeof(s->'applicationPoolBound') IS DISTINCT FROM 'boolean' THEN RAISE EXCEPTION 'invalid draft scalar types';END IF;
 levels:=(s->>'levelCount')::integer;
 IF s->>'candidateCount' IS NULL OR s->>'sourceSnapshotId' IS NULL OR s->>'catalogPackId' IS NULL OR s->>'referenceVersion' IS DISTINCT FROM 'PACK_RARITY_REFERENCE_V1' OR s->>'mode' IS DISTINCT FROM 'PER_CARD_RARITY_RATIO_2_V1' OR s->>'status' IS DISTINCT FROM 'INACTIVE' OR s->>'provisional' IS DISTINCT FROM 'true' OR s->>'purpose' IS DISTINCT FROM 'DRAFT_SIMULATION_ONLY' OR s->>'candidatePoolKind' IS DISTINCT FROM 'CATALOG_SOURCE_ONLY' OR s->>'applicationPoolBound' IS DISTINCT FROM 'false' OR s->>'policyVersion' IS DISTINCT FROM '1' OR s->>'ratio' IS DISTINCT FROM '2' OR s->>'referenceStatus' IS DISTINCT FROM 'PRIMARY_SOURCE'
 OR s->>'sampler' IS DISTINCT FROM 'UNBIASED_INTEGER_INTERVAL_V1' OR s->>'referenceHash' IS NULL OR (s->>'referenceHash') !~ '^[a-f0-9]{64}$'
 OR levels IS NULL OR levels<1 OR levels>1024 OR jsonb_typeof(s->'candidates') IS DISTINCT FROM 'array' OR jsonb_typeof(s->'levels') IS DISTINCT FROM 'array'
 OR jsonb_array_length(s->'levels')<>levels OR jsonb_array_length(s->'candidates')<>(s->>'candidateCount')::integer OR (s->>'candidateCount')::integer<1 THEN RAISE EXCEPTION 'invalid inactive snapshot';END IF;
 PERFORM (s->>'sourceSnapshotId')::uuid,(s->>'catalogPackId')::uuid;
 IF (SELECT count(DISTINCT item->>'sourceCardId') FROM jsonb_array_elements(s->'candidates') item)<>(s->>'candidateCount')::integer THEN RAISE EXCEPTION 'duplicate draft candidate';END IF;
 FOR c IN SELECT value FROM jsonb_array_elements(s->'candidates') LOOP
  IF jsonb_typeof(c->'rank') IS DISTINCT FROM 'number' OR (c->>'rank') !~ '^[0-9]+$' OR jsonb_typeof(c->'weight') IS DISTINCT FROM 'string' THEN RAISE EXCEPTION 'invalid candidate scalar types';END IF;
  rank_value:=(c->>'rank')::integer;
  IF c->>'sourceCardId' IS NULL OR c->>'catalogCardId' IS DISTINCT FROM c->>'sourceCardId' OR c->>'sourceName' IS NULL OR c->>'sourceCardNumber' IS NULL OR c->>'sourceImageUrl' IS NULL OR c->>'weight' IS NULL THEN RAISE EXCEPTION 'incomplete draft candidate identity';END IF;
  expected_weight:=1;IF rank_value>=0 AND rank_value<levels THEN FOR exponent IN 1..(levels-1-rank_value) LOOP expected_weight:=expected_weight*2;END LOOP;END IF;
  IF rank_value IS NULL OR rank_value<0 OR rank_value>=levels OR (c->>'weight') !~ '^[1-9][0-9]*$' OR (c->>'weight')::numeric<>expected_weight
   OR c->>'rarity' IS DISTINCT FROM (s->'levels'->rank_value->>'label') THEN RAISE EXCEPTION 'invalid per-card draft weight';END IF;
  PERFORM (c->>'sourceCardId')::uuid;
  total:=total+(c->>'weight')::numeric;
 END LOOP;
 IF (s->>'totalWeight')::numeric IS DISTINCT FROM total THEN RAISE EXCEPTION 'draft denominator mismatch';END IF;
 FOR rank_value IN 0..levels-1 LOOP
  l:=s->'levels'->rank_value;
  IF jsonb_typeof(l->'rank') IS DISTINCT FROM 'number' OR jsonb_typeof(l->'cardCount') IS DISTINCT FROM 'number' OR (l->>'rank') !~ '^[0-9]+$' OR (l->>'cardCount') !~ '^[1-9][0-9]*$' THEN RAISE EXCEPTION 'invalid level scalar types';END IF;
  IF (l->>'rank')::integer IS DISTINCT FROM rank_value OR (l->>'cardCount')::integer IS DISTINCT FROM (SELECT count(*)::integer FROM jsonb_array_elements(s->'candidates') item WHERE (item->>'rank')::integer=rank_value) THEN RAISE EXCEPTION 'draft level count mismatch';END IF;
 END LOOP;
 RETURN NEW;
END $$;
CREATE TRIGGER inactive_rarity_snapshot_valid BEFORE INSERT ON inactive_rarity_policy_snapshot FOR EACH ROW EXECUTE FUNCTION validate_inactive_rarity_snapshot();
CREATE FUNCTION validate_inactive_rarity_simulation() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE anchor inactive_rarity_policy_snapshot%ROWTYPE;e jsonb;s jsonb;c jsonb;ticket numeric;upper_bound numeric:=0;matched boolean:=false;
BEGIN
 SELECT * INTO STRICT anchor FROM inactive_rarity_policy_snapshot WHERE policy_id=NEW.policy_id;
 e:=NEW.canonical_evidence::jsonb;s:=anchor.canonical_snapshot::jsonb;
 IF e->>'purpose' IS DISTINCT FROM 'SIMULATION_ONLY' OR e->>'status' IS DISTINCT FROM 'INACTIVE' OR e->>'provisional' IS DISTINCT FROM 'true' OR e->>'simulationId' IS NULL OR e->>'policyId' IS NULL OR e->>'ticket' IS NULL OR e->>'snapshotHash' IS DISTINCT FROM anchor.snapshot_hash OR e->>'algorithm' IS DISTINCT FROM 'UNBIASED_INTEGER_INTERVAL_V1' OR (e->>'ticket') !~ '^(0|[1-9][0-9]*)$' THEN RAISE EXCEPTION 'simulation anchor mismatch';END IF;
 ticket:=(e->>'ticket')::numeric;
 IF ticket IS NULL OR ticket<0 OR ticket>=(s->>'totalWeight')::numeric THEN RAISE EXCEPTION 'simulation ticket outside snapshot';END IF;
 FOR c IN SELECT value FROM jsonb_array_elements(s->'candidates') LOOP
  upper_bound:=upper_bound+(c->>'weight')::numeric;
  IF ticket<upper_bound THEN
   IF e->>'sourceCardId' IS DISTINCT FROM c->>'sourceCardId' OR e->>'rarity' IS DISTINCT FROM c->>'rarity' OR e->>'rank' IS DISTINCT FROM c->>'rank' OR e->>'numerator' IS DISTINCT FROM c->>'weight' OR e->>'denominator' IS DISTINCT FROM s->>'totalWeight' THEN RAISE EXCEPTION 'simulation outcome mismatch';END IF;
   matched:=true;EXIT;
  END IF;
 END LOOP;
 IF NOT matched THEN RAISE EXCEPTION 'simulation interval not found';END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER inactive_rarity_simulation_valid BEFORE INSERT ON inactive_rarity_simulation_evidence FOR EACH ROW EXECUTE FUNCTION validate_inactive_rarity_simulation();
