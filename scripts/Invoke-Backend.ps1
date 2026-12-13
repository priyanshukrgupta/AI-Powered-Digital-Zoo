[CmdletBinding()]
param([ValidateSet('Test', 'Verify', 'Build', 'Run', 'Dependencies')][string]$Task = 'Test', [ValidatePattern('^[0-9]{2,4}m$')][string]$MaxHeap = '384m')

$ErrorActionPreference = 'Stop'
$projectRoot = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$backend = Join-Path $projectRoot 'backend'
$wrapper = Join-Path $backend 'mvnw.cmd'
$repository = Join-Path $projectRoot '.runtime/m2'
$wrapperCache = Join-Path $projectRoot '.runtime/maven'
$savedMavenHome = $env:MAVEN_USER_HOME
$savedMavenOptions = $env:MAVEN_OPTS
$savedDebug = $env:DEBUG
try {
    . (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
    if (Test-Path -LiteralPath (Join-Path $projectRoot '.env')) { Import-ProjectEnvironment }
    if ($Task -in @('Run', 'Verify') -and -not $env:MYSQL_PASSWORD) {
        throw 'Configure the local environment before running database-dependent checks.'
    }
    $env:MAVEN_USER_HOME = $wrapperCache
    if (-not $env:MAVEN_OPTS) { $env:MAVEN_OPTS = '-Xmx256m -XX:MaxMetaspaceSize=192m' }
    # DEBUG belongs to many unrelated developer tools; avoid implicitly enabling Spring debug logs.
    [Environment]::SetEnvironmentVariable('DEBUG', $null, 'Process')
    # Verify reuses initialized test databases. Their migrations/validators are checked by ITs.
    Push-Location $backend
    try {
        $arguments = @('-B', "-Dmaven.repo.local=$repository")
        switch ($Task) {
            'Test' { $arguments += 'test' }
            'Verify' { $arguments += @('-Dspring.test.context.cache.maxSize=2', '-Pintegration', 'verify') }
            'Build' { $arguments += 'package' }
            'Dependencies' { $arguments += @('dependency:tree', ('-DoutputFile=' + (Join-Path $projectRoot 'docs/verification/backend-dependency-tree.txt'))) }
            'Run' {
                $jar = Join-Path $backend 'target/digital-zoo-backend-0.1.0.jar'
                if (-not (Test-Path -LiteralPath $jar)) {
                    & $wrapper @arguments package
                    if ($LASTEXITCODE -ne 0) { throw 'Backend packaging failed.' }
                }
                . (Join-Path $PSScriptRoot 'Project-Backend.ps1')
                $backendProcess = [Diagnostics.Process]::new()
                try {
                    $backendProcess.StartInfo = New-ProjectConfiguredBackendStartInfo -Executable (Get-Command java.exe -ErrorAction Stop).Source -Jar $jar -MaxHeap $MaxHeap
                    [void]$backendProcess.Start()
                    # The child has its own environment block; release this copy.
                    $backendProcess.StartInfo.EnvironmentVariables.Remove('SPRING_MAIL_PASSWORD')
                    $backendProcess.StartInfo.EnvironmentVariables.Remove('RAG_CHAT_KEY')
                    $backendProcess.WaitForExit()
                    if ($backendProcess.ExitCode -ne 0) { throw 'Backend exited with a failure. Review local server diagnostics without sharing secrets.' }
                } finally {
                    $backendProcess.StartInfo.EnvironmentVariables.Remove('SPRING_MAIL_PASSWORD')
                    $backendProcess.StartInfo.EnvironmentVariables.Remove('RAG_CHAT_KEY')
                    $backendProcess.Dispose()
                }
                return
            }
        }
        & $wrapper @arguments
        if ($LASTEXITCODE -ne 0) { throw "Backend $Task failed. Review the preceding build/test result." }
    } finally { Pop-Location }
} finally {
    [Environment]::SetEnvironmentVariable('MAVEN_USER_HOME', $savedMavenHome, 'Process')
    [Environment]::SetEnvironmentVariable('MAVEN_OPTS', $savedMavenOptions, 'Process')
    [Environment]::SetEnvironmentVariable('DEBUG', $savedDebug, 'Process')
}
