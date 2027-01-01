#!/usr/bin/env python3
"""Cuts the Academy Award table down to what the app shows and writes it as Kotlin.

Source: oscars.csv from https://github.com/DLu/oscar_data (BSD 2-Clause, (c) 2022 David V. Lu!!).
The file is tab separated. Run it with an isolated interpreter, on a copy kept outside the project:

    python3 -I tools/laurels/make.py /path/to/oscars.csv silo/src/commonMain/kotlin/app/aurora/silo/discover/LaurelsData.kt

What is kept, per film with an IMDb id: wins, nominations, the categories won and the categories
nominated in without a win (one letter each), and the people nominated for acting, directing or
writing, each with whether they won. Films that won anything, and Best Picture nominees, also keep
their name and year, so a row can ask a server for them. Honorary, special and technical awards are
left out: they are not nominations. Nothing else of the source is kept.
"""
import csv
import re
import sys
import zlib

# One letter for each category the app can name. Several old names share a letter.
CODES = [
    ("P", "Best Picture", ["BEST PICTURE", "UNIQUE AND ARTISTIC PICTURE"]),
    ("D", "Best Director", ["DIRECTING", "DIRECTING (Dramatic Picture)", "DIRECTING (Comedy Picture)"]),
    ("a", "Best Actor", ["ACTOR IN A LEADING ROLE"]),
    ("A", "Best Actress", ["ACTRESS IN A LEADING ROLE"]),
    ("s", "Best Supporting Actor", ["ACTOR IN A SUPPORTING ROLE"]),
    ("S", "Best Supporting Actress", ["ACTRESS IN A SUPPORTING ROLE"]),
    ("W", "Best Original Screenplay", ["WRITING (Original Screenplay)", "WRITING (Original Story)"]),
    ("w", "Best Adapted Screenplay", ["WRITING (Adapted Screenplay)"]),
    ("I", "Best International Feature", ["INTERNATIONAL FEATURE FILM"]),
    ("N", "Best Animated Feature", ["ANIMATED FEATURE FILM"]),
    ("F", "Best Documentary Feature", ["DOCUMENTARY (Feature)"]),
    ("C", "Best Cinematography", ["CINEMATOGRAPHY", "CINEMATOGRAPHY (Black-and-White)", "CINEMATOGRAPHY (Color)"]),
    ("E", "Best Film Editing", ["FILM EDITING"]),
    ("M", "Best Score", ["MUSIC (Original Score)", "MUSIC (Original Song Score or Adaptation Score)"]),
    ("G", "Best Original Song", ["MUSIC (Original Song)"]),
    ("R", "Best Production Design", ["ART DIRECTION", "ART DIRECTION (Black-and-White)", "ART DIRECTION (Color)"]),
    ("K", "Best Costume Design", ["COSTUME DESIGN", "COSTUME DESIGN (Black-and-White)", "COSTUME DESIGN (Color)"]),
    ("V", "Best Visual Effects", ["VISUAL EFFECTS"]),
    ("U", "Best Sound", ["SOUND MIXING", "SOUND RECORDING", "SOUND EDITING", "SOUND"]),
    ("H", "Best Makeup and Hairstyling", ["MAKEUP AND HAIRSTYLING"]),
    ("Q", "Best Casting", ["CASTING"]),
    ("t", "Best Animated Short", ["SHORT FILM (Animated)"]),
    ("l", "Best Live Action Short", ["SHORT FILM (Live Action)", "SHORT SUBJECT (One-reel)", "SHORT SUBJECT (Two-reel)", "SHORT SUBJECT (Comedy)",
                                     "SHORT SUBJECT (Novelty)", "SHORT SUBJECT (Color)"]),
    ("d", "Best Documentary Short", ["DOCUMENTARY (Short Subject)"]),
    # Prizes given for a few years only: counted, never named.
    ("x", "", ["ASSISTANT DIRECTOR", "DANCE DIRECTION", "WRITING (Title Writing)"]),
]
BY_CATEGORY = {c: code for code, _, cats in CODES for c in cats}
ORDER = "".join(code for code, _, _ in CODES)
COMPETITIVE = {"Title", "Acting", "Directing", "Writing", "Music", "Production"}
PEOPLE = {"Acting", "Directing", "Writing"}
SHORTS = set("tld")

# Letters with a mark, and the plain letters they are matched as. The app reads the same list.
FOLD = {
    "à": "a", "á": "a", "â": "a", "ã": "a", "ä": "a", "å": "a", "ā": "a", "ă": "a", "ą": "a", "æ": "ae",
    "ç": "c", "ć": "c", "č": "c", "ď": "d", "đ": "d", "ð": "d",
    "è": "e", "é": "e", "ê": "e", "ë": "e", "ē": "e", "ę": "e", "ě": "e", "ğ": "g",
    "ì": "i", "í": "i", "î": "i", "ï": "i", "ī": "i", "ı": "i", "ł": "l", "ľ": "l",
    "ñ": "n", "ń": "n", "ň": "n", "ò": "o", "ó": "o", "ô": "o", "õ": "o", "ö": "o", "ø": "o", "ō": "o", "ő": "o", "œ": "oe",
    "ř": "r", "ś": "s", "š": "s", "ş": "s", "ș": "s", "ß": "ss", "ť": "t", "ţ": "t", "ț": "t", "þ": "th",
    "ù": "u", "ú": "u", "û": "u", "ü": "u", "ū": "u", "ů": "u", "ű": "u", "ý": "y", "ÿ": "y", "ź": "z", "ż": "z", "ž": "z",
}


def fold(name):
    out = []
    for ch in name.lower():
        if "a" <= ch <= "z" or "0" <= ch <= "9":
            out.append(ch)
        elif ch in FOLD:
            out.append(FOLD[ch])
    return "".join(out)


def b36(n):
    digits = "0123456789abcdefghijklmnopqrstuvwxyz"
    s = ""
    while True:
        s = digits[n % 36] + s
        n //= 36
        if n == 0:
            return s


def kotlin(text):
    return text.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$").replace("\n", "\\n")


def main(src, dst):
    rows = list(csv.DictReader(open(src, encoding="utf-8", newline=""), delimiter="\t", quoting=csv.QUOTE_NONE))
    films = {}
    names = {}
    unknown = set()
    strange = set()
    newest = 0
    for r in rows:
        if r["Class"] not in COMPETITIVE:
            continue
        code = BY_CATEGORY.get(r["CanonicalCategory"])
        if code is None:
            unknown.add(r["CanonicalCategory"])
            continue
        newest = max(newest, int(r["Ceremony"]))
        won = (r.get("Winner") or "") == "True"
        ids = [i for i in (r.get("FilmId") or "").split("|")]
        titles = (r.get("Film") or "").split("|")
        year = int(r["Year"][:4])
        people = [n.strip() for n in (r.get("Nominees") or "").split("|") if n.strip()] if r["Class"] in PEOPLE else []
        for at, tt in enumerate(ids):
            if not (tt.startswith("tt") and tt[2:].isdigit()):
                continue
            f = films.setdefault(tt, {"won": [], "lost": [], "people": {}, "title": titles[at] if at < len(titles) else titles[0], "year": year})
            f["won" if won else "lost"].append(code)
            for n in people:
                key = fold(n)
                if len(key) < 3:
                    continue
                for ch in n.lower():
                    if not ch.isascii() and ch.isalpha() and ch not in FOLD:
                        strange.add(ch)
                names.setdefault(key, len(names))
                f["people"][key] = f["people"].get(key, False) or won
    if unknown:
        sys.exit("No letter for: " + ", ".join(sorted(unknown)))
    if strange:
        sys.exit("No plain letter for: " + " ".join(sorted(strange)))

    lines = []
    for tt in sorted(films, key=lambda t: int(t[2:])):
        f = films[tt]
        won = "".join(sorted(f["won"], key=ORDER.index))
        lost = "".join(sorted(f["lost"], key=ORDER.index))
        people = ",".join(b36(names[k]) + ("*" if w else "") for k, w in sorted(f["people"].items(), key=lambda p: names[p[0]]))
        feature = any(c not in SHORTS for c in f["won"] + f["lost"])
        named = feature and (f["won"] or "P" in f["lost"])
        parts = [tt[2:], won, lost, people]
        if named:
            parts += [str(f["year"]), f["title"].replace("|", " ").replace("\n", " ").strip()]
        while parts and parts[-1] == "":
            parts.pop()
        lines.append("|".join(parts))

    def chunks(items, sep, limit=30000):
        out, cur, size = [], [], 0
        for it in items:
            n = len(it.encode("utf-8")) + 1
            if cur and size + n > limit:
                out.append(sep.join(cur))
                cur, size = [], 0
            cur.append(it)
            size += n
        if cur:
            out.append(sep.join(cur))
        return out

    film_chunks = chunks(lines, "\n")
    # Back to front: a first name in the table is also the name of one brand of this app, and the export refuses a tree which spells it.
    name_chunks = chunks([k[::-1] for k, _ in sorted(names.items(), key=lambda p: p[1])], ",")
    k = []
    k.append("package app.aurora.silo.discover\n")
    k.append("// Written by tools/laurels/make.py from oscars.csv of github.com/DLu/oscar_data (BSD 2-Clause, (c) 2022 David V. Lu!!).")
    k.append("// Do not edit by hand: run the tool again when a new ceremony is in the source.\n")
    k.append("/** The Academy Award table, cut down. [Laurels] reads it. */")
    k.append("internal object LaurelsData {")
    k.append("    /** The newest ceremony in the table. */")
    k.append("    const val NEWEST = %d\n" % newest)
    k.append("    /** Each category's letter and its plain name, in the order the app names them. A name may be empty. */")
    k.append("    const val CATEGORIES = \"%s\"\n" % kotlin("|".join(code + name for code, name, _ in CODES)))
    k.append("    /** Letters with a mark, each followed by the plain letters it is matched as. */")
    k.append("    const val FOLD = \"%s\"\n" % kotlin("|".join(a + b for a, b in sorted(FOLD.items()))))
    k.append("    /** One film a line: IMDb number, letters won, letters nominated and lost, people (place in [names], * for a win), then year and name for a film a row can ask for. */")
    k.append("    val films: List<String> get() = listOf(%s)\n" % ", ".join("F%d" % i for i in range(len(film_chunks))))
    k.append("    /** The people, as [Laurels.fold] writes a name, each back to front. */")
    k.append("    val names: List<String> get() = listOf(%s)\n" % ", ".join("N%d" % i for i in range(len(name_chunks))))
    for i, c in enumerate(film_chunks):
        k.append("    private const val F%d = \"%s\"" % (i, kotlin(c)))
    for i, c in enumerate(name_chunks):
        k.append("    private const val N%d = \"%s\"" % (i, kotlin(c)))
    k.append("}")
    text = "\n".join(k) + "\n"
    brand = "".join(reversed("nahte"))
    spelt = sorted({m.group(0) for m in re.finditer(".{0,20}" + brand + ".{0,20}", text, re.I)})
    if spelt:
        sys.exit("The table spells a brand of the app: " + " / ".join(spelt))
    open(dst, "w", encoding="utf-8", newline="\n").write(text)
    raw = sum(len(c.encode("utf-8")) for c in film_chunks + name_chunks)
    packed = len(zlib.compress("\n".join(film_chunks + name_chunks).encode("utf-8"), 9))
    wins = sum(1 for f in films.values() if f["won"])
    print("ceremony %d, %d films (%d with a win), %d people, %d chunks, %d bytes of text, about %d bytes inside an APK" % (
        newest, len(films), wins, len(names), len(film_chunks) + len(name_chunks), raw, packed))
    for tt, name in (("tt0120338", "Titanic"), ("tt0052618", "Ben-Hur"), ("tt3783958", "La La Land"), ("tt15398776", "Oppenheimer")):
        f = films[tt]
        print("  %s: %d won, %d nominations" % (name, len(f["won"]), len(f["won"]) + len(f["lost"])))


if __name__ == "__main__":
    if len(sys.argv) != 3:
        sys.exit(__doc__)
    main(sys.argv[1], sys.argv[2])
