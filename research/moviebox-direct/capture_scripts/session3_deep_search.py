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
def search(term, jwt, tok):
    body=json.dumps({"keyword":term,"page":1,"perPage":3,"subjectType":0})
    r=subprocess.run(["curl","-s","--max-time","30","-A",UA,"-H","Referer: https://movie-box.co/",
      "-H","Content-Type: application/json","-H","Authorization: Bearer "+jwt,
      "-H","X-Client-Token: "+tok,"-H","x-request-lang: en","-X","POST","--data",body,
      "https://movie-box.co/wefeed-h5api-bff/subject/search"],capture_output=True,text=True)
    return r.stdout

# HARD / EDGE-CASE variety: anime, k-drama, very old classic, documentary, kids/animation,
# Indian/regional, horror, bollywood, non-latin title
TERMS=["Attack on Titan","Naruto","The Godfather","Casablanca","Planet Earth",
       "Frozen","3 Idiots","RRR","The Conjuring","Money Heist","Demon Slayer",
       "Your Name","Parasite","Avatar","Game of Thrones"]
jwt,tok=mint()
print("JWT:",bool(jwt))
found=[]
for t in TERMS:
    out=search(t,jwt,tok)
    try:
        d=json.loads(out); items=(d.get("data",{}) or {}).get("items") or []
        if items:
            it=items[0]
            print(f"OK  {t:20s} -> id={it.get('subjectId')} type={it.get('subjectType')} dp={it.get('detailPath')} title='{it.get('title')}' yr={str(it.get('releaseDate',''))[:4]}")
            found.append((it.get('subjectId'), it.get('detailPath'), it.get('subjectType'), t))
        else:
            print(f"MISS {t:20s} -> code={d.get('code')} no items")
    except Exception as e:
        print(f"ERR {t}: {e}")
    time.sleep(0.5)
json.dump(found, open("/tmp/found.json","w"))
print(f"\nFOUND {len(found)}/{len(TERMS)} titles")
