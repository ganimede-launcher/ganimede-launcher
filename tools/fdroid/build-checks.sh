#!/bin/sh
# F-Droid's checks after the release build (issue 272, CLAUDE.md rule 29), one place for ci.yml and e2e.yml (rule 5):
# the release APK without version-control-info, then the store pages and no committed binary fixture. From app/.
set -e
cd "$(dirname "$0")/../.."
tools/fdroid/apk-check.sh Ganimede-Launcher-release.apk
python3 -I tools/fdroid/test_repo.py
