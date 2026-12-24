@echo off
setlocal
cd /d "%~dp0"
set "PSModulePath=%SystemRoot%\System32\WindowsPowerShell\v1.0\Modules"
powershell.exe -NoProfile -File "%~dp0tools\VoiceQA.ps1" -Interactive -QwenOnly
pause
