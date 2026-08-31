# 🔴 RESUME-HERE — নতুন AI এখান থেকে শুরু করবে (MovieBox integration)

> **এই একটা ফাইল পড়লেই তুমি (নতুন AI) সবকিছু বুঝে যাবে। নতুন করে কিছু বের করতে হবে না।**
> শুধু নিচের STATE চেক করে, ✅ গুলো verify করে, ⬜ থেকে কাজ শুরু করো।
>
> Owner: sourov (thesourovbd@gmail.com · GitHub `sourov-cmd`) · ভাষা: **বাংলায় উত্তর দিতে হবে**।
> Last handover write: 2026-09-01 · এই doc তিনটা repo-তেই মিরর করা: MovieHouse-App, MovieHouse, MovieHouse2।

---

## 0. এক নজরে — আমরা কী বানাচ্ছি, কেন

**MovieHouse** = native Android streaming app (Kotlin + Jetpack Compose + Media3/ExoPlayer)।
App শুধু আমাদের নিজেদের gateway-এর সাথে কথা বলে: **`https://api.sourovstore.dev`**
(Cloudflare Worker `moviehouse-api`, account 2)। কোনো stream resolver বদলানো =
**Worker deploy, app release নয়** → সব ইউজার সঙ্গে সঙ্গে fix পায়।

### মালিকের মূল আর্কিটেকচার নির্দেশ (মিটারের উদাহরণ — অত্যন্ত গুরুত্বপূর্ণ)
- **MovieBox = অরিজিনাল মিটার (মূল সোর্স)।** PvrPlay ও CinemaOS নিজেরাই MovieBox-এর সাব-মিটার।
- আমরা **সাব-মিটারের সাব-মিটার হবো না।** অর্থাৎ MovieHouse **সরাসরি MovieBox (origin) থেকে
  টানবে = PRIMARY**, আর PvrPlay/CinemaOS থাকবে শুধু **FALLBACK** হিসেবে।
- যুক্তি: MovieBox-এর মতো বড় প্ল্যাটফর্ম কিছু বদলালে তার প্রভাব ভিন্ন/সামলানো যায়; কিন্তু
  PvrPlay/CinemaOS মরে গেলে সব শেষ। তাই আসল উৎসেই নির্ভর করতে হবে।
- **কখনো একটা সোর্স মুছবে না** (R-I4)। PvrPlay/CinemaOS কাজ করছে বলে MovieBox বাদ দেওয়া যাবে না।

### মালিকের স্থায়ী নিয়ম (STANDING RULES — সবসময় মানতে হবে)
1. **কখনো "আনুমানিক" দাবি নয়** — লাইভ প্রমাণ ছাড়া "কাজ করছে" বলা যাবে না।
2. **একটা টাইটেল টেস্ট করে "সব কাজ করে" বলা যাবে না** — অনেক টাইটেল, নানা ফরম্যাট, নানা দৈর্ঘ্য টেস্ট করতে হবে।
3. **১-২টা বাধায় হাল ছাড়া যাবে না** — নানা উপায়ে সর্বোচ্চ চেষ্টা করতে হবে।
4. **সব কাজ তিন repo-তেই ব্যাকআপ** — credit যেকোনো সময় শেষ হতে পারে।
5. **high concurrency-তে টেস্ট নয়** — upstream throttle হয়। পেস করে অল্প অল্প।
6. **repo-র উপর অন্ধ বিশ্বাস নয়** — নিজে verify করবে যতক্ষণ না নিশ্চিত হও।

---

## 1. STATE — এখন ঠিক কোথায় আছি (✅ শেষ / ⬜ বাকি)

### ✅ সম্পূর্ণ ও লাইভ-প্রমাণিত (MovieBox RE breakthrough)
এই কাজটা **সবচেয়ে জরুরি ছিল, এবং হয়ে গেছে**। বিস্তারিত + প্রমাণ:
- `research/moviebox-direct/MOVIEBOX_DIRECT_FINDINGS.md` ← পুরো auth+play+HD flow (পড়ো)
- `research/moviebox-direct/STREAM_VERIFICATION_PROOF.txt` ← ffprobe প্রমাণ
- `research/moviebox-direct/moviebox_direct.py` ← রেফারেন্স Python resolver (worker.js-এ পোর্ট করার জন্য)

সংক্ষেপে যা প্রমাণিত (নিচে §2-এ পুরো recipe):
- ✅ Auth **keyless & deterministic** (X-Client-Token = `<ts>,<md5(reverse(ts))>`)। secret নেই।
- ✅ Guest JWT **৯০ দিন** valid, যখন খুশি re-mint (login/captcha ছাড়া)।
- ✅ `/subject/play` থেকে আসল stream: **480p h264 MP4 (free)** + **720p/1080p hevc DASH (X-MB-Token দিয়ে guest-ই আনলক)**।
- ✅ ffprobe দিয়ে যাচাই: full 47-min episode, AAC 5.1, 1080p hevc সব 200/বৈধ।
- ✅ স্থায়িত্ব প্রমাণিত: কোনো component "এককালীন" নয় (§2.6 permanence matrix)।
- ✅ একমাত্র শর্ত: CDN fetch **residential/edge IP** থেকে হতে হবে (datacenter IP = 403)।
  Production-এ Cloudflare Worker edge IP এটা সামলায় (worker.js `proxyHostHeaders` ইতিমধ্যে hakunaymatata হ্যান্ডল করে)।

### ⬜ বাকি কাজ (এখান থেকে শুরু করো — priority order)
1. ⬜ **MovieBox origin extraction VPS দিয়ে re-verify** (মালিক নতুন VPS + আসল APK + movie-box.co দিয়েছেন) — §4
2. ⬜ **worker.js-এ `resolveMovieBox()` যোগ** — guest JWT cache (KV/D1), TMDB→subjectId map,
   `/subject/play` parse (MP4+DASH), X-MB-Token CDN proxy, MovieBox PRIMARY + PvrPlay/CinemaOS FALLBACK — §5
3. ⬜ **`/v1/health`-এ moviebox source status যোগ**
4. ⬜ **Cloudflare acct2 (worker `moviehouse-api`)-এ deploy + পেস করে অনেক টাইটেল live-test**
5. ⬜ **completeness/permanence নিশ্চিত** করে মালিককে জানানো (নিচে §6-এ উত্তর তৈরি আছে)

---

## 2. MovieBox RECIPE — পুরো কাজের নির্যাস (এটা মুখস্থ রেসিপি, নতুন করে বের করতে হবে না)

### 2.1 API host
```
BFF (আসল)      = https://h5-api.aoneroom.com/wefeed-h5api-bff   ← worker.js এখানে সরাসরি কল করবে
Web proxy      = https://movie-box.co/wefeed-h5api-bff          ← browser এটা দিয়ে যায় (SSR proxy)
Referer        = https://movie-box.co/                          ← হেডারে দিতে হবে
aoneroom.com   = Transsnet/MovieBox-এর মূল ডোমেইন (origin)
```

### 2.2 Step 1 — X-Client-Token (keyless, deterministic)
```
X-Client-Token = "<unix_sec>,<md5(reverse(str(unix_sec)))>"
```
```bash
TS=$(date +%s); REV=$(echo -n "$TS" | rev); MD5=$(echo -n "$REV" | md5sum | cut -d' ' -f1)
TOKEN="$TS,$MD5"
```
প্রতিবার নিজে বানাও। secret নেই → চিরস্থায়ী।

### 2.3 Step 2 — Guest JWT মিন্ট (৯০ দিন)
```
GET https://h5-api.aoneroom.com/wefeed-h5api-bff/country-code?host=movie-box.co
Headers: X-Client-Token: <token>, Referer: https://movie-box.co/
→ response header  x-user: {"token":"<JWT>","userType":0,...}   (এই JWT নাও)
```
worker.js: JWT KV/D1-তে cache করো (~80 দিন), 401 পেলে re-mint।

### 2.4 Step 3 — search (TMDB title+year → subjectId)
```
POST https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/search
Headers: Authorization: Bearer <JWT>, Content-Type: application/json,
         X-Client-Info: {"timezone":"America/Los_Angeles"}, X-Request-Lang: en, Referer: https://movie-box.co/
Body: {"keyword":"<title>","page":1,"perPage":10,"subjectType":0}
→ results[].subjectId  (title+releaseDate/year মিলিয়ে সঠিকটা বাছো)
subjectType: 1=Movie, 2=TV Series
```

### 2.5 Step 4 — play (stream আনো)
```
GET https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/play
    ?subjectId=<id>&se=<season>&ep=<episode>&detailPath=<slug>
    &streamSignType=1&supportCodecs[hevc]=1&supportCodecs[h264]=1
Headers: Authorization: Bearer <JWT>, X-Client-Info:{...}, X-Request-Lang:en,
         X-Vip-Restrict:1, Referer: https://movie-box.co/
```
- Movie (subjectType=1): se/ep লাগে না। Series (2): `se` ও `ep` **বাধ্যতামূলক**।
- Response: `data.streams[]` (MP4), `data.dash[]` (hevc), `data.hls[]`, `hasResource`।
- Free guest পায় 480p h264 MP4 (`vipLocked:false`, url ভরা)।
- HD (720p/1080p hevc) DASH-এ: `signHeaderKey:"X-MB-Token"`, `signCookie:"Edge-Cache-Cookie=..."`।

### 2.6 CDN fetch (স্ট্রিম বাইট টানা)
- MP4: URL-এ `?sign=<md5>&t=<unix>` থাকে (প্রতি play-কলে fresh)। সরাসরি GET।
- DASH HD আনলক: `.mpd` ও প্রতিটা `.m4s` সেগমেন্টে হেডার দাও —
  **শুধু এই ফর্মটাই কাজ করে (form A):**
  ```
  X-MB-Token: <পুরো signCookie, "Edge-Cache-Cookie=" prefix সহ>
  ```
  (prefix বাদ দিলে / Cookie হেডারে দিলে → 403)
- **CDN host `*.hakunaymatata.com` datacenter IP block করে (403)।**
  residential/edge IP লাগে → production-এ Cloudflare Worker edge থেকে proxy করো।

### 2.7 স্থায়িত্ব ম্যাট্রিক্স (কেন "একবার কাজ করে পরে বন্ধ" হবে না)
| Component | স্থায়িত্ব | worker.js করণীয় |
|-----------|----------|------------------|
| X-Client-Token | ♾️ চিরস্থায়ী (deterministic, secret নেই) | প্রতিবার বানাও |
| Guest JWT | ৯০ দিন, self-service re-mint | cache, ~80 দিনে/401-এ renew |
| sign / signCookie | ৭৮+ মিনিট (মুভির চেয়ে বেশি) | প্রতি play-কলে fresh নাও, cache করো না |
| CDN access | residential/edge IP লাগে | Cloudflare Worker edge দিয়ে proxy |
→ প্রতি play-তে fresh resolve করলে structurally "বন্ধ হওয়া" অসম্ভব।

---

## 3. অবকাঠামো ও ID (PROJECT_STATE.md থেকে — এখানেও রাখা যাতে এক জায়গায় পাও)

- Gateway domain: **`api.sourovstore.dev`** · Worker: **`moviehouse-api`** · Cloudflare **account 2** = `2a32b6fbe7428f1dda56286a26300bdf`
- Cloudflare account 1 (খালি spare) = `77563fc6ddc6972e535f97bfb5e123bc`
- Colors: accent **#E50914** (Netflix-red ঘরানা)
- Toolchain (locked): AGP 8.13.2 · Gradle 9.1.0 · Kotlin 2.4.10 · compileSdk 36
- Bindings: D1 (SQL), KV (guest JWT + subjectId map cache), R2 (object), Turnstile
- Deploy note: Cloudflare API token = org secret **"Cloudflare Api Key 2"**।
  **GitHub push যদি `.github/workflows/` ছুঁতে হয় → classic full token লাগে (App token পারে না)।**
- সতর্কতা: KV free tier = 1000 writes/day; high concurrency test নয়।

### Live repo state (2026-09-01)
| Repo | ভূমিকা | breakthrough আছে? |
|------|--------|-------------------|
| **MovieHouse-App** | মূল app (Kotlin) + gateway/worker.js + research | ✅ হ্যাঁ (এখানেই তৈরি) |
| **MovieHouse** | JS backup mirror | ✅ এই commit-এ যোগ হলো |
| **MovieHouse2** | HTML/audit backup mirror | ✅ এই commit-এ যোগ হলো |

আগে backup দুটোতে breakthrough ছিল না (২০২৬-০৮-২৪-এ থেমে ছিল)। এই handover commit-এ তিনটাই সিঙ্ক করা হলো।
> শিক্ষা: আগে Bongo-র কাজ credit শেষ হয়ে হারিয়ে গিয়েছিল কিছু না লিখে রাখায় (দেখো `BANGLA-OTT-2026-08-24.md`)। তাই এখন backup-first।

---

## 4. ⬜ পরের কাজ #1 — VPS দিয়ে MovieBox origin re-verify

মালিক নতুন রিসোর্স দিয়েছেন (সব `RESOURCES-SECRETS.md`-এ, ওটা gitignored, শুধু sandbox-এ):
- **VPS** (Los Angeles, ৩ দিনের ট্রায়াল, **শুধু extraction/RE-র জন্য, app চালানোর জন্য নয়**)
- **আসল APK**: `/home/user/uploaded_files/moviebox-v-4.0.02.0819.03.apk` (65 MB)
- **movie-box.co** (আসল সাইট — আগে ভুল সাইট/অ্যাপে চেষ্টা হয়ে থাকতে পারে)
- **BD residential proxy ×2** (GrameenPhone ASN 24389, **প্রতিটায় মাত্র 100 MB limit** — সাবধানে)

করণীয়:
1. VPS-এ SSH করে (details RESOURCES-SECRETS.md) §2-এর recipe curl দিয়ে re-run — token/JWT/search/play সব 200 তা নিশ্চিত করো।
2. movie-box.co-র বর্তমান JS bundle আবার টেনে signer (`iC/sC`) অপরিবর্তিত কিনা মিলাও।
3. দরকার হলে Frida/Argus (rooted emulator, KVM লাগে) দিয়ে মোবাইল BFF (`api.inmoviebox.com/wefeed-mobile-bff`,
   libnms.so/X-Argus) হুক করো — তবে **ওয়েব flow যথেষ্ট**, মোবাইল Argus শুধু যদি ওয়েব বন্ধ হয়।
4. অনেক টাইটেল (movie + series, নানা দৈর্ঘ্য/ফরম্যাট) পেস করে টেস্ট — একটা দিয়ে generalize নয়।

---

## 5. ⬜ পরের কাজ #2 — worker.js-এ resolveMovieBox() (স্পেক)

ফাইল: `gateway/worker.js` (4455 lines)। এখন শুধু পুরনো `/mbtest` probe আছে (~line 1480-1639,
`MBTEST_HTML`, `H5="https://h5-api.aoneroom.com/wefeed-h5api-bff"`) যেটা পুরনো Argus-দেয়ালে আটকে।
`resolveMovieBox()` **নেই** — এটা যোগ করতে হবে। রেফারেন্স: `research/moviebox-direct/moviebox_direct.py`।

```
routePlay(type, id, se, ep):
  1. resolveMovieBox(id, se, ep)   ← PRIMARY (নতুন)
       getGuestToken()             : KV/D1 cache; না থাকলে §2.3 দিয়ে mint
       tmdbToSubjectId(id)         : §2.4 search-by-title+year; ফল D1-তে cache
       GET /subject/play (§2.5)    : streams[] + dash[] parse
       serveStream()               : MP4 সরাসরি; DASH হলে X-MB-Token(form A) দিয়ে edge-proxy (§2.6)
       সফল হলে রিটার্ন
  2. resolvePvrPlay(id)            ← FALLBACK (বর্তমান, অপরিবর্তিত)
  3. resolveCinemaOS(id)          ← FALLBACK (বর্তমান, অপরিবর্তিত)
+ /v1/health এ moviebox status যোগ
```
নিয়ম R-P16: সব সোর্সের মধ্যে **best measured server**-এ playback (real playable bytes দিয়ে race/rank)।
নিয়ম R-I4: একবার fail করা সোর্স কখনো মুছবে না।

---

## 6. ⬜ মালিকের প্রশ্নের উত্তর (permanence — deploy-এর পর লাইভ প্রমাণসহ দিতে হবে)

মালিকের উদ্বেগ ও তৈরি-উত্তর (deploy করে অনেক টাইটেলে প্রমাণের পর চূড়ান্তভাবে জানাবে):
- **"সব মুভি না, সব 47-min না, সব 1080p না, ফরম্যাট আলাদা — সমস্যা হবে?"**
  → না। resolver `/subject/play`-এর যে streams/dash array আসে তাই parse করে — resolution/codec/format/দৈর্ঘ্য
  যা-ই হোক। 47-min/1080p শুধু উদাহরণ ছিল। Metadata আসে TMDB থেকে (সব ধরনের কনটেন্ট কভার করে)।
- **"MovieBox-এর সব কাজ করবে নাকি ২-১টা?"**
  → subjectId ম্যাপিং যতগুলোতে মেলে সব; region/VIP-locked কিছু বাদ পড়তে পারে সেখানে PvrPlay/CinemaOS fallback।
  deploy-এর পর অনেক টাইটেল টেস্ট করে সংখ্যা দিয়ে প্রমাণ দিতে হবে।
- **"MovieBox-এ নতুন কিছু এলে অটো আসবে?"**
  → হ্যাঁ। resolve হয় per-play, live — title→subjectId search প্রতিবার fresh। নতুন কনটেন্ট TMDB+MovieBox
  দুই জায়গায় এলে আপনাআপনি আসবে। **কোনো manual কাজ লাগবে না** (subjectId cache শুধু speed-এর জন্য, না থাকলে live search)।

---

## 7. দ্রুত কমান্ড (নতুন AI-র জন্য)
```bash
# repos (sandbox-এ)
ls /home/user/moviehouse-review/            # MovieHouse-App / MovieHouse / MovieHouse2
# breakthrough পড়ো
cat MovieHouse-App/research/moviebox-direct/MOVIEBOX_DIRECT_FINDINGS.md
cat MovieHouse-App/research/moviebox-direct/STREAM_VERIFICATION_PROOF.txt
# গোপন রিসোর্স (VPS/proxy/token) — gitignored, শুধু sandbox
cat MovieHouse-App/RESOURCES-SECRETS.md
# recipe দ্রুত টেস্ট
TS=$(date +%s); TOKEN="$TS,$(echo -n "$TS"|rev|md5sum|cut -d' ' -f1)"
curl -s "https://h5-api.aoneroom.com/wefeed-h5api-bff/country-code?host=movie-box.co" \
     -H "X-Client-Token: $TOKEN" -H "Referer: https://movie-box.co/" -D -
```

**শুরু করো §1-এর ⬜ তালিকা থেকে, উপরের priority order অনুযায়ী। শুভকামনা।**

---
## SESSION UPDATE (2026-08-31/09-01 re-verification) — READ THIS FIRST

**Live-verified from sandbox (egress US CA, AS132203 Tencent). No assumptions — all proven by curl.**

### STILL WORKS (unchanged):
- X-Client-Token keyless gen: `"<unix_sec>,<md5(reverse(str(unix_sec)))>"` — confirmed in current signer bundle DkhcQqdF.js.
- Guest JWT mint via `GET /wefeed-h5api-bff/country-code` with X-Client-Token → `x-user` header token, exp-iat = 90.0 days. CONFIRMED.
- `/subject/search` (POST) — CONFIRMED. Returns `hasResource: true` for Beauty in Black.
- SSR detail page `/movies/<detailPath>` returns 200 with `__NUXT_DATA__`, `hasResource: true`.

### CHANGED / REGRESSED (the blocker):
1. **detailPath format changed**: was `beauty-in-black-online`; now `beauty-in-black-E6NEe5Ha927` (random suffix `-XXXXXXXXXXX`). URL is `/movies/<detailPath>` (also `/detail/<detailPath>`). Old `-online` path now 302→/404. => Always re-fetch detailPath from /subject/search; never hardcode.
2. **`/subject/play` returns `hasResource:false, streams:[], dash:[], hls:[]` for GUEST** even with correct current detailPath, se=1/ep=1 and se=3/ep=1, and even from BD residential IP (37.111.229.113, AS24389). Response: `{vipLocked:false, limited:false, limitedCode:"", freeNum:999, playConfig:{maxResolution:480}}`. So NOT vip-locked, NOT share-locked, NOT IP-gated — the guest JWT simply gets no stream URLs now.
3. **SSR __NUXT_DATA__ only embeds the TRAILER** (`macdn.aoneroom.com/.../-sd.mp4`, 104s, 848x476, h264). Not full content. Full streams were only ever returned by the client-side `/subject/play` call — which now yields nothing for guests.

### Current live API surface (from all 34 bundles, grep of `wefeed-h5api-bff/`):
country-code, home, subject/search, subject/search-suggest, subject/everyone-search, subject/trending, subject/filter, subject/detail-rec, subject/play, ranking-list/content, platform/play-list, platform/play-list-month, staff/*, share, share-unlock, qrcode-unlock, ad/get-config, app/get-latest-app-pkgs, tab/*, upcoming-subject-list, blog-page-list.
- NOTE: there is NO `/subject/detail` endpoint — detail comes from SSR only.
- `share-unlock`/`qrcode-unlock` take `limitedCode` (from play `limitedCode`). Our play `limitedCode` was "" so unlock is not the gate here.

### CONCLUSION (proven, not approximate):
The guest web breakthrough that previously returned real DASH/MP4 streams NO LONGER returns streams. Auth + search + SSR all fine; only stream resolution is now empty for the anonymous guest JWT. MovieBox changed policy: full streams now appear to require either (a) an authenticated/logged-in user token, or (b) the mobile-app BFF (`api.inmoviebox.com/wefeed-mobile-bff`, Argus/libnms.so signed), or (c) the `streamSignType=0` native-bridge path (`window.hola_navigator||window.lookr_navigator`).

### NEXT AI — do these in order (needs owner OK before burning VPS/proxy):
1. **Mobile BFF path (most promising):** analyze the real APK at `/home/user/uploaded_files/moviebox-v-4.0.02.0819.03.apk`. It targets `api.inmoviebox.com/wefeed-mobile-bff`. Native signing in `libnms.so` (ByteDance Argus). Use the LA VPS (52.128.238.138:12517 root) with a rooted/KVM emulator + Frida to hook the signer, OR statically RE libnms.so. The mobile app likely still returns real streams as guest.
2. **Login web path:** register a real account (Brevo SMTP available for email), capture the authenticated JWT, re-test `/subject/play` — check if login unlocks streams.
3. **hola_navigator path:** trace `streamSignType=0` branch in B3KP6uvf.js — needs a native/extension bridge; low priority.
Only wire resolveMovieBox() into gateway/worker.js AFTER one path returns real playable streams (ffprobe-verified). Keep PvrPlay/CinemaOS as fallback (owner's meter analogy: MovieBox = origin/primary).
