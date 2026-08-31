import asyncio, json
from playwright.async_api import async_playwright
async def main():
    play=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        ctx=await b.new_context()
        pg=await ctx.new_page()
        async def on_resp(r):
            if "subject/play" in r.url:
                try: play.append(await r.text())
                except: pass
        pg.on("response", on_resp)
        await pg.goto("https://movie-box.co/detail/beauty-in-black-E6NEe5Ha927?id=5904172458474619680", wait_until="load", timeout=40000)
        await pg.wait_for_timeout(4000)
        try: await pg.click(".pc-watch-btn", timeout=8000)
        except: pass
        await pg.wait_for_timeout(6000)
        if not play: print("NO PLAY"); await b.close(); return
        d=json.loads(play[-1])["data"]
        url=None
        for s in d.get("streams",[]):
            if s.get("url"): url=s["url"]; print("STREAM res=%s dur=%s size=%s codec=%s"%(s["resolutions"],s["duration"],s["size"],s["codecName"])); break
        if not url: print("no free url"); await b.close(); return
        print("FRESH URL:", url)
        # Immediately fetch via browser request context (same cookies/IP, fresh sign)
        try:
            resp=await ctx.request.get(url, headers={"Referer":"https://movie-box.co/","Range":"bytes=0-12582911"})
            print("HTTP", resp.status)
            body=await resp.body()
            open("/tmp/sample.mp4","wb").write(body)
            print("SAVED", len(body), "bytes")
        except Exception as e:
            print("FETCH ERR:", str(e)[:120])
        await b.close()
asyncio.run(main())
