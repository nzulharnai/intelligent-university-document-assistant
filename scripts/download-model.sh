#!/usr/bin/env sh
# Downloads the embedding model for semantic search (intfloat/multilingual-e5-small, ONNX) from Hugging Face
# into backend/models/multilingual-e5-small. A fixed revision and SHA-256 sums: the files are exactly the ones
# tested. A file already in place with the right sum is not downloaded again.
# Usage (from any folder): sh scripts/download-model.sh
set -eu

REPO='intfloat/multilingual-e5-small'
REVISION='614241f622f53c4eeff9890bdc4f31cfecc418b3'
# remote path | local name | sha256
FILES='onnx/model.onnx|model.onnx|ca456c06b3a9505ddfd9131408916dd79290368331e7d76bb621f1cba6bc8665
onnx/tokenizer.json|tokenizer.json|0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39'

TARGET="$(cd "$(dirname "$0")/.." && pwd)/backend/models/multilingual-e5-small"
mkdir -p "$TARGET"

sha256() {
    if command -v sha256sum >/dev/null 2>&1; then
        sha256sum "$1" | cut -d ' ' -f 1
    else
        shasum -a 256 "$1" | cut -d ' ' -f 1
    fi
}

echo "$FILES" | while IFS='|' read -r remote local expected; do
    path="$TARGET/$local"
    if [ -f "$path" ] && [ "$(sha256 "$path")" = "$expected" ]; then
        echo "OK    $local (already downloaded)"
        continue
    fi
    url="https://huggingface.co/$REPO/resolve/$REVISION/$remote"
    echo "GET   $local <- $url"
    curl -fL --retry 3 -o "$path.part" "$url"
    actual="$(sha256 "$path.part")"
    if [ "$actual" != "$expected" ]; then
        rm -f "$path.part"
        echo "SHA-256 mismatch for $local: expected $expected, got $actual" >&2
        exit 1
    fi
    mv -f "$path.part" "$path"
    echo "OK    $local (SHA-256 verified)"
done
echo "Model is ready in $TARGET"
