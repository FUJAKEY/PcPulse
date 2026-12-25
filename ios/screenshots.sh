#!/usr/bin/env bash
# Renders the app in the iOS Simulator with sample data (-demo) and saves PNG screenshots to ios/shots/.
# Needs a simulator build of the app: ios/build-test/Build/Products/Debug-iphonesimulator/PcPulse.app (made by `xcodebuild test`).
set -euo pipefail
cd "$(dirname "$0")"
APP="build-test/Build/Products/Debug-iphonesimulator/PcPulse.app"
[ -d "$APP" ] || { echo "simulator build not found"; exit 1; }
UDID=$(xcrun simctl list devices available | grep -E 'iPhone 1[5-9] Pro \(' | head -1 | sed -E 's/.*\(([0-9A-Fa-f-]{36})\).*/\1/')
[ -n "$UDID" ] || UDID=$(xcrun simctl list devices available | grep -m1 'iPhone' | sed -E 's/.*\(([0-9A-Fa-f-]{36})\).*/\1/')
echo "Simulator: $UDID"
xcrun simctl boot "$UDID" || true
xcrun simctl bootstatus "$UDID" -b >/dev/null 2>&1 || sleep 20
xcrun simctl status_bar "$UDID" override --time 9:41 --batteryState charged --batteryLevel 100 --wifiBars 3 --cellularBars 4 || true
xcrun simctl install "$UDID" "$APP"
mkdir -p shots
shot() { # name tab theme lang
  xcrun simctl terminate "$UDID" app.pcpulse.mobile >/dev/null 2>&1 || true
  xcrun simctl launch "$UDID" app.pcpulse.mobile -demo -tab "$2" -theme "$3" -lang "$4" ${5:-} >/dev/null
  sleep 9
  xcrun simctl io "$UDID" screenshot "shots/$1.png"
  echo "saved $1"
}
shot monitor 0 aurora en
shot tasks 1 aurora en
shot hardware 2 aurora en
shot control 3 aurora en
shot settings 4 aurora en
shot monitor-cyber 0 cyber en
shot monitor-light 0 light en
shot monitor-ru 0 ocean ru
shot laptop-nodriver 0 aurora en -nodriver
mkdir -p shots/crash
cp ~/Library/Logs/DiagnosticReports/*PcPulse* shots/crash/ 2>/dev/null || true
xcrun simctl spawn "$UDID" log show --last 15m --predicate 'process == "PcPulse"' --style compact 2>/dev/null | grep -iE "fatal|crash|terminat|exception|assert" | head -40 > shots/crash/log.txt || true
ls -lR shots
