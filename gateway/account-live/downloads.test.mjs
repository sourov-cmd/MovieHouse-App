/**
 * Local test for downloads.js — D1 = node:sqlite, /v1/play = stub।
 * Run: node --experimental-sqlite downloads.test.mjs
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

/* একটা ইউজার + সেশন বসাই (auth.js যেভাবে বানায়) */
const now = Date.now();
db.prepare("INSERT INTO users (id,email,email_verified,auth_provider,created,last_seen) VALUES ('u1','a@b.com',1,'email',?,?)").run(now, now);
db.prepare("INSERT INTO devices (id,user_id,platform,first_seen,last_seen) VALUES ('d1','u1','android',?,?)").run(now, now);
const TOKEN = "a".repeat(64);
const salt = "s";
const th = await (async () => {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(TOKEN + salt));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
})();
db.prepare("INSERT INTO sessions (token_hash,user_id,device_id,created,last_seen,expires,revoked) VALUES (?,?,?,?,?,?,0)")
  .run(th, "u1", "d1", now, now, now + 8.64e7);

/* /v1/play stub — আসল লাইভ রেসপন্সের আকৃতি (dash + mkv + hls মেশানো) */
let playSources = [
  { id: "cinemaos-mb2-9", type: "dash", quality: "1080p", url: "https://cdn/x.mpd", headers: { Cookie: "c" }, status: 206 },
  { id: "febbox-s3-0", type: "mkv", quality: "2160p", url: "https://nas/4k.mkv", headers: {}, mirrors: ["https://relay/?u=1"], status: 206, provider: "FebBox 4K" },
  { id: "febbox-s3-1", type: "mkv", quality: "1080p", url: "https://nas/1080.mkv", headers: {}, status: 206, provider: "FebBox" },
  { id: "cinemaos-va-0", type: "hls", quality: "Auto", url: "https://vis/p.m3u8", headers: {}, status: 206 },
];
globalThis.fetch = async (u) => {
  if (String(u).includes("/v1/play/"))
    return new Response(JSON.stringify({ title: "Oppenheimer", year: 2023, sources: playSources }), { status: 200 });
  throw new Error("unexpected fetch " + u);
};

const env = { USE_DOWNLOADS: "1", AUTH_SALT: salt, STORE, API_BASE: "https://api.sourovstore.dev" };
const call = (m, p, body, token = TOKEN) =>
  downloadsRoute(new Request("https://account.sourovstore.dev" + p, {
    method: m,
    headers: { "content-type": "application/json", ...(token ? { authorization: "Bearer " + token } : {}) },
    body: body ? JSON.stringify(body) : undefined,
  }), env, {}, p);

let pass = 0, fail = 0;
const check = (n, c, x = "") => { c ? pass++ : fail++; console.log(`${c ? "✅" : "❌"} ${n}${x ? "  " + x : ""}`); };

check("USE_DOWNLOADS ছাড়া 404",
  (await downloadsRoute(new Request("https://x/v1/downloads"), { ...env, USE_DOWNLOADS: "0" }, {}, "/v1/downloads")).status === 404);
check("টোকেন ছাড়া 401", (await call("GET", "/v1/downloads", null, null)).status === 401);

let r = await call("POST", "/v1/downloads/authorize", { type: "movie", id: "872585" });
let j = await r.json();
check("authorize 200", r.status === 200 && j.ok);
check("single-file (mkv) সোর্স বাছে, dash/hls নয়", j.container === "mkv" && j.url.endsWith(".mkv"), j.url);
check("সর্বোচ্চ কোয়ালিটি আগে", j.quality === "2160p");
check("resume সাপোর্ট জানায়", j.resumable === true);
check("mirror ফেরত দেয়", Array.isArray(j.mirrors) && j.mirrors.length === 1);
const dlId = j.downloadId;

r = await call("POST", "/v1/downloads/authorize", { type: "movie", id: "872585" });
j = await r.json();
check("একই টাইটেল দুইবার = একই সারি (কোটা নষ্ট নয়)", j.downloadId === dlId && j.reused === true);

r = await call("POST", "/v1/downloads/authorize", { type: "movie", id: "872585", quality: "1080p" });
j = await r.json();
check("চাইলে নির্দিষ্ট কোয়ালিটি", j.quality === "1080p");

await call("POST", "/v1/downloads/complete", { downloadId: dlId, sizeBytes: 3_500_000_000 });
r = await call("GET", "/v1/downloads");
j = await r.json();
check("তালিকা + সাইজ", j.used === 1 && j.totalBytes === 3_500_000_000 && j.max === 20);

// শুধু dash/hls থাকলে
playSources = [{ id: "d", type: "dash", quality: "1080p", url: "https://cdn/y.mpd", headers: {}, status: 206 }];
r = await call("POST", "/v1/downloads/authorize", { type: "movie", id: "999" });
j = await r.json();
check("ডাউনলোডযোগ্য সোর্স না থাকলে পরিষ্কার বার্তা", r.status === 409 && j.error === "no_downloadable_source");

// refresh পুরনো সারিতে নতুন লিংক
playSources = [{ id: "febbox-s3-9", type: "mkv", quality: "2160p", url: "https://nas/new.mkv", headers: {}, status: 206 }];
r = await call("POST", "/v1/downloads/refresh", { downloadId: dlId });
j = await r.json();
check("refresh নতুন লিংক দেয়", r.status === 200 && j.url === "https://nas/new.mkv");

// কোটা: free = ২০
for (let i = 0; i < 25; i++)
  db.prepare("INSERT INTO downloads (id,user_id,type,tmdb_id,status,created) VALUES (?,?,?,?,'active',?)")
    .run("f" + i, "u1", "movie", 1000 + i, now);
r = await call("POST", "/v1/downloads/authorize", { type: "movie", id: "555" });
j = await r.json();
check("২০-এর বেশি একসাথে রাখা যায় না", r.status === 409 && j.error === "download_limit", `active=${j.active}`);

await call("POST", "/v1/downloads/delete", { downloadId: "f1" });
check("delete করলে সারি বাদ", db.prepare("SELECT status FROM downloads WHERE id='f1'").get().status === "deleted");

check("অজানা রুট 404", (await call("GET", "/v1/downloads/nope")).status === 404);

console.log(`\n${pass} passed, ${fail} failed`);
process.exit(fail ? 1 : 0);
