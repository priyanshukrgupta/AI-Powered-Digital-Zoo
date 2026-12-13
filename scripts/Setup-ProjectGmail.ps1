[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Project-Gmail.ps1')
$secret = $null
try {
    Write-Host 'One-time Gmail setup for this Digital Zoo project and Windows user.'
    Write-Host 'Use a Google App Password (requires 2-Step Verification). No email will be sent during setup.'
    $sender = (Read-Host 'Sending Gmail address').Trim()
    Assert-ProjectGmailSender $sender
    $secret = Read-Host 'Google App Password (masked; display spaces are allowed)' -AsSecureString
    Save-ProjectGmailConfiguration -Sender $sender -AppPassword $secret
    Write-Host 'Gmail settings saved in .runtime/gmail/settings.json; App Password encrypted with Windows DPAPI (current user).'
    Write-Host 'Double-click STOP_PROJECT.bat if running, then START_PROJECT.bat. Future daily starts need no PowerShell commands.'
} catch {
    # Do not print raw filesystem/DPAPI failures or prompt input.
    Write-Host 'Gmail setup failed. Use a valid sending address and a 16-character Google App Password, and ensure this project is writable under your normal Windows account. Rerun scripts/Setup-ProjectGmail.ps1.' -ForegroundColor Red
    exit 1
} finally {
    if ($null -ne $secret) { $secret.Dispose() }
}
