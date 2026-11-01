$ErrorActionPreference='Stop'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$oripaData=Join-Path $oripaRoot '.local\postgres-data'
$oripaPgCtl=Join-Path $oripaRoot '.local\tools\pgsql\bin\pg_ctl.exe'
if(!(Test-Path -LiteralPath (Join-Path $oripaData 'PG_VERSION'))){throw 'Dedicated DB is not initialized. No existing DB will be used.'}
& $oripaPgCtl status -D $oripaData
if($LASTEXITCODE -eq 0){Write-Host 'Dedicated PostgreSQL is already running.';exit 0}
$oripaPortInUse=[Net.NetworkInformation.IPGlobalProperties]::GetIPGlobalProperties().GetActiveTcpListeners() | Where-Object {$_.Port -eq 55437}
if($oripaPortInUse){throw 'Port 55437 is occupied; no existing process was changed.'}
$oripaCtl=Start-Process -FilePath $oripaPgCtl -ArgumentList @('start','-D',('"'+$oripaData+'"'),'-l',('"'+(Join-Path $oripaRoot '.local\postgres.log')+'"'),'-w','-t','20') -WindowStyle Hidden -RedirectStandardOutput (Join-Path $oripaRoot '.local\pg-control.stdout.log') -RedirectStandardError (Join-Path $oripaRoot '.local\pg-control.stderr.log') -PassThru
if(!$oripaCtl.WaitForExit(25000)){throw 'PG control timeout; inspect actual state before retrying.'}
$oripaCtl.Refresh()
if($oripaCtl.ExitCode -ne 0){throw 'Dedicated PostgreSQL startup failed. Inspect .local/pg-control.stderr.log.'}
Write-Host 'Dedicated PostgreSQL started on 127.0.0.1:55437.'
