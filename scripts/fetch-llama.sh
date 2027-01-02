#!/usr/bin/env bash
# Fetches llama.cpp in the tested version into third_party/llama.cpp
set -euo pipefail
TAG=b12871
DIR="$(cd "$(dirname "$0")/.." && pwd)/third_party/llama.cpp"
if [ -d "$DIR/.git" ] || [ -L "$DIR" ]; then
  echo "llama.cpp is already there: $DIR"
  exit 0
fi
mkdir -p "$(dirname "$DIR")"
git clone --depth 1 --branch "$TAG" https://github.com/ggml-org/llama.cpp.git "$DIR"
