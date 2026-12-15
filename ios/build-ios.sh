#!/usr/bin/env bash
# Builds an UNSIGNED PcPulse.ipa (for sideloading with AltStore / Sideloadly / TrollStore, which re-sign it).
# Needs macOS with Xcode. Usage: VERSION=1.2.3 VERSION_CODE=10203 ./build-ios.sh
set -euo pipefail
cd "$(dirname "$0")"
VERSION="${VERSION:-1.0.0}"
CODE="${VERSION_CODE:-1}"

command -v xcodegen >/dev/null || brew install xcodegen   # CI puts a prebuilt xcodegen on PATH
python3 gen_strings.py
xcodegen generate

xcodebuild -project PcPulse.xcodeproj -scheme PcPulse -configuration Release \
  -sdk iphoneos -destination 'generic/platform=iOS' -derivedDataPath build \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO CODE_SIGN_IDENTITY="" \
  MARKETING_VERSION="$VERSION" CURRENT_PROJECT_VERSION="$CODE" \
  build

APP="build/Build/Products/Release-iphoneos/PcPulse.app"
[ -d "$APP" ] || { echo "PcPulse.app not found"; exit 1; }
rm -rf out && mkdir -p out/Payload
cp -R "$APP" out/Payload/
(cd out && zip -qry PcPulse.ipa Payload && rm -rf Payload)
ls -l out/PcPulse.ipa
