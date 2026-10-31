/**
 * MovieHouse — /v1/downloads/* (Phase 5: offline download)
 * =============================================================================
 * ফাইল থাকে ইউজারের ফোনেই — সার্ভার কোনো ভিডিও রাখে না, কোনো ভিডিও প্রক্সিও করে না।
 * এই মডিউল শুধু: (১) সেশন যাচাই, (২) কোটা/abuse চেক, (৩) ডাউনলোডযোগ্য সোর্স বাছাই,
 * (৪) হিসাব রাখা (কোন ইউজার কী নামিয়েছে, কত জায়গা)।
 * ফাইলের বাইট ফোন সরাসরি CDN থেকে টানে → আমাদের কোনো bandwidth খরচ নেই।
 *
 * OFF-by-default: env.USE_DOWNLOADS === "1" না হলে সব রুট 404।
 *
 *   POST /v1/downloads/authorize  { type, id, season?, episode?, quality? }
 *   GET  /v1/downloads            → এই অ্যাকাউন্টের সব ডাউনলোড
 *   POST /v1/downloads/complete   { downloadId, sizeBytes? }
 *   POST /v1/downloads/delete     { downloadId }
 *   POST /v1/downloads/refresh    { downloadId }   ← লিংক এক্সপায়ার হলে নতুন লিংক
 *   POST /v1/downloads/register   { items:[…] }    ← ফোনে যা আছে তার তালিকা (যেকোনো ধরনের ফাইল)
 *   POST /v1/downloads/renew      { ids?:[…] }     ← অ্যাপ খোলা হলো, ৩০ দিন আবার শুরু
 *   POST /v1/downloads/forget     { type,id,… }    ← এই ফোন থেকে মুছে ফেলা হয়েছে
 *
 * register/renew/forget কেন আলাদা: authorize শুধু single-file (mp4/mkv) সোর্স
 * বাছে, কারণ ওটা লিংকও দেয়। কিন্তু আমাদের বেশিরভাগ সোর্স dash/hls, আর ফোন
 * Media3 দিয়ে সেগুলোই নামায় — তাই "কে কী নামিয়েছে" হিসাবটা লিংক বাছাই থেকে
 * আলাদা রাখা হয়েছে। এতে অ্যাকাউন্টের ডাউনলোড তালিকা সব ফোনে এক থাকে, অথচ
 * ভিডিওর একটা বাইটও আমাদের সার্ভার দিয়ে যায় না।
 *
 * সব রুটে Authorization: Bearer <session token> লাগে।
 */

const DL_DAILY_STARTS = 200;         // দিনে সর্বোচ্চ ২০০টা ডাউনলোড শুরু (শুধু abuse গার্ড, বাস্তবে সীমাহীন)
const DL_LINK_TTL_MS  = 6 * 60 * 60 * 1000;
/* অ্যাপের ShelfRules.KEEP_DAYS-এর সাথে হুবহু মিল — ফোন আর সার্ভার একই নিয়ম মানে */
const DL_KEEP_MS      = 30 * 24 * 60 * 60 * 1000;

/* ডাউনলোডের জন্য শুধু single-file সোর্স — dash/hls সেগমেন্টেড, অফলাইনে ভঙ্গুর */
const DL_OK_TYPES = new Set(["mp4", "mkv", "file", "direct"]);
const DL_QUALITY_RANK = { "2160p": 5, "4k": 5, "1440p": 4, "1080p": 3, "720p": 2, "480p": 1, auto: 0 };

const dlJson = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
    },
  });

const dlNow = () => Date.now();
const dlUuid = () => crypto.randomUUID();

async function dlBody(request) {
  try {
    return await request.json();
  } catch {
    return {};
  }
}

async function dlSha256(t) {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

/** auth.js-এর মতোই সেশন যাচাই (একই sessions টেবিল, একই salt) */
async function dlSession(env, request) {
  const m = (request.headers.get("authorization") || "").match(/^Bearer\s+([a-f0-9]{64})$/i);
  if (!m) return null;
  const th = await dlSha256(m[1] + (env.AUTH_SALT || ""));
  return env.STORE.prepare(
    "SELECT * FROM sessions WHERE token_hash = ? AND revoked = 0 AND expires > ?"
  )
    .bind(th, dlNow())
    .first();
}

async function dlEntitlement(env, userId) {
  return (
    (await env.STORE.prepare("SELECT * FROM v_entitlement WHERE user_id = ?").bind(userId).first()) || {
      plan: "free",
      max_downloads: 20,
      download_quality: "max",
    }
  );
}

/** কোন কোয়ালিটি পর্যন্ত অনুমতি (launch-এ সবাই max, তাই সাধারণত ফিল্টার লাগে না) */
function dlAllowed(entQuality, srcQuality) {
  if (!entQuality || entQuality === "max") return true;
  return (DL_QUALITY_RANK[String(srcQuality).toLowerCase()] || 0) <= (DL_QUALITY_RANK[entQuality] || 5);
}

/** গেটওয়ের /v1/play থেকে ডাউনলোডযোগ্য (single-file) সোর্স বাছাই */
async function dlPickSource(env, type, id, season, episode, wantQuality, entQuality, auth) {
  const base = (env.API_BASE || "https://api.sourovstore.dev").replace(/\/$/, "");
  let url = `${base}/v1/play/${encodeURIComponent(type)}/${encodeURIComponent(id)}?full=1`;
  if (season) url += `&season=${encodeURIComponent(season)}`;
  if (episode) url += `&episode=${encodeURIComponent(episode)}`;

  // The gateway only answers a MovieHouse app UA or an ops key (worker.js, isOurs), so
  // "MovieHouse-Downloads/1" was answered 403 and every call here failed with play_403.
  // api_auth="on" হলে /v1/play অ্যাকাউন্ট চায় — যে ইউজার চাইছে তার নিজের টোকেনটাই পাঠানো হয়।
  const h = { "user-agent": "MovieHouse-Android/1.1.5 (downloads)" };
  if (auth && /^Bearer\s+[a-f0-9]{64}$/i.test(auth)) h.authorization = auth;
  const r = await fetch(url, { headers: h });
  if (!r.ok) return { error: `play_${r.status}` };
  const data = await r.json();

  const cands = (data.sources || [])
    .filter((s) => s && s.url && DL_OK_TYPES.has(String(s.type || "").toLowerCase()))
    .filter((s) => dlAllowed(entQuality, s.quality))
    .sort((a, b) => {
      const q = (DL_QUALITY_RANK[String(b.quality).toLowerCase()] || 0) -
                (DL_QUALITY_RANK[String(a.quality).toLowerCase()] || 0);
      if (q) return q;
      return (a.status === 206 || a.status === 200 ? -1 : 0) - (b.status === 206 || b.status === 200 ? -1 : 0);
    });

  let pick = cands[0];
  if (wantQuality && wantQuality !== "max") {
    const exact = cands.find((s) => String(s.quality).toLowerCase() === String(wantQuality).toLowerCase());
    if (exact) pick = exact;
  }
  if (!pick) return { error: "no_downloadable_source", title: data.title, tried: (data.sources || []).length };

  return {
    source: pick,
    title: data.title,
    year: data.year,
    alternatives: cands.slice(1, 4).map((s) => ({ id: s.id, quality: s.quality, type: s.type })),
  };
}

/* ------------------------------------------------------------------ routes */
async function dlAuthorize(request, env) {
  const s = await dlSession(env, request);
  if (!s) return dlJson({ ok: false, error: "unauthorized" }, 401);

  const b = await dlBody(request);
  const type = String(b.type || "movie");
  const id = String(b.id || "").replace(/[^\w-]/g, "");
  if (!id || !["movie", "tv"].includes(type)) return dlJson({ ok: false, error: "bad_input" }, 400);
  const season = b.season ? Number(b.season) : null;
  const episode = b.episode ? Number(b.episode) : null;

  const now = dlNow();
  const ent = await dlEntitlement(env, s.user_id);

  /* কোটা: একসাথে কতগুলো রাখা যাবে */
  const active = await env.STORE.prepare(
    "SELECT COUNT(*) AS n FROM downloads WHERE user_id = ? AND status = 'active'"
  )
    .bind(s.user_id)
    .first();
  const maxDl = Number(ent.max_downloads || 0);
  if (maxDl > 0 && active && active.n >= maxDl)
    return dlJson({ ok: false, error: "download_limit", max: maxDl, active: active.n }, 409);

  /* abuse গার্ড: দিনে কতবার শুরু করা যাবে */
  const today = await env.STORE.prepare(
    "SELECT COUNT(*) AS n FROM downloads WHERE user_id = ? AND created > ?"
  )
    .bind(s.user_id, now - 24 * 60 * 60 * 1000)
    .first();
  if (today && today.n >= DL_DAILY_STARTS)
    return dlJson({ ok: false, error: "daily_limit", max: DL_DAILY_STARTS }, 429);

  /* একই জিনিস আগেই নামানো থাকলে নতুন সারি নয় */
  const dup = await env.STORE.prepare(
    `SELECT * FROM downloads WHERE user_id = ? AND type = ? AND tmdb_id = ?
       AND COALESCE(season,0) = ? AND COALESCE(episode,0) = ? AND status = 'active' LIMIT 1`
  )
    .bind(s.user_id, type, Number(id) || 0, season || 0, episode || 0)
    .first();

  const picked = await dlPickSource(env, type, id, season, episode, b.quality, ent.download_quality, request.headers.get("authorization"));
  if (picked.error)
    return dlJson(
      { ok: false, error: picked.error, hint: "This title has no downloadable (single-file) source right now." },
      picked.error === "no_downloadable_source" ? 409 : 502
    );

  const src = picked.source;
  const downloadId = dup ? dup.id : dlUuid();

  if (dup) {
    await env.STORE.prepare("UPDATE downloads SET quality = ?, created = created WHERE id = ?")
      .bind(src.quality || null, downloadId)
      .run();
  } else {
    await env.STORE.prepare(
      `INSERT INTO downloads (id,user_id,device_id,type,tmdb_id,season,episode,quality,status,created,expires)
       VALUES (?,?,?,?,?,?,?,?, 'active', ?, NULL)`
    )
      .bind(downloadId, s.user_id, s.device_id, type, Number(id) || 0, season, episode, src.quality || null, now)
      .run();
  }

  return dlJson({
    ok: true,
    downloadId,
    title: picked.title,
    year: picked.year,
    quality: src.quality,
    container: src.type,
    provider: src.provider || src.id,
    url: src.url,
    headers: src.headers || {},          // ফোন ঠিক এই হেডারগুলো দিয়ে GET করবে
    mirrors: src.mirrors || [],          // সরাসরি ব্লক হলে fallback
    resumable: true,                     // HTTP Range — pause/resume চলবে
    linkExpiresAt: now + DL_LINK_TTL_MS,
    alternatives: picked.alternatives,
    reused: !!dup,
  });
}

/**
 * GET /v1/downloads — এই অ্যাকাউন্টের ডাউনলোড তালিকা, সব ফোনের।
 * =============================================================================
 * প্রতিটা সারিতে বলা থাকে সেটা কোন ফোনের (`mine` = এই ফোনেরই কি না) আর কবে
 * মেয়াদ শেষ। মেয়াদ পেরোনো সারি তালিকায় আসে না এবং একই সাথে 'expired' লেখা
 * হয়ে যায় — আলাদা কোনো cron লাগে না।
 *
 * ভিডিওর ফাইল কখনো এক ফোন থেকে আরেক ফোনে যায় না (সেটা সম্ভবও নয়, আইনতও নয়)।
 * অন্য ফোনের সারিটা তালিকায় থাকে যাতে অ্যাপ বলতে পারে "এটা আপনার আরেক ফোনে
 * আছে — এখানেও নামিয়ে নিন", ঠিক বড় প্লাটফর্মগুলোর মতো।
 */
async function dlList(request, env) {
  const s = await dlSession(env, request);
  if (!s) return dlJson({ ok: false, error: "unauthorized" }, 401);
  const now = dlNow();

  await env.STORE.prepare(
    "UPDATE downloads SET status = 'expired' WHERE user_id = ? AND status = 'active' AND expires IS NOT NULL AND expires <= ?"
  ).bind(s.user_id, now).run();

  const r = await env.STORE.prepare(
    `SELECT d.id, d.type, d.tmdb_id, d.season, d.episode, d.quality, d.container, d.title,
            d.poster, d.size_bytes, d.status, d.created, d.completed, d.expires,
            d.device_id, v.name AS device_name, d.mb_ref
       FROM downloads d LEFT JOIN devices v ON v.id = d.device_id
      WHERE d.user_id = ? AND d.status = 'active'
      ORDER BY COALESCE(d.completed, d.created) DESC`
  )
    .bind(s.user_id)
    .all();

  const rows = (r.results || []).map((x) => ({
    ...x,
    device_name: x.device_name || null,
    mine: String(x.device_id || "") === String(s.device_id || ""),
    daysLeft: x.expires ? Math.max(0, Math.ceil((x.expires - now) / 86400000)) : null,
  }));

  const ent = await dlEntitlement(env, s.user_id);
  return dlJson({
    ok: true,
    deviceId: s.device_id || null,
    keepDays: Math.round(DL_KEEP_MS / 86400000),
    downloads: rows,
    here: rows.filter((x) => x.mine).length,
    elsewhere: rows.filter((x) => !x.mine).length,
    used: rows.length,
    max: Number(ent.max_downloads || 0),
    totalBytes: rows.reduce((a, x) => a + (x.size_bytes || 0), 0),
  });
}

async function dlComplete(request, env) {
  const s = await dlSession(env, request);
  if (!s) return dlJson({ ok: false, error: "unauthorized" }, 401);
  const b = await dlBody(request);
  if (!b.downloadId) return dlJson({ ok: false, error: "bad_input" }, 400);
  await env.STORE.prepare("UPDATE downloads SET size_bytes = ? WHERE id = ? AND user_id = ?")
    .bind(Number(b.sizeBytes) || null, String(b.downloadId), s.user_id)
    .run();
  return dlJson({ ok: true });
}

async function dlDelete(request, env) {
  const s = await dlSession(env, request);
  if (!s) return dlJson({ ok: false, error: "unauthorized" }, 401);
  const b = await dlBody(request);
  if (!b.downloadId) return dlJson({ ok: false, error: "bad_input" }, 400);
  await env.STORE.prepare("UPDATE downloads SET status = 'deleted' WHERE id = ? AND user_id = ?")
    .bind(String(b.downloadId), s.user_id)
    .run();
  return dlJson({ ok: true });
}

/** লিংক এক্সপায়ার/ভাঙা হলে — কোটা খরচ না করেই নতুন লিংক */
async function dlRefresh(request, env) {
  const s = await dlSession(env, request);
  if (!s) return dlJson({ ok: false, error: "unauthorized" }, 401);
  const b = await dlBody(request);
  const row = await env.STORE.prepare(
    "SELECT * FROM downloads WHERE id = ? AND user_id = ? AND status = 'active'"
  )
    .bind(String(b.downloadId || ""), s.user_id)
    .first();
  if (!row) return dlJson({ ok: false, error: "not_found" }, 404);

  const ent = await dlEntitlement(env, s.user_id);
  const picked = await dlPickSource(
    env, row.type, String(row.tmdb_id), row.season, row.episode, row.quality, ent.download_quality,
    request.headers.get("authorization")
  );
  if (picked.error) return dlJson({ ok: false, error: picked.error }, 409);
  return dlJson({
    ok: true,
    downloadId: row.id,
    url: picked.source.url,
    headers: picked.source.headers || {},
    mirrors: picked.source.mirrors || [],
    quality: picked.source.quality,
    container: picked.source.type,
    linkExpiresAt: dlNow() + DL_LINK_TTL_MS,
  });
}


/* ------------------------------------------------------- তালিকা মেলানো (sync) */

/** ফোন যা পাঠায় তার একটা সারি — অচেনা বা এলোমেলো ইনপুট এখানেই ছাঁটা হয় */
function dlCleanItem(x) {
  const type = String(x?.type || "").toLowerCase();
  const tmdb = Number(x?.id ?? x?.tmdbId ?? 0);
  // MovieBox titles carry a NEGATIVE id (the app's catalogue since 1.2.1, 2026-09-15) and Library titles 2000xxxxxx.
  // `tmdb <= 0` dropped every MovieBox download: no row was written from 2026-09-16 on, so the admin Downloads tab,
  // "downloaded today" and the shelf on the account's other phones stayed empty (measured 2026-10-12: 80 rows, all
  // positive, while watch_progress held 2,961 negative ids). Same rule as progress.js: any whole non-zero id.
  if (!["movie", "tv"].includes(type) || !Number.isSafeInteger(tmdb) || tmdb === 0) return null;
  const num = (v) => {
    const n = Number(v);
    return Number.isFinite(n) && n > 0 ? Math.floor(n) : null;
  };
  const str = (v, n) => (v == null ? null : String(v).slice(0, n));
  return {
    type,
    tmdb: Math.floor(tmdb),
    season: type === "tv" ? num(x.season) : null,
    episode: type === "tv" ? num(x.episode) : null,
    quality: str(x.quality, 16),
    container: str(x.container, 16),
    title: str(x.title, 200),
    poster: str(x.poster, 400),
    sizeBytes: num(x.sizeBytes),
    completedAt: num(x.completedAt),
    localId: str(x.localId, 120),
    // "<subjectId>|<detailPath>" for a MovieBox title (negative id) — lets another phone open it (1.2.49)
    mbRef: tmdb < 0 && typeof x.mbRef === "string" && /^[A-Za-z0-9_-]{1,40}\|[A-Za-z0-9_.~%\/-]{0,200}$/.test(x.mbRef) ? x.mbRef : null,
  };
}

/**
 * POST /v1/downloads/register — "এই ফোনে এখন এইগুলো আছে"
 * =============================================================================
 * এটাই cross-device তালিকার মূল কাজ। ফোন তার নিজের ডাউনলোডগুলোর তালিকা পাঠায়,
 * সার্ভার সেগুলো এই অ্যাকাউন্টের নামে লিখে রাখে (কোন ফোনে আছে, সেটাও)। ফলে
 * একই অ্যাকাউন্টে অন্য ফোনে ঢুকলে তালিকাটা দেখা যায়।
 *
 * তিনটি নিয়ম মানা হয়:
 *   ১. একই জিনিস দুইবার লেখা হয় না (user+type+id+season+episode+device)।
 *   ২. কোটা এখানে আটকায় না — পুরনো ডাউনলোড sync করতে গিয়ে কেউ যেন "limit"
 *      দেখে আটকে না যায়। কোটার পাহারা authorize-এ আগের মতোই আছে।
 *   ৩. প্রতিবার register করলেই মেয়াদ ৩০ দিন আবার শুরু (অ্যাপ খোলা মানেই যত্ন)।
 */
async function dlRegister(request, env) {
  const s = await dlSession(env, request);
  if (!s) return dlJson({ ok: false, error: "unauthorized" }, 401);

  const b = await dlBody(request);
  const raw = Array.isArray(b.items) ? b.items : b.item ? [b.item] : [];
  if (!raw.length) return dlJson({ ok: false, error: "bad_input" }, 400);
  if (raw.length > 200) return dlJson({ ok: false, error: "too_many", max: 200 }, 413);

  const now = dlNow();
  const expires = now + DL_KEEP_MS;
  let saved = 0, added = 0;

  for (const x of raw.slice(0, 200)) {
    const it = dlCleanItem(x);
    if (!it) continue;
    const dup = await env.STORE.prepare(
      `SELECT id FROM downloads WHERE user_id = ? AND type = ? AND tmdb_id = ?
         AND COALESCE(season,0) = ? AND COALESCE(episode,0) = ?
         AND COALESCE(device_id,'') = ? AND status != 'deleted' LIMIT 1`
    )
      .bind(s.user_id, it.type, it.tmdb, it.season || 0, it.episode || 0, s.device_id || "")
      .first();

    if (dup) {
      await env.STORE.prepare(
        `UPDATE downloads SET status = 'active', quality = COALESCE(?, quality),
           container = COALESCE(?, container), title = COALESCE(?, title),
           poster = COALESCE(?, poster), size_bytes = COALESCE(?, size_bytes),
           completed = COALESCE(?, completed), mb_ref = COALESCE(?, mb_ref), expires = ? WHERE id = ?`
      )
        .bind(it.quality, it.container, it.title, it.poster, it.sizeBytes, it.completedAt, it.mbRef, expires, dup.id)
        .run();
    } else {
      await env.STORE.prepare(
        `INSERT INTO downloads
           (id,user_id,device_id,type,tmdb_id,season,episode,quality,container,title,poster,
            size_bytes,status,created,completed,expires,mb_ref)
         VALUES (?,?,?,?,?,?,?,?,?,?,?,?, 'active', ?,?,?,?)`
      )
        .bind(
          dlUuid(), s.user_id, s.device_id, it.type, it.tmdb, it.season, it.episode,
          it.quality, it.container, it.title, it.poster, it.sizeBytes,
          it.completedAt || now, it.completedAt, expires, it.mbRef
        )
        .run();
      added++;
    }
    saved++;
  }

  return dlJson({ ok: true, saved, added, keepDays: Math.round(DL_KEEP_MS / 86400000), expiresAt: expires });
}

/**
 * POST /v1/downloads/renew — অ্যাপ খোলা হয়েছে, তাই এই ফোনের ডাউনলোডগুলোর
 * ৩০ দিন আবার শুরু। ids দিলে শুধু সেগুলো, নইলে এই ফোনের সবগুলো।
 */
async function dlRenew(request, env) {
  const s = await dlSession(env, request);
  if (!s) return dlJson({ ok: false, error: "unauthorized" }, 401);
  const b = await dlBody(request);
  const now = dlNow();
  const expires = now + DL_KEEP_MS;
  const ids = Array.isArray(b.ids) ? b.ids.filter((x) => typeof x === "string").slice(0, 200) : [];

  if (ids.length) {
    for (const id of ids) {
      await env.STORE.prepare(
        "UPDATE downloads SET expires = ?, status = 'active' WHERE id = ? AND user_id = ? AND status != 'deleted'"
      ).bind(expires, id, s.user_id).run();
    }
  } else {
    await env.STORE.prepare(
      `UPDATE downloads SET expires = ?, status = 'active'
         WHERE user_id = ? AND COALESCE(device_id,'') = ? AND status != 'deleted'`
    ).bind(expires, s.user_id, s.device_id || "").run();
  }
  return dlJson({ ok: true, expiresAt: expires, keepDays: Math.round(DL_KEEP_MS / 86400000) });
}

/**
 * POST /v1/downloads/forget — ফোন থেকে ডাউনলোড মুছে ফেলা হয়েছে, তাই তালিকা
 * থেকেও যাক। downloadId জানা থাকলে সেটা, নইলে জিনিসটার পরিচয় দিয়েই।
 * allDevices = true হলে এই অ্যাকাউন্টের সব ফোনের সারি (ইউজার নিজের জিনিস)।
 */
async function dlForget(request, env) {
  const s = await dlSession(env, request);
  if (!s) return dlJson({ ok: false, error: "unauthorized" }, 401);
  const b = await dlBody(request);

  if (b.downloadId) {
    await env.STORE.prepare("UPDATE downloads SET status = 'deleted' WHERE id = ? AND user_id = ?")
      .bind(String(b.downloadId), s.user_id).run();
    return dlJson({ ok: true, by: "id" });
  }
  const it = dlCleanItem(b);
  if (!it) return dlJson({ ok: false, error: "bad_input" }, 400);
  const all = b.allDevices === true;
  await env.STORE.prepare(
    `UPDATE downloads SET status = 'deleted'
       WHERE user_id = ? AND type = ? AND tmdb_id = ?
         AND COALESCE(season,0) = ? AND COALESCE(episode,0) = ?
         AND (? = 1 OR COALESCE(device_id,'') = ?)`
  )
    .bind(s.user_id, it.type, it.tmdb, it.season || 0, it.episode || 0, all ? 1 : 0, s.device_id || "")
    .run();
  return dlJson({ ok: true, by: "item", allDevices: all });
}

/* --------------------------------------------------------------- dispatch */
export async function downloadsRoute(request, env, ctx, p) {
  if (env.USE_DOWNLOADS !== "1") return dlJson({ error: "not_found" }, 404);
  if (!env.STORE) return dlJson({ ok: false, error: "store_unavailable" }, 503);

  if (request.method === "OPTIONS")
    return new Response(null, {
      status: 204,
      headers: {
        "access-control-allow-origin": "*",
        "access-control-allow-headers": "authorization,content-type",
        "access-control-allow-methods": "GET,POST,OPTIONS",
      },
    });

  const POST = request.method === "POST";
  if (p === "/v1/downloads" && request.method === "GET") return dlList(request, env);
  if (p === "/v1/downloads/authorize" && POST) return dlAuthorize(request, env);
  if (p === "/v1/downloads/complete" && POST) return dlComplete(request, env);
  if (p === "/v1/downloads/delete" && POST) return dlDelete(request, env);
  if (p === "/v1/downloads/refresh" && POST) return dlRefresh(request, env);
  if (p === "/v1/downloads/register" && POST) return dlRegister(request, env);
  if (p === "/v1/downloads/renew" && POST) return dlRenew(request, env);
  if (p === "/v1/downloads/forget" && POST) return dlForget(request, env);
  return dlJson({ error: "not_found" }, 404);
}

export default { downloadsRoute };