param()
$ErrorActionPreference='Stop'
$oripaRoot=Split-Path -Parent $PSScriptRoot
$oripaTools=Join-Path $oripaRoot '.local\tools'
New-Item -ItemType Directory -Path $oripaTools -Force | Out-Null
function Receive-Verified($url,$file,$algorithm,$expected) {
  if(!(Test-Path -LiteralPath $file)){Invoke-WebRequest -Uri $url -OutFile $file -UseBasicParsing}
  $actual=(Get-FileHash -LiteralPath $file -Algorithm $algorithm).Hash
  if($actual -ne $expected){throw "Download hash mismatch: $file"}
}
$oripaMaven=Join-Path $oripaTools 'apache-maven-3.10.0\bin\mvn.cmd'
if(!(Test-Path -LiteralPath $oripaMaven)){
  $archive=Join-Path $oripaTools 'maven.zip'
  Receive-Verified 'https://dlcdn.apache.org/maven/maven-3/3.10.0/binaries/apache-maven-3.10.0-bin.zip' $archive 'SHA512' '22d31676d5b92ed53308c19ecded3245d0efd0cddfec51ec7bab62f4f13ad70ddddceff8e62940e0e8e2421f3cde8106737f4becec0aa034ffeff2a754e88337'
  Expand-Archive -LiteralPath $archive -DestinationPath $oripaTools
}
$oripaPg=Join-Path $oripaTools 'pgsql\bin\postgres.exe'
if(!(Test-Path -LiteralPath $oripaPg)){
  $archive=Join-Path $oripaTools 'postgresql-17.zip'
  Receive-Verified 'https://sbp.enterprisedb.com/getfile.jsp?fileid=1260616' $archive 'SHA256' '80379b2c04d51c30225532e0ae04509899141e9957ed096fe749d7fd9df8f82f'
  Add-Type -AssemblyName System.IO.Compression.FileSystem
  $zip=[IO.Compression.ZipFile]::OpenRead($archive)
  try{
    foreach($entry in $zip.Entries){
      if($entry.FullName -notmatch '^pgsql/(bin/|lib/|share/|server_license\.txt$|commandlinetools_3rd_party_licenses\.txt$)'){continue}
      $dest=[IO.Path]::GetFullPath((Join-Path $oripaTools $entry.FullName))
      if(!$dest.StartsWith([IO.Path]::GetFullPath($oripaTools)+[IO.Path]::DirectorySeparatorChar,[StringComparison]::OrdinalIgnoreCase)){throw 'Unsafe archive path'}
      if($entry.FullName.EndsWith('/')){New-Item -ItemType Directory -Path $dest -Force | Out-Null;continue}
      New-Item -ItemType Directory -Path (Split-Path $dest) -Force | Out-Null
      [IO.Compression.ZipFileExtensions]::ExtractToFile($entry,$dest,$false)
    }
  }finally{$zip.Dispose()}
}
& $oripaMaven -v
& $oripaPg --version
if($LASTEXITCODE -ne 0){throw 'Runtime check failed'}
Write-Host 'Project-local tools ready. No database, role or Windows service was created.'
