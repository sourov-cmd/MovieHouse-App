import subprocess, json, re
raw=open("/tmp/hdout.txt").read()
d=json.loads(re.search(r"PLAYJSON=(.*)", raw).group(1))
dash=d["dash"][0]
URL=dash["url"]; SC=dash["signCookie"]; HK=dash["signHeaderKey"]
import os
PROXY=os.environ.get("BD_PROXY","")  # set via env, e.g. socks5h://USER:PASS@gate.decodo.com:PORT (creds in RESOURCES-SECRETS.md, local only)
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0 Safari/537.36"
subprocess.run(["curl","-s","-o","/tmp/good.mpd","--max-time","40","-x",PROXY,"-A",UA,
  "-H","Referer: https://movie-box.co/","-H",f"{HK}: {SC}",URL],timeout=50)
mpd=open("/tmp/good.mpd").read()
open("/tmp/base.txt","w").write(URL.rsplit("/",1)[0]+"/")
open("/tmp/sc.txt","w").write(SC)
# extract representations
for rep in re.findall(r"<Representation[^>]*>", mpd):
    idm=re.search(r"id=\"([^\"]+)\"",rep); w=re.search(r"width=\"(\d+)\"",rep); h=re.search(r"height=\"(\d+)\"",rep); bw=re.search(r"bandwidth=\"(\d+)\"",rep); cod=re.search(r"codecs=\"([^\"]+)\"",rep)
    print("REP", idm.group(1) if idm else "?", (w.group(1)+"x"+h.group(1)) if (w and h) else "aud", "bw="+(bw.group(1) if bw else "?"), cod.group(1) if cod else "")
# find first BaseURL / SegmentTemplate init
bu=re.findall(r"<BaseURL>([^<]+)</BaseURL>", mpd)
print("BASEURLS", bu[:6])
st=re.findall(r"initialization=\"([^\"]+)\"", mpd)
print("INIT", st[:4])
md=re.findall(r"media=\"([^\"]+)\"", mpd)
print("MEDIA", md[:4])
