param([ValidateSet('dev','test')][string]$Database='dev')
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$cfg=Get-Content -Raw -LiteralPath (Join-Path $root '.local\private\database.json')|ConvertFrom-Json
$sql=@'
SELECT jsonb_object_agg(tab,jsonb_build_object('count',n,'fingerprint',value))::text FROM (
 SELECT 'users' tab,count(*) n,md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY user_id),'')) value FROM oripa_mock.app_user t
 UNION ALL SELECT 'accounts',count(*),md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY account_id),'')) FROM oripa_mock.linked_account t
 UNION ALL SELECT 'opening',count(*),md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY opening_id),'')) FROM oripa_mock.opening t
 UNION ALL SELECT 'transfer',count(*),md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY transfer_id),'')) FROM oripa_mock.transfer t
 UNION ALL SELECT 'grants',count(*),md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY grant_id),'')) FROM oripa_mock.card_grant t
 UNION ALL SELECT 'draws',count(*),md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY draw_id),'')) FROM oripa_mock.card_draw_result t
 UNION ALL SELECT 'financialpacks',count(*),md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY pack_version_id),'')) FROM oripa_mock.pack_version t
 UNION ALL SELECT 'financialcards',count(*),md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY card_id),'')) FROM oripa_mock.card_catalog t
) fingerprints
'@
try{$env:PGPASSWORD=$cfg.password;& (Join-Path $root '.local\tools\pgsql\bin\psql.exe') -X -q -A -t -h 127.0.0.1 -p 55437 -U $cfg.user -d "oripa_mock_$Database" -v ON_ERROR_STOP=1 -c $sql;if($LASTEXITCODE -ne 0){throw 'Fingerprint query failed'}}finally{Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue}
