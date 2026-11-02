SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Additive: existing members stay usable and are not forced through verification.
ALTER TABLE app_user ADD COLUMN credential_version bigint NOT NULL DEFAULT 0 CHECK(credential_version>=0);
ALTER TABLE app_user ADD COLUMN email_verified_at timestamptz;
ALTER TABLE app_user ADD COLUMN password_changed_at timestamptz;
COMMENT ON COLUMN app_user.email_verified IS 'Email ownership flag; false does not block the MOCK experience.';
CREATE TABLE member_mail_token(
 token_id uuid PRIMARY KEY,user_id uuid NOT NULL REFERENCES app_user(user_id),
 purpose varchar(24) NOT NULL CHECK(purpose IN('VERIFY_EMAIL','RESET_PASSWORD')),
 token_hash bytea NOT NULL UNIQUE CHECK(octet_length(token_hash)=32),
 email_hash bytea NOT NULL CHECK(octet_length(email_hash)=32),
 credential_version bigint NOT NULL CHECK(credential_version>=0),
 created_at timestamptz NOT NULL,expires_at timestamptz NOT NULL,
 consumed_at timestamptz,superseded_at timestamptz,
 CHECK(expires_at>created_at),CHECK(consumed_at IS NULL OR superseded_at IS NULL)
);
CREATE UNIQUE INDEX member_mail_one_pending ON member_mail_token(user_id,purpose) WHERE consumed_at IS NULL AND superseded_at IS NULL;
CREATE INDEX member_mail_expiry ON member_mail_token(expires_at);
COMMENT ON TABLE member_mail_token IS 'Hash-only, expiring, single-use email proof. No plaintext bearer token or password.';
