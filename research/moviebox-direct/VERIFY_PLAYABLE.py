#!/usr/bin/env python3
"""
============================================================================
  MovieBox — BYTE-LEVEL PLAYABILITY PROOF (session-4)
============================================================================
Captures a FRESH stream URL via browser flow, then immediately pulls the
first ~2 MB THROUGH the BD residential proxy (curl socks5h) into a temp file,
and runs ffprobe on that local file. This proves:
  (a) the CDN 403 is purely a datacenter-IP block (residential IP => 200/206)
  (b) the bytes are a real, decodable A/V container (not an error page)
Only ~2 MB per title => safe for the 100 MB residential-proxy cap.
============================================================================
"""
import asyncio, hashlib, time, subprocess, json, base64, re, os

UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"
PROXY_BASE="https://movie-box.co/wefeed-h5api-bff"
# BD residential proxy — read from env (NEVER hardcode in repo). See RESOURCES-SECRETS.md.
#   export BD_PROXY='socks5h://user-...:...@gate.decodo.com:10000'
BD_PROXY=os.environ.get("BD_PROXY","")

# Pick a spread of durations to prove robustness (short series ep + long film)
TITLES=["Money Heist","Attack on Titan","RRR"]  # ~49m, ~1h, ~3h5m

def line(t): print("\n"+"="*72+"\n"+t+"\n"+"="*72)
def xtok():
    ts=int(time.time()); return f"{ts},{hashlib.md5(str(ts)[::-1].encode()).hexdigest()}"

def mint_jwt():
    tok=xtok()
    subprocess.run(["curl","-s","-D","/tmp/vp_h.txt","-o","/dev/null","--max-time","30","-A",UA,
      "-H","Referer: https://movie-box.co/","-H","X-Client-Token: "+tok,
      f"{PROXY_BASE}/country-code?host=movie-box.co"],capture_output=True,text=True)
    try: h=open("/tmp/vp_h.txt").read()
    except: h=""
    m=re.search(r'token=([A-Za-z0-9_.\-]+)', h)
    return (m.group(1) if m else None), tok

def search(term, jwt, tok):
    body=json.dumps({"keyword":term,"page":1,"perPage":2,"subjectType":0})
    r=subprocess.run(["curl","-s","--max-time","30","-A",UA,"-H","Referer: https://movie-box.co/",
      "-H","Content-Type: application/json","-H","Authorization: Bearer "+jwt,
      "-H","X-Client-Token: "+tok,"-H","x-request-lang: en","-X","POST","--data",body,
      f"{PROXY_BASE}/subject/search"],capture_output=True,text=True)
    try: return (json.loads(r.stdout).get("data",{}) or {}).get("items") or []
    except: return []

async def browser_play(pg, path, sid, retries=3):
    for _ in range(retries):
        caps=[]
        async def on_resp(r):
            if "subject/play" in r.url:
                try: caps.append(await r.text())
                except: pass
        pg.on("response", on_resp)
        try:
            await pg.goto(f"https://movie-box.co/detail/{path}?id={sid}", wait_until="load", timeout=45000)
        except Exception:
            pg.remove_listener("response", on_resp); await asyncio.sleep(4); continue
        await pg.wait_for_timeout(3500)
        try: await pg.click(".pc-watch-btn", timeout=6000)
        except: pass
        await pg.wait_for_timeout(7000)
        pg.remove_listener("response", on_resp)
        for txt in caps:
            try:
                d=json.loads(txt).get("data",{}) or {}
                if d.get("hasResource"): return d
            except: pass
        await asyncio.sleep(4)
    return None

def pull_and_probe(label, url, dur):
    out=f"/tmp/probe_{label.replace(' ','_')}.mp4"
    # ~2MB via residential proxy, range request
    r=subprocess.run(["curl","-s","-x",BD_PROXY,"-A",UA,"-H","Referer: https://movie-box.co/",
        "-r","0-2200000","--max-time","70","-o",out,"-w","%{http_code} %{size_download}",url],
        capture_output=True,text=True)
    code_size=r.stdout.strip()
    sz=os.path.getsize(out) if os.path.exists(out) else 0
    print(f"     curl(residential) http={code_size}  saved={sz} bytes")
    if sz<1000:
        print("     => too small, likely blocked/expired"); return False
    # ffprobe the LOCAL file
    p=subprocess.run(["ffprobe","-v","error","-show_entries",
        "stream=codec_name,codec_type,width,height,sample_rate,channels:format=format_name",
        "-of","json",out],capture_output=True,text=True,timeout=40)
    try: info=json.loads(p.stdout)
    except: info={}
    fmt=info.get("format",{})
    print(f"     ffprobe format={fmt.get('format_name')}  (browser duration={dur}s = {dur//3600}h{(dur%3600)//60}m)")
    got=False
    for st in info.get("streams",[]):
        if st.get("codec_type")=="video":
            print(f"     VIDEO codec={st.get('codec_name')} {st.get('width')}x{st.get('height')}"); got=True
        elif st.get("codec_type")=="audio":
            print(f"     AUDIO codec={st.get('codec_name')} {st.get('sample_rate')}Hz ch={st.get('channels')}"); got=True
    # also dump first bytes to confirm ftyp/mp4 signature
    with open(out,"rb") as f: head=f.read(16)
    print(f"     magic bytes: {head[4:12]!r}  (expect b'ftyp....')")
    os.remove(out)
    return got

async def main():
    from playwright.async_api import async_playwright
    line("Residential proxy sanity (should be a BD GrameenPhone IP)")
    r=subprocess.run(["curl","-s","--max-time","25","-x",BD_PROXY,"https://ipinfo.io/json"],capture_output=True,text=True)
    try:
        d=json.loads(r.stdout); print(f"  exit IP = {d.get('ip')} {d.get('city')} {d.get('country')} {d.get('org')}")
    except: print("  proxy check failed:", r.stdout[:120])

    jwt,tok=mint_jwt()
    print(f"\nJWT minted len={len(jwt) if jwt else 0}")
    found=[]
    for t in TITLES:
        items=search(t,jwt,tok)
        if items:
            it=items[0]; found.append((it.get('subjectId'),it.get('detailPath'),it.get('subjectType'),t))
            print(f"  search '{t}' -> id={it.get('subjectId')} type={it.get('subjectType')}")
    line("Fresh browser play + residential-proxy byte pull + ffprobe")
    good=0
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        ctx=await b.new_context(user_agent=UA)
        for sid,path,stype,label in found:
            pg=await ctx.new_page()
            d=await browser_play(pg,path,sid,retries=3)
            await pg.close()
            if not d:
                print(f"\n  ── {label}: empty (rate-limit this run) ──"); await asyncio.sleep(3); continue
            streams=d.get("streams",[])
            url=None; dur=0
            for s in streams:
                if s.get("url") and not s.get("vipLocked"):
                    url=s.get("url"); dur=s.get("duration") or 0; break
            if not url:
                print(f"\n  ── {label}: no free url ──"); continue
            print(f"\n  ── {label} — fresh sign captured ──")
            if pull_and_probe(label,url,dur): good+=1
            await asyncio.sleep(3)
        await b.close()
    line(f"PLAYABLE PROOF: {good}/{len(found)} titles decoded real A/V from bytes pulled through BD residential IP")

if __name__=="__main__":
    asyncio.run(main())
