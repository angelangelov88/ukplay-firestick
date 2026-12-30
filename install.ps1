# Installs out\ukplay-firestick.apk on a Fire TV Stick over the home Wi-Fi.
# Usage: .\install.ps1 192.168.x.x   (the stick's address: Settings > My Fire TV >
# About > Network). The first time, the TV asks to allow USB debugging from this PC.
param([Parameter(Mandatory = $true)][string]$Ip)
$ErrorActionPreference = 'Stop'
$adb = Join-Path $env:LOCALAPPDATA 'tplay-android-tools\sdk\platform-tools\adb.exe'
if (-not (Test-Path $adb)) { throw 'Run ..\tplay-firestick\setup-tools.ps1 first.' }
# When adb isn't running yet, connect prints "daemon not running" to stderr, which
# 'Stop' would treat as a failure, so stderr is allowed for this one line.
$ErrorActionPreference = 'Continue'
& $adb connect "${Ip}:5555"
$ErrorActionPreference = 'Stop'
& $adb -s "${Ip}:5555" install -r (Join-Path $PSScriptRoot 'out\ukplay-firestick.apk')
