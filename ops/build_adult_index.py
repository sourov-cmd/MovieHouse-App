#!/usr/bin/env python3
"""Build the 18+ index the app asks the gateway for (`app_config.mb_adult`).

Why this script exists
======================
The app is not allowed to judge a title by its name, and the origin's own fields cannot
do the job either: measured 2026-09-16, `The Seductive Sisters of Taiwan` is filed under
genre "Modern Drama" with `restrictKid: 0`, and `2046` under "Drama,Romance,Sci-Fi" —
both sit in the origin's own late-night shelves. A genre test alone therefore leaves
pornography on an ordinary shelf, which is exactly what the owner reported.

So the index is built from the places the origin itself keeps that material:

  1. every shelf of their late-night tab, paged to the end through their unsigned
     ranking endpoint (13 shelves, 758 distinct subjects on 2026-09-16), and
  2. their adult genre listings (Erotic / Hot / Adult, films and series) through the
     signed mobile API, which is where the bulk of the 4,300 already known came from.

Whatever is already published is kept: this only ever grows the list, minus the hand
cleared ids in `safe`, so a correction made by hand is never undone by a later crawl.

Usage
-----
    uv run python ops/build_adult_index.py --out /tmp/mb_adult.json          # crawl + merge
    uv run python ops/build_adult_index.py --out /tmp/mb_adult.json --quick  # shelves only

The file it writes is the exact value for `app_config.mb_adult`; writing it to D1 is a
separate, deliberate step (see docs/RUNBOOK.md), because that row is what keeps 18+ out
of the ordinary shelves on every phone.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
import time
import urllib.request

RANK = "https://movie-box.co/wefeed-h5api-bff/ranking-list/content"
GATEWAY = "https://api.sourovstore.dev"
APP_UA = "MovieHouse-Android/24"
WEB_UA = ("Mozilla/5.0 (Linux; Android 13; SM-A155F) AppleWebKit/537.36 "
          "Chrome/120 Mobile Safari/537.36")
ADULT_GENRES = ("Erotic", "Hot", "Adult")


def get_json(url: str, ua: str) -> dict:
    req = urllib.request.Request(url, headers={"User-Agent": ua, "Accept": "application/json"})
    with urllib.request.urlopen(req, timeout=40) as r:
        return json.loads(r.read().decode())


def published() -> tuple[set[str], set[str], int]:
    """What the gateway serves today: (adult, safe, version)."""
    o = get_json(f"{GATEWAY}/v1/mb-adult", APP_UA)
    return set(map(str, o.get("adult") or [])), set(map(str, o.get("safe") or [])), int(o.get("version") or 0)


def midnight_shelf_ids(worker_js: str) -> list[dict]:
    """The late-night shelves and their paging ids, read out of the Worker itself.

    They live in one place only — the recipe in gateway/worker.js — so this script can
    never drift from what the app is actually shown.
    """
    out = []
    for m in re.finditer(r'\{ id: "(mn-[^"]+)".*?\}', worker_js):
        line = m.group(0)
        cat = re.search(r'cat: "(\d+)"', line)
        title = re.search(r'title: "([^"]*)"', line)
        if cat:
            out.append({"id": m.group(1), "title": title.group(1) if title else m.group(1),
                        "cat": cat.group(1)})
    return out


def crawl_shelf(cat: str, cap_pages: int = 40) -> dict[str, dict]:
    """One curated shelf to the end. 20 a page; their `subjectList` is the row array."""
    found: dict[str, dict] = {}
    for page in range(1, cap_pages + 1):
        try:
            j = get_json(f"{RANK}?id={cat}&page={page}&perPage=20", WEB_UA)
        except Exception as exc:                                    # noqa: BLE001
            print(f"    page {page}: {exc}", file=sys.stderr)
            break
        rows = ((j.get("data") or {}).get("subjectList")) or []
        for it in rows:
            sid = str(it.get("subjectId") or "")
            if sid:
                found[sid] = {"title": it.get("title"), "genre": it.get("genre")}
        if len(rows) < 20:
            break
        time.sleep(0.05)
    return found


def crawl_genres(cap_pages: int = 60) -> dict[str, dict]:
    """Their adult genre listings through the signed mobile API.

    Uses the same probe client the measurements use, so the signing rules live in one
    place. Skipped by --quick, because it is the slow half and the shelves are the half
    that finds what the genres miss.

    TWO TRAPS, both measured on 2026-09-16, both of which put innocent titles on this
    list on the first attempt:

      * their `pager.hasMore` is **always true** for a genre listing — page 40 of
        `Adult` films answered three rows and still said there was more. So the end of a
        list is a page shorter than asked for, never their flag.
      * paged past the real end, the listing does not empty: it answers with unrelated
        rows (WWE matches, Roblox clips, music videos). A first run of this script
        collected 98 "new adult" ids that way, nearly all of them games.

    So a row is only believed when the genre it comes back with is itself one of theirs
    for adult material. A row that fails that test is not evidence of anything.
    """
    sys.path.insert(0, "/work/skills/moviehouse/scripts")
    try:
        import moviebox_probe as mb                                  # type: ignore
    except Exception as exc:                                         # noqa: BLE001
        print(f"  genre crawl unavailable ({exc}) — shelves only", file=sys.stderr)
        return {}
    m, _ = mb.client()
    found: dict[str, dict] = {}
    for subject_type in (1, 2):
        for genre in ADULT_GENRES:
            per = 20
            for page in range(1, cap_pages + 1):
                r = m.catalogue(subject_type, genre=genre, page=page, per_page=per)
                items = ((r.get("data") or {}).get("items")) or []
                for it in items:
                    sid = str(it.get("subjectId") or "")
                    g = (it.get("genre") or "").lower()
                    if sid and any(a.lower() in g for a in ADULT_GENRES + ("porn",)):
                        found[sid] = {"title": it.get("title"), "genre": it.get("genre")}
                # A short page is the end of the list. Their hasMore never says so.
                if len(items) < per:
                    break
            print(f"  type {subject_type} {genre:7s}: {len(found):5d} distinct so far")
    return found


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--out", required=True, help="where to write the app_config value")
    ap.add_argument("--worker", default="gateway/worker.js")
    ap.add_argument("--quick", action="store_true", help="late-night shelves only")
    args = ap.parse_args()

    known, safe, version = published()
    print(f"published now: {len(known)} adult, {len(safe)} cleared, version {version}")

    worker_js = open(args.worker, encoding="utf-8").read()
    shelves = midnight_shelf_ids(worker_js)
    found: dict[str, dict] = {}
    for sh in shelves:
        got = crawl_shelf(sh["cat"])
        for k, v in got.items():
            found.setdefault(k, dict(v, shelf=sh["title"]))
        print(f"  {sh['title']:22s} {len(got):5d} rows")
    if not args.quick:
        for k, v in crawl_genres().items():
            found.setdefault(k, dict(v, shelf="genre listing"))

    new = sorted(set(found) - known)
    merged = sorted((known | set(found)) - safe)
    out = {"version": version + 1, "adult": merged, "safe": sorted(safe)}
    with open(args.out, "w", encoding="utf-8") as f:
        json.dump(out, f, separators=(",", ":"))
    print(f"\ncrawled {len(found)} distinct, {len(new)} of them new; merged list {len(merged)}")
    for sid in new[:20]:
        v = found[sid]
        print(f"  new {sid}  {str(v.get('title'))[:48]:50s} {v.get('genre')} <- {v.get('shelf')}")
    print(f"written: {args.out} (version {out['version']})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
