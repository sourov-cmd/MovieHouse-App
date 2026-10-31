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
//   GET  /api/lib/cats                        {items:[{slug,name,n}]}     the Library categories (Bangla Dubbed, Korean, ...) with counts
//   GET  /api/lib/browse?lc=&type=&page=      one category's titles (lc = a LIB_CATS slug)
//   GET  /api/lib/adult?page=&limit=          {items,page,hasMore}        the 18+ titles, for the Midnight tab only
//   GET  /logo/<slug>.png                     public; a platform logo from lib_assets (PUT /asset/<k> with x-lib-key stores one)
//   GET  /flags/titles                        x-flags-key; every title with its flag (the matcher's input)
//   POST /flags                               x-flags-key; {flags:[{num,mb,dup_of,mb_hit}]} writes only what changed
//   GET  /health                              {ok, titles, files, playable (r2 + drive), r2, drive, updatedAt}
//
// Free-tier arithmetic (D1: 100k row writes/day, 5M row reads/day per account; this account holds only this):
// ingest writes a title only when its hash changed (0 rows for a re-push), files and episodes only when their
// block changed; every read goes through an index or the FTS table, never a LIKE scan over the catalog.

export const LIB_BASE = 2000000000;
export const BUILD = "mh-lib-2026-10-31b-cf2";
/*
 * playable: 1 = a direct, ranged file (R2); 2 = only a Drive copy the gateway opens at play time
 * (unseekable stream, then a permanent copy is requested); 0 = nothing that plays. Readers pass
 * `pl`: 1 (apps up to 1.2.44, which cannot play the Drive copies) or 2 (1.2.45 and later).
 */
/* 2026-10-31 (Viktor): pl=2 also listed Drive-only titles (playable=2). The host retired the Drive door (/w/ and /x/
 * answer 404 on cinecloud.top, and the old host is behind a full Cloudflare challenge): a live sample of 8 Drive-only
 * titles played 0/8 ("no_file"). Until a Drive title can play again, every caller gets only titles with a direct file. */
const PL = (v) => 1;
// pl=1 keeps the equality the (playable, adult, first_seen) index walks in order; pl=2 walks
// lib_titles_seen (first_seen DESC) and filters, so a "newest first" page stops after `limit` rows
// instead of sorting the whole catalogue (D1 bills every row read).
const PLAY_SQL = (pl) => (PL(pl) === 2 ? "+playable BETWEEN 1 AND 2" : "playable=1");
// SEARCH READS FROM THE WORD INDEX FIRST (Viktor, 2026-10-14). With a bare "playable=1" SQLite chose the playable
// index and walked every playable title (6,112 rows read per search, measured on D1); the "+" keeps that index out,
// so the search starts from the few titles the words match (5 rows read for "weapons"). Same answers.
const SEARCH_PLAY = (pl) => (PL(pl) === 2 ? "+playable BETWEEN 1 AND 2" : "+playable=1");

const json = (data, status = 200, extra = {}) =>
  new Response(JSON.stringify(data), { status, headers: { "content-type": "application/json; charset=utf-8", "cache-control": "private, no-store", ...extra } });
const SHORT = { "cache-control": "private, max-age=300" };

const COLS = "num,slug,type,title,year,poster,overview,genres,language,country,rating,release_date,runtime,tmdb_id,imdb_id,status,cats,ott,playable,adult,first_seen,updated_at,aka";

/*
 * SHELVES SHOW ONLY WHAT MOVIEBOX DOES NOT (owner, 2026-10-12: "শুধু যেগুলো Moviebox এ নাই শুধু সেগুলোই ক্যাটাগরিগুলোতে
 * ঢুকবে … আর সার্চে অবশ্যই পাওয়া যাবে"). lib_flags (written by the matcher, see schema.sql) marks a copy MovieBox already
 * plays in the same language (mb = 1) and a weaker second copy of a Library title (dup_of). The Home shelf, the
 * platform grids, their counts and "For you" leave both out (SHELF); search leaves out only the second copies (NODUP),
 * because the phone itself merges MovieBox and Library results (LibMerge) and must still find every Library title.
 * One primary-key probe per candidate row, so a page still stops after `limit` rows.
 */
// 2026-10-14 (Viktor): a title reaches the shelves only AFTER the matcher has asked MovieBox about it (checked > 0) and
// found it missing there. Before, a title not yet asked counted as "not on MovieBox", so the ~13,000 movielinkbd posts
// would have shown on the shelves for the days the matcher needs to ask about them all. Same 1,039 / 1,726 titles today.
const SHELF = "EXISTS (SELECT 1 FROM lib_flags f WHERE f.num=lib_titles.num AND f.mb=0 AND f.dup_of IS NULL AND f.checked>0)";
const NODUP = "NOT EXISTS (SELECT 1 FROM lib_flags f WHERE f.num=lib_titles.num AND f.dup_of IS NOT NULL)";

// ---------- shapes ----------
const splitList = (s) => (s || "").split(",").map((x) => x.trim()).filter(Boolean);
const slugOf = (s) => (s || "").toLowerCase().replace(/[^a-z0-9]+/g, "-").replace(/^-|-$/g, "");
/**
 * One platform, one name: the source writes some two ways ("prime video" beside "Amazon Prime Video" on 18 titles,
 * "Lions Gate play" beside "LionsgatePlay"), which put the same logo on the Home twice (owner, 2026-10-10).
 */
// Disney+ Hotstar and JioCinema became one service, JioHotstar (2025); the source still names all three, which put
// three logos for one app on the Home (audit 2026-10-12).
const OTT_ALIAS = new Map([["prime video", "Amazon Prime Video"], ["amazon prime", "Amazon Prime Video"], ["lions gate play", "LionsgatePlay"],
  ["daily motion", "Dailymotion"], ["voot select", "Voot"], ["hotstar", "JioHotstar"], ["disney+ hotstar", "JioHotstar"], ["disney hotstar", "JioHotstar"],
  ["jiocinema", "JioHotstar"], ["jio cinema", "JioHotstar"]]);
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

/*
 * A name as a person writes it (audit 2026-10-12): 14 posts carried their whole headline as the name ("Jinn 2023 WEB-DL
 * [Bengali ] Full Movie Download | GDrive Link") and 17 an empty "()" where the year should be. Cut at the year or the
 * first release word; a name with neither is left alone.
 */
const JUNK = /\b(?:web-?dl|webrip|web-?rip|hdrip|bluray|blu-ray|brrip|dvdrip|hdtv|hdts|hdcam|camrip|480p|720p|1080p|2160p|full\s+movie|full\s+series|short\s+fi?l?im\s+download|gdrive(?:\s+link)?|watch\s+online|cinefreak)\b/i;
export function cleanTitle(t) {
  let s = String(t || "").replace(/\s*\(\s*\)\s*/g, " ").replace(/\s+/g, " ").trim();
  if (JUNK.test(s)) {
    const cut = s.search(/\s(?:\(?(?:19|20)\d{2}\)?)(?=\s|$)/);
    const j = s.search(JUNK);
    const at = cut > 0 && cut < j ? cut : j;
    if (at > 0) s = s.slice(0, at);
    s = s.replace(/^\s*18\+\s*/, "").replace(/[\s|\-–:,\[{(]+$/, "").trim();
  }
  return s || String(t || "").trim();
}

export function itemOf(r, seasonList = []) {
  return {
    num: Number(r.num), slug: r.slug, type: Number(r.type), title: r.title, aka: r.aka || null, year: r.year || null,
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
// "&" is indexed as nothing ("Ki & Ka" → ki, ka) while normTitle turns a typed "&" into "and", so "Ki & Ka" asked FTS
// for an "and" the title does not have and answered 30 unrelated "... and ..." titles (measured 2026-10-31). "and"
// is never required; a title that has it still matches on its other words.
const STOPW = new Set(["and"]);
export function ftsQuery(q, join = "AND") {
  let words = normTitle(q).split(" ").filter((w) => w.length >= 1).slice(0, 8);
  if (words.some((w) => !STOPW.has(w))) words = words.filter((w) => !STOPW.has(w));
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
async function seasonsOf(db, nums) {
  const f = await db.prepare(`SELECT num, season se, ep_from a, ep_to b FROM lib_files WHERE num IN (${nums.map(() => "?").join(",")}) AND season IS NOT NULL AND host IN ('r2','gu')`).bind(...nums).all();
  const rows = f.results || [];
  const owner = ownersOf(nums, rows);
  const by = new Map();
  for (const x of rows) {
    const se = Number(x.se); const a = Number(x.a); const b = Number(x.b ?? x.a);
    if (!(a > 0) || owner.get(se) !== Number(x.num)) continue;
    const set = by.get(se) || new Set();
    for (let e = a; e <= Math.min(b, a + 400); e++) set.add(e);
    by.set(se, set);
  }
  if (by.size) return { owner, seasons: [...by.entries()].sort((x, y) => x[0] - y[0]).map(([se, set]) => { const eps = [...set].sort((x, y) => x - y).slice(0, 3000); return { se, maxEp: eps.length, eps }; }) };
  const r = await db.prepare("SELECT season se, MAX(ep) maxEp FROM lib_episodes WHERE num=? GROUP BY season ORDER BY season").bind(nums[0]).all();
  return { owner, seasons: (r.results || []).map((x) => ({ se: Number(x.se), maxEp: Number(x.maxEp) })) };
}

/**
 * ONE CARD PER SHOW (owner, 2026-10-12: "একই টাইটেল প্রয়োজনের তুলনায় বেশিবার দেখানো হচ্ছে কি না"). The source posts a show
 * season by season, so "Game of Thrones" was four cards and "Sweet Home" three. The matcher points every other post of
 * the same show (same title, language set and TMDB id) at one main card (lib_flags.dup_of), the shelves and search
 * already leave those posts out, and here the main card lists every season any of them has. `partsOf` is the main
 * card first, then its other posts; `ownersOf` gives each season to the first of them that has files for it, so the
 * main card's own copies always win and two posts of one season never mix in one list.
 */
async function partsOf(db, num) {
  const r = await db.prepare("SELECT num FROM lib_flags WHERE dup_of=? ORDER BY num").bind(num).all();
  return [num, ...(r.results || []).map((x) => Number(x.num)).filter((n) => n !== num).slice(0, 20)];
}
export function ownersOf(nums, rows) {
  const has = new Map();
  for (const x of rows) { const se = Number(x.se ?? x.season); const set = has.get(se) || new Set(); set.add(Number(x.num)); has.set(se, set); }
  const owner = new Map();
  for (const [se, set] of has) owner.set(se, nums.find((n) => set.has(n)));
  return owner;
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
  // 18+ CONSENT IS DECIDED HERE, NOT ON THE SCREEN (owner, 2026-10-24):
  // "Adult কন্টেন্ট ইউজার চালু না করলেও সার্চ থেকে শুরু করে যেকোনো যায়গায় দেখাবে না".
  // The app sends adult=1 only when all three consent locks are open; Family Mode always
  // overrides it. Every other caller — an old build, a bot, a stray URL — gets adult rows
  // refused by default (fail closed).
  const fam = (family || !adultOk) ? " AND adult=0" : "";
  // D1 refuses a LIKE pattern over 50 bytes ("LIKE or GLOB pattern too complex": every query of 50+ letters answered
  // 500, audit 2026-10-12); the ranking only needs the start of the name.
  const prefix = `${normTitle(needle).slice(0, 40)}%`;
  const words = normTitle(needle).split(" ").filter(Boolean).slice(0, 8);
  if (!words.length) return [];
  const run = async (match, n) => {
    const r = await db.prepare(
      `SELECT ${COLS} FROM lib_titles WHERE num IN (SELECT rowid FROM lib_fts WHERE lib_fts MATCH ?) AND ${SEARCH_PLAY(pl)}${fam} AND ${NODUP} ORDER BY (lower(coalesce(aka, '')) LIKE ?) DESC,  (lower(title) LIKE ?) DESC, (playable=1) DESC, first_seen DESC LIMIT ?`,
    ).bind(match, prefix, prefix, n).all();
    return r.results || [];
  };
  let rows = await run(ftsQuery(needle, "AND"), limit);
  if (rows.length) return rows.map((x) => itemOf(x));
  const sig = words.filter((w) => w.length >= 3 && !/^\d+$/.test(w) && !STOPW.has(w));
  if (sig.length && words.length > 1) {
    rows = await run(sig.map((w) => `"${w}"*`).join(" OR "), 200);
    const need = sig.length;   // every significant word: only the short and numeric ones may be missing
    rows = rows.filter((r) => { const tw = normTitle(`${r.title} ${r.aka || ""}`).split(" "); return sig.filter((w) => tw.some((t) => t.startsWith(w))).length >= need; });
    if (rows.length) return rows.slice(0, limit).map((x) => itemOf(x));
  }
  const fuzzy = sig.length ? sig : words.filter((w) => w.length >= 3);
  if (!fuzzy.some((w) => w.length >= 5)) return [];
  const cut = fuzzy.map((w) => (w.length >= 5 ? w.slice(0, Math.max(4, Math.floor(w.length * 0.6))) : w));
  rows = await run(cut.map((w) => `"${w}"*`).join(" AND "), 200);
  const scored = rows.map((r) => {
    const tw = normTitle(`${r.title} ${r.aka || ""}`).split(" ");
    return { r, s: Math.min(...fuzzy.map((w) => fitOf(w, tw))) };
  }).filter((x) => x.s >= 0.72).sort((a, b) => b.s - a.s);
  return scored.slice(0, limit).map((x) => itemOf(x.r));
}

export async function libTitle(db, num) {
  const r = await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE num=?`).bind(num).first();
  if (!r) return null;
  if (Number(r.type) !== 2) return itemOf(r, []);
  const nums = await partsOf(db, num);
  const { owner, seasons } = await seasonsOf(db, nums);
  const item = itemOf(r, seasons);
  const eps = await db.prepare(`SELECT num, season, ep, name, aired, runtime FROM lib_episodes WHERE num IN (${nums.map(() => "?").join(",")}) ORDER BY season, ep`).bind(...nums).all();
  // an episode's name comes from the post whose files play that season (the main card's for a season no post has files for)
  item.episodes = (eps.results || []).filter((e) => Number(e.num) === (owner.get(Number(e.season)) ?? num))
    .map((e) => ({ se: Number(e.season), ep: Number(e.ep), name: e.name || null, aired: e.aired || null, runtime: e.runtime || null }));
  return item;
}

export async function libPlay(db, num, se) {
  const t = await db.prepare("SELECT num, type, title, year, language FROM lib_titles WHERE num=?").bind(num).first();
  if (!t) return null;
  let rows;
  if (Number(t.type) === 2) {
    const nums = await partsOf(db, num);
    const all = (await db.prepare(`SELECT * FROM lib_files WHERE num IN (${nums.map(() => "?").join(",")}) AND season=? ORDER BY ep_from, quality`).bind(...nums, se || 1).all()).results || [];
    // the same post the season list was built from (direct files first), so episode numbers and files agree
    const direct = all.filter((f) => f.host === "r2" || f.host === "gu");
    const own = ownersOf(nums, direct.length ? direct : all).get(se || 1);
    rows = all.filter((f) => Number(f.num) === own);
  } else {
    rows = (await db.prepare("SELECT * FROM lib_files WHERE num=? AND season IS NULL ORDER BY quality").bind(num).all()).results || [];
  }
  const files = rows.map((f) => ({
    fid: f.fid, season: f.season == null ? null : Number(f.season), epFrom: f.ep_from == null ? null : Number(f.ep_from), epTo: f.ep_to == null ? null : Number(f.ep_to),
    quality: f.quality || null, hevc: !!f.hevc, sizeMb: f.size_mb || null, bytes: f.bytes || null, label: f.label || null, lang: f.lang || null,
    host: f.host || null, url: f.url || null, subUrl: f.sub_url || null, startMs: Number(f.start_ms || 0),
  }));
  return { num: Number(t.num), type: Number(t.type), title: t.title, year: t.year, language: t.language, season: Number(t.type) === 2 ? (se || 1) : 0, files };
}

export async function libNew(db, limit = 24, lang = "", pl = 1) {
  const where = lang ? " AND language LIKE ?" : "";
  const args = lang ? [`${lang}%`, limit] : [limit];
  const r = await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE ${PLAY_SQL(pl)} AND adult=0${where} AND ${SHELF} ORDER BY first_seen DESC LIMIT ?`).bind(...args).all();
  return (r.results || []).map((x) => itemOf(x));
}

export async function libMatch(db, title, type, year, lang, pl = 1) {
  const want = normTitle(title);
  if (!want) return null;
  // the Library may know the work by its other name ("Nilar Baba" is MovieBox's "Deiva Thirumagal")
  const cands = (await libSearch(db, title, 20, false, pl)).filter((c) => c.type === type && c.playable && (normTitle(c.title) === want || normTitle(c.aka) === want));
  const byYear = cands.filter((c) => !year || !c.year || Math.abs(Number(c.year) - Number(year)) <= 1);
  const byLang = lang ? byYear.filter((c) => !c.language || sameLang(c.language.split(/[&,(]/)[0], lang)) : byYear;
  return byLang.length === 1 ? byLang[0] : null;
}

/**
 * The platforms the source names, for the Home logo row: only titles that play count, and a platform
 * with none is left out (owner, 2026-10-10: show only the platforms that have videos, so no logo opens
 * on an empty page). `n` and `p` are the same playable count (`p` kept for older readers).
 */
// A PLATFORM PAGE LISTS EVERY PLAYABLE LIBRARY TITLE THE SOURCE FILES UNDER IT (owner, 2026-10-15: "Plartform গুলোতে
// ফুলফিলভাবে ও সঠিকভাবে নাই"). It used SHELF, so the ~75% the matcher found on MovieBox too were missing from it: Prime
// Video showed 108 of its 761 playable titles, Netflix 72 of 516 (measured on D1). A platform page is the one place
// that answers "what is on Prime", so it keeps every title (only weaker second copies, dup_of, stay out); the Home
// shelf, the category grids and "For you" keep SHELF exactly as before. Like SHELF, a title waits until the matcher
// has asked about it (a second copy is only known then).
const PLATFORM = "EXISTS (SELECT 1 FROM lib_flags f WHERE f.num=lib_titles.num AND f.dup_of IS NULL AND f.checked>0)";

export async function libOtt(db, pl = 1) {
  /* 2026-10-31 (Viktor): this read every platform title (~21.7k D1 rows) on each call — the single biggest read on the
   * Library database. The list changes only when the crawler adds titles, so it is kept 30 min in the edge cache. */
  const ck = new Request(`https://lib-ott.moviehouse.internal/${BUILD}/${PL(pl)}`);
  let cache = null;
  try { cache = caches.default; } catch { cache = null; }
  if (cache) { const hit = await cache.match(ck).catch(() => null); if (hit) return hit.json(); }
  const out = await libOttRead(db, pl);
  if (cache) await cache.put(ck, new Response(JSON.stringify(out), { headers: { "content-type": "application/json", "cache-control": "public, max-age=1800" } })).catch(() => {});
  return out;
}
async function libOttRead(db, pl = 1) {
  const r = await db.prepare(`SELECT ott FROM lib_titles WHERE ${PLAY_SQL(pl)} AND adult=0 AND ott IS NOT NULL AND ott<>'' AND ${PLATFORM}`).all();
  const count = new Map();
  for (const row of r.results || []) for (const name of splitList(ottOf(row.ott))) count.set(name, (count.get(name) || 0) + 1);
  return [...count.entries()].map(([name, n]) => ({ slug: slugOf(name), name, n, p: n })).sort((a, b) => b.n - a.n || a.name.localeCompare(b.name));
}

/**
 * FOR YOU WITHOUT A SCAN PER TITLE (Viktor, 2026-10-14). Only ~1,000 of the ~6,100 playable titles reach the shelves
 * (MovieBox plays the rest), so the old "For you" query walked every playable title to find its 20: ~6,000 D1 rows per
 * Library title opened (measured). The shelf list (number, kind, genres, language, first seen) is read once an hour per
 * edge location and kept in the edge cache; a title page then reads its own row and its 20 picks (~21 rows).
 */
async function shelfPool(db, pl) {
  const key = new Request(`https://lib-pool.moviehouse.internal/${BUILD}/${PL(pl)}`);
  let cache = null;
  try { cache = caches.default; } catch { cache = null; }
  if (cache) { const hit = await cache.match(key).catch(() => null); if (hit) return hit.json(); }
  const r = await db.prepare(`SELECT num, type, genres, language, cats, first_seen FROM lib_titles WHERE ${PLAY_SQL(pl)} AND adult=0 AND ${SHELF} ORDER BY first_seen DESC`).all();
  const rows = r.results || [];
  if (cache) await cache.put(key, new Response(JSON.stringify(rows), { headers: { "content-type": "application/json", "cache-control": "public, max-age=3600" } })).catch(() => {});
  return rows;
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
  // the same choice the two queries below made before (newest 80 of the kind, language and a shared genre; a rare
  // language: newest 40 of the kind and language), now made on the cached shelf list instead of a D1 scan
  const has = (v, w) => (v || "").toLowerCase().includes(w.toLowerCase());
  const pool = (await shelfPool(db, pl)).filter((r) => Number(r.num) !== Number(num) && Number(r.type) === Number(t.type));
  const byLang = lang ? pool.filter((r) => has(r.language, lang)) : pool;
  let picks = (genres.length ? byLang.filter((r) => genres.some((g) => has(r.genres, g))) : byLang).slice(0, 80);
  if (picks.length < 6 && lang) {
    const seen = new Set(picks.map((r) => r.num));
    picks = picks.concat(byLang.slice(0, 40).filter((r) => !seen.has(r.num)));
  }
  const wantG = new Set(genres.map((g) => g.toLowerCase()));
  const sharedG = (r) => splitList(r.genres).filter((g) => wantG.has(g.toLowerCase())).length;
  picks.sort((a, b) => sharedG(b) - sharedG(a) || Number(b.first_seen || 0) - Number(a.first_seen || 0));
  const top = picks.slice(0, limit).map((r) => Number(r.num));
  if (!top.length) return [];
  const got = new Map(((await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE num IN (${top.map(() => "?").join(",")})`).bind(...top).all()).results || []).map((r) => [Number(r.num), r]));
  let rows = top.map((n) => got.get(n)).filter(Boolean);
  const want = new Set(genres.map((g) => g.toLowerCase()));
  const shared = (r) => splitList(r.genres).filter((g) => want.has(g.toLowerCase())).length;
  rows.sort((a, b) => shared(b) - shared(a) || Number(b.first_seen || 0) - Number(a.first_seen || 0));
  return rows.slice(0, limit).map((x) => itemOf(x));
}

// LIBRARY CATEGORIES (owner, 2026-10-31: "নতুন ক্যাটাগরি … Bengali Dubbed এরকম একই ক্যাটাগরি বারবার না নিয়ে", "আরো কিছু
// নেওয়া যায় কি না"). The sources write one language a dozen ways ("Bangla Dubbed", "Bengali Dubbed & Hindi (Dual Audio)",
// "Bangla (HQ Dubbed)", "Dual [Hindi–Bangla] Dubbed" ...), so each category is ONE rule over a title's language and the
// source's own category list, never one category per spelling. A title can sit in two (a Korean drama dubbed in Bangla
// is in both Bangla Dubbed and Korean); a category with fewer than CAT_MIN titles is not listed.
const BN = "(?:bangla|bengali)";
const DUB = /dub/i;
const has = (s, re) => re.test(s || "");
export const CAT_MIN = 6;
export const LIB_CATS = [
  { slug: "bangla-dubbed", name: "Bangla Dubbed", test: (t) => has(t.L, new RegExp(`${BN}[^|,]*dub|dub[^|,]*${BN}|(?:dual|multi)\\s*\\[[^\\]]*${BN}`, "i")) || has(t.C, /(^|,)\s*bangla dubbed/i) },
  { slug: "bangla-movies", name: "Bangla Movies", test: (t) => t.bnOrig && !t.series },
  { slug: "bangla-series", name: "Bangla Web Series", test: (t) => t.bnOrig && t.series },
  { slug: "natok", name: "Natok & Telefilm", test: (t) => has(t.C, /natok|tele\s*fi/i) },
  { slug: "hindi-dubbed", name: "Hindi Dubbed", test: (t) => has(t.L, /hindi[^|,]*dub|dub[^|,]*hindi/i) || has(t.C, /(^|,)\s*hindi dubbed/i) },
  { slug: "hindi", name: "Hindi", test: (t) => /^hindi(?:\s+org)?$/i.test(t.lang) && !has(t.C, /dub/i) },
  { slug: "dual-audio", name: "Dual Audio", test: (t) => has(t.L, /\b(?:dual|multi)\b/i) },
  { slug: "english", name: "English", test: (t) => /^english\b/i.test(t.lang) },
  { slug: "south-indian", name: "South Indian", test: (t) => has(t.L, /\b(?:tamil|telugu|malayalam|kannada)\b/i) || has(t.G, /south indian/i) },
  { slug: "korean", name: "Korean", test: (t) => has(t.L, /\bkorean\b|k-?drama/i) },
  { slug: "anime", name: "Anime", test: (t) => has(t.C, /(^|,)\s*anime\b/i) || has(t.G, /(^|,)\s*anime\b/i) },
  { slug: "chinese", name: "Chinese", test: (t) => has(t.L, /\bchinese\b|c-?drama/i) },
  { slug: "japanese", name: "Japanese", test: (t) => has(t.L, /\bjapanese\b/i) && !(has(t.C, /(^|,)\s*anime\b/i) || has(t.G, /(^|,)\s*anime\b/i)) },
  { slug: "indonesian", name: "Indonesian", test: (t) => has(t.L, /\bindonesian\b/i) },
  { slug: "turkish", name: "Turkish", test: (t) => has(t.L, /\bturkish\b/i) },
  { slug: "animation", name: "Animation", test: (t) => has(t.G, /(^|,)\s*animation\b/i) && !(has(t.C, /(^|,)\s*anime\b/i) || has(t.G, /(^|,)\s*anime\b/i)) },
];
const CAT_BY = new Map(LIB_CATS.map((c) => [c.slug, c]));
/** One pool row (num, type, language, cats, genres) in the shape the rules read. */
export function catRow(r) {
  const lang = (r.language || "").trim();
  const C = r.cats || "";
  const L = lang + " | " + C.split(",").filter((c) => !/^(?:movie|series|drama|web-series|others)$/i.test(c.trim())).join(",");
  // original Bangla audio: the language is just Bangla/Bengali (ORG, LiNE) and the source does not file it as dubbed
  // ("Bengali ORG" under "Bangla Dubbed" is an official Bangla dub of a foreign title)
  const bnOrig = new RegExp(`^${BN}(?:\\s+(?:org|line))?$`, "i").test(lang) && !DUB.test(C);
  // a series by kind, or by the source's own label (movielinkbd files a whole season as one file under "Series")
  const series = Number(r.type) === 2 || /(^|,)\s*(?:series|web-series)\s*(,|$)/i.test(C);
  return { type: Number(r.type), lang, L, C, G: r.genres || "", bnOrig, series };
}
export const catOf = (slug) => CAT_BY.get(String(slug || "").toLowerCase()) || null;
export function catCounts(pool) {
  const n = new Map();
  for (const r of pool) { const t = catRow(r); for (const c of LIB_CATS) if (c.test(t)) n.set(c.slug, (n.get(c.slug) || 0) + 1); }
  return LIB_CATS.filter((c) => (n.get(c.slug) || 0) >= CAT_MIN).map((c) => ({ slug: c.slug, name: c.name, n: n.get(c.slug) }));
}

/** The categories with their counts (same titles as the Home shelf: playable, not 18+, not on MovieBox), fixed order. */
export async function libCats(db, pl = 1) {
  return catCounts(await shelfPool(db, pl));
}
/** One category's titles, newest first, from the cached shelf list: ~`limit` D1 rows a page instead of a LIKE scan. */
async function libBrowseCat(db, c, { type, page, limit, pl }) {
  const want = type ? (type === "tv" || type === "2" ? 2 : 1) : 0;
  const all = (await shelfPool(db, pl)).filter((r) => (!want || Number(r.type) === want) && c.test(catRow(r)));
  const off = Math.max(0, (page - 1) * limit);
  const nums = all.slice(off, off + limit).map((r) => Number(r.num));
  if (!nums.length) return { items: [], page, hasMore: false, name: c.name };
  const got = new Map(((await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE num IN (${nums.map(() => "?").join(",")})`).bind(...nums).all()).results || []).map((r) => [Number(r.num), r]));
  return { items: nums.map((n) => got.get(n)).filter(Boolean).map((x) => itemOf(x)), page, hasMore: all.length > off + limit, name: c.name };
}

export async function libBrowse(db, { ott, cat, lc, lang, type, page = 1, limit = 30, pl = 1 }) {
  // a Library category (see LIB_CATS) asked by its key
  if (lc) { const c = catOf(lc); return c ? libBrowseCat(db, c, { type, page, limit, pl }) : { items: [], page, hasMore: false }; }
  // a platform page (ott, nothing else asked) is PLATFORM; a category or language grid stays SHELF
  const where = [PLAY_SQL(pl), "adult=0", ott && !cat ? PLATFORM : SHELF];
  const args = [];
  // The slug drops a '+' ("Disney+ Hotstar" -> disney-hotstar, "Paramount+" -> paramount), so the stored name drops it
  // too before the match; without this both platforms opened an empty page (owner, 2026-10-11).
  if (ott) { where.push("(',' || lower(replace(replace(replace(ott, '+ ', ' '), '+', ''), ', ', ',')) || ',') LIKE ?"); args.push(`%,${ott.toLowerCase().replace(/-/g, " ")},%`); }
  if (cat) { where.push("(',' || lower(cats) || ',') LIKE ?"); args.push(`%,${cat.toLowerCase().replace(/-/g, " ")},%`); }
  if (lang) { where.push("language LIKE ?"); args.push(`${lang}%`); }
  if (type) { where.push("type=?"); args.push(type === "tv" || type === "2" ? 2 : 1); }
  const off = Math.max(0, (page - 1) * limit);
  const r = await db.prepare(`SELECT ${COLS} FROM lib_titles WHERE ${where.join(" AND ")} ORDER BY first_seen DESC LIMIT ? OFFSET ?`).bind(...args, limit + 1, off).all();
  const rows = r.results || [];
  return { items: rows.slice(0, limit).map((x) => itemOf(x)), page, hasMore: rows.length > limit };
}

/**
 * MIDNIGHT: THE LIBRARY'S 18+ TITLES (owner, 2026-10-14: cinefreak and movielinkbd 18+ "midnight এ রাখবেন"). Every other
 * list leaves adult=1 out; this one lists only them, newest first, for the app's Midnight tab (never shown in family
 * mode; the gateway answers family=1 with nothing). A title MovieBox already plays (mb=1) or a weaker second copy
 * (dup_of) is left out like on the shelves, but a title the matcher has not asked about yet is shown: adult titles are
 * few and Midnight is their only place. Cost (measured on D1, 2026-10-15): the (playable, adult, first_seen) index,
 * 62 rows read for a page of 30 with pl=1, 101 with pl=2; the gateway keeps each page 10 min at the edge.
 */
export async function libAdult(db, { page = 1, limit = 30, pl = 1 }) {
  const lim = Math.min(30, Math.max(1, Number(limit) || 30));
  const off = Math.max(0, (Math.max(1, Number(page) || 1) - 1) * lim);
  const play = PL(pl) === 2 ? "playable IN (1,2)" : "playable=1";
  const r = await db.prepare(
    `SELECT ${COLS} FROM lib_titles WHERE ${play} AND adult=1 AND NOT EXISTS (SELECT 1 FROM lib_flags f WHERE f.num=lib_titles.num AND (f.mb=1 OR f.dup_of IS NOT NULL)) ORDER BY first_seen DESC, num DESC LIMIT ? OFFSET ?`,
  ).bind(lim + 1, off).all();
  const rows = r.results || [];
  return { items: rows.slice(0, lim).map((x) => itemOf(x)), page: Math.max(1, Number(page) || 1), hasMore: rows.length > lim };
}

// ---------- ingest ----------
const blockHash = async (v) => {
  const buf = await crypto.subtle.digest("SHA-1", new TextEncoder().encode(JSON.stringify(v)));
  return [...new Uint8Array(buf)].slice(0, 8).map((b) => b.toString(16).padStart(2, "0")).join("");
};
/* 2026-10-31 (Viktor): the sources do not always put 18+ titles under their "adult" category — "Lust Stories 2 18+",
 * "[18+] One Hundred Years of Solitude" and Erotic-genre titles reached normal shelves with adult=0 (measured on D1).
 * A title is adult when the source says so, when its name carries an 18+ mark, or when its genre is Erotic. */
const ADULT_NAME = /(?:^|[\s\[(\-|])18\s*\+|\b(?:uncut\s+adult|adult\s+(?:web\s*series|movie|short\s*film))\b/i;
const isAdult = (t) => /(^|,)\s*(?:adult|18\+)\s*(,|$)/i.test(t.cats || "") || /(^|,)\s*(?:adult|18\+)\s*(,|$)/i.test(t.badges || "")
  || ADULT_NAME.test(t.title || "") || ADULT_NAME.test(t.aka || "") || /(^|,)\s*erotic\s*(,|$)/i.test(t.genres || "");

/** One crawler title into the tables. Returns rows written (0 when nothing changed). */
export async function ingestTitle(db, t, now) {
  const num = Number(t.num);
  if (!(num > LIB_BASE) || !t.slug || !t.title) return { written: 0, skipped: "bad" };
  const title = cleanTitle(t.title);
  const aka0 = t.aka ? cleanTitle(t.aka) : null;
  const aka = aka0 && normTitle(aka0) && normTitle(aka0) !== normTitle(title) ? aka0 : null;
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
    "INSERT INTO lib_titles(num,slug,type,title,year,poster,overview,genres,language,country,rating,release_date,runtime,tmdb_id,imdb_id,status,cats,ott,published,modified,hash,files_n,playable,adult,first_seen,updated_at,aka) " +
    "VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?) ON CONFLICT(num) DO UPDATE SET slug=excluded.slug, type=excluded.type, title=excluded.title, aka=excluded.aka, year=excluded.year, poster=excluded.poster, " +
    "overview=excluded.overview, genres=excluded.genres, language=excluded.language, country=excluded.country, rating=excluded.rating, release_date=excluded.release_date, runtime=excluded.runtime, " +
    "tmdb_id=excluded.tmdb_id, imdb_id=excluded.imdb_id, status=excluded.status, cats=excluded.cats, ott=excluded.ott, published=excluded.published, modified=excluded.modified, hash=excluded.hash, " +
    "files_n=excluded.files_n, playable=excluded.playable, adult=excluded.adult, updated_at=excluded.updated_at",
  ).bind(num, t.slug, t.type === "tv" || t.type === 2 ? 2 : 1, title, t.year ?? null, t.poster || null, t.overview || null, t.genres || null, t.language || null, t.country || null,
    t.rating ?? null, t.releaseDate || null, t.runtime ?? null, t.tmdbId ?? null, t.imdbId || null, t.status || null, cats || null, ottOf(t.ott) || null, t.published || null, t.modified || null,
    hash, files.length, playable, isAdult(t) ? 1 : 0, old ? old.first_seen : (t.published ? Math.floor(Date.parse(t.published) / 1000) || now : now), now, aka));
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

// ---------- relink (Viktor, 2026-10-16) ----------
// movielinkbd's direct links (fsldownload.com/d/<token>) stop answering ~23 h after the crawler resolved them
// ("FILE DELETED", HTTP 410; measured on 160 files: every link younger than 23.1 h answered 206, every older one 410).
// The crawler renews them before then and sends only the new link here: one row per file, no title rewrite. A title
// whose every link has expired before it could be renewed is taken off the shelves (playable 0) and comes back with
// its first renewed link. Only movielinkbd titles (num > MLBD_BASE) are touched.
const MLBD_BASE = 2100000000;
export async function relink(db, body) {
  const files = (Array.isArray(body?.files) ? body.files : [])
    .filter((f) => f && typeof f.fid === "string" && /^https:\/\/fsldownload\.com\/d\/[A-Za-z0-9._-]+$/.test(f.url || ""));
  const hide = (Array.isArray(body?.hide) ? body.hide : []).map(Number).filter((n) => n > MLBD_BASE);
  let rows = 0, updated = 0, shown = 0, hidden = 0;
  const run = async (stmts) => {
    let n = 0;
    for (let i = 0; i < stmts.length; i += 100) {
      for (const r of await db.batch(stmts.slice(i, i + 100))) { n += Number(r?.meta?.changes || 0); rows += Number(r?.meta?.rows_written || 0); }
    }
    return n;
  };
  // host='dead' too (Viktor, 2026-10-31): the 410 sweep parked 20,471 expired links as host='dead'; a renewed
  // link has to bring its file back (host='r2'), or the title stays off the shelves forever (measured: the
  // 01:00 run sent 2,813 renewed links and only 11 rows changed).
  updated = await run(files.map((f) => db.prepare("UPDATE lib_files SET url=?, host='r2' WHERE fid=? AND num>? AND (host='dead' OR (host='r2' AND url IS NOT ?))").bind(f.url, f.fid, MLBD_BASE, f.url)));
  if (files.length) {
    const nums = new Set();
    for (let i = 0; i < files.length; i += 90) {
      const part = files.slice(i, i + 90);
      const r = await db.prepare(`SELECT DISTINCT num FROM lib_files WHERE fid IN (${part.map(() => "?").join(",")})`).bind(...part.map((f) => f.fid)).all();
      for (const x of r.results || []) nums.add(Number(x.num));
    }
    shown = await run([...nums].filter((n) => n > MLBD_BASE).map((n) => db.prepare(
      "UPDATE lib_titles SET playable=1 WHERE num=? AND playable=0 AND EXISTS (SELECT 1 FROM lib_files f WHERE f.num=lib_titles.num AND f.host='r2' AND f.url IS NOT NULL)").bind(n)));
  }
  hidden = await run(hide.map((n) => db.prepare("UPDATE lib_titles SET playable=0 WHERE num=? AND playable=1").bind(n)));
  return { files: files.length, updated, shown, hidden, rows_written: rows };
}

// ---------- shelf flags (the matcher) ----------
/** Every title the matcher judges, with its current flag and the seasons its files cover. One read per row. */
export async function flagTitles(db) {
  const t = await db.prepare(
    "SELECT t.num, t.type, t.title, t.aka, t.year, t.language, t.tmdb_id, t.playable, t.files_n, t.first_seen, t.adult, f.mb, f.dup_of, f.checked " +
    "FROM lib_titles t LEFT JOIN lib_flags f ON f.num=t.num",
  ).all();
  const s = await db.prepare("SELECT DISTINCT num, season FROM lib_files WHERE season IS NOT NULL AND host IN ('r2','gu')").all();
  const seasons = new Map();
  for (const r of s.results || []) { const a = seasons.get(r.num) || []; a.push(Number(r.season)); seasons.set(r.num, a); }
  return (t.results || []).map((r) => ({ ...r, seasons: (seasons.get(r.num) || []).sort((a, b) => a - b) }));
}

/** Upsert flags; a row is written only when its values differ (or `checked` moved, for a re-check). */
export async function writeFlags(db, flags) {
  const nums = flags.map((f) => Number(f.num)).filter((n) => n > LIB_BASE);
  if (!nums.length) return { written: 0 };
  const cur = new Map();
  for (let i = 0; i < nums.length; i += 90) {
    const part = nums.slice(i, i + 90);
    const r = await db.prepare(`SELECT num, mb, dup_of, mb_hit, checked FROM lib_flags WHERE num IN (${part.map(() => "?").join(",")})`).bind(...part).all();
    for (const x of r.results || []) cur.set(Number(x.num), x);
  }
  const stmts = [];
  for (const f of flags) {
    const num = Number(f.num);
    if (!(num > LIB_BASE)) continue;
    const v = { mb: f.mb ? 1 : 0, dup_of: Number(f.dup_of) > LIB_BASE ? Number(f.dup_of) : null, mb_hit: f.mb_hit ? String(f.mb_hit).slice(0, 200) : null, checked: Number(f.checked) || 0 };
    const c = cur.get(num);
    if (c && c.mb === v.mb && (c.dup_of ?? null) === v.dup_of && (c.mb_hit ?? null) === v.mb_hit && Number(c.checked) === v.checked) continue;
    stmts.push(db.prepare("INSERT INTO lib_flags(num, mb, dup_of, mb_hit, checked) VALUES(?,?,?,?,?) ON CONFLICT(num) DO UPDATE SET mb=excluded.mb, dup_of=excluded.dup_of, mb_hit=excluded.mb_hit, checked=excluded.checked")
      .bind(num, v.mb, v.dup_of, v.mb_hit, v.checked));
  }
  for (let i = 0; i < stmts.length; i += 100) await db.batch(stmts.slice(i, i + 100));
  return { written: stmts.length };
}

// ---------- router ----------
export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const p = url.pathname.replace(/\/+$/, "") || "/";
    if (env.PUBLIC_BASE) PUBLIC_BASE = env.PUBLIC_BASE;
    if (request.method === "OPTIONS") return new Response(null, { status: 204 });
    if (p.startsWith("/img/") && request.method === "GET") return servePoster(p.slice(5), ctx);
    if (p === "/health" && url.searchParams.get("detail") === "1") {
      // 2026-10-31 (Viktor): per-source health for the admin panel's Sources page. Public numbers only;
      // edge-cached 5 minutes so the panel never costs more than ~300 D1 reads/hour however often it is opened.
      const cache = caches.default;
      const ck = new Request("https://lib-health.internal/detail");
      const hit = await cache.match(ck);
      if (hit) return hit;
      const day = Math.floor(Date.now() / 1000) - 86400;
      const rows = (await env.LIB.prepare(
        `SELECT CASE WHEN slug LIKE 'mlbd-%' THEN 'movielinkbd' ELSE 'cinefreak' END src,
                COUNT(*) n, SUM(playable=1) p, SUM(playable=2) d, SUM(playable=0) dead, SUM(adult=1) adult,
                MAX(first_seen) newest, MAX(updated_at) touched, SUM(first_seen > ?) new24h, SUM(updated_at > ?) upd24h
           FROM lib_titles GROUP BY src`).bind(day, day).all()).results || [];
      const hosts = (await env.LIB.prepare("SELECT COALESCE(host,'none') host, COUNT(*) n FROM lib_files GROUP BY host ORDER BY n DESC LIMIT 12").all()).results || [];
      const u = await env.LIB.prepare("SELECT v FROM lib_meta WHERE k='updated_at'").first();
      const sources = rows.map((r) => ({ name: r.src, titles: Number(r.n || 0), playable: Number(r.p || 0), hidden: Number(r.d || 0),
        dead: Number(r.dead || 0), adult: Number(r.adult || 0), newestAt: Number(r.newest || 0), touchedAt: Number(r.touched || 0),
        new24h: Number(r.new24h || 0), updated24h: Number(r.upd24h || 0) }));
      const res = json({ ok: true, build: BUILD, updatedAt: Number(u?.v || 0), sources, hosts: hosts.map((h) => ({ host: h.host, files: Number(h.n || 0) })), at: Math.floor(Date.now() / 1000) },
        200, { "cache-control": "public, max-age=300" });
      ctx.waitUntil(cache.put(ck, res.clone()));
      return res;
    }
    if (p === "/health") {
      const t = await env.LIB.prepare("SELECT COUNT(*) n, SUM(playable=1) p, SUM(playable=2) d FROM lib_titles").first();
      const f = await env.LIB.prepare("SELECT COUNT(*) n FROM lib_files").first();
      const u = await env.LIB.prepare("SELECT v FROM lib_meta WHERE k='updated_at'").first();
      return json({ ok: true, build: BUILD, titles: Number(t?.n || 0), playable: Number(t?.p || 0) + Number(t?.d || 0), r2: Number(t?.p || 0), drive: Number(t?.d || 0), files: Number(f?.n || 0), updatedAt: Number(u?.v || 0) }, 200, { "cache-control": "public, max-age=60" });
    }
    if (p === "/flags/titles" || p === "/flags") {
      if (!env.FLAGS_KEY || (request.headers.get("x-flags-key") || "") !== env.FLAGS_KEY) return json({ error: "forbidden" }, 403);
      if (p === "/flags/titles" && request.method === "GET") return json({ items: await flagTitles(env.LIB) });
      if (p === "/flags" && request.method === "POST") {
        let body;
        try { body = await request.json(); } catch { return json({ error: "bad_json" }, 400); }
        const flags = Array.isArray(body?.flags) ? body.flags : [];
        if (flags.length > 2000) return json({ error: "too_many" }, 413);
        return json({ ok: true, ...(await writeFlags(env.LIB, flags)) });
      }
      return json({ error: "method" }, 405);
    }
    if (p === "/relink") {
      if (request.method !== "POST") return json({ error: "method" }, 405);
      if (!env.INGEST_KEY || (request.headers.get("x-lib-key") || "") !== env.INGEST_KEY) return json({ error: "forbidden" }, 403);
      let body;
      try { body = await request.json(); } catch { return json({ error: "bad_json" }, 400); }
      if ((body?.files?.length || 0) > 500 || (body?.hide?.length || 0) > 2000) return json({ error: "too_many" }, 413);
      return json({ ok: true, ...(await relink(env.LIB, body)) });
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
      if (fn === "cats") return json({ items: await libCats(db, pl) }, 200, { "cache-control": "private, max-age=1800" });
      if (fn === "browse") {
        return json(await libBrowse(db, {
          ott: (url.searchParams.get("ott") || "").slice(0, 40), lc: (url.searchParams.get("lc") || "").slice(0, 40), cat: (url.searchParams.get("cat") || "").slice(0, 40), lang: (url.searchParams.get("lang") || "").slice(0, 30),
          type: url.searchParams.get("type") || "", page: Math.max(1, Number(url.searchParams.get("page") || 1)), limit, pl,
        }), 200, SHORT);
      }
      if (fn === "adult") return json(await libAdult(db, { page: Math.max(1, Number(url.searchParams.get("page") || 1)), limit, pl }), 200, SHORT);
      return json({ error: "not_found" }, 404);
    } catch (e) {
      return json({ error: "lib_error", message: String(e?.message || e).slice(0, 200) }, 500);
    }
  },
};