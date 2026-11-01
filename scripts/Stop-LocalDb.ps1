$ErrorActionPreference='Stop'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$oripaData=Join-Path $oripaRoot '.local\postgres-data'
$oripaPgCtl=Join-Path $oripaRoot '.local\tools\pgsql\bin\pg_ctl.exe'
if(!(Test-Path -LiteralPath (Join-Path $oripaData 'PG_VERSION'))){throw 'Dedicated DB directory missing.'}
& $oripaPgCtl status -D $oripaData
if($LASTEXITCODE -ne 0){Write-Host 'Dedicated DB is not running.';exit 0}
& $oripaPgCtl stop -D $oripaData -m fast -w -t 20
if($LASTEXITCODE -ne 0){throw 'Dedicated DB stop failed.'}
