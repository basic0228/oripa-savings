param()
$ErrorActionPreference='Stop'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$checkRoot=Join-Path $oripaRoot ('.local\deploy-check-'+[Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Path (Join-Path $checkRoot 'backend') | Out-Null
Copy-Item -LiteralPath (Join-Path $oripaRoot 'backend\src') -Destination (Join-Path $checkRoot 'backend\src') -Recurse
Copy-Item -LiteralPath (Join-Path $oripaRoot 'backend\pom.xml') -Destination (Join-Path $checkRoot 'backend\pom.xml')
Copy-Item -LiteralPath (Join-Path $oripaRoot 'dist-server') -Destination (Join-Path $checkRoot 'dist-server') -Recurse
$config=Get-Content -Raw -LiteralPath (Join-Path $oripaRoot '.local\private\database.json') -Encoding utf8 | ConvertFrom-Json
$env:ORIPA_DB_USER=$config.user;$env:ORIPA_DB_PASSWORD=$config.password;$env:ORIPA_TEST_DB_URL='jdbc:postgresql://127.0.0.1:55437/oripa_mock_test'
# Bound test-only pools: multiple Spring contexts share the dedicated small local cluster.
$oldMaximumPool=$env:SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE
$oldMinimumIdle=$env:SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE
$env:SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE='2';$env:SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE='1'
try{
  & (Join-Path $oripaRoot '.local\tools\apache-maven-3.10.0\bin\mvn.cmd') -o -B -f (Join-Path $checkRoot 'backend\pom.xml') "-Dmaven.repo.local=$(Join-Path $oripaRoot '.local\m2')" -Ppublic-web verify
  if($LASTEXITCODE -ne 0){throw 'Deployment preflight tests failed.'}
  @{path=$checkRoot;at=[DateTime]::UtcNow.ToString('o')} | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $oripaRoot 'test-results\deployment-preflight-path.json') -Encoding utf8
  Write-Host "Isolated preflight passed: $checkRoot. Existing API JAR and processes were not replaced."
}finally{Remove-Item Env:ORIPA_DB_PASSWORD;Remove-Item Env:ORIPA_TEST_DB_URL;$env:SPRING_DATASOURCE_HIKARI_MAXIMUM_POOL_SIZE=$oldMaximumPool;$env:SPRING_DATASOURCE_HIKARI_MINIMUM_IDLE=$oldMinimumIdle}
