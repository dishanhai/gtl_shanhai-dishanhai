# Author: dishanhai
[CmdletBinding()]
param(
    [ValidateSet('Forge', 'NeoForge')][string] $Target = 'Forge',
    [string] $JavaHome = $env:JAVA_HOME,
    [string] $GradleCommand,
    [string] $UiJar,
    [string] $CommonJar,
    [switch] $CompileOnly
)

$ErrorActionPreference = 'Stop'
Import-Module (Join-Path $PSHOME 'Modules\Microsoft.PowerShell.Utility\Microsoft.PowerShell.Utility.psd1')
if (-not $JavaHome) { $JavaHome = Join-Path $env:ProgramFiles 'Java\jdk-21.0.11' }
$java = Join-Path $JavaHome 'bin\java.exe'
if (-not (Test-Path -LiteralPath $java -PathType Leaf)) { throw "JDK 21 not found: $JavaHome" }
$gradle = Join-Path $PSScriptRoot 'gradlew.bat'
if ($GradleCommand) {
    $gradle = (Get-Command $GradleCommand -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
}
$env:JAVA_HOME = $JavaHome

$project = $PSScriptRoot
$options = @('--no-daemon', '--console=plain')
if ($Target -eq 'NeoForge') {
    if ($CommonJar) { throw '-CommonJar applies to Forge only.' }
    $project = Join-Path $PSScriptRoot 'neoforge-1.21.1'
    $tasks = @('jar')
    if ($UiJar) { $options += "-PshBetterUiNeoJar=$((Resolve-Path -LiteralPath $UiJar).Path)" }
} else {
    if ($UiJar) { $options += "-PshBetterUiJar=$((Resolve-Path -LiteralPath $UiJar).Path)" }
    if ($CommonJar) { $options += "-PshCommonLibJar=$((Resolve-Path -LiteralPath $CommonJar).Path)" }
    $tasks = @('releaseJar')
}
if ($CompileOnly) {
    $status = 'compile-only'
    Write-Warning 'Build candidate. Regression checks are skipped.'
} else {
    $status = if ($Target -eq 'Forge') { 'regression-passed' } else { 'build-verified' }
    $tasks = @('check') + $tasks
}
$output = Join-Path $project "build\local\$status"
$options += @("-PshanhaiBuildDir=$output", '--project-cache-dir', (Join-Path $output '.project-cache'))
& $gradle -p $project @options @tasks
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }

if ($Target -eq 'Forge') {
    $version = (Select-String -LiteralPath (Join-Path $project 'gradle.properties') -Pattern '^mod_version=(.+)$').Matches[0].Groups[1].Value.Trim()
    $jar = Join-Path $output "libs\gt_shanhai-$version.jar"
    & $gradle -p $project @options verifyModJar "-PshanhaiVerifyJar=$jar"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    $loader = 'Forge 1.20.1'
} else {
    $jars = @(Get-ChildItem -LiteralPath (Join-Path $output 'libs') -File -Filter 'uge-neoforge-1.21.1-*.jar' |
        Where-Object { $_.Name -match '^uge-neoforge-1\.21\.1-\d+\.\d+\.\d+\.jar$' })
    if ($jars.Count -ne 1) { throw 'Expected one versioned NeoForge runtime artifact in this build directory.' }
    $jar = $jars[0].FullName
    $loader = 'NeoForge 1.21.1'
}
$artifact = Get-FileHash -LiteralPath $jar -Algorithm SHA256
$manifest = "$jar.build-manifest.txt"
@("loader=$loader", "status=$status", "jar=$([IO.Path]::GetFileName($jar))", "sha256=$($artifact.Hash)") |
    Set-Content -LiteralPath $manifest -Encoding ASCII
$artifact
Write-Output "Build manifest: $manifest"
