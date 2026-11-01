-- Promoted from reviewed r2 candidate for this dedicated Mock DB. Flyway owns transaction.
-- ORIPA MOCK MVP physical schema candidate v2.0 / 2026-10-23
-- Received from documentation owner; whitespace normalized, HTML entities decoded.
-- NOT a production migration. NOT EXECUTED. PostgreSQL 17 target.
-- Original T01..T19 retained; T20..T21 added. UUIDs application-generated.
-- MOCK ONLY. No real account numbers, provider credentials, money or purchases.
CREATE SCHEMA oripa_mock;
SET LOCAL search_path TO oripa_mock, pg_catalog;
-- T01
CREATE TABLE app_user (
 user_id uuid PRIMARY KEY, identity_ref varchar(150) NOT NULL UNIQUE CHECK(identity_ref LIKE 'mock:%'),
 mode varchar(10) NOT NULL DEFAULT 'MOCK' CHECK(mode='MOCK'),
 status varchar(20) NOT NULL CHECK(status IN('ACTIVE','SUSPENDED','CLOSED')),
 created_at timestamptz NOT NULL DEFAULT now(), closed_at timestamptz
);
-- T03 before T02 (account scoped consent)
CREATE TABLE linked_account (
 account_id uuid PRIMARY KEY, user_id uuid NOT NULL REFERENCES app_user(user_id),
 account_role varchar(20) NOT NULL CHECK(account_role IN('WITHDRAWAL','SAVINGS')),
 mode varchar(10) NOT NULL DEFAULT 'MOCK' CHECK(mode='MOCK'),
 bank_code varchar(20) NOT NULL CHECK(bank_code LIKE 'MOCK%'), account_type varchar(40) NOT NULL,
 product_type varchar(40), product_name varchar(100),
 account_mask varchar(40) NOT NULL CHECK(account_mask LIKE '%*%'), account_fingerprint varchar(128),
 provider_account_ref varchar(200) NOT NULL UNIQUE CHECK(provider_account_ref LIKE 'mock:%'),
 owner_verified boolean NOT NULL DEFAULT false,
 deposit_capability varchar(20) NOT NULL DEFAULT 'UNKNOWN' CHECK(deposit_capability IN('ELIGIBLE','INELIGIBLE','UNKNOWN')),
 receive_eligibility varchar(20) NOT NULL DEFAULT 'UNKNOWN' CHECK(receive_eligibility IN('PASS','FAIL','UNKNOWN')),
 eligibility_checked_at timestamptz,
 link_status varchar(20) NOT NULL CHECK(link_status IN('ACTIVE','EXPIRED','REVOKED','CLOSED')),
 linked_at timestamptz NOT NULL DEFAULT now(), deactivated_at timestamptz,
 UNIQUE(account_id,user_id), UNIQUE(account_id,user_id,account_role)
);
CREATE UNIQUE INDEX linked_account_one_active_role ON linked_account(user_id,account_role) WHERE link_status='ACTIVE';
COMMENT ON COLUMN linked_account.account_type IS 'Classification only; never derive deposit_capability from this field alone.';
COMMENT ON COLUMN linked_account.deposit_capability IS 'Separate product-level external-deposit eligibility. UNKNOWN blocks opening creation.';
-- T02
CREATE TABLE user_consent (
 consent_id uuid PRIMARY KEY, user_id uuid NOT NULL REFERENCES app_user(user_id),
 consent_type varchar(40) NOT NULL CHECK(consent_type IN('TERMS','TRANSFER','ACCOUNT_LINK','BALANCE_QUERY')),
 account_id uuid, document_version varchar(40) NOT NULL,
 provider_consent_ref varchar(150) CHECK(provider_consent_ref IS NULL OR provider_consent_ref LIKE 'mock:%'),
 status varchar(20) NOT NULL CHECK(status IN('ACTIVE','EXPIRED','REVOKED')),
 agreed_at timestamptz NOT NULL, expires_at timestamptz, revoked_at timestamptz,
 FOREIGN KEY(account_id,user_id) REFERENCES linked_account(account_id,user_id),
 CHECK(consent_type='TERMS' OR account_id IS NOT NULL), CHECK(expires_at IS NULL OR expires_at>agreed_at)
);
CREATE INDEX user_consent_scope ON user_consent(user_id,consent_type,account_id,status,expires_at);
-- T04
CREATE TABLE account_verification (
 verification_id uuid PRIMARY KEY, account_id uuid NOT NULL REFERENCES linked_account(account_id),
 check_type varchar(30) NOT NULL CHECK(check_type IN('OWNER','RECEIVE','PRODUCT','LIMIT')),
 result varchar(20) NOT NULL CHECK(result IN('PASS','FAIL','UNKNOWN')),
 provider_check_ref varchar(150) CHECK(provider_check_ref IS NULL OR provider_check_ref LIKE 'mock:%'), reason_code varchar(60),
 checked_at timestamptz NOT NULL, valid_until timestamptz, CHECK(valid_until IS NULL OR valid_until>=checked_at)
);
CREATE INDEX account_verification_recent ON account_verification(account_id,check_type,checked_at DESC);
-- T05: APPROVED means actual authorization or original art, not an assumed IP license.
CREATE TABLE media_asset (
 asset_id uuid PRIMARY KEY, storage_key varchar(300) NOT NULL UNIQUE, mime_type varchar(50) NOT NULL,
 rights_status varchar(20) NOT NULL CHECK(rights_status IN('PENDING','APPROVED','BLOCKED','EXPIRED')),
 rights_ref varchar(200), rights_expires_at timestamptz, created_at timestamptz NOT NULL DEFAULT now()
);
-- T06
CREATE TABLE rarity (rarity_id uuid PRIMARY KEY,code varchar(30) NOT NULL UNIQUE,label varchar(50) NOT NULL,sort_order integer NOT NULL);
-- T07
CREATE TABLE card_catalog (
 card_id uuid PRIMARY KEY,card_code varchar(60) NOT NULL UNIQUE,name varchar(120) NOT NULL,
 rarity_id uuid NOT NULL REFERENCES rarity(rarity_id),asset_id uuid NOT NULL REFERENCES media_asset(asset_id),
 status varchar(20) NOT NULL CHECK(status IN('DRAFT','ACTIVE','INACTIVE')),created_at timestamptz NOT NULL DEFAULT now()
);
-- T08
CREATE TABLE pack (
 pack_id uuid PRIMARY KEY,pack_code varchar(60) NOT NULL UNIQUE,
 status varchar(20) NOT NULL CHECK(status IN('DRAFT','LIVE','PAUSED','ENDED')),sort_order integer NOT NULL,created_at timestamptz NOT NULL DEFAULT now()
);
-- T09
CREATE TABLE pack_version (
 pack_version_id uuid PRIMARY KEY,pack_id uuid NOT NULL REFERENCES pack(pack_id),version_no integer NOT NULL CHECK(version_no>0),
 title varchar(120) NOT NULL,amount_krw bigint NOT NULL CHECK(amount_krw>0),cover_asset_id uuid NOT NULL REFERENCES media_asset(asset_id),
 starts_at timestamptz NOT NULL,ends_at timestamptz,published_at timestamptz,created_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(pack_id,version_no),UNIQUE(pack_version_id,amount_krw),CHECK(ends_at IS NULL OR ends_at>starts_at)
);
-- T10: published pools immutable
CREATE TABLE pack_card_pool (
 pack_version_id uuid NOT NULL REFERENCES pack_version(pack_version_id),card_id uuid NOT NULL REFERENCES card_catalog(card_id),
 weight numeric(18,6) NOT NULL CHECK(weight>0),card_name_snapshot varchar(120) NOT NULL,rarity_label_snapshot varchar(50) NOT NULL,
 asset_id_snapshot uuid NOT NULL REFERENCES media_asset(asset_id),PRIMARY KEY(pack_version_id,card_id)
);
-- T11
CREATE TABLE home_feature (
 feature_id uuid PRIMARY KEY,pack_id uuid NOT NULL REFERENCES pack(pack_id),starts_at timestamptz NOT NULL,ends_at timestamptz,
 priority integer NOT NULL,CHECK(ends_at IS NULL OR ends_at>starts_at)
);
-- T12: canonicalization is application-owned; SHA-256 bytes.
CREATE TABLE opening (
 opening_id uuid PRIMARY KEY,user_id uuid NOT NULL REFERENCES app_user(user_id),pack_version_id uuid NOT NULL,
 source_account_id uuid NOT NULL,source_role varchar(20) NOT NULL DEFAULT 'WITHDRAWAL' CHECK(source_role='WITHDRAWAL'),
 target_account_id uuid NOT NULL,target_role varchar(20) NOT NULL DEFAULT 'SAVINGS' CHECK(target_role='SAVINGS'),
 source_display_snapshot varchar(100) NOT NULL,target_display_snapshot varchar(100) NOT NULL,
 amount_krw bigint NOT NULL CHECK(amount_krw>0),mode varchar(10) NOT NULL DEFAULT 'MOCK' CHECK(mode='MOCK'),
 status varchar(25) NOT NULL DEFAULT 'CREATED' CHECK(status IN('CREATED','REQUESTED','PROCESSING','UNKNOWN','FAILED','TRANSFER_SUCCEEDED','GRANTED','REVEALED','REVERSED')),
 client_request_id uuid NOT NULL,request_payload_hash bytea NOT NULL CHECK(octet_length(request_payload_hash)=32),
 idempotency_key varchar(120) NOT NULL UNIQUE,version bigint NOT NULL DEFAULT 0 CHECK(version>=0),
 created_at timestamptz NOT NULL DEFAULT now(),transfer_succeeded_at timestamptz,revealed_at timestamptz,
 UNIQUE(user_id,client_request_id),UNIQUE(opening_id,user_id,pack_version_id),
 FOREIGN KEY(pack_version_id,amount_krw) REFERENCES pack_version(pack_version_id,amount_krw),
 FOREIGN KEY(source_account_id,user_id,source_role) REFERENCES linked_account(account_id,user_id,account_role),
 FOREIGN KEY(target_account_id,user_id,target_role) REFERENCES linked_account(account_id,user_id,account_role),CHECK(source_account_id<>target_account_id)
);
CREATE INDEX opening_user_recent ON opening(user_id,created_at DESC);
CREATE INDEX opening_pending ON opening(status,created_at);
-- Only unresolved finance blocks next saving. Map violation to 409 OPENING_IN_PROGRESS.
CREATE UNIQUE INDEX opening_one_financial_in_flight ON opening(user_id) WHERE status IN('CREATED','REQUESTED','PROCESSING','UNKNOWN');
-- T13
CREATE TABLE transfer (
 transfer_id uuid PRIMARY KEY,opening_id uuid NOT NULL UNIQUE REFERENCES opening(opening_id),
 provider_code varchar(40) NOT NULL DEFAULT 'MOCK' CHECK(provider_code='MOCK'),provider_idempotency_key varchar(150) NOT NULL,
 provider_transfer_ref varchar(150),route_type varchar(30) NOT NULL CHECK(route_type IN('DIRECT','VIA_OPERATOR','UNKNOWN')),
 status varchar(30) NOT NULL DEFAULT 'READY' CHECK(status IN('READY','REQUESTED','PROCESSING','UNKNOWN','DEBIT_ONLY','FAILED','SUCCEEDED','REVERSED')),
 failure_code varchar(60),version bigint NOT NULL DEFAULT 0 CHECK(version>=0),requested_at timestamptz,finalized_at timestamptz,
 UNIQUE(provider_code,provider_idempotency_key),UNIQUE(transfer_id,opening_id),UNIQUE(transfer_id,provider_code)
);
CREATE UNIQUE INDEX transfer_provider_ref ON transfer(provider_code,provider_transfer_ref) WHERE provider_transfer_ref IS NOT NULL;
-- T14
CREATE TABLE transfer_leg (
 leg_id uuid PRIMARY KEY,transfer_id uuid NOT NULL REFERENCES transfer(transfer_id),leg_no integer NOT NULL CHECK(leg_no>0),
 leg_type varchar(25) NOT NULL CHECK(leg_type IN('DEBIT','CREDIT','RETURN','DIRECT')),provider_leg_ref varchar(150),
 status varchar(25) NOT NULL CHECK(status IN('READY','REQUESTED','UNKNOWN','FAILED','SUCCEEDED')),
 amount_krw bigint NOT NULL CHECK(amount_krw>0),finalized_at timestamptz,UNIQUE(transfer_id,leg_no)
);
-- T15: append-only normalized data, stable dedup even without provider event ID.
CREATE TABLE transfer_event (
 event_id uuid PRIMARY KEY,transfer_id uuid NOT NULL,provider_code varchar(40) NOT NULL DEFAULT 'MOCK' CHECK(provider_code='MOCK'),
 provider_event_ref varchar(150),dedup_key varchar(200) NOT NULL,event_type varchar(50) NOT NULL,
 normalized_status varchar(25) NOT NULL CHECK(normalized_status IN('READY','REQUESTED','PROCESSING','UNKNOWN','DEBIT_ONLY','FAILED','SUCCEEDED','REVERSED')),
 reason_code varchar(60),occurred_at timestamptz NOT NULL,received_at timestamptz NOT NULL DEFAULT now(),
 FOREIGN KEY(transfer_id,provider_code) REFERENCES transfer(transfer_id,provider_code),UNIQUE(transfer_id,dedup_key)
);
CREATE UNIQUE INDEX transfer_event_provider_ref ON transfer_event(provider_code,provider_event_ref) WHERE provider_event_ref IS NOT NULL;
-- T21 before T16: committed draw survives grant write retry.
CREATE TABLE card_draw_result (
 draw_id uuid PRIMARY KEY,opening_id uuid NOT NULL UNIQUE,user_id uuid NOT NULL,pack_version_id uuid NOT NULL,card_id uuid NOT NULL,
 card_name_snapshot varchar(120) NOT NULL,rarity_label_snapshot varchar(50) NOT NULL,asset_id_snapshot uuid NOT NULL REFERENCES media_asset(asset_id),
 algorithm_version varchar(40) NOT NULL,selected_at timestamptz NOT NULL DEFAULT now(),
 FOREIGN KEY(opening_id,user_id,pack_version_id) REFERENCES opening(opening_id,user_id,pack_version_id),
 FOREIGN KEY(pack_version_id,card_id) REFERENCES pack_card_pool(pack_version_id,card_id),UNIQUE(draw_id,opening_id,user_id,pack_version_id,card_id)
);
-- T16
CREATE TABLE card_grant (
 grant_id uuid PRIMARY KEY,opening_id uuid NOT NULL UNIQUE,user_id uuid NOT NULL,card_id uuid NOT NULL,draw_id uuid NOT NULL UNIQUE,
 card_name_snapshot varchar(120) NOT NULL,rarity_label_snapshot varchar(50) NOT NULL,asset_id_snapshot uuid NOT NULL REFERENCES media_asset(asset_id),
 pack_version_id uuid NOT NULL,granted_at timestamptz NOT NULL DEFAULT now(),status varchar(20) NOT NULL DEFAULT 'ACTIVE' CHECK(status IN('ACTIVE','REVOKED')),
 revoked_at timestamptz,FOREIGN KEY(opening_id,user_id,pack_version_id) REFERENCES opening(opening_id,user_id,pack_version_id),
 FOREIGN KEY(draw_id,opening_id,user_id,pack_version_id,card_id) REFERENCES card_draw_result(draw_id,opening_id,user_id,pack_version_id,card_id),
 CHECK((status='ACTIVE' AND revoked_at IS NULL) OR(status='REVOKED' AND revoked_at IS NOT NULL))
);
CREATE INDEX card_grant_collection ON card_grant(user_id,card_id) WHERE status='ACTIVE';
CREATE INDEX card_grant_recent ON card_grant(user_id,granted_at DESC);
-- T17
CREATE TABLE reconciliation_case (
 case_id uuid PRIMARY KEY,opening_id uuid NOT NULL REFERENCES opening(opening_id),transfer_id uuid,
 case_type varchar(40) NOT NULL CHECK(case_type IN('UNKNOWN_TRANSFER','DEBIT_ONLY','MISSING_GRANT','REVERSAL','EVENT_CONFLICT')),
 status varchar(25) NOT NULL CHECK(status IN('OPEN','INVESTIGATING','RESOLVED')),details_code varchar(80),
 opened_at timestamptz NOT NULL DEFAULT now(),resolved_at timestamptz,
 FOREIGN KEY(transfer_id,opening_id) REFERENCES transfer(transfer_id,opening_id),CHECK((status='RESOLVED')=(resolved_at IS NOT NULL))
);
CREATE UNIQUE INDEX reconciliation_one_unresolved ON reconciliation_case(opening_id,case_type) WHERE status IN('OPEN','INVESTIGATING');
-- T18
CREATE TABLE admin_user (
 admin_id uuid PRIMARY KEY,identity_ref varchar(150) NOT NULL UNIQUE CHECK(identity_ref LIKE 'mock:%'),
 role varchar(30) NOT NULL CHECK(role IN('CONTENT','SUPPORT','FINANCE')),
 status varchar(20) NOT NULL CHECK(status IN('ACTIVE','LOCKED','DISABLED')),created_at timestamptz NOT NULL DEFAULT now()
);
-- T19
CREATE TABLE admin_audit (
 audit_id uuid PRIMARY KEY,admin_id uuid NOT NULL REFERENCES admin_user(admin_id),action varchar(60) NOT NULL,
 target_type varchar(40) NOT NULL CHECK(target_type IN('PACK','CARD','OPENING','CASE')),target_id uuid NOT NULL,
 reason varchar(500) NOT NULL CHECK(length(trim(reason))>0),occurred_at timestamptz NOT NULL DEFAULT now()
);
-- T20: authoritative state read by workers, no raw banking data.
CREATE TABLE provider_outbox (
 outbox_id uuid PRIMARY KEY,opening_id uuid NOT NULL REFERENCES opening(opening_id),transfer_id uuid,
 task_type varchar(20) NOT NULL CHECK(task_type IN('SUBMIT','STATUS_QUERY','GRANT')),task_key varchar(200) NOT NULL UNIQUE,
 status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK(status IN('PENDING','CLAIMED','DONE','FAILED')),
 attempt_count integer NOT NULL DEFAULT 0 CHECK(attempt_count>=0),next_attempt_at timestamptz NOT NULL DEFAULT now(),
 claim_token uuid,claimed_until timestamptz,last_error_code varchar(60),created_at timestamptz NOT NULL DEFAULT now(),completed_at timestamptz,
 FOREIGN KEY(transfer_id,opening_id) REFERENCES transfer(transfer_id,opening_id),CHECK(task_type='GRANT' OR transfer_id IS NOT NULL),
 CHECK((status='CLAIMED')=(claim_token IS NOT NULL AND claimed_until IS NOT NULL)),CHECK(status<>'DONE' OR completed_at IS NOT NULL)
);
CREATE INDEX provider_outbox_due ON provider_outbox(next_attempt_at) WHERE status='PENDING';

CREATE FUNCTION reject_mutation() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN RAISE EXCEPTION '% is append-only; % forbidden',TG_TABLE_NAME,TG_OP USING ERRCODE='23514'; END $$;
CREATE TRIGGER transfer_event_append_only BEFORE UPDATE OR DELETE ON transfer_event FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER draw_append_only BEFORE UPDATE OR DELETE ON card_draw_result FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER audit_append_only BEFORE UPDATE OR DELETE ON admin_audit FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER opening_no_delete BEFORE DELETE ON opening FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER transfer_no_delete BEFORE DELETE ON transfer FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER grant_no_delete BEFORE DELETE ON card_grant FOR EACH ROW EXECUTE FUNCTION reject_mutation();

CREATE FUNCTION protect_pack_version() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
BEGIN
 IF TG_OP<>'INSERT' AND OLD.published_at IS NOT NULL THEN RAISE EXCEPTION 'published pack_version immutable' USING ERRCODE='23514'; END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; END IF;
 IF NEW.published_at IS NOT NULL THEN
  PERFORM 1 FROM pack WHERE pack_id=NEW.pack_id FOR UPDATE;
  IF EXISTS(SELECT 1 FROM pack_version p WHERE p.pack_id=NEW.pack_id AND p.pack_version_id<>NEW.pack_version_id AND p.published_at IS NOT NULL
   AND tstzrange(p.starts_at,p.ends_at,'[)') && tstzrange(NEW.starts_at,NEW.ends_at,'[)')) THEN RAISE EXCEPTION 'published pack periods overlap' USING ERRCODE='23514'; END IF;
  IF NOT EXISTS(SELECT 1 FROM pack_card_pool WHERE pack_version_id=NEW.pack_version_id) THEN RAISE EXCEPTION 'pack pool empty; create draft and pool before publication' USING ERRCODE='23514'; END IF;
  IF NOT EXISTS(SELECT 1 FROM media_asset WHERE asset_id=NEW.cover_asset_id AND rights_status='APPROVED' AND(rights_expires_at IS NULL OR rights_expires_at>now()))
   OR EXISTS(SELECT 1 FROM pack_card_pool c JOIN media_asset a ON a.asset_id=c.asset_id_snapshot WHERE c.pack_version_id=NEW.pack_version_id
    AND(a.rights_status<>'APPROVED' OR(a.rights_expires_at IS NOT NULL AND a.rights_expires_at<=now()))) THEN RAISE EXCEPTION 'image permission invalid at publication' USING ERRCODE='23514'; END IF;
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER pack_version_frozen BEFORE INSERT OR UPDATE OR DELETE ON pack_version FOR EACH ROW EXECUTE FUNCTION protect_pack_version();

CREATE FUNCTION protect_pool() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE v uuid; pub timestamptz;
BEGIN
 IF TG_OP='UPDATE' AND NEW.pack_version_id<>OLD.pack_version_id THEN RAISE EXCEPTION 'moving pool rows forbidden' USING ERRCODE='23514'; END IF;
 v:=CASE WHEN TG_OP='DELETE' THEN OLD.pack_version_id ELSE NEW.pack_version_id END;
 SELECT published_at INTO pub FROM pack_version WHERE pack_version_id=v FOR UPDATE;
 IF pub IS NOT NULL THEN RAISE EXCEPTION 'published pool immutable' USING ERRCODE='23514'; END IF;
 IF TG_OP='DELETE' THEN RETURN OLD; END IF; RETURN NEW;
END $$;
CREATE TRIGGER pack_pool_frozen BEFORE INSERT OR UPDATE OR DELETE ON pack_card_pool FOR EACH ROW EXECUTE FUNCTION protect_pool();

-- Application must also use CAS/version or SELECT FOR UPDATE. Contradictory final events -> case.
CREATE FUNCTION protect_transfer() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE allowed boolean;
BEGIN
 IF ROW(NEW.transfer_id,NEW.opening_id,NEW.provider_code,NEW.provider_idempotency_key) IS DISTINCT FROM ROW(OLD.transfer_id,OLD.opening_id,OLD.provider_code,OLD.provider_idempotency_key) THEN RAISE EXCEPTION 'transfer identity immutable' USING ERRCODE='23514'; END IF;
 IF OLD.provider_transfer_ref IS NOT NULL AND NEW.provider_transfer_ref IS DISTINCT FROM OLD.provider_transfer_ref THEN RAISE EXCEPTION 'provider transfer reference immutable once set' USING ERRCODE='23514'; END IF;
 allowed:=NEW.status=OLD.status OR CASE OLD.status
 WHEN 'READY' THEN NEW.status IN('REQUESTED','FAILED')
 WHEN 'REQUESTED' THEN NEW.status IN('PROCESSING','UNKNOWN','DEBIT_ONLY','FAILED','SUCCEEDED','REVERSED')
 WHEN 'PROCESSING' THEN NEW.status IN('UNKNOWN','DEBIT_ONLY','FAILED','SUCCEEDED','REVERSED')
 WHEN 'UNKNOWN' THEN NEW.status IN('DEBIT_ONLY','FAILED','SUCCEEDED','REVERSED')
 WHEN 'DEBIT_ONLY' THEN NEW.status IN('SUCCEEDED','REVERSED')
 WHEN 'SUCCEEDED' THEN NEW.status='REVERSED' ELSE false END;
 IF NOT allowed THEN RAISE EXCEPTION 'invalid transfer transition % -> %',OLD.status,NEW.status USING ERRCODE='23514'; END IF;
 NEW.version:=OLD.version+1; RETURN NEW;
END $$;
CREATE TRIGGER transfer_state_guard BEFORE UPDATE ON transfer FOR EACH ROW EXECUTE FUNCTION protect_transfer();

CREATE FUNCTION protect_opening() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE allowed boolean;
BEGIN
 IF ROW(NEW.opening_id,NEW.user_id,NEW.pack_version_id,NEW.source_account_id,NEW.target_account_id,NEW.source_display_snapshot,NEW.target_display_snapshot,NEW.amount_krw,NEW.mode,NEW.client_request_id,NEW.request_payload_hash,NEW.idempotency_key,NEW.created_at)
 IS DISTINCT FROM ROW(OLD.opening_id,OLD.user_id,OLD.pack_version_id,OLD.source_account_id,OLD.target_account_id,OLD.source_display_snapshot,OLD.target_display_snapshot,OLD.amount_krw,OLD.mode,OLD.client_request_id,OLD.request_payload_hash,OLD.idempotency_key,OLD.created_at) THEN RAISE EXCEPTION 'opening request snapshot immutable' USING ERRCODE='23514'; END IF;
 IF OLD.transfer_succeeded_at IS NOT NULL AND NEW.transfer_succeeded_at IS DISTINCT FROM OLD.transfer_succeeded_at THEN RAISE EXCEPTION 'success timestamp immutable' USING ERRCODE='23514'; END IF;
 allowed:=NEW.status=OLD.status OR CASE OLD.status
 WHEN 'CREATED' THEN NEW.status IN('REQUESTED','FAILED')
 WHEN 'REQUESTED' THEN NEW.status IN('PROCESSING','UNKNOWN','FAILED','TRANSFER_SUCCEEDED','REVERSED')
 WHEN 'PROCESSING' THEN NEW.status IN('UNKNOWN','FAILED','TRANSFER_SUCCEEDED','REVERSED')
 WHEN 'UNKNOWN' THEN NEW.status IN('FAILED','TRANSFER_SUCCEEDED','REVERSED')
 WHEN 'TRANSFER_SUCCEEDED' THEN NEW.status IN('GRANTED','REVERSED')
 WHEN 'GRANTED' THEN NEW.status IN('REVEALED','REVERSED')
 WHEN 'REVEALED' THEN NEW.status='REVERSED' ELSE false END;
 IF NOT allowed THEN RAISE EXCEPTION 'invalid opening transition % -> %',OLD.status,NEW.status USING ERRCODE='23514'; END IF;
 NEW.version:=OLD.version+1; RETURN NEW;
END $$;
CREATE TRIGGER opening_state_guard BEFORE UPDATE ON opening FOR EACH ROW EXECUTE FUNCTION protect_opening();

CREATE FUNCTION prepare_draw() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE st varchar(25); pool pack_card_pool%ROWTYPE;
BEGIN
 SELECT status INTO st FROM opening WHERE opening_id=NEW.opening_id FOR UPDATE;
 IF st<>'TRANSFER_SUCCEEDED' OR NOT EXISTS(SELECT 1 FROM transfer WHERE opening_id=NEW.opening_id AND status='SUCCEEDED') THEN RAISE EXCEPTION 'draw requires confirmed destination success' USING ERRCODE='23514'; END IF;
 SELECT * INTO STRICT pool FROM pack_card_pool WHERE pack_version_id=NEW.pack_version_id AND card_id=NEW.card_id;
 NEW.card_name_snapshot:=pool.card_name_snapshot; NEW.rarity_label_snapshot:=pool.rarity_label_snapshot; NEW.asset_id_snapshot:=pool.asset_id_snapshot; RETURN NEW;
END $$;
CREATE TRIGGER draw_requires_success BEFORE INSERT ON card_draw_result FOR EACH ROW EXECUTE FUNCTION prepare_draw();

CREATE FUNCTION protect_grant() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE d card_draw_result%ROWTYPE; st varchar(25);
BEGIN
 IF TG_OP='UPDATE' THEN
  IF(to_jsonb(NEW)-'status'-'revoked_at') IS DISTINCT FROM(to_jsonb(OLD)-'status'-'revoked_at') OR(OLD.status='REVOKED' AND NEW IS DISTINCT FROM OLD) THEN RAISE EXCEPTION 'grant is immutable except one-way revocation' USING ERRCODE='23514'; END IF;
  RETURN NEW;
 END IF;
 SELECT status INTO st FROM opening WHERE opening_id=NEW.opening_id FOR UPDATE;
 IF st<>'TRANSFER_SUCCEEDED' OR NOT EXISTS(SELECT 1 FROM transfer WHERE opening_id=NEW.opening_id AND status='SUCCEEDED') THEN RAISE EXCEPTION 'grant requires confirmed destination success' USING ERRCODE='23514'; END IF;
 SELECT * INTO STRICT d FROM card_draw_result WHERE draw_id=NEW.draw_id;
 NEW.card_name_snapshot:=d.card_name_snapshot; NEW.rarity_label_snapshot:=d.rarity_label_snapshot; NEW.asset_id_snapshot:=d.asset_id_snapshot; RETURN NEW;
END $$;
CREATE TRIGGER grant_immutable_result BEFORE INSERT OR UPDATE ON card_grant FOR EACH ROW EXECUTE FUNCTION protect_grant();

CREATE FUNCTION check_opening_consistency() RETURNS trigger LANGUAGE plpgsql SET search_path=oripa_mock,pg_catalog AS $$
DECLARE oid uuid; os varchar(25); ts varchar(30); gs varchar(20); succeeded timestamptz;
BEGIN
 oid:=NEW.opening_id;
 SELECT status,transfer_succeeded_at INTO os,succeeded FROM opening WHERE opening_id=oid;
 SELECT status INTO ts FROM transfer WHERE opening_id=oid;
 SELECT status INTO gs FROM card_grant WHERE opening_id=oid;
 IF ts IS NULL THEN RAISE EXCEPTION 'opening requires one transfer at commit' USING ERRCODE='23514'; END IF;
 IF(os='CREATED' AND ts<>'READY') OR(os='REQUESTED' AND ts<>'REQUESTED') OR(os='PROCESSING' AND ts<>'PROCESSING')
 OR(os='UNKNOWN' AND ts NOT IN('UNKNOWN','DEBIT_ONLY')) OR(os='FAILED' AND ts<>'FAILED')
 OR(os IN('TRANSFER_SUCCEEDED','GRANTED','REVEALED') AND ts<>'SUCCEEDED') OR(os='REVERSED' AND ts<>'REVERSED') THEN RAISE EXCEPTION 'opening/transfer status mismatch at commit' USING ERRCODE='23514'; END IF;
 IF os IN('TRANSFER_SUCCEEDED','GRANTED','REVEALED') AND succeeded IS NULL THEN RAISE EXCEPTION 'confirmed success requires timestamp' USING ERRCODE='23514'; END IF;
 IF(os IN('GRANTED','REVEALED') AND gs IS DISTINCT FROM 'ACTIVE') OR(gs='ACTIVE' AND os NOT IN('GRANTED','REVEALED'))
 OR(os='REVERSED' AND gs='ACTIVE') OR(gs='REVOKED' AND os<>'REVERSED') THEN RAISE EXCEPTION 'opening/grant status mismatch at commit' USING ERRCODE='23514'; END IF;
 RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER opening_consistent AFTER INSERT OR UPDATE ON opening DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_opening_consistency();
CREATE CONSTRAINT TRIGGER transfer_consistent AFTER INSERT OR UPDATE ON transfer DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_opening_consistency();
CREATE CONSTRAINT TRIGGER grant_consistent AFTER INSERT OR UPDATE ON card_grant DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_opening_consistency();

-- Service protocol (NOT provided just by this DDL):
-- 1 authenticated identity; lock accounts/pack; revalidate status/ownership/role/consent,
--   publication period/rights/deposit capability; dedup user+key before in-flight guard.
-- 2 atomic opening CREATED + transfer READY + SUBMIT outbox.
-- 3 worker SKIP LOCKED lease with claim_token; REQUESTED before Mock call, no network
--   held in DB transaction. Lookup same provider key first after uncertain acceptance.
--   UNKNOWN/DEBIT_ONLY must never fresh SUBMIT; both map opening UNKNOWN.
--   DEBIT_ONLY -> SUCCEEDED or proven REVERSED only, never FAILED.
-- 4 lock opening then transfer; insert dedup event; validate transition/evidence;
--   update both + schedule GRANT. Timeout never implies final failure.
-- 5 commit unique fixed draw from immutable pool. Reuse on retry.
-- 6 lock opening; recheck SUCCEEDED; grant + opening GRANTED + task DONE atomically.
-- 7 confirmed reversal: same locks, transfer/opening REVERSED + grant REVOKED atomic.
-- 8 sum only SUCCEEDED by immutable receipt-success time; KST bounds -> UTC.
-- No mixed MOCK/LIVE metrics. Reconciliation timings and auth are application contracts.
