$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$toolRoot=if($env:SMARTCARD_HOME){$env:SMARTCARD_HOME}else{'D:\SmartCard'}
$jdk="$toolRoot\tools\jdk-25.0.5+8"
$sdk="$toolRoot\tools\javacard-tools-26.0"
$sim="$toolRoot\tools\oracle-javacard-26.0"
New-Item -ItemType Directory -Force "$root\card\build\classes","$root\card\build\cap","$root\bridge\build" | Out-Null
& "$jdk\bin\javac.exe" --release 8 -g -Xlint:-options -encoding UTF-8 -cp "$sdk\lib\api_classic-3.2.0.jar" -d "$root\card\build\classes" "$root\card\src\vn\agricard\card\EmployeeApplet.java"
if($LASTEXITCODE){throw 'Card compile failed'}
Push-Location "$root\card"
try { $messages=& cmd.exe /d /s /c ('"'+$jdk+'\bin\java.exe" -Djc.home="'+$sdk+'" -cp "'+$sdk+'\lib\*" com.sun.javacard.converter.Main -config applet.conf 2>&1')
$exitCode=$LASTEXITCODE
$messages | ForEach-Object {Write-Output $_}
if($exitCode -or ($messages -join "`n") -match 'SEVERE|internal error|[1-9][0-9]* errors'){throw 'CAP conversion failed'}
$messages=& cmd.exe /d /s /c ('"'+$jdk+'\bin\java.exe" -Djc.home="'+$sdk+'" -cp "'+$sdk+'\lib\*" com.sun.javacard.offcardverifier.Verifier -target 3.2.0 build/cap/vn/agricard/card/javacard/card.exp build/cap/vn/agricard/card/javacard/card.cap 2>&1')
$exitCode=$LASTEXITCODE
$messages | ForEach-Object {Write-Output $_}
if($exitCode -or ($messages -join "`n") -match 'SEVERE|[1-9][0-9]* errors'){throw 'CAP verification failed'}
}finally{Pop-Location}
& "$jdk\bin\javac.exe" -cp "$sim\client\AMService\amservice.jar;$sim\client\COMService\socketprovider.jar" -d "$root\bridge\build" "$root\bridge\CardWorker.java"
if($LASTEXITCODE){throw 'Bridge compilation failed'}
