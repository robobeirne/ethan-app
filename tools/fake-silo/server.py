#!/usr/bin/env python3
"""
A stand-in Silo server for the phone and iPhone player tests on CI. Python's standard library only.

It answers the calls a sign-in, a title page and two episodes of playback make, with one made-up
series: "Test Pattern", season 1, two episodes. Both play clip.mp4, a minute long, with marked
ranges the players act on:

    recap    2 to 15 s    the profile skips recaps itself: "Recap skipped" with Undo
    intro    18 to 38 s  a Skip Intro button
    credits  45 to 60 s   the Next Up card, counting down

Any user name and password sign in. GET /api/v2/fake/state answers with the playback sessions the
app started and stopped, so a test can check the stream count is given back; POST /api/v2/fake/reset
clears it. Every request is logged on stdout, so a failed run on CI shows
what the app asked for. Calls it has no answer for get 404 (reads) or 204 (writes): the app treats a
server without a feature the same way.

    python3 tools/fake-silo/server.py --port 8099
"""
import argparse
import json
import os
import re
import sys
import threading
import time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

HERE = os.path.dirname(os.path.abspath(__file__))
CLIP = os.path.join(HERE, "clip.mp4")
API = "/api/v2"

SERIES = {
    "content_id": "s1", "type": "series", "title": "Test Pattern", "year": 2026,
    "overview": "A made-up series for the player tests. Two episodes of a clock on a blue screen.",
    "genres": ["Drama"], "keywords": [], "status": "available", "season_count": 1, "episode_count": 2,
    "original_language": "en", "play_content_id": "e1",
}


def episode(n):
    return {
        "content_id": f"e{n}", "type": "episode", "title": ["", "First Light", "Second Wind"][n],
        "series_id": "s1", "series_title": "Test Pattern", "season_number": 1, "episode_number": n,
        "overview": f"Episode {n} of the test series.", "duration_seconds": 60, "runtime_minutes": 1,
        "genres": [], "keywords": [], "status": "available", "original_language": "en",
    }


def marks(start, end):
    return {"start_seconds": start, "end_seconds": end, "source": "manual"}


def watch(n):
    e = episode(n)
    e["subtitles"] = []
    e["versions"] = [{
        "file_id": f"f{n}", "resolution": "180p", "container": "mp4", "video_codec": "h264", "duration_seconds": 60,
        "audio_tracks": [{"codec": "aac", "language": "eng", "channels": 1, "default": True}],
        "recap": marks(2, 15), "intro": marks(18, 38), "credits": marks(45, 60),
        "marker_segments": [
            {"kind": "recap", "start_seconds": 2, "end_seconds": 15},
            {"kind": "intro", "start_seconds": 18, "end_seconds": 38},
            {"kind": "credits", "start_seconds": 45, "end_seconds": 60},
        ],
    }]
    e["user_data"] = {"position_seconds": 0, "played": False, "in_progress_count": 0, "unplayed_count": 0, "watched_count": 0}
    return e


SETTINGS = {
    "playback.intro_skip_mode": "ask",
    "playback.auto_skip_recap": True,
    "playback.auto_skip_credits": False,
    "playback.auto_play_next": True,
    "playback.next_up_prompt_seconds": 15,
}

sessions = {}
# What the app told the server, in order: the tests read it back from GET /api/v2/fake/state.
record = {"starts": [], "stops": [], "progress": 0}
lock = threading.Lock()


def plan(sid, file_id):
    return {
        "protocol_version": 3, "outcome": "playable", "server_features": [], "session_id": sid,
        "playback_plan": {
            "session_id": sid, "plan_id": f"plan-{sid}", "plan_attempt_key": f"v3:{sid}", "delivery": "original_http",
            "decision_reason": "direct_play", "effective_media_file_id": file_id, "requested_media_file_id": file_id,
            "stream": {"url": f"{API}/fake/clip.mp4", "protocol": "http", "headers": {}, "header_refresh": "none"},
            "timeline": {"player_start_seconds": 0, "timeline_offset_seconds": 0, "can_seek_anywhere": True},
            "selected_tracks": {"audio": {"id": f"file:{file_id}:audio:0", "index": 0}}, "transformations": [],
        },
    }


def problem(status, title):
    return status, {"type": "https://silo.example/problems/not-found", "title": title, "status": status}


def answer(method, path, query, body):
    """(status, json or None) for one call. path is without the /api/v2 prefix."""
    if method == "GET":
        if path == "/system/identity":
            return 200, {"server_id": "fake-silo"}
        if path == "/profiles":
            return 200, {"items": [{"id": "p1", "name": "Tester", "has_pin": False, "is_primary": True, "created_at": "2026-01-01T00:00:00Z"}]}
        if path == "/user/libraries":
            return 200, {"items": [{"id": "1", "name": "Series", "type": "series", "sort_order": 0}]}
        if path == "/home/sections":
            return 200, {"sections": [{
                "id": "test-row", "title": "Test shows", "section_type": "recently_added", "featured": False, "customized": False,
                "is_custom": False, "item_limit": 20, "total_count": 1, "items": [SERIES],
            }]}
        if path in ("/catalog", "/catalog/query"):
            return 200, {"items": [SERIES], "page": {"has_more": False}}
        if path == "/catalog/items/s1":
            return 200, SERIES
        m = re.fullmatch(r"/catalog/items/e([12])", path)
        if m:
            return 200, episode(int(m.group(1)))
        if path == "/catalog/series/s1/seasons":
            return 200, {"items": [{"season_number": 1, "title": "Season 1", "episode_count": 2, "content_id": "s1-1"}]}
        if path == "/catalog/series/s1/seasons/1/episodes":
            return 200, {"items": [episode(1), episode(2)], "page": {"has_more": False}}
        m = re.fullmatch(r"/watch/e([12])", path)
        if m:
            return 200, watch(int(m.group(1)))
        if path == "/playback/capabilities":
            return 200, {"state": "available", "allowed": True, "installation_id": "fake-install", "protocol_versions": [3],
                         "features": ["playback_plan_v3", "playback_plan_summary_v1"], "deliveries": [], "revision": "1"}
        if path == "/fake/state":
            with lock:
                return 200, dict(record)
        if path == "/settings/values/effective":
            keys = query.get("keys", [])
            items = [{"key": k, "value": SETTINGS[k], "source": "profile", "definition_revision": 1} for k in keys if k in SETTINGS]
            return 200, {"revision": 1, "items": items}
        return problem(404, "Not Found")
    # Writes
    if path == "/fake/reset":
        with lock:
            record.update({"starts": [], "stops": [], "progress": 0})
        return 204, None
    if path == "/auth/login":
        user = (body or {}).get("username", "tester")
        return 200, {"access_token": "fake-access", "refresh_token": "fake-refresh", "expires_in": 3600,
                     "user": {"id": "u1", "username": user, "role": "user"}}
    if path == "/auth/refresh":
        return 200, {"access_token": "fake-access", "refresh_token": "fake-refresh", "expires_in": 3600}
    if path == "/playback/start":
        file_id = (body or {}).get("file_id", "f1")
        with lock:
            sid = f"S{len(sessions) + 1}"
            sessions[sid] = {"file": file_id, "started": time.time()}
            record["starts"].append({"session": sid, "file": file_id})
        return 201, plan(sid, file_id)
    m = re.fullmatch(r"/playback/(S\d+)/progress", path)
    if m:
        with lock:
            record["progress"] += 1
        return 200, {"outcome": "accepted"}
    m = re.fullmatch(r"/playback/(S\d+)", path)
    if m and method == "DELETE":
        with lock:
            record["stops"].append({"session": m.group(1), "position": (body or {}).get("position")})
        return 200, {"outcome": "accepted"}
    return 204, None


class Handler(BaseHTTPRequestHandler):
    protocol_version = "HTTP/1.1"
    server_version = "FakeSilo/1"

    def log_message(self, fmt, *args):
        sys.stdout.write("%s %s\n" % (time.strftime("%H:%M:%S"), fmt % args))
        sys.stdout.flush()

    def send_json(self, status, data):
        raw = b"" if data is None else json.dumps(data).encode()
        self.send_response(status)
        if data is not None:
            self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        if raw and self.command != "HEAD":
            self.wfile.write(raw)

    def clip(self):
        size = os.path.getsize(CLIP)
        start, end = 0, size - 1
        rng = self.headers.get("Range")
        partial = False
        if rng:
            m = re.fullmatch(r"bytes=(\d*)-(\d*)", rng.strip())
            if m:
                if m.group(1):
                    start = int(m.group(1))
                    if m.group(2):
                        end = min(int(m.group(2)), size - 1)
                elif m.group(2):
                    start = max(0, size - int(m.group(2)))
                partial = True
        if start > end:
            self.send_response(416)
            self.send_header("Content-Range", f"bytes */{size}")
            self.send_header("Content-Length", "0")
            self.end_headers()
            return
        self.send_response(206 if partial else 200)
        self.send_header("Content-Type", "video/mp4")
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(end - start + 1))
        if partial:
            self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        self.end_headers()
        if self.command == "HEAD":
            return
        with open(CLIP, "rb") as f:
            f.seek(start)
            left = end - start + 1
            try:
                while left > 0:
                    chunk = f.read(min(65536, left))
                    if not chunk:
                        break
                    self.wfile.write(chunk)
                    left -= len(chunk)
            except (BrokenPipeError, ConnectionResetError):
                pass

    def handle_any(self):
        url = self.path
        path, _, qs = url.partition("?")
        query = {}
        for part in filter(None, qs.split("&")):
            k, _, v = part.partition("=")
            from urllib.parse import unquote_plus
            query.setdefault(unquote_plus(k), []).append(unquote_plus(v))
        length = int(self.headers.get("Content-Length") or 0)
        raw = self.rfile.read(length) if length else b""
        if path == f"{API}/fake/clip.mp4":
            return self.clip()
        if not path.startswith(API):
            return self.send_json(*problem(404, "Not Found"))
        try:
            body = json.loads(raw) if raw else None
        except ValueError:
            body = None
        status, data = answer(self.command if self.command != "HEAD" else "GET", path[len(API):], query, body)
        self.send_json(status, data)

    do_GET = do_POST = do_PUT = do_DELETE = do_PATCH = do_HEAD = handle_any


def main():
    p = argparse.ArgumentParser(description=__doc__.strip().splitlines()[0])
    p.add_argument("--port", type=int, default=8099)
    p.add_argument("--host", default="0.0.0.0")
    a = p.parse_args()
    srv = ThreadingHTTPServer((a.host, a.port), Handler)
    print(f"fake Silo on {a.host}:{a.port}", flush=True)
    srv.serve_forever()


if __name__ == "__main__":
    main()
