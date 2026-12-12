#!/bin/sh
# Before a launcher tag, prove that its exact Suggestions link serves the matching official plugin.
# Usage: tools/fdroid/plugin-link-check.sh <signed launcher APK>
set -eu
launcher=${1:?usage: $0 <signed launcher APK>}
root=$(CDPATH= cd -- "$(dirname "$0")/../.." && pwd)
version=$(sed -n 's/.*PLUGIN_VERSION = "\([^"]*\)".*/\1/p' "$root/src/main/java/org/ganimede/launcher/core/SearchPlugin.java")
expected=$(sed -n 's/^AllowedAPKSigningKeys:[[:space:]]*//p' "$root/.fdroid.yml" | tr '[:upper:]' '[:lower:]')
[ -n "$version" ] || { echo "FAIL: no PLUGIN_VERSION in SearchPlugin.java" >&2; exit 1; }
[ -n "$expected" ] || { echo "FAIL: no AllowedAPKSigningKeys in .fdroid.yml" >&2; exit 1; }

tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
plugin="$tmp/Ganimede-Suggestions-$version.apk"
url="https://github.com/ganimede-launcher/ganimede-suggestions/releases/download/v$version/Ganimede-Suggestions-$version.apk"
if ! curl -fL --output "$plugin" "$url"; then
    echo "FAIL: plugin release v$version is not available at $url" >&2
    exit 1
fi

[ -f "$launcher" ] || { echo "FAIL: launcher APK not found: $launcher" >&2; exit 1; }
sdk=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-$(sed -n 's/^sdk.dir=//p' "$root/local.properties" 2>/dev/null || true)}}
apksigner=$(ls "$sdk"/build-tools/*/apksigner 2>/dev/null | sort -V | tail -1)
aapt2=$(ls "$sdk"/build-tools/*/aapt2 2>/dev/null | sort -V | tail -1)
[ -x "$apksigner" ] && [ -x "$aapt2" ] \
    || { echo "FAIL: no apksigner and aapt2 under '$sdk' (set ANDROID_HOME or ANDROID_SDK_ROOT)" >&2; exit 1; }

certificate() {
    "$apksigner" verify --print-certs "$1" \
        | sed -n 's/^Signer #1 certificate SHA-256 digest: //p' | tr '[:upper:]' '[:lower:]'
}
for apk in "$launcher" "$plugin"; do
    actual=$(certificate "$apk")
    [ "$actual" = "$expected" ] \
        || { echo "FAIL: $apk certificate is '$actual', expected '$expected'" >&2; exit 1; }
done

badging=$("$aapt2" dump badging "$plugin")
printf '%s\n' "$badging" | grep -q "^package: name='org.ganimede.suggestions'.*versionName='$version'" \
    || { echo "FAIL: plugin package or versionName does not match org.ganimede.suggestions $version" >&2; exit 1; }
manifest=$("$aapt2" dump xmltree "$plugin" --file AndroidManifest.xml)
printf '%s\n' "$manifest" | grep -q 'android:authorities.*="org.ganimede.suggestions"' \
    || { echo "FAIL: plugin has no provider with authority org.ganimede.suggestions" >&2; exit 1; }
echo "ok: plugin v$version matches the launcher signature, package, version and authority"
