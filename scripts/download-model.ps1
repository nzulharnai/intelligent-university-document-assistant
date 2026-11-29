# Downloads the embedding model for semantic search (intfloat/multilingual-e5-small, ONNX) from Hugging Face
# into backend/models/multilingual-e5-small. A fixed revision and SHA-256 sums: the files are exactly the ones
# tested. A file already in place with the right sum is not downloaded again.
# Usage (from any folder): powershell -ExecutionPolicy Bypass -File scripts\download-model.ps1
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'  # the progress bar slows Invoke-WebRequest down many times over

$Repo = 'intfloat/multilingual-e5-small'
$Revision = '614241f622f53c4eeff9890bdc4f31cfecc418b3'
$Files = @(
    @{ Remote = 'onnx/model.onnx'; Local = 'model.onnx';
       Sha256 = 'ca456c06b3a9505ddfd9131408916dd79290368331e7d76bb621f1cba6bc8665' },
    @{ Remote = 'onnx/tokenizer.json'; Local = 'tokenizer.json';
       Sha256 = '0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39' }
)

$Target = Join-Path $PSScriptRoot '..\backend\models\multilingual-e5-small'
New-Item -ItemType Directory -Force -Path $Target | Out-Null
$Target = (Resolve-Path $Target).Path

function Get-Sha256([string]$Path) {
    (Get-FileHash -Algorithm SHA256 -LiteralPath $Path).Hash.ToLowerInvariant()
}

foreach ($file in $Files) {
    $path = Join-Path $Target $file.Local
    if ((Test-Path -LiteralPath $path) -and ((Get-Sha256 $path) -eq $file.Sha256)) {
        Write-Host "OK    $($file.Local) (already downloaded)"
        continue
    }
    $url = "https://huggingface.co/$Repo/resolve/$Revision/$($file.Remote)"
    $part = "$path.part"
    Write-Host "GET   $($file.Local) <- $url"
    Invoke-WebRequest -Uri $url -OutFile $part -UseBasicParsing
    $actual = Get-Sha256 $part
    if ($actual -ne $file.Sha256) {
        Remove-Item -LiteralPath $part -Force
        throw "SHA-256 mismatch for $($file.Local): expected $($file.Sha256), got $actual"
    }
    Move-Item -LiteralPath $part -Destination $path -Force
    Write-Host "OK    $($file.Local) (SHA-256 verified)"
}
Write-Host "Model is ready in $Target"
