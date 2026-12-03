@echo off
setlocal
call "%~dp0build_mod.bat" -CompileOnly %*
exit /b %errorlevel%
