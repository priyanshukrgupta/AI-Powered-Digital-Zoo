[CmdletBinding()]
param(
    [string]$MySqlBin = 'C:\Program Files\MySQL\MySQL Server 8.4\bin',
    [string]$MongoShell = ''
)

. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')
$ctx = Get-NativeRuntimeContext
$state = Read-NativeState -Context $ctx
if ($null -eq $state) { Write-Output 'No native runtime state exists; no processes were changed.'; return }
$secrets = Read-NativeSecrets -Context $ctx
$mysqlOwned = Get-NativeOwnedProcess -Context $ctx -Record $state.MySql
$mongoOwned = Get-NativeOwnedProcess -Context $ctx -Record $state.Mongo
# Verify both recorded identities before issuing either shutdown request.
if ($null -ne $mysqlOwned) {
    if (-not $state.MySqlProvisioned) { throw 'MySQL bootstrap did not finish. Inspect protected logs and use the documented bootstrap recovery; no process was forcibly stopped.' }
    $clientFile = New-NativeMySqlClientFile -Context $ctx -User $secrets.MySqlAdminUser -Password $secrets.MySqlAdminPassword
    try {
        $result = Invoke-NativeQuiet -Executable (Join-Path $MySqlBin 'mysqladmin.exe') -Arguments @("--defaults-extra-file=$clientFile", '--protocol=TCP', 'shutdown') -TimeoutSeconds 30
        if ($result.ExitCode -ne 0) { throw 'The owned MySQL server did not accept graceful shutdown. No service or unrelated process was stopped.' }
        $process = Get-Process -Id ([int]$state.MySql.ProcessId) -ErrorAction SilentlyContinue
        if ($null -ne $process -and -not $process.WaitForExit(30000)) { throw 'The owned MySQL server is still shutting down; retry status later.' }
        $state.MySql = $null
        Save-NativeState -Context $ctx -State $state
        Write-Output 'Stopped owned native MySQL cleanly.'
    } finally { Remove-NativeTemporaryFile -Context $ctx -Path $clientFile }
} else { $state.MySql = $null }
if ($null -ne $mongoOwned) {
    if (-not $MongoShell) { $MongoShell = (Get-Command mongosh.exe -ErrorAction Stop).Source }
    $script = Get-NativeMongoAuthenticatedScript -Secrets $secrets -Body "d.runCommand({shutdown: 1});"
    # Mongo can close its socket before replying to shutdown. Process exit is the authoritative result.
    $null = Invoke-NativeMongoScript -Context $ctx -Shell $MongoShell -Script $script
    $process = Get-Process -Id ([int]$state.Mongo.ProcessId) -ErrorAction SilentlyContinue
    if ($null -ne $process -and -not $process.WaitForExit(30000)) { throw 'The owned MongoDB server did not stop cleanly; no process was forcibly stopped.' }
    $state.Mongo = $null
    Save-NativeState -Context $ctx -State $state
    Write-Output 'Stopped owned native MongoDB cleanly.'
} else { $state.Mongo = $null }
Save-NativeState -Context $ctx -State $state
Write-Output 'Native runtime data and protected credentials were preserved. Existing Windows services were not modified.'
