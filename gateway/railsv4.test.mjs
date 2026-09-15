// The v4 home tree: what may and may not be in it.
// ===========================================================================
// Every shelf in MB_RAILS_V4 was measured against MovieBox's live API on 2026-09-15
// before it was written (see the block comment above it in worker.js). These tests pin
// the rules that measurement cannot pin by itself — the ones a future edit would break
// silently:
//
//  • `classify` is accepted, answered 200 and SILENTLY IGNORED when the value is one
//    their server does not know, so a language shelf built on an unmeasured value shows
//    the general catalogue under a language heading. Only the eight proven values may
//    appear here, ever.
//  • Their sections 4 and 5 are audiobooks and nursery rhymes with nothing playable
//    behind them, and the app drops those rows anyway — a recipe must not send them.
//  • A shelf named after MovieBox breaks the owner's standing rule that their name
//    appears nowhere in our interface.
//  • Adult shelves live behind the 18+ entry and are never marked for home.
//
// Run: node --test gateway/railsv4.test.mjs
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const src = readFileSync(join(dirname(fileURLToPath(import.meta.url)), "worker.js"), "utf8");

function lift(name) {
  const m = src.match(new RegExp(`const ${name} = \\[[\\s\\S]*?\\n\\];\\n`));
  assert.ok(m, `${name} not found in worker.js`);
  return m[0];
}

const sandbox = lift("MB_RAILS_V4") + lift("MB_TABS_V4")
  + "\nexport { MB_RAILS_V4, MB_TABS_V4 };";
const { MB_RAILS_V4, MB_TABS_V4 } =
  await import("data:text/javascript," + encodeURIComponent(sandbox));

/** The only `classify` values measured to really filter (2026-09-15). */
const PROVEN_CLASSIFY = new Set([
  "Hindi dub", "Bengali dub", "Tamil dub", "Telugu dub",
  "Punjabi dub", "Malayalam dub", "Kannada dub", "English dub",
]);

/** The only `country` values measured to return rows, all of them from earlier sessions. */
const PROVEN_COUNTRY = new Set([
  "Bangladesh", "India", "Pakistan", "Korea", "Japan", "China", "Turkey", "Thailand",
  "Indonesia", "Philippines", "Nigeria", "Egypt", "United States",
]);

test("the tree is not empty and every id is unique", () => {
  assert.ok(MB_RAILS_V4.length > 100, "expected the measured tree, got " + MB_RAILS_V4.length);
  const ids = MB_RAILS_V4.map((r) => r.id);
  assert.equal(new Set(ids).size, ids.length, "duplicate rail id");
});

test("no shelf is named after the library it comes from", () => {
  for (const r of MB_RAILS_V4) {
    assert.doesNotMatch(r.title, /moviebox|aoneroom|inmoviebox|febbox/i, r.id);
  }
});

test("every classify value is one that was measured to really filter", () => {
  for (const r of MB_RAILS_V4) {
    if (r.classify) assert.ok(PROVEN_CLASSIFY.has(r.classify), `${r.id}: ${r.classify}`);
  }
});

test("every country value is one that was measured to return rows", () => {
  for (const r of MB_RAILS_V4) {
    if (r.country) assert.ok(PROVEN_COUNTRY.has(r.country), `${r.id}: ${r.country}`);
  }
});

test("their audiobook and nursery-rhyme sections are not shipped", () => {
  for (const r of MB_RAILS_V4) {
    assert.notEqual(r.subjectType, 4, r.id);
    assert.notEqual(r.subjectType, 5, r.id);
  }
});

test("sort is only their own two orderings", () => {
  for (const r of MB_RAILS_V4) {
    if (r.sort) assert.ok(["ForYou", "Latest"].includes(r.sort), `${r.id}: ${r.sort}`);
  }
});

test("every shelf belongs to a tab that exists", () => {
  const tabs = new Set(MB_TABS_V4.map((t) => t.id));
  for (const r of MB_RAILS_V4) {
    assert.ok(r.tab, r.id + " has no tab");
    assert.ok(tabs.has(r.tab), `${r.id}: unknown tab ${r.tab}`);
  }
  // A tab with no shelves would draw an empty page in the strip.
  for (const t of MB_TABS_V4) {
    assert.ok(MB_RAILS_V4.some((r) => r.tab === t.id), "empty tab " + t.id);
  }
});

test("18+ shelves are behind the door: adult, never on home, and only in the 18+ tab", () => {
  for (const r of MB_RAILS_V4) {
    if (r.adult) {
      assert.equal(r.home, false, r.id + " adult on home");
      assert.equal(r.tab, "adult", r.id);
    }
    if (r.tab === "adult") assert.equal(r.adult, true, r.id + " in 18+ tab without the flag");
  }
});

test("home carries shelves, and only from the home tab", () => {
  const home = MB_RAILS_V4.filter((r) => r.home);
  assert.ok(home.length >= 10, "home has only " + home.length + " shelves");
  for (const r of home) assert.equal(r.tab, "home", r.id);
});

test("Clips and Music are not home shelves: the owner wants them as their own sections", () => {
  for (const r of MB_RAILS_V4) {
    if (r.subjectType === 6 || r.subjectType === 7) assert.equal(r.home, false, r.id);
  }
});

test("every shelf has a title and a real subjectType", () => {
  for (const r of MB_RAILS_V4) {
    assert.ok(r.title && r.title.trim().length, r.id);
    assert.ok(Number.isInteger(r.subjectType) && r.subjectType > 0, r.id);
  }
});
