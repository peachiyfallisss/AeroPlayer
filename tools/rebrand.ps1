<#
.SYNOPSIS
    Rebrands this PixelPlayerOSS tree into your own app identity.

.DESCRIPTION
    Renames the Android applicationId / Kotlin package, moves the source
    directories that match the package, rewrites every textual reference
    (manifest, resources, proguard, Gradle, CI, docs), renames the F-Droid
    metadata file, and repoints the in-app update checker at your own
    repository instead of upstream.

    Safe to re-run: the current identity is detected from app/build.gradle.kts.

.PARAMETER AppName
    Display name, e.g. "AeroPlayer". Written to app_name and to the
    user-facing strings that mention the product name.

.PARAMETER PackageId
    New applicationId / namespace, e.g. "com.peach.aeroplayer".
    Must be a valid lowercase reverse-DNS identifier.

.PARAMETER RepoSlug
    GitHub owner/repo used by the in-app updater and docs,
    e.g. "Peach/AeroPlayer".

.PARAMETER VersionName / VersionCode
    Values written into gradle.properties (APP_VERSION_NAME / APP_VERSION_CODE).

.PARAMETER Root
    Repository root. Defaults to the parent of the folder holding this script.

.EXAMPLE
    pwsh -File tools/rebrand.ps1 -AppName AeroPlayer -PackageId com.peach.aeroplayer -RepoSlug Peach/AeroPlayer
#>
[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)][ValidatePattern('^[A-Za-z][A-Za-z0-9 ]{0,40}$')][string]$AppName,
    [Parameter(Mandatory = $true)][ValidatePattern('^[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+$')][string]$PackageId,
    [Parameter(Mandatory = $true)][ValidatePattern('^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$')][string]$RepoSlug,
    [ValidatePattern('^\d+\.\d+\.\d+([.-][A-Za-z0-9]+)?$')][string]$VersionName = '0.1.0',
    [ValidateRange(1, 2147483647)][int]$VersionCode = 1,
    [string]$Root = (Split-Path -Parent $PSScriptRoot)
)

$ErrorActionPreference = 'Stop'
Set-StrictMode -Version Latest

$Root = (Resolve-Path -LiteralPath $Root).Path
$gradleFile = Join-Path $Root 'app/build.gradle.kts'
if (-not (Test-Path -LiteralPath $gradleFile)) {
    throw "Not a PixelPlayerOSS checkout: $gradleFile not found."
}

function Get-IdentityFromGradle {
    $text = Get-Content -LiteralPath $gradleFile -Raw
    $ns = [regex]::Match($text, 'namespace\s*=\s*"([^"]+)"').Groups[1].Value
    $id = [regex]::Match($text, 'applicationId\s*=\s*"([^"]+)"').Groups[1].Value
    if ([string]::IsNullOrWhiteSpace($ns) -or [string]::IsNullOrWhiteSpace($id)) {
        throw 'Could not read namespace/applicationId from app/build.gradle.kts.'
    }
    [pscustomobject]@{ Namespace = $ns; ApplicationId = $id }
}

function Get-RepoSlugFromSource {
    $src = Join-Path $Root 'app/src/main/java'
    $file = Get-ChildItem -LiteralPath $src -Recurse -File -Filter 'AppReleaseSource.kt' | Select-Object -First 1
    if (-not $file) { return $null }
    $m = [regex]::Match((Get-Content -LiteralPath $file.FullName -Raw), 'https://github\.com/([^"/\s]+/[^"/\s]+)(?:/releases)?')
    if ($m.Success) { return $m.Groups[1].Value }
    $null
}

$current = Get-IdentityFromGradle
$oldPackage = $current.Namespace
$oldRepoSlug = Get-RepoSlugFromSource
$newPackage = $PackageId

if ($oldRepoSlug -and $oldRepoSlug -eq $RepoSlug -and $oldPackage -eq $newPackage) {
    Write-Host "Identity already matches ($newPackage / $RepoSlug): rewriting text only."
}

$skipDirNames = @('.git', 'build', '.gradle', '.idea', '.kotlin', 'node_modules')
$textExtensions = @(
    '.kt', '.kts', '.java', '.xml', '.json', '.yml', '.yaml', '.md', '.txt', '.pro',
    '.conf', '.properties', '.toml', '.gradle', '.bat', '.ps1', '.sh', '.gitignore',
    '.cfg', '.html', '.svg', '.csv'
)

function Get-ProjectTextFiles {
    Get-ChildItem -LiteralPath $Root -Recurse -File -Force |
        Where-Object {
            $rel = $_.FullName.Substring($Root.Length).TrimStart('\', '/')
            $parts = $rel -split '[\\/]'
            -not ($parts | Where-Object { $skipDirNames -contains $_ }) -and
            $textExtensions -contains $_.Extension.ToLowerInvariant() -and
            $_.Length -lt 4MB
        }
}

Write-Host "Old package : $oldPackage"
Write-Host "New package : $newPackage"
Write-Host "Old repo    : $oldRepoSlug"
Write-Host "New repo    : $RepoSlug"
Write-Host "App name    : $AppName"

# 1. Move package directories (main, test, androidTest, benchmark, baselineprofile, ...)
$oldRel = $oldPackage -replace '\.', [IO.Path]::DirectorySeparatorChar
$newRel = $newPackage -replace '\.', [IO.Path]::DirectorySeparatorChar
if ($oldRel -ne $newRel) {
    $javaRoots = @(
        Join-Path $Root 'app/src'
        Join-Path $Root 'baselineprofile/src'
    ) | Where-Object { Test-Path -LiteralPath $_ }

    foreach ($srcRoot in $javaRoots) {
        foreach ($fileRootName in @('java', 'kotlin')) {
            $parents = Get-ChildItem -LiteralPath $srcRoot -Directory -Recurse |
                Where-Object { $_.Name -eq $fileRootName }
            foreach ($parent in $parents) {
                $oldPath = Join-Path $parent.FullName $oldRel
                if (-not (Test-Path -LiteralPath $oldPath)) { continue }
                $newPath = Join-Path $parent.FullName $newRel
                New-Item -ItemType Directory -Force -Path (Split-Path -Parent $newPath) | Out-Null
                if (Test-Path -LiteralPath $newPath) {
                    # Merge if a partial rename already produced the target.
                    Get-ChildItem -LiteralPath $oldPath -Force | Move-Item -Destination $newPath -Force
                }
                else {
                    Move-Item -LiteralPath $oldPath -Destination $newPath
                }
                # Prune now-empty package ancestors.
                $probe = Split-Path -Parent $oldPath
                while ($probe -and $probe.Length -gt $parent.FullName.Length) {
                    if ((Get-ChildItem -LiteralPath $probe -Force | Measure-Object).Count -gt 0) { break }
                    $next = Split-Path -Parent $probe
                    Remove-Item -LiteralPath $probe -Force
                    $probe = $next
                }
                Write-Host "Moved  $($oldPath.Substring($Root.Length + 1)) -> $newRel"
            }
        }
    }
}

# 2. Rewrite text files
$oldRepoUrl = if ($oldRepoSlug) { "https://github.com/$oldRepoSlug" } else { $null }
$newRepoUrl = "https://github.com/$RepoSlug"
$replacements = [ordered]@{}
if ($oldPackage -ne $newPackage) { $replacements[$oldPackage] = $newPackage }
if ($oldRepoUrl -and $oldRepoUrl -ne $newRepoUrl) { $replacements[$oldRepoUrl] = $newRepoUrl }
$replacements['Peach/AeroPlayer'] = $RepoSlug
$replacements['api.github.com/repos/Peach/AeroPlayer'] = "api.github.com/repos/$RepoSlug"

# The product name is rewritten only where it is compiled or displayed.
# LICENSE / THIRD_PARTY_NOTICES / README keep the upstream attribution.
function Test-BrandTokenFile([string]$relativePath) {
    $p = $relativePath -replace '\\', '/'
    if ($p -match '^(LICENSE|README\.md|CHANGELOG\.md|THIRD_PARTY_NOTICES\.md|PRIVACY\.md|SECURITY\.md|CONTRIBUTING\.md)$') { return $false }
    if ($p -like 'assets/*') { return $false }
    if ($p -like 'docs/*') { return $false }
    if ($p -like 'app/src/main/res/*') { return $true }
    if ($p -like 'app/src/*/java/*') { return $true }
    if ($p -like 'baselineprofile/*') { return $true }
    if ($p -like '.github/*') { return $true }
    if ($p -like 'fastlane/*' -or $p -like 'metadata/*') { return $true }
    if ($p -in @('app/build.gradle.kts', 'settings.gradle.kts', 'build.gradle.kts', 'app/proguard-rules.pro', 'app/compose_stability.conf')) { return $true }
    return $false
}

$changed = 0
foreach ($file in Get-ProjectTextFiles) {
    $raw = Get-Content -LiteralPath $file.FullName -Raw
    if ($null -eq $raw) { continue }
    $relative = $file.FullName.Substring($Root.Length).TrimStart('\', '/')
    $next = $raw
    foreach ($key in $replacements.Keys) {
        $next = $next.Replace($key, $replacements[$key])
    }
    if (Test-BrandTokenFile $relative) {
        $next = $next.Replace('PixelPlayerOSS', $AppName)
    }
    if ($next -ne $raw) {
        Set-Content -LiteralPath $file.FullName -Value $next -NoNewline -Encoding utf8
        $changed++
    }
}
Write-Host "Rewrote $changed text files."

# 3. F-Droid / fastlane metadata file name
$metadataDir = Join-Path $Root 'metadata'
if (Test-Path -LiteralPath $metadataDir) {
    $oldYml = Join-Path $metadataDir "$oldPackage.yml"
    $newYml = Join-Path $metadataDir "$newPackage.yml"
    if ((Test-Path -LiteralPath $oldYml) -and $oldYml -ne $newYml) {
        Move-Item -LiteralPath $oldYml -Destination $newYml -Force
        Write-Host "Renamed metadata/$oldPackage.yml -> metadata/$newPackage.yml"
    }
}

# 4. Version fields
$propsPath = Join-Path $Root 'gradle.properties'
$props = Get-Content -LiteralPath $propsPath -Raw
$props = [regex]::Replace($props, '(?m)^APP_VERSION_NAME=.*$', "APP_VERSION_NAME=$VersionName")
$props = [regex]::Replace($props, '(?m)^APP_VERSION_CODE=.*$', "APP_VERSION_CODE=$VersionCode")
Set-Content -LiteralPath $propsPath -Value $props -NoNewline -Encoding utf8

# 5. Guard: nothing should still point at the old identity
$leftover = @()
if ($oldPackage -ne $newPackage) {
    $leftover = Get-ChildItem -LiteralPath $Root -Recurse -File -Force |
        Where-Object {
            $rel = $_.FullName.Substring($Root.Length).TrimStart('\', '/')
            -not (($rel -split '[\\/]') | Where-Object { $skipDirNames -contains $_ }) -and
            $textExtensions -contains $_.Extension.ToLowerInvariant() -and $_.Length -lt 4MB
        } |
        Select-String -SimpleMatch -Pattern $oldPackage -List
}

Write-Host ''
Write-Host "Done. $AppName / $newPackage / $newRepoUrl / $VersionName ($VersionCode)"
if ($leftover) {
    Write-Warning "Files still containing $oldPackage :"
    $leftover | ForEach-Object { Write-Warning "  $($_.Path)" }
    exit 1
}
exit 0
