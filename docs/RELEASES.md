# প্রকাশের লগ (কোন ভার্সন কখন, কী দিয়ে ফোনে গেছে)

প্রতিটি প্রকাশের পর এখানে একটা সারি যোগ করতে হবে। এই ফাইলটাই বলে দেয় কোন bytes
সত্যিই ইউজারের ফোনে গেছে — Release-এর asset নয়, কারণ rebuild হলে asset-এর bytes বদলায়।

| তারিখ (UTC) | ভার্সন | sha256 | সাইজ | min_app_version | ফোনে-যাওয়া APK-র খোলা কপি |
|---|---|---|---|---|---|
| 2026-09-08 | 5 / 1.0.3 | `4dd8bc4e5ea7b60d92375818634cb04a6bce4c36021d37e4998190a225243744` | 3,642,507 | 4 (বাড়ানো হয়নি) | [MovieHouse-1.0.3-5.apk](https://github.com/sourov-cmd/moviehouse-releases/raw/main/apk/MovieHouse-1.0.3-5.apk) |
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
