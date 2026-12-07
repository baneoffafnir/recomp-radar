#!/usr/bin/env bash
# Builds Emu Radar and publishes it on GitHub, where Obtainium picks it up.
#
#   ./release.sh              signed release APK in out/
#   ./release.sh install      the same, then installs it with adb
#   ./release.sh release      publishes out/emu-radar-<VERSION>.apk as release v<VERSION> (marked latest)
#   ./release.sh prerelease   dev build of the next version: v<VERSION>-dev.N (N counts up), published as a
#                             GitHub pre-release from the current, pushed commit. Obtainium only offers it
#                             with "Include prereleases" switched on.
#
# Signing key, its password and the GitHub token live outside the repo, in $RADAR_SECRETS
# (default ~/.local/share/recomp-radar): key.p12, pass, github-token, github-repo (owner/name).
set -euo pipefail
cd "$(dirname "$(readlink -f "$0")")"

SECRETS="${RADAR_SECRETS:-$HOME/.local/share/recomp-radar}"
export JAVA_HOME="${RADAR_JDK:-${JAVA_HOME:-$HOME/Android/jdk21}}"
export PATH="$JAVA_HOME/bin:$PATH"
MODE="${1:-}"
VERSION="$(tr -d '[:space:]' < VERSION)"
REPO="$(cat "$SECRETS/github-repo" 2>/dev/null || true)"

case "$MODE" in ""|install|release|prerelease) ;; *) echo "usage: $0 [install|release|prerelease]"; exit 2 ;; esac
[ -s "$SECRETS/key.p12" ] && [ -s "$SECRETS/pass" ] || { echo "Missing signing key in $SECRETS (key.p12 + pass)."; exit 1; }

if [ "$MODE" = release ] || [ "$MODE" = prerelease ]; then
  [[ "$REPO" =~ ^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$ ]] && [ -s "$SECRETS/github-token" ] \
    || { echo "Missing $SECRETS/github-repo or $SECRETS/github-token."; exit 1; }
  [ -z "$(git status --porcelain)" ] || { echo "Commit your changes first: releases are built from a clean tree."; exit 1; }
  git fetch -q origin
  [ -n "$(git branch -r --contains HEAD)" ] || { echo "Push first: the release points at the current commit."; exit 1; }
fi

if [ "$MODE" = prerelease ]; then
  N=1
  while git ls-remote --exit-code --tags origin "refs/tags/v$VERSION-dev.$N" >/dev/null 2>&1; do N=$((N + 1)); done
  VERSION="$VERSION-dev.$N"   # also the APK's version name, so Obtainium can tell what is installed
fi

./gradlew --console=plain -q :app:assembleRelease -PversionName="$VERSION" -PsigningDir="$SECRETS"
mkdir -p out
APK="out/emu-radar-$VERSION.apk"
cp app/build/outputs/apk/release/app-release.apk "$APK"
echo "Built $APK ($(du -h "$APK" | cut -f1))"

if [ "$MODE" = install ]; then
  "${ANDROID_HOME:-$HOME/Android/Sdk}/platform-tools/adb" install -r "$APK"
  exit 0
fi
[ "$MODE" = release ] || [ "$MODE" = prerelease ] || exit 0

# The token goes to curl on stdin: it never shows up in the process list.
ghapi() { printf 'Authorization: Bearer %s\n' "$(tr -d '\n' < "$SECRETS/github-token")" | curl -fsS -H @- -H 'Accept: application/vnd.github+json' "$@"; }
json() { python3 -I -c 'import json,sys; print(json.dumps(sys.stdin.read().strip()))'; }

TAG="v$VERSION"
if ghapi "https://api.github.com/repos/$REPO/releases/tags/$TAG" >/dev/null 2>&1; then
  echo "Release $TAG already exists: bump VERSION first."; exit 1
fi

if [ "$MODE" = prerelease ]; then
  PRE=true; LATEST=false
  NOTES="$(printf 'Dev build %s (pre-release, %s) for testing.\n\n%s' "$VERSION" "$(git rev-parse --short HEAD)" "$(git log -1 --pretty=%B)" | json)"
else
  PRE=false; LATEST=true
  # Release notes: docs/release-notes/<version>.md if present, else the last commit message.
  if [ -s "docs/release-notes/$VERSION.md" ]; then NOTES="$(json < "docs/release-notes/$VERSION.md")"
  else NOTES="$(git log -1 --pretty=%B | json)"; fi
fi

# Created as a draft first, so the release only becomes visible once the APK is attached.
ID="$(ghapi -X POST "https://api.github.com/repos/$REPO/releases" \
  -d "{\"tag_name\":\"$TAG\",\"target_commitish\":\"$(git rev-parse HEAD)\",\"name\":\"Emu Radar $VERSION\",\"body\":$NOTES,\"draft\":true,\"prerelease\":$PRE}" \
  | python3 -I -c 'import json,sys; print(json.load(sys.stdin)["id"])')"
ghapi -H 'Content-Type: application/vnd.android.package-archive' --data-binary @"$APK" \
  "https://uploads.github.com/repos/$REPO/releases/$ID/assets?name=emu-radar-$VERSION.apk" >/dev/null
git archive --format=zip --prefix="emu-radar-$VERSION/" -o "out/emu-radar-$VERSION-source.zip" HEAD
ghapi -H 'Content-Type: application/zip' --data-binary @"out/emu-radar-$VERSION-source.zip" \
  "https://uploads.github.com/repos/$REPO/releases/$ID/assets?name=emu-radar-$VERSION-source.zip" >/dev/null
ghapi -X PATCH "https://api.github.com/repos/$REPO/releases/$ID" -d "{\"draft\":false,\"make_latest\":\"$LATEST\"}" >/dev/null
echo "Published: https://github.com/$REPO/releases/tag/$TAG"
