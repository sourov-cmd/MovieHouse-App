"""
Bioscope (bioscopelive.com / bioscopeplus.com) FREE-content resolver. Proven live 2026-08-24.

Bioscope's content API is OPEN: no token, no auth. Base: https://api-dynamic.bioscopelive.com
(a Laravel-style API returning {success,message,result}). Free items carry
content_access == "free" and their detail exposes a plain HLS on asset.bioscopelive.com
(some also on video.chorkicdn.com). Those play end to end. Premium items are
content_access in {subscription, purchase, purchase_or_subscription}: their `urls[]` only
carry DRM entries (drm: widevine/fairplay, provider: sonyliv, providers_content_id) with
url == null, so they are NOT resolvable free. This tool returns only the free ones.

Egress: api-dynamic.bioscopelive.com answers a Cloudflare Worker; run behind the gateway
egress like the rest of the stack.
"""
import json, re, urllib.parse, urllib.request

API = "https://api-dynamic.bioscopelive.com"
UA  = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36"

def _get(path):
    req = urllib.request.Request(API + path, headers={"user-agent": UA, "accept": "application/json"})
    return json.load(urllib.request.urlopen(req, timeout=25))

def search(query, limit=25):
    q = urllib.parse.urlencode({"query": query, "limit": limit})
    d = _get(f"/v1/search?{q}")
    try:
        return d["result"]["data"]["data"]
    except Exception:
        return []

# route_uri looks like /movies/<slug>, /series/<slug>, /videos/<slug>, /clips/<slug>.
# The detail endpoint is /v1/<type>/<slug> with the same first segment.
def detail(route_uri):
    ru = route_uri.strip("/")
    return _get("/v1/" + ru)

def _streams_from(obj):
    out = []
    def walk(o):
        if isinstance(o, dict):
            u = o.get("url")
            if isinstance(u, str) and (".m3u8" in u or ".mpd" in u) and not o.get("drm"):
                out.append({"url": u, "type": "dash" if ".mpd" in u else "hls"})
            for v in o.values(): walk(v)
        elif isinstance(o, list):
            for x in o: walk(x)
    walk(obj)
    seen, res = set(), []
    for s in out:
        if s["url"] in seen: continue
        seen.add(s["url"]); res.append(s)
    return res

def resolve(route_uri):
    """Return {found, drm, sources[]} for a FREE Bioscope route_uri."""
    d = detail(route_uri)
    body = json.dumps(d)
    access = None
    m = re.search(r'"content_access":"([a-z_]+)"', body)
    if m: access = m.group(1)
    if access and access != "free":
        return {"found": False, "reason": access}
    srcs = _streams_from(d)
    return {"found": bool(srcs), "drm": False, "access": access, "sources": srcs}

if __name__ == "__main__":
    import sys
    if len(sys.argv) > 2 and sys.argv[1] == "resolve":
        print(json.dumps(resolve(sys.argv[2]), indent=1))
    else:
        q = sys.argv[1] if len(sys.argv) > 1 else "bangla"
        items = search(q, 25)
        print(f"{len(items)} results")
        for it in items:
            if it.get("content_access") == "free" and it.get("route_uri"):
                print("  FREE", it.get("type"), it["route_uri"], it.get("title","")[:30])
