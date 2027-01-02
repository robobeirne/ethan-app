#!/usr/bin/env python3
"""Cuts Natural Earth's 1:110m countries down to the table the Cinema passport draws.

Natural Earth is in the public domain (naturalearthdata.com). Get the file once:
  ne_110m_admin_0_countries.geojson from github.com/nvkelso/natural-earth-vector (folder geojson)
Keep it outside the repository, in a folder of its own, and run (standard library only):
  python3 -I tools/passport-map/make.py <the .geojson> silo/src/commonMain/kotlin/app/aurora/silo/lounge/WorldShapes.kt

What it writes: one line for each place, "code|name|continent|counted|rings".
  continent  0 Africa, 1 Asia, 2 Europe, 3 North America, 4 Oceania, 5 South America
  counted    1 for the 193 members of the United Nations and its two observer states, else 0
  rings      outlines apart by spaces, in the Equal Earth projection on a grid 4000 wide, whole numbers.
             Each is the first corner and then the step to every next one, x then y. A number is written
             as in Google's polyline format, on an alphabet that needs no escape in a Kotlin string.
             A place too small for this scale has one corner alone: it is drawn as a dot.
"""
import json
import math
import sys

WIDTH = 4000
TOP, FOOT = 84.0, -57.0
ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
CONTINENTS = ["Africa", "Asia", "Europe", "North America", "Oceania", "South America"]
# Shapes the file holds that are no place a film comes from.
DROP = {"ATA", "ATF"}
# Shapes with no code of their own, drawn with the country whose code covers them.
MERGE = {"CYN": "CY", "SOL": "SO"}
# Codes the file writes in a way of its own.
CODES = {"TWN": "TW", "FRA": "FR", "NOR": "NO", "KOS": "XK"}
# Not members of the United Nations, nor observer states: lit when watched, not counted in the 195.
UNCOUNTED = {"EH", "FK", "GL", "NC", "PR", "TW", "XK"}
NAMES = {
    "US": "United States", "GB": "United Kingdom", "KR": "South Korea", "KP": "North Korea", "RU": "Russia", "LA": "Laos",
    "BN": "Brunei", "CD": "DR Congo", "CG": "Congo", "CI": "Ivory Coast", "CZ": "Czechia", "BA": "Bosnia and Herzegovina",
    "DO": "Dominican Republic", "CF": "Central African Republic", "GQ": "Equatorial Guinea", "SS": "South Sudan",
    "SB": "Solomon Islands", "TT": "Trinidad and Tobago", "AE": "United Arab Emirates", "MK": "North Macedonia",
    "SZ": "Eswatini", "TL": "East Timor", "FK": "Falkland Islands", "EH": "Western Sahara", "PS": "Palestine",
    "GM": "The Gambia", "BS": "The Bahamas", "TW": "Taiwan", "SY": "Syria", "IR": "Iran", "VN": "Vietnam", "MD": "Moldova",
    "TZ": "Tanzania", "VE": "Venezuela", "BO": "Bolivia", "TR": "Turkey", "CY": "Cyprus", "SO": "Somalia",
}
# Too small for 1:110m: (code, name, continent, counted, latitude, longitude).
DOTS = [
    ("AD", "Andorra", 2, 1, 42.5, 1.5), ("AG", "Antigua and Barbuda", 3, 1, 17.1, -61.8), ("BH", "Bahrain", 1, 1, 26.0, 50.55),
    ("BB", "Barbados", 3, 1, 13.2, -59.55), ("CV", "Cape Verde", 0, 1, 15.1, -23.6), ("KM", "Comoros", 0, 1, -11.9, 43.9),
    ("DM", "Dominica", 3, 1, 15.4, -61.35), ("GD", "Grenada", 3, 1, 12.1, -61.7), ("KI", "Kiribati", 4, 1, 1.45, 173.0),
    ("LI", "Liechtenstein", 2, 1, 47.15, 9.55), ("MV", "Maldives", 1, 1, 3.2, 73.2), ("MT", "Malta", 2, 1, 35.9, 14.4),
    ("MH", "Marshall Islands", 4, 1, 7.1, 171.2), ("MU", "Mauritius", 0, 1, -20.3, 57.6), ("FM", "Micronesia", 4, 1, 6.9, 158.2),
    ("MC", "Monaco", 2, 1, 43.73, 7.42), ("NR", "Nauru", 4, 1, -0.53, 166.93), ("PW", "Palau", 4, 1, 7.5, 134.6),
    ("KN", "Saint Kitts and Nevis", 3, 1, 17.3, -62.7), ("LC", "Saint Lucia", 3, 1, 13.9, -61.0),
    ("VC", "Saint Vincent and the Grenadines", 3, 1, 13.2, -61.2), ("WS", "Samoa", 4, 1, -13.8, -172.1),
    ("SM", "San Marino", 2, 1, 43.94, 12.46), ("ST", "São Tomé and Príncipe", 0, 1, 0.3, 6.6), ("SC", "Seychelles", 0, 1, -4.65, 55.45),
    ("SG", "Singapore", 1, 1, 1.35, 103.8), ("TO", "Tonga", 4, 1, -21.2, -175.2), ("TV", "Tuvalu", 4, 1, -8.5, 179.2),
    ("VA", "Vatican City", 2, 1, 41.9, 12.45),
    ("HK", "Hong Kong", 1, 0, 22.3, 114.2), ("MO", "Macau", 1, 0, 22.2, 113.55), ("FO", "Faroe Islands", 2, 0, 62.0, -6.8),
    ("GI", "Gibraltar", 2, 0, 36.14, -5.35), ("IM", "Isle of Man", 2, 0, 54.2, -4.5), ("JE", "Jersey", 2, 0, 49.2, -2.1),
    ("GG", "Guernsey", 2, 0, 49.45, -2.55), ("BM", "Bermuda", 3, 0, 32.3, -64.75), ("KY", "Cayman Islands", 3, 0, 19.3, -81.25),
    ("AW", "Aruba", 3, 0, 12.5, -69.97), ("CW", "Curaçao", 3, 0, 12.2, -69.0), ("GP", "Guadeloupe", 3, 0, 16.25, -61.55),
    ("MQ", "Martinique", 3, 0, 14.65, -61.0), ("RE", "Réunion", 0, 0, -21.1, 55.5), ("PF", "French Polynesia", 4, 0, -17.6, -149.4),
    ("GU", "Guam", 4, 0, 13.45, 144.8), ("VI", "US Virgin Islands", 3, 0, 18.3, -64.9), ("AS", "American Samoa", 4, 0, -14.3, -170.7),
]

A1, A2, A3, A4 = 1.340264, -0.081106, 0.000893, 0.003796
M = math.sqrt(3) / 2


def equal_earth(lon, lat):
    t = math.asin(M * math.sin(math.radians(lat)))
    t2 = t * t
    t6 = t2 * t2 * t2
    x = math.radians(lon) * math.cos(t) / (M * (A1 + 3 * A2 * t2 + t6 * (7 * A3 + 9 * A4 * t2)))
    y = t * (A1 + A2 * t2 + t6 * (A3 + A4 * t2))
    return x, y


X_MAX = equal_earth(180, 0)[0]
SCALE = WIDTH / (2 * X_MAX)
Y_TOP = equal_earth(0, TOP)[1]
HEIGHT = round((Y_TOP - equal_earth(0, FOOT)[1]) * SCALE)


def grid(lon, lat):
    x, y = equal_earth(max(-180.0, min(180.0, lon)), max(FOOT, min(TOP, lat)))
    return (x + X_MAX) * SCALE, (Y_TOP - y) * SCALE


# Where the map looks when one continent is chosen: west, north, east and south in degrees, in the order of CONTINENTS.
VIEWS = [(-22, 39, 56, -37), (24, 57, 150, -12), (-26, 72, 48, 33), (-170, 76, -50, 6), (108, 2, 180, -49), (-84, 14, -32, -57)]


def thin(points, tolerance):
    """Douglas and Peucker: corners that move the line less than [tolerance] go."""
    if len(points) < 3:
        return points
    keep = [False] * len(points)
    keep[0] = keep[-1] = True
    stack = [(0, len(points) - 1)]
    while stack:
        a, b = stack.pop()
        ax, ay = points[a]
        bx, by = points[b]
        dx, dy = bx - ax, by - ay
        length = math.hypot(dx, dy)
        far, at = 0.0, -1
        for i in range(a + 1, b):
            px, py = points[i]
            d = math.hypot(px - ax, py - ay) if length == 0 else abs(dx * (ay - py) - (ax - px) * dy) / length
            if d > far:
                far, at = d, i
        if far > tolerance:
            keep[at] = True
            stack.append((a, at))
            stack.append((at, b))
    return [p for p, k in zip(points, keep) if k]


def area(ring):
    return abs(sum(ring[i][0] * ring[(i + 1) % len(ring)][1] - ring[(i + 1) % len(ring)][0] * ring[i][1] for i in range(len(ring)))) / 2


def number(n):
    n = (n << 1) ^ (n >> 63)
    out = ""
    while n >= 32:
        out += ALPHABET[32 | (n & 31)]
        n >>= 5
    return out + ALPHABET[n]


def written(ring):
    out, px, py = "", 0, 0
    for x, y in ring:
        out += number(x - px) + number(y - py)
        px, py = x, y
    return out


def main(source, target):
    features = json.load(open(source, encoding="utf-8"))["features"]
    places = {}
    for f in features:
        p, g = f["properties"], f["geometry"]
        a3 = p["ADM0_A3"]
        if a3 in DROP:
            continue
        code = MERGE.get(a3) or CODES.get(a3) or p["ISO_A2"]
        if len(code) != 2 or not code.isalpha():
            raise SystemExit("no code for " + p["NAME_LONG"])
        polygons = g["coordinates"] if g["type"] == "MultiPolygon" else [g["coordinates"]]
        rings = []
        for polygon in polygons:
            outer = thin([grid(lon, lat) for lon, lat in polygon[0]], 0.6)
            whole = []
            for x, y in outer:
                q = (round(x), round(y))
                if not whole or whole[-1] != q:
                    whole.append(q)
            if len(whole) > 1 and whole[0] == whole[-1]:
                whole.pop()
            if len(whole) >= 3:
                rings.append(whole)
        place = places.setdefault(code, {"rings": []})
        place["rings"] += rings
        if a3 not in MERGE:
            place["name"] = NAMES.get(code, p["NAME_LONG"])
            place["continent"] = CONTINENTS.index("Europe" if code == "RU" else p["CONTINENT"])
            place["counted"] = 0 if code in UNCOUNTED else 1
    lines = []
    for code in sorted(places):
        place = places[code]
        rings = sorted(place["rings"], key=area, reverse=True)
        # Islands under six squares of the grid go, but never a country's only land.
        rings = [r for i, r in enumerate(rings) if i == 0 or area(r) >= 6.0]
        lines.append("%s|%s|%d|%d|%s" % (code, place["name"], place["continent"], place["counted"], " ".join(written(r) for r in rings)))
    for code, name, continent, counted, lat, lon in DOTS:
        if code in places:
            raise SystemExit(code + " has a shape already")
        x, y = grid(lon, lat)
        lines.append("%s|%s|%d|%d|%s" % (code, name, continent, counted, written([(round(x), round(y))])))
    lines.sort()
    counted = sum(1 for line in lines if line.split("|")[3] == "1")
    if counted != 195:
        raise SystemExit("counted %d, not 195" % counted)
    for line in lines:
        if any(c in line for c in '"\\$'):
            raise SystemExit("a sign Kotlin would read: " + line[:40])
    parts, now = [], ""
    for line in lines:
        if len(now) + len(line) + 1 > 50000:
            parts.append(now)
            now = ""
        now += line + "\n"
    parts.append(now)
    with open(target, "w", encoding="utf-8") as out:
        out.write("package app.aurora.silo.lounge\n\n")
        out.write("// Written by tools/passport-map/make.py from Natural Earth 1:110m (public domain). Change the tool, not this file.\n")
        out.write("internal object WorldShapes {\n")
        out.write("    const val WIDTH = %d\n    const val HEIGHT = %d\n    const val COUNTED = %d\n" % (WIDTH, HEIGHT, counted))
        views = []
        for west, north, east, south in VIEWS:
            xs = [grid(lon, lat)[0] for lon in (west, east) for lat in (north, south)]
            views += [round(min(xs)), round(grid(0, north)[1]), round(max(xs)), round(grid(0, south)[1])]
        out.write("    /** Left, top, right and foot of each continent's view, on the grid. */\n")
        out.write("    val views: List<Int> get() = listOf(%s)\n" % ", ".join(str(v) for v in views))
        for i, part in enumerate(parts):
            out.write("    private const val PART_%d = \"\"\"%s\"\"\"\n" % (i, part))
        out.write("    val parts: List<String> get() = listOf(%s)\n}\n" % ", ".join("PART_%d" % i for i in range(len(parts))))
    size = sum(len(p.encode("utf-8")) for p in parts)
    print("%d places, %d counted, %d bytes in %d parts, grid %d x %d" % (len(lines), counted, size, len(parts), WIDTH, HEIGHT))


if __name__ == "__main__":
    if len(sys.argv) != 3:
        raise SystemExit(__doc__)
    main(sys.argv[1], sys.argv[2])
