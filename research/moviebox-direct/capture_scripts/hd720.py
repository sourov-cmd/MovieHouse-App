import subprocess
BASE=open("/tmp/base.txt").read().strip()
SC=open("/tmp/sc.txt").read().strip()
import os
PROXY=os.environ.get("BD_PROXY","")  # set via env, e.g. socks5h://USER:PASS@gate.decodo.com:PORT (creds in RESOURCES-SECRETS.md, local only)
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0 Safari/537.36"
def dl(path,out):
    r=subprocess.run(["curl","-s","-o",out,"-w","%{http_code}|%{size_download}","--max-time","50",
      "-x",PROXY,"-A",UA,"-H","Referer: https://movie-box.co/","-H",f"X-MB-Token: {SC}",BASE+path],
      capture_output=True,text=True,timeout=60)
    return r.stdout
# 720p = REP 1
print("init1:", dl("init-stream1.m4s","/tmp/i1.m4s"))
print("chunk1:", dl("chunk-stream1-00001.m4s","/tmp/c1.m4s"))
open("/tmp/hd720.mp4","wb").write(open("/tmp/i1.m4s","rb").read()+open("/tmp/c1.m4s","rb").read())
# audio = REP 3
print("init3:", dl("init-stream3.m4s","/tmp/i3.m4s"))
print("chunk3:", dl("chunk-stream3-00001.m4s","/tmp/c3.m4s"))
open("/tmp/aud.mp4","wb").write(open("/tmp/i3.m4s","rb").read()+open("/tmp/c3.m4s","rb").read())
