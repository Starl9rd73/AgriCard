$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
if(Test-Path "$root\data\postgres\PG_VERSION"){throw 'Database already exists. Restore only into a new transfer folder.'}
$cfg=Get-Content "$root\data\config.json" -Raw|ConvertFrom-Json
$env:PGPASSWORD=$cfg.dbPassword
$pg="$root\tools\pgsql\bin"
if(Get-NetTCPConnection -State Listen -LocalPort 55432 -ErrorAction SilentlyContinue){throw 'Port 55432 is in use. Stop the other AgriCard instance before restoring.'}
$pw=Join-Path $root 'data\pg-password.txt'
[IO.File]::WriteAllText($pw,$cfg.dbPassword,[Text.UTF8Encoding]::new($false))
try{& "$pg\initdb.exe" -D "$root\data\postgres" -U agricard "--pwfile=$pw" -A scram-sha-256 -E UTF8 --locale=C
 if($LASTEXITCODE){throw 'initdb failed'}
}finally{Remove-Item -LiteralPath $pw -ErrorAction SilentlyContinue}
New-Item -ItemType Directory -Force "$root\logs" | Out-Null
& "$pg\pg_ctl.exe" -D "$root\data\postgres" -l "$root\logs\postgres.log" -o '-p 55432 -h 127.0.0.1' start
if($LASTEXITCODE){throw 'PostgreSQL failed to start'}
& "$pg\createdb.exe" -h 127.0.0.1 -p 55432 -U agricard agricard
if($LASTEXITCODE){throw 'createdb failed'}
& "$pg\pg_restore.exe" -h 127.0.0.1 -p 55432 -U agricard -d agricard --no-owner --exit-on-error "$root\data\transfer.backup"
if($LASTEXITCODE){throw 'Database restore failed'}
Write-Host 'Restore complete. Run Start.cmd.' -ForegroundColor Green
