/**
 * MovieHouse Account Worker (`mh-account`)
 * =============================================================================
 * \u0995\u09c7\u09a8 \u0986\u09b2\u09be\u09a6\u09be worker?
 *   moviehouse-api \u09b2\u09be\u0987\u09ad \u099a\u09b2\u099b\u09c7 \u098f\u09ac\u0982 \u09a4\u09be\u09b0 \u09b8\u09cb\u09b0\u09cd\u09b8 \u09b0\u09bf\u09aa\u09cb\u09b0\u09cd \u09ad\u09be\u09b0\u09cd\u09b8\u09a8\u09c7\u09b0 \u099a\u09c7\u09af\u09bc\u09c7 \u098f\u0997\u09bf\u09af\u09bc\u09c7 \u0986\u099b\u09c7 \u2014
 *   \u0993\u0996\u09be\u09a8\u09c7 \u09b9\u09be\u09a4 \u09a6\u09bf\u09b2\u09c7 \u09b0\u09cb\u09b2\u09ac\u09cd\u09af\u09be\u0995\u09c7\u09b0 \u099d\u09c1\u0981\u0995\u09bf (R-4)\u0964 \u09a4\u09be\u0987 accounts + downloads \u098f\u0995\u09c7\u09ac\u09be\u09b0\u09c7
 *   \u0986\u09b2\u09be\u09a6\u09be worker-\u098f, \u0986\u09b2\u09be\u09a6\u09be \u09b9\u09cb\u09b8\u09cd\u099f\u09c7\u0964 moviehouse-api-\u098f\u09b0 \u098f\u0995\u099f\u09be \u09ac\u09be\u0987\u099f\u0993 \u09ac\u09a6\u09b2\u09be\u09af\u09bc \u09a8\u09be\u0964
 *   \u09aa\u09b0\u09c7 \u09b8\u09cb\u09b0\u09cd\u09b8 \u09b8\u09bf\u0999\u09cd\u0995 \u09b9\u09b2\u09c7 \u099a\u09be\u0987\u09b2\u09c7 \u09a6\u09c1\u0987 \u09b2\u09be\u0987\u09a8\u09c7 \u09ae\u09c2\u09b2 worker-\u098f \u09ae\u09be\u09b0\u09cd\u099c \u0995\u09b0\u09be \u09af\u09be\u09ac\u09c7\u0964
 *
 * \u09b0\u09c1\u099f:
 *   /v1/auth/*        \u2014 auth.js       (\u09b8\u09be\u0987\u09a8 \u0986\u09aa / \u09b8\u09be\u0987\u09a8 \u0987\u09a8 / OTP / \u09a1\u09bf\u09ad\u09be\u0987\u09b8)
 *   /v1/downloads/*   \u2014 downloads.js  (\u0985\u09ab\u09b2\u09be\u0987\u09a8 \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1 \u0985\u09a8\u09c1\u09ae\u09cb\u09a6\u09a8 \u0993 \u09b9\u09bf\u09b8\u09be\u09ac)
 *   /admin, /v1/admin/* \u2014 admin.js (\u09b2\u09c1\u0995\u09be\u09a8\u09cb \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2, \u09b6\u09c1\u09a7\u09c1 ADMIN_EMAILS)
 *   /assets/logo.png  \u2014 \u0987\u09ae\u09c7\u0987\u09b2\u09c7 \u09ac\u09cd\u09af\u09ac\u09b9\u09c3\u09a4 \u0986\u09b8\u09b2 \u0985\u09cd\u09af\u09be\u09aa \u0986\u0987\u0995\u09a8
 *   /v1/account/health\u2014 \u09b8\u09cd\u099f\u09cd\u09af\u09be\u099f\u09be\u09b8 (\u0995\u09cb\u09a8 \u09ab\u09cd\u09b2\u09cd\u09af\u09be\u0997 \u099a\u09be\u09b2\u09c1, D1 \u09a0\u09bf\u0995 \u0986\u099b\u09c7 \u0995\u09bf\u09a8\u09be)
 */

import { authRoute, mhSessionCheck } from "./auth.js";
import { downloadsRoute } from "./downloads.js";
import { mhLogoResponse, MH_BRAND } from "./brand-assets.js";
import { mhSecret } from "./secrets.js";
import { adminRoute, adAdminList } from "./admin.js";
import { appRoute, mhVersionGate } from "./app.js";
import { progressRoute } from "./progress.js";
import { listRoute } from "./list.js";
import { tvlinkRoute } from "./tvlink.js";
import { activityRoute } from "./activity.js";
import { mhStoreEnv, mhStoreModeNow } from "./store-remote.js";

const BUILD = "mh-account-2026-10-13-failover1";

/**
 * \u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09ec: D1-\u098f\u09b0 \u09a6\u09c8\u09a8\u09bf\u0995 \u09b2\u09c7\u0996\u09be\u09b0 \u09b8\u09c0\u09ae\u09be \u09aa\u09c7\u09b0\u09cb\u09b2\u09c7 \u09aa\u09cd\u09b0\u09a4\u09bf\u099f\u09be \u09b2\u09c7\u0996\u09be `D1_ERROR \u2026 daily row write limit`
 * \u099b\u09c1\u09a1\u09bc\u09a4, \u0986\u09b0 worker-\u098f\u09b0 \u09ac\u09be\u0987\u09b0\u09c7 \u0997\u09bf\u09af\u09bc\u09c7 Cloudflare-\u098f\u09b0 1101 HTML \u09aa\u09be\u09a4\u09be \u09b9\u09af\u09bc\u09c7 \u09ab\u09cb\u09a8\u09c7 "Could not reach
 * MovieHouse. Check your connection." \u09a6\u09c7\u0996\u09be\u09a4 \u2014 \u0987\u0989\u099c\u09be\u09b0 \u09ad\u09be\u09ac\u09a4 \u09a8\u09bf\u099c\u09c7\u09b0 \u09a8\u09c7\u099f \u0996\u09be\u09b0\u09be\u09aa\u0964 \u098f\u0996\u09a8 \u098f\u09ae\u09a8 \u0995\u09bf\u099b\u09c1
 * \u0998\u099f\u09b2\u09c7 \u0985\u09cd\u09af\u09be\u09aa \u09af\u09c7 \u099b\u09be\u0981\u099a \u099a\u09c7\u09a8\u09c7 \u09b8\u09c7\u099f\u09be\u0987 \u09af\u09be\u09af\u09bc: `maintenance` + \u098f\u0995\u099f\u09be \u09ae\u09be\u09a8\u09c1\u09b7\u09c7\u09b0 \u09ad\u09be\u09b7\u09be\u09b0 \u09ac\u09be\u09b0\u09cd\u09a4\u09be (503)\u0964
 * \u0985\u09a8\u09cd\u09af \u09af\u09c7\u0995\u09cb\u09a8\u09cb \u0985\u099c\u09be\u09a8\u09be \u09a4\u09cd\u09b0\u09c1\u099f\u09bf\u0993 HTML \u09a8\u09af\u09bc, JSON 500 \u2014 \u0985\u09cd\u09af\u09be\u09aa \u0985\u09a8\u09cd\u09a4\u09a4 \u09aa\u09be\u09b0\u09cd\u09b8 \u0995\u09b0\u09a4\u09c7 \u09aa\u09be\u09b0\u09c7\u0964
 */
const mhIsQuotaError = (e) => /row write limit|exceeded D1|D1_EXCEEDED|free tier/i.test(String(e?.message || e));

function mhErrorResponse(e) {
  const quota = mhIsQuotaError(e);
  const body = quota
    ? {
        ok: false,
        error: "maintenance",
        errorCode: "maintenance",
        message: "MovieHouse is busy right now. Please try again in a few minutes.",
        retryInMs: 10 * 60 * 1000,
      }
    : { ok: false, error: "server_error", errorCode: "server_error" };
  return new Response(JSON.stringify(body), {
    status: quota ? 503 : 500,
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "no-store",
      "access-control-allow-origin": "*",
      ...(quota ? { "retry-after": "600" } : {}),
    },
  });
}

/**
 * Android App Links (2026-10-05). The TV's QR holds `https://account.sourovstore.dev/link?c=\u2026`;
 * with this file in place Android opens that link straight in the MovieHouse app when it is
 * installed (any scanner, any camera), and in the browser otherwise. Same package and
 * signing certificate as share.sourovstore.dev. The debug build has another certificate and
 * is not listed on purpose.
 */
const APP_LINKS = JSON.stringify([{
  relation: ["delegate_permission/common.handle_all_urls"],
  target: {
    namespace: "android_app",
    package_name: "dev.sourovstore.moviehouse",
    sha256_cert_fingerprints: [
      "05:CA:9A:AC:9C:3F:AE:5D:44:04:30:14:DB:76:38:AD:81:22:D7:67:C2:4A:1A:68:C9:03:F3:27:6E:CF:F5:77",
    ],
  },
}]);

export default {
  async fetch(request, env, ctx) {
    try {
      // store_mode (APK KV): "remote" = the CF1 copy of the accounts DB (store-remote.js), else the normal D1
      return await mhFetch(request, await mhStoreEnv(env), ctx);
    } catch (e) {
      console.error("mh-account unhandled:", String(e?.message || e));
      return mhErrorResponse(e);
    }
  },
};

async function mhFetch(request, env, ctx) {
    const url = new URL(request.url);
    const p = url.pathname.replace(/\/+$/, "") || "/";

    if (p === "/assets/logo.png") return mhLogoResponse();
    if (p === "/.well-known/assetlinks.json")
      return new Response(APP_LINKS, {
        headers: { "content-type": "application/json", "cache-control": "public, max-age=3600" },
      });

    /**
     * \u09b8\u09cd\u09ac\u09be\u09b8\u09cd\u09a5\u09cd\u09af \u09aa\u09b0\u09c0\u0995\u09cd\u09b7\u09be\u0964 \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u09a8\u09bf\u09af\u09bc\u09ae: \u09ac\u09be\u0987\u09b0\u09c7\u09b0 \u0995\u09c7\u0989 \u09af\u09c7\u09a8 \u09b8\u09be\u09b0\u09cd\u09ad\u09be\u09b0 \u09b8\u09ae\u09cd\u09aa\u09b0\u09cd\u0995\u09c7 \u0995\u09bf\u099b\u09c1
     * \u099c\u09be\u09a8\u09a4\u09c7 \u09a8\u09be \u09aa\u09be\u09b0\u09c7\u0964 \u09a4\u09be\u0987 \u09b8\u09be\u09a7\u09be\u09b0\u09a3 \u0995\u09c7\u0989 \u09a6\u09c7\u0996\u09b2\u09c7 \u09b6\u09c1\u09a7\u09c1 `{"ok":true}`; \u09aa\u09c1\u09b0\u09cb \u09ac\u09bf\u09ac\u09b0\u09a3
     * \u09a4\u0996\u09a8\u0987, \u09af\u0996\u09a8 OPS_TOKEN \u09b9\u09c7\u09a1\u09be\u09b0\u09c7 \u09ae\u09c7\u09b2\u09c7 (\u09b6\u09c1\u09a7\u09c1 \u0986\u09ae\u09b0\u09be \u099c\u09be\u09a8\u09bf)\u0964
     */
    if (p === "/v1/account/health" || p === "/") {
      const ops = env.OPS_TOKEN || "";
      const given = request.headers.get("x-ops-token") || "";
      if (!ops || given !== ops) {
        return new Response(JSON.stringify({ ok: true }), {
          headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" },
        });
      }
      let d1 = "unknown";
      try {
        const r = await env.STORE.prepare("SELECT COUNT(*) AS n FROM users").first();
        d1 = `ok users=${r.n}`;
      } catch (e) {
        d1 = "error: " + (e.message || String(e)).slice(0, 120);
      }
      let apk = "none";
      try {
        if (env.APK) apk = (await env.APK.get("current.apk", "stream")) ? "ok" : "empty";
      } catch {
        apk = "error";
      }
      return new Response(
        JSON.stringify({
          service: "MovieHouse Account",
          build: BUILD,
          brand: MH_BRAND.name,
          auth: env.USE_AUTH === "1",
          downloads: env.USE_DOWNLOADS === "1",
          turnstile: !!(await mhSecret(env, "TURNSTILE_SECRET")),
          mail: (await mhSecret(env, "BREVO_API_KEY"))
            ? `ok (${env.MAIL_FROM || "?"})`
            : "missing BREVO_API_KEY",
          admin: env.USE_ADMIN === "1" ? adAdminList(env).length : false,
          apk,
          d1,
          store: mhStoreModeNow(),
          time: new Date().toISOString(),
        }, null, 2),
        { headers: { "content-type": "application/json; charset=utf-8", "cache-control": "no-store" } }
      );
    }

    // TV-\u09a4\u09c7 \u09ab\u09cb\u09a8 \u09a6\u09bf\u09af\u09bc\u09c7 \u09b8\u09be\u0987\u09a8-\u0987\u09a8 (\u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09e7): /link \u09aa\u09c7\u099c \u0986\u09b0 /v1/tvlink/* \u2014 tvlink.js\u0964
    // \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u0997\u09c7\u099f\u09c7\u09b0 \u09ac\u09be\u0987\u09b0\u09c7 (\u09ac\u09cd\u09b0\u09be\u0989\u099c\u09be\u09b0 \u0995\u09cb\u09a8\u09cb \u0985\u09cd\u09af\u09be\u09aa \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u09aa\u09be\u09a0\u09be\u09af\u09bc \u09a8\u09be); \u09ad\u09c7\u09a4\u09b0\u09c7 \u09b6\u09c1\u09a7\u09c1
    // auth.js-\u098f\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u09b0\u09c1\u099f\u0997\u09c1\u09b2\u09cb\u0987 \u09a1\u09be\u0995\u09be \u09b9\u09af\u09bc, \u09a4\u09be\u0987 \u09b8\u09ac \u09a8\u09bf\u09af\u09bc\u09ae \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09ae\u09a4\u09cb\u0987 \u0996\u09be\u099f\u09c7\u0964
    {
      const lp = p.toLowerCase();
      if (lp === "/link" || lp === "/tv/link" || p.startsWith("/v1/tvlink/")) {
        const tl = await tvlinkRoute(request, env, ctx, p);
        if (tl) return tl;
      }
    }

    // \u0985\u09cd\u09af\u09be\u09aa \u09b0\u09bf\u09b2\u09bf\u099c / \u0986\u09aa\u09a1\u09c7\u099f (auth \u09b2\u09be\u0997\u09c7 \u09a8\u09be, \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u0997\u09c7\u099f\u09c7\u09b0 \u09ac\u09be\u0987\u09b0\u09c7 \u2014 \u09a8\u0987\u09b2\u09c7 \u09aa\u09c1\u09b0\u09a8\u09cb \u0985\u09cd\u09af\u09be\u09aa
    // \u0986\u09aa\u09a1\u09c7\u099f\u09c7\u09b0 \u0996\u09ac\u09b0\u0987 \u099c\u09be\u09a8\u09a4\u09c7 \u09aa\u09be\u09b0\u09a4 \u09a8\u09be)
    const appRes = appRoute(request, env, p);
    if (appRes) return appRes;

    // \u0985\u09cd\u09af\u09be\u09a1\u09ae\u09bf\u09a8 \u09aa\u09cd\u09af\u09be\u09a8\u09c7\u09b2 \u098f\u0996\u09a8 \u09b8\u09ae\u09cd\u09aa\u09c2\u09b0\u09cd\u09a3 \u0985\u09cd\u09af\u09be\u09aa\u09c7\u09b0 \u09ad\u09c7\u09a4\u09b0\u09c7 \u2014 \u098f\u0996\u09be\u09a8\u09c7 \u09b6\u09c1\u09a7\u09c1 JSON API\u0964
    if (p.startsWith("/v1/admin")) return adminRoute(request, env, ctx, p);

    // moviehouse-api \u099c\u09bf\u099c\u09cd\u099e\u09c7\u09b8 \u0995\u09b0\u09c7 "\u098f\u0987 \u09b8\u09c7\u09b6\u09a8\u099f\u09be \u09b8\u09a4\u09cd\u09af\u09bf?" \u2014 \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u0997\u09c7\u099f\u09c7\u09b0 \u09ac\u09be\u0987\u09b0\u09c7,
    // \u09a8\u0987\u09b2\u09c7 \u09aa\u09c1\u09b0\u09a8\u09cb \u09ad\u09be\u09b0\u09cd\u09b8\u09a8\u09c7\u09b0 \u09ac\u09c8\u09a7 \u099f\u09cb\u0995\u09c7\u09a8\u0993 \u09af\u09be\u099a\u09be\u0987 \u0995\u09b0\u09be \u09af\u09c7\u09a4 \u09a8\u09be\u0964 (\u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u0985\u09a8\u09c1\u09ae\u09a4\u09bf, \u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09e8)
    if (p === "/v1/internal/session-check") return mhSessionCheck(request, env);

    // \u09aa\u09c1\u09b0\u09a8\u09cb \u09ad\u09be\u09b0\u09cd\u09b8\u09a8 \u09b9\u09b2\u09c7 \u098f\u0996\u09be\u09a8\u09c7\u0987 \u09a5\u09be\u09ae\u09c7: \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u09ac\u09be \u09a1\u09be\u0989\u09a8\u09b2\u09cb\u09a1\u09c7\u09b0 \u0995\u09bf\u099b\u09c1\u0987 \u0995\u09be\u099c \u0995\u09b0\u09ac\u09c7 \u09a8\u09be\u0964
    if (p.startsWith("/v1/auth") || p.startsWith("/v1/downloads") || p.startsWith("/v1/progress") || p.startsWith("/v1/activity") || p.startsWith("/v1/me/")) {
      const gate = await mhVersionGate(request, env);
      if (gate) return gate;
    }
    if (p.startsWith("/v1/auth")) return authRoute(request, env, ctx, p);
    if (p.startsWith("/v1/downloads")) return downloadsRoute(request, env, ctx, p);

    // \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f \u0985\u09a8\u09c1\u09af\u09be\u09af\u09bc\u09c0 Watch History \u2014 \u09ae\u09be\u09b2\u09bf\u0995\u09c7\u09b0 \u099a\u09be\u0993\u09af\u09bc\u09be (\u09e8\u09e6\u09e8\u09ec-\u09e6\u09ef-\u09e7\u09eb)\u0964 USE_PROGRESS="0"
    // \u09a6\u09bf\u09b2\u09c7 \u09ac\u09a8\u09cd\u09a7; \u0995\u09cb\u09a8\u09cb \u09a8\u09a4\u09c1\u09a8 binding \u09b2\u09be\u0997\u09c7 \u09a8\u09be, \u09a4\u09be\u0987 AUTH_SALT \u099b\u09cb\u0981\u09af\u09bc\u09be\u0987 \u09b9\u09af\u09bc\u09a8\u09bf\u0964
    const pgRes = progressRoute(request, env, ctx, p);
    if (pgRes) return pgRes;
    // \u0995\u09c7 \u0985\u09cd\u09af\u09be\u09aa\u09c7 \u0986\u099b\u09c7, \u0995\u09a4\u0995\u09cd\u09b7\u09a3 (\u09ae\u09be\u09b2\u09bf\u0995, \u09e8\u09e6\u09e8\u09ec-\u09e7\u09e6-\u09e6\u09ee) \u2014 activity.js; \u0987\u0989\u099c\u09be\u09b0\u09c7\u09b0 \u09a8\u09bf\u099c\u09c7\u09b0 \u09b8\u0982\u0996\u09cd\u09af\u09be\u0993 (/v1/me/stats)
    const acRes = activityRoute(request, env, ctx, p);
    if (acRes) return acRes;
    // \u0985\u09cd\u09af\u09be\u0995\u09be\u0989\u09a8\u09cd\u099f\u09c7\u09b0 "My List" (\u09ae\u09be\u09b2\u09bf\u0995, \u09e8\u09e6\u09e8\u09ec-\u09e6\u09ef-\u09e8\u09ef) \u2014 list.js
    const lsRes = listRoute(request, env, ctx, p);
    if (lsRes) return lsRes;

    return new Response(JSON.stringify({ error: "not_found" }), {
      status: 404,
      headers: { "content-type": "application/json" },
    });
}