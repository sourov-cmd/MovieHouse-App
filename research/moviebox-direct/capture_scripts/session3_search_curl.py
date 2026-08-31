import hashlib, time, subprocess, json

UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"

def xtok():
    ts=int(time.time()); return f"{ts},{hashlib.md5(str(ts)[::-1].encode()).hexdigest()}"

def mint():
    tok=xtok()
    r=subprocess.run(["curl","-s","-D","/tmp/mh.txt","-o","/dev/null","--max-time","30","-A",UA,
      "-H","Referer: https://movie-box.co/","-H","Origin: https://movie-box.co",
      "-H","X-Client-Token: "+tok,"-H","x-request-lang: en",
      "https://movie-box.co/wefeed-h5api-bff/country-code?host=movie-box.co"],capture_output=True,text=True)
    hdr=open("/tmp/mh.txt").read()
    import re
    m=re.search(r'token=([A-Za-z0-9_.\-]+)', hdr)
    return (m.group(1) if m else None), tok

def search(term, jwt, tok):
    body=json.dumps({"keyword":term,"page":1,"perPage":5,"subjectType":0})
    r=subprocess.run(["curl","-s","--max-time","30","-A",UA,
      "-H","Referer: https://movie-box.co/","-H","Origin: https://movie-box.co",
      "-H","Content-Type: application/json","-H","Authorization: Bearer "+jwt,
      "-H","X-Client-Token: "+tok,"-H","x-request-lang: en",
      "-X","POST","--data",body,
      "https://movie-box.co/wefeed-h5api-bff/subject/search"],capture_output=True,text=True)
    return r.stdout

jwt,tok=mint()
print("JWT minted:", bool(jwt), "len", len(jwt) if jwt else 0)
for term in ["Fight Club","Oppenheimer","Breaking Bad","Squid Game","Wednesday","Interstellar"]:
    out=search(term, jwt, tok)
    try:
        d=json.loads(out)
        items=(d.get("data",{}) or {}).get("items") or (d.get("data",{}) or {}).get("results") or []
        if not items:
            # print raw keys to understand structure
            print(f"\n{term}: code={d.get('code')} data-keys={list((d.get('data',{}) or {}).keys())} raw={out[:150]}")
            continue
        print(f"\n{term}: {len(items)} results")
        for it in items[:2]:
            print(f"   id={it.get('subjectId')} type={it.get('subjectType')} dp={it.get('detailPath')} title={it.get('title')} year={it.get('releaseDate','')[:4]}")
    except Exception as e:
        print(f"\n{term}: PARSE-ERR {e} raw={out[:150]}")
