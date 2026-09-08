#!/usr/bin/env python3
"""
Mirror the "what's new" copy and screenshots to the public repo the app reads.
=============================================================================
The app's own repo is private, so raw.githubusercontent cannot serve it. A small
public repo — `sourov-cmd/moviehouse-releases` — holds exactly two things:

    whatsnew.json     a copy of release/whatsnew.json from this repo
    shots/*.png       the screenshots that file names

Nothing secret ever goes there. The app reads it at
https://raw.githubusercontent.com/sourov-cmd/moviehouse-releases/main/whatsnew.json
(BuildConfig.WHATSNEW_URL), so the update page can be corrected without shipping
a new APK.

Usage:
    export GITHUB_TOKEN=...            # classic PAT with repo scope
    python3 ops/publish_whatsnew.py                   # json + every shot it names
    python3 ops/publish_whatsnew.py --json-only
"""

from __future__ import annotations

import argparse
import base64
import json
import os
import sys
import urllib.error
import urllib.request

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
TARGET = os.environ.get("MH_RELEASES_REPO", "sourov-cmd/moviehouse-releases")
API = "https://api.github.com"


def gh(method: str, path: str, body: dict | None = None):
    tok = os.environ.get("GITHUB_TOKEN", "").strip()
    if not tok:
        raise SystemExit("GITHUB_TOKEN is not set")
    req = urllib.request.Request(
        API + path,
        data=json.dumps(body).encode() if body is not None else None,
        headers={
            "Authorization": "Bearer " + tok,
            "Accept": "application/vnd.github+json",
            "User-Agent": "moviehouse-ops",
        },
        method=method,
    )
    try:
        with urllib.request.urlopen(req, timeout=60) as r:
            return json.loads(r.read() or b"{}")
    except urllib.error.HTTPError as e:
        if e.code == 404:
            return None
        raise SystemExit(f"{method} {path} -> {e.code}: {e.read()[:400].decode('utf-8','replace')}")


def put_file(path_in_repo: str, data: bytes, message: str) -> None:
    """Create or update one file, whatever its current state."""
    cur = gh("GET", f"/repos/{TARGET}/contents/{path_in_repo}")
    body = {
        "message": message,
        "content": base64.b64encode(data).decode(),
    }
    if isinstance(cur, dict) and cur.get("sha"):
        if cur.get("content") and base64.b64decode(cur["content"]) == data:
            print("unchanged  " + path_in_repo)
            return
        body["sha"] = cur["sha"]
    gh("PUT", f"/repos/{TARGET}/contents/{path_in_repo}", body)
    print("pushed     " + path_in_repo)


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--json-only", action="store_true")
    a = ap.parse_args()

    src = os.path.join(REPO, "release", "whatsnew.json")
    doc = json.load(open(src))
    latest = max((r.get("versionCode", 0) for r in doc.get("releases", [])), default=0)

    put_file("whatsnew.json", open(src, "rb").read(), f"whatsnew: version {latest}")

    if a.json_only:
        return 0

    named = [h["shot"] for r in doc.get("releases", []) for h in r.get("highlights", [])
             if h.get("shot") and not h["shot"].startswith("http")]
    missing = []
    for name in named:
        local = os.path.join(REPO, "release", "shots", os.path.basename(name))
        if not os.path.isfile(local):
            missing.append(local)
            continue
        put_file("shots/" + os.path.basename(name), open(local, "rb").read(),
                 f"shot: {os.path.basename(name)}")
    if missing:
        print("MISSING (the update page would show an empty box):")
        for m in missing:
            print("  " + m)
        return 1
    print("done")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
