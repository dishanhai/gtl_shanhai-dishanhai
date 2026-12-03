# Author: dishanhai
[CmdletBinding(SupportsShouldProcess)]
param(
    [Parameter(Mandatory)][string] $Jar,
    [Parameter(Mandatory)][string] $ModsDirectory,
    [ValidatePattern('^[A-Fa-f0-9]{64}$')][string] $Sha256,
    [string] $Manifest,
    [string] $InstalledName = 'gt_shanhai.jar',
    [switch] $TestInstance
)

$ErrorActionPreference = 'Stop'
function Measure-Artifact([string] $path) {
    $stream = [IO.File]::OpenRead($path)
    $hash = [Security.Cryptography.SHA256]::Create()
    try {
        return [pscustomobject]@{
            Algorithm = 'SHA256'
            Hash = [BitConverter]::ToString($hash.ComputeHash($stream)).Replace('-', '')
            Path = $path
        }
    } finally {
        $hash.Dispose()
        $stream.Dispose()
    }
}

$source = Get-Item -LiteralPath $Jar
$mods = Get-Item -LiteralPath $ModsDirectory
if ($source.PSIsContainer -or $source.Name -notmatch '^gt_shanhai-\d+\.\d+\.\d+(?:\.(?:Alpha|Beta|RC)\.\d+)?\.jar$') {
    throw 'Select a versioned Forge releaseJar artifact.'
}
if (-not $mods.PSIsContainer -or $mods.Name -ne 'mods') { throw 'Select an existing instance mods directory.' }
if ($InstalledName -ne 'gt_shanhai.jar' -and $InstalledName -notmatch '^gt_shanhai-\d+\.\d+\.\d+(?:\.(?:Alpha|Beta|RC)\.\d+)?\.jar$') {
    throw 'Select gt_shanhai.jar or the installed versioned GTSH JAR filename.'
}
if (-not $Manifest) { $Manifest = "$($source.FullName).build-manifest.txt" }
if (Test-Path -LiteralPath $Manifest -PathType Leaf) {
    $build = @{}
    foreach ($line in Get-Content -LiteralPath $Manifest) {
        if ($line -match '^(loader|status|jar|sha256)=(.+)$') {
            if ($build.ContainsKey($Matches[1])) { throw "Duplicate build manifest entry: $($Matches[1])" }
            $build[$Matches[1]] = $Matches[2]
        }
    }
    if ($build.loader -cne 'Forge 1.20.1' -or $build.jar -cne $source.Name -or
        $build.sha256 -notmatch '^[A-Fa-f0-9]{64}$') { throw 'Build manifest does not identify this Forge JAR.' }
    if ($build.status -cne 'regression-passed' -and (-not $TestInstance -or $build.status -cne 'compile-only')) {
        throw 'This target requires a regression-passed build. Use -TestInstance only for isolated testing.'
    }
    if ($Sha256 -and $Sha256 -ne $build.sha256) { throw 'Expected SHA-256 differs from the build manifest.' }
    $Sha256 = $build.sha256
} elseif ($PSBoundParameters.ContainsKey('Manifest') -or -not $TestInstance -or -not $Sha256) {
    throw 'Build manifest required. For a legacy JAR in an isolated test instance, pass -TestInstance and -Sha256.'
}
if ((Measure-Artifact $source.FullName).Hash -ne $Sha256) { throw 'Source SHA-256 mismatch.' }

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [IO.Compression.ZipFile]::OpenRead($source.FullName)
try {
    $entry = $zip.GetEntry('META-INF/mods.toml')
    if (-not $entry -or -not $zip.GetEntry('com/dishanhai/gt_shanhai/GTDishanhaiMod.class')) {
        throw 'The archive is missing the GTSH Forge entry point.'
    }
    $reader = New-Object IO.StreamReader($entry.Open())
    try { $metadata = $reader.ReadToEnd() } finally { $reader.Dispose() }
    if ($metadata -notmatch '(?m)^\s*modId\s*=\s*"gt_shanhai"\s*$') { throw 'Unexpected Forge mod ID.' }
} finally {
    $zip.Dispose()
}

$target = Join-Path $mods.FullName $InstalledName
if ($source.FullName -eq $target) { throw 'The source artifact must live outside the target path.' }
$other = @(Get-ChildItem -LiteralPath $mods.FullName -File -Filter 'gt_shanhai*.jar' |
    Where-Object { $_.Name -ne $InstalledName })
if ($other.Count) { throw "Other GTSH JARs exist in the target directory: $($other.Name -join ', ')" }

if ($PSCmdlet.ShouldProcess($target, 'Install verified GTSH Forge JAR')) {
    $id = [Guid]::NewGuid().ToString('N')
    $stage = Join-Path $mods.FullName ".gt_shanhai-$id.tmp"
    $backup = "$target.$id.bak"
    try {
        [IO.File]::Copy($source.FullName, $stage)
        if ((Measure-Artifact $stage).Hash -ne $Sha256) { throw 'Staged SHA-256 mismatch.' }
        if ([IO.File]::Exists($target)) {
            [IO.File]::Replace($stage, $target, $backup)
            Write-Output "Rollback copy: $backup"
        } else {
            [IO.File]::Move($stage, $target)
        }
        $installed = Measure-Artifact $target
        if ($installed.Hash -ne $Sha256) { throw 'Installed SHA-256 mismatch.' }
        $installed
    } finally {
        if ([IO.File]::Exists($stage)) { [IO.File]::Delete($stage) }
    }
}
