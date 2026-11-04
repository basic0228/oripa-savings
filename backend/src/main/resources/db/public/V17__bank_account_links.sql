SET LOCAL search_path TO oripa_mock,pg_catalog;
CREATE TABLE bank_link_profile (
 user_id uuid PRIMARY KEY REFERENCES app_user(user_id), generation bigint NOT NULL DEFAULT 0,
 selected_account_id uuid, updated_at timestamptz NOT NULL DEFAULT now()
);
CREATE TABLE bank_link_connection (
 connection_id uuid PRIMARY KEY,user_id uuid NOT NULL REFERENCES app_user(user_id),
 provider varchar(40) NOT NULL,environment varchar(20) NOT NULL CHECK(environment IN('TEST','SANDBOX','READ_ONLY')),
 subject_hash varchar(100) NOT NULL,credential_cipher text,
 status varchar(20) NOT NULL CHECK(status IN('ACTIVE','REVOKED')),
 created_at timestamptz NOT NULL DEFAULT now(),updated_at timestamptz NOT NULL DEFAULT now(),
 UNIQUE(connection_id,user_id)
);
CREATE UNIQUE INDEX bank_link_subject_owner ON bank_link_connection(provider,environment,subject_hash) WHERE status='ACTIVE';
CREATE UNIQUE INDEX bank_link_one_connection ON bank_link_connection(user_id,provider,environment) WHERE status='ACTIVE';
CREATE TABLE bank_link_account (
 account_id uuid PRIMARY KEY,connection_id uuid NOT NULL,user_id uuid NOT NULL,
 ref_hash varchar(100) NOT NULL,ref_cipher text,bank_code varchar(20) NOT NULL,
 bank_name varchar(80) NOT NULL,label varchar(100) NOT NULL,account_mask varchar(40) NOT NULL CHECK(account_mask LIKE '%*%'),
 status varchar(20) NOT NULL CHECK(status IN('ACTIVE','REVOKING','REVOKED','EXPIRED')),
 linked_at timestamptz NOT NULL DEFAULT now(),updated_at timestamptz NOT NULL DEFAULT now(),
 FOREIGN KEY(connection_id,user_id) REFERENCES bank_link_connection(connection_id,user_id),
 UNIQUE(account_id,user_id),UNIQUE(connection_id,ref_hash)
);
ALTER TABLE bank_link_profile ADD CONSTRAINT bank_link_selected_owner FOREIGN KEY(selected_account_id,user_id) REFERENCES bank_link_account(account_id,user_id);
CREATE TABLE bank_link_intent (
 intent_id uuid PRIMARY KEY,user_id uuid NOT NULL REFERENCES app_user(user_id),
 state_hash varchar(100) NOT NULL UNIQUE,ticket_hash varchar(100) UNIQUE,session_hash varchar(100) NOT NULL,
 credential_version bigint NOT NULL,generation bigint NOT NULL,
 status varchar(20) NOT NULL CHECK(status IN('WAITING','RETURNED','CONSUMING','DONE','FAILED','CANCELLED')),
 code_cipher text,created_at timestamptz NOT NULL DEFAULT now(),expires_at timestamptz NOT NULL,
 CHECK(expires_at>created_at)
);
CREATE INDEX bank_link_intent_expiry ON bank_link_intent(expires_at) WHERE status IN('WAITING','RETURNED');
COMMENT ON TABLE bank_link_account IS 'Read-only linked accounts. Never used by the MOCK transfer ledger.';
