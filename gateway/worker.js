// MovieHouse API Gateway  ·  api.sourovstore.dev
import MB_ADULT_SNAPSHOT from "./mb_adult_snapshot.js";
import { isLibId, routeLibSearch, routeLibNew, routeLibMatch, routeLibOtt, routeLibCats, routeLibBrowse, routeLibAdult, routeLibMore, routeLibTitle, routeLibSeason, routeLibPlay, routeLibSubtitles, routeLibCopy } from "./lib.js";
// Everything served here is real TMDB data. Nothing is invented, estimated or filled in.
const TMDB = "https://api.themoviedb.org/3";
const IMG = "https://image.tmdb.org/t/p";
// Resolver hosts are tried in order and a dead one is skipped automatically, with the
// verdict cached for a minute. Adding or removing a host is a one line Worker deploy that
// reaches every user at once, with no app update. See docs/RESOLVER-INDEPENDENCE.md.
const RESOLVER_HOSTS = ["https://embed.reelsdownload.online", "https://pvrplay.online", "https://pvrplay.in"];

// Certificates we treat as adult. Used for Family Mode, never guessed from genre.
const ADULT_CERTS = new Set(["R", "NC-17", "X", "TV-MA", "18", "18+", "A", "R18+"]);
const FAMILY_MAX_MOVIE = "PG-13";
const FAMILY_MAX_TV = "TV-14";

/**
 * CORS, deliberately narrow (2026-09-09).
 * =============================================================================
 * This used to be `access-control-allow-origin: *`, which meant any web page on
 * the internet could read /v1/play out of a viewer's browser and build a site on
 * our gateway. MovieHouse is a native app: OkHttp does not enforce CORS at all,
 * so removing the wildcard costs the app nothing and takes the browser path away.
 * Methods and headers stay so a preflight still answers cleanly.
 */
const cors = {
  "access-control-allow-methods": "GET,POST,OPTIONS",
  "access-control-allow-headers": "content-type,authorization",
};
const json = (data, status = 200, extra = {}) =>
  new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", ...cors, ...extra },
  });

/* ============================ THE GATE (2026-09-09) ========================
 * Measured on 2026-09-09, before this existed: `curl https://api.sourovstore.dev/v1/play/movie/550`
 * from an ordinary shell, no header of any kind, returned 39 resolved sources.
 * Anyone who learned the hostname had our whole resolver for free, on our quota.
 *
 * What this can and cannot be, honestly. Every shipped app version (1.0.0 .. 1.0.8)
 * sends exactly one thing that identifies it: `User-Agent: MovieHouse-Android/<version>`.
 * It sends no token, so a *real* token check cannot be added without a new app
 * release, and a release would lock out every phone that has not updated. So this
 * is the strongest gate that breaks nobody: the app's own User-Agent, or our ops
 * key. It stops browsers, hotlinking web pages and casual scrapers; it does not
 * stop someone who reads this file and copies the header. The token version needs
 * an app release and belongs with the next `minVersion` bump.
 *
 * Kept deliberately public:
 *   /            /v1              a service banner, so the owner can see it is up
 *   /v1/trailer  loaded by a WebView, which sends a browser User-Agent
 *   /v1/subtitle.vtt  fetched by Media3, which sends the *stream's* User-Agent, not ours
 *   /v1/report   posted by the app WITHOUT the User-Agent header (Api.report)
 *   /v1/health   answers {ok:true} to the world, the full detail only with the key
 *   /v1/bee/*    already guarded by BEE_KEY, and it is how the fleet talks
 * Everything else — play, home, row, browse, search, title, season, subtitles,
 * config, hosts, artwork, tamil, mb-recipe — is app-or-key only.
 * ========================================================================== */
const APP_UA = /^MovieHouse-Android\/[0-9]/;
const PUBLIC_PATHS = new Set([
  "/", "/v1", "/v1/trailer", "/v1/subtitle.vtt", "/v1/report", "/v1/health",
  "/v1/bee/probe", "/v1/bee/cin",
  // Phone-side MovieBox diagnostics. It is written by the app before anybody has
  // signed in and it is the only window we have into what a handset really gets
  // back from MovieBox, so it must never be gated (writes are POST-only, capped
  // and expire on their own).
  "/v1/mb-diag",
]);
/** Our own tooling: `?key=` or `x-mh-key`, checked against the BEE_KEY secret. */
function hasOpsKey(request, env, url) {
  const k = url.searchParams.get("key") || request.headers.get("x-mh-key") || "";
  if (!k) return false;
  // OPS_KEY is the key for looking at the system; BEE_KEY still works so nothing that
  // already carries it has to change.
  return (!!env.OPS_KEY && k === env.OPS_KEY) || (!!env.BEE_KEY && k === env.BEE_KEY);
}
/** The web app (moviehouse.cyou, Worker on account 4) talks server-to-server with its own
 *  secret in `x-mh-web-key` (WEB_KEY). Additive: nothing about the phone/TV gate changes. */
function hasWebKey(request, env) {
  const k = request.headers.get("x-mh-web-key") || "";
  return !!k && !!env.WEB_KEY && k === env.WEB_KEY;
}
function isOurs(request, env, url) {
  return APP_UA.test(request.headers.get("user-agent") || "") || hasOpsKey(request, env, url) || hasWebKey(request, env);
}

/* ==================== THE SECOND GATE: A REAL ACCOUNT (2026-09-09) ========
 * The User-Agent gate above stops browsers and hotlinks, and its own comment
 * admitted the rest: anyone who reads one line of it can copy the header and
 * help themselves to the resolver, on our TMDB quota and our bees.
 *
 * So the paths that cost us money now ask for something a stranger cannot
 * copy: the account session token the phone already holds. The token is not
 * verified here — this worker has no AUTH_SALT and must never hold one — it is
 * handed to the account worker, which is the only place that knows how session
 * tokens are hashed. That answer is remembered for two minutes per isolate, so
 * a viewer bingeing episodes costs one extra request, not one per tap.
 *
 * Deliberately still open to a signed-out phone, because the app itself needs
 * them before anybody has typed an email:
 *   /v1/home     the posters behind the Welcome screen
 *   /v1/config   the flags the app reads at startup
 * plus everything in PUBLIC_PATHS (trailer WebView, Media3 subtitles, report).
 * Everything else — play, title, season, subtitles, row, browse, search,
 * genres, searches, artwork, hosts — is for signed-in phones only.
 *
 * Three modes, from D1 `app_config.api_auth`, so the rule can be softened
 * without a deploy:
 *   "off"   nothing is checked (what shipped before today)
 *   "soft"  checked, never refused — for the window where the new APK is out
 *           but a phone may still be on the old one
 *   "on"    refused with 401 when there is no valid session
 *   "strict" as "on", and /v1/mb-recipe + /v1/mb-adult want a session too (2026-10-13)
 * It is set to "on" in the same breath as publishing the release that teaches
 * the app to send its token, because `force_all_updates` makes that release
 * mandatory the moment it exists — no later flip by hand, ever.
 *
 * If the account worker cannot be reached at all, the request is ALLOWED. A
 * viewer must never lose playback because a second service is having a bad
 * minute; a scraper gets a few minutes of luck instead.
 * ========================================================================= */
const ACCOUNT_BASE = "https://account.sourovstore.dev";
const AUTH_FREE_PATHS = new Set([...PUBLIC_PATHS, "/v1/home", "/v1/config", "/mbtest",
  // The recipe is fetched by MovieBoxClient, which sends no Authorization header
  // (it runs before, and independently of, anything the account knows). Gating it
  // on a session token would take MovieBox away from every phone again.
  "/v1/mb-recipe", "/v1/mb-adult"]);
const SESS_OK_TTL_MS = 120000;   // a good token is re-checked every 2 minutes
const SESS_NO_TTL_MS = 20000;    // a bad one is not cached long, so signing in feels instant
const SESS_CACHE_MAX = 400;
const sessCache = new Map();     // token -> { ok, until }
let authModeAt = 0;
let authModeVal = "off";

/** D1 `app_config.api_auth`, cached 30 s per isolate. Unreadable D1 = "off". */
async function apiAuthMode(env) {
  const now = Date.now();
  if (now < authModeAt) return authModeVal;
  authModeAt = now + 30000;
  try {
    const r = await env.STORE.prepare("SELECT v FROM app_config WHERE k = 'api_auth'").first();
    const v = String((r && r.v) || "off").toLowerCase();
    authModeVal = v === "on" || v === "soft" || v === "strict" ? v : "off";
  } catch {
    authModeVal = "off";
  }
  return authModeVal;
}

/** Ask the account worker once, then remember. Returns true when signed in. */
/**
 * Ask the account worker whether the token is real — and, when [wantSig] (the money
 * path) or on a cache miss, also whether the request's X-MH-Sig is a valid signature
 * for this session. The signing key lives only in the account worker, so this worker
 * forwards the request's method/path/sig/deviceKey/bodyHash and reads the verdict.
 * Token validity is cached 120 s per token exactly as before; the signature verdict is
 * NOT cached (it is per request), so a cache hit on a cheap path costs no subrequest.
 * Returns { ok, sigPresent, sigOk, sigChecked }.
 */
async function hasAccount(request, env, wantSig = false) {
  const h = request.headers.get("authorization") || "";
  const m = h.match(/^Bearer\s+([a-f0-9]{64})$/i);
  const sigPresent = !!request.headers.get("x-mh-sig");
  if (!m) return { ok: false, sigPresent, sigOk: false, sigChecked: false };
  const tok = m[1].toLowerCase();
  const now = Date.now();
  const hit = sessCache.get(tok);
  const cached = hit && now < hit.until;
  // Cheap path: token known-good and we do not need the signature verdict -> no subrequest.
  if (cached && !wantSig) return { ok: hit.ok, sigPresent, sigOk: false, sigChecked: false };
  let ok = cached ? hit.ok : false;
  let sigOk = false, sigChecked = false;
  try {
    const u = new URL(request.url);
    const body = JSON.stringify({
      method: request.method,
      path: u.pathname.replace(/\/+$/, "") || "/",
      sig: request.headers.get("x-mh-sig") || "",
      deviceKey: request.headers.get("x-mh-dev") || "",
      bodyHash: request.headers.get("x-mh-bh") || "",
    });
    const r = await fetch(ACCOUNT_BASE + "/v1/internal/session-check", {
      method: "POST",
      headers: { authorization: "Bearer " + tok, "content-type": "application/json" },
      body,
    });
    if (r.status >= 500) return { ok: true, sigPresent, sigOk: true, sigChecked: false }; // verifier unwell -> never punish
    ok = r.status === 200;
    if (ok) {
      const j = await r.json().catch(() => ({}));
      sigOk = !!j.sigOk;
      sigChecked = !!j.sigPresent;
    }
  } catch {
    return { ok: true, sigPresent, sigOk: true, sigChecked: false }; // unreachable -> allow
  }
  if (sessCache.size > SESS_CACHE_MAX) sessCache.clear();
  sessCache.set(tok, { ok, until: now + (ok ? SESS_OK_TTL_MS : SESS_NO_TTL_MS) });
  return { ok, sigPresent, sigOk, sigChecked };
}

/**
 * app_config.blocked_ips-এ একটা IP যোগ করা (canary trip বা admin block)। বিদ্যমান
 * তালিকার সাথে জুড়ে দেয়, ডুপ্লিকেট ছাড়ে, ৬৪টার বেশি রাখে না (সবচেয়ে নতুনগুলো)।
 */
async function addBlockedIp(env, ip) {
  if (!ip || !/^[0-9a-f.:]{3,45}$/i.test(ip)) return;
  try {
    const r = await env.STORE.prepare("SELECT v FROM app_config WHERE k = 'blocked_ips'").first();
    const cur = String((r && r.v) || "").split(/[\s,]+/).map((x) => x.trim().toLowerCase()).filter(Boolean);
    if (cur.includes(ip.toLowerCase())) return;
    const next = [ip.toLowerCase(), ...cur].slice(0, 64).join(" ");
    await env.STORE.prepare(
      "INSERT INTO app_config (k, v) VALUES ('blocked_ips', ?) ON CONFLICT(k) DO UPDATE SET v = excluded.v"
    ).bind(next).run();
    blockedAt = 0; // force the 30 s cache to re-read
  } catch {
    /* a write failure must never cost a viewer playback */
  }
}

/* ==================== THE THIRD LAYER: WHO CALLS, HOW OFTEN (2026-10-13) ====
 * Measured on 2026-10-12 before this existed: 10.9k gateway requests a day, every
 * one of them from the app's own User-Agent or refused at the first gate; the
 * busiest real phone made 17 play calls in its busiest minute and 10 searches.
 * Nothing was abusing the resolver yet — but nothing would have shown it either,
 * and nothing would have slowed it down. This layer adds both, and it costs no
 * D1 read on the hot path:
 *
 *   1. Speed limits per signed-in account: play 40/min, search 90/min,
 *      everything else 400/min; three times that per IP for anything without
 *      a verified account (an IP can be a whole carrier's CGNAT exit).
 *      Ten times the busiest real phone, so a person never meets them; a
 *      scraper that copied the User-Agent does. Cloudflare's Rate Limiting
 *      binding (RL_PLAY/RL_SEARCH/RL_API) counts across the whole colo; without
 *      it (tests, a missing binding) a per-isolate counter does the same job.
 *   2. A block list the admin panel writes (`app_config.blocked_ips`), read at
 *      most once per 30 s per isolate.
 *   3. In "soft" and "on" modes, every request that came WITHOUT a valid account
 *      is counted per hour, per IP and User-Agent, and written in one batch at
 *      most once a minute per isolate (`gw_seen`, kept 8 days). That is what the
 *      admin panel's Abuse page reads, and it is the measurement that says when
 *      "on" can be switched without locking out a single real phone.
 * ========================================================================= */
const RL_RULES = { play: { limit: 40, b: "RL_PLAY" }, search: { limit: 90, b: "RL_SEARCH" }, api: { limit: 400, b: "RL_API" } };
const rlLocal = new Map();          // `${cls}|${key}` -> { n, until }
function rlClass(p) {
  if (p.startsWith("/v1/play/")) return "play";
  if (p === "/v1/search" || p === "/v1/lib/search") return "search";
  return "api";
}
/** true = over the limit. Never throws: a broken limiter must not cost anybody playback. */
async function overLimit(env, cls, key) {
  const rule = RL_RULES[cls];
  const b = env[rule.b];
  // An IP can be a whole carrier's CGNAT exit, so it gets three times an account's
  // allowance and is counted per isolate only; the colo-wide binding is for accounts.
  const byIp = String(key).startsWith("ip:");
  const limit = byIp ? rule.limit * 3 : rule.limit;
  // Per-isolate counter first: exact, free. Measured 2026-10-13: Cloudflare's binding is
  // deliberately permissive (limit 5 let 14 of 15 quick calls through), so it is the
  // colo-wide backstop for a sustained flood spread over many isolates, not the only check.
  const now = Date.now(), k = cls + "|" + key;
  let e = rlLocal.get(k);
  if (!e || now >= e.until) {
    if (rlLocal.size > 5000) rlLocal.clear();
    e = { n: 0, until: now + 60000 };
    rlLocal.set(k, e);
  }
  e.n += 1;
  if (e.n > limit) return true;
  if (!byIp && b && typeof b.limit === "function") {
    try { const r = await b.limit({ key: cls + ":" + key }); return !(r && r.success); } catch { return false; }
  }
  return false;
}

let blockedAt = 0;
let blockedSet = new Set();
/** `app_config.blocked_ips`: comma/space separated IPs, written by the admin panel. */
async function blockedIps(env) {
  const now = Date.now();
  if (now < blockedAt) return blockedSet;
  blockedAt = now + 30000;
  try {
    const r = await env.STORE.prepare("SELECT v FROM app_config WHERE k = 'blocked_ips'").first();
    const list = String((r && r.v) || "").split(/[\s,]+/).map((x) => x.trim().toLowerCase())
      .filter((x) => /^[0-9a-f.:]{3,45}$/.test(x) && /[.:]/.test(x));
    blockedSet = new Set(list);
  } catch {
    // keep the last good list
  }
  return blockedSet;
}

const GW_LOG_MAX = 400;
const GW_FLUSH_MS = 60000;
let gwLog = new Map();              // `${hour}|${kind}|${ip}|${ua}` -> n
let gwFlushAt = Date.now() + GW_FLUSH_MS;
function gwNote(kind, ip, ua) {
  const hour = Math.floor(Date.now() / 3600000);
  const k = hour + "|" + kind + "|" + (ip || "") + "|" + String(ua || "").slice(0, 60).replace(/\|/g, "/");
  if (!gwLog.has(k) && gwLog.size >= GW_LOG_MAX) return;
  gwLog.set(k, (gwLog.get(k) || 0) + 1);
}
const GW_TABLE_SQL = "CREATE TABLE IF NOT EXISTS gw_seen (hour INTEGER NOT NULL, kind TEXT NOT NULL, ip TEXT NOT NULL, ua TEXT NOT NULL, n INTEGER NOT NULL DEFAULT 0, PRIMARY KEY (hour, kind, ip, ua))";
/** One batch per isolate per minute. Lost on an isolate's death at worst — it is a measurement, not money. */
async function gwFlush(env, force = false) {
  if (!env.STORE || !gwLog.size) return 0;
  if (!force && Date.now() < gwFlushAt) return 0;
  gwFlushAt = Date.now() + GW_FLUSH_MS;
  const rows = [...gwLog.entries()];
  gwLog = new Map();
  const stmt = (h, kind, ip, ua, n) => env.STORE.prepare(
    "INSERT INTO gw_seen (hour, kind, ip, ua, n) VALUES (?1, ?2, ?3, ?4, ?5) ON CONFLICT(hour, kind, ip, ua) DO UPDATE SET n = n + excluded.n")
    .bind(h, kind, ip, ua, n);
  const batch = () => env.STORE.batch(rows.map(([k, n]) => {
    const [h, kind, ip, ...ua] = k.split("|");
    return stmt(Number(h), kind, ip, ua.join("|"), n);
  }));
  try { await batch(); }
  catch {
    try { await env.STORE.prepare(GW_TABLE_SQL).run(); await batch(); } catch { return 0; }
  }
  return rows.length;
}
export async function gwSweep(env, now = Date.now()) {
  if (!env.STORE) return 0;
  try {
    const r = await env.STORE.prepare("DELETE FROM gw_seen WHERE hour < ?1").bind(Math.floor(now / 3600000) - 8 * 24).run();
    return (r && r.meta && r.meta.changes) || 0;
  } catch { return 0; }
}
/** mb-diag is written by phones before sign-in; one phone wrote 240 rows in one minute on 2026-10-12
 *  (a whole season's download ladder). 30 a minute per IP is kept, the rest answered and dropped. */
const diagSeen = new Map();
function diagAllowed(ip) {
  const now = Date.now();
  let e = diagSeen.get(ip);
  if (!e || now >= e.until) {
    if (diagSeen.size > 3000) diagSeen.clear();
    e = { n: 0, until: now + 60000 };
    diagSeen.set(ip, e);
  }
  e.n += 1;
  return e.n <= 30;
}
export const __guard = { RL_RULES, rlClass, overLimit, gwNote, gwFlush, gwSweep, diagAllowed, blockedIps, addBlockedIp, hasAccount,
  _reset() { rlLocal.clear(); gwLog = new Map(); gwFlushAt = 0; blockedAt = 0; blockedSet = new Set(); diagSeen.clear(); },
  _log() { return gwLog; } };

// ---------- TMDB with key rotation + edge cache ----------
async function tmdb(env, path, params = {}, ttl = 900) {
  const keys = [env.TMDB_API_KEY, env.TMDB_API_KEY_2].filter(Boolean);
  let lastErr = null;
  for (const key of keys) {
    const u = new URL(TMDB + path);
    for (const [k, v] of Object.entries(params)) if (v != null) u.searchParams.set(k, v);
    u.searchParams.set("api_key", key);
    const cacheKey = new Request(u.toString().replace(key, "K"), { method: "GET" });
    const cache = caches.default;
    let res = await cache.match(cacheKey);
    if (res) return res.json();
    res = await fetch(u.toString(), { cf: { cacheTtl: ttl, cacheEverything: true } });
    if (res.status === 401 || res.status === 429) { lastErr = res.status; continue; }
    if (!res.ok) { lastErr = res.status; continue; }
    const body = await res.json();
    const store = new Response(JSON.stringify(body), {
      headers: { "content-type": "application/json", "cache-control": `public, max-age=${ttl}` },
    });
    await caches.default.put(cacheKey, store);
    return body;
  }
  throw new Error("tmdb_failed_" + lastErr);
}

// ---------- normalizers ----------
const yearOf = (x) => String(x.release_date || x.first_air_date || "").slice(0, 4) || null;
const typeOf = (x) => (x.media_type === "tv" || x.first_air_date || x.name ? "tv" : "movie");

/**
 * A card carries the real TMDB score and the real vote count, never a fabricated
 * "match" figure. `adult` is TMDB's own flag; it is never inferred.
 */
function card(x) {
  if (!x || (!x.poster_path && !x.backdrop_path)) return null;
  const votes = x.vote_count || 0;
  return {
    id: x.id,
    type: typeOf(x),
    title: x.title || x.name || "Untitled",
    year: yearOf(x),
    poster: x.poster_path ? IMG + "/w342" + x.poster_path : null,
    posterHi: x.poster_path ? IMG + "/w500" + x.poster_path : null,
    backdrop: x.backdrop_path ? IMG + "/w780" + x.backdrop_path : null,
    score: votes > 0 && x.vote_average ? Math.round(x.vote_average * 10) / 10 : null,
    votes: votes || null,
    adult: x.adult === true,
    overview: x.overview || null,
  };
}
const cards = (arr, n = 20) => (arr || []).map(card).filter(Boolean).slice(0, n);
const familyOn = (url) => url.searchParams.get("family") === "1";

function famParams(family, type) {
  if (!family) return { include_adult: "false" };
  return type === "tv"
    ? { include_adult: "false", certification_country: "US", "certification.lte": FAMILY_MAX_TV }
    : { include_adult: "false", certification_country: "US", "certification.lte": FAMILY_MAX_MOVIE };
}
const dropAdult = (list, family) => (family ? list.filter((c) => !c.adult) : list);

// ---------- row registry ----------
// id -> { title, numbered?, type, fetch(env, family, page) }
const disc = (type, extra) => async (env, family, page, ctx) =>
  (await tmdb(env, `/discover/${type}`, {
    sort_by: "popularity.desc",
    "vote_count.gte": 40,
    page,
    ...famParams(family, type),
    ...extra,
  })).results;

const today = () => new Date().toISOString().slice(0, 10);
const tomorrow = () => new Date(Date.now() + 864e5).toISOString().slice(0, 10);

/** The visitor's country, straight from Cloudflare's edge. Never inferred. */
function countryOf(request, url) {
  // ?cc=BD answers "what does a viewer in Dhaka actually see" without flying there. It only
  // ever selects which country's public metadata is used; nothing is unlocked by it.
  const forced = url && url.searchParams ? (url.searchParams.get("cc") || "").toUpperCase() : "";
  const cc = (/^[A-Z]{2}$/.test(forced) ? forced : null) || (request.cf && request.cf.country) || null;
  if (!cc || cc === "T1" || cc === "XX") return null;
  let name = cc;
  try { name = new Intl.DisplayNames(["en"], { type: "region" }).of(cc) || cc; } catch {}
  return { code: cc, name };
}
const daysAgo = (n) => new Date(Date.now() - n * 864e5).toISOString().slice(0, 10);

/**
 * TMDB's trending, now_playing, top_rated and airing_today endpoints accept no
 * certification filter, so in Family Mode they are served from /discover with the same
 * intent plus a real certificate ceiling. Nothing is guessed: the ceiling is TMDB's own
 * US certification data.
 */
/**
 * "Streaming on Netflix" has to mean Netflix where the viewer actually is.
 *
 * These rows carried watch_region: "US" hardcoded, so a viewer in Dhaka was shown what is
 * on Netflix in America. The region is the viewer's own country now. Not every catalogue
 * is published for every country, so an empty answer falls back to the US list rather than
 * leaving a blank shelf, and that costs a second call only when the first one is empty.
 */
const provider = (type, id) => async (e, f, p, c) => {
  const mine = await disc(type, { with_watch_providers: id, watch_region: (c && c.code) || "US" })(e, f, p, c);
  if (mine && mine.length) return mine;
  if (!c || c.code === "US") return mine;
  return disc(type, { with_watch_providers: id, watch_region: "US" })(e, f, p, c);
};

/**
 * A language shelf, new and hyped in front, long-loved behind.
 *
 * The vote floor of 40 was hiding every new release: Jana Nayagan had 16 votes on
 * 2026-08-24, Karuppu 26, Gatta Kusthi 2 six, while Enthiran (2010) led the Tamil shelf.
 * Dropping the floor to zero on its own was worse: with nothing to rank against, TMDB
 * returned Aryamala (1941) and Chintamani (1937) with a single vote each. So the shelf is
 * built from two asks. The first is the last eighteen months with no floor at all, which is
 * where the hype lives and where a film released this week can appear. The second is the
 * ordinary voted shelf behind it. Deduplicated, in that order, and both move on their own
 * as TMDB's popularity moves.
 */
/**
 * The viewer's own country first, then the countries next to it.
 *
 * TMDB's regional data is thin for most of the world. Asking only for Bangladesh gave a
 * "Just Released in Bangladesh" shelf of nine titles nobody has heard of: Summer's Sunsong,
 * A Neglected Wife, neon-drive. They are real TMDB rows with a Bangladeshi release date and
 * no audience. What a viewer in Dhaka actually wants to see released this month is largely
 * what India released this month, so the shelf widens to the neighbours rather than staying
 * technically correct and useless. The heading changes with it, so the shelf never claims to
 * be local when it is regional.
 */
const regionChain = (c) => (c && c.code ? [c.code, ...(NEIGHBOURS[c.code] || [])] : []);

const dedupeById = (lists) => {
  const seen = new Set();
  const out = [];
  for (const l of lists) for (const x of l || []) {
    if (!x || seen.has(x.id)) continue;
    seen.add(x.id);
    out.push(x);
  }
  return out;
};

const langRow = (code, type = "movie") => async (e, f, p, c) => {
  const dateKey = type === "tv" ? "first_air_date" : "primary_release_date";
  const [fresh, known] = await Promise.all([
    disc(type, {
      with_original_language: code,
      "vote_count.gte": 0,
      [`${dateKey}.gte`]: daysAgo(540),
      [`${dateKey}.lte`]: today(),
    })(e, f, p, c).catch(() => []),
    disc(type, { with_original_language: code })(e, f, p, c).catch(() => []),
  ]);
  const seen = new Set();
  const out = [];
  for (const x of [...(fresh || []), ...(known || [])]) {
    if (!x || seen.has(x.id)) continue;
    seen.add(x.id);
    out.push(x);
  }
  return out;
};

const ROWS = {
  // Netflix-এর মতো: "Top 10" মানে ঠিক দশটাই — এই একটা শেলফ swipe করে বাড়ে না।
  top10:      { title: "Top 10 Trending Today", numbered: true, limit: 10, get: async (e, f, p, c) => f
    ? disc("movie", { "primary_release_date.gte": daysAgo(120) })(e, f, p, c)
    : (await tmdb(e, "/trending/movie/day", { page: p })).results },
  country_films: {
    title: (c) => c ? `Popular Films in ${c.name}` : "Popular Films",
    needsCountry: true,
    get: async (e, f, p, c) => disc("movie", { watch_region: c.code, with_watch_monetization_types: "flatrate|free|ads|rent|buy" })(e, f, p, c),
  },
  country_series: {
    title: (c) => c ? `Popular Series in ${c.name}` : "Popular Series",
    needsCountry: true,
    get: async (e, f, p, c) => disc("tv", { watch_region: c.code, with_watch_monetization_types: "flatrate|free|ads" })(e, f, p, c),
  },
  country_new: {
    title: (c) => c ? `Just Released in ${c.name}` : "Just Released",
    needsCountry: true,
    get: async (e, f, p, c) => {
      // Ordered by popularity, not by date. Sorting the last sixty days by release date
      // put whatever TMDB happened to log yesterday at the front, which is how a shelf of
      // nine unknown films came to sit under a Bangladeshi heading.
      const ask = (region) => disc("movie", {
        region,
        "primary_release_date.gte": daysAgo(75),
        "primary_release_date.lte": today(),
        "vote_count.gte": 0,
        with_release_type: "2|3",
        sort_by: "popularity.desc",
      })(e, f, p, c);
      const chain = regionChain(c);
      const own = await ask(chain[0]).catch(() => []);
      if (own.length >= 12) return { items: own, title: `Just Released in ${c.name}` };
      const rest = [];
      for (const r of chain.slice(1)) rest.push(await ask(r).catch(() => []));
      const items = dedupeById([own, ...rest]);
      if (items.length >= 6) {
        return { items, title: chain.length > 1 ? "Just Released Near You" : `Just Released in ${c.name}` };
      }
      const wide = await disc("movie", {
        "primary_release_date.gte": daysAgo(75),
        "primary_release_date.lte": today(),
        "vote_count.gte": 0,
        with_release_type: "2|3",
      })(e, f, p, c).catch(() => []);
      return { items: dedupeById([items, wide]), title: "Just Released" };
    },
  },
  hyped: {
    title: "Hyped Right Now",
    get: (e, f, p, c) => disc("movie", {
      "primary_release_date.gte": daysAgo(150),
      "primary_release_date.lte": today(),
      "vote_count.gte": 0,
      with_release_type: "2|3|4|6",
    })(e, f, p, c),
  },
  trending:   { title: "Trending Now", get: async (e, f, p) => f
    ? disc("movie", {})(e, f, p)
    : (await tmdb(e, "/trending/all/week", { page: p })).results },
  // now_playing for a country TMDB barely covers answers with six titles or none at all.
  // The chain widens to the neighbours and then to the world, so the shelf is always full.
  new: {
    title: "New Releases",
    get: async (e, f, p, c) => {
      if (f) return disc("movie", { "primary_release_date.gte": daysAgo(75), "primary_release_date.lte": today() })(e, f, p);
      const lists = [];
      for (const r of [...regionChain(c), "US"]) {
        const d = await tmdb(e, "/movie/now_playing", { region: r, page: p }, 3600).catch(() => null);
        lists.push((d && d.results) || []);
        if (dedupeById(lists).length >= 20) break;
      }
      return dedupeById(lists);
    },
  },
  // Coming Soon means not yet released. TMDB's /movie/upcoming leaks titles that are
  // already out, so this asks discover for future dates and then re-checks every row
  // against today before it is served. Nothing already released can slip through.
  upcoming: {
    title: "Coming Soon",
    get: async (e, f, p, c) => {
      const d = await tmdb(e, "/discover/movie", {
        "primary_release_date.gte": tomorrow(),
        sort_by: "popularity.desc",
        "vote_count.gte": 0,
        with_release_type: "2|3",
        region: c ? c.code : undefined,
        page: p,
        ...famParams(f, "movie"),
      }, 3600);
      const cut = today();
      return (d.results || []).filter((x) => x.release_date && x.release_date > cut);
    },
  },
  airing:     { title: "New Episodes This Week", get: async (e, f, p) => f
    ? disc("tv", { "air_date.gte": daysAgo(10), "air_date.lte": today() })(e, f, p)
    : (await tmdb(e, "/tv/airing_today", { page: p })).results },
  popular_tv: { title: "Popular Series", get: async (e, f, p) => f
    ? disc("tv", {})(e, f, p)
    : (await tmdb(e, "/tv/popular", { page: p })).results },
  toprated:   { title: "Critically Acclaimed Films", get: async (e, f, p) => f
    ? disc("movie", { sort_by: "vote_average.desc", "vote_count.gte": 800 })(e, f, p)
    : (await tmdb(e, "/movie/top_rated", { page: p })).results },
  toprated_tv:{ title: "Critically Acclaimed Series", get: async (e, f, p) => f
    ? disc("tv", { sort_by: "vote_average.desc", "vote_count.gte": 300 })(e, f, p)
    : (await tmdb(e, "/tv/top_rated", { page: p })).results },

  netflix:    { title: "Streaming on Netflix", get: provider("tv", 8) },
  prime:      { title: "Streaming on Prime Video", get: provider("movie", 9) },
  disney:     { title: "Streaming on Disney+", get: provider("movie", 337) },
  appletv:    { title: "Streaming on Apple TV+", get: provider("tv", 350) },
  max:        { title: "Streaming on Max", get: provider("movie", 1899) },
  hulu:       { title: "Streaming on Hulu", get: provider("tv", 15) },

  // TMDB reads a comma in with_genres as AND and a pipe as OR. "28,12" asked for films
  // that are Action AND Adventure at once, which is a much smaller and stranger shelf than
  // the one this row is named after, and it is why titles here looked arbitrary. Same for
  // Sci-Fi & Fantasy below.
  action:     { title: "Action & Adventure", get: disc("movie", { with_genres: "28|12" }) },
  comedy:     { title: "Comedies", get: disc("movie", { with_genres: 35 }) },
  drama:      { title: "Dramas", get: disc("movie", { with_genres: 18 }) },
  thriller:   { title: "Thrillers", get: disc("movie", { with_genres: 53 }) },
  horror:     { title: "Horror", get: disc("movie", { with_genres: 27 }) },
  scifi:      { title: "Sci-Fi & Fantasy", get: disc("movie", { with_genres: "878|14" }) },
  romance:    { title: "Romance", get: disc("movie", { with_genres: 10749 }) },
  crime:      { title: "Crime", get: disc("movie", { with_genres: 80 }) },
  mystery:    { title: "Mystery", get: disc("movie", { with_genres: 9648 }) },
  animation:  { title: "Animation", get: disc("movie", { with_genres: 16 }) },
  family:     { title: "Family Watchlist", get: disc("movie", { with_genres: 10751 }) },
  kids:       { title: "Kids TV", get: disc("tv", { with_genres: 10762 }) },
  documentary:{ title: "Documentaries", get: disc("movie", { with_genres: 99 }) },
  war:        { title: "War & Politics", get: disc("movie", { with_genres: 10752 }) },
  history:    { title: "History", get: disc("movie", { with_genres: 36 }) },
  music:      { title: "Music & Musicals", get: disc("movie", { with_genres: 10402 }) },
  western:    { title: "Westerns", get: disc("movie", { with_genres: 37 }) },

  // A brand new release has almost no votes yet. `disc` sets vote_count.gte 40 to keep
  // junk out of the genre shelves, and on a language shelf that same floor was hiding
  // exactly what people are here for. Measured 2026-08-24 against the live rows: Jana
  // Nayagan had 16 votes, Karuppu 26, Cocktail 2 28, Gatta Kusthi 2 six. All four were
  // filtered out, while Enthiran (2010) and Dilwale Dulhania Le Jayenge (1995) led the
  // shelves. The floor is dropped to zero here and TMDB's own popularity, which is a live
  // hype measure and moves daily, does the ordering. Unreleased titles are still excluded,
  // so nothing appears that cannot be watched.
  anime:      { title: "Anime", get: disc("tv", { with_genres: 16, with_original_language: "ja" }) },
  korean:     { title: "K-Dramas", get: langRow("ko", "tv") },
  hindi:      { title: "Hindi Cinema", get: langRow("hi") },
  bengali:    { title: "Bengali Cinema", get: langRow("bn") },
  tamil:      { title: "Tamil Cinema", get: langRow("ta") },
  telugu:     { title: "Telugu Cinema", get: langRow("te") },
  malayalam:  { title: "Malayalam Cinema", get: langRow("ml") },
  spanish:    { title: "Spanish-Language", get: langRow("es") },
  japanese:   { title: "Japanese Films", get: langRow("ja") },

  classics:   { title: "Timeless Classics", get: disc("movie", { "primary_release_date.lte": "1995-12-31", "vote_count.gte": 800, sort_by: "vote_average.desc" }) },
  nineties:   { title: "From the 90s", get: disc("movie", { "primary_release_date.gte": "1990-01-01", "primary_release_date.lte": "1999-12-31", "vote_count.gte": 300 }) },
  thisyear:   { title: "Released This Year", get: disc("movie", { primary_release_year: new Date().getUTCFullYear() }) },
};

// order the home feed presents them in
const HOME_ORDER = [
  "top10", "hyped", "country_films", "trending", "upcoming", "country_series", "new",
  "country_new", "popular_tv", "airing",
  "netflix", "prime", "action", "comedy", "korean", "anime",
  "thriller", "scifi", "hindi", "disney", "toprated", "animation",
  "horror", "romance", "documentary", "appletv", "crime", "drama",
  "kids", "family", "bengali", "tamil", "telugu", "malayalam",
  "max", "hulu", "mystery", "classics", "nineties", "thisyear",
  "toprated_tv", "war", "history", "music", "western", "japanese", "spanish",
];
const EAGER = 8; // rows sent with the first payload; the app lazy-loads the rest

/**
 * How far a shelf can be swiped.
 * =============================================================================
 * The app has always been able to keep a shelf going: `PagedRail` asks for the next page
 * once the finger is a few posters from the end. It reads two fields off the row —
 * `hasMore` and `nextPage` — and this function never sent them, so `nextPage` was null on
 * every shelf and every shelf stopped dead at twenty. The paging itself was never broken;
 * `/v1/row/action?page=2` has always returned the second twenty. Only the signal was missing.
 *
 * The signal is measured, never assumed:
 *  - a page that came back FULL (twenty raw results, TMDB's own page size) means the source
 *    had a full page to give, so there is another one to ask for,
 *  - a short page is the end of that source, and says so,
 *  - a page that yields no cards at all ends the shelf even if the raw list was full. This
 *    matters: the app appends what it gets and then asks again, so a row that answered
 *    "more, but nothing to show" forever would spin the phone against the gateway.
 *  - TMDB refuses page numbers above 500, so the shelf stops there rather than 400ing.
 */
const ROW_PAGE = 20;
const ROW_MAX_PAGE = 500;

async function buildRow(env, id, family, page = 1, country = null) {
  const def = ROWS[id];
  if (!def) return null;
  if (def.needsCountry && !country) return null;
  const got = await def.get(env, family, page, country);
  // A row may answer with a list, or with { items, title } when what it found decides what
  // it should honestly be called. "Just Released in Bangladesh" must not be the heading over
  // films that were released in India.
  const raw = Array.isArray(got) ? got : (got && got.items) || [];
  // একটা শেলফ নিজের সংখ্যা ঠিক করে দিতে পারে (`limit`) — যেমন Top 10। বাকিরা প্রতি পাতায় ২০টা।
  const cap = def.limit || ROW_PAGE;
  const items = dropAdult(cards(raw, cap), family);
  const title = (got && !Array.isArray(got) && got.title)
    || (typeof def.title === "function" ? def.title(country) : def.title);
  const hasMore = !def.limit && raw.length >= ROW_PAGE && items.length > 0 && page < ROW_MAX_PAGE;
  return { id, title, numbered: !!def.numbered, items, hasMore, nextPage: hasMore ? page + 1 : null };
}

// ---------- routes ----------

/* ---------- MovieBox recipe (the app resolves MovieBox on the handset) ----------
 *
 * Why this route exists at all: MovieBox answers a Cloudflare Worker 429 on the
 * JWT mint itself, from every colo, so this gateway cannot fetch MovieBox for
 * anybody. The phone can, and does — but every host, path, referer and header it
 * uses is served from here, never compiled into the APK, so MovieBox changing
 * something is a Worker deploy instead of a release half the installed base
 * would never take. `enabled: false` switches the whole path off the same way.
 *
 * It went missing: the app has fetched /v1/mb-recipe since versionCode 9, and a
 * gateway deploy on 2026-09-09 did not carry the route, so every phone got 404,
 * MovieBoxClient returned no sources and MovieBox disappeared from search and
 * from the server list. Restored 2026-09-11 with values measured the same day
 * against the live API from a non-Cloudflare address: JWT mint 200 with
 * `set-cookie: token=` and `x-user`, /subject/search 200 with covers on
 * movie-box.co and on h5-api.aoneroom.com both.
 *
 * D1 `app_config.mb_recipe` overrides the whole object when it holds JSON, so
 * the next MovieBox change can be answered without touching this file.
 */
const MB_RECIPE = {
  version: 3,
  enabled: true,
  // The SSR proxy, not h5-api.aoneroom.com: the app's cookie jar keeps the guest
  // JWT under host movie-box.co and reads it back from there when MovieBox stops
  // sending set-cookie (it only sends it to a caller that has no token yet).
  base: "https://movie-box.co/wefeed-h5api-bff",
  userAgent:
    "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36",
  maxVariants: 12,
  auth: {
    path: "/country-code?host=movie-box.co",
    referer: "https://movie-box.co/",
    cookieName: "token",
  },
  search: { path: "/subject/search" },
  play: {
    path: "/subject/play",
    // The referer must be the full detail page; the site root answers 200 with
    // hasResource:false and no streams.
    refererTemplate: "https://movie-box.co/detail/{detailPath}?id={subjectId}",
  },
  hd: { header: "X-MB-Token" },

  /*
   * MovieBox's own Android API — the path that still carries streams.
   *
   * Measured 2026-09-11: the h5 block above finds titles but can no longer play
   * them. `/subject/play` answers `hasResource:false` for every title on both
   * movie-box.co and h5-api.aoneroom.com, and MovieBox's own web bundle no longer
   * contains a play route at all (search, filter and share-unlock are all that is
   * left of it). So the free web player is gone, not throttled.
   *
   * Their mobile API does still serve resources, and every request to it is signed:
   *   x-tr-signature: {ts_ms}|{sigVersion}|{base64(HMAC-MD5(canonical, base64(signKey)))}
   *   canonical = METHOD \n accept \n contentType \n bodyLen \n ts \n md5(body) \n path?sorted-query
   * A wrong or missing signature is refused with 407 "Signature invalid" (verified
   * both ways from the sandbox), so this is the contract, not a guess.
   *
   * It lives here, in the recipe, for the same reason the h5 block does: when
   * MovieBox rotates a host, a path or the key, the fix is a worker deploy rather
   * than an app release that half the installed base would never take. Nothing
   * below is compiled into the APK. `version` deliberately stays 3: this is an
   * additive block, and 1.1.3 phones — which refuse any recipe above 3 — must keep
   * getting their working search while they wait to update.
   *
   * The gateway can never verify a MovieBox stream itself: from a datacentre IP
   * every title answers with the same 952 KB notice clip, whatever region header is
   * sent. `rejectUrlParts` is how the handset spots that decoy if MovieBox ever
   * serves it to a phone, so the app falls through to its other sources instead of
   * playing a one-minute clip.
   */
  mobile: {
    enabled: true,
    hosts: [
      "https://api6.aoneroom.com",
      "https://api5.aoneroom.com",
      "https://api4.aoneroom.com",
      "https://api4sg.aoneroom.com",
      "https://api3.aoneroom.com",
      "https://api6sg.aoneroom.com",
      "https://api.inmoviebox.com",
    ],
    // Rotate to the next host on these, they are per-host, not per-request faults.
    rotateOn: [403, 406, 407, 429, 500, 502, 503, 504],
    signKey: "76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O",
    sigVersion: 2,
    userAgent:
      "com.community.oneroom/50020126 (Linux; U; Android 13; en_US; 23078RKD5C; Build/TQ2A.230405.003; Cronet/135.0.7012.3)",
    clientInfo: {
      package_name: "com.community.oneroom",
      // Their newest MAIN official build, read from their own package server on 2026-09-15
      // (get-latest-app-pkgs?appName=moviebox, the entry served for c=1). The version we
      // send is not cosmetic: their tab list is gated on it, and on 4.0.01 they withhold a
      // whole tab. Asked as 4.0.01 their menu is 18 tabs; asked as 4.0.02 it is 19, the
      // extra one being Cricket — exactly the tab the owner photographed in their app and
      // could not find in ours. Login, search and a signed file were re-measured under both
      // identities the same day and came back byte-identical, so this costs nothing.
      //
      // Name and code must be a pair that really ships, and this is the pair their package
      // server lists together. Their 09-08 builds are channel rebuilds (itel_shop_qrcode /
      // infinix_com / web_socialmedia) and carry code 50020128, NOT 50020126 — an earlier
      // revision of this file sent 4.0.02.0908.03 + 50020126, a combination that exists in
      // no build of theirs. It measured fine (19 tabs, signed file OK) but it is a needless
      // fingerprint, so we send the real Play-store build, which is also what the
      // install_ch / install_store "ps" below implies. The userAgent code above must match.
      // Keep this in step with their package server; a stale version silently costs tabs.
      version_name: "4.0.02.0831.03",
      version_code: 50020126,
      os: "android",
      os_version: "13",
      install_ch: "ps",
      install_store: "ps",
      brand: "Redmi",
      model: "23078RKD5C",
      system_language: "en",
      net: "NETWORK_WIFI",
      region: "US",
      timezone: "America/New_York",
      sp_code: "40401",
      "X-Play-Mode": "2",
    },
    paths: {
      login: "/wefeed-mobile-bff/user-api/visitor-login",
      search: "/wefeed-mobile-bff/subject-api/search/v2",
      playInfo: "/wefeed-mobile-bff/subject-api/play-info/v2",
      resource: "/wefeed-mobile-bff/subject-api/resource",
      seasonInfo: "/wefeed-mobile-bff/subject-api/season-info",
      subject: "/wefeed-mobile-bff/subject-api/get",
      // The detail answer is where the real files and the dubbed editions live, so the
      // app asks for it by name rather than by a constant compiled into the APK.
      detail: "/wefeed-mobile-bff/subject-api/get",
      // Browsing their library. Two limits measured 2026-09-12 and both are theirs:
      // perPage above 20 is refused with 400 LIMIT_EXCEED, and a blank `genre` field
      // returns zero rows with no error, so the app omits the field instead.
      list: "/wefeed-mobile-bff/subject-api/list",
      captions: "/wefeed-mobile-bff/subject-api/get-ext-captions",
      // Their whole menu, as their own app receives it: every tab with its id, type, code
      // and, for the ones that are really just a web page, its URL. Found by probing on
      // 2026-09-15 — their APK ships the same structure as an offline fallback in
      // assets/appTab.json, and nothing in their obfuscated dex names this path. It is not
      // used to build a screen; it is the checklist for "does MovieBox carry something we
      // do not", which is the question that keeps coming back. Note their menu is
      // localised: sending system_language "bn" returns Bengali tab names.
      bottomTab: "/wefeed-mobile-bff/subject-api/bottom-tab",
    },
    // Files this small are never a feature film or an episode.
    minBytes: 3000000,
    // Decoys (2026-10-12): MovieBox rotated its notice clip on 2026-10-10 (now the 23 s "Update now.
    // Keep watching." clip 80da5272…) and the old hash stopped matching, so the clip played as the
    // episode on phones. Every decoy and promo they ever served sits under aoneroom.com/other/ (notice
    // clips 09-04 and 10-10, partner-banner videos 08-21); real video is on hakunaymatata.com
    // resource/ dash/ bt/. The folder rule catches the next rotation too. Captions (pacdn /other/*.srt)
    // never pass through this check.
    rejectUrlParts: ["b164fbfb4347792950bdfbfb563d39d9", "80da52722ee7de7a4303290af6783424", "aoneroom.com/other/"],
    maxVariants: 12,
  },

  /*
   * MovieBox's TV app API — the only place their short dramas actually come from.
   *
   * Why a second block at all. Their ShortTV catalogue is visible from the mobile API
   * (subjectType 7 lists fine) but not playable through it: 60 shorts were sampled on
   * 2026-09-15 and every one answered with no signed file — play-info returns no usable
   * stream and `subject-api/get` carries only `type: 1` detectors. The owner confirmed the
   * same titles play in MovieBox's own app, so the file exists and the mobile BFF is simply
   * not the door to it.
   *
   * How this host was found, since it is not published anywhere. On api*.aoneroom.com a
   * made-up path under `wefeed-mobile-bff/` answers 404 with the text body
   * `404 page not found` — the service was reached and rejected the path. Anything under
   * `wefeed-tv-bff/` answers with an empty 404 from istio-envoy, byte-identical to an
   * invented prefix like `wefeed-zzz-bff` — the prefix is not routed on that host at all.
   * So the TV service lives elsewhere, and `tv.aoneroom.com` is the host that answers
   * `wefeed-tv-bff/*` with 407 "Signature invalid" — refused for the signature, which means
   * routed. Confirmed against their TV APK, whose dex carries these paths in plaintext.
   *
   * The signing contract is the same as mobile above and so is the key, measured both ways
   * on 2026-09-15: same canonical string, same sigVersion 2, same signKey. Only the client
   * identity differs, and it has to — the TV build's own package, version and device shape.
   *
   * Playback proof, not an assumption: `The Billionaire's Wet Nurse`
   * (subjectId 2191839512043609040, subjectType 7, 45 episodes, every one lockStatus 0 so
   * nothing is paywalled) returns a signed MP4 on msacdn.hakunaymatata.com; a range GET
   * answered 206 with an `ftypisom` MP4 header and the full declared 17,051,888 bytes,
   * 720x1280, 173 s.
   *
   * It lives in the recipe for exactly the reason the mobile block does: when they rotate
   * this host, a path or the key, the fix is a worker deploy and not an app release. Nothing
   * here is compiled into the APK. `version` deliberately stays 3 — this is additive, and a
   * phone that refuses a recipe above 3 must keep getting its working library.
   */
  tv: {
    enabled: true,
    hosts: ["https://tv.aoneroom.com"],
    rotateOn: [403, 406, 407, 429, 500, 502, 503, 504],
    signKey: "76iRl07s0xSN9jqmEWAt79EBJZulIQIsV64FZr2O",
    sigVersion: 2,
    userAgent:
      "com.community.mbox.tv/50040016 (Linux; U; Android 12; en_US; sdk_google_atv_x86; Build/STTL.240412.001; Cronet/135.0.7012.3)",
    clientInfo: {
      package_name: "com.community.mbox.tv",
      version_name: "1.1.10.0901.03",
      version_code: 50040016,
      os: "android",
      os_version: "12",
      install_ch: "official",
      install_store: "official",
      brand: "google",
      model: "sdk_google_atv_x86",
      system_language: "en",
      net: "NETWORK_WIFI",
      region: "US",
      timezone: "America/New_York",
      sp_code: "40401",
    },
    paths: {
      login: "/wefeed-tv-bff/user/visitor-login",
      // The Clips feed: the tab gives the shorts, then mini-list gives the episodes.
      // `home/operating` is the only tab endpoint that returns rows for SHORTTV, and
      // `shorts/mini-list/v2` REQUIRES subjectId — without it the answer is a params error.
      shortsTab: "/wefeed-tv-bff/home/operating?tabId=SHORTTV",
      shortsList: "/wefeed-tv-bff/shorts/mini-list/v2",
      shortsInfo: "/wefeed-tv-bff/shorts/get-info",
      shortsCaptions: "/wefeed-tv-bff/shorts/mini-captions",
      subject: "/wefeed-tv-bff/subject/get",
      playInfo: "/wefeed-tv-bff/subject/play-info/v2",
      // Live TV. Measured 2026-09-15: 147 countries, 914 channels, 907 distinct names.
      liveCountries: "/wefeed-tv-bff/live/tv-country-list",
      liveChannels: "/wefeed-tv-bff/live/tv-channel-list-by-country",
      liveChannel: "/wefeed-tv-bff/live/tv-channel",
    },
    // A short drama episode is a couple of minutes, so the film floor cannot apply here.
    // The smallest real episode measured was 17 MB; 300 KB only excludes an error page.
    minBytes: 300000,
    // Decoys (2026-10-12): MovieBox rotated its notice clip on 2026-10-10 (now the 23 s "Update now.
    // Keep watching." clip 80da5272…) and the old hash stopped matching, so the clip played as the
    // episode on phones. Every decoy and promo they ever served sits under aoneroom.com/other/ (notice
    // clips 09-04 and 10-10, partner-banner videos 08-21); real video is on hakunaymatata.com
    // resource/ dash/ bt/. The folder rule catches the next rotation too. Captions (pacdn /other/*.srt)
    // never pass through this check.
    rejectUrlParts: ["b164fbfb4347792950bdfbfb563d39d9", "80da52722ee7de7a4303290af6783424", "aoneroom.com/other/"],
  },

  /*
   * The extra catalogue as part of our own catalogue.
   *
   * Each entry is one slice of MovieBox's library plus the answer to one question: where
   * does it belong in OUR app? `mapType` + `mapGenre` name one of our own category pages
   * (`mapGenre` is the TMDB genre id, 0 for "All Films" / "All Series"), and that page
   * lists our titles first and then the titles from this slice that we do not have — so a
   * viewer never meets a section named after somebody else, and a title only they carry
   * still turns up in the right category. `extra: true` is for a slice we own no category
   * for at all (TMDB has no Anime, Biography or Sport genre): it is listed as a category of
   * its own, named the way they name it. `adult: true` puts it behind the 18+ entry, which
   * Family Mode does not show at all.
   *
   * Two rules from measurement on 2026-09-12, both load-bearing:
   *  • every `genre` string below was checked against the live API for that section and
   *    returns a full page; a name they do not know returns zero rows, so none are invented
   *    (their "Fantasy", "Superhero" and "Teen" return nothing and are therefore absent);
   *  • their sections 4 and 5 are NOT anime and kids — 4 is audiobooks ("Biographies &
   *    Memoirs", "Computers & Technology") and 5 is nursery rhymes, and neither publishes a
   *    single playable file. They were on shelves in 1.1.8, nothing in them could play, and
   *    they are gone. Real anime is sections 1 and 2 under the genre "Anime".
   *
   * `home: false` is spelled out on every entry rather than left to a default, because a
   * phone still on 1.1.8 defaults a non-adult row to ON home — and home is now the
   * gateway's own hero and rows and nothing else, on every version. `rails: []` remains the
   * kill switch for the whole thing.
   */
  rails: [
    // Our own pages, filled in: "All Films" and "All Series" have no genre of their own.
    { id: "mb-all-movie", title: "Films", subjectType: 1, mapType: "movie", mapGenre: 0, home: false },
    { id: "mb-all-tv", title: "Series", subjectType: 2, mapType: "tv", mapGenre: 0, home: false },
    // One slice per film genre we own, matched to that genre by TMDB id.
    { id: "mb-m-action", title: "Action", subjectType: 1, genre: "Action", mapType: "movie", mapGenre: 28, home: false },
    { id: "mb-m-adventure", title: "Adventure", subjectType: 1, genre: "Adventure", mapType: "movie", mapGenre: 12, home: false },
    { id: "mb-m-animation", title: "Animation", subjectType: 1, genre: "Animation", mapType: "movie", mapGenre: 16, home: false },
    { id: "mb-m-comedy", title: "Comedy", subjectType: 1, genre: "Comedy", mapType: "movie", mapGenre: 35, home: false },
    { id: "mb-m-crime", title: "Crime", subjectType: 1, genre: "Crime", mapType: "movie", mapGenre: 80, home: false },
    { id: "mb-m-documentary", title: "Documentary", subjectType: 1, genre: "Documentary", mapType: "movie", mapGenre: 99, home: false },
    { id: "mb-m-drama", title: "Drama", subjectType: 1, genre: "Drama", mapType: "movie", mapGenre: 18, home: false },
    { id: "mb-m-family", title: "Family", subjectType: 1, genre: "Family", mapType: "movie", mapGenre: 10751, home: false },
    { id: "mb-m-history", title: "History", subjectType: 1, genre: "History", mapType: "movie", mapGenre: 36, home: false },
    { id: "mb-m-horror", title: "Horror", subjectType: 1, genre: "Horror", mapType: "movie", mapGenre: 27, home: false },
    { id: "mb-m-music", title: "Music", subjectType: 1, genre: "Music", mapType: "movie", mapGenre: 10402, home: false },
    { id: "mb-m-mystery", title: "Mystery", subjectType: 1, genre: "Mystery", mapType: "movie", mapGenre: 9648, home: false },
    { id: "mb-m-romance", title: "Romance", subjectType: 1, genre: "Romance", mapType: "movie", mapGenre: 10749, home: false },
    { id: "mb-m-science-fiction", title: "Science fiction", subjectType: 1, genre: "Sci-Fi", mapType: "movie", mapGenre: 878, home: false },
    { id: "mb-m-thriller", title: "Thriller", subjectType: 1, genre: "Thriller", mapType: "movie", mapGenre: 53, home: false },
    { id: "mb-m-war", title: "War", subjectType: 1, genre: "War", mapType: "movie", mapGenre: 10752, home: false },
    { id: "mb-m-western", title: "Western", subjectType: 1, genre: "Western", mapType: "movie", mapGenre: 37, home: false },
    // The same for the series genres we own.
    { id: "mb-t-action-and-adventure", title: "Action and adventure", subjectType: 2, genre: "Action", mapType: "tv", mapGenre: 10759, home: false },
    { id: "mb-t-animation", title: "Animation", subjectType: 2, genre: "Animation", mapType: "tv", mapGenre: 16, home: false },
    { id: "mb-t-comedy", title: "Comedy", subjectType: 2, genre: "Comedy", mapType: "tv", mapGenre: 35, home: false },
    { id: "mb-t-crime", title: "Crime", subjectType: 2, genre: "Crime", mapType: "tv", mapGenre: 80, home: false },
    { id: "mb-t-documentary", title: "Documentary", subjectType: 2, genre: "Documentary", mapType: "tv", mapGenre: 99, home: false },
    { id: "mb-t-drama", title: "Drama", subjectType: 2, genre: "Drama", mapType: "tv", mapGenre: 18, home: false },
    { id: "mb-t-family", title: "Family", subjectType: 2, genre: "Family", mapType: "tv", mapGenre: 10751, home: false },
    { id: "mb-t-kids", title: "Kids", subjectType: 2, genre: "Kids", mapType: "tv", mapGenre: 10762, home: false },
    { id: "mb-t-mystery", title: "Mystery", subjectType: 2, genre: "Mystery", mapType: "tv", mapGenre: 9648, home: false },
    { id: "mb-t-news", title: "News", subjectType: 2, genre: "News", mapType: "tv", mapGenre: 10763, home: false },
    { id: "mb-t-reality", title: "Reality", subjectType: 2, genre: "Reality-TV", mapType: "tv", mapGenre: 10764, home: false },
    { id: "mb-t-sci-fi-and-fantasy", title: "Sci-fi and fantasy", subjectType: 2, genre: "Sci-Fi", mapType: "tv", mapGenre: 10765, home: false },
    { id: "mb-t-soap", title: "Soap", subjectType: 2, genre: "Soap", mapType: "tv", mapGenre: 10766, home: false },
    { id: "mb-t-talk", title: "Talk", subjectType: 2, genre: "Talk Show", mapType: "tv", mapGenre: 10767, home: false },
    { id: "mb-t-war-and-politics", title: "War and politics", subjectType: 2, genre: "War", mapType: "tv", mapGenre: 10768, home: false },
    { id: "mb-t-western", title: "Western", subjectType: 2, genre: "Western", mapType: "tv", mapGenre: 37, home: false },
    // Categories we do not own at all, so they are listed on their own. TMDB has no
    // Anime genre and no Biography or Sport genre; MovieBox filters on all three.
    { id: "mb-anime", title: "Anime", subjectType: 1, genre: "Anime", extra: true, home: false },
    { id: "mb-anime-tv", title: "Anime series", subjectType: 2, genre: "Anime", extra: true, home: false },
    { id: "mb-biography", title: "Biography", subjectType: 1, genre: "Biography", extra: true, home: false },
    { id: "mb-biography-tv", title: "Biography series", subjectType: 2, genre: "Biography", extra: true, home: false },
    { id: "mb-sport", title: "Sport", subjectType: 1, genre: "Sport", extra: true, home: false },
    { id: "mb-sport-tv", title: "Sport series", subjectType: 2, genre: "Sport", extra: true, home: false },
    // 18+ : behind its own entry, never on a page a child can reach.
    { id: "mb-erotic", title: "Erotic films", subjectType: 1, genre: "Erotic", adult: true, home: false },
    { id: "mb-hot", title: "Hot", subjectType: 1, genre: "Hot", adult: true, home: false },
    { id: "mb-adult", title: "Adult films", subjectType: 1, genre: "Adult", adult: true, home: false },
    { id: "mb-erotic-tv", title: "Erotic series", subjectType: 2, genre: "Erotic", adult: true, home: false },
    { id: "mb-adult-tv", title: "Adult series", subjectType: 2, genre: "Adult", adult: true, home: false },
  ],
};

/* ==================== NATIONAL CATEGORIES (2026-09-14) ====================
 * The owner's report was that their app has categories ours does not — "Bengali Cinema"
 * was his example — and that ours could only find those titles by searching for them.
 *
 * The reason was that we had no way to ask for them. Their list endpoint was believed to
 * filter on genre alone, and it does reject every language and nationality spelled as a
 * genre ("Bengali", "Bangla", "Hindi", "Tamil" all return zero rows). It turns out to
 * accept a `country` field as well, and that field is easy to get wrong in the worst
 * possible way: the rows it returns all carry `countryName`, and sending `countryName`
 * back is accepted, answers 200, and is silently ignored — you get the general catalogue,
 * looking exactly like a filtered one. Plain `country` is the field that works.
 *
 * Measured on 2026-09-14 before any of this was written, two pages per country, and then
 * to the paging cap for the ones below: 100% of rows came back from the country asked for
 * (Bangladesh 196 films and 162 series, India 240 and 240, Korea, Japan, Nigeria, Turkey,
 * Pakistan, Thailand, Indonesia, Philippines, Egypt all likewise). Countries their server
 * does not know return zero rows rather than an error — Vietnam, Taiwan and
 * "Hongkong, China" all do — so, exactly as with genres, nothing here is invented: every
 * name below was checked against the live API and returns a full page.
 *
 * Names are ours, not theirs. "Bengali Cinema" is what the owner calls it.
 *
 * WHY THESE ARE SERVED SEPARATELY, AND ONLY TO 1.2.0 AND LATER
 * ------------------------------------------------------------------------
 * A build that predates the app-side support parses `id`, `title`, `subjectType`, `genre`
 * and the flags, and ignores any field it does not know — including `country`. So an older
 * phone handed one of these rows would show a shelf headed "Bengali Cinema" and fill it
 * with the unfiltered catalogue: American films under a Bangladeshi heading. Bumping the
 * recipe's own `version` is not the answer either, because the app refuses a recipe from
 * the future outright and would lose the whole library rather than one shelf.
 *
 * So the gate is the app version in the User-Agent, which every build already sends. An
 * older phone gets byte-for-byte the recipe it gets today; these rows exist only for the
 * build that understands them. That also makes this deploy safe to ship before the
 * release, because for every phone in the field today it changes nothing at all.
 */
const MB_COUNTRY_RAILS = [
  { id: "mb-c-bd", title: "Bengali Cinema", subjectType: 1, country: "Bangladesh", extra: true, home: true },
  { id: "mb-c-bd-tv", title: "Bengali Series", subjectType: 2, country: "Bangladesh", extra: true, home: true },
  { id: "mb-c-in", title: "Indian Cinema", subjectType: 1, country: "India", extra: true, home: true },
  { id: "mb-c-in-tv", title: "Indian Series", subjectType: 2, country: "India", extra: true, home: true },
  { id: "mb-c-pk", title: "Pakistani Cinema", subjectType: 1, country: "Pakistan", extra: true, home: false },
  { id: "mb-c-pk-tv", title: "Pakistani Drama", subjectType: 2, country: "Pakistan", extra: true, home: true },
  { id: "mb-c-kr-tv", title: "Korean Drama", subjectType: 2, country: "Korea", extra: true, home: true },
  { id: "mb-c-kr", title: "Korean Cinema", subjectType: 1, country: "Korea", extra: true, home: false },
  { id: "mb-c-jp", title: "Japanese Cinema", subjectType: 1, country: "Japan", extra: true, home: false },
  { id: "mb-c-jp-tv", title: "Japanese Series", subjectType: 2, country: "Japan", extra: true, home: false },
  { id: "mb-c-tr-tv", title: "Turkish Drama", subjectType: 2, country: "Turkey", extra: true, home: true },
  { id: "mb-c-th-tv", title: "Thai Drama", subjectType: 2, country: "Thailand", extra: true, home: false },
  { id: "mb-c-cn-tv", title: "Chinese Drama", subjectType: 2, country: "China", extra: true, home: false },
  { id: "mb-c-id", title: "Indonesian Cinema", subjectType: 1, country: "Indonesia", extra: true, home: false },
  { id: "mb-c-ph", title: "Filipino Cinema", subjectType: 1, country: "Philippines", extra: true, home: false },
  { id: "mb-c-ng", title: "Nollywood", subjectType: 1, country: "Nigeria", extra: true, home: false },
  { id: "mb-c-eg", title: "Arabic Cinema", subjectType: 1, country: "Egypt", extra: true, home: false },
];

/* ==================== THEIR OWN SECTIONS (2026-09-15) ====================
 * The owner's rule is that nothing MovieBox has may quietly go missing from our app. Their
 * mobile home carries 18 tabs, measured from `subject-api/home-tab` on 2026-09-15: Trending,
 * Movie, TV, TV Channel, Anime, Midnight, ShortTV, Football, Live, Kids, Education, Music,
 * BuzzBox, Indian, Hindi, Tamil, Telugu, Game. Films, series, anime, the 18+ shelf, the
 * national shelves and the dubbed languages are already covered above. These are the rest.
 *
 * Their library is addressed by `subjectType`, and the meaning of each number was measured
 * rather than assumed, one page per number through `subject-api/list`:
 *   1 films   2 series   3 empty   4 podcasts   5 nursery rhymes / school videos
 *   6 music   7 short dramas   8 games   9 sport   10 cooking   11-13 empty
 *
 * WHAT IS HERE, AND THE PROOF IT PLAYS
 * ------------------------------------------------------------------------
 * Five pages were read for each number below and three random subjects from each were
 * resolved to a real file on 2026-09-15: music 3/3, games 3/3, sport 3/3, cooking 3/3, on
 * top of an earlier 60-subject sample per section that came back 60/60 for all four. So
 * every shelf added here is a shelf that plays.
 *
 * WHAT IS DELIBERATELY NOT HERE
 * ------------------------------------------------------------------------
 * Education (subjectType 5) and podcasts (subjectType 4) are left out, and this is the
 * second time that decision has been made from measurement: 1.1.8 shipped them, nothing in
 * them could play, and they were removed. Re-measured on 2026-09-15 before writing this,
 * 15 random subjectType 5 rows: 0 playable, every one carrying `type: 1` detectors only and
 * no signed file. Note that `hasResource` says **true** on all 15 — their own flag is wrong
 * here, so it cannot be used to decide this and the detector type has to be.
 *
 * Kids is not missing by leaving 5 out. MovieBox's own TV app Kids tab was read the same
 * day and serves subjectType 1 and 2 only — real children's films and series, which our
 * Kids, Family and Animation categories already carry.
 *
 * ShortTV is not here either, because it is not a shelf: it is the Clips screen, and it is
 * served from the `tv` block of the recipe, which is the only path that yields a playable
 * short.
 *
 * `extra: true` because we own no category for any of these, so each is listed under the
 * name they use, and the tailoring below puts them on Home. Gated to 1.2.1 and later: a
 * phone on 1.2.0 has no screen for a music video or a match and would file them in with
 * films, so it keeps getting byte-for-byte the recipe it gets today.
 */
const MB_SECTION_RAILS = [
  // Music is a category of its own but deliberately NOT on Home, and this is measured, not
  // squeamishness: 300 rows of their section 6 were read on 2026-09-15 and two of them are
  // softcore ("Desi Indian bhabhi hot scene…", "Sexy office Girl Hot Romance…", both filed
  // by them under genre "Hip Hop & Rap", country Pakistan). Their own kid flag reads
  // restrictKid: 0 on both — in the subject detail as well as the list row — so neither our
  // 18+ shelf nor Family Mode can catch them, because there is nothing to catch them by.
  // 0.7% of a shelf is small; the front page of the app is not the place to find out. The
  // whole section is still reachable under Categories, so nothing of theirs is lost, and
  // flipping this to `home: true` is a worker deploy if the owner wants it there anyway.
  { id: "mb-music", title: "Music", subjectType: 6, extra: true, home: false },
  { id: "mb-football", title: "Sports", subjectType: 9, extra: true, home: true },
  { id: "mb-game", title: "Gaming", subjectType: 8, extra: true, home: true },
  { id: "mb-food", title: "Food and Cooking", subjectType: 10, extra: true, home: true },
  // Two of their tabs are a genre inside their sport section, so they cost us a row each
  // rather than a screen. Cricket is the tab the owner photographed; FightZone is theirs
  // too (their menu calls it 🤼FightZone, tabCode "Wrestling"). Three pages read and two
  // random subjects resolved to a real file for each on 2026-09-15.
  { id: "mb-cricket", title: "Cricket", subjectType: 9, genre: "Cricket", extra: true, home: true },
  { id: "mb-wrestling", title: "FightZone", subjectType: 9, genre: "Wrestling", extra: true, home: true },
];


/* ==================== HOME AS THEY ARRANGE IT (v4, 2026-09-15) ====================
 * The owner's instruction for 1.2.1: from the home page down, our older sources and TMDB
 * are out of sight and MovieBox alone runs the app — arranged the way MovieBox arranges
 * itself (their tabs, their categories, their sub-categories) — and able to come back
 * exactly as it was at any moment.
 *
 * HOW THEIR ARRANGEMENT WAS OBTAINED, AND WHY IT IS NOT A GUESS
 * ---------------------------------------------------------------------------------
 * Their app's home is served per tab by `GET /wefeed-mobile-bff/tab-operating?tabId=N`
 * (measured 2026-09-15; it had been missed by every earlier session). Two things came out
 * of reading all nineteen of their tabs:
 *
 *  1. Their named categories are filter queries, not opaque lists. Every FILTER chip in
 *     their own tabs carries `filterType={"classify":…,"country":…,"genre":…,"sort":…,
 *     "year":…}` — so "Hollywood" IS `country: United States`, "Bollywood" IS
 *     `country: India`, "Bengali" IS `classify: Bengali dub`. That is why every shelf below
 *     is a query their own app would run, and why every one of them pages to the end
 *     instead of stopping at ten items.
 *  2. Their curated charts (TOP Movies, Cinema, New Release …) hold exactly 16 items and
 *     cannot be paged: `tab-operating` ignores `page`, `subject-api/list` ignores the
 *     `categoryId` those charts carry, and 40+ endpoint names around `ranking-list`,
 *     `category` and `operating` all 404. Their web BFF answers `/ranking-list` but serves
 *     the web's own charts (zero overlap with the app's). So a curated chart is not
 *     something we can honestly offer as an endless shelf, and none is copied here.
 *
 * EVERY SHELF BELOW WAS MEASURED BEFORE IT WAS WRITTEN (2026-09-15)
 * ---------------------------------------------------------------------------------
 * 136 candidate shelves, three pages each, then per shelf: is every row really of the
 * subjectType asked for, did `country` really filter (rows' own countryName), did
 * `classify` really filter (title tag and language field), did `genre` really filter, how
 * many rows have `hasResource`, are there duplicates across pages, and do two random
 * subjects of that shelf really resolve to a playable file (a film on its own detectors, a
 * series through season-info + play-info on episode 1 — a series never carries a file at
 * subject level, which is a trap that made an earlier check call every series dead).
 *
 * Result: 134 shelves shipped, 2 dropped for being empty (India+Reality-TV, Hot series).
 * A handful carry a measured note where their own filing differs from their own display
 * string (a title they file under Thriller can show "Crime" in its genre line, and their
 * `country: China` includes `Hongkong, China`); those are their classifications, not our
 * mistakes, and the share is on the record beside the row.
 *
 * `classify` is the field that makes a language category possible and it is the most
 * dangerous field on this endpoint: a value they do not know is accepted, answers 200 and
 * is silently ignored, so "Marathi" would fill with the general catalogue. Eight values
 * were proven real (Hindi, Bengali, Tamil, Telugu, Punjabi, Malayalam, Kannada, English);
 * twelve more were proven fake and are absent. Nothing here may be added without the same
 * measurement.
 *
 * SAFETY: this whole block is served only to 1.2.1 and later. Every phone in the field
 * today gets byte-for-byte the recipe it gets now, because an older build would misread
 * `classify`, `sort` and `tabs` and could show a language shelf full of the wrong language.
 */
const MB_RAILS_V4 = [
  { id: "h-trend-movie", title: "Trending Movies", subjectType: 1, sort: "ForYou", tab: "home", home: true, extra: true },
  { id: "h-trend-tv", title: "Trending Series", subjectType: 2, sort: "ForYou", tab: "home", home: true, extra: true },
  { id: "h-new-movie", title: "New Release Movies", subjectType: 1, sort: "Latest", tab: "home", home: true, extra: true },
  { id: "h-new-tv", title: "New Release Series", subjectType: 2, sort: "Latest", tab: "home", home: true, extra: true },
  { id: "h-bolly", title: "Bollywood", subjectType: 1, country: "India", sort: "ForYou", tab: "home", home: true, extra: true },
  { id: "h-holly", title: "Hollywood", subjectType: 1, country: "United States", sort: "ForYou", tab: "home", home: true, extra: true },
  { id: "h-bn-movie", title: "Bengali Movies", subjectType: 1, classify: "Bengali dub", tab: "home", home: true, extra: true },
  { id: "h-bn-tv", title: "Bengali Natok", subjectType: 2, classify: "Bengali dub", tab: "home", home: true, extra: true },
  { id: "h-bd", title: "Bangladeshi Cinema", subjectType: 1, country: "Bangladesh", classify: "Bengali dub", tab: "home", home: true, extra: true },
  { id: "h-hindi", title: "Hindi Dubbed", subjectType: 1, classify: "Hindi dub", tab: "home", home: true, extra: true },
  { id: "h-anime", title: "Anime", subjectType: 2, genre: "Anime", tab: "home", home: true, extra: true },
  { id: "h-kdrama", title: "K-Drama", subjectType: 2, country: "Korea", tab: "home", home: true, extra: true },
  { id: "h-turk", title: "Turkish Drama", subjectType: 2, country: "Turkey", tab: "home", home: true, extra: true },
  { id: "h-indian-drama", title: "Indian Drama", subjectType: 2, country: "India", tab: "home", home: true, extra: true },
  { id: "h-western-tv", title: "Western TV", subjectType: 2, country: "United States", tab: "home", home: true, extra: true },
  { id: "h-reality", title: "Reality TV", subjectType: 2, genre: "Reality-TV", tab: "home", home: true, extra: true },
  { id: "h-kids", title: "Kids", subjectType: 2, genre: "Kids", tab: "home", home: true, extra: true },
  { id: "m-all", title: "All Movies", subjectType: 1, sort: "ForYou", tab: "movie", home: false, extra: true },
  { id: "m-new", title: "New Release", subjectType: 1, sort: "Latest", tab: "movie", home: false, extra: true },
  { id: "m-g-action", title: "Action", subjectType: 1, genre: "Action", tab: "movie", home: false, extra: true },
  { id: "m-g-adventure", title: "Adventure", subjectType: 1, genre: "Adventure", tab: "movie", home: false, extra: true },
  { id: "m-g-animation", title: "Animation", subjectType: 1, genre: "Animation", tab: "movie", home: false, extra: true },
  { id: "m-g-comedy", title: "Comedy", subjectType: 1, genre: "Comedy", tab: "movie", home: false, extra: true },  // genre 93%: their own filing (a row's display genre can omit the one they filed it under)
  { id: "m-g-crime", title: "Crime", subjectType: 1, genre: "Crime", tab: "movie", home: false, extra: true },
  { id: "m-g-documentary", title: "Documentary", subjectType: 1, genre: "Documentary", tab: "movie", home: false, extra: true },
  { id: "m-g-drama", title: "Drama", subjectType: 1, genre: "Drama", tab: "movie", home: false, extra: true },
  { id: "m-g-family", title: "Family", subjectType: 1, genre: "Family", tab: "movie", home: false, extra: true },
  { id: "m-g-history", title: "History", subjectType: 1, genre: "History", tab: "movie", home: false, extra: true },
  { id: "m-g-horror", title: "Horror", subjectType: 1, genre: "Horror", tab: "movie", home: false, extra: true },
  { id: "m-g-music", title: "Music", subjectType: 1, genre: "Music", tab: "movie", home: false, extra: true },
  { id: "m-g-mystery", title: "Mystery", subjectType: 1, genre: "Mystery", tab: "movie", home: false, extra: true },
  { id: "m-g-romance", title: "Romance", subjectType: 1, genre: "Romance", tab: "movie", home: false, extra: true },
  { id: "m-g-sci-fi", title: "Sci-Fi", subjectType: 1, genre: "Sci-Fi", tab: "movie", home: false, extra: true },  // genre 93%: same
  { id: "m-g-thriller", title: "Thriller", subjectType: 1, genre: "Thriller", tab: "movie", home: false, extra: true },
  { id: "m-g-war", title: "War", subjectType: 1, genre: "War", tab: "movie", home: false, extra: true },
  { id: "m-g-western", title: "Western", subjectType: 1, genre: "Western", tab: "movie", home: false, extra: true },
  { id: "m-g-biography", title: "Biography", subjectType: 1, genre: "Biography", tab: "movie", home: false, extra: true },
  { id: "m-g-sport", title: "Sport", subjectType: 1, genre: "Sport", tab: "movie", home: false, extra: true },
  { id: "m-g-anime", title: "Anime", subjectType: 1, genre: "Anime", tab: "movie", home: false, extra: true },
  { id: "m-c-ng", title: "Nollywood", subjectType: 1, country: "Nigeria", tab: "movie", home: false, extra: true },
  { id: "m-c-pk", title: "Pakistani Movies", subjectType: 1, country: "Pakistan", tab: "movie", home: false, extra: true },
  { id: "m-c-id", title: "Indonesian Movies", subjectType: 1, country: "Indonesia", tab: "movie", home: false, extra: true },
  { id: "m-c-ph", title: "Filipino Movies", subjectType: 1, country: "Philippines", tab: "movie", home: false, extra: true },
  { id: "m-c-eg", title: "Arabic Movies", subjectType: 1, country: "Egypt", tab: "movie", home: false, extra: true },
  { id: "m-c-jp", title: "Japanese Movies", subjectType: 1, country: "Japan", tab: "movie", home: false, extra: true },
  { id: "m-c-kr", title: "Korean Movies", subjectType: 1, country: "Korea", tab: "movie", home: false, extra: true },
  { id: "m-c-cn", title: "Chinese Movies", subjectType: 1, country: "China", tab: "movie", home: false, extra: true },  // country 85%: their `China` filter includes `Hongkong, China`
  { id: "m-c-th", title: "Thai Movies", subjectType: 1, country: "Thailand", tab: "movie", home: false, extra: true },
  { id: "m-c-tr", title: "Turkish Movies", subjectType: 1, country: "Turkey", tab: "movie", home: false, extra: true },
  { id: "t-all", title: "All Series", subjectType: 2, sort: "ForYou", tab: "tv", home: false, extra: true },
  { id: "t-new", title: "New Release", subjectType: 2, sort: "Latest", tab: "tv", home: false, extra: true },
  { id: "t-g-action", title: "Action", subjectType: 2, genre: "Action", tab: "tv", home: false, extra: true },
  { id: "t-g-animation", title: "Animation", subjectType: 2, genre: "Animation", tab: "tv", home: false, extra: true },
  { id: "t-g-comedy", title: "Comedy", subjectType: 2, genre: "Comedy", tab: "tv", home: false, extra: true },
  { id: "t-g-crime", title: "Crime", subjectType: 2, genre: "Crime", tab: "tv", home: false, extra: true },
  { id: "t-g-documentary", title: "Documentary", subjectType: 2, genre: "Documentary", tab: "tv", home: false, extra: true },
  { id: "t-g-drama", title: "Drama", subjectType: 2, genre: "Drama", tab: "tv", home: false, extra: true },
  { id: "t-g-family", title: "Family", subjectType: 2, genre: "Family", tab: "tv", home: false, extra: true },
  { id: "t-g-horror", title: "Horror", subjectType: 2, genre: "Horror", tab: "tv", home: false, extra: true },
  { id: "t-g-mystery", title: "Mystery", subjectType: 2, genre: "Mystery", tab: "tv", home: false, extra: true },
  { id: "t-g-romance", title: "Romance", subjectType: 2, genre: "Romance", tab: "tv", home: false, extra: true },
  { id: "t-g-sci-fi", title: "Sci-Fi", subjectType: 2, genre: "Sci-Fi", tab: "tv", home: false, extra: true },
  { id: "t-g-thriller", title: "Thriller", subjectType: 2, genre: "Thriller", tab: "tv", home: false, extra: true },  // genre 92%: same
  { id: "t-g-war", title: "War", subjectType: 2, genre: "War", tab: "tv", home: false, extra: true },
  { id: "t-g-western", title: "Western", subjectType: 2, genre: "Western", tab: "tv", home: false, extra: true },  // subjectType 98%: two rows of theirs carry the other type
  { id: "t-g-reality-tv", title: "Reality TV", subjectType: 2, genre: "Reality-TV", tab: "tv", home: false, extra: true },
  { id: "t-g-soap", title: "Soap", subjectType: 2, genre: "Soap", tab: "tv", home: false, extra: true },
  { id: "t-g-talk-show", title: "Talk Show", subjectType: 2, genre: "Talk Show", tab: "tv", home: false, extra: true },
  { id: "t-g-news", title: "News", subjectType: 2, genre: "News", tab: "tv", home: false, extra: true },
  { id: "t-g-kids", title: "Kids", subjectType: 2, genre: "Kids", tab: "tv", home: false, extra: true },
  { id: "t-g-biography", title: "Biography", subjectType: 2, genre: "Biography", tab: "tv", home: false, extra: true },
  { id: "t-g-sport", title: "Sport", subjectType: 2, genre: "Sport", tab: "tv", home: false, extra: true },
  { id: "t-c-kr", title: "Korean Drama", subjectType: 2, country: "Korea", tab: "tv", home: false, extra: true },
  { id: "t-c-cn", title: "Chinese Drama", subjectType: 2, country: "China", tab: "tv", home: false, extra: true },
  { id: "t-c-jp", title: "Japanese Series", subjectType: 2, country: "Japan", tab: "tv", home: false, extra: true },
  { id: "t-c-th", title: "Thai Drama", subjectType: 2, country: "Thailand", tab: "tv", home: false, extra: true },
  { id: "t-c-tr", title: "Turkish Drama", subjectType: 2, country: "Turkey", tab: "tv", home: false, extra: true },
  { id: "t-c-pk", title: "Pakistani Drama", subjectType: 2, country: "Pakistan", tab: "tv", home: false, extra: true },
  { id: "t-c-us", title: "Western TV", subjectType: 2, country: "United States", tab: "tv", home: false, extra: true },
  { id: "t-c-in", title: "Indian Drama", subjectType: 2, country: "India", tab: "tv", home: false, extra: true },
  { id: "t-c-ng", title: "Nigerian Series", subjectType: 2, country: "Nigeria", tab: "tv", home: false, extra: true },
  { id: "t-c-eg", title: "Arabic Series", subjectType: 2, country: "Egypt", tab: "tv", home: false, extra: true },
  { id: "a-movie", title: "Anime Movies", subjectType: 1, genre: "Anime", tab: "anime", home: false, extra: true },
  { id: "a-tv", title: "Anime Series", subjectType: 2, genre: "Anime", tab: "anime", home: false, extra: true },
  { id: "a-jp", title: "Japan Animation", subjectType: 2, genre: "Animation", country: "Japan", tab: "anime", home: false, extra: true },  // genre 95%: their own filing
  { id: "a-us", title: "US Animation", subjectType: 2, genre: "Animation", country: "United States", tab: "anime", home: false, extra: true },
  { id: "a-in", title: "India Animation", subjectType: 2, genre: "Animation", country: "India", tab: "anime", home: false, extra: true },
  { id: "a-cn", title: "China Animation", subjectType: 2, genre: "Animation", country: "China", tab: "anime", home: false, extra: true },
  { id: "i-movie", title: "Indian Movies", subjectType: 1, country: "India", sort: "ForYou", tab: "indian", home: false, extra: true },
  { id: "i-tv", title: "Indian Series", subjectType: 2, country: "India", sort: "ForYou", tab: "indian", home: false, extra: true },
  { id: "i-g-crime", title: "Crime", subjectType: 2, genre: "Crime", country: "India", tab: "indian", home: false, extra: true },
  { id: "i-g-romance", title: "Romance", subjectType: 2, genre: "Romance", country: "India", tab: "indian", home: false, extra: true },
  { id: "i-g-comedy", title: "Comedy", subjectType: 2, genre: "Comedy", country: "India", tab: "indian", home: false, extra: true },
  { id: "i-g-action", title: "Action", subjectType: 2, genre: "Action", country: "India", tab: "indian", home: false, extra: true },
  { id: "i-g-thriller", title: "Thriller", subjectType: 2, genre: "Thriller", country: "India", tab: "indian", home: false, extra: true },
  { id: "i-g-horror", title: "Horror", subjectType: 2, genre: "Horror", country: "India", tab: "indian", home: false, extra: true },
  { id: "i-g-mystery", title: "Mystery", subjectType: 2, genre: "Mystery", country: "India", tab: "indian", home: false, extra: true },
  { id: "b-movie", title: "Bengali Movies", subjectType: 1, classify: "Bengali dub", tab: "bengali", home: false, extra: true },
  { id: "b-natok", title: "Bengali Natok", subjectType: 2, classify: "Bengali dub", tab: "bengali", home: false, extra: true },
  { id: "b-bd", title: "Bangladeshi Cinema", subjectType: 1, country: "Bangladesh", classify: "Bengali dub", tab: "bengali", home: false, extra: true },
  { id: "b-bd-tv", title: "Bangladeshi Series", subjectType: 2, country: "Bangladesh", classify: "Bengali dub", tab: "bengali", home: false, extra: true },
  { id: "b-kolkata", title: "Kolkata Bangla", subjectType: 1, country: "India", classify: "Bengali dub", tab: "bengali", home: false, extra: true },
  { id: "b-new", title: "New Bengali", subjectType: 1, classify: "Bengali dub", sort: "Latest", tab: "bengali", home: false, extra: true },
  { id: "l-hindi-m", title: "Hindi Movies", subjectType: 1, classify: "Hindi dub", tab: "lang", home: false, extra: true },
  { id: "l-hindi-t", title: "Hindi Series", subjectType: 2, classify: "Hindi dub", tab: "lang", home: false, extra: true },
  { id: "l-tamil-m", title: "Tamil Movies", subjectType: 1, classify: "Tamil dub", tab: "lang", home: false, extra: true },
  { id: "l-tamil-t", title: "Tamil Series", subjectType: 2, classify: "Tamil dub", tab: "lang", home: false, extra: true },
  { id: "l-telugu-m", title: "Telugu Movies", subjectType: 1, classify: "Telugu dub", tab: "lang", home: false, extra: true },
  { id: "l-telugu-t", title: "Telugu Series", subjectType: 2, classify: "Telugu dub", tab: "lang", home: false, extra: true },
  { id: "l-punjabi-m", title: "Punjabi Movies", subjectType: 1, classify: "Punjabi dub", tab: "lang", home: false, extra: true },
  { id: "l-punjabi-t", title: "Punjabi Series", subjectType: 2, classify: "Punjabi dub", tab: "lang", home: false, extra: true },
  { id: "l-malayalam-m", title: "Malayalam Movies", subjectType: 1, classify: "Malayalam dub", tab: "lang", home: false, extra: true },
  { id: "l-malayalam-t", title: "Malayalam Series", subjectType: 2, classify: "Malayalam dub", tab: "lang", home: false, extra: true },
  { id: "l-kannada-m", title: "Kannada Movies", subjectType: 1, classify: "Kannada dub", tab: "lang", home: false, extra: true },
  { id: "l-kannada-t", title: "Kannada Series", subjectType: 2, classify: "Kannada dub", tab: "lang", home: false, extra: true },
  { id: "l-english-m", title: "English Movies", subjectType: 1, classify: "English dub", tab: "lang", home: false, extra: true },
  { id: "l-english-t", title: "English Series", subjectType: 2, classify: "English dub", tab: "lang", home: false, extra: true },
  { id: "l-bengali-m", title: "Bengali Movies", subjectType: 1, classify: "Bengali dub", tab: "lang", home: false, extra: true },
  { id: "l-bengali-t", title: "Bengali Series", subjectType: 2, classify: "Bengali dub", tab: "lang", home: false, extra: true },
  { id: "k-tv", title: "Kids Series", subjectType: 2, genre: "Kids", tab: "kids", home: false, extra: true },
  { id: "k-family", title: "Family Movies", subjectType: 1, genre: "Family", tab: "kids", home: false, extra: true },  // genre 95%: their own filing
  { id: "k-anim", title: "Animation Movies", subjectType: 1, genre: "Animation", tab: "kids", home: false, extra: true },
  { id: "k-anim-tv", title: "Animation Series", subjectType: 2, genre: "Animation", tab: "kids", home: false, extra: true },
  { id: "s-sports", title: "Sports", subjectType: 9, tab: "sports", home: false, extra: true },
  { id: "s-cricket", title: "Cricket", subjectType: 9, genre: "Cricket", tab: "sports", home: false, extra: true },
  { id: "s-fight", title: "FightZone", subjectType: 9, genre: "Wrestling", tab: "sports", home: false, extra: true },
  { id: "s-football", title: "Football", subjectType: 9, genre: "Football", tab: "sports", home: false, extra: true },
  { id: "g-game", title: "Gaming", subjectType: 8, tab: "game", home: false, extra: true },
  { id: "g-food", title: "Food and Cooking", subjectType: 10, tab: "game", home: false, extra: true },
  { id: "x-m-erotic", title: "Erotic Movies", subjectType: 1, genre: "Erotic", tab: "adult", home: false, adult: true, extra: true },
  { id: "x-t-erotic", title: "Erotic Series", subjectType: 2, genre: "Erotic", tab: "adult", home: false, adult: true, extra: true },
  { id: "x-m-hot", title: "Hot Movies", subjectType: 1, genre: "Hot", tab: "adult", home: false, adult: true, extra: true },
  { id: "x-m-adult", title: "Adult Movies", subjectType: 1, genre: "Adult", tab: "adult", home: false, adult: true, extra: true },
  { id: "x-t-adult", title: "Adult Series", subjectType: 2, genre: "Adult", tab: "adult", home: false, adult: true, extra: true },
];

/*
 * Their own hand-curated shelves, for builds that can read them (1.2.2 adds `srcTab`/`cat`
 * to the rail shape; an older build fed one of these would run it through subject/filter,
 * whose habit of silently ignoring unknown fields would put the GENERAL catalogue under a
 * Midnight name — so these ship only to 1.2.2+, see the recipe handler).
 *
 * Every title and category id below is read off their live tab pages (tab 37 = FightZone,
 * tab 9 = Midnight, 2026-09-16), not composed: a rail finds its shelf by this exact
 * trimmed title, and a `cat` is the `category=` of that shelf's own deeplink, paged by
 * their unsigned h5 ranking endpoint.
 *
 * CORRECTED 2026-09-16: an earlier session recorded that the three shelves whose deeplinks
 * carry `categoryType=` instead of `category=` (Late-night Shorts, Chinese 18+, Porn Top
 * Videos) had no endpoint behind them and capped them at the ten rows their tab page
 * serves. Measured again on 2026-09-16, the same h5 ranking endpoint pages a `categoryType`
 * id perfectly — twenty rows a page, no repeats, to page three on both kinds — so all
 * thirteen Midnight shelves now page like the rest. Nothing here is a guessed id: each one
 * is read off that shelf's own deeplink.
 */
const MB_RAILS_FIGHT = [
  { id: "fz-cena", title: "Fight Stars: Cena Action Night", subjectType: 9, srcTab: 37, tab: "fight", home: false, extra: true },
  { id: "fz-hot", title: "Hot Fight Moments", subjectType: 9, srcTab: 37, tab: "fight", home: false, extra: true },
  { id: "fz-swg", title: "SWG Moments", subjectType: 9, srcTab: 37, tab: "fight", home: false, extra: true },
  { id: "fz-women", title: "Women’s Ring Showdowns", subjectType: 9, srcTab: 37, tab: "fight", home: false, extra: true },
  { id: "fz-wild", title: "Wild Wrestling Secrets", subjectType: 9, srcTab: 37, tab: "fight", home: false, extra: true },
  // The tab's own catalogue slice closes the page: everything wrestling, paged without end.
  { id: "fz-all", title: "All Wrestling", subjectType: 9, genre: "Wrestling", tab: "fight", home: false, extra: true },
];

const MB_RAILS_MIDNIGHT = [
  { id: "mn-ullu-d", title: "UllU Drama List", subjectType: 2, srcTab: 9, cat: "7462810956096595192", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-ullu-m", title: "UllU Movie List", subjectType: 1, srcTab: 9, cat: "3613148068369032104", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-late", title: "Late-night Shorts", subjectType: 7, srcTab: 9, cat: "4283712533380449360", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-hentai", title: "Hentai Anime", subjectType: 2, srcTab: 9, cat: "1846783103277105520", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-indian", title: "Indian 18+", subjectType: 1, srcTab: 9, cat: "4534646032008989032", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-japan", title: "Japanese 18+", subjectType: 1, srcTab: 9, cat: "7364316894532720656", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-korea", title: "Korea 18+", subjectType: 1, srcTab: 9, cat: "4105487575106966448", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-china", title: "Chinese 18+", subjectType: 1, srcTab: 9, cat: "3628141198977782704", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-vivamax", title: "Vivamax Movies", subjectType: 1, srcTab: 9, cat: "8170622407217234072", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-tbonx", title: "Tbonx Collection", subjectType: 1, srcTab: 9, cat: "4543422163096946912", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-cinepop", title: "Cinepop Collection", subjectType: 1, srcTab: 9, cat: "8805880198798493664", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-dramas", title: "18+ Dramas", subjectType: 1, srcTab: 9, cat: "8448366367312612120", tab: "adult", adult: true, home: false, extra: true },
  { id: "mn-porntop", title: "Porn Top Videos", subjectType: 1, srcTab: 9, cat: "301656201790643456", tab: "adult", adult: true, home: false, extra: true },
];

/** 1.2.2+: the same rails with their curated shelves woven in — FightZone as its own tab,
 *  and Midnight's named collections ahead of the plain genre listings. */
const MB_RAILS_V5 = [
  ...MB_RAILS_V4.filter((r) => r.tab !== "adult"),
  ...MB_RAILS_FIGHT,
  ...MB_RAILS_MIDNIGHT,
  ...MB_RAILS_V4.filter((r) => r.tab === "adult"),
];

const MB_TABS_V4 = [
  { id: "home", title: "Home" },
  { id: "movie", title: "Movies" },
  { id: "tv", title: "Series" },
  { id: "anime", title: "Anime" },
  { id: "indian", title: "Indian" },
  { id: "bengali", title: "Bengali" },
  { id: "lang", title: "Languages" },
  { id: "kids", title: "Kids" },
  { id: "sports", title: "Sports" },
  { id: "game", title: "Game" },
  { id: "adult", title: "18+" },
];

/** 1.2.2+: FightZone stands as its own tab, the way the original carries it (their tab 37). */
const MB_TABS_V5 = [
  { id: "home", title: "Home" },
  { id: "movie", title: "Movies" },
  { id: "tv", title: "Series" },
  { id: "anime", title: "Anime" },
  { id: "indian", title: "Indian" },
  { id: "bengali", title: "Bengali" },
  { id: "lang", title: "Languages" },
  { id: "kids", title: "Kids" },
  { id: "sports", title: "Sports" },
  { id: "fight", title: "FightZone" },
  { id: "game", title: "Game" },
  { id: "adult", title: "Midnight" },
];

/* ==================== 1.2.3: THEIR TABS, ALL OF THEM (2026-09-16) ====================
 * The owner's report: *"Moviebox এর প্রতিটা Tab এর যেরকম Catagory এবংকি Catagory এর Sub
 * Catagory থাকলে সেগুলোও সব থাকবে কিন্তু এখনো সব নেওয়া হয় নাই"*.
 *
 * MEASURED FIRST (their bottom-tab + tab-operating + filter-items, 2026-09-16)
 * ---------------------------------------------------------------------------------
 * Their Home carries nineteen sub-tabs and their bottom bar carries Fight Zone
 * (operateTabId 37) beside Home, NovelHub, Downloads and Me. Of the nineteen:
 *
 *  • Trending 1, Movie 2, TV 5, Cricket 32, Anime 8, Midnight 9, Football 33, Kids 23,
 *    Education 3, Music 4, Indian 20, Game 11 are `OperateTab`s — `tab-operating?tabId=N`
 *    answers each with its own named shelves (Trending 18, Education 29, Anime 13,
 *    Midnight 13, Indian 12 … counted on 2026-09-16). Those tabs therefore carry their
 *    own tab id below and the app draws every shelf they hold, live, in their order.
 *
 *  • Hindi 15, Tamil 24 and Telugu 25 are `SubjTab`s and MUST NOT be asked that way:
 *    `tab-operating` answers all three with the TRENDING page, the identical eighteen
 *    shelves (verified for each of the three). Their app renders those tabs as a filtered
 *    catalogue, so ours do too — `classify: "<Language> dub"`, which is their own filter
 *    value out of `filter-items`. Wiring them to their tab id would have put Trending's
 *    rows under a language name, which is precisely the "one category's titles inside
 *    another" the owner reported.
 *
 *  • Not carried, and why: NovelHub and 😂BuzzBox — the owner asked for neither
 *    ("NovelHub ও buzzbox লাগবেই না"); Live 27 and TV Channel 42 — deferred by the owner
 *    to after this release ("Live ও Mango TV এর ট্যাবগুলো এইগুলোর পরে করবো"); ShortTV 13
 *    and Music 4 — they are their own sections at the bottom of our app already, and the
 *    owner's own rule is that the same thing must not be in two places.
 *
 * Playability was measured before a tab was added, never assumed: three subjects from
 * each of Education (type 5), Game (8), Cricket and Football (9), Music (6) and ShortTV (7)
 * were resolved through play-info on 2026-09-16 — Game, Cricket, Football, Music and
 * ShortTV answered with real streams for every one, Education for some of them (their own
 * tab has the same rows, so they are carried as they are rather than hidden).
 */
const MB_TABS_V6 = [
  { id: "home", title: "Home", srcTab: 1 },
  { id: "movie", title: "Movies", srcTab: 2 },
  { id: "tv", title: "Series", srcTab: 5 },
  { id: "anime", title: "Anime", srcTab: 8 },
  { id: "indian", title: "Indian", srcTab: 20 },
  { id: "hindi", title: "Hindi" },
  { id: "bengali", title: "Bengali" },
  { id: "tamil", title: "Tamil" },
  { id: "telugu", title: "Telugu" },
  { id: "lang", title: "Languages" },
  { id: "kids", title: "Kids", srcTab: 23 },
  { id: "education", title: "Education", srcTab: 3 },
  { id: "cricket", title: "Cricket", srcTab: 32 },
  { id: "football", title: "Football", srcTab: 33 },
  { id: "fight", title: "Fight Zone", srcTab: 37 },
  { id: "sports", title: "Sports" },
  { id: "game", title: "Game", srcTab: 11 },
  { id: "adult", title: "Midnight", srcTab: 9, adult: true },
];

/* One language tab per language they carry as a tab of its own, built the way their own
 * SubjTab is: their `classify` filter value, which is the one field of theirs that means
 * "this audio edition" (`filter-items` lists them: "Hindi dub", "Tamil dub", …). Genres are
 * their own genre names, so each row is a query their app would run. */
const MB_LANG_TABS = [
  { tab: "hindi", classify: "Hindi dub", prefix: "lt-hi" },
  { tab: "tamil", classify: "Tamil dub", prefix: "lt-ta" },
  { tab: "telugu", classify: "Telugu dub", prefix: "lt-te" },
];

const MB_RAILS_LANG_TABS = MB_LANG_TABS.flatMap((l) => [
  { id: `${l.prefix}-new-m`, title: "New Movies", subjectType: 1, classify: l.classify, sort: "Latest", tab: l.tab, home: false, extra: true },
  { id: `${l.prefix}-new-t`, title: "New Series", subjectType: 2, classify: l.classify, sort: "Latest", tab: l.tab, home: false, extra: true },
  { id: `${l.prefix}-m`, title: "Movies", subjectType: 1, classify: l.classify, tab: l.tab, home: false, extra: true },
  { id: `${l.prefix}-t`, title: "Series", subjectType: 2, classify: l.classify, tab: l.tab, home: false, extra: true },
  { id: `${l.prefix}-action`, title: "Action", subjectType: 1, genre: "Action", classify: l.classify, tab: l.tab, home: false, extra: true },
  { id: `${l.prefix}-comedy`, title: "Comedy", subjectType: 1, genre: "Comedy", classify: l.classify, tab: l.tab, home: false, extra: true },
  { id: `${l.prefix}-romance`, title: "Romance", subjectType: 1, genre: "Romance", classify: l.classify, tab: l.tab, home: false, extra: true },
  { id: `${l.prefix}-drama`, title: "Drama", subjectType: 1, genre: "Drama", classify: l.classify, tab: l.tab, home: false, extra: true },
  { id: `${l.prefix}-thriller`, title: "Thriller", subjectType: 1, genre: "Thriller", classify: l.classify, tab: l.tab, home: false, extra: true },
  { id: `${l.prefix}-drama-t`, title: "Drama Series", subjectType: 2, genre: "Drama", classify: l.classify, tab: l.tab, home: false, extra: true },
]);

/* The sports tabs they split apart, each with its own paged catalogue under their live
 * shelves. Their genre names for section 9 are measured: Cricket, Football and Wrestling
 * all filter (2026-09-16). */
const MB_RAILS_SPORT_TABS = [
  { id: "ct-all", title: "All Cricket", subjectType: 9, genre: "Cricket", tab: "cricket", home: false, extra: true },
  { id: "ft-all", title: "All Football", subjectType: 9, genre: "Football", tab: "football", home: false, extra: true },
];

/** 1.2.3+: every rail 1.2.2 had, plus the language tabs and the two sports tabs. */
const MB_RAILS_V6 = [
  ...MB_RAILS_V5,
  ...MB_RAILS_LANG_TABS,
  ...MB_RAILS_SPORT_TABS,
];

/** The app version out of our own User-Agent, as [major, minor, patch]. Null if absent. */
function appVersion(request) {
  const m = /^MovieHouse-Android\/(\d+)\.(\d+)\.(\d+)/.exec(
    request.headers.get("user-agent") || "");
  return m ? [Number(m[1]), Number(m[2]), Number(m[3])] : null;
}

/** env for the Library routes: LIB_PL 2 for the phone app from 1.2.45 (never the TV app), else as is. */
function libCallerEnv(env, request) {
  const ua = request.headers.get("user-agent") || "";
  // 2026-10-13: the Drive-only titles (3,748) stopped playing on 2026-10-11 — their files come from the source's
  // file host on every play, and it now redirects every direct request (9 of 9 tested: no_file). Listing titles
  // that cannot play only sends viewers away empty-handed, so they are hidden from everyone until the plain-text
  // binding LIB_DRIVE = "1" is set again (no deploy of code needed, nothing else changes).
  if (env.LIB_DRIVE !== "1") return env;
  if (/ TV\//.test(ua) || !atLeast(request, 1, 2, 45)) return env;
  return Object.assign(Object.create(env), { LIB_PL: 2 });
}

/** True when the caller is at least the given version. Unknown callers are treated as old. */
function atLeast(request, major, minor, patch) {
  const v = appVersion(request);
  if (!v) return false;
  if (v[0] !== major) return v[0] > major;
  if (v[1] !== minor) return v[1] > minor;
  return v[2] >= patch;
}

/**
 * The 18+ index the app asks for, and why the app cannot work this out for itself.
 *
 * MovieBox's own record does not classify its own library. On 2026-09-12 their adult
 * listings were read to the end of what their API serves (movie and series, genres Erotic /
 * Hot / Adult: 3,993 distinct subjects) and two titles that are plainly pornographic —
 * 5026991383660348240 and 1443148487037812448 — are in none of them, while their fields say
 * `restrictKid: 0`, no certificate, genre "Romance". A phone that trusted their flags would
 * therefore put pornography on a home shelf.
 *
 * So the decision is published from here: `adult` is the list of subject ids to keep behind
 * the 18+ door, `safe` is the list to clear when their own Hot listing carried an ordinary
 * film. Both are stored in D1 (`app_config.mb_adult`) so a correction is a one-row update
 * that every phone picks up within twelve hours — no app release, nothing to install.
 *
 * When D1 cannot be read the answer is an empty index rather than an error, and the app's
 * own rule then holds the line: with Family Mode on it hides every MovieBox title that
 * carries no verified rating, so a failure here costs coverage and never safety.
 */
let mbAdultCache = { at: 0, body: null };
/* 2026-10-14 — NEVER AN EMPTY LIST.
 * Measured on 2026-10-13: once D1 hit its free daily limit (12:00 UTC) this route answered
 * `{version:0, adult:[]}`, and app 1.2.43 treats an empty index as "not loaded yet" and asks
 * again on every card it builds: /v1/mb-adult went from 30-90 calls an hour to 5,453, about
 * 31k of the account's 74k requests that day. Now the answer is always the last good list:
 * memory → this colo's edge cache (free, no KV/D1 quota) → the snapshot shipped with the code.
 * A failed D1 read is retried after 60 s instead of being remembered for 10 minutes. */
const MB_ADULT_EDGE_KEY = "https://mh-internal.sourovstore.dev/lastgood/mb-adult";
function mbAdultValid(o) { return o && Array.isArray(o.adult) && o.adult.length > 0 && Number(o.version) > 0; }
async function routeMbAdult(env, ctx) {
  const now = Date.now();
  const hdr = { "cache-control": "public, max-age=21600" };
  if (mbAdultCache.body && now - mbAdultCache.at < 600000) return json(mbAdultCache.body, 200, hdr);
  let out = null;
  try {
    const r = await env.STORE.prepare("SELECT v FROM app_config WHERE k = 'mb_adult'").first();
    if (r && r.v) {
      const o = JSON.parse(r.v);
      if (o && Array.isArray(o.adult)) {
        out = { version: Number(o.version) || 1, adult: o.adult.map(String), safe: Array.isArray(o.safe) ? o.safe.map(String) : [] };
      }
    }
  } catch {}
  if (out) {
    const changed = !mbAdultCache.body || mbAdultCache.body.version !== out.version;
    mbAdultCache = { at: now, body: out };
    if (changed && mbAdultValid(out)) {
      const put = caches.default.put(MB_ADULT_EDGE_KEY, new Response(JSON.stringify(out), {
        headers: { "content-type": "application/json", "cache-control": "public, max-age=2592000" } })).catch(() => {});
      if (ctx) ctx.waitUntil(put);
    }
    return json(out, 200, hdr);
  }
  // D1 unreadable: keep serving what we had, try D1 again in a minute.
  let last = mbAdultValid(mbAdultCache.body) ? mbAdultCache.body : null;
  if (!last) {
    try {
      const hit = await caches.default.match(MB_ADULT_EDGE_KEY);
      if (hit) { const o = await hit.json(); if (mbAdultValid(o)) last = o; }
    } catch {}
  }
  if (!last) last = MB_ADULT_SNAPSHOT;
  mbAdultCache = { at: now - 600000 + 60000, body: last };
  return json(last, 200, hdr);
}

/* 2026-10-14: the two recipe rows are read at most once a minute per isolate, and when D1 cannot be
 * read the last values that were read are kept (before: an unreadable D1 switched the Library off). */
let mbRecipeRows = { at: 0, ok: false, libraryOn: false, stored: null };
const MB_RECIPE_EDGE_KEY = "https://mh-internal.sourovstore.dev/lastgood/mb-recipe-rows";
async function routeMbRecipe(env, request) {
  let recipe = MB_RECIPE;
  // MovieHouse Library switch (2026-10-08): `app_config.sources_library` = '1' shows the Library
  // (search section, home row, "Watch from Library") on every phone within the recipe's six
  // hours; anything else hides it. A D1 row, so it is flipped without a deploy. Phones before
  // 1.2.44 do not know the key and are unaffected either way.
  if (!mbRecipeRows.ok || Date.now() - mbRecipeRows.at > 60000) {
    try {
      const rows = await env.STORE.prepare("SELECT k, v FROM app_config WHERE k IN ('mb_recipe', 'sources_library')").all();
      let lib = false, stored = null;
      for (const r of (rows && rows.results) || []) {
        if (r.k === "sources_library") { lib = String(r.v) === "1"; continue; }
        if (r.k === "mb_recipe" && r.v) {
          try {
            const o = JSON.parse(r.v);
            // A stored recipe the app would refuse (version > 3) is ignored, not served.
            if (o && typeof o === "object" && Number(o.version) <= 3) stored = o;
          } catch {}
        }
      }
      const changed = !mbRecipeRows.ok || mbRecipeRows.libraryOn !== lib || JSON.stringify(mbRecipeRows.stored) !== JSON.stringify(stored);
      mbRecipeRows = { at: Date.now(), ok: true, libraryOn: lib, stored };
      if (changed) {
        try {
          await caches.default.put(MB_RECIPE_EDGE_KEY, new Response(JSON.stringify({ libraryOn: lib, stored }), {
            headers: { "content-type": "application/json", "cache-control": "public, max-age=2592000" } }));
        } catch {}
      }
    } catch {
      // keep the last good values (this isolate's, else this colo's edge copy); retry in a minute
      if (!mbRecipeRows.ok) {
        try {
          const hit = await caches.default.match(MB_RECIPE_EDGE_KEY);
          if (hit) {
            const o = await hit.json();
            mbRecipeRows = { at: Date.now(), ok: true, libraryOn: !!o.libraryOn, stored: o.stored || null };
          }
        } catch {}
      }
      mbRecipeRows = { ...mbRecipeRows, at: Date.now() };
    }
  }
  let libraryOn = mbRecipeRows.libraryOn;
  if (mbRecipeRows.stored) recipe = mbRecipeRows.stored;
  let tailored = false;
  /* 1.2.1 and later: home is theirs, arranged their way.
   *
   * `home.legacyVisible: false` is what takes our older rows and TMDB off the home page,
   * and it is a switch rather than a deletion: nothing was removed from the app, so
   * flipping this to `true` brings the previous home page back on every phone within the
   * recipe's own six hours, with no release and nothing to install. That was the owner's
   * condition for hiding them at all.
   */
  if (atLeast(request, 1, 2, 1) && Array.isArray(recipe.rails)) {
    const mobile = recipe.mobile && typeof recipe.mobile === "object"
      ? {
          ...recipe.mobile,
          paths: {
            ...(recipe.mobile.paths || {}),
            // Their own home layout per tab, and the shorts feed behind Clips. Both are
            // measured live endpoints (2026-09-15), and both are here rather than in the
            // APK so a rotation is a deploy.
            tabOperating: "/wefeed-mobile-bff/tab-operating",
            shortsMini: "/wefeed-mobile-bff/shorts/mini-list/v2",
            // Their unsigned web endpoint that pages a curated category (full URL: it
            // lives on their h5 host, not the app API hosts). Measured 2026-09-16.
            ranking: "https://movie-box.co/wefeed-h5api-bff/ranking-list/content",
            /* What their own search page opens on: `subject-api/search-rank` answers
             * `{movie:[10], tv:[10], everyoneSearch:[]}`, each row a full card (cover,
             * `corner`, imdb rating, `cornerBadge`). Measured 2026-09-16 — this is what
             * replaces the TMDB-backed top-searches list now that the older sources are
             * off, so the search page has their titles on it before a key is pressed.
             */
            searchRank: "/wefeed-mobile-bff/subject-api/search-rank",
            /* Their own filter chips for one tab (categories and sub-categories):
             * `filter-items?tabId=N`. Used by the catalogue grids. */
            filterItems: "/wefeed-mobile-bff/subject-api/filter-items",
            /* Type-ahead: `subject-api/search-suggest?keyword=` answers `data.items[].word`,
             * twenty suggestions from four letters. Measured 2026-09-16. The signature must
             * be computed over the RAW keyword while the request carries it encoded — see
             * MovieBoxMobile.searchSuggest. */
            searchSuggest: "/wefeed-mobile-bff/subject-api/search-suggest",
          },
        }
      : recipe.mobile;
    recipe = {
      ...recipe,
      version: 4,
      mobile,
      /* The curated shelves (srcTab/cat rails, FightZone tab) go only to builds that
       * understand those fields; a 1.2.1 phone would push them through subject/filter
       * and show the general catalogue under a Midnight name. */
      rails: atLeast(request, 1, 2, 3) ? MB_RAILS_V6
        : atLeast(request, 1, 2, 2) ? MB_RAILS_V5 : MB_RAILS_V4,
      tabs: atLeast(request, 1, 2, 3) ? MB_TABS_V6
        : atLeast(request, 1, 2, 2) ? MB_TABS_V5 : MB_TABS_V4,
      home: { legacyVisible: false, posterTitles: true },
      /* ONE LIBRARY, EVERYWHERE (owner's decision, 2026-09-16 12:16)
       * ------------------------------------------------------------------
       * `home.legacyVisible` only ever governed the home page, so search still asked TMDB
       * and still appended rows our older sources carry. The owner's instruction is now
       * wider than home: nothing of the older sources is used anywhere for the time being —
       * "যা কিছু হবে সব moviebox এর দিয়েই" — because a TMDB-matched row is what let one
       * title's video sit under another title's name.
       *
       * It stays a switch, not a deletion, on his other condition: every one of those code
       * paths is still in the app and still in this Worker, and `legacy: true` here brings
       * them all back on every phone inside the recipe's six hours, with no release.
       */
      sources: { legacy: false, library: libraryOn },
      /* Clips: their short vertical dramas (subjectType 7), which page like any other
       * slice, and `shorts/mini-list/v2?subjectId=` for the episodes of one — measured
       * 2026-09-15: it answers with ready signed mp4 URLs (1080p, 23 MB, 131 s on the
       * first one checked, content-length confirmed by a HEAD), so a clip needs no second
       * resolve step. Never on the home page: the owner wants Clips as its own section.
       */
      clips: { enabled: true, subjectType: 7, perPage: 20 },
      /* Music likewise: their own music section (subjectType 6) as its own section, not a
       * home shelf. Two of their music rows are softcore titles they file under
       * "Hip Hop & Rap" with restrictKid 0 (measured 2026-09-15), which is why Music is
       * kept off home and behind the same Family Mode rules as everything else.
       *
       * `srcTab: 4` is their own music channel, and it is what turns the section from a
       * flat grid into a music page: measured 2026-09-16, tab-operating for it answers
       * eight named shelves — two chart shelves that page through the ranking endpoint
       * (Most-Watched Music Videos, Most-Watched Mix Videos) and six curated rows of
       * twenty (Trending Music Videos in India, Evergreen Bollywood Hits, Trending Desi
       * Hits, Trending Pop Hits, Trending HipHop Hits, Trending Rock Hits). The genre
       * chips on that page come from their own filter page for the same channel, so
       * neither the shelves nor the words are written down in the app.
       */
      music: { enabled: true, subjectType: 6, perPage: 20, srcTab: 4 },
    };
    tailored = true;
  }
  // Everything below is for 1.2.0 and later only. An older phone gets exactly the recipe
  // it gets today, byte for byte, because it would misread both of these changes: it
  // ignores `country` (and would fill a national shelf with the general catalogue) and it
  // has no home shelves of its own to put `home: true` into.
  // `!tailored`: a 1.2.1 phone has already been answered above with the whole v4 tree, and
  // must not then have the 1.2.0 shelves appended to it or `home: true` forced onto all 134
  // of its rows (every v4 row carries `extra: true`).
  if (!tailored && atLeast(request, 1, 2, 0) && Array.isArray(recipe.rails) && recipe.rails.length) {
    const have = new Set(recipe.rails.map((x) => x && x.id));
    let rails = recipe.rails.concat(MB_COUNTRY_RAILS.filter((x) => !have.has(x.id)));
    /* HOME AND CATEGORIES NOW AGREE (the owner's rule, 2026-09-14)
     * ------------------------------------------------------------------
     * "A category that is in the library and in our Categories but missing from our
     * Homepage is not allowed to happen."
     *
     * `home: true` goes on the rows that are categories in their own right — the ones
     * with `extra: true`, which are listed on the Categories screen under their own name
     * because we own no category for them, and the `adult: true` ones. Those are exactly
     * the entries a viewer can open from Categories and then fail to find on Home.
     *
     * It does NOT go on the `mapType` rows, and that is not an exception to his rule. A
     * mapped row is not a category: it is the second half of one of ours. "Action" on the
     * Categories screen is our own Action page, which lists our titles and then the ones
     * only they carry; it is already on the home page as our own Action row. Marking the
     * mapped row for home as well would put a second Action shelf beside the first.
     *
     * The adult rows are marked like any other, and the app is what holds them back: they
     * are drawn on Home only with Family Mode off, the account's 18+ switch on and the age
     * confirmed. Marking them here is what makes that switch mean anything.
     */
    rails = rails.map((x) => (x && (x.extra || x.adult) ? { ...x, home: true } : x));
    /* Their own sections — sport, cricket, wrestling, gaming, cooking, music.
     *
     * These are served to EVERY build, 1.2.0 included, and the earlier 1.2.1 gate here was
     * my mistake. It assumed 1.2.0 "has no screen" for a slice like this. It has: the
     * shipped 1.2.0 draws these rows from the recipe and nothing else is needed, which was
     * read back out of the code that is actually in the field before the gate came off —
     * `MovieBoxClient.railsOf` parses `extra` and `home` off any row the recipe sends and
     * only ever drops subjectType 4 and 5 (the two dead ones); `MovieBoxRail.homeRails`
     * filters on `onHome` for the home shelves; `HomeScreen` lists every non-adult `extra`
     * slice on Categories; and `MovieBoxGrid` is the category page for one. A slice is not
     * filed with films either — `extra: true` is exactly the flag that says we own no
     * category for it, so it is listed as its own.
     *
     * Which means these shelves reach the phones that exist today with a worker deploy and
     * no app release, and the owner's rule that nothing of theirs quietly goes missing is
     * satisfied now rather than one release from now. */
    {
      const seen = new Set(rails.map((x) => x && x.id));
      rails = rails.concat(MB_SECTION_RAILS.filter((x) => !seen.has(x.id)));
    }
    recipe = { ...recipe, rails };
    tailored = true;
  }
  // Only the tailored answer depends on the User-Agent, and only that one is kept out of
  // shared caches. Every phone in the field today is below 1.2.0 and therefore still gets
  // the identical body under the identical, publicly cacheable headers it gets now — this
  // deploy is a no-op for them, which is the whole point of gating it here.
  return json(recipe, 200, tailored
    ? { "cache-control": "private, max-age=600", vary: "user-agent" }
    : { "cache-control": "public, max-age=600", vary: "user-agent" });
}

/**
 * What a real handset got back from MovieBox.
 *
 * The gateway cannot answer this question for itself and never will: from a
 * datacentre IP MovieBox hands out the same 952 KB notice clip for every title,
 * whatever region header is sent. So the phone tells us instead — one small row per
 * resolve attempt, with the step that failed, the HTTP code, how many streams came
 * back and whether the decoy appeared. That is how "MovieBox does not play" stops
 * being a guess.
 *
 * Rows expire by themselves (7 days) and carry nothing about the viewer: no
 * account, no token, no IP, only the device model and app version already in every
 * request. Reading them back needs the ops key.
 */
async function routeMbDiag(env, request, url, ctx) {
  if (request.method === "GET") {
    if (!hasOpsKey(request, env, url)) return json({ error: "forbidden" }, 403);
    const limit = Math.min(Number(url.searchParams.get("limit") || 100) || 100, 500);
    try {
      const rs = await env.STORE.prepare(
        `SELECT k, v FROM ${STORE_TABLE} WHERE k LIKE 'mbdiag:%' ORDER BY k DESC LIMIT ?1`)
        .bind(limit).all();
      const rows = (rs.results || []).map((r) => {
        try { return JSON.parse(r.v); } catch { return null; }
      }).filter(Boolean);
      // A flat count per step is what actually answers "is it working now".
      const byStep = {};
      for (const r of rows) byStep[r.step || "?"] = (byStep[r.step || "?"] || 0) + 1;
      return json({ ok: true, count: rows.length, byStep, rows });
    } catch (e) {
      return json({ ok: false, error: String(e && e.message).slice(0, 120) }, 500);
    }
  }
  if (request.method !== "POST") return json({ error: "method_not_allowed" }, 405);
  if (!diagAllowed(request.headers.get("cf-connecting-ip") || "?")) return json({ ok: true, kept: false });
  let b = null;
  try { b = await request.json(); } catch {}
  if (!b || typeof b !== "object") return json({ ok: false, error: "bad_request" }, 400);
  const row = {
    ts: new Date().toISOString(),
    step: String(b.step || "").slice(0, 24),          // login | search | play | resource | ok | decoy
    path: String(b.path || "").slice(0, 16),          // mobile | h5
    http: Number(b.http || 0) || null,
    subjectId: String(b.subjectId || "").slice(0, 32),
    title: String(b.title || "").slice(0, 80),
    se: Number(b.se || 0) || null,
    ep: Number(b.ep || 0) || null,
    streams: Number(b.streams || 0) || 0,
    ms: Number(b.ms || 0) || null,
    detail: String(b.detail || "").slice(0, 120),
    app: String(request.headers.get("x-app-version") || "").slice(0, 8),
    model: String(b.model || "").slice(0, 40),
    country: (request.cf && request.cf.country) || null,
  };
  const key = `mbdiag:${Date.now()}:${Math.random().toString(36).slice(2, 8)}`;
  const write = storePut(env, key, JSON.stringify(row), 7 * 86400, { kv: false });
  if (ctx) ctx.waitUntil(write); else await write;
  return json({ ok: true });
}

async function routeConfig(env) {
  return json({
    minAppVersion: 1,
    forceUpdate: false,
    resolverHosts: RESOLVER_HOSTS,
    imageBase: IMG,
    features: { downloads: true, plans: false, notifications: true, googleSignIn: false, familyMode: true },
    familyMode: { defaultOn: false, maxMovieCert: FAMILY_MAX_MOVIE, maxTvCert: FAMILY_MAX_TV, adultCerts: [...ADULT_CERTS] },
    /* No plan gating while the app is growing (owner's decision, 2026-09-11).
     * Nothing is held back from anybody: every plan streams and downloads at the
     * highest quality a source actually offers. This block used to advertise
     * `free: downloadQuality "480p"`, which nothing in the app enforced and which
     * therefore only ever misled whoever read it next. The numbers that are truly
     * enforced live in D1 `plans` (max_devices, max_downloads) — free is
     * max_devices 5 and max_downloads 0 = unlimited as of the same day. */
    plans: {
      free:    { streamQuality: "max", downloadQuality: "max", ads: false, background: true, pip: true, devices: 5 },
      plus:    { streamQuality: "max", downloadQuality: "max", ads: false, background: true, pip: true, devices: 5 },
      premium: { streamQuality: "max", downloadQuality: "max", ads: false, background: true, pip: true, devices: 5 },
    },
    announcement: null,
  }, 200, { "cache-control": "public, max-age=300" });
}

// ---------- age certificates ----------
//
// A card used to carry only TMDB's `adult` boolean, and that flag means pornography, not
// an 18 certificate. So an R film and a TV-MA series reached the home screen with nothing
// on them to say so, which is exactly the wrong thing to hand somebody watching with their
// family. What follows puts TMDB's own certificate on every card. Nothing is inferred and
// nothing is guessed: it is either a certificate TMDB publishes for a country, or the card
// carries no badge at all.
//
// The certificates come from two endpoints that only answer one title at a time
// (/movie/{id}/release_dates and /tv/{id}/content_ratings), so a home screen of 160 cards
// cannot fetch them inline. They are cached in the store for 30 days, read back for a whole
// row in ONE query, filled a few at a time in waitUntil after the answer has already gone
// out, and filled exactly for whatever title a detail page is opened on. Popular titles are
// therefore covered within minutes of anyone browsing, and an unknown title simply shows
// nothing until it is known.
const CERT_TTL = 30 * 86400;
const certKey = (type, id) => `cert:${type}:${id}`;

/**
 * Which certificate strings mean "adults only", country by country.
 *
 * A single global list cannot work, and the first version of this was wrong because it
 * tried. Read the live data: "A" is Adults-only in India and All-ages in Spain, Mexico,
 * Denmark and Macau, where children's films carry it. "MA 15+" is fifteen, not eighteen.
 * A certificate is therefore only ever judged against the board that issued it, and a
 * board we have no rule for produces a badge that is shown but never treated as adult.
 */
const ADULT_BY_COUNTRY = {
  IN: ["A"],
  US: ["R", "NC-17", "NC17", "X", "AO", "TV-MA"],
  GB: ["18", "R18"],
  IE: ["18"],
  AU: ["R18+", "X18+"],
  NZ: ["R18", "R"],
  CA: ["18A", "R", "18+"],
  DE: ["18"], AT: ["18"], CH: ["18"],
  FR: ["18"], BE: ["18"], NL: ["18"],
  ES: ["18", "X"], PT: ["M/18"], IT: ["VM18"],
  SE: ["18"], NO: ["18"], DK: ["18"], FI: ["K18", "K-18"],
  PL: ["18"], CZ: ["18+"], HU: ["18"], RO: ["18"], GR: ["K18"], RU: ["18+"], TR: ["18+"],
  BR: ["18"], AR: ["+18"], CL: ["18"], MX: ["C"], CO: ["18"],
  SG: ["M18", "R21"], MY: ["18", "18PL", "18SG", "18SX"], PH: ["R-18", "X"],
  ID: ["21+"], TH: ["20"], HK: ["III"], TW: ["18+"], KR: ["19"], JP: ["R18+"],
  ZA: ["18", "X18"], IL: ["18+"], AE: ["21+"],
};

const normCert = (c) => String(c || "").toUpperCase().replace(/[\s._-]/g, "");

function isAdultCert(countryCode, cert) {
  const rules = ADULT_BY_COUNTRY[countryCode];
  if (!rules || !cert) return false;
  const n = normCert(cert);
  return rules.some((r) => normCert(r) === n);
}

/**
 * Whose rating board to ask, in order.
 *
 * Falling straight to the United States was wrong and it showed. RRR is U/A in India, the
 * board that actually certified it, and R in TMDB's US entry, so a family film was blurred
 * as adult for a viewer in Dhaka. TMDB publishes no certification for Bangladesh, Pakistan,
 * Sri Lanka or Nepal, so the honest substitute is the board next door, not the one on the
 * other side of the world.
 */
const NEIGHBOURS = {
  BD: ["IN"], PK: ["IN"], LK: ["IN"], NP: ["IN"], BT: ["IN"], MV: ["IN"], AF: ["IN"],
  AE: ["IN", "GB"], QA: ["IN", "GB"], KW: ["IN", "GB"], OM: ["IN", "GB"], BH: ["IN", "GB"],
  SA: ["GB"],
  MY: ["SG"], BN: ["SG", "MY"], ID: ["SG"], TH: ["SG"], PH: ["SG"], VN: ["SG"],
  KH: ["SG"], MM: ["SG"], LA: ["SG"],
  IE: ["GB"], NZ: ["AU", "GB"], ZA: ["GB"], NG: ["GB"], KE: ["GB"], GH: ["GB"],
  AT: ["DE"], CH: ["DE"], LU: ["FR", "BE"],
};

const certChain = (country) => {
  const own = country && country.code ? [country.code] : [];
  const near = country && NEIGHBOURS[country.code] ? NEIGHBOURS[country.code] : [];
  return [...new Set([...own, ...near, "GB", "US"])];
};

function pickCert(map, country) {
  if (!map) return null;
  for (const cc of certChain(country)) {
    const v = map[cc];
    if (v) return { cert: String(v).trim(), from: cc, mature: isAdultCert(cc, v) };
  }
  return null;
}

/** Every certificate TMDB publishes for this title, by country. */
function certMap(type, d) {
  const out = {};
  if (type === "movie") {
    for (const r of (d && d.results) || []) {
      const hit = (r.release_dates || []).find((x) => x.certification);
      if (hit && hit.certification) out[r.iso_3166_1] = hit.certification;
    }
  } else {
    for (const r of (d && d.results) || []) if (r.rating) out[r.iso_3166_1] = r.rating;
  }
  return out;
}

/** One query for a whole screen's worth of cards. */
async function readCerts(env, items) {
  const out = new Map();
  if (!env.STORE || !items || !items.length) return out;
  const keys = [...new Set(items.map((x) => certKey(x.type, x.id)))].slice(0, 150);
  if (!keys.length) return out;
  try {
    const marks = keys.map((_, i) => "?" + (i + 1)).join(",");
    const rs = await env.STORE.prepare(
      `SELECT k, v FROM ${STORE_TABLE} WHERE k IN (${marks})`).bind(...keys).all();
    for (const row of (rs && rs.results) || []) {
      try { out.set(row.k, JSON.parse(row.v)); } catch {}
    }
  } catch {}
  return out;
}

/** Many rows in one D1 round trip, because write budget is the scarce thing here. */
async function storePutMany(env, entries, ttlSeconds) {
  if (!env.STORE || !entries || !entries.length) return false;
  const exp = ttlSeconds ? Math.floor(Date.now() / 1000) + ttlSeconds : null;
  try {
    const stmt = env.STORE.prepare(
      `INSERT INTO ${STORE_TABLE} (k, v, exp) VALUES (?1, ?2, ?3)
       ON CONFLICT(k) DO UPDATE SET v = excluded.v, exp = excluded.exp`);
    await env.STORE.batch(entries.map(([k, v]) => stmt.bind(k, v, exp)));
    return true;
  } catch { return false; }
}

/**
 * A few of the unknown ones, after the answer has already been sent.
 *
 * An empty map is stored too, deliberately: a title TMDB has no certificate for must not be
 * asked about again tomorrow.
 */
async function warmCerts(env, items, have) {
  const seen = new Set();
  const missing = [];
  for (const c of items) {
    const k = certKey(c.type, c.id);
    if (have.has(k) || seen.has(k)) continue;
    seen.add(k);
    missing.push(c);
    if (missing.length >= 8) break;
  }
  if (!missing.length) return;
  const rows = [];
  for (const c of missing) {
    try {
      const d = c.type === "movie"
        ? await tmdb(env, `/movie/${c.id}/release_dates`, {}, 86400)
        : await tmdb(env, `/tv/${c.id}/content_ratings`, {}, 86400);
      rows.push([certKey(c.type, c.id), JSON.stringify(certMap(c.type, d))]);
    } catch {}
  }
  await storePutMany(env, rows, CERT_TTL);
}

/** Stamp `cert` and `mature` onto every card in these lists, then top the cache up. */
async function withCerts(env, lists, country, ctx) {
  const all = [];
  for (const l of lists) for (const c of l || []) all.push(c);
  if (!all.length) return;
  const have = await readCerts(env, all);
  for (const c of all) {
    const hit = pickCert(have.get(certKey(c.type, c.id)), country);
    c.cert = hit ? hit.cert : null;
    c.certCountry = hit ? hit.from : null;
    c.mature = hit ? hit.mature : c.adult === true;
  }
  if (ctx) ctx.waitUntil(warmCerts(env, all, have).catch(() => {}));
}

async function routeHome(env, url, country, ctx) {
  const family = familyOn(url);
  // The hero is half the world and half the neighbourhood.
  //
  // Global daily trending alone gave a viewer in Dhaka ten American titles, and the app was
  // drawing only the first of them, so MovieHouse opened on the same face every time. Half
  // of it now comes from what is made and watched in the viewer's own region, interleaved so
  // neither side takes the top slot every day, and TMDB's daily trending keeps the whole
  // thing moving on its own.
  let heroPool;
  if (family) {
    const d = await tmdb(env, "/discover/movie", { sort_by: "popularity.desc", "vote_count.gte": 80, ...famParams(true, "movie") });
    heroPool = (d && d.results) || [];
  } else {
    // Every country in the chain, not just the first. Bangladesh makes few films TMDB
    // records, so a shelf built on BD alone is empty and the neighbour is the whole point.
    const madeNear = async () => {
      const lists = [];
      for (const r of regionChain(country)) {
        const d = await tmdb(env, "/discover/movie", {
          with_origin_country: r,
          sort_by: "popularity.desc",
          "vote_count.gte": 0,
          "primary_release_date.gte": daysAgo(400),
          "primary_release_date.lte": today(),
        }, 3600).catch(() => null);
        lists.push((d && d.results) || []);
        if (dedupeById(lists).length >= 8) break;
      }
      return dedupeById(lists);
    };
    const [world, near] = await Promise.all([
      tmdb(env, "/trending/all/day").then((d) => (d && d.results) || []).catch(() => []),
      madeNear(),
    ]);
    const woven = [];
    for (let i = 0; i < Math.max(world.length, near.length); i++) {
      if (world[i]) woven.push(world[i]);
      if (near[i]) woven.push(near[i]);
    }
    heroPool = dedupeById([woven]);
  }
  const hero = dropAdult(cards(heroPool, 12), family);
  const eager = await Promise.all(
    HOME_ORDER.slice(0, EAGER).map((id) => buildRow(env, id, family, 1, country).catch(() => null))
  );
  const rows = eager.filter((r) => r && r.items.length);
  await withCerts(env, [hero, ...rows.map((r) => r.items)], country, ctx);
  const more = HOME_ORDER.slice(EAGER)
    .filter((id) => !(ROWS[id].needsCountry && !country))
    .map((id) => ({
      id,
      title: typeof ROWS[id].title === "function" ? ROWS[id].title(country) : ROWS[id].title,
      numbered: !!ROWS[id].numbered,
    }));
  return json({ hero, rows, more, country }, 200, { "cache-control": "private, max-age=600" });
}

async function routeRow(env, url, id, country, ctx) {
  const family = familyOn(url);
  const page = Number(url.searchParams.get("page") || 1);
  const row = await buildRow(env, id, family, page, country);
  if (!row) return json({ error: "unknown_row", id }, 404);
  await withCerts(env, [row.items], country, ctx);
  return json(row, 200, { "cache-control": "public, max-age=900" });
}

// ---------- artwork (replaces PvrPlay's /api/boxart) ----------
/**
 * PvrPlay's `/api/boxart?items=movie:550,tv:1399` was never anything but TMDB. Compared
 * on 2026-08-24: the `logo` it returns for Fight Club is `/7Uqhv24pGJs4Ns31NoOPWFJGWNG.png`,
 * which is TMDB's own top-voted English logo, and its `backdrop` is TMDB's first backdrop.
 * So this is not a dependency we are replacing, it is one we never had. Serving it
 * ourselves just means the app stops asking the hacked site for artwork.
 *
 * `art` is the textless backdrop when TMDB has one, because a backdrop with burnt-in
 * titles behind a title card looks wrong; falls back to the plain first backdrop.
 */
async function artworkFor(env, type, id) {
  const d = await tmdb(env, `/${type}/${id}/images`, { include_image_language: "en,null" }, 86400);
  const best = (arr, lang) => {
    const list = (arr || []).filter((x) => (lang === null ? x.iso_639_1 == null : x.iso_639_1 === lang));
    const pool = list.length ? list : (arr || []);
    return pool.slice().sort((a, b) => (b.vote_average || 0) - (a.vote_average || 0))[0] || null;
  };
  const logo = best(d.logos, "en");
  const textless = best(d.backdrops, null);
  const anyBack = (d.backdrops || [])[0] || null;
  return {
    art: (textless || anyBack) ? (textless || anyBack).file_path : null,
    logo: logo ? logo.file_path : null,
    backdrop: anyBack ? anyBack.file_path : null,
  };
}

async function routeArtwork(env, url) {
  const raw = (url.searchParams.get("items") || "").split(",").map((x) => x.trim()).filter(Boolean).slice(0, 24);
  const out = {};
  await mapLimit(raw, 6, async (key) => {
    const [type, id] = key.split(":");
    if ((type !== "movie" && type !== "tv") || !/^\d+$/.test(String(id))) return;
    try { out[key] = await artworkFor(env, type, id); } catch { out[key] = null; }
  });
  return json(out, 200, { "cache-control": "public, max-age=86400" });
}

// ---------- Tamil / Telugu catalogue, resolved by us ----------
/**
 * PvrPlay exposes this as `/api/tamil-blasters`, and it is a scrape of a WordPress site
 * plus TMDB enrichment. We do the same scrape ourselves, and the result is strictly
 * larger than theirs: measured 2026-08-24, their feed stops at 110 titles across 5 pages,
 * while the source site carries 293 pages, and their detail record exposes one
 * `embed_url` where the page actually carries two.
 *
 * The domain rotates (`.pro` redirected to `.sale` on the day this was written), so the
 * bases are a list and a redirect is followed rather than assumed.
 */
// Bump when the parser changes, or a fix stays invisible behind the 6 hour edge cache
// for six hours. Learned the obvious way on 2026-08-24.
const TB_CACHE_V = "6";
const TB_BASES = ["https://www.1tamilblasters.sale", "https://www.1tamilblasters.pro", "https://1tamilblasters.pro"];
const TB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36";

/**
 * The source hiccups. Page 50 answered HTTP 504 after 30 s once on 2026-08-24 and then
 * served 24 articles normally minutes later, and pages 5 through 40 were fine throughout.
 * A single attempt turns that hiccup into an empty shelf in the app, so each base gets a
 * second try and the deadline is generous enough for a slow deep page.
 */
async function tbFetch(path, q, deadline) {
  const stop = deadline || Date.now() + 20000;
  for (const base of TB_BASES) {
    if (quotaLeft(q) < 2) return null;
    const left = stop - Date.now();
    if (left < 1500) return null;
    try {
      const r = await qfetch(q, base + path, {
        headers: { "user-agent": TB_UA, accept: "text/html" },
        redirect: "follow", signal: AbortSignal.timeout(Math.min(9000, left)),
      });
      if (r.ok) {
        const text = await r.text();
        // A 200 with no articles is the same failure wearing a different status.
        if (text.includes("<article")) return { text, url: r.url || base + path };
      }
    } catch {}
  }
  return null;
}

/**
 * "Evil Dead Burn (2026) [Tam + Tel + Hin + Eng]" -> title, year, languages.
 *
 * The language is not always bracketed. "Irumudi (2026) Telugu" leaves "Irumudi Telugu"
 * behind, and TMDB then matches nothing, so a trailing bare language word is stripped too
 * and recorded as a language rather than thrown away.
 */
const TB_LANGS = ["Tamil", "Telugu", "Malayalam", "Kannada", "Hindi", "English", "Marathi",
  "Bengali", "Punjabi", "Urdu", "Tam", "Tel", "Mal", "Kan", "Hin", "Eng", "Mar", "Ben", "Pun"];
const TB_JUNK = /\b(HQ|HD|HDRip|WEB[- ]?DL|WEBRip|BluRay|BDRip|DVDRip|PreDVD|CAMRip|HDTS|TRUE|ORG|Untouched|x264|x265|HEVC|1080p|720p|480p|2160p|4K|AAC|DD5\.1|ESub|MSub|Multi ?Audio|Original|Print|Line ?Audio)\b/gi;

function tbSplitTitle(t) {
  const langs = [];
  // Only bracket parts that really are languages. "[Accident on Hill Road]" is an
  // alternate title, and filing it as a language poisons the language filter.
  let altTitle = null;
  const lm = t.match(/\[([^\]]+)\]/);
  if (lm) {
    for (const part of lm[1].split(/[+,]/)) {
      const v = part.trim();
      if (!v) continue;
      if (TB_LANGS.some((x) => x.toLowerCase() === v.toLowerCase())) langs.push(v);
      else if (!altTitle) altTitle = v;
    }
  }
  const ym = t.match(/\((\d{4})\)/);
  let clean = t.replace(/\[[^\]]*\]/g, "").replace(/\{[^}]*\}/g, "").replace(/\(\d{4}\)/, "");
  clean = clean.replace(TB_JUNK, " ").replace(/[-–—|]+\s*$/, "");
  // Peel bare language words off the tail, however many are stacked there.
  for (let i = 0; i < 5; i++) {
    const m = clean.match(new RegExp("[\\s+,-]+(" + TB_LANGS.join("|") + ")\\s*$", "i"));
    if (!m) break;
    const v = m[1];
    if (!langs.some((x) => x.toLowerCase() === v.toLowerCase())) langs.push(v);
    clean = clean.slice(0, m.index);
  }
  clean = clean.replace(/\s+/g, " ").trim();
  return { title: clean, year: ym ? ym[1] : null, languages: langs, altTitle };
}

function tbParseList(html) {
  const out = [];
  const re = /<article\b[\s\S]*?<\/article>/gi;
  let m;
  while ((m = re.exec(html)) && out.length < 30) {
    const block = m[0];
    const a = block.match(/<h2[^>]*>\s*<a[^>]*href="([^"]+)"[^>]*>([\s\S]*?)<\/a>/i);
    if (!a) continue;
    const href = a[1];
    const title = a[2].replace(/<[^>]+>/g, "").replace(/&amp;/g, "&").replace(/&#\d+;/g, "").trim();
    const img = block.match(/<img[^>]+src="([^"]+)"/i);
    const slug = (href.replace(/\/+$/, "").split("/").pop() || "").trim();
    if (!slug || !title) continue;
    out.push({ slug, title, poster: img ? img[1] : null, ...tbSplitTitle(title) });
  }
  return out;
}

function tbPageCount(html) {
  let max = 1;
  const re = /\/page\/(\d+)\//g;
  let m;
  while ((m = re.exec(html))) max = Math.max(max, Number(m[1]) || 1);
  return max;
}

/** Enrich with TMDB so the app gets the same card shape it gets everywhere else. */
async function tbEnrich(env, items, q) {
  await mapLimit(items, 5, async (it) => {
    if (quotaLeft(q) < 4) return;
    try {
      let r = await tmdb(env, "/search/movie", { query: it.title, year: it.year || undefined, include_adult: "false" }, 86400);
      let hit = (r.results || [])[0];
      // The feed is not only films. "Cooku With Comali Tamil S07 EP 42" is a television
      // episode and /search/movie will never find it, which is why 14 of 24 came back
      // unenriched on the first live run. /search/multi catches those.
      if (!hit && quotaLeft(q) >= 4) {
        r = await tmdb(env, "/search/multi", { query: it.title, include_adult: "false" }, 86400);
        hit = (r.results || []).find((x) => x.media_type === "movie" || x.media_type === "tv");
      }
      // Last try without the year: regional re-releases are often dated differently.
      if (!hit && it.year && quotaLeft(q) >= 4) {
        r = await tmdb(env, "/search/movie", { query: it.title, include_adult: "false" }, 86400);
        hit = (r.results || [])[0];
      }
      if (!hit) return;
      it.media_type = hit.media_type || "movie";
      it.tmdb_id = hit.id;
      it.tmdb_title = hit.title || hit.name || null;
      it.poster_path = hit.poster_path || null;
      it.backdrop_path = hit.backdrop_path || null;
      it.release_date = hit.release_date || hit.first_air_date || null;
      it.vote_average = hit.vote_average || null;
      it.overview = hit.overview || null;
    } catch {}
  });
  return items;
}

async function routeTamil(env, url, ctx) {
  const page = Math.max(1, Math.min(300, Number(url.searchParams.get("page") || 1)));
  const ck = new Request(`https://cache.local/tamil/v${TB_CACHE_V}?page=${page}`, { method: "GET" });
  const hit = await caches.default.match(ck);
  if (hit) return json({ ...(await hit.json()), cached: "edge" });

  const q = makeQuota(SUBREQUEST_CAP);
  const res = await tbFetch(page === 1 ? "/" : `/page/${page}/`, q, Date.now() + 20000);
  if (!res) return json({ movies: [], page, pages: 0, total: 0, error: "upstream_unreachable" }, 502);
  const items = tbParseList(res.text);
  const pages = tbPageCount(res.text);
  await tbEnrich(env, items, q);
  const body = { movies: items, page, pages, total: pages * 24, source: "1tamilblasters" };
  // An empty page is upstream having a bad minute, not a fact about the catalogue. Caching
  // it for six hours would turn one 504 into six hours of an empty shelf.
  if (!items.length) return json({ ...body, error: "upstream_empty" }, 503);
  const store = new Response(JSON.stringify(body), {
    headers: { "content-type": "application/json", "cache-control": "public, max-age=21600" },
  });
  if (ctx) ctx.waitUntil(caches.default.put(ck, store));
  return json(body, 200, { "cache-control": "public, max-age=21600" });
}

async function routeTamilDetail(env, slug, ctx) {
  const clean = String(slug || "").replace(/[^A-Za-z0-9_-]/g, "").slice(0, 120);
  if (!clean) return json({ found: false }, 400);
  const ck = new Request(`https://cache.local/tamil/v${TB_CACHE_V}/${clean}`, { method: "GET" });
  const hit = await caches.default.match(ck);
  if (hit) return json({ ...(await hit.json()), cached: "edge" });

  const q = makeQuota(SUBREQUEST_CAP);
  const res = await tbFetch(`/${clean}/`, q, Date.now() + 20000);
  if (!res) return json({ found: false }, 404);
  const html = res.text;
  const t = (html.match(/<h1[^>]*>([\s\S]*?)<\/h1>/i) || [])[1] || "";
  const title = t.replace(/<[^>]+>/g, "").trim();
  // Every embed on the page, not just the first. PvrPlay's own record exposes one.
  const embeds = [...new Set([
    ...[...html.matchAll(/<iframe[^>]+(?:data-)?src="([^"]+)"/gi)].map((m) => m[1]),
    ...[...html.matchAll(/https?:\/\/[a-z0-9.-]+\/e\/[A-Za-z0-9_-]{6,}/gi)].map((m) => m[0]),
  ])].filter((u) => /^https?:/i.test(u)).slice(0, 6);
  // The source writes every field the same way: <strong>Genres:</strong> a, b, c<br>
  // The previous guess matched the closing tag first and returned "s:", which is what a
  // regex written from memory instead of from the page gets you.
  const field = (name) => {
    const m = html.match(new RegExp("<strong>\\s*" + name + "\\s*:?\\s*<\\/strong>\\s*([^<]{0,400})", "i"));
    return m ? m[1].replace(/&#8217;/g, "\u2019").replace(/&amp;/g, "&").trim() : null;
  };
  const split = (v) => (v ? v.split(",").map((x) => x.trim()).filter(Boolean) : []);
  const meta = tbSplitTitle(title);
  const movie = {
    slug: clean, title, ...meta,
    poster: (html.match(/<img[^>]+src="(https:\/\/[^"]+wp-content[^"]+)"/i) || [])[1] || null,
    genres: split(field("Genres") || field("Genre")),
    cast: split(field("Starring by") || field("Starring") || field("Cast")),
    story: field("Story") || (html.match(/<strong>\s*Story\s*:?\s*<\/strong>\s*<br\s*\/?>([^<]{0,900})/i) || [])[1] || null,
    country: field("Country"), language: field("Language"),
    // The source uses several labels for the same thing: "Directed and written by",
    // "Directed by", "Written by". Read off the page's own <strong> labels, not guessed.
    director: field("Directed and written by") || field("Directed by") || field("Director"),
    writer: field("Written by") || field("Directed and written by") || field("Writer"),
    movieName: field("Movie Name"),
    embeds, embed_url: embeds[0] || null,
  };
  await tbEnrich(env, [movie], q);
  const body = { found: true, movie, source: "1tamilblasters" };
  const store = new Response(JSON.stringify(body), {
    headers: { "content-type": "application/json", "cache-control": "public, max-age=21600" },
  });
  if (ctx) ctx.waitUntil(caches.default.put(ck, store));
  return json(body, 200, { "cache-control": "public, max-age=21600" });
}

async function routeGenres(env) {
  const [m, t] = await Promise.all([
    tmdb(env, "/genre/movie/list", {}, 86400),
    tmdb(env, "/genre/tv/list", {}, 86400),
  ]);
  return json({ movie: m.genres, tv: t.genres }, 200, { "cache-control": "public, max-age=86400" });
}

async function routeBrowse(env, url, country, ctx) {
  const family = familyOn(url);
  const type = url.searchParams.get("type") === "tv" ? "tv" : "movie";
  const genre = url.searchParams.get("genre");
  const lang = url.searchParams.get("lang");
  const sort = url.searchParams.get("sort") || "popularity.desc";
  const page = Number(url.searchParams.get("page") || 1);
  const d = await tmdb(env, `/discover/${type}`, {
    with_genres: genre, with_original_language: lang, sort_by: sort,
    "vote_count.gte": sort.startsWith("vote_average") ? 200 : 30,
    page, ...famParams(family, type),
  }, 900);
  const items = dropAdult(cards(d.results, 20), family);
  await withCerts(env, [items], country, ctx);
  return json({
    type, genre, lang, sort, page, totalPages: d.total_pages, items,
  }, 200, { "cache-control": "public, max-age=900" });
}

/** The real US certificate for one title, cached for a day. Never inferred. */
async function certOf(env, type, id) {
  try {
    if (type === "movie") {
      const d = await tmdb(env, `/movie/${id}/release_dates`, {}, 86400);
      const us = (d.results || []).find((r) => r.iso_3166_1 === "US");
      return us?.release_dates?.find((x) => x.certification)?.certification || null;
    }
    const d = await tmdb(env, `/tv/${id}/content_ratings`, {}, 86400);
    return (d.results || []).find((r) => r.iso_3166_1 === "US")?.rating || null;
  } catch { return null; }
}

/** Family Mode search: certificates are fetched for real and adult ones are removed. */
async function familyFilter(env, list) {
  const checked = await Promise.all(list.slice(0, 18).map(async (c) => {
    const cert = await certOf(env, c.type, c.id);
    if (!cert) return null;                                   // unverified means not shown
    const up = cert.toUpperCase();
    if (ADULT_CERTS.has(up)) return null;
    return { ...c, cert };
  }));
  return checked.filter(Boolean);
}

/**
 * What people are really searching for.
 *
 * MovieBox's "Everyone is searching" is its own users' searches, and no metadata provider
 * can supply that: TMDB knows what the world watches, not what THIS app's viewers typed. So
 * it is counted here, from real searches, and shown only once there are enough of them to
 * mean anything. Until then the app is told `enough: false` and shows TMDB's trending under
 * an honest heading instead of putting borrowed data under a claim about our own users.
 *
 * Only the words typed are stored, never who typed them.
 */
async function bumpSearch(env, q) {
  if (!env.STORE) return;
  const label = String(q || "").trim().replace(/\s+/g, " ").slice(0, 60);
  const key = label.toLowerCase();
  if (key.length < 2) return;
  try {
    await env.STORE.prepare(
      `INSERT INTO searches (q, label, n, last) VALUES (?1, ?2, 1, ?3)
       ON CONFLICT(q) DO UPDATE SET n = n + 1, last = excluded.last, label = excluded.label`)
      .bind(key, label, Math.floor(Date.now() / 1000)).run();
  } catch {}
}

/*
 * 2026-10-06: this one query was 70% of everything D1 read in a day (a full scan of the
 * `searches` table, ~6,300 rows, on every open of the search page: 1.28M rows in three days
 * against the free tier's 5M a day). The list changes slowly and is the same for everyone,
 * so it is now held in the edge cache for five minutes per datacentre; the phone sees the
 * same JSON, at most five minutes behind, and D1 is read a few times an hour instead of a
 * few hundred times a day. An index on (n, last) is added separately.
 */
const SEARCHES_CACHE_KEY = "https://cache.local/v1/searches/v1";

async function routeSearches(env, ctx) {
  const empty = { enough: false, items: [] };
  if (!env.STORE) return json(empty, 200, { "cache-control": "public, max-age=300" });
  let cache = null;
  try {
    cache = caches.default;
    const hit = await cache.match(SEARCHES_CACHE_KEY);
    if (hit) return hit;
  } catch { cache = null; }
  const since = Math.floor(Date.now() / 1000) - 30 * 86400;
  try {
    const rs = await env.STORE.prepare(
      `SELECT label, n FROM searches WHERE last > ?1 AND n >= 3 ORDER BY n DESC, last DESC LIMIT 12`)
      .bind(since).all();
    const items = ((rs && rs.results) || []).map((r) => ({ q: r.label, n: r.n }));
    // Six distinct terms with three searches each is the floor for calling anything
    // "everyone". Below it the app says "Trending now" and shows TMDB's list instead.
    const res = json({ enough: items.length >= 6, items }, 200, { "cache-control": "public, max-age=300" });
    if (cache) {
      const put = cache.put(SEARCHES_CACHE_KEY, res.clone());
      if (ctx && ctx.waitUntil) ctx.waitUntil(put); else await put;
    }
    return res;
  } catch {
    return json(empty, 200, { "cache-control": "public, max-age=60" });
  }
}

/*
 * REACTIONS ON CLIPS — ours, not the origin's (owner, 2026-09-16)
 * =============================================================================
 * *"এখানে যদি Reaction দেওয়ার সিস্টেম থাকতো তাহলে ষোলোকলা পূর্ণ হতো ভাই"*
 *
 * The origin has no reaction API we may write to, so the counts are this app's own: one
 * row per clip and kind in D1, incremented by the handset. That also means they are real
 * numbers about our own viewers rather than a decoration — and they survive a reinstall,
 * which a number kept on the phone would not.
 *
 * The table is created on first use, so moving accounts needs no migration step (the same
 * reason `storePut` heals itself). Kinds are an allowlist: an unknown kind is 400 rather
 * than a new column of junk, and one POST moves one count by one.
 */
const CLIP_REACTIONS = ["like", "love", "funny", "wow"];
let CLIP_TABLE_READY = false;

async function ensureClipTable(env) {
  if (CLIP_TABLE_READY || !env.STORE) return CLIP_TABLE_READY;
  try {
    await env.STORE.prepare(
      `CREATE TABLE IF NOT EXISTS clip_reactions (
         mini_id TEXT NOT NULL,
         kind TEXT NOT NULL,
         n INTEGER NOT NULL DEFAULT 0,
         updated_at INTEGER,
         PRIMARY KEY (mini_id, kind)
       )`).run();
    CLIP_TABLE_READY = true;
  } catch {}
  return CLIP_TABLE_READY;
}

/** The counts for up to forty clips in one round trip: a feed page asks once. */
async function routeClipReactions(env, url) {
  const ids = (url.searchParams.get("ids") || "")
    .split(",").map((x) => x.trim()).filter(Boolean).slice(0, 40);
  const empty = { items: {} };
  if (!ids.length || !env.STORE) return json(empty, 200, { "cache-control": "no-store" });
  if (!(await ensureClipTable(env))) return json(empty, 200, { "cache-control": "no-store" });
  try {
    const marks = ids.map((_, i) => "?" + (i + 1)).join(",");
    const rs = await env.STORE.prepare(
      `SELECT mini_id, kind, n FROM clip_reactions WHERE mini_id IN (${marks})`)
      .bind(...ids).all();
    const items = {};
    for (const row of (rs && rs.results) || []) {
      if (!items[row.mini_id]) items[row.mini_id] = {};
      items[row.mini_id][row.kind] = row.n;
    }
    return json({ items }, 200, { "cache-control": "no-store" });
  } catch {
    return json(empty, 200, { "cache-control": "no-store" });
  }
}

async function routeClipReact(env, request) {
  let body = {};
  try { body = await request.json(); } catch {}
  const miniId = String(body.miniId || "").trim().slice(0, 64);
  const kind = String(body.kind || "").trim().toLowerCase();
  // A tap adds one, a second tap on the same reaction takes it back. Nothing else.
  const delta = body.delta === -1 ? -1 : 1;
  if (!miniId || !CLIP_REACTIONS.includes(kind)) return json({ error: "bad_request" }, 400);
  if (!env.STORE || !(await ensureClipTable(env))) return json({ counts: {} });
  const now = Math.floor(Date.now() / 1000);
  try {
    await env.STORE.prepare(
      `INSERT INTO clip_reactions (mini_id, kind, n, updated_at) VALUES (?1, ?2, ?3, ?4)
       ON CONFLICT(mini_id, kind) DO UPDATE SET
         n = MAX(0, clip_reactions.n + ?3), updated_at = ?4`)
      .bind(miniId, kind, delta, now).run();
    const rs = await env.STORE.prepare(
      `SELECT kind, n FROM clip_reactions WHERE mini_id = ?1`).bind(miniId).all();
    const counts = {};
    for (const row of (rs && rs.results) || []) counts[row.kind] = row.n;
    return json({ counts }, 200, { "cache-control": "no-store" });
  } catch (e) {
    return json({ counts: {} }, 200, { "cache-control": "no-store" });
  }
}

/*
 * =============================================================================
 * WHAT OUR VIEWERS ASK FOR — THE COMING SOON REQUEST BOOK (owner, 2026-09-16)
 * =============================================================================
 * *"Coming Soon গুলোর ক্ষেত্রে যেনো কখনোই Play ও Download Option না থাকে … সেখানে
 * moviebox এর মতো থাকে যেখান থেকে ইউজাররা admin কে রিকোয়েস্ট করতে পারবে আর admin panel
 * থেকেও বুঝা যাবে যে ইউজাররা রিকোয়েস্ট করছে … আর ইউজাররাও বুঝতে পারবে কোনটাতে কত রিকোয়েস্ট
 * পরলো"*
 *
 * Measured first, 2026-09-16: their own calendar section carries 41 titles today, and 39
 * of them truly hold no file — every one was asked for a stream twice (flat, and season 1
 * episode 1) and answered with none, while the two the section marks as having one really
 * do play. So a Coming Soon page must not offer Play or Download at all; what it offers
 * instead is this.
 *
 * There is no request API of theirs to write to (four candidate paths, all 404 the same
 * day), and their yellow "+2363" badge is not a request count — no such field exists in
 * their answer — so nothing here is copied from them or invented. These numbers are our
 * own viewers': one row per title per phone, so one person counts once and counts once
 * only, however many times they tap.
 *
 * `who` is never stored as sent: the phone sends the id it already uses for its device
 * slot (itself a SHA-256 of ANDROID_ID) and this hashes it again with the title, so a row
 * cannot be traced back to a handset even from inside the database. What the panel reads
 * is the count and nothing else.
 */
let REQ_TABLE_READY = false;

async function ensureRequestTable(env) {
  if (REQ_TABLE_READY || !env.STORE) return REQ_TABLE_READY;
  try {
    await env.STORE.prepare(
      `CREATE TABLE IF NOT EXISTS title_requests (
         subject_id TEXT NOT NULL,
         who TEXT NOT NULL,
         title TEXT,
         poster TEXT,
         release_date TEXT,
         created_at INTEGER,
         PRIMARY KEY (subject_id, who)
       )`).run();
    REQ_TABLE_READY = true;
  } catch {}
  return REQ_TABLE_READY;
}

/** One-way hash of a phone id, salted with the title so rows cannot be joined up. */
async function requestWho(subjectId, raw) {
  const seed = "mhreq:" + subjectId + ":" + String(raw || "");
  try {
    const d = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(seed));
    return [...new Uint8Array(d)].map((b) => b.toString(16).padStart(2, "0")).join("").slice(0, 32);
  } catch {
    // No WebCrypto (never on Workers): still never store the raw id.
    let h = 0;
    for (let i = 0; i < seed.length; i++) h = (h * 31 + seed.charCodeAt(i)) | 0;
    return "x" + (h >>> 0).toString(16);
  }
}

/** How many people asked for each of up to forty titles: one round trip for a shelf. */
async function routeTitleRequests(env, url) {
  const ids = (url.searchParams.get("ids") || "")
    .split(",").map((x) => x.trim()).filter(Boolean).slice(0, 40);
  const empty = { items: {} };
  if (!ids.length || !env.STORE) return json(empty, 200, { "cache-control": "no-store" });
  if (!(await ensureRequestTable(env))) return json(empty, 200, { "cache-control": "no-store" });
  try {
    const marks = ids.map((_, i) => "?" + (i + 1)).join(",");
    const rs = await env.STORE.prepare(
      `SELECT subject_id, COUNT(*) AS n FROM title_requests
       WHERE subject_id IN (${marks}) GROUP BY subject_id`).bind(...ids).all();
    const items = {};
    for (const row of (rs && rs.results) || []) items[row.subject_id] = row.n;
    return json({ items }, 200, { "cache-control": "no-store" });
  } catch {
    return json(empty, 200, { "cache-control": "no-store" });
  }
}

/**
 * This viewer asks for one title. Idempotent by design: a second tap from the same phone
 * changes nothing and still answers with the true count, so the number on screen is the
 * book's own and not something the phone added up.
 */
async function routeTitleRequest(env, request) {
  let body = {};
  try { body = await request.json(); } catch {}
  const subjectId = String(body.subjectId || "").trim().slice(0, 64);
  const who = String(body.who || "").trim().slice(0, 128);
  if (!subjectId || !who) return json({ error: "bad_request" }, 400);
  if (!env.STORE || !(await ensureRequestTable(env))) return json({ count: 0, mine: false });
  const title = String(body.title || "").trim().slice(0, 200);
  const poster = String(body.poster || "").trim().slice(0, 400);
  const releaseDate = String(body.releaseDate || "").trim().slice(0, 32);
  const now = Math.floor(Date.now() / 1000);
  try {
    const key = await requestWho(subjectId, who);
    await env.STORE.prepare(
      `INSERT INTO title_requests (subject_id, who, title, poster, release_date, created_at)
       VALUES (?1, ?2, ?3, ?4, ?5, ?6)
       ON CONFLICT(subject_id, who) DO UPDATE SET
         title = COALESCE(NULLIF(?3, ''), title_requests.title),
         poster = COALESCE(NULLIF(?4, ''), title_requests.poster),
         release_date = COALESCE(NULLIF(?5, ''), title_requests.release_date)`)
      .bind(subjectId, key, title, poster, releaseDate, now).run();
    const rs = await env.STORE.prepare(
      `SELECT COUNT(*) AS n FROM title_requests WHERE subject_id = ?1`).bind(subjectId).first();
    return json({ count: (rs && rs.n) || 0, mine: true }, 200, { "cache-control": "no-store" });
  } catch {
    return json({ count: 0, mine: false }, 200, { "cache-control": "no-store" });
  }
}

/**
 * The request book itself, most-wanted first — what the panel shows the owner.
 *
 * Aggregates only: a title, how many asked, when the last one asked. No `who` column
 * leaves this worker, so the list says what to go and get and nothing about anybody.
 */
async function routeTopRequests(env, url) {
  const limit = Math.min(200, Math.max(1, Number(url.searchParams.get("limit") || 100) || 100));
  const empty = { items: [] };
  if (!env.STORE || !(await ensureRequestTable(env))) return json(empty, 200, { "cache-control": "no-store" });
  try {
    const rs = await env.STORE.prepare(
      `SELECT subject_id,
              MAX(title) AS title,
              MAX(poster) AS poster,
              MAX(release_date) AS release_date,
              COUNT(*) AS n,
              MAX(created_at) AS last
       FROM title_requests GROUP BY subject_id
       ORDER BY n DESC, last DESC LIMIT ?1`).bind(limit).all();
    const items = ((rs && rs.results) || []).map((r) => ({
      subjectId: r.subject_id,
      title: r.title || "",
      poster: r.poster || null,
      releaseDate: r.release_date || null,
      count: r.n,
      last: r.last || null,
    }));
    return json({ items }, 200, { "cache-control": "no-store" });
  } catch {
    return json(empty, 200, { "cache-control": "no-store" });
  }
}

async function routeSearch(env, url, country, ctx) {
  const q = url.searchParams.get("q");
  const family = familyOn(url);
  const page = url.searchParams.get("page") || 1;
  if (!q || q.trim().length < 1) return json({ query: "", results: [] });
  const d = await tmdb(env, "/search/multi", { query: q, include_adult: "false", page }, 300);
  let results = dropAdult(
    (d.results || []).filter((x) => x.media_type !== "person").map(card).filter(Boolean),
    family
  );
  if (family) results = await familyFilter(env, results);
  let corrected = null;
  // Typo tolerance: if TMDB finds nothing, ask it again with a trimmed query and keep
  // only titles that are genuinely close to what was typed.
  if (results.length < 4 && q.trim().length >= 4) {
    const probe = q.trim().slice(0, Math.max(3, q.trim().length - 2));
    const alt = await tmdb(env, "/search/multi", { query: probe, include_adult: "false" }, 300);
    const pool = (alt.results || []).filter((x) => x.media_type !== "person").map(card).filter(Boolean);
    const scored = pool
      .map((c) => ({ c, d: distance(q.trim().toLowerCase(), c.title.toLowerCase()) }))
      .filter((x) => x.d <= Math.max(2, Math.floor(q.trim().length * 0.34)))
      .sort((a, b) => a.d - b.d);
    if (scored.length) {
      const have = new Set(results.map((r) => r.id));
      let extra = scored.map((x) => x.c).filter((c) => !have.has(c.id));
      if (family) extra = await familyFilter(env, extra);
      if (results.length === 0 && extra.length) corrected = scored[0].c.title;
      results = [...results, ...extra];
    }
  }
  // Search order is TMDB's relevance and nothing else.
  //
  // Cards were briefly sorted by whether they had artwork (2026-09-11, same day, removed
  // the same day). Two reasons it was wrong. It answered the wrong measurement: of 121
  // results across 21 ordinary queries, 27 lacked a *backdrop* but had a perfectly good
  // poster, and only 1 had neither — so it moved almost nothing while risking the thing
  // that matters most, which is that the title somebody typed is the first one they see.
  // A title with no artwork can be the most wanted title of the week. The real fix is in
  // the app: draw the poster as a poster instead of stretching it into a banner.
  await withCerts(env, [results], country, ctx);
  // Only a search that found something is counted. Half-typed words on the way to a real
  // query would otherwise become the most popular searches in the app.
  if (ctx && results.length > 0 && String(page) === "1") ctx.waitUntil(bumpSearch(env, q).catch(() => {}));
  return json({ query: q, corrected, page: d.page, totalPages: d.total_pages, results });
}

/** Levenshtein against the leading slice of a title, so "avengrs" still finds "Avengers: Endgame". */
function distance(a, b) {
  const bb = b.slice(0, Math.max(a.length, 3));
  const m = a.length, n = bb.length;
  let prev = Array.from({ length: n + 1 }, (_, i) => i);
  for (let i = 1; i <= m; i++) {
    const cur = [i];
    for (let j = 1; j <= n; j++) {
      cur[j] = Math.min(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + (a[i - 1] === bb[j - 1] ? 0 : 1));
    }
    prev = cur;
  }
  return prev[n];
}

async function routeTitle(env, type, id, country, ctx) {
  const append = type === "tv"
    ? "credits,aggregate_credits,images,videos,external_ids,recommendations,similar,keywords,content_ratings,watch/providers"
    : "credits,images,videos,external_ids,recommendations,similar,keywords,release_dates,watch/providers";
  const d = await tmdb(env, `/${type}/${id}`, { append_to_response: append, include_image_language: "en,null" }, 3600);
  const logo = (d.images?.logos || []).find((l) => l.iso_639_1 === "en") || (d.images?.logos || [])[0];
  const videos = (d.videos?.results || []).filter((v) => v.site === "YouTube");
  const trailer = videos.find((v) => v.type === "Trailer") || videos[0];
  let cert = null;
  let matureTitle = false;
  if (type === "movie") {
    const map = certMap("movie", d.release_dates);
    const hit = pickCert(map, country);
    cert = hit ? hit.cert : null;
    matureTitle = hit ? hit.mature : d.adult === true;
    if (ctx) ctx.waitUntil(storePutMany(env, [[certKey("movie", id), JSON.stringify(map)]], CERT_TTL).catch(() => {}));
  } else {
    const map = certMap("tv", d.content_ratings);
    const hit = pickCert(map, country);
    cert = hit ? hit.cert : null;
    matureTitle = hit ? hit.mature : d.adult === true;
    if (ctx) ctx.waitUntil(storePutMany(env, [[certKey("tv", id), JSON.stringify(map)]], CERT_TTL).catch(() => {}));
  }
  const adult = d.adult === true || (cert ? ADULT_CERTS.has(cert) : false);

  // TV credits are richer in aggregate_credits: it spans the whole run, not one episode.
  const rawCast = type === "tv" && d.aggregate_credits?.cast?.length
    ? d.aggregate_credits.cast.map((c) => ({
        id: c.id,
        name: c.name,
        character: (c.roles || []).map((r) => r.character).filter(Boolean).join(", "),
        episodes: c.total_episode_count || null,
        photo: c.profile_path ? IMG + "/w185" + c.profile_path : null,
      }))
    : (d.credits?.cast || []).map((c) => ({
        id: c.id, name: c.name, character: c.character || "", episodes: null,
        photo: c.profile_path ? IMG + "/w185" + c.profile_path : null,
      }));

  const rawCrew = type === "tv" && d.aggregate_credits?.crew?.length
    ? d.aggregate_credits.crew.map((c) => ({ name: c.name, job: (c.jobs || []).map((j) => j.job)[0] || c.department, photo: c.profile_path ? IMG + "/w185" + c.profile_path : null }))
    : (d.credits?.crew || []).map((c) => ({ name: c.name, job: c.job, photo: c.profile_path ? IMG + "/w185" + c.profile_path : null }));

  const KEY_JOBS = ["Director", "Creator", "Writer", "Screenplay", "Story", "Producer",
    "Executive Producer", "Original Music Composer", "Director of Photography", "Editor",
    "Production Design", "Costume Design", "Casting"];
  const crew = [];
  for (const job of KEY_JOBS) {
    const people = rawCrew.filter((c) => c.job === job).map((c) => c.name);
    const uniq = [...new Set(people)];
    if (uniq.length) crew.push({ job, names: uniq.slice(0, 6) });
  }
  const creators = (d.created_by || []).map((c) => c.name);
  if (creators.length) crew.unshift({ job: "Creator", names: creators });

  const providers = d["watch/providers"]?.results?.US;
  const watchOn = [...new Set([
    ...(providers?.flatrate || []).map((p) => p.provider_name),
    ...(providers?.free || []).map((p) => p.provider_name),
  ])];

  // The servers for this title are resolved while the viewer reads the synopsis, so the
  // Play tap and the Download sheet find a warm list instead of paying 12-22 seconds for
  // a cold one. Films only: an episode is chosen after this page, and the episode a
  // viewer will tap is not knowable from here (the season list warms its own first
  // episode, and playing one warms the next).
  if (ctx && type === "movie") {
    ctx.waitUntil((async () => {
      if (await playIsWarm(env, "movie", id, null, null, true)) return;
      if (!warmOnce(`open:movie:${id}`)) return;
      await warmPlay(env, ctx, "movie", id, null, null, true);
    })());
  }

  return json({
    id: d.id, type,
    title: d.title || d.name,
    originalTitle: d.original_title || d.original_name,
    tagline: d.tagline || null,
    overview: d.overview || null,
    year: yearOf(d),
    releaseDate: d.release_date || d.first_air_date || null,
    lastAirDate: d.last_air_date || null,
    runtime: d.runtime || (d.episode_run_time || [])[0] || null,
    score: d.vote_count > 0 && d.vote_average ? Math.round(d.vote_average * 10) / 10 : null,
    votes: d.vote_count || null,
    popularity: d.popularity ? Math.round(d.popularity) : null,
    certification: cert,
    mature: matureTitle,
    adult,
    status: d.status,
    genres: (d.genres || []).map((g) => g.name),
    languages: (d.spoken_languages || []).map((l) => l.english_name),
    countries: (d.production_countries || []).map((c) => c.name),
    companies: (d.production_companies || []).map((c) => ({ name: c.name, logo: c.logo_path ? IMG + "/w185" + c.logo_path : null })),
    networks: (d.networks || []).map((n) => n.name),
    budget: d.budget || null, revenue: d.revenue || null,
    keywords: ((d.keywords?.keywords) || (d.keywords?.results) || []).map((k) => k.name).slice(0, 20),
    collection: d.belongs_to_collection ? { id: d.belongs_to_collection.id, name: d.belongs_to_collection.name } : null,
    imdbId: d.external_ids?.imdb_id || d.imdb_id || null,
    homepage: d.homepage || null,
    poster: d.poster_path ? IMG + "/w500" + d.poster_path : null,
    backdrop: d.backdrop_path ? IMG + "/original" + d.backdrop_path : null,
    logo: logo ? IMG + "/w500" + logo.file_path : null,
    trailer: trailer ? `https://www.youtube.com/watch?v=${trailer.key}` : null,
    videos: videos.slice(0, 8).map((v) => ({ name: v.name, type: v.type, key: v.key })),
    watchOn,
    seasons: (d.seasons || []).filter((s) => s.season_number > 0).map((s) => ({
      number: s.season_number, name: s.name, episodes: s.episode_count,
      air: s.air_date, poster: s.poster_path ? IMG + "/w342" + s.poster_path : null,
    })),
    numberOfSeasons: d.number_of_seasons || null,
    numberOfEpisodes: d.number_of_episodes || null,
    cast: rawCast.slice(0, 40),
    crew,
    recommendations: cards(d.recommendations?.results, 20),
    similar: cards(d.similar?.results, 20),
  }, 200, { "cache-control": "public, max-age=3600" });
}

async function routeSeason(env, id, season, ctx) {
  const d = await tmdb(env, `/tv/${id}/season/${season}`, {}, 3600);
  // The viewer is looking at this season's episode list right now, so its first episode
  // is resolved behind this answer. Playing an episode warms the next one after it, so
  // one warm here is what starts a whole binge off with no spinner.
  const firstEp = (d.episodes || []).map((e) => e.episode_number).filter((n) => n > 0).sort((a, b) => a - b)[0];
  if (ctx && firstEp) {
    ctx.waitUntil((async () => {
      if (await playIsWarm(env, "tv", id, season, firstEp, false)) return;
      if (!warmOnce(`open:tv:${id}:${season}:${firstEp}`)) return;
      await warmPlay(env, ctx, "tv", id, season, firstEp, false);
    })());
  }
  return json({
    season: d.season_number, name: d.name, overview: d.overview,
    episodes: (d.episodes || []).map((e) => ({
      number: e.episode_number, name: e.name, overview: e.overview,
      air: e.air_date, runtime: e.runtime,
      still: e.still_path ? IMG + "/w300" + e.still_path : null,
      score: e.vote_count > 0 && e.vote_average ? Math.round(e.vote_average * 10) / 10 : null,
    })),
  }, 200, { "cache-control": "public, max-age=3600" });
}

async function routePerson(env, id) {
  const d = await tmdb(env, `/person/${id}`, { append_to_response: "combined_credits,images" }, 86400);
  const credits = (d.combined_credits?.cast || [])
    .sort((a, b) => (b.popularity || 0) - (a.popularity || 0));
  return json({
    id: d.id, name: d.name, birthday: d.birthday, deathday: d.deathday,
    place: d.place_of_birth, biography: d.biography || null,
    knownFor: d.known_for_department,
    photo: d.profile_path ? IMG + "/w342" + d.profile_path : null,
    credits: cards(credits, 30),
  }, 200, { "cache-control": "public, max-age=86400" });
}


// ---------- playback ----------
//
// Rewritten 2026-08-21 after measuring 277 real sources across 18 titles against the live
// resolvers. Everything in this section is driven by what those measurements showed, and
// every claim in a comment was reproduced live before it was written down.
//
// What the measurement found, and what each part below does about it:
//
//  1. MP4 is not "unsupported", it is broken upstream. 13 of 16 MovieBoxV2 MP4 links come
//     back with the last query parameter replaced by U+FFFD, and the CloudFront ones have
//     no Key-Pair-Id at all. Every one of them answers 428 or 403 MissingKey, direct, via
//     the proxy, cleaned, and with every header combination. 111 MP4 sources over 18
//     titles, none playable. They used to eat about 40% of the probe budget and every
//     failover attempt. `brokenLink()` now rejects them before a single byte is fetched
//     and says why, instead of pretending to measure them.
//
//  2. HLS was judged with a stopwatch that was too short. A working Multimovies stream
//     answered in 11.5 s, then 8.4 s, then 2.2 s on three consecutive tries. The old
//     quick pass allowed 2200 ms per source and 3600 ms for the whole list, so a healthy
//     HLS server was recorded as dead. Budgets are per family now, and slow does not mean
//     dead: it means slow, and it is ranked as slow.
//
//  3. The relay family got no headers. `proxyHostHeaders` only knew *.cinemaos.in and
//     *.cinemaos.live, so cinemaos-relay.<random>.workers.dev, where most HLS actually
//     lives, was called with no Referer or Origin at all.
//
//  4. Relay hostnames rotate inside an hour and burn out. Seen live: qjkl1qn at 18:47,
//     qqpjxex at 19:05, and several answering Cloudflare error 1027, which is the
//     workers.dev daily quota and lasts until 00:00 UTC. That is a property of the route,
//     not of the film, so it is remembered per host rather than rediscovered per title.
//
//  5. The order decided who got measured, and the order was a guess. The old rank() put
//     HLS above DASH before anything had been contacted, then only the first six were
//     checked. DASH was the one family with a 100% success rate in the survey, so the
//     guess was actively pushing the good servers out of the measured window.
//
//  6. A number measured at Cloudflare's edge is not what the phone will get. Redflix's
//     proxy answers our datacentre with Cloudflare's "Just a moment" challenge and
//     hanerix answers 403, while the same hosts commonly work from a mobile IP. So the
//     edge verdict is published as evidence, never as a death sentence, and the app is
//     given a short `race` list to settle it from the device (`/v1/report` feeds the
//     result back so the ranking learns from real phones).
//
//  7. Nothing measured throughput. The old check read the DASH initialisation segment,
//     which is about 700 bytes, so its "speed" was meaningless. A server can answer in
//     60 ms and then deliver at 100 KB/s. Real media segments are pulled now and timed.
//
//  8. Codec was read wrong and then weighted backwards. codecFromManifest returned the
//     first codecs="..." string in the whole manifest, so a multi-representation MPD was
//     mislabelled, and H.264 was then preferred over HEVC across the board. On the fleet
//     this project actually serves, HEVC DASH is the fastest and most reliable family.
//     The client states what it can decode and the ranking respects that.

const PROXY_PATH_RE =
  /(m3u8[-_]?proxy|mp4[-_]?proxy|hls[-_]?proxy|hlsproxy|cors-m3u8-proxy|proxy\.php|cinemaos-video|\/api\/proxy|\/proxy\b|relay)/i;
const MEDIA_URL_RE = /\.(m3u8|mpd|mp4|mkv|webm|m4v|ts|txt)(\?|$)/i;
const MEDIA_PATH_RE = /(\/hls\/|\/dash\/|\/resource\/|\/stream\/|\/file\d?\/|playstream|master|index_web|\/bt\/)/i;
const EMBED_PAGE_RE = /^https?:\/\/[^/]+\/e\/[A-Za-z0-9_-]+\/?$/i;

function looksLikeMedia(u) {
  return MEDIA_URL_RE.test(u) || MEDIA_PATH_RE.test(u);
}

/**
 * Links that cannot possibly work, recognised without spending a request.
 *
 * All three shapes were confirmed live on 2026-08-21 against bcdn3, macdn and hcdn
 * hakunaymatata: a truncated signature answers 428 Precondition Required, and a
 * CloudFront URL with no Key-Pair-Id answers 403 MissingKey. Cleaning the tail, adding
 * Range, adding a Referer, going through PvrPlay's own /api/cinemaos-video and wrapping
 * it in aoneroom's playstream were all tried; every one of them still failed.
 *
 * These are reported to the client as skipped with a reason, never silently dropped, so
 * the server sheet can say "broken link upstream" instead of "checking" forever.
 */
function cleanUrl(u) {
  let s = String(u || "");
  // Tab, NUL, control bytes and U+FFFD glued to the tail of an otherwise complete URL.
  s = s.replace(/[\s\uFFFD\u0000-\u001F]+$/g, "");
  // The same junk, percent-encoded, when it rides inside a proxy's own query string.
  s = s.replace(/(?:%09|%20|%0A|%0D|%EF%BF%BD|%00)+$/gi, "");
  return s;
}

/**
 * Only what cannot be a URL at all. Everything else is measured, never assumed.
 *
 * The previous brokenLink() also rejected anything carrying U+FFFD as "truncated-upstream"
 * and anything CloudFront-shaped without a Key-Pair-Id as "unsigned-cloudfront", without
 * spending a request. Re-measured 2026-08-22 over 240 live sources on 8 titles: the tail
 * is junk appended to a complete URL, not a truncated signature, and once trimmed the
 * macdn CloudFront family answered 206 with real `ftypisom` bytes. Five sources per
 * survey were being thrown away for a shape. A link is now only ever declared dead by a
 * measurement.
 */
function hardBroken(u) {
  const s = cleanUrl(u);
  if (!s) return "empty";
  if (!/^https?:\/\/[^/\s?#]+/i.test(s)) return "not-a-url";
  return null;
}

/** A shape that usually fails. Lowers the order it is measured in, never a verdict. */
function suspectLink(u) {
  let s = cleanUrl(u);
  try { s = decodeURIComponent(s); } catch {}
  if (/[?&]Signature=/.test(s) && !/[?&]Key-Pair-Id=/.test(s)) return true;
  if (/[?&]Policy=/.test(s) && !/[?&]Signature=/.test(s)) return true;
  return false;
}

/**
 * Reasons that describe our vantage point rather than the server.
 *
 * Cloudflare's datacentre is not a handset. Measured 2026-08-22 by replaying all 240
 * sources from the eight-title survey, same URL and same headers, from an ordinary host:
 * 79 of them that the edge check had recorded as dead served a real manifest or real
 * video bytes. 26 were aoneroom DASH the edge saw as 429, 39 were HLS the edge could not
 * connect to at all, 9 were DASH the same, 5 were MP4 rejected by shape. Recording those
 * as `ok:false` is exactly what left Dune Part Two reporting zero working servers while
 * twelve of them played end to end. They are now `ok:null` with `edgeBlind:true`, which
 * keeps them in the running, keeps them in the race list, and lets the phone settle it.
 */
const EDGE_BLIND = new Set([
  "rate-limited", "network", "timeout", "bot-challenge", "forbidden",
  "segment-forbidden", "segment-timeout", "segment-network", "no-budget", "not-reached",
]);

function isEdgeBlind(reason) {
  const r = String(reason || "");
  if (EDGE_BLIND.has(r)) return true;
  // A status-suffixed reason that is about access or the upstream being busy, not content.
  return /^(manifest|segment|playlist)-(401|403|405|408|409|423|425|429|5\d\d)$/.test(r);
}

function headersFromQuery(q) {
  const h = {};
  const raw = q.get("headers") || q.get("header") || q.get("h");
  if (raw) {
    try {
      const parsed = JSON.parse(raw);
      for (const [k, v] of Object.entries(parsed)) if (typeof v === "string") h[k] = v;
    } catch {}
  }
  const ref = q.get("referer") || q.get("referrer") || q.get("ref") || q.get("ebd");
  const org = q.get("origin");
  if (ref && !h.Referer) h.Referer = ref;
  if (org && !h.Origin) h.Origin = org;
  if (h.Referer && !h.Origin) { try { h.Origin = new URL(h.Referer).origin; } catch {} }
  return h;
}

/**
 * The site a host belongs to, so it can be given the Referer and Origin it checks for.
 * Extended after finding that the whole cinemaos-relay.*.workers.dev family, which is
 * where most HLS lives, was being called with no headers at all.
 */
function proxyHostHeaders(host) {
  const h = String(host || "").toLowerCase();
  const site = (u) => ({ Referer: u + "/", Origin: u });
  if (/(^|\.)cinemaos\.(in|live)$/.test(h)) return site("https://cinemaos.live");
  if (/cinemaos/.test(h)) return site("https://cinemaos.live");
  if (/(risefall|wackstream|digitalcinemaos|dolphin-d55)\.workers\.dev$/.test(h)) return site("https://cinemaos.live");
  if (/(^|\.)modiplay\.xyz$/.test(h) || /(^|\.)hanerix\.com$/.test(h)) return site("https://hanerix.com");
  if (/(^|\.)pvrplay\.(online|in)$/.test(h)) return site("https://pvrplay.online");
  if (/(^|\.)reelsdownload\.online$/.test(h)) return site("https://pvrplay.online");
  if (/aoneroom|hakunaymatata/.test(h)) return site("https://moviebox.ng");
  return {};
}

/**
 * Deep peeling, used ONLY to ADD routes. `unwrap()` above is deliberately left alone,
 * because normalise() builds `s.url` from it and `s.url` is the "direct" route. Changing
 * that changes what every source IS, not just what else we could try.
 *
 * This was learned the hard way. On 2026-08-24 the deep peel was put inside unwrap(),
 * deployed, and 25 of 28 titles fell to 8 within six minutes:
 *   - mb2 went 403 everywhere, because rebuilding headers from the URL alone drops the
 *     headers the scraper attached to the source object;
 *   - va answered `segment-400` and `segment-414`, because for that family the wrapper is
 *     doing real work one layer below the manifest, shortening segment URLs. The origin
 *     serves the master playlist perfectly, which is exactly why a manifest-only check
 *     said it was fine.
 * Rolled back in six minutes. So: peel deeper, never promote.
 */
const WRAP_KEYS = ["url", "u", "src", "file", "link", "target", "uri"];
// `embed` is deliberately absent. An ?embed=<page> value is a player PAGE, not a stream,
// and cinemaos publishes an extractor for that shape. Peeling it turns a working route
// into an HTML page. Measured on q4/hanerix.

/** A wrapper carrying the origin in its PATH: https://relay/https://origin/... */
function pathPrefixed(u) {
  const i = u.indexOf("/http");
  if (i < 0) return null;
  const inner = u.slice(i + 1);
  if (!/^https?:\/\/[^/\s]+/i.test(inner)) return null;
  try { new URL(inner); } catch { return null; }
  return inner;
}

/** A path segment that is base64 of an absolute URL: /hls/aHR0cDovL... */
function base64InPath(u) {
  let p; try { p = new URL(u); } catch { return null; }
  for (const seg of p.pathname.split("/")) {
    if (seg.length < 16 || !/^[A-Za-z0-9_\-+/=]+$/.test(seg)) continue;
    if (!/^aHR0c/.test(seg)) continue; // base64 of "http"
    try {
      const d = atob(seg.replace(/-/g, "+").replace(/_/g, "/"));
      if (/^https?:\/\//i.test(d)) { new URL(d); return d; }
    } catch {}
  }
  return null;
}

function wrapTarget(u) {
  let p; try { p = new URL(u); } catch { return null; }
  for (const k of WRAP_KEYS) {
    const v = p.searchParams.get(k);
    if (v && /^https?:\/\//i.test(v)) { try { new URL(v); return v; } catch {} }
  }
  return null;
}

/**
 * Peel as far as we can see, ignoring whether the target "looks like media".
 *
 * That guard in unwrap() is why 55% of the streams on the path that is supposed to owe
 * nobody anything still ran through Workers we do not own: an origin shaped
 * `https://host/<id>/pl/<gzip blob>` carries no extension and no /hls/ marker, so peeling
 * stopped one layer short. Seven such origins were called directly on 2026-08-24 and all
 * seven answered 200 with a real playlist and no headers at all.
 */
function unwrapDeep(raw, base) {
  if (!raw) return null;
  let url = cleanUrl(String(raw));
  let headers = {};
  const wrappers = [];
  if (url.startsWith("/")) url = base + url;
  if (!/^https?:/i.test(url)) return null;
  for (let hop = 0; hop < 6; hop++) {
    let u; try { u = new URL(url); } catch { break; }
    if (/\/p\//.test(u.pathname)) {
      const inner = cinemaosUnwrap(url);
      if (inner && inner.url !== url) { wrappers.push(url); headers = { ...inner.headers, ...headers }; url = cleanUrl(inner.url); continue; }
    }
    const b64 = base64InPath(url);
    if (b64 && b64 !== url) { wrappers.push(url); url = cleanUrl(b64); continue; }
    const pp = pathPrefixed(url);
    if (pp && pp !== url) { wrappers.push(url); url = cleanUrl(pp); continue; }
    const isWrapper = PROXY_PATH_RE.test(u.pathname) || PROXY_PATH_RE.test(u.hostname) ||
      u.hostname.endsWith(".workers.dev");
    if (!isWrapper) break;
    const target = wrapTarget(url);
    if (!target) break;
    wrappers.push(url);
    headers = { ...headersFromQuery(u.searchParams), ...headers };
    url = cleanUrl(target);
  }
  return { url, headers, wrappers };
}

function unwrap(raw, base) {
  if (!raw) return null;
  let url = cleanUrl(raw);
  let headers = {};
  const proxies = [];
  if (url.startsWith("/")) url = base + url;
  if (!/^https?:/i.test(url)) return null;

  for (let hop = 0; hop < 5; hop++) {
    let u;
    try { u = new URL(url); } catch { break; }
    // cinemaos hides the origin in the PATH, not the query: /p/<base64 headers>/<base64
    // url>. The generic peeler only ever looked at ?url=, so every source that arrived
    // through a resolver other than our own cinemaos client stopped one layer short and
    // the app was handed holly.cinemaos.in instead of the MovieBox CDN behind it.
    // Measured 2026-08-23 on Avatar: The Way of Water, same file, same minute:
    //   holly.cinemaos.in  693 KB/s   ->  sacdn2.hakunaymatata.com  1155 KB/s
    // Peeling it here means every resolver's output reaches the origin, not just ours.
    if (/\/p\//.test(u.pathname)) {
      const inner = cinemaosUnwrap(url);
      if (inner && inner.url !== url) {
        proxies.push(url);
        headers = { ...inner.headers, ...headers };
        url = cleanUrl(inner.url);
        continue;
      }
    }
    if (!PROXY_PATH_RE.test(u.pathname) && !PROXY_PATH_RE.test(u.hostname)) break;
    const q = u.searchParams;
    const target = q.get("url") || q.get("u") || q.get("src") || q.get("file") || q.get("link");
    const found = headersFromQuery(q);
    if (!target || !/^https?:\/\//i.test(target) || !looksLikeMedia(target)) {
      // Cannot see through it, so keep the proxy but hand over the headers it needs.
      headers = { ...proxyHostHeaders(u.hostname), ...found, ...headers };
      break;
    }
    proxies.push(url);
    headers = { ...found, ...headers };
    url = cleanUrl(target);
  }
  try { headers = { ...proxyHostHeaders(new URL(url).hostname), ...headers }; } catch {}
  return { url, headers, proxies };
}


/**
 * /mbtest — a one-page probe that runs in the VIEWER's browser, not ours.
 *
 * MovieBox's own web BFF authenticates any anonymous caller (X-Client-Token -> JWT) and
 * then decides whether to hand over streams based on where the caller is. Measured
 * 2026-08-23 from both a Cloudflare datacentre and an ordinary cloud host: both are seen
 * as `countryCode: US`, and both get `hasResource:false`, `streams:[]`,
 * `maxResolution:480`. That is a region gate on the resource layer, not an auth failure.
 *
 * We cannot answer the only question that matters from here, because "here" is always the
 * wrong country. But MovieBox reflects any Origin in access-control-allow-origin and sets
 * access-control-expose-headers: *, so a browser on a phone in an allowed region can make
 * exactly the same calls and read exactly the same answer. This page is that test, and it
 * costs the gateway nothing: every request it makes goes phone -> MovieBox directly.
 *
 * If it comes back with streams, the Android app can call MovieBox itself, with no
 * cinemaos, no relay and no proxy in the path at all - and native code has no CORS to
 * satisfy either.
 */
const MBTEST_HTML = `<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1">
<title>MovieBox origin probe</title>
<style>
body{background:#000;color:#fff;font:15px/1.55 -apple-system,Roboto,sans-serif;margin:0;padding:16px}
h1{font-size:19px;margin:0 0 4px}.sub{color:#b3b3b3;font-size:13px;margin-bottom:16px}
.card{background:#141414;border:1px solid #262626;border-radius:12px;padding:12px 14px;margin:10px 0}
.k{color:#b3b3b3;font-size:12px;text-transform:uppercase;letter-spacing:.5px}
.v{font-size:17px;font-weight:600;word-break:break-all}
.ok{color:#46D369}.bad{color:#E50914}.warn{color:#f5a623}
pre{white-space:pre-wrap;word-break:break-all;font-size:11px;color:#8a8a8a;margin:6px 0 0}
button{background:#E50914;color:#fff;border:0;border-radius:8px;padding:12px 18px;font-size:15px;font-weight:600;width:100%;margin-top:8px}
</style></head><body>
<h1>MovieBox origin probe</h1>
<div class="sub">This runs on YOUR phone, from YOUR network. Nothing is proxied.</div>
<button onclick="run()">Run the test</button>
<div id="out"></div>
<script>
const H5="https://h5-api.aoneroom.com/wefeed-h5api-bff";
const SIDS=[["7148079028095045304","Fight Club"],["2109495361273219144","Avatar: The Way of Water"],
            ["6268300615831947768","Iron Man"],["5536780830346985944","Goodfellas"]];
async function md5(s){
  // tiny md5 (public domain style implementation, kept short)
  function L(a,b){return(a<<b)|(a>>>(32-b))}
  function A(a,b){var l=(a&0xFFFF)+(b&0xFFFF),m=(a>>16)+(b>>16)+(l>>16);return(m<<16)|(l&0xFFFF)}
  function C(q,a,b,x,s,t){return A(L(A(A(a,q),A(x,t)),s),b)}
  function FF(a,b,c,d,x,s,t){return C((b&c)|(~b&d),a,b,x,s,t)}
  function GG(a,b,c,d,x,s,t){return C((b&d)|(c&~d),a,b,x,s,t)}
  function HH(a,b,c,d,x,s,t){return C(b^c^d,a,b,x,s,t)}
  function II(a,b,c,d,x,s,t){return C(c^(b|~d),a,b,x,s,t)}
  function W(s){var n=s.length,b=[],i;for(i=0;i<n*8;i+=8)b[i>>5]|=(s.charCodeAt(i/8)&255)<<(i%32);return b}
  function X(b){var h="0123456789abcdef",o="",i;for(i=0;i<b.length*4;i++)o+=h.charAt((b[i>>2]>>((i%4)*8+4))&15)+h.charAt((b[i>>2]>>((i%4)*8))&15);return o}
  var x=W(s),len=s.length*8;x[len>>5]|=0x80<<(len%32);x[(((len+64)>>>9)<<4)+14]=len;
  var a=1732584193,b=-271733879,c=-1732584194,d=271733878,i;
  for(i=0;i<x.length;i+=16){var oa=a,ob=b,oc=c,od=d;
   a=FF(a,b,c,d,x[i],7,-680876936);d=FF(d,a,b,c,x[i+1],12,-389564586);c=FF(c,d,a,b,x[i+2],17,606105819);b=FF(b,c,d,a,x[i+3],22,-1044525330);
   a=FF(a,b,c,d,x[i+4],7,-176418897);d=FF(d,a,b,c,x[i+5],12,1200080426);c=FF(c,d,a,b,x[i+6],17,-1473231341);b=FF(b,c,d,a,x[i+7],22,-45705983);
   a=FF(a,b,c,d,x[i+8],7,1770035416);d=FF(d,a,b,c,x[i+9],12,-1958414417);c=FF(c,d,a,b,x[i+10],17,-42063);b=FF(b,c,d,a,x[i+11],22,-1990404162);
   a=FF(a,b,c,d,x[i+12],7,1804603682);d=FF(d,a,b,c,x[i+13],12,-40341101);c=FF(c,d,a,b,x[i+14],17,-1502002290);b=FF(b,c,d,a,x[i+15],22,1236535329);
   a=GG(a,b,c,d,x[i+1],5,-165796510);d=GG(d,a,b,c,x[i+6],9,-1069501632);c=GG(c,d,a,b,x[i+11],14,643717713);b=GG(b,c,d,a,x[i],20,-373897302);
   a=GG(a,b,c,d,x[i+5],5,-701558691);d=GG(d,a,b,c,x[i+10],9,38016083);c=GG(c,d,a,b,x[i+15],14,-660478335);b=GG(b,c,d,a,x[i+4],20,-405537848);
   a=GG(a,b,c,d,x[i+9],5,568446438);d=GG(d,a,b,c,x[i+14],9,-1019803690);c=GG(c,d,a,b,x[i+3],14,-187363961);b=GG(b,c,d,a,x[i+8],20,1163531501);
   a=GG(a,b,c,d,x[i+13],5,-1444681467);d=GG(d,a,b,c,x[i+2],9,-51403784);c=GG(c,d,a,b,x[i+7],14,1735328473);b=GG(b,c,d,a,x[i+12],20,-1926607734);
   a=HH(a,b,c,d,x[i+5],4,-378558);d=HH(d,a,b,c,x[i+8],11,-2022574463);c=HH(c,d,a,b,x[i+11],16,1839030562);b=HH(b,c,d,a,x[i+14],23,-35309556);
   a=HH(a,b,c,d,x[i+1],4,-1530992060);d=HH(d,a,b,c,x[i+4],11,1272893353);c=HH(c,d,a,b,x[i+7],16,-155497632);b=HH(b,c,d,a,x[i+10],23,-1094730640);
   a=HH(a,b,c,d,x[i+13],4,681279174);d=HH(d,a,b,c,x[i],11,-358537222);c=HH(c,d,a,b,x[i+3],16,-722521979);b=HH(b,c,d,a,x[i+6],23,76029189);
   a=HH(a,b,c,d,x[i+9],4,-640364487);d=HH(d,a,b,c,x[i+12],11,-421815835);c=HH(c,d,a,b,x[i+15],16,530742520);b=HH(b,c,d,a,x[i+2],23,-995338651);
   a=II(a,b,c,d,x[i],6,-198630844);d=II(d,a,b,c,x[i+7],10,1126891415);c=II(c,d,a,b,x[i+14],15,-1416354905);b=II(b,c,d,a,x[i+5],21,-57434055);
   a=II(a,b,c,d,x[i+12],6,1700485571);d=II(d,a,b,c,x[i+3],10,-1894986606);c=II(c,d,a,b,x[i+10],15,-1051523);b=II(b,c,d,a,x[i+1],21,-2054922799);
   a=II(a,b,c,d,x[i+8],6,1873313359);d=II(d,a,b,c,x[i+15],10,-30611744);c=II(c,d,a,b,x[i+6],15,-1560198380);b=II(b,c,d,a,x[i+13],21,1309151649);
   a=II(a,b,c,d,x[i+4],6,-145523070);d=II(d,a,b,c,x[i+11],10,-1120210379);c=II(c,d,a,b,x[i+2],15,718787259);b=II(b,c,d,a,x[i+9],21,-343485551);
   a=A(a,oa);b=A(b,ob);c=A(c,oc);d=A(d,od);}
  return X([a,b,c,d]);
}
function card(k,v,cls,extra){
  const d=document.createElement("div");d.className="card";
  d.innerHTML='<div class="k">'+k+'</div><div class="v '+(cls||'')+'">'+v+'</div>'+(extra?'<pre>'+extra+'</pre>':'');
  document.getElementById("out").appendChild(d);
}
async function run(){
  document.getElementById("out").innerHTML="";
  const ts=String(Math.floor(Date.now()/1000));
  const tok=ts+","+await md5(ts.split("").reverse().join(""));
  let jwt=null,country="?";
  try{
    const r=await fetch(H5+"/country-code",{headers:{"X-Client-Token":tok}});
    const xu=r.headers.get("x-user");
    const j=await r.json(); country=(j.data||{}).countryCode||"?";
    if(xu) jwt=JSON.parse(xu).token;
    card("MovieBox thinks you are in", country, country==="US"?"warn":"ok");
    card("Anonymous JWT", jwt?"minted ("+jwt.length+" chars)":"FAILED", jwt?"ok":"bad");
  }catch(e){ card("country-code","FAILED: "+e,"bad"); return; }
  if(!jwt) return;
  let any=false;
  for(const [sid,name] of SIDS){
    try{
      const r=await fetch(H5+"/subject/play?subjectId="+sid,{headers:{"Authorization":"Bearer "+jwt,"X-Client-Token":tok}});
      const j=await r.json(); const d=j.data||{};
      const n=(d.streams||[]).length+(d.dash||[]).length+(d.hls||[]).length;
      if(n>0) any=true;
      card(name, n>0?(n+" streams, up to "+((d.playConfig||{}).maxResolution||"?")+"p"):"no streams (hasResource="+d.hasResource+", cap "+((d.playConfig||{}).maxResolution||"?")+"p)",
           n>0?"ok":"bad", n>0?JSON.stringify((d.streams||d.dash||[]).slice(0,2)).slice(0,300):"");
    }catch(e){ card(name,"error: "+e,"bad"); }
  }
  card("web BFF verdict", any?"serves this network":"no streams (expected: the web tier has no stream endpoint at all)", any?"ok":"warn");

  // The web BFF is a dead end for everybody: netfilm.world, MovieBox's own player, ships
  // a 490 KB bundle whose only API paths are country-code, user/*, vip/* and pay/*. There
  // is no stream endpoint on the web tier to find.
  //
  // The streams are on the MOBILE BFF, and from a datacentre that answers
  //   403 {"reason":"FORBIDDEN","message":"Service not available in current region"}
  // which is a REGION gate, reached before any signature is examined. The older note in
  // this repo recorded 407 "Signature invalid" from the same path, so the two gates are
  // separate and we have only ever seen the outer one. What the inner one says to a phone
  // inside a region MovieBox actually serves has never been measured. It is measured here.
  //   403 region        -> Bangladesh is refused as well
  //   407 signature     -> the region gate is PASSED and only Argus remains
  //   200 with streams  -> the origin is ours outright
  // apii.inmoviebox.com answered a Bangladeshi phone 441 "miss token" where it answers a
  // Cloudflare colo 403 "Service not available in current region". Two different gates,
  // and Bangladesh is INSIDE the outer one. The inner gate is now the whole job.
  //
  // apii sits behind CloudFront whose CORS preflight refuses the authorization header,
  // which is why every bearer probe came back "Failed to fetch": the browser never sent
  // them. Everything below avoids a preflight - x-client-token only, which apii does
  // allow, plus the JWT carried in the query string, which needs no header at all.
  card("— MOBILE API: the gate Bangladesh already passed —","","");
  const SID2="7148079028095045304";
  const PP="/wefeed-mobile-bff/subject-api/play-info";
  const qs="?subjectId="+SID2+"&se=0&ep=0";
  const tries=[
    ["apii + x-client-token","https://apii.inmoviebox.com"+PP+qs,{"X-Client-Token":tok}],
    ["apii + token= in url","https://apii.inmoviebox.com"+PP+qs+"&token="+encodeURIComponent(jwt),{"X-Client-Token":tok}],
    ["apii + access_token=","https://apii.inmoviebox.com"+PP+qs+"&access_token="+encodeURIComponent(jwt),{"X-Client-Token":tok}],
    ["apii, no headers at all","https://apii.inmoviebox.com"+PP+qs,{}],
    ["api + x-client-token","https://api.inmoviebox.com"+PP+qs,{"X-Client-Token":tok}],
    ["api + token= in url","https://api.inmoviebox.com"+PP+qs+"&token="+encodeURIComponent(jwt),{"X-Client-Token":tok}],
  ];
  let best=-1, note="";
  for(const tr of tries){
    const label=tr[0], url=tr[1], hdr=tr[2];
    try{
      const r=await fetch(url,{headers:hdr});
      const txt=await r.text();
      let msg=txt.slice(0,140);
      try{ const jj=JSON.parse(txt); msg=(jj.message||jj.msg||JSON.stringify(jj).slice(0,130)); }catch(e){}
      const streams=/hakunay|\.mpd|\.m3u8/.test(txt);
      const sig=/signature/i.test(txt);
      const region=/region/i.test(txt);
      const score = streams?3 : sig?2 : region?0 : 1;
      if(score>best){ best=score; note=label+" -> "+r.status+" "+msg.slice(0,70); }
      card(label, r.status+" — "+msg, streams?"ok":(sig?"warn":(region?"bad":"warn")));
    }catch(e){ card(label,"browser refused it (CORS preflight)","bad"); }
  }
  const verdict = best===3 ? "STREAMS RETURNED — MovieBox origin is ours outright"
                : best===2 ? "SIGNATURE GATE REACHED — region passed, only Argus remains"
                : best===1 ? "REGION PASSED, token gate reached — Argus signing is the last step"
                : "region-blocked from this network";
  card("MOBILE API VERDICT", verdict, best>=1?"ok":"bad");
  if(note) card("best answer seen", note, "");
}
</script></body></html>`;

/** Viewers see a plain server number and the quality, never our upstream's name. */
/** Deterministic pick so the same source always lands on the same relay, which keeps
 *  the edge cache useful instead of scattering one file across four hosts. */
function hashStr(x) {
  let h = 0;
  for (let i = 0; i < String(x).length; i++) h = (h * 31 + String(x).charCodeAt(i)) | 0;
  return h;
}

/**
 * Mint a URL our own relay will accept. Same recipe the relay verifies, so an unsigned
 * URL can never turn it into an open proxy against our own account limits.
 *
 * This is added to `mirrors`, never to the route list. Two reasons. It cannot regress
 * anything, because measure() and the route order are untouched. And it is honest about
 * what the relay is worth: measured 2026-08-24 over six live sources, our relay reached a
 * real segment 5 of 6 and the bare origin reached the same 5 of 6, and the count of
 * sources where ours worked and the bare origin did not was zero. It could not be
 * otherwise; our relay is a Cloudflare Worker calling the same origin from the same kind
 * of place. So this is not coverage, it is ownership: a proxy we control for the cases
 * that will need one, and one that can never answer 429 because someone else spent their
 * quota. The app walks mirrors on failover, so it costs a request only when it is needed.
 */
async function ownRelayUrl(env, target, headers) {
  const bases = String(env.RELAY_URLS || "").split(",").map((x) => x.trim()).filter(Boolean);
  if (!bases.length || !env.RELAY_KEY) return null;
  const base = bases[Math.abs(hashStr(target)) % bases.length].replace(/\/$/, "");
  const hj = headers && Object.keys(headers).length ? JSON.stringify(headers) : "";
  try {
    const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(env.RELAY_KEY),
      { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
    const sig = await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(target + "|" + hj));
    const b64 = btoa(String.fromCharCode(...new Uint8Array(sig)))
      .replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
    return base + "/?url=" + encodeURIComponent(target) +
      (hj ? "&headers=" + encodeURIComponent(hj) : "") + "&s=" + b64;
  } catch { return null; }
}

/**
 * ---------- The egress box (added 2026-09-09) ----------
 *
 * EGRESS-2026-08-24.md measured the one wall this project has: vidnest, vidfast,
 * hanerix/premilkyway answer 403 and h5-api.aoneroom.com answers 429 to a Cloudflare
 * Worker, and 200 to an ordinary host, same URL, same headers, minutes apart. The
 * resolvers were written and then left switched off because they had nowhere to run.
 *
 * `egress/server.mjs` is that place: a signed fetcher on a non-Cloudflare box, speaking
 * exactly the relay's `?url=&headers=&s=` schema so the signing code below is the same
 * recipe as ownRelayUrl().
 *
 * Nothing here changes anything until BOTH `EGRESS_URLS` and `EGRESS_KEY` exist. With
 * them unset, hasEgress() is false, egressUrl() returns null, and every caller falls
 * back to the exact fetch it does today.
 */
function egressBases(env) {
  return String(env.EGRESS_URLS || "").split(",").map((x) => x.trim()).filter(Boolean);
}

function hasEgress(env) {
  return !!(env && env.EGRESS_KEY && egressBases(env).length);
}

/** Signed URL for the box, or null when there is no box — never throws. */
async function egressUrl(env, target, headers) {
  const bases = egressBases(env);
  if (!bases.length || !env.EGRESS_KEY) return null;
  // Same target -> same box, so an upstream sees one caller rather than a crowd.
  const base = bases[Math.abs(hashStr(target)) % bases.length].replace(/\/$/, "");
  const hj = headers && Object.keys(headers).length ? JSON.stringify(headers) : "";
  try {
    const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(env.EGRESS_KEY),
      { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
    const sig = await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(target + "|" + hj));
    const b64 = btoa(String.fromCharCode(...new Uint8Array(sig)))
      .replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");
    return base + "/?url=" + encodeURIComponent(target) +
      (hj ? "&headers=" + encodeURIComponent(hj) : "") + "&s=" + b64;
  } catch { return null; }
}

function publicName(i) { return "Server " + (i + 1); }

function normalise(src, base) {
  const u = unwrap(src.url, base);
  if (!u) return null;
  const mirrors = [];
  for (const m of src.mirrors || []) {
    const mm = unwrap(m, base);
    if (mm && mm.url !== u.url && !mirrors.includes(mm.url)) mirrors.push(mm.url);
  }
  for (const p of u.proxies || []) if (!mirrors.includes(p)) mirrors.push(p);
  const headers = { ...(src.headers && typeof src.headers === "object" ? src.headers : {}), ...u.headers };
  return {
    id: src.id,
    provider: "",
    internal: src.scraperId || src.scraperName || "",
    label: src.label || "",
    quality: src.quality || "Auto",
    type: (src.type || "hls").toLowerCase(),
    url: cleanUrl(u.url),
    raw: cleanUrl(src.url && String(src.url).startsWith("/") ? base + src.url : String(src.url || "")),
    headers,
    mirrors: mirrors.slice(0, 4),
    latencyMs: src.latencyMs ?? null,
    // Passed through only when a resolver set them (FebBox 4K/REMUX). Everything else omits
    // them and the app treats their absence exactly as before, so no other source changes.
    ...(src.uhd ? { uhd: true } : {}),
    ...(src.remux ? { remux: true } : {}),
    ...(src.bytes ? { bytes: src.bytes } : {}),
  };
}

/**
 * Every route we know of to the same file, richest first.
 *
 * A source is not one URL, it is a set of ways to reach one file, and which of them works
 * depends on who is asking. Measured live: the unwrapped CDN URL works for cinemaos s7
 * while the relay in front of it times out, and the reverse is true for q4, where the
 * relay returns a real playlist and the direct host 404s. So both are tried and whichever
 * actually returns media becomes the URL the app is given. Nothing is thrown away.
 */
function routesFor(s, health) {
  const out = [];
  const seen = new Set();
  const add = (rawUrl, headers, via) => {
    const url = cleanUrl(rawUrl);
    if (!url || !/^https?:/i.test(url)) return;
    const key = url + "|" + JSON.stringify(headers || {});
    if (seen.has(key)) return;
    seen.add(key);
    out.push({ url, headers: headers || {}, via });
  };
  add(s.url, s.headers, "direct");
  for (const m of s.mirrors || []) {
    let h = s.headers;
    try { h = { ...proxyHostHeaders(new URL(m).hostname), ...s.headers }; } catch {}
    add(m, h, "mirror");
  }
  if (s.raw && s.raw !== s.url) {
    let h = {};
    try { h = proxyHostHeaders(new URL(s.raw).hostname); } catch {}
    add(s.raw, h, "proxy");
  }
  // Every hop inside the chain is a route in its own right, not only the ones unwrap could
  // see all the way through. Measured live: cinemaos-relay.<random>.workers.dev answers
  // "error code: 1027", which is the workers.dev daily quota, while the very next hop
  // inside its own query string, nova.cinemaos.in/api/hlsproxy?embed=..., returns a real
  // playlist in 1.4 s. Stopping at the outer relay is why those servers looked dead.
  for (const seed of [s.raw, s.url]) {
    let u = seed;
    for (let hop = 0; hop < 4 && u; hop++) {
      let parsed;
      try { parsed = new URL(u); } catch { break; }
      const q = parsed.searchParams;
      let next = null;
      for (const k of ["url", "u", "src", "file", "link", "embed"]) {
        const v = q.get(k);
        if (v && /^https?:\/\//i.test(v)) { next = v; break; }
      }
      if (!next) break;
      let h = {};
      try { h = { ...proxyHostHeaders(new URL(next).hostname), ...headersFromQuery(q) }; } catch {}
      add(next, h, "hop" + (hop + 1));
      u = next;
    }
  }

  // An /e/<id> page is a player page, not a stream. cinemaos publishes an extractor for
  // exactly this shape; wrapping the page in it turns a dead entry into a real playlist.
  for (const r of [...out]) {
    if (EMBED_PAGE_RE.test(r.url)) {
      add("https://nova.cinemaos.in/api/hlsproxy?embed=" + encodeURIComponent(r.url),
          proxyHostHeaders("nova.cinemaos.in"), "extract");
    }
  }
  // The deepest origin behind this source, ADDED as extra routes, never promoted above
  // `direct`. measure() takes the first two routes, so in practice this is the second
  // chance a source gets when its wrapper is rate limited: measured 2026-08-24, two
  // sources whose wrapper answered 429 had an origin behind it serving a 200 playlist.
  //
  // Headers: everything the source already carries, plus everything peeling revealed.
  // Never less, and never invented. A guessed Referer is what 404s vidapi-sabrina, and
  // dropping the CloudFront cookie is what 403s every mb2 source.
  const deepOrigin = unwrapDeep(s.raw || s.url, "");
  if (deepOrigin && deepOrigin.url && deepOrigin.url !== s.url && !EMBED_PAGE_RE.test(deepOrigin.url)) {
    const originHeaders = { ...(s.headers || {}), ...(deepOrigin.headers || {}) };
    // Bare is only worth a slot when there was nothing to carry. Against a signed origin
    // it is a guaranteed 403 and it would spend the source's second and last attempt.
    if (Object.keys(originHeaders).length) add(deepOrigin.url, originHeaders, "origin");
    else add(deepOrigin.url, {}, "origin-bare");
  }

  // A route on a host that has worked before is tried before one on a host that has not,
  // so the extra route a source carries costs a request only when it has to.
  if (health) {
    out.sort((a, b) =>
      (suspectLink(a.url) ? 1 : 0) - (suspectLink(b.url) ? 1 : 0) ||
      hostScore(health, hostOf(b.url)) - hostScore(health, hostOf(a.url)));
  }
  // `direct` is what this source has always been, so it keeps slot 1 no matter what the
  // health table thinks; the origin takes slot 2, which is the slot measure() would
  // otherwise spend on another wrapper of the same file. Everything else keeps the order
  // the health sort gave it. Nothing is dropped: the list only got longer, 6 to 8.
  const rank = (r) => (r.via === "direct" ? 0 : r.via === "origin" || r.via === "origin-bare" ? 1 : 2);
  out.sort((a, b) => rank(a) - rank(b));
  return out.slice(0, 8);
}

const QUALITY_RANK = (q) => {
  const s = String(q).toUpperCase();
  if (s.includes("2160") || s.includes("4K") || s === "ORG") return 2160;
  if (s.includes("1440")) return 1440;
  if (s.includes("1080") || s.includes("FHD")) return 1080;
  if (s.includes("720") || s === "AUTO") return 720;
  if (s.includes("480")) return 480;
  if (s.includes("360")) return 360;
  return 500;
};

/**
 * A plain JSON resolver. It MUST feed onSource, exactly as readNdjson does.
 *
 * This one line lost an entire source family. `candidateStream` reads only what
 * `onSource` pushed into `g.arrived`; the array a resolver returns is used for nothing
 * but the `usedBy` bookkeeping. readNdjson called onSource, readJson took the callback
 * and named it `_onSource` to say "unused" - so every redflix source ever produced,
 * for every title, was fetched, parsed, counted as a working resolver in the payload,
 * and then silently dropped before it could be measured.
 *
 * Found 2026-08-23 from a title the owner reported as unplayable, The Death of Robin
 * Hood (tmdb 1284465). pvrplay had it: /api/moviebox and /api/cinemaos-extract both
 * answered {"found":false} and /api/redflix-extract answered found:true with a 720p HLS
 * source that unwraps cleanly to vibuxer.com. Our gateway reported
 * resolvers:{redflix:...} and count:0 in the same breath, which is the signature of
 * this bug: the resolver ran, produced, and its output went nowhere.
 */
async function readJson(url, signal, headers, onSource, q) {
  const r = await qfetch(q, url, { signal, headers: { "user-agent": UA, ...(headers || {}) } });
  if (!r.ok) return [];
  const b = await r.json();
  const list = b && b.found && Array.isArray(b.sources) ? b.sources : [];
  for (const src of list) if (src && onSource) onSource(src);
  return list;
}

/** NDJSON arrives a line at a time; take whatever has landed when the deadline hits.
 *  `onSource` is called the moment each line lands, so measuring can start on the first
 *  candidate instead of waiting seven to twelve seconds for the scraper to finish. */
async function readNdjson(url, signal, headers, onSource, q) {
  const out = [];
  const r = await qfetch(q, url, { signal, headers: { "user-agent": UA, ...(headers || {}) } });
  if (!r.ok || !r.body) return out;
  const reader = r.body.getReader();
  const dec = new TextDecoder();
  let buf = "";
  try {
    while (true) {
      const { done, value } = await reader.read();
      if (done) break;
      buf += dec.decode(value, { stream: true });
      let i;
      while ((i = buf.indexOf("\n")) >= 0) {
        const line = buf.slice(0, i).trim();
        buf = buf.slice(i + 1);
        if (!line) continue;
        try {
          const o = JSON.parse(line);
          if (o.source) { out.push(o.source); if (onSource) onSource(o.source); }
        } catch {}
      }
    }
  } catch { /* deadline or upstream close: keep what we already have */ }
  return out;
}

const UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36";

/**
 * The subrequest quota, one per invocation.
 *
 * Why this exists, measured on 2026-08-22 with a live `wrangler tail` on the deployed
 * worker: of eight cold television episodes, four came back `exceededCpu` -> HTTP 503
 * ("error code: 1102") and seven of the eight threw
 * "Too many subrequests by single Worker invocation" inside the resolve. Every one of
 * those throws was swallowed by a `catch` and the source list was silently truncated,
 * which is why a title could report two servers here and fifteen on the site it came
 * from. A cached episode costs one subrequest and 1.4 ms of CPU and always played; a
 * cold one fired 3 hosts x 5 endpoints + 9 scrapers + a measurement pass + the whole
 * thing again inside ctx.waitUntil, and regularly did not.
 *
 * The platform cap is per invocation, so it is not something to be lucky about: every
 * outbound call goes through qfetch() and the resolve degrades to "not measured yet",
 * which the app already treats as a live candidate, instead of dying at the platform's
 * hand and taking the answer with it.
 */
const SUBREQUEST_CAP = 44;
function makeQuota(max) { return { used: 0, max, denied: 0 }; }
function quotaLeft(q) { return q ? Math.max(0, q.max - q.used) : 99; }
function quotaTake(q, n = 1) {
  if (!q) return true;
  if (q.used + n > q.max) { q.denied += 1; return false; }
  q.used += n;
  return true;
}
async function qfetch(q, url, init) {
  if (!quotaTake(q)) {
    const e = new Error("subrequest budget spent");
    e.name = "QuotaError";
    throw e;
  }
  return fetch(url, init);
}

function playCacheKey(type, id, season, episode, family, full, noPvrplay, febboxForce, hardAudio) {
  // noPvrplay is part of the key. Without it a PvrPlay-free measurement is answered out of
  // the cache the ordinary path just filled, and the independence test proves nothing.
  // febboxForce is part of the key for the same reason, in the other direction: a `?febbox=1`
  // measurement must not be served from, or fill, the ordinary cache entry.
  //
  // hardAudio is part of the key ONLY when it is false, i.e. this phone cannot decode the
  // FebBox 4K audio and therefore gets a different source ORDER. Appending nothing in the
  // default (true) case keeps every existing cache entry and every existing caller
  // byte-identical — an ordinary phone and an older app share the exact key they always
  // did — while a can't-decode phone gets its own entry instead of poisoning theirs.
  const ha = hardAudio === false ? "/nha" : "";
  return new Request(
    `https://api.sourovstore.dev/__cache/play5/${type}/${id}/${season || 0}/${episode || 0}/${family ? 1 : 0}/${full ? 1 : 0}/${noPvrplay ? "nopvr" : "all"}${febboxForce ? "/fb" : ""}${ha}`,
    { method: "GET" }
  );
}

// ---------- what the bytes really are ----------

function sniffType(text, bytes) {
  if (text) {
    const head = text.slice(0, 800);
    if (head.includes("#EXTM3U")) return "hls";
    if (head.includes("<MPD")) return "dash";
    if (head.includes("<SmoothStreamingMedia")) return "ss";
    if (/^\s*<(!doctype|html)/i.test(head)) return "html";
    if (/^\s*\{/.test(head) && /"error"/i.test(head)) return "json-error";
  }
  if (bytes && bytes.length >= 12) {
    const tag = String.fromCharCode(...bytes.slice(4, 8));
    if (tag === "ftyp") return "mp4";
    if (bytes[0] === 0x1a && bytes[1] === 0x45 && bytes[2] === 0xdf && bytes[3] === 0xa3) return "mkv";
  }
  return null;
}

/** A 200 is not proof: anti-bot layers answer with a one pixel PNG or an HTML page and
 *  still return 200. Real video starts with an MPEG-TS sync byte or an ISO-BMFF box. */
function looksLikeMediaBytes(b) {
  if (!b || b.length < 8) return false;
  if (b[0] === 0x47) return true;                                   // MPEG-TS
  const tag = String.fromCharCode(b[4], b[5], b[6], b[7]);
  if (["ftyp", "styp", "moof", "sidx", "moov", "free", "skip", "mdat", "emsg"].includes(tag)) return true;
  if (b[0] === 0x1a && b[1] === 0x45 && b[2] === 0xdf && b[3] === 0xa3) return true; // Matroska
  if (b[0] === 0xff && (b[1] & 0xf0) === 0xf0) return true;         // ADTS audio
  if (b[0] === 0x49 && b[1] === 0x44 && b[2] === 0x33) return true; // ID3
  return false;
}

function codecName(c) {
  const s = String(c || "").toLowerCase();
  if (s.includes("hvc1") || s.includes("hev1") || s.includes("h265") || s.includes("hevc")) return "hevc";
  if (s.includes("avc1") || s.includes("avc3") || s.includes("h264")) return "h264";
  if (s.includes("av01")) return "av1";
  if (s.includes("vp9") || s.includes("vp09")) return "vp9";
  return null;
}

/**
 * HLS master playlists list every variant with its own bandwidth, resolution and codec.
 * Pick the one the device can actually decode and is allowed to play, rather than reading
 * whichever CODECS string happened to appear first, which is what used to label a mixed
 * manifest HEVC when the stream the player would choose was H.264.
 */
function pickHlsVariant(text, baseUrl, cap) {
  const lines = text.split("\n").map((l) => l.trim());
  const variants = [];
  for (let i = 0; i < lines.length; i++) {
    if (!lines[i].startsWith("#EXT-X-STREAM-INF")) continue;
    const attrs = lines[i];
    let uri = "";
    for (let j = i + 1; j < lines.length; j++) {
      if (!lines[j] || lines[j].startsWith("#")) continue;
      uri = lines[j]; break;
    }
    if (!uri) continue;
    const res = attrs.match(/RESOLUTION=(\d+)x(\d+)/i);
    const bw = attrs.match(/(?:AVERAGE-)?BANDWIDTH=(\d+)/i);
    const cd = attrs.match(/CODECS="([^"]+)"/i);
    variants.push({
      uri,
      height: res ? Number(res[2]) : 0,
      bandwidth: bw ? Number(bw[1]) : 0,
      codec: codecName(cd ? cd[1] : ""),
    });
  }
  if (!variants.length) {
    const plain = lines.find((l) => l && !l.startsWith("#"));
    return plain ? { uri: plain, height: 0, bandwidth: 0, codec: codecName(text) } : null;
  }
  const allowed = variants.filter((v) => canDecode(v.codec, cap) && (!cap.maxHeight || !v.height || v.height <= cap.maxHeight));
  const pool = allowed.length ? allowed : variants;
  pool.sort((a, b) => (b.height - a.height) || (b.bandwidth - a.bandwidth));
  return pool[0];
}

/** The Representation a player would really choose out of an MPD. */
function pickDashRepresentation(text, cap) {
  const reps = [];
  const re = /<Representation\b([^>]*)>([\s\S]*?)<\/Representation>|<Representation\b([^>]*)\/>/gi;
  let m;
  while ((m = re.exec(text))) {
    const attrs = m[1] || m[3] || "";
    const inner = m[2] || "";
    const id = (attrs.match(/\bid="([^"]+)"/i) || [])[1] || "0";
    const height = Number((attrs.match(/\bheight="(\d+)"/i) || [])[1] || 0);
    const bandwidth = Number((attrs.match(/\bbandwidth="(\d+)"/i) || [])[1] || 0);
    const codec = codecName((attrs.match(/\bcodecs="([^"]+)"/i) || [])[1] || "");
    const mime = (attrs.match(/\bmimeType="([^"]+)"/i) || [])[1] || "";
    if (mime && !/video/i.test(mime) && height === 0) continue;
    reps.push({ id, height, bandwidth, codec, inner, attrs });
  }
  if (!reps.length) return null;
  const video = reps.filter((r) => r.height > 0);
  const pool0 = video.length ? video : reps;
  const allowed = pool0.filter((r) => canDecode(r.codec, cap) && (!cap.maxHeight || !r.height || r.height <= cap.maxHeight));
  const pool = allowed.length ? allowed : pool0;
  pool.sort((a, b) => (b.height - a.height) || (b.bandwidth - a.bandwidth));
  return pool[0];
}

function canDecode(codec, cap) {
  if (!codec) return true;
  if (codec === "hevc") return cap.hevc !== false;
  if (codec === "av1") return cap.av1 === true;
  if (codec === "vp9") return cap.vp9 !== false;
  return true;
}

function absUrl(u, base) { try { return new URL(u, base).toString(); } catch { return null; } }

/** Read a body up to a cap without waiting for the whole file, and time it honestly. */
async function readSome(res, max) {
  const reader = res.body?.getReader();
  if (!reader) return { bytes: new Uint8Array(0), firstMs: 0 };
  const chunks = [];
  let total = 0;
  const t0 = Date.now();
  let firstMs = null;
  try {
    while (total < max) {
      const { done, value } = await reader.read();
      if (done) break;
      if (firstMs === null) firstMs = Date.now() - t0;
      chunks.push(value);
      total += value.length;
    }
  } catch {}
  try { await reader.cancel(); } catch {}
  const out = new Uint8Array(total);
  let o = 0;
  for (const c of chunks) { out.set(c, o); o += c.length; }
  return { bytes: out, firstMs: firstMs ?? 0 };
}

const SEGMENT_SAMPLE = 65536; // 64 KB proves the bytes are video and times the host; 256 KB only cost CPU

/**
 * Follow one route all the way down to real video and report what actually happened.
 *
 * manifest -> the variant a player would choose -> a real media segment (not the ~700
 * byte initialisation segment the old check timed) -> verify the bytes are video ->
 * measure time to first byte and throughput over up to 256 KB.
 */
// ---------- bee fan-out ----------
//
// Cloudflare's free plan gives each invocation 10 ms of CPU and 50 subrequests, and that
// ceiling, not the sources, is what stopped playback on 2026-08-23. Workers analytics for
// that day, script moviehouse-api: 177 invocations killed in the 18:00 hour and 38 in the
// 19:00 hour, every one of them with cpuTimeP50 pinned at exactly 10000 us, while the same
// titles resolved from another colo returned five and six proven servers. The app reads a
// killed invocation as "Could not reach MovieHouse" or "no server would play this".
//
// The limit is per invocation, not per account and not per day, so the work is SPLIT
// rather than cut. `mh-bee-*` run this exact file with IS_BEE=1 and take the two expensive
// jobs - probing a route down to real video bytes, and the cinemaos scrape with its
// AES-256-GCM decrypt - each inside its own fresh 10 ms and its own fresh 50 subrequests.
// Not one source, resolver or ranking rule is removed; only the accounting is spread out.
// A bee that fails or times out falls straight back to doing the job here, so the fleet
// can go away entirely and the gateway still answers.
function beeList(env) {
  if (!env || env.IS_BEE === "1" || env.USE_BEES !== "1") return [];
  return String(env.BEE_URLS || "").split(",").map((x) => x.trim()).filter(Boolean);
}

/**
 * The fleet in the order this job should try it.
 *
 * Deterministic per job, so the same route lands on the same bee and its warm connections,
 * but rotated by the seed so the fleet is used evenly. Order BEE_URLS so that consecutive
 * entries sit on DIFFERENT Cloudflare accounts: the next bee in the list is then also the
 * next daily-request pool, and an account that has spent its 100,000 requests (Cloudflare
 * answers `error code: 1027` at the edge, which arrives here as a plain non-ok response)
 * is stepped over without anybody touching a setting.
 */
function beeOrder(bees, seed) {
  let h = 2166136261;
  const t = String(seed || "");
  for (let i = 0; i < t.length; i++) { h ^= t.charCodeAt(i); h = Math.imul(h, 16777619) >>> 0; }
  const start = h % bees.length;
  return bees.slice(start).concat(bees.slice(0, start));
}

/** One subrequest here buys a whole invocation's budget over there. */
async function beeCall(env, bees, job, body, timeoutMs, q, seed) {
  const order = beeOrder(bees, seed);
  const tries = Math.min(order.length, 2);
  let last = null;
  for (let i = 0; i < tries; i++) {
    if (quotaLeft(q) < 1) break;
    try {
      const r = await qfetch(q, order[i] + "/v1/bee/" + job, {
        method: "POST",
        headers: { "content-type": "application/json", "x-bee-key": env.BEE_KEY || "" },
        body: JSON.stringify(body),
        signal: AbortSignal.timeout(timeoutMs),
      });
      if (r && r.ok) return await r.json();
      // Not a verdict about the job: a bee out of daily requests, mid-deploy, or 403 on a
      // rotated key. The next bee in the order is on the next account, so try that before
      // paying for the job in this invocation.
      last = new Error("bee " + (r && r.status));
    } catch (e) { last = e; }
  }
  throw last || new Error("no bee");
}

async function checkRoute(route, cap, timeoutMs, q, env) {
  const bees = beeList(env);
  if (!bees.length) return checkRouteLocal(route, cap, timeoutMs, q);
  try {
    return await beeCall(env, bees, "probe", { route, cap, timeoutMs }, timeoutMs + 2000, q, route.url);
  } catch {
    return checkRouteLocal(route, cap, timeoutMs, q);
  }
}

async function cinemaosGather(type, id, imdb, title, year, season, episode, signal, onSource, q, list, env) {
  const bees = beeList(env);
  const scrapers = list || CINEMAOS_SCRAPERS;
  if (!bees.length) return cinemaosGatherLocal(type, id, imdb, title, year, season, episode, signal, onSource, q, scrapers);
  // Spread the scrapers over the fleet: the decrypt is the CPU cost and no single
  // invocation should carry all nine of them.
  const groups = Math.min(bees.length, Math.max(1, Math.ceil(scrapers.length / 3)));
  const slices = [];
  for (let i = 0; i < groups; i++) slices.push(scrapers.filter((_, k) => k % groups === i));
  const out = [];
  let landed = 0;
  await Promise.all(slices.map(async (slice, gi) => {
    if (!slice.length) return;
    try {
      const arr = await beeCall(env, bees, "cin",
        { type, id, imdb, title, year, season, episode, scrapers: slice },
        Math.max(12000, 28000), q, String(id) + ":" + gi);
      if (Array.isArray(arr)) {
        landed++;
        for (const src of arr) { out.push(src); if (onSource) onSource(src); }
      }
    } catch {}
  }));
  // Every bee refused. Rather than hand back an empty family, do it here as before.
  if (!landed) return cinemaosGatherLocal(type, id, imdb, title, year, season, episode, signal, onSource, q, scrapers);
  return out;
}

async function checkRouteLocal(route, cap, timeoutMs, q) {
  const H = { ...route.headers, "user-agent": route.headers["user-agent"] || UA };
  const t0 = Date.now();
  const fail = (reason, status, extra) => ({
    ok: false, reason, status: status || 0, ttfbMs: Date.now() - t0, ...(extra || {}),
  });
  try {
    let url = route.url;
    let codec = null, height = 0, container = null;

    for (let hop = 0; hop < 3; hop++) {
      const r = await qfetch(q, url, { headers: H, signal: AbortSignal.timeout(timeoutMs), redirect: "follow" });
      if (r.status === 429) return fail("rate-limited", 429);
      if (!r.ok && r.status !== 206) return fail(r.status === 403 ? "forbidden" : "manifest-" + r.status, r.status);
      const { bytes } = await readSome(r, 120000);
      const text = new TextDecoder("utf-8", { fatal: false }).decode(bytes.slice(0, 120000));
      const kind = sniffType(text, bytes);
      const finalUrl = r.url || url;

      if (kind === "html") return fail(/just a moment|challenge|cf-browser/i.test(text) ? "bot-challenge" : "html-not-media", r.status);
      if (kind === "json-error") return fail("upstream-error", r.status, { detail: text.slice(0, 90) });

      if (kind === "mp4" || kind === "mkv") {
        if (!looksLikeMediaBytes(bytes)) return fail("not-media-bytes", r.status);
        const s = await sampleSegment(finalUrl, H, timeoutMs, q);
        return {
          ok: s.ok, reason: s.ok ? "media" : s.reason, status: s.status, depth: "media",
          type: kind === "mkv" ? "mkv" : "mp4", ttfbMs: s.ttfbMs ?? (Date.now() - t0),
          kbps: s.kbps, codec: null, height: 0, url: finalUrl,
        };
      }

      if (kind === "hls") {
        container = "hls";
        const v = pickHlsVariant(text, finalUrl, cap);
        if (!v) return fail("empty-playlist", r.status, { type: "hls" });
        codec = v.codec || codec;
        height = v.height || height;
        const child = absUrl(v.uri, finalUrl);
        if (!child) return fail("bad-uri", 0, { type: "hls" });
        if (/\.m3u8(\?|$)/i.test(child) && hop < 2) { url = child; continue; }
        const seg = await firstHlsSegment(child, H, timeoutMs, q);
        if (!seg.url) return fail(seg.reason || "no-segment", seg.status || 0, { type: "hls", codec, height });
        const s = await sampleSegment(seg.url, H, timeoutMs, q);
        return {
          ok: s.ok, reason: s.ok ? "media" : s.reason, status: s.status, depth: s.ok ? "segment" : "fake-segment",
          type: "hls", ttfbMs: Date.now() - t0, kbps: s.kbps, codec, height, url: route.url,
        };
      }

      if (kind === "dash") {
        container = "dash";
        const rep = pickDashRepresentation(text, cap);
        if (!rep) return fail("no-representation", r.status, { type: "dash" });
        codec = rep.codec || codec;
        height = rep.height || height;
        const target = dashSegmentUrl(text, rep, finalUrl);
        if (!target) return fail("no-segment-template", 0, { type: "dash", codec, height });
        const s = await sampleSegment(target, H, timeoutMs, q);
        return {
          ok: s.ok, reason: s.ok ? "media" : s.reason, status: s.status, depth: s.ok ? "segment" : "fake-segment",
          type: "dash", ttfbMs: Date.now() - t0, kbps: s.kbps, codec, height, url: route.url,
        };
      }

      // A playlist that is neither: some hosts serve the manifest as .txt or octet-stream.
      if (text.includes("#EXTINF") || text.includes("<Period")) { url = finalUrl; continue; }
      return fail("unknown-body", r.status, { type: container });
    }
    return fail("too-many-hops", 0);
  } catch (e) {
    const n = String(e && e.name);
    return fail(n === "TimeoutError" ? "timeout" : n === "QuotaError" ? "no-budget" : "network", 0);
  }
}

/** The first real media segment of a media playlist, skipping the init map. */
async function firstHlsSegment(playlistUrl, H, timeoutMs, q) {
  try {
    const r = await qfetch(q, playlistUrl, { headers: H, signal: AbortSignal.timeout(timeoutMs), redirect: "follow" });
    if (!r.ok && r.status !== 206) return { url: null, status: r.status, reason: "playlist-" + r.status };
    const { bytes } = await readSome(r, 120000);
    const text = new TextDecoder("utf-8", { fatal: false }).decode(bytes);
    const lines = text.split("\n").map((l) => l.trim());
    for (let i = 0; i < lines.length; i++) {
      if (lines[i].startsWith("#EXTINF")) {
        for (let j = i + 1; j < lines.length; j++) {
          if (!lines[j] || lines[j].startsWith("#")) continue;
          return { url: absUrl(lines[j], r.url || playlistUrl), status: r.status };
        }
      }
    }
    const plain = lines.find((l) => l && !l.startsWith("#"));
    return plain ? { url: absUrl(plain, r.url || playlistUrl), status: r.status }
                 : { url: null, status: r.status, reason: "empty-playlist" };
  } catch (e) {
    const n = String(e && e.name);
    return { url: null, status: 0, reason: n === "TimeoutError" ? "timeout" : n === "QuotaError" ? "no-budget" : "network" };
  }
}

/**
 * A real DASH media segment, not the initialisation segment.
 *
 * The old check fetched `initialization=`, which on these CDNs is about 700 bytes. Timing
 * that is how a server could be recorded at 12 KB/s and still be called fast, and how a
 * host whose init segment is cached while its media segments 403 could pass.
 */
function dashSegmentUrl(text, rep, baseUrl) {
  const un = (x) => String(x).replace(/&amp;/g, "&");
  const baseTag = text.match(/<BaseURL>([^<]+)<\/BaseURL>/);
  const base = baseTag ? absUrl(un(baseTag[1]), baseUrl) : baseUrl;
  const scope = rep.inner && /<SegmentTemplate/i.test(rep.inner) ? rep.inner : text;
  const tpl = scope.match(/<SegmentTemplate\b([^>]*)>/i) || text.match(/<SegmentTemplate\b([^>]*)>/i);
  const attrs = tpl ? tpl[1] : "";
  const media = (attrs.match(/\bmedia="([^"]+)"/i) || [])[1];
  const init = (attrs.match(/\binitialization="([^"]+)"/i) || [])[1];
  const start = Number((attrs.match(/\bstartNumber="(\d+)"/i) || [])[1] || 1);
  const fill = (t, n) =>
    un(t).replace(/\$RepresentationID\$/g, rep.id)
         .replace(/\$Bandwidth\$/g, String(rep.bandwidth || 0))
         .replace(/\$Number(%0(\d+)d)?\$/g, (_, __, w) => (w ? String(n).padStart(Number(w), "0") : String(n)))
         .replace(/\$Time\$/g, "0");
  if (media) return absUrl(fill(media, start), base);
  // SegmentList or a single BaseURL file: fall back to the initialisation, which at least
  // proves the CDN will serve this representation's bytes.
  const list = scope.match(/<SegmentURL\b[^>]*\bmedia="([^"]+)"/i);
  if (list) return absUrl(un(list[1]), base);
  if (init) return absUrl(fill(init, start), base);
  return base;
}

/** Pull up to 256 KB of a segment and time it, so "fast" means fast, not "answered". */
async function sampleSegment(url, H, timeoutMs, q) {
  const t0 = Date.now();
  try {
    const r = await qfetch(q, url, {
      headers: { ...H, range: `bytes=0-${SEGMENT_SAMPLE - 1}` },
      signal: AbortSignal.timeout(timeoutMs),
      redirect: "follow",
    });
    if (r.status !== 200 && r.status !== 206) {
      return { ok: false, status: r.status, reason: r.status === 403 ? "segment-forbidden" : "segment-" + r.status };
    }
    const { bytes, firstMs } = await readSome(r, SEGMENT_SAMPLE);
    const ms = Math.max(Date.now() - t0, 1);
    const ok = looksLikeMediaBytes(bytes);
    return {
      ok, status: r.status,
      reason: ok ? "media" : "not-media-bytes",
      ttfbMs: firstMs || ms,
      kbps: ok && bytes.length > 16384 ? Math.round((bytes.length / 1024) / (ms / 1000)) : null,
      bytes: bytes.length,
    };
  } catch (e) {
    const n = String(e && e.name);
    return { ok: false, status: 0, reason: n === "TimeoutError" ? "segment-timeout" : n === "QuotaError" ? "no-budget" : "segment-network" };
  }
}

// ---------- host memory ----------
//
// Relay hostnames rotate within the hour and burn out for the rest of the UTC day, and a
// CDN that 428s one link 428s all of them. That is a property of the host, not of the
// film, so it is remembered across titles. This is what makes the *first* tap on a title
// fast: the order is already informed before a single byte is fetched.


// ---------- durable store ----------
//
// One small interface in front of whatever storage this deployment happens to have, so a
// dead namespace, an exhausted quota or a whole new Cloudflare account is a binding change
// and nothing else. Nothing above this line knows which backend it is talking to.
//
// Why it exists: on 2026-08-22 the KV namespace hit `10048 free usage limit for this
// operation for today` and every write started failing. Reads kept working, so nothing
// broke visibly, but the host memory silently stopped learning and the global play cache
// stopped warming. The gateway was spending five to six KV writes on every single tap,
// which is about 170 taps a day against KV's free write allowance of 1000.
//
// Order of preference, best first:
//   STORE  a D1 database. Free tier is 100,000 writes a day, a hundred times KV's 1,000.
//   HEALTH the original KV namespace, kept as a fallback and for reading old data.
//   edge   caches.default, which is free and unmetered but only per datacentre.
//
// Adding a backend means adding a binding and a branch here. Moving accounts means
// creating the same two bindings in the new account and redeploying. See
// docs/RUNBOOK-PORTABILITY.md in the MovieHouse2 repo.

const STORE_TABLE = "kv";

/* Expired rows are never read (storeGet treats them as missing) but nothing ever deleted them: on 2026-10-12 45,901 of
 * the table's 77,543 rows (~90 MB of a 106 MB database; the free plan stops writes at 500 MB) were past their expiry,
 * mostly the phones' 7-day mb-diag reports. The hourly cron deletes the oldest-expired rows in one bounded statement,
 * so a backlog drains over a few days without ever spending more than a slice of the account's 100k daily row writes. */
const SWEEP_ROWS = 400;   // ~3 rows written per delete (table + 2 indexes): 400/h ≈ 29k of the 100k daily writes
export async function sweepStore(env, now = Math.floor(Date.now() / 1000)) {
  if (!env.STORE) return { deleted: 0 };
  try {
    const r = await env.STORE.prepare(
      `DELETE FROM ${STORE_TABLE} WHERE rowid IN (SELECT rowid FROM ${STORE_TABLE} WHERE exp IS NOT NULL AND exp < ?1 LIMIT ?2)`)
      .bind(now, SWEEP_ROWS).run();
    return { deleted: (r && r.meta && r.meta.changes) || 0 };
  } catch (e) {
    return { deleted: 0, error: String(e && e.message).slice(0, 120) };
  }
}

async function storeGet(env, key) {
  if (env.STORE) {
    try {
      const row = await env.STORE.prepare(
        `SELECT v, exp FROM ${STORE_TABLE} WHERE k = ?1`).bind(key).first();
      if (row && (!row.exp || row.exp * 1000 > Date.now())) return row.v;
      if (row) return null;
    } catch {}
  }
  if (env.HEALTH) {
    try { return await env.HEALTH.get(key); } catch {}
  }
  return null;
}

/** Returns true when the value was really persisted somewhere durable.
 * 2026-10-14: `kv: false` = D1 only. KV's free allowance is 1,000 writes a day for the whole account
 * (APK + HEALTH); on 2026-10-13 the D1 outage pushed 537 fallback writes into it (50% alert).
 * Diagnostics and play-result copies (the edge cache already holds those) no longer fall back to KV;
 * nothing a viewer does depends on them being written. */
async function storePut(env, key, value, ttlSeconds, opts) {
  const exp = ttlSeconds ? Math.floor(Date.now() / 1000) + ttlSeconds : null;
  if (env.STORE) {
    try {
      await env.STORE.prepare(
        `INSERT INTO ${STORE_TABLE} (k, v, exp) VALUES (?1, ?2, ?3)
         ON CONFLICT(k) DO UPDATE SET v = excluded.v, exp = excluded.exp`)
        .bind(key, value, exp).run();
      return true;
    } catch {}
  }
  if (env.HEALTH && !(opts && opts.kv === false)) {
    try {
      await env.HEALTH.put(key, value, ttlSeconds ? { expirationTtl: ttlSeconds } : undefined);
      return true;
    } catch {}
  }
  return false;
}

/** Which backend actually answered, for /v1/health. Never throws. */
async function storeStatus(env) {
  const out = { d1: "absent", kv: "absent" };
  if (env.STORE) {
    try {
      await env.STORE.prepare(`SELECT 1 FROM ${STORE_TABLE} LIMIT 1`).first();
      out.d1 = "read-ok";
      const probe = "__probe:" + Math.random().toString(36).slice(2, 8);
      await env.STORE.prepare(
        `INSERT INTO ${STORE_TABLE} (k, v, exp) VALUES (?1, ?2, ?3)`)
        .bind(probe, "1", Math.floor(Date.now() / 1000) + 60).run();
      out.d1 = "write-ok";
    } catch (e) { out.d1 = "error: " + String(e && e.message).slice(0, 80); }
  }
  if (env.HEALTH) {
    try {
      await env.HEALTH.get("hosts:v1");
      out.kv = "read-ok";
      await env.HEALTH.put("__probe", "1", { expirationTtl: 60 });
      out.kv = "write-ok";
    } catch (e) { out.kv = "error: " + String(e && e.message).slice(0, 80); }
  }
  return out;
}

const HEALTH_KEY = "hosts:v1";
let HEALTH_CACHE = null;
let HEALTH_AT = 0;

async function loadHealth(env) {
  if (HEALTH_CACHE && Date.now() - HEALTH_AT < 30000) return HEALTH_CACHE;
  let data = {};
  try {
    const raw = await storeGet(env, HEALTH_KEY);
    if (raw) data = JSON.parse(raw) || {};
  } catch {}
  HEALTH_CACHE = data;
  HEALTH_AT = Date.now();
  return data;
}

function hostOf(u) { try { return new URL(u).hostname.toLowerCase(); } catch { return ""; } }

/** A score in [0,1]; 0.5 for a host nothing is known about, so it is neither favoured
 *  nor punished for being new. */
function hostScore(health, host) {
  const h = health[host];
  if (!h || !h.n) return 0.5;
  const rate = h.ok / h.n;
  const weight = Math.min(h.n, 20) / 20;
  return 0.5 + (rate - 0.5) * weight;
}

/**
 * What a host has really *delivered*, in bands, from the same memory that already
 * remembers whether it answers at all.
 *
 * hostScore is reliability and nothing else, so on 2026-08-23 the live memory ranked:
 *   sbcdn.hakunaymatata.com   33 checks · 100% ok ·    322 KB/s  -> score 1.00
 *   cinemaos-relay.2v3myow    43 checks · 100% ok ·    466 KB/s  -> score 1.00
 *   macdn.hakunaymatata.com   19 checks ·  89% ok ·  55470 KB/s  -> score 0.89
 * The two hosts that cannot carry a 1080p picture outranked the one that carries it 170
 * times over, because they never fail to *answer*. The throughput was measured, written
 * into the memory and then never read. It is read now.
 *
 * Unknown sits in the middle: a host nobody has measured is worth trying before one known
 * to be slow and after one known to be fast. n >= 2 so one sample cannot promote or condemn.
 */
function hostSpeedBucket(health, host) {
  const h = health[host];
  if (!h || !h.kbps || h.n < 2) return 2;
  if (h.kbps >= 3000) return 0;
  if (h.kbps >= 800) return 1;
  if (h.kbps >= 400) return 3;
  return 4;
}

/**
 * Fold what just happened into the host memory, and persist it sparingly.
 *
 * This used to write on every single request. With five or six writes per tap the KV free
 * allowance of 1000 a day was gone after about 170 taps, and then the memory stopped
 * learning entirely without anything appearing to break. The verdicts are applied to the
 * in-memory copy immediately, so ranking is always current within this isolate, and the
 * durable copy is refreshed at most once a minute.
 */
let HEALTH_DIRTY = false;
let HEALTH_SAVED_AT = 0;
let HEALTH_KV_AT = 0;

async function saveHealth(env, updates) {
  if (!updates.length) return;
  try {
    const raw = HEALTH_CACHE || JSON.parse((await storeGet(env, HEALTH_KEY)) || "{}");
    const data = raw || {};
    for (const u of updates) {
      if (!u.host) continue;
      const h = data[u.host] || { n: 0, ok: 0, ttfb: 0, kbps: 0, last: 0 };
      // Decay so a host that recovers is not held down by last week's failures.
      if (h.n > 60) { h.n = Math.round(h.n / 2); h.ok = Math.round(h.ok / 2); }
      h.n += 1;
      if (u.ok) h.ok += 1;
      if (u.ttfbMs) h.ttfb = h.ttfb ? Math.round(h.ttfb * 0.7 + u.ttfbMs * 0.3) : u.ttfbMs;
      if (u.kbps) h.kbps = h.kbps ? Math.round(h.kbps * 0.7 + u.kbps * 0.3) : u.kbps;
      if (u.reason) h.why = u.reason;
      h.last = Date.now();
      data[u.host] = h;
    }
    HEALTH_CACHE = data; HEALTH_AT = Date.now(); HEALTH_DIRTY = true;
    // At most once a minute. Everything learned in between is still applied in memory and
    // is carried by whichever request happens to be the one that flushes.
    if (Date.now() - HEALTH_SAVED_AT < 60000) return;
    HEALTH_SAVED_AT = Date.now();
    // D1 first; only when D1 cannot be written does the host table go to KV, and then at most
    // once every 15 minutes per isolate (2026-10-14: was once a minute, the main KV write cost).
    let ok = await storePut(env, HEALTH_KEY, JSON.stringify(data), 60 * 60 * 24 * 14, { kv: false });
    if (!ok && env.HEALTH && Date.now() - HEALTH_KV_AT >= 900000) {
      HEALTH_KV_AT = Date.now();
      try { await env.HEALTH.put(HEALTH_KEY, JSON.stringify(data), { expirationTtl: 60 * 60 * 24 * 14 }); ok = true; } catch {}
    }
    if (ok) HEALTH_DIRTY = false;
  } catch {}
}

// ---------- ranking ----------
//
// Not "lowest ms wins". Lowest ms was exactly the thing that put viewers on a server that
// would not play: measured on Game of Thrones S01E01, a host answering in 51 ms was
// rejected at the segment level while one answering in 2343 ms delivered real frames.
// Evidence first, then how quickly it will start, then how good the picture is, and only
// then the clock.

function startupCost(s) {
  // How many round trips stand between pressing Play and the first frame.
  // DASH: manifest, then a segment whose init is tiny.       -> cheapest, measured fastest
  // MP4:  one request, but no adaptation and a slow seek.
  // HLS:  master, then media playlist, then a segment.       -> one extra hop, always
  if (s.type === "dash") return 0;
  if (s.type === "mp4" || s.type === "mkv") return 1;
  return 2;
}

/**
 * Which stream family to prefer, measured rather than assumed.
 *
 * 116 sources across 8 titles were followed all the way from manifest to a real media
 * segment on 2026-08-22. Median time from the tap to real video bytes, and median picture:
 *
 *   HEVC DASH   72 sources    668 ms    1080p
 *   HLS         39 sources   1770 ms     800p
 *   MP4          5 sources    308 ms   (no adaptation, no seek ladder)
 *
 * So HEVC DASH is both the quickest to start and the biggest picture, which is exactly
 * what was reported from using the app. HLS starts two and a half times slower because it
 * needs master, then media playlist, then segment, where DASH needs manifest then segment.
 * MP4 answers fastest of all but carries one fixed rendition, cannot adapt when the line
 * slows and seeks badly, so it sits behind both manifest families and ahead of nothing.
 */
function familyRank(s) {
  const t = String(s.type || "").toLowerCase();
  const hevc = s.codec === "hevc";
  if (t === "dash") return hevc ? 0 : 1;
  if (t === "ss") return 2;
  if (t === "hls") return hevc ? 3 : 4;
  return 5; // mp4, mkv, anything progressive
}

/**
 * Among the servers this datacentre was refused by, which are actually worth trying first.
 *
 * Measured 2026-08-22 by replaying every edge-blind candidate from the eight-title survey
 * from an ordinary host, same URL and same headers:
 *
 *   DASH refused at the segment    5 of 5     100%
 *   DASH rate limited (aoneroom)  31 of 35     89%
 *   HLS the edge could not open   21 of 54     39%
 *   HLS answered 403              4 of 11      36%
 *   MP4 the edge could not open    5 of 70      7%
 *
 * So "the edge could not judge it" is not one bucket, it is five, and they are worth
 * very different amounts. This orders them by what they were actually worth, so the first
 * thing the phone races is the thing most likely to play.
 */
function blindOdds(s) {
  const t = String(s.type || "").toLowerCase();
  const r = String(s.reason || "");
  const manifestFamily = t === "dash" || t === "hls" || t === "ss";
  if (t === "dash") {
    if (/^segment-/.test(r) || r === "rate-limited" || r === "timeout") return 0;
    return 1;
  }
  if (manifestFamily) return /forbidden|rate-limited|bot-challenge/.test(r) ? 2 : 3;
  return 5; // progressive: 7% of these were real
}

/** familyRank before a byte has been fetched, read off the label the resolver gave. */
function declaredFamilyRank(s) {
  const hevc = /hevc|h\.?265|hvc1|hev1/i.test(String(s.quality || "") + " " + String(s.label || ""));
  return familyRank({ type: s.type, codec: hevc ? "hevc" : null });
}

function speedBucket(kbps) {
  if (!kbps) return 3;
  if (kbps >= 3000) return 0;
  if (kbps >= 1200) return 1;
  if (kbps >= 400) return 2;
  return 4;
}

/** Enough headroom to keep the buffer ahead of the picture. 800 KB/s is 6.4 Mbit/s, which
 *  carries 1080p HEVC with room to spare; below that a big picture buffers mid-film, which
 *  to a viewer is the same complaint as "it takes loading". Unknown is not punished. */
function comfortable(s) {
  if (s.kbps == null) return 0;
  return s.kbps >= 800 ? 0 : 1;
}

/** Resolution in bands, so 1008p and 1080p are treated as the same picture rather than
 *  the list reshuffling over seventy two lines nobody can see. */
function heightBand(s) {
  const h = s.height || QUALITY_RANK(s.quality) || 0;
  if (h >= 1900) return 0;   // 4K
  if (h >= 1300) return 1;   // 1440
  if (h >= 950) return 2;    // 1080
  if (h >= 650) return 3;    // 720
  if (h >= 400) return 4;    // 480
  return 5;
}

/**
 * The order, and why it is this order.
 *
 *  1 proven to play         a measurement, never a label
 *  2 real video bytes       a manifest that loads is not a film that plays
 *  3 the device can decode  offering HEVC to a phone that cannot is offering nothing
 *  4 will not stall         a stream that buffers mid-film is the same complaint as
 *                           "it takes loading", so throughput comes before picture size
 *  5 picture size           in bands, biggest first
 *  6 time to first frame    DASH needs one hop fewer than HLS before the first frame
 *  7 throughput             faster still, within the comfortable band
 *  8 host record            what this host has done for us across every other title
 *  9 the clock              last, because it was never enough on its own
 */
function scoreOf(s, cap, health) {
  const proven = s.ok === true;
  const blind = s.ok == null && s.edgeBlind === true;
  const unknown = s.ok == null && !blind;
  // 0 proven from here · 1 the edge could not judge it · 2 not measured yet · 3 measured dead
  const tier = proven ? 0 : blind ? 1 : unknown ? 2 : 3;
  return [
    tier,
    // Within "the edge could not judge it", order by what that verdict was measured to be
    // worth. Outside that tier this is a constant and changes nothing.
    tier === 1 ? blindOdds(s) : 0,
    proven && (s.depth === "segment" || s.depth === "media") ? 0 : 1,
    canDecode(s.codec, cap) ? 0 : 1,
    // Throughput before family: a measurement of this exact stream beats a prior about
    // its family. Measured on Interstellar 2026-08-23, a 100 KB/s HEVC DASH outranked a
    // 1688 KB/s H264 HLS that played perfectly, purely because DASH outranks HLS.
    // An unmeasured throughput is still not punished (comfortable() returns 0 for null).
    comfortable(s),
    familyRank(s),
    heightBand(s),
    startupCost(s),
    speedBucket(s.kbps),
    s.suspect ? 1 : 0,
    hostSpeedBucket(health, hostOf(s.url)),
    Math.round((1 - hostScore(health, hostOf(s.url))) * 10),
    Math.min(s.ttfbMs == null ? 9999 : s.ttfbMs, 9999),
  ];
}

function cmpScore(a, b) {
  for (let i = 0; i < a.length; i++) if (a[i] !== b[i]) return a[i] - b[i];
  return 0;
}

/** One line the owner can read in the server sheet explaining the placement. */
function whyOf(s) {
  if (s.skipped) return "skipped: " + s.skipped;
  if (s.ok === false) return "not playable: " + (s.reason || "failed");
  if (s.ok == null && s.edgeBlind) {
    return "the edge cannot judge this one (" + (s.reason || "blocked") + "); your phone decides";
  }
  if (s.ok == null) return "not measured yet";
  const bits = [];
  bits.push(s.depth === "segment" || s.depth === "media" ? "real video bytes" : "answered");
  if (s.originPreferred) bits.push("straight from the origin CDN");
  if (s.height) bits.push(s.height + "p");
  if (s.codec) bits.push(s.codec.toUpperCase());
  bits.push((s.type || "").toUpperCase());
  if (s.kbps) bits.push(s.kbps + " KB/s");
  if (s.ttfbMs != null) bits.push(s.ttfbMs + " ms");
  return bits.join(", ");
}

/** Work in waves: the platform keeps only a handful of connections open at once, and
 *  firing forty probes at it turns healthy servers into timeouts. */
async function mapLimit(list, limit, fn) {
  const out = new Array(list.length);
  let i = 0;
  const workers = new Array(Math.min(limit, list.length)).fill(0).map(async () => {
    while (true) {
      const n = i++;
      if (n >= list.length) return;
      out[n] = await fn(list[n], n);
    }
  });
  await Promise.all(workers);
  return out;
}

/**
 * Measure one source by trying its routes in order and keeping the first that delivers
 * real video. The route that worked becomes the URL the app is given; the rest stay
 * behind it as mirrors, so unwrapping can never cost us a working server.
 */
async function measure(s, cap, timeoutMs, budget, deadline, known, maxRoutes, q, env) {
  const prior = known && known.get(s.url);
  if (prior && prior.ok === true) return { ...s, ...prior, reused: true };
  if (s.skipped) return { ...s, ok: false, reason: s.skipped };

  const routes = routesFor(s, s.health).slice(0, maxRoutes || 5);
  // Of the ways this source failed, keep the most informative one. A route that 429s or
  // that our datacentre simply cannot open says nothing about the file; a route that
  // answered with an HTML error page does. So an edge-blind failure outranks a hard one,
  // and the source stays a candidate instead of being buried.
  let last = null;
  const keep = (res) => {
    if (!last) { last = res; return; }
    const a = isEdgeBlind(res.reason) ? 0 : 1;
    const b = isEdgeBlind(last.reason) ? 0 : 1;
    if (a < b) last = res;
  };
  const settle = (verdict) => {
    if (verdict.ok === false && isEdgeBlind(verdict.reason)) {
      return { ...s, ...verdict, ok: null, edgeBlind: true };
    }
    return { ...s, ...verdict };
  };

  // The route closest to the origin that this datacentre could not judge (429, a
  // connection it cannot open, 403, a bot challenge). Not a failure - a vantage point.
  let blindOrigin = null;

  for (const r of routes) {
    if (budget.left <= 0) return settle(last || { ok: null, reason: "no-budget", edgeBlind: true });
    // Three subrequests is what one route can cost (manifest, variant, segment). Stopping
    // here leaves the source as an unmeasured candidate the phone can still race, rather
    // than letting the platform kill the whole invocation halfway through the answer.
    if (quotaLeft(q) < 3) return settle(last || { ok: null, reason: "no-budget", edgeBlind: true });
    // The wall clock is checked before a route starts and also caps how long that route
    // may run, otherwise one slow upstream started just under the deadline holds the whole
    // answer open for another twelve seconds.
    const left = deadline ? deadline - Date.now() : timeoutMs;
    if (left < 900) return settle(last || { ok: null, reason: "not-reached", edgeBlind: true });
    budget.left -= 1;
    const res = await checkRoute(r, cap, Math.min(timeoutMs, left), q, env);
    if (res.ok) {
      const others = routes.filter((x) => x.url !== r.url).map((x) => x.url);
      // The file plays. The remaining question is which way in to hand the phone, and the
      // answer is not "whichever this datacentre managed", because a Cloudflare colo and a
      // phone on a Bangladeshi mobile network are treated very differently by these CDNs.
      //
      // routesFor() puts the unwrapped origin first and the relays that wrap it after, so
      // a blindOrigin here means the origin refused *us* while a middleman answered. That
      // middleman is measurably the worse way in. Measured with ffmpeg on Avatar: The Way
      // of Water, 2026-08-23, same file, same minute, four sources:
      //
      //   via cinemaos-relay   342 / 218 / 503 / 161 KB/s   realtime x2.2 x2.8 x3.2 x3.9
      //   via the origin CDN  1155 / 641 /1230 / 404 KB/s   realtime x7.3 x8.2 x7.8 x9.7
      //
      // x2.2 is two seconds of film arriving per second of wall clock: one hiccup on a
      // mobile network and it is under 1.0 and the picture stops. All four also went
      // through the SAME relay host, so when that relay hits its workers.dev daily quota
      // every server on the title dies at once, which is exactly the "sometimes it plays,
      // sometimes it doesn't" the owner reported.
      //
      // So the phone is handed the origin, and the route we actually proved becomes the
      // first mirror. Nothing is lost: the app races these on device before committing and
      // walks the mirrors the moment one stalls.
      // Two ways the origin earns the phone's traffic.
      //
      // (a) blindOrigin: the origin refused THIS datacentre (429, 403, a connection a
      //     colo cannot open). That is a vantage point, not a verdict.
      //
      // (b) wrapperOf: the route that worked is literally a wrapper carrying this very
      //     origin URL inside it - a cinemaos /p/ proxy or a ?url= relay around the same
      //     file. Whatever the origin answered us, the wrapper is fetching those exact
      //     bytes from it right now, so the file is reachable and the only question is
      //     who fetches it. Measured with ffmpeg, Avatar: The Way of Water, same minute:
      //     the wrapper delivered 161-503 KB/s and the origin behind it 404-1230 KB/s,
      //     every single time. The phone is not a colo, so it gets the origin and the
      //     wrapper that we proved becomes the first mirror.
      const originOf = (route) => {
        try {
          const u = unwrap(route.url, "");
          return u && u.url !== route.url ? u : null;
        } catch { return null; }
      };
      let prefer = blindOrigin && blindOrigin.url !== r.url ? blindOrigin : null;
      if (!prefer) {
        const inner = originOf(r);
        if (inner && inner.url !== r.url) prefer = { url: inner.url, headers: { ...inner.headers, ...r.headers } };
      }
      // SAFETY ROLLBACK 2026-08-23 evening. Handing the phone the origin URL as the
      // PRIMARY broke playback on the owner's device: the gateway still reported 1080p
      // HEVC DASH at 6400 KB/s, because a Cloudflare colo reaches those CDNs, but the
      // handset could not play a single title. The origin routes carry signed CloudFront
      // cookies and per-host Referer/Origin headers, and anything that stops those from
      // being applied exactly - or an origin that simply refuses that network - turns a
      // proven source into a dead one.
      //
      // The route we actually PROVED goes back to being the primary. The origin is not
      // thrown away: it becomes the first mirror, so failover reaches it immediately and
      // the app can still upgrade to it, but nothing depends on it working.
      if (prefer && prefer.url !== r.url) {
        const others2 = routes.filter((x) => x.url !== r.url).map((x) => x.url);
        return {
          ...s, ...res,
          url: r.url,
          headers: r.headers,
          via: r.via,
          originAvailable: prefer.url,
          mirrors: [...new Set([prefer.url, ...others2])].slice(0, 4),
        };
      }
      return {
        ...s, url: r.url, headers: r.headers, via: r.via,
        mirrors: [...new Set(others)].slice(0, 4), ...res,
      };
    }
    if (!blindOrigin && isEdgeBlind(res.reason)) blindOrigin = r;
    keep(res);
  }
  return settle(last || { ok: false, reason: "unreachable" });
}

// ---------- the play route ----------

const MIME_FOR = { hls: "application/x-mpegURL", dash: "application/dash+xml", ss: "application/vnd.ms-sstr+xml", mp4: "video/mp4", mkv: "video/x-matroska" };

function capabilities(url) {
  const g = (k, d) => {
    const v = url.searchParams.get(k);
    if (v == null) return d;
    return v === "1" || v === "true";
  };
  return {
    hevc: g("hevc", true),      // the fleet decodes HEVC; a device says otherwise with hevc=0
    av1: g("av1", false),
    vp9: g("vp9", true),
    // Whether this device can decode the FebBox 4K family's audio (E-AC3/DTS/TrueHD). The
    // app measures it with MediaCodecList and sends hardaudio=0/1. Default true so an older
    // app that never sends it behaves EXACTLY as before: the 4K is still offered first, the
    // client's own decoder fallback + stall failover remain the safety net. When the app
    // does say hardaudio=0, the gateway simply reorders so a copy this phone can actually
    // play is offered ahead of the one it would only spin on. No source is ever removed and
    // no bytes are ever altered.
    hardAudio: g("hardaudio", true),
    maxHeight: Number(url.searchParams.get("maxh") || 0) || 0,
  };
}

/** Ask every resolver host at once and take whichever answers, rather than picking one
 *  host up front and paying its timeout when it is the one that is down. */
// ---------- cinemaos: our own resolver, no PvrPlay in the path ----------
//
// Reverse-engineered from cinemaos.live's own web client on 2026-08-21, so the app can
// resolve the biggest, most reliable source family (MovieBox and the cinemaos scrapers)
// without going through PvrPlay at all. PvrPlay is the hacked site; this route owes it
// nothing. Verified end to end: the secret below is accepted, the AES-256-GCM response
// decrypts, and the source lists that come back are the same 1080p HEVC DASH streams that
// measured 100% playable.
//
// The two families arrive at the same CDNs (sacdn/holly/nova.cinemaos.in in front of
// hakunaymatata), which the existing unwrap()/proxyHostHeaders already know how to reach.

const CINEMAOS_BASE = "https://cinemaos.live";
const CINEMAOS_K1 = "a7f3b9c2e8d4f1a6b5c9e2d7f4a8b3c6e1d9f7a4b2c8e5d3f9a6b4c1e7d2f8a5";
const CINEMAOS_K2 = "d3f8a5b2c9e6d1f7a4b8c5e2d9f3a6b1c7e4d8f2a9b5c3e7d4f1a8b6c2e9d5f3";
const CINEMAOS_ENC_HEX = "a1b2c3d4e4f6477658455678901477567890abcdef1234567890abcdef123456";
const CINEMAOS_GT = "6775dc8e702c08643385273df088c14952c590ddda02d14f";
/**
 * The scrapers cinemaos ships today, read off its own bundle on 2026-08-22:
 *   mb2 MovieBoxV2 · q4 Multimovies · va Vidapi · vn VidnestFun · vf Vidfast
 *   s3 Screenscape · z2 Rive · vc Vidcore · h0 Xpass
 *
 * The old list still carried mb6, s7, cj and nm, which the site has retired, so every call
 * to them was a wasted round trip. Measured on Fight Club with the signature fixed: mb2
 * returned 14 sources in 542 ms, va 3 in 1.4 s, h0 5 in 12.7 s, the rest empty. So mb2 is
 * asked first and is worth waiting for.
 */
const CINEMAOS_SCRAPERS = ["mb2", "va", "h0", "q4", "z2", "vn", "vf", "s3", "vc"];
/** The three that actually produce, measured 2026-08-22: mb2 14 sources in 542 ms, va 3
 *  in 1.4 s, h0 5 in 12.7 s, the other six empty. The tap asks only these; the deep pass
 *  behind it asks all nine. Nine calls on the tap is nine subrequests spent on six
 *  scrapers that return nothing, and the cap is what decides whether the answer survives. */
const CINEMAOS_FAST = ["mb2", "va", "h0"];

/** cinemaos's own client allows MovieBox 65 s and everything else 20 s. It is not being
 *  slow for nothing: mb2 is the family that actually carries the film. */
function cinemaosTimeout(scraper) {
  return scraper === "mb2" ? 45000 : 20000;
}

const hexToBytes = (h) => {
  const a = new Uint8Array(h.length / 2);
  for (let i = 0; i < a.length; i++) a[i] = parseInt(h.substr(i * 2, 2), 16);
  return a;
};
const bytesToHex = (b) => [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");

/**
 * HMAC-SHA256 with the key taken as text, which is what cinemaos actually does.
 *
 * This one line is why our own resolver had never produced a single source. The keys look
 * like hex, so this decoded them into 32 bytes before signing. cinemaos does
 * `createHmac("sha256", key)` in Node with the key as a *string*, and Node then uses its
 * 64 UTF-8 bytes. Different key, different signature, and the API answers every request
 * with 502 "All backends failed" — which reads exactly like an upstream outage, so it was
 * never questioned, and every `/v1/play` we have ever served came from PvrPlay alone.
 *
 * Verified 2026-08-22 against a signature captured from cinemaos's own web client:
 *   message  tmdbId:550|imdbId:tt0137523
 *   as text  310473c52944e0768a389eb2c851423a24b7eb1cf34d25c0b3d9bda87357bbfb   <- matches
 *   as hex   e7df8f610e44cd7cda7b69bcca65ca426c725d45d18a07496cf8b73fe490c79a   <- what we sent
 */
async function hmacHex(keyText, msg) {
  const k = await crypto.subtle.importKey(
    "raw", new TextEncoder().encode(keyText), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return bytesToHex(await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(msg)));
}

/** The secret cinemaos checks: HMAC(K2, HMAC(K1, "tmdbId:..|imdbId:..|seasonId:..|episodeId:..")). */
async function cinemaosSecret({ tmdbId, imdbId, seasonId, episodeId }) {
  const parts = [];
  if (tmdbId) parts.push("tmdbId:" + tmdbId);
  if (imdbId) parts.push("imdbId:" + imdbId);
  if (seasonId) parts.push("seasonId:" + seasonId);
  if (episodeId) parts.push("episodeId:" + episodeId);
  const inner = await hmacHex(CINEMAOS_K1, parts.join("|"));
  return await hmacHex(CINEMAOS_K2, inner);
}

/** AES-256-GCM, key via PBKDF2 over the hex string (not the decoded bytes — the client
 *  passes the hex string straight to pbkdf2, so we must too). */
async function cinemaosDecrypt(o) {
  const enc = hexToBytes(o.encrypted), iv = hexToBytes(o.cin), tag = hexToBytes(o.mao);
  const ver = o.version || 0;
  const salt = o.salt ? hexToBytes(o.salt)
                      : new Uint8Array(await crypto.subtle.digest("SHA-256", iv)).slice(0, 32);
  let keyBytes;
  if (ver >= 1) {
    const base = await crypto.subtle.importKey("raw", new TextEncoder().encode(CINEMAOS_ENC_HEX), { name: "PBKDF2" }, false, ["deriveBits"]);
    keyBytes = new Uint8Array(await crypto.subtle.deriveBits({ name: "PBKDF2", salt, iterations: 100000, hash: "SHA-256" }, base, 256));
  } else {
    keyBytes = hexToBytes(CINEMAOS_ENC_HEX);
  }
  const key = await crypto.subtle.importKey("raw", keyBytes, { name: "AES-GCM" }, false, ["decrypt"]);
  const ct = new Uint8Array(enc.length + tag.length);
  ct.set(enc); ct.set(tag, enc.length);
  const pt = await crypto.subtle.decrypt({ name: "AES-GCM", iv }, key, ct);
  return JSON.parse(new TextDecoder().decode(pt));
}

/**
 * cinemaos hides the real CDN behind its own `/p/<base64-headers>/<base64-url>` proxy,
 * which answers 502 to a datacentre. The base64 parts carry the real hakunaymatata URL
 * plus the Referer and signed Cookie it needs, so we decode them and hand the app the
 * direct CDN URL, exactly as we do for PvrPlay's proxies. The proxy is kept as a mirror.
 * Measured 2026-08-21: decoded direct URL 200 in 0.27s, the /p/ proxy 502.
 */
function cinemaosUnwrap(u) {
  try {
    const i = u.indexOf("/p/");
    if (i < 0) return null;
    const rest = u.slice(i + 3);
    const parts = rest.split("/");
    if (parts.length < 2) return null;
    const b64 = (x) => {
      let t = x.replace(/-/g, "+").replace(/_/g, "/");
      t += "=".repeat((4 - (t.length % 4)) % 4);
      return atob(t);
    };
    const headers = JSON.parse(b64(parts[0]));
    let realB64 = parts.slice(1).join("/");
    realB64 = realB64.replace(/\.(mpd|m3u8|mp4|ts|m4s)$/i, "");
    const real = b64(realB64);
    if (!/^https?:\/\//i.test(real)) return null;
    const clean = {};
    for (const [k, v] of Object.entries(headers)) if (typeof v === "string" && k.toLowerCase() !== "user-agent") clean[k] = v;
    return { url: real, headers: clean };
  } catch { return null; }
}

/** One scraper. Returns raw source objects in the shape normalise() already understands. */
async function cinemaosScrape(scraper, type, id, imdb, title, year, season, episode, signal, onSource, q) {
  const p = new URLSearchParams({ type, tmdbId: String(id) });
  if (imdb) p.set("imdbId", imdb);
  if (title) p.set("t", title);
  if (year) p.set("ry", String(year));
  // seasonId and episodeId, not s and e. cinemaos builds its query by spreading the same
  // object it hands to generateContentHash, so the parameter names are literally the field
  // names: `..."tv" === type && { seasonId, episodeId }`. Sending s/e signs one thing and
  // asks for another, and the API answers "All backends failed" for every scraper.
  // Measured 2026-08-22 on Breaking Bad S01E01: s=/e= failed on all nine scrapers,
  // seasonId=/episodeId= succeeded on all nine.
  if (type === "tv") {
    p.set("seasonId", String(season || 1));
    p.set("episodeId", String(episode || 1));
  }
  p.set("secret", await cinemaosSecret({
    tmdbId: id, imdbId: imdb,
    seasonId: type === "tv" ? String(season || 1) : "",
    episodeId: type === "tv" ? String(episode || 1) : "",
  }));
  // cinemaos renamed this query param from _gt to _ck on 2026-08-23 (same constant value).
  // The endpoint answers 403 {"error":"Forbidden"} to any scrape request that lacks _ck,
  // which silently took our entire independent (nopvr) path to zero sources for every
  // title while pvrplay carried everything. Verified live: _ck alone -> 200 with 14
  // MovieBoxV2 sources for Fight Club; _gt alone -> 403; both present -> 200. We send both,
  // so a rename in either direction cannot break us again.
  p.set("_ck", CINEMAOS_GT);
  p.set("_gt", CINEMAOS_GT);
  p.set("scraper", scraper);
  let r;
  try {
    // Each scraper gets the allowance cinemaos's own client gives it, capped by the
    // caller's overall deadline. MovieBox regularly needs tens of seconds and is the one
    // that carries the film, so cutting it short at 5 s was throwing away the best family.
    const own = AbortSignal.timeout(cinemaosTimeout(scraper));
    const both = (AbortSignal.any ? AbortSignal.any([signal, own]) : own);
    r = await qfetch(q, `${CINEMAOS_BASE}/api/providerv5/scrape?${p}`, {
      signal: both,
      headers: { "user-agent": UA, "referer": `${CINEMAOS_BASE}/watch/${type}/${id}`, "accept": "application/json" },
    });
  } catch { return []; }
  if (!r.ok) return [];
  let j;
  try { j = await r.json(); } catch { return []; }
  let data = j;
  if (j.encrypted && j.data) {
    try { data = await cinemaosDecrypt(j.data); } catch { return []; }
  }
  if (!data || !data.sources) return [];
  const out = [];
  // sources is an object keyed by label, or occasionally an array.
  const entries = Array.isArray(data.sources)
    ? data.sources.map((s, i) => [s.server || s.label || String(i), s])
    : Object.entries(data.sources);
  let i = 0;
  for (const [label, s] of entries) {
    if (!s || !s.url) continue;
    const un = cinemaosUnwrap(s.url);
    const src = {
      id: `cinemaos-${scraper}-${i++}`,
      scraperId: scraper,
      scraperName: data.name || "Cinemaos",
      label: s.server || s.label || label,
      quality: s.quality || "Auto",
      type: (s.type || "hls").toLowerCase(),
      url: un ? un.url : s.url,
      headers: un ? un.headers : (s.headers && typeof s.headers === "object" ? s.headers : undefined),
      mirrors: un ? [s.url] : undefined,
    };
    out.push(src);
    if (onSource) onSource(src);
  }
  return out;
}

/** All cinemaos scrapers, feeding the same streaming pipeline as the hosts.
 *
 *  Concurrency is capped low on purpose: cinemaos answers "All backends failed" (502) when
 *  several scrapers are fired at once from one IP, so firing all ten loses most of them.
 *  Two at a time, MovieBox first, gets the reliable families through, and each one still
 *  streams into the pipeline through onSource the moment it lands. Verified 2026-08-21.
 */
async function cinemaosGatherLocal(type, id, imdb, title, year, season, episode, signal, onSource, q, list) {
  const out = [];
  const scrapers = list || CINEMAOS_SCRAPERS;
  let i = 0;
  const worker = async () => {
    while (i < scrapers.length) {
      const scr = scrapers[i++];
      if (quotaLeft(q) < 4) return;
      try {
        const v = await cinemaosScrape(scr, type, id, imdb, title, year, season, episode, signal, onSource, q);
        if (v && v.length) out.push(...v);
      } catch {}
    }
  };
  // Three at a time. Two was chosen when every call was failing the signature check and
  // looked like throttling; with the signature right, cinemaos answers mb2 in half a
  // second. Three keeps well inside what it tolerates and gets the whole list back sooner.
  await Promise.all([worker(), worker(), worker()]);
  return out;
}


// ---------- VidNest, resolved by us ----------
/**
 * cinemaos's `vn` scraper is vidnest.fun, and vidnest is not one provider but three:
 * hollymoviehd, videasy and rogflix. All three answer with no key, no cookie and no
 * Referer, for films and for episodes.
 *
 *   GET https://new.vidnest.fun/<provider>/movie/<tmdbId>
 *   GET https://new.vidnest.fun/<provider>/tv/<tmdbId>/<season>/<episode>
 *   -> {"data":"<cipher>","encrypted":true}
 *
 * The cipher is base64 under a permuted alphabet, nothing more. Recovered 2026-08-24 by
 * capturing one matched plaintext/ciphertext pair in a browser and lining the two up: the
 * standard base64 of the plaintext was exactly the same length as the cipher, and the
 * character mapping came out with zero conflicts and injective across two independent
 * pairs. Verified afterwards against six live responses across all three providers, films
 * and episodes.
 *
 *   standard  ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=
 *   vidnest   RB0fpH8ZEyVLkv7c2i6MAJ5u3IKFDxlS1NTsnGaqmXYdUrtzjwObCgQP94hoeW/.=
 *
 * This runs beside cinemaos, never instead of it, exactly as cinemaos runs beside PvrPlay.
 * It reaches goodstream.cc directly, which is a CDN of the Screenscape family we had
 * written off as lost.
 */
const VN_STD = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/=";
const VN_CUS = "RB0fpH8ZEyVLkv7c2i6MAJ5u3IKFDxlS1NTsnGaqmXYdUrtzjwObCgQP94hoeW/.=";
const VN_BACK = (() => { const m = {}; for (let i = 0; i < VN_STD.length; i++) m[VN_CUS[i]] = VN_STD[i]; return m; })();
const VN_PROVIDERS = ["hollymoviehd", "videasy", "rogflix"];
const VN_BASE = "https://new.vidnest.fun";

function vidnestDecode(cipher) {
  let out = "";
  for (const ch of String(cipher)) { const m = VN_BACK[ch]; if (m !== undefined) out += m; }
  while (out.length % 4) out += "=";
  const bin = atob(out);
  const bytes = new Uint8Array(bin.length);
  for (let i = 0; i < bin.length; i++) bytes[i] = bin.charCodeAt(i);
  return JSON.parse(new TextDecoder("utf-8", { fatal: false }).decode(bytes));
}

async function vidnestOne(provider, type, id, season, episode, signal, onSource, q, seen, env) {
  const path = type === "tv"
    ? `/${provider}/tv/${id}/${season || 1}/${episode || 1}`
    : `/${provider}/movie/${id}`;
  const vnHeaders = { "user-agent": UA, accept: "application/json", referer: "https://vidnest.fun/" };
  // Through the box when there is one; straight out when there is not, exactly as before.
  const via = env ? await egressUrl(env, VN_BASE + path, vnHeaders) : null;
  let r;
  try {
    r = await qfetch(q, via || (VN_BASE + path), via ? { signal } : { signal, headers: vnHeaders });
  } catch { return []; }
  if (!r.ok) return [];
  let body; try { body = await r.json(); } catch { return []; }
  let data = body;
  if (body && typeof body.data === "string") { try { data = vidnestDecode(body.data); } catch { return []; } }
  if (!data) return [];
  const raw = Array.isArray(data.streams) ? data.streams : (data.url ? [data] : []);
  const out = [];
  let i = 0;
  for (const st of raw) {
    if (!st || !st.url || seen.has(st.url)) continue;
    seen.add(st.url);
    const src = {
      id: `vidnest-${provider}-${i++}`,
      scraperId: "vn2",
      scraperName: "VidNest",
      label: st.language || provider,
      quality: st.quality || "Auto",
      type: String(st.type || "hls").toLowerCase(),
      url: st.url,
      headers: (st.headers && typeof st.headers === "object") ? st.headers : undefined,
    };
    out.push(src);
    if (onSource) onSource(src);
  }
  return out;
}

/** All three vidnest providers, feeding the same streaming pipeline as everything else. */
async function vidnestGather(type, id, season, episode, signal, onSource, q, list, env) {
  const seen = new Set();
  const providers = list || VN_PROVIDERS;
  const results = await Promise.all(providers.map((pv) =>
    vidnestOne(pv, type, id, season, episode, signal, onSource, q, seen, env).catch(() => [])));
  return results.flat();
}

// ---------- FebBox / ShowBox (the `s3` Screenscape family), ours directly ----------
//
// Added 2026-08-28, beside every existing resolver and never instead of one. This is the
// highest quality path in the project: direct MKV/MP4 with HTTP Range, up to 2160p HDR/DV.
// Proven live the same day: Fight Club 40.6 GB 2160p MKV (HTTP 206, EBML bytes 1a45dfa3),
// Game of Thrones 53 episodes all 4K, Stranger Things S1-S5 (2025) 4K/HDR/DV.
//
// The chain, and it needs an account only at the last step:
//   1. showbox search/detail  -> ShowBox numeric id
//   2. showbox share_link      -> a febbox.com/share/<key>
//   3. febbox file_share_list  -> file tree (ANONYMOUS). Series are season folders.
//   4. febbox file_download    -> direct CDN url. NEEDS the `ui` cookie (env.FEBBOX_UI).
//
// Every call answers 200 from a Cloudflare Worker (unlike vidnest/vidfast/MovieBox which
// IP-block Workers), so this family needs NO separate egress. See tools/showbox.py.
//
// Two things learned live and baked in below:
//   - FebBox rate-limits: fire the folder walk too fast and a good title reads back empty.
//     So the walk is depth-first, paced, and retried. Stranger Things read "0 files" under
//     load and its full S1-S5 tree the moment it was probed alone.
//   - Some ShowBox entries carry a dead share ({"code":-1,"link does not exist"}). We try
//     the next search candidate before giving up; another resolver still covers the title.
const SHOWBOX_BASE = "https://www.showbox.media";
const FEBBOX_BASE = "https://www.febbox.com";
const FEB_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36";
const FEB_VIDEO = /\.(mkv|mp4|avi|ts)$/i;
const FEB_4K = /(2160p|\b4k\b|uhd)/i;
const FEB_EP = /S(\d{1,2})E(\d{1,2})/i;
// A REMUX or otherwise unstreamable 4K master: near-disc bitrate (80-100+ Mbps) that a
// phone on any ordinary connection cannot pull fast enough, so it buffers forever. Caught
// two ways, either is enough: the name says REMUX/BluRay-master, or the file is enormous.
// These still play (Wi-Fi, or a download) so they are never dropped, only ranked last and
// labelled honestly. A normal encoded 4K (HEVC ~15-25 Mbps, well under ~25 GB for a film)
// is left exactly as it was and keeps its place.
const FEB_REMUX = /(remux|bluray.?master|\bbdmv\b|\bm2ts\b)/i;
const FEB_REMUX_BYTES = 30 * 1e9; // ~30 GB: above this a 4K film is a disc rip, not a stream
function febIsRemux(name, size) {
  return FEB_REMUX.test(name || "") || (size || 0) >= FEB_REMUX_BYTES;
}

// Audio a typical Android handset cannot decode in hardware, proven live with ffprobe on
// three 4K FebBox files: Dune Part Two and Deadpool & Wolverine both carried E-AC3 (the
// "DDP"/"DD+"/Atmos tag), Oppenheimer's REMUX carried DTS. When the phone has no decoder
// for the audio track the video prepares but the player sits in STATE_BUFFERING forever -
// exactly the "4K only loads, never plays" report. The container name states the codec
// reliably, so a 4K file whose audio is hostile is ranked a step behind an otherwise equal
// 4K whose audio is phone-friendly (AAC/AC3). It is NEVER dropped: on a device that can
// decode it, or after failover, it still plays. AAC and plain AC3 (Dolby Digital) are
// broadly supported and are treated as friendly.
const FEB_HARD_AUDIO = /(dts|truehd|\btrue.?hd\b|atmos|ddp|dd\+|e-?ac-?3|eac3|flac|\bpcm\b|dts-?hd|dts-?x)/i;
function febAudioHostile(name) {
  const n = name || "";
  // A plain "DD5.1"/"AC3"/"AAC" tag is friendly; only the codecs above are hostile.
  return FEB_HARD_AUDIO.test(n);
}

function febSize(v) {
  if (v == null) return 0;
  if (typeof v === "number") return v;
  const m = String(v).trim().match(/([\d.]+)\s*(KB|MB|GB|TB|B)?/i);
  if (!m) return 0;
  const mult = { B: 1, KB: 1e3, MB: 1e6, GB: 1e9, TB: 1e12 };
  return Math.round(parseFloat(m[1]) * (mult[(m[2] || "B").toUpperCase()] || 1));
}
function febIsDir(f) {
  return String(f.is_dir) === "1" || String(f.is_folder) === "1";
}
async function febJson(q, url, signal) {
  try {
    const r = await qfetch(q, url, {
      signal,
      headers: { "user-agent": FEB_UA, referer: FEBBOX_BASE + "/", accept: "application/json" },
      cf: { cacheTtl: 0 },
    });
    if (!r.ok) return null;
    return await r.json();
  } catch { return null; }
}
async function febHtml(q, url, signal) {
  try {
    const r = await qfetch(q, url, { signal, headers: { "user-agent": FEB_UA } });
    if (!r.ok) return "";
    return await r.text();
  } catch { return ""; }
}

/** ShowBox id + a LIVE febbox share key, trying search candidates until one resolves. */
async function febboxShare(type, title, year, signal, q) {
  if (!title) return null;
  const kind = type === "tv" ? 2 : 1;
  const path = type === "tv" ? "tv" : "movie";
  const pre = type === "tv" ? "t-" : "m-";
  const html = await febHtml(q, `${SHOWBOX_BASE}/search?keyword=${encodeURIComponent(title)}`, signal);
  if (!html) return null;
  const re = new RegExp(`/${path}/(${pre}[a-z0-9-]+)`, "g");
  const slugs = [...new Set([...html.matchAll(re)].map((m) => m[1]))].slice(0, 4);
  for (const slug of slugs) {
    const page = await febHtml(q, `${SHOWBOX_BASE}/${path}/${slug}`, signal);
    const idm = page.match(/\/detail\/(\d+)/);
    if (!idm) continue;
    const sid = idm[1];
    const sl = await febJson(q, `${SHOWBOX_BASE}/index/share_link?id=${sid}&type=${kind}`, signal);
    const link = (sl && sl.data && sl.data.link) || "";
    if (!link) continue;
    const key = link.replace(/\/+$/, "").split("/").pop();
    // Confirm the share is alive before committing to it.
    const chk = await febJson(q, `${FEBBOX_BASE}/file/file_share_list?share_key=${key}&pwd=`, signal);
    if (chk && chk.code === 1) return { sid, key, slug };
  }
  return null;
}

/** A folder that holds one season: "season 7", "Season 07", "S7", "s.07". */
const FEB_SEASON_DIR = /(?:^|[^a-z0-9])(?:season|s)\s*[._-]?(\d{1,3})(?:$|[^0-9])/i;
function febSeasonOfDir(name) {
  const m = String(name || "").match(FEB_SEASON_DIR);
  return m ? Number(m[1]) : null;
}
/** 50 entries per page, and `page` is the only paging parameter that works (pageSize is
 *  ignored — measured 2026-09-11: pageSize=200 still returned 50). */
async function febboxList(key, parent, page, signal, q) {
  const u = `${FEBBOX_BASE}/file/file_share_list?share_key=${key}` +
    (parent ? `&parent_id=${parent}&fid=${parent}` : "") + "&pwd=" +
    (page > 1 ? `&page=${page}` : "");
  let j = await febJson(q, u, signal);
  // one retry on a rate-limited/empty read, paced
  if (!j || j.code !== 1) { await sleep(400); j = await febJson(q, u, signal); }
  return (j && j.data && j.data.file_list) || [];
}

/**
 * Paced file walk that goes where the episode is, and nowhere else.
 *
 * Rewritten 2026-09-11 after measuring why long-running series had no FebBox source at
 * all. Grey's Anatomy's share is 22 season folders; the old walk entered every one of
 * them, first page only, 250 ms apart, and ran out of budget before reaching the season it
 * had been asked for. "season 7" on its own answers in 0.1 s with all 22 episodes, and
 * Naruto's 220-episode folder needs page 5 for episode 1.
 *
 * [want] is `{ season, episode }` for television and null for a film.
 */
async function febboxWalk(key, parent, depth, acc, signal, q, want) {
  if (depth > 3 || acc.length > 400) return acc;
  const wantS = Number(want?.season || 0);
  const wantE = Number(want?.episode || 0);
  const have = () => wantE > 0 && acc.some((x) => x.episode === wantE && (!wantS || x.season === wantS || x.season === 0));
  const dirs = [];
  const maxPages = wantE > 0 ? 6 : 2;
  for (let page = 1; page <= maxPages; page++) {
    const list = await febboxList(key, parent, page, signal, q);
    if (!list.length) break;
    for (const f of list) {
      const nm = f.file_name || "";
      if (febIsDir(f)) { dirs.push({ fid: f.fid, name: nm }); continue; }
      if (!FEB_VIDEO.test(nm)) continue;
      const em = nm.match(FEB_EP);
      const sz = febSize(f.file_size);
      const is4k = FEB_4K.test(nm);
      acc.push({
        fid: f.fid, name: nm, size: sz,
        is4k,
        // Only a 4K file can be a "REMUX" worth ranking behind a streamable copy; a 1080p
        // file is never big enough to matter here.
        remux: is4k && febIsRemux(nm, sz),
        // Whether the audio track is one a typical phone cannot decode (E-AC3/DTS/TrueHD/
        // Atmos/FLAC/PCM). Used only to order equal-quality 4K so a phone-playable copy is
        // tried first; the hostile one is still offered, never dropped.
        audioHostile: febAudioHostile(nm),
        season: em ? Number(em[1]) : 0, episode: em ? Number(em[2]) : 0,
      });
    }
    if (have()) break;          // the episode we came for is in hand
    if (list.length < 50) break; // a short page is the last page
    await sleep(200);
  }
  if (have()) return acc;
  // Which folders are worth entering: the season we were asked for, and — only if no
  // folder names that season — the ones that name no season at all (a share laid out as
  // "Complete Series" or by quality still has to work).
  let chosen = dirs;
  if (wantS > 0) {
    const exact = dirs.filter((d) => febSeasonOfDir(d.name) === wantS);
    chosen = exact.length ? exact : dirs.filter((d) => febSeasonOfDir(d.name) === null).slice(0, 2);
  } else {
    chosen = dirs.slice(0, 3);
  }
  for (const d of chosen) {
    if (have()) break;
    await sleep(250);
    await febboxWalk(key, d.fid, depth + 1, acc, signal, q, want);
  }
  return acc;
}
function sleep(ms) { return new Promise((r) => setTimeout(r, ms)); }

/** Resolve the direct CDN url for one file. Needs the FebBox `ui` cookie. */
async function febboxDownload(fid, key, ui, signal, q) {
  try {
    const r = await qfetch(q, `${FEBBOX_BASE}/file/file_download?fid=${fid}&share_key=${key}`, {
      signal,
      headers: { "user-agent": FEB_UA, referer: FEBBOX_BASE + "/", cookie: `ui=${ui}`, accept: "application/json" },
    });
    if (!r.ok) return null;
    const j = await r.json();
    // Real febbox shape: { code:1, data:[ { download_url, quality_list:[{download_url}] } ] }.
    // Fall back through every place the direct url can live so a schema tweak never blanks us.
    if (!j) return null;
    const pickUrl = (o) => {
      if (!o) return null;
      if (typeof o.download_url === "string" && /^https?:/.test(o.download_url)) return o.download_url;
      const ql = Array.isArray(o.quality_list) ? o.quality_list : [];
      for (const v of ql) {
        if (v && typeof v.download_url === "string" && /^https?:/.test(v.download_url)) return v.download_url;
      }
      return null;
    };
    if (Array.isArray(j.data)) {
      for (const it of j.data) { const u = pickUrl(it); if (u) return u; }
      return null;
    }
    return pickUrl(j.data) || pickUrl(j) || null;
  } catch { return null; }
}

/**
 * Pick the files we want: for a movie the biggest few; for tv the requested episode.
 *
 * Ranking, learned from what actually plays: a streamable 4K (encoded HEVC, ~15-25 Mbps)
 * is the best of both worlds and goes first. A 4K REMUX comes next — it is still offered
 * on every network, but ranked behind the copy that will start instantly, because on a
 * phone it usually buffers. Then everything else, largest first. Nothing is dropped; the
 * order just stops a 95 GB disc rip from being the one the player tries first.
 */
function feb4kRank(f, cap) {
  // Streamable 4K with phone-friendly audio is the best of both worlds and goes first.
  // The same 4K with hostile audio (E-AC3/DTS/...) is offered right after it, so a device
  // that can decode it still gets 4K, but a device that cannot falls through to a copy it
  // can actually play instead of spinning on a track it has no decoder for. A REMUX (huge
  // bitrate) stays behind both. Nothing here drops a source; it only orders them.
  //
  // Device-aware step: when the app has told us this exact handset has NO decoder for the
  // hostile audio (cap.hardAudio === false, measured with MediaCodecList), a hostile-audio
  // 4K would only ever spin on it, so it is ranked BELOW the plain 1080p copy that plays
  // instantly. It is still in the list — a user can still pick it, and a cast/AV device may
  // handle it — it is just no longer the first thing tried. When cap is absent or says the
  // phone can decode it (the default), the original order is kept byte-for-byte.
  const canHardAudio = !cap || cap.hardAudio !== false;
  if (f.is4k && !f.remux && !f.audioHostile) return 0; // streamable 4K, playable audio: best
  if (f.is4k && !f.remux && f.audioHostile) return canHardAudio ? 1 : 4; // hostile 4K: next, or last if undecodable here
  if (f.is4k && f.remux) return canHardAudio ? 2 : 5;  // 4K REMUX: after 4K, or last if its audio is undecodable here
  return 3;                                             // 1080p and below
}
function febboxPick(files, type, season, episode, cap) {
  const vids = files.filter((f) => f.size > 0);
  if (type === "tv") {
    const s = Number(season || 1), e = Number(episode || 1);
    let ep = vids.filter((f) => f.season === s && f.episode === e);
    if (!ep.length) return [];
    // streamable 4K, then 4K REMUX, then the rest; largest first inside each band.
    ep.sort((a, b) => (feb4kRank(a, cap) - feb4kRank(b, cap)) || (b.size - a.size));
    return ep.slice(0, 3);
  }
  vids.sort((a, b) => (feb4kRank(a, cap) - feb4kRank(b, cap)) || (b.size - a.size));
  return vids.slice(0, 3);
}

/**
 * FebBox resolver. Feeds the same onSource pipeline as every other family. Emits sources
 * in the exact shape normalise() already understands (type "mkv"/"mp4", direct url).
 * Returns [] on any miss so a dead share or a rate-limit never throws into gather().
 */
async function febboxGather(env, type, id, season, episode, title, year, signal, onSource, q, cap) {
  const ui = env.FEBBOX_UI;
  if (!ui) return [];
  const share = await febboxShare(type, title, year, signal, q);
  if (!share) return [];
  const files = await febboxWalk(share.key, null, 0, [], signal, q,
    type === "tv" ? { season: Number(season || 1), episode: Number(episode || 1) } : null);
  const picks = febboxPick(files, type, season, episode, cap);
  const out = [];
  let i = 0;
  for (const f of picks) {
    const url = await febboxDownload(f.fid, share.key, ui, signal, q);
    if (!url || !/^https?:/.test(url)) continue;
    const q4 = f.is4k ? "2160p" : (/1080p/i.test(f.name) ? "1080p" : (/720p/i.test(f.name) ? "720p" : "Auto"));
    // Honest label: a REMUX is still 4K and still offered on every network, it is just
    // marked so the app can give it the longer buffer window it needs and the viewer knows
    // why it takes a moment. Never "Wi-Fi only" — a fast mobile connection plays it fine.
    const label = f.is4k
      ? (f.remux ? "FebBox 4K REMUX" : (f.audioHostile ? "FebBox 4K HD-Audio" : "FebBox 4K"))
      : "FebBox";
    const src = {
      id: `febbox-s3-${i++}`,
      scraperId: "s3d",
      scraperName: "FebBox",
      label,
      quality: q4,
      type: /\.mp4$/i.test(f.name) ? "mp4" : "mkv",
      url,
      // Carried through to the app so the player can widen the stall window for 4K instead
      // of dropping to 1080p after the ordinary 9 seconds. remux marks the heaviest ones.
      uhd: f.is4k,
      remux: !!f.remux,
      // Signals audio a handset may lack a decoder for (E-AC3/DTS/TrueHD/Atmos). The app
      // uses it to prefer decoder fallback and to explain a stall honestly rather than
      // spinning silently. It never removes the source.
      hardAudio: !!f.audioHostile,
      bytes: f.size || 0,
    };
    out.push(src);
    if (onSource) onSource(src);
    await sleep(150);
  }
  return out;
}

async function gather(env, type, id, season, episode, imdb, title, year, budgetMs, noPvrplay, q, deep, febboxForce, cap) {
  const common = new URLSearchParams({ type, tmdb_id: String(id) });
  if (imdb) common.set("imdb_id", imdb);
  if (title) common.set("title", title);
  if (year) common.set("year", String(year));
  if (type === "tv") { common.set("season", String(season || 1)); common.set("episode", String(episode || 1)); }
  const qs = common.toString();
  const epq = type === "tv" ? `&season=${season || 1}&episode=${episode || 1}` : "";
  const signal = AbortSignal.timeout(budgetMs);

  // `nopvr=1` answers the only question that matters about the hacked site: what is left
  // if PvrPlay disappears tomorrow. It is a measurement switch, per request, so the
  // independence of this gateway can be proved at any time without a deploy and without
  // taking anything away from viewers while it is being proved.
  const usePvrplay = env.USE_PVRPLAY !== "0" && !noPvrplay;
  const ranked = usePvrplay ? await orderedHosts(env) : [];
  // The three resolver hosts are the same software answering with the same sources, so on
  // the tap only the healthiest is asked: three hosts x three endpoints is nine
  // subrequests spent to be told the same thing three times, and the cap is what decides
  // whether there is any budget left to measure what comes back. The deep pass asks all
  // of them, because there it is redundancy rather than waste.
  const hosts = deep ? ranked : ranked.slice(0, 1);
  const usedBy = new Map();
  const fast = [], slow = [];
  // Everything any resolver produces, in arrival order, so the caller can start checking
  // the first candidate about a second after the tap rather than after the last scraper
  // has finished talking.
  const arrived = [];
  const waiters = [];
  const onSource = (src) => {
    arrived.push(src);
    while (waiters.length) waiters.shift()();
  };
  const nextArrival = () => new Promise((r) => waiters.push(r));
  for (const base of hosts) {
    const H = proxyHostHeaders(new URL(base).hostname);
    const run = (p, fn, url) =>
      fn(url, signal, H, onSource, q).then((v) => { if (v && v.length) usedBy.set(p, base); return v; })
        .catch(() => []);
    // MovieBox answers in about 1.6 s and is the family that measured 100% playable, so
    // it is worth starting on before the slow scrapers have finished talking.
    fast.push(run("moviebox", readNdjson, `${base}/api/moviebox?${qs}`));
    fast.push(run("redflix",  readJson,   `${base}/api/redflix-extract?type=${type}&tmdb_id=${id}${epq}`));
    slow.push(run("cinemaos", readNdjson, `${base}/api/cinemaos-extract?${qs}`));
    // net77 and screenscape are not called any more, and this is not a decision, it is a
    // measurement. Checked on all three hosts on 2026-08-22:
    //   /api/net77            -> {"found":false,"cfBlocked":true} everywhere
    //   /api/screenscape-extract -> HTTP 404, the site's own HTML 404 page, everywhere
    // Six subrequests per resolve for two endpoints that cannot return a source. That
    // budget now goes to measuring the sources the live resolvers do return. If
    // screenscape comes back, restore it here; the parser never needed changing.
  }
  // Our own cinemaos resolver runs alongside the PvrPlay hosts and owes them nothing. It
  // is a fast source: it produces the MovieBox and cinemaos families directly, which are
  // the ones that measured 100% playable. A remote switch can drop PvrPlay entirely once
  // this has proven itself in the wild (env.CONFIG usePvrplay / useCinemaos).
  const useCinemaos = env.USE_CINEMAOS !== "0";
  if (useCinemaos) {
    // Our own resolver gets a generous deadline of its own: MovieBox answers in several
    // seconds and is worth waiting for, and it feeds the pipeline through onSource as each
    // scraper lands, so the fast cinemaos scrapers still arrive early.
    const cinSignal = AbortSignal.timeout(deep ? Math.max(budgetMs, 12000) : Math.max(budgetMs, 28000));
    fast.push(
      cinemaosGather(type, id, imdb, title, year, season, episode, cinSignal, onSource, q, deep ? CINEMAOS_SCRAPERS : CINEMAOS_FAST, env)
        .then((v) => { if (v && v.length) usedBy.set("cinemaos-direct", CINEMAOS_BASE); return v; })
        .catch(() => [])
    );
  }

  // VidNest, ours since 2026-08-24. Three providers, no key, no Referer, and it reaches
  // goodstream.cc directly. Added beside cinemaos, never instead of it, so a cinemaos
  // outage or another silent parameter rename cannot take the independent path to zero
  // the way the _gt -> _ck change did.
  // OFF by default, and this is the whole story: vidnest blocks Cloudflare Workers by IP.
  // Measured 2026-08-24 from colo ORD against five different header sets, including a full
  // Chrome UA with sec-ch-* and an X-Forwarded-For: every one answered 403, while the same
  // five from an ordinary host answered 200. It is the egress, not the request.
  //
  // So the decoder below is correct and proven and cannot be used from here yet. It costs
  // two or three wasted subrequests per resolve against a cap of 44, so it stays off until
  // we have an egress that is not a Worker. Flip USE_VIDNEST=1 the day we do.
  // This is also why cinemaos's `vn` scraper is still worth having: cinemaos runs on an
  // ordinary server and can make the call we cannot.
  //
  // UPDATE 2026-09-09: the egress box exists (egress/server.mjs), so this family now runs
  // by itself the moment EGRESS_URLS + EGRESS_KEY are set — no redeploy, no flag to
  // remember. USE_VIDNEST=1 still forces it on for a direct-from-Worker measurement.
  if (env.USE_VIDNEST === "1" || hasEgress(env)) {
    const vnSignal = AbortSignal.timeout(Math.max(budgetMs, deep ? 12000 : 9000));
    fast.push(
      vidnestGather(type, id, season, episode, vnSignal, onSource, q, deep ? VN_PROVIDERS : VN_PROVIDERS.slice(0, 2), env)
        .then((v) => { if (v && v.length) usedBy.set("vidnest-direct", VN_BASE); return v; })
        .catch(() => [])
    );
  }

  // FebBox / ShowBox, ours directly since 2026-08-28. Highest quality family in the whole
  // system: direct MKV/MP4 up to 2160p HDR with HTTP Range. Added beside everything above,
  // never instead of it. OFF by default (env.USE_FEBBOX !== "1") so this deploy changes
  // nothing until it has proven itself; `?febbox=1` (febboxForce) turns it on per request
  // for measurement without a deploy, exactly as `nopvr=1` does for the other direction.
  // It is a SLOW family: the ShowBox lookup plus the paced FebBox folder walk take several
  // seconds, and FebBox rate-limits an impatient walk into a false empty, so it gets its
  // own generous deadline and rides the slow bucket. It needs no egress of its own because
  // every ShowBox/FebBox call answers 200 from a Worker.
  const useFebbox = env.USE_FEBBOX === "1" || febboxForce;
  if (useFebbox && env.FEBBOX_UI && title) {
    const fbSignal = AbortSignal.timeout(Math.max(budgetMs, deep ? 20000 : 15000));
    slow.push(
      febboxGather(env, type, id, season, episode, title, year, fbSignal, onSource, q, cap)
        .then((v) => { if (v && v.length) usedBy.set("febbox-direct", FEBBOX_BASE); return v; })
        .catch(() => [])
    );
  }

  const flat = (rs) => rs.flatMap((r) => (r.status === "fulfilled" ? r.value : []));
  const fastP = Promise.allSettled(fast).then(flat);
  const slowP = Promise.allSettled(slow).then(flat);
  const allDone = Promise.allSettled([fastP, slowP]).then(() => { while (waiters.length) waiters.shift()(); });
  return { fast: fastP, slow: slowP, arrived, nextArrival, allDone, hosts, usedBy };
}

/**
 * Hands out candidates as they arrive, best first among whatever is queued.
 *
 * Several checks run at once and each asks for the next candidate when it is free, so a
 * slow scraper never blocks a fast one and the checks are already finished by the time
 * the last line of NDJSON lands.
 */
function candidateStream(g, collect, health, cap) {
  const ready = [];
  const skipped = [];
  const seenUrl = new Set();
  let cursor = 0;
  const drain = () => {
    while (cursor < g.arrived.length) {
      const list = collect([g.arrived[cursor++]]);
      for (const n of list) {
        if (seenUrl.has(n.url)) continue;
        seenUrl.add(n.url);
        if (n.skipped) skipped.push(n); else ready.push(n);
      }
    }
    // Among what is queued right now, take the one most likely to be both playable and
    // quick to start: fewest round trips, best host record, biggest declared picture.
    // Before anything has been contacted the only evidence is the label, and the label is
    // usually honest about the family and the codec ("1080p · HEVC", type "dash"). Since
    // HEVC DASH measured 668 ms to first video against HLS's 1770 ms, checking it first is
    // what lets the answer be released a second after the tap instead of five.
    const guess = (x) => [
      declaredFamilyRank(x),
      x.suspect ? 1 : 0,
      // What this host has actually delivered, before what it has merely answered.
      hostSpeedBucket(health, hostOf(x.url)),
      Math.round((1 - hostScore(health, hostOf(x.url))) * 10),
      -QUALITY_RANK(x.quality),
    ];
    ready.sort((a, b) => cmpScore(guess(a), guess(b)));
  };
  let finished = false;
  g.allDone.then(() => { finished = true; });
  return {
    skipped,
    remaining: () => { drain(); return ready.slice(); },
    async take(deadline) {
      while (true) {
        drain();
        if (ready.length) return ready.shift();
        if (finished || Date.now() >= deadline) return null;
        await Promise.race([g.nextArrival(), new Promise((r) => setTimeout(r, 120))]);
      }
    },
  };
}

/** Resolve a promise, or give up on it and carry on. Nothing that is merely slow is
 *  allowed to hold the Play tap open. */
function within(promise, ms, fallback) {
  return Promise.race([promise, new Promise((r) => setTimeout(() => r(fallback), ms))]);
}

/**
 * Resolver hosts, best first. pvrplay's own player calls embed.reelsdownload.online, so
 * that is the one closest to the source and it answers with no Referer at all; the two
 * pvrplay hostnames stay as fallbacks. Adding or removing a host is one Worker deploy
 * that reaches every user at once, with no app update.
 */
async function orderedHosts(env) {
  const health = await loadHealth(env);
  return [...RESOLVER_HOSTS].sort((a, b) => hostScore(health, hostOf(b)) - hostScore(health, hostOf(a)));
}

/* ==================== WARMING: the first viewer should not be the one who waits ====
 *
 * Measured on the live worker, 2026-09-11, from an ordinary (non-Cloudflare) address:
 * a cold deep resolve is 12.4-22.3 s and a cold quick tap 1.3-10.6 s, while the very
 * same request served from cache is 0.2-0.7 s. Nothing about the resolvers changed;
 * what viewers feel is simply how often they are the one to arrive on a cold title.
 * The stored answer only lives 10 minutes (2 when its best server is a weak one), so
 * on a catalogue this size almost every tap is a cold tap.
 *
 * Three cheap habits fix that, and none of them makes anybody wait:
 *   - a stale answer is served instantly and refreshed behind the response;
 *   - opening a film's page resolves it in the background, so the tap is instant;
 *   - playing an episode resolves the next one, so bingeing never spins.
 *
 * All three are only ever started from ctx.waitUntil, so they cost the viewer nothing,
 * and each is deduplicated per isolate so a hundred taps cannot start a hundred passes.
 */

/** How stale an answer may be and still be served while it is refreshed. */
const SWR_QUICK_MS = 25 * 60 * 1000;
/** Shorter for the deep list, because a download opens its URL immediately and a
 *  signed URL that has expired costs the viewer a failed download, not a re-buffer. */
const SWR_FULL_MS = 15 * 60 * 1000;

const WARMED = new Map();
/** True at most once every two minutes per key, per isolate. Never throws, never grows. */
function warmOnce(key) {
  const now = Date.now();
  const last = WARMED.get(key) || 0;
  if (now - last < 120000) return false;
  if (WARMED.size > 400) WARMED.clear();
  WARMED.set(key, now);
  return true;
}

function playStoreKey(type, id, season, episode, full) {
  return `play:${type}:${id}:${season || 0}:${episode || 0}:0:${full ? 1 : 0}:all:fb`;
}

/** Is there a fresh stored answer with at least one working server? */
async function playIsWarm(env, type, id, season, episode, full) {
  try {
    const raw = await storeGet(env, playStoreKey(type, id, season, episode, full));
    if (!raw) return false;
    const b = JSON.parse(raw);
    return !!b && b.working > 0 && Date.now() - (b.resolvedAt || 0) < 540000;
  } catch { return false; }
}

/**
 * Resolve a title in the background and leave the answer in the caches.
 *
 * It goes through routePlay itself — the same code path viewers use, never a second
 * copy that can drift from it — with the cache read skipped and `warm=1` set so a warm
 * pass can never start another warm pass.
 */
async function warmPlay(env, ctx, type, id, season, episode, full) {
  try {
    const u = new URL(`https://api.sourovstore.dev/v1/play/${type}/${id}`);
    if (full) u.searchParams.set("full", "1");
    if (season) u.searchParams.set("season", String(season));
    if (episode) u.searchParams.set("episode", String(episode));
    u.searchParams.set("warm", "1");
    const r = await routePlay(env, u, type, String(id), ctx, "US", { skipCache: true });
    // Reading the body is what makes the cache write behind it real.
    if (r) await r.text();
  } catch {}
}

async function routePlay(env, url, type, id, ctx, country, opts = {}) {
  // A warm pass must read past the caches (it exists to refill them) and must never
  // start another warm pass behind itself.
  const isWarm = opts.skipCache === true || url.searchParams.get("warm") === "1";
  const family = familyOn(url);
  const season = url.searchParams.get("season");
  const episode = url.searchParams.get("episode");
  const full = url.searchParams.get("full") === "1";
  const cap = capabilities(url);
  const gatherMs = Math.min(20000, Number(url.searchParams.get("wait") || (full ? 14000 : 5000)));

  const noPvrplay = url.searchParams.get("nopvr") === "1";
  // FebBox is the highest-quality family in the system (direct MKV/MP4 up to 2160p HDR
  // REMUX) and it is the ONLY source of 4K for most titles. It has proven itself, so it
  // is now ON by default for every request. The app never sends `?febbox=1`, so leaving
  // it opt-in meant the app never saw a single 4K/REMUX source — the exact symptom the
  // viewer reported ("4K was there yesterday, gone today": yesterday a manual febbox=1
  // probe had warmed the cache; today the app's plain request rewarmed it without 4K).
  // Still part of the cache key. `?febbox=0` forces it off for rollback/measurement.
  const febboxForce = url.searchParams.get("febbox") !== "0";
  // One quota for the whole invocation. Five are reserved up front for the things that
  // are not resolving: TMDB, the store read, the health read and the two writes behind
  // the answer. Everything else has to fit in what is left.
  const quota = makeQuota(SUBREQUEST_CAP);
  quotaTake(quota, 5);
  const ck = playCacheKey(type, id, season, episode, family, full, noPvrplay, febboxForce, cap.hardAudio);
  const kvKey = `play:${type}:${id}:${season || 0}:${episode || 0}:${family ? 1 : 0}:${full ? 1 : 0}:${noPvrplay ? "nopvr" : "all"}${febboxForce ? ":fb" : ""}`;
  const hit = opts.skipCache ? null : await caches.default.match(ck);
  if (hit) {
    const body = await hit.json();
    return json({ ...body, cached: "edge" });
  }
  // The edge cache lives in one datacentre. The store is global, so the first viewer of a
  // title anywhere warms it for everybody, which is the difference between "the first
  // person to watch this waits" and "nobody waits".
  if (!opts.skipCache) {
    try {
      const raw = await storeGet(env, kvKey);
      if (raw) {
        const body = JSON.parse(raw);
        const age = Date.now() - (body?.resolvedAt || 0);
        const fresh = body && body.working > 0 ? 600000 : 180000;
        if (body && age < fresh) {
          if (ctx) ctx.waitUntil(caches.default.put(ck, new Response(raw, {
            headers: { "content-type": "application/json", "cache-control": "public, max-age=240" },
          })));
          return json({ ...body, cached: "kv" });
        }
        // Expired, but recent and proven: serve it now and refresh behind the answer.
        // A viewer waiting 20 seconds for a list that is a quarter of an hour newer is a
        // worse deal than starting immediately on servers that were working minutes ago,
        // because the phone races them anyway and failover walks the rest of the list.
        if (body && body.working > 0 && age < (full ? SWR_FULL_MS : SWR_QUICK_MS)) {
          if (ctx && warmOnce(`swr:${kvKey}`)) {
            ctx.waitUntil(warmPlay(env, ctx, type, id, season, episode, full));
          }
          return json({ ...body, cached: "kv-stale", staleMs: age });
        }
      }
    } catch {}
  }

  const meta = await tmdb(env, `/${type}/${id}`, { append_to_response: "external_ids,release_dates,content_ratings" }, 3600);
  const title = meta.title || meta.name || "";
  const year = String(meta.release_date || meta.first_air_date || "").slice(0, 4);
  const imdb = meta.external_ids?.imdb_id || meta.imdb_id || "";

  // Judged by the board that certified the film, not by whichever one we happened to ask
  // first. Also stored, so the badge on the card and the verdict here can never disagree.
  const cmap = certMap(type, type === "movie" ? meta.release_dates : meta.content_ratings);
  const chit = pickCert(cmap, country);
  const cert = chit ? chit.cert : null;
  const mature = chit ? chit.mature : meta.adult === true;
  if (ctx) ctx.waitUntil(storePutMany(env, [[certKey(type, id), JSON.stringify(cmap)]], CERT_TTL).catch(() => {}));
  // An unrated title is no longer treated as adult on its own. Blocking everything TMDB has
  // no certificate for took a great many ordinary films away from Family Mode for nothing.
  if (family && (mature || meta.adult === true)) {
    return json({ error: "blocked_by_family_mode", certification: cert, mature: true }, 403);
  }

  const t0 = Date.now();
  const health = await loadHealth(env);
  // gather() is async only because it reads the host memory first; the resolver fetches
  // it starts are deliberately not awaited, so this returns as soon as they are in flight.
  const g = await gather(env, type, id, season, episode, imdb, title, year, gatherMs, noPvrplay, quota, full, febboxForce, cap);
  const hosts = g.hosts;
  const base = hosts[0] || "https://pvrplay.online";
  const usedBy = g.usedBy;

  const seen = new Set();
  const collect = (raw) => {
    const out = [];
    for (const s of raw) {
      const n = normalise(s, base);
      if (!n || !/^https?:/.test(n.url)) continue;
      if (seen.has(n.url)) continue;
      seen.add(n.url);
      const bad = hardBroken(n.url) && hardBroken(n.raw || n.url);
      // Rejected entries stay in the payload with the reason. Hiding them is how a list
      // of "servers" stops matching what failover actually walks, which is how the sheet
      // came to show seven while failover tried nine. Only something that is not a URL is
      // rejected here now; a suspect shape is measured last, not condemned unmeasured.
      if (bad) { n.skipped = bad; n.ok = false; n.reason = bad; }
      n.suspect = suspectLink(n.url);
      n.health = health;
      out.push(n);
    }
    return out;
  };

  const stream = candidateStream(g, collect, health, cap);
  let measured = [];
  let unreached = [];
  let known = null;

  if (full) {
    // The background pass has time: every source, every route, generous per-source limits.
    if (!known) {
      const priorHit = await caches.default.match(playCacheKey(type, id, season, episode, family, false, noPvrplay));
      if (priorHit) {
        const prior = await priorHit.json();
        known = new Map((prior.sources || []).filter((x) => x.ok).map((x) => [x.url, x]));
      }
    }
    // The deep pass has to answer inside the app's own patience. OkHttp gives this call
    // 25 s (Api.kt readTimeout) and then throws, so a pass that takes 43 s, which is what
    // it measured at on 2026-08-22, never reaches the phone at all: the viewer is left on
    // whatever the quick tap found and the complete sheet is built for nobody.
    await within(g.allDone, 9000, null);
    const everything = stream.remaining();
    const budget = { left: 60 };
    measured = await mapLimit(everything, 5, (x) => measure(x, cap, 8000, budget, Date.now() + 11000, known, 2, quota, env));
  } else {
    // The Play tap. Checks run against candidates as the scrapers produce them, so the
    // first one is being contacted about a second after the tap instead of after the
    // slowest scraper has finished. Measured on the live resolvers: MovieBox lands at
    // ~1.6 s, the cinemaos stream keeps producing until 7 to 12 s.
    //
    // Two stops, whichever comes first: a server proven down to real video bytes, or the
    // wall clock. Nothing is ever declared dead just because the clock ran out; it is
    // reported as not measured yet and the full pass behind this response settles it.
    const stop = Date.now() + 12000;
    const budget = { left: 60 };
    let proven = false;
    const results = [];
    // One proven server is enough to start on, but not enough to choose well. So the
    // answer is released a short grace period after the first proof, which lets the
    // checks already in flight land and the best of them win, without making the viewer
    // wait for the slowest one. Measured: the grace costs about a second and regularly
    // upgrades a 480p pick to 1080p.
    let release = null;
    const firstProof = new Promise((r) => { release = r; });

    // A proof is not the same as an answer. `measure` proves real video bytes arrive, and
    // a 96 KB/s host does exactly that: it decodes a frame, passes, then buffers for the
    // whole film. Measured cold on 12 titles 2026-08-23 -- left is what the tap committed
    // to, right is what the full pass found on the same title seconds later:
    //   Oppenheimer 96 -> 16000 KB/s · Superman 108 -> 16000 · Dark Knight 496 -> 8000
    // Six of twelve landed below the comfort floor while a server already in the same
    // list was up to 166x faster, because the sweep stopped at the first proof of any
    // kind and left the throughput term in scoreOf a field of one to sort.
    //
    // Picture size counts too: Game of Thrones S01E01 committed to a 360p HEVC DASH at
    // 3556 KB/s while the full pass had 1080p at 1684. Fast is not the goal; fast enough,
    // at the biggest picture, is.
    const goodEnough = (r) =>
      r.ok === true &&
      (r.depth === "segment" || r.depth === "media") &&
      canDecode(r.codec, cap) &&
      comfortable(r) === 0 &&
      familyRank(r) <= 3 &&
      heightBand(r) <= 3;

    // Bounded, so the tap can never get slower than before by more than this. The app
    // resolves on the poster tap, so in normal use this is spent before Play is pressed.
    const WEAK_GRACE_MS = 2200;
    let goodProof = false;
    let weakSince = 0;

    const runner = async () => {
      while (Date.now() < stop) {
        if (goodProof) return;
        if (quotaLeft(quota) < 6) return;
        const src = await stream.take(stop);
        if (!src) return;
        const r = await measure(src, cap, 6500, budget, stop, null, 2, quota, env);
        results.push(r);
        if (r.ok === true) {
          if (goodEnough(r)) {
            if (!goodProof) {
              goodProof = true;
              setTimeout(release, heightBand(r) <= 2 && familyRank(r) === 0 ? 250 : 900);
            }
            return;
          }
          // A proof that cannot hold the picture up is a floor, not an answer.
          if (!proven) { proven = true; weakSince = Date.now(); setTimeout(release, WEAK_GRACE_MS); }
          continue;
        }
        if (proven && Date.now() - weakSince > WEAK_GRACE_MS) return;
      }
    };
    const sweeping = Promise.all([runner(), runner(), runner(), runner(), runner(), runner()]);
    await Promise.race([sweeping, firstProof]);

    // An edge-blind candidate is a real candidate: the phone can play it even though this
    // datacentre was refused. Only a sweep that produced neither a proof nor a single
    // edge-blind candidate is worth widening for.
    const usableSoFar = results.some((r) => r.ok === true || (r.ok == null && r.edgeBlind));
    if (!usableSoFar) {
      // Nothing proven on the first sweep. Wait for the slow scrapers and go wider over
      // everything, with the allowance HLS actually needs, rather than starting again at
      // the resolvers, which is pure waiting the viewer can feel.
      await within(g.allDone, 6000, null);
      const rest = stream.remaining();
      const budget2 = { left: 70 };
      const second = await mapLimit(rest.slice(0, 8), 4, (x) => measure(x, cap, 9000, budget2, Date.now() + 13000, null, 2, quota, env));
      measured = [...results, ...second];
      unreached = rest.slice(8).map((x) => ({ ...x, ok: null, reason: "queued" }));
    } else {
      measured = results;
      unreached = stream.remaining().map((x) => ({ ...x, ok: null, reason: "queued" }));
    }
    // Nothing proven, only edge-blind candidates: say so plainly rather than letting the
    // app read "0 working" and give up on a title a dozen of whose servers really play.
    if (!results.some((r) => r.ok === true) && usableSoFar) {
      // measured/unreached already carry the edge-blind entries; no further work needed.
    }
  }

  const skipped = stream.skipped;
  const gatherMsTaken = Date.now() - t0;

  let all = [...measured, ...unreached, ...skipped];
  all.forEach((s) => { delete s.health; });

  // Every entry the pass could not reach is honestly "not measured yet", never silently
  // dead: an unknown in the middle of the list is what used to stall failover.
  all.forEach((s) => { if (s.ok === undefined) s.ok = null; });
  all.sort((a, b) => cmpScore(scoreOf(a, cap, health), scoreOf(b, cap, health)));

  // Give every source a route through a relay we own, as its last mirror. Nothing is
  // removed and no ordering changes; the app only reaches it after everything else failed.
  if (env.RELAY_URLS && env.RELAY_KEY) {
    await Promise.all(all.map(async (x) => {
      const r = await ownRelayUrl(env, x.url, x.headers);
      if (!r) return;
      x.mirrors = Array.isArray(x.mirrors) ? x.mirrors : [];
      if (!x.mirrors.includes(r)) x.mirrors = [...x.mirrors, r].slice(0, 5);
    }));
  }

  all.forEach((s, i) => {
    s.provider = publicName(i);
    s.mime = MIME_FOR[s.type] || null;
    s.why = whyOf(s);
    delete s.raw;
  });

  const payload = {
    type, id,
    season: type === "tv" ? Number(season || 1) : null,
    episode: type === "tv" ? Number(episode || 1) : null,
    title, year, imdb, certification: cert, mature,
    count: all.length,
    working: all.filter((s) => s.ok === true).length,
    // Servers this datacentre was refused by or could not open, which is not the same as
    // servers that do not work: 79 of 240 surveyed played perfectly when replayed from an
    // ordinary host. The app treats these as live candidates and settles them on device.
    maybe: all.filter((s) => s.ok == null && s.edgeBlind).length,
    skipped: skipped.length,
    sources: all.slice(0, 60),
    // The three the device should race for itself before committing. An edge verdict is
    // evidence, not proof, because Cloudflare's datacentre and a phone on a mobile network
    // are treated very differently by these CDNs.
    race: raceList(all, 6),
    resolvers: Object.fromEntries(usedBy),
    gatherMs: gatherMsTaken,
    totalMs: Date.now() - t0,
    // What this answer cost the platform. `budgetDenied` above zero means the invocation
    // ran into its own ceiling and stopped measuring, which is the honest version of what
    // used to happen silently one layer lower.
    budgetUsed: quota.used,
    budgetDenied: quota.denied,
    // Signed CDN URLs expire. The app re-resolves rather than blaming the server when a
    // stream that was proven minutes ago starts answering 403 or 428.
    resolvedAt: Date.now(),
    ttlMs: 240000,
    full,
    cached: false,
  };

  if (ctx) {
    // Only real verdicts teach the host memory. Recording "Cloudflare was rate limited by
    // this CDN" as a black mark against the host is how the ranking taught itself to bury
    // the aoneroom DASH family, which is one of the two families that actually plays.
    ctx.waitUntil(saveHealth(env, all
      .filter((s) => s.ok != null && !s.skipped && !s.edgeBlind)
      .map((s) => ({
        host: hostOf(s.url), ok: s.ok === true, ttfbMs: s.ttfbMs, kbps: s.kbps, reason: s.reason,
      }))));
  }

  // Never cache a failure. A transient upstream hiccup that yields zero playable servers
  // must not be served for the next five minutes; only a result with real, playable
  // servers is worth remembering.
  // A result with nothing but edge-blind candidates is still a useful result: the phone
  // can play those, and re-resolving from scratch on the next tap is pure waiting. It is
  // kept for a shorter while, because it is a weaker answer than a proven one.
  const worthKeeping = payload.working > 0 || payload.maybe > 0;
  // Ten minutes was applied to any result with a playable server, whatever its speed.
  // Measured 2026-08-23: Fight Club was served from the edge as one 480p source because a
  // thin quick pass minutes earlier had been cached and every viewer in that datacentre
  // inherited it. One person's bad luck must not be the next ten minutes of everyone's.
  const bestProven = all.find((s) => s.ok === true);
  const weakTop = !bestProven || comfortable(bestProven) !== 0;
  const keepFor = payload.working > 0 ? (weakTop ? 120 : 600) : 180;
  if (worthKeeping && ctx) {
    const body = JSON.stringify(payload);
    const store = () => new Response(body, {
      headers: { "content-type": "application/json", "cache-control": `public, max-age=${keepFor}` },
    });
    ctx.waitUntil(caches.default.put(ck, store()));
    // The row outlives its own freshness on purpose: stale-while-revalidate above needs
    // something to serve while the refresh runs, and a 45-minute row is what makes the
    // difference between "one viewer waits" and "every viewer after ten minutes waits".
    ctx.waitUntil(storePut(env, kvKey, body, Math.max(keepFor + 60, 2700), { kv: false }).catch(() => {}));
    if (full && payload.working > 0) {
      ctx.waitUntil(caches.default.put(playCacheKey(type, id, season, episode, family, false, noPvrplay), store()));
      // The quick key is not written separately any more. It doubled every play's write
      // count for a copy the edge cache already holds, and write budget is the scarce
      // thing here: KV's free allowance is 1000 a day and this gateway was spending five
      // or six of them per tap.
      const quickKey = `play:${type}:${id}:${season || 0}:${episode || 0}:${family ? 1 : 0}:0:${noPvrplay ? "nopvr" : "all"}${febboxForce ? ":fb" : ""}`;
      ctx.waitUntil(storePut(env, quickKey, body, Math.max(keepFor + 60, 2700), { kv: false }).catch(() => {}));
    }
    // Bingeing: while this episode plays, the next one is resolved, so the tap after the
    // credits is instant instead of a fresh 12-20 second cold pass. Only from a real
    // viewer's request (never from a warm pass, which would walk a whole season), only
    // when this episode really has a working server, and at most once every two minutes.
    if (!isWarm && type === "tv" && Number(episode) > 0 && payload.working > 0) {
      const nx = Number(episode) + 1;
      if (warmOnce(`next:${type}:${id}:${season}:${nx}:${full ? 1 : 0}`)) {
        ctx.waitUntil(warmPlay(env, ctx, type, id, season, nx, full));
      }
    }
    // The deep pass is NOT started from here any more.
    //
    // It ran inside ctx.waitUntil of this same invocation, which means it spent this
    // invocation's subrequests and this invocation's CPU: the tap paid for the survey.
    // Measured on the live worker 2026-08-22, cold television episodes: four of eight
    // invocations were killed with "Worker exceeded CPU time limit" and answered the app
    // HTTP 503, and seven of eight threw "Too many subrequests by single Worker
    // invocation" while gathering. The app already asks for `full=1` itself, on its own
    // invocation with its own budget, one line after the quick call
    // (PlayerScreen.kt and DetailScreen.kt both do it), so this was duplicated work that
    // cost viewers the answer they were waiting for.
  }

  // Always 200, even with nothing in it. A 404 here becomes IllegalStateException("HTTP
  // 404") in the app's Api.get, which surfaces as "Could not reach MovieHouse" -- an
  // outage message for what is really "no server has this episode". count: 0 says that
  // honestly and lets the app keep its own retry and its own wording.
  return json(payload, 200, { "cache-control": "private, max-age=0, no-store" });
}

/** Three routes for the device to settle between, on three different hosts where that is
 *  possible: racing three URLs on one CDN only measures that CDN twice over. */
function raceList(all, n) {
  const out = [], hosts = new Set();
  const usable = all.filter((s) => s.ok !== false && !s.skipped);
  // Proven here first, then the ones only the edge could not judge, and one host at a
  // time: racing six URLs on one CDN only measures that CDN six times over.
  const tiers = [
    usable.filter((s) => s.ok === true),
    usable.filter((s) => s.ok == null && s.edgeBlind),
    usable.filter((s) => s.ok == null && !s.edgeBlind),
  ];
  for (const tier of tiers) {
    for (const s of tier) {
      const h = hostOf(s.url);
      if (hosts.has(h)) continue;
      hosts.add(h); out.push(s.url);
      if (out.length >= n) return out;
    }
  }
  for (const s of usable) {
    if (out.includes(s.url)) continue;
    out.push(s.url);
    if (out.length >= n) break;
  }
  return out;
}

/**
 * What actually happened on a real device.
 *
 * The edge and a phone are not the same client, so the only way the ranking can learn
 * which hosts a real viewer can reach is to be told. The app posts one small object after
 * every start and every failover, and it feeds the same host memory the edge check does.
 */
async function routeReport(env, request, ctx) {
  let body = null;
  try { body = await request.json(); } catch {}
  if (!body || !body.url) return json({ ok: false, error: "bad_request" }, 400);
  const update = {
    host: hostOf(body.url),
    ok: body.ok === true,
    ttfbMs: Number(body.firstFrameMs || body.ttfbMs || 0) || null,
    kbps: Number(body.kbps || 0) || null,
    reason: String(body.reason || "").slice(0, 40) || null,
  };
  if (ctx) ctx.waitUntil(saveHealth(env, [update])); else await saveHealth(env, [update]);
  return json({ ok: true, host: update.host });
}

/** What the host memory currently believes, so a claim can always be checked. */
async function routeHosts(env) {
  const health = await loadHealth(env);
  const rows = Object.entries(health).map(([host, h]) => ({
    host, checks: h.n, ok: h.ok, rate: h.n ? Math.round((h.ok / h.n) * 100) : null,
    ttfbMs: h.ttfb || null, kbps: h.kbps || null, lastReason: h.why || null,
    lastSeen: h.last ? new Date(h.last).toISOString() : null,
  })).sort((a, b) => (b.rate ?? -1) - (a.rate ?? -1) || b.checks - a.checks);
  return json({ ok: true, hosts: rows, ts: new Date().toISOString() });
}

// ---------- subtitles ----------
// SubDL keys are tried in turn so one running out never takes captions down.
function subdlKeys(env) {
  return [env.SUBDL_API_KEY_1, env.SUBDL_API_KEY_2, env.SUBDL_API_KEY_3, env.SUBDL_API_KEY].filter(Boolean);
}
function wyzieKeys(env) {
  return [env.WYZIE_API_KEY, env.WYZIE_API_KEY_2].filter(Boolean);
}

/**
 * The download URL a client is allowed to see.
 *
 * Two things wrong with handing SubDL's own URL straight through. It carries our
 * `api_key` in the query string, so every user of the app was being given one of our
 * SubDL keys in plain text. And the key is what meters the download: measured
 * 2026-08-22, dl.subdl.com answered 429 `api_download_limit_exceeded` ("Free daily
 * download limit reached (50/day)") to every request that carried it, which is why every
 * caption in the app was a 12 byte error page. The same files, requested without the key,
 * came back 200 with a real 51 KB archive: 40 of 42 tried across 14 titles, against 6 of
 * 42 with it. The key belongs on the search API, not on the file.
 */
function publicSubtitleSrc(raw) {
  let u = String(raw || "");
  u = u.replace(/([?&])api_key=[^&]*(&|$)/gi, (m, pre, post) => (post === "&" ? pre : ""));
  return u.replace(/[?&]$/, "");
}

/** SubDL hands back a site-relative path; everything else is already absolute. */
function absoluteSubtitleSrc(u) {
  const s = String(u || "");
  return s.startsWith("http") ? s : "https://dl.subdl.com" + s;
}

async function routeSubtitles(env, url, type, id) {
  const season = url.searchParams.get("season");
  const episode = url.searchParams.get("episode");
  const langs = url.searchParams.get("langs") || "EN,BN,HI,TA,TE,AR,ES,FR";
  const out = [];
  const seen = new Set();

  for (const key of subdlKeys(env)) {
    try {
      const u = new URL("https://api.subdl.com/api/v1/subtitles");
      u.searchParams.set("api_key", key);
      u.searchParams.set("tmdb_id", String(id));
      u.searchParams.set("languages", langs);
      u.searchParams.set("subs_per_page", "30");
      if (type === "tv") {
        u.searchParams.set("season_number", String(season || 1));
        u.searchParams.set("episode_number", String(episode || 1));
      }
      const r = await fetch(u.toString(), { signal: AbortSignal.timeout(7000) });
      if (r.status === 429 || r.status === 401 || r.status === 403) continue;
      if (!r.ok) continue;
      const b = await r.json();
      for (const s of b.subtitles || []) {
        if (!s.url || seen.has(s.url)) continue;
        seen.add(s.url);
        out.push({
          language: s.lang || s.language || "Unknown",
          label: s.release_name || s.name || s.lang || "Subtitle",
          hearingImpaired: !!s.hi,
          url: new URL(url.toString()).origin + "/v1/subtitle.vtt?src=" + encodeURIComponent(publicSubtitleSrc(s.url)),
          // Where the file really lives. Cloudflare's datacentre is refused by some
          // caption hosts exactly as it is by some video CDNs: measured 2026-08-22,
          // dl.opensubtitles.org answers a phone 200 with a 44 KB SRT and answers this
          // Worker with nothing at all. So the phone is told where to go and can fetch
          // and convert it itself when our proxy comes back empty handed.
          src: absoluteSubtitleSrc(publicSubtitleSrc(s.url)),
        });
      }
      if (out.length) break;
    } catch {}
  }

  for (const key of wyzieKeys(env)) {
    if (out.length) break;
    try {
      const u = new URL("https://sub.wyzie.ru/search");
      u.searchParams.set("id", String(id));
      u.searchParams.set("key", key);
      if (type === "tv") { u.searchParams.set("season", String(season || 1)); u.searchParams.set("episode", String(episode || 1)); }
      const r = await fetch(u.toString(), { signal: AbortSignal.timeout(7000), redirect: "follow" });
      if (!r.ok) continue;
      const b = await r.json();
      for (const s of Array.isArray(b) ? b : []) {
        if (!s.url || seen.has(s.url)) continue;
        seen.add(s.url);
        out.push({
          language: s.display || s.language || "Unknown",
          label: s.display || s.language || "Subtitle",
          hearingImpaired: !!s.isHearingImpaired,
          url: new URL(url.toString()).origin + "/v1/subtitle.vtt?src=" + encodeURIComponent(publicSubtitleSrc(s.url)),
          src: absoluteSubtitleSrc(publicSubtitleSrc(s.url)),
        });
      }
    } catch {}
  }

  return json({ type, id, count: out.length, subtitles: out.slice(0, 40) }, 200,
    { "cache-control": "public, max-age=3600" });
}

/** Minimal ZIP reader: finds the first subtitle entry and inflates it in the Worker. */
async function firstSubtitleFromZip(buf) {
  const dv = new DataView(buf);
  const bytes = new Uint8Array(buf);
  let off = 0;
  while (off + 30 <= bytes.length) {
    if (dv.getUint32(off, true) !== 0x04034b50) break;
    const method = dv.getUint16(off + 8, true);
    const compSize = dv.getUint32(off + 18, true);
    const uncompSize = dv.getUint32(off + 22, true);
    const nameLen = dv.getUint16(off + 26, true);
    const extraLen = dv.getUint16(off + 28, true);
    const name = new TextDecoder().decode(bytes.subarray(off + 30, off + 30 + nameLen));
    const dataStart = off + 30 + nameLen + extraLen;
    const data = bytes.subarray(dataStart, dataStart + compSize);
    const isSub = /\.(srt|vtt|ass|ssa)$/i.test(name);
    if (isSub && compSize > 0) {
      if (method === 0) return { name, text: decodeSubtitle(data) };
      if (method === 8) {
        const ds = new DecompressionStream("deflate-raw");
        const stream = new Blob([data]).stream().pipeThrough(ds);
        const buf2 = new Uint8Array(await new Response(stream).arrayBuffer());
        return { name, text: decodeSubtitle(buf2) };
      }
    }
    off = dataStart + compSize;
    if (compSize === 0 && uncompSize === 0) break;
  }
  return null;
}

/**
 * Subtitle files in the wild are rarely UTF-8. Try it strictly first, then the legacy
 * code pages the common languages actually ship in, so Arabic and Bengali captions read
 * properly instead of turning into question marks.
 */
function decodeSubtitle(bytes) {
  for (const enc of ["utf-8", "windows-1256", "windows-1251", "windows-1252", "iso-8859-1"]) {
    try {
      const t = new TextDecoder(enc, { fatal: true }).decode(bytes);
      if (!t.includes("\uFFFD")) return t;
    } catch {}
  }
  return new TextDecoder("utf-8").decode(bytes);
}

function srtToVtt(srt) {
  const body = srt
    .replace(/\r+/g, "")
    .replace(/^\uFEFF/, "")
    .split("\n")
    .map((line) => {
      const m = line.match(/^(\d{2}:\d{2}:\d{2}),(\d{3})\s*-->\s*(\d{2}:\d{2}:\d{2}),(\d{3})(.*)$/);
      if (m) return `${m[1]}.${m[2]} --> ${m[3]}.${m[4]}${m[5]}`;
      if (/^\d+$/.test(line.trim())) return "";
      return line;
    })
    .join("\n");
  return "WEBVTT\n\n" + body.replace(/\n{3,}/g, "\n\n").trim() + "\n";
}

/**
 * Which hosts this proxy is allowed to fetch from (added 2026-09-09).
 *
 * `/v1/subtitle.vtt` has to stay reachable without the app's User-Agent, because Media3
 * fetches captions with the *stream's* UA, not ours. That left it as a general purpose
 * fetcher: `?src=https://anything/` was fetched on our account and answered through the
 * VTT parser. Measured on 2026-09-09, before this existed, `?src=https://example.com/`
 * came back 422 "subtitle has no cues" — proof the fetch had really happened.
 *
 * Captions only ever come from the two providers routeSubtitles() talks to. Measured the
 * same day: 118 of 118 caption files offered across four titles (including a television
 * episode) were on dl.subdl.com. Wyzie is the never-yet-used fallback, so its own domains
 * are allowed too, and if it should ever serve files from somewhere else the phone still
 * has the direct `src` path (see routeSubtitles) — captions degrade, they do not break.
 */
const SUBTITLE_HOSTS = [
  /(^|\.)subdl\.com$/i,
  /(^|\.)wyzie\.(ru|io)$/i,
  /(^|\.)opensubtitles\.(org|com)$/i,
];

function subtitleHostAllowed(target) {
  try {
    const u = new URL(target);
    if (u.protocol !== "https:" && u.protocol !== "http:") return false;
    return SUBTITLE_HOSTS.some((re) => re.test(u.hostname));
  } catch {
    return false;
  }
}

async function routeSubtitleFile(env, url, ctx, request) {
  const src = url.searchParams.get("src");
  if (!src) return new Response("missing src", { status: 400, headers: cors });
  const bare = publicSubtitleSrc(src);
  const target = bare.startsWith("http") ? bare : "https://dl.subdl.com" + bare;

  // Not a caption host -> this is somebody using us as a proxy, not a viewer turning
  // subtitles on. An ops key still gets through, so we can test any URL ourselves.
  if (!subtitleHostAllowed(target) && !(request && hasOpsKey(request, env, url))) {
    return new Response(JSON.stringify({ error: "forbidden", detail: "subtitle source not allowed" }),
      { status: 403, headers: { ...cors, "content-type": "application/json; charset=utf-8" } });
  }

  // A converted caption is the same for everybody and never changes, so it is worth
  // remembering: the app asks for it the instant the viewer turns subtitles on, and a
  // round trip to SubDL at that moment is a round trip the picture waits for.
  const ck = new Request("https://api.sourovstore.dev/__cache/vtt2?u=" + encodeURIComponent(target));
  const hit = await caches.default.match(ck);
  if (hit) return hit;

  /**
   * Without the key first, with it only as a fallback.
   *
   * Measured 2026-08-22: dl.subdl.com meters on the key, not on the file. Carrying it
   * returned 429 api_download_limit_exceeded on 36 of 42 attempts across 14 titles;
   * dropping it returned a real archive on 40 of 42. Some hosts do want it, so it stays
   * as the second attempt rather than being thrown away.
   */
  const attempts = [target];
  if (src !== bare) {
    const withKey = src.startsWith("http") ? src : "https://dl.subdl.com" + src;
    attempts.push(withKey);
  }

  let r = null;
  for (const a of attempts) {
    try {
      // No `cf: { cacheEverything }` here. dl.subdl.com sits behind Cloudflare too, and
      // asking a Worker to cache-fetch another Cloudflare zone made every request come
      // back HTTP 502 "unavailable upstream" — measured live 2026-08-29: the exact same
      // .zip returned 200 + a valid 51 KB archive to an ordinary client on three tries in
      // a row, and 502 through the Worker every time. A plain fetch, with a Referer the
      // host expects, lets the Worker read it the way a browser does. The converted VTT is
      // still cached by us at the caches.default layer above, so this costs nothing twice.
      const res = await fetch(a, {
        signal: AbortSignal.timeout(12000),
        headers: {
          "user-agent": UA,
          "referer": "https://subdl.com/",
          "accept": "*/*",
        },
        redirect: "follow",
      });
      if (res.ok) { r = res; break; }
    } catch {}
  }
  if (!r) return new Response("subtitle unavailable upstream", { status: 502, headers: cors });

  const ct = r.headers.get("content-type") || "";
  const isZip = /zip/i.test(ct) || /\.zip($|\?)/i.test(target);
  let text;
  try {
    if (isZip) {
      const found = await firstSubtitleFromZip(await r.arrayBuffer());
      if (!found) return new Response("no subtitle inside archive", { status: 415, headers: cors });
      text = found.text;
    } else {
      text = decodeSubtitle(new Uint8Array(await r.arrayBuffer()));
    }
  } catch {
    return new Response("subtitle could not be read", { status: 415, headers: cors });
  }

  const vtt = /^WEBVTT/.test(text.trim()) ? text : srtToVtt(text);
  // A caption with no cues in it is not a caption. Handing the player an empty WEBVTT is
  // how a text track can sit there loading forever instead of failing cleanly.
  if (!vtt.includes("-->")) {
    return new Response("subtitle has no cues", { status: 422, headers: cors });
  }

  const out = new Response(vtt, {
    status: 200,
    headers: {
      ...cors,
      "content-type": "text/vtt; charset=utf-8",
      "cache-control": "public, max-age=604800",
    },
  });
  if (ctx) ctx.waitUntil(caches.default.put(ck, out.clone()));
  return out;
}


/**
 * YouTube's embed refuses to run when it is opened as a page in its own right: it answers
 * "Error 153, video player configuration error" because there is no embedding parent. So
 * MovieHouse serves the parent itself, from our own domain, and puts the iframe inside it.
 * That gives YouTube the origin and referrer it insists on.
 */
function routeTrailer(url) {
  const key = (url.searchParams.get("key") || "").replace(/[^A-Za-z0-9_-]/g, "").slice(0, 20);
  if (!key) return new Response("missing key", { status: 400, headers: cors });
  // Trailers are YouTube ids, so YouTube's own player is the only legitimate way to show
  // them, and it insists on being inside a page with a real origin. That page is served
  // from our own domain.
  //
  // Two things had to change here. The embed was being asked for the fullscreen control,
  // and on Android the player then takes the video into the Fullscreen API, which hands
  // the picture to the host application through onShowCustomView. An app that does not
  // implement that callback keeps the audio and loses the picture, which is exactly what
  // was reported. Fullscreen is now switched off and playback is pinned inline.
  // Second, the player sizes itself when it starts, so if the surface is still zero by
  // zero at that moment it plays with nothing to draw on. The IFrame API is used so the
  // size can be set again on every resize.
  const body = `<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<style>
html,body{margin:0;padding:0;background:#000;height:100%;width:100%;overflow:hidden}
#wrap{position:absolute;inset:0;background:#000}
#yt{position:absolute;inset:0;width:100%;height:100%;border:0}
</style></head>
<body><div id="wrap"><div id="yt"></div></div>
<script>
var player = null, ready = false;
function size() {
  if (!player || !ready) return;
  var w = Math.max(1, window.innerWidth || document.documentElement.clientWidth);
  var h = Math.max(1, window.innerHeight || document.documentElement.clientHeight);
  try { player.setSize(w, h); } catch (e) {}
  var f = document.querySelector('#wrap iframe');
  if (f) { f.style.width = '100%'; f.style.height = '100%'; f.style.position = 'absolute'; f.style.inset = '0'; }
}
function onYouTubeIframeAPIReady() {
  player = new YT.Player('yt', {
    videoId: '${key}',
    host: 'https://www.youtube-nocookie.com',
    playerVars: {
      autoplay: 1, playsinline: 1, modestbranding: 1, rel: 0,
      fs: 0, controls: 1, iv_load_policy: 3, disablekb: 1
    },
    events: {
      onReady: function (e) { ready = true; size(); try { e.target.playVideo(); } catch (x) {} },
      onStateChange: function (e) {
        size();
        // Tell the app the moment the picture is really running, so it can take its
        // artwork down then rather than after a guessed delay.
        if (e && e.data === 1 && window.MovieHouseTrailer && window.MovieHouseTrailer.onPlaying) {
          try { window.MovieHouseTrailer.onPlaying(); } catch (x) {}
        }
      }
    }
  });
}
window.addEventListener('resize', size);
window.addEventListener('orientationchange', function () { setTimeout(size, 120); });
setInterval(size, 1000);
</script>
<script src="https://www.youtube.com/iframe_api"></script>
</body></html>`;
  return new Response(body, {
    status: 200,
    headers: { "content-type": "text/html; charset=utf-8", "cache-control": "public, max-age=3600", ...cors },
  });
}

async function routeHealth() {
  const checks = await Promise.all(RESOLVER_HOSTS.map(async (h) => {
    const t0 = Date.now();
    try {
      const r = await fetch(`${h}/api/redflix-extract?type=movie&tmdb_id=550`, { signal: AbortSignal.timeout(8000) });
      const b = await r.json();
      return { host: h, ok: r.ok && b.found === true, ms: Date.now() - t0 };
    } catch (e) { return { host: h, ok: false, ms: Date.now() - t0 }; }
  }));
  return json({ ok: checks.some((c) => c.ok), hosts: checks, ts: new Date().toISOString() });
}

export default {
  async scheduled(event, env, ctx) {
    ctx.waitUntil(Promise.all([sweepStore(env), gwSweep(env)]));
  },
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const p = url.pathname.replace(/\/+$/, "") || "/";
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
    // THE GATE. See the block next to APP_UA at the top of this file.
    if (!PUBLIC_PATHS.has(p) && !isOurs(request, env, url)) {
      return json({ error: "forbidden", detail: "MovieHouse app only" }, 403);
    }
    const ip = request.headers.get("cf-connecting-ip") || "";
    const ua = request.headers.get("user-agent") || "";
    const trusted = hasOpsKey(request, env, url) || hasWebKey(request, env);
    // THE BLOCK LIST (admin panel → app_config.blocked_ips). Our own tools are never blocked.
    if (ip && !trusted && !PUBLIC_PATHS.has(p) && (await blockedIps(env)).has(ip.toLowerCase())) {
      gwNote("blocked", ip, ua);
      if (ctx) ctx.waitUntil(gwFlush(env));
      return json({ error: "forbidden", detail: "MovieHouse app only" }, 403);
    }
    /**
     * CANARY / honeypot (round 1, 2026-10-13). The real app never sends X-MH-Preview and
     * never calls /v1/_int/preview — both sit in dead, decoy-looking code in the APK. The
     * only way to trip them is to have read the reverse-engineered code and tried the fake
     * path, so a hit is a reverse-engineer at work: block the IP at once (the admin block
     * list) and refuse. Trusted tools and public paths are exempt, so no real user is hit.
     */
    if (!trusted && (request.headers.get("x-mh-preview") || p === "/v1/_int/preview")) {
      gwNote("canary", ip, ua);
      if (ctx) {
        if (ip) ctx.waitUntil(addBlockedIp(env, ip));
        ctx.waitUntil(gwFlush(env));
      }
      return json({ error: "forbidden", detail: "MovieHouse app only" }, 403);
    }
    // THE SECOND GATE: the paths that cost us money want a real account.
    // The web server is ours and asks for sign-in itself before anything that costs money,
    // so it passes this gate like the ops key does.
    let who = "ip:" + ip;
    // "strict" (2026-10-13) = "on" + the MovieBox recipe wants an account too. 1.2.49 sends its token
    // with the recipe; the TV app and 1.2.43 do not, so strict waits until both have updated.
    const recipePath = p === "/v1/mb-recipe" || p === "/v1/mb-adult";
    if ((!AUTH_FREE_PATHS.has(p) || recipePath) && !trusted) {
      const mode = await apiAuthMode(env);
      if (recipePath && mode !== "strict") {
        // as before: open to the app's User-Agent
      } else if (mode !== "off") {
        const h = request.headers.get("authorization") || "";
        const tok = (h.match(/^Bearer\s+([a-f0-9]{64})$/i) || [])[1];
        // The money path (play) always gets a full signature verdict; everything else
        // relies on the 120 s token cache and a free local freshness check.
        const wantSig = p.startsWith("/v1/play/");
        const chk = await hasAccount(request, env, wantSig);
        const okAcct = chk.ok;
        if (okAcct && tok) who = "acct:" + tok.slice(-32).toLowerCase();
        else gwNote(tok ? "bad" : "none", ip, ua);
        /**
         * PER-REQUEST SIGNATURE (round 1, 2026-10-13). Safe by construction:
         *   - sig MISSING: old APKs (1.2.43/1.2.49) and the TV app send none, so a missing
         *     signature is NEVER penalised and NEVER refused — not even in "strict". (Requiring
         *     every client to sign is a later flag, once 1.2.50 is everywhere.)
         *   - sig PRESENT but bad (stale clock = replay, forged MAC, wrong device): only a
         *     tampered/replayed client does this, since a real 1.2.50 always signs correctly.
         *     Refused in "on" and "strict"; only measured in "soft".
         */
        let sigBad = false, sigWhy = "";
        if (okAcct && mode !== "off") {
          const sigHdr = request.headers.get("x-mh-sig") || "";
          if (sigHdr) {
            const ts = Number((sigHdr.split("|")[0]) || 0);
            const fresh = Number.isFinite(ts) && Math.abs(Date.now() - ts) <= 300000;
            if (!fresh) sigWhy = "stale";
            else if (chk.sigChecked && !chk.sigOk) sigWhy = "badmac";
            if (sigWhy) {
              gwNote("sig:" + sigWhy, ip, ua);
              if (mode === "on" || mode === "strict") sigBad = true;
            }
          }
        }
        if (ctx) ctx.waitUntil(gwFlush(env));
        if (!okAcct && (mode === "on" || mode === "strict")) {
          return json({ error: "unauthorized", detail: "Sign in to MovieHouse" }, 401);
        }
        if (sigBad) {
          return json({ error: "unauthorized", detail: "Update MovieHouse to continue" }, 401);
        }
      }
    }
    // THE SPEED LIMIT. See THE THIRD LAYER above. Public paths have their own rules.
    if (!trusted && !PUBLIC_PATHS.has(p) && p !== "/" && p !== "/v1") {
      const cls = rlClass(p);
      if (await overLimit(env, cls, who)) {
        gwNote("limited:" + cls, ip, ua);
        if (ctx) ctx.waitUntil(gwFlush(env));
        return json({ error: "slow_down", detail: "Too many requests, try again in a minute" }, 429, { "retry-after": "60" });
      }
    }
    try {
      if (p === "/" || p === "/v1") return json({ service: "MovieHouse API", version: 5, build: "play-engine-2026-08-22-quota" });
      if (p === "/v1/bee/probe" || p === "/v1/bee/cin") {
        if (env.IS_BEE !== "1" || !env.BEE_KEY || request.headers.get("x-bee-key") !== env.BEE_KEY) {
          return json({ error: "forbidden" }, 403);
        }
        if (request.method !== "POST") return json({ error: "post_only" }, 405);
        const body = await request.json();
        const bq = { max: SUBREQUEST_CAP, used: 0 };
        if (p === "/v1/bee/probe") {
          return json(await checkRouteLocal(body.route, body.cap, body.timeoutMs || 8000, bq));
        }
        const out = await cinemaosGatherLocal(
          body.type, body.id, body.imdb, body.title, body.year, body.season, body.episode,
          AbortSignal.timeout(26000), null, bq, body.scrapers);
        return json(out);
      }
      if (p === "/v1/config") return routeConfig(env);
      if (p === "/v1/mb-recipe") return routeMbRecipe(env, request);
      if (p === "/v1/mb-adult") return routeMbAdult(env, ctx);
      if (p === "/v1/mb-diag") return routeMbDiag(env, request, url, ctx);
      // Which storage backend is actually alive. A quota that runs out is invisible
      // otherwise: reads keep working, writes stop, and the ranking quietly stops learning.
      // ---- /v1/egress/probe (ops key only) --------------------------------------
      // The one honest way to answer "is the box working and is it worth it": ask the
      // same wall twice, once from here and once through the box, and print both.
      if (p === "/v1/egress/probe") {
        if (!hasOpsKey(request, env, url)) return json({ error: "forbidden" }, 403);
        const want = url.searchParams.get("target");
        // Even with the key in hand, this route is not a way into anybody's private
        // network: only http(s), and never a local or link-local address.
        if (want) {
          let bad = "";
          try {
            const t = new URL(want);
            if (t.protocol !== "https:" && t.protocol !== "http:") bad = "scheme";
            const h = t.hostname.toLowerCase();
            if (h === "localhost" || h.endsWith(".localhost") || h === "0.0.0.0" ||
                /^127\./.test(h) || /^10\./.test(h) || /^192\.168\./.test(h) ||
                /^169\.254\./.test(h) || /^172\.(1[6-9]|2\d|3[01])\./.test(h) ||
                h === "[::1]" || h === "::1" || h.endsWith(".internal")) bad = "local address";
          } catch { bad = "not a url"; }
          if (bad) return json({ error: "bad_target", detail: bad }, 400);
        }
        const targets = want ? [want] : [
          "https://new.vidnest.fun/hollymoviehd/movie/550",
          "https://vidfast.vc/",
          "https://hanerix.com/",
          "https://h5-api.aoneroom.com/wefeed-h5api-bff/country-code",
        ];
        const hdrs = { "user-agent": UA, accept: "*/*" };
        const one = async (t) => {
          const shot = async (u, init) => {
            const t0 = Date.now();
            try {
              const r = await fetch(u, { ...init, signal: AbortSignal.timeout(12000) });
              const body = await r.text();
              return { status: r.status, ms: Date.now() - t0, bytes: body.length };
            } catch (e) { return { status: 0, ms: Date.now() - t0, error: String(e && e.name) }; }
          };
          const via = await egressUrl(env, t, hdrs);
          return {
            target: t,
            fromWorker: await shot(t, { headers: hdrs }),
            throughBox: via ? await shot(via, {}) : { skipped: "no EGRESS_URLS/EGRESS_KEY" },
          };
        };
        const results = [];
        for (const t of targets) results.push(await one(t));
        return json({ boxes: egressBases(env), keyed: !!env.EGRESS_KEY, results });
      }

      if (p === "/v1/health") {
        // The world gets a heartbeat. Which resolvers we use, what is switched on and
        // whether the FebBox key is loaded is a map of the system, and that is ours.
        if (!hasOpsKey(request, env, url)) return json({ ok: true });
        return json({
          build: "app-gate-2026-09-09",
          store: await storeStatus(env),
          resolvers: RESOLVER_HOSTS,
          subrequestCap: SUBREQUEST_CAP,
          usePvrplay: env.USE_PVRPLAY !== "0",
          useVidnest: env.USE_VIDNEST === "1" || hasEgress(env),
          useCinemaos: env.USE_CINEMAOS !== "0",
          useFebbox: env.USE_FEBBOX === "1",
          febboxKeyed: !!env.FEBBOX_UI,
          egress: { boxes: egressBases(env).length, keyed: !!env.EGRESS_KEY, on: hasEgress(env) },
        });
      }
      if (p === "/v1/home") return routeHome(env, url, countryOf(request, url), ctx);
      if (p === "/v1/genres") return routeGenres(env);
      if (p === "/v1/artwork") return routeArtwork(env, url);
      if (p === "/v1/tamil") return routeTamil(env, url, ctx);
      if (p.startsWith("/v1/tamil/")) return routeTamilDetail(env, p.slice("/v1/tamil/".length), ctx);
      if (p === "/v1/searches") return routeSearches(env, ctx);
      if (p === "/v1/browse") return routeBrowse(env, url, countryOf(request, url), ctx);
      if (p === "/v1/search") return routeSearch(env, url, countryOf(request, url), ctx);
      // MovieHouse Library (gateway/lib.js): the catalog's second-source titles, ids >= 2,000,000,000.
      // The phone from 1.2.45 also gets the Drive-only titles (it plays an unseekable stream without
      // stalling); older phones and the TV app keep exactly the direct-file catalogue they had.
      const libEnv = libCallerEnv(env, request);
      if (p === "/v1/lib/search") return routeLibSearch(libEnv, url);
      if (p === "/v1/lib/new") return routeLibNew(libEnv, url);
      if (p === "/v1/lib/match") return routeLibMatch(libEnv, url);
      if (p === "/v1/lib/ott") return routeLibOtt(libEnv, url);
      if (p === "/v1/lib/cats") return routeLibCats(libEnv, url);
      if (p === "/v1/lib/browse") return routeLibBrowse(libEnv, url);
      if (p === "/v1/lib/adult") return routeLibAdult(libEnv, url);
      if (p === "/v1/lib/more") return routeLibMore(libEnv, url);
      { const cm = p.match(/^\/v1\/lib\/copy\/([A-Za-z0-9_-]{4,64})$/); if (cm) return routeLibCopy(libEnv, cm[1], ctx); }
      if (p === "/v1/health") return routeHealth();
      if (p === "/v1/hosts") return routeHosts(env);
      if (p === "/v1/report" && request.method === "POST") return routeReport(env, request, ctx);
      if (p === "/v1/clips/reactions") return routeClipReactions(env, url);
      if (p === "/v1/clips/react" && request.method === "POST") return routeClipReact(env, request);
      if (p === "/v1/requests/top") return routeTopRequests(env, url);
      if (p === "/v1/requests") return routeTitleRequests(env, url);
      if (p === "/v1/request" && request.method === "POST") return routeTitleRequest(env, request);
      let m = p.match(/^\/v1\/row\/([a-z0-9_]+)$/);
      if (m) return routeRow(env, url, m[1], countryOf(request, url), ctx);
      m = p.match(/^\/v1\/title\/(movie|tv)\/(\d+)$/);
      if (m && isLibId(m[2])) return routeLibTitle(libEnv, m[1], m[2], ctx);
      if (m) return routeTitle(env, m[1], m[2], countryOf(request, url), ctx);
      m = p.match(/^\/v1\/season\/(\d+)\/(\d+)$/);
      if (m && isLibId(m[1])) return routeLibSeason(libEnv, m[1], m[2]);
      if (m) return routeSeason(env, m[1], m[2], ctx);
      m = p.match(/^\/v1\/person\/(\d+)$/);
      if (m) return routePerson(env, m[1]);
      m = p.match(/^\/v1\/play\/(movie|tv)\/(\d+)$/);
      if (m && isLibId(m[2])) return routeLibPlay(libEnv, url, m[1], m[2], ctx);
      if (m) {
        try {
          return await routePlay(env, url, m[1], m[2], ctx, countryOf(request, url));
        } catch (e) {
          // The stack names our own functions and resolvers, so it goes to us only.
          // With the ops key it is unchanged; without it, the caller gets the verdict.
          if (hasOpsKey(request, env, url)) {
            return json({ error: "play_failed", name: String(e && e.name), detail: String(e && e.message).slice(0, 300), stack: String(e && e.stack).slice(0, 900) }, 500);
          }
          return json({ error: "play_failed" }, 500);
        }
      }
      m = p.match(/^\/v1\/subtitles\/(movie|tv)\/(\d+)$/);
      if (m && isLibId(m[2])) return routeLibSubtitles(env, url, m[1], m[2], (src) => new URL(url.toString()).origin + "/v1/subtitle.vtt?src=" + encodeURIComponent(publicSubtitleSrc(src)));
      if (m) return routeSubtitles(env, url, m[1], m[2]);
      if (p === "/v1/subtitle.vtt") return routeSubtitleFile(env, url, ctx, request);
      if (p === "/v1/trailer") return routeTrailer(url);
      if (p === "/mbtest") return new Response(MBTEST_HTML, {
        headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store" },
      });
      if (p.startsWith("/v1/admin")) return json({ error: "not_found" }, 404);
      return json({ error: "not_found", path: p }, 404);
    } catch (e) {
      return json({ error: "upstream_error", detail: String(e).slice(0, 200) }, 502);
    }
  },
};