"""Sums up tv-press.sh: for each build and part, how long the answer to a press took and what the frames after it cost.

answer: from the press to the first frame ready for the graphics chip. work: what the app's own thread spent on that frame.
worst: the dearest frame of the half second after the press. late: frames of that half second over 16.7 ms on the app's thread.
"""
import collections, pathlib, statistics as st, sys

NONE = 2 ** 63 - 1


def presses(path):
    now = None
    for line in path.read_text(errors="replace").splitlines():
        if line.startswith("PRESS"):
            if now is not None:
                yield now
            now, head = [], None
        elif line.startswith("Flags,"):
            head = line.strip().strip(",").split(",")
        elif now is not None and head and line[:1].isdigit() and line.count(",") >= 13:
            v = line.strip().strip(",").split(",")
            now.append(dict(zip(head, map(int, v))))
    if now is not None:
        yield now


def judge(frames):
    seen, rows = set(), []
    for f in sorted(frames, key=lambda f: f["IntendedVsync"]):
        if f["Flags"] & 1 or f["IntendedVsync"] in seen:
            continue
        seen.add(f["IntendedVsync"]); rows.append(f)
    at = next((i for i, f in enumerate(rows) if 0 < f["NewestInputEvent"] < NONE), None)
    if at is None:
        return None
    t = rows[at]["NewestInputEvent"]
    after = [f for f in rows[at:] if f["IntendedVsync"] < t + 500_000_000]
    work = [(f["SyncQueued"] - f["HandleInputStart"]) / 1e6 for f in after]
    return (rows[at]["SyncQueued"] - t) / 1e6, work[0], max(work), sum(w > 16.7 for w in work), len(after)


found = collections.defaultdict(list)
for p in sorted(pathlib.Path(sys.argv[1]).glob("*.*.*.txt")):
    name, _, part = p.stem.rsplit(".", 2)
    for frames in presses(p):
        j = judge(frames)
        found[part, name].append(j)
print(f"{'part':8} {'build':42} {'presses':>7} {'answer':>7} {'p90':>6} {'work':>6} {'worst':>6} {'late':>5} {'frames':>6}")
for (part, name), all_ in sorted(found.items()):
    js = [j for j in all_ if j]
    if not js:
        print(f"{part:8} {name[:42]:42} {len(all_):7} no frame answered"); continue
    q = lambda i: sorted(j[i] for j in js)
    p90 = q(0)[int(0.9 * (len(js) - 1))]
    print(f"{part:8} {name[:42]:42} {len(js):7} {st.median(q(0)):7.1f} {p90:6.1f} {st.median(q(1)):6.1f} {st.median(q(2)):6.1f} {st.mean(q(3)):5.1f} {st.mean(q(4)):6.1f}")
