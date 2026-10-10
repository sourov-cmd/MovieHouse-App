/**
 * MovieHouse — কে অ্যাপে আছে, কতক্ষণ (activity.js) + অ্যাডমিনের stats/active + ইউজারের নিজের সংখ্যা।
 * D1 = node:sqlite, কোনো নেটওয়ার্ক নেই। Run: node --experimental-sqlite activity.test.mjs
 */
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import { activityRoute, acHoursWith, acLocal, acDays, acBeatSec, acResetForTests } from "./activity.js";
import { adminRoute } from "./admin.js";
import { mhConfigResetCache } from "./config.js";

const db = new DatabaseSync(":memory:");
db.exec(readFileSync(new URL("./migrations/0001_accounts_entitlement.sql", import.meta.url), "utf8"));
db.exec(readFileSync(new URL("./migrations/0002_admin_panel.sql", import.meta.url), "utf8"));
db.exec(readFileSync(new URL("./migrations/0004_devices_and_grants.sql", import.meta.url), "utf8"));
db.exec(readFileSync(new URL("./migrations/0006_watch_progress_sync.sql", import.meta.url), "utf8"));
const STORE = {
  prepare(sql, a = []) {
    const api = {
      bind(...x) { return STORE.prepare(sql, x); },
      first() { return db.prepare(sql).get(...a) ?? null; },
      all() { return { results: db.prepare(sql).all(...a) }; },
      run() { const r = db.prepare(sql).run(...a); return { success: true, meta: { rows_written: Number(r.changes) || 0 } }; },
    };
    return api;
  },
  batch(stmts) { db.exec("BEGIN"); try { const o = stmts.map((x) => x.run()); db.exec("COMMIT"); return o; } catch (e) { db.exec("ROLLBACK"); throw e; } },
};
const now = Date.now();
const salt = "s";
const sha = async (t) => {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
};
db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('u1','a@b.com',1,'email',?,?)").run(now - 3 * 86400000, now);
db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('u2','c@d.com',1,'email',?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,app_version,first_seen,last_seen) VALUES ('d1','u1','Redmi','android',66,?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,app_version,first_seen,last_seen) VALUES ('d2','u1','Sony TV','tv',9,?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,app_version,first_seen,last_seen) VALUES ('d9','u2','Vivo','android',65,?,?)").run(now, now);
const T1 = "a".repeat(64), T2 = "b".repeat(64), T9 = "c".repeat(64);
for (const [t, u, d] of [[T1, "u1", "d1"], [T2, "u1", "d2"], [T9, "u2", "d9"]])
  db.prepare("INSERT INTO sessions (token_hash,user_id,device_id,created,last_seen,expires,revoked) VALUES (?,?,?,?,?,?,0)")
    .run(await sha(t + salt), u, d, now, now, now + 8.64e7);
const ADMIN = "d".repeat(64);
db.prepare("INSERT INTO admin_sessions (token_hash,email,ip,created,last_seen,expires,revoked) VALUES (?,?,?,?,?,?,0)")
  .run(await sha(ADMIN + salt), "thesourovbd@gmail.com", "1.1.1.1", now, now, now + 8.64e7);

const env = { AUTH_SALT: salt, STORE, USE_ADMIN: "1", ADMIN_EMAILS: "thesourovbd@gmail.com" };
const req = (m, p, body, token) =>
  new Request("https://account.sourovstore.dev" + p, {
    method: m,
    headers: { "content-type": "application/json", ...(token ? { authorization: "Bearer " + token } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  });
const beat = async (body, token = T1) => {
  const r = await activityRoute(req("POST", "/v1/activity", body, token), env, {}, "/v1/activity");
  return [r.status, await r.json()];
};
const mine = async (token = T1) => {
  const r = await activityRoute(req("GET", "/v1/me/stats", null, token), env, {}, "/v1/me/stats");
  return [r.status, await r.json()];
};
const admin = async (p) => {
  const r = await adminRoute(req("GET", p, null, ADMIN), env, {}, new URL("https://x" + p).pathname);
  return [r.status, await r.json()];
};
const setCfg = (k, v) => { db.prepare("INSERT INTO app_config (k,v,updated_at) VALUES (?,?,?) ON CONFLICT(k) DO UPDATE SET v=excluded.v").run(k, String(v), now); mhConfigResetCache(); };
const rows = (u = "u1") => db.prepare("SELECT * FROM activity_days WHERE user_id = ? ORDER BY day, platform").all(u);

let pass = 0, fail = 0;
const check = (n, c, x = "") => { c ? pass++ : fail++; console.log(`${c ? "✅" : "❌"} ${n}${x ? "  " + x : ""}`); };

/* ------------------------------------------------------------------ helpers */
check("ঘণ্টার মাস্ক: বিট বসে", acHoursWith(null, 5) === "000001000000000000000000");
check("ঘণ্টার মাস্ক: একই বিট দুবার বদলায় না", acHoursWith("000001000000000000000000", 5) === "000001000000000000000000");
check("ঘণ্টার মাস্ক: ভাঙা মান থেকে নতুন", acHoursWith("xx", 23) === "000000000000000000000001");
check("Dhaka দিন: UTC 20:00 = পরদিন 02:00", acLocal(Date.UTC(2026, 9, 8, 20, 0), 360).day === "2026-10-09" && acLocal(Date.UTC(2026, 9, 8, 20, 0), 360).hour === 2);
check("দিনের তালিকা পুরনো→নতুন, n টা", acDays(Date.UTC(2026, 9, 8, 12), 360, 3).join(",") === "2026-10-06,2026-10-07,2026-10-08");
check("beat সেকেন্ড: ডিফল্ট ৬০০, 0=বন্ধ, সীমা ৬০–৩৬০০", acBeatSec({}) === 600 && acBeatSec({ activity_beat_sec: "0" }) === 0 && acBeatSec({ activity_beat_sec: "5" }) === 60 && acBeatSec({ activity_beat_sec: "99999" }) === 3600 && acBeatSec({ activity_beat_sec: "abc" }) === 600);

/* ------------------------------------------------------------------- beats */
let [st, j] = await beat({ opens: 1, seconds: 0 }, null);
check("টোকেন ছাড়া 401", st === 401);
[st, j] = await beat({ opens: 1, seconds: 0, platform: "android", appVersion: 66 });
check("সামনে এল: একটা সারি, opens 1, next 600", st === 200 && j.ok && j.next === 600 && j.counted === true && rows().length === 1 && rows()[0].opens === 1 && rows()[0].seconds === 0);
[st, j] = await beat({ opens: 0, seconds: 600 });
check("পরের beat: সেকেন্ড জমে, সারি বাড়ে না", rows().length === 1 && rows()[0].seconds === 600 && rows()[0].opens === 1);
[st, j] = await beat({ opens: 0, seconds: 99999 });
check("এক beat-এ interval-এর দ্বিগুণের বেশি নেওয়া হয় না", rows()[0].seconds === 600 + 1200);
[st, j] = await beat({ opens: 0, seconds: 0 });
check("খালি beat কিছু লেখে না", j.counted === false && rows()[0].seconds === 1800);
[st, j] = await beat({ opens: 1, seconds: 0, platform: "tv", appVersion: 9 }, T2);
check("TV আলাদা সারি (platform, device)", rows().length === 2 && rows().some((r) => r.platform === "tv" && r.device_id === "d2" && r.app_version === 9));
[st, j] = await beat({ opens: 1, seconds: 0, platform: "fridge" }, T9);
check("অচেনা platform → android", rows("u2")[0].platform === "android");
const h = acLocal(Date.now(), 360).hour;
check("এই ঘণ্টার বিট বসেছে", rows()[0].hours[h] === "1" && rows()[0].hours.length === 24);
check("first_at ≤ last_at, user_id ঠিক", rows()[0].first_at <= rows()[0].last_at && rows()[0].user_id === "u1");
setCfg("activity_beat_sec", "300");
[st, j] = await beat({ opens: 0, seconds: 100 });
check("app_config থেকে interval বদলায় (next 300)", j.next === 300);
setCfg("activity_beat_sec", "0");
const before = rows()[0].seconds;
[st, j] = await beat({ opens: 1, seconds: 100 });
check("0 = বন্ধ: next 0, কিছু লেখা নয়", st === 200 && j.next === 0 && j.counted === false && rows()[0].seconds === before);
setCfg("activity_beat_sec", "600");

/* ---------------------------------------------------- নিজের সংখ্যা (/v1/me/stats) */
// আগের দিনের সারি হাতে বসানো: ৩ দিন আগে ১ ঘণ্টা, গতকাল ৩০ মিনিট TV-তে
const days = acDays(Date.now(), 360, 4);
db.prepare("INSERT INTO activity_days (user_id,day,platform,device_id,seconds,opens,first_at,last_at,hours) VALUES ('u1',?,'android','d1',3600,2,?,?,'000000000000000000001100')").run(days[0], now - 3 * 86400000, now - 3 * 86400000);
db.prepare("INSERT INTO activity_days (user_id,day,platform,device_id,seconds,opens,first_at,last_at,hours) VALUES ('u1',?,'tv','d2',1800,1,?,?,'000000000000000000000100')").run(days[2], now - 86400000, now - 86400000);
db.prepare("INSERT INTO watch_progress (user_id,type,tmdb_id,season,episode,position_ms,duration_ms,updated,title) VALUES ('u1','movie',1,0,0,9500,10000,?,'Done')").run(now);
db.prepare("INSERT INTO watch_progress (user_id,type,tmdb_id,season,episode,position_ms,duration_ms,updated,title) VALUES ('u1','movie',2,0,0,500,10000,?,'Half')").run(now);
db.prepare("INSERT INTO watch_progress (user_id,type,tmdb_id,season,episode,position_ms,duration_ms,updated,title) VALUES ('u2','movie',2,0,0,9900,10000,?,'Half')").run(now);
[st, j] = await mine();
const todaySecs = rows().filter((r) => r.day === days[3]).reduce((a, r) => a + r.seconds, 0);
check("নিজের সংখ্যা: ৩০ দিনের সিরিজ, আজ সহ (days alias, totalSeconds)", st === 200 && j.ok && j.series.length === 30 && j.series[29].day === days[3] && j.series[29].seconds === todaySecs && j.days.length === 30 && j.totalSeconds === j.month.seconds);
{ const r2 = await activityRoute(req("GET", "/v1/activity/me?days=30", null, T1), env, {}, "/v1/activity/me"); check("/v1/activity/me একই উত্তর", r2.status === 200 && (await r2.json()).days.length === 30); }
check("সপ্তাহ = আজ + গতকাল (৩ দিন আগেরটা ৭ দিনের ভেতরেই)", j.week.seconds === todaySecs + 1800 + 3600 && j.week.days === 3);
check("ফোন বনাম TV আলাদা", j.platforms.android.seconds === todaySecs - 0 + 3600 - (rows().find((r) => r.platform === "tv" && r.day === days[3])?.seconds || 0) && j.platforms.tv.seconds >= 1800);
check("শেষ করা টাইটেল ১, মোট ২ (অন্যের নয়)", j.finished === 1 && j.titles === 2);
check("streak: আজ ও গতকাল = ২", j.streak === 2);
check("ঘণ্টার হিস্টোগ্রাম ২৪ ঘর, এই ঘণ্টায় ≥১", j.hours.length === 24 && j.hours[h] >= 1);
[st, j] = await mine(T9);
check("অন্য ইউজার নিজেরটাই দেখে", j.week.seconds === 0 && j.titles === 1 && j.finished === 1);

/* ------------------------------------------------------------- অ্যাডমিন stats */
[st, j] = await admin("/v1/admin/stats?days=30");
check("stats: 200, ৩০ দিনের সিরিজ, আজ শেষে", st === 200 && j.ok && j.series.length === 30 && j.series[29].day === days[3]);
check("stats: আজ সক্রিয় ২ জন (u1, u2), মাসে ২", j.active.today === 2 && j.active.month === 2 && j.active.week === 2);
check("stats: এখন লাইভ ২ জন, ইমেইল/ডিভাইসসহ (u1-এর ফোন+TV দুটো সারি)", j.liveCount === 2 && j.live.length === 3 && j.live.some((u) => u.email === "a@b.com" && u.device === "Sony TV" && u.platform === "tv"));
check("stats: dau/wau/mau + daily alias + topUsers + multiDevice", j.dau === 2 && j.wau === 2 && j.mau === 2 && j.daily.length === 30 && j.topUsers[0].email === "a@b.com" && j.topUsers[0].days === 3 && j.multiDeviceUsers === 1);
check("stats: versions-এ version+n", j.versions.every((v) => typeof v.version === "number" && v.n > 0));
check("stats: আজ ফোন ২ জন, TV ১ জন", j.today.android === 2 && j.today.tv === 1);
check("stats: platform split", j.platforms.android.users === 2 && j.platforms.tv.users === 1);
check("stats: মোট ইউজার ২, ডিভাইস ৩ (TV ১)", j.totals.users === 2 && j.totals.devices === 3 && j.totals.tvDevices === 1);
check("stats: নতুন অ্যাকাউন্ট আজ ১ (u2)", j.newUsers[29].n === 1 && j.newUsers.length === 30);
check("stats: top titles — 'Half' ২ জন আগে", j.topTitles[0].title === "Half" && j.topTitles[0].viewers === 2);
check("stats: ভার্সন তালিকা", j.versions.some((v) => v.platform === "tv" && v.appVersion === 9));
check("stats: hour-of-day ২৪ ঘর, এই ঘণ্টায় ২ (ইউজার-দিন একবার করে)", j.hours.length === 24 && j.hours[h] === 2);
check("stats: beatSec ও tz", j.beatSec === 600 && j.tzMin === 360);
[st, j] = await admin("/v1/admin/stats?days=30");
check("stats: ৬০ সেকেন্ড ক্যাশ", j.cached === true);
[st, j] = await admin("/v1/admin/stats?days=7");
check("stats: days=7 আলাদা, ক্যাশ নয়", j.series.length === 7 && !j.cached);

/* ------------------------------------------------------------ অ্যাডমিন active */
[st, j] = await admin("/v1/admin/active?days=1");
check("active আজ: ২ জন, সময় অনুযায়ী, platforms/devices/live", st === 200 && j.count === 2 && j.users[0].email === "a@b.com" && j.users[0].platforms.includes("tv") && j.users[0].devices === 2 && j.users[0].live === true);
[st, j] = await admin("/v1/admin/active?days=30&q=c@d");
check("active: ইমেইল খোঁজ", j.count === 1 && j.users[0].email === "c@d.com");
[st, j] = await admin("/v1/admin/active?days=7");
check("active ৭ দিন: u1-এর সময়ে গতকাল ও ৩ দিন আগেরটা যোগ", j.users.find((u) => u.id === "u1").seconds === todaySecs + 1800 + 3600 && j.users.find((u) => u.id === "u1").days === 3);
const r = await adminRoute(req("GET", "/v1/admin/active", null, T1), env, {}, "/v1/admin/active");
check("অ্যাপের টোকেন দিয়ে অ্যাডমিন রুট নয় (401)", r.status === 401);

/* ---------------------------------------------------------- user detail */
[st, j] = await admin("/v1/admin/users/u1");
db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('user-detail-1','e@f.com',1,'email',?,?)").run(now, now);
db.prepare("INSERT INTO activity_days (user_id,day,platform,device_id,seconds,opens,first_at,last_at,hours) VALUES ('user-detail-1',?,'android','dx',120,1,?,?,'000000000000000000000100')").run(days[2], now - 86400000, now - 86400000);
db.prepare("INSERT INTO activity_days (user_id,day,platform,device_id,seconds,opens,first_at,last_at,hours) VALUES ('user-detail-1',?,'tv','dy',60,1,?,?,'000000000000000000000100')").run(days[3], now, now);
[st, j] = await admin("/v1/admin/users/user-detail-1");
check("user detail-এ ৩০ দিনের activity (নতুন দিন আগে, ডিভাইস ধরে)", st === 200 && j.activity.days.length === 2 && j.activity.days[0].day === days[3] && j.activity.days[0].devices[0].platform === "tv" && j.activity.totalSeconds === 180 && j.activity.activeDays === 2 && j.activity.hours.length === 24 && j.history.rows === 0 && j.liveSince > 0);

/* ----------------------------------------------------------- টেবিল lazily */
acResetForTests();
db.exec("DROP TABLE activity_days");
[st, j] = await beat({ opens: 1, seconds: 0 });
check("টেবিল না থাকলে নিজে বানায়", st === 200 && rows().length === 1);

console.log(`\n${pass} pass, ${fail} fail`);
if (fail) process.exit(1);
