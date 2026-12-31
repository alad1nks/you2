# Run the project-local Firebase CLI from any working directory.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$cli = Join-Path $root 'firebase-tests/node_modules/firebase-tools/lib/bin/firebase.js'
if (-not (Test-Path -LiteralPath $cli)) {
    throw 'Run npm ci in firebase-tests first.'
}

$node = & "$PSScriptRoot/node-path.ps1"

$originalPath = $env:Path
Push-Location -LiteralPath $root
try {
    $env:Path = "$(Split-Path -Parent $node);$originalPath"
    & $node $cli @args
    exit $LASTEXITCODE
} finally {
    $env:Path = $originalPath
    Pop-Location
}
