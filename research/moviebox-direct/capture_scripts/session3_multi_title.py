import asyncio, json, time
from playwright.async_api import async_playwright

# Diverse set: movies (short/long), series (multi-season), different eras/formats
SEARCH_TERMS = [
    "Fight Club",        # classic movie
    "Oppenheimer",       # long modern movie (3h)
    "Inside Out 2",      # animation movie
    "Breaking Bad",      # long series
    "Wednesday",         # recent series
    "The Dark Knight",   # action movie
    "Squid Game",        # non-english series
    "Interstellar",      # long sci-fi
]

UA="Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36"

async def get_jwt_and_search(pg, term):
    """Use the site's own search to get real subjectId + detailPath + type."""
    results=[]
    async def on_resp(r):
        if "subject/search" in r.url or "everyone-search" in r.url:
            try: results.append(await r.json())
            except: pass
    pg.on("response", on_resp)
    await pg.goto(f"https://movie-box.co/search?keyword={term.replace(' ','%20')}", wait_until="load", timeout=45000)
    await pg.wait_for_timeout(3500)
    pg.remove_listener("response", on_resp)
    for res in results:
        items = (res.get("data",{}) or {}).get("items") or (res.get("data",{}) or {}).get("subjects") or []
        if items:
            it=items[0]
            return it.get("subjectId") or it.get("id"), it.get("detailPath"), it.get("subjectType"), it.get("title")
    return None,None,None,None

async def play_via_detail(pg, path, sid, stype):
    caps=[]
    async def on_resp(r):
        if "subject/play" in r.url:
            try: caps.append((r.status, await r.text()))
            except: caps.append((r.status,""))
    pg.on("response", on_resp)
    await pg.goto(f"https://movie-box.co/detail/{path}?id={sid}", wait_until="load", timeout=45000)
    await pg.wait_for_timeout(3500)
    try: await pg.click(".pc-watch-btn", timeout=6000)
    except: pass
    await pg.wait_for_timeout(7000)
    pg.remove_listener("response", on_resp)
    return caps

async def main():
    summary=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required"])
        ctx=await b.new_context(user_agent=UA)
        for term in SEARCH_TERMS:
            pg=await ctx.new_page()
            try:
                sid,path,stype,title = await get_jwt_and_search(pg, term)
                if not sid:
                    summary.append((term,"NO-SEARCH-RESULT","","","",""))
                    await pg.close(); continue
                caps = await play_via_detail(pg, path, sid, stype)
                if not caps:
                    summary.append((term,f"{title}","type"+str(stype),"NO-PLAY-CALL","",""))
                    await pg.close(); continue
                best=None
                for st,txt in caps:
                    try:
                        d=json.loads(txt).get("data",{}) or {}
                        best=(st,d); 
                        if d.get("hasResource"): break
                    except: pass
                if best:
                    st,d=best
                    streams=d.get("streams",[]); dash=d.get("dash",[])
                    reslist=",".join(sorted(set([s.get("resolutions","") for s in streams]+[x.get("resolutions","") for x in dash])))
                    fmts=",".join(sorted(set([s.get("format","") for s in streams]+[x.get("format","") for x in dash])))
                    codecs=",".join(sorted(set([s.get("codecName","") for s in streams]+[x.get("codecName","") for x in dash])))
                    durs=",".join(sorted(set([str(s.get("duration","")) for s in streams])))
                    freeurl = any(s.get("url") and not s.get("vipLocked") for s in streams)
                    summary.append((term, str(title)[:28], "type"+str(stype), f"HTTP{st} res={d.get('hasResource')} free={freeurl}", f"res=[{reslist}] fmt=[{fmts}] codec=[{codecs}]", f"dur=[{durs}]s"))
                await pg.close()
            except Exception as e:
                summary.append((term,"ERR:"+str(e)[:50],"","","",""))
                try: await pg.close()
                except: pass
            await asyncio.sleep(2)
        await b.close()
    print("\n================ MULTI-TITLE PERMANENCE RESULT ================")
    for row in summary:
        print(" | ".join(str(x) for x in row))

asyncio.run(main())
