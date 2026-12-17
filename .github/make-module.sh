#!/usr/bin/env bash
# Usage: make-module.sh <apk> <zip> — the Magisk/KernelSU module that installs the APK as a privileged system app, so
# apps open growing out of their icon (issue 207). The allowlist is exactly the two privileged permissions below (issue 270):
# a privileged permission asked for without being allowlisted stops an enforcing phone from booting, so a new one is added
# here by hand, never in silence. Only an APK signed with the release key is bundled: .fdroid.yml's AllowedAPKSigningKeys,
# or the SHA-256 digest in GANIMEDE_CERT (the CI's APK has a debug key). Checked by e2e/module-check.sh.
set -euo pipefail
apk=$(realpath "$1") zip=$(realpath -m "$2")
pkg=org.ganimede.launcher
name=$(sed -n "s/^ *versionName '\(.*\)'$/\1/p" build.gradle)
code=$(sed -n "s/^ *versionCode \([0-9]*\)$/\1/p" build.gradle)
[ -n "$name" ] && [ -n "$code" ] || { echo "versionName or versionCode not found in build.gradle"; exit 1; }
tools=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
release=$(echo "${GANIMEDE_CERT:-$(sed -n 's/^AllowedAPKSigningKeys:[[:space:]]*//p' .fdroid.yml)}" | tr '[:upper:]' '[:lower:]')
cert=$("$(dirname "$0")/../tools/apk-cert.sh" "$tools/apksigner" "$apk")
[ -n "$release" ] && [ "$cert" = "$release" ] || { echo "$apk: certificate '$cert' is not the release key's '$release'"; exit 1; }
perms="android.permission.CONTROL_REMOTE_APP_TRANSITION_ANIMATIONS android.permission.START_TASKS_FROM_RECENTS"
asked=$("$tools/aapt2" dump permissions "$apk")
for p in $perms; do grep -q "name='$p'" <<<"$asked" || { echo "$apk does not ask for $p"; exit 1; }; done

dir=$(mktemp -d)
trap 'rm -rf "$dir"' EXIT
mkdir -p "$dir/system/priv-app/Ganimede" "$dir/system/etc/permissions" "$dir/META-INF/com/google/android"
cp "$apk" "$dir/system/priv-app/Ganimede/Ganimede.apk"
cat > "$dir/module.prop" <<EOF
id=ganimede
name=Ganimede Launcher (system app)
version=$name
versionCode=$code
author=Ganimede
description=Installs Ganimede as a privileged system app: on Android 15+ apps open growing out of their icon. Same signing key as the installed Ganimede only.
EOF
{
    echo '<?xml version="1.0" encoding="utf-8"?>'
    echo '<permissions>'
    echo "    <privapp-permissions package=\"$pkg\">"
    for p in $perms; do echo "        <permission name=\"$p\" />"; done
    echo '    </privapp-permissions>'
    echo '</permissions>'
} > "$dir/system/etc/permissions/privapp-permissions-$pkg.xml"
# Magisk's own installer does the work (util_functions.sh on the phone); KernelSU reads module.prop and system/ itself.
cat > "$dir/META-INF/com/google/android/update-binary" <<'EOF'
#!/sbin/sh
umask 022
ui_print() { echo "$1"; }
OUTFD=$2
ZIPFILE=$3
mount /data 2>/dev/null
[ -f /data/adb/magisk/util_functions.sh ] || { ui_print "Install this module from the Magisk or KernelSU app"; exit 1; }
. /data/adb/magisk/util_functions.sh
install_module
exit 0
EOF
echo '#MAGISK' > "$dir/META-INF/com/google/android/updater-script"
# Sourced by Magisk/KernelSU before system/ is mounted: when pm refuses the APK (another key than the installed copy, an older
# version, or anything else) the module stops there, showing pm's line and saying which, instead of hiding that copy and its
# data behind a system app; only another key's refusal says to uninstall.
cat > "$dir/customize.sh" <<'EOF'
ui_print "- Installing Ganimede / Installazione di Ganimede"
if ! out=$(pm install -r "$MODPATH/system/priv-app/Ganimede/Ganimede.apk" 2>&1); then
    ui_print "$out"
    case "$out" in
        *INSTALL_FAILED_VERSION_DOWNGRADE*) abort "! A newer Ganimede is installed: use a module of its version or newer / È installata una versione più recente di Ganimede: usa un modulo di quella versione o più nuovo" ;;
        *INSTALL_FAILED_UPDATE_INCOMPATIBLE*|*signatures*) abort "! Ganimede is installed with another signing key: uninstall it first / Ganimede installato con un'altra firma: disinstallalo prima" ;;
        *) abort "! Ganimede could not be installed, see the line above / Impossibile installare Ganimede, vedi la riga sopra" ;;
    esac
fi
EOF
rm -f "$zip"
(cd "$dir" && python3 -I -m zipfile -c "$zip" META-INF system module.prop customize.sh)
echo "$zip: $(echo $perms)"
