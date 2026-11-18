SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Keep a previous link valid until the provider acknowledges its replacement.
-- Token confirmation still locks the member and consumes each token at most once.
CREATE INDEX member_mail_pending_by_member ON member_mail_token(user_id,purpose,created_at)
  WHERE consumed_at IS NULL AND superseded_at IS NULL;
DROP INDEX member_mail_one_pending;
