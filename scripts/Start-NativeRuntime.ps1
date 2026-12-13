[CmdletBinding()]
param(
    [switch]$WriteEnvironment,
    [switch]$ExistingOnly,
    [string]$MySqlBin = 'C:\Program Files\MySQL\MySQL Server 8.4\bin',
    [string]$MongoBin = '',
    [string]$MongoShell = ''
)

. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')
$ctx = Get-NativeRuntimeContext
if (-not $MongoBin) {
    $localMongo = Join-Path $ctx.ProjectRoot '.runtime\tools\mongodb-8.2.12\bin'
    if (Test-Path -LiteralPath (Join-Path $localMongo 'mongod.exe') -PathType Leaf) { $MongoBin = $localMongo }
    else { $MongoBin = 'C:\Program Files\MongoDB\Server\8.2\bin' }
}
if (-not $MongoShell) { $MongoShell = (Get-Command mongosh.exe -ErrorAction Stop).Source }
$mysqlServer = Join-Path $MySqlBin 'mysqld.exe'
$mysqlClient = Join-Path $MySqlBin 'mysql.exe'
$mysqlAdmin = Join-Path $MySqlBin 'mysqladmin.exe'
$mongoServer = Join-Path $MongoBin 'mongod.exe'
foreach ($executable in @($mysqlServer, $mysqlClient, $mysqlAdmin, $mongoServer, $MongoShell)) {
    if (-not (Test-Path -LiteralPath $executable -PathType Leaf)) { throw 'A required native database executable is missing; no service configuration was changed.' }
}
# One-click operation must never fall through into first-install provisioning or
# rewrite the generated environment/configuration. Reuse only completed state.
if ($ExistingOnly) {
    if ($WriteEnvironment) { throw 'ExistingOnly cannot write environment files.' }
    $state = Read-NativeState -Context $ctx
    if ($null -eq $state -or -not $state.MySqlProvisioned -or -not $state.MongoProvisioned) {
        throw 'The existing native runtime is not fully provisioned. No initialization was attempted.'
    }
    foreach ($path in @($ctx.SecretsPath, $ctx.MySqlConfig, $ctx.MongoConfig, (Join-Path $ctx.RuntimeRoot 'mysql-data/mysql'), (Join-Path $ctx.RuntimeRoot 'mongo-data/WiredTiger'))) {
        Assert-NativeWorkspacePath -ProjectRoot $ctx.ProjectRoot -Path $path
        if (-not (Test-Path -LiteralPath $path)) { throw 'An existing native runtime file/data directory is missing. Nothing was initialized or reset.' }
    }
    $secrets = Read-NativeSecrets -Context $ctx
    $mysqlOwned = Get-NativeOwnedProcess -Context $ctx -Record $state.MySql
    $mongoOwned = Get-NativeOwnedProcess -Context $ctx -Record $state.Mongo
    if ($null -eq $mysqlOwned -and (Test-NativePortOpen -Port 3307)) { throw 'Port 3307 belongs to an unverified process; it was left untouched.' }
    if ($null -eq $mongoOwned -and (Test-NativePortOpen -Port 27018)) { throw 'Port 27018 belongs to an unverified process; it was left untouched.' }
    if ($null -eq $mysqlOwned) {
        $server = Start-NativeHiddenProcess -Executable $mysqlServer -Arguments @("--defaults-file=$($ctx.MySqlConfig)") -OutputPrefix (Join-Path $ctx.RuntimeRoot 'mysql-server')
        $state.MySql = New-NativeProcessRecord -Process $server -Executable $mysqlServer -IdentityPath $ctx.MySqlConfig
        Save-NativeState -Context $ctx -State $state
        $clientFile = New-NativeMySqlClientFile -Context $ctx -User $secrets.MySqlAdminUser -Password $secrets.MySqlAdminPassword
        try {
            Wait-NativeClient -ServerProcess $server -Check {
                $probe = Invoke-NativeQuiet -Executable $mysqlClient -Arguments @("--defaults-extra-file=$clientFile", '--protocol=TCP', '--batch', '--skip-column-names', '--execute=SELECT 1')
                return $probe.ExitCode -eq 0
            }
        } finally { Remove-NativeTemporaryFile -Context $ctx -Path $clientFile }
    }
    if ($null -eq $mongoOwned) {
        $server = Start-NativeHiddenProcess -Executable $mongoServer -Arguments @('--config', $ctx.MongoConfig) -OutputPrefix (Join-Path $ctx.RuntimeRoot 'mongo-server')
        $state.Mongo = New-NativeProcessRecord -Process $server -Executable $mongoServer -IdentityPath $ctx.MongoConfig
        Save-NativeState -Context $ctx -State $state
        Wait-NativeClient -ServerProcess $server -Check { return Test-NativePortOpen -Port 27018 }
    }
    & (Join-Path $PSScriptRoot 'Get-NativeRuntimeStatus.ps1') -MongoShell $MongoShell -MySqlBin $MySqlBin
    Write-Output 'Existing owned native databases are ready. No provisioning, configuration, environment or key files were changed.'
    return
}
if (-not (Test-Path -LiteralPath (Join-Path $ctx.ProjectRoot '.gitignore'))) { throw 'Create the project .gitignore before native runtime initialization.' }
$ignore = Get-Content -LiteralPath (Join-Path $ctx.ProjectRoot '.gitignore') -Raw
if ($ignore -notmatch '(?m)^\.runtime/' -or $ignore -notmatch '(?m)^\.env\s*$') { throw 'The project must ignore .runtime/ and .env before generating local secrets.' }
if (-not (Test-Path -LiteralPath $ctx.RuntimeRoot)) { [void](New-Item -ItemType Directory -Path $ctx.RuntimeRoot -Force) }
Protect-NativePrivatePath -Path $ctx.RuntimeRoot
$mysqlData = Join-Path $ctx.RuntimeRoot 'mysql-data'
$mongoData = Join-Path $ctx.RuntimeRoot 'mongo-data'
foreach ($path in @($mysqlData, $mongoData)) {
    Assert-NativeWorkspacePath -ProjectRoot $ctx.ProjectRoot -Path $path
    if (-not (Test-Path -LiteralPath $path)) { [void](New-Item -ItemType Directory -Path $path) }
}
if (-not (Test-Path -LiteralPath $ctx.SecretsPath)) {
    if ((Get-ChildItem -LiteralPath $mysqlData -Force | Measure-Object).Count -gt 0 -or (Get-ChildItem -LiteralPath $mongoData -Force | Measure-Object).Count -gt 0) {
        throw 'Data exists without native secret state. Refusing to reset or guess credentials.'
    }
    $secrets = [pscustomobject]@{
        RootPassword = New-NativePassword
        MySqlAdminUser = 'digital_zoo_native_admin'
        MySqlAdminPassword = New-NativePassword
        MySqlAppPassword = New-NativePassword
        MySqlMigrationPassword = New-NativePassword
        MySqlTestAppPassword = New-NativePassword
        MySqlTestMigrationPassword = New-NativePassword
        MongoAdminUser = 'digital_zoo_native_admin'
        MongoAdminPassword = New-NativePassword
        MongoAppPassword = New-NativePassword
        MongoMigrationPassword = New-NativePassword
        MongoTestAppPassword = New-NativePassword
        MongoTestMigrationPassword = New-NativePassword
        SharedMemoryName = 'DigitalZooNative_' + [Guid]::NewGuid().ToString('N')
    }
    Write-NativePrivateFile -Path $ctx.SecretsPath -Content ($secrets | ConvertTo-Json)
} else { $secrets = Read-NativeSecrets -Context $ctx }

$state = Read-NativeState -Context $ctx
if ($null -eq $state) { $state = [pscustomobject]@{ SchemaVersion = 1; MySql = $null; Mongo = $null; MySqlProvisioned = $false; MongoProvisioned = $false } }
$mysqlOwned = Get-NativeOwnedProcess -Context $ctx -Record $state.MySql
$mongoOwned = Get-NativeOwnedProcess -Context $ctx -Record $state.Mongo
if ($null -eq $mysqlOwned -and (Test-NativePortOpen -Port 3307)) { throw 'Port 3307 is occupied by a process not owned by this runtime. No existing server was changed.' }
if ($null -eq $mongoOwned -and (Test-NativePortOpen -Port 27018)) { throw 'Port 27018 is occupied by a process not owned by this runtime. No existing server was changed.' }

# A previous attempt can fail after recording the no-TCP bootstrap process but
# before its authenticated shutdown. Recover that exact owned process using the
# retained root credential and private shared-memory name, not a new password.
if ($null -ne $mysqlOwned -and -not $state.MySqlProvisioned) {
    if ($mysqlOwned.CommandLine.IndexOf('--skip-networking', [StringComparison]::OrdinalIgnoreCase) -lt 0) {
        throw 'Unfinished MySQL provisioning does not identify the expected no-TCP bootstrap. Refusing an unsafe automatic recovery.'
    }
    Write-Output 'Recovering the recorded authenticated MySQL shared-memory bootstrap; database data and passwords are preserved...'
    $rootRecoveryFile = New-NativeMySqlClientFile -Context $ctx -User 'root' -Password $secrets.RootPassword
    try {
        $bootstrapProcess = Get-Process -Id ([int]$state.MySql.ProcessId) -ErrorAction Stop
        $memoryArguments = @("--defaults-extra-file=$rootRecoveryFile", '--host=localhost', '--protocol=MEMORY', "--shared-memory-base-name=$($secrets.SharedMemoryName)")
        Wait-NativeClient -ServerProcess $bootstrapProcess -Check {
            $result = Invoke-NativeQuiet -Executable $mysqlClient -Arguments ($memoryArguments + @('--batch', '--skip-column-names', '--execute=SELECT 1'))
            return $result.ExitCode -eq 0
        }
        $accountProbe = Invoke-NativeQuiet -Executable $mysqlClient -Arguments ($memoryArguments + @('--batch', '--skip-column-names', "--execute=SELECT COUNT(*) FROM mysql.user WHERE Host='127.0.0.1' AND User IN ('digital_zoo_native_admin','digital_zoo_app','digital_zoo_migrator','digital_zoo_test_app','digital_zoo_test_migrator')"))
        if ($accountProbe.ExitCode -ne 0 -or $accountProbe.Output.Trim() -ne '5') { throw 'Bootstrap account provisioning is incomplete; preserve the runtime and inspect its protected logs before repair.' }
        $grantProbe = Invoke-NativeQuiet -Executable $mysqlClient -Arguments ($memoryArguments + @('--batch', '--skip-column-names', "--execute=SELECT COUNT(*) FROM mysql.db WHERE Host='127.0.0.1' AND Db IN ('digital_zoo','digital_zoo_test') AND User IN ('digital_zoo_app','digital_zoo_migrator','digital_zoo_test_app','digital_zoo_test_migrator') AND Select_priv='Y' AND Insert_priv='Y' AND Update_priv='Y' AND Delete_priv='Y'"))
        if ($grantProbe.ExitCode -ne 0 -or $grantProbe.Output.Trim() -ne '4') { throw 'Bootstrap account grants are incomplete; no data or passwords were reset.' }
        $shutdown = Invoke-NativeQuiet -Executable $mysqlAdmin -Arguments ($memoryArguments + @('shutdown')) -TimeoutSeconds 30
        if ($shutdown.ExitCode -ne 0 -or -not $bootstrapProcess.WaitForExit(30000)) { throw 'The recorded bootstrap did not shut down cleanly; no process was forcibly stopped.' }
        $state.MySql = $null
        $state.MySqlProvisioned = $true
        Save-NativeState -Context $ctx -State $state
        $mysqlOwned = $null
        Write-Output 'Recovered and stopped MySQL bootstrap cleanly; authenticated loopback startup will continue.'
    } finally { Remove-NativeTemporaryFile -Context $ctx -Path $rootRecoveryFile }
}

$slash = { param($value) $value.Replace('\', '/') }
$mysqlConfig = @"
[mysqld]
basedir="$(& $slash $MySqlBin | ForEach-Object { [IO.Path]::GetDirectoryName($_).Replace('\','/') })"
datadir="$(& $slash $mysqlData)"
port=3307
bind-address=127.0.0.1
mysqlx=OFF
skip-name-resolve=ON
character-set-server=utf8mb4
collation-server=utf8mb4_0900_ai_ci
innodb-buffer-pool-size=128M
max-connections=40
local-infile=OFF
secure-file-priv=NULL
log-error="$(& $slash (Join-Path $ctx.RuntimeRoot 'mysql-error.log'))"
pid-file="$(& $slash (Join-Path $ctx.RuntimeRoot 'mysqld.pid'))"
"@
Write-NativePrivateFile -Path $ctx.MySqlConfig -Content $mysqlConfig
$mongoConfig = @"
storage:
  dbPath: '$(& $slash $mongoData)'
  wiredTiger:
    engineConfig:
      cacheSizeGB: 0.25
systemLog:
  destination: file
  path: '$(& $slash (Join-Path $ctx.RuntimeRoot 'mongod.log'))'
  logAppend: true
net:
  bindIp: 127.0.0.1
  port: 27018
  compression:
    compressors: snappy,zstd
security:
  authorization: enabled
"@
Write-NativePrivateFile -Path $ctx.MongoConfig -Content $mongoConfig

if ($null -eq $mysqlOwned) {
    if (-not $state.MySqlProvisioned) {
        if (-not (Test-Path -LiteralPath (Join-Path $mysqlData 'mysql'))) {
            if ((Get-ChildItem -LiteralPath $mysqlData -Force | Measure-Object).Count -gt 0) { throw 'The MySQL data directory is partially initialized; inspect it without deleting/resetting data.' }
            Write-Output 'Initializing isolated MySQL data (existing MYSQL84 service is unchanged)...'
            $init = Invoke-NativeQuiet -Executable $mysqlServer -Arguments @("--defaults-file=$($ctx.MySqlConfig)", '--initialize-insecure') -TimeoutSeconds 60
            if ($init.ExitCode -ne 0) { throw 'MySQL initialization failed. Inspect protected .runtime/native/mysql-error.log locally.' }
        }
        $initPath = Join-Path $ctx.RuntimeRoot 'mysql-bootstrap.sql'
        $sql = @"
ALTER USER 'root'@'localhost' IDENTIFIED BY '$($secrets.RootPassword)';
CREATE USER IF NOT EXISTS '$($secrets.MySqlAdminUser)'@'127.0.0.1' IDENTIFIED BY '$($secrets.MySqlAdminPassword)';
GRANT ALL PRIVILEGES ON *.* TO '$($secrets.MySqlAdminUser)'@'127.0.0.1' WITH GRANT OPTION;
CREATE DATABASE IF NOT EXISTS digital_zoo CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE DATABASE IF NOT EXISTS digital_zoo_test CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE USER IF NOT EXISTS 'digital_zoo_app'@'127.0.0.1' IDENTIFIED BY '$($secrets.MySqlAppPassword)';
CREATE USER IF NOT EXISTS 'digital_zoo_migrator'@'127.0.0.1' IDENTIFIED BY '$($secrets.MySqlMigrationPassword)';
CREATE USER IF NOT EXISTS 'digital_zoo_test_app'@'127.0.0.1' IDENTIFIED BY '$($secrets.MySqlTestAppPassword)';
CREATE USER IF NOT EXISTS 'digital_zoo_test_migrator'@'127.0.0.1' IDENTIFIED BY '$($secrets.MySqlTestMigrationPassword)';
GRANT SELECT, INSERT, UPDATE, DELETE ON digital_zoo.* TO 'digital_zoo_app'@'127.0.0.1';
GRANT ALL PRIVILEGES ON digital_zoo.* TO 'digital_zoo_migrator'@'127.0.0.1';
GRANT SELECT, INSERT, UPDATE, DELETE ON digital_zoo_test.* TO 'digital_zoo_test_app'@'127.0.0.1';
GRANT ALL PRIVILEGES ON digital_zoo_test.* TO 'digital_zoo_test_migrator'@'127.0.0.1';
"@
        Write-NativePrivateFile -Path $initPath -Content $sql
        $rootClientFile = New-NativeMySqlClientFile -Context $ctx -User 'root' -Password $secrets.RootPassword
        try {
            $bootstrap = Start-NativeHiddenProcess -Executable $mysqlServer -Arguments @("--defaults-file=$($ctx.MySqlConfig)", '--skip-networking', '--shared-memory', "--shared-memory-base-name=$($secrets.SharedMemoryName)", "--init-file=$initPath") -OutputPrefix (Join-Path $ctx.RuntimeRoot 'mysql-bootstrap')
            $state.MySql = New-NativeProcessRecord -Process $bootstrap -Executable $mysqlServer -IdentityPath $ctx.MySqlConfig
            Save-NativeState -Context $ctx -State $state
            Wait-NativeClient -ServerProcess $bootstrap -Check {
                $result = Invoke-NativeQuiet -Executable $mysqlClient -Arguments @("--defaults-extra-file=$rootClientFile", '--host=localhost', '--protocol=MEMORY', "--shared-memory-base-name=$($secrets.SharedMemoryName)", '--batch', '--skip-column-names', '--execute=SELECT 1')
                return $result.ExitCode -eq 0
            }
            $shutdown = Invoke-NativeQuiet -Executable $mysqlAdmin -Arguments @("--defaults-extra-file=$rootClientFile", '--host=localhost', '--protocol=MEMORY', "--shared-memory-base-name=$($secrets.SharedMemoryName)", 'shutdown')
            if ($shutdown.ExitCode -ne 0 -or -not $bootstrap.WaitForExit(30000)) { throw 'The bootstrap MySQL process did not shut down cleanly; inspect the protected runtime before retrying.' }
            $state.MySql = $null
            $state.MySqlProvisioned = $true
            Save-NativeState -Context $ctx -State $state
        } finally {
            Remove-NativeTemporaryFile -Context $ctx -Path $rootClientFile
            Remove-NativeTemporaryFile -Context $ctx -Path $initPath
        }
    }
    $mysqlProcess = Start-NativeHiddenProcess -Executable $mysqlServer -Arguments @("--defaults-file=$($ctx.MySqlConfig)") -OutputPrefix (Join-Path $ctx.RuntimeRoot 'mysql-server')
    $state.MySql = New-NativeProcessRecord -Process $mysqlProcess -Executable $mysqlServer -IdentityPath $ctx.MySqlConfig
    Save-NativeState -Context $ctx -State $state
    $adminFile = New-NativeMySqlClientFile -Context $ctx -User $secrets.MySqlAdminUser -Password $secrets.MySqlAdminPassword
    try {
        Wait-NativeClient -ServerProcess $mysqlProcess -Check {
            $result = Invoke-NativeQuiet -Executable $mysqlClient -Arguments @("--defaults-extra-file=$adminFile", '--protocol=TCP', '--batch', '--skip-column-names', '--execute=SELECT 1')
            return $result.ExitCode -eq 0
        }
    } finally { Remove-NativeTemporaryFile -Context $ctx -Path $adminFile }
}

if ($null -eq $mongoOwned) {
    $mongoProcess = Start-NativeHiddenProcess -Executable $mongoServer -Arguments @('--config', $ctx.MongoConfig) -OutputPrefix (Join-Path $ctx.RuntimeRoot 'mongo-server')
    $state.Mongo = New-NativeProcessRecord -Process $mongoProcess -Executable $mongoServer -IdentityPath $ctx.MongoConfig
    Save-NativeState -Context $ctx -State $state
    Wait-NativeClient -ServerProcess $mongoProcess -Check { return Test-NativePortOpen -Port 27018 }
}

if (-not $state.MongoProvisioned) {
    $adminUser = $secrets.MongoAdminUser | ConvertTo-Json -Compress
    $adminPassword = $secrets.MongoAdminPassword | ConvertTo-Json -Compress
    $bootstrapJs = @"
try {
  const c = new Mongo('mongodb://127.0.0.1:27018/?serverSelectionTimeoutMS=3000');
  const admin = c.getDB('admin');
  try { admin.auth($adminUser, $adminPassword); } catch (_) { }
  let authorized = false;
  try { authorized = admin.runCommand({connectionStatus: 1}).authInfo.authenticatedUsers.length > 0; } catch (_) { }
  if (!authorized) { admin.createUser({user: $adminUser, pwd: $adminPassword, roles: [{role: 'root', db: 'admin'}]}); if (!admin.auth($adminUser, $adminPassword)) quit(2); }
  const users = [
    {db: 'digital_zoo_content', user: 'digital_zoo_app', pwd: '$($secrets.MongoAppPassword)', role: 'readWrite'},
    {db: 'digital_zoo_content', user: 'digital_zoo_migrator', pwd: '$($secrets.MongoMigrationPassword)', role: 'dbOwner'},
    {db: 'digital_zoo_content_test', user: 'digital_zoo_test_app', pwd: '$($secrets.MongoTestAppPassword)', role: 'readWrite'},
    {db: 'digital_zoo_content_test', user: 'digital_zoo_test_migrator', pwd: '$($secrets.MongoTestMigrationPassword)', role: 'dbOwner'}
  ];
  for (const u of users) { const d = c.getDB(u.db); if (!d.getUser(u.user)) d.createUser({user: u.user, pwd: u.pwd, roles: [{role: u.role, db: u.db}]}); }
  print('NATIVE_MONGO_USERS_READY');
} catch (_) { print('NATIVE_MONGO_BOOTSTRAP_FAILED'); quit(2); }
"@
    $mongoResult = Invoke-NativeMongoScript -Context $ctx -Shell $MongoShell -Script $bootstrapJs
    if ($mongoResult.ExitCode -ne 0) { throw 'Mongo authenticated user provisioning failed; no credentials were printed. Inspect the protected runtime locally.' }
    $state.MongoProvisioned = $true
    Save-NativeState -Context $ctx -State $state
}

$environment = @"
# Generated local-only native runtime credentials. Never commit this file.
SPRING_PROFILES_ACTIVE=dev
SERVER_ADDRESS=127.0.0.1
SERVER_PORT=8180
MYSQL_HOST=127.0.0.1
MYSQL_PORT=3307
MYSQL_DATABASE=digital_zoo
MYSQL_USER=digital_zoo_app
MYSQL_PASSWORD=$($secrets.MySqlAppPassword)
MYSQL_MIGRATION_USER=digital_zoo_migrator
MYSQL_MIGRATION_PASSWORD=$($secrets.MySqlMigrationPassword)
MONGODB_DATABASE=digital_zoo_content
MONGODB_APP_PASSWORD=$($secrets.MongoAppPassword)
MONGODB_MIGRATION_PASSWORD=$($secrets.MongoMigrationPassword)
MONGODB_URI=mongodb://digital_zoo_app:$($secrets.MongoAppPassword)@127.0.0.1:27018/digital_zoo_content?authSource=digital_zoo_content
MONGODB_MIGRATION_URI=mongodb://digital_zoo_migrator:$($secrets.MongoMigrationPassword)@127.0.0.1:27018/digital_zoo_content?authSource=digital_zoo_content
CORS_ALLOWED_ORIGINS=http://localhost:5173,http://127.0.0.1:5173
BACKEND_PROXY_TARGET=http://127.0.0.1:8180
VITE_API_BASE_URL=
TEST_MYSQL_HOST=127.0.0.1
TEST_MYSQL_PORT=3307
TEST_MYSQL_DATABASE=digital_zoo_test
TEST_MYSQL_USER=digital_zoo_test_app
TEST_MYSQL_PASSWORD=$($secrets.MySqlTestAppPassword)
TEST_MYSQL_MIGRATION_USER=digital_zoo_test_migrator
TEST_MYSQL_MIGRATION_PASSWORD=$($secrets.MySqlTestMigrationPassword)
TEST_MONGODB_DATABASE=digital_zoo_content_test
TEST_MONGODB_APP_PASSWORD=$($secrets.MongoTestAppPassword)
TEST_MONGODB_MIGRATION_PASSWORD=$($secrets.MongoTestMigrationPassword)
TEST_MONGODB_URI=mongodb://digital_zoo_test_app:$($secrets.MongoTestAppPassword)@127.0.0.1:27018/digital_zoo_content_test?authSource=digital_zoo_content_test
TEST_MONGODB_MIGRATION_URI=mongodb://digital_zoo_test_migrator:$($secrets.MongoTestMigrationPassword)@127.0.0.1:27018/digital_zoo_content_test?authSource=digital_zoo_content_test
MYSQL_ROOT_PASSWORD=$($secrets.RootPassword)
MONGO_INITDB_ROOT_USERNAME=$($secrets.MongoAdminUser)
MONGO_INITDB_ROOT_PASSWORD=$($secrets.MongoAdminPassword)
"@
Write-NativePrivateFile -Path (Join-Path $ctx.RuntimeRoot '.env.native') -Content $environment
if ($WriteEnvironment) {
    $environmentPath = Join-Path $ctx.ProjectRoot '.env'
    if (Test-Path -LiteralPath $environmentPath) {
        Write-Output 'Existing root .env preserved. Native values are in protected .runtime/native/.env.native.'
    } else {
        Write-NativePrivateFile -Path $environmentPath -Content $environment
        Write-Output 'Created ignored root .env with local development and isolated test accounts.'
    }
}
Write-Output 'Native MySQL and MongoDB are running on loopback ports 3307 and 27018. Existing Windows database services were not modified.'
& (Join-Path $PSScriptRoot 'Get-NativeRuntimeStatus.ps1') -MongoShell $MongoShell -MySqlBin $MySqlBin
