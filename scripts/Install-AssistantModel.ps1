[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$root = [IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$directory = Join-Path $root '.runtime/models/multilingual-e5-small'
$revision = '614241f622f53c4eeff9890bdc4f31cfecc418b3'
$assets = @(
    @{Name='model.onnx'; Remote='onnx/model_qint8_avx512_vnni.onnx'; Bytes=118346824; Hash='dd476dd0c2514e9b9be83aeb3853fac0763e0bdf4a71645407587d77c48a2d88'},
    @{Name='tokenizer.json'; Remote='onnx/tokenizer.json'; Bytes=17082730; Hash='0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39'}
)
[void](New-Item -ItemType Directory -Path $directory -Force)
foreach ($asset in $assets) {
    $target = Join-Path $directory $asset.Name
    if (Test-Path -LiteralPath $target) {
        if ((Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash -ieq $asset.Hash) {
            Write-Host "Verified existing $($asset.Name); no download needed."
            continue
        }
        throw "Existing $($asset.Name) does not match the pinned release. It was preserved; review it before retrying."
    }
    $temporary = Join-Path $directory ([Guid]::NewGuid().ToString('N') + '.download')
    try {
        Write-Host "Downloading official CPU model asset: $($asset.Name)..."
        # Windows curl streams large downloads without buffering them in PowerShell.
        & curl.exe --fail --silent --show-error --location --proto '=https' --retry 2 --max-time 300 --output $temporary "https://huggingface.co/intfloat/multilingual-e5-small/resolve/$revision/$($asset.Remote)"
        if ($LASTEXITCODE -ne 0) { throw 'Official model download failed. Existing files were preserved; retry when connectivity is restored.' }
        if ((Get-Item -LiteralPath $temporary).Length -ne $asset.Bytes -or
            (Get-FileHash -LiteralPath $temporary -Algorithm SHA256).Hash -ine $asset.Hash) { throw 'Model asset integrity check failed.' }
        [IO.File]::Move($temporary, $target)
    } finally { if (Test-Path -LiteralPath $temporary) { Remove-Item -LiteralPath $temporary -Force } }
}
Write-Host 'Local multilingual E5 model verified (MIT; pinned Hugging Face revision). No database or environment settings changed.' -ForegroundColor Green
