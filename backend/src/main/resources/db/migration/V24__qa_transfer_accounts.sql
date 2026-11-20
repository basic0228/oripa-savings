SET LOCAL search_path TO oripa_mock,pg_catalog;
-- A QA operator seeds owned fixture accounts in disposable DB only; never auto-enroll.
CREATE TABLE qa_transfer_account (
  account_id uuid PRIMARY KEY REFERENCES linked_account(account_id)
);
CREATE TABLE qa_transfer_receipt (
  opening_id uuid PRIMARY KEY REFERENCES opening(opening_id),
  withdrawal_confirmed_at timestamptz NOT NULL,
  deposit_confirmed_at timestamptz NOT NULL
);
