#!/bin/bash
# The smoke test fails when the app crashes, and not when a part of the emulator does: its radio
# crashed in run 1094, and the app got the blame. This adb stands in for the emulator: it shows
# every text the smoke test waits for, and the crash log is the one each case gives.
set -eu
cd "$(dirname "$0")/.." || exit 1
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

cat > "$tmp/adb" <<'ADB'
#!/bin/bash
case "$*" in
    get-state) echo device ;;
    "logcat -d -b crash") printf '%s\n' "$CRASH_LOG" ;;
    "shell pidof"*) echo 1991 ;;
    "shell wm size") echo "Physical size: 1080x2400" ;;
    *uiautomator*)
        echo "<hierarchy>"
        for text in "Get started" "Start fresh" "Set currency" Next "Add accounts" \
            "Add categories" Skip Allow Home Accounts Cash "Add income" Enter; do
            echo "<node text=\"$text\" bounds=\"[0,0][100,100]\"/>"
        done
        ;;
esac
ADB
printf '#!/bin/bash\necho com.ivy.wallet.offline.debug\n' > "$tmp/aapt2"
chmod +x "$tmp/adb" "$tmp/aapt2"

# Runs the smoke test with $2 in the crash log, and expects its exit code to be $1.
expect() {
    local status=0 output
    output=$(PATH="$tmp:$PATH" AAPT2="$tmp/aapt2" CRASH_LOG=$2 scripts/smokeTestApks.sh app.apk 2>&1) || status=$?
    if [ "$status" -ne "$1" ]; then
        echo "Expected exit $1, got $status, with this crash log:"
        echo "$2"
        echo "$output"
        exit 1
    fi
}

expect 0 "F DEBUG   : Cmdline: /vendor/bin/hw/android.hardware.radio-service.ranchu"
expect 1 "E AndroidRuntime: Process: com.ivy.wallet.offline.debug, PID: 1991"
expect 1 "F DEBUG   : Cmdline: com.ivy.wallet.offline.debug"
