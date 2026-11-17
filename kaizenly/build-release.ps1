# Kaizenly release build - signed with the local keystore (E:\NAdeem projects\KaizenlyReleaseKey\kaizenly-release.jks)
# Usage:
#   .\build-release.ps1                       # build with current version
#   .\build-release.ps1 -Version 1.1.0 -Code 2   # bump versionName + versionCode, then build
#   .\build-release.ps1 -Install              # build and install on the connected device
param(
    [string]$Version,
    [int]$Code,
    [switch]$Install
)

$ErrorActionPreference = "Stop"
$root = $PSScriptRoot
Set-Location $root

# --- optional version bump -------------------------------------------------
# Read/write as UTF-8 explicitly: Windows PowerShell 5.1 decodes a BOM-less
# script with the ANSI codepage, which would turn every em dash in the Gradle
# file into mojibake on the rewrite.
$bg = Join-Path $root "app\build.gradle.kts"
$utf8 = New-Object System.Text.UTF8Encoding($false)
if ($Version -or $Code -gt 0) {
    $txt = Get-Content $bg -Raw -Encoding UTF8
    if ($Version) {
        $txt = $txt -replace '(versionName\s*=\s*.*\?:\s*")[^"]*(")', "`${1}${Version}`${2}"
        Write-Host "versionName -> $Version"
    }
    if ($Code -gt 0) {
        $txt = $txt -replace '(versionCode\s*=\s*.*\?:\s*)\d+', "`${1}${Code}"
        Write-Host "versionCode -> $Code"
    }
    [IO.File]::WriteAllText($bg, $txt, $utf8)
} else {
    $v = [regex]::Match((Get-Content $bg -Raw -Encoding UTF8), 'versionName\s*=\s*.*\?:\s*"([^"]+)"').Groups[1].Value
    $c = [regex]::Match((Get-Content $bg -Raw -Encoding UTF8), 'versionCode\s*=\s*.*\?:\s*(\d+)').Groups[1].Value
    Write-Host "building versionName=$v versionCode=$c (use -Version/-Code to bump)"
}

# --- build ------------------------------------------------------------------
& .\gradlew.bat :app:assembleRelease
if ($LASTEXITCODE -ne 0) { throw "Gradle release build failed" }

# --- verify signature -------------------------------------------------------
$apk = Join-Path $root "app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $apk)) { throw "Signed APK not found at $apk" }

$apksigner = Get-ChildItem "C:\Android\Sdk\build-tools" -Directory |
    Sort-Object Name -Descending |
    ForEach-Object { Join-Path $_.FullName "apksigner.bat" } |
    Where-Object { Test-Path $_ } | Select-Object -First 1
if (-not $apksigner) { Write-Warning "apksigner not found - skipping signature check" }
else {
    Write-Host "`n=== signature ==="
    & $apksigner verify --print-certs $apk | Select-String "Signer #1 certificate DN|SHA-256 digest"
    if ($LASTEXITCODE -ne 0) { throw "APK signature verification FAILED" }
    Write-Host "SIGNATURE OK - APK installs as an update, not a separate app"
}

$sizeMB = [math]::Round((Get-Item $apk).Length / 1MB, 2)
Write-Host "`nRELEASE APK: $apk ($sizeMB MB)"

if ($Install) {
    $adb = "C:\Android\Sdk\platform-tools\adb.exe"
    $serial = (& $adb devices) -split "`n" -match "device$" | Select-Object -First 1
    if ($serial) { & $adb -s $serial.Trim() install -r $apk }
    else { Write-Warning "No device connected - skipping install" }
} else {
    explorer.exe (Split-Path $apk)
}
