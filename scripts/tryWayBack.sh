#!/bin/bash
# For this run alone: Nivy with the payments is put back to one without them, and then forward again.
set -u
APP=com.ivy.wallet.offline.test
DB=/data/data/$APP/databases/ivywallet.db
sql() { adb shell "sqlite3 -separator ' | ' $DB \"$1\""; }
post() { adb shell "su 2000 cmd notification post -t Bank '$1' '$2'" > /dev/null; sleep 6; }
state() {
    echo "    version $(sql "pragma user_version"), payments $(sql "select group_concat(title || ' ' || amount, ', ') from transactions where amount != 0"), read $(sql "select count(*) from payment_notifications"), apps $(sql "select group_concat(id) from payment_sources"), accounts $(sql "select count(*) from accounts"), categories $(sql "select count(*) from categories")"
}
open() {
    adb logcat -c; adb shell am force-stop $APP; adb shell am start -W -n "$APP/com.ivy.wallet.RootActivity" --activity-clear-task > /dev/null; sleep 8
    adb shell "rm -f /sdcard/u.xml; uiautomator dump /sdcard/u.xml >/dev/null 2>&1"
    echo "    running: $(adb shell pidof $APP || echo no), reader: $(adb shell pidof $APP:reader || echo no)"
    echo "    shows: $(adb shell cat /sdcard/u.xml | grep -oE '(text|content-desc)="[^"]+"' | awk '!s[$0]++' | cut -d'"' -f2 | head -14 | tr '\n' ';')"
    adb logcat -d -b crash | grep -E "FATAL|Exception|migration" | head -4 | cut -c1-260 | sed 's/^/    crash: /'
}
over() { echo "== $1"; adb install -r -d "$2" 2>&1 | tail -1 | sed 's/^/    /'; }
adb root > /dev/null; sleep 3; adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release)"
echo "== The payments, set up"
sql "update payment_sources set id = 'com.android.shell', name = 'Test Bank'"; sql "update accounts set currency = 'EUR'"
adb shell "kill -9 \$(pidof $APP) \$(pidof $APP:reader)"; sleep 12
post one "Hai pagato 12,50 € presso CONAD con carta *1234"; post two "Pagamento di 7,20 € presso LIDL"
state; open
over "The payments reverted, the database not" apks/database/app-debug.apk
open; state; post three "Hai pagato 9,90 € presso BAR SPORT"; echo "  After another payment:"; state; open
over "The payments back in" apks/payments/app-debug.apk
sleep 10; open; post four "Hai pagato 3,30 € presso BAR ROMA"; state
over "Both reverted: today's main" apks/main/app-debug.apk
open; state
over "An update after that: the database without the payments" apks/database/app-debug.apk
open; state
