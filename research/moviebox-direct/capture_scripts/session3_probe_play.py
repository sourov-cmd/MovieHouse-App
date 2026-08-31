import asyncio, json, time
from playwright.async_api import async_playwright

async def probe(pg, path, sid, se, ep, label):
    caps=[]
    async def on_resp(r):
        if "subject/play" in r.url:
            try: txt=await r.text()
            except: txt=""
            caps.append((time.time(), r.url, r.status, txt))
    pg.on("response", on_resp)
    await pg.goto(f"https://movie-box.co/detail/{path}?id={sid}", wait_until="load", timeout=45000)
    await pg.wait_for_timeout(3500)
    try: await pg.click(".pc-watch-btn", timeout=6000)
    except: pass
    await pg.wait_for_timeout(7000)
    pg.remove_listener("response", on_resp)
    print(f"\n===== {label}  ({len(caps)} play call(s)) =====")
    for i,(t,u,st,txt) in enumerate(caps):
        info=""
        try:
            d=json.loads(txt).get("data",{}) or {}
            info=f"code={json.loads(txt).get('code')} hasResource={d.get('hasResource')} streams={len(d.get('streams',[]))} freeUrls={sum(1 for s in d.get('streams',[]) if s.get('url') and not s.get('vipLocked'))} dash={len(d.get('dash',[]))}"
        except: info="body:"+txt[:80]
        se_in = "se=" in u
        print(f"  call#{i} HTTP {st} [{'has se/ep' if se_in else 'NO se/ep'}] {info}")
    return caps

async def main():
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        ctx=await b.new_context(user_agent="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36")
        pg=await ctx.new_page()
        await probe(pg, "beauty-in-black-E6NEe5Ha927", "5904172458474619680", 3, 1, "beauty-in-black (control)")
        await b.close()
asyncio.run(main())
