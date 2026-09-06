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
        url: cfg.apk_url || "",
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
    url: cfg.apk_url || "",
    sha256: cfg.apk_sha256 || "",
    sizeBytes: mhCfgNum(cfg, "apk_size"),
    notes: cfg.release_notes || "",
    // mandatory তখনই, যখন এই ফোনের ভার্সন সীমার নিচে বা রিলিজটাই বাধ্যতামূলক ঘোষিত
    mandatory: String(cfg.update_mandatory || "0") === "1" || (min > 0 && mine > 0 && mine < min),
  });
}

/**
 * GET /download — অ্যাপের সরাসরি লিংক।
 * এটা কোনো ওয়েবপেজ নয়, শুধু ৩০২: যে লিংকটা মালিক শেয়ার করবেন সেটা যেন
 * চিরকাল একই থাকে, কিন্তু ভেতরের APK যেকোনো সময় বদলানো যায়।
 */
export async function appDownload(env) {
  const cfg = await mhConfig(env);
  const url = cfg.apk_url || "";
  if (!url) return new Response("No release published yet.", { status: 404 });
  return Response.redirect(url, 302);
}

export function appRoute(request, env, p) {
  if (p === "/v1/app/latest" && request.method === "GET") return appLatest(request, env);
  if ((p === "/download" || p === "/download/") && request.method === "GET") return appDownload(env);
  return null;
}

export default { appRoute, appLatest, appDownload, mhVersionGate, mhAppVersion };
