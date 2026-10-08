/**
 * The second gate, tested (2026-09-09): api.sourovstore.dev wants a real account.
 *
 * Same trick as gate.test.mjs — worker.js is copied to a .mjs so plain Node can
 * import it, and "threw" means the request got past the gates (what lies deeper
 * needs bindings that do not exist here). Each scenario imports its own copy of
 * the module, because the worker deliberately remembers the mode and the token
 * answers per isolate; a fresh import is a fresh isolate.
 */
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync, writeFileSync, mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const dir = mkdtempSync(join(tmpdir(), "mh-apiauth-"));
const copy = join(dir, "worker.mjs");
writeFileSync(copy, readFileSync(join(here, "worker.js"), "utf8").replace('"./lib.js"', '"./lib.mjs"'));
writeFileSync(join(dir, "lib.mjs"), readFileSync(join(here, "lib.js")));

let instance = 0;
async function freshWorker() {
  instance += 1;
  return (await import(copy + "?i=" + instance)).default;
}

const TOKEN = "a".repeat(64);
const OTHER = "b".repeat(64);
const APP_UA = "MovieHouse-Android/1.1.1";

/** D1 stand-in: only the one query the gate makes. */
function store(mode) {
  return {
    prepare(sql) {
      return {
        async first() {
          if (!/app_config/.test(sql)) throw new Error("unexpected sql: " + sql);
          return mode === null ? null : { v: mode };
        },
      };
    },
  };
}

/** The account worker, stood in for. Counts how often it is asked. */
function accountStub({ good = [TOKEN], status = null } = {}) {
  const calls = [];
  globalThis.fetch = async (url, init) => {
    calls.push(String(url));
    assert.match(String(url), /\/v1\/internal\/session-check$/);
    if (status) return new Response("{}", { status });
    const auth = (init.headers.authorization || "").replace(/^Bearer\s+/i, "");
    return good.includes(auth)
      ? new Response(JSON.stringify({ ok: true, userId: "u1" }), { status: 200 })
      : new Response(JSON.stringify({ ok: false, error: "unauthorized" }), { status: 401 });
  };
  return calls;
}

async function call(worker, env, path, headers = {}) {
  const req = new Request("https://api.sourovstore.dev" + path, {
    headers: { "user-agent": APP_UA, ...headers },
  });
  try {
    const res = await worker.fetch(req, env, { waitUntil() {} });
    return { status: res.status, body: await res.text() };
  } catch {
    return { status: "threw", body: "" };
  }
}

const NEEDS_ACCOUNT = [
  "/v1/play/movie/550",
  "/v1/title/movie/550",
  "/v1/season/1396/1",
  "/v1/subtitles/movie/550",
  "/v1/row/trending",
  "/v1/browse?type=movie&sort=popular&page=1",
  "/v1/search?q=fight",
  "/v1/searches",
  "/v1/genres",
];

test('mode "on": the app UA alone no longer opens the paths that cost us money', async () => {
  const worker = await freshWorker();
  accountStub();
  const env = { STORE: store("on") };
  for (const p of NEEDS_ACCOUNT) {
    const r = await call(worker, env, p);
    assert.equal(r.status, 401, p + " should want an account");
    assert.match(r.body, /unauthorized/, p);
  }
});

test('mode "on": a signed-out phone still gets the Welcome posters and the flags', async () => {
  const worker = await freshWorker();
  accountStub();
  const env = { STORE: store("on") };
  for (const p of ["/v1/home", "/v1/config", "/v1/report", "/v1/trailer?v=x", "/v1/health"]) {
    const r = await call(worker, env, p);
    assert.notEqual(r.status, 401, p + " must never ask for an account");
  }
});

test('mode "on": a real session token gets through', async () => {
  const worker = await freshWorker();
  accountStub({ good: [TOKEN] });
  const env = { STORE: store("on") };
  for (const p of NEEDS_ACCOUNT) {
    const r = await call(worker, env, p, { authorization: "Bearer " + TOKEN });
    assert.notEqual(r.status, 401, p + " should pass with a valid token");
  }
});

test('mode "on": someone else\'s made-up token does not', async () => {
  const worker = await freshWorker();
  accountStub({ good: [TOKEN] });
  const env = { STORE: store("on") };
  const r = await call(worker, env, "/v1/play/movie/550", { authorization: "Bearer " + OTHER });
  assert.equal(r.status, 401);
});

test("a token is verified once, then remembered (a binge costs one check, not one per tap)", async () => {
  const worker = await freshWorker();
  const calls = accountStub({ good: [TOKEN] });
  const env = { STORE: store("on") };
  for (let i = 0; i < 6; i += 1) {
    await call(worker, env, "/v1/title/tv/1396", { authorization: "Bearer " + TOKEN });
  }
  assert.equal(calls.length, 1, "the account worker should be asked exactly once");
});

test('mode "soft": everything is checked and nobody is refused', async () => {
  const worker = await freshWorker();
  accountStub({ good: [TOKEN] });
  const env = { STORE: store("soft") };
  for (const p of NEEDS_ACCOUNT) {
    const r = await call(worker, env, p);
    assert.notEqual(r.status, 401, p + " must not be refused while the release is spreading");
  }
});

test('mode "off" (and an unreadable D1) behaves exactly like before today', async () => {
  for (const mode of ["off", null]) {
    const worker = await freshWorker();
    accountStub({ good: [] });
    const env = mode === null ? {} : { STORE: store(mode) };
    const r = await call(worker, env, "/v1/play/movie/550");
    assert.notEqual(r.status, 401, "mode " + mode);
  }
});

test("if the account worker is unwell, the viewer keeps watching", async () => {
  for (const status of [500, 503]) {
    const worker = await freshWorker();
    accountStub({ status });
    const env = { STORE: store("on") };
    const r = await call(worker, env, "/v1/play/movie/550", { authorization: "Bearer " + TOKEN });
    assert.notEqual(r.status, 401, "HTTP " + status + " from the verifier must not stop playback");
  }
});

test("if the account worker cannot be reached at all, the viewer keeps watching", async () => {
  const worker = await freshWorker();
  globalThis.fetch = async () => {
    throw new Error("network down");
  };
  const env = { STORE: store("on") };
  const r = await call(worker, env, "/v1/play/movie/550", { authorization: "Bearer " + TOKEN });
  assert.notEqual(r.status, 401);
});

test("our own ops key still opens everything, with no account at all", async () => {
  const worker = await freshWorker();
  const calls = accountStub({ good: [] });
  const env = { STORE: store("on"), OPS_KEY: "ops-key-for-test" };
  const r = await call(worker, env, "/v1/play/movie/550?key=ops-key-for-test");
  assert.notEqual(r.status, 401);
  assert.equal(calls.length, 0, "the ops key should not even ask the account worker");
});

test("a browser is still stopped by the first gate, before any of this", async () => {
  const worker = await freshWorker();
  accountStub({ good: [TOKEN] });
  const env = { STORE: store("on") };
  const req = new Request("https://api.sourovstore.dev/v1/play/movie/550", {
    headers: { "user-agent": "Mozilla/5.0 Chrome/128.0", authorization: "Bearer " + TOKEN },
  });
  const res = await worker.fetch(req, env, { waitUntil() {} });
  assert.equal(res.status, 403);
});
