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

- First beta build powered by **natki-core v2.2.0** via UniFFI (\`natki-ffi\`)
- Kotlin + Jetpack Compose monochrome dark UI (Home, Search, Library, Settings, Mini Player & Now Playing sheet)
- Background playback via **AndroidX Media3** (\`MediaSessionService\`, Notification, lock screen & Bluetooth controls)
- Synced Lyrics panel (tap line to seek) and persistent local Liked songs / History / Playlists

### Install Notes
- Download \`Natki-Mobile-$TAG-arm64-v8a.apk\` for most modern Android phones (smaller download), or \`universal.apk\` if unsure.
- Beta builds without a release keystore are signed with a debug certificate for testing.
EOF

git tag -a "$TAG" -F "$NOTES_FILE"
git push origin "$BRANCH" "$TAG"

echo "==> Pushed $BRANCH and tag $TAG. GitHub Actions Release workflow will build and publish the APK."
