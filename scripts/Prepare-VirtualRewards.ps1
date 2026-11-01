param([ValidateSet('dev','test')][string]$Database='test',[switch]$Apply,[switch]$BackupOnly,[switch]$Legacy)
$ErrorActionPreference='Stop'
if(!$Apply -and !$BackupOnly){throw 'Choose -BackupOnly or explicit -Apply. No automatic activation.'}
$root=Split-Path -Parent $PSScriptRoot
$cfg=Get-Content -Raw -LiteralPath (Join-Path $root '.local\private\database.json')|ConvertFrom-Json
$pg=Join-Path $root '.local\tools\pgsql\bin'
try{
 $env:PGPASSWORD=$cfg.password
 $dbName="oripa_mock_$Database"
 $actual=& (Join-Path $pg 'psql.exe') -X -q -A -t -h 127.0.0.1 -p 55437 -U $cfg.user -d $dbName -c 'SELECT current_database()'
 if($LASTEXITCODE -ne 0 -or ($actual -join '').Trim() -ne $dbName){throw 'Dedicated local database check failed'}
 $dir=Join-Path $root '.local\private\reward-backups';New-Item -ItemType Directory -Force -Path $dir|Out-Null
 $backup=Join-Path $dir ("$Database-before-"+[DateTime]::UtcNow.ToString('yyyyMMdd-HHmmss-fff')+'.dump')
 if(Test-Path -LiteralPath $backup){throw 'Backup path already exists'}
 & (Join-Path $pg 'pg_dump.exe') -h 127.0.0.1 -p 55437 -U $cfg.user -d $dbName --no-owner --no-acl -Fc -f $backup
 if($LASTEXITCODE -ne 0){throw 'Backup failed; activation not run'}
 $result=@{database=$dbName;backup=$backup;sha256=(Get-FileHash -LiteralPath $backup -Algorithm SHA256).Hash;bytes=(Get-Item -LiteralPath $backup).Length;at=[DateTime]::UtcNow.ToString('o');mode='BACKUP_ONLY'}
 if($Apply){
  $sql=if($Legacy){'BEGIN; SET LOCAL search_path TO oripa_mock,pg_catalog; UPDATE pack_active_version a SET pack_version_id=r.previous_version_id FROM reward_pack_version r WHERE a.pack_version_id=r.pack_version_id; COMMIT;'}else{'BEGIN; SET LOCAL search_path TO oripa_mock,pg_catalog; SELECT prepare_catalog_rewards(snapshot_id) FROM catalog_current WHERE singleton AND snapshot_id IS NOT NULL; COMMIT;'}
  $output=& (Join-Path $pg 'psql.exe') -X -q -A -t -h 127.0.0.1 -p 55437 -U $cfg.user -d $dbName -v ON_ERROR_STOP=1 -c $sql
  if($LASTEXITCODE -ne 0){throw 'Activation failed; transaction rolled back. Do not retry before inspection'}
  if(!$Legacy -and ($output -join '').Trim() -ne '3'){throw 'Expected three active amount plans; inspect actual state'}
  $result.mode=if($Legacy){'LEGACY_POINTER_RESTORED'}else{'VIRTUAL_REWARDS_ACTIVE_LOCAL_ONLY'}
 }
 $result|ConvertTo-Json|Set-Content -LiteralPath (Join-Path $root "test-results\virtual-rewards-$Database-activation.json") -Encoding utf8
 $result|ConvertTo-Json
}finally{Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue}
