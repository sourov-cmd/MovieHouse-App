import hashlib, time, subprocess
def xtok():
    ts=int(time.time()); r=str(ts)[::-1]
    return f"{ts},{hashlib.md5(r.encode()).hexdigest()}"
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0 Safari/537.36"
XCI="x-client-info: " + chr(123) + chr(34) + "timezone" + chr(34) + ":" + chr(34) + "America/Los_Angeles" + chr(34) + chr(125)
tok=xtok()
url="https://h5-api.aoneroom.com/wefeed-h5api-bff/country-code?host=movie-box.co"
subprocess.run(["curl","-s","-D","/tmp/mh.txt","-o","/tmp/mb.txt","--max-time","30",
  "-A",UA,"-H","Referer: https://movie-box.co/","-H","Origin: https://movie-box.co",
  "-H","X-Client-Token: "+tok,"-H","x-request-lang: en","-H","x-vip-restrict: 1",
  "-H",XCI,url],capture_output=True,text=True,timeout=40)
hdr=open("/tmp/mh.txt").read()
print("TOK:",tok)
jwt=""
for line in hdr.splitlines():
    l=line.lower()
    if l.startswith("http/"): print("STATUS>",line.strip())
    if l.startswith("x-user"):
        jwt=line.split(":",1)[1].strip()
        print("X-USER(JWT) len:", len(jwt), "head:", jwt[:40])
print("BODY:", open("/tmp/mb.txt").read()[:100].replace(chr(10)," "))
if jwt: open("/tmp/jwt.txt","w").write(jwt)
