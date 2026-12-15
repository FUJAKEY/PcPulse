#!/usr/bin/env bash
# Runs the Android client's JVM tests against a live dev agent (Linux build of the agent).
# Usage: tests/android_it.sh <config dir of the running dev agent, e.g. /tmp/pcpulse-home/PcPulse>
set -euo pipefail
CFG="${1:?config dir of dev agent}"
export PCPULSE_QR="$(python3 - "$CFG" <<'PY'
import json, sys, urllib.request, http.cookiejar
cfg = json.load(open(sys.argv[1] + "/instance.json"))
base = f"http://127.0.0.1:{cfg['port']}"
jar = http.cookiejar.CookieJar()
op = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
op.open(f"{base}/?k={cfg['key']}").read()
def call(path, data=None):
    r = urllib.request.Request(base + path, data=json.dumps(data).encode() if data is not None else None, method="POST" if data is not None else "GET", headers={"Content-Type": "application/json"})
    return json.load(op.open(r))
call("/ui/settings", {"requireApproval": False})   # tests cannot click "Allow" on the PC
print(call("/ui/state")["pairing"]["payload"])
PY
)"
cd "$(dirname "$0")/../android"
ANDROID_HOME="${ANDROID_HOME:-/opt/android-sdk}" gradle testDebugUnitTest --no-daemon -q --rerun-tasks
