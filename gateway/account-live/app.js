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

import { mhConfig, mhCfgNum, mhCfgOn } from "./config.js";

/**
 * এই মুহূর্তে সবচেয়ে কম যে versionCode চলতে দেওয়া হবে।
 * =============================================================================
 * মালিকের নিয়ম (২০২৬-০৯-০৯): "কখনোই আপডেট করা ছাড়া চালাতে দিবো না — পরে এড বা
 * প্ল্যান যুক্ত করলে কেউ আর আপডেট করবে না।" তাই `force_all_updates = 1` থাকলে
 * সীমাটা সবসময় সর্বশেষ রিলিজের সমান ধরা হয়। ফলে নতুন APK প্রকাশ করলে সেটা
 * নিজে থেকেই বাধ্যতামূলক হয়ে যায় — কাউকে হাতে করে `min_app_version` বসাতে হয় না,
 * কেউ ভুলেও যেতে পারে না।
 *
 * `min_app_version` তাও কাজ করে: কোনো কারণে সর্বশেষ রিলিজের চেয়েও উঁচু সীমা
 * দরকার হলে (যেমন মাঝের কোনো বিল্ড নষ্ট), দুটোর মধ্যে বড়টাই কার্যকর।
 */
export function mhMinVersion(cfg) {
  const min = mhCfgNum(cfg, "min_app_version");
  if (!mhCfgOn(cfg, "force_all_updates")) return min;
  return Math.max(min, mhCfgNum(cfg, "latest_version"));
}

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
  if (mhIsTv(request, null)) return mhTvGate(request, env);
  const cfg = await mhConfig(env);
  const min = mhMinVersion(cfg);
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

/**
 * THE TV'S OWN RELEASE LINE (2026-10-01)
 * =============================================================================
 * The TV app asks `/v1/app/latest?app=tv` and accepts an answer only when it says
 * `"app":"tv"` (TvUpdater) — until today this route ignored `?app=tv` and answered with the
 * PHONE release, so a TV could never update itself. The TV's release is the same KV record
 * that `/tv` already serves (`tv/latest.json` in the APK namespace):
 *   {"key":"tv/…apk","parts":N,"name":"1.2.0","code":3,"size":…,"sha256":"…","min":0,"notes":"…"}
 * so publishing a TV build is ONE KV write, exactly as for `/tv`, and the phone's
 * app_config / `/download` / phone answer are not touched by any of this.
 */
let TV_META = null;
let TV_META_AT = 0;
export async function mhTvRelease(env) {
  if (TV_META && Date.now() - TV_META_AT < 60_000) return TV_META;
  let meta = null;
  try {
    meta = env.APK ? await env.APK.get("tv/latest.json", "json") : null;
  } catch {
    meta = null;
  }
  TV_META = meta && typeof meta === "object" ? meta : {};
  TV_META_AT = Date.now();
  return TV_META;
}

export function mhIsTv(request, url) {
  const v = (request.headers.get("x-app-variant") || "").toLowerCase();
  return v === "tv" || (url && url.searchParams.get("app") === "tv");
}

export async function appLatestTv(request, env) {
  const meta = await mhTvRelease(env);
  const code = Math.floor(Number(meta.code || 0));
  if (!code || typeof meta.key !== "string" || !meta.key.startsWith("tv/"))
    return J({ ok: false, app: "tv", error: "no_release" });
  const min = Math.floor(Number(meta.min || 0)) || 0;
  const mine = Number(request.headers.get("x-client-version") || "0") || 0;
  return J({
    ok: true,
    app: "tv",
    versionCode: code,
    versionName: String(meta.name || ""),
    minVersion: min,
    url: (env.PUBLIC_BASE || "https://account.sourovstore.dev") + "/tv",
    sha256: String(meta.sha256 || ""),
    sizeBytes: Number(meta.size || 0) || 0,
    notes: String(meta.notes || ""),
    mandatory: !!meta.mandatory || (min > 0 && mine > 0 && mine < min),
  });
}

/**
 * The TV's own version gate. The TV build sends the SHARED code's version in X-App-Version
 * (the phone line's number, AppIdentity.apiVersionCode), so under the phone's gate every TV
 * would have been locked out of sign-in, history and My List the day the next phone release
 * went out with force_all_updates on — although nothing about the TV had changed. A TV is
 * gated on its OWN line instead: X-Client-Version against `min` in tv/latest.json (0 = off).
 */
async function mhTvGate(request, env) {
  const meta = await mhTvRelease(env);
  const min = Math.floor(Number(meta.min || 0)) || 0;
  if (min <= 0) return null;
  const v = Number(request.headers.get("x-client-version") || "0") || 0;
  if (v >= min) return null;
  return J(
    {
      ok: false,
      error: "update_required",
      minVersion: min,
      latest: {
        versionCode: Math.floor(Number(meta.code || 0)),
        versionName: String(meta.name || ""),
        url: (env.PUBLIC_BASE || "https://account.sourovstore.dev") + "/tv",
      },
      hint: "Update MovieHouse TV to continue.",
    },
    426
  );
}

/** GET /v1/app/latest — অ্যাপের আপডেট-চেক */
export async function appLatest(request, env) {
  if (mhIsTv(request, new URL(request.url))) return appLatestTv(request, env);
  const cfg = await mhConfig(env);
  const latest = mhCfgNum(cfg, "latest_version");
  const min = mhMinVersion(cfg);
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
 *
 * টুকরো করে রাখা APK (`apk_parts`, ২০২৬-০৯-১৪)
 * -----------------------------------------------------------------------------
 * `apk_parts = 0` (ডিফল্ট) হলে আগের মতোই একটাই KV কী (`apk_key`) পাঠানো হয়।
 * `apk_parts = N` হলে ফাইলটা `apk_key.p1 … apk_key.pN` — ক্রমে জোড়া দিয়ে একটাই
 * ধারা হিসেবে যায়। কারণ: APK KV-তে তোলা হয় Cloudflare API দিয়ে, আর সেই পথে এক
 * রিকোয়েস্টে ১ MB-র বেশি পাঠানো যায় না; তাই আপলোডটা টুকরো হয়। এখানে কোনো লেখার
 * পথ যুক্ত হয়নি — KV-তে লেখা আগের মতোই কেবল Cloudflare API দিয়ে হয় (পুরনো
 * `/v1/app/import` ফেরানো হয়নি, ওটা ৪০৪-ই থাকে)।
 */
export async function appDownload(request, env) {
  const cfg = await mhConfig(env);
  const key = cfg.apk_key || "current.apk";
  if (!env.APK) return new Response("Not found", { status: 404 });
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

  const parts = mhCfgNum(cfg, "apk_parts");
  if (parts > 0) {
    const names = [];
    for (let i = 1; i <= parts; i++) names.push(`${key}.p${i}`);
    // সব টুকরো আছে কি না আগে দেখে নেওয়া হয় — একটাও না থাকলে একটা বাইটও পাঠানো
    // হয় না, নইলে ফোনে অর্ধেক ফাইল নেমে ইনস্টল ভেঙে যেত।
    const have = new Set();
    let cursor = undefined;
    for (let guard = 0; guard < 10; guard++) {
      const page = await env.APK.list({ prefix: key + ".p", cursor });
      for (const k of page.keys || []) have.add(k.name);
      if (page.list_complete || !page.cursor) break;
      cursor = page.cursor;
    }
    if (!names.every((n) => have.has(n))) return new Response("Not found", { status: 404 });
    if (request.method === "HEAD") return new Response(null, { headers });
    // টুকরোগুলো একটার পর একটা পাঠানো হয় — একসাথে সর্বোচ্চ একটা টুকরো মেমোরিতে।
    // ২০২৬-১০-০৬: সাধারণ TransformStream-এ Workers `content-length` ফেলে দিয়ে chunked
    // পাঠায় — ফোনের আপডেট-পর্দা তখন মোট আকার জানে না বলে ০%-এ আটকে থাকত (নামা চলত,
    // শুধু শতাংশ দেখাত না)। FixedLengthStream দিলে হেডারটা থাকে, শতাংশ চলে।
    const { readable, writable } =
      size > 0 ? new FixedLengthStream(size) : new TransformStream();
    const w = writable.getWriter();
    (async () => {
      try {
        for (const n of names) {
          const buf = await env.APK.get(n, "arrayBuffer");
          if (!buf) throw new Error("missing " + n);
          await w.write(new Uint8Array(buf));
        }
        await w.close();
      } catch (e) {
        try {
          await w.abort(e);
        } catch {
          /* ক্লায়েন্ট আগেই চলে গেছে */
        }
      }
    })();
    return new Response(readable, { headers });
  }

  const obj = await env.APK.get(key, "stream");
  if (!obj) return new Response("Not found", { status: 404 });
  // HEAD-এ শুধু হেডার — অ্যাপ আকার জানতে এটাই ব্যবহার করতে পারে
  if (request.method === "HEAD") return new Response(null, { headers });
  return new Response(obj, { headers });
}

/**
 * GET /tv — MovieHouse TV অ্যাপের APK (মালিক, ২০২৬-১০-০১)।
 * =============================================================================
 * ফোনের `/download`-এর মতোই: ফাইল থাকে মালিকের প্রাইভেট KV-তে, এই লিংক শুধু
 * ফাইলটাই পাঠায় — কোনো HTML পেজ নেই। TV-র রিমোটে টাইপ করা সহজ, তাই ছোট পথ
 * `/tv` (আর `/download/tv`)।
 *
 * কোন ফাইল যাবে সেটা ঠিক করে KV-র `tv/latest.json`:
 *   {"key":"tv/MovieHouse-TV-1.1.0-2.apk","parts":6,"name":"1.1.0","code":2,"size":N,"sha256":"…"}
 * `parts = N` হলে ফাইলটা `key.p1 … key.pN` টুকরোয় থাকে (Cloudflare API দিয়ে তোলার
 * সীমার কারণে) — ফোনের `apk_parts`-এর মতোই ক্রমে জোড়া দিয়ে পাঠানো হয়, আর একটাও
 * টুকরো না থাকলে একটা বাইটও পাঠানো হয় না। `parts = 0` হলে একটাই কী `key`।
 * ফোনের app_config / `/v1/app/latest` / `/download` এখানে একটুও ছোঁয়া হয় না,
 * তাই ফোনের কোনো ইউজার এতে কোনো পরিবর্তন দেখে না।
 */
export async function appDownloadTv(request, env) {
  const nf = () => new Response("Not found", { status: 404 });
  if (!env.APK) return nf();
  let meta = null;
  try {
    meta = await env.APK.get("tv/latest.json", "json");
  } catch {
    meta = null;
  }
  if (!meta || typeof meta.key !== "string" || !meta.key.startsWith("tv/")) return nf();
  const headers = {
    "content-type": "application/vnd.android.package-archive",
    "content-disposition": `attachment; filename="MovieHouse-TV-${String(meta.name || "latest").replace(/[^0-9A-Za-z._-]/g, "")}.apk"`,
    "cache-control": "public, max-age=300",
    "x-content-type-options": "nosniff",
    "x-robots-tag": "noindex, nofollow",
  };
  const size = Number(meta.size || 0);
  if (Number.isFinite(size) && size > 0) headers["content-length"] = String(size);
  const parts = Math.floor(Number(meta.parts || 0));
  if (parts > 0 && parts <= 50) {
    const names = [];
    for (let i = 1; i <= parts; i++) names.push(`${meta.key}.p${i}`);
    const have = new Set();
    let cursor = undefined;
    for (let guard = 0; guard < 10; guard++) {
      const page = await env.APK.list({ prefix: meta.key + ".p", cursor });
      for (const k of page.keys || []) have.add(k.name);
      if (page.list_complete || !page.cursor) break;
      cursor = page.cursor;
    }
    if (!names.every((n) => have.has(n))) return nf();
    if (request.method === "HEAD") return new Response(null, { headers });
    const { readable, writable } = new TransformStream();
    const w = writable.getWriter();
    (async () => {
      try {
        for (const n of names) {
          const buf = await env.APK.get(n, "arrayBuffer");
          if (!buf) throw new Error("missing " + n);
          await w.write(new Uint8Array(buf));
        }
        await w.close();
      } catch (e) {
        try {
          await w.abort(e);
        } catch {
          /* ক্লায়েন্ট আগেই চলে গেছে */
        }
      }
    })();
    return new Response(readable, { headers });
  }
  if (parts !== 0) return nf();
  const obj = await env.APK.get(meta.key, "stream");
  if (!obj) return nf();
  if (request.method === "HEAD") {
    try {
      await obj.cancel();
    } catch {
      /* কিছু করার নেই */
    }
    return new Response(null, { headers });
  }
  return new Response(obj, { headers });
}

/**
 * PUT /v1/app/import — বন্ধ (২০২৬-০৯-০৯, মালিকের সিদ্ধান্ত)।
 * =============================================================================
 * এটা একসময় KV-তে base64 টুকরো জোড়া দিয়ে APK বসাত, শুধু `IMPORT_TOKEN` জানা
 * থাকলেই। কিন্তু টোকেনটা জানা থাকলে `{"parts":[],"key":"current.apk"}` পাঠিয়েই
 * লাইভ APK-টা শূন্য বাইট করে দেওয়া যেত — তখন `/download` ভাঙত, কোনো ফোন আর
 * আপডেট নিতে পারত না। রিলিজ প্রকাশের আসল পথ এটা কখনোই ছিল না; সেটা
 * `ops/publish_release.py`, যা Cloudflare API দিয়ে সরাসরি KV-তে তোলে।
 *
 * তাই রাউটটা তুলে দেওয়া হলো এবং ফাংশনটা সবসময় 404 দেয়। `IMPORT_TOKEN`
 * বাইন্ডিংটাও mh-account থেকে মুছে ফেলাই নিয়ম — কোড আর ওটা পড়ে না।
 */
export async function appImport() {
  return new Response("Not found", { status: 404 });
}

export function appRoute(request, env, p) {
  if (p === "/v1/app/latest" && request.method === "GET") return appLatest(request, env);
  if ((p === "/download" || p === "/download/") && (request.method === "GET" || request.method === "HEAD")) {
    return appDownload(request, env);
  }
  const lp = p.toLowerCase();
  if ((lp === "/tv" || lp === "/download/tv") && (request.method === "GET" || request.method === "HEAD")) {
    return appDownloadTv(request, env);
  }
  return null;
}

export default { appRoute, appLatest, appLatestTv, appDownload, appDownloadTv, appImport, mhVersionGate, mhAppVersion, mhMinVersion, mhTvRelease, mhIsTv };