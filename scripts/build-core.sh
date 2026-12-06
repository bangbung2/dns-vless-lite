#!/bin/sh
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
: "${ANDROID_NDK_HOME:?Set ANDROID_NDK_HOME to Android NDK 27.2.12479018}"
NDK_BIN="$ANDROID_NDK_HOME/toolchains/llvm/prebuilt/linux-x86_64/bin"
cd "$ROOT/core"
go test -race -timeout 90s ./...
GOOS=android GOARCH=arm64 CGO_ENABLED=1 CC="$NDK_BIN/aarch64-linux-android26-clang" go build -trimpath -buildmode=pie -ldflags='-s -w -extldflags=-Wl,-z,max-page-size=16384' -o "$ROOT/android/app/src/main/jniLibs/arm64-v8a/libdnsvless.so" ./cmd/dnsvless
GOOS=android GOARCH=arm GOARM=7 CGO_ENABLED=1 CC="$NDK_BIN/armv7a-linux-androideabi26-clang" go build -trimpath -buildmode=pie -ldflags='-s -w -extldflags=-Wl,-z,max-page-size=16384' -o "$ROOT/android/app/src/main/jniLibs/armeabi-v7a/libdnsvless.so" ./cmd/dnsvless
