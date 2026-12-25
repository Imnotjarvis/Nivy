#!/bin/bash
# Only shared:data:core goes online: this gives the check one line of code or of a build file at a time,
# in a module of a source tree made here.
set -eu
script="$(cd "$(dirname "$0")" && pwd)/verifyOffline.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/scripts"
cp "$script" "$tmp/scripts"

# Puts the line $3 in the file $2, and expects the exit code $1.
expect() {
    local status=0 output
    mkdir -p "$(dirname "$tmp/$2")"
    echo "$3" > "$tmp/$2"
    output=$("$tmp/scripts/verifyOffline.sh" 2>&1) || status=$?
    if [ "$status" -ne "$1" ]; then
        echo "Expected exit $1, got $status, for $2 with: $3"
        echo "$output"
        exit 1
    fi
    rm "$tmp/$2"
}

page=feature/payment-notifications/src/main/Page.kt
for way in 'import java.net.URL' 'import java.net.HttpURLConnection' 'java.net.Socket(host, 443)' \
    'import javax.net.ssl.SSLSocketFactory' 'page.openConnection()' 'URI(page).toURL().readText()' 'import okhttp3.OkHttpClient' \
    'import android.webkit.WebView' 'import android.app.DownloadManager' 'import io.ktor.client.HttpClient'; do
    expect 1 $page "$way"
    expect 0 shared/data/core/src/main/Rates.kt "$way"
done
expect 1 feature/payment-notifications/build.gradle.kts '    implementation(libs.ktor.client.okhttp)'
expect 0 shared/domain/build.gradle.kts '    androidTestImplementation(libs.ktor.client.mock)'
expect 0 $page 'import java.net.URLEncoder'
