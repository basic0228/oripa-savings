SET LOCAL search_path TO oripa_mock,pg_catalog;
-- T22: persistent simulator, not a banking connection. No account/credential payload.
CREATE TABLE mock_provider_transfer (
 provider_key varchar(150) PRIMARY KEY CHECK(provider_key LIKE 'mock:%'),
 transfer_id uuid NOT NULL UNIQUE REFERENCES transfer(transfer_id),
 scenario varchar(40) NOT NULL,
 status varchar(30) NOT NULL CHECK(status IN('PROCESSING','UNKNOWN','DEBIT_ONLY','FAILED','SUCCEEDED','REVERSED')),
 receipt_confirmed_at timestamptz,
 submitted_at timestamptz NOT NULL DEFAULT now(),
 submissions integer NOT NULL DEFAULT 1 CHECK(submissions=1),
 event_version bigint NOT NULL DEFAULT 0,
 CHECK(status<>'SUCCEEDED' OR receipt_confirmed_at IS NOT NULL)
);
ALTER TABLE opening ADD COLUMN mock_scenario varchar(40) NOT NULL DEFAULT 'SUCCESS';
ALTER TABLE opening ADD COLUMN mock_grant_failure_consumed boolean NOT NULL DEFAULT false;
CREATE TABLE mock_control (
 user_id uuid PRIMARY KEY REFERENCES app_user(user_id),
 fixture_event_code varchar(40) NOT NULL DEFAULT 'SUCCESS'
 CHECK(fixture_event_code IN('SUCCESS','INSUFFICIENT_FUNDS','RECIPIENT_REJECTED','TIMEOUT_THEN_SUCCESS','DEBIT_ONLY','GRANT_WRITE_FAILURE','UNKNOWN'))
);
ALTER TABLE card_catalog ADD COLUMN shape varchar(20) NOT NULL DEFAULT 'orbit';
ALTER TABLE card_catalog ADD COLUMN color varchar(10) NOT NULL DEFAULT '#6b81cc';
ALTER TABLE pack_version ADD COLUMN description varchar(300) NOT NULL DEFAULT '';
ALTER TABLE pack_version ADD COLUMN color varchar(10) NOT NULL DEFAULT '#c8d6f3';

INSERT INTO app_user(user_id,identity_ref,status) VALUES ('00000000-0000-4000-8000-000000000001','mock:local-demo','ACTIVE');
INSERT INTO mock_control(user_id) VALUES ('00000000-0000-4000-8000-000000000001');
INSERT INTO linked_account(account_id,user_id,account_role,bank_code,account_type,product_name,account_mask,provider_account_ref,owner_verified,deposit_capability,receive_eligibility,link_status)
VALUES
 ('40000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000001','WITHDRAWAL','MOCK001','DEMAND','가상 생활 계좌','가상 **** 1001','mock:source-1',true,'ELIGIBLE','PASS','ACTIVE'),
 ('40000000-0000-4000-8000-000000000002','00000000-0000-4000-8000-000000000001','SAVINGS','MOCK001','FREE_INSTALLMENT_SAVINGS','가상 자유적립식 저축','가상 **** 2001','mock:target-1',true,'ELIGIBLE','PASS','ACTIVE'),
 ('40000000-0000-4000-8000-000000000003','00000000-0000-4000-8000-000000000001','SAVINGS','MOCK001','FREE_INSTALLMENT_SAVINGS','납입 가능성 미확정 샘플','가상 **** 2002','mock:unknown-1',true,'UNKNOWN','UNKNOWN','EXPIRED');
INSERT INTO user_consent(consent_id,user_id,consent_type,account_id,document_version,provider_consent_ref,status,agreed_at,expires_at)
SELECT md5(a.account_id::text||c.type)::uuid,a.user_id,c.type,a.account_id,'mock-v1','mock:consent-'||a.account_id||c.type,'ACTIVE',now(),now()+interval '30 days'
FROM linked_account a CROSS JOIN (VALUES('ACCOUNT_LINK'),('TRANSFER'))c(type);
INSERT INTO user_consent(consent_id,user_id,consent_type,document_version,status,agreed_at)
VALUES('90000000-0000-4000-8000-000000000001','00000000-0000-4000-8000-000000000001','TERMS','mock-v1','ACTIVE',now());
INSERT INTO rarity(rarity_id,code,label,sort_order) VALUES
 ('60000000-0000-4000-8000-000000000001','N','N',1),('60000000-0000-4000-8000-000000000002','R','R',2),('60000000-0000-4000-8000-000000000003','SR','SR',3);
INSERT INTO media_asset(asset_id,storage_key,mime_type,rights_status,rights_ref)
VALUES ('50000000-0000-4000-8000-000000000001','own:geometry-orbit','image/svg+xml','APPROVED','own original CSS/SVG demo artwork'),
 ('50000000-0000-4000-8000-000000000002','own:geometry-prism','image/svg+xml','APPROVED','own original CSS/SVG demo artwork'),
 ('50000000-0000-4000-8000-000000000003','own:geometry-bloom','image/svg+xml','APPROVED','own original CSS/SVG demo artwork');
INSERT INTO card_catalog(card_id,card_code,name,rarity_id,asset_id,status,shape,color) VALUES
 ('10000000-0000-4000-8000-000000000001','GEO-1','고요한 궤도','60000000-0000-4000-8000-000000000001','50000000-0000-4000-8000-000000000001','ACTIVE','orbit','#6b81cc'),
 ('10000000-0000-4000-8000-000000000002','GEO-2','새벽의 프리즘','60000000-0000-4000-8000-000000000002','50000000-0000-4000-8000-000000000002','ACTIVE','prism','#e78a56'),
 ('10000000-0000-4000-8000-000000000003','GEO-3','빛의 정원','60000000-0000-4000-8000-000000000003','50000000-0000-4000-8000-000000000003','ACTIVE','bloom','#84a484');
INSERT INTO pack(pack_id,pack_code,status,sort_order) VALUES
 ('30000000-0000-4000-8000-000000000001','DEMO-1000','LIVE',1),('30000000-0000-4000-8000-000000000002','DEMO-5000','LIVE',2),('30000000-0000-4000-8000-000000000003','DEMO-10000','LIVE',3);
INSERT INTO pack_version(pack_version_id,pack_id,version_no,title,amount_krw,cover_asset_id,starts_at,description,color) VALUES
 ('20000000-0000-4000-8000-000000000001','30000000-0000-4000-8000-000000000001',1,'작은 시작',1000,'50000000-0000-4000-8000-000000000001','2026-01-01T00:00:00Z','하루의 작은 조각이 만드는 새로운 궤도','#c8d6f3'),
 ('20000000-0000-4000-8000-000000000002','30000000-0000-4000-8000-000000000002',1,'오늘의 조각',5000,'50000000-0000-4000-8000-000000000002','2026-01-01T00:00:00Z','차곡차곡 빛나는 일상의 작은 틈','#f0c8a8'),
 ('20000000-0000-4000-8000-000000000003','30000000-0000-4000-8000-000000000003',1,'자라는 마음',10000,'50000000-0000-4000-8000-000000000003','2026-01-01T00:00:00Z','조금 더 여유를, 더 풍성한 내일로','#cbddc6');
INSERT INTO pack_card_pool(pack_version_id,card_id,weight,card_name_snapshot,rarity_label_snapshot,asset_id_snapshot)
SELECT p.pack_version_id,c.card_id,1,c.name,r.label,c.asset_id FROM pack_version p CROSS JOIN card_catalog c JOIN rarity r ON r.rarity_id=c.rarity_id;
UPDATE pack_version SET published_at=now();
