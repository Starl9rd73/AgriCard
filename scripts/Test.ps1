param([switch]$IncludeIdle,[string]$BaseUrl='http://127.0.0.1:8180')
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$env:AGRI_BASE_URL=$BaseUrl.TrimEnd('/')
if(!(Get-Command node.exe -ErrorAction SilentlyContinue)){
 $node=Get-ChildItem "$root\tools" -Directory -Filter 'node-v*-win-x64'|Select-Object -First 1
 if(!$node){throw 'Node.js required. Run Setup.cmd or install Node 24+.'}
 $env:PATH="$($node.FullName);$env:PATH"
}
Push-Location "$root\frontend"
try{
 & node tests/scenario.mjs;if($LASTEXITCODE){throw 'Scenario tests failed'}
 & node tests/workflow.mjs;if($LASTEXITCODE){throw 'UI workflow failed'}
 & node tests/vietnamese.mjs;if($LASTEXITCODE){throw 'Vietnamese UI verification failed'}
 if($IncludeIdle){& node tests/idle.mjs;if($LASTEXITCODE){throw 'Idle timeout test failed'}}
}finally{Pop-Location}
