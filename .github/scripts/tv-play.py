"""Reads what the fake server was asked (tools/fake-silo/server.py) for tv-play.sh. Exit 0 when it is as it should be."""
import json
import sys

state = json.load(open(sys.argv[1], encoding="utf-8"))
starts, stops = state["starts"], state["stops"]
files = [s["file"] for s in starts]
if len(sys.argv) > 2:
    left = {s["session"] for s in starts} - {s["session"] for s in stops}
    print("Left open: " + (", ".join(sorted(left)) or "none"))
    sys.exit(1 if left else 0)
if files != ["f1", "f2"]:
    sys.exit(print(f"Streams asked for: {files}, not one of each episode.") or 1)
first, second = starts[0], starts[1]
gone = next((s for s in stops if s["session"] == first["session"]), None)
played = [p for p in state["positions"] if p["session"] == second["session"] and not p["paused"] and (p["position"] or 0) > 3]
if gone is None or not played:
    sys.exit(print("The second episode does not play yet.") or 1)
if second["at"] >= gone["at"]:
    sys.exit(print("The second stream was asked for after the first had closed: nothing was opened ahead.") or 1)
print(f"The next episode's stream opened {gone['at'] - second['at']:.1f} s before the one before it closed, and it plays.")
