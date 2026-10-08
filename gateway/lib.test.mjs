/**
 * MovieHouse Library (gateway/lib.js), tested without the network: the packer is undone on two saved embed
 * pages (luluvdo, vidhide — fetched 2026-10-08), the m3u8 is found in what comes out, and a Library id is
 * answered by the Library routes in the router (a subtitles call for one never reaches TMDB).
 */
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync, writeFileSync, mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const dir = mkdtempSync(join(tmpdir(), "mh-lib-"));
writeFileSync(join(dir, "lib.mjs"), readFileSync(join(here, "lib.js")));
writeFileSync(join(dir, "worker.mjs"), readFileSync(join(here, "worker.js"), "utf8").replace('"./lib.js"', '"./lib.mjs"'));
const lib = await import(join(dir, "lib.mjs"));
const worker = (await import(join(dir, "worker.mjs"))).default;

test("luluvdo embed page unpacks to an HLS master", () => {
  const html = readFileSync(join(here, "fixtures", "lulu-embed.html"), "utf8");
  assert.equal(lib.m3u8In(html), null, "the packed page shows no m3u8 before unpacking");
  const js = lib.unpack(html);
  assert.ok(js && js.includes("sources"), "unpacked");
  const m3u8 = lib.m3u8In(js);
  assert.match(m3u8, /^https:\/\/[^/]+\.tnmr\.org\/.*master\.m3u8\?/);
});

test("vidhide embed page unpacks to an HLS master", () => {
  const html = readFileSync(join(here, "fixtures", "vidhide-embed.html"), "utf8");
  const m3u8 = lib.m3u8In(lib.unpack(html));
  assert.match(m3u8, /^https:\/\/[^/]+\.acek-cdn\.com\/.*master\.m3u8/);
});

test("a page without the packer is left alone", () => {
  assert.equal(lib.unpack("<html>plain</html>"), null);
});

test("Library ids start at 2,000,000,000; TMDB and MovieBox ids never do", () => {
  assert.equal(lib.isLibId(2000000000), true);
  assert.equal(lib.isLibId("2000000123"), true);
  assert.equal(lib.isLibId(1999999999), false);
  assert.equal(lib.isLibId(550), false);
  assert.equal(lib.isLibId(-1000000), false);
});

test("router: subtitles for a Library id answer empty without touching TMDB", async () => {
  const req = new Request("https://api.sourovstore.dev/v1/subtitles/movie/2000000000", { headers: { "user-agent": "MovieHouse-Android/1.2.43" } });
  const res = await worker.fetch(req, { BEE_KEY: "k" }, { waitUntil() {} });
  assert.equal(res.status, 200);
  assert.deepEqual(await res.json(), { subtitles: [] });
});

test("router: a TMDB id still goes the TMDB way (no keys here, so it fails past the gate, never 404)", async () => {
  const req = new Request("https://api.sourovstore.dev/v1/title/movie/550", { headers: { "user-agent": "MovieHouse-Android/1.2.43" } });
  let where = "";
  try { const res = await worker.fetch(req, { BEE_KEY: "k" }, { waitUntil() {} }); where = String(res.status); }
  catch (e) { where = String(e && e.message); }
  assert.match(where, /tmdb_failed|^502$/);
});
