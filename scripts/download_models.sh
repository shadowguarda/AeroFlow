#!/usr/bin/env bash
set -euo pipefail

# Downloads official Google MediaPipe float16 task bundles into app/src/main/assets/
# for 100% offline on-device Hand, Face/Head, and Pose Lite tracking.

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"
ASSETS_DIR="${REPO_ROOT}/app/src/main/assets"

HAND_URL="${HAND_LANDMARKER_URL:-https://storage.googleapis.com/mediapipe-models/hand_landmarker/hand_landmarker/float16/1/hand_landmarker.task}"
FACE_URL="${FACE_LANDMARKER_URL:-https://storage.googleapis.com/mediapipe-models/face_landmarker/face_landmarker/float16/1/face_landmarker.task}"
POSE_URL="${POSE_LANDMARKER_URL:-https://storage.googleapis.com/mediapipe-models/pose_landmarker/pose_landmarker_lite/float16/1/pose_landmarker_lite.task}"

mkdir -p "${ASSETS_DIR}"

download_model() {
    local filename="$1"
    local url="$2"
    local dest="${ASSETS_DIR}/${filename}"

    if [[ -s "${dest}" && "${FORCE_DOWNLOAD:-0}" != "1" ]]; then
        local size
        size="$(wc -c < "${dest}")"
        echo "[ok] ${filename} already present (${size} bytes)"
        return 0
    fi

    echo "[dl] Downloading ${filename} from:"
    echo "     ${url}"
    local tmp="${dest}.tmp"
    curl -fSL --retry 3 --retry-delay 2 -o "${tmp}" "${url}"

    if [[ ! -s "${tmp}" ]]; then
        echo "ERROR: Downloaded ${filename} is empty." >&2
        rm -f "${tmp}"
        exit 1
    fi

    mv "${tmp}" "${dest}"
    local size
    size="$(wc -c < "${dest}")"
    echo "[ok] Saved ${filename} (${size} bytes) to ${dest}"
}

download_model "hand_landmarker.task" "${HAND_URL}"
download_model "face_landmarker.task" "${FACE_URL}"
download_model "pose_landmarker_lite.task" "${POSE_URL}"

echo "All MediaPipe offline models verified in ${ASSETS_DIR}"
