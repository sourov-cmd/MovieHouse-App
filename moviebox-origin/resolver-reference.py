"""
resolveMovieBox — reference implementation, verified against the live API before
being written into worker.js.

Design rules taken from the user's own constraints:
  * nothing about language, season count or quality is hardcoded; every option
    comes from what MovieBox actually returns for that title
  * the viewer never sees "MovieBox" — the gateway already labels sources
    "Server N", and this follows that convention
  * MovieBox is added alongside PvrPlay/CinemaOS, never in place of them
"""
import hashlib, time, subprocess, re, json

UA = ("Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 "
      "(KHTML, like Gecko) Chrome/126.0 Safari/537.36")
P = "https://movie-box.co/wefeed-h5api-bff"

def _curl(args, timeout=30):
    try:
        r = subprocess.run(["curl","-s","--max-time",str(timeout),"-A",UA]+args,
                           capture_output=True, text=True)
        return r.stdout
    except Exception:
        return ""

def mint_jwt():
    ts = int(time.time())
    tok = f"{ts},{hashlib.md5(str(ts)[::-1].encode()).hexdigest()}"
    _curl(["-D","/tmp/mbh.txt","-o","/dev/null","-H","Referer: https://movie-box.co/",
           "-H","X-Client-Token: "+tok, f"{P}/country-code?host=movie-box.co"])
    m = re.search(r'token=([A-Za-z0-9_.\-]+)', open("/tmp/mbh.txt").read())
    return tok, (m.group(1) if m else None)

def search(jwt, tok, kw, per=20):
    body = json.dumps({"keyword":kw,"page":1,"perPage":per,"subjectType":0})
    out = _curl(["-H","Referer: https://movie-box.co/","-H","Content-Type: application/json",
                 "-H","Authorization: Bearer "+jwt,"-H","X-Client-Token: "+tok,
                 "-H","x-request-lang: en","-X","POST","--data",body, f"{P}/subject/search"])
    try:
        return (json.loads(out).get("data") or {}).get("items") or []
    except Exception:
        return []

def play(jwt, sid, dp, se, ep):
    qs = (f"subjectId={sid}&se={se}&ep={ep}&detailPath={dp}&streamSignType=1"
          "&supportCodecs%5Bh264%5D=1&supportCodecs%5Bh265%5D=1")
    ref = (f"https://movie-box.co/movies/{dp}?id={sid}"
           "&type=/movie/detail&detailSe=&detailEp=&lang=en")
    out = _curl(["-H","accept: application/json","-H","Authorization: Bearer "+jwt,
                 "-H","referer: "+ref,"-H","x-request-lang: en","-H","x-vip-restrict: 1",
                 f"{P}/subject/play?{qs}"])
    try:
        return json.loads(out).get("data") or {}, ref
    except Exception:
        return {}, ref

_norm = lambda s: re.sub(r'[^a-z0-9]', '', (s or "").lower())

def _clean_title(t):
    t = re.sub(r'\s*S\d+(\s*-\s*S?\d+)?\s*$', '', t or "")
    return re.sub(r'\s*\[[^\]]+\]', '', t).strip()

def _lang_tag(t):
    m = re.search(r'\[([^\]]+)\]', t or "")
    return m.group(1).strip() if m else None

def group_variants(items, want_title, want_year=None, want_type=None):
    """
    One MovieBox subjectId == one language edition. Seasons arrive as separate
    search rows sharing that subjectId, each carrying its own `season` field —
    so seasons are collected, never parsed out of the title.
    """
    wn = _norm(want_title)
    groups = {}
    for it in items:
        st = it.get("subjectType")
        if st not in (1, 2):                      # 6 == OST/music, never playable video
            continue
        if want_type == "tv" and st != 2: continue
        if want_type == "movie" and st != 1: continue
        title = it.get("title") or ""
        cn = _norm(_clean_title(title))
        # guard against same-name-different-film (the Nigerian "LUCIFER" trap)
        if cn != wn:
            # "RRR 2" and "Squid Game: The Challenge" are different productions
            # that merely contain the query, so only accept a substring when
            # the extra text is a language/edition tag, not a new title.
            if not (wn in cn and len(cn) - len(wn) <= 2):
                continue
        sid = it.get("subjectId")
        g = groups.setdefault(sid, {
            "subjectId": sid, "detailPath": it.get("detailPath"),
            "title": _clean_title(title), "lang": _lang_tag(title),
            "subjectType": st, "country": it.get("countryName"),
            "year": str(it.get("releaseDate") or "")[:4],
            "subtitles": [s for s in (it.get("subtitles") or "").split(",") if s],
            "dubs": it.get("dubs") or [], "seasons": set(),
        })
        if it.get("season"): g["seasons"].add(it["season"])
    out = []
    for g in groups.values():
        g["seasons"] = sorted(g["seasons"])
        # Year is only a reliable discriminator for MOVIES. For a series MovieBox
        # reports the newest season's year (Squid Game S3 -> 2025) while TMDB
        # reports the first air year (2021), so gating a series on year threw
        # away every correct match. Verified 2026-09-03.
        if (want_year and g["subjectType"] == 1 and g["year"].isdigit()
                and abs(int(g["year"]) - int(want_year)) > 1):
            g["yearMismatch"] = True
        out.append(g)
    # exact-title, year-matching, most-seasons first
    out.sort(key=lambda g: (g.get("yearMismatch", False),
                            _norm(g["title"]) != wn,          # exact title first
                            -len(g["subtitles"]),             # richer edition first
                            -len(g["seasons"])))
    return out

def resolve(title, year=None, kind="movie", season=None, episode=None, max_variants=3):
    tok, jwt = mint_jwt()
    if not jwt:
        return {"ok": False, "error": "jwt", "sources": []}
    variants = group_variants(search(jwt, tok, title), title, year, kind)
    sources, tried = [], []
    for v in variants[:max_variants]:
        if v.get("yearMismatch"):
            continue
        if v["subjectType"] == 2:
            se = season or (v["seasons"][0] if v["seasons"] else 1)
            ep = episode or 1
            if v["seasons"] and se not in v["seasons"]:
                tried.append(f"{v['lang'] or 'Original'}: no S{se}")
                continue
        else:
            se = ep = 0
        data, referer = play(jwt, v["subjectId"], v["detailPath"], se, ep)
        if not data.get("hasResource"):
            tried.append(f"{v['lang'] or 'Original'}: empty")
            time.sleep(2); continue

        # What the viewer is choosing between is the AUDIO EDITION, so the tag
        # MovieBox puts in the title ("[English]", "[Hindi]") is the answer when
        # present. A country name is not a language and must never be shown, so
        # the untagged edition is simply the original one.
        lang = v["lang"] or "Original"
        for d in (data.get("dash") or []):
            if not d.get("url"): continue
            sources.append({
                "provider": "moviebox", "lang": lang, "type": "dash",
                "quality": (d.get("resolutions") or "").split(",")[0] + "p",
                "url": d["url"], "codec": d.get("codecName"),
                "headers": {"X-MB-Token": d.get("signCookie",""), "Referer": referer,
                            "User-Agent": UA},
                "subtitles": v["subtitles"], "seasons": v["seasons"],
                "size": d.get("size"), "duration": d.get("duration"),
            })
        for s in (data.get("streams") or []):
            if not s.get("url"): continue          # VIP-locked rows carry no url
            sources.append({
                "provider": "moviebox", "lang": lang, "type": "mp4",
                "quality": str(s.get("resolutions")) + "p", "url": s["url"],
                "codec": s.get("codecName"),
                "headers": {"Referer": referer, "User-Agent": UA},
                "subtitles": v["subtitles"], "seasons": v["seasons"],
                "size": s.get("size"),
            })
        time.sleep(2)
    return {"ok": bool(sources), "variants": variants, "tried": tried, "sources": sources}
