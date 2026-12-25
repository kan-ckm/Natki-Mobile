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
(
  cd "$FFI_DIR"
  cargo ndk "${NDK_ARGS[@]}" -o "$JNI_OUT" build "${BUILD_FLAG[@]}"
)

echo "==> Building host unstripped cdylib + uniffi-bindgen for Kotlin binding generation"
(
  cd "$FFI_DIR"
  cargo build --lib --bin uniffi-bindgen
  if [[ -f "target/debug/libnatki_ffi.so" ]]; then
    HOST_LIB="target/debug/libnatki_ffi.so"
  elif [[ -f "target/debug/libnatki_ffi.dylib" ]]; then
    HOST_LIB="target/debug/libnatki_ffi.dylib"
  else
    echo "Expected host library not found in $FFI_DIR/target/debug/" >&2
    exit 1
  fi
  echo "==> Generating UniFFI Kotlin bindings from $HOST_LIB"
  ./target/debug/uniffi-bindgen generate \
    --library "$HOST_LIB" \
    --language kotlin \
    --out-dir "$KT_OUT"
)

GENERATED_KT="$KT_OUT/uniffi/natki_ffi/natki_ffi.kt"
if [[ ! -s "$GENERATED_KT" ]]; then
  echo "Expected generated UniFFI Kotlin bindings missing or empty: $GENERATED_KT" >&2
  exit 1
fi

echo "==> Done:"
find "$JNI_OUT" -name "*.so" -exec ls -lh {} +
ls -lh "$GENERATED_KT"
