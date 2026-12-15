#!/usr/bin/env bash
# Builds dist/PcPulse.exe (Windows x64) from Linux/macOS/Windows(git-bash).
# Requirements: Go >= 1.24, .NET SDK 8 (for the sensor helper), zip.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="${VERSION:-1.0.0}"
export DOTNET_CLI_TELEMETRY_OPTOUT=1 DOTNET_NOLOGO=1
command -v dotnet >/dev/null || export PATH="$PATH:/opt/dotnet"
if [ -z "${DOTNET_ROOT:-}" ]; then DOTNET_ROOT="$(dirname "$(readlink -f "$(command -v dotnet)")")"; fi
export DOTNET_ROOT

echo "==> sensor helper (C#, net472 + LibreHardwareMonitor)"
rm -rf "$ROOT/sensors/out" "$ROOT/sensors/obj" "$ROOT/sensors/bin"
dotnet publish "$ROOT/sensors/PcPulse.Sensors.csproj" -c Release -o "$ROOT/sensors/out" >/dev/null
rm -f "$ROOT/desktop/internal/metrics/sensors.zip"
(cd "$ROOT/sensors/out" && zip -q -9 "$ROOT/desktop/internal/metrics/sensors.zip" *.dll *.exe *.config)

echo "==> Windows resources (icon, manifest, version)"
cd "$ROOT/desktop"
GOWINRES="${GOWINRES:-$(go env GOPATH)/bin/go-winres}"
[ -x "$GOWINRES" ] || go install github.com/tc-hib/go-winres@latest
"$GOWINRES" make --arch amd64 --product-version "$VERSION.0" --file-version "$VERSION.0"

echo "==> tests"
go test ./...

echo "==> PcPulse.exe"
mkdir -p "$ROOT/dist"
GOOS=windows GOARCH=amd64 CGO_ENABLED=0 go build -trimpath -ldflags "-s -w -H=windowsgui -X main.version=$VERSION" -o "$ROOT/dist/PcPulse.exe" .
ls -la "$ROOT/dist/PcPulse.exe"
