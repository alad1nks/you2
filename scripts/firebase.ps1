# Run the project-local Firebase CLI from any working directory.
$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$cli = Join-Path $root 'firebase-tests/node_modules/firebase-tools/lib/bin/firebase.js'
if (-not (Test-Path -LiteralPath $cli)) {
    throw 'Run npm ci in firebase-tests first.'
}

$node = (Get-Command node.exe -ErrorAction SilentlyContinue).Source
if (-not $node) {
    $gradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $HOME '.gradle' }
    $node = Get-ChildItem "$gradleHome/nodejs/node-v24*/node.exe" -ErrorAction SilentlyContinue |
        Sort-Object { [version]($_.Directory.Name.Split('-')[1].TrimStart('v')) } -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $node) {
    throw 'Install Node.js 24 or run the Gradle Node setup first.'
}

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
