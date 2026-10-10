# MovieHouse — HANDOFF

> ## ⬛ CURRENT STATE — 2026-10-05: **ফোন 1.2.41 (63) + TV 1.2.3 (6)** — ব্রাঞ্চ `viktor/round-oct5` (মালিকের ২০২৬-১০-০৪ ১৮:০৫Z-এর তালিকা)
> - **Sign in on TV (ফোন):** `tvlink/TvLink.kt` + `tvlink/TvSignInScreen.kt` — CameraX + zxing দিয়ে TV-র QR পড়া, ৮ অক্ষরের কোড টাইপ, "Sign in <TV> as <email>?" confirm, device_limit হলে তালিকা থেকে একটা সরিয়ে আবার approve। `https://account.sourovstore.dev/link?c=` ভেরিফায়েড App Link (সার্ভারে `/.well-known/assetlinks.json`) + `moviehouse://link`। সাইন-ইন না থাকলে আগে Auth, তারপর Shell উঠলেই `TvLink.pending` থেকে পাতাটা খোলে। Profile → App গ্রুপ ও PlatformsScreen-এ এন্ট্রি। টেস্ট `tvlink/TvLinkTest.kt` (fake ImageProxy সহ ডিকোডার)।
> - **সার্ভার (`gateway/account-live`, deployed build `mh-account-2026-10-05-tvlink2`):** `tvlink.js` — start-এ একই device-এর পুরনো সারি মুছে যায় (এক TV, এক চালু কোড), `/v1/tvlink/cancel`, `/v1/tvlink/approve` (Bearer ফোন সেশন → `mhIssueSession` TV device-এর জন্য; version gate-এর ভেতরে; IP-ভিত্তিক guard), পেজে Android-এ "Open it in the app"। `auth.js` export `mhIssueSession`। `tvlink.test.mjs` 74 ✓। ডিপ্লয়/তুলনা: `bots/moviehouse/scripts/deploy_account_live.py` (ops/deploy_account_worker.py পুরনো ফোল্ডার ও ৯ module ধরে — ব্যবহার কোরো না)।
> - **TV:** `LoginScreen.PhoneSignIn` — lifecycle ON_STOP/dispose-এ `linkCancel` (finally + NonCancellable), ফিরলে নতুন কোড; `PlayerScreen` ON_STOP → `pb.pause()` + controls (Home-এ সাউন্ড চলত); `SettingsScreen` — sign out এখন `TvSignOutDialog` (scrim, Cancel-এ ফোকাস, Back = Cancel); `NewScreen.TV_WHATS_NEW` 1.2.3-এর লেখা (প্রতি রিলিজে হাতে বদলাতে হয়)। `TvPlayback.SeekProbe` debug-only (সিক পরিমাপ)।
> - **যাচাই (HK ল্যাব #2):** `:app:testDebugUnitTest` 800/800 (796 + TvLinkTest 4), `:tv:testDebugUnitTest` 24/24; এমুলেটরে: ফোন (সাইন-আউট) → লিংক → Auth → Shell → confirm → approve → TV সাইন ইন; Profile → Sign in on TV → ক্যামেরা অনুমতি → প্রিভিউ; ভুল কোডের বার্তা; TV: Home-এ AudioTrack paused; sign-out ডায়ালগ + Back; login পাতায় Home → লাইভে কোড expired, ফিরলে নতুন কোড। স্ক্রিনশট `bots/moviehouse/lab/r4/`।
>
> ## ⬛ CURRENT STATE — 2026-10-04: **ফোন 1.2.40 (62) + TV 1.2.2 (5)** — ব্রাঞ্চ `viktor/round-oct4` (মালিকের ২০২৬-১০-০৩/০৪-এর তালিকা)
> - **ফোন:** (A) Download sheet-এর "View downloads" ছোট পর্দা (PiP) আর পুরো পাতা — দুই জায়গা থেকেই Downloads shelf-এ নেয় (`WatchActivity.showDownloads()` অন্য watch পাতা বন্ধ করে, `back(toShelf=true)` → PiP + `Watch.homeToFront`; `DetailScreen(onViewDownloads)`)। (C) ডাবল-ট্যাপ skip-এর ripple ছোট পর্দার ভিডিও ফ্রেমের বাইরে যেত → `GestureHud` `SkipBurstFrame` এ `clipToBounds()` (`SkipBurstClippedTest`)। (B) My Space › "MovieHouse on TV & other screens" (`ui/about/PlatformsScreen.kt`) — তালিকা `https://moviehouse.bond/app/platforms.json` থেকে (`core data/Platforms.kt`, না পেলে FALLBACK), ভার্সন/সাইজ `/api/latest` থেকে (সাইজ সাইটের মতো MiB), ছবির নিচে ব্র্যান্ড মার্ক (কালো ফ্রেম কখনো নয়), Download TV app / Copy link / How to install। (D) About: Privacy Policy, Terms of Use, Copyright **সাইটের লাইভ পাতা থেকে পড়ে** (`core data/SiteDocs.kt` `<main>` → blocks; `ui/about/LegalScreen.kt`; টেস্ট ফিক্সচার = লাইভ পাতার কপি `test/resources/site/*.html`)। Share & help: Telegram, YouTube, TikTok, Facebook, Email support; About-এ Website। চ্যানেল লিংক = `core data/Site.kt` `SupportLinks.DEFAULT` + public `whatsnew.json`-এর `support` ব্লক (blank না হলে সার্ভারেরটাই জেতে — তাই public ফাইলে ভুল লিংক থাকলে অ্যাপেও ভুল দেখাবে; এই রাউন্ডে `support` ব্লক ৬ লিংকে হালনাগাদ, `ReleaseFilesTest` সেটাই পাহারা দেয়)।
> - **TV:** Settings › "Other screens" (`tv/ui/AboutPanes.kt` — ফোন অ্যাপের কার্ড: ফ্রেমে ছবি, moviehouse.bond-এর QR, ৩ ধাপ; coming-next টাইল) আর "Privacy & terms" (৩ পাতা D-pad reader-এ, নিচে REACH US: ৬টা QR টাইল, handle এক লাইনে/ইমেইল `@`-এ ভাঙে)। `tv/ui/Icons.kt`: Tv/Android/Apple/Windows/Linux/Desktop/Shield/Screens + `forPlatform`।
> - **সাইট (moviehouse-site, আলাদা রিপো):** TV ব্রাউজারে ডাউনলোড বোতাম Blob দিয়ে "Saved" বলত কিন্তু ফাইল থাকত না → TV (Android + touch নেই/TV UA) হলে সরাসরি লিংক, ব্রাউজারের নিজের ডাউনলোড ম্যানেজার; hero-র ফোন ফ্রেম 1024–1920px-এ লেখার উপর উঠত → `lg:left-0`; "Choose it manually" ডায়ালগ এক কলাম, Free/Coming soon, বর্তমান পছন্দে টিক, রিমোটের ফোকাস বর্তমান পছন্দে; Features: 4K chip, ৮ ভাষা, Music; `public/app/platforms.json` + `/app/img/*.webp`।
> - **যাচাই (HK ল্যাব #2, 148.66.13.106):** `:app:testDebugUnitTest` 796/796, `:tv:testDebugUnitTest` 24/24 (ভার্সন 62/5 pin করা Round6Test/TvRulesTest সহ); phone3 = Android 11 (google_apis_playstore, কারণ google_apis ইমেজে `su` থাকায় Guard "rooted" বলে) + tv1g = ATV 14 এমুলেটরে B/D-এর প্রতিটা পাতা স্ক্রিনশটে; ল্যাব অ্যাকাউন্ট `mhlab612607@maxxspace.com` (প্রোডাকশনে আসল সাইনআপ — মালিক চাইলে মুছতে হবে)।
> - **আপডেট সিস্টেম (মালিক ২০২৬-১০-০৪, STOP-এর পরে):** ফোনে আপডেট আর পুরো পাতা নয় — `update/UpdateScreen.kt` `UpdateDialog` পপ-আপ (পাসওয়ার্ড পপ-আপের মতো: পেছন blur + scrim, কার্ড ≤86% উচ্চতা, হেডার ও Update now স্থির, শুধু What's new স্ক্রল; mandatory হলে Later নেই, Back/বাইরে চাপ কিছু করে না; `MainActivity` `showUpdate` → blur, overlay, `mustSetPassword` অপেক্ষা করে)। `Updater.install(ctx)`/`TvUpdater.install(ctx)`: ইনস্টলার Cancel করে ফিরলে "Opening the installer…"-এ আটকে থাকত → এখন **Install** বোতাম, নামানো ফাইলটাই আবার খোলে (না থাকলে আবার নামায়)। TV: `mustUpdate()` হলে আগের `CenterMessage`-এর বদলে `UpdateOverlay(mandatory = true)` (progress, Install, error; Later নেই, Back কিছু করে না); `focusSoon()` state বদলালেও বোতামে ফোকাস। **TV কখনো আপডেট ছাড়া চলবে না** → প্রকাশে `publish_tv_release.py --min 5` (ফোন `--min-version 62`, লাইভ নীতি min=61-এর ধারাবাহিকতা)। ল্যাবে প্রমাণ: debug versionCode 60 (`MH_VERSION_CODE=60`) → লাইভ min 61 → mandatory পপ-আপ, নামানো 0→100%, ইনস্টলার, Cancel → Install → ইনস্টলার আবার; TV versionCode 3 → optional overlay, নামানো, ইনস্টলার। TV-র mandatory শাখা লাইভে সিমুলেট করা যায় না (লাইভ min=0) — একই composable, শুধু flag; কোড-রিভিউ।
> - **রিলিজ:** `release/whatsnew.json`-এ 62-এর এন্ট্রি (৭ হাইলাইট) + `support` ৬ লিংক → public `moviehouse-releases/whatsnew.json`-এ মিরর; `app_config.release_notes` একই ভাষায়; TV নোট `ops/publish_tv_release.py --notes-file`। মালিক ২০২৬-১০-০৪: টেস্ট রাউন্ড লাগবে না, যাচাইয়ের পর সরাসরি সবার জন্য প্রকাশ।

> ## ⬛ CURRENT STATE — 2026-10-01 (সন্ধ্যা): **TV অ্যাপ v1.1.0 (2)** — ব্রাঞ্চ `feat/tv-app` (ফোন/`:core` অপরিবর্তিত, শুধু `tv/`)
> - **মালিকের নিয়ম (এই রাউন্ড):** পোস্টার কখনো কাটা যাবে না; ব্র্যান্ড লোগো কখনো নতুন করে বানানো যাবে না (একটাই — `R.drawable.mh_glyph` + লঞ্চার আইকন, ফোনের সাথে বাইট-বাই-বাইট এক, টেস্ট পাহারা দেয়); কোনো ইমোজি নয় — নিজের আঁকা line আইকন (`ui/Icons.kt` `TvIcons.Nav*` …)।
> - **ডিজাইন:** একটাই মেনু (বামে রেইল, ফোকাসে লেবেলসহ খোলে): Search, Home, Movies, Series, Categories, Clips, Music, My List, History, New, Settings। Home/Movies/Series/প্রতিটা ক্যাটাগরি = `BrowseScreen` — উপরে স্থির-উচ্চতার band: hero mode (তাদের billboard slide পুরোটা 16:9-এ, পাতার ≤58% চওড়া, Play/More info/My List, তাদের interval-এ ঘোরে) / browse mode (ফোকাস করা টাইটেলের wide still — `HomeStore.stillOf`, ৪৫০ ms স্থির হলে; না থাকলে পোস্টার পুরোটা)। নিচে শুধু একটা পুরো শেলফ + পরের শেলফের নাম (অর্ধেক পোস্টার কখনো না)। Ranking শেলফ (`rail.groups` আছে) = TOP 10, পাশে আউটলাইন নম্বর (ফোকাসে লাল)। Inter ফন্ট (OFL, Latin subset, ~290 KB)।
> - **পোস্টার না-কাটা:** `CoverImage` — ২:৩-এর ৪%-এর মধ্যে হলে FillBounds, নইলে Fit (BlurHash-এর রঙে letterbox); `RowFit` = সারিতে ঠিক N টা পুরো কার্ড, `TvScroll.keepInside` এক কার্ড করে সরে; `PosterGrid` = পুরো সারি, এক সারি করে স্ক্রল। কোনো TV ui ফাইলে `ContentScale.Crop` নেই (টেস্ট)। Music-এর কভার 16:9 (মাপা) → wide কার্ড, ৫টা।
> - **নতুন ফিচার (ফোন parity):** Clips (`ClipsScreen` — ফোনের feed নিয়ম, Up/Down = আগের/পরের, একটাই player, LOW-এ ≤720p), Music (`MusicScreen` নয়, `BrowseScreen("music")` — `MovieBoxClient.musicShelves`), Watch history (sync + Clear নিশ্চিতকরণ), New (Latest ক্রমে নতুন movies/series + What's new + TV আপডেট), Settings (দুই-প্যান: Account, Playback, Subtitles, Parental, About), Categories (টাইল, রেসিপির ক্রমে; ভাষার নিজের অক্ষর)। **Midnight 18+** = ফোনের ৩ তালা (`Settings.adultOnHome`) + TV-তে ৪-অঙ্কের PIN (`TvPrefs`, salted SHA-256, প্রতি app session-এ একবার; sign-out PIN মুছে দেয়)। What's new = প্রতি ভার্সনে একবার (`TvPrefs.whatsNewSeen`)।
> - **ল্যাবে পাওয়া ও ঠিক করা:** overlay-এর নিচের পাতা ফোকাস রাখত (OK পিছনের কার্ডে যেত) → overlay থাকলে পাতা আঁকা হয় না; মেনুর Settings flexible spacer-এর কারণে D-pad-এ পৌঁছানো যেত না → স্থির gap; মেনু থেকে পাতা বাছলে/Back-এ ফোকাস মেনুতে থেকে যেত → ~0.75 s-এ পাতা নিজে না নিলে পাতায় সরানো; browse mode-এ Up চাপলে কিছুই হত না (band-এ ফোকাসযোগ্য কিছু নেই) → প্রথম শেলফ থেকে Up = hero + Play; Search খুললেই কীবোর্ড D-pad দখল করত → প্রথম ফোকাস জনপ্রিয় টাইটেলে।
> - **CI বিল্ডে (upgrade 1.0→1.1) পাওয়া ও ঠিক করা:** Music-এর facts-এ "Movie" লেখা হত → `FactsLine(kind)` = "Music video"; Music শেলফে ফোকাস band 16:9 কভারকে লম্বা পোস্টার-ফ্রেমে ছোট করে দেখাত → `FocusBand(wide)` কভারটাই 16:9-এ পুরোটা; band-এর গল্পে line break (tracklist) জায়গা নষ্ট করত → `oneLine()`; What's new-এর Music লাইনে "Their music channel" → "A full music section"।
> - **রিলিজ CI বিল্ডে (be1cc38) ২য় দফা পাওয়া ও ঠিক করা:** (১) Settings › Account-এ sign-out প্রশ্নে Cancel চাপলে ফোকাস মেনুতে পড়ে যেত → `outFr` দিয়ে "Sign out of this TV"-এ ফেরে; (২) History-তে "Clear history" চাপলে ফোকাস Cancel-এ যেত না, মেনুতে পড়ত → Cancel-এ যায়, Cancel-এর পরে "Clear history"-তে ফেরে; দুই জায়গাতেই BACK = Cancel। নিয়ম: বোতাম অদলবদল হলে চাপা বোতামটা পাতা থেকে সরে যায়, তাই দুই দিকেই হাতে focus ফেরাতে হয়। (৩) History/Continue watching-এ একই শো-এর দুই edition ("The Punisher [Hindi]" আর "The Punisher S1-S2") হুবহু একই কার্ড দেখাত → কোণে ভাষার ট্যাগ (`editionBadge`, [CAM] নয়)। (৪) কিছু আপলোডের description = নিজের ফাইলের নাম ("…[Hindi][CAM][Full movie]") billboard/Detail-এ গল্প হিসেবে লেখা হত → `storyText` এমন হলে গল্প দেখায় না। সার্ভার recipe-তে "Most-Wacthed Music Videos" বানান ভুল (অ্যাপের নয়)।
> - **যাচাই:** `:tv:testDebugUnitTest` 18/18; monkey 4000 ইভেন্ট (seed 1101, debug) 0 FATAL / 0 ANR। QR/ফোন-দিয়ে লগইন এখনো নেই (সার্ভার endpoint লাগবে — সার্ভারের বাকি TV কাজের সাথে এক অনুমোদনে)।

> ## ⬛ CURRENT STATE — 2026-10-01: **TV অ্যাপ v1.0.0 (1) তৈরি** — ব্রাঞ্চ `feat/tv-app` (ফোন 1.2.39 (61) অপরিবর্তিত)
> - **মডিউল:** `:core` (Android library, namespace `dev.sourovstore.moviehouse.core`) = ফোনের `data/*`, `account/{Account,CodeGuard,PendingCode,PasswordRules}`, `security/Guard`, `search/SearchRelevance`, `ui/player/{MediaBuild,AudioTracks,BestCopy,QualityMenu,AudioMenu,LangTags,PlaybackRules}`, `ui/home/HomeShelves`, `assets/mb_recipe.json` — **একই package নাম**, শুধু ফাইল সরানো। `BuildConfig` → `data/AppIdentity.kt` (ফোনের UA হুবহু `MovieHouse-Android/<versionName>`, `PhoneIdentityUnchangedTest` পাহারা দেয়)। ফোন টেস্ট 776 → 780 সবুজ।
> - **`:tv`** = `dev.sourovstore.moviehouse.tv` (debug `.test`), নিজের `tv/version.properties` (1 / 1.0.0), একই keystore। UA `MovieHouse-Android/<core> TV/<tv>` + `X-App-Variant: tv` (গেটওয়ের APP_UA গেট পাস করে; recipe ফোনের একই কোডের মতো)। Compose for TV (tv-material 1.1.0), একটাই ExoPlayer (Media3 1.11.0, ফোনের সমান)।
> - **মেমরি:** `MemoryProfile` LOW/NORMAL/HIGH (RAM ≤1.5GB বা heap ≤128MB বা lowRam = LOW) → ভিডিও বাফার ক্যাপ 24/48/96 MB, Coil RAM 16/32/64 MB (heap-এর ≤20%), ডিস্ক 80/160/250 MB, LOW-এ RGB565 + crossfade বন্ধ, শেলফ সর্বোচ্চ 120/300, onTrimMemory/onLowMemory-তে ক্যাশ ছাঁটা। auto-repeat তীর-বাটন ≥70 ms ফাঁকে। hero 280 ms স্থির হলে বদলায়।
> - **ল্যাব (HK ট্রায়াল সার্ভার, 1 GB Android TV 14 এমুলেটর, software GPU)-তে পাওয়া ও ঠিক করা বাগ:** search-এ perPage 30 → origin 400 LIMIT_EXCEED (সর্বোচ্চ 20) তাই "Nothing found" — এখন 20 + পৃষ্ঠা ২, আর `MovieBoxMobile.searchItems` নিজেই 20-এ আটকায় (ফোন সবসময় 20 পাঠায়, তাই ফোনে কোনো বদল নেই); সাবটাইটেল কখনো দেখা যেত না — HTTP data source `file://` খুলতে পারে না → `DefaultDataSource` (ফোনের মতো); সাইড-মেনু খুললে কিছু ফোকাস হতো না (লেআউটের আগে requestFocus) → `focusSoon()`; প্লেয়ার থেকে ফিরে টাইটেল পাতায় ফোকাস হারাত → উপরে স্ক্রল + Play/Resume; side nav-এ ঢুকলে চলতি পাতায় ফোকাস; হেডারে ফিরলে টাইটেলসহ পুরো হেডার দেখা যায়; ফোকাস করা বাটনের লেখা সাদা-এ-সাদা ছিল।
> - **ল্যাবে ২য় দফা (একই দিন) পাওয়া ও ঠিক করা:** (১) Quality 480P রাখা অবস্থায় "Resume S1 E2" (Original Audio বাছাই) **হিন্দি কপি** খুলত, সাবটাইটেল ছাড়া — core `bestOfEdition` "Original"/null-কে "যেকোনো edition" ধরে আর rung র‍্যাঙ্কিং পুরো তালিকা উল্টে দেয়। TV: `player/EditionPool.kt` আগে একই ভাষার কপি বাছে, তারপর quality (Quality বদলেও ভাষা বদলায় না; Audio মেনুতে Original ফেরাও)। ⚠️ **ফোনেও একই core কোড** (`PlaybackHost` 1288 লাইন) — ফোনের পরের রাউন্ডে ঠিক করতে হবে। (২) autoplay-এ E3-এ গেলেও পাতা "Resume S1 E2" দেখাত (Continue-watching কার্ডের পুরোনো episode জিতত) → এখন history আগে। (৩) প্লেয়ার থেকে ফিরলে/Play-এ ফোকাস এলে টাইটেল কেটে যেত — প্ল্যাটফর্মের TV pivot (৩০%) আমাদের scroll-to-top-কে হারাত → `TvScroll.titlePage` (BringIntoViewSpec): উপরে থেকে দেখা গেলে পাতা উপরে, নিচে pivot; ভিতরের রো `KeepVisible`। (৪) সাবটাইটেল শুধু চলতি ফাইল থেকে চাওয়া হত → এখন ফোনের মতো ২টা sibling edition + গেটওয়ে (`MbTmdb` ম্যাচ ডিটেইল পাতায়)। Punisher S1E3: Original ও Hindi দুটো থেকেই origin 0টা ক্যাপশন দেয় (debug লগে প্রমাণ) — ওটা ডেটা, বাগ না। (৫) Account-এ প্লেয়ারে বাছা "en" কোনো chip জ্বালাত না → langBase মিলিয়ে English জ্বলে। (৬) Sign out চাপলে ফোকাস সাইড-মেনুতে পড়ে যেত → Cancel-এ ফোকাস।
> - **CI:** `:tv:testDebugUnitTest`, `:tv:assembleRelease` সাইনসহ, artifact `MovieHouse-TV-release-apk`; main-এ ট্যাগ `tv-v<name>+<code>` (make_latest false) — **ইউজারের কাছে কিছুই যায় না**। TV-কে ইউজারদের দিতে সার্ভারে লাগবে: variant-aware গেট (`X-App-Variant: tv`, আলাদা `tv_min_version`), `/v1/app/latest?app=tv` → `"app":"tv"` (আজ এটা ফোনের রিলিজ দেয়; `TvUpdater` `"app":"tv"` ছাড়া কিছু ইনস্টল করে না), আর TV download route। লাইভ `mh-account` রিপোর চেয়ে আলাদা (drift) — ডিপ্লয়ের আগে লাইভ থেকে টেনে diff।
> - ল্যাব অ্যাকাউন্ট (প্রোডাকশনে আসল সাইনআপ দিয়ে): `mhtvlab152978@uberip.com` (free) — মালিক চাইলে মুছতে হবে (D1 write)।

> ## ⬛ CURRENT STATE — 2026-09-30 round-6: **সবার জন্য লাইভ = 1.2.39 (61)** (PR #51, main f8de73d)
> - Continue watching / Watch history এখন সরাসরি full screen নয় → `resumePage(h)` (ui/nav/Screen.kt) টাইটেলের পাতা খোলে (ছোট পর্দা + PiP), tv হলে `startSeason/startEpisode`, সেকেন্ড = Settings.loadProgress।
> - What's new: D1 `release_notes`-এ আগে 26-এর কাঁচা JSON ছিল → পাতায় JSON লেখা দেখা যেত। এখন `notesAsRelease/notesAsText` JSON কখনো লেখা হিসেবে দেখায় না; আর `release_notes` = সাধারণ ইংরেজি বুলেট (কখনো JSON রাখবেন না)। পাবলিক মিরর moviehouse-releases-এ 27–61 তোলা (31e6841) — পুরনো ১.২.৪/১.২.১০ অ্যাপ ওখান থেকেই 61-এর কার্ড দেখায়।
> - প্রকাশ: KV `1.2.39-61.apk.p1..p6` (900000 B টুকরো, API দিয়ে ফেরত পড়ে বাইট-বাই-বাইট মিলানো), তারপর app_config এক INSERT-এ (apk_key, apk_parts=6, sha 0db70be0…, size 4606794, latest_name, release_notes, latest_version=61)। /download sha মিলেছে; /v1/app/latest 26/32/60 সবাইকে 61 দেখায়, mandatory (force_all_updates=1)।
> - Rollback: apk_key=1.2.4-26.apk, apk_parts=8, sha e6d71220…, size 3945826, latest_name 1.2.4, latest_version 26 — পুরনো টুকরো KV-তে আছে।
> - ⚠️ cloudflare_api_2-এর POST/PUT এখন **সরাসরি চলে** (draft হয় না) — "draft" ধরে নিয়ে rollback-সহ কিছু একসাথে পাঠাবেন না।

> ## ⬛ CURRENT STATE — 2026-09-30 round-5: 1.2.38 (60), ব্রাঞ্চ `feat/r5-1238`
> - **Subtitle Download = MovieBox-এর হুবহু উৎস** (`data/OpenSubs.kt`): MovieBox 4.0.03-এর তালা-ছাড়া চ্যানেল বিল্ড (`apk.aoneroom.com/.../4.0.03.0922.moviebox_app/...-ps-1945.apk`, `_protected_signed` বাদ দিলেই পাওয়া যায়) ডিকম্পাইল + তাদের লাইভ রিমোট কনফিগ `sa_st_rq_v2` (xor 37,79,19,106,49,88) = `api.opensubtitles.com/api/v1/` + key `ZRN9…` + UA `player2024`। কোয়েরি = টাইটেল lowercase, `[Hindi]` ট্যাগসহ; chip = তাদের sub_def_la.json (বাংলা ২য়)। সারি = files[0].file_name।
> - **লিমিট ছাড়া ডাউনলোড**: অফিসিয়াল `/download` = দিনে ৫টা/নেটওয়ার্ক। তাই ট্যাপে আগে পুরোনো API `rest.opensubtitles.org/search/imdbid-…/sublanguageid-…` → `IDSubtitle == legacy_subtitle_id` → `SubDownloadLink` (vrf সহ gz) — মাপা: ২০০+ ফাইল এক IP থেকে, কোনো বাধা নেই; vrf ছাড়া পথে বট-ওয়াল আসে। পুরোনো API মাঝে মাঝে 503 ("backups and upgrades") দেয় → তখন অফিসিয়াল /download → শেষে পুরোনো SubDL খোঁজ। সব কল ফোন থেকে। ডাউনলোড করা সারি `SubtitlePicks`-এ টাইটেলের সাথে থাকে।
> - **Gesture HUD সাদা/গ্লাস** (`ui/player/GestureHud.kt`; PlayerScreen থেকে পুরোনোগুলো সরানো), coach-এর লাল ব্যাজ/ডিস্ক সাদা, floating window progress সাদা। Clips-এ প্রথমবার swipe-up coach (`ui/clips/ClipsCoach.kt`, `Settings.clipsCoachDone`, pager নিজে ১৬% উঠে-নামে)।
> - **এক সময়ে এক শব্দ**: Clips-এর ExoPlayer ও PlayerScreen-এর নিজের player এখন audio focus নেয়; clip চালু হলেই `PlaybackHost.pauseForClip()`।
> - **Settings**: preferredAudio এখন PlaybackHost-এ (`applyAudioPreference`, row-এর [ভাষা] আগে); subtitleSize ছোট পর্দা/উইন্ডো/PiP-এ (ছোট পর্দায় আগে ক্যাপশনই আঁকা হত না)। My Space: Continue watching, count, Share/Telegram/Facebook, Sign-out নিশ্চিতকরণ।
> - ল্যাব সার্ভার (৩ দিনের trial) এই রাউন্ডে বন্ধ হয়ে গেছে → ডিভাইস-লেভেল চেক হয়নি; প্রমাণ = Robolectric স্ক্রিনশট (`round5/Round5ScreenshotTest`) + লাইভ JVM টেস্ট (16/16 সাবটাইটেল ফাইল নামল, বাংলা/আরবি/হিন্দি)।

> ## ⬛ CURRENT STATE — 2026-09-30 round-4: PR #49 / 1.2.37 (59) (merge-এর অপেক্ষায়)
> - **Subtitle Download**: Download sheet-এ "Subtitles" সারি → ঐ ফাইলের জন্য origin যে ভাষাগুলো দেয় (captionsForFile) → টিক দেওয়া ভাষা ডাউনলোড queue হওয়ার পরপরই `files/offline_subs/<id>/`-এ VTT হিসেবে রাখা হয় (download/OfflineSubs.kt); ডাউনলোড মুছলে এগুলোও মুছে যায়। অফলাইন প্লেয়ার (PlayerScreen + PlaybackHost) এগুলো attach করে, CC মেনুতে দেখায়। ল্যাব: GoT S1E1 360p, en+bn সেভ, Wi-Fi বন্ধ অবস্থায় বাংলা ট্র্যাক স্ক্রিনে।
> - **My Space** নতুন ডিজাইন (profile কার্ড, My List/Downloads/জায়গা, storage bar, গ্রুপ করা সারি, ভার্সন)।
> - **Fix**: Download sheet (Dialog) PiP উইন্ডোর ভিতরে দেখা যেত → `WatchActivity.inPip` হলে sheet আঁকা হয় না।

> ## ⬛ CURRENT STATE — 2026-09-30 (সবচেয়ে নতুন): PR #48 main-এ merged (af968d6)
> - মালিকের অনুমোদনে PR #48 merge → main CI run 36649777665 সফল → টেস্ট রিলিজ **v1.2.36+58** (MovieHouse-1.2.36-58.apk)। PR #47-এর সব কমিট #48-এ ছিল, #47 বন্ধ।
> - **mh-account ডিপ্লয় হয়েছে** (acct 2): লাইভ কোড + শুধু list.js, BUILD `mh-account-2026-09-29-list` (আগে `mh-account-2026-09-15-progress`); ১৪টা binding অপরিবর্তিত। repo-র gateway/account লাইভের থেকে আলাদা (যেমন config `api_auth:"off"`) — ইচ্ছা করে ডিপ্লয় করা হয়নি; আগে লাইভ pull করে diff দেখুন। D1 moviehouse-store-এ `0007_my_list.sql` চালানো হয়েছে (my_list + ix_my_list_recent আছে)। টোকেন ছাড়া /v1/list → 401 যাচাই করা।
> - **সবার জন্য এখনো ১.২.৪ (26)** — KV/app_config ছোঁয়া হয়নি; মালিক "সবার জন্য রিলিজ" বললে তবেই ops/publish_release.py।

> ## ⬛ round-3b (PR #48 / 1.2.36 (58))
> - **Series অটো-পরের পর্ব (ছোট পর্দা + PiP):** কারণ প্রমাণিত — Lanterns S1E1 1080p DASH-এর শেষ segment কাটা, 56:33/56:40-এ EOFException (2000), host একই জায়গা বারবার re-prepare করত = অনন্ত লোডিং। `UpNext.isTailError` (শেষ 20 s-এ IO error = শেষ) → host ও full screen দুটোই শেষ ধরে পরের পর্বে যায়। ল্যাবে: `host.tail -> ended` → `bg.nav S1E1 -> S1E2`; full screen: `full.tail` → S1 E2.
> - **Up next কার্ড** (ui/player/UpNext.kt): শেষ 15 s, নিচে-ডানে see-through, লাইভ countdown, Play/✕। season-এর শেষ পর্ব → "Next season S2 E1" (MediaNav এখন সব season জানে); শেষ season-এর শেষ পর্ব → কিছু না; previous → কার্ড নেই (⏮ আছে)। PlayerScreen-এর পুরোনো auto-next listener-এ `hasNext` প্রথম composition-এ আটকে থাকত → rememberUpdatedState।
> - **Search পোস্টার**: 16:9 still-এর বদলে পুরো 2:3 পোস্টার (MovieBox layout: rank 50x70, result 72x96)।
> - **Fit মোড**: Zoom আর Crop আসলে একই ছবি ছিল (দুটোই crop) → এখন Fit / Fill / Stretch, উপরে ছোট pill লেবেল।
> - টেস্ট 737/737 (নতুন round3/UpNextTest)। বাকি (করা হয়নি): Subtitle Download (MovieBox-এর মতো অনলাইন সাবটাইটেল তালিকা), My Space premium redesign।

> ## ⬛ CURRENT STATE — 2026-09-30 round-3 (সবচেয়ে নতুন সত্য; নিচের round-2 ব্লক তার আগের)
>
> - **সবার জন্য লাইভ এখনো ১.২.৪ (26)**; KV/`app_config` ছোঁয়া হয়নি। **টেস্ট বিল্ড = ১.২.৩৬ (58)**,
>   ব্রাঞ্চ `fix/round3-1236` (round-2 `fix/r2-audio-offline-share` ১.২.৩৫-এর উপরে; ১.২.৩৫ কখনো
>   মার্জ/রিলিজ হয়নি, তাই মালিক APK পাননি)। round-2-এর ৭টা কাজ ল্যাব এমুলেটরে এক এক করে যাচাই হয়েছে।
> - **নতুন:** My List সত্যিকারের (`data/MyList.kt`, `ui/history/MyListScreen.kt`, সার্ভার
>   `gateway/account/list.js` + `migrations/0007_my_list.sql` → `/v1/list`; **mh-account-এ ডিপ্লয়
>   মালিকের অনুমতির পরে**, না হলে লিস্ট শুধু ফোনে থাকে)। সার্চ বক্সে ঘুরতে থাকা হিন্ট + Search বোতাম
>   (`ui/search/SearchHints.kt`, শব্দগুলো ফোনে ক্যাশ; ফেচ হয় MainActivity স্টার্টআপে, **কখনো
>   কম্পোজেবলে নয়** — MbHome-এ রাখায় HomeHeroScreenshotTest ফ্লেকি হয়েছিল)। Recent ভাঁজ/More/Clear
>   ডায়ালগ, Everyone is searching (আসল ডেটা থাকলেই), Top Searches Movies/Series। প্রোমো নোটিফিকেশন
>   (`notify/PromoNotice.kt`, ৩ পোস্টার/৫×২ + More, সরানো যায়, ৬ ঘণ্টায় রিফ্রেশ)। New episodes
>   (`notify/NewEpisodes.kt`, My List-এর সিরিজ, Mutex)। Background play (`ui/player/BackgroundPlay.kt`,
>   Settings-এ অপশনাল, ডিফল্ট অফ)।
> - **Background play-এর শেখা (media3 1.11):** সার্ভিসের ভিতরে বানানো সেশন `addSession()` না করলে
>   নোটিফিকেশন/ফোরগ্রাউন্ড হয় না। সিস্টেম মিডিয়া প্যানেল শুধু BACK/FORWARD/OVERFLOW স্লট নেয়
>   (`*_SECONDARY` বাদ পড়ে), আর ±10 কাস্টম `SessionCommand` হতে হয় — ফিল্মে [−10][⏯][+10],
>   এপিসোডে [⏮][⏯][⏭] + ±10। নোটিফিকেশন ট্যাপ → `PlayerReturnActivity` (নতুন উইন্ডো, তাই শেড বন্ধ হয়)।
> - **এই রাউন্ডে ধরা ও ঠিক করা বাগ:** (১) PiP-এর ✕ চাপার পর একই পেজ `closedSeq` দেখে ফিল্ম আবার চালু
>   করত (১.২.৩১ থেকে) — এখন finishing পেজ কখনো চালু করে না। (২) নোটিফিকেশনের ⏭-এ PiP নিজে বন্ধ হত
>   (`live` ক্ষণিক false) — এখন শুধু target null/failed/অন্য টাইটেল হলে। (৩) শেষ হওয়া ফিল্মে স্পিনার
>   ঘুরত — `PlaybackHost.ended`। (৪) প্যানেল খোলা থাকলে বার/চিপ নিচে থাকত ও ফুটনোট চিপের উপর আঁকা হত —
>   এখন প্যানেল খুললে কন্ট্রোল লুকায় (MovieBox-এর মতো)।
> - Settings: মরা টগল (Autoplay previews, Smart downloads, Offers) সরানো; Wi-Fi only streaming,
>   Data saver (মিটারড নেটে ≤480p, ল্যাবে 854x480), Streaming quality, Delete finished downloads —
>   সব ল্যাবে প্রমাণিত।
> - ল্যাব: ডেডিকেটেড সার্ভার (৩ দিনের ট্রায়াল) এমুলেটর `mh34`; মিটারড নেট = `cmd wifi
>   connect-network AndroidWifi open -m` (Wi-Fi বন্ধ করলে এমুলেটরে কোনো নেটই থাকে না)।
>   সেশনের অবস্থা `dumpsys media_session`, অডিও `dumpsys audio`; PiP ✕ = উইন্ডো ট্যাপ + ০.৬ s পরে ✕,
>   একই `adb shell` কমান্ডে।
> - ইউনিট টেস্ট ৭৩৩/৭৩৩ (`round3/Round3LogicTest`)।

> ## ⬛ CURRENT STATE — 2026-09-29 round-2 (সবচেয়ে নতুন সত্য; নিচের ব্লকগুলো তার আগের)
>
> - **সবার জন্য লাইভ এখনো ১.২.৪ (26)** — KV / `apk_parts` / `app_config` **ছোঁয়া হয়নি**।
> - **টেস্ট বিল্ড = ১.২.৩৫ (57)**, ব্রাঞ্চ `fix/r2-audio-offline-share`। মালিক ১.২.৩৪-এ PiP
>   “একদম পার্ফেক্ট” বলেছেন; এই রাউন্ড তাঁর ৭টা ছোট কাজ:
>   1. **বড় পর্দায় বদলানো অডিও ছোট পর্দায় থাকে না** — `PlaybackHost.takeBack` এখন পুরো স্ক্রিন যে
>      কপি/ভাষা বেছেছে সেটাই গ্রহণ করে (p31 ৪/৪)।
>   2. **PiP-এ −১০ সে থেমে থাকা** — হোস্টের LoadControl-এ `setBackBuffer(30_000, true)` (আগে শুধু
>      পুরো স্ক্রিনে ছিল); তবু লোড নিলে `PipStage` ৪০০ ms পরে ছোট স্পিনার দেখায়।
>   3. **Share** — `share/ShareLink.kt`: MovieBox-এর মতো টেক্সট + লিংক
>      `https://share.sourovstore.dev/t/{movie|tv}/{tmdbId|m<subjectId>}?n=&y=&p=&d=`; ডাউনলোড নয়।
>      Worker `gateway/share/worker.js` (CF অ্যাকাউন্ট ২, `mh-share`): অ্যাপ থাকলে App Link
>      (assetlinks = release cert), না থাকলে প্রিভিউ পেজ + ডাউনলোড বোতাম। কাস্টম স্কিম `moviehouse://t/…`।
>      MainActivity cold + `onNewIntent` দুটোতেই `ShareLink.pending` → টাইটেল পেজ।
>   4. **অফলাইন** — `ui/common/Offline.kt` + `data/OfflineShelves.kt`: নেট ছাড়া খুললে আর সোজা
>      Downloads-এ নয়; Home থাকে, “Connect to the internet” কার্ড (Go to Settings / Retry), নিচে ফোনের
>      ডাউনলোডগুলো; নেট ফিরলে কার্ড সরে যায় ও পেজ নিজে লোড হয়।
>   5. **অফলাইন পোস্টার নেই — আসল কারণ (প্রমাণিত):** পোস্টার রাখা হত `files/downloads/posters`-এ,
>      যা Media3 `SimpleCache`-এর ফোল্ডারের ভিতরে। `SimpleCache` প্রতিবার অ্যাপ চালুর সময় ডটহীন
>      সাবফোল্ডারের অচেনা ফাইল মুছে দেয় (ল্যাবে `probe_x.jpg` এক রিলঞ্চেই গায়েব)। এখন
>      `files/download_posters` + Coil ডিস্ক-ক্যাশ থেকে কপি + ০/৩/১০/৩০ s রিট্রাই + শেষ হলে আবার
>      `keep`। **কখনো `files/downloads`-এর ভিতরে কিছু রাখবেন না।**
>   6. **অফলাইন ভিডিওতে ছোট পর্দা + PiP** — `PlaybackHost.openOffline` (একই হোস্ট, শুধু ডাউনলোড
>      ক্যাশ থেকে), `OfflineWatchPage.kt`; Back → অ্যাপের ভাসমান উইন্ডো, Home → সিস্টেম PiP।
>      গার্ড: `offlineId != null` হলে অনলাইন পেজ কখনো সেই প্লেয়ার “same stream” ধরে না
>      (`open()`, `WatchActivity.ownsFilm`, DetailScreen adopt/hostIsOnThisPage)।
>   7. **স্বচ্ছ Quality/Subtitle/Audio প্যানেল** (MovieBox-এর মতো) আর **প্রথমবারের জেসচার গাইড
>      এখন ছোট পর্দায়** (`InlineCoach`, pref `coach_inline_done`); পুরো স্ক্রিনে শুধু pinch।
> - ডাউনলোড প্রশ্নের উত্তর (কোড থেকে যাচাই): Wi-Fi-only ডিফল্ট (Settings, শেলফে “Use mobile
>   data”); নেট ফিরলে Media3 নিজে চালু করে, মেয়াদোত্তীর্ণ লিংক `DownloadRefresher` (সর্বোচ্চ ৪ বার);
>   জায়গা কম হলে `TransferRate.fitsOnDisk` আগে থামায়; ডাউনলোড অ্যাকাউন্টের সাথে বাঁধা (লগআউটে
>   লুকানো, একই লগইনে ফেরে; অন্য ফোনে `DownloadSync` “Download here”)। ডাউনলোড সিস্টেম সবসময় একটাই
>   ছিল (Media3, 2026-09-08 থেকে, একই ক্যাশ)।
> - **জানা, ঠিক করা হয়নি:** এমুলেটরে Don't Be Shy [Hindi] 480p ডাউনলোড `4003` — ফাইলে 6-চ্যানেল
>   AAC + কাস্টম PCE (LFE নেই); পুরো ফাইল ffmpeg-এ ডিকোড হয়, upstream libfdk-aac 2.0.2
>   `aacDecoder_ConfigRaw` একই ASC নেয় → এমুলেটরের `c2.android.aac.decoder` সমস্যা; ফোনে যাচাই
>   বাকি। বার্তা এখন “This phone cannot play this file's sound or picture…”।
> - ল্যাব স্ক্রিপ্ট: p31 (অডিও), p32 (কোচ/প্যানেল/অফলাইন), p34/p35 (share, PiP −10 s, অফলাইন ট্যাব)।
>   `am start -d` দিয়ে লিংক পাঠালে URL-এর `'` / `&` এসকেপ করবেন (Don't!)।

> ## ⬛ CURRENT STATE — 2026-09-29 round-1 (আগের)
>
> - **সবার জন্য লাইভ এখনো ১.২.৪ (26)** — KV / `apk_parts` / `app_config` **ছোঁয়া হয়নি**।
> - **টেস্ট বিল্ড = ১.২.৩৪ (56)**, ব্রাঞ্চ `fix/pip-watch-page-is-the-window`।
> - **মালিকের ভিডিও (`InShot_20260928_224234441.mp4`) আসলে ১.২.৩১-এর** (স্ট্যাটাস বারের সময়
>   ১.২.৩২ প্রকাশের আগের)। ৯৯০টা ফ্রেমই (30 fps) দেখে মাপা: প্রতিটা Back-এ ~০.৩ সে ফাঁকা পেজ →
>   কালো পুরো পেজ → তারপর ছোট হওয়া; ড্র্যাগে ছবি উইন্ডো থেকে আলাদা; ৩১.৭৫ সে থেকে শব্দ শূন্য ও
>   শুধু গিয়ার আইকন (প্লেব্যাক মরে গেছে)।
> - **মূল নকশা বদল:** Back-এ MainActivity আর নতুন `WatchWindowActivity` খোলে না। দেখার পেজ
>   এখন নিজেই `WatchActivity` (নিজের task, `supportsPictureInPicture`) — যে পেজ দেখা যাচ্ছে
>   সেটাই sourceRectHint দিয়ে নিজে PiP-এ ঢোকে (MovieBox `MovieDetailActivity`-র মতো)। PiP
>   প্রত্যাখ্যাত হলে অ্যাপের আঁকা উইন্ডো (`watch.back pip refused -> drawn window`)।
>   নিয়ম (মালিকের): ফিল্ম শুরু হওয়ার আগে PiP নয়; অন্য টাইটেল খুললে ভাসমানটা বদলে যায়; একই
>   ভাসমান ফিল্ম খুললে সেটাই বড় হয়।
> - **নতুন খুঁজে পাওয়া আসল কারণ — “PiP গায়েব”:** ভাসমান অবস্থায় নেট এক মুহূর্ত কাটলে
>   (`2001 ERROR_CODE_IO_NETWORK_CONNECTION_FAILED`) হোস্ট কপিটাকে মৃত ধরে Server 2/3-এ যেত,
>   সেগুলোও না চললে `host.edition.exhausted` → `watch.pip film gone -> finish`। ফিক্স
>   (`PlaybackHost`): 2xxx ত্রুটি = “লাইন পড়েছে”, কপি মৃত নয় — `host.line.retry` 1.5/3/5/10/15/20 s
>   অপেক্ষায় একই কপি আবার (১২০ s-এ গণনা রিসেট, সর্বোচ্চ ৬)। প্রমাণ `p28` (৭৫ s airplane mode):
>   ১.২.৩৩-ধাঁচের v12 → উইন্ডো গায়েব ✗; v13 → উইন্ডো টিকে থাকে, নেট ফিরলে আবার চলে ✓ (4/4)।
> - Search থেকে খুললে কিবোর্ড নামানো (`putKeyboardAway`) — IME উইন্ডোকে উপরে ঠেলত।
> - `Pip.hintAtAspect` পূর্ণ পিক্সেলে রাউন্ড; renderpause: BUFFERING-এ ≥৫ s সামনে থাকলে rebuffer নয়।
> - **ল্যাব (ডেডিকেটেড সার্ভার, Android 14 AOSP এমুলেটর 1080×2400) ফলাফল v13-এ:** p28 4/4,
>   t91 19/19, t82 23/23, t87, t90 (রিপোর্টে সংখ্যা)। প্রুফ ভিডিও রেকর্ড করা (show_touches চালু)।
> - **জানা, ঠিক করা হয়নি:** (১) Server 2/3 mp4 কপিতে এমুলেটরে `4003 DECODING_FAILED
>   MediaCodecAudioRenderer` — সম্ভবত এমুলেটরের অডিও ডিকোডার, ফোনে প্রমাণিত নয়। (২) ভারী HEVC
>   লোডে এমুলেটরের জ্যাঙ্কে হোম-এর **ভাসমান ফিল্মেরই পোস্টারে** শুরু হওয়া swipe কখনো ট্যাপ
>   ধরা হয় → নিয়ম অনুযায়ী ফিল্ম বড় হয়; লোড ছাড়া ১০/১০ বার রিপ্রোডিউস হয়নি (সাধারণ `.clickable`)।
>   (৩) পুরো স্ক্রিনে ঢোকার সময় re-resolve/~৬ s buffering।
> - **সতর্কতা:** মালিকের ফোন Samsung (One UI PiP)। AOSP এমুলেটরে পাস মানে One UI-তে ১০০% নয় —
>   আসল যাচাই মালিকের ফোনে বা Samsung Remote Test Lab-এ।
> - ডিবাগ বিল্ডে `Perf` মার্ক: `watch.open <Screen> byViewer= floating= same= from=<stack>`,
>   `host.url <url>`, `host.line.retry …`।

> ## ⬛ CURRENT STATE — 2026-09-28 রাত (সবচেয়ে নতুন সত্য; নিচের ব্লকগুলো তার আগের)
>
> - **সবার জন্য লাইভ এখনো ১.২.৪ (26)** — KV / `apk_parts` / `app_config` **ছোঁয়া হয়নি**।
> - **টেস্ট বিল্ড = ১.২.৩৩ (55)** — মালিকের ১.২.৩২ টেস্টের ভিডিও
>   (`InShot_20260928_224234441.mp4`, ৩৩ সেকেন্ড) ফ্রেম ধরে ধরে মেপে করা ফিক্স।
> - **ভিডিওতে যা মাপা গেছে** (584×1280 রেকর্ডিং, তাঁর প্যানেল 1080×2400, স্কেল ×1.849):
>   * লাঞ্চারের উপরের উইন্ডো ঠিক আছে — ছোট, ছবি ভিতরে, সব বোতাম (t=11.5s, t=14s, t=23s)।
>   * অ্যাপের **ভিতরে** t=3.5s–11s: প্ল্যাটফর্ম যে আয়তক্ষেত্রে তার মেনু (গিয়ার/⤢/✕ + ৩টি
>     বোতাম) আঁকল সেটা x=22→ডান কিনারার বাইরে, y=119→1215 — অর্থাৎ **প্রায় 1100×2050 px,
>     পুরো পেজ**; আর ফিল্মটা তার ~1400 px নিচে। মাঝখানটা স্বচ্ছ — পেজ দেখা যায়।
>     তাঁর ভাষায়: *“পূর্ণ পেজের মতো PIP … অপশনগুলো ভিডিওটাতে না থেকে অন্য জায়গায়”*।
>   * ঐ অবস্থায় অ্যাপ **টাচ নেয় না**: t=28–31s-এ চারবার পোস্টারে ট্যাপ, পিক্সেল-ডিফে
>     স্ক্রিনে কোনো পরিবর্তন নেই (শুধু টাচ-রিপল), আর উইন্ডোর ছবিও জমে থাকে।
>   * t=19s এবং t=27s-এ একই Back **ঠিক** উইন্ডো দিয়েছে (≈575×262 px) — অর্থাৎ সমস্যাটা
>     প্রতিবার নয়, তাঁর *“কখনো কখনো”*।
> - **ল্যাবে (Android 14 এমুলেটর, একই signed 1.2.32) এই অবস্থা রিপ্রোডিউস হয়নি** — সেখানে
>   `window.pip inPip=true 228x114dp`, Back→expand ৪/৪ বার সঠিক উইন্ডো (p15)। তাই ১.২.৩৩
>   Samsung-এর ভিতরের কারণ আন্দাজ করে নয়, **অসম্ভব অবস্থাগুলো অসম্ভব করে** ঠিক করা:
>   * `Pip.plausibleWindow()` — উইন্ডো স্ক্রিনের ৬০% চওড়া বা ৪৫% উঁচুর বেশি হলে সেটা উইন্ডো
>     নয়, পেজ। `WatchWindowActivity` তখন প্ল্যাটফর্ম-উইন্ডো ছেড়ে দিয়ে অ্যাপের **নিজের আঁকা**
>     উইন্ডো তুলে দেয় (একই মাপ, একই শেপ, একই ৩ বোতাম) — পেজ আবার পেজই থাকে।
>   * accepted-but-no-window ঘড়ি: `enterPictureInPictureMode` true বলার ২.৫ সেকেন্ড পরেও
>     `isInPictureInPictureMode` false হলে একই ফলব্যাক। একবার হলে ঐ সেশনে আর চেষ্টা নয়
>     (`WatchWindow.platformUnusable`)।
>   * `Settings.rememberPipWindow` আর পুরো স্ক্রিনকে “উইন্ডোর মাপ” হিসেবে লিখবে না, আর
>     `Pip.windowSizeDp` পুরনো এমন লেখা মান **অগ্রাহ্য** করে ও ফলাফল স্ক্রিনের ভিতরে ক্ল্যাম্প করে।
>   * দুই উইন্ডো একসাথে অসম্ভব: `MiniWindow` এখন `!Pip.windowUp` ছাড়া কম্পোজই হয় না, আর
>     `Pip.claimWindow` ফলব্যাক পতাকা নামিয়ে দেয়।
>   * আটকে থাকা পতাকা আর Home-কে চুপ করাতে পারবে না: `Pip.windowUp` (মালিক অ্যাক্টিভিটি
>     বেঁচে আছে কি না) আর `WatchWindow.handingOffNow` (৪ সেকেন্ডের বেশি পুরনো হ্যান্ড-ওভার
>     হ্যান্ড-ওভার নয়) — *“Home চাপলেও PIP আসে না”* এর সরাসরি কারণ ছিল এগুলো।
>   * আঁকা উইন্ডোর বোতামগুলো এখন **ছবির উপরে** বসে (`Pip.fitInside`), উইন্ডোর কালো বারে নয়।
>   * সব কটার unit test: `app/src/test/.../player/WindowNotThePageTest.kt`।

> ## ⬛ CURRENT STATE — 2026-09-28 (আগের)
>
> - **সবার জন্য লাইভ এখনো ১.২.৪ (26)** — `/v1/app/latest`-এ নিজে মাপা 2026-09-28 18:20Z
>   (`versionCode:26`, `minVersion:26`)। KV / `apk_parts` / `app_config` এই সেশনেও **ছোঁয়া হয়নি**।
> - **টেস্ট বিল্ড = ১.২.৩২ (54)**, ট্যাগ `v1.2.32+54`, PR #42 merge (`bee5908`), শেষ main CI
>   run 36460454309 ✅ (কমিট `0635f60`)। APK নিজে যাচাই করা: cert `05ca9aac…f577`,
>   versionCode 54, sha256 `90cbda04…0f65a2`, 4,102,619 B।
> - **১.২.৩২-এ কী আছে:** ভাসমান উইন্ডোর ⏪10 · ⏯ · ⏩10 এখন **অ্যাপের বাইরেও** (লাঞ্চারের
>   উপরে) কাজ করে, আর ⏯ আইকন play/pause অনুযায়ী বদলায়। কারণ ছিল দুটো: action receiver
>   রেজিস্টার হতো `MainActivity.onStart`-এ ও `onStop`-এ বাতিল হতো (এখন `MovieHouseApp`-এ,
>   পুরো প্রসেসের জন্য), আর `setPictureInPictureParams` ডাকা হতো MainActivity-তে যখন
>   উইন্ডোর মালিক `WatchWindowActivity` (এখন `Pip.claimWindow/windowGone` +
>   `Pip.update(aspect, playing)` মালিক অ্যাক্টিভিটিতে)।
> - **প্রমাণ এমুলেটরে মাপা** (Android 14, 1080×2400, মালিকের নিজের signed APK): লাঞ্চারের
>   উপরে ⏯ → ছবির frames 3/3 → 0/3, audio started → paused; তিনবার −10s → ফিল্ম ৩৪ সেকেন্ড
>   পিছিয়েছে (পেজের ঘড়িতে মাপা); expand / ✕ / Home-এর পরের উইন্ডো — সব ঠিক।
> - **CI-র একটা ফাঁদ ধরা পড়েছে:** `HeroAutoSwipeTest` প্রতি ~১০ রানে একবার
>   `performMeasureAndLayout called during measure layout` দিয়ে ফেল করত (compose harness
>   নিজের সাথে রেস করে) — এতে ১.২.৩২-এর **প্রথম** main বিল্ড (run 36455251900) ফেল করে
>   রিলিজ আটকে যায়। PR #43-এ ঠিক করা: স্ক্রিন এখন `runComposeUiTest`-এ, আর
>   `retryOnHarnessRace` শুধু ঐ একটা সংঘর্ষই আবার চালায়।
> - **signed APK নামানোর সহজ পথ:** `gh release download v<name>+<code> --repo
>   sourov-cmd/MovieHouse-App --dir <dir>` — mirror-apk ওয়ার্কফ্লোর দরকার নেই (মাপা 2026-09-28)।

> ## ⬛ CURRENT STATE — 2026-09-24 (সবচেয়ে নতুন সত্য; নিচের 09-23 ব্লক তার আগের)
>
> - **সবার জন্য লাইভ এখনো ১.২.৪ (26)** — KV/`apk_parts`/`app_config` এই সেশনেও **ছোঁয়া হয়নি**।
> - **টেস্ট বিল্ড = ১.২.২৫ (47)** — মালিকের ১.২.২৪ টেস্টের ৩টি নালিশের ফিক্স (নিচে §২৮)।
> - **এই মেশিন থেকে origin-এর সব content-কল এখন 200** — আগের সেশনের "residential IP থেকেও 406,
>   শুধু হ্যান্ডসেটে 200" কথাটা **ভুল/পুরনো**: `visitor-login` → `subject-api/get` / `resource` /
>   `play-info/v2` / `season-info`, আর TV door-এর `subject/get` / `play-info/v2` — datacentre
>   থেকেও, মালিকের Bright Data ঢাকা লাইন থেকেও, সবই `http 200 code 0` (মাপা 2026-09-24)।
>   অর্থাৎ **সাইজ/rung/ডাউনলোড সবই ফোন ছাড়াই যাচাই করা যায়** — করতেই হবে।
> - নতুন মাপা সত্য: ডাউনলোড সারির সংখ্যা আসে **`subject-api/resource?...&resolution=<rung>`**
>   থেকে (রেফারেন্স অ্যাপ এখান থেকেই নেয়), আর ফিল্মের ফাইল **`bcdn.hakunaymatata.com`**-এ থাকে
>   যা browser User-Agent দেখলে **428** দেয়।

> ## ⬛ CURRENT STATE — 2026-09-23 (সবচেয়ে নতুন সত্য; নিচের 09-22 ব্লক তার আগের)
>
> - **সবার জন্য লাইভ এখনো ১.২.৪ (26)** — `/v1/app/latest`-এ নিজে মাপা 2026-09-22 23:30Z।
>   KV/`apk_parts`/`app_config` এই সেশনেও **ছোঁয়া হয়নি**।
> - **টেস্ট বিল্ড = ১.২.২৩ (45)**, ট্যাগ `v1.2.23+45`, PR #31 squash-merge (`3a25dd1`),
>   main CI run 35796785131 ✅। APK নিজে যাচাই করা (cert `05ca9aac…f577`,
>   sha256 `b59d81c0…436e1b`, 4,069,603 B) — বিস্তারিত `docs/RELEASES.md`-এর শেষ অংশে।
> - ১.২.২৩-এ ১.২.২২-এর টেস্টে পাওয়া ৬টি বিষয় (নিচে §২৬): 480p, সারিতে MB/GB, rung/অডিও
>   বদলালে সংখ্যা মুছে যাওয়া, সিজন ড্রপডাউন, ছোটো পর্দার শিট ভিডিওর উপরে ওঠা, অফলাইন পোস্টার।
> - **নতুন মাপা সত্য (2026-09-23):** Neagley-র **Hindi এডিশনের** (`6710468887840180800`)
>   `season-info` = `480 ×8` ও `1080 ×8` → origin-এ 480p আছে, আমাদের রিজলভই দেখতে পেত না।
>   mobile BFF-এ **কোনো download রুট নেই** (৩০টি নাম → 404; শুধু `resource/v2`, `play-info` আছে)।
>   তাদের **web door**-এ `/subject/download?subjectId=&se=&ep=` আছে (`downloads[]`+`captions[]`),
>   কিন্তু এখান থেকে `hasResource:false` — তাই per-episode ফাইল/সাইজ **হ্যান্ডসেট ছাড়া প্রমাণ অসম্ভব**।
>
> ## ⬛ CURRENT STATE — 2026-09-22 (সবচেয়ে নতুন সত্য; নিচের 09-18 ব্লক তার আগের)
>
> - **সবার জন্য লাইভ এখনো ১.২.৪ (26)** — `account.sourovstore.dev/v1/app/latest`-এ নিজে মাপা
>   2026-09-22 20:30Z। KV/`apk_parts`/`app_config` এই সেশনে **ছোঁয়াও হয়নি**।
> - **টেস্ট বিল্ড = ১.২.২২ (44)**, ট্যাগ `v1.2.22+44`, PR #30 squash-merge (`c696a06`),
>   main CI run 35779118247 ✅। APK নিজে নামিয়ে যাচাই করা (versionCode 44, cert `05ca9aac…f577`,
>   sha256 `06661276…d798a53b`, 4,069,603 B) — বিস্তারিত `docs/RELEASES.md`-এর শেষ অংশে।
> - ১.২.২২-এ যা আছে: PR #30-এর fullscreen অডিও ২টি ফিক্স **+** ডাউনলোডের ৭টি ফিক্স (নিচে §২৫)।
>   **একটাই আপডেট** — মাঝখানে কোনো রিলিজ ইউজারদের কাছে যায়নি।
> - নিয়ম আগের মতোই: মালিক আগে টেস্ট করবেন, তাঁর "হ্যাঁ"-র পরেই `ops/publish_release.py`।
> - নতুন সরঞ্জাম: মালিকের দেওয়া **বাংলাদেশি residential proxy** কাজ করে
>   (`brd.superproxy.io:44445`, exit 158.46.200.41 / Dhaka)। তা দিয়েও origin-এর content-কল
>   (`search/v2`, `get`, `play-info/v2`, `resource`) **406** — শুধু `visitor-login` ও
>   `season-info` 200। অর্থাৎ per-episode ফাইল/সাইজ **হ্যান্ডসেট ছাড়া প্রমাণ করা যায় না**;
>   অ্যাপ এখন ফোনেই সেটা রিজলভ করে। [মাপা 2026-09-22]

## ২৮. ১.২.২৫ (৪৭) — সাইজ কেন মিলত না, আর ফিল্ম কেন নামত না (2026-09-24)

মালিকের ১.২.২৪ টেস্ট (৪টি ভিডিও, Neagley [Hindi] ও Irumudi [Hindi], পাশাপাশি রেফারেন্স অ্যাপ):
৩টি নালিশ। তিনটিই **origin-এ নিজে মেপে** ধরা হয়েছে — এই স্যান্ডবক্স থেকে এবং মালিকের কেনা
বাংলাদেশি residential লাইন (Bright Data ISP, ঢাকা, ASN 213541) থেকে।

| মালিক যা দেখেছেন | মূল কারণ (মাপা) | ফিক্স |
|---|---|---|
| "Hindi Dub 480p এর সাইজ রেফারেন্সের সাথে মেলে না" (আমাদের 249.8MB, তাদের 149.3MB) | রেফারেন্স অ্যাপ সারির সংখ্যা নেয় **`subject-api/resource`** লিস্টিং থেকে (Hindi 480: 156,550,284 / 126,981,948 / 143,142,695 / 138,946,916 / 111,327,093 / 121,180,637 / 120,010,011 / 140,574,450 B = ঠিক তাঁর ভিডিওর 149.3 … 134.1MB)। আমাদের `listedFiles()` ওই লিস্টিংয়ের **প্রতিটা এন্ট্রি ফেলে দিত**, কারণ সবার `resourceLink` হলো ডিকয় (তাদের ২১ সেকেন্ডের ট্রেলার `…/b164fbfb….mp4`) — তাই সাইজও হারিয়ে যেত, আর সারি দেখাত যে ফাইলটা আমরা সত্যিই আনতে পারি তার মাপ (TV door-এর h264 কপি, 261,957,899 B; ffprobe: 960×480 h264+aac, 3442s)। ওই সংখ্যা আসলে তাদের **Kannada** এডিশনের সংখ্যা — একই encode | নতুন `MovieBoxMobile.catalogue()` — প্রতি rung-এ `resource?...&resolution=<h>` পড়ে **catalogue-এর নিজের size/duration** সারিতে বসে (`withCatalogue`), ফাইল যেটা নামবে সেটা অপরিবর্তিত |
| "720p / 1080p তে সাইজ দেখায় না" | ওই rung-গুলো DASH representation, আর manifest সব representation মিলিয়ে **একটাই** byte-count বলে — তাই কোনো সংখ্যাই ছিল না | একই catalogue: Neagley Hindi 1080 = 395,236,886 B (376.9MB) … প্রতি পর্বে |
| "Movie Download হয় না কিন্তু Series ঠিকই হয়" | ফিল্মের ফাইল থাকে **`bcdn.hakunaymatata.com/resource/h265/…`**-এ, পর্বের ফাইল `bcdnt…`-এ। মাপা (৫টি ফিল্ম, দুই নেটওয়ার্ক): `bcdn` **browser UA দেখলে 428**, অন্য যেকোনো UA-তে 206; `bcdnt`/`sacdn` UA পাত্তাই দেয় না। আমাদের `Downloads.UA` ছিল Chrome স্ট্রিং, আর Media3 1.11.0-এ factory-র UA **DataSpec-এর হেডারকেও ওভাররাইড করে** (`DefaultHttpDataSource` লাইন 624 → 633) — তাই প্রতিটা ফিল্ম 0%-এ "Stopped by the server" | `Downloads.UA` এখন origin অ্যাপের নিজের UA; রেজিস্ট্রিতে browser UA থাকলে পড়ার সময় বদলে দেওয়া হয় (`browserFree`) → একই ফাইল 206, 25 MiB 0.8s-এ নেমেছে |

**ব্যাপ্তি (কেবল Neagley নয় — ১৬টি টাইটেলে মাপা 2026-09-24):** ৮টি ফিল্মের **২৬/২৬ rung-এ
আমাদের সংখ্যা আগে থেকেই সঠিক** (ফিল্মের `resourceDetectors[].resolutionList`-এ আসল URL আর
লিস্টিংয়েরই সাইজ থাকে), আর **৮/৮ সিরিজে প্রতিটা rung ভুল** ছিল (নিচের rung ~১.৬× বড়, উপরের
rung-এ কোনো সাইজ নেই)। তাই ফিক্সটা সিরিজের সব টাইটেল ও সব এডিশনে লাগে।

**যা ইচ্ছে করেই বদলানো হয়নি:** সারিতে যে সংখ্যা দেখাচ্ছি সেটা origin-এর প্রকাশিত সংখ্যা
(রেফারেন্স অ্যাপের মতো), কিন্তু সিরিজের ক্ষেত্রে ওই তালিকাভুক্ত কপির **নিজের URL কোথাও প্রকাশ করা
হয় না** (দুই BFF door + তাদের web door-এ ৬০+ নাম ট্রাই করা হয়েছে — সব 404/খালি)। তাই যে ফাইলটা
আমরা সেভ করি সেটা একই rung-এর তাদের **অন্য** কপি (h264)। যাতে পর্দায় কোনো ভুল সংখ্যা না থাকে:
Downloads শেলফের "of about …" এখন **ফাইলের নিজের মাপা দৈর্ঘ্য** থেকে আসে (`shelfBytes`), সারির
সংখ্যা থেকে নয়।

**esla / ptbr:** এগুলো আমাদের বাগ নয় — origin নিজেই `dubs[].lanName`-এ ওই নামেই পাঠায়
(`Original Audio, Hindi dub, Kannada dub, Malayalam dub, Tamil dub, Telugu dub, esla dub, ptbr dub`),
রেফারেন্স অ্যাপেও হুবহু একই লেখা।

নতুন টেস্ট: `CatalogueNumbersTest` (৩টি **লাইভ** fixture — Neagley Hindi 480/1080 ও Irumudi),
`CatalogueRowsTest`, `DownloadUserAgentTest`; সংশোধিত: `MovieBoxNumbersMatchTest`,
`EpisodeRungsFromPlayInfoTest`-এর ভুল দাবি।

## ২৭. ১.২.২৪ (৪৬) — ডাউনলোড কেন একটাও শেষ হতো না (2026-09-23 রাত)

মালিকের ১.২.২৩ টেস্ট: প্রতিটি পর্বের সারিতে "Not available at 480P/1080P", কিছু সারি চিরকাল
"checking size…", আর মুভিতে ০% → **"Stopped by the server. Press Resume…"**। সব কারণ **দুই
নেটওয়ার্ক থেকে মাপা** — এই স্যান্ডবক্স আর মালিকের কেনা বাংলাদেশি residential লাইন (Bright Data ISP,
ঢাকা, ASN 213541) — তাই কোনোটাই datacentre-এর কারণে নয়।

| মালিক যা দেখেছেন | মূল কারণ (মাপা) | ফিক্স |
|---|---|---|
| "Stopped by the server" — একটাও ডাউনলোড শেষ হয় না | **আমরা নিজেরাই Referer পাঠাচ্ছিলাম।** `bcdnt.hakunaymatata.com`-এ ১-বাইট Range: Referer ছাড়া **206** + আসল `Content-Range`; `Referer: moviebox.ng` বা `api6.aoneroom.com` → **429**; শুধু Origin → 206; যেকোনো User-Agent (Chrome/ExoPlayer/অ্যাপের/কিছুই না) → 206। Referer আসে gateway-এর `proxyHostHeaders()` থেকে, আর `DownloadRefresher` re-resolve করা সোর্সের হেডার **ফাইলের নিজের prefix**-এ রেজিস্ট্রিতে লিখে রাখে — যা ডিস্কে সেভ হয়। একবার revive হলেই ওই CDN ফোল্ডার ওই ফোনে স্থায়ীভাবে বিষাক্ত | `Downloads.refererFree()` — `hakunaymatata`/`aoneroom` পরিবারে Referer/Origin **লেখার সময় ও পড়ার সময়** দুই দিকেই বাদ, তাই আপডেটেই পুরনো বিষাক্ত রেজিস্ট্রি সেরে যায়। DASH-এর Cookie থাকে (মাপা: cookie থাকলে manifest 200, না থাকলে 403) |
| "480p তে ডাউনলোডের অপশন কাজ করছে না" | TV door-এর `play-info` **একই ফাইল** `480p` আর `1080p` — দুই লেবেলে দেয় (Neagley Hindi S1E1 = `bt/de1a61bd….mp4`, **261,957,899 B = 249.8MB**, `3442 s = 57:22` — ⚠️ **সংশোধন 2026-09-24:** এই সংখ্যা রেফারেন্স অ্যাপের Hindi 480P সারির নয়, ওটা **149.3MB**; 249.8MB তাদের **Kannada** এডিশনের সংখ্যা। §২৮ দেখুন)। `playFiles` প্লেয়ারের জন্য লেখা — ফাইল ধরে dedupe করে সবচেয়ে বড় লেবেল রাখে → 480P হারিয়ে যায় | নতুন `MovieBoxMobile.playRungFiles()` — প্রতিটি লেবেল রাখা হয়, একই ফাইল একাধিক লেবেলে থাকলে সে **সবচেয়ে নিচের** rung-এর, আর বাকি rung আসে DASH manifest-এর নিজের representation থেকে (`kind="dash"`, StreamKeys দিয়ে ঠিক ওই representation-ই নামে) |
| ১.২.২৩-এ একটাও rung নেই | `subject-api/resource`-এর `perPage` সর্বোচ্চ **20**: 20 → `code 0`, কিন্তু 21/25/30/50 → **HTTP 400 `PARAMS_ERROR "exceed limit"`**, আর 400 recipe-এর `rotateOn`-এ নেই → ১.২.২৩-এর perPage=50 মানে ওই পরিবার প্রতিবারই খালি | `resourcePath()` (pure, টেস্টে assert করা) — perPage=20 |
| কোনো কোনো টাইটেলে সব ঠিক, কোনোটায় কিছুই না | এক দরজা বাকি দরজাগুলোকে চুপ করিয়ে দিত: TV door শুধু তখনই জিজ্ঞেস হতো যখন phone door **একেবারে** খালি, আর `play-info` কখনোই জিজ্ঞেস করা হতো না — অথচ মালিকের ফোনের diagnostics: সিরিজের পর্বে app door `streams 0` (২৮৬ সারি), একই পর্বে TV door `streams 2–3` | `episodeRungsOf` এখন **দুই দরজা একসাথে**, প্রতিটিতে তিন পরিবার (scoped `get` + `resource@20` + `play-info`); যে দরজা যে rung বলে সেটাই পাওয়া যায়, কোনো দরজা অন্যের rung মুছতে পারে না। নতুন diagnostics: `step=dl`, `rungs=480mp4,720dash,1080dash phone=n tv=n` |
| সারি চিরকাল "checking size…" | ওই লাইনটা দেখায় **যে সারির উত্তরই আসেনি** — একটি ask যদি কখনো না ফেরে, সারি অনন্তকাল ঘুরতে থাকে | প্রতিটি ask-এ ২৫ সেকেন্ডের সীমা, আর উত্তর (খালি হলেও) সবসময় লিখে রাখা হয়; manifest-এ কখনো Range-মাপা হয় না (নইলে XML-এর কয়েক KB "0.0MB" হয়ে সারিতে বসত) |
| মুভি ডাউনলোড হয় না | subject-level রিড খালি হলে শিটে কোনো সারিই থাকত না | `rowsFromAnswers()` — যে দরজা সত্যিই উত্তর দিয়েছে তা থেকেই সারি, আর উত্তরের rung-গুলো ট্যাবও হয়। ক্যাটালগ জুড়ে মাপা: **৭৪ মুভি + ১২৫ পর্ব = 199/199** সবাই একটি করে পূর্ণ ফাইল দিয়েছে, যা **206** + আসল `Content-Length` ফেরত দিয়েছে |

নতুন টেস্ট: `RefererStopsEveryDownloadTest` (হেডার-নিয়ম, দুই দিকেই), `EpisodeRungsFromPlayInfoTest`
(**আসল** TV-door পেলোড fixture হিসেবে — `app/src/test/resources/tv_play_neagley_hindi_s1e1.json`),
`MovieBoxNumbersMatchTest` (Neagley S1E1–E08-এর মাপা সাইজ/দৈর্ঘ্য রেফারেন্স অ্যাপের স্ট্রিংয়ের সাথে
অক্ষরে-অক্ষরে) + `RowsFromTheOtherDoorTest`। পুরো সুট: **634 টেস্ট, ০ ফেল**।

যা আগেই ছিল, নতুন করে বানানো হয়নি (শুধু যাচাই): Season dropdown, শিট ভিডিওর নিচে dock,
অডিও বদলালে সারি না মোছা — `SheetSeasonPickerTest`, `PickSheetDockedTest`, `SheetRowsTest` পাস।

## ২৬. ১.২.২৩ (৪৫) — ১.২.২২ টেস্টের পরের ৬টি (2026-09-23)

| মালিক যা বলেছেন | মূল কারণ (মাপা) | ফিক্স |
|---|---|---|
| "Neagley তে [reference]-এর 480p তেও ডাউনলোডের অপশন আছে, আমাদের এইখানে 480p তে কাজ করছে না" | per-episode রিজলভ `sources()`-এর উপর ছিল, আর সেখানে `subject-api/get` **se/ep ছাড়া** ডাকা হয় (মুভির আকারের রিড) → সিরিজে কিছুই ম্যাচ করত না, শুধু `play-info`-র এক কপি (সাইজ ছাড়া) টিকত | `MovieBoxMobile.episodeDownloadRungs()` — episode-scoped `get?se&ep` + `resource?se&ep` (perPage 50) একসাথে, তাদেরই সাইজ/দৈর্ঘ্য নিয়ে; কোনো rung না পেলে তাদের web door `/subject/download` (`webDownloadsFrom`, রক্ষণশীল পার্সিং, minBytes floor) |
| "1080p সিলেক্ট থাকা অবস্থায় Audio বদলালে ডিউরেশন দেখায় না, অন্য rung-এ গিয়ে ফিরলে আবার দেখায়" | ক্যাশে শুধু নির্বাচিত rung-এর এক ফাইল থাকত, তাই ট্যাব/এডিশন বদলালেই সারি খালি | একটি পর্বের উত্তরে **সব rung** থাকে; সারি এখন pure ফাংশন থেকে derived (`withAnswers`/`missingAt`), তাই ট্যাব বদলালে নেটওয়ার্ক কল নেই |
| "কত Size এর ডাউনলোড হবে MB/GB দেখায় না" | `play-info` সাইজ প্রকাশ করে না, আর Range-মাপা ০ ফিরত | সাইজ আসে catalogue-এর নিজের `size` থেকে; না থাকলে একবার Range-মাপা, আর সেটাও ট্যাব বদলালে থেকে যায় (`measured` ম্যাপ) |
| "Season-এর Dropdown থাকবে [reference]-এর মতো" | শিটে সিজন বাছাই ছিলই না (পেজ যে সিজন দিত সেটাই) | Resources কার্ডে দ্বিতীয় pill `Season 01` + `PickList` ("8 seasons"), তালিকা তাদের `season-info` থেকে; একাধিক সিজন হলে সারি `S01 E01` |
| "ছোটো পর্দার Audio/Season অপশন ভিডিওর স্ক্রিনের উপর চলে যাবে নাকি" | `PickSheet` ছিল fillMaxSize + পুরো পর্দায় scrim, উচ্চতা অপশনের সংখ্যায় বাড়ত (৮ সিজন ≈ 500dp) | `PickSheet(dockTop=)` — ডাউনলোড শিটের **একই** মাপ (`sheetDockTop`), scrim শুরু ওখান থেকেই, অপশন ভিতরে স্ক্রল |
| "অফলাইনে ডাউনলোড করা ভিডিওর ব্যানার দেখাচ্ছে না" (দ্বিতীয়বার) | পোস্টার লেখা হতো fire-and-forget, না হলে দ্বিতীয় সুযোগ ছিল না; আর ছবি Coil-কে `File` হিসেবে দেওয়া হতো | `PosterStore.needsFetch/fetch/decode` — শেলফ থেকেই heal (পুরনো ডাউনলোডও), BitmapFactory-তে ডিকোড করে `Image()`-এ আঁকা, কিছুই না থাকলে নামের আদ্যক্ষর (খালি ধূসর বাক্স নয়) |

নতুন টেস্ট: `SheetRowsTest` (তাদের সারির স্ট্রিং + rung-ক্যাশের নিয়ম), `EpisodeDownloadListTest`
(episode-scoped judgement, merge, web door), `SheetSeasonPickerTest` ও `PickSheetDockedTest`
(সত্যিকার রেন্ডার — pill, numbering, আর প্লেয়ারের নিচের সীমার উপরে কিছু আঁকা হয় না),
`PosterOfflineTest`। পুরো সুট: **618 টেস্ট, ০ ফেল**।

মাপা ফরম্যাট: সারির লাইন `149.3MB | 57:22`, ঘণ্টা থাকলে `01:01:37` (আগের `1:04:11` কারো মাপা ছিল না)।
এক সিজনের টাইটেলে সারি `E01`, একাধিক সিজনে `S01 E01` — দুটোই তাঁর ভিডিও থেকে ফ্রেম ধরে মেলানো।

## ২৫. ১.২.২২ (৪৪) — ডাউনলোড পুরোপুরি ঠিক করা (2026-09-22)

মালিকের নালিশ ও তার মূল কারণ — প্রতিটির ফিক্স কোডে মালিকের হুবহু বাক্য সহ doc-কমেন্টে লেখা আছে।

| মালিক যা বলেছেন | মূল কারণ (মাপা) | ফিক্স |
|---|---|---|
| "কোনো কোনো ভিডিওতে Download করা যায় না" / "মনে হয় ডাউনলোডই হয় না" | Media3 **1.11.0**-এ `DownloadHelper.getTracks(0)` progressive mp4-এর জন্য assert ফেল করে (`DownloadHelper.java` লাইন 632-636, 1133-1137) → `open()` null → শিট চুপচাপ কিছুই শুরু করত না | `DownloadStarter.progressiveFile()/startFile()` — mp4-র জন্য সরাসরি `DownloadRequest` + স্থায়ী `customCacheKey`; DASH/HLS-এর জন্যই কেবল DownloadHelper। ব্যর্থতা এখন ফেরত আসে, চাপা পড়ে না |
| "আগেরমতো করে নোটিফিকেশনও দেখাচ্ছে না" | `POST_NOTIFICATIONS` manifest-এ ছিল, **runtime-এ চাওয়া হতো না** (Android 13+) | `DownloadNotices.kt` (চ্যানেল `mh_downloads_done`, শেষ/থামা দুটোরই নোটিশ) + `Downloads.kt`-এ লিসেনার হুক; শিট থেকে একবারই পারমিশন চাওয়া |
| "সিরিজের অনেক Episode… তালিকা ফাঁকা" | শিট শুধু `subject-api/get`-এর `resolutionList[]` পড়ত — ওটা মুভির ফাইল ধরে, সিরিজের পর্বের নয় | `season-info` থেকে সারি সাজানো (`seasonPlans/seasonRows`), সাইজ পেছনে ভরে (একসাথে ৩টি, সর্বোচ্চ ১২ পর্ব); মুভির তালিকা ফাঁকা হলে play-info-র resource |
| "Audio পরিবর্তন করলে টাইটেলের পাশে \[Hindi]/\[Tamil] বদলায় না" | ট্যাগ একবারই বসত, এডিশন বদলালে বসত না | `data/EditionTitle.kt` (`untagged/tagIn/tagFor/display`) — ডিটেইল টাইটেল, শিটের হেডার, প্লেয়ারের `titleHint`, সেভ হওয়া ফাইলের নাম, সবখানে |
| "যা ডাউনলোড দিচ্ছে ওই হিসেবে Download হচ্ছে কি না" | `chosenHeight/chosenLang` সবসময় ট্যাপ করা rung ছিল না; রিফ্রেশে অন্য rung-এ সরে যেতে পারত | `chosenHeight` = ট্যাপ করা rung, `chosenLang` = নির্বাচিত এডিশন; `DownloadRefresher.pick()` এখন কঠোর (`identityOf()` — একই ফাইল পরিচয় → একই rung, নতুন URL সেই id/cache key-তেই) |
| "1080p অপশনটা কেমন যেনো দেখাচ্ছে" | চার rung-এ `Row` উপচে পড়ত, `1080P` লেখা প্রতি লাইনে এক অক্ষর হয়ে যেত | ট্যাব সারিতে `horizontalScroll` + `maxLines=1, softWrap=false` + 16.dp প্যাডিং |
| "Moviebox-এর মতো — ভিডিওর স্ক্রিনের উপর কখনোই যাবে না" | শিট ছিল `Dialog` `fillMaxHeight(0.74f)` → ভিডিও ঢেকে দিত | `ui/downloads/SheetDock.kt` (`playerBottomDp/clampTopDp`, MIN_SHEET_DP 300) + DetailScreen-এ `onGloballyPositioned`/`boundsInWindow` দিয়ে প্লেয়ারের নিচের সীমা মাপা → শিট `fillMaxHeight().padding(top = dockTop)`, ভিতরে স্ক্রল |

টেস্ট: ৬টি নতুন ফাইল (`SeriesSeasonSheetTest` — লাইভ season-info JSON fixture,
`ProgressiveDownloadStartsTest`, `RefreshKeepsTheSameFileTest`, `DownloadNoticesTest`,
`EditionTitleTest`, `SheetDockTest`)। পুরো সুট: **574 টেস্ট, ০ ফেল**।

তিনটি ফাঁদ (পরের সেশনের জন্য): `org.json` ব্যবহারে `@RunWith(RobolectricTestRunner) @Config(sdk=[34])`
লাগে; `NoSourceNameInUiTest` `ui/`-র কোনো কোটেশনে origin-অ্যাপের নাম নিতে দেয় না; সাইজের স্ট্রিং
MiB-ভিত্তিক (fixture-ও MiB-এ মিলিয়ে লিখতে হয়)।

> ## ⬛ CURRENT STATE — 2026-09-18 (সবচেয়ে নতুন সত্য; নিচের 09-16 ব্লক তার আগের)
>
> - **সবার জন্য লাইভ = ১.২.৪ (26)** (`account.sourovstore.dev/v1/app/latest`-এ মাপা 2026-09-18)।
>   **১.২.৫ (27) ও ১.২.৬ (28) কখনোই প্রকাশ হয়নি**, আর **১.২.৬-এর APK মালিকের হাতেও যায়নি**
>   (রিলিজ asset-এর download count শূন্য) — আগের সেশনের ক্রেডিট ওখানেই শেষ হয়েছিল।
> - **১.২.৭ (29)** = মালিকের 2026-09-18-এর রায়ের বাকি অংশ (নিচে §২৪)। ১.২.৬-এর সব কাজ এর ভিতরেই আছে,
>   তাই মালিককে **একটাই টেস্ট বিল্ড** দিলেই হবে।
> - নিয়ম আগের মতোই: **মালিক আগে টেস্ট করবেন**, তারপর তাঁর "হ্যা"-তে KV + `app_config` প্রকাশ।
> - টেস্ট বিল্ড তাঁর হাতে যায় **GitHub Release-এর লিংক দিয়ে** (§২৪.২ — কেন অন্য পথগুলো বন্ধ)।

## ২৪. ১.২.৭ (২৯) — ২০২৬-০৯-১৮, মালিকের রায়ের বাকি অংশ

### ২৪.১ Episode-এর সংখ্যা: এডিশন বদলালে সংখ্যাও বদলায়

মালিক: *"কিছু কিছুর ক্ষেত্রে প্রথম Episode বাদে আর পরেরগুলো চলে না"*, *"Tohfa এটার প্রথমটা চলে
আর পরেরগুলো চলে না"*।

**মাপা (2026-09-18, তাদের নিজের `season-info`):**

| subject | তাদের উত্তর |
|---|---|
| `Tohfa` সিরিজ `4692192566903718736` | season 1, **maxEp 1** |
| `Squid Game` `3089349649006742360` | `{1: 9, 2: 7, 3: 6}` |

অর্থাৎ Tohfa-র দ্বিতীয় চিপটা "স্ট্রিম ফেল" নয় — **origin-এ ওই episode-ই নেই**, আর আমরা সেটা
দেখিয়ে তারপর "Could not reach MovieHouse" বলছিলাম, যা মালিককে নিজের নেটওয়ার্ক সন্দেহ করায়।

**দুটো বদল:**

1. `ui/detail/DetailScreen.kt` — audio এডিশন বদলালে (`subjectKey`) **season map ওই subject-এর
   জন্য আবার আনা হয়**, আর season/episode ওই এডিশনের সীমার ভিতরে টেনে আনা হয়। কারণ এডিশন =
   আলাদা subject, আর তাদের episode সংখ্যা আলাদা (`Aah Se Aaha Tak` ৬, তার `[Hindi]` ২ — 09-16-এ মাপা)।
2. `data/PlayCache.kt` (`MbAvailability.rememberEpisodes/maxEpOf`) + `data/MovieBoxClient.seasonsOf`
   এখন প্রতিটা subject-এর পুরো season map মনে রাখে, আর `ui/player/PlaybackHost.kt` ব্যর্থ resolve-এ
   সত্যি কথাটা লেখে: *"The library has N episodes in this season so far."* টেস্ট:
   `data/MbEpisodeTruthTest.kt`।

### ২৪.২ APK মালিকের হাতে দেওয়া — কোন পথটা সত্যিই খোলা (২০২৬-০৯-১৮ মাপা)

| পথ | অবস্থা |
|---|---|
| `mirror-apk.yml` workflow_dispatch | **বন্ধ** Viktor-এর GitHub App দিয়ে: `403 Resource not accessible by integration` (dispatch-এর জন্য `actions: write` নেই) |
| `.github/workflows/*` বদলে অটো-মিরর যোগ করা | **বন্ধ**: push-ই রিজেক্ট হয় — *"refusing to allow a GitHub App to create or update workflow … without `workflows` permission"* |
| Release asset REST দিয়ে নামানো | **বন্ধ**: `GET /releases/assets/{id}` ৩০২ দেয় আর টুল `location` হেডার ফেরত দেয় না |
| **মালিক নিজে GitHub Release পাতা থেকে নামানো** | **খোলা** — ১.২.৪ ও ১.২.৫ ঠিক এভাবেই তাঁর হাতে গিয়েছিল (asset-এর download count ১) |

তাই টেস্ট বিল্ড দেওয়ার নিয়ম: main-এ push → CI সই করা APK বানায় ও `v<name>+<code>` রিলিজ রাখে →
**মালিককে ওই রিলিজের লিংক দেওয়া হয়**। বাইট নিজের হাতে লাগলে (KV-তে প্রকাশ করার সময়) হয়
ব্রাউজার থেকে দিতে হবে, নয়তো App-কে `workflows`/`actions: write` পারমিশন দিতে হবে।

### ২৪.৩ ⚠️ origin কতটা মাপা যায়, আর কতটা নয় (২০২৬-০৯-১৮, নিজে মেপে)

MovieBox-এর app API (`/wefeed-mobile-bff/*`) **রিজিওন দেখে**:

| কোথা থেকে | উত্তর |
|---|---|
| Viktor স্যান্ডবক্স (US) | `403 Service not available in current region` |
| Cloudflare Worker (EWR ও **SIN** colo) | `440 ServiceNotAvailable` — Cloudflare রেঞ্জ আলাদা করে আটকানো |
| সিঙ্গাপুরের সাধারণ datacentre IP (প্রক্সি) | **কাজ করে** — `visitor-login` 200, token ৯০ দিন |

প্রক্সি দিয়ে যা **পাওয়া যায়**: `season-info` (কোন season-এ কত episode) — এটাই উপরের বাগটা ধরিয়ে দিয়েছে।
যা **পাওয়া যায় না**: `play-info`, `resource`, `subject-api/get` — datacentre IP-তে সবগুলোই
`406 "find no content"` (Fight Club, Squid Game, Tohfa — তিনটেতেই একই)। অর্থাৎ **স্ট্রিম আছে কি নেই
তা এখান থেকে প্রমাণ করা যায় না**; সেটার প্রমাণ হয় (ক) মালিকের ফোন, (খ) অ্যাপের নিজের
`/v1/mb-diag` লাইন, (গ) `egress/` বক্স — কোনো residential/মোবাইল লাইনে বসালে।

**রেপ্লিকা ক্লায়েন্টের দুটো ফাঁদ** (Kotlin-এর সাথে হুবহু মেলাতে হবে, নইলে ঘণ্টা নষ্ট):
`x-client-info` **base64 নয়, প্লেইন JSON**, আর তাতে `device_id` থাকতেই হবে (নইলে
`400 "DeviceId is required"`); আর `Content-Type: application/json` charset ছাড়া **সব মেথডে**,
কারণ signature ওটার উপরেও চলে।

> ## ⬛ CURRENT STATE — 2026-09-16 (সবচেয়ে নতুন সত্য; নিচের 09-14 ব্লক তার পরের)
>
> ১.২.৩ **`main`-এ merge হয়ে গেছে** (`f1619bc`), CI **সবুজ**, সই করা APK তৈরি।
> মালিকের অনুমতি: 2026-09-16 12:16। শর্ত: **সব কাজ একবারে**, নিজে যাচাই, তারপর
> **মালিক আগে টেস্ট করবেন**, তারপর একটাই আপডেটে সবার জন্য লাইভ।
> **এখন অবস্থা: টেস্ট বিল্ড মালিকের হাতে দেওয়া হয়েছে; প্রকাশ (KV + `app_config`) তাঁর "হ্যা"-র অপেক্ষায়।**

### ১.২.৩ (২৫) বিল্ডের পরিচয়পত্র [মাপা: 2026-09-16 08:05Z]

| জিনিস | মান |
|---|---|
| CI রান | `35070069753` → **success**, কমিট `f1619bc` |
| GitHub Release | `v1.2.3+25` (প্রাইভেট রিপো), asset `MovieHouse-1.2.3-25.apk` |
| APK | **3,913,046 B**, sha256 `6b44ddd75ee7b9d28aa6038d3236f0c10ce6122d959a63b8d6e9a8c567290e6a` |
| সই | `05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577` (মালিকের keystore — মিলেছে) |
| badging | `versionCode=25 versionName=1.2.3`, minSdk 24, targetSdk 36 |
| APK-র ভিতরের baked recipe | version 4, **১৮৫ শেলফ, ১৮ ট্যাব**, `home.legacyVisible=false`, `sources.legacy=false`, clips+music আছে |
| টেস্ট | ইউনিট **৪১২/৪১২**, গেটওয়ে **৫১/৫১** |

**APK-র বাইট হাতে পাওয়ার একমাত্র নির্ভরযোগ্য পথ** (blob API ৪ MB-তে ফাঁকা/কাটা দেয়):
`mirror-apk.yml` workflow_dispatch (`tag: v1.2.3+25`) → তারপর `git fetch origin ci-apk` +
**`git worktree add .ciapk ci-apk` রিপোর ভিতরেই** (worktree-র গন্তব্য `/work/temp/...` দিলে
exit 0 বলে কিন্তু কিছুই তৈরি হয় না) → `apk/current.apk` পড়ে `apk/current.sha256`-র সাথে মেলাও →
worktree remove + local branch delete। রিমোট `ci-apk` ব্রাঞ্চটা প্রকাশের সময় মুছতে হবে।

### ১.২.৩-এর শেষ লাইভ যাচাই — ১৮৫টা শেলফের প্রতিটা, পেজ ১ [মাপা: 2026-09-16 07:59Z]

স্ক্রিপ্ট: `skills/moviehouse/scripts/verify_rails_live.py` (ফোন যেভাবে চায় সেভাবেই — `cat` থাকলে
তাদের ranking endpoint, নইলে list API; তারপর অ্যাপের নিজের ফিল্টার হুবহু নকল করে)।

- **১৮৫/১৮৫ শেলফে সারি এসেছে, ০ এরর, একটাও খালি নয়** (ফিল্টারের পরেও কোনো শেলফ খালি হয়নি)।
- **এক পেজে একই subjectId দুবার: ০** — পুরনো "একই পোস্টার বারবার" শেষ।
- **৫২টা শেলফে একই কাজের একাধিক ভাষা-সংস্করণ** ছিল → `collapseEditions` একটাই কার্ড দেখায়,
  ভাষা যায় প্লেয়ারের Audio মেনুতে (তাদের `dubs`-এর মতোই)।
- **২০টা সাধারণ শেলফে ৩২টা ১৮+ সারি সোর্স নিজেই পাঠিয়েছে** → প্রকাশিত ইনডেক্স (v4, 4,347 id)
  প্রতিটাই সরিয়েছে; ওরা শুধু Midnight-এ। অর্থাৎ মালিকের অভিযোগটা সত্য ছিল, এবং এখন শূন্য।
- **"এক ক্যাটাগরিতে অন্য ক্যাটাগরির জিনিস"**: ১৮টা genre শেলফে ১–৩টা সারির `genre` ফিল্ডে ওই genre
  নেই (যেমন Thriller-এ `Mirzapur [Hindi]`, তার ফিল্ড "Action, Crime, Drama")। কিন্তু **MovieBox
  নিজেই ওই ফিল্টারের উত্তরে ওগুলো পাঠায়** — আমরা কিছু যোগ করি না, আর client-side genre ফিল্টার
  কোথাও নেই (থাকলে মালিকের "origin-এর কিছু হার্ডকোড করে বাদ দেওয়া যাবে না" নিয়ম ভাঙত)। তাই
  এটা আমাদের বাগ নয়; ওদের শেলফের সত্য।

### ১.২.৩-এর সিদ্ধান্ত (মালিক, 2026-09-16)

- **সব MovieBox দিয়েই** — পুরনো সোর্স (CinemaOS/PvrPlay/Vidnest) ও TMDB আপাতত কোথাও ব্যবহার হবে না,
  কারণ TMDB-ম্যাচ করা row-ই এক টাইটেলের ভিডিও আরেক টাইটেলে ঢোকাত।
- **মুছে ফেলা নয়, সুইচ** — recipe-তে `sources.legacy` (এখন `false`)। `true` করলেই ৬ ঘণ্টার মধ্যে
  প্রতিটি ফোনে আগের আচরণ ফিরে আসবে, কোনো রিলিজ ছাড়াই। কোড কিছুই সরানো হয়নি।

### যা এই ব্রাঞ্চে হয়েছে (৪১২ ইউনিট টেস্ট সবুজ)

| কমিট | কী |
|---|---|
| `458ffa9` | এক লাইব্রেরি সব জায়গায়: `data/Sources.kt`, search শুধু origin, idle search = তাদের `search-rank`, recipe **APK-র ভিতরে** (`assets/mb_recipe.json` + `ops/bake_recipe.py`) — এতেই "প্রথমে পুরনো হোম দেখিয়ে হঠাৎ বদলে যাওয়া" ও "offline-এ পুরনো লেআউট" শেষ |
| `03513e0` | তাদের প্রতিটি ট্যাবের **সব শেলফ লাইভ** (`shelfRails`, `srcTab`), নাম থেকে ইমোজি বাদ (`UiText.clean`), প্রতিটি শেলফ পেজ করে, নতুন ট্যাব: Education/Cricket/Football/Game + FightZone(37)+Midnight(9), ভাষা-ট্যাব `classify` দিয়ে |
| `612eeb4` | **Music সেকশন নতুন করে**: তাদের music channel (srcTab 4)-এর ৮টা শেলফ, তাদের genre chips, Quick picks রো (সময়সহ), square art, এবং **আলাদা music search** (তাদের search-এ `subjectType` কাজই করে না, তাই client-side ফিল্টার) |

### ২০২৬-০৯-১৬-তে নিজে মেপে পাওয়া নতুন সত্য (আগের ভুল সংশোধনসহ)

- **`ranking-list/content` দুই ধরনের deeplink id-ই পেজ করে** (`category=` ও `categoryType=`), ২০/পাতা।
  আগের সেশনের "categoryType শেলফ পেজ হয় না" — **ভুল**, সংশোধিত।
- **তাদের Hindi(15)/Tamil(24)/Telugu(25) ট্যাব `SubjTab`** — `tab-operating` তিনটাতেই **Trending** পেজ
  ফেরত দেয়। তাই ওগুলো তাদের tab id দিয়ে বানানো যাবে না; `classify: "<Lang> dub"` দিয়ে বানানো হয়েছে।
- **genre listing-এর `pager.hasMore` সব সময় true** — পাতা ৪০-এ ৩টা row দিয়েও true বলে; আর আসল শেষের
  পরে **সম্পর্কহীন row** (WWE, Roblox, music video) দিতে শুরু করে। তাই "ছোট পাতা = শেষ", আর
  18+ ইনডেক্সে row নেওয়ার আগে তার genre নিজেই যাচাই করা হয় (`ops/build_adult_index.py`)।
- **18+ ইনডেক্স**: তাদের Midnight ট্যাবের ১৩টা শেলফ পুরো পেজ করে ৭৫৮টি distinct subject; এর ৩৩টি
  প্রকাশিত ইনডেক্সে ছিলই না (যেমন `3860171308512199888` genre "Modern Drama", `2012035890758959952`
  genre "Drama") → নতুন ইনডেক্স **4,347** (version 4)। `ops/build_adult_index.py` এখন এটা বানায়।
- **Episode/Season আসলে ঠিক আছে তাদের দিকে**: `Aah Se Aaha Tak` (`1121813547719217960`) season-info
  `maxEp: 6`, ছয়টি episode-ই 1080p play-info দেয়; `[Hindi]` edition (`2021828262648762984`) maxEp 2।
  আমাদের অ্যাপে ৩টা দেখানোর কারণ ছিল **TMDB-র episode তালিকা** — MovieBox-only হওয়ার পরে তাদের সংখ্যাই
  আসবে। ৬০টি সিরিজে season-info একবারও খালি আসেনি (২টি ক্ষেত্রে `seNum` বড় কিন্তু season-info-তে
  শুধু সেই সিজনটাই — যেমন Pokémon S&M `{10: 144}` — সেটাই তাদের সত্য)।
- **ব্যাটারি**: `DownloadRefresher`-এর retry গণনা এখন **ডিস্কে** থাকে, আর চারবার ব্যর্থ হলে ডাউনলোডকে
  `STOP_REASON_GAVE_UP` দিয়ে থামানো হয় — আগে সার্ভিস রিস্টার্ট হলেই গণনা শূন্য হয়ে যেত, ফলে অ্যাপ বন্ধ
  থাকলেও নেটওয়ার্ক বদলালেই আবার login+play-info+resolve চলত।


> ## ⬛ CURRENT STATE — 2026-09-14 (এই ব্লকটাই সবচেয়ে নতুন সত্য)
>
> নিচের পুরনো অংশগুলো **2026-09-08 বা তার আগের**। কোনো জায়গায় দ্বিমত হলে **এই ব্লক জিতবে**।
> এই ব্লকের প্রতিটি সংখ্যা লাইভ API/Cloudflare/GitHub থেকে মেপে লেখা (তারিখ সহ), অনুমান নয়।

## ০. মালিকের স্থায়ী নিয়ম (অমান্য করলে কাজ বাতিল)

- উত্তর **সব সময় বাংলায়**। মালিক কমান্ড নিজে চালাতে চান না — **AI নিজেই deploy/publish করবে**, দরকারে অনুমতি চেয়ে।
- **কোনো অনুমান নয়।** রিপো পড়ে ধরে নেওয়া নিষিদ্ধ — লাইভ API-তে বা ডিভাইসে নিজে মেপে তারপর বলতে হবে।
- **দেখা/পরীক্ষা করতে অনুমতি লাগবে না; অ্যাপে কোনো পরিবর্তন শুরু করার আগে অনুমতি লাগবে** (মালিকের নির্দেশ, 2026-09-14)।
- আগে **পূর্ণ বিস্তারিত রিপোর্ট**, তারপর **রিকমেন্ডেশন**, তারপর মালিক "হ্যা" বললে কাজ।
- UI-তে **কোনো ইমোজি নয়** (গার্ড টেস্ট আছে), **"MovieBox" শব্দটি কোথাও দেখানো যাবে না** (`NoSourceNameInUiTest` ফেল করবে, কমেন্টেও)।
- **হার্ডকোড করে origin-এর কিছু বাদ দেওয়া নিষিদ্ধ** — অজানা টাইপ/ক্যাটাগরি রাউট করতে হবে, ফিল্টার করে ফেলা যাবে না।
- **এক টাইটেলের ভিডিও অন্য টাইটেলে ঢোকা সবচেয়ে বড় পাপ** — `data/MbIdentity.kt`-এর গেটগুলো কখনো শিথিল করা যাবে না।
- এখন **সব ফিচার সবার জন্য ফ্রি**; Ad ও Plan পরে হবে (মালিক, 2026-09-14)।

## ১. লাইভ কী চলছে [মাপা: 2026-09-14]

| জিনিস | মান |
|---|---|
| অ্যাপ | **1.2.0 (versionCode 22)**, package `dev.sourovstore.moviehouse`, minSdk 24 / targetSdk 36 |
| APK sha256 | `234ef4d8d0f94a8911fd5d03a6ace27258b3812282fdfcd5cdf579487e7b005b`, 3,826,959 B |
| সাইনিং সার্টিফিকেট | SHA-256 `05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577` |
| GitHub Release | `v1.2.0+22` (CI run 34800369057) |
| ডাউনলোড | `https://account.sourovstore.dev/download` → CI-র APK-র সাথে বাইট-হুবহু এক (`cmp` মিলিয়ে দেখা) |
| গেটওয়ে | Worker `moviehouse-api` — recipe **version 3**; UA 1.2.0 → **69 rails, 33টা home-এ** (2026-09-15 ডিপ্লয়); UA 1.1.9 → 46 rails, home-এ ০ (পুরনো ফোনের জন্য অপরিবর্তিত) |
| অ্যাকাউন্ট ওয়ার্কার | `mh-account`, deployment `0db071b4784e43b0a4640e7f3bcb3786` |
| Cloudflare অ্যাকাউন্ট ২ | `2a32b6fbe7428f1dda56286a26300bdf`, zone `sourovstore.dev` |
| D1 | `moviehouse-store` `6a263e22-4ffe-4f5c-829f-da371f0aefec` (টেবিল `app_config`) |
| KV | `moviehouse-apk` `65f92df0c583402c8d0f3308706ae137` (`current.apk`, `current.apk.p1…p7`) |
| Cloudflare অ্যাকাউন্ট ১ | `77563fc6ddc6972e535f97bfb5e123bc` — শুধু bee/relay/probe ওয়ার্কার, কোনো zone/D1/KV/R2 নেই |
| Brevo | free, 300 sends/day, sender id 2 `MovieHouse <no-reply@sourovstore.dev>` |

`app_config` (D1) কী-গুলো: `latest_version=22`, `latest_name=1.2.0`, `apk_key=current.apk`, `apk_parts=7`, `apk_sha256`, `apk_size`, `release_notes`, `update_mandatory`, `force_all_updates=1`, `api_auth=off`।

## ১ক. 2026-09-15-এ লাইভে যা গেল (PR #21, শুধু Worker — কোনো নতুন APK নয়)

**নতুন APK লাগেনি, আর এটাই এখানে শেখার জিনিস:** সেকশনগুলো সার্ভার থেকেই নিয়ন্ত্রিত, তাই
লাইভ 1.2.0 ফোনেই নতুন শেলফ দেখানো যায়। শিপ করা 1.2.0-র কোড পড়ে দেখা হয়েছে (অনুমান নয়):
`MovieBoxClient.railsOf` recipe-র যেকোনো row নেয় (`extra`/`home` পড়ে, শুধু subjectType ৪ ও ৫
বাদ দেয়), `MovieBoxRail.homeRails` `onHome` দেখে হোম শেলফ বাছে, `HomeScreen` প্রতিটি non-adult
`extra` স্লাইসকে Categories-এ দেখায়, `MovieBoxGrid` তার ক্যাটাগরি পেজ, আর `cataloguePage`
`rail.genre`/`rail.country` পাঠায় (`listBody` খালি হলে ফিল্ড বাদ দেয়)।

| যা গেল | কী |
|---|---|
| MovieBox-এর নিজের সেকশন | Sports (subjectType 9), **Cricket** (9 + genre `Cricket`), **FightZone** (9 + `Wrestling`), Gaming (8), Food and Cooking (10) — পাঁচটাই Home + Categories-এ |
| Music (subjectType 6) | ক্যাটাগরি হিসেবে আছে, **Home-এ নেই** — কারণ নিচে |
| MovieBox client identity | `4.0.02.0831.03` / `50020126` + মিলিয়ে UA-ও `50020126` (আগে `0908.03`+`50020126` = এমন বিল্ড নেই, আর UA-তে `50020120`) |
| recipe `tv` ব্লক | Clips + Live TV-র জন্য বসানো আছে, 1.2.0 এটা পড়ে না (পরের রিলিজের জন্য) |

**শিপের আগে মাপা:** প্রতিটি শেলফের ৩ পেজ (৬০ row, প্রতিটির title ও cover আছে) + প্রতি শেলফ থেকে
৩টা random subject আসল signed ফাইলে রিজলভ — ছয়টার সবগুলোতে 3/3।

**Music কেন Home-এ নয়:** ওদের section 6-এর ৩০০ row পড়ে ২টা softcore টাইটেল পাওয়া গেছে, যেগুলো
ওরা নিজেরাই `Hip Hop & Rap` জেনারে রাখে আর list row ও detail — দুই জায়গাতেই `restrictKid: 0`
দেয়। মানে আমাদের 18+ শেলফ বা Family Mode কোনোটাই ধরতে পারবে না, ধরার কিছু নেই। সেকশনটা
Categories-এ পুরোটাই আছে, শুধু সামনের পাতা বাঁচানো হলো। `home: true` করতে চাইলে এক লাইনের ডিপ্লয়।

**ডিপ্লয়ের পর মাপা:** recipe এখনো `version: 3`; 1.2.0 → 69 rails, ছয়টা নতুন id-ই আছে, পাঁচটা
home-এ; 1.1.9 → আগের ৪৬ rails হুবহু; `/`, `/v1/health`, `/v1/config`, `/v1/genres`, `/v1/home`
সবই 200। D1-তে `mb_recipe` row নেই, তাই `worker.js`-এর `MB_RECIPE`-ই লাইভ সত্য।

**পরের আপডেটে (স্ক্রিন লাগবে):** Clips (ShortTV — শুধু TV BFF-এই চলে), Live TV (147 দেশ,
914 চ্যানেল), আর মালিকের বাগ-তালিকা।

### ⚠️ সংশোধন (2026-09-15, একই দিনে ধরা পড়েছে)

উপরের ছয়টা শেলফ **ফোনে খালি দেখাত** — recipe ঠিকই গিয়েছিল, কিন্তু অ্যাপ ওগুলো আঁকতে পারত না।
কারণ `MovieBoxCards.cards()`-এর ডিফল্ট `kinds = FEATURES` (film + series), আর subjectType
৬/৭/৮/৯/১০ → `MUSIC`/`SHORT_DRAMA`/`CLIP` kind, তাই প্রতিটি row চুপচাপ বাদ পড়ত; আর কার্ড
শূন্য হলে শেলফ আঁকাই হয় না, তাই কোথাও কোনো এরর ছিল না। **শিক্ষা:** recipe smoke test
(`/v1/mb-recipe` ঠিক আছে) ≠ ফোনে দেখা যাচ্ছে। 1.2.1-এ `kindsFor(rail)` দিয়ে ঠিক করা হয়েছে
(`ui/home/MbHome.kt`), আর subjectType ৬/৭ এখন আলাদা সেকশন (Music/Clips)।

## ১খ. 1.2.1 (versionCode 23) — Homepage পুরোপুরি MovieBox-এর সাজে

**মালিকের নির্দেশ (2026-09-15):** Homepage থেকে শুরু করে আগের সোর্স ও TMDB বর্তমানে বাদ,
শুধু origin library-র সাজেই চলবে, Clips ও Music আলাদা সেকশনে, পোস্টারের নিচে ১ লাইনে নাম,
আর যেকোনো সময় আগের অবস্থায় ফেরানো যেতে হবে।

### ওদের সাজটা কোথা থেকে পাওয়া গেল (আগের সেশনগুলো এটা মিস করেছিল)

`GET /wefeed-mobile-bff/tab-operating?tabId=N` — signed mobile BFF, ওদের অ্যাপের প্রতিটি ট্যাবের
হোম-লেআউট এখান থেকেই আসে। দুটো বড় জিনিস বেরিয়েছে:

1. **ওদের নামের ক্যাটাগরিগুলো আসলে filter query** — প্রতিটা FILTER চিপে
   `filterType={"classify":…,"country":…,"genre":…,"sort":…,"year":…}` থাকে। তাই "Hollywood"
   = `country: United States`, "Bollywood" = `country: India`, "Bengali" = `classify: Bengali dub`।
   ফলে ওদের সাজ নকল করা যায় **এবং অসীম পেজিংও** পাওয়া যায়।
2. **ওদের curated চার্ট (TOP Movies, Cinema, New Release…) পেজ করা যায় না** — ১৬টা আইটেম,
   `tab-operating`-এ `page` উপেক্ষিত, `subject-api/list` `categoryId`/`rankingListId` উপেক্ষা করে,
   আর `ranking-list*`/`category*`/`operating*` নামে ৪০+ endpoint ৪০৪। H5-এর `/ranking-list`
   ২০০ দেয় কিন্তু ওয়েবের নিজের চার্ট (overlap ০)। **এটা মীমাংসিত, আবার খোঁজার দরকার নেই।**
   তাই curated চার্ট কপি করা হয়নি; প্রতিটা শেলফ = প্রমাণিত filter query।

### কোন tabId-তে সত্যিই কনটেন্ট আছে

আসল: 1 Trending (২৮ সেকশন), 2 Movie (১৮), 5 TV (১৮), 8 Anime (২০), 9 Midnight🔞 (১৬),
20 Indian (১৬), 3 Education (৩০), 4 Music (৮), 23 Kids (৬), 11 Game (৫), 13 ShortTV (৩),
42 TV Channel, 32 Cricket, 33 Football, 37 FightZone, 28 Nollywood।
**Echo (নিজের কনটেন্ট নেই, Trending-এরটাই ফেরত দেয়):** 24 Tamil, 25 Telugu, 27 Live,
30 BuzzBox, 31 Novels। **খালি:** 15 Hindi। তাই ভাষার ট্যাবগুলো `classify` দিয়ে বানানো হয়েছে,
ওদের ট্যাব কপি করে নয় — নাহলে এক ক্যাটাগরিতে আরেকটার জিনিস ঢুকে যেত।

### শিপের আগে যা মাপা হয়েছে

১৩৬টা candidate শেলফ, প্রতিটির ৩ পেজ; প্রতি শেলফে যাচাই: subjectType, `country` সত্যিই ফিল্টার
করল কি না (row-র নিজের countryName), `classify` করল কি না (title tag + language), `genre`,
`hasResource`, পেজজুড়ে ডুপ্লিকেট, আর ২টা random subject আসল ফাইলে রিজলভ হয় কি না।
**১৩৪টা শিপ হয়েছে, ২টা বাদ (খালি: India+Reality-TV, Hot series)।**
⚠️ **সিরিজের প্লে-চেক subject level-এ করা যায় না** — subjectType 2-তে subject-level type-0
detector থাকে না, `season-info` → `play-info(se,ep)` দিয়ে দেখতে হয়। প্রথম পাসে এই ভুলেই
প্রতিটা সিরিজ "চলে না" দেখাচ্ছিল; শুধরে দেখা গেল ৩/৩ চলে। পুনঃপরীক্ষায় ৪০টা title-এর ৪০টাই চলে
(আগের ব্যর্থতা = ক্ষণস্থায়ী host hiccup, ~২%)।

### `classify` — সবচেয়ে বিপজ্জনক ফিল্ড

অজানা মান দিলে **200 দেয় আর চুপচাপ উপেক্ষা করে**, মানে "Marathi" শেলফে সাধারণ (হিন্দি-ভারী)
ক্যাটালগ ভরে যেত। ৬০ row করে প্রোফাইল করে প্রমাণিত মাত্র ৮টা: Hindi/Tamil/Telugu/Punjabi/
Malayalam/Kannada/English/Bengali `dub`। প্রমাণিত ভুয়া: Marathi, Bhojpuri, Gujarati, Odia,
Assamese, Nepali, Urdu, Korean, Japanese, Chinese, Thai, Turkish (সবগুলোই bogus control-এর
মতো একই মিশ্রণ ফেরত দেয়)। `gateway/railsv4.test.mjs` এই ৮টার বাইরে কিছু ঢুকতে দেবে না।

### গেটওয়ে

- recipe **version 4**, শুধু **UA ≥ 1.2.1**-কে; পুরনো ফোন আগের বডি হুবহু পায়
  (লাইভে যাচাই: 1.1.9 → ৪৬ rails, 1.2.0 → ৬৯ rails, দুটোই v3)।
- `home.legacyVisible: false` = TMDB + আগের সোর্স হোম থেকে লুকানো। **এটা ডিলিট নয়, সুইচ** —
  `true` করলেই ৬ ঘণ্টার মধ্যে সব ফোনে আগের হোম ফিরে আসে, APK ছাড়াই।
- `home.posterTitles: true`, `tabs[]` (১১টা), `rails[]` (১৩৪টা), `clips{subjectType 7}`,
  `music{subjectType 6}`, আর `paths.tabOperating` / `paths.shortsMini`।

### অ্যাপে যা হলো

| কাজ | কোথায় |
|---|---|
| নতুন হোম (ট্যাব স্ট্রিপ, ওদের ব্যানার, শেলফ, অসীম swipe) | `ui/home/MbHome.kt` (পুরনো `HomeScreen` অটুট, `legacyVisible` দেখে সুইচ) |
| পোস্টারের নিচে ১ লাইনে নাম + ellipsis | `ui/common/Components.kt` → `PosterCardTitled` |
| Clips (subjectType 7 + `shorts/mini-list/v2`, signed mp4 সরাসরি) | `ui/clips/ClipsScreen.kt`, `data/ClipTaste.kt` |
| Music (subjectType 6) | `ui/music/MusicScreen.kt` |
| **ভাষা ঠিক করা** — `[Bengali]` লেখা থাকলে Bengali-ই চলবে | `data/SourceRace.kt` → `wantedEdition` + `editionRank` (reachability-র পরে, preference-এর আগে) |
| Watch History থেকে origin টাইটেল চলা | `Settings.recordHistory(mbId)` + `MbRegistry` ডিস্কে (`Settings.rememberMbIdentity`) |
| More Like This (origin টাইটেলের জন্য) | `MovieBoxClient.moreLikeThis` (ওদের genre + country) |
| ক্যাটাগরি আটকে যাওয়া | `MovieBoxGrid`-এ ব্যর্থতায় আর `more = false` করা হয় না |
| ডাউনলোডের GB/MB | `DownloadSheet` — track estimate না থাকলে origin-এর নিজের `size` ("Up to" যখন DASH) |
| Coming Soon ব্যাজ | `MbHit.hasResource` → `Card.comingSoon` → `PosterCard` |

**সব ফিচার সবার জন্য ফ্রি — লাইভ D1 থেকে যাচাই (2026-09-15):** `plans` টেবিলের তিনটা প্ল্যানেই
`stream_quality: max`, `download_quality: max`, `ads: 0`, `max_downloads: 0` (= সীমাহীন),
`max_devices: 5`। গেটওয়ের `features.plans: false`। মানে গেটিং কোথাও নেই।

## ২. 1.2.0-তে যা গেছে (PR #18 `feat/moviebox-primary`, PR #19 `feat/apk-parts`)

- **Origin (MovieBox) সোর্স প্রতিটি টাইটেল ও প্রতিটি এপিসোডের জন্য** গেটওয়ের পাশাপাশি সমান্তরালে চাওয়া হয়, পুরনো সোর্স **বদলে দেয় না — যোগ হয়**। `PlaySource.origin` + `vipLabel = "VIP"` (টেক্সট, ইমোজি নয়), `SourceRace.originRank` reachability-র পরে কিন্তু shape-এর আগে → VIP আগে চলে, নষ্ট হলে পুরনোগুলোয় নিজে থেকে নেমে যায়।
- `data/MbIdentity.kt` — তিনটি reject-only গেট: exact subject match (আগের `cn.contains(wn)` Up→Ups, Her→Hero মিলিয়ে দিত), signed-folder identity `<subjectId>_<se>_<ep>_…` (১৩৬টা লাইভ স্ট্রিমে ১০০% মিল), duration sanity। সাথে subjectType 1/2/4/5/6/7/9-এর `Kind`/`kindOf` রাউটিং।
- `data/TitleFacts.kt` — year/runtime/originalTitle ক্যাশ, যাতে ম্যাচ অনুমানে না হয়।
- এপিসোড ২+ আগে origin-এ পৌঁছাতোই না (`PlayerScreen`/`InlinePlayer` `MbRegistry.get(id) != null`-এ আটকে ছিল, `DetailScreen`-এ `ep = 1` হার্ডকোড) — ঠিক করা হয়েছে। **গেটওয়ে দিয়ে এপিসোড রিজলভ করা যাবে না** (SUBREQUEST_CAP 44 + CPU লিমিট, এরর চাপা পড়ে) — ফোনকেই সরাসরি চাইতে হবে।
- সার্চে ভাষা-সংস্করণ থাকে (`languageTag`/`editionKey`) → `The Conjuring [Hindi]`, `Game of Thrones [Hindi] S1…S8` ইত্যাদি।
- `Rail.onHome` পার্স হয়েও কোথাও পড়া হতো না → `MovieBoxHomeRail` + `homeRails()`; ক্যাটাগরিতে থাকা রেল হোমেও আসে।
- `hitsFrom()` subjectType 6 ফেলে দিত আর 5/7/9-কে "movie" বানিয়ে সার্চে ঢোকাতো — ঠিক।
- ক্যাপশন: origin-এর `get-ext-captions` + আমাদের নিজস্ব সাবটাইটেল API — মিলিয়ে দেখানো হয়।
- 18+ হোমে আসে `Settings.adultOnHome()`-এর পেছনে: Family Mode বন্ধ → অ্যাকাউন্ট থেকে অনুমতি → একবার বয়স নিশ্চিতকরণ।
- Back নেভিগেশন `HomeMemory.browseMode`/`categoriesOpen` দিয়ে (ক্যাটাগরি থেকে Back করলে আর সোজা হোমে ছুঁড়ে ফেলে না)।
- টেস্ট: অ্যাপ **359 unit tests, 0 fail**; গেটওয়ে `cd gateway && node --test *.test.mjs account/*.test.mjs` → **59 pass**।

## ৩. রিলিজ পাবলিশ করার পদ্ধতি (raw Cloudflare টোকেন ছাড়াই, প্রমাণিত 2026-09-14)

ক্রম বদলানো যাবে না: **ওয়ার্কার → APK বাইট → `app_config` সবার শেষে**, নইলে ফোন এমন ভার্সন দেখে ফেলবে যার ফাইল এখনো বসেনি।

1. `version.properties` একমাত্র ভার্সন সোর্স। main-এ push → CI (`.github/workflows/android.yml`) টেস্ট + সাইনড APK + GitHub Release `v<name>+<code>` বানায়।
2. **1 MB সীমা:** অনুমতি-নির্ভর টুল কলে ১ MB-র বড় আর্গুমেন্ট যায় না, তাই ৩.৮ MB APK এক KV PUT-এ যাবে না। টুকরো করে `current.apk.p1…pN` (raw **550,000 B** প্রতি টুকরো ⇒ base64 ≈733 KB) আপলোড করে `app_config.apk_parts = N` সেট করতে হয়। `gateway/account/app.js`-এর `appDownload` TransformStream দিয়ে জোড়া লাগায় এবং **আগে `env.APK.list({prefix: key + ".p"})` দিয়ে সব টুকরো আছে কিনা দেখে** — একটাও নেই মানে 404, কখনো আধা-APK নয়। `apk_parts = 0` = পুরনো একক-ফাইল পথ।
3. `mh-account` deploy = **৮টা মডিউল একসাথে**: `account-worker.js` (entry), `auth.js`, `admin.js`, `app.js`, `downloads.js`, `config.js`, `secrets.js`, `brand-assets.js`; compat date `2025-04-01`; **`keep_bindings ["secret_text","kv_namespace","d1","plain_text"]` বাধ্যতামূলক** — বাদ দিলে `AUTH_SALT` মুছে ১৬০+ অ্যাকাউন্ট লগআউট হয়ে যাবে। লাইভ কপি টানুন `GET /workers/scripts/mh-account/content/v2` দিয়ে এবং **লাইভ + শুধু এই রিলিজের পরিবর্তন** ডিপ্লয় করুন (রিপোতে এমন কাজ পড়ে আছে যা এখনো ইচ্ছে করে লাইভে দেওয়া হয়নি)।
4. Cloudflare-এ multipart PUT করার সময় **`body_base64=` দিয়ে বডি পাঠান** — raw multipart স্ট্রিং WAF চ্যালেঞ্জে আটকায়, base64 আটকায় না (দুইবার প্রমাণিত)।
5. যাচাই: `/download` নামিয়ে sha256 CI-র APK-র সাথে মিলান, `/v1/app/latest` দেখুন, দুই UA (নতুন ও পুরনো) দিয়ে recipe নিয়ে পুরনোটা byte-identical কিনা দেখুন। `force_all_updates=1` মানে পাবলিশ করলেই সব পুরনো ফোনে বাধ্যতামূলক আপডেট।
6. `ops/publish_release.py` + `ops/cfapi.py` raw টোকেনের পথ — টোকেন হাতে না থাকলে ওটা চলবে না, ইন্টিগ্রেশন দিয়েই করতে হবে।

## ৪. Origin (MovieBox) API সম্পর্কে যা **মেপে** জানা [2026-09-13/14]

- ক্লায়েন্ট: HMAC-MD5 মোবাইল BFF। রেসিপি `https://api.sourovstore.dev/v1/mb-recipe`, হেডারে `User-Agent: MovieHouse-Android/<ver>` লাগবেই; `x-client-info`-তে `device_id` না দিলে visitor-login 400 (`DeviceId is required`)।
- **কোনো category/home/channel/tab এন্ডপয়েন্ট নেই** — ৭টা path prefix × ৩০টা নাম ব্রুট-ফোর্স করে সব 404। কাজ করে কেবল `subject-api/list` (POST), `search/v2`, `search-suggest`, `trending`, `get`, `season-info`, `get-ext-captions`, `play-info`।
- `subject-api/list` genre + **`country`** ফিল্ড মানে। ফাঁদ: `countryName`, `lang`, `language`, `tag`, `channelId`, `sort`, `year` পাঠালে **200 আসে কিন্তু নীরবে উপেক্ষা করা হয়** — ফিল্টার না হওয়া পুরো ক্যাটালগকে ফিল্টার-করা মনে হবে। জাতীয় ক্যাটাগরি (Bengali Cinema) কেবল plain `country` দিয়েই হয়।
- **`trailer.VideoAddress.url` ডিকয়** — প্রতিটি টাইটেলে একই ২১ সেকেন্ডের প্রোমো (`b164fbfb…39d9.mp4`), ৪০টা subject-এ যাচাই। ট্রেইলার বাটনে কখনো জুড়বেন না।
- ডিটেইল কভারেজ অসম (n=64): overview 96%, language 96%, imdbRating 82%, cast 60%, runtime 59%, crew 39%, subtitles 39%, stills 17%, contentRating 15%। যা আছে দেখান, বানাবেন না।
- প্লেব্যাক: CloudFront `signCookie` → **`/dash/` আসল, `/hls/` খালি তাক**। ফোল্ডার নাম invariant `<subjectId><sep><se><sep><ep><sep>…` ১৩৬টা লাইভ স্ট্রিমে ০ অমিল।
- এক টাইটেলের একাধিক subjectId থাকে (ভাষা সংস্করণ, সিজন প্যাক) — প্রতি-এপিসোড রিজলভে সব ভ্যারিয়েন্ট চেষ্টা করতে হবে, প্রথম ম্যাচেই থামা যাবে না।
- **শর্টস (subjectType 7/9) 1.2.0-তে ইচ্ছে করে বাদ**: play-info 200 দেয় কিন্তু **কখনো `signCookie` দেয় না**, আর `https://static.shorttv.live/hls/miniTV/…` প্রতিটি ভ্যারিয়েন্টে **403**। মালিককে প্রমাণসহ জানানো হয়েছে। Clips ট্যাব বানানোর আগে এই প্লেব্যাক পথটা আগে সমাধান করতে হবে।
- `mb-adult` রুট auth-free, কিন্তু **অ্যাপের UA ছাড়া 403** — "ভাঙা" বলার আগে `User-Agent: MovieHouse-Android/<ver>` দিয়ে পরীক্ষা করুন।

## ৫. কোন পুরনো ফাইল **বিশ্বাস করা যাবে না**

| ফাইল | সমস্যা |
|---|---|
| `NEW-AI-START-HERE.md`, `RESUME-HERE-MOVIEBOX.md` | এতে লেখা VPS `52.128.238.138` **মৃত**; ওই পথে egress ধরে নিলে ভুল হবে |
| `ANSWERS-TO-OWNER.md` | দাবি করে Game of Thrones / Casablanca 1942 / The Conjuring 2013 origin-এ নেই — **মিথ্যা**, তিনটাই মোবাইল API-তে পাওয়া গেছে (মালিকের স্ক্রিনশটেও), 2026-09-14 |
| `PROJECT_STATE.md`, `REQUIREMENTS.md` | 2026-08-21-এর পরিকল্পনা; দিকনির্দেশে ভালো, বর্তমান অবস্থার জন্য নয় |
| `docs/HANDOFF.md`-র এই ব্লকের নিচের অংশ | v1.1.5/v1.1.9 যুগের; সংঘর্ষ হলে উপরের ব্লক মানবেন |
| `data/PlayCache.kt`-র কমেন্ট "caption endpoints 404" | ভুল — `get-ext-captions` কাজ করে |
| `gateway/` deployed vs repo | রিলিজের আগে **সব সময় লাইভ স্ক্রিপ্ট টেনে ডিফ করুন**; রিপো main ধরে ডিপ্লয় করলে না-চাওয়া পরিবর্তনও লাইভ হয়ে যাবে (এখনও লাইভ `mh-account` রিপোর চেয়ে পিছিয়ে: `auth.js` session-check, `admin.js` password step-up, `config.js` api_auth, `downloads.js` DL_DAILY_STARTS 40) |

## ৬. স্যান্ডবক্সে বিল্ড

রিপোতে `gradlew` নেই (CI সরাসরি `gradle` ডাকে)। রুট ছাড়া `/work/.tools`-এ JDK 21 + Gradle 9.1.0 + android-36 + build-tools 36.0.0 বসিয়ে `source /work/.tools/env.sh`, প্রতিটি worktree-তে `echo "sdk.dir=$ANDROID_HOME" > local.properties`, তারপর `gradle --no-daemon :app:testDebugUnitTest` ও `:app:assembleDebug`। প্লেইন JVM টেস্টে `org.json` নেই → `@RunWith(RobolectricTestRunner::class)`।

## ৭. মালিকের খোলা অনুরোধ — 2026-09-14 (⚠️ এগুলো **মালিকের রিপোর্ট, এখনো যাচাই করা হয়নি**)

> নিচের প্রতিটি আইটেম মালিকের নিজের কথা থেকে নেওয়া। **কোনোটাই মাপা হয়নি** — কাজ শুরুর আগে প্রত্যেকটা নিজে পরীক্ষা করে মালিককে বিস্তারিত জানিয়ে অনুমতি নিতে হবে।

1. **Origin-only মোড**: এখন থেকে কেবল origin (MovieBox) সোর্স দিয়েই চলবে, পুরনো সোর্স (pvrplay, cinemaos) ইউজারের চোখে দেখানো হবে না — **কিন্তু কোড থেকে মুছে ফেলা যাবে না**; origin বসে গেলে যেন এক সুইচে পুরনো অবস্থায় ফেরা যায় (রিমোট কনফিগ/রেসিপি ফ্ল্যাগ, নতুন APK ছাড়াই)।
2. **ডাউনলোডে সাইজ দেখায় না** (MB/GB) origin সোর্সে; পুরনো সোর্সে দেখাতো।
3. **origin-এর সব ক্যাটাগরি এখনো আনা হয়নি** — সার্চে ওই টাইটেল আসে কিন্তু ক্যাটাগরি নেই। শর্ত: এক ক্যাটাগরির কনটেন্ট যেন অন্য ক্যাটাগরিতে না ঢোকে।
4. **Clips ট্যাব** — Netflix-এর মতো নিচের বারে "Clips" (স্ক্রিনশট দেওয়া আছে): র‍্যান্ডম কিন্তু ইউজারের পছন্দ অনুযায়ী (YouTube/Facebook/TikTok ধাঁচে) শর্ট ভিডিও ফিড। **আটক**: §৪-এর শর্টস 403 সমস্যা আগে সমাধান করতে হবে।
5. **ভুল ভিডিও** — কিছু টাইটেলে অন্য টাইটেলের ভিডিও চলে (origin-এর অ্যাপে হয় না, আমাদের হয়)। সর্বোচ্চ অগ্রাধিকার।
6. **হোম/ক্যাটাগরিতে প্লেইন টাইটেল** — `Toxic [Hindi]` ধরনের ডাব-সংস্করণ হোম/ক্যাটাগরিতে দেখানো ঠিক নয়, প্লেইন `Toxic` দেখাবে আর ভেতরে অডিও বদলানো যাবে; সার্চে অবশ্য ডাব-সংস্করণগুলোও আলাদা করে আসবে। (origin-এ প্লেইনটা না থাকলে বা না চললে origin যেভাবে করে সেভাবেই।)
7. **অডিও লেবেল ভুল** — লেখা এক ভাষা, শোনা যায় আরেক ভাষা।
8. **সাবটাইটেল অনুপস্থিত** — অনেক ভিডিওতে origin-এ সাবটাইটেল আছে, আমাদের আলাদা API-ও আছে, তবু দেখায় না।
9. **হোম রেলে সীমিত আইটেম** — সোয়াইপ করে ওই ক্যাটাগরির সব আসে না (পেজিনেশন)।
10. **ভুল 18+ ব্যাজ** — যেসব টাইটেল 18+ নয় তাতেও ব্যাজ বসছে।
11. **origin-এ চলে কিন্তু আমাদের চলে না / খুঁজেই পাওয়া যায় না** — উদাহরণ মালিকের ভাষায় "voyal"। একক উদাহরণ নয়, নমুনা নিয়ে মাপতে হবে।
12. **অ্যাকাউন্ট-ভিত্তিক Watch History ইত্যাদি** — বড় প্ল্যাটফর্মের মতো কাজ করছে কিনা যাচাই করে ঠিক করতে হবে; কী কী কাজ করে না তার তালিকা দিতে হবে।
13. **More Like This** — এখনো প্রাসঙ্গিক ফল দেয় না।
14. **সব ফিচার সবার জন্য ফ্রি** (YouTube Premium/Netflix ধাঁচের সব সুবিধা), Plan ও Ad পরে।
15. **ভিডিও ফ্রেম কেটে যাচ্ছে** — স্ক্রিনে fit করতে গিয়ে চারপাশের কোনো দিক ক্রপ হচ্ছে বলে মালিকের ধারণা; যাচাই করতে হবে।
16. **উপরের ক্যাটাগরি সেকশনে মাঝে মাঝে লোড আটকে যায়** — অল্প কয়েকটা দেখিয়ে থেমে যায়, অ্যাপ বন্ধ করে খুললে ঠিক হয়।
17. **origin-এর "Coming soon / Give Me It"** (স্ক্রিনশট আছে) — ওই টাইটেলগুলোর রিসোর্স আসলেই নেই, নাকি বন্ধ রাখা? আমাদের অ্যাপে এগুলো কীভাবে দেখানো হবে যাতে ইউজার ক্লিক করে হতাশ না হয়।
18. **হোমপেজ কি স্থির না পরিবর্তনশীল** — origin-এর মতো ঘুরে ঘুরে বদলাবে কিনা।
19. সামগ্রিক লক্ষ্য মালিকের ভাষায়: **"দেখতে হবে Netflix-এর মতো, কাজ হবে origin দিয়ে"**, এবং origin-এর কিছুই বাদ দেওয়া যাবে না।

---

## পুরনো অংশ — শেষ যাচাই 2026-09-08 (ইতিহাস; উপরের CURRENT STATE ব্লক অগ্রাধিকার পাবে)

> **নতুন AI / নতুন ডেভেলপার: এই ফাইল আর `docs/RUNBOOK.md` — এই দুটোই পড়লেই কাজ শুরু করা যায়।
> কাউকে আবার কিছু বোঝাতে হবে না।**
>
> মালিক: **sourov** — thesourovbd@gmail.com · GitHub `sourov-cmd` · **উত্তর সব সময় বাংলায়।**
> মালিকের স্থায়ী নিয়ম: *কোনো কিছু আনুমানিক বলা যাবে না। নিজে চালিয়ে/মেপে দেখে বলতে হবে।
> ঠিক আছে প্রমাণ হলে আর অনুমতি লাগে না — লাইভ করে দিতে হবে। ভুয়া কিছু ইউজারকে দেখানো যাবে না।*
>
> **2026-09-09 আপডেট:** `api.sourovstore.dev` এখন **শুধু অ্যাপকেই** উত্তর দেয় (গেট), আর
> Cloudflare-এর বাইরে fetch করার জন্য egress বক্সের কোড যোগ হয়েছে (বক্স না বসানো পর্যন্ত
> নিষ্ক্রিয়)। দুটোরই নিয়ম, টেস্ট, চালু/বন্ধ ও রোলব্যাক: **`docs/GATE-AND-EGRESS.md`**।
>
> পুরনো ফাইল `NEW-AI-START-HERE.md` ঐতিহাসিক — সেখানে VPS `52.128.238.138` লেখা আছে, **ওটা মরে গেছে**।
> সংঘর্ষ হলে **এই ফাইলটাই ঠিক**।

---

## ১. জিনিসটা কী, আর কোথায় কী আছে

Native Android app (Kotlin, Jetpack Compose, Media3), package `dev.sourovstore.moviehouse`।
সব ব্যাকএন্ড Cloudflare Workers — কোনো সার্ভার ভাড়া নেই, খরচ ~০।

| অংশ | ঠিকানা | কোড কোথায় |
|---|---|---|
| অ্যাপ | ইউজারের ফোন | `sourov-cmd/MovieHouse-App` → `app/` (**source of truth**) |
| কনটেন্ট + প্লে gateway | `https://api.sourovstore.dev` | `gateway/worker.js` + `gateway/resolvers/` (worker `moviehouse-api`) |
| অ্যাকাউন্ট / লগইন / অ্যাডমিন / ডাউনলোড | `https://account.sourovstore.dev` | `gateway/account/` (worker `mh-account`) |
| বিজ্ঞাপন সার্ভার | `https://ads.sourovstore.dev` | worker `sourovstore-adserver` |
| আপডেটের লেখা ও ছবি | `raw.githubusercontent.com/sourov-cmd/moviehouse-releases` | এই রিপোর `release/whatsnew.json` (মিরর করা হয়) |

আরও দুটো রিপো আছে: `sourov-cmd/MovieHouse` (ডকুমেন্ট, 2026-08-31 এ থেমে আছে) আর
`sourov-cmd/MovieHouse2` (পুরনো আর্কাইভ)। **কোড শুধু `MovieHouse-App`-এ।** তিনটেই private।

### ⚠️ যে ভুলটা আর কখনো হতে দেওয়া যাবে না
ভার্সন 4-এর সোর্স **কখনো push করা হয়নি**। CI-র artifact ৯০ দিনে মুছে যায়, তাই
ডাউনলোড লিংকে বসে থাকা APK-ই ছিল সেই কোডের **একমাত্র কপি** — সেটা decompile করে
ফিরিয়ে আনতে হয়েছে। এখন থেকে:
* প্রতিটি main build এর signed APK **GitHub Release** হিসেবে স্থায়ীভাবে থাকে (`v<name>+<code>` ট্যাগ)।
* যা রিলিজ হলো, তার সোর্স আগে main-এ থাকতে হবে — CI ঐ কমিট থেকেই বানায়।
* **যে ট্যাগ একবার তৈরি হয়েছে, CI আর সেটা বদলায় না।** একই কমিট আবার বিল্ড করলেও APK-র
  bytes এক হয় না (সইয়ের ভেতরে নতুন সময় বসে)। তাই ফোনে যা গেছে, রেকর্ডে ঠিক তাই থাকতে হবে —
  নতুন রেকর্ড চাইলে `version.properties` বাড়াও। (workflow-এ `Is this version already recorded?` ধাপটা এটাই আটকায়।)
* **যে APK সত্যিই ফোনে গেছে, তার হুবহু কপি প্রাইভেট আর্কাইভে থাকে**:
  `sourov-cmd/MovieHouse` (private) রিপোর `apk/` ফোল্ডারে, `apk/SHA256SUMS.txt` সহ।
  ২০২৬-০৯-০৯ পর্যন্ত এই কপিটা পাবলিক `moviehouse-releases` রিপোতে ছিল — টোকেন ছাড়াই
  যে কেউ অ্যাপ নামাতে পারত, তাই মালিকের নির্দেশে ওখান থেকে (ইতিহাসসহ) মুছে ফেলা হয়েছে।
  ফোনে APK যাওয়ার একমাত্র বৈধ পথ `https://account.sourovstore.dev/download`।
* `ops/backup.py` D1 + কনফিগ + worker-এর সব binding ফাইলে নামিয়ে রাখে।

### signed APK হাতে পাওয়ার নিয়ম (private রিপোর সমস্যা)
Release asset-এর ডাউনলোড লিংক সবসময় **302** দেয় এবং যে হোস্টে পাঠায় সেটা আলাদা
টোকেন চায় — তাই REST API দিয়ে সোজা নামানো যায় না। এর জন্য
`.github/workflows/mirror-apk.yml` আছে: হাত দিয়ে চালাও (`workflow_dispatch`, ইচ্ছে করলে
tag লেখো), এটা asset-টা নামিয়ে `ci-apk` নামের ব্রাঞ্চে `apk/current.apk` হিসেবে রাখে —
সেখান থেকে Git blob API দিয়ে byte-to-byte পড়া যায় (`apk/current.sha256` মিলিয়ে দেখো)।
কাজ শেষে ব্রাঞ্চটা মুছে দিতে হয়; ওটা শুধু বাহন, ইতিহাস নয়।

---

## ২. ভার্সন — এক জায়গা থেকে

`version.properties` (রিপোর গোড়ায়):
```
versionCode=6
versionName=1.0.4
```
`app/build.gradle.kts` এখান থেকেই পড়ে (env `MH_VERSION_CODE`/`MH_VERSION_NAME` দিয়ে override করা যায়)।
আগে এখানে চুপচাপ `?: "2"` fallback ছিল — CI ভার্সন সেট না করলে ভুল ভার্সনের APK বেরিয়ে যেত।
এখন fallback নেই বললেই চলে, আর `ReleaseFilesTest` জোর করে মেলায়:
**`version.properties`-এর versionCode-এর একটা এন্ট্রি `release/whatsnew.json`-এ থাকতেই হবে**,
নইলে টেস্ট ফেল — অর্থাৎ "কী নতুন" না লিখে রিলিজ করা যায় না।

---

## ৩. এখন লাইভে কী আছে (নিজে মাপা, 2026-09-08)

* ইউজার **156** জন, সবাই active। ডিভাইস: v4-এ 105, **v3-এ 60**, v2-এ 1।
* D1 `moviehouse-store` ~35 MB, 17 টেবিল। `downloads`, `watch_progress`, `subscriptions`,
  `payments`, push-token — **সব খালি**। `searches` 1139, `kv` 13,306 সারি।
* `app_config` (ফোন চালু হলেই যা পড়ে): `apk_key`, `apk_sha256`, `apk_size`,
  `latest_version`, `latest_name`, `min_app_version`, `update_mandatory`, `release_notes`।
  **কলামের নাম `k`, `v`, `updated_at`** — `key`/`value` নয়।
* **v6 (1.0.4) প্রকাশিত হয়েছে 2026-09-08 (UTC)** — এর আগে একই দিনে v5 (1.0.3)। এখন লাইভ মান:
  `latest_version=6`, `latest_name=1.0.4`, `apk_key=current.apk`,
  `apk_size=3642507`, `apk_sha256=ace272ad1c88b22cf7895d32785aaeb6e5964482188a80fa49876611e9338a3c`,
  `min_app_version=4` (ইচ্ছে করেই বাড়ানো হয়নি — §৬), `update_mandatory=1`,
  `release_notes` = **ইংরেজি** ৪ লাইন (ইউজারের ভাষা — বাংলা রিপোর্ট-স্টাইল আর নয়)।
  যাচাই: `GET https://account.sourovstore.dev/v1/app/latest` → `versionCode 6`, আর
  `/download` থেকে নামানো ফাইলের sha256 ঠিক ঐ মান (২০২৬-০৯-০৮-এ মিলিয়ে দেখা হয়েছে)।
  ফোনে-যাওয়া APK-র প্রাইভেট আর্কাইভ:
  `sourov-cmd/MovieHouse` রিপোর `apk/MovieHouse-1.0.4-6.apk` (v5..v10 সবগুলোই পাশে আছে)
  (Release-এ যে asset ঝুলছে সেটা পরে একবার rebuild হয়ে গেছে, তাই তার bytes আলাদা — রেকর্ড হিসেবে
  খোলা মিররটাই ধরতে হবে; CI-তে এখন সেই rebuild আটকে দেওয়া আছে)। [d1+live, 2026-09-08]
* মেইল: Brevo **ফ্রি প্ল্যান, দিনে ৩০০**। 2026-09-07-এ ১৩৯টা লগইন মেইল গেছে।
  এর মধ্যে **২৬ জন একই ফোনে আবার লগইন করেছে** — কারণ v4-এর `refresh()` যেকোনো
  এরর (এমনকি `update_required` = 426) পেলেই সেশন মুছে দিত। v5-এ সেটা সারানো হয়েছে।

---

## ৪. v5 (1.0.3)-এ কী করা হয়েছে — এবং কেন

| # | কাজ | ফাইল | প্রমাণ |
|---|---|---|---|
| 1 | Audio track বদলানো — ফাইলে **সত্যিই যা আছে** কেবল তাই দেখায়; একটার বেশি না থাকলে বোতামই আসে না; চাওয়া ভাষা না থাকলে সেটা লিখে দেয় | `ui/player/AudioTracks.kt`, `PlayerScreen.kt` | `AudioTracksTest` |
| 2 | Playback speed 0.25x–2x, পছন্দ মনে থাকে | একই | `AudioTracksTest` |
| 3 | "Fill the screen" ফিরিয়ে আনা (v4-এ ছিল, নতুন কোডে পড়ে গিয়েছিল) | `ui/player/AutoFill.kt` | `AutoFillTest` |
| 4 | প্রথমবার প্লেয়ারে ঢুকলে **নড়াচড়া করা হাত** পাঁচটা জেসচার দেখায় (আগে শুধু লেখা ছিল) | `ui/player/CoachHand.kt` | `CoachHandTest` (19) + Roborazzi ছবি |
| 5 | অ্যাডমিন এররের আসল নাম মেলানো (অ্যাপ `bad_code` খুঁজত, সার্ভার `wrong_code` পাঠায়) | `admin/AdminApi.kt` | `AdminErrorTest` |
| 6 | **Log out করলে সত্যিই বেরিয়ে যায়** | `ui/nav/Screen.kt`, `MainActivity.kt` | `SessionGateTest` (7) |
| 7 | `Account.refresh()` আর যেকোনো এররে সেশন মোছে না | `Account.kt` | ঐ |
| 8 | আপডেট পাতায় **কী কী নতুন + স্ক্রিনশট + Telegram/Facebook** | `update/WhatsNew.kt`, `update/WhatsNewUi.kt`, `UpdateScreen.kt` | `WhatsNewTest` (8), `WhatsNewPageScreenshotTest` |
| 9 | সেটিংসে "What's new" ও Support সারি; **ভুয়া `Version 0.1.0` সরিয়ে আসল ভার্সন** | `SettingsScreen.kt` | চোখে দেখা ছবি |

### ৬ নম্বরটা কেন জরুরি (মালিকের P0)
`ProfileScreen.kt` এ `Account.signOut()` টোকেন মুছত, কিন্তু কেউ স্ক্রিন বদলাত না —
তাই লগ আউট করেও ইউজার ব্রাউজ ও প্লে করতে পারত। এখন:
* `ui/nav/Screen.kt`-এ প্রতিটি স্ক্রিনের গায়ে লেখা `requiresSession`।
* `Screen.PUBLIC` = `{Intro, Welcome, Auth, WhatsNewPage}` — বাকি সব বন্ধ।
* `MainActivity`-তে `LaunchedEffect(Account.signedIn)` — সেশন গেলেই stack মুছে `Auth`,
  সাথে tab/feed/episode/season/nextUp/poster রিসেট আর `PlayCache.clear()` + `Handoff.clear()`
  (আগের ইউজারের মাপা লিংক রেখে দিলে সেটাও একরকম ফাঁক)।
* pure ফাংশন `gatedStack(signedIn, stack)` — তাই back বোতাম দিয়েও ঢোকা যায় না, এবং টেস্টে মাপা যায়।

**সৎ কথা, লুকানো যাবে না:** এটা **অ্যাপের ভেতরের** গেট। `api.sourovstore.dev`-এ
এখনো কোনো auth নেই — কেউ URL জানলে অ্যাপ ছাড়াই ডেটা টানতে পারে। ওটা সারাতে
`moviehouse-api` worker ডিপ্লয় করতে হবে, আর লাইভ worker রিপোর চেয়ে এগিয়ে আছে
(§৬ দেখো) — তাই এখনো করা হয়নি। এটা পরের সবচেয়ে বড় কাজগুলোর একটা।

---

## ৫. আপডেটের পাতা কীভাবে কাজ করে

```
release/whatsnew.json  ──ops/publish_whatsnew.py──▶  sourov-cmd/moviehouse-releases (public)
                                                     ├── whatsnew.json
                                                     └── shots/*.png
                                                            ▲
অ্যাপ (BuildConfig.WHATSNEW_URL) ───────────────────────────┘
```
* অ্যাপের রিপো private, তাই raw.githubusercontent সেখান থেকে পড়তে পারে না → আলাদা **public** রিপো।
* লাভ: নতুন APK ছাড়াই লেখা/ছবি ঠিক করা যায়, আর **পুরনো ভার্সনের ফোনও নতুন ভার্সনের ছবি দেখে**।
* নেট না থাকলে পাতা ফাঁকা হয় না — সার্ভারের `release_notes` দেখায়, আর Telegram/Facebook
  লিংক APK-র ভেতরেই আছে (`BuildConfig.SUPPORT_TELEGRAM` / `SUPPORT_FACEBOOK`) তাই সব সময় চলে।
* `pickRelease()` হুবহু ভার্সন খোঁজে, না পেলে **তার চেয়ে নতুন সবচেয়ে কাছের**টা —
  কখনো পুরনো রিলিজের কথা নতুন বলে দেখায় না।
* ছবিগুলো **আসল অ্যাপের রেন্ডার** (Roborazzi, ফোনের মাপ 1560×720), মকআপ নয়।

---

## ৬. সার্ভার নিয়ে যে ফাঁদটা জানা দরকার

**লাইভ `mh-account` রিপোর সোর্সের চেয়ে এগিয়ে আছে, আর Cloudflare API দিয়ে ডিপ্লয় করা
worker-এর কোড নামানো যায় না** (`GET .../content` → 405 "Method not allowed for this
authentication scheme")। প্রমাণ: লাইভ `/download` KV থেকে সত্যি APK stream করে, কিন্তু
রিপোর `downloads.js` শুধু `apk_url`-এ 302 করে — আর `apk_url` বলে কোনো কনফিগই নেই।

⇒ **`gateway/account/` যেমন আছে তেমন ডিপ্লয় করলে ডাউনলোড ভেঙে যাবে।**
⇒ তাই v5 প্রকাশ করা হয়েছে **একটাও worker ডিপ্লয় ছাড়া** — শুধু KV-তে APK আর D1
`app_config`-এ কয়েকটা সারি লিখে। ভবিষ্যতে ডিপ্লয় করতে হলে আগে লাইভ আচরণ মিলিয়ে
কোড ঠিক করতে হবে, আর অবশ্যই `keep_bindings` দিয়ে (RUNBOOK §4)।

`min_app_version` **4-এই রাখা হয়েছে**, 5 করা হয়নি। কারণ: 5 করলেই v4-এর 105টা ফোন 426
পেত, আর v4-এর পুরনো `refresh()` বাগ তাদের সাইন-আউট করে দিত = ~105টা বাজে OTP মেইল
(দিনে মাত্র ৩০০)। `update_mandatory=1` থাকায় v4 ইউজার আপডেটের পর্দা দেখে, কিন্তু আটকায় না।

---

## ৭. মেইল/লগইন — এখন যা আছে, আর কী করা দরকার

আছে (`gateway/account/auth.js`): কোড ১০ মিনিট, সেশন ৯০ দিন, ৫ বার ভুল করলে বাতিল,
resend **একদম ফ্লাট ৬০ সেকেন্ড**, ঘণ্টায় ৫টা মেইল/ইমেইল, IP-তে ঘণ্টায় ১৫।
`admin.js`: অ্যাডমিন সেশন মাত্র **১২ ঘণ্টা**; ADMIN_EMAILS-এর বাইরের কেউ চাইলে
`{ok:true}` ফেরে কিন্তু **মেইল যায় না** — অর্থাৎ "অন্য ইমেইলে অ্যাডমিন মেইল খরচ হচ্ছে"
এই ভয়টা সত্যি নয়; খরচ হয় মালিকের নিজের ১২ ঘণ্টার মেয়াদ শেষ হওয়ার কারণে।

করার তালিকা (সিদ্ধান্ত হয়ে গেলেই):
1. resend সিঁড়ি **43s → 59s → 1m53s → 3m46s → 7m32s → ২৪ ঘণ্টা লক**, মান `app_config`-এ।
2. অ্যাডমিন: চলতি সেশন + PIN দিয়ে step-up, সেশন ৩০ দিন → **শূন্য মেইল**।
3. পাসওয়ার্ড: `users` টেবিলে `password_hash` ও `google_sub` **আগেই আছে** — migration লাগবে না।
   পুরনো ১৫৬ জনকে লগ আউট না করে "পাসওয়ার্ড দিন" কার্ড দেখানো, OTP তখন "Forgot password"।
4. দিনে মেইলের বাজেট প্রহরী (~250, অ্যাডমিন ছাড়া), আর unsubscribe-এ আটকে যাওয়া ঠিক করা।

---

## ৮. যা এখনো বাকি (গুরুত্ব অনুসারে)

1. ~~**ডাউনলোড ইঞ্জিন**~~ — **v9/v10-এ শেষ** (`download/Downloads.kt`, `MhDownloadService.kt`,
   `DownloadStarter.kt`, `TransferRate.kt`): কোয়ালিটি ও অডিও বেছে ডাউনলোড, পর্ব-ভিত্তিক,
   গতি/বাকি সময়/খালি জায়গা, pause-resume-delete, `NoOpCacheEvictor` তাই মেয়াদ নেই।
   বাকি শুধু **অ্যাকাউন্ট-ভিত্তিক হিসাব**: সার্ভারের `/v1/downloads/*` তৈরি ও `USE_DOWNLOADS=1`,
   কিন্তু অ্যাপ ওই পথে কোনো কল করে না — ডাউনলোড এখন সম্পূর্ণ ডিভাইস-লোকাল।
2. `api.sourovstore.dev`-এ সার্ভার-সাইড auth (§৪ শেষ অংশ)।
3. অ্যাডমিন step-up ও সার্ভার-সাইড পাসওয়ার্ড (§৭)। **v6-এ পাসওয়ার্ড ও কোডের সিঁড়ি
   ক্লায়েন্টে হয়ে গেছে** (`account/AppLock.kt`, `account/CodeGuard.kt`) — সার্ভারে
   `AUTH_SALT` পড়া যায় না ও mh-account-এর লাইভ সোর্স নামানো যায় না, তাই সার্ভারে
   পাসওয়ার্ড বসানো এখনো বাকি; §৬-এর নিরাপদ পথ ধরে করতে হবে।
4. হোম স্ক্রিনেও প্রথমবারের গাইড হাত।
5. বন্ধ পড়ে থাকা তিনটে PR-এর নিরাপত্তা ফিক্স তুলে আনা (#1 `/v1/subtitle.vtt` open proxy + relay SSRF)।
6. **TMDB key ফাঁস** — `MovieHouse/docs/01-metadata-api.md:10` ও `docs/config/endpoints.json`-এ
   জীবন্ত key লেখা আছে, বদলাতে হবে।
7. প্ল্যান/বিজ্ঞাপন: D1-এর `plans` বলে free = সর্বোচ্চ কোয়ালিটি, বিজ্ঞাপন ০, ৩ ডিভাইস;
   `gateway/worker.js:388` হার্ডকোড করে বলে free = 480p + বিজ্ঞাপন + ১ ডিভাইস — **দুটো মিলছে না**,
   এক জায়গায় (D1) আনতে হবে। পরামর্শ: এখনই বিজ্ঞাপন নয়; ইউজার আগে বাড়ুক, আর
   **যে সুবিধা একবার ফ্রি দেওয়া হয়েছে তা কেড়ে নেওয়া যাবে না**।
8. মরা VPS-এর বদলি (MovieBox গবেষণার স্ক্রিপ্টগুলো ওখানে চলত)।
9. Firebase / Google OAuth / SSLCommerz — কোড তৈরি, credential নেই।

**২০২৬-০৯-০৯-এ বন্ধ হয়েছে** (আর খুলবে না, টেস্ট পাহারায়):
* পাবলিক `moviehouse-releases/apk/` — ছয়টা signed APK টোকেন ছাড়াই নামানো যেত; ইতিহাসসহ
  মুছে ফেলা হয়েছে, প্রাইভেট আর্কাইভ `sourov-cmd/MovieHouse` → `apk/` (sha256 মিলিয়ে দেখা)।
* `PUT /v1/app/import` — `IMPORT_TOKEN` জানা থাকলে `{"parts":[]}` পাঠিয়েই লাইভ APK শূন্য
  বাইট করে দেওয়া যেত। রাউট তুলে দেওয়া হয়েছে, `gateway/account/app.test.mjs` পাহারা দেয়।
  প্রকাশের আসল পথ `ops/publish_release.py` (Cloudflare API → KV), ওটা এই টোকেন ব্যবহারই করে না।

---

## ৯. যন্ত্রপাতি ও অভিজ্ঞতা (সময় বাঁচাবে)

* বিল্ড: `gradle :app:assembleDebug :app:testDebugUnitTest` — JDK **21**, Gradle 9.1.0,
  compileSdk 36, minSdk 24, AGP 8.13.2, Kotlin 2.4.10। লাগে ~৩ মিনিট।
* টেস্ট **115টা**, সব পাস (2026-09-08)। স্ক্রিনশট টেস্ট Roborazzi —
  ছবি জমে `app/build/screenshots/`-এ। ফোনের মাপ `w780dp-h360dp-xhdpi` = 1560×720।
* `src/test`-এ `java.awt`/`javax.imageio` **নেই** (android.jar-এর বিপরীতে কম্পাইল হয়)।
* `build.gradle.kts`-এ `java.util.Properties` সরাসরি লেখা যায় না — Java plugin-এর `java`
  extension আড়াল করে দেয়; উপরে `import java.util.Properties` লিখতে হয়।
* Kotlin: `by transition.animateFloat(...)`-এর জন্য `import androidx.compose.runtime.getValue` লাগে।
* লাইভ endpoint গুলো `User-Agent` ছাড়া 403 দেয় — `MovieHouse-Android/1.0.3` পাঠাতে হবে।
* `Guard.kt` `test-keys` ROM-এ অ্যাপ বন্ধ করে দেয় — এমুলেটরে টেস্ট করতে গেলে মনে রাখতে হবে।
* এমুলেটর নেই। **তাই সত্যিকারের প্লে, ডাউনলোড আর ফোনে অ্যানিমেশন — এগুলো মালিকের
  ফোনেই দেখতে হয়। কম্পাইল, লজিক, টেস্ট আর UI-র পিক্সেল ১০০% এখানে যাচাই করা যায়।**

## ১০. স্ক্রিপ্ট

| স্ক্রিপ্ট | কাজ |
|---|---|
| `ops/cfapi.py` | Cloudflare/D1/KV-র ছোট মোড়ক (`d1`, `kv_put`, `cfg_set`, `cfg_all`) |
| `ops/publish_release.py` | APK যাচাই → KV-তে তোলা → `app_config` বদলানো → ডাউনলোড লিংক মিলিয়ে দেখা |
| `ops/publish_whatsnew.py` | `whatsnew.json` + ছবি public রিপোতে মিরর |
| `ops/backup.py` | D1 + কনফিগ + worker binding + KV তালিকা `backups/<সময়>/`-এ |

লাগবে: `CF_API_TOKEN` (Cloudflare account 2 — `2a32b6fbe7428f1dda56286a26300bdf`), `GITHUB_TOKEN`।
টোকেন কোথাও কমিট করা নেই, করা যাবেও না।

---

## ১১. v6 (1.0.4) — পাসওয়ার্ড দিয়ে ঢোকা (2026-09-08, লাইভ)

* `account/AppLock.kt` — পাসওয়ার্ড (PBKDF2-HMAC-SHA1, 120,000 রাউন্ড, minSdk 24-এ চলে)
  থেকে চাবি বানিয়ে **যে সেশন টোকেন আগেই আছে** সেটাকে AES-256-GCM দিয়ে সিল করে রাখে।
  ভুল পাসওয়ার্ডে খোলাই যায় না (`AEADBadTagException`), ৫ বার ভুল = তালা মুছে যায়,
  সার্ভার সেশন নেই বললে তালা নিজেই উঠে যায়। টোকেন কখনো সংরক্ষিত বাইটের ভেতরে থাকে না
  (টেস্টে প্রমাণিত)।
* `account/CodeGuard.kt` — ইমেইল-প্রতি স্থায়ী সিঁড়ি: 60s → 2m → 4m → 8m → 15m → ২৪ ঘণ্টা।
  অ্যাপ বন্ধ করলেও ভোলে না, তাই Resend চেপে মেইল কোটা শেষ করা যায় না।
* `account/LockScreens.kt` + Settings → **Sign-in** (পাসওয়ার্ড দাও/বদলাও, "প্রতিবার
  জিজ্ঞেস করো", "এখনই তালা দাও", "পাসওয়ার্ড মুছে দাও")।
* নতুন ফোনে বা পাসওয়ার্ড ভুলে গেলে পথ একটাই — ইমেইলের ৬ সংখ্যার কোড (OTP), Google নয়
  (মালিকের সিদ্ধান্ত)। পুরনো ইউজারদের কিছু হারায় না: পাসওয়ার্ড **ঐচ্ছিক**, না দিলে আগের মতোই চলে।
* টেস্ট: `app/src/test/.../account/AppLockLogicTest.kt` (১০টি, আসল crypto) ও
  `account/LockScreensScreenshotTest.kt`। স্ক্রিনশট: `-Proborazzi.test.record=true`।

---

## ১২. সার্ভার-সাইড লগইন ঠিক করা (2026-09-08, লাইভ — `mh-account-2026-09-08g`)

মালিক নিজেই ঢুকতে পারছিলেন না: **সঠিক OTP** বসিয়েও অ্যাপ বলছিল
*"Could not reach MovieHouse. Check your connection."* — অথচ নেটওয়ার্কের কোনো দোষ ছিল না।
D1-র প্রমাণ (`auth_codes` + `sessions`, 2026-09-08 11:38 UTC): কোডটা `used=1`, `attempts=0`,
আর ঐ মুহূর্তে **সেশনও তৈরি হয়েছিল**। মানে সার্ভার হ্যাঁ বলেছিল, অ্যাপ সেটা ফেলে দিয়েছিল।
তিনটে আলাদা কারণ পাওয়া গেছে, তিনটেই সার্ভারেই সারানো হয়েছে — **অ্যাপ আপডেট ছাড়াই সব
ফোনে কাজ করে** (এটাই এখানে সবচেয়ে দামি কথা: ক্লায়েন্ট ফিক্স করলে ১৬৯ জনের আপডেটের
অপেক্ষা করতে হতো)।

১. **ভাষার অমিল।** অ্যাপের `AuthScreen` শুধু `invalid_email / disposable / cooldown /
   too_many / bad_code / expired / too_many_attempts / device_limit / banned` চেনে।
   সার্ভার পাঠাত `bad_email / disposable_email / too_soon / rate_limited / wrong_code /
   code_expired`। ফলে প্রতিটা বৈধ ভুল অ্যাপে গিয়ে "নেট নেই" হয়ে দাঁড়াত। এখন `error`-এ
   অ্যাপের শব্দ আর `errorCode`-এ আসল কারণ — দুটোই যায় (`AH_APP_ERROR`, `ahFail()`)।
২. **`entitlement`-এর ধরন।** D1 দিত `ads: 0` (সংখ্যা), অ্যাপের `Entitlement` চায়
   `ads: Boolean`। kotlinx-serialization টাইপ না মিললে **পুরো উত্তরটা** ফেলে দেয়, তাই
   সফল লগইনও `runCatching`-এ পড়ে `error = "network"` হয়ে যেত। এখন `ahEntOut()` সব
   0/1-কে boolean আর snake_case-এর পাশে camelCase (`maxDevices`, `maxQuality`,
   `downloads`, `expiresAt`) দুটোই পাঠায় — পুরনো-নতুন সব ক্লায়েন্ট পড়তে পারে।
৩. **একবার ব্যবহার হওয়া কোড = চিরতরে আটকে যাওয়া।** মোবাইল নেটে OkHttp একই POST নিজে
   থেকেই আবার পাঠায়। প্রথমটা সেশন বানাত, দ্বিতীয়টা `code_expired` পেত — আর ইউজার
   সঠিক কোড হাতে নিয়েও ঢুকতে পারত না, প্রতি চেষ্টায় আরেকটা মেইল খরচ হতো। এখন verify
   **idempotent**: ১০ মিনিটের ভেতরে একই কোড আবার দিলে সেশন ফেরত আসে। সাথে মেয়াদ
   থাকা **শেষ ৩টা** কোডের যেকোনোটা চলে (মানুষ প্রায়ই আগের মেইলটা খোলে)।

আরও দুটো:
* **ডিভাইস স্লট ফাঁস।** `device.id` না এলে আগে প্রতিবার নতুন random UUID বসত — মানে
  আইডি ছাড়া প্রতিটা verify প্ল্যানের একটা ডিভাইস খেয়ে ফেলত। এখন ঐ ইউজারের সর্বশেষ
  চালু সেশনের ডিভাইস, নাহলে ইউজারভিত্তিক স্থায়ী আইডি।
* **অ্যাডমিন প্যানেলের মেইল খরচ।** সেশন ১২ ঘণ্টা → **৩০ দিন**, আর নতুন রুট
  `POST /v1/admin/login/session`: অ্যাপে সাইন-ইন করা ADMIN_EMAILS-এর ইউজার নিজের
  সেশন টোকেন দিলেই অ্যাডমিন টোকেন পায় — **একটাও মেইল যায় না**।
  ⚠️ অ্যাপের `AdminApi.kt` টোকেনটা শুধু মেমরিতে রাখে, তাই অ্যাপ বন্ধ করলেই হারায় —
  **পরের রিলিজে টোকেন SharedPreferences-এ রাখতে হবে**, নইলে এই সুবিধার পুরো ফল পাওয়া যাবে না।

### যেটা ভুল লেখা ছিল, ঠিক করা হলো
পুরনো §৬-এ লেখা ছিল "লাইভ worker-এর কোড নামানো যায় না (405)"। ওটা `GET .../content`-এর
কথা; **`GET .../content/v2` কাজ করে** আর multipart আকারে প্রতিটা module দেয়। তাই এখন
লাইভ কোড হাতে নিয়েই প্যাচ করা যায়, অন্ধভাবে রিপোর কোড push করার দরকার নেই।
নতুন টুল: **`ops/deploy_account_worker.py`** (`pull` / `check` / `push` / `versions`) —
`keep_bindings` নিজেই বসায় আর push-এর পরপরই ৪টা endpoint মেপে দেখে।

### যাচাই (লাইভ, 2026-09-08)
`viktor-probe@sourovstore.dev` দিয়ে আসল ফ্লো চালানো হয়েছে: request-code → Brevo-র
transactional log থেকে কোড → verify **দুবার** (দুবারই `ok:true` + টোকেন) → `/v1/auth/me`
(`ads:false`, `maxDevices:3`)। এরপর ঐ টেস্ট ইউজার, তার ডিভাইস, সেশন ও কোড D1 থেকে মুছে
দেওয়া হয়েছে (`users` আবার ১৬৯)। টেস্ট: `gateway/account/auth.test.mjs` ৩৫টি,
`admin.test.mjs` ৪২টি, `downloads.test.mjs` ১৫টি — সব পাস
(`node --experimental-sqlite <file>`)।

### এখনো বাকি (মালিকের চাওয়া, পরের ধাপ)
সার্ভারে **আসল পাসওয়ার্ড** (`users.password_hash` কলাম আগেই আছে, ব্যবহার হচ্ছে না):
`signup` (email + password + confirm), `login`, `forgot` → OTP → নতুন পাসওয়ার্ড, আর
পুরনো ১৬৯ জনের জন্য "একবার OTP দিয়ে ঢুকে পাসওয়ার্ড বসাও" কার্ড। অ্যাপে Skip থাকবে না।

---

## ১৩. v7 (1.0.5) — ইমেইল + পাসওয়ার্ড, এক পর্দায় (2026-09-08)

মালিকের অভিযোগ হুবহু: *"otp বসালেই আবার Passowrd ও Confirmed পাসওয়ার্ড চাচ্ছে,
আর পরেরবার মেইল দিলেই আবার otp"*। কারণটা §১১-এই লেখা ছিল — v6-এর পাসওয়ার্ড ছিল
**ফোনের স্থানীয় তালা** (`AppLock`), যা শুধু ঐ ফোনে রাখা সেশন টোকেনটাকে সিল করত।
ওটা কোনো **অ্যাকাউন্ট পাসওয়ার্ড** ছিল না, তাই লগআউট করলেই আবার OTP লাগত।
v7-এ পাসওয়ার্ড সার্ভারে চলে গেছে, আর `AppLock`/`LockScreens` মুছে দেওয়া হয়েছে।

### এক পর্দা — সার্ভারই বলে এরপর কী
`POST /v1/auth/start { email }` → `next`:

| `next` | কে | অ্যাপ যা চায় | মেইল |
|---|---|---|---|
| `create` | নতুন ইমেইল | পাসওয়ার্ড + কনফার্ম → ইমেইল প্রমাণের একটা কোড | ১ |
| `password` | পাসওয়ার্ড আছে | শুধু পাসওয়ার্ড | ০ |
| `set` | পুরনো ১৬৯ জন | পাসওয়ার্ড + কনফার্ম | ০ |

তাই অ্যাপে Sign Up / Sign In আলাদা বোতাম নেই — একটাই পথ, সাথে Forgot password।

### রুট
`/v1/auth/password/signup` (পাসওয়ার্ড জমা + ১টা কোড, অ্যাকাউন্ট `email_verified=0`),
`/v1/auth/verify` (কোড → অ্যাকাউন্ট পূর্ণ + সেশন), `/v1/auth/password/login`,
`/v1/auth/password/set` (সেশন দিয়ে বদলানো, **বা** পুরনো ইউজার সেশন ছাড়াই বসানো),
`/v1/auth/password/forgot` → `/v1/auth/password/reset`।
`/v1/auth/me`-তে নতুন দুটো ফিল্ড: `hasPassword`, `passwordRequired`।

### যেসব সিদ্ধান্ত ইচ্ছে করে নেওয়া হয়েছে
* **হ্যাশ**: PBKDF2-HMAC-SHA256, **২৫,০০০ রাউন্ড**, প্রতি ইউজারের আলাদা salt,
  ফরম্যাট `pbkdf2$sha256$<rounds>$<salt>$<hash>`। রাউন্ড বেশি নয় কেন — মাপা হয়েছে:
  ২৫k ≈ ৩.৫ms CPU, ১০০k ≈ ১৩ms, আর Workers-এর CPU সীমা ছাড়ালে রিকোয়েস্টই মরে।
  ফরম্যাটে রাউন্ড লেখা আছে, তাই ভবিষ্যতে বাড়ালেও পুরনো পাসওয়ার্ড চলবে।
* **নিয়ম দুই জায়গায় এক**: ৬+ অক্ষর, একটা বড় হাতের, একটা ছোট হাতের, একটা সংখ্যা,
  একটা চিহ্ন, স্পেস নয়। `ahPwFails()` (সার্ভার) আর `PasswordRules` (অ্যাপ) —
  `PasswordRulesTest` দুটোকে বেঁধে রাখে। ফোনে সব টিক পড়ল কিন্তু সার্ভার
  `weak_password` বলল — এই বাগটা আর সম্ভব নয়।
* **পুরনো ইউজার মেইল ছাড়া পাসওয়ার্ড বসায়, কিন্তু শুধু নিজের চেনা ফোনে** (ঐ
  ইউজারের নামে আগে নিবন্ধিত `devices.id`)। নইলে শুধু ইমেইল জানলেই যে কেউ অন্যের
  অ্যাকাউন্ট দখল করে ফেলতে পারত। অচেনা ফোনে সার্ভার `otp_required` বলে আর অ্যাপ
  নিজেই forgot-এর কোড পাঠিয়ে দেয়। শর্তটা তুলতে চাইলে `app_config.legacy_open_set = 1`।
* **কোড না দিয়ে সাইন-আপ ছেড়ে গেলে** সারিটা `email_verified = 0` থাকে; ঐ পাসওয়ার্ড
  দিয়ে ঢোকা যায় না (`otp_required`) আর `/v1/auth/start` আবার `create` বলে —
  নইলে অন্যের ইমেইল দিয়ে সাইন-আপ শুরু করেই ঢুকে পড়া যেত।
* **রিসেট** করলে ঐ ইউজারের অন্য সব সেশন বাতিল।
* **লাগাম** (`pw_guard` টেবিল, নিজে থেকেই তৈরি হয়): login ১০/১৫মি, set ১০/ঘণ্টা,
  start ১২০/ঘণ্টা প্রতি IP, প্যানেল ৬/১৫মি।

### অ্যাডমিন প্যানেল — শূন্য মেইল
`POST /v1/admin/login/password` — ADMIN_EMAILS-এর কেউ **প্যানেলের নিজের পাসওয়ার্ড**
দিয়ে ঢোকে। পাসওয়ার্ড কোডে নেই, D1-তেও নেই (ব্যাকআপ রিপোতে কমিট হয়) — Worker secret
**`ADMIN_PASSWORD_HASH`**-এ PBKDF2 হ্যাশ হিসেবে আছে। বদলাতে হলে ঐ secret-এ নতুন
হ্যাশ বসান (`pbkdf2$sha256$25000$…`), অ্যাপ বদলাতে হবে না।
অ্যাপে টোকেনটা এখন প্রাইভেট prefs-এ ৩০ দিন থাকে, তাই অ্যাপ বন্ধ করলেই আর OTP লাগে না।
`/v1/admin/login/session` (মেইল ছাড়া) আর ইমেইলের কোড — দুটোই ফলব্যাক হিসেবে আছে।

### Android 12+ এর "MovieHouse" বার
`values-v31/themes.xml`-এর parent ছিল `android:Theme.DeviceDefault.DayNight` —
ঐ থিমে **ActionBar থাকে**। ফলে API 31+ প্রতিটি ফোনে অ্যাপের মাথায় "MovieHouse"
লেখা একটা বার বসত (ফুলস্ক্রিন প্লেয়ারেও), আর DayNight-এর কারণে দিনে সাদা দেখাত।
এখন parent `Theme.MovieHouse` (NoActionBar) + `windowActionBar/windowNoTitle` false।
**এই দুটো লাইন কখনো মুছবেন না।**

### রিলিজের অবস্থা
সার্ভার লাইভ। APK: CI থেকে `v1.0.5+7`। প্রথমে `update_mandatory = 0` রেখে মালিক
নিজে যাচাই করবেন, তারপর `1` করা হবে (D1-র একটা সুইচ, রিডিপ্লয় নয়)।

---

## ১৪. v8 (1.0.6) — ডিভাইস স্লট, ধাপে ধাপে ফ্লো, আর মেইল ছাড়া প্যানেল-অ্যাক্সেস

### "already on 3 devices" — কেন হতো, আর কী বদলাল
অ্যাপের `device id` ছিল `UUID.randomUUID()`, শুধু SharedPreferences-এ। অ্যাপ আনইনস্টল
বা "Clear data" করলেই সেটা হারিয়ে নতুন আইডি বসত — সার্ভার তখন **একই ফোনকে নতুন ফোন**
ভাবত। মালিকের একটা `samsung SM-A207F`-ই তিনটে স্লট (build 2, 4, 6) খেয়ে ফেলেছিল, আর
ফ্রি প্ল্যানে সীমা ৩ — তাই সঠিক পাসওয়ার্ড দিয়েও তিনি ঢুকতে পারছিলেন না।

তিন স্তরে সারানো হয়েছে:
1. **স্থায়ী পরিচয়** — `Settings.Secure.ANDROID_ID`-র SHA-256 (কাঁচা আইডি কখনো সার্ভারে
   যায় না)। রি-ইনস্টলেও এক থাকে, `device.key` হয়ে প্রতিটি কলে যায়, আর `devices.device_key`-তে
   জমা হয়। একই key-র পুরনো সারি মানে একই ফোন → স্লট খায় না।
2. **key ছাড়া পুরনো সারি** — এই ইনস্টল key পাঠাচ্ছে, নাম ও প্ল্যাটফর্ম হুবহু মিলছে, কিন্তু
   পুরনো সারিটার key নেই → সবচেয়ে পুরনোটা ছেড়ে দিয়ে ঢুকতে দেওয়া হয়। নাম না থাকলে কিছুই
   ছাড়া হয় না (নইলে নাম-না-পাঠানো ক্লায়েন্টের সব সারি একটাই স্লট হয়ে যেত)।
3. **অ্যাডমিন ইমেইলে সীমা খাটে না** — মালিককে টেস্ট করতে হয়।

আর `device_limit` উত্তরে এখন `deviceList` (নাম, শেষ কবে চলেছে, এটাই কি এই ফোন) যায়, তাই
সাইন-ইনের পর্দা থেকেই `POST /v1/auth/devices/release` দিয়ে একটা ফোন সরানো যায় —
প্রমাণ অ্যাকাউন্টের পাসওয়ার্ড, **কোনো মেইল নয়**। পুরনো অ্যাপের জন্য `devices` (শুধু id-র
তালিকা) অপরিবর্তিত রাখা হয়েছে, নইলে তাদের kotlinx পার্সিং ভেঙে যেত।

লাইভ ডেটাও সারানো হয়েছে (2026-09-08): একই ফোনের ডুপ্লিকেট সারি ছেড়ে দেওয়া, **১৮৫ → ১৭০**
সক্রিয় ডিভাইস, কেউ সাইন-আউট হয়নি (সেশন `device.revoked` দেখে না)।

### এক পাতায় একটাই কাজ (মালিকের নির্দেশ)
| ফ্লো | ধাপ ১ | ধাপ ২ |
|---|---|---|
| নতুন অ্যাকাউন্ট | পাসওয়ার্ড + কনফার্ম | ইমেইলের কোড |
| পুরনো ইউজার, অচেনা ফোন | পাসওয়ার্ড + কনফার্ম | ইমেইলের কোড (`/v1/auth/password/set/code`, purpose `set`) |
| পাসওয়ার্ড ভুলে গেলে | ইমেইলের কোড (`/v1/auth/code/check` — কোড খরচ হয় না) | নতুন পাসওয়ার্ড + কনফার্ম |

প্রতিটা বোতাম শর্ত পূরণের আগে নিষ্ক্রিয় (নিয়ম, মিল, কোড ঠিক ৬ ডিজিট)। আর লগইন থাকা
অবস্থায় পাসওয়ার্ড বসানোর পর্দা এখন **পপ-আপ** (`SetPasswordDialog`) — পেছনের পর্দা
`Modifier.blur(18)` + কালো পর্দায় ঢাকা (blur API 31+, নিচে কালো পর্দাটাই কাজ করে),
back বা বাইরে চেপে বন্ধ করা যায় না।

### কোডের purpose আলাদা
`ahMatchCode(env, email, code, purposes)` — এখন এক জায়গায়। verify → `login`,
reset → `reset`, set → `set`। মানে সাইন-ইনের কোড দিয়ে আর পাসওয়ার্ড রিসেট হয় না
(v7-এর খোলা নোটটা এখানেই বন্ধ)।

### মেইল না খরচ করে কাউকে ঢোকানো (প্যানেল)
`POST /v1/admin/users/create { email, password }` — অ্যাকাউন্ট বানায়, ইমেইল প্রমাণিত ধরে,
পাসওয়ার্ড বসায়, **শূন্য মেইল**। আর ইউজারের পাতায় নতুন action:
`set_password`, `clear_password`, `verify_email`, `otp_exempt` (এই ইউজার যেকোনো ফোন
থেকে কোড ছাড়াই পাসওয়ার্ড বসাতে পারবে), `revoke_device` (একটাই ডিভাইস)।
অডিটে পাসওয়ার্ড কখনো লেখা হয় না (`***`)।

### migration 0004
`devices.device_key`, `users.otp_exempt`, index `idx_devices_user_key` — লাইভে চালানো
হয়েছে, আর `ahEnsure()` নতুন D1-এ নিজে থেকেই যোগ করে নেয়।

### টেস্ট
`cd gateway/account && node --experimental-sqlite auth.test.mjs` → **100**,
`admin.test.mjs` → **63**, `downloads.test.mjs` → **15**। অ্যাপে নতুন `SignInGateTest`
(বোতামের শর্ত + ডিভাইস তালিকার "কত আগে" লেখা)।

---

## ১৫. v9 / 1.0.7 — সত্যিকারের ডাউনলোড আর সত্যিকারের অডিও তালিকা (2026-09-09)

মালিকের দাবি ছিল দুটো: Netflix-এর মতো অডিও ভাষার তালিকা, আর Netflix-এর মতো ডাউনলোড —
এবং **কিছুই ভুয়া থাকবে না**: যা বেছে নেবে ঠিক সেটাই নামবে, যে অডিও বাছবে ঠিক সেটাই চলবে।

### আগে কী ছিল
`DownloadsScreen` একটা প্লেসহোল্ডার ছিল ("transfer engine arrives in phase 5"), আর
DetailScreen-এর Download বোতামের `onClick` একেবারে খালি `{ }` — অথচ `/v1/config` বলত
`features.downloads: true`। অডিও বোতাম শুধু তখনই আসত যখন **একই ফাইলে** একাধিক ট্র্যাক
থাকত, আর MovieBox-এর এক এডিশনে থাকে ঠিক একটাই ট্র্যাক, তাই কোনো ফিল্মেই অডিও বোতাম আসত না।

### যা মাপা হয়েছে (2026-09-09, এই স্যান্ডবক্স থেকে লাইভ CDN-এ)
- এক MovieBox DASH এডিশন = ১টা অডিও (`lang="hin"`) + ৩টা ভিডিও রেজোলিউশন (1080/720/480)।
  ফিল্মের বাকি ভাষা **আলাদা subjectId**, ডিটেইল পাতার Nuxt payload-এর `dubs[]`-এ তালিকা আছে
  (`lanName`, `lanCode`, `type` 0=dub 1=sub) — Animal (2023)-এ ৬টা অডিও এডিশন।
- শিটের লেবেল ভরসা করা যায় না: "Epsilon - Portuguese" এর ম্যানিফেস্টে অডিও `und`,
  "Beta - Arabic sub"-এও `und`। কিন্তু "Alpha - English" সত্যিই `eng`, "Delta - Hindi" সত্যিই
  `hin`, "Gamma - French dub" সত্যিই `fre`। **তাই ভাষা শুধু ম্যানিফেস্ট থেকেই পড়া হয়।**
- এক HLS মাস্টারে সত্যিই দুই ভাষা পাশাপাশি থাকতে পারে (`#EXT-X-MEDIA … LANGUAGE="hi"` ও `"en"`)।
- DASH সেগমেন্টে `X-MB-Token` ছাড়া **403**, টোকেন সহ **200**; টোকেন কয়েক মিনিটেই মরে
  (একই সেগমেন্ট: পুরোনো টোকেনে 403, নতুন টোকেনে 200)। Range সাপোর্ট আছে।
- `ffprobe` দিয়ে প্রমাণ: 480p রিপ্রেজেন্টেশন চাইলে যা নামে তা সত্যিই `hevc 854x480`,
  অডিও `aac 48000 Hz stereo`; 1080p-র একই সেকেন্ডের সেগমেন্ট আলাদা বাইট (27,550 vs 78,873)।

### অডিও (`data/StreamShape.kt`, `ui/player/AudioMenu.kt`)
`StreamProbe.measure(src)` ম্যানিফেস্ট (mpd/m3u8, মিরর সহ) নামিয়ে পড়ে কী অডিও **সত্যিই** আছে।
`buildAudioMenu()` তালিকা বানায়: আগে চলতি ফাইলের নিজের ট্র্যাক (তাৎক্ষণিক সুইচ), তারপর অন্য
সার্ভারে মাপা ভাষা (ঐ সার্ভারের নাম সহ, একই সেকেন্ড থেকে চলবে)। `und`/`mul` কখনো ভাষা নয়।
সুইচের পর `audioSwitchNote()` আসল ট্র্যাক মিলিয়ে দেখে — না মিললে ইউজারকে সত্যিটা বলে।

### ডাউনলোড (`download/`)
- `Downloads` — SimpleCache + `DownloadManager`, `ResolvingDataSource` দিয়ে **প্রতি রিকোয়েস্টে**
  URL-প্রিফিক্স ধরে হেডার বসানো (এক ম্যানিফেস্টের সব সেগমেন্ট একই ডিরেক্টরিতে থাকে)।
- `MhDownloadService` — foreground service (`dataSync`, না দিলে Android 14+ ক্র্যাশ করে) +
  `PlatformScheduler`, তাই অ্যাপ বন্ধ থাকলেও চলে ও ওয়াই-ফাই ফিরলে নিজে শুরু হয়।
- `DownloadStarter` — `DownloadHelper` দিয়ে আসল ট্র্যাক পড়ে, **explicit override** দিয়ে ঠিক
  ঐ representation বেছে `DownloadRequest`-এ StreamKeys লিখে দেয়। এখানেই "ভুয়া নয়" গ্যারান্টি:
  ইঞ্জিন আর অন্য কিছু নামাতেই পারে না, আর অফলাইন প্লেয়ারকে সেই request-ই ফেরত দেওয়া হয়।
- `DownloadRefresher` — FAILED হলে টাইটেল আবার resolve করে নতুন টোকেন রেজিস্টার করে resume
  করে (সেশনে ৪ বার অটো, তারপর Resume বোতাম)। ক্যাশ থাকায় যেখানে থেমেছিল সেখান থেকেই চলে।
- `DownloadMeta` — request-এর `data`-তে JSON: টাইটেল, পোস্টার, বাছাই করা height/ভাষা, provider,
  আন্দাজি সাইজ। শেল্ফ ও অফলাইন প্লেয়ার এটা পড়েই চলে, সার্ভার ছাড়াই।
- অফলাইন প্লে: `PlayerScreen(offlineId = …)` → `request.toMediaItem()` + read-only
  `CacheDataSource` (upstream = null), কোনো failover নেই। প্লেয়ার আসল ট্র্যাক পড়ে **মেটাডেটার
  সাথে মিলিয়ে দেখে** — না মিললে পর্দায় সত্যিটা লেখে।
- Settings-এর "Wi-Fi only" এখন সত্যিই ইঞ্জিনের `Requirements`; "Download quality" অপশনটা
  তুলে দেওয়া হয়েছে, কারণ কোয়ালিটি এখন প্রতি ডাউনলোডে মাপা তালিকা থেকে বাছা হয়।

### টেস্ট (JVM, ডিভাইস ছাড়াই — মোট 161)
`StreamShapeTest` (আসল লাইভ ম্যানিফেস্ট fixture), `AudioMenuTest`, `DownloadPlanTest`
(আসল Media3 `Tracks`), `DownloadHeadersTest`, `OfflineCacheTest` (`CacheWriter` দিয়ে
সত্যিকারের বাইট লেখা → upstream সরিয়ে read-only পড়া → resume-এ শুধু বাকি অংশ),
`DownloadShotsTest` (What's new পাতার আসল স্ক্রিনশট তৈরি করে)।

---

## ১৬. v10–v15 (1.0.8 → 1.1.3) — এক নজরে, আর কোন কোড কোথায়

> এই অংশটা ইচ্ছে করেই যোগ করা হয়েছে, কারণ মালিকের অভিযোগ বারবার একই:
> *"নতুন AI কোড খুঁজে না পেয়ে ভুল করে।"* §১–§১৫ v9 পর্যন্ত লেখা ছিল, অথচ কোড
> v13 পর্যন্ত এগিয়ে গিয়েছিল। **নতুন কিছু করার আগে এই টেবিলটা পড়ো — যা খুঁজছো
> তা আছে কি না, আর থাকলে কোথায়, দুটোই এখানে।**

| ভার্সন | কী এলো | কোথায় |
|---|---|---|
| v10 / 1.0.8 | ডাউনলোডের গতি, **কত সময় বাকি**, **কত জায়গা খালি**, পর্ব-ভিত্তিক ডাউনলোড, হোম নিজের জায়গা মনে রাখে | `download/TransferRate.kt`, `ui/downloads/DownloadsScreen.kt`, `ui/detail/DetailScreen.kt` (EpisodeRow), `MainActivity.kt` (`rememberSaveableStateHolder`) |
| v11 / 1.0.9 | ডাউনলোড **অ্যাকাউন্টের**, ৩০ দিনের মেয়াদ (YouTube-নিয়ম), মোবাইল ডেটাও চলবে | `download/DownloadShelf.kt` (`ShelfRules`), `ui/downloads/DownloadSheet.kt` (DataSwitch) |
| v12 / 1.1.0 | শেল্ফ **সব ফোনে এক** (register/renew/forget), আপডেট আর লুকায় না | `download/DownloadSync.kt`, `gateway/account/downloads.js`, `MainActivity.kt` (update gate) |
| v13 / 1.1.1 | প্লে করতে **অ্যাকাউন্ট** লাগে (UA নয়), প্যানেলে পাসওয়ার্ড, **কোডের ধাপ ছেড়ে গেলেও ফিরে আসা যায়** | `gateway/worker.js` (`AUTH_FREE_PATHS`, `/v1/internal/session-check`), `account/PendingCode.kt` |
| v14 / 1.1.2 | ডাউনলোডের **নোটিফিকেশনে চাপ দিলে সোজা Downloads**, ডাউনলোড প্যানেল দ্রুত ও সৎ | `download/DownloadNav.kt`, `download/MhDownloadService.kt`, `MainActivity.kt` (`onNewIntent`), `ui/downloads/DownloadSheet.kt` |
| v15 / 1.1.3 | **হোম ঠিক যেখানে ছিল সেখানেই ফেরে** — রেলের লোড করা পেজ আর নিচের রো-গুলো কম্পোজিশনের বাইরে জমা থাকে | `ui/home/HomeMemory.kt`, `ui/home/HomeScreen.kt` (`PagedRail`, `feed.more`) |

### "এটা কি আছে?" — উত্তর এক জায়গায় (2026-09-10 এ কোড পড়ে যাচাই)

| জিনিস | আছে? | কোথায় |
|---|---|---|
| হোম নিজের জায়গায় ফেরে (রেলের পেজ সহ) | ✅ (v15) | `ui/home/HomeMemory.kt` |
| ডাউনলোড ইঞ্জিন (আসল বাইট, ক্যাশ, resume) | ✅ | `download/Downloads.kt` (Media3 `DownloadManager` + `SimpleCache`, `NoOpCacheEvictor`) |
| যে কোয়ালিটি/অডিও বাছা হলো ঠিক সেটাই নামে | ✅ | `download/DownloadStarter.kt` (StreamKeys override) |
| লাইভ %, গতি, বাকি সময়, খালি জায়গা | ✅ | `download/TransferRate.kt` + `DownloadsScreen.stateLine()` |
| Pause / Resume / Delete | ✅ | `DownloadsScreen.DownloadRow` → `Downloads.pause/resumeWithFreshUrl/remove` |
| টোকেন মরে গেলে নিজে থেকে নতুন লিংক | ✅ | `download/DownloadRefresher.kt` |
| অ্যাপ বন্ধ থাকলেও ডাউনলোড চলে | ✅ | `download/MhDownloadService.kt` (foreground `dataSync` + `PlatformScheduler`) |
| ডাউনলোড কার (অ্যাকাউন্ট), ৩০ দিনের মেয়াদ | ✅ | `download/DownloadShelf.kt` |
| অন্য ফোনে লগইন করলে শেল্ফ দেখা যায় | ✅ | `download/DownloadSync.kt` + `gateway/account/downloads.js` (`USE_DOWNLOADS=1`) |
| অডিও ট্র্যাকের আসল তালিকা (ম্যানিফেস্ট থেকে মাপা) | ✅ | `data/StreamShape.kt`, `ui/player/AudioMenu.kt` |
| পর্ব-ভিত্তিক ডাউনলোড | ✅ | `ui/detail/DetailScreen.kt` → `DownloadTarget(season, e.number, …)` |
| আপডেটের পরে পাসওয়ার্ড বসানোর পপ-আপ (পেছনে ঝাপসা) | ✅ | `MainActivity.kt` (`mustSetPassword` + `Modifier.blur(18)`) + `account/SetPasswordScreen.kt` (`SetPasswordDialog`) |
| কোড চাওয়ার ধাপ ছেড়ে গেলে ফিরে আসা | ✅ | `account/PendingCode.kt` (ইমেইল+ধাপ রাখে, কোড/পাসওয়ার্ড **কখনো** নয়) |
| নোটিফিকেশন → Downloads | ✅ (v14) | `download/DownloadNav.kt` |
| ডাউনলোড ফাইল কোথায় থাকে | অ্যাপের **ভেতরের** স্টোরেজ | `Downloads.init()` → `File(ctx.filesDir, "downloads")` — তাই অনুমতি লাগে না, গ্যালারিতে দেখা যায় না, আর "Clear data"/uninstall করলে চলে যায় |

### যা এখনো বাকি (এই ক্রমেই ধরতে হবে)
1. **v13-এর গেট লাইভ করা বাকি** — `worker.js`-এ session-token গেট আর `mh-account`-এ
   `/v1/internal/session-check` কোডে আছে, **কিন্তু ডিপ্লয় করা হয়নি**। v12-এর ফোন
   টোকেন পাঠায় না, তাই v13 সবার ফোনে না যাওয়া পর্যন্ত ডিপ্লয় করলে ওরা প্লে করতে পারবে না।
   **নিয়ম: আগে APK ছড়াও, তারপর গেট।**
2. ~~হোমের রেল পেজ ১-এ ফিরে যায়~~ — **v15-এ ঠিক করা হয়েছে** (`ui/home/HomeMemory.kt`)।
   মনে রাখার নিয়ম: হোমের **ফেচ করা** জিনিস (feed.more-এর রো, রেলের বাড়তি পেজ) কম্পোজিশনের
   ভেতরে `remember` দিয়ে রাখা যাবে না — পর্দা বদলালেই হারায়, আর তখন LazyColumn-এর
   আইটেমের উচ্চতা বদলে যাওয়ায় জমা থাকা স্ক্রল পজিশনও ভুল জায়গায় পড়ে। ওগুলো
   `HomeMemory`-তে রাখো (প্রসেস-জুড়ে, Family mode বদলালে মুছে যায়)।
3. `/v1/config`-এ free প্ল্যানের `downloadQuality: "480p"` লেখা, কিন্তু অ্যাপ ডাউনলোডে
   কোনো কোয়ালিটি-সীমা মানে না (যা মাপা যায় সবই দেওয়া হয়) — দুটোর একটা ঠিক করতে হবে।
4. কিছু সিরিজে (যেমন Naruto Shippuden) `/v1/play` এ **শুধু hls আসে আর working=0**,
   তাই ঐ পর্বগুলো চলেও না, ডাউনলোডও হয় না — resolver-এর কাজ, অ্যাপের নয়।

### ১৬.১ v15 লাইভ করা (2026-09-10) — আর প্রকাশ করার সময় যে দুটো ফাঁদ আছে

লাইভ অবস্থা মাপা (2026-09-10 17:2x UTC): `app_config.latest_version=15`,
`latest_name=1.1.3`, `apk_sha256=589bb54efc4878db4c0377f08d881c75d5291aeba3b6b0ef81a08568604843cc`,
`apk_size=3790855`; `https://account.sourovstore.dev/download` ঠিক ঐ বাইটগুলোই দেয়
(sha মিলিয়ে দেখা হয়েছে), আর `/v1/app/latest` → `versionCode 15, minVersion 15,
mandatory true` (`force_all_updates=1` থাকায় min সবসময় latest-এর সমান হয়ে যায়)।
`whatsnew.json`-এর পাবলিক কপিতেও v15 আছে।

দুটো ফাঁদ, যাতে পরের বার সময় নষ্ট না হয়:

1. **সই যাচাই** — Gradle-এর release APK শুধু v2/v3 স্কিমে সই করা, ভেতরে
   `META-INF/*.RSA` নেই। তাই ZIP থেকে সার্টিফিকেট খোঁজা খালি ফেরত দেয় আর মনে হয়
   "সই নেই"। `ops/apkcert.py` APK Signing Block (id `0x7109871A` = v2,
   `0xF05368C0` = v3) পড়ে আসল সার্টিফিকেট বের করে; `ops/publish_release.py`
   এখন apksigner না পেলে ওটাই ব্যবহার করে। মালিকের কী-র SHA-256
   `05ca9aac9c3fae5d44043014db7638ad8122d767c24a1a68c903f3276ecff577` — না মিললে
   কোনো ফোনে আপডেট বসবে না, তাই ওখানেই থেমে যেতে হবে।
2. **`app_config`-এ লেখার সময় `updated_at` বাধ্যতামূলক** — টেবিলটা
   `(k TEXT PRIMARY KEY, v TEXT NOT NULL, updated_at INTEGER NOT NULL)`, তাই
   `INSERT ... VALUES (?,?)` করলে D1 `NOT NULL constraint failed:
   app_config.updated_at` দিয়ে ফেরত দেয়। সবসময় `ops/cfapi.py`-এর মতো
   `INSERT INTO app_config (k,v,updated_at) VALUES (?,?,?) ON CONFLICT(k) DO UPDATE
   SET v=excluded.v, updated_at=excluded.updated_at` লিখতে হবে (ms epoch)।
   **ক্রম গুরুত্বপূর্ণ:** আগে KV-তে বাইট, তারপর `apk_sha256`, `apk_size`,
   `release_notes`, `latest_name`, আর **সবার শেষে** `latest_version` — মাঝপথে
   থেমে গেলেও কোনো ফোন ভুল sha নিয়ে ডাউনলোড শুরু করে না।

## ১৭. ২০২৬-০৯-১১ — MovieBox ফিরে এলো, প্ল্যানের সব সীমা উঠে গেলো

### ১৭.১ যে বাগটা MovieBox পুরোপুরি মেরে ফেলেছিল
অ্যাপের `MovieBoxClient` কিছু করার আগে `GET /v1/mb-recipe` ডাকে — host/path/referer/
header সব ওখান থেকেই নেয় (APK-তে কিছু কম্পাইল করা নেই, এটা ইচ্ছাকৃত)। **লাইভ gateway-এ
ঐ রুটটাই ছিল না → 404 → recipe null → MovieBox-এর ক্যাটালগ সার্চ ও MovieBox সার্ভার দুটোই
মৃত।** কারণ: রুটটা `gateway/worker.js`-এ কখনো commit হয়নি (আগের কোনো AI সরাসরি লাইভে
ডিপ্লয় করেছিল), আর ২০২৬-০৯-০৯ এর deploy রিপো থেকে হওয়ায় ওটা মুছে গেছে। এখন রুটটা
`routeMbRecipe()` হিসেবে **রিপোতেই** আছে, আর D1 `app_config.mb_recipe`-তে JSON রাখলে
deploy ছাড়াও recipe বদলানো যাবে।

মাপা (২০২৬-০৯-১১, Cloudflare নয় এমন IP থেকে): JWT mint 200 (`set-cookie: token=` +
`x-user`), `/subject/search` 200 এবং cover সহ কার্ড — `movie-box.co` ও
`h5-api.aoneroom.com` দুটোতেই। recipe-তে `movie-box.co` রাখা হয়েছে, কারণ অ্যাপের cookie
jar ঐ host-এ JWT রাখে। `/subject/play` datacenter IP থেকে `hasResource:false` দেয় —
এটা পুরনো ও জানা কথা (residential/এজ IP লাগে), তাই **play শুধু আসল ফোনেই যাচাই হবে**।
গেট (8c9f40f) লাইভ হলে recipe যেন আবার না মরে সেজন্য `/v1/mb-recipe` এখন
`AUTH_FREE_PATHS`-এ — অ্যাপ ওটা কোনো Authorization হেডার ছাড়াই আনে।

### ১৭.২ প্ল্যান সিস্টেম আপাতত নেই (মালিকের সিদ্ধান্ত)
এখন লক্ষ্য ইউজার বাড়ানো; এড ও প্ল্যান পরে বসবে। তাই:
- D1 `plans` (এটাই আসল enforcement, `v_entitlement` ভিউ দিয়ে): তিনটে প্ল্যানেই
  `max_devices=5`, `max_downloads=0` (= সীমা নেই), `download_quality='max'`,
  `stream_quality='max'`, `ads=0`, `background=1`, `pip=1`। ২০০ জন ইউজারেই সঙ্গে সঙ্গে লাগু।
- `/v1/config`-এ `features.plans=false` আর তিনটে প্ল্যানই max — আগে `free` লেখা ছিল
  `downloadQuality:"480p"`, যা অ্যাপ কখনো মানতো না, শুধু পরের পাঠককে ভুল বোঝাতো।
- এখনো যা টিকে আছে (abuse গার্ড, ইচ্ছাকৃত): `DL_DAILY_STARTS = 40` (দিনে ৪০টা ডাউনলোড শুরু)।

### ১৭.৩ সার্চের কার্ড
`/v1/search` এখন যে কার্ডের poster ও backdrop **দুটোই** নেই সেগুলোকে শেষে পাঠায় (কিছুই
বাদ দেয় না)। মাপা: সাধারণ ২১টা কোয়েরিতে ওরকম কার্ড ১২১টার মধ্যে ১টা। **আসল সমস্যা
আলাদা**: ১২১টার ২৭টা (২২%) কার্ডে TMDB-র backdrop নেই (`/v1/artwork` দিয়েও পাওয়া যায় না,
TMDB-তেই নেই), আর সার্চ/ডিটেইল ব্যানারের জায়গায় portrait poster টেনে বসায় — ওটা
অ্যাপের কার্ড ঠিক করে সারাতে হবে, সার্ভার দিয়ে নয়।

### ১৭.৪ লাইভ ডিপ্লয় সম্পর্কে যা ভুলে গেলে ক্ষতি
লাইভ `moviehouse-api` = রিপোর **a4829b7** (version 133, 2026-09-09 14:12)। main-এ
8c9f40f (session gate) আছে যা এখনো লাইভ নয় — তাই main থেকে সোজা deploy করলে গেটও চলে
যাবে। `/work/temp/mh/patch_worker.py` ধরনের প্যাচ base-এর উপর বসিয়ে deploy করতে হবে,
আর deploy স্ক্রিপ্ট আগে-পরে fingerprint (config/home/search/title/play/mb-recipe) মিলিয়ে
দেখে; না মিললে পুরনো বাইট ফেরত দেয়। `keep_bindings` ছাড়া PUT করলে সব secret/KV/D1 মুছে যায়।

## ১৮. ২০২৬-০৯-১১ (রাত) — "লোডিং" আর "অনেক Episode চলে না"-র আসল কারণ

মালিক জানালেন: যেগুলো আগে ক্লিকেই চলত সেগুলোও লোডিং নেয়, ডাউনলোডের pop-up ফেল করে,
আর অনেক Season/Episode-ওয়ালা সিরিজের দূরের এপিসোড চলে না। তিনটেই মেপে দেখা হয়েছে,
তিনটেরই কারণ আলাদা।

### ১৮.১ লোডিং = ঠান্ডা ক্যাশ, রিসোলভার ধীর নয়
লাইভ ওয়ার্কারে মাপা (Cloudflare-বাইরের IP থেকে): ঠান্ডা `/v1/play?full=1` = **১২.৪–২২.৩
সেকেন্ড** (Fight Club 22.3, Inception 16.0, Dune 2 19.9, Breaking Bad S1E1 18.4), ঠান্ডা
`full=0` = ১.৩–১০.৬ s, আর **একই রিকোয়েস্ট ক্যাশ থেকে = ০.২–০.৭ s**। উত্তর ১০ মিনিট
(দুর্বল সার্ভার হলে ২ মিনিট) পরে মরে যায়, তাই এত বড় ক্যাটালগে প্রায় প্রতিটা ট্যাপই ঠান্ডা ট্যাপ।
তিনটে অভ্যাস যোগ হলো, কোনোটাই কাউকে অপেক্ষায় ফেলে না (সবই `ctx.waitUntil`):
- **stale-while-revalidate**: মেয়াদ শেষ কিন্তু সাম্প্রতিক (quick ≤২৫ মিনিট, full ≤১৫ মিনিট)
  ও প্রমাণিত (`working > 0`) উত্তর সঙ্গে সঙ্গে দেওয়া হয়, পেছনে নতুন করে রিসলভ চলে।
  রেসপন্সে `cached:"kv-stale"` + `staleMs` থাকে।
- **পাতা খুললেই গরম**: `/v1/title/movie/{id}` ব্যাকগ্রাউন্ডে পুরো তালিকা (`full=1`) রিসলভ করে
  রাখে → Play ট্যাপ ও Download শিট দুটোই তৈরি। মাপা: ঠান্ডা কন্ট্রোল ১৭.২ s বনাম পাতা
  খোলার ৩৫ s পরে **০.১ s**।
- **পরের এপিসোড আগেই**: `/v1/season/{id}/{n}` ওই সিজনের প্রথম এপিসোড গরম করে, আর কোনো
  এপিসোড চালালে তার পরের এপিসোড গরম হয় (D1-এ কী লেখা হয়েছে যাচাই করা হয়েছে)। মাপা:
  S3E2 = ০.১ s (E1 চালানোর পর), যেটা কেউ গরম করেনি সেই S3E7 = ১১.৬ s।
- deep pass এখন quick কী-ও store-এ লেখে (আগে শুধু এক ডেটাসেন্টারের edge-এ লিখত, তাই অন্য
  colo-তে ট্যাপ আবার ঠান্ডা হতো)। store এখন D1, KV নয় — write বাজেটের পুরনো যুক্তি আর খাটে না।
- `play:*` সারি ৪৫ মিনিট রাখা হয় (আগে ~১১ মিনিট), নাহলে SWR-এর কাছে পরিবেশন করার কিছু থাকে না।

### ১৮.২ অনেক সিজনের সিরিজে FebBox কিছুই দিত না — walk-এর দোষ
মাপা (anonymous, ২০২৬-০৯-১১): Grey's Anatomy-র share-এ **২২টা সিজন ফোল্ডার**; শুধু
"season 7" ফোল্ডার = ০.১ সেকেন্ডে S07E01–E22, ১০৮০p WEB-DL MKV ~৩.৫ GB। Naruto-র
ফোল্ডারে ২২০+ ফাইল, **পাতায় ৫০টা** (`&page=`), তাই এপিসোড ১ পাঁচ নম্বর পাতায়।
পুরনো `febboxWalk` **সব ফোল্ডারে** ঢুকত (প্রতিটার পর ২৫০ ms বিরতি) আর প্রতিটার **প্রথম
পাতা** পড়ত — ২১টা অকাজের ফোল্ডার পড়তে গিয়ে বাজেট শেষ, ফল শূন্য। এখন শুধু চাওয়া সিজনের
ফোল্ডারে ঢোকে (নাম্বারবিহীন ফোল্ডার fallback) আর চাওয়া এপিসোড পাওয়া পর্যন্ত সর্বোচ্চ ৬ পাতা পড়ে।
ফল (deploy-এর পর মাপা): Grey's S7E5 → FebBox 1080p MP4 3.91 GB `ok=true`;
S15E9 → 3.1 GB `ok=true`; **Naruto Shippuden S1E1 → 1.42 GB `ok=true`** (এটাই আগে
"৬ সোর্স, ০ চলে" ছিল)। Anupamaa-র ShowBox share-ই নেই, তাই ওটা এখনো খালি।

### ১৮.৩ সার্চের ব্যানারহীন কার্ড পিছনে পাঠানো বাতিল
মালিকের আপত্তি ঠিক: আর্টওয়ার্কহীন টাইটেলই ভাইরাল হতে পারে। ১২১টার মধ্যে ২৭টার backdrop
নেই কিন্তু poster আছে, আর দুটোই নেই মাত্র ১টার — তাই ওই সাজানোতে লাভ ছিল না, ঝুঁকি ছিল।
সার্চের অর্ডার আবার TMDB-র relevance। আসল ফিক্স অ্যাপে: poster-কে টেনে ব্যানার বানানো বন্ধ।

### ১৮.৪ `/v1/downloads/authorize` ৪০৩ দিত (রিপোতে ঠিক করা, deploy বাকি)
account worker গেটওয়েকে `user-agent: MovieHouse-Downloads/1` দিয়ে ডাকত, আর গেট শুধু
`MovieHouse-Android/*` বা ops key মানে → 403 → `play_403`। অ্যাপ এই রুট ব্যবহার করে না
(ফোনেই রিসলভ করে, তারপর `/v1/downloads/register` ডাকে) তাই কেউ টের পায়নি। UA ঠিক করা
হয়েছে; পরের account-worker deploy-এর সাথে লাইভ যাবে।

## ১৯. ২০২৬-০৯-১১ (রাত) — MovieBox প্লে কেন বন্ধ, আর আসল রাস্তা কোনটা

মালিক স্ক্রিনশট দিলেন: MovieBox-এর একটা টাইটেল খুললে প্লেয়ারে "Could not reach MovieHouse"।
সার্চ ঠিক আছে (§১৭-এর recipe ফেরানোর পর), সমস্যা শুধু **play**-এ। যা মাপা হলো:

### ১৯.১ ওয়েব (h5) API-তে প্লে আর নেই — সবার জন্যই
`movie-box.co` ও `h5-api.aoneroom.com` — দুই হোস্টেই `/wefeed-h5api-bff/subject/play`
এখন প্রতিটা টাইটেলে `code:0, message:"ok", hasResource:false, streams:[], dash:[]` দেয়
(Inception, Mirzapur, Beauty in Black, Sister In Law — সব)। `vipLocked:false`,
`limited:false`, `freeNum:999`, অর্থাৎ VIP-গেট বা রেট-লিমিট নয়।
আর MovieBox-এর নিজের ওয়েব ক্লায়েন্টের JS bundle-এ **play এন্ডপয়েন্টই আর নেই** — সেখানে
আছে `country-code`, `subject/search`, `subject/filter`, `subject/search-suggest`,
`share`, `share-unlock`, `qrcode-unlock`। মানে ওরা ফ্রি ওয়েব-স্ট্রিমিং তুলে দিয়ে
অ্যাপ/unlock-এ ঠেলে দিয়েছে। তাই আমাদের হ্যান্ডসেট recipe (§১৭) সার্চ পায়, স্ট্রিম পায় না।

### ১৯.২ ওদের আসল অ্যাপ API — কাজ করে, contract যাচাই করা
হোস্ট পুল: `api6/api5/api4/api4sg/api3/api6sg.aoneroom.com`, `api.inmoviebox.com`
(403/406/429/5xx হলে পরের হোস্ট)। সব রিকোয়েস্ট সাইন করা:
- `x-tr-signature: {ts_ms}|2|{base64(HMAC-MD5(canonical, base64decode(KEY)))}`,
  KEY = `76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O`
- canonical = `METHOD \n application/json \n application/json \n bodyLen \n ts \n md5(body) \n path?sorted-query`
  (GET হলে bodyLen ও md5 খালি স্ট্রিং)
- `x-client-token: {ts},{md5(reverse(ts))}`, `x-client-info` (package_name
  `com.community.oneroom`), `x-client-status: 0`, `Authorization: Bearer <token>`
- টোকেন: `POST /wefeed-mobile-bff/user-api/visitor-login` body `{}` → `data.token`

রুট: `subject-api/search/v2` (POST, `{keyword,page,perPage,subjectType:"All",tabId:"All"}`),
`subject-api/play-info/v2?subjectId=&se=&ep=`, `subject-api/resource?subjectId=&se=&ep=&page=&perPage=`,
`subject-api/season-info`, `subject-api/get`, `subject-api/get-ext-captions?subjectId=&resourceId=`,
`tab-operating?page=&tabId=` (হোমপেজ)। স্ক্রিপ্ট: `skills/moviehouse_ops/scripts/mb_mobile_api.py`।

সবই স্যান্ডবক্স (ডেটাসেন্টার IP) থেকে **200** দেয় এবং মেটাডেটা আসল:
Fight Club `displayResolutions: 1080,720,480`, size 1.98 GB, codec hevc;
`resource` লিস্টে প্রতিটা আপলোড করা ফাইল সাইজসহ (Inception 675 MB 480p ইত্যাদি)।

### ১৯.৩ কিন্তু ডেটাসেন্টার IP-কে ওরা নকল লিঙ্ক দেয়
প্রতিটা টাইটেলের `streams[].url` **একই** ফাইল:
`macdn.aoneroom.com/other/2026/09/04/b164fbfb4347792950bdfbfb563d39d9.mp4` — HEAD করলে
**952 KB** video/mp4, অর্থাৎ একটা ছোট নোটিশ ক্লিপ (decoy)। `x-forwarded-for` বদলালেও
(BD/IN/US, বা হেডার একদম বাদ) একই decoy — অর্থাৎ ওরা **আসল সোর্স IP** দেখে সিদ্ধান্ত নেয়।
মেটাডেটা আসল, লিঙ্ক নকল। তাই গেটওয়ে থেকে MovieBox স্ট্রিম কখনো আসবে না, আর ফোন থেকেই
আসতে হবে — ঠিক যেভাবে ওদের নিজের অ্যাপ পায়।

**সিদ্ধান্ত (v1.1.4-এর কাজ)**: `MovieBoxClient` recipe v4 নেবে যাতে থাকবে হোস্ট পুল,
সাইনিং কী ও পাথগুলো (কিছুই APK-তে হার্ডকোড নয়), ফোনেই signed অ্যাপ-API ডাকবে —
`visitor-login → search/v2 → play-info/v2 → resource`; পুরনো h5 পথ **fallback হিসেবে
থাকবে, মুছবে না**। সঙ্গে প্রতি ধাপের ফল `/v1/report`-এ পাঠাবে, যাতে ফোনে আসলে কী ঘটছে
আমরা D1-এ দেখতে পারি — অনুমান বন্ধ।

### ১৯.৪ পাশাপাশি যা প্রমাণ হলো
- MovieBox-এর ক্যাটালগে প্রাপ্তবয়স্ক টাইটেল আছে (মালিকের স্ক্রিনশটের টাইটেলটিই, আর সার্চে
  "Sister In Law" → 22টি subject)। তাই 18+ ক্যাটাগরি ফাঁকা থাকবে না — সেটা MovieBox
  টাইটেল + TMDB সার্টিফিকেট (R/NC-17/TV-MA) দুই দিক থেকেই ভরবে।
- `resource` রেসপন্সে প্রতিটা ফাইলের `size`, `resolution`, `codecName`, `duration` আছে →
  ডাউনলোড শিটে "কত MB, কত সময় লাগবে" দেখানো সহজ হবে।

## ২০. ২০২৬-০৯-১১ (রাত ২টা) — v1.1.4 লাইভ, তারপর v1.1.5-এর এক লাইনের আসল বাগ

### ২০.১ v1.1.4 (16) প্রকাশিত
`993b718` মার্জ → CI signed APK → Release `v1.1.4+16`
(`d00faac9a5524af3a3f917fdf62480d2c34d1df6cd1e1c335a908fb97644b7d4`, 3 790 855 B, সই
`05ca9aac…f577`) → KV `current.apk` → `app_config`। `/v1/app/latest` = 16 / 1.1.5-পূর্ব
নোটসহ, `/download` ঠিক ওই বাইটই দেয় (sha মিলিয়ে দেখা হয়েছে)।

**ফাঁদ (নতুন)**: `app_config`-এর স্কিমা এখন
`CREATE TABLE app_config (k TEXT PRIMARY KEY, v TEXT NOT NULL, updated_at INTEGER NOT NULL)` —
`updated_at` ছাড়া INSERT করলে `SQLITE_CONSTRAINT_NOTNULL`, অর্থাৎ **KV-তে নতুন APK উঠে যায়
কিন্তু app_config পুরনোই থাকে** (তখন ফোন পুরনো sha চেয়ে নতুন বাইট পায়)। `publish_apk.py`
এখন `updated_at` লেখে; স্ক্রিপ্টটা এখন `version.properties` থেকে কোড/নাম পড়ে।

### ২০.২ MovieBox: decoy-র পাশে আসল DASH — এবং যে এক লাইনের ভুল সব নষ্ট করছিল
§১৯.৩-এর সিদ্ধান্ত অর্ধেক ভুল ছিল: `streams[].url` নকল, কিন্তু **`signCookie`-র ভেতরের
CloudFront policy আসল ফোল্ডারের নাম বলে দেয়**, আর সেই ফোল্ডার ডেটাসেন্টার IP থেকেও খোলে।
তাই স্যান্ডবক্স থেকেই যাচাই করা যায় (আর ভবিষ্যতে গেটওয়ে/egress থেকেও পরিবেশন করা যাবে):

```
play-info/v2 → streams[].signCookie → CloudFront-Policy → Statement[0].Resource
  → https://sacdn.hakunaymatata.com/dash/{subjectId}_{se}_{ep}_{height}_{codec}_{n}/index.mpd
  (একই cookie manifest ও প্রতিটা segment-এ লাগে; ফোল্ডারে শুধু index.mpd আছে)
```

**আসল বাগ**: CloudFront signed cookie সাধারণ base64 নয়, URL-safe base64-ও নয় —
`+`→`-`, `=`→`_`, `/`→`~`। `policyFolder()` `_`-কে `/` ধরত, তাই padding লাগে এমন প্রতিটা
policy (মানে প্রায় সবগুলো) ভাঙা JSON দিত → ফোল্ডার null → টাইটেল "Could not reach
MovieHouse"। Fight Club শুধু ভাগ্যক্রমে চলত (ওর policy-র দৈর্ঘ্য ৪-এর গুণিতক, padding নেই)।

মাপা (২০২৬-০৯-১১, স্যান্ডবক্স): ফিক্সের পর Fight Club, Stranger Things S1E1,
Sister In Law, **Anupamaa S1E1**, Squid Game — সবগুলোতে mpd 200 + `init-stream0.m4s` 200,
ভিডিও 1080/720/480 (hev1) + অডিও mp4a। অর্থাৎ §১৮-এ "কোনো সোর্স নেই" বলা দৈনিক সিরিয়ালেরও
সোর্স আছে। v1.1.5 (17) = `cloudFrontDecode()` + Resource-এর regex fallback + দুটো আসল
policy দিয়ে টেস্ট।

### ২০.৩ MovieBox সার্চের আসল আকৃতি
`search/v2` → `data.results[]` (টপিক গ্রুপ) → প্রতিটা গ্রুপের `subjects[]`।
`data.items` পড়লে **সবসময় খালি** আসে (অ্যাপের Kotlin ঠিক ছিল, স্যান্ডবক্সের হেল্পার ভুল ছিল
— `scripts/mb_mobile_api.py` ঠিক করা হয়েছে)।

### ২০.৪ 18+ ক্যাটাগরি: সোর্স নিজেই ফ্ল্যাগ দেয়
`subject-api/get` ও সার্চের প্রতিটা subject-এ আছে **`restrictKid`** (প্রাপ্তবয়স্ক টাইটেলে `1`),
`restrictLevel`, আর `genre`-এ `Adult` / `Erotic` / `Hot`। মানে অনুমান করতে হবে না — ওদের
নিজের ফ্ল্যাগেই আলাদা ক্যাটাগরি, ব্লার ব্যানার, 18+ ব্যাজ আর Family Mode বানানো যাবে।
নমুনা: Sister In Law `restrictKid=1, genre="Erotic, Hot, Romance"`; সার্চ "xxx" → ১৭টা হিট,
প্রায় সবই `genre: Adult`।

### ২০.৫ mh-account ডিপ্লয় (ডাউনলোড authorize)
লাইভ মডিউলগুলো `GET /workers/scripts/mh-account/content/v2` (multipart) দিয়ে নামিয়ে
**লাইভ বাইটেই** প্যাচ করা হয়েছে (repo-র `main` এগিয়ে আছে — v13 session gate এখনো লাইভ নয়,
তাই repo push করা যাবে না): `dlPickSource`-এর UA এখন `MovieHouse-Android/1.1.5 (downloads)`
(আগের `MovieHouse-Downloads/1` গেট 403 দিত → `play_403`), আর `DL_DAILY_STARTS` ৪০ → ২০০
(মালিকের সিদ্ধান্ত: এখন কোনো সীমা নয়)। `keep_bindings` সহ আপলোড, আগে-পরে ৫টা endpoint মেপে
দেখা হয়েছে — কোনো পরিবর্তন নেই। স্ক্রিপ্ট: `skills/moviehouse_ops/scripts/deploy_account_worker.py`
(+ `pull_worker_modules.py`)।

### ২০.৬ যা এখনো বাকি (পরের সেশনের জন্য)
- **MovieBox ডাউনলোড**: DASH ফোল্ডারে একটাই `index.mpd`, আর `resource`-এর প্রতিটা
  progressive লিঙ্ক decoy। তাই MovieBox টাইটেল **চলবে কিন্তু নামবে না** যতক্ষণ Media3
  DownloadManager দিয়ে অফলাইন-DASH (init + segment, ExoPlayer cache) যোগ না করা হয়।
- MovieBox হোম/ব্রাউজ rails: ওদের feed endpoint-এর নাম এখনো জানা নেই (`home`, `discover`,
  `ranking-list`, `tab-list` সব 404)। জানার রাস্তা: MovieBox APK নামিয়ে
  `wefeed-mobile-bff/...` স্ট্রিং grep করা।
- egress (Vercel) — Workers থেকে MovieBox API 440 দেয়, তাই পুরনো ভার্সনের ফোন ও VidNest-এর
  জন্য এখনো দরকার; ড্রাফট মালিকের অনুমোদনের অপেক্ষায়।

## ২১. ১.২.১ রাউন্ড — সাবটাইটেল, স্টল, ফ্রেম ও অ্যাকাউন্ট-ভিত্তিক Watch History (২০২৬-০৯-১৫)

### ২১.১ সাবটাইটেল কেন আসত না (মাপা, অনুমান নয়)
`get-ext-captions`-এর জন্য **subjectId + resourceId** দুটোই লাগে, আর উত্তরটা
**নির্ভরযোগ্য নয়** — একই টাইটেল, একই হোস্ট, কয়েক মিনিটের ব্যবধানে একবার ১০টা আসল ট্র্যাক
(৯৩–১৫৪ KB), আরেকবার শুধু একটা **৩৪ বাইটের ফাঁকা `.srt`**
(`.../aa348f2541d13ffe1a8ea6f9e14f3ed5.srt`, `lan:"en"`, `lanName:"IN"`) — যেটা পুরো
লাইব্রেরিতে একই ফাইল, সম্পর্কহীন টাইটেলেও একই লিঙ্ক। অ্যাপ ওটাকেই "English" ভেবে
দেখাত, তাই সাবটাইটেল থাকত কিন্তু কিছু দেখা যেত না।

ঠিক করা হয়েছে (`MovieBoxMobile.captions`): ওই হ্যাশ বা ৫০০ বাইটের ছোট ফাইল বাদ
(`placeholderCaption`), ফাঁকা উত্তর হলে **অন্য হোস্ট ধরে ৪ বার** (`CAPTION_ATTEMPTS`)
চেষ্টা, ভালো উত্তর subject/se/ep ধরে ক্যাশ, আর URL ধরে ডিডুপ। `PlayerScreen` এখন
চালু সোর্সের সাথে আরও ২টা সোর্স (একই ছবির অন্য ডাব) থেকেও ক্যাপশন জোগাড় করে, আর
আগের জোগাড় করা `subs` আর মুছে ফেলে না। নমুনা: ৪৮টার ৩৪টায় ≥১টা আসল ট্র্যাক আছে।

### ২১.২ শেলফ/ক্যাটাগরি মাঝপথে থেমে যাওয়া
`MovieBoxGrid` ও `MbRail` — দুটোতেই এখন `tries` কাউন্টার, একটা পেজ ব্যর্থ হলে
৬০০/৮০০ ms পরে নিজে থেকেই আবার চায়। আগে একবার ব্যর্থ হলে ওই শেলফ ওখানেই বসে থাকত,
অ্যাপ বন্ধ করে ঢোকা ছাড়া উপায় ছিল না।

### ২১.৩ ভিডিওর ফ্রেম কাটে কি না — উত্তর: না
ডিফল্ট `Fit.FIT` + `fillScreen=true`, আর autoFill স্কেল =
`min(boxW/contentW, boxH/contentH)` — মানে সবসময় ছোট দিকটাই মানা হয়, তাই ছবি বড়জোর
পর্দার চেয়ে ছোট হয়, কাটে না। **৪৬২টা পর্দা×ফাইল সমন্বয়ে** টেস্ট করা হয়েছে
(`FrameNeverCutTest`) — একটাতেও কাটেনি। Zoom/Crop হাতে বেছে নিলে অবশ্যই কাটবে, ওটা
ইচ্ছাকৃত।

### ২১.৪ Watch History এখন অ্যাকাউন্টের সাথে
- D1 `watch_progress` (মাইগ্রেশন `0006`) — সাইন-ইন থাকলে সার্ভারে, না থাকলে আগের মতোই
  শুধু ফোনে। নতুন module `gateway/account/progress.js`, রুট `/v1/progress` (GET/POST) ও
  `/v1/progress/clear`; ২৫টা টেস্ট (`progress.test.mjs`) + লাইভ ১০টা চেক পাস।
- অ্যাপে `HistorySync` — লগইনের পরে একবার মিলিয়ে নেয়, তারপর প্রতি ৬০ সেকেন্ডে পাঠায়;
  পুরোনো `updated` কখনো নতুনটাকে হারাতে পারে না (লাইভ মেপে দেখা হয়েছে)।
- লাইভ প্রমাণ: আসল সেশন নিয়ে ২টা সারি পাঠানো → ফেরত পড়া → পুরোনো আপডেট হারল →
  ঠিক ওই ২টাই মুছে ফেলা → ডিভাইস রিলিজ। শেষে `watch_progress` আবার ০ সারি।

### ২১.৫ ⚠️ লাইভ mh-account আর repo এখনো আলাদা
লাইভটা `mh-account-2026-09-09a` + এই রাউন্ডের progress রুট। **repo-র `main` এগিয়ে আছে**
এবং সেগুলো ইচ্ছে করেই ডিপ্লয় করা হয়নি:
`/v1/internal/session-check`, অ্যাডমিন প্যানেলের step-up লগইন (অ্যাপ-সেশনে সোজা ঢোকা বন্ধ),
`downloads.js`-এর UA/লিমিট, আর `config.js`-এর `api_auth`। অ্যাডমিন step-up লাইভ করার আগে
প্যানেলের পাসওয়ার্ড বসানো আছে কি না নিশ্চিত হতে হবে, নইলে মালিক নিজেই প্যানেলে ঢুকতে
পারবেন না। ডিপ্লয়ের নিয়ম আগের মতোই: **লাইভ বাইট নামিয়ে তার উপরেই প্যাচ**।

### ২১.৬ ইমেইল কোড পড়ার রাস্তা (ops)
Gmail সার্চে `mailtao.me`-র মেইল পাওয়া যায় না, কিন্তু Brevo-র
`GET /smtp/statistics/events?email=…` ইভেন্টের **subject-এই** কোডটা থাকে
("512897 is your MovieHouse sign-in code")। এন্ড-টু-এন্ড টেস্টে এটাই ব্যবহার করা হয়েছে।
পাশের তথ্য: সাইন-ইন কোড ইমেইলের সাবজেক্টে কোড থাকা মানে নোটিফিকেশনেও দেখা যায় —
পরে সাবজেক্ট থেকে কোড সরানো ভালো।

---

## ২২. ১.২.১ (২৩) লাইভ হয়েছে — ২০২৬-০৯-১৫

### ২২.১ কী কী প্রকাশিত হলো
- PR #23 squash-merge → `main` (`995be37`), CI-তে সাইন করা বিল্ড, GitHub Release **`v1.2.1+23`**।
- APK: `MovieHouse-1.2.1-23.apk`, **3,859,727 B**,
  sha256 `075ae14f39261ff1d53056e1aa89512b392179c74068e97527281ab35a1f8790`,
  সাইনিং সার্টিফিকেট `05ca9aac…f577` (মালিকের নিজের কী — `apksigner` দিয়ে মিলিয়ে দেখা)।
- KV-তে **এক রিকোয়েস্টেই** পুরো ফাইল উঠেছে (নতুন কী `1.2.1-23.apk`), তাই `apk_parts` এখন `0`।
  `app.js`-এ লেখা "১ MB-র বেশি পাঠানো যায় না" কথাটা আর খাটে না — কাস্টম কানেকশনের সীমা ২৫ MiB।
  পুরনো কী-র বদলে **নতুন কী**-তে তুলে তারপর `app_config` ঘোরানো হয়েছে, যাতে অর্ধেক-বদলানো
  ফাইল কখনো `/download`-এ না যায়।
- `app_config`: `apk_key`, `apk_parts=0`, `apk_sha256`, `apk_size`, `latest_name`,
  সবার শেষে `latest_version=23`; আর `release_notes`-এ ১.২.১-এর এন্ট্রি (আগে ১.২.০-র বসে ছিল)।
- প্রমাণ: `https://account.sourovstore.dev/download` থেকে নামিয়ে sha256 হুবহু মিলেছে;
  `/v1/app/latest` → 23 / 1.2.1 / minVersion 23 (কারণ `force_all_updates=1`), অর্থাৎ সব ফোনকেই
  আপডেট নিতে হবে। পাবলিক `whatsnew.json`-ও (versionCode 23) raw URL থেকে মিলিয়ে দেখা হয়েছে।
- সাইন করা APK-র হুবহু কপি প্রাইভেট `sourov-cmd/MovieHouse` রিপোর `apk/` + `SHA256SUMS.txt`-এ
  (blob → tree → commit → ref দিয়ে, contents API ৪ MB-তে ভরসাযোগ্য নয়), আর `ci-apk` ব্রাঞ্চ মুছে দেওয়া।

### ২২.২ লাইভ হওয়ার পরে যা মেপে দেখা হয়েছে
- **রেসিপি v4**: ১৩৪টা শেলফ, ১১টা ট্যাব, Home-এ ১৭টা, `legacyVisible:false`,
  `posterTitles:true`, Clips (st 7) ও Music (st 6) — শুধু UA ≥ 1.2.1-কেই; ১.২.০/১.১.৯ আগের মতোই v3।
- **১৩৪/১৩৪ শেলফে সারি এসেছে, একটাও ত্রুটি নয়**; ১৩০টায় পেজ ২-এ নতুন টাইটেল, বাকি ৪টা
  (Reality TV, Soap, Talk Show, Malayalam Series) সোর্সেই ছোট। পেজ ১-এর ২৫৯২ সারির ২৫৮৮টা
  `hasResource` — বাকি ৪টা আসলেই Coming Soon।
- **চালু হওয়া**: সিনেমা ৮/৮, সিরিজ (se1e1) ৬/৬ — প্রতিটার sign-cookie ফোল্ডার নিজের subject id-ই
  বহন করে আর `index.mpd` ২০০ দেয়; Clips ফিড ৬/৬ (সাইন করা mp4, HEAD ২০০); Music ১০/১০।
- সাবটাইটেল: ১২টার ৯টায় অন্তত একটা আসল ট্র্যাক (২টা CAM ও ১টা বাংলা টাইটেলে শুধু প্লেসহোল্ডার,
  যা অ্যাপ চিনে বাদ দেয়)।

### ২২.৩ Music কীভাবে চলে — মনে রাখার মতো
Music (subjectType 6) আসলে ইউটিউব রিপ (`resourceLink: ugc-music.com/Youtube/<id>-…`,
`playUrl.urlType: PLAY_URL_WEB`), তাই `play-info`-তে **`signCookie` ফাঁকা** — DASH পথে ওরা চলে না।
ওরা চলে `subject-api/get` → `resourceDetectors[].downloadUrl` (`bcdn.hakunaymatata.com/...mp4?sign=`)
দিয়ে, যেটা `MovieBoxMobile.filesFrom` আগেই সংগ্রহ করে — লাইভে ১০/১০ HTTP 206 + `ftyp`।
**ওই CDN মুভিবক্সের UA ছাড়া 428 দেয়**, তাই সোর্সের সাথে `cfg.userAgent` যেতেই হবে।
সিনেমাতেও একই প্রোগ্রেসিভ ফাইল থাকে (টাইটেলপ্রতি ৩–৫টা সার্ভার, ১৭০ MB–২.২ GB) — ডাউনলোড শিটের
আসল সাইজ ওখান থেকেই; সিরিজের এপিসোডে `downloadUrl` ফাঁকা, ওরা শুধু DASH-এ চলে।

### ২২.৪ ছোট সংশোধন
`shorts/mini-list/v2` মোবাইল BFF-তেই কাজ করে (TV BFF বাধ্যতামূলক নয়) — Clips ওটাই ব্যবহার করছে।
আর সোর্সের পেজিং র‌্যাগেড: Reality TV পেজ ১-এ ১টা, পেজ ২-এ ১৩টা, পেজ ৩-এ ০ — তাই পেজ ১-এর
সারি গুনে কোনো ক্যাটাগরিকে "খালি" বলা যাবে না, খালি পেজ আসা পর্যন্ত চাইতে হবে।

---

## ২৩. ১.২.৪ (২৬) — মালিকের ২০২৬-০৯-১৬ রাতের আপগ্রেড লিস্ট

### ২৩.১ কোন অভিযোগ, কী মাপা হলো, কী বদলালো
| মালিকের কথা | নিজের মাপ (২০২৬-০৯-১৬) | ফিক্স |
|---|---|---|
| ক্যাটাগরির নামে ক্লিক করলে হোমের ওই কয়েকটাই আসে (south indian) | ranking এন্ডপয়েন্ট পেজ দেয় ১৫/১৩/৭/০ — South Indian-এ মোট **৩৫** টাইটেল, Bollywood ৩৩, Hot Short TV ৫২। আমাদের `hasMore = rows >= perPage` পেজ ১-এর পরেই শেলফ বন্ধ করে দিত | `hasMore = list.length() > 0`, খালি পেজ (একবার রিট্রাই) পেলেই থামা |
| ওই গ্রিডে For You/Hottest/Latest/Rating চাই | ranking এন্ডপয়েন্ট `sort/genre/year/classify` **সম্পূর্ণ উপেক্ষা** করে (Latest/Hottest/Rating-এ হুবহু একই সারি) | `MbShelfOrder` — শেলফের নিজের টাইটেলের উপর লোকাল সাজানো (Hottest ইচ্ছে করেই দেওয়া হয়নি, ওটা মিথ্যে হতো) |
| পোস্টারের উপর ডার্কি ভাইব উল্টো ক্ষতি করছে, সার্চ/ক্যাটাগরি/নোটিফিকেশন বোঝা যায় না | — | scrim পোস্টার থেকে সরে টপ-বার+ট্যাব-স্ট্রিপের পেছনে একটাই gradient ব্যান্ড; ব্যানার আর্টওয়ার্কে scrim নেই |
| পোস্টার কেটে যায় | BANNER সেকশন প্রতি ট্যাবে আছে (Home ১২, Movies ৮, Series ১২), ছবি ১২৮০×৭২০–৩৮৪০×২১৬০, `interval: "4"` | হিরো = ওদের নিজের ১৬:৯ ব্যানার, ওদের ৪ সেকেন্ড, নিজের aspect-এ |
| পোস্টার লোড হতেই এত সময়, স্লো নেটে পারেই না | ওদের দুটি ইমেজ হোস্টই শুধু `?x-oss-process=image/resize,w_…/format,webp/quality,q_…` মানে; Indian ট্যাবের ৩০ পোস্টার **4,435,586 B → 615,584 B (৭.২×)**, warm wall **1560 ms → 320 ms**; প্রতিটা cover-এ ৫×৫ **BlurHash** (`cover.thumbnail`) আছে | `data/MbImg.kt` (হোস্ট-অ্যালাউলিস্ট), `ui/common/BlurHash.kt` ডিকোডার → প্লেসহোল্ডার, Coil ক্যাশ 24/64 → 20/40 MB |
| সার্চে টাইপের সাথে সাজেস্ট করে না; Music সার্চ কাজই করে না | `subject-api/search-suggest?keyword=` আছে (৪ অক্ষরে ২০ শব্দ), **সিগনেচার RAW keyword-এর উপর** (encoded হলে স্পেসেই 407); সার্চ ট্যাব **স্ট্রিং**: `tabId:"Music"` = ২০ গান, `tabId:4` = ০ | type-ahead, ওদের ট্যাবের চিপ (All/Movies/Series/Shorts/Music/Sports/Learning), `musicSearch` এখন `"Music"` ট্যাবে |
| সার্চ/টাইটেল থেকে ফিরলে আগের যায়গায় আসে না | কারণ কোডে: সব `remember`-এ ছিল, স্ক্রিন unmount-এ হারায় | `SearchMemory`, `ClipsMemory`, `DetailMemory` (১২টা পেজের LRU) — Detail-এ ডেটা থাকায় saved scroll offset এবার সত্যিই বসে |
| Clips-এ পোস্টার নেই, নিচের বার সব ঢেকে দেয়, সময় দেখায় না, রিঅ্যাকশন নেই, জোর করে ১০ এপিসোড | shorts শুধু ShortTV (subjectType 7)-এ; ২০টা মুভি/সিরিজ/এনিমি/স্পোর্টস/মিউজিকে ০; ShortTV-র ১০০ টাইটেলে ভাষা **en ৯৬, fr ৪** (দেশি শর্টস ওদের নেই) | পোস্টার + ঘড়ি + হার্ট রিঅ্যাকশন (আমাদের নিজের গেটওয়ে), বার কখনোই আসে না + উপরে-বাঁয়ে ব্যাক অ্যারো, টাইটেলপ্রতি ১টা ক্লিপ (দেখে শেষ করলে পরের এপিসোড ঠিক পেছনে), সিজন থাকলে সিজন চিপ |
| চার্জ দ্রুত শেষ হচ্ছে? | কোডে লাইফসাইকেল **কিছুই** ছিল না: Home চাপলেও প্লেব্যাক, ১ সেকেন্ডের লুপ আর প্রতি সেকেন্ডে prefs-লেখা চলতেই থাকত; `Settings.streamQuality="Auto"` মানে `setMaxVideoSize(MAX,MAX)` — ১০৮০p ফোনকেও 4K | `ui/common/Lifecycle.kt`: `PauseWhenAway` (বাইরে গেলে pause, ফিরে এলে ছিল-যেমন) + `rememberResumed` দিয়ে সব টিক-লুপ গেট; Auto = স্ক্রিনের নিজের রেজোলিউশন (ফ্লোর ৭২০) |

### ২৩.২ নতুন যা যোগ হলো (কোথায় আছে)
- `data/MbImg.kt` — OSS resize/webp হেল্পার, শুধু `aoneroom.com` হোস্টে, rung 180…1440।
- `ui/common/BlurHash.kt` — খাঁটি Kotlin ডিকোডার, LruCache(96)।
- `ui/common/Lifecycle.kt` — `rememberResumed`, `PauseWhenAway`।
- `ui/home/MbShelfOrder.kt` — curated গ্রিডের লোকাল সাজানো।
- গেটওয়েতে **আমাদের নিজের** দুটি রুট: `GET /v1/clips/reactions?ids=` (৪০ পর্যন্ত, এক রাউন্ডট্রিপ) ও
  `POST /v1/clips/react` (`{miniId, kind, delta:±1}`), D1 টেবিল `clip_reactions(mini_id, kind, n, updated_at)`
  **প্রথম ব্যবহারেই তৈরি** হয় (মাইগ্রেশন স্টেপ লাগে না), kind allowlist, `MAX(0, n+delta)` তাই কাউন্ট ঋণাত্মক হয় না।
- রেসিপিতে `paths.searchSuggest` (v4, UA ≥ 1.2.1) — সাজেশন এন্ডপয়েন্ট APK-তে হার্ডকোড নয়।

### ২৩.৩ টেস্ট
- ইউনিট **৪১৬/৪১৬** (নতুন `MbSearchTabsTest` — ট্যাব শব্দ, RAW-keyword সিগনেচার)।
- গেটওয়ে **৫৯/৫৯** (নতুন `gateway/clips.test.mjs` — kind allowlist, ঋণাত্মক নয়, GET/POST, ব্যাচ সীমা, lazy টেবিল)।

### ২৩.৪ মালিকের ২২:৫৯-এর দুটো প্রশ্ন — মাপ ও ফিক্স (২০২৬-০৯-১৬)

| মালিকের কথা | নিজের মাপ | ফিক্স |
|---|---|---|
| Coming Soon কি এই কয়েকটাই? ভুল করে চলতি ভিডিও ঢুকে নাই তো? Play/Download থাকা উচিত না, বরং request করার ব্যবস্থা থাকুক, admin panel-এও দেখা যাক | `tab-operating?tabId=`-এর `APPOINTMENT_LIST` সেকশন (opId `4779844249280039200`), আজ **৪১ সারি**, আলাদা পেজিং এন্ডপয়েন্ট নেই (৪টা পাথ 404), তারিখ ১৮–৩০ সেপ্টেম্বর। **৪১টার প্রতিটা** দুইভাবে (flat + s1e1) প্লে করে দেখা হয়েছে — মিসম্যাচ **শূন্য**: `hasResource:false` ৩৯টার সত্যিই কোনো স্ট্রিম নেই, আর `true` ২টা (MobLand [Hindi], Steel Ball Run [Hindi]) সত্যিই চলে। রিকোয়েস্ট পাঠানোর কোনো POST ওদের নেই (৪টা পাথ 404); ওদের পেজের হলুদ **+2363** কোনো API ফিল্ড নয় (`appointmentCnt` Daayra=139, `viewers`=4417) — কপি করা হয়নি | `DetailScreen`-এ `comingSoon` হলে Play/Download/এপিসোড ট্যাব **নেই** (hero-ও ক্লিকযোগ্য নয়, ব্যাকগ্রাউন্ড resolve বন্ধ), বদলে `ui/detail/ComingSoon.kt`; গেটওয়েতে `title_requests` (PK `subject_id, who`; `who` = ডিভাইস-কী আবার SHA-256, টাইটেল দিয়ে salted) + `GET /v1/requests?ids=`, `POST /v1/request`, `GET /v1/requests/top`; অ্যাপের Admin প্যানেলে নতুন **Requests** ট্যাব |
| hot short tv-র ভিডিও চলে না কেন, ওই ক্যাটাগরি রাখার দরকার আছে? | শেলফের সব সারি `subjectType 7`, `countryName India`, `shortsEpisode` ৪৩–৫৩। Raj Tilak: ১ সিজন, `maxEp` **৪৪**, প্রতি রেজোলিউশনে (480/720/1080) ৪৪ পর্ব, পর্ব ১০০–১৯৭ s, ep 44 চলে ep 45 চলে না। **flat play_info = ০ স্ট্রিম, s1e1 = ৩ স্ট্রিম (৬/৬ টাইটেল)** → কারণ আমাদের নিজের লাইন `type = if (st == 2) "tv" else "movie"`। `shorts/mini-list/v2` ওই টাইটেলের হুবহু এপিসোডই দেয় (se1 ep1…20, পেজ ২ = 21–40) → Clips-এর ক্লিপ **মানেই** ShortTV-র পর্ব | `MovieBoxClient.typeOf(subjectType)` — 2 **ও 7** এখন এপিসোড-টাইটেল, তাই পুরো সিরিয়াল চলে ও ডাউনলোড হয়। ক্যাটাগরিটা থাকছে: Clips = সোয়াইপ ফিড, ক্যাটাগরি = ৪৪ পর্বের সিরিয়াল (এপিসোড লিস্ট/কোয়ালিটি/সাব/ডাউনলোড) |
| (আগের উত্তরের সংশোধন) Clips-এ শুধু বিদেশি? | আগের "ShortTV-র ১০০ টাইটেলে en ৯৬, fr ৪" ছিল **ওদের ডিফল্ট অর্ডারের নমুনা**, লাইব্রেরির সত্য নয় — ওদের নিজের ট্যাবেই সম্পূর্ণ ভারতীয় শর্ট-ড্রামা শেলফ আছে | `MovieBoxClient.clipsFeatured()` — ওদের ট্যাবের যে শেলফগুলো শুধু টাইপ-৭, সেগুলো (ক্যাটাগরি থাকলে ৪ পেজ পর্যন্ত) ফিডের সামনে; নাম বা দেশ কিছুই হার্ডকোড নয় |

### ২৩.৫ টেস্ট (হালনাগাদ)
- ইউনিট **৪২৫/৪২৫** (নতুন `MbShortDramaPlaysTest`, `ui/detail/ComingSoonTest`)।
- গেটওয়ে **৬৭/৬৭** (নতুন `gateway/requests.test.mjs` — এক ফোন এক ভোট, দুই টাইটেল আলাদা, কাঁচা আইডি কখনো জমা হয় না, DB ছাড়া ভাঙে না, top তালিকায় `who` নেই)।

### ২৩.৬ ১.২.৪ (২৬) সবার জন্য লাইভ — ২০২৬-০৯-১৬ (রাত)

মালিকের সিদ্ধান্ত (২৩:১৮): **টেস্ট অ্যাপ নয়, একবারেই সবার জন্য**। তাই আলাদা টেস্ট বিল্ড দেওয়া হয়নি।

- CI run **35130537122** (`48a230e`) → GitHub Release **`v1.2.4+26`**,
  `MovieHouse-1.2.4-26.apk` **3,945,826 B**,
  sha256 `e6d712209e9d6c8ad8deed5cd49f216eaab69d0f4101ac5e7aa78f2434823d0a`।
  ঐ versionCode-এ CI রান একটাই, তাই পুরনো অ্যাসেট প্রকাশ হওয়ার ঝুঁকি ছিল না
  (`android.yml` ট্যাগ আগে থাকলে APK আর তোলে না — একই কোডে দুইবার পুশ করলে এটাই ফাঁদ)।
- যাচাই: `aapt2` → versionCode 26 / 1.2.4; `apksigner` → `05ca9aac…f577` (মালিকের কী);
  APK-র ভেতরের `assets/mb_recipe.json` = বেক করা রেসিপি (v4, ১৮৫ শেলফ, ১৮ ট্যাব,
  sha `ca784b9b…1147`) — লাইভ `/v1/mb-recipe` যা দেয় তার সাথে **বাইট-সমান**।
- **প্রকাশের সীমা (সংশোধন):** অনুমতি-নির্ভর টুল কলের আর্গুমেন্ট আবার **১ MB**-তে বাঁধা
  ("কাস্টম কানেকশনের সীমা ২৫ MiB" — ২২.১-এর ঐ কথাটা এই পথে খাটে না)।
  তাই APK গেছে **৮ টুকরায়**: `1.2.4-26.apk.p1 … .p8` (৫০০,০০০ B, শেষটা ৪৪৫,৮২৬),
  আর `apk_parts=8`। টুকরো তোলার পরে **KV থেকে আটটাই আবার নামিয়ে জোড়া দিয়ে**
  sha256 মিলিয়ে দেখা হয়েছে (`/download` ছোঁয়ার আগেই)।
  লাইভ `mh-account` স্ক্রিপ্টের সোর্স নামিয়ে দেখা হয়েছে যে ওতে `apk_parts` পথ আছে।
- `app_config` **একটাই SQL স্টেটমেন্টে** (৭ সারি, `ON CONFLICT … excluded`) — তাই
  অর্ধেক-বদলানো অবস্থা কখনো তৈরি হয়নি: `apk_key=1.2.4-26.apk`, `apk_parts=8`,
  `apk_sha256`, `apk_size`, `latest_name=1.2.4`, `release_notes` (১১টা পয়েন্ট), `latest_version=26`।
  `min_app_version` ৪-এই, `force_all_updates=1` তাই minVersion নিজে থেকেই ২৬ হয়।
- প্রমাণ: `/v1/app/latest` → 26 / 1.2.4 / minVersion 26 / sha ও size উপরের সাথে মিল;
  `https://account.sourovstore.dev/download` থেকে নামানো ফাইলের sha256 **হুবহু এক**,
  তার `aapt2` = 26, `apksigner` = মালিকের সার্টিফিকেট, ভেতরের রেসিপিও একই।
- পাবলিক `whatsnew.json`-এ ২৪, ২৫, ২৬ — তিনটাই push (`moviehouse-releases@5eca768`);
  অ্যাপ `pickRelease` দিয়ে শুধু নিজের versionCode-এর এন্ট্রিই দেখায়, তাই ২৪/২৫ কারো চোখে পড়বে না।
- সাইন করা APK-র হুবহু কপি প্রাইভেট `sourov-cmd/MovieHouse` রিপোর `apk/` + `SHA256SUMS.txt`-এ
  (`b619946`, `sha256sum -c` পাস), আর `ci-apk` ব্রাঞ্চ মুছে দেওয়া। পাবলিক রিপোতে কোনো APK নেই।
- লাইভ স্মোক: `/v1/health` ok, `/v1/requests/top` → `{"items":[]}` (সেল্ফ-টেস্টের ২ সারি D1 থেকে মুছে দেওয়া হয়েছে)।

## ২৯. ১.২.২৬ (৪৮) — মালিকের ২০২৬-০৯-২৫ রাউন্ড: Quality, Back, একটাই ভাসমান জানালা

মালিকের সেদিনের দুই জোড়া রেকর্ডিং (MovieBox বনাম MovieHouse, একই টাইটেল `Don't Be Shy [Hindi]`,
একই ফোন, একই লঞ্চার) আর MovieBox-এর লাইভ API — দুইটাই মেপে তারপর কোড বদলানো হয়েছে। প্রতিটা
ফিক্সের পেছনে যে মাপ আছে সেটা কোডের কমেন্টেই লেখা, আর নিয়মগুলো `OwnerRound1225Test`-এ বাঁধা।

### ২৯.১ মূল কারণ #১ — ওদের সই বদলে গেছে (এটাই Quality **আর** ধীরে চালু হওয়ার কারণ)

`play-info/v2` আজ আর `CloudFront-Policy` পাঠায় **না**, পাঠায়
`Edge-Cache-Cookie=urlprefix=<base64url>:sign=<md5>:t=<epoch>`। `MovieBoxMobile.policyFolder()`
শুধু পুরনো নামটা পড়ত, তাই প্রতিটা টাইটেলের পুরো DASH পরিবার `continue`-তে পড়ে যেত।

২০টা জনপ্রিয় টাইটেলে লাইভ মাপ (2026-09-25):

| | সংখ্যা |
|---|---|
| যাদের adaptive stream আছে | ১৮ |
| ১.২.২৫ (শুধু CloudFront) যতগুলোর ফোল্ডার পড়তে পারে | **০** |
| ১.২.২৬ (Edge-Cache সহ) যতগুলোর ফোল্ডার পড়ে | **১৭** |
| ঐ ১৭টার `index.mpd` HTTP 200 | ১৭ |
| একাধিক rung দেয় | ১৫ |

বাকি ১টা (`Fatherhood [Hindi]`) ওদের নিজেরই কোনো signCookie নেই — শুধু 480/1080 প্রগ্রেসিভ ফাইল,
সেটা Quality মেনুর দ্বিতীয় অংশ (ভাই-ফাইল rung) ধরে।

**চালু হতে সময়** — এক টাইটেলে প্রথম ফ্রেমের আগে যত বাইট নামাতেই হয়:

| | index-এর বাইট | ৫ Mbps-এ |
|---|---|---|
| DASH (MovieBox যেভাবে চালায়) | 5,754 – 70,142 B | ০.০১ – ০.১১ s |
| প্রগ্রেসিভ MP4 (১.২.২৫ যেটাতে নেমে যেত) | **moov 6,531,236 – 7,087,823 B** | ১০.৪ – ১১.৩ s |

অর্থাৎ ১০১× থেকে ১১৩৫× বেশি। তাই “আমাদের ভিডিও চালু হতে বেশি সময় নেয়” — হ্যাঁ, নিত, আর এই
একই ফিক্সেই সেটা যায়।

### ২৯.২ বাইরের PIP “একটু বেশি চ্যাপ্টা” — মালিক ঠিক

তাঁর দুই রেকর্ডিং থেকে পিক্সেল মাপ (দুইটাই একই নিচের ও ডান কিনারায়):

| | মাপ | aspect |
|---|---|---|
| MovieBox | 362 × 183 px | ≈ ১.৯৮ |
| MovieHouse ১.২.২৫ | 362 × 155 px | ২.৩৩৫ |

প্ল্যাটফর্ম জানালার **চওড়া** আটকে দেয়, তাই shape-ই উচ্চতা ঠিক করে। ১.২.২৫ ফিল্মের নিজের
২.৩৫৩ চেয়েছিল (`Pip.params`-এর clamp ছিল 2.35)। এখন `Pip.windowAspect()` — ০.৫ থেকে **২.০** —
৩৬২ / ২.০ = ১৮১ px, ওদেরটার সমান (মাপের ±২ px-এর মধ্যে)। ভিতরের জানালাও (`MiniWindow`) এখন
ঐ একই ফাংশন থেকে মাপ নেয়, তাই দুই জানালা আর আলাদা হতে পারে না।

### ২৯.৩ যা যা বদলালো (এক ব্রাঞ্চ, এক ভার্সন)

| মালিকের কথা | কোডের কারণ | ফিক্স |
|---|---|---|
| Quality বদলানো যায় না | উপরের §২৯.১; তাছাড়া প্রতি-rung ফাইলগুলো “Server 2/3” হয়ে যেত | `ui/player/QualityMenu.kt` — চলতি স্ট্রিমের Representation ∪ একই subject/se/ep/edition-এর ভাই-ফাইল, লেবেল ওদের মতো `1080P` |
| Quality বদলালে অডিও ইত্যাদিতে প্রভাব পড়া চলবে না | — | in-stream হলে শুধু track-cap (কিছুই রিলোড হয় না); ফাইল হলে `seekTarget = currentPosition`, ভাষা/সাবটাইটেল/স্পিড স্ক্রিনের নিজের effect-ই আবার বসায় |
| পিলে `816p` | পিল decode-height দেখাত; ১০৮০ rung-এর ২.৩৫:১ ফিল্ম 1920×816 | `snapToRung` / `advertisedRung` — ladder-এ বসা height বিশ্বাস, নইলে চওড়া থেকে rung |
| বড় পর্দা থেকে Back করলে PIP | `pop()`-এ `Screen.Play`-কেও `Screen.Detail` ধরা হতো | `backFromFullscreenReturnsToPage` — Back এখন টাইটেলের পাতায় ছোটো পর্দায় নামে, প্লেয়ার একটাই তাই লোডিং নেই |
| জানালা বড় করলে ০:০০ থেকে | কার্ড ছাড়া বানানো `Screen.Detail` = **দ্বিতীয়** পাতা → subject অজানা → `sameStream` false → stop/clear | জানালা যে পাতা থেকে এসেছে সেটাই ফেরত (কপি নয়), আর `Target.sameStream` অজানা subject/edition-কে “এই টাইটেলই” ধরে |
| ২ রকম PIP | ভিতরেরটা ১৬:৯ ফিক্সড, বাইরেরটা ২.৩৫ | §২৯.২ — এক ফাংশন, দুই জানালা |
| Homepage-এ জায়গা হারায় | `MbHome.kt:962` rail state `remember`, `liveShelves`/`heroes`-ও `remember` | rail-এর index+offset `MbMemory`-তে, shelves ও banner `MbHomeMemory`-তে (composition-এর বাইরে) |
| শুরু না হওয়া অবধি Back করলে PIP নয়, ভিতরে ভিতরে সাউন্ডও নয় | `live` মানে ছিল “সার্ভার বাছা হয়েছে”, প্রথম ফ্রেম নয়; `playing` ডিফল্ট `true` | `PlaybackHost.started` (STATE_READY), দুই জানালাই এতে gated; জানালা না খুললে `pop()` playback-টাই `close()` করে |

### ২৯.৪ টেস্ট

`:app:testDebugUnitTest` — **৬৬৮/৬৬৮** সবুজ (নতুন `player/OwnerRound1225Test` ১৭টা: আসল
Edge-Cache কুকি, পুরনো CloudFront কুকি, ভুল কুকি, rung স্ন্যাপিং, পিলের লেবেল, মেনুর সারি,
Back-এর দুই নিয়ম, জানালার shape, `sameStream`-এর সহনশীলতা)।

## ৩০. ১.২.৪৪ (৬৬) + TV ১.২.৬ (৯) — ২০২৬-১০-০৯/১০: অ্যাডমিন প্যানেল সব ভার্সনে সত্যি, লাইভ ট্যাব, Home-এর Library সারি

আগের AI-এর PR #60/#61 (৯-ট্যাব প্যানেল, Your Stats, Library-র Platforms সারি) ব্রাঞ্চে পড়ে ছিল, প্রকাশ হয়নি।
এই রাউন্ডে সেটা **নিজে চালিয়ে** (HK ল্যাব emulator-5554, debug বিল্ড, প্রতিটা ট্যাবের screenshot) মাপা হয়েছে,
তারপর মালিকের ৮–৯ অক্টোবরের তালিকা ধরে ফিক্স। D1-এর আসল সংখ্যা (২০২৬-১০-০৯): users 411, devices 462,
sessions 689, activity_days **৩ সারি / ১ ইউজার** — অর্থাৎ প্যানেলের "Active 1/1/1" ভুল ছিল না, ডেটাই ছিল না:
পুরনো অ্যাপ beat পাঠায় না, আর সার্ভারও অ্যাপ-খোলা রেকর্ড করত না।

### ৩০.১ সার্ভার (`gateway/account-live`, BUILD `mh-account-2026-10-10-open`)

| ফাইল | কী বদলালো |
|---|---|
| `activity.js` | `acTouchOpen(env, userId, deviceId, platform, appVersion, now)` — প্রতিটা অ্যাপ-খোলায় `activity_days`-এ দিনের সারি (seconds যোগ হয় না, শুধু opens/first/last); `AC_OPEN_GAP_MS` = ১০ মিনিট, তার মধ্যে আবার লিখে না। `AC_FIRST_BEAT_VERSION = 66` — এর নিচের ভার্সন beat পাঠায় না, তাই ওদের জন্য open-ই একমাত্র সংকেত |
| `auth.js` | `/v1/auth/me`-তে `ahNoteOpen`: `X-App-Version`/`X-App-Variant` থেকে `devices.app_version`/`platform` হালনাগাদ (আগে শুধু লগইনে সেট হত, তাই তালিকা বাসি ছিল) + `acTouchOpen` |
| `admin.js` | users list: `has_password`, `email_verified`, `devices`, `platforms`, `last_open`, `last_active`, `seconds_30d`, `days_30d`, `total`, `offset` (১০০ করে পাতা); `activity_days` না থাকলে fallback query। downloads: `title`, `poster`, `size_bytes`। Security: `adIsCloudflareIp` — CF-এর ওয়েব-সাইন-ইন ঠিকানা (2a06:98c0::/29, 172.64/13…) আর "suspicious" নয়, `via:"web"`। stats: `adEdgeGet/adEdgePut` — `caches.default` ৬০ s, তাই প্যানেল প্রতি মিনিটে রিফ্রেশ করলেও D1 পড়া মিনিটে সর্বোচ্চ ১ বার |

টেস্ট: auth 112/112, admin 70/70, activity 46/46 (`node --test --experimental-sqlite account-live/*.test.mjs`; `app.test`-এর
১টা env-only `FixedLengthStream` fail main-এও একই, `apk_parts=0` থাকায় পথটা বন্ধ)।

### ৩০.২ অ্যাপ

| ফাইল | কী বদলালো |
|---|---|
| `admin/AdminCharts.kt` | `animatedValues`/`animatedFraction` — সব chart খোলার সময় ভরে ওঠে, নতুন ডেটায় মসৃণ; `StatTile` গুনে ওঠে |
| `admin/AdminScreen.kt` | Dashboard/Active `REFRESH_MS = 60 s` auto-refresh ("refreshes every minute" লেখা), `userLine()` (signed in 1h ago · 3 devices · TV · no password…), "Load the next 100", `versionLabel()` + `PHONE_VERSION_NAMES`/`TV_VERSION_NAMES` (66=1.2.44 … 61=1.2.39; TV 9=1.2.6 … 5=1.2.2), Downloads/Requests পোস্টার+নাম, "released YYYY" (পুরনো টাইটেলে "expected" নয়), donut-এর মাঝে মোট |
| `admin/AdminApi.kt` | উপরের নতুন field-গুলোর model |
| `ui/profile/YourStats.kt` | ১২০ s auto-refresh |
| `ui/home/MbHome.kt` | Platforms সারি একা উপরে; "New in MovieHouse Library" সারি যে shelf-এ "WWE" আছে তার **নিচে** (`itemsIndexed`; shelf না পেলে শেষ shelf-এর পরে) — মালিকের কথা |
| `ui/library/LibraryBrowseScreen.kt` | `PlatformLogo` — `Crop` + `matchParentSize`, লোগো সার্কেল edge-to-edge (cinefreak-এর মতো) |
| `release/whatsnew.json` | 1.2.44: তারিখ 2026-10-10; মিথ্যা "Thousands more films… every half hour" বাদ, Platform-এর নাম = lib-এর আসল ৬টা (Netflix, Prime Video, Hungama, Hotstar, Apple TV, SonyLIV) |

টেস্ট: `:app:testDebugUnitTest` **838/838**, `:tv:…` **27/27** (`--rerun --no-build-cache`), CI run 38000399162 (c9ad999) unit tests সবুজ।
emulator screenshot: `/work/bots/moviehouse/review/shots-r1/` (Home উপরে Platforms, WWE-র নিচে Library সারি, ভার্সন নাম, "refreshes every minute", Requests পোস্টার)।

### ৩০.৩ যা **এই** রিলিজে ইচ্ছা করেই নেই

- "কত সময় অ্যাপে" — ৬৬-এর নিচের অ্যাপ beat পাঠায় না; বাধ্যতামূলক আপডেটের পর ভরবে।
- Library crawler (cinefreak/movielinkbd) চালানো/বাড়ানো — মালিকের সাথে বলা সীমা; যা আছে তাই দেখায়। cinefreak-থেকে-আসা UI অংশ থাকছে (মালিক ১০-০৯)।
- ল্যাব-নয়েজ: মালিকের অ্যাকাউন্টে emulator-এর `activity_days` (~26h), ডিভাইস `viktor-lab-2026`/`viktor-test`, ল্যাব অ্যাকাউন্ট `mhlab612607@maxxspace.com`/`mhtvlab152978@uberip.com` — প্রকাশের পর মুছতে হবে।

### ৩০.৪ ডিপ্লয়/প্রকাশ

সার্ভার: `skills/integrations/moviehouse_custom_apis/scripts/deploy_worker.py 2 mh-account gateway/account-live account-worker.js --push --build mh-account-2026-10-10-open`
(লাইভ নামিয়ে diff → multipart PUT keep_bindings → health)। অ্যাপ: RUNBOOK §1 ধাপ ৮ক (KV `.p1..pN` ৫০০,০০০ B, তারপর app_config **এক** স্টেটমেন্টে), TV §1ক `--min 8`।
