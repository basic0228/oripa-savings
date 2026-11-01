param([ValidateSet('run','test','build')][string]$Action='run',[switch]$UnitOnly,[switch]$Offline)
if($UnitOnly -and $Action -ne 'test'){throw '-UnitOnly is valid for test only.'}
$ErrorActionPreference='Stop'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$oripaMaven=Join-Path $oripaRoot '.local\tools\apache-maven-3.10.0\bin\mvn.cmd'
$oripaConfig=Join-Path $oripaRoot '.local\private\database.json'
if(!(Test-Path -LiteralPath $oripaMaven)){throw 'Run Install-LocalTools.ps1 first.'}
if($Action -eq 'test' -and !$UnitOnly){
  $oripaRunningState=Join-Path $oripaRoot '.local\app-processes.json'
  if(Test-Path -LiteralPath $oripaRunningState){
    $oripaRunning=Get-Content -Raw -LiteralPath $oripaRunningState|ConvertFrom-Json
    if($oripaRunning.database -eq 'oripa_mock_test' -and (Get-Process -Id $oripaRunning.apiPid -ErrorAction SilentlyContinue)){throw 'TEST_DATABASE_BUSY: stop the owned test API/UI before Java tests. No process was changed.'}
  }
}
$configuration=$null
if($UnitOnly -or !(Test-Path -LiteralPath $oripaConfig)){Remove-Item Env:ORIPA_TEST_DB_URL -ErrorAction SilentlyContinue}
if(!$UnitOnly -and (Test-Path -LiteralPath $oripaConfig)){
  $configuration=Get-Content -Raw -LiteralPath $oripaConfig | ConvertFrom-Json
  $env:ORIPA_DB_URL="jdbc:postgresql://127.0.0.1:55437/oripa_mock_dev"
  $env:ORIPA_DB_USER=$configuration.user
  $env:ORIPA_DB_PASSWORD=$configuration.password
}
if($Action -eq 'run' -and !$configuration){throw 'Dedicated DB credentials are not approved/configured. No browser fallback or existing DB will be used.'}
if($Action -eq 'test'){
  if(!$configuration){Write-Host 'No DB credentials: Java unit tests only; PostgreSQL tests will be skipped.'}
  else{$env:ORIPA_TEST_DB_URL='jdbc:postgresql://127.0.0.1:55437/oripa_mock_test'}
}
try{
  Push-Location $oripaRoot
  $oripaArgs=@('-f','backend/pom.xml',"-Dmaven.repo.local=$(Join-Path $oripaRoot '.local\m2')")
  if($Offline){$oripaArgs+='-o'}
  if($Action -eq 'run'){$oripaArgs+='spring-boot:run'}
  elseif($Action -eq 'test'){$oripaArgs+='test'}
  else{$oripaArgs+=@('-DskipTests','package')}
  & $oripaMaven @oripaArgs
  if($LASTEXITCODE -ne 0){throw "Backend $Action failed; inspect Maven output."}
}finally{
  Pop-Location
  Remove-Item Env:ORIPA_DB_PASSWORD -ErrorAction SilentlyContinue
  Remove-Item Env:ORIPA_TEST_DB_URL -ErrorAction SilentlyContinue
}
