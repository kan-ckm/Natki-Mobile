#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FFI_DIR="$ROOT_DIR/natki-ffi"
ANDROID_DIR="$ROOT_DIR/android"

if [[ -f "$HOME/.cargo/env" ]]; then
  # shellcheck disable=SC1091
  source "$HOME/.cargo/env"
fi

echo "==> [1/2] Checking & testing natki-ffi (Rust, -D warnings)"
RUSTFLAGS="-D warnings" cargo check --manifest-path "$FFI_DIR/Cargo.toml"
cargo test --manifest-path "$FFI_DIR/Cargo.toml"

echo "==> [2/2] Checking Android Gradle project"
if [[ -n "${ANDROID_HOME:-}" || -n "${ANDROID_SDK_ROOT:-}" ]]; then
  GRADLE_BIN=""
  if [[ -x "$ANDROID_DIR/gradlew" ]]; then
    GRADLE_BIN="$ANDROID_DIR/gradlew"
  elif command -v gradle >/dev/null 2>&1; then
    GRADLE_BIN="gradle"
  fi

  if [[ -n "$GRADLE_BIN" ]]; then
    (
      cd "$ANDROID_DIR"
      "$GRADLE_BIN" testDebugUnitTest assembleDebug
    )
  else
    echo "Skipped Gradle check: neither android/gradlew nor gradle found in PATH."
  fi
else
  echo "Skipped Gradle check: ANDROID_HOME / ANDROID_SDK_ROOT is not set on this machine."
  echo "CI (GitHub Actions) will build & verify the Android APK automatically on push."
fi

echo "==> All available checks passed."
