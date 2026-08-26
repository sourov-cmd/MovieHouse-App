"""
Shared plumbing for the resolver reference tools in this directory.

Every tool here talks to a hostile HTTP endpoint, pretends to be a browser, and then digs
a playable manifest out of a JSON blob of an unknown shape. Those three jobs were written
out again in each tool; they live here now, once, so a fix to one is a fix to all.

The tools are standalone scripts (`python tools/<name>.py ...`), so this is imported as a
plain top-level module: the script's own directory is what Python puts on the path.
"""
import json
import urllib.parse
import urllib.request

# The two user agents the stack presents. Mobile is what the app itself sends and what the
# Bangla OTT APIs expect; desktop is what the embed/scrape families were captured with.
MOBILE_UA = ("Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 "
             "(KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36")
DESKTOP_UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
              "(KHTML, like Gecko) Chrome/126.0 Safari/537.36")

# Keys that carry a manifest when the response is a known shape. `None` means "any key".
MANIFEST_KEYS = ("manifestUrl", "hlsUrl", "videoUrl", "contentUrl", "url")


def get_json(url, headers=None, timeout=25):
    """GET a JSON document with urllib. Raises on any non-2xx, like the tools expect."""
    req = urllib.request.Request(url, headers=dict(headers or {}))
    return json.load(urllib.request.urlopen(req, timeout=timeout))


def query(params):
    """Query string from a mapping, dropping the keys whose value is None."""
    return urllib.parse.urlencode({k: v for k, v in params.items() if v is not None})


def requests_session(headers=None, cookies=None):
    """A `requests` session that already looks like a desktop browser."""
    import requests
    s = requests.Session()
    s.headers.update({"user-agent": DESKTOP_UA})
    if headers:
        s.headers.update(headers)
    if cookies:
        s.cookies.update(cookies)
    return s


def stream_kind(url):
    """What a manifest URL contains, from the only reliable signal it carries."""
    return "dash" if ".mpd" in url else "hls"


def collect_streams(obj, keys=MANIFEST_KEYS, skip_drm=False):
    """
    Every non-DRM manifest anywhere inside a decoded JSON response, in order, deduped.

    `keys` limits which field names count as a manifest; pass None to accept any field.
    `skip_drm` drops a manifest whose own object also carries a `drm` entry, which is how
    Bioscope marks the Widevine/FairPlay variants it will not serve free.
    """
    found = []

    def walk(node):
        if isinstance(node, dict):
            for k, v in node.items():
                if (isinstance(v, str) and (".m3u8" in v or ".mpd" in v)
                        and (keys is None or k in keys)):
                    if not (skip_drm and node.get("drm")):
                        found.append(v)
                else:
                    walk(v)
        elif isinstance(node, list):
            for x in node:
                walk(x)

    walk(obj)
    return [{"url": u, "type": stream_kind(u)} for u in dict.fromkeys(found)]
