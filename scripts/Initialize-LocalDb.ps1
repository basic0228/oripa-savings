param([switch]$ConfirmDedicatedDatabase)
$ErrorActionPreference='Stop'
if(!$ConfirmDedicatedDatabase){throw 'Separate user approval is required for the new dedicated DB roles and credential storage. Then pass -ConfirmDedicatedDatabase.'}
$oripaRoot=Split-Path -Parent $PSScriptRoot
$oripaLocal=Join-Path $oripaRoot '.local'
$oripaData=Join-Path $oripaLocal 'postgres-data'
$oripaPrivate=Join-Path $oripaLocal 'private'
$oripaPgBin=Join-Path $oripaLocal 'tools\pgsql\bin'
$oripaConfig=Join-Path $oripaPrivate 'database.json'
if(Test-Path -LiteralPath $oripaData){throw 'Data directory already exists. Initialization refuses to overwrite or merge it.'}
if(Test-Path -LiteralPath $oripaConfig){throw 'Credential file already exists. Inspect the previous initialization outcome; do not regenerate credentials.'}
$oripaPortInUse=[Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners() | Where-Object {$_.Port -eq 55437}
if($oripaPortInUse){throw 'Port 55437 is occupied. No existing process was changed.'}
if(!(Test-Path -LiteralPath (Join-Path $oripaPgBin 'initdb.exe'))){throw 'Run Install-LocalTools.ps1 first.'}
New-Item -ItemType Directory -Path $oripaPrivate -Force | Out-Null
# Credential files inherit access only from this user-controlled private directory.
$acl=New-Object System.Security.AccessControl.DirectorySecurity
$acl.SetAccessRuleProtection($true,$false)
$sid=[Security.Principal.WindowsIdentity]::GetCurrent().User
$rule=New-Object System.Security.AccessControl.FileSystemAccessRule($sid,'FullControl','ContainerInherit,ObjectInherit','None','Allow')
$acl.AddAccessRule($rule)
Set-Acl -LiteralPath $oripaPrivate -AclObject $acl
function New-OripaPassword { $bytes=New-Object byte[] 32; $rng=[Security.Cryptography.RandomNumberGenerator]::Create();try{$rng.GetBytes($bytes)}finally{$rng.Dispose()};[Convert]::ToBase64String($bytes) }
$ownerPassword=New-OripaPassword
$appPassword=New-OripaPassword
$configuration=@{port=55437;host='127.0.0.1';owner='oripa_owner';ownerPassword=$ownerPassword;user='oripa_app';password=$appPassword;database='oripa_mock_dev';testDatabase='oripa_mock_test'}
# Save once before initializing so an interrupted attempt remains diagnosable, never auto-reset.
$configuration | ConvertTo-Json | Set-Content -Encoding utf8 -LiteralPath $oripaConfig
$ownerFile=Join-Path $oripaPrivate 'init-password.tmp'
[IO.File]::WriteAllText($ownerFile,$ownerPassword,[Text.UTF8Encoding]::new($false))
try{
  & (Join-Path $oripaPgBin 'initdb.exe') -D $oripaData --username=oripa_owner --pwfile=$ownerFile --auth-host=scram-sha-256 --auth-local=scram-sha-256 --encoding=UTF8 --locale=C --no-instructions
  if($LASTEXITCODE -ne 0){throw 'initdb failed. Existing partial files retained; do not retry blindly.'}
}finally{Remove-Item -LiteralPath $ownerFile -ErrorAction SilentlyContinue}
@"
listen_addresses = '127.0.0.1'
port = 55437
max_connections = 40
password_encryption = 'scram-sha-256'
"@ | Add-Content -Encoding utf8 -LiteralPath (Join-Path $oripaData 'postgresql.conf')
& (Join-Path $PSScriptRoot 'Start-LocalDb.ps1')
$setup=Join-Path $oripaPrivate 'create-app.tmp.sql'
# Random Base64 secrets contain no SQL quote characters. Never echo or pass them in argv.
@"
CREATE ROLE oripa_app LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION PASSWORD '$appPassword';
CREATE DATABASE oripa_mock_dev OWNER oripa_app;
CREATE DATABASE oripa_mock_test OWNER oripa_app;
REVOKE CONNECT ON DATABASE oripa_mock_dev FROM PUBLIC;
REVOKE CONNECT ON DATABASE oripa_mock_test FROM PUBLIC;
"@ | Set-Content -Encoding utf8 -LiteralPath $setup
try{
  $env:PGPASSWORD=$ownerPassword
  & (Join-Path $oripaPgBin 'psql.exe') -X -h 127.0.0.1 -p 55437 -U oripa_owner -d postgres -v ON_ERROR_STOP=1 -f $setup
  if($LASTEXITCODE -ne 0){throw 'DB role creation incomplete. Preserve state and inspect; do not reinitialize.'}
}finally{Remove-Item Env:PGPASSWORD -ErrorAction SilentlyContinue;Remove-Item -LiteralPath $setup -ErrorAction SilentlyContinue}
Write-Host 'Dedicated local ORIPA development/test databases initialized. Passwords were not printed.'
