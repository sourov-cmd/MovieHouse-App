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
 *
 * সব রুটে Authorization: Bearer <session token> লাগে।
 */

const DL_DAILY_STARTS = 40;          // দিনে সর্বোচ্চ ৪০টা ডাউনলোড শুরু (abuse গার্ড)
const DL_LINK_TTL_MS  = 6 * 60 * 60 * 1000;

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
async function dlPickSource(env, type, id, season, episode, wantQuality, entQuality) {
  const base = (env.API_BASE || "https://api.sourovstore.dev").replace(/\/$/, "");
  let url = `${base}/v1/play/${encodeURIComponent(type)}/${encodeURIComponent(id)}?full=1`;
  if (season) url += `&season=${encodeURIComponent(season)}`;
  if (episode) url += `&episode=${encodeURIComponent(episode)}`;

  const r = await fetch(url, { headers: { "user-agent": "MovieHouse-Downloads/1" } });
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

  const picked = await dlPickSource(env, type, id, season, episode, b.quality, ent.download_quality);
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

async function dlList(request, env) {
  const s = await dlSession(env, request);
  if (!s) return dlJson({ ok: false, error: "unauthorized" }, 401);
  const r = await env.STORE.prepare(
    `SELECT id,type,tmdb_id,season,episode,quality,size_bytes,status,created
       FROM downloads WHERE user_id = ? AND status = 'active' ORDER BY created DESC`
  )
    .bind(s.user_id)
    .all();
  const ent = await dlEntitlement(env, s.user_id);
  const rows = r.results || [];
  return dlJson({
    ok: true,
    downloads: rows,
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
    env, row.type, String(row.tmdb_id), row.season, row.episode, row.quality, ent.download_quality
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
  return dlJson({ error: "not_found" }, 404);
}

export default { downloadsRoute };
