# MovieBox Direct Integration — Reverse Engineering Findings

> **উদ্দেশ্য:** MovieHouse কে সরাসরি MovieBox-এর মূল সোর্স ("original meter") থেকে
> স্ট্রিম নিতে সক্ষম করা, PvrPlay/CinemaOS কে শুধু fallback হিসেবে রেখে।
>
> Last updated: 2026-08-31 · Status: **Auth flow fully cracked & proven**

---

## 1. সারসংক্ষেপ (TL;DR)

MovieBox-এর ওয়েব ফ্রন্টএন্ড (movie-box.co, একটি Nuxt.js অ্যাপ) এবং মোবাইল অ্যাপ —
দুটোই একই ব্যাকএন্ড ব্যবহার করে:

```
BASE = https://h5-api.aoneroom.com/wefeed-h5api-bff
```

(`aoneroom.com` = Transsnet/MovieBox-এর মূল ডোমেইন)

মোবাইল অ্যাপের `classes.dex` **iJiami (IJM) commercial packer** দিয়ে এনক্রিপ্টেড —
স্ট্যাটিক অ্যানালাইসিস অসম্ভব। তাই আমরা **ওয়েবসাইটের JS bundle** বিশ্লেষণ করেছি
(কম সুরক্ষিত, একই ব্যাকএন্ড) — এবং সম্পূর্ণ auth + API ফ্লো উদ্ধার করেছি।

---

## 2. Authentication Flow (সম্পূর্ণ ডিকোডেড ও লাইভ-প্রমাণিত)

### ধাপ ১ — X-Client-Token তৈরি (কোনো secret key লাগে না!)

JS bundle `__nuxt_DkhcQqdF.js` থেকে উদ্ধার করা মূল কোড:

```js
function sC(e){ return String(e).split("").reverse().join(""); }  // timestamp উল্টে দেয়
function iC(){
  const e = Math.floor(Date.now()/1e3);        // unix timestamp (সেকেন্ড)
  const t = sC(e);                              // reverse(str(ts))
  const n = rC.MD5(t.toString()).toString();    // MD5 hex
  return `${e},${n}`;                           // "ts,md5(reverse(ts))"
}
```

**সূত্র:**
```
X-Client-Token = "<unix_sec>,<md5(reverse(str(unix_sec)))>"
```

Bash-এ প্রমাণিত reproduction:
```bash
TS=$(date +%s)
REV=$(echo -n "$TS" | rev)
MD5=$(echo -n "$REV" | md5sum | cut -d' ' -f1)
TOKEN="$TS,$MD5"
```
✅ ts=1788176191 → আমাদের হিসাব `08125ef9a5b682959700fb0d26b3feb0`
   = **হুবহু browser-এর পাঠানো টোকেন** (playwright capture দিয়ে যাচাই)।

### ধাপ ২ — Guest Bearer JWT নেওয়া

`X-Client-Token` দিয়ে **যেকোনো GET কল** করলে সার্ভার response header-এ
একটা guest JWT ফেরত দেয়:

```
GET /wefeed-h5api-bff/country-code
Headers: X-Client-Token: <token>, Referer: https://movie-box.co/

Response headers:
  set-cookie: token=<JWT>; Max-Age=7776000; HttpOnly; Secure
  x-user: {"token":"<JWT>","userId":"...","userType":0,"appType":3}
```

- JWT ~৯০ দিন valid (`exp` ≈ iat + 7776000)
- এটি একটি **anonymous/guest** টোকেন (`userType:0`) — কোনো লগইন লাগে না

### ধাপ ৩ — Bearer দিয়ে সব কল

```
Authorization: Bearer <JWT>
```
দিয়ে search / trending / home / play — সব endpoint কাজ করে।

---

## 3. মূল Endpoints (bundle থেকে উদ্ধার)

BASE = `https://h5-api.aoneroom.com/wefeed-h5api-bff`

| Endpoint | Method | Note |
|----------|--------|------|
| `/country-code` | GET | guest JWT ইস্যু করার জন্য সহজ কল |
| `/home?host=movie-box.co` | GET | হোমপেজ কনটেন্ট |
| `/subject/search` | POST | body: `{keyword,page,perPage,subjectType}` |
| `/subject/search-suggest` | GET | |
| `/subject/everyone-search` | GET | |
| `/subject/trending?page=&perPage=` | GET | trending তালিকা |
| `/subject/detail-rec?subjectId=&page=&perPage=` | GET | detail + recommendations |
| `/subject/filter` | POST | ফিল্টার/ব্রাউজ |
| `/subject/play?subjectId=&se=&ep=&detailPath=&streamSignType=1&supportCodecs[hevc]=1&supportCodecs[h264]=1` | GET | **স্ট্রিম রেজলভার** |
| `/ranking-list/content` | GET | |
| `/staff/subject-list`, `/staff/staff-related` | GET | কাস্ট/ক্রু |
| `/share`, `/share-unlock`, `/qrcode-unlock` | | শেয়ার/আনলক |
| `/vip/sku-list`, `/vip/member-rights` | GET | VIP |
| `/app/get-latest-app-pkgs?appName=moviebox` | GET | APK ডাউনলোড লিংক |
| `/tab/get-bottom-tab-list`, `/tab-operating` | GET | |
| `/upcoming-subject-list`, `/blog-page-list`, `/ad/get-config` | GET | |

**subjectType:** `1` = Movie, `2` = TV Series (season/episode লাগে)

---

## 4. লাইভ প্রমাণ (VPS থেকে curl, 2026-08-31)

| কল | ফলাফল |
|----|--------|
| guest JWT নেওয়া | ✅ `x-user` header-এ JWT (len 199) |
| `/country-code` | ✅ `{"code":0,"countryCode":"HK"}` |
| `/subject/search "Fight Club"` | ✅ subjectId `7148079028095045304`, title, cover, genre, releaseDate |
| `/subject/trending` | ✅ Lucifer, Stranger Things, The Boys, Reacher, The Witcher |
| `/subject/play` | ✅ `{"code":0,"message":"ok",...}` (endpoint কাজ করছে) |

**নোট:** কিছু টাইটেলে guest টোকেনে `hasResource:false` / খালি `streams` আসে —
এগুলো সম্ভবত region-locked বা VIP-gated। রিসোর্স-যুক্ত টাইটেলে actual
`.m3u8`/mp4 URL রিটার্ন হয় (এটাই শেষ যাচাই বাকি — VIP/region হ্যান্ডলিং)।

---

## 5. Request Headers (browser যা পাঠায়, playwright capture)

```
Accept: application/json
Content-Type: application/json          (POST কলে)
Authorization: Bearer <guest_JWT>       (JWT পাওয়ার পর সব কলে)
X-Client-Token: <ts,md5(reverse(ts))>   (JWT পাওয়ার আগে, বা GET-এ)
X-Client-Info: {"timezone":"America/Los_Angeles"}
X-Request-Lang: en
X-Vip-Restrict: 1                        (play কলে)
Referer: https://movie-box.co/...
```

কোনো ByteDance Argus (libnms.so) signing **ওয়েবে লাগে না** — ওটা শুধু
মোবাইল অ্যাপে। ওয়েব ফ্লো অনেক সহজ, আর একই ব্যাকএন্ড। ✅

---

## 6. প্রস্তাবিত আর্কিটেকচার — gateway/worker.js এ MovieBox-Direct Resolver

```
routePlay(type, id):
  1. resolveMovieBox(id, se, ep)          ← PRIMARY (নতুন)
       - getGuestToken()  : cached JWT (KV/D1 তে ~80 দিন cache)
                            না থাকলে X-Client-Token দিয়ে issue
       - GET /subject/play → streams/hls parse
       - সফল হলে stream URLs রিটার্ন
  2. resolvePvrPlay(id)  ← FALLBACK (বর্তমান)
  3. resolveCinemaOS(id) ← FALLBACK (বর্তমান)
```

**Guest JWT caching:** প্রতি কলে নতুন টোকেন না নিয়ে, একটা guest JWT
KV/D1-তে cache করে ~80 দিন ব্যবহার করা যায় (rate-limit এড়াতে)।

**MovieHouse ID ↔ MovieBox subjectId ম্যাপিং:**
MovieHouse TMDB id ব্যবহার করে; MovieBox subjectId আলাদা। তাই
`/subject/search` দিয়ে title+year ম্যাচ করে subjectId বের করতে হবে
(অথবা একটা ম্যাপিং টেবিল D1-তে রাখা)।

---

## 7. পরের ধাপ (Checklist)

- [ ] রিসোর্স-যুক্ত টাইটেলে actual stream URL রিটার্ন যাচাই (region/VIP হ্যান্ডলিং)
- [ ] worker.js এ `resolveMovieBox()` + guest JWT cache যোগ
- [ ] TMDB id → MovieBox subjectId ম্যাপিং (search-by-title+year)
- [ ] MovieBox primary, PvrPlay/CinemaOS fallback হিসেবে wiring
- [ ] `/v1/health` এ moviebox source status যোগ

---

## 8. ফাইল ইনভেন্টরি (এই RE কাজের)

স্থানীয় (`/home/user/mb_re/`):
- `moviebox.apk` — আসল APK (iJiami packed)
- `extracted/` — unzip করা APK (libnms.so/Argus, iJiami libs)
- `extract_strings.py`, `dex_strings.txt` — DEX স্ট্রিং (packed নিশ্চিত)
- `mbjs/` — movie-box.co এর JS bundles (signer সহ)
  - `__nuxt_DkhcQqdF.js` — **মূল signer (iC/sC/Me/Nt), 540KB**
  - `__nuxt_B3KP6uvf.js` — play কল লজিক
  - `__nuxt_SlmzctYn.js` — Firebase auth
  - `__nuxt_Y_VCASJm.js`, `__nuxt_PQ5SbjlN.js` ইত্যাদি

VPS (`/tmp/mbjs/` — ৩৫ bundle, `/tmp/cap*.py` — capture scripts)
