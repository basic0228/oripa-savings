SET LOCAL search_path TO oripa_mock,pg_catalog;
CREATE TABLE member_mail_outbox(
 outbox_id uuid PRIMARY KEY,
 token_id uuid NOT NULL UNIQUE REFERENCES member_mail_token(token_id),
 user_id uuid NOT NULL REFERENCES app_user(user_id),
 purpose varchar(24) NOT NULL CHECK(purpose IN('VERIFY_EMAIL','RESET_PASSWORD')),
 encrypted_payload bytea,
 state varchar(16) NOT NULL DEFAULT 'PENDING' CHECK(state IN('PENDING','SENDING','SENT','CANCELLED','FAILED')),
 created_at timestamptz NOT NULL,expires_at timestamptz NOT NULL,
 next_attempt_at timestamptz NOT NULL,first_attempt_at timestamptz,
 attempt_count integer NOT NULL DEFAULT 0 CHECK(attempt_count>=0),
 lease_id uuid,lease_until timestamptz,
 completed_at timestamptz,provider_message_id uuid,last_error_code varchar(64),
 CHECK(expires_at>created_at),
 CHECK((state IN('PENDING','SENDING'))=(encrypted_payload IS NOT NULL)),
 CHECK((state='SENDING')=(lease_id IS NOT NULL AND lease_until IS NOT NULL))
);
CREATE INDEX member_mail_outbox_due ON member_mail_outbox(next_attempt_at) WHERE state IN('PENDING','SENDING');
CREATE TABLE member_mail_rate_limit(
 scope_hash bytea PRIMARY KEY CHECK(octet_length(scope_hash)=32),
 hits integer NOT NULL CHECK(hits>0),expires_at timestamptz NOT NULL
);
COMMENT ON TABLE member_mail_outbox IS 'Encrypted transient mail intent; plaintext tokens and addresses are never persisted here. Terminal payloads are erased.';
COMMENT ON TABLE member_mail_rate_limit IS 'Shared 15-minute counters keyed only by SHA-256 scope; no plaintext email/IP.';
