#!/bin/bash
# Fails if Firebase / Google Play / GitHub API / CI / JitPack wiring is still in the build.
# What the app goes online for, exchange rates, consumer prices and Insights, is in shared:data:core,
# so network access (INTERNET permission, Ktor, and Java's and Android's own ways online) may only appear
# there. The app's manifest names the permission too, to deny it to the process that reads notifications:
# that line alone is let through.
set -u
cd "$(dirname "$0")/.." || exit 1

SRC_DIRS="app buildSrc config/detekt/config.yml feature shared widget gradle settings.gradle.kts build.gradle.kts"
fail=0

# check LABEL PATTERN [ALLOWED]: fails on any match, except in paths matching the ALLOWED regex.
check() {
    local label="$1" pattern="$2" allowed="${3:-^$}"
    local hits
    # shellcheck disable=SC2086
    hits=$(grep -rnIiE "$pattern" $SRC_DIRS \
        --include='*.kt' --include='*.kts' --include='*.toml' --include='*.xml' \
        --include='*.json' --include='*.yml' --include='*.pro' \
        2>/dev/null | grep -v '/build/' | grep -vE "$allowed")
    if [ -n "$hits" ]; then
        echo "FAIL [$label]"
        echo "$hits" | head -5 | sed 's/^/       /'
        fail=1
    else
        echo "ok   [$label]"
    fi
}

absent() {
    local label="$1"; shift
    local present=""
    for p in "$@"; do [ -e "$p" ] && present="$present $p"; done
    if [ -n "$present" ]; then
        echo "FAIL [$label] still present:$present"
        fail=1
    else
        echo "ok   [$label]"
    fi
}

check  "firebase"   'firebase|crashlytics|google-services|google\.services|com\.google\.gms'
check  "play-core"  'com\.google\.android\.play|play-services'
check  "github-api" 'api\.github\.com'
# The "ivy" names below are Ivy Wallet's: its detekt rules from JitPack and its ivy.script plugin.
check  "jitpack"    'jitpack|detekt-explicit|ivy[.-]explicit|IvyExplicit'
check  "ci-wiring"  'ci-actions|wrapperUpgrade|wrapper-upgrade'
network='android\.permission\.INTERNET|import (io\.ktor|okhttp3)\.|^\s*(api|implementation)\(libs\.(bundles\.)?(ktor|okhttp)'
network+='|java\.net\.(URL\b|URLConnection|HttpURLConnection|Socket\b|DatagramSocket)|javax\.net\.|\btoURL\(|openConnection\('
network+='|android\.webkit\.WebView|DownloadManager'
check  "network-boundary" "$network" \
    '^(shared/data/core/|[^:]*/src/(test|androidTest)/|app/src/main/AndroidManifest\.xml:[0-9]+: *<deny-permission android:name="android\.permission\.INTERNET" />$)'
absent "removed-paths" app/google-services.json ci-actions fastlane Gemfile Gemfile.lock \
    feature/contributors feature/releases feature/attributions \
    buildSrc/src/main/kotlin/ivy.script.gradle.kts

exit $fail
