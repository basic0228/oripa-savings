SET LOCAL search_path TO oripa_mock,pg_catalog;
-- Default-off and independent of authentication/profile names.
CREATE TABLE collector_profile (
  user_id uuid PRIMARY KEY REFERENCES app_user(user_id),
  public_nickname varchar(16) NOT NULL,
  nickname_key varchar(16) COLLATE "C" NOT NULL UNIQUE,
  CHECK (char_length(public_nickname) BETWEEN 2 AND 16)
);
