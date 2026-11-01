SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Additive migration: legacy demo rows keep NULL auth columns and their original owner.
ALTER TABLE app_user ADD COLUMN email_normalized varchar(254) COLLATE "C";
ALTER TABLE app_user ADD COLUMN nickname varchar(24);
ALTER TABLE app_user ADD COLUMN password_hash varchar(100);
ALTER TABLE app_user ADD COLUMN email_verified boolean NOT NULL DEFAULT false;
ALTER TABLE app_user ADD CONSTRAINT app_user_email_unique UNIQUE(email_normalized);
ALTER TABLE app_user ADD CONSTRAINT app_user_email_canonical CHECK(email_normalized IS NULL OR (email_normalized=lower(trim(email_normalized)) AND position('@' IN email_normalized)>1));
ALTER TABLE app_user ADD CONSTRAINT app_user_local_credentials CHECK(
 (email_normalized IS NULL AND password_hash IS NULL) OR
 (email_normalized IS NOT NULL AND nickname IS NOT NULL AND password_hash IS NOT NULL
  AND char_length(password_hash)=60 AND left(password_hash,4) IN('$2a$','$2b$','$2y$')));
COMMENT ON COLUMN app_user.password_hash IS 'Local member BCrypt hash only. Never return or log. Legacy demo has no login credential.';
COMMENT ON COLUMN app_user.email_verified IS 'False: email ownership confirmation is not implemented.';
