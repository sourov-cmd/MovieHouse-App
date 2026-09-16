// The Coming Soon request book: our own endpoint, exercised for real.
// ===========================================================================
// The owner asked for it on 2026-09-16 ("সেখান থেকে ইউজাররা admin কে রিকোয়েস্ট করতে পারবে …
// আর ইউজাররাও বুঝতে পারবে কোনটাতে কত রিকোয়েস্ট পরলো"). Because the number is shown to
// viewers and read by the owner as a decision — which title to go and get next — the ways
// it could quietly lie are what is tested here, and tested by running the real route
// functions out of worker.js against an in-memory stand-in for the database:
//
//  * one phone must count once however many times it taps (otherwise a single enthusiast
//    outvotes a hundred people and the owner chases the wrong title);
//  * two phones must count twice;
//  * two titles must never share a count;
//  * the phone's id must never be stored as sent;
//  * a request with no title or no phone id is refused rather than filed as junk;
//  * the owner's list is aggregates only — no trace of who asked leaves the worker.
//
// Run: node --test gateway/requests.test.mjs
import { test } from "node:test";
import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";
import { dirname, join } from "node:path";

const src = readFileSync(join(dirname(fileURLToPath(import.meta.url)), "worker.js"), "utf8");

const grab = (name, head) => {
  const re = new RegExp("async function " + name + "\\(" + head + "\\) \\{[\\s\\S]*?\\n\\}\\n");
  const hit = src.match(re);
  assert.ok(hit, "worker.js must still define " + name);
  return hit[0];
};

// The routes themselves, with a `json` of our own so the answers can be read back.
const mod = await import(
  "data:text/javascript," +
    encodeURIComponent(
      "const json = (body, status = 200, headers = {}) => ({ body, status, headers });\n" +
        "let REQ_TABLE_READY = false;\n" +
        grab("ensureRequestTable", "env") +
        grab("requestWho", "subjectId, raw") +
        grab("routeTitleRequests", "env, url") +
        grab("routeTitleRequest", "env, request") +
        grab("routeTopRequests", "env, url") +
        "\nexport { ensureRequestTable, requestWho, routeTitleRequests, routeTitleRequest, routeTopRequests };",
    )
);

/**
 * A stand-in for D1 that keeps the one rule that matters here — the primary key on
 * (subject_id, who) — and answers the exact statements the routes send.
 */
function fakeStore() {
  const rows = new Map(); // "subject|who" -> row
  const prepare = (sql) => ({
    // The real D1 allows `.prepare(sql).run()` with no bind at all, which is how the
    // table is created; the stand-in must too, or a broken test would look like a broken
    // route.
    run: async () => (/CREATE TABLE/.test(sql) ? { success: true } : prepare(sql).bind().run()),
    bind: (...a) => ({
      run: async () => {
        if (/CREATE TABLE/.test(sql)) return { success: true };
        if (/INSERT INTO title_requests/.test(sql)) {
          const [subject, who, title, poster, release, created] = a;
          const key = subject + "|" + who;
          const had = rows.get(key);
          if (had) {
            if (title) had.title = title;
            if (poster) had.poster = poster;
            if (release) had.release_date = release;
          } else {
            rows.set(key, {
              subject_id: subject, who, title, poster,
              release_date: release, created_at: created,
            });
          }
          return { success: true };
        }
        throw new Error("unexpected statement: " + sql);
      },
      all: async () => {
        const all = [...rows.values()];
        if (/WHERE subject_id IN/.test(sql)) {
          const want = new Set(a);
          const counts = new Map();
          for (const r of all) {
            if (!want.has(r.subject_id)) continue;
            counts.set(r.subject_id, (counts.get(r.subject_id) || 0) + 1);
          }
          return { results: [...counts].map(([subject_id, n]) => ({ subject_id, n })) };
        }
        if (/FROM title_requests GROUP BY subject_id/.test(sql)) {
          const by = new Map();
          for (const r of all) {
            const g = by.get(r.subject_id) || { subject_id: r.subject_id, n: 0, last: 0 };
            g.n += 1;
            g.title = r.title || g.title;
            g.poster = r.poster || g.poster;
            g.release_date = r.release_date || g.release_date;
            g.last = Math.max(g.last, r.created_at || 0);
            by.set(r.subject_id, g);
          }
          const out = [...by.values()].sort((x, y) => y.n - x.n || y.last - x.last);
          return { results: out.slice(0, a[0]) };
        }
        throw new Error("unexpected statement: " + sql);
      },
      first: async () => {
        if (/SELECT COUNT\(\*\) AS n FROM title_requests WHERE subject_id/.test(sql)) {
          let n = 0;
          for (const r of rows.values()) if (r.subject_id === a[0]) n++;
          return { n };
        }
        throw new Error("unexpected statement: " + sql);
      },
    }),
  });
  return { store: { prepare }, rows };
}

const ask = (env, body) =>
  mod.routeTitleRequest(env, { json: async () => body });

const fresh = () => {
  const { store, rows } = fakeStore();
  return { env: { STORE: store }, rows };
};

test("one phone counts once, however many times it taps", async () => {
  const { env } = fresh();
  const one = await ask(env, { subjectId: "5070632026127097832", who: "phoneA", title: "Daayra" });
  assert.equal(one.body.count, 1);
  assert.equal(one.body.mine, true);
  for (let i = 0; i < 5; i++) await ask(env, { subjectId: "5070632026127097832", who: "phoneA" });
  const again = await ask(env, { subjectId: "5070632026127097832", who: "phoneA" });
  assert.equal(again.body.count, 1, "six taps from one phone are still one person asking");
});

test("two phones count twice, and two titles keep their own counts", async () => {
  const { env } = fresh();
  await ask(env, { subjectId: "A", who: "phoneA", title: "Daayra" });
  await ask(env, { subjectId: "A", who: "phoneB", title: "Daayra" });
  const third = await ask(env, { subjectId: "B", who: "phoneA", title: "Outlander" });
  assert.equal(third.body.count, 1, "a second title starts at one, not at three");
  const read = await mod.routeTitleRequests(env, { searchParams: new URLSearchParams("ids=A,B") });
  assert.deepEqual(read.body.items, { A: 2, B: 1 });
});

test("the phone's id is never stored as it was sent", async () => {
  const { env, rows } = fresh();
  await ask(env, { subjectId: "A", who: "phone-abc-123", title: "Daayra" });
  const stored = [...rows.values()][0];
  assert.notEqual(stored.who, "phone-abc-123");
  assert.match(stored.who, /^[0-9a-f]{32}$/);
  // Salted with the title, so the same phone is a different row on a different title and
  // the two cannot be joined up inside the database.
  const a = await mod.requestWho("A", "phone-abc-123");
  const b = await mod.requestWho("B", "phone-abc-123");
  assert.notEqual(a, b);
});

test("a request with nothing to file is refused", async () => {
  const { env } = fresh();
  assert.equal((await ask(env, { subjectId: "", who: "phoneA" })).status, 400);
  assert.equal((await ask(env, { subjectId: "A", who: "" })).status, 400);
});

test("with no database at all, the app is answered rather than broken", async () => {
  const answer = await ask({}, { subjectId: "A", who: "phoneA" });
  assert.equal(answer.body.count, 0);
  assert.equal(answer.body.mine, false);
  const read = await mod.routeTitleRequests({}, { searchParams: new URLSearchParams("ids=A") });
  assert.deepEqual(read.body.items, {});
});

test("the owner's list is most-wanted first and carries no trace of who asked", async () => {
  const { env } = fresh();
  await ask(env, { subjectId: "A", who: "p1", title: "Daayra", poster: "http://p/1.jpg", releaseDate: "2026-09-18" });
  await ask(env, { subjectId: "B", who: "p1", title: "Outlander" });
  await ask(env, { subjectId: "B", who: "p2", title: "Outlander" });
  await ask(env, { subjectId: "B", who: "p3", title: "Outlander" });
  const top = await mod.routeTopRequests(env, { searchParams: new URLSearchParams("limit=10") });
  assert.equal(top.body.items[0].subjectId, "B");
  assert.equal(top.body.items[0].count, 3);
  assert.equal(top.body.items[1].count, 1);
  assert.equal(top.body.items[1].releaseDate, "2026-09-18");
  for (const row of top.body.items) {
    assert.equal(row.who, undefined, "no who column may leave the worker");
  }
  assert.match(JSON.stringify(top.body), /^\{"items":\[/);
});

test("reading is a GET, asking is a POST, and all three are registered", () => {
  assert.match(src, /if \(p === "\/v1\/requests\/top"\) return routeTopRequests\(env, url\);/);
  assert.match(src, /if \(p === "\/v1\/requests"\) return routeTitleRequests\(env, url\);/);
  assert.match(
    src,
    /if \(p === "\/v1\/request" && request\.method === "POST"\) return routeTitleRequest\(env, request\);/,
  );
  // The top list must be registered before the plain one, or "/v1/requests/top" would
  // never be reached.
  assert.ok(
    src.indexOf('p === "/v1/requests/top"') < src.indexOf('p === "/v1/requests"'),
    "the more specific path must be matched first",
  );
});

test("the count a viewer sees is the book's own, never one the phone added up", () => {
  const fn = grab("routeTitleRequest", "env, request");
  assert.match(fn, /SELECT COUNT\(\*\) AS n FROM title_requests WHERE subject_id = \?1/);
  assert.match(fn, /ON CONFLICT\(subject_id, who\) DO UPDATE SET/);
  // No delta arithmetic anywhere: a row exists or it does not.
  assert.doesNotMatch(fn, /\+ 1|delta/);
});
