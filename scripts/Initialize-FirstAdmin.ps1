[CmdletBinding()]
param([switch]$ResumeNativeRuntime)
$ErrorActionPreference='Stop'
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
Import-ProjectEnvironment
$project=Split-Path $PSScriptRoot -Parent
$jar=Join-Path $project 'backend/target/digital-zoo-backend-0.1.0.jar'
if (-not (Test-Path -LiteralPath $jar)) { throw 'Build the backend first with Invoke-Backend.ps1 -Task Build.' }
if ($ResumeNativeRuntime) {
    . (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')
    & (Join-Path $PSScriptRoot 'Start-NativeRuntime.ps1') -ExistingOnly
}
# Use the packaged application's Spring datasource configuration from the same
# working directory/profiles as bootstrap, including any datasource overrides.
# The dedicated entry point imports only datasource support and runs a read-only
# transaction. It never starts application workers or runs migrations.
Push-Location (Join-Path $project 'backend')
try {
    try {
        $checkOutput=@(& java -Xmx128m '-XX:MaxMetaspaceSize=128m' '-Dloader.main=com.digitalzoo.auth.FirstAdminCheck' -cp $jar org.springframework.boot.loader.launch.PropertiesLauncher '--spring.profiles.active=dev,bootstrap-admin' --spring.main.web-application-type=none --logging.level.root=OFF --debug=false 2>&1)
        $checkExit=$LASTEXITCODE
    } catch { throw 'First Admin database check failed. No details were requested and no account was changed. Verify database connectivity and rebuild the backend if needed, then retry.' }
    if ($checkExit -eq 10 -and $checkOutput -contains 'FIRST_ADMIN_CHECK:EXISTS') {
        Write-Host ('First Admin is already configured. To add another Admin, sign in and go to Accounts & Staff ' + [char]0x2192 + ' Add Admin.')
        exit 10
    }
    if ($checkExit -ne 0 -or $checkOutput -notcontains 'FIRST_ADMIN_CHECK:NONE') {
        throw 'First Admin database check failed. No details were requested and no account was changed. Verify database connectivity and rebuild the backend if needed, then retry.'
    }
} finally { Pop-Location }
if ($ResumeNativeRuntime -and (Test-NativePortOpen -Port 8180)) { throw 'First Admin setup is blocked while the backend port is in use. Run STOP_PROJECT.bat first. Existing accounts were preserved.' }
$env:ZOO_BOOTSTRAP_ADMIN_EMAIL=Read-Host 'First administrator email'
$env:ZOO_BOOTSTRAP_ADMIN_NAME=Read-Host 'Administrator display name'
$secret=Read-Host 'Administrator password (12+ characters, at most 72 UTF-8 bytes)' -AsSecureString
$pointer=[Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
try {
    $env:ZOO_BOOTSTRAP_ADMIN_PASSWORD=[Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    Push-Location (Join-Path $project 'backend')
    try { & java -Xmx256m -XX:MaxMetaspaceSize=192m -jar $jar '--spring.profiles.active=dev,bootstrap-admin' --spring.main.web-application-type=none --app.auth.mail-worker-enabled=false --debug=false; if ($LASTEXITCODE -ne 0) { throw 'First administrator initialization failed. Existing accounts were preserved.' } }
    finally { Pop-Location }
} finally {
    [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer)
    foreach ($name in @('ZOO_BOOTSTRAP_ADMIN_EMAIL','ZOO_BOOTSTRAP_ADMIN_NAME','ZOO_BOOTSTRAP_ADMIN_PASSWORD')) { [Environment]::SetEnvironmentVariable($name,$null,'Process') }
}
