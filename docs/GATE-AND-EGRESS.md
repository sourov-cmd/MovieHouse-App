# গেট ও egress বক্স (2026-09-09)

এই ফাইলটা দুইটা জিনিস ব্যাখ্যা করে, যেগুলো `gateway/worker.js`-এ এই সেশনে যোগ হয়েছে:

1. **গেট** — `api.sourovstore.dev` এখন শুধু MovieHouse অ্যাপকে উত্তর দেয়।
2. **egress বক্স** — Cloudflare থেকে যেসব upstream আমাদের ব্লক করে, সেগুলোতে পৌঁছানোর
   জন্য একটা ছোট নন-Cloudflare fetcher। কোড লেখা ও টেস্ট করা আছে; বক্স না বসানো
   পর্যন্ত **সম্পূর্ণ নিষ্ক্রিয়**।

---

## ১. গেট — কে ঢুকতে পারবে

`worker.js`-এর একদম উপরে:

```js
const APP_UA = /^MovieHouse-Android\/[0-9]/;
const PUBLIC_PATHS = new Set(["/", "/v1", "/v1/trailer", "/v1/subtitle.vtt",
                              "/v1/report", "/v1/health", "/v1/bee/probe", "/v1/bee/cin"]);
```

- অ্যাপের `Api.kt` প্রতিটা রিকোয়েস্টে `User-Agent: MovieHouse-Android/<version>` পাঠায় →
  ঢুকতে পারে। **পুরনো সব ভার্সনও (1.0.0 থেকে) পারে** — শুধু প্রিফিক্স মেলানো হয়, ভার্সন
  নম্বর দেখা হয় না। তাই কারো অ্যাপ কখনো বন্ধ হবে না।
- ব্রাউজার, `curl`, স্ক্র্যাপার → `403 {"error":"forbidden","detail":"MovieHouse app only"}`
- `?key=<OPS_KEY>` বা হেডার `x-mh-key` দিলে সবকিছু খোলে (আমাদের নিজের ডিবাগিং)। পুরনো
  `BEE_KEY`-ও চলে, তাই bee-to-bee কল অটুট।
- `access-control-allow-origin: *` সরানো হয়েছে — অন্য কারো ওয়েবসাইট আর ব্রাউজার থেকে
  আমাদের API পড়তে পারবে না।

### কেন কিছু পাথ খোলা রাখতে *হয়েছে*

| পাথ | কারণ |
|---|---|
| `/v1/subtitle.vtt` | Media3 সাবটাইটেল নামায় **স্ট্রিমের** UA দিয়ে, অ্যাপের UA যায় না। বন্ধ করলে সাবটাইটেল মরে যাবে। |
| `/v1/trailer` | WebView নিজের UA পাঠায়। |
| `/v1/report` | `Api.report()` UA ছাড়াই পাঠায়। |
| `/v1/bee/*` | এদের নিজের `BEE_KEY` চেক আছে, ওটাই যথেষ্ট। |
| `/v1/health` | পাবলিক অবস্থায় শুধু `{"ok":true}` — আগে build tag, resolver তালিকা, ফ্ল্যাগ সব ফাঁস হতো। |

`/v1/play` ৫০০ হলে stack trace এখন **শুধু** ops key থাকলে দেখায়, নইলে `{"error":"play_failed"}`।

### টেস্ট

```bash
node --test gateway/gate.test.mjs      # ৯টা কেস, সবগুলো পাস
```
এটা আসল `worker.js` কপি করে চালায় — ডকুমেন্টেশন নয়, কোডই পরীক্ষা করা হয়।

### লাইভ যাচাই

```bash
curl -s https://api.sourovstore.dev/v1/play/movie/550                       # 403
curl -s -H "User-Agent: MovieHouse-Android/1.0.8" \
     https://api.sourovstore.dev/v1/play/movie/550 | jq '.sources|length'    # 39
curl -s https://api.sourovstore.dev/v1/health                                # {"ok":true}
curl -s "https://api.sourovstore.dev/v1/health?key=$OPS_KEY" | jq            # পুরো ম্যাপ
```

### নতুন ক্লায়েন্ট যোগ করতে হলে

`PUBLIC_PATHS`-এ পাথ যোগ করার চেয়ে ভালো: ক্লায়েন্টকে `MovieHouse-<platform>/<version>`
UA পাঠাতে বলো আর `APP_UA` রেজেক্স আপডেট করো। পাবলিক পাথের তালিকা যত ছোট, তত ভালো।

---

## ২. egress বক্স — কেন লাগে

Cloudflare Workers-এর IP রেঞ্জ কিছু upstream সোজা ব্লক করে। আজ (2026-09-09) মাপা:

| upstream | Cloudflare Worker থেকে | সাধারণ হোস্ট থেকে |
|---|---|---|
| `new.vidnest.fun` | ব্লক | 200 (৪টা স্ট্রিম) |
| `vidfast.vc` | ব্লক | 200 |
| `hanerix.com` | ব্লক | 200 |
| `h5-api.aoneroom.com` | রেট-লিমিট | 200 |

তাই `USE_VIDNEST` কখনো চালু করা যায়নি — কোড আছে, চালানোর জায়গা ছিল না।

### ⚠️ MovieBox সম্পর্কে সত্যি কথা

সাধারণ ডাটাসেন্টার হোস্ট থেকেও MovieBox web BFF স্ট্রিম দেয় **না**:
`{"streams":[],"hasResource":false,"playConfig":{"maxResolution":480}}` (আজ মাপা)।
MovieBox খুলতে **রেসিডেনশিয়াল/মোবাইল IP** লাগবে (আগের সেশনে BD residential proxy দিয়ে
byte-level পর্যন্ত প্রমাণিত — `NEW-AI-START-HERE.md` §০), অথবা Argus/`libnms.so` ক্র্যাক।
সস্তা ফ্রি-টিয়ার বক্স MovieBox খোলে না — এই ভুল দাবি আগে করা হয়েছিল, শুধরে দেওয়া হলো।

### বক্সটা কী

`egress/server.mjs` — শূন্য dependency, Node ≥18। mh-relay-এর হুবহু একই স্কিমা:

```
GET /?url=<encoded>&headers=<encoded json>&s=<base64url HMAC-SHA256(url + "|" + headersJson)>
GET /health
```

- সাইন না মিললে `403` — চাবি ছাড়া কেউ এটাকে ওপেন প্রক্সি বানাতে পারবে না।
- SSRF গার্ড: `localhost`, প্রাইভেট রেঞ্জ, `169.254.169.254` (ক্লাউড মেটাডেটা) ব্লক।
- `EGRESS_ALLOW` দিলে শুধু ঐ হোস্টগুলোতেই যেতে দেবে।
- টেস্ট: `node --test egress/server.test.mjs` → ৭/৭ পাস (লাইভ vidnest ফেচসহ)।

### বসানো (Koyeb ফ্রি, কার্ড লাগে না — ~৩ মিনিট)

বিস্তারিত `egress/koyeb.md`-তে। সংক্ষেপে: রিপো কানেক্ট → `egress/Dockerfile` →
env `EGRESS_KEY=<random>` → deploy → `https://<app>.koyeb.app/health` চেক।
Fly.io চাইলে `egress/fly.toml` (`fly launch --no-deploy && fly secrets set … && fly deploy`)।

### চালু করা (বক্স রেডি হলে, এক মিনিটের কাজ)

```bash
# moviehouse-api ও প্রতিটা mh-bee-*-এ:
wrangler secret put EGRESS_URLS   # https://box1.koyeb.app,https://box2.koyeb.app
wrangler secret put EGRESS_KEY    # বক্সের একই চাবি
```

এরপর:
- `hasEgress(env)` সত্য হয়ে যায় → **VidNest নিজে থেকেই চালু** (`USE_VIDNEST` লাগে না)
- `/v1/health?key=$OPS_KEY` → `"egress":{"boxes":1,"keyed":true,"on":true}`
- প্রমাণ দেখো:
  ```bash
  curl -s -H "User-Agent: MovieHouse-Android/1.0.8" \
       "https://api.sourovstore.dev/v1/egress/probe?key=$OPS_KEY" | jq
  ```
  প্রতিটা upstream-এ `fromWorker` বনাম `throughBox` — status, ms, bytes পাশাপাশি।

**বন্ধ করা** = ঐ দুইটা secret ডিলিট। কোড বদলানো লাগে না, ডিপ্লয়ও লাগে না।

### কোডে কোথায়

`gateway/worker.js`: `egressBases()`, `hasEgress()`, `egressUrl()` (সাইনিং),
`vidnestOne/vidnestGather`-এ `env` পাস, আর `/v1/egress/probe` রুট। সাইনিং রেসিপি
`ownRelayUrl()`-এর সাথে হুবহু এক, তাই একটা বুঝলেই দুইটা বোঝা যায়।

---

## ৩. রোলব্যাক

গেট বা egress কোনোটাতে সমস্যা হলে:

```bash
git log --oneline -- gateway/worker.js       # এই সেশনের আগের কমিট: 6e1d474
git show 6e1d474:gateway/worker.js > /tmp/old.js
# তারপর moviehouse-api + mh-bee-1..8 এ /tmp/old.js ডিপ্লয় (RUNBOOK §২ এর একই কমান্ড)
```

secrets, KV, D1 কিছুই হারায় না — ডিপ্লয়ে `keep_bindings` ব্যবহার করা হয়
(`["secret_text","kv_namespace","d1","plain_text"]`)।

> **ফাঁদ:** স্ক্রিপ্ট ডিপ্লয় আর secret সেট একসাথে (সমান্তরালে) চালাবে না। `keep_bindings`
> ডিপ্লয়ের মুহূর্তের bindings ধরে রাখে, তাই একই সেকেন্ডে যোগ করা secret হারিয়ে যায়।
> **আগে স্ক্রিপ্ট, তারপর secret** — এই ভুল 2026-09-09-এ একবার হয়েছিল (OPS_KEY হারায়)।
