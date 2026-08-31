import asyncio, json
from playwright.async_api import async_playwright
async def main():
    cdn=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        pg=await (await b.new_context()).new_page()
        async def on_resp(r):
            if "hakunaymatata.com" in r.url and (".mp4" in r.url or ".mpd" in r.url or ".m4s" in r.url or "/bt/" in r.url or "/dash/" in r.url):
                try:
                    h=await r.all_headers()
                    cdn.append((r.status, r.url[:90], h.get("content-type",""), h.get("content-range","")or h.get("content-length","")))
                except: pass
        pg.on("response", on_resp)
        await pg.goto("https://movie-box.co/detail/beauty-in-black-E6NEe5Ha927?id=5904172458474619680", wait_until="load", timeout=40000)
        await pg.wait_for_timeout(4000)
        try: await pg.click(".pc-watch-btn", timeout=8000)
        except: pass
        await pg.wait_for_timeout(18000)
        # check the video element again after longer wait
        vinfo=await pg.evaluate('''()=>{const v=document.querySelector('video'); return v?{dur:v.duration,ct:v.currentTime,vw:v.videoWidth,vh:v.videoHeight,rs:v.readyState,net:v.networkState,err:(v.error?v.error.code:null),srcHead:(v.currentSrc||'').slice(0,60)}:'no video';}''')
        print("VIDEO:", json.dumps(vinfo))
        await b.close()
    print("=== CDN media responses:", len(cdn))
    for s,u,ct,cr in cdn: print(s, ct, cr, u)
asyncio.run(main())
