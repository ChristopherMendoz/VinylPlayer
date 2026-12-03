#!/usr/bin/env bash
# Builds the release APK and signs it with the release key, rotated from the key that signed every
# version up to 1.3.1 so those installs update in place. The keys live outside the repository.
#
#   VINYL_KEYS=/ruta/a/la/carpeta-de-firma scripts/sign-release.sh
set -euo pipefail
cd "$(dirname "$0")/.."

keys="${VINYL_KEYS:?Define VINYL_KEYS con la carpeta de las llaves}"
sdk="${ANDROID_HOME:-$HOME/Android/Sdk}"
tools="$sdk/build-tools/$(ls "$sdk/build-tools" | sort -V | tail -1)"
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk-amd64}"

./gradlew testDebugUnitTest assembleRelease --console=plain

out=app/build/outputs/apk/release/VinylPlayer.apk
"$tools/apksigner" sign \
    --ks "$keys/clave-anterior-debug.keystore" --ks-key-alias androiddebugkey --ks-pass pass:android \
    --next-signer \
    --ks "$keys/vinylplayer-release.jks" --ks-key-alias vinylplayer --ks-pass "file:$keys/contrasena.txt" \
    --lineage "$keys/vinylplayer.lineage" --rotation-min-sdk-version 28 \
    --out "$out" app/build/outputs/apk/release/app-release-unsigned.apk
"$tools/apksigner" verify --print-certs "$out"
echo "APK firmado: $out"
