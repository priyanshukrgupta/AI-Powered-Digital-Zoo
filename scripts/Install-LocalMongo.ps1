<#
.SYNOPSIS
Verifies the official MongoDB 8.2.12 Windows archive and installs a project-local mongod.
.DESCRIPTION
Default mode is offline: provide/download the official archive and checksum first.
Use -Download only when network access has been authorized. No Windows service,
PATH, global installation, database, or server process is created or changed.
Only bin/mongod.exe and license/readme notices are extracted; PDBs are excluded.
.EXAMPLE
./scripts/Install-LocalMongo.ps1 -Download
.EXAMPLE
./scripts/Install-LocalMongo.ps1 -ArchivePath .runtime/tools/downloads/mongodb-windows-x86_64-8.2.12.zip -ChecksumPath .runtime/tools/downloads/mongodb-windows-x86_64-8.2.12.zip.sha256
#>
[CmdletBinding()]
param(
    [switch]$Download,
    [string]$ArchivePath,
    [string]$ChecksumPath,
    [string]$TargetDirectory
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
$mongoVersion = '8.2.12'
$archiveName = "mongodb-windows-x86_64-$mongoVersion.zip"
$archiveUri = "https://fastdl.mongodb.org/windows/$archiveName"
$checksumUri = "$archiveUri.sha256"
$projectRoot = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$toolsRoot = [System.IO.Path]::GetFullPath((Join-Path $projectRoot '.runtime/tools'))
$downloadRoot = Join-Path $toolsRoot 'downloads'

function Resolve-ProjectPath([string]$Value, [string]$Default) {
    if ([string]::IsNullOrWhiteSpace($Value)) { return [System.IO.Path]::GetFullPath($Default) }
    if ([System.IO.Path]::IsPathRooted($Value)) { return [System.IO.Path]::GetFullPath($Value) }
    return [System.IO.Path]::GetFullPath((Join-Path $projectRoot $Value))
}

function Assert-ToolsChild([string]$Value) {
    $prefix = $toolsRoot.TrimEnd([char[]]@('\', '/')) + [System.IO.Path]::DirectorySeparatorChar
    if (-not $Value.StartsWith($prefix, [System.StringComparison]::OrdinalIgnoreCase)) {
        throw 'Installer output must stay inside this project''s .runtime/tools directory.'
    }
}

$resolvedArchive = Resolve-ProjectPath $ArchivePath (Join-Path $downloadRoot $archiveName)
$resolvedChecksum = Resolve-ProjectPath $ChecksumPath (Join-Path $downloadRoot "$archiveName.sha256")
$resolvedTarget = Resolve-ProjectPath $TargetDirectory (Join-Path $toolsRoot "mongodb-$mongoVersion")
Assert-ToolsChild $resolvedTarget

if ($Download) {
    Assert-ToolsChild $resolvedArchive
    Assert-ToolsChild $resolvedChecksum
    New-Item -ItemType Directory -Path ([System.IO.Path]::GetDirectoryName($resolvedArchive)) -Force | Out-Null
    New-Item -ItemType Directory -Path ([System.IO.Path]::GetDirectoryName($resolvedChecksum)) -Force | Out-Null
    $curl = Get-Command curl.exe -ErrorAction Stop
    $commonArguments = @('--fail', '--location', '--retry', '2', '--connect-timeout', '20', '--max-time', '1800', '--silent', '--show-error', '--proto', '=https', '--proto-redir', '=https', '--tlsv1.2')
    Write-Host 'Downloading the official MongoDB checksum.'
    & $curl.Source @commonArguments '--output' $resolvedChecksum $checksumUri
    if ($LASTEXITCODE -ne 0) { throw "Official checksum download failed (curl exit $LASTEXITCODE)." }
}

if (-not (Test-Path -LiteralPath $resolvedChecksum -PathType Leaf)) {
    throw "Official checksum file is missing. Download $checksumUri and run again, or use -Download with approved network access."
}
if ((Get-Item -LiteralPath $resolvedChecksum).Length -gt 4096) { throw 'Unexpectedly large checksum file.' }
$checksumText = [System.IO.File]::ReadAllText($resolvedChecksum)
$hashMatches = [System.Text.RegularExpressions.Regex]::Matches($checksumText, '(?i)\b[a-f0-9]{64}\b')
if ($hashMatches.Count -ne 1) { throw 'Official checksum file must contain exactly one SHA-256 digest.' }
$expectedArchiveHash = $hashMatches[0].Value.ToLowerInvariant()

$archiveVerified = $false
if (Test-Path -LiteralPath $resolvedArchive -PathType Leaf) {
    $actualArchiveHash = (Get-FileHash -LiteralPath $resolvedArchive -Algorithm SHA256).Hash.ToLowerInvariant()
    $archiveVerified = $actualArchiveHash -ceq $expectedArchiveHash
}
if (-not $archiveVerified -and $Download) {
    Write-Host 'Downloading MongoDB 8.2.12 Windows archive (approximately 820 MB).'
    & $curl.Source @commonArguments '--output' $resolvedArchive $archiveUri
    if ($LASTEXITCODE -ne 0) { throw "Official archive download failed (curl exit $LASTEXITCODE). No executable was extracted." }
    $actualArchiveHash = (Get-FileHash -LiteralPath $resolvedArchive -Algorithm SHA256).Hash.ToLowerInvariant()
    $archiveVerified = $actualArchiveHash -ceq $expectedArchiveHash
}
if (-not $archiveVerified) {
    throw 'Official archive is missing or its SHA-256 does not match the checksum. No executable was extracted.'
}

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = [System.IO.Compression.ZipFile]::OpenRead($resolvedArchive)
$extracted = [System.Collections.Generic.List[string]]::new()
try {
    $serverEntries = @($zip.Entries | Where-Object { $_.FullName.Replace('\', '/') -match '(^|/)bin/mongod\.exe$' })
    if ($serverEntries.Count -ne 1) { throw 'The verified archive must contain exactly one bin/mongod.exe.' }
    $notices = @($zip.Entries | Where-Object {
        $leaf = [System.IO.Path]::GetFileName($_.FullName.Replace('\', '/'))
        $leaf -match '^(LICENSE[-_.A-Za-z0-9]*|MPL-2|THIRD-PARTY-NOTICES(\.txt)?|README(\.md|\.txt)?)$'
    })
    if ($notices.Count -eq 0) { throw 'The verified archive contains no expected license/notices files.' }
    New-Item -ItemType Directory -Path (Join-Path $resolvedTarget 'bin') -Force | Out-Null
    foreach ($entry in @($serverEntries) + @($notices)) {
        # Destination paths are fixed from an allowlisted leaf, never from archive directory names.
        $leaf = [System.IO.Path]::GetFileName($entry.FullName.Replace('\', '/'))
        if ($leaf -ieq 'mongod.exe') { $destination = Join-Path $resolvedTarget 'bin/mongod.exe' }
        else { $destination = Join-Path $resolvedTarget $leaf }
        $destination = [System.IO.Path]::GetFullPath($destination)
        Assert-ToolsChild $destination
        $sourceStream = $entry.Open()
        try {
            $destinationStream = [System.IO.File]::Create($destination)
            try { $sourceStream.CopyTo($destinationStream) }
            finally { $destinationStream.Dispose() }
        } finally { $sourceStream.Dispose() }
        $extracted.Add($destination)
    }
} finally { $zip.Dispose() }

$executable = Join-Path $resolvedTarget 'bin/mongod.exe'
$versionOutput = & $executable --version 2>&1
if ($LASTEXITCODE -ne 0 -or ($versionOutput -join "`n") -notmatch ('(?m)^db version v' + [regex]::Escape($mongoVersion) + '\s*$')) {
    throw 'Extracted server did not report the required MongoDB 8.2.12 version. It has not been started.'
}
$executableHash = (Get-FileHash -LiteralPath $executable -Algorithm SHA256).Hash.ToLowerInvariant()
$manifest = [ordered]@{
    version = $mongoVersion
    source = $archiveUri
    checksumSource = $checksumUri
    archiveSha256 = $expectedArchiveHash
    executableSha256 = $executableHash
    verifiedAtUtc = [DateTime]::UtcNow.ToString('o')
    extractedFiles = @($extracted)
    skippedDebugSymbols = $true
    serverStarted = $false
}
$manifestPath = Join-Path $resolvedTarget 'install-manifest.json'
[System.IO.File]::WriteAllText($manifestPath, ($manifest | ConvertTo-Json -Depth 4), [System.Text.UTF8Encoding]::new($false))
[PSCustomObject]@{ Version = $mongoVersion; Executable = $executable; ArchiveSha256Verified = $true; Manifest = $manifestPath; ServerStarted = $false }
