# প্রকাশের লগ (কোন ভার্সন কখন, কী দিয়ে ফোনে গেছে)

প্রতিটি প্রকাশের পর এখানে একটা সারি যোগ করতে হবে। এই ফাইলটাই বলে দেয় কোন bytes
সত্যিই ইউজারের ফোনে গেছে — Release-এর asset নয়, কারণ rebuild হলে asset-এর bytes বদলায়।

| তারিখ (UTC) | ভার্সন | sha256 | সাইজ | min_app_version | APK-র প্রাইভেট আর্কাইভ |
|---|---|---|---|---|---|
| 2026-09-16 | 26 / 1.2.4 | `e6d712209e9d6c8ad8deed5cd49f216eaab69d0f4101ac5e7aa78f2434823d0a` | 3,945,826 | 4 (বাড়ানো হয়নি) | `sourov-cmd/MovieHouse` → `apk/MovieHouse-1.2.4-26.apk` |
| 2026-09-08 | 5 / 1.0.3 | `4dd8bc4e5ea7b60d92375818634cb04a6bce4c36021d37e4998190a225243744` | 3,642,507 | 4 (বাড়ানো হয়নি) | `sourov-cmd/MovieHouse` → `apk/MovieHouse-1.0.3-5.apk` |
| 2026-08-xx | 4 / 1.0.2 | `006dac0bc5e639eca194b41535d572189d7b2177bc3036c6e2fa16f1d7665de5` | 3,626,111 | 4 | (সোর্স push করা হয়নি — শুধু decompile করা কপি আছে) |

## v5 প্রকাশের সময় যা যা যাচাই করা হয়েছে

1. main-এর CI run #138 (`27b5a070`) সবুজ — ১১৮ টেস্ট পাস, signed APK তৈরি।
2. APK: `versionCode 5`, `versionName 1.0.3`, package `dev.sourovstore.moviehouse`,
   সইয়ের SHA-256 = `05ca9aac…f577` (মালিকের keystore) — অর্থাৎ পুরনো অ্যাপের উপরেই আপডেট বসবে।
3. dex-এর ভেতরে নতুন সব জিনিস সত্যিই আছে: `WhatsNew*` ক্লাস, `Coach*`, "Playback speed",
   `https://t.me/moviehousebdpro`, `https://facebook.com/moviehousebdpro`,
   whatsnew.json-এর raw লিংক, `MovieHouse 1.0.3`।
4. KV-তে APK তোলা হয়েছে (`current.apk`), তারপর `app_config` লেখা হয়েছে —
   `latest_version` সবার শেষে, যাতে মাঝপথে কেউ অসম্পূর্ণ কনফিগ না পায়।
5. `https://account.sourovstore.dev/download` আবার নামিয়ে sha256 মিলিয়ে দেখা হয়েছে — হুবহু মিলেছে।
6. `https://account.sourovstore.dev/v1/app/latest` → `versionCode 5, versionName 1.0.3, minVersion 4`।
7. `whatsnew.json` ও তিনটে স্ক্রিনশট anonymous ভাবে নামিয়ে দেখা হয়েছে — 200।

**যা এখনো ফোনে হাতে-কলমে দেখা দরকার** (এই মেশিনে এমুলেটর নেই, তাই এগুলো মাপা যায়নি):
আসল প্লেব্যাকে audio track বদল, playback speed, প্রথমবারের হাতের ইশারা, আর আপডেট বসার ধাপ।

## 1.0.4 (versionCode 6) — 2026-09-08, লাইভ

কমিট `07532c9d`, CI run #149 ✅, ট্যাগ `v1.0.4+6`।

| জিনিস | মান |
|---|---|
| APK | `MovieHouse-1.0.4-6.apk` |
| bytes | 3,642,507 |
| sha256 | `ace272ad1c88b22cf7895d32785aaeb6e5964482188a80fa49876611e9338a3c` |
| signing cert sha256 | `05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577` (v3/v4/v5-এর সাথে একই) |
| `min_app_version` | **4** (৫ করা হয়েছিল, সাথে সাথেই ৪-এ ফিরিয়ে আনা হয়েছে) |
| `update_mandatory` | 1 |
| প্রাইভেট আর্কাইভ | `sourov-cmd/MovieHouse` → `apk/MovieHouse-1.0.4-6.apk` (২০২৬-০৯-০৯: পাবলিক মিরর মুছে ফেলা হয়েছে) |

কী যোগ হলো: পাসওয়ার্ড দিয়ে এই ফোনে ঢোকা (`account/AppLock.kt`), তালা খোলার ও
পাসওয়ার্ড বসানোর পর্দা (`account/LockScreens.kt`), Settings → Sign-in, আর কোড
চাওয়ার স্থায়ী লাগাম (`account/CodeGuard.kt`: 60s → 2m → 4m → 8m → 15m → 24h)।

কেন সার্ভারে পাসওয়ার্ড নয়: সেশনের হ্যাশ বানাতে `AUTH_SALT` লাগে, যা একমাত্র
mh-account-এর ভেতরে আছে এবং কোথাও পড়া যায় না; আর mh-account-এর লাইভ সোর্স
Cloudflare থেকে নামানো সম্ভব নয় (multipart, প্রক্সি বডি ফেলে দেয়)। তাই ক্লায়েন্ট
নতুন সেশন বানায় না — যে সেশন ইতিমধ্যেই আছে সেটাকেই পাসওয়ার্ডের নিচে তালাবন্ধ
করে রাখে (PBKDF2-HMAC-SHA1 120,000 রাউন্ড + AES-256-GCM)। ৫ বার ভুল = তালা মুছে
যায়, তখন ইমেইলের কোডই পথ।

যাচাই (২০২৬-০৯-০৮):
1. `GET /v1/app/latest` → 6 / 1.0.4, minVersion 5, mandatory true, sha ও size উপরের সাথে মিলেছে।
2. `GET /download` যে বাইটগুলো দিল তার sha256 = বিল্ডের sha256 (হুবহু এক)।
3. APK-র ভেতরে `Set a password`, `Welcome back`, `PBKDF2WithHmacSHA1` — তিনটাই আছে।
4. পাবলিক `whatsnew.json`-এ 6-এর এন্ট্রি + `shots/v6-password.png` (100,360 B) লাইভ।
5. ইউনিট টেস্ট: পুরো স্যুট পাস, নতুন ১০টি টেস্ট আসল crypto চালায়।

ফোনেই দেখতে হবে (এখানে এমুলেটর নেই): তালা খোলা, পাসওয়ার্ড বসানো, "প্রতিবার
জিজ্ঞেস করো", আর 1.0.3 → 1.0.4 ইন-অ্যাপ আপডেট।

### ইন-অ্যাপ আপডেট সত্যিই কাজ করে — প্রমাণ
- v3, v4, v5, v6 — সবগুলোর signing cert একই (`05ca9aac…f577`), তাই Android পুরনোটার
  উপরেই নতুনটা বসায়; ডিলিট করার দরকার নেই। CI-র keystore সিক্রেট ২০২৬-০৮-৩১-এ
  তৈরি, মাঝে একবার (০৯-০৬ 17:42Z) আবার তোলা হয়েছে কিন্তু সার্টিফিকেট বদলায়নি —
  ০৯-০৬-এ বানানো v4 APK আর আজকের v6 APK-র cert হুবহু এক।
- D1 প্রমাণ: device `f2ef8df4-dc8b-4433-a57f-88b9c8313524` (Xiaomi 2312DRAABI)
  first_seen ০৯-০৭, কিন্তু v5 রিলিজের ৮ মিনিটের মধ্যে `app_version=5` — অর্থাৎ
  অ্যাপ মুছে নতুন করে বসায়নি, ভেতর থেকেই আপডেট হয়েছে (আনইনস্টল করলে device id
  বদলে যেত)।
- v4-এর manifest-এ `REQUEST_INSTALL_PACKAGES` ও FileProvider
  (`dev.sourovstore.moviehouse.updates`) আছে, আর তার আপডেট-কোড ঠিক এই ফিল্ডগুলোই
  পড়ে: `versionCode, versionName, minVersion, url, sha256, sizeBytes, notes, mandatory`।
  **এই নামগুলো কখনো বদলানো যাবে না** — বদলালে পুরনো ১১৪টা ফোন আর কোনোদিন আপডেট
  নিতে পারবে না।

`min_app_version` কেন ৪-এ রাখা হলো: `update_mandatory=1` থাকায় পুরনো ফোনে এমনিতেই
"Update required" পর্দা ওঠে, তাই সার্ভারে ৫ করে v4-এর ১১৪টা ফোনকে (গত ২৪ ঘণ্টায় ৭২টা
সক্রিয়) 426-এ শক্ত করে আটকানোর কোনো লাভ নেই — কিন্তু কারো ইনস্টল আটকে গেলে ক্ষতি
আছে। তাই সার্ভারের তালা ৪-এ, আর আপডেটের চাপ ক্লায়েন্টে।

## 1.2.4 (versionCode 26) — 2026-09-16, লাইভ (সবার জন্য, টেস্ট বিল্ড ছাড়া)

কমিট `48a230e`, CI run **35130537122** ✅, ট্যাগ `v1.2.4+26`, asset
`MovieHouse-1.2.4-26.apk` (3,945,826 B)।

1. `aapt2 dump badging` → versionCode 26 / versionName 1.2.4; `apksigner` → `05ca9aac…f577`।
2. APK-র ভেতরের `assets/mb_recipe.json` (v4, ১৮৫ শেলফ, ১৮ ট্যাব) লাইভ `/v1/mb-recipe`-র সাথে বাইট-সমান।
3. KV-তে **৮ টুকরায়** (`1.2.4-26.apk.p1 … .p8`, `apk_parts=8`) — অনুমতি-নির্ভর কলে ১ MB সীমা।
   তোলার পরে আটটাই KV থেকে **আবার নামিয়ে** জোড়া দিয়ে sha256 মেলানো হয়েছে।
4. `app_config` একটাই SQL স্টেটমেন্টে (৭ সারি) — `latest_version=26` সহ, তাই মাঝপথের অসম্পূর্ণ অবস্থা নেই।
5. `/download` আবার নামিয়ে sha256 হুবহু মিলেছে; `/v1/app/latest` → 26 / 1.2.4 / minVersion 26।
6. পাবলিক `whatsnew.json`-এ versionCode 26 (১১ পয়েন্ট) লাইভ; প্রাইভেট আর্কাইভে APK + `SHA256SUMS.txt`;
   `ci-apk` ব্রাঞ্চ মুছে দেওয়া।

**ফোনে হাতে-কলমে দেখা বাকি:** আপডেট বসার ধাপ, Clips-এর রিঅ্যাকশন ও ব্যাক-অ্যারো, Coming Soon-এর
Request বাটন, আর Hot Short TV-র ৪৪ পর্বের প্লেব্যাক (এই মেশিনে এমুলেটর নেই)।

## 1.2.22 (versionCode 44) — 2026-09-22, **টেস্ট বিল্ড** (ইউজারদের কাছে যায়নি)

PR **#30** squash-merge → কমিট `c696a06`, main-এর CI run **35779118247** ✅ (ধাপ ৬ "Unit tests"
সফল), ট্যাগ `v1.2.22+44`, asset `MovieHouse-1.2.22-44.apk` (**4,069,603 B**,
sha256 `06661276dab90d07015da4029be84f9399f4ac7034e3f80426270007d798a53b`) + `SHA256SUMS.txt`।

নিজে যা যাচাই করা হয়েছে (রিলিজ থেকে APK নামিয়ে, 2026-09-22):

1. `aapt2 dump badging` → `versionCode='44' versionName='1.2.22'`, minSdk 24 / targetSdk 36।
2. `apksigner verify --print-certs` → `05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577`
   — আগের সব রিলিজের মতোই একই সার্ট, তাই **পুরনোটার উপরেই ইন-অ্যাপ আপডেট বসবে**।
3. নামানো ফাইলের sha256 রিলিজের `SHA256SUMS.txt`-র সাথে হুবহু মিলেছে।
4. dex-এর ভিতরে এই রিলিজের নতুন স্ট্রিংগুলো আছে: `Download complete`, `Download stopped`,
   `Downloads finished`, `When a download finishes or stops` (নোটিফিকেশন চ্যানেল `mh_downloads_done`),
   `Select episodes`, `checking size…`, `Not available at `,
   `could not be started, try another language or rung`, `No downloadable files are listed…`।
   (ক্লাসের নাম R8-এ ছোট হয়ে যায়, তাই ক্লাস নাম নয় — স্ট্রিংই প্রমাণ।)
5. `assets/mb_recipe.json` APK-র ভিতরে আছে; `release/whatsnew.json`-এ versionCode 44-এর
   ৫ পয়েন্টের এন্ট্রি আছে।
6. লোকাল টেস্ট: `:app:testDebugUnitTest` → **574 টেস্ট, ০ ফেল**।

**ইউজারদের অবস্থা অপরিবর্তিত:** `https://account.sourovstore.dev/v1/app/latest` এখনো
`versionCode 26 / 1.2.4 / minVersion 26` (নিজে মাপা 2026-09-22 20:30Z) — KV, `apk_parts`,
`app_config` কোনোটাই ছোঁয়া হয়নি। মালিকের "হ্যাঁ"-র পরেই `ops/publish_release.py` চলবে।

**ফোনে হাতে-কলমে দেখা বাকি** (এই মেশিন থেকে প্রমাণ করা অসম্ভব — origin-এর content-কল
বাংলাদেশি residential IP থেকেও 406 দেয়, শুধু হ্যান্ডসেটের অ্যাপ-টোকেনেই 200): মুভি ডাউনলোড →
নোটিফিকেশন + Downloads সারি, সিরিজের E01…E08 তালিকা ও সাইজ, অডিও বদলালে `[Tamil]` ট্যাগ,
1080P ট্যাব পড়া যাচ্ছে কি না, আর শিট ভিডিওর নিচে বসছে কি না।

## 1.2.24 (versionCode 46) — 2026-09-23, **টেস্ট বিল্ড** (ইউজারদের কাছে যায়নি)

PR **#32** squash-merge → কমিট `d392a3f`, main-এর CI run **35913494754** ✅, ট্যাগ `v1.2.24+46`,
asset `MovieHouse-1.2.24-46.apk` (**4,085,991 B**,
sha256 `b04b63f2c75c59ecadd3a349522e4601c710acdc77abffc9b33b947d8d676fc0`) + `SHA256SUMS.txt`।

কী ঠিক হয়েছে ও কোন মাপ থেকে — `docs/HANDOFF.md` §২৭। এক লাইনে: **ডাউনলোড থেমে যেত আমাদের নিজের
পাঠানো `Referer`-এর কারণে** (ওই CDN Referer পেলে 429 দেয়, আর হেডার-রেজিস্ট্রি ডিস্কে সেভ হওয়ায়
একবার বিষ ঢুকলে ওই ফোল্ডারের সব ডাউনলোড মরে যেত), `perPage=50` মানে `resource` পরিবার সবসময় 400,
আর এক দরজা বাকি দরজাগুলোকে চুপ করিয়ে রাখত।

নিজে যা যাচাই করা হয়েছে (রিলিজ থেকে APK নামিয়ে, 2026-09-23 20:16Z):

1. `aapt2 dump badging` → `versionCode='46' versionName='1.2.24'`, minSdk 24 / targetSdk 36।
2. `apksigner verify --print-certs` → `05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577`
   (DN: `CN=MovieHouse, OU=SourovStore, L=Dhaka, C=BD`) — আগের সব রিলিজের মতোই, তাই ইন-অ্যাপ
   আপডেট/পাশে বসানো পুরনোটার উপরেই হবে।
3. নামানো ফাইলের sha256 রিলিজের `SHA256SUMS.txt`-র সাথে হুবহু মিলেছে।
4. dex-এ এই রিলিজের প্রমাণ: `perPage=20` **আছে**, `perPage=50` **নেই**; `hakunaymatata`,
   `aoneroom` (Referer-বাদ দেওয়ার নিয়ম), `application/dash+xml` (manifest-এর rung ডাউনলোড)।
5. লোকাল টেস্ট (JDK 21 / Gradle 9.1 / SDK 36): `:app:testDebugUnitTest` → **634 টেস্ট, ০ ফেল**
   (নতুন ৩ ফাইল, ১৪ টেস্ট)। CI-তেও Unit tests ✅ → signed release ✅।

**ইউজারদের অবস্থা অপরিবর্তিত:** `https://account.sourovstore.dev/v1/app/latest` এখনো
`versionCode 26 / 1.2.4 / minVersion 26` (নিজে মাপা 2026-09-23 20:17Z) — KV, `apk_parts`,
`app_config` কোনোটাই ছোঁয়া হয়নি, `ops/publish_release.py` চালানো হয়নি। মালিকের "হ্যাঁ"-র পরেই চলবে।

**ফোনে হাতে-কলমে দেখা বাকি** (এই মেশিন থেকে অসম্ভব — origin-এর content-কল বাংলাদেশি residential
IP থেকেও 406, শুধু হ্যান্ডসেটের অ্যাপ-টোকেনে 200): মুভি ও পর্ব সত্যিই শেষ পর্যন্ত নামে কি না,
480P সারিতে `249.8MB | 57:22`, 1080P সারি নামে কি না, আর `step=dl` diagnostics-এ তাঁর ফোনের
কোন দরজা কী উত্তর দিচ্ছে (ওটা দেখেই পরের রাউন্ডে 1080P-র সাইজও তাদের মতো দেখানো যাবে কি না বলা যাবে)।

## 1.2.23 (versionCode 45) — 2026-09-23, **টেস্ট বিল্ড** (ইউজারদের কাছে যায়নি)

PR **#31** squash-merge → কমিট `3a25dd1`, main-এর CI run **35796785131** ✅, ট্যাগ `v1.2.23+45`,
asset `MovieHouse-1.2.23-45.apk` (**4,069,603 B**,
sha256 `b59d81c0cc2145dac391a9bc080a99192f60bac8ae8b58c0cbdc3eca17436e1b`) + `SHA256SUMS.txt`
(sha256 `cff2e9f001c60b5b8f30b043cf0c6e87aacd124ba88dc06e6433c5daee75ecf2`)।

১.২.২২ টেস্ট করার পরে মালিকের ৬টি নালিশ — প্রতিটির মূল কারণ ও ফিক্স `docs/HANDOFF.md` §২৬-এ।

নিজে যা যাচাই করা হয়েছে (রিলিজ থেকে APK নামিয়ে, 2026-09-22 23:28Z):

1. `aapt2 dump badging` → `versionCode='45' versionName='1.2.23'`, minSdk 24 / targetSdk 36।
2. `apksigner verify --print-certs` → `05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577`
   (DN: `CN=MovieHouse, OU=SourovStore, L=Dhaka, C=BD`) — আগের সব রিলিজের মতোই, তাই ইন-অ্যাপ
   আপডেট পুরনোটার উপরেই বসবে।
3. নামানো ফাইলের sha256 রিলিজের `SHA256SUMS.txt`-র সাথে হুবহু মিলেছে (৪,০৬৯,৬০৩ বাইট — কাকতালীয়ভাবে
   ৪৪-এর সমান বাইট-সংখ্যা, কিন্তু **dex আলাদা**: নতুন স্ট্রিং `S%02d E%02d` ৪৫-এ আছে, ৪৪-এ নেই)।
4. dex-এ এই রিলিজের স্ট্রিং: `S%02d E%02d` (সিজন-সহ সারি), `Season `, ` seasons`, `1 season`
   (সিজন ড্রপডাউন ও তার তালিকা), `Not available at `, `checking size`, `Select language`।
5. `assets/mb_recipe.json` APK-র ভিতরে আছে; `release/whatsnew.json`-এ versionCode 45-এর
   ৫ পয়েন্টের এন্ট্রি আছে।
6. লোকাল টেস্ট: `:app:testDebugUnitTest` → **618 টেস্ট, ০ ফেল** (৫টি নতুন ফাইল)।

**ইউজারদের অবস্থা অপরিবর্তিত:** `/v1/app/latest` এখনো `versionCode 26 / 1.2.4 / minVersion 26`
(নিজে মাপা 2026-09-22 23:30Z) — KV, `apk_parts`, `app_config` ছোঁয়া হয়নি।

**ফোনে হাতে-কলমে দেখা বাকি** (এই মেশিন থেকে প্রমাণ অসম্ভব — origin-এর content-কল বাংলাদেশি
residential IP থেকেও 406, আর তাদের web door-এর `/subject/download` এখান থেকে `hasResource:false`):
480P-তে পর্বের সাইজ ও ডাউনলোড, প্রতিটি সারিতে `149.3MB | 57:22` ধরনের লাইন, অডিও বদলালে সাথে সাথেই
সাইজ/দৈর্ঘ্য, সিজন ড্রপডাউন, ছোটো পর্দার Audio/Season শিট ভিডিওর নিচে থাকা, আর অফলাইনে
Downloads-এর পোস্টার।

## 1.2.25 (versionCode 47) — 2026-09-24, **টেস্ট বিল্ড** (ইউজারদের কাছে যায়নি)

PR **#33** squash-merge → main `b998276b0f7d889a1040910006dce7c67466c86b`, PR-এর CI run
**35984944020** ✅, main-এর CI run **35986125803** ✅, ট্যাগ `v1.2.25+47`, asset
`MovieHouse-1.2.25-47.apk` (**4,085,987 B**,
sha256 `1005070232d1d3fbfa93a18487fa56282f58a1e2acc811ef9f29c66059b47b3b`) + `SHA256SUMS.txt`।

১.২.২৪ টেস্ট করার পরে মালিকের ৩টি নালিশ — মূল কারণ, মাপা প্রমাণ ও ফিক্স `docs/HANDOFF.md` §২৮-এ:
সারিতে ভুল সাইজ (listing-এর প্রতিটি এন্ট্রিতে decoy URL, তাই `resource` তালিকা বাদ পড়ত),
720P/1080P-তে সাইজ না দেখানো (DASH rung এক সাইজই বলে), আর মুভি একদমই না নামা
(`bcdn.hakunaymatata.com` ব্রাউজার-UA দেখলে **428**; Media3 1.11.0 DataSpec-এর UA-কে
factory-র UA দিয়ে ঢেকে দেয় — `DefaultHttpDataSource.makeConnection`)।

নিজে যা যাচাই করা হয়েছে (রিলিজের **হুবহু bytes** `mirror-apk.yml` দিয়ে `ci-apk` ব্রাঞ্চে এনে,
2026-09-24 10:30Z):

1. নামানো ফাইলের sha256 = CI-র নিজের হিসাব করা sha256 = উপরেরটা (৪,০৮৫,৯৮৭ বাইট) — হুবহু মিল।
2. AndroidManifest → `versionCode 47`, `versionName 1.2.25`, package `dev.sourovstore.moviehouse`,
   minSdk 24 / targetSdk 36।
3. APK Signing Block (v2) থেকে বের করা signer সার্টিফিকেটের sha256 =
   `05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577` — আগের সব রিলিজের মতোই,
   তাই ইন-অ্যাপ আপডেট পুরনো অ্যাপের উপরেই বসবে।
4. dex-এ এই রিলিজের স্ট্রিং আছে: `com.community.oneroom/50020126` (ডাউনলোডের নতুন UA),
   `subject-api/resource` ও `perPage` (catalogue কল), `hasResource`; ডাউনলোড-পথে আর কোনো
   Chrome UA নেই (বাকি যে একটাই Chrome UA আছে সেটা প্লেয়ার/SourceRace-এর, ডাউনলোডের নয়)।
5. CI: `:app:testDebugUnitTest` ধাপ সবুজ — `app/src/test`-এ এখন **649টি `@Test`**
   (নতুন `CatalogueNumbersTest`, `CatalogueRowsTest`, `DownloadUserAgentTest` সহ),
   তারপর signed release APK + signature verify ধাপও সবুজ।

**ইউজারদের অবস্থা অপরিবর্তিত:** `https://account.sourovstore.dev/v1/app/latest` এখনো
`versionCode 26 / 1.2.4 / minVersion 26` (নিজে মাপা 2026-09-24 10:31Z) — KV, `apk_parts`,
`app_config` ছোঁয়া হয়নি, `ops/publish_release.py` চালানো হয়নি। মালিকের "হ্যাঁ"-র পরেই চলবে।

**ফোনে হাতে-কলমে দেখা বাকি:** ৪৮০P/৭২০P/১০৮০P প্রতিটি সারিতে MovieBox-এর সমান সাইজ ও দৈর্ঘ্য,
মুভি সত্যিই শেষ পর্যন্ত নামে কি না, আর ডাউনলোড শেষে ফাইলটা চলে কি না।

## 1.2.26 (versionCode 48) — 2026-09-26, **টেস্ট বিল্ড** (ইউজারদের কাছে যায়নি)

PR **#36** squash-merge → main `eb39a771e4cc205854032c233ace2530847c08b4`, তারপর ছোট্ট
ফলো-আপ PR **#37** → main `c5a6ac5ccddb512fa9a9ab330f32f9c6137c5a78`। PR-এর CI run
**36197525634** ✅; main-এর প্রথম run **36201743202** ❌ (নিচে দেখো), দ্বিতীয় run
**36202762173** ✅ → ট্যাগ `v1.2.26+48`, asset `MovieHouse-1.2.26-48.apk`
(**4,085,987 B**, sha256 `dd8469be9f2b60254e3c673e5ce93927c437eb20480e10d17da3aa61bb13d826`)
+ `SHA256SUMS.txt`।

মালিকের ১.২.২৫ টেস্টের নালিশ ও তার মাপা প্রমাণ `docs/HANDOFF.md` §২৯-এ। সংক্ষেপে চারটি কাজ:

1. **Quality বদলানো যায়** — তাদের `play-info/v2` এখন আর `CloudFront-Policy` দেয় না,
   দেয় `Edge-Cache-Cookie=urlprefix=<base64url>:sign=<md5>:t=<epoch>`। ১.২.২৫-এর
   `policyFolder()` শুধু CloudFront খুঁজত, তাই DASH ম্যানিফেস্টের ফোল্ডারই বের হতো না এবং
   একটাই rung থাকত। `edgeCachePrefix()` যোগ হয়েছে; লাইভ মাপা (2026-09-25): ২০টা টাইটেলের
   ১৮টা adaptive stream দেয় — ১.২.২৫ পড়ে **০/১৮**, ১.২.২৬ পড়ে **১৭/১৮**, তার **১৫টায় ২+ rung**।
2. **বড় পর্দা থেকে Back = ছোটো পর্দা, PIP নয়** — `MainActivity.pop()` এখন একই ছবির জীবন্ত
   প্লেয়ার থাকলে নিচের Detail পাতাটাতেই নামে (`claimPage()`), আর `onUserLeaveHint` (Home কী)
   ছাড়া কোথাও PIP-এ যায় না।
3. **ভিডিও শুরুই না হলে কিছুই চলবে না** — `PlaybackHost.started` (STATE_READY-তে সত্যি হয়)
   গেট হিসেবে বসেছে, তাই শুরু হওয়ার আগে Back করলে না PIP, না ভেতরে ভেতরে শব্দ।
4. **একটাই ভাসমান জানালা** — `Pip.windowAspect()` ভিডিওর অনুপাতকে **২.০ : ১**-এ আটকায়
   (Android নিজেই ১:২.৩৯ পর্যন্ত মানে), আর App-এর ভেতরের ছোটো জানালাও ওই একই হিসাব থেকে
   মাপ নেয়। মালিকের নিজের দুই রেকর্ডিং থেকে মাপা: MovieBox **৩৬২×১৮৩ px (১.৯৮:১)**,
   ১.২.২৫ **৩৬২×১৫৫ px (২.৩৩:১)** — তাই ওদেরটার চেয়ে চ্যাপ্টা দেখাত; ৩৬২ ÷ ২.০ = **১৮১ px**,
   অর্থাৎ ১.২.২৬-এ ওদেরটার সমান (±২ px)।

main-এর প্রথম run (**36201743202**) ফেল করেছিল `HeroAutoSwipeTest > theHeroMovesOnByItself`-এ,
লগে স্ট্যাক ছাড়া শুধু `IllegalArgumentException at InlineClassHelper.kt:36`। হুবহু একই কোড
মিনিট বিশেক আগে PR-এর run-এ ও এই মেশিনে বারবার সবুজ, তাই এটা রানারের ফ্লেক। PR #37
দুটো জিনিস করেছে: (ক) `testLogging`-এ পুরো স্ট্যাক ছাপা হবে, (খ) শেলফের মনে-রাখা
স্ক্রল-পজিশন তার নিজের কার্ড-সংখ্যার মধ্যে আটকানো — ছোট হয়ে ফিরে আসা শেলফ আর নেই-এমন
পোস্টারে খুলতে চাইবে না।

নিজে যা যাচাই করা হয়েছে (2026-09-26 00:08Z, রিলিজের হুবহু bytes নামিয়ে):

1. নামানো ফাইলের sha256 = Release-এর `SHA256SUMS.txt` = উপরেরটা (৪,০৮৫,৯৮৭ বাইট) — হুবহু মিল।
2. `apksigner verify --print-certs` → signer সার্টিফিকেট sha256
   `05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577`
   (`CN=MovieHouse, OU=SourovStore … C=BD`) — আগের সব রিলিজের মতোই, তাই ইন-অ্যাপ আপডেট
   পুরনো অ্যাপের উপরেই বসবে।
3. `aapt2 dump badging` → `versionCode 48`, `versionName 1.2.26`,
   package `dev.sourovstore.moviehouse`, minSdk 24 / targetSdk 36।
4. CI ও এই মেশিন দুই জায়গাতেই `:app:testDebugUnitTest` সবুজ — **৬৬৮টি টেস্ট, ০ ফেল**
   (নতুন `OwnerRound1225Test`-এ ১৭টি, মালিকের আসল Edge-Cache কুকি ও মাপা ১৮১ px সহ)।
5. প্রাইভেট আর্কাইভ: `sourov-cmd/MovieHouse` → `apk/MovieHouse-1.2.26-48.apk`
   (commit `046af7e`), `apk/SHA256SUMS.txt`-এ একই sha256।

**ইউজারদের অবস্থা অপরিবর্তিত:** KV, `apk_parts`, `app_config` ছোঁয়া হয়নি,
`ops/publish_whatsnew.py`/`ops/publish_release.py` চালানো হয়নি। মালিকের "হ্যাঁ"-র পরেই চলবে।

**এমুলেটরে যা প্রমাণ করা যায়নি (সৎ কথা):** `ci/emulator-lab` ব্রাঞ্চের ল্যাবে ১.২.২৬ ইনস্টল
ও চালু হয় (run 36199182576, 36200652438), কিন্তু প্লেয়ার পর্যন্ত পৌঁছানো যায়নি — অ্যাপ
অ্যাকাউন্ট চায় (`Sign in or create your account`) আর রানারে কোনো মেইলবক্স নেই। তাই উপরের
৪টি দাবির প্রমাণ ইউনিট টেস্ট + লাইভ API মাপ + মালিকের ভিডিওর পিক্সেল মাপ, ফোনের স্ক্রিন নয়।
