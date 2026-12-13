# Dot-source this file, then call Import-ProjectEnvironment. It parses data, never executes .env text.
function Import-ProjectEnvironment {
    [CmdletBinding()]
    param([string]$Path = (Join-Path (Split-Path $PSScriptRoot -Parent) '.env'), [switch]$OverwriteExisting)
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) { throw 'The local environment file is missing. Generate it with Start-NativeRuntime.ps1 -WriteEnvironment or configure environment variables.' }
    $seen = New-Object 'Collections.Generic.HashSet[string]'
    foreach ($line in [IO.File]::ReadAllLines([IO.Path]::GetFullPath($Path))) {
        if (-not $line.Trim() -or $line.TrimStart().StartsWith('#')) { continue }
        if ($line -notmatch '^([A-Z][A-Z0-9_]*)=(.*)$') { throw 'The local environment file must use unquoted KEY=value lines without shell syntax.' }
        $key = $matches[1]
        $value = $matches[2]
        if (-not $seen.Add($key)) { throw 'The local environment file contains a duplicate key.' }
        if ($OverwriteExisting -or $null -eq [Environment]::GetEnvironmentVariable($key, 'Process')) {
            [Environment]::SetEnvironmentVariable($key, $value, 'Process')
        }
    }
}
