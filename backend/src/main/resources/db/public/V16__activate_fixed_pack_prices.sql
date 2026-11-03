SET LOCAL search_path TO oripa_mock,pg_catalog;
DO $$
DECLARE n integer;
BEGIN
 IF (SELECT count(*) FROM fixed_catalog_pack_version)<>121 THEN RAISE EXCEPTION 'expected 121 fixed catalog packs'; END IF;
 IF EXISTS(SELECT 1 FROM fixed_catalog_pack_version f JOIN pack_version v USING(pack_version_id) WHERE v.published_at IS NULL OR NOT EXISTS(SELECT 1 FROM collection_probability_policy c WHERE c.pack_version_id=v.pack_version_id AND c.catalog_pack_id=f.catalog_pack_id)) THEN RAISE EXCEPTION 'fixed pack policy unavailable'; END IF;
 UPDATE pack p SET status='PAUSED' WHERE p.pack_code IN('DEMO-1000','DEMO-5000','DEMO-10000');
 UPDATE pack p SET status='LIVE' FROM pack_version pv JOIN fixed_catalog_pack_version f USING(pack_version_id) WHERE p.pack_id=pv.pack_id AND p.status='DRAFT';
 GET DIAGNOSTICS n=ROW_COUNT;IF n<>121 THEN RAISE EXCEPTION 'expected 121 new catalog plans'; END IF;
 UPDATE pack p SET status=CASE WHEN (o.series_id='springfire' AND pv.amount_krw=1000) OR(o.series_id='moonharbor' AND pv.amount_krw=5000) OR(o.series_id='snowfort' AND pv.amount_krw=10000) THEN 'LIVE' ELSE 'PAUSED' END
 FROM pack_version pv JOIN original_reward_version o USING(pack_version_id) WHERE p.pack_id=pv.pack_id;
 IF (SELECT count(*) FROM pack p JOIN pack_version pv USING(pack_id) JOIN original_reward_version o USING(pack_version_id) WHERE p.status='LIVE')<>3 THEN RAISE EXCEPTION 'expected three original fixed plans'; END IF;
END $$;
CREATE TABLE fixed_pack_price_release_audit AS SELECT now() AS activated_at,121 AS catalog_packs,3 AS original_packs,'MOCK_ONLY'::text AS mode;
