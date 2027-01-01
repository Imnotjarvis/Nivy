#!/bin/bash
# Installs each APK on the connected device/emulator as a fresh install and goes through it as a
# new user does: from the welcome screen through every onboarding step (Get started, Start fresh,
# the currency, skipping accounts and categories, which adds the starter ones) to Home,
# allowing the notifications Home asks for. From there it opens Cash's page, from Accounts, and
# swipes it down, which goes back to Accounts. Then it asks the open app for an expense to add
# (straight on the add-transaction screen, waiting for its keypad), types an amount, adds it, and
# sees Home's balance go down by it. It asks for another and presses back twice, which goes through
# the OnBackPressedDispatcher: Android 16 no longer calls Activity.onBackPressed() for apps targeting
# it. It asks for one again as the widgets do, which starts the app anew, and opens the app by its
# icon: it has to be as it was left, not a second one over it. Last it sets up the payments from
# notifications and tries them out. It fails if the app process dies, the crash log names the app,
# or a screen it waits for doesn't show.
# Screenshots of each step go to build/smoke/ for a visual check.
# Usage: scripts/smokeTestApks.sh path/to/app-debug.apk [more.apk ...]
set -u
cd "$(dirname "$0")/.." || exit 1

AAPT2="${AAPT2:-$(printf '%s\n' "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)}"
ACTIVITY="com.ivy.wallet.RootActivity"
ADD_TRANSACTION_ACTION="ivy.wallet.intent.action.add_transaction"
OUT="build/smoke"
mkdir -p "$OUT"
fail=0

# Keep warnings and crashes up to a disconnect, when logcat can no longer read the device.
adb logcat -v threadtime '*:W' > "$OUT/logcat.txt" 2>&1 &
logcat_pid=$!
trap 'kill "$logcat_pid" 2>/dev/null || true' EXIT

# Fails the APK if the crash log names the app or, except after back (which may leave the app), its
# process is gone. Any process that crashes is in that log, named in full: in run 1094 it was the
# emulator's radio, and the app got the blame.
check() {
    local name=$1 step=$2 crashes
    crashes=$(adb logcat -d -b crash)
    if grep -qF "$PACKAGE" <<< "$crashes" \
        || { [ "$step" != back ] && ! adb shell pidof "$PACKAGE" >/dev/null; }; then
        echo "FAIL [$name] $step: crashed or exited"
        echo "$crashes" | head -80
        adb logcat -d | grep -E "AndroidRuntime|$PACKAGE" | tail -80
        return 1
    fi
    echo "ok   [$name] $step"
}

# The first element in this screen dump showing exactly this text, in any case (system dialogs
# show their buttons in capitals), or else described so: an icon without a label, such as a tab
# not selected, as TalkBack reads it. With tail as $3, the last one showing the text.
node_with_text() {
    local node
    node=$(grep -io "<node [^>]*text=\"$2\"[^>]*>" <<< "$1" | "${3:-head}" -1)
    [ -n "$node" ] || node=$(grep -io "<node [^>]*content-desc=\"$2\"[^>]*>" <<< "$1" | head -1)
    printf '%s\n' "$node"
}

# The bounds "x1 y1 x2 y2" of an element.
bounds() {
    sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' <<< "$1"
}

# The screen as UI Automator sees it; nothing when it can't be read.
dump_screen() {
    adb shell "rm -f /sdcard/smoke-ui.xml; uiautomator dump /sdcard/smoke-ui.xml >/dev/null 2>&1; cat /sdcard/smoke-ui.xml 2>/dev/null"
}

# The bounds of the first element on screen showing this text, as UI Automator sees the screen.
# Waits up to 30 seconds for it. Another app's "isn't responding" dialog (a freshly booted
# emulator's launcher can stall) is told to wait; the app's own would be a failure, and stays.
# The last screen UI Automator could read is left in $OUT/screen.xml. With tail as $2, the last element.
find_text() {
    local text=$1 which=${2:-head} start=$SECONDS screen node x1 y1 x2 y2
    while (( SECONDS - start < 30 )); do
        screen=$(dump_screen)
        if [[ "$screen" == *"<hierarchy"* ]]; then
            printf '%s\n' "$screen" > "$OUT/screen.xml"
            node=$(node_with_text "$screen" "$text" "$which")
            if [ -n "$node" ]; then
                bounds "$node"
                return 0
            fi
            if grep -qE 'text="[^"]*isn.t responding"' <<< "$screen" \
                && ! grep -qiE 'text="Nivy[^"]*isn.t responding"' <<< "$screen"; then
                node=$(node_with_text "$screen" "Wait")
                if [ -n "$node" ] && read -r x1 y1 x2 y2 < <(bounds "$node"); then
                    echo "Another app isn't responding: waiting for it" >&2
                    adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
                fi
            fi
        fi
        sleep 1
    done
    return 1
}

# Drags a finger along the middle of the screen, from $1% of its height through the others, where it
# lifts. A move at a time, each its own event: a drag counts the moves, not the jump to where the
# finger lifts, and "input swipe" on a busy emulator can send few moves and leave most of the way to
# the lift.
drag() {
    local width height x percent action=DOWN
    read -r width height < <(adb shell wm size | tail -1 | grep -oE '[0-9]+x[0-9]+' | tr x ' ')
    x=$((width / 2))
    for percent in "$@"; do
        adb shell input motionevent "$action" "$x" $((height * percent / 100))
        action=MOVE
    done
    adb shell input motionevent UP "$x" $((height * percent / 100))
}

# A finger going back.
swipe_down() {
    drag 30 40 50 60 70 75
}

# Scrolls down the page, ten times at most, until it shows this text.
scroll_to() {
    local _
    for _ in {1..10}; do
        [ -n "$(node_with_text "$(dump_screen)" "$1")" ] && return 0
        drag 75 65 55 45 35 30
    done
}

# Waits for the screen showing $3, screenshots it as $OUT/<apk>-$2.png and checks the app, then
# taps the element showing $4, when given: the last one, with tail as $5. When the screen doesn't
# come, what UI Automator saw of it is kept beside its screenshot.
step() {
    local name=$1 step=$2 shows=$3 tap=${4:-} which=${5:-head} x1 y1 x2 y2
    if ! find_text "$shows" >/dev/null; then
        adb exec-out screencap -p > "$OUT/$name-$step.png"
        cp "$OUT/screen.xml" "$OUT/$name-$step.xml" 2>/dev/null
        echo "FAIL [$name] $step: no \"$shows\" on screen, which shows:"
        grep -oE '(text|content-desc)="[^"]+"' "$OUT/screen.xml" 2>/dev/null | sort -u | head -30 | sed 's/^/    /'
        return 1
    fi
    adb exec-out screencap -p > "$OUT/$name-$step.png"
    check "$name" "$step" || return 1
    [ -z "$tap" ] && return 0
    if ! read -r x1 y1 x2 y2 < <(find_text "$tap" "$which"); then
        echo "FAIL [$name] $step: no \"$tap\" to tap"
        return 1
    fi
    adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 ))
}

# Asks the open app for an expense to add; with --activity-clear-task it starts anew, as its widgets
# and shortcuts do.
ask_for_expense() {
    adb shell am start -W -n "$PACKAGE/$ACTIVITY" -a "$ADD_TRANSACTION_ACTION" \
        --es add_transaction_type_extra EXPENSE "$@"
}

# Adds an expense of 7.00 in the editor, which takes Home's balance from 0.00 to -7.00.
add_expense() {
    local name=$1 balance
    # The expense and its day read -7.00 on Home too: the balance is the first text after its name.
    balance='Active balance"[^>]*>\(<node [^>]*text=""[^>]*>\)*<node [^>]*text="-7\.00 [^"]*'
    step "$name" 7e-amount "Enter" "7" || return 1
    # Back closes the keypad and keeps the amount. Enter would go on to the title, and the phone's
    # keyboard would push the button up as it's tapped.
    adb shell input keyevent KEYCODE_BACK
    # The rows without a category or a tag say Add too: the button comes after them.
    step "$name" 7f-save "Add" "Add" tail \
        && step "$name" 7g-home "Home" "Home" \
        && step "$name" 7h-balance "$balance"
}

# Whether Android lets the process $1 go online: 3003 is the group of those it does.
online() {
    adb shell "cat /proc/\$(pidof $1)/status" | grep -qE '^Groups:.*\b3003\b'
}

# Sets up the payments from notifications with any app, and taps Try it: Nivy posts a made-up payment,
# which Android has to pass to the process that reads notifications, and that one to the app. No unit
# test can go through that, nor see that Android keeps the process offline.
try_payments() {
    local name=$1
    adb shell cmd notification allow_listener "$PACKAGE/com.nivy.paymentreader.PaymentListener"
    step "$name" 9a-home "Home" "Home" \
        && step "$name" 9b-menu "Quick access" "Quick access" \
        && step "$name" 9c-settings "Settings" "Settings" \
        && step "$name" 9d-settings-page "Money and dates" \
        && scroll_to "Payments from notifications" \
        && step "$name" 9e-payments "Payments from notifications" "Payments from notifications" \
        && step "$name" 9f-what-it-does "Choose apps" "Choose apps" \
        && step "$name" 9g-apps "Another app" "Another app" \
        && step "$name" 9h-all-apps "Calendar" "Calendar" \
        && step "$name" 9i-chosen "Continue with 1 app" "Continue with 1 app" \
        && step "$name" 9j-listening "Listening&#10;Nothing heard from your apps yet" \
        && scroll_to "Try it" \
        && step "$name" 9k-try-it "Try it" "Try it" \
        && step "$name" 9l-it-works "It works: [^\"]*" \
        || return 1
    if ! online "$PACKAGE" || online "$PACKAGE:reader"; then
        echo "FAIL [$name] only the process that reads notifications has to be offline"
        return 1
    fi
    echo "ok   [$name] the process that reads notifications is offline"
}

# A freshly booted emulator's launcher can stall, and its "isn't responding" dialog then takes the
# taps meant for the app (run 364: onboarding's first tap never went through). Without error
# dialogs, Android closes a stalled app instead. The app's own crash or stall still fails: check()
# finds its crash log, or its process gone.
adb shell settings put global hide_error_dialogs 1
echo "error dialogs hidden: $(adb shell settings get global hide_error_dialogs | tr -d '\r')"

for apk in "$@"; do
    if ! timeout 5s adb get-state | grep -qx device; then
        echo "::error::Emulator unavailable before installing $apk"
        exit 1
    fi
    name=$(basename "$apk" .apk)
    # The app this APK is, and only that one, is uninstalled first.
    PACKAGE=$("$AAPT2" dump packagename "$apk") || { echo "FAIL [$name] no app in it"; fail=1; continue; }
    echo "== $name, $PACKAGE"
    adb uninstall "$PACKAGE" >/dev/null 2>&1 || true
    if ! adb install "$apk"; then
        echo "FAIL [$name] install"
        fail=1
        continue
    fi

    adb logcat -c
    adb shell am start -W -n "$PACKAGE/$ACTIVITY"
    # Each step waits for a text only its screen shows: accounts and categories both have Skip.
    step "$name" 1-welcome "Get started" "Get started" \
        && step "$name" 2-start "Start fresh" "Start fresh" \
        && step "$name" 3-currency "Set currency" "Next" \
        && step "$name" 4-accounts "Add accounts" "Skip" \
        && step "$name" 5-categories "Add categories" "Skip" \
        && step "$name" 6-notifications "Allow" "Allow" \
        && step "$name" 7-home "Home" \
        || { fail=1; continue; }

    # Only the account's page shows Add income, and only Main shows Accounts, in its bottom bar.
    step "$name" 7a-accounts "Accounts" "Accounts" \
        && step "$name" 7b-cash "Cash" "Cash" \
        && step "$name" 7c-cash-page "Add income" \
        && swipe_down \
        && step "$name" 7d-swiped-back "Accounts" \
        || { fail=1; continue; }

    ask_for_expense
    add_expense "$name" || { fail=1; continue; }

    ask_for_expense
    # A new transaction opens on its keypad, and only the keypad shows Enter: the editor opened,
    # not just an app that didn't crash.
    step "$name" 8-add-transaction "Enter" || { fail=1; continue; }

    adb shell input keyevent KEYCODE_BACK
    sleep 2
    adb shell input keyevent KEYCODE_BACK
    sleep 3
    check "$name" back || { fail=1; continue; }

    # Only the page the widget opened has the keypad: a second copy of the app would be on Home.
    ask_for_expense --activity-clear-task
    step "$name" 8a-from-a-widget "Enter" || { fail=1; continue; }
    adb shell am start -W -n "$PACKAGE/$ACTIVITY" -a android.intent.action.MAIN \
        -c android.intent.category.LAUNCHER
    step "$name" 8b-from-its-icon "Enter" || { fail=1; continue; }

    # From nothing, as the balance widget opens the app: on Home, not on the page just left.
    adb shell am start -W -n "$PACKAGE/$ACTIVITY" --activity-clear-task
    try_payments "$name" || fail=1
done

exit $fail
