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
const MH_MAIL_PAGE = `<!doctype html><html lang="en"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="robots" content="noindex"><title>MovieHouse mail</title>
<style>body{font-family:system-ui,sans-serif;background:#0e0e12;color:#eee;margin:0;padding:16px;max-width:560px;margin:auto}h1{font-size:20px}input,button{font-size:16px;padding:10px;border-radius:8px;border:1px solid #444;background:#1b1b22;color:#eee;width:100%;box-sizing:border-box;margin:4px 0}button{background:#e50914;border:0;font-weight:600}button.alt{background:#2a2a33}.card{background:#17171d;border-radius:12px;padding:12px;margin:10px 0}.row{display:flex;gap:8px}.row>*{flex:1}.on{border:2px solid #2ecc71}.small{color:#999;font-size:13px}.bad{color:#ff6b6b}.alert{border-radius:10px;padding:10px 12px;margin:8px 0;font-size:14px;font-weight:600}.alert.down{background:#3a1113;border:1px solid #e50914;color:#ffb3b3}.alert.warn{background:#3a2c11;border:1px solid #d99a00;color:#ffd98a}</style></head><body>
<h1>MovieHouse – mail accounts</h1><div id="login"><input id="e" type="email" placeholder="Admin email" autocomplete="username"><input id="p" type="password" placeholder="Admin panel password" autocomplete="current-password"><button onclick="login()">Sign in</button></div>
<div id="app" hidden><div id="alert"></div><div class="small" id="mode"></div><div id="list"></div><div class="row"><button class="alt" onclick="setMode(0)">Automatic</button><button class="alt" onclick="load()">Refresh</button></div><p class="small">Automatic = account 1, then 2, then 3, then 4, then 5, skipping any that are nearly empty. Choosing an account sends from it first and falls back to the others only if it runs out.</p></div><div id="msg" class="small"></div>
<script>
var T=sessionStorage.getItem("mhT")||"",$=function(i){return document.getElementById(i)};
function say(t,bad){$("msg").className="small"+(bad?" bad":"");$("msg").textContent=t||""}
async function api(path,body){var r=await fetch("/v1/admin/"+path,{method:body?"POST":"GET",headers:{"content-type":"application/json","x-app-version":"70","authorization":"Bearer "+T},body:body?JSON.stringify(body):undefined});return r.json()}
async function login(){say("");var r=await fetch("/v1/admin/login/password",{method:"POST",headers:{"content-type":"application/json","x-app-version":"70"},body:JSON.stringify({email:$("e").value,password:$("p").value})});var j=await r.json();if(!j.ok||!j.token){say("Sign-in failed: "+(j.error||r.status),1);return}T=j.token;sessionStorage.setItem("mhT",T);$("p").value="";load()}
async function load(){var j=await api("mail");if(!j.ok){$("login").hidden=false;$("app").hidden=true;say(j.error==="unauthorized"?"":"Error: "+j.error,j.error!=="unauthorized");return}
$("login").hidden=true;$("app").hidden=false;$("mode").textContent=(j.mode?"Sending from account "+j.mode+" first":"Automatic")+" · total left (active accounts): "+j.totalLeft;
var al=$("alert");if(j.alert&&j.alert.level!=="ok"&&j.alert.message){al.className="alert "+j.alert.level;al.textContent=j.alert.message}else{al.className="";al.textContent=""}
$("list").innerHTML="";j.accounts.forEach(function(a){var d=document.createElement("div");d.className="card"+(j.mode===a.slot?" on":"");d.innerHTML="<b>Account "+a.slot+"</b> "+(a.off?"<span class=bad>(OFF)</span>":"")+"<br>"+a.from+"<br><span class=small>key "+a.key+" · left today: "+(a.creditsLeft==null?"?":a.creditsLeft)+"</span>";
var r=document.createElement("div");r.className="row";var b1=document.createElement("button");b1.textContent="Send from this first";b1.onclick=function(){setMode(a.slot)};var b2=document.createElement("button");b2.className="alt";b2.textContent=a.off?"Turn on":"Turn off";b2.onclick=function(){toggle(a.slot,j.off,a.off)};r.appendChild(b1);r.appendChild(b2);d.appendChild(r);$("list").appendChild(d)})}
async function setMode(m){var j=await api("mail",{mode:m});if(!j.ok)say("Error: "+j.error,1);else{say("Saved");load()}}
async function toggle(s,off,isOff){var n=off.filter(function(x){return x!==s});if(!isOff)n.push(s);var j=await api("mail",{off:n});if(!j.ok)say("Error: "+j.error,1);else{say("Saved");load()}}
if(T)load();
</script></body></html>`;
import { progressRoute } from "./progress.js";
import { listRoute } from "./list.js";
import { tvlinkRoute } from "./tvlink.js";
import { activityRoute } from "./activity.js";
import { mhStoreEnv, mhStoreModeNow } from "./store-remote.js";

const BUILD = "mh-account-2026-10-30-mailguard1";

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
    if ((p === "/v1/mail-admin" || p === "/v1/mail-admin/") && request.method === "GET") {
      return new Response(MH_MAIL_PAGE, { headers: { "content-type": "text/html; charset=utf-8", "cache-control": "no-store", "x-robots-tag": "noindex" } });
    }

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