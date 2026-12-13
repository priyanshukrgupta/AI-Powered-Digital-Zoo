[CmdletBinding()]
param()
. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')
$ctx=Get-NativeRuntimeContext
$authDirectory=Join-Path $ctx.ProjectRoot '.runtime/auth'
$mailDirectory=Join-Path $ctx.ProjectRoot '.runtime/mail'
foreach ($directory in @($authDirectory,$mailDirectory)) {
    Assert-NativeWorkspacePath -ProjectRoot $ctx.ProjectRoot -Path $directory
    if (-not (Test-Path -LiteralPath $directory)) { [void](New-Item -ItemType Directory -Path $directory) }
    Protect-NativePrivatePath -Path $directory
}
$path=Join-Path $authDirectory 'auth.properties'
if (Test-Path -LiteralPath $path) { Write-Output 'Existing authentication keys preserved.'; exit 0 }
$jwtKey=New-NativePassword
$mailKey=New-NativePassword
Write-NativePrivateFile -Path $path -Content ("AUTH_JWT_SECRET=$jwtKey`nAUTH_ENCRYPTION_KEY=$mailKey`n")
Write-Output 'Generated private persistent authentication and mail-encryption keys. No database or existing environment configuration was changed.'
