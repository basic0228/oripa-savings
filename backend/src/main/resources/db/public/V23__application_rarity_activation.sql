SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Preparation only. No active pointer, price, pool, account or historical opening is changed.
ALTER TABLE reward_pack_version DROP CONSTRAINT reward_pack_version_policy_check;
ALTER TABLE reward_pack_version ADD CONSTRAINT reward_pack_version_policy_check CHECK(policy IN('UNIFORM_CARD_WEIGHT_V1','RARITY_GROUP_V1','APPLICATION_RARITY_V1'));

-- Keep the three-column fixed mapping contract while allowing immutable version history.
CREATE TABLE fixed_catalog_pack_owner(
 snapshot_id uuid NOT NULL,catalog_pack_id uuid NOT NULL,pack_id uuid NOT NULL REFERENCES pack(pack_id),
 PRIMARY KEY(snapshot_id,catalog_pack_id),
 FOREIGN KEY(snapshot_id,catalog_pack_id) REFERENCES catalog_pack(snapshot_id,id)
);
INSERT INTO fixed_catalog_pack_owner SELECT f.snapshot_id,f.catalog_pack_id,p.pack_id FROM fixed_catalog_pack_version f JOIN pack_version p USING(pack_version_id);
CREATE TRIGGER fixed_catalog_owner_frozen BEFORE UPDATE OR DELETE ON fixed_catalog_pack_owner FOR EACH ROW EXECUTE FUNCTION reject_mutation();
ALTER TABLE fixed_catalog_pack_version DROP CONSTRAINT fixed_catalog_pack_version_snapshot_id_catalog_pack_id_key;
CREATE INDEX fixed_catalog_history ON fixed_catalog_pack_version(snapshot_id,catalog_pack_id);
CREATE FUNCTION validate_fixed_catalog_owner() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE pid uuid;sid uuid;
BEGIN
 SELECT p.pack_id,r.snapshot_id INTO STRICT pid,sid FROM pack_version p JOIN reward_pack_version r USING(pack_version_id) WHERE p.pack_version_id=NEW.pack_version_id;
 IF sid IS DISTINCT FROM NEW.snapshot_id THEN RAISE EXCEPTION 'fixed catalog snapshot mismatch';END IF;
 INSERT INTO fixed_catalog_pack_owner VALUES(NEW.snapshot_id,NEW.catalog_pack_id,pid) ON CONFLICT(snapshot_id,catalog_pack_id) DO NOTHING;
 IF NOT EXISTS(SELECT 1 FROM fixed_catalog_pack_owner WHERE snapshot_id=NEW.snapshot_id AND catalog_pack_id=NEW.catalog_pack_id AND pack_id=pid) THEN RAISE EXCEPTION 'fixed catalog pack owner mismatch';END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER fixed_catalog_owner_valid BEFORE INSERT ON fixed_catalog_pack_version FOR EACH ROW EXECUTE FUNCTION validate_fixed_catalog_owner();

CREATE FUNCTION protect_fixed_catalog_version_owner() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF NEW.pack_id IS DISTINCT FROM OLD.pack_id AND EXISTS(SELECT 1 FROM fixed_catalog_pack_version WHERE pack_version_id=OLD.pack_version_id) THEN RAISE EXCEPTION 'fixed version pack owner immutable';END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER fixed_catalog_version_owner_frozen BEFORE UPDATE ON pack_version FOR EACH ROW EXECUTE FUNCTION protect_fixed_catalog_version_owner();
CREATE FUNCTION require_application_rarity_publication(vid uuid) RETURNS void LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF EXISTS(SELECT 1 FROM reward_pack_version WHERE pack_version_id=vid AND policy='APPLICATION_RARITY_V1') AND NOT EXISTS(
  SELECT 1 FROM application_rarity_binding b JOIN reward_pack_version r USING(pack_version_id)
  JOIN fixed_catalog_pack_version f ON f.pack_version_id=r.pack_version_id AND f.snapshot_id=r.snapshot_id AND f.catalog_pack_id=b.catalog_pack_id
  WHERE b.pack_version_id=vid AND jsonb_array_length(b.canonical_snapshot::jsonb->'candidates')=(SELECT count(*) FROM pack_card_pool WHERE pack_version_id=vid)
 ) THEN RAISE EXCEPTION 'application rarity publication requires complete fixed binding';END IF;
END $$;
CREATE FUNCTION protect_application_rarity_publication() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF NEW.published_at IS NOT NULL THEN PERFORM require_application_rarity_publication(NEW.pack_version_id);END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER application_rarity_publish_valid BEFORE INSERT OR UPDATE ON pack_version FOR EACH ROW EXECUTE FUNCTION protect_application_rarity_publication();
CREATE FUNCTION protect_application_rarity_active() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 -- The same parent row serializes opening acceptance, apply, and rollback.
 PERFORM 1 FROM pack WHERE pack_id=NEW.pack_id FOR UPDATE;
 PERFORM require_application_rarity_publication(NEW.pack_version_id);
 RETURN NEW;
END $$;
CREATE TRIGGER application_rarity_active_valid BEFORE INSERT OR UPDATE ON pack_active_version FOR EACH ROW EXECUTE FUNCTION protect_application_rarity_active();
CREATE FUNCTION protect_application_rarity_version() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF NEW.policy='APPLICATION_RARITY_V1' AND (EXISTS(SELECT 1 FROM pack_version WHERE pack_version_id=NEW.pack_version_id AND published_at IS NOT NULL) OR EXISTS(SELECT 1 FROM pack_active_version WHERE pack_version_id=NEW.pack_version_id) OR EXISTS(SELECT 1 FROM opening WHERE pack_version_id=NEW.pack_version_id)) THEN RAISE EXCEPTION 'application rarity requires fresh unpublished version';END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER application_rarity_version_valid BEFORE INSERT ON reward_pack_version FOR EACH ROW EXECUTE FUNCTION protect_application_rarity_version();
CREATE OR REPLACE FUNCTION require_application_rarity_confirmation() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF (EXISTS(SELECT 1 FROM application_rarity_binding WHERE pack_version_id=NEW.pack_version_id) OR EXISTS(SELECT 1 FROM reward_pack_version WHERE pack_version_id=NEW.pack_version_id AND policy='APPLICATION_RARITY_V1')) AND NOT EXISTS(SELECT 1 FROM application_rarity_opening c JOIN application_rarity_binding b USING(binding_id) WHERE c.opening_id=NEW.opening_id AND b.pack_version_id=NEW.pack_version_id AND b.catalog_pack_id=NEW.catalog_pack_id) THEN RAISE EXCEPTION 'bound opening requires explicit policy confirmation';END IF;RETURN NULL;
END $$;

CREATE TABLE application_rarity_activation(
 activation_id uuid PRIMARY KEY,manifest_hash text NOT NULL UNIQUE CHECK(manifest_hash ~ '^[a-f0-9]{64}$'),canonical_manifest text NOT NULL,
 state text NOT NULL DEFAULT 'APPLIED' CHECK(state IN('APPLIED','ROLLED_BACK')),applied_at timestamptz NOT NULL DEFAULT now(),rolled_back_at timestamptz,
 CHECK(manifest_hash=encode(sha256(convert_to(canonical_manifest,'UTF8')),'hex')),
 CHECK((state='ROLLED_BACK')=(rolled_back_at IS NOT NULL))
);
CREATE TABLE application_rarity_activation_item(
 activation_id uuid NOT NULL REFERENCES application_rarity_activation(activation_id),catalog_pack_id uuid NOT NULL,
 pack_id uuid NOT NULL REFERENCES pack(pack_id),old_version_id uuid NOT NULL,new_version_id uuid NOT NULL,
 binding_id uuid NOT NULL REFERENCES application_rarity_binding(binding_id),
 PRIMARY KEY(activation_id,catalog_pack_id),UNIQUE(activation_id,pack_id),UNIQUE(new_version_id),
 FOREIGN KEY(pack_id,old_version_id) REFERENCES pack_version(pack_id,pack_version_id),
 FOREIGN KEY(pack_id,new_version_id) REFERENCES pack_version(pack_id,pack_version_id),CHECK(old_version_id<>new_version_id)
);
CREATE FUNCTION protect_application_rarity_activation() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF TG_OP='DELETE' THEN RAISE EXCEPTION 'activation audit immutable';END IF;
 IF TG_OP='INSERT' THEN IF NEW.state<>'APPLIED' OR NEW.rolled_back_at IS NOT NULL THEN RAISE EXCEPTION 'activation must start applied';END IF;RETURN NEW;END IF;
 IF ROW(NEW.activation_id,NEW.manifest_hash,NEW.canonical_manifest,NEW.applied_at) IS DISTINCT FROM ROW(OLD.activation_id,OLD.manifest_hash,OLD.canonical_manifest,OLD.applied_at) OR OLD.state<>'APPLIED' OR NEW.state<>'ROLLED_BACK' OR NEW.rolled_back_at IS NULL THEN RAISE EXCEPTION 'only one audited rollback transition permitted';END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER application_rarity_activation_frozen BEFORE INSERT OR UPDATE OR DELETE ON application_rarity_activation FOR EACH ROW EXECUTE FUNCTION protect_application_rarity_activation();
CREATE FUNCTION validate_application_rarity_activation_item() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF NOT EXISTS(SELECT 1 FROM application_rarity_binding b JOIN reward_pack_version r USING(pack_version_id) JOIN fixed_catalog_pack_version f USING(pack_version_id) WHERE b.binding_id=NEW.binding_id AND b.pack_version_id=NEW.new_version_id AND b.catalog_pack_id=NEW.catalog_pack_id AND f.catalog_pack_id=b.catalog_pack_id AND f.snapshot_id=r.snapshot_id AND r.policy='APPLICATION_RARITY_V1') THEN RAISE EXCEPTION 'activation item binding mismatch';END IF;
 IF NOT EXISTS(SELECT 1 FROM application_rarity_activation WHERE activation_id=NEW.activation_id AND state='APPLIED') THEN RAISE EXCEPTION 'activation audit closed';END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER application_rarity_activation_item_valid BEFORE INSERT ON application_rarity_activation_item FOR EACH ROW EXECUTE FUNCTION validate_application_rarity_activation_item();
CREATE TRIGGER application_rarity_activation_item_frozen BEFORE UPDATE OR DELETE ON application_rarity_activation_item FOR EACH ROW EXECUTE FUNCTION reject_mutation();
