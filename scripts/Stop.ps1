param([switch]$KeepDatabase)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
foreach($name in @('backend','simulator')){
 $file="$root\data\$name.pid"
 if(Test-Path $file){
  $ownedId=[int](Get-Content $file)
  $owned=Get-CimInstance Win32_Process -Filter "ProcessId=$ownedId" -ErrorAction SilentlyContinue
  if($owned -and $owned.CommandLine.Contains($root)){
   Stop-Process -Id $ownedId
   Wait-Process -Id $ownedId -ErrorAction SilentlyContinue
   Write-Host "Stopped $name"
  }
 }
}
if(!$KeepDatabase){& "$root\tools\pgsql\bin\pg_ctl.exe" -D "$root\data\postgres" -m fast stop}
