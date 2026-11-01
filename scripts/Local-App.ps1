param([ValidateSet('Start','Stop','Status')][string]$Action='Status',[ValidateSet('dev','test')][string]$Database='dev',[switch]$PauseWorker,[int]$SessionIdleSeconds=1800)
if($Database -ne 'test' -and $SessionIdleSeconds -ne 1800){throw 'Short session tests require test DB.'}
if($PauseWorker -and $Database -ne 'test'){throw 'PauseWorker is allowed only for the dedicated test DB.'}
$ErrorActionPreference='Stop'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$oripaState=Join-Path $oripaRoot '.local\app-processes.json'
$oripaJar=Join-Path $oripaRoot 'backend\target\oripa-mock-backend-0.2.0.jar'
$oripaVite=Join-Path $oripaRoot 'node_modules\vite\bin\vite.js'
$oripaViteConfig=Join-Path $oripaRoot 'apps\mobile\vite.config.ts'
function Get-OripaOwnedProcess($processId,$kind){
  if(!$processId){return $null}
  $p=Get-CimInstance Win32_Process -Filter "ProcessId=$processId" -ErrorAction Stop
  if(!$p){return $null}
  $expected=if($kind -eq 'api'){$oripaJar}else{$oripaVite}
  if(!$p.CommandLine -or !$p.CommandLine.Contains($expected)){throw "Recorded $kind PID now belongs to another command. Refusing to change it."}
  return $p
}
$state=$null
if(Test-Path -LiteralPath $oripaState){$state=Get-Content -Raw -LiteralPath $oripaState | ConvertFrom-Json}
$apiProcess=if($state){Get-OripaOwnedProcess $state.apiPid 'api'}else{$null}
$uiProcess=if($state){Get-OripaOwnedProcess $state.uiPid 'ui'}else{$null}
if($Action -eq 'Status'){
  [pscustomobject]@{apiRunning=($null -ne $apiProcess);uiRunning=($null -ne $uiProcess);database=if($state){$state.database}else{'not-started'};apiUrl='http://127.0.0.1:8087/api/v1/mock/health';uiUrl='http://127.0.0.1:5176/'} | ConvertTo-Json
  exit 0
}
if($Action -eq 'Stop'){
  foreach($p in @($uiProcess,$apiProcess)){if($p){Stop-Process -Id $p.ProcessId -ErrorAction Stop}}
  # Wait for only the just-stopped application ports; never kill a new listener.
  $oripaStopDeadline=[DateTime]::UtcNow.AddSeconds(10)
  while([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners() | Where-Object {$_.Port -in @(8087,5176)}){
    if([DateTime]::UtcNow -ge $oripaStopDeadline){throw 'Application ports have not been released. Inspect actual state; no additional process was stopped.'}
    Start-Sleep -Milliseconds 100
  }
  if(Test-Path -LiteralPath $oripaState){Remove-Item -LiteralPath $oripaState}
  Write-Host 'Only recorded, command-verified ORIPA API/UI processes stopped. PostgreSQL remains running.'
  exit 0
}
if($apiProcess -or $uiProcess){throw 'Recorded API/UI is already running. Use Status or Stop; no process was replaced.'}
foreach($port in @(8087,5176)){
  if([Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners() | Where-Object {$_.Port -eq $port}){throw "Port $port is occupied. No unrelated process was stopped."}
}
if(!(Test-Path -LiteralPath $oripaJar)){throw 'Build the backend JAR first.'}
if(!(Test-Path -LiteralPath $oripaVite)){throw 'Existing frontend dependencies are missing.'}
$configFile=Join-Path $oripaRoot '.local\private\database.json'
if(!(Test-Path -LiteralPath $configFile)){throw 'Approved dedicated DB configuration is missing.'}
$oripaShell=(Get-Process -Id $PID).Path
& $oripaShell -NoProfile -File (Join-Path $PSScriptRoot 'Start-LocalDb.ps1')
if($LASTEXITCODE -ne 0){throw 'Dedicated PostgreSQL is not ready.'}
$config=Get-Content -Raw -LiteralPath $configFile | ConvertFrom-Json
$oldIdle=$env:ORIPA_SESSION_IDLE_SECONDS
$oldWorker=$env:ORIPA_WORKER_ENABLED
$oldPassword=$env:ORIPA_DB_PASSWORD;$oldUrl=$env:ORIPA_DB_URL;$oldUser=$env:ORIPA_DB_USER;$oldMode=$env:VITE_DATA_MODE
try{
  $env:ORIPA_SESSION_IDLE_SECONDS=[string]$SessionIdleSeconds
  $env:ORIPA_WORKER_ENABLED=if($PauseWorker){'false'}else{'true'}
  $env:ORIPA_DB_PASSWORD=$config.password;$env:ORIPA_DB_USER=$config.user
  $env:ORIPA_DB_URL="jdbc:postgresql://127.0.0.1:55437/oripa_mock_$Database"
  $api=Start-Process -FilePath (Get-Command java).Source -ArgumentList @('-jar',('"'+$oripaJar+'"')) -WorkingDirectory $oripaRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $oripaRoot '.local\api.stdout.log') -RedirectStandardError (Join-Path $oripaRoot '.local\api.stderr.log') -PassThru
  # Do not give DB credentials to the UI process.
  $env:ORIPA_DB_PASSWORD=$oldPassword;$env:ORIPA_DB_URL=$oldUrl;$env:ORIPA_DB_USER=$oldUser
  $env:VITE_DATA_MODE='SERVER'
  $ui=Start-Process -FilePath (Get-Command node).Source -ArgumentList @(('"'+$oripaVite+'"'),'--config',('"'+$oripaViteConfig+'"'),'--host','127.0.0.1','--port','5176') -WorkingDirectory $oripaRoot -WindowStyle Hidden -RedirectStandardOutput (Join-Path $oripaRoot '.local\ui.stdout.log') -RedirectStandardError (Join-Path $oripaRoot '.local\ui.stderr.log') -PassThru
  @{apiPid=$api.Id;uiPid=$ui.Id;database="oripa_mock_$Database";startedAt=[DateTime]::UtcNow.ToString('o')} | ConvertTo-Json | Set-Content -LiteralPath $oripaState -Encoding utf8
}finally{$env:ORIPA_DB_PASSWORD=$oldPassword;$env:ORIPA_DB_URL=$oldUrl;$env:ORIPA_DB_USER=$oldUser;$env:VITE_DATA_MODE=$oldMode;$env:ORIPA_WORKER_ENABLED=$oldWorker;$env:ORIPA_SESSION_IDLE_SECONDS=$oldIdle}
$ready=$false
$oripaDeadline=[DateTime]::UtcNow.AddSeconds(90)
while([DateTime]::UtcNow -lt $oripaDeadline){
  try{$health=Invoke-RestMethod -Uri 'http://127.0.0.1:8087/api/v1/mock/health' -TimeoutSec 1;if($health.data.status -eq 'UP' -and $health.meta.mode -eq 'MOCK' -and $health.meta.realMoneyMoved -eq $false){$ready=$true;break}}catch{}
  Start-Sleep -Milliseconds 500
}
if(!$ready){throw 'API health timeout. Inspect .local logs and Local-App Status; process state retained for safe Stop.'}
Write-Host "ORIPA MOCK ready: http://127.0.0.1:5176/ ; API 8087 ; database oripa_mock_$Database ; real money never moves."
