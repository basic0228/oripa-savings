SET LOCAL search_path TO oripa_mock,pg_catalog;
SET LOCAL lock_timeout='20s';
SET LOCAL statement_timeout='90s';
LOCK TABLE app_user,linked_account,user_consent,account_verification,media_asset,rarity,card_catalog,pack,pack_version,pack_card_pool,home_feature,opening,transfer,transfer_leg,transfer_event,card_draw_result,card_grant,reconciliation_case,admin_user,admin_audit,provider_outbox,mock_provider_transfer,mock_control IN SHARE MODE;
CREATE TEMP TABLE saved_collection_release_table(table_name text PRIMARY KEY,key_columns text NOT NULL,allow_added_metadata boolean NOT NULL,row_count bigint) ON COMMIT DROP;
INSERT INTO saved_collection_release_table(table_name,key_columns,allow_added_metadata) VALUES
 ('app_user','r.user_id',false),('linked_account','r.account_id',false),('user_consent','r.consent_id',false),
 ('account_verification','r.verification_id',false),('media_asset','r.asset_id',false),('rarity','r.rarity_id',false),
 ('card_catalog','r.card_id',false),('pack','r.pack_id',false),('pack_version','r.pack_version_id',true),
 ('pack_card_pool','r.pack_version_id,r.card_id',true),('home_feature','r.feature_id',false),
 ('opening','r.opening_id',false),('transfer','r.transfer_id',false),('transfer_leg','r.leg_id',false),
 ('transfer_event','r.event_id',false),('card_draw_result','r.draw_id',false),('card_grant','r.grant_id',false),
 ('reconciliation_case','r.case_id',false),('admin_user','r.admin_id',false),('admin_audit','r.audit_id',false),
 ('provider_outbox','r.outbox_id',false),('mock_provider_transfer','r.provider_key',false),('mock_control','r.user_id',false);
CREATE TEMP TABLE saved_collection_release_row(table_name text NOT NULL,row_key text NOT NULL,row_digest text NOT NULL,PRIMARY KEY(table_name,row_key)) ON COMMIT DROP;
DO $$ DECLARE t record;n bigint; BEGIN
 FOR t IN SELECT * FROM saved_collection_release_table LOOP
  EXECUTE format('INSERT INTO saved_collection_release_row SELECT $1,jsonb_build_array(%s)::text,md5(to_jsonb(r)::text) FROM %I r',t.key_columns,t.table_name) USING t.table_name;
  GET DIAGNOSTICS n=ROW_COUNT;
  UPDATE saved_collection_release_table SET row_count=n WHERE table_name=t.table_name;
 END LOOP;
END $$;

CREATE TABLE collection_policy_release_audit(
 release_code varchar(80) PRIMARY KEY,snapshot_id uuid NOT NULL REFERENCES catalog_snapshot(snapshot_id),verified_at timestamptz NOT NULL DEFAULT now(),
 preserved_core_tables integer NOT NULL CHECK(preserved_core_tables=23),core_unchanged boolean NOT NULL CHECK(core_unchanged),active_plans integer NOT NULL CHECK(active_plans=3),
 grouped_source_packs integer NOT NULL CHECK(grouped_source_packs=80),uniform_source_packs integer NOT NULL CHECK(uniform_source_packs=41),
 mode varchar(10) NOT NULL DEFAULT 'MOCK' CHECK(mode='MOCK'),real_money_moved boolean NOT NULL DEFAULT false CHECK(NOT real_money_moved)
);
CREATE TRIGGER collection_policy_release_append_only BEFORE UPDATE OR DELETE ON collection_policy_release_audit FOR EACH ROW EXECUTE FUNCTION reject_mutation();
-- New versions only. Existing published pools and all member/financial rows are preserved.
DO $$ DECLARE sid uuid;plans integer;amounts bigint[];weighted integer;uniform integer;BEGIN
 SELECT snapshot_id INTO sid FROM catalog_current WHERE singleton;
 IF sid IS NULL THEN RAISE EXCEPTION 'COLLECTION_POLICY_ABORT: current catalog missing'; END IF;
 plans:=activate_collection_policy(sid);
 SELECT array_agg(pv.amount_krw ORDER BY pv.amount_krw) INTO amounts FROM pack_active_version a JOIN pack_version pv USING(pack_version_id) JOIN reward_pack_version rv USING(pack_version_id) WHERE rv.snapshot_id=sid;
 IF plans<>3 OR amounts IS DISTINCT FROM ARRAY[1000::bigint,5000::bigint,10000::bigint] THEN RAISE EXCEPTION 'COLLECTION_POLICY_ABORT: amount plans changed'; END IF;
 SELECT count(*) FILTER(WHERE cpp.mode='RARITY_GROUP_V1'),count(*) FILTER(WHERE cpp.mode='UNIFORM_CARD_WEIGHT_V1') INTO weighted,uniform FROM collection_probability_policy cpp JOIN pack_active_version a USING(pack_version_id) WHERE cpp.snapshot_id=sid;
 IF weighted<>240 OR uniform<>123 THEN RAISE EXCEPTION 'COLLECTION_POLICY_ABORT: approved 80/41 source pack split changed'; END IF;
END $$;

DO $$ DECLARE t record;changed bigint;actual bigint; BEGIN
 FOR t IN SELECT * FROM saved_collection_release_table LOOP
  EXECUTE format('SELECT count(*) FROM saved_collection_release_row b LEFT JOIN (SELECT jsonb_build_array(%s)::text AS k,md5(to_jsonb(r)::text) AS h FROM %I r)n ON n.k=b.row_key WHERE b.table_name=$1 AND(n.k IS NULL OR n.h<>b.row_digest)',t.key_columns,t.table_name) INTO changed USING t.table_name;
  IF changed<>0 THEN RAISE EXCEPTION 'COLLECTION_POLICY_RELEASE_ABORT: original row changed or missing in %',t.table_name USING ERRCODE='23514'; END IF;
  IF NOT t.allow_added_metadata THEN
   EXECUTE format('SELECT count(*) FROM %I',t.table_name) INTO actual;
   IF actual<>t.row_count THEN RAISE EXCEPTION 'COLLECTION_POLICY_RELEASE_ABORT: unexpected rows in %',t.table_name USING ERRCODE='23514'; END IF;
  END IF;
 END LOOP;
 RAISE NOTICE 'COLLECTION_POLICY_RELEASE_VERIFIED: original rows in 23 core tables unchanged; three amounts preserved; 80 grouped and 41 uniform source packs';
END $$;

INSERT INTO collection_policy_release_audit(release_code,snapshot_id,preserved_core_tables,core_unchanged,active_plans,grouped_source_packs,uniform_source_packs) SELECT 'collection-policy-v1',snapshot_id,23,true,3,80,41 FROM catalog_current WHERE singleton;
