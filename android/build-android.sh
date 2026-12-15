#!/usr/bin/env bash
# Builds the universal release APK (all ABIs, no native code of our own) into ../dist/PcPulse.apk
# Requires: JDK 17+, Android SDK (ANDROID_HOME), gradle (or ./gradlew).
# A release keystore is created on first run (android/pcpulse-release.jks + keystore.properties, both git-ignored).
set -euo pipefail
cd "$(dirname "$0")"
export ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}"
if [ ! -f keystore.properties ]; then
  PW="$(head -c 24 /dev/urandom | base64 | tr -dc 'A-Za-z0-9' | head -c 20)"
  keytool -genkeypair -keystore pcpulse-release.jks -alias pcpulse -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$PW" -keypass "$PW" -dname "CN=PcPulse, O=PcPulse"
  printf 'storeFile=pcpulse-release.jks\nstorePassword=%s\nkeyAlias=pcpulse\nkeyPassword=%s\n' "$PW" "$PW" > keystore.properties
  echo "Created a new signing key. Back up pcpulse-release.jks + keystore.properties: updates must be signed with the same key."
fi
GRADLE="gradle"; [ -x ./gradlew ] && GRADLE="./gradlew"
$GRADLE assembleRelease --no-daemon
mkdir -p ../dist
cp app/build/outputs/apk/release/app-release.apk ../dist/PcPulse.apk
echo "-> dist/PcPulse.apk"
