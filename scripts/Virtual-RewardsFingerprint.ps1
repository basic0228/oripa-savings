param([ValidateSet('dev','test')][string]$Database='dev')
$ErrorActionPreference='Stop';$root=Split-Path -Parent $PSScriptRoot
$cfg=Get-Content -Raw -LiteralPath (Join-Path $root '.local\private\database.json')|ConvertFrom-Json
$sql=@'
SELECT jsonb_object_agg(t,jsonb_build_object('count',n,'hash',h))::text FROM (
 SELECT 'users' t,count(*) n,md5(coalesce(string_agg(to_jsonb(x)::text,'' ORDER BY user_id),'')) h FROM oripa_mock.app_user x
 UNION ALL SELECT 'accounts',count(*),md5(coalesce(string_agg(to_jsonb(x)::text,'' ORDER BY account_id),'')) FROM oripa_mock.linked_account x
 UNION ALL SELECT 'openings',count(*),md5(coalesce(string_agg((to_jsonb(x)-'catalog_snapshot_id'-'catalog_pack_id'-'catalog_pack_name_snapshot')::text,'' ORDER BY opening_id),'')) FROM oripa_mock.opening x
 UNION ALL SELECT 'transfers',count(*),md5(coalesce(string_agg(to_jsonb(x)::text,'' ORDER BY transfer_id),'')) FROM oripa_mock.transfer x
 UNION ALL SELECT 'draws',count(*),md5(coalesce(string_agg(to_jsonb(x)::text,'' ORDER BY draw_id),'')) FROM oripa_mock.card_draw_result x
 UNION ALL SELECT 'grants',count(*),md5(coalesce(string_agg(to_jsonb(x)::text,'' ORDER BY grant_id),'')) FROM oripa_mock.card_grant x
 UNION ALL SELECT 'legacy-cards',count(*),md5(coalesce(string_agg(to_jsonb(x)::text,'' ORDER BY card_id),'')) FROM oripa_mock.card_catalog x WHERE card_code LIKE 'GEO-%'
 UNION ALL SELECT 'legacy-packs',count(*),md5(coalesce(string_agg(to_jsonb(x)::text,'' ORDER BY pack_version_id),'')) FROM oripa_mock.pack_version x WHERE pack_version_id IN('20000000-0000-4000-8000-000000000001','20000000-0000-4000-8000-000000000002','20000000-0000-4000-8000-000000000003')
) v
'@
try{$env:PGPASSWORD=$cfg.password;& (Join-Path $root '.local\tools\pgsql\bin\psql.exe') -X -q -A -t -h 127.0.0.1 -p 55437 -U $cfg.user -d "oripa_mock_$Database" -v ON_ERROR_STOP=1 -c $sql;if($LASTEXITCODE -ne 0){throw 'Read-only fingerprint failed'}}finally{Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue}
