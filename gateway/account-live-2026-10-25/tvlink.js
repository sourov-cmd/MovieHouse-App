/**
 * MovieHouse TV \u2014 sign in with the phone (`/link`, `/v1/tvlink/*`), 2026-10-01
 * =============================================================================
 * The owner asked whether the TV should have Sign up / Forgot password. The big TV apps
 * never make anyone type with a remote: the TV shows a QR code and a short code, the phone
 * opens this page, and the TV signs itself in. Sign-up and forgot-password happen HERE, on
 * the phone's own keyboard, through the SAME auth code as the apps (auth.js, unchanged):
 * every rule \u2014 password rules, e-mail codes, rate limits, the device limit, bans,
 * maintenance \u2014 is the apps' own, because every action below is the app's own route.
 *
 *   POST /v1/tvlink/start  { device }          (TV)  \u2192 { code, poll, url, expiresIn, interval }
 *   POST /v1/tvlink/poll   { code, poll }      (TV)  \u2192 waiting | done (+ the session, once)
 *   POST /v1/tvlink/cancel { code, poll }      (TV)  \u2192 the TV left the page: the code dies now
 *   POST /v1/tvlink/check  { code }            (page, app) \u2192 is this code alive? which TV?
 *   POST /v1/tvlink/act    { code, action, \u2026 } (page) \u2192 one auth step for that TV
 *   POST /v1/tvlink/approve { code }  + Bearer (phone app) \u2192 sign that TV into MY account
 *   GET  /link[?c=CODE]                         (page) the phone page itself
 *
 * 2026-10-05 (owner's round): ONE live code per TV \u2014 a new `start` from the same device
 * deletes its older waiting codes (before, every restart of the page left the old code
 * alive for its full 10 minutes, measured live); `cancel` so a TV that leaves the page
 * kills its code at once; `approve` so the MovieHouse phone app, already signed in, signs
 * the TV in with one tap (QR scanned inside the app, or by any camera: the link is an
 * Android App Link, see account-worker.js). The web page stays for phones without the app.
 *
 * SECURITY
 *   - The session is issued for the TV's OWN device identity (sent by the TV at start), so it
 *     takes the TV's slot, exactly as a password typed on the TV would.
 *   - The TV can only collect it with the 32-byte poll secret it got at start (only its hash
 *     is stored); it is handed over once and the row is deleted.
 *   - A guessed code only lets someone sign a stranger's TV into THEIR OWN account; codes are
 *     8 characters from 32 (40 bits) and live 10 minutes.
 *   - Not under the app version gate (a browser sends no app version), and adds no gate-free
 *     path to anything else: only the auth steps listed in ACTIONS are reachable.
 */

import { authRoute, mhUserSession, mhIssueSession, mhSha256, mhGuard, mhGuardClear, mhEnsurePwGuard } from "./auth.js";
import { mhVersionGate } from "./app.js";
import { MH_BRAND } from "./brand-assets.js";

const TL_PKG = "dev.sourovstore.moviehouse";

const TL_TTL_MS = 10 * 60 * 1000;
const TL_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
const TL_READY = new WeakSet();

const tlJson = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });

const tlNow = () => Date.now();

async function tlSha(text) {
  const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(text));
  return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, "0")).join("");
}

function tlCode() {
  const a = new Uint8Array(8);
  crypto.getRandomValues(a);
  return [...a].map((b) => TL_ALPHABET[b % 32]).join("");
}

function tlSecret() {
  const a = new Uint8Array(32);
  crypto.getRandomValues(a);
  return [...a].map((b) => b.toString(16).padStart(2, "0")).join("");
}

/** "abcd-2345", "ABCD 2345" \u2192 "ABCD2345"; anything else \u2192 "". */
export function tlNormCode(c) {
  const s = String(c || "").toUpperCase().replace(/[\s-]/g, "");
  return /^[A-HJ-NP-Z2-9]{8}$/.test(s) ? s : "";
}

async function tlBody(request) {
  try {
    return await request.json();
  } catch {
    return {};
  }
}

async function tlEnsure(env) {
  if (TL_READY.has(env.STORE)) return;
  await env.STORE.prepare(
    `CREATE TABLE IF NOT EXISTS tv_links (
       code TEXT PRIMARY KEY, poll_hash TEXT NOT NULL, device TEXT NOT NULL, ip TEXT,
       created INTEGER NOT NULL, expires INTEGER NOT NULL,
       status TEXT NOT NULL DEFAULT 'waiting', email TEXT, result TEXT)`
  ).run();
  TL_READY.add(env.STORE);
}

async function tlRow(env, code) {
  if (!code) return null;
  return env.STORE.prepare("SELECT * FROM tv_links WHERE code = ?").bind(code).first();
}

/**
 * Forget a row. If the phone had already signed the TV in but the TV never collected the
 * session (it left first), that session is revoked too \u2014 nothing stays usable that nobody holds.
 */
async function tlDropRow(env, row) {
  if (!row) return;
  if (row.status === "done" && row.result) {
    try {
      const j = JSON.parse(row.result);
      if (j && typeof j.token === "string" && j.token.length >= 32)
        await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE token_hash = ?")
          .bind(await mhSha256(j.token + (env.AUTH_SALT || "")))
          .run();
    } catch {
      /* a row we cannot read is simply dropped */
    }
  }
  await env.STORE.prepare("DELETE FROM tv_links WHERE code = ?").bind(row.code).run();
}

/** Every code this device (TV) still has: the older ones die when a new one is drawn. */
async function tlDropDevice(env, deviceId) {
  if (!deviceId) return;
  const rows =
    (
      await env.STORE.prepare("SELECT * FROM tv_links WHERE json_extract(device, '$.id') = ?")
        .bind(deviceId)
        .all()
    ).results || [];
  for (const r of rows) await tlDropRow(env, r);
}

/** The TV's identity, as the apps send it (`device` in /v1/auth/password/login). */
function tlDevice(d) {
  const o = d && typeof d === "object" ? d : {};
  return {
    id: String(o.id || "").slice(0, 64),
    key: String(o.key || "").slice(0, 80),
    name: String(o.name || "TV").slice(0, 80),
    platform: String(o.platform || "tv").slice(0, 20),
    appVersion: Number(o.appVersion) || 0,
  };
}

async function tlStart(request, env) {
  const b = await tlBody(request);
  const dev = tlDevice(b.device);
  if (!dev.id) return tlJson({ ok: false, error: "bad_device" }, 400);
  const now = tlNow();
  const ip = request.headers.get("cf-connecting-ip") || "noip";
  await env.STORE.prepare("DELETE FROM tv_links WHERE expires < ?").bind(now - 60 * 60 * 1000).run();
  const recent = await env.STORE.prepare(
    "SELECT COUNT(*) AS n FROM tv_links WHERE ip = ? AND created > ?"
  ).bind(ip, now - 10 * 60 * 1000).first();
  if (recent && recent.n >= 30) return tlJson({ ok: false, error: "rate_limited" }, 429);
  // One live code per TV: whatever this device started before is over now.
  await tlDropDevice(env, dev.id);

  const poll = tlSecret();
  let code = "";
  for (let i = 0; i < 5 && !code; i++) {
    const c = tlCode();
    try {
      await env.STORE.prepare(
        "INSERT INTO tv_links (code,poll_hash,device,ip,created,expires,status) VALUES (?,?,?,?,?,?,'waiting')"
      ).bind(c, await tlSha("poll:" + poll), JSON.stringify(dev), ip, now, now + TL_TTL_MS).run();
      code = c;
    } catch {
      /* the same code is alive already \u2014 draw again */
    }
  }
  if (!code) return tlJson({ ok: false, error: "busy" }, 503);
  const base = env.PUBLIC_BASE || "https://account.sourovstore.dev";
  return tlJson({
    ok: true,
    code,
    poll,
    url: `${base}/link?c=${code}`,
    expiresAt: now + TL_TTL_MS,
    expiresIn: Math.floor(TL_TTL_MS / 1000),
    interval: 3,
  });
}

async function tlPoll(request, env) {
  const b = await tlBody(request);
  const code = tlNormCode(b.code);
  const row = await tlRow(env, code);
  if (!row) return tlJson({ ok: false, error: "not_found" }, 404);
  if (!b.poll || (await tlSha("poll:" + String(b.poll))) !== row.poll_hash)
    return tlJson({ ok: false, error: "not_found" }, 404);
  if (row.status === "done" && row.result) {
    await env.STORE.prepare("DELETE FROM tv_links WHERE code = ?").bind(code).run();
    let session = null;
    try {
      session = JSON.parse(row.result);
    } catch {
      session = null;
    }
    return tlJson({ ok: true, status: "done", email: row.email, session });
  }
  if (row.expires < tlNow()) return tlJson({ ok: false, error: "expired" }, 410);
  return tlJson({ ok: true, status: "waiting" });
}

async function tlCheck(request, env) {
  const b = await tlBody(request);
  const row = await tlRow(env, tlNormCode(b.code));
  if (!row || row.expires < tlNow()) return tlJson({ ok: false, error: "expired" }, 410);
  if (row.status === "done") return tlJson({ ok: false, error: "used" }, 409);
  let name = "TV";
  try {
    name = JSON.parse(row.device).name || "TV";
  } catch {
    /* keep "TV" */
  }
  return tlJson({ ok: true, device: name, expiresIn: Math.max(0, Math.floor((row.expires - tlNow()) / 1000)) });
}

/** Which auth route each page step is, and what it sends. `dev` = the TV's identity. */
const ACTIONS = {
  start: (b) => ["/v1/auth/start", { email: b.email }],
  login: (b, dev) => ["/v1/auth/password/login", { email: b.email, password: b.password, device: dev }],
  signup: (b) => ["/v1/auth/password/signup", { email: b.email, password: b.password }],
  verify: (b, dev) => ["/v1/auth/verify", { email: b.email, code: b.otp, device: dev }],
  forgot: (b) => ["/v1/auth/password/forgot", { email: b.email }],
  reset: (b, dev) => ["/v1/auth/password/reset", { email: b.email, code: b.otp, password: b.password, device: dev }],
  setcode: (b) => ["/v1/auth/password/set/code", { email: b.email }],
  set: (b, dev) => ["/v1/auth/password/set", { email: b.email, password: b.password, code: b.otp, device: dev }],
  release: (b) => ["/v1/auth/devices/release", { email: b.email, password: b.password, deviceId: b.deviceId }],
};

async function tlAct(request, env, ctx) {
  const b = await tlBody(request);
  const code = tlNormCode(b.code);
  const row = await tlRow(env, code);
  if (!row || row.expires < tlNow()) return tlJson({ ok: false, errorCode: "link_expired" }, 410);
  if (row.status === "done") return tlJson({ ok: false, errorCode: "link_used" }, 409);
  const make = ACTIONS[String(b.action || "")];
  if (!make) return tlJson({ ok: false, errorCode: "bad_action" }, 400);
  let dev;
  try {
    dev = JSON.parse(row.device);
  } catch {
    return tlJson({ ok: false, errorCode: "link_expired" }, 410);
  }
  const [path, body] = make(b, dev);
  // The app's own route, with this visitor's IP and country (its rate limits count them).
  const headers = new Headers({ "content-type": "application/json" });
  for (const h of ["cf-connecting-ip", "cf-ipcountry", "user-agent"]) {
    const v = request.headers.get(h);
    if (v) headers.set(h, v);
  }
  const inner = new Request(new URL(path, request.url).toString(), {
    method: "POST",
    headers,
    body: JSON.stringify(body),
  });
  const res = await authRoute(inner, env, ctx, path);
  let j = {};
  try {
    j = await res.json();
  } catch {
    j = {};
  }
  if (j && j.ok && typeof j.token === "string" && j.token.length >= 32) {
    // Signed in for the TV: keep the session for the TV to collect, tell the page "done".
    const email = String((j.user && j.user.email) || b.email || "").trim().toLowerCase();
    await env.STORE.prepare(
      "UPDATE tv_links SET status = 'done', email = ?, result = ? WHERE code = ? AND status = 'waiting'"
    ).bind(email, JSON.stringify(j), code).run();
    return tlJson({ ok: true, done: true, isNew: !!j.isNew });
  }
  // Everything else goes back to the page as the app would see it \u2014 never a token.
  const out = { ok: !!j.ok };
  for (const k of ["next", "exists", "hasPassword", "errorCode", "error", "retryInMs", "left", "rules",
    "maxDevices", "deviceList", "message", "expiresInMs", "devices"]) {
    if (j[k] !== undefined) out[k] = j[k];
  }
  return tlJson(out, res.status);
}

/** POST /v1/tvlink/cancel { code, poll } \u2014 the TV left the sign-in page; its code dies now. */
async function tlCancel(request, env) {
  const b = await tlBody(request);
  const code = tlNormCode(b.code);
  const row = await tlRow(env, code);
  // Always "ok": a code that is already gone is exactly what the TV wants.
  if (!row) return tlJson({ ok: true });
  if (!b.poll || (await tlSha("poll:" + String(b.poll))) !== row.poll_hash)
    return tlJson({ ok: false, error: "not_found" }, 404);
  await tlDropRow(env, row);
  return tlJson({ ok: true });
}

/**
 * POST /v1/tvlink/approve { code } with the PHONE's session (Bearer).
 * The phone app is signed in already; it scanned the TV's QR (or typed the code) and the
 * viewer confirmed "sign in <TV> as <me>". The TV gets a session of its own, issued through
 * the very same door as a password typed on it (mhIssueSession): device limit, bans, plan \u2014
 * all the app's rules. `device_limit` comes back as the app knows it (with `deviceList`), so
 * the phone can free a slot with /v1/auth/devices/revoke and try again.
 * Under the app version gate like every other app call (the page's routes are not: a browser
 * has no app version).
 */
async function tlApprove(request, env) {
  const gate = await mhVersionGate(request, env);
  if (gate) return gate;
  const s = await mhUserSession(env, request);
  if (!s) return tlJson({ ok: false, error: "unauthorized", errorCode: "unauthorized" }, 401);
  await mhEnsurePwGuard(env);
  const ip = request.headers.get("cf-connecting-ip") || "noip";
  const gk = "tvapprove:" + ip;
  const g = await mhGuard(env, gk, 20, 10 * 60 * 1000, 10 * 60 * 1000);
  if (!g.ok) return tlJson({ ok: false, error: "too_many_attempts", errorCode: "too_many_attempts", retryInMs: g.retryInMs }, 429);
  const b = await tlBody(request);
  const code = tlNormCode(b.code);
  const row = await tlRow(env, code);
  if (!row || row.expires < tlNow()) return tlJson({ ok: false, error: "link_expired", errorCode: "link_expired" }, 410);
  if (row.status === "done") return tlJson({ ok: false, error: "link_used", errorCode: "link_used" }, 409);
  const user = await env.STORE.prepare("SELECT * FROM users WHERE id = ?").bind(s.user_id).first();
  if (!user || user.status !== "active") return tlJson({ ok: false, error: "unauthorized", errorCode: "unauthorized" }, 401);
  let dev;
  try {
    dev = tlDevice(JSON.parse(row.device));
  } catch {
    return tlJson({ ok: false, error: "link_expired", errorCode: "link_expired" }, 410);
  }
  const res = await mhIssueSession(request, env, user, dev);
  let j = {};
  try {
    j = await res.json();
  } catch {
    j = {};
  }
  if (j && j.ok && typeof j.token === "string" && j.token.length >= 32) {
    const upd = await env.STORE.prepare(
      "UPDATE tv_links SET status = 'done', email = ?, result = ? WHERE code = ? AND status = 'waiting'"
    ).bind(String(user.email || "").toLowerCase(), JSON.stringify(j), code).run();
    const changed = upd && upd.meta ? upd.meta.changes : (upd && upd.changes != null ? upd.changes : 1);
    if (!changed) {
      // Someone else finished this code in between: the session we just made is nobody's.
      await env.STORE.prepare("UPDATE sessions SET revoked = 1 WHERE token_hash = ?")
        .bind(await mhSha256(j.token + (env.AUTH_SALT || ""))).run();
      return tlJson({ ok: false, error: "link_used", errorCode: "link_used" }, 409);
    }
    await mhGuardClear(env, gk);
    return tlJson({ ok: true, done: true, device: dev.name, email: String(user.email || "").toLowerCase() });
  }
  // The app's own answer (device_limit with deviceList, banned, \u2026) \u2014 never a token.
  const out = { ok: false };
  for (const k of ["error", "errorCode", "plan", "maxDevices", "devices", "deviceList", "message", "retryInMs"]) {
    if (j[k] !== undefined) out[k] = j[k];
  }
  if (!out.error) out.error = "failed";
  if (!out.errorCode) out.errorCode = out.error;
  return tlJson(out, res.status || 400);
}

export async function tvlinkRoute(request, env, ctx, p) {
  const lp = p.toLowerCase();
  if ((lp === "/link" || lp === "/tv/link") && (request.method === "GET" || request.method === "HEAD")) {
    return new Response(request.method === "HEAD" ? null : tlPage(env), {
      headers: {
        "content-type": "text/html; charset=utf-8",
        "cache-control": "no-store",
        "x-robots-tag": "noindex, nofollow",
        "referrer-policy": "no-referrer",
        "x-frame-options": "DENY",
        "content-security-policy":
          "default-src 'none'; img-src 'self'; style-src 'unsafe-inline'; script-src 'unsafe-inline'; connect-src 'self'; base-uri 'none'; form-action 'none'",
      },
    });
  }
  if (!p.startsWith("/v1/tvlink/")) return null;
  if (env.USE_AUTH !== "1" || !env.STORE) return tlJson({ ok: false, error: "not_found" }, 404);
  if (request.method !== "POST") return tlJson({ ok: false, error: "not_found" }, 404);
  await tlEnsure(env);
  if (p === "/v1/tvlink/start") return tlStart(request, env);
  if (p === "/v1/tvlink/poll") return tlPoll(request, env);
  if (p === "/v1/tvlink/cancel") return tlCancel(request, env);
  if (p === "/v1/tvlink/check") return tlCheck(request, env);
  if (p === "/v1/tvlink/act") return tlAct(request, env, ctx);
  if (p === "/v1/tvlink/approve") return tlApprove(request, env);
  return tlJson({ ok: false, error: "not_found" }, 404);
}

/* ------------------------------------------------------------------ the page */
function tlPage(env) {
  const red = MH_BRAND.red;
  return `<!doctype html>
<html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<meta name="theme-color" content="#0b0c0f">
<title>Sign in to MovieHouse on your TV</title>
<style>
*{box-sizing:border-box}html,body{margin:0;background:#0b0c0f;color:#fff;font:16px/1.45 -apple-system,BlinkMacSystemFont,"Segoe UI",Roboto,Inter,Arial,sans-serif;-webkit-font-smoothing:antialiased}
.wrap{min-height:100vh;display:flex;align-items:flex-start;justify-content:center;padding:28px 18px 40px;background:radial-gradient(1200px 500px at 50% -10%,rgba(229,9,20,.20),transparent 60%)}
.card{width:100%;max-width:420px}
.brand{display:flex;align-items:center;gap:12px;margin:6px 0 26px}
.brand img{width:40px;height:40px;border-radius:10px}.brand b{font-size:20px;letter-spacing:.2px}
h1{font-size:26px;line-height:1.2;margin:0 0 8px}p.sub{color:#b8b9bf;margin:0 0 22px}
label{display:block;font-size:13px;color:#b8b9bf;margin:14px 0 6px}
input{width:100%;padding:14px 14px;border-radius:12px;border:1px solid #2a2b31;background:#16171b;color:#fff;font-size:17px;outline:none}
input:focus{border-color:${red};box-shadow:0 0 0 3px rgba(229,9,20,.25)}
input.code{text-transform:uppercase;letter-spacing:6px;font-size:24px;text-align:center;font-weight:600}
button{width:100%;margin-top:20px;padding:15px;border:0;border-radius:12px;background:${red};color:#fff;font-size:17px;font-weight:600;cursor:pointer}
button:disabled{opacity:.55}
button.ghost,a.btn{background:transparent;border:1px solid #2a2b31;color:#fff;margin-top:12px}
a.btn{display:block;width:100%;padding:14px;border-radius:12px;text-align:center;text-decoration:none;font-size:16px;font-weight:600}
a.link{color:#fff;text-decoration:underline;text-underline-offset:3px;cursor:pointer}
.err{color:#ff8a8a;margin-top:14px;min-height:1px}.note{color:#7a7b83;font-size:13px;margin-top:16px}
.rules{list-style:none;padding:0;margin:10px 0 0;color:#7a7b83;font-size:13px;display:grid;grid-template-columns:1fr 1fr;gap:4px 10px}
.rules li.ok{color:#46d369}.rules li:before{content:"";display:inline-block;width:6px;height:6px;border-radius:3px;background:currentColor;margin-right:8px;vertical-align:middle}
.dev{display:flex;align-items:center;justify-content:space-between;gap:10px;padding:12px 14px;border:1px solid #2a2b31;border-radius:12px;margin-top:10px;background:#16171b}
.dev small{display:block;color:#7a7b83}.dev button{width:auto;margin:0;padding:9px 14px;font-size:14px}
.done{text-align:center;padding-top:30px}.tick{width:72px;height:72px;margin:0 auto 18px}
.hide{display:none}.who{color:#b8b9bf;margin:-6px 0 6px;font-size:14px}
</style></head>
<body><div class="wrap"><div class="card">
<div class="brand"><img src="/assets/logo.png" alt=""><b>MovieHouse</b></div>
<div id="v"></div>
</div></div>
<script>
(function(){
var S={code:"",email:"",password:"",next:"",device:"TV",step:"code",busy:false};
var v=document.getElementById("v");
var RULES=[["length","6 or more characters"],["upper","An uppercase letter"],["lower","A lowercase letter"],["digit","A number"],["symbol","A symbol"],["space","No spaces"]];
function esc(s){return String(s==null?"":s).replace(/[&<>"']/g,function(c){return {"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]})}
function norm(c){return String(c||"").toUpperCase().replace(/[^A-Z0-9]/g,"")}
function post(path,body){return fetch(path,{method:"POST",headers:{"content-type":"application/json"},body:JSON.stringify(body)}).then(function(r){return r.json().catch(function(){return {ok:false,errorCode:"network"}})},function(){return {ok:false,errorCode:"network"}})}
function act(action,extra){var b={code:S.code,action:action,email:S.email};for(var k in extra)b[k]=extra[k];return post("/v1/tvlink/act",b)}
function msg(r){var c=r.errorCode||r.error||"";var m={
bad_password:"Wrong password."+(r.left!=null?" "+r.left+" tries left.":""),too_many_attempts:"Too many tries. Wait a few minutes and try again.",
weak_password:"The password does not meet the rules below.",email_taken:"This e-mail already has an account. Enter its password.",
bad_code:"That code is not right.",wrong_code:"That code is not right."+(r.left!=null?" "+r.left+" tries left.":""),code_expired:"That code has run out. Ask for a new one.",expired:"That code has run out. Ask for a new one.",
bad_email:"Enter a valid e-mail address.",invalid_email:"Enter a valid e-mail address.",disposable_email:"Use a permanent e-mail address.",disposable:"Use a permanent e-mail address.",
too_soon:"Please wait a minute before asking for another code.",cooldown:"Please wait a minute before asking for another code.",rate_limited:"Too many requests. Try again later.",too_many:"Too many requests. Try again later.",
mail_failed:"We could not send the e-mail. Try again in a moment.",banned:"This account is blocked.",signups_closed:"New accounts are closed right now.",maintenance:"MovieHouse is being updated. Try again soon.",
no_account:"No account uses this e-mail.",link_expired:"This TV code has run out. A new code is on your TV now.",link_used:"This TV is already signed in.",network:"No connection. Check the internet and try again."};
return (r.message&&(c==="maintenance"||c==="signups_closed"))?r.message:(m[c]||("Something went wrong ("+esc(c||"unknown")+")."))}
function rulesHtml(pw){return '<ul class="rules">'+RULES.map(function(x){var bad=fails(pw).indexOf(x[0])>=0;return '<li class="'+(bad?"":"ok")+'">'+x[1]+"</li>"}).join("")+"</ul>"}
function fails(s){var f=[];if(s.length<6)f.push("length");if(!/[A-Z]/.test(s))f.push("upper");if(!/[a-z]/.test(s))f.push("lower");if(!/[0-9]/.test(s))f.push("digit");if(!/[^A-Za-z0-9]/.test(s))f.push("symbol");if(/\\s/.test(s))f.push("space");return f}
function render(h){v.innerHTML=h;var i=v.querySelector("input");if(i)i.focus()}
function err(t){var e=document.getElementById("err");if(e)e.textContent=t||""}
function busy(on){S.busy=on;var b=v.querySelectorAll("button");for(var i=0;i<b.length;i++)b[i].disabled=on}
function form(onsubmit){var f=v.querySelector("form");if(f)f.onsubmit=function(e){e.preventDefault();if(!S.busy)onsubmit()}}
function who(){return '<div class="who">'+esc(S.email)+"</div>"}
// Android with the MovieHouse app: one tap opens the same code inside the app (signed in there
// already = one confirmation, no password). Without the app the browser comes back here.
var NOAPP=/[?&]noapp=1/.test(location.search), ANDROID=/Android/i.test(navigator.userAgent);
function appBtn(){if(!ANDROID||NOAPP||!S.code)return "";var back=location.origin+"/link?c="+S.code+"&noapp=1";
return '<a class="ghost btn" href="intent://link?c='+S.code+'#Intent;scheme=moviehouse;package=${TL_PKG};S.browser_fallback_url='+encodeURIComponent(back)+';end">Have the MovieHouse app? Open it there</a>'}

function stepCode(prefill){render('<h1>Sign in on your TV</h1><p class="sub">Enter the code shown on your TV.</p><form><label for="c">TV code</label><input id="c" class="code" maxlength="9" autocomplete="one-time-code" autocapitalize="characters" value="'+esc(prefill||"")+'"><button>Continue</button><div class="err" id="err"></div></form>');
form(function(){var c=norm(document.getElementById("c").value);if(c.length!==8){err("The code has 8 letters and numbers.");return}busy(true);post("/v1/tvlink/check",{code:c}).then(function(r){busy(false);if(!r.ok){err(r.error==="used"?"This TV is already signed in.":"This code has run out. Check the code on your TV.");return}S.code=c;S.device=r.device||"TV";stepEmail()})})}
function stepEmail(){render('<h1>Sign in or create your account</h1><p class="sub">Your TV ('+esc(S.device)+') signs in as soon as you finish here.</p><form><label for="e">E-mail</label><input id="e" type="email" autocomplete="email" inputmode="email" value="'+esc(S.email)+'"><button>Continue</button><div class="err" id="err"></div></form>'+appBtn());
form(function(){S.email=document.getElementById("e").value.trim();if(S.email.indexOf("@")<1){err("Enter your e-mail address.");return}busy(true);act("start").then(function(r){busy(false);if(!r.ok){err(msg(r));return}S.next=r.next;if(r.next==="password")stepPassword();else if(r.next==="create")stepNewPassword("create");else stepNewPassword("set")})})}
function stepPassword(){render('<h1>Enter your password</h1>'+who()+'<form><label for="p">Password</label><input id="p" type="password" autocomplete="current-password"><button>Sign in on TV</button><div class="err" id="err"></div></form><p class="note"><a class="link" id="fg">Forgot password?</a> &nbsp;&middot;&nbsp; <a class="link" id="ch">Use another e-mail</a></p>');
document.getElementById("fg").onclick=forgot;document.getElementById("ch").onclick=stepEmail;
form(function(){S.password=document.getElementById("p").value;if(!S.password){err("Enter your password.");return}login()})}
function login(){busy(true);act("login",{password:S.password}).then(function(r){busy(false);if(r.ok&&r.done)return done(false);if(r.errorCode==="device_limit"||r.error==="device_limit")return stepDevices(r);err(msg(r))})}
function stepDevices(r){var list=(r.deviceList||[]).map(function(d){return '<div class="dev"><div>'+esc(d.name||"Device")+'<small>'+esc(d.platform||"")+'</small></div><button data-id="'+esc(d.id)+'">Remove</button></div>'}).join("");
render('<h1>Too many devices</h1><p class="sub">This account is on '+esc(r.maxDevices||"")+' devices already. Remove one to sign in on your TV.</p>'+list+'<div class="err" id="err"></div><button class="ghost" id="bk">Back</button>');
document.getElementById("bk").onclick=stepPassword;
Array.prototype.forEach.call(v.querySelectorAll(".dev button"),function(b){b.onclick=function(){busy(true);act("release",{password:S.password,deviceId:b.getAttribute("data-id")}).then(function(x){busy(false);if(!x.ok){err(msg(x));return}login()})}})}
function stepNewPassword(kind){var t=kind==="create"?"Create your account":"Set a password";var s=kind==="create"?"Choose a password for "+esc(S.email)+". We will e-mail you a code to confirm it is yours.":"This account has no password yet. Choose one; we will e-mail you a code.";
render('<h1>'+t+'</h1><p class="sub">'+s+'</p><form><label for="p">Password</label><input id="p" type="password" autocomplete="new-password"><div id="rl">'+rulesHtml("")+'</div><label for="p2">Password again</label><input id="p2" type="password" autocomplete="new-password"><button>Continue</button><div class="err" id="err"></div></form><p class="note"><a class="link" id="ch">Use another e-mail</a></p>');
var p=document.getElementById("p");p.oninput=function(){document.getElementById("rl").innerHTML=rulesHtml(p.value)};document.getElementById("ch").onclick=stepEmail;
form(function(){var a=p.value,b=document.getElementById("p2").value;if(fails(a).length){err("The password does not meet the rules.");return}if(a!==b){err("The two passwords are different.");return}S.password=a;busy(true);
act(kind==="create"?"signup":"setcode",kind==="create"?{password:a}:{}).then(function(r){busy(false);if(r.errorCode==="email_taken")return stepPassword();if(!r.ok){err(msg(r));return}stepOtp(kind)})})}
function stepOtp(kind){render('<h1>Check your e-mail</h1><p class="sub">We sent a 6-digit code to '+esc(S.email)+'.</p><form><label for="o">Code</label><input id="o" class="code" inputmode="numeric" maxlength="6" autocomplete="one-time-code"><button>Confirm and sign in on TV</button><div class="err" id="err"></div></form><p class="note">No e-mail? Check spam, or <a class="link" id="rs">send it again</a>.</p>');
document.getElementById("rs").onclick=function(){busy(true);(kind==="create"?act("signup",{password:S.password}):kind==="reset"?act("forgot"):act("setcode")).then(function(r){busy(false);err(r.ok?"A new code is on its way.":msg(r))})};
form(function(){var o=document.getElementById("o").value.replace(/\\D/g,"");if(o.length!==6){err("The code has 6 digits.");return}busy(true);
var p=kind==="create"?act("verify",{otp:o}):kind==="reset"?act("reset",{otp:o,password:S.password}):act("set",{otp:o,password:S.password});
p.then(function(r){busy(false);if(r.ok&&r.done)return done(kind==="create");if(r.errorCode==="device_limit"||r.error==="device_limit")return stepDevices(r);err(msg(r))})})}
function forgot(){render('<h1>Reset your password</h1>'+who()+'<form><label for="p">New password</label><input id="p" type="password" autocomplete="new-password"><div id="rl">'+rulesHtml("")+'</div><label for="p2">New password again</label><input id="p2" type="password" autocomplete="new-password"><button>Send me a code</button><div class="err" id="err"></div></form><p class="note"><a class="link" id="bk">Back</a></p>');
var p=document.getElementById("p");p.oninput=function(){document.getElementById("rl").innerHTML=rulesHtml(p.value)};document.getElementById("bk").onclick=stepPassword;
form(function(){var a=p.value,b=document.getElementById("p2").value;if(fails(a).length){err("The password does not meet the rules.");return}if(a!==b){err("The two passwords are different.");return}S.password=a;busy(true);act("forgot").then(function(r){busy(false);if(!r.ok){err(msg(r));return}stepOtp("reset")})})}
function done(isNew){render('<div class="done"><svg class="tick" viewBox="0 0 72 72" fill="none"><circle cx="36" cy="36" r="34" stroke="${red}" stroke-width="3"/><path d="M22 37l9 9 19-20" stroke="#fff" stroke-width="4" stroke-linecap="round" stroke-linejoin="round"/></svg><h1>'+(isNew?"Welcome to MovieHouse":"Your TV is signed in")+'</h1><p class="sub">Look at your TV. You can put your phone away.</p></div>')}
var q=norm(new URLSearchParams(location.search).get("c"));
if(q.length===8){post("/v1/tvlink/check",{code:q}).then(function(r){if(r.ok){S.code=q;S.device=r.device||"TV";stepEmail()}else{stepCode(q);err(r.error==="used"?"This TV is already signed in.":"This code has run out. Check the code on your TV.")}})}else stepCode("");
})();
</script></body></html>`;
}

export default { tvlinkRoute, tlNormCode };
