#!/usr/bin/env bash
# Creates a new disposable local repository with an independent Git oracle.
set -euo pipefail
mode="${1:-unstaged}"
case "$mode" in unstaged|staged|mixed|reversal|clean) ;; *) printf 'Usage: %s [unstaged|staged|mixed|reversal|clean]\n' "$0" >&2; exit 2;; esac
# Do not inherit a caller's alternate index, worktree or repository configuration.
unset GIT_DIR GIT_WORK_TREE GIT_INDEX_FILE GIT_COMMON_DIR GIT_OBJECT_DIRECTORY GIT_ALTERNATE_OBJECT_DIRECTORIES GIT_PREFIX GIT_CONFIG GIT_CONFIG_COUNT GIT_CONFIG_PARAMETERS
repo="$(mktemp -d "${TMPDIR:-/tmp}/codetabs-git-fixture.XXXXXX")"
cd "$repo"
git init -q --template=
git config --local core.autocrlf false
git config --local core.hooksPath .git/no-hooks
mkdir -p .git/no-hooks
cat > codetabs-git-fixture.php <<'BASE'
<?php
// alpha
// old value
// bravo
// charlie
// remove me
// delta
// echo
BASE
git add -- codetabs-git-fixture.php
git -c user.name='CodeTabs Fixture' -c user.email='fixture@example.invalid' commit -q --no-gpg-sign -m 'Create synthetic fixture'
if [ "$mode" = mixed ]; then
    sed 's|// old value|// new value|' codetabs-git-fixture.php > .git/fixture-staged.txt
    cp .git/fixture-staged.txt codetabs-git-fixture.php
    git add -- codetabs-git-fixture.php
fi
if [ "$mode" != clean ]; then
cat > codetabs-git-fixture.php <<'CHANGED'
<?php
// alpha
// new value
// bravo
// inserted
// charlie
// delta
// echo
CHANGED
fi
if [ "$mode" = staged ] || [ "$mode" = reversal ]; then
    git add -- codetabs-git-fixture.php
fi
if [ "$mode" = reversal ]; then
    git show HEAD:codetabs-git-fixture.php > codetabs-git-fixture.php
fi
printf '\nScenario: %s\n' "$mode"
git status --short
printf '\nDisposable fixture directory (open as a separate IDE project):\n'
if ! pwd -W 2>/dev/null; then pwd; fi
printf '\nExpected change coordinates from local HEAD:\n'
git --no-pager diff --no-ext-diff --no-textconv --unified=0 HEAD -- codetabs-git-fixture.php
printf '\nNo files in the CodeTabs repository were changed.\n'
