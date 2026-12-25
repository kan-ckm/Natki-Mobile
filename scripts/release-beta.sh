#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
TAG="${1:-beta-0.1}"

cd "$ROOT_DIR"

if [[ -n "$(git status --porcelain)" ]]; then
  echo "Working tree is not clean. Commit or stash changes before releasing $TAG." >&2
  exit 1
fi

if git rev-parse "$TAG" >/dev/null 2>&1; then
  echo "Tag $TAG already exists locally." >&2
  exit 1
fi

"$ROOT_DIR/scripts/check.sh"

BRANCH="$(git branch --show-current)"
NOTES_FILE="$(mktemp)"
trap 'rm -f "$NOTES_FILE"' EXIT

cat > "$NOTES_FILE" <<EOF
## Natki Mobile $TAG

- In-app GitHub Releases auto-updater (Settings → Updates + automatic check on launch, beta/stable toggle, ABI auto-selection, SHA-256 verification, 1-tap install)
- Signed with the permanent Natki Mobile release keystore so future updates install in-place without losing local data
- Powered by **natki-core v2.2.0** via UniFFI (\`natki-ffi\`), Jetpack Compose monochrome UI, and **AndroidX Media3** background playback

### Install Notes
- Download \`Natki-Mobile-$TAG-arm64-v8a.apk\` for most modern Android phones (smaller download), or \`universal.apk\` if unsure.
- If upgrading from \`beta-0.1\` (debug-signed), uninstall \`beta-0.1\` once before installing \`$TAG\`. From \`$TAG\` onward, in-app updates install seamlessly over the existing app.
EOF

git tag -a "$TAG" -F "$NOTES_FILE"
git push origin "$BRANCH" "$TAG"

echo "==> Pushed $BRANCH and tag $TAG. GitHub Actions Release workflow will build and publish the APK."
