import asyncio, json
from playwright.async_api import async_playwright
async def main():
    api=[]; media=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        ctx=await b.new_context()
        pg=await ctx.new_page()
        async def on_req(r):
            u=r.url
            if "wefeed-h5api-bff" in u:
                try: api.append((u, dict(await r.all_headers())))
                except: pass
            if ".mp4" in u or ".m3u8" in u or "macdn" in u:
                media.append(u)
        pg.on("request", on_req)
        resp_bodies={}
        async def on_resp(r):
            if "subject/play" in r.url:
                try: resp_bodies[r.url]=(r.status, await r.text())
                except: pass
        pg.on("response", on_resp)
        await pg.goto("https://movie-box.co/", wait_until="load", timeout=40000)
        await pg.wait_for_timeout(4000)
        # click a MOVIE not series - look for /movie/ type poster
        await pg.click("a[href*=\"/detail/\"]", timeout=5000)
        await pg.wait_for_timeout(5000)
        print("detail url:", pg.url)
        # Try to find and click actual play - look at all clickable elements
        # The player usually auto-starts or needs a big play button
        for sel in [".art-video","video","[class*=player]",".play-icon","[class*=play-icon]","[class*=poster] img"]:
            try:
                el=await pg.query_selector(sel)
                if el:
                    await el.click(timeout=2000); print("clicked",sel)
            except Exception as e: pass
        await pg.wait_for_timeout(12000)
        print("final:", pg.url)
        await b.close()
    print("=== API CALLS:", len(api))
    seen=set()
    for u,h in api:
        key=u.split("?")[0]
        if "play" in u or key not in seen:
            seen.add(key)
            print("URL:", u[:160])
            if "play" in u:
                for k in sorted(h):
                    print(f"    {k}: {h[k][:90]}")
    print("=== MEDIA:", len(set(media)))
    for m in sorted(set(media))[:10]: print("  ", m[:140])
    print("=== PLAY RESPONSES:")
    for u,(s,t) in resp_bodies.items(): print(s, u[:100]); print(t[:1200])
asyncio.run(main())
