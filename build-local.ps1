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
$useColor = -not ([Console]::IsOutputRedirected -or (Test-Path Env:NO_COLOR) -or $env:CI)

function Write-BuildStatus([string] $Message, [ConsoleColor] $Color) {
    if ($useColor) {
        Write-Host $Message -ForegroundColor $Color
    } else {
        Write-Host $Message
    }
}

if (-not $JavaHome) { $JavaHome = Join-Path $env:ProgramFiles 'Java\jdk-21.0.11' }
$java = Join-Path $JavaHome 'bin\java.exe'
if (-not (Test-Path -LiteralPath $java -PathType Leaf)) { throw "JDK 21 not found: $JavaHome" }
$gradle = Join-Path $PSScriptRoot 'gradlew.bat'
if ($GradleCommand) {
    $gradle = (Get-Command $GradleCommand -CommandType Application -ErrorAction Stop | Select-Object -First 1).Source
}
$env:JAVA_HOME = $JavaHome

$project = $PSScriptRoot
$consoleMode = if ($useColor) { 'auto' } else { 'plain' }
$options = @('--no-daemon', "--console=$consoleMode")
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
    Write-BuildStatus '[TEST] Regression checks skipped (compile-only build).' Cyan
} else {
    $status = if ($Target -eq 'Forge') { 'regression-passed' } else { 'build-verified' }
    $verification = if ($Target -eq 'Forge') { 'fullTest' } else { 'check' }
    $tasks = @($verification) + $tasks
    Write-BuildStatus '[TEST] Running regression checks with the build.' Cyan
}
$output = Join-Path $project "build\local\$status"
$options += @("-PshanhaiBuildDir=$output", '--project-cache-dir', (Join-Path $output '.project-cache'))
function Invoke-BuildGradle {
    # Gradle emits UTF-8; Windows PowerShell otherwise decodes native output using the console code page.
    $previousEncoding = [Console]::OutputEncoding
    $previousGradleOpts = $env:GRADLE_OPTS
    $OutputEncoding = [Text.UTF8Encoding]::new($false)
    try {
        [Console]::OutputEncoding = $OutputEncoding
        $env:GRADLE_OPTS = ($previousGradleOpts + ' -Dfile.encoding=UTF-8 -Dstdout.encoding=UTF-8 -Dstderr.encoding=UTF-8').Trim()
        & $gradle -p $project @options @args
    } finally {
        $env:GRADLE_OPTS = $previousGradleOpts
        [Console]::OutputEncoding = $previousEncoding
    }
}

Invoke-BuildGradle @tasks
if ($LASTEXITCODE -ne 0) {
    Write-BuildStatus "[FAIL] Gradle build exited with code $LASTEXITCODE." Red
    exit $LASTEXITCODE
}

if ($Target -eq 'Forge') {
    $version = (Select-String -LiteralPath (Join-Path $project 'gradle.properties') -Pattern '^mod_version=(.+)$').Matches[0].Groups[1].Value.Trim()
    $jar = Join-Path $output "libs\gt_shanhai-$version.jar"
    Invoke-BuildGradle verifyModJar "-PshanhaiVerifyJar=$jar"
    if ($LASTEXITCODE -ne 0) {
        Write-BuildStatus "[FAIL] JAR verification exited with code $LASTEXITCODE." Red
        exit $LASTEXITCODE
    }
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
Write-Output "JAR: $jar"
Write-Output "Build manifest: $manifest"
Write-BuildStatus '[OK] Build completed and manifest written.' Green
