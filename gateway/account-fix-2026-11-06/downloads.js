/**
 * MovieHouse \u2014 /v1/downloads/* (Phase 5: offline download)
 * =============================================================================
 * \u09ab\u09be\u0987\u09b2 \u09a5\u09be\u0995\u09c7 \u0987\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u09ab\u09cb\u09a8\u09c7\u0987 \u2014 \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0 \u0995\u09cb\u09a8\u09cb \u09ad\u09bf\u09a1\u09bf\u0993 \u09b0\u09be\u0996\u09c7 \u09a8\u09be, \u0995\u09cb\u09a8\u09cb \u09ad\u09bf\u09a1\u09bf\u0993 \u09aa\u09cd\u09b0\u0995\u09cd\u09b8\u09bf\u0993 \u0995\u09b0\u09c7 \u09a8\u09be\u0964
 * \u098f\u0987 \u09ae\u09a1\u09bf\u0989\u09b2 \u09b6\u09c1\u09a7\u09c1: (\u09e7) \u09b8\u09c7\u09b6\u09a8 \u09af\u09be\u099a\u09be\u0987, (\u09e8) \u0995\u09cb\u099f\u09be/abuse \u099a\u09c7\u0995, (\u09e9) \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1\u09af\u09cb\u0997\u09cd\u09af \u09b8\u09cb\u09b0\u09cd\u09b8 \u09ac\u09be\u099b\u09be\u0987,
 * (\u09ea) \u09b9\u09bf\u09b8\u09be\u09ac \u09b0\u09be\u0996\u09be (\u0995\u09cb\u09a8 \u0987\u0989\u099c\u09be\u09b0 \u0995\u09c0 \u09a8\u09be\u09ae\u09bf\u09af\u09bc\u09c7\u099b\u09c7, \u0995\u09a4 \u099c\u09be\u09af\u09bc\u0997\u09be)\u0964
 * \u09ab\u09be\u0987\u09b2\u09c7\u09b0 \u09ac\u09be\u0987\u099f \u09ab\u09cb\u09a8 \u09b8\u09b0\u09be\u09b8\u09b0\u09bf CDN \u09a5\u09c7\u0995\u09c7 \u099f\u09be\u09a8\u09c7 \u2192 \u0986\u09ae\u09be\u09a6\u09c7\u09b0 \u0995\u09cb\u09a8\u09cb bandwidth \u0996\u09b0\u099a \u09a8\u09c7\u0987\u0964
 *
 * OFF-by-default: env.USE_DOWNLOADS === "1" \u09a8\u09be \u09b9\u09b2\u09c7 \u09b8\u09ac \u09b0\u09c1\u099f 404\u0964
 *
 *   POST /v1/downloads/authorize  { type, id, season?, episode?, quality? }
 *   GET  /v1/downloads            \u2192 \u098f\u0987 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7\u09b0 \u09b8\u09ac \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1
 *   POST /v1/downloads/complete   { downloadId, sizeBytes? }
 *   POST /v1/downloads/delete     { downloadId }
 *   POST /v1/downloads/refresh    { downloadId }   \u2190 \u09b2\u09bf\u0982\u0995 \u098f\u0995\u09cd\u09b8\u09aa\u09be\u09af\u09bc\u09be\u09b0 \u09b9\u09b2\u09c7 \u09a8\u09a4\u09c1\u09a8 \u09b2\u09bf\u0982\u0995
 *   POST /v1/downloads/register   { items:[\u2026] }    \u2190 \u09ab\u09cb\u09a8\u09c7 \u09af\u09be \u0986\u099b\u09c7 \u09a4\u09be\u09b0 \u09a4\u09be\u09b2\u09bf\u0995\u09be (\u09af\u09c7\u0995\u09cb\u09a8\u09cb \u09a7\u09b0\u09a8\u09c7\u09b0 \u09ab\u09be\u0987\u09b2)
 *   POST /v1/downloads/renew      { ids?:[\u2026] }     \u2190 \u0985\u09cd\u09af\u09be\u09aa \u0996\u09cb\u09b2\u09be \u09b9\u09b2\u09cb, \u09e9\u09e6 \u09a6\u09bf\u09a8 \u0986\u09ac\u09be\u09b0 \u09b6\u09c1\u09b0\u09c1
 *   POST /v1/downloads/forget     { type,id,\u2026 }    \u2190 \u098f\u0987 \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7 \u09ae\u09c1\u099b\u09c7 \u09ab\u09c7\u09b2\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09c7
 *
 * register/renew/forget \u0995\u09c7\u09a8 \u0986\u09b2\u09be\u09a6\u09be: authorize \u09b6\u09c1\u09a7\u09c1 single-file (mp4/mkv) \u09b8\u09cb\u09b0\u09cd\u09b8
 * \u09ac\u09be\u099b\u09c7, \u0995\u09be\u09b0\u09a3 \u0993\u099f\u09be \u09b2\u09bf\u0982\u0995\u0993 \u09a6\u09c7\u09af\u09bc\u0964 \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0986\u09ae\u09be\u09a6\u09c7\u09b0 \u09ac\u09c7\u09b6\u09bf\u09b0\u09ad\u09be\u0997 \u09b8\u09cb\u09b0\u09cd\u09b8 dash/hls, \u0986\u09b0 \u09ab\u09cb\u09a8
 * Media3 \u09a6\u09bf\u09af\u09bc\u09c7 \u09b8\u09c7\u0997\u09c1\u09b2\u09cb\u0987 \u09a8\u09be\u09ae\u09be\u09af\u09bc \u2014 \u09a4\u09be\u0987 "\u0995\u09c7 \u0995\u09c0 \u09a8\u09be\u09ae\u09bf\u09af\u09bc\u09c7\u099b\u09c7" \u09b9\u09bf\u09b8\u09be\u09ac\u099f\u09be \u09b2\u09bf\u0982\u0995 \u09ac\u09be\u099b\u09be\u0987 \u09a5\u09c7\u0995\u09c7
 * \u0986\u09b2\u09be\u09a6\u09be \u09b0\u09be\u0996\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09c7\u0964 \u098f\u09a4\u09c7 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7\u09b0 \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1 \u09a4\u09be\u09b2\u09bf\u0995\u09be \u09b8\u09ac \u09ab\u09cb\u09a8\u09c7 \u098f\u0995 \u09a5\u09be\u0995\u09c7, \u0985\u09a5\u099a
 * \u09ad\u09bf\u09a1\u09bf\u0993\u09b0 \u098f\u0995\u099f\u09be \u09ac\u09be\u0987\u099f\u0993 \u0986\u09ae\u09be\u09a6\u09c7\u09b0 \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0 \u09a6\u09bf\u09af\u09bc\u09c7 \u09af\u09be\u09af\u09bc \u09a8\u09be\u0964
 *
 * \u09b8\u09ac \u09b0\u09c1\u099f\u09c7 Authorization: Bearer <session token> \u09b2\u09be\u0997\u09c7\u0964
 */

const DL_DAILY_STARTS = 200;         // \u09a6\u09bf\u09a8\u09c7 \u09b8\u09b0\u09cd\u09ac\u09cb\u099a\u09cd\u099a \u09e8\u09e6\u09e6\u099f\u09be \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1 \u09b6\u09c1\u09b0\u09c1 (\u09b6\u09c1\u09a7\u09c1 abuse \u0997\u09be\u09b0\u09cd\u09a1, \u09ac\u09be\u09b8\u09cd\u09a4\u09ac\u09c7 \u09b8\u09c0\u09ae\u09be\u09b9\u09c0\u09a8)
const DL_LINK_TTL_MS  = 6 * 60 * 60 * 1000;
/* \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 ShelfRules.KEEP_DAYS-\u098f\u09b0 \u09b8\u09be\u09a5\u09c7 \u09b9\u09c1\u09ac\u09b9\u09c1 \u09ae\u09bf\u09b2 \u2014 \u09ab\u09cb\u09a8 \u0986\u09b0 \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0 \u098f\u0995\u0987 \u09a8\u09bf\u09af\u09bc\u09ae \u09ae\u09be\u09a8\u09c7 */
const DL_KEEP_MS      = 30 * 24 * 60 * 60 * 1000;

/* \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1\u09c7\u09b0 \u099c\u09a8\u09cd\u09af \u09b6\u09c1\u09a7\u09c1 single-file \u09b8\u09cb\u09b0\u09cd\u09b8 \u2014 dash/hls \u09b8\u09c7\u0997\u09ae\u09c7\u09a8\u09cd\u099f\u09c7\u09a1, \u0985\u09ab\u09b2\u09be\u0987\u09a8\u09c7 \u09ad\u0999\u09cd\u0997\u09c1\u09b0 */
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

/** auth.js-\u098f\u09b0 \u09ae\u09a4\u09cb\u0987 \u09b8\u09c7\u09b6\u09a8 \u09af\u09be\u099a\u09be\u0987 (\u098f\u0995\u0987 sessions \u099f\u09c7\u09ac\u09bf\u09b2, \u098f\u0995\u0987 salt) */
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

/** \u0995\u09cb\u09a8 \u0995\u09cb\u09af\u09bc\u09be\u09b2\u09bf\u099f\u09bf \u09aa\u09b0\u09cd\u09af\u09a8\u09cd\u09a4 \u0985\u09a8\u09c1\u09ae\u09a4\u09bf (launch-\u098f \u09b8\u09ac\u09be\u0987 max, \u09a4\u09be\u0987 \u09b8\u09be\u09a7\u09be\u09b0\u09a3\u09a4 \u09ab\u09bf\u09b2\u09cd\u099f\u09be\u09b0 \u09b2\u09be\u0997\u09c7 \u09a8\u09be) */
function dlAllowed(entQuality, srcQuality) {
  if (!entQuality || entQuality === "max") return true;
  return (DL_QUALITY_RANK[String(srcQuality).toLowerCase()] || 0) <= (DL_QUALITY_RANK[entQuality] || 5);
}

/** \u0997\u09c7\u099f\u0993\u09af\u09bc\u09c7\u09b0 /v1/play \u09a5\u09c7\u0995\u09c7 \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1\u09af\u09cb\u0997\u09cd\u09af (single-file) \u09b8\u09cb\u09b0\u09cd\u09b8 \u09ac\u09be\u099b\u09be\u0987 */
async function dlPickSource(env, type, id, season, episode, wantQuality, entQuality, auth) {
  const base = (env.API_BASE || "https://api.sourovstore.dev").replace(/\/$/, "");
  let url = `${base}/v1/play/${encodeURIComponent(type)}/${encodeURIComponent(id)}?full=1`;
  if (season) url += `&season=${encodeURIComponent(season)}`;
  if (episode) url += `&episode=${encodeURIComponent(episode)}`;

  // The gateway only answers a MovieHouse app UA or an ops key (worker.js, isOurs), so
  // "MovieHouse-Downloads/1" was answered 403 and every call here failed with play_403.
  // api_auth="on" \u09b9\u09b2\u09c7 /v1/play \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u099a\u09be\u09af\u09bc \u2014 \u09af\u09c7 \u0987\u0989\u099c\u09be\u09b0 \u099a\u09be\u0987\u099b\u09c7 \u09a4\u09be\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u099f\u09cb\u0995\u09c7\u09a8\u099f\u09be\u0987 \u09aa\u09be\u09a0\u09be\u09a8\u09cb \u09b9\u09af\u09bc\u0964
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

  /* \u0995\u09cb\u099f\u09be: \u098f\u0995\u09b8\u09be\u09a5\u09c7 \u0995\u09a4\u0997\u09c1\u09b2\u09cb \u09b0\u09be\u0996\u09be \u09af\u09be\u09ac\u09c7 */
  const active = await env.STORE.prepare(
    "SELECT COUNT(*) AS n FROM downloads WHERE user_id = ? AND status = 'active'"
  )
    .bind(s.user_id)
    .first();
  const maxDl = Number(ent.max_downloads || 0);
  if (maxDl > 0 && active && active.n >= maxDl)
    return dlJson({ ok: false, error: "download_limit", max: maxDl, active: active.n }, 409);

  /* abuse \u0997\u09be\u09b0\u09cd\u09a1: \u09a6\u09bf\u09a8\u09c7 \u0995\u09a4\u09ac\u09be\u09b0 \u09b6\u09c1\u09b0\u09c1 \u0995\u09b0\u09be \u09af\u09be\u09ac\u09c7 */
  const today = await env.STORE.prepare(
    "SELECT COUNT(*) AS n FROM downloads WHERE user_id = ? AND created > ?"
  )
    .bind(s.user_id, now - 24 * 60 * 60 * 1000)
    .first();
  if (today && today.n >= DL_DAILY_STARTS)
    return dlJson({ ok: false, error: "daily_limit", max: DL_DAILY_STARTS }, 429);

  /* \u098f\u0995\u0987 \u099c\u09bf\u09a8\u09bf\u09b8 \u0986\u0997\u09c7\u0987 \u09a8\u09be\u09ae\u09be\u09a8\u09cb \u09a5\u09be\u0995\u09b2\u09c7 \u09a8\u09a4\u09c1\u09a8 \u09b8\u09be\u09b0\u09bf \u09a8\u09af\u09bc */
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
    headers: src.headers || {},          // \u09ab\u09cb\u09a8 \u09a0\u09bf\u0995 \u098f\u0987 \u09b9\u09c7\u09a1\u09be\u09b0\u0997\u09c1\u09b2\u09cb \u09a6\u09bf\u09af\u09bc\u09c7 GET \u0995\u09b0\u09ac\u09c7
    mirrors: src.mirrors || [],          // \u09b8\u09b0\u09be\u09b8\u09b0\u09bf \u09ac\u09cd\u09b2\u0995 \u09b9\u09b2\u09c7 fallback
    resumable: true,                     // HTTP Range \u2014 pause/resume \u099a\u09b2\u09ac\u09c7
    linkExpiresAt: now + DL_LINK_TTL_MS,
    alternatives: picked.alternatives,
    reused: !!dup,
  });
}

/**
 * GET /v1/downloads \u2014 \u098f\u0987 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7\u09b0 \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1 \u09a4\u09be\u09b2\u09bf\u0995\u09be, \u09b8\u09ac \u09ab\u09cb\u09a8\u09c7\u09b0\u0964
 * =============================================================================
 * \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be \u09b8\u09be\u09b0\u09bf\u09a4\u09c7 \u09ac\u09b2\u09be \u09a5\u09be\u0995\u09c7 \u09b8\u09c7\u099f\u09be \u0995\u09cb\u09a8 \u09ab\u09cb\u09a8\u09c7\u09b0 (`mine` = \u098f\u0987 \u09ab\u09cb\u09a8\u09c7\u09b0\u0987 \u0995\u09bf \u09a8\u09be) \u0986\u09b0 \u0995\u09ac\u09c7
 * \u09ae\u09c7\u09af\u09bc\u09be\u09a6 \u09b6\u09c7\u09b7\u0964 \u09ae\u09c7\u09af\u09bc\u09be\u09a6 \u09aa\u09c7\u09b0\u09cb\u09a8\u09cb \u09b8\u09be\u09b0\u09bf \u09a4\u09be\u09b2\u09bf\u0995\u09be\u09af\u09bc \u0986\u09b8\u09c7 \u09a8\u09be \u098f\u09ac\u0982 \u098f\u0995\u0987 \u09b8\u09be\u09a5\u09c7 'expired' \u09b2\u09c7\u0996\u09be
 * \u09b9\u09af\u09bc\u09c7 \u09af\u09be\u09af\u09bc \u2014 \u0986\u09b2\u09be\u09a6\u09be \u0995\u09cb\u09a8\u09cb cron \u09b2\u09be\u0997\u09c7 \u09a8\u09be\u0964
 *
 * \u09ad\u09bf\u09a1\u09bf\u0993\u09b0 \u09ab\u09be\u0987\u09b2 \u0995\u0996\u09a8\u09cb \u098f\u0995 \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7 \u0986\u09b0\u09c7\u0995 \u09ab\u09cb\u09a8\u09c7 \u09af\u09be\u09af\u09bc \u09a8\u09be (\u09b8\u09c7\u099f\u09be \u09b8\u09ae\u09cd\u09ad\u09ac\u0993 \u09a8\u09af\u09bc, \u0986\u0987\u09a8\u09a4\u0993 \u09a8\u09af\u09bc)\u0964
 * \u0985\u09a8\u09cd\u09af \u09ab\u09cb\u09a8\u09c7\u09b0 \u09b8\u09be\u09b0\u09bf\u099f\u09be \u09a4\u09be\u09b2\u09bf\u0995\u09be\u09af\u09bc \u09a5\u09be\u0995\u09c7 \u09af\u09be\u09a4\u09c7 \u0985\u09cd\u09af\u09be\u09aa \u09ac\u09b2\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7 "\u098f\u099f\u09be \u0986\u09aa\u09a8\u09be\u09b0 \u0986\u09b0\u09c7\u0995 \u09ab\u09cb\u09a8\u09c7
 * \u0986\u099b\u09c7 \u2014 \u098f\u0996\u09be\u09a8\u09c7\u0993 \u09a8\u09be\u09ae\u09bf\u09af\u09bc\u09c7 \u09a8\u09bf\u09a8", \u09a0\u09bf\u0995 \u09ac\u09a1\u09bc \u09aa\u09cd\u09b2\u09be\u099f\u09ab\u09b0\u09cd\u09ae\u0997\u09c1\u09b2\u09cb\u09b0 \u09ae\u09a4\u09cb\u0964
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

/** \u09b2\u09bf\u0982\u0995 \u098f\u0995\u09cd\u09b8\u09aa\u09be\u09af\u09bc\u09be\u09b0/\u09ad\u09be\u0999\u09be \u09b9\u09b2\u09c7 \u2014 \u0995\u09cb\u099f\u09be \u0996\u09b0\u099a \u09a8\u09be \u0995\u09b0\u09c7\u0987 \u09a8\u09a4\u09c1\u09a8 \u09b2\u09bf\u0982\u0995 */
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


/* ------------------------------------------------------- \u09a4\u09be\u09b2\u09bf\u0995\u09be \u09ae\u09c7\u09b2\u09be\u09a8\u09cb (sync) */

/** \u09ab\u09cb\u09a8 \u09af\u09be \u09aa\u09be\u09a0\u09be\u09af\u09bc \u09a4\u09be\u09b0 \u098f\u0995\u099f\u09be \u09b8\u09be\u09b0\u09bf \u2014 \u0985\u099a\u09c7\u09a8\u09be \u09ac\u09be \u098f\u09b2\u09cb\u09ae\u09c7\u09b2\u09cb \u0987\u09a8\u09aa\u09c1\u099f \u098f\u0996\u09be\u09a8\u09c7\u0987 \u099b\u09be\u0981\u099f\u09be \u09b9\u09af\u09bc */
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
    // "<subjectId>|<detailPath>" for a MovieBox title (negative id) \u2014 lets another phone open it (1.2.49)
    mbRef: tmdb < 0 && typeof x.mbRef === "string" && /^[A-Za-z0-9_-]{1,40}\|[A-Za-z0-9_.~%\/-]{0,200}$/.test(x.mbRef) ? x.mbRef : null,
  };
}

/**
 * POST /v1/downloads/register \u2014 "\u098f\u0987 \u09ab\u09cb\u09a8\u09c7 \u098f\u0996\u09a8 \u098f\u0987\u0997\u09c1\u09b2\u09cb \u0986\u099b\u09c7"
 * =============================================================================
 * \u098f\u099f\u09be\u0987 cross-device \u09a4\u09be\u09b2\u09bf\u0995\u09be\u09b0 \u09ae\u09c2\u09b2 \u0995\u09be\u099c\u0964 \u09ab\u09cb\u09a8 \u09a4\u09be\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1\u0997\u09c1\u09b2\u09cb\u09b0 \u09a4\u09be\u09b2\u09bf\u0995\u09be \u09aa\u09be\u09a0\u09be\u09af\u09bc,
 * \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0 \u09b8\u09c7\u0997\u09c1\u09b2\u09cb \u098f\u0987 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7\u09b0 \u09a8\u09be\u09ae\u09c7 \u09b2\u09bf\u0996\u09c7 \u09b0\u09be\u0996\u09c7 (\u0995\u09cb\u09a8 \u09ab\u09cb\u09a8\u09c7 \u0986\u099b\u09c7, \u09b8\u09c7\u099f\u09be\u0993)\u0964 \u09ab\u09b2\u09c7
 * \u098f\u0995\u0987 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7 \u0985\u09a8\u09cd\u09af \u09ab\u09cb\u09a8\u09c7 \u09a2\u09c1\u0995\u09b2\u09c7 \u09a4\u09be\u09b2\u09bf\u0995\u09be\u099f\u09be \u09a6\u09c7\u0996\u09be \u09af\u09be\u09af\u09bc\u0964
 *
 * \u09a4\u09bf\u09a8\u099f\u09bf \u09a8\u09bf\u09af\u09bc\u09ae \u09ae\u09be\u09a8\u09be \u09b9\u09af\u09bc:
 *   \u09e7. \u098f\u0995\u0987 \u099c\u09bf\u09a8\u09bf\u09b8 \u09a6\u09c1\u0987\u09ac\u09be\u09b0 \u09b2\u09c7\u0996\u09be \u09b9\u09af\u09bc \u09a8\u09be (user+type+id+season+episode+device)\u0964
 *   \u09e8. \u0995\u09cb\u099f\u09be \u098f\u0996\u09be\u09a8\u09c7 \u0986\u099f\u0995\u09be\u09af\u09bc \u09a8\u09be \u2014 \u09aa\u09c1\u09b0\u09a8\u09cb \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1 sync \u0995\u09b0\u09a4\u09c7 \u0997\u09bf\u09af\u09bc\u09c7 \u0995\u09c7\u0989 \u09af\u09c7\u09a8 "limit"
 *      \u09a6\u09c7\u0996\u09c7 \u0986\u099f\u0995\u09c7 \u09a8\u09be \u09af\u09be\u09af\u09bc\u0964 \u0995\u09cb\u099f\u09be\u09b0 \u09aa\u09be\u09b9\u09be\u09b0\u09be authorize-\u098f \u0986\u0997\u09c7\u09b0 \u09ae\u09a4\u09cb\u0987 \u0986\u099b\u09c7\u0964
 *   \u09e9. \u09aa\u09cd\u09b0\u09a4\u09bf\u09ac\u09be\u09b0 register \u0995\u09b0\u09b2\u09c7\u0987 \u09ae\u09c7\u09af\u09bc\u09be\u09a6 \u09e9\u09e6 \u09a6\u09bf\u09a8 \u0986\u09ac\u09be\u09b0 \u09b6\u09c1\u09b0\u09c1 (\u0985\u09cd\u09af\u09be\u09aa \u0996\u09cb\u09b2\u09be \u09ae\u09be\u09a8\u09c7\u0987 \u09af\u09a4\u09cd\u09a8)\u0964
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
 * POST /v1/downloads/renew \u2014 \u0985\u09cd\u09af\u09be\u09aa \u0996\u09cb\u09b2\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09c7, \u09a4\u09be\u0987 \u098f\u0987 \u09ab\u09cb\u09a8\u09c7\u09b0 \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1\u0997\u09c1\u09b2\u09cb\u09b0
 * \u09e9\u09e6 \u09a6\u09bf\u09a8 \u0986\u09ac\u09be\u09b0 \u09b6\u09c1\u09b0\u09c1\u0964 ids \u09a6\u09bf\u09b2\u09c7 \u09b6\u09c1\u09a7\u09c1 \u09b8\u09c7\u0997\u09c1\u09b2\u09cb, \u09a8\u0987\u09b2\u09c7 \u098f\u0987 \u09ab\u09cb\u09a8\u09c7\u09b0 \u09b8\u09ac\u0997\u09c1\u09b2\u09cb\u0964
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
 * POST /v1/downloads/forget \u2014 \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7 \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1 \u09ae\u09c1\u099b\u09c7 \u09ab\u09c7\u09b2\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09c7, \u09a4\u09be\u0987 \u09a4\u09be\u09b2\u09bf\u0995\u09be
 * \u09a5\u09c7\u0995\u09c7\u0993 \u09af\u09be\u0995\u0964 downloadId \u099c\u09be\u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u09b8\u09c7\u099f\u09be, \u09a8\u0987\u09b2\u09c7 \u099c\u09bf\u09a8\u09bf\u09b8\u099f\u09be\u09b0 \u09aa\u09b0\u09bf\u099a\u09af\u09bc \u09a6\u09bf\u09af\u09bc\u09c7\u0987\u0964
 * allDevices = true \u09b9\u09b2\u09c7 \u098f\u0987 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7\u09b0 \u09b8\u09ac \u09ab\u09cb\u09a8\u09c7\u09b0 \u09b8\u09be\u09b0\u09bf (\u0987\u0989\u099c\u09be\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u099c\u09bf\u09a8\u09bf\u09b8)\u0964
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