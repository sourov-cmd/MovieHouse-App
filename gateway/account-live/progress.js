/**
 * MovieHouse — Watch History ও \"কোথায় থেমেছিলেন\", অ্যাকাউন্ট অনুযায়ী।
 * =============================================================================
 * মালিকের চাওয়া, ২০২৬-০৯-১৫: *"এখানে কি একাউন্ট অনুযায়ী Watch History ইত্যাদিগুলো কাজ
 * করে মানে কি কি আছে যেগুলো কাজ করে না আমি চাই সেগুলোও বড় বড় প্লাটফর্মের মতো কাজ করুক"*।
 *
 * ২০২৬-০৯-১৫-এ মেপে দেখা গিয়েছিল: `watch_progress` টেবিল ছিল, কিন্তু কোনো রুট তাতে
 * লিখত না — ০ সারি। ইতিহাস ছিল শুধু ফোনের ভেতরে, তাই ফোন বদলালে বা অ্যাপের ডেটা মুছলে
 * সব হারাত। এই ফাইলটাই সেই ফাঁক।
 *
 * নিয়ম, ইচ্ছে করেই কড়া:
 *
 *  • সাইন-ইন ছাড়া কিছুই নয় (401)। সাইন-ইন না করা দর্শকের ইতিহাস ফোনেই থাকে, আগের মতোই —
 *    কেউ কিছু হারাচ্ছে না।
 *  • একটাই সারি প্রতি (user, type, id, season, episode); নতুন `updated` পুরনোটাকে
 *    হারায়, তাই দুই ফোন একসাথে চললেও শেষ যেটা দেখা হয়েছে সেটাই থাকে।
 *  • যা দেখানো দরকার তার বেশি কিছু জমা হয় না: নাম, পোস্টার, অবস্থান, দৈর্ঘ্য, সময় ও
 *    অরিজিন লাইব্রেরির subject id (ছাড়া অন্য ফোনে ওই টাইটেল চালানোই যায় না)।
 *  • ইতিহাস মালিকের নিজের জিনিস: `POST /v1/progress/clear` সব মুছে দেয়, সঙ্গে সঙ্গে।
 *
 * চালু-বন্ধ: `env.USE_PROGRESS === "0"` দিলে সব রুট 404 হয়ে যায়, নইলে চালু। ইচ্ছে করেই
 * উল্টো দিকে (downloads.js-এর "1 না হলে বন্ধ" নয়) — কারণ নতুন একটা binding যোগ করতে গেলে
 * লাইভ worker-এর bindings তালিকা আবার লিখতে হতো, আর ওখানে AUTH_SALT আছে: একবার হারালে
 * ১৬০+ জনের সেশন মরে যায়। কোড দিয়েই বন্ধ করার পথ খোলা রইল, কিন্তু কোনো binding ছোঁয়া হলো না।
 */

const PG_MAX_ROWS = 300;        // এক অ্যাকাউন্টে যতগুলো সারি রাখা হয় (Netflix-ও শেষহীন নয়)
const PG_MAX_BATCH = 100;       // এক কলে যতগুলো সারি নেওয়া হয়
const PG_TITLE_MAX = 200;
const PG_URL_MAX = 400;

const pgJson = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
    },
  });

const pgNow = () => Date.now();

async function pgSha256(t) {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

/** auth.js ও downloads.js-এর মতোই সেশন যাচাই — একই টেবিল, একই salt। */
async function pgSession(env, request) {
  const m = (request.headers.get("authorization") || "").match(/^Bearer\s+([a-f0-9]{64})$/i);
  if (!m) return null;
  const th = await pgSha256(m[1] + (env.AUTH_SALT || ""));
  return env.STORE.prepare(
    "SELECT * FROM sessions WHERE token_hash = ? AND revoked = 0 AND expires > ?"
  )
    .bind(th, pgNow())
    .first();
}

const pgInt = (x) => {
  const n = Number(x);
  return Number.isFinite(n) ? Math.trunc(n) : 0;
};

const pgText = (x, max) => {
  if (typeof x !== "string") return null;
  const s = x.trim();
  return s ? s.slice(0, max) : null;
};

/**
 * অ্যাপ যা পাঠায় তার একটা সারি — গ্রহণযোগ্য কি না, আর গ্রহণযোগ্য রূপ কী।
 *
 * `id` ঋণাত্মক হতে পারে এবং সেটাই স্বাভাবিক: অরিজিন লাইব্রেরির টাইটেলের স্থানীয় আইডি
 * subject id থেকে বানানো হয় (MovieBoxCards.idFor), তাই প্রতি ফোনে একই সংখ্যা।
 */
export function pgRowOf(x, now = pgNow()) {
  if (!x || typeof x !== "object") return null;
  const type = x.type === "tv" ? "tv" : x.type === "movie" ? "movie" : null;
  if (!type) return null;
  const id = pgInt(x.id ?? x.tmdbId);
  const mbId = pgText(x.mbId, 40);
  // আইডিও নেই, subject id-ও নেই — এমন সারি দিয়ে কিছুই করা যায় না।
  if (!id && !mbId) return null;
  const season = type === "tv" ? Math.max(0, pgInt(x.season)) : 0;
  const episode = type === "tv" ? Math.max(0, pgInt(x.episode)) : 0;
  const position = Math.max(0, pgInt(x.positionMs));
  const duration = Math.max(0, pgInt(x.durationMs));
  // ভবিষ্যতের সময় মানা হয় না (ফোনের ঘড়ি ভুল থাকলে সারিটা অমর হয়ে যেত)।
  const updated = Math.min(Math.max(0, pgInt(x.updated)) || now, now);
  return {
    type,
    tmdb_id: id,
    season,
    episode,
    position_ms: duration > 0 ? Math.min(position, duration) : position,
    duration_ms: duration,
    updated,
    mb_id: mbId,
    title: pgText(x.title, PG_TITLE_MAX),
    poster: pgText(x.poster, PG_URL_MAX),
  };
}

/** অ্যাকাউন্টের ইতিহাস, নতুনটা আগে। */
async function pgList(request, env) {
  const s = await pgSession(env, request);
  if (!s) return pgJson({ ok: false, error: "unauthorized" }, 401);
  const r = await env.STORE.prepare(
    `SELECT type, tmdb_id, season, episode, position_ms, duration_ms, updated, mb_id, title, poster
       FROM watch_progress WHERE user_id = ?
      ORDER BY updated DESC LIMIT ?`
  )
    .bind(s.user_id, PG_MAX_ROWS)
    .all();
  const rows = (r.results || []).map((x) => ({
    type: x.type,
    id: x.tmdb_id,
    season: x.season || null,
    episode: x.episode || null,
    positionMs: x.position_ms || 0,
    durationMs: x.duration_ms || 0,
    updated: x.updated,
    mbId: x.mb_id || null,
    title: x.title || "",
    poster: x.poster || null,
  }));
  return pgJson({ ok: true, count: rows.length, items: rows });
}

/**
 * ফোন থেকে আসা সারিগুলো জমা — একই কলে একাধিক, কারণ অ্যাপ প্লেব্যাক শেষে বা ফিরে এসে
 * জমা করে, প্রতি সেকেন্ডে নয়।
 *
 * ২০২৬-১০-০৬-এর ঘটনা (সাইন-ইন বন্ধ, দুই দিন): অ্যাপ প্রতিবার চালু হলে / History খুললে /
 * প্লেয়ার বন্ধ হলে পুরো ইতিহাস (১০০ সারি পর্যন্ত) পাঠাত, আর এখানে প্রতিটা সারি আলাদা
 * upsert হয়ে `>=` শর্তে **অপরিবর্তিত সারিও আবার লেখা হতো** (প্রতি upsert-এ ৩ সারি লেখা:
 * টেবিল + ২টা ইনডেক্স)। ফল: দিনে ১,০৫,০০০–১,২০,০০০ সারি লেখা — D1 ফ্রি টিয়ারের ১,০০,০০০
 * ছাড়িয়ে যেত, আর তারপর **সব লেখা** (সেশন তৈরি, pw_guard) ব্যর্থ হয়ে সাইন-ইনও মরত।
 *
 * এখন:
 *  • আগে এক পাঠে ঐ ইউজারের সারিগুলোর `updated` পড়া হয়; **কেবল সত্যিই নতুন** সারিই
 *    লেখা হয় (নতুন কী, বা কড়াকড়ি `updated >` পুরনো)। একই ইতিহাস আবার পাঠালে ০ লেখা।
 *  • যা লিখতে হবে তা একটাই `batch`-এ যায় (একটা রাউন্ড-ট্রিপ, একটা ট্রানজ্যাকশন)।
 *  • ছাঁটাই (PG_MAX_ROWS) শুধু তখনই, যখন নতুন সারি ঢুকে সীমা ছাড়াতে পারে।
 *  • SQL-এর শর্তটাও `>` — দুই ফোন একসাথে পাঠালেও পুরনোটা নতুনকে হারাতে পারে না।
 *
 * উত্তরে `saved` = গ্রহণযোগ্য সারি, `written` = সত্যিই লেখা হলো যতগুলো, `rows_written` =
 * D1-এর হিসাবে লেখা সারি (ইনডেক্স সহ) — মাপার জন্য।
 */
const pgKey = (r) => `${r.type}|${r.tmdb_id}|${r.season}|${r.episode}`;

async function pgPush(request, env) {
  const s = await pgSession(env, request);
  if (!s) return pgJson({ ok: false, error: "unauthorized" }, 401);
  const body = await request.json().catch(() => null);
  const list = Array.isArray(body?.items) ? body.items.slice(0, PG_MAX_BATCH) : null;
  if (!list) return pgJson({ ok: false, error: "bad_input" }, 400);
  const now = pgNow();

  // একই কলে একই টাইটেল দুবার এলে সবচেয়ে নতুনটাই থাকে।
  const rows = new Map();
  for (const raw of list) {
    const row = pgRowOf(raw, now);
    if (!row) continue;
    const k = pgKey(row);
    const prev = rows.get(k);
    if (!prev || row.updated > prev.updated) rows.set(k, row);
  }
  const saved = rows.size;
  if (!saved) return pgJson({ ok: true, saved: 0, written: 0, rows_written: 0 });

  // এক পাঠে জানা: কোন সারি আগে থেকেই আছে, আর কতটা নতুন।
  const have = new Map();
  const ex = await env.STORE.prepare(
    "SELECT type, tmdb_id, season, episode, updated, position_ms FROM watch_progress WHERE user_id = ?"
  )
    .bind(s.user_id)
    .all();
  for (const x of ex.results || [])
    have.set(pgKey(x), { updated: Number(x.updated) || 0, position: Number(x.position_ms) || 0 });

  /**
   * কোন সারি লেখা দরকার: নতুন কী; `updated` কড়াকড়ি বড়; বা একই `updated`-এ অবস্থান
   * বদলেছে (অ্যাপ প্লেব্যাকের মাঝে শুধু অবস্থান বদলায়, `updated` নয় — সেটা না ধরলে
   * "কোথায় থেমেছিলেন" অন্য ফোনে পৌঁছাত না)। বাকি সব — একটা বাইটও লেখা নয়।
   */
  const pgChanged = (row, old) =>
    row.updated > old.updated ||
    (row.updated === old.updated && row.position_ms !== old.position);

  const todo = [];
  let inserts = 0;
  for (const [k, row] of rows) {
    const old = have.get(k);
    if (old === undefined) inserts++;
    else if (!pgChanged(row, old)) continue;
    todo.push(row);
  }
  if (!todo.length) return pgJson({ ok: true, saved, written: 0, rows_written: 0 });

  const upsert = env.STORE.prepare(
    `INSERT INTO watch_progress
       (user_id, type, tmdb_id, season, episode, position_ms, duration_ms, updated, mb_id, title, poster)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
     ON CONFLICT(user_id, type, tmdb_id, season, episode) DO UPDATE SET
       position_ms = excluded.position_ms,
       duration_ms = excluded.duration_ms,
       updated     = excluded.updated,
       mb_id       = COALESCE(excluded.mb_id, watch_progress.mb_id),
       title       = COALESCE(excluded.title, watch_progress.title),
       poster      = COALESCE(excluded.poster, watch_progress.poster)
     WHERE excluded.updated > watch_progress.updated
        OR (excluded.updated = watch_progress.updated
            AND excluded.position_ms != watch_progress.position_ms)`
  );
  const stmts = todo.map((row) =>
    upsert.bind(
      s.user_id, row.type, row.tmdb_id, row.season, row.episode,
      row.position_ms, row.duration_ms, row.updated, row.mb_id, row.title, row.poster
    )
  );
  // সীমার বাইরের পুরনো সারি ছেঁটে ফেলা — শুধু যখন নতুন সারি ঢুকে সীমা ছাড়াতে পারে।
  if (have.size + inserts > PG_MAX_ROWS)
    stmts.push(
      env.STORE.prepare(
        `DELETE FROM watch_progress
          WHERE user_id = ? AND rowid NOT IN (
            SELECT rowid FROM watch_progress WHERE user_id = ? ORDER BY updated DESC LIMIT ?
          )`
      ).bind(s.user_id, s.user_id, PG_MAX_ROWS)
    );
  const res = await env.STORE.batch(stmts);
  let rowsWritten = 0;
  for (const r of res) rowsWritten += Number(r?.meta?.rows_written) || 0;
  return pgJson({ ok: true, saved, written: todo.length, rows_written: rowsWritten });
}

/** ইতিহাস মুছে ফেলা — সব, বা শুধু কয়েকটা সারি। */
async function pgClear(request, env) {
  const s = await pgSession(env, request);
  if (!s) return pgJson({ ok: false, error: "unauthorized" }, 401);
  const body = await request.json().catch(() => null);
  const items = Array.isArray(body?.items) ? body.items.slice(0, PG_MAX_BATCH) : null;
  if (!items) {
    await env.STORE.prepare("DELETE FROM watch_progress WHERE user_id = ?").bind(s.user_id).run();
    return pgJson({ ok: true, cleared: "all" });
  }
  let n = 0;
  for (const raw of items) {
    const row = pgRowOf(raw);
    if (!row) continue;
    await env.STORE.prepare(
      `DELETE FROM watch_progress
        WHERE user_id = ? AND type = ? AND tmdb_id = ? AND season = ? AND episode = ?`
    )
      .bind(s.user_id, row.type, row.tmdb_id, row.season, row.episode)
      .run();
    n++;
  }
  return pgJson({ ok: true, cleared: n });
}

/** রুটিং। USE_PROGRESS বন্ধ থাকলে null — worker তখন 404 দেয়। */
export function progressRoute(request, env, ctx, p) {
  if (env.USE_PROGRESS === "0") return null;
  if (!p.startsWith("/v1/progress")) return null;
  if (request.method === "OPTIONS")
    return new Response(null, {
      headers: {
        "access-control-allow-origin": "*",
        "access-control-allow-headers": "authorization, content-type, x-app-version, x-device-id",
        "access-control-allow-methods": "GET, POST, OPTIONS",
      },
    });
  const POST = request.method === "POST";
  if (p === "/v1/progress" && request.method === "GET") return pgList(request, env);
  if (p === "/v1/progress" && POST) return pgPush(request, env);
  if (p === "/v1/progress/clear" && POST) return pgClear(request, env);
  return pgJson({ ok: false, error: "not_found" }, 404);
}