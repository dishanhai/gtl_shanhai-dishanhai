@echo off
setlocal
powershell.exe -NoProfile -File "%~dp0build-local.ps1" %*
exit /b %errorlevel%
