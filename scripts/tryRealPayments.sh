#!/bin/bash
# For this run alone: real notifications of payments, read by the app that the smoke test has set up.
# Android's own shell posts them, as a bank's app would, in place of the app chosen there.
set -u
APP=com.ivy.wallet.offline.test
DB=/data/data/$APP/databases/ivywallet.db
sql() { adb shell "sqlite3 -separator ' | ' $DB \"$1\""; }
# As the shell, not as root, which is an app nobody chose.
post() { adb shell "su 2000 cmd notification post -t '$1' '$2' '$3'" > /dev/null; sleep "${4:-4}"; }
added() { sql "select type, amount, title, isDeleted from transactions where amount != 0 order by dateTime" | sed 's/^/    /'; }
kept() { sql "select outcome, ifnull(why,'-'), ifnull(way,'-'), ifnull(cents,'-'), ifnull(currency,'-'), ifnull(merchant,'-'), ifnull(card,'-') from payment_notifications order by postTime" | sed 's/^/    /'; }
running() { adb shell "ps -A -o PID,NAME" | grep "$APP" | tr -s ' \n' ' '; }
screen() { adb shell "rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml >/dev/null 2>&1; cat /sdcard/u.xml"; }
texts() { grep -oE '(text|content-desc)="[^"]+"' <<< "$1" | awk '!s[$0]++' | cut -d'"' -f2 | tr '\n' ';' | cut -c1-900; echo; }
# Taps what shows $2 in the screen dump $1.
tap() {
    local b x1 y1 x2 y2
    b=$(grep -oE "<node [^>]*(text|content-desc)=\"$2\"[^>]*>" <<< "$1" | head -1)
    [ -n "$b" ] || { echo "    no \"$2\" to tap"; return 1; }
    read -r x1 y1 x2 y2 < <(sed -E 's/.*bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]".*/\1 \2 \3 \4/' <<< "$b")
    adb shell input tap $(( (x1 + x2) / 2 )) $(( (y1 + y2) / 2 )); sleep 2
}
restart() { adb shell "kill -9 \$(pidof $APP) \$(pidof $APP:reader)"; }

adb root > /dev/null; sleep 3; adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release), api $(adb shell getprop ro.build.version.sdk)"
sql "update payment_sources set id = 'com.android.shell', name = 'Test Bank'"
sql "update accounts set currency = 'EUR'"; sql "update settings set currency = 'EUR'"
adb shell input keyevent KEYCODE_HOME; sleep 2
restart; sleep 12
echo "Both processes killed, 12 s later: $(running)"

echo "1. A payment, Nivy in the background"
post Bank one "Hai pagato 12,50 € presso CONAD con carta *1234. Saldo 90,10 €" 6
added; kept
adb shell cmd statusbar expand-notifications; sleep 2
s=$(screen); echo "    shade: $(texts "$s")"
if ! grep -q 'text="Undo"' <<< "$s"; then tap "$s" "Expand"; s=$(screen); echo "    opened out: $(texts "$s")"; fi
tap "$s" "Undo"; sleep 2; adb shell cmd statusbar collapse; sleep 1
echo "  Undo in the notification"; added; kept

echo "2. The same one told again, after Undo"
post Bank one "Hai pagato 12,50 € presso CONAD con carta *1234. Saldo 90,10 €"
added; kept

echo "3. All sorts"
post Bank a1 "Pagamento di 7,20 € presso LIDL"
post Bank a2 "Pagamento di 7,20 € presso LIDL"
post Bank a3 "Pagamento rifiutato: 5,00 € presso ZARA"
post Bank a4 "Il tuo codice OTP è 482913 per il pagamento di 23,99 € presso ZALANDO"
post Bank a5 "Autorizza il pagamento di 24,99 € presso ZALANDO"
post Bank a6 "Hai ricevuto 20,00 € da Mario Rossi"
post Bank a7 "Pagamento di 12,90 € presso COOP con la carta che termina con 1234"
post Bank a8 "Pagamento di 33,00 € presso IKEA. Codice autorizzazione 123456"
post ESSELUNGA a9 "€ 23,45 con Visa •••• 1234"
post Bank b1 "You paid \$10.00 at AMAZON"
adb shell "su 2000 cmd notification post -S messaging --conversation Mario --message 'Mario:Hai pagato 5,55 € presso BAR ROMA' chat 'Hai pagato 5,55 € presso BAR ROMA'" > /dev/null; sleep 4
adb shell "cmd notification post -t Other x1 'Hai pagato 99,00 € presso ALTRO'" > /dev/null; sleep 4
added; kept

echo "4. Posted right after both processes were killed"
restart; post Bank c1 "Hai pagato 4,40 € presso BAR SPORT" 25
running; echo; added | tail -2

echo "5. Posted while the access was taken away, then given back"
adb shell cmd notification disallow_listener "$APP/com.nivy.paymentreader.PaymentListener"; sleep 3
running; echo
post Bank d1 "Hai pagato 6,60 € presso EDICOLA" 6; echo "  away:"; added | tail -1
adb shell cmd notification allow_listener "$APP/com.nivy.paymentreader.PaymentListener"; sleep 10
echo "  back:"; added | tail -1

echo "6. After a restart, Nivy never opened"
adb reboot; sleep 5; adb wait-for-device
for _ in {1..90}; do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
adb root > /dev/null; sleep 3; adb wait-for-device; sleep 25
echo "  running: $(running)"
post Bank e1 "Hai pagato 3,30 € presso BAR CENTRALE" 10
added | tail -2; kept | tail -3
adb shell input keyevent KEYCODE_WAKEUP; adb shell wm dismiss-keyguard; sleep 1
adb shell cmd statusbar expand-notifications; sleep 2
s=$(screen); echo "    shade: $(texts "$s")"
t=$(grep -oE 'text="[^"]*(Bar Centrale|BAR CENTRALE)[^"]*"' <<< "$s" | grep -v pagato | head -1 | cut -d'"' -f2)
echo "  Tapped: $t"; tap "$s" "$t"; sleep 6; echo "    app: $(texts "$(screen)")"
echo "Crashes:"; adb logcat -d -b crash | grep -F "$APP" | head -5
