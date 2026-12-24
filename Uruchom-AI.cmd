@echo off
setlocal
set "PSModulePath=%SystemRoot%\System32\WindowsPowerShell\v1.0\Modules"
cd /d "%~dp0"
powershell.exe -NoProfile -File "%~dp0tools\LocalAI.ps1"
if errorlevel 1 pause
