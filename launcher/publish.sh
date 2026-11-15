#!/usr/bin/env bash
# Publishes the built launcher as a GitHub release that installed copies update from
# (Options > Updates): tag launcher-v$VERSION with dumbtv-home.apk and update.json, marked latest.
#   ./launcher/build.sh && ./launcher/publish.sh
# Bump VERSION, VERSION_CODE and VERSION_NAME in version.env first; this writes APK_SHA256,
# commits version.env, pushes the branch and tags that commit.
# The APK must be signed with release.keystore, the key the installed copies carry.
set -euo pipefail
cd "$(dirname "${BASH_SOURCE[0]}")"
REPO=borgesobruno/dumbtv

# shellcheck disable=SC1091
source version.env
APK=build/dumbtv-home.apk
[[ -f $APK ]] || { echo "error: $APK missing, run ./build.sh" >&2; exit 1; }
if command -v sha256sum >/dev/null; then sha=$(sha256sum "$APK" | awk '{print $1}')
else sha=$(shasum -a 256 "$APK" | awk '{print $1}'); fi

sed -i.bak "s/^APK_SHA256=.*/APK_SHA256=$sha/" version.env && rm -f version.env.bak
cp "$APK" "build/dumbtv-home-$VERSION.apk"
printf '{"versionCode": %s, "versionName": "%s", "sha256": "%s"}\n' \
  "$VERSION_CODE" "$VERSION_NAME" "$sha" > build/update.json

if ! git diff --quiet -- version.env; then
  git commit -q -m "launcher: release $VERSION_NAME" -- version.env
fi
git push -q origin HEAD
gh release create "launcher-v$VERSION" "$APK" build/update.json --repo "$REPO" --latest \
  --target "$(git rev-parse HEAD)" \
  --title "dumbtv home $VERSION_NAME" --notes "dumbtv home $VERSION_NAME. Installed copies pick it up from Options > Updates."
echo "published launcher-v$VERSION ($sha)"
