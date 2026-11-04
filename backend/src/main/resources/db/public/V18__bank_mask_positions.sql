SET LOCAL search_path TO oripa_mock,pg_catalog;
ALTER TABLE bank_link_account ADD COLUMN account_mask_positioned varchar(40)
 CHECK(account_mask_positioned IS NULL OR account_mask_positioned LIKE '%*%');
COMMENT ON COLUMN bank_link_account.account_mask_positioned IS 'Display mask with provider character positions preserved. NULL means old mask positions cannot be recovered without an explicit provider refresh.';
