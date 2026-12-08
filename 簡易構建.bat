@echo off
setlocal EnableExtensions DisableDelayedExpansion
if not defined JAVA_HOME set "JAVA_HOME=%ProgramFiles%\Java\jdk-21.0.11"
call "%~dp0gradlew.bat" -p "%~dp0." releaseJar ^
    "-PshanhaiBuildDir=build" ^
    -x verifyEasterEggBinary -x verifyReobfuscatedEasterEggPackaging -x verifyEasterEggPackaging
set "BUILD_EXIT=%ERRORLEVEL%"
if "%BUILD_EXIT%"=="0" echo JAR output directory: "%~dp0build\libs"

rem Keep the result visible when launched from Explorer.
set "BUILD_SCRIPT=%~f0"
setlocal EnableDelayedExpansion
set "EXPLORER_COMMAND=""!BUILD_SCRIPT!" ""
if /i "!CMDCMDLINE:* /c =!"=="!EXPLORER_COMMAND!" pause
exit /b !BUILD_EXIT!
