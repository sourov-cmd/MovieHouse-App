#!/usr/bin/env python3
"""Bake the live recipe into the APK as app/src/main/assets/mb_recipe.json.

WHY
---
Two owner reports of 2026-09-16: the app opened on the OLD home for a beat and then flipped
to the new one, and offline it stayed on the old home. Both are the same thing — a phone with
no recipe yet has no shape for home, so it drew the older page. Keeping the last recipe on
disk fixed every launch after the first; this file fixes the first one, and the offline first
one, by shipping the shape inside the APK.

RULES
-----
* The network is still the authority. `MovieBoxClient.init` writes this asset to the recipe
  file only when that file does not exist, and the next live answer overwrites it.
* Run this AFTER deploying the Worker and BEFORE building the release, so the baked copy is
  what the gateway actually serves this version. It is a snapshot, never a source of truth.
* The User-Agent matters: the gateway tailors the recipe by version, so it is asked as the
  version being released.

    python3 ops/bake_recipe.py 1.2.3
"""
import json
import pathlib
import sys
import urllib.request

RECIPE_URL = "https://api.sourovstore.dev/v1/mb-recipe"
ASSET = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/mb_recipe.json"


def fetch(version: str) -> dict:
    req = urllib.request.Request(
        RECIPE_URL,
        headers={"User-Agent": f"MovieHouse-Android/{version}", "Accept": "application/json"},
    )
    with urllib.request.urlopen(req, timeout=30) as r:
        return json.loads(r.read().decode())


def main() -> int:
    version = sys.argv[1] if len(sys.argv) > 1 else "1.2.3"
    recipe = fetch(version)
    if int(recipe.get("version", 0)) > 4:
        print(f"refusing: recipe version {recipe.get('version')} is newer than this app reads")
        return 1
    for key in ("rails", "tabs", "mobile", "home"):
        if not recipe.get(key):
            print(f"refusing: live recipe has no {key}")
            return 1
    ASSET.parent.mkdir(parents=True, exist_ok=True)
    ASSET.write_text(json.dumps(recipe, separators=(",", ":"), ensure_ascii=False))
    print(
        f"baked {ASSET} — version {recipe['version']}, "
        f"{len(recipe['rails'])} rails, {len(recipe['tabs'])} tabs, "
        f"home={recipe['home']}, sources={recipe.get('sources')}"
    )
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
