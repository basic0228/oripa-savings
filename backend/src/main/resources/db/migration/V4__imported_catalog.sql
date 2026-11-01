SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Local inspection catalog only. No connection to financial pack_version/card_grant.
-- Immutable snapshots preserve source variants and permit pointer-only rollback.
CREATE TABLE catalog_snapshot (
 snapshot_id uuid PRIMARY KEY,
 source_hash varchar(64) NOT NULL UNIQUE CHECK(source_hash ~ '^[0-9a-f]{64}$'),
 source_system varchar(40) NOT NULL CHECK(source_system='TRADING_CARD_MANAGER'),
 previous_snapshot_id uuid REFERENCES catalog_snapshot(snapshot_id),
 created_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE catalog_current (
 singleton boolean PRIMARY KEY DEFAULT true CHECK(singleton),
 snapshot_id uuid REFERENCES catalog_snapshot(snapshot_id)
);
INSERT INTO catalog_current(singleton) VALUES(true);
CREATE TABLE catalog_series (
 snapshot_id uuid NOT NULL REFERENCES catalog_snapshot(snapshot_id),
 id uuid NOT NULL, source_record_id bigint NOT NULL, name text NOT NULL, payload jsonb NOT NULL,
 PRIMARY KEY(snapshot_id,id), UNIQUE(snapshot_id,source_record_id)
);
CREATE TABLE catalog_box (
 snapshot_id uuid NOT NULL REFERENCES catalog_snapshot(snapshot_id),
 id uuid NOT NULL, source_record_id bigint NOT NULL, series_id uuid NOT NULL,
 name text NOT NULL, payload jsonb NOT NULL,
 PRIMARY KEY(snapshot_id,id), UNIQUE(snapshot_id,source_record_id),
 FOREIGN KEY(snapshot_id,series_id) REFERENCES catalog_series(snapshot_id,id)
);
CREATE TABLE catalog_card (
 snapshot_id uuid NOT NULL REFERENCES catalog_snapshot(snapshot_id),
 id uuid NOT NULL, source_record_id bigint NOT NULL,
 source_provider text NOT NULL, source_external_id text,
 name text NOT NULL, language text, original_rarity text, card_number text,
 rights_status varchar(20) NOT NULL DEFAULT 'PENDING' CHECK(rights_status='PENDING'),
 payload jsonb NOT NULL,
 PRIMARY KEY(snapshot_id,id), UNIQUE(snapshot_id,source_record_id)
);
CREATE INDEX catalog_card_filter ON catalog_card(snapshot_id,language,original_rarity,source_record_id);
CREATE INDEX catalog_card_origin ON catalog_card(snapshot_id,source_provider,source_external_id);
CREATE TABLE catalog_pack (
 snapshot_id uuid NOT NULL REFERENCES catalog_snapshot(snapshot_id),
 id uuid NOT NULL, source_record_id bigint NOT NULL, box_id uuid NOT NULL,
 name text NOT NULL, payload jsonb NOT NULL,
 PRIMARY KEY(snapshot_id,id), UNIQUE(snapshot_id,source_record_id),
 FOREIGN KEY(snapshot_id,box_id) REFERENCES catalog_box(snapshot_id,id)
);
CREATE TABLE catalog_inclusion (
 snapshot_id uuid NOT NULL REFERENCES catalog_snapshot(snapshot_id),
 source_record_id bigint NOT NULL, card_id uuid NOT NULL, box_id uuid NOT NULL,
 payload jsonb NOT NULL,
 PRIMARY KEY(snapshot_id,source_record_id),
 UNIQUE(snapshot_id,card_id,box_id),
 FOREIGN KEY(snapshot_id,card_id) REFERENCES catalog_card(snapshot_id,id),
 FOREIGN KEY(snapshot_id,box_id) REFERENCES catalog_box(snapshot_id,id)
);
CREATE INDEX catalog_inclusion_box ON catalog_inclusion(snapshot_id,box_id,card_id);
CREATE TRIGGER catalog_snapshot_frozen BEFORE UPDATE OR DELETE ON catalog_snapshot FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER catalog_series_frozen BEFORE UPDATE OR DELETE ON catalog_series FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER catalog_box_frozen BEFORE UPDATE OR DELETE ON catalog_box FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER catalog_card_frozen BEFORE UPDATE OR DELETE ON catalog_card FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER catalog_pack_frozen BEFORE UPDATE OR DELETE ON catalog_pack FOR EACH ROW EXECUTE FUNCTION reject_mutation();
CREATE TRIGGER catalog_inclusion_frozen BEFORE UPDATE OR DELETE ON catalog_inclusion FOR EACH ROW EXECUTE FUNCTION reject_mutation();
