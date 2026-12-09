#!/usr/bin/env bash
# Prebuilds the Go core (mihomo + core/src/main/golang) for arm64-v8a and writes:
#   core/src/main/jniLibs/arm64-v8a/libclash.so   the library, packaged into the APK as is
#   core/src/main/cpp/libclash.h                  its cgo header, used by the JNI bridge
#   core/src/main/cpp/version.h                   the core version shown in the app
#
# The Gradle build only links and packages these files: the PICO Vibe Lab cloud packager runs
# Gradle alone (no Go, no git). Run this script after changing anything under
# core/src/main/golang or core/src/foss/golang (the mihomo submodule included), and commit the
# three outputs with that change.
#
# Requirements: Go, the mihomo submodule (git submodule update --init), and the NDK below.
# The build flags are those of the com.github.kr328.golang Gradle plugin that
# ClashMetaForAndroid uses for its release builds.
set -euo pipefail

NDK_VERSION=27.2.12479018 # keep in sync with ndkVersion in the root build.gradle.kts
API_LEVEL=35              # keep in sync with minSdk in the root build.gradle.kts
TAGS=foss,with_gvisor,cmfa

CORE=$(cd "$(dirname "$0")" && pwd)
ROOT=$(dirname "$CORE")
MIHOMO=$CORE/src/foss/golang/clash

SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$HOME/Library/Android/sdk}}
# Always the pinned NDK (a Gradle build installs it), not whatever ANDROID_NDK_HOME points to.
NDK=$SDK/ndk/$NDK_VERSION
case "$(uname -s)" in
    Darwin) HOST=darwin-x86_64 ;;
    Linux) HOST=linux-x86_64 ;;
    *) echo "Unsupported host: $(uname -s)" >&2; exit 1 ;;
esac
CC=$NDK/toolchains/llvm/prebuilt/$HOST/bin/aarch64-linux-android$API_LEVEL-clang
if [ ! -x "$CC" ]; then
    echo "NDK $NDK_VERSION not found ($CC). Any Gradle build of this project installs it." >&2
    exit 1
fi
if [ ! -f "$MIHOMO/go.mod" ]; then
    echo "The mihomo submodule is missing: run git submodule update --init" >&2
    exit 1
fi

# Go 1.23 and later use pidfd, which Android's seccomp policy can reject with a crash.
GO_VERSION=$(go env GOVERSION)
GO_MINOR=$(echo "$GO_VERSION" | sed -E 's/^go1\.([0-9]+).*/\1/')
if [ "$GO_MINOR" -ge 23 ] && ! grep -q 'GOOS == "android"' "$(go env GOROOT)/src/os/pidfd_linux.go"; then
    echo "$GO_VERSION needs patches/go/disable_pidfd_on_android.patch applied to $(go env GOROOT)" >&2
    exit 1
fi

OUT=$(mktemp -d)
trap 'rm -rf "$OUT"' EXIT

echo "Building libclash.so with $GO_VERSION, NDK $NDK_VERSION, tags $TAGS"
(
    cd "$CORE/src/foss/golang"
    GOOS=android GOARCH=arm64 CGO_ENABLED=1 CC="$CC" CFLAGS="-O3 -Werror" \
        go build -buildmode=c-shared -trimpath -tags "$TAGS" -ldflags "-s -w" \
        -o "$OUT/libclash.so" cfa/native
)

if ! file "$OUT/libclash.so" | grep -q "ELF 64-bit LSB shared object, ARM aarch64"; then
    echo "Unexpected output: $(file "$OUT/libclash.so")" >&2
    exit 1
fi

# Same format as before: <mihomo branch>_<mihomo commit>_<yymmdd>.
BRANCH=$(git -C "$ROOT" config -f .gitmodules submodule.clash-foss.branch)
COMMIT=$(git -C "$MIHOMO" rev-parse --short=7 HEAD)
VERSION="${BRANCH}_${COMMIT}_$(date +%y%m%d)"

mkdir -p "$CORE/src/main/jniLibs/arm64-v8a"
cp "$OUT/libclash.so" "$CORE/src/main/jniLibs/arm64-v8a/libclash.so"
cp "$OUT/libclash.h" "$CORE/src/main/cpp/libclash.h"
{
    echo "// Written by core/build-libclash.sh ($GO_VERSION, NDK $NDK_VERSION). Do not edit."
    sed "s/@GIT_VERSION@/$VERSION/" "$CORE/src/main/cpp/version.h.in"
} > "$CORE/src/main/cpp/version.h"

echo "Core version: $VERSION"
ls -l "$CORE/src/main/jniLibs/arm64-v8a/libclash.so"
shasum -a 256 "$CORE/src/main/jniLibs/arm64-v8a/libclash.so"
