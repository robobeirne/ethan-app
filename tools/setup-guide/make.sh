#!/bin/sh
# Builds the family setup guide: one picture per step, one PDF and the same words as text, in tools/setup-guide/out.
# Usage: GUIDE_SERVER=silo.example.com tools/setup-guide/make.sh   (SKIP_SCREENS=1 keeps the app screens of the last run)
set -e
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="$(mktemp -d)"
: "${GUIDE_SERVER:=silo.example.com}"
export GUIDE_SERVER
[ -n "$SKIP_SCREENS" ] || (cd "$ROOT" && ./gradlew -q :app:testEthanDebugUnitTest --tests '*GuideScreensTest*' -Proborazzi.test.record=true)
cp "$ROOT"/app/build/outputs/roborazzi/guide-*.png "$ROOT"/app/src/main/res/font/aurora_*.ttf "$WORK"/
# The app's pages as JPEG inside: the PDF goes to phones, and weighs a tenth.
python3 -c "import glob,sys;from PIL import Image;[Image.open(f).convert('RGB').save(f,'JPEG',quality=88) for f in glob.glob(sys.argv[1]+'/guide-*.png')]" "$WORK"
cp "$ROOT"/tools/setup-guide/build.py "$ROOT"/tools/setup-guide/style.css "$ROOT"/tools/setup-guide/shoot.js "$WORK"/
cd "$WORK" && python3 build.py && mkdir -p out && node shoot.js
mkdir -p "$ROOT/tools/setup-guide/out" && rm -f "$ROOT"/tools/setup-guide/out/* && cp out/* guide.txt "$ROOT/tools/setup-guide/out/"
echo "Guide: $ROOT/tools/setup-guide/out"
