[CmdletBinding()]
param()

. (Join-Path $PSScriptRoot 'NativeRuntime.Common.ps1')
$ctx = Get-NativeRuntimeContext
if (-not (Test-Path -LiteralPath $ctx.RuntimeRoot -PathType Container)) { throw 'No native runtime directory exists to repair.' }
Assert-NativeWorkspacePath -ProjectRoot $ctx.ProjectRoot -Path $ctx.RuntimeRoot

# This updates only DACLs. It preserves ownership and data, starts/stops no
# database process, and never reads or prints secret file contents.
Protect-NativePrivatePath -Path $ctx.RuntimeRoot
$items = @(Get-ChildItem -LiteralPath $ctx.RuntimeRoot -Force -Recurse)
foreach ($item in $items) {
    Assert-NativeWorkspacePath -ProjectRoot $ctx.ProjectRoot -Path $item.FullName
    if (($item.Attributes -band [IO.FileAttributes]::ReparsePoint) -ne 0) { throw 'Permission repair will not traverse a junction or symbolic link.' }
    Protect-NativePrivatePath -Path $item.FullName
}
$environmentPath = Join-Path $ctx.ProjectRoot '.env'
if (Test-Path -LiteralPath $environmentPath -PathType Leaf) { Protect-NativePrivatePath -Path $environmentPath }
Write-Output ('Repaired native runtime DACLs for ' + ($items.Count + 1) + ' paths; preserved original owners, workspace owner, current identity, SYSTEM, and all database data.')
