#!/usr/bin/env python3
"""
MovieBox Direct client — reference implementation of the reverse-engineered flow.

Flow:
  1. Build X-Client-Token = "<unix_sec>,<md5(reverse(str(unix_sec)))>"
  2. GET /country-code with that token -> server returns a guest Bearer JWT
     in the `x-user` response header (and set-cookie).
  3. Use `Authorization: Bearer <JWT>` for search / trending / play.

No secret key is required. This mirrors movie-box.co (Nuxt) which shares the
same backend as the MovieBox mobile app.

Usage:
    python3 moviebox_direct.py search "Fight Club"
    python3 moviebox_direct.py play <subjectId> [se] [ep] [detailPath]
"""
import sys, time, json, hashlib, urllib.request, urllib.error

BASE = "https://h5-api.aoneroom.com/wefeed-h5api-bff"
REFERER = "https://movie-box.co/"


def client_token():
    ts = int(time.time())
    rev = str(ts)[::-1]
    md5 = hashlib.md5(rev.encode()).hexdigest()
    return f"{ts},{md5}"


def _req(path, method="GET", body=None, headers=None):
    url = path if path.startswith("http") else BASE + path
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(url, data=data, method=method)
    req.add_header("Accept", "application/json")
    req.add_header("Referer", REFERER)
    if data is not None:
        req.add_header("Content-Type", "application/json")
    for k, v in (headers or {}).items():
        req.add_header(k, v)
    try:
        r = urllib.request.urlopen(req, timeout=20)
        return r.status, dict(r.headers), r.read()
    except urllib.error.HTTPError as e:
        return e.code, dict(e.headers), e.read()


def get_guest_jwt():
    """Issue a guest Bearer JWT (valid ~90 days). Cache it in prod."""
    status, hdrs, _ = _req("/country-code", headers={"X-Client-Token": client_token()})
    xuser = hdrs.get("x-user") or hdrs.get("X-User")
    if xuser:
        try:
            return json.loads(xuser).get("token")
        except Exception:
            pass
    # fall back to set-cookie
    sc = hdrs.get("set-cookie") or ""
    if "token=" in sc:
        return sc.split("token=", 1)[1].split(";", 1)[0]
    return None


def auth_headers(jwt):
    return {
        "Authorization": f"Bearer {jwt}",
        "X-Client-Info": json.dumps({"timezone": "America/Los_Angeles"}),
        "X-Request-Lang": "en",
    }


def search(jwt, keyword, page=1, per_page=5, subject_type=0):
    _, _, body = _req("/subject/search", method="POST",
                      body={"keyword": keyword, "page": page,
                            "perPage": per_page, "subjectType": subject_type},
                      headers=auth_headers(jwt))
    return json.loads(body)


def play(jwt, subject_id, se=0, ep=0, detail_path=""):
    q = (f"/subject/play?subjectId={subject_id}&se={se}&ep={ep}"
         f"&detailPath={detail_path}&streamSignType=1"
         f"&supportCodecs[hevc]=1&supportCodecs[h264]=1")
    h = auth_headers(jwt)
    h["X-Vip-Restrict"] = "1"
    _, _, body = _req(q, headers=h)
    return json.loads(body) if body else {}


if __name__ == "__main__":
    jwt = get_guest_jwt()
    print(f"[guest JWT] len={len(jwt) if jwt else 0}")
    if len(sys.argv) >= 2 and sys.argv[1] == "search":
        res = search(jwt, sys.argv[2])
        for it in res.get("data", {}).get("items", []):
            print(f"  {it.get('subjectId')}  type={it.get('subjectType')}  {it.get('title')}")
    elif len(sys.argv) >= 3 and sys.argv[1] == "play":
        sid = sys.argv[2]
        se = sys.argv[3] if len(sys.argv) > 3 else 0
        ep = sys.argv[4] if len(sys.argv) > 4 else 0
        dp = sys.argv[5] if len(sys.argv) > 5 else ""
        print(json.dumps(play(jwt, sid, se, ep, dp), indent=2)[:2000])
    else:
        print("usage: moviebox_direct.py search <keyword> | play <subjectId> [se] [ep] [detailPath]")
