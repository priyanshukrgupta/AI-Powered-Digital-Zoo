# Execute the actual BAT/helper copied into an isolated path with spaces.
# Default: Java/startup/prompts are stubs. NativeJdbc: real packaged check against
# session-local temporary tables in the existing test DB; bootstrap stays a stub.
[CmdletBinding()]
param([switch]$NativeJdbc)
$ErrorActionPreference='Stop'
$project=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$nativeNames=@('FIRST_ADMIN_REAL_JAR','SPRING_DATASOURCE_URL','SPRING_DATASOURCE_USERNAME','SPRING_DATASOURCE_PASSWORD','SPRING_DATASOURCE_HIKARI_CONNECTIONINITSQL','SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE','SPRING_DATASOURCE_HIKARI_MINIMUMIDLE')
$savedNative=@{};foreach($name in $nativeNames) { $savedNative[$name]=[Environment]::GetEnvironmentVariable($name,'Process') }
if ($NativeJdbc) {
    . (Join-Path $project 'scripts/Import-ProjectEnvironment.ps1');Import-ProjectEnvironment
    if ($env:TEST_MYSQL_DATABASE -ne 'digital_zoo_test' -or -not $env:TEST_MYSQL_MIGRATION_PASSWORD) { throw 'Only the existing isolated test database is allowed.' }
    $env:FIRST_ADMIN_REAL_JAR=Join-Path $project 'backend/target/digital-zoo-backend-0.1.0.jar'
    $env:SPRING_DATASOURCE_URL="jdbc:mysql://127.0.0.1:3307/digital_zoo_test?sslMode=PREFERRED&allowPublicKeyRetrieval=false&allowMultiQueries=true&connectTimeout=2000&socketTimeout=5000"
    $env:SPRING_DATASOURCE_USERNAME=$env:TEST_MYSQL_MIGRATION_USER
    $env:SPRING_DATASOURCE_PASSWORD=$env:TEST_MYSQL_MIGRATION_PASSWORD
    $env:SPRING_DATASOURCE_HIKARI_MAXIMUMPOOLSIZE='1';$env:SPRING_DATASOURCE_HIKARI_MINIMUMIDLE='0'
}
$fixture=Join-Path $project ('.runtime/dependencies/first admin preflight fixture ' + [Guid]::NewGuid().ToString('N'))
$helpers=Join-Path $fixture 'scripts'
[void](New-Item -ItemType Directory -Path $helpers -Force)
[void](New-Item -ItemType Directory -Path (Join-Path $fixture 'backend/target') -Force)
[IO.File]::WriteAllText((Join-Path $fixture 'backend/target/digital-zoo-backend-0.1.0.jar'),'stub only')
Copy-Item -LiteralPath (Join-Path $project 'INITIALIZE_FIRST_ADMIN.bat') -Destination $fixture
Copy-Item -LiteralPath (Join-Path $project 'scripts/Initialize-FirstAdmin.ps1') -Destination $helpers
$stub=@'
function Import-ProjectEnvironment { }
function global:Read-Host {
    param([string]$Prompt,[switch]$AsSecureString)
    if ($env:FIRST_ADMIN_CASE -ne 'NONE') { throw 'A blocked path attempted to prompt.' }
    [IO.File]::AppendAllText($env:FIRST_ADMIN_EVENTS,('prompt:' + $Prompt + "`n"))
    if ($Prompt -like '*password*') {
        if (-not $AsSecureString) { throw 'Password entry was not masked.' }
        return ConvertTo-SecureString 'Isolated-fixture-password-2026!' -AsPlainText -Force
    }
    if ($Prompt -like '*email*') { return 'first-admin@example.test' }
    return 'Isolated Fixture Admin'
}
function global:java {
    try {
    if ($args -contains 'org.springframework.boot.loader.launch.PropertiesLauncher') {
        if (-not (Test-Path -LiteralPath ($env:FIRST_ADMIN_EVENTS + '.ready'))) { throw 'Check ran before native readiness.' }
        if ($args -notcontains '--spring.profiles.active=dev,bootstrap-admin') { throw 'Check profile differs from bootstrap.' }
        if ((Get-Location).Path -ne (Join-Path (Split-Path $PSScriptRoot -Parent) 'backend')) { throw 'Check cwd differs from bootstrap.' }
        [IO.File]::AppendAllText($env:FIRST_ADMIN_EVENTS,"check`n")
        if ($env:FIRST_ADMIN_REAL_JAR) {
            $nativeArguments=@($args)
            $nativeArguments[[Array]::IndexOf($nativeArguments,'-cp') + 1]=$env:FIRST_ADMIN_REAL_JAR
            & java.exe @nativeArguments
            $global:LASTEXITCODE=$LASTEXITCODE
            return
        }
        switch ($env:FIRST_ADMIN_CASE) {
            'EXISTS' { $global:LASTEXITCODE=10; 'FIRST_ADMIN_CHECK:EXISTS' }
            'NONE' { $global:LASTEXITCODE=0; 'FIRST_ADMIN_CHECK:NONE' }
            'FAILED' { $global:LASTEXITCODE=20; 'FIRST_ADMIN_CHECK:FAILED' }
            'INVALID' { $global:LASTEXITCODE=0; 'wrong-marker' }
        }
    } else {
        if ($env:FIRST_ADMIN_CASE -ne 'NONE') { throw 'Blocked path attempted bootstrap.' }
        if ($env:ZOO_BOOTSTRAP_ADMIN_EMAIL -ne 'first-admin@example.test' -or $env:ZOO_BOOTSTRAP_ADMIN_NAME -ne 'Isolated Fixture Admin' -or $env:ZOO_BOOTSTRAP_ADMIN_PASSWORD -ne 'Isolated-fixture-password-2026!') { throw 'Existing prompt credentials were not passed to bootstrap.' }
        [IO.File]::AppendAllText($env:FIRST_ADMIN_EVENTS,"bootstrap`n")
        $global:LASTEXITCODE=0
    }
    } catch { [IO.File]::WriteAllText(($env:FIRST_ADMIN_EVENTS + '.error'),$_.Exception.Message);throw }
}
'@
[IO.File]::WriteAllText((Join-Path $helpers 'Import-ProjectEnvironment.ps1'),$stub,[Text.UTF8Encoding]::new($false))
[IO.File]::WriteAllText((Join-Path $helpers 'NativeRuntime.Common.ps1'),'function Test-NativePortOpen { param([int]$Port) return $false }')
[IO.File]::WriteAllText((Join-Path $helpers 'Start-NativeRuntime.ps1'),'param([switch]$ExistingOnly); if (-not $ExistingOnly) { throw "Unexpected initialization" }; [IO.File]::WriteAllText(($env:FIRST_ADMIN_EVENTS + ''.ready''),''ready'')')
$script:checks=0
function Assert-PreflightCheck([bool]$Condition,[string]$Name) { if (-not $Condition) { throw "FAILED: $Name" };$script:checks++ }
$savedCase=$env:FIRST_ADMIN_CASE;$savedEvents=$env:FIRST_ADMIN_EVENTS
try {
    $cases=if ($NativeJdbc) { @('EXISTS','NONE','FAILED') } else { @('EXISTS','NONE','FAILED','INVALID') }
    foreach ($case in $cases) {
        $env:FIRST_ADMIN_CASE=$case;$env:FIRST_ADMIN_EVENTS=Join-Path $fixture ($case + '.events')
        if ($NativeJdbc) {
            $sql="CREATE TEMPORARY TABLE roles(id VARCHAR(36),code VARCHAR(32)); INSERT INTO roles VALUES('admin-role','ADMIN'),('visitor-role','VISITOR'); "
            $sql+=if ($case -eq 'FAILED') { 'CREATE TEMPORARY TABLE user_roles(unrelated_column VARCHAR(36));' } else { 'CREATE TEMPORARY TABLE user_roles(user_id VARCHAR(36),role_id VARCHAR(36));' }
            if ($case -eq 'EXISTS') { $sql+=" INSERT INTO user_roles VALUES('fictional-admin','admin-role');" }
            $env:SPRING_DATASOURCE_HIKARI_CONNECTIONINITSQL=$sql
        }
        $ErrorActionPreference='Continue'
        $output=@(& (Join-Path $fixture 'INITIALIZE_FIRST_ADMIN.bat') --no-pause 2>&1)
        $exitCode=$LASTEXITCODE
        $ErrorActionPreference='Stop'
        $text=$output -join "`n"
        if (Test-Path -LiteralPath ($env:FIRST_ADMIN_EVENTS + '.error')) { throw ([IO.File]::ReadAllText($env:FIRST_ADMIN_EVENTS + '.error')) }
        if (-not (Test-Path -LiteralPath $env:FIRST_ADMIN_EVENTS)) { throw "Fixture did not reach the check: $text" }
        $events=[IO.File]::ReadAllLines($env:FIRST_ADMIN_EVENTS)
        Assert-PreflightCheck ($events[0] -eq 'check') "$case checks before prompting"
        Assert-PreflightCheck ($text -notmatch 'Isolated-fixture-password|first-admin@example.test|wrong-marker') "$case output hides input/diagnostics"
        if ($case -eq 'NONE') {
            Assert-PreflightCheck ($exitCode -eq 0) 'No Admin continues successfully'
            Assert-PreflightCheck (@($events|Where-Object { $_ -like 'prompt:*' }).Count -eq 3) 'No Admin prompts for all three fields'
            Assert-PreflightCheck ($events[-1] -eq 'bootstrap') 'Existing setup receives masked password'
            Assert-PreflightCheck ($text -match 'FIRST ADMIN SETUP COMPLETE') 'No Admin reports completed setup'
        } else {
            Assert-PreflightCheck ($events.Count -eq 1) "$case never prompts or bootstraps"
            Assert-PreflightCheck ($exitCode -eq $(if ($case -eq 'EXISTS') {10} else {1})) "$case returns distinct failure/blocked code"
            if ($case -eq 'EXISTS') {
                Assert-PreflightCheck ($text -match 'First Admin is already configured\. To add another Admin, sign in and go to Accounts & Staff') 'Existing Admin shows dashboard guidance'
                Assert-PreflightCheck ($text -notmatch 'FIRST ADMIN SETUP COMPLETE|FIRST ADMIN SETUP BLOCKED OR FAILED') 'Existing Admin is not announced as creation/failure'
            } else { Assert-PreflightCheck ($text -match 'First Admin database check failed') "$case reports clear check failure" }
        }
    }
    "PASS: $script:checks first-Admin preflight checks (NativeJdbc=$NativeJdbc); no existing accounts or permanent tables changed."
} finally {
    [Environment]::SetEnvironmentVariable('FIRST_ADMIN_CASE',$savedCase,'Process')
    [Environment]::SetEnvironmentVariable('FIRST_ADMIN_EVENTS',$savedEvents,'Process')
    foreach($name in $nativeNames) { [Environment]::SetEnvironmentVariable($name,$savedNative[$name],'Process') }
    $resolved=[IO.Path]::GetFullPath($fixture)
    $allowed=[IO.Path]::GetFullPath((Join-Path $project '.runtime/dependencies')) + '\'
    if (-not $resolved.StartsWith($allowed,[StringComparison]::OrdinalIgnoreCase)) { throw 'Refused fixture cleanup outside dependencies.' }
    Remove-Item -LiteralPath $resolved -Recurse -Force
}
