#!/bin/bash
# Draws only the screenshot tests a UI change touches, and puts each picture beside its reference
# image: before and after, in light, dark and minimal colors as the test draws them. Seconds once
# the build is warm, where recording a module's pictures takes a minute and every module's several.
#
#   scripts/previewScreenshots.sh [--as LABEL] [--base REV] [--clean] TEST...
#
# TEST is a screenshot test class, or part of its name (AccountsPanel); a method after a dot draws
# that one alone (AccountsPanelPaparazziTest.with a card owed). The tests run without recording,
# so nothing under src/ changes. A sheet a test method goes to build/screenshots/, with the
# reference images at REV (default HEAD) as Before; the script prints each sheet and what changed.
#   --as LABEL  keeps this run's pictures as a column of their own, for A/B: --as A, change the
#               code, --as B, and the sheets show Before, A and B. Without it the column is After,
#               which the next run replaces.
#   --clean     forgets the earlier runs' columns first.
# Going back is git's: the script changes nothing in the repository. Once a change is agreed,
# record its reference images as a pull request needs them (docs/conventions.md, Checks).
set -euo pipefail
cd "$(dirname "$0")/.."

out=build/screenshots
label=After
base=HEAD
clean=false
tests=()
while [ $# -gt 0 ]; do
    case "$1" in
        --as) label=${2:?--as needs a label}; shift 2 ;;
        --base) base=${2:?--base needs a revision}; shift 2 ;;
        --clean) clean=true; shift ;;
        -h|--help) sed -n '2,/^set /p' "$0" | sed '$d; s/^# \{0,1\}//'; exit 0 ;;
        -*) echo "Unknown option $1 (see --help)" >&2; exit 2 ;;
        *) tests+=("$1"); shift ;;
    esac
done
if [ ${#tests[@]} -eq 0 ]; then
    echo "Name a screenshot test, e.g. scripts/previewScreenshots.sh AccountsPanel (see --help)" >&2
    exit 2
fi
if [ "$label" = Before ] || [[ ! $label =~ ^[A-Za-z0-9._-]+$ ]]; then
    echo "A label is letters, digits, '.', '_' or '-', and not Before" >&2
    exit 2
fi
git rev-parse --verify -q "$base^{commit}" > /dev/null || { echo "No revision $base" >&2; exit 2; }
if $clean; then
    rm -rf "$out"
fi

# The test classes that take pictures with Paparazzi, not those that only measure its frames.
mapfile -t sources < <(find . \( -name build -o -name .git -o -name .gradle \) -prune -o \
    -path '*/src/test/*' -name '*.kt' -print | xargs grep -lE 'PaparazziScreenshotTest\(|[^A-Za-z]Paparazzi\(' | sort)

declare -A filters=()
modules=()
for test in "${tests[@]}"; do
    class=${test%%.*}
    method=""
    [[ $test == *.* ]] && method=${test#*.}
    found=false
    for source in "${sources[@]}"; do
        name=$(basename "$source" .kt)
        [[ $name == *"$class"* ]] || continue
        module=${source#./}
        module=${module%%/src/test/*}
        [ -n "${filters[$module]+set}" ] || modules+=("$module")
        filters[$module]+="*.$name${method:+.*$method*}"$'\n'
        found=true
    done
    $found || { echo "No screenshot test's class matches $class" >&2; exit 2; }
done

gradle=()
for module in "${modules[@]}"; do
    # Emptied, so the sheets read this run's pictures alone, and the tests can't count as done.
    rm -rf "$module/build/reports/paparazzi/debug"
    gradle+=(":${module//\//:}:testDebugUnitTest")
    while IFS= read -r filter; do
        [ -n "$filter" ] && gradle+=(--tests "$filter")
    done <<< "${filters[$module]}"
done

start=$SECONDS
status=0
# Two workers at most: a test's JVM takes up to 2 GB, and beside Gradle's and Kotlin's daemons,
# four of them run a 16 GB machine out of memory.
./gradlew --quiet --max-workers=2 "${gradle[@]}" || status=$?
if [ $status -ne 0 ]; then
    echo "The build or the tests failed (above); the sheets show what was drawn." >&2
fi
"${JAVA_HOME:+$JAVA_HOME/bin/}java" scripts/ScreenshotSheet.java "$out" "$label" "$base" "${modules[@]}"
echo "Drawn in $((SECONDS - start)) s"
exit $status
