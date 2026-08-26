// Bongo + Bioscope FREE-content resolvers for the MovieHouse gateway.
// Proven live 2026-08-24 (every HTTP step verified from a Cloudflare Worker, mh-probe).
//
// SCOPE, stated honestly: FREE tier only.
//   Bongo    - items with subscription===false && payPerView===false -> plain HLS on
//              vod.bongobd.com, no DRM.
//   Bioscope - items with content_access==="free" -> plain HLS on asset.bioscopelive.com.
// Premium on both is Axinom/SonyLIV Widevine+PlayReady with server-side entitlement and is
// NOT resolvable free. These functions deliberately return nothing for paid content.
//
// EGRESS: bongobd/bongo-solutions and vod.bongobd.com block datacentre IPs of ordinary
// hosts but answer a Cloudflare Worker, so this runs inside the gateway/bee like the rest.
//
// Wiring: call bongoGatherFree / bioscopeGatherFree from gather() beside cinemaos, feeding
// onSource, exactly as vidnestGather does. Nothing is ever removed; these are added beside.

// The client secret is a credential and lives in the Worker environment as
// BONGO_CLIENT_SECRET, never in the repository. Without it the Bongo resolver simply
// returns nothing, exactly as it does for paid content.
const BONGO = {
  accounts: "https://accounts.bongobd.com",
  api: "https://api.bongo-solutions.com",
  realm: "bongo",
  clientId: "anonymous",
  platformId: "abfea462-f64d-491e-9cd9-75ee001f45b0",
};
const UA = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36";

let _bongoTok = { v: null, exp: 0 };
async function bongoToken(q, env) {
  const secret = env && env.BONGO_CLIENT_SECRET;
  if (!secret) return null;
  if (_bongoTok.v && Date.now() < _bongoTok.exp - 60000) return _bongoTok.v;
  const body = new URLSearchParams({
    grant_type: "client_credentials",
    client_id: BONGO.clientId, client_secret: secret,
  });
  const r = await qfetch(q, `${BONGO.accounts}/realms/${BONGO.realm}/protocol/openid-connect/token`, {
    method: "POST", headers: { "content-type": "application/x-www-form-urlencoded", "user-agent": UA }, body,
  });
  const d = await r.json();
  _bongoTok = { v: d.access_token, exp: Date.now() + (d.expires_in || 3600) * 1000 };
  return _bongoTok.v;
}
function bongoHeaders(tok, iso = "BD") {
  return {
    "platform-id": BONGO.platformId,
    "Country-Code": btoa(iso),                 // base64; raw "BD" -> 400 malformed
    "Authorization": "Bearer " + tok,
    "origin": "https://www.bongobd.com", "referer": "https://www.bongobd.com/", "user-agent": UA,
  };
}
function collectStreams(o, out, requireNoDrm) {
  if (o && typeof o === "object") {
    if (Array.isArray(o)) { for (const x of o) collectStreams(x, out, requireNoDrm); return; }
    for (const [k, v] of Object.entries(o)) {
      if (typeof v === "string" && (v.includes(".m3u8") || v.includes(".mpd")) &&
          ["manifestUrl","hlsUrl","videoUrl","contentUrl","url"].includes(k)) {
        if (!(requireNoDrm && o.drm)) out.push({ url: v, type: v.includes(".mpd") ? "dash" : "hls" });
      } else collectStreams(v, out, requireNoDrm);
    }
  }
}
// Resolve one FREE Bongo content id -> [{url,type}] (empty for paid).
async function bongoResolveFree(id, q, onSource, env, iso = "BD") {
  const tok = await bongoToken(q, env);
  if (!tok) return [];
  let d;
  try {
    const r = await qfetch(q, `${BONGO.api}/ironman/api/v1/content/detail/${id}`, { headers: bongoHeaders(tok, iso) });
    if (!r.ok) return [];              // 403 = paid, withheld server-side
    d = await r.json();
  } catch { return []; }
  const c = d.content || d.data || d;
  if (!(c.subscription === false && !c.payPerView)) return [];
  const raw = []; collectStreams(c, raw, false);
  const seen = new Set(), out = [];
  for (const s of raw) {
    if (seen.has(s.url)) continue; seen.add(s.url);
    const src = { id: `bongo-free-${out.length}`, scraperName: "Bongo", provider: "Bongo", label: "Bongo", quality: "Auto", ...s };
    out.push(src); if (onSource) onSource(src);
  }
  return out;
}

const BIOSCOPE = { api: "https://api-dynamic.bioscopelive.com" };
// Resolve one FREE Bioscope route_uri (e.g. "/movies/foo","/clips/bar") -> [{url,type}].
async function bioscopeResolveFree(routeUri, q, onSource) {
  // A route_uri is a path from Bioscope's own catalogue. Anything that could climb out of
  // it or carry a query of its own is refused rather than pasted into a URL.
  const path = String(routeUri || "").replace(/^\/+/, "");
  if (!path || !/^[A-Za-z0-9/_-]+$/.test(path) || path.includes("..")) return [];
  let d;
  try {
    const r = await qfetch(q, `${BIOSCOPE.api}/v1/${path}`, {
      headers: { "user-agent": UA, "accept": "application/json" } });
    if (!r.ok) return [];
    d = await r.json();
  } catch { return []; }
  const body = JSON.stringify(d);
  const m = body.match(/"content_access":"([a-z_]+)"/);
  if (m && m[1] !== "free") return [];       // subscription/purchase -> DRM, skip
  const raw = []; collectStreams(d, raw, true);
  const seen = new Set(), out = [];
  for (const s of raw) {
    if (seen.has(s.url)) continue; seen.add(s.url);
    const src = { id: `bioscope-free-${out.length}`, scraperName: "Bioscope", provider: "Bioscope", label: "Bioscope", quality: "Auto", ...s };
    out.push(src); if (onSource) onSource(src);
  }
  return out;
}

async function bioscopeSearchFree(query, q, limit = 25) {
  const r = await qfetch(q, `${BIOSCOPE.api}/v1/search?query=${encodeURIComponent(query)}&limit=${limit}`,
    { headers: { "user-agent": UA, "accept": "application/json" } });
  const d = await r.json();
  const items = (((d.result || {}).data || {}).data) || [];
  return items.filter((it) => it.content_access === "free" && it.route_uri);
}

export { bongoResolveFree, bioscopeResolveFree, bioscopeSearchFree, bongoToken };
