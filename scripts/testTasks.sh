#!/bin/bash
# Prints the Gradle arguments that run one half of the unit and screenshot tests, 1 or 2: two of
# CI's machines share them, so that nobody waits for one to run them all.
#
# The first half is the modules named here. The second is all the others, whatever they are, so a
# new module's tests always run. The halves take as long as each other: the second has fewer tests
# but the app, which needs every module compiled. When one gets slower, move a feature across.
#
# verifyPaparazziDebug makes the screenshot tests compare each image with its reference in
# src/test/snapshots/. It's only asked of modules that have reference images: Paparazzi's verify
# mode fails any module with unit tests but no src/test/snapshots/ directory.
# Usage: ./gradlew $(scripts/testTasks.sh 1) --continue
set -euo pipefail
cd "$(dirname "$0")/.."
half=${1:-}

# The modules (:shared:ui:core) that have the folder $1, among those under $2.
modules_with() {
    find "$2" \( -name build -o -name .gradle -o -name .git \) -prune -o \
        -path "*/$1" -type d -print | sed -E "s#^(\./)?(.*)/$1\$#:\2#; s#/#:#g"
}

first=$(
    modules_with src/test shared
    printf ':feature:%s\n' accounts balance budgets exchange-rates home main planned-payments \
        quick-add simulator
)
pictures=$(modules_with src/test/snapshots .)

case "$half" in
    1)
        sed 's/$/:testDebugUnitTest/' <<< "$first"
        grep -xF "$first" <<< "$pictures" | sed 's/$/:verifyPaparazziDebug/'
        ;;
    2)
        echo testDebugUnitTest
        sed 's/^/-x /; s/$/:testDebugUnitTest/' <<< "$first"
        grep -vxF "$first" <<< "$pictures" | sed 's/$/:verifyPaparazziDebug/'
        ;;
    *)
        echo "Usage: scripts/testTasks.sh 1|2" >&2
        exit 2
        ;;
esac
