#!/bin/bash
# The APK that the sign job makes has to install over a Nivy signed with the old public key, or the
# phone keeps the old one. A signature can be right and Android still refuse it: without the old
# key's word on permissions, it did. This tries it on the connected emulator, with a key made here:
# the signed APK updates the app and keeps its data, and the old key's is then refused.
# Usage: testSignedUpdate.sh <the APK as it's built, with the old key>
set -euo pipefail
cd "$(dirname "$0")/.." || exit 1
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
old=$1
package=$("$(printf '%s\n' "$ANDROID_HOME"/build-tools/*/aapt2 | sort -V | tail -1)" dump packagename "$old")

fail() {
    echo "FAIL $1"
    exit 1
}
# When the app was first installed: uninstalling it, which deletes its data, makes this start over.
installed_at() {
    adb shell dumpsys package "$package" | tr -d '\r' | grep -o 'firstInstallTime=.*'
}

keytool -genkeypair -keystore "$tmp/key.p12" -storetype PKCS12 -alias nivy -keyalg RSA -keysize 4096 \
    -dname "CN=Nivy" -storepass Password1 2> /dev/null
certificate=$(keytool -list -v -keystore "$tmp/key.p12" -storepass Password1 2> /dev/null |
    sed -n 's/^.*SHA256: //p')
SIGNING_KEY=$(base64 -w0 "$tmp/key.p12") SIGNING_PASSWORD=Password1 CERTIFICATE=$certificate \
    scripts/signApk.sh "$old" "$tmp/signed.apk"

adb install -r "$old"
before=$(installed_at)
adb install -r "$tmp/signed.apk" || fail "Android refuses the signed APK as an update"
[ "$(installed_at)" = "$before" ] || fail "the update started over: $before, then $(installed_at)"
if refusal=$(adb install -r "$old" 2>&1); then fail "the old key can still update the app"; fi
grep -q INSTALL_FAILED_UPDATE_INCOMPATIBLE <<< "$refusal" || fail "refused for something else: $refusal"
echo "ok   the signed APK updates $package, and the old key's no longer does"
