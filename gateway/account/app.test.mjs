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
import { appRoute, appImport } from "./app.js";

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
