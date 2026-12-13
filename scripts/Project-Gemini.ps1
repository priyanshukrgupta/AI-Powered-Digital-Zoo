# Separate from Gmail. Keyless SecureString serialization is DPAPI CurrentUser.
Import-Module -Name (Join-Path $PSHOME 'Modules/Microsoft.PowerShell.Security/Microsoft.PowerShell.Security.psd1') -ErrorAction Stop
. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')

function Get-ProjectGeminiPath {
    param([string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))))
    Join-Path $ProjectRoot '.runtime/gemini/settings.json'
}

function Assert-ProjectGeminiSecret([Security.SecureString]$Secret) {
    $pointer = [IntPtr]::Zero
    try {
        if ($null -eq $Secret -or $Secret.Length -lt 20 -or $Secret.Length -gt 256) { throw 'Invalid key.' }
        $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Secret)
        for ($i = 0; $i -lt $Secret.Length; $i++) {
            $code = [int][Runtime.InteropServices.Marshal]::ReadInt16($pointer, $i * 2)
            if (-not (($code -ge 65 -and $code -le 90) -or ($code -ge 97 -and $code -le 122) -or ($code -ge 48 -and $code -le 57) -or $code -in 45,46,95)) { throw 'Invalid key.' }
        }
    } catch { throw 'Enter the Gemini API key without spaces or control characters (20 to 256 letters, digits, dots, hyphens or underscores).' }
    finally { if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) } }
}

function Save-ProjectGeminiConfiguration {
    param(
        [Parameter(Mandatory)][Security.SecureString]$ApiKey,
        [ValidateSet('gemini-2.5-flash','gemini-3.5-flash-lite')][string]$ChatModel = 'gemini-2.5-flash',
        [string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')))
    )
    Assert-ProjectGeminiSecret $ApiKey
    $temporary = $null
    try {
        $path = Get-ProjectGeminiPath $ProjectRoot
        Assert-NativeWorkspacePath -ProjectRoot $ProjectRoot -Path $path
        $directory = Split-Path $path -Parent
        if (-not (Test-Path -LiteralPath $directory)) { [void](New-Item -ItemType Directory -Path $directory -Force) }
        Protect-NativePrivatePath $directory
        if (Test-Path -LiteralPath $path) { Protect-NativePrivatePath $path }
        $content = [ordered]@{ Version = 1; Protection = 'DPAPI-CurrentUser'; ChatModel = $ChatModel; ApiKey = (ConvertFrom-SecureString -SecureString $ApiKey -ErrorAction Stop) } | ConvertTo-Json
        $temporary = Join-Path $directory ([Guid]::NewGuid().ToString('N') + '.tmp')
        Write-NativePrivateFile -Path $temporary -Content $content
        if (Test-Path -LiteralPath $path) { [IO.File]::Replace($temporary, $path, [NullString]::Value) }
        else { [IO.File]::Move($temporary, $path) }
    } finally { if ($temporary -and (Test-Path -LiteralPath $temporary)) { Remove-Item -LiteralPath $temporary -Force } }
}

function Get-ProjectGeminiMetadata {
    param([string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))))
    try {
        $path = Get-ProjectGeminiPath $ProjectRoot
        Assert-NativeWorkspacePath -ProjectRoot $ProjectRoot -Path $path
        if (-not (Test-Path -LiteralPath $path -ErrorAction Stop)) { return $null }
        if ((Get-Item -LiteralPath $path).Length -gt 16384) { throw 'Settings limit.' }
        $settings = [IO.File]::ReadAllText($path) | ConvertFrom-Json -ErrorAction Stop
        if ($settings.Version -ne 1 -or $settings.Protection -cne 'DPAPI-CurrentUser' -or $settings.ChatModel -cnotin @('gemini-2.5-flash','gemini-3.5-flash-lite') -or $settings.ApiKey -cnotmatch '^[0-9a-fA-F]{100,12000}$') { throw 'Invalid settings.' }
        return $settings
    } catch { throw 'Saved Digital Zoo Gemini settings could not be read for this Windows user. Rerun scripts/Setup-ProjectGemini.ps1 to replace them, or use -Remove. Then stop and start the project.' }
}

function Read-ProjectGeminiConfiguration {
    # Only called by the backend launcher, never the frontend or main lifecycle.
    param([string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))))
    $secret = $null
    try {
        $settings = Get-ProjectGeminiMetadata $ProjectRoot
        if ($null -eq $settings) { return $null }
        $secret = ConvertTo-SecureString -String $settings.ApiKey -ErrorAction Stop
        Assert-ProjectGeminiSecret $secret
        $result = [pscustomobject]@{ ChatModel = $settings.ChatModel; ApiKey = $secret }
        $secret = $null
        return $result
    } catch { throw 'Saved Digital Zoo Gemini settings could not be decrypted for this Windows user. Rerun scripts/Setup-ProjectGemini.ps1 to replace them, or use -Remove. Then stop and start the project.' }
    finally { if ($null -ne $secret) { $secret.Dispose() } }
}

function Assert-ProjectGeminiConfiguration {
    param([string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))))
    $settings = Get-ProjectGeminiMetadata $ProjectRoot
    if ($null -ne $settings) {
        foreach ($asset in @('model.onnx','tokenizer.json')) {
            $path = Join-Path $ProjectRoot ('.runtime/models/multilingual-e5-small/' + $asset)
            Assert-NativeWorkspacePath -ProjectRoot $ProjectRoot -Path $path
            if (-not (Test-Path -LiteralPath $path -PathType Leaf)) { throw 'Saved Gemini setup requires the local E5 assets. Run scripts/Install-AssistantModel.ps1. No automatic download was attempted.' }
        }
    }
}

function Remove-ProjectGeminiConfiguration {
    param([string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))))
    $path = Get-ProjectGeminiPath $ProjectRoot
    Assert-NativeWorkspacePath -ProjectRoot $ProjectRoot -Path $path
    if (Test-Path -LiteralPath $path) { Remove-Item -LiteralPath $path -Force }
}

function Set-ProjectGeminiModel {
    param(
        [Parameter(Mandatory)][ValidateSet('gemini-2.5-flash','gemini-3.5-flash-lite')][string]$ChatModel,
        [string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')))
    )
    # Changing a public model selection never decrypts or replaces the API key.
    $settings = Get-ProjectGeminiMetadata $ProjectRoot
    if ($null -eq $settings) { throw 'Complete the masked Gemini setup before changing its model.' }
    $path = Get-ProjectGeminiPath $ProjectRoot
    $directory = Split-Path $path -Parent
    $temporary = Join-Path $directory ([Guid]::NewGuid().ToString('N') + '.tmp')
    try {
        Protect-NativePrivatePath $directory
        Protect-NativePrivatePath $path
        $settings.ChatModel = $ChatModel
        Write-NativePrivateFile -Path $temporary -Content ($settings | ConvertTo-Json)
        [IO.File]::Replace($temporary, $path, [NullString]::Value)
    } finally { if (Test-Path -LiteralPath $temporary) { Remove-Item -LiteralPath $temporary -Force } }
}
