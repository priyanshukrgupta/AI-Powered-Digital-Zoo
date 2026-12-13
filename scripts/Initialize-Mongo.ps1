[CmdletBinding()]
param([switch]$TestDatabase, [switch]$ProbeValidation, [string]$MongoShell = '')

. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
$ctx = Get-NativeRuntimeContext
if (-not $MongoShell) { $MongoShell = (Get-Command mongosh.exe -ErrorAction Stop).Source }
$variables = @('MONGODB_URI', 'MONGODB_DATABASE', 'MONGODB_MIGRATION_URI', 'MONGODB_MIGRATIONS_DIR')
$saved = @{}
foreach ($key in $variables) { $saved[$key] = [Environment]::GetEnvironmentVariable($key, 'Process') }
try {
    Import-ProjectEnvironment
    if ($TestDatabase) {
        $env:MONGODB_DATABASE = $env:TEST_MONGODB_DATABASE
        $env:MONGODB_URI = $env:TEST_MONGODB_URI
        $env:MONGODB_MIGRATION_URI = $env:TEST_MONGODB_MIGRATION_URI
    }
    if (-not $env:MONGODB_DATABASE -or -not $env:MONGODB_MIGRATION_URI) { throw 'Mongo migration database and URI must be configured; no secret was printed.' }
    if ($env:MONGODB_MIGRATION_URI.Contains('replace_with_')) { throw 'Replace the Mongo credential placeholders before running migration.' }
    if ($ProbeValidation -and -not $TestDatabase) { throw 'Validation-rejection probes are restricted to the explicitly selected isolated test database.' }
    $env:MONGODB_MIGRATIONS_DIR = Join-Path $ctx.ProjectRoot 'database\mongodb\migrations'
    $runnerNames = @('migrate.js', 'verify.js')
    if ($ProbeValidation) { $runnerNames += 'probe-rejections.js' }
    foreach ($runner in $runnerNames) {
        $runnerPath = Join-Path $ctx.ProjectRoot ('database\mongodb\' + $runner)
        $result = Invoke-NativeQuiet -Executable $MongoShell -Arguments @('--nodb', '--norc', '--quiet', '--file', $runnerPath) -TimeoutSeconds 45
        if ($result.ExitCode -ne 0) { throw "Mongo $runner failed; no URI, credentials, or raw server diagnostics were printed." }
        if ($result.Output -match 'mongodb(\+srv)?://') { throw 'Mongo runner unexpectedly emitted a connection URI; output was suppressed.' }
        Write-Output $result.Output.Trim()
    }
} finally {
    foreach ($key in $variables) { [Environment]::SetEnvironmentVariable($key, $saved[$key], 'Process') }
}
