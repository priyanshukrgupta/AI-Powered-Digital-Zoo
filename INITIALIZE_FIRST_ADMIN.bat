@echo off
setlocal DisableDelayedExpansion
title AI-Powered Digital Zoo - First Admin Setup
pushd "%~dp0" || exit /b 1
echo First Admin setup only. Existing Admin accounts block this operation.
echo For another Admin, sign in and use Accounts ^& staff - Add Admin.
"%SystemRoot%\System32\WindowsPowerShell\v1.0\powershell.exe" -NoProfile -ExecutionPolicy Bypass -File "%~dp0scripts\Initialize-FirstAdmin.ps1" -ResumeNativeRuntime
set "PROJECT_EXIT=%ERRORLEVEL%"
if "%PROJECT_EXIT%"=="10" (
    rem The helper already displayed the configured-Admin guidance; no prompts ran.
) else if "%PROJECT_EXIT%"=="0" (
    echo FIRST ADMIN SETUP COMPLETE. Use START_PROJECT.bat to sign in.
) else (
    echo FIRST ADMIN SETUP BLOCKED OR FAILED. Read the message above.
    echo An existing Admin cannot be replaced through this setup.
    echo Use the sign-in page's Forgot Password link for password recovery.
)
popd
if /i not "%~1"=="--no-pause" pause
exit /b %PROJECT_EXIT%
