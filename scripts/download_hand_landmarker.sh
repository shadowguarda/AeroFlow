#!/usr/bin/env bash
set -euo pipefail

# Kept for backward compatibility; downloads all offline MediaPipe float16 models.
SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
exec "${SCRIPT_DIR}/download_models.sh"
