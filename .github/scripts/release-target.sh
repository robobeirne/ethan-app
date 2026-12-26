#!/usr/bin/env bash
# Decides what the Release workflow publishes: the tag, the version, the commit
# and the notes file. Then checks that commit out.
#
# A tag push releases the tagged commit. The Run workflow button takes a version
# and finds the commit. Every value read from the outside arrives through the
# environment, never through the script text.
set -euo pipefail

MAIN="${RELEASE_MAIN_REF:-origin/main}"

version_at() {
  git show "$1:app/build.gradle.kts" 2>/dev/null | sed -n 's/.*versionName = "\([^"]*\)".*/\1/p' | head -1
}

if [ "${GITHUB_EVENT_NAME:-}" = "workflow_dispatch" ]; then
  VERSION="${INPUT_VERSION#v}"
  if ! printf '%s' "$VERSION" | grep -Eq '^[0-9]+\.[0-9]+\.[0-9]+$'; then
    echo "The version must look like 0.26.0."; exit 1
  fi
  TAG="v$VERSION"
  # A release that stopped halfway is finished from the commit its tag names.
  BEGUN="$(git rev-parse --verify --quiet "refs/tags/$TAG^{commit}" || true)"
  if [ -n "${INPUT_COMMIT:-}" ]; then
    if ! printf '%s' "$INPUT_COMMIT" | grep -Eq '^[0-9a-fA-F]{7,40}$'; then
      echo "The commit must be a hash of 7 to 40 characters."; exit 1
    fi
    SHA="$(git rev-parse --verify --quiet "$INPUT_COMMIT^{commit}")" || { echo "No commit $INPUT_COMMIT in this repository."; exit 1; }
    git merge-base --is-ancestor "$SHA" "$MAIN" || { echo "Commit $SHA is not on main."; exit 1; }
    [ -z "$BEGUN" ] || [ "$BEGUN" = "$SHA" ] || { echo "Tag $TAG names commit $BEGUN, not $SHA."; exit 1; }
  elif [ -n "$BEGUN" ]; then
    SHA="$BEGUN"
  else
    SHA=""
    while read -r c; do
      if [ "$(version_at "$c")" = "$VERSION" ]; then SHA="$c"; break; fi
    done < <(git rev-list --first-parent "$MAIN")
    [ -n "$SHA" ] || { echo "No commit on main has versionName $VERSION."; exit 1; }
  fi
else
  TAG="$GITHUB_REF_NAME"
  VERSION="${TAG#v}"
  SHA="$GITHUB_SHA"
fi

FOUND="$(version_at "$SHA")"
if [ "$FOUND" != "$VERSION" ]; then
  echo "Commit $SHA holds versionName ${FOUND:-none}, not $VERSION."; exit 1
fi

# A release is whole with four files on it: two apps, each with its checksum. One that lacks some is finished.
if [ -z "${RELEASE_DRY_RUN:-}" ]; then
  WHOLE="$(gh api "repos/$GITHUB_REPOSITORY/releases?per_page=50" --jq "any(.[]; .tag_name == \"$TAG\" and (.draft | not) and (.assets | length >= 4))")"
  [ "$WHOLE" = "false" ] || { echo "Release $TAG exists already."; exit 1; }
fi

# An earlier run counts for the tests only if it is this workflow's, on this very commit, and every job's tests passed.
TESTED=false
if [ -n "${INPUT_TESTED:-}" ]; then
  printf '%s' "$INPUT_TESTED" | grep -Eq '^[0-9]+$' || { echo "The earlier run must be a number."; exit 1; }
  RUN="$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$INPUT_TESTED" --jq '"\(.path) \(.head_sha)"')"
  [ "$RUN" = ".github/workflows/release.yml $SHA" ] || { echo "Run $INPUT_TESTED is no Release run on commit $SHA: $RUN"; exit 1; }
  TESTED="$(gh api "repos/$GITHUB_REPOSITORY/actions/runs/$INPUT_TESTED/jobs?per_page=100" \
    --jq '[.jobs[].steps[] | select(.name == "Tests") | .conclusion] | length > 0 and all(. == "success")')"
  [ "$TESTED" = "true" ] || { echo "Run $INPUT_TESTED did not pass every test."; exit 1; }
fi

# The notes are read here, from the branch the run started on, so a version
# older than its notes file still gets the notes.
NOTES=""
if [ -f "docs/release-notes/$TAG.md" ]; then
  NOTES="${RUNNER_TEMP:-/tmp}/release-notes.md"
  cp "docs/release-notes/$TAG.md" "$NOTES"
fi

echo "Releasing $TAG from commit $SHA. Notes: ${NOTES:-written by GitHub}. Tests passed before: $TESTED."

if [ -n "${RELEASE_DRY_RUN:-}" ]; then exit 0; fi

git checkout --quiet --detach "$SHA"
{
  echo "TAG=$TAG"
  echo "VERSION=$VERSION"
  echo "SHA=$SHA"
  echo "NOTES=$NOTES"
  echo "TESTED=$TESTED"
} >> "$GITHUB_ENV"
