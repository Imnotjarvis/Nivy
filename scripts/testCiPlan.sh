#!/bin/bash
# Every push to a branch runs everything, and one to main nothing if it only changes docs: this gives
# the script a repository with a commit of each kind, and the pushes that bring them.
set -eu
scripts=$(cd "$(dirname "$0")" && pwd)
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT
mkdir "$tmp/scripts"
cp "$scripts/ciPlan.sh" "$scripts/changedPaths.sh" "$tmp/scripts"
cd "$tmp"
git init -q
git remote add origin .
export GIT_AUTHOR_NAME=test GIT_AUTHOR_EMAIL=test@localhost
export GIT_COMMITTER_NAME=test GIT_COMMITTER_EMAIL=test@localhost

# Commits a change to the file $1, and prints the commit.
change() {
    mkdir -p "$(dirname "$1")"
    echo "$1" >> "$1"
    git add "$1"
    git commit -qm "$1"
    git rev-parse HEAD
}

# Pushes the commits after $3, up to $4, to the branch $2, and expects "run=$1" and nothing else.
expect() {
    local plan
    plan=$(EVENT=push REF="refs/heads/$2" DEFAULT_BRANCH=main BEFORE="$3" GITHUB_SHA="$4" \
        scripts/ciPlan.sh 2> /dev/null)
    if [ "$plan" != "run=$1" ]; then
        echo "Expected run=$1, got $plan, for a push to $2 that changes:"
        git diff --name-only "$3" "$4"
        exit 1
    fi
}

first=$(change README.md)
docs=$(change docs/install.md)
test=$(change feature/home/src/test/java/HomeTest.kt)
code=$(change feature/accounts/src/main/java/Accounts.kt)

expect true claude/branch "$first" "$docs"
expect true claude/branch "$docs" "$test"
expect true claude/branch "$test" "$code"
expect false main "$first" "$docs"
expect true main "$first" "$code"
