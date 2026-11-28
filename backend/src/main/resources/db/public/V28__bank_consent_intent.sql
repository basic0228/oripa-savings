SET LOCAL search_path TO oripa_mock,pg_catalog;
ALTER TABLE bank_link_intent ADD COLUMN consent_account_id uuid;
