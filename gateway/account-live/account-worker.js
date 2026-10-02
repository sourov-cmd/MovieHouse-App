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

const BUILD = "mh-account-2026-10-02-hardening";

export default {
  async fetch(request, env, ctx) {
    const url = new URL(request.url);
    const p = url.pathname.replace(/\/+$/, "") || "/";

    if (p === "/assets/logo.png") return mhLogoResponse();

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
    if (p.startsWith("/v1/auth") || p.startsWith("/v1/downloads") || p.startsWith("/v1/progress")) {
      const gate = await mhVersionGate(request, env);
      if (gate) return gate;
    }
    if (p.startsWith("/v1/auth")) return authRoute(request, env, ctx, p);
    if (p.startsWith("/v1/downloads")) return downloadsRoute(request, env, ctx, p);

    // অ্যাকাউন্ট অনুযায়ী Watch History — মালিকের চাওয়া (২০২৬-০৯-১৫)। USE_PROGRESS="0"
    // দিলে বন্ধ; কোনো নতুন binding লাগে না, তাই AUTH_SALT ছোঁয়াই হয়নি।
    const pgRes = progressRoute(request, env, ctx, p);
    if (pgRes) return pgRes;
    // অ্যাকাউন্টের "My List" (মালিক, ২০২৬-০৯-২৯) — list.js
    const lsRes = listRoute(request, env, ctx, p);
    if (lsRes) return lsRes;

    return new Response(JSON.stringify({ error: "not_found" }), {
      status: 404,
      headers: { "content-type": "application/json" },
    });
  },
};