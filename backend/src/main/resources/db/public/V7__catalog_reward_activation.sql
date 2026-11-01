SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Replace ambiguous PL/pgSQL loop-record names without changing any existing data.
CREATE OR REPLACE FUNCTION prepare_catalog_rewards(sid uuid) RETURNS integer LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE plan_row record; vid uuid; oldvid uuid; total integer:=0;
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
 FOR plan_row IN SELECT pv.* FROM pack plan JOIN pack_active_version av USING(pack_id) JOIN pack_version pv ON pv.pack_version_id=av.pack_version_id WHERE plan.pack_code IN('DEMO-1000','DEMO-5000','DEMO-10000') ORDER BY plan.sort_order LOOP
  vid:=md5('TCM:reward-version:'||sid||':'||plan_row.pack_id)::uuid;
  IF EXISTS(SELECT 1 FROM reward_pack_version WHERE pack_version_id=vid) THEN UPDATE pack_active_version SET pack_version_id=vid WHERE pack_id=plan_row.pack_id;total:=total+1;CONTINUE;END IF;
  oldvid:=plan_row.pack_version_id;
  INSERT INTO pack_version(pack_version_id,pack_id,version_no,title,amount_krw,cover_asset_id,starts_at,description,color)
  VALUES(vid,plan_row.pack_id,(SELECT max(version_no)+1 FROM pack_version WHERE pack_id=plan_row.pack_id),plan_row.title,plan_row.amount_krw,plan_row.cover_asset_id,now(),'도감 팩에서 가상 카드를 모아요. 실물 상품이나 금전적 보상이 아닙니다.',plan_row.color);
  INSERT INTO reward_pack_version VALUES(vid,sid,oldvid,'UNIFORM_CARD_WEIGHT_V1');
  INSERT INTO pack_card_pool(pack_version_id,card_id,weight,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot)
  SELECT vid,r.card_id,1,c.name,COALESCE(NULLIF(trim(c.original_rarity),''),'미분류'),r.asset_id FROM reward_catalog_card r JOIN catalog_card c ON c.snapshot_id=r.snapshot_id AND c.id=r.source_card_id WHERE r.snapshot_id=sid;
  UPDATE pack_active_version SET pack_version_id=vid WHERE pack_id=plan_row.pack_id;
  UPDATE pack_version SET published_at=now() WHERE pack_version_id=vid;
  total:=total+1;
 END LOOP;
 IF total<>3 THEN RAISE EXCEPTION 'expected three existing amount plans'; END IF;
 RETURN total;
END $$;
