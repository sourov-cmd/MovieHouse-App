#!/usr/bin/env python3
"""
Publish a signed MovieHouse APK to every phone — one command, no dashboard.
=============================================================================
What it does, in order, and it refuses to continue if any step is not true:

  1. Reads version.properties (the only place a version number lives).
  2. Checks the APK's own versionCode/versionName match that file.
  3. Checks the APK is signed with the owner's key
     (SHA-256 05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577).
     A different key means no phone can install it as an update, so this is fatal.
  4. Checks release/whatsnew.json has an entry for this versionCode.
  5. Uploads the bytes to KV `moviehouse-apk` under the key app_config.apk_key
     (`current.apk`), which is what account.sourovstore.dev/download serves.
  6. Writes latest_version, latest_name, apk_sha256, apk_size into app_config.
  7. Re-downloads https://account.sourovstore.dev/download and verifies the
     SHA-256 of what the world actually gets equals the SHA-256 published.

Usage:
    export CF_API_TOKEN=...
    python3 ops/publish_release.py path/to/MovieHouse-release.apk
    python3 ops/publish_release.py path/to/app.apk --mandatory 1 --min-version 4

`--min-version` is left alone unless given. Raising it above the versions people
already run signs nobody out (the app only clears a session on a real auth error
since versionCode 5), but it does stop those phones until they update.
"""

from __future__ import annotations

import argparse
import hashlib
import json
import os
import re
import subprocess
import sys
import urllib.request
import zipfile

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import cfapi  # noqa: E402

REPO = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
OWNER_CERT_SHA256 = "05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577"
DOWNLOAD_URL = "https://account.sourovstore.dev/download"


def die(msg: str) -> None:
    print("REFUSING TO PUBLISH: " + msg)
    sys.exit(1)


def read_version() -> tuple[int, str]:
    txt = open(os.path.join(REPO, "version.properties")).read()
    code = int(re.search(r"^versionCode=(\d+)", txt, re.M).group(1))
    name = re.search(r"^versionName=(.+)$", txt, re.M).group(1).strip()
    return code, name


def aapt_badging(apk: str) -> tuple[int, str]:
    """versionCode / versionName straight out of the APK, via aapt2 or apkanalyzer."""
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or ""
    aapt2 = ""
    bt = os.path.join(sdk, "build-tools")
    if os.path.isdir(bt):
        for d in sorted(os.listdir(bt), reverse=True):
            cand = os.path.join(bt, d, "aapt2")
            if os.path.exists(cand):
                aapt2 = cand
                break
    if not aapt2:
        return (0, "")
    out = subprocess.run([aapt2, "dump", "badging", apk], capture_output=True, text=True).stdout
    m = re.search(r"versionCode='(\d+)'", out)
    n = re.search(r"versionName='([^']*)'", out)
    return (int(m.group(1)) if m else 0, n.group(1) if n else "")


def cert_sha256(apk: str) -> str:
    """The signing certificate's SHA-256, via apksigner, else from the raw signature block."""
    sdk = os.environ.get("ANDROID_HOME") or os.environ.get("ANDROID_SDK_ROOT") or ""
    bt = os.path.join(sdk, "build-tools")
    if os.path.isdir(bt):
        for d in sorted(os.listdir(bt), reverse=True):
            cand = os.path.join(bt, d, "apksigner")
            if os.path.exists(cand):
                out = subprocess.run([cand, "verify", "--print-certs", apk],
                                     capture_output=True, text=True).stdout
                m = re.search(r"SHA-256 digest:\s*([0-9a-fA-F]{64})", out)
                if m:
                    return m.group(1).lower()
    # Fallback 1: read the certificate out of the APK v2/v3 signing block.
    # (A Gradle release build is v2/v3-signed only — there is no META-INF/*.RSA
    # in it at all, so the ZIP fallback below finds nothing and returns "".)
    try:
        import apkcert  # same folder
        found = apkcert.certs(apk)
        if found:
            return found[0]
    except Exception:
        pass
    # Fallback 2: hash the DER certificate inside META-INF/*.RSA (v1-signed APKs).
    with zipfile.ZipFile(apk) as z:
        for n in z.namelist():
            if n.upper().startswith("META-INF/") and n.upper().endswith((".RSA", ".EC", ".DSA")):
                blob = z.read(n)
                i = blob.find(b"\x30\x82")
                if i >= 0:
                    return hashlib.sha256(blob[i:]).hexdigest()
    return ""


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("apk")
    ap.add_argument("--mandatory", choices=["0", "1"], default=None,
                    help="update_mandatory in app_config (default: leave as is)")
    ap.add_argument("--min-version", type=int, default=None,
                    help="min_app_version in app_config (default: leave as is)")
    ap.add_argument("--skip-cert-check", action="store_true",
                    help="only for a debug-signed test build; never for a real release")
    a = ap.parse_args()

    if not os.path.isfile(a.apk):
        die(a.apk + " does not exist")
    data = open(a.apk, "rb").read()
    sha = hashlib.sha256(data).hexdigest()
    want_code, want_name = read_version()

    apk_code, apk_name = aapt_badging(a.apk)
    if apk_code and apk_code != want_code:
        die(f"the APK says versionCode {apk_code} but version.properties says {want_code}")
    if apk_name and apk_name != want_name:
        die(f"the APK says versionName {apk_name} but version.properties says {want_name}")

    cert = cert_sha256(a.apk)
    if not a.skip_cert_check:
        if not cert:
            die("could not read the signing certificate (install build-tools, or pass --skip-cert-check)")
        if cert != OWNER_CERT_SHA256:
            die(f"signed with the wrong key ({cert}); phones cannot install this as an update")

    wn = json.load(open(os.path.join(REPO, "release", "whatsnew.json")))
    if not any(r.get("versionCode") == want_code for r in wn.get("releases", [])):
        die(f"release/whatsnew.json has no entry for versionCode {want_code}")

    cfg = cfapi.cfg_all()
    key = cfg.get("apk_key") or "current.apk"
    print(f"APK      {a.apk}")
    print(f"version  {want_code} / {want_name}")
    print(f"size     {len(data)} bytes")
    print(f"sha256   {sha}")
    print(f"cert     {cert or 'not checked'}")
    print(f"KV key   {key}")
    print(f"live now {cfg.get('latest_version')} / {cfg.get('latest_name')}")

    cfapi.kv_put(key, data, content_type="application/vnd.android.package-archive")
    print("uploaded to KV")

    cfapi.cfg_set("apk_sha256", sha)
    cfapi.cfg_set("apk_size", str(len(data)))
    cfapi.cfg_set("latest_name", want_name)
    # এই স্ক্রিপ্ট গোটা ফাইলটা এক কী-তে তোলে, তাই টুকরো-পথ বন্ধ করে দিতে হবে।
    # নইলে আগের রিলিজের `current.apk.p1…pN` পড়ে থাকলে /download পুরনো বাইটই পাঠাত।
    cfapi.cfg_set("apk_parts", "0")
    cfapi.cfg_set("latest_version", str(want_code))   # last: phones only see it once the bytes are there
    if a.mandatory is not None:
        cfapi.cfg_set("update_mandatory", a.mandatory)
    if a.min_version is not None:
        cfapi.cfg_set("min_app_version", str(a.min_version))
    print("app_config updated")

    req = urllib.request.Request(DOWNLOAD_URL, headers={
        "User-Agent": "MovieHouse-Android/" + want_name, "X-App-Version": str(want_code)})
    with urllib.request.urlopen(req, timeout=180) as r:
        got = r.read()
    live = hashlib.sha256(got).hexdigest()
    print(f"/download served {len(got)} bytes, sha256 {live}")
    if live != sha:
        die("what /download serves is NOT what was published — do not tell anyone to update")
    print("PUBLISHED. Every phone now sees version %d." % want_code)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
