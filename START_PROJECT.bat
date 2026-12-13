@echo off
setlocal DisableDelayedExpansion
title AI-Powered Digital Zoo - Start
pushd "%~dp0" || exit /b 1
set "PROJECT_BROWSER_OPTION="
if /i "%~2"=="--no-browser" set "PROJECT_BROWSER_OPTION=-NoBrowser"
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\Project-Lifecycle.ps1" -Action Start %PROJECT_BROWSER_OPTION%
set "PROJECT_EXIT=%ERRORLEVEL%"
if not "%PROJECT_EXIT%"=="0" echo Startup failed. Review the message above and the project log windows.
popd
if /i not "%~1"=="--no-pause" pause
exit /b %PROJECT_EXIT%
