#!/usr/bin/env bash
set -euo pipefail

# Safely rolls back .github/ workflow infrastructure to a prior wf-v* tag or commit SHA
# without modifying application source code, erasing Git history, or altering app release tags.

TARGET_REF="${1:-}"
if [ -z "$TARGET_REF" ]; then
  echo "Usage: $0 <wf-tag-or-commit-sha>" >&2
  exit 1
fi

if ! git rev-parse --verify "${TARGET_REF}^{commit}" >/dev/null 2>&1; then
  echo "ERROR: Target ref '$TARGET_REF' does not resolve to a valid commit." >&2
  exit 1
fi

BEFORE_SHA="$(git rev-parse HEAD)"
echo "Current HEAD before workflow rollback: $BEFORE_SHA"

# Verify clean working tree outside .github
if [ -n "$(git status --porcelain -- ':!.github')" ]; then
  echo "ERROR: Uncommitted changes exist outside .github/. Commit or stash app changes first." >&2
  exit 1
fi

# Restore strictly .github/ from target ref
git checkout "$TARGET_REF" -- .github/

# Ensure no app files were touched
APP_CHANGED="$(git diff --name-only -- ':!.github')"
if [ -n "$APP_CHANGED" ]; then
  echo "ERROR: Unexpected changes outside .github/: $APP_CHANGED" >&2
  exit 1
fi

echo "Workflow files under .github/ restored from '$TARGET_REF'."
echo "Review with: git diff --cached .github/ && git status"
echo "Commit cleanly with: git commit -m \"ci: rollback workflows to ${TARGET_REF} (from ${BEFORE_SHA:0:7})\""
