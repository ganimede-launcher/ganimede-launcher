#!/bin/sh
# Usage: tools/apk-cert.sh <apksigner> <apk> — the SHA-256 digest of the APK's signing certificate, lowercase; one line per
# distinct signer, none when unsigned. apksigner of build-tools 36 and before prints "Signer #1 certificate SHA-256 digest: …",
# of 37 (0.9) "V2 Signer: certificate SHA-256 digest: …", once per scheme (lot 270-267, defect 9).
"$1" verify --print-certs "$2" | sed -nE 's/^(Signer #1|V[0-9.]+ Signer:) certificate SHA-256 digest: //p' | tr '[:upper:]' '[:lower:]' | sort -u
