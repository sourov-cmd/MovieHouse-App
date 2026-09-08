/**
 * MovieHouse — অ্যাপ রিলিজ ও বাধ্যতামূলক আপডেট
 * =============================================================================
 * মালিকের নিয়ম: আপডেট অ্যাপের ভেতর থেকেই হবে, কেউ কখনো ওয়েবসাইটে যাবে না,
 * আর আপডেট না নিলে পুরনো ভার্সন একেবারেই চলবে না।
 *
 * এখানে দুটো জিনিস:
 *   GET  /v1/app/latest   → অ্যাপ জিজ্ঞেস করে "নতুন কিছু আছে?" (কোনো auth লাগে না)
 *   mhVersionGate(...)    → প্রতিটি অ্যাকাউন্ট/ডাউনলোড কলের আগে ভার্সন চেক।
 *                           পুরনো হলে 426 — অ্যাপ তখন আপডেট পর্দা দেখায়।
 *                           সার্ভারই বন্ধ করে দেয়, তাই APK বদলেও পার পাওয়া যায় না।
 *
 * রিলিজের তথ্য app_config-এ থাকে, তাই নতুন APK প্রকাশ করতে worker রিডিপ্লয় লাগে না —
 * অ্যাডমিন প্যানেল থেকেই সংখ্যা আর লিংক বদলে দিলেই সব ফোনে কার্যকর।
 */

import { mhConfig, mhCfgNum } from "./config.js";

const J = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });

/** অ্যাপ যে হেডারে নিজের versionCode পাঠায় */
export function mhAppVersion(request) {
  const v = Number(request.headers.get("x-app-version") || "0");
  return Number.isFinite(v) && v > 0 ? v : 0;
}

/**
 * ভার্সন গেট। পুরনো হলে Response, নইলে null।
 * versionCode হেডার না থাকলে (কৌতূহলী curl, পুরনো বিল্ড) গেট প্রয়োগ হয় না —
 * কারণ min_app_version = 0 হলে সবাই চলবে, আর সীমা বসানো থাকলে হেডারবিহীন
 * রিকোয়েস্টও পুরনো ধরে নেওয়া হয়।
 */
export async function mhVersionGate(request, env) {
  const cfg = await mhConfig(env);
  const min = mhCfgNum(cfg, "min_app_version");
  if (min <= 0) return null;
  const v = mhAppVersion(request);
  if (v >= min) return null;
  return J(
    {
      ok: false,
      error: "update_required",
      minVersion: min,
      latest: {
        versionCode: mhCfgNum(cfg, "latest_version"),
        versionName: cfg.latest_name || "",
        url: (env.PUBLIC_BASE || "https://account.sourovstore.dev") + "/download",
      },
      hint: "Update MovieHouse to continue.",
    },
    426
  );
}

/** GET /v1/app/latest — অ্যাপের আপডেট-চেক */
export async function appLatest(request, env) {
  const cfg = await mhConfig(env);
  const latest = mhCfgNum(cfg, "latest_version");
  const min = mhCfgNum(cfg, "min_app_version");
  const mine = mhAppVersion(request);
  return J({
    ok: true,
    versionCode: latest,
    versionName: cfg.latest_name || "",
    minVersion: min,
    url: (env.PUBLIC_BASE || "https://account.sourovstore.dev") + "/download",
    sha256: cfg.apk_sha256 || "",
    sizeBytes: mhCfgNum(cfg, "apk_size"),
    notes: cfg.release_notes || "",
    // mandatory তখনই, যখন এই ফোনের ভার্সন সীমার নিচে বা রিলিজটাই বাধ্যতামূলক ঘোষিত
    mandatory: String(cfg.update_mandatory || "0") === "1" || (min > 0 && mine > 0 && mine < min),
  });
}

/**
 * GET /download — APK নিজেই, সরাসরি আমাদের সার্ভার থেকে।
 * =============================================================================
 * মালিকের নিয়ম: ওয়েবে কোনো পেজ থাকবে না, কোনো তৃতীয় পক্ষের লিংক নয়,
 * আর ফাইলটা কোথাও পাবলিক থাকবে না। তাই APK জমা থাকে তাঁরই Cloudflare KV-তে
 * (প্রাইভেট), আর এই একটাই লিংক সেটা ফোনে পাঠায়। কোনো HTML, কোনো তালিকা,
 * কোনো ডিরেক্টরি — শুধু ফাইল।
 */
export async function appDownload(request, env) {
  const cfg = await mhConfig(env);
  const key = cfg.apk_key || "current.apk";
  if (!env.APK) return new Response("Not found", { status: 404 });
  const obj = await env.APK.get(key, "stream");
  if (!obj) return new Response("Not found", { status: 404 });
  const name = `MovieHouse-${cfg.latest_name || "latest"}.apk`;
  const headers = {
    "content-type": "application/vnd.android.package-archive",
    "content-disposition": `attachment; filename="${name}"`,
    "cache-control": "public, max-age=300",
    "x-content-type-options": "nosniff",
    "x-robots-tag": "noindex, nofollow",
  };
  const size = mhCfgNum(cfg, "apk_size");
  if (size > 0) headers["content-length"] = String(size);
  // HEAD-এ শুধু হেডার — অ্যাপ আকার জানতে এটাই ব্যবহার করতে পারে
  if (request.method === "HEAD") return new Response(null, { headers });
  return new Response(obj, { headers });
}

/**
 * PUT /v1/app/import — base64 করে KV-তে তোলা APK-কে আসল বাইনারিতে বসানো।
 * শুধু IMPORT_TOKEN জানা থাকলে চলে; রিলিজের পর বাইন্ডিংটা তুলে দিলেই মরে যায়।
 */
export async function appImport(request, env) {
  const token = env.IMPORT_TOKEN || "";
  const given = request.headers.get("x-import-token") || "";
  if (!token || given !== token) return new Response("Not found", { status: 404 });
  if (!env.APK) return J({ ok: false, error: "no_kv" }, 500);
  const { parts = [], key = "current.apk" } = await request.json();
  let total = 0;
  const chunks = [];
  for (const p of parts) {
    const b64 = await env.APK.get(p, "text");
    if (!b64) return J({ ok: false, error: "missing_part", part: p }, 400);
    const bin = atob(b64);
    const arr = new Uint8Array(bin.length);
    for (let i = 0; i < bin.length; i++) arr[i] = bin.charCodeAt(i);
    chunks.push(arr);
    total += arr.length;
  }
  const out = new Uint8Array(total);
  let at = 0;
  for (const c of chunks) { out.set(c, at); at += c.length; }
  await env.APK.put(key, out);
  const digest = await crypto.subtle.digest("SHA-256", out);
  const sha = [...new Uint8Array(digest)].map((x) => x.toString(16).padStart(2, "0")).join("");
  for (const p of parts) await env.APK.delete(p);
  return J({ ok: true, bytes: total, sha256: sha, key });
}

export function appRoute(request, env, p) {
  if (p === "/v1/app/latest" && request.method === "GET") return appLatest(request, env);
  if (p === "/v1/app/import" && request.method === "PUT") return appImport(request, env);
  if ((p === "/download" || p === "/download/") && (request.method === "GET" || request.method === "HEAD")) {
    return appDownload(request, env);
  }
  return null;
}

export default { appRoute, appLatest, appDownload, appImport, mhVersionGate, mhAppVersion };