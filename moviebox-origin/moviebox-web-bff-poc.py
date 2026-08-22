import time,hashlib,json,urllib.request,urllib.error
BASE="https://h5-api.aoneroom.com/wefeed-h5api-bff"
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"
ORIGIN="https://movieboxhd.net"
def client_token():
    ts=str(int(time.time())); return ts+","+hashlib.md5(ts[::-1].encode()).hexdigest()
def raw(method,path,body=None,bearer=None):
    h={"User-Agent":UA,"Origin":ORIGIN,"Referer":ORIGIN+"/","Accept":"application/json"}
    if bearer: h["Authorization"]="Bearer "+bearer
    else: h["X-Client-Token"]=client_token()
    data=None
    if body is not None: data=json.dumps(body).encode(); h["Content-Type"]="application/json"
    req=urllib.request.Request(BASE+path,data=data,headers=h,method=method)
    try:
        with urllib.request.urlopen(req,timeout=25) as r:
            return r.status,r.read().decode(),dict(r.headers)
    except urllib.error.HTTPError as e:
        return e.code,e.read().decode(),dict(e.headers)
    except Exception as e:
        return -1,str(e),{}

# 1) mint a visitor JWT
st,body,hdrs=raw("GET","/country-code")
xuser=hdrs.get("x-user") or hdrs.get("X-User")
tok=json.loads(xuser)["token"]
print("JWT minted:",st,"token[:24]=",tok[:24])

# 2) search
st,body,_=raw("POST","/subject/search",{"keyword":"Fight Club","page":1,"perPage":8},bearer=tok)
print("search:",st)
j=json.loads(body); 
def walk(o,hits):
    if isinstance(o,dict):
        if "subjectId" in o and ("title" in o or "subjectType" in o): hits.append(o)
        for v in o.values(): walk(v,hits)
    elif isinstance(o,list):
        for v in o: walk(v,hits)
hits=[]; walk(j,hits)
print("results:",len(hits))
for x in hits[:6]: print("  ",x.get("subjectId"),x.get("subjectType"),str(x.get("title"))[:30])
open("/tmp/search.json","w").write(body)

# 3) find the play endpoint for Fight Club movie
SID="7148079028095045304"
for path,method,body in [
  ("/subject/play-info?subjectId=%s&se=0&ep=0"%SID,"GET",None),
  ("/subject/play?subjectId=%s&se=0&ep=0"%SID,"GET",None),
  ("/subject/detail?subjectId=%s"%SID,"GET",None),
  ("/subject/resource?subjectId=%s&se=0&ep=0"%SID,"GET",None),
  ("/subject-api/play-info?subjectId=%s&se=0&ep=0"%SID,"GET",None),
  ("/subject/get?subjectId=%s"%SID,"GET",None),
]:
    st,body_,_=raw(method,path,body,bearer=tok)
    hasurl=any(k in body_ for k in [".mp4",".m3u8",".mpd","hakunay","cdn","downloadUrl","playUrl","\"url\""])
    print(f"{method} {path[:46]:46} -> {st} streamish={hasurl} {body_[:90]}")

print("\n=== /subject/play variants ===")
SID="7148079028095045304"
for path in [f"/subject/play?subjectId={SID}",
             f"/subject/play?subjectId={SID}&se=0&ep=0",
             f"/subject/play?subjectId={SID}&se=1&ep=1"]:
    st,body_,_=raw("GET",path,bearer=tok)
    print(f"GET {path[:52]:52} -> {st}")
    print("   ",body_[:400])
# POST form
st,body_,_=raw("POST","/subject/play",{"subjectId":SID,"se":0,"ep":0},bearer=tok)
print("POST /subject/play ->",st,body_[:300])
