#!/bin/bash
# For this run alone: which payments Android hides from the reader, taking them for security codes.
set -u
APP=com.ivy.wallet.offline.test
DB=/data/data/$APP/databases/ivywallet.db
sql() { adb shell "sqlite3 -separator ' | ' $DB \"$1\""; }
post() { adb shell "su 2000 cmd notification post -t '$1' '$2' '$3'" > /dev/null; sleep 4; }
try() {
    sql "delete from payment_notifications"
    sql "delete from transactions where amount != 0"
    local n=0
    while IFS='~' read -r title text; do
        n=$((n + 1))
        post "$title" "$1$n" "$text" < /dev/null
        echo "$title: $text"
        echo "    -> $(sql "select outcome, ifnull(why,'-'), ifnull(cents,'-'), ifnull(merchant,'-') from payment_notifications order by postTime desc limit 1" < /dev/null)"
        sql "delete from payment_notifications" < /dev/null
    done <<'T'
Bank~Il tuo codice è 482913
Bank~Your verification code is 482913
Bank~Pagamento di 12,90 € presso COOP con la carta che termina con 1234
Bank~Hai pagato 12,50 € presso CONAD con carta *1234. Saldo 90,10 €
Bank~Hai pagato 8,90 € a Spotify
Bank~Pagamento di EUR 18,00 con carta 1234 presso TRENITALIA il 25/12/2026 alle 10:32
Bank~Autorizzato pagamento di 45,00 EUR su carta *5678 presso ENI STATION 1234
Bank~Pagamento di 33,00 € presso IKEA. Codice autorizzazione 123456
ESSELUNGA~23,45 € con Visa •••• 1234
PayPal~Hai inviato un pagamento di 25,99 EUR a Zalando
Carta di credito~Operazione di 1250,00 EUR con carta che termina con 9876 presso MEDIAWORLD
Bank~You paid EUR 14.20 at LIDL with your card ending in 1234
Bank~Pagamento di 7,20 € presso BAR SPORT
Bank~Pagamento con carta 1234: 9,99 € AMAZON
T
    adb shell "su 2000 cmd notification post -S messaging --conversation Mario --message 'Mario:Hai pagato 5,55 € presso BAR ROMA' $1chat 'Hai pagato 5,55 € presso BAR ROMA'" > /dev/null; sleep 4
    echo "A chat: $(sql "select count(*) from payment_notifications")"
}
adb root > /dev/null; sleep 3; adb wait-for-device
echo "Android $(adb shell getprop ro.build.version.release), $(adb shell getprop ro.product.system.name)"
echo "assistant: $(adb shell settings get secure enabled_notification_assistant)"
adb shell "pm list packages" | grep -i "ext.services\|textclass\|as$" | tr '\n' ' '; echo
found=$(adb shell "cmd package query-services --brief -a android.service.notification.NotificationAssistantService" | grep / | tr -d ' \r')
echo "assistants on the phone: $found"
for a in $found; do adb shell "cmd notification allow_assistant $a"; done
sleep 5; adb shell dumpsys notification | grep -A12 -i "notification assistants" | head -20
sql "update payment_sources set id = 'com.android.shell', name = 'Test Bank'"; sql "update accounts set currency = 'EUR'"
adb shell input keyevent KEYCODE_HOME; adb shell "kill -9 \$(pidof $APP) \$(pidof $APP:reader)"; sleep 12
echo "== The phone in English"; try en
adb shell "setprop persist.sys.locale it-IT; stop; sleep 2; start"; sleep 10
for _ in {1..60}; do [ "$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ] && break; sleep 2; done
sleep 40
adb shell dumpsys notification | grep -A12 -i "notification assistants" | head -20
echo "== The phone in Italian: $(adb shell getprop persist.sys.locale)"; try it
adb shell "dumpsys notification --noredact" | grep -iE "sensitive|redact" | sort | uniq -c | head -20
