. (Join-Path $PSScriptRoot 'Project-Gmail.ps1')
. (Join-Path $PSScriptRoot 'Project-Gemini.ps1')

function New-ProjectConfiguredBackendStartInfo {
    param(
        [Parameter(Mandatory)][string]$Executable,
        [Parameter(Mandatory)][string]$Jar,
        [ValidatePattern('^[0-9]{2,4}m$')][string]$MaxHeap = '384m',
        [string]$ProjectRoot = ([IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..')))
    )
    $info = New-ProjectBackendStartInfo -Executable $Executable -Jar $Jar -MaxHeap $MaxHeap -ProjectRoot $ProjectRoot
    $settings = $null
    $pointer = [IntPtr]::Zero
    try {
        Assert-ProjectGeminiConfiguration $ProjectRoot
        $settings = Read-ProjectGeminiConfiguration $ProjectRoot
        if ($null -ne $settings) {
            $info.EnvironmentVariables['RAG_ENABLED'] = 'true'
            $info.EnvironmentVariables['RAG_CHAT_URL'] = 'https://generativelanguage.googleapis.com/v1beta/openai/chat/completions'
            $info.EnvironmentVariables['RAG_CHAT_MODEL'] = $settings.ChatModel
            $info.EnvironmentVariables['RAG_EMBEDDING_URL'] = 'http://127.0.0.1:8180/api/v1/internal/embeddings'
            $info.EnvironmentVariables['RAG_EMBEDDING_MODEL'] = 'intfloat/multilingual-e5-small'
            $info.EnvironmentVariables['RAG_EMBEDDING_KEY'] = ''
            $info.EnvironmentVariables['RAG_LOCAL_MODEL_DIRECTORY'] = Join-Path $ProjectRoot '.runtime/models/multilingual-e5-small'
            $pointer = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($settings.ApiKey)
            $info.EnvironmentVariables['RAG_CHAT_KEY'] = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($pointer)
        }
        return $info
    } catch {
        $info.EnvironmentVariables.Remove('RAG_CHAT_KEY')
        $info.EnvironmentVariables.Remove('SPRING_MAIL_PASSWORD')
        throw
    } finally {
        if ($pointer -ne [IntPtr]::Zero) { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($pointer) }
        if ($null -ne $settings) { $settings.ApiKey.Dispose() }
    }
}
