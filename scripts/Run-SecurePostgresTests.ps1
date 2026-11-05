# Windows PowerShell 5.1, interactive LOCAL PC only. No credentials in arguments/files.
param([switch]$CheckOnly,[switch]$DisposableCluster)
$ErrorActionPreference='Stop'
# A new Windows PowerShell 5 process can inherit PowerShell 7 module paths.
# Use its own trusted built-in modules in THIS process only; no user/system setting.
$env:PSModulePath=Join-Path $PSHOME 'Modules'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$oripaPython=Join-Path $env:LOCALAPPDATA 'Programs\Python\Python313\python.exe'
$oripaRunner=Join-Path $PSScriptRoot $(if($DisposableCluster){'disposable_postgres_runner.py'}else{'secure_postgres_runner.py'})
foreach($oripaPath in @($oripaPython,$oripaRunner,(Join-Path $oripaRoot '.local\tools\pgsql\bin\psql.exe'),(Join-Path $oripaRoot '.local\tools\apache-maven-3.10.0\bin\mvn.cmd'))){if(!(Test-Path -LiteralPath $oripaPath -PathType Leaf)){throw 'Existing local tools are missing. No install or credential prompt was attempted.'}}
if($DisposableCluster){
 foreach($oripaTool in @('initdb.exe','pg_ctl.exe','postgres.exe')){if(!(Test-Path -LiteralPath (Join-Path $oripaRoot ('.local\tools\pgsql\bin\'+$oripaTool)) -PathType Leaf)){throw 'Existing PostgreSQL tools missing; no install attempted.'}}
}
if($CheckOnly){Write-Host 'Tools present. No credential prompt, database connection, or test was executed.';exit 0}
if($DisposableCluster){
 & $oripaPython $oripaRunner --root $oripaRoot
 exit $LASTEXITCODE
}
Write-Host 'Creates only a new disposable test DB on 127.0.0.1:55437 using existing roles. Existing dev/test/production DBs are not used.'
Write-Host 'Enter existing ORIPA DB passwords, not Windows or website passwords. Cancel if unavailable. Nothing is reset.'
$oripaOwner=$null;$oripaApp=$null;$oripaProcess=$null;$oripaPayload=$null
try{
 $oripaOwner=Get-Credential -UserName 'oripa_owner' -Message 'Existing ORIPA DB owner credential: creates/removes only this run disposable DB'
 if($null -eq $oripaOwner -or $oripaOwner.UserName -cne 'oripa_owner'){throw 'Owner input cancelled or wrong role. No DB operation was started.'}
 $oripaApp=Get-Credential -UserName 'oripa_app' -Message 'Existing ORIPA DB app credential: used only by the isolated tests'
 if($null -eq $oripaApp -or $oripaApp.UserName -cne 'oripa_app'){throw 'App input cancelled or wrong role. No DB operation was started.'}
 # Encoding is solely framing for an anonymous stdin pipe, not encryption/storage.
 $oripaOwnerText=$oripaOwner.GetNetworkCredential().Password
 $oripaAppText=$oripaApp.GetNetworkCredential().Password
 if([string]::IsNullOrEmpty($oripaOwnerText) -or [string]::IsNullOrEmpty($oripaAppText)){throw 'Empty credential. No DB operation was started.'}
 $oripaPayload="ORIPA-SECURE-TESTS-V1`n"+[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($oripaOwnerText))+"`n"+[Convert]::ToBase64String([Text.Encoding]::UTF8.GetBytes($oripaAppText))+"`n"
 $oripaInfo=New-Object System.Diagnostics.ProcessStartInfo
 $oripaInfo.FileName=$oripaPython
 $oripaInfo.Arguments='"'+$oripaRunner+'" --root "'+$oripaRoot+'"'
 $oripaInfo.WorkingDirectory=$oripaRoot
 $oripaInfo.UseShellExecute=$false;$oripaInfo.CreateNoWindow=$true
 $oripaInfo.RedirectStandardInput=$true;$oripaInfo.RedirectStandardOutput=$true;$oripaInfo.RedirectStandardError=$true
 # Only runtime location variables, never inherited auth, bank tokens, or persistent secret settings.
 $oripaInfo.EnvironmentVariables.Clear()
 foreach($oripaName in @('PATH','SystemRoot','TEMP','TMP','COMSPEC','JAVA_HOME')){$oripaValue=[Environment]::GetEnvironmentVariable($oripaName);if($oripaValue){$oripaInfo.EnvironmentVariables[$oripaName]=$oripaValue}}
 $oripaProcess=New-Object System.Diagnostics.Process
 $oripaProcess.StartInfo=$oripaInfo
 if(!$oripaProcess.Start()){throw 'Local runner did not start.'}
 $oripaOut=$oripaProcess.StandardOutput.ReadToEndAsync();$oripaErr=$oripaProcess.StandardError.ReadToEndAsync()
 $oripaProcess.StandardInput.Write($oripaPayload);$oripaProcess.StandardInput.Close()
 $oripaPayload=$null;$oripaOwnerText=$null;$oripaAppText=$null
 while(!$oripaProcess.WaitForExit(1000)){}
 # Do not echo raw child output, errors or exception values.
 $oripaSafe=$null
 foreach($oripaLine in $oripaOut.Result.Split("`n")){if($oripaLine.StartsWith('ORIPA_SAFE_RESULT=')){try{$oripaSafe=$oripaLine.Substring(18)|ConvertFrom-Json}catch{}}}
 $null=$oripaErr.Result
 if($null -eq $oripaSafe){throw 'Runner ended without a safe result. Inspect only the named run result; do not retry uncertain DB creation.'}
 if($oripaSafe.ok -isnot [bool] -or $oripaSafe.cleanup -notin @('REMOVED','NOT_CREATED','CREATION_UNCERTAIN','MANUAL_REVIEW_REQUIRED')){throw 'Runner returned an invalid result. No raw output is displayed.'}
 if($oripaSafe.ok -eq $true){foreach($oripaCount in @($oripaSafe.passed,$oripaSafe.skipped)){if(($oripaCount -isnot [int] -and $oripaCount -isnot [long]) -or $oripaCount -lt 0 -or $oripaCount -gt 100000){throw 'Runner returned invalid test counts. No raw output is displayed.'}}}
 if($oripaSafe.ok -eq $true){Write-Host ('PASS: '+[int]$oripaSafe.passed+' tests; skipped '+[int]$oripaSafe.skipped)}else{Write-Host 'NOT PASSED. See the per-run safe report under test-results/secure-db-run-*.'}
 if($oripaSafe.cleanup -ne 'REMOVED'){Write-Host 'Cleanup incomplete/uncertain. The safe run report identifies the disposable target. No existing DB was removed.'}
 exit $oripaProcess.ExitCode
}finally{
 $oripaPayload=$null;$oripaOwnerText=$null;$oripaAppText=$null;$oripaOwner=$null;$oripaApp=$null
 if($oripaProcess){$oripaProcess.Dispose()}
}
