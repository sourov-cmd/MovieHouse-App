/**
 * End-to-end test of the TV phone sign-in and the TV release line, against the LIVE
 * mh-account code (D1 = node:sqlite with every migration, Brevo = a stub that keeps the code).
 * Run: node --experimental-sqlite tvlink.test.mjs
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
let lastCode = null, mails = 0;
globalThis.fetch = async (url, init) => {
  if (String(url).includes("api.brevo.com")) {
    mails++;
    lastCode = (JSON.parse(init.body).textContent.match(/\b(\d{6})\b/) || [])[1];
    return new Response(JSON.stringify({ messageId: "x" }), { status: 201 });
  }
  throw new Error("unexpected fetch " + url);
};
const KV = new Map();
const APK = {
  async get(k, type) { const v = KV.get(k); if (v == null) return null; return type === "json" ? JSON.parse(v) : v; },
  async list() { return { keys: [], list_complete: true }; },
};
const env = {
  USE_AUTH: "1", USE_DOWNLOADS: "1", AUTH_SALT: "test-salt-0123456789", BREVO_API_KEY: "k",
  MAIL_FROM: "no-reply@sourovstore.dev", MAIL_FROM_NAME: "MovieHouse", STORE, APK,
  PUBLIC_BASE: "https://account.sourovstore.dev", ADMIN_EMAILS: "owner@x.dev",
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
r = await call("POST", "/v1/tvlink/poll", { code: A.code, poll: A.poll });
ok(r.s === 404, "session handed over only once");
r = await call("GET", "/v1/auth/me", null, { authorization: "Bearer " + tok, ...TVH });
ok(r.j.ok && r.j.user.email === "viewer1@example.com", "token works on /v1/auth/me " + JSON.stringify(r.j).slice(0, 120));
let dev = db.prepare("SELECT * FROM devices WHERE id = ?").get(TVDEV.id);
ok(dev && dev.platform === "tv" && dev.name === "Google TV Emulator" && dev.device_key === "tvkey1", "session is the TV's own device slot");

// ---- 2. EXISTING ACCOUNT, password
r = await call("POST", "/v1/tvlink/start", { device: TVDEV }, TVH);
const B = r.j;
r = await call("POST", "/v1/tvlink/act", { code: B.code, action: "start", email: "viewer1@example.com" });
ok(r.j.ok && r.j.next === "password", "existing → password");
r = await call("POST", "/v1/tvlink/act", { code: B.code, action: "login", email: "viewer1@example.com", password: "Wrong#Pass1" });
ok(!r.j.ok && r.j.errorCode === "bad_password" && typeof r.j.left === "number", "bad password " + JSON.stringify(r.j));
r = await call("POST", "/v1/tvlink/act", { code: B.code, action: "login", email: "viewer1@example.com", password: "Good#Pass1" });
ok(r.j.ok && r.j.done && !r.j.isNew, "login → done");
r = await call("POST", "/v1/tvlink/poll", { code: B.code, poll: B.poll });
ok(r.j.status === "done" && r.j.session.token, "collected");
const devCount = db.prepare("SELECT COUNT(*) n FROM devices WHERE user_id = (SELECT id FROM users WHERE email='viewer1@example.com') AND revoked = 0").get().n;
ok(devCount === 1, "same TV signing in again keeps one slot (" + devCount + ")");

// ---- 3. DEVICE LIMIT, release from the page
for (let i = 0; i < 2; i++) await call("POST", "/v1/auth/password/login", { email: "viewer1@example.com", password: "Good#Pass1", device: { id: "phone" + i, key: "pk" + i, name: "Phone " + i, platform: "android" } }, { "x-app-version": "61" });
const TV2 = { ...TVDEV, id: "and-tvdevice2", key: "tvkey2", name: "Living room TV" };
r = await call("POST", "/v1/tvlink/start", { device: TV2 }, TVH);
const C = r.j;
r = await call("POST", "/v1/tvlink/act", { code: C.code, action: "login", email: "viewer1@example.com", password: "Good#Pass1" });
ok(!r.j.ok && (r.j.errorCode === "device_limit" || r.j.error === "device_limit") && r.j.deviceList?.length === 3, "device limit");
r = await call("POST", "/v1/tvlink/act", { code: C.code, action: "release", email: "viewer1@example.com", password: "Good#Pass1", deviceId: "phone0" });
ok(r.j.ok, "release a device " + JSON.stringify(r.j));
r = await call("POST", "/v1/tvlink/act", { code: C.code, action: "login", email: "viewer1@example.com", password: "Good#Pass1" });
ok(r.j.ok && r.j.done, "login after release");

// ---- 4. FORGOT PASSWORD from the page
r = await call("POST", "/v1/tvlink/start", { device: TVDEV }, TVH);
const D = r.j;
await new Promise((res) => setTimeout(res, 10));
db.prepare("UPDATE auth_codes SET created = created - 120000").run(); // past the 60 s resend gap
r = await call("POST", "/v1/tvlink/act", { code: D.code, action: "forgot", email: "viewer1@example.com" });
ok(r.j.ok, "forgot sends code " + JSON.stringify(r.j));
r = await call("POST", "/v1/tvlink/act", { code: D.code, action: "reset", email: "viewer1@example.com", otp: lastCode, password: "New#Pass22" });
ok(r.j.ok && r.j.done, "reset → done " + JSON.stringify(r.j));
r = await call("POST", "/v1/tvlink/poll", { code: D.code, poll: D.poll });
ok(r.j.status === "done", "collected after reset");
r = await call("GET", "/v1/auth/me", null, { authorization: "Bearer " + tok, ...TVH });
ok(!r.j.ok, "reset revoked the older sessions (auth.js rule kept)");

// ---- 5. expiry, bad input, unknown action
r = await call("POST", "/v1/tvlink/start", { device: TVDEV }, TVH);
const E = r.j;
db.prepare("UPDATE tv_links SET expires = 1 WHERE code = ?").run(E.code);
r = await call("POST", "/v1/tvlink/poll", { code: E.code, poll: E.poll });
ok(r.s === 410 && r.j.error === "expired", "expired poll");
r = await call("POST", "/v1/tvlink/act", { code: E.code, action: "start", email: "a@b.co" });
ok(r.j.errorCode === "link_expired", "expired act");
r = await call("POST", "/v1/tvlink/start", { device: {} }, TVH);
ok(r.s === 400, "start without device refused");
r = await call("POST", "/v1/tvlink/start", { device: TVDEV }, TVH);
r = await call("POST", "/v1/tvlink/act", { code: r.j.code, action: "me", email: "a@b.co" });
ok(r.s === 400 && r.j.errorCode === "bad_action", "only listed actions");
r = await call("GET", "/v1/tvlink/start");
ok(r.s === 404, "GET on api refused");

// ---- 6. TV RELEASE LINE + gates; the phone's answers unchanged
await mhConfigSet(env, "latest_version", "61"); await mhConfigSet(env, "latest_name", "1.2.39");
await mhConfigSet(env, "force_all_updates", "1"); await mhConfigSet(env, "apk_sha256", "phone-sha");
mhConfigResetCache();
r = await call("GET", "/v1/app/latest", null, { "x-app-version": "61" });
ok(r.j.ok && r.j.versionCode === 61 && r.j.app === undefined && r.j.url.endsWith("/download"), "phone latest unchanged " + JSON.stringify(r.j));
r = await call("GET", "/v1/app/latest?app=tv", null, TVH);
ok(r.j.ok === false && r.j.app === "tv" && r.j.error === "no_release", "tv latest with no record");
KV.set("tv/latest.json", JSON.stringify({ key: "tv/MovieHouse-TV-1.1.0-2.apk", parts: 6, name: "1.1.0", code: 2, size: 3974295, sha256: "abc" }));
await new Promise((res) => setTimeout(res, 5));
// in-isolate cache is 60 s: a fresh import would see it; emulate by waiting the cache out
const appmod = await import("./app.js");
r = await appmod.appLatestTv(new Request("https://x/v1/app/latest?app=tv", { headers: TVH }), { ...env, APK: { async get() { return JSON.parse(KV.get("tv/latest.json")); } } });
// note: cache may hold {} from the previous call; test the function directly through a cold copy below
const cold = await import("./app.js?cold=1");
r = await cold.appLatestTv(new Request("https://x/v1/app/latest?app=tv", { headers: TVH }), env);
let jj = await r.json();
ok(jj.ok && jj.app === "tv" && jj.versionCode === 2 && jj.url === "https://account.sourovstore.dev/tv" && jj.sha256 === "abc" && jj.minVersion === 0, "tv latest from tv/latest.json " + JSON.stringify(jj));
// phone gate: an old phone is blocked, a TV with the old core number is NOT (min 0 on the TV line)
await mhConfigSet(env, "latest_version", "62"); mhConfigResetCache();
r = await call("GET", "/v1/auth/me", null, { authorization: "Bearer x", "x-app-version": "61" });
ok(r.s === 426, "phone 61 gated when 62 is out (unchanged rule)");
const g = await cold.mhVersionGate(new Request("https://x/v1/auth/me", { headers: { ...TVH, "x-app-version": "61" } }), env);
ok(g === null, "TV not locked out by the phone's release");
KV.set("tv/latest.json", JSON.stringify({ key: "tv/x.apk", parts: 1, name: "1.2.0", code: 3, min: 4 }));
const cold2 = await import("./app.js?cold=2");
const g2 = await cold2.mhVersionGate(new Request("https://x/v1/auth/me", { headers: TVH }), env);
ok(g2 && g2.status === 426, "TV gated on its own min");

console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
