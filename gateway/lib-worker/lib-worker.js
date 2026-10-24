// MovieHouse Library worker (`mh-lib`, Cloudflare account 3, D1 `moviehouse-lib`) — 2026-10-09.
// =============================================================================
// The app's second source, kept in our own database: the crawler (ops/lib/cinefreak.py) reads the source site
// and POSTs the delta here; the gateway (gateway/lib.js on account 2) reads these routes server to server and
// turns them into the shapes the phone and the TV already decode. Once a title is in here, the source site is
// never asked again: the files are direct URLs on a public bucket, and the index is ours.
//
//   POST /ingest                              x-lib-key; {titles:[...]} from the crawler; writes only what changed
//   GET  /api/lib/search?q=&limit=            x-mh-lib-key; {items}
//   GET  /api/lib/title?num=                  {item}
//   GET  /api/lib/play?num=&se=               {play:{files:[...]}}        (0 = a film)
//   GET  /api/lib/new?limit=&lang=            {items}                     newest playable titles
//   GET  /api/lib/match?title=&type=&year=&lang=   {item|null}            the one same work, or nothing
//   GET  /api/lib/ott                         {items:[{slug,name,n,p}]}   the platforms the source names (n = indexed titles, p = playable)
//   GET  /api/lib/browse?ott=&cat=&lang=&type=&page=&limit=   {items,page,hasMore}
//   GET  /logo/<slug>.png                     public; a platform logo from lib_assets (PUT /asset/<k> with x-lib-key stores one)
//   GET  /health                              {ok, titles, files, playable (r2 + drive), r2, drive, updatedAt}
//
// Free-tier arithmetic (D1: 100k row writes/day, 5M row reads/day per account; this account holds only this):
// ingest writes a title only when its hash changed (0 rows for a re-push), files and episodes only when their
// block changed; every read goes through an index or the FTS table, never a LIKE scan over the catalog.

export const LIB_BASE = 2000000000;
export const BUILD = "mh-lib-2026-10-11-poster-search";
/*
 * playable: 1 = a direct, ranged file (R2); 2 = only a Drive copy the gateway opens at play time
 * (unseekable stream, then a permanent copy is requested); 0 = nothing that plays. Readers pass
 * `pl`: 1 (apps up to 1.2.44, which cannot play the Drive copies) or 2 (1.2.45 and later).
 */
const PL = (v) => (Number(v) === 2 ? 2 : 1);
// pl=1 keeps the equality the (playable, adult, first_seen) index walks in order; pl=2 walks
// lib_titles_seen (first_seen DESC) and filters, so a "newest first" page stops after `limit` rows
// instead of sorting the whole catalogue (D1 bills every row read).
const PLAY_SQL = (pl) => (PL(pl) === 2 ? "+playable BETWEEN 1 AND 2" : "playable=1");

const json = (data, status = 200, extra = {}) =>
  new Response(JSON.stringify(data), { status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "private, no-store", ...extra } });
const SHORT = { "cache-control": "private, max-age=300" };

const COLS = "num,slug,type,title,year,poster,overview,genres,language,country,rating,release_date,runtime,tmdb_id,imdb_id,status,cats,ott,playable,adult,first_seen,updated_at";

// ---------- shapes ----------
const splitList = (s) => (s || "").split(",").map((x) => x.trim()).filter(Boolean);
const slugOf = (s) => (s || "").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
/**
 * One platform, one name: the source writes some two ways ("prime video" beside "Amazon Prime Video" on 18 titles,
 * "Lions Gate play" beside "LionsgatePlay"), which put the same logo on the Home twice (owner, 2026-10-10).
 */
const OTT_ALIAS = new Map([["prime video", "Amazon Prime Video"], ["amazon prime", "Amazon Prime Video"], ["lions gate play", "LionsgatePlay"],
  ["daily motion", "Dailymotion"], ["voot select", "Voot"], ["hotstar", "Disney+ Hotstar"]]);
export const ottOf = (s) => [...new Set(splitList(s).map((x) => OTT_ALIAS.get(x.toLowerCase()) || x))].join(", ");

/*
 * POSTERS THE SOURCE HOSTS ITSELF (2026-10-11). 94 titles — most of them Bangla OTT (Chorki, Hoichoi, iScreen,
 * KLIKK…) — have their poster only on cinefreak.net, and that host answers 403 to the app's image loader
 * (measured: User-Agent okhttp/4.12.0 → 403, a browser's → 200). The crawler therefore used to skip it and take
 * the first TMDB image on the page, which belongs to a "related" card: 56 titles wore the "Happily Married"
 * poster. Now the crawler keeps the title's own poster and this worker hands the app a link to /img/, which
 * fetches it once as a browser would and keeps it at the edge for 30 days (no D1 read at all).
 */
const IMG_HOSTS = /^(?:[a-z0-9-]+\.)*cinefreak\.net$/;
let PUBLIC_BASE = "https://lib.moviehouse.bond";
const b64url = (s) => btoa(unescape(encodeURIComponent(s))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
const unb64url = (s) => decodeURIComponent(escape(atob(s.replace(/-/g, "+").replace(/_/g, "/"))));
export function posterOf(u) {
  if (!u) return null;
  try {
    const h = new URL(u).hostname.toLowerCase();
    return IMG_HOSTS.test(h) ? `${PUBLIC_BASE}/img/${b64url(u)}` : u;
  } catch { return null; }
}
async function servePoster(code, ctx) {
  let src;
  try { src = unb64url(code); } catch { return new Response("bad", { status: 400 }); }
  let host;
  try { host = new URL(src).hostname.toLowerCase(); } catch { return new Response("bad", { status: 400 }); }
  if (!IMG_HOSTS.test(host) || !/^https:\/\//.test(src)) return new Response("forbidden", { status: 403 });
  const cache = caches.default;
  const key = new Request(`https://img.moviehouse.internal/${code}`);
  const hit = await cache.match(key);
  if (hit) return hit;
  const r = await fetch(src, {
    headers: { "user-agent": "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36", referer: "https://cinefreak.net/", accept: "image/avif,image/webp,image/*,*/*;q=0.8" },
    cf: { cacheEverything: true, cacheTtl: 2592000 },
  });
  const ct = r.headers.get("content-type") || "";
  if (!r.ok || !ct.startsWith("image/")) return new Response("not found", { status: 404, headers: { "cache-control": "public, max-age=600" } });
  const res = new Response(r.body, { status: 200, headers: { "content-type": ct, "cache-control": "public, max-age=2592000, immutable", "access-control-allow-origin": "*" } });
  if (ctx) ctx.waitUntil(cache.put(key, res.clone())); else await cache.put(key, res.clone());
  return res;
}

export function itemOf(r, seasonList = []) {
  return {
    num: Number(r.num), slug: r.slug, type: Number(r.type), title: r.title, year: r.year || null,
    poster: posterOf(r.poster), still: null, score: r.rating || null, overview: r.overview || null,
    genres: splitList(r.genres), language: r.language || null, country: r.country || null,
    releaseDate: r.release_date || null, runtime: r.runtime || null, tmdbId: r.tmdb_id || null, imdbId: r.imdb_id || null,
    status: r.status || null, cats: splitList(r.cats), ott: splitList(r.ott),
    corner: r.ott ? splitList(r.ott)[0] : (r.language || null),
    adult: !!r.adult, mature: false, unrated: false, cert: null, playable: !!r.playable,
    firstSeen: Number(r.first_seen || 0), seasonList,
  };
}

export const normTitle = (s) => (s || "").toLowerCase().normalize("NFKD").replace(/[\u0300-\u036f]/g, "").replace(/&/g, "and").replace(/[^a-z0-9]+/g, " ").trim();
export function sameLang(a, b) {
  const alias = (s) => { s = (s || "").toLowerCase().replace(/[^a-z]/g, ""); return s.startsWith("bang") || s.startsWith("beng") ? "bn" : s.startsWith("hind") ? "hi" : s.startsWith("eng") ? "en" : s.startsWith("tam") ? "ta" : s.startsWith("tel") ? "te" : s.startsWith("kor") ? "ko" : s; };
  return alias(a) === alias(b);
}
/** FTS5 query from free text: every word as a prefix, joined by AND (then OR when AND finds nothing). */
export function ftsQuery(q, join = "AND") {
  const words = normTitle(q).split(" ").filter((w) => w.length >= 1).slice(0, 8);
  if (!words.length) return null;
  return words.map((w) => `"${w}"*`).join(` ${join} `);
}

// ---------- reads ----------
/**
 * A series' seasons as the files have them (2026-10-10: "Gopal Bhar" lists six episodes in season 1 on its page
 * while its files are season 13, episodes 1279-1284 — the page opened on S1 E1 and found nothing). `eps` is
 * every episode number a playable file covers, ascending; the gateway numbers them 1..n for the app and maps
 * back when one is played. A series with no playable file yet falls back to the page's own episode list.
 */
async function seasonsOf(db, num) {
  const f = await db.prepare("SELECT season se, ep_from a, ep_to b FROM lib_files WHERE num=? AND season IS NOT NULL AND host IN ('r2','gu')").bind(num).all();
  const by = new Map();
  for (const x of f.results || []) {
    const se = Number(x.se); const a = Number(x.a); const b = Number(x.b ?? x.a);
    if (!(a > 0)) continue;
    const set = by.get(se) || new Set();
    for (let e = a; e <= Math.min(b, a + 400); e++) set.add(e);
    by.set(se, set);
  }
  if (by.size) return [...by.entries()].sort((x, y) => x[0] - y[0]).map(([se, set]) => { const eps = [...set].sort((x, y) => x - y).slice(0, 3000); return { se, maxEp: eps.length, eps }; });
  const r = await db.prepare("SELECT season se, MAX(ep) maxEp FROM lib_episodes WHERE num=? GROUP BY season ORDER BY season").bind(num).all();
  return (r.results || []).map((x) => ({ se: Number(x.se), maxEp: Number(x.maxEp) }));
}

/** Similarity of two words, 0..1 (1 - edit distance / longer length). */
export function wordSim(a, b) {
  if (a === b) return 1;
  const m = a.length, n = b.length;
  if (!m || !n) return 0;
  let prev = Array.from({ length: n + 1 }, (_, j) => j);
  for (let i = 1; i <= m; i++) {
    const cur = [i];
    for (let j = 1; j <= n; j++) cur[j] = Math.min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1));
    prev = cur;
  }
  return 1 - prev[n] / Math.max(m, n);
}
/** How well a typed word fits a title: its best word, a prefix of it counting as a full fit. */
const fitOf = (w, titleWords) => Math.max(0, ...titleWords.map((t) => (t.startsWith(w) ? 1 : wordSim(w, t.slice(0, Math.max(w.length, t.length))))));

/*
 * SEARCH (owner, 2026-10-10: "Plartform এর গুলোও কি সার্চেও পাওয়া যাবে তো"). Three passes, each only when the one
 * before found nothing, so a plain search costs exactly what it did:
 *   1. every word as a prefix (AND) — "sapta" → Saptadingar Guptodhon;
 *   2. any SIGNIFICANT word (3+ letters, not a bare number) — it used to be ANY word (OR), so "Jinn 3" (not yet
 *      playable) answered 30 unrelated titles that merely had a "3" in them; now a title must carry every
 *      significant word, and only the short or numeric ones may be missing;
 *   3. a spelling pass for Bangla names written in English several ways ("Saptadinger" / "Saptadingar",
 *      "Opekkha" / "Opekkhay"): each long word cut to its first 60% as a prefix, then every typed word must be
 *      at least 72% like a word of the title.
 */
export async function libSearch(db, q, limit = 30, family = false, pl = 1, adultOk = false) {
  const needle = (q || "").trim();
  if (needle.length < 2) return [];
  // THE SERVER, NOT THE SCREEN, DECIDES WHO SEES 18+ (owner, 2026-10-24)
  // "Adult কন্টেন্ট ইউজার চালু না করলেও সার্চ থেকে শুরু করে যেকোনো যায়গায় দেখাবে না".
  // Family Mode is one lock; the other is the app's own 18+ consent (all three locks open —
  // see Settings.adultOnHome). The app carries that consent as adult=1, and EVERY other
  // caller — an old build, a bot, a stray URL — lands on the same default: adult=0 rows only.
  // The shelves (new/browse/ott/more/match) have always walked this way; only search used to
  // show an adult title to whoever typed a word of its name.
  const fam = (family || !adultOk) ? " AND adult=0" : "";
  const prefix = `${normTitle(needle)}%`;
  const words = normTitle(needle).split(" ").filter(Boolean).slice(0, 8);
  if (!words.length) return [];
  const run = async (match, n) => {
    const r = await db.prepare(
      `SELECT ${COLS} FROM lib_titles WHERE num IN (SELECT rowid FROM lib_fts WHERE lib_fts MATCH ?) AND ${PLAY_SQL(pl)}${fam} ORDER BY (lower(title) LIKE ?) DESC, (playable=1) DESC, first_seen DESC LIMIT ?`,
    ).bind(match, prefix, n).all();
    return r.results || [];
  };
  let rows = await run(ftsQuery(needle, "AND"), limit);
  if (rows.length) return rows.map((x) => itemOf(x));
  const sig = words.filter((w) => w.length >= 3 && !/^\d+$/.test(w));
  if (sig.length && words.length > 1) {
    rows = await run(sig.map((w) => `"${w}"*`).join(" OR "), 200);
    const need = sig.length;   // every significant word: only the short and numeric ones may be missing
    rows = rows.filter((r) => { const tw = normTitle(r.title).split(" "); return sig.filter((w) => tw.some((t) => t.startsWith(w))).length >= need; });
    if (rows.length) return rows.slice(0, limit).map((x) => itemOf(x));
  }
  const fuzzy = sig.length ? sig : words.filter((w) => w.length >= 3);
  if (!fuzzy.some((w) => w.length >= 5)) return [];
  const cut = fuzzy.map((w) => (w.length >= 5 ? w.slice(0, Math.max(4, Math.floor(w.length * 0.6))) : w));
  rows = await run(cut.map((w) => `"${w}"*`).join(" AND "), 200);
  const scored = rows.map((r) => {
    const tw = normTitle(r.title).split(" ");
    return { r, s: Math.min(...fuzzy.map((w) => fitOf(w, tw))) };
  }).filter((x) => x.s >= 0.72).sort((a, b) => b.s - a.s);
  return scored.slice(0, limit).map((x) => itemOf(x.r));
}

export async function libTitle(db, num) {
  const r = await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE num=?`).bind(num).first();
  if (!r) return null;
  const seasons = Number(r.type) === 2 ? await seasonsOf(db, num) : [];
  const item = itemOf(r, seasons);
  if (Number(r.type) === 2) {
    const eps = await db.prepare("SELECT season, ep, name, aired, runtime FROM lib_episodes WHERE num=? ORDER BY season, ep").bind(num).all();
    item.episodes = (eps.results || []).map((e) => ({ se: Number(e.season), ep: Number(e.ep), name: e.name || null, aired: e.aired || null, runtime: e.runtime || null }));
  }
  return item;
}

export async function libPlay(db, num, se) {
  const t = await db.prepare("SELECT num, type, title, year, language FROM lib_titles WHERE num=?").bind(num).first();
  if (!t) return null;
  const r = Number(t.type) === 2
    ? await db.prepare("SELECT * FROM lib_files WHERE num=? AND season=? ORDER BY ep_from, quality").bind(num, se || 1).all()
    : await db.prepare("SELECT * FROM lib_files WHERE num=? AND season IS NULL ORDER BY quality").bind(num).all();
  const files = (r.results || []).map((f) => ({
    fid: f.fid, season: f.season == null ? null : Number(f.season), epFrom: f.ep_from == null ? null : Number(f.ep_from), epTo: f.ep_to == null ? null : Number(f.ep_to),
    quality: f.quality || null, hevc: !!f.hevc, sizeMb: f.size_mb || null, bytes: f.bytes || null, label: f.label || null, lang: f.lang || null,
    host: f.host || null, url: f.url || null, subUrl: f.sub_url || null, startMs: Number(f.start_ms || 0),
  }));
  return { num: Number(t.num), type: Number(t.type), title: t.title, year: t.year, language: t.language, season: Number(t.type) === 2 ? (se || 1) : 0, files };
}

export async function libNew(db, limit = 24, lang = "", pl = 1) {
  const where = lang ? " AND language LIKE ?" : "";
  const args = lang ? [`${lang}%`, limit] : [limit];
  const r = await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE ${PLAY_SQL(pl)} AND adult=0${where} ORDER BY first_seen DESC LIMIT ?`).bind(...args).all();
  return (r.results || []).map((x) => itemOf(x));
}

export async function libMatch(db, title, type, year, lang, pl = 1) {
  const want = normTitle(title);
  if (!want) return null;
  const cands = (await libSearch(db, title, 20, false, pl)).filter((c) => c.type === type && c.playable && normTitle(c.title) === want);
  const byYear = cands.filter((c) => !year || !c.year || Math.abs(Number(c.year) - Number(year)) <= 1);
  const byLang = lang ? byYear.filter((c) => !c.language || sameLang(c.language.split(/[&,(]/)[0], lang)) : byYear;
  return byLang.length === 1 ? byLang[0] : null;
}

/**
 * The platforms the source names, for the Home logo row: only titles that play count, and a platform
 * with none is left out (owner, 2026-10-10: show only the platforms that have videos, so no logo opens
 * on an empty page). `n` and `p` are the same playable count (`p` kept for older readers).
 */
export async function libOtt(db, pl = 1) {
  const r = await db.prepare(`SELECT ott FROM lib_titles WHERE ${PLAY_SQL(pl)} AND adult=0 AND ott IS NOT NULL AND ott<>''`).all();
  const count = new Map();
  for (const row of r.results || []) for (const name of splitList(row.ott)) count.set(name, (count.get(name) || 0) + 1);
  return [...count.entries()].map(([name, n]) => ({ slug: slugOf(name), name, n, p: n })).sort((a, b) => b.n - a.n || a.name.localeCompare(b.name));
}

/**
 * "For you" under a Library title: other playable titles of the same kind and language, most shared
 * genres first, newest among equals. Never the title itself.
 */
export async function libMore(db, num, pl = 1, limit = 20) {
  const t = await db.prepare("SELECT num, type, genres, language, cats, ott FROM lib_titles WHERE num=?").bind(num).first();
  if (!t) return [];
  const genres = splitList(t.genres).slice(0, 4);
  const lang = (splitList((t.language || "").replace(/[&(]/g, ","))[0] || "").slice(0, 20);
  const where = [`${PLAY_SQL(pl)}`, "adult=0", "num<>?", "type=?"];
  const args = [num, Number(t.type)];
  if (lang) { where.push("language LIKE ?"); args.push(`%${lang}%`); }
  if (genres.length) { where.push("(" + genres.map(() => "genres LIKE ?").join(" OR ") + ")"); args.push(...genres.map((g) => `%${g}%`)); }
  let rows = (await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE ${where.join(" AND ")} ORDER BY first_seen DESC LIMIT 80`).bind(...args).all()).results || [];
  if (rows.length < 6 && lang) {
    // a rare language: the same kind and language, any genre
    const more = (await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE ${PLAY_SQL(pl)} AND adult=0 AND num<>? AND type=? AND language LIKE ? ORDER BY first_seen DESC LIMIT 40`).bind(num, Number(t.type), `%${lang}%`).all()).results || [];
    const seen = new Set(rows.map((r) => r.num));
    rows = rows.concat(more.filter((r) => !seen.has(r.num)));
  }
  const want = new Set(genres.map((g) => g.toLowerCase()));
  const shared = (r) => splitList(r.genres).filter((g) => want.has(g.toLowerCase())).length;
  rows.sort((a, b) => shared(b) - shared(a) || Number(b.first_seen || 0) - Number(a.first_seen || 0));
  return rows.slice(0, limit).map((x) => itemOf(x));
}

export async function libBrowse(db, { ott, cat, lang, type, page = 1, limit = 30, pl = 1 }) {
  const where = [PLAY_SQL(pl), "adult=0"];
  const args = [];
  if (ott) { where.push("(',' || lower(replace(ott, ', ', ',')) || ',') LIKE ?"); args.push(`%,${ott.toLowerCase().replace(/-/g, " ")},%`); }
  if (cat) { where.push("(',' || lower(cats) || ',') LIKE ?"); args.push(`%,${cat.toLowerCase().replace(/-/g, " ")},%`); }
  if (lang) { where.push("language LIKE ?"); args.push(`${lang}%`); }
  if (type) { where.push("type=?"); args.push(type === "tv" || type === "2" ? 2 : 1); }
  const off = Math.max(0, (page - 1) * limit);
  const r = await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE ${where.join(" AND ")} ORDER BY first_seen DESC LIMIT ? OFFSET ?`).bind(...args, limit + 1, off).all();
  const rows = r.results || [];
  return { items: rows.slice(0, limit).map((x) => itemOf(x)), page, hasMore: rows.length > limit };
}

// ---------- ingest ----------
const blockHash = async (v) => {
  const buf = await crypto.subtle.digest("SHA-1", new TextEncoder().encode(JSON.stringify(v)));
  return [...new Uint8Array(buf)].slice(0, 8).map((b) => b.toString(16).padStart(2, "0")).join("");
};
const isAdult = (t) => /(^|,)\s*adult\s*(,|$)/i.test(t.cats || "") || /(^|,)\s*adult\s*(,|$)/i.test(t.badges || "");

/** One crawler title into the tables. Returns rows written (0 when nothing changed). */
export async function ingestTitle(db, t, now) {
  const num = Number(t.num);
  if (!(num > LIB_BASE) || !t.slug || !t.title) return { written: 0, skipped: "bad" };
  const files = (t.files || []).map((f) => ({
    fid: String(f.fid), season: f.season ?? null, ep_from: f.ep_from ?? null, ep_to: f.ep_to ?? null, quality: f.quality ?? null, hevc: f.hevc ? 1 : 0,
    size_mb: f.size_mb ?? null, label: f.label || null, lang: f.lang || null, host: f.host || null, url: f.url || null, sub_url: f.sub_url || null, bytes: f.bytes ?? null,
    // where the film begins when the file opens with the uploader's spoken advert (crawler-measured), else 0
    start_ms: Number(f.start_ms) > 0 && Number(f.start_ms) <= 15000 ? Math.round(Number(f.start_ms)) : 0,
  }));
  const episodes = (t.episodes || []).map((e) => ({ season: Number(e.season), ep: Number(e.ep), name: e.name || null, aired: e.aired || null, runtime: e.runtime ?? null, lang: e.lang || null }));
  const playable = files.some((f) => f.host === "r2" && f.url) ? 1 : files.some((f) => f.host === "gu") ? 2 : 0;
  const cats = [...new Set([...splitList(t.badges).filter((b) => !/^(web-?dl|bluray|webrip|hdrip|hdtv|cam|dvdrip|hdts|pre-?dvd|brrip)$/i.test(b)), ...splitList(t.cats)])].join(",");
  const fh = await blockHash(files);
  const eh = await blockHash(episodes);
  const hash = `${t.hash || ""}:${fh}:${eh}`;
  const old = await db.prepare("SELECT hash, first_seen FROM lib_titles WHERE num=?").bind(num).first();
  if (old && old.hash === hash) return { written: 0, skipped: "same" };
  const stmts = [];
  stmts.push(db.prepare(
    "INSERT INTO lib_titles(num,slug,type,title,year,poster,overview,genres,language,country,rating,release_date,runtime,tmdb_id,imdb_id,status,cats,ott,published,modified,hash,files_n,playable,adult,first_seen,updated_at) " +
    "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(num) DO UPDATE SET slug=excluded.slug, type=excluded.type, title=excluded.title, year=excluded.year, poster=excluded.poster, " +
    "overview=excluded.overview, genres=excluded.genres, language=excluded.language, country=excluded.country, rating=excluded.rating, release_date=excluded.release_date, runtime=excluded.runtime, " +
    "tmdb_id=excluded.tmdb_id, imdb_id=excluded.imdb_id, status=excluded.status, cats=excluded.cats, ott=excluded.ott, published=excluded.published, modified=excluded.modified, hash=excluded.hash, " +
    "files_n=excluded.files_n, playable=excluded.playable, adult=excluded.adult, updated_at=excluded.updated_at",
  ).bind(num, t.slug, t.type === "tv" || t.type === 2 ? 2 : 1, t.title, t.year ?? null, t.poster || null, t.overview || null, t.genres || null, t.language || null, t.country || null,
    t.rating ?? null, t.releaseDate || null, t.runtime ?? null, t.tmdbId ?? null, t.imdbId || null, t.status || null, cats || null, ottOf(t.ott) || null, t.published || null, t.modified || null,
    hash, files.length, playable, isAdult(t) ? 1 : 0, old ? old.first_seen : (t.published ? Math.floor(Date.parse(t.published) / 1000) || now : now), now));
  let written = 1;
  const oldParts = (old?.hash || "::").split(":");
  if (!old || oldParts[1] !== fh) {
    // files: only the rows that differ
    const cur = new Map();
    for (const r of (await db.prepare("SELECT fid, season, ep_from, ep_to, quality, hevc, size_mb, label, lang, host, url, sub_url, bytes, start_ms FROM lib_files WHERE num=?").bind(num).all()).results || []) cur.set(r.fid, r);
    const keep = new Set(files.map((f) => f.fid));
    for (const fid of cur.keys()) if (!keep.has(fid)) { stmts.push(db.prepare("DELETE FROM lib_files WHERE fid=?").bind(fid)); written += 1; }
    for (const f of files) {
      const c = cur.get(f.fid);
      const same = c && ["season", "ep_from", "ep_to", "quality", "hevc", "size_mb", "label", "lang", "host", "url", "sub_url", "bytes"].every((k) => (c[k] ?? null) === (f[k] ?? null)) && Number(c.start_ms || 0) === f.start_ms;
      if (same) continue;
      stmts.push(db.prepare(
        "INSERT INTO lib_files(fid,num,season,ep_from,ep_to,quality,hevc,size_mb,label,lang,host,url,sub_url,bytes,start_ms) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(fid) DO UPDATE SET num=excluded.num, season=excluded.season, ep_from=excluded.ep_from, ep_to=excluded.ep_to, quality=excluded.quality, hevc=excluded.hevc, size_mb=excluded.size_mb, label=excluded.label, lang=excluded.lang, host=excluded.host, url=excluded.url, sub_url=excluded.sub_url, bytes=excluded.bytes, start_ms=excluded.start_ms",
      ).bind(f.fid, num, f.season, f.ep_from, f.ep_to, f.quality, f.hevc, f.size_mb, f.label, f.lang, f.host, f.url, f.sub_url, f.bytes, f.start_ms));
      written += 1;
    }
  }
  if (!old || oldParts[2] !== eh) {
    const cur = new Map();
    for (const r of (await db.prepare("SELECT season, ep, name, aired, runtime, lang FROM lib_episodes WHERE num=?").bind(num).all()).results || []) cur.set(`${r.season}:${r.ep}`, r);
    const keep = new Set(episodes.map((e) => `${e.season}:${e.ep}`));
    for (const [k, r] of cur) if (!keep.has(k)) { stmts.push(db.prepare("DELETE FROM lib_episodes WHERE num=? AND season=? AND ep=?").bind(num, r.season, r.ep)); written += 1; }
    for (const e of episodes) {
      const c = cur.get(`${e.season}:${e.ep}`);
      if (c && ["name", "aired", "runtime", "lang"].every((k) => (c[k] ?? null) === (e[k] ?? null))) continue;
      stmts.push(db.prepare("INSERT INTO lib_episodes(num,season,ep,name,aired,runtime,lang) VALUES(?,?,?,?,?,?,?) ON CONFLICT(num,season,ep) DO UPDATE SET name=excluded.name, aired=excluded.aired, runtime=excluded.runtime, lang=excluded.lang").bind(num, e.season, e.ep, e.name, e.aired, e.runtime, e.lang));
      written += 1;
    }
  }
  await db.batch(stmts);
  return { written };
}

async function ingest(env, request) {
  const key = request.headers.get("x-lib-key") || "";
  if (!env.INGEST_KEY || key !== env.INGEST_KEY) return json({ error: "forbidden" }, 403);
  let body;
  try { body = await request.json(); } catch { return json({ error: "bad_json" }, 400); }
  const titles = Array.isArray(body?.titles) ? body.titles : [];
  if (titles.length > 100) return json({ error: "too_many" }, 413);
  const now = Math.floor(Date.now() / 1000);
  let written = 0, changed = 0, skipped = 0;
  const errors = [];
  for (const t of titles) {
    try {
      const r = await ingestTitle(env.LIB, t, now);
      written += r.written;
      if (r.written) changed += 1; else skipped += 1;
    } catch (e) {
      errors.push({ slug: t?.slug, error: String(e?.message || e).slice(0, 200) });
    }
  }
  if (changed) await env.LIB.prepare("INSERT INTO lib_meta(k,v) VALUES('updated_at',?) ON CONFLICT(k) DO UPDATE SET v=excluded.v").bind(String(now)).run();
  return json({ ok: errors.length === 0, titles: titles.length, changed, skipped, written, errors });
}

// ---------- router ----------
export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const p = url.pathname.replace(/\/+$/, "") || "/";
    if (env.PUBLIC_BASE) PUBLIC_BASE = env.PUBLIC_BASE;
    if (request.method === "OPTIONS") return new Response(null, { status: 204 });
    if (p.startsWith("/img/") && request.method === "GET") return servePoster(p.slice(5), ctx);
    if (p === "/health") {
      const t = await env.LIB.prepare("SELECT COUNT(*) n, SUM(playable=1) p, SUM(playable=2) d FROM lib_titles").first();
      const f = await env.LIB.prepare("SELECT COUNT(*) n FROM lib_files").first();
      const u = await env.LIB.prepare("SELECT v FROM lib_meta WHERE k='updated_at'").first();
      return json({ ok: true, build: BUILD, titles: Number(t?.n || 0), playable: Number(t?.p || 0) + Number(t?.d || 0), r2: Number(t?.p || 0), drive: Number(t?.d || 0), files: Number(f?.n || 0), updatedAt: Number(u?.v || 0) }, 200, { "cache-control": "public, max-age=60" });
    }
    if (p === "/ingest") {
      if (request.method !== "POST") return json({ error: "method" }, 405);
      return ingest(env, request);
    }
    if (p.startsWith("/logo/")) {
      const k = "logo/" + p.slice(6).replace(/[^a-z0-9.-]/g, "");
      const r = await env.LIB.prepare("SELECT mime, b64 FROM lib_assets WHERE k=?").bind(k).first();
      if (!r) return new Response("not found", { status: 404, headers: { "cache-control": "public, max-age=300" } });
      const bytes = Uint8Array.from(atob(r.b64), (c) => c.charCodeAt(0));
      return new Response(bytes, { status: 200, headers: { "content-type": r.mime, "cache-control": "public, max-age=86400", "access-control-allow-origin": "*" } });
    }
    if (p.startsWith("/asset/")) {
      if (request.method !== "PUT") return json({ error: "method" }, 405);
      if (!env.INGEST_KEY || (request.headers.get("x-lib-key") || "") !== env.INGEST_KEY) return json({ error: "forbidden" }, 403);
      const k = p.slice(7).replace(/[^a-z0-9./-]/g, "");
      const mime = request.headers.get("content-type") || "application/octet-stream";
      const buf = new Uint8Array(await request.arrayBuffer());
      if (!k || buf.length === 0 || buf.length > 200000) return json({ error: "bad_asset" }, 400);
      let b64 = ""; for (let i = 0; i < buf.length; i += 0x8000) b64 += String.fromCharCode.apply(null, buf.subarray(i, i + 0x8000));
      await env.LIB.prepare("INSERT INTO lib_assets(k,mime,b64,updated_at) VALUES(?,?,?,?) ON CONFLICT(k) DO UPDATE SET mime=excluded.mime, b64=excluded.b64, updated_at=excluded.updated_at").bind(k, mime, btoa(b64), Math.floor(Date.now() / 1000)).run();
      return json({ ok: true, k, bytes: buf.length });
    }
    if (!p.startsWith("/api/lib/")) return json({ error: "not_found" }, 404);
    const key = request.headers.get("x-mh-lib-key") || "";
    if (!env.LIB_KEY || key !== env.LIB_KEY) return json({ error: "forbidden" }, 403);
    const fn = p.slice("/api/lib/".length);
    const num = Number(url.searchParams.get("num") || 0);
    const limit = Math.min(60, Math.max(1, Number(url.searchParams.get("limit") || 30)));
    const db = env.LIB;
    const pl = PL(url.searchParams.get("pl"));
    try {
      if (fn === "search") {
        const q = (url.searchParams.get("q") || "").trim().slice(0, 120);
        return json({ items: q ? await libSearch(db, q, limit, url.searchParams.get("family") === "1", pl, url.searchParams.get("adult") === "1") : [] }, 200, SHORT);
      }
      if (fn === "title") {
        if (!(num >= LIB_BASE)) return json({ error: "bad_num" }, 400);
        const item = await libTitle(db, num);
        return item ? json({ item }, 200, SHORT) : json({ error: "not_found" }, 404);
      }
      if (fn === "play") {
        if (!(num >= LIB_BASE)) return json({ error: "bad_num" }, 400);
        const play = await libPlay(db, num, Math.max(0, Number(url.searchParams.get("se") || 0)));
        return play ? json({ play }, 200, SHORT) : json({ error: "not_found" }, 404);
      }
      if (fn === "new") return json({ items: await libNew(db, limit, (url.searchParams.get("lang") || "").trim().slice(0, 30), pl) }, 200, SHORT);
      if (fn === "match") {
        const title = (url.searchParams.get("title") || "").trim().slice(0, 200);
        const type = url.searchParams.get("type") === "tv" || url.searchParams.get("type") === "2" ? 2 : 1;
        const year = Number(url.searchParams.get("year") || 0) || null;
        const lang = (url.searchParams.get("lang") || "").trim().slice(0, 30) || null;
        return json({ item: title ? await libMatch(db, title, type, year, lang, pl) : null }, 200, SHORT);
      }
      if (fn === "more") {
        if (!(num >= LIB_BASE)) return json({ error: "bad_num" }, 400);
        return json({ items: await libMore(db, num, pl, Math.min(30, limit)) }, 200, SHORT);
      }
      if (fn === "ott") return json({ items: await libOtt(db, pl) }, 200, { "cache-control": "private, max-age=1800" });
      if (fn === "browse") {
        return json(await libBrowse(db, {
          ott: (url.searchParams.get("ott") || "").slice(0, 40), cat: (url.searchParams.get("cat") || "").slice(0, 40), lang: (url.searchParams.get("lang") || "").slice(0, 30),
          type: url.searchParams.get("type") || "", page: Math.max(1, Number(url.searchParams.get("page") || 1)), limit, pl,
        }), 200, SHORT);
      }
      return json({ error: "not_found" }, 404);
    } catch (e) {
      return json({ error: "lib_error", message: String(e?.message || e).slice(0, 200) }, 500);
    }
  },
};
