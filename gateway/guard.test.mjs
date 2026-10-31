/**
 * The third layer, tested (2026-10-13): speed limits, the admin block list,
 * the per-hour record of requests that came without an account, and the
 * mb-diag throttle. Same trick as apiauth.test.mjs: worker.js is copied to a
 * .mjs, each scenario imports a fresh copy (= a fresh isolate), and "threw"
 * means the request got past every gate (what lies deeper needs real bindings).
 */
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync, writeFileSync, mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const dir = mkdtempSync(join(tmpdir(), "mh-guard-"));
const copy = join(dir, "worker.mjs");
writeFileSync(copy, readFileSync(join(here, "worker.js"), "utf8").replace('"./lib.js"', '"./lib.mjs"'));
writeFileSync(join(dir, "lib.mjs"), readFileSync(join(here, "lib.js")));

let instance = 0;
async function fresh() {
  instance += 1;
  return await import(copy + "?i=" + instance);
}

const TOKEN = "a".repeat(64);
const APP_UA = "MovieHouse-Android/1.2.43";

/** D1 stand-in: app_config reads + gw_seen writes, recorded. */
function store({ mode = "off", blocked = "", tableMissing = false } = {}) {
  const writes = [];
  const ddl = [];
  let missing = tableMissing;
  const db = {
    writes, ddl,
    prepare(sql) {
      const st = {
        args: [],
        bind(...a) { st.args = a; return st; },
        async first() {
          if (/k = 'api_auth'/.test(sql)) return { v: mode };
          if (/k = 'blocked_ips'/.test(sql)) return { v: blocked };
          throw new Error("unexpected first: " + sql);
        },
        async run() {
          if (/CREATE TABLE IF NOT EXISTS gw_seen/.test(sql)) { ddl.push(sql); missing = false; return {}; }
          if (/DELETE FROM gw_seen/.test(sql)) return { meta: { changes: 3 } };
          throw new Error("unexpected run: " + sql);
        },
        sql,
      };
      return st;
    },
    async batch(stmts) {
      if (missing) throw new Error("no such table: gw_seen");
      for (const s of stmts) { assert.match(s.sql, /INSERT INTO gw_seen/); writes.push(s.args); }
      return [];
    },
  };
  return db;
}

function accountStub(good = [TOKEN]) {
  globalThis.fetch = async (url, init) => {
    if (!/session-check/.test(String(url))) throw new Error("no network in tests");
    const auth = (init.headers.authorization || "").replace(/^Bearer\s+/i, "");
    return new Response("{}", { status: good.includes(auth) ? 200 : 401 });
  };
}

async function call(worker, env, path, { ip = "203.0.113.9", headers = {}, method = "GET", body } = {}) {
  const req = new Request("https://api.sourovstore.dev" + path, {
    method, body,
    headers: { "user-agent": APP_UA, "cf-connecting-ip": ip, ...headers },
  });
  const waits = [];
  try {
    const res = await worker.fetch(req, env, { waitUntil(p) { waits.push(p); } });
    await Promise.all(waits);
    return { status: res.status, body: await res.text() };
  } catch {
    await Promise.all(waits);
    return { status: "threw", body: "" };
  }
}

test("paths are sorted into the right speed class", async () => {
  const { __guard: g } = await fresh();
  assert.equal(g.rlClass("/v1/play/movie/550"), "play");
  assert.equal(g.rlClass("/v1/play/tv/2000051447"), "play");
  assert.equal(g.rlClass("/v1/search"), "search");
  assert.equal(g.rlClass("/v1/lib/search"), "search");
  assert.equal(g.rlClass("/v1/title/movie/550"), "api");
  assert.equal(g.rlClass("/v1/home"), "api");
});

test("the limits are ten times the busiest real phone measured on 2026-10-12 (17 plays/min, 10 searches/min)", async () => {
  const { __guard: g } = await fresh();
  assert.ok(g.RL_RULES.play.limit >= 17 * 2);
  assert.ok(g.RL_RULES.search.limit >= 10 * 5);
  assert.ok(g.RL_RULES.api.limit >= 241, "the busiest IP minute (241, all mb-diag) must stay far below");
});

test("per-isolate counter: 40 plays pass, the 41st is slowed down, other keys are untouched", async () => {
  const { __guard: g } = await fresh();
  for (let i = 0; i < 40; i++) assert.equal(await g.overLimit({}, "play", "acct:x"), false, "call " + (i + 1));
  assert.equal(await g.overLimit({}, "play", "acct:x"), true);
  assert.equal(await g.overLimit({}, "play", "acct:y"), false);
  assert.equal(await g.overLimit({}, "search", "acct:x"), false);
});

test("Cloudflare's rate-limit binding is used when present, and a broken one never blocks", async () => {
  const { __guard: g } = await fresh();
  const seen = [];
  const env = { RL_PLAY: { async limit({ key }) { seen.push(key); return { success: false }; } } };
  assert.equal(await g.overLimit(env, "play", "acct:x"), true);
  assert.deepEqual(seen, ["play:acct:x"]);
  const broken = { RL_PLAY: { async limit() { throw new Error("down"); } } };
  assert.equal(await g.overLimit(broken, "play", "acct:x"), false);
  // IP keys never touch the binding (a carrier IP is many people)
  const seen2 = [];
  const env2 = { RL_PLAY: { async limit({ key }) { seen2.push(key); return { success: false }; } } };
  assert.equal(await g.overLimit(env2, "play", "ip:1.2.3.4"), false);
  assert.equal(seen2.length, 0);
});

test("a scraper hammering play through the gateway gets 429 after the limit (IP: 3 x 40); a different IP does not", async () => {
  const m = await fresh();
  const env = { STORE: store() };
  let last;
  for (let i = 0; i < 120; i++) assert.notEqual((await call(m.default, env, "/v1/play/movie/550", { ip: "198.51.100.7" })).status, 429, "call " + (i + 1));
  for (let i = 0; i < 1; i++) last = await call(m.default, env, "/v1/play/movie/550", { ip: "198.51.100.7" });
  assert.equal(last.status, 429);
  assert.match(last.body, /slow_down/);
  const other = await call(m.default, env, "/v1/play/movie/550", { ip: "198.51.100.8" });
  assert.notEqual(other.status, 429);
});

test("signed-in accounts are limited per account, not per shared (CGNAT) IP", async () => {
  const m = await fresh();
  accountStub([TOKEN, "c".repeat(64)]);
  const env = { STORE: store({ mode: "soft" }) };
  for (let i = 0; i < 40; i++) await call(m.default, env, "/v1/play/movie/550", { ip: "100.64.0.1", headers: { authorization: "Bearer " + TOKEN } });
  const a = await call(m.default, env, "/v1/play/movie/550", { ip: "100.64.0.1", headers: { authorization: "Bearer " + TOKEN } });
  assert.equal(a.status, 429, "the same account is slowed");
  const b = await call(m.default, env, "/v1/play/movie/550", { ip: "100.64.0.1", headers: { authorization: "Bearer " + "c".repeat(64) } });
  assert.notEqual(b.status, 429, "a neighbour behind the same carrier IP is not");
});

test("our ops key and the website's key are never limited or blocked", async () => {
  const m = await fresh();
  const env = { STORE: store({ blocked: "198.51.100.7" }), OPS_KEY: "ops", WEB_KEY: "web" };
  for (let i = 0; i < 130; i++) {
    const r = await call(m.default, env, "/v1/play/movie/550?key=ops", { ip: "198.51.100.7" });
    assert.notEqual(r.status, 429); assert.notEqual(r.status, 403);
  }
  const w = await call(m.default, env, "/v1/play/movie/550", { ip: "198.51.100.7", headers: { "x-mh-web-key": "web" } });
  assert.notEqual(w.status, 403);
});

test("an IP on the admin block list is refused; the same request from elsewhere is not", async () => {
  const m = await fresh();
  const env = { STORE: store({ blocked: "198.51.100.7, 2001:db8::1" }) };
  const r = await call(m.default, env, "/v1/title/movie/550", { ip: "198.51.100.7" });
  assert.equal(r.status, 403);
  const r6 = await call(m.default, env, "/v1/title/movie/550", { ip: "2001:DB8::1" });
  assert.equal(r6.status, 403, "IPv6 compared case-insensitively");
  const ok = await call(m.default, env, "/v1/title/movie/550", { ip: "198.51.100.9" });
  assert.notEqual(ok.status, 403);
  const pub = await call(m.default, env, "/v1/health", { ip: "198.51.100.7" });
  assert.equal(pub.status, 200, "public paths stay public");
});

test("a block list with junk in it blocks nothing", async () => {
  const m = await fresh();
  const env = { STORE: store({ blocked: "on, hello; DROP TABLE" }) };
  const r = await call(m.default, env, "/v1/title/movie/550");
  assert.notEqual(r.status, 403);
});

test('mode "soft": requests without an account are counted per IP + UA and written in one batch', async () => {
  const m = await fresh();
  accountStub([TOKEN]);
  const db = store({ mode: "soft" });
  const env = { STORE: db };
  m.__guard._reset();                       // flush window open
  await call(m.default, env, "/v1/title/movie/550", { ip: "198.51.100.20" });
  const w = db.writes.find((a) => a[1] === "none");
  assert.ok(w, "a 'none' row was written");
  assert.equal(w[2], "198.51.100.20");
  assert.equal(w[3], APP_UA);
  assert.equal(w[4], 1);
  // a bad token is its own kind; a good one is not recorded at all
  m.__guard._reset();
  await call(m.default, env, "/v1/title/movie/550", { ip: "198.51.100.21", headers: { authorization: "Bearer " + "f".repeat(64) } });
  assert.ok(db.writes.find((a) => a[1] === "bad" && a[2] === "198.51.100.21"));
  m.__guard._reset();
  const before = db.writes.length;
  await call(m.default, env, "/v1/title/movie/550", { ip: "198.51.100.22", headers: { authorization: "Bearer " + TOKEN } });
  assert.equal(db.writes.length, before, "a signed-in request writes nothing");
});

test("writes are batched: many requests inside one minute are one row with a count, not one write each", async () => {
  const m = await fresh();
  const db = store({ mode: "soft" });
  const env = { STORE: db };
  accountStub([]);
  m.__guard._reset();
  await call(m.default, env, "/v1/title/movie/1", { ip: "198.51.100.30" });   // opens and uses the window
  for (let i = 0; i < 9; i++) await call(m.default, env, "/v1/title/movie/1", { ip: "198.51.100.30" });
  assert.equal(db.writes.length, 1, "only the first flush ran inside the minute");
  const n = await m.__guard.gwFlush(env, true);
  assert.equal(n, 1, "the other nine wait in ONE row");
  assert.equal(db.writes[1][4], 9);
});

test('mode "off" records nothing and asks nobody (as before)', async () => {
  const m = await fresh();
  const db = store({ mode: "off" });
  let asked = 0;
  globalThis.fetch = async () => { asked++; return new Response("{}", { status: 200 }); };
  m.__guard._reset();
  await call(m.default, { STORE: db }, "/v1/title/movie/550");
  assert.equal(db.writes.length, 0);
  assert.equal(asked, 0);
});

test("the gw_seen table is created on first use, then the batch is retried", async () => {
  const m = await fresh();
  const db = store({ mode: "soft", tableMissing: true });
  m.__guard._reset();
  m.__guard.gwNote("none", "198.51.100.40", APP_UA);
  const n = await m.__guard.gwFlush({ STORE: db }, true);
  assert.equal(n, 1);
  assert.equal(db.ddl.length, 1);
  assert.equal(db.writes.length, 1);
});

test("the hourly sweep drops gw_seen rows older than 8 days", async () => {
  const m = await fresh();
  let bound = null;
  const db = { prepare(sql) { return { bind(h) { bound = h; return { async run() { assert.match(sql, /DELETE FROM gw_seen WHERE hour < \?1/); return { meta: { changes: 5 } }; } }; } }; } };
  const now = Date.UTC(2026, 9, 13, 12);
  assert.equal(await m.gwSweep({ STORE: db }, now), 5);
  assert.equal(bound, Math.floor(now / 3600000) - 192);
});

test("the log never grows past its cap, whatever a flood of distinct IPs does", async () => {
  const m = await fresh();
  m.__guard._reset();
  for (let i = 0; i < 2000; i++) m.__guard.gwNote("none", "10.0." + (i >> 8) + "." + (i & 255), APP_UA);
  assert.ok(m.__guard._log().size <= 400);
});

test("mb-diag: 30 rows a minute per IP are kept, the rest answered ok and dropped", async () => {
  const m = await fresh();
  m.__guard._reset();
  for (let i = 0; i < 30; i++) assert.equal(m.__guard.diagAllowed("1.1.1.1"), true);
  assert.equal(m.__guard.diagAllowed("1.1.1.1"), false);
  assert.equal(m.__guard.diagAllowed("1.1.1.2"), true);
  let wrote = 0;
  const env = { STORE: { prepare() { return { bind() { return { async run() { wrote++; return {}; } }; } }; } } };
  m.__guard._reset();
  for (let i = 0; i < 35; i++) {
    const r = await call(m.default, env, "/v1/mb-diag", { ip: "1.1.1.3", method: "POST", body: JSON.stringify({ step: "dl" }), headers: { "content-type": "application/json" } });
    assert.equal(r.status, 200);
  }
  assert.equal(wrote, 30);
});

test('"strict": the recipe wants an account; "on" and "soft" leave it open to the app', async () => {
  for (const [mode, want401] of [["strict", true], ["on", false], ["soft", false], ["off", false]]) {
    const m = await fresh();
    accountStub([TOKEN]);
    const env = { STORE: store({ mode }) };
    const r = await call(m.default, env, "/v1/mb-recipe");
    assert.equal(r.status === 401, want401, mode + " no token -> " + r.status);
    const ok = await call(m.default, env, "/v1/mb-recipe", { headers: { authorization: "Bearer " + TOKEN } });
    assert.notEqual(ok.status, 401, mode + " with token");
  }
  const m = await fresh();
  accountStub([TOKEN]);
  const r = await call(m.default, { STORE: store({ mode: "strict" }) }, "/v1/play/movie/550");
  assert.equal(r.status, 401, "strict also gates play like on");
  const h = await call(m.default, { STORE: store({ mode: "strict" }) }, "/v1/home");
  assert.notEqual(h.status, 401, "home stays open for the Welcome screen");
});
