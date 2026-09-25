# Emulator lab

এই ফোল্ডার আর `.github/workflows/emulator-lab.yml` শুধু `ci/emulator-lab`
ব্রাঞ্চে থাকে — `main`-এ নয়। উদ্দেশ্য একটাই: অ্যাপের আচরণ নিয়ে কোনো দাবি করার
আগে সেটা **একটা সত্যিকারের Android এমুলেটরে চালিয়ে ভিডিও/ডাম্প দিয়ে প্রমাণ
করা**।

## কীভাবে চলে
`ci/emulator-lab` ব্রাঞ্চে push করলেই ওয়ার্কফ্লো চলে:
1. debug APK বিল্ড হয় (`gradle :app:assembleDebug`),
2. GitHub রানারে KVM চালু করে API 34 (google_apis, x86_64, pixel_5) এমুলেটর ওঠে,
3. `ci/emulator/probe.sh` ইনস্টল করে, অ্যাপ চালায়, স্ক্রিন রেকর্ড করে,
   স্ক্রিনশট নেয়, প্রতিটা ধাপে window/activity ডাম্প করে,
4. সব প্রমাণ `ci-emulator-proof` ব্রাঞ্চে force-push হয়
   (artifact storage কোটা ভরা, তাই ব্রাঞ্চই ব্যবহার করা হয়)।

## যা প্রমাণ করা যায় / যায় না
| বিষয় | এমুলেটরে |
| --- | --- |
| Activity/Back/স্ক্রল/মেনু/তালিকা | ✅ নির্ভরযোগ্য |
| PIP-এ ঢুকল কি না (windowing mode) | ✅ ডাম্পে দেখা যায় |
| PIP-এর অ্যানিমেশন কতটা "স্মুথ" | ⚠️ আংশিক — আসল ফোনের লঞ্চার আলাদা |
| Widevine L1 দরকার এমন স্ট্রিম | ❌ এমুলেটরে L3 (`widevine.txt` দেখুন) |
| MovieBox অ্যাপের সাথে পাশাপাশি তুলনা | ❌ ওরা এমুলেটরে চলে না |

## মুছে ফেলতে
```
git push origin --delete ci/emulator-lab ci-emulator-proof
```
`main` কখনোই এতে স্পর্শ পায় না।
