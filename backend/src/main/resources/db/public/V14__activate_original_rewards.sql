SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Run only after the compatible V13 application is healthy and old replicas have
-- stopped. The nine added plans alone become visible; existing plans are untouched.
DO $$
DECLARE changed integer;
BEGIN
 IF (SELECT count(*) FROM original_reward_version)<>9 OR
    (SELECT count(DISTINCT series_id) FROM original_reward_version)<>3 OR
    (SELECT count(*) FROM original_reward_card)<>150 OR
    EXISTS(SELECT 1 FROM original_reward_version v JOIN pack_version pv USING(pack_version_id)
      WHERE pv.published_at IS NULL OR NOT mock_asset_allowed(pv.cover_asset_id) OR
       (SELECT count(*) FROM pack_card_pool p WHERE p.pack_version_id=v.pack_version_id)<>50 OR
       EXISTS(SELECT 1 FROM pack_card_pool p LEFT JOIN original_reward_card c ON c.card_id=p.card_id AND c.asset_id=p.asset_id_snapshot
        WHERE p.pack_version_id=v.pack_version_id AND(p.weight<>1 OR c.asset_id IS NULL OR NOT mock_asset_allowed(p.asset_id_snapshot))))
 THEN RAISE EXCEPTION 'original rewards activation precondition failed'; END IF;
 UPDATE pack p SET status='LIVE' FROM pack_version pv JOIN original_reward_version v USING(pack_version_id)
 WHERE p.pack_id=pv.pack_id AND p.status='DRAFT';
 GET DIAGNOSTICS changed=ROW_COUNT;
 IF changed<>9 THEN RAISE EXCEPTION 'expected nine draft original plans'; END IF;
END $$;
CREATE TABLE original_reward_release_audit AS
 SELECT now() AS activated_at,count(*) AS plans,count(DISTINCT series_id) AS series,
  (SELECT count(*) FROM original_reward_card) AS cards,min(manifest_sha256) AS manifest_sha256,
  'MOCK_ONLY'::text AS mode,'ORIGINAL_UNIFORM_50_V1'::text AS policy
 FROM original_reward_version;
