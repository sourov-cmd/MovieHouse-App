import hashlib, time, subprocess, json
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"
def xtok():
    ts=int(time.time()); return f"{ts},{hashlib.md5(str(ts)[::-1].encode()).hexdigest()}"
def mint():
    tok=xtok()
    subprocess.run(["curl","-s","-D","/tmp/mh.txt","-o","/dev/null","--max-time","30","-A",UA,
      "-H","Referer: https://movie-box.co/","-H","X-Client-Token: "+tok,
      "https://movie-box.co/wefeed-h5api-bff/country-code?host=movie-box.co"],capture_output=True,text=True)
    import re; m=re.search(r'token=([A-Za-z0-9_.\-]+)', open("/tmp/mh.txt").read())
    return (m.group(1) if m else None), tok
def get(url, jwt, tok):
    r=subprocess.run(["curl","-s","--max-time","30","-A",UA,"-H","Referer: https://movie-box.co/",
      "-H","Authorization: Bearer "+jwt,"-H","X-Client-Token: "+tok,"-H","x-request-lang: en", url],
      capture_output=True,text=True); return r.stdout

jwt,tok=mint()
print("JWT:", bool(jwt))
# Trending = live/dynamic feed (proves new content auto-flows in)
for name,url in [
    ("TRENDING","https://movie-box.co/wefeed-h5api-bff/subject/trending?page=1&perPage=8&host=movie-box.co"),
    ("HOME","https://movie-box.co/wefeed-h5api-bff/home?host=movie-box.co"),
]:
    out=get(url, jwt, tok)
    try:
        d=json.loads(out); data=d.get("data",{}) or {}
        # trending: items; home: nested
        items = data.get("items") or []
        if not items and isinstance(data, dict):
            # dig for any list of subjects
            for k,v in data.items():
                if isinstance(v,list) and v and isinstance(v[0],dict) and v[0].get("subjectId"):
                    items=v; break
        print(f"\n{name}: code={d.get('code')} count={len(items)}")
        for it in items[:6]:
            print(f"   id={it.get('subjectId')} type={it.get('subjectType')} title={it.get('title')} year={str(it.get('releaseDate',''))[:10]}")
    except Exception as e:
        print(f"\n{name}: ERR {e} raw={out[:200]}")
