# Shared by one-time setup and backend startup. Windows PowerShell's keyless
# ConvertFrom/To-SecureString uses Windows DPAPI with CurrentUser scope.
# CMD can inherit PowerShell 7 module paths from an editor. Load this shell's
# security module explicitly so its SecureString commands remain available.
Import-Module -Name (Join-Path $PSHOME 'Modules/Microsoft.PowerShell.Security/Microsoft.PowerShell.Security.psd1') -ErrorAction Stop
. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')

function Get-ProjectGmailPath {
    param([string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))))
    Join-Path $ProjectRoot '.runtime/gmail/settings.json'
}

function Assert-ProjectGmailSender([string]$Sender) {
    try {
        $address = [Net.Mail.MailAddress]::new($Sender)
        if ($Sender -match '[\r\n]' -or $address.Address -cne $Sender -or $address.Host -notmatch '\.') { throw 'Invalid sender.' }
    } catch { throw 'Enter only the sending Gmail email address, without a display name.' }
}

function Copy-ProjectGmailSecret([Security.SecureString]$Secret) {
    # Remove Google's display spaces without creating a managed plaintext string.
    $normalized = [Security.SecureString]::new()
    $pointer = [IntPtr]::Zero
    try {
        $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($Secret)
        for ($index = 0; $index -lt $Secret.Length; $index++) {
            $code = [int][Runtime.InteropServices.Marshal]::ReadInt16($pointer, $index * 2)
            if ($code -eq 32) { continue }
            if (-not (($code -ge 65 -and $code -le 90) -or ($code -ge 97 -and $code -le 122) -or ($code -ge 48 -and $code -le 57))) {
                throw 'Enter the 16-character Google App Password; display spaces are allowed.'
            }
            $normalized.AppendChar([char]$code)
        }
        if ($normalized.Length -ne 16) { throw 'Enter the 16-character Google App Password; display spaces are allowed.' }
        $normalized.MakeReadOnly()
        return $normalized
    } catch { $normalized.Dispose(); throw }
    finally {
        if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
    }
}

function Save-ProjectGmailConfiguration {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory)][string]$Sender,
        [Parameter(Mandatory)][Security.SecureString]$AppPassword,
        [string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')))
    )
    $Sender = $Sender.Trim()
    Assert-ProjectGmailSender $Sender
    $normalized = Copy-ProjectGmailSecret $AppPassword
    $temporary = $null
    try {
        $path = Get-ProjectGmailPath $ProjectRoot
        Assert-NativeWorkspacePath -ProjectRoot $ProjectRoot -Path $path
        $directory = Split-Path $path -Parent
        if (-not (Test-Path -LiteralPath $directory)) { [void](New-Item -ItemType Directory -Path $directory -Force) }
        Protect-NativePrivatePath $directory
        $content = [ordered]@{
            Version = 1
            Protection = 'DPAPI-CurrentUser'
            Sender = $Sender
            AppPassword = (ConvertFrom-SecureString -SecureString $normalized -ErrorAction Stop)
        } | ConvertTo-Json
        $temporary = Join-Path $directory ([Guid]::NewGuid().ToString('N') + '.tmp')
        Write-NativePrivateFile -Path $temporary -Content $content
        # Replace only after encryption and the private write have succeeded.
        if (Test-Path -LiteralPath $path) { [IO.File]::Replace($temporary, $path, [NullString]::Value) }
        else { [IO.File]::Move($temporary, $path) }
    } finally {
        $normalized.Dispose()
        if ($temporary -and (Test-Path -LiteralPath $temporary)) { Remove-Item -LiteralPath $temporary -Force }
    }
}

function Read-ProjectGmailConfiguration {
    [CmdletBinding()]
    param([string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))))
    $secret = $null
    $normalized = $null
    try {
        $path = Get-ProjectGmailPath $ProjectRoot
        Assert-NativeWorkspacePath -ProjectRoot $ProjectRoot -Path $path
        if (-not (Test-Path -LiteralPath $path -ErrorAction Stop)) { return $null }
        $settings = [IO.File]::ReadAllText($path) | ConvertFrom-Json -ErrorAction Stop
        if ($settings.Version -ne 1 -or $settings.Protection -cne 'DPAPI-CurrentUser') { throw 'Unsupported settings.' }
        Assert-ProjectGmailSender $settings.Sender
        $secret = ConvertTo-SecureString -String $settings.AppPassword -ErrorAction Stop
        $normalized = Copy-ProjectGmailSecret $secret
        $result = [pscustomobject]@{ Sender = [string]$settings.Sender; AppPassword = $normalized }
        $normalized = $null # Caller owns and disposes this SecureString.
        return $result
    } catch {
        # Never include JSON, ciphertext, sender or cryptographic exceptions.
        throw 'Saved Digital Zoo Gmail settings could not be read for this Windows user. Rerun: powershell -NoProfile -ExecutionPolicy Bypass -File ".\scripts\Setup-ProjectGmail.ps1". Then stop and start the project.'
    } finally {
        if ($null -ne $secret) { $secret.Dispose() }
        if ($null -ne $normalized) { $normalized.Dispose() }
    }
}

function Assert-ProjectGmailConfiguration {
    # Preflight before databases/windows start; never exports any environment.
    $settings = Read-ProjectGmailConfiguration
    if ($null -ne $settings) { $settings.AppPassword.Dispose() }
}

function New-ProjectBackendStartInfo {
    [CmdletBinding()]
    param(
        [Parameter(Mandatory)][string]$Executable,
        [Parameter(Mandatory)][string]$Jar,
        [ValidatePattern('^[0-9]{2,4}m$')][string]$MaxHeap = '384m',
        [string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')))
    )
    $info = [Diagnostics.ProcessStartInfo]::new()
    $info.FileName = $Executable
    $info.Arguments = Join-NativeArguments @("-Xmx$MaxHeap", '-XX:MaxMetaspaceSize=192m', '-jar', $Jar, '--debug=false')
    $info.WorkingDirectory = Join-Path $ProjectRoot 'backend'
    $info.UseShellExecute = $false
    # Inherit the live console, preserving the existing backend log window.
    $settings = Read-ProjectGmailConfiguration -ProjectRoot $ProjectRoot
    if ($null -ne $settings) {
        $pointer = [IntPtr]::Zero
        try {
            $info.EnvironmentVariables['AUTH_MAIL_MODE'] = 'smtp'
            $info.EnvironmentVariables['SPRING_MAIL_HOST'] = 'smtp.gmail.com'
            $info.EnvironmentVariables['SPRING_MAIL_PORT'] = '587'
            $info.EnvironmentVariables['SPRING_MAIL_USERNAME'] = $settings.Sender
            $info.EnvironmentVariables['AUTH_MAIL_FROM'] = $settings.Sender
            $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($settings.AppPassword)
            # Plaintext exists only in memory for the backend child environment.
            $info.EnvironmentVariables['SPRING_MAIL_PASSWORD'] = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
        } finally {
            if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
            $settings.AppPassword.Dispose()
        }
    }
    return $info
}
