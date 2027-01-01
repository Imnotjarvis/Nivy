#!/bin/bash
# Decides whether a CI run has anything to do. Prints "run=true" or "run=false" (for $GITHUB_OUTPUT)
# and a reason on stderr. Only these runs have nothing to do: maintenance actions, nightlies without
# new commits, and pushes to the default branch that only change docs.
# A push to another branch runs everything, whatever it changes: a skipped check counts as passed,
# and main takes a branch by the checks of its last commit alone. So one that skipped any would hide
# what the push before it broke. Gradle's build cache keeps such a run short.
# Env (set by build.yml): EVENT, ACTION, REF, DEFAULT_BRANCH, BEFORE, GITHUB_SHA
set -uo pipefail
cd "$(dirname "$0")/.." || exit 1

run=true
case "$EVENT" in
    schedule)
        if [ "$(git log -1 --format=%ct)" -lt $(( $(date +%s) - 26 * 3600 )) ]; then
            run=false reason="nightly: no commits in the last day, nothing to do"
        else
            reason="nightly: everything"
        fi
        ;;
    workflow_dispatch)
        case "${ACTION:-build}" in
            build) reason="manual run: everything" ;;
            *) run=false reason="maintenance action '$ACTION' only" ;;
        esac
        ;;
    push)
        if [ "$REF" != "refs/heads/$DEFAULT_BRANCH" ]; then
            reason="branch push: everything"
        # Changed paths that can't be read count as a change to more than docs.
        elif grep -qvE '\.md$|^docs/|^LICENSE$' <<< "$(scripts/changedPaths.sh || echo everything)"; then
            reason="push to $DEFAULT_BRANCH: everything"
        else
            run=false reason="push to $DEFAULT_BRANCH: only docs changed, nothing to build"
        fi
        ;;
    *) reason="$EVENT: everything" ;;
esac

echo "run=$run"
echo "$reason (run=$run)" >&2
