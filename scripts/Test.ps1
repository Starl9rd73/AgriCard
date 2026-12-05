param([switch]$IncludeIdle)
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
Push-Location "$root\frontend"
try{
 & node tests/scenario.mjs;if($LASTEXITCODE){throw 'Scenario tests failed'}
 & node tests/workflow.mjs;if($LASTEXITCODE){throw 'UI workflow failed'}
 if($IncludeIdle){& node tests/idle.mjs;if($LASTEXITCODE){throw 'Idle timeout test failed'}}
}finally{Pop-Location}
