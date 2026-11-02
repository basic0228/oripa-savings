SET LOCAL search_path TO oripa_mock,pg_catalog;
-- New immutable policy snapshots; historical pools, draws and grants are untouched.
ALTER TABLE reward_pack_version DROP CONSTRAINT reward_pack_version_policy_check;
ALTER TABLE reward_pack_version ADD CHECK(policy IN('UNIFORM_CARD_WEIGHT_V1','RARITY_GROUP_V1'));
CREATE TABLE collection_probability_policy(
 policy_id uuid PRIMARY KEY,pack_version_id uuid NOT NULL REFERENCES reward_pack_version(pack_version_id),
 snapshot_id uuid NOT NULL,catalog_pack_id uuid NOT NULL,
 mode varchar(40) NOT NULL CHECK(mode IN('RARITY_GROUP_V1','UNIFORM_CARD_WEIGHT_V1')),
 created_at timestamptz NOT NULL DEFAULT now(),UNIQUE(pack_version_id,catalog_pack_id),
 UNIQUE(policy_id,pack_version_id),FOREIGN KEY(snapshot_id,catalog_pack_id) REFERENCES catalog_pack(snapshot_id,id)
);
CREATE TABLE collection_probability_candidate(
 policy_id uuid NOT NULL,pack_version_id uuid NOT NULL,card_id uuid NOT NULL,
 group_code varchar(20) NOT NULL CHECK(group_code IN('BASIC','RARE','SPECIAL','TOP','UNIFORM')),
 group_mass integer NOT NULL CHECK(group_mass IN(1,2,8,20,70)),
 PRIMARY KEY(policy_id,card_id),FOREIGN KEY(policy_id,pack_version_id) REFERENCES collection_probability_policy(policy_id,pack_version_id),
 FOREIGN KEY(pack_version_id,card_id) REFERENCES pack_card_pool(pack_version_id,card_id)
);
CREATE FUNCTION protect_collection_probability() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF TG_OP<>'INSERT' THEN RAISE EXCEPTION 'collection probability snapshot immutable' USING ERRCODE='23514'; END IF;
 PERFORM 1 FROM pack_version WHERE pack_version_id=NEW.pack_version_id AND published_at IS NULL FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'collection policy requires draft version' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER collection_policy_frozen BEFORE INSERT OR UPDATE OR DELETE ON collection_probability_policy FOR EACH ROW EXECUTE FUNCTION protect_collection_probability();
CREATE TRIGGER collection_candidate_frozen BEFORE INSERT OR UPDATE OR DELETE ON collection_probability_candidate FOR EACH ROW EXECUTE FUNCTION protect_collection_probability();
CREATE FUNCTION collection_rarity_group(r text) RETURNS text LANGUAGE sql IMMUTABLE AS $$
 SELECT CASE upper(trim(r)) WHEN 'C' THEN 'BASIC' WHEN 'U' THEN 'BASIC' WHEN 'R' THEN 'RARE' WHEN 'RR' THEN 'RARE' WHEN 'RRR' THEN 'RARE'
 WHEN 'SR' THEN 'SPECIAL' WHEN 'AR' THEN 'SPECIAL' WHEN 'CHR' THEN 'SPECIAL'
 WHEN 'SAR' THEN 'TOP' WHEN 'UR' THEN 'TOP' WHEN 'HR' THEN 'TOP' WHEN 'CSR' THEN 'TOP' WHEN 'MUR' THEN 'TOP' WHEN 'BWR' THEN 'TOP' END
$$;
CREATE FUNCTION activate_collection_policy(sid uuid) RETURNS integer LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE plan_row record;src record;vid uuid;pid uuid;fallback boolean;total integer:=0;
BEGIN
 PERFORM pg_advisory_xact_lock(hashtext('oripa-catalog-rewards'));
 FOR plan_row IN SELECT pv.* FROM pack p JOIN pack_active_version av USING(pack_id) JOIN pack_version pv ON pv.pack_version_id=av.pack_version_id JOIN reward_pack_version rv ON rv.pack_version_id=pv.pack_version_id
 WHERE rv.snapshot_id=sid AND p.pack_code IN('DEMO-1000','DEMO-5000','DEMO-10000') ORDER BY p.sort_order LOOP
  vid:=md5('TCM:rarity-policy-v1:'||sid||':'||plan_row.pack_id)::uuid;
  IF EXISTS(SELECT 1 FROM reward_pack_version WHERE pack_version_id=vid) THEN
   UPDATE pack_active_version SET pack_version_id=vid WHERE pack_id=plan_row.pack_id;total:=total+1;CONTINUE;
  END IF;
  INSERT INTO pack_version(pack_version_id,pack_id,version_no,title,amount_krw,cover_asset_id,starts_at,description,color)
  VALUES(vid,plan_row.pack_id,(SELECT max(version_no)+1 FROM pack_version WHERE pack_id=plan_row.pack_id),plan_row.title,plan_row.amount_krw,plan_row.cover_asset_id,now(),plan_row.description,plan_row.color);
  INSERT INTO reward_pack_version VALUES(vid,sid,plan_row.pack_version_id,'RARITY_GROUP_V1');
  INSERT INTO pack_card_pool SELECT vid,card_id,weight,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot FROM pack_card_pool WHERE pack_version_id=plan_row.pack_version_id;
  FOR src IN SELECT cp.* FROM catalog_pack cp WHERE cp.snapshot_id=sid AND EXISTS(SELECT 1 FROM catalog_inclusion i WHERE i.snapshot_id=sid AND i.box_id=cp.box_id) LOOP
   pid:=md5(vid::text||':'||src.id)::uuid;
   SELECT bool_or(collection_rarity_group(r.original_rarity) IS NULL) INTO fallback FROM reward_catalog_card r JOIN pack_card_pool pp ON pp.card_id=r.card_id AND pp.pack_version_id=vid
   WHERE r.snapshot_id=sid AND EXISTS(SELECT 1 FROM catalog_inclusion i WHERE i.snapshot_id=sid AND i.box_id=src.box_id AND i.card_id=r.source_card_id);
   IF fallback IS NULL THEN RAISE EXCEPTION 'configured pack has no reward candidates'; END IF;
   INSERT INTO collection_probability_policy VALUES(pid,vid,sid,src.id,CASE WHEN fallback THEN 'UNIFORM_CARD_WEIGHT_V1' ELSE 'RARITY_GROUP_V1' END,now());
   INSERT INTO collection_probability_candidate
   SELECT pid,vid,r.card_id,CASE WHEN fallback THEN 'UNIFORM' ELSE collection_rarity_group(r.original_rarity) END,
    CASE WHEN fallback THEN 1 ELSE CASE collection_rarity_group(r.original_rarity) WHEN 'BASIC' THEN 70 WHEN 'RARE' THEN 20 WHEN 'SPECIAL' THEN 8 WHEN 'TOP' THEN 2 END END
   FROM reward_catalog_card r JOIN pack_card_pool pp ON pp.card_id=r.card_id AND pp.pack_version_id=vid WHERE r.snapshot_id=sid
   AND EXISTS(SELECT 1 FROM catalog_inclusion i WHERE i.snapshot_id=sid AND i.box_id=src.box_id AND i.card_id=r.source_card_id);
  END LOOP;
  UPDATE pack_active_version SET pack_version_id=vid WHERE pack_id=plan_row.pack_id;
  UPDATE pack_version SET published_at=now() WHERE pack_version_id=vid;total:=total+1;
 END LOOP;
 IF total<>3 THEN RAISE EXCEPTION 'expected three activated virtual reward plans'; END IF;
 RETURN total;
END $$;
CREATE TABLE collection_draw_policy_evidence(
 draw_id uuid PRIMARY KEY REFERENCES card_draw_result(draw_id),policy_id uuid NOT NULL,card_id uuid NOT NULL,
 probability_numerator integer NOT NULL CHECK(probability_numerator>0),probability_denominator integer NOT NULL CHECK(probability_denominator>=probability_numerator),
 FOREIGN KEY(policy_id,card_id) REFERENCES collection_probability_candidate(policy_id,card_id)
);
CREATE TRIGGER collection_draw_evidence_frozen BEFORE UPDATE OR DELETE ON collection_draw_policy_evidence FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE FUNCTION record_collection_draw_policy() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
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
CREATE TRIGGER collection_draw_policy AFTER INSERT ON card_draw_result FOR EACH ROW EXECUTE FUNCTION record_collection_draw_policy();

-- Separate append-only upgrade/material ledger. Financial grant statuses retain their meaning.
ALTER TABLE card_grant ADD CONSTRAINT collection_grant_owner_card UNIQUE(grant_id,user_id,card_id);
CREATE TABLE collection_action(
 action_id uuid PRIMARY KEY,sequence_no bigserial UNIQUE,user_id uuid NOT NULL REFERENCES app_user(user_id),card_id uuid NOT NULL REFERENCES reward_catalog_card(card_id),
 request_id uuid NOT NULL,kind varchar(12) NOT NULL CHECK(kind IN('UPGRADE','UNDO')),target_action_id uuid UNIQUE REFERENCES collection_action(action_id),
 from_level integer NOT NULL CHECK(from_level BETWEEN 0 AND 2),to_level integer NOT NULL CHECK(to_level BETWEEN 0 AND 2),
 material_count integer NOT NULL,available_after integer NOT NULL CHECK(available_after>=0),base_grant_id uuid NOT NULL,
 created_at timestamptz NOT NULL DEFAULT now(),UNIQUE(user_id,request_id),UNIQUE(action_id,user_id,card_id),
 FOREIGN KEY(base_grant_id,user_id,card_id) REFERENCES card_grant(grant_id,user_id,card_id),
 CHECK((kind='UPGRADE' AND target_action_id IS NULL AND to_level=from_level+1 AND material_count=CASE to_level WHEN 1 THEN 3 WHEN 2 THEN 5 END)
 OR(kind='UNDO' AND target_action_id IS NOT NULL AND to_level=from_level-1 AND material_count=0))
);
CREATE TABLE collection_material(
 action_id uuid NOT NULL,user_id uuid NOT NULL,card_id uuid NOT NULL,grant_id uuid NOT NULL,
 PRIMARY KEY(action_id,grant_id),FOREIGN KEY(action_id,user_id,card_id) REFERENCES collection_action(action_id,user_id,card_id),
 FOREIGN KEY(grant_id,user_id,card_id) REFERENCES card_grant(grant_id,user_id,card_id)
);
CREATE INDEX collection_actions_owner ON collection_action(user_id,card_id,sequence_no);
CREATE INDEX collection_material_grant ON collection_material(grant_id);
CREATE VIEW collection_active_upgrade AS SELECT a.* FROM collection_action a WHERE kind='UPGRADE' AND NOT EXISTS(SELECT 1 FROM collection_action r WHERE r.target_action_id=a.action_id);
CREATE VIEW collection_used_material AS SELECT m.* FROM collection_material m JOIN collection_active_upgrade a USING(action_id);
CREATE TRIGGER collection_action_append_only BEFORE UPDATE OR DELETE ON collection_action FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER collection_material_append_only BEFORE UPDATE OR DELETE ON collection_material FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE FUNCTION protect_collection_action() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE prev collection_action%ROWTYPE;available integer;
BEGIN
 PERFORM 1 FROM app_user WHERE user_id=NEW.user_id AND status='ACTIVE' FOR UPDATE;
 IF NOT FOUND THEN RAISE EXCEPTION 'active owner required' USING ERRCODE='23514'; END IF;
 SELECT * INTO prev FROM collection_active_upgrade WHERE user_id=NEW.user_id AND card_id=NEW.card_id ORDER BY to_level DESC LIMIT 1;
 IF NEW.from_level<>COALESCE(prev.to_level,0) THEN RAISE EXCEPTION 'upgrade level changed' USING ERRCODE='23514'; END IF;
 IF NEW.kind='UNDO' THEN
  IF prev.action_id IS DISTINCT FROM NEW.target_action_id OR prev.base_grant_id<>NEW.base_grant_id THEN RAISE EXCEPTION 'only latest upgrade may be undone' USING ERRCODE='23514'; END IF;
 ELSE
  IF prev.action_id IS NOT NULL AND prev.base_grant_id<>NEW.base_grant_id THEN RAISE EXCEPTION 'upgrade base must be preserved' USING ERRCODE='23514'; END IF;
  IF EXISTS(SELECT 1 FROM collection_active_upgrade a WHERE a.user_id=NEW.user_id AND a.card_id=NEW.card_id AND
   (NOT EXISTS(SELECT 1 FROM card_grant g WHERE g.grant_id=a.base_grant_id AND g.status='ACTIVE') OR EXISTS(SELECT 1 FROM collection_material m JOIN card_grant g USING(grant_id) WHERE m.action_id=a.action_id AND g.status<>'ACTIVE'))) THEN RAISE EXCEPTION 'upgrade materials require review' USING ERRCODE='23514'; END IF;
  PERFORM 1 FROM card_grant g WHERE g.grant_id=NEW.base_grant_id AND g.status='ACTIVE' AND NOT EXISTS(SELECT 1 FROM collection_used_material m WHERE m.grant_id=g.grant_id) FOR UPDATE;
  IF NOT FOUND THEN RAISE EXCEPTION 'unspent active base required' USING ERRCODE='23514'; END IF;
  SELECT count(*) INTO available FROM card_grant g WHERE g.user_id=NEW.user_id AND g.card_id=NEW.card_id AND g.status='ACTIVE' AND NOT EXISTS(SELECT 1 FROM collection_used_material m WHERE m.grant_id=g.grant_id);
  IF available<NEW.material_count+1 OR NEW.available_after<>available-NEW.material_count THEN RAISE EXCEPTION 'insufficient or changed material quantity' USING ERRCODE='23514'; END IF;
 END IF;RETURN NEW;
END $$;
CREATE TRIGGER collection_action_guard BEFORE INSERT ON collection_action FOR EACH ROW EXECUTE FUNCTION protect_collection_action();
CREATE FUNCTION protect_collection_material() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 PERFORM 1 FROM card_grant g WHERE g.grant_id=NEW.grant_id AND g.status='ACTIVE' FOR UPDATE;
 IF NOT FOUND OR EXISTS(SELECT 1 FROM collection_used_material m WHERE m.grant_id=NEW.grant_id)
 OR EXISTS(SELECT 1 FROM collection_active_upgrade a WHERE a.base_grant_id=NEW.grant_id)
 OR NOT EXISTS(SELECT 1 FROM collection_action a WHERE a.action_id=NEW.action_id AND a.kind='UPGRADE' AND (SELECT count(*) FROM collection_material m WHERE m.action_id=a.action_id)<a.material_count) THEN RAISE EXCEPTION 'material is unavailable or preserved base' USING ERRCODE='23514'; END IF;RETURN NEW;
END $$;
CREATE TRIGGER collection_material_guard BEFORE INSERT ON collection_material FOR EACH ROW EXECUTE FUNCTION protect_collection_material();
CREATE FUNCTION check_collection_material_count() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF (SELECT count(*) FROM collection_material WHERE action_id=NEW.action_id)<>NEW.material_count THEN RAISE EXCEPTION 'upgrade material ledger incomplete' USING ERRCODE='23514'; END IF;RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER collection_action_material_complete AFTER INSERT ON collection_action DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_collection_material_count();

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
