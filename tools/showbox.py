"""
ShowBox -> FebBox, the `s3` Screenscape family. Proven 2026-08-24.

This is the highest quality path in the whole project: direct MKV and MP4 with HTTP Range,
up to 4K. Fight Club returns a 37.82 GB 2160p MKV and a 3.39 GB 1080p MP4.

The chain, and it needs NO account up to the last step:

    1. slug   GET https://www.showbox.media/movie/m-<slug>       -> page carries /detail/<id>
       search GET https://www.showbox.media/search?keyword=...   -> slugs
    2. share  GET https://www.showbox.media/index/share_link?id=<id>&type=1   (1 film, 2 series)
              -> {"code":1,"data":{"link":"https://www.febbox.com/share/<key>"}}
    3. list   GET https://www.febbox.com/file/file_share_list?share_key=<key>&pwd=
              -> {"code":1,"data":{"file_list":[{fid,file_name,file_size},...]}}      ANONYMOUS
       info   GET https://www.febbox.com/file/file_info?fid=<fid>&share_key=<key>     ANONYMOUS
    4. play   GET https://www.febbox.com/file/file_download?fid=<fid>&share_key=<key>
              -> {"code":0,"msg":"Please log in first"}                               NEEDS AUTH

Correction to the earlier audit. `08-screenscape-and-recovered-gaps.md` and
`09-resolver-independence.md` both recorded FebBox as refusing the share list anonymously,
with `{"code":-1,"msg":"The link does not exist"}`. That was not a gate. It was a **dead
share key**: the id used, 13970, was not this film's ShowBox id. With the correct id read
off the movie page, /detail/4061, the list comes back `{"code":1,"msg":"success"}` with
both files. So steps 1 to 3 were never blocked and the family was never as far out of
reach as we recorded.

What is genuinely gated is only step 4, and only by a login. A single free FebBox account
supplies the `ui` cookie the doc mentions and finishes the chain.

Reachability: every call above answers 200 from a Cloudflare Worker as well as from an
ordinary host, so unlike vidnest, vidfast, hanerix and MovieBox this family needs NO
separate egress. See EGRESS-2026-08-24.md.
"""
import re, json, requests

UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/126.0 Safari/537.36")

def _s(cookies=None):
    s = requests.Session()
    s.headers.update({"user-agent": UA, "referer": "https://www.febbox.com/"})
    if cookies:
        s.cookies.update(cookies)
    return s

def find_id(slug_or_keyword, s=None, timeout=25):
    """ShowBox detail id from a slug, or from a search phrase."""
    s = s or _s()
    if slug_or_keyword.startswith("m-") or slug_or_keyword.startswith("t-"):
        html = s.get(f"https://www.showbox.media/movie/{slug_or_keyword}", timeout=timeout).text
    else:
        r = s.get("https://www.showbox.media/search", params={"keyword": slug_or_keyword}, timeout=timeout)
        slugs = re.findall(r"/movie/(m-[a-z0-9-]+)", r.text)
        if not slugs:
            return None
        html = s.get(f"https://www.showbox.media/movie/{slugs[0]}", timeout=timeout).text
    ids = re.findall(r"/detail/(\d+)", html)
    return ids[0] if ids else None

def files(showbox_id, kind=1, s=None, timeout=25):
    """Every file behind a title. Anonymous."""
    s = s or _s()
    r = s.get("https://www.showbox.media/index/share_link",
              params={"id": showbox_id, "type": kind}, timeout=timeout).json()
    link = (r.get("data") or {}).get("link") or ""
    if not link:
        return {"found": False, "reason": "no share link"}
    key = link.rstrip("/").split("/")[-1]
    j = s.get("https://www.febbox.com/file/file_share_list",
              params={"share_key": key, "pwd": ""}, timeout=timeout).json()
    if j.get("code") != 1:
        return {"found": False, "reason": j.get("msg"), "share_key": key}
    return {"found": True, "share_key": key,
            "files": [{"fid": f.get("fid"), "name": f.get("file_name"),
                       "size": f.get("file_size")} for f in (j.get("data") or {}).get("file_list", [])]}

def play(fid, share_key, ui_cookie, timeout=25):
    """The only step that needs an account. `ui_cookie` is the FebBox `ui` cookie value."""
    s = _s({"ui": ui_cookie})
    return s.get("https://www.febbox.com/file/file_download",
                 params={"fid": fid, "share_key": share_key}, timeout=timeout).json()

if __name__ == "__main__":
    import sys
    q = sys.argv[1] if len(sys.argv) > 1 else "fight club"
    sid = find_id(q)
    print("showbox id:", sid)
    print(json.dumps(files(sid), indent=1) if sid else "not found")
