import asyncio, json
from playwright.async_api import async_playwright
async def main():
    events=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox"])
        pg=await (await b.new_context()).new_page()
        async def on_req(r):
            if "wefeed-h5api-bff" in r.url:
                h=r.headers
                events.append(("REQ", r.method, r.url.split("?")[0].split("wefeed-h5api-bff")[-1],
                  "xct="+ ("Y" if h.get("x-client-token") else "-"),
                  "auth="+("Y" if h.get("authorization") else "-")))
        async def on_resp(r):
            if "wefeed-h5api-bff" in r.url:
                h=r.headers
                xu=h.get("x-user",""); sc=h.get("set-cookie","")
                if xu or "token" in sc.lower():
                    events.append(("RESP-MINT", r.url.split("wefeed-h5api-bff")[-1].split("?")[0],
                      "x-user="+("Y len%d"%len(xu) if xu else "-"),
                      "setcookie="+(sc[:50] if sc else "-")))
        pg.on("request", on_req); pg.on("response", on_resp)
        await pg.goto("https://movie-box.co/", wait_until="load", timeout=40000)
        await pg.wait_for_timeout(4000)
        await b.close()
    for e in events[:20]:
        print(e)
asyncio.run(main())
