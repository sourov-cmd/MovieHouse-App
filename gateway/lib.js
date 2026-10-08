// MovieHouse Library — the catalog's second-source titles, served to the app (2026-10-08).
// =============================================================================
// The website (moviehouse.cyou, Cloudflare account 4) keeps a catalog in D1 that a sync fills from a second
// source (rtally) next to MovieBox. This module lets the phone and the TV reach those titles through the
// gateway they already talk to, in the shapes they already decode:
//
//   /v1/lib/search?q=        the app's Card list (source "lib")
//   /v1/lib/new              the newest Library titles (a home shelf)
//   /v1/lib/match            the one Library title that is the same work as a MovieBox title, or nothing
//   /v1/title/{type}/{id}    TitleDetail, when id >= LIB_BASE
//   /v1/season/{id}/{se}     SeasonDetail, when id >= LIB_BASE
//   /v1/play/{type}/{id}     PlayResponse, when id >= LIB_BASE: the direct files are resolved and proven here; the
//                            HLS embeds travel as `type: "embed"` and the device opens them (see resolveOne)
//
// Identity: every Library title has a 32-bit number from 2,000,000,000 up (lib_ids on the website's D1).
// TMDB ids are small positives and MovieBox placeholders are negative, so no route can confuse them.
// Catalog reads go over HTTPS to the website's token-protected /api/lib/* (a D1 binding cannot cross accounts).

export const LIB_BASE = 2000000000;
export const isLibId = (id) => Number(id) >= LIB_BASE;

const LIB_SITE = "https://moviehouse.cyou";
const MOBILE_UA = "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36";
const PLAY_TTL_S = 45 * 60;      // the signed links last hours (lulu e=28800, multicloud ~4h); 45 min is a safe margin
const SEARCH_TTL_S = 10 * 60;
const TITLE_TTL_S = 60 * 60;

const json = (data, status = 200, extra = {}) =>
  new Response(JSON.stringify(data), { status, headers: { "content-type": "application/json; charset=utf-8", "access-control-allow-methods": "GET,POST,OPTIONS", "access-control-allow-headers": "content-type,authorization", ...extra } });

// ---------- the website's catalog routes, with an edge memo ----------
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
  const u = new URL((env.LIB_BASE || LIB_SITE) + "/api/lib/" + fn);
  for (const [k, v] of Object.entries(params || {})) if (v != null && v !== "") u.searchParams.set(k, String(v));
  const r = await fetch(u.toString(), { headers: { "x-mh-lib-key": env.LIB_KEY || "", "user-agent": "MovieHouse-Gateway/1", accept: "application/json" }, signal: AbortSignal.timeout(12000) });
  if (r.status === 404) return null;
  if (!r.ok) throw new Error("lib_site_" + r.status);
  return r.json();
}

// ---------- shapes the app decodes ----------
const kind = (t) => (Number(t) === 2 ? "tv" : "movie");
function card(it) {
  return {
    id: it.num, type: kind(it.type), title: it.title, year: it.year ? String(it.year) : null,
    poster: it.poster, posterHi: it.poster, backdrop: it.still || it.poster,
    score: it.score || null, votes: null, adult: !!it.adult, cert: it.cert || null, mature: !!it.mature,
    overview: it.overview || null, source: "lib", corner: it.corner || it.language || null, unrated: !!it.unrated,
    mbGenres: it.genres || [], mbCountry: it.country || null, mbLang: it.language || null,
  };
}
function detail(it) {
  const seasons = (it.seasonList || []).map((s) => ({ number: s.se, name: "Season " + s.se, episodes: s.maxEp, air: null, poster: null }));
  return {
    id: it.num, type: kind(it.type), title: it.title, originalTitle: null, tagline: null, overview: it.overview || null,
    year: it.year ? String(it.year) : null, releaseDate: it.releaseDate || null, lastAirDate: null,
    runtime: it.runtime || null, score: it.score || null, votes: null, popularity: null,
    certification: it.cert || null, mature: !!it.mature, adult: !!it.adult, status: null,
    genres: it.genres || [], languages: it.language ? [it.language] : [], countries: it.country ? [it.country] : [],
    companies: [], networks: [], budget: null, revenue: null, keywords: [], collection: null, imdbId: null, homepage: null,
    poster: it.poster, backdrop: it.still || null, logo: null, trailer: null, videos: [], watchOn: [],
    seasons, numberOfSeasons: seasons.length || null, numberOfEpisodes: seasons.reduce((n, s) => n + (s.episodes || 0), 0) || null,
    cast: [], crew: [], recommendations: [], similar: [],
  };
}

export async function routeLibSearch(env, url) {
  const q = (url.searchParams.get("q") || "").trim().slice(0, 120);
  if (q.length < 2) return json({ query: q, page: 1, totalPages: 1, results: [] });
  const family = url.searchParams.get("family") === "1";
  const r = await memo("search:" + q.toLowerCase(), SEARCH_TTL_S, () => site(env, "search", { q, limit: 30 }));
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
  const episodes = [];
  for (let i = 1; i <= n; i++) episodes.push({ number: i, name: "Episode " + i, overview: null, air: null, runtime: null, still: null, score: null });
  return json({ season: Number(season), name: "Season " + season, overview: null, episodes }, 200, { "cache-control": "public, max-age=3600" });
}

// ---------- playback: embed page -> direct stream ----------
/** The classic "eval(function(p,a,c,k,e,d)...)" packer, undone. Null when the page carries none. */
export function unpack(html) {
  const m = /eval\(function\(p,a,c,k,e,d\)[\s\S]*?\}\('([\s\S]*?)',(\d+),(\d+),'([^']*)'\.split\('\|'\)/.exec(html);
  if (!m) return null;
  const p = m[1], a = Number(m[2]), c = Number(m[3]), k = m[4].split("|");
  const base = (n) => { const d = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ"; let s = ""; do { s = d[n % a] + s; n = Math.floor(n / a); } while (n > 0); return s; };
  const dict = new Map();
  for (let i = 0; i < c; i++) { const w = base(i); dict.set(w, k[i] || w); }
  return p.replace(/\b\w+\b/g, (w) => (dict.has(w) ? dict.get(w) : w));
}
export const m3u8In = (js) => { const m = /https?:\/\/[^"'\s]+\.m3u8[^"'\s]*/.exec(js || ""); return m ? m[0] : null; };

async function page(url, referer) {
  const r = await fetch(url, { headers: { "user-agent": MOBILE_UA, accept: "text/html,*/*", ...(referer ? { referer } : {}) }, redirect: "follow", signal: AbortSignal.timeout(9000) });
  if (!r.ok) throw new Error("embed_" + r.status);
  return { html: await r.text(), finalUrl: r.url || url };
}

/** A direct file: one ranged GET, so the answer is the real bytes and not a HEAD that lies. */
async function checkFile(url, headers) {
  const r = await fetch(url, { headers: { ...headers, range: "bytes=0-1023", accept: "*/*" }, signal: AbortSignal.timeout(8000) });
  if (!(r.status === 206 || r.status === 200)) return null;
  const ct = (r.headers.get("content-type") || "").toLowerCase();
  const range = r.headers.get("content-range") || "";
  const total = Number((/\/(\d+)$/.exec(range) || [])[1] || r.headers.get("content-length") || 0);
  try { await r.body?.cancel(); } catch { /* done */ }
  if (!/video|octet-stream|matroska|mp4/.test(ct)) return null;
  return { mime: ct.split(";")[0], bytes: total, type: /matroska|mkv|webm/.test(ct) ? "mkv" : "mp4" };
}

const q = (s) => { const m = /(\d{3,4})p/i.exec(s || ""); return m ? Number(m[1]) : null; };
const label = (n, lang) => `Server ${n} · Original${lang ? " · " + lang : ""}`;

/**
 * One server id of the source → a PlaySource.
 *
 * Measured 2026-10-08 from the Cloudflare edge (EWR) and from two other networks: the HLS hosts (luluvdo,
 * vidhide/callistanise) sign their master.m3u8 to the network that opened the embed page — a link resolved at
 * the edge answered 403 everywhere else, and one resolved elsewhere answered 403 at the edge (vidhide even
 * writes `asn=` into it). So those are handed to the app as `type: "embed"`: the phone opens the page itself,
 * undoes the packer and gets a link signed for its own network (core/data/LibEmbed.kt). The multicloud files
 * (dr1.multidownload.rest, H.264/AAC MKV, 206 with ranges) carry no such binding — resolved here, proven
 * here, 206 from both other networks — and are what the download sheet can save.
 */
async function resolveOne(key, id, n, lang) {
  if (key === "lulustream") {
    return { id: `lib:lulustream:${id}`, provider: "library", label: label(n, lang), quality: "Auto", type: "embed", url: "https://luluvdo.com/e/" + id, headers: { "User-Agent": MOBILE_UA }, verified: false, ok: null, edgeBlind: true, via: "device" };
  }
  if (key === "vidhide") {
    return { id: `lib:vidhide:${id}`, provider: "library", label: label(n, lang), quality: "Auto", type: "embed", url: "https://callistanise.com/v/" + id, headers: { "User-Agent": MOBILE_UA }, verified: false, ok: null, edgeBlind: true, via: "device" };
  }
  if (key === "multicloud") {
    const { html } = await page("https://new.multicloudlinks.com/player.php/?v=" + id);
    const m = /const\s+streamSrc\s*=\s*"([^"]+)"/.exec(html);
    if (!m) return null;
    const headers = { "User-Agent": MOBILE_UA };
    const ok = await checkFile(m[1], headers);
    if (!ok) return null;
    return { id: `lib:multicloud:${id}`, provider: "library", label: label(n, lang), quality: "Auto", type: ok.type, mime: ok.mime, bytes: ok.bytes, url: m[1], headers, verified: true, ok: true, depth: "media", via: "gateway" };
  }
  return null; // abyss / filemoon / turbo / vidara / seek / streamwish / vidmoly: not resolved in this release
}

/**
 * Every server the source lists for this film or episode, in the order the app should try them: the HLS
 * embeds first (adaptive, and measured fastest once resolved on the device), the direct files after.
 */
export async function resolvePlay(play, ep, lang) {
  const idx = Math.max(0, (ep || 1) - 1);
  const jobs = [];
  let n = 0;
  for (const s of play.servers || []) {
    const id = (s.ids || [])[idx];
    if (!id || !["lulustream", "vidhide", "multicloud"].includes(s.key)) continue;
    n += 1;
    const num = n, srvQ = q(s.name);
    jobs.push(resolveOne(s.key, id, num, lang).then((src) => {
      if (!src) return null;
      if (src.type !== "embed" && srvQ) { src.quality = srvQ + "p"; src.height = srvQ; }
      return src;
    }).catch(() => null));
  }
  const got = (await Promise.all(jobs)).filter(Boolean);
  const rank = (s) => (s.type === "embed" ? 0 : 1) * 10000 - (s.height || 0);
  got.sort((a, b) => rank(a) - rank(b));
  return got;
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
  const p = await site(env, "play", { num: id, se: season || 0 });
  const play = p?.play;
  const sources = play ? await resolvePlay(play, play.perEpisode === false ? 1 : episode, t.item.language || "") : [];
  // a per-season list that is not per-episode (rare) is one film-like entry: ep 1 of every server
  const body = {
    type, id: Number(id), season, episode, title: t.item.title, year: t.item.year ? String(t.item.year) : null,
    certification: t.item.cert || null, mature: !!t.item.mature,
    count: sources.length, working: sources.filter((x) => x.ok === true).length, maybe: sources.filter((x) => x.ok == null).length, skipped: 0,
    sources, race: [], resolvedAt: Date.now(), ttlMs: PLAY_TTL_S * 1000,
    error: sources.length ? null : (play ? "no_server" : "not_found"),
  };
  const res = json(body, 200, { "cache-control": `public, max-age=${PLAY_TTL_S}` });
  if (cache && sources.length) { const put = cache.put(ck, res.clone()); if (ctx) ctx.waitUntil(put); else await put.catch(() => {}); }
  return res;
}
