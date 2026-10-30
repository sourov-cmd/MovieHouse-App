// mh-tg-stats — read-only numbers for the Telegram release channel: which titles MovieHouse
// users request and search most (last 21 days). SELECT only; nothing in the app is changed.
export default {
  async fetch(req, env) {
    if (req.headers.get("x-key") !== env.KEY) return new Response("Not found", { status: 404 });
    const since = Math.floor(Date.now() / 1000) - 21 * 86400; // both tables store unix seconds
    const req_ = await env.DB.prepare("SELECT title, COUNT(*) n FROM title_requests WHERE created_at>=? AND title IS NOT NULL GROUP BY lower(title) ORDER BY n DESC LIMIT 200").bind(since).all();
    const srch = await env.DB.prepare("SELECT q, n FROM searches WHERE last>=? AND length(q)>=4 ORDER BY n DESC LIMIT 150").bind(since).all();
    return Response.json({ requests: req_.results.map((r) => r.title), searches: srch.results.map((r) => r.q), at: Date.now() });
  },
};