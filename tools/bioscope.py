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
import json, re

from common import MOBILE_UA, collect_streams, get_json, query as _query

API = "https://api-dynamic.bioscopelive.com"

def _get(path):
    return get_json(API + path, {"user-agent": MOBILE_UA, "accept": "application/json"})

def search(query, limit=25):
    q = _query({"query": query, "limit": limit})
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

def resolve(route_uri):
    """Return {found, drm, sources[]} for a FREE Bioscope route_uri."""
    d = detail(route_uri)
    body = json.dumps(d)
    access = None
    m = re.search(r'"content_access":"([a-z_]+)"', body)
    if m: access = m.group(1)
    if access and access != "free":
        return {"found": False, "reason": access}
    srcs = collect_streams(d, keys=("url",), skip_drm=True)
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
