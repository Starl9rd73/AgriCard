param([switch]$ConfirmReset,[switch]$AllCards)
$ErrorActionPreference='Stop'
if(!$ConfirmReset){throw 'This removes main v1 card rows and archives its EEPROM. Run with -ConfirmReset only when reissuing legacy cards is intended.'}
$root=Split-Path $PSScriptRoot -Parent
$stamp=Get-Date -Format 'yyyyMMdd-HHmmss'
$backup=Join-Path $root "data\card-crypto-backup\$stamp"
New-Item -ItemType Directory -Force $backup|Out-Null
Push-Location $root
try{
 $db='agricard-db-1'
 $inspect=& docker inspect $db | ConvertFrom-Json
 $label=$inspect[0].Config.Labels.'com.docker.compose.project'
 if($LASTEXITCODE -or $label -ne 'agricard'){throw 'Expected main Docker project agricard, not security. No reset performed.'}
 & docker compose -f compose.yaml -f compose.card.yaml stop backend frontend
 if($LASTEXITCODE){throw 'Cannot stop main application'}
 & "$PSScriptRoot\Docker-Card.ps1" -Stop
 & docker exec $db pg_dump -U agricard -d agricard -Fc -f /tmp/agricard-before-crypto.dump
 if($LASTEXITCODE){throw 'Backup failed'}
 & docker cp "${db}:/tmp/agricard-before-crypto.dump" "$backup\database.dump"
 if($LASTEXITCODE){throw 'Backup copy failed'}
 & docker cp database/003-card-crypto.sql "${db}:/tmp/card-crypto.sql"
 & docker exec $db psql -v ON_ERROR_STOP=1 -U agricard -d agricard -f /tmp/card-crypto.sql
 if($LASTEXITCODE){throw 'Migration failed'}
 $modern=& docker exec $db psql -At -U agricard -d agricard -c 'SELECT count(*) FROM cards WHERE crypto_version=2;'
 if($LASTEXITCODE){throw 'Version check failed'}
 $where=if($AllCards){'TRUE'}else{'crypto_version<2'}
 & docker exec $db psql -v ON_ERROR_STOP=1 -U agricard -d agricard -c "WITH removed AS (DELETE FROM cards WHERE $where RETURNING request_id) UPDATE card_requests SET status='REVOKED',note='Card reset for AES/RSA reissue',updated_at=now() WHERE id IN (SELECT request_id FROM removed);"
 if($LASTEXITCODE){throw 'Legacy reset failed'}
 # Preserve mixed v1/v2 EEPROMs. A fresh v2 installation can archive the entire old EEPROM.
 $eeprom=[IO.Path]::GetFullPath((Join-Path $root 'data\docker-card\cards.eeprom'))
 if(($AllCards -or $modern.Trim() -eq '0') -and (Test-Path -LiteralPath $eeprom)){
  if(!$eeprom.StartsWith([IO.Path]::GetFullPath((Join-Path $root 'data\docker-card\')))){throw 'EEPROM outside intended folder'}
  Move-Item -LiteralPath $eeprom -Destination "$backup\legacy-cards.eeprom"
 }
 Write-Host "Legacy cards removed; users, permissions, logs retained. Backup: $backup"
 Write-Host 'Next: scripts/Docker-Card.ps1, then scripts/Seed-Demo.ps1 -BaseUrl http://localhost:<WEB_PORT>'
}finally{Pop-Location}
