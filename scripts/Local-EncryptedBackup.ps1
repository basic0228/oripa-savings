#requires -Version 7.2
param(
 [ValidateSet('Backup','VerifyRestore','PlanRetention')][string]$Action='Backup',
 [ValidateSet('test','dev')][string]$Database='test',
 [string]$ManifestPath,
 [ValidateRange(1,365)][int]$RetentionDays=14
)
$ErrorActionPreference='Stop'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$privateRoot=Join-Path $oripaRoot '.local/private'
$backupRoot=Join-Path $privateRoot 'ops-backups'
$pgBin=Join-Path $oripaRoot '.local/tools/pgsql/bin'
$config=$null
function Assert-Private([string]$Path){
 $sid=[System.Security.Principal.WindowsIdentity]::GetCurrent().User.Value
 $others=@((Get-Acl -LiteralPath $Path).Access | Where-Object { $_.AccessControlType -eq 'Allow' -and $_.IdentityReference.Translate([System.Security.Principal.SecurityIdentifier]).Value -ne $sid })
 if($others.Count){throw 'PRIVATE_DIRECTORY_REQUIRED'}
}
function Pg([string]$Tool,[string[]]$Arguments,[bool]$Owner=$false,[byte[]]$InputBytes=$null){
 $info=[Diagnostics.ProcessStartInfo]::new()
 $info.FileName=Join-Path $pgBin ($Tool+'.exe')
 $info.UseShellExecute=$false;$info.CreateNoWindow=$true
 $info.RedirectStandardOutput=$true;$info.RedirectStandardError=$true
 $info.RedirectStandardInput=$true
 foreach($a in $Arguments){$info.ArgumentList.Add($a)}
 $info.Environment['PGPASSWORD']=if($Owner){$config.ownerPassword}else{$config.password}
 $proc=[Diagnostics.Process]::new();$proc.StartInfo=$info
 $null=$proc.Start()
 $stderr=$proc.StandardError.ReadToEndAsync()
 $memory=[IO.MemoryStream]::new()
 $stdout=$proc.StandardOutput.BaseStream.CopyToAsync($memory)
 if($InputBytes){$proc.StandardInput.BaseStream.Write($InputBytes,0,$InputBytes.Length);$proc.StandardInput.BaseStream.Flush()}
 $proc.StandardInput.Close()
 if(-not $proc.WaitForExit(60000)){try{$proc.Kill($true)}catch{};throw 'LOCAL_PG_TIMEOUT'}
 $stdout.GetAwaiter().GetResult()|Out-Null
 $stderr.GetAwaiter().GetResult()|Out-Null
 if($proc.ExitCode -ne 0){throw 'LOCAL_PG_COMMAND_FAILED'}
 $bytes=$memory.ToArray();$memory.Dispose();$proc.Dispose()
 return [pscustomobject]@{Bytes=$bytes;Text=[Text.Encoding]::UTF8.GetString($bytes)}
}
function Psql([string]$Sql,[string]$Db='postgres',[bool]$Owner=$true){
 $role=if($Owner){$config.owner}else{$config.user}
 return (Pg 'psql' @('-X','-q','-A','-t','-h','127.0.0.1','-p','55437','-U',$role,'-d',$Db,'-v','ON_ERROR_STOP=1','-c',$Sql) $Owner).Text.Trim()
}
function Hash([byte[]]$Bytes){return [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($Bytes)).ToLowerInvariant()}
$restoreName=$null;$created=$false;$raw=$null
try {
 Assert-Private $privateRoot
 if(-not(Test-Path -LiteralPath $backupRoot)){New-Item -ItemType Directory -Path $backupRoot|Out-Null}
 Assert-Private $backupRoot
 $config=Get-Content -Raw -LiteralPath (Join-Path $privateRoot 'database.json')|ConvertFrom-Json
 if($config.user -notmatch '^[a-z_][a-z0-9_]*$' -or $config.owner -notmatch '^[a-z_][a-z0-9_]*$'){throw 'INVALID_LOCAL_ROLE'}
 Add-Type -AssemblyName System.Security.Cryptography.ProtectedData
 $entropy=[Text.Encoding]::UTF8.GetBytes('ORIPA_LOCAL_BACKUP_V1')
 if($Action -eq 'PlanRetention'){
  $cutoff=[DateTimeOffset]::UtcNow.AddDays(-$RetentionDays)
  $candidates=@(Get-ChildItem -LiteralPath $backupRoot -Filter '*.manifest.json' -File|ForEach-Object{
   $m=Get-Content -Raw -LiteralPath $_.FullName|ConvertFrom-Json
   if($m.format -eq 'ORIPA-DPAPI-BACKUP-V1' -and [DateTimeOffset]::Parse($m.createdAt) -lt $cutoff){[pscustomobject]@{manifest=$_.FullName;createdAt=$m.createdAt}}
  })
  @{ok=$true;action='PLAN_ONLY';retentionDays=$RetentionDays;deleted=0;candidates=$candidates}|ConvertTo-Json -Depth 5
  exit 0
 }
 if($Action -eq 'Backup'){
  $dbName='oripa_mock_'+$Database
  $raw=(Pg 'pg_dump' @('-h','127.0.0.1','-p','55437','-U',$config.user,'-d',$dbName,'--no-owner','--no-acl','-Fc')).Bytes
  if($raw.Length -gt 67108864 -or [Text.Encoding]::ASCII.GetString($raw,0,5) -ne 'PGDMP'){throw 'UNEXPECTED_LOCAL_ARCHIVE'}
  $cipher=[Security.Cryptography.ProtectedData]::Protect($raw,$entropy,[Security.Cryptography.DataProtectionScope]::CurrentUser)
  $name='oripa-'+$Database+'-'+[DateTime]::UtcNow.ToString('yyyyMMddTHHmmssZ')+'-'+[Guid]::NewGuid().ToString('N')
  $archivePath=Join-Path $backupRoot ($name+'.pgdpapi')
  $stream=[IO.File]::Open($archivePath,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None)
  try{$stream.Write($cipher,0,$cipher.Length);$stream.Flush($true)}finally{$stream.Dispose()}
  $record=@{format='ORIPA-DPAPI-BACKUP-V1';createdAt=[DateTimeOffset]::UtcNow.ToString('o');database=$dbName;archiveFile=[IO.Path]::GetFileName($archivePath);bytes=$cipher.Length;cipherSha256=(Hash $cipher);archiveSha256=(Hash $raw);encryption='Windows DPAPI CurrentUser';portableAcrossWindowsProfiles=$false}
  $ManifestPath=Join-Path $backupRoot ($name+'.manifest.json')
  $record|ConvertTo-Json|Set-Content -LiteralPath $ManifestPath -Encoding utf8NoBOM
  @{ok=$true;action='BACKUP';manifest=$ManifestPath;bytes=$cipher.Length;cipherSha256=$record.cipherSha256;encryption=$record.encryption;productionAccess=$false}|ConvertTo-Json
 } else {
  if(-not $ManifestPath){throw 'MANIFEST_REQUIRED'}
  $resolved=[IO.Path]::GetFullPath((Resolve-Path -LiteralPath $ManifestPath).Path)
  if(-not $resolved.StartsWith([IO.Path]::GetFullPath($backupRoot)+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase)){throw 'MANIFEST_OUTSIDE_PRIVATE_BACKUP_ROOT'}
  $record=Get-Content -Raw -LiteralPath $resolved|ConvertFrom-Json
  if($record.format -ne 'ORIPA-DPAPI-BACKUP-V1' -or $record.database -notin @('oripa_mock_test','oripa_mock_dev') -or $record.archiveFile -notmatch '^oripa-(test|dev)-[0-9TZ]+-[a-f0-9]{32}\.pgdpapi$'){throw 'INVALID_MANIFEST'}
  $cipher=[IO.File]::ReadAllBytes((Join-Path $backupRoot $record.archiveFile))
  if((Hash $cipher) -ne $record.cipherSha256){throw 'ARCHIVE_HASH_MISMATCH'}
  $raw=[Security.Cryptography.ProtectedData]::Unprotect($cipher,$entropy,[Security.Cryptography.DataProtectionScope]::CurrentUser)
  if((Hash $raw) -ne $record.archiveSha256){throw 'DECRYPTED_HASH_MISMATCH'}
  $restoreName='oripa_ops_restore_'+[Guid]::NewGuid().ToString('N')
  if($restoreName -notmatch '^oripa_ops_restore_[a-f0-9]{32}$' -or (Psql "SELECT count(*) FROM pg_database WHERE datname='$restoreName'") -ne '0'){throw 'RESTORE_TARGET_COLLISION'}
  Pg 'createdb' @('-h','127.0.0.1','-p','55437','-U',$config.owner,'-O',$config.user,$restoreName) $true|Out-Null
  $created=$true
  Psql "REVOKE CONNECT ON DATABASE $restoreName FROM PUBLIC"|Out-Null
  Pg 'pg_restore' @('--no-owner','--no-acl','--exit-on-error','-h','127.0.0.1','-p','55437','-U',$config.user,'-d',$restoreName) $false $raw|Out-Null
  $counts=Psql "SELECT json_build_object('members',(SELECT count(*) FROM oripa_mock.app_user),'openings',(SELECT count(*) FROM oripa_mock.opening),'grants',(SELECT count(*) FROM oripa_mock.card_grant),'invalidForeignKeys',(SELECT count(*) FROM pg_constraint c JOIN pg_namespace n ON n.oid=c.connamespace WHERE c.contype='f' AND NOT c.convalidated AND n.nspname='oripa_mock'))" $restoreName $false|ConvertFrom-Json
  if($counts.invalidForeignKeys -ne 0){throw 'RESTORED_CONSTRAINTS_INVALID'}
  Pg 'dropdb' @('-h','127.0.0.1','-p','55437','-U',$config.owner,$restoreName) $true|Out-Null
  $created=$false
  @{ok=$true;action='VERIFY_RESTORE';sourceDatabase=$record.database;restoredIntoNewIsolatedDatabase=$true;temporaryDatabaseRemoved=$true;counts=$counts;productionAccess=$false}|ConvertTo-Json -Depth 5
 }
} catch {
 @{ok=$false;code='LOCAL_BACKUP_OPERATION_FAILED';productionAccess=$false;temporaryRestoreCleanupPending=$created}|ConvertTo-Json
 exit 1
} finally {
 if($created -and $restoreName -match '^oripa_ops_restore_[a-f0-9]{32}$'){
  try{Pg 'dropdb' @('-h','127.0.0.1','-p','55437','-U',$config.owner,$restoreName) $true|Out-Null}catch{}
 }
 if($raw){[Array]::Clear($raw)}
}
