"""
Bongo (bongobd.com) FREE-content resolver for MovieHouse. Proven live 2026-08-24.

Scope, stated honestly: this resolves Bongo's FREE tier only (items where
subscription == False and payPerView == False). Those return a plain HLS manifest on
vod.bongobd.com with no DRM, and they play end to end. Paid/subscription content is
Axinom Widevine/PlayReady with server-side entitlement and CANNOT be resolved without a
genuinely entitled account; see INDEPENDENCE / BANGLA-OTT docs. Nothing here pretends
otherwise.

Egress: bongobd blocks datacentre/VPN IPs. api.bongo-solutions.com, accounts.bongobd.com
and vod.bongobd.com all answer a Cloudflare Worker but 403/000 an ordinary host, so this
must run behind the gateway/bee egress, exactly like the rest of the resolver stack.
"""
import base64, json, os, time, urllib.parse, urllib.request

ACCOUNTS = "https://accounts.bongobd.com"
API      = "https://api.bongo-solutions.com"
REALM    = "bongo"
CLIENT_ID       = "anonymous"
# A credential, so it is read from the environment and never committed.
CLIENT_SECRET   = os.environ.get("BONGO_CLIENT_SECRET", "")
PLATFORM_ID     = "abfea462-f64d-491e-9cd9-75ee001f45b0"
UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

_tok = {"v": None, "exp": 0}

def country_code(iso="BD"):
    # The API wants Country-Code as base64 of the ISO code. Raw "BD" -> 400 malformed.
    return base64.b64encode(iso.encode()).decode()

def anon_token():
    if not CLIENT_SECRET:
        raise RuntimeError("BONGO_CLIENT_SECRET is not set")
    if _tok["v"] and time.time() < _tok["exp"] - 60:
        return _tok["v"]
    body = urllib.parse.urlencode({
        "grant_type": "client_credentials",
        "client_id": CLIENT_ID, "client_secret": CLIENT_SECRET,
    }).encode()
    req = urllib.request.Request(
        f"{ACCOUNTS}/realms/{REALM}/protocol/openid-connect/token",
        data=body, headers={"content-type": "application/x-www-form-urlencoded", "user-agent": UA})
    d = json.load(urllib.request.urlopen(req, timeout=20))
    _tok["v"] = d["access_token"]
    _tok["exp"] = time.time() + int(d.get("expires_in", 3600))
    return _tok["v"]

def _headers(iso="BD"):
    return {
        "platform-id": PLATFORM_ID,
        "Country-Code": country_code(iso),
        "Authorization": "Bearer " + anon_token(),
        "origin": "https://www.bongobd.com",
        "referer": "https://www.bongobd.com/",
        "user-agent": UA,
    }

def _get(path, iso="BD"):
    req = urllib.request.Request(API + path, headers=_headers(iso))
    return json.load(urllib.request.urlopen(req, timeout=25))

def search(query, limit=20, iso="BD"):
    q = urllib.parse.urlencode({"query": query, "limit": limit})
    return _get(f"/spiderman/api/v1/contents/search?{q}", iso).get("items", [])

def is_free(item):
    return item.get("subscription") is False and not item.get("payPerView")

def resolve(bongo_id, iso="BD"):
    """Return {found, drm, sources:[{url,type}]} for a FREE Bongo content id.

    Refuses (found False, reason) for paid content, because the server withholds the
    manifest for it anyway (detail 403) — this keeps the resolver honest and cheap.
    """
    try:
        d = _get(f"/ironman/api/v1/content/detail/{bongo_id}", iso)
    except urllib.error.HTTPError as e:
        return {"found": False, "reason": f"detail_{e.code}"}
    c = d.get("content") or d.get("data") or d
    if not (c.get("subscription") is False and not c.get("payPerView")):
        return {"found": False, "reason": "not_free"}
    urls = []
    def walk(o):
        if isinstance(o, dict):
            for k, v in o.items():
                if k in ("manifestUrl", "hlsUrl", "videoUrl", "contentUrl", "url") and isinstance(v, str) and (".m3u8" in v or ".mpd" in v):
                    urls.append(v)
                else:
                    walk(v)
        elif isinstance(o, list):
            for x in o: walk(x)
    walk(c)
    seen, out = set(), []
    for u in urls:
        if u in seen: continue
        seen.add(u)
        out.append({"url": u, "type": "dash" if ".mpd" in u else "hls"})
    return {"found": bool(out), "drm": False, "sources": out}

def trailer(bongo_id, iso="BD"):
    """content-trailer is free for every title (even paid ones)."""
    d = _get(f"/ironman/api/v1/content/content-trailer/{bongo_id}", iso)
    s = json.dumps(d)
    import re
    m = re.findall(r'https?://[^"]+\.m3u8[^"]*', s)
    return [{"url": u, "type": "hls"} for u in dict.fromkeys(m)]

if __name__ == "__main__":
    import sys
    if len(sys.argv) > 1 and sys.argv[1] == "resolve":
        print(json.dumps(resolve(sys.argv[2]), indent=1))
    else:
        q = sys.argv[1] if len(sys.argv) > 1 else "natok"
        items = search(q, 20)
        frees = [it for it in items if is_free(it)]
        print(f"{len(items)} results, {len(frees)} free")
        for it in frees[:6]:
            r = resolve(it["id"])
            print(" ", it["id"], (it.get("title") or "")[:30], "->", r.get("found"), (r.get("sources") or [{}])[0].get("url","")[:70])
