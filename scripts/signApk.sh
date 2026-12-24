#!/bin/bash
# Signs an APK with Nivy's own key, and checks that it was: the last step before an APK that's meant
# to be installed. Every Nivy before had the public key in debug.jks, so the new signature carries
# the old key's word that it hands over (apksigner's "lineage"): Android then takes the APK as an
# update. From that update on, Android refuses the old key, also handed over to someone else's.
# Usage: signApk.sh <in.apk> <out.apk>, with in the environment:
#   SIGNING_KEY       the key's file (PKCS12, alias nivy) as base64
#   SIGNING_PASSWORD  its password
#   CERTIFICATE       the certificate's SHA-256, which every signed APK shows; colons are fine
# Writes nothing to out.apk unless the APK has exactly that certificate, from Android 9 on.
set -euo pipefail
umask 077

in=$1 out=$2
old_key="$(dirname "$0")/../debug.jks"
apksigner=$(printf '%s\n' "$ANDROID_HOME"/build-tools/*/apksigner | sort -V | tail -1)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT

fail() {
    echo "::error::$1"
    exit 1
}

want=$(printf '%s' "${CERTIFICATE:-}" | tr -d ':[:space:]' | tr 'A-F' 'a-f')
[[ $want =~ ^[0-9a-f]{64}$ ]] || fail "CERTIFICATE isn't a SHA-256 fingerprint."
[ -n "${SIGNING_KEY:-}" ] && [ -n "${SIGNING_PASSWORD:-}" ] ||
    fail "SIGNING_KEY or SIGNING_PASSWORD is missing from GitHub's signing environment."

# What's pasted can bring spaces or line ends along: neither the text nor the password has any.
SIGNING_PASSWORD=$(printf '%s' "$SIGNING_PASSWORD" | tr -d '[:space:]')
export SIGNING_PASSWORD
printf '%s' "$SIGNING_KEY" | tr -d '[:space:]' | base64 -d > "$work/key.p12" ||
    fail "SIGNING_KEY isn't the key's file as text."
keytool -list -keystore "$work/key.p12" -storetype PKCS12 -alias nivy -storepass:env SIGNING_PASSWORD > /dev/null ||
    fail "SIGNING_KEY or SIGNING_PASSWORD is incomplete, or they don't belong together."
new=(--ks "$work/key.p12" --ks-key-alias nivy --ks-pass env:SIGNING_PASSWORD)

# The old key's password is as public as the key. It vouches for what's already on the phone: Nivy's
# data, and the permission Nivy declares (androidx's, for broadcasts between its own parts), without
# which Android refuses the update as another app declaring it again. It can't come back (rollback).
# The file comes out the same each time, so it isn't kept.
"$apksigner" rotate --out "$work/lineage" \
    --old-signer --ks "$old_key" --ks-key-alias debug --ks-pass 'pass:IVY7834!DEbug' \
    --set-installed-data true --set-shared-uid false --set-permission true \
    --set-rollback false --set-auth false \
    --new-signer "${new[@]}"

# Android 9 is the oldest Nivy runs on, and the first to know about handed over keys. Without
# --rotation-min-sdk-version, Android 9 to 12 would still get the old key's signature; and the
# older kinds of signature (v1, v2) can only be the old key's.
"$apksigner" sign "${new[@]}" --lineage "$work/lineage" \
    --rotation-min-sdk-version 28 --min-sdk-version 28 \
    --v1-signing-enabled false --v2-signing-enabled false \
    --v3-signing-enabled true --v4-signing-enabled false \
    --in "$in" --out "$work/signed.apk"

# Each signer it finds is a line, in words that change from one version of apksigner to the next.
certificates=$("$apksigner" verify --min-sdk-version 28 --print-certs "$work/signed.apk")
got=$(sed -n 's/^.*certificate SHA-256 digest: //p' <<< "$certificates" | sort -u)
[ "$got" = "$want" ] || fail "The APK is signed by ${got//$'\n'/ and }, not by Nivy's key, $want."
install -m 644 "$work/signed.apk" "$out"
echo "Signed by $got"
