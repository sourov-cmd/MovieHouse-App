"""
Cloudflare + D1 helper for MovieHouse operations — no wrangler, no npm, no login.
=============================================================================
Every ops script in this folder talks to Cloudflare through this one file, so
there is exactly one place where credentials are read and one place where errors
are reported.

Credentials come from the environment. Nothing is ever written into the repo:

    export CF_API_TOKEN=...            # Cloudflare API token (account 2)
    export CF_API_BASE=...             # optional: another base URL (a local token-holding proxy)
    export CF_ACCOUNT_ID=2a32b6fbe7428f1dda56286a26300bdf
    export MH_D1_STORE=6a263e22-4ffe-4f5c-829f-da371f0aefec     # moviehouse-store
    export MH_KV_APK=65f92df0c583402c8d0f3308706ae137           # moviehouse-apk

The account id, database id and namespace id are the live ones and are not
secrets; they are defaulted below so a fresh clone works with only CF_API_TOKEN.

Usage:
    python3 ops/cfapi.py /accounts/$CF_ACCOUNT_ID/workers/scripts
    python3 -c "import ops.cfapi as c; print(c.d1('SELECT COUNT(*) n FROM users'))"
"""

from __future__ import annotations

import json
import os
import sys
import urllib.error
import urllib.request

# CF_API_BASE lets the same scripts run through a local proxy that holds the token
# (e.g. Viktor's cf_api_proxy.py, where CF_API_TOKEN is just the word "proxy").
API = os.environ.get("CF_API_BASE", "https://api.cloudflare.com/client/v4").rstrip("/")

ACCOUNT_ID = os.environ.get("CF_ACCOUNT_ID", "2a32b6fbe7428f1dda56286a26300bdf")
D1_STORE = os.environ.get("MH_D1_STORE", "6a263e22-4ffe-4f5c-829f-da371f0aefec")
KV_APK = os.environ.get("MH_KV_APK", "65f92df0c583402c8d0f3308706ae137")


class CfError(RuntimeError):
    pass


def _token() -> str:
    t = os.environ.get("CF_API_TOKEN", "").strip()
    if not t:
        raise CfError("CF_API_TOKEN is not set. See the header of ops/cfapi.py.")
    return t


def request(method: str, path: str, *, body: bytes | None = None,
            content_type: str | None = None, raw: bool = False):
    """One Cloudflare call. Returns `result` (or raw bytes when raw=True)."""
    url = path if path.startswith("http") else API + path
    headers = {"Authorization": "Bearer " + _token()}
    if content_type:
        headers["content-type"] = content_type
    req = urllib.request.Request(url, data=body, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=120) as r:
            data = r.read()
    except urllib.error.HTTPError as e:
        raise CfError(f"{method} {path} -> HTTP {e.code}: {e.read()[:500].decode('utf-8', 'replace')}") from None
    if raw:
        return data
    env = json.loads(data)
    if not env.get("success", False):
        raise CfError(f"{method} {path} -> {env.get('errors')}")
    return env.get("result")


def get(path: str):
    return request("GET", path)


def d1(sql: str, params: list | None = None, database: str | None = None) -> list[dict]:
    """Run one statement on D1 and return its rows."""
    db = database or D1_STORE
    body = json.dumps({"sql": sql, "params": params or []}).encode()
    res = request("POST", f"/accounts/{ACCOUNT_ID}/d1/database/{db}/query",
                  body=body, content_type="application/json")
    out: list[dict] = []
    for block in res or []:
        if not block.get("success", True):
            raise CfError(f"D1: {block}")
        out.extend(block.get("results") or [])
    return out


def kv_put(key: str, data: bytes, *, namespace: str | None = None,
           content_type: str = "application/octet-stream") -> None:
    """Write one KV value. Used to publish the APK the app downloads."""
    ns = namespace or KV_APK
    # multipart/form-data is what the KV "value + metadata" endpoint expects; a
    # plain body works too and is simpler, so that is what is used here.
    request("PUT", f"/accounts/{ACCOUNT_ID}/storage/kv/namespaces/{ns}/values/{key}",
            body=data, content_type=content_type)


def kv_get(key: str, *, namespace: str | None = None) -> bytes:
    ns = namespace or KV_APK
    return request("GET", f"/accounts/{ACCOUNT_ID}/storage/kv/namespaces/{ns}/values/{key}", raw=True)


def cfg_set(key: str, value: str) -> None:
    """Write one row of app_config — the table every phone reads on startup."""
    d1(
        "INSERT INTO app_config (k, v, updated_at) VALUES (?1, ?2, ?3) "
        "ON CONFLICT(k) DO UPDATE SET v = ?2, updated_at = ?3",
        [key, str(value), _now_ms()],
    )


def cfg_all() -> dict[str, str]:
    return {r["k"]: r["v"] for r in d1("SELECT k, v FROM app_config")}


def _now_ms() -> int:
    import time

    return int(time.time() * 1000)


if __name__ == "__main__":
    if len(sys.argv) < 2:
        print(__doc__)
        sys.exit(1)
    print(json.dumps(get(sys.argv[1]), indent=2)[:20000])
