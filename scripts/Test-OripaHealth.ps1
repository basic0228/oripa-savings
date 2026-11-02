#requires -Version 7.2
param(
 [string]$BaseUri='http://127.0.0.1:8087',
 [ValidateRange(100,60000)][int]$MaxLatencyMs=3000,
 [ValidateRange(1,20)][int]$AlertAfter=3
)
$ErrorActionPreference='Stop'
$root=Split-Path -Parent $PSScriptRoot
$target=$null;$stateDir=Join-Path $root '.local/private/ops-health'
try {
 $target=[Uri]$BaseUri
 if($target.Query -or $target.Fragment -or $target.UserInfo -or $target.AbsolutePath -ne '/' -or -not(($target.Scheme -eq 'http' -and $target.Host -eq '127.0.0.1') -or $BaseUri.TrimEnd('/') -eq 'https://oripa-app-production.up.railway.app')){throw 'INVALID_HEALTH_ORIGIN'}
 if(-not(Test-Path -LiteralPath $stateDir)){New-Item -ItemType Directory -Path $stateDir|Out-Null}
 $key=if($target.IsLoopback){'local-'+$target.Port}else{'public'}
 $statePath=Join-Path $stateDir ($key+'.json')
 $previous=if(Test-Path -LiteralPath $statePath){Get-Content -Raw -LiteralPath $statePath|ConvertFrom-Json}else{@{failures=0}}
 $timer=[Diagnostics.Stopwatch]::StartNew()
 $code='HEALTH_UNAVAILABLE';$ok=$false;$requestId=$null
 try{
  $response=Invoke-WebRequest -Uri ($BaseUri.TrimEnd('/')+'/api/v1/mock/health') -TimeoutSec 8 -SkipHttpErrorCheck
  $body=$response.Content|ConvertFrom-Json
  $ok=$response.StatusCode -eq 200 -and $body.meta.mode -eq 'MOCK' -and $body.meta.realMoneyMoved -eq $false -and $body.data.status -eq 'UP'
  $id=[string]$body.meta.requestId
  if($id -match '^[a-fA-F0-9-]{36}$'){$requestId=$id}
  if($ok){$code='UP'}else{$code='HEALTH_INVALID_RESPONSE'}
 }catch{}
 $timer.Stop()
 if($ok -and $timer.ElapsedMilliseconds -gt $MaxLatencyMs){$ok=$false;$code='HEALTH_SLOW'}
 $failures=if($ok){0}else{[int]$previous.failures+1}
 $record=@{at=[DateTimeOffset]::UtcNow.ToString('o');ok=$ok;code=$code;durationMs=$timer.ElapsedMilliseconds;failures=$failures;alert=$failures -ge $AlertAfter;requestId=$requestId;delivery='LOCAL_RECORD_ONLY'}
 $record|ConvertTo-Json|Set-Content -LiteralPath $statePath -Encoding utf8NoBOM
 $record|ConvertTo-Json
 if(-not $ok){exit 1}
}catch{
 @{ok=$false;code='HEALTH_CHECK_SETUP_FAILED';delivery='LOCAL_RECORD_ONLY'}|ConvertTo-Json
 exit 1
}
