SET LOCAL search_path TO oripa_mock,pg_catalog;
SET LOCAL lock_timeout='20s';
SET LOCAL statement_timeout='90s';
-- Run only after compatible application code is serving. No financial request is created.
LOCK TABLE app_user,linked_account,user_consent,account_verification,media_asset,rarity,card_catalog,pack,pack_version,pack_card_pool,home_feature,opening,transfer,transfer_leg,transfer_event,card_draw_result,card_grant,reconciliation_case,admin_user,admin_audit,provider_outbox,mock_provider_transfer,mock_control IN SHARE MODE;
CREATE TEMP TABLE saved_reward_release_table(table_name text PRIMARY KEY,key_columns text NOT NULL,allow_added_metadata boolean NOT NULL,row_count bigint) ON COMMIT DROP;
INSERT INTO saved_reward_release_table(table_name,key_columns,allow_added_metadata) VALUES
 ('app_user','r.user_id',false),('linked_account','r.account_id',false),('user_consent','r.consent_id',false),
 ('account_verification','r.verification_id',false),('media_asset','r.asset_id',true),('rarity','r.rarity_id',true),
 ('card_catalog','r.card_id',true),('pack','r.pack_id',false),('pack_version','r.pack_version_id',true),
 ('pack_card_pool','r.pack_version_id,r.card_id',true),('home_feature','r.feature_id',false),
 ('opening','r.opening_id',false),('transfer','r.transfer_id',false),('transfer_leg','r.leg_id',false),
 ('transfer_event','r.event_id',false),('card_draw_result','r.draw_id',false),('card_grant','r.grant_id',false),
 ('reconciliation_case','r.case_id',false),('admin_user','r.admin_id',false),('admin_audit','r.audit_id',false),
 ('provider_outbox','r.outbox_id',false),('mock_provider_transfer','r.provider_key',false),('mock_control','r.user_id',false);
CREATE TEMP TABLE saved_reward_release_row(table_name text NOT NULL,row_key text NOT NULL,row_digest text NOT NULL,PRIMARY KEY(table_name,row_key)) ON COMMIT DROP;
DO $$ DECLARE t record;n bigint; BEGIN
 FOR t IN SELECT * FROM saved_reward_release_table LOOP
  EXECUTE format('INSERT INTO saved_reward_release_row SELECT $1,jsonb_build_array(%s)::text,md5(to_jsonb(r)::text) FROM %I r',t.key_columns,t.table_name) USING t.table_name;
  GET DIAGNOSTICS n=ROW_COUNT;
  UPDATE saved_reward_release_table SET row_count=n WHERE table_name=t.table_name;
 END LOOP;
END $$;

CREATE TABLE virtual_reward_release_audit (
 release_code varchar(80) PRIMARY KEY,
 snapshot_id uuid NOT NULL REFERENCES catalog_snapshot(snapshot_id),
 verified_at timestamptz NOT NULL DEFAULT now(),
 preserved_core_tables integer NOT NULL CHECK(preserved_core_tables=23),
 active_plans integer NOT NULL CHECK(active_plans=3),
 source_packs integer NOT NULL CHECK(source_packs>0),
 reward_cards integer NOT NULL CHECK(reward_cards>0),
 mode varchar(10) NOT NULL DEFAULT 'MOCK' CHECK(mode='MOCK'),
 real_money_moved boolean NOT NULL DEFAULT false CHECK(NOT real_money_moved)
);
CREATE TRIGGER virtual_reward_release_audit_append_only BEFORE UPDATE OR DELETE ON virtual_reward_release_audit FOR EACH ROW EXECUTE FUNCTION reject_mutation();
DO $$ DECLARE sid uuid;plans integer;packs integer;cards integer;amounts bigint[]; BEGIN
 SELECT snapshot_id INTO sid FROM catalog_current WHERE singleton;
 IF sid IS NULL THEN RAISE EXCEPTION 'VIRTUAL_REWARD_RELEASE_ABORT: catalog snapshot missing' USING ERRCODE='23514'; END IF;
 plans:=prepare_catalog_rewards(sid);
 SELECT array_agg(p.amount_krw ORDER BY p.amount_krw) INTO amounts FROM pack_active_version a JOIN pack_version p USING(pack_version_id) JOIN reward_pack_version r USING(pack_version_id) WHERE r.snapshot_id=sid;
 IF amounts IS DISTINCT FROM ARRAY[1000::bigint,5000::bigint,10000::bigint] THEN RAISE EXCEPTION 'VIRTUAL_REWARD_RELEASE_ABORT: amount policy changed' USING ERRCODE='23514'; END IF;
 SELECT count(*) INTO packs FROM catalog_pack p WHERE p.snapshot_id=sid AND EXISTS(SELECT 1 FROM catalog_inclusion i WHERE i.snapshot_id=p.snapshot_id AND i.box_id=p.box_id);
 SELECT count(*) INTO cards FROM reward_catalog_card WHERE snapshot_id=sid;
 INSERT INTO virtual_reward_release_audit(release_code,snapshot_id,preserved_core_tables,active_plans,source_packs,reward_cards) VALUES('catalog-virtual-rewards-v1',sid,23,plans,packs,cards);
END $$;

DO $$ DECLARE t record;changed bigint;actual bigint; BEGIN
 FOR t IN SELECT * FROM saved_reward_release_table LOOP
  EXECUTE format('SELECT count(*) FROM saved_reward_release_row b LEFT JOIN (SELECT jsonb_build_array(%s)::text AS k,md5(to_jsonb(r)::text) AS h FROM %I r)n ON n.k=b.row_key WHERE b.table_name=$1 AND(n.k IS NULL OR n.h<>b.row_digest)',t.key_columns,t.table_name) INTO changed USING t.table_name;
  IF changed<>0 THEN RAISE EXCEPTION 'VIRTUAL_REWARD_RELEASE_ABORT: original row changed or missing in %',t.table_name USING ERRCODE='23514'; END IF;
  IF NOT t.allow_added_metadata THEN
   EXECUTE format('SELECT count(*) FROM %I',t.table_name) INTO actual;
   IF actual<>t.row_count THEN RAISE EXCEPTION 'VIRTUAL_REWARD_RELEASE_ABORT: unexpected rows in %',t.table_name USING ERRCODE='23514'; END IF;
  END IF;
 END LOOP;
 RAISE NOTICE 'VIRTUAL_REWARD_RELEASE_VERIFIED: original rows in 23 core tables unchanged; no member/opening/transfer/grant created; three saving amounts preserved; virtual catalog rewards active';
END $$;
