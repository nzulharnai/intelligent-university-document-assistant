#!/bin/sh
# Container start: makes sure the semantic-search model is in the "models" volume, then runs the backend.
# The model (intfloat/multilingual-e5-small, ONNX, ~470 MB) is downloaded once, at a fixed revision, and every file is
# checked against its SHA-256 (same files and sums as scripts/download-model.sh). If the download fails, the backend
# still starts: without the model files it searches by words only (full-text search), and the next start tries again.
set -u

MODEL_DIR="${EMBEDDING_MODEL_DIR:-/app/models/multilingual-e5-small}"
REPO='intfloat/multilingual-e5-small'
REVISION='614241f622f53c4eeff9890bdc4f31cfecc418b3'
# remote path | local name | sha256
FILES='onnx/model.onnx|model.onnx|ca456c06b3a9505ddfd9131408916dd79290368331e7d76bb621f1cba6bc8665
onnx/tokenizer.json|tokenizer.json|0b44a9d7b51c3c62626640cda0e2c2f70fdacdc25bbbd68038369d14ebdf4c39'

log() { echo "[entrypoint] $*"; }

sha256() { sha256sum "$1" | cut -d ' ' -f 1; }

# 0 = every file is in place with the right sum. A wrong file is removed, so the backend never loads it.
download_model() {
    mkdir -p "$MODEL_DIR" || return 1
    failed=0
    for entry in $FILES; do
        remote="${entry%%|*}"
        rest="${entry#*|}"
        name="${rest%%|*}"
        expected="${rest#*|}"
        path="$MODEL_DIR/$name"
        if [ -f "$path" ] && [ "$(sha256 "$path")" = "$expected" ]; then
            continue
        fi
        rm -f "$path"
        url="https://huggingface.co/$REPO/resolve/$REVISION/$remote"
        log "downloading $name <- $url"
        if ! curl -fsSL --retry 3 --connect-timeout 20 --max-time 1800 -o "$path.part" "$url"; then
            log "download of $name failed"
            rm -f "$path.part"
            failed=1
            continue
        fi
        actual="$(sha256 "$path.part")"
        if [ "$actual" != "$expected" ]; then
            log "SHA-256 mismatch for $name: expected $expected, got $actual"
            rm -f "$path.part"
            failed=1
            continue
        fi
        mv -f "$path.part" "$path"
        log "$name ready (SHA-256 verified)"
    done
    return $failed
}

if [ "${EMBEDDING_ENABLED:-true}" = "false" ]; then
    log "semantic search is off (EMBEDDING_ENABLED=false)"
elif download_model; then
    log "semantic search model is ready in $MODEL_DIR"
else
    # Keep only complete, verified files: a half model must not be loaded.
    for entry in $FILES; do
        rest="${entry#*|}"
        rm -f "$MODEL_DIR/${rest%%|*}"
    done
    log "WARNING: the model is not available; the site works with full-text search only (retried at next start)"
fi

# shellcheck disable=SC2086
exec java $JAVA_OPTS -jar /app/app.jar "$@"
