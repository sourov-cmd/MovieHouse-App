import subprocess, time, re
BASE=open("/tmp/base.txt").read().strip()
SC=open("/tmp/sc.txt").read().strip()
import os
PROXY=os.environ.get("BD_PROXY","")  # set via env, e.g. socks5h://USER:PASS@gate.decodo.com:PORT (creds in RESOURCES-SECRETS.md, local only)
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/126.0 Safari/537.36"
sign_t=int(re.search(r"t=(\d+)",SC).group(1)); now=int(time.time())
print("SIGN_AGE_MIN:", round((now-sign_t)/60,1))
r=subprocess.run(["curl","-s","-o","/tmp/re.bin","-w","%{http_code}|%{size_download}|%{content_type}","--max-time","40",
  "-x",PROXY,"-A",UA,"-H","Referer: https://movie-box.co/","-H","X-MB-Token: "+SC,BASE+"init-stream0.m4s"],
  capture_output=True,text=True,timeout=50)
print("REFETCH_OLD_SIGN:", r.stdout)
# check if binary m4s (starts with size+ftyp/styp) vs html error
b=open("/tmp/re.bin","rb").read(16)
print("FIRST_BYTES:", b.hex(), "| is_html:", b[:6]==b"<html>" or b[:9]==b"<!DOCTYPE")
