[CmdletBinding()]
param(
    [ValidateSet('Start', 'Stop', 'BackendWindow', 'FrontendWindow')][string]$Action = 'Start',
    [string]$RunId = '',
    [switch]$NoBrowser
)

# Windows PowerShell 5.1, no extra modules/packages. State contains process
# identities only; no credentials, environment copies or signing keys.
. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')
$script:ProjectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')).TrimEnd('\')
$script:Self = Join-Path $PSScriptRoot 'Project-Lifecycle.ps1'
$script:PowerShellExe = Join-Path $PSHOME 'powershell.exe'
$script:LauncherRoot = Join-Path $script:ProjectRoot '.runtime/project-launcher'
$script:LauncherState = Join-Path $script:LauncherRoot 'state.json'
$script:BackendJar = Join-Path $script:ProjectRoot 'backend/target/digital-zoo-backend-0.1.0.jar'
$script:ViteEntry = Join-Path $script:ProjectRoot 'frontend/node_modules/vite/bin/vite.js'
$script:FrontendUrl = 'http://127.0.0.1:5173'
$script:BackendUrl = 'http://127.0.0.1:8180'

if (-not ('ZooLauncher.CommandLine' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.Runtime.InteropServices;
namespace ZooLauncher {
    public static class CommandLine {
        [DllImport("shell32.dll", SetLastError=true, CharSet=CharSet.Unicode)]
        static extern IntPtr CommandLineToArgvW(string command, out int count);
        [DllImport("kernel32.dll")] static extern IntPtr LocalFree(IntPtr memory);
        public static string[] Split(string command) {
            int count; IntPtr memory = CommandLineToArgvW(command, out count);
            if (memory == IntPtr.Zero) throw new InvalidOperationException("Cannot parse process identity.");
            try {
                var result = new string[count];
                for (int i=0; i<count; i++) result[i] = Marshal.PtrToStringUni(Marshal.ReadIntPtr(memory, i*IntPtr.Size));
                return result;
            } finally { LocalFree(memory); }
        }
    }
}
'@
}

function Test-ProjectPathEqual([string]$First, [string]$Second) {
    if (-not $First -or -not $Second -or -not [IO.Path]::IsPathRooted($First)) { return $false }
    try { return [IO.Path]::GetFullPath($First).Equals([IO.Path]::GetFullPath($Second), [StringComparison]::OrdinalIgnoreCase) }
    catch { return $false }
}

function Get-ProjectAppKind($Process) {
    if (-not $Process.CommandLine -or -not $Process.ExecutablePath) { return '' }
    $arguments = [ZooLauncher.CommandLine]::Split($Process.CommandLine)
    if ($Process.Name -ieq 'java.exe') {
        for ($index=1; $index -lt $arguments.Length-1; $index++) {
            if ($arguments[$index] -ceq '-jar' -and (Test-ProjectPathEqual $arguments[$index+1] $script:BackendJar)) { return 'Backend' }
        }
    }
    if ($Process.Name -ieq 'node.exe') {
        # Match the executable script argument, never a substring in --eval,
        # another project's path, npm itself or an IDE/language-server process.
        if ($arguments.Length -gt 1 -and (Test-ProjectPathEqual $arguments[1] $script:ViteEntry)) { return 'Frontend' }
    }
    return ''
}

function Get-ProjectAppProcesses {
    @(Get-CimInstance Win32_Process -Filter "Name='java.exe' OR Name='node.exe'" -ErrorAction Stop |
        Where-Object { (Get-ProjectAppKind $_) -ne '' })
}

function Get-ProjectProcessRoots([object[]]$Processes) {
    $ids = @($Processes | ForEach-Object { [int]$_.ProcessId })
    @($Processes | Where-Object { $ids -notcontains [int]$_.ParentProcessId })
}

function New-ProjectProcessRecord($Process, [string]$Kind, [string]$WindowRunId = '') {
    if (-not $Process.ExecutablePath -or -not $Process.CommandLine) { throw 'Cannot record an unverifiable process.' }
    [pscustomobject]@{
        ProcessId = [int]$Process.ProcessId; StartedAt = ([datetime]$Process.CreationDate).ToUniversalTime().ToString('o')
        Executable = [string]$Process.ExecutablePath; CommandLine = [string]$Process.CommandLine
        Kind = $Kind; RunId = $WindowRunId
    }
}

function Test-ProjectRecordIdentity($Process, $Record) {
    return $null -ne $Process -and
        (Test-ProjectPathEqual $Process.ExecutablePath $Record.Executable) -and
        $Process.CommandLine -ceq $Record.CommandLine -and
        ([datetime]$Process.CreationDate).ToUniversalTime().ToString('o') -ceq $Record.StartedAt
}

function Test-ProjectWindowIdentity($Process, $Record) {
    if (-not (Test-ProjectRecordIdentity $Process $Record)) { return $false }
    if ($Record.Kind -notin @('BackendWindow','FrontendWindow') -or -not (Test-ProjectPathEqual $Process.ExecutablePath $script:PowerShellExe)) { return $false }
    $parsedRun = [Guid]::Empty
    if (-not [Guid]::TryParse($Record.RunId, [ref]$parsedRun)) { return $false }
    $arguments = [ZooLauncher.CommandLine]::Split($Process.CommandLine)
    $fileMatches=$false; $roleMatches=$false; $runMatches=$false
    for ($index=1; $index -lt $arguments.Length-1; $index++) {
        if ($arguments[$index] -ieq '-File') { $fileMatches = Test-ProjectPathEqual $arguments[$index+1] $script:Self }
        if ($arguments[$index] -ieq '-Action') { $roleMatches = $arguments[$index+1] -ceq $Record.Kind }
        if ($arguments[$index] -ieq '-RunId') { $runMatches = $arguments[$index+1] -ceq $Record.RunId }
    }
    return $fileMatches -and $roleMatches -and $runMatches
}

function Read-ProjectLauncherState {
    if (-not (Test-Path -LiteralPath $script:LauncherState)) {
        return [pscustomobject]@{ Version=1; ProjectRoot=$script:ProjectRoot; Status='Stopped'; Windows=@(); Apps=@() }
    }
    $state = Get-Content -LiteralPath $script:LauncherState -Raw | ConvertFrom-Json
    if ($state.Version -ne 1 -or -not (Test-ProjectPathEqual $state.ProjectRoot $script:ProjectRoot)) {
        throw 'Launcher state is invalid or belongs to another checkout. No processes were changed.'
    }
    return $state
}

function Save-ProjectLauncherState($State) {
    Assert-NativeWorkspacePath -ProjectRoot $script:ProjectRoot -Path $script:LauncherState
    $temporary = $script:LauncherState + '.tmp'
    [IO.File]::WriteAllText($temporary, ($State | ConvertTo-Json -Depth 6), [Text.UTF8Encoding]::new($false))
    Move-Item -LiteralPath $temporary -Destination $script:LauncherState -Force
}

function Get-ProjectWindowResultPath([string]$Role, [string]$WindowRunId) {
    $parsedRun = [Guid]::Empty
    if ($Role -notin @('BackendWindow','FrontendWindow') -or -not [Guid]::TryParse($WindowRunId, [ref]$parsedRun)) { throw 'Invalid project window identity.' }
    Join-Path $script:LauncherRoot ($Role + '-' + $parsedRun.ToString('D') + '.exit.json')
}

function Invoke-ProjectWindow {
    $resultPath = Get-ProjectWindowResultPath $Action $RunId
    Assert-NativeWorkspacePath -ProjectRoot $script:ProjectRoot -Path $resultPath
    $role = $Action.Replace('Window','')
    $Host.UI.RawUI.WindowTitle = "Digital Zoo - $role logs"
    $code = 1
    try {
        if ($Action -eq 'BackendWindow') {
            Set-Location -LiteralPath $script:ProjectRoot
            & (Join-Path $PSScriptRoot 'Invoke-Backend.ps1') -Task Run
            $code = 0
        } else {
            Set-Location -LiteralPath (Join-Path $script:ProjectRoot 'frontend')
            $env:NODE_OPTIONS = '--max-old-space-size=768'
            $npm = (Get-Command npm.cmd -ErrorAction Stop).Source
            # Native stderr includes ordinary dev-server warnings. Exit status,
            # not PowerShell's NativeCommandError conversion, determines failure.
            $ErrorActionPreference = 'Continue'
            & $npm run dev
            $code = $LASTEXITCODE
        }
    } catch { Write-Host ("[ERROR] $role stopped: " + $_.Exception.Message) -ForegroundColor Red }
    finally {
        [IO.File]::WriteAllText($resultPath, (@{ ExitCode=$code; EndedAt=[DateTime]::UtcNow.ToString('o') } | ConvertTo-Json), [Text.UTF8Encoding]::new($false))
        Write-Host "$role is no longer running. This window stays open for its logs. Use START_PROJECT.bat to start again."
        $Host.UI.RawUI.WindowTitle = "Digital Zoo - $role stopped"
    }
}

function Invoke-ProjectDatabaseHelper([string]$Name, [string[]]$ExtraArguments = @()) {
    $arguments = @('-NoProfile','-ExecutionPolicy','Bypass','-File',(Join-Path $PSScriptRoot $Name)) + $ExtraArguments
    $savedPreference = $ErrorActionPreference
    try { $ErrorActionPreference='Continue'; & $script:PowerShellExe @arguments; $code=$LASTEXITCODE }
    finally { $ErrorActionPreference=$savedPreference }
    if ($code -ne 0) { throw "$Name did not complete. Existing data and unrelated services were preserved; inspect the message above." }
}

function Assert-ProjectPortOwnership([int]$Port, [object[]]$Processes) {
    if (-not (Test-NativePortOpen -Port $Port)) { return }
    # Remote port zero identifies a passive endpoint. Some Windows networking
    # providers report a different State enum despite a reachable listening port.
    $listeners = @(Get-NetTCPConnection -LocalPort $Port -ErrorAction Stop | Where-Object {
        $_.RemotePort -eq 0 -and $_.LocalAddress -in @('127.0.0.1','0.0.0.0','::','::1')
    })
    $ids = @($Processes | ForEach-Object { [int]$_.ProcessId })
    if (-not $listeners.Count -or @($listeners | Where-Object { $ids -notcontains [int]$_.OwningProcess }).Count) {
        throw "Port $Port is occupied by an unverified process. It was not stopped and no duplicate server was launched."
    }
}

function Start-ProjectLogWindow([string]$Role, $State) {
    $token = [Guid]::NewGuid().ToString('D')
    $arguments = @('-NoLogo','-NoProfile','-ExecutionPolicy','Bypass','-NoExit','-File',$script:Self,'-Action',$Role,'-RunId',$token)
    # Visible windows are intentional: the user requested separate live logs.
    $window = Start-Process -FilePath $script:PowerShellExe -ArgumentList (Join-NativeArguments $arguments) -WorkingDirectory $script:ProjectRoot -WindowStyle Normal -PassThru
    $process = Get-CimInstance Win32_Process -Filter ('ProcessId=' + $window.Id) -ErrorAction Stop
    if ($null -eq $process) { throw 'The project log window exited before it could be tracked.' }
    $record = New-ProjectProcessRecord $process $Role $token
    $State.Windows = @($State.Windows) + @($record)
    Save-ProjectLauncherState $State
    return $record
}

function Test-ProjectPlatform($Platform) {
    return $Platform.name -ceq 'AI-Powered Digital Zoo' -and $Platform.environment -ceq 'LOCAL' -and $Platform.authenticationImplemented -eq $true
}

function Wait-ProjectReady([string]$Role, $WindowRecord, [int]$TimeoutSeconds) {
    $deadline = [DateTime]::UtcNow.AddSeconds($TimeoutSeconds)
    do {
        if ($null -ne $WindowRecord) {
            $resultPath = Get-ProjectWindowResultPath $WindowRecord.Kind $WindowRecord.RunId
            if (Test-Path -LiteralPath $resultPath) { throw "$Role exited before readiness. Read its separate log window, then use STOP_PROJECT.bat to clean up." }
            $window = Get-CimInstance Win32_Process -Filter ('ProcessId=' + [int]$WindowRecord.ProcessId) -ErrorAction Stop
            if (-not (Test-ProjectWindowIdentity $window $WindowRecord)) { throw "$Role log window closed before startup finished." }
        }
        try {
            if ($Role -eq 'Backend') {
                $health = Invoke-RestMethod ($script:BackendUrl + '/actuator/health') -TimeoutSec 3
                $platform = Invoke-RestMethod ($script:BackendUrl + '/api/v1/platform') -TimeoutSec 3
                if ($health.status -ceq 'UP' -and (Test-ProjectPlatform $platform)) { return }
            } else {
                $page = Invoke-WebRequest $script:FrontendUrl -UseBasicParsing -TimeoutSec 3
                $platform = Invoke-RestMethod ($script:FrontendUrl + '/api/v1/platform') -TimeoutSec 3
                if ($page.StatusCode -eq 200 -and $page.Content.Contains('AI-Powered Digital Zoo') -and (Test-ProjectPlatform $platform)) { return }
            }
        } catch { } # Server-not-ready responses are retried until the bounded deadline.
        Start-Sleep -Milliseconds 1000
    } while ([DateTime]::UtcNow -lt $deadline)
    throw "$Role readiness timed out. Review its log window. Use STOP_PROJECT.bat before retrying; no duplicate server will be launched."
}

function Invoke-ProjectStart($State) {
    foreach ($path in @('.env','.runtime/auth/auth.properties','.runtime/auth/tickets.properties','backend/target/digital-zoo-backend-0.1.0.jar','frontend/node_modules/vite/bin/vite.js')) {
        if (-not (Test-Path -LiteralPath (Join-Path $script:ProjectRoot $path) -PathType Leaf)) { throw "Required existing file is missing: $path. No initialization, dependency installation or automatic build was attempted." }
    }
    [void](Get-Command java.exe -ErrorAction Stop); [void](Get-Command npm.cmd -ErrorAction Stop)
    . (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
    Import-ProjectEnvironment -OverwriteExisting
    if ($env:SERVER_PORT -ne '8180' -or $env:SERVER_ADDRESS -ne '127.0.0.1' -or $env:SPRING_PROFILES_ACTIVE -ne 'dev' -or $env:BACKEND_PROXY_TARGET.TrimEnd('/') -ne $script:BackendUrl -or $env:VITE_API_BASE_URL) {
        throw 'The environment differs from the verified native Phase 10 configuration. No environment file was changed.'
    }
    $apps = @(Get-ProjectAppProcesses)
    $backend = @($apps | Where-Object { (Get-ProjectAppKind $_) -eq 'Backend' })
    $frontend = @($apps | Where-Object { (Get-ProjectAppKind $_) -eq 'Frontend' })
    if (@(Get-ProjectProcessRoots $backend).Count -gt 1 -or @(Get-ProjectProcessRoots $frontend).Count -gt 1) { throw 'Multiple project server instances already exist. Use STOP_PROJECT.bat before starting again.' }
    Assert-ProjectPortOwnership 8180 $backend
    Assert-ProjectPortOwnership 5173 $frontend
    . (Join-Path $PSScriptRoot 'Project-Gmail.ps1')
    Assert-ProjectGmailConfiguration
    . (Join-Path $PSScriptRoot 'Project-Gemini.ps1')
    Assert-ProjectGeminiConfiguration
    $State.Status='Starting'; Save-ProjectLauncherState $State
    Write-Host '[1/3] Checking/resuming existing owned MySQL and MongoDB...'
    Invoke-ProjectDatabaseHelper 'Start-NativeRuntime.ps1' @('-ExistingOnly')
    $backendWindow=$null; $frontendWindow=$null
    Write-Host '[2/3] Waiting for backend and authenticated database health (up to 120 seconds)...'
    if ($backend.Count) { Write-Host 'Backend already running for this checkout; reusing it.' }
    else { $backendWindow = Start-ProjectLogWindow 'BackendWindow' $State }
    Wait-ProjectReady 'Backend' $backendWindow 120
    Write-Host 'Backend ready on http://127.0.0.1:8180.' -ForegroundColor Green
    Write-Host '[3/3] Waiting for Vite and its backend proxy (up to 60 seconds)...'
    if ($frontend.Count) { Write-Host 'Frontend already running for this checkout; reusing it.' }
    else { $frontendWindow = Start-ProjectLogWindow 'FrontendWindow' $State }
    Wait-ProjectReady 'Frontend' $frontendWindow 60
    $apps = @(Get-ProjectAppProcesses)
    Assert-ProjectPortOwnership 8180 @($apps | Where-Object { (Get-ProjectAppKind $_) -eq 'Backend' })
    Assert-ProjectPortOwnership 5173 @($apps | Where-Object { (Get-ProjectAppKind $_) -eq 'Frontend' })
    $State.Apps = @($apps | ForEach-Object { New-ProjectProcessRecord $_ (Get-ProjectAppKind $_) })
    $State.Status='Running'; Save-ProjectLauncherState $State
    Write-Host "PROJECT STARTED: $script:FrontendUrl" -ForegroundColor Green
    Write-Host 'Backend, frontend proxy and both databases are ready. Double-click STOP_PROJECT.bat to shut down.'
    if (-not $NoBrowser) {
        try { Start-Process -FilePath $script:FrontendUrl -WindowStyle Normal | Out-Null }
        catch { Write-Warning "The project is ready, but Windows could not open its default browser. Open $script:FrontendUrl manually." }
    }
}

function Stop-ProjectRecordedProcess($Record, [switch]$Window) {
    $current = Get-CimInstance Win32_Process -Filter ('ProcessId=' + [int]$Record.ProcessId) -ErrorAction Stop
    if ($null -eq $current) { return }
    $verified = Test-ProjectRecordIdentity $current $Record
    if ($Window) { $verified = $verified -and (Test-ProjectWindowIdentity $current $Record) }
    else { $verified = $verified -and (Get-ProjectAppKind $current) -ceq $Record.Kind }
    if (-not $verified) { Write-Warning "Recorded PID $($Record.ProcessId) no longer matches this project's identity; left untouched."; return }
    # Hold the process handle and verify its creation time before terminating it,
    # protecting against stale/reused PIDs. Never kill by image name or /T.
    $process = Get-Process -Id ([int]$Record.ProcessId) -ErrorAction SilentlyContinue
    if ($null -eq $process) { return }
    try {
        [void]$process.Handle
        if ([Math]::Abs(($process.StartTime.ToUniversalTime() - ([datetime]$Record.StartedAt).ToUniversalTime()).TotalSeconds) -gt 1) { throw 'Process creation time changed; no termination was attempted.' }
        Write-Host ("Stopping verified project " + $Record.Kind + " (PID " + $Record.ProcessId + ')...')
        if (-not $process.HasExited) { $process.Kill() }
        if (-not $process.WaitForExit(15000)) { throw 'A verified project process has not exited; databases were kept running.' }
    } catch {
        $failure=$_
        # A shim can exit naturally while its child JVM is being stopped.
        try { if ($process.HasExited) { return } } catch { }
        throw $failure
    } finally { $process.Dispose() }
}

function Invoke-ProjectStop($State) {
    Write-Host '[1/2] Stopping only servers belonging to this exact checkout...'
    $apps = @(Get-ProjectAppProcesses)
    foreach ($role in @('Frontend','Backend')) {
        # Child JVMs of the Oracle Java launcher exit before their parent shims.
        foreach ($process in @($apps | Where-Object { (Get-ProjectAppKind $_) -eq $role } | Sort-Object CreationDate -Descending)) {
            Stop-ProjectRecordedProcess (New-ProjectProcessRecord $process $role)
        }
    }
    foreach ($window in @($State.Windows)) { Stop-ProjectRecordedProcess $window -Window }
    if (@(Get-ProjectAppProcesses).Count) { throw 'A project server is still running. Owned databases were not shut down; retry STOP_PROJECT.bat.' }
    $State.Apps=@(); $State.Windows=@(); $State.Status='StoppingDatabases'; Save-ProjectLauncherState $State
    Write-Host '[2/2] Shutting down owned databases through their authenticated native helper...'
    Invoke-ProjectDatabaseHelper 'Stop-NativeRuntime.ps1'
    $State.Status='Stopped'; Save-ProjectLauncherState $State
    Write-Host 'PROJECT STOPPED. Owned databases shut down safely; data, credentials, keys and unrelated processes were preserved.' -ForegroundColor Green
}

# Dot-sourcing exposes identity checks for the focused safety tests, with no action.
if ($MyInvocation.InvocationName -eq '.') { return }
if ($Action -in @('BackendWindow','FrontendWindow')) { Invoke-ProjectWindow; return }
$mutex=$null; $locked=$false
try {
    Assert-NativeWorkspacePath -ProjectRoot $script:ProjectRoot -Path $script:LauncherRoot
    if (-not (Test-Path -LiteralPath $script:LauncherRoot)) { [void](New-Item -ItemType Directory -Path $script:LauncherRoot) }
    $hasher=[Security.Cryptography.SHA256]::Create()
    try { $identity=([BitConverter]::ToString($hasher.ComputeHash([Text.Encoding]::UTF8.GetBytes($script:ProjectRoot.ToUpperInvariant())))).Replace('-','') }
    finally { $hasher.Dispose() }
    $mutex=[Threading.Mutex]::new($false, ('Local\DigitalZooProject_' + $identity))
    try { $locked=$mutex.WaitOne(0) } catch [Threading.AbandonedMutexException] { $locked=$true }
    if (-not $locked) { throw 'Another project start/stop operation is already in progress. Wait for that window to finish.' }
    $state=Read-ProjectLauncherState
    Set-Location -LiteralPath $script:ProjectRoot
    if ($Action -eq 'Start') { Invoke-ProjectStart $state } else { Invoke-ProjectStop $state }
    exit 0
} catch {
    Write-Host ('[ERROR] ' + $_.Exception.Message) -ForegroundColor Red
    Write-Host 'No unrelated process was intentionally stopped. Existing data/configuration were not reset. Use STOP_PROJECT.bat for any partial startup.'
    exit 1
} finally {
    if ($locked) { $mutex.ReleaseMutex() }
    if ($null -ne $mutex) { $mutex.Dispose() }
}
