#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
RUST_DIR="$ROOT_DIR/rust-core"
JNILIBS_DIR="$ROOT_DIR/android-app/app/src/main/jniLibs"

ANDROID_SDK="${ANDROID_HOME:-/opt/android-sdk}"
NDK_DIR="$(find "$ANDROID_SDK/ndk" -maxdepth 1 -mindepth 1 -type d | sort -V | tail -n 1)"
if [[ -z "${NDK_DIR:-}" ]]; then
  echo "ERROR: Android NDK not found under $ANDROID_SDK/ndk" >&2
  exit 1
fi

HOST_TAG="linux-x86_64"
TOOLCHAIN="$NDK_DIR/toolchains/llvm/prebuilt/$HOST_TAG/bin"
API_LEVEL="${ANDROID_API_LEVEL:-24}"

echo "Using NDK: $NDK_DIR (API $API_LEVEL)"

build_target() {
  local RUST_TARGET="$1"
  local ABI="$2"
  local CLANG_PREFIX="$3"
  local CC="$TOOLCHAIN/${CLANG_PREFIX}${API_LEVEL}-clang"
  local AR="$TOOLCHAIN/llvm-ar"

  if [[ ! -x "$CC" ]]; then
    echo "ERROR: Clang linker not found: $CC" >&2
    exit 1
  fi

  local ENV_KEY
  ENV_KEY="$(echo "$RUST_TARGET" | tr '[:lower:]-' '[:upper:]_')"

  echo "==> Building velox_core for $ABI ($RUST_TARGET)..."
  env \
    "CC_${RUST_TARGET//-/_}=$CC" \
    "AR_${RUST_TARGET//-/_}=$AR" \
    "CARGO_TARGET_${ENV_KEY}_LINKER=$CC" \
    "CARGO_TARGET_${ENV_KEY}_AR=$AR" \
    cargo build --manifest-path "$RUST_DIR/Cargo.toml" --target "$RUST_TARGET" --release

  mkdir -p "$JNILIBS_DIR/$ABI"
  cp "$RUST_DIR/target/$RUST_TARGET/release/libvelox_core.so" "$JNILIBS_DIR/$ABI/libvelox_core.so"

  local SIZE
  SIZE="$(ls -lh "$JNILIBS_DIR/$ABI/libvelox_core.so" | awk '{print $5}')"
  echo "    Installed $ABI/libvelox_core.so ($SIZE)"
}

build_target "aarch64-linux-android"    "arm64-v8a"   "aarch64-linux-android"
build_target "armv7-linux-androideabi"  "armeabi-v7a" "armv7a-linux-androideabi"
build_target "x86_64-linux-android"     "x86_64"      "x86_64-linux-android"

echo "Done! All native Rust libraries built into $JNILIBS_DIR"
