#!/bin/bash
# signApk.sh runs with Nivy's key on main only, where a mistake would put a wrong APK on the phone.
# This tries it with keys made here: it signs with the new key alone, on every Android Nivy runs on,
# gives the old one no way back, and with anything wrong writes no APK at all.
set -euo pipefail
cd "$(dirname "$0")/.." || exit 1
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
apksigner=$(printf '%s\n' "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)

fail() {
    echo "$1"
    [ ! -f "$tmp/output" ] || cat "$tmp/output"
    exit 1
}

# A key as the owner makes it, with the password $2.
make_key() {
    keytool -genkeypair -keystore "$tmp/$1.p12" -storetype PKCS12 -alias nivy -keyalg RSA -keysize 4096 \
        -validity 10950 -dname "CN=Nivy" -storepass "$2" 2> /dev/null
}
fingerprint() {
    keytool -list -v -keystore "$tmp/$1.p12" -storepass "$2" 2> /dev/null | sed -n 's/^.*SHA256: //p'
}

# Signs with the key text $1, the password $2 and the fingerprint $3.
sign() {
    rm -f "$tmp/signed.apk"
    SIGNING_KEY=$1 SIGNING_PASSWORD=$2 CERTIFICATE=$3 \
        scripts/signApk.sh "$tmp/app.apk" "$tmp/signed.apk" > "$tmp/output" 2>&1
}
refuses() {
    if sign "$2" "$3" "$4"; then fail "Signed with $1."; fi
    [ ! -e "$tmp/signed.apk" ] || fail "Left an APK behind with $1."
}

make_key right Password1
make_key other Password1
key=$(base64 -w0 "$tmp/right.p12")
certificate=$(fingerprint right Password1)
# To a signature an APK is a zip with a manifest, whatever that says.
echo manifest > "$tmp/AndroidManifest.xml"
(cd "$tmp" && jar --create --no-manifest --file app.apk AndroidManifest.xml)

sign "$key" Password1 "$certificate" || fail "Didn't sign."
want=$(tr -d ':' <<< "$certificate" | tr 'A-F' 'a-f')
for api in 28 30 32 33 36; do
    found=$("$apksigner" verify --min-sdk-version "$api" --max-sdk-version "$api" --print-certs "$tmp/signed.apk" |
        sed -n 's/^.*certificate SHA-256 digest: //p')
    [ "$found" = "$want" ] || fail "On API $api it's signed by $found."
done
# The signers in the order they took over: the old key first, which vouches for the data and the
# permission on the phone, and for nothing else.
"$apksigner" lineage --in "$tmp/signed.apk" --print-certs > "$tmp/lineage"
[ "$(grep -c 'certificate SHA-256 digest' "$tmp/lineage")" = 2 ] || fail "$(cat "$tmp/lineage")"
kept=$(sed -n '/Signer #1/,/Signer #2/p' "$tmp/lineage" | grep 'capability.*: true' || true)
[[ "$kept" == *"nstalled data"*"ermission"* && $(wc -l <<< "$kept") = 2 ]] || fail "The old key keeps: $kept"

sign "$(base64 "$tmp/right.p12")"$'\r\n' $'Password1\n' "${certificate,,}" ||
    fail "Didn't sign with what a paste brings along."

refuses "a wrong password" "$key" Password2 "$certificate"
refuses "another key" "$(base64 -w0 "$tmp/other.p12")" Password1 "$certificate"
refuses "a key cut short" "${key:0:4000}" Password1 "$certificate"
refuses "no key" "" Password1 "$certificate"
refuses "no password" "$key" "" "$certificate"
refuses "no fingerprint" "$key" Password1 ""
echo "Signs with Nivy's key alone, or not at all"
