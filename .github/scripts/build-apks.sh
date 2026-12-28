#!/bin/bash
# Builds the signed release APKs, one per processor type, into build/dist.
#
#   build-apks.sh VERSION
#   build-apks.sh --check    only checks that the signing key is there
#
# The key comes from VYOO_KEYSTORE_BASE64, VYOO_KEYSTORE_PASSWORD, VYOO_KEY_ALIAS and
# VYOO_KEY_PASSWORD.
set -euo pipefail

for name in VYOO_KEYSTORE_BASE64 VYOO_KEYSTORE_PASSWORD VYOO_KEY_ALIAS VYOO_KEY_PASSWORD; do
    if [ -z "${!name:-}" ]; then
        echo "$name is not set: releases need the signing key in the repository's secrets" >&2
        exit 1
    fi
done
[ "${1:?usage: build-apks.sh VERSION | --check}" != --check ] || exit 0
version=$1

VYOO_KEYSTORE_PATH=$(mktemp --suffix=.jks)
export VYOO_KEYSTORE_PATH
trap 'rm -f "$VYOO_KEYSTORE_PATH"' EXIT
base64 --decode <<<"$VYOO_KEYSTORE_BASE64" >"$VYOO_KEYSTORE_PATH"

# The configuration cache would keep the passwords on disk.
./gradlew --no-configuration-cache :app:assembleRelease

rm -rf build/dist
mkdir -p build/dist
apksigner=$(find "$ANDROID_HOME/build-tools" -name apksigner | sort -V | tail -n 1)
for abi in arm64-v8a armeabi-v7a x86_64; do
    apk=build/dist/vyoo-$version-$abi.apk
    cp "app/build/outputs/apk/release/app-$abi-release.apk" "$apk"
    "$apksigner" verify "$apk"
done
