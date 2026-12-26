#!/usr/bin/env bash
# Publishes the two signed apps and their checksums. The release stays a draft until all four files are up,
# so nobody meets half of one: a run once hit its time limit between the Fire TV file and the phone file.
# A release that already stands gets only the files it lacks. A file that people have by now is never replaced.
#
# From the environment: TAG, VERSION, SHA, NOTES (release-target.sh), BRAND_NAME, APK_NAME, PHONE_APK_NAME (brand.sh).
set -euo pipefail

files() { gh release view "$TAG" --json assets --jq '.assets[] | select(.state == "uploaded") | .name'; }

if ! gh release view "$TAG" > /dev/null 2>&1; then
  # --target makes the tag when the run came from the Run workflow button.
  if [ -n "$NOTES" ]; then
    gh release create "$TAG" --draft --title "$BRAND_NAME $VERSION" --target "$SHA" --notes-file "$NOTES"
  else
    gh release create "$TAG" --draft --title "$BRAND_NAME $VERSION" --target "$SHA" --generate-notes
  fi
fi

# The phone files go up after the TV files, so the TV file stays first in upload order:
# Fire TV updaters up to 0.47 take the first .apk in the release.
for app in "$APK_NAME" "$PHONE_APK_NAME"; do
  up="$(files)"
  if grep -Fxq "$app" <<< "$up" && grep -Fxq "$app.sha256" <<< "$up"; then echo "$app is up already."; continue; fi
  # An app and its checksum belong together: a second build of the same commit is not the same file to the byte.
  gh release upload "$TAG" "$app" "$app.sha256" --clobber
done

up="$(files)"
for f in "$APK_NAME" "$APK_NAME.sha256" "$PHONE_APK_NAME" "$PHONE_APK_NAME.sha256"; do
  grep -Fxq "$f" <<< "$up" || { echo "$f is not on the release."; exit 1; }
done
gh release edit "$TAG" --draft=false --latest
echo "Published $BRAND_NAME $VERSION with four files."
