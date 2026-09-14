/**
 * `appRoute` — কোন পথ কে ধরে, আর কোন পথ মরে গেছে।
 * =============================================================================
 * চালাও:  node --test gateway/account/app.test.mjs
 *
 * ২০২৬-০৯-০৯: `PUT /v1/app/import` বন্ধ করা হয়েছে (IMPORT_TOKEN জানা থাকলে
 * লাইভ APK শূন্য বাইট করে দেওয়া যেত)। এই টেস্ট পাহারা দেয় যে কেউ ভুলে ওটা
 * ফিরিয়ে না আনে, আর আপডেটের আসল দুই পথ — `/v1/app/latest` ও `/download` —
 * আগের মতোই কাজ করে।
 */

import { test } from "node:test";
import assert from "node:assert/strict";
import { appRoute, appImport, appLatest, appDownload, mhVersionGate, mhMinVersion } from "./app.js";
import { mhConfigResetCache } from "./config.js";

// কনফিগ ক্যাশ per-isolate ১৫ সেকেন্ড, তাই ভিন্ন কনফিগের প্রতিটা টেস্ট আগে ক্যাশ ফেলে দেয়।

const req = (url, method = "GET") => new Request("https://account.sourovstore.dev" + url, { method });

test("PUT /v1/app/import আর রাউট হয় না", () => {
  assert.equal(appRoute(req("/v1/app/import", "PUT"), {}, "/v1/app/import"), null);
});

test("appImport সোজা 404 — টোকেন থাকলেও", async () => {
  const res = await appImport(req("/v1/app/import", "PUT"), { IMPORT_TOKEN: "যেকোনো-কিছু", APK: {} });
  assert.equal(res.status, 404);
});

test("আপডেটের পথ দুটো আগের মতোই ধরা পড়ে", () => {
  assert.notEqual(appRoute(req("/v1/app/latest"), { STORE: null }, "/v1/app/latest"), null);
  assert.notEqual(appRoute(req("/download"), { STORE: null }, "/download"), null);
  assert.notEqual(appRoute(req("/download", "HEAD"), { STORE: null }, "/download"), null);
});

test("অচেনা পথ null-ই থাকে", () => {
  assert.equal(appRoute(req("/v1/app/whatever"), {}, "/v1/app/whatever"), null);
});

/**
 * বাধ্যতামূলক আপডেট নিজে থেকেই — মালিকের নিয়ম (২০২৬-০৯-০৯)
 * =============================================================================
 * "কখনোই আপডেট করা ছাড়া চালাতে দিবো না, কারণ পরে এড বা প্ল্যান যুক্ত করলে কেউ
 * আর আপডেট করবে না।" তাই সীমা হাতে বসানোর উপর ভরসা করা যাবে না — `latest_version`
 * বাড়ালেই সীমাটা নিজে থেকে সেখানে পৌঁছে যায়। নিচের টেস্টগুলো সেটাই পাহারা দেয়,
 * আর সাথে দেখে যে আপডেটের পথ (`/v1/app/latest`, `/download`) কখনো বন্ধ হয় না —
 * নইলে পুরনো ফোন আপডেট নামানোরই সুযোগ পেত না।
 */

/** app_config-র মতো একটা নকল env — D1 ছাড়াই, শুধু কনফিগের সারিগুলো। */
const envWith = (rows) => ({
  PUBLIC_BASE: "https://account.sourovstore.dev",
  STORE: {
    prepare(sql) {
      return {
        run: async () => ({}),
        all: async () => ({ results: Object.entries(rows).map(([k, v]) => ({ k, v: String(v) })) }),
      };
    },
  },
});

const appReq = (url, version) =>
  new Request("https://account.sourovstore.dev" + url, {
    headers: version ? { "x-app-version": String(version) } : {},
  });

test("সীমা নিজে থেকেই সর্বশেষ রিলিজে ওঠে", () => {
  assert.equal(mhMinVersion({ min_app_version: "4", latest_version: "12", force_all_updates: "1" }), 12);
  // নতুন রিলিজ দিলেই সীমা তার সাথে যায় — কারো কিছু করার দরকার নেই
  assert.equal(mhMinVersion({ min_app_version: "4", latest_version: "13", force_all_updates: "1" }), 13);
});

test("দুটো সীমার বড়টাই কার্যকর, আর সুইচ বন্ধ করলে পুরনো নিয়ম ফেরে", () => {
  assert.equal(mhMinVersion({ min_app_version: "20", latest_version: "12", force_all_updates: "1" }), 20);
  assert.equal(mhMinVersion({ min_app_version: "4", latest_version: "12", force_all_updates: "0" }), 4);
  // কনফিগে কিছু না থাকলেও ডিফল্ট = চালু
  assert.equal(mhMinVersion({ latest_version: "12" }), 12);
});

test("পুরনো ভার্সন অ্যাকাউন্ট ও ডাউনলোডে 426 পায়", async () => {
  const env = envWith({ latest_version: "12", latest_name: "1.1.0", min_app_version: "4" });
  mhConfigResetCache();
  const gate = await mhVersionGate(appReq("/v1/downloads", 10), env);
  assert.ok(gate, "v10-কে গেট আটকানো উচিত");
  assert.equal(gate.status, 426);
  const body = await gate.json();
  assert.equal(body.error, "update_required");
  assert.equal(body.minVersion, 12);
  assert.equal(body.latest.versionCode, 12);
  assert.equal(body.latest.url, "https://account.sourovstore.dev/download");
});

test("সর্বশেষ ভার্সন গেটে আটকায় না", async () => {
  const env = envWith({ latest_version: "12", min_app_version: "4" });
  mhConfigResetCache();
  assert.equal(await mhVersionGate(appReq("/v1/downloads", 12), env), null);
  assert.equal(await mhVersionGate(appReq("/v1/downloads", 13), env), null);
});

test("/v1/app/latest পুরনো ফোনকে mandatory ও নামানোর লিংক দেয়", async () => {
  const env = envWith({
    latest_version: "12", latest_name: "1.1.0", min_app_version: "4",
    apk_sha256: "7cba32d7", apk_size: "3774451", update_mandatory: "0",
  });
  mhConfigResetCache();
  const res = await appLatest(appReq("/v1/app/latest", 10), env);
  assert.equal(res.status, 200);
  const j = await res.json();
  assert.equal(j.versionCode, 12);
  assert.equal(j.minVersion, 12);      // update_mandatory = 0 হলেও
  assert.equal(j.mandatory, true);     // সীমার নিচে মানেই বাধ্যতামূলক
  assert.equal(j.url, "https://account.sourovstore.dev/download");
  assert.equal(j.sizeBytes, 3774451);
});

test("যে ফোন সর্বশেষে আছে, তাকে আর আপডেট চাপানো হয় না", async () => {
  const env = envWith({ latest_version: "12", latest_name: "1.1.0", update_mandatory: "0" });
  mhConfigResetCache();
  const j = await (await appLatest(appReq("/v1/app/latest", 12), env)).json();
  assert.equal(j.mandatory, false);
});

/**
 * টুকরো করে রাখা APK — `/download` জোড়া দিয়ে আস্ত ফাইলটাই পাঠায়
 * =============================================================================
 * APK KV-তে ওঠে Cloudflare API দিয়ে, আর সেই পথে এক রিকোয়েস্টে ১ MB-র বেশি যায়
 * না। তাই বড় APK `current.apk.p1 … .pN` হয়ে ওঠে এবং `apk_parts` বলে দেয় কয়টা।
 * এখানে পাহারা: (ক) জোড়া লাগানো বাইটগুলো হুবহু আসল ফাইল, (খ) একটা টুকরো নেই
 * মানে একটাও বাইট পাঠানো হবে না (৪০৪), (গ) `apk_parts = 0` হলে আগের একক-কী পথ
 * অবিকল আগের মতোই চলে।
 */

/** নকল KV: get(name, "arrayBuffer" | "stream") আর list({ prefix }) */
const fakeApk = (blobs) => ({
  async get(name, type) {
    const v = blobs[name];
    if (!v) return null;
    if (type === "arrayBuffer") return v.buffer.slice(v.byteOffset, v.byteOffset + v.byteLength);
    return new Response(v).body;
  },
  async list({ prefix }) {
    return {
      keys: Object.keys(blobs).filter((k) => k.startsWith(prefix)).map((name) => ({ name })),
      list_complete: true,
      cursor: null,
    };
  },
});

const envApk = (rows, blobs) => ({ ...envWith(rows), APK: fakeApk(blobs) });
const bytes = (...n) => new Uint8Array(n);

test("টুকরো করা APK জোড়া লেগে হুবহু আসল ফাইল হয়ে নামে", async () => {
  const whole = bytes(1, 2, 3, 4, 5, 6, 7, 8, 9);
  const env = envApk(
    { latest_name: "1.2.0", apk_size: String(whole.length), apk_parts: "3" },
    {
      "current.apk.p1": whole.slice(0, 3),
      "current.apk.p2": whole.slice(3, 6),
      "current.apk.p3": whole.slice(6),
    }
  );
  mhConfigResetCache();
  const res = await appDownload(req("/download"), env);
  assert.equal(res.status, 200);
  assert.equal(res.headers.get("content-length"), String(whole.length));
  assert.equal(res.headers.get("content-disposition"), 'attachment; filename="MovieHouse-1.2.0.apk"');
  const got = new Uint8Array(await res.arrayBuffer());
  assert.deepEqual([...got], [...whole]);
});

test("একটা টুকরো না থাকলে অর্ধেক ফাইল নয়, সোজা 404", async () => {
  const env = envApk(
    { latest_name: "1.2.0", apk_size: "9", apk_parts: "3" },
    { "current.apk.p1": bytes(1, 2, 3), "current.apk.p3": bytes(7, 8, 9) }
  );
  mhConfigResetCache();
  const res = await appDownload(req("/download"), env);
  assert.equal(res.status, 404);
});

test("টুকরো থাকলেও HEAD শুধু হেডার দেয়", async () => {
  const env = envApk(
    { latest_name: "1.2.0", apk_size: "6", apk_parts: "2" },
    { "current.apk.p1": bytes(1, 2, 3), "current.apk.p2": bytes(4, 5, 6) }
  );
  mhConfigResetCache();
  const res = await appDownload(req("/download", "HEAD"), env);
  assert.equal(res.status, 200);
  assert.equal(res.headers.get("content-length"), "6");
  assert.equal((await res.arrayBuffer()).byteLength, 0);
});

test("apk_parts = 0 হলে আগের একক-কী পথই চলে", async () => {
  const env = envApk(
    { latest_name: "1.1.9", apk_size: "4" },
    { "current.apk": bytes(9, 9, 9, 9), "current.apk.p1": bytes(1) }
  );
  mhConfigResetCache();
  const res = await appDownload(req("/download"), env);
  assert.equal(res.status, 200);
  assert.deepEqual([...new Uint8Array(await res.arrayBuffer())], [9, 9, 9, 9]);
});

test("একক কী নেই মানে 404 — আগের আচরণ বদলায়নি", async () => {
  const env = envApk({ latest_name: "1.1.9" }, {});
  mhConfigResetCache();
  assert.equal((await appDownload(req("/download"), env)).status, 404);
});
