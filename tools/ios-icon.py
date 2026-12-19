#!/usr/bin/env python3
"""Draws the iPhone app icon from the Android mark (app/src/main/res/drawable/mark.xml).

An iOS icon fills its square and the system rounds its corners, so the mark is centred on its own
bounds with the margin a launcher gives it: 86 units of the mark's box across the 1024 pixels. Run from the repository root:
    python3 tools/ios-icon.py
"""
from PIL import Image, ImageDraw

SIZE, SS = 1024, 4
BG = (0x0B, 0x0A, 0x09)
# x, top and bottom of each bar in the mark's 108-unit box; every bar is 14 units wide with round ends.
BARS = [(33, 39, 83, (0x52, 0xE8, 0xB4)), (50, 27, 83, (0xF3, 0xEF, 0xE9)), (67, 45, 83, (0x9B, 0x7B, 0xFF))]

def main():
    big = SIZE * SS
    k = big / 86.0
    cx = (min(b[0] for b in BARS) + max(b[0] for b in BARS) + 14) / 2
    cy = (min(b[1] for b in BARS) + max(b[2] for b in BARS)) / 2
    ox, oy = cx - 43, cy - 43
    img = Image.new("RGB", (big, big), BG)
    d = ImageDraw.Draw(img)
    for x, top, bottom, colour in BARS:
        box = [(x - ox) * k, (top - oy) * k, (x + 14 - ox) * k, (bottom - oy) * k]
        d.rounded_rectangle(box, radius=7 * k, fill=colour)
    img.resize((SIZE, SIZE), Image.LANCZOS).save("ios/app/Assets.xcassets/AppIcon.appiconset/icon-1024.png", optimize=True)

if __name__ == "__main__":
    main()
