SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Additive, unpopulated integration seam. This migration never publishes or activates a pack.
CREATE TABLE application_rarity_binding(
 binding_id uuid PRIMARY KEY,pack_version_id uuid NOT NULL UNIQUE REFERENCES reward_pack_version(pack_version_id),
 catalog_pack_id uuid NOT NULL,source_policy_id uuid NOT NULL REFERENCES inactive_rarity_policy_snapshot(policy_id),
 snapshot_hash text NOT NULL CHECK(snapshot_hash=encode(sha256(convert_to(canonical_snapshot,'UTF8')),'hex')),
 canonical_snapshot text NOT NULL,created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE application_rarity_opening(
 opening_id uuid PRIMARY KEY REFERENCES opening(opening_id),binding_id uuid NOT NULL REFERENCES application_rarity_binding(binding_id)
);
CREATE TABLE application_rarity_draw_evidence(
 draw_id uuid PRIMARY KEY REFERENCES card_draw_result(draw_id),binding_id uuid NOT NULL REFERENCES application_rarity_binding(binding_id),
 ticket numeric NOT NULL CHECK(ticket>=0 AND ticket=trunc(ticket)),source_card_id uuid NOT NULL,
 numerator numeric NOT NULL CHECK(numerator>0 AND numerator=trunc(numerator)),
 denominator numeric NOT NULL CHECK(denominator>=numerator AND denominator=trunc(denominator) AND ticket<denominator)
);
CREATE TRIGGER application_rarity_binding_frozen BEFORE UPDATE OR DELETE ON application_rarity_binding FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER application_rarity_opening_frozen BEFORE UPDATE OR DELETE ON application_rarity_opening FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER application_rarity_evidence_frozen BEFORE UPDATE OR DELETE ON application_rarity_draw_evidence FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE FUNCTION validate_application_rarity_binding() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE s jsonb;b jsonb;c jsonb;v reward_pack_version%ROWTYPE;candidate_count integer;matched integer;
BEGIN
 PERFORM 1 FROM pack_version WHERE pack_version_id=NEW.pack_version_id AND published_at IS NULL FOR UPDATE;
 IF NOT FOUND OR EXISTS(SELECT 1 FROM opening WHERE pack_version_id=NEW.pack_version_id) OR EXISTS(SELECT 1 FROM collection_probability_policy WHERE pack_version_id=NEW.pack_version_id) OR EXISTS(SELECT 1 FROM original_reward_version WHERE pack_version_id=NEW.pack_version_id) THEN RAISE EXCEPTION 'binding requires fresh unpublished unbound application version';END IF;
 SELECT * INTO STRICT v FROM reward_pack_version WHERE pack_version_id=NEW.pack_version_id;
 SELECT canonical_snapshot::jsonb INTO STRICT s FROM inactive_rarity_policy_snapshot WHERE policy_id=NEW.source_policy_id;
 b:=NEW.canonical_snapshot::jsonb;
 IF b->>'kind' IS DISTINCT FROM 'APPLICATION_PACK_VERSION' OR b->>'mode' IS DISTINCT FROM 'PER_CARD_RARITY_RATIO_2_V1' OR b->>'packVersionId' IS DISTINCT FROM NEW.pack_version_id::text OR b->>'catalogPackId' IS DISTINCT FROM NEW.catalog_pack_id::text OR b->>'sourcePolicyId' IS DISTINCT FROM NEW.source_policy_id::text OR b->>'sourceSnapshotId' IS DISTINCT FROM v.snapshot_id::text OR b->>'sourceSnapshotId' IS DISTINCT FROM s->>'sourceSnapshotId' OR b->>'catalogPackId' IS DISTINCT FROM s->>'catalogPackId' OR b->>'totalWeight' IS DISTINCT FROM s->>'totalWeight' OR b->>'sourceSnapshotHash' IS DISTINCT FROM (SELECT snapshot_hash FROM inactive_rarity_policy_snapshot WHERE policy_id=NEW.source_policy_id) OR jsonb_typeof(b->'candidates') IS DISTINCT FROM 'array' THEN RAISE EXCEPTION 'application binding header mismatch';END IF;
 candidate_count:=jsonb_array_length(b->'candidates');
 IF EXISTS(SELECT 1 FROM jsonb_array_elements(b->'candidates') WITH ORDINALITY x(c,n) WHERE x.c->>'sourceCardId' IS DISTINCT FROM s->'candidates'->((x.n-1)::integer)->>'sourceCardId') THEN RAISE EXCEPTION 'application interval order mismatch';END IF;
 IF candidate_count<>jsonb_array_length(s->'candidates') OR candidate_count<>(SELECT count(DISTINCT x->>'cardId') FROM jsonb_array_elements(b->'candidates') x) OR candidate_count<>(SELECT count(DISTINCT x->>'sourceCardId') FROM jsonb_array_elements(b->'candidates') x) OR candidate_count<>(SELECT count(DISTINCT x->>'assetId') FROM jsonb_array_elements(b->'candidates') x) THEN RAISE EXCEPTION 'application candidate bijection required';END IF;
 FOR c IN SELECT value FROM jsonb_array_elements(b->'candidates') LOOP
  SELECT count(*) INTO matched FROM pack_card_pool p JOIN reward_catalog_card r USING(card_id) JOIN catalog_pack cp ON cp.snapshot_id=r.snapshot_id AND cp.id=NEW.catalog_pack_id JOIN catalog_inclusion i ON i.snapshot_id=cp.snapshot_id AND i.box_id=cp.box_id AND i.card_id=r.source_card_id WHERE p.pack_version_id=NEW.pack_version_id AND p.card_id=(c->>'cardId')::uuid AND p.asset_id_snapshot=(c->>'assetId')::uuid AND p.asset_id_snapshot=r.asset_id AND r.source_card_id=(c->>'sourceCardId')::uuid AND r.snapshot_id=v.snapshot_id;
  IF matched<>1 OR NOT EXISTS(SELECT 1 FROM jsonb_array_elements(s->'candidates') x JOIN reward_catalog_card r ON r.source_card_id=(x->>'sourceCardId')::uuid AND r.snapshot_id=v.snapshot_id JOIN pack_card_pool p ON p.card_id=r.card_id AND p.pack_version_id=NEW.pack_version_id WHERE x->>'sourceCardId'=c->>'sourceCardId' AND x->>'weight'=c->>'weight' AND x->>'rarity'=c->>'rarity' AND x->>'sourceName'=p.card_name_snapshot AND x->>'sourceCardNumber'=r.card_number AND x->>'sourceRarityRaw'=r.original_rarity AND x->>'sourceImageUrl'=r.image_url) THEN RAISE EXCEPTION 'application candidate mismatch';END IF;
 END LOOP;
 SELECT count(*) INTO matched FROM pack_card_pool p JOIN reward_catalog_card r USING(card_id) WHERE p.pack_version_id=NEW.pack_version_id AND EXISTS(SELECT 1 FROM catalog_pack cp JOIN catalog_inclusion i ON i.snapshot_id=cp.snapshot_id AND i.box_id=cp.box_id WHERE cp.id=NEW.catalog_pack_id AND cp.snapshot_id=r.snapshot_id AND i.card_id=r.source_card_id);
 IF candidate_count<>matched THEN RAISE EXCEPTION 'application pool not complete';END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER application_rarity_binding_valid BEFORE INSERT ON application_rarity_binding FOR EACH ROW EXECUTE FUNCTION validate_application_rarity_binding();
CREATE FUNCTION protect_application_rarity_pool() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE vid uuid;
BEGIN
 vid:=CASE WHEN TG_OP='DELETE' THEN OLD.pack_version_id ELSE NEW.pack_version_id END;
 -- Serialize with bindDraft, including unpublished pools.
 PERFORM 1 FROM pack_version WHERE pack_version_id=vid FOR UPDATE;
 IF EXISTS(SELECT 1 FROM application_rarity_binding WHERE pack_version_id=vid) OR (TG_OP='UPDATE' AND EXISTS(SELECT 1 FROM application_rarity_binding WHERE pack_version_id=OLD.pack_version_id)) THEN RAISE EXCEPTION 'application rarity bound pool frozen';END IF;
 IF TG_OP='DELETE' THEN RETURN OLD;END IF;RETURN NEW;
END $$;
CREATE TRIGGER application_rarity_pool_frozen BEFORE INSERT OR UPDATE OR DELETE ON pack_card_pool FOR EACH ROW EXECUTE FUNCTION protect_application_rarity_pool();
CREATE TRIGGER application_rarity_no_group_policy BEFORE INSERT ON collection_probability_policy FOR EACH ROW EXECUTE FUNCTION protect_application_rarity_pool();
CREATE TRIGGER application_rarity_no_original_policy BEFORE INSERT ON original_reward_version FOR EACH ROW EXECUTE FUNCTION protect_application_rarity_pool();
CREATE FUNCTION validate_application_rarity_opening() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF NOT EXISTS(SELECT 1 FROM opening o JOIN application_rarity_binding b ON b.pack_version_id=o.pack_version_id AND b.catalog_pack_id=o.catalog_pack_id WHERE o.opening_id=NEW.opening_id AND b.binding_id=NEW.binding_id AND o.status='CREATED' AND NOT EXISTS(SELECT 1 FROM card_draw_result d WHERE d.opening_id=o.opening_id)) THEN RAISE EXCEPTION 'application opening binding mismatch';END IF;RETURN NEW;
END $$;
CREATE TRIGGER application_rarity_opening_valid BEFORE INSERT ON application_rarity_opening FOR EACH ROW EXECUTE FUNCTION validate_application_rarity_opening();
CREATE FUNCTION require_application_rarity_confirmation() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF EXISTS(SELECT 1 FROM application_rarity_binding WHERE pack_version_id=NEW.pack_version_id) AND NOT EXISTS(SELECT 1 FROM application_rarity_opening c JOIN application_rarity_binding b USING(binding_id) WHERE c.opening_id=NEW.opening_id AND b.pack_version_id=NEW.pack_version_id AND b.catalog_pack_id=NEW.catalog_pack_id) THEN RAISE EXCEPTION 'bound opening requires explicit policy confirmation';END IF;RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER application_rarity_confirmation_required AFTER INSERT ON opening DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_application_rarity_confirmation();
CREATE FUNCTION validate_application_rarity_evidence() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE b jsonb;c jsonb;d card_draw_result%ROWTYPE;upper_bound numeric:=0;matched boolean:=false;
BEGIN
 SELECT * INTO STRICT d FROM card_draw_result WHERE draw_id=NEW.draw_id;
 SELECT r.canonical_snapshot::jsonb INTO STRICT b FROM application_rarity_opening o JOIN application_rarity_binding r USING(binding_id) WHERE o.opening_id=d.opening_id AND r.binding_id=NEW.binding_id;
 IF d.algorithm_version<>'secure-random-per-card-rarity-v1' OR NEW.denominator<>(b->>'totalWeight')::numeric THEN RAISE EXCEPTION 'draw binding mismatch';END IF;
 FOR c IN SELECT value FROM jsonb_array_elements(b->'candidates') LOOP
  upper_bound:=upper_bound+(c->>'weight')::numeric;
  IF NEW.ticket<upper_bound THEN
   IF NEW.source_card_id IS DISTINCT FROM (c->>'sourceCardId')::uuid OR d.card_id IS DISTINCT FROM (c->>'cardId')::uuid OR d.asset_id_snapshot IS DISTINCT FROM (c->>'assetId')::uuid OR NEW.numerator<>(c->>'weight')::numeric THEN RAISE EXCEPTION 'draw interval mismatch';END IF;
   matched:=true;EXIT;
  END IF;
 END LOOP;
 IF NOT matched THEN RAISE EXCEPTION 'draw interval missing';END IF;RETURN NEW;
END $$;
CREATE TRIGGER application_rarity_evidence_valid BEFORE INSERT ON application_rarity_draw_evidence FOR EACH ROW EXECUTE FUNCTION validate_application_rarity_evidence();
CREATE FUNCTION require_application_rarity_draw_evidence() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE bound boolean;
BEGIN
 bound:=EXISTS(SELECT 1 FROM application_rarity_opening WHERE opening_id=NEW.opening_id);
 IF bound IS DISTINCT FROM (NEW.algorithm_version='secure-random-per-card-rarity-v1') OR (bound AND NOT EXISTS(SELECT 1 FROM application_rarity_draw_evidence WHERE draw_id=NEW.draw_id)) THEN RAISE EXCEPTION 'new rarity draw requires immutable exact evidence';END IF;RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER application_rarity_draw_evidence_required AFTER INSERT ON card_draw_result DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION require_application_rarity_draw_evidence();
