/**
 * MovieHouse \u2014 Watch History \u0993 \"\u0995\u09cb\u09a5\u09be\u09af\u09bc \u09a5\u09c7\u09ae\u09c7\u099b\u09bf\u09b2\u09c7\u09a8\", \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u0985\u09a8\u09c1\u09af\u09be\u09af\u09bc\u09c0\u0964
 * =============================================================================
 * \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u099a\u09be\u0993\u09af\u09bc\u09be, \u09e8\u09e6\u09e8\u09ec-\u09e6\u09ef-\u09e7\u09eb: *"\u098f\u0996\u09be\u09a8\u09c7 \u0995\u09bf \u098f\u0995\u09be\u0989\u09a8\u09cd\u099f \u0985\u09a8\u09c1\u09af\u09be\u09af\u09bc\u09c0 Watch History \u0987\u09a4\u09cd\u09af\u09be\u09a6\u09bf\u0997\u09c1\u09b2\u09cb \u0995\u09be\u099c
 * \u0995\u09b0\u09c7 \u09ae\u09be\u09a8\u09c7 \u0995\u09bf \u0995\u09bf \u0986\u099b\u09c7 \u09af\u09c7\u0997\u09c1\u09b2\u09cb \u0995\u09be\u099c \u0995\u09b0\u09c7 \u09a8\u09be \u0986\u09ae\u09bf \u099a\u09be\u0987 \u09b8\u09c7\u0997\u09c1\u09b2\u09cb\u0993 \u09ac\u09a1\u09bc \u09ac\u09a1\u09bc \u09aa\u09cd\u09b2\u09be\u099f\u09ab\u09b0\u09cd\u09ae\u09c7\u09b0 \u09ae\u09a4\u09cb \u0995\u09be\u099c \u0995\u09b0\u09c1\u0995"*\u0964
 *
 * \u09e8\u09e6\u09e8\u09ec-\u09e6\u09ef-\u09e7\u09eb-\u098f \u09ae\u09c7\u09aa\u09c7 \u09a6\u09c7\u0996\u09be \u0997\u09bf\u09af\u09bc\u09c7\u099b\u09bf\u09b2: `watch_progress` \u099f\u09c7\u09ac\u09bf\u09b2 \u099b\u09bf\u09b2, \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0995\u09cb\u09a8\u09cb \u09b0\u09c1\u099f \u09a4\u09be\u09a4\u09c7
 * \u09b2\u09bf\u0996\u09a4 \u09a8\u09be \u2014 \u09e6 \u09b8\u09be\u09b0\u09bf\u0964 \u0987\u09a4\u09bf\u09b9\u09be\u09b8 \u099b\u09bf\u09b2 \u09b6\u09c1\u09a7\u09c1 \u09ab\u09cb\u09a8\u09c7\u09b0 \u09ad\u09c7\u09a4\u09b0\u09c7, \u09a4\u09be\u0987 \u09ab\u09cb\u09a8 \u09ac\u09a6\u09b2\u09be\u09b2\u09c7 \u09ac\u09be \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09a1\u09c7\u099f\u09be \u09ae\u09c1\u099b\u09b2\u09c7
 * \u09b8\u09ac \u09b9\u09be\u09b0\u09be\u09a4\u0964 \u098f\u0987 \u09ab\u09be\u0987\u09b2\u099f\u09be\u0987 \u09b8\u09c7\u0987 \u09ab\u09be\u0981\u0995\u0964
 *
 * \u09a8\u09bf\u09af\u09bc\u09ae, \u0987\u099a\u09cd\u099b\u09c7 \u0995\u09b0\u09c7\u0987 \u0995\u09a1\u09bc\u09be:
 *
 *  \u2022 \u09b8\u09be\u0987\u09a8-\u0987\u09a8 \u099b\u09be\u09a1\u09bc\u09be \u0995\u09bf\u099b\u09c1\u0987 \u09a8\u09af\u09bc (401)\u0964 \u09b8\u09be\u0987\u09a8-\u0987\u09a8 \u09a8\u09be \u0995\u09b0\u09be \u09a6\u09b0\u09cd\u09b6\u0995\u09c7\u09b0 \u0987\u09a4\u09bf\u09b9\u09be\u09b8 \u09ab\u09cb\u09a8\u09c7\u0987 \u09a5\u09be\u0995\u09c7, \u0986\u0997\u09c7\u09b0 \u09ae\u09a4\u09cb\u0987 \u2014
 *    \u0995\u09c7\u0989 \u0995\u09bf\u099b\u09c1 \u09b9\u09be\u09b0\u09be\u099a\u09cd\u099b\u09c7 \u09a8\u09be\u0964
 *  \u2022 \u098f\u0995\u099f\u09be\u0987 \u09b8\u09be\u09b0\u09bf \u09aa\u09cd\u09b0\u09a4\u09bf (user, type, id, season, episode); \u09a8\u09a4\u09c1\u09a8 `updated` \u09aa\u09c1\u09b0\u09a8\u09cb\u099f\u09be\u0995\u09c7
 *    \u09b9\u09be\u09b0\u09be\u09af\u09bc, \u09a4\u09be\u0987 \u09a6\u09c1\u0987 \u09ab\u09cb\u09a8 \u098f\u0995\u09b8\u09be\u09a5\u09c7 \u099a\u09b2\u09b2\u09c7\u0993 \u09b6\u09c7\u09b7 \u09af\u09c7\u099f\u09be \u09a6\u09c7\u0996\u09be \u09b9\u09af\u09bc\u09c7\u099b\u09c7 \u09b8\u09c7\u099f\u09be\u0987 \u09a5\u09be\u0995\u09c7\u0964
 *  \u2022 \u09af\u09be \u09a6\u09c7\u0996\u09be\u09a8\u09cb \u09a6\u09b0\u0995\u09be\u09b0 \u09a4\u09be\u09b0 \u09ac\u09c7\u09b6\u09bf \u0995\u09bf\u099b\u09c1 \u099c\u09ae\u09be \u09b9\u09af\u09bc \u09a8\u09be: \u09a8\u09be\u09ae, \u09aa\u09cb\u09b8\u09cd\u099f\u09be\u09b0, \u0985\u09ac\u09b8\u09cd\u09a5\u09be\u09a8, \u09a6\u09c8\u09b0\u09cd\u0998\u09cd\u09af, \u09b8\u09ae\u09af\u09bc \u0993
 *    \u0985\u09b0\u09bf\u099c\u09bf\u09a8 \u09b2\u09be\u0987\u09ac\u09cd\u09b0\u09c7\u09b0\u09bf\u09b0 subject id (\u099b\u09be\u09a1\u09bc\u09be \u0985\u09a8\u09cd\u09af \u09ab\u09cb\u09a8\u09c7 \u0993\u0987 \u099f\u09be\u0987\u099f\u09c7\u09b2 \u099a\u09be\u09b2\u09be\u09a8\u09cb\u0987 \u09af\u09be\u09af\u09bc \u09a8\u09be)\u0964
 *  \u2022 \u0987\u09a4\u09bf\u09b9\u09be\u09b8 \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u099c\u09bf\u09a8\u09bf\u09b8: `POST /v1/progress/clear` \u09b8\u09ac \u09ae\u09c1\u099b\u09c7 \u09a6\u09c7\u09af\u09bc, \u09b8\u0999\u09cd\u0997\u09c7 \u09b8\u0999\u09cd\u0997\u09c7\u0964
 *
 * \u099a\u09be\u09b2\u09c1-\u09ac\u09a8\u09cd\u09a7: `env.USE_PROGRESS === "0"` \u09a6\u09bf\u09b2\u09c7 \u09b8\u09ac \u09b0\u09c1\u099f 404 \u09b9\u09af\u09bc\u09c7 \u09af\u09be\u09af\u09bc, \u09a8\u0987\u09b2\u09c7 \u099a\u09be\u09b2\u09c1\u0964 \u0987\u099a\u09cd\u099b\u09c7 \u0995\u09b0\u09c7\u0987
 * \u0989\u09b2\u09cd\u099f\u09cb \u09a6\u09bf\u0995\u09c7 (downloads.js-\u098f\u09b0 "1 \u09a8\u09be \u09b9\u09b2\u09c7 \u09ac\u09a8\u09cd\u09a7" \u09a8\u09af\u09bc) \u2014 \u0995\u09be\u09b0\u09a3 \u09a8\u09a4\u09c1\u09a8 \u098f\u0995\u099f\u09be binding \u09af\u09cb\u0997 \u0995\u09b0\u09a4\u09c7 \u0997\u09c7\u09b2\u09c7
 * \u09b2\u09be\u0987\u09ad worker-\u098f\u09b0 bindings \u09a4\u09be\u09b2\u09bf\u0995\u09be \u0986\u09ac\u09be\u09b0 \u09b2\u09bf\u0996\u09a4\u09c7 \u09b9\u09a4\u09cb, \u0986\u09b0 \u0993\u0996\u09be\u09a8\u09c7 AUTH_SALT \u0986\u099b\u09c7: \u098f\u0995\u09ac\u09be\u09b0 \u09b9\u09be\u09b0\u09be\u09b2\u09c7
 * \u09e7\u09ec\u09e6+ \u099c\u09a8\u09c7\u09b0 \u09b8\u09c7\u09b6\u09a8 \u09ae\u09b0\u09c7 \u09af\u09be\u09af\u09bc\u0964 \u0995\u09cb\u09a1 \u09a6\u09bf\u09af\u09bc\u09c7\u0987 \u09ac\u09a8\u09cd\u09a7 \u0995\u09b0\u09be\u09b0 \u09aa\u09a5 \u0996\u09cb\u09b2\u09be \u09b0\u0987\u09b2, \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0995\u09cb\u09a8\u09cb binding \u099b\u09cb\u0981\u09af\u09bc\u09be \u09b9\u09b2\u09cb \u09a8\u09be\u0964
 */

import { acTouchOpen, AC_FIRST_BEAT_VERSION } from "./activity.js";
import { mhAppVersion, mhIsTv } from "./app.js";

const PG_MAX_ROWS = 300;        // \u098f\u0995 \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7 \u09af\u09a4\u0997\u09c1\u09b2\u09cb \u09b8\u09be\u09b0\u09bf \u09b0\u09be\u0996\u09be \u09b9\u09af\u09bc (Netflix-\u0993 \u09b6\u09c7\u09b7\u09b9\u09c0\u09a8 \u09a8\u09af\u09bc)
const PG_MAX_BATCH = 100;       // \u098f\u0995 \u0995\u09b2\u09c7 \u09af\u09a4\u0997\u09c1\u09b2\u09cb \u09b8\u09be\u09b0\u09bf \u09a8\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09af\u09bc
const PG_TITLE_MAX = 200;
const PG_URL_MAX = 400;

const pgJson = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
    },
  });

const pgNow = () => Date.now();

async function pgSha256(t) {
  const b = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(t));
  return [...new Uint8Array(b)].map((x) => x.toString(16).padStart(2, "0")).join("");
}

/**
 * \u09ae\u09cb\u099b\u09be\u09b0 \u099b\u09be\u09aa (tombstone) \u2014 \u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09ee (\u09ae\u09be\u09b2\u09bf\u0995: "\u098f\u0995 \u09a1\u09bf\u09ad\u09be\u0987\u09b8\u09c7 \u09ae\u09c1\u099b\u09b2\u09c7 \u0985\u09a8\u09cd\u09af \u09a1\u09bf\u09ad\u09be\u0987\u09b8\u09c7\u0993 \u09af\u09be\u09ac\u09c7")\u0964
 * \u0986\u0997\u09c7 per-row clear \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0\u09c7\u09b0 \u09b8\u09be\u09b0\u09bf \u09ae\u09c1\u099b\u09a4, \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u0985\u09a8\u09cd\u09af \u09ab\u09cb\u09a8/TV-\u09b0 \u09b8\u09cd\u09a5\u09be\u09a8\u09c0\u09af\u09bc \u0995\u09aa\u09bf \u09a5\u09c7\u0995\u09c7 \u09af\u09c7\u09a4 \u0986\u09b0
 * pull (local \u222a server) \u09a4\u09be\u0995\u09c7 \u0995\u0996\u09a8\u09cb \u09b8\u09b0\u09be\u09a4 \u09a8\u09be\u0964 \u098f\u0996\u09a8 \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be \u09ae\u09cb\u099b\u09be `watch_removed`-\u098f \u098f\u0995\u099f\u09be \u099b\u09be\u09aa
 * \u09b0\u09be\u0996\u09c7 (\u0995\u09cb\u09a8 \u09b8\u09be\u09b0\u09bf, \u0995\u0996\u09a8); "\u09b8\u09ac \u09ae\u09cb\u099b\u09be" = k '*'\u0964 GET /v1/progress \u099b\u09be\u09aa\u0997\u09c1\u09b2\u09cb \u09ab\u09c7\u09b0\u09a4 \u09a6\u09c7\u09af\u09bc; \u0995\u09cd\u09b2\u09be\u09af\u09bc\u09c7\u09a8\u09cd\u099f
 * \u099b\u09be\u09aa\u09c7\u09b0 \u099a\u09c7\u09af\u09bc\u09c7 \u09aa\u09c1\u09b0\u09a8\u09cb \u09b8\u09cd\u09a5\u09be\u09a8\u09c0\u09af\u09bc \u09b8\u09be\u09b0\u09bf \u09ab\u09c7\u09b2\u09c7 \u09a6\u09c7\u09af\u09bc\u0964 \u09aa\u09b0\u09c7 \u0986\u09ac\u09be\u09b0 \u09a6\u09c7\u0996\u09b2\u09c7 (updated > removed) push
 * \u099b\u09be\u09aa\u099f\u09be \u09ae\u09c1\u099b\u09c7 \u09a6\u09c7\u09af\u09bc\u0964 Write: \u09b6\u09c1\u09a7\u09c1 \u09ae\u09cb\u099b\u09be\u09b0 \u09b8\u09ae\u09af\u09bc, \u0987\u0989\u099c\u09be\u09b0-\u09aa\u09cd\u09b0\u09a4\u09bf \u2264 ${PG_TOMB_MAX}\u099f\u09be; ${PG_TOMB_DAYS} \u09a6\u09bf\u09a8\u09c7 \u099d\u09b0\u09c7 \u09af\u09be\u09af\u09bc\u0964
 */
const PG_TOMB_MAX = 60;
const PG_TOMB_DAYS = 90;
export const PG_TOMB_SCHEMA = `CREATE TABLE IF NOT EXISTS watch_removed (
  user_id TEXT NOT NULL, k TEXT NOT NULL, removed INTEGER NOT NULL, PRIMARY KEY (user_id, k))`;
let pgTombReady = false;
async function pgTombEnsure(env) {
  if (pgTombReady) return;
  await env.STORE.prepare(PG_TOMB_SCHEMA).run();
  pgTombReady = true;
}
export function pgTombResetForTests() { pgTombReady = false; }
const pgTombKey = (row) => `${row.type}:${row.tmdb_id}:${row.season}:${row.episode}`;
function pgTombOut(k, removed) {
  if (k === "*") return null;
  const [type, id, season, episode] = k.split(":");
  return { type, id: Number(id), season: Number(season) || 0, episode: Number(episode) || 0, removed };
}

/** auth.js \u0993 downloads.js-\u098f\u09b0 \u09ae\u09a4\u09cb\u0987 \u09b8\u09c7\u09b6\u09a8 \u09af\u09be\u099a\u09be\u0987 \u2014 \u098f\u0995\u0987 \u099f\u09c7\u09ac\u09bf\u09b2, \u098f\u0995\u0987 salt\u0964 */
async function pgSession(env, request) {
  const m = (request.headers.get("authorization") || "").match(/^Bearer\s+([a-f0-9]{64})$/i);
  if (!m) return null;
  const th = await pgSha256(m[1] + (env.AUTH_SALT || ""));
  return env.STORE.prepare(
    "SELECT * FROM sessions WHERE token_hash = ? AND revoked = 0 AND expires > ?"
  )
    .bind(th, pgNow())
    .first();
}

const pgInt = (x) => {
  const n = Number(x);
  return Number.isFinite(n) ? Math.trunc(n) : 0;
};

const pgText = (x, max) => {
  if (typeof x !== "string") return null;
  const s = x.trim();
  return s ? s.slice(0, max) : null;
};

/**
 * \u0985\u09cd\u09af\u09be\u09aa \u09af\u09be \u09aa\u09be\u09a0\u09be\u09af\u09bc \u09a4\u09be\u09b0 \u098f\u0995\u099f\u09be \u09b8\u09be\u09b0\u09bf \u2014 \u0997\u09cd\u09b0\u09b9\u09a3\u09af\u09cb\u0997\u09cd\u09af \u0995\u09bf \u09a8\u09be, \u0986\u09b0 \u0997\u09cd\u09b0\u09b9\u09a3\u09af\u09cb\u0997\u09cd\u09af \u09b0\u09c2\u09aa \u0995\u09c0\u0964
 *
 * `id` \u098b\u09a3\u09be\u09a4\u09cd\u09ae\u0995 \u09b9\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7 \u098f\u09ac\u0982 \u09b8\u09c7\u099f\u09be\u0987 \u09b8\u09cd\u09ac\u09be\u09ad\u09be\u09ac\u09bf\u0995: \u0985\u09b0\u09bf\u099c\u09bf\u09a8 \u09b2\u09be\u0987\u09ac\u09cd\u09b0\u09c7\u09b0\u09bf\u09b0 \u099f\u09be\u0987\u099f\u09c7\u09b2\u09c7\u09b0 \u09b8\u09cd\u09a5\u09be\u09a8\u09c0\u09af\u09bc \u0986\u0987\u09a1\u09bf
 * subject id \u09a5\u09c7\u0995\u09c7 \u09ac\u09be\u09a8\u09be\u09a8\u09cb \u09b9\u09af\u09bc (MovieBoxCards.idFor), \u09a4\u09be\u0987 \u09aa\u09cd\u09b0\u09a4\u09bf \u09ab\u09cb\u09a8\u09c7 \u098f\u0995\u0987 \u09b8\u0982\u0996\u09cd\u09af\u09be\u0964
 */
export function pgRowOf(x, now = pgNow()) {
  if (!x || typeof x !== "object") return null;
  const type = x.type === "tv" ? "tv" : x.type === "movie" ? "movie" : null;
  if (!type) return null;
  const id = pgInt(x.id ?? x.tmdbId);
  const mbId = pgText(x.mbId, 40);
  // \u0986\u0987\u09a1\u09bf\u0993 \u09a8\u09c7\u0987, subject id-\u0993 \u09a8\u09c7\u0987 \u2014 \u098f\u09ae\u09a8 \u09b8\u09be\u09b0\u09bf \u09a6\u09bf\u09af\u09bc\u09c7 \u0995\u09bf\u099b\u09c1\u0987 \u0995\u09b0\u09be \u09af\u09be\u09af\u09bc \u09a8\u09be\u0964
  if (!id && !mbId) return null;
  const season = type === "tv" ? Math.max(0, pgInt(x.season)) : 0;
  const episode = type === "tv" ? Math.max(0, pgInt(x.episode)) : 0;
  const position = Math.max(0, pgInt(x.positionMs));
  const duration = Math.max(0, pgInt(x.durationMs));
  // \u09ad\u09ac\u09bf\u09b7\u09cd\u09af\u09a4\u09c7\u09b0 \u09b8\u09ae\u09af\u09bc \u09ae\u09be\u09a8\u09be \u09b9\u09af\u09bc \u09a8\u09be (\u09ab\u09cb\u09a8\u09c7\u09b0 \u0998\u09a1\u09bc\u09bf \u09ad\u09c1\u09b2 \u09a5\u09be\u0995\u09b2\u09c7 \u09b8\u09be\u09b0\u09bf\u099f\u09be \u0985\u09ae\u09b0 \u09b9\u09af\u09bc\u09c7 \u09af\u09c7\u09a4)\u0964
  const updated = Math.min(Math.max(0, pgInt(x.updated)) || now, now);
  return {
    type,
    tmdb_id: id,
    season,
    episode,
    position_ms: duration > 0 ? Math.min(position, duration) : position,
    duration_ms: duration,
    updated,
    mb_id: mbId,
    title: pgText(x.title, PG_TITLE_MAX),
    poster: pgText(x.poster, PG_URL_MAX),
  };
}

/** \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7\u09b0 \u0987\u09a4\u09bf\u09b9\u09be\u09b8, \u09a8\u09a4\u09c1\u09a8\u099f\u09be \u0986\u0997\u09c7\u0964 */
async function pgList(request, env) {
  const s = await pgSession(env, request);
  if (!s) return pgJson({ ok: false, error: "unauthorized" }, 401);
  const r = await env.STORE.prepare(
    `SELECT type, tmdb_id, season, episode, position_ms, duration_ms, updated, mb_id, title, poster
       FROM watch_progress WHERE user_id = ?
      ORDER BY updated DESC LIMIT ?`
  )
    .bind(s.user_id, PG_MAX_ROWS)
    .all();
  const rows = (r.results || []).map((x) => ({
    type: x.type,
    id: x.tmdb_id,
    season: x.season || null,
    episode: x.episode || null,
    positionMs: x.position_ms || 0,
    durationMs: x.duration_ms || 0,
    updated: x.updated,
    mbId: x.mb_id || null,
    title: x.title || "",
    poster: x.poster || null,
  }));
  let removed = [], clearedAt = 0;
  try {
    await pgTombEnsure(env);
    const t = (
      await env.STORE.prepare("SELECT k, removed FROM watch_removed WHERE user_id = ? ORDER BY removed DESC LIMIT ?")
        .bind(s.user_id, PG_TOMB_MAX + 1)
        .all()
    ).results || [];
    for (const x of t) {
      if (x.k === "*") { clearedAt = Math.max(clearedAt, Number(x.removed) || 0); continue; }
      const o = pgTombOut(x.k, Number(x.removed) || 0);
      if (o) removed.push(o);
    }
  } catch { /* \u099b\u09be\u09aa \u099b\u09be\u09a1\u09bc\u09be \u09a4\u09be\u09b2\u09bf\u0995\u09be \u09a4\u09ac\u09c1 \u09af\u09be\u09af\u09bc */ }
  return pgJson({ ok: true, count: rows.length, items: rows, removed, clearedAt });
}

/**
 * \u09ab\u09cb\u09a8 \u09a5\u09c7\u0995\u09c7 \u0986\u09b8\u09be \u09b8\u09be\u09b0\u09bf\u0997\u09c1\u09b2\u09cb \u099c\u09ae\u09be \u2014 \u098f\u0995\u0987 \u0995\u09b2\u09c7 \u098f\u0995\u09be\u09a7\u09bf\u0995, \u0995\u09be\u09b0\u09a3 \u0985\u09cd\u09af\u09be\u09aa \u09aa\u09cd\u09b2\u09c7\u09ac\u09cd\u09af\u09be\u0995 \u09b6\u09c7\u09b7\u09c7 \u09ac\u09be \u09ab\u09bf\u09b0\u09c7 \u098f\u09b8\u09c7
 * \u099c\u09ae\u09be \u0995\u09b0\u09c7, \u09aa\u09cd\u09b0\u09a4\u09bf \u09b8\u09c7\u0995\u09c7\u09a8\u09cd\u09a1\u09c7 \u09a8\u09af\u09bc\u0964
 *
 * \u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09ec-\u098f\u09b0 \u0998\u099f\u09a8\u09be (\u09b8\u09be\u0987\u09a8-\u0987\u09a8 \u09ac\u09a8\u09cd\u09a7, \u09a6\u09c1\u0987 \u09a6\u09bf\u09a8): \u0985\u09cd\u09af\u09be\u09aa \u09aa\u09cd\u09b0\u09a4\u09bf\u09ac\u09be\u09b0 \u099a\u09be\u09b2\u09c1 \u09b9\u09b2\u09c7 / History \u0996\u09c1\u09b2\u09b2\u09c7 /
 * \u09aa\u09cd\u09b2\u09c7\u09af\u09bc\u09be\u09b0 \u09ac\u09a8\u09cd\u09a7 \u09b9\u09b2\u09c7 \u09aa\u09c1\u09b0\u09cb \u0987\u09a4\u09bf\u09b9\u09be\u09b8 (\u09e7\u09e6\u09e6 \u09b8\u09be\u09b0\u09bf \u09aa\u09b0\u09cd\u09af\u09a8\u09cd\u09a4) \u09aa\u09be\u09a0\u09be\u09a4, \u0986\u09b0 \u098f\u0996\u09be\u09a8\u09c7 \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be \u09b8\u09be\u09b0\u09bf \u0986\u09b2\u09be\u09a6\u09be
 * upsert \u09b9\u09af\u09bc\u09c7 `>=` \u09b6\u09b0\u09cd\u09a4\u09c7 **\u0985\u09aa\u09b0\u09bf\u09ac\u09b0\u09cd\u09a4\u09bf\u09a4 \u09b8\u09be\u09b0\u09bf\u0993 \u0986\u09ac\u09be\u09b0 \u09b2\u09c7\u0996\u09be \u09b9\u09a4\u09cb** (\u09aa\u09cd\u09b0\u09a4\u09bf upsert-\u098f \u09e9 \u09b8\u09be\u09b0\u09bf \u09b2\u09c7\u0996\u09be:
 * \u099f\u09c7\u09ac\u09bf\u09b2 + \u09e8\u099f\u09be \u0987\u09a8\u09a1\u09c7\u0995\u09cd\u09b8)\u0964 \u09ab\u09b2: \u09a6\u09bf\u09a8\u09c7 \u09e7,\u09e6\u09eb,\u09e6\u09e6\u09e6\u2013\u09e7,\u09e8\u09e6,\u09e6\u09e6\u09e6 \u09b8\u09be\u09b0\u09bf \u09b2\u09c7\u0996\u09be \u2014 D1 \u09ab\u09cd\u09b0\u09bf \u099f\u09bf\u09af\u09bc\u09be\u09b0\u09c7\u09b0 \u09e7,\u09e6\u09e6,\u09e6\u09e6\u09e6
 * \u099b\u09be\u09a1\u09bc\u09bf\u09af\u09bc\u09c7 \u09af\u09c7\u09a4, \u0986\u09b0 \u09a4\u09be\u09b0\u09aa\u09b0 **\u09b8\u09ac \u09b2\u09c7\u0996\u09be** (\u09b8\u09c7\u09b6\u09a8 \u09a4\u09c8\u09b0\u09bf, pw_guard) \u09ac\u09cd\u09af\u09b0\u09cd\u09a5 \u09b9\u09af\u09bc\u09c7 \u09b8\u09be\u0987\u09a8-\u0987\u09a8\u0993 \u09ae\u09b0\u09a4\u0964
 *
 * \u098f\u0996\u09a8:
 *  \u2022 \u0986\u0997\u09c7 \u098f\u0995 \u09aa\u09be\u09a0\u09c7 \u0990 \u0987\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u09b8\u09be\u09b0\u09bf\u0997\u09c1\u09b2\u09cb\u09b0 `updated` \u09aa\u09a1\u09bc\u09be \u09b9\u09af\u09bc; **\u0995\u09c7\u09ac\u09b2 \u09b8\u09a4\u09cd\u09af\u09bf\u0987 \u09a8\u09a4\u09c1\u09a8** \u09b8\u09be\u09b0\u09bf\u0987
 *    \u09b2\u09c7\u0996\u09be \u09b9\u09af\u09bc (\u09a8\u09a4\u09c1\u09a8 \u0995\u09c0, \u09ac\u09be \u0995\u09a1\u09bc\u09be\u0995\u09a1\u09bc\u09bf `updated >` \u09aa\u09c1\u09b0\u09a8\u09cb)\u0964 \u098f\u0995\u0987 \u0987\u09a4\u09bf\u09b9\u09be\u09b8 \u0986\u09ac\u09be\u09b0 \u09aa\u09be\u09a0\u09be\u09b2\u09c7 \u09e6 \u09b2\u09c7\u0996\u09be\u0964
 *  \u2022 \u09af\u09be \u09b2\u09bf\u0996\u09a4\u09c7 \u09b9\u09ac\u09c7 \u09a4\u09be \u098f\u0995\u099f\u09be\u0987 `batch`-\u098f \u09af\u09be\u09af\u09bc (\u098f\u0995\u099f\u09be \u09b0\u09be\u0989\u09a8\u09cd\u09a1-\u099f\u09cd\u09b0\u09bf\u09aa, \u098f\u0995\u099f\u09be \u099f\u09cd\u09b0\u09be\u09a8\u099c\u09cd\u09af\u09be\u0995\u09b6\u09a8)\u0964
 *  \u2022 \u099b\u09be\u0981\u099f\u09be\u0987 (PG_MAX_ROWS) \u09b6\u09c1\u09a7\u09c1 \u09a4\u0996\u09a8\u0987, \u09af\u0996\u09a8 \u09a8\u09a4\u09c1\u09a8 \u09b8\u09be\u09b0\u09bf \u09a2\u09c1\u0995\u09c7 \u09b8\u09c0\u09ae\u09be \u099b\u09be\u09a1\u09bc\u09be\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7\u0964
 *  \u2022 SQL-\u098f\u09b0 \u09b6\u09b0\u09cd\u09a4\u099f\u09be\u0993 `>` \u2014 \u09a6\u09c1\u0987 \u09ab\u09cb\u09a8 \u098f\u0995\u09b8\u09be\u09a5\u09c7 \u09aa\u09be\u09a0\u09be\u09b2\u09c7\u0993 \u09aa\u09c1\u09b0\u09a8\u09cb\u099f\u09be \u09a8\u09a4\u09c1\u09a8\u0995\u09c7 \u09b9\u09be\u09b0\u09be\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7 \u09a8\u09be\u0964
 *
 * \u0989\u09a4\u09cd\u09a4\u09b0\u09c7 `saved` = \u0997\u09cd\u09b0\u09b9\u09a3\u09af\u09cb\u0997\u09cd\u09af \u09b8\u09be\u09b0\u09bf, `written` = \u09b8\u09a4\u09cd\u09af\u09bf\u0987 \u09b2\u09c7\u0996\u09be \u09b9\u09b2\u09cb \u09af\u09a4\u0997\u09c1\u09b2\u09cb, `rows_written` =
 * D1-\u098f\u09b0 \u09b9\u09bf\u09b8\u09be\u09ac\u09c7 \u09b2\u09c7\u0996\u09be \u09b8\u09be\u09b0\u09bf (\u0987\u09a8\u09a1\u09c7\u0995\u09cd\u09b8 \u09b8\u09b9) \u2014 \u09ae\u09be\u09aa\u09be\u09b0 \u099c\u09a8\u09cd\u09af\u0964
 */
const pgKey = (r) => `${r.type}|${r.tmdb_id}|${r.season}|${r.episode}`;

async function pgPush(request, env) {
  const s = await pgSession(env, request);
  if (!s) return pgJson({ ok: false, error: "unauthorized" }, 401);
  const body = await request.json().catch(() => null);
  const list = Array.isArray(body?.items) ? body.items.slice(0, PG_MAX_BATCH) : null;
  if (!list) return pgJson({ ok: false, error: "bad_input" }, 400);
  const now = pgNow();

  // \u098f\u0995\u0987 \u0995\u09b2\u09c7 \u098f\u0995\u0987 \u099f\u09be\u0987\u099f\u09c7\u09b2 \u09a6\u09c1\u09ac\u09be\u09b0 \u098f\u09b2\u09c7 \u09b8\u09ac\u099a\u09c7\u09af\u09bc\u09c7 \u09a8\u09a4\u09c1\u09a8\u099f\u09be\u0987 \u09a5\u09be\u0995\u09c7\u0964
  const rows = new Map();
  for (const raw of list) {
    const row = pgRowOf(raw, now);
    if (!row) continue;
    const k = pgKey(row);
    const prev = rows.get(k);
    if (!prev || row.updated > prev.updated) rows.set(k, row);
  }
  const saved = rows.size;
  if (!saved) return pgJson({ ok: true, saved: 0, written: 0, rows_written: 0 });

  // \u098f\u0995 \u09aa\u09be\u09a0\u09c7 \u099c\u09be\u09a8\u09be: \u0995\u09cb\u09a8 \u09b8\u09be\u09b0\u09bf \u0986\u0997\u09c7 \u09a5\u09c7\u0995\u09c7\u0987 \u0986\u099b\u09c7, \u0986\u09b0 \u0995\u09a4\u099f\u09be \u09a8\u09a4\u09c1\u09a8\u0964
  const have = new Map();
  const ex = await env.STORE.prepare(
    "SELECT type, tmdb_id, season, episode, updated, position_ms FROM watch_progress WHERE user_id = ?"
  )
    .bind(s.user_id)
    .all();
  for (const x of ex.results || [])
    have.set(pgKey(x), { updated: Number(x.updated) || 0, position: Number(x.position_ms) || 0 });

  /**
   * \u0995\u09cb\u09a8 \u09b8\u09be\u09b0\u09bf \u09b2\u09c7\u0996\u09be \u09a6\u09b0\u0995\u09be\u09b0: \u09a8\u09a4\u09c1\u09a8 \u0995\u09c0; `updated` \u0995\u09a1\u09bc\u09be\u0995\u09a1\u09bc\u09bf \u09ac\u09a1\u09bc; \u09ac\u09be \u098f\u0995\u0987 `updated`-\u098f \u0985\u09ac\u09b8\u09cd\u09a5\u09be\u09a8
   * \u09ac\u09a6\u09b2\u09c7\u099b\u09c7 (\u0985\u09cd\u09af\u09be\u09aa \u09aa\u09cd\u09b2\u09c7\u09ac\u09cd\u09af\u09be\u0995\u09c7\u09b0 \u09ae\u09be\u099d\u09c7 \u09b6\u09c1\u09a7\u09c1 \u0985\u09ac\u09b8\u09cd\u09a5\u09be\u09a8 \u09ac\u09a6\u09b2\u09be\u09af\u09bc, `updated` \u09a8\u09af\u09bc \u2014 \u09b8\u09c7\u099f\u09be \u09a8\u09be \u09a7\u09b0\u09b2\u09c7
   * "\u0995\u09cb\u09a5\u09be\u09af\u09bc \u09a5\u09c7\u09ae\u09c7\u099b\u09bf\u09b2\u09c7\u09a8" \u0985\u09a8\u09cd\u09af \u09ab\u09cb\u09a8\u09c7 \u09aa\u09cc\u0981\u099b\u09be\u09a4 \u09a8\u09be)\u0964 \u09ac\u09be\u0995\u09bf \u09b8\u09ac \u2014 \u098f\u0995\u099f\u09be \u09ac\u09be\u0987\u099f\u0993 \u09b2\u09c7\u0996\u09be \u09a8\u09af\u09bc\u0964
   */
  const pgChanged = (row, old) =>
    row.updated > old.updated ||
    (row.updated === old.updated && row.position_ms !== old.position);

  // \u09ae\u09cb\u099b\u09be\u09b0 \u099b\u09be\u09aa: \u0985\u09a8\u09cd\u09af \u09a1\u09bf\u09ad\u09be\u0987\u09b8\u09c7\u09b0 \u09aa\u09c1\u09b0\u09a8\u09cb \u0995\u09aa\u09bf (updated \u2264 removed) \u09ae\u09cb\u099b\u09be \u09b8\u09be\u09b0\u09bf\u0995\u09c7 \u09ab\u09bf\u09b0\u09bf\u09af\u09bc\u09c7 \u0986\u09a8\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7 \u09a8\u09be\u0964
  const tomb = new Map();
  let clearedAt = 0;
  try {
    await pgTombEnsure(env);
    const t = await env.STORE.prepare("SELECT k, removed FROM watch_removed WHERE user_id = ?").bind(s.user_id).all();
    for (const x of t.results || []) {
      if (x.k === "*") clearedAt = Math.max(clearedAt, Number(x.removed) || 0);
      else tomb.set(x.k, Number(x.removed) || 0);
    }
  } catch { /* \u099b\u09be\u09aa \u09aa\u09a1\u09bc\u09be \u09a8\u09be \u0997\u09c7\u09b2\u09c7 \u0986\u0997\u09c7\u09b0 \u09ae\u09a4\u09cb\u0987 \u099a\u09b2\u09c7 */ }

  const todo = [];
  let inserts = 0;
  let skipped = 0;
  for (const [k, row] of rows) {
    const old = have.get(k);
    if (old === undefined) {
      const at = Math.max(tomb.get(pgTombKey(row)) || 0, clearedAt);
      if (row.updated <= at) { skipped++; continue; }
      inserts++;
    } else if (!pgChanged(row, old)) continue;
    todo.push(row);
  }
  if (!todo.length) return pgJson({ ok: true, saved, written: 0, rows_written: 0, skipped });

  const upsert = env.STORE.prepare(
    `INSERT INTO watch_progress
       (user_id, type, tmdb_id, season, episode, position_ms, duration_ms, updated, mb_id, title, poster)
     VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
     ON CONFLICT(user_id, type, tmdb_id, season, episode) DO UPDATE SET
       position_ms = excluded.position_ms,
       duration_ms = excluded.duration_ms,
       updated     = excluded.updated,
       mb_id       = COALESCE(excluded.mb_id, watch_progress.mb_id),
       title       = COALESCE(excluded.title, watch_progress.title),
       poster      = COALESCE(excluded.poster, watch_progress.poster)
     WHERE excluded.updated > watch_progress.updated
        OR (excluded.updated = watch_progress.updated
            AND excluded.position_ms != watch_progress.position_ms)`
  );
  const stmts = todo.map((row) =>
    upsert.bind(
      s.user_id, row.type, row.tmdb_id, row.season, row.episode,
      row.position_ms, row.duration_ms, row.updated, row.mb_id, row.title, row.poster
    )
  );
  // \u09b8\u09c0\u09ae\u09be\u09b0 \u09ac\u09be\u0987\u09b0\u09c7\u09b0 \u09aa\u09c1\u09b0\u09a8\u09cb \u09b8\u09be\u09b0\u09bf \u099b\u09c7\u0981\u099f\u09c7 \u09ab\u09c7\u09b2\u09be \u2014 \u09b6\u09c1\u09a7\u09c1 \u09af\u0996\u09a8 \u09a8\u09a4\u09c1\u09a8 \u09b8\u09be\u09b0\u09bf \u09a2\u09c1\u0995\u09c7 \u09b8\u09c0\u09ae\u09be \u099b\u09be\u09a1\u09bc\u09be\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7\u0964
  if (have.size + inserts > PG_MAX_ROWS)
    stmts.push(
      env.STORE.prepare(
        `DELETE FROM watch_progress
          WHERE user_id = ? AND rowid NOT IN (
            SELECT rowid FROM watch_progress WHERE user_id = ? ORDER BY updated DESC LIMIT ?
          )`
      ).bind(s.user_id, s.user_id, PG_MAX_ROWS)
    );
  // \u0986\u09ac\u09be\u09b0 \u09a6\u09c7\u0996\u09be \u09b8\u09be\u09b0\u09bf\u09b0 \u099b\u09be\u09aa \u09b8\u09b0\u09c7 \u09af\u09be\u09af\u09bc \u2014 \u09a8\u0987\u09b2\u09c7 \u0985\u09a8\u09cd\u09af \u09a1\u09bf\u09ad\u09be\u0987\u09b8 \u09a8\u09a4\u09c1\u09a8 \u09b8\u09be\u09b0\u09bf\u099f\u09be\u0995\u09c7\u0993 \u09ab\u09c7\u09b2\u09c7 \u09a6\u09bf\u09a4\u0964 \u09b6\u09c1\u09a7\u09c1
  // \u09b8\u09a4\u09cd\u09af\u09bf\u0987 \u09b2\u09c7\u0996\u09be \u09b8\u09be\u09b0\u09bf\u0997\u09c1\u09b2\u09cb\u09b0 \u099c\u09a8\u09cd\u09af; \u099b\u09be\u09aa \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u09e6 \u09b8\u09be\u09b0\u09bf \u09ac\u09a6\u09b2\u09be\u09af\u09bc (D1 \u09a4\u09ac\u09c1 statement \u0997\u09cb\u09a8\u09c7 \u09a8\u09be, \u09b8\u09be\u09b0\u09bf \u0997\u09cb\u09a8\u09c7)\u0964
  if (todo.length) {
    await pgTombEnsure(env);
    const ph = todo.map(() => "?").join(",");
    stmts.push(
      env.STORE.prepare(`DELETE FROM watch_removed WHERE user_id = ? AND k IN (${ph})`)
        .bind(s.user_id, ...todo.map(pgTombKey))
    );
  }
  const res = await env.STORE.batch(stmts);
  let rowsWritten = 0;
  for (const r of res) rowsWritten += Number(r?.meta?.rows_written) || 0;
  // Watching = being in the app. Old apps (< 66) send no beat, so a saved position marks the day
  // (2026-10-13: 41 people watched today and were not in "active today"). Throttled inside acTouchOpen.
  try {
    const v = mhAppVersion(request) || null;
    if (!v || v < AC_FIRST_BEAT_VERSION)
      await acTouchOpen(env, s, { platform: mhIsTv(request, null) ? "tv" : "android", appVersion: v, opens: 0 });
  } catch { /* \u0987\u09a4\u09bf\u09b9\u09be\u09b8 \u099c\u09ae\u09be \u09b9\u09af\u09bc\u09c7 \u0997\u09c7\u099b\u09c7; \u09b9\u09bf\u09b8\u09be\u09ac \u09a8\u09be \u09b9\u09b2\u09c7\u0993 \u099a\u09b2\u09ac\u09c7 */ }
  return pgJson({ ok: true, saved, written: todo.length, rows_written: rowsWritten, skipped });
}

/** \u0987\u09a4\u09bf\u09b9\u09be\u09b8 \u09ae\u09c1\u099b\u09c7 \u09ab\u09c7\u09b2\u09be \u2014 \u09b8\u09ac, \u09ac\u09be \u09b6\u09c1\u09a7\u09c1 \u0995\u09af\u09bc\u09c7\u0995\u099f\u09be \u09b8\u09be\u09b0\u09bf\u0964 */
async function pgClear(request, env) {
  const s = await pgSession(env, request);
  if (!s) return pgJson({ ok: false, error: "unauthorized" }, 401);
  const body = await request.json().catch(() => null);
  const items = Array.isArray(body?.items) ? body.items.slice(0, PG_MAX_BATCH) : null;
  await pgTombEnsure(env);
  const now = pgNow();
  if (!items) {
    // \u09b8\u09ac \u09ae\u09cb\u099b\u09be: \u09b8\u09be\u09b0\u09bf\u0997\u09c1\u09b2\u09cb \u09af\u09be\u09af\u09bc, \u0986\u09b2\u09be\u09a6\u09be \u099b\u09be\u09aa\u0997\u09c1\u09b2\u09cb\u0993 (\u098f\u0995\u099f\u09be '*' \u099b\u09be\u09aa\u0987 \u09af\u09a5\u09c7\u09b7\u09cd\u099f)\u0964
    await env.STORE.batch([
      env.STORE.prepare("DELETE FROM watch_progress WHERE user_id = ?").bind(s.user_id),
      env.STORE.prepare("DELETE FROM watch_removed WHERE user_id = ? AND k != '*'").bind(s.user_id),
      env.STORE.prepare(
        "INSERT INTO watch_removed (user_id, k, removed) VALUES (?, '*', ?) ON CONFLICT(user_id, k) DO UPDATE SET removed = excluded.removed"
      ).bind(s.user_id, now),
    ]);
    return pgJson({ ok: true, cleared: "all", clearedAt: now });
  }
  const stmts = [];
  const seen = new Set();
  for (const raw of items) {
    const row = pgRowOf(raw);
    if (!row) continue;
    const k = pgTombKey(row);
    if (seen.has(k)) continue;
    seen.add(k);
    stmts.push(
      env.STORE.prepare(
        `DELETE FROM watch_progress
          WHERE user_id = ? AND type = ? AND tmdb_id = ? AND season = ? AND episode = ?`
      ).bind(s.user_id, row.type, row.tmdb_id, row.season, row.episode),
      env.STORE.prepare(
        "INSERT INTO watch_removed (user_id, k, removed) VALUES (?, ?, ?) ON CONFLICT(user_id, k) DO UPDATE SET removed = excluded.removed"
      ).bind(s.user_id, k, now)
    );
  }
  if (!stmts.length) return pgJson({ ok: true, cleared: 0 });
  // \u09aa\u09c1\u09b0\u09a8\u09cb/\u0985\u09a4\u09bf\u09b0\u09bf\u0995\u09cd\u09a4 \u099b\u09be\u09aa \u099d\u09b0\u09be\u09a8\u09cb \u2014 \u09b8\u09be\u09a7\u09be\u09b0\u09a3\u09a4 \u09e6 \u09b8\u09be\u09b0\u09bf, \u09a4\u09be\u0987 \u09aa\u09cd\u09b0\u09be\u09af\u09bc \u09ac\u09bf\u09a8\u09be\u09ae\u09c2\u09b2\u09cd\u09af\u09c7\u0964
  stmts.push(
    env.STORE.prepare(
      `DELETE FROM watch_removed WHERE user_id = ? AND (removed < ? OR k NOT IN (
         SELECT k FROM watch_removed WHERE user_id = ? ORDER BY removed DESC LIMIT ?))`
    ).bind(s.user_id, now - PG_TOMB_DAYS * 86400000, s.user_id, PG_TOMB_MAX)
  );
  await env.STORE.batch(stmts);
  return pgJson({ ok: true, cleared: seen.size, removedAt: now });
}

/** \u09b0\u09c1\u099f\u09bf\u0982\u0964 USE_PROGRESS \u09ac\u09a8\u09cd\u09a7 \u09a5\u09be\u0995\u09b2\u09c7 null \u2014 worker \u09a4\u0996\u09a8 404 \u09a6\u09c7\u09af\u09bc\u0964 */
export function progressRoute(request, env, ctx, p) {
  if (env.USE_PROGRESS === "0") return null;
  if (!p.startsWith("/v1/progress")) return null;
  if (request.method === "OPTIONS")
    return new Response(null, {
      headers: {
        "access-control-allow-origin": "*",
        "access-control-allow-headers": "authorization, content-type, x-app-version, x-device-id",
        "access-control-allow-methods": "GET, POST, OPTIONS",
      },
    });
  const POST = request.method === "POST";
  if (p === "/v1/progress" && request.method === "GET") return pgList(request, env);
  if (p === "/v1/progress" && POST) return pgPush(request, env);
  if (p === "/v1/progress/clear" && POST) return pgClear(request, env);
  return pgJson({ ok: false, error: "not_found" }, 404);
}