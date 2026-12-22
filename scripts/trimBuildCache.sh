#!/usr/bin/env bash
# Drops from Gradle's build cache in $GRADLE_BUILD_CACHE_DIR what this job's build didn't use, before
# the job saves it for the next runs.
#
# GitHub keeps 10 GB of Actions caches per repository and drops the least recently used beyond that.
# Five jobs (build, demo, lint and the tests' two halves) each save a build cache per commit. Kept
# for a week, each had grown to about 3.3 GB, so a run saved more than the whole allowance and
# pushed out what it was still using: the Gradle caches (Gradle itself, the dependencies) and the
# emulator's system image. The jobs that started after then downloaded them again, from servers
# that sometimes time out.
#
# A build uses the entries it stores and the ones it reads. One it stored is newer than this script,
# which the job's checkout wrote; one that came back from an earlier run keeps its older date. Once
# read, an entry's access time is after its change time. A build that failed may not have got to
# everything, and one that ran everything anew read nothing: then only the oldest go, beyond 600 MB.
# Usage: trimBuildCache.sh success|failure (how the job went so far)
set -euo pipefail

script=$(realpath "$0")
dir="${GRADLE_BUILD_CACHE_DIR:?GRADLE_BUILD_CACHE_DIR is not set}"
limit_bytes=$((600 * 1024 * 1024))

[ -d "$dir" ] || exit 0
cd "$dir"

# What the build did with each entry, its date, its size and its name.
entries() {
    find . -maxdepth 1 -type f \( -newer "$script" -printf 'stored' -o -printf 'earlier' \) \
        -printf ' %T@ %s %f %A@ %C@\n' \
        | awk '{ print ($1 == "stored" ? $1 : $5 > $6 ? "read" : "unused"), $2, $3, $4 }'
}

size() { awk '{ total += $3 } END { printf "%d entries, %d MB", NR, total / 1024 / 1024 }'; }

before=$(entries)
if [ "${1:-}" = success ] && grep -q '^read' <<< "$before"; then
    awk '$1 == "unused" { print $4 }' <<< "$before" | xargs -r rm -f --
fi
entries | sort -rn -k2 \
    | awk -v limit="$limit_bytes" '{ total += $3 } total > limit { print $4 }' \
    | xargs -r rm -f --
echo "Kept $(entries | size) of $(size <<< "$before")."
