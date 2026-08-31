import asyncio, json
from playwright.async_api import async_playwright

# Real (id, detailPath, type, label) from live search above
TITLES = [
    ("7148079028095045304","fight-club-ompnMNdh2w8",1,"Fight Club 1999 (movie)"),
    ("326494254824573768","oppenheimer-Akh5Nrwl7o",1,"Oppenheimer 2023 (movie/long)"),
    ("6207982430134357800","breaking-bad-ej6Bp0MCAo7",2,"Breaking Bad (series)"),
    ("3089349649006742360","squid-game-4CyZm1LfdG3",2,"Squid Game (non-eng series)"),
    ("5904172458474619680","beauty-in-black-E6NEe5Ha927",2,"Beauty in Black (control series)"),
]
UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"

async def play(pg, path, sid, label):
    caps=[]
    async def on_resp(r):
        if "subject/play" in r.url:
            try: caps.append((r.status, await r.text()))
            except: caps.append((r.status,""))
    pg.on("response", on_resp)
    try:
        await pg.goto(f"https://movie-box.co/detail/{path}?id={sid}", wait_until="load", timeout=45000)
    except Exception as e:
        pg.remove_listener("response", on_resp); return None,f"GOTO-ERR {str(e)[:40]}"
    await pg.wait_for_timeout(3500)
    try: await pg.click(".pc-watch-btn", timeout=6000)
    except: pass
    await pg.wait_for_timeout(7000)
    pg.remove_listener("response", on_resp)
    best=None
    for st,txt in caps:
        try:
            d=json.loads(txt).get("data",{}) or {}
            best=(st,d)
            if d.get("hasResource"): break
        except: pass
    return best, f"{len(caps)} call(s)"

async def main():
    rows=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        ctx=await b.new_context(user_agent=UA)
        for sid,path,stype,label in TITLES:
            pg=await ctx.new_page()
            best,note=await play(pg, path, sid, label)
            if not best:
                rows.append((label,"NO-PLAY",note,"","",""))
            else:
                st,d=best
                streams=d.get("streams",[]); dash=d.get("dash",[])
                res=sorted(set([s.get("resolutions","") for s in streams]+[x.get("resolutions","") for x in dash]))
                fmt=sorted(set([s.get("format","") for s in streams]+[x.get("format","") for x in dash]))
                codec=sorted(set([s.get("codecName","") for s in streams]+[x.get("codecName","") for x in dash]))
                dur=sorted(set([str(s.get("duration","")) for s in streams if s.get("duration")]))
                free=any(s.get("url") and not s.get("vipLocked") for s in streams)
                rows.append((label, f"HTTP{st} res={d.get('hasResource')} free={free}", f"res={res}", f"fmt={fmt}", f"codec={codec}", f"dur={dur}s"))
            await pg.close()
            await asyncio.sleep(2)
        await b.close()
    print("\n=================== MULTI-TITLE PLAY (browser) ===================")
    for r in rows:
        print(" | ".join(str(x) for x in r))

asyncio.run(main())
