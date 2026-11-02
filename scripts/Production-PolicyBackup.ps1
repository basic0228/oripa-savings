#requires -Version 7.2
param(
 [ValidateSet('Plan','BackupAndRehearse')][string]$Action='Plan',
 [switch]$ApprovedOneTimeSsh
)
$ErrorActionPreference='Stop'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$oripaPrivate=Join-Path $oripaRoot '.local/private'
$oripaCli=Join-Path $oripaRoot '.npm-cache/_npx/ae494ffcf6d5e7b1/node_modules/@railway/cli/bin/railway.js'
$oripaProject='c1c801cb-29c7-4558-a2c0-a41db9af4457'
$oripaEnvironment='5bc60a02-c262-4237-a7be-24b7eb0577bf'
$oripaService='8eb77ee6-741f-4dd1-8de3-dfc41e74c3c2'
if($Action -eq 'Plan'){
 @{action='PLAN_ONLY';project=$oripaProject;environment=$oripaEnvironment;databaseService=$oripaService;database='oripa_mock_public';newOneTimeSshApprovalRequired=$true;remoteDatabaseWrites=0;restoreTarget='New isolated local oripa_restore_policy_UUID database only';revokeKeyImmediatelyAfterDownload=$true}|ConvertTo-Json
 exit 0
}
if(-not $ApprovedOneTimeSsh){throw 'Explicit approval for this one-time SSH registration is required.'}
function Assert-Private([string]$Path){
 $sid=[Security.Principal.WindowsIdentity]::GetCurrent().User.Value
 if(@((Get-Acl -LiteralPath $Path).Access|Where-Object{$_.AccessControlType -eq 'Allow' -and $_.IdentityReference.Translate([Security.Principal.SecurityIdentifier]).Value -ne $sid}).Count){throw 'PRIVATE_DIRECTORY_REQUIRED'}
}
function Native([string]$File,[string[]]$Arguments,[byte[]]$InputBytes=$null,[hashtable]$Environment=@{}){
 $info=[Diagnostics.ProcessStartInfo]::new();$info.FileName=$File;$info.UseShellExecute=$false;$info.CreateNoWindow=$true
 $info.RedirectStandardInput=$true;$info.RedirectStandardOutput=$true;$info.RedirectStandardError=$true
 foreach($a in $Arguments){$info.ArgumentList.Add($a)}
 foreach($name in $Environment.Keys){$info.Environment[$name]=$Environment[$name]}
 $proc=[Diagnostics.Process]::new();$proc.StartInfo=$info;$memory=[IO.MemoryStream]::new()
 try{
  $null=$proc.Start();$stderr=$proc.StandardError.ReadToEndAsync();$stdout=$proc.StandardOutput.BaseStream.CopyToAsync($memory)
  if($InputBytes){$proc.StandardInput.BaseStream.Write($InputBytes,0,$InputBytes.Length)}
  $proc.StandardInput.Close()
  if(-not $proc.WaitForExit(90000)){try{$proc.Kill($true)}catch{};throw 'OWNED_PROCESS_TIMEOUT'}
  $stdout.GetAwaiter().GetResult()|Out-Null;$oripaError=$stderr.GetAwaiter().GetResult()
  if($proc.ExitCode -ne 0){
   $script:oripaReport.processExitCode=$proc.ExitCode
   if($script:oripaReport.stage -in @('REGISTER_ONE_TIME_KEY','READ_REMOTE_DUMP_VERSION')){
    $oripaSafeError=$oripaError -replace '[\x1b]\[[0-9;]*m',''
    $script:oripaReport.accessError=$oripaSafeError.Substring(0,[Math]::Min(1200,$oripaSafeError.Length))
   }
   throw 'OWNED_PROCESS_FAILED'
  }
  $bytes=$memory.ToArray();return [pscustomobject]@{Bytes=$bytes;Text=[Text.Encoding]::UTF8.GetString($bytes)}
 }finally{$memory.Dispose();$proc.Dispose()}
}
function Invoke-OripaRailway([string[]]$Arguments){return (Native (Get-Command node).Source (@($oripaCli)+$Arguments)).Text.Trim()}
function Digest([byte[]]$Bytes){return [Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($Bytes)).ToLowerInvariant()}
$oripaConfig=$null
function Pg([string]$Tool,[string[]]$Arguments,[bool]$Owner=$false,[byte[]]$InputBytes=$null){
 $password=if($Owner){$oripaConfig.ownerPassword}else{$oripaConfig.password}
 return Native (Join-Path $oripaRoot ('.local/tools/pgsql/bin/'+$Tool+'.exe')) $Arguments $InputBytes @{PGPASSWORD=$password}
}
function Sql([string]$Text,[string]$Database='postgres',[bool]$Owner=$true){
 $role=if($Owner){$oripaConfig.owner}else{$oripaConfig.user}
 return (Pg 'psql' @('-X','-q','-A','-t','-h','127.0.0.1','-p','55437','-U',$role,'-d',$Database,'-v','ON_ERROR_STOP=1') $Owner ([Text.Encoding]::UTF8.GetBytes($Text))).Text.Trim()
}
$oripaRestore=$null;$oripaCreated=$false;$oripaRaw=$null;$oripaKey=$null;$oripaPin=$null;$oripaFingerprint=$null
$oripaReport=[ordered]@{startedAt=[DateTimeOffset]::UtcNow.ToString('o');databaseService=$oripaService;productionDatabaseWrites=0;keyRevoked=$false;localKeyRemoved=$false;hostPinRemoved=$false;restoreDatabaseRemoved=$false;ok=$false}
try{
 Assert-Private $oripaPrivate
 if(-not(Test-Path -LiteralPath $oripaCli)){throw 'EXISTING_RAILWAY_CLI_REQUIRED'}
 $oripaLabel='oripa-policy-backup-'+[DateTime]::UtcNow.ToString('yyyyMMddTHHmmssZ')+'-'+[Guid]::NewGuid().ToString('N')
 $oripaFolder=Join-Path $oripaPrivate $oripaLabel
 New-Item -ItemType Directory -Path $oripaFolder|Out-Null;Assert-Private $oripaFolder
 $oripaKey=Join-Path $oripaFolder 'one-use-ed25519';$oripaPin=Join-Path $oripaFolder 'task-known-hosts'
 Native (Get-Command ssh-keygen).Source @('-q','-t','ed25519','-N','','-C',$oripaLabel,'-f',$oripaKey)|Out-Null
 $oripaKeyInfo=(Native (Get-Command ssh-keygen).Source @('-l','-f',($oripaKey+'.pub'))).Text
 $oripaFingerprint=[regex]::Match($oripaKeyInfo,'SHA256:[A-Za-z0-9+/]+').Value
 if(-not $oripaFingerprint){throw 'KEY_FINGERPRINT_REQUIRED'}
 $oripaReport.fingerprint=$oripaFingerprint
 # No connection, global SSH config write, or automatic key registration occurs in dry-run.
 $oripaConnection=Invoke-OripaRailway @('ssh','config','--project',$oripaProject,'--environment',$oripaEnvironment,'--service',$oripaService,'--identity-file',$oripaKey,'--dry-run')
 if($oripaConnection -notmatch ('# BEGIN railway:'+ $oripaProject+':'+$oripaEnvironment+':'+$oripaService) -or $oripaConnection -notmatch '(?m)^\s*HostName ssh\.railway\.com\s*$'){throw 'UNEXPECTED_SSH_TARGET'}
 $oripaTarget=[regex]::Match($oripaConnection,'(?m)^\s*User ([a-f0-9-]{36})\s*$').Groups[1].Value
 if(-not $oripaTarget){throw 'SERVICE_INSTANCE_REQUIRED'}
 try{
  $oripaReport.stage='REGISTER_ONE_TIME_KEY'
  $oripaKeyVariables=@{input=@{name=$oripaLabel;publicKey=[IO.File]::ReadAllText($oripaKey+'.pub').Trim()}}|ConvertTo-Json -Compress
  $oripaRegistered=Invoke-OripaRailway @('api','mutation($input:SshPublicKeyCreateInput!){sshPublicKeyCreate(input:$input){id name fingerprint}}','--variables',$oripaKeyVariables,'--compact')|ConvertFrom-Json
  if($oripaRegistered.errors){throw 'ONE_TIME_KEY_REGISTRATION_REJECTED'}
  $oripaKeys=Invoke-OripaRailway @('ssh','keys','list')
  if(-not($oripaKeys.Contains($oripaFingerprint) -or $oripaKeys.Contains($oripaLabel))){throw 'REGISTERED_KEY_NOT_VERIFIED'}
  $oripaSshArgs=@('-T','-F','NUL','-i',$oripaKey,'-o','BatchMode=yes','-o','IdentitiesOnly=yes','-o','UpdateHostKeys=no','-o','StrictHostKeyChecking=accept-new','-o',('UserKnownHostsFile='+$oripaPin),'-o','ConnectTimeout=15',($oripaTarget+'@ssh.railway.com'))
  $oripaReport.stage='READ_REMOTE_DUMP_VERSION'
  $oripaClient=(Native (Get-Command ssh).Source ($oripaSshArgs+@('pg_dump --version'))).Text.Trim()
  if($oripaClient -notmatch '^pg_dump \(PostgreSQL\) 18[.]'){throw 'NATIVE_POSTGRES_18_DUMP_REQUIRED'}
  $oripaReport.dumpClient=$oripaClient
  $oripaReport.stage='READ_REMOTE_BACKUP'
  $oripaRaw=(Native (Get-Command ssh).Source ($oripaSshArgs+@('exec pg_dump -h 127.0.0.1 -U "$PGUSER" -d oripa_mock_public --format=custom --no-owner --no-acl'))).Bytes
  if($oripaRaw.Length -lt 5 -or $oripaRaw.Length -gt 67108864 -or [Text.Encoding]::ASCII.GetString($oripaRaw,0,5) -ne 'PGDMP'){throw 'UNEXPECTED_PRODUCTION_ARCHIVE'}
  Add-Type -AssemblyName System.Security.Cryptography.ProtectedData
  $oripaEntropy=[Text.Encoding]::UTF8.GetBytes('ORIPA_PRODUCTION_POLICY_BACKUP_V1')
  $oripaCipher=[Security.Cryptography.ProtectedData]::Protect($oripaRaw,$oripaEntropy,[Security.Cryptography.DataProtectionScope]::CurrentUser)
  $oripaArchive=Join-Path $oripaFolder 'oripa_mock_public-pre-policy.pgdpapi'
  $oripaStream=[IO.File]::Open($oripaArchive,[IO.FileMode]::CreateNew,[IO.FileAccess]::Write,[IO.FileShare]::None)
  try{$oripaStream.Write($oripaCipher,0,$oripaCipher.Length);$oripaStream.Flush($true)}finally{$oripaStream.Dispose()}
  $oripaManifest=@{format='ORIPA-PRODUCTION-POLICY-DPAPI-V1';createdAt=[DateTimeOffset]::UtcNow.ToString('o');database='oripa_mock_public';databaseService=$oripaService;archiveFile=[IO.Path]::GetFileName($oripaArchive);bytes=$oripaCipher.Length;cipherSha256=(Digest $oripaCipher);archiveSha256=(Digest $oripaRaw);encryption='Windows DPAPI CurrentUser';portableAcrossWindowsProfiles=$false}
  $oripaManifestPath=Join-Path $oripaFolder 'manifest.json';$oripaManifest|ConvertTo-Json|Set-Content -LiteralPath $oripaManifestPath -Encoding utf8NoBOM
  $oripaReport.backup=@{manifest=$oripaManifestPath;bytes=$oripaCipher.Length;cipherSha256=$oripaManifest.cipherSha256;archiveSha256=$oripaManifest.archiveSha256}
 }finally{
  # Revoke this exact task key immediately, even if add/download had an uncertain outcome.
  if($oripaFingerprint){
   $oripaKeys=Invoke-OripaRailway @('ssh','keys','list')
   if($oripaKeys.Contains($oripaFingerprint) -or $oripaKeys.Contains($oripaLabel)){
    Native (Get-Command node).Source @($oripaCli,'ssh','keys','remove',$oripaFingerprint) ([Text.Encoding]::UTF8.GetBytes("y`n"))|Out-Null
   }
   $oripaKeys=Invoke-OripaRailway @('ssh','keys','list');$oripaReport.keyRevoked=-not($oripaKeys.Contains($oripaFingerprint) -or $oripaKeys.Contains($oripaLabel))
   if(-not $oripaReport.keyRevoked){throw 'ONE_TIME_KEY_REVOCATION_NOT_VERIFIED'}
  }
  foreach($oripaOwnedFile in @($oripaKey,($oripaKey+'.pub'),$oripaPin)){
   if($oripaOwnedFile -and (Test-Path -LiteralPath $oripaOwnedFile)){Remove-Item -LiteralPath $oripaOwnedFile}
  }
  $oripaReport.localKeyRemoved=-not(Test-Path -LiteralPath $oripaKey)
  $oripaReport.hostPinRemoved=-not(Test-Path -LiteralPath $oripaPin)
 }
 # Verify the saved ciphertext and actual decryption before restoring the archive.
 $oripaReport.stage='LOCAL_RESTORE_REHEARSAL'
 $oripaSavedCipher=[IO.File]::ReadAllBytes($oripaArchive)
 if((Digest $oripaSavedCipher) -ne $oripaManifest.cipherSha256){throw 'BACKUP_HASH_MISMATCH'}
 [Array]::Clear($oripaRaw)
 $oripaRaw=[Security.Cryptography.ProtectedData]::Unprotect($oripaSavedCipher,$oripaEntropy,[Security.Cryptography.DataProtectionScope]::CurrentUser)
 if((Digest $oripaRaw) -ne $oripaManifest.archiveSha256){throw 'DECRYPTED_ARCHIVE_HASH_MISMATCH'}
 $oripaConfig=Get-Content -Raw -LiteralPath (Join-Path $oripaPrivate 'database.json')|ConvertFrom-Json
 if($oripaConfig.owner -notmatch '^[a-z_][a-z0-9_]*$' -or $oripaConfig.user -notmatch '^[a-z_][a-z0-9_]*$'){throw 'INVALID_LOCAL_ROLE'}
 $oripaRestore='oripa_restore_policy_'+[Guid]::NewGuid().ToString('N')
 if($oripaRestore -notmatch '^oripa_restore_policy_[a-f0-9]{32}$' -or (Sql "SELECT count(*) FROM pg_database WHERE datname='$oripaRestore'") -ne '0'){throw 'RESTORE_TARGET_COLLISION'}
 Pg 'createdb' @('-h','127.0.0.1','-p','55437','-U',$oripaConfig.owner,'-O',$oripaConfig.user,$oripaRestore) $true|Out-Null;$oripaCreated=$true
 Sql "REVOKE CONNECT ON DATABASE $oripaRestore FROM PUBLIC"|Out-Null
 Pg 'pg_restore' @('--no-owner','--no-acl','--exit-on-error','-h','127.0.0.1','-p','55437','-U',$oripaConfig.user,'-d',$oripaRestore) $false $oripaRaw|Out-Null
 $oripaCountSql="SELECT json_build_object('members',(SELECT count(*) FROM oripa_mock.app_user),'openings',(SELECT count(*) FROM oripa_mock.opening),'transfers',(SELECT count(*) FROM oripa_mock.transfer),'draws',(SELECT count(*) FROM oripa_mock.card_draw_result),'grants',(SELECT count(*) FROM oripa_mock.card_grant),'invalidForeignKeys',(SELECT count(*) FROM pg_constraint c JOIN pg_namespace n ON n.oid=c.connamespace WHERE c.contype='f' AND NOT c.convalidated AND n.nspname='oripa_mock'))"
 $oripaBefore=Sql $oripaCountSql $oripaRestore $false
 $oripaSql="BEGIN;`n"
 foreach($oripaMigration in @('V9__member_mail_security.sql','V10__collection_policy.sql','V11__activate_collection_policy.sql')){$oripaSql+=(Get-Content -Raw -LiteralPath (Join-Path $oripaRoot ('backend/src/main/resources/db/public/'+$oripaMigration)))+"`n"}
 $oripaSql+="COMMIT;`n";Sql $oripaSql $oripaRestore $false|Out-Null
 $oripaAfter=Sql $oripaCountSql $oripaRestore $false
 if($oripaBefore -ne $oripaAfter){throw 'RESTORED_CORE_COUNTS_CHANGED'}
 $oripaCounts=$oripaAfter|ConvertFrom-Json;if($oripaCounts.invalidForeignKeys -ne 0){throw 'RESTORED_FK_VALIDATION_FAILED'}
 $oripaAudit=Sql "SELECT row_to_json(a) FROM (SELECT preserved_core_tables,core_unchanged,active_plans,grouped_source_packs,uniform_source_packs FROM oripa_mock.collection_policy_release_audit WHERE release_code='collection-policy-v1')a" $oripaRestore $false|ConvertFrom-Json
 if($oripaAudit.preserved_core_tables -ne 23 -or -not $oripaAudit.core_unchanged -or $oripaAudit.active_plans -ne 3 -or $oripaAudit.grouped_source_packs -ne 80 -or $oripaAudit.uniform_source_packs -ne 41){throw 'RELEASE_REHEARSAL_FAILED'}
 $oripaReport.restoredCounts=$oripaCounts;$oripaReport.rehearsalAudit=$oripaAudit
 Pg 'dropdb' @('-h','127.0.0.1','-p','55437','-U',$oripaConfig.owner,$oripaRestore) $true|Out-Null;$oripaCreated=$false;$oripaReport.restoreDatabaseRemoved=$true
 $oripaReport.ok=$true
}catch{$oripaReport.errorType=$_.Exception.GetType().Name;$oripaReport.errorLine=$_.InvocationInfo.ScriptLineNumber;$oripaReport.code=$_.Exception.Message;if($oripaReport.code -notmatch '^[A-Z0-9_]+$'){$oripaReport.code='PRODUCTION_BACKUP_REHEARSAL_FAILED'}}finally{
 # Also cover failures before registration, and revocation failures that interrupted inner cleanup.
 if($oripaKey){
  foreach($oripaOwnedFile in @($oripaKey,($oripaKey+'.pub'))){if(Test-Path -LiteralPath $oripaOwnedFile){Remove-Item -LiteralPath $oripaOwnedFile}}
  $oripaReport.localKeyRemoved=-not(Test-Path -LiteralPath $oripaKey)
 }
 if($oripaPin){if(Test-Path -LiteralPath $oripaPin){Remove-Item -LiteralPath $oripaPin};$oripaReport.hostPinRemoved=-not(Test-Path -LiteralPath $oripaPin)}
 if($oripaCreated -and $oripaRestore -match '^oripa_restore_policy_[a-f0-9]{32}$'){
  try{Pg 'dropdb' @('-h','127.0.0.1','-p','55437','-U',$oripaConfig.owner,$oripaRestore) $true|Out-Null;$oripaReport.restoreDatabaseRemoved=$true}catch{}
 }
 if($oripaRaw){[Array]::Clear($oripaRaw)}
 $oripaReport.finishedAt=[DateTimeOffset]::UtcNow.ToString('o')
 $oripaReport|ConvertTo-Json -Depth 8|Set-Content -LiteralPath (Join-Path $oripaRoot 'test-results/collection-policy-production-backup.json') -Encoding utf8NoBOM
}
$oripaReport|ConvertTo-Json -Depth 8
if(-not $oripaReport.ok){exit 1}
