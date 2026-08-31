import asyncio, json
from playwright.async_api import async_playwright
async def main():
    play=[]
    async with async_playwright() as p:
        b=await p.chromium.launch(headless=True, args=["--no-sandbox","--autoplay-policy=no-user-gesture-required","--mute-audio"])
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
        # wait for the player to actually start on the /movies/ page
        await pg.wait_for_timeout(15000)
        print("url:", pg.url)
        # Inspect any <video> element that the real player created
        info=await pg.evaluate('''()=>{
            const vs=[...document.querySelectorAll('video')];
            return vs.map(v=>({
                src:(v.currentSrc||v.src||'').slice(0,120),
                duration:v.duration, currentTime:v.currentTime,
                vw:v.videoWidth, vh:v.videoHeight,
                readyState:v.readyState, paused:v.paused,
                buffered:(v.buffered.length? v.buffered.end(v.buffered.length-1):0),
                muted:v.muted, audioTracks:(v.audioTracks?v.audioTracks.length:'n/a')
            }));
        }''')
        print("VIDEO ELEMENTS:", json.dumps(info, indent=1))
        # let it play 6 more seconds and re-check currentTime advanced
        await pg.wait_for_timeout(6000)
        info2=await pg.evaluate('''()=>{const v=document.querySelector('video'); return v?{currentTime:v.currentTime,duration:v.duration,buffered:(v.buffered.length?v.buffered.end(v.buffered.length-1):0),vw:v.videoWidth,vh:v.videoHeight}:null;}''')
        print("AFTER 6s:", json.dumps(info2))
        if play: print("HAS PLAY RESP:", len(play))
        await b.close()
asyncio.run(main())
