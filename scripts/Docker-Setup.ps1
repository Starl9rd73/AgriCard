param([int]$Port=8180)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
Push-Location $root
try{
 & docker info --format '{{.ServerVersion}}'
 if($LASTEXITCODE){throw 'Start Docker Desktop with Linux containers, then retry.'}
 if(!(Test-Path "$root\.env")){
  $random=[Security.Cryptography.RandomNumberGenerator]::Create()
  function Hex([int]$count){$bytes=New-Object byte[] $count;$random.GetBytes($bytes);[BitConverter]::ToString($bytes).Replace('-','').ToLowerInvariant()}
  $text="WEB_PORT=$Port`nDB_PASSWORD=$(Hex 24)`nAGRI_MASTER_KEY=$(Hex 32)`nADMIN_PASSWORD=AgriAdmin@2026`n"
  [IO.File]::WriteAllText("$root\.env",$text,[Text.UTF8Encoding]::new($false))
 }
 $composeArgs=@('compose')
 if((Get-Content "$root\.env" -Raw) -match '(?m)^ORACLE_SIMULATOR_DIR=' -and (Test-Path "$root\card\build\cap")){
  $composeArgs+=@('-f','compose.yaml','-f','compose.card.yaml')
 }
 & docker @composeArgs up -d --build --wait --wait-timeout 240
 if($LASTEXITCODE){throw 'Docker startup failed. Inspect docker compose logs. Existing volumes were preserved.'}
 Write-Host "Docker DB + BE + FE ready. See WEB_PORT in .env (initial request: $Port). Card setup is separate." -ForegroundColor Green
}finally{Pop-Location}
