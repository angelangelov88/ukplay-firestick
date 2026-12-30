# Builds out\ukplay-firestick.apk with the Java and Android tools that
# ..\tplay-firestick\setup-tools.ps1 installed. If streams.properties is missing, it is
# made from streams.example.properties (every channel empty: all open their apps).
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$tools = Join-Path $env:LOCALAPPDATA 'tplay-android-tools'
if (-not (Test-Path (Join-Path $tools 'gradle'))) { throw 'Run ..\tplay-firestick\setup-tools.ps1 first.' }

$streams = Join-Path $root 'streams.properties'
if (-not (Test-Path $streams)) {
    Copy-Item (Join-Path $root 'streams.example.properties') $streams
    Write-Output 'Made streams.properties (all channels empty)'
}

$env:JAVA_HOME = Join-Path $tools 'jdk'
$sdk = Join-Path $tools 'sdk'
[IO.File]::WriteAllText((Join-Path $root 'local.properties'), "sdk.dir=$($sdk.Replace('\', '/'))")

Push-Location $root
try {
    & (Join-Path $tools 'gradle\bin\gradle.bat') --no-daemon --quiet assembleDebug
    if ($LASTEXITCODE -ne 0) { throw "Build failed (exit $LASTEXITCODE)" }
} finally {
    Pop-Location
}
New-Item -ItemType Directory -Force (Join-Path $root 'out') | Out-Null
Copy-Item (Join-Path $root 'app\build\outputs\apk\debug\app-debug.apk') (Join-Path $root 'out\ukplay-firestick.apk') -Force
Write-Output 'Built out\ukplay-firestick.apk'
