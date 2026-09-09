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
import { appRoute, appImport, appLatest, mhVersionGate, mhMinVersion } from "./app.js";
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
