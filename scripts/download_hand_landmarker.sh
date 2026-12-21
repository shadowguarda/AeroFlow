#!/usr/bin/env bash
set -euo pipefail

# Downloads the official MediaPipe Hand Landmarker float16 task bundle into
# app/src/main/assets/hand_landmarker.task for offline on-device inference.

MODEL_URL="${HAND_LANDMARKER_URL:-https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task}"
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ASSETS_DIR="${REPO_ROOT}/app/src/main/assets"
DEST_FILE="${ASSETS_DIR}/hand_landmarker.task"

mkdir -p "${ASSETS_DIR}"

if [[ -s "${DEST_FILE}" && "${FORCE_DOWNLOAD:-0}" != "1" ]]; then
    SIZE="$(wc -c < "${DEST_FILE}")"
    echo "hand_landmarker.task already present (${SIZE} bytes) at ${DEST_FILE}"
    exit 0
fi

echo "Downloading hand_landmarker.task from:"
echo "  ${MODEL_URL}"
TMP_FILE="${DEST_FILE}.tmp"
curl -fSL --retry 3 --retry-delay 2 -o "${TMP_FILE}" "${MODEL_URL}"

if [[ ! -s "${TMP_FILE}" ]]; then
    echo "ERROR: Downloaded file is empty." >&2
    rm -f "${TMP_FILE}"
    exit 1
fi

mv "${TMP_FILE}" "${DEST_FILE}"
SIZE="$(wc -c < "${DEST_FILE}")"
echo "Successfully saved hand_landmarker.task (${SIZE} bytes) to ${DEST_FILE}"
