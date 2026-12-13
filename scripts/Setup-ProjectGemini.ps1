[CmdletBinding()]
param([switch]$Remove, [switch]$ModelOnly, [ValidateSet('gemini-2.5-flash','gemini-3.5-flash-lite')][string]$ChatModel = 'gemini-2.5-flash')
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'Project-Gemini.ps1')
$secret = $null
$stage = 'STORAGE'
try {
    if ($Remove -and $ModelOnly) { $stage = 'OPTIONS'; throw 'Choose one operation.' }
    if ($ModelOnly -and -not $PSBoundParameters.ContainsKey('ChatModel')) { $stage = 'OPTIONS'; throw 'Choose a model explicitly.' }
    if ($Remove) {
        Remove-ProjectGeminiConfiguration
        Write-Host 'Saved Gemini settings removed. Stop and start the project to remove the running backend copy. Revoke the key in Google AI Studio if needed.'
    } elseif ($ModelOnly) {
        Set-ProjectGeminiModel -ChatModel $ChatModel
        Write-Host "Gemini model set to $ChatModel. The encrypted API key was preserved without decryption or a prompt. Stop and start the project to apply."
    } else {
        if (-not $PSBoundParameters.ContainsKey('ChatModel')) {
            # Replacing a key must retain a previously selected working model.
            # Unreadable settings can still be replaced through the masked setup.
            try { $existing = Get-ProjectGeminiMetadata; if ($null -ne $existing) { $ChatModel = $existing.ChatModel } }
            catch { }
        }
        Write-Host 'One-time Gemini setup for this Digital Zoo checkout and Windows user.'
        Write-Host "Selected model: $ChatModel. Use a free-tier project WITHOUT linked billing; check model access and quota in Google AI Studio."
        Write-Host '2.5 Flash currently requires existing API access; use -ChatModel gemini-3.5-flash-lite if your free project cannot access it. No automatic fallback or billing changes.'
        $stage = 'PROMPT'
        $secret = Read-Host 'Gemini API key (masked; paste only the key value, never an assignment)' -AsSecureString
        $stage = 'KEY_FORMAT'
        Assert-ProjectGeminiSecret $secret
        $stage = 'STORAGE'
        Save-ProjectGeminiConfiguration -ApiKey $secret -ChatModel $ChatModel
        Write-Host 'Gemini settings saved with Windows DPAPI CurrentUser encryption in .runtime/gemini/settings.json.'
        Write-Host 'Double-click STOP_PROJECT.bat if running, then START_PROJECT.bat. Future starts need no key entry.'
    }
} catch {
    $guidance = switch ($stage) {
        'OPTIONS' { 'Use either -Remove, or -ModelOnly with an explicit -ChatModel, or the normal masked setup.' }
        'KEY_FORMAT' { 'Paste only the API key value, including any dots: no GEMINI_API_KEY= or GOOGLE_API_KEY= prefix, quotes, spaces or newlines. Expected 20 to 256 letters, digits, dots, hyphens or underscores. The input was not saved or displayed.' }
        'PROMPT' { 'Run setup in an interactive Windows PowerShell terminal under your normal Windows account so the masked prompt can read input.' }
        default { 'Check project write permissions and use the same normal Windows account/profile. Use Windows PowerShell: powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\scripts\Setup-ProjectGemini.ps1. Existing saved settings are retained if replacement fails.' }
    }
    Write-Host "Gemini setup failed [$stage]. $guidance" -ForegroundColor Red
    exit 1
} finally { if ($null -ne $secret) { $secret.Dispose() } }
