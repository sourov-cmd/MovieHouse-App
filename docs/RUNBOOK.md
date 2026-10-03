# MovieHouse — RUNBOOK (হাতে-কলমে কাজের নিয়ম)

সব কমান্ড রিপোর গোড়া থেকে চালাতে হবে। যা লাগবে:
```bash
export CF_API_TOKEN=...      # Cloudflare account 2 (2a32b6fbe7428f1dda56286a26300bdf)
export GITHUB_TOKEN=...      # classic PAT, repo scope
```
টোকেন কখনো কমিট করা যাবে না।

> গেট (অ্যাপ-ছাড়া কেউ API পড়তে পারে না) ও egress বক্সের সব নিয়ম আলাদা ফাইলে:
> **`docs/GATE-AND-EGRESS.md`** — ডিবাগ করার আগে ওটা একবার দেখে নাও।

---

## ১. একটা নতুন ভার্সন রিলিজ করা (শুরু থেকে শেষ)

```
version.properties বদলাও ─▶ release/whatsnew.json এ এন্ট্রি লেখো ─▶ ছবি বানাও
   ─▶ main এ merge ─▶ CI signed APK বানায় ─▶ APK নামাও, যাচাই করো
   ─▶ ops/publish_whatsnew.py ─▶ ops/publish_release.py ─▶ ফোনে দেখো
```

**ধাপে ধাপে**

1. **ভার্সন বাড়াও** — `version.properties`-এ `versionCode` ১ বাড়াও, `versionName` ঠিক করো।
2. **কী নতুন লেখো** — `release/whatsnew.json`-এ নতুন `releases[]` এন্ট্রি (সবচেয়ে নতুন সবার উপরে)।
   না লিখলে `ReleaseFilesTest` ফেল করবে — ইচ্ছে করেই এমন।
3. **আসল ছবি বানাও** (মকআপ নয়):
   ```bash
   gradle :app:testDebugUnitTest            # Roborazzi ছবি আঁকে
   cp app/build/screenshots/<নাম>.png release/shots/vN-<নাম>.png
   ```
   `whatsnew.json`-এ `shot` ফিল্ডে ঠিক সেই ফাইলের নাম লেখো।
4. **টেস্ট + বিল্ড** — `gradle :app:testDebugUnitTest :app:assembleDebug`। সব সবুজ হতেই হবে।
5. **main-এ নাও** (PR merge)। CI নিজে থেকেই:
   টেস্ট → debug APK → keystore secret দিয়ে **signed release APK** → apksigner যাচাই →
   artifact `MovieHouse-release-apk` → **স্থায়ী GitHub Release `v<name>+<code>`**।
6. **APK নামাও ও যাচাই করো।**
   ব্রাউজারে থাকলে Release `v<name>+<code>`-এর asset-এ ক্লিক করলেই হয়।
   **সবচেয়ে সহজ পথ (মাপা ২০২৬-০৯-২৮):** `gh release download v<name>+<code> --repo
   sourov-cmd/MovieHouse-App --dir <dir>` — gh CLI প্রাইভেট রিলিজের asset সরাসরি দেয়,
   তাই নিচের ci-apk ঘোরাপথ আর লাগে না। এটা না চললে তবেই নিচেরটা:
   **স্ক্রিপ্ট/AI দিয়ে করতে হলে** ঐ লিংক ৩০২ দেয় ও আলাদা টোকেন চায়, তাই:
   Actions → **“Mirror signed APK to ci-apk branch”** → Run workflow (tag ফাঁকা রাখলে সবচেয়ে
   নতুনটা) → তারপর `ci-apk` ব্রাঞ্চের `apk/current.apk` Git blob API দিয়ে নামাও,
   `apk/current.sha256`-এর সাথে মিলিয়ে নাও, কাজ শেষে ব্রাঞ্চটা মুছে দাও।
   যা প্রকাশ করলে, তার হুবহু কপি **প্রাইভেট** `sourov-cmd/MovieHouse` রিপোর `apk/`
   ফোল্ডারে রেখে দাও (`apk/SHA256SUMS.txt` আপডেট করে) — private রিলিজের asset চিরকাল
   হাতে পাওয়া যায় না, আর একই কমিট আবার বিল্ড করলে bytes বদলে যায়।
   **পাবলিক `moviehouse-releases` রিপোতে APK রাখা নিষেধ** (২০২৬-০৯-০৯, মালিকের নিয়ম:
   অ্যাকাউন্ট ছাড়া কেউ অ্যাপ পাবে না)। ওখানে শুধু `whatsnew.json` আর `shots/` থাকে।
   যাচাই করার কমান্ড:
   ```bash
   BT=$(ls -d $ANDROID_HOME/build-tools/* | sort -V | tail -1)
   $BT/apksigner verify --print-certs MovieHouse-1.0.3-5.apk
   # SHA-256 হুবহু এটাই হতে হবে (মালিকের keystore):
   # 05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577
   $BT/aapt2 dump badging MovieHouse-1.0.3-5.apk | head -1   # versionCode মিলিয়ে দেখো
   ```
   **সার্টিফিকেট না মিললে কখনো প্রকাশ করা যাবে না** — ইউজারের ফোনে আপডেট বসবে না
   (Android আলাদা সইয়ের APK-কে অন্য অ্যাপ মনে করে)।
7. **আপডেটের লেখা/ছবি প্রকাশ** — `python3 ops/publish_whatsnew.py`
8. **APK প্রকাশ** — `python3 ops/publish_release.py <apk>`
   এটা নিজেই: ভার্সন মেলায় → সই মেলায় → `whatsnew.json`-এ এন্ট্রি আছে কি দেখে →
   KV-তে তোলে → `app_config` লেখে → শেষে `https://account.sourovstore.dev/download`
   আবার নামিয়ে sha256 মিলিয়ে দেখে। **না মিললে ফেল করে।**
8ক. **`CF_API_TOKEN` হাতে না থাকলে** (Viktor-এর সেশনে সাধারণত থাকে না) ধাপ ৭-৮
   ইন্টিগ্রেশন দিয়ে হাতে করতে হয় — অনুমতি-নির্ভর টুল কলের আর্গুমেন্ট **১ MB**-তে বাঁধা, তাই:
   - `whatsnew.json` → `moviehouse-releases` ক্লোনে কপি করে `coworker_git` দিয়ে push (অনুমতি লাগে না)।
   - APK → KV-তে **টুকরায়** (`<key>.p1 … .pN`, ৫০০,০০০ B করে) আর `apk_parts=N`।
     তোলার পরে টুকরোগুলো **KV থেকেই আবার নামিয়ে** জোড়া দিয়ে sha256 মিলিয়ে দেখো —
     `/download`-এ হাত দেওয়ার আগেই ভুল ধরা পড়বে।
   - `app_config` → **একটাই** SQL স্টেটমেন্টে সব সারি
     (`INSERT … VALUES (?,?,?),… ON CONFLICT(k) DO UPDATE SET v=excluded.v, updated_at=excluded.updated_at`),
     `updated_at` ছাড়া লিখলে D1 7500 দেয়। এক স্টেটমেন্ট মানে অর্ধেক-বদলানো কনফিগ কখনো লাইভ হয় না।
   - APK-র বাইট আনার একমাত্র পথ: "Mirror signed APK to ci-apk branch" ওয়ার্কফ্লো (id 352994191),
     তারপর `ci-apk` ফেচ করে worktree, শেষে ব্রাঞ্চটা মুছে দাও।
9. **ফোনে দেখো** — নিজের ফোনে অ্যাপ খুলে আপডেটের পর্দা, "কী নতুন", তারপর আপডেট।

**`min_app_version` নিয়ে সাবধান।** এটা বাড়ালেই পুরনো ভার্সনের সব ফোন 426 পায় ও
আটকে যায়। v5 প্রকাশের সময় তা **4-এই রাখা হয়েছে** (কারণ HANDOFF §৬)। যদি কখনো বাড়াতে
হয়: আগে দেখে নাও কত ফোন পুরনো ভার্সনে আছে —
```sql
SELECT app_version, COUNT(*) FROM devices GROUP BY app_version ORDER BY app_version;
```
আর মনে রাখো দিনে মাত্র ৩০০ মেইল; জোর করে সাইন-আউট হলে প্রতিটি ফোনের জন্য একটা OTP মেইল লাগে।

---

## ১ক. TV অ্যাপের নতুন ভার্সন রিলিজ করা (২০২৬-১০-০৩ থেকে এক কমান্ডে)

TV-র রিলিজ-লাইন ফোনের থেকে আলাদা: `tv/version.properties`, GitHub Release `tv-v<name>+<code>`,
আর KV-র `tv/latest.json` (namespace `moviehouse-apk`) — `account.sourovstore.dev/tv` (ডাউনলোড) আর
`/v1/app/latest?app=tv` (TV অ্যাপের আপডেট-চেক) দুটোই এই একটা রেকর্ড পড়ে। ফোনের `app_config` /
`/download` এতে একটুও বদলায় না।

```
tv/version.properties বদলাও ─▶ main এ merge ─▶ CI: GitHub Release tv-v<name>+<code>
   ─▶ APK নামাও ─▶ python3 ops/publish_tv_release.py <apk> ─▶ TV-তে দেখো
```

1. **ভার্সন বাড়াও** — `tv/version.properties`-এ `versionCode` ১ বাড়াও, `versionName` ঠিক করো।
2. **main-এ নাও।** CI signed TV APK বানিয়ে Release `tv-v<name>+<code>`-এ `MovieHouse-TV-<name>-<code>.apk` রাখে।
3. **APK নামাও** — `gh release download tv-v<name>+<code> --repo sourov-cmd/MovieHouse-App --dir <dir>`।
4. **প্রকাশ** — `python3 ops/publish_tv_release.py <dir>/MovieHouse-TV-<name>-<code>.apk [--notes-file notes.txt]`
   এটা নিজেই: APK-র ভিতরের package/versionCode/versionName পড়ে (`ops/apkinfo.py`, SDK লাগে না) →
   `tv/version.properties`-এর সাথে মেলায় → সই মেলায় (একই keystore, SHA-256 `05ca9aac…`) →
   KV-তে `tv/MovieHouse-TV-<name>-<code>.apk` তোলে → **KV থেকেই আবার নামিয়ে sha256 মেলায়** →
   তারপরই `tv/latest.json` লেখে (এই এক লেখাতেই সব TV নতুনটা দেখে, আধা-বদলানো অবস্থা নেই) →
   শেষে `https://account.sourovstore.dev/tv` আর `/v1/app/latest?app=tv` আবার পড়ে মিলিয়ে দেখে।
   **না মিললে ফেল করে**, আর `tv/latest.json` লেখার আগে ফেল করলে TV-রা কিছুই টের পায় না।
   - `--min <code>`: TV-র নিজের গেট (`min`); এর নিচের TV অ্যাকাউন্ট API থেকে 426 পায়। না দিলে আগেরটাই থাকে।
   - `--mandatory 1`: TV-তে আপডেট বাধ্যতামূলক দেখায়। না দিলে আগেরটাই থাকে।
   - `--part-size 700000`: আগের মতো টুকরোয় তুলতে চাইলে (Worker দুটোই বোঝে; ডিফল্ট এক কী)।
   - `--dry-run`: সব যাচাই করে রেকর্ডটা দেখায়, কিছুই তোলে না। `--verify`: শুধু লাইভ অবস্থা মেলায়।
5. **টোকেন** — ফোনের মতোই `CF_API_TOKEN` (অ্যাকাউন্ট ২)। হাতে না থাকলে (যেমন Viktor-এর সেশনে)
   `CF_API_BASE` দিয়ে টোকেন-ধরা একটা লোকাল প্রক্সিতে পাঠানো যায়: `CF_API_TOKEN=proxy
   CF_API_BASE=http://127.0.0.1:8782/client/v4` — `ops/cfapi.py` এখন এটা বোঝে, তাই এই ফোল্ডারের
   সব স্ক্রিপ্ট (publish_release.py, publish_whatsnew.py সহ) ওভাবেই চলে।
6. **TV-তে দেখো** — TV অ্যাপ খুললে আপডেট কার্ড (notes সহ), আপডেটের পর ভার্সন।

---

## ২. আপডেটের লেখা বা ছবি ভুল হলে (APK ছাড়াই ঠিক করা)

`release/whatsnew.json` ঠিক করো → কমিট → `python3 ops/publish_whatsnew.py`।
ফোনগুলো পরের বার পাতাটা খুললেই নতুন লেখা দেখবে। **নতুন APK লাগবে না।**

## ৩. ব্যাকআপ

```bash
python3 ops/backup.py          # backups/<UTC সময়>/ এ সব নামায়
```
কী কী থাকে আর কীভাবে ফেরানো যায় — ঐ ফোল্ডারের `MANIFEST.md`-এ লেখা।
মাসে অন্তত একবার, আর যেকোনো বড় বদলের আগে-পরে চালানো ভালো।
সইওয়ালা প্রতিটি APK এমনিতেই GitHub Release-এ স্থায়ীভাবে থাকে।

## ৪. Worker ডিপ্লয় (এখনই দরকার নেই, কিন্তু নিয়মটা জেনে রাখা দরকার)

✅ **লাইভ কোড এখন নামানো যায়** — `GET /workers/scripts/{name}/content/v2` multipart আকারে
প্রতিটা module দেয় (পুরনো `/content` এখনো 405 দেয়, ওটাই আগে বিভ্রান্তি তৈরি করেছিল)।
তাই আর অন্ধভাবে রিপোর কোড push করার দরকার নেই: **লাইভটা নামাও → প্যাচ করো → তোলো**।
একটাই কমান্ড: `python3 ops/deploy_account_worker.py pull|check|push|versions`
(`keep_bindings` নিজেই বসায়, push-এর পর ৪টা endpoint মেপে দেখে)। হাতে করলে নিয়মগুলো:

1. `python3 ops/backup.py` (binding সহ) চালাও।
2. লাইভ আচরণ মিলিয়ে দেখো: `GET /`, `/v1/account/health`, `/v1/app/latest`, `/download`
   (`User-Agent` হেডার দিতে হবে, নইলে 403)। রিপোর কোড ঠিক এই উত্তরগুলোই দেবে কি না ভাবো।
3. আপলোডে অবশ্যই
   `keep_bindings: ["secret_text","kv_namespace","d1","plain_text"]` —
   নইলে `AUTH_SALT`, `OPS_TOKEN`, `SETUP_TOKEN` মুছে যাবে এবং
   **সব ইউজারের সেশন বাতিল হয়ে ১৫৬টা OTP মেইল লাগবে** (দিনে ৩০০-র কোটায়)।
   পুরনো নমুনা: `gateway/deploy-4k-fix.sh`।
4. ডিপ্লয়ের পর সঙ্গে সঙ্গে ঐ চারটে endpoint আবার মেপে দেখো। খারাপ হলে
   Cloudflare-এর `/versions` দিয়ে আগের version-এ ফেরানো যায়।

`mh-account`-এর binding (ফেরাতে হলে): plain_text `ADMIN_EMAILS`, `API_BASE`, `MAIL_FROM`,
`MAIL_FROM_NAME`, `PUBLIC_BASE`, `USE_ADMIN=1`, `USE_AUTH=1`, `USE_DOWNLOADS=1`;
kv `APK`; d1 `STORE`; secret `AUTH_SALT`, `OPS_TOKEN`, `SETUP_TOKEN`
(`IMPORT_TOKEN` আর লাগে না — `/v1/app/import` ২০২৬-০৯-০৯-এ বন্ধ, বাইন্ডিংটাও তুলে দেওয়ার নিয়ম);
compatibility_date `2025-04-01`। পুরো তালিকা `ops/backup.py`-র `workers.json`-এ।

## ৫. মাপজোক (D1-এ সরাসরি প্রশ্ন)

```bash
python3 -c "
import sys; sys.path.insert(0,'ops'); import cfapi, json
print(json.dumps(cfapi.d1('SELECT k,v FROM app_config ORDER BY k'), indent=1, ensure_ascii=False))"
```
কাজের কয়েকটা প্রশ্ন:
```sql
SELECT COUNT(*) FROM users;                                   -- ইউজার
SELECT app_version, COUNT(*) FROM devices GROUP BY app_version;-- কে কোন ভার্সনে
SELECT COUNT(*) FROM auth_codes WHERE created_at > (strftime('%s','now')-86400)*1000;  -- ২৪ ঘণ্টায় কত মেইল
SELECT COUNT(*) FROM sessions WHERE revoked=0 AND expires > strftime('%s','now');      -- চালু সেশন
```
`sessions.expires` সেকেন্ডে, বাকি প্রায় সব টাইমস্ট্যাম্প মিলিসেকেন্ডে — গুলিয়ে ফেলা যাবে না।

## ৬. বিল্ড (এই মেশিনে)

```bash
export JAVA_HOME=/path/to/jdk21 ANDROID_HOME=/path/to/android-sdk
gradle :app:testDebugUnitTest :app:assembleDebug --no-daemon
```
JDK **21** লাগে (17 দিয়ে AGP 8.13 চলবে না)। `local.properties`-এ `sdk.dir` থাকতে হবে।
টেস্ট রিপোর্ট `app/build/test-results/testDebugUnitTest/*.xml`, ছবি `app/build/screenshots/`।

## ৭. জরুরি অবস্থা

| সমস্যা | কী করতে হবে |
|---|---|
| আপডেটের পর অ্যাপ চালু হচ্ছে না | `app_config`-এ আগের ভার্সনের মান ফিরিয়ে দাও (`latest_version`, `apk_key`, `apk_sha256`, `apk_size`) — পুরনো APK KV-তে থেকেই যায়। ফোনগুলো পরের চেকেই আগের ভার্সন পাবে। |
| ডাউনলোড লিংক ভাঙা | `ops/publish_release.py` আবার চালাও — শেষে ও নিজেই লিংক মিলিয়ে দেখে। |
| মেইল যাচ্ছে না | Brevo-র দিনের ৩০০ শেষ কি না দেখো (ফ্রি প্ল্যান)। শেষ হলে সকালের আগে কিছু করার নেই — তাই OTP-র বদলে পাসওয়ার্ড দরকার। |
| সোর্স হারিয়ে গেছে | main + GitHub Release-এর APK দুটোই আছে; শেষ উপায়ে APK decompile (jadx) — v4-এ ঠিক এটাই করতে হয়েছিল। |

## ইউজারকে দেখানো লেখার নিয়ম (মালিকের নির্দেশ, ২০২৬-০৯-০৮)

আপডেটের পাতা ও আপডেটের নোট **আসল ইউজার পড়ে**, ডেভেলপার নয়। v5 প্রকাশের পর মালিক
নিজের ফোনে দেখে ধরেছেন: নোটটা বাংলায় ছিল আর তাতে "অ্যাডমিন লগইনের ভুল বার্তা এখন আসল
কারণ দেখায়" জাতীয় ভেতরের কথা লেখা ছিল — অ্যাপের বাকি সব পর্দা ইংরেজি, তাই ওটা বেমানান
এবং দেখলেই মনে হয় যন্ত্রে লেখা। নিয়ম এখন:

1. **ভাষা = অ্যাপের ভাষা, মানে ইংরেজি।** `strings.xml` ও সব UI ইংরেজি; নোটও ইংরেজি।
   (কোডের কমেন্ট বাংলা থাকতেই পারে — ওটা ইউজার দেখে না।)
2. **প্রতি লাইনে একটা উপকার**, বর্তমান কালে, ইউজারের ভাষায়: "choose your audio language",
   "fill the screen" — "AudioTracks.kt যোগ করা হলো" নয়।
3. **ভেতরের শব্দ নিষিদ্ধ**: admin, endpoint, fallback, D1, KV, worker, versionCode।
4. **পুরনো বাগের স্বীকারোক্তি নয়।** "আগে লগ আউট করলেও অ্যাপ চলত" লেখা যাবে না;
   লিখতে হবে কী এখন ভালো — "stronger protection for your account".
5. দুই জায়গায় একই কথা থাকতে হবে: `release/whatsnew.json` (পাতার কার্ড, ছবিসহ) আর
   D1 `app_config.release_notes` (ফাইল নামার আগে/নেট না থাকলে যা দেখায়)।
6. ছাড়ার আগে চোখে দেখে নিন:
   `gradle :app:testDebugUnitTest --tests '*WhatsNew*' -Proborazzi.test.record=true`
   → `app/build/screenshots/whatsnew_page.png` ও `whatsnew_offline.png`.

এই দুটোই APK ছাড়া বদলানো যায় — লেখা ভুল হলে নতুন রিলিজের দরকার নেই।

---

## পাসওয়ার্ড ও প্যানেল (v7, 2026-09-08)

* পাসওয়ার্ডের নিয়ম দুই জায়গায় লেখা — `gateway/account/auth.js` (`ahPwFails`) আর
  `app/.../account/PasswordRules.kt`। একটাতে হাত দিলে অন্যটাতেও দিতে হবে;
  `PasswordRulesTest` না মিললে CI আটকে দেবে।
* **প্যানেলের পাসওয়ার্ড বদলানো** (কোনো ডিপ্লয় লাগে না):
  `pbkdf2$sha256$25000$<salt hex>$<hash hex>` বানিয়ে Worker secret
  `ADMIN_PASSWORD_HASH`-এ বসান —
  `PUT /accounts/{AID}/workers/scripts/mh-account/secrets`
  `{"name":"ADMIN_PASSWORD_HASH","text":"pbkdf2$...","type":"secret_text"}`।
  প্লেইন পাসওয়ার্ড কোথাও লিখবেন না — রিপোতেও নয়, D1-তেও নয়।
* পুরনো ইউজারদের পাসওয়ার্ড বসানো বাধ্যতামূলক রাখা/তোলা: `app_config.password_required`
  (1/0)। অচেনা ফোন থেকেও মেইল ছাড়া বসাতে দিতে চাইলে: `app_config.legacy_open_set = 1`
  (নিরাপত্তার দিক থেকে সুপারিশ করি না)।
* লাগামের টেবিল `pw_guard` — কেউ আটকে গেলে সারিটা মুছে দিলেই খুলে যায়:
  `DELETE FROM pw_guard WHERE k = 'login:<email>'`।

---

## ডিভাইস স্লট ও দুই-ধাপের ফ্লো (v8, 2026-09-08)

* **কেউ "already on 3 devices" পেলে** — আগে দেখুন সারিগুলো সত্যিই আলাদা ফোন কি না:
  ```sql
  SELECT id, name, app_version, device_key, last_seen, revoked
  FROM devices WHERE user_id = (SELECT id FROM users WHERE email = '<mail>');
  ```
  একই নামের একাধিক সারি মানে পুরনো (v7 বা তার আগের) ইনস্টল। v8 অ্যাপ নিজেই স্লট
  ছাড়িয়ে নেয়; দরকার হলে হাতে ছাড়া যায় — `UPDATE devices SET revoked = 1 WHERE id = '<id>'`
  (সেশন মরে না), বা প্যানেলের ইউজার-পাতা থেকে ঐ ডিভাইসের পাশে **Remove**।
  একবারে সব ইউজারের ডুপ্লিকেট গোছানোর SQL `migrations/0004_devices_and_grants.sql`-এর
  নিচে কমেন্ট করা আছে (2026-09-08-এ চালানো হয়েছে: ১৮৫ → ১৭০)।
* **ইউজার নিজেই পারে**: সাইন-ইনের পর্দায় কোটা ভরার খবর এলে ফোনের তালিকা দেখায়,
  পাসওয়ার্ড দিয়ে একটা সরানো যায় (`POST /v1/auth/devices/release`) — মেইল লাগে না।
* **মেইলের কোটা শেষ হলে কাউকে ঢোকানো** (কোনো মেইল ছাড়াই), প্যানেল → Users:
  * *Add an account without email* — ইমেইল + পাসওয়ার্ড দিয়ে সোজা অ্যাকাউন্ট,
  * ইউজারের পাতায় *Save this password* / *Mark their email as verified*,
  * *Let them set a password with no code* (`users.otp_exempt = 1`) — ঐ ইউজার
    যেকোনো ফোন থেকে কোড ছাড়াই নিজের পাসওয়ার্ড বসাতে পারবে।
  সবটাই `admin_audit`-এ লেখা থাকে, আর পাসওয়ার্ড অডিটে `***` হয়ে যায়।
* **কোডের purpose** এখন আলাদা: সাইন-ইনের কোড (`login`) দিয়ে রিসেট (`reset`) বা
  পাসওয়ার্ড-সেট (`set`) হবে না। কোনো ফ্লোতে "wrong_code" পেলে আগে দেখুন কোনটা চাওয়া
  হয়েছিল: `SELECT purpose, created, used FROM auth_codes WHERE email = '<mail>' ORDER BY created DESC LIMIT 5;`


## CI-এর artifact স্টোরেজ (২০২৬-০৯-০৯-এ ধরা পড়েছে)

GitHub-এর ফ্রি অ্যাকাউন্টে Actions artifact-এর সীমা ৫০০ MB। ৯ সেপ্টেম্বর সেটা ভরে গিয়েছিল —
১৪৭টা debug APK (১৮.৩ MB করে, ২.৬ GB) + ৬৩টা release APK (২১০ MB)। ফল: বিল্ড ও সাইনিং ঠিকঠাক
হলেও `Upload debug APK` ধাপে `Failed to CreateArtifact: Artifact storage quota has been hit`
এসে পুরো জব লাল হয়ে যেত, আর তার পরের ধাপ — **"Keep this build forever as a release"** — চলতই না।
অর্থাৎ নতুন ভার্সন বানালে তার স্থায়ী কপিটাই থাকত না।

নিয়ম এখন:
- debug APK শুধু pull request-এ ওঠে, ৩ দিনের জন্য; main-এ ওঠে না।
- দুটো আপলোড ধাপেই `continue-on-error: true` — artifact নিয়ে গোলমাল হলেও Release ঠিকই তৈরি হবে।
- artifact কখনোই আর্কাইভ নয়। শিপ করা APK-র স্থায়ী কপি = প্রাইভেট রিপোর Release `v<name>+<code>`
  (v1.0.3+5 … v1.0.8+10 সবগুলোরই asset আছে) এবং প্রাইভেট `MovieHouse` রিপোর `apk/` ফোল্ডার।
- জায়গা আবার ভরলে পুরনো artifact মুছতে হবে:
  `GET /repos/sourov-cmd/MovieHouse-App/actions/artifacts` → `DELETE .../actions/artifacts/{id}`।
