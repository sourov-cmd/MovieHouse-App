// The recipe's version gate.
// ===========================================================================
// National categories and home shelves are served only to 1.2.0 and later. The whole
// safety argument for deploying this ahead of the app release is that an older phone gets
// exactly what it gets today, so that is what these tests pin.
//
// Why it matters: an older build parses `id`, `title`, `subjectType`, `genre` and the
// flags, and ignores anything else — including `country`. Handed a "Bengali Cinema" row it
// would fill it from the unfiltered catalogue and show American films under a Bangladeshi
// heading. Bumping the recipe's own `version` is not an option either: the app refuses a
// recipe from the future outright and would lose the entire library rather than one shelf.
//
// Run: node --test gateway/recipe.test.mjs
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const src = readFileSync(join(dirname(fileURLToPath(import.meta.url)), "worker.js"), "utf8");

/** Lift the pieces under test out of the worker without executing the whole module. */
function lift(name, kind = "function") {
  const re = kind === "function"
    ? new RegExp(`function ${name}\\([\\s\\S]*?\\n}\\n`)
    : new RegExp(`const ${name} = \\[[\\s\\S]*?\\n\\];\\n`);
  const m = src.match(re);
  assert.ok(m, `${name} not found in worker.js`);
  return m[0];
}

const sandbox = lift("appVersion") + lift("atLeast") + lift("MB_COUNTRY_RAILS", "const")
  + "\nexport { appVersion, atLeast, MB_COUNTRY_RAILS };";
const { appVersion, atLeast, MB_COUNTRY_RAILS } =
  await import("data:text/javascript," + encodeURIComponent(sandbox));

const req = (ua) => ({ headers: { get: () => ua } });

test("every build in the field today is below the gate", () => {
  for (const v of ["1.0.0", "1.1.5", "1.1.8", "1.1.9"]) {
    assert.equal(atLeast(req(`MovieHouse-Android/${v}`), 1, 2, 0), false, v);
  }
});

test("the release that understands these rows is above it", () => {
  for (const v of ["1.2.0", "1.2.1", "1.3.0", "2.0.0", "10.0.0"]) {
    assert.equal(atLeast(req(`MovieHouse-Android/${v}`), 1, 2, 0), true, v);
  }
});

test("anything that is not our app is treated as old", () => {
  for (const ua of ["", "curl/8.4.0", "Mozilla/5.0", "MovieHouse-Android/", "MovieHouse-iOS/9.9.9"]) {
    assert.equal(atLeast(req(ua), 1, 2, 0), false, JSON.stringify(ua));
  }
});

test("version parts compare numerically, not as text", () => {
  // "1.10.0" > "1.9.0" is false as strings and true as versions; the string answer would
  // hand the new rows to a build that cannot read them.
  assert.deepEqual(appVersion(req("MovieHouse-Android/1.10.0")), [1, 10, 0]);
  assert.equal(atLeast(req("MovieHouse-Android/1.10.0"), 1, 9, 0), true);
  assert.equal(atLeast(req("MovieHouse-Android/1.9.0"), 1, 10, 0), false);
});

test("no country rail is named after the library", () => {
  // The owner's standing rule, and the app has its own guard test for the same thing.
  for (const r of MB_COUNTRY_RAILS) {
    assert.ok(!/moviebox/i.test(r.title), r.title);
    assert.ok(!/moviebox/i.test(r.id), r.id);
  }
});

test("every country rail actually carries a country", () => {
  // A rail with no country is the unfiltered catalogue under a national name, which is
  // the exact failure this whole mechanism exists to prevent.
  for (const r of MB_COUNTRY_RAILS) {
    assert.ok(r.country && r.country.trim().length > 0, r.id);
    assert.ok(r.subjectType === 1 || r.subjectType === 2, r.id);
    assert.ok(r.extra === true, `${r.id} must be its own category, not mapped into one of ours`);
  }
});

test("country rail ids are unique", () => {
  const ids = MB_COUNTRY_RAILS.map((r) => r.id);
  assert.equal(new Set(ids).size, ids.length);
});

test("only countries measured to return rows are listed", () => {
  // Vietnam, Taiwan and "Hongkong, China" answer zero rows on their server (2026-09-14),
  // exactly like an invented genre, and must never be added without measuring first.
  const dead = ["Vietnam", "Taiwan", "Hongkong, China"];
  for (const r of MB_COUNTRY_RAILS) assert.ok(!dead.includes(r.country), r.country);
});
