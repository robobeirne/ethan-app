#!/usr/bin/env python3
"""Copy Emby user accounts to a Silo server.

Reads every user from Emby, creates a matching Silo account with a temporary
password and a default profile, and writes a private sheet with each person's
username and temporary password. Silo asks each person to choose a new password
at first sign-in.

Passwords do not move: Emby stores them as one-way hashes.

Watch history moves separately, with Silo's own importer
(Silo web: Settings, History import). See README.md.

Python 3.9+, standard library only. Runs in dry-run mode unless --apply is given.

Environment:
  EMBY_API_KEY   Emby dashboard, Advanced, API Keys
  SILO_API_KEY   Silo web, Settings, API keys (an admin key, scope admin:users is enough)

Example:
  export EMBY_API_KEY=...  SILO_API_KEY=sa_...
  python3 migrate.py --emby http://192.168.1.20:8096 --silo https://silo.example.com
  python3 migrate.py --emby http://192.168.1.20:8096 --silo https://silo.example.com --apply
"""
from __future__ import annotations

import argparse
import csv
import json
import os
import re
import secrets
import ssl
import sys
import urllib.error
import urllib.parse
import urllib.request

WORDS = (
    "amber anchor apple arrow aspen badge basil beach berry birch blaze bloom brook cabin camel candle "
    "canyon cedar cherry cider cliff clover cobalt comet coral cosmo cotton crane delta dune eagle "
    "ember falcon fern fig flint forest fox frost garnet ginger glade globe harbor hazel heron honey "
    "iris island ivy jade jasper kayak kite lagoon lemon lilac lime lotus maple marble meadow mint "
    "moss nectar oak ocean olive onyx orbit otter panda pearl pebble pepper pine planet plum pond "
    "poppy quartz raven reef river robin ruby saffron sage salmon sierra silver sky slate spruce "
    "stone summit swan thistle tiger topaz tulip velvet violet walnut willow wren zest"
).split()

TIMEOUT = 30


def temp_password() -> str:
    """Easy to read aloud or type on a TV remote. Passes Silo's strictest policy options."""
    a, b = secrets.choice(WORDS), secrets.choice(WORDS)
    return f"{a.capitalize()}-{b}-{secrets.randbelow(90) + 10}"


def slug(name: str) -> str:
    s = re.sub(r"[^a-z0-9._-]+", ".", name.strip().lower()).strip(".")
    return s or "user"


class Http:
    def __init__(self, base: str, headers: dict[str, str], insecure: bool = False):
        self.base = base.rstrip("/")
        self.headers = headers
        self.ctx = ssl._create_unverified_context() if insecure else None

    def call(self, method: str, path: str, body: dict | None = None) -> tuple[int, dict | list | None]:
        data = json.dumps(body).encode() if body is not None else None
        req = urllib.request.Request(self.base + path, data=data, method=method)
        for k, v in self.headers.items():
            req.add_header(k, v)
        req.add_header("Accept", "application/json")
        if data is not None:
            req.add_header("Content-Type", "application/json")
        try:
            with urllib.request.urlopen(req, timeout=TIMEOUT, context=self.ctx) as r:
                raw = r.read()
                return r.status, (json.loads(raw) if raw else None)
        except urllib.error.HTTPError as e:
            raw = e.read()
            try:
                return e.code, json.loads(raw) if raw else None
            except ValueError:
                return e.code, {"detail": raw[:300].decode(errors="replace")}


def emby_users(emby: Http) -> list[dict]:
    for path in ("/Users", "/emby/Users"):
        status, body = emby.call("GET", path)
        if status == 200 and isinstance(body, list):
            return body
        if status in (401, 403):
            sys.exit(f"Emby refused the API key (HTTP {status}). Check EMBY_API_KEY.")
    sys.exit(f"Could not read users from Emby at {emby.base}. Check the address and port (usually :8096).")


def silo_find(silo: Http, identity: str) -> dict | None:
    status, body = silo.call("GET", "/api/v2/admin/users?identity=" + urllib.parse.quote(identity))
    if status in (401, 403):
        sys.exit(f"Silo refused the API key (HTTP {status}). Use a key from an admin account.")
    if status != 200 or not isinstance(body, dict):
        sys.exit(f"Silo user lookup failed (HTTP {status}): {problem(body)}")
    items = body.get("items") or []
    return items[0] if items else None


def problem(body) -> str:
    if isinstance(body, dict):
        parts = [str(body.get(k)) for k in ("title", "detail") if body.get(k)]
        for err in body.get("errors") or []:
            if isinstance(err, dict):
                parts.append(f"{err.get('location', '')} {err.get('message', err.get('detail', ''))}".strip())
        return "; ".join(parts) or json.dumps(body)[:300]
    return str(body)[:300]


def load_emails(path: str | None) -> dict[str, str]:
    if not path:
        return {}
    out = {}
    with open(path, newline="", encoding="utf-8") as f:
        for row in csv.DictReader(f):
            name = (row.get("emby_username") or row.get("username") or "").strip().lower()
            email = (row.get("email") or "").strip()
            if name and email:
                out[name] = email
    return out


def main() -> None:
    p = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    p.add_argument("--emby", required=True, help="Emby server address, e.g. http://192.168.1.20:8096")
    p.add_argument("--silo", required=True, help="Silo server address, e.g. https://silo.example.com")
    p.add_argument("--emails", help="Optional CSV with columns emby_username,email")
    p.add_argument("--out", default="silo-accounts.csv", help="Private output sheet (default silo-accounts.csv)")
    p.add_argument("--include-disabled", action="store_true", help="Also copy users disabled in Emby")
    p.add_argument("--include-hidden", action="store_true", help="Also copy users hidden in Emby")
    p.add_argument("--skip", action="append", default=[], help="Emby username to leave out (repeatable)")
    p.add_argument("--emby-insecure", action="store_true", help="Accept a self-signed Emby certificate")
    p.add_argument("--apply", action="store_true", help="Create the accounts. Without it nothing changes.")
    a = p.parse_args()

    emby_key, silo_key = os.environ.get("EMBY_API_KEY"), os.environ.get("SILO_API_KEY")
    if not emby_key or not silo_key:
        sys.exit("Set EMBY_API_KEY and SILO_API_KEY in the environment first.")

    emby = Http(a.emby, {"X-Emby-Token": emby_key}, insecure=a.emby_insecure)
    silo = Http(a.silo, {"Authorization": f"Bearer {silo_key}"})
    emails = load_emails(a.emails)
    skip = {s.lower() for s in a.skip}

    users = emby_users(emby)
    print(f"Emby has {len(users)} users.\n")
    rows, created, failed = [], 0, 0

    for u in sorted(users, key=lambda x: (x.get("Name") or "").lower()):
        name = (u.get("Name") or "").strip()
        policy = u.get("Policy") or {}
        if not name:
            continue
        if name.lower() in skip:
            print(f"  skip      {name} (asked)")
            continue
        if policy.get("IsDisabled") and not a.include_disabled:
            print(f"  skip      {name} (disabled in Emby)")
            continue
        if policy.get("IsHidden") and not a.include_hidden:
            print(f"  skip      {name} (hidden in Emby)")
            continue

        connect = (u.get("ConnectUserName") or "").strip()
        email = emails.get(name.lower()) or (connect if "@" in connect else "") or f"{slug(name)}@no-email.invalid"
        was_admin = bool(policy.get("IsAdministrator"))

        existing = silo_find(silo, name) or (silo_find(silo, email) if not email.endswith(".invalid") else None)
        if existing:
            print(f"  exists    {name} (already on Silo, left as is)")
            rows.append({"username": name, "email": email, "temporary_password": "", "status": "already on Silo",
                         "note": "Emby admin" if was_admin else ""})
            continue

        password = temp_password()
        body = {
            "username": name,
            "email": email,
            "password": password,
            "require_password_change": True,
            "role": "user",
            "create_default_profile": True,
            "default_profile_name": name[:100],
        }
        note = "Emby admin: created as an ordinary user, promote in Silo if wanted" if was_admin else ""
        if not a.apply:
            print(f"  would add {name} <{email}>{'  [Emby admin]' if was_admin else ''}")
            rows.append({"username": name, "email": email, "temporary_password": "", "status": "dry run", "note": note})
            continue

        status, resp = silo.call("POST", "/api/v2/admin/users", body)
        if status == 201:
            created += 1
            print(f"  added     {name}")
            rows.append({"username": name, "email": email, "temporary_password": password, "status": "created", "note": note})
        else:
            failed += 1
            print(f"  FAILED    {name}: HTTP {status} {problem(resp)}")
            rows.append({"username": name, "email": email, "temporary_password": "", "status": f"failed {status}",
                         "note": problem(resp)})

    if a.apply:
        fd = os.open(a.out, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
        with os.fdopen(fd, "w", newline="", encoding="utf-8") as f:
            w = csv.DictWriter(f, fieldnames=["username", "email", "temporary_password", "status", "note"])
            w.writeheader()
            w.writerows(rows)
        print(f"\nCreated {created}, failed {failed}. Private sheet: {os.path.abspath(a.out)}")
        print("The sheet holds temporary passwords. Send each person only their own line, then delete the file.")
    else:
        print("\nDry run. Nothing changed. Add --apply to create these accounts.")


if __name__ == "__main__":
    main()
