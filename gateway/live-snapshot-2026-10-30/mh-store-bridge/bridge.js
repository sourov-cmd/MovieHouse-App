/**
 * mh-store-bridge (CF5, Clipnetpro) — temporary failover store for mh-account.
 * 2026-10-13: CF2's D1 hit the free daily read limit, so sign-in was down. mh-account (CF2) keeps
 * all its logic and secrets; only its SQL is sent here, to a copy of the accounts database
 * (moviehouse-store-fo) in this account (CF5, kept separate so CF1 workers are not loaded). Every request must carry the shared key.
 * POST /q  {sql, params}            -> {ok, result: D1 all() result}
 * POST /q  {batch:[{sql, params}]}  -> {ok, results: [...]}   (one D1 transaction)
 */
const J = (o, s = 200) => new Response(JSON.stringify(o), { status: s, headers: { "content-type": "application/json", "cache-control": "no-store" } });

function eq(a, b) {
  if (typeof a !== "string" || typeof b !== "string" || a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}

export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    if (request.method !== "POST" || url.pathname !== "/q") return J({ error: "not_found" }, 404);
    if (!env.BRIDGE_KEY || !eq(request.headers.get("x-bridge-key") || "", env.BRIDGE_KEY)) return J({ error: "forbidden" }, 403);
    let j;
    try { j = await request.json(); } catch { return J({ ok: false, error: "bad_json" }, 400); }
    const mk = (s) => {
      const st = env.DB.prepare(String(s.sql));
      return Array.isArray(s.params) && s.params.length ? st.bind(...s.params) : st;
    };
    try {
      if (Array.isArray(j.batch)) return J({ ok: true, results: await env.DB.batch(j.batch.map(mk)) });
      return J({ ok: true, result: await mk(j).all() });
    } catch (e) {
      return J({ ok: false, error: String((e && e.message) || e) });
    }
  },
};