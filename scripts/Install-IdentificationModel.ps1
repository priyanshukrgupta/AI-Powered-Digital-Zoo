[CmdletBinding()]
param()
$ErrorActionPreference='Stop'
$root=[IO.Path]::GetFullPath((Join-Path $PSScriptRoot '..'))
$directory=Join-Path $root '.runtime/models/mobilenetv3-small'
$revision='b1a19675d33130739e56503b5bfd6534a0f9e01d'
$assets=@(
    @{Name='model.onnx';Remote='onnx/model.onnx';Bytes=10204519;Hash='d36eea8c3298d339c232581dff18beed6651eacd607d0a531b7bdb100f8dc713'},
    @{Name='config.json';Remote='config.json';Bytes=69803;Hash='697bd60337931e54bd8d58b6ef8b587de6d97c59241940810d4759e25e9885bc'},
    @{Name='preprocessor_config.json';Remote='preprocessor_config.json';Bytes=441;Hash='21bb2bccbd790ded22ca9ac77758578bae4d90d8fc578a612097bd38e9d40b2f'}
)
[void](New-Item -ItemType Directory -Path $directory -Force)
foreach($asset in $assets){
    $target=Join-Path $directory $asset.Name
    if(Test-Path -LiteralPath $target){
        if((Get-Item -LiteralPath $target).Length -eq $asset.Bytes -and (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash -ieq $asset.Hash){Write-Host "Verified existing $($asset.Name); no download needed.";continue}
        throw "Existing $($asset.Name) failed verification and was preserved. Review it before retrying."
    }
    $temporary=Join-Path $directory ([Guid]::NewGuid().ToString('N')+'.download')
    try{
        & curl.exe --fail --silent --show-error --location --proto '=https' --retry 2 --max-time 120 --output $temporary "https://huggingface.co/onnx-community/mobilenetv3_small_100.lamb_in1k/resolve/$revision/$($asset.Remote)"
        if($LASTEXITCODE -ne 0){throw 'Model download failed. Existing files were preserved.'}
        if((Get-Item -LiteralPath $temporary).Length -ne $asset.Bytes -or (Get-FileHash -LiteralPath $temporary -Algorithm SHA256).Hash -ine $asset.Hash){throw 'Model integrity check failed.'}
        [IO.File]::Move($temporary,$target)
    }finally{if(Test-Path -LiteralPath $temporary){Remove-Item -LiteralPath $temporary -Force}}
}
Write-Host 'Pinned MobileNetV3-Small CPU assets verified. Upstream timm weights: Apache-2.0; ONNX Community conversion. No data, keys or environment settings changed.' -ForegroundColor Green
