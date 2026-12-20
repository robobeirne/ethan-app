#!/usr/bin/env bash
# Reads the brand this checkout releases (brands/default) and writes its values
# to the job environment: BRAND (the key), VARIANT (the key with a capital, as
# Gradle task names want it), BRAND_NAME, APK_NAME (the Fire TV app) and
# PHONE_APK_NAME (the phone and tablet app: APK_NAME with _phone before .apk).
# The underscore sorts after the dot, so the TV file comes first in a release's
# list by name too: Fire TV updaters up to 0.47 take the first .apk they see.
set -euo pipefail

[ -f brands/default ] || { echo "brands/default is missing: this commit has no brands."; exit 1; }
BRAND="$(tr -d '[:space:]' < brands/default)"
printf '%s' "$BRAND" | grep -Eq '^[a-z][a-z0-9]{0,30}$' || { echo "brands/default must hold one lower-case word."; exit 1; }
FILE="brands/$BRAND.properties"
[ -f "$FILE" ] || { echo "$FILE is missing."; exit 1; }

value() { sed -n "s/^$1=//p" "$FILE" | head -1 | tr -d '\r'; }
NAME="$(value name)"
APK="$(value apk)"
[ -n "$NAME" ] || { echo "$FILE needs name="; exit 1; }
[ -n "$APK" ] || APK="$BRAND.apk"
printf '%s' "$APK" | grep -Eq '^[A-Za-z0-9._-]+\.apk$' || { echo "apk= in $FILE must be a plain file name ending in .apk"; exit 1; }
printf '%s' "$NAME" | grep -Eq '^[A-Za-z0-9 ._-]+$' || { echo "name= in $FILE must use letters, digits, spaces, dots and dashes."; exit 1; }

PHONE_APK="${APK%.apk}_phone.apk"
echo "Brand $BRAND: $NAME, released as $APK and $PHONE_APK."
{
  echo "BRAND=$BRAND"
  echo "VARIANT=$(printf %s "${BRAND:0:1}" | tr a-z A-Z)${BRAND:1}"
  echo "BRAND_NAME=$NAME"
  echo "APK_NAME=$APK"
  echo "PHONE_APK_NAME=$PHONE_APK"
} >> "${GITHUB_ENV:-/dev/stdout}"
