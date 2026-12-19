#!/bin/bash
# When the emulator disappears, adb logcat waits for it even with -d (build 1017).
# The missing tests must fail the job before the outer timeout, even if adb hangs.
set -eu
cd "$(dirname "$0")/.." || exit 1
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

cat > "$tmp/adb" <<'ADB'
#!/bin/bash
echo "- waiting for device -" >&2
exec sleep 60
ADB
chmod +x "$tmp/adb"

status=0
output=$(PATH="$tmp:$PATH" timeout 12s scripts/checkInstrumentedTestsRan.sh "$tmp" 2>&1) || status=$?
if [ "$status" -ne 1 ] || ! grep -q 'no instrumented test ran' <<< "$output" \
    || ! grep -q 'waiting for device' <<< "$output"; then
    echo "Expected a test failure despite a stalled adb, got exit $status"
    echo "$output"
    exit 1
fi
