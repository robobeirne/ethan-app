#!/usr/bin/env python3
"""Turn silo-accounts.csv into one WhatsApp message per person.

  python3 messages.py --silo slo.example.com [--sheet silo-accounts.csv] [--out whatsapp-messages.txt]

Writes a private text file. Copy each block into that person's chat, then send
the guide pictures. Delete the file once everyone has their message.
"""
from __future__ import annotations

import argparse
import csv
import os

DOWNLOADER_CODE = "8022827"
DOWNLOAD = "github.com/robobeirne/ethan-app/releases/latest/download/ethan-aura.apk"

TEMPLATE = """Hi {first},

We're moving from Emby to Silo. On the Fire TV you'll use a new app called Ethan Aura.

Your Silo sign-in:
Username: {username}
Temporary password: {password}

Silo address: {silo}

The pictures below take you through it, about 15 minutes. Step 1 happens on your phone, the rest on the Fire TV.

Downloader code for step 4: {code}
(If the code fails, type aftv.news/{code} instead.)

Any trouble, send me a photo of the TV screen."""


def main() -> None:
    p = argparse.ArgumentParser(description=__doc__.split("\n\n")[0])
    p.add_argument("--silo", required=True, help="Silo address as people type it, e.g. slo.example.com")
    p.add_argument("--sheet", default="silo-accounts.csv")
    p.add_argument("--out", default="whatsapp-messages.txt")
    a = p.parse_args()

    with open(a.sheet, newline="", encoding="utf-8") as f:
        rows = [r for r in csv.DictReader(f) if r.get("temporary_password")]
    if not rows:
        raise SystemExit("No temporary passwords in the sheet. Run migrate.py with --apply first.")

    silo = a.silo.removeprefix("https://").removeprefix("http://").rstrip("/")
    blocks = []
    for r in rows:
        name = r["username"]
        first = name.split()[0].split(".")[0].capitalize()
        msg = TEMPLATE.format(first=first, username=name, password=r["temporary_password"], silo=silo, code=DOWNLOADER_CODE)
        blocks.append(f"==== {name} ====\n{msg}\n")

    fd = os.open(a.out, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(fd, "w", encoding="utf-8") as f:
        f.write("\n".join(blocks))
    print(f"{len(blocks)} messages written to {os.path.abspath(a.out)}. Delete it once sent.")


if __name__ == "__main__":
    main()
