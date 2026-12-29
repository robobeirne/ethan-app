"""Sums up tv-press.sh: for each build and part, what one press of the remote cost the app in the 0.6 seconds after it.

work: all the time the app's own thread spent on frames. worst: its dearest frame. late: frames on which that thread alone
took more than 16.7 ms. frames: how many were drawn. drawn: how long a whole frame took, the emulator's drawing included;
far above 16.7 ms the emulator is the brake and the other columns say little. Rounds: work in each round, to show the noise.

Android notes a key on a frame only when both fall in the same instant, so the time from key to frame is not in here.
"""
import collections, pathlib, statistics as st, sys


def presses(path):
    now, head = None, None
    for line in path.read_text(errors="replace").splitlines():
        if line.startswith("PRESS"):
            if now is not None:
                yield now
            now, head = [], None
        elif line.startswith("Flags,"):
            head = line.strip().strip(",").split(",")
        elif now is not None and head and line[:1].isdigit() and line.count(",") >= 13:
            now.append(dict(zip(head, map(int, line.strip().strip(",").split(",")))))
    if now is not None:
        yield now


found = collections.defaultdict(list)
for p in sorted(pathlib.Path(sys.argv[1]).glob("*.*.*.txt")):
    name, turn, part = p.stem.rsplit(".", 2)
    for frames in presses(p):
        rows = {f["IntendedVsync"]: f for f in frames if not f["Flags"] & 1}.values()
        work = [(f["SyncQueued"] - f["HandleInputStart"]) / 1e6 for f in rows]
        drawn = [(f["FrameCompleted"] - f["SyncQueued"]) / 1e6 for f in rows]
        found[part, name].append((turn, sum(work), max(work, default=0), sum(w > 16.7 for w in work), len(work), st.median(drawn) if drawn else 0))
print(f"{'part':8} {'build':42} {'presses':>7} {'work':>7} {'worst':>6} {'late':>5} {'frames':>6} {'drawn':>6}  rounds")
for (part, name), all_ in sorted(found.items()):
    mid = lambda i: st.median(a[i] for a in all_)
    mean = lambda i: st.mean(a[i] for a in all_)
    turns = " ".join(f"{st.median(a[1] for a in all_ if a[0] == t):.0f}" for t in sorted({a[0] for a in all_}))
    print(f"{part:8} {name[:42]:42} {len(all_):7} {mid(1):7.1f} {mid(2):6.1f} {mean(3):5.1f} {mean(4):6.1f} {mid(5):6.1f}  {turns}")
