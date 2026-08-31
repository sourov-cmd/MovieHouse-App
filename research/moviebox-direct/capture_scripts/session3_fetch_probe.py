import asyncio, json, subprocess, os
from playwright.async_api import async_playwright
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"
BD_PROXY="socks5h://user-spcd5dc9k4-session-1-asn-24389:n_Dqrtx01l7VwBnpQ3@gate.decodo.com:10000"

# Test 3 different titles/types to prove byte-level playability across variety
TITLES=[
    ("7451954164072336160","the-godfather-O7h3JYN1uS8",1,"The Godfather (1972 classic movie)"),
    ("1975770531236301600","attack-on-titan-c0p85b63Xl2",2,"Attack on Titan (anime series)"),
    ("2848239607093808728","rrr-0GHAuwZXoo3",1,"RRR (Indian/Telugu movie)"),
]

async def get_stream(pg, path, sid):
    caps=[]
    async def on_resp(r):
        if "subject/play" in r.url:
            try: caps.append(await r.text())
            except: pass
    pg.on("response", on_resp)
    try:
        await pg.goto(f"https://movie-box.co/detail/{path}?id={sid}", wait_until="load", timeout=45000)
    except: pass
    await pg.wait_for_timeout(3500)
    try: await pg.click(".pc-watch-btn", timeout=6000)
    except: pass
    await pg.wait_for_timeout(7000)
    pg.remove_listener("response", on_resp)
    for txt in caps:
        try:
            d=json.loads(txt).get("data",{}) or {}
            if d.get("hasResource"):
                return d
        except: pass
    return None

def probe_via_proxy(url, tag):
    # fetch first 3MB through BD residential proxy, then ffprobe
    fn=f"/tmp/probe_{tag}.mp4"
    r=subprocess.run(["curl","-s","-x",BD_PROXY,"--max-time","70","-o",fn,
        "-H","Referer: https://movie-box.co/","-H",f"User-Agent: {UA}",
        "-r","0-3145727", url],capture_output=True,text=True)
    if not os.path.exists(fn) or os.path.getsize(fn)<10000:
        return f"FETCH-FAIL size={os.path.getsize(fn) if os.path.exists(fn) else 0}"
    pr=subprocess.run(["ffprobe","-v","error","-show_entries",
        "format=duration,format_name:stream=codec_type,codec_name,width,height,channels,sample_rate",
        "-of","json",fn],capture_output=True,text=True)
    try:
        info=json.loads(pr.stdout)
        fmt=info.get("format",{}); streams=info.get("streams",[])
        vids=[s for s in streams if s.get("codec_type")=="video"]
        auds=[s for s in streams if s.get("codec_type")=="audio"]
        v=vids[0] if vids else {}; a=auds[0] if auds else {}
        return f"OK size={os.path.getsize(fn)} container={fmt.get('format_name','?')} dur={fmt.get('duration','?')} video={v.get('codec_name')} {v.get('width')}x{v.get('height')} audio={a.get('codec_name')} {a.get('sample_rate')}Hz {a.get('channels')}ch"
    except Exception as e:
        return f"PROBE-ERR {e} raw={pr.stdout[:100]} err={pr.stderr[:100]}"

async def main():
    results=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        ctx=await b.new_context(user_agent=UA)
        for sid,path,stype,label in TITLES:
            pg=await ctx.new_page()
            d=await get_stream(pg, path, sid)
            await pg.close()
            if not d:
                results.append((label,"NO-STREAM","")); continue
            # pick a free MP4 stream url
            url=None; meta=""
            for s in d.get("streams",[]):
                if s.get("url") and not s.get("vipLocked"):
                    url=s["url"]; meta=f"res={s.get('resolutions')} codec={s.get('codecName')} dur={s.get('duration')}s size={s.get('size')}"; break
            if not url:
                results.append((label,"NO-FREE-URL","")); continue
            tag=path.split("-")[0]
            probe=probe_via_proxy(url, tag)
            results.append((label, meta, probe))
            await asyncio.sleep(1)
        await b.close()
    print("\n=========== BYTE-LEVEL ffprobe PROOF (via BD residential proxy) ===========")
    for label,meta,probe in results:
        print(f"\n{label}\n   JSON: {meta}\n   PROBE: {probe}")

asyncio.run(main())
