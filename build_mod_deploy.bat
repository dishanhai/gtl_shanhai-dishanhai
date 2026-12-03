@echo off
setlocal
powershell.exe -NoProfile -File "%~dp0deploy-local.ps1" %*
exit /b %errorlevel%
