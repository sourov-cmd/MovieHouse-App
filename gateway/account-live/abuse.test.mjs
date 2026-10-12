/**
 * Signups & Abuse page + Brevo multi-account failover (2026-10-13).
 * Run:  node --experimental-sqlite abuse.test.mjs
 */
import { DatabaseSync } from "node:sqlite";
import { readFileSync, readdirSync } from "node:fs";
import { adminRoute } from "./admin.js";
import { ahSendCode, mhBrevoReset, mhEmailFlags } from "./auth.js";
import { abOverview, abBlock, abValidIp, abResetCache } from "./abuse.js";
import { mhConfigResetCache } from "./config.js";

const db = new DatabaseSync(":memory:");
for (const f of readdirSync(new URL("./migrations/", import.meta.url)).sort())
  db.exec(readFileSync(new URL("./migrations/" + f, import.meta.url), "utf8"));
db.exec("CREATE TABLE IF NOT EXISTS gw_seen (hour INTEGER NOT NULL, kind TEXT NOT NULL, ip TEXT NOT NULL, ua TEXT NOT NULL, n INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (hour, kind, ip, ua))");
const STORE = {
  prepare(sql) {
    let args = [];
    const api = {
      bind(...a) { args = a; return api; },
      first() { return db.prepare(sql).get(...args) ?? null; },
      all() { return { results: db.prepare(sql).all(...args) }; },
      run() { return db.prepare(sql).run(...args); },
    };
    return api;
  },
};

let pass = 0, fail = 0;
const check = (n, c, extra = "") => { c ? pass++ : fail++; console.log(`${c ? "✅" : "❌"} ${n}${extra ? "  — " + extra : ""}`); };

/* ---------------- Brevo stub: per-key behaviour ---------------- */
const brevo = { sent: [], status: {}, credits: {} };
globalThis.fetch = async (url, init) => {
  const u = String(url);
  const key = init?.headers?.["api-key"];
  if (u.endsWith("/v3/smtp/email")) {
    const st = brevo.status[key] ?? 201;
    if (st === "throw") throw new Error("down");
    if (st < 300) brevo.sent.push({ key, from: JSON.parse(init.body).sender.email });
    return new Response(st < 300 ? "{}" : '{"code":"x"}', { status: st });
  }
  if (u.endsWith("/v3/account")) {
    return new Response(JSON.stringify({ email: "owner@example.com", plan: [{ type: "free", creditsType: "sendLimit", credits: brevo.credits[key] ?? 300 }] }), { status: 200 });
  }
  throw new Error("unexpected fetch " + u);
};

const base = { STORE, AUTH_SALT: "salt-for-tests-0123456789", MAIL_FROM: "no-reply@sourovstore.dev", MAIL_FROM_NAME: "MovieHouse" };

/* ---------------- failover ---------------- */
{
  mhBrevoReset(); brevo.sent = [];
  const env = { ...base, BREVO_API_KEY: "k1" };
  const r = await ahSendCode(env, "a@gmail.com", "123456");
  check("one account: sends exactly as before", r.ok && brevo.sent.length === 1 && brevo.sent[0].from === "no-reply@sourovstore.dev");

  mhBrevoReset(); brevo.sent = []; brevo.status = { k1: 402 };
  const r1 = await ahSendCode(env, "a@gmail.com", "123456");
  check("one account out of credits: honest failure (brevo_402)", !r1.ok && r1.why === "brevo_402");

  mhBrevoReset(); brevo.sent = []; brevo.status = { k1: 402 };
  const env2 = { ...base, BREVO_API_KEY: "k1", BREVO_API_KEY_2: "k2", MAIL_FROM_2: "no-reply@moviehouse.bond" };
  const r2 = await ahSendCode(env2, "a@gmail.com", "123456");
  check("first account out of credits → mail goes out from the second, with its own sender",
    r2.ok && r2.slot === 2 && brevo.sent.length === 1 && brevo.sent[0].from === "no-reply@moviehouse.bond", JSON.stringify(r2));
  brevo.sent = [];
  await ahSendCode(env2, "b@gmail.com", "123456");
  check("the empty account is skipped for a while (no wasted call)", brevo.sent.length === 1 && brevo.sent[0].key === "k2");

  mhBrevoReset(); brevo.sent = []; brevo.status = { k1: "throw" };
  const r3 = await ahSendCode(env2, "a@gmail.com", "123456");
  check("first account unreachable → second", r3.ok && r3.slot === 2);

  mhBrevoReset(); brevo.sent = []; brevo.status = { k1: 400 };
  const r4 = await ahSendCode(env2, "bad@", "123456");
  check("a bad address is not retried on another account (would only burn a credit)", !r4.ok && brevo.sent.length === 0 && r4.slot === 1);

  mhBrevoReset(); brevo.sent = []; brevo.status = {};
  const r5 = await ahSendCode(env2, "a@gmail.com", "123456");
  check("healthy: always the first account (its domain carries the reputation)", r5.ok && r5.slot === 1);

  mhBrevoReset(); brevo.status = {};
  const env3 = { ...base, BREVO_API_KEY: "k1", BREVO_API_KEY_2: "k2" };
  brevo.sent = [];
  brevo.status = { k1: 402 };
  const r6 = await ahSendCode(env3, "a@gmail.com", "123456");
  check("a second key without its own sender address is ignored", !r6.ok && brevo.sent.length === 0);
  brevo.status = {};
}

/* ---------------- email flags ---------------- */
check("flags: disposable", mhEmailFlags("x@mailinator.com").disposable === true);
check("flags: typo", mhEmailFlags("x@gamil.com").typo === "x@gmail.com");
check("flags: normal gmail", !mhEmailFlags("x@gmail.com").disposable && !mhEmailFlags("x@gmail.com").typo);

/* ---------------- IP validation ---------------- */
check("ip v4 ok", abValidIp("103.186.57.50") === "103.186.57.50");
check("ip v6 ok + lowercase", abValidIp("2001:DB8::1") === "2001:db8::1");
check("ip junk refused", abValidIp("1.2.3") === null && abValidIp("999.1.1.1") === null && abValidIp("on; DROP") === null && abValidIp("") === null);

/* ---------------- overview ---------------- */
const now = Date.UTC(2026, 9, 13, 6, 0);       // 12:00 Dhaka
const t = (h) => now - h * 3600_000;
const addUser = (id, email, { verified = 1, created = t(1), device = false, watched = false, seconds = 0 } = {}) => {
  db.prepare("INSERT INTO users (id,email,email_verified,status,created) VALUES (?,?,?,'active',?)").run(id, email, verified, created);
  if (device) db.prepare("INSERT INTO devices (id,user_id,name,first_seen,last_seen,device_key) VALUES (?,?,?,?,?,?)").run("d-" + id, id, "SM-A105F", created, created, typeof device === "string" ? device : "key-" + id);
  if (watched) db.prepare("INSERT INTO watch_progress (user_id,type,tmdb_id,season,episode,position_ms,duration_ms,updated) VALUES (?,?,?,?,?,?,?,?)").run(id, "movie", -5, 0, 0, 1000, 5000, created);
  if (seconds) for (const day of seconds > 500 ? ["2026-10-12", "2026-10-13"] : ["2026-10-13"])
    db.prepare("INSERT INTO activity_days (user_id,day,platform,device_id,seconds,opens,first_at,last_at) VALUES (?,?,?,?,?,?,?,?)").run(id, day, "android", "d-" + id, seconds, 1, created, created);
};
addUser("u1", "real1@gmail.com", { device: true, watched: true, seconds: 900 });
addUser("u2", "real2@gmail.com", { device: true, seconds: 900 });   // came back on a 2nd day, never watched
addUser("u3", "x@mailinator.com", { verified: 0 });
addUser("u4", "y@gamil.com", { verified: 0 });
addUser("u5", "z1@gmail.com", { device: "shared-key" });
addUser("u6", "z2@gmail.com", { device: "shared-key-2" });
db.prepare("INSERT INTO devices (id,user_id,name,first_seen,last_seen,device_key) VALUES ('d-x1','u6','P',1,1,'shared-key')").run();
db.prepare("INSERT INTO devices (id,user_id,name,first_seen,last_seen,device_key) VALUES ('d-x2','u1','P',1,1,'shared-key')").run();
addUser("old", "old@gmail.com", { created: now - 40 * 86400_000, device: true, watched: true });
for (const [i, e] of ["a@x.com", "b@x.com", "c@x.com"].entries())
  db.prepare("INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires) VALUES (?,?,?,?,?,?,?)").run("c" + i, e, "h", "login", "198.51.100.5", t(2), t(1));
for (const [i, e] of ["d@x.com", "e@x.com", "f@x.com"].entries())
  db.prepare("INSERT INTO auth_codes (id,email,code_hash,purpose,ip,created,expires) VALUES (?,?,?,?,?,?,?)").run("w" + i, e, "h", "login", "2a06:98c0:3600::103", t(2), t(1));
const hour = Math.floor(now / 3600_000);
db.prepare("INSERT INTO gw_seen VALUES (?,?,?,?,?)").run(hour, "none", "198.51.100.9", "MovieHouse-Android/1.2.43", 50);
db.prepare("INSERT INTO gw_seen VALUES (?,?,?,?,?)").run(hour - 1, "limited:play", "198.51.100.9", "MovieHouse-Android/1.2.43", 7);
db.prepare("INSERT INTO gw_seen VALUES (?,?,?,?,?)").run(hour - 30, "none", "203.0.113.1", "x", 999);   // older than 24 h

abResetCache(); mhConfigResetCache();
const env = { ...base, BREVO_API_KEY: "k1", BREVO_API_KEY_2: "k2", MAIL_FROM_2: "no-reply@moviehouse.bond" };
mhBrevoReset(); brevo.credits = { k1: 114, k2: 300 };
const o = await abOverview(env, now);
const today = o.series[o.series.length - 1];
check("14 days in the series, today last", o.series.length === 14 && today.day === "2026-10-13", today.day);
check("today: 6 sign-ups (the 40-day-old account is not counted)", today.signups === 6, JSON.stringify(today));
check("today: 4 verified, 4 on a phone, 1 watched, 2 came back, 2 active", today.verified === 4 && today.device === 4 && today.watched === 1 && today.returned === 2 && today.active === 2, JSON.stringify(today));
check("today: 1 disposable, 1 typo", today.disposable === 1 && today.typo === 1);
check("real share = (watched or came back) / sign-ups = 2/6 → 33%", o.realShare === 33, String(o.realShare));
check("verdict reads 'Mixed' at 33%", /^Mixed/.test(o.verdict), o.verdict);
check("non-gmail domains listed with flags", o.domains.some((d) => d.domain === "mailinator.com" && d.disposable) && o.domains.some((d) => d.domain === "gamil.com" && d.typo));
check("an IP asking codes for 3+ emails is listed", o.signupIps.some((r) => r.ip === "198.51.100.5" && r.emails === 3 && !r.via));
check("our website server's IP is labelled web, not suspicious", o.signupIps.some((r) => r.ip === "2a06:98c0:3600::103" && r.via === "web"));
check("a phone shared by 3 accounts is listed", o.sharedDevices.length === 1 && o.sharedDevices[0].accounts === 3, JSON.stringify(o.sharedDevices));
check("gateway: last 24 h only (50 none + 7 limited; the 999 from 30 h ago is gone)", o.gateway.last24h.noAccount === 50 && o.gateway.last24h.limited === 7, JSON.stringify(o.gateway.last24h));
check("Brevo: both accounts, 414 mails left of 600, keys never shown in full",
  o.brevo.accounts.length === 2 && o.brevo.creditsLeft === 414 && o.brevo.dailyLimit === 600 && !JSON.stringify(o.brevo).includes('"k1"'), JSON.stringify(o.brevo));
const o2 = await abOverview(env, now + 1000);
check("second call within a minute is served from memory (no D1 reads)", o2.cached === true);

/* ---------------- block list ---------------- */
mhConfigResetCache();
const b1 = await abBlock(env, { ip: "198.51.100.9" });
check("block an IP", b1.ok && b1.blockedIps.includes("198.51.100.9"));
const row = db.prepare("SELECT v FROM app_config WHERE k='blocked_ips'").get();
check("written where the gateway reads it", row && row.v === "198.51.100.9", row?.v);
const b2 = await abBlock(env, { ip: "2a06:98c0:3600::103" });
check("our own website server (Cloudflare) cannot be blocked", !b2.ok && b2.error === "cloudflare_ip");
const b3 = await abBlock(env, { ip: "nonsense" });
check("junk refused", !b3.ok && b3.error === "bad_ip");
const b4 = await abBlock(env, { ip: "198.51.100.9", block: false });
check("unblock", b4.ok && !b4.blockedIps.includes("198.51.100.9"));

/* ---------------- routes need an admin session ---------------- */
const r = await adminRoute(new Request("https://account.sourovstore.dev/v1/admin/abuse"), { ...env, USE_ADMIN: "1" }, {}, "/v1/admin/abuse");
check("GET /v1/admin/abuse without an admin token → 401", r.status === 401);
const r2 = await adminRoute(new Request("https://account.sourovstore.dev/v1/admin/abuse/block", { method: "POST", body: '{"ip":"1.2.3.4"}' }), { ...env, USE_ADMIN: "1" }, {}, "/v1/admin/abuse/block");
check("POST /v1/admin/abuse/block without an admin token → 401", r2.status === 401);

console.log(`\n${pass} passed, ${fail} failed`);
if (fail) process.exit(1);
