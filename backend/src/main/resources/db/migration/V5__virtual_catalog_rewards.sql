SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Virtual collection references only. PENDING image rights are never relabelled APPROVED.
ALTER TABLE media_asset ADD COLUMN virtual_reference boolean NOT NULL DEFAULT false;
ALTER TABLE media_asset ADD COLUMN reference_url text;
ALTER TABLE media_asset ADD CONSTRAINT virtual_reference_url_safe CHECK(reference_url IS NULL OR reference_url ~ '^https://(cards[.]image[.]pokemonkorea[.]co[.]kr|data1[.]pokemonkorea[.]co[.]kr|pokemonkorea[.]co[.]kr|www[.]pokemonkorea[.]co[.]kr)/[^?#]*$');
CREATE TABLE reward_catalog_card (
 card_id uuid PRIMARY KEY REFERENCES card_catalog(card_id),
 asset_id uuid NOT NULL UNIQUE REFERENCES media_asset(asset_id),
 snapshot_id uuid NOT NULL, source_card_id uuid NOT NULL,
 image_url text, original_rarity text, language text, card_number text,
 FOREIGN KEY(snapshot_id,source_card_id) REFERENCES catalog_card(snapshot_id,id),
 UNIQUE(snapshot_id,source_card_id),
 CHECK(image_url IS NULL OR image_url ~ '^https://(cards[.]image[.]pokemonkorea[.]co[.]kr|data1[.]pokemonkorea[.]co[.]kr|pokemonkorea[.]co[.]kr|www[.]pokemonkorea[.]co[.]kr)/[^?#]*$')
);
CREATE TRIGGER reward_reference_immutable BEFORE UPDATE OR DELETE ON reward_catalog_card FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TABLE reward_pack_version (
 pack_version_id uuid PRIMARY KEY REFERENCES pack_version(pack_version_id),
 snapshot_id uuid NOT NULL REFERENCES catalog_snapshot(snapshot_id),
 previous_version_id uuid NOT NULL REFERENCES pack_version(pack_version_id),
 policy varchar(40) NOT NULL DEFAULT 'UNIFORM_CARD_WEIGHT_V1' CHECK(policy='UNIFORM_CARD_WEIGHT_V1')
);
CREATE TRIGGER reward_version_immutable BEFORE UPDATE OR DELETE ON reward_pack_version FOR EACH ROW EXECUTE FUNCTION reject_mutation();
ALTER TABLE pack_version ADD CONSTRAINT pack_version_identity_pair UNIQUE(pack_id,pack_version_id);
CREATE TABLE pack_active_version (
 pack_id uuid PRIMARY KEY REFERENCES pack(pack_id),
 pack_version_id uuid NOT NULL UNIQUE REFERENCES pack_version(pack_version_id),
 FOREIGN KEY(pack_id,pack_version_id) REFERENCES pack_version(pack_id,pack_version_id)
);
INSERT INTO pack_active_version SELECT p.pack_id,p.pack_version_id FROM pack_version p WHERE p.published_at IS NOT NULL AND p.starts_at<=now() AND(p.ends_at IS NULL OR p.ends_at>now());
ALTER TABLE opening ADD COLUMN catalog_snapshot_id uuid;
ALTER TABLE opening ADD COLUMN catalog_pack_id uuid;
ALTER TABLE opening ADD COLUMN catalog_pack_name_snapshot text;
ALTER TABLE opening ADD FOREIGN KEY(catalog_snapshot_id,catalog_pack_id) REFERENCES catalog_pack(snapshot_id,id);
ALTER TABLE opening ADD CHECK((catalog_snapshot_id IS NULL)=(catalog_pack_id IS NULL));

CREATE FUNCTION mock_asset_allowed(aid uuid) RETURNS boolean LANGUAGE sql STABLE SET search_path=oripa_mock,pg_catalog AS $$
 SELECT EXISTS(SELECT 1 FROM media_asset a WHERE a.asset_id=aid AND(a.rights_expires_at IS NULL OR a.rights_expires_at>now()) AND
  ((NOT a.virtual_reference AND a.rights_status='APPROVED') OR(a.virtual_reference AND a.rights_status='PENDING' AND EXISTS(SELECT 1 FROM reward_catalog_card r WHERE r.asset_id=a.asset_id AND r.image_url IS NOT DISTINCT FROM a.reference_url))));
$$;
CREATE FUNCTION protect_reward_opening() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE sid uuid; pname text;
BEGIN
 IF TG_OP='UPDATE' THEN
  IF ROW(NEW.catalog_snapshot_id,NEW.catalog_pack_id,NEW.catalog_pack_name_snapshot) IS DISTINCT FROM ROW(OLD.catalog_snapshot_id,OLD.catalog_pack_id,OLD.catalog_pack_name_snapshot) THEN RAISE EXCEPTION 'opening source pack immutable' USING ERRCODE='23514'; END IF;
  RETURN NEW;
 END IF;
 SELECT snapshot_id INTO sid FROM reward_pack_version WHERE pack_version_id=NEW.pack_version_id;
 IF sid IS NOT NULL THEN
  IF NEW.catalog_snapshot_id IS DISTINCT FROM sid OR NEW.catalog_pack_id IS NULL THEN RAISE EXCEPTION 'catalog source pack required' USING ERRCODE='23514'; END IF;
  SELECT p.name INTO pname FROM catalog_pack p WHERE p.snapshot_id=sid AND p.id=NEW.catalog_pack_id AND EXISTS(SELECT 1 FROM catalog_inclusion i WHERE i.snapshot_id=p.snapshot_id AND i.box_id=p.box_id);
  IF pname IS NULL THEN RAISE EXCEPTION 'empty or foreign catalog pack' USING ERRCODE='23514'; END IF;
  NEW.catalog_pack_name_snapshot:=pname;
 ELSIF NEW.catalog_snapshot_id IS NOT NULL OR NEW.catalog_pack_id IS NOT NULL THEN RAISE EXCEPTION 'legacy pack has no catalog source' USING ERRCODE='23514'; END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER opening_catalog_context BEFORE INSERT OR UPDATE ON opening FOR EACH ROW EXECUTE FUNCTION protect_reward_opening();

CREATE OR REPLACE FUNCTION protect_pack_version() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF TG_OP<>'INSERT' AND OLD.published_at IS NOT NULL THEN RAISE EXCEPTION 'published pack_version immutable' USING ERRCODE='23514'; END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; END IF;
 IF NEW.published_at IS NOT NULL THEN
  PERFORM 1 FROM pack WHERE pack_id=NEW.pack_id FOR UPDATE;
  -- One explicit active version replaces overlapping mutable dates. Historical versions remain frozen.
  IF EXISTS(SELECT 1 FROM pack_active_version a WHERE a.pack_id=NEW.pack_id AND a.pack_version_id<>NEW.pack_version_id) THEN RAISE EXCEPTION 'only explicitly active version may publish' USING ERRCODE='23514'; END IF;
  IF NOT EXISTS(SELECT 1 FROM pack_card_pool WHERE pack_version_id=NEW.pack_version_id) THEN RAISE EXCEPTION 'pack pool empty' USING ERRCODE='23514'; END IF;
  IF NOT mock_asset_allowed(NEW.cover_asset_id) OR EXISTS(SELECT 1 FROM pack_card_pool c WHERE c.pack_version_id=NEW.pack_version_id AND NOT mock_asset_allowed(c.asset_id_snapshot)) THEN RAISE EXCEPTION 'image reference unavailable' USING ERRCODE='23514'; END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE OR REPLACE FUNCTION prepare_draw() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE o opening%ROWTYPE; pool pack_card_pool%ROWTYPE;
BEGIN
 SELECT * INTO o FROM opening WHERE opening_id=NEW.opening_id FOR UPDATE;
 IF o.status<>'TRANSFER_SUCCEEDED' OR NOT EXISTS(SELECT 1 FROM transfer WHERE opening_id=NEW.opening_id AND status='SUCCEEDED') THEN RAISE EXCEPTION 'draw requires confirmed destination success' USING ERRCODE='23514'; END IF;
 SELECT * INTO STRICT pool FROM pack_card_pool WHERE pack_version_id=NEW.pack_version_id AND card_id=NEW.card_id;
 IF o.catalog_pack_id IS NOT NULL AND NOT EXISTS(
  SELECT 1 FROM reward_catalog_card r JOIN catalog_pack p ON p.snapshot_id=r.snapshot_id AND p.id=o.catalog_pack_id
   JOIN catalog_inclusion i ON i.snapshot_id=p.snapshot_id AND i.box_id=p.box_id AND i.card_id=r.source_card_id
   WHERE r.card_id=NEW.card_id AND r.snapshot_id=o.catalog_snapshot_id AND r.asset_id=pool.asset_id_snapshot) THEN RAISE EXCEPTION 'draw is outside selected source pack' USING ERRCODE='23514'; END IF;
 NEW.card_name_snapshot:=pool.card_name_snapshot;NEW.rarity_label_snapshot:=pool.rarity_label_snapshot;NEW.asset_id_snapshot:=pool.asset_id_snapshot;
 RETURN NEW;
END $$;

-- Explicit local activation, never invoked on startup or through an HTTP endpoint.
CREATE FUNCTION prepare_catalog_rewards(sid uuid) RETURNS integer LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE p record; vid uuid; oldvid uuid; total integer:=0;
BEGIN
 PERFORM pg_advisory_xact_lock(hashtext('oripa-catalog-rewards'));
 IF NOT EXISTS(SELECT 1 FROM catalog_pack p WHERE p.snapshot_id=sid AND EXISTS(SELECT 1 FROM catalog_inclusion i WHERE i.snapshot_id=sid AND i.box_id=p.box_id)) THEN RAISE EXCEPTION 'no configured source packs'; END IF;
 INSERT INTO rarity(rarity_id,code,label,sort_order)
 SELECT DISTINCT md5('TCM:rarity:'||COALESCE(NULLIF(trim(c.original_rarity),''),'UNCLASSIFIED'))::uuid,'TCM-'||substr(md5(COALESCE(NULLIF(trim(c.original_rarity),''),'UNCLASSIFIED')),1,24),COALESCE(NULLIF(trim(c.original_rarity),''),'미분류'),100
 FROM catalog_card c WHERE c.snapshot_id=sid ON CONFLICT DO NOTHING;
 INSERT INTO media_asset(asset_id,storage_key,mime_type,rights_status,rights_ref,virtual_reference,reference_url)
 SELECT md5('TCM:reward-asset:'||sid||':'||c.id)::uuid,'virtual-reference:'||sid||':'||c.id,'image/reference','PENDING','Original external reference; virtual collection only; reuse rights unverified',true,
  CASE WHEN c.payload->>'imageUrl' ~ '^https?://(cards[.]image[.]pokemonkorea[.]co[.]kr|data1[.]pokemonkorea[.]co[.]kr|pokemonkorea[.]co[.]kr|www[.]pokemonkorea[.]co[.]kr)/' THEN regexp_replace(regexp_replace(c.payload->>'imageUrl','^http:','https:'),'[?#].*$','') END
 FROM catalog_card c WHERE c.snapshot_id=sid AND EXISTS(SELECT 1 FROM catalog_inclusion i JOIN catalog_pack cp ON cp.snapshot_id=i.snapshot_id AND cp.box_id=i.box_id WHERE i.snapshot_id=sid AND i.card_id=c.id) ON CONFLICT DO NOTHING;
 INSERT INTO card_catalog(card_id,card_code,name,rarity_id,asset_id,status,shape,color)
 SELECT md5('TCM:reward-card:'||sid||':'||c.id)::uuid,'TCM-'||md5(sid||':'||c.id),c.name,md5('TCM:rarity:'||COALESCE(NULLIF(trim(c.original_rarity),''),'UNCLASSIFIED'))::uuid,md5('TCM:reward-asset:'||sid||':'||c.id)::uuid,'ACTIVE','orbit','#c8d6f3'
 FROM catalog_card c WHERE c.snapshot_id=sid AND EXISTS(SELECT 1 FROM media_asset a WHERE a.asset_id=md5('TCM:reward-asset:'||sid||':'||c.id)::uuid) ON CONFLICT DO NOTHING;
 INSERT INTO reward_catalog_card
 SELECT cc.card_id,cc.asset_id,c.snapshot_id,c.id,a.reference_url,c.original_rarity,c.language,c.card_number FROM catalog_card c
 JOIN card_catalog cc ON cc.card_id=md5('TCM:reward-card:'||sid||':'||c.id)::uuid JOIN media_asset a ON a.asset_id=cc.asset_id WHERE c.snapshot_id=sid ON CONFLICT DO NOTHING;
 FOR p IN SELECT pv.* FROM pack p JOIN pack_active_version av USING(pack_id) JOIN pack_version pv ON pv.pack_version_id=av.pack_version_id WHERE p.pack_code IN('DEMO-1000','DEMO-5000','DEMO-10000') ORDER BY p.sort_order LOOP
  vid:=md5('TCM:reward-version:'||sid||':'||p.pack_id)::uuid;
  IF EXISTS(SELECT 1 FROM reward_pack_version WHERE pack_version_id=vid) THEN UPDATE pack_active_version SET pack_version_id=vid WHERE pack_id=p.pack_id;total:=total+1;CONTINUE;END IF;
  oldvid:=p.pack_version_id;
  INSERT INTO pack_version(pack_version_id,pack_id,version_no,title,amount_krw,cover_asset_id,starts_at,description,color)
  VALUES(vid,p.pack_id,(SELECT max(version_no)+1 FROM pack_version WHERE pack_id=p.pack_id),p.title,p.amount_krw,p.cover_asset_id,now(),'도감 팩에서 가상 카드를 모아요. 실물 상품이나 금전적 보상이 아닙니다.',p.color);
  INSERT INTO reward_pack_version VALUES(vid,sid,oldvid,'UNIFORM_CARD_WEIGHT_V1');
  INSERT INTO pack_card_pool(pack_version_id,card_id,weight,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot)
  SELECT vid,r.card_id,1,c.name,COALESCE(NULLIF(trim(c.original_rarity),''),'미분류'),r.asset_id FROM reward_catalog_card r JOIN catalog_card c ON c.snapshot_id=r.snapshot_id AND c.id=r.source_card_id WHERE r.snapshot_id=sid;
  UPDATE pack_active_version SET pack_version_id=vid WHERE pack_id=p.pack_id;
  UPDATE pack_version SET published_at=now() WHERE pack_version_id=vid;
  total:=total+1;
 END LOOP;
 IF total<>3 THEN RAISE EXCEPTION 'expected three existing amount plans'; END IF;
 RETURN total;
END $$;
