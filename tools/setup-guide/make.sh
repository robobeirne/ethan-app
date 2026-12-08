#!/bin/sh
# Builds the WhatsApp setup guide: 9 portrait images in tools/setup-guide/out.
# Usage: GUIDE_SERVER=silo.example.com tools/setup-guide/make.sh
set -e
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
WORK="$(mktemp -d)"
: "${GUIDE_SERVER:=silo.example.com}"
export GUIDE_SERVER
(cd "$ROOT" && ./gradlew -q :app:recordRoborazziDebug --tests '*GuideScreensTest*')
cp "$ROOT"/app/build/outputs/roborazzi/guide-*.png "$ROOT"/app/src/main/res/font/inter_*.ttf "$WORK"/
cp "$ROOT"/tools/setup-guide/build.py "$ROOT"/tools/setup-guide/style.css "$ROOT"/tools/setup-guide/shoot.js "$WORK"/
python3 - "$ROOT/app/src/main/res/drawable-xhdpi/banner.png" "$WORK/logo.png" <<'PY'
import sys
from PIL import Image
im = Image.open(sys.argv[1]).convert("RGBA"); bg = im.getpixel((5, 5)); px = im.load()
for y in range(im.height):
    for x in range(im.width):
        r, g, b, a = px[x, y]; d = max(abs(r - bg[0]), abs(g - bg[1]), abs(b - bg[2]))
        if d < 40: px[x, y] = (r, g, b, int(255 * d / 40))
im.crop(im.getbbox()).save(sys.argv[2])
PY
cd "$WORK" && python3 build.py >/dev/null && mkdir -p out && node shoot.js
mkdir -p "$ROOT/tools/setup-guide/out" && cp out/*.png "$ROOT/tools/setup-guide/out/"
echo "Guide images: $ROOT/tools/setup-guide/out"
