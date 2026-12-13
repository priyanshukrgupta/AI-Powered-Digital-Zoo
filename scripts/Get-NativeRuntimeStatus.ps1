[CmdletBinding()]
param(
    [string]$MySqlBin = 'C:\Program Files\MySQL\MySQL Server 8.4\bin',
    [string]$MongoShell = ''
)

. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')
$ctx = Get-NativeRuntimeContext
$secrets = Read-NativeSecrets -Context $ctx
$state = Read-NativeState -Context $ctx
if ($null -eq $state) { throw 'No owned native runtime has been initialized.' }
if ($null -eq (Get-NativeOwnedProcess -Context $ctx -Record $state.MySql)) { throw 'The owned native MySQL process is not running.' }
if ($null -eq (Get-NativeOwnedProcess -Context $ctx -Record $state.Mongo)) { throw 'The owned native MongoDB process is not running.' }
if (-not $MongoShell) { $MongoShell = (Get-Command mongosh.exe -ErrorAction Stop).Source }
$mysqlClient = Join-Path $MySqlBin 'mysql.exe'
$checks = @(
    @{ Database = 'digital_zoo'; User = 'digital_zoo_app'; Password = $secrets.MySqlAppPassword; Kind = 'application' },
    @{ Database = 'digital_zoo'; User = 'digital_zoo_migrator'; Password = $secrets.MySqlMigrationPassword; Kind = 'migration' },
    @{ Database = 'digital_zoo_test'; User = 'digital_zoo_test_app'; Password = $secrets.MySqlTestAppPassword; Kind = 'test application' },
    @{ Database = 'digital_zoo_test'; User = 'digital_zoo_test_migrator'; Password = $secrets.MySqlTestMigrationPassword; Kind = 'test migration' }
)
foreach ($check in $checks) {
    $clientFile = New-NativeMySqlClientFile -Context $ctx -User $check.User -Password $check.Password
    try {
        $result = Invoke-NativeQuiet -Executable $mysqlClient -Arguments @("--defaults-extra-file=$clientFile", '--protocol=TCP', "--database=$($check.Database)", '--batch', '--skip-column-names', '--execute=SELECT VERSION()')
        if ($result.ExitCode -ne 0) { throw "MySQL $($check.Kind) authentication/database check failed. No credentials were printed." }
        $version = $result.Output.Trim()
        if ($version -notmatch '^8\.4\.[0-9]+') { throw 'The owned MySQL server is not the required 8.4 line.' }
        Write-Output "MySQL $($check.Database) $($check.Kind): authenticated, server $version"
    } finally { Remove-NativeTemporaryFile -Context $ctx -Path $clientFile }
}
$mongoChecks = @(
    @{ Database = 'digital_zoo_content'; User = 'digital_zoo_app'; Password = $secrets.MongoAppPassword; Kind = 'application' },
    @{ Database = 'digital_zoo_content'; User = 'digital_zoo_migrator'; Password = $secrets.MongoMigrationPassword; Kind = 'migration' },
    @{ Database = 'digital_zoo_content_test'; User = 'digital_zoo_test_app'; Password = $secrets.MongoTestAppPassword; Kind = 'test application' },
    @{ Database = 'digital_zoo_content_test'; User = 'digital_zoo_test_migrator'; Password = $secrets.MongoTestMigrationPassword; Kind = 'test migration' }
)
foreach ($check in $mongoChecks) {
    $body = "const a = d.runCommand({connectionStatus: 1}); if (!a.authInfo.authenticatedUsers.length) quit(2); print(d.runCommand({buildInfo: 1}).version);"
    $script = Get-NativeMongoAuthenticatedScript -Secrets $secrets -Database $check.Database -User $check.User -Password $check.Password -Body $body
    $result = Invoke-NativeMongoScript -Context $ctx -Shell $MongoShell -Script $script
    if ($result.ExitCode -ne 0) { throw "MongoDB $($check.Kind) authentication/database check failed. No credentials were printed." }
    $version = $result.Output.Trim()
    if ($version -notmatch '^8\.[0-9]+\.[0-9]+$') { throw 'Unexpected MongoDB version response; inspect the protected runtime locally.' }
    Write-Output "MongoDB $($check.Database) $($check.Kind): authenticated, server $version"
}
Write-Output 'Native database authentication checks passed. No application migrations or business workflows are implied by this check.'
