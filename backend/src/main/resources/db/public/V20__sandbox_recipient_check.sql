SET LOCAL search_path TO oripa_mock, pg_catalog;
ALTER TABLE sandbox_bank_transfer ADD COLUMN recipient_check_required boolean NOT NULL DEFAULT false;
ALTER TABLE sandbox_bank_transfer ADD COLUMN recipient_checked boolean NOT NULL DEFAULT false;
ALTER TABLE sandbox_bank_transfer ADD COLUMN recipient_id varchar(20) UNIQUE;
COMMENT ON COLUMN sandbox_bank_transfer.recipient_check_required IS 'False preserves already accepted test jobs; new jobs opt in after all workers support recipient checks.';
