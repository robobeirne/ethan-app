#!/usr/bin/env python3
"""
A stand-in Silo server for the phone and iPhone player tests on CI. Python's standard library only.

It answers the calls a sign-in, a title page and two episodes of playback make, with one made-up
series: "Test Pattern", season 1, two episodes. Both play clip.mp4, a minute long, with marked
ranges the players act on:

    recap    2 to 15 s    the profile skips recaps itself: "Recap skipped" with Undo
    intro    18 to 38 s  a Skip Intro button
    credits  45 to 60 s   the Next Up card, counting down

Any user name and password sign in. GET /api/v2/fake/state answers with what the app did: the
playback sessions it started (file, start position, whether Silo keeps the place) and stopped, the
positions it reported, and its sign-in, token refresh and PIN calls. POST /api/v2/fake/reset clears
that and takes a scenario, as JSON {"scenario": name}. POST /api/v2/fake/away with {"on": true} makes the
server hang up on everything else until {"on": false}: a phone out of reach. The scenarios:

    basic     the above
    resume    the first episode was left at 30 s: the title page offers Resume, the player starts there
    film      one film, "Night Signal", in two versions (1080p first, 720p second)
    tracks    the episodes carry two sound tracks and two subtitle tracks (English, French)
    stall     the first stream sends a third of the file at a slow pace, then nothing; later streams play
    stall-twice  the same for the first two streams: the iPhone app opens the second by itself
    deadline  the first connection sends a third of the file at a slow pace, then nothing; the next one for the same stream plays
    limit     every start is refused with Silo's stream-limit answer
    expired   the first Home call answers 401 once: the app must refresh its token and carry on
    badlogin  every password is refused with 401
    pin       two profiles, one with the PIN 1234
    flaky     the first Home call answers 503 once, and every catalog call takes 2 s
    hls       the episodes play as an HLS stream (hls/index.m3u8, 6 s segments)
    hevc      the episodes play as HEVC (clip-hevc.mp4)
    dl        downloads are on, and every file comes over as it is
    dl-film   the film, and a server which makes smaller copies: 2 s of "preparing", then the file
    dl-cut    the first transfer hangs up at 40 % of the file, then the token has run out: every call with it answers 401
    dl-gone   the first transfer finds the prepared file cleaned up: the app must ask for it again
    dl-huge   the server says the file is larger than any phone
    dl-back   the administrator takes each download back once it has arrived

In the other scenarios downloads are off, as on a server whose owner has not switched them on.

Every request is logged on stdout, so a failed run on CI shows what the app asked for. Calls it has
no answer for get 404 (reads) or 204 (writes): the app treats a server without a feature the same way.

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
API = "/api/v2"
# The files a stream URL may name, under /api/v2/fake/.
MEDIA = {
    "clip.mp4": "video/mp4", "clip-hevc.mp4": "video/mp4", "clip-tracks.mp4": "video/mp4",
    "hls/index.m3u8": "application/vnd.apple.mpegurl",
    **{f"hls/seg{i:02d}.ts": "video/mp2t" for i in range(10)},
}
LIMIT_MESSAGE = ("Your account is already playing as many videos at once as it's allowed to. "
                 "Stop anything else playing or paused on your account, then try again.")
PIN = "1234"
# In the stall scenario the first stream sends this share of the file, then nothing.
STALL_SHARE = 0.35
# Paced at about 2.6 times the clip's bit rate (55 kbit/s), as a slow link would send it. AVPlayer
# will not start on a link that sends a burst and goes quiet, so a burst would never let it play.
STALL_PACE = 18_000  # bytes a second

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


FILM = {
    "content_id": "m1", "type": "movie", "title": "Night Signal", "year": 2026,
    "overview": "A made-up film for the player tests, in two versions.", "duration_seconds": 60, "runtime_minutes": 1,
    "genres": ["Drama"], "keywords": [], "status": "available", "original_language": "en",
}


def film_shelf():
    return state["scenario"] in ("film", "dl-film")


# ---------- downloads ----------

SUBTITLE = "1\n00:00:01,000 --> 00:00:58,000\nA line from the kept subtitle file\n"
HUGE = 10 ** 15
downloads = {}  # download id -> entry


def dl_on():
    return state["scenario"].startswith("dl")


def dl_converts():
    return state["scenario"] == "dl-film"


def dl_size():
    return HUGE if state["scenario"] == "dl-huge" else os.path.getsize(os.path.join(HERE, "clip.mp4"))


def dl_entry(d):
    """One download as Silo's list shows it. A file being made is ready two seconds after it was asked for."""
    made = min(1.0, (time.time() - d["since"]) / 2)
    status = d["status"]
    if status == "preparing" and made >= 1:
        status = d["status"] = "ready"
    if state["scenario"] == "dl-back" and status == "completed":
        status = "revoked"
    e = {"id": d["id"], "content_id": d["content_id"], "media_file_id": d["file"], "file_size": dl_size(), "status": status,
         "quality": d["quality"], "effective_quality": d["quality"], "delivery_format": "original" if d["quality"] == "original" else "transcode",
         "revision": 1, "created_at": "2026-01-01T00:00:00Z"}
    if d["episode"]:
        e["episode_id"] = d["episode"]
    if status == "preparing":
        e["preparation"] = {"state": "running", "progress": round(made, 2)}
    return e


def dl_add(content_id, episode_id, quality, file_id):
    item = episode_id or content_id
    did = f"dl-{item}"
    # clip-file ids match the ones the title pages name.
    downloads[did] = {"id": did, "content_id": content_id, "episode": episode_id, "quality": quality, "since": time.time(),
                      "file": file_id or {"e1": "f1", "e2": "f2"}.get(item, "fm1b"), "status": "preparing" if quality != "original" else "ready"}
    record["downloads"].append({"item": item, "quality": quality})
    return downloads[did]


def dl_manifest(d):
    item = d["episode"] or d["content_id"]
    v = version(d["file"], "180p", with_marks=bool(d["episode"]))
    about = episode(int(item[1:])) if d["episode"] else FILM
    m = {"download_id": d["id"], "content_id": d["content_id"], "type": about["type"], "revision": 1, "media_file_id": d["file"],
         "delivery_format": dl_entry(d)["delivery_format"], "file_size": dl_size(), "title": about["title"], "overview": about["overview"], "year": 2026,
         "artwork_urls": {}, "container": "mov,mp4,m4a", "codec_video": "h264", "codec_audio": "aac", "resolution": "180p", "hdr": False,
         "duration_seconds": 60, "audio_tracks": v["audio_tracks"], "integrity": {"expected_bytes": dl_size()},
         "chapters": [{"index": i, "title": t, "start_seconds": i * 20, "end_seconds": i * 20 + 20} for i, t in enumerate(["One", "Two", "Three"])],
         "subtitles": [{"language": "eng", "format": "srt", "forced": False, "hearing_impaired": False, "external": True,
                        "fetch_url": f"{API}/downloads/{d['id']}/subtitles/external:0"}]}
    for k in ("recap", "intro", "credits", "marker_segments"):
        if k in v:
            m[k] = v[k]
    if d["episode"]:
        m.update({"episode_id": item, "series_id": "s1", "series_title": "Test Pattern", "season_number": 1, "episode_number": about["episode_number"]})
    return m


def answer_downloads(method, path, body):
    """The managed download routes of Silo, all but the file itself: Handler.download_file sends that."""
    if path == "/capabilities/downloads":
        if not dl_on():
            return 200, {"state": "available", "allowed": False, "enabled": False, "quality_presets": []}
        c = dl_converts()
        return 200, {"state": "available", "allowed": True, "enabled": True, "season_download": True, "bulk_quality": True, "batch_version": True,
                     "prepare_again": True, "revoked_removes_local": True, "transcode_enabled": c, "transcode_user_allowed": c,
                     "quality_presets": ["original", "5mbps"] if c else ["original"],
                     "quality_options": [{"preset": "original"}] + ([{"preset": "5mbps", "bitrate_kbps": 5000, "max_height": 1080}] if c else [])}
    if not dl_on():
        return 403, {"type": "https://silo.example/problems/permission-denied", "title": "Forbidden", "status": 403}
    if path == "/downloads" and method == "GET":
        with lock:
            return 200, {"items": [dl_entry(d) for d in downloads.values()], "page": {"has_more": False}}
    if path == "/downloads":
        b = body or {}
        with lock:
            if b.get("series"):
                new = [dl_add("s1", e, b.get("quality", "original"), None) for e in ("e1", "e2") if f"dl-{e}" not in downloads]
            else:
                new = [dl_add(b.get("content_id"), b.get("episode_id"), b.get("quality", "original"), b.get("file_id") or b.get("media_file_id"))]
            return 202, {"items": [dl_entry(d) for d in new], "skipped": [], "page": {"has_more": False}}
    did, _, rest = path[len("/downloads/"):].partition("/")
    with lock:
        d = downloads.get(did)
        if d is None:
            return problem(404, "Not Found")
        if rest == "" and method == "DELETE":
            del downloads[did]
            record["removed"].append(did)
            return 204, None
        if rest == "" and method == "PATCH":
            if (body or {}).get("status") == "completed":
                d["status"] = "completed"
                record["completed"].append(did)
            return 200, dl_entry(d)
        if rest == "prepare":
            record["prepared_again"] += 1
            d.update(status="preparing", since=time.time())
            return 200, dl_entry(d)
        if rest == "manifest":
            return 200, dl_manifest(d)
    return problem(404, "Not Found")


def resume_at(content_id):
    """Seconds this title was left at: 30 for the first episode in the resume scenario, else 0."""
    return 30 if state["scenario"] == "resume" and content_id == "e1" else 0


def user_data(content_id):
    return {"position_seconds": resume_at(content_id), "duration_seconds": 60, "played": False,
            "in_progress_count": 0, "unplayed_count": 0, "watched_count": 0}


def audio_tracks():
    eng = {"index": 0, "codec": "aac", "language": "eng", "title": "English", "channels": 1, "default": True}
    if state["scenario"] != "tracks":
        return [eng]
    return [eng, {"index": 1, "codec": "aac", "language": "fra", "title": "Français", "channels": 1, "default": False}]


def subtitles():
    if state["scenario"] != "tracks":
        return []
    return [{"index": 0, "language": "eng", "title": "English", "codec": "mov_text", "is_external": False, "default": False, "forced": False},
            {"index": 1, "language": "fra", "title": "Français", "codec": "mov_text", "is_external": False, "default": False, "forced": False}]


def version(file_id, resolution, codec="h264", with_marks=True):
    v = {"file_id": file_id, "resolution": resolution, "container": "mp4", "video_codec": codec, "duration_seconds": 60,
         "audio_tracks": audio_tracks(), "subtitle_tracks": subtitles()}
    if with_marks:
        v.update({
            "recap": marks(2, 15), "intro": marks(18, 38), "credits": marks(45, 60),
            "marker_segments": [
                {"kind": "recap", "start_seconds": 2, "end_seconds": 15},
                {"kind": "intro", "start_seconds": 18, "end_seconds": 38},
                {"kind": "credits", "start_seconds": 45, "end_seconds": 60},
            ],
        })
    return v


def film_versions():
    return [version("fm1b", "1080p", with_marks=False), version("fm1a", "720p", with_marks=False)]


def with_user_data(item):
    return {**item, "user_data": user_data(item["content_id"])}


def watch(n):
    e = episode(n)
    e["subtitles"] = subtitles()
    e["versions"] = [version(f"f{n}", "180p", "hevc" if state["scenario"] == "hevc" else "h264")]
    e["user_data"] = user_data(e["content_id"])
    return e


def watch_film():
    return {**FILM, "subtitles": [], "versions": film_versions(), "user_data": user_data("m1")}


def stream_path():
    return {"hls": "hls/index.m3u8", "hevc": "clip-hevc.mp4", "tracks": "clip-tracks.mp4"}.get(state["scenario"], "clip.mp4")


SETTINGS = {
    "playback.intro_skip_mode": "ask",
    "playback.auto_skip_recap": True,
    "playback.auto_skip_credits": False,
    "playback.auto_play_next": True,
    "playback.next_up_prompt_seconds": 15,
}

sessions = {}
lock = threading.Lock()
state = {"scenario": "basic", "once": set()}


def fresh_record():
    return {"scenario": state["scenario"], "starts": [], "stops": [], "progress": 0, "positions": [],
            "reads": [], "logins": 0, "refreshes": 0, "pins": [], "refused_starts": 0,
            "downloads": [], "completed": [], "removed": [], "transfers": [], "prepared_again": 0, "synced": []}


# What the app told the server, in order: the tests read it back from GET /api/v2/fake/state.
record = fresh_record()


def once(key):
    """True the first time [key] is asked for since the last reset."""
    with lock:
        if key in state["once"]:
            return False
        state["once"].add(key)
        return True


def plan(sid, file_id, start):
    protocol = "hls" if state["scenario"] == "hls" else "http"
    return {
        "protocol_version": 3, "outcome": "playable", "server_features": [], "session_id": sid,
        "playback_plan": {
            "session_id": sid, "plan_id": f"plan-{sid}", "plan_attempt_key": f"v3:{sid}", "delivery": "original_http",
            "decision_reason": "direct_play", "effective_media_file_id": file_id, "requested_media_file_id": file_id,
            "stream": {"url": f"{API}/fake/{stream_path()}?s={sid}", "protocol": protocol, "headers": {}, "header_refresh": "none"},
            "timeline": {"player_start_seconds": start, "timeline_offset_seconds": 0, "can_seek_anywhere": True},
            "selected_tracks": {"audio": {"id": f"file:{file_id}:audio:0", "index": 0}}, "transformations": [],
        },
    }


def problem(status, title):
    return status, {"type": "https://silo.example/problems/not-found", "title": title, "status": status}


def shelf():
    """The one title Home and the catalog show."""
    return with_user_data({**FILM, "versions": film_versions()}) if film_shelf() else SERIES


def unauthorised():
    return 401, {"type": "https://silo.example/problems/unauthorized", "title": "Unauthorized", "status": 401}


def answer(method, path, query, body, headers):
    """(status, json or None) for one call. path is without the /api/v2 prefix."""
    sc = state["scenario"]
    if path == "/capabilities/downloads" or path == "/downloads" or path.startswith("/downloads/"):
        return answer_downloads(method, path, body)
    if path == "/sync/progress":
        items = (body or {}).get("items", [])
        with lock:
            record["synced"] += [{"item": i.get("content_id") or i.get("item_id") or i.get("media_item_id"), "position_ms": i.get("position_ms")} for i in items]
        return 200, {"items": [{"index": n, "status": "success"} for n in range(len(items))],
                     "summary": {"total": len(items), "succeeded": len(items), "failed": 0}}
    if method == "GET":
        if path == "/system/identity":
            return 200, {"server_id": "fake-silo"}
        if path == "/fake/state":
            with lock:
                return 200, json.loads(json.dumps(record))
        # Every other read needs the token sign-in gave; the expired scenario takes the first one back once.
        if path == "/home/sections" and sc == "expired" and headers.get("Authorization") == "Bearer fake-access" and once("expired"):
            return unauthorised()
        if path == "/home/sections" and sc == "flaky" and once("flaky"):
            return 503, {"type": "https://silo.example/problems/unavailable", "title": "Service Unavailable", "status": 503}
        if sc == "flaky" and (path.startswith("/catalog") or path.startswith("/home")):
            time.sleep(2)
        if path == "/profiles":
            if sc == "pin":
                return 200, {"items": [
                    {"id": "p1", "name": "Grown-up", "has_pin": True, "is_primary": True, "created_at": "2026-01-01T00:00:00Z"},
                    {"id": "p2", "name": "Little one", "has_pin": False, "is_primary": False, "created_at": "2026-01-01T00:00:00Z"},
                ]}
            return 200, {"items": [{"id": "p1", "name": "Tester", "has_pin": False, "is_primary": True, "created_at": "2026-01-01T00:00:00Z"}]}
        if path == "/user/libraries":
            if film_shelf():
                return 200, {"items": [{"id": "2", "name": "Films", "type": "movie", "sort_order": 0}]}
            return 200, {"items": [{"id": "1", "name": "Series", "type": "series", "sort_order": 0}]}
        if path == "/home/sections":
            return 200, {"sections": [{
                "id": "test-row", "title": "Test titles", "section_type": "recently_added", "featured": False, "customized": False,
                "is_custom": False, "item_limit": 20, "total_count": 1, "items": [shelf()],
            }]}
        if path in ("/catalog", "/catalog/query"):
            return 200, {"items": [shelf()], "page": {"has_more": False}}
        if path == "/catalog/items/s1":
            return 200, SERIES
        if path == "/catalog/items/m1":
            return 200, with_user_data({**FILM, "versions": film_versions()})
        m = re.fullmatch(r"/catalog/items/e([12])", path)
        if m:
            return 200, with_user_data(episode(int(m.group(1))))
        if path == "/catalog/series/s1/seasons":
            return 200, {"items": [{"season_number": 1, "title": "Season 1", "episode_count": 2, "content_id": "s1-1"}]}
        if path == "/catalog/series/s1/seasons/1/episodes":
            return 200, {"items": [with_user_data(episode(1)), with_user_data(episode(2))], "page": {"has_more": False}}
        m = re.fullmatch(r"/watch/e([12])", path)
        if m:
            return 200, watch(int(m.group(1)))
        if path == "/watch/m1":
            return 200, watch_film()
        if path == "/playback/capabilities":
            return 200, {"state": "available", "allowed": True, "installation_id": "fake-install", "protocol_versions": [3],
                         "features": ["playback_plan_v3", "playback_plan_summary_v1"], "deliveries": [], "revision": "1"}
        if path == "/settings/values/effective":
            keys = query.get("keys", [])
            items = [{"key": k, "value": SETTINGS[k], "source": "profile", "definition_revision": 1} for k in keys if k in SETTINGS]
            return 200, {"revision": 1, "items": items}
        return problem(404, "Not Found")
    # Writes
    if path == "/fake/away":
        state["away"] = bool((body or {}).get("on"))
        return 200, {"away": state["away"]}
    if path == "/fake/reset":
        with lock:
            state["scenario"] = (body or {}).get("scenario") or "basic"
            state["once"] = set()
            state["away"] = False
            record.clear()
            record.update(fresh_record())
            downloads.clear()
        print(f"--- scenario {state['scenario']} ---", flush=True)
        return 204, None
    if path == "/auth/login":
        with lock:
            record["logins"] += 1
        if sc == "badlogin":
            return unauthorised()
        user = (body or {}).get("username", "tester")
        return 200, {"access_token": "fake-access", "refresh_token": "fake-refresh", "expires_in": 3600,
                     "user": {"id": "u1", "username": user, "role": "user"}}
    if path == "/auth/refresh":
        with lock:
            record["refreshes"] += 1
        return 200, {"access_token": "fake-access-2", "refresh_token": "fake-refresh-2", "expires_in": 3600}
    m = re.fullmatch(r"/profiles/(p\d)/verify-pin", path)
    if m:
        pin = str((body or {}).get("pin", ""))
        with lock:
            record["pins"].append(pin)
        return 200, {"valid": pin == PIN, "profile_token": "fake-profile" if pin == PIN else None}
    if path == "/playback/start":
        b = body or {}
        file_id = b.get("file_id", "f1")
        if sc == "limit":
            with lock:
                record["refused_starts"] += 1
            # Silo's own answer when the account has used its streams: a decision with no plan.
            return 201, {"protocol_version": 3, "outcome": "adaptation_unavailable", "server_features": [],
                         "terminal": {"reason": "stream_limit_reached", "message": LIMIT_MESSAGE, "retryable": True}}
        start = b.get("start_position")
        if start is None:
            start = resume_at({"f1": "e1", "f2": "e2"}.get(file_id, "m1"))
        with lock:
            sid = f"S{len(sessions) + 1}"
            sessions[sid] = {"file": file_id, "started": time.time()}
            record["starts"].append({"session": sid, "file": file_id, "start_position": b.get("start_position"),
                                     "progress_persistence": b.get("progress_persistence"), "at": time.time()})
        return 201, plan(sid, file_id, start)
    m = re.fullmatch(r"/playback/(S\d+)/progress", path)
    if m:
        with lock:
            record["progress"] += 1
            record["positions"].append({"session": m.group(1), "position": (body or {}).get("position"),
                                        "paused": (body or {}).get("is_paused")})
        return 200, {"outcome": "accepted"}
    m = re.fullmatch(r"/playback/(S\d+)", path)
    if m and method == "DELETE":
        with lock:
            record["stops"].append({"session": m.group(1), "position": (body or {}).get("position"), "at": time.time()})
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

    def stalls(self, sid):
        """True for the stream that stops sending data: the first one started in the stall scenario, the first two in stall-twice."""
        with lock:
            starts = record["starts"]
            if state["scenario"] == "deadline":
                return "line-died" not in state["once"]
            stuck = {"stall": 1, "stall-twice": 2}.get(state["scenario"], 0)
            return any(s["session"] == sid for s in starts[:stuck])

    def hang(self):
        """Sends nothing more for up to 90 s, or until the app gives up on the connection."""
        with lock:
            state["once"].add("line-died")
        until = time.time() + 90
        try:
            while time.time() < until:
                time.sleep(1)
                self.wfile.flush()
        except (BrokenPipeError, ConnectionResetError):
            pass
        self.close_connection = True

    def media(self, name, sid):
        path = os.path.join(HERE, name)
        size = os.path.getsize(path)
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
        with lock:
            record["reads"].append({"session": sid, "from": start})
        stall_at = int(size * STALL_SHARE) if self.stalls(sid) else None
        if stall_at is not None and start >= stall_at:
            return self.hang()
        self.send_response(206 if partial else 200)
        self.send_header("Content-Type", MEDIA[name])
        self.send_header("Accept-Ranges", "bytes")
        self.send_header("Content-Length", str(end - start + 1))
        if partial:
            self.send_header("Content-Range", f"bytes {start}-{end}/{size}")
        self.end_headers()
        if self.command == "HEAD":
            return
        with open(path, "rb") as f:
            f.seek(start)
            left = (end if stall_at is None else min(end, stall_at - 1)) - start + 1
            try:
                while left > 0:
                    chunk = f.read(min(4096 if stall_at is not None else 65536, left))
                    if not chunk:
                        break
                    self.wfile.write(chunk)
                    left -= len(chunk)
                    if stall_at is not None:
                        self.wfile.flush()
                        time.sleep(len(chunk) / STALL_PACE)
            except (BrokenPipeError, ConnectionResetError):
                return
        if stall_at is not None and end >= stall_at:
            self.hang()

    def send_text(self, text):
        raw = text.encode()
        self.send_response(200)
        self.send_header("Content-Type", "text/plain; charset=utf-8")
        self.send_header("Content-Length", str(len(raw)))
        self.end_headers()
        self.wfile.write(raw)

    def download_file(self, did):
        """The file of a download, with the faults of its scenario. Paced, so a test sees it on its way."""
        sc = state["scenario"]
        with lock:
            d = downloads.get(did)
            entry = dl_entry(d) if d else None
        if entry is None:
            return self.send_json(*problem(404, "Not Found"))
        if entry["status"] in ("preparing", "revoked"):
            return self.send_json(409, {"type": "https://silo.example/problems/conflict", "title": "Conflict", "status": 409})
        if sc == "dl-gone" and once("gone"):
            return self.send_json(409, {"type": "https://silo.example/problems/prepared_file_expired",
                                        "title": "Prepared file expired", "status": 409})
        path = os.path.join(HERE, "clip.mp4")
        size = os.path.getsize(path)
        # A phone asks for the rest of the file, "bytes=5000-", or for a piece of it, "bytes=5000-9999".
        m = re.match(r"bytes=(\d+)-(\d*)", self.headers.get("Range") or "")
        start = int(m.group(1)) if m else 0
        end = min(size, int(m.group(2)) + 1) if m and m.group(2) else size
        # The transfer after the cut: the token has run out meanwhile, for this call and every other.
        if sc == "dl-cut" and start > 0 and self.headers.get("Authorization") == "Bearer fake-access":
            once("ran-out")
            return self.send_json(*unauthorised())
        with lock:
            record["transfers"].append({"id": did, "from": start})
        cut = start + int((end - start) * 0.4) if sc == "dl-cut" and once("cut") else None
        if start >= size:
            self.send_response(416)
            self.send_header("Content-Range", f"bytes */{size}")
            self.send_header("Content-Length", "0")
            return self.end_headers()
        self.send_response(206 if m else 200)
        self.send_header("Content-Type", "video/mp4")
        self.send_header("ETag", '"clip-1"')
        self.send_header("Content-Length", str(end - start))
        if m:
            self.send_header("Content-Range", f"bytes {start}-{end - 1}/{size}")
        self.end_headers()
        with open(path, "rb") as f:
            f.seek(start)
            left = (cut or end) - start
            try:
                while left > 0:
                    chunk = f.read(min(32768, left))
                    self.wfile.write(chunk)
                    self.wfile.flush()
                    left -= len(chunk)
                    time.sleep(3 * len(chunk) / size)  # the whole file in about three seconds
            except (BrokenPipeError, ConnectionResetError):
                pass
        if cut:
            self.close_connection = True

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
        if state.get("away") and not (path.startswith(f"{API}/fake/") and path[len(API) + 6:] not in MEDIA):
            self.close_connection = True
            return
        if path.startswith(f"{API}/fake/") and path[len(API) + 6:] in MEDIA:
            return self.media(path[len(API) + 6:], query.get("s", [""])[0])
        if not path.startswith(API):
            return self.send_json(*problem(404, "Not Found"))
        # A token that ran out is refused everywhere, until the app has renewed it.
        if "ran-out" in state["once"] and self.headers.get("Authorization") == "Bearer fake-access" \
                and not path.startswith((f"{API}/auth/", f"{API}/fake/")):
            return self.send_json(*unauthorised())
        m = re.fullmatch(API + r"/downloads/(dl-\w+)/(file|subtitles/external:0)", path.replace("%3A", ":"))
        if m and dl_on():
            return self.download_file(m.group(1)) if m.group(2) == "file" else self.send_text(SUBTITLE)
        try:
            body = json.loads(raw) if raw else None
        except ValueError:
            body = None
        status, data = answer(self.command if self.command != "HEAD" else "GET", path[len(API):], query, body, self.headers)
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
