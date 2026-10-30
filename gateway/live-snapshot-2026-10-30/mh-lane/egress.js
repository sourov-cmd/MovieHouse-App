// MovieHouse crawler egress lane (Viktor, 2026-10-11). The source limits requests per IP (~2 requests/s; the lab's
// IP answered 429 to 30 of 30), so the crawler spreads its page reads over a few lanes. GET /?u=<url> with
// x-lane-key; only the source's two hosts; returns the page as text. No D1, no KV.
const ALLOW = /^https:\/\/(new\d*\.cinecloud\.site|cinefreak\.net)\//;
export default {
  async fetch(request, env) {
    if ((request.headers.get("x-lane-key") || "") !== env.LANE_KEY || !env.LANE_KEY) return new Response("forbidden", { status: 403 });
    const u = new URL(request.url).searchParams.get("u") || "";
    if (!ALLOW.test(u)) return new Response("host", { status: 400 });
    const r = await fetch(u, { headers: { "user-agent": request.headers.get("x-ua") || "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36", accept: "text/html,*/*", "accept-language": "en,bn;q=0.8" }, redirect: "follow" });
    return new Response(r.body, { status: r.status, headers: { "content-type": r.headers.get("content-type") || "text/html" } });
  },
};