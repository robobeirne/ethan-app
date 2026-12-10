#!/usr/bin/env bash
# Publishes the public source tree to the public repository: clones it, replaces
# its files with a fresh export of HEAD, commits and pushes. Run it from a clean
# checkout of main after a version is merged. Then start the Release workflow in
# the public repository.
#
#   tools/publish-aurora.sh            # commit and push
#   tools/publish-aurora.sh --dry-run  # stop before the push and show the change
set -euo pipefail

BRAND="${EXPORT_BRAND:-aurora}"
ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

REPO="$(sed -n 's/^updateRepo=//p' "brands/$BRAND.properties" | head -1 | tr -d '\r')"
printf '%s' "$REPO" | grep -Eq '^[A-Za-z0-9._-]+/[A-Za-z0-9._-]+$' || { echo "brands/$BRAND.properties needs updateRepo=owner/name"; exit 1; }
VERSION="$(sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' app/build.gradle.kts | head -1)"
[ -z "$(git status --porcelain)" ] || { echo "Commit or discard local changes first: the export reads HEAD."; exit 1; }

WORK="$(mktemp -d)"
trap 'rm -rf "$WORK"' EXIT
git clone --quiet "${PUBLIC_REMOTE:-https://github.com/$REPO.git}" "$WORK/public"
EXPORT_BRAND="$BRAND" tools/export-public.sh "$WORK/public"

cd "$WORK/public"
git checkout --quiet -B main
git add -A
if git diff --cached --quiet; then echo "The public repository already matches this commit."; exit 0; fi
git commit --quiet -m "$(sed -n 's/^name=//p' "$ROOT/brands/$BRAND.properties" | head -1) $VERSION"
git --no-pager show --stat --format='%h %s' HEAD | tail -5
if [ "${1:-}" = "--dry-run" ]; then echo "Dry run: nothing pushed."; exit 0; fi
git push --quiet origin main
echo "Pushed $VERSION to https://github.com/$REPO. Next: Actions > Release > Run workflow there, version $VERSION."
