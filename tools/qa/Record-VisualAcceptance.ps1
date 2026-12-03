# Author: dishanhai
[CmdletBinding()]
param(
    [Parameter(Mandatory)][string] $Instance,
    [Parameter(Mandatory)][string] $Screenshot,
    [Parameter(Mandatory)][ValidateSet('Forge 1.20.1', 'NeoForge 1.21.1')][string] $Loader,
    [Parameter(Mandatory)][ValidateRange(1, 32)][int] $GuiScale,
    [Parameter(Mandatory)][ValidatePattern('^[a-z]{2,3}_[a-z]{2}$')][string] $Language,
    [Parameter(Mandatory)][string] $Scenario,
    [Parameter(Mandatory)][string] $Baseline,
    [Parameter(Mandatory)][ValidateSet('passed', 'failed', 'blocked')][string] $Result
)

$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSHOME 'Modules\Microsoft.PowerShell.Utility\Microsoft.PowerShell.Utility.psd1')
$mods = Join-Path (Resolve-Path -LiteralPath $Instance).Path 'mods'
$shot = Get-Item -LiteralPath $Screenshot
$stream = [IO.File]::OpenRead($shot.FullName)
try {
    $reader = New-Object IO.BinaryReader($stream)
    $header = $reader.ReadBytes(24)
} finally {
    $stream.Dispose()
}
if ($header.Length -ne 24 -or [BitConverter]::ToString($header, 0, 8) -ne '89-50-4E-47-0D-0A-1A-0A' -or
    [Text.Encoding]::ASCII.GetString($header, 12, 4) -ne 'IHDR') { throw 'Select a Minecraft PNG screenshot.' }
function Read-PngDimension([int] $offset) {
    return ([int]$header[$offset] -shl 24) -bor ([int]$header[$offset + 1] -shl 16) -bor
        ([int]$header[$offset + 2] -shl 8) -bor [int]$header[$offset + 3]
}
function Get-InstalledEvidence([string] $pattern) {
    $matches = @(Get-ChildItem -LiteralPath $mods -File -Filter '*.jar' |
        Where-Object { $_.Name -match $pattern })
    if ($matches.Count -ne 1) { throw "Expected one installed JAR matching $pattern in $mods" }
    return @{ name = $matches[0].Name; sha256 = (Get-FileHash -LiteralPath $matches[0].FullName -Algorithm SHA256).Hash }
}

$artifacts = if ($Loader -eq 'Forge 1.20.1') {
    @{
        gtsh = Get-InstalledEvidence '^gt_shanhai(?:-\d+\.\d+\.\d+(?:\.(?:Alpha|Beta|RC)\.\d+)?)?\.jar$'
        shbui = Get-InstalledEvidence '^sh_better_ui-forge-1\.20\.1-\d+\.\d+\.\d+\.jar$'
        shclib = Get-InstalledEvidence '^sh-common-lib-forge-1\.20\.1-\d+\.\d+\.\d+\.jar$'
    }
} else {
    @{
        uge = Get-InstalledEvidence '^uge-neoforge-1\.21\.1-\d+\.\d+\.\d+\.jar$'
        shbui = Get-InstalledEvidence '^sh_better_ui-neoforge-1\.21\.1-\d+\.\d+\.\d+\.jar$'
    }
}
[ordered]@{
    loader = $Loader
    scenario = $Scenario
    baseline = $Baseline
    result = $Result
    guiScale = $GuiScale
    language = $Language
    framebuffer = "$(Read-PngDimension 16)x$(Read-PngDimension 20)"
    screenshot = @{ name = $shot.Name; sha256 = (Get-FileHash -LiteralPath $shot.FullName -Algorithm SHA256).Hash }
    installedArtifacts = $artifacts
} | ConvertTo-Json -Depth 4
