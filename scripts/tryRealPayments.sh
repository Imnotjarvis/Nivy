#!/bin/bash
# For this run alone: real notifications of payments, read by the app that the smoke test has set up.
# Android's own shell posts them, as a bank's app would, in place of the app chosen there.
set -u
APP=com.ivy.wallet.offline.test
DB=/data/data/$APP/databases/ivywallet.db
sql() { adb shell "sqlite3 -separator ' | ' $DB \"$1\""; }
post() { adb shell "cmd notification post -t '$1' '$2' '$3'" > /dev/null; }
added() { sql "select type, amount, title from transactions where isDeleted = 0 and amount != 0 order by dateTime"; }
kept() { sql "select outcome, ifnull(why,'-'), ifnull(way,'-'), ifnull(cents,'-'), ifnull(merchant,'-') from payment_notifications order by postTime"; }
said() { adb shell "dumpsys notification --noredact" | grep -A60 "NotificationRecord.*$APP" | grep -E 'android.(title|text)=' | sed 's/^ *//' | sort -u | tr '\n' ';'; }
running() { adb shell "ps -A -o PID,NAME" | grep "$APP" | tr -s ' \n' ' '; }

adb root > /dev/null; sleep 3; adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release), api $(adb shell getprop ro.build.version.sdk)"
echo "sources before: $(sql "select kind, id, guessed from payment_sources")"
sql "update payment_sources set id = 'com.android.shell', name = 'Test Bank'"
echo "sources after: $(sql "select kind, id, guessed from payment_sources")"
# Both processes die, as when Android needs their memory: it starts the reader again by itself.
echo "running: $(running)"
adb shell "kill -9 \$(pidof $APP) \$(pidof $APP:reader)"; sleep 12
echo "12 s after both were killed: $(running)"

post Bank one "Hai pagato 12,50 € presso CONAD con carta *1234. Saldo 90,10 €"; sleep 8
echo "1 a payment, app not open: $(added | tr '\n' ';')"
echo "  its notification: $(said)"
echo "  after it: $(running)"
post Bank one "Hai pagato 12,50 € presso CONAD con carta *1234. Saldo 90,10 €"; sleep 3
post Bank two "Pagamento rifiutato: 5,00 € presso ZARA"; sleep 3
post Bank three "Il tuo codice OTP è 482913 per il pagamento di 23,99 € presso ZALANDO"; sleep 3
post Bank four "Autorizza il pagamento di 23,99 € presso ZALANDO"; sleep 3
post Bank five "Hai ricevuto 20,00 € da Mario Rossi"; sleep 3
post Bank six "Pagamento di 7,20 € presso LIDL"; sleep 8
echo "2 all of them: $(added | tr '\n' ';')"
echo "  kept: $(kept | tr '\n' ';')"
echo "  notifications: $(said)"
echo "  in the shade as a listener gets it: $(adb shell dumpsys notification | grep -ci 'redact')"

adb reboot; sleep 5; adb wait-for-device
for _ in {1..60}; do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
adb root > /dev/null; sleep 3; adb wait-for-device; sleep 25
echo "3 after a restart, before anything: $(running)"
post Bank seven "Hai pagato 3,30 € presso BAR CENTRALE"; sleep 10
echo "  a payment, app never opened: $(added | tr '\n' ';')"
echo "  kept: $(kept | wc -l) rows; notifications: $(said)"
adb logcat -d -b crash | grep -F "$APP" | head -3
