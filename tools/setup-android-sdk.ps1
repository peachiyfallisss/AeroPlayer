<#
.SYNOPSIS
    Installs a local Android SDK good enough to build this project.

.DESCRIPTION
    Downloads Google's command-line tools, accepts the SDK licenses, installs
    platform-tools, the compile SDK from app/build.gradle.kts (plus one lower
    as fallback) and the newest build-tools, then writes local.properties.

    Re-runnable: existing pieces are skipped.

.PARAMETER SdkRoot
    Target SDK directory. Defaults to %LOCALAPPDATA%\Android\Sdk.

.EXAMPLE
    pwsh -File tools/setup-android-sdk.ps1
#>
[CmdletBinding()]
param(
    [string]$SdkRoot = (Join-Path $env:LOCALAPPDATA 'Android\Sdk'),
    [string]$CmdlineToolsUrl = 'https://dl.google.com/android/repository/commandlinetools-win-11076708_latest.zip'
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$repoRoot = Split-Path -Parent $PSScriptRoot
$gradleFile = Join-Path $repoRoot 'app/build.gradle.kts'
if (-not (Test-Path -LiteralPath $gradleFile)) { throw "app/build.gradle.kts not found under $repoRoot" }

$compileSdk = [int][regex]::Match(
    (Get-Content -LiteralPath $gradleFile -Raw),
    'compileSdk\s*=\s*(\d+)'
).Groups[1].Value
if ($compileSdk -le 0) { throw 'Could not read compileSdk from app/build.gradle.kts' }

New-Item -ItemType Directory -Force -Path $SdkRoot | Out-Null
$sdkManager = Join-Path $SdkRoot 'cmdline-tools/latest/bin/sdkmanager.bat'

if (-not (Test-Path -LiteralPath $sdkManager)) {
    $zip = Join-Path $env:TEMP 'android-cmdline-tools.zip'
    if (-not (Test-Path -LiteralPath $zip)) {
        Write-Host "Downloading $CmdlineToolsUrl"
        Invoke-WebRequest -Uri $CmdlineToolsUrl -OutFile $zip -UseBasicParsing
    }
    $extract = Join-Path $env:TEMP ("android-cmdline-tools-" + [guid]::NewGuid().ToString('N'))
    Expand-Archive -LiteralPath $zip -DestinationPath $extract -Force
    $sourceRoot = Join-Path $extract 'cmdline-tools'
    if (-not (Test-Path -LiteralPath (Join-Path $sourceRoot 'bin/sdkmanager.bat'))) {
        $props = Get-ChildItem -LiteralPath $extract -Recurse -File -Filter 'source.properties' | Select-Object -First 1
        if (-not $props) { throw "Unexpected archive layout from $CmdlineToolsUrl" }
        $sourceRoot = $props.DirectoryName
    }
    $target = Split-Path -Parent (Split-Path -Parent $sdkManager)
    if (Test-Path -LiteralPath $target) { Remove-Item -LiteralPath $target -Recurse -Force }
    New-Item -ItemType Directory -Force -Path $target | Out-Null
    Copy-Item -Path (Join-Path $sourceRoot '*') -Destination $target -Recurse -Force
    Remove-Item -LiteralPath $extract -Recurse -Force
    if (-not (Test-Path -LiteralPath $sdkManager)) { throw "sdkmanager.bat missing after extraction" }
    Write-Host "Installed command-line tools at $sdkManager"
}

$env:ANDROID_HOME = $SdkRoot
$env:ANDROID_SDK_ROOT = $SdkRoot

Write-Host 'Accepting SDK licenses'
$yes = ("y`r`n" * 100)
$yes | & $sdkManager --sdk_root=$SdkRoot --licenses | Out-Null

Write-Host 'Reading the package list'
$listOutput = & $sdkManager --sdk_root=$SdkRoot --list 2>&1 | Out-String

$buildTools = [regex]::Matches($listOutput, 'build-tools;(\d+\.\d+\.\d+)(?![0-9A-Za-z.\-])') |
    ForEach-Object { $_.Groups[1].Value } |
    Sort-Object { [version]$_ } -Unique |
    Select-Object -Last 1

$platformVersions = [regex]::Matches($listOutput, 'platforms;android-(\d+(?:\.\d+)?)(?![0-9A-Za-z.\-])') |
    ForEach-Object { $_.Groups[1].Value } |
    Sort-Object -Unique

$platform = $platformVersions | Where-Object { $_ -eq "$compileSdk.0" } | Select-Object -First 1
if (-not $platform) { $platform = $platformVersions | Where-Object { $_ -eq "$compileSdk" } | Select-Object -First 1 }
if (-not $platform) {
    $platform = $platformVersions |
        Where-Object { ($_ -split '\.')[0] -eq "$compileSdk" } |
        Sort-Object { [version]$_ } |
        Select-Object -Last 1
}
if (-not $platform) {
    throw "No SDK platform for compileSdk=$compileSdk is published to this channel. Available: $($platformVersions -join ', ')"
}

$platforms = @("platforms;android-$platform")
if ($platform -ne "$compileSdk.0" -and $platform -ne "$compileSdk") {
    Write-Warning "Using platform android-$platform for compileSdk=$compileSdk."
}

$packages = @('platform-tools') + $platforms
if ($buildTools) { $packages += "build-tools;$buildTools" }

Write-Host ("Installing: " + ($packages -join ', '))
& $sdkManager --sdk_root=$SdkRoot @packages
if ($LASTEXITCODE -ne 0) { throw "sdkmanager failed with exit code $LASTEXITCODE" }

$localProps = Join-Path $repoRoot 'local.properties'
$sdkDirLine = 'sdk.dir=' + $SdkRoot.Replace('\', '\\')
Set-Content -LiteralPath $localProps -Value $sdkDirLine -Encoding utf8
Write-Host "Wrote $localProps"

Write-Host ''
Write-Host "Ready. Build with:"
Write-Host "  `$env:ANDROID_HOME='$SdkRoot'"
Write-Host '  .\gradlew.bat :app:assembleDebug "-Ppixelplayer.enableAbiSplits=false"'
