/**
 * MovieHouse — "My List" যা অ্যাকাউন্টের, শুধু ফোনের নয় (মালিক, ২০২৬-০৯-২৯)
 * =============================================================================
 * *"আমাদের এখানে Add to list এটা কি কাজ করে, না করে থাকলে ফিক্সড করে দিয়েন"* — ১.২.৩৫
 * পর্যন্ত "Add to list" কিছুই রাখত না। অ্যাপের দিক `data/MyList.kt`; এটা সার্ভারের দিক।
 *
 *   GET  /v1/list          → { ok, items: [{ key, type, id, mbId, card, updated, removed }] }
 *   POST /v1/list          ← { items: [...] }  (একই আকার; নতুন `updated` জেতে)
 *
 * নিয়ম: প্রতি টাইটেলে একটা সারি (`key` = "mb:<subjectId>" বা "movie:<id>" / "tv:<id>")।
 * সরানো হলে সারি মোছে না, `removed = 1` হয় — নইলে অন্য ফোনের পুরনো কপি সেটা ফিরিয়ে
 * আনত। ৯০ দিনের পুরনো tombstone আর সীমার বাইরের সারি ছেঁটে ফেলা হয়।
 * টেবিল: migrations/0007_my_list.sql (CREATE IF NOT EXISTS — যতবার খুশি চালানো যায়)।
 */

const LS_MAX_ROWS = 600;
const LS_MAX_BATCH = 100;
const LS_CARD_MAX = 6000;
const LS_TOMB_MS = 90 * 24 * 3600 * 1000;

const lsJson = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
    },
  });

const lsNow = () => Date.now();

async function lsSha256(t) {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

/** progress.js-এর মতোই সেশন যাচাই — একই টেবিল, একই salt। */
async function lsSession(env, request) {
  const m = (request.headers.get("authorization") || "").match(/^Bearer\s+([a-f0-9]{64})$/i);
  if (!m) return null;
  const th = await lsSha256(m[1] + (env.AUTH_SALT || ""));
  return env.STORE.prepare(
    "SELECT * FROM sessions WHERE token_hash = ? AND revoked = 0 AND expires > ?"
  )
    .bind(th, lsNow())
    .first();
}

let lsReady = false;
async function lsEnsureTable(env) {
  if (lsReady) return;
  await env.STORE.prepare(
    `CREATE TABLE IF NOT EXISTS my_list (
       user_id TEXT NOT NULL,
       k       TEXT NOT NULL,
       type    TEXT NOT NULL,
       tmdb_id INTEGER NOT NULL DEFAULT 0,
       mb_id   TEXT,
       card    TEXT NOT NULL,
       updated INTEGER NOT NULL,
       removed INTEGER NOT NULL DEFAULT 0,
       PRIMARY KEY (user_id, k)
     )`
  ).run();
  await env.STORE.prepare(
    "CREATE INDEX IF NOT EXISTS ix_my_list_recent ON my_list(user_id, updated)"
  ).run();
  lsReady = true;
}

/** একটা সারি যাচাই করে পরিষ্কার আকারে; খারাপ হলে null। */
export function lsRowOf(x, now = lsNow()) {
  if (!x || typeof x !== "object") return null;
  const type = x.type === "tv" ? "tv" : x.type === "movie" ? "movie" : null;
  if (!type) return null;
  const key = typeof x.key === "string" ? x.key.trim() : "";
  if (!/^(mb:[A-Za-z0-9_-]{1,40}|movie:-?\d{1,12}|tv:-?\d{1,12})$/.test(key)) return null;
  const card = typeof x.card === "string" ? x.card : "";
  if (!card || card.length > LS_CARD_MAX) return null;
  try {
    const c = JSON.parse(card);
    if (!c || typeof c !== "object") return null;
  } catch {
    return null;
  }
  const n = Number(x.id);
  const updated = Math.min(Math.max(0, Math.trunc(Number(x.updated) || 0)) || now, now);
  const mbId = typeof x.mbId === "string" && x.mbId.trim() ? x.mbId.trim().slice(0, 40) : null;
  return {
    k: key,
    type,
    tmdb_id: Number.isFinite(n) ? Math.trunc(n) : 0,
    mb_id: mbId,
    card,
    updated,
    removed: Number(x.removed) === 1 ? 1 : 0,
  };
}

async function lsList(request, env) {
  const s = await lsSession(env, request);
  if (!s) return lsJson({ ok: false, error: "unauthorized" }, 401);
  await lsEnsureTable(env);
  const r = await env.STORE.prepare(
    `SELECT k, type, tmdb_id, mb_id, card, updated, removed
       FROM my_list WHERE user_id = ? ORDER BY updated DESC LIMIT ?`
  )
    .bind(s.user_id, LS_MAX_ROWS)
    .all();
  const items = (r.results || []).map((x) => ({
    key: x.k,
    type: x.type,
    id: x.tmdb_id,
    mbId: x.mb_id || null,
    card: x.card,
    updated: x.updated,
    removed: x.removed ? 1 : 0,
  }));
  return lsJson({ ok: true, count: items.length, items });
}

async function lsPush(request, env) {
  const s = await lsSession(env, request);
  if (!s) return lsJson({ ok: false, error: "unauthorized" }, 401);
  const body = await request.json().catch(() => null);
  const list = Array.isArray(body?.items) ? body.items.slice(0, LS_MAX_BATCH) : null;
  if (!list) return lsJson({ ok: false, error: "bad_input" }, 400);
  await lsEnsureTable(env);
  const now = lsNow();
  let saved = 0;
  for (const raw of list) {
    const row = lsRowOf(raw, now);
    if (!row) continue;
    await env.STORE.prepare(
      `INSERT INTO my_list (user_id, k, type, tmdb_id, mb_id, card, updated, removed)
       VALUES (?, ?, ?, ?, ?, ?, ?, ?)
       ON CONFLICT(user_id, k) DO UPDATE SET
         type = excluded.type, tmdb_id = excluded.tmdb_id,
         mb_id = COALESCE(excluded.mb_id, my_list.mb_id),
         card = excluded.card, updated = excluded.updated, removed = excluded.removed
       WHERE excluded.updated >= my_list.updated`
    )
      .bind(s.user_id, row.k, row.type, row.tmdb_id, row.mb_id, row.card, row.updated, row.removed)
      .run();
    saved++;
  }
  // পুরনো tombstone আর সীমার বাইরের সারি — টেবিল যেন অসীম না হয়।
  await env.STORE.prepare("DELETE FROM my_list WHERE user_id = ? AND removed = 1 AND updated < ?")
    .bind(s.user_id, now - LS_TOMB_MS)
    .run();
  await env.STORE.prepare(
    `DELETE FROM my_list WHERE user_id = ? AND rowid NOT IN (
       SELECT rowid FROM my_list WHERE user_id = ? ORDER BY updated DESC LIMIT ?)`
  )
    .bind(s.user_id, s.user_id, LS_MAX_ROWS)
    .run();
  return lsJson({ ok: true, saved });
}

/** রুটিং। USE_LIST="0" দিলে বন্ধ (worker তখন 404 দেয়)। */
export function listRoute(request, env, ctx, p) {
  if (env.USE_LIST === "0") return null;
  if (p !== "/v1/list") return null;
  if (request.method === "OPTIONS")
    return new Response(null, {
      headers: {
        "access-control-allow-origin": "*",
        "access-control-allow-headers": "authorization, content-type, x-app-version, x-device-id",
        "access-control-allow-methods": "GET, POST, OPTIONS",
      },
    });
  if (request.method === "GET") return lsList(request, env);
  if (request.method === "POST") return lsPush(request, env);
  return lsJson({ ok: false, error: "not_found" }, 404);
}
