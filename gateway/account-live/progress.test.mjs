/**
 * MovieHouse — অ্যাকাউন্ট অনুযায়ী Watch History (list / push / clear)।
 * D1 = node:sqlite, কোনো নেটওয়ার্ক নেই।
 * Run: node gateway/account/progress.test.mjs
 */
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import { progressRoute, pgRowOf } from "./progress.js";

const db = new DatabaseSync(":memory:");
db.exec(readFileSync(new URL("./migrations/0001_accounts_entitlement.sql", import.meta.url), "utf8"));
db.exec(readFileSync(new URL("./migrations/0006_watch_progress_sync.sql", import.meta.url), "utf8"));
const STORE = {
  // D1-এর মতো: bind() নতুন statement দেয় (একই prepare থেকে অনেকবার bind করা যায়)
  prepare(sql, a = []) {
    const api = {
      bind(...x) { return STORE.prepare(sql, x); },
      first() { return db.prepare(sql).get(...a) ?? null; },
      all() { return { results: db.prepare(sql).all(...a) }; },
      run() { return db.prepare(sql).run(...a); },
      _exec() { const r = db.prepare(sql).run(...a); return { success: true, meta: { rows_written: Number(r.changes) || 0 } }; },
    };
    return api;
  },
  // D1-এর batch: এক ট্রানজ্যাকশনে সব statement (লাইভ worker ২০২৬-১০-০৬ থেকে এটা ব্যবহার করে)
  batch(stmts) { db.exec("BEGIN"); try { const out = stmts.map((x) => x._exec()); db.exec("COMMIT"); return out; } catch (e) { db.exec("ROLLBACK"); throw e; } },
};

const now = Date.now();
const salt = "s";
const sha = async (t) => {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
};

/* এক অ্যাকাউন্ট দুই ফোনে, আর সম্পূর্ণ আলাদা আরেক অ্যাকাউন্ট (isolation) */
db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('u1','a@b.com',1,'email',?,?)").run(now, now);
db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('u2','c@d.com',1,'email',?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,first_seen,last_seen) VALUES ('d1','u1','Redmi','android',?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,first_seen,last_seen) VALUES ('d2','u1','Samsung','android',?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,first_seen,last_seen) VALUES ('d9','u2','Vivo','android',?,?)").run(now, now);
const T1 = "a".repeat(64), T2 = "b".repeat(64), T9 = "c".repeat(64);
for (const [t, u, d] of [[T1, "u1", "d1"], [T2, "u1", "d2"], [T9, "u2", "d9"]])
  db.prepare("INSERT INTO sessions (token_hash,user_id,device_id,created,last_seen,expires,revoked) VALUES (?,?,?,?,?,?,0)")
    .run(await sha(t + salt), u, d, now, now, now + 8.64e7);

const env = { USE_PROGRESS: "1", AUTH_SALT: salt, STORE };
const call = (m, p, body, token = T1, e = env) =>
  progressRoute(new Request("https://account.sourovstore.dev" + p, {
    method: m,
    headers: { "content-type": "application/json", ...(token ? { authorization: "Bearer " + token } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  }), e, {}, p);
const jcall = async (...a) => {
  const r = await call(...a);
  return [r.status, await r.json()];
};

let pass = 0, fail = 0;
const check = (n, c, x = "") => { c ? pass++ : fail++; console.log(`${c ? "✅" : "❌"} ${n}${x ? "  " + x : ""}`); };

/* ---------------------------------------------------------------- সারির হিসাব */
check("অচেনা type বাদ", pgRowOf({ type: "music", id: 1 }) === null);
check("আইডি ও subject id দুটোই নেই — বাদ", pgRowOf({ type: "movie", id: 0 }) === null);
check("MovieBox-এর ঋণাত্মক আইডি বৈধ", pgRowOf({ type: "movie", id: -1234567, mbId: "555" })?.tmdb_id === -1234567);
check("অবস্থান দৈর্ঘ্যের বেশি হতে পারে না",
  pgRowOf({ type: "movie", id: 5, positionMs: 9e9, durationMs: 7_200_000 })?.position_ms === 7_200_000);
check("ভবিষ্যতের সময় এখনকার সময়ে নামে",
  (pgRowOf({ type: "movie", id: 5, updated: now + 9e8 }, now)?.updated ?? 0) === now);
check("সিনেমার season/episode সবসময় ০",
  pgRowOf({ type: "movie", id: 5, season: 3, episode: 4 })?.season === 0);

/* ------------------------------------------------------------------ auth ও gate */
check("টোকেন ছাড়া 401", (await call("GET", "/v1/progress", null, null)).status === 401);
check("USE_PROGRESS=\"0\" দিলে রুটই নেই",
  call("GET", "/v1/progress", null, T1, { ...env, USE_PROGRESS: "0" }) === null);
check("binding না থাকলেও চালু (নতুন binding যোগ করা মানে AUTH_SALT-এর ঝুঁকি)",
  call("GET", "/v1/progress", null, T1, { AUTH_SALT: salt, STORE }) !== null);

/* ------------------------------------------------------------------- জমা ও পড়া */
let [st, j] = await jcall("POST", "/v1/progress", {
  items: [
    { type: "movie", id: 155, title: "The Dark Knight", poster: "/p1.jpg", positionMs: 600_000, durationMs: 9_120_000, updated: now - 5000 },
    { type: "tv", id: 1396, season: 2, episode: 4, title: "Breaking Bad", poster: "/p2.jpg", positionMs: 300_000, durationMs: 2_820_000, updated: now - 4000 },
    { type: "movie", id: -1_000_042, mbId: "5694835473294706112", title: "Jawan [Hindi]", poster: "https://cdn/j.jpg", positionMs: 120_000, durationMs: 10_140_000, updated: now - 3000 },
    { type: "podcast", id: 9 },
  ],
});
check("তিনটে বৈধ সারি জমা, একটা বাদ", st === 200 && j.ok && j.saved === 3, JSON.stringify(j));

[st, j] = await jcall("GET", "/v1/progress");
check("নতুনটা আগে", st === 200 && j.count === 3 && j.items[0].id === -1_000_042);
check("MovieBox-এর subject id ফেরত আসে (নইলে অন্য ফোনে চলবে না)", j.items[0].mbId === "5694835473294706112");
check("নাম-পোস্টার-অবস্থান সবই ফেরত আসে",
  j.items[0].title === "Jawan [Hindi]" && j.items[0].poster === "https://cdn/j.jpg" && j.items[0].positionMs === 120_000);
check("এপিসোডের সারি এপিসোড নিয়েই আসে",
  j.items.find((x) => x.type === "tv")?.season === 2 && j.items.find((x) => x.type === "tv")?.episode === 4);

/* --------------------------------------------------- একই টাইটেল, দুই ফোন, দুই সময় */
[st, j] = await jcall("POST", "/v1/progress", {
  items: [{ type: "movie", id: 155, positionMs: 3_600_000, durationMs: 9_120_000, updated: now - 1000 }],
}, T2);
[, j] = await jcall("GET", "/v1/progress", null, T2);
check("দ্বিতীয় ফোনের নতুন অবস্থান জেতে",
  j.items.find((x) => x.id === 155)?.positionMs === 3_600_000);
check("পরে জমা দিলেও নাম মুছে যায় না",
  j.items.find((x) => x.id === 155)?.title === "The Dark Knight");
check("এক অ্যাকাউন্ট = দুই ফোনে একই ইতিহাস", j.count === 3);

/* পুরনো সময়ের সারি নতুনটাকে হারাতে পারে না */
await jcall("POST", "/v1/progress", {
  items: [{ type: "movie", id: 155, positionMs: 1000, durationMs: 9_120_000, updated: now - 9000 }],
});
[, j] = await jcall("GET", "/v1/progress");
check("পুরনো কল নতুন অবস্থান নষ্ট করে না",
  j.items.find((x) => x.id === 155)?.positionMs === 3_600_000);

/* ---------------------------------------------------------------- isolation */
[, j] = await jcall("GET", "/v1/progress", null, T9);
check("অন্য অ্যাকাউন্ট কিছুই দেখে না", j.count === 0);

/* ------------------------------------------------------------------- মুছে ফেলা */
[st, j] = await jcall("POST", "/v1/progress/clear", { items: [{ type: "movie", id: 155 }] });
check("একটা সারি মোছা", st === 200 && j.cleared === 1);
[, j] = await jcall("GET", "/v1/progress");
check("মোছা সারি আর নেই", j.count === 2 && !j.items.some((x) => x.id === 155));
[st, j] = await jcall("POST", "/v1/progress/clear", null);
check("সব মোছা", st === 200 && j.cleared === "all");
[, j] = await jcall("GET", "/v1/progress");
check("ইতিহাস খালি", j.count === 0);
check("অন্য অ্যাকাউন্টের কিছু মোছা হয়নি",
  db.prepare("SELECT COUNT(*) n FROM watch_progress").get().n === 0);

/* --------------------------------------------------------------- সীমা: ৩০০ সারি */
// একটু আগের "সব মোছা"-র ছাপ এই পুরনো-তারিখের সারিগুলোকে আটকাত (ঠিক তাই করা উচিত); এখানে ছাপটা পিছিয়ে দেওয়া হলো
db.prepare("UPDATE watch_removed SET removed = removed - 86400000 WHERE user_id='u1' AND k='*'").run();
const many = [];
for (let i = 0; i < 100; i++) many.push({ type: "movie", id: 10_000 + i, title: "T" + i, positionMs: 60_000, durationMs: 600_000, updated: now - i });
for (let k = 0; k < 4; k++) {
  await jcall("POST", "/v1/progress", { items: many.map((x, i) => ({ ...x, id: x.id + k * 1000 })) });
}
const n = db.prepare("SELECT COUNT(*) n FROM watch_progress WHERE user_id='u1'").get().n;
check("৩০০ সারির বেশি জমে না", n === 300, "n=" + n);

/* ------------------------------------------ মোছার ছাপ: অন্য ডিভাইসও জানবে (২০২৬-১০-০৮) */
db.prepare("DELETE FROM watch_progress WHERE user_id='u1'").run();
db.prepare("DELETE FROM watch_removed WHERE user_id='u1'").run();
const t0 = now - 100_000;
await jcall("POST", "/v1/progress", { items: [
  { type: "movie", id: 501, title: "A", positionMs: 1000, durationMs: 9000, updated: t0 },
  { type: "tv", id: 502, season: 1, episode: 3, title: "B", positionMs: 1000, durationMs: 9000, updated: t0 },
  { type: "movie", id: 503, title: "C", positionMs: 1000, durationMs: 9000, updated: t0 },
] });
[, j] = await jcall("GET", "/v1/progress");
check("ছাপ ছাড়া শুরু", j.count === 3 && Array.isArray(j.removed) && j.removed.length === 0 && j.clearedAt === 0);
[st, j] = await jcall("POST", "/v1/progress/clear", { items: [{ type: "tv", id: 502, season: 1, episode: 3 }] });
check("এক সারি মোছা → ছাপ লেখা", st === 200 && j.cleared === 1 && j.removedAt > 0);
const removedAt = j.removedAt;
[, j] = await jcall("GET", "/v1/progress", null, T2);
check("অন্য ফোন ছাপটা দেখে (type/id/season/episode/removed)",
  j.count === 2 && j.removed.length === 1 && j.removed[0].type === "tv" && j.removed[0].id === 502 &&
  j.removed[0].season === 1 && j.removed[0].episode === 3 && j.removed[0].removed === removedAt);
check("ছাপ অন্য অ্যাকাউন্টে যায় না", (await jcall("GET", "/v1/progress", null, T9))[1].removed.length === 0);
// অন্য ফোনের পুরনো কপি আবার push হলে (updated < removed) লেখা হয় না — ছাপ থাকে
[st, j] = await jcall("POST", "/v1/progress", { items: [{ type: "tv", id: 502, season: 1, episode: 3, title: "B", positionMs: 1000, durationMs: 9000, updated: t0 }] }, T2);
check("পুরনো কপি push হলে লেখা হয় না (skipped)", st === 200 && j.written === 0 && j.skipped === 1);
[, j] = await jcall("GET", "/v1/progress");
check("মোছা সারি ফিরে আসে না, ছাপ থাকে", j.removed.length === 1 && j.count === 2);
// সত্যিই আবার দেখলে (updated > removed) ছাপ সরে যায়
await jcall("POST", "/v1/progress", { items: [{ type: "tv", id: 502, season: 1, episode: 3, title: "B", positionMs: 5000, durationMs: 9000, updated: removedAt + 10 }] }, T2);
[, j] = await jcall("GET", "/v1/progress");
check("আবার দেখলে ছাপ মুছে যায়", j.removed.length === 0 && j.items.some((x) => x.id === 502));
// সব মোছা → '*' ছাপ, আলাদা ছাপ সাফ
await jcall("POST", "/v1/progress/clear", { items: [{ type: "movie", id: 501 }] });
[st, j] = await jcall("POST", "/v1/progress/clear", null);
check("সব মোছা → clearedAt", st === 200 && j.cleared === "all" && j.clearedAt > 0);
[, j] = await jcall("GET", "/v1/progress", null, T2);
check("অন্য ফোন clearedAt দেখে, আলাদা ছাপ নেই", j.count === 0 && j.clearedAt > 0 && j.removed.length === 0);
// ছাপের সীমা: ৬০-এর বেশি জমে না
for (let i = 0; i < 70; i++) await jcall("POST", "/v1/progress/clear", { items: [{ type: "movie", id: 7000 + i }] });
const tn = db.prepare("SELECT COUNT(*) n FROM watch_removed WHERE user_id='u1' AND k != '*'").get().n;
check("ছাপ ≤ ৬০", tn <= 60, "n=" + tn);
check("অচেনা ইউজারের ছাপ টেবিলে কিছু নেই", db.prepare("SELECT COUNT(*) n FROM watch_removed WHERE user_id='u2'").get().n === 0);

console.log(`\n${pass} pass, ${fail} fail`);
if (fail) process.exit(1);
