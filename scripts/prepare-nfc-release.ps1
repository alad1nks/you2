# Prepare local files and exercise Hosting on demo-you2. This script never deploys.
$ErrorActionPreference = 'Stop'
$node = & "$PSScriptRoot/node-path.ps1"
$root = Split-Path -Parent $PSScriptRoot
Push-Location -LiteralPath $root
try {
    if (-not (Test-Path -LiteralPath 'firebase-tests/node_modules/firebase-tools/lib/bin/firebase.js')) {
        throw 'Run npm ci in firebase-tests first.'
    }
    & $node hosting/prepare.mjs --release
    if ($LASTEXITCODE) { throw 'Supply the three reviewed public inputs listed in functions/README.md.' }
    & .\gradlew.bat :webApp:stagePairingWeb
    if ($LASTEXITCODE) { throw 'Web staging failed.' }
    & $node hosting/verify.mjs --pairing --release
    if ($LASTEXITCODE) { throw 'Hosting release validation failed.' }
    & .\scripts\firebase.ps1 emulators:exec --project demo-you2 --only hosting 'node hosting/test.mjs --pairing'
    if ($LASTEXITCODE) { throw 'Hosting emulator checks failed.' }
    Write-Output 'Prepared and verified local Hosting files. Nothing has been deployed.'
} finally {
    Pop-Location
}
