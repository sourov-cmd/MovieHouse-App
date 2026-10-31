/**
 * MovieHouse Account Worker (`mh-account`)
 * =============================================================================
 * কেন আলাদা worker?
 *   moviehouse-api লাইভ চলছে এবং তার সোর্স রিপোর্ ভার্সনের চেয়ে এগিয়ে আছে —
 *   ওখানে হাত দিলে রোলব্যাকের ঝুঁকি (R-4)। তাই accounts + downloads একেবারে
 *   আলাদা worker-এ, আলাদা হোস্টে। moviehouse-api-এর একটা বাইটও বদলায় না।
 *   পরে সোর্স সিঙ্ক হলে চাইলে দুই লাইনে মূল worker-এ মার্জ করা যাবে।
 *
 * রুট:
 *   /v1/auth/*        — auth.js       (সাইন আপ / সাইন ইন / OTP / ডিভাইস)
 *   /v1/downloads/*   — downloads.js  (অফলাইন ডাউনলোড অনুমোদন ও হিসাব)
 *   /admin, /v1/admin/* — admin.js (লুকানো অ্যাডমিন প্যানেল, শুধু ADMIN_EMAILS)
 *   /assets/logo.png  — ইমেইলে ব্যবহৃত আসল অ্যাপ আইকন
 *   /v1/account/health— স্ট্যাটাস (কোন ফ্ল্যাগ চালু, D1 ঠিক আছে কিনা)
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
 * ২০২৬-১০-০৬: D1-এর দৈনিক লেখার সীমা পেরোলে প্রতিটা লেখা `D1_ERROR … daily row write limit`
 * ছুড়ত, আর worker-এর বাইরে গিয়ে Cloudflare-এর 1101 HTML পাতা হয়ে ফোনে "Could not reach
 * MovieHouse. Check your connection." দেখাত — ইউজার ভাবত নিজের নেট খারাপ। এখন এমন কিছু
 * ঘটলে অ্যাপ যে ছাঁচ চেনে সেটাই যায়: `maintenance` + একটা মানুষের ভাষার বার্তা (503)।
 * অন্য যেকোনো অজানা ত্রুটিও HTML নয়, JSON 500 — অ্যাপ অন্তত পার্স করতে পারে।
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
 * Android App Links (2026-10-05). The TV's QR holds `https://account.sourovstore.dev/link?c=…`;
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
     * স্বাস্থ্য পরীক্ষা। মালিকের নিয়ম: বাইরের কেউ যেন সার্ভার সম্পর্কে কিছু
     * জানতে না পারে। তাই সাধারণ কেউ দেখলে শুধু `{"ok":true}`; পুরো বিবরণ
     * তখনই, যখন OPS_TOKEN হেডারে মেলে (শুধু আমরা জানি)।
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

    // TV-তে ফোন দিয়ে সাইন-ইন (২০২৬-১০-০১): /link পেজ আর /v1/tvlink/* — tvlink.js।
    // অ্যাপের ভার্সন গেটের বাইরে (ব্রাউজার কোনো অ্যাপ ভার্সন পাঠায় না); ভেতরে শুধু
    // auth.js-এর নিজের রুটগুলোই ডাকা হয়, তাই সব নিয়ম অ্যাপের মতোই খাটে।
    {
      const lp = p.toLowerCase();
      if (lp === "/link" || lp === "/tv/link" || p.startsWith("/v1/tvlink/")) {
        const tl = await tvlinkRoute(request, env, ctx, p);
        if (tl) return tl;
      }
    }

    // অ্যাপ রিলিজ / আপডেট (auth লাগে না, ভার্সন গেটের বাইরে — নইলে পুরনো অ্যাপ
    // আপডেটের খবরই জানতে পারত না)
    const appRes = appRoute(request, env, p);
    if (appRes) return appRes;

    // অ্যাডমিন প্যানেল এখন সম্পূর্ণ অ্যাপের ভেতরে — এখানে শুধু JSON API।
    if (p.startsWith("/v1/admin")) return adminRoute(request, env, ctx, p);

    // moviehouse-api জিজ্ঞেস করে "এই সেশনটা সত্যি?" — ভার্সন গেটের বাইরে,
    // নইলে পুরনো ভার্সনের বৈধ টোকেনও যাচাই করা যেত না। (মালিকের অনুমতি, ২০২৬-১০-০২)
    if (p === "/v1/internal/session-check") return mhSessionCheck(request, env);

    // পুরনো ভার্সন হলে এখানেই থামে: অ্যাকাউন্ট বা ডাউনলোডের কিছুই কাজ করবে না।
    if (p.startsWith("/v1/auth") || p.startsWith("/v1/downloads") || p.startsWith("/v1/progress") || p.startsWith("/v1/activity") || p.startsWith("/v1/me/")) {
      const gate = await mhVersionGate(request, env);
      if (gate) return gate;
    }
    if (p.startsWith("/v1/auth")) return authRoute(request, env, ctx, p);
    if (p.startsWith("/v1/downloads")) return downloadsRoute(request, env, ctx, p);

    // অ্যাকাউন্ট অনুযায়ী Watch History — মালিকের চাওয়া (২০২৬-০৯-১৫)। USE_PROGRESS="0"
    // দিলে বন্ধ; কোনো নতুন binding লাগে না, তাই AUTH_SALT ছোঁয়াই হয়নি।
    const pgRes = progressRoute(request, env, ctx, p);
    if (pgRes) return pgRes;
    // কে অ্যাপে আছে, কতক্ষণ (মালিক, ২০২৬-১০-০৮) — activity.js; ইউজারের নিজের সংখ্যাও (/v1/me/stats)
    const acRes = activityRoute(request, env, ctx, p);
    if (acRes) return acRes;
    // অ্যাকাউন্টের "My List" (মালিক, ২০২৬-০৯-২৯) — list.js
    const lsRes = listRoute(request, env, ctx, p);
    if (lsRes) return lsRes;

    return new Response(JSON.stringify({ error: "not_found" }), {
      status: 404,
      headers: { "content-type": "application/json" },
    });
}