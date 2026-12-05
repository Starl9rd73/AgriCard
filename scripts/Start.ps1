param([switch]$Open)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$cfg=Get-Content "$root\data\config.json" -Raw | ConvertFrom-Json
$env:AGRI_HOME=$root
$env:SMARTCARD_HOME=if(Test-Path "$root\tools\SmartCard\tools") {"$root\tools\SmartCard"} else {$cfg.smartcardHome}
$env:AGRI_DB_PASSWORD=$cfg.dbPassword
$env:AGRI_MASTER_KEY=$cfg.masterKey
$env:AGRI_ADMIN_PASSWORD=$cfg.adminPassword
$env:PGPASSWORD=$cfg.dbPassword
$env:JAVA_HOME="$env:SMARTCARD_HOME\tools\jdk-25.0.5+8"
$pg="$root\tools\pgsql\bin"
New-Item -ItemType Directory -Force "$root\logs" | Out-Null
& "$pg\pg_isready.exe" -h 127.0.0.1 -p 55432 -U agricard | Out-Null
if($LASTEXITCODE -ne 0){
 & "$pg\pg_ctl.exe" -D "$root\data\postgres" -l "$root\logs\postgres.log" -o '-p 55432 -h 127.0.0.1' start
 if($LASTEXITCODE){throw 'PostgreSQL could not start'}
}
if(!(Get-NetTCPConnection -State Listen -LocalPort 9085 -ErrorAction SilentlyContinue)){
 $args=@('-p=9085',('"-o='+$root+'\data\cards.eeprom"'))
 if(Test-Path "$root\data\cards.eeprom"){$args+=('"-i='+$root+'\data\cards.eeprom"')}
 $process=Start-Process "$env:SMARTCARD_HOME\tools\oracle-javacard-26.0\runtime\bin\jcsw.exe" -ArgumentList $args -WindowStyle Hidden -PassThru -RedirectStandardOutput "$root\logs\simulator.log" -RedirectStandardError "$root\logs\simulator.err"
 $process.Id|Set-Content "$root\data\simulator.pid"
}
if(!(Get-NetTCPConnection -State Listen -LocalPort 8180 -ErrorAction SilentlyContinue)){
 $process=Start-Process "$env:JAVA_HOME\bin\java.exe" -ArgumentList '-Dfile.encoding=UTF-8','-jar',('"'+$root+'\backend\target\agricard-1.0.0.jar"'),'--debug=false','--logging.level.org.springframework.web=INFO','--logging.level.org.springframework.jdbc=INFO' -WorkingDirectory $root -WindowStyle Hidden -PassThru -RedirectStandardOutput "$root\logs\backend.log" -RedirectStandardError "$root\logs\backend.err"
 $process.Id|Set-Content "$root\data\backend.pid"
}
$ready=$false
for($i=0;$i -lt 40;$i++){
 try{$health=Invoke-RestMethod http://127.0.0.1:8180/api/health -TimeoutSec 2;if($health.status -eq 'UP'){$ready=$true;break}}catch{}
 Start-Sleep -Milliseconds 500
}
if(!$ready){throw "Backend not ready. See $root\logs\backend.log"}
Write-Host 'AgriCard ready: http://localhost:8180' -ForegroundColor Green
Write-Host 'Admin: /admin | Employee: /employee | Kiosk: /kiosk'
if($Open){Start-Process 'http://localhost:8180'}
