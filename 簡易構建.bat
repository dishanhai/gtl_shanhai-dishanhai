@echo off
setlocal EnableExtensions DisableDelayedExpansion
if not defined JAVA_HOME set "JAVA_HOME=%ProgramFiles%\Java\jdk-21.0.11"
call "%~dp0gradlew.bat" -p "%~dp0." releaseJar ^
    "-PshanhaiBuildDir=build/local/compile-only" --project-cache-dir "%~dp0build\local\compile-only\.project-cache" ^
    -x verifyEasterEggBinary -x verifyReobfuscatedEasterEggPackaging -x verifyEasterEggPackaging
set "BUILD_EXIT=%ERRORLEVEL%"

rem Explorer opens a dedicated cmd /c window for this script.
set "BUILD_SCRIPT=%~f0"
setlocal EnableDelayedExpansion
set "EXPLORER_COMMAND=""!BUILD_SCRIPT!" ""
if /i "!CMDCMDLINE:* /c =!"=="!EXPLORER_COMMAND!" (
    echo.
    set "RESULT_COLOR=Red"
    if "!BUILD_EXIT!"=="0" set "RESULT_COLOR=Green"
    powershell.exe -NoProfile -Command "$message = 'Build exit code: !BUILD_EXIT!'; if ([Console]::IsOutputRedirected -or (Test-Path Env:NO_COLOR) -or $env:CI) { Write-Host $message } else { Write-Host $message -ForegroundColor !RESULT_COLOR! }" || echo Build exit code: !BUILD_EXIT!
    pause
)
exit /b !BUILD_EXIT!
