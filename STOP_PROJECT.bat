@echo off
setlocal DisableDelayedExpansion
title AI-Powered Digital Zoo - Stop
pushd "%~dp0" || exit /b 1
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\Project-Lifecycle.ps1" -Action Stop
set "PROJECT_EXIT=%ERRORLEVEL%"
if not "%PROJECT_EXIT%"=="0" echo Shutdown incomplete. Review the message above; unrelated processes were left alone.
popd
if /i not "%~1"=="--no-pause" pause
exit /b %PROJECT_EXIT%
