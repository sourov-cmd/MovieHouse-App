/**
 * The gate, tested (2026-09-09).
 *
 * `node --test gateway/` — this file only exercises paths that answer before the
 * worker touches D1, KV or `caches`, so it runs in plain Node with no wrangler.
 * A request that gets past the gate is proven by "not 403": the gate is the only
 * thing in front that can answer 403 to a GET, and anything deeper needs bindings
 * that do not exist here, so it throws instead — which is itself proof it passed.
 */
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync, writeFileSync, mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
// worker.js is served to Cloudflare as a module; Node needs the .mjs extension.
const dir = mkdtempSync(join(tmpdir(), "mh-gate-"));
const copy = join(dir, "worker.mjs");
writeFileSync(copy, readFileSync(join(here, "worker.js"), "utf8").replace('"./lib.js"', '"./lib.mjs"'));
writeFileSync(join(dir, "lib.mjs"), readFileSync(join(here, "lib.js")));
const worker = (await import(copy)).default;

const ENV = { BEE_KEY: "ops-key-for-test" };
const APP_UA = "MovieHouse-Android/1.0.8";
const BROWSER_UA =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0 Safari/537.36";

/** Returns the status, or the string "threw" when the handler got past the gate. */
async function call(path, headers = {}) {
  const req = new Request("https://api.sourovstore.dev" + path, { headers });
  try {
    const res = await worker.fetch(req, ENV, { waitUntil() {} });
    return { status: res.status, body: await res.text() };
  } catch {
    return { status: "threw", body: "" };
  }
}

const GATED = [
  "/v1/play/movie/550",
  "/v1/home",
  "/v1/search?q=fight",
  "/v1/title/movie/550",
  "/v1/season/1396/1",
  "/v1/subtitles/movie/550",
  "/v1/browse?type=movie&sort=popular&page=1",
  "/v1/row/trending",
  "/v1/config",
  "/v1/hosts",
  "/v1/mb-recipe",
];

test("no header at all is refused on every content route", async () => {
  for (const p of GATED) {
    const r = await call(p);
    assert.equal(r.status, 403, p + " should be 403 with no User-Agent");
    assert.match(r.body, /forbidden/, p);
  }
});

test("a browser is refused", async () => {
  for (const p of GATED) {
    const r = await call(p, { "user-agent": BROWSER_UA });
    assert.equal(r.status, 403, p + " should be 403 for a browser");
  }
});

test("the app passes on every content route", async () => {
  for (const p of GATED) {
    const r = await call(p, { "user-agent": APP_UA });
    assert.notEqual(r.status, 403, p + " must never be 403 for the app");
  }
});

test("every shipped app version passes, 1.0.0 through 1.0.8", async () => {
  for (let i = 0; i <= 8; i++) {
    const r = await call("/v1/play/movie/550", { "user-agent": `MovieHouse-Android/1.0.${i}` });
    assert.notEqual(r.status, 403, `1.0.${i} must never be 403`);
  }
});

test("our own tooling passes with the ops key, in the query or the header", async () => {
  const q = await call("/v1/play/movie/550?key=" + ENV.BEE_KEY);
  assert.notEqual(q.status, 403);
  const h = await call("/v1/play/movie/550", { "x-mh-key": ENV.BEE_KEY });
  assert.notEqual(h.status, 403);
  const wrong = await call("/v1/play/movie/550?key=not-the-key");
  assert.equal(wrong.status, 403);
});

test("what the app fetches without our User-Agent stays open", async () => {
  // Media3 fetches captions with the stream's own User-Agent, so this must answer.
  const vtt = await call("/v1/subtitle.vtt", { "user-agent": BROWSER_UA });
  assert.equal(vtt.status, 400); // 400 = missing src, i.e. it reached the route
  // The WebView trailer sends a browser User-Agent too.
  const tr = await call("/v1/trailer?key=abc", { "user-agent": BROWSER_UA });
  assert.notEqual(tr.status, 403);
  // Api.report posts with no User-Agent header at all.
  const rep = await worker.fetch(
    new Request("https://api.sourovstore.dev/v1/report", {
      method: "POST",
      body: JSON.stringify({ url: "https://x/y.m3u8", ok: true }),
      headers: { "content-type": "application/json" },
    }),
    ENV,
    { waitUntil() {} },
  ).then((r) => r.status, () => "threw");
  assert.notEqual(rep, 403);
});

test("health is a heartbeat in public and a map only with the key", async () => {
  const pub = await call("/v1/health");
  assert.equal(pub.status, 200);
  assert.equal(pub.body, JSON.stringify({ ok: true }));
  assert.doesNotMatch(pub.body, /resolvers|usePvrplay|febbox|FEBBOX/i);
  // With the key it goes deeper and needs D1/KV, which this test has no bindings for.
  const ours = await call("/v1/health?key=" + ENV.BEE_KEY);
  assert.notEqual(ours.body, JSON.stringify({ ok: true }));
});

test("a preflight no longer tells a web page it may read us", async () => {
  const res = await worker.fetch(
    new Request("https://api.sourovstore.dev/v1/play/movie/550", { method: "OPTIONS" }),
    ENV,
    { waitUntil() {} },
  );
  assert.equal(res.status, 204);
  assert.equal(res.headers.get("access-control-allow-origin"), null);
});

test("a refusal carries no wildcard either", async () => {
  const res = await worker.fetch(
    new Request("https://api.sourovstore.dev/v1/home", { headers: { origin: "https://evil.example" } }),
    ENV,
    { waitUntil() {} },
  );
  assert.equal(res.status, 403);
  assert.equal(res.headers.get("access-control-allow-origin"), null);
});

/**
 * The captions proxy is not a general purpose fetcher (added 2026-09-09).
 *
 * These cases answer before any network call: a refused host is refused by the guard,
 * and an allowed host proves it passed the guard by trying to reach the internet and
 * failing in this offline test (either a 502 from the route's own catch, or a throw).
 */
test("subtitle.vtt refuses a host that is not a caption provider", async () => {
  for (const src of [
    "https://example.com/",
    "https://api.ipify.org/",
    "http://169.254.169.254/latest/meta-data/",
    "https://subdl.com.evil.example/x.srt",
    "file:///etc/passwd",
  ]) {
    const res = await call("/v1/subtitle.vtt?src=" + encodeURIComponent(src));
    assert.equal(res.status, 403, src + " should be refused");
    assert.match(res.body, /subtitle source not allowed/);
  }
});

test("subtitle.vtt still accepts the real caption sources", async () => {
  for (const src of [
    "/subtitle/3596019-8513353.zip",             // SubDL's own site-relative form
    "https://dl.subdl.com/subtitle/1-2.zip",
    "https://sub.wyzie.ru/anything.srt",
    "https://dl.opensubtitles.org/x/y.srt",
  ]) {
    const res = await call("/v1/subtitle.vtt?src=" + encodeURIComponent(src));
    assert.notEqual(res.status, 403, src + " must not be refused");
  }
});

test("an ops key can still test any caption URL", async () => {
  const res = await call(
    "/v1/subtitle.vtt?key=" + ENV.BEE_KEY + "&src=" + encodeURIComponent("https://example.com/x.srt"),
  );
  assert.notEqual(res.status, 403);
});

test("the egress probe will not be pointed at a private address", async () => {
  for (const t of ["http://127.0.0.1/", "http://169.254.169.254/", "http://10.0.0.1/",
                   "http://192.168.1.1/", "http://localhost:8080/", "gopher://x/"]) {
    const res = await call("/v1/egress/probe?key=" + ENV.BEE_KEY + "&target=" + encodeURIComponent(t));
    assert.equal(res.status, 400, t + " should be refused");
    assert.match(res.body, /bad_target/);
  }
});
