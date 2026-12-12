#!/bin/sh
# Release APK check (issue 272, CLAUDE.md rule 29): no META-INF/version-control-info.textproto. AGP writes the git
# revision there (or NO_VALID_GIT_FOUND), so F-Droid's build from the tag never matches the user's signed APK byte for byte.
# Also enforces the offline launcher and the Suggestions signature permission (issue 273).
# Usage: tools/fdroid/apk-check.sh <release apk>
set -eu
apk=${1:?usage: $0 <release apk>}
entries=$(unzip -Z1 "$apk") || { echo "FAIL: $apk is not a readable APK"; exit 1; }
if printf '%s\n' "$entries" | grep -qx 'META-INF/version-control-info.textproto'; then
    echo "FAIL: $apk contains META-INF/version-control-info.textproto (vcsInfo.include false in the release build type)"
    exit 1
fi
echo "ok: $apk has no META-INF/version-control-info.textproto"
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk.dir=//p' "$(dirname "$0")/../../local.properties" 2>/dev/null || true)}}
aapt2=$(ls "$sdk"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -1)
[ -x "$aapt2" ] || { echo "FAIL: no aapt2 under '$sdk' (set ANDROID_HOME or ANDROID_SDK_ROOT)" >&2; exit 1; }
permissions=$("$aapt2" dump permissions "$apk")
if printf '%s\n' "$permissions" | grep -q "uses-permission: name='android.permission.INTERNET'"; then
    echo "FAIL: $apk requests android.permission.INTERNET"; exit 1
fi
printf '%s\n' "$permissions" | grep -q "uses-permission: name='org.ganimede.suggestions.permission.USE'" \
    || { echo "FAIL: $apk does not request org.ganimede.suggestions.permission.USE"; exit 1; }
echo "ok: $apk stays offline and requests the Suggestions signature permission"
