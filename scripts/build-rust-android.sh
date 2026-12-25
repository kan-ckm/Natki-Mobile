#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FFI_DIR="$ROOT_DIR/natki-ffi"
JNI_OUT="$ROOT_DIR/android/app/src/main/jniLibs"
KT_OUT="$ROOT_DIR/android/app/src/main/java"

ABIS=("arm64-v8a" "x86_64")
PROFILE="release"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --abi)
      IFS=',' read -r -a ABIS <<< "$2"
      shift 2
      ;;
    --debug)
      PROFILE="debug"
      shift
      ;;
    *)
      echo "Unknown option: $1" >&2
      echo "Usage: $0 [--abi arm64-v8a,x86_64] [--debug]" >&2
      exit 1
      ;;
  esac
done

if [[ -f "$HOME/.cargo/env" ]]; then
  # shellcheck disable=SC1091
  source "$HOME/.cargo/env"
fi

if ! command -v cargo-ndk >/dev/null 2>&1; then
  echo "cargo-ndk is not installed. Run: cargo install cargo-ndk" >&2
  exit 1
fi

mkdir -p "$JNI_OUT" "$KT_OUT"

NDK_ARGS=()
for abi in "${ABIS[@]}"; do
  NDK_ARGS+=("-t" "$abi")
done

BUILD_FLAG=()
if [[ "$PROFILE" == "release" ]]; then
  BUILD_FLAG+=("--release")
fi

echo "==> Building natki-ffi ($PROFILE) for ABIs: ${ABIS[*]}"
cargo ndk "${NDK_ARGS[@]}" -o "$JNI_OUT" build "${BUILD_FLAG[@]}" --manifest-path "$FFI_DIR/Cargo.toml"

FIRST_ABI="${ABIS[0]}"
SO_PATH="$JNI_OUT/$FIRST_ABI/libnatki_ffi.so"
if [[ ! -f "$SO_PATH" ]]; then
  echo "Expected shared library not found: $SO_PATH" >&2
  exit 1
fi

echo "==> Generating UniFFI Kotlin bindings from $SO_PATH"
(
  cd "$FFI_DIR"
  cargo run --bin uniffi-bindgen -- generate \
    --library "$SO_PATH" \
    --language kotlin \
    --out-dir "$KT_OUT"
)

echo "==> Done:"
find "$JNI_OUT" -name "*.so" -exec ls -lh {} +
find "$KT_OUT/uniffi" -name "*.kt" 2>/dev/null || true
