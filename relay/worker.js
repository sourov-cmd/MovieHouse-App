// MovieHouse relay. Drop-in compatible with the cinemaos-relay query schema
// (?url=...&headers=<json>) so a resolved URL only needs its host swapped.
//
// Three things the captured reference relay does not do, all of which we need:
//  1. Playlists are recognised by their BYTES, not by ".m3u8" or a content-type. The
//     origins we peel to serve playlists at "/pl/<gzip blob>" and "master.txt", and their
//     segments arrive named ".woff2". Extension sniffing sees none of that.
//  2. Every request must be signed. An open relay on the free plan is a way to lose the
//     account's 100k daily requests to somebody else in an afternoon.
//  3. Rewritten playlist URIs are signed by the relay itself, so a player can follow a
//     master playlist all the way to its segments without the gateway minting anything.
const CORS = {
  "access-control-allow-origin": "*",
  "access-control-allow-methods": "GET,HEAD,OPTIONS",
  "access-control-allow-headers": "range,content-type",
  "access-control-expose-headers": "content-length,content-range,accept-ranges,content-type",
};
const UA_DEFAULT = "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Mobile Safari/537.36";
const b64url = (buf) => btoa(String.fromCharCode(...new Uint8Array(buf))).replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

async function sign(key, msg) {
  const k = await crypto.subtle.importKey("raw", new TextEncoder().encode(key), { name: "HMAC", hash: "SHA-256" }, false, ["sign"]);
  return b64url(await crypto.subtle.sign("HMAC", k, new TextEncoder().encode(msg)));
}
function timingSafeEqual(a, b) {
  a = String(a == null ? "" : a);
  b = String(b == null ? "" : b);
  if (a.length !== b.length) return false;
  let d = 0;
  for (let i = 0; i < a.length; i++) d |= a.charCodeAt(i) ^ b.charCodeAt(i);
  return d === 0;
}
// A signature only proves the gateway minted the URL; it does not prove the target is on
// the public internet. Cloudflare Workers can reach private ranges through a tunnel, so
// the relay refuses them outright, and it re-checks every hop of a redirect chain for the
// same reason rather than letting fetch follow one blindly.
function isPrivateHost(host) {
  const h = String(host || "").toLowerCase().replace(/^\[|\]$/g, "");
  if (!h || h === "localhost" || h.endsWith(".localhost") || h.endsWith(".internal") ||
      h.endsWith(".local") || h.endsWith(".onion")) return true;
  if (h === "::1" || h.startsWith("fc") || h.startsWith("fd") || h.startsWith("fe80:")) return true;
  const m = h.match(/^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$/);
  if (!m) return false;
  const a = Number(m[1]), b = Number(m[2]);
  return a === 0 || a === 10 || a === 127 ||
    (a === 169 && b === 254) ||
    (a === 172 && b >= 16 && b <= 31) ||
    (a === 192 && b === 168) ||
    (a === 100 && b >= 64 && b <= 127) ||
    a >= 224;
}

// fetch with redirect:"manual", checking each Location before it is followed.
async function fetchChecked(url, init) {
  let current = url;
  for (let hop = 0; hop < 5; hop++) {
    const res = await fetch(current, { ...init, redirect: "manual" });
    if (res.status < 300 || res.status >= 400) return res;
    const loc = res.headers.get("location");
    if (!loc) return res;
    let next;
    try { next = new URL(loc, current); } catch { return res; }
    if (!/^https?:$/.test(next.protocol) || isPrivateHost(next.hostname)) {
      return new Response("blocked redirect", { status: 502 });
    }
    current = next.toString();
  }
  return new Response("too many redirects", { status: 502 });
}

const isPlaylistBytes = (t) => t.startsWith("#EXTM3U");
function guessType(p) {
  if (p.endsWith(".mpd")) return "application/dash+xml";
  if (p.endsWith(".m3u8")) return "application/vnd.apple.mpegurl";
  if (p.endsWith(".mp4") || p.endsWith(".m4s")) return "video/mp4";
  if (p.endsWith(".ts")) return "video/mp2t";
  return "application/octet-stream";
}

export default {
  async fetch(request, env) {
    if (request.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });
    const inUrl = new URL(request.url);
    if (inUrl.pathname === "/health") {
      return new Response(JSON.stringify({ ok: true, keyed: !!env.RELAY_KEY, colo: request.cf && request.cf.colo }),
        { headers: { "content-type": "application/json", ...CORS } });
    }
    const target = inUrl.searchParams.get("url");
    const rawHeaders = inUrl.searchParams.get("headers") || "";
    const sig = inUrl.searchParams.get("s") || "";
    if (!target) return new Response("missing url", { status: 400, headers: CORS });
    if (!env.RELAY_KEY) return new Response("relay not configured", { status: 503, headers: CORS });

    const want = await sign(env.RELAY_KEY, target + "|" + rawHeaders);
    if (!timingSafeEqual(sig, want)) return new Response("bad signature", { status: 403, headers: CORS });

    let targetUrl;
    try { targetUrl = new URL(target); } catch { return new Response("bad url", { status: 400, headers: CORS }); }
    if (!/^https?:$/.test(targetUrl.protocol)) return new Response("bad scheme", { status: 400, headers: CORS });
    if (isPrivateHost(targetUrl.hostname)) return new Response("bad host", { status: 403, headers: CORS });

    let extra = {};
    if (rawHeaders) { try { extra = JSON.parse(rawHeaders); } catch {} }
    const up = new Headers();
    up.set("User-Agent", UA_DEFAULT);
    up.set("Accept", "*/*");
    for (const [k, v] of Object.entries(extra)) if (typeof v === "string") up.set(k, v);
    const range = request.headers.get("Range");
    if (range) up.set("Range", range);

    let res;
    try {
      res = await fetchChecked(targetUrl.toString(), { method: request.method === "HEAD" ? "HEAD" : "GET", headers: up });
    } catch (e) {
      console.error("relay upstream error", e && e.stack);
      return new Response("upstream error", { status: 502, headers: CORS });
    }

    const out = new Headers(CORS);
    out.set("content-type", res.headers.get("content-type") || guessType(targetUrl.pathname));
    for (const h of ["content-length", "content-range", "accept-ranges", "cache-control", "etag", "last-modified"]) {
      const v = res.headers.get(h);
      if (v) out.set(h, v);
    }
    if (!res.ok || request.method === "HEAD") return new Response(res.body, { status: res.status, headers: out });

    // A playlist has to be read before we know it is one. 512 KB is far more than any
    // playlist and far less than a segment, so a segment is never buffered by accident.
    const cl = Number(res.headers.get("content-length") || 0);
    if (cl > 524288) return new Response(res.body, { status: res.status, headers: out });

    const buf = await res.arrayBuffer();
    const text = new TextDecoder("utf-8", { fatal: false }).decode(buf.slice(0, 4096));
    if (!isPlaylistBytes(text.trimStart())) {
      out.set("content-length", String(buf.byteLength));
      return new Response(buf, { status: res.status, headers: out });
    }

    const body = new TextDecoder("utf-8", { fatal: false }).decode(buf);
    const self = inUrl.origin + "/";
    const base = res.url || targetUrl.toString();
    const wrap = async (u) => {
      let abs;
      try { abs = new URL(u, base).toString(); } catch { return u; }
      const s = await sign(env.RELAY_KEY, abs + "|" + rawHeaders);
      return self + "?url=" + encodeURIComponent(abs) +
        (rawHeaders ? "&headers=" + encodeURIComponent(rawHeaders) : "") + "&s=" + s;
    };
    const lines = body.split("\n");
    const rewritten = [];
    for (const line of lines) {
      const t = line.trim();
      if (!t) { rewritten.push(line); continue; }
      if (t.startsWith("#")) {
        const m = line.match(/URI="([^"]+)"/);
        if (m) rewritten.push(line.replace(/URI="([^"]+)"/, 'URI="' + (await wrap(m[1])) + '"'));
        else rewritten.push(line);
        continue;
      }
      rewritten.push(await wrap(t));
    }
    const outBody = rewritten.join("\n");
    out.set("content-type", "application/vnd.apple.mpegurl");
    out.delete("content-length");
    return new Response(outBody, { status: res.status, headers: out });
  },
};
