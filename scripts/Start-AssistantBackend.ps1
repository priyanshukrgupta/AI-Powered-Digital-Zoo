[CmdletBinding()]
param([switch]$LocalOnly, [ValidateSet('gemini-2.5-flash','gemini-3.5-flash-lite')][string]$ChatModel='gemini-2.5-flash')
$ErrorActionPreference='Stop'
$root=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$jar=Join-Path $root 'backend/target/digital-zoo-backend-0.1.0.jar'
if (-not (Test-Path -LiteralPath $jar)) { throw 'Build the existing backend first. No automatic installation was attempted.' }
foreach ($asset in @('model.onnx','tokenizer.json')) {
    if (-not (Test-Path -LiteralPath (Join-Path $root ".runtime/models/multilingual-e5-small/$asset"))) { throw 'Run scripts/Install-AssistantModel.ps1 first.' }
}
if (Get-NetTCPConnection -State Listen -LocalPort 8180 -ErrorAction SilentlyContinue) { throw 'Backend port 8180 is in use. Stop the project before starting the assistant backend. No process was stopped.' }
. (Join-Path $PSScriptRoot 'Import-ProjectEnvironment.ps1')
Import-ProjectEnvironment
. (Join-Path $PSScriptRoot 'Project-Gmail.ps1')
& (Join-Path $PSHOME 'powershell.exe') -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'Start-NativeRuntime.ps1') -ExistingOnly
if ($LASTEXITCODE -ne 0) { throw 'Existing native databases could not be resumed.' }
$secret=$null
$pointer=[IntPtr]::Zero
$process=[Diagnostics.Process]::new()
try {
    $info=New-ProjectBackendStartInfo -Executable (Get-Command java.exe -ErrorAction Stop).Source -Jar $jar -ProjectRoot $root
    $info.EnvironmentVariables['RAG_ENABLED']='true'
    $info.EnvironmentVariables['RAG_CHAT_URL']='https://generativelanguage.googleapis.com/v1beta/openai/chat/completions'
    $info.EnvironmentVariables['RAG_CHAT_MODEL']=$ChatModel
    $info.EnvironmentVariables['RAG_EMBEDDING_URL']='http://127.0.0.1:8180/api/v1/internal/embeddings'
    $info.EnvironmentVariables['RAG_EMBEDDING_MODEL']='intfloat/multilingual-e5-small'
    $info.EnvironmentVariables['RAG_EMBEDDING_KEY']=''
    $info.EnvironmentVariables['RAG_LOCAL_MODEL_DIRECTORY']=Join-Path $root '.runtime/models/multilingual-e5-small'
    # No key is stored in this shell's environment, a file, or command arguments.
    $info.EnvironmentVariables.Remove('RAG_CHAT_KEY')
    if (-not $LocalOnly) {
        Write-Host 'Use a free-tier project without billing. Confirm model access/quota in Google AI Studio before entering its key.'
        $secret=Read-Host 'Gemini API key (hidden; backend process only)' -AsSecureString
        if ($secret.Length -eq 0) { throw 'No key entered. Use -LocalOnly for local retrieval verification.' }
        $pointer=[Runtime.InteropServices.Marshal]::SecureStringToBSTR($secret)
        $info.EnvironmentVariables['RAG_CHAT_KEY']=[Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
    }
    $process.StartInfo=$info
    [void]$process.Start()
    $info.EnvironmentVariables.Remove('RAG_CHAT_KEY')
    $info.EnvironmentVariables.Remove('SPRING_MAIL_PASSWORD')
    if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer); $pointer=[IntPtr]::Zero }
    if ($secret) { $secret.Dispose(); $secret=$null }
    Write-Host 'Backend is starting in this window. After it reports Started, double-click START_PROJECT.bat to reuse it and open the frontend.' -ForegroundColor Green
    Write-Host 'Use STOP_PROJECT.bat when finished. LocalOnly permits indexing but cannot generate Gemini answers.'
    $process.WaitForExit()
} finally {
    if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
    if ($secret) { $secret.Dispose() }
    if ($process.StartInfo) { $process.StartInfo.EnvironmentVariables.Remove('RAG_CHAT_KEY'); $process.StartInfo.EnvironmentVariables.Remove('SPRING_MAIL_PASSWORD') }
    $process.Dispose()
}
