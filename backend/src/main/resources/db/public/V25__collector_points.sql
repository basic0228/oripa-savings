SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Existing grants remain unscored. The score is frozen at grant creation.
ALTER TABLE card_grant ADD COLUMN collector_points smallint
    CHECK (collector_points BETWEEN 1 AND 5);
