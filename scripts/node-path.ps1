# Resolve the project runtime without installing Node or changing the shell profile.
$node = (Get-Command node.exe -ErrorAction SilentlyContinue).Source
if (-not $node) {
    $gradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $HOME '.gradle' }
    $node = Get-ChildItem "$gradleHome/nodejs/node-v24*/node.exe" -ErrorAction SilentlyContinue |
        Sort-Object { [version]($_.Directory.Name.Split('-')[1].TrimStart('v')) } -Descending |
        Select-Object -First 1 -ExpandProperty FullName
}
if (-not $node) {
    throw 'Install Node.js 24.12+ or run the Gradle Node setup first.'
}
$node
