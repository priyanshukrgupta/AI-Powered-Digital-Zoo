# Real Windows DPAPI and child-process probes with dummy credentials only.
$ErrorActionPreference = 'Stop'
. (Join-Path (Split-Path $PSScriptRoot -Parent) 'Project-Backend.ps1')
$script:Checks = 0
function Assert-GeminiCheck([bool]$Condition, [string]$Name) {
    if (-not $Condition) { throw "FAILED: $Name" }
    $script:Checks++
}
function Get-GeminiEnvironmentFingerprint([string]$Scope) {
    $values = [Environment]::GetEnvironmentVariables($Scope)
    $data = ($values.Keys | Sort-Object | ForEach-Object { [string]$_ + '=' + [string]$values[$_] }) -join "`n"
    $hash = [Security.Cryptography.SHA256]::Create()
    try { [Convert]::ToBase64String($hash.ComputeHash([Text.Encoding]::UTF8.GetBytes($data))) } finally { $hash.Dispose() }
}
$project = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '../..'))
$fixture = Join-Path $project ('.runtime/gemini-tests-' + [Guid]::NewGuid().ToString('N'))
Assert-NativeWorkspacePath -ProjectRoot $project -Path $fixture
$baseline = @{}
foreach ($scope in @('Process','User','Machine')) { $baseline[$scope] = Get-GeminiEnvironmentFingerprint $scope }
$secret = ConvertTo-SecureString 'AQ.dummy-Gemini-key-12345678901234567890' -AsPlainText -Force
$replacement = ConvertTo-SecureString 'dummy-replacement-12345678901234567890' -AsPlainText -Force
$mail = ConvertTo-SecureString 'abcdefghijklmnop' -AsPlainText -Force
try {
    foreach ($directory in @('backend/target','frontend','scripts','.runtime/project-launcher','.runtime/models/multilingual-e5-small')) {
        [void](New-Item -ItemType Directory -Path (Join-Path $fixture $directory) -Force)
    }
    $path = Get-ProjectGeminiPath $fixture
    Assert-GeminiCheck ($null -eq (Read-ProjectGeminiConfiguration $fixture)) 'Missing setup preserves optional assistant'
    $info = New-ProjectConfiguredBackendStartInfo -Executable 'java.exe' -Jar 'fixture.jar' -ProjectRoot $fixture
    foreach ($name in @('RAG_ENABLED','RAG_CHAT_KEY','RAG_CHAT_MODEL','RAG_CHAT_URL')) {
        Assert-GeminiCheck ($info.EnvironmentVariables[$name] -ceq [Environment]::GetEnvironmentVariable($name, 'Process')) 'Missing setup preserves existing process configuration'
    }
    Save-ProjectGeminiConfiguration -ApiKey $secret -ProjectRoot $fixture
    $valid = [IO.File]::ReadAllText($path)
    $settings = $valid | ConvertFrom-Json
    Assert-GeminiCheck ($settings.Protection -ceq 'DPAPI-CurrentUser' -and $valid -notmatch 'dummy-Gemini-key') 'Stored key is encrypted'
    Add-Type -AssemblyName System.Security
    $blob = New-Object byte[] ($settings.ApiKey.Length / 2)
    for ($i = 0; $i -lt $blob.Length; $i++) { $blob[$i] = [Convert]::ToByte($settings.ApiKey.Substring($i * 2, 2), 16) }
    $clear = [Security.Cryptography.ProtectedData]::Unprotect($blob, $null, [Security.Cryptography.DataProtectionScope]::CurrentUser)
    try { Assert-GeminiCheck ([Text.Encoding]::Unicode.GetString($clear) -ceq 'AQ.dummy-Gemini-key-12345678901234567890') 'Independent explicit CurrentUser decryption' }
    finally { [Array]::Clear($clear, 0, $clear.Length) }
    foreach ($privatePath in @((Split-Path $path -Parent),$path)) {
        $acl = (Get-Item -LiteralPath $privatePath -Force).GetAccessControl([Security.AccessControl.AccessControlSections]::Access)
        $rules = @($acl.GetAccessRules($true, $true, [Security.Principal.SecurityIdentifier]))
        Assert-GeminiCheck ($acl.AreAccessRulesProtected -and @($rules | Where-Object { $_.IdentityReference.Value -in @('S-1-1-0','S-1-5-11','S-1-5-32-545') }).Count -eq 0) 'Directory/file ACL denies broad inherited access'
    }
    try { Assert-ProjectGeminiConfiguration $fixture; throw 'Expected missing asset refusal' }
    catch { Assert-GeminiCheck ($_.Exception.Message -like '*Install-AssistantModel*') 'Preflight refuses missing model before databases start' }
    foreach ($asset in @('model.onnx','tokenizer.json')) { [IO.File]::WriteAllText((Join-Path $fixture ('.runtime/models/multilingual-e5-small/' + $asset)), 'dummy') }
    Assert-ProjectGeminiConfiguration $fixture
    Save-ProjectGmailConfiguration -Sender 'fixture@gmail.com' -AppPassword $mail -ProjectRoot $fixture
    $mailHash = (Get-FileHash -LiteralPath (Get-ProjectGmailPath $fixture)).Hash
    Save-ProjectGeminiConfiguration -ApiKey $replacement -ChatModel gemini-3.5-flash-lite -ProjectRoot $fixture
    $loaded = Read-ProjectGeminiConfiguration $fixture
    try { Assert-GeminiCheck ($loaded.ChatModel -ceq 'gemini-3.5-flash-lite') 'Explicit alternate model and atomic key replacement' } finally { $loaded.ApiKey.Dispose() }
    Assert-GeminiCheck (@(Get-ChildItem -LiteralPath (Split-Path $path -Parent) -Filter '*.tmp').Count -eq 0) 'No replacement temporary files remain'
    $info = New-ProjectConfiguredBackendStartInfo -Executable 'java.exe' -Jar 'fixture.jar' -ProjectRoot $fixture
    Assert-GeminiCheck ($info.EnvironmentVariables['RAG_CHAT_KEY'] -ceq 'dummy-replacement-12345678901234567890') 'Backend receives saved replacement'
    Assert-GeminiCheck ($info.EnvironmentVariables['SPRING_MAIL_PASSWORD'] -ceq 'abcdefghijklmnop') 'Gmail remains independently configured'
    Assert-GeminiCheck ($info.Arguments -notmatch 'dummy-|RAG_CHAT|fixture@gmail.com' -and $info.Arguments -like '*-Xmx384m*') 'No credentials in arguments; heap preserved'
    Assert-GeminiCheck ($info.EnvironmentVariables['RAG_EMBEDDING_MODEL'] -ceq 'intfloat/multilingual-e5-small' -and $info.EnvironmentVariables['RAG_ENABLED'] -ceq 'true') 'Local E5 and Gemini configured together'
    $info.EnvironmentVariables.Remove('RAG_CHAT_KEY'); $info.EnvironmentVariables.Remove('SPRING_MAIL_PASSWORD')
    Save-ProjectGeminiConfiguration -ApiKey $secret -ProjectRoot $fixture
    $valid = [IO.File]::ReadAllText($path)
    $privateWriter = (Get-Command Write-NativePrivateFile).ScriptBlock
    try {
        function Write-NativePrivateFile {
            param([string]$Path, [string]$Content)
            [IO.File]::WriteAllText($Path, 'incomplete ciphertext fixture')
            throw 'Simulated interrupted private write'
        }
        try { Save-ProjectGeminiConfiguration -ApiKey $replacement -ProjectRoot $fixture; throw 'Expected write failure' }
        catch { if ($_.Exception.Message -cne 'Simulated interrupted private write') { throw } }
        Assert-GeminiCheck ([IO.File]::ReadAllText($path) -ceq $valid) 'Failed private write preserves saved key'
        Assert-GeminiCheck (@(Get-ChildItem -LiteralPath (Split-Path $path -Parent) -Filter '*.tmp').Count -eq 0) 'Failed private write cleans temporary ciphertext'
    } finally { Set-Item -Path Function:Write-NativePrivateFile -Value $privateWriter }
    foreach ($badKey in @('', 'too-short', 'dummy with spaces 12345678901234567890', "dummy-control-12345678901234567890`n")) {
        $invalid = [Security.SecureString]::new()
        foreach ($character in $badKey.ToCharArray()) { $invalid.AppendChar($character) }
        try {
            try { Save-ProjectGeminiConfiguration -ApiKey $invalid -ProjectRoot $fixture; throw 'Expected key refusal' }
            catch { Assert-GeminiCheck ($_.Exception.Message -like '*without spaces or control*') 'Invalid key safely rejected' }
            Assert-GeminiCheck ([IO.File]::ReadAllText($path) -ceq $valid) 'Rejected replacement preserves prior key'
        } finally { $invalid.Dispose() }
    }
    $tampered = $valid | ConvertFrom-Json
    $last = $tampered.ApiKey.Length - 2
    $tampered.ApiKey = $tampered.ApiKey.Substring(0,$last) + ('{0:x2}' -f ([Convert]::ToByte($tampered.ApiKey.Substring($last,2),16) -bxor 1))
    foreach ($bad in @('{broken-json', '{"Version":99}', '{"Version":1,"Protection":"DPAPI-CurrentUser","ChatModel":"gemini-2.5-flash","ApiKey":"private-error-must-not-leak"}', ($tampered | ConvertTo-Json))) {
        [IO.File]::WriteAllText($path, $bad)
        try { $null = New-ProjectConfiguredBackendStartInfo -Executable 'java.exe' -Jar 'fixture.jar' -ProjectRoot $fixture; throw 'Expected safe refusal' }
        catch { Assert-GeminiCheck ($_.Exception.Message -like '*Setup-ProjectGemini.ps1*' -and $_.Exception.Message -notmatch 'private-error|broken-json|dummy-') 'Corrupt or undecryptable setup fails safely with recovery guidance' }
    }
    # Metadata preflight deliberately does not decrypt the key in the main launcher.
    Assert-ProjectGeminiConfiguration $fixture
    Assert-GeminiCheck $true 'Metadata-only main launcher preflight'
    Save-ProjectGeminiConfiguration -ApiKey $secret -ProjectRoot $fixture
    foreach ($name in @('NativeRuntime.Common.ps1','Import-ProjectEnvironment.ps1','Project-Gmail.ps1','Project-Gemini.ps1','Project-Backend.ps1','Setup-ProjectGemini.ps1','Invoke-Backend.ps1','Project-Lifecycle.ps1')) {
        Copy-Item -LiteralPath (Join-Path $project ('scripts/' + $name)) -Destination (Join-Path $fixture ('scripts/' + $name))
    }
    [IO.File]::WriteAllText((Join-Path $fixture '.env'), "MYSQL_PASSWORD=unused-dummy`n")
    [IO.File]::WriteAllText((Join-Path $fixture 'backend/target/digital-zoo-backend-0.1.0.jar'), '')
    $probeSource = @'
using System;
public static class GeminiBackendProbe {
    public static int Main(string[] args) {
        bool valid = args.Length == 5 && args[0] == "-Xmx384m" && args[4] == "--debug=false"
            && Environment.GetEnvironmentVariable("RAG_CHAT_KEY") == "AQ.dummy-Gemini-key-12345678901234567890"
            && Environment.GetEnvironmentVariable("RAG_CHAT_MODEL") == "gemini-2.5-flash"
            && Environment.GetEnvironmentVariable("RAG_CHAT_URL") == "https://generativelanguage.googleapis.com/v1beta/openai/chat/completions"
            && Environment.GetEnvironmentVariable("RAG_EMBEDDING_MODEL") == "intfloat/multilingual-e5-small"
            && Environment.GetEnvironmentVariable("SPRING_MAIL_PASSWORD") == "abcdefghijklmnop";
        Console.WriteLine(valid ? "PASS: backend environment" : "FAIL: backend environment");
        return valid ? 0 : 1;
    }
}
'@
    Add-Type -TypeDefinition $probeSource -OutputAssembly (Join-Path $fixture 'java.exe') -OutputType ConsoleApplication
    $run = [Guid]::NewGuid().ToString('D')
    $probeText = @'
$ErrorActionPreference = 'Stop'
$env:PATH = $PSScriptRoot + ';' + $env:PATH
$beforeKey = $env:RAG_CHAT_KEY
$beforeMail = $env:SPRING_MAIL_PASSWORD
. (Join-Path $PSScriptRoot 'scripts/Project-Lifecycle.ps1')
$Action = 'BackendWindow'
$RunId = '__RUN_ID__'
Invoke-ProjectWindow
if ($env:RAG_CHAT_KEY -cne $beforeKey -or $env:SPRING_MAIL_PASSWORD -cne $beforeMail) { exit 9 }
Write-Output 'PASS: parent environment unchanged'
'@
    $probePath = Join-Path $fixture 'probe.ps1'
    [IO.File]::WriteAllText($probePath, $probeText.Replace('__RUN_ID__', $run))
    $powershell = Join-Path $PSHOME 'powershell.exe'
    $probe = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile','-ExecutionPolicy','Bypass','-File',$probePath) -TimeoutSeconds 30
    Assert-GeminiCheck ($probe.ExitCode -eq 0 -and $probe.Output -like '*PASS: backend environment*' -and $probe.Error -eq '') 'Actual BackendWindow injects both separate credentials into child'
    Assert-GeminiCheck ($probe.Output -like '*PASS: parent environment unchanged*') 'Launcher does not export key'
    Assert-GeminiCheck (($probe.Output + $probe.Error) -notmatch 'dummy-Gemini|abcdefghijklmnop|fixture@gmail.com') 'Logs contain no credentials'
    $resultPath = Join-Path $fixture ('.runtime/project-launcher/BackendWindow-' + $run + '.exit.json')
    $result = [IO.File]::ReadAllText($resultPath) | ConvertFrom-Json
    Assert-GeminiCheck ($result.ExitCode -eq 0) 'Backend launch succeeds'
    $frontendSource = @'
using System;
public static class GeminiFrontendProbe {
    public static int Main() {
        bool valid = Environment.GetEnvironmentVariable("RAG_CHAT_KEY") != "AQ.dummy-Gemini-key-12345678901234567890"
            && Environment.GetEnvironmentVariable("SPRING_MAIL_PASSWORD") != "abcdefghijklmnop"
            && Environment.GetEnvironmentVariable("NODE_OPTIONS") == "--max-old-space-size=768";
        Console.WriteLine(valid ? "PASS: frontend isolation" : "FAIL: frontend isolation");
        return valid ? 0 : 1;
    }
}
'@
    Add-Type -TypeDefinition $frontendSource -OutputAssembly (Join-Path $fixture 'frontend-probe.exe') -OutputType ConsoleApplication
    [IO.File]::WriteAllText((Join-Path $fixture 'npm.cmd'), '@"%~dp0frontend-probe.exe"')
    $frontendPath = Join-Path $fixture 'frontend-probe.ps1'
    [IO.File]::WriteAllText($frontendPath, $probeText.Replace('__RUN_ID__', $run).Replace("'BackendWindow'", "'FrontendWindow'"))
    $frontend = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile','-ExecutionPolicy','Bypass','-File',$frontendPath) -TimeoutSeconds 30
    Assert-GeminiCheck ($frontend.ExitCode -eq 0 -and $frontend.Output -like '*PASS: frontend isolation*' -and $frontend.Error -eq '') 'Actual FrontendWindow receives neither saved credential'
    $frontendResult = [IO.File]::ReadAllText((Join-Path $fixture ('.runtime/project-launcher/FrontendWindow-' + $run + '.exit.json'))) | ConvertFrom-Json
    Assert-GeminiCheck ($frontendResult.ExitCode -eq 0) 'Frontend exit reporting and Node memory bound preserved'
    Assert-GeminiCheck (($frontend.Output + $frontend.Error) -notmatch 'dummy-Gemini|abcdefghijklmnop|fixture@gmail.com') 'Frontend output hides saved credentials'
    [IO.File]::WriteAllText($path, ($tampered | ConvertTo-Json))
    $probe = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile','-ExecutionPolicy','Bypass','-File',$probePath) -TimeoutSeconds 30
    $result = [IO.File]::ReadAllText($resultPath) | ConvertFrom-Json
    Assert-GeminiCheck ($result.ExitCode -eq 1 -and $probe.Output -like '*Setup-ProjectGemini.ps1*' -and $probe.Output -notlike '*PASS: backend environment*') 'Undecryptable key stops backend without starting Java'
    $setupText = @'
$ErrorActionPreference = 'Stop'
$global:GeminiMasked = $false
function Read-Host {
    param([string]$Prompt, [switch]$AsSecureString)
    if (-not $AsSecureString) { throw 'Key prompt must be masked' }
    $global:GeminiMasked = $true
    ConvertTo-SecureString 'AQ.dummy-Gemini-key-12345678901234567890' -AsPlainText -Force
}
& (Join-Path $PSScriptRoot 'scripts/Setup-ProjectGemini.ps1')
if (-not $?) { exit 1 }
if (-not $global:GeminiMasked) { exit 7 }
Write-Output 'PASS: masked setup'
'@
    $setupPath = Join-Path $fixture 'setup-probe.ps1'
    [IO.File]::WriteAllText($setupPath, $setupText)
    $setup = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile','-ExecutionPolicy','Bypass','-File',$setupPath) -TimeoutSeconds 30
    Assert-GeminiCheck ($setup.ExitCode -eq 0 -and $setup.Output -like '*PASS: masked setup*' -and $setup.Error -eq '') 'Interactive masked setup replaces undecryptable settings'
    Assert-GeminiCheck (($setup.Output + $setup.Error) -notmatch 'dummy-Gemini') 'Setup output hides key'
    $beforeRejectedSetup = [IO.File]::ReadAllText($path)
    [IO.File]::WriteAllText($setupPath, $setupText.Replace("'AQ.dummy-Gemini-key-12345678901234567890'", "'GEMINI_API_KEY=dummy-must-not-appear'"))
    $rejectedSetup = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile','-ExecutionPolicy','Bypass','-File',$setupPath) -TimeoutSeconds 30
    Assert-GeminiCheck ($rejectedSetup.ExitCode -eq 1 -and $rejectedSetup.Output.Contains('[KEY_FORMAT]') -and $rejectedSetup.Output -like '*Paste only the API key value*' -and ($rejectedSetup.Output + $rejectedSetup.Error) -notmatch 'dummy-must-not-appear') 'Rejected assignment gives actionable sanitized format guidance'
    Assert-GeminiCheck ([IO.File]::ReadAllText($path) -ceq $beforeRejectedSetup) 'Rejected interactive setup preserves existing credentials'
    $modelBefore = Get-ProjectGeminiMetadata $fixture
    $modelOnlyText = @'
function Read-Host { throw 'Model-only changes must not request credentials.' }
& (Join-Path $PSScriptRoot 'scripts/Setup-ProjectGemini.ps1') -ModelOnly -ChatModel gemini-3.5-flash-lite
if (-not $?) { exit 1 }
'@
    [IO.File]::WriteAllText($setupPath, $modelOnlyText)
    $modelOnly = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile','-ExecutionPolicy','Bypass','-File',$setupPath) -TimeoutSeconds 30
    Assert-GeminiCheck ($modelOnly.ExitCode -eq 0 -and $modelOnly.Output -like '*without decryption or a prompt*' -and $modelOnly.Error -eq '') 'Model selection works without another key prompt'
    $modelAfter = Get-ProjectGeminiMetadata $fixture
    Assert-GeminiCheck ($modelAfter.ChatModel -ceq 'gemini-3.5-flash-lite' -and $modelAfter.ApiKey -ceq $modelBefore.ApiKey) 'Model-only change preserves exact DPAPI ciphertext'
    Assert-GeminiCheck (@(Get-ChildItem -LiteralPath (Split-Path $path -Parent) -Filter '*.tmp').Count -eq 0) 'Model-only change leaves no temporary files'
    [IO.File]::WriteAllText($setupPath, $setupText.Replace('AQ.dummy-Gemini-key-12345678901234567890','dummy-replacement-12345678901234567890'))
    $replacementSetup=Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile','-ExecutionPolicy','Bypass','-File',$setupPath) -TimeoutSeconds 30
    Assert-GeminiCheck ($replacementSetup.ExitCode -eq 0 -and (Get-ProjectGeminiMetadata $fixture).ChatModel -ceq 'gemini-3.5-flash-lite') 'Key replacement retains the selected working model'
    $replacementInfo=New-ProjectConfiguredBackendStartInfo -Executable 'java.exe' -Jar 'fixture.jar' -ProjectRoot $fixture
    Assert-GeminiCheck ($replacementInfo.EnvironmentVariables['RAG_CHAT_KEY'] -ceq 'dummy-replacement-12345678901234567890' -and $replacementInfo.EnvironmentVariables['SPRING_MAIL_PASSWORD'] -ceq 'abcdefghijklmnop') 'Replacement reaches only the backend while Gmail remains configured'
    $replacementInfo.EnvironmentVariables.Remove('RAG_CHAT_KEY');$replacementInfo.EnvironmentVariables.Remove('SPRING_MAIL_PASSWORD')
    $remove = Invoke-NativeQuiet -Executable $powershell -Arguments @('-NoProfile','-ExecutionPolicy','Bypass','-File',(Join-Path $fixture 'scripts/Setup-ProjectGemini.ps1'),'-Remove') -TimeoutSeconds 30
    Assert-GeminiCheck ($remove.ExitCode -eq 0 -and -not (Test-Path -LiteralPath $path)) 'Removal works without decryption or credential prompt'
    Remove-ProjectGeminiConfiguration $fixture
    Assert-GeminiCheck ($null -eq (Read-ProjectGeminiConfiguration $fixture)) 'Repeated removal is safe'
    Assert-GeminiCheck ((Get-FileHash -LiteralPath (Get-ProjectGmailPath $fixture)).Hash -ceq $mailHash) 'Gmail ciphertext unchanged throughout'
    foreach ($scope in @('Process','User','Machine')) { Assert-GeminiCheck ((Get-GeminiEnvironmentFingerprint $scope) -ceq $baseline[$scope]) "$scope environment unchanged" }
    Write-Output "PASS: $script:Checks Gemini credential/startup/isolation checks; dummy keys only, no provider calls or databases."
} finally {
    $secret.Dispose(); $replacement.Dispose(); $mail.Dispose()
    Assert-NativeWorkspacePath -ProjectRoot $project -Path $fixture
    if (Test-Path -LiteralPath $fixture) { Remove-Item -LiteralPath $fixture -Recurse -Force }
}
