param([ValidateSet('dev','test')][string]$Database='test',[switch]$Apply,[string]$RollbackSnapshot)
$ErrorActionPreference='Stop'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$oripaPg=Join-Path $oripaRoot '.local\tools\pgsql\bin'
$oripaPrivate=Join-Path $oripaRoot '.local\private'
$oripaStore=Join-Path $oripaPrivate 'catalog-import'
$oripaConfig=Get-Content -Raw -LiteralPath (Join-Path $oripaPrivate 'database.json') | ConvertFrom-Json
$oripaTarget="oripa_mock_$Database"
function Run-CatalogProcess([string]$binary,[string[]]$arguments,[string]$secretName,[string]$secretValue) {
 $p=[Diagnostics.ProcessStartInfo]::new();$p.FileName=$binary;$p.UseShellExecute=$false;$p.CreateNoWindow=$true
 $p.RedirectStandardOutput=$true;$p.RedirectStandardError=$true;$p.StandardOutputEncoding=[Text.UTF8Encoding]::new()
 foreach($a in $arguments){[void]$p.ArgumentList.Add($a)}
 $p.Environment[$secretName]=$secretValue
 try{$child=[Diagnostics.Process]::Start($p);$outTask=$child.StandardOutput.ReadToEndAsync();$errTask=$child.StandardError.ReadToEndAsync();if(!$child.WaitForExit(120000)){$child.Kill();throw 'Catalog operation timed out'};$out=$outTask.GetAwaiter().GetResult();$err=$errTask.GetAwaiter().GetResult()
 if($child.ExitCode -ne 0){$code='CATALOG_OPERATION_FAILED';if($err -match 'ERROR\s+(\d+)\s+\(([A-Z0-9]+)\)'){$code='MYSQL_ERROR_'+$matches[1]+'_'+$matches[2]};throw $code};return $out
 }finally{$p.Environment.Remove($secretName)|Out-Null}
}
$pgArgs=@('-X','-h','127.0.0.1','-p','55437','-U',$oripaConfig.user,'-d',$oripaTarget,'-v','ON_ERROR_STOP=1','-A','-t')
if($RollbackSnapshot){
 if(!$Apply){throw 'Rollback requires -Apply and the exact current imported snapshot UUID.'}
 $sid=[Guid]::Parse($RollbackSnapshot).ToString()
 $rollbackSql="BEGIN; SET LOCAL search_path TO oripa_mock,pg_catalog; SELECT pg_advisory_xact_lock(hashtext('oripa-local-catalog-import')); UPDATE catalog_current c SET snapshot_id=s.previous_snapshot_id FROM catalog_snapshot s WHERE c.snapshot_id=s.snapshot_id AND s.snapshot_id='$sid'; SELECT coalesce(snapshot_id::text,'EMPTY') FROM catalog_current; COMMIT;"
 $out=Run-CatalogProcess (Join-Path $oripaPg 'psql.exe') ($pgArgs+@('-c',$rollbackSql)) 'PGPASSWORD' $oripaConfig.password
 Write-Output $out;exit 0
}
$source=@{}
foreach($line in [IO.File]::ReadLines('C:\ogok\backend\.env.local')){$v=$line.Trim();if(!$v -or $v.StartsWith('#') -or !$v.Contains('=')){continue};$parts=$v.Split('=',2);$key=$parts[0].Trim();if($key -in @('DB_URL','DB_USERNAME','DB_PASSWORD')){$source[$key]=$parts[1].Trim().Trim('"').Trim("'")}}
foreach($key in @('DB_URL','DB_USERNAME','DB_PASSWORD')){if([string]::IsNullOrWhiteSpace($source[$key])){throw 'Existing source configuration is incomplete. No empty/default credential attempt.'}}
$uri=[Uri]($source.DB_URL -replace '^jdbc:','')
if(!$source.DB_URL.StartsWith('jdbc:mysql://') -or $uri.Host -notin @('localhost','127.0.0.1') -or $uri.Port -ne 3306 -or $uri.AbsolutePath -ne '/trading_card_manager' -or $uri.UserInfo){throw 'Source must be the approved local catalog DB'}
$query=@'
START TRANSACTION WITH CONSISTENT SNAPSHOT, READ ONLY;
SELECT JSON_OBJECT('type','series','id',id,'name',series_name,'language',language,'code',series_code,'sourceProvider',source_provider,'sourceId',source_id,'sourceUrl',source_url,'releaseDate',release_date,'description',description) FROM card_series ORDER BY id;
SELECT JSON_OBJECT('type','boxes','id',id,'seriesId',series_id,'name',box_name,'imageUrl',box_image_url,'packCount',pack_count,'sourceListPrice',list_price,'sourceProvider',source_provider,'sourceId',source_id,'sourceUrl',source_url,'releaseDate',release_date,'hasPromotion',has_promotion,'description',description) FROM box_products ORDER BY id;
SELECT JSON_OBJECT('type','packs','id',id,'boxId',box_id,'name',pack_name,'imageUrl',pack_image_url,'cardsPerPack',cards_per_pack,'sourceListPrice',list_price,'promotionPack',promotion_pack,'description',description) FROM pack_products ORDER BY id;
SELECT JSON_OBJECT('type','cards','id',id,'name',card_name,'cardNumber',card_number,'language',language,'rarity',rarity,'illustrator',illustrator,'promotionCard',promotion_card,'seriesName',series_name,'boxName',box_name,'imageUrl',card_image_url,'sourceProvider',source_provider,'sourceId',source_id,'sourceUrl',source_url) FROM cards ORDER BY id;
SELECT JSON_OBJECT('type','inclusions','id',id,'cardId',card_id,'boxId',box_id,'hitCard',hit_card,'pullRank',pull_rank,'note',note) FROM card_inclusions ORDER BY id;
ROLLBACK;
'@
try{$data=Run-CatalogProcess 'C:\Program Files\MySQL\MySQL Server 8.0\bin\mysql.exe' @('--no-defaults','--protocol=TCP',('--host='+$uri.Host),'--port=3306',('--user='+$source.DB_USERNAME),'--database=trading_card_manager','--batch','--raw','--skip-column-names','--default-character-set=utf8mb4','--connect-timeout=5',('--execute='+$query)) 'MYSQL_PWD' $source.DB_PASSWORD}finally{$source.Clear()}
$lines=@($data -split '\r?\n' | Where-Object {$_})
$counts=@{};foreach($line in $lines){$row=$line|ConvertFrom-Json;if($row.type -notin @('series','boxes','packs','cards','inclusions')){throw 'Unexpected source row'};if(!$counts.ContainsKey($row.type)){$counts[$row.type]=0};$counts[$row.type]++}
if(!$counts.cards){throw 'Source catalog empty; no change made'}
$bytes=[Text.UTF8Encoding]::new($false).GetBytes(($lines -join "`n")+"`n")
$hash=[Convert]::ToHexString([Security.Cryptography.SHA256]::HashData($bytes)).ToLowerInvariant()
if(!$Apply){@{mode='DRY_RUN';target=$oripaTarget;sourceHash=$hash;counts=$counts;sourceWrites=0;targetWrites=0}|ConvertTo-Json;exit 0}
New-Item -ItemType Directory -Path $oripaStore -Force|Out-Null
$stamp=[DateTime]::UtcNow.ToString('yyyyMMdd-HHmmss-fff')
$backup=Join-Path $oripaStore "$Database-before-$stamp.dump"
Run-CatalogProcess (Join-Path $oripaPg 'pg_dump.exe') @('-h','127.0.0.1','-p','55437','-U',$oripaConfig.user,'-d',$oripaTarget,'--format=custom',('--file='+$backup)) 'PGPASSWORD' $oripaConfig.password|Out-Null
if(!(Test-Path -LiteralPath $backup) -or (Get-Item -LiteralPath $backup).Length -eq 0){throw 'Backup not confirmed; import not attempted'}
$file=Join-Path $oripaStore "$hash.jsonl"
if(!(Test-Path -LiteralPath $file)){[IO.File]::WriteAllBytes($file,$bytes)}
if((Get-FileHash -LiteralPath $file -Algorithm SHA256).Hash.ToLowerInvariant() -ne $hash){throw 'Stored catalog bytes do not match their source hash; no import attempted'}
$sql=(Get-Content -Raw -Encoding UTF8 -LiteralPath (Join-Path $PSScriptRoot 'catalog-import.sql')).Replace('__SOURCE_HASH__',$hash).Replace('__SNAPSHOT_ID__',[Guid]::NewGuid().ToString()).Replace('__DATA_FILE__',$file.Replace('\','/').Replace("'","''"))
$sqlFile=Join-Path $oripaStore "$Database-import-$stamp.sql"
[IO.File]::WriteAllText($sqlFile,$sql,[Text.UTF8Encoding]::new($false))
$out=Run-CatalogProcess (Join-Path $oripaPg 'psql.exe') ($pgArgs+@('-f',$sqlFile)) 'PGPASSWORD' $oripaConfig.password
$result=@{mode='APPLIED_LOCAL_ONLY';target=$oripaTarget;sourceHash=$hash;counts=$counts;backup=$backup;backupSha256=(Get-FileHash -LiteralPath $backup -Algorithm SHA256).Hash;importResult=$out;sourceWrites=0;securityChanges=0}
$result|ConvertTo-Json -Depth 4|Set-Content -LiteralPath (Join-Path $oripaStore "$Database-result-$stamp.json") -Encoding UTF8
$result|ConvertTo-Json -Depth 4
