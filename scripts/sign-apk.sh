#!/usr/bin/env bash
set -euo pipefail

if [[ $# -ne 3 ]]; then
    printf 'Usage: %s UNSIGNED_APK SIGNED_APK KEYSTORE\n' "$0" >&2
    exit 2
fi

sdk="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
: "${sdk:?Set ANDROID_HOME or ANDROID_SDK_ROOT}"
: "${PODCHARGE_KEY_ALIAS:?Set the APK signing alias}"
: "${PODCHARGE_KEYSTORE_PASSWORD:?Set the APK signing keystore password}"
: "${PODCHARGE_KEY_PASSWORD:?Set the APK signing key password}"

apksigner="$sdk/build-tools/35.0.0/apksigner"
"$apksigner" sign \
    --ks "$3" \
    --ks-key-alias "$PODCHARGE_KEY_ALIAS" \
    --ks-pass env:PODCHARGE_KEYSTORE_PASSWORD \
    --key-pass env:PODCHARGE_KEY_PASSWORD \
    --v4-signing-enabled false \
    --out "$2" "$1"
"$apksigner" verify --verbose "$2"
