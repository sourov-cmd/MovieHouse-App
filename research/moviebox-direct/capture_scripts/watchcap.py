import asyncio, json
from playwright.async_api import async_playwright
async def main():
    api=[]; media=set(); playresp=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        pg=await (await b.new_context()).new_page()
        async def on_req(r):
            u=r.url
            if "subject/play" in u:
                try: api.append((u, dict(await r.all_headers())))
                except: pass
            if ".mp4" in u or ".m3u8" in u: media.add(u)
        async def on_resp(r):
            if "subject/play" in r.url:
                try: playresp.append((r.status, await r.text()))
                except: pass
        pg.on("request", on_req); pg.on("response", on_resp)
        await pg.goto("https://movie-box.co/detail/beauty-in-black-E6NEe5Ha927?id=5904172458474619680", wait_until="load", timeout=40000)
        await pg.wait_for_timeout(5000)
        # Click the WATCH button (not trailer)
        try:
            await pg.click(".pc-watch-btn", timeout=8000); print("clicked pc-watch-btn")
        except Exception as e: print("watch click fail:", str(e)[:80])
        await pg.wait_for_timeout(12000)
        print("final:", pg.url)
        await b.close()
    print("=== PLAY API CALLS:", len(api))
    for u,h in api:
        print("URL:", u)
        for k in sorted(h):
            if not k.startswith(":"): print(f"    {k}: {h[k][:120]}")
    print("=== PLAY RESPONSES:")
    for s,t in playresp: print("status",s); print(t[:2000])
    print("=== MEDIA:")
    for m in sorted(media): print("  ",m[:150])
asyncio.run(main())
