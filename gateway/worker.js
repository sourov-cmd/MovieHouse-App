// MovieHouse API Gateway  ·  api.sourovstore.dev
const TMDB = "https://api.themoviedb.org/3";
const IMG = "https://image.tmdb.org/t/p";
const RESOLVER_HOSTS = ["https://pvrplay.online", "https://pvrplay.in"];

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

function card(x) {
  if (!x || (!x.poster_path && !x.backdrop_path)) return null;
  return {
    id: x.id,
    type: typeOf(x),
    title: x.title || x.name || "Untitled",
    year: yearOf(x),
    poster: x.poster_path ? IMG + "/w342" + x.poster_path : null,
    posterHi: x.poster_path ? IMG + "/w500" + x.poster_path : null,
    backdrop: x.backdrop_path ? IMG + "/w780" + x.backdrop_path : null,
    rating: x.vote_average ? Math.round(x.vote_average * 10) : null,
    overview: x.overview || null,
  };
}
const cards = (arr, n = 20) => (arr || []).map(card).filter(Boolean).slice(0, n);

// ---------- routes ----------
async function routeConfig(env) {
  return json({
    minAppVersion: 1,
    forceUpdate: false,
    resolverHosts: RESOLVER_HOSTS,
    imageBase: IMG,
    features: { downloads: true, plans: true, notifications: true, googleSignIn: false },
    plans: {
      free:    { streamQuality: "max", downloadQuality: "480p", ads: true,  background: false, pip: false, devices: 1 },
      plus:    { streamQuality: "max", downloadQuality: "1080p", ads: false, background: true,  pip: true,  devices: 2 },
      premium: { streamQuality: "max", downloadQuality: "max",   ads: false, background: true,  pip: true,  devices: 4 },
    },
    announcement: null,
  }, 200, { "cache-control": "public, max-age=300" });
}

async function routeHome(env) {
  const [trending, nowPlaying, topDay, popTv, netflix, prime, disney] = await Promise.all([
    tmdb(env, "/trending/all/week"),
    tmdb(env, "/movie/now_playing", { region: "US" }),
    tmdb(env, "/trending/movie/day"),
    tmdb(env, "/tv/popular"),
    tmdb(env, "/discover/tv", { with_watch_providers: 8, watch_region: "US", sort_by: "popularity.desc" }),
    tmdb(env, "/discover/movie", { with_watch_providers: 9, watch_region: "US", sort_by: "popularity.desc" }),
    tmdb(env, "/discover/movie", { with_watch_providers: 337, watch_region: "US", sort_by: "popularity.desc" }),
  ]);
  const heroPool = cards(trending.results, 8);
  const rows = [
    { id: "top10", title: "Top 10 Today", numbered: true, items: cards(topDay.results, 10) },
    { id: "trending", title: "Trending Now", items: cards(trending.results) },
    { id: "new", title: "New Releases", items: cards(nowPlaying.results) },
    { id: "netflix", title: "Trending on Netflix", items: cards(netflix.results) },
    { id: "prime", title: "Popular on Prime Video", items: cards(prime.results) },
    { id: "disney", title: "Popular on Disney+", items: cards(disney.results) },
    { id: "tv", title: "Popular Series", items: cards(popTv.results) },
  ].filter((r) => r.items.length > 0);
  return json({ hero: heroPool, rows }, 200, { "cache-control": "public, max-age=600" });
}

async function routeSearch(env, q, page) {
  if (!q || q.trim().length < 1) return json({ query: "", results: [] });
  const d = await tmdb(env, "/search/multi", { query: q, include_adult: false, page: page || 1 }, 300);
  const results = (d.results || [])
    .filter((x) => x.media_type !== "person")
    .map(card).filter(Boolean);
  return json({ query: q, page: d.page, totalPages: d.total_pages, results });
}

async function routeTitle(env, type, id) {
  const append = type === "tv"
    ? "credits,images,videos,external_ids,recommendations,similar,keywords,content_ratings"
    : "credits,images,videos,external_ids,recommendations,similar,keywords,release_dates";
  const d = await tmdb(env, `/${type}/${id}`, { append_to_response: append, include_image_language: "en,null" }, 3600);
  const logo = (d.images?.logos || []).find((l) => l.iso_639_1 === "en") || (d.images?.logos || [])[0];
  const trailer = (d.videos?.results || []).find((v) => v.site === "YouTube" && v.type === "Trailer");
  let cert = null;
  if (type === "movie") {
    const us = (d.release_dates?.results || []).find((r) => r.iso_3166_1 === "US");
    cert = us?.release_dates?.find((x) => x.certification)?.certification || null;
  } else {
    cert = (d.content_ratings?.results || []).find((r) => r.iso_3166_1 === "US")?.rating || null;
  }
  return json({
    id: d.id, type,
    title: d.title || d.name,
    originalTitle: d.original_title || d.original_name,
    tagline: d.tagline || null,
    overview: d.overview || null,
    year: yearOf(d),
    releaseDate: d.release_date || d.first_air_date || null,
    runtime: d.runtime || (d.episode_run_time || [])[0] || null,
    rating: d.vote_average ? Math.round(d.vote_average * 10) : null,
    voteCount: d.vote_count,
    certification: cert,
    status: d.status,
    genres: (d.genres || []).map((g) => g.name),
    languages: (d.spoken_languages || []).map((l) => l.english_name),
    countries: (d.production_countries || []).map((c) => c.name),
    companies: (d.production_companies || []).map((c) => ({ name: c.name, logo: c.logo_path ? IMG + "/w185" + c.logo_path : null })),
    budget: d.budget || null, revenue: d.revenue || null,
    keywords: ((d.keywords?.keywords) || (d.keywords?.results) || []).map((k) => k.name).slice(0, 15),
    collection: d.belongs_to_collection ? { id: d.belongs_to_collection.id, name: d.belongs_to_collection.name } : null,
    imdbId: d.external_ids?.imdb_id || d.imdb_id || null,
    poster: d.poster_path ? IMG + "/w500" + d.poster_path : null,
    backdrop: d.backdrop_path ? IMG + "/original" + d.backdrop_path : null,
    logo: logo ? IMG + "/w500" + logo.file_path : null,
    trailer: trailer ? `https://www.youtube.com/watch?v=${trailer.key}` : null,
    seasons: (d.seasons || []).filter((s) => s.season_number > 0).map((s) => ({
      number: s.season_number, name: s.name, episodes: s.episode_count,
      air: s.air_date, poster: s.poster_path ? IMG + "/w342" + s.poster_path : null,
    })),
    numberOfSeasons: d.number_of_seasons || null,
    numberOfEpisodes: d.number_of_episodes || null,
    cast: (d.credits?.cast || []).slice(0, 20).map((c) => ({
      name: c.name, character: c.character, photo: c.profile_path ? IMG + "/w185" + c.profile_path : null,
    })),
    crew: (d.credits?.crew || []).filter((c) => ["Director", "Writer", "Screenplay", "Original Music Composer"].includes(c.job))
      .slice(0, 8).map((c) => ({ name: c.name, job: c.job })),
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
      rating: e.vote_average ? Math.round(e.vote_average * 10) : null,
    })),
  }, 200, { "cache-control": "public, max-age=3600" });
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
  async fetch(request, env) {
    const url = new URL(request.url);
    const p = url.pathname.replace(/\/+$/, "") || "/";
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: cors });
    try {
      if (p === "/" || p === "/v1") return json({ service: "MovieHouse API", version: 1 });
      if (p === "/v1/config") return routeConfig(env);
      if (p === "/v1/home") return routeHome(env);
      if (p === "/v1/search") return routeSearch(env, url.searchParams.get("q"), url.searchParams.get("page"));
      if (p === "/v1/health") return routeHealth();
      let m = p.match(/^\/v1\/title\/(movie|tv)\/(\d+)$/);
      if (m) return routeTitle(env, m[1], m[2]);
      m = p.match(/^\/v1\/season\/(\d+)\/(\d+)$/);
      if (m) return routeSeason(env, m[1], m[2]);
      if (p.startsWith("/v1/play")) return json({ error: "not_implemented", phase: 3 }, 501);
      if (p.startsWith("/v1/admin")) return json({ error: "not_found" }, 404);
      return json({ error: "not_found", path: p }, 404);
    } catch (e) {
      return json({ error: "upstream_error", detail: String(e).slice(0, 200) }, 502);
    }
  },
};
