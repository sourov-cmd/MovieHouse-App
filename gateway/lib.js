// MovieHouse Library — the second source's titles, served to the app from our own index (2026-10-09).
// =============================================================================
// The index lives in the Library worker (gateway/lib-worker/, Cloudflare account 3, D1 `moviehouse-lib`); the
// crawler fills it (ops/lib/cinefreak.py). This module lets the phone and the TV reach those titles through the
// gateway they already talk to, in the shapes they already decode:
//
//   /v1/lib/search?q=        the app's Card list (source "lib")
//   /v1/lib/new              the newest Library titles (a home shelf)
//   /v1/lib/match            the one Library title that is the same work as a MovieBox title, or nothing
//   /v1/lib/ott              the platforms the source names (Chorki, Hoichoi, ...) with counts — the Home logo row
//   /v1/lib/browse?ott=      one platform's / category's titles as a Row
//   /v1/title/{type}/{id}    TitleDetail, when id >= LIB_BASE
//   /v1/season/{id}/{se}     SeasonDetail, when id >= LIB_BASE (episode names and air dates from the index)
//   /v1/play/{type}/{id}     PlayResponse, when id >= LIB_BASE: the direct files, proven here with one ranged GET
//   /v1/subtitles/{type}/{id}  the English SRT the source attached to the file, when any
//
// Identity: every Library title has a 32-bit number from 2,000,000,000 up (2,000,000,000 + the source's post id).
// TMDB ids are small positives and MovieBox placeholders are negative, so no route can confuse them.
//
// Independence (owner, 2026-10-08: "cinefreak-এর উপর যেনো কোনোভাবেই আর আমাদের নির্ভর করতে না হয়"): nothing here
// reads the source site. The files are direct URLs on a public bucket (ranged, no referer, no token — measured
// 2026-10-08 from the edge and two other networks); the index is ours and keeps serving if the site is gone.

export const LIB_BASE = 2000000000;
export const isLibId = (id) => Number(id) >= LIB_BASE;

const MOBILE_UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";
const PLAY_TTL_S = 6 * 60 * 60;   // the files are permanent; the proof is repeated every 6 h
const SEARCH_TTL_S = 10 * 60;
const TITLE_TTL_S = 60 * 60;

const json = (data, status = 200, extra = {}) =>
  new Response(JSON.stringify(data), { status, headers: { "content-type": "application/json; charset=utf-8", "access-control-allow-methods": "GET,POST,OPTIONS", "access-control-allow-headers": "content-type,authorization", ...extra } });

// ---------- the Library worker's routes, with an edge memo ----------
async function memo(key, ttl, fetcher) {
  const req = new Request("https://lib-memo.moviehouse.internal/" + encodeURIComponent(key));
  let cache = null;
  try { cache = caches.default; } catch { cache = null; }
  if (cache) { const hit = await cache.match(req); if (hit) return hit.json(); }
  const v = await fetcher();
  if (v != null && cache) await cache.put(req, new Response(JSON.stringify(v), { headers: { "content-type": "application/json", "cache-control": `public, max-age=${ttl}` } })).catch(() => {});
  return v;
}

async function site(env, fn, params) {
  if (!env.LIB_BASE) throw new Error("lib_unconfigured");
  const u = new URL(env.LIB_BASE.replace(/\/+$/, "") + "/api/lib/" + fn);
  for (const [k, v] of Object.entries(params || {})) if (v != null && v !== "") u.searchParams.set(k, String(v));
  const r = await fetch(u.toString(), { headers: { "x-mh-lib-key": env.LIB_KEY || "", "user-agent": "MovieHouse-Gateway/2", accept: "application/json" }, signal: AbortSignal.timeout(12000) });
  if (r.status === 404) return null;
  if (!r.ok) throw new Error("lib_site_" + r.status);
  return r.json();
}

// ---------- shapes the app decodes ----------
const kind = (t) => (Number(t) === 2 ? "tv" : "movie");
const list = (v) => (Array.isArray(v) ? v : (v || "").split(",").map((x) => x.trim()).filter(Boolean));
export function card(it) {
  return {
    id: it.num, type: kind(it.type), title: it.title, year: it.year ? String(it.year) : null,
    poster: it.poster, posterHi: it.poster, backdrop: it.still || it.poster,
    score: it.score || null, votes: null, adult: !!it.adult, cert: it.cert || null, mature: !!it.mature,
    overview: it.overview || null, source: "lib", corner: it.corner || it.language || null, unrated: !!it.unrated,
    mbGenres: list(it.genres), mbCountry: it.country || null, mbLang: it.language || null,
  };
}
export function detail(it) {
  const seasons = (it.seasonList || []).map((s) => ({ number: s.se, name: "Season " + s.se, episodes: s.maxEp, air: null, poster: null }));
  const ott = list(it.ott);
  return {
    id: it.num, type: kind(it.type), title: it.title, originalTitle: null, tagline: null, overview: it.overview || null,
    year: it.year ? String(it.year) : null, releaseDate: it.releaseDate || null, lastAirDate: null,
    runtime: it.runtime || null, score: it.score || null, votes: null, popularity: null,
    certification: it.cert || null, mature: !!it.mature, adult: !!it.adult, status: it.status || null,
    genres: list(it.genres), languages: it.language ? [it.language] : [], countries: it.country ? [it.country] : [],
    companies: [], networks: ott.map((n) => ({ id: 0, name: n, logo: null })), budget: null, revenue: null, keywords: [], collection: null, imdbId: it.imdbId || null, homepage: null,
    poster: it.poster, backdrop: it.still || null, logo: null, trailer: null, videos: [], watchOn: ott.map((n) => ({ name: n, logo: null })),
    seasons, numberOfSeasons: seasons.length || null, numberOfEpisodes: seasons.reduce((n, s) => n + (s.episodes || 0), 0) || null,
    cast: [], crew: [], recommendations: [], similar: [],
  };
}

export async function routeLibSearch(env, url) {
  const q = (url.searchParams.get("q") || "").trim().slice(0, 120);
  if (q.length < 2) return json({ query: q, page: 1, totalPages: 1, results: [] });
  const family = url.searchParams.get("family") === "1";
  const r = await memo(`search:${family ? 1 : 0}:` + q.toLowerCase(), SEARCH_TTL_S, () => site(env, "search", { q, limit: 30, family: family ? 1 : 0 }));
  let results = (r?.items || []).map(card);
  if (family) results = results.filter((c) => !c.adult && !c.mature && !c.unrated);
  return json({ query: q, page: 1, totalPages: 1, results }, 200, { "cache-control": "public, max-age=600" });
}

export async function routeLibNew(env, url) {
  const lang = (url.searchParams.get("lang") || "").trim().slice(0, 30);
  const limit = Math.min(40, Math.max(1, Number(url.searchParams.get("limit") || 24)));
  const r = await memo(`new:${lang}:${limit}`, TITLE_TTL_S, () => site(env, "new", { lang, limit }));
  return json({ id: "lib-new", title: lang ? `New ${lang} — MovieHouse Library` : "New — MovieHouse Library", items: (r?.items || []).map(card), page: 1, hasMore: false }, 200, { "cache-control": "public, max-age=900" });
}

export async function routeLibMatch(env, url) {
  const title = (url.searchParams.get("title") || "").trim().slice(0, 200);
  const type = url.searchParams.get("type") === "tv" ? "tv" : "movie";
  const year = url.searchParams.get("year") || "";
  const lang = url.searchParams.get("lang") || "";
  if (!title) return json({ card: null });
  const r = await memo(`match:${type}:${year}:${lang}:${title.toLowerCase()}`, TITLE_TTL_S, () => site(env, "match", { title, type, year, lang }));
  return json({ card: r?.item ? card(r.item) : null }, 200, { "cache-control": "public, max-age=600" });
}

/** The platforms the source names, most titles first: the Home logo row. The logo is a public file on the Library worker. */
export async function routeLibOtt(env, url) {
  const r = await memo("ott", TITLE_TTL_S, () => site(env, "ott", {}));
  const base = (env.LIB_BASE || "").replace(/\/+$/, "");
  const items = (r?.items || []).filter((x) => x.n >= 1).map((x) => ({ slug: x.slug, name: x.name, count: x.n, logo: `${base}/logo/${x.slug}.png` }));
  return json({ items }, 200, { "cache-control": "public, max-age=1800" });
}

export async function routeLibBrowse(env, url) {
  const ott = (url.searchParams.get("ott") || "").trim().slice(0, 40);
  const cat = (url.searchParams.get("cat") || "").trim().slice(0, 40);
  const lang = (url.searchParams.get("lang") || "").trim().slice(0, 30);
  const type = (url.searchParams.get("type") || "").trim().slice(0, 5);
  const page = Math.max(1, Number(url.searchParams.get("page") || 1));
  const limit = Math.min(40, Math.max(1, Number(url.searchParams.get("limit") || 30)));
  const r = await memo(`browse:${ott}:${cat}:${lang}:${type}:${page}:${limit}`, SEARCH_TTL_S, () => site(env, "browse", { ott, cat, lang, type, page, limit }));
  const name = ott ? ott.replace(/-/g, " ").replace(/\b\w/g, (c) => c.toUpperCase()) : cat ? cat.replace(/-/g, " ").replace(/\b\w/g, (c) => c.toUpperCase()) : "MovieHouse Library";
  return json({ id: `lib-${ott || cat || lang || "all"}`, title: name, items: (r?.items || []).map(card), page, hasMore: !!r?.hasMore }, 200, { "cache-control": "public, max-age=600" });
}

export async function routeLibTitle(env, type, id) {
  const r = await memo("title:" + id, TITLE_TTL_S, () => site(env, "title", { num: id }));
  if (!r?.item) return json({ error: "not_found" }, 404);
  const d = detail(r.item);
  if (d.type !== type) return json({ error: "not_found" }, 404);
  return json(d, 200, { "cache-control": "public, max-age=3600" });
}

export async function routeLibSeason(env, id, season) {
  const r = await memo("title:" + id, TITLE_TTL_S, () => site(env, "title", { num: id }));
  if (!r?.item) return json({ error: "not_found" }, 404);
  const s = (r.item.seasonList || []).find((x) => Number(x.se) === Number(season));
  const n = s ? Number(s.maxEp) : 0;
  const named = new Map((r.item.episodes || []).filter((e) => Number(e.se) === Number(season)).map((e) => [Number(e.ep), e]));
  const episodes = [];
  for (let i = 1; i <= n; i++) {
    const e = named.get(i);
    episodes.push({ number: i, name: e?.name || "Episode " + i, overview: null, air: e?.aired || null, runtime: e?.runtime || null, still: null, score: null });
  }
  return json({ season: Number(season), name: "Season " + season, overview: null, episodes }, 200, { "cache-control": "public, max-age=3600" });
}

// ---------- playback: the index's direct files, proven ----------
/** A direct file: one ranged GET, so the answer is the real bytes and not a HEAD that lies. */
export async function checkFile(url, headers) {
  const r = await fetch(url, { headers: { ...headers, range: "bytes=0-1023", accept: "*/*" }, signal: AbortSignal.timeout(8000) });
  if (!(r.status === 206 || r.status === 200)) return null;
  const ct = (r.headers.get("content-type") || "").toLowerCase();
  const range = r.headers.get("content-range") || "";
  const total = Number((/\/(\d+)$/.exec(range) || [])[1] || r.headers.get("content-length") || 0);
  try { await r.body?.cancel(); } catch { /* done */ }
  if (!/video|octet-stream|matroska|mp4/.test(ct)) return null;
  return { mime: ct.split(";")[0], bytes: total, type: /matroska|mkv|webm/.test(ct) || /\.mkv(\?|$)/i.test(url) ? "mkv" : "mp4", ranged: r.status === 206 };
}

/** The index's files for one film or episode → the PlaySources the app plays, best picture first. Pure. */
export function sourcesOf(files, ep) {
  const out = [];
  let n = 0;
  for (const f of files || []) {
    if (f.host !== "r2" || !f.url) continue;                       // Google-Drive-era files have no direct link (not in this release)
    if (ep && f.epFrom != null && !(Number(f.epFrom) <= ep && ep <= Number(f.epTo ?? f.epFrom))) continue;
    n += 1;
    const q = f.quality ? Number(f.quality) : null;
    const pack = ep && f.epFrom != null && Number(f.epTo ?? f.epFrom) > Number(f.epFrom) ? ` · Ep ${f.epFrom}–${f.epTo} in one file` : "";
    out.push({
      id: `lib:cf:${f.fid}`, provider: "library", label: `Server ${n}${f.lang ? " · " + f.lang : ""}${f.hevc ? " · HEVC" : ""}${pack}`,
      quality: q ? q + "p" : "Auto", height: q, type: /\.mp4(\?|$)/i.test(f.url) ? "mp4" : "mkv", mime: /\.mp4(\?|$)/i.test(f.url) ? "video/mp4" : "video/x-matroska",
      bytes: f.bytes || (f.sizeMb ? Math.round(f.sizeMb * 1048576) : null), url: f.url, headers: { "User-Agent": MOBILE_UA },
      verified: false, ok: null, depth: null, via: "gateway", codec: f.hevc ? "hevc" : null, subtitle: f.subUrl || null,
    });
  }
  // the picture a phone plays well first: 720p, then 1080p, then 480p, then 4K; a non-HEVC copy before the HEVC one of the same height
  const rank = (s) => ({ 720: 0, 1080: 1, 480: 2, 2160: 3 }[s.height] ?? 4) * 10 + (s.codec === "hevc" ? 1 : 0);
  out.sort((a, b) => rank(a) - rank(b));
  return out;
}

/** Every file proven in parallel (one ranged GET each); the ones that answered are kept, in order. */
export async function prove(sources) {
  const got = await Promise.all(sources.map(async (s) => {
    try {
      const ok = await checkFile(s.url, s.headers);
      if (!ok) return null;
      return { ...s, verified: true, ok: true, depth: "media", mime: ok.mime || s.mime, bytes: ok.bytes || s.bytes, type: ok.type || s.type, reason: ok.ranged ? "media" : "no-range" };
    } catch { return null; }
  }));
  return got.filter(Boolean);
}

export async function routeLibPlay(env, url, type, id, ctx) {
  const season = type === "tv" ? Math.max(1, Number(url.searchParams.get("season") || 1)) : null;
  const episode = type === "tv" ? Math.max(1, Number(url.searchParams.get("episode") || 1)) : null;
  const ck = new Request(`https://lib-play.moviehouse.internal/${type}/${id}/${season || 0}/${episode || 0}`);
  let cache = null;
  try { cache = caches.default; } catch { cache = null; }
  if (cache) { const hit = await cache.match(ck); if (hit) return new Response(hit.body, { status: 200, headers: hit.headers }); }
  const t = await memo("title:" + id, TITLE_TTL_S, () => site(env, "title", { num: id }));
  if (!t?.item) return json({ error: "not_found" }, 404);
  const p = await memo(`play:${id}:${season || 0}`, TITLE_TTL_S, () => site(env, "play", { num: id, se: season || 0 }));
  const listed = sourcesOf(p?.play?.files || [], episode);
  const sources = await prove(listed);
  const body = {
    type, id: Number(id), season, episode, title: t.item.title, year: t.item.year ? String(t.item.year) : null,
    certification: t.item.cert || null, mature: !!t.item.mature,
    count: sources.length, working: sources.length, maybe: 0, skipped: listed.length - sources.length,
    sources, race: [], resolvedAt: Date.now(), ttlMs: PLAY_TTL_S * 1000,
    error: sources.length ? null : (listed.length ? "no_server" : (p?.play ? "no_file" : "not_found")),
  };
  const res = json(body, 200, { "cache-control": `public, max-age=${PLAY_TTL_S}` });
  if (cache && sources.length) { const put = cache.put(ck, res.clone()); if (ctx) ctx.waitUntil(put); else await put.catch(() => {}); }
  return res;
}

/** The English SRT the source attached to this film's / episode's file, as the app's subtitle list. */
export async function routeLibSubtitles(env, url, type, id, toVtt) {
  const season = type === "tv" ? Math.max(1, Number(url.searchParams.get("season") || 1)) : 0;
  const episode = type === "tv" ? Math.max(1, Number(url.searchParams.get("episode") || 1)) : 0;
  const p = await memo(`play:${id}:${season}`, TITLE_TTL_S, () => site(env, "play", { num: id, se: season })).catch(() => null);
  const seen = new Set();
  const out = [];
  for (const f of p?.play?.files || []) {
    if (!f.subUrl || seen.has(f.subUrl)) continue;
    if (episode && f.epFrom != null && !(Number(f.epFrom) <= episode && episode <= Number(f.epTo ?? f.epFrom))) continue;
    seen.add(f.subUrl);
    out.push({ language: "English", label: `English · ${f.quality ? f.quality + "p" : "file"} copy`, hearingImpaired: false, url: toVtt(f.subUrl), src: f.subUrl });
  }
  return json({ type, id: Number(id), count: out.length, subtitles: out }, 200, { "cache-control": "public, max-age=3600" });
}
