[CmdletBinding()]
param()
. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')
$ctx=Get-NativeRuntimeContext
$directory=Join-Path $ctx.ProjectRoot '.runtime/auth'
Assert-NativeWorkspacePath -ProjectRoot $ctx.ProjectRoot -Path $directory
if(-not(Test-Path -LiteralPath $directory)){[void](New-Item -ItemType Directory -Path $directory)}
Protect-NativePrivatePath -Path $directory
$path=Join-Path $directory 'tickets.properties'
if(Test-Path -LiteralPath $path){Write-Output 'Existing ticket signing key preserved.';exit 0}
$ticketKey=New-NativePassword
Write-NativePrivateFile -Path $path -Content ("TICKET_SIGNING_KEY=$ticketKey`n")
Write-Output 'Generated a separate private persistent ticket signing key. Authentication keys and databases were preserved.'
