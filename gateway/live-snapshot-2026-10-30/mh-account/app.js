/**
 * MovieHouse \u2014 \u0985\u09cd\u09af\u09be\u09aa \u09b0\u09bf\u09b2\u09bf\u099c \u0993 \u09ac\u09be\u09a7\u09cd\u09af\u09a4\u09be\u09ae\u09c2\u09b2\u0995 \u0986\u09aa\u09a1\u09c7\u099f
 * =============================================================================
 * \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09a8\u09bf\u09af\u09bc\u09ae: \u0986\u09aa\u09a1\u09c7\u099f \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09ad\u09c7\u09a4\u09b0 \u09a5\u09c7\u0995\u09c7\u0987 \u09b9\u09ac\u09c7, \u0995\u09c7\u0989 \u0995\u0996\u09a8\u09cb \u0993\u09af\u09bc\u09c7\u09ac\u09b8\u09be\u0987\u099f\u09c7 \u09af\u09be\u09ac\u09c7 \u09a8\u09be,
 * \u0986\u09b0 \u0986\u09aa\u09a1\u09c7\u099f \u09a8\u09be \u09a8\u09bf\u09b2\u09c7 \u09aa\u09c1\u09b0\u09a8\u09cb \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u098f\u0995\u09c7\u09ac\u09be\u09b0\u09c7\u0987 \u099a\u09b2\u09ac\u09c7 \u09a8\u09be\u0964
 *
 * \u098f\u0996\u09be\u09a8\u09c7 \u09a6\u09c1\u099f\u09cb \u099c\u09bf\u09a8\u09bf\u09b8:
 *   GET  /v1/app/latest   \u2192 \u0985\u09cd\u09af\u09be\u09aa \u099c\u09bf\u099c\u09cd\u099e\u09c7\u09b8 \u0995\u09b0\u09c7 "\u09a8\u09a4\u09c1\u09a8 \u0995\u09bf\u099b\u09c1 \u0986\u099b\u09c7?" (\u0995\u09cb\u09a8\u09cb auth \u09b2\u09be\u0997\u09c7 \u09a8\u09be)
 *   mhVersionGate(...)    \u2192 \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09bf \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f/\u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1 \u0995\u09b2\u09c7\u09b0 \u0986\u0997\u09c7 \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u099a\u09c7\u0995\u0964
 *                           \u09aa\u09c1\u09b0\u09a8\u09cb \u09b9\u09b2\u09c7 426 \u2014 \u0985\u09cd\u09af\u09be\u09aa \u09a4\u0996\u09a8 \u0986\u09aa\u09a1\u09c7\u099f \u09aa\u09b0\u09cd\u09a6\u09be \u09a6\u09c7\u0996\u09be\u09af\u09bc\u0964
 *                           \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0\u0987 \u09ac\u09a8\u09cd\u09a7 \u0995\u09b0\u09c7 \u09a6\u09c7\u09af\u09bc, \u09a4\u09be\u0987 APK \u09ac\u09a6\u09b2\u09c7\u0993 \u09aa\u09be\u09b0 \u09aa\u09be\u0993\u09af\u09bc\u09be \u09af\u09be\u09af\u09bc \u09a8\u09be\u0964
 *
 * \u09b0\u09bf\u09b2\u09bf\u099c\u09c7\u09b0 \u09a4\u09a5\u09cd\u09af app_config-\u098f \u09a5\u09be\u0995\u09c7, \u09a4\u09be\u0987 \u09a8\u09a4\u09c1\u09a8 APK \u09aa\u09cd\u09b0\u0995\u09be\u09b6 \u0995\u09b0\u09a4\u09c7 worker \u09b0\u09bf\u09a1\u09bf\u09aa\u09cd\u09b2\u09af\u09bc \u09b2\u09be\u0997\u09c7 \u09a8\u09be \u2014
 * \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2 \u09a5\u09c7\u0995\u09c7\u0987 \u09b8\u0982\u0996\u09cd\u09af\u09be \u0986\u09b0 \u09b2\u09bf\u0982\u0995 \u09ac\u09a6\u09b2\u09c7 \u09a6\u09bf\u09b2\u09c7\u0987 \u09b8\u09ac \u09ab\u09cb\u09a8\u09c7 \u0995\u09be\u09b0\u09cd\u09af\u0995\u09b0\u0964
 */

import { mhConfig, mhCfgNum, mhCfgOn } from "./config.js";

/**
 * \u098f\u0987 \u09ae\u09c1\u09b9\u09c2\u09b0\u09cd\u09a4\u09c7 \u09b8\u09ac\u099a\u09c7\u09af\u09bc\u09c7 \u0995\u09ae \u09af\u09c7 versionCode \u099a\u09b2\u09a4\u09c7 \u09a6\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09ac\u09c7\u0964
 * =============================================================================
 * \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09a8\u09bf\u09af\u09bc\u09ae (\u09e8\u09e6\u09e8\u09ec-\u09e6\u09ef-\u09e6\u09ef): "\u0995\u0996\u09a8\u09cb\u0987 \u0986\u09aa\u09a1\u09c7\u099f \u0995\u09b0\u09be \u099b\u09be\u09a1\u09bc\u09be \u099a\u09be\u09b2\u09be\u09a4\u09c7 \u09a6\u09bf\u09ac\u09cb \u09a8\u09be \u2014 \u09aa\u09b0\u09c7 \u098f\u09a1 \u09ac\u09be
 * \u09aa\u09cd\u09b2\u09cd\u09af\u09be\u09a8 \u09af\u09c1\u0995\u09cd\u09a4 \u0995\u09b0\u09b2\u09c7 \u0995\u09c7\u0989 \u0986\u09b0 \u0986\u09aa\u09a1\u09c7\u099f \u0995\u09b0\u09ac\u09c7 \u09a8\u09be\u0964" \u09a4\u09be\u0987 `force_all_updates = 1` \u09a5\u09be\u0995\u09b2\u09c7
 * \u09b8\u09c0\u09ae\u09be\u099f\u09be \u09b8\u09ac\u09b8\u09ae\u09af\u09bc \u09b8\u09b0\u09cd\u09ac\u09b6\u09c7\u09b7 \u09b0\u09bf\u09b2\u09bf\u099c\u09c7\u09b0 \u09b8\u09ae\u09be\u09a8 \u09a7\u09b0\u09be \u09b9\u09af\u09bc\u0964 \u09ab\u09b2\u09c7 \u09a8\u09a4\u09c1\u09a8 APK \u09aa\u09cd\u09b0\u0995\u09be\u09b6 \u0995\u09b0\u09b2\u09c7 \u09b8\u09c7\u099f\u09be
 * \u09a8\u09bf\u099c\u09c7 \u09a5\u09c7\u0995\u09c7\u0987 \u09ac\u09be\u09a7\u09cd\u09af\u09a4\u09be\u09ae\u09c2\u09b2\u0995 \u09b9\u09af\u09bc\u09c7 \u09af\u09be\u09af\u09bc \u2014 \u0995\u09be\u0989\u0995\u09c7 \u09b9\u09be\u09a4\u09c7 \u0995\u09b0\u09c7 `min_app_version` \u09ac\u09b8\u09be\u09a4\u09c7 \u09b9\u09af\u09bc \u09a8\u09be,
 * \u0995\u09c7\u0989 \u09ad\u09c1\u09b2\u09c7\u0993 \u09af\u09c7\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7 \u09a8\u09be\u0964
 *
 * `min_app_version` \u09a4\u09be\u0993 \u0995\u09be\u099c \u0995\u09b0\u09c7: \u0995\u09cb\u09a8\u09cb \u0995\u09be\u09b0\u09a3\u09c7 \u09b8\u09b0\u09cd\u09ac\u09b6\u09c7\u09b7 \u09b0\u09bf\u09b2\u09bf\u099c\u09c7\u09b0 \u099a\u09c7\u09af\u09bc\u09c7\u0993 \u0989\u0981\u099a\u09c1 \u09b8\u09c0\u09ae\u09be
 * \u09a6\u09b0\u0995\u09be\u09b0 \u09b9\u09b2\u09c7 (\u09af\u09c7\u09ae\u09a8 \u09ae\u09be\u099d\u09c7\u09b0 \u0995\u09cb\u09a8\u09cb \u09ac\u09bf\u09b2\u09cd\u09a1 \u09a8\u09b7\u09cd\u099f), \u09a6\u09c1\u099f\u09cb\u09b0 \u09ae\u09a7\u09cd\u09af\u09c7 \u09ac\u09a1\u09bc\u099f\u09be\u0987 \u0995\u09be\u09b0\u09cd\u09af\u0995\u09b0\u0964
 */
export function mhMinVersion(cfg) {
  const min = mhCfgNum(cfg, "min_app_version");
  if (!mhCfgOn(cfg, "force_all_updates")) return min;
  return Math.max(min, mhCfgNum(cfg, "latest_version"));
}

const J = (o, s = 200) =>
  new Response(JSON.stringify(o), {
    status: s,
    headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
  });

/** \u0985\u09cd\u09af\u09be\u09aa \u09af\u09c7 \u09b9\u09c7\u09a1\u09be\u09b0\u09c7 \u09a8\u09bf\u099c\u09c7\u09b0 versionCode \u09aa\u09be\u09a0\u09be\u09af\u09bc */
export function mhAppVersion(request) {
  const v = Number(request.headers.get("x-app-version") || "0");
  return Number.isFinite(v) && v > 0 ? v : 0;
}

/**
 * \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u0997\u09c7\u099f\u0964 \u09aa\u09c1\u09b0\u09a8\u09cb \u09b9\u09b2\u09c7 Response, \u09a8\u0987\u09b2\u09c7 null\u0964
 * versionCode \u09b9\u09c7\u09a1\u09be\u09b0 \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 (\u0995\u09cc\u09a4\u09c2\u09b9\u09b2\u09c0 curl, \u09aa\u09c1\u09b0\u09a8\u09cb \u09ac\u09bf\u09b2\u09cd\u09a1) \u0997\u09c7\u099f \u09aa\u09cd\u09b0\u09af\u09bc\u09cb\u0997 \u09b9\u09af\u09bc \u09a8\u09be \u2014
 * \u0995\u09be\u09b0\u09a3 min_app_version = 0 \u09b9\u09b2\u09c7 \u09b8\u09ac\u09be\u0987 \u099a\u09b2\u09ac\u09c7, \u0986\u09b0 \u09b8\u09c0\u09ae\u09be \u09ac\u09b8\u09be\u09a8\u09cb \u09a5\u09be\u0995\u09b2\u09c7 \u09b9\u09c7\u09a1\u09be\u09b0\u09ac\u09bf\u09b9\u09c0\u09a8
 * \u09b0\u09bf\u0995\u09cb\u09af\u09bc\u09c7\u09b8\u09cd\u099f\u0993 \u09aa\u09c1\u09b0\u09a8\u09cb \u09a7\u09b0\u09c7 \u09a8\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09af\u09bc\u0964
 */
export async function mhVersionGate(request, env) {
  if (mhIsTv(request, null)) return mhTvGate(request, env);
  const cfg = await mhConfig(env);
  const min = mhMinVersion(cfg);
  if (min <= 0) return null;
  const v = mhAppVersion(request);
  if (v >= min) return null;
  return J(
    {
      ok: false,
      error: "update_required",
      minVersion: min,
      latest: {
        versionCode: mhCfgNum(cfg, "latest_version"),
        versionName: cfg.latest_name || "",
        url: (env.PUBLIC_BASE || "https://account.sourovstore.dev") + "/download",
      },
      hint: "Update MovieHouse to continue.",
    },
    426
  );
}

/**
 * THE TV'S OWN RELEASE LINE (2026-10-01)
 * =============================================================================
 * The TV app asks `/v1/app/latest?app=tv` and accepts an answer only when it says
 * `"app":"tv"` (TvUpdater) \u2014 until today this route ignored `?app=tv` and answered with the
 * PHONE release, so a TV could never update itself. The TV's release is the same KV record
 * that `/tv` already serves (`tv/latest.json` in the APK namespace):
 *   {"key":"tv/\u2026apk","parts":N,"name":"1.2.0","code":3,"size":\u2026,"sha256":"\u2026","min":0,"notes":"\u2026"}
 * so publishing a TV build is ONE KV write, exactly as for `/tv`, and the phone's
 * app_config / `/download` / phone answer are not touched by any of this.
 */
let TV_META = null;
let TV_META_AT = 0;
export async function mhTvRelease(env) {
  if (TV_META && Date.now() - TV_META_AT < 60_000) return TV_META;
  let meta = null;
  try {
    meta = env.APK ? await env.APK.get("tv/latest.json", "json") : null;
  } catch {
    meta = null;
  }
  TV_META = meta && typeof meta === "object" ? meta : {};
  TV_META_AT = Date.now();
  return TV_META;
}

export function mhIsTv(request, url) {
  const v = (request.headers.get("x-app-variant") || "").toLowerCase();
  return v === "tv" || (url && url.searchParams.get("app") === "tv");
}

export async function appLatestTv(request, env) {
  const meta = await mhTvRelease(env);
  const code = Math.floor(Number(meta.code || 0));
  if (!code || typeof meta.key !== "string" || !meta.key.startsWith("tv/"))
    return J({ ok: false, app: "tv", error: "no_release" });
  const min = Math.floor(Number(meta.min || 0)) || 0;
  const mine = Number(request.headers.get("x-client-version") || "0") || 0;
  return J({
    ok: true,
    app: "tv",
    versionCode: code,
    versionName: String(meta.name || ""),
    minVersion: min,
    url: (env.PUBLIC_BASE || "https://account.sourovstore.dev") + "/tv",
    sha256: String(meta.sha256 || ""),
    sizeBytes: Number(meta.size || 0) || 0,
    notes: String(meta.notes || ""),
    mandatory: !!meta.mandatory || (min > 0 && mine > 0 && mine < min),
  });
}

/**
 * The TV's own version gate. The TV build sends the SHARED code's version in X-App-Version
 * (the phone line's number, AppIdentity.apiVersionCode), so under the phone's gate every TV
 * would have been locked out of sign-in, history and My List the day the next phone release
 * went out with force_all_updates on \u2014 although nothing about the TV had changed. A TV is
 * gated on its OWN line instead: X-Client-Version against `min` in tv/latest.json (0 = off).
 */
async function mhTvGate(request, env) {
  const meta = await mhTvRelease(env);
  const min = Math.floor(Number(meta.min || 0)) || 0;
  if (min <= 0) return null;
  const v = Number(request.headers.get("x-client-version") || "0") || 0;
  if (v >= min) return null;
  return J(
    {
      ok: false,
      error: "update_required",
      minVersion: min,
      latest: {
        versionCode: Math.floor(Number(meta.code || 0)),
        versionName: String(meta.name || ""),
        url: (env.PUBLIC_BASE || "https://account.sourovstore.dev") + "/tv",
      },
      hint: "Update MovieHouse TV to continue.",
    },
    426
  );
}

/** GET /v1/app/latest \u2014 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u0986\u09aa\u09a1\u09c7\u099f-\u099a\u09c7\u0995 */
export async function appLatest(request, env) {
  if (mhIsTv(request, new URL(request.url))) return appLatestTv(request, env);
  const cfg = await mhConfig(env);
  const latest = mhCfgNum(cfg, "latest_version");
  const min = mhMinVersion(cfg);
  const mine = mhAppVersion(request);
  return J({
    ok: true,
    versionCode: latest,
    versionName: cfg.latest_name || "",
    minVersion: min,
    url: (env.PUBLIC_BASE || "https://account.sourovstore.dev") + "/download",
    sha256: cfg.apk_sha256 || "",
    sizeBytes: mhCfgNum(cfg, "apk_size"),
    notes: cfg.release_notes || "",
    // mandatory \u09a4\u0996\u09a8\u0987, \u09af\u0996\u09a8 \u098f\u0987 \u09ab\u09cb\u09a8\u09c7\u09b0 \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u09b8\u09c0\u09ae\u09be\u09b0 \u09a8\u09bf\u099a\u09c7 \u09ac\u09be \u09b0\u09bf\u09b2\u09bf\u099c\u099f\u09be\u0987 \u09ac\u09be\u09a7\u09cd\u09af\u09a4\u09be\u09ae\u09c2\u09b2\u0995 \u0998\u09cb\u09b7\u09bf\u09a4
    mandatory: String(cfg.update_mandatory || "0") === "1" || (min > 0 && mine > 0 && mine < min),
  });
}

/**
 * GET /download \u2014 APK \u09a8\u09bf\u099c\u09c7\u0987, \u09b8\u09b0\u09be\u09b8\u09b0\u09bf \u0986\u09ae\u09be\u09a6\u09c7\u09b0 \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0 \u09a5\u09c7\u0995\u09c7\u0964
 * =============================================================================
 * \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09a8\u09bf\u09af\u09bc\u09ae: \u0993\u09af\u09bc\u09c7\u09ac\u09c7 \u0995\u09cb\u09a8\u09cb \u09aa\u09c7\u099c \u09a5\u09be\u0995\u09ac\u09c7 \u09a8\u09be, \u0995\u09cb\u09a8\u09cb \u09a4\u09c3\u09a4\u09c0\u09af\u09bc \u09aa\u0995\u09cd\u09b7\u09c7\u09b0 \u09b2\u09bf\u0982\u0995 \u09a8\u09af\u09bc,
 * \u0986\u09b0 \u09ab\u09be\u0987\u09b2\u099f\u09be \u0995\u09cb\u09a5\u09be\u0993 \u09aa\u09be\u09ac\u09b2\u09bf\u0995 \u09a5\u09be\u0995\u09ac\u09c7 \u09a8\u09be\u0964 \u09a4\u09be\u0987 APK \u099c\u09ae\u09be \u09a5\u09be\u0995\u09c7 \u09a4\u09be\u0981\u09b0\u0987 Cloudflare KV-\u09a4\u09c7
 * (\u09aa\u09cd\u09b0\u09be\u0987\u09ad\u09c7\u099f), \u0986\u09b0 \u098f\u0987 \u098f\u0995\u099f\u09be\u0987 \u09b2\u09bf\u0982\u0995 \u09b8\u09c7\u099f\u09be \u09ab\u09cb\u09a8\u09c7 \u09aa\u09be\u09a0\u09be\u09af\u09bc\u0964 \u0995\u09cb\u09a8\u09cb HTML, \u0995\u09cb\u09a8\u09cb \u09a4\u09be\u09b2\u09bf\u0995\u09be,
 * \u0995\u09cb\u09a8\u09cb \u09a1\u09bf\u09b0\u09c7\u0995\u09cd\u099f\u09b0\u09bf \u2014 \u09b6\u09c1\u09a7\u09c1 \u09ab\u09be\u0987\u09b2\u0964
 *
 * \u099f\u09c1\u0995\u09b0\u09cb \u0995\u09b0\u09c7 \u09b0\u09be\u0996\u09be APK (`apk_parts`, \u09e8\u09e6\u09e8\u09ec-\u09e6\u09ef-\u09e7\u09ea)
 * -----------------------------------------------------------------------------
 * `apk_parts = 0` (\u09a1\u09bf\u09ab\u09b2\u09cd\u099f) \u09b9\u09b2\u09c7 \u0986\u0997\u09c7\u09b0 \u09ae\u09a4\u09cb\u0987 \u098f\u0995\u099f\u09be\u0987 KV \u0995\u09c0 (`apk_key`) \u09aa\u09be\u09a0\u09be\u09a8\u09cb \u09b9\u09af\u09bc\u0964
 * `apk_parts = N` \u09b9\u09b2\u09c7 \u09ab\u09be\u0987\u09b2\u099f\u09be `apk_key.p1 \u2026 apk_key.pN` \u2014 \u0995\u09cd\u09b0\u09ae\u09c7 \u099c\u09cb\u09a1\u09bc\u09be \u09a6\u09bf\u09af\u09bc\u09c7 \u098f\u0995\u099f\u09be\u0987
 * \u09a7\u09be\u09b0\u09be \u09b9\u09bf\u09b8\u09c7\u09ac\u09c7 \u09af\u09be\u09af\u09bc\u0964 \u0995\u09be\u09b0\u09a3: APK KV-\u09a4\u09c7 \u09a4\u09cb\u09b2\u09be \u09b9\u09af\u09bc Cloudflare API \u09a6\u09bf\u09af\u09bc\u09c7, \u0986\u09b0 \u09b8\u09c7\u0987 \u09aa\u09a5\u09c7 \u098f\u0995
 * \u09b0\u09bf\u0995\u09cb\u09af\u09bc\u09c7\u09b8\u09cd\u099f\u09c7 \u09e7 MB-\u09b0 \u09ac\u09c7\u09b6\u09bf \u09aa\u09be\u09a0\u09be\u09a8\u09cb \u09af\u09be\u09af\u09bc \u09a8\u09be; \u09a4\u09be\u0987 \u0986\u09aa\u09b2\u09cb\u09a1\u099f\u09be \u099f\u09c1\u0995\u09b0\u09cb \u09b9\u09af\u09bc\u0964 \u098f\u0996\u09be\u09a8\u09c7 \u0995\u09cb\u09a8\u09cb \u09b2\u09c7\u0996\u09be\u09b0
 * \u09aa\u09a5 \u09af\u09c1\u0995\u09cd\u09a4 \u09b9\u09af\u09bc\u09a8\u09bf \u2014 KV-\u09a4\u09c7 \u09b2\u09c7\u0996\u09be \u0986\u0997\u09c7\u09b0 \u09ae\u09a4\u09cb\u0987 \u0995\u09c7\u09ac\u09b2 Cloudflare API \u09a6\u09bf\u09af\u09bc\u09c7 \u09b9\u09af\u09bc (\u09aa\u09c1\u09b0\u09a8\u09cb
 * `/v1/app/import` \u09ab\u09c7\u09b0\u09be\u09a8\u09cb \u09b9\u09af\u09bc\u09a8\u09bf, \u0993\u099f\u09be \u09ea\u09e6\u09ea-\u0987 \u09a5\u09be\u0995\u09c7)\u0964
 */
export async function appDownload(request, env) {
  const cfg = await mhConfig(env);
  const key = cfg.apk_key || "current.apk";
  if (!env.APK) return new Response("Not found", { status: 404 });
  const name = `MovieHouse-${cfg.latest_name || "latest"}.apk`;
  const headers = {
    "content-type": "application/vnd.android.package-archive",
    "content-disposition": `attachment; filename="${name}"`,
    "cache-control": "public, max-age=300",
    "x-content-type-options": "nosniff",
    "x-robots-tag": "noindex, nofollow",
  };
  const size = mhCfgNum(cfg, "apk_size");
  if (size > 0) headers["content-length"] = String(size);

  const parts = mhCfgNum(cfg, "apk_parts");
  if (parts > 0) {
    const names = [];
    for (let i = 1; i <= parts; i++) names.push(`${key}.p${i}`);
    // \u09b8\u09ac \u099f\u09c1\u0995\u09b0\u09cb \u0986\u099b\u09c7 \u0995\u09bf \u09a8\u09be \u0986\u0997\u09c7 \u09a6\u09c7\u0996\u09c7 \u09a8\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09af\u09bc \u2014 \u098f\u0995\u099f\u09be\u0993 \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u098f\u0995\u099f\u09be \u09ac\u09be\u0987\u099f\u0993 \u09aa\u09be\u09a0\u09be\u09a8\u09cb
    // \u09b9\u09af\u09bc \u09a8\u09be, \u09a8\u0987\u09b2\u09c7 \u09ab\u09cb\u09a8\u09c7 \u0985\u09b0\u09cd\u09a7\u09c7\u0995 \u09ab\u09be\u0987\u09b2 \u09a8\u09c7\u09ae\u09c7 \u0987\u09a8\u09b8\u09cd\u099f\u09b2 \u09ad\u09c7\u0999\u09c7 \u09af\u09c7\u09a4\u0964
    const have = new Set();
    let cursor = undefined;
    for (let guard = 0; guard < 10; guard++) {
      const page = await env.APK.list({ prefix: key + ".p", cursor });
      for (const k of page.keys || []) have.add(k.name);
      if (page.list_complete || !page.cursor) break;
      cursor = page.cursor;
    }
    if (!names.every((n) => have.has(n))) return new Response("Not found", { status: 404 });
    if (request.method === "HEAD") return new Response(null, { headers });
    // \u099f\u09c1\u0995\u09b0\u09cb\u0997\u09c1\u09b2\u09cb \u098f\u0995\u099f\u09be\u09b0 \u09aa\u09b0 \u098f\u0995\u099f\u09be \u09aa\u09be\u09a0\u09be\u09a8\u09cb \u09b9\u09af\u09bc \u2014 \u098f\u0995\u09b8\u09be\u09a5\u09c7 \u09b8\u09b0\u09cd\u09ac\u09cb\u099a\u09cd\u099a \u098f\u0995\u099f\u09be \u099f\u09c1\u0995\u09b0\u09cb \u09ae\u09c7\u09ae\u09cb\u09b0\u09bf\u09a4\u09c7\u0964
    // \u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09ec: \u09b8\u09be\u09a7\u09be\u09b0\u09a3 TransformStream-\u098f Workers `content-length` \u09ab\u09c7\u09b2\u09c7 \u09a6\u09bf\u09af\u09bc\u09c7 chunked
    // \u09aa\u09be\u09a0\u09be\u09af\u09bc \u2014 \u09ab\u09cb\u09a8\u09c7\u09b0 \u0986\u09aa\u09a1\u09c7\u099f-\u09aa\u09b0\u09cd\u09a6\u09be \u09a4\u0996\u09a8 \u09ae\u09cb\u099f \u0986\u0995\u09be\u09b0 \u099c\u09be\u09a8\u09c7 \u09a8\u09be \u09ac\u09b2\u09c7 \u09e6%-\u098f \u0986\u099f\u0995\u09c7 \u09a5\u09be\u0995\u09a4 (\u09a8\u09be\u09ae\u09be \u099a\u09b2\u09a4,
    // \u09b6\u09c1\u09a7\u09c1 \u09b6\u09a4\u09be\u0982\u09b6 \u09a6\u09c7\u0996\u09be\u09a4 \u09a8\u09be)\u0964 FixedLengthStream \u09a6\u09bf\u09b2\u09c7 \u09b9\u09c7\u09a1\u09be\u09b0\u099f\u09be \u09a5\u09be\u0995\u09c7, \u09b6\u09a4\u09be\u0982\u09b6 \u099a\u09b2\u09c7\u0964
    const { readable, writable } =
      size > 0 ? new FixedLengthStream(size) : new TransformStream();
    const w = writable.getWriter();
    (async () => {
      try {
        for (const n of names) {
          const buf = await env.APK.get(n, "arrayBuffer");
          if (!buf) throw new Error("missing " + n);
          await w.write(new Uint8Array(buf));
        }
        await w.close();
      } catch (e) {
        try {
          await w.abort(e);
        } catch {
          /* \u0995\u09cd\u09b2\u09be\u09af\u09bc\u09c7\u09a8\u09cd\u099f \u0986\u0997\u09c7\u0987 \u099a\u09b2\u09c7 \u0997\u09c7\u099b\u09c7 */
        }
      }
    })();
    return new Response(readable, { headers });
  }

  const obj = await env.APK.get(key, "stream");
  if (!obj) return new Response("Not found", { status: 404 });
  // HEAD-\u098f \u09b6\u09c1\u09a7\u09c1 \u09b9\u09c7\u09a1\u09be\u09b0 \u2014 \u0985\u09cd\u09af\u09be\u09aa \u0986\u0995\u09be\u09b0 \u099c\u09be\u09a8\u09a4\u09c7 \u098f\u099f\u09be\u0987 \u09ac\u09cd\u09af\u09ac\u09b9\u09be\u09b0 \u0995\u09b0\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7
  if (request.method === "HEAD") return new Response(null, { headers });
  return new Response(obj, { headers });
}

/**
 * GET /tv \u2014 MovieHouse TV \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 APK (\u09ae\u09be\u09b2\u09bf\u0995, \u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09e7)\u0964
 * =============================================================================
 * \u09ab\u09cb\u09a8\u09c7\u09b0 `/download`-\u098f\u09b0 \u09ae\u09a4\u09cb\u0987: \u09ab\u09be\u0987\u09b2 \u09a5\u09be\u0995\u09c7 \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09aa\u09cd\u09b0\u09be\u0987\u09ad\u09c7\u099f KV-\u09a4\u09c7, \u098f\u0987 \u09b2\u09bf\u0982\u0995 \u09b6\u09c1\u09a7\u09c1
 * \u09ab\u09be\u0987\u09b2\u099f\u09be\u0987 \u09aa\u09be\u09a0\u09be\u09af\u09bc \u2014 \u0995\u09cb\u09a8\u09cb HTML \u09aa\u09c7\u099c \u09a8\u09c7\u0987\u0964 TV-\u09b0 \u09b0\u09bf\u09ae\u09cb\u099f\u09c7 \u099f\u09be\u0987\u09aa \u0995\u09b0\u09be \u09b8\u09b9\u099c, \u09a4\u09be\u0987 \u099b\u09cb\u099f \u09aa\u09a5
 * `/tv` (\u0986\u09b0 `/download/tv`)\u0964
 *
 * \u0995\u09cb\u09a8 \u09ab\u09be\u0987\u09b2 \u09af\u09be\u09ac\u09c7 \u09b8\u09c7\u099f\u09be \u09a0\u09bf\u0995 \u0995\u09b0\u09c7 KV-\u09b0 `tv/latest.json`:
 *   {"key":"tv/MovieHouse-TV-1.1.0-2.apk","parts":6,"name":"1.1.0","code":2,"size":N,"sha256":"\u2026"}
 * `parts = N` \u09b9\u09b2\u09c7 \u09ab\u09be\u0987\u09b2\u099f\u09be `key.p1 \u2026 key.pN` \u099f\u09c1\u0995\u09b0\u09cb\u09af\u09bc \u09a5\u09be\u0995\u09c7 (Cloudflare API \u09a6\u09bf\u09af\u09bc\u09c7 \u09a4\u09cb\u09b2\u09be\u09b0
 * \u09b8\u09c0\u09ae\u09be\u09b0 \u0995\u09be\u09b0\u09a3\u09c7) \u2014 \u09ab\u09cb\u09a8\u09c7\u09b0 `apk_parts`-\u098f\u09b0 \u09ae\u09a4\u09cb\u0987 \u0995\u09cd\u09b0\u09ae\u09c7 \u099c\u09cb\u09a1\u09bc\u09be \u09a6\u09bf\u09af\u09bc\u09c7 \u09aa\u09be\u09a0\u09be\u09a8\u09cb \u09b9\u09af\u09bc, \u0986\u09b0 \u098f\u0995\u099f\u09be\u0993
 * \u099f\u09c1\u0995\u09b0\u09cb \u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 \u098f\u0995\u099f\u09be \u09ac\u09be\u0987\u099f\u0993 \u09aa\u09be\u09a0\u09be\u09a8\u09cb \u09b9\u09af\u09bc \u09a8\u09be\u0964 `parts = 0` \u09b9\u09b2\u09c7 \u098f\u0995\u099f\u09be\u0987 \u0995\u09c0 `key`\u0964
 * \u09ab\u09cb\u09a8\u09c7\u09b0 app_config / `/v1/app/latest` / `/download` \u098f\u0996\u09be\u09a8\u09c7 \u098f\u0995\u099f\u09c1\u0993 \u099b\u09cb\u0981\u09af\u09bc\u09be \u09b9\u09af\u09bc \u09a8\u09be,
 * \u09a4\u09be\u0987 \u09ab\u09cb\u09a8\u09c7\u09b0 \u0995\u09cb\u09a8\u09cb \u0987\u0989\u099c\u09be\u09b0 \u098f\u09a4\u09c7 \u0995\u09cb\u09a8\u09cb \u09aa\u09b0\u09bf\u09ac\u09b0\u09cd\u09a4\u09a8 \u09a6\u09c7\u0996\u09c7 \u09a8\u09be\u0964
 */
export async function appDownloadTv(request, env) {
  const nf = () => new Response("Not found", { status: 404 });
  if (!env.APK) return nf();
  let meta = null;
  try {
    meta = await env.APK.get("tv/latest.json", "json");
  } catch {
    meta = null;
  }
  if (!meta || typeof meta.key !== "string" || !meta.key.startsWith("tv/")) return nf();
  const headers = {
    "content-type": "application/vnd.android.package-archive",
    "content-disposition": `attachment; filename="MovieHouse-TV-${String(meta.name || "latest").replace(/[^0-9A-Za-z._-]/g, "")}.apk"`,
    "cache-control": "public, max-age=300",
    "x-content-type-options": "nosniff",
    "x-robots-tag": "noindex, nofollow",
  };
  const size = Number(meta.size || 0);
  if (Number.isFinite(size) && size > 0) headers["content-length"] = String(size);
  const parts = Math.floor(Number(meta.parts || 0));
  if (parts > 0 && parts <= 50) {
    const names = [];
    for (let i = 1; i <= parts; i++) names.push(`${meta.key}.p${i}`);
    const have = new Set();
    let cursor = undefined;
    for (let guard = 0; guard < 10; guard++) {
      const page = await env.APK.list({ prefix: meta.key + ".p", cursor });
      for (const k of page.keys || []) have.add(k.name);
      if (page.list_complete || !page.cursor) break;
      cursor = page.cursor;
    }
    if (!names.every((n) => have.has(n))) return nf();
    if (request.method === "HEAD") return new Response(null, { headers });
    const { readable, writable } = new TransformStream();
    const w = writable.getWriter();
    (async () => {
      try {
        for (const n of names) {
          const buf = await env.APK.get(n, "arrayBuffer");
          if (!buf) throw new Error("missing " + n);
          await w.write(new Uint8Array(buf));
        }
        await w.close();
      } catch (e) {
        try {
          await w.abort(e);
        } catch {
          /* \u0995\u09cd\u09b2\u09be\u09af\u09bc\u09c7\u09a8\u09cd\u099f \u0986\u0997\u09c7\u0987 \u099a\u09b2\u09c7 \u0997\u09c7\u099b\u09c7 */
        }
      }
    })();
    return new Response(readable, { headers });
  }
  if (parts !== 0) return nf();
  const obj = await env.APK.get(meta.key, "stream");
  if (!obj) return nf();
  if (request.method === "HEAD") {
    try {
      await obj.cancel();
    } catch {
      /* \u0995\u09bf\u099b\u09c1 \u0995\u09b0\u09be\u09b0 \u09a8\u09c7\u0987 */
    }
    return new Response(null, { headers });
  }
  return new Response(obj, { headers });
}

/**
 * PUT /v1/app/import \u2014 \u09ac\u09a8\u09cd\u09a7 (\u09e8\u09e6\u09e8\u09ec-\u09e6\u09ef-\u09e6\u09ef, \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09b8\u09bf\u09a6\u09cd\u09a7\u09be\u09a8\u09cd\u09a4)\u0964
 * =============================================================================
 * \u098f\u099f\u09be \u098f\u0995\u09b8\u09ae\u09af\u09bc KV-\u09a4\u09c7 base64 \u099f\u09c1\u0995\u09b0\u09cb \u099c\u09cb\u09a1\u09bc\u09be \u09a6\u09bf\u09af\u09bc\u09c7 APK \u09ac\u09b8\u09be\u09a4, \u09b6\u09c1\u09a7\u09c1 `IMPORT_TOKEN` \u099c\u09be\u09a8\u09be
 * \u09a5\u09be\u0995\u09b2\u09c7\u0987\u0964 \u0995\u09bf\u09a8\u09cd\u09a4\u09c1 \u099f\u09cb\u0995\u09c7\u09a8\u099f\u09be \u099c\u09be\u09a8\u09be \u09a5\u09be\u0995\u09b2\u09c7 `{"parts":[],"key":"current.apk"}` \u09aa\u09be\u09a0\u09bf\u09af\u09bc\u09c7\u0987
 * \u09b2\u09be\u0987\u09ad APK-\u099f\u09be \u09b6\u09c2\u09a8\u09cd\u09af \u09ac\u09be\u0987\u099f \u0995\u09b0\u09c7 \u09a6\u09c7\u0993\u09af\u09bc\u09be \u09af\u09c7\u09a4 \u2014 \u09a4\u0996\u09a8 `/download` \u09ad\u09be\u0999\u09a4, \u0995\u09cb\u09a8\u09cb \u09ab\u09cb\u09a8 \u0986\u09b0
 * \u0986\u09aa\u09a1\u09c7\u099f \u09a8\u09bf\u09a4\u09c7 \u09aa\u09be\u09b0\u09a4 \u09a8\u09be\u0964 \u09b0\u09bf\u09b2\u09bf\u099c \u09aa\u09cd\u09b0\u0995\u09be\u09b6\u09c7\u09b0 \u0986\u09b8\u09b2 \u09aa\u09a5 \u098f\u099f\u09be \u0995\u0996\u09a8\u09cb\u0987 \u099b\u09bf\u09b2 \u09a8\u09be; \u09b8\u09c7\u099f\u09be
 * `ops/publish_release.py`, \u09af\u09be Cloudflare API \u09a6\u09bf\u09af\u09bc\u09c7 \u09b8\u09b0\u09be\u09b8\u09b0\u09bf KV-\u09a4\u09c7 \u09a4\u09cb\u09b2\u09c7\u0964
 *
 * \u09a4\u09be\u0987 \u09b0\u09be\u0989\u099f\u099f\u09be \u09a4\u09c1\u09b2\u09c7 \u09a6\u09c7\u0993\u09af\u09bc\u09be \u09b9\u09b2\u09cb \u098f\u09ac\u0982 \u09ab\u09be\u0982\u09b6\u09a8\u099f\u09be \u09b8\u09ac\u09b8\u09ae\u09af\u09bc 404 \u09a6\u09c7\u09af\u09bc\u0964 `IMPORT_TOKEN`
 * \u09ac\u09be\u0987\u09a8\u09cd\u09a1\u09bf\u0982\u099f\u09be\u0993 mh-account \u09a5\u09c7\u0995\u09c7 \u09ae\u09c1\u099b\u09c7 \u09ab\u09c7\u09b2\u09be\u0987 \u09a8\u09bf\u09af\u09bc\u09ae \u2014 \u0995\u09cb\u09a1 \u0986\u09b0 \u0993\u099f\u09be \u09aa\u09a1\u09bc\u09c7 \u09a8\u09be\u0964
 */
export async function appImport() {
  return new Response("Not found", { status: 404 });
}

export function appRoute(request, env, p) {
  if (p === "/v1/app/latest" && request.method === "GET") return appLatest(request, env);
  if ((p === "/download" || p === "/download/") && (request.method === "GET" || request.method === "HEAD")) {
    return appDownload(request, env);
  }
  const lp = p.toLowerCase();
  if ((lp === "/tv" || lp === "/download/tv") && (request.method === "GET" || request.method === "HEAD")) {
    return appDownloadTv(request, env);
  }
  return null;
}

export default { appRoute, appLatest, appLatestTv, appDownload, appDownloadTv, appImport, mhVersionGate, mhAppVersion, mhMinVersion, mhTvRelease, mhIsTv };