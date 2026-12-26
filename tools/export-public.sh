#!/usr/bin/env bash
# Writes the public Aurora source tree into a folder, ready to commit to the
# public repository. Only files committed at HEAD are read, so nothing that sits
# untracked in a working copy (keys, server addresses, APKs) is ever copied.
#
#   tools/export-public.sh /path/to/aurora-checkout
#
# The folder may hold a .git directory and nothing else that matters: every
# other file in it is replaced. The script stops with an error when the result
# still names another brand, holds a secret file or contains a built-in server.
set -euo pipefail

OUT="${1:?usage: tools/export-public.sh <folder>}"
BRAND="${EXPORT_BRAND:-aurora}"
ROOT="$(git rev-parse --show-toplevel)"
cd "$ROOT"

[ -f "brands/$BRAND.properties" ] || { echo "brands/$BRAND.properties is missing."; exit 1; }
mkdir -p "$OUT"
OUT="$(cd "$OUT" && pwd)"
case "$OUT/" in "$ROOT/"*) echo "Choose a folder outside this repository."; exit 1;; esac

# Empty the folder, keeping its .git.
find "$OUT" -mindepth 1 -maxdepth 1 ! -name .git -exec rm -rf {} +

# The public tree: the app, its build files, and the documents written for everyone.
git archive HEAD -- \
  README.md CHANGELOG.md LICENSE THIRD-PARTY-NOTICES.md CONTRIBUTING.md .gitignore \
  build.gradle.kts settings.gradle.kts gradle.properties gradlew gradlew.bat gradle \
  app silo touch phone phone-e2e ios "brands/$BRAND.properties" \
  docs/server-setup.md docs/brands.md docs/releasing.md docs/best-of-the-year.md docs/design-scores.md docs/screens-overview.png docs/screenshots docs/release-notes docs/store \
  .github/workflows .github/scripts tools/fake-silo \
  | tar -x -C "$OUT"

# One brand only.
for d in "$OUT"/app/src/*/; do
  n="$(basename "$d")"
  # store is no brand: the manifest overlay of a store build (-Pstore=true).
  case "$n" in main|test|store|"$BRAND") ;; *) rm -rf "$d";; esac
done
printf '%s\n' "$BRAND" > "$OUT/brands/default"

# Screenshots: only the ones a public document shows. The full set is large,
# and the test suite writes every screen to app/build/outputs/roborazzi.
for f in "$OUT"/docs/screenshots/*.png; do
  [ -e "$f" ] || continue
  n="$(basename "$f")"
  grep -rqF "docs/screenshots/$n" "$OUT" --include='*.md' || grep -rqF "screenshots/$n" "$OUT/docs" --include='*.md' || rm -f "$f"
done

# Release notes from the first public version on.
FIRST="${EXPORT_FIRST_VERSION:-0.32.0}"
for f in "$OUT"/docs/release-notes/v*.md; do
  [ -e "$f" ] || continue
  v="$(basename "$f" .md)"; v="${v#v}"
  if [ "$(printf '%s\n%s\n' "$FIRST" "$v" | sort -V | head -1)" != "$FIRST" ]; then rm -f "$f"; fi
done

fail=0

# 1. No other brand by name, in file contents or file names.
OTHERS="$(ls brands/*.properties | xargs -n1 basename | sed 's/\.properties$//' | grep -v -x "$BRAND" || true)"
for o in $OTHERS; do
  cap="$(printf '%s' "${o:0:1}" | tr '[:lower:]' '[:upper:]')${o:1}"
  up="$(printf '%s' "$o" | tr '[:lower:]' '[:upper:]')"
  # A film-maker in the directors list shares a first name with one brand.
  hits="$(grep -rnI -E "$o|$cap|$up" "$OUT" --exclude-dir=.git | grep -v -E "$cap Coen" || true)"
  names="$(find "$OUT" -path "$OUT/.git" -prune -o -iname "*$o*" -print)"
  if [ -n "$hits$names" ]; then
    echo "The export still names the brand \"$o\":"; printf '%s\n' "$hits" | sed -n '1,20p'; printf '%s\n' "$names" | sed -n '1,10p'; fail=1
  fi
done

# 2. No secret or private file.
bad="$(find "$OUT" -path "$OUT/.git" -prune -o -type f \( -name '*.jks' -o -name '*.keystore' -o -name 'keystore.properties' -o -name '*.local.properties' -o -name 'family.properties' -o -name 'local.properties' -o -name '*.apk' -o -name '*.sha256' -o -name '*.csv' -o -iname '*whatsapp*' -o -name 'guide-*' \) -print)"
if [ -n "$bad" ]; then echo "The export holds files that must stay private:"; printf '%s\n' "$bad"; fail=1; fi

# 3. No built-in server address known to this working copy.
for f in brands/*.local.properties family.properties; do
  [ -f "$f" ] || continue
  host="$(sed -n 's/^server=//p' "$f" | sed -E 's#^[a-z]+://##; s#[/:].*$##' | head -1)"
  [ -n "$host" ] || continue
  if grep -rqa -F "$host" "$OUT" --exclude-dir=.git; then echo "The export contains the server address from $f."; fail=1; fi
done

[ "$fail" = 0 ] || { echo "Export stopped. Fix the lines above and run again."; exit 1; }
echo "Exported the $BRAND tree to $OUT: $(find "$OUT" -path "$OUT/.git" -prune -o -type f -print | wc -l) files."
