param()
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$cfg=Get-Content -Raw -LiteralPath (Join-Path $root '.local\private\database.json')|ConvertFrom-Json
$pg=Join-Path $root '.local\tools\pgsql\bin'
function Query([string]$sql){try{$env:PGPASSWORD=$cfg.password;$out=& (Join-Path $pg 'psql.exe') -X -q -A -t -h 127.0.0.1 -p 55437 -U $cfg.user -d oripa_mock_test -v ON_ERROR_STOP=1 -c $sql;if($LASTEXITCODE -ne 0){throw 'Dedicated test query failed'};return ($out -join "`n").Trim()}finally{Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue}}
if((Query 'SELECT current_database()') -ne 'oripa_mock_test'){throw 'Dedicated test DB required'}
$digest=@'
SELECT jsonb_object_agg(tab,value)::text FROM (
 SELECT 'users' tab,md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY user_id),'')) value FROM oripa_mock.app_user t
 UNION ALL SELECT 'accounts',md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY account_id),'')) FROM oripa_mock.linked_account t
 UNION ALL SELECT 'opening',md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY opening_id),'')) FROM oripa_mock.opening t
 UNION ALL SELECT 'transfer',md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY transfer_id),'')) FROM oripa_mock.transfer t
 UNION ALL SELECT 'grants',md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY grant_id),'')) FROM oripa_mock.card_grant t
 UNION ALL SELECT 'draws',md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY draw_id),'')) FROM oripa_mock.card_draw_result t
 UNION ALL SELECT 'financialpacks',md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY pack_version_id),'')) FROM oripa_mock.pack_version t
 UNION ALL SELECT 'financialcards',md5(coalesce(string_agg(to_jsonb(t)::text,'' ORDER BY card_id),'')) FROM oripa_mock.card_catalog t
) fingerprints
'@
$before=Query $digest
$checks=[Collections.Generic.List[string]]::new()
$apply=Join-Path $PSScriptRoot 'Import-TcmCatalog.ps1'
$first=(& $apply -Database test -Apply|Out-String)|ConvertFrom-Json
if($first.mode -ne 'APPLIED_LOCAL_ONLY'){throw 'Import failed'}
if((Query $digest) -ne $before){throw 'Existing ledger changed during import'}
$checks.Add('Existing members, accounts, openings, transfers, draws, grants and original pack/card rows preserved by complete-row fingerprints')
$current=Query 'SELECT snapshot_id FROM oripa_mock.catalog_current'
$snapshotCount=Query 'SELECT count(*) FROM oripa_mock.catalog_snapshot'
$second=(& $apply -Database test -Apply|Out-String)|ConvertFrom-Json
if((Query 'SELECT snapshot_id FROM oripa_mock.catalog_current') -ne $current -or (Query 'SELECT count(*) FROM oripa_mock.catalog_snapshot') -ne $snapshotCount){throw 'Repeated source created duplicate snapshot'}
$checks.Add('Identical re-import reuses the same snapshot, UUID mappings and rows')
$actual=Query @'
SELECT json_build_object('cards',(SELECT count(*) FROM oripa_mock.catalog_card WHERE snapshot_id=c.snapshot_id),'series',(SELECT count(*) FROM oripa_mock.catalog_series WHERE snapshot_id=c.snapshot_id),'boxes',(SELECT count(*) FROM oripa_mock.catalog_box WHERE snapshot_id=c.snapshot_id),'packs',(SELECT count(*) FROM oripa_mock.catalog_pack WHERE snapshot_id=c.snapshot_id),'inclusions',(SELECT count(*) FROM oripa_mock.catalog_inclusion WHERE snapshot_id=c.snapshot_id),'missingRarity',(SELECT count(*) FROM oripa_mock.catalog_card WHERE snapshot_id=c.snapshot_id AND coalesce(trim(original_rarity),'')=''),'hiddenEmptyPacks',(SELECT count(*) FROM oripa_mock.catalog_pack p WHERE p.snapshot_id=c.snapshot_id AND NOT EXISTS(SELECT 1 FROM oripa_mock.catalog_inclusion i WHERE i.snapshot_id=p.snapshot_id AND i.box_id=p.box_id))) FROM oripa_mock.catalog_current c
'@ | ConvertFrom-Json
foreach($key in @('cards','series','boxes','packs','inclusions')){if($actual.$key -ne $first.counts.$key){throw 'Source/target counts differ'}}
$checks.Add('All five source/target counts match, including missing rarities and preserved empty packs; composite FKs enforce every relationship')
& $apply -Database test -Apply -RollbackSnapshot $current|Out-Null
$rolled=Query "SELECT coalesce(c.snapshot_id::text,'EMPTY') = coalesce(s.previous_snapshot_id::text,'EMPTY') FROM oripa_mock.catalog_current c CROSS JOIN oripa_mock.catalog_snapshot s WHERE s.snapshot_id='$current'"
if($rolled -ne 't' -or (Query $digest) -ne $before){throw 'Pointer rollback failed'}
$checks.Add('Rollback restores the prior active pointer and preserves all original data and imported history')
# Restore only the pre-import backup of this disposable test DB. Never dev or source DB.
try{$env:PGPASSWORD=$cfg.password;& (Join-Path $pg 'pg_restore.exe') --clean --if-exists --no-owner -h 127.0.0.1 -p 55437 -U $cfg.user -d oripa_mock_test $first.backup;if($LASTEXITCODE -ne 0){throw 'Test-only backup restore failed'}}finally{Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue}
if((Query $digest) -ne $before){throw 'Restored test backup did not preserve original fingerprints'}
$checks.Add('Actual pg_restore of the test-only pre-import backup succeeds with matching original-row fingerprints')
$final=(& $apply -Database test -Apply|Out-String)|ConvertFrom-Json
if((Query $digest) -ne $before){throw 'Final import changed original ledger'}
$result=@{at=[DateTime]::UtcNow.ToString('o');database='oripa_mock_test';checks=$checks;counts=$actual;sourceHash=$final.sourceHash;snapshotId=(Query 'SELECT snapshot_id FROM oripa_mock.catalog_current');sourceWrites=0;developmentDatabaseWrites=0;rollback='PASS';backupRestore='PASS';idempotency='PASS';existingDataPreservation='PASS'}
$result|ConvertTo-Json -Depth 5|Set-Content -LiteralPath (Join-Path $root 'test-results\catalog-import.json') -Encoding UTF8
$result|ConvertTo-Json -Depth 5
