#!/usr/bin/env bash
# Build check, no emulator (issue 207): .github/make-module.sh on a built APK gives a Magisk/KernelSU module that
#  - allowlists exactly the two privileged permissions below (issue 270: a new privileged permission is never allowlisted
#    in silence), and the APK asks for no android.permission.* outside the two lists here (aapt2, not the manifest text: a
#    privileged permission missing from the allowlist stops an enforcing phone from booting),
#  - bundles only an APK signed with the release key, .fdroid.yml's AllowedAPKSigningKeys (issue 270); GANIMEDE_CERT names
#    another digest, so the CI's release APK, signed with a debug key, builds a module for the checks below,
#  - ships customize.sh, which installs the bundled APK with `pm install -r` and aborts when that fails, saying why: another
#    signing key or an older version (issue 270), never replacing the user's copy and its data; any other failure (no space,
#    a broken APK) shows pm's own line and never says "uninstall it first", which would lose the user's data (lot 270-267),
#  - has the layout Magisk and KernelSU read.
# Usage: e2e/module-check.sh [apk]   (default: the debug APK at the app root; needs ANDROID_HOME for aapt2 and apksigner)
HERE="$(cd "$(dirname "$0")/.." && pwd)"
APK=$(realpath "${1:-$HERE/Ganimede-Launcher-debug.apk}")
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
pkg=org.ganimede.launcher
tmp=$(mktemp -d); trap 'rm -rf "$tmp"' EXIT
apksigner=$(ls "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
# apksigner of build-tools 36 and before says "Signer #1 certificate SHA-256 digest: …", of 37 (0.9, the CI's) "V2 Signer:
# certificate SHA-256 digest: …", once per scheme (lot 270-267, defect 9): this check reads both, and make-module.sh must too
cert=$("$apksigner" verify --print-certs "$APK" | sed -nE 's/^(Signer #1|V[0-9.]+ Signer:) certificate SHA-256 digest: //p' | sort -u | tr '[:upper:]' '[:lower:]')
release=$(sed -n 's/^AllowedAPKSigningKeys:[[:space:]]*//p' "$HERE/.fdroid.yml" | tr '[:upper:]' '[:lower:]')
[ -n "$cert" ] && [ -n "$release" ] || { echo "FAIL: no certificate digest for $APK (apksigner) or no AllowedAPKSigningKeys in .fdroid.yml"; exit 1; }
(cd "$HERE" && GANIMEDE_CERT=$cert .github/make-module.sh "$APK" "$tmp/module.zip") >"$tmp/make.log" 2>&1 \
    || { echo "FAIL: make-module.sh stopped:"; cat "$tmp/make.log"; exit 1; }
bad=0

# The bundled APK is the release key's: another key's module is refused, saying so; by default the key is .fdroid.yml's.
other=$(printf '0%.0s' $(seq 64))
if (cd "$HERE" && GANIMEDE_CERT=$other .github/make-module.sh "$APK" "$tmp/other.zip") >"$tmp/other.log" 2>&1; then
     echo "FAIL: make-module.sh bundled an APK signed with $cert while the release key is $other"; bad=1
elif grep -qi certificate "$tmp/other.log"; then echo "ok: make-module.sh refuses an APK signed with another key, naming the certificate"
else echo "FAIL: make-module.sh stopped on another key's APK without naming the certificate:"; cat "$tmp/other.log"; bad=1; fi
if (cd "$HERE" && env -u GANIMEDE_CERT .github/make-module.sh "$APK" "$tmp/default.zip") >"$tmp/default.log" 2>&1; then made=yes; else made=no; fi
if [ "$cert" = "$release" ]; then want=yes; else want=no; fi
if [ "$made" = "$want" ]; then echo "ok: by default make-module.sh takes only .fdroid.yml's key (this APK's: $([ $want = yes ] && echo it is || echo it is not))"
else echo "FAIL: by default make-module.sh made a module: $made, for an APK signed with $cert, release key $release"; cat "$tmp/default.log"; bad=1; fi
mkdir "$tmp/z" && unzip -q "$tmp/module.zip" -d "$tmp/z"

for f in module.prop customize.sh system/priv-app/Ganimede/Ganimede.apk "system/etc/permissions/privapp-permissions-$pkg.xml" \
         META-INF/com/google/android/update-binary META-INF/com/google/android/updater-script; do
    if [ -f "$tmp/z/$f" ]; then echo "ok: the module has $f"; else echo "FAIL: the module has no $f"; bad=1; fi
done
if cmp -s "$APK" "$tmp/z/system/priv-app/Ganimede/Ganimede.apk"; then echo "ok: the bundled APK is the given one, byte for byte"
else echo "FAIL: system/priv-app/Ganimede/Ganimede.apk differs from $APK"; bad=1; fi

aapt2=$(ls "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)
asked=$("$aapt2" dump permissions "$APK" | sed -nE "s/^uses-permission(-sdk-23)?: name='(android\.permission\.[^']+)'.*/\2/p" | sort -u)
[ -n "$asked" ] || { echo "FAIL: aapt2 lists no android.permission.* in $APK"; exit 1; }
xml="$tmp/z/system/etc/permissions/privapp-permissions-$pkg.xml"
listed=$(grep -oE '<permission +name="[^"]+"' "$xml" 2>/dev/null | sed -E 's/.*name="([^"]+)"/\1/' | sort -u)
# The only privileged permissions (issue 207), and the ones the APK may ask besides: a new one fails here until it is put in
# one of the two lists, by someone who knows which it is.
privileged=$(printf '%s\n' android.permission.CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS android.permission.START_TASKS_FROM_RECENTS)
plain=$(printf '%s\n' android.permission.EXPAND_STATUS_BAR android.permission.POST_NOTIFICATIONS android.permission.READ_CALENDAR \
    android.permission.READ_CONTACTS android.permission.REQUEST_DELETE_PACKAGES)
if [ "$listed" = "$privileged" ]; then echo "ok: the allowlist is exactly the two privileged permissions"
else echo "FAIL: allowlist != the two privileged permissions (< privileged, > allowlisted):"
     diff <(echo "$privileged") <(echo "$listed") | grep '^[<>]'; bad=1; fi
unknown=$(comm -23 <(echo "$asked") <(printf '%s\n%s\n' "$privileged" "$plain" | sort -u))
if [ -z "$unknown" ]; then echo "ok: every android.permission.* the APK asks is a known privileged or plain one"
else echo "FAIL: the APK asks for permissions in neither list (privileged ones would stop an enforcing phone from booting): $(echo $unknown)"; bad=1; fi
grep -q "<privapp-permissions package=\"$pkg\">" "$xml" 2>/dev/null && echo "ok: the allowlist is for $pkg" \
    || { echo "FAIL: no <privapp-permissions package=\"$pkg\"> in the allowlist"; bad=1; }

# customize.sh as Magisk sources it (MODPATH, ui_print, abort), with pm answered here since there is no phone: stub forced.
# The stub logs its call to a file (customize.sh may read pm's output) and writes pm's failure line on stderr, as pm does.
cust() { # cust <pm exit code> [pm's failure line] -> "UI <line shown>", "pm <args>" and/or "ABORT <message>", one per line
    [ -f "$tmp/z/customize.sh" ] || return
    : >"$tmp/pm.log"
    MODPATH="$tmp/z" RC=$1 OUT=${2:-} LOG="$tmp/pm.log" sh -c 'ui_print() { echo "UI $*"; }; abort() { echo "ABORT $*"; exit 1; }
        pm() { echo "pm $*" >>"$LOG"; [ -z "$OUT" ] || echo "$OUT" >&2; return $RC; }; . "$MODPATH/customize.sh"' 2>&1
    cat "$tmp/pm.log"
}
refused=$(cust 1 "Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package org.ganimede.launcher signatures do not match newer version; ignoring!]")
older=$(cust 1 "Failure [INSTALL_FAILED_VERSION_DOWNGRADE: Downgrade detected: Update version code 20 is older than current 21]")
full=$(cust 1 "Failure [INSTALL_FAILED_INSUFFICIENT_STORAGE: Failed to override installation location]")
accepted=$(cust 0)
if grep -qE "^pm install -r .*/system/priv-app/Ganimede/Ganimede\.apk$" <<<"$refused"; then echo "ok: customize.sh runs pm install -r on the bundled APK"
else echo "FAIL: customize.sh does not run 'pm install -r \$MODPATH/system/priv-app/Ganimede/Ganimede.apk'; it did: ${refused:-nothing}"; bad=1; fi
if grep -q '^ABORT' <<<"$refused"; then echo "ok: customize.sh aborts when pm install fails (another signing key)"
else echo "FAIL: customize.sh goes on when pm install fails: the user's copy with another key would be replaced"; bad=1; fi
key=$(sed -n 's/^ABORT //p' <<<"$refused") down=$(sed -n 's/^ABORT //p' <<<"$older")
if grep -qi 'signing key' <<<"$key"; then echo "ok: another signing key: the abort says so"
else echo "FAIL: pm refused another signing key and the abort says: ${key:-nothing}"; bad=1; fi
if [ -n "$down" ] && ! grep -qi 'signing key\|firma' <<<"$down" && grep -qi 'version\|versione' <<<"$down"; then echo "ok: an older version: the abort says that, not the signature"
else echo "FAIL: pm refused an older version (INSTALL_FAILED_VERSION_DOWNGRADE) and the abort says: ${down:-nothing}"; bad=1; fi
nospace=$(sed -n 's/^ABORT //p' <<<"$full")
if [ -n "$nospace" ] && ! grep -qi 'signing key\|firma' <<<"$nospace" && grep -q '^\(UI\|ABORT\) .*INSTALL_FAILED_INSUFFICIENT_STORAGE' <<<"$full"
then echo "ok: no space: the abort shows pm's line and does not blame the signing key"
else echo "FAIL: pm failed for no space (INSTALL_FAILED_INSUFFICIENT_STORAGE): the abort must show pm's line and not say to uninstall; it showed: $(echo ${full:-nothing})"; bad=1; fi
if [ -n "$accepted" ] && ! grep -q '^ABORT' <<<"$accepted"; then echo "ok: customize.sh goes on when pm install succeeds"
else echo "FAIL: customize.sh with a successful pm install: ${accepted:-no customize.sh}"; bad=1; fi
exit $bad
