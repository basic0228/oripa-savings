SET LOCAL search_path TO oripa_mock,pg_catalog;
-- A catalog pack has one published saving amount, independent of legacy amount plans.
CREATE TABLE fixed_catalog_pack_version(
 pack_version_id uuid PRIMARY KEY REFERENCES reward_pack_version(pack_version_id),
 snapshot_id uuid NOT NULL,catalog_pack_id uuid NOT NULL,
 UNIQUE(snapshot_id,catalog_pack_id),
 FOREIGN KEY(snapshot_id,catalog_pack_id) REFERENCES catalog_pack(snapshot_id,id)
);
CREATE TRIGGER fixed_catalog_binding_frozen BEFORE UPDATE OR DELETE ON fixed_catalog_pack_version FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE FUNCTION fixed_catalog_amount(pack_name text,payload jsonb) RETURNS bigint LANGUAGE sql IMMUTABLE AS $$
 SELECT CASE WHEN pack_name ~* '(하이클래스|스페셜|프리미엄|ANNIVERSARY)' OR coalesce(payload->>'cardsPerPack','') ~ '^(10|11|12|15|20)$' THEN 10000
 WHEN coalesce(payload->>'cardsPerPack','') ~ '^(6|7|8|9)$' THEN 5000 ELSE 1000 END::bigint;
$$;
CREATE FUNCTION prepare_fixed_pack_prices(sid uuid) RETURNS integer LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE cp record;oldpv pack_version%ROWTYPE;oldpolicy collection_probability_policy%ROWTYPE;pid uuid;vid uuid;policyid uuid;n integer:=0;amount bigint;
BEGIN
 PERFORM pg_advisory_xact_lock(hashtext('oripa-fixed-pack-prices-v1'));
 FOR cp IN SELECT p.* FROM catalog_pack p WHERE p.snapshot_id=sid AND EXISTS(SELECT 1 FROM collection_probability_policy c JOIN pack_active_version a ON a.pack_version_id=c.pack_version_id WHERE c.snapshot_id=sid AND c.catalog_pack_id=p.id) ORDER BY p.source_record_id LOOP
  IF EXISTS(SELECT 1 FROM fixed_catalog_pack_version f WHERE f.snapshot_id=sid AND f.catalog_pack_id=cp.id) THEN n:=n+1;CONTINUE;END IF;
  amount:=fixed_catalog_amount(cp.name,cp.payload);
  SELECT pv.* INTO STRICT oldpv FROM pack p JOIN pack_active_version a USING(pack_id) JOIN pack_version pv ON pv.pack_version_id=a.pack_version_id WHERE p.pack_code='DEMO-'||amount;
  SELECT * INTO STRICT oldpolicy FROM collection_probability_policy WHERE pack_version_id=oldpv.pack_version_id AND snapshot_id=sid AND catalog_pack_id=cp.id;
  pid:=md5('FIXED:pack:v1:'||sid||':'||cp.id)::uuid;vid:=md5('FIXED:version:v1:'||sid||':'||cp.id)::uuid;policyid:=md5('FIXED:policy:v1:'||sid||':'||cp.id)::uuid;
  INSERT INTO pack(pack_id,pack_code,status,sort_order) VALUES(pid,'FIXED-'||md5(sid||':'||cp.id),'DRAFT',1000+cp.source_record_id);
  INSERT INTO pack_version(pack_version_id,pack_id,version_no,title,amount_krw,cover_asset_id,starts_at,description,color)
   VALUES(vid,pid,1,cp.name,amount,oldpv.cover_asset_id,now(),'이 팩에 정해진 금액으로 모의저축해요. 도착이 확인되면 가상 카드 한 장이 저장돼요.',oldpv.color);
  INSERT INTO reward_pack_version VALUES(vid,sid,oldpv.pack_version_id,'RARITY_GROUP_V1');
  INSERT INTO fixed_catalog_pack_version VALUES(vid,sid,cp.id);
  INSERT INTO pack_card_pool SELECT vid,p.card_id,p.weight,p.card_name_snapshot,p.rarity_label_snapshot,p.asset_id_snapshot FROM pack_card_pool p JOIN collection_probability_candidate c ON c.pack_version_id=p.pack_version_id AND c.card_id=p.card_id WHERE c.policy_id=oldpolicy.policy_id;
  INSERT INTO collection_probability_policy(policy_id,pack_version_id,snapshot_id,catalog_pack_id,mode) VALUES(policyid,vid,sid,cp.id,oldpolicy.mode);
  INSERT INTO collection_probability_candidate SELECT policyid,vid,card_id,group_code,group_mass FROM collection_probability_candidate WHERE policy_id=oldpolicy.policy_id;
  INSERT INTO pack_active_version VALUES(pid,vid);
  UPDATE pack_version SET published_at=now() WHERE pack_version_id=vid;
  n:=n+1;
 END LOOP;
 RETURN n;
END $$;

DO $$ BEGIN IF prepare_fixed_pack_prices('d2ae4283-9c78-42e6-86ee-30fcf612d891')<>121 THEN RAISE EXCEPTION 'expected 121 fixed-price catalog packs'; END IF; END $$;
