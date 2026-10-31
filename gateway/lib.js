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
//   /v1/lib/cats             the Library categories (Bangla Dubbed, Korean, ...) with counts — the Home chip row
//   /v1/lib/browse?ott=      one platform's / category's titles as a Row (lc= one Library category)
//   /v1/lib/adult?page=      the 18+ titles as a Row, for the Midnight tab only (family=1 answers an empty Row)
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
const MLBD_BASE = 2100000000;
const MLBD_PLAY_TTL_S = 2 * 60 * 60;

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

/**
 * Which Library titles this caller can play: 1 = direct files only (every app up to 1.2.44 and the TV app),
 * 2 = also the Drive-only titles (phone 1.2.45+, which plays an unseekable stream without stalling). worker.js
 * sets env.LIB_PL per request; every memo key carries it so the two kinds of caller never share an answer.
 */
export const plOf = (env) => (Number(env.LIB_PL) === 2 ? 2 : 1);

async function site(env, fn, params) {
  if (!env.LIB_BASE) throw new Error("lib_unconfigured");
  const u = new URL(env.LIB_BASE.replace(/\/+$/, "") + "/api/lib/" + fn);
  if (plOf(env) === 2) u.searchParams.set("pl", "2");
  for (const [k, v] of Object.entries(params || {})) if (v != null && v !== "") u.searchParams.set(k, String(v));
  const r = await fetch(u.toString(), { headers: { "x-mh-lib-key": env.LIB_KEY || "", "user-agent": "MovieHouse-Gateway/2", accept: "application/json" }, signal: AbortSignal.timeout(12000) });
  if (r.status === 404) return null;
  if (!r.ok) throw new Error("lib_site_" + r.status);
  return r.json();
}

/**
 * The list routes (search, Home shelf, platforms, grids, "For you", match) answer an empty list when the Library
 * worker fails, instead of an error page (audit 2026-10-12: a 50-letter query made the worker answer 500 and the
 * phone's search showed an error). Nothing empty is cached (memo keeps only non-null), so the next call retries.
 */
async function siteSoft(env, fn, params) {
  try { return await site(env, fn, params); } catch { return null; }
}

// ---------- shapes the app decodes ----------
const kind = (t) => (Number(t) === 2 ? "tv" : "movie");
const list = (v) => (Array.isArray(v) ? v : (v || "").split(",").map((x) => x.trim()).filter(Boolean));
export function card(it) {
  return {
    id: it.num, type: kind(it.type), title: it.title, aka: it.aka || null, year: it.year ? String(it.year) : null,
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
    id: it.num, type: kind(it.type), title: it.title, originalTitle: it.aka || null, tagline: null, overview: it.overview || null,
    year: it.year ? String(it.year) : null, releaseDate: it.releaseDate || null, lastAirDate: null,
    runtime: it.runtime || null, score: it.score || null, votes: null, popularity: null,
    certification: it.cert || null, mature: !!it.mature, adult: !!it.adult, status: it.status || null,
    genres: list(it.genres), languages: it.language ? [it.language] : [], countries: it.country ? [it.country] : [],
    companies: [], networks: ott, budget: null, revenue: null, keywords: [], collection: null, imdbId: it.imdbId || null, homepage: null,
    poster: it.poster, backdrop: it.still || null, logo: null, trailer: null, videos: [], watchOn: ott,
    seasons, numberOfSeasons: seasons.length || null, numberOfEpisodes: seasons.reduce((n, s) => n + (s.episodes || 0), 0) || null,
    cast: [], crew: [], recommendations: [], similar: [],
  };
}

export async function routeLibSearch(env, url) {
  const q = (url.searchParams.get("q") || "").trim().slice(0, 120);
  if (q.length < 2) return json({ query: q, page: 1, totalPages: 1, results: [] });
  const family = url.searchParams.get("family") === "1";
  // 18+ CONSENT RIDES THE SAME QUERY AS FAMILY MODE (owner, 2026-10-24)
  // "Adult কন্টেন্ট ইউজার চালু না করলেও সার্চ থেকে শুরু করে যেকোনো যায়গায় দেখাবে না".
  // The app sends adult=1 only when all three consent locks are open (Api.fam → Settings.adultOnHome);
  // every other caller — an old build, a bot, a stray URL — gets adult rows filtered HERE at the
  // gateway, so the rule holds even before the index worker learns the flag. The consent flag is
  // part of the cache key: a consenting and a non-consenting phone never share an answer.
  const adultOk = url.searchParams.get("adult") === "1" && !family;
  const r = await memo(`search:${plOf(env)}:${family ? 1 : 0}:${adultOk ? 1 : 0}:` + q.toLowerCase(), SEARCH_TTL_S, () => siteSoft(env, "search", { q, limit: 30, family: family ? 1 : 0, ...(adultOk ? { adult: 1 } : {}) }));
  // 2026-10-31 (Viktor): adult=1 is now passed on when the phone has all three locks open — before, the Library
  // dropped its 18+ titles from every search, so even a viewer who turned 18+ on could not find them.
  let results = (r?.items || []).map(card);
  if (family) results = results.filter((c) => !c.adult && !c.mature && !c.unrated);
  else if (!adultOk) results = results.filter((c) => !c.adult);
  return json({ query: q, page: 1, totalPages: 1, results }, 200, { "cache-control": "public, max-age=600" });
}

export async function routeLibNew(env, url) {
  const lang = (url.searchParams.get("lang") || "").trim().slice(0, 30);
  const limit = Math.min(40, Math.max(1, Number(url.searchParams.get("limit") || 24)));
  const r = await memo(`new:${plOf(env)}:${lang}:${limit}`, TITLE_TTL_S, () => siteSoft(env, "new", { lang, limit }));
  return json({ id: "lib-new", title: lang ? `New ${lang} — MovieHouse Library` : "New — MovieHouse Library", items: (r?.items || []).map(card), page: 1, hasMore: false }, 200, { "cache-control": "public, max-age=900" });
}

export async function routeLibMatch(env, url) {
  const title = (url.searchParams.get("title") || "").trim().slice(0, 200);
  const type = url.searchParams.get("type") === "tv" ? "tv" : "movie";
  const year = url.searchParams.get("year") || "";
  const lang = url.searchParams.get("lang") || "";
  if (!title) return json({ card: null });
  const r = await memo(`match:${plOf(env)}:${type}:${year}:${lang}:${title.toLowerCase()}`, TITLE_TTL_S, () => siteSoft(env, "match", { title, type, year, lang }));
  return json({ card: r?.item ? card(r.item) : null }, 200, { "cache-control": "public, max-age=600" });
}

/** Bumped whenever logos are replaced, so phones fetch the new file instead of the one they cached (2026-10-10: Disney+ Hotstar
 *  had been given JioHotstar's icon; 24 logos added). */
const LOGO_V = "20261010";

/** The platforms the source names, most titles first: the Home logo row. The logo is a public file on the Library worker. */
export async function routeLibOtt(env, url) {
  const r = await memo(`ott:${plOf(env)}`, TITLE_TTL_S, () => siteSoft(env, "ott", {}));
  const base = (env.LIB_BASE || "").replace(/\/+$/, "");
  const items = (r?.items || []).filter((x) => x.n >= 1).map((x) => ({ slug: x.slug, name: x.name, count: x.n, logo: `${base}/logo/${x.slug}.png?v=${LOGO_V}` }));
  return json({ items }, 200, { "cache-control": "public, max-age=1800" });
}

/**
 * The Library categories (owner, 2026-10-31: Bangla Dubbed and more, one category per kind, never one per spelling):
 * the worker's LIB_CATS with their counts, a row of chips on the Home. Same titles as the Home shelf (playable, not 18+,
 * not already on MovieBox). Family mode needs no second lock here: no category holds an 18+ title.
 */
export async function routeLibCats(env, url) {
  const r = await memo(`cats:${plOf(env)}`, TITLE_TTL_S, () => siteSoft(env, "cats", {}));
  const items = (r?.items || []).filter((x) => x.n >= 1).map((x) => ({ slug: x.slug, name: x.name, count: x.n, logo: null }));
  return json({ items }, 200, { "cache-control": "public, max-age=1800" });
}

export async function routeLibBrowse(env, url) {
  const lc = (url.searchParams.get("lc") || "").trim().toLowerCase().replace(/[^a-z0-9-]/g, "").slice(0, 40);
  const ott = (url.searchParams.get("ott") || "").trim().slice(0, 40);
  const cat = (url.searchParams.get("cat") || "").trim().slice(0, 40);
  const lang = (url.searchParams.get("lang") || "").trim().slice(0, 30);
  const type = (url.searchParams.get("type") || "").trim().slice(0, 5);
  const page = Math.max(1, Number(url.searchParams.get("page") || 1));
  const limit = Math.min(40, Math.max(1, Number(url.searchParams.get("limit") || 30)));
  if (lc) {
    const r = await memo(`browse-lc:${plOf(env)}:${lc}:${type}:${page}:${limit}`, SEARCH_TTL_S, () => siteSoft(env, "browse", { lc, type, page, limit }));
    return json({ id: `lib-lc-${lc}`, title: r?.name || "MovieHouse Library", items: (r?.items || []).map(card), page, hasMore: !!r?.hasMore }, 200, { "cache-control": "public, max-age=600" });
  }
  const r = await memo(`browse:${plOf(env)}:${ott}:${cat}:${lang}:${type}:${page}:${limit}`, SEARCH_TTL_S, () => siteSoft(env, "browse", { ott, cat, lang, type, page, limit }));
  const name = ott ? ott.replace(/-/g, " ").replace(/\b\w/g, (c) => c.toUpperCase()) : cat ? cat.replace(/-/g, " ").replace(/\b\w/g, (c) => c.toUpperCase()) : "MovieHouse Library";
  return json({ id: `lib-${ott || cat || lang || "all"}`, title: name, items: (r?.items || []).map(card), page, hasMore: !!r?.hasMore }, 200, { "cache-control": "public, max-age=600" });
}

/**
 * Midnight's "Library 18+" rail and its grid (owner, 2026-10-14): the Library's adult titles, newest first, 30 a page.
 * Family mode never sees them (the phone hides the Midnight tab and the rail there too; this is the second lock).
 * Each page is kept 10 min at the edge, so the Library's D1 is read about once per page per edge per 10 min.
 */
export async function routeLibAdult(env, url) {
  const page = Math.max(1, Math.min(200, Number(url.searchParams.get("page") || 1) || 1));
  const limit = Math.min(30, Math.max(1, Number(url.searchParams.get("limit") || 30) || 30));
  const empty = { id: "lib-adult", title: "Library 18+", items: [], page, hasMore: false };
  if (url.searchParams.get("family") === "1") return json(empty, 200, { "cache-control": "private, no-store" });
  const r = await memo(`adult:${plOf(env)}:${page}:${limit}`, SEARCH_TTL_S, () => siteSoft(env, "adult", { page, limit }));
  return json({ ...empty, items: (r?.items || []).map(card), hasMore: !!r?.hasMore }, 200, { "cache-control": "private, max-age=600" });
}

/** "For you" under a Library title: the index's own like-this list (same kind and language, shared genres). */
export async function routeLibMore(env, url) {
  const id = Number(url.searchParams.get("id") || 0);
  if (!isLibId(id)) return json({ id: "lib-more", title: "For you", items: [], page: 1, hasMore: false });
  const r = await memo(`more:${plOf(env)}:${id}`, TITLE_TTL_S, () => siteSoft(env, "more", { num: id, limit: 20 }));
  return json({ id: "lib-more", title: "For you", items: (r?.items || []).map(card), page: 1, hasMore: false }, 200, { "cache-control": "public, max-age=1800" });
}

export async function routeLibTitle(env, type, id, ctx) {
  const r = await memo("title:" + id, TITLE_TTL_S, () => site(env, "title", { num: id }));
  if (!r?.item) return json({ error: "not_found" }, 404);
  const d = detail(r.item);
  if (d.type !== type) return json({ error: "not_found" }, 404);
  // A Drive-only film's copy is asked for the moment its page opens (owner, 2026-10-11: chose "the app switches
  // to the copy itself"), so the seekable file is often ready by the time Play is pressed. Only for callers that
  // can play Drive titles at all (pl 2), only films (an episode is chosen later and asked for on play).
  if (ctx && type === "movie" && plOf(env) === 2) ctx.waitUntil(warmCopy(env, id).catch(() => {}));
  return json(d, 200, { "cache-control": "public, max-age=3600" });
}

/** The source's own episode number behind the app's episode `i` of a season (see the worker's seasonsOf). */
export function realEp(seasonRef, i) {
  const eps = seasonRef && Array.isArray(seasonRef.eps) ? seasonRef.eps : null;
  return eps && eps.length >= i && i >= 1 ? Number(eps[i - 1]) : i;
}
const seasonRef = (item, season) => (item?.seasonList || []).find((x) => Number(x.se) === Number(season)) || null;

export async function routeLibSeason(env, id, season) {
  const r = await memo("title:" + id, TITLE_TTL_S, () => site(env, "title", { num: id }));
  if (!r?.item) return json({ error: "not_found" }, 404);
  const s = (r.item.seasonList || []).find((x) => Number(x.se) === Number(season));
  const n = s ? Number(s.maxEp) : 0;
  const named = new Map((r.item.episodes || []).filter((e) => Number(e.se) === Number(season)).map((e) => [Number(e.ep), e]));
  const episodes = [];
  for (let i = 1; i <= n; i++) {
    // the app's episode i is the i-th episode a file covers (realEp); for a normal series that is i itself
    const real = realEp(s, i);
    const e = named.get(real);
    episodes.push({ number: i, name: e?.name || "Episode " + real, overview: null, air: e?.aired || null, runtime: e?.runtime || null, still: null, score: null });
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

/**
 * A Library file's codec, from what the source names it (label or file name). AV1 is told apart from HEVC
 * because few phones decode AV1 in hardware: measured 2026-10-10, "Saptadingar Guptodhon" 4K is AV1 3840x2160
 * with E-AC3 sound, and the phone that cannot keep up drops to another copy.
 */
export function codecOf(f) {
  const t = `${f.label || ""} ${decodeURIComponent((f.url || "").split("/").pop() || "").replace(/\+/g, " ")}`;
  if (/\bav1\b/i.test(t)) return "av1";
  if (f.hevc || /\b(hevc|x265|h\.?265)\b/i.test(t)) return "hevc";
  return "h264";
}

/**
 * The label the app reads as the copy's LANGUAGE EDITION (owner, 2026-10-10: "Moviebox এর মতো Quality-তে সব কোয়ালিটি
 * দেখায় না, সার্ভার বদলাতে হয়"). The app's Quality sheet gathers every copy of the same edition into one row per
 * picture size; it reads the edition from the text before the first " · ". This used to be "Server 2 · Bengali",
 * so every copy looked like its own edition and the sheet held one row. Now the server number is the provider
 * (as MovieBox copies have it) and the label starts with the language: one edition, every size in one sheet.
 */
export function editionLabel(f, extra = "") {
  return `${(f.lang || "").trim() || "Original"}${extra}`;
}

/** Within one picture size: the copy every phone opens first (H.264), then HEVC, then AV1. */
const CODEC_RANK = { h264: 0, hevc: 1, av1: 2 };

/** The index's files for one film or episode → the PlaySources the app plays, best picture first. Pure. */
export function sourcesOf(files, ep) {
  const out = [];
  for (const f of files || []) {
    if (f.host !== "r2" || !f.url) continue;                       // Google-Drive-era files have no direct link (not in this release)
    if (ep && f.epFrom != null && !(Number(f.epFrom) <= ep && ep <= Number(f.epTo ?? f.epFrom))) continue;
    const q = f.quality ? Number(f.quality) : null;
    const pack = ep && f.epFrom != null && Number(f.epTo ?? f.epFrom) > Number(f.epFrom) ? ` · Ep ${f.epFrom}–${f.epTo} in one file` : "";
    const codec = codecOf(f);
    out.push({
      id: `lib:cf:${f.fid}`, provider: "Server", label: editionLabel(f, pack),
      quality: q ? q + "p" : "Auto", height: q, type: /\.mp4(\?|$)/i.test(f.url) ? "mp4" : "mkv", mime: /\.mp4(\?|$)/i.test(f.url) ? "video/mp4" : "video/x-matroska",
      bytes: f.bytes || (f.sizeMb ? Math.round(f.sizeMb * 1048576) : null), url: f.url, headers: { "User-Agent": MOBILE_UA },
      verified: false, ok: null, depth: null, via: "gateway", codec, subtitle: f.subUrl || null,
      // past the uploader's spoken advert when the crawler measured one (phone 1.2.45+ starts there; older apps ignore it)
      ...(Number(f.startMs) > 0 ? { startMs: Number(f.startMs) } : {}),
    });
  }
  // the picture a phone plays well first: 720p, then 1080p, then 480p, then 4K; a non-HEVC copy before the HEVC one of the same height
  const rank = (s) => ({ 720: 0, 1080: 1, 480: 2, 2160: 3 }[s.height] ?? 4) * 10 + (CODEC_RANK[s.codec] ?? 0);
  out.sort((a, b) => rank(a) - rank(b));
  // "Server 1", "Server 2"… in the order they are offered (the app's server sheet shows the provider)
  out.forEach((s, i) => { s.provider = `Server ${i + 1}`; });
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

// ---------- the Drive-era copies (measured 2026-10-10) ----------
// About half of the source's files live on Google Drive. For those the host's file page `/f/<fid>` names no
// direct file; `/w/<fid>` names a signed video-downloads.googleusercontent.com link that plays from any network
// but ignores Range (so the player streams it from the start and cannot seek), and `/d/<fid>` can be asked to
// copy the file onto the host's own bucket (a POST; ready in about ten minutes), after which `/f/<fid>` names a
// normal ranged R2 file. So: a direct copy if one exists now, else the Drive stream, and the copy is requested
// so the next viewer gets a seekable file.
const HOST = "https://new5.cinecloud.site";
const DRIVE_TTL_S = 20 * 60;
const EMPTY_TTL_S = 5 * 60;
const GU_RE = /https:\/\/video-downloads\.googleusercontent\.com\/[^"'\s<>]+/;
const R2_RE = /https:\/\/pub-[a-z0-9]+\.r2\.dev\/[^"'\s<>]+/;
const unent = (s) => s.replace(/&amp;/g, "&");

async function hostPage(path) {
  const r = await fetch(HOST + path, { headers: { "user-agent": MOBILE_UA, accept: "text/html" }, signal: AbortSignal.timeout(8000) });
  return r.ok ? r.text() : "";
}

/** Ask the host to copy a Drive file onto its bucket (once per file per day; fire-and-forget). */
async function requestCopy(fid) {
  let cache = null;
  try { cache = caches.default; } catch { cache = null; }
  const k = new Request("https://lib-copy.moviehouse.internal/" + fid);
  if (cache && await cache.match(k)) return;
  try {
    const page = await fetch(HOST + "/d/" + fid, { headers: { "user-agent": MOBILE_UA, accept: "text/html" }, signal: AbortSignal.timeout(8000) });
    const html = await page.text();
    const csrf = (/name="X-CSRF-TOKEN" content="([^"]+)"/.exec(html) || [])[1];
    if (!csrf || /File Is Generated|being processed/.test(html)) return;
    const cookie = (page.headers.getSetCookie ? page.headers.getSetCookie() : [page.headers.get("set-cookie") || ""]).map((c) => c.split(";")[0]).filter(Boolean).join("; ");
    await fetch(HOST + "/d/" + fid, {
      method: "POST", body: "csrf_test_name=" + encodeURIComponent(csrf), signal: AbortSignal.timeout(8000),
      headers: { "user-agent": MOBILE_UA, cookie, "x-requested-with": "XMLHttpRequest", referer: HOST + "/d/" + fid, "content-type": "application/x-www-form-urlencoded; charset=UTF-8", accept: "application/json" },
    });
  } catch { /* the next play asks again tomorrow */ }
  if (cache) await cache.put(k, new Response("1", { headers: { "cache-control": "public, max-age=86400" } })).catch(() => {});
}

const FID_RE = /^[A-Za-z0-9_-]{4,64}$/;
const COPY_WAIT_TTL_S = 45;
const COPY_READY_TTL_S = 15 * 60;

/** A ranged copy of one host file that exists right now (its `/f/` page or, for a Drive file, `/x/`), or null. */
export async function findCopy(fid) {
  const bad = (u) => !u || /\.(zip|rar|7z)(\?|$)/i.test(u);
  const fp = await hostPage("/f/" + fid).catch(() => "");
  const r2 = R2_RE.exec(fp);
  const cands = [];
  if (r2 && !bad(unent(r2[0]))) cands.push(unent(r2[0]));
  if (!cands.length) {
    const xp = await hostPage("/x/" + fid).catch(() => "");
    const em = /player\.yagaverse\.net\/embed2\/\?id=([^&"'\s]+)/.exec(xp);
    const cand = em ? decodeURIComponent(unent(em[1])) : null;
    if (cand && R2_RE.test(cand) && !bad(cand)) cands.push(cand);
  }
  for (const url of cands) {
    const ok = await checkFile(url, { "User-Agent": MOBILE_UA }).catch(() => null);
    if (ok && ok.ranged) return { url, ok };
  }
  return null;
}

/** The title page's head start: ask the host to copy the Drive file Play will open first (a Drive-only film only). */
async function warmCopy(env, id) {
  const p = await memo(`play:${id}:0`, TITLE_TTL_S, () => site(env, "play", { num: id, se: 0 }));
  const files = p?.play?.files || [];
  if (!files.length || files.some((f) => f.host === "r2" && f.url)) return;
  const rank = (f) => ({ 720: 0, 1080: 1, 480: 2, 2160: 3 }[Number(f.quality)] ?? 4) * 10 + (f.hevc ? 1 : 0);
  const first = files.filter((f) => f.host === "gu" && FID_RE.test(String(f.fid || ""))).sort((a, b) => rank(a) - rank(b))[0];
  if (first) await requestCopy(first.fid);
}

/**
 * GET /v1/lib/copy/<fid>: is the seekable copy of this Drive file ready yet? The phone (1.2.46+) asks this while it
 * plays a Drive stream and, once it is, moves to the copy at the same second. Not ready: the copy is (re)requested
 * and the answer is kept 45 s, so any number of viewers of one file cost the host one look per 45 s. Ready: kept
 * 15 minutes (the host keeps the copy 24 hours).
 */
export async function routeLibCopy(env, fid, ctx) {
  if (plOf(env) !== 2 || !FID_RE.test(fid)) return json({ ready: false, error: "bad_request" }, 400);
  const ck = new Request("https://lib-copyready.moviehouse.internal/v1/" + fid);
  let cache = null;
  try { cache = caches.default; } catch { cache = null; }
  if (cache) { const hit = await cache.match(ck); if (hit) return new Response(hit.body, { status: 200, headers: hit.headers }); }
  const c = await findCopy(fid).catch(() => null);
  if (!c) { const rq = requestCopy(fid); if (ctx) ctx.waitUntil(rq); else await rq; }
  const mp4 = c && (/\.mp4(\?|$)/i.test(c.url) || /mp4/.test(c.ok.mime || ""));
  const body = c
    ? { ready: true, fid, url: c.url, type: mp4 ? "mp4" : "mkv", mime: mp4 ? "video/mp4" : "video/x-matroska", bytes: c.ok.bytes || 0, headers: { "User-Agent": MOBILE_UA } }
    : { ready: false, fid };
  const ttl = c ? COPY_READY_TTL_S : COPY_WAIT_TTL_S;
  const res = json(body, 200, { "cache-control": `public, max-age=${ttl}` });
  if (cache) { const put = cache.put(ck, res.clone()); if (ctx) ctx.waitUntil(put.catch(() => {})); else await put.catch(() => {}); }
  return res;
}

/** This episode's (or film's) copies the index could not play directly, asked of the host now. At most 3. */
export async function driveSources(files, ep, ctx) {
  const want = (files || []).filter((f) => (f.host === "gu" || f.host === "r2") &&
    !(ep && f.epFrom != null && !(Number(f.epFrom) <= ep && ep <= Number(f.epTo ?? f.epFrom))));
  const rank = (f) => ({ 720: 0, 1080: 1, 480: 2, 2160: 3 }[Number(f.quality)] ?? 4) * 10 + (f.hevc ? 1 : 0);
  want.sort((a, b) => rank(a) - rank(b));
  const got = await Promise.all(want.slice(0, 3).map(async (f, i) => {
    try {
      const fp = await hostPage("/f/" + f.fid);
      const r2 = R2_RE.exec(fp);
      let url = r2 ? unent(r2[0]) : null;
      let reason = "media";
      let copy = false;
      if (!url || /\.(zip|rar|7z)(\?|$)/i.test(url)) {
        // The copy a Drive file gets once asked for (measured 2026-10-11): it never shows on /f/ but on the stream page
        // /x/<fid>, as the player's ?id= — a normal ranged R2 file, kept 24 hours. Without this look every viewer got
        // the Drive stream, which cannot be seeked, even after the copy had been made.
        const xp = await hostPage("/x/" + f.fid).catch(() => "");
        const em = /player\.yagaverse\.net\/embed2\/\?id=([^&"'\s]+)/.exec(xp);
        const cand = em ? decodeURIComponent(unent(em[1])) : null;
        if (cand && R2_RE.test(cand) && !/\.(zip|rar|7z)(\?|$)/i.test(cand)) {
          const ok = await checkFile(cand, { "User-Agent": MOBILE_UA }).catch(() => null);
          if (ok && ok.ranged) { url = cand; copy = true; }
        }
      }
      if (!url || /\.(zip|rar|7z)(\?|$)/i.test(url)) {
        const w = await hostPage("/w/" + f.fid);
        const gu = GU_RE.exec(w);
        if (!gu) return null;
        url = unent(gu[0]);
        reason = "no-range";
        const copy = requestCopy(f.fid);
        if (ctx) ctx.waitUntil(copy); else await copy;
      }
      const ok = await checkFile(url, { "User-Agent": MOBILE_UA }).catch(() => null);
      if (!ok) return null;
      const q = f.quality ? Number(f.quality) : null;
      const mp4 = /\.mp4(\?|$)/i.test(url) || /mp4/.test(ok.mime || "");
      return {
        id: `lib:cf:${f.fid}:${reason === "no-range" ? "d" : "c"}`, provider: `Server ${i + 1}${reason === "no-range" ? " · Drive" : ""}`,
        label: editionLabel(f),
        quality: q ? q + "p" : "Auto", height: q, type: mp4 ? "mp4" : "mkv", mime: mp4 ? "video/mp4" : "video/x-matroska",
        bytes: ok.bytes || f.bytes || (f.sizeMb ? Math.round(f.sizeMb * 1048576) : null), url, headers: { "User-Agent": MOBILE_UA },
        verified: true, ok: true, depth: "media", via: "gateway", codec: codecOf(f), subtitle: f.subUrl || null, reason: ok.ranged ? "media" : "no-range",
        copy,
      };
    } catch { return null; }
  }));
  const out = got.filter(Boolean);
  out.sort((a, b) => (a.reason === "no-range") - (b.reason === "no-range"));
  return out;
}

export async function routeLibPlay(env, url, type, id, ctx) {
  const season = type === "tv" ? Math.max(1, Number(url.searchParams.get("season") || 1)) : null;
  const episode = type === "tv" ? Math.max(1, Number(url.searchParams.get("episode") || 1)) : null;
  const pl = plOf(env);
  // v2 (2026-10-11): the answers' labels changed (language as the edition, Server N as provider); a new key so no
  // phone is served a 6-hour-old answer in the old shape
  const ck = new Request(`https://lib-play.moviehouse.internal/v2/${pl}/${type}/${id}/${season || 0}/${episode || 0}`);
  let cache = null;
  try { cache = caches.default; } catch { cache = null; }
  if (cache) { const hit = await cache.match(ck); if (hit) return new Response(hit.body, { status: 200, headers: hit.headers }); }
  const t = await memo("title:" + id, TITLE_TTL_S, () => site(env, "title", { num: id }));
  if (!t?.item) return json({ error: "not_found" }, 404);
  const p = await memo(`play:${id}:${season || 0}`, TITLE_TTL_S, () => site(env, "play", { num: id, se: season || 0 }));
  const real = episode ? realEp(seasonRef(t.item, season), episode) : null;
  const listed = sourcesOf(p?.play?.files || [], real);
  let sources = await prove(listed);
  // The fallback (owner, 2026-10-10: "একটার সমস্যা হলে আরেকটাতো আছেই"): no direct file answered, so the
  // file host is asked once more for this episode's copies — a direct copy made since the index was
  // written, else a Drive stream — for callers that can play the latter (pl 2).
  let drive = false;
  if (!sources.length && pl === 2) {
    const more = await driveSources(p?.play?.files || [], real, ctx);
    sources = more;
    // a Drive stream or a copy made of it (the host keeps those 24 hours): any of them is kept 20 minutes, never 6 hours
    drive = more.length > 0;
  }
  sources.forEach((s, i) => { s.provider = `Server ${i + 1}${s.reason === "no-range" ? " · Drive" : ""}`; });
  const body = {
    type, id: Number(id), season, episode, title: t.item.title, year: t.item.year ? String(t.item.year) : null,
    certification: t.item.cert || null, mature: !!t.item.mature,
    count: sources.length, working: sources.length, maybe: 0, skipped: listed.length - sources.length,
    sources, race: [], resolvedAt: Date.now(), ttlMs: PLAY_TTL_S * 1000,
    error: sources.length ? null : (listed.length ? "no_server" : (p?.play ? "no_file" : "not_found")),
  };
  // a Drive link is signed and short-lived: such an answer is kept 20 minutes, not 6 hours. An answer with nothing to
  // play is kept 5 minutes: the crawler adds files every hour, and a phone that cached "no server" for 6 hours kept
  // saying so long after the file arrived (lab, 2026-10-10: Gopal Bhar).
  // movielinkbd's links stop answering ~23 h after they were made (measured 2026-10-16); the crawler renews them from
  // 14 h on, so its answers are kept 2 hours, never 6: a phone always starts with at least ~4 h of link left.
  const ttl = !sources.length ? EMPTY_TTL_S : drive ? DRIVE_TTL_S : Number(id) > MLBD_BASE ? MLBD_PLAY_TTL_S : PLAY_TTL_S;
  body.ttlMs = ttl * 1000;
  const res = json(body, 200, { "cache-control": `public, max-age=${ttl}` });
  if (cache && sources.length) { const put = cache.put(ck, res.clone()); if (ctx) ctx.waitUntil(put); else await put.catch(() => {}); }
  return res;
}

/** The English SRT the source attached to this film's / episode's file, as the app's subtitle list. */
export async function routeLibSubtitles(env, url, type, id, toVtt) {
  const season = type === "tv" ? Math.max(1, Number(url.searchParams.get("season") || 1)) : 0;
  const episode = type === "tv" ? Math.max(1, Number(url.searchParams.get("episode") || 1)) : 0;
  const p = await memo(`play:${id}:${season}`, TITLE_TTL_S, () => site(env, "play", { num: id, se: season })).catch(() => null);
  const ti = episode ? await memo("title:" + id, TITLE_TTL_S, () => site(env, "title", { num: id })).catch(() => null) : null;
  const ep = episode ? realEp(seasonRef(ti?.item, season), episode) : 0;
  const seen = new Set();
  const out = [];
  for (const f of p?.play?.files || []) {
    if (!f.subUrl || seen.has(f.subUrl)) continue;
    if (ep && f.epFrom != null && !(Number(f.epFrom) <= ep && ep <= Number(f.epTo ?? f.epFrom))) continue;
    seen.add(f.subUrl);
    out.push({ language: "English", label: `English · ${f.quality ? f.quality + "p" : "file"} copy`, hearingImpaired: false, url: toVtt(f.subUrl), src: f.subUrl });
  }
  return json({ type, id: Number(id), count: out.length, subtitles: out }, 200, { "cache-control": "public, max-age=3600" });
}