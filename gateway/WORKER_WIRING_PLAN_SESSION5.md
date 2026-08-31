# 🔌 worker.js WIRING PLAN — MovieBox Direct (session-5 → পরের AI-র জন্য)

> **উদ্দেশ্য:** session-5 এ লাইভ-প্রমাণিত MovieBox direct flow-কে `gateway/worker.js`-এ
> PRIMARY-এর পাশে যোগ করার একদম precise ধাপ। **অনুমান নয় — নিচের সব লাইন-নম্বর ও
> প্যাটার্ন আসল worker.js (৪৪৫৫ লাইন, HEAD fce7176) থেকে পড়ে বের করা।**
>
> **⛔ সোনালি নিয়ম (Owner sourov-এর সরাসরি শর্ত):**
> আগের কিছুই নষ্ট করা যাবে না। PvrPlay / CinemaOS / FebBox / VidNest — সব fallback অক্ষত
> থাকবে। নতুন MovieBox direct সোর্স **beside** যোগ হবে, উপরে চাপিয়ে নয়, এবং
> **OFF-by-default** থাকবে (`env.USE_MOVIEBOX_DIRECT === "1"`), ঠিক যেভাবে FebBox/VidNest
> যোগ হয়েছে। এক লাইনও যেন বিদ্যমান রুট বদলে না দেয়।

---

## ০. এখন পর্যন্ত কী অবস্থা (কেন এই ফাইল)

- session-5-এ MovieBox web BFF flow **লাইভ প্রমাণিত** (VPS থেকে, অনুমান নয়):
  - X-Client-Token: `f"{ts},{md5(reverse(str(ts)))}"` — keyless, self-renewing
  - Guest JWT: GET `h5-api.aoneroom.com/wefeed-h5api-bff/country-code?host=movie-box.co`
    + header `X-Client-Token` → JWT আসে `x-user` response header-এ; atp=3; ৯০ দিন
  - **Play (সংশোধিত — POST নয়, GET):**
    `GET /wefeed-h5api-bff/subject/play?subjectId=<id>&se=0&ep=0&detailPath=<dp>&streamSignType=1&supportCodecs[h264]=1`
    headers: `X-Client-Token`, `Authorization: Bearer <jwt>`, `Cookie: mb_token="<jwt>"`
  - Response: top-level `streams[]`, `dash[]`, `hls[]`, `hasResource`, `vipLocked`;
    **signCookie প্রতিটা stream/dash object-এর ভেতরে** (`dash[0].signCookie`), top-level নয়
  - **HD আনলক:** পুরো signCookie স্ট্রিং (`Edge-Cache-Cookie=...`, ~180B) CDN কল-এ
    **`X-MB-Token` HEADER** হিসেবে (Form A) → guest-এও HD DASH আনলক (ffprobe: 1080p hevc,
    720p hevc, aac audio — সব প্রমাণিত)
  - CDN = `hakunaymatata.com` — datacenter IP (403) ব্লক করে, residential/edge IP লাগে
- worker.js-এ **এখনো এই direct flow নেই।** যা আছে: `/api/moviebox` (PvrPlay হোস্টের মধ্য
  দিয়ে) আর নিজস্ব cinemaos resolver যা "MovieBox family" নাম দিয়ে দেয় — কিন্তু এগুলো
  session-5-এর সরাসরি origin path নয়।

---

## ১. ঠিক কোথায় যোগ হবে (আসল লাইন-নম্বর)

**সব integration `gather()` ফাংশনের ভেতরে** — যেখানে অন্য সব সোর্স জড়ো হয়।

| জিনিস | worker.js লাইন | নোট |
|-------|----------------|-----|
| `gather()` শুরু | **3456** | signature: `gather(env, type, id, season, episode, imdb, title, year, budgetMs, noPvrplay, q, deep, febboxForce, cap)` |
| বিদ্যমান `/api/moviebox` (PvrPlay হয়ে) | **~3494** | `fast.push(run("moviebox", readNdjson, ...))` — এটা ছোঁবে না |
| `useCinemaos` ব্লক | **~3512** | নিজস্ব resolver — অক্ষত রাখো |
| `USE_VIDNEST` ব্লক (OFF-default প্যাটার্নের নমুনা) | **~3524** | ← **এই প্যাটার্নটাই নকল করো** |
| `USE_FEBBOX` ব্লক (OFF-default + febboxForce per-request প্যাটার্ন) | **~3545** | ← **এটাও নমুনা** |
| `routePlay()` | **3644** | `noPvrplay = nopvr=1` per-request switch এখানে পড়া হয় (line ~3652) |
| route dispatcher `/v1/play/(movie|tv)/(\d+)` | **~4438** | রুট বদলানোর দরকার নেই |
| resolver env-flag গুলো `/v1/health`-এ | **~4405** | এখানে `useMovieboxDirect` স্ট্যাটাস যোগ করা যায় (ঐচ্ছিক) |

---

## ২. ধাপে ধাপে wiring (কোনো বিদ্যমান লাইন বদলাবে না — শুধু যোগ)

### ধাপ A — নতুন resolver ফাংশন যোগ (worker.js-এর নিচের দিকে, অন্য gather-helper-দের পাশে)
নতুন async ফাংশন `movieboxDirectGather(type, id, imdb, title, year, season, episode, signal, onSource, q, env)`:
1. `xClientToken()` — `${ts},${md5(reverse(str(ts)))}` (ts = Date.now())। Workers-এ md5:
   ছোট একটা md5 impl যোগ করো অথবা `crypto.subtle` দিয়ে নয় (md5 subtle-এ নেই) — একটা
   pure-JS md5 (≈40 লাইন) inline করো। **VPS-এ `/tmp/direct_play.py`-তে কাজ করা algo হুবহু
   পোর্ট করো।**
2. `mintJwt()` — GET country-code + X-Client-Token, `x-user` header থেকে JWT পড়ো। KV-তে
   cache করো (৯০ দিন lifetime; নিরাপদে ~80 দিনে re-mint)।
3. **title → subjectId রেজলভ** (সবচেয়ে জরুরি অংশ): worker-এ ইনপুট হলো TMDB id + title +
   year। MovieBox subjectId আলাদা। তাই MovieBox search endpoint (feed/search) দিয়ে
   title+year ম্যাচ করে subjectId + detailPath বের করো। **এই ম্যাচিং লজিক ভালো না হলে ভুল
   টাইটেল আসবে** — year + type + fuzzy title-match ব্যবহার করো, best score নাও।
4. `subjectPlay(subjectId, detailPath, se, ep)` — GET /subject/play (উপরের §0 অনুযায়ী,
   `streamSignType=1`)। `hasResource:false` হলে খালি array রিটার্ন (fallback নিজে থেকে
   ধরবে)।
5. প্রতিটা stream/dash-কে worker-এর সোর্স-object আকারে map করো (দেখো `routesFor()` line
   1723 — কী কী field লাগে: url, quality, family ইত্যাদি)। signCookie-কে সোর্সের সাথে রাখো
   যাতে ডিভাইস/প্রক্সি CDN কল-এ `X-MB-Token` দিতে পারে।
6. প্রতিটা সোর্স `onSource(src)` দিয়ে পাঠাও (streaming arrival — অন্যদের মতো)।
7. পুরো ফাংশন `try/catch` — কখনো throw করবে না, error-এ `[]` রিটার্ন (VidNest/FebBox যেমন)।

### ধাপ B — `gather()`-এ OFF-default ব্লক যোগ (line ~3555, FebBox ব্লকের ঠিক পরে/আশেপাশে)
হুবহু VidNest/FebBox প্যাটার্ন নকল করে:
```js
// MovieBox origin-direct (session-5 flow: X-Client-Token -> guest JWT -> GET /subject/play
// -> signCookie HD). Added BESIDE everything, never instead of it. OFF by default so this
// deploy changes nothing until proven. `?mbdirect=1` turns it on per request for edge test,
// exactly as `?febbox=1` / `?nopvr=1` do. CDN (hakunaymatata) blocks Worker egress by IP,
// so like VidNest it may need an edge/residential egress before it answers from here.
const useMovieboxDirect = env.USE_MOVIEBOX_DIRECT === "1" || url_has_mbdirect; // per-request flag
if (useMovieboxDirect && title) {
  const mbSignal = AbortSignal.timeout(Math.max(budgetMs, deep ? 14000 : 10000));
  fast.push(
    movieboxDirectGather(type, id, imdb, title, year, season, episode, mbSignal, onSource, q, env)
      .then((v) => { if (v && v.length) usedBy.set("moviebox-direct", "h5-api.aoneroom.com"); return v; })
      .catch(() => [])
  );
}
```
> `url_has_mbdirect` per-request flag: `routePlay()` (line 3644)-এ `nopvr`/`febbox`-এর মতো
> `const mbdirect = url.searchParams.get("mbdirect") === "1";` পড়ে `gather()`-এ পাস করো
> (নতুন প্যারাম যোগ করলে সব caller আপডেট করো, নয়তো `febboxForce`-এর মতো একটা প্যারাম
> reuse করো)।

### ধাপ C — cache key আপডেট (line 1915 `playCacheKey` + line 3667 `kvKey`)
`noPvrplay`/`febboxForce` যেমন key-এর অংশ, তেমনি `mbdirect`-ও key-তে যোগ করো — নয়তো
mbdirect ON-এর ফল OFF-এর caller-কে পরিবেশন হয়ে যাবে। **এটা বাদ দিলে ভুল cache আসবে।**

### ধাপ D — (ঐচ্ছিক) `/v1/health`-এ স্ট্যাটাস (line ~4405)
`useMovieboxDirect: env.USE_MOVIEBOX_DIRECT === "1",` যোগ করো — শুধু দৃশ্যমানতার জন্য।

---

## ৩. Deploy + edge test (কাজ শেষে)

- Cloudflare **acct2** (RESOURCES-SECRETS.md-এ token) → worker `moviehouse-api`,
  `api.sourovstore.dev`, acct id `2a32b6fbe7428f1dda56286a26300bdf`।
- **প্রথমে `USE_MOVIEBOX_DIRECT` সেট না করেই deploy** → কিছুই বদলায় না (নিরাপদ)।
- তারপর `?mbdirect=1` per-request দিয়ে edge থেকে **paced** (প্রতি টাইটেলে ৫০-৬০s) অনেক
  টাইটেল টেস্ট করো — feed থেকে subjectId নাও (`/subject/trending`)।
- edge IP-তে CDN 403 এলে (VidNest-এর মতোই egress সমস্যা) → তখন residential/edge egress
  লাগবে; ততক্ষণ flag OFF রেখে দাও, fallback দিয়েই অ্যাপ চলবে।
- ভালোভাবে প্রমাণিত হলে তবেই `USE_MOVIEBOX_DIRECT=1` (global) — এবং **তখনও PvrPlay/CinemaOS
  fallback রাখো** (কখনো মুছবে না)।

---

## ৪. ⚠️ যেসব জায়গায় সহজে ভুল হয় (সময় বাঁচাতে)

1. **md5 in Workers**: `crypto.subtle`-এ md5 নেই — pure-JS md5 inline করতেই হবে। VPS
   `/tmp/direct_play.py`-র algo হুবহু মেলাও, নাহলে X-Client-Token ভুল হবে।
2. **JWT কোথায়**: response **header `x-user`**-এ, body-তে নয়।
3. **Play হলো GET**, POST দিলে 404 (session-5-এ আমি নিজে এই ভুল করে ঠিক করেছি)।
4. **signCookie object-এর ভেতরে** (`dash[0].signCookie`), top-level `signCookie` নেই।
5. **`X-MB-Token` = পুরো signCookie স্ট্রিং** (`Edge-Cache-Cookie=` prefix সহ, ~180B) —
   ছাঁটলে 403। এটা HEADER, cookie নয় (Form A)।
6. **title→subjectId ম্যাচিং** দুর্বল হলে ভুল সিনেমা প্লে হবে — year+type+fuzzy score দাও।
7. **cache key-তে mbdirect যোগ না করলে** OFF caller-রা ভুল ফল পাবে।
8. **CDN datacenter-block**: Worker egress থেকে সরাসরি hakunaymatata হয়তো 403 দেবে
   (VidNest-এর মতো) — এটা কোডের বাগ নয়, egress সমস্যা। flag OFF রেখে দেওয়াই নিরাপদ।
9. **rate-limit `hasResource:false`** = সাময়িক throttle, বন্ধ নয় — retry/cool-down দাও,
   পুরো flow ভাঙা মনে করে ফেলে দিও না।

---

## ৫. Verify স্ক্রিপ্ট (VPS-এ রেডি, /tmp/)

- `/tmp/direct_play.py` — pure-curl h5-api path (worker.js যা করবে তার রেফারেন্স)
- `/tmp/hd_single.py` — single title HD DASH fetch + ffprobe (1080/720/audio প্রমাণ)
- `/tmp/coverage_test.py` — random titles, paced ৫০s
- `/tmp/get_trending.py` — feed → subjectId
- VPS: `sshpass -p '<RESOURCES-SECRETS.md>' ssh -p 12517 root@52.128.238.138`
  (৩-দিনের trial — শুধু extraction/RE-এর জন্য)

---

## ৬. এক নজরে করণীয়

- [ ] ধাপ A: `movieboxDirectGather()` + inline md5 + title→subjectId matcher লেখো
- [ ] ধাপ B: `gather()`-এ OFF-default ব্লক (line ~3555) + per-request `mbdirect` flag
- [ ] ধাপ C: `playCacheKey` (1915) + `kvKey` (3667)-এ mbdirect যোগ
- [ ] ধাপ D (ঐচ্ছিক): `/v1/health` স্ট্যাটাস
- [ ] deploy (flag OFF) → কিছু বদলায় না নিশ্চিত করো
- [ ] `?mbdirect=1` দিয়ে edge paced-test (অনেক টাইটেল)
- [ ] প্রমাণিত হলে `USE_MOVIEBOX_DIRECT=1`, **fallback সব রেখে**
- [ ] ৩ repo-তে backup

**মনে রাখবে: PvrPlay/CinemaOS/FebBox/VidNest কখনো মুছবে না। MovieBox direct শুধু PRIMARY
হিসেবে যোগ হয় — বাকিরা fallback হয়ে চিরকাল থাকে।**
