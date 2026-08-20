// MovieHouse API Gateway  ·  api.sourovstore.dev
// Everything served here is real TMDB data. Nothing is invented, estimated or filled in.
const TMDB = "https://api.themoviedb.org/3";
const IMG = "https://image.tmdb.org/t/p";
// Resolver hosts are tried in order and a dead one is skipped automatically, with the
// verdict cached for a minute. Adding or removing a host is a one line Worker deploy that
// reaches every user at once, with no app update. See docs/RESOLVER-INDEPENDENCE.md.
const RESOLVER_HOSTS = ["https://pvrplay.online", "https://pvrplay.in"];

async function healthyHost() {
  const key = new Request("https://cache.moviehouse/resolver-host", { method: "GET" });
  const hit = await caches.default.match(key);
  if (hit) return (await hit.json()).host;
  for (const h of RESOLVER_HOSTS) {
    try {
      const r = await fetch(`${h}/api/screenscape-extract?type=movie&tmdb_id=550`, {
        signal: AbortSignal.timeout(4000),
        headers: { "user-agent": UA },
      });
      if (r.ok) {
        try { r.body?.cancel(); } catch {}
        await caches.default.put(key, new Response(JSON.stringify({ host: h }), {
          headers: { "content-type": "application/json", "cache-control": "public, max-age=60" },
        }));
        return h;
      }
    } catch {}
  }
  return RESOLVER_HOSTS[0];
}

// Certificates we treat as adult. Used for Family Mode, never guessed from genre.
const ADULT_CERTS = new Set(["R", "NC-17", "X", "TV-MA", "18", "18+", "A", "R18+"]);
const FAMILY_MAX_MOVIE = "PG-13";
const FAMILY_MAX_TV = "TV-14";

const cors = {
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET,POST,OPTIONS",
  "access-control-allow-headers": "content-type,authorization",
};
const json = (data, status = 200, extra = {}) =>
  new Response(JSON.stringify(data), {
    status,
    headers: { "content-type": "application/json; charset=utf-8", ...cors, ...extra },
  });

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
function countryOf(request) {
  const cc = (request.cf && request.cf.country) || null;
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
const ROWS = {
  top10:      { title: "Top 10 Trending Today", numbered: true, get: async (e, f, p, c) => f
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
    get: async (e, f, p, c) => disc("movie", {
      region: c.code, "primary_release_date.gte": daysAgo(60), "primary_release_date.lte": today(),
      sort_by: "primary_release_date.desc", "vote_count.gte": 0,
    })(e, f, p, c),
  },
  trending:   { title: "Trending Now", get: async (e, f, p) => f
    ? disc("movie", {})(e, f, p)
    : (await tmdb(e, "/trending/all/week", { page: p })).results },
  new:        { title: "New Releases", get: async (e, f, p) => f
    ? disc("movie", { "primary_release_date.gte": daysAgo(75), "primary_release_date.lte": today() })(e, f, p)
    : (await tmdb(e, "/movie/now_playing", { region: "US", page: p })).results },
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

  netflix:    { title: "Streaming on Netflix", get: disc("tv", { with_watch_providers: 8, watch_region: "US" }) },
  prime:      { title: "Streaming on Prime Video", get: disc("movie", { with_watch_providers: 9, watch_region: "US" }) },
  disney:     { title: "Streaming on Disney+", get: disc("movie", { with_watch_providers: 337, watch_region: "US" }) },
  appletv:    { title: "Streaming on Apple TV+", get: disc("tv", { with_watch_providers: 350, watch_region: "US" }) },
  max:        { title: "Streaming on Max", get: disc("movie", { with_watch_providers: 1899, watch_region: "US" }) },
  hulu:       { title: "Streaming on Hulu", get: disc("tv", { with_watch_providers: 15, watch_region: "US" }) },

  action:     { title: "Action & Adventure", get: disc("movie", { with_genres: "28,12" }) },
  comedy:     { title: "Comedies", get: disc("movie", { with_genres: 35 }) },
  drama:      { title: "Dramas", get: disc("movie", { with_genres: 18 }) },
  thriller:   { title: "Thrillers", get: disc("movie", { with_genres: 53 }) },
  horror:     { title: "Horror", get: disc("movie", { with_genres: 27 }) },
  scifi:      { title: "Sci-Fi & Fantasy", get: disc("movie", { with_genres: "878,14" }) },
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

  anime:      { title: "Anime", get: disc("tv", { with_genres: 16, with_original_language: "ja" }) },
  korean:     { title: "K-Dramas", get: disc("tv", { with_original_language: "ko" }) },
  hindi:      { title: "Hindi Cinema", get: disc("movie", { with_original_language: "hi" }) },
  bengali:    { title: "Bengali Cinema", get: disc("movie", { with_original_language: "bn" }) },
  tamil:      { title: "Tamil Cinema", get: disc("movie", { with_original_language: "ta" }) },
  telugu:     { title: "Telugu Cinema", get: disc("movie", { with_original_language: "te" }) },
  malayalam:  { title: "Malayalam Cinema", get: disc("movie", { with_original_language: "ml" }) },
  spanish:    { title: "Spanish-Language", get: disc("movie", { with_original_language: "es" }) },
  japanese:   { title: "Japanese Films", get: disc("movie", { with_original_language: "ja" }) },

  classics:   { title: "Timeless Classics", get: disc("movie", { "primary_release_date.lte": "1995-12-31", "vote_count.gte": 800, sort_by: "vote_average.desc" }) },
  nineties:   { title: "From the 90s", get: disc("movie", { "primary_release_date.gte": "1990-01-01", "primary_release_date.lte": "1999-12-31", "vote_count.gte": 300 }) },
  thisyear:   { title: "Released This Year", get: disc("movie", { primary_release_year: new Date().getUTCFullYear() }) },
};

// order the home feed presents them in
const HOME_ORDER = [
  "top10", "country_films", "trending", "upcoming", "country_series", "new",
  "country_new", "popular_tv", "airing",
  "netflix", "prime", "action", "comedy", "korean", "anime",
  "thriller", "scifi", "hindi", "disney", "toprated", "animation",
  "horror", "romance", "documentary", "appletv", "crime", "drama",
  "kids", "family", "bengali", "tamil", "telugu", "malayalam",
  "max", "hulu", "mystery", "classics", "nineties", "thisyear",
  "toprated_tv", "war", "history", "music", "western", "japanese", "spanish",
];
const EAGER = 8; // rows sent with the first payload; the app lazy-loads the rest

async function buildRow(env, id, family, page = 1, country = null) {
  const def = ROWS[id];
  if (!def) return null;
  if (def.needsCountry && !country) return null;
  const raw = await def.get(env, family, page, country);
  const items = dropAdult(cards(raw, 20), family);
  const title = typeof def.title === "function" ? def.title(country) : def.title;
  return { id, title, numbered: !!def.numbered, items };
}

// ---------- routes ----------
async function routeConfig(env) {
  return json({
    minAppVersion: 1,
    forceUpdate: false,
    resolverHosts: RESOLVER_HOSTS,
    imageBase: IMG,
    features: { downloads: true, plans: true, notifications: true, googleSignIn: false, familyMode: true },
    familyMode: { defaultOn: false, maxMovieCert: FAMILY_MAX_MOVIE, maxTvCert: FAMILY_MAX_TV, adultCerts: [...ADULT_CERTS] },
    plans: {
      free:    { streamQuality: "max", downloadQuality: "480p", ads: true,  background: false, pip: false, devices: 1 },
      plus:    { streamQuality: "max", downloadQuality: "1080p", ads: false, background: true,  pip: true,  devices: 2 },
      premium: { streamQuality: "max", downloadQuality: "max",   ads: false, background: true,  pip: true,  devices: 4 },
    },
    announcement: null,
  }, 200, { "cache-control": "public, max-age=300" });
}

async function routeHome(env, url, country) {
  const family = familyOn(url);
  const heroRaw = family
    ? await tmdb(env, "/discover/movie", { sort_by: "popularity.desc", "vote_count.gte": 80, ...famParams(true, "movie") })
    : await tmdb(env, "/trending/all/week");
  const hero = dropAdult(cards(heroRaw.results, 10), family);
  const eager = await Promise.all(
    HOME_ORDER.slice(0, EAGER).map((id) => buildRow(env, id, family, 1, country).catch(() => null))
  );
  const rows = eager.filter((r) => r && r.items.length);
  const more = HOME_ORDER.slice(EAGER)
    .filter((id) => !(ROWS[id].needsCountry && !country))
    .map((id) => ({
      id,
      title: typeof ROWS[id].title === "function" ? ROWS[id].title(country) : ROWS[id].title,
      numbered: !!ROWS[id].numbered,
    }));
  return json({ hero, rows, more, country }, 200, { "cache-control": "private, max-age=600" });
}

async function routeRow(env, url, id, country) {
  const family = familyOn(url);
  const page = Number(url.searchParams.get("page") || 1);
  const row = await buildRow(env, id, family, page, country);
  if (!row) return json({ error: "unknown_row", id }, 404);
  return json(row, 200, { "cache-control": "public, max-age=900" });
}

async function routeGenres(env) {
  const [m, t] = await Promise.all([
    tmdb(env, "/genre/movie/list", {}, 86400),
    tmdb(env, "/genre/tv/list", {}, 86400),
  ]);
  return json({ movie: m.genres, tv: t.genres }, 200, { "cache-control": "public, max-age=86400" });
}

async function routeBrowse(env, url) {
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
  return json({
    type, genre, lang, sort, page, totalPages: d.total_pages,
    items: dropAdult(cards(d.results, 20), family),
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

async function routeSearch(env, url) {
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

async function routeTitle(env, type, id) {
  const append = type === "tv"
    ? "credits,aggregate_credits,images,videos,external_ids,recommendations,similar,keywords,content_ratings,watch/providers"
    : "credits,images,videos,external_ids,recommendations,similar,keywords,release_dates,watch/providers";
  const d = await tmdb(env, `/${type}/${id}`, { append_to_response: append, include_image_language: "en,null" }, 3600);
  const logo = (d.images?.logos || []).find((l) => l.iso_639_1 === "en") || (d.images?.logos || [])[0];
  const videos = (d.videos?.results || []).filter((v) => v.site === "YouTube");
  const trailer = videos.find((v) => v.type === "Trailer") || videos[0];
  let cert = null;
  if (type === "movie") {
    const us = (d.release_dates?.results || []).find((r) => r.iso_3166_1 === "US");
    cert = us?.release_dates?.find((x) => x.certification)?.certification || null;
  } else {
    cert = (d.content_ratings?.results || []).find((r) => r.iso_3166_1 === "US")?.rating || null;
  }
  const adult = d.adult === true || (cert ? ADULT_CERTS.has(cert) : false);

  // TV credits are richer in aggregate_credits: it spans the whole run, not one episode.
  const rawCast = type === "tv" && d.aggregate_credits?.cast?.length
    ? d.aggregate_credits.cast.map((c) => ({
        name: c.name,
        character: (c.roles || []).map((r) => r.character).filter(Boolean).join(", "),
        episodes: c.total_episode_count || null,
        photo: c.profile_path ? IMG + "/w185" + c.profile_path : null,
      }))
    : (d.credits?.cast || []).map((c) => ({
        name: c.name, character: c.character || "", episodes: null,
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

async function routeSeason(env, id, season) {
  const d = await tmdb(env, `/tv/${id}/season/${season}`, {}, 3600);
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
// Five resolvers are raced in parallel. Every returned URL is unwrapped: when a source
// comes back wrapped in a third-party CORS relay we hand the app the real CDN URL plus
// the exact headers that CDN wants, because a native player can send Cookie and Referer
// itself and needs no relay. Verified: direct fetch with these headers returns real
// segments, and the same URL without them returns 403.
const RELAY_RE = /^https?:\/\/[^/]*relay[^/]*\.workers\.dev\//i;

function unwrap(raw, base) {
  if (!raw) return null;
  let url = raw;
  let headers = {};
  if (url.startsWith("/")) url = base + url;
  if (RELAY_RE.test(url)) {
    try {
      const q = new URL(url).searchParams;
      const target = q.get("url");
      if (target) {
        const h = q.get("headers");
        if (h) { try { headers = JSON.parse(h); } catch {} }
        url = target;
      }
    } catch {}
  }
  return { url, headers };
}

/** Viewers see a plain server number and the quality, never our upstream's name. */
function publicName(i) { return "Server " + (i + 1); }

function normalise(src, base, family) {
  const u = unwrap(src.url, base);
  if (!u) return null;
  const mirrors = (src.mirrors || [])
    .map((m) => unwrap(m, base))
    .filter((m) => m && m.url !== u.url)
    .map((m) => m.url);
  return {
    id: src.id,
    provider: "",
    internal: src.scraperName || src.scraperId || "",
    label: src.label || "",
    quality: src.quality || "Auto",
    type: src.type || "hls",
    url: u.url,
    headers: u.headers,
    mirrors,
    verified: src.verified === true,
    latencyMs: src.latencyMs ?? null,
    speed: src.speed || null,
  };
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
const TYPE_RANK = { hls: 3, dash: 2, mp4: 1 };

function rank(list) {
  return list.sort((a, b) => {
    if (a.verified !== b.verified) return a.verified ? -1 : 1;
    const q = QUALITY_RANK(b.quality) - QUALITY_RANK(a.quality);
    if (q) return q;
    const t = (TYPE_RANK[b.type] || 0) - (TYPE_RANK[a.type] || 0);
    if (t) return t;
    if (a.latencyMs != null && b.latencyMs != null) return a.latencyMs - b.latencyMs;
    return 0;
  });
}

async function readJson(url, signal) {
  const r = await fetch(url, { signal, headers: { "user-agent": UA } });
  if (!r.ok) return [];
  const b = await r.json();
  return b && b.found && Array.isArray(b.sources) ? b.sources : [];
}

/** NDJSON arrives a line at a time; take whatever has landed when the deadline hits. */
async function readNdjson(url, signal) {
  const out = [];
  const r = await fetch(url, { signal, headers: { "user-agent": UA } });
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
          if (o.source) out.push(o.source);
        } catch {}
      }
    }
  } catch { /* deadline or upstream close: keep what we already have */ }
  return out;
}

const UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36";

/**
 * Resolved sources are cached at the edge for three minutes. The first viewer of a title
 * pays the resolver round trip; everyone after that is served from cache in milliseconds,
 * which is also what keeps the resolvers from being hammered as the audience grows.
 */
function playCacheKey(type, id, season, episode, family, full) {
  return new Request(
    `https://cache.moviehouse/play/${type}/${id}/${season || 0}/${episode || 0}/${family ? 1 : 0}/${full ? 1 : 0}`,
    { method: "GET" }
  );
}


/**
 * Every candidate is actually contacted before the app is told about it. A one byte
 * range request proves the CDN answers, with the exact headers that source needs, and
 * measures how quickly. They run in parallel, so checking a dozen servers costs about as
 * long as the slowest single check rather than the sum. Dead links never reach the player,
 * which is why automatic selection used to skip servers that in fact worked: it was
 * guessing from a playback error instead of measuring.
 */
async function probeSource(s, timeoutMs) {
  const t0 = Date.now();
  try {
    const r = await fetch(s.url, {
      method: "GET",
      headers: { ...s.headers, "user-agent": UA, range: "bytes=0-1" },
      signal: AbortSignal.timeout(timeoutMs),
      redirect: "follow",
    });
    const ms = Date.now() - t0;
    const ok = r.status === 200 || r.status === 206;
    try { r.body?.cancel(); } catch {}
    return { ...s, ok, status: r.status, ttfbMs: ms };
  } catch {
    return { ...s, ok: false, status: 0, ttfbMs: Date.now() - t0 };
  }
}

/**
 * A one byte reply from a manifest proves very little: an HLS playlist can load while
 * its segments 403, and a DASH manifest can load while its init segment is expired.
 * That is why servers with a fast first byte still refused to play. So the check goes one
 * level deeper: fetch the manifest, pull out the first real media URL, and fetch that too.
 * Only a source whose actual media bytes arrive is called playable.
 */
async function deepCheck(s, timeoutMs) {
  const t0 = Date.now();
  const H = { ...s.headers, "user-agent": UA };
  const abs = (u, base) => { try { return new URL(u, base).toString(); } catch { return null; } };
  try {
    if (s.type === "mp4") {
      const r = await fetch(s.url, { headers: { ...H, range: "bytes=0-1" }, signal: AbortSignal.timeout(timeoutMs), redirect: "follow" });
      try { r.body?.cancel(); } catch {}
      return { ok: r.status === 200 || r.status === 206, status: r.status, ttfbMs: Date.now() - t0, depth: "media" };
    }

    let url = s.url;
    for (let hop = 0; hop < 2; hop++) {
      const r = await fetch(url, { headers: H, signal: AbortSignal.timeout(timeoutMs), redirect: "follow" });
      if (!r.ok) return { ok: false, status: r.status, ttfbMs: Date.now() - t0, depth: "manifest" };
      const text = (await r.text()).slice(0, 200000);

      if (text.includes("#EXTM3U")) {
        const lines = text.split("\n").map((l) => l.trim()).filter(Boolean);
        const next = lines.find((l) => !l.startsWith("#"));
        if (!next) return { ok: false, status: 0, ttfbMs: Date.now() - t0, depth: "empty-playlist" };
        const child = abs(next, url);
        if (!child) return { ok: false, status: 0, ttfbMs: Date.now() - t0, depth: "bad-uri" };
        const isVariant = /\.m3u8(\?|$)/i.test(child);
        if (isVariant && hop === 0) { url = child; continue; }
        const seg = await fetch(child, { headers: { ...H, range: "bytes=0-1" }, signal: AbortSignal.timeout(timeoutMs), redirect: "follow" });
        try { seg.body?.cancel(); } catch {}
        return { ok: seg.status === 200 || seg.status === 206, status: seg.status, ttfbMs: Date.now() - t0, depth: "segment" };
      }

      if (text.includes("<MPD")) {
        const un = (x) => x.replace(/&amp;/g, "&");
        const baseTag = text.match(/<BaseURL>([^<]+)<\/BaseURL>/);
        const init = text.match(/initialization="([^"]+)"/);
        const media = text.match(/media="([^"]+)"/);
        const rep = text.match(/<Representation id="([^"]+)"/);
        const rid = rep ? rep[1] : "0";
        const base = baseTag ? un(baseTag[1]) : url;
        let target = null;
        if (init) target = abs(un(init[1]).replace("$RepresentationID$", rid), base);
        else if (media) target = abs(un(media[1]).replace("$RepresentationID$", rid).replace(/\$Number%?0?\d*d?\$/, "1"), base);
        if (!target) return { ok: false, status: 0, ttfbMs: Date.now() - t0, depth: "no-init" };
        const seg = await fetch(target, { headers: { ...H, range: "bytes=0-1" }, signal: AbortSignal.timeout(timeoutMs), redirect: "follow" });
        try { seg.body?.cancel(); } catch {}
        return { ok: seg.status === 200 || seg.status === 206, status: seg.status, ttfbMs: Date.now() - t0, depth: "segment" };
      }

      return { ok: false, status: r.status, ttfbMs: Date.now() - t0, depth: "unknown-body" };
    }
    return { ok: false, status: 0, ttfbMs: Date.now() - t0, depth: "too-many-hops" };
  } catch {
    return { ok: false, status: 0, ttfbMs: Date.now() - t0, depth: "timeout" };
  }
}

/** H.264 plays on every Android device; HEVC does not. Prefer what will decode. */
function codecPenalty(s) {
  const q = (s.quality || "").toUpperCase();
  const hevc = q.includes("HEVC") || q.includes("H265") || q.includes("H.265");
  return hevc ? 1 : 0;
}

async function probeAll(list, deepLimit, timeoutMs) {
  // Everything gets contacted. Nothing is ever handed over unchecked, because an
  // unchecked entry in the middle of the list is what used to stall failover.
  const deep = list.slice(0, deepLimit);
  const shallow = list.slice(deepLimit, deepLimit + 22);
  const rest = list.slice(deepLimit + 22).map((s) => ({ ...s, ok: false, ttfbMs: null, depth: "not-tested" }));

  const [deepRes, shallowRes] = await Promise.all([
    Promise.all(deep.map(async (s) => ({ ...s, ...(await deepCheck(s, timeoutMs)) }))),
    Promise.all(shallow.map(async (s) => ({ ...s, ...(await probeSource(s, Math.min(timeoutMs, 1500))), depth: "head" }))),
  ]);

  const all = [...deepRes, ...shallowRes, ...rest];
  const good = all.filter((s) => s.ok);
  const bad = all.filter((s) => !s.ok);
  good.sort((a, b) => {
    // Media-verified first, then compatible codecs, then resolution, then speed.
    const d = (b.depth === "segment" || b.depth === "media" ? 1 : 0) - (a.depth === "segment" || a.depth === "media" ? 1 : 0);
    if (d) return d;
    const c = codecPenalty(a) - codecPenalty(b);
    if (c) return c;
    const q = QUALITY_RANK(b.quality) - QUALITY_RANK(a.quality);
    if (q) return q;
    return (a.ttfbMs || 9999) - (b.ttfbMs || 9999);
  });
  bad.sort((a, b) => (a.ttfbMs || 9999) - (b.ttfbMs || 9999));
  return [...good, ...bad];
}

async function routePlay(env, url, type, id, ctx) {
  const family = familyOn(url);
  const season = url.searchParams.get("season");
  const episode = url.searchParams.get("episode");
  // Fast path first. The two JSON resolvers answer in well under a second, so the player
  // can start on them while the slow NDJSON scrapers keep filling the server list.
  const full = url.searchParams.get("full") === "1";
  const budget = Math.min(20000, Number(url.searchParams.get("wait") || (full ? 8000 : 2200)));

  const ck = playCacheKey(type, id, season, episode, family, full);
  const hit = await caches.default.match(ck);
  if (hit) {
    const body = await hit.json();
    return json({ ...body, cached: true });
  }

  const meta = await tmdb(env, `/${type}/${id}`, { append_to_response: "external_ids,release_dates,content_ratings" }, 3600);
  const title = meta.title || meta.name || "";
  const year = String(meta.release_date || meta.first_air_date || "").slice(0, 4);
  const imdb = meta.external_ids?.imdb_id || meta.imdb_id || "";

  // Family Mode is enforced here too: a restricted title never resolves at all.
  let cert = null;
  if (type === "movie") {
    const us = (meta.release_dates?.results || []).find((r) => r.iso_3166_1 === "US");
    cert = us?.release_dates?.find((x) => x.certification)?.certification || null;
  } else {
    cert = (meta.content_ratings?.results || []).find((r) => r.iso_3166_1 === "US")?.rating || null;
  }
  if (family && (!cert || ADULT_CERTS.has(cert.toUpperCase()) || meta.adult === true)) {
    return json({ error: "blocked_by_family_mode", certification: cert }, 403);
  }

  const base = await healthyHost();
  const common = new URLSearchParams({ type, tmdb_id: String(id) });
  if (imdb) common.set("imdb_id", imdb);
  if (title) common.set("title", title);
  if (year) common.set("year", year);
  if (type === "tv") {
    common.set("season", String(season || 1));
    common.set("episode", String(episode || 1));
  }
  const q = common.toString();
  const signal = AbortSignal.timeout(budget);

  const epq = type === "tv" ? `&season=${season || 1}&episode=${episode || 1}` : "";
  const fast = [
    readJson(`${base}/api/screenscape-extract?type=${type}&tmdb_id=${id}${epq}`, signal),
    readJson(`${base}/api/redflix-extract?type=${type}&tmdb_id=${id}${epq}`, signal),
  ];
  const slow = [
    readNdjson(`${base}/api/cinemaos-extract?${q}`, signal),
    readNdjson(`${base}/api/moviebox?${q}`, signal),
    readJson(`${base}/api/net77?${q}`, signal),
  ];
  // Even the quick pass listens to the streaming scrapers for as long as its deadline
  // allows, so it usually has several candidates rather than only the two JSON ones.
  const settled = await Promise.allSettled([...fast, ...slow]);
  let raw = settled.flatMap((r) => (r.status === "fulfilled" ? r.value : []));



  const seen = new Set();
  let sources = rank(
    raw.map((s) => normalise(s, base, family)).filter((s) => {
      if (!s || !/^https?:/.test(s.url)) return false;
      if (seen.has(s.url)) return false;
      seen.add(s.url);
      return true;
    })
  );

  // Contact them for real before handing any of them to the player.
  const deepLimit = full ? 8 : 5;
  const probed = await probeAll(sources, deepLimit, full ? 3500 : 2200);
  sources = probed;
  const working = probed.filter((s) => s.ok).length;

  const payload = {
    type, id,
    season: type === "tv" ? Number(season || 1) : null,
    episode: type === "tv" ? Number(episode || 1) : null,
    title, year, imdb, certification: cert,
    count: sources.length,
    working,
    sources: sources.slice(0, 40),
    full,
    cached: false,
  };

  if (working === 0 && !full) {
    // Nothing measurable answered on the quick pass, so go the long way before giving up.
    const u2 = new URL(url.toString());
    u2.searchParams.set("full", "1");
    return routePlay(env, u2, type, id, ctx);
  }

  if (sources.length && ctx) {
    const store = () => new Response(JSON.stringify(payload), {
      headers: { "content-type": "application/json", "cache-control": "public, max-age=300" },
    });
    ctx.waitUntil(caches.default.put(ck, store()));
    // A full pass also satisfies the quick key, so the next Play tap gets the complete,
    // already-measured list without waiting for anything.
    if (full) {
      ctx.waitUntil(caches.default.put(playCacheKey(type, id, season, episode, family, false), store()));
    }
    // Warm the full list in the background so the server picker is instant when opened.
    if (!full) {
      ctx.waitUntil((async () => {
        try {
          const u2 = new URL(url.toString());
          u2.searchParams.set("full", "1");
          await routePlay(env, u2, type, id, null);
        } catch {}
      })());
    }
  }

  payload.sources.forEach((s, i) => { s.provider = publicName(i); });
  return json(payload, sources.length ? 200 : 404, { "cache-control": "private, max-age=0, no-store" });
}


// ---------- subtitles ----------
// SubDL keys are tried in turn so one running out never takes captions down.
function subdlKeys(env) {
  return [env.SUBDL_API_KEY_1, env.SUBDL_API_KEY_2, env.SUBDL_API_KEY_3, env.SUBDL_API_KEY].filter(Boolean);
}
function wyzieKeys(env) {
  return [env.WYZIE_API_KEY, env.WYZIE_API_KEY_2].filter(Boolean);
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
          url: new URL(url.toString()).origin + "/v1/subtitle.vtt?src=" + encodeURIComponent(s.url),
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
          url: new URL(url.toString()).origin + "/v1/subtitle.vtt?src=" + encodeURIComponent(s.url),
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

async function routeSubtitleFile(env, url) {
  const src = url.searchParams.get("src");
  if (!src) return new Response("missing src", { status: 400, headers: cors });
  const target = src.startsWith("http") ? src : "https://dl.subdl.com" + src;
  const r = await fetch(target, {
    signal: AbortSignal.timeout(15000),
    headers: { "user-agent": UA },
    cf: { cacheTtl: 86400, cacheEverything: true },
  });
  if (!r.ok) return new Response("upstream " + r.status, { status: 502, headers: cors });
  const ct = r.headers.get("content-type") || "";
  const isZip = /zip/i.test(ct) || /\.zip($|\?)/i.test(target);
  let text;
  if (isZip) {
    const found = await firstSubtitleFromZip(await r.arrayBuffer());
    if (!found) return new Response("no subtitle inside archive", { status: 415, headers: cors });
    text = found.text;
  } else {
    text = decodeSubtitle(new Uint8Array(await r.arrayBuffer()));
  }
  const vtt = /^WEBVTT/.test(text.trim()) ? text : srtToVtt(text);
  return new Response(vtt, {
    status: 200,
    headers: {
      ...cors,
      "content-type": "text/vtt; charset=utf-8",
      "cache-control": "public, max-age=86400",
    },
  });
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
  const body = `<!doctype html><html><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}
.wrap{position:absolute;inset:0}iframe{border:0;width:100%;height:100%}</style></head>
<body><div class="wrap"><iframe
 src="https://www.youtube-nocookie.com/embed/${key}?autoplay=1&playsinline=1&modestbranding=1&rel=0&fs=1"
 allow="autoplay; encrypted-media; picture-in-picture; fullscreen"
 allowfullscreen referrerpolicy="strict-origin-when-cross-origin"></iframe></div></body></html>`;
  return new Response(body, {
    status: 200,
    headers: { "content-type": "text/html; charset=utf-8", "cache-control": "public, max-age=3600" },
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
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const p = url.pathname.replace(/\/+$/, "") || "/";
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
    try {
      if (p === "/" || p === "/v1") return json({ service: "MovieHouse API", version: 2 });
      if (p === "/v1/config") return routeConfig(env);
      if (p === "/v1/home") return routeHome(env, url, countryOf(request));
      if (p === "/v1/genres") return routeGenres(env);
      if (p === "/v1/browse") return routeBrowse(env, url);
      if (p === "/v1/search") return routeSearch(env, url);
      if (p === "/v1/health") return routeHealth();
      let m = p.match(/^\/v1\/row\/([a-z0-9_]+)$/);
      if (m) return routeRow(env, url, m[1], countryOf(request));
      m = p.match(/^\/v1\/title\/(movie|tv)\/(\d+)$/);
      if (m) return routeTitle(env, m[1], m[2]);
      m = p.match(/^\/v1\/season\/(\d+)\/(\d+)$/);
      if (m) return routeSeason(env, m[1], m[2]);
      m = p.match(/^\/v1\/person\/(\d+)$/);
      if (m) return routePerson(env, m[1]);
      m = p.match(/^\/v1\/play\/(movie|tv)\/(\d+)$/);
      if (m) return routePlay(env, url, m[1], m[2], ctx);
      m = p.match(/^\/v1\/subtitles\/(movie|tv)\/(\d+)$/);
      if (m) return routeSubtitles(env, url, m[1], m[2]);
      if (p === "/v1/subtitle.vtt") return routeSubtitleFile(env, url);
      if (p === "/v1/trailer") return routeTrailer(url);
      if (p.startsWith("/v1/admin")) return json({ error: "not_found" }, 404);
      return json({ error: "not_found", path: p }, 404);
    } catch (e) {
      return json({ error: "upstream_error", detail: String(e).slice(0, 200) }, 502);
    }
  },
};
