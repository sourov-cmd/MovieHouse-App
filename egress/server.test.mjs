/**
 * The egress box, tested (2026-09-09). `node --test egress/server.test.mjs`
 *
 * Nothing here talks to a real upstream except the last test, which is the whole point
 * of the box: from this machine vidnest answers, from a Worker it does not.
 */
import test from "node:test";
import assert from "node:assert/strict";
import http from "node:http";

process.env.EGRESS_KEY = "test-egress-key";
process.env.EGRESS_ALLOW_LOCAL = "1"; // so the forwarding test can use a loopback upstream
const { createServer, sign, targetProblem } = await import("./server.mjs");

const server = createServer();
await new Promise((r) => server.listen(0, r));
const PORT = server.address().port;
const base = `http://127.0.0.1:${PORT}`;
test.after(() => server.close());

const signed = (target, headers) => {
  const hj = headers ? JSON.stringify(headers) : "";
  return `${base}/?url=${encodeURIComponent(target)}` +
    (hj ? `&headers=${encodeURIComponent(hj)}` : "") +
    `&s=${sign(process.env.EGRESS_KEY, target + "|" + hj)}`;
};

// A tiny upstream so the forwarding tests do not depend on the internet.
const upstream = http.createServer((req, res) => {
  res.writeHead(200, { "content-type": "application/json" });
  res.end(JSON.stringify({ path: req.url, ua: req.headers["user-agent"], extra: req.headers["x-probe"] || null }));
});
await new Promise((r) => upstream.listen(0, r));
const UP = `http://127.0.0.1:${upstream.address().port}`;
test.after(() => upstream.close());

test("health answers without a signature and never leaks the key", async () => {
  const r = await fetch(base + "/health");
  const j = await r.json();
  assert.equal(r.status, 200);
  assert.equal(j.ok, true);
  assert.equal(j.keyed, true);
  assert.equal(JSON.stringify(j).includes("test-egress-key"), false);
});

test("an unsigned or wrongly signed fetch is refused", async () => {
  const bare = await fetch(`${base}/?url=${encodeURIComponent("https://example.com/")}`);
  assert.equal(bare.status, 403);
  const wrong = await fetch(`${base}/?url=${encodeURIComponent("https://example.com/")}&s=nope`);
  assert.equal(wrong.status, 403);
});

test("the signature covers the headers too, so nobody can swap them", async () => {
  const good = signed("https://example.com/", { "x-probe": "a" });
  const tampered = good.replace(encodeURIComponent(JSON.stringify({ "x-probe": "a" })),
    encodeURIComponent(JSON.stringify({ "x-probe": "b" })));
  const r = await fetch(tampered);
  assert.equal(r.status, 403);
});

test("the box will not be turned on itself, or on the metadata service", async () => {
  // Checked as a pure function with the test-only bypass off, which is how it runs live.
  for (const bad of ["http://127.0.0.1:22/", "http://169.254.169.254/latest/meta-data/",
    "http://10.0.0.1/", "http://192.168.1.1/", "http://metadata.google.internal/",
    "file:///etc/passwd", "gopher://x/", "not a url"]) {
    assert.notEqual(targetProblem(bad, false), null, bad + " must be refused");
  }
  assert.equal(targetProblem("https://new.vidnest.fun/x", false), null);
  // And over HTTP, where a bad scheme is refused whatever the flags say.
  const r = await fetch(signed("file:///etc/passwd"));
  assert.equal(r.status, 400);
});

test("a signed fetch forwards the path and our headers", async () => {
  const r = await fetch(signed(UP + "/hello?a=1", { "x-probe": "yes", "user-agent": "MH/1" }));
  assert.equal(r.status, 200);
  const j = await r.json();
  assert.equal(j.path, "/hello?a=1");
  assert.equal(j.extra, "yes");
  assert.equal(j.ua, "MH/1");
  assert.equal(r.headers.get("x-mh-egress"), "1");
});

test("POST is not a thing this box does", async () => {
  const r = await fetch(signed(UP + "/"), { method: "POST" });
  assert.equal(r.status, 405);
});

test("live: vidnest answers this machine (the whole reason the box exists)", { timeout: 60000 }, async () => {
  const target = "https://new.vidnest.fun/hollymoviehd/movie/550";
  const r = await fetch(signed(target, { referer: "https://vidnest.fun/", accept: "application/json" }));
  // 200 here and 403 from a Worker is the measured difference in EGRESS-2026-08-24.md.
  assert.equal(r.status, 200);
  const body = await r.text();
  assert.ok(body.length > 20, "vidnest returned an empty body");
});
