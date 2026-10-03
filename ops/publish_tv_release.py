#!/usr/bin/env python3
"""
Publish a signed MovieHouse TV APK to every TV — one command, no dashboard.
=============================================================================
The TV counterpart of ops/publish_release.py. The TV has its own release line
(tv/version.properties, GitHub Release `tv-v<name>+<code>`) and its own record in
KV: `tv/latest.json` in namespace `moviehouse-apk`, which is what BOTH
`account.sourovstore.dev/tv` (the download) and `/v1/app/latest?app=tv` (the TV
app's update check, TvUpdater) read. Nothing of the phone's (`app_config`,
`/download`, `current.apk`) is touched.

What it does, in order — and it refuses to continue if any step is not true:

  1. Reads tv/version.properties (the only place the TV version lives).
  2. Reads versionCode/versionName/package out of the APK itself (ops/apkinfo.py,
     no SDK needed) and checks them against that file and the package name.
  3. Checks the APK is signed with the owner's key
     (SHA-256 05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577).
     A different key means no TV can install it as an update, so this is fatal.
  4. Uploads the bytes to KV under `tv/MovieHouse-TV-<name>-<code>.apk`
     (one key; or `.p1 … .pN` pieces with --part-size, exactly the layout the
     Worker already understands), then reads every byte back from KV and checks
     the SHA-256 — before anything is switched over.
  5. Writes `tv/latest.json` LAST: {key, parts, name, code, size, sha256, min,
     notes, mandatory}. Until this write, every TV still sees the old release;
     after it, every TV sees the new one. There is no half-published state.
  6. Re-downloads https://account.sourovstore.dev/tv (and re-reads
     /v1/app/latest?app=tv) and verifies the SHA-256 of what the world actually
     gets equals the SHA-256 published. The Worker caches the record for up to
     60 s, so this step retries for a few minutes before it gives up.

Usage:
    export CF_API_TOKEN=...                       # Cloudflare account 2 ("Snrgngbd")
    python3 ops/publish_tv_release.py path/to/MovieHouse-TV-1.2.2-5.apk
    python3 ops/publish_tv_release.py tv.apk --notes-file release/tv-notes.txt
    python3 ops/publish_tv_release.py tv.apk --min 5          # TVs below code 5 must update
    python3 ops/publish_tv_release.py tv.apk --part-size 700000   # pieces, as the old uploads
    python3 ops/publish_tv_release.py --verify                # only check the live state

`--min` is the TV's own gate (`min` in tv/latest.json, 0 = off): a TV whose
X-Client-Version is below it gets 426 from the account API until it updates.
Leave it alone unless you really mean to lock old TVs out.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import sys
import time
import urllib.error
import urllib.request

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import apkcert  # noqa: E402
import apkinfo  # noqa: E402
import cfapi  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OWNER_CERT_SHA256 = "05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577"
TV_PACKAGE = "dev.sourovstore.moviehouse.tv"
ACCOUNT_BASE = "https://account.sourovstore.dev"
DOWNLOAD_URL = ACCOUNT_BASE + "/tv"
LATEST_URL = ACCOUNT_BASE + "/v1/app/latest?app=tv"
META_KEY = "tv/latest.json"
MAX_PARTS = 50  # the Worker refuses more (account-live/app.js appDownloadTv)


def die(msg: str) -> None:
    print("REFUSING TO PUBLISH: " + msg)
    sys.exit(1)


def read_tv_version() -> tuple[int, str]:
    txt = open(os.path.join(REPO, "tv", "version.properties")).read()
    code = int(re.search(r"^versionCode=(\d+)", txt, re.M).group(1))
    name = re.search(r"^versionName=(.+)$", txt, re.M).group(1).strip()
    return code, name


def apk_key(name: str, code: int) -> str:
    return f"tv/MovieHouse-TV-{name}-{code}.apk"


def split_parts(data: bytes, part_size: int) -> list[bytes]:
    """The piece layout the Worker joins back: key.p1 … key.pN, in order, no gaps."""
    if part_size <= 0:
        return [data]
    return [data[i:i + part_size] for i in range(0, len(data), part_size)] or [b""]


def build_meta(*, key: str, parts: int, name: str, code: int, data: bytes,
               min_code: int, notes: str, mandatory: bool) -> dict:
    """Exactly the record account-live/app.js reads (mhTvRelease / appDownloadTv)."""
    return {
        "key": key,
        "parts": parts,          # 0 = the whole file is under `key`; N = key.p1 … key.pN
        "name": name,
        "code": code,
        "size": len(data),
        "sha256": hashlib.sha256(data).hexdigest(),  # TvUpdater refuses a release without it
        "min": min_code,
        "notes": notes,
        "mandatory": mandatory,
    }


def http_get(url: str, *, timeout: int = 180, headers: dict | None = None) -> tuple[int, dict, bytes]:
    req = urllib.request.Request(url, headers={
        "User-Agent": "MovieHouse-TV/publish", "Cache-Control": "no-cache", **(headers or {})})
    try:
        with urllib.request.urlopen(req, timeout=timeout) as r:
            return r.status, dict(r.headers), r.read()
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read()


def verify_live(expect_sha: str | None, expect_code: int | None, *, tries: int = 1, pause: int = 20) -> bool:
    """What a TV gets right now. With expect_* = None it just reports."""
    for attempt in range(1, tries + 1):
        bust = f"?v={int(time.time())}"
        st, _, body = http_get(LATEST_URL + f"&t={int(time.time())}")
        latest = {}
        try:
            latest = json.loads(body)
        except Exception:
            pass
        st2, hdr, apk = http_get(DOWNLOAD_URL + bust)
        got = hashlib.sha256(apk).hexdigest() if st2 == 200 else ""
        print(f"[live] /v1/app/latest?app=tv -> {st} code={latest.get('versionCode')} name={latest.get('versionName')} "
              f"sha256={str(latest.get('sha256'))[:16]}… size={latest.get('sizeBytes')} min={latest.get('minVersion')}")
        cd = next((v for k, v in hdr.items() if k.lower() == "content-disposition"), "")
        print(f"[live] /tv -> {st2} {len(apk)} bytes sha256={got[:16]}… ({cd})")
        ok_meta = expect_code is None or (latest.get("versionCode") == expect_code and latest.get("sha256") == expect_sha)
        ok_file = expect_sha is None or got == expect_sha
        if ok_meta and ok_file:
            return True
        if attempt < tries:
            print(f"       not switched over yet (Worker caches the record up to 60 s); retry {attempt}/{tries - 1} in {pause}s")
            time.sleep(pause)
    return False


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    ap.add_argument("apk", nargs="?", help="the signed TV APK (asset of GitHub Release tv-v<name>+<code>)")
    ap.add_argument("--notes", default=None, help="release notes shown on the TV's update card")
    ap.add_argument("--notes-file", default=None, help="file with the release notes (UTF-8)")
    ap.add_argument("--min", dest="min_code", type=int, default=None,
                    help="TV gate: lowest versionCode still allowed (default: keep the current value)")
    ap.add_argument("--mandatory", choices=["0", "1"], default=None,
                    help="mark the update mandatory on the TV (default: keep the current value)")
    ap.add_argument("--part-size", type=int, default=0,
                    help="upload in pieces of this many bytes (0 = one key, the default)")
    ap.add_argument("--skip-cert-check", action="store_true",
                    help="only for a debug-signed test build; never for a real release")
    ap.add_argument("--verify", action="store_true", help="only verify the live TV release; publish nothing")
    ap.add_argument("--dry-run", action="store_true", help="do every check, print the record, upload nothing")
    a = ap.parse_args()

    if a.verify:
        meta = None
        try:
            meta = json.loads(cfapi.kv_get(META_KEY))
            print(f"[kv]   {META_KEY} = {json.dumps(meta)}")
        except Exception as e:  # without a token we can still look from the outside
            print(f"[kv]   (not read: {e})")
        ok = verify_live(meta.get("sha256") if meta else None, meta.get("code") if meta else None)
        print("LIVE OK" if ok else "LIVE DOES NOT MATCH KV RECORD")
        return 0 if ok else 1

    if not a.apk:
        ap.error("the APK path is required (or --verify)")
    if not os.path.isfile(a.apk):
        die(a.apk + " does not exist")
    data = open(a.apk, "rb").read()
    sha = hashlib.sha256(data).hexdigest()
    want_code, want_name = read_tv_version()

    try:
        info = apkinfo.apk_info(a.apk)
    except Exception as e:
        die(f"cannot read the APK's manifest ({e})")
    if info.get("package") != TV_PACKAGE:
        die(f"this is not the TV app: package {info.get('package')!r}, expected {TV_PACKAGE!r} "
            "(the phone APK goes through ops/publish_release.py)")
    if info.get("versionCode") != want_code:
        die(f"the APK says versionCode {info.get('versionCode')} but tv/version.properties says {want_code}")
    if info.get("versionName") != want_name:
        die(f"the APK says versionName {info.get('versionName')!r} but tv/version.properties says {want_name!r}")

    cert = ""
    try:
        found = apkcert.certs(a.apk)
        cert = found[0] if found else ""
    except (Exception, SystemExit):  # apkcert exits on "no APK signing block"
        cert = ""
    if not a.skip_cert_check:
        if not cert:
            die("could not read the signing certificate (pass --skip-cert-check only for a debug build)")
        if cert != OWNER_CERT_SHA256:
            die(f"signed with the wrong key ({cert}); TVs cannot install this as an update")

    if a.part_size < 0:
        die("--part-size must be >= 0")
    pieces = split_parts(data, a.part_size)
    if a.part_size and len(pieces) > MAX_PARTS:
        die(f"{len(pieces)} pieces; the Worker serves at most {MAX_PARTS} — use a bigger --part-size")

    notes = a.notes or ""
    if a.notes_file:
        notes = open(a.notes_file, encoding="utf-8").read().strip()

    # Current record: keep min/mandatory unless told otherwise, and never go backwards.
    current = {}
    try:
        current = json.loads(cfapi.kv_get(META_KEY)) or {}
    except cfapi.CfError as e:
        if "404" not in str(e):
            raise
    cur_code = int(current.get("code") or 0)
    if cur_code > want_code:
        die(f"the live TV release is already versionCode {cur_code} (> {want_code}); refusing to go backwards")
    if cur_code == want_code and current.get("sha256") == sha:
        print(f"versionCode {want_code} with this exact file is already live; nothing to do.")
        return 0
    min_code = a.min_code if a.min_code is not None else int(current.get("min") or 0)
    if min_code > want_code:
        die(f"--min {min_code} is above the release itself ({want_code}); every TV would be locked out")
    mandatory = (a.mandatory == "1") if a.mandatory is not None else bool(current.get("mandatory"))

    key = apk_key(want_name, want_code)
    parts = len(pieces) if a.part_size else 0
    meta = build_meta(key=key, parts=parts, name=want_name, code=want_code, data=data,
                      min_code=min_code, notes=notes, mandatory=mandatory)

    print(f"APK      {a.apk}")
    print(f"package  {info['package']}")
    print(f"version  {want_code} / {want_name}")
    print(f"size     {len(data)} bytes")
    print(f"sha256   {sha}")
    print(f"cert     {cert or 'not checked'}")
    print(f"KV key   {key}" + (f" in {parts} pieces of {a.part_size} B" if parts else " (one key)"))
    print(f"live now {current.get('code')} / {current.get('name')} (min {current.get('min', 0)})")
    print(f"record   {json.dumps(meta)}")
    if a.dry_run:
        print("DRY RUN — nothing uploaded.")
        return 0

    # 4. bytes first …
    if parts:
        for i, piece in enumerate(pieces, 1):
            cfapi.kv_put(f"{key}.p{i}", piece, content_type="application/octet-stream")
            print(f"uploaded {key}.p{i} ({len(piece)} B)")
    else:
        cfapi.kv_put(key, data, content_type="application/vnd.android.package-archive")
        print(f"uploaded {key}")

    # … read back and check before anyone can be pointed at them
    h = hashlib.sha256()
    total = 0
    for name in ([f"{key}.p{i}" for i in range(1, parts + 1)] if parts else [key]):
        chunk = cfapi.kv_get(name)
        h.update(chunk)
        total += len(chunk)
    if total != len(data) or h.hexdigest() != sha:
        die(f"KV read-back differs ({total} bytes, sha256 {h.hexdigest()}); tv/latest.json NOT written, TVs unaffected")
    print(f"read back from KV: {total} bytes, sha256 matches")

    # 5. the switch-over: one small write, last
    cfapi.kv_put(META_KEY, json.dumps(meta).encode("utf-8"), content_type="application/json")
    print(f"wrote {META_KEY}")

    # 6. what the world gets
    if not verify_live(sha, want_code, tries=12, pause=20):
        die("what /tv serves is NOT what was published — do not tell anyone to update "
            "(the old pieces are still in KV; re-run, or restore the previous tv/latest.json)")
    print("PUBLISHED. Every TV now sees version %d (%s)." % (want_code, want_name))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
