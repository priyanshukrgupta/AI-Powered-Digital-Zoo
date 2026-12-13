Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

function Get-NativeRuntimeContext {
    $projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')).TrimEnd('\')
    $runtimeRoot = Join-Path $projectRoot '.runtime\native'
    Assert-NativeWorkspacePath -ProjectRoot $projectRoot -Path $runtimeRoot
    return [pscustomobject]@{
        ProjectRoot = $projectRoot
        RuntimeRoot = $runtimeRoot
        StatePath = Join-Path $runtimeRoot 'state.json'
        SecretsPath = Join-Path $runtimeRoot 'secrets.json'
        MySqlConfig = Join-Path $runtimeRoot 'mysql.ini'
        MongoConfig = Join-Path $runtimeRoot 'mongod.yml'
    }
}

function Assert-NativeWorkspacePath {
    param([string]$ProjectRoot, [string]$Path)
    $root = [IO.Path]::GetFullPath($ProjectRoot).TrimEnd('\')
    $full = [IO.Path]::GetFullPath($Path)
    if (-not $full.StartsWith($root + '\', [StringComparison]::OrdinalIgnoreCase)) {
        throw 'The native runtime path must remain inside this project.'
    }
    $candidate = $full
    while ($candidate -and $candidate.Length -gt $root.Length) {
        if (Test-Path -LiteralPath $candidate) {
            $item = Get-Item -LiteralPath $candidate -Force
            if (($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) {
                throw 'Native runtime paths cannot traverse junctions or symbolic links.'
            }
        }
        $candidate = [IO.Path]::GetDirectoryName($candidate)
    }
}

function Protect-NativePrivatePath {
    param([string]$Path)
    $identity = [Security.Principal.WindowsIdentity]::GetCurrent().User
    $system = New-Object Security.Principal.SecurityIdentifier('S-1-5-18')
    $item = Get-Item -LiteralPath $Path -Force
    $sections = [Security.AccessControl.AccessControlSections]::Owner -bor [Security.AccessControl.AccessControlSections]::Access
    # Read and write only the relevant security sections. Get-Acl/Set-Acl can carry
    # audit information and require SeSecurityPrivilege in the sandbox context.
    $existing = $item.GetAccessControl($sections)
    $originalOwner = $existing.GetOwner([Security.Principal.SecurityIdentifier])
    $projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')).TrimEnd('\')
    $projectOwner = (Get-Item -LiteralPath $projectRoot -Force).GetAccessControl([Security.AccessControl.AccessControlSections]::Owner).GetOwner([Security.Principal.SecurityIdentifier])
    if ($item.PSIsContainer) { $acl = New-Object Security.AccessControl.DirectorySecurity }
    else { $acl = New-Object Security.AccessControl.FileSecurity }
    $acl.SetAccessRuleProtection($true, $false)
    $principals = @($identity, $system, $originalOwner, $projectOwner) | Group-Object -Property Value | ForEach-Object { $_.Group[0] }
    if ($item.PSIsContainer) {
        $inherit = [Security.AccessControl.InheritanceFlags]'ContainerInherit, ObjectInherit'
        foreach ($sid in $principals) {
            $rule = New-Object Security.AccessControl.FileSystemAccessRule($sid, 'FullControl', $inherit, 'None', 'Allow')
            [void]$acl.AddAccessRule($rule)
        }
    } else {
        foreach ($sid in $principals) {
            $rule = New-Object Security.AccessControl.FileSystemAccessRule($sid, 'FullControl', 'Allow')
            [void]$acl.AddAccessRule($rule)
        }
    }
    # The new descriptor marks only its DACL as modified: preserve ownership and
    # never attempt to inspect or replace the SACL/audit section.
    $item.SetAccessControl($acl)
}

function Write-NativePrivateFile {
    param([string]$Path, [string]$Content)
    $ctx = Get-NativeRuntimeContext
    Assert-NativeWorkspacePath -ProjectRoot $ctx.ProjectRoot -Path $Path
    if (-not (Test-Path -LiteralPath $Path)) { [IO.File]::Create($Path).Dispose() }
    Protect-NativePrivatePath -Path $Path
    [IO.File]::WriteAllText($Path, $Content, (New-Object Text.UTF8Encoding($false)))
}

function New-NativePassword {
    $bytes = New-Object byte[] 32
    $rng = [Security.Cryptography.RandomNumberGenerator]::Create()
    try { $rng.GetBytes($bytes) } finally { $rng.Dispose() }
    return ([BitConverter]::ToString($bytes)).Replace('-', '').ToLowerInvariant()
}

function Join-NativeArguments {
    param([string[]]$Arguments)
    $quoted = foreach ($argument in $Arguments) {
        if ($argument -match '["\r\n\x00]') { throw 'Unsafe native argument.' }
        if ($argument -match '\s') {
            if ($argument.EndsWith('\')) { throw 'A quoted native argument cannot end in a backslash.' }
            '"' + $argument + '"'
        } else { $argument }
    }
    return ($quoted -join ' ')
}

function Invoke-NativeQuiet {
    param([string]$Executable, [string[]]$Arguments, [int]$TimeoutSeconds = 15)
    $info = New-Object Diagnostics.ProcessStartInfo
    $info.FileName = $Executable
    $info.Arguments = Join-NativeArguments -Arguments $Arguments
    $info.UseShellExecute = $false
    $info.CreateNoWindow = $true
    $info.RedirectStandardOutput = $true
    $info.RedirectStandardError = $true
    $process = New-Object Diagnostics.Process
    $process.StartInfo = $info
    [void]$process.Start()
    $stdout = $process.StandardOutput.ReadToEndAsync()
    $stderr = $process.StandardError.ReadToEndAsync()
    if (-not $process.WaitForExit($TimeoutSeconds * 1000)) {
        # This is only a client process created immediately above, never a server/service.
        $process.Kill()
        throw 'A local database client timed out; no credentials or client diagnostics were printed.'
    }
    $result = [pscustomobject]@{ ExitCode = $process.ExitCode; Output = $stdout.Result; Error = $stderr.Result }
    $process.Dispose()
    return $result
}

function Start-NativeHiddenProcess {
    param([string]$Executable, [string[]]$Arguments, [string]$OutputPrefix)
    return Start-Process -FilePath $Executable -ArgumentList (Join-NativeArguments $Arguments) -WindowStyle Hidden -PassThru -RedirectStandardOutput ($OutputPrefix + '.stdout.log') -RedirectStandardError ($OutputPrefix + '.stderr.log')
}

function Test-NativePortOpen {
    param([int]$Port)
    $client = New-Object Net.Sockets.TcpClient
    try {
        $pending = $client.BeginConnect('127.0.0.1', $Port, $null, $null)
        if (-not $pending.AsyncWaitHandle.WaitOne(500)) { return $false }
        $client.EndConnect($pending)
        return $true
    } catch { return $false } finally { $client.Dispose() }
}

function Save-NativeState {
    param($Context, $State)
    Write-NativePrivateFile -Path $Context.StatePath -Content ($State | ConvertTo-Json -Depth 6)
}

function Read-NativeSecrets {
    param($Context)
    if (-not (Test-Path -LiteralPath $Context.SecretsPath)) { throw 'Native secrets are missing. Run Start-NativeRuntime.ps1 first.' }
    return Get-Content -LiteralPath $Context.SecretsPath -Raw | ConvertFrom-Json
}

function Read-NativeState {
    param($Context)
    if (-not (Test-Path -LiteralPath $Context.StatePath)) { return $null }
    return Get-Content -LiteralPath $Context.StatePath -Raw | ConvertFrom-Json
}

function Get-NativeOwnedProcess {
    param($Context, $Record)
    if ($null -eq $Record -or -not $Record.ProcessId) { return $null }
    $candidate = Get-CimInstance Win32_Process -Filter ('ProcessId = ' + [int]$Record.ProcessId) -ErrorAction Stop
    if ($null -eq $candidate) { return $null }
    if (-not $candidate.ExecutablePath -or -not $candidate.CommandLine) {
        throw 'Cannot verify the recorded native process identity; no process was stopped.'
    }
    if (-not ([IO.Path]::GetFullPath($candidate.ExecutablePath)).Equals([IO.Path]::GetFullPath($Record.Executable), [StringComparison]::OrdinalIgnoreCase)) {
        throw 'Recorded process ID now belongs to a different executable; no process was stopped.'
    }
    if ($candidate.CommandLine.IndexOf([string]$Record.IdentityPath, [StringComparison]::OrdinalIgnoreCase) -lt 0) {
        throw 'Recorded process does not reference this project runtime configuration; no process was stopped.'
    }
    Assert-NativeWorkspacePath -ProjectRoot $Context.ProjectRoot -Path $Record.IdentityPath
    if ([Math]::Abs((([datetime]$candidate.CreationDate).ToUniversalTime() - ([datetime]$Record.StartedAt).ToUniversalTime()).TotalSeconds) -gt 5) {
        throw 'Recorded process ID creation time changed; no process was stopped.'
    }
    return $candidate
}

function New-NativeProcessRecord {
    param($Process, [string]$Executable, [string]$IdentityPath)
    return [pscustomobject]@{ ProcessId = $Process.Id; Executable = $Executable; IdentityPath = $IdentityPath; StartedAt = $Process.StartTime.ToUniversalTime().ToString('o') }
}

function Wait-NativeClient {
    param([scriptblock]$Check, $ServerProcess, [int]$TimeoutSeconds = 45)
    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
    do {
        if ($null -ne $ServerProcess) {
            $ServerProcess.Refresh()
            if ($ServerProcess.HasExited) { throw 'A native database server exited. Inspect its protected .runtime/native logs locally.' }
        }
        if (& $Check) { return }
        Start-Sleep -Milliseconds 500
    } while ([DateTime]::UtcNow -lt $deadline)
    throw 'A native database did not become ready before the deadline. Inspect protected local logs; do not reset its data.'
}

function New-NativeMySqlClientFile {
    param($Context, [string]$User, [string]$Password, [int]$Port = 3307)
    $path = Join-Path $Context.RuntimeRoot ('mysql-client-' + [Guid]::NewGuid().ToString('N') + '.cnf')
    $content = "[client]`nuser=$User`npassword=$Password`nhost=127.0.0.1`nport=$Port`nconnect-timeout=3`n"
    Write-NativePrivateFile -Path $path -Content $content
    return $path
}

function Remove-NativeTemporaryFile {
    param($Context, [string]$Path)
    Assert-NativeWorkspacePath -ProjectRoot $Context.ProjectRoot -Path $Path
    if (Test-Path -LiteralPath $Path) {
        $item = Get-Item -LiteralPath $Path -Force
        if ($item.PSIsContainer) { throw 'Only an individual native temporary file may be removed.' }
        Remove-Item -LiteralPath $Path -Force
    }
}

function Invoke-NativeMongoScript {
    param($Context, [string]$Shell, [string]$Script)
    $path = Join-Path $Context.RuntimeRoot ('mongo-client-' + [Guid]::NewGuid().ToString('N') + '.js')
    Write-NativePrivateFile -Path $path -Content $Script
    try {
        return Invoke-NativeQuiet -Executable $Shell -Arguments @('--quiet', '--norc', '--nodb', '--file', $path) -TimeoutSeconds 20
    } finally { Remove-NativeTemporaryFile -Context $Context -Path $path }
}

function Get-NativeMongoAuthenticatedScript {
    param($Secrets, [string]$Body, [string]$Database = 'admin', [string]$User = '', [string]$Password = '')
    if (-not $User) { $User = $Secrets.MongoAdminUser; $Password = $Secrets.MongoAdminPassword }
    $dbJson = $Database | ConvertTo-Json -Compress
    $userJson = $User | ConvertTo-Json -Compress
    $passwordJson = $Password | ConvertTo-Json -Compress
    return "try { const c = new Mongo('mongodb://127.0.0.1:27018/?serverSelectionTimeoutMS=3000'); const d = c.getDB($dbJson); if (!d.auth($userJson, $passwordJson)) { quit(2); } $Body } catch (_) { print('NATIVE_MONGO_OPERATION_FAILED'); quit(2); }"
}
