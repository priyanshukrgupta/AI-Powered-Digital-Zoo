# Focused native Windows startup checks. Dummy credentials, no Java backend,
# network/SMTP calls, databases, user/machine environment writes or real setup.
$ErrorActionPreference = 'Stop'
. (Join-Path (Split-Path $PSScriptRoot -Parent) 'Project-Gmail.ps1')
$script:Checks = 0
function Assert-GmailCheck([bool]$Condition, [string]$Name) {
    if (-not $Condition) { throw "FAILED: $Name" }
    $script:Checks++
}
function Get-GmailEnvironmentFingerprint([string]$Scope) {
    $values = [Environment]::GetEnvironmentVariables($Scope)
    $data = ($values.Keys | Sort-Object | ForEach-Object { [string]$_ + '=' + [string]$values[$_] }) -join "`n"
    $hash = [Security.Cryptography.SHA256]::Create()
    try { [Convert]::ToBase64String($hash.ComputeHash([Text.Encoding]::UTF8.GetBytes($data))) }
    finally { $hash.Dispose() }
}

$nativeSecurityModule = Join-Path $PSHOME 'Modules/Microsoft.PowerShell.Security/Microsoft.PowerShell.Security.psd1'
Assert-GmailCheck ((Get-Command ConvertTo-SecureString -ErrorAction Stop).Module.Path -ieq $nativeSecurityModule) 'SecureString uses the current shell module despite inherited editor paths'

$project = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$fixture = Join-Path $project ('.runtime/gmail-tests-' + [Guid]::NewGuid().ToString('N'))
Assert-NativeWorkspacePath -ProjectRoot $project -Path $fixture
$baseline = @{}
foreach ($scope in @('Process', 'User', 'Machine')) { $baseline[$scope] = Get-GmailEnvironmentFingerprint $scope }
$secret = ConvertTo-SecureString 'abcd efgh ijkl mnop' -AsPlainText -Force
$secondSecret = ConvertTo-SecureString 'ponmlkjihgfedcba' -AsPlainText -Force
try {
    [void](New-Item -ItemType Directory -Path (Join-Path $fixture 'backend/target') -Force)
    [void](New-Item -ItemType Directory -Path (Join-Path $fixture 'scripts') -Force)
    [void](New-Item -ItemType Directory -Path (Join-Path $fixture '.runtime/project-launcher') -Force)
    $path = Get-ProjectGmailPath $fixture
    Assert-GmailCheck ($null -eq (Read-ProjectGmailConfiguration $fixture)) 'No setup preserves fallback'
    $info = New-ProjectBackendStartInfo -Executable 'java.exe' -Jar (Join-Path $fixture 'backend/target/digital-zoo-backend-0.1.0.jar') -ProjectRoot $fixture
    foreach ($name in @('AUTH_MAIL_MODE', 'SPRING_MAIL_HOST', 'SPRING_MAIL_PORT', 'SPRING_MAIL_USERNAME', 'SPRING_MAIL_PASSWORD', 'AUTH_MAIL_FROM')) {
        Assert-GmailCheck ($info.EnvironmentVariables[$name] -ceq [Environment]::GetEnvironmentVariable($name, 'Process')) 'Missing setup preserves inherited mail settings'
    }
    Save-ProjectGmailConfiguration -Sender 'fixture@gmail.com' -AppPassword $secret -ProjectRoot $fixture
    $saved = [IO.File]::ReadAllText($path)
    $settings = $saved | ConvertFrom-Json
    Assert-GmailCheck ($settings.Protection -ceq 'DPAPI-CurrentUser' -and $saved -notmatch 'abcdefghijklmnop|abcd efgh ijkl mnop') 'Saved App Password is encrypted'
    # Independently decrypt keyless PowerShell output using explicit CurrentUser.
    Add-Type -AssemblyName System.Security
    $blob = New-Object byte[] ($settings.AppPassword.Length / 2)
    for ($index = 0; $index -lt $blob.Length; $index++) { $blob[$index] = [Convert]::ToByte($settings.AppPassword.Substring($index * 2, 2), 16) }
    $clear = [Security.Cryptography.ProtectedData]::Unprotect($blob, $null, [Security.Cryptography.DataProtectionScope]::CurrentUser)
    try { Assert-GmailCheck ([Text.Encoding]::Unicode.GetString($clear) -ceq 'abcdefghijklmnop') 'Explicit DPAPI CurrentUser round trip normalizes display spaces' }
    finally { [Array]::Clear($clear, 0, $clear.Length) }
    Save-ProjectGmailConfiguration -Sender 'replacement@gmail.com' -AppPassword $secondSecret -ProjectRoot $fixture
    $loaded = Read-ProjectGmailConfiguration $fixture
    try { Assert-GmailCheck ($loaded.Sender -ceq 'replacement@gmail.com') 'Rerun replaces saved settings' }
    finally { $loaded.AppPassword.Dispose() }
    Save-ProjectGmailConfiguration -Sender 'fixture@gmail.com' -AppPassword $secret -ProjectRoot $fixture
    $valid = [IO.File]::ReadAllText($path)
    try { Save-ProjectGmailConfiguration -Sender 'Display Name <fixture@gmail.com>' -AppPassword $secondSecret -ProjectRoot $fixture; throw 'Expected sender refusal.' }
    catch { Assert-GmailCheck ($_.Exception.Message -like '*sending Gmail email address*') 'Setup refuses sender display names' }
    Assert-GmailCheck ([IO.File]::ReadAllText($path) -ceq $valid) 'Rejected setup preserves saved configuration'
    $info = New-ProjectBackendStartInfo -Executable 'java.exe' -Jar (Join-Path $fixture 'backend/target/digital-zoo-backend-0.1.0.jar') -ProjectRoot $fixture
    Assert-GmailCheck ($info.EnvironmentVariables['SPRING_MAIL_PASSWORD'] -ceq 'abcdefghijklmnop') 'Backend child receives normalized secret'
    Assert-GmailCheck ($info.EnvironmentVariables['AUTH_MAIL_MODE'] -ceq 'smtp' -and $info.EnvironmentVariables['SPRING_MAIL_HOST'] -ceq 'smtp.gmail.com' -and $info.EnvironmentVariables['SPRING_MAIL_PORT'] -ceq '587') 'Existing Spring Gmail SMTP variables supplied'
    Assert-GmailCheck ($info.Arguments -notmatch 'abcdefghijklmnop|fixture@gmail.com|SPRING_MAIL') 'Credentials absent from command line'
    Assert-GmailCheck ($info.Arguments -like '*-Xmx384m*-XX:MaxMetaspaceSize=192m*--debug=false') 'Memory and debug flags preserved'
    $tampered = $valid | ConvertFrom-Json
    $lastByte = $tampered.AppPassword.Length - 2
    $tampered.AppPassword = $tampered.AppPassword.Substring(0, $lastByte) + ('{0:x2}' -f ([Convert]::ToByte($tampered.AppPassword.Substring($lastByte, 2), 16) -bxor 1))
    foreach ($bad in @('{broken-json', '{"Version":99}', '{"Version":1,"Protection":"DPAPI-CurrentUser","Sender":"fixture@gmail.com","AppPassword":"dummy-secret-must-never-appear"}', ($tampered | ConvertTo-Json))) {
        [IO.File]::WriteAllText($path, $bad)
        try { $null = New-ProjectBackendStartInfo -Executable 'java.exe' -Jar 'fixture.jar' -ProjectRoot $fixture; throw 'Expected unreadable settings refusal.' }
        catch {
            Assert-GmailCheck ($_.Exception.Message -like '*Rerun:*Setup-ProjectGmail.ps1*' -and $_.Exception.Message -notmatch 'dummy-secret-must-never-appear|fixture@gmail.com|broken-json') 'Unreadable settings give safe rerun guidance'
        }
    }
    [IO.File]::WriteAllText($path, $valid)

    # Run the actual BackendWindow -> Invoke-Backend -Task Run integration in an
    # isolated project copy. A tiny console probe replaces Java, never sends mail,
    # and validates the actual child environment/arguments without printing them.
    foreach ($name in @('NativeRuntime.Common.ps1', 'Import-ProjectEnvironment.ps1', 'Project-Gmail.ps1', 'Setup-ProjectGmail.ps1', 'Project-Gemini.ps1', 'Project-Backend.ps1', 'Invoke-Backend.ps1', 'Project-Lifecycle.ps1')) {
        Copy-Item -LiteralPath (Join-Path $project ('scripts/' + $name)) -Destination (Join-Path $fixture ('scripts/' + $name))
    }
    [IO.File]::WriteAllText((Join-Path $fixture '.env'), "MYSQL_PASSWORD=unused-dummy`n")
    [IO.File]::WriteAllText((Join-Path $fixture 'backend/target/digital-zoo-backend-0.1.0.jar'), '')
    $probeSource = @'
using System;
public static class GmailBackendProbe {
    public static int Main(string[] args) {
        bool valid = args.Length == 5 && args[0] == "-Xmx384m" && args[1] == "-XX:MaxMetaspaceSize=192m" && args[2] == "-jar" && args[4] == "--debug=false"
            && Environment.GetEnvironmentVariable("SPRING_MAIL_HOST") == "smtp.gmail.com"
            && Environment.GetEnvironmentVariable("SPRING_MAIL_PORT") == "587"
            && Environment.GetEnvironmentVariable("SPRING_MAIL_USERNAME") == "fixture@gmail.com"
            && Environment.GetEnvironmentVariable("AUTH_MAIL_FROM") == "fixture@gmail.com"
            && Environment.GetEnvironmentVariable("AUTH_MAIL_MODE") == "smtp"
            && Environment.GetEnvironmentVariable("SPRING_MAIL_PASSWORD") == "abcdefghijklmnop";
        Console.WriteLine(valid ? "PASS: backend child environment and arguments (dummy probe; no email)." : "FAIL: backend child probe.");
        return valid ? 0 : 1;
    }
}
'@
    Add-Type -TypeDefinition $probeSource -OutputAssembly (Join-Path $fixture 'java.exe') -OutputType ConsoleApplication
    $run = [Guid]::NewGuid().ToString('D')
    $powershell = Join-Path $PSHOME 'powershell.exe'
    $probeScript = Join-Path $fixture 'probe.ps1'
    $probeText = @'
$ErrorActionPreference = 'Stop'
$env:PATH = $PSScriptRoot + ';' + $env:PATH
$mailBefore = @{}
foreach ($key in @('AUTH_MAIL_MODE', 'AUTH_MAIL_FROM', 'SPRING_MAIL_HOST', 'SPRING_MAIL_PORT', 'SPRING_MAIL_USERNAME', 'SPRING_MAIL_PASSWORD')) { $mailBefore[$key] = [Environment]::GetEnvironmentVariable($key, 'Process') }
. (Join-Path $PSScriptRoot 'scripts/Project-Lifecycle.ps1')
$Action = 'BackendWindow'
$RunId = '__RUN_ID__'
Invoke-ProjectWindow
foreach ($key in $mailBefore.Keys) { if ($mailBefore[$key] -cne [Environment]::GetEnvironmentVariable($key, 'Process')) { exit 9 } }
Write-Output 'PASS: launcher environment unchanged.'
'@
    [IO.File]::WriteAllText($probeScript, $probeText.Replace('__RUN_ID__', $run))
    $probe = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $probeScript) -TimeoutSeconds 30
    Assert-GmailCheck ($probe.ExitCode -eq 0 -and $probe.Output -like '*PASS: backend child environment*' -and $probe.Error -eq '') 'Actual launcher backend window passes settings only to backend child'
    Assert-GmailCheck ($probe.Output -like '*PASS: launcher environment unchanged*') 'Backend settings never exported into launcher environment'
    Assert-GmailCheck (($probe.Output + $probe.Error) -notmatch 'abcdefghijklmnop|abcd efgh ijkl mnop|fixture@gmail.com') 'Launcher output contains no credential values'
    $result = [IO.File]::ReadAllText((Join-Path $fixture ('.runtime/project-launcher/BackendWindow-' + $run + '.exit.json'))) | ConvertFrom-Json
    Assert-GmailCheck ($result.ExitCode -eq 0) 'Launcher retains successful exit reporting'
    [IO.File]::WriteAllText($path, '{broken-json')
    $probe = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $probeScript) -TimeoutSeconds 30
    $result = [IO.File]::ReadAllText((Join-Path $fixture ('.runtime/project-launcher/BackendWindow-' + $run + '.exit.json'))) | ConvertFrom-Json
    Assert-GmailCheck ($result.ExitCode -eq 1 -and $probe.Output -like '*Rerun:*Setup-ProjectGmail.ps1*' -and $probe.Output -notlike '*PASS: backend child*') 'Unreadable saved settings stop backend with actionable message'
    $setupProbe = Join-Path $fixture 'setup-probe.ps1'
    $setupProbeText = @'
$ErrorActionPreference = 'Stop'
$global:GmailMaskWasUsed = $false
function Read-Host {
    param([string]$Prompt, [switch]$AsSecureString)
    if ($Prompt -like 'Sending Gmail*') { return 'fixture@gmail.com' }
    if (-not $AsSecureString) { throw 'App Password prompt must be masked.' }
    $global:GmailMaskWasUsed = $true
    ConvertTo-SecureString 'abcd efgh ijkl mnop' -AsPlainText -Force
}
& (Join-Path $PSScriptRoot 'scripts/Setup-ProjectGmail.ps1')
if (-not $global:GmailMaskWasUsed) { exit 7 }
Write-Output 'PASS: one-time setup uses a masked prompt.'
'@
    [IO.File]::WriteAllText($setupProbe, $setupProbeText)
    $setup = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile', '-ExecutionPolicy', 'Bypass', '-File', $setupProbe) -TimeoutSeconds 30
    Assert-GmailCheck ($setup.ExitCode -eq 0 -and $setup.Output -like '*PASS: one-time setup uses a masked prompt*' -and $setup.Error -eq '') 'Interactive setup masks the App Password and replaces unreadable settings'
    Assert-GmailCheck (($setup.Output + $setup.Error) -notmatch 'abcdefghijklmnop|abcd efgh ijkl mnop|fixture@gmail.com') 'Setup output contains no credential values'
    foreach ($scope in @('Process', 'User', 'Machine')) {
        Assert-GmailCheck ((Get-GmailEnvironmentFingerprint $scope) -ceq $baseline[$scope]) "$scope environment unchanged"
    }
    Write-Output "PASS: $script:Checks Gmail encryption/startup/isolation checks; dummy settings only, no email or databases."
} finally {
    $secret.Dispose()
    $secondSecret.Dispose()
    # Delete only the unique test directory, after verifying its absolute boundary.
    Assert-NativeWorkspacePath -ProjectRoot $project -Path $fixture
    if (Test-Path -LiteralPath $fixture) { Remove-Item -LiteralPath $fixture -Recurse -Force }
}
