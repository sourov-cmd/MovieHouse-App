/**
 * MovieHouse — কে অ্যাপে আছে, কতক্ষণ, কিসে (`/v1/activity`, `/v1/me/stats`)
 * =============================================================================
 * অ্যাডমিন প্যানেলের "আজ কতজন / এখন কে লাইভ / কে কতক্ষণ / ফোন না TV / কোন সময়ে" — সবই
 * একটা ছোট সংকেত থেকে: অ্যাপ সামনে থাকলে আর ইউজার সাইন-ইন থাকলে ফোন/TV
 * `POST /v1/activity` পাঠায় — সামনে এলে একটা (`opens:1`), তারপর প্রতি N সেকেন্ডে
 * একটা (শেষ beat-এর পর কত সেকেন্ড), পেছনে গেলে একটা।
 *
 * D1 WRITE BUDGET (মালিক: "লিমিট যেন না ফুরোয়" — ২০২৬-১০-০৬-এর outage মনে রেখে)
 *   • প্রতি beat = ঠিক একটা UPSERT, একটা সারিতে: (user, দিন, platform, device)।
 *     ইনডেক্স শুধু PRIMARY KEY → D1-এর হিসাবে ~২ সারি-লেখা/beat।
 *   • interval সার্ভার ঠিক করে: `app_config.activity_beat_sec` (ডিফল্ট ৬০০)। উত্তরে `next`
 *     যায়; অ্যাপ সেটাই মানে। `0` দিলে অ্যাপ beat পাঠানো বন্ধ করে — কোনো আপডেট ছাড়াই।
 *   • ১০০ জন দিনে গড়ে ২ ঘণ্টা থাকলে ≈ ১,২০০ beat ≈ ২,৪০০ সারি-লেখা/দিন (সীমার ২.৪%)।
 *   • `seconds` একটা beat-এ interval-এর দ্বিগুণের বেশি নেওয়া হয় না (ঘড়ি ঘোরানো ফোন
 *     হিসাব ফোলাতে পারবে না)।
 *
 * দিন ও ঘণ্টা Asia/Dhaka (UTC+6) ধরে — মালিক ও ইউজাররা বাংলাদেশে; `activity_tz_min`
 * দিয়ে বদলানো যায়। `hours` = ২৪ অক্ষরের মাস্ক ('0'/'1'), ওই ঘণ্টায় অ্যাপ খোলা ছিল কি না।
 *
 * পড়া (অ্যাডমিন প্যানেল, ইউজারের নিজের কার্ড) = অল্প কয়েকটা aggregate query, ৩০–৯০ দিনের
 * সারির উপর; D1 read সীমা ৫০ লক্ষ/দিন — এখানে চিন্তা নেই।
 */

import { mhConfig } from "./config.js";

export const AC_DEFAULT_BEAT_SEC = 600;
export const AC_LIVE_WINDOW_MS = 15 * 60 * 1000; // শেষ beat ১৫ মিনিটের মধ্যে = "এখন লাইভ"
const AC_MIN_BEAT = 60;
const AC_MAX_BEAT = 3600;
const AC_PLATFORMS = new Set(["android", "tv", "web"]);
const DAY_MS = 86400000;

const acJson = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });

async function acSha256(t) {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

async function acSession(env, request) {
  const m = (request.headers.get("authorization") || "").match(/^Bearer\s+([a-f0-9]{64})$/i);
  if (!m) return null;
  const th = await acSha256(m[1] + (env.AUTH_SALT || ""));
  return env.STORE.prepare("SELECT * FROM sessions WHERE token_hash = ? AND revoked = 0 AND expires > ?")
    .bind(th, Date.now())
    .first();
}

/* ------------------------------------------------------------------ schema */
export const AC_SCHEMA = `CREATE TABLE IF NOT EXISTS activity_days (
  user_id   TEXT    NOT NULL,
  day       TEXT    NOT NULL,
  platform  TEXT    NOT NULL DEFAULT 'android',
  device_id TEXT    NOT NULL DEFAULT '',
  seconds   INTEGER NOT NULL DEFAULT 0,
  opens     INTEGER NOT NULL DEFAULT 0,
  first_at  INTEGER NOT NULL,
  last_at   INTEGER NOT NULL,
  app_version INTEGER,
  hours     TEXT    NOT NULL DEFAULT '000000000000000000000000',
  PRIMARY KEY (user_id, day, platform, device_id)
)`;

let acReady = false;
/** টেবিল একবারই বানানো হয় (প্রতি isolate-এ একবার যাচাই) — প্রতি beat-এ নয়। */
export async function acEnsure(env) {
  if (acReady) return;
  await env.STORE.prepare(AC_SCHEMA).run();
  acReady = true;
}
/** টেস্টের জন্য: isolate-এর "বানানো আছে" স্মৃতি মুছে দেয়। */
export function acResetForTests() { acReady = false; }

/* ------------------------------------------------------------------- time */
export function acTzMin(cfg) {
  const v = Number(cfg && cfg.activity_tz_min);
  return Number.isFinite(v) && Math.abs(v) <= 14 * 60 ? v : 360; // Asia/Dhaka
}
/** এক মুহূর্তের স্থানীয় দিন ('YYYY-MM-DD') ও ঘণ্টা (0–23)। */
export function acLocal(ms, tzMin) {
  const d = new Date(ms + tzMin * 60000);
  return { day: d.toISOString().slice(0, 10), hour: d.getUTCHours() };
}
/** আজ থেকে পেছনে `n` দিনের তালিকা (পুরনো → নতুন), স্থানীয় দিনে। */
export function acDays(nowMs, tzMin, n) {
  const out = [];
  for (let i = n - 1; i >= 0; i--) out.push(acLocal(nowMs - i * DAY_MS, tzMin).day);
  return out;
}
export function acBeatSec(cfg) {
  if (!cfg || cfg.activity_beat_sec === undefined || cfg.activity_beat_sec === null || cfg.activity_beat_sec === "")
    return AC_DEFAULT_BEAT_SEC;
  const v = Number(cfg.activity_beat_sec);
  if (!Number.isFinite(v)) return AC_DEFAULT_BEAT_SEC;
  if (v <= 0) return 0;
  return Math.min(AC_MAX_BEAT, Math.max(AC_MIN_BEAT, Math.round(v)));
}

/* ------------------------------------------------------------------- beat */
export function acHoursWith(hours, hour) {
  const h = (typeof hours === "string" && hours.length === 24) ? hours : "0".repeat(24);
  if (hour < 0 || hour > 23 || h[hour] === "1") return h;
  return h.slice(0, hour) + "1" + h.slice(hour + 1);
}

async function acBeat(request, env) {
  const s = await acSession(env, request);
  if (!s) return acJson({ ok: false, error: "unauthorized" }, 401);
  const cfg = await mhConfig(env);
  const beat = acBeatSec(cfg);
  if (beat === 0) return acJson({ ok: true, next: 0, counted: false }); // বন্ধ: অ্যাপ থামবে, কিছু লেখা হয় না

  const body = await request.json().catch(() => ({}));
  const opens = body && (body.opens === 1 || body.opens === true || body.opens === "1") ? 1 : 0;
  let seconds = Math.round(Number(body && body.seconds) || 0);
  if (!Number.isFinite(seconds) || seconds < 0) seconds = 0;
  seconds = Math.min(seconds, beat * 2);
  let platform = String((body && body.platform) || "android").toLowerCase();
  if (!AC_PLATFORMS.has(platform)) platform = "android";
  const appVersion = Number.isFinite(Number(body && body.appVersion)) ? Math.round(Number(body.appVersion)) : null;
  if (opens === 0 && seconds === 0) return acJson({ ok: true, next: beat, counted: false }); // কিছু বলার নেই → কিছু লেখা নয়

  await acEnsure(env);
  const now = Date.now();
  const { day, hour } = acLocal(now, acTzMin(cfg));
  const hours = acHoursWith(null, hour);
  await env.STORE.prepare(
    `INSERT INTO activity_days (user_id, day, platform, device_id, seconds, opens, first_at, last_at, app_version, hours)
     VALUES (?,?,?,?,?,?,?,?,?,?)
     ON CONFLICT(user_id, day, platform, device_id) DO UPDATE SET
       seconds = activity_days.seconds + excluded.seconds,
       opens = activity_days.opens + excluded.opens,
       last_at = excluded.last_at,
       app_version = COALESCE(excluded.app_version, activity_days.app_version),
       hours = CASE WHEN substr(activity_days.hours, ?, 1) = '1' THEN activity_days.hours
                    ELSE substr(activity_days.hours, 1, ?) || '1' || substr(activity_days.hours, ?) END`
  )
    .bind(s.user_id, day, platform, s.device_id || "", seconds, opens, now, now, appVersion, hours, hour + 1, hour, hour + 2)
    .run();
  return acJson({ ok: true, next: beat, counted: true });
}

/* -------------------------------------------------------------- app open */
/**
 * প্রথম যে versionCode থেকে অ্যাপ নিজে beat পাঠায় (1.2.44 = 66)। তার আগের অ্যাপ কিছু পাঠায়
 * না, কিন্তু খোলার সময় `GET /v1/auth/me` ডাকে — সেটাই এখানে "একবার খুলেছে" হিসেবে লেখা হয়,
 * যাতে প্যানেলের "আজ কতজন / এখন কে লাইভ / কোন ঘণ্টায় / ফোন না TV" সব ভার্সনের ইউজারকে
 * গোনে, আপডেটের অপেক্ষা ছাড়াই। সময় (seconds) এখান থেকে আসে না — পুরনো অ্যাপ জানায় না।
 *
 * D1 WRITE BUDGET: একই ডিভাইস AC_OPEN_GAP_MS-এর মধ্যে আবার ডাকলে কিছু লেখা হয় না (আগে
 * একটা ছোট read)। দিনে ~৩০০ খোলা ≈ ৬০০ সারি-লেখা — সীমার ০.৬%। `activity_beat_sec = 0`
 * (Count activity বন্ধ) হলে এটাও বন্ধ।
 */
export const AC_FIRST_BEAT_VERSION = 66;
export const AC_OPEN_GAP_MS = 10 * 60 * 1000;

/*
 * 2026-10-13 (audit): old apps (< 66) call /me only on a cold start. A user who signs in today (the app goes
 * straight on, no /me) or keeps the app alive and watches was never counted: panel said 160 active today while
 * 249 distinct accounts had signed in or watched (86 sign-ins, 41 watchers missing — all on 65). So sign-in
 * and a saved watch position also leave this mark. `opens: 0` = "was here" without counting an open.
 * Same write budget: one PK read, and at most one write per device per AC_OPEN_GAP_MS.
 */
export async function acTouchOpen(env, session, { platform = "android", appVersion = null, opens = 1 } = {}) {
  try {
    if (!session || !session.user_id) return false;
    const cfg = await mhConfig(env);
    if (acBeatSec(cfg) === 0) return false;
    if (!AC_PLATFORMS.has(platform)) platform = "android";
    await acEnsure(env);
    const now = Date.now();
    const { day, hour } = acLocal(now, acTzMin(cfg));
    const dev = session.device_id || "";
    const prev = await env.STORE.prepare(
      "SELECT last_at FROM activity_days WHERE user_id = ? AND day = ? AND platform = ? AND device_id = ?"
    ).bind(session.user_id, day, platform, dev).first();
    if (prev && now - Number(prev.last_at || 0) < AC_OPEN_GAP_MS) return false;
    await env.STORE.prepare(
      `INSERT INTO activity_days (user_id, day, platform, device_id, seconds, opens, first_at, last_at, app_version, hours)
       VALUES (?,?,?,?,0,?,?,?,?,?)
       ON CONFLICT(user_id, day, platform, device_id) DO UPDATE SET
         opens = activity_days.opens + excluded.opens,
         last_at = excluded.last_at,
         app_version = COALESCE(excluded.app_version, activity_days.app_version),
         hours = CASE WHEN substr(activity_days.hours, ?, 1) = '1' THEN activity_days.hours
                      ELSE substr(activity_days.hours, 1, ?) || '1' || substr(activity_days.hours, ?) END`
    )
      .bind(session.user_id, day, platform, dev, opens ? 1 : 0, now, now, appVersion, acHoursWith(null, hour), hour + 1, hour, hour + 2)
      .run();
    return true;
  } catch {
    return false; // হিসাব না হলেও /me-র উত্তর যাবে
  }
}

/* ------------------------------------------------------------- my numbers */
export function acSum(rows, pick) {
  let n = 0;
  for (const r of rows) n += Number(pick(r)) || 0;
  return n;
}

/**
 * GET /v1/me/stats — ইউজারের নিজের দেখা: এই সপ্তাহ, এই মাস, ফোন বনাম TV, দিনে দিনে, কোন
 * ঘণ্টায় বেশি, কত টাইটেল শেষ করেছে, টানা কত দিন। শুধু নিজের সারি; অন্য কারো কিছু নয়।
 */
async function acMine(request, env) {
  const s = await acSession(env, request);
  if (!s) return acJson({ ok: false, error: "unauthorized" }, 401);
  await acEnsure(env);
  const cfg = await mhConfig(env);
  const tz = acTzMin(cfg);
  const now = Date.now();
  const days = acDays(now, tz, 30);
  const rows = (
    await env.STORE.prepare(
      "SELECT day, platform, seconds, opens, hours FROM activity_days WHERE user_id = ? AND day >= ? ORDER BY day"
    )
      .bind(s.user_id, days[0])
      .all()
  ).results || [];
  const byDay = new Map(days.map((d) => [d, { day: d, seconds: 0, opens: 0 }]));
  const platforms = {};
  const hours = new Array(24).fill(0);
  for (const r of rows) {
    const d = byDay.get(r.day);
    if (d) { d.seconds += r.seconds || 0; d.opens += r.opens || 0; }
    const p = (platforms[r.platform] ||= { seconds: 0, days: 0 });
    p.seconds += r.seconds || 0;
    p.days += 1;
    const h = String(r.hours || "");
    for (let i = 0; i < 24 && i < h.length; i++) if (h[i] === "1") hours[i] += 1;
  }
  const series = [...byDay.values()];
  const last7 = series.slice(-7);
  let streak = 0;
  for (let i = series.length - 1; i >= 0 && series[i].seconds > 0; i--) streak++;
  let finished = 0, titles = 0;
  try {
    const f = await env.STORE.prepare(
      `SELECT COUNT(*) AS titles,
              SUM(CASE WHEN duration_ms > 0 AND position_ms * 100 >= duration_ms * 90 THEN 1 ELSE 0 END) AS finished
         FROM watch_progress WHERE user_id = ?`
    ).bind(s.user_id).first();
    titles = Number(f && f.titles) || 0;
    finished = Number(f && f.finished) || 0;
  } catch { /* history বন্ধ থাকলে শূন্য */ }
  let peakHour = null, peak = 0;
  hours.forEach((n, i) => { if (n > peak) { peak = n; peakHour = i; } });
  return acJson({
    ok: true,
    tzMin: tz,
    days: series,                       // অ্যাপের কার্ড এই নামেই পড়ে
    totalSeconds: acSum(series, (r) => r.seconds),
    week: { seconds: acSum(last7, (r) => r.seconds), days: last7.filter((r) => r.seconds > 0).length },
    month: { seconds: acSum(series, (r) => r.seconds), days: series.filter((r) => r.seconds > 0).length },
    platforms,
    series,
    hours,
    peakHour,
    streak,
    titles,
    finished,
  });
}

/* ---------------------------------------------------------------- routing */
export function activityRoute(request, env, ctx, p) {
  const POST = request.method === "POST", GET = request.method === "GET";
  if (p === "/v1/activity" && POST) return acBeat(request, env);
  if ((p === "/v1/me/stats" || p === "/v1/activity/me") && GET) return acMine(request, env);
  return null;
}

export default { activityRoute };
