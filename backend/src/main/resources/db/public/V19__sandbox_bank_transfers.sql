SET LOCAL search_path TO oripa_mock, pg_catalog;
ALTER TABLE bank_link_account ADD COLUMN transfer_agreed boolean NOT NULL DEFAULT false;
CREATE TABLE sandbox_bank_transfer (
 opening_id uuid PRIMARY KEY REFERENCES opening(opening_id),
 user_id uuid NOT NULL REFERENCES app_user(user_id),
 source_bank_id uuid NOT NULL,
 target_bank_id uuid NOT NULL,
 connection_id uuid NOT NULL,
 credential_version bigint NOT NULL,
 profile_generation bigint NOT NULL,
 credential_fingerprint varchar(128) NOT NULL,
 withdrawal_id varchar(20) NOT NULL UNIQUE,
 deposit_id varchar(20) NOT NULL UNIQUE,
 withdrawal_day varchar(8),deposit_day varchar(8),
 withdrawal_status varchar(12) NOT NULL DEFAULT 'NEW' CHECK(withdrawal_status IN('NEW','STARTED','SUCCEEDED','FAILED','UNKNOWN')),
 deposit_status varchar(12) NOT NULL DEFAULT 'NEW' CHECK(deposit_status IN('NEW','STARTED','SUCCEEDED','FAILED','UNKNOWN')),
 stopped boolean NOT NULL DEFAULT false,
 created_at timestamptz NOT NULL DEFAULT now(),updated_at timestamptz NOT NULL DEFAULT now(),
 CHECK(source_bank_id<>target_bank_id),
 FOREIGN KEY(source_bank_id,user_id) REFERENCES bank_link_account(account_id,user_id),
 FOREIGN KEY(target_bank_id,user_id) REFERENCES bank_link_account(account_id,user_id),
 FOREIGN KEY(connection_id,user_id) REFERENCES bank_link_connection(connection_id,user_id)
);
COMMENT ON TABLE sandbox_bank_transfer IS 'KFTC fixed test-host execution only; no real money. Opening retains the MOCK ledger and reward quota.';
