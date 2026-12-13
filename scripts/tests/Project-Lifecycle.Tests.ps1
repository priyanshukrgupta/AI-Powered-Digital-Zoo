# Focused ownership contracts. No servers, databases or files are changed.
$ErrorActionPreference='Stop'
. (Join-Path (Split-Path $PSScriptRoot -Parent) 'Project-Lifecycle.ps1')
$script:Checks=0
function Assert-LauncherCheck([bool]$Condition, [string]$Name) {
    if (-not $Condition) { throw "FAILED: $Name" }
    $script:Checks++
}
function Copy-TestProcess($Source, [hashtable]$Changes) {
    $values=@{}
    foreach ($property in $Source.PSObject.Properties) { $values[$property.Name]=$property.Value }
    foreach ($name in $Changes.Keys) { $values[$name]=$Changes[$name] }
    [pscustomobject]$values
}
$process=[pscustomobject]@{
    ProcessId=100; ParentProcessId=10; Name='java.exe'; ExecutablePath='C:\Program Files\Java\jdk-21\bin\java.exe'
    CreationDate=[DateTime]::UtcNow; CommandLine=('java.exe -Xmx384m -jar "' + $script:BackendJar + '" --debug=false')
}
Assert-LauncherCheck ((Get-ProjectAppKind $process) -eq 'Backend') 'Absolute jar path with spaces is owned'
$foreign=Copy-TestProcess $process @{CommandLine='java.exe -jar "C:\another project\backend\target\digital-zoo-backend-0.1.0.jar"'}
Assert-LauncherCheck ((Get-ProjectAppKind $foreign) -eq '') 'Same jar name in another checkout is not owned'
$relative=Copy-TestProcess $process @{CommandLine='java.exe -jar target/digital-zoo-backend-0.1.0.jar'}
Assert-LauncherCheck ((Get-ProjectAppKind $relative) -eq '') 'Ambiguous relative jar path is not adopted'
$ide=Copy-TestProcess $process @{CommandLine='java.exe -Declipse.application=jdt -jar C:\IDE\launcher.jar'}
Assert-LauncherCheck ((Get-ProjectAppKind $ide) -eq '') 'IDE Java process is not owned'
$opaque=Copy-TestProcess $process @{CommandLine=$null}
Assert-LauncherCheck ((Get-ProjectAppKind $opaque) -eq '') 'Inaccessible process identity is not guessed'
$node=Copy-TestProcess $process @{Name='node.exe';ExecutablePath='C:\Program Files\nodejs\node.exe';CommandLine=('"node" "' + (Join-Path $script:ProjectRoot 'frontend/node_modules/.bin/../vite/bin/vite.js') + '" --host 127.0.0.1')}
Assert-LauncherCheck ((Get-ProjectAppKind $node) -eq 'Frontend') 'Actual npm shim Vite path is normalized'
$foreignNode=Copy-TestProcess $node @{CommandLine='node.exe "C:\another project\frontend\node_modules\vite\bin\vite.js"'}
Assert-LauncherCheck ((Get-ProjectAppKind $foreignNode) -eq '') 'Another Vite project is not owned'
$evalNode=Copy-TestProcess $node @{CommandLine=('node.exe --eval "console.log(''' + $script:ViteEntry + ''')"')}
Assert-LauncherCheck ((Get-ProjectAppKind $evalNode) -eq '') 'Project path mentioned in eval is not a script identity'
$record=New-ProjectProcessRecord $process 'Backend'
Assert-LauncherCheck (Test-ProjectRecordIdentity $process $record) 'Recorded process matches its full identity'
$reused=Copy-TestProcess $process @{CreationDate=$process.CreationDate.AddSeconds(2)}
Assert-LauncherCheck (-not (Test-ProjectRecordIdentity $reused $record)) 'Reused PID with changed creation time is rejected'
Assert-LauncherCheck (-not (Test-ProjectRecordIdentity $foreign $record)) 'Changed command line is rejected'
$child=Copy-TestProcess $process @{ProcessId=101;ParentProcessId=100}
Assert-LauncherCheck (@(Get-ProjectProcessRoots @($process,$child)).Count -eq 1) 'Oracle Java shim and child JVM form one instance'
$second=Copy-TestProcess $process @{ProcessId=102;ParentProcessId=11}
Assert-LauncherCheck (@(Get-ProjectProcessRoots @($process,$child,$second)).Count -eq 2) 'Independent backend trees count as duplicates'
$token=[Guid]::NewGuid().ToString('D')
$window=Copy-TestProcess $process @{Name='powershell.exe';ExecutablePath=$script:PowerShellExe;CommandLine=($script:PowerShellExe + ' -NoExit -File "' + $script:Self + '" -Action BackendWindow -RunId ' + $token)}
$windowRecord=New-ProjectProcessRecord $window 'BackendWindow' $token
Assert-LauncherCheck (Test-ProjectWindowIdentity $window $windowRecord) 'Only recorded launcher window is recognized'
$wrongRole=New-ProjectProcessRecord $window 'FrontendWindow' $token
Assert-LauncherCheck (-not (Test-ProjectWindowIdentity $window $wrongRole)) 'Mismatched window role is rejected'
$wrongRun=New-ProjectProcessRecord $window 'BackendWindow' ([Guid]::NewGuid().ToString('D'))
Assert-LauncherCheck (-not (Test-ProjectWindowIdentity $window $wrongRun)) 'Mismatched window run identity is rejected'
Assert-LauncherCheck (-not (Test-ProjectWindowIdentity $process $record)) 'Unrelated console is never closed as a launcher window'
Assert-LauncherCheck (Test-ProjectPlatform ([pscustomobject]@{name='AI-Powered Digital Zoo';environment='LOCAL';authenticationImplemented=$true})) 'Readiness requires the actual local application'
Assert-LauncherCheck (-not (Test-ProjectPlatform ([pscustomobject]@{name='AI-Powered Digital Zoo';environment='TEST';authenticationImplemented=$true}))) 'Test-profile response is not announced as dev readiness'
Write-Output "PASS: $script:Checks launcher ownership/readiness contracts; no processes or databases changed."
