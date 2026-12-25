#!/bin/bash
# For this run alone: which payments Android hides from the reader, taking them for security codes.
set -u
APP=com.ivy.wallet.offline.test
DB=/data/data/$APP/databases/ivywallet.db
sql() { adb shell "sqlite3 -separator ' | ' $DB \"$1\"" < /dev/null; }
post() { adb shell "su 2000 cmd notification post $4 -t '$1' '$2' '$3'" < /dev/null > /dev/null; sleep 4; }
sensitive() { adb shell "dumpsys notification --noredact" < /dev/null | grep -A80 "NotificationRecord.*$1" | grep -m1 -o "mSensitiveContent=[a-z]*"; }
try() {
    sql "delete from payment_notifications"; sql "delete from transactions where amount != 0"
    local n=0
    while IFS='~' read -r title style text; do
        n=$((n + 1))
        post "$title" "$1$n" "$text" "$style"
        echo "$text $style"
        echo "   $(sensitive "$1$n")  $(sql "select outcome, ifnull(why,'-'), ifnull(cents,'-'), ifnull(merchant,'-') from payment_notifications order by postTime desc limit 1")"
        sql "delete from payment_notifications"
    done <<'T'
Bank~~Your verification code is 482913
Bank~~Il tuo codice è 482913
Bank~~Pagamento di 12,90 € presso COOP con la carta che termina con 1234
Bank~~Hai pagato 12,50 € presso CONAD con carta *1234. Saldo 90,10 €
Bank~~Pagamento di EUR 18,00 con carta 1234 presso TRENITALIA il 25/12/2026 alle 10:32
ESSELUNGA~~23,45 € con Visa •••• 1234
Bank~~You paid EUR 14.20 at LIDL with your card ending in 1234
Bank~~Pagamento di 7,20 € presso BAR SPORT
T
}
adb root > /dev/null; sleep 3; adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release), $(adb shell getprop ro.build.fingerprint)"
sql "update payment_sources set id = 'com.android.shell', name = 'Test Bank'"; sql "update accounts set currency = 'EUR'"
echo "app op: $(adb shell cmd appops get $APP RECEIVE_SENSITIVE_NOTIFICATIONS)"
adb shell "device_config list" | grep -i "redact_sensitive\|sensitive_notif" | head
adb shell "dumpsys platform_compat" | grep -i "REDACT\|SENSITIVE_NOTIF" | head -5
adb shell "aflags list" 2>/dev/null | grep -i "redact_sens" | head -5
adb shell input keyevent KEYCODE_HOME
A=com.google.android.as/com.google.android.apps.miphone.aiai.common.notification.service.AiAiNotificationAssistantService
B=com.google.android.ext.services/android.ext.services.notification.Assistant
run() {
    adb shell "cmd notification allow_assistant $2"; sleep 8
    adb shell "kill -9 \$(pidof $APP) \$(pidof $APP:reader)"; sleep 12
    { echo "== $1"; adb logcat -c; try "$3"; adb logcat -d | grep -iE "ExtAssistant|sensitive|redact|OtpDetect" | tail -5 | cut -c1-200; } > part.txt 2>&1
    scripts/tell.sh "Hidden $1" part.txt
}
run "ext.services" $B e
run "aiai" $A a
