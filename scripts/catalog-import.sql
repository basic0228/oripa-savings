BEGIN;
SET LOCAL search_path TO oripa_mock,pg_catalog;
SELECT pg_advisory_xact_lock(hashtext('oripa-local-catalog-import'));
CREATE TEMP TABLE tcm_input(payload jsonb) ON COMMIT DROP;
\copy tcm_input(payload) FROM '__DATA_FILE__' WITH (FORMAT csv, DELIMITER E'\x01', QUOTE E'\x02', ENCODING 'UTF8')
-- Validate the complete source batch before advancing the active catalog.
DO $$ BEGIN
 IF NOT EXISTS(SELECT 1 FROM tcm_input WHERE payload->>'type'='cards') OR
    EXISTS(SELECT 1 FROM tcm_input WHERE payload->>'type' NOT IN('cards','series','boxes','packs','inclusions')) THEN
   RAISE EXCEPTION 'invalid catalog-only source';
 END IF;
END $$;
-- Reusing a historical snapshot from an unrelated active version would make a
-- one-step rollback ambiguous. Require review instead of silently replacing it.
DO $$ BEGIN
 IF EXISTS(SELECT 1 FROM catalog_snapshot s CROSS JOIN catalog_current c
   WHERE s.source_hash='__SOURCE_HASH__' AND c.snapshot_id IS DISTINCT FROM s.snapshot_id
   AND c.snapshot_id IS DISTINCT FROM s.previous_snapshot_id) THEN
   RAISE EXCEPTION 'historical catalog reactivation requires explicit review';
 END IF;
END $$;
INSERT INTO catalog_snapshot(snapshot_id,source_hash,source_system,previous_snapshot_id)
SELECT '__SNAPSHOT_ID__','__SOURCE_HASH__','TRADING_CARD_MANAGER',snapshot_id FROM catalog_current
ON CONFLICT(source_hash) DO NOTHING;
CREATE TEMP VIEW current_import AS SELECT snapshot_id FROM catalog_snapshot WHERE source_hash='__SOURCE_HASH__';
INSERT INTO catalog_series(snapshot_id,id,source_record_id,name,payload)
SELECT s.snapshot_id,md5('TCM:series:'||(d.payload->>'id'))::uuid,(d.payload->>'id')::bigint,d.payload->>'name',d.payload
FROM tcm_input d CROSS JOIN current_import s WHERE d.payload->>'type'='series' ON CONFLICT DO NOTHING;
INSERT INTO catalog_box(snapshot_id,id,source_record_id,series_id,name,payload)
SELECT s.snapshot_id,md5('TCM:boxes:'||(d.payload->>'id'))::uuid,(d.payload->>'id')::bigint,md5('TCM:series:'||(d.payload->>'seriesId'))::uuid,d.payload->>'name',d.payload
FROM tcm_input d CROSS JOIN current_import s WHERE d.payload->>'type'='boxes' ON CONFLICT DO NOTHING;
INSERT INTO catalog_card(snapshot_id,id,source_record_id,source_provider,source_external_id,name,language,original_rarity,card_number,payload)
SELECT s.snapshot_id,md5('TCM:cards:'||(d.payload->>'id'))::uuid,(d.payload->>'id')::bigint,COALESCE(d.payload->>'sourceProvider',''),d.payload->>'sourceId',d.payload->>'name',d.payload->>'language',d.payload->>'rarity',d.payload->>'cardNumber',d.payload
FROM tcm_input d CROSS JOIN current_import s WHERE d.payload->>'type'='cards' ON CONFLICT DO NOTHING;
INSERT INTO catalog_pack(snapshot_id,id,source_record_id,box_id,name,payload)
SELECT s.snapshot_id,md5('TCM:packs:'||(d.payload->>'id'))::uuid,(d.payload->>'id')::bigint,md5('TCM:boxes:'||(d.payload->>'boxId'))::uuid,d.payload->>'name',d.payload
FROM tcm_input d CROSS JOIN current_import s WHERE d.payload->>'type'='packs' ON CONFLICT DO NOTHING;
INSERT INTO catalog_inclusion(snapshot_id,source_record_id,card_id,box_id,payload)
SELECT s.snapshot_id,(d.payload->>'id')::bigint,md5('TCM:cards:'||(d.payload->>'cardId'))::uuid,md5('TCM:boxes:'||(d.payload->>'boxId'))::uuid,d.payload
FROM tcm_input d CROSS JOIN current_import s WHERE d.payload->>'type'='inclusions' ON CONFLICT DO NOTHING;
-- No partial or conflicting batch can become visible.
DO $$ DECLARE sid uuid; expected bigint; actual bigint; typ text; tab text; BEGIN
 SELECT snapshot_id INTO sid FROM current_import;
 FOR typ,tab IN VALUES('cards','catalog_card'),('series','catalog_series'),('boxes','catalog_box'),('packs','catalog_pack'),('inclusions','catalog_inclusion') LOOP
  SELECT count(*) INTO expected FROM tcm_input WHERE payload->>'type'=typ;
  EXECUTE format('SELECT count(*) FROM %I WHERE snapshot_id=$1',tab) INTO actual USING sid;
  IF expected<>actual THEN RAISE EXCEPTION 'catalog count mismatch: %',typ; END IF;
 END LOOP;
END $$;
UPDATE catalog_current SET snapshot_id=(SELECT snapshot_id FROM current_import);
SELECT json_build_object('snapshotId',snapshot_id,'sourceHash',source_hash,'previousSnapshotId',previous_snapshot_id) FROM catalog_snapshot WHERE snapshot_id=(SELECT snapshot_id FROM current_import);
COMMIT;
