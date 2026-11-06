/**
 * MovieHouse \u2014 /v1/auth/* (Phase 4: accounts, Turnstile, branded email OTP)
 * =============================================================================
 * \u26d4 OWNER RULES HONOURED
 *   - \u09b8\u09ae\u09cd\u09aa\u09c2\u09b0\u09cd\u09a3 self-contained module. worker.js-\u098f\u09b0 \u098f\u0995\u099f\u09be \u09b2\u09be\u0987\u09a8\u0993 \u09ac\u09a6\u09b2\u09be\u09a4\u09c7 \u09b9\u09af\u09bc \u09a8\u09be\u0964
 *   - OFF-by-default: env.USE_AUTH === "1" \u09a8\u09be \u09b9\u09b2\u09c7 \u09b8\u09ac \u09b0\u09c1\u099f 404 \u09a6\u09c7\u09af\u09bc, \u09a0\u09bf\u0995 \u0986\u0997\u09c7\u09b0 \u09ae\u09a4\u09cb\u0964
 *   - \u0995\u09cb\u09a8\u09cb \u09ac\u09bf\u09a6\u09cd\u09af\u09ae\u09be\u09a8 \u09b0\u09c1\u099f, resolver \u09ac\u09be \u09b8\u09cb\u09b0\u09cd\u09b8 \u099b\u09cb\u0981\u09af\u09bc\u09be \u09b9\u09af\u09bc \u09a8\u09be\u0964
 *
 * WIRING (worker.js-\u098f \u09a0\u09bf\u0995 \u09e8 \u09b2\u09be\u0987\u09a8, route dispatcher-\u098f `/v1/admin` \u099a\u09c7\u0995\u09c7\u09b0 \u09a0\u09bf\u0995 \u0986\u0997\u09c7):
 *
 *     import { authRoute } from "./auth.js";                    // \u09ab\u09be\u0987\u09b2\u09c7\u09b0 \u0989\u09aa\u09b0\u09c7
 *     ...
 *     if (p.startsWith("/v1/auth")) return authRoute(request, env, ctx, p);
 *
 *   (single-file worker \u09b9\u09b2\u09c7 import \u09ac\u09be\u09a6 \u09a6\u09bf\u09af\u09bc\u09c7 \u098f\u0987 \u09ab\u09be\u0987\u09b2\u09c7\u09b0 \u09ac\u09a1\u09bf worker.js-\u098f\u09b0 \u09a8\u09bf\u099a\u09c7
 *    \u09aa\u09c7\u09b8\u09cd\u099f \u0995\u09b0\u09b2\u09c7\u0987 \u099a\u09b2\u09ac\u09c7 \u2014 \u0995\u09cb\u09a8\u09cb \u09a8\u09be\u09ae worker.js-\u098f\u09b0 \u09ac\u09bf\u09a6\u09cd\u09af\u09ae\u09be\u09a8 \u09a8\u09be\u09ae\u09c7\u09b0 \u09b8\u09be\u09a5\u09c7 \u09b8\u0982\u0998\u09b0\u09cd\u09b7 \u0995\u09b0\u09c7 \u09a8\u09be,
 *    \u09b8\u09ac helper-\u098f `mhAuth`/`ah` \u09aa\u09cd\u09b0\u09bf\u09ab\u09bf\u0995\u09cd\u09b8 \u0986\u099b\u09c7\u0964)
 *
 * \u09aa\u09cd\u09b0\u09af\u09bc\u09cb\u099c\u09a8\u09c0\u09af\u09bc binding/secret (wrangler secret put ...):
 *   USE_AUTH          "1" \u09a6\u09bf\u09b2\u09c7 \u099a\u09be\u09b2\u09c1, \u09a8\u09be \u09a6\u09bf\u09b2\u09c7 \u09aa\u09c1\u09b0\u09cb \u09ab\u09bf\u099a\u09be\u09b0 \u0985\u09a6\u09c3\u09b6\u09cd\u09af
 *   AUTH_SALT         random 32+ chars \u2014 OTP \u0993 session token hash-\u098f\u09b0 salt
 *   BREVO_API_KEY     Brevo v3 API key (transactional email)
 *   MAIL_FROM         \u09af\u09c7\u09ae\u09a8  no-reply@sourovstore.dev
 *   MAIL_FROM_NAME    \u09af\u09c7\u09ae\u09a8  MovieHouse
 *   TURNSTILE_SECRET  (\u0990\u099a\u09cd\u099b\u09bf\u0995) \u09a6\u09bf\u09b2\u09c7 request-code-\u098f Turnstile \u09af\u09be\u099a\u09be\u0987 \u09ac\u09be\u09a7\u09cd\u09af\u09a4\u09be\u09ae\u09c2\u09b2\u0995
 *   STORE             \u09ac\u09bf\u09a6\u09cd\u09af\u09ae\u09be\u09a8 D1 binding (moviehouse-store) \u2014 migration 0001 \u09b2\u09be\u0997\u09ac\u09c7
 *
 * \u09b8\u09ac \u09b0\u09c1\u099f JSON, \u09b8\u09ac \u09b8\u09ae\u09af\u09bc { ok: true|false, ... }
 *   POST /v1/auth/start          { email } \u2192 next: create | password | set
 *   POST /v1/auth/password/signup { email, password }  \u2192 \u0987\u09ae\u09c7\u0987\u09b2\u09c7 \u0995\u09cb\u09a1
 *   POST /v1/auth/password/login  { email, password, device }
 *   POST /v1/auth/password/set    { password, current? } \u09b8\u09c7\u09b6\u09a8 \u09a6\u09bf\u09af\u09bc\u09c7 | { email, password, device } \u09aa\u09c1\u09b0\u09a8\u09cb \u0987\u0989\u099c\u09be\u09b0
 *   POST /v1/auth/password/set/code { email }   \u2192 "set" purpose-\u098f\u09b0 \u0995\u09cb\u09a1 (\u0985\u099a\u09c7\u09a8\u09be \u09ab\u09cb\u09a8)
 *   POST /v1/auth/password/forgot { email }
 *   POST /v1/auth/password/reset  { email, code, password, device }
 *   POST /v1/auth/request-code   { email, turnstileToken? }
 *   POST /v1/auth/verify         { email, code, device:{id,name,platform,appVersion} }
 *   GET  /v1/auth/me             Authorization: Bearer <token>
 *   POST /v1/auth/logout         Authorization: Bearer <token>
 *   GET  /v1/auth/devices        Authorization: Bearer <token>
 *   POST /v1/auth/devices/revoke { deviceId }
 *   POST /v1/auth/devices/release { email, password, deviceId }  \u2014 \u09b8\u09be\u0987\u09a8-\u0987\u09a8\u09c7\u09b0 \u09aa\u09b0\u09cd\u09a6\u09be \u09a5\u09c7\u0995\u09c7
 *   POST /v1/auth/code/check     { email, code, purpose? }       \u2014 \u0995\u09cb\u09a1 \u0996\u09b0\u099a \u09a8\u09be \u0995\u09b0\u09c7 \u09af\u09be\u099a\u09be\u0987
 */

import { MH_BRAND } from "./brand-assets.js";
import { mhSecret } from "./secrets.js";
import { mhConfig, mhCfgOn, mhCfgNum } from "./config.js";
import { mhMinVersion, mhAppVersion, mhIsTv } from "./app.js";
import { acTouchOpen, AC_FIRST_BEAT_VERSION } from "./activity.js";

const AH_CODE_TTL_MS    = 10 * 60 * 1000;        // OTP \u09e7\u09e6 \u09ae\u09bf\u09a8\u09bf\u099f
const AH_SESSION_TTL_MS  = 90 * 24 * 60 * 60 * 1000; // \u09b8\u09c7\u09b6\u09a8 \u09ef\u09e6 \u09a6\u09bf\u09a8
const AH_MAX_ATTEMPTS   = 5;                     // \u098f\u0995 \u0995\u09cb\u09a1\u09c7 \u09eb \u09ac\u09be\u09b0 \u09ad\u09c1\u09b2 = \u09ac\u09be\u09a4\u09bf\u09b2
const AH_RESEND_MS      = 60 * 1000;
/* 2026-10-31 (Viktor): progressive resend wait. On 29–30 Oct 1,303 of 1,645 resends came within 10 minutes
 * while the first code was still valid and unused — each one burned a Brevo send (5 free accounts = 1,500/day).
 * 1st resend after 60 s (as before), 2nd after 3 min, then 10 min. `n` = codes for this email in the last hour. */
const ahResendWait = (n) => (n >= 3 ? 10 * 60 * 1000 : n === 2 ? 3 * 60 * 1000 : AH_RESEND_MS);             // \u098f\u0995\u0987 \u0987\u09ae\u09c7\u0987\u09b2\u09c7 \u09ec\u09e6s-\u098f \u098f\u0995\u09ac\u09be\u09b0
const AH_HOURLY_LIMIT   = 5;                     // \u098f\u0995 \u0987\u09ae\u09c7\u0987\u09b2\u09c7 \u0998\u09a3\u09cd\u099f\u09be\u09af\u09bc \u09eb \u0995\u09cb\u09a1
const AH_IP_HOURLY      = 15;                    // \u098f\u0995 IP \u09a5\u09c7\u0995\u09c7 \u0998\u09a3\u09cd\u099f\u09be\u09af\u09bc \u09e7\u09eb \u0995\u09cb\u09a1
const AH_IP_DAILY_EMAILS = 8;                    // \u098f\u0995 IP \u09a5\u09c7\u0995\u09c7 \u09a6\u09bf\u09a8\u09c7 \u09ee\u099f\u09be \u0986\u09b2\u09be\u09a6\u09be \u0987\u09ae\u09c7\u0987\u09b2

/* \u09ac\u09be\u09a4\u09bf\u09b2/\u099f\u09c7\u09ae\u09cd\u09aa \u09ae\u09c7\u0987\u09b2 \u09a1\u09cb\u09ae\u09c7\u0987\u09a8 \u2014 abuse \u09a0\u09c7\u0995\u09be\u09a4\u09c7 (\u09aa\u09cd\u09b0\u09af\u09bc\u09cb\u099c\u09a8\u09c7 \u09ac\u09be\u09a1\u09bc\u09be\u09a8\u09cb \u09af\u09be\u09af\u09bc) */
const AH_BLOCKED_DOMAINS = new Set([
  "mailinator.com","10minutemail.com","guerrillamail.com","guerrillamail.info","sharklasers.com",
  "yopmail.com","temp-mail.org","tempmail.com","tempmailo.com","throwawaymail.com","getnada.com",
  "trashmail.com","dispostable.com","fakeinbox.com","maildrop.cc","mailnesia.com","mohmal.com",
  "emailondeck.com","spamgourmet.com","mytemp.email","moakt.com","tmpmail.org","luxusmail.org",
  "inboxkitten.com","burnermail.io","anonaddy.me","33mail.com","harakirimail.com","emltmp.com",
  "vomoto.com","mailcatch.com","tempr.email","discard.email","spam4.me","grr.la","mailsac.com",
]);


/**
 * \u09ab\u09cb\u09a8\u09c7 \u09ac\u09b8\u09be\u09a8\u09cb \u0985\u09cd\u09af\u09be\u09aa \u0995\u09cb\u09a8 \u09b6\u09ac\u09cd\u09a6\u0997\u09c1\u09b2\u09cb \u099a\u09c7\u09a8\u09c7 \u2014 \u09b8\u09c7\u099f\u09be\u0987 \u098f\u0996\u09be\u09a8\u09c7 \u09b8\u09a4\u09cd\u09af\u0964
 * =============================================================================
 * v1..v6 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 `AuthScreen` \u09b6\u09c1\u09a7\u09c1 \u09a8\u09bf\u099a\u09c7\u09b0 \u09a1\u09be\u09a8 \u09a6\u09bf\u0995\u09c7\u09b0 \u09b6\u09ac\u09cd\u09a6\u0997\u09c1\u09b2\u09cb \u099a\u09c7\u09a8\u09c7; \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0 \u098f\u09a4\u09a6\u09bf\u09a8
 * \u09ac\u09be\u0981 \u09a6\u09bf\u0995\u09c7\u09b0 \u09b6\u09ac\u09cd\u09a6 \u09aa\u09be\u09a0\u09be\u09a4\u0964 \u09ab\u09b2\u09c7 \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0\u09c7\u09b0 \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be \u09ac\u09c8\u09a7 \u09ad\u09c1\u09b2 \u0985\u09cd\u09af\u09be\u09aa\u09c7 \u0997\u09bf\u09af\u09bc\u09c7 \u09a6\u09be\u0981\u09a1\u09bc\u09be\u09a4
 * "Could not reach MovieHouse. Check your connection." \u2014 \u0987\u0989\u099c\u09be\u09b0 \u09ad\u09be\u09ac\u09a4 \u09a8\u09c7\u099f \u09a8\u09c7\u0987,
 * \u0986\u09b8\u09b2\u09c7 \u0995\u09cb\u09a1\u09c7\u09b0 \u09ae\u09c7\u09af\u09bc\u09be\u09a6 \u09b6\u09c7\u09b7\u0964 \u09a4\u09be\u0987 \u098f\u0996\u09a8 \u09a6\u09c1\u099f\u09cb\u0987 \u09af\u09be\u09af\u09bc: `error` = \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09ad\u09be\u09b7\u09be,
 * `errorCode` = \u0986\u09b8\u09b2 \u0995\u09be\u09b0\u09a3 (\u09a8\u09a4\u09c1\u09a8 \u0985\u09cd\u09af\u09be\u09aa \u0993\u099f\u09be\u0987 \u09aa\u09a1\u09bc\u09ac\u09c7)\u0964
 */
const AH_APP_ERROR = {
  bad_email: "invalid_email",
  bad_input: "bad_code",
  disposable_email: "disposable",
  too_soon: "cooldown",
  rate_limited: "too_many",
  rate_limited_ip: "too_many",
  signup_limit_ip: "too_many",
  wrong_code: "bad_code",
  code_expired: "expired",
  /* 2026-10-30: সব Brevo অ্যাকাউন্ট খালি — এটা "মেইল পাঠানো যায়নি" নয়, "এখন পাঠানোই সম্ভব না"।
     অ্যাপ আলাদা করে চিনতে পারে যাতে ইউজারকে "কিছুক্ষণ পর চেষ্টা করুন" বলা যায়। */
  mail_unavailable: "mail_unavailable",
  /* v7-\u098f\u09b0 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09b0\u09c1\u099f\u0997\u09c1\u09b2\u09cb \u09aa\u09c1\u09b0\u09a8\u09cb \u0985\u09cd\u09af\u09be\u09aa \u0995\u0996\u09a8\u09cb \u09a1\u09be\u0995\u09c7 \u09a8\u09be, \u09a4\u09be\u0987 \u098f\u09a6\u09c7\u09b0 \u09b6\u09ac\u09cd\u09a6 \u0985\u09aa\u09b0\u09bf\u09ac\u09b0\u09cd\u09a4\u09bf\u09a4
     \u09a5\u09be\u0995\u09c7 \u2014 \u09a8\u09a4\u09c1\u09a8 \u0985\u09cd\u09af\u09be\u09aa `errorCode` \u09aa\u09a1\u09bc\u09c7 \u0986\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u09ad\u09be\u09b7\u09be\u09af\u09bc \u09ac\u09b2\u09c7\u0964 */
};

const ahFail = (error, status, extra = {}) =>
  ahJson({ ok: false, error: AH_APP_ERROR[error] || error, errorCode: error, ...extra }, status);

/**
 * মেইল পাঠাতে ব্যর্থ হলে কোন উত্তর যাবে (2026-10-30)।
 * =============================================================================
 * আগে সব ব্যর্থতাই `mail_failed` 502 হত — ইউজার বুঝত না যে সমস্যা আমাদের কোটা, তার ইমেইল নয়।
 * এখন সব অ্যাকাউন্ট খালি হলে 503 + retryAfterMs, নাহলে আগের মতো 502।
 */
function ahMailFail(sent) {
  if (sent && sent.why === "mail_unavailable") {
    /* 2026-10-31 (PR #64 + Viktor): the app reads `retryInMs`; only `retryAfterMs` was sent, so no countdown
     * appeared. The wait is the next refill of any Brevo account (learned, see ahBrevoTrack), never hardcoded. */
    const wait = Math.max(60_000, Number(sent.resetInMs) || ahNextUtcMidnightMs());
    return ahFail("mail_unavailable", 503, {
      retryAfterMs: wait,
      retryInMs: wait,
      retryAtMs: Date.now() + wait,
      message: "E-mail delivery is paused for a short while. Please try again later.",
    });
  }
  return ahFail("mail_failed", 502, { detail: sent && sent.why });
}
function ahNextUtcMidnightMs(now = Date.now()) {
  const d = new Date(now);
  return Date.UTC(d.getUTCFullYear(), d.getUTCMonth(), d.getUTCDate() + 1) - now;
}
/* 2026-10-31 (owner): a paused sign-up must never look like the user's fault — say WHEN it lifts. */
function ahSignupsClosed(cfg) {
  const wait = Math.max(60_000, ahNextUtcMidnightMs());
  return ahFail("signups_closed", 403, {
    retryAfterMs: wait, retryInMs: wait, retryAtMs: Date.now() + wait,
    message: (cfg && cfg.notice) || "New sign-ups are paused for a short while. Please try again later.",
  });
}

/* auth_codes.status — 'sent' = Brevo সত্যিই নিয়েছে, 'failed' = পাঠানো যায়নি (2026-10-30)।
 * আগে রো মেইলের *আগে* লেখা হত, তাই মেইল ফেল করলেও প্যানেলের সংখ্যা বাড়ত আর ইউজার কোড পেত না।
 * এখন রো 'failed' হিসেবে লেখা হয়, Brevo 201 ফিরালে 'sent' হয়ে যায় — প্যানেল সত্যি সংখ্যা দেখায়।
 * রো দুটো ক্ষেত্রেই থাকে, তাই রেট-লিমিট/abuse গার্ড আগের মতোই কাজ করে। */
let ahStatusCol = false;
async function ahEnsureStatusCol(env) {
  if (ahStatusCol) return;
  try {
    await env.STORE.prepare("ALTER TABLE auth_codes ADD COLUMN status TEXT NOT NULL DEFAULT 'sent'").run();
  } catch {
    /* কলাম আগেই আছে — এটাই স্বাভাবিক */
  }
  ahStatusCol = true;
}
async function ahMarkCodeSent(env, id) {
  try {
    await env.STORE.prepare("UPDATE auth_codes SET status = 'sent' WHERE id = ?").bind(id).run();
  } catch {
    /* সংখ্যা ঠিক না হলেও কোড কাজ করবে — কখনো throw করি না */
  }
}

/**
 * entitlement \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u099b\u09be\u0981\u099a\u09c7 \u09a2\u09be\u09b2\u09be\u0964
 * D1-\u09b0 `v_entitlement` snake_case \u0986\u09b0 0/1 \u09b8\u0982\u0996\u09cd\u09af\u09be \u09a6\u09c7\u09af\u09bc, \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0
 * `Entitlement` \u0995\u09cd\u09b2\u09be\u09b8 camelCase \u0986\u09b0 \u09b8\u09a4\u09cd\u09af\u09bf\u0995\u09be\u09b0\u09c7\u09b0 boolean \u099a\u09be\u09af\u09bc (`ads: Boolean`)\u0964
 * \u09b8\u0982\u0996\u09cd\u09af\u09be \u09aa\u09c7\u09b2\u09c7 kotlinx-serialization \u09aa\u09c1\u09b0\u09cb \u0989\u09a4\u09cd\u09a4\u09b0\u099f\u09be \u09ab\u09c7\u09b2\u09c7 \u09a6\u09c7\u09af\u09bc \u2014 \u09a4\u0996\u09a8 \u09b8\u09ab\u09b2 \u09b2\u0997\u0987\u09a8\u0993
 * \u0985\u09cd\u09af\u09be\u09aa\u09c7 "\u09a8\u09c7\u099f\u0993\u09af\u09bc\u09be\u09b0\u09cd\u0995 \u09a8\u09c7\u0987" \u09b9\u09af\u09bc\u09c7 \u09a6\u09c7\u0996\u09be \u09a6\u09bf\u09a4\u0964 \u09aa\u09c1\u09b0\u09a8\u09cb \u09a8\u09be\u09ae\u0997\u09c1\u09b2\u09cb\u0993 \u09a5\u09be\u0995\u09c7, \u09b6\u09c1\u09a7\u09c1 \u09a7\u09b0\u09a8\u099f\u09be \u09a0\u09bf\u0995\u0964
 */
function ahEntOut(e) {
  const q = e.download_quality || e.stream_quality || "max";
  return {
    ...e,
    plan: e.plan || "free",
    maxDevices: Number(e.max_devices ?? 3),
    maxQuality: String(q),
    downloadQuality: String(e.download_quality || q),
    streamQuality: String(e.stream_quality || q),
    ads: !!Number(e.ads || 0),
    background: !!Number(e.background || 0),
    pip: !!Number(e.pip || 0),
    downloads: Number(e.max_downloads ?? 0),
    maxDownloads: Number(e.max_downloads ?? 0),
    expiresAt: e.plan_expires ?? null,
  };
}

/* ------------------------------------------------------------------ utils */
const ahJson = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
    },
  });

const ahNow = () => Date.now();
const ahUuid = () => crypto.randomUUID();

async function ahSha256(text) {
  const buf = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(buf)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** timing-safe-ish compare (\u09a6\u09c1\u099f\u09cb\u0987 hex hash, \u09b8\u09ae\u09be\u09a8 \u09a6\u09c8\u09b0\u09cd\u0998\u09cd\u09af) */
function ahEq(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

const ahEmailOk = (e) =>
  typeof e === "string" && e.length <= 254 && /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(e);

/** lowercase + gmail-\u098f\u09b0 dot/+alias \u0996\u09c1\u09b2\u09c7 \u09ab\u09c7\u09b2\u09be \u2192 \u098f\u0995\u0987 \u09ac\u09cd\u09af\u0995\u09cd\u09a4\u09bf \u0985\u09b8\u0982\u0996\u09cd\u09af \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09ac\u09be\u09a8\u09be\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7 \u09a8\u09be */
function ahNormEmail(e) {
  const raw = String(e || "").trim().toLowerCase();
  const at = raw.lastIndexOf("@");
  if (at < 1) return raw;
  let user = raw.slice(0, at);
  const domain = raw.slice(at + 1);
  const plus = user.indexOf("+");
  if (plus > 0) user = user.slice(0, plus);
  if (domain === "gmail.com" || domain === "googlemail.com") {
    user = user.replace(/\./g, "");
    return user + "@gmail.com";
  }
  return user + "@" + domain;
}

const ahIsAdminEmail = (env, email) =>
  String(env.ADMIN_EMAILS || "")
    .split(/[,\s]+/)
    .map((e) => ahNormEmail(e))
    .filter(Boolean)
    .includes(ahNormEmail(email));

const ahDomainBlocked = (email) => AH_BLOCKED_DOMAINS.has(String(email).split("@")[1] || "");

/* A typo of a big provider's domain. 2026-10-12: 45 of 616 accounts never confirmed their e-mail (the week's 12 hard
 * bounces are these), among them gamil.com and gmail.co \u2014 a transposition and a dropped letter of gmail.com. The code
 * on its way to such an address is lost and the half-made account lingers. We refuse it with a suggestion instead of
 * burning a Brevo credit on an address that can never receive it. Only a Damerau-Levenshtein distance of 1 from one of
 * these exact domains counts, so a real address (gmail.com itself, or an unrelated domain) is never touched. */
const AH_PROVIDERS = ["gmail.com","googlemail.com","yahoo.com","hotmail.com","outlook.com","icloud.com","proton.me","protonmail.com","live.com","aol.com"];
function ahDamerau(a, b) {
  const m = a.length, n = b.length, d = Array.from({ length: m + 1 }, () => new Array(n + 1).fill(0));
  for (let i = 0; i <= m; i++) d[i][0] = i;
  for (let j = 0; j <= n; j++) d[0][j] = j;
  for (let i = 1; i <= m; i++) for (let j = 1; j <= n; j++) {
    const c = a[i - 1] === b[j - 1] ? 0 : 1;
    d[i][j] = Math.min(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + c);
    if (i > 1 && j > 1 && a[i - 1] === b[j - 2] && a[i - 2] === b[j - 1]) d[i][j] = Math.min(d[i][j], d[i - 2][j - 2] + 1);
  }
  return d[m][n];
}
/* Real mail domains that sit one letter away from a provider above (mail.com/email.com \u2194 gmail.com, ymail.com \u2194
 * gmail.com, live.ca \u2026): never "corrected". */
const AH_REAL_NEAR = new Set(["mail.com","email.com","ymail.com","gmx.com","me.com","mac.com","aim.com","live.ca","live.in","live.nl","live.de","live.fr","live.it","outlook.de","outlook.fr","outlook.in","yahoo.in","yahoo.de","yahoo.fr","yahoo.ca","hotmail.de","hotmail.fr","hotmail.it","hotmail.es","pm.me","proton.ch"]);
function ahTypoSuggest(email) {
  const dom = String(email).split("@")[1] || "";
  if (!dom || AH_PROVIDERS.includes(dom) || AH_REAL_NEAR.has(dom)) return null;
  for (const p of AH_PROVIDERS) if (ahDamerau(dom, p) === 1) return email.slice(0, email.lastIndexOf("@") + 1) + p;
  return null;
}
/** A typo of a big provider \u2192 refuse with a suggestion, unless a confirmed account already lives on that
 *  exact address (3 did on 2026-10-13: two on gamil.com, one on gmail.co \u2014 they must keep signing in). */
async function ahTypoFail(env, email) {
  const sug = ahTypoSuggest(email);
  if (!sug) return null;
  try {
    const u = await env.STORE.prepare("SELECT email_verified FROM users WHERE email = ?").bind(email).first();
    if (u && u.email_verified) return null;
  } catch { /* unreadable: refuse as a typo \u2014 a new code would go nowhere anyway */ }
  return ahFail("bad_email", 400, { reason: "email_typo", suggestion: sug });
}

/** For the admin Abuse page: what kind of address this is. */
export function mhEmailFlags(email) {
  const domain = String(email || "").toLowerCase().split("@")[1] || "";
  return { domain, disposable: AH_BLOCKED_DOMAINS.has(domain), typo: ahTypoSuggest(String(email || "").toLowerCase()) };
}

/** \u09ec \u0985\u0999\u09cd\u0995\u09c7\u09b0 \u0995\u09cb\u09a1, Math.random \u09a8\u09af\u09bc \u2014 crypto */
function ahMakeCode() {
  const a = new Uint32Array(1);
  crypto.getRandomValues(a);
  return String(a[0] % 1000000).padStart(6, "0");
}

function ahMakeToken() {
  const a = new Uint8Array(32);
  crypto.getRandomValues(a);
  return [...a].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/* ===================== \u09aa\u09cd\u09b0\u09a4\u09bf-\u09b0\u09bf\u0995\u09cb\u09af\u09bc\u09c7\u09b8\u09cd\u099f \u09b8\u09be\u0987\u09a8\u09bf\u0982 (round 1, 2026-10-13) =========
 * \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0 \u09b8\u09be\u0987\u09a8-\u0987\u09a8\u09c7 \u098f\u0995\u099f\u09be \u09b0\u200d\u09cd\u09af\u09be\u09a8\u09cd\u09a1\u09ae 32-\u09ac\u09be\u0987\u099f \u099a\u09be\u09ac\u09bf \u09a6\u09c7\u09af\u09bc (base64)\u0964 \u09ab\u09cb\u09a8 \u098f\u099f\u09be Keystore-\u098f
 * \u09b0\u09be\u0996\u09c7 \u0986\u09b0 \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be \u0995\u09b2\u09c7 X-MH-Sig \u09b9\u09c7\u09a1\u09be\u09b0 \u09ac\u09be\u09a8\u09be\u09af\u09bc:
 *   X-MH-Sig: <ts_ms>|<keyVersion>|<base64 HMAC-SHA256(canonical)>
 *   canonical = METHOD "\n" path+query "\n" ts_ms "\n" sha256hex(body||"") "\n" deviceKey
 * \u098f\u0996\u09be\u09a8\u09c7 \u09b8\u09c7\u0987 \u099a\u09be\u09ac\u09bf \u09b0\u09be\u0996\u09be, \u099c\u09c7\u09a8\u09be\u09b0\u09c7\u099f \u0995\u09b0\u09be \u0986\u09b0 \u09ae\u09bf\u09b2\u09bf\u09af\u09bc\u09c7 \u09a6\u09c7\u0996\u09be \u09b9\u09af\u09bc \u2014 \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0\u0987 \u098f\u0995\u09ae\u09be\u09a4\u09cd\u09b0 \u099c\u09be\u09af\u09bc\u0997\u09be \u09af\u09c7
 * \u099a\u09be\u09ac\u09bf \u099c\u09be\u09a8\u09c7, \u09a4\u09be\u0987 api \u0993\u09af\u09bc\u09be\u09b0\u09cd\u0995\u09be\u09b0\u0995\u09c7 \u0995\u09cb\u09a8\u09cb \u09b8\u09bf\u0995\u09cd\u09b0\u09c7\u099f \u09a7\u09b0\u09a4\u09c7 \u09b9\u09af\u09bc \u09a8\u09be\u0964 */
const AH_SIGN_SKEW_MS = 300000; // \u09eb \u09ae\u09bf\u09a8\u09bf\u099f \u2014 \u0998\u09a1\u09bc\u09bf\u09b0 \u09aa\u09be\u09b0\u09cd\u09a5\u0995\u09cd\u09af + \u09b8\u09cd\u09ac\u09be\u09ad\u09be\u09ac\u09bf\u0995 \u09a6\u09c7\u09b0\u09bf\u09b0 \u099c\u09a8\u09cd\u09af

function ahMakeSignKey() {
  const a = new Uint8Array(32);
  crypto.getRandomValues(a);
  let bin = "";
  for (const b of a) bin += String.fromCharCode(b);
  return btoa(bin); // base64
}

async function ahHmacSha256B64(keyB64, msg) {
  const raw = Uint8Array.from(atob(keyB64), (c) => c.charCodeAt(0));
  const key = await crypto.subtle.importKey(
    "raw", raw, { name: "HMAC", hash: "SHA-256" }, false, ["sign"]
  );
  const mac = await crypto.subtle.sign("HMAC", key, new TextEncoder().encode(msg));
  let bin = "";
  for (const b of new Uint8Array(mac)) bin += String.fromCharCode(b);
  return btoa(bin);
}

/**
 * \u09b8\u09c7\u09b6\u09a8 [s]-\u098f\u09b0 \u099a\u09be\u09ac\u09bf \u09a6\u09bf\u09af\u09bc\u09c7 \u09b8\u09be\u0987\u09a8 \u09ae\u09bf\u09b2\u09bf\u09af\u09bc\u09c7 \u09a6\u09c7\u0996\u09be\u0964 [meta] api \u0993\u09af\u09bc\u09be\u09b0\u09cd\u0995\u09be\u09b0 \u09a5\u09c7\u0995\u09c7 \u0986\u09b8\u09c7:
 *   { method, path, ts, bodyHash, deviceKey, sig }  (sig = "ts|ver|mac")
 * \u09ab\u09c7\u09b0\u09a4: { ok, reason }.  deviceKey \u09a6\u09c7\u0993\u09af\u09bc\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u09b8\u09c7\u09b6\u09a8\u09c7\u09b0 \u09a1\u09bf\u09ad\u09be\u0987\u09b8\u09c7\u09b0 \u09b8\u09be\u09a5\u09c7 \u09ae\u09bf\u09b2\u09a4\u09c7 \u09b9\u09ac\u09c7\u0964
 */
async function ahVerifySig(s, meta) {
  if (!s || !s.sign_key) return { ok: false, reason: "no_key" };
  const sig = String(meta.sig || "");
  const parts = sig.split("|");
  if (parts.length !== 3) return { ok: false, reason: "malformed" };
  const [tsStr, verStr, mac] = parts;
  const ts = Number(tsStr);
  if (!Number.isFinite(ts)) return { ok: false, reason: "bad_ts" };
  if (Math.abs(ahNow() - ts) > AH_SIGN_SKEW_MS) return { ok: false, reason: "stale" };
  if (Number(verStr) !== Number(s.sign_key_version || 1)) return { ok: false, reason: "bad_version" };
  // device binding: \u098f\u0987 \u09b8\u09c7\u09b6\u09a8\u09c7\u09b0 \u099a\u09be\u09ac\u09bf \u09af\u09c7 \u09ab\u09cb\u09a8\u09c7 \u09a6\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09bf\u09b2, \u0995\u09b2 \u09b8\u09c7\u0987 \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7\u0987 \u0986\u09b8\u099b\u09c7 \u0995\u09bf \u09a8\u09be\u0964
  // \u09b8\u09ce \u09b8\u09c0\u09ae\u09be: deviceKey \u0995\u09cd\u09b2\u09be\u09af\u09bc\u09c7\u09a8\u09cd\u099f \u09aa\u09be\u09a0\u09be\u09af\u09bc (ANDROID_ID), \u09a4\u09be\u0987 \u09b0\u09c1\u099f \u0995\u09b0\u09be \u09ab\u09cb\u09a8\u09c7 \u099a\u09be\u09ac\u09bf+key \u09a6\u09c1\u099f\u09cb\u0987
  // \u09ac\u09c7\u09b0 \u0995\u09b0\u09c7 \u09a8\u0995\u09b2 \u0995\u09b0\u09be \u09b8\u09ae\u09cd\u09ad\u09ac; \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u09b6\u09c1\u09a7\u09c1 \u099f\u09cb\u0995\u09c7\u09a8 \u099a\u09c1\u09b0\u09bf \u0995\u09b0\u09c7 \u09aa\u09bf\u09b8\u09bf/\u0985\u09a8\u09cd\u09af \u09ab\u09cb\u09a8\u09c7 \u09ac\u09b8\u09be\u09b2\u09c7 \u099a\u09b2\u09ac\u09c7 \u09a8\u09be\u0964
  const dk = String(meta.deviceKey || "");
  if (meta.expectedDeviceKey && dk && meta.expectedDeviceKey !== dk)
    return { ok: false, reason: "wrong_device" };
  const canonical = [
    String(meta.method || "").toUpperCase(),
    String(meta.path || ""),
    tsStr,
    String(meta.bodyHash || ""),
    dk,
  ].join("\n");
  const want = await ahHmacSha256B64(s.sign_key, canonical);
  if (!ahEq(want, mac)) return { ok: false, reason: "mismatch" };
  return { ok: true };
}

async function ahBody(request) {
  try {
    return await request.json();
  } catch {
    return {};
  }
}

/* -------------------------------------------------------------- turnstile */
async function ahTurnstileOk(env, token, ip) {
  const secret = await mhSecret(env, "TURNSTILE_SECRET");
  if (!secret) return true; // secret \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u099a\u09c7\u0995 \u09ac\u09a8\u09cd\u09a7
  if (!token) return false;
  const form = new FormData();
  form.append("secret", secret);
  form.append("response", token);
  if (ip) form.append("remoteip", ip);
  try {
    const r = await fetch("https://challenges.cloudflare.com/turnstile/v0/siteverify", {
      method: "POST",
      body: form,
    });
    const j = await r.json();
    return j.success === true;
  } catch {
    return false;
  }
}

/* ------------------------------------------------------------------ brevo */
function ahMailHtml(code, brand, logoUrl, supportEmail, kind = "login") {
  const R = MH_BRAND.red, S = MH_BRAND.surface;
  const heading =
    kind === "admin" ? "Admin sign-in code"
    : kind === "reset" ? "Reset your password"
    : kind === "set" ? "Set your password"
    : "Your sign-in code";
  const intro =
    kind === "admin" ? `Enter this code to open the ${brand} admin panel. It stays valid for`
    : kind === "reset" ? `Enter this code in the ${brand} app to choose a new password. It stays valid for`
    : kind === "set" ? `Enter this code in the ${brand} app to finish setting your password. It stays valid for`
    : `Enter this code in the ${brand} app to sign in. It stays valid for`;
  return `<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="dark light">
<title>${brand} \u2014 sign-in code</title></head>
<body style="margin:0;padding:0;background:#000;">
<div style="display:none;max-height:0;overflow:hidden;opacity:0">${code} is your ${brand} sign-in code. It expires in 10 minutes.</div>
<table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="background:#000;padding:32px 12px;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,'Helvetica Neue',Arial,sans-serif">
 <tr><td align="center">
  <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0" style="max-width:460px">

   <!-- logo -->
   <tr><td align="center" style="padding-bottom:22px">
     <img src="${logoUrl}" width="56" height="56" alt="${brand}"
          style="display:block;border:0;border-radius:14px;background:#000">
   </td></tr>

   <!-- card -->
   <tr><td style="background:${S};border:1px solid #262626;border-radius:18px;padding:34px 30px">
     <div style="color:#fff;font-size:21px;font-weight:700;letter-spacing:-.3px;margin:0 0 10px">
       ${heading}
     </div>
     <div style="color:#9a9a9a;font-size:14px;line-height:23px;margin:0 0 26px">
       ${intro} <span style="color:#fff">10 minutes</span>.
     </div>

     <table role="presentation" width="100%" cellpadding="0" cellspacing="0" border="0">
      <tr><td align="center" style="background:#000;border:1px solid #2f2f2f;border-radius:14px;padding:22px 10px">
        <div style="color:#fff;font-size:36px;font-weight:800;letter-spacing:12px;font-family:'SF Mono',Menlo,Consolas,monospace;text-indent:12px">${code}</div>
      </td></tr>
     </table>

     <div style="height:1px;background:#262626;margin:26px 0"></div>

     <table role="presentation" cellpadding="0" cellspacing="0" border="0">
      <tr>
       <td valign="top" style="width:4px;background:${R};border-radius:2px"></td>
       <td style="padding-left:12px;color:#8a8a8a;font-size:12.5px;line-height:21px">
         Never share this code. The ${brand} team will never ask you for it.
         If you did not request it, simply ignore this email \u2014 your account is safe.
       </td>
      </tr>
     </table>
   </td></tr>

   <!-- footer -->
   <tr><td align="center" style="padding:22px 8px 0">
     <div style="color:#5a5a5a;font-size:11.5px;line-height:19px">
       This is an automated message \u2014 no need to reply.<br>
       Need help? <a href="mailto:${supportEmail}" style="color:${R};text-decoration:none">${supportEmail}</a>
     </div>
     <div style="color:#3d3d3d;font-size:11px;padding-top:12px">&copy; ${new Date().getUTCFullYear()} ${brand}</div>
   </td></tr>

  </table>
 </td></tr>
</table>
</body></html>`;
}

/* Brevo, more than one account (2026-10-13). The free plan sends 300 mails a day per account and on
 * 2026-10-12 the one account had 114 left by 01:00 Dhaka time; when it runs dry nobody can sign in.
 * Slots: BREVO_API_KEY + MAIL_FROM (the original), then BREVO_API_KEY_2 + MAIL_FROM_2, BREVO_API_KEY_3 +
 * MAIL_FROM_3 \u2014 as Worker secrets or encrypted in app_secrets, so a new account is added without a deploy.
 * The first slot is always tried first (its domain has the sending reputation); a slot that answers
 * "out of credits" (402/429) or "key refused" (401/403) is skipped for 15 minutes in this isolate and the
 * mail goes out from the next one. With a single slot this behaves exactly as before. */
let ahBrevoKeyCache = { at: 0, keys: null };
const ahBrevoSkip = new Map();          // slot -> skip until (ms)
export async function mhBrevoKeys(env, now = Date.now()) {
  if (ahBrevoKeyCache.keys && now - ahBrevoKeyCache.at < 5 * 60_000) return ahBrevoKeyCache.keys;
  const keys = [];
  for (const slot of [1, 2, 3, 4, 5, 6, 7, 8, 9, 10]) {   // 2026-10-31: up to 10 Brevo accounts
    const sfx = slot === 1 ? "" : "_" + slot;
    const key = await mhSecret(env, "BREVO_API_KEY" + sfx);
    const from = slot === 1 ? env.MAIL_FROM : (env["MAIL_FROM" + sfx] || (await mhSecret(env, "MAIL_FROM" + sfx)));
    if (key && from) keys.push({ slot, key, from });
  }
  ahBrevoKeyCache = { at: now, keys };
  return keys;
}
export function mhBrevoReset() { ahBrevoKeyCache = { at: 0, keys: null }; ahBrevoSkip.clear(); ahBrevoCredits.clear(); }

/* Remaining free sends per Brevo account (GET /v3/account -> plan[].credits where creditsType = sendLimit). */
/* 2026-10-31 (Viktor): 15 → 5. With 5 accounts the old reserve threw away 75 sends a day (owner: "জোর করে
 * আটকানোর দরকার আছে কি?"). The reserve only guards against isolates overshooting while their count is
 * cached, so the cache is now short (8 s) once an account is nearly empty — the reserve can be small. */
export const MH_BREVO_RESERVE = 5;
const ahBrevoCredits = new Map();            // slot -> { at, left }
export async function mhBrevoLeft({ slot, key }, now = Date.now()) {
  const c = ahBrevoCredits.get(slot);
  if (c && now - c.at < ((typeof c.left === "number" && c.left < 40) ? 8_000 : 45_000)) return c.left;
  try {
    const r = await fetch("https://api.brevo.com/v3/account", { headers: { "api-key": key }, signal: AbortSignal.timeout(2500) });
    if (!r.ok) { ahBrevoCredits.set(slot, { at: now - 30_000, left: null }); return null; }   // unknown: allow, look again in 15s
    const j = await r.json();
    const plans = (j.plan || []).filter((p) => p && p.creditsType === "sendLimit" && typeof p.credits === "number");
    const left = plans.length ? plans.reduce((a, p) => a + p.credits, 0) : null;
    ahBrevoCredits.set(slot, { at: now, left });
    return left;
  } catch {
    ahBrevoCredits.set(slot, { at: now - 30_000, left: null });
    return null;
  }
}
/* 2026-10-31 (Viktor): Brevo does NOT refill every account at 00:00 UTC — measured live: slot 3 refilled at
 * ~00:16 UTC while the others were still empty. So each account's refill time is learned: the last balance
 * seen is kept per slot in D1 (written at most once per 5 min per isolate), and a jump from <60 to >=250 records
 * that time of day. When every account is empty, the user is told the next refill of ANY account. */
let ahTrackAt = 0;
async function ahBrevoState(env) {
  await env.STORE.prepare("CREATE TABLE IF NOT EXISTS brevo_state (slot INTEGER PRIMARY KEY, left INTEGER, at INTEGER, reset_tod INTEGER, reset_at INTEGER)").run();
  return (await env.STORE.prepare("SELECT slot, left, at, reset_tod, reset_at FROM brevo_state").all()).results || [];
}
export async function ahBrevoTrack(env, keys, left, now = Date.now(), force = false) {
  if (!env || !env.STORE || (!force && now - ahTrackAt < 5 * 60_000)) return;
  ahTrackAt = now;
  try {
    const rows = new Map((await ahBrevoState(env)).map((r) => [r.slot, r]));
    const stmts = [];
    keys.forEach((k, i) => {
      const v = left[i];
      if (typeof v !== "number") return;
      const old = rows.get(k.slot);
      let tod = old ? old.reset_tod : null, rat = old ? old.reset_at : null;
      if (old && typeof old.left === "number" && old.left < 60 && v >= 250 && now - old.at < 6 * 3600_000) {
        tod = Math.round(((old.at + now) / 2) % 86_400_000);      // refill happened between the two looks
        rat = now;
      }
      stmts.push(env.STORE.prepare("INSERT INTO brevo_state (slot, left, at, reset_tod, reset_at) VALUES (?, ?, ?, ?, ?) ON CONFLICT(slot) DO UPDATE SET left = excluded.left, at = excluded.at, reset_tod = excluded.reset_tod, reset_at = excluded.reset_at").bind(k.slot, v, now, tod, rat));
    });
    if (stmts.length) await env.STORE.batch(stmts);
  } catch { /* tracking is best-effort */ }
}
/** ms until the next refill of any account (learned time of day; unknown slots count as 00:00 UTC). */
export async function ahBrevoNextResetMs(env, keys, now = Date.now()) {
  let rows = [];
  try { rows = await ahBrevoState(env); } catch {}
  const by = new Map(rows.map((r) => [r.slot, r]));
  const tod = now % 86_400_000;
  let best = null;
  for (const k of keys) {
    const r = by.get(k.slot);
    const t = r && Number.isFinite(r.reset_tod) ? r.reset_tod : 0;
    let wait = t - tod + 2 * 60_000;                 // 2 min margin
    if (wait <= 0) wait += 86_400_000;
    if (best === null || wait < best) best = wait;
  }
  return best === null ? ahNextUtcMidnightMs(now) : best;
}
function mhBrevoUsed(slot) {
  const c = ahBrevoCredits.get(slot);
  if (c && typeof c.left === "number") c.left -= 1;
}

export async function ahSendCode(env, email, code, kind = "login") {
  const keys = await mhBrevoKeys(env);
  if (!keys.length) return { ok: false, why: "mail_not_configured" };
  const brand = env.MAIL_FROM_NAME || MH_BRAND.name;
  const base = (env.PUBLIC_BASE || "https://account.sourovstore.dev").replace(/\/$/, "");
  const logoUrl = `${base}/assets/logo.png`;      // worker \u09a8\u09bf\u099c\u09c7\u0987 \u09b8\u09be\u09b0\u09cd\u09ad \u0995\u09b0\u09c7
  const support = env.SUPPORT_EMAIL || env.MAIL_FROM;
  const now = Date.now();
  /* 2026-10-27: Brevo answers 201 even after the free daily quota is gone and then silently drops the mail, so
   * error codes alone never trigger the fallback. Ask Brevo how many sends each account has left (cached 45s,
   * counted down locally in between) and leave an account out once it is nearly empty. If the lookup fails the
   * slot is treated as available, exactly as before. */
  const left = await Promise.all(keys.map((k) => mhBrevoLeft(k, now)));
  await ahBrevoTrack(env, keys, left, now);
  const live = keys.filter((k, i) => !(ahBrevoSkip.get(k.slot) > now) && !(left[i] !== null && left[i] <= MH_BREVO_RESERVE));
  /* Owner's manual control (admin mail page): mail_off = slots never used, mail_slot = slot tried first. */
  let cfgM = {};
  try { cfgM = await mhConfig(env); } catch {}
  const offSet = new Set(String(cfgM.mail_off || "").split(",").map((x) => Number(x.trim())).filter(Boolean));
  const wanted = Number(cfgM.mail_slot) || 0;
  let pool = live.filter((k) => !offSet.has(k.slot));
  /* 2026-10-30: এখানে আগে ছিল `pool = live.length ? live : keys` — সব অ্যাকাউন্ট খালি হলেও জোর করে
   * পাঠানোর চেষ্টা করত। Brevo কোটা শেষ হলেও 201 ফেরায়, তাই কোড ভাবত "সফল", ইউজার "কোড পাঠানো
   * হয়েছে" দেখত, অথচ মেইল কখনো আসত না। এখন স্পষ্ট করে বলি যে পাঠানো যাচ্ছে না। */
  if (!pool.length) {
    /* 2026-10-31 (PR #64): before giving up, use any account that still has a positive balance — the reserve is
     * a preference, not a reason to refuse a mail we can deliver. Only zero everywhere is an outage. */
    const anyLeft = (live.length ? live : keys.filter((k, i) => !(ahBrevoSkip.get(k.slot) > now) && (left[i] === null || left[i] > 0)));
    if (!anyLeft.length) return { ok: false, why: "mail_unavailable", exhausted: true, left, resetInMs: await ahBrevoNextResetMs(env, keys, now) };
    pool = anyLeft.filter((k) => !offSet.has(k.slot)).length ? anyLeft.filter((k) => !offSet.has(k.slot)) : anyLeft;
  }
  if (wanted) pool = [...pool.filter((k) => k.slot === wanted), ...pool.filter((k) => k.slot !== wanted)];
  const order = pool;
  let last = null;
  for (const { slot, key: apiKey, from } of order) {
    let r;
    try {
      r = await fetch("https://api.brevo.com/v3/smtp/email", {
        method: "POST",
        headers: { "api-key": apiKey, "content-type": "application/json" },
        body: JSON.stringify({
          sender: { name: brand, email: from },
          to: [{ email }],
          subject:
            kind === "admin" ? `${code} is your ${brand} admin sign-in code`
            : kind === "reset" ? `${code} is your ${brand} password reset code`
            : kind === "set" ? `${code} is your ${brand} password setup code`
            : `${code} is your ${brand} sign-in code`,
          htmlContent: ahMailHtml(code, brand, logoUrl, support, kind),
          textContent:
            `${brand}\n\nYour sign-in code: ${code}\n` +
            `The code expires in 10 minutes. Never share it with anyone.\n\n` +
            `If you did not request it, ignore this email.\nHelp: ${support}`,
          tags: [kind === "admin" ? "admin-otp" : kind === "reset" ? "reset-otp" : kind === "set" ? "set-otp" : "login-otp"],
        }),
      });
    } catch {
      last = { ok: false, why: "brevo_unreachable", slot };
      continue;
    }
    if (r.ok) { mhBrevoUsed(slot); return { ok: true, slot }; }
    last = { ok: false, why: `brevo_${r.status}`, detail: (await r.text()).slice(0, 200), slot };
    /* 2026-10-30: আগে 400 পেলেই সাথে সাথে হাল ছেড়ে দিত (`return last`) — এক অ্যাকাউন্টের sender
     * সমস্যা হলে বাকি চারটাও চেষ্টা করা হত না, অথচ অন্য অ্যাকাউন্ট দিয়ে মেইল যেত। এখন 401/402/403/429-এ
     * স্লটটা ১৫ মিনিট বাদ দিয়ে পরেরটা চেষ্টা করি, আর 400-ও পরেরটায় যায়। শুধু 5xx-এ থামি (Brevo নিজেই
     * সমস্যায়, তখন অন্য অ্যাকাউন্টেও একই হবে)। */
    if ([401, 402, 403, 429].includes(r.status)) { ahBrevoSkip.set(slot, now + 15 * 60_000); continue; }
    if (r.status === 400) continue;
    if (r.status < 500) return last;
  }
  return last || { ok: false, why: "mail_failed" };
}

/* ------------------------------------------------------------------- data */
async function ahUserByEmail(env, email) {
  return env.STORE.prepare("SELECT * FROM users WHERE email = ?").bind(email).first();
}

async function ahEntitlement(env, userId) {
  const e = await env.STORE.prepare("SELECT * FROM v_entitlement WHERE user_id = ?")
    .bind(userId)
    .first();
  return (
    e || {
      user_id: userId,
      plan: "free",
      max_devices: 1,
      download_quality: "480p",
      stream_quality: "max",
      ads: 1,
      background: 0,
      pip: 0,
      max_downloads: 5,
      plan_expires: null,
    }
  );
}

async function ahSession(env, request) {
  const h = request.headers.get("authorization") || "";
  const m = h.match(/^Bearer\s+([a-f0-9]{64})$/i);
  if (!m) return null;
  const th = await ahSha256(m[1] + (env.AUTH_SALT || ""));
  const s = await env.STORE.prepare(
    "SELECT * FROM sessions WHERE token_hash = ? AND revoked = 0 AND expires > ?"
  )
    .bind(th, ahNow())
    .first();
  if (!s) return null;
  return s;
}

/* ----------------------------------------------------------------- routes */
async function ahRequestCode(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  if (!ahEmailOk(email)) return ahFail("bad_email", 400);
  if (ahDomainBlocked(email)) return ahFail("disposable_email", 400);
  { const tf = await ahTypoFail(env, email); if (tf) return tf; }

  const ip = request.headers.get("cf-connecting-ip") || null;
  const cfg = await mhConfig(env);

  /* \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2\u09c7\u09b0 \u09b8\u09c1\u0987\u099a \u2014 \u09b0\u09bf\u09a1\u09bf\u09aa\u09cd\u09b2\u09af\u09bc \u099b\u09be\u09a1\u09bc\u09be\u0987 \u09ac\u09a8\u09cd\u09a7/\u099a\u09be\u09b2\u09c1 */
  if (mhCfgOn(cfg, "maintenance") && !ahIsAdminEmail(env, email))
    return ahFail("maintenance", 503, { message: cfg.notice || null });
  if (mhCfgOn(cfg, "require_turnstile") && !b.turnstileToken)
    return ahFail("turnstile_required", 403);
  if (!(await ahTurnstileOk(env, b.turnstileToken, ip)))
    return ahFail("turnstile_failed", 403);
  if (!mhCfgOn(cfg, "signups_open") && !(await ahUserByEmail(env, email)))
    return ahSignupsClosed(cfg);

  const now = ahNow();
  await ahEnsureStatusCol(env);   // the per-email limits read `status` (PR #64)
  const recent = await env.STORE.prepare(
    "SELECT COUNT(*) AS n, MAX(created) AS last FROM auth_codes WHERE email = ? AND created > ? AND status = 'sent'"
  )
    .bind(email, now - 60 * 60 * 1000)
    .first();
  if (recent && recent.last && now - recent.last < ahResendWait(recent.n))
    return ahFail("too_soon", 429, {
      retryAfterMs: ahResendWait(recent.n) - (now - recent.last),
      retryInMs: ahResendWait(recent.n) - (now - recent.last),
    });
  if (recent && recent.n >= AH_HOURLY_LIMIT) {
    const wait = Math.max(60_000, (recent.last || now) + 60 * 60 * 1000 - now);
    return ahFail("rate_limited", 429, { retryAfterMs: wait, retryInMs: wait, retryAtMs: now + wait });
  }

  /* IP-\u09ad\u09bf\u09a4\u09cd\u09a4\u09bf\u0995 abuse \u0997\u09be\u09b0\u09cd\u09a1 \u2014 \u098f\u0995 \u09b2\u09be\u0987\u09a8 \u09a5\u09c7\u0995\u09c7 \u0997\u09a3\u09b9\u09be\u09b0\u09c7 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09ac\u09be\u09a8\u09be\u09a8\u09cb \u09a0\u09c7\u0995\u09be\u09af\u09bc */
  if (ip) {
    const ipHour = await env.STORE.prepare(
      "SELECT COUNT(*) AS n FROM auth_codes WHERE ip = ? AND created > ?"
    )
      .bind(ip, now - 60 * 60 * 1000)
      .first();
    if (ipHour && ipHour.n >= AH_IP_HOURLY)
      return ahFail("rate_limited_ip", 429);
    const ipDay = await env.STORE.prepare(
      "SELECT COUNT(DISTINCT email) AS n FROM auth_codes WHERE ip = ? AND created > ?"
    )
      .bind(ip, now - 24 * 60 * 60 * 1000)
      .first();
    if (ipDay && ipDay.n >= AH_IP_DAILY_EMAILS && !(await ahUserByEmail(env, email)))
      return ahFail("signup_limit_ip", 429);
  }

  const code = ahMakeCode();
  const hash = await ahSha256(code + (env.AUTH_SALT || ""));
  await ahEnsureStatusCol(env);
  const codeId = ahUuid();
  await env.STORE.prepare(
    "INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires,status) VALUES (?,?,?,?,?,?,?,'failed')"
  )
    .bind(codeId, email, hash, "login", ip, now, now + AH_CODE_TTL_MS)
    .run();

  const sent = await ahSendCode(env, email, code);
  if (!sent.ok) return ahMailFail(sent);
  await ahMarkCodeSent(env, codeId);
  return ahJson({ ok: true, expiresInMs: AH_CODE_TTL_MS });
}

/**
 * \u0987\u09ae\u09c7\u0987\u09b2\u09c7\u09b0 \u0995\u09cb\u09a1 \u09ae\u09c7\u09b2\u09be\u09a8\u09cb\u09b0 \u098f\u0995\u09ae\u09be\u09a4\u09cd\u09b0 \u099c\u09be\u09af\u09bc\u0997\u09be (v8)\u0964
 * =============================================================================
 * \u0986\u0997\u09c7 \u098f\u0995\u0987 \u09af\u09c1\u0995\u09cd\u09a4\u09bf `ahVerify` \u0986\u09b0 `ahPwReset`-\u098f \u09a6\u09c1\u09ac\u09be\u09b0 \u09b2\u09c7\u0996\u09be \u099b\u09bf\u09b2, \u0986\u09b0 \u0995\u09cb\u09a8\u09cb\u099f\u09be\u0987
 * `purpose` \u09a6\u09c7\u0996\u09a4 \u09a8\u09be \u2014 \u09ae\u09be\u09a8\u09c7 \u09b8\u09be\u0987\u09a8-\u0987\u09a8\u09c7\u09b0 \u0995\u09cb\u09a1 \u09a6\u09bf\u09af\u09bc\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09b0\u09bf\u09b8\u09c7\u099f\u0993 \u09b9\u09af\u09bc\u09c7 \u09af\u09c7\u09a4\u0964
 * \u098f\u0996\u09a8 \u098f\u0995 \u099c\u09be\u09af\u09bc\u0997\u09be, \u0986\u09b0 \u0995\u09c7 \u0995\u09cb\u09a8 \u0995\u09be\u099c\u09c7\u09b0 \u0995\u09cb\u09a1 \u09ae\u09be\u09a8\u09ac\u09c7 \u09b8\u09c7\u099f\u09be [purposes] \u09ac\u09b2\u09c7 \u09a6\u09c7\u09af\u09bc:
 *   login \u2192 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09a4\u09c8\u09b0\u09bf/\u09b8\u09be\u0987\u09a8-\u0987\u09a8   reset \u2192 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ad\u09c1\u09b2\u09c7 \u09af\u09be\u0993\u09af\u09bc\u09be
 *   set   \u2192 \u09aa\u09c1\u09b0\u09a8\u09cb \u0987\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a8\u09cb (\u0985\u099a\u09c7\u09a8\u09be \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7)
 * `consume = false` \u09a6\u09bf\u09b2\u09c7 \u0995\u09cb\u09a1 \u0996\u09b0\u099a \u09b9\u09af\u09bc \u09a8\u09be \u2014 \u09a6\u09c1\u0987 \u09aa\u09be\u09a4\u09be\u09b0 \u09ab\u09cd\u09b2\u09cb\u09a4\u09c7 \u09aa\u09cd\u09b0\u09a5\u09ae \u09aa\u09be\u09a4\u09be\u09af\u09bc \u09b6\u09c1\u09a7\u09c1
 * \u0995\u09cb\u09a1\u099f\u09be \u09a0\u09bf\u0995 \u0995\u09bf \u09a8\u09be \u09a6\u09c7\u0996\u09be \u09af\u09be\u09af\u09bc, \u09a8\u09a4\u09c1\u09a8 \u09ae\u09c7\u0987\u09b2 \u099b\u09be\u09a1\u09bc\u09be\u0987\u0964
 */
async function ahMatchCode(env, email, code, purposes, { consume = true } = {}) {
  const now = ahNow();
  const hash = await ahSha256(code + (env.AUTH_SALT || ""));
  const list = purposes && purposes.length ? purposes : ["login"];
  const marks = list.map(() => "?").join(",");
  const rows =
    (
      await env.STORE.prepare(
        `SELECT * FROM auth_codes WHERE email = ? AND expires > ? AND purpose IN (${marks})
         ORDER BY created DESC LIMIT 3`
      )
        .bind(email, now, ...list)
        .all()
    ).results || [];
  if (!rows.length) return { fail: ahFail("code_expired", 400) };

  const row = rows.find((r) => ahEq(hash, r.code_hash));
  if (!row) {
    const newest = rows[0];
    if (newest.attempts >= AH_MAX_ATTEMPTS) return { fail: ahFail("too_many_attempts", 429) };
    await env.STORE.prepare("UPDATE auth_codes SET attempts = attempts + 1 WHERE id = ?")
      .bind(newest.id)
      .run();
    return {
      fail: ahFail("wrong_code", 400, {
        left: Math.max(0, AH_MAX_ATTEMPTS - newest.attempts - 1),
      }),
    };
  }
  if (row.attempts >= AH_MAX_ATTEMPTS) return { fail: ahFail("too_many_attempts", 429) };
  if (consume && !row.used)
    await env.STORE.prepare("UPDATE auth_codes SET used = 1 WHERE id = ?").bind(row.id).run();
  return { row };
}

/**
 * POST /v1/auth/code/check { email, code, purpose? }
 * \u0995\u09cb\u09a1\u099f\u09be \u09a0\u09bf\u0995 \u0995\u09bf \u09a8\u09be \u2014 \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0996\u09b0\u099a \u09a8\u09be \u0995\u09b0\u09c7\u0964 \u09a6\u09c1\u0987 \u09aa\u09be\u09a4\u09be\u09b0 \"\u0986\u0997\u09c7 \u0995\u09cb\u09a1, \u09a4\u09be\u09b0\u09aa\u09b0 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1\"
 * \u09ab\u09cd\u09b2\u09cb\u09a4\u09c7 \u09aa\u09cd\u09b0\u09a5\u09ae \u09aa\u09be\u09a4\u09be \u098f\u099f\u09be\u0987 \u09a1\u09be\u0995\u09c7, \u09a4\u09be\u0987 \u09ad\u09c1\u09b2 \u0995\u09cb\u09a1\u09c7\u09b0 \u0995\u09a5\u09be \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09b2\u09c7\u0996\u09be\u09b0 *\u0986\u0997\u09c7\u0987* \u099c\u09be\u09a8\u09be \u09af\u09be\u09af\u09bc\u0964
 */
async function ahCodeCheck(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  const code = String(b.code || "").trim();
  if (!ahEmailOk(email) || !/^\d{6}$/.test(code)) return ahFail("bad_input", 400);
  const purpose = String(b.purpose || "reset");
  const allowed = ["login", "reset", "set"].includes(purpose) ? [purpose] : ["reset"];
  const m = await ahMatchCode(env, email, code, allowed, { consume: false });
  if (m.fail) return m.fail;
  return ahJson({ ok: true, purpose });
}

async function ahVerify(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  const code = String(b.code || "").trim();
  if (!ahEmailOk(email) || !/^\d{6}$/.test(code))
    return ahFail("bad_input", 400);

  const now = ahNow();
  /* \u0995\u09cb\u09a1 \u09ae\u09c7\u09b2\u09be\u09a8\u09cb \u098f\u0995 \u099c\u09be\u09af\u09bc\u0997\u09be\u09af\u09bc (`ahMatchCode`): \u09ae\u09c7\u09af\u09bc\u09be\u09a6 \u09a5\u09be\u0995\u09be \u09b6\u09c7\u09b7 \u09e9\u099f\u09be \u0995\u09cb\u09a1\u09c7\u09b0 \u09af\u09c7\u0995\u09cb\u09a8\u09cb\u099f\u09be \u099a\u09b2\u09c7
     (\u0995\u09c7\u0989 \u09a6\u09c1\u09ac\u09be\u09b0 \u0995\u09cb\u09a1 \u099a\u09be\u0987\u09b2\u09c7 \u09b9\u09be\u09a4\u09c7\u09b0 \u0986\u0997\u09c7\u09b0 \u09ae\u09c7\u0987\u09b2\u099f\u09be\u0993 \u0995\u09be\u099c \u0995\u09b0\u09c7), \u0986\u09b0 \u09e7\u09e6 \u09ae\u09bf\u09a8\u09bf\u099f\u09c7\u09b0 \u09ad\u09c7\u09a4\u09b0\u09c7 \u098f\u0995\u0987
     \u0995\u09cb\u09a1 \u0986\u09ac\u09be\u09b0 \u09a6\u09bf\u09b2\u09c7\u0993 \u09b8\u09c7\u09b6\u09a8 \u09ab\u09c7\u09b0\u09a4 \u0986\u09b8\u09c7 \u2014 \u09ae\u09cb\u09ac\u09be\u0987\u09b2 \u09a8\u09c7\u099f\u09c7 OkHttp \u098f\u0995\u0987 POST \u09a8\u09bf\u099c\u09c7 \u09a5\u09c7\u0995\u09c7\u0987 \u0986\u09ac\u09be\u09b0
     \u09aa\u09be\u09a0\u09be\u09af\u09bc, \u0986\u0997\u09c7 \u09a4\u09be\u09b0 \u09a6\u09cd\u09ac\u09bf\u09a4\u09c0\u09af\u09bc\u099f\u09be "expired" \u09aa\u09c7\u09af\u09bc\u09c7 \u0987\u0989\u099c\u09be\u09b0\u0995\u09c7 \u0986\u099f\u0995\u09c7 \u09a6\u09bf\u09a4\u0964 \u098f\u0996\u09a8 purpose-\u0993
     \u09ae\u09c7\u09b2\u09be\u09a8\u09cb \u09b9\u09af\u09bc: \u09b8\u09be\u0987\u09a8-\u0987\u09a8\u09c7\u09b0 \u0995\u09cb\u09a1 \u09a6\u09bf\u09af\u09bc\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09b0\u09bf\u09b8\u09c7\u099f \u0986\u09b0 \u09b9\u09af\u09bc \u09a8\u09be\u0964 */
  const m = await ahMatchCode(env, email, code, ["login"]);
  if (m.fail) return m.fail;

  let user = await ahUserByEmail(env, email);
  /* "\u09a8\u09a4\u09c1\u09a8" \u09ae\u09be\u09a8\u09c7 \u098f\u0987 \u0995\u09cb\u09a1\u09c7\u0987 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u099f\u09be \u09aa\u09c2\u09b0\u09cd\u09a3 \u09b9\u09b2\u09cb\u0964 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09a6\u09bf\u09af\u09bc\u09c7 \u09b8\u09be\u0987\u09a8-\u0986\u09aa \u0995\u09b0\u09b2\u09c7 \u09b8\u09be\u09b0\u09bf\u099f\u09be
     \u0986\u0997\u09c7\u0987 \u09a4\u09c8\u09b0\u09bf \u09b9\u09af\u09bc (email_verified = 0), \u09a4\u09be\u0987 \u09b6\u09c1\u09a7\u09c1 `!user` \u09a6\u09c7\u0996\u09b2\u09c7 \u0985\u09cd\u09af\u09be\u09aa \u09b8\u09cd\u09ac\u09be\u0997\u09a4\u09ae \u09aa\u09b0\u09cd\u09a6\u09be\u099f\u09be
     \u09a6\u09c7\u0996\u09be\u09a8\u09cb\u09b0 \u09b8\u09c1\u09af\u09cb\u0997\u0987 \u09aa\u09c7\u09a4 \u09a8\u09be\u0964 */
  const isNew = !user || !user.email_verified;
  if (!user) {
    const id = ahUuid();
    await env.STORE.prepare(
      "INSERT INTO users (id,email,email_verified,auth_provider,country,created,last_seen) VALUES (?,?,1,'email',?,?,?)"
    )
      .bind(id, email, request.headers.get("cf-ipcountry") || null, now, now)
      .run();
    user = await ahUserByEmail(env, email);
  } else {
    await env.STORE.prepare("UPDATE users SET last_seen = ?, email_verified = 1 WHERE id = ?")
      .bind(now, user.id)
      .run();
  }
  if (user.status === "banned") return ahFail("banned", 403);

  return ahIssueSession(request, env, user, b.device || {}, { isNew });
}

/**
 * \u09b8\u09c7\u09b6\u09a8 \u09a6\u09c7\u0993\u09af\u09bc\u09be\u09b0 \u098f\u0995\u099f\u09be\u0987 \u099c\u09be\u09af\u09bc\u0997\u09be \u2014 OTP, \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1, \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1-\u09b8\u09c7\u099f, \u09b0\u09bf\u09b8\u09c7\u099f: \u09b8\u09ac\u09be\u0987 \u098f\u099f\u09be\u0987 \u09a1\u09be\u0995\u09c7\u0964
 * =============================================================================
 * \u0986\u0997\u09c7 \u098f\u0987 \u0995\u09cb\u09a1\u099f\u09be \u09b6\u09c1\u09a7\u09c1 `ahVerify`-\u09b0 \u09ad\u09c7\u09a4\u09b0\u09c7 \u099b\u09bf\u09b2\u0964 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09b2\u0997\u0987\u09a8 \u09af\u09cb\u0997 \u0995\u09b0\u09be\u09b0 \u09b8\u09ae\u09af\u09bc \u09b8\u09c7\u099f\u09be
 * copy \u0995\u09b0\u09b2\u09c7 \u09a6\u09c1\u0987 \u099c\u09be\u09af\u09bc\u0997\u09be\u09af\u09bc \u09a6\u09c1\u0987 \u09a8\u09bf\u09af\u09bc\u09ae \u09b9\u09af\u09bc\u09c7 \u09af\u09c7\u09a4 (device limit \u098f\u0995\u09a6\u09bf\u0995\u09c7, entitlement
 * \u0985\u09a8\u09cd\u09af\u09a6\u09bf\u0995\u09c7) \u2014 \u09a4\u09be\u0987 \u098f\u0995\u09ac\u09be\u09b0\u0987 \u09b2\u09c7\u0996\u09be, \u09b8\u09ac\u09be\u0987 \u098f\u0995\u0987 \u09a6\u09b0\u099c\u09be \u09a6\u09bf\u09af\u09bc\u09c7 \u09a2\u09cb\u0995\u09c7\u0964
 */
async function ahIssueSession(request, env, user, dev = {}, extra = {}) {
  const now = ahNow();
  /**
   * \u09a1\u09bf\u09ad\u09be\u0987\u09b8 \u0986\u0987\u09a1\u09bf \u09a8\u09be \u098f\u09b2\u09c7 \u0986\u0997\u09c7 \u09aa\u09cd\u09b0\u09a4\u09bf\u09ac\u09be\u09b0 \u09a8\u09a4\u09c1\u09a8 random UUID \u09ac\u09b8\u09be\u09a8\u09cb \u09b9\u09a4\u09cb \u2014 \u09ae\u09be\u09a8\u09c7 \u0986\u0987\u09a1\u09bf \u099b\u09be\u09a1\u09bc\u09be
   * \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be verify \u09aa\u09cd\u09b2\u09cd\u09af\u09be\u09a8\u09c7\u09b0 \u098f\u0995\u099f\u09be \u09a1\u09bf\u09ad\u09be\u0987\u09b8 \u09b8\u09cd\u09b2\u099f \u0996\u09c7\u09af\u09bc\u09c7 \u09ab\u09c7\u09b2\u09a4, \u0986\u09b0 \u098f\u0995\u0987 \u0995\u09cb\u09a1 \u09a6\u09c1\u09ac\u09be\u09b0 \u0997\u09c7\u09b2\u09c7
   * (retry) \u0987\u0989\u099c\u09be\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u0995\u09cb\u099f\u09be\u09a4\u09c7\u0987 \u0986\u099f\u0995\u09c7 \u09af\u09c7\u09a4\u0964 \u098f\u0996\u09a8: \u0986\u0987\u09a1\u09bf \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u0990 \u0987\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u09b8\u09b0\u09cd\u09ac\u09b6\u09c7\u09b7
   * \u099a\u09be\u09b2\u09c1 \u09b8\u09c7\u09b6\u09a8\u09c7\u09b0 \u09a1\u09bf\u09ad\u09be\u0987\u09b8\u0987 \u09a7\u09b0\u09be \u09b9\u09af\u09bc, \u098f\u0995\u09c7\u09ac\u09be\u09b0\u09c7 \u0995\u09bf\u099b\u09c1 \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u0987\u0989\u099c\u09be\u09b0\u09ad\u09bf\u09a4\u09cd\u09a4\u09bf\u0995 \u09b8\u09cd\u09a5\u09be\u09af\u09bc\u09c0 \u0986\u0987\u09a1\u09bf\u0964
   */
  let deviceId = String(dev.id || "").slice(0, 64);
  if (!deviceId) {
    const last = await env.STORE.prepare(
      "SELECT device_id FROM sessions WHERE user_id = ? AND revoked = 0 ORDER BY created DESC LIMIT 1"
    )
      .bind(user.id)
      .first();
    deviceId =
      (last && last.device_id) ||
      "anon-" + (await ahSha256("dev:" + user.email + (env.AUTH_SALT || ""))).slice(0, 24);
  }
  const ent = await ahEntitlement(env, user.id);
  const devName = String(dev.name || "").slice(0, 80) || null;
  const devPlat = String(dev.platform || "android").slice(0, 20);

  /**
   * \u09a1\u09bf\u09ad\u09be\u0987\u09b8 \u09b8\u09cd\u09b2\u099f \u2014 v8-\u098f \u09b8\u09be\u09b0\u09be\u09a8\u09cb \u0986\u09b8\u09b2 \u09ac\u09be\u0997\u0964
   * ---------------------------------------------------------------------------
   * v7 \u09aa\u09b0\u09cd\u09af\u09a8\u09cd\u09a4 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 device id \u099b\u09bf\u09b2 \u098f\u0995\u099f\u09be random UUID, \u09af\u09c7\u099f\u09be \u09b6\u09c1\u09a7\u09c1 SharedPreferences-\u098f
   * \u09a5\u09be\u0995\u09a4\u0964 \u0985\u09cd\u09af\u09be\u09aa \u0986\u09a8\u0987\u09a8\u09b8\u09cd\u099f\u09b2/\u09a1\u09c7\u099f\u09be \u0995\u09cd\u09b2\u09bf\u09af\u09bc\u09be\u09b0 \u0995\u09b0\u09b2\u09c7\u0987 \u09a8\u09a4\u09c1\u09a8 id \u2014 \u09ae\u09be\u09a8\u09c7 **\u098f\u0995\u0987 \u09ab\u09cb\u09a8 \u09aa\u09cd\u09b0\u09a4\u09bf\u09ac\u09be\u09b0
   * \u09a8\u09a4\u09c1\u09a8 \u09a1\u09bf\u09ad\u09be\u0987\u09b8** \u09b9\u09bf\u09b8\u09c7\u09ac\u09c7 \u0997\u09cb\u09a8\u09be \u09b9\u09a4\u09cb\u0964 \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7 \u098f\u0995\u099f\u09be \u09ab\u09cb\u09a8\u0987 \u09e9\u099f\u09be \u09b8\u09cd\u09b2\u099f
   * \u0996\u09c7\u09af\u09bc\u09c7 \u09ab\u09c7\u09b2\u09c7\u099b\u09bf\u09b2, \u0986\u09b0 \u09ab\u09cd\u09b0\u09bf \u09aa\u09cd\u09b2\u09cd\u09af\u09be\u09a8\u09c7\u09b0 \u09b8\u09c0\u09ae\u09be \u09e9 \u2014 \u09a4\u09be\u0987 \u09b8\u09a0\u09bf\u0995 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09a6\u09bf\u09af\u09bc\u09c7\u0993
   * "already on 3 devices" \u098f\u09b8\u09c7 \u09a4\u09bf\u09a8\u09bf \u09a8\u09bf\u099c\u09c7\u09b0 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7 \u09a2\u09c1\u0995\u09a4\u09c7 \u09aa\u09be\u09b0\u099b\u09bf\u09b2\u09c7\u09a8 \u09a8\u09be\u0964
   *
   * \u09a4\u09bf\u09a8 \u09b8\u09cd\u09a4\u09b0\u09c7\u09b0 \u09b8\u09ae\u09be\u09a7\u09be\u09a8:
   *   \u09e7. \u0985\u09cd\u09af\u09be\u09aa \u098f\u0996\u09a8 `device.key` \u09aa\u09be\u09a0\u09be\u09af\u09bc \u2014 ANDROID_ID \u09a5\u09c7\u0995\u09c7 \u09ac\u09be\u09a8\u09be\u09a8\u09cb \u09b8\u09cd\u09a5\u09be\u09af\u09bc\u09c0 \u09aa\u09b0\u09bf\u099a\u09af\u09bc,
   *      \u09af\u09be \u09b0\u09bf-\u0987\u09a8\u09b8\u09cd\u099f\u09b2\u09c7\u0993 \u09ac\u09a6\u09b2\u09be\u09af\u09bc \u09a8\u09be\u0964 \u098f\u0995\u0987 key-\u09b0 \u09aa\u09c1\u09b0\u09a8\u09cb \u09b8\u09be\u09b0\u09bf \u09a5\u09be\u0995\u09b2\u09c7 \u09b8\u09c7\u099f\u09be \u098f\u0987 \u09ab\u09cb\u09a8\u0987,
   *      \u09a4\u09be\u0987 \u09b8\u09c7\u099f\u09be \u099b\u09c7\u09a1\u09bc\u09c7 \u09a6\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09af\u09bc (\u09b8\u09cd\u09b2\u099f \u0996\u09be\u09af\u09bc \u09a8\u09be)\u0964
   *   \u09e8. key \u099b\u09be\u09a1\u09bc\u09be \u09aa\u09c1\u09b0\u09a8\u09cb \u09b8\u09be\u09b0\u09bf (v7 \u09ac\u09be \u09a4\u09be\u09b0 \u0986\u0997\u09c7\u09b0 \u0987\u09a8\u09b8\u09cd\u099f\u09b2) \u2014 \u098f\u0995\u0987 \u09a8\u09be\u09ae \u0993 \u09aa\u09cd\u09b2\u09cd\u09af\u09be\u099f\u09ab\u09b0\u09cd\u09ae\u09c7\u09b0
   *      \u09b9\u09b2\u09c7 \u09b8\u09c7\u099f\u09be\u0987 \u098f\u0987 \u09ab\u09cb\u09a8 \u09a7\u09b0\u09c7 \u09a8\u09bf\u09af\u09bc\u09c7 \u09b8\u09ac\u099a\u09c7\u09af\u09bc\u09c7 \u09aa\u09c1\u09b0\u09a8\u09cb\u099f\u09be \u099b\u09c7\u09a1\u09bc\u09c7 \u09a6\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09af\u09bc\u0964 \u09ab\u09b2\u09c7 \u09aa\u09c1\u09b0\u09a8\u09cb
   *      \u0987\u0989\u099c\u09be\u09b0\u0993 \u0986\u099f\u0995\u09c7 \u09a5\u09be\u0995\u09c7\u09a8 \u09a8\u09be, \u0986\u09b0 \u09a8\u09a4\u09c1\u09a8 key-\u0993\u09af\u09bc\u09be\u09b2\u09be \u0986\u09b8\u09b2 \u0985\u09a8\u09cd\u09af \u09ab\u09cb\u09a8 \u0995\u0996\u09a8\u09cb \u0995\u09be\u099f\u09be \u09aa\u09a1\u09bc\u09c7 \u09a8\u09be\u0964
   *   \u09e9. \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u0987\u09ae\u09c7\u0987\u09b2\u0997\u09c1\u09b2\u09cb\u09b0 \u0993\u09aa\u09b0 \u09b8\u09c0\u09ae\u09be \u0996\u09be\u099f\u09c7 \u09a8\u09be \u2014 \u09ae\u09be\u09b2\u09bf\u0995\u0995\u09c7 \u099f\u09c7\u09b8\u09cd\u099f \u0995\u09b0\u09a4\u09c7 \u09b9\u09af\u09bc\u0964
   */
  const devKey = String(dev.key || "").slice(0, 80) || null;
  if (devKey)
    await env.STORE.prepare(
      "UPDATE devices SET revoked = 1 WHERE user_id = ? AND device_key = ? AND id <> ?"
    )
      .bind(user.id, devKey, deviceId)
      .run();

  const rows =
    (
      await env.STORE.prepare(
        "SELECT id,name,platform,app_version,device_key,first_seen,last_seen FROM devices WHERE user_id = ? AND revoked = 0 ORDER BY last_seen ASC"
      )
        .bind(user.id)
        .all()
    ).results || [];
  const known = rows.some((d) => d.id === deviceId);
  const isAdmin = ahIsAdminEmail(env, user.email);

  if (!known && rows.length >= ent.max_devices && !isAdmin) {
    /* \u09b6\u09c1\u09a7\u09c1 \u09a4\u0996\u09a8\u0987 \u2014 \u098f\u0987 \u0987\u09a8\u09b8\u09cd\u099f\u09b2 \u09b8\u09cd\u09a5\u09be\u09af\u09bc\u09c0 key \u09aa\u09be\u09a0\u09be\u099a\u09cd\u099b\u09c7 (\u09ae\u09be\u09a8\u09c7 v8+), \u09aa\u09c1\u09b0\u09a8\u09cb \u09b8\u09be\u09b0\u09bf\u099f\u09be\u09b0 key \u09a8\u09c7\u0987,
       \u0986\u09b0 \u09ab\u09cb\u09a8\u09c7\u09b0 \u09a8\u09be\u09ae-\u09aa\u09cd\u09b2\u09cd\u09af\u09be\u099f\u09ab\u09b0\u09cd\u09ae \u09b9\u09c1\u09ac\u09b9\u09c1 \u098f\u0995\u0964 \u09a8\u09be\u09ae \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u0995\u09bf\u099b\u09c1\u0987 \u099b\u09be\u09a1\u09bc\u09be \u09b9\u09af\u09bc \u09a8\u09be, \u09a8\u0987\u09b2\u09c7
       \u09a8\u09be\u09ae-\u09a8\u09be-\u09aa\u09be\u09a0\u09be\u09a8\u09cb \u09aa\u09c1\u09b0\u09a8\u09cb \u0995\u09cd\u09b2\u09be\u09af\u09bc\u09c7\u09a8\u09cd\u099f\u09c7\u09b0 \u09b8\u09ac \u09b8\u09be\u09b0\u09bf \u098f\u0995\u099f\u09be\u0987 \u09b8\u09cd\u09b2\u099f \u09b9\u09af\u09bc\u09c7 \u09af\u09c7\u09a4\u0964 */
    const samePhone = devKey && devName
      ? rows.filter(
          (d) => !d.device_key && (d.name || null) === devName && (d.platform || "android") === devPlat
        )
      : [];
    if (samePhone.length) {
      await env.STORE.prepare("UPDATE devices SET revoked = 1 WHERE id = ? AND user_id = ?")
        .bind(samePhone[0].id, user.id)
        .run();
    } else {
      return ahJson(
        {
          ok: false,
          error: "device_limit",
          plan: ent.plan,
          maxDevices: ent.max_devices,
          /* \u09aa\u09c1\u09b0\u09a8\u09cb \u0985\u09cd\u09af\u09be\u09aa \u09b6\u09c1\u09a7\u09c1 id-\u09b0 \u09a4\u09be\u09b2\u09bf\u0995\u09be \u09aa\u09a1\u09bc\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7 \u2014 \u09b8\u09c7\u099f\u09be \u0985\u09aa\u09b0\u09bf\u09ac\u09b0\u09cd\u09a4\u09bf\u09a4 \u09b0\u09be\u0996\u09be \u09b9\u09b2\u09cb,
             \u0986\u09b0 \u09a8\u09a4\u09c1\u09a8 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u099c\u09a8\u09cd\u09af \u09ac\u09bf\u09b8\u09cd\u09a4\u09be\u09b0\u09bf\u09a4 \u09a4\u09be\u09b2\u09bf\u0995\u09be `deviceList`-\u098f\u0964 */
          devices: rows.map((d) => d.id),
          deviceList: rows
            .slice()
            .reverse()
            .map((d) => ({
              id: d.id,
              name: d.name || "Unknown device",
              platform: d.platform || "android",
              appVersion: d.app_version || null,
              lastSeen: d.last_seen || 0,
              thisPhone: !!devKey && d.device_key === devKey,
            })),
        },
        409
      );
    }
  }

  await env.STORE.prepare(
    `INSERT INTO devices (id,user_id,name,platform,app_version,device_key,first_seen,last_seen,revoked)
     VALUES (?,?,?,?,?,?,?,?,0)
     ON CONFLICT(id) DO UPDATE SET user_id=excluded.user_id, name=excluded.name,
       app_version=excluded.app_version, device_key=COALESCE(excluded.device_key, devices.device_key),
       last_seen=excluded.last_seen, revoked=0`
  )
    .bind(deviceId, user.id, devName, devPlat, Number(dev.appVersion) || null, devKey, now, now)
    .run();

  const token = ahMakeToken();
  const signKey = ahMakeSignKey();
  await env.STORE.prepare(
    "INSERT INTO sessions (token_hash,user_id,device_id,created,last_seen,expires,revoked,sign_key,sign_key_version) VALUES (?,?,?,?,?,?,0,?,1)"
  )
    .bind(await ahSha256(token + (env.AUTH_SALT || "")), user.id, deviceId, now, now, now + AH_SESSION_TTL_MS, signKey)
    .run();
  // A sign-in is an app open. Old apps (< 66) send no beat and often no /me after it, so it is marked here
  // (2026-10-13: 86 of today's sign-ins were missing from "active today").
  try {
    const v = mhAppVersion(request) || Number(dev.appVersion) || null;
    if (!v || v < AC_FIRST_BEAT_VERSION)
      await acTouchOpen(env, { user_id: user.id, device_id: deviceId },
        { platform: devPlat === "tv" || devPlat === "web" ? devPlat : (mhIsTv(request, null) ? "tv" : "android"), appVersion: v });
  } catch { /* \u09b9\u09bf\u09b8\u09be\u09ac \u09a8\u09be \u09b9\u09b2\u09c7\u0993 \u09b8\u09be\u0987\u09a8-\u0987\u09a8 \u09af\u09be\u09ac\u09c7 */ }

  return ahJson({
    ok: true,
    token,
    // \u09aa\u09cd\u09b0\u09a4\u09bf-\u09b0\u09bf\u0995\u09cb\u09af\u09bc\u09c7\u09b8\u09cd\u099f \u09b8\u09be\u0987\u09a8\u09bf\u0982-\u098f\u09b0 \u099a\u09be\u09ac\u09bf \u2014 \u09b6\u09c1\u09a7\u09c1 \u098f\u0987\u09ac\u09be\u09b0\u0987 \u09af\u09be\u09af\u09bc (HTTPS), \u09ab\u09cb\u09a8 Keystore-\u098f \u09b0\u09be\u0996\u09c7\u0964
    signKey,
    signKeyVersion: 1,
    expiresAt: now + AH_SESSION_TTL_MS,
    user: ahUserOut(env, user),
    entitlement: ahEntOut(ent),
    deviceId,
    isNew: !!extra.isNew,   // true \u09b9\u09b2\u09c7 \u0985\u09cd\u09af\u09be\u09aa "\u09b8\u09cd\u09ac\u09be\u0997\u09a4\u09ae" \u09b8\u09cd\u0995\u09cd\u09b0\u09bf\u09a8 \u09a6\u09c7\u0996\u09be\u09ac\u09c7 (sign-up), \u09a8\u09be\u09b9\u09b2\u09c7 sign-in
    ...extra,
  });
}

/** \u0985\u09cd\u09af\u09be\u09aa \u09af\u09c7 \u099b\u09be\u0981\u099a\u09c7 \u0987\u0989\u099c\u09be\u09b0 \u099a\u09be\u09af\u09bc \u2014 `hasPassword` \u098f\u0996\u09be\u09a8\u09c7\u0987 \u09af\u09cb\u0997 \u09b9\u09b2\u09cb (\u0985\u09cd\u09af\u09be\u09aa \u098f\u099f\u09be \u09a6\u09c7\u0996\u09c7\u0987 \u09ac\u09cb\u099d\u09c7
 *  \u09aa\u09c1\u09b0\u09a8\u09cb \u0987\u0989\u099c\u09be\u09b0\u0995\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a4\u09c7 \u09ac\u09b2\u09a4\u09c7 \u09b9\u09ac\u09c7 \u0995\u09bf \u09a8\u09be)\u0964 */
function ahUserOut(env, user) {
  return {
    id: user.id,
    email: user.email,
    name: user.name,
    familyMode: !!user.family_mode,
    admin: ahIsAdminEmail(env, user.email),   // true \u09b9\u09b2\u09c7\u0987 \u0985\u09cd\u09af\u09be\u09aa\u09c7 \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u098f\u09a8\u09cd\u099f\u09cd\u09b0\u09bf \u09a6\u09c7\u0996\u09be\u09ac\u09c7
    hasPassword: !!user.password_hash,
  };
}

/**
 * \u0985\u09cd\u09af\u09be\u09aa \u0996\u09cb\u09b2\u09be\u09b0 \u099b\u09be\u09aa (admin panel-\u098f\u09b0 \u099c\u09a8\u09cd\u09af), /me \u09a5\u09c7\u0995\u09c7:
 *  \u2022 \u09a1\u09bf\u09ad\u09be\u0987\u09b8\u09c7\u09b0 app_version \u09b9\u09be\u09b2\u09a8\u09be\u0997\u09be\u09a6 \u2014 \u0986\u0997\u09c7 \u09b6\u09c1\u09a7\u09c1 \u09b2\u0997\u0987\u09a8\u09c7 \u09b2\u09c7\u0996\u09be \u09b9\u09a4\u09cb, \u09a4\u09be\u0987 \u0986\u09aa\u09a1\u09c7\u099f \u0995\u09b0\u09be \u09ab\u09cb\u09a8\u0993 \u09aa\u09c1\u09b0\u09a8\u09cb
 *    \u09ad\u09be\u09b0\u09cd\u09b8\u09a8\u09c7 \u09a6\u09c7\u0996\u09be\u09a4\u0964 \u09ac\u09a6\u09b2\u09be\u09b2\u09c7 \u09a4\u09ac\u09c7\u0987 \u09b2\u09c7\u0996\u09be (\u098f\u0995\u099f\u09be read, \u09ac\u09a6\u09b2\u09be\u09b2\u09c7 \u098f\u0995\u099f\u09be write)\u0964
 *  \u2022 beat \u09a8\u09be-\u09aa\u09be\u09a0\u09be\u09a8\u09cb \u0985\u09cd\u09af\u09be\u09aa (< AC_FIRST_BEAT_VERSION) \u09b9\u09b2\u09c7 activity_days-\u098f "\u098f\u0995\u09ac\u09be\u09b0 \u0996\u09c1\u09b2\u09c7\u099b\u09c7"\u0964
 * \u0995\u09cb\u09a8\u09cb\u099f\u09be \u09ac\u09cd\u09af\u09b0\u09cd\u09a5 \u09b9\u09b2\u09c7\u0993 /me-\u09b0 \u0989\u09a4\u09cd\u09a4\u09b0 \u0986\u099f\u0995\u09be\u09af\u09bc \u09a8\u09be\u0964
 */
async function ahNoteOpen(env, request, s) {
  try {
    const v = mhAppVersion(request) || null;
    // The TV app sends the shared code's (phone) number as X-App-Version and its own in X-Client-Version;
    // the device row keeps the TV's own, so the panel's "TV 1.2.6 (9)" is what the TV runs (2026-10-10:
    // it showed "TV build 66").
    const client = Number(request.headers.get("x-client-version") || "0") || null;
    let platform = mhIsTv(request, null) ? "tv" : "android";
    if (s.device_id) {
      const d = await env.STORE.prepare("SELECT platform, app_version FROM devices WHERE id = ?").bind(s.device_id).first();
      if (d) {
        if (d.platform === "tv" || d.platform === "web") platform = d.platform;
        const shown = platform === "tv" && client ? client : v;
        if (shown && Number(d.app_version) !== shown)
          await env.STORE.prepare("UPDATE devices SET app_version = ?, last_seen = ? WHERE id = ?").bind(shown, ahNow(), s.device_id).run();
      }
    }
    if (!v || v < AC_FIRST_BEAT_VERSION) await acTouchOpen(env, s, { platform, appVersion: v });
  } catch {
    /* \u099b\u09be\u09aa \u09a8\u09be \u09aa\u09a1\u09bc\u09b2\u09c7\u0993 \u0985\u09cd\u09af\u09be\u09aa \u099a\u09b2\u09ac\u09c7 */
  }
}

async function ahMe(request, env) {
  const s = await ahSession(env, request);
  if (!s) return ahFail("unauthorized", 401);
  const now = ahNow();
  // 2026-10-25 write-budget fix: every /v1/me rewrote sessions.last_seen even when the
  // same token had been seen minutes ago. Thousands of identical row-writes a day (the
  // row plus its indexes count every time) pushed the free D1 write budget past 100k
  // rows/day and sign-ins started failing with the quota "busy" 503. Only refresh when
  // the stored value is older than 15 minutes (last_seen is ms, like ahNow) — the session row is already in hand from
  // the lookup, so this costs one comparison and no extra query.
  // 2026-11-06 (fix phase): the account is on the paid plan (verified from D1 usage above the
  // free caps), so the 15-minute refresh below - written when identical row-writes were pushing
  // the free write budget into sign-in 503s - relaxes to 60 seconds: at most one write a minute
  // per session keeps the budget shape, and the panel's "last seen" stops lying by up to 15 min.
  if (now - Number(s.last_seen || 0) > 60_000) {
    await env.STORE.prepare("UPDATE sessions SET last_seen = ? WHERE token_hash = ?")
      .bind(now, s.token_hash)
      .run();
  }
  const user = await env.STORE.prepare("SELECT * FROM users WHERE id = ?").bind(s.user_id).first();
  if (!user || user.status !== "active") return ahFail("unauthorized", 401);
  await ahNoteOpen(env, request, s);
  const cfg = await mhConfig(env);
  return ahJson({
    ok: true,
    user: ahUserOut(env, user),
    entitlement: ahEntOut(await ahEntitlement(env, user.id)),
    deviceId: s.device_id,
    notice: cfg.notice || null,
    minAppVersion: mhMinVersion(cfg),
    /* \u0985\u09cd\u09af\u09be\u09aa \u098f\u0987 \u09a6\u09c1\u099f\u09cb \u09a6\u09c7\u0996\u09c7\u0987 \u09ac\u09cb\u099d\u09c7 \u09aa\u09c1\u09b0\u09a8\u09cb \u0987\u0989\u099c\u09be\u09b0\u0995\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a8\u09cb\u09b0 \u09aa\u09b0\u09cd\u09a6\u09be \u09a6\u09c7\u0996\u09be\u09a4\u09c7 \u09b9\u09ac\u09c7
       \u0995\u09bf \u09a8\u09be \u2014 \u09a4\u09be\u0987 \u09a8\u09bf\u09af\u09bc\u09ae \u09ac\u09a6\u09b2\u09be\u09a4\u09c7 \u09a8\u09a4\u09c1\u09a8 APK \u09b2\u09be\u0997\u09c7 \u09a8\u09be, D1-\u09b0 \u098f\u0995\u099f\u09be \u09b8\u09c1\u0987\u099a\u0987 \u09af\u09a5\u09c7\u09b7\u09cd\u099f\u0964 */
    passwordRequired: mhCfgOn(cfg, "password_required"),
    hasPassword: !!user.password_hash,
  });
}

async function ahLogout(request, env) {
  const s = await ahSession(env, request);
  if (!s) return ahFail("unauthorized", 401);
  await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE token_hash = ?")
    .bind(s.token_hash)
    .run();
  return ahJson({ ok: true });
}

async function ahDevices(request, env) {
  const s = await ahSession(env, request);
  if (!s) return ahFail("unauthorized", 401);
  const r = await env.STORE.prepare(
    "SELECT id,name,platform,app_version,first_seen,last_seen FROM devices WHERE user_id = ? AND revoked = 0 ORDER BY last_seen DESC"
  )
    .bind(s.user_id)
    .all();
  const ent = await ahEntitlement(env, s.user_id);
  return ahJson({ ok: true, devices: r.results || [], maxDevices: Number(ent.max_devices ?? 3), current: s.device_id });
}

async function ahRevokeDevice(request, env) {
  const s = await ahSession(env, request);
  if (!s) return ahFail("unauthorized", 401);
  const b = await ahBody(request);
  const id = String(b.deviceId || "");
  if (!id) return ahFail("bad_input", 400);
  await env.STORE.prepare("UPDATE devices SET revoked = 1 WHERE id = ? AND user_id = ?")
    .bind(id, s.user_id)
    .run();
  await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE device_id = ? AND user_id = ?")
    .bind(id, s.user_id)
    .run();
  return ahJson({ ok: true });
}

/**
 * POST /v1/auth/devices/release { email, password, deviceId }
 * =============================================================================
 * \u09b8\u09be\u0987\u09a8-\u0987\u09a8\u09c7\u09b0 \u09aa\u09b0\u09cd\u09a6\u09be \u09a5\u09c7\u0995\u09c7\u0987 \u098f\u0995\u099f\u09be \u09a1\u09bf\u09ad\u09be\u0987\u09b8 \u09b8\u09b0\u09be\u09a8\u09cb\u0964 \u09a6\u09b0\u0995\u09be\u09b0 \u09b9\u09b2\u09cb \u0995\u09be\u09b0\u09a3 "device_limit" \u09aa\u09c7\u09b2\u09c7
 * \u0987\u0989\u099c\u09be\u09b0 \u09ad\u09c7\u09a4\u09b0\u09c7 \u09a2\u09c1\u0995\u09a4\u09c7\u0987 \u09aa\u09be\u09b0\u09c7 \u09a8\u09be \u2014 \u0985\u09a5\u099a \u09a1\u09bf\u09ad\u09be\u0987\u09b8 \u09b8\u09b0\u09be\u09a8\u09cb\u09b0 \u098f\u0995\u09ae\u09be\u09a4\u09cd\u09b0 \u099c\u09be\u09af\u09bc\u0997\u09be \u099b\u09bf\u09b2 \u09ad\u09c7\u09a4\u09b0\u09c7\u09b0
 * \u09b8\u09c7\u099f\u09bf\u0982\u09b8\u0964 \u09ae\u09be\u09b2\u09bf\u0995\u09be\u09a8\u09be\u09b0 \u09aa\u09cd\u09b0\u09ae\u09be\u09a3 = \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7\u09b0 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1, \u09a4\u09be\u0987 \u0995\u09cb\u09a8\u09cb \u09ae\u09c7\u0987\u09b2 \u09b2\u09be\u0997\u09c7 \u09a8\u09be\u0964
 */
async function ahReleaseDevice(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  const pw = String(b.password || "");
  const id = String(b.deviceId || "").slice(0, 64);
  if (!ahEmailOk(email) || !pw || !id) return ahFail("bad_input", 400);

  const key = "release:" + email;
  const g = await ahGuard(env, key, 10, 15 * 60 * 1000, 15 * 60 * 1000);
  if (!g.ok) return ahFail("too_many_attempts", 429, { retryInMs: g.retryInMs });

  const user = await ahUserByEmail(env, email);
  if (!user) return ahFail("no_account", 404);
  if (user.status === "banned") return ahFail("banned", 403);
  if (!user.password_hash) return ahFail("no_password", 409, { next: "set" });
  if (!(await ahPwOk(pw, user.password_hash)))
    return ahFail("bad_password", 401, { left: Math.max(0, g.left ?? 0) });

  await ahGuardClear(env, key);
  await env.STORE.prepare("UPDATE devices SET revoked = 1 WHERE id = ? AND user_id = ?")
    .bind(id, user.id)
    .run();
  await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE device_id = ? AND user_id = ?")
    .bind(id, user.id)
    .run();
  const left = await env.STORE.prepare(
    "SELECT COUNT(*) AS n FROM devices WHERE user_id = ? AND revoked = 0"
  )
    .bind(user.id)
    .first();
  const ent = await ahEntitlement(env, user.id);
  return ahJson({ ok: true, devices: left ? left.n : 0, maxDevices: Number(ent.max_devices ?? 3) });
}

/* ==========================================================================
 * \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u2014 \u0986\u09b8\u09b2 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 (v7, 2026-09-08)
 * ==========================================================================
 * \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u099a\u09be\u0993\u09af\u09bc\u09be: \u0987\u09ae\u09c7\u0987\u09b2 + \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09a6\u09bf\u09af\u09bc\u09c7\u0987 \u09a2\u09cb\u0995\u09be\u0964 \u09ae\u09c7\u0987\u09b2\u09c7\u09b0 \u0995\u09cb\u09a1 \u09b6\u09c1\u09a7\u09c1 \u09a6\u09c1\u0987 \u099c\u09be\u09af\u09bc\u0997\u09be\u09af\u09bc \u2014
 * (\u09e7) \u098f\u0995\u09c7\u09ac\u09be\u09b0\u09c7 \u09a8\u09a4\u09c1\u09a8 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09ac\u09be\u09a8\u09be\u09a8\u09cb\u09b0 \u09b8\u09ae\u09af\u09bc \u0987\u09ae\u09c7\u0987\u09b2\u099f\u09be \u09b8\u09a4\u09cd\u09af\u09bf \u0995\u09bf \u09a8\u09be \u09a6\u09c7\u0996\u09a4\u09c7,
 * (\u09e8) \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ad\u09c1\u09b2\u09c7 \u0997\u09c7\u09b2\u09c7\u0964 \u09aa\u09c1\u09b0\u09a8\u09cb \u09e7\u09ec\u09ef \u099c\u09a8 \u09af\u09c7\u09b9\u09c7\u09a4\u09c1 \u0987\u09ae\u09c7\u0987\u09b2 \u0986\u0997\u09c7\u0987 \u09aa\u09cd\u09b0\u09ae\u09be\u09a3 \u0995\u09b0\u09c7\u099b\u09c7,
 * \u09a4\u09be\u09a6\u09c7\u09b0 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a4\u09c7 **\u098f\u0995\u099f\u09be\u0993 \u09ae\u09c7\u0987\u09b2 \u09af\u09be\u09af\u09bc \u09a8\u09be**\u0964
 *
 * \u09b9\u09cd\u09af\u09be\u09b6: PBKDF2-HMAC-SHA256, \u09e8\u09eb,\u09e6\u09e6\u09e6 \u09b0\u09be\u0989\u09a8\u09cd\u09a1, \u09aa\u09cd\u09b0\u09a4\u09bf \u0987\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u0986\u09b2\u09be\u09a6\u09be salt\u0964
 * \u09b0\u09be\u0989\u09a8\u09cd\u09a1 \u0995\u09ae \u0995\u09c7\u09a8 \u2014 Workers-\u098f\u09b0 CPU \u09b8\u09c0\u09ae\u09be (free plan \u09e7\u09e6ms) \u099b\u09be\u09a1\u09bc\u09be\u09b2\u09c7 \u09b0\u09bf\u0995\u09cb\u09af\u09bc\u09c7\u09b8\u09cd\u099f\u0987 \u09ae\u09b0\u09c7 \u09af\u09be\u09af\u09bc;
 * \u09ae\u09be\u09aa\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09c7: \u09e8\u09ebk \u2248 \u09e9.\u09ebms, \u09e7\u09e6\u09e6k \u2248 \u09e7\u09e9ms (\u09b8\u09c0\u09ae\u09be\u09b0 \u09ac\u09be\u0987\u09b0\u09c7)\u0964 \u09ab\u09b0\u09ae\u09cd\u09af\u09be\u099f\u09c7 \u09b0\u09be\u0989\u09a8\u09cd\u09a1 \u09b2\u09c7\u0996\u09be
 * \u09a5\u09be\u0995\u09c7 (`pbkdf2$sha256$25000$salt$hash`), \u09a4\u09be\u0987 \u09ad\u09ac\u09bf\u09b7\u09cd\u09af\u09a4\u09c7 \u09ac\u09be\u09a1\u09bc\u09be\u09b2\u09c7 \u09aa\u09c1\u09b0\u09a8\u09cb \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1\u0993 \u099a\u09b2\u09ac\u09c7\u0964
 */
const AH_PW_ITERS = 25000;
const AH_PW_MIN = 6;
const AH_PW_MAX = 200;

/** \u09ab\u09cb\u09a8\u09c7\u09b0 \u09aa\u09b0\u09cd\u09a6\u09be\u09af\u09bc \u09af\u09c7 \u09a8\u09bf\u09af\u09bc\u09ae\u0997\u09c1\u09b2\u09cb \u099f\u09bf\u0995 \u09aa\u09a1\u09bc\u09c7, \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0\u09c7\u0993 \u09a0\u09bf\u0995 \u09b8\u09c7\u0997\u09c1\u09b2\u09cb\u0987 \u2014 \u09a8\u0987\u09b2\u09c7 \u09a6\u09c1\u0987 \u099c\u09be\u09af\u09bc\u0997\u09be\u09af\u09bc \u09a6\u09c1\u0987 \u09b8\u09a4\u09cd\u09af\u0964 */
function ahPwFails(pw) {
  const s = typeof pw === "string" ? pw : "";
  const f = [];
  if (s.length < AH_PW_MIN) f.push("length");
  if (s.length > AH_PW_MAX) f.push("too_long");
  if (!/[A-Z]/.test(s)) f.push("upper");
  if (!/[a-z]/.test(s)) f.push("lower");
  if (!/[0-9]/.test(s)) f.push("digit");
  if (!/[^A-Za-z0-9]/.test(s)) f.push("symbol");
  if (/\s/.test(s)) f.push("space");
  return f;
}

function ahHex(u8) {
  return [...u8].map((b) => b.toString(16).padStart(2, "0")).join("");
}
function ahUnhex(h) {
  const out = new Uint8Array(h.length / 2);
  for (let i = 0; i < out.length; i++) out[i] = parseInt(h.slice(i * 2, i * 2 + 2), 16);
  return out;
}

async function ahPwHash(password, saltHex = null, iters = AH_PW_ITERS) {
  const salt = saltHex ? ahUnhex(saltHex) : crypto.getRandomValues(new Uint8Array(16));
  const key = await crypto.subtle.importKey(
    "raw", new TextEncoder().encode(password), "PBKDF2", false, ["deriveBits"]
  );
  const bits = await crypto.subtle.deriveBits(
    { name: "PBKDF2", hash: "SHA-256", salt, iterations: iters }, key, 256
  );
  return `pbkdf2$sha256$${iters}$${ahHex(salt)}$${ahHex(new Uint8Array(bits))}`;
}

async function ahPwOk(password, stored) {
  if (typeof stored !== "string") return false;
  const parts = stored.split("$");
  if (parts.length !== 5 || parts[0] !== "pbkdf2" || parts[1] !== "sha256") return false;
  const iters = Number(parts[2]);
  if (!Number.isFinite(iters) || iters < 1000 || iters > 600000) return false;
  const again = await ahPwHash(password, parts[3], iters);
  return ahEq(again.split("$")[4], parts[4]);
}

/**
 * \u09b2\u09be\u0997\u09be\u09ae \u2014 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u0985\u09a8\u09c1\u09ae\u09be\u09a8 \u0995\u09b0\u09c7 \u09ac\u09c7\u09b0 \u0995\u09b0\u09be \u09a0\u09c7\u0995\u09be\u09af\u09bc\u0964
 * \u099f\u09c7\u09ac\u09bf\u09b2\u099f\u09be \u09a8\u09bf\u099c\u09c7\u0987 \u09a4\u09c8\u09b0\u09bf \u09b9\u09af\u09bc\u09c7 \u09af\u09be\u09af\u09bc, \u09a4\u09be\u0987 \u0986\u09b2\u09be\u09a6\u09be migration \u099a\u09be\u09b2\u09be\u09a8\u09cb\u09b0 \u0985\u09aa\u09c7\u0995\u09cd\u09b7\u09be \u0995\u09b0\u09a4\u09c7 \u09b9\u09af\u09bc \u09a8\u09be
 * (\u09b0\u09c7\u0995\u09b0\u09cd\u09a1\u09c7\u09b0 \u099c\u09a8\u09cd\u09af `migrations/0003_passwords.sql`-\u098f\u0993 \u098f\u0995\u0987 SQL \u09b2\u09c7\u0996\u09be \u0986\u099b\u09c7)\u0964
 */
const AH_READY = new WeakSet();

async function ahEnsure(env) {
  await env.STORE.prepare(
    `CREATE TABLE IF NOT EXISTS pw_guard (
       k TEXT PRIMARY KEY, n INTEGER NOT NULL DEFAULT 0,
       first INTEGER NOT NULL, last INTEGER NOT NULL, until INTEGER NOT NULL DEFAULT 0)`
  ).run();

  /**
   * v8-\u098f\u09b0 \u09a6\u09c1\u099f\u09cb \u0995\u09b2\u09be\u09ae\u0964 `migrations/0004_devices_and_grants.sql`-\u098f \u098f\u0995\u0987 SQL \u0986\u099b\u09c7 \u0986\u09b0
   * \u09b2\u09be\u0987\u09ad\u09c7 \u099a\u09be\u09b2\u09be\u09a8\u09cb\u0993 \u09b9\u09af\u09bc\u09c7\u099b\u09c7; \u098f\u0996\u09be\u09a8\u0995\u09be\u09b0 \u0995\u09cb\u09a1\u099f\u09be \u09b6\u09c1\u09a7\u09c1 \u099c\u09be\u09b2 \u2014 \u09a8\u09a4\u09c1\u09a8 \u0995\u09cb\u09a8\u09cb D1-\u098f (\u09ac\u09be \u099f\u09c7\u09b8\u09cd\u099f\u09c7)
   * worker \u098f\u0995\u09be \u09a6\u09be\u0981\u09a1\u09bc\u09bf\u09af\u09bc\u09c7 \u09af\u09c7\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7\u0964 \u09aa\u09cd\u09b0\u09a4\u09bf isolate-\u098f \u098f\u0995\u09ac\u09be\u09b0\u0987 \u099a\u09b2\u09c7\u0964
   */
  if (AH_READY.has(env.STORE)) return;
  for (const sql of [
    "ALTER TABLE devices ADD COLUMN device_key TEXT",
    "ALTER TABLE users ADD COLUMN otp_exempt INTEGER NOT NULL DEFAULT 0",
    // Protection round 1 (2026-10-13): \u09aa\u09cd\u09b0\u09a4\u09bf \u09b8\u09c7\u09b6\u09a8\u09c7\u09b0 \u09a8\u09bf\u099c\u09b8\u09cd\u09ac HMAC \u099a\u09be\u09ac\u09bf, \u09af\u09be \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0
    // \u09b8\u09be\u0987\u09a8-\u0987\u09a8\u09c7 \u098f\u0995\u09ac\u09be\u09b0 \u09a6\u09c7\u09af\u09bc \u0986\u09b0 \u09ab\u09cb\u09a8\u09c7 Keystore-\u098f \u09a5\u09be\u0995\u09c7\u0964 \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be \u09b0\u09bf\u0995\u09cb\u09af\u09bc\u09c7\u09b8\u09cd\u099f \u098f\u0987 \u099a\u09be\u09ac\u09bf \u09a6\u09bf\u09af\u09bc\u09c7
    // \u09b8\u09be\u0987\u09a8 \u0995\u09b0\u09be \u09b9\u09af\u09bc (X-MH-Sig), \u09a4\u09be\u0987 \u09b6\u09c1\u09a7\u09c1 \u099f\u09cb\u0995\u09c7\u09a8 \u099a\u09c1\u09b0\u09bf \u0995\u09b0\u09c7 \u09b8\u09cd\u0995\u09cd\u09b0\u09bf\u09aa\u09cd\u099f \u09a6\u09bf\u09af\u09bc\u09c7 \u09b0\u09bf\u09aa\u09cd\u09b2\u09c7 \u0995\u09b0\u09be \u09af\u09be\u09af\u09bc \u09a8\u09be\u0964
    // version \u09b0\u09be\u0996\u09be \u09b9\u09b2\u09cb \u09af\u09be\u09a4\u09c7 \u09ad\u09ac\u09bf\u09b7\u09cd\u09af\u09a4\u09c7 \u099a\u09be\u09ac\u09bf\u09b0 \u09b8\u09cd\u0995\u09bf\u09ae \u0998\u09c1\u09b0\u09be\u09a8\u09cb \u09af\u09be\u09af\u09bc\u0964
    "ALTER TABLE sessions ADD COLUMN sign_key TEXT",
    "ALTER TABLE sessions ADD COLUMN sign_key_version INTEGER NOT NULL DEFAULT 1",
  ]) {
    try {
      await env.STORE.prepare(sql).run();
    } catch {
      /* \u0995\u09b2\u09be\u09ae\u099f\u09be \u0986\u0997\u09c7\u0987 \u0986\u099b\u09c7 \u2014 \u098f\u099f\u09be\u0987 \u09b8\u09cd\u09ac\u09be\u09ad\u09be\u09ac\u09bf\u0995 \u0985\u09ac\u09b8\u09cd\u09a5\u09be */
    }
  }
  AH_READY.add(env.STORE);
}

/** [key] \u0997\u09a4 [windowMs]-\u098f [limit] \u09ac\u09be\u09b0 \u09b9\u09b2\u09c7 [lockMs] \u09b8\u09ae\u09af\u09bc\u09c7\u09b0 \u099c\u09a8\u09cd\u09af \u09ac\u09a8\u09cd\u09a7\u0964 */
async function ahGuard(env, key, limit, windowMs, lockMs) {
  const now = ahNow();
  const row = await env.STORE.prepare("SELECT * FROM pw_guard WHERE k = ?").bind(key).first();
  if (row && row.until > now) return { ok: false, retryInMs: row.until - now };
  const fresh = !row || now - row.first > windowMs;
  const n = fresh ? 1 : row.n + 1;
  const first = fresh ? now : row.first;
  const until = n >= limit ? now + lockMs : 0;
  await env.STORE.prepare(
    `INSERT INTO pw_guard (k,n,first,last,until) VALUES (?,?,?,?,?)
     ON CONFLICT(k) DO UPDATE SET n=excluded.n, first=excluded.first, last=excluded.last, until=excluded.until`
  ).bind(key, n, first, now, until).run();
  if (until) return { ok: false, retryInMs: lockMs };
  return { ok: true, left: limit - n };
}

const ahGuardClear = (env, key) =>
  env.STORE.prepare("DELETE FROM pw_guard WHERE k = ?").bind(key).run();

/**
 * POST /v1/auth/start  { email }
 * \u098f\u0995 \u09aa\u09b0\u09cd\u09a6\u09be, \u098f\u0995 \u0987\u09ae\u09c7\u0987\u09b2 \u2014 \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0\u0987 \u09ac\u09b2\u09c7 \u09a6\u09c7\u09af\u09bc \u098f\u09b0\u09aa\u09b0 \u0995\u09c0 \u099a\u09be\u0987\u09a4\u09c7 \u09b9\u09ac\u09c7:
 *   next = "create"   \u2192 \u09a8\u09a4\u09c1\u09a8 \u0987\u09ae\u09c7\u0987\u09b2: \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 + \u0995\u09a8\u09ab\u09be\u09b0\u09cd\u09ae, \u09a4\u09be\u09b0\u09aa\u09b0 \u0987\u09ae\u09c7\u0987\u09b2\u09c7\u09b0 \u0995\u09cb\u09a1
 *   next = "password" \u2192 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u0986\u099b\u09c7: \u09b6\u09c1\u09a7\u09c1 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 (\u0995\u09a8\u09ab\u09be\u09b0\u09cd\u09ae \u09a8\u09af\u09bc, \u0995\u09cb\u09a8\u09cb \u09ae\u09c7\u0987\u09b2 \u09a8\u09af\u09bc)
 *   next = "set"      \u2192 \u09aa\u09c1\u09b0\u09a8\u09cb \u0987\u0989\u099c\u09be\u09b0, \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09a8\u09c7\u0987: \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 + \u0995\u09a8\u09ab\u09be\u09b0\u09cd\u09ae, **\u09ae\u09c7\u0987\u09b2 \u099b\u09be\u09a1\u09bc\u09be\u0987**
 * \u09a4\u09be\u0987 \u0985\u09cd\u09af\u09be\u09aa\u09c7 Sign Up / Sign In \u0986\u09b2\u09be\u09a6\u09be \u09ac\u09cb\u09a4\u09be\u09ae\u09c7\u09b0 \u09a6\u09b0\u0995\u09be\u09b0 \u09a8\u09c7\u0987\u0964
 */
async function ahStart(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  if (!ahEmailOk(email)) return ahFail("bad_email", 400);
  if (ahDomainBlocked(email)) return ahFail("disposable_email", 400);
  { const tf = await ahTypoFail(env, email); if (tf) return tf; }

  const ip = request.headers.get("cf-connecting-ip") || "noip";
  const g = await ahGuard(env, "start:" + ip, 120, 60 * 60 * 1000, 10 * 60 * 1000);
  if (!g.ok) return ahFail("rate_limited", 429, { retryInMs: g.retryInMs });

  const cfg = await mhConfig(env);
  const user = await ahUserByEmail(env, email);
  if (mhCfgOn(cfg, "maintenance") && !ahIsAdminEmail(env, email))
    return ahFail("maintenance", 503, { message: cfg.notice || null });
  if (user && user.status === "banned") return ahFail("banned", 403);
  if (!user && !mhCfgOn(cfg, "signups_open"))
    return ahSignupsClosed(cfg);

  /* \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a8\u09cb\u09b0 \u0986\u0997\u09c7\u0987 \u09af\u09a6\u09bf \u0995\u09c7\u0989 \u09b8\u09be\u0987\u09a8-\u0986\u09aa \u099b\u09c7\u09a1\u09bc\u09c7 \u099a\u09b2\u09c7 \u09af\u09be\u09af\u09bc, \u09a4\u09be\u09b0 \u09b8\u09be\u09b0\u09bf \u09a5\u09c7\u0995\u09c7 \u09af\u09be\u09af\u09bc
     (email_verified = 0)\u0964 \u09b8\u09c7\u099f\u09be \"\u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u0986\u099b\u09c7\" \u09a8\u09af\u09bc \u2014 \u09b8\u09c7 \u0986\u09ac\u09be\u09b0 \u09a8\u09a4\u09c1\u09a8 \u0995\u09b0\u09c7 \u09b6\u09c1\u09b0\u09c1 \u0995\u09b0\u09ac\u09c7\u0964 */
  /* \u0987\u09ae\u09c7\u0987\u09b2 \u098f\u0996\u09a8\u09cb \u09aa\u09cd\u09b0\u09ae\u09be\u09a3 \u09b9\u09af\u09bc\u09a8\u09bf \u2014 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u099f\u09be \u0985\u09b0\u09cd\u09a7\u09c7\u0995 \u09a4\u09c8\u09b0\u09bf\u0964 \u09a4\u09be\u0995\u09c7 "\u0986\u099b\u09c7" \u09ac\u09b2\u09be \u09af\u09be\u09ac\u09c7 \u09a8\u09be,
     \u09a8\u0987\u09b2\u09c7 \u0985\u09a8\u09cd\u09af\u09c7\u09b0 \u0987\u09ae\u09c7\u0987\u09b2 \u09a6\u09bf\u09af\u09bc\u09c7 \u09b8\u09be\u0987\u09a8-\u0986\u09aa \u09b6\u09c1\u09b0\u09c1 \u0995\u09b0\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09bf\u09af\u09bc\u09c7\u0987 \u09a2\u09c1\u0995\u09c7 \u09aa\u09a1\u09bc\u09be \u09af\u09c7\u09a4\u0964 */
  const halfDone = !!user && !user.email_verified;
  const exists = !!user && !halfDone;
  const hasPassword = !!(user && user.password_hash);
  const next = !exists ? "create" : hasPassword ? "password" : "set";
  return ahJson({ ok: true, exists, hasPassword, next, email });
}

/**
 * POST /v1/auth/password/signup  { email, password }
 * \u0987\u09ae\u09c7\u0987\u09b2\u099f\u09be \u09b8\u09a4\u09cd\u09af\u09bf \u0995\u09bf \u09a8\u09be \u2014 \u09b8\u09c7\u099f\u09be \u09aa\u09cd\u09b0\u09ae\u09be\u09a3\u09c7\u09b0 \u099c\u09a8\u09cd\u09af \u098f\u0995\u099f\u09be\u0987 \u0995\u09cb\u09a1 \u09af\u09be\u09af\u09bc\u0964 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u098f\u0996\u09a8\u0987
 * \u09b8\u0982\u09b0\u0995\u09cd\u09b7\u09bf\u09a4 \u09b9\u09af\u09bc \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f `email_verified = 0`; \u0995\u09cb\u09a1 \u09ae\u09bf\u09b2\u09b2\u09c7\u0987 (`/v1/auth/verify`)
 * \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09aa\u09c2\u09b0\u09cd\u09a3 \u09b9\u09af\u09bc \u0986\u09b0 \u09b8\u09c7\u09b6\u09a8 \u0986\u09b8\u09c7\u0964
 */
async function ahPwSignup(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  const pw = String(b.password || "");
  if (!ahEmailOk(email)) return ahFail("bad_email", 400);
  if (ahDomainBlocked(email)) return ahFail("disposable_email", 400);
  { const tf = await ahTypoFail(env, email); if (tf) return tf; }
  const bad = ahPwFails(pw);
  if (bad.length) return ahFail("weak_password", 400, { rules: bad });

  const cfg = await mhConfig(env);
  if (mhCfgOn(cfg, "maintenance") && !ahIsAdminEmail(env, email))
    return ahFail("maintenance", 503, { message: cfg.notice || null });

  const now = ahNow();
  const ip = request.headers.get("cf-connecting-ip") || null;
  let user = await ahUserByEmail(env, email);
  if (user && user.email_verified)
    return ahFail("email_taken", 409);          // \u0985\u09cd\u09af\u09be\u09aa \u098f\u0995\u0987 \u09aa\u09b0\u09cd\u09a6\u09be\u09af\u09bc "\u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09a6\u09bf\u09a8"-\u098f \u09a8\u09bf\u09af\u09bc\u09c7 \u09af\u09be\u09ac\u09c7
  if (!mhCfgOn(cfg, "signups_open")) return ahSignupsClosed(cfg);

  /* \u09ae\u09c7\u0987\u09b2\u09c7\u09b0 \u09b2\u09be\u0997\u09be\u09ae \u2014 request-code-\u098f\u09b0 \u09b9\u09bf\u09b8\u09be\u09ac\u0987 \u09ae\u09be\u09a8\u09be \u09b9\u09af\u09bc, \u09a8\u0987\u09b2\u09c7 \u09b8\u09be\u0987\u09a8-\u0986\u09aa \u09a6\u09bf\u09af\u09bc\u09c7 \u0995\u09cb\u099f\u09be \u09b6\u09c7\u09b7 \u0995\u09b0\u09be \u09af\u09c7\u09a4 */
  await ahEnsureStatusCol(env);   // the per-email limits read `status` (PR #64)
  const recent = await env.STORE.prepare(
    "SELECT COUNT(*) AS n, MAX(created) AS last FROM auth_codes WHERE email = ? AND created > ? AND status = 'sent'"
  ).bind(email, now - 60 * 60 * 1000).first();
  if (recent && recent.last && now - recent.last < ahResendWait(recent.n))
    return ahFail("too_soon", 429, { retryInMs: ahResendWait(recent.n) - (now - recent.last) });
  if (recent && recent.n >= AH_HOURLY_LIMIT) {
    const wait = Math.max(60_000, (recent.last || now) + 60 * 60 * 1000 - now);
    return ahFail("rate_limited", 429, { retryAfterMs: wait, retryInMs: wait, retryAtMs: now + wait });
  }

  const hash = await ahPwHash(pw);
  if (user) {
    await env.STORE.prepare("UPDATE users SET password_hash = ?, last_seen = ? WHERE id = ?")
      .bind(hash, now, user.id).run();
  } else {
    await env.STORE.prepare(
      "INSERT INTO users (id,email,email_verified,auth_provider,password_hash,country,created,last_seen) VALUES (?,?,0,'email',?,?,?,?)"
    ).bind(ahUuid(), email, hash, request.headers.get("cf-ipcountry") || null, now, now).run();
  }

  const code = ahMakeCode();
  await ahEnsureStatusCol(env);
  const codeId = ahUuid();
  await env.STORE.prepare(
    "INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires,status) VALUES (?,?,?,'login',?,?,?,'failed')"
  ).bind(codeId, email, await ahSha256(code + (env.AUTH_SALT || "")), ip, now, now + AH_CODE_TTL_MS).run();

  const sent = await ahSendCode(env, email, code);
  if (!sent.ok) return ahMailFail(sent);
  await ahMarkCodeSent(env, codeId);
  return ahJson({ ok: true, expiresInMs: AH_CODE_TTL_MS, next: "code" });
}

/** POST /v1/auth/password/login  { email, password, device } \u2014 \u0995\u09cb\u09a8\u09cb \u09ae\u09c7\u0987\u09b2 \u09a8\u09af\u09bc\u0964 */
async function ahPwLogin(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  const pw = String(b.password || "");
  if (!ahEmailOk(email) || !pw) return ahFail("bad_input", 400);

  const key = "login:" + email;
  const g = await ahGuard(env, key, 10, 15 * 60 * 1000, 15 * 60 * 1000);
  if (!g.ok) return ahFail("too_many_attempts", 429, { retryInMs: g.retryInMs });

  const user = await ahUserByEmail(env, email);
  if (!user) return ahFail("no_account", 404);
  if (user.status === "banned") return ahFail("banned", 403);
  if (!user.password_hash) return ahFail("no_password", 409, { next: "set" });
  /* \u09b8\u09be\u0987\u09a8-\u0986\u09aa\u09c7\u09b0 \u0995\u09cb\u09a1\u099f\u09be \u0995\u0996\u09a8\u09cb \u09a6\u09c7\u09af\u09bc\u09a8\u09bf \u2014 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09a5\u09be\u0995\u09b2\u09c7\u0993 \u0987\u09ae\u09c7\u0987\u09b2 \u09aa\u09cd\u09b0\u09ae\u09be\u09a3 \u09b9\u09af\u09bc\u09a8\u09bf, \u09a4\u09be\u0987 \u09a2\u09cb\u0995\u09be \u09a8\u09af\u09bc */
  if (!user.email_verified) return ahFail("otp_required", 403, { next: "create" });
  if (!(await ahPwOk(pw, user.password_hash)))
    return ahFail("bad_password", 401, { left: Math.max(0, (g.left ?? 0)) });

  await ahGuardClear(env, key);
  await env.STORE.prepare("UPDATE users SET last_seen = ?, email_verified = 1 WHERE id = ?")
    .bind(ahNow(), user.id).run();
  return ahIssueSession(request, env, user, b.device || {});
}

/**
 * POST /v1/auth/password/set
 * \u09a6\u09c1\u099f\u09cb \u09aa\u09a5:
 *   \u0995) \u09b8\u09c7\u09b6\u09a8 \u0986\u099b\u09c7 (\u0985\u09cd\u09af\u09be\u09aa\u09c7 \u09a2\u09cb\u0995\u09be \u0986\u099b\u09c7) \u2014 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a8\u09cb/\u09ac\u09a6\u09b2\u09be\u09a8\u09cb\u0964 \u0986\u0997\u09c7\u09b0 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1
 *      \u09a5\u09be\u0995\u09b2\u09c7 `current` \u09b2\u09be\u0997\u09ac\u09c7, \u09a8\u0987\u09b2\u09c7 \u09af\u09c7 \u09ab\u09cb\u09a8\u099f\u09be \u09b9\u09be\u09a4\u09c7 \u0986\u099b\u09c7 \u09b8\u09c7\u099f\u09be\u0987 \u09aa\u09cd\u09b0\u09ae\u09be\u09a3\u0964
 *   \u0996) \u09b8\u09c7\u09b6\u09a8 \u09a8\u09c7\u0987, \u09aa\u09c1\u09b0\u09a8\u09cb \u0987\u0989\u099c\u09be\u09b0 (\u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09a8\u09c7\u0987, \u0987\u09ae\u09c7\u0987\u09b2 \u0986\u0997\u09c7\u0987 \u09aa\u09cd\u09b0\u09ae\u09be\u09a3\u09bf\u09a4) \u2014 **\u09ae\u09c7\u0987\u09b2 \u099b\u09be\u09a1\u09bc\u09be\u0987**
 *      \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7, \u09a4\u09ac\u09c7 \u09b6\u09c1\u09a7\u09c1 \u09a8\u09bf\u099c\u09c7\u09b0 \u099a\u09c7\u09a8\u09be \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7 (\u0990 \u0987\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u09a8\u09be\u09ae\u09c7 \u0986\u0997\u09c7
 *      \u09a8\u09bf\u09ac\u09a8\u09cd\u09a7\u09bf\u09a4 device id)\u0964 \u0985\u099a\u09c7\u09a8\u09be \u09ab\u09cb\u09a8 \u09b9\u09b2\u09c7 `otp_required` \u2014 \u0995\u09be\u09b0\u09a3 \u09a8\u0987\u09b2\u09c7 \u0995\u09c7\u0989 \u09b6\u09c1\u09a7\u09c1
 *      \u0987\u09ae\u09c7\u0987\u09b2 \u099c\u09be\u09a8\u09b2\u09c7\u0987 \u0985\u09a8\u09cd\u09af\u09c7\u09b0 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09a6\u0996\u09b2 \u0995\u09b0\u09c7 \u09ab\u09c7\u09b2\u09a4\u0964 \u09ae\u09be\u09b2\u09bf\u0995 \u099a\u09be\u0987\u09b2\u09c7
 *      `app_config.legacy_open_set = 1` \u09a6\u09bf\u09b2\u09c7 \u099a\u09c7\u09a8\u09be-\u09ab\u09cb\u09a8\u09c7\u09b0 \u09b6\u09b0\u09cd\u09a4\u099f\u09be\u0993 \u0989\u09a0\u09c7 \u09af\u09be\u09af\u09bc\u0964
 */
async function ahPwSet(request, env) {
  const b = await ahBody(request);
  const pw = String(b.password || "");
  const bad = ahPwFails(pw);
  if (bad.length) return ahFail("weak_password", 400, { rules: bad });

  const s = await ahSession(env, request);
  if (s) {
    const user = await env.STORE.prepare("SELECT * FROM users WHERE id = ?").bind(s.user_id).first();
    if (!user || user.status !== "active") return ahFail("unauthorized", 401);
    if (user.password_hash) {
      const cur = String(b.current || "");
      if (!cur || !(await ahPwOk(cur, user.password_hash))) return ahFail("bad_password", 401);
    }
    await env.STORE.prepare("UPDATE users SET password_hash = ?, email_verified = 1 WHERE id = ?")
      .bind(await ahPwHash(pw), user.id).run();
    return ahJson({ ok: true, hasPassword: true });
  }

  const email = ahNormEmail(b.email);
  if (!ahEmailOk(email)) return ahFail("bad_email", 400);
  const key = "set:" + email;
  const g = await ahGuard(env, key, 10, 60 * 60 * 1000, 60 * 60 * 1000);
  if (!g.ok) return ahFail("too_many_attempts", 429, { retryInMs: g.retryInMs });

  const user = await ahUserByEmail(env, email);
  if (!user) return ahFail("no_account", 404, { next: "create" });
  if (user.status === "banned") return ahFail("banned", 403);
  if (user.password_hash) return ahFail("has_password", 409, { next: "password" });
  if (!user.email_verified) return ahFail("otp_required", 403, { next: "code" });

  const cfg = await mhConfig(env);
  /**
   * \u0985\u099a\u09c7\u09a8\u09be \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a8\u09cb \u2014 \u09a4\u09bf\u09a8\u099f\u09c7 \u09aa\u09a5\u09c7 \u0996\u09cb\u09b2\u09c7 (v8):
   *   \u09e7. \u098f\u0987 \u09ab\u09cb\u09a8\u099f\u09be \u0990 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7\u09b0 \u099a\u09c7\u09a8\u09be \u09ab\u09cb\u09a8 (device id \u09ac\u09be \u09b8\u09cd\u09a5\u09be\u09af\u09bc\u09c0 device key \u09ae\u09c7\u09b2\u09c7),
   *   \u09e8. \u0987\u09ae\u09c7\u0987\u09b2\u09c7\u09b0 \u09ec \u09a1\u09bf\u099c\u09bf\u099f\u09c7\u09b0 \u0995\u09cb\u09a1 \u09a6\u09c7\u0993\u09af\u09bc\u09be \u0986\u099b\u09c7 (purpose = "set"),
   *   \u09e9. \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u0990 \u0987\u0989\u099c\u09be\u09b0\u0995\u09c7 \u099b\u09be\u09a1\u09bc \u09a6\u09bf\u09af\u09bc\u09c7\u099b\u09c7\u09a8 (`users.otp_exempt = 1`) \u09ac\u09be \u09ae\u09be\u09b2\u09bf\u0995
   *      `app_config.legacy_open_set = 1` \u0995\u09b0\u09c7 \u09b8\u09ac\u09be\u09b0 \u099c\u09a8\u09cd\u09af\u0987 \u0996\u09c1\u09b2\u09c7 \u09a6\u09bf\u09af\u09bc\u09c7\u099b\u09c7\u09a8\u0964
   * \u0995\u09cb\u09a8\u09cb\u099f\u09be\u0987 \u09a8\u09be \u09b9\u09b2\u09c7 `otp_required` \u2014 \u09a8\u0987\u09b2\u09c7 \u09b6\u09c1\u09a7\u09c1 \u0987\u09ae\u09c7\u0987\u09b2 \u099c\u09be\u09a8\u09b2\u09c7\u0987 \u0985\u09a8\u09cd\u09af\u09c7\u09b0 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f
   * \u09a6\u0996\u09b2 \u0995\u09b0\u09be \u09af\u09c7\u09a4\u0964 \u0985\u09cd\u09af\u09be\u09aa \u098f\u0987 \u0989\u09a4\u09cd\u09a4\u09b0\u099f\u09be \u09aa\u09c7\u09af\u09bc\u09c7 \u0995\u09cb\u09a1\u09c7\u09b0 \u09aa\u09be\u09a4\u09be \u09a6\u09c7\u0996\u09be\u09af\u09bc (\u0986\u09b2\u09be\u09a6\u09be \u09a7\u09be\u09aa, \u098f\u0995\u0987 \u09aa\u09be\u09a4\u09be\u09af\u09bc \u09a8\u09af\u09bc)\u0964
   */
  const openSet = mhCfgOn(cfg, "legacy_open_set") || !!Number(user.otp_exempt || 0);
  if (!openSet) {
    const devId = String((b.device && b.device.id) || b.deviceId || "").slice(0, 64);
    const devKey = String((b.device && b.device.key) || b.deviceKey || "").slice(0, 80);
    let known = devId
      ? await env.STORE.prepare(
          "SELECT id FROM devices WHERE id = ? AND user_id = ? AND revoked = 0"
        ).bind(devId, user.id).first()
      : null;
    if (!known && devKey)
      known = await env.STORE.prepare(
        "SELECT id FROM devices WHERE device_key = ? AND user_id = ? AND revoked = 0"
      ).bind(devKey, user.id).first();

    if (!known) {
      const code = String(b.code || "").trim();
      if (!/^\d{6}$/.test(code)) return ahFail("otp_required", 403, { next: "code" });
      const m = await ahMatchCode(env, email, code, ["set"]);
      if (m.fail) return m.fail;
    }
  }

  await ahGuardClear(env, key);
  await env.STORE.prepare("UPDATE users SET password_hash = ?, last_seen = ? WHERE id = ?")
    .bind(await ahPwHash(pw), ahNow(), user.id).run();
  const fresh = await ahUserByEmail(env, email);
  return ahIssueSession(request, env, fresh, b.device || {});
}

/**
 * POST /v1/auth/password/set/code { email }
 * =============================================================================
 * \u09aa\u09c1\u09b0\u09a8\u09cb \u0987\u0989\u099c\u09be\u09b0 \u0985\u099a\u09c7\u09a8\u09be \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09be\u09a4\u09c7 \u099a\u09be\u0987\u09b2\u09c7 \u098f\u0987 \u0995\u09cb\u09a1\u099f\u09be \u09b2\u09be\u0997\u09c7\u0964 \u0986\u09b2\u09be\u09a6\u09be \u09b0\u09c1\u099f
 * \u0995\u09be\u09b0\u09a3 \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u099a\u09be\u0993\u09af\u09bc\u09be \u09a7\u09be\u09aa\u0997\u09c1\u09b2\u09cb \u09b8\u09be\u0987\u09a8-\u0986\u09aa\u09c7\u09b0 \u09ae\u09a4\u09cb: **\u0986\u0997\u09c7 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1, \u09a4\u09be\u09b0\u09aa\u09b0 \u0995\u09cb\u09a1** \u2014
 * \u09a4\u09be\u0987 \u0995\u09cb\u09a1\u099f\u09be \u09a4\u0996\u09a8\u0987 \u09aa\u09be\u09a0\u09be\u09a8\u09cb \u09b9\u09af\u09bc \u09af\u0996\u09a8 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09b2\u09c7\u0996\u09be \u09b6\u09c7\u09b7, \u0986\u0997\u09c7 \u09a8\u09af\u09bc (\u09ae\u09c7\u0987\u09b2 \u09ac\u09be\u0981\u099a\u09c7)\u0964
 * purpose = "set", \u09a4\u09be\u0987 \u098f\u0987 \u0995\u09cb\u09a1 \u09a6\u09bf\u09af\u09bc\u09c7 \u0985\u09a8\u09cd\u09af \u0995\u09bf\u099b\u09c1 \u0995\u09b0\u09be \u09af\u09be\u09af\u09bc \u09a8\u09be\u0964
 */
async function ahPwSetCode(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  if (!ahEmailOk(email)) return ahFail("bad_email", 400);
  const now = ahNow();

  const user = await ahUserByEmail(env, email);
  if (!user) return ahFail("no_account", 404, { next: "create" });
  if (user.status === "banned") return ahFail("banned", 403);
  if (user.password_hash) return ahFail("has_password", 409, { next: "password" });
  if (!user.email_verified) return ahFail("otp_required", 403, { next: "create" });

  await ahEnsureStatusCol(env);   // the per-email limits read `status` (PR #64)
  const recent = await env.STORE.prepare(
    "SELECT COUNT(*) AS n, MAX(created) AS last FROM auth_codes WHERE email = ? AND created > ? AND status = 'sent'"
  ).bind(email, now - 60 * 60 * 1000).first();
  if (recent && recent.last && now - recent.last < ahResendWait(recent.n))
    return ahFail("too_soon", 429, { retryInMs: ahResendWait(recent.n) - (now - recent.last) });
  if (recent && recent.n >= AH_HOURLY_LIMIT) {
    const wait = Math.max(60_000, (recent.last || now) + 60 * 60 * 1000 - now);
    return ahFail("rate_limited", 429, { retryAfterMs: wait, retryInMs: wait, retryAtMs: now + wait });
  }

  const code = ahMakeCode();
  await ahEnsureStatusCol(env);
  const codeId = ahUuid();
  await env.STORE.prepare(
    "INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires,status) VALUES (?,?,?,'set',?,?,?,'failed')"
  ).bind(
    codeId, email, await ahSha256(code + (env.AUTH_SALT || "")),
    request.headers.get("cf-connecting-ip") || null, now, now + AH_CODE_TTL_MS
  ).run();
  const sent = await ahSendCode(env, email, code, "set");
  if (!sent.ok) return ahMailFail(sent);
  await ahMarkCodeSent(env, codeId);
  return ahJson({ ok: true, expiresInMs: AH_CODE_TTL_MS, next: "code" });
}

/** POST /v1/auth/password/forgot { email } \u2014 \u098f\u0995\u099f\u09be\u0987 \u0995\u09cb\u09a1, \u09a4\u09be\u09b0\u09aa\u09b0 \u09a8\u09a4\u09c1\u09a8 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1\u0964 */
async function ahPwForgot(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  if (!ahEmailOk(email)) return ahFail("bad_email", 400);
  const now = ahNow();
  const user = await ahUserByEmail(env, email);
  /* \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7\u0993 \u098f\u0995\u0987 \u0989\u09a4\u09cd\u09a4\u09b0 \u2014 \u0995\u09cb\u09a8 \u0987\u09ae\u09c7\u0987\u09b2 \u0986\u09ae\u09be\u09a6\u09c7\u09b0 \u0995\u09be\u099b\u09c7 \u0986\u099b\u09c7, \u09b8\u09c7\u099f\u09be \u09ab\u09be\u0981\u09b8 \u09b9\u09af\u09bc \u09a8\u09be */
  if (!user) return ahJson({ ok: true, expiresInMs: AH_CODE_TTL_MS });

  await ahEnsureStatusCol(env);   // the per-email limits read `status` (PR #64)
  const recent = await env.STORE.prepare(
    "SELECT COUNT(*) AS n, MAX(created) AS last FROM auth_codes WHERE email = ? AND created > ? AND status = 'sent'"
  ).bind(email, now - 60 * 60 * 1000).first();
  if (recent && recent.last && now - recent.last < ahResendWait(recent.n))
    return ahFail("too_soon", 429, { retryInMs: ahResendWait(recent.n) - (now - recent.last) });
  if (recent && recent.n >= AH_HOURLY_LIMIT) {
    const wait = Math.max(60_000, (recent.last || now) + 60 * 60 * 1000 - now);
    return ahFail("rate_limited", 429, { retryAfterMs: wait, retryInMs: wait, retryAtMs: now + wait });
  }

  const code = ahMakeCode();
  await ahEnsureStatusCol(env);
  const codeId = ahUuid();
  await env.STORE.prepare(
    "INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires,status) VALUES (?,?,?,'reset',?,?,?,'failed')"
  ).bind(codeId, email, await ahSha256(code + (env.AUTH_SALT || "")), request.headers.get("cf-connecting-ip") || null, now, now + AH_CODE_TTL_MS).run();
  const sent = await ahSendCode(env, email, code, "reset");
  if (!sent.ok) return ahMailFail(sent);
  await ahMarkCodeSent(env, codeId);
  return ahJson({ ok: true, expiresInMs: AH_CODE_TTL_MS });
}

/**
 * POST /v1/auth/password/reset { email, code, password, device }
 * \u0995\u09cb\u09a1 \u09ae\u09bf\u09b2\u09b2\u09c7 \u09a8\u09a4\u09c1\u09a8 \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09b8\u09c7, **\u0985\u09a8\u09cd\u09af \u09b8\u09ac \u09b8\u09c7\u09b6\u09a8 \u09ac\u09be\u09a4\u09bf\u09b2** \u09b9\u09af\u09bc (\u0995\u09c7\u0989 \u0986\u0997\u09c7 \u09a2\u09c1\u0995\u09c7 \u09ac\u09b8\u09c7
 * \u09a5\u09be\u0995\u09b2\u09c7 \u09b8\u09c7\u0993 \u09ac\u09c7\u09b0\u09bf\u09af\u09bc\u09c7 \u09af\u09be\u09af\u09bc) \u0986\u09b0 \u098f\u0987 \u09ab\u09cb\u09a8\u09c7 \u09a8\u09a4\u09c1\u09a8 \u09b8\u09c7\u09b6\u09a8 \u0986\u09b8\u09c7\u0964
 */
async function ahPwReset(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  const code = String(b.code || "").trim();
  const pw = String(b.password || "");
  if (!ahEmailOk(email) || !/^\d{6}$/.test(code)) return ahFail("bad_input", 400);
  const bad = ahPwFails(pw);
  if (bad.length) return ahFail("weak_password", 400, { rules: bad });

  const now = ahNow();
  /* \u09b6\u09c1\u09a7\u09c1 "reset" purpose-\u098f\u09b0 \u0995\u09cb\u09a1 \u2014 \u09b8\u09be\u0987\u09a8-\u0987\u09a8\u09c7\u09b0 \u0995\u09cb\u09a1 \u09a6\u09bf\u09af\u09bc\u09c7 \u0995\u09be\u09b0\u09cb \u09aa\u09be\u09b8\u0993\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u09ac\u09a6\u09b2\u09be\u09a8\u09cb \u09af\u09be\u09ac\u09c7 \u09a8\u09be */
  const m = await ahMatchCode(env, email, code, ["reset"]);
  if (m.fail) return m.fail;
  const user = await ahUserByEmail(env, email);
  if (!user) return ahFail("no_account", 404, { next: "create" });
  if (user.status === "banned") return ahFail("banned", 403);

  await env.STORE.prepare("UPDATE users SET password_hash = ?, email_verified = 1, last_seen = ? WHERE id = ?")
    .bind(await ahPwHash(pw), now, user.id).run();
  await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE user_id = ?").bind(user.id).run();
  await ahGuardClear(env, "login:" + email);
  const fresh = await ahUserByEmail(env, email);
  return ahIssueSession(request, env, fresh, b.device || {});
}

/* --------------------------------------------------------------- dispatch */
/**
 * POST /v1/internal/session-check \u2014 moviehouse-api-\u09b0 \u098f\u0995\u099f\u09be\u0987 \u09aa\u09cd\u09b0\u09b6\u09cd\u09a8: "\u098f\u0987 \u099f\u09cb\u0995\u09c7\u09a8\u099f\u09be \u09b8\u09a4\u09cd\u09af\u09bf?"
 * =============================================================================
 * api worker (api.sourovstore.dev) \u098f\u0996\u09a8 play/title/search \u0987\u09a4\u09cd\u09af\u09be\u09a6\u09bf\u09b0 \u099c\u09a8\u09cd\u09af \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f
 * \u099a\u09be\u09af\u09bc\u0964 \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u09b8\u09c7\u09b6\u09a8 \u099f\u09cb\u0995\u09c7\u09a8 \u0995\u09c0 \u0995\u09b0\u09c7 \u09b9\u09cd\u09af\u09be\u09b6 \u09b9\u09af\u09bc \u09b8\u09c7\u099f\u09be \u098f\u0995\u09ae\u09be\u09a4\u09cd\u09b0 \u098f\u0987 worker \u099c\u09be\u09a8\u09c7 (AUTH_SALT
 * \u09b6\u09c1\u09a7\u09c1 \u098f\u0996\u09be\u09a8\u09c7\u0987 \u09a5\u09be\u0995\u09c7, \u098f\u09ac\u0982 \u098f\u0996\u09be\u09a8\u09c7\u0987 \u09a5\u09be\u0995\u09be \u0989\u099a\u09bf\u09a4)\u0964 \u09a4\u09be\u0987 api worker \u09b9\u09c7\u09a1\u09be\u09b0\u099f\u09be \u09b9\u09c1\u09ac\u09b9\u09c1 \u098f\u0996\u09be\u09a8\u09c7
 * \u09aa\u09be\u09a0\u09be\u09af\u09bc \u0986\u09b0 \u09b9\u09cd\u09af\u09be\u0981/\u09a8\u09be \u0989\u09a4\u09cd\u09a4\u09b0 \u09a8\u09c7\u09af\u09bc\u0964
 *
 * \u0995\u09cb\u09a8\u09cb \u09b6\u09c7\u09af\u09bc\u09be\u09b0 \u0995\u09b0\u09be \u099a\u09be\u09ac\u09bf \u09b2\u09be\u0997\u09c7 \u09a8\u09be, \u0987\u099a\u09cd\u099b\u09c7 \u0995\u09b0\u09c7\u0987: \u09af\u09c7 \u098f\u0987 \u098f\u09a8\u09cd\u09a1\u09aa\u09af\u09bc\u09c7\u09a8\u09cd\u099f\u09c7 \u099f\u09cb\u0995\u09c7\u09a8 \u09aa\u09be\u09a0\u09be\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7
 * \u09a4\u09be\u09b0 \u09b9\u09be\u09a4\u09c7 \u099f\u09cb\u0995\u09c7\u09a8\u099f\u09be \u0986\u0997\u09c7\u0987 \u0986\u099b\u09c7 \u2014 \u0995\u09be\u099c\u09c7\u0987 \u098f\u0996\u09be\u09a8 \u09a5\u09c7\u0995\u09c7 \u09a8\u09a4\u09c1\u09a8 \u0995\u09bf\u099b\u09c1 \u09ab\u09be\u0981\u09b8 \u09b9\u0993\u09af\u09bc\u09be\u09b0 \u09a8\u09c7\u0987\u0964 \u099f\u09cb\u0995\u09c7\u09a8
 * \u09ec\u09ea \u09b9\u09c7\u0995\u09cd\u09b8 \u0985\u0995\u09cd\u09b7\u09b0\u09c7\u09b0 \u09b0\u200d\u09cd\u09af\u09be\u09a8\u09cd\u09a1\u09ae, \u09a4\u09be\u0987 \u0985\u09a8\u09c1\u09ae\u09be\u09a8 \u0995\u09b0\u09c7 \u09ac\u09c7\u09b0 \u0995\u09b0\u09be\u0993 \u0985\u09b8\u09ae\u09cd\u09ad\u09ac\u0964
 *
 * \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u0997\u09c7\u099f\u09c7\u09b0 \u09ac\u09be\u0987\u09b0\u09c7 \u09b0\u09be\u0996\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09c7 (account-worker.js \u09a6\u09c7\u0996\u09c1\u09a8), \u09a8\u0987\u09b2\u09c7 \u09aa\u09c1\u09b0\u09a8\u09cb \u09ad\u09be\u09b0\u09cd\u09b8\u09a8\u09c7\u09b0
 * \u099f\u09cb\u0995\u09c7\u09a8 \u09af\u09be\u099a\u09be\u0987 \u0995\u09b0\u09a4\u09c7 \u0997\u09bf\u09af\u09bc\u09c7\u0987 \u09ea\u09e8\u09ec \u0986\u09b8\u09a4\u0964
 */
export async function mhSessionCheck(request, env) {
  if (request.method !== "POST") return ahJson({ ok: false, error: "post_only" }, 405);
  if (!env.STORE) return ahJson({ ok: false, error: "store_unavailable" }, 503);
  const s = await ahSession(env, request);
  if (!s) return ahJson({ ok: false, error: "unauthorized" }, 401);
  const u = await env.STORE.prepare("SELECT id, status FROM users WHERE id = ?").bind(s.user_id).first();
  if (!u) return ahJson({ ok: false, error: "unauthorized" }, 401);
  if (u.status === "banned") return ahJson({ ok: false, error: "banned" }, 403);
  if (u.status === "deleted") return ahJson({ ok: false, error: "unauthorized" }, 401);

  // \u09aa\u09cd\u09b0\u09a4\u09bf-\u09b0\u09bf\u0995\u09cb\u09af\u09bc\u09c7\u09b8\u09cd\u099f \u09b8\u09be\u0987\u09a8 \u09af\u09be\u099a\u09be\u0987 \u2014 api \u0993\u09af\u09bc\u09be\u09b0\u09cd\u0995\u09be\u09b0 \u09a4\u09be\u09b0 \u0987\u09a8\u0995\u09be\u09ae\u09bf\u0982 \u09b0\u09bf\u0995\u09cb\u09af\u09bc\u09c7\u09b8\u09cd\u099f\u09c7\u09b0 \u09a4\u09a5\u09cd\u09af \u098f\u0996\u09be\u09a8\u09c7
  // \u09ab\u09b0\u09cb\u09af\u09bc\u09be\u09b0\u09cd\u09a1 \u0995\u09b0\u09c7 (method/path/ts/bodyHash/sig/deviceKey)\u0964 \u09b8\u09c7\u09b6\u09a8\u09c7\u09b0 \u099a\u09be\u09ac\u09bf \u098f\u0995\u09ae\u09be\u09a4\u09cd\u09b0
  // \u098f\u0996\u09be\u09a8\u09c7\u0987 \u0986\u099b\u09c7, \u09a4\u09be\u0987 \u09af\u09be\u099a\u09be\u0987\u0993 \u098f\u0996\u09be\u09a8\u09c7\u0987\u0964 \u09b8\u09be\u0987\u09a8 \u09a8\u09be \u098f\u09b2\u09c7 sigPresent=false \u2014 soft \u09ae\u09cb\u09a1\u09c7 \u0995\u09bf\u099b\u09c1
  // \u09b9\u09af\u09bc \u09a8\u09be, api \u0993\u09af\u09bc\u09be\u09b0\u09cd\u0995\u09be\u09b0\u0987 \u09ae\u09cb\u09a1 \u09ac\u09c1\u099d\u09c7 \u09b8\u09bf\u09a6\u09cd\u09a7\u09be\u09a8\u09cd\u09a4 \u09a8\u09c7\u09af\u09bc\u0964
  const meta = await ahBody(request);
  let sigPresent = false, sigOk = false, sigReason = "none";
  if (meta && meta.sig) {
    sigPresent = true;
    let expectedDeviceKey = null;
    if (s.device_id) {
      const d = await env.STORE.prepare("SELECT device_key FROM devices WHERE id = ?")
        .bind(s.device_id).first();
      expectedDeviceKey = (d && d.device_key) || null;
    }
    const v = await ahVerifySig(s, { ...meta, expectedDeviceKey });
    sigOk = v.ok;
    sigReason = v.reason || (v.ok ? "ok" : "fail");
  }
  return ahJson({ ok: true, userId: u.id, deviceId: s.device_id || null, sigPresent, sigOk, sigReason });
}

export async function authRoute(request, env, ctx, p) {
  // OFF-by-default \u2014 \u09ab\u09cd\u09b2\u09cd\u09af\u09be\u0997 \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u0986\u0997\u09c7\u09b0 \u09ae\u09a4\u09cb\u0987 404, \u0985\u09cd\u09af\u09be\u09aa\u09c7 \u0995\u09cb\u09a8\u09cb \u09aa\u09b0\u09bf\u09ac\u09b0\u09cd\u09a4\u09a8 \u09a8\u09c7\u0987
  if (env.USE_AUTH !== "1") return ahJson({ error: "not_found" }, 404);
  if (!env.STORE) return ahJson({ ok: false, error: "store_unavailable" }, 503);
  await ahEnsure(env);

  if (request.method === "OPTIONS")
    return new Response(null, {
      status: 204,
      headers: {
        "access-control-allow-origin": "*",
        "access-control-allow-headers": "authorization,content-type",
        "access-control-allow-methods": "GET,POST,OPTIONS",
      },
    });

  const POST = request.method === "POST";
  const GET = request.method === "GET";

  if (p === "/v1/auth/start" && POST) return ahStart(request, env);
  if (p === "/v1/auth/password/signup" && POST) return ahPwSignup(request, env);
  if (p === "/v1/auth/password/login" && POST) return ahPwLogin(request, env);
  if (p === "/v1/auth/password/set" && POST) return ahPwSet(request, env);
  if (p === "/v1/auth/password/set/code" && POST) return ahPwSetCode(request, env);
  if (p === "/v1/auth/password/forgot" && POST) return ahPwForgot(request, env);
  if (p === "/v1/auth/password/reset" && POST) return ahPwReset(request, env);
  if (p === "/v1/auth/request-code" && POST) return ahRequestCode(request, env);
  if (p === "/v1/auth/verify" && POST) return ahVerify(request, env);
  if (p === "/v1/auth/code/check" && POST) return ahCodeCheck(request, env);
  if (p === "/v1/auth/me" && GET) return ahMe(request, env);
  if (p === "/v1/auth/logout" && POST) return ahLogout(request, env);
  if (p === "/v1/auth/devices" && GET) return ahDevices(request, env);
  if (p === "/v1/auth/devices/revoke" && POST) return ahRevokeDevice(request, env);
  if (p === "/v1/auth/devices/release" && POST) return ahReleaseDevice(request, env);

  return ahJson({ error: "not_found" }, 404);
}

export {
  ahSession as mhUserSession,
  ahIssueSession as mhIssueSession,
  ahPwOk as mhPwOk,
  ahPwHash as mhPwHash,
  ahPwFails as mhPwFails,
  ahGuard as mhGuard,
  ahGuardClear as mhGuardClear,
  ahEnsure as mhEnsurePwGuard,
  ahEntOut as mhEntitlementOut,
  ahSendCode as mhSendLoginCode,
  ahSha256 as mhSha256,
  ahNormEmail as mhNormEmail,
  ahIsAdminEmail as mhIsAdminEmail,
};

export default { authRoute };