#!/usr/bin/env bash
# Signs the release APK, checks it, and writes the text of the release. For .github/workflows/release.yml.
#   release.sh version                    the version in the build file
#   release.sh sign <in> <out> <key>      <in> holds app-release-unsigned.apk
set -euo pipefail
cd "$(dirname "$0")/.."
# Of the key that signs all apps of this account. Android only installs an update whose certificate is the same.
CERT=126dca49cc7c189ebe09f9d6667fc1c390b0a7f60f9685f5a8d46f7cf65f3819
die() { echo "::error::$*" >&2; exit 1; }
field() { sed -nE "s/^ *$2 = \"?([^\"]+)\"?$/\1/p" "$1/build.gradle.kts"; }

VERSION=$(field app versionName)
CODE=$(field app versionCode)
[[ $VERSION =~ ^[0-9]+(\.[0-9]+)+$ && $CODE =~ ^[0-9]+$ ]] || die "no version can be read from app/build.gradle.kts"
NEWS=fastlane/metadata/android/en-US/changelogs/$CODE.txt
[ -s "$NEWS" ] || die "$NEWS is missing: it says what is new"

case ${1:-} in
  version) echo "$VERSION" ;;
  sign)
    IN=$2 OUT=$3 KEY=$4
    TOOLS=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -n 1)
    mkdir -p "$OUT"
    name=maverick-$VERSION.apk
    # The password is the one of every debug key. What must stay secret is the file.
    "$TOOLS/apksigner" sign --ks "$KEY" --ks-pass pass:android --out "$OUT/$name" "$IN/app-release-unsigned.apk" ||
      die "signing failed: is the secret RELEASE_KEY the whole text of the key?"
    rm -f "$OUT/$name.idsig"
    found=$("$TOOLS/apksigner" verify --print-certs "$OUT/$name" | sed -nE 's/.*certificate SHA-256 digest: ([0-9a-f]{64})$/\1/p' | sort -u)
    [ "$found" = $CERT ] || die "$name is signed with another key than the other apps, so later updates could not be installed over it"
    badge=$("$TOOLS/aapt2" dump badging "$OUT/$name" | sed -n 1p)
    [[ $badge == *"versionCode='$CODE' versionName='$VERSION'"* ]] || die "$name is not version $VERSION: $badge"
    cat "$NEWS" - >"$OUT/notes.md" <<END

**To install** (Android 8.0 or later): download \`$name\` below, open it, and allow the browser to install apps if Android asks.

A copy installed from a test build has another key. Uninstall it first. Its films go with it, so save them to the gallery before.

The gimbal control is not official: DJI has no SDK for the Osmo Mobile 3. Run "Check the gimbal" in the app before the first film.

No ads, accounts or tracking.
END
    echo "the APK of $VERSION ($CODE) is signed"
    ;;
  *) die "release.sh version | sign <in> <out> <key>" ;;
esac
