#!/bin/bash
# A job saves the build cache entries its build stored or read, and no others: this gives the script
# a cache with one of each, the way a run finds them.
set -eu
script="$(cd "$(dirname "$0")" && pwd)/trimBuildCache.sh"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
export GRADLE_BUILD_CACHE_DIR="$tmp/cache"

# Trims after a build that ended as $1 and read the entries $2, and expects the entries $3 to stay.
expect() {
    local kept
    rm -rf "$tmp/cache" "$tmp/earlier"
    mkdir "$tmp/cache" "$tmp/earlier"
    echo old | tee "$tmp/earlier/read" > "$tmp/earlier/unused"
    touch -d 2020-01-01 "$tmp/earlier/read" "$tmp/earlier/unused"
    tar -C "$tmp/earlier" -c . | tar -C "$tmp/cache" -x
    sleep 0.1
    (cd "$tmp/cache" && echo new > stored && for entry in $2; do cat "$entry"; done) > /dev/null
    "$script" "$1" > "$tmp/output"
    kept=$(cd "$tmp/cache" && echo *)
    if [ "$kept" != "$3" ]; then
        echo "After a $1 that read \"$2\", expected \"$3\" to stay, got \"$kept\"."
        exit 1
    fi
}

expect success "read" "read stored"
expect failure "read" "read stored unused"
expect success "" "read stored unused"
