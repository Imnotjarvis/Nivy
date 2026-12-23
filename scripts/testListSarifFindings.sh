#!/bin/bash
# A serious CodeQL finding fails its check, and so stops the merge, unless it's a known false
# alarm: this gives the script a file with one finding, of a severity and with a list each time.
set -eu
script="$(cd "$(dirname "$0")" && pwd)/listSarifFindings.py"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
cd "$tmp"
mkdir -p config/codeql

# Lists a finding of severity $2 with $3 as the known false alarms, and expects the exit code $1.
expect() {
    local status=0 output
    printf '%s\n' "$3" > config/codeql/false-alarms.txt
    cat > found.sarif <<SARIF
{"runs": [{
  "tool": {"driver": {"name": "CodeQL"}, "extensions": [
    {"rules": [{"id": "java/rule", "properties": {"security-severity": "$2"}}]}]},
  "results": [{"ruleId": "java/rule", "message": {"text": "Found."}, "locations": [
    {"physicalLocation": {"artifactLocation": {"uri": "app/A.kt"}, "region": {"startLine": 7}}}]}]
}]}
SARIF
    output=$(python3 -I "$script" found.sarif 2>&1) || status=$?
    if [ "$status" -ne "$1" ]; then
        echo "Expected exit $1, got $status, for severity $2 with these false alarms: $3"
        echo "$output"
        exit 1
    fi
}

expect 0 5.0 "# none"
expect 1 7.0 "# none"
expect 1 9.8 "# none"
expect 0 9.8 "java/rule app/A.kt It can't be reached."
expect 1 9.8 "java/rule app/B.kt It can't be reached."
expect 1 9.8 "java/rule app/A.kt"
