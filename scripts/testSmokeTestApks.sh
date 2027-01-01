#!/bin/bash
# The smoke test fails when the app crashes, and not when a part of the emulator does: its radio
# crashed in run 1094, and the app got the blame. This adb stands in for the emulator: it shows
# every text the smoke test waits for, and the crash log is the one each case gives. It fails too when
# the process that reads notifications can go online, or an expense added leaves Home's balance as it
# was: here the last Add on screen is the button, and the expense's own row always reads -7.00.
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
    *:reader*status*) echo "Groups: $READER_GROUPS" ;;
    *status*) echo "Groups: 3003 9997" ;;
    "shell input tap 250 250") echo "$NEW_BALANCE" > "$0.balance" ;;
    "shell wm size") echo "Physical size: 1080x2400" ;;
    *uiautomator*)
        echo "<hierarchy>"
        for text in "Get started" "Start fresh" "Set currency" Next "Add accounts" \
            "Add categories" Skip Allow Home Accounts Cash "Add income" Enter "Quick access" Settings \
            "Money and dates" "Payments from notifications" "Choose apps" "Another app" Calendar \
            "Continue with 1 app" "Listening&#10;Nothing heard from your apps yet" "Try it" \
            "It works: Nivy read 1" 7 Add "-7.00 USD"; do
            echo "<node text=\"$text\" bounds=\"[0,0][100,100]\"/>"
        done
        echo "<node text=\"Add\" bounds=\"[200,200][300,300]\"/>"
        balance=$(cat "$0.balance" 2>/dev/null || echo 0.00)
        echo "<node text=\"Active balance\"/><node text=\"\"><node text=\"$balance USD\"/></node>"
        ;;
esac
ADB
printf '#!/bin/bash\necho com.ivy.wallet.offline.debug\n' > "$tmp/aapt2"
chmod +x "$tmp/adb" "$tmp/aapt2"

# Runs the smoke test with $2 in the crash log, and expects its exit code to be $1. The process that
# reads notifications is in the groups $3, and adding an expense makes the balance $4.
expect() {
    local status=0 output
    rm -f "$tmp/adb.balance"
    output=$(PATH="$tmp:$PATH" AAPT2="$tmp/aapt2" CRASH_LOG=$2 READER_GROUPS=${3:-9997} \
        NEW_BALANCE=${4:--7.00} scripts/smokeTestApks.sh app.apk 2>&1) || status=$?
    if [ "$status" -ne "$1" ]; then
        echo "Expected exit $1, got $status, the reader in ${3:-9997}, the balance ${4:--7.00}, with this crash log:"
        echo "$2"
        echo "$output"
        exit 1
    fi
}

expect 0 "F DEBUG   : Cmdline: /vendor/bin/hw/android.hardware.radio-service.ranchu"
expect 1 "E AndroidRuntime: Process: com.ivy.wallet.offline.debug, PID: 1991"
expect 1 "F DEBUG   : Cmdline: com.ivy.wallet.offline.debug"
expect 1 "" "3003 9997"
expect 1 "" 9997 0.00
