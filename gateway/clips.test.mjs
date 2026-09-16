// Reactions on clips: the rules of our own endpoint.
// ===========================================================================
// The owner asked for reactions on 2026-09-16 ("এখানে যদি Reaction দেওয়ার সিস্টেম থাকতো তাহলে
// ষোলোকলা পূর্ণ হতো ভাই"). The origin has none we may write to, so these two routes are ours,
// and being ours they are the ones that can be got wrong quietly:
//
//  * a kind that is not on the allowlist must be refused rather than opening a row of junk
//    that would then have to be cleaned out of a live database;
//  * a count must never go below zero — the app sends -1 to take a reaction back, and two
//    of those in a row (a double tap, a retry, a stale phone) would otherwise leave the
//    number at -1 for everybody;
//  * reading is a GET and writing is a POST, so a crawler cannot inflate anything.
//
// Run: node --test gateway/clips.test.mjs
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const src = readFileSync(join(dirname(fileURLToPath(import.meta.url)), "worker.js"), "utf8");

const kinds = await import(
  "data:text/javascript," +
    encodeURIComponent(
      src.match(/const CLIP_REACTIONS = \[[^\]]*\];/)[0] + "\nexport { CLIP_REACTIONS };",
    )
).then((m) => m.CLIP_REACTIONS);

test("the reaction kinds are a real allowlist", () => {
  assert.ok(kinds.length >= 1);
  assert.equal(new Set(kinds).size, kinds.length, "no duplicates");
  for (const k of kinds) {
    assert.equal(k, k.toLowerCase(), "kinds are compared lowercased, so they must be lowercase");
    assert.match(k, /^[a-z]+$/);
  }
  assert.ok(kinds.includes("like"), "the heart the app draws is 'like'");
});

test("a kind that is not on the list is refused, not stored", () => {
  const fn = src.match(/async function routeClipReact\(env, request\) \{[\s\S]*?\n\}\n/)[0];
  assert.match(fn, /CLIP_REACTIONS\.includes\(kind\)/);
  assert.match(fn, /return json\(\{ error: "bad_request" \}, 400\)/);
});

test("one tap moves one count, in one direction or the other", () => {
  const fn = src.match(/async function routeClipReact\(env, request\) \{[\s\S]*?\n\}\n/)[0];
  // Whatever the phone sends, the delta is +1 or -1 and nothing else.
  assert.match(fn, /const delta = body\.delta === -1 \? -1 : 1;/);
});

test("a count can never go negative", () => {
  const fn = src.match(/async function routeClipReact\(env, request\) \{[\s\S]*?\n\}\n/)[0];
  assert.match(fn, /MAX\(0, clip_reactions\.n \+ \?3\)/);
});

test("reading is a GET, writing is a POST, and both are registered", () => {
  assert.match(src, /if \(p === "\/v1\/clips\/reactions"\) return routeClipReactions\(env, url\);/);
  assert.match(
    src,
    /if \(p === "\/v1\/clips\/react" && request\.method === "POST"\) return routeClipReact\(env, request\);/,
  );
});

test("a feed page asks once: the read takes many ids and caps them", () => {
  const fn = src.match(/async function routeClipReactions\(env, url\) \{[\s\S]*?\n\}\n/)[0];
  assert.match(fn, /\.slice\(0, 40\)/, "their own batch ceiling, so one page is one request");
  assert.match(fn, /WHERE mini_id IN \(\$\{marks\}\)/);
});

test("the table is created on first use, so moving accounts needs no migration", () => {
  const fn = src.match(/async function ensureClipTable\(env\) \{[\s\S]*?\n\}\n/)[0];
  assert.match(fn, /CREATE TABLE IF NOT EXISTS clip_reactions/);
  assert.match(fn, /PRIMARY KEY \(mini_id, kind\)/);
});

test("the type-ahead endpoint is in the recipe, not compiled into the APK", () => {
  assert.match(src, /searchSuggest: "\/wefeed-mobile-bff\/subject-api\/search-suggest"/);
});
