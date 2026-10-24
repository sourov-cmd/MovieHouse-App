/**
 * MovieHouse \u2014 \u0995\u09c7 \u0985\u09cd\u09af\u09be\u09aa\u09c7 \u0986\u099b\u09c7, \u0995\u09a4\u0995\u09cd\u09b7\u09a3, \u0995\u09bf\u09b8\u09c7 (`/v1/activity`, `/v1/me/stats`)
 * =============================================================================
 * \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 "\u0986\u099c \u0995\u09a4\u099c\u09a8 / \u098f\u0996\u09a8 \u0995\u09c7 \u09b2\u09be\u0987\u09ad / \u0995\u09c7 \u0995\u09a4\u0995\u09cd\u09b7\u09a3 / \u09ab\u09cb\u09a8 \u09a8\u09be TV / \u0995\u09cb\u09a8 \u09b8\u09ae\u09af\u09bc\u09c7" \u2014 \u09b8\u09ac\u0987
 * \u098f\u0995\u099f\u09be \u099b\u09cb\u099f \u09b8\u0982\u0995\u09c7\u09a4 \u09a5\u09c7\u0995\u09c7: \u0985\u09cd\u09af\u09be\u09aa \u09b8\u09be\u09ae\u09a8\u09c7 \u09a5\u09be\u0995\u09b2\u09c7 \u0986\u09b0 \u0987\u0989\u099c\u09be\u09b0 \u09b8\u09be\u0987\u09a8-\u0987\u09a8 \u09a5\u09be\u0995\u09b2\u09c7 \u09ab\u09cb\u09a8/TV
 * `POST /v1/activity` \u09aa\u09be\u09a0\u09be\u09af\u09bc \u2014 \u09b8\u09be\u09ae\u09a8\u09c7 \u098f\u09b2\u09c7 \u098f\u0995\u099f\u09be (`opens:1`), \u09a4\u09be\u09b0\u09aa\u09b0 \u09aa\u09cd\u09b0\u09a4\u09bf N \u09b8\u09c7\u0995\u09c7\u09a8\u09cd\u09a1\u09c7
 * \u098f\u0995\u099f\u09be (\u09b6\u09c7\u09b7 beat-\u098f\u09b0 \u09aa\u09b0 \u0995\u09a4 \u09b8\u09c7\u0995\u09c7\u09a8\u09cd\u09a1), \u09aa\u09c7\u099b\u09a8\u09c7 \u0997\u09c7\u09b2\u09c7 \u098f\u0995\u099f\u09be\u0964
 *
 * D1 WRITE BUDGET (\u09ae\u09be\u09b2\u09bf\u0995: "\u09b2\u09bf\u09ae\u09bf\u099f \u09af\u09c7\u09a8 \u09a8\u09be \u09ab\u09c1\u09b0\u09cb\u09af\u09bc" \u2014 \u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09ec-\u098f\u09b0 outage \u09ae\u09a8\u09c7 \u09b0\u09c7\u0996\u09c7)
 *   \u2022 \u09aa\u09cd\u09b0\u09a4\u09bf beat = \u09a0\u09bf\u0995 \u098f\u0995\u099f\u09be UPSERT, \u098f\u0995\u099f\u09be \u09b8\u09be\u09b0\u09bf\u09a4\u09c7: (user, \u09a6\u09bf\u09a8, platform, device)\u0964
 *     \u0987\u09a8\u09a1\u09c7\u0995\u09cd\u09b8 \u09b6\u09c1\u09a7\u09c1 PRIMARY KEY \u2192 D1-\u098f\u09b0 \u09b9\u09bf\u09b8\u09be\u09ac\u09c7 ~\u09e8 \u09b8\u09be\u09b0\u09bf-\u09b2\u09c7\u0996\u09be/beat\u0964
 *   \u2022 interval \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0 \u09a0\u09bf\u0995 \u0995\u09b0\u09c7: `app_config.activity_beat_sec` (\u09a1\u09bf\u09ab\u09b2\u09cd\u099f \u09ec\u09e6\u09e6)\u0964 \u0989\u09a4\u09cd\u09a4\u09b0\u09c7 `next`
 *     \u09af\u09be\u09af\u09bc; \u0985\u09cd\u09af\u09be\u09aa \u09b8\u09c7\u099f\u09be\u0987 \u09ae\u09be\u09a8\u09c7\u0964 `0` \u09a6\u09bf\u09b2\u09c7 \u0985\u09cd\u09af\u09be\u09aa beat \u09aa\u09be\u09a0\u09be\u09a8\u09cb \u09ac\u09a8\u09cd\u09a7 \u0995\u09b0\u09c7 \u2014 \u0995\u09cb\u09a8\u09cb \u0986\u09aa\u09a1\u09c7\u099f \u099b\u09be\u09a1\u09bc\u09be\u0987\u0964
 *   \u2022 \u09e7\u09e6\u09e6 \u099c\u09a8 \u09a6\u09bf\u09a8\u09c7 \u0997\u09a1\u09bc\u09c7 \u09e8 \u0998\u09a3\u09cd\u099f\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u2248 \u09e7,\u09e8\u09e6\u09e6 beat \u2248 \u09e8,\u09ea\u09e6\u09e6 \u09b8\u09be\u09b0\u09bf-\u09b2\u09c7\u0996\u09be/\u09a6\u09bf\u09a8 (\u09b8\u09c0\u09ae\u09be\u09b0 \u09e8.\u09ea%)\u0964
 *   \u2022 `seconds` \u098f\u0995\u099f\u09be beat-\u098f interval-\u098f\u09b0 \u09a6\u09cd\u09ac\u09bf\u0997\u09c1\u09a3\u09c7\u09b0 \u09ac\u09c7\u09b6\u09bf \u09a8\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09af\u09bc \u09a8\u09be (\u0998\u09a1\u09bc\u09bf \u0998\u09cb\u09b0\u09be\u09a8\u09cb \u09ab\u09cb\u09a8
 *     \u09b9\u09bf\u09b8\u09be\u09ac \u09ab\u09cb\u09b2\u09be\u09a4\u09c7 \u09aa\u09be\u09b0\u09ac\u09c7 \u09a8\u09be)\u0964
 *
 * \u09a6\u09bf\u09a8 \u0993 \u0998\u09a3\u09cd\u099f\u09be Asia/Dhaka (UTC+6) \u09a7\u09b0\u09c7 \u2014 \u09ae\u09be\u09b2\u09bf\u0995 \u0993 \u0987\u0989\u099c\u09be\u09b0\u09b0\u09be \u09ac\u09be\u0982\u09b2\u09be\u09a6\u09c7\u09b6\u09c7; `activity_tz_min`
 * \u09a6\u09bf\u09af\u09bc\u09c7 \u09ac\u09a6\u09b2\u09be\u09a8\u09cb \u09af\u09be\u09af\u09bc\u0964 `hours` = \u09e8\u09ea \u0985\u0995\u09cd\u09b7\u09b0\u09c7\u09b0 \u09ae\u09be\u09b8\u09cd\u0995 ('0'/'1'), \u0993\u0987 \u0998\u09a3\u09cd\u099f\u09be\u09af\u09bc \u0985\u09cd\u09af\u09be\u09aa \u0996\u09cb\u09b2\u09be \u099b\u09bf\u09b2 \u0995\u09bf \u09a8\u09be\u0964
 *
 * \u09aa\u09a1\u09bc\u09be (\u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2, \u0987\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u0995\u09be\u09b0\u09cd\u09a1) = \u0985\u09b2\u09cd\u09aa \u0995\u09af\u09bc\u09c7\u0995\u099f\u09be aggregate query, \u09e9\u09e6\u2013\u09ef\u09e6 \u09a6\u09bf\u09a8\u09c7\u09b0
 * \u09b8\u09be\u09b0\u09bf\u09b0 \u0989\u09aa\u09b0; D1 read \u09b8\u09c0\u09ae\u09be \u09eb\u09e6 \u09b2\u0995\u09cd\u09b7/\u09a6\u09bf\u09a8 \u2014 \u098f\u0996\u09be\u09a8\u09c7 \u099a\u09bf\u09a8\u09cd\u09a4\u09be \u09a8\u09c7\u0987\u0964
 */

import { mhConfig } from "./config.js";

export const AC_DEFAULT_BEAT_SEC = 600;
export const AC_LIVE_WINDOW_MS = 15 * 60 * 1000; // \u09b6\u09c7\u09b7 beat \u09e7\u09eb \u09ae\u09bf\u09a8\u09bf\u099f\u09c7\u09b0 \u09ae\u09a7\u09cd\u09af\u09c7 = "\u098f\u0996\u09a8 \u09b2\u09be\u0987\u09ad"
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
/** \u099f\u09c7\u09ac\u09bf\u09b2 \u098f\u0995\u09ac\u09be\u09b0\u0987 \u09ac\u09be\u09a8\u09be\u09a8\u09cb \u09b9\u09af\u09bc (\u09aa\u09cd\u09b0\u09a4\u09bf isolate-\u098f \u098f\u0995\u09ac\u09be\u09b0 \u09af\u09be\u099a\u09be\u0987) \u2014 \u09aa\u09cd\u09b0\u09a4\u09bf beat-\u098f \u09a8\u09af\u09bc\u0964 */
export async function acEnsure(env) {
  if (acReady) return;
  await env.STORE.prepare(AC_SCHEMA).run();
  acReady = true;
}
/** \u099f\u09c7\u09b8\u09cd\u099f\u09c7\u09b0 \u099c\u09a8\u09cd\u09af: isolate-\u098f\u09b0 "\u09ac\u09be\u09a8\u09be\u09a8\u09cb \u0986\u099b\u09c7" \u09b8\u09cd\u09ae\u09c3\u09a4\u09bf \u09ae\u09c1\u099b\u09c7 \u09a6\u09c7\u09af\u09bc\u0964 */
export function acResetForTests() { acReady = false; }

/* ------------------------------------------------------------------- time */
export function acTzMin(cfg) {
  const v = Number(cfg && cfg.activity_tz_min);
  return Number.isFinite(v) && Math.abs(v) <= 14 * 60 ? v : 360; // Asia/Dhaka
}
/** \u098f\u0995 \u09ae\u09c1\u09b9\u09c2\u09b0\u09cd\u09a4\u09c7\u09b0 \u09b8\u09cd\u09a5\u09be\u09a8\u09c0\u09af\u09bc \u09a6\u09bf\u09a8 ('YYYY-MM-DD') \u0993 \u0998\u09a3\u09cd\u099f\u09be (0\u201323)\u0964 */
export function acLocal(ms, tzMin) {
  const d = new Date(ms + tzMin * 60000);
  return { day: d.toISOString().slice(0, 10), hour: d.getUTCHours() };
}
/** \u0986\u099c \u09a5\u09c7\u0995\u09c7 \u09aa\u09c7\u099b\u09a8\u09c7 `n` \u09a6\u09bf\u09a8\u09c7\u09b0 \u09a4\u09be\u09b2\u09bf\u0995\u09be (\u09aa\u09c1\u09b0\u09a8\u09cb \u2192 \u09a8\u09a4\u09c1\u09a8), \u09b8\u09cd\u09a5\u09be\u09a8\u09c0\u09af\u09bc \u09a6\u09bf\u09a8\u09c7\u0964 */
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
  if (beat === 0) return acJson({ ok: true, next: 0, counted: false }); // \u09ac\u09a8\u09cd\u09a7: \u0985\u09cd\u09af\u09be\u09aa \u09a5\u09be\u09ae\u09ac\u09c7, \u0995\u09bf\u099b\u09c1 \u09b2\u09c7\u0996\u09be \u09b9\u09af\u09bc \u09a8\u09be

  const body = await request.json().catch(() => ({}));
  const opens = body && (body.opens === 1 || body.opens === true || body.opens === "1") ? 1 : 0;
  let seconds = Math.round(Number(body && body.seconds) || 0);
  if (!Number.isFinite(seconds) || seconds < 0) seconds = 0;
  seconds = Math.min(seconds, beat * 2);
  let platform = String((body && body.platform) || "android").toLowerCase();
  if (!AC_PLATFORMS.has(platform)) platform = "android";
  const appVersion = Number.isFinite(Number(body && body.appVersion)) ? Math.round(Number(body.appVersion)) : null;
  if (opens === 0 && seconds === 0) return acJson({ ok: true, next: beat, counted: false }); // \u0995\u09bf\u099b\u09c1 \u09ac\u09b2\u09be\u09b0 \u09a8\u09c7\u0987 \u2192 \u0995\u09bf\u099b\u09c1 \u09b2\u09c7\u0996\u09be \u09a8\u09af\u09bc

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
 * \u09aa\u09cd\u09b0\u09a5\u09ae \u09af\u09c7 versionCode \u09a5\u09c7\u0995\u09c7 \u0985\u09cd\u09af\u09be\u09aa \u09a8\u09bf\u099c\u09c7 beat \u09aa\u09be\u09a0\u09be\u09af\u09bc (1.2.44 = 66)\u0964 \u09a4\u09be\u09b0 \u0986\u0997\u09c7\u09b0 \u0985\u09cd\u09af\u09be\u09aa \u0995\u09bf\u099b\u09c1 \u09aa\u09be\u09a0\u09be\u09af\u09bc
 * \u09a8\u09be, \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0996\u09cb\u09b2\u09be\u09b0 \u09b8\u09ae\u09af\u09bc `GET /v1/auth/me` \u09a1\u09be\u0995\u09c7 \u2014 \u09b8\u09c7\u099f\u09be\u0987 \u098f\u0996\u09be\u09a8\u09c7 "\u098f\u0995\u09ac\u09be\u09b0 \u0996\u09c1\u09b2\u09c7\u099b\u09c7" \u09b9\u09bf\u09b8\u09c7\u09ac\u09c7 \u09b2\u09c7\u0996\u09be \u09b9\u09af\u09bc,
 * \u09af\u09be\u09a4\u09c7 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 "\u0986\u099c \u0995\u09a4\u099c\u09a8 / \u098f\u0996\u09a8 \u0995\u09c7 \u09b2\u09be\u0987\u09ad / \u0995\u09cb\u09a8 \u0998\u09a3\u09cd\u099f\u09be\u09af\u09bc / \u09ab\u09cb\u09a8 \u09a8\u09be TV" \u09b8\u09ac \u09ad\u09be\u09b0\u09cd\u09b8\u09a8\u09c7\u09b0 \u0987\u0989\u099c\u09be\u09b0\u0995\u09c7
 * \u0997\u09cb\u09a8\u09c7, \u0986\u09aa\u09a1\u09c7\u099f\u09c7\u09b0 \u0985\u09aa\u09c7\u0995\u09cd\u09b7\u09be \u099b\u09be\u09a1\u09bc\u09be\u0987\u0964 \u09b8\u09ae\u09af\u09bc (seconds) \u098f\u0996\u09be\u09a8 \u09a5\u09c7\u0995\u09c7 \u0986\u09b8\u09c7 \u09a8\u09be \u2014 \u09aa\u09c1\u09b0\u09a8\u09cb \u0985\u09cd\u09af\u09be\u09aa \u099c\u09be\u09a8\u09be\u09af\u09bc \u09a8\u09be\u0964
 *
 * D1 WRITE BUDGET: \u098f\u0995\u0987 \u09a1\u09bf\u09ad\u09be\u0987\u09b8 AC_OPEN_GAP_MS-\u098f\u09b0 \u09ae\u09a7\u09cd\u09af\u09c7 \u0986\u09ac\u09be\u09b0 \u09a1\u09be\u0995\u09b2\u09c7 \u0995\u09bf\u099b\u09c1 \u09b2\u09c7\u0996\u09be \u09b9\u09af\u09bc \u09a8\u09be (\u0986\u0997\u09c7
 * \u098f\u0995\u099f\u09be \u099b\u09cb\u099f read)\u0964 \u09a6\u09bf\u09a8\u09c7 ~\u09e9\u09e6\u09e6 \u0996\u09cb\u09b2\u09be \u2248 \u09ec\u09e6\u09e6 \u09b8\u09be\u09b0\u09bf-\u09b2\u09c7\u0996\u09be \u2014 \u09b8\u09c0\u09ae\u09be\u09b0 \u09e6.\u09ec%\u0964 `activity_beat_sec = 0`
 * (Count activity \u09ac\u09a8\u09cd\u09a7) \u09b9\u09b2\u09c7 \u098f\u099f\u09be\u0993 \u09ac\u09a8\u09cd\u09a7\u0964
 */
export const AC_FIRST_BEAT_VERSION = 66;
export const AC_OPEN_GAP_MS = 10 * 60 * 1000;

/*
 * 2026-10-13 (audit): old apps (< 66) call /me only on a cold start. A user who signs in today (the app goes
 * straight on, no /me) or keeps the app alive and watches was never counted: panel said 160 active today while
 * 249 distinct accounts had signed in or watched (86 sign-ins, 41 watchers missing \u2014 all on 65). So sign-in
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
    return false; // \u09b9\u09bf\u09b8\u09be\u09ac \u09a8\u09be \u09b9\u09b2\u09c7\u0993 /me-\u09b0 \u0989\u09a4\u09cd\u09a4\u09b0 \u09af\u09be\u09ac\u09c7
  }
}

/* ------------------------------------------------------------- my numbers */
export function acSum(rows, pick) {
  let n = 0;
  for (const r of rows) n += Number(pick(r)) || 0;
  return n;
}

/**
 * GET /v1/me/stats \u2014 \u0987\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u09a6\u09c7\u0996\u09be: \u098f\u0987 \u09b8\u09aa\u09cd\u09a4\u09be\u09b9, \u098f\u0987 \u09ae\u09be\u09b8, \u09ab\u09cb\u09a8 \u09ac\u09a8\u09be\u09ae TV, \u09a6\u09bf\u09a8\u09c7 \u09a6\u09bf\u09a8\u09c7, \u0995\u09cb\u09a8
 * \u0998\u09a3\u09cd\u099f\u09be\u09af\u09bc \u09ac\u09c7\u09b6\u09bf, \u0995\u09a4 \u099f\u09be\u0987\u099f\u09c7\u09b2 \u09b6\u09c7\u09b7 \u0995\u09b0\u09c7\u099b\u09c7, \u099f\u09be\u09a8\u09be \u0995\u09a4 \u09a6\u09bf\u09a8\u0964 \u09b6\u09c1\u09a7\u09c1 \u09a8\u09bf\u099c\u09c7\u09b0 \u09b8\u09be\u09b0\u09bf; \u0985\u09a8\u09cd\u09af \u0995\u09be\u09b0\u09cb \u0995\u09bf\u099b\u09c1 \u09a8\u09af\u09bc\u0964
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
  } catch { /* history \u09ac\u09a8\u09cd\u09a7 \u09a5\u09be\u0995\u09b2\u09c7 \u09b6\u09c2\u09a8\u09cd\u09af */ }
  let peakHour = null, peak = 0;
  hours.forEach((n, i) => { if (n > peak) { peak = n; peakHour = i; } });
  return acJson({
    ok: true,
    tzMin: tz,
    days: series,                       // \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u0995\u09be\u09b0\u09cd\u09a1 \u098f\u0987 \u09a8\u09be\u09ae\u09c7\u0987 \u09aa\u09a1\u09bc\u09c7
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
