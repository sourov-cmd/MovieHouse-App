/**
 * Security hardening of mh-account (build mh-account-2026-10-02-hardening):
 *  - /v1/admin/login/session no longer turns an app token into an admin session (401 password_required).
 *  - /v1/internal/session-check answers moviehouse-api "is this session real?" (200 / 401, POST only).
 *  - config api_auth defaults to "off".
 *  - downloads dlPickSource forwards the caller's Bearer token to the api.
 * D1 = node:sqlite with every migration; Brevo and the api are stubs.
 * Run: node --experimental-sqlite hardening.test.mjs
 */
import { DatabaseSync } from "node:sqlite";
import { readFileSync, readdirSync } from "node:fs";
import worker from "./account-worker.js";
import { mhConfigSet, mhConfigResetCache } from "./config.js";

const db = new DatabaseSync(":memory:");
for (const f of readdirSync(new URL("./migrations/", import.meta.url)).sort()) {
  const sql = readFileSync(new URL("./migrations/" + f, import.meta.url), "utf8");
  try { db.exec(sql); } catch (e) { console.log("migration", f, "note:", e.message.slice(0, 80)); }
}
const STORE = {
  prepare(sql) {
    let args = [];
    const api = {
      bind(...a) { args = a; return api; },
      async first() { return db.prepare(sql).get(...args) ?? null; },
      async all() { return { results: db.prepare(sql).all(...args) }; },
      async run() { return db.prepare(sql).run(...args); },
    };
    return api;
  },
};
let lastCode = null, mails = 0; const playCalls = [];
globalThis.fetch = async (url, init) => {
  if (String(url).includes("api.brevo.com")) {
    mails++;
    lastCode = (JSON.parse(init.body).textContent.match(/\b(\d{6})\b/) || [])[1];
    return new Response(JSON.stringify({ messageId: "x" }), { status: 201 });
  }
  if (String(url).startsWith("https://api.sourovstore.dev/v1/play/")) {
    playCalls.push({ url: String(url), auth: (init && init.headers && (init.headers.authorization || init.headers.Authorization)) || null });
    return new Response(JSON.stringify({ title: "T", year: 2020, sources: [{ id: "s1", url: "https://cdn.example/x.mp4", type: "mp4", quality: "1080p", status: 200 }] }), { status: 200 });
  }
  throw new Error("unexpected fetch " + url);
};
const KV = new Map();
const APK = {
  async get(k, type) { const v = KV.get(k); if (v == null) return null; return type === "json" ? JSON.parse(v) : v; },
  async list() { return { keys: [], list_complete: true }; },
};
const env = {
  USE_AUTH: "1", USE_DOWNLOADS: "1", USE_ADMIN: "1", AUTH_SALT: "test-salt-0123456789", BREVO_API_KEY: "k",
  MAIL_FROM: "no-reply@sourovstore.dev", MAIL_FROM_NAME: "MovieHouse", STORE, APK,
  PUBLIC_BASE: "https://account.sourovstore.dev", ADMIN_EMAILS: "viewer1@example.com",
};
const ctx = { waitUntil() {} };
let pass = 0, fail = 0;
const ok = (c, m) => { if (c) { pass++; } else { fail++; console.log("FAIL:", m); } };

async function call(method, path, body, headers = {}) {
  const r = await worker.fetch(new Request("https://account.sourovstore.dev" + path, {
    method, headers: { "content-type": "application/json", "cf-connecting-ip": "1.2.3.4", ...headers },
    body: body ? JSON.stringify(body) : undefined,
  }), env, ctx);
  const t = await r.text();
  let j; try { j = JSON.parse(t); } catch { j = t; }
  return { s: r.status, j, h: r.headers };
}
const TVDEV = { id: "and-tvdevice000000000000000000000001", key: "tvkey1", name: "Google TV Emulator", platform: "tv", appVersion: 61 };
const TVH = { "x-app-variant": "tv", "x-client-version": "3", "x-app-version": "61" };

// signups open, like live
await mhConfigSet(env, "signups_open", "1").catch(() => {});
mhConfigResetCache();

// ---- page
let r = await call("GET", "/link?c=ABCD2345");
ok(r.s === 200 && typeof r.j === "string" && r.j.includes("Sign in on your TV"), "page served");
ok(r.h.get("content-security-policy")?.includes("default-src 'none'"), "page CSP");
ok(!r.j.includes("\\u") && !/[\u{1F300}-\u{1FAFF}]/u.test(r.j), "no emoji in page");

// ---- 1. NEW ACCOUNT from the phone
r = await call("POST", "/v1/tvlink/start", { device: TVDEV }, TVH);
ok(r.s === 200 && r.j.ok && /^[A-HJ-NP-Z2-9]{8}$/.test(r.j.code) && r.j.poll.length === 64, "start " + JSON.stringify(r.j));
ok(r.j.url === "https://account.sourovstore.dev/link?c=" + r.j.code && r.j.expiresIn === 600, "start url/expiry");
const A = r.j;
r = await call("POST", "/v1/tvlink/poll", { code: A.code, poll: A.poll });
ok(r.j.ok && r.j.status === "waiting", "poll waiting");
r = await call("POST", "/v1/tvlink/poll", { code: A.code, poll: "f".repeat(64) });
ok(r.s === 404 && !r.j.ok, "poll wrong secret refused");
r = await call("POST", "/v1/tvlink/check", { code: A.code.toLowerCase().slice(0, 4) + "-" + A.code.slice(4) });
ok(r.j.ok && r.j.device === "Google TV Emulator", "check (dash/lowercase) " + JSON.stringify(r.j));
r = await call("POST", "/v1/tvlink/act", { code: A.code, action: "start", email: "viewer1@example.com" });
ok(r.j.ok && r.j.next === "create", "act start → create " + JSON.stringify(r.j));
r = await call("POST", "/v1/tvlink/act", { code: A.code, action: "signup", email: "viewer1@example.com", password: "weak" });
ok(!r.j.ok && r.j.errorCode === "weak_password" && Array.isArray(r.j.rules), "weak password rules");
r = await call("POST", "/v1/tvlink/act", { code: A.code, action: "signup", email: "viewer1@example.com", password: "Good#Pass1" });
ok(r.j.ok && mails === 1 && lastCode, "signup mails a code " + JSON.stringify(r.j));
r = await call("POST", "/v1/tvlink/act", { code: A.code, action: "verify", email: "viewer1@example.com", otp: "000000" });
ok(!r.j.ok && (r.j.errorCode === "wrong_code"), "wrong otp " + JSON.stringify(r.j));
r = await call("POST", "/v1/tvlink/act", { code: A.code, action: "verify", email: "viewer1@example.com", otp: lastCode });
ok(r.j.ok && r.j.done && r.j.isNew && !("token" in r.j), "verify → done, no token to page " + JSON.stringify(r.j));
r = await call("POST", "/v1/tvlink/act", { code: A.code, action: "start", email: "x@gmail.com" });
ok(!r.j.ok && r.j.errorCode === "link_used", "used link refuses more steps");
r = await call("POST", "/v1/tvlink/poll", { code: A.code, poll: A.poll });
ok(r.j.ok && r.j.status === "done" && r.j.email === "viewer1@example.com" && r.j.session?.token?.length === 64, "TV collects session");
ok(r.j.session.user?.email === "viewer1@example.com" && r.j.session.entitlement, "session has user + entitlement");
const tok = r.j.session.token;

/* ===== hardening (owner approved 2026-10-02) ===== */
const B = { authorization: "Bearer " + tok };
const SC = "/v1/internal/session-check";
// session-check: real token → 200, regardless of the app version gate (no version headers at all)
r = await call("POST", SC, {}, B);
ok(r.s === 200 && r.j.ok === true && typeof r.j.userId === "string", "session-check valid token 200 " + JSON.stringify(r.j));
r = await call("POST", SC, {}, { ...B, "x-app-version": "1" });
ok(r.s === 200, "session-check ignores old app version (outside version gate) " + r.s);
r = await call("POST", SC, {});
ok(r.s === 401 && r.j.error === "unauthorized", "session-check no token 401");
r = await call("POST", SC, {}, { authorization: "Bearer " + "a".repeat(64) });
ok(r.s === 401, "session-check fake token 401");
r = await call("POST", SC, {}, { authorization: "Bearer xyz" });
ok(r.s === 401, "session-check malformed 401");
r = await call("GET", SC, null, B);
ok(r.s === 405, "session-check GET 405");
// banned → 403 (api counts anything but 200 as no account)
db.prepare("UPDATE users SET status='banned' WHERE email='viewer1@example.com'").run();
r = await call("POST", SC, {}, B);
ok(r.s === 403 && r.j.error === "banned", "session-check banned 403");
db.prepare("UPDATE users SET status='active' WHERE email='viewer1@example.com'").run();
r = await call("POST", SC, {}, B);
ok(r.s === 200, "session-check active again 200");

// admin back door: even an ADMIN_EMAILS user's app token no longer opens the panel
r = await call("POST", "/v1/admin/login/session", {}, B);
ok(r.s === 401 && r.j.ok === false && r.j.error === "password_required" && !("token" in r.j), "login/session blocked " + JSON.stringify(r.j));
const aud = db.prepare("SELECT * FROM admin_audit ORDER BY rowid DESC LIMIT 1").get();
ok(aud && aud.action === "admin_login_session_blocked", "blocked attempt audited " + JSON.stringify(aud));
ok(db.prepare("SELECT COUNT(*) n FROM admin_sessions").get().n === 0, "no admin session was created");
r = await call("POST", "/v1/admin/login/session", {});
ok(r.s === 401 && r.j.error === "password_required", "login/session without token 401");

// config: api_auth is a known key now, default off (the live value is not changed by a deploy)
const { mhConfig, MH_CONFIG_DEFAULTS } = await import("./config.js");
mhConfigResetCache();
ok(MH_CONFIG_DEFAULTS.api_auth === "off" && (await mhConfig(env, true)).api_auth === "off", "api_auth default off");
ok(await mhConfigSet(env, "api_auth", "on"), "api_auth settable");
mhConfigResetCache();
ok((await mhConfig(env, true)).api_auth === "on", "api_auth reads back on");
await mhConfigSet(env, "api_auth", "off"); mhConfigResetCache();

// downloads: the server-side /v1/play call carries the caller's own token
r = await call("POST", "/v1/downloads/authorize", { type: "movie", id: "550" }, { ...B, ...TVH });
ok(r.j.ok === true, "authorize ok " + JSON.stringify(r.j).slice(0, 160));
ok(playCalls.length === 1 && playCalls[0].auth === "Bearer " + tok, "play call forwarded token " + JSON.stringify(playCalls));

// health shows the new build, nothing else moved
r = await call("GET", "/v1/account/health");
ok(r.s === 200 && r.j.ok === true, "health public ok");
const W = readFileSync(new URL("./account-worker.js", import.meta.url), "utf8");
ok(/const BUILD = "mh-account-\d{4}-\d{2}-\d{2}-[a-z0-9-]+"/.test(W), "build string");
ok(W.indexOf('"/v1/internal/session-check"') < W.indexOf("mhVersionGate(request, env)"), "session-check routed before the version gate");

console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
