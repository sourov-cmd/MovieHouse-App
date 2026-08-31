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
def search(term, jwt, tok, perPage=5):
    body=json.dumps({"keyword":term,"page":1,"perPage":perPage,"subjectType":0})
    r=subprocess.run(["curl","-s","--max-time","30","-A",UA,"-H","Referer: https://movie-box.co/",
      "-H","Content-Type: application/json","-H","Authorization: Bearer "+jwt,
      "-H","X-Client-Token: "+tok,"-H","x-request-lang: en","-X","POST","--data",body,
      "https://movie-box.co/wefeed-h5api-bff/subject/search"],capture_output=True,text=True)
    return r.stdout
def suggest(term, jwt, tok):
    import urllib.parse
    u="https://movie-box.co/wefeed-h5api-bff/subject/search-suggest?keyword="+urllib.parse.quote(term)+"&host=movie-box.co"
    r=subprocess.run(["curl","-s","--max-time","30","-A",UA,"-H","Referer: https://movie-box.co/",
      "-H","Authorization: Bearer "+jwt,"-H","X-Client-Token: "+tok,"-H","x-request-lang: en",u],
      capture_output=True,text=True)
    return r.stdout

jwt,tok=mint()
# retry with variations
VARS=["Game of Thrones","game of thrones","GOT","Casablanca","casablanca 1942",
      "The Conjuring","Conjuring","conjuring 2013"]
for t in VARS:
    out=search(t,jwt,tok)
    try:
        d=json.loads(out); items=(d.get("data",{}) or {}).get("items") or []
        titles=[f"{i.get('title')}({str(i.get('releaseDate',''))[:4]})" for i in items[:4]]
        print(f"SEARCH '{t}': {len(items)} -> {titles}")
    except Exception as e: print(f"'{t}' err {e}")
    time.sleep(0.4)
print("\n--- suggest endpoint ---")
for t in ["Game of Thrones","Casablanca","Conjuring"]:
    out=suggest(t,jwt,tok)
    print(f"SUGGEST '{t}': {out[:250]}")
    time.sleep(0.4)
