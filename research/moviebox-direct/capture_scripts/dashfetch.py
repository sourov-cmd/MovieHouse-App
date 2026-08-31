import subprocess, json, re
# read captured play json
raw=open("/tmp/hdout.txt").read()
m=re.search(r"PLAYJSON=(.*)", raw)
d=json.loads(m.group(1))
dash=d["dash"][0]
URL=dash["url"]
SC=dash["signCookie"]           # Edge-Cache-Cookie=urlprefix=...:sign=...:t=...
HK=dash["signHeaderKey"]        # X-MB-Token
# signCookie value AFTER the "Edge-Cache-Cookie=" prefix
sc_val = SC.split("=",1)[1] if SC.startswith("Edge-Cache-Cookie=") else SC
import os
PROXY=os.environ.get("BD_PROXY","")  # set via env, e.g. socks5h://USER:PASS@gate.decodo.com:PORT (creds in RESOURCES-SECRETS.md, local only)
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"
def curl(extra, label):
    cmd=["curl","-s","-o","/tmp/mpd.txt","-w","%{http_code}|%{size_download}","--max-time","40",
         "-x",PROXY,"-A",UA,
         "-H","Referer: https://movie-box.co/",
         "-H","Origin: https://movie-box.co"]+extra+[URL]
    try:
        r=subprocess.run(cmd,capture_output=True,text=True,timeout=50)
        body=open("/tmp/mpd.txt").read()[:120].replace(chr(10)," ")
        print(f"[{label}] {r.stdout} :: {body}")
    except Exception as e:
        print(f"[{label}] ERR {e}")
print("URL=",URL)
print("signHeaderKey=",HK)
# Form A: X-MB-Token header = full signCookie string
curl(["-H",f"{HK}: {SC}"],"A_xmbtoken_full")
# Form B: X-MB-Token header = value after Edge-Cache-Cookie=
curl(["-H",f"{HK}: {sc_val}"],"B_xmbtoken_val")
# Form C: Cookie header = full signCookie
curl(["-H",f"Cookie: {SC}"],"C_cookie_full")
# Form D: both cookie + X-MB-Token
curl(["-H",f"Cookie: {SC}","-H",f"{HK}: {sc_val}"],"D_both")
# Form E: no auth at all
curl([],"E_noauth")
