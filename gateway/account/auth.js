/**
 * MovieHouse — /v1/auth/* (Phase 4: accounts, Turnstile, branded email OTP)
 * =============================================================================
 * ⛔ OWNER RULES HONOURED
 *   - সম্পূর্ণ self-contained module. worker.js-এর একটা লাইনও বদলাতে হয় না।
 *   - OFF-by-default: env.USE_AUTH === "1" না হলে সব রুট 404 দেয়, ঠিক আগের মতো।
 *   - কোনো বিদ্যমান রুট, resolver বা সোর্স ছোঁয়া হয় না।
 *
 * WIRING (worker.js-এ ঠিক ২ লাইন, route dispatcher-এ `/v1/admin` চেকের ঠিক আগে):
 *
 *     import { authRoute } from "./auth.js";                    // ফাইলের উপরে
 *     ...
 *     if (p.startsWith("/v1/auth")) return authRoute(request, env, ctx, p);
 *
 *   (single-file worker হলে import বাদ দিয়ে এই ফাইলের বডি worker.js-এর নিচে
 *    পেস্ট করলেই চলবে — কোনো নাম worker.js-এর বিদ্যমান নামের সাথে সংঘর্ষ করে না,
 *    সব helper-এ `mhAuth`/`ah` প্রিফিক্স আছে।)
 *
 * প্রয়োজনীয় binding/secret (wrangler secret put ...):
 *   USE_AUTH          "1" দিলে চালু, না দিলে পুরো ফিচার অদৃশ্য
 *   AUTH_SALT         random 32+ chars — OTP ও session token hash-এর salt
 *   BREVO_API_KEY     Brevo v3 API key (transactional email)
 *   MAIL_FROM         যেমন  no-reply@sourovstore.dev
 *   MAIL_FROM_NAME    যেমন  MovieHouse
 *   TURNSTILE_SECRET  (ঐচ্ছিক) দিলে request-code-এ Turnstile যাচাই বাধ্যতামূলক
 *   STORE             বিদ্যমান D1 binding (moviehouse-store) — migration 0001 লাগবে
 *
 * সব রুট JSON, সব সময় { ok: true|false, ... }
 *   POST /v1/auth/start          { email } → next: create | password | set
 *   POST /v1/auth/password/signup { email, password }  → ইমেইলে কোড
 *   POST /v1/auth/password/login  { email, password, device }
 *   POST /v1/auth/password/set    { password, current? } সেশন দিয়ে | { email, password, device } পুরনো ইউজার
 *   POST /v1/auth/password/forgot { email }
 *   POST /v1/auth/password/reset  { email, code, password, device }
 *   POST /v1/auth/request-code   { email, turnstileToken? }
 *   POST /v1/auth/verify         { email, code, device:{id,name,platform,appVersion} }
 *   GET  /v1/auth/me             Authorization: Bearer <token>
 *   POST /v1/auth/logout         Authorization: Bearer <token>
 *   GET  /v1/auth/devices        Authorization: Bearer <token>
 *   POST /v1/auth/devices/revoke { deviceId }
 */

import { MH_BRAND } from "./brand-assets.js";
import { mhSecret } from "./secrets.js";
import { mhConfig, mhCfgOn, mhCfgNum } from "./config.js";

const AH_CODE_TTL_MS    = 10 * 60 * 1000;        // OTP ১০ মিনিট
const AH_SESSION_TTL_MS  = 90 * 24 * 60 * 60 * 1000; // সেশন ৯০ দিন
const AH_MAX_ATTEMPTS   = 5;                     // এক কোডে ৫ বার ভুল = বাতিল
const AH_RESEND_MS      = 60 * 1000;             // একই ইমেইলে ৬০s-এ একবার
const AH_HOURLY_LIMIT   = 5;                     // এক ইমেইলে ঘণ্টায় ৫ কোড
const AH_IP_HOURLY      = 15;                    // এক IP থেকে ঘণ্টায় ১৫ কোড
const AH_IP_DAILY_EMAILS = 8;                    // এক IP থেকে দিনে ৮টা আলাদা ইমেইল

/* বাতিল/টেম্প মেইল ডোমেইন — abuse ঠেকাতে (প্রয়োজনে বাড়ানো যায়) */
const AH_BLOCKED_DOMAINS = new Set([
  "mailinator.com","10minutemail.com","guerrillamail.com","guerrillamail.info","sharklasers.com",
  "yopmail.com","temp-mail.org","tempmail.com","tempmailo.com","throwawaymail.com","getnada.com",
  "trashmail.com","dispostable.com","fakeinbox.com","maildrop.cc","mailnesia.com","mohmal.com",
  "emailondeck.com","spamgourmet.com","mytemp.email","moakt.com","tmpmail.org","luxusmail.org",
  "inboxkitten.com","burnermail.io","anonaddy.me","33mail.com","harakirimail.com","emltmp.com",
  "vomoto.com","mailcatch.com","tempr.email","discard.email","spam4.me","grr.la","mailsac.com",
]);


/**
 * ফোনে বসানো অ্যাপ কোন শব্দগুলো চেনে — সেটাই এখানে সত্য।
 * =============================================================================
 * v1..v6 অ্যাপের `AuthScreen` শুধু নিচের ডান দিকের শব্দগুলো চেনে; সার্ভার এতদিন
 * বাঁ দিকের শব্দ পাঠাত। ফলে সার্ভারের প্রতিটা বৈধ ভুল অ্যাপে গিয়ে দাঁড়াত
 * "Could not reach MovieHouse. Check your connection." — ইউজার ভাবত নেট নেই,
 * আসলে কোডের মেয়াদ শেষ। তাই এখন দুটোই যায়: `error` = অ্যাপের ভাষা,
 * `errorCode` = আসল কারণ (নতুন অ্যাপ ওটাই পড়বে)।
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
  /* v7-এর পাসওয়ার্ড রুটগুলো পুরনো অ্যাপ কখনো ডাকে না, তাই এদের শব্দ অপরিবর্তিত
     থাকে — নতুন অ্যাপ `errorCode` পড়ে আর নিজের ভাষায় বলে। */
};

const ahFail = (error, status, extra = {}) =>
  ahJson({ ok: false, error: AH_APP_ERROR[error] || error, errorCode: error, ...extra }, status);

/**
 * entitlement অ্যাপের ছাঁচে ঢালা।
 * D1-র `v_entitlement` snake_case আর 0/1 সংখ্যা দেয়, কিন্তু অ্যাপের
 * `Entitlement` ক্লাস camelCase আর সত্যিকারের boolean চায় (`ads: Boolean`)।
 * সংখ্যা পেলে kotlinx-serialization পুরো উত্তরটা ফেলে দেয় — তখন সফল লগইনও
 * অ্যাপে "নেটওয়ার্ক নেই" হয়ে দেখা দিত। পুরনো নামগুলোও থাকে, শুধু ধরনটা ঠিক।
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

/** timing-safe-ish compare (দুটোই hex hash, সমান দৈর্ঘ্য) */
function ahEq(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

const ahEmailOk = (e) =>
  typeof e === "string" && e.length <= 254 && /^[^\s@]+@[^\s@]+\.[^\s@]{2,}$/.test(e);

/** lowercase + gmail-এর dot/+alias খুলে ফেলা → একই ব্যক্তি অসংখ্য অ্যাকাউন্ট বানাতে পারে না */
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

/** ৬ অঙ্কের কোড, Math.random নয় — crypto */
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
  if (!secret) return true; // secret না থাকলে চেক বন্ধ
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
    : "Your sign-in code";
  const intro =
    kind === "admin" ? `Enter this code to open the ${brand} admin panel. It stays valid for`
    : kind === "reset" ? `Enter this code in the ${brand} app to choose a new password. It stays valid for`
    : `Enter this code in the ${brand} app to sign in. It stays valid for`;
  return `<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="color-scheme" content="dark light">
<title>${brand} — sign-in code</title></head>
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
         If you did not request it, simply ignore this email — your account is safe.
       </td>
      </tr>
     </table>
   </td></tr>

   <!-- footer -->
   <tr><td align="center" style="padding:22px 8px 0">
     <div style="color:#5a5a5a;font-size:11.5px;line-height:19px">
       This is an automated message — no need to reply.<br>
       Need help? <a href="mailto:${supportEmail}" style="color:${R};text-decoration:none">${supportEmail}</a>
     </div>
     <div style="color:#3d3d3d;font-size:11px;padding-top:12px">© ${new Date().getUTCFullYear()} ${brand}</div>
   </td></tr>

  </table>
 </td></tr>
</table>
</body></html>`;
}

export async function ahSendCode(env, email, code, kind = "login") {
  const apiKey = await mhSecret(env, "BREVO_API_KEY");
  if (!apiKey || !env.MAIL_FROM) return { ok: false, why: "mail_not_configured" };
  const brand = env.MAIL_FROM_NAME || MH_BRAND.name;
  const base = (env.PUBLIC_BASE || "https://account.sourovstore.dev").replace(/\/$/, "");
  const logoUrl = `${base}/assets/logo.png`;      // worker নিজেই সার্ভ করে
  const support = env.SUPPORT_EMAIL || env.MAIL_FROM;
  const r = await fetch("https://api.brevo.com/v3/smtp/email", {
    method: "POST",
    headers: { "api-key": apiKey, "content-type": "application/json" },
    body: JSON.stringify({
      sender: { name: brand, email: env.MAIL_FROM },
      to: [{ email }],
      subject:
        kind === "admin" ? `${code} is your ${brand} admin sign-in code`
        : kind === "reset" ? `${code} is your ${brand} password reset code`
        : `${code} is your ${brand} sign-in code`,
      htmlContent: ahMailHtml(code, brand, logoUrl, support, kind),
      textContent:
        `${brand}\n\nYour sign-in code: ${code}\n` +
        `The code expires in 10 minutes. Never share it with anyone.\n\n` +
        `If you did not request it, ignore this email.\nHelp: ${support}`,
      tags: [kind === "admin" ? "admin-otp" : kind === "reset" ? "reset-otp" : "login-otp"],
    }),
  });
  if (!r.ok) return { ok: false, why: `brevo_${r.status}`, detail: (await r.text()).slice(0, 200) };
  return { ok: true };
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

  const ip = request.headers.get("cf-connecting-ip") || null;
  const cfg = await mhConfig(env);

  /* অ্যাডমিন প্যানেলের সুইচ — রিডিপ্লয় ছাড়াই বন্ধ/চালু */
  if (mhCfgOn(cfg, "maintenance") && !ahIsAdminEmail(env, email))
    return ahFail("maintenance", 503, { message: cfg.notice || null });
  if (mhCfgOn(cfg, "require_turnstile") && !b.turnstileToken)
    return ahFail("turnstile_required", 403);
  if (!(await ahTurnstileOk(env, b.turnstileToken, ip)))
    return ahFail("turnstile_failed", 403);
  if (!mhCfgOn(cfg, "signups_open") && !(await ahUserByEmail(env, email)))
    return ahFail("signups_closed", 403, { message: cfg.notice || null });

  const now = ahNow();
  const recent = await env.STORE.prepare(
    "SELECT COUNT(*) AS n, MAX(created) AS last FROM auth_codes WHERE email = ? AND created > ?"
  )
    .bind(email, now - 60 * 60 * 1000)
    .first();
  if (recent && recent.last && now - recent.last < AH_RESEND_MS)
    return ahFail("too_soon", 429, {
      retryAfterMs: AH_RESEND_MS - (now - recent.last),
      retryInMs: AH_RESEND_MS - (now - recent.last),
    });
  if (recent && recent.n >= AH_HOURLY_LIMIT)
    return ahFail("rate_limited", 429);

  /* IP-ভিত্তিক abuse গার্ড — এক লাইন থেকে গণহারে অ্যাকাউন্ট বানানো ঠেকায় */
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
  await env.STORE.prepare(
    "INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires) VALUES (?,?,?,?,?,?,?)"
  )
    .bind(ahUuid(), email, hash, "login", ip, now, now + AH_CODE_TTL_MS)
    .run();

  const sent = await ahSendCode(env, email, code);
  if (!sent.ok) return ahFail("mail_failed", 502, { detail: sent.why });
  return ahJson({ ok: true, expiresInMs: AH_CODE_TTL_MS });
}

async function ahVerify(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  const code = String(b.code || "").trim();
  if (!ahEmailOk(email) || !/^\d{6}$/.test(code))
    return ahFail("bad_input", 400);

  const now = ahNow();
  const hash = await ahSha256(code + (env.AUTH_SALT || ""));

  /**
   * কোড মেলানো — সহনশীলভাবে। দুটো আসল সমস্যা এখানে সারানো হয়েছে:
   *
   * ১. আগে শুধু *সর্বশেষ* কোডটা মিলত। কেউ দুবার কোড চাইলে হাতের আগের মেইলের
   *    কোডটা "ভুল" বলা হতো, যদিও তার মেয়াদ তখনো ছিল। এখন মেয়াদ থাকা শেষ
   *    ৩টা কোডের যেকোনোটা চলে।
   * ২. আগে ব্যবহার হওয়া কোড দ্বিতীয়বার দিলে `code_expired` আসত। মোবাইল নেটে
   *    OkHttp একই POST নিজে থেকেই আবার পাঠায় — প্রথমটা সফল হয়ে সেশন বানাত,
   *    দ্বিতীয়টা "expired" পেত, আর অ্যাপ সফল উত্তরটা ফেলে দিয়ে ইউজারকে
   *    আটকে রাখত; প্রতিবার চেষ্টায় আরেকটা মেইল খরচ হতো। এখন ১০ মিনিটের
   *    ভেতরে একই কোড আবার দিলেও সেশন ফেরত পাওয়া যায় (idempotent)।
   */
  const recent = await env.STORE.prepare(
    "SELECT * FROM auth_codes WHERE email = ? AND expires > ? ORDER BY created DESC LIMIT 3"
  )
    .bind(email, now)
    .all();
  const rows = recent.results || [];
  if (!rows.length) return ahFail("code_expired", 400);

  const row = rows.find((r) => ahEq(hash, r.code_hash));
  if (!row) {
    const newest = rows[0];
    if (newest.attempts >= AH_MAX_ATTEMPTS) return ahFail("too_many_attempts", 429);
    await env.STORE.prepare("UPDATE auth_codes SET attempts = attempts + 1 WHERE id = ?")
      .bind(newest.id)
      .run();
    return ahFail("wrong_code", 400, {
      left: Math.max(0, AH_MAX_ATTEMPTS - newest.attempts - 1),
    });
  }
  if (row.attempts >= AH_MAX_ATTEMPTS) return ahFail("too_many_attempts", 429);
  if (!row.used)
    await env.STORE.prepare("UPDATE auth_codes SET used = 1 WHERE id = ?").bind(row.id).run();

  let user = await ahUserByEmail(env, email);
  /* "নতুন" মানে এই কোডেই অ্যাকাউন্টটা পূর্ণ হলো। পাসওয়ার্ড দিয়ে সাইন-আপ করলে সারিটা
     আগেই তৈরি হয় (email_verified = 0), তাই শুধু `!user` দেখলে অ্যাপ স্বাগতম পর্দাটা
     দেখানোর সুযোগই পেত না। */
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
 * সেশন দেওয়ার একটাই জায়গা — OTP, পাসওয়ার্ড, পাসওয়ার্ড-সেট, রিসেট: সবাই এটাই ডাকে।
 * =============================================================================
 * আগে এই কোডটা শুধু `ahVerify`-র ভেতরে ছিল। পাসওয়ার্ড লগইন যোগ করার সময় সেটা
 * copy করলে দুই জায়গায় দুই নিয়ম হয়ে যেত (device limit একদিকে, entitlement
 * অন্যদিকে) — তাই একবারই লেখা, সবাই একই দরজা দিয়ে ঢোকে।
 */
async function ahIssueSession(request, env, user, dev = {}, extra = {}) {
  const now = ahNow();
  /**
   * ডিভাইস আইডি না এলে আগে প্রতিবার নতুন random UUID বসানো হতো — মানে আইডি ছাড়া
   * প্রতিটা verify প্ল্যানের একটা ডিভাইস স্লট খেয়ে ফেলত, আর একই কোড দুবার গেলে
   * (retry) ইউজার নিজের কোটাতেই আটকে যেত। এখন: আইডি না থাকলে ঐ ইউজারের সর্বশেষ
   * চালু সেশনের ডিভাইসই ধরা হয়, একেবারে কিছু না থাকলে ইউজারভিত্তিক স্থায়ী আইডি।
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
  const existing = await env.STORE.prepare(
    "SELECT id FROM devices WHERE user_id = ? AND revoked = 0"
  )
    .bind(user.id)
    .all();
  const known = (existing.results || []).some((d) => d.id === deviceId);
  if (!known && (existing.results || []).length >= ent.max_devices)
    return ahJson(
      {
        ok: false,
        error: "device_limit",
        plan: ent.plan,
        maxDevices: ent.max_devices,
        devices: (existing.results || []).map((d) => d.id),
      },
      409
    );

  await env.STORE.prepare(
    `INSERT INTO devices (id,user_id,name,platform,app_version,first_seen,last_seen,revoked)
     VALUES (?,?,?,?,?,?,?,0)
     ON CONFLICT(id) DO UPDATE SET user_id=excluded.user_id, name=excluded.name,
       app_version=excluded.app_version, last_seen=excluded.last_seen, revoked=0`
  )
    .bind(
      deviceId,
      user.id,
      String(dev.name || "").slice(0, 80) || null,
      String(dev.platform || "android").slice(0, 20),
      Number(dev.appVersion) || null,
      now,
      now
    )
    .run();

  const token = ahMakeToken();
  await env.STORE.prepare(
    "INSERT INTO sessions (token_hash,user_id,device_id,created,last_seen,expires,revoked) VALUES (?,?,?,?,?,?,0)"
  )
    .bind(await ahSha256(token + (env.AUTH_SALT || "")), user.id, deviceId, now, now, now + AH_SESSION_TTL_MS)
    .run();

  return ahJson({
    ok: true,
    token,
    expiresAt: now + AH_SESSION_TTL_MS,
    user: ahUserOut(env, user),
    entitlement: ahEntOut(ent),
    deviceId,
    isNew: !!extra.isNew,   // true হলে অ্যাপ "স্বাগতম" স্ক্রিন দেখাবে (sign-up), নাহলে sign-in
    ...extra,
  });
}

/** অ্যাপ যে ছাঁচে ইউজার চায় — `hasPassword` এখানেই যোগ হলো (অ্যাপ এটা দেখেই বোঝে
 *  পুরনো ইউজারকে পাসওয়ার্ড বসাতে বলতে হবে কি না)। */
function ahUserOut(env, user) {
  return {
    id: user.id,
    email: user.email,
    name: user.name,
    familyMode: !!user.family_mode,
    admin: ahIsAdminEmail(env, user.email),   // true হলেই অ্যাপে অ্যাডমিন এন্ট্রি দেখাবে
    hasPassword: !!user.password_hash,
  };
}

async function ahMe(request, env) {
  const s = await ahSession(env, request);
  if (!s) return ahFail("unauthorized", 401);
  const now = ahNow();
  await env.STORE.prepare("UPDATE sessions SET last_seen = ? WHERE token_hash = ?")
    .bind(now, s.token_hash)
    .run();
  const user = await env.STORE.prepare("SELECT * FROM users WHERE id = ?").bind(s.user_id).first();
  if (!user || user.status !== "active") return ahFail("unauthorized", 401);
  const cfg = await mhConfig(env);
  return ahJson({
    ok: true,
    user: ahUserOut(env, user),
    entitlement: ahEntOut(await ahEntitlement(env, user.id)),
    deviceId: s.device_id,
    notice: cfg.notice || null,
    minAppVersion: mhCfgNum(cfg, "min_app_version"),
    /* অ্যাপ এই দুটো দেখেই বোঝে পুরনো ইউজারকে পাসওয়ার্ড বসানোর পর্দা দেখাতে হবে
       কি না — তাই নিয়ম বদলাতে নতুন APK লাগে না, D1-র একটা সুইচই যথেষ্ট। */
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

/* ==========================================================================
 * পাসওয়ার্ড — আসল অ্যাকাউন্ট পাসওয়ার্ড (v7, 2026-09-08)
 * ==========================================================================
 * মালিকের চাওয়া: ইমেইল + পাসওয়ার্ড দিয়েই ঢোকা। মেইলের কোড শুধু দুই জায়গায় —
 * (১) একেবারে নতুন অ্যাকাউন্ট বানানোর সময় ইমেইলটা সত্যি কি না দেখতে,
 * (২) পাসওয়ার্ড ভুলে গেলে। পুরনো ১৬৯ জন যেহেতু ইমেইল আগেই প্রমাণ করেছে,
 * তাদের পাসওয়ার্ড বসাতে **একটাও মেইল যায় না**।
 *
 * হ্যাশ: PBKDF2-HMAC-SHA256, ২৫,০০০ রাউন্ড, প্রতি ইউজারের আলাদা salt।
 * রাউন্ড কম কেন — Workers-এর CPU সীমা (free plan ১০ms) ছাড়ালে রিকোয়েস্টই মরে যায়;
 * মাপা হয়েছে: ২৫k ≈ ৩.৫ms, ১০০k ≈ ১৩ms (সীমার বাইরে)। ফরম্যাটে রাউন্ড লেখা
 * থাকে (`pbkdf2$sha256$25000$salt$hash`), তাই ভবিষ্যতে বাড়ালে পুরনো পাসওয়ার্ডও চলবে।
 */
const AH_PW_ITERS = 25000;
const AH_PW_MIN = 6;
const AH_PW_MAX = 200;

/** ফোনের পর্দায় যে নিয়মগুলো টিক পড়ে, সার্ভারেও ঠিক সেগুলোই — নইলে দুই জায়গায় দুই সত্য। */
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
 * লাগাম — পাসওয়ার্ড অনুমান করে বের করা ঠেকায়।
 * টেবিলটা নিজেই তৈরি হয়ে যায়, তাই আলাদা migration চালানোর অপেক্ষা করতে হয় না
 * (রেকর্ডের জন্য `migrations/0003_passwords.sql`-এও একই SQL লেখা আছে)।
 */
async function ahEnsure(env) {
  await env.STORE.prepare(
    `CREATE TABLE IF NOT EXISTS pw_guard (
       k TEXT PRIMARY KEY, n INTEGER NOT NULL DEFAULT 0,
       first INTEGER NOT NULL, last INTEGER NOT NULL, until INTEGER NOT NULL DEFAULT 0)`
  ).run();
}

/** [key] গত [windowMs]-এ [limit] বার হলে [lockMs] সময়ের জন্য বন্ধ। */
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
 * এক পর্দা, এক ইমেইল — সার্ভারই বলে দেয় এরপর কী চাইতে হবে:
 *   next = "create"   → নতুন ইমেইল: পাসওয়ার্ড + কনফার্ম, তারপর ইমেইলের কোড
 *   next = "password" → পাসওয়ার্ড আছে: শুধু পাসওয়ার্ড (কনফার্ম নয়, কোনো মেইল নয়)
 *   next = "set"      → পুরনো ইউজার, পাসওয়ার্ড নেই: পাসওয়ার্ড + কনফার্ম, **মেইল ছাড়াই**
 * তাই অ্যাপে Sign Up / Sign In আলাদা বোতামের দরকার নেই।
 */
async function ahStart(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  if (!ahEmailOk(email)) return ahFail("bad_email", 400);
  if (ahDomainBlocked(email)) return ahFail("disposable_email", 400);

  const ip = request.headers.get("cf-connecting-ip") || "noip";
  const g = await ahGuard(env, "start:" + ip, 120, 60 * 60 * 1000, 10 * 60 * 1000);
  if (!g.ok) return ahFail("rate_limited", 429, { retryInMs: g.retryInMs });

  const cfg = await mhConfig(env);
  const user = await ahUserByEmail(env, email);
  if (mhCfgOn(cfg, "maintenance") && !ahIsAdminEmail(env, email))
    return ahFail("maintenance", 503, { message: cfg.notice || null });
  if (user && user.status === "banned") return ahFail("banned", 403);
  if (!user && !mhCfgOn(cfg, "signups_open"))
    return ahFail("signups_closed", 403, { message: cfg.notice || null });

  /* পাসওয়ার্ড বসানোর আগেই যদি কেউ সাইন-আপ ছেড়ে চলে যায়, তার সারি থেকে যায়
     (email_verified = 0)। সেটা \"অ্যাকাউন্ট আছে\" নয় — সে আবার নতুন করে শুরু করবে। */
  /* ইমেইল এখনো প্রমাণ হয়নি — অ্যাকাউন্টটা অর্ধেক তৈরি। তাকে "আছে" বলা যাবে না,
     নইলে অন্যের ইমেইল দিয়ে সাইন-আপ শুরু করে পাসওয়ার্ড বসিয়েই ঢুকে পড়া যেত। */
  const halfDone = !!user && !user.email_verified;
  const exists = !!user && !halfDone;
  const hasPassword = !!(user && user.password_hash);
  const next = !exists ? "create" : hasPassword ? "password" : "set";
  return ahJson({ ok: true, exists, hasPassword, next, email });
}

/**
 * POST /v1/auth/password/signup  { email, password }
 * ইমেইলটা সত্যি কি না — সেটা প্রমাণের জন্য একটাই কোড যায়। পাসওয়ার্ড এখনই
 * সংরক্ষিত হয় কিন্তু অ্যাকাউন্ট `email_verified = 0`; কোড মিললেই (`/v1/auth/verify`)
 * অ্যাকাউন্ট পূর্ণ হয় আর সেশন আসে।
 */
async function ahPwSignup(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  const pw = String(b.password || "");
  if (!ahEmailOk(email)) return ahFail("bad_email", 400);
  if (ahDomainBlocked(email)) return ahFail("disposable_email", 400);
  const bad = ahPwFails(pw);
  if (bad.length) return ahFail("weak_password", 400, { rules: bad });

  const cfg = await mhConfig(env);
  if (mhCfgOn(cfg, "maintenance") && !ahIsAdminEmail(env, email))
    return ahFail("maintenance", 503, { message: cfg.notice || null });

  const now = ahNow();
  const ip = request.headers.get("cf-connecting-ip") || null;
  let user = await ahUserByEmail(env, email);
  if (user && user.email_verified)
    return ahFail("email_taken", 409);          // অ্যাপ একই পর্দায় "পাসওয়ার্ড দিন"-এ নিয়ে যাবে
  if (!mhCfgOn(cfg, "signups_open")) return ahFail("signups_closed", 403, { message: cfg.notice || null });

  /* মেইলের লাগাম — request-code-এর হিসাবই মানা হয়, নইলে সাইন-আপ দিয়ে কোটা শেষ করা যেত */
  const recent = await env.STORE.prepare(
    "SELECT COUNT(*) AS n, MAX(created) AS last FROM auth_codes WHERE email = ? AND created > ?"
  ).bind(email, now - 60 * 60 * 1000).first();
  if (recent && recent.last && now - recent.last < AH_RESEND_MS)
    return ahFail("too_soon", 429, { retryInMs: AH_RESEND_MS - (now - recent.last) });
  if (recent && recent.n >= AH_HOURLY_LIMIT) return ahFail("rate_limited", 429);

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
  await env.STORE.prepare(
    "INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires) VALUES (?,?,?,'login',?,?,?)"
  ).bind(ahUuid(), email, await ahSha256(code + (env.AUTH_SALT || "")), ip, now, now + AH_CODE_TTL_MS).run();

  const sent = await ahSendCode(env, email, code);
  if (!sent.ok) return ahFail("mail_failed", 502, { detail: sent.why });
  return ahJson({ ok: true, expiresInMs: AH_CODE_TTL_MS, next: "code" });
}

/** POST /v1/auth/password/login  { email, password, device } — কোনো মেইল নয়। */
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
  /* সাইন-আপের কোডটা কখনো দেয়নি — পাসওয়ার্ড থাকলেও ইমেইল প্রমাণ হয়নি, তাই ঢোকা নয় */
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
 * দুটো পথ:
 *   ক) সেশন আছে (অ্যাপে ঢোকা আছে) — পাসওয়ার্ড বসানো/বদলানো। আগের পাসওয়ার্ড
 *      থাকলে `current` লাগবে, নইলে যে ফোনটা হাতে আছে সেটাই প্রমাণ।
 *   খ) সেশন নেই, পুরনো ইউজার (পাসওয়ার্ড নেই, ইমেইল আগেই প্রমাণিত) — **মেইল ছাড়াই**
 *      পাসওয়ার্ড বসাতে পারে, তবে শুধু নিজের চেনা ফোন থেকে (ঐ ইউজারের নামে আগে
 *      নিবন্ধিত device id)। অচেনা ফোন হলে `otp_required` — কারণ নইলে কেউ শুধু
 *      ইমেইল জানলেই অন্যের অ্যাকাউন্ট দখল করে ফেলত। মালিক চাইলে
 *      `app_config.legacy_open_set = 1` দিলে চেনা-ফোনের শর্তটাও উঠে যায়।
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
  if (!mhCfgOn(cfg, "legacy_open_set")) {
    const devId = String((b.device && b.device.id) || b.deviceId || "").slice(0, 64);
    const known = devId
      ? await env.STORE.prepare(
          "SELECT id FROM devices WHERE id = ? AND user_id = ? AND revoked = 0"
        ).bind(devId, user.id).first()
      : null;
    if (!known) return ahFail("otp_required", 403, { next: "code" });
  }

  await ahGuardClear(env, key);
  await env.STORE.prepare("UPDATE users SET password_hash = ?, last_seen = ? WHERE id = ?")
    .bind(await ahPwHash(pw), ahNow(), user.id).run();
  const fresh = await ahUserByEmail(env, email);
  return ahIssueSession(request, env, fresh, b.device || {});
}

/** POST /v1/auth/password/forgot { email } — একটাই কোড, তারপর নতুন পাসওয়ার্ড। */
async function ahPwForgot(request, env) {
  const b = await ahBody(request);
  const email = ahNormEmail(b.email);
  if (!ahEmailOk(email)) return ahFail("bad_email", 400);
  const now = ahNow();
  const user = await ahUserByEmail(env, email);
  /* অ্যাকাউন্ট না থাকলেও একই উত্তর — কোন ইমেইল আমাদের কাছে আছে, সেটা ফাঁস হয় না */
  if (!user) return ahJson({ ok: true, expiresInMs: AH_CODE_TTL_MS });

  const recent = await env.STORE.prepare(
    "SELECT COUNT(*) AS n, MAX(created) AS last FROM auth_codes WHERE email = ? AND created > ?"
  ).bind(email, now - 60 * 60 * 1000).first();
  if (recent && recent.last && now - recent.last < AH_RESEND_MS)
    return ahFail("too_soon", 429, { retryInMs: AH_RESEND_MS - (now - recent.last) });
  if (recent && recent.n >= AH_HOURLY_LIMIT) return ahFail("rate_limited", 429);

  const code = ahMakeCode();
  await env.STORE.prepare(
    "INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires) VALUES (?,?,?,'reset',?,?,?)"
  ).bind(ahUuid(), email, await ahSha256(code + (env.AUTH_SALT || "")), request.headers.get("cf-connecting-ip") || null, now, now + AH_CODE_TTL_MS).run();
  const sent = await ahSendCode(env, email, code, "reset");
  if (!sent.ok) return ahFail("mail_failed", 502, { detail: sent.why });
  return ahJson({ ok: true, expiresInMs: AH_CODE_TTL_MS });
}

/**
 * POST /v1/auth/password/reset { email, code, password, device }
 * কোড মিললে নতুন পাসওয়ার্ড বসে, **অন্য সব সেশন বাতিল** হয় (কেউ আগে ঢুকে বসে
 * থাকলে সেও বেরিয়ে যায়) আর এই ফোনে নতুন সেশন আসে।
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
  const rows = (await env.STORE.prepare(
    "SELECT * FROM auth_codes WHERE email = ? AND expires > ? ORDER BY created DESC LIMIT 3"
  ).bind(email, now).all()).results || [];
  if (!rows.length) return ahFail("code_expired", 400);
  const hash = await ahSha256(code + (env.AUTH_SALT || ""));
  const row = rows.find((r) => ahEq(hash, r.code_hash));
  if (!row) {
    const newest = rows[0];
    if (newest.attempts >= AH_MAX_ATTEMPTS) return ahFail("too_many_attempts", 429);
    await env.STORE.prepare("UPDATE auth_codes SET attempts = attempts + 1 WHERE id = ?").bind(newest.id).run();
    return ahFail("wrong_code", 400, { left: Math.max(0, AH_MAX_ATTEMPTS - newest.attempts - 1) });
  }
  if (row.attempts >= AH_MAX_ATTEMPTS) return ahFail("too_many_attempts", 429);
  const user = await ahUserByEmail(env, email);
  if (!user) return ahFail("no_account", 404, { next: "create" });
  if (user.status === "banned") return ahFail("banned", 403);

  if (!row.used) await env.STORE.prepare("UPDATE auth_codes SET used = 1 WHERE id = ?").bind(row.id).run();
  await env.STORE.prepare("UPDATE users SET password_hash = ?, email_verified = 1, last_seen = ? WHERE id = ?")
    .bind(await ahPwHash(pw), now, user.id).run();
  await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE user_id = ?").bind(user.id).run();
  await ahGuardClear(env, "login:" + email);
  const fresh = await ahUserByEmail(env, email);
  return ahIssueSession(request, env, fresh, b.device || {});
}

/* --------------------------------------------------------------- dispatch */
export async function authRoute(request, env, ctx, p) {
  // OFF-by-default — ফ্ল্যাগ না থাকলে আগের মতোই 404, অ্যাপে কোনো পরিবর্তন নেই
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
  if (p === "/v1/auth/password/forgot" && POST) return ahPwForgot(request, env);
  if (p === "/v1/auth/password/reset" && POST) return ahPwReset(request, env);
  if (p === "/v1/auth/request-code" && POST) return ahRequestCode(request, env);
  if (p === "/v1/auth/verify" && POST) return ahVerify(request, env);
  if (p === "/v1/auth/me" && GET) return ahMe(request, env);
  if (p === "/v1/auth/logout" && POST) return ahLogout(request, env);
  if (p === "/v1/auth/devices" && GET) return ahDevices(request, env);
  if (p === "/v1/auth/devices/revoke" && POST) return ahRevokeDevice(request, env);

  return ahJson({ error: "not_found" }, 404);
}

export {
  ahSession as mhUserSession,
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