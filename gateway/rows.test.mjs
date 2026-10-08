/**
 * The shelves keep going (2026-09-09).
 * =============================================================================
 * `node --test gateway/rows.test.mjs`
 *
 * The app's `PagedRail` asks for the next page only when the row it was given carries a
 * `nextPage`. The gateway never sent one, so every shelf stopped at twenty posters even
 * though `/v1/row/{id}?page=2` had always worked. These tests pin the contract from the
 * outside: full page -> more; short page -> end; empty page -> end (or the phone would
 * ask forever); page 500 -> end, because TMDB refuses to go past it.
 *
 * TMDB is stubbed, so nothing here depends on the network or on a key.
 */
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync, writeFileSync, mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const dir = mkdtempSync(join(tmpdir(), "mh-rows-"));
const copy = join(dir, "worker.mjs");
writeFileSync(copy, readFileSync(join(here, "worker.js"), "utf8").replace('"./lib.js"', '"./lib.mjs"'));
writeFileSync(join(dir, "lib.mjs"), readFileSync(join(here, "lib.js")));
const worker = (await import(copy)).default;

const APP_UA = "MovieHouse-Android/1.1.0";
const ENV = { TMDB_API_KEY: "test-key" };

/** One TMDB result that survives `card()` (it needs a poster) and `dropAdult`. */
const result = (i) => ({
  id: 1000 + i,
  title: "Title " + i,
  poster_path: "/p" + i + ".jpg",
  backdrop_path: "/b" + i + ".jpg",
  vote_average: 7.1,
  vote_count: 250,
  release_date: "2024-01-01",
  adult: false,
});

/** Stubs the edge cache and TMDB, and returns `n` results for every TMDB call. */
function serve(n, { posterless = false } = {}) {
  globalThis.caches = { default: { match: async () => undefined, put: async () => {} } };
  globalThis.fetch = async () =>
    new Response(
      JSON.stringify({
        page: 1,
        total_pages: 500,
        results: Array.from({ length: n }, (_, i) =>
          posterless ? { id: 2000 + i, title: "No art " + i } : result(i)),
      }),
      { headers: { "content-type": "application/json" } },
    );
}

async function row(path) {
  const res = await worker.fetch(
    new Request("https://api.sourovstore.dev" + path, { headers: { "user-agent": APP_UA } }),
    ENV,
    { waitUntil() {} },
  );
  assert.equal(res.status, 200, path + " should answer 200");
  return res.json();
}

test("a full page says there is another one", async () => {
  serve(20);
  const r = await row("/v1/row/action");
  assert.equal(r.items.length, 20);
  assert.equal(r.hasMore, true);
  assert.equal(r.nextPage, 2);
});

test("page two points at page three, so the shelf never stops on its own", async () => {
  serve(20);
  const r = await row("/v1/row/action?page=2");
  assert.equal(r.hasMore, true);
  assert.equal(r.nextPage, 3);
});

test("a short page is the end of the shelf", async () => {
  serve(7);
  const r = await row("/v1/row/comedy");
  assert.equal(r.items.length, 7);
  assert.equal(r.hasMore, false);
  assert.equal(r.nextPage, null);
});

test("a full page that yields no cards still ends the shelf", async () => {
  // Without this the phone would append nothing and immediately ask again, for ever.
  serve(20, { posterless: true });
  const r = await row("/v1/row/horror");
  assert.equal(r.items.length, 0);
  assert.equal(r.hasMore, false);
  assert.equal(r.nextPage, null);
});

test("the shelf stops at TMDB's last allowed page", async () => {
  serve(20);
  const r = await row("/v1/row/drama?page=500");
  assert.equal(r.items.length, 20);
  assert.equal(r.hasMore, false);
  assert.equal(r.nextPage, null);
});

test("the home feed carries the signal on its eager shelves too", async () => {
  serve(20);
  const home = await row("/v1/home");
  assert.ok(home.rows.length > 0, "home should have shelves");
  for (const r of home.rows) {
    if (r.id === "top10") continue; // ঠিক দশটাই — নিচে আলাদা টেস্ট
    assert.equal(r.hasMore, true, r.id + " should be swipeable");
    assert.equal(r.nextPage, 2, r.id + " should point at page two");
  }
  // The lazily loaded shelves are still just references; the app fetches them by id.
  assert.ok(Array.isArray(home.more) && home.more.length > 0);
});

test("an unknown shelf is still a 404, not an empty pageable row", async () => {
  serve(20);
  const res = await worker.fetch(
    new Request("https://api.sourovstore.dev/v1/row/not_a_row", { headers: { "user-agent": APP_UA } }),
    ENV,
    { waitUntil() {} },
  );
  assert.equal(res.status, 404);
});

test("\"Top 10\" means ten, and it does not swipe on forever", async () => {
  serve(20);
  const home = await row("/v1/home");
  const top = home.rows.find((r) => r.id === "top10");
  assert.ok(top, "the home feed should still open with Top 10");
  assert.equal(top.items.length, 10);
  assert.equal(top.numbered, true);
  assert.equal(top.hasMore, false);
  assert.equal(top.nextPage, null);
  // সরাসরি চাইলেও একই — পুরোনো অ্যাপ যদি page=2 চায়, শেলফ বাড়ে না
  const direct = await row("/v1/row/top10?page=2");
  assert.equal(direct.items.length, 10);
  assert.equal(direct.hasMore, false);
});
