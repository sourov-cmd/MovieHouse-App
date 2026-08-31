import asyncio, json
from playwright.async_api import async_playwright
async def main():
    reqs=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox"])
        ctx=await b.new_context()
        pg=await ctx.new_page()
        async def on_req(r):
            if "wefeed-h5api-bff" in r.url and ("search" in r.url or "detail" in r.url or "play" in r.url or "home" in r.url):
                h=r.headers
                reqs.append({"method":r.method,"url":r.url,
                  "xct":h.get("x-client-token",""),"auth":h.get("authorization","")[:30],
                  "cookie":h.get("cookie","")[:60],"xrl":h.get("x-request-lang",""),
                  "xvr":h.get("x-vip-restrict",""),"xci":h.get("x-client-info","")[:40]})
        pg.on("request", on_req)
        await pg.goto("https://movie-box.co/", wait_until="load", timeout=40000)
        await pg.wait_for_timeout(3000)
        # perform a search via the URL
        await pg.goto("https://movie-box.co/search?keyword=beauty%20in%20black", wait_until="load", timeout=40000)
        await pg.wait_for_timeout(5000)
        await b.close()
    for r in reqs[:12]:
        print(json.dumps(r))
asyncio.run(main())
