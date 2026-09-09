/**
 * MovieHouse egress fetcher — the small box that is not a Cloudflare Worker.
 *
 * Why this exists: EGRESS-2026-08-24.md measured, from a Worker and from an ordinary
 * host minutes apart, that new.vidnest.fun and vidfast.vc answer 403, hanerix.com and
 * premilkyway.com answer 403, and h5-api.aoneroom.com answers 429 to Cloudflare's IPs
 * and 200 to everybody else. The resolvers for those families are already written in
 * gateway/worker.js. They have nowhere to run. This is that place.
 *
 * Deliberately boring: fetch the URL, forward the headers, stream the bytes back.
 * Everything clever stays in the Worker, so this box never needs a redeploy when a
 * resolver changes.
 *
 * The request schema is byte-identical to relay/worker.js, on purpose:
 *
 *     GET /?url=<target>&headers=<json>&s=<base64url hmac-sha256(key, url + "|" + headers)>
 *
 * so the Worker signs an egress URL with the same code path it already uses for the
 * relay, and a box can be swapped for a relay (or the other way) by changing a variable.
 *
 * Run:  EGRESS_KEY=... node server.mjs          (PORT defaults to 8080)
 * Test: node --test server.test.mjs
 */
import http from "node:http";
import crypto from "node:crypto";
import { Readable } from "node:stream";

const KEY = process.env.EGRESS_KEY || "";
const PORT = Number(process.env.PORT || 8080);
/** Empty = any public host. Set EGRESS_ALLOW to a comma list to narrow it. */
const ALLOW = (process.env.EGRESS_ALLOW || "")
  .split(",").map((s) => s.trim().toLowerCase()).filter(Boolean);
const TIMEOUT_MS = Number(process.env.EGRESS_TIMEOUT_MS || 25000);
/** Tests only. Never set this in production: it is what keeps the box off its own network. */
const ALLOW_LOCAL = process.env.EGRESS_ALLOW_LOCAL === "1";
const UA_DEFAULT =
  "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0 Safari/537.36";

const b64url = (buf) => Buffer.from(buf).toString("base64")
  .replace(/\+/g, "-").replace(/\//g, "_").replace(/=+$/, "");

export function sign(key, msg) {
  return b64url(crypto.createHmac("sha256", key).update(msg).digest());
}

function sameSig(a, b) {
  const x = Buffer.from(String(a));
  const y = Buffer.from(String(b));
  return x.length === y.length && crypto.timingSafeEqual(x, y);
}

/**
 * An open fetcher is somebody else's proxy within a day, and a fetcher that will call
 * 127.0.0.1 is somebody else's way into the box itself. Both doors get shut here.
 */
const PRIVATE = [
  /^localhost$/i, /^127\./, /^0\./, /^10\./, /^192\.168\./, /^169\.254\./,
  /^172\.(1[6-9]|2\d|3[01])\./, /^\[?::1\]?$/, /\.internal$/i, /\.local$/i,
  /^metadata\./i,
];

export function targetProblem(raw, allowLocal = ALLOW_LOCAL) {
  let u;
  try { u = new URL(raw); } catch { return "bad url"; }
  if (u.protocol !== "http:" && u.protocol !== "https:") return "bad scheme";
  const host = u.hostname.toLowerCase();
  if (!allowLocal && PRIVATE.some((re) => re.test(host))) return "private host";
  if (ALLOW.length && !ALLOW.some((a) => host === a || host.endsWith("." + a))) return "host not allowed";
  return null;
}

/** Headers the upstream must never see from us, and the ones we must not copy back. */
const DROP_REQ = new Set(["host", "content-length", "connection", "cf-connecting-ip", "cf-ray", "x-forwarded-for"]);
const KEEP_RES = ["content-type", "content-length", "content-range", "accept-ranges", "content-encoding", "location", "cache-control"];

export async function handle(req, res) {
  const url = new URL(req.url, "http://x");

  if (url.pathname === "/health" || url.pathname === "/") {
    if (url.pathname === "/" && url.searchParams.get("url")) {
      // fall through to the fetch path below
    } else {
      res.writeHead(200, { "content-type": "application/json" });
      res.end(JSON.stringify({ ok: true, keyed: !!KEY, service: "mh-egress", node: process.version }));
      return;
    }
  }

  if (req.method !== "GET" && req.method !== "HEAD") {
    res.writeHead(405, { "content-type": "text/plain" });
    res.end("method not allowed");
    return;
  }
  if (!KEY) {
    res.writeHead(503, { "content-type": "text/plain" });
    res.end("egress not configured");
    return;
  }

  const target = url.searchParams.get("url") || "";
  const rawHeaders = url.searchParams.get("headers") || "";
  const sig = url.searchParams.get("s") || "";
  if (!target) {
    res.writeHead(400, { "content-type": "text/plain" });
    res.end("missing url");
    return;
  }
  if (!sameSig(sig, sign(KEY, target + "|" + rawHeaders))) {
    res.writeHead(403, { "content-type": "text/plain" });
    res.end("bad signature");
    return;
  }
  const problem = targetProblem(target);
  if (problem) {
    res.writeHead(400, { "content-type": "text/plain" });
    res.end(problem);
    return;
  }

  let extra = {};
  if (rawHeaders) {
    try { extra = JSON.parse(rawHeaders) || {}; } catch { extra = {}; }
  }
  const headers = { "user-agent": UA_DEFAULT, "accept-encoding": "identity" };
  for (const [k, v] of Object.entries(extra)) {
    if (!DROP_REQ.has(k.toLowerCase())) headers[k] = String(v);
  }
  // Range comes from the caller, not from the signature, so a player can seek.
  if (req.headers.range) headers.range = req.headers.range;

  const ac = new AbortController();
  const timer = setTimeout(() => ac.abort(), TIMEOUT_MS);
  try {
    const upstream = await fetch(target, { method: req.method, headers, redirect: "follow", signal: ac.signal });
    const out = { "x-mh-egress": "1" };
    for (const h of KEEP_RES) {
      const v = upstream.headers.get(h);
      if (v) out[h] = v;
    }
    res.writeHead(upstream.status, out);
    if (req.method === "HEAD" || !upstream.body) {
      res.end();
      return;
    }
    await new Promise((resolve, reject) => {
      const stream = Readable.fromWeb(upstream.body);
      stream.on("error", reject);
      res.on("close", resolve);
      stream.pipe(res).on("finish", resolve);
    });
  } catch (e) {
    if (!res.headersSent) {
      res.writeHead(502, { "content-type": "application/json" });
      res.end(JSON.stringify({ error: "upstream_failed", detail: String(e && e.message).slice(0, 200) }));
    } else {
      res.destroy();
    }
  } finally {
    clearTimeout(timer);
  }
}

export function createServer() {
  return http.createServer((req, res) => {
    handle(req, res).catch(() => {
      if (!res.headersSent) res.writeHead(500);
      res.end();
    });
  });
}

// Started directly (not imported by the test file).
if (process.argv[1] && process.argv[1].endsWith("server.mjs")) {
  createServer().listen(PORT, () => {
    console.log(`mh-egress listening on :${PORT} keyed=${!!KEY} allow=${ALLOW.join(",") || "*"}`);
  });
}
