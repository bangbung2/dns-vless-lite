#!/bin/bash
# Builds the dnsvless Go core as an iOS arm64 binary for the app bundle.
# Requires: Go for macOS and Xcode (clang). Run on a macOS machine or GitHub Actions macos runner.
set -euo pipefail

GO_VERSION="1.26.2"
export GOROOT="$(go env GOROOT)"
export PATH="$GOROOT/bin:$PATH"

CORE_DIR="${1:-$(cd "$(dirname "$0")/../.." && pwd)/core}"
OUT_DIR="${2:-$(cd "$(dirname "$0")/.." && pwd)/DNSVLESSLite/dnsvless.arm64}"

if [ ! -d "$CORE_DIR" ]; then
  echo "Core dir tidak ada: $CORE_DIR"
  echo "Set argumen pertama ke path core/ (dari repo dns-vless-lite)."
  exit 1
fi

echo "Building dnsvless core for ios/arm64 from $CORE_DIR"
mkdir -p "$OUT_DIR"

cd "$CORE_DIR"

export CC="$(xcrun --find clang 2>/dev/null || echo clang)"
export CGO_ENABLED=1

GOOS=ios GOARCH=arm64 \
  go build -trimpath -ldflags='-s -w' \
  -o "$OUT_DIR/dnsvless" ./cmd/dnsvless

echo "Built: $OUT_DIR/dnsvless"
ls -lh "$OUT_DIR/dnsvless"
file "$OUT_DIR/dnsvless"
