"""
mh-account worker: লাইভ কোড নামানো ও নতুন কোড তোলা — wrangler ছাড়াই।
=============================================================================
আগের হ্যান্ডঅফে লেখা ছিল "Cloudflare API দিয়ে ডিপ্লয় করা worker-এর কোড নামানো
যায় না (405)"। ওটা `GET .../content` এর কথা। **`GET .../content/v2` কাজ করে**
এবং multipart আকারে প্রতিটা module ফিরিয়ে দেয়। তাই এখন নিয়মটা সহজ:

    python3 ops/deploy_account_worker.py pull     # লাইভ → gateway/account/ (ডিফ দেখে নাও)
    python3 ops/deploy_account_worker.py check    # লাইভ আর রিপো মিলছে কি না
    python3 ops/deploy_account_worker.py push     # gateway/account/ → লাইভ + যাচাই

⛔ নিয়ম যা কখনো ভাঙা যাবে না
  • push সব module একসাথে পাঠায়। PUT পুরো স্ক্রিপ্ট বদলে দেয়, তাই একটাও বাদ দিলে
    worker ভেঙে যাবে।
  • `keep_bindings` বাধ্যতামূলক — নইলে AUTH_SALT / OPS_TOKEN / IMPORT_TOKEN /
    SETUP_TOKEN, D1 `STORE` আর KV `APK` মুছে যাবে। AUTH_SALT হারালে **সব সেশন
    মরে যায়** এবং ১৬০+ জনকে আবার OTP মেইল পাঠাতে হবে (দিনে মাত্র ৩০০টা)।
  • push-এর আগে `pull` করে ডিফ দেখো: লাইভ কোড রিপোর চেয়ে এগিয়ে থাকতে পারে।
  • push-এর পরপরই স্ক্রিপ্ট নিজে ৪টা endpoint মেপে দেখে; খারাপ হলে
    `python3 ops/deploy_account_worker.py versions` দিয়ে আগের version-এ ফেরা যায়।

CF_API_TOKEN লাগবে (ops/cfapi.py-র হেডার দেখো)।
"""

from __future__ import annotations

import json
import os
import re
import secrets
import sys
import urllib.error
import urllib.request
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
import cfapi  # noqa: E402

SCRIPT = "mh-account"
MAIN_MODULE = "account-worker.js"
COMPAT_DATE = "2025-04-01"
KEEP = ["secret_text", "kv_namespace", "d1", "plain_text"]
SRC_DIR = Path(__file__).resolve().parent.parent / "gateway" / "account"
MODULES = [
    "account-worker.js", "auth.js", "admin.js", "app.js",
    "downloads.js", "progress.js", "config.js", "secrets.js", "brand-assets.js",
]
BASE = "https://account.sourovstore.dev"


# ------------------------------------------------------------------ pull
def pull() -> dict[str, bytes]:
    """লাইভ worker-এর প্রতিটা module ফেরায়।"""
    path = f"/accounts/{cfapi.ACCOUNT_ID}/workers/scripts/{SCRIPT}/content/v2"
    url = cfapi.API + path
    req = urllib.request.Request(url, headers={"Authorization": "Bearer " + cfapi._token()})
    with urllib.request.urlopen(req, timeout=120) as r:
        raw = r.read()
        ctype = r.headers.get("content-type", "")
    m = re.search(r'boundary=(?:"([^"]+)"|([^;]+))', ctype)
    if not m:
        raise cfapi.CfError(f"multipart আশা করেছিলাম, পেলাম: {ctype}")
    sep = ("--" + (m.group(1) or m.group(2)).strip()).encode()
    out: dict[str, bytes] = {}
    for part in raw.split(sep):
        if b"\r\n\r\n" not in part:
            continue
        head, body = part.split(b"\r\n\r\n", 1)
        fn = re.search(rb'filename="([^"]+)"', head)
        if not fn:
            continue
        out[fn.group(1).decode()] = body.rstrip(b"\r\n-")
    return out


# ------------------------------------------------------------------ push
def _multipart() -> tuple[bytes, str]:
    boundary = "----mh" + secrets.token_hex(16)
    meta = {
        "main_module": MAIN_MODULE,
        "compatibility_date": COMPAT_DATE,
        "compatibility_flags": [],
        "keep_bindings": KEEP,
    }
    chunks: list[bytes] = []

    def add(name: str, filename: str, ctype: str, payload: bytes) -> None:
        chunks.append(
            f'--{boundary}\r\nContent-Disposition: form-data; name="{name}"; '
            f'filename="{filename}"\r\nContent-Type: {ctype}\r\n\r\n'.encode()
            + payload + b"\r\n"
        )

    add("metadata", "metadata.json", "application/json", json.dumps(meta).encode())
    for name in MODULES:
        add(name, name, "application/javascript+module", (SRC_DIR / name).read_bytes())
    chunks.append(f"--{boundary}--\r\n".encode())
    return b"".join(chunks), f"multipart/form-data; boundary={boundary}"


def push() -> None:
    missing = [m for m in MODULES if not (SRC_DIR / m).exists()]
    if missing:
        raise SystemExit("module নেই: " + ", ".join(missing))
    body, ctype = _multipart()
    res = cfapi.request(
        "PUT", f"/accounts/{cfapi.ACCOUNT_ID}/workers/scripts/{SCRIPT}",
        body=body, content_type=ctype,
    )
    print(f"deployed {res.get('id')} — {res.get('modified_on')}")
    verify()


# ------------------------------------------------------------------ verify
def _get(path: str, headers: dict | None = None) -> tuple[int, str]:
    req = urllib.request.Request(BASE + path, method="GET")
    req.add_header("User-Agent", "MovieHouse-Android/ops")
    req.add_header("X-App-Version", "6")
    for k, v in (headers or {}).items():
        req.add_header(k, v)
    try:
        with urllib.request.urlopen(req, timeout=30) as r:
            return r.status, r.read(400).decode("utf-8", "replace")
    except urllib.error.HTTPError as e:
        return e.code, e.read(400).decode("utf-8", "replace")


def verify() -> None:
    print("\nযাচাই:")
    checks = [
        ("/v1/account/health", lambda s, b: s == 200 and '"ok"' in b),
        ("/v1/app/latest", lambda s, b: s == 200 and '"versionCode"' in b),
        ("/download", lambda s, b: s == 200),
        ("/v1/auth/nope", lambda s, b: s == 404),
    ]
    bad = 0
    for path, ok in checks:
        st, body = _get(path)
        good = ok(st, body)
        bad += 0 if good else 1
        print(f"  {'✅' if good else '❌'} {path} -> {st} {body[:60].strip()}")
    if bad:
        raise SystemExit("\n❌ ডিপ্লয়ের পর কিছু ঠিক নেই — `versions` দেখে রোলব্যাক করো।")
    print("  সব ঠিক আছে।")


def check() -> None:
    live = pull()
    diff = 0
    for name in MODULES:
        mine = (SRC_DIR / name).read_bytes()
        theirs = live.get(name)
        same = theirs is not None and theirs.strip() == mine.strip()
        diff += 0 if same else 1
        print(f"  {'=' if same else '≠'} {name}")
    print("রিপো আর লাইভ এক" if not diff else f"{diff}টা ফাইল আলাদা — push করার আগে pull করে দেখো")


def versions() -> None:
    res = cfapi.get(f"/accounts/{cfapi.ACCOUNT_ID}/workers/scripts/{SCRIPT}/versions")
    for v in (res or {}).get("items", [])[:10]:
        print(v["number"], v["id"], v["metadata"]["created_on"], v["metadata"]["author_email"])


def main() -> None:
    cmd = (sys.argv[1] if len(sys.argv) > 1 else "check").lower()
    if cmd == "pull":
        live = pull()
        for name, body in live.items():
            (SRC_DIR / name).write_bytes(body)
            print(f"{len(body):8d}  gateway/account/{name}")
        print("\nএখন `git diff gateway/account/` দেখে নাও।")
    elif cmd == "push":
        push()
    elif cmd == "verify":
        verify()
    elif cmd == "versions":
        versions()
    else:
        check()


if __name__ == "__main__":
    main()
