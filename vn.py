import base64,string,json,requests
STD=string.ascii_uppercase+string.ascii_lowercase+string.digits+"+/="
CUS="RB0fpH8ZEyVLkv7c2i6MAJ5u3IKFDxlS1NTsnGaqmXYdUrtzjwObCgQP94hoeW/.="
BACK={c:s for s,c in zip(STD,CUS)}
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"
PROVIDERS=["hollymoviehd","videasy","rogflix"]
def decode(cipher):
    s="".join(BACK.get(ch,"") for ch in cipher)
    return json.loads(base64.b64decode(s+"="*(-len(s)%4)))
def fetch(provider,typ,tmdb,se=None,ep=None,timeout=25):
    path=f"{provider}/movie/{tmdb}" if typ=="movie" else f"{provider}/tv/{tmdb}/{se}/{ep}"
    r=requests.get("https://new.vidnest.fun/"+path,headers={"user-agent":UA},timeout=timeout)
    if r.status_code!=200: return None
    j=r.json()
    return decode(j["data"]) if j.get("encrypted") or "data" in j else j
def streams(typ,tmdb,se=None,ep=None):
    out=[]
    for p in PROVIDERS:
        try: d=fetch(p,typ,tmdb,se,ep)
        except Exception: continue
        if not d: continue
        if isinstance(d.get("streams"),list):
            for s in d["streams"]: out.append({"provider":p,**s})
        elif d.get("url"):
            out.append({"provider":p,"url":d["url"],"headers":d.get("headers") or {},"type":"hls"})
    return out
