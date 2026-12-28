#!/usr/bin/env python3
"""Names the methods of an APK which Android leaves uncompiled for their size.

Android's compiler skips a method of more than 10,000 code units and runs it line by line for good. On Android 9 the
player's page was one of them. This reads the code straight from the APK's dex files: no SDK needed.

  tools/big-methods.py app.apk [--limit 10000] [--only app/aurora] [--skip PREFIX ...] [--allow NAME ...] [--top N]

Ends with 1 when a method over the limit is not allowed by name.
"""
import argparse, struct, sys, zipfile


def methods(dex):
    """Every method with code: its class, its name and its size in code units."""
    u32 = lambda at: struct.unpack_from("<I", dex, at)[0]
    u16 = lambda at: struct.unpack_from("<H", dex, at)[0]

    def leb(at):
        value = shift = 0
        while True:
            b = dex[at]; at += 1
            value |= (b & 0x7F) << shift
            if b < 0x80:
                return value, at
            shift += 7

    strings, types, ids, classes, count = u32(0x3C), u32(0x44), u32(0x5C), u32(0x64), u32(0x60)

    def text(i):
        _, at = leb(u32(strings + 4 * i))
        return dex[at:dex.index(0, at)].decode("utf-8", "replace")

    for c in range(count):
        data = u32(classes + 32 * c + 24)
        if not data:
            continue
        owner = text(u32(types + 4 * u32(classes + 32 * c)))[1:-1]
        sizes = []
        for _ in range(4):
            n, data = leb(data); sizes.append(n)
        for _ in range(sizes[0] + sizes[1]):
            _, data = leb(data); _, data = leb(data)
        for n in sizes[2:]:
            m = 0
            for _ in range(n):
                step, data = leb(data); _, data = leb(data); code, data = leb(data)
                m += step
                if code:
                    yield owner, text(u32(ids + 8 * m + 4)), u32(code + 12)


def main():
    p = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("apk")
    p.add_argument("--limit", type=int, default=10_000)
    p.add_argument("--only", default="", help="look at classes whose name begins so")
    p.add_argument("--skip", action="append", default=[], help="leave out classes whose name begins so: a library's tables, run once")
    p.add_argument("--allow", action="append", default=[], help="Class.method that is known and left as it is")
    p.add_argument("--top", type=int, default=0, help="also list the N largest")
    a = p.parse_args()
    with zipfile.ZipFile(a.apk) as z:
        found = [m for n in z.namelist() if n.startswith("classes") and n.endswith(".dex") for m in methods(z.read(n))]
    found = sorted((m for m in found if m[0].startswith(a.only) and not m[0].startswith(tuple(a.skip))), key=lambda m: -m[2])
    if not found:
        sys.exit("No method found: is this the right file, or the right --only?")
    for owner, name, size in found[:a.top]:
        print(f"{size:7d}  {owner}.{name}")
    over = [m for m in found if m[2] > a.limit]
    bad = [m for m in over if f"{m[0]}.{m[1]}" not in a.allow]
    print(f"{len(found)} methods, {len(over)} over {a.limit} code units, {len(over) - len(bad)} of them allowed.")
    for owner, name, size in bad:
        print(f"TOO LARGE TO COMPILE  {size}  {owner}.{name}")
    sys.exit(1 if bad else 0)


if __name__ == "__main__":
    main()
