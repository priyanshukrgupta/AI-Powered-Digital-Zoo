# Batch plumbing only: a stub replaces initialization in a disposable path with
# spaces. Never starts Java, databases or a real first-Admin workflow.
$ErrorActionPreference='Stop'
$project=Split-Path (Split-Path $PSScriptRoot -Parent) -Parent
$fixture=Join-Path $project ('.runtime/dependencies/first admin launcher fixture ' + [Guid]::NewGuid().ToString('N'))
$helpers=Join-Path $fixture 'scripts'
[void](New-Item -ItemType Directory -Path $helpers -Force)
Copy-Item -LiteralPath (Join-Path $project 'INITIALIZE_FIRST_ADMIN.bat') -Destination $fixture
$stub=Join-Path $helpers 'Initialize-FirstAdmin.ps1'
$launcher=Join-Path $fixture 'INITIALIZE_FIRST_ADMIN.bat'
$script:checks=0
function Assert-FirstAdminCheck([bool]$Condition,[string]$Name) {
    if (-not $Condition) { throw "FAILED: $Name" }
    $script:checks++
}
foreach ($result in @(0,1,10)) {
    [IO.File]::WriteAllText($stub, ('param([switch]$ResumeNativeRuntime)' + "`r`n" + 'if (-not $ResumeNativeRuntime) { exit 9 }' + "`r`n" + "exit $result"), [Text.UTF8Encoding]::new($false))
    $output=& $launcher --no-pause 2>&1
    Assert-FirstAdminCheck ($LASTEXITCODE -eq $result) "Preserve helper exit $result with spaces in path"
    if ($result -eq 0) { Assert-FirstAdminCheck (($output -join "`n") -match 'FIRST ADMIN SETUP COMPLETE') 'Clear success message' }
    elseif ($result -eq 10) { Assert-FirstAdminCheck (($output -join "`n") -notmatch 'FIRST ADMIN SETUP COMPLETE|FIRST ADMIN SETUP BLOCKED OR FAILED') 'Already configured does not claim a new setup or a failure' }
    else { Assert-FirstAdminCheck (($output -join "`n") -match 'FIRST ADMIN SETUP BLOCKED OR FAILED') 'Clear blocked/failure message' }
}
$batch=[IO.File]::ReadAllText((Join-Path $project 'INITIALIZE_FIRST_ADMIN.bat'))
$helper=[IO.File]::ReadAllText((Join-Path $project 'scripts/Initialize-FirstAdmin.ps1'))
Assert-FirstAdminCheck ($batch -notmatch '(?i)ZOO_BOOTSTRAP_ADMIN_PASSWORD|/reset-password|/admin/admins') 'Batch contains no password/reset/additional Admin operation'
Assert-FirstAdminCheck ($helper -match "Read-Host .+ -AsSecureString") 'Existing concealed password entry retained'
Assert-FirstAdminCheck ($helper -match 'ZeroFreeBSTR' -and $helper -match "SetEnvironmentVariable\(\`$name,\`$null,'Process'\)") 'Existing secret cleanup retained'
Assert-FirstAdminCheck ($helper -match 'Start-NativeRuntime.ps1.+-ExistingOnly') 'Only already provisioned runtime may resume'
Write-Output "PASS: $script:checks first-Admin launcher checks; no real initialization or accounts changed."
# Remove only this verified, generated fixture directory inside the workspace.
$resolved=[IO.Path]::GetFullPath($fixture)
$allowed=[IO.Path]::GetFullPath((Join-Path $project '.runtime/dependencies')) + '\'
if (-not $resolved.StartsWith($allowed,[StringComparison]::OrdinalIgnoreCase)) { throw 'Fixture cleanup refused outside workspace dependencies.' }
Remove-Item -LiteralPath $resolved -Recurse -Force
