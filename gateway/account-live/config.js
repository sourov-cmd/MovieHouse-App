/**
 * MovieHouse — রানটাইম কনফিগ (D1 টেবিল `app_config`)
 * =============================================================================
 * অ্যাডমিন প্যানেল থেকে যেসব সুইচ ঘোরানো যায়, সেগুলো এখানে। worker রিডিপ্লয়
 * ছাড়াই বদলায়। টেবিল না থাকলে নিজে থেকেই তৈরি হয় (lazy), তাই আলাদা মাইগ্রেশন
 * না চললেও কিছু ভাঙে না। ক্যাশ per-isolate ১৫ সেকেন্ড — D1 রিড কম রাখতে।
 */

export const MH_CONFIG_DEFAULTS = {
  maintenance: "0",        // 1 = পুরো অ্যাকাউন্ট সিস্টেম বন্ধ (শুধু ব্রাউজ চলবে)
  signups_open: "1",       // 0 = নতুন অ্যাকাউন্ট বন্ধ, পুরোনোরা ঢুকতে পারবে
  downloads_enabled: "1",  // 0 = নতুন ডাউনলোড অনুমোদন বন্ধ
  notice: "",              // অ্যাপে দেখানোর নোটিশ (খালি = কিছু দেখাবে না)
  min_app_version: "0",    // এর নিচের versionCode হলে অ্যাপ আপডেট চাইবে
  max_downloads: "0",      // 0 = প্ল্যানের সীমাই চলবে, নাহলে এই সংখ্যা
  require_turnstile: "0",  // 1 = ক্যাপচা টোকেন বাধ্যতামূলক (অ্যাপ আপডেটের পর)

  // --- api.sourovstore.dev-এ অ্যাকাউন্ট বাধ্যতামূলক কি না (moviehouse-api পড়ে) ---
  // "off"  = আগের মতোই শুধু User-Agent দেখা হয়
  // "soft" = টোকেন যাচাই হয় কিন্তু কাউকে ফেরানো হয় না
  // "on"   = টোকেন ছাড়া play/title/search ইত্যাদি ৪০১
  // "strict" = "on" + MovieBox recipe-ও টোকেন চায় (১.২.৪৯ ও TV আপডেটের পরে)
  api_auth: "off",
  // অ্যাডমিন প্যানেলের Abuse পাতা থেকে ব্লক করা IP (কমা দিয়ে); moviehouse-api ৩০ সেকেন্ডে পড়ে নেয়
  blocked_ips: "",

  // --- পাসওয়ার্ড সিস্টেম (v7) ---
  password_required: "1",  // 1 = পুরনো ইউজার অ্যাপ খুললেই পাসওয়ার্ড বসাতে বাধ্য
  legacy_open_set: "0",    // 1 = পুরনো ইউজার অচেনা ফোন থেকেও মেইল ছাড়াই পাসওয়ার্ড বসাতে পারবে
                           //     (0 = শুধু নিজের চেনা ফোন থেকে; অচেনা ফোনে একটা কোড লাগে)

  // --- অ্যাপ রিলিজ / ইন-অ্যাপ আপডেট (কোনো ওয়েবসাইট নয়) ---
  latest_version: "0",     // সর্বশেষ APK-র versionCode
  latest_name: "",         // যেমন 1.0.0
  apk_key: "current.apk",  // KV-তে APK কোন নামে আছে (ফাইলটা প্রাইভেট)
  apk_parts: "0",          // 0 = একটাই কী; N = `apk_key.p1 … .pN` জোড়া দিয়ে পাঠানো হবে
                           //     (Cloudflare API-তে এক রিকোয়েস্টে ১ MB সীমা, তাই আপলোড টুকরো হয়)
  apk_sha256: "",          // নামানো ফাইল যাচাইয়ের হ্যাশ
  apk_size: "0",
  release_notes: "",
  update_mandatory: "0",   // 1 = নতুন ভার্সন এলে সব ফোনে নোটিশ দেখাবে
  force_all_updates: "1",  // 1 = সর্বশেষ ভার্সনের নিচের সবকিছু বন্ধ (মালিকের নিয়ম)
                           //     এতে নতুন রিলিজ দিলেই সেটা নিজে থেকেই বাধ্যতামূলক;
                           //     হাতে করে min_app_version বসাতে হয় না।
                           //     0 করলে শুধু min_app_version-ই কার্যকর।
  // --- কে অ্যাপে আছে / কতক্ষণ (activity.js, ২০২৬-১০-০৮) ---
  activity_beat_sec: "600", // অ্যাপ কত সেকেন্ড পরপর beat পাঠাবে (60–3600); 0 = বন্ধ, কোনো লেখা নয়
  activity_tz_min: "360",   // দিন/ঘণ্টা কোন টাইমজোনে গোনা হবে (মিনিটে; 360 = Asia/Dhaka)
};

let mhCfgCache = null;
let mhCfgAt = 0;
const MH_CFG_TTL = 15_000;

async function mhCfgEnsure(env) {
  await env.STORE.prepare(
    "CREATE TABLE IF NOT EXISTS app_config (k TEXT PRIMARY KEY, v TEXT NOT NULL, updated_at INTEGER NOT NULL)"
  ).run();
}

/** সব কনফিগ (ডিফল্ট + D1 ওভাররাইড)। কখনো throw করে না — ব্যর্থ হলে ডিফল্ট। */
export async function mhConfig(env, force = false) {
  const now = Date.now();
  if (!force && mhCfgCache && now - mhCfgAt < MH_CFG_TTL) return mhCfgCache;
  const out = { ...MH_CONFIG_DEFAULTS };
  try {
    await mhCfgEnsure(env);
    const r = await env.STORE.prepare("SELECT k, v FROM app_config").all();
    for (const row of r.results || []) {
      if (row.k in out) out[row.k] = String(row.v);
    }
  } catch {
    /* টেবিল/DB সমস্যা হলে ডিফল্টেই চলবে — সার্ভিস কখনো এই কারণে বন্ধ হবে না */
  }
  mhCfgCache = out;
  mhCfgAt = now;
  return out;
}

/**
 * শুধু টেস্টের জন্য: ১৫ সেকেন্ডের ক্যাশ ফেলে দেয়, যাতে এক রানে পরপর কয়েকটা ভিন্ন
 * কনফিগ পরীক্ষা করা যায়। প্রোডাকশনে কেউ ডাকে না।
 */
export function mhConfigResetCache() {
  mhCfgCache = null;
  mhCfgAt = 0;
}

export const mhCfgOn = (cfg, key) => String(cfg?.[key] ?? MH_CONFIG_DEFAULTS[key]) === "1";
export const mhCfgNum = (cfg, key) => Number(cfg?.[key] ?? MH_CONFIG_DEFAULTS[key]) || 0;

/** একটা কী সেট করা (শুধু জানা কী, যাতে আজেবাজে সারি না ঢোকে) */
export async function mhConfigSet(env, key, value) {
  if (!(key in MH_CONFIG_DEFAULTS)) return false;
  await mhCfgEnsure(env);
  await env.STORE.prepare(
    "INSERT INTO app_config (k,v,updated_at) VALUES (?,?,?) ON CONFLICT(k) DO UPDATE SET v=excluded.v, updated_at=excluded.updated_at"
  )
    .bind(key, String(value).slice(0, 500), Date.now())
    .run();
  mhCfgCache = null;
  return true;
}

export default { mhConfig, mhConfigSet, mhCfgOn, mhCfgNum, MH_CONFIG_DEFAULTS };