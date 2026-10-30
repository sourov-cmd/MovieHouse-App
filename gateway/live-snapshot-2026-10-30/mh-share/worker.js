// mh-share — landing page for titles shared from the MovieHouse app (2026-09-29).
// Carries only what names a title. No stream, no file: a share can never download a film.
const PKG = "dev.sourovstore.moviehouse";
const CERT = "05:CA:9A:AC:9C:3F:AE:5D:44:04:30:14:DB:76:38:AD:81:22:D7:67:C2:4A:1A:68:C9:03:F3:27:6E:CF:F5:77";
const DOWNLOAD = "https://account.sourovstore.dev/download";
const WEB = "https://moviehouse.cyou"; // the web app (2026-10-06); only TMDB-keyed titles have a page there
// 2026-10-15: the web app is parked behind a "Coming soon" page until the app is finished (owner), so no share page
// offers "Watch on the web" (it opened Coming soon). Set back to true when moviehouse.cyou is the web app again.
const WEB_LIVE = false;

const esc = (s) => String(s || "").replace(/[&<>"']/g, (c) => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c]));

function page({ title, year, poster, openUrl, intentUrl, canonical, webUrl }) {
  const name = title ? title + (year ? ` (${year})` : "") : "MovieHouse";
  const desc = title ? `Watch ${name} on MovieHouse — movies, series and anime.` : "Movies, series and anime — MovieHouse.";
  return `<!doctype html><html lang="en"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover">
<title>${esc(name)} · MovieHouse</title>
<meta name="description" content="${esc(desc)}">
<meta property="og:type" content="video.movie"><meta property="og:site_name" content="MovieHouse">
<meta property="og:title" content="${esc(name)}"><meta property="og:description" content="${esc(desc)}">
${poster ? `<meta property="og:image" content="${esc(poster)}"><meta name="twitter:image" content="${esc(poster)}">` : ""}
<meta property="og:url" content="${esc(canonical)}"><meta name="twitter:card" content="summary_large_image">
<meta name="theme-color" content="#0b0b0d">
<style>
*{box-sizing:border-box;margin:0;padding:0}body{font-family:system-ui,-apple-system,Segoe UI,Roboto,sans-serif;background:#0b0b0d;color:#fff;min-height:100vh;display:flex;flex-direction:column;align-items:center}
.bg{position:fixed;inset:0;background:${poster ? `url('${esc(poster)}') center/cover` : "#0b0b0d"};filter:blur(28px) brightness(.35);transform:scale(1.15);z-index:-1}
.wrap{width:100%;max-width:420px;padding:28px 22px 40px;display:flex;flex-direction:column;align-items:center;text-align:center}
.logo{font-weight:800;letter-spacing:.5px;font-size:20px;color:#e50914;margin-bottom:22px}.logo span{color:#fff}
.poster{width:62%;max-width:240px;aspect-ratio:2/3;border-radius:14px;object-fit:cover;box-shadow:0 18px 50px rgba(0,0,0,.6);background:#1b1d22}
h1{font-size:22px;line-height:1.25;margin:20px 0 6px}.meta{color:#b8b8b8;font-size:14px;margin-bottom:26px}
a.btn{display:block;width:100%;padding:15px;border-radius:12px;font-weight:700;font-size:16px;text-decoration:none;margin-bottom:12px}
.primary{background:linear-gradient(90deg,#e50914,#ff4d57);color:#fff}.ghost{background:rgba(255,255,255,.12);color:#fff}
.note{color:#8d8d8d;font-size:12px;margin-top:10px;line-height:1.5}
</style></head><body><div class="bg"></div><div class="wrap">
<div class="logo">Movie<span>House</span></div>
${poster ? `<img class="poster" src="${esc(poster)}" alt="">` : ""}
<h1>${esc(title || "MovieHouse")}</h1><div class="meta">${esc(year || "")}</div>
<a class="btn primary" id="open" href="${esc(intentUrl)}">Open in MovieHouse</a>
${webUrl ? `<a class="btn ghost" href="${esc(webUrl)}">Watch on the web</a>` : ""}
<a class="btn ghost" href="${DOWNLOAD}">Download the MovieHouse app</a>
<p class="note">Already have the app? “Open in MovieHouse” takes you straight to this title.<br>New here? Download the app, then tap the link again.</p>
</div>
<script>
// Not Android Chrome: the custom-scheme link is the best a browser can do.
if(!/Android/i.test(navigator.userAgent)){document.getElementById('open').href=${JSON.stringify(openUrl)};}
</script></body></html>`;
}

export default {
  async fetch(request) {
    const url = new URL(request.url);
    const p = url.pathname;
    if (p === "/.well-known/assetlinks.json") {
      return new Response(JSON.stringify([{
        relation: ["delegate_permission/common.handle_all_urls"],
        target: { namespace: "android_app", package_name: PKG, sha256_cert_fingerprints: [CERT] },
      }]), { headers: { "content-type": "application/json", "cache-control": "public, max-age=3600" } });
    }
    const m = p.match(/^\/t\/(movie|tv)\/(m?[A-Za-z0-9_-]{1,40})\/?$/);
    if (!m) {
      if (p === "/" || p === "") {
        return new Response(page({ title: "", year: "", poster: "", openUrl: "moviehouse://t", intentUrl: DOWNLOAD, canonical: url.origin }),
          { headers: { "content-type": "text/html; charset=utf-8" } });
      }
      return new Response("Not found", { status: 404 });
    }
    const [, type, key] = m;
    const q = url.searchParams;
    const title = (q.get("n") || "").slice(0, 160);
    const year = (q.get("y") || "").replace(/[^0-9]/g, "").slice(0, 4);
    const posterRaw = q.get("p") || "";
    const poster = /^https:\/\/[^\s"'<>]+$/.test(posterRaw) ? posterRaw.slice(0, 600) : "";
    const qs = new URLSearchParams();
    if (title) qs.set("n", title);
    if (year) qs.set("y", year);
    if (poster) qs.set("p", poster);
    const d = q.get("d"); if (d) qs.set("d", d.slice(0, 200));
    const tail = `t/${type}/${key}?${qs.toString()}`;
    const openUrl = `moviehouse://${tail}`;
    const intentUrl = `intent://${tail}#Intent;scheme=moviehouse;package=${PKG};S.browser_fallback_url=${encodeURIComponent(DOWNLOAD)};end`;
    const webUrl = WEB_LIVE && /^\d{1,9}$/.test(key) ? `${WEB}/${type === "movie" ? "movie" : "series"}/${key}` : "";
    return new Response(page({ title, year, poster, openUrl, intentUrl, canonical: url.toString(), webUrl }), {
      headers: { "content-type": "text/html; charset=utf-8", "cache-control": "public, max-age=600" },
    });
  },
};