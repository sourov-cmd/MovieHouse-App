import asyncio, json
from playwright.async_api import async_playwright
async def main():
    play=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        pg=await (await b.new_context()).new_page()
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
        await b.close()
    if not play:
        print("NO_PLAY_RESPONSE"); return
    d=json.loads(play[-1])["data"]
    out={
      "dash":[{k:v.get(k) for k in ("url","resolutions","codecName","signCookie","signHeaderKey","vipLocked")} for v in d.get("dash",[])],
      "streams":[{k:v.get(k) for k in ("url","resolutions","codecName","vipLocked")} for v in d.get("streams",[])],
      "playConfig":d.get("playConfig"),
      "vipLocked":d.get("vipLocked"),
    }
    print("PLAYJSON="+json.dumps(out))
asyncio.run(main())
