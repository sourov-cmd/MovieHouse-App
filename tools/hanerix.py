"""
hanerix.com / StreamHG embed resolver. Proven 2026-08-24.

This one embed family is worth two of PvrPlay's resolvers at once: it is what
`/api/redflix-extract` returns, and it is also cinemaos q4 Multimovies' "Nebula" server.
The chain in MovieHouse/docs/02-stream-sources.md is reproduced here exactly, from a plain
GET with no browser, no key and no cookie.

    GET https://hanerix.com/e/<embed_id>        -> HTML
    the page carries eval(function(p,a,c,k,e,d){...}) , the Dean Edwards packer
    unpacking it yields:
      links.hls4  /stream/<token>/kjhhiuahiuhgihdf/<expiry>/<file_id>/master.m3u8
      links.hls2  https://<host>.premilkyway.com/hls2/.../master.m3u8?t=..&s=..&e=..
      tracks[]    English .vtt captions and a thumbnails sprite

CAUTION: the resolved playlists answer 200 to an ordinary host and 403 to a Cloudflare
Worker. See EGRESS-2026-08-24.md. Run this from an egress that is not a Worker.
"""
import re, json, requests

UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/126.0 Safari/537.36")

def unpack(payload: str) -> str:
    """
    Dean Edwards p,a,c,k,e,d unpacker, the pure-python equivalent of eval().

    Match the ARGUMENTS directly, never the whole eval(...) call. A non-greedy match up to
    the first "))" stops inside the unpacker's own body, at `p.replace(new RegExp(...))`,
    and then there are no arguments left to read.
    """
    m = re.search(r"\}\(\s*'(.*)'\s*,\s*(\d+)\s*,\s*(\d+)\s*,\s*'(.*?)'\.split\('\|'\)", payload, re.S)
    if not m:
        return ""
    p, a, c, k = m.group(1), int(m.group(2)), int(m.group(3)), m.group(4).split("|")
    p = p.encode().decode("unicode_escape")
    def base(n):
        d = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"
        s = ""
        while n:
            s = d[n % a] + s
            n //= a
        return s or "0"
    for i in range(c - 1, -1, -1):
        if i < len(k) and k[i]:
            p = re.sub(r"\b" + re.escape(base(i)) + r"\b", k[i].replace("\\", "\\\\"), p)
    return p

def resolve(embed_url: str, timeout: int = 25) -> dict:
    html = requests.get(embed_url, headers={"user-agent": UA}, timeout=timeout).text
    body = unpack(html)
    if not body:
        return {"found": False}
    links = {}
    lm = re.search(r'var links\s*=\s*(\{.*?\});', body, re.S)
    if lm:
        try:
            links = json.loads(lm.group(1).replace("\\/", "/"))
        except Exception:
            for k, v in re.findall(r'"(hls\d)"\s*:\s*"([^"]+)"', lm.group(1)):
                links[k] = v.replace("\\/", "/")
    base = re.match(r"(https?://[^/]+)", embed_url).group(1)
    out = []
    for key in ("hls4", "hls3", "hls2"):
        u = links.get(key)
        if not u:
            continue
        out.append({"quality": "Auto", "type": "hls",
                    "url": u if u.startswith("http") else base + u,
                    "headers": {"Referer": embed_url}})
    subs = [{"url": u.replace("\\/", "/"), "lang": lab}
            for u, lab in re.findall(r'file:"([^"]+\.vtt)",label:"([^"]+)"', body)]
    return {"found": bool(out), "sources": out, "subtitles": subs}

if __name__ == "__main__":
    import sys
    print(json.dumps(resolve(sys.argv[1]), indent=1)[:1200])
