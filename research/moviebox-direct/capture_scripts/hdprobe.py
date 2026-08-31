import subprocess, re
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
# 1080p = REP 0
print("init0:", dl("init-stream0.m4s","/tmp/i0.m4s"))
print("chunk0:", dl("chunk-stream0-00001.m4s","/tmp/c0.m4s"))
# concat init + first chunk
with open("/tmp/hd1080.mp4","wb") as f:
    f.write(open("/tmp/i0.m4s","rb").read()); f.write(open("/tmp/c0.m4s","rb").read())
print("SIZE", subprocess.run(["stat","-c","%s","/tmp/hd1080.mp4"],capture_output=True,text=True).stdout.strip())
