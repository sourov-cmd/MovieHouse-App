/**
 * MovieHouse — cross-device download shelf (register / renew / forget / list)।
 * D1 = node:sqlite, কোনো নেটওয়ার্ক নেই (register লিংক বাছে না, তাই দরকারও নেই)।
 * Run: node gateway/account/downloads.sync.test.mjs
 */
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import { downloadsRoute } from "./downloads.js";

const db = new DatabaseSync(":memory:");
db.exec(readFileSync(new URL("./migrations/0001_accounts_entitlement.sql", import.meta.url), "utf8"));
db.exec(readFileSync(new URL("./migrations/0005_downloads_sync.sql", import.meta.url), "utf8"));
db.exec(readFileSync(new URL("./migrations/0009_download_mb_ref.sql", import.meta.url), "utf8"));
const STORE = {
  prepare(sql) {
    let a = [];
    const api = {
      bind(...x) { a = x; return api; },
      first() { return db.prepare(sql).get(...a) ?? null; },
      all() { return { results: db.prepare(sql).all(...a) }; },
      run() { return db.prepare(sql).run(...a); },
    };
    return api;
  },
};

const now = Date.now();
const salt = "s";
const sha = async (t) => {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
};

/* এক অ্যাকাউন্ট, দুই ফোন — আর সম্পূর্ণ আলাদা আরেক অ্যাকাউন্ট (isolation পরীক্ষা) */
db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('u1','a@b.com',1,'email',?,?)").run(now, now);
db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('u2','c@d.com',1,'email',?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,first_seen,last_seen) VALUES ('d1','u1','Redmi Note 12','android',?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,first_seen,last_seen) VALUES ('d2','u1','Samsung A15','android',?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,name,platform,first_seen,last_seen) VALUES ('d9','u2','Vivo Y21','android',?,?)").run(now, now);
const T1 = "a".repeat(64), T2 = "b".repeat(64), T9 = "c".repeat(64);
for (const [t, u, d] of [[T1, "u1", "d1"], [T2, "u1", "d2"], [T9, "u2", "d9"]])
  db.prepare("INSERT INTO sessions (token_hash,user_id,device_id,created,last_seen,expires,revoked) VALUES (?,?,?,?,?,?,0)")
    .run(await sha(t + salt), u, d, now, now, now + 8.64e7);

const env = { USE_DOWNLOADS: "1", AUTH_SALT: salt, STORE, API_BASE: "https://api.sourovstore.dev" };
const call = (m, p, body, token = T1) =>
  downloadsRoute(new Request("https://account.sourovstore.dev" + p, {
    method: m,
    headers: { "content-type": "application/json", ...(token ? { authorization: "Bearer " + token } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  }), env, {}, p);
const jcall = async (...a) => {
  const r = await call(...a);
  return [r.status, await r.json()];
};

let pass = 0, fail = 0;
const check = (n, c, x = "") => { c ? pass++ : fail++; console.log(`${c ? "✅" : "❌"} ${n}${x ? "  " + x : ""}`); };

/* ফোন ১ তার তিনটে ডাউনলোড জানায় — দুটো dash, একটা hls (authorize এগুলো নিতেই পারে না) */
const items = [
  { type: "movie", id: 155, title: "The Dark Knight", poster: "/p1.jpg", quality: "1080p", container: "dash", sizeBytes: 1_500_000_000, completedAt: now - 1000 },
  { type: "tv", id: 1396, season: 2, episode: 4, title: "Breaking Bad", poster: "/p2.jpg", quality: "720p", container: "hls", sizeBytes: 400_000_000, completedAt: now - 2000 },
  { type: "tv", id: 1396, season: 2, episode: 5, title: "Breaking Bad", poster: "/p2.jpg", quality: "720p", container: "dash", sizeBytes: 410_000_000, completedAt: now - 3000 },
];
let [st, j] = await jcall("POST", "/v1/downloads/register", { items });
check("register 200, তিনটেই লেখা হলো", st === 200 && j.ok && j.saved === 3 && j.added === 3, JSON.stringify(j));
check("dash/hls ডাউনলোডও তালিকায় ওঠে (authorize পারত না)", db.prepare("SELECT COUNT(*) n FROM downloads WHERE container IN ('dash','hls')").get().n === 3);
check("মেয়াদ ৩০ দিন", j.keepDays === 30 && j.expiresAt > now + 29 * 86400000);

[st, j] = await jcall("GET", "/v1/downloads");
check("এই ফোনের তালিকা", st === 200 && j.here === 3 && j.elsewhere === 0 && j.used === 3);
check("নাম-ছবি-সাইজ সবই ফেরত আসে", j.downloads[0].title === "The Dark Knight" && j.downloads[0].poster === "/p1.jpg" && j.totalBytes === 2_310_000_000);
check("mine = true, daysLeft ≈ ৩০", j.downloads.every((x) => x.mine === true) && j.downloads[0].daysLeft === 30);
check("এপিসোড আলাদা সারি", j.downloads.filter((x) => x.type === "tv").map((x) => x.episode).sort().join() === "4,5");

/* একই তালিকা আবার পাঠালে নতুন সারি নয় */
[st, j] = await jcall("POST", "/v1/downloads/register", { items });
check("দুইবার register = নতুন সারি নয়", j.saved === 3 && j.added === 0 && db.prepare("SELECT COUNT(*) n FROM downloads").get().n === 3);

/* ফোন ২ — একই অ্যাকাউন্ট, অন্য ফোন */
[st, j] = await jcall("GET", "/v1/downloads", null, T2);
check("অন্য ফোনে ঢুকলেই তালিকা দেখা যায়", st === 200 && j.elsewhere === 3 && j.here === 0);
check("কোন ফোনে আছে সেটাও বলা থাকে", j.downloads.every((x) => x.device_name === "Redmi Note 12" && x.mine === false));

/* ফোন ২ একটা নিজেও নামালো — দুই ফোনেই আছে, দুটোই নিজের নিজের */
await jcall("POST", "/v1/downloads/register", { item: items[0] }, T2);
[st, j] = await jcall("GET", "/v1/downloads", null, T2);
check("একই ছবি দুই ফোনে = দুটো সারি, দুটোই নিজের ফোনে", j.here === 1 && j.elsewhere === 3 && j.downloads.find((x) => x.mine).tmdb_id === 155);

/* অন্য অ্যাকাউন্ট কিচ্ছু দেখে না */
[st, j] = await jcall("GET", "/v1/downloads", null, T9);
check("অন্য অ্যাকাউন্টের তালিকা সম্পূর্ণ আলাদা", st === 200 && j.used === 0);

/* renew — YouTube-এর নিয়ম: অ্যাপ খুললেই ঘড়ি আবার শুরু */
db.prepare("UPDATE downloads SET expires = ? WHERE user_id='u1' AND device_id='d1'").run(now + 2 * 86400000);
[st, j] = await jcall("POST", "/v1/downloads/renew", {});
const after = db.prepare("SELECT MIN(expires) m FROM downloads WHERE user_id='u1' AND device_id='d1'").get().m;
check("renew করলে ৩০ দিন আবার শুরু", st === 200 && after > now + 29 * 86400000);
check("renew শুধু নিজের ফোনের সারিতে", db.prepare("SELECT expires FROM downloads WHERE device_id='d2'").get().expires > now + 29 * 86400000);

/* মেয়াদ শেষ হলে তালিকা থেকে বাদ, আর সারিটা 'expired' */
db.prepare("UPDATE downloads SET expires = ? WHERE type='tv' AND episode=5").run(now - 1);
[st, j] = await jcall("GET", "/v1/downloads");
check("মেয়াদ শেষ হওয়া ডাউনলোড আর দেখায় না", j.downloads.every((x) => !(x.type === "tv" && x.episode === 5)));
check("সারিটা 'expired' হয়ে যায় (cron ছাড়াই)", db.prepare("SELECT status FROM downloads WHERE type='tv' AND episode=5").get().status === "expired");

/* ফোন থেকে মুছলে শুধু ওই ফোনের সারি যায় */
[st, j] = await jcall("POST", "/v1/downloads/forget", { type: "movie", id: 155 });
check("forget = শুধু এই ফোনের সারি", st === 200 && db.prepare("SELECT COUNT(*) n FROM downloads WHERE tmdb_id=155 AND status='active'").get().n === 1);
[st, j] = await jcall("POST", "/v1/downloads/forget", { type: "movie", id: 155, allDevices: true }, T2);
check("চাইলে সব ফোন থেকেই মোছা যায়", db.prepare("SELECT COUNT(*) n FROM downloads WHERE tmdb_id=155 AND status='active'").get().n === 0);

/* এলোমেলো ইনপুট */
check("টোকেন ছাড়া register 401", (await call("POST", "/v1/downloads/register", { items }, null)).status === 401);
check("খালি তালিকা 400", (await call("POST", "/v1/downloads/register", { items: [] })).status === 400);
check("২০০-এর বেশি একবারে নয়", (await call("POST", "/v1/downloads/register", { items: new Array(201).fill(items[0]) })).status === 413);
[st, j] = await jcall("POST", "/v1/downloads/register", { items: [{ type: "book", id: 5 }, { type: "movie", id: "abc" }, { type: "movie", id: 77 }] });
check("অচেনা ধরন/আইডি ছাঁটা হয়, বাকিটা লেখা হয়", j.saved === 1, JSON.stringify(j));
check("USE_DOWNLOADS বন্ধ থাকলে register-ও 404",
  (await downloadsRoute(new Request("https://x/v1/downloads/register", { method: "POST" }), { ...env, USE_DOWNLOADS: "0" }, {}, "/v1/downloads/register")).status === 404);

/* MovieBox titles carry a negative id (2026-10-12: every one of them was dropped by register and forget) */
{
  const mb = [{ type: "movie", id: -890279924, title: "Drishyam: The Conclusion [Hindi][CAM]", quality: "720p", container: "dash", sizeBytes: 900_000_000, completedAt: now - 500 },
              { type: "tv", id: -1059517874, season: 1, episode: 3, title: "Blue Box [Hindi]", quality: "480p", container: "dash", sizeBytes: 120_000_000, completedAt: now - 600 }];
  const before = db.prepare("SELECT COUNT(*) n FROM downloads").get().n;
  let [s1, j1] = await jcall("POST", "/v1/downloads/register", { items: mb }, T9);
  check("negative (MovieBox) ids are registered", s1 === 200 && j1.added === 2 && db.prepare("SELECT COUNT(*) n FROM downloads").get().n === before + 2, JSON.stringify(j1));
  check("the stored id stays negative", db.prepare("SELECT COUNT(*) n FROM downloads WHERE tmdb_id IN (-890279924,-1059517874)").get().n === 2);
  [s1, j1] = await jcall("POST", "/v1/downloads/forget", { type: "tv", id: -1059517874, season: 1, episode: 3 }, T9);
  check("forget works for a negative id", s1 === 200 && db.prepare("SELECT status FROM downloads WHERE tmdb_id = -1059517874").get().status !== "active", JSON.stringify(j1));
  [s1, j1] = await jcall("POST", "/v1/downloads/register", { items: [{ type: "movie", id: 0, title: "x" }, { type: "movie", id: 1.5, title: "y" }] }, T9);
  check("id 0 and fractions are still refused", s1 === 200 && (j1.added || 0) === 0, JSON.stringify(j1));
}

/* 1.2.49: a MovieBox download carries "<subjectId>|<detailPath>" so the account's other phones can open it */
{
  let [s1, j1] = await jcall("POST", "/v1/downloads/register", { items: [
    { type: "movie", id: -77001, title: "Khalifa [Hindi]", mbRef: "5099123456789|khalifa-hindi-AbC9", completedAt: now - 10 },
    { type: "movie", id: -77002, title: "Bad ref", mbRef: "x'); DROP TABLE downloads;--|p", completedAt: now - 10 },
    { type: "movie", id: 77003, title: "Positive id", mbRef: "1|p", completedAt: now - 10 },
    { type: "tv", id: -77004, season: 1, episode: 3, title: "Blue Box [Hindi]", mbRef: "2225435141369905464|/detail/blue-box-hindi-0enb9E1woE2", completedAt: now - 10 },
  ] }, T9);
  check("register with mbRef", s1 === 200 && j1.added === 4, JSON.stringify(j1));
  const ref = (id) => db.prepare("SELECT mb_ref FROM downloads WHERE tmdb_id = ?").get(id)?.mb_ref ?? null;
  check("a MovieBox ref is stored", ref(-77001) === "5099123456789|khalifa-hindi-AbC9", String(ref(-77001)));
  check("a malformed ref is dropped, the download still kept", ref(-77002) === null);
  check("a TMDB / Library title never stores a ref", ref(77003) === null);
  check("a path with slashes is kept exactly", ref(-77004) === "2225435141369905464|/detail/blue-box-hindi-0enb9E1woE2", String(ref(-77004)));
  [s1, j1] = await jcall("GET", "/v1/downloads", null, T9);
  const row = (j1.downloads || []).find((x) => x.tmdb_id === -77001);
  check("the shelf hands the ref back", row && row.mb_ref === "5099123456789|khalifa-hindi-AbC9", JSON.stringify(row));
  [s1, j1] = await jcall("POST", "/v1/downloads/register", { items: [{ type: "movie", id: -77001, title: "Khalifa [Hindi]", completedAt: now - 5 }] }, T9);
  check("re-registering without a ref (older app) keeps the ref", ref(-77001) === "5099123456789|khalifa-hindi-AbC9");
}


console.log(`\n${pass} passed, ${fail} failed`);

process.exit(fail ? 1 : 0);
