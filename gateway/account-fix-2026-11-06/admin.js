/**
 * MovieHouse \u2014 \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 API (`/v1/admin/*`)
 * =============================================================================
 * \u09a8\u09bf\u09af\u09bc\u09ae:
 *   \u2022 \u09b6\u09c1\u09a7\u09c1 env.ADMIN_EMAILS-\u098f \u09a5\u09be\u0995\u09be \u09a0\u09bf\u0995\u09be\u09a8\u09be\u0997\u09c1\u09b2\u09cb \u09a2\u09c1\u0995\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7\u0964 \u0985\u09a8\u09cd\u09af \u0995\u09c7\u0989 \u0987\u09ae\u09c7\u0987\u09b2 \u09a6\u09bf\u09b2\u09c7
 *     \u0989\u09a4\u09cd\u09a4\u09b0 \u09b9\u09c1\u09ac\u09b9\u09c1 \u098f\u0995\u0987 ({ok:true}) \u2014 \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0995\u09cb\u09a8\u09cb \u0995\u09cb\u09a1 \u09af\u09be\u09af\u09bc \u09a8\u09be\u0964 \u0995\u09c7 \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8, \u09b8\u09c7\u099f\u09be
 *     \u09ac\u09be\u0987\u09b0\u09c7 \u09a5\u09c7\u0995\u09c7 \u09ac\u09cb\u099d\u09be\u09b0 \u0989\u09aa\u09be\u09af\u09bc \u09a8\u09c7\u0987\u0964
 *   \u2022 \u09b2\u0997\u0987\u09a8 \u09b8\u09c7\u0987 \u098f\u0995\u0987 OTP \u09aa\u09a6\u09cd\u09a7\u09a4\u09bf\u09a4\u09c7, \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0986\u09b2\u09be\u09a6\u09be purpose ('admin') \u0993 \u0986\u09b2\u09be\u09a6\u09be
 *     \u09b8\u09c7\u09b6\u09a8 \u099f\u09c7\u09ac\u09bf\u09b2 \u2014 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09b8\u09c7\u09b6\u09a8 \u09a6\u09bf\u09af\u09bc\u09c7 \u0995\u0996\u09a8\u09cb\u0987 \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 API \u099b\u09cb\u0981\u09af\u09bc\u09be \u09af\u09be\u09af\u09bc \u09a8\u09be\u0964
 *   \u2022 \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be \u09aa\u09b0\u09bf\u09ac\u09b0\u09cd\u09a4\u09a8 `admin_audit`-\u098f \u09b2\u09c7\u0996\u09be \u09b9\u09af\u09bc (\u0995\u09c7, \u0995\u0996\u09a8, \u0995\u09c0, \u0995\u09cb\u09a8 IP)\u0964
 *   \u2022 \u09b8\u09ac \u09a1\u09c7\u09b8\u09cd\u099f\u09cd\u09b0\u09be\u0995\u09cd\u099f\u09bf\u09ad \u0995\u09be\u099c soft \u2014 \u0987\u0989\u099c\u09be\u09b0 \u09a1\u09bf\u09b2\u09bf\u099f \u09ae\u09be\u09a8\u09c7 status='deleted' + \u09b8\u09c7\u09b6\u09a8 \u09ac\u09be\u09a4\u09bf\u09b2,
 *     \u09b8\u09be\u09b0\u09bf \u09ae\u09cb\u099b\u09be \u09b9\u09af\u09bc \u09a8\u09be (owner rule: \u0995\u09bf\u099b\u09c1 \u09b9\u09be\u09b0\u09be\u09a8\u09cb \u09af\u09be\u09ac\u09c7 \u09a8\u09be)\u0964
 */

import { mhConfig, mhConfigSet, MH_CONFIG_DEFAULTS } from "./config.js";
import { mhSecret, mhSecretSet } from "./secrets.js";
import { mhBrevoKeys, mhBrevoLeft, mhBrevoReset, mhSendLoginCode, mhSha256, mhNormEmail, mhUserSession, mhPwOk, mhPwHash, mhPwFails, mhGuard, mhGuardClear, mhEnsurePwGuard, MH_BREVO_RESERVE, ahBrevoTrack, ahBrevoNextResetMs } from "./auth.js";
import { acEnsure, acDays, acLocal, acTzMin, acBeatSec, AC_LIVE_WINDOW_MS } from "./activity.js";
import { abOverview, abBlock } from "./abuse.js";

// \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09b8\u09c7\u09b6\u09a8 \u09e9\u09e6 \u09a6\u09bf\u09a8\u0964 \u0986\u0997\u09c7 \u09e7\u09e8 \u0998\u09a3\u09cd\u099f\u09be \u099b\u09bf\u09b2, \u09a4\u09be\u0987 \u09ae\u09be\u09b2\u09bf\u0995\u0995\u09c7 \u09a6\u09bf\u09a8\u09c7 \u09a6\u09c1-\u09a4\u09bf\u09a8\u09ac\u09be\u09b0
// \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 OTP \u09a8\u09bf\u09a4\u09c7 \u09b9\u09a4\u09cb \u2014 \u09b6\u09c1\u09a7\u09c1 \u09ae\u09c7\u09af\u09bc\u09be\u09a6 \u09b6\u09c7\u09b7 \u09b9\u0993\u09af\u09bc\u09be\u09b0 \u0995\u09be\u09b0\u09a3\u09c7\u0987 \u09ae\u09c7\u0987\u09b2 \u0996\u09b0\u099a \u09b9\u09a4\u09cb\u0964
const AD_SESSION_TTL_MS = 30 * 24 * 60 * 60 * 1000;
const AD_CODE_TTL_MS = 10 * 60 * 1000;
const AD_RESEND_MS = 60 * 1000;
const AD_MAX_ATTEMPTS = 5;
const HOUR = 60 * 60 * 1000;
const DAY = 24 * HOUR;

const adJson = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });

const adNow = () => Date.now();
const adUuid = () => crypto.randomUUID();

function adToken() {
  const a = new Uint8Array(32);
  crypto.getRandomValues(a);
  return [...a].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function adEq(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

async function adBody(request) {
  try {
    return await request.json();
  } catch {
    return {};
  }
}

/** env.ADMIN_EMAILS = \u0995\u09ae\u09be \u09a6\u09bf\u09af\u09bc\u09c7 \u0986\u09b2\u09be\u09a6\u09be \u09a4\u09be\u09b2\u09bf\u0995\u09be */
export function adAdminList(env) {
  return String(env.ADMIN_EMAILS || "")
    .split(/[,\s]+/)
    .map((e) => mhNormEmail(e))
    .filter((e) => e.includes("@"));
}

const adIsAdmin = (env, email) => adAdminList(env).includes(mhNormEmail(email));

async function adEnsure(env) {
  await env.STORE.prepare(
    `CREATE TABLE IF NOT EXISTS admin_sessions (
       token_hash TEXT PRIMARY KEY, email TEXT NOT NULL, ip TEXT,
       created INTEGER NOT NULL, last_seen INTEGER NOT NULL,
       expires INTEGER NOT NULL, revoked INTEGER NOT NULL DEFAULT 0)`
  ).run();
  await env.STORE.prepare(
    `CREATE TABLE IF NOT EXISTS admin_audit (
       id TEXT PRIMARY KEY, at INTEGER NOT NULL, email TEXT NOT NULL,
       action TEXT NOT NULL, target TEXT, detail TEXT, ip TEXT)`
  ).run();
}

async function adAudit(env, sess, action, target, detail, ip) {
  try {
    await env.STORE.prepare(
      "INSERT INTO admin_audit (id,at,email,action,target,detail,ip) VALUES (?,?,?,?,?,?,?)"
    )
      .bind(adUuid(), adNow(), sess?.email || "system", action, target || null, detail ? String(detail).slice(0, 400) : null, ip || null)
      .run();
  } catch {
    /* \u0985\u09a1\u09bf\u099f \u09b2\u09bf\u0996\u09a4\u09c7 \u09a8\u09be \u09aa\u09be\u09b0\u09b2\u09c7\u0993 \u09ae\u09c2\u09b2 \u0995\u09be\u099c \u0986\u099f\u0995\u09be\u09ac\u09c7 \u09a8\u09be */
  }
}

/* ------------------------------------------------------------------ login */
async function adLoginRequest(request, env) {
  const b = await adBody(request);
  const email = mhNormEmail(b.email);
  const ip = request.headers.get("cf-connecting-ip") || null;
  const now = adNow();

  // \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09a8\u09be \u09b9\u09b2\u09c7\u0993 \u098f\u0995\u0987 \u0989\u09a4\u09cd\u09a4\u09b0 \u2014 \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u0995\u09be\u09b0\u09be \u09a4\u09be \u09ab\u09be\u0981\u09b8 \u09b9\u09af\u09bc \u09a8\u09be
  if (!email.includes("@") || !adIsAdmin(env, email)) {
    await adAudit(env, null, "admin_login_denied", email, "not in ADMIN_EMAILS", ip);
    return adJson({ ok: true, expiresInMs: AD_CODE_TTL_MS });
  }

  const recent = await env.STORE.prepare(
    "SELECT MAX(created) AS last FROM auth_codes WHERE email = ? AND purpose = 'admin' AND created > ?"
  )
    .bind(email, now - HOUR)
    .first();
  if (recent && recent.last && now - recent.last < AD_RESEND_MS)
    return adJson({ ok: false, error: "too_soon", retryAfterMs: AD_RESEND_MS - (now - recent.last) }, 429);

  const a = new Uint32Array(1);
  crypto.getRandomValues(a);
  const code = String(a[0] % 1000000).padStart(6, "0");
  await env.STORE.prepare(
    "INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires) VALUES (?,?,?,'admin',?,?,?)"
  )
    .bind(adUuid(), email, await mhSha256(code + (env.AUTH_SALT || "")), ip, now, now + AD_CODE_TTL_MS)
    .run();

  const sent = await mhSendLoginCode(env, email, code, "admin");
  if (!sent.ok) return adJson({ ok: false, error: "mail_failed", detail: sent.why }, 502);
  await adAudit(env, { email }, "admin_login_code", email, null, ip);
  return adJson({ ok: true, expiresInMs: AD_CODE_TTL_MS });
}

async function adLoginVerify(request, env) {
  const b = await adBody(request);
  const email = mhNormEmail(b.email);
  const code = String(b.code || "").trim();
  const ip = request.headers.get("cf-connecting-ip") || null;
  const now = adNow();
  if (!/^\d{6}$/.test(code) || !adIsAdmin(env, email))
    return adJson({ ok: false, error: "wrong_code" }, 400);

  const row = await env.STORE.prepare(
    "SELECT * FROM auth_codes WHERE email = ? AND purpose = 'admin' AND used = 0 AND expires > ? ORDER BY created DESC LIMIT 1"
  )
    .bind(email, now)
    .first();
  if (!row) return adJson({ ok: false, error: "code_expired" }, 400);
  if (row.attempts >= AD_MAX_ATTEMPTS) return adJson({ ok: false, error: "too_many_attempts" }, 429);

  const hash = await mhSha256(code + (env.AUTH_SALT || ""));
  if (!adEq(hash, row.code_hash)) {
    await env.STORE.prepare("UPDATE auth_codes SET attempts = attempts + 1 WHERE id = ?").bind(row.id).run();
    await adAudit(env, { email }, "admin_login_failed", email, `attempt ${row.attempts + 1}`, ip);
    return adJson({ ok: false, error: "wrong_code", left: AD_MAX_ATTEMPTS - row.attempts - 1 }, 400);
  }
  await env.STORE.prepare("UPDATE auth_codes SET used = 1 WHERE id = ?").bind(row.id).run();

  const token = adToken();
  await env.STORE.prepare(
    "INSERT INTO admin_sessions (token_hash,email,ip,created,last_seen,expires,revoked) VALUES (?,?,?,?,?,?,0)"
  )
    .bind(await mhSha256(token + (env.AUTH_SALT || "")), email, ip, now, now, now + AD_SESSION_TTL_MS)
    .run();
  await adAudit(env, { email }, "admin_login", email, null, ip);
  return adJson({ ok: true, token, email, expiresAt: now + AD_SESSION_TTL_MS });
}

async function adSession(env, request) {
  const h = request.headers.get("authorization") || "";
  const m = h.match(/^Bearer\s+([a-f0-9]{64})$/i);
  if (!m) return null;
  const s = await env.STORE.prepare(
    "SELECT * FROM admin_sessions WHERE token_hash = ? AND revoked = 0 AND expires > ?"
  )
    .bind(await mhSha256(m[1] + (env.AUTH_SALT || "")), adNow())
    .first();
  if (!s) return null;
  if (!adIsAdmin(env, s.email)) return null; // \u09a4\u09be\u09b2\u09bf\u0995\u09be \u09a5\u09c7\u0995\u09c7 \u09ac\u09be\u09a6 \u09a6\u09bf\u09b2\u09c7 \u09b8\u09c7\u09b6\u09a8\u0993 \u0985\u099a\u09b2
  return s;
}

/* --------------------------------------------------------------- overview */
async function adOverview(env) {
  const now = adNow();
  const one = async (sql, ...args) => {
    try {
      const r = await env.STORE.prepare(sql).bind(...args).first();
      return r ? Number(Object.values(r)[0]) || 0 : 0;
    } catch {
      return 0;
    }
  };
  // "New today" is the Bangladesh day (activity_tz_min), not the last 24 hours, and never counts an account
  // that was deleted (2026-10-10: the tile said 39 at 13:00 BD time when 19 had signed up since midnight).
  const tz = acTzMin(await mhConfig(env));
  const [day0] = acDays(now, tz, 1);
  const [day6] = acDays(now, tz, 7);
  const midnight = (d) => Date.parse(d + "T00:00:00Z") - tz * 60_000;
  const [users, newToday, new7d, banned, activeSessions, devices, dlActive, dlToday, codes1h, failed1h, unverified] =
    await Promise.all([
      one("SELECT COUNT(*) FROM users WHERE status != 'deleted'"),
      one("SELECT COUNT(*) FROM users WHERE created >= ? AND status != 'deleted'", midnight(day0)),
      one("SELECT COUNT(*) FROM users WHERE created >= ? AND status != 'deleted'", midnight(day6)),
      one("SELECT COUNT(*) FROM users WHERE status = 'banned'"),
      one("SELECT COUNT(*) FROM sessions WHERE revoked = 0 AND expires > ?", now),
      one("SELECT COUNT(*) FROM devices WHERE revoked = 0"),
      one("SELECT COUNT(*) FROM downloads WHERE status = 'active'"),
      one("SELECT COUNT(*) FROM downloads WHERE created > ?", now - DAY),
      one("SELECT COUNT(*) FROM auth_codes WHERE created > ?", now - HOUR),
      one("SELECT COALESCE(SUM(attempts),0) FROM auth_codes WHERE created > ?", now - HOUR),
      // accounts that never confirmed their e-mail: counted in "All accounts", shown beside it
      one("SELECT COUNT(*) FROM users WHERE status != 'deleted' AND COALESCE(email_verified, 0) = 0"),
    ]);

  let topIps = [];
  let topTitles = [];
  try {
    topIps = (
      await env.STORE.prepare(
        "SELECT ip, COUNT(*) AS n, COUNT(DISTINCT email) AS emails FROM auth_codes WHERE created > ? AND ip IS NOT NULL GROUP BY ip ORDER BY n DESC LIMIT 5"
      )
        .bind(now - DAY)
        .all()
    ).results || [];
    topTitles = (
      await env.STORE.prepare(
        "SELECT type, tmdb_id, COUNT(*) AS n FROM downloads WHERE created > ? GROUP BY type, tmdb_id ORDER BY n DESC LIMIT 8"
      )
        .bind(now - 7 * DAY)
        .all()
    ).results || [];
  } catch {
    /* \u0996\u09be\u09b2\u09bf \u09a5\u09be\u0995\u09b2\u09c7 \u09a1\u09cd\u09af\u09be\u09b6\u09ac\u09cb\u09b0\u09cd\u09a1 \u09b6\u09c2\u09a8\u09cd\u09af \u09a6\u09c7\u0996\u09be\u09ac\u09c7, \u0995\u09cd\u09b0\u09cd\u09af\u09be\u09b6 \u09a8\u09af\u09bc */
  }

  return adJson({
    ok: true,
    stats: { users, newToday, new7d, banned, activeSessions, devices, dlActive, dlToday, codes1h, failed1h, unverified, verified: Math.max(0, users - unverified) },
    topIps,
    topTitles,
    config: await mhConfig(env, true),
    time: new Date().toISOString(),
  });
}

/* ------------------------------------------------------------------ users */
async function adUsers(request, env, url) {
  const q = (url.searchParams.get("q") || "").trim().toLowerCase();
  const limit = Math.min(Number(url.searchParams.get("limit")) || 25, 100);
  const offset = Math.max(Number(url.searchParams.get("offset")) || 0, 0);
  const like = `%${q}%`;
  // \u09aa\u09cd\u09b0\u09a4\u09bf \u09b8\u09be\u09b0\u09bf\u09a4\u09c7 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 \u09b2\u09be\u0987\u09a8\u099f\u09be \u09b2\u09c7\u0996\u09be\u09b0 \u09ae\u09a4\u09cb \u09a4\u09a5\u09cd\u09af: \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u0986\u099b\u09c7 \u0995\u09bf \u09a8\u09be, \u0987\u09ae\u09c7\u0987\u09b2 \u09af\u09be\u099a\u09be\u0987, \u0995\u09af\u09bc\u099f\u09be
  // \u09a1\u09bf\u09ad\u09be\u0987\u09b8, \u09b6\u09c7\u09b7 \u0995\u09ac\u09c7 \u0985\u09cd\u09af\u09be\u09aa \u0996\u09c1\u09b2\u09c7\u099b\u09c7 (activity_days \u2014 \u09b8\u09ac \u09ad\u09be\u09b0\u09cd\u09b8\u09a8\u09c7\u09b0 /me \u09a5\u09c7\u0995\u09c7), \u0995\u09bf\u09b8\u09c7 (\u09ab\u09cb\u09a8/TV)\u0964
  // \u0986\u0997\u09c7 \u098f\u0997\u09c1\u09b2\u09cb \u09af\u09c7\u09a4 \u09a8\u09be, \u0985\u09cd\u09af\u09be\u09aa "no password � no activity" \u09a7\u09b0\u09c7 \u09a8\u09bf\u09a4 \u2014 \u09ad\u09c1\u09b2 (\u09ae\u09be\u09b2\u09bf\u0995, \u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09ef)\u0964
  const cols = `u.id, u.email, u.status, u.created, u.last_seen, u.country, u.email_verified,
       (u.password_hash IS NOT NULL) AS has_password, u.otp_exempt,
       (SELECT COUNT(*) FROM devices d WHERE d.user_id = u.id AND d.revoked = 0) AS devices,
       (SELECT MAX(a.last_at) FROM activity_days a WHERE a.user_id = u.id) AS last_open,
       (SELECT COALESCE(SUM(a.seconds), 0) FROM activity_days a WHERE a.user_id = u.id AND a.day >= ? AND ${AD_LAB}) AS seconds_30d,
       (SELECT COUNT(DISTINCT a.day) FROM activity_days a WHERE a.user_id = u.id AND a.day >= ?) AS days_30d,
       (SELECT GROUP_CONCAT(DISTINCT d.platform) FROM devices d WHERE d.user_id = u.id AND d.revoked = 0) AS platforms`;
  const since30 = acDays(adNow(), acTzMin(await mhConfig(env)), 30)[0];
  let rows;
  try {
    rows = q
      ? await env.STORE.prepare(`SELECT ${cols} FROM users u WHERE u.email LIKE ? ORDER BY u.created DESC LIMIT ? OFFSET ?`).bind(since30, since30, like, limit, offset).all()
      : await env.STORE.prepare(`SELECT ${cols} FROM users u ORDER BY u.created DESC LIMIT ? OFFSET ?`).bind(since30, since30, limit, offset).all();
  } catch {
    // activity_days \u098f\u0996\u09a8\u09cb \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 (\u09a8\u09a4\u09c1\u09a8 \u09a1\u09c7\u099f\u09be\u09ac\u09c7\u099c) \u0986\u0997\u09c7\u09b0 \u09b8\u09b0\u09b2 \u09a4\u09be\u09b2\u09bf\u0995\u09be
    rows = q
      ? await env.STORE.prepare("SELECT id,email,status,created,last_seen,country,(password_hash IS NOT NULL) AS has_password FROM users WHERE email LIKE ? ORDER BY created DESC LIMIT ? OFFSET ?").bind(like, limit, offset).all()
      : await env.STORE.prepare("SELECT id,email,status,created,last_seen,country,(password_hash IS NOT NULL) AS has_password FROM users ORDER BY created DESC LIMIT ? OFFSET ?").bind(limit, offset).all();
  }
  let total = null;
  /* 2026-10-31 (Viktor): a search reports how many accounts MATCH, not the whole user count ("1 of 5708" read as broken). */
  try {
    total = q
      ? await env.STORE.prepare("SELECT COUNT(*) AS n FROM users WHERE status != 'deleted' AND email LIKE ?").bind(like).first()
      : await env.STORE.prepare("SELECT COUNT(*) AS n FROM users WHERE status != 'deleted'").first();
  } catch { total = null; }
  const users = (rows.results || []).map((r) => ({
    ...r,
    hasPassword: !!r.has_password,
    emailVerified: !!r.email_verified,
    lastOpen: r.last_open || null,
    last_active: r.last_open || 0,
    seconds_30d: Number(r.seconds_30d) || 0,
    days_30d: Number(r.days_30d) || 0,
    devices: Number(r.devices) || 0,
    platforms: r.platforms ? String(r.platforms).split(",") : [],
  }));
  return adJson({ ok: true, users, limit, offset, total: total ? Number(total.n) || 0 : null });
}

async function adUserDetail(env, id) {
  const user = await env.STORE.prepare("SELECT * FROM users WHERE id = ?").bind(id).first();
  if (!user) return adJson({ ok: false, error: "not_found" }, 404);
  const now = adNow();
  const [devices, sessions, downloads, ent] = await Promise.all([
    env.STORE.prepare(
      "SELECT id,name,platform,app_version,device_key,first_seen,last_seen,revoked FROM devices WHERE user_id = ? ORDER BY last_seen DESC LIMIT 20"
    )
      .bind(id)
      .all(),
    env.STORE.prepare("SELECT COUNT(*) AS n FROM sessions WHERE user_id = ? AND revoked = 0 AND expires > ?")
      .bind(id, now)
      .first(),
    env.STORE.prepare(
      "SELECT id,type,tmdb_id,season,episode,quality,status,created FROM downloads WHERE user_id = ? ORDER BY created DESC LIMIT 20"
    )
      .bind(id)
      .all(),
    env.STORE.prepare("SELECT * FROM v_entitlement WHERE user_id = ?").bind(id).first(),
  ]);
  // \u09e9\u09e6 \u09a6\u09bf\u09a8\u09c7\u09b0 \u09ac\u09cd\u09af\u09ac\u09b9\u09be\u09b0 (activity.js) \u2014 \u09a6\u09bf\u09a8\u09c7 \u09a6\u09bf\u09a8\u09c7, \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be \u09a6\u09bf\u09a8\u09c7 \u0995\u09cb\u09a8 \u09a1\u09bf\u09ad\u09be\u0987\u09b8\u09c7 \u0995\u09a4\u0995\u09cd\u09b7\u09a3; \u099f\u09c7\u09ac\u09bf\u09b2 \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u0996\u09be\u09b2\u09bf
  let activity = { days: [], totalSeconds: 0, activeDays: 0, hours: new Array(24).fill(0) };
  let history = { rows: 0, lastAt: 0 };
  try {
    await acEnsure(env);
    const since = acDays(now, acTzMin(await mhConfig(env)), 30)[0];
    const rows = (
      await env.STORE.prepare(
        "SELECT day, platform, device_id, seconds, opens, first_at, last_at, app_version, hours FROM activity_days WHERE user_id = ? AND day >= ? ORDER BY day DESC, seconds DESC"
      ).bind(id, since).all()
    ).results || [];
    const byDay = new Map();
    for (const r of rows) {
      const d = byDay.get(r.day) || { day: r.day, seconds: 0, opens: 0, devices: [], seen: new Array(24).fill(false) };
      d.seconds += r.seconds || 0; d.opens += r.opens || 0;
      d.devices.push({ deviceId: r.device_id || "", platform: r.platform, appVersion: Number(r.app_version) || 0, seconds: r.seconds || 0, firstAt: r.first_at, lastAt: r.last_at });
      const h = String(r.hours || "");
      for (let i = 0; i < 24 && i < h.length; i++) if (h[i] === "1" && !d.seen[i]) { d.seen[i] = true; activity.hours[i]++; }
      byDay.set(r.day, d);
    }
    activity.days = [...byDay.values()].map(({ seen, ...d }) => d);
    activity.totalSeconds = activity.days.reduce((a, d) => a + d.seconds, 0);
    activity.activeDays = activity.days.filter((d) => d.seconds > 0).length;
    const hrow = await env.STORE.prepare("SELECT COUNT(*) AS rows, MAX(updated) AS lastAt FROM watch_progress WHERE user_id = ?").bind(id).first();
    history = { rows: Number(hrow && hrow.rows) || 0, lastAt: Number(hrow && hrow.lastAt) || 0 };
  } catch { /* \u0996\u09be\u09b2\u09bf */ }
  return adJson({
    ok: true,
    user,
    devices: devices.results || [],
    activeSessions: sessions ? sessions.n : 0,
    downloads: downloads.results || [],
    entitlement: ent || null,
    activity,
    history,
    liveSince: now - AC_LIVE_WINDOW_MS,
  });
}

/* ------------------------------------------------------------- analytics */
/**
 * GET /v1/admin/stats?days=30 \u2014 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 Overview: \u098f\u0996\u09a8 \u09b2\u09be\u0987\u09ad, \u0986\u099c/\u09ed \u09a6\u09bf\u09a8/\u09e9\u09e6 \u09a6\u09bf\u09a8\u09c7 \u0995\u09a4\u099c\u09a8,
 * \u09a6\u09bf\u09a8\u09c7 \u09a6\u09bf\u09a8\u09c7 (\u0987\u0989\u099c\u09be\u09b0, \u09b8\u09ae\u09af\u09bc, \u0996\u09cb\u09b2\u09be, \u09ab\u09cb\u09a8/TV), \u0995\u09cb\u09a8 \u0998\u09a3\u09cd\u099f\u09be\u09af\u09bc \u0995\u09a4\u099c\u09a8, \u09ab\u09cb\u09a8 \u09ac\u09a8\u09be\u09ae TV, \u0985\u09cd\u09af\u09be\u09aa \u09ad\u09be\u09b0\u09cd\u09b8\u09a8,
 * \u09a8\u09a4\u09c1\u09a8 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f/\u09a6\u09bf\u09a8, \u0995\u09cb\u09a8 \u099f\u09be\u0987\u099f\u09c7\u09b2 \u09ac\u09c7\u09b6\u09bf \u09a6\u09c7\u0996\u09be \u09b9\u099a\u09cd\u099b\u09c7\u0964 \u09b8\u09ac \u09ae\u09bf\u09b2\u09bf\u09af\u09bc\u09c7 \u09ec\u099f\u09be \u09aa\u09a1\u09bc\u09be-query; \u0995\u09cb\u09a8\u09cb \u09b2\u09c7\u0996\u09be \u09a8\u09af\u09bc\u0964
 * `days` 7\u201390\u0964 \u09ab\u09b2 \u09ec\u09e6 \u09b8\u09c7\u0995\u09c7\u09a8\u09cd\u09a1 isolate-\u098f \u0995\u09cd\u09af\u09be\u09b6 \u2014 \u09ae\u09be\u09b2\u09bf\u0995 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2 \u09ac\u09be\u09b0\u09ac\u09be\u09b0 \u0996\u09c1\u09b2\u09b2\u09c7\u0993 D1-\u098f \u099a\u09be\u09aa \u09a8\u09c7\u0987\u0964
 */
let adStatsCache = { key: "", at: 0, body: null };

/*
 * LAB DEVICES DO NOT COUNT (audit 2026-10-12). Of the 54 h "time in app" the panel showed for 30 days, 53 h 27 m came
 * from the owner's Android emulators (phone "sdk_gphone64_x86_64", TV "sdk_google_atv64_x86_64") left playing during
 * tests \u2014 every real phone's time was minutes. Usage sums (time, opens, active users, the hour strip, the top list)
 * leave out devices whose name is an emulator's; the "Live now" list still shows them, since that is presence.
 */
// 2026-10-12 (2nd pass): also the audit tools' own device ids ("viktor-lab-2026", "viktor-audit-1012"), which have no
// devices row and so slipped past the name test: the one "user" on 9 Oct was one of them, and it set dataSince a day early.
const AD_LAB = "(a.device_id IS NULL OR (a.device_id NOT LIKE 'viktor-%' AND a.device_id NOT IN (SELECT d.id FROM devices d WHERE d.name LIKE '%sdk_g%' OR d.name LIKE '%Emulator%' OR d.name LIKE '%generic_x86%' OR d.name LIKE '%sdk_phone%')))";
async function adStats(env, url) {
  const days = Math.min(90, Math.max(7, Number(url.searchParams.get("days")) || 30));
  const now = adNow();
  if (adStatsCache.body && adStatsCache.key === String(days) && now - adStatsCache.at < 15_000)
    return adJson({ ...adStatsCache.body, cached: true });
  // isolate-\u098f\u09b0 \u09b8\u09cd\u09ae\u09c3\u09a4\u09bf \u09aa\u09cd\u09b0\u09a4\u09bf \u09b0\u09bf\u0995\u09cb\u09af\u09bc\u09c7\u09b8\u09cd\u099f\u09c7 \u09a8\u09a4\u09c1\u09a8 isolate-\u098f \u09b9\u09be\u09b0\u09bf\u09af\u09bc\u09c7 \u09af\u09c7\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7; \u09a4\u09be\u0987 edge cache-\u0993
  // (\u09ec\u09e6 \u09b8\u09c7\u0995\u09c7\u09a8\u09cd\u09a1, colo-\u09ad\u09bf\u09a4\u09cd\u09a4\u09bf\u0995)\u0964 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2 \u098f\u0996\u09a8 \u09a8\u09bf\u099c\u09c7 \u09a8\u09bf\u099c\u09c7 \u09b0\u09bf\u09ab\u09cd\u09b0\u09c7\u09b6 \u0995\u09b0\u09c7 (\u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09ef), \u09ab\u09b2\u09c7 \u09ae\u09bf\u09a8\u09bf\u099f\u09c7
  // \u09af\u09a4\u09ac\u09be\u09b0\u0987 \u09aa\u09a1\u09bc\u09c1\u0995, D1-\u098f \u09aa\u09a1\u09bc\u09be \u09b9\u09af\u09bc \u09b8\u09b0\u09cd\u09ac\u09cb\u099a\u09cd\u099a \u098f\u0995\u09ac\u09be\u09b0\u0964
  const edge = await adEdgeGet(`https://mh-admin.cache/stats?days=${days}`);
  if (edge) { adStatsCache = { key: String(days), at: now, body: edge }; return adJson({ ...edge, cached: "edge" }); }
  await acEnsure(env);
  const cfg = await mhConfig(env, true);
  const tz = acTzMin(cfg);
  const dayList = acDays(now, tz, days);
  const today = dayList[dayList.length - 1];
  const since7 = acDays(now, tz, 7)[0];
  const all = async (sql, ...args) => {
    try { return (await env.STORE.prepare(sql).bind(...args).all()).results || []; } catch { return []; }
  };
  const [rows, live, newUsers, topTitles, totals, versions, since] = await Promise.all([
    all(`SELECT day, platform, user_id, device_id, seconds, opens, last_at, hours FROM activity_days a WHERE day >= ? AND ${AD_LAB}`, dayList[0]),
    all(
      `SELECT a.user_id, u.email, a.platform, a.device_id, a.app_version, a.last_at, a.seconds, d.name AS device
         FROM activity_days a JOIN users u ON u.id = a.user_id LEFT JOIN devices d ON d.id = a.device_id
        WHERE a.day >= ? AND a.last_at > ? ORDER BY a.last_at DESC LIMIT 200`,
      dayList[Math.max(0, dayList.length - 2)], now - AC_LIVE_WINDOW_MS
    ),
    all("SELECT created FROM users WHERE created > ? AND status != 'deleted'", now - days * DAY),
    /*
     * MOST WATCHED, KEPT 5 MINUTES (2026-10-11; 15 until 2026-11-06). Measured on Cloudflare (D1 analytics, 2026-10-10): this one
     * GROUP BY scans the whole watch_progress table \u2014 182 calls read 1.35M rows, the largest single cost of the
     * accounts database (2.9M of its 5M free reads that day), because the panel refreshes every 60 s while it is
     * open. A "most watched this month" list does not change by the minute, so it is computed at most once per
     * 15 minutes per period and every other refresh reads it from the edge cache (0 rows).
     */
    // 2026-10-13: the panel's only list of this is the card "Most watched \u2014 7 days", and it asks stats(30) \u2014
    // it showed 30 days under a 7-day title. The list is now always 7 days (same 15-minute cache), whatever
    // period the charts use; no app update needed.
    (async () => {
      const key = `https://mh-admin.cache/top?days=7`;
      const hit = await adEdgeGet(key);
      if (Array.isArray(hit)) return hit;
      const rows = await all(
        `SELECT type, tmdb_id, mb_id, title, poster, COUNT(DISTINCT user_id) AS viewers, MAX(updated) AS last
           FROM watch_progress WHERE updated > ? AND title IS NOT NULL AND title != ''
          GROUP BY type, tmdb_id ORDER BY viewers DESC, last DESC LIMIT 12`,
        now - 7 * DAY
      );
      await adEdgePut(key, rows, 300);
      return rows;
    })(),
    all(
      `SELECT (SELECT COUNT(*) FROM users WHERE status != 'deleted') AS users,
              (SELECT COUNT(*) FROM users WHERE status = 'banned') AS banned,
              (SELECT COUNT(*) FROM devices WHERE revoked = 0) AS devices,
              (SELECT COUNT(*) FROM devices WHERE revoked = 0 AND platform = 'tv') AS tvDevices,
              (SELECT COUNT(*) FROM sessions WHERE revoked = 0 AND expires > ?) AS sessions`,
      now
    ),
    all(
      "SELECT platform, app_version, COUNT(*) AS n FROM devices WHERE revoked = 0 AND last_seen > ? GROUP BY platform, app_version ORDER BY n DESC",
      now - 30 * DAY
    ),
    // the first day usage was recorded at all: a week or month that starts before it is not a full week or
    // month (2026-10-10: today, this week and this month all said 67 because recording began that day)
    all(`SELECT MIN(day) AS d FROM activity_days a WHERE ${AD_LAB}`),  // the first day a real phone was recorded
  ]);

  const byDay = new Map(dayList.map((d) => [d, { day: d, users: new Set(), seconds: 0, opens: 0, android: new Set(), tv: new Set(), web: new Set() }]));
  const users7 = new Set(), users30 = new Set(), usersToday = new Set();
  const hours = new Array(24).fill(0);
  const platforms = {};
  const perUser = new Map(); // \u0998\u09a3\u09cd\u099f\u09be\u09b0 \u09b9\u09bf\u09b8\u09be\u09ac\u09c7 \u098f\u0995 \u0987\u0989\u099c\u09be\u09b0-\u09a6\u09bf\u09a8 \u098f\u0995\u09ac\u09be\u09b0
  const userTotals = new Map(); // userId \u2192 {seconds, days:Set, devices:Set, lastAt}
  for (const r of rows) {
    const ut = userTotals.get(r.user_id) || { seconds: 0, days: new Set(), devices: new Set(), lastAt: 0 };
    ut.seconds += r.seconds || 0; ut.days.add(r.day); ut.devices.add(r.device_id || ""); ut.lastAt = Math.max(ut.lastAt, r.last_at || 0);
    userTotals.set(r.user_id, ut);
    const d = byDay.get(r.day);
    if (!d) continue;
    d.users.add(r.user_id); d.seconds += r.seconds || 0; d.opens += r.opens || 0;
    (d[r.platform] || d.android).add(r.user_id);
    users30.add(r.user_id);
    if (r.day >= since7) users7.add(r.user_id);
    if (r.day === today) usersToday.add(r.user_id);
    const p = (platforms[r.platform] ||= { users: new Set(), seconds: 0 });
    p.users.add(r.user_id); p.seconds += r.seconds || 0;
    const k = r.user_id + "|" + r.day;
    const seen = perUser.get(k) || new Array(24).fill(false);
    const h = String(r.hours || "");
    for (let i = 0; i < 24 && i < h.length; i++) if (h[i] === "1" && !seen[i]) { seen[i] = true; hours[i]++; }
    perUser.set(k, seen);
  }
  const series = [...byDay.values()].map((d) => ({
    day: d.day, users: d.users.size, seconds: d.seconds, opens: d.opens,
    android: d.android.size, tv: d.tv.size, web: d.web.size,
  }));
  const newByDay = new Map(dayList.map((d) => [d, 0]));
  for (const u of newUsers) { const d = acLocal(Number(u.created), tz).day; if (newByDay.has(d)) newByDay.set(d, newByDay.get(d) + 1); }
  const liveSeen = new Set();
  const liveUsers = [];
  for (const r of live) {
    const k = r.user_id + "|" + (r.device_id || "");
    if (liveSeen.has(k)) continue; // \u098f\u0995\u0987 \u09a1\u09bf\u09ad\u09be\u0987\u09b8\u09c7\u09b0 \u0997\u09a4\u0995\u09be\u09b2+\u0986\u099c \u09a6\u09c1\u099f\u09cb \u09b8\u09be\u09b0\u09bf \u2192 \u098f\u0995\u09ac\u09be\u09b0
    liveSeen.add(k);
    liveUsers.push({
      id: r.user_id, userId: r.user_id, email: r.email, deviceId: r.device_id || "", device: r.device || "",
      platform: r.platform, appVersion: Number(r.app_version) || 0, lastAt: r.last_at, secondsToday: r.seconds,
    });
  }
  const liveUserCount = new Set(liveUsers.map((u) => u.userId)).size;
  // 2026-11-06: the panel's phone/TV tiles used to count the 60 rows the list below is
  // sliced to, while the headline counted every live user - the two could never agree
  // (owner's panel: 107 people, 50 phones + 10 TVs). The split is now counted here, over
  // the whole live set, distinct users per platform (a person on a phone and a TV at
  // once counts once in each, and once in liveCount).
  const livePhones = new Set(liveUsers.filter((u) => u.platform === "android").map((u) => u.userId)).size;
  const liveTvs = new Set(liveUsers.filter((u) => u.platform === "tv").map((u) => u.userId)).size;
  let emails = new Map();
  const topIds = [...userTotals.entries()].sort((a, b) => b[1].seconds - a[1].seconds).slice(0, 8).map(([id]) => id);
  if (topIds.length) {
    const e = await all(`SELECT id, email FROM users WHERE id IN (${topIds.map(() => "?").join(",")})`, ...topIds);
    emails = new Map(e.map((x) => [x.id, x.email]));
  }
  const topUsers = topIds.map((id) => {
    const ut = userTotals.get(id);
    return { userId: id, email: emails.get(id) || "", seconds: ut.seconds, days: ut.days.size, lastAt: ut.lastAt };
  });
  let multiDeviceUsers = 0;
  for (const ut of userTotals.values()) if (ut.devices.size > 1) multiDeviceUsers++;
  const t = totals[0] || {};
  const body = {
    ok: true,
    days,
    tzMin: tz,
    beatSec: acBeatSec(cfg),
    time: new Date(now).toISOString(),
    totals: { users: Number(t.users) || 0, banned: Number(t.banned) || 0, devices: Number(t.devices) || 0, tvDevices: Number(t.tvDevices) || 0, sessions: Number(t.sessions) || 0 },
    liveWindowMs: AC_LIVE_WINDOW_MS,
    liveCount: liveUserCount,
    livePhones,
    liveTvs,
    live: liveUsers.slice(0, 60),
    dau: usersToday.size, wau: users7.size, mau: users30.size,
    dataSince: (since[0] && since[0].d) || null,
    active: { today: usersToday.size, week: users7.size, month: users30.size },
    today: series[series.length - 1],
    series,
    daily: series,
    hours,
    platforms: Object.fromEntries(Object.entries(platforms).map(([k, v]) => [k, { users: v.users.size, seconds: v.seconds }])),
    versions: versions.map((v) => ({ platform: v.platform, version: Number(v.app_version) || 0, appVersion: v.app_version, n: v.n })),
    multiDeviceUsers,
    topUsers,
    newUsers: dayList.map((d) => ({ day: d, n: newByDay.get(d) })),
    topTitlesDays: 7,
    topTitles: topTitles.map((x) => ({ type: x.type, id: x.tmdb_id, mbId: x.mb_id, title: x.title, poster: x.poster, viewers: x.viewers, last: x.last })),
  };
  adStatsCache = { key: String(days), at: now, body };
  await adEdgePut(`https://mh-admin.cache/stats?days=${days}`, body, 20);
  return adJson(body);
}

/* edge cache helpers \u2014 Workers-\u098f\u09b0 Cache API; \u099f\u09c7\u09b8\u09cd\u099f/\u0985\u09a8\u09cd\u09af \u09b0\u09be\u09a8\u099f\u09be\u0987\u09ae\u09c7 (caches \u09a8\u09c7\u0987) \u09a8\u09bf\u0983\u09b6\u09ac\u09cd\u09a6\u09c7 \u09ac\u09be\u09a6 */
async function adEdgeGet(key) {
  try {
    if (typeof caches === "undefined" || !caches.default) return null;
    const r = await caches.default.match(new Request(key));
    return r ? await r.json() : null;
  } catch { return null; }
}
async function adEdgePut(key, body, ttlSec) {
  try {
    if (typeof caches === "undefined" || !caches.default) return;
    await caches.default.put(new Request(key), new Response(JSON.stringify(body), {
      headers: { "content-type": "application/json", "cache-control": `public, max-age=${ttlSec}` },
    }));
  } catch { /* \u0995\u09cd\u09af\u09be\u09b6 \u09a8\u09be \u09b9\u09b2\u09c7\u0993 \u0989\u09a4\u09cd\u09a4\u09b0 \u0997\u09c7\u099b\u09c7 */ }
}

/**
 * GET /v1/admin/active?days=1|7|30&q=&limit=200 \u2014 \u0995\u09c7 \u0995\u09c7 \u099b\u09bf\u09b2: \u0987\u09ae\u09c7\u0987\u09b2, \u09ae\u09cb\u099f \u09b8\u09ae\u09af\u09bc, \u0995\u09a4\u09ac\u09be\u09b0 \u0996\u09c1\u09b2\u09c7\u099b\u09c7,
 * \u0995\u09bf\u09b8\u09c7 (\u09ab\u09cb\u09a8/TV/\u0993\u09af\u09bc\u09c7\u09ac), \u09b6\u09c7\u09b7 \u0995\u0996\u09a8, \u0995\u099f\u09be \u09a1\u09bf\u09ad\u09be\u0987\u09b8, \u098f\u0996\u09a8 \u09b2\u09be\u0987\u09ad \u0995\u09bf \u09a8\u09be\u0964 `days=1` = \u0986\u099c (\u09b8\u09cd\u09a5\u09be\u09a8\u09c0\u09af\u09bc \u09a6\u09bf\u09a8)\u0964
 * \u098f\u0995\u099f\u09be GROUP BY query + \u09a1\u09bf\u09ad\u09be\u0987\u09b8 \u0997\u09cb\u09a8\u09be; \u0995\u09cb\u09a8\u09cb \u09b2\u09c7\u0996\u09be \u09a8\u09af\u09bc\u0964
 */
async function adActive(env, url) {
  const days = Math.min(90, Math.max(1, Number(url.searchParams.get("days")) || 1));
  // 2026-10-13: the app asks without a limit; at 200 the week list stopped at 200 of 296 people.
  const limit = Math.min(5000, Math.max(1, Number(url.searchParams.get("limit")) || 2000));
  const q = (url.searchParams.get("q") || "").trim().toLowerCase();
  const now = adNow();
  await acEnsure(env);
  const tz = acTzMin(await mhConfig(env));
  const since = acDays(now, tz, days)[0];
  let rows = [];
  try {
    rows = (
      await env.STORE.prepare(
        `SELECT a.user_id AS id, u.email, u.status, u.created,
                SUM(a.seconds) AS seconds, SUM(a.opens) AS opens, MAX(a.last_at) AS lastAt,
                COUNT(DISTINCT a.day) AS days,
                GROUP_CONCAT(DISTINCT a.platform) AS platforms,
                COUNT(DISTINCT a.device_id) AS devices
           FROM activity_days a JOIN users u ON u.id = a.user_id
          WHERE a.day >= ? AND ${AD_LAB} ${q ? "AND u.email LIKE ?" : ""}
          GROUP BY a.user_id ORDER BY seconds DESC LIMIT ?`
      )
        .bind(...(q ? [since, `%${q}%`, limit] : [since, limit]))
        .all()
    ).results || [];
  } catch { rows = []; }
  const users = rows.map((r) => ({
    id: r.id, userId: r.id, email: r.email, status: r.status, created: r.created,
    seconds: Number(r.seconds) || 0, opens: Number(r.opens) || 0, lastAt: Number(r.lastAt) || 0,
    days: Number(r.days) || 0, platforms: String(r.platforms || "").split(",").filter(Boolean),
    devices: Number(r.devices) || 0, live: Number(r.lastAt) > now - AC_LIVE_WINDOW_MS,
  }));
  return adJson({ ok: true, days, since, count: users.length, users, liveSince: now - AC_LIVE_WINDOW_MS });
}

/**
 * POST /v1/admin/users/create { email, password }
 * \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09a8\u09bf\u099c\u09c7 \u09b9\u09be\u09a4\u09c7 \u098f\u0995\u099f\u09be \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09ac\u09be\u09a8\u09be\u09a8 \u2014 \u0987\u09ae\u09c7\u0987\u09b2 \u09aa\u09cd\u09b0\u09ae\u09be\u09a3\u09bf\u09a4 \u09a7\u09b0\u09c7 \u09a8\u09bf\u09af\u09bc\u09c7, \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1
 * \u09ac\u09b8\u09bf\u09af\u09bc\u09c7, **\u098f\u0995\u099f\u09be\u0993 \u09ae\u09c7\u0987\u09b2 \u09a8\u09be \u09aa\u09be\u09a0\u09bf\u09af\u09bc\u09c7**\u0964 \u0987\u0989\u099c\u09be\u09b0 \u09b6\u09c1\u09a7\u09c1 \u0987\u09ae\u09c7\u0987\u09b2 + \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09a6\u09bf\u09af\u09bc\u09c7\u0987 \u09a2\u09c1\u0995\u09ac\u09c7\u0964
 */
async function adUserCreate(request, env, sess, ip) {
  const b = await adBody(request);
  const email = mhNormEmail(b.email);
  const pw = String(b.password || "");
  if (!email.includes("@") || email.length < 6) return adJson({ ok: false, error: "bad_email" }, 400);
  const bad = mhPwFails(pw);
  if (bad.length) return adJson({ ok: false, error: "weak_password", rules: bad }, 400);

  const now = adNow();
  const existing = await env.STORE.prepare("SELECT id FROM users WHERE email = ?").bind(email).first();
  const hash = await mhPwHash(pw);
  if (existing) {
    await env.STORE.prepare(
      "UPDATE users SET password_hash = ?, email_verified = 1, status = 'active', last_seen = ? WHERE id = ?"
    ).bind(hash, now, existing.id).run();
  } else {
    await env.STORE.prepare(
      "INSERT INTO users (id,email,email_verified,auth_provider,password_hash,created,last_seen) VALUES (?,?,1,'email',?,?,?)"
    ).bind(adUuid(), email, hash, now, now).run();
  }
  await mhGuardClear(env, "login:" + email);
  const row = await env.STORE.prepare("SELECT id,email FROM users WHERE email = ?").bind(email).first();
  await adAudit(env, sess, existing ? "user_set_password" : "user_create", email, "no mail sent", ip);
  return adJson({ ok: true, user: row, existed: !!existing });
}

async function adUserAction(request, env, sess, id, ip) {
  const b = await adBody(request);
  const action = String(b.action || "");
  const now = adNow();
  const user = await env.STORE.prepare("SELECT * FROM users WHERE id = ?").bind(id).first();
  if (!user) return adJson({ ok: false, error: "not_found" }, 404);

  // \u09a8\u09bf\u099c\u09c7\u09b0 \u09ac\u09be \u0985\u09a8\u09cd\u09af \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8\u09c7\u09b0 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7 \u09ac\u09cd\u09af\u09be\u09a8/\u09a1\u09bf\u09b2\u09bf\u099f \u099a\u09b2\u09ac\u09c7 \u09a8\u09be
  const targetIsAdmin = adIsAdmin(env, user.email);
  if (targetIsAdmin && ["ban", "delete"].includes(action))
    return adJson({ ok: false, error: "admin_protected" }, 403);

  switch (action) {
    case "ban":
    case "unban": {
      const status = action === "ban" ? "banned" : "active";
      await env.STORE.prepare("UPDATE users SET status = ? WHERE id = ?").bind(status, id).run();
      if (action === "ban")
        await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE user_id = ?").bind(id).run();
      break;
    }
    case "logout":
      await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE user_id = ?").bind(id).run();
      break;
    case "reset_devices":
      await env.STORE.prepare("UPDATE devices SET revoked = 1 WHERE user_id = ?").bind(id).run();
      await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE user_id = ?").bind(id).run();
      break;
    case "delete":
      await env.STORE.prepare("UPDATE users SET status = 'deleted' WHERE id = ?").bind(id).run();
      await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE user_id = ?").bind(id).run();
      await env.STORE.prepare("UPDATE devices SET revoked = 1 WHERE user_id = ?").bind(id).run();
      break;
    /**
     * \u09ae\u09c7\u0987\u09b2 \u09a8\u09be \u0996\u09b0\u099a \u0995\u09b0\u09c7 \u0995\u09be\u0989\u0995\u09c7 \u09a2\u09cb\u0995\u09be\u09a8\u09cb\u09b0 \u09aa\u09a5\u0997\u09c1\u09b2\u09cb (v8, \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u099a\u09be\u0993\u09af\u09bc\u09be)\u0964
     * -------------------------------------------------------------------------
     * Brevo-\u09b0 \u09ab\u09cd\u09b0\u09bf \u0995\u09cb\u099f\u09be \u09b6\u09c7\u09b7 \u09b9\u09b2\u09c7 \u09ac\u09be \u0995\u09be\u09b0\u09cb \u09ae\u09c7\u0987\u09b2 \u09a8\u09be \u098f\u09b2\u09c7 \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u098f\u0996\u09be\u09a8 \u09a5\u09c7\u0995\u09c7\u0987 \u0995\u09be\u099c
     * \u09b8\u09be\u09b0\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7\u09a8 \u2014 \u098f\u0995\u099f\u09be\u0993 \u0987\u09ae\u09c7\u0987\u09b2 \u09af\u09be\u09af\u09bc \u09a8\u09be:
     *   set_password   \u2192 \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09a8\u09bf\u099c\u09c7\u0987 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09bf\u09af\u09bc\u09c7 \u09a6\u09c7\u09a8, \u0987\u0989\u099c\u09be\u09b0 \u09b8\u09c7\u099f\u09be \u09a6\u09bf\u09af\u09bc\u09c7\u0987 \u09a2\u09cb\u0995\u09c7
     *   clear_password \u2192 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ae\u09c1\u099b\u09c7 \u09a6\u09c7\u0993\u09af\u09bc\u09be (\u0987\u0989\u099c\u09be\u09b0 \u0986\u09ac\u09be\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u09ae\u09a4\u09cb \u09ac\u09b8\u09be\u09ac\u09c7)
     *   verify_email   \u2192 \u0987\u09ae\u09c7\u0987\u09b2 \u09aa\u09cd\u09b0\u09ae\u09be\u09a3\u09bf\u09a4 \u09a7\u09b0\u09c7 \u09a8\u09c7\u0993\u09af\u09bc\u09be (\u0985\u09b0\u09cd\u09a7\u09c7\u0995 \u09b8\u09be\u0987\u09a8-\u0986\u09aa \u0989\u09a6\u09cd\u09a7\u09be\u09b0)
     *   otp_exempt     \u2192 \u098f\u0987 \u0987\u0989\u099c\u09be\u09b0 \u09af\u09c7\u0995\u09cb\u09a8\u09cb \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7 \u0995\u09cb\u09a1 \u099b\u09be\u09a1\u09bc\u09be\u0987 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a4\u09c7 \u09aa\u09be\u09b0\u09ac\u09c7
     *   revoke_device  \u2192 \u098f\u0995\u099f\u09be\u0987 \u09a1\u09bf\u09ad\u09be\u0987\u09b8 \u09b8\u09b0\u09be\u09a8\u09cb (device_limit-\u098f \u0986\u099f\u0995\u09c7 \u0997\u09c7\u09b2\u09c7)
     */
    case "set_password": {
      const pw = String(b.password || "");
      const bad = mhPwFails(pw);
      if (bad.length) return adJson({ ok: false, error: "weak_password", rules: bad }, 400);
      await env.STORE.prepare(
        "UPDATE users SET password_hash = ?, email_verified = 1, status = CASE WHEN status = 'deleted' THEN 'active' ELSE status END WHERE id = ?"
      )
        .bind(await mhPwHash(pw), id)
        .run();
      await mhGuardClear(env, "login:" + user.email);
      break;
    }
    case "clear_password":
      await env.STORE.prepare("UPDATE users SET password_hash = NULL WHERE id = ?").bind(id).run();
      break;
    case "verify_email":
      await env.STORE.prepare("UPDATE users SET email_verified = 1 WHERE id = ?").bind(id).run();
      break;
    case "otp_exempt": {
      const on = b.on === false || b.on === 0 || b.on === "0" ? 0 : 1;
      await env.STORE.prepare("UPDATE users SET otp_exempt = ? WHERE id = ?").bind(on, id).run();
      break;
    }
    case "revoke_device": {
      const dev = String(b.deviceId || "");
      if (!dev) return adJson({ ok: false, error: "bad_input" }, 400);
      await env.STORE.prepare("UPDATE devices SET revoked = 1 WHERE id = ? AND user_id = ?")
        .bind(dev, id)
        .run();
      await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE device_id = ? AND user_id = ?")
        .bind(dev, id)
        .run();
      break;
    }
    case "plan": {
      const plan = String(b.plan || "free");
      const known = await env.STORE.prepare("SELECT code FROM plans WHERE code = ?").bind(plan).first();
      if (!known) return adJson({ ok: false, error: "unknown_plan" }, 400);
      await env.STORE.prepare("UPDATE subscriptions SET status = 'cancelled', updated = ? WHERE user_id = ? AND status = 'active'")
        .bind(now, id)
        .run();
      if (plan !== "free") {
        const days = Number(b.days) || 30;
        await env.STORE.prepare(
          "INSERT INTO subscriptions (id,user_id,plan,status,source,started,expires,auto_renew,created,updated) VALUES (?,?,?,'active','manual',?,?,0,?,?)"
        )
          .bind(adUuid(), id, plan, now, now + days * DAY, now, now)
          .run();
      }
      break;
    }
    default:
      return adJson({ ok: false, error: "unknown_action" }, 400);
  }
  /* \u0985\u09a1\u09bf\u099f\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u0995\u0996\u09a8\u09cb \u09b2\u09c7\u0996\u09be \u09b9\u09ac\u09c7 \u09a8\u09be \u2014 \u09b6\u09c1\u09a7\u09c1 \u0995\u09c0 \u0995\u09b0\u09be \u09b9\u09b2\u09cb \u09b8\u09c7\u099f\u09be\u0987 */
  const safe = { ...b };
  if (safe.password) safe.password = "***";
  await adAudit(env, sess, "user_" + action, user.email, JSON.stringify(safe).slice(0, 200), ip);
  return adJson({ ok: true });
}

/* -------------------------------------------------------------- downloads */
async function adDownloads(env, url) {
  const limit = Math.min(Number(url.searchParams.get("limit")) || 30, 100);
  const rows = await env.STORE.prepare(
    `SELECT d.id, d.type, d.tmdb_id, d.season, d.episode, d.quality, d.status, d.created, d.title, d.poster, d.size_bytes, u.email
     FROM downloads d LEFT JOIN users u ON u.id = d.user_id
     ORDER BY d.created DESC LIMIT ?`
  )
    .bind(limit)
    .all();
  return adJson({ ok: true, downloads: rows.results || [] });
}

async function adDownloadRevoke(env, sess, id, ip) {
  const row = await env.STORE.prepare("SELECT * FROM downloads WHERE id = ?").bind(id).first();
  if (!row) return adJson({ ok: false, error: "not_found" }, 404);
  await env.STORE.prepare("UPDATE downloads SET status = 'deleted' WHERE id = ?").bind(id).run();
  await adAudit(env, sess, "download_revoke", id, `tmdb ${row.tmdb_id}`, ip);
  return adJson({ ok: true });
}

/* ----------------------------------------------------------------- config */
async function adSetConfig(request, env, sess, ip) {
  const b = await adBody(request);
  const changed = [];
  for (const [k, v] of Object.entries(b)) {
    if (k in MH_CONFIG_DEFAULTS && (await mhConfigSet(env, k, v))) changed.push(`${k}=${v}`);
  }
  if (!changed.length) return adJson({ ok: false, error: "nothing_changed" }, 400);
  await adAudit(env, sess, "config", null, changed.join(", "), ip);
  return adJson({ ok: true, config: await mhConfig(env, true), changed });
}

/* ------------------------------------------------------------------ audit */
async function adAuditList(env, url) {
  const limit = Math.min(Number(url.searchParams.get("limit")) || 50, 200);
  const rows = await env.STORE.prepare(
    "SELECT at,email,action,target,detail,ip FROM admin_audit ORDER BY at DESC LIMIT ?"
  )
    .bind(limit)
    .all();
  return adJson({ ok: true, audit: rows.results || [] });
}

/** \u09b6\u09c7\u09b7 \u09e8\u09ea \u0998\u09a3\u09cd\u099f\u09be\u09b0 \u09b2\u0997\u0987\u09a8-\u099a\u09c7\u09b7\u09cd\u099f\u09be: abuse \u09a8\u099c\u09b0\u09c7 \u09b0\u09be\u0996\u09be\u09b0 \u099c\u09a8\u09cd\u09af */
async function adSecurity(env) {
  const now = adNow();
  const [recent, blocked] = await Promise.all([
    env.STORE.prepare(
      "SELECT email, ip, created, used, attempts, purpose FROM auth_codes WHERE created > ? ORDER BY created DESC LIMIT 50"
    )
      .bind(now - DAY)
      .all(),
    env.STORE.prepare(
      "SELECT ip, COUNT(DISTINCT email) AS emails, COUNT(*) AS codes FROM auth_codes WHERE created > ? AND ip IS NOT NULL GROUP BY ip HAVING emails >= 3 ORDER BY emails DESC LIMIT 10"
    )
      .bind(now - DAY)
      .all(),
  ]);
  // \u0993\u09af\u09bc\u09c7\u09ac\u09b8\u09be\u0987\u099f (moviehouse-web worker) \u09a5\u09c7\u0995\u09c7 \u09b8\u09be\u0987\u09a8-\u0987\u09a8 \u09b9\u09b2\u09c7 ip = Cloudflare-\u098f\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u09a0\u09bf\u0995\u09be\u09a8\u09be
  // (2a06:98c0::/29, 2606:4700::/32, 172.64\u201371, 104.16\u201331, \u2026) \u2014 \u09b8\u09c7\u099f\u09be \u0995\u09cb\u09a8\u09cb \u09ae\u09be\u09a8\u09c1\u09b7 \u09a8\u09af\u09bc, \u09a4\u09be\u0987
  // "\u09b8\u09a8\u09cd\u09a6\u09c7\u09b9\u099c\u09a8\u0995" \u09a4\u09be\u09b2\u09bf\u0995\u09be\u09af\u09bc \u09a8\u09af\u09bc; \u09b8\u09be\u09b0\u09bf\u09a4\u09c7 via:"web" \u09ac\u09b2\u09be \u09a5\u09be\u0995\u09c7\u0964 (\u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09ef: \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2 \u098f\u0995\u09c7 \u09b2\u09be\u09b2 \u09a6\u09c7\u0996\u09be\u09a4)
  const viaWeb = (ip) => adIsCloudflareIp(ip);
  const recentRows = (recent.results || []).map((r) => (viaWeb(r.ip) ? { ...r, via: "web" } : r));
  const suspicious = (blocked.results || []).filter((r) => !viaWeb(r.ip));
  return adJson({ ok: true, recent: recentRows, suspicious });
}

export function adIsCloudflareIp(ip) {
  const s = String(ip || "").toLowerCase();
  if (!s) return false;
  if (/^(2a06:98c[0-7]|2606:4700|2803:f800|2405:b500|2405:8100|2c0f:f248):/.test(s)) return true;
  const m = s.match(/^(\d+)\.(\d+)\./);
  if (!m) return false;
  const a = Number(m[1]), b = Number(m[2]);
  if (a === 104 && b >= 16 && b <= 31) return true;   // 104.16.0.0/13, 104.24.0.0/14
  if (a === 172 && b >= 64 && b <= 71) return true;   // 172.64.0.0/13
  if (a === 162 && b >= 158 && b <= 159) return true; // 162.158.0.0/15
  if (a === 141 && b === 101) return true;            // 141.101.64.0/18
  if (a === 108 && b === 162) return true;            // 108.162.192.0/18
  if (a === 173 && b === 245) return true;            // 173.245.48.0/20
  if (a === 103 && (b === 21 || b === 22 || b === 31)) return true; // 103.21.244/22, 103.22.200/22, 103.31.4/22
  if (a === 188 && b === 114) return true;            // 188.114.96.0/20
  if (a === 190 && b === 93) return true;             // 190.93.240.0/20
  if (a === 197 && b === 234) return true;            // 197.234.240.0/22
  if (a === 198 && b === 41) return true;             // 198.41.128.0/17
  if (a === 131 && b === 0) return true;              // 131.0.72.0/22
  return false;
}


/**
 * POST /v1/admin/login/session \u2014 \u09ac\u09a8\u09cd\u09a7 \u0995\u09b0\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09c7 (\u09e8\u09e6\u09e8\u09ec-\u09e6\u09ef-\u09e6\u09ef)\u0964
 * =============================================================================
 * \u0986\u0997\u09c7 \u098f\u099f\u09be \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09b8\u09c7\u09b6\u09a8 \u099f\u09cb\u0995\u09c7\u09a8 \u09a6\u09c7\u0996\u09c7\u0987 \u09aa\u09c1\u09b0\u09cb \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2 \u0996\u09c1\u09b2\u09c7 \u09a6\u09bf\u09a4\u0964 \u09b8\u09c1\u09ac\u09bf\u09a7\u09be \u099b\u09bf\u09b2,
 * \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u09ab\u09be\u0981\u0995\u099f\u09be \u09ae\u09be\u09b0\u09be\u09a4\u09cd\u09ae\u0995: \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09ab\u09cb\u09a8 \u09ac\u09be \u09a4\u09be\u09b0 \u098f\u0995\u099f\u09be \u09b8\u09c7\u09b6\u09a8 \u099f\u09cb\u0995\u09c7\u09a8 \u09af\u09a6\u09bf \u098f\u0995\u09ac\u09be\u09b0 \u0995\u09be\u09b0\u09cb
 * \u09b9\u09be\u09a4\u09c7 \u09aa\u09a1\u09bc\u09c7, \u09a4\u09be\u09b9\u09b2\u09c7 \u09a4\u09be\u09b0 \u09b9\u09be\u09a4\u09c7 \u099a\u09b2\u09c7 \u09af\u09be\u09af\u09bc \u0987\u0989\u099c\u09be\u09b0 \u09ac\u09cd\u09af\u09be\u09a8, \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a8\u09cb, \u09aa\u09cd\u09b2\u09cd\u09af\u09be\u09a8 \u09ac\u09a6\u09b2,
 * \u098f\u09ae\u09a8\u0995\u09bf \u09b0\u09be\u09a8\u099f\u09be\u0987\u09ae \u0995\u09a8\u09ab\u09bf\u0997 \u2014 \u0995\u09cb\u09a8\u09cb \u09a6\u09cd\u09ac\u09bf\u09a4\u09c0\u09af\u09bc \u09aa\u09cd\u09b0\u09ae\u09be\u09a3 \u099b\u09be\u09a1\u09bc\u09be\u0987\u0964 \u09ac\u09a1\u09bc \u09aa\u09cd\u09b2\u09be\u099f\u09ab\u09b0\u09cd\u09ae\u09c7 \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u0995\u09be\u099c\u09c7
 * \u09a2\u09cb\u0995\u09be\u09b0 \u09b8\u09ae\u09af\u09bc \u0986\u09ac\u09be\u09b0 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u099a\u09be\u0993\u09af\u09bc\u09be \u09b9\u09af\u09bc (step-up) \u09a0\u09bf\u0995 \u098f\u0987 \u0995\u09be\u09b0\u09a3\u09c7\u0987\u0964
 *
 * \u098f\u0996\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 \u09a6\u09b0\u099c\u09be \u09a6\u09c1\u099f\u09cb\u0987 \u09a6\u09cd\u09ac\u09bf\u09a4\u09c0\u09af\u09bc \u09aa\u09cd\u09b0\u09ae\u09be\u09a3 \u099a\u09be\u09af\u09bc:
 *   \u2022 `/v1/admin/login/password` \u2014 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 (\u0995\u09cb\u09a8\u09cb \u09ae\u09c7\u0987\u09b2 \u09a8\u09af\u09bc)
 *   \u2022 `/v1/admin/login/request` + `/verify` \u2014 \u09b6\u09c1\u09a7\u09c1 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09b9\u09be\u09b0\u09be\u09b2\u09c7, \u09b6\u09c7\u09b7 \u09ad\u09b0\u09b8\u09be
 * \u099a\u09c7\u09b7\u09cd\u099f\u09be\u099f\u09be audit-\u098f \u09b2\u09c7\u0996\u09be \u09a5\u09be\u0995\u09c7, \u09af\u09be\u09a4\u09c7 \u0995\u09c7\u0989 \u09aa\u09c1\u09b0\u09a8\u09cb \u09aa\u09a5 \u09a7\u09b0\u09c7 \u09a6\u09c7\u0996\u09b2\u09c7 \u09b8\u09c7\u099f\u09be \u099a\u09cb\u0996\u09c7 \u09aa\u09a1\u09bc\u09c7\u0964
 */
async function adLoginFromSession(request, env) {
  const ip = request.headers.get("cf-connecting-ip") || null;
  const s = await mhUserSession(env, request);
  let email = null;
  if (s) {
    const user = await env.STORE.prepare("SELECT email FROM users WHERE id = ?").bind(s.user_id).first();
    email = user ? mhNormEmail(user.email) : null;
  }
  await adAudit(env, email ? { email } : null, "admin_login_session_blocked", email, "step-up required", ip);
  return adJson({ ok: false, error: "password_required" }, 401);
}


/**
 * POST /v1/admin/login/password \u2014 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1, **\u09b6\u09c2\u09a8\u09cd\u09af \u09ae\u09c7\u0987\u09b2**\u0964
 * =============================================================================
 * \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09a8\u09bf\u09af\u09bc\u09ae: \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7 \u09a2\u09c1\u0995\u09a4\u09c7 \u098f\u0995\u099f\u09be\u0993 \u09ae\u09c7\u0987\u09b2 \u0996\u09b0\u099a \u09b9\u09ac\u09c7 \u09a8\u09be, \u0986\u09b0 ADMIN_EMAILS-\u098f\u09b0 \u09ac\u09be\u0987\u09b0\u09c7
 * \u0995\u09c7\u0989 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 \u09a8\u09be\u09ae\u0993 \u09a6\u09c7\u0996\u09ac\u09c7 \u09a8\u09be\u0964
 *
 * \u0995\u09c7 \u0986\u09ae\u09bf \u2014 \u09b8\u09c7\u099f\u09be \u09aa\u09cd\u09b0\u09ae\u09be\u09a3 \u09b9\u09af\u09bc \u09a6\u09c1\u099f\u09cb\u09b0 \u09af\u09c7\u0995\u09cb\u09a8\u09cb \u098f\u0995\u099f\u09be\u09af\u09bc:
 *   \u2022 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09b8\u09c7\u09b6\u09a8 \u099f\u09cb\u0995\u09c7\u09a8 (Authorization: Bearer <app token>) \u2014 \u09b8\u09be\u09a7\u09be\u09b0\u09a3 \u09aa\u09a5, \u0985\u09a5\u09ac\u09be
 *   \u2022 body-\u09a4\u09c7 `email` (\u09a4\u0996\u09a8 \u09b6\u09c1\u09a7\u09c1 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1\u0987 \u098f\u0995\u09ae\u09be\u09a4\u09cd\u09b0 \u09aa\u09be\u09b9\u09be\u09b0\u09be)
 * \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u0995\u09cb\u09a1\u09c7 \u09a8\u09c7\u0987, D1-\u09a4\u09c7\u0993 \u09a8\u09c7\u0987 \u2014 Worker secret `ADMIN_PASSWORD_HASH`-\u098f
 * PBKDF2 \u09b9\u09cd\u09af\u09be\u09b6 \u09b9\u09bf\u09b8\u09c7\u09ac\u09c7 \u0986\u099b\u09c7 (`pbkdf2$sha256$\u2026`)\u0964 \u09a4\u09be\u0987 \u09b0\u09bf\u09aa\u09cb \u09ac\u09be \u09ac\u09cd\u09af\u09be\u0995\u0986\u09aa \u09ab\u09be\u0981\u09b8 \u09b9\u09b2\u09c7\u0993
 * \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09c7\u09b0\u09cb\u09af\u09bc \u09a8\u09be\u0964 \u09eb \u09ac\u09be\u09b0 \u09ad\u09c1\u09b2 = \u09e7\u09eb \u09ae\u09bf\u09a8\u09bf\u099f \u09ac\u09a8\u09cd\u09a7\u0964
 */
async function adLoginPassword(request, env) {
  const b = await adBody(request);
  const pw = String(b.password || "");
  const ip = request.headers.get("cf-connecting-ip") || null;
  const now = adNow();

  let email = mhNormEmail(b.email || "");
  const s = await mhUserSession(env, request);
  if (s) {
    const u = await env.STORE.prepare("SELECT email, status FROM users WHERE id = ?").bind(s.user_id).first();
    if (u && u.status === "active") email = mhNormEmail(u.email);
  }
  if (!email.includes("@") || !pw) return adJson({ ok: false, error: "bad_input" }, 400);
  // \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09a8\u09be \u09b9\u09b2\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09a0\u09bf\u0995-\u09ac\u09c7\u09a0\u09bf\u0995 \u0995\u09bf\u099b\u09c1\u0987 \u09ac\u09b2\u09be \u09b9\u09af\u09bc \u09a8\u09be \u2014 \u0995\u09be\u09b0\u09be \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09ab\u09be\u0981\u09b8 \u09b9\u09af\u09bc \u09a8\u09be
  if (!adIsAdmin(env, email)) {
    await adAudit(env, null, "admin_login_denied", email, "not in ADMIN_EMAILS", ip);
    return adJson({ ok: false, error: "bad_password" }, 401);
  }

  await mhEnsurePwGuard(env);
  const key = "adminpw:" + email;
  const g = await mhGuard(env, key, 6, 15 * 60 * 1000, 15 * 60 * 1000);
  if (!g.ok) return adJson({ ok: false, error: "too_many_attempts", retryInMs: g.retryInMs }, 429);

  const stored = await mhSecret(env, "ADMIN_PASSWORD_HASH");
  if (!stored) return adJson({ ok: false, error: "not_configured" }, 503);
  if (!(await mhPwOk(pw, stored))) {
    await adAudit(env, { email }, "admin_login_failed", email, "wrong panel password", ip);
    return adJson({ ok: false, error: "bad_password", left: Math.max(0, g.left ?? 0) }, 401);
  }

  await mhGuardClear(env, key);
  const token = adToken();
  await env.STORE.prepare(
    "INSERT INTO admin_sessions (token_hash,email,ip,created,last_seen,expires,revoked) VALUES (?,?,?,?,?,?,0)"
  ).bind(await mhSha256(token + (env.AUTH_SALT || "")), email, ip, now, now, now + AD_SESSION_TTL_MS).run();
  await adAudit(env, { email }, "admin_login_password", email, "no email sent", ip);
  return adJson({ ok: true, token, email, expiresAt: now + AD_SESSION_TTL_MS });
}

/* --------------------------------------------------------------- dispatch */
/* ------------------------------------------------- shared panel cache (2026-10-13)
 * Why: on 2026-10-13 the panel's auto-refresh (every 60 s, several tabs) read ~4.8M D1 rows, 93% of the
 * account's free 5M/day, and once the limit was hit sign-in and sign-up stopped for every user.
 * Now every heavy panel GET (overview, stats, active, security, abuse) is computed at most once per
 * 5 minutes for ALL admins, isolates and colos together (row in D1 `admin_cache`, plus isolate memory),
 * and every row it reads is counted per UTC day (D1's own `meta.rows_read`). Past 750k rows the numbers
 * refresh every 20 minutes; past 1.5M the panel only shows its last numbers until 06:00 BD, so the
 * panel can never again take the reads that sign-in needs.
 */
const ADC_TTL_MS = 5 * 60_000;
const ADC_SLOW_TTL_MS = 20 * 60_000;
/* 2026-10-31 (Viktor): snrgngbd is on Workers Paid (D1: 25 billion reads/month included ≈ 800M/day), so the
 * free-plan guard (750k / 1.5M) only froze the panel — on 30 Oct it hit 1.6M and Live/Active went 503. */
const ADC_SLOW_AT = 10_000_000;
const ADC_BUDGET = 20_000_000;
const adcMem = new Map(); // key -> { at, body }
const adcReady = new WeakSet();

async function adcEnsure(env) {
  if (adcReady.has(env.STORE)) return;
  await env.STORE.prepare("CREATE TABLE IF NOT EXISTS admin_cache (k TEXT PRIMARY KEY, v TEXT NOT NULL, at INTEGER NOT NULL)").run();
  adcReady.add(env.STORE);
}

/** env whose STORE counts rows read (D1 meta.rows_read) \u2014 used only while a cached panel answer is computed. */
function adcCounting(env) {
  let used = 0;
  const add = (r) => { used += Number(r?.meta?.rows_read) || 0; return r; };
  const wrap = (st) => ({
    _u: st,
    bind: (...a) => wrap(st.bind(...a)),
    all: async () => add(await st.all()),
    run: async () => add(await st.run()),
    first: async (col) => {
      const r = add(await st.all());
      const row = (r && r.results && r.results[0]) || null;
      if (!row) return null;
      return col === undefined ? row : row[col];
    },
    raw: (...a) => st.raw(...a),
  });
  const store = {
    prepare: (sql) => wrap(env.STORE.prepare(sql)),
    batch: async (stmts) => { const rs = await env.STORE.batch(stmts.map((x) => x._u || x)); for (const r of rs || []) add(r); return rs; },
  };
  return { env: new Proxy(env, { get: (t, k) => (k === "STORE" ? store : t[k]) }), used: () => used };
}

const adcDay = (now) => new Date(now).toISOString().slice(0, 10); // D1's day is UTC

async function adCached(env, key, compute) {
  const now = adNow();
  const mem = adcMem.get(key);
  if (mem && now - mem.at < ADC_TTL_MS) return adJson({ ...mem.body, cached: true, cacheAgeSec: Math.round((now - mem.at) / 1000) });
  let row = null, used = 0;
  try {
    await adcEnsure(env);
    const rs = (await env.STORE.prepare("SELECT k, v, at FROM admin_cache WHERE k IN (?, ?)").bind(key, "budget:" + adcDay(now)).all()).results || [];
    for (const r of rs) { if (r.k === key) row = r; else used = Number(r.v) || 0; }
  } catch { /* cache table unreadable: compute as before */ }
  const ttl = used >= ADC_SLOW_AT ? ADC_SLOW_TTL_MS : ADC_TTL_MS;
  let old = null;
  if (row) { try { old = JSON.parse(row.v); } catch { old = null; } }
  if (old && (now - Number(row.at) < ttl || used >= ADC_BUDGET)) {
    adcMem.set(key, { at: used >= ADC_BUDGET ? now - ADC_TTL_MS + 60_000 : Number(row.at), body: old });
    return adJson({ ...old, cached: true, cacheAgeSec: Math.round((now - Number(row.at)) / 1000), ...(used >= ADC_BUDGET ? { paused: true } : {}) });
  }
  if (used >= ADC_BUDGET) return adJson({ ok: false, error: "admin_paused", message: "Panel numbers are paused until 06:00 BD to keep sign-in working." }, 503);
  const c = adcCounting(env);
  const res = await compute(c.env);
  if (res.status !== 200) return res;
  const body = await res.json();
  const spent = c.used();
  try {
    await env.STORE.batch([
      env.STORE.prepare("INSERT INTO admin_cache (k, v, at) VALUES (?, ?, ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v, at = excluded.at").bind(key, JSON.stringify(body), now),
      env.STORE.prepare("INSERT INTO admin_cache (k, v, at) VALUES (?, ?, ?) ON CONFLICT(k) DO UPDATE SET v = CAST(CAST(v AS INTEGER) + CAST(excluded.v AS INTEGER) AS TEXT), at = excluded.at").bind("budget:" + adcDay(now), String(spent), now),
      env.STORE.prepare("DELETE FROM admin_cache WHERE k LIKE 'budget:%' AND at < ?").bind(now - 3 * DAY),
    ]);
  } catch { /* not cached this time; the answer still goes out */ }
  adcMem.set(key, { at: now, body });
  return adJson(body);
}

async function adcInvalidate(env) {
  adcMem.clear();
  try { await env.STORE.prepare("DELETE FROM admin_cache WHERE k NOT LIKE 'budget:%'").run(); } catch { /* table may not exist yet */ }
}

export async function adminRoute(request, env, ctx, p) {
  if (env.USE_ADMIN !== "1") return adJson({ error: "not_found" }, 404);
  if (!env.STORE) return adJson({ ok: false, error: "store_unavailable" }, 503);

  if (request.method === "OPTIONS")
    return new Response(null, {
      status: 204,
      headers: {
        "access-control-allow-origin": "*",
        "access-control-allow-headers": "authorization,content-type",
        "access-control-allow-methods": "GET,POST,OPTIONS",
      },
    });

  const url = new URL(request.url);
  const ip = request.headers.get("cf-connecting-ip") || null;
  const POST = request.method === "POST";
  const GET = request.method === "GET";

  // \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09a8\u09bf\u09af\u09bc\u09ae: \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2 \u0995\u09cb\u09a8\u09cb \u0993\u09af\u09bc\u09c7\u09ac\u09b8\u09be\u0987\u099f \u09a8\u09af\u09bc, \u09b6\u09c1\u09a7\u09c1 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09ad\u09c7\u09a4\u09b0\u09c7\u0964
  // \u09a4\u09be\u0987 /admin \u09ac\u09cd\u09b0\u09be\u0989\u099c\u09be\u09b0\u09c7 \u0996\u09c1\u09b2\u09b2\u09c7 \u0995\u09bf\u099b\u09c1\u0987 \u09a8\u09c7\u0987 \u2014 \u09b6\u09c1\u09a7\u09c1 \u09a8\u09bf\u099a\u09c7\u09b0 JSON API-\u0997\u09c1\u09b2\u09cb \u0986\u099b\u09c7,
  // \u0986\u09b0 \u09b8\u09c7\u0997\u09c1\u09b2\u09cb \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u099f\u09cb\u0995\u09c7\u09a8 \u099b\u09be\u09a1\u09bc\u09be \u0996\u09cb\u09b2\u09c7 \u09a8\u09be\u0964

  // /admin \u09ac\u09be \u0985\u09a8\u09cd\u09af \u0995\u09bf\u099b\u09c1 \u2014 \u09ac\u09cd\u09b0\u09be\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u099c\u09a8\u09cd\u09af \u098f\u0996\u09be\u09a8\u09c7 \u0995\u09bf\u099b\u09c1\u0987 \u09a8\u09c7\u0987
  if (!p.startsWith("/v1/admin")) return new Response("Not found", { status: 404 });

  await adEnsure(env);

  if (p === "/v1/admin/login/request" && POST) return adLoginRequest(request, env);
  if (p === "/v1/admin/login/verify" && POST) return adLoginVerify(request, env);
  if (p === "/v1/admin/login/session" && POST) return adLoginFromSession(request, env);
  if (p === "/v1/admin/login/password" && POST) return adLoginPassword(request, env);

  const sess = await adSession(env, request);
  if (!sess) return adJson({ ok: false, error: "unauthorized" }, 401);
  await env.STORE.prepare("UPDATE admin_sessions SET last_seen = ? WHERE token_hash = ?")
    .bind(adNow(), sess.token_hash)
    .run();

  if (p === "/v1/admin/me" && GET) return adJson({ ok: true, email: sess.email, expiresAt: sess.expires });
  if (p === "/v1/admin/logout" && POST) {
    await env.STORE.prepare("UPDATE admin_sessions SET revoked = 1 WHERE token_hash = ?").bind(sess.token_hash).run();
    return adJson({ ok: true });
  }
  // an admin action changes what the panel shows: drop the cached numbers first (2026-10-13)
  if (POST) await adcInvalidate(env);
  if (p === "/v1/admin/overview" && GET) return adCached(env, "overview", (e) => adOverview(e));
  if (p === "/v1/admin/stats" && GET) {
    const days = Math.min(90, Math.max(7, Number(url.searchParams.get("days")) || 30)); // same clamp as adStats
    return adCached(env, "stats:" + days, (e) => adStats(e, url));
  }
  if (p === "/v1/admin/active" && GET) {
    if ((url.searchParams.get("q") || "").trim()) return adActive(env, url); // a search: small, not cached
    const days = Math.min(90, Math.max(1, Number(url.searchParams.get("days")) || 1));
    const limit = Math.min(5000, Math.max(1, Number(url.searchParams.get("limit")) || 2000));
    return adCached(env, `active:${days}:${limit}`, (e) => adActive(e, url));
  }
  if (p === "/v1/admin/users" && GET) return adUsers(request, env, url);
  if (p === "/v1/admin/downloads" && GET) return adDownloads(env, url);
  if (p === "/v1/admin/audit" && GET) return adAuditList(env, url);
  if (p === "/v1/admin/security" && GET) return adCached(env, "security", (e) => adSecurity(e));
  // Signups & Abuse (abuse.js, 2026-10-13): are the new users real, who calls the API without an account,
  // Brevo mails left today, and the IP block list the gateway reads.
  if (p === "/v1/admin/abuse" && GET) return adCached(env, "abuse", async (e) => adJson(await abOverview(e)));
  if (p === "/v1/admin/abuse/block" && POST) {
    const b = await adBody(request);
    const r = await abBlock(env, b);
    if (r.ok) await adAudit(env, sess, r.blocked ? "ip_block" : "ip_unblock", r.ip, null, ip);
    return adJson(r, r.ok ? 200 : r.status || 400);
  }
  if (p === "/v1/admin/mail" && GET) return adMailStatus(env);
  if (p === "/v1/admin/mail" && POST) return adMailSet(request, env, sess, ip);
  if (p === "/v1/admin/mail/account" && POST) return adMailAccount(request, env, sess, ip);
  if (p === "/v1/admin/config" && GET) return adJson({ ok: true, config: await mhConfig(env, true) });
  if (p === "/v1/admin/config" && POST) return adSetConfig(request, env, sess, ip);

  if (p === "/v1/admin/users/create" && POST) return adUserCreate(request, env, sess, ip);

  let m = p.match(/^\/v1\/admin\/users\/([A-Za-z0-9-]{6,64})$/);
  if (m && GET) return adUserDetail(env, m[1]);
  m = p.match(/^\/v1\/admin\/users\/([A-Za-z0-9-]{6,64})\/action$/);
  if (m && POST) return adUserAction(request, env, sess, m[1], ip);
  m = p.match(/^\/v1\/admin\/downloads\/([A-Za-z0-9-]{6,64})\/revoke$/);
  if (m && POST) return adDownloadRevoke(env, sess, m[1], ip);

  return adJson({ error: "not_found" }, 404);
}

/* ------------------------------------------------------ mail accounts (Brevo) */
async function adMailStatus(env) {
  mhBrevoReset();
  const keys = await mhBrevoKeys(env);
  const cfg = await mhConfig(env, true);
  const off = new Set(String(cfg.mail_off || "").split(",").map((x) => Number(x.trim())).filter(Boolean));
  const accounts = await Promise.all(keys.map(async (k) => ({
    slot: k.slot, from: k.from, key: "…" + String(k.key).slice(-4),
    creditsLeft: await mhBrevoLeft(k, Date.now()), off: off.has(k.slot),
  })));
  /* 2026-10-30: প্যানেলে স্পষ্ট ব্যানার — কোন স্লট খালি, কতগুলো বাকি, আর এখনই মেইল বন্ধ কি না।
   * আগে প্যানেল শুধু সংখ্যা দেখাত; সব স্লট খালি হয়ে গেলে কেউ টের পেত না (আজ সারাদিন তাই হয়েছে)। */
  /* 2026-10-31: every panel look also feeds the learned refill times (Brevo refills accounts at different hours). */
  const nowMs = Date.now();
  await ahBrevoTrack(env, keys, accounts.map((a) => a.creditsLeft), nowMs, true);
  let resets = [];
  try { resets = (await env.STORE.prepare("SELECT slot, reset_tod, reset_at FROM brevo_state").all()).results || []; } catch {}
  for (const a of accounts) {
    const r = resets.find((x) => x.slot === a.slot);
    a.refillUtc = r && Number.isFinite(r.reset_tod) ? new Date(r.reset_tod).toISOString().slice(11, 16) : null;
  }
  const nextRefillInMs = await ahBrevoNextResetMs(env, keys, nowMs);
  const active = accounts.filter((a) => !a.off);
  const usable = active.filter((a) => a.creditsLeft === null || a.creditsLeft > MH_BREVO_RESERVE);
  const totalLeft = active.reduce((n, a) => n + (a.creditsLeft || 0), 0);
  const alert = !usable.length
    ? { level: "down", message: "No Brevo account can send right now — sign-in codes are NOT going out. Add credits or a new account." }
    : usable.length === 1
      ? { level: "warn", message: `Only account ${usable[0].slot} can still send (${usable[0].creditsLeft ?? "?"} left). Add another account before it runs out.` }
      : totalLeft <= MH_BREVO_RESERVE * 2
        ? { level: "warn", message: `Only ${totalLeft} sends left across all accounts.` }
        : { level: "ok", message: "" };
  return adJson({ ok: true, mode: Number(cfg.mail_slot) || 0, off: [...off], accounts,
    totalLeft, reserve: MH_BREVO_RESERVE, usableSlots: usable.map((a) => a.slot), nextRefillInMs, alert });
}
/* 2026-10-31 (Viktor): add, replace or remove a Brevo account (slots 2–10) from the panel. The key is checked
 * against Brevo before it is saved; the sender is checked against the account's verified senders (a warning
 * only — a domain-authenticated sender may not be listed, and a refused sender just falls to the next slot). */
async function adMailAccount(request, env, sess, ip) {
  const b = await adBody(request);
  const slot = Number(b.slot);
  if (!(Number.isInteger(slot) && slot >= 2 && slot <= 10)) return adJson({ ok: false, error: "bad_slot", message: "Slot must be 2–10." }, 400);
  const sfx = "_" + slot;
  if (env["BREVO_API_KEY" + sfx]) return adJson({ ok: false, error: "slot_bound_in_cloudflare", message: `Slot ${slot} is set in Cloudflare; change it there or use another slot.` }, 409);
  if (b.remove) {
    await mhSecretSet(env, "BREVO_API_KEY" + sfx, null);
    await mhSecretSet(env, "MAIL_FROM" + sfx, null);
    mhBrevoReset();
    await adAudit(env, sess, "mail_account_remove", null, "slot " + slot, ip);
    return adMailStatus(env);
  }
  const key = String(b.key || "").trim();
  const from = String(b.from || "").trim().toLowerCase();
  if (key.length < 20) return adJson({ ok: false, error: "bad_key", message: "Paste the full Brevo API key (xkeysib-…)." }, 400);
  if (!/^[^@\s]+@[^@\s]+\.[^@\s]+$/.test(from)) return adJson({ ok: false, error: "bad_from", message: "Sender must be an e-mail address." }, 400);
  let acc;
  try {
    acc = await fetch("https://api.brevo.com/v3/account", { headers: { "api-key": key, accept: "application/json" }, signal: AbortSignal.timeout(6000) });
  } catch { return adJson({ ok: false, error: "brevo_unreachable" }, 502); }
  if (!acc.ok) return adJson({ ok: false, error: "key_refused", message: `Brevo refused this key (${acc.status}).` }, 400);
  let warning = null;
  try {
    const s = await fetch("https://api.brevo.com/v3/senders", { headers: { "api-key": key, accept: "application/json" }, signal: AbortSignal.timeout(6000) });
    if (s.ok) {
      const j = await s.json();
      const hit = (j.senders || []).find((x) => String(x.email || "").toLowerCase() === from);
      if (!hit) warning = `${from} is not in this account's sender list — make sure its domain is authenticated in Brevo.`;
      else if (hit.active === false) warning = `${from} is not verified yet in Brevo.`;
    }
  } catch { /* sender list unreadable: save anyway */ }
  await mhSecretSet(env, "BREVO_API_KEY" + sfx, key);
  await mhSecretSet(env, "MAIL_FROM" + sfx, from);
  mhBrevoReset();
  await adAudit(env, sess, "mail_account_set", null, `slot ${slot} from ${from}`, ip);
  const res = await adMailStatus(env);
  if (!warning) return res;
  const body = await res.json();
  return adJson({ ...body, warning });
}
async function adMailSet(request, env, sess, ip) {
  const b = await adBody(request);
  const changed = [];
  if (b.mode !== undefined) {
    const m = String(b.mode);
    if (!/^(?:[0-9]|10)$/.test(m)) return adJson({ ok: false, error: "bad_mode" }, 400);
    await mhConfigSet(env, "mail_slot", m); changed.push("mail_slot=" + m);
  }
  if (b.off !== undefined) {
    const list = (Array.isArray(b.off) ? b.off : String(b.off).split(",")).map((x) => Number(x)).filter((x) => x >= 1 && x <= 10);
    await mhConfigSet(env, "mail_off", [...new Set(list)].join(",")); changed.push("mail_off=" + list.join(","));
  }
  if (!changed.length) return adJson({ ok: false, error: "nothing_changed" }, 400);
  await adAudit(env, sess, "mail_config", null, changed.join(", "), ip);
  return adMailStatus(env);
}

export default { adminRoute, adAdminList };