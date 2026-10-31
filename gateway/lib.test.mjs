/**
 * MovieHouse Library (gateway/lib.js), tested without the network: the index's files become the PlaySources the
 * app plays (order, labels, packs, the Google-Drive-era files left out), the shapes the app decodes, and the
 * router's Library branches (a subtitles call for a Library id never reaches TMDB; the Library worker is asked
 * with the key).
 */
import test from "node:test";
import assert from "node:assert/strict";
import { readFileSync, writeFileSync, mkdtempSync } from "node:fs";
import { tmpdir } from "node:os";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const here = dirname(fileURLToPath(import.meta.url));
const dir = mkdtempSync(join(tmpdir(), "mh-lib-"));
writeFileSync(join(dir, "lib.mjs"), readFileSync(join(here, "lib.js")));
writeFileSync(join(dir, "mb_adult_snapshot.js"), readFileSync(join(here, "mb_adult_snapshot.js")));   // worker.js imports it since 2026-10-14
writeFileSync(join(dir, "worker.mjs"), readFileSync(join(here, "worker.js"), "utf8").replace('"./lib.js"', '"./lib.mjs"'));
const lib = await import(join(dir, "lib.mjs"));
const worker = (await import(join(dir, "worker.mjs"))).default;

const files = [
  { fid: "a480", season: null, epFrom: null, epTo: null, quality: 480, hevc: false, sizeMb: 630, bytes: null, lang: "Bengali", host: "r2", url: "https://pub-x.r2.dev/a%20480p.mkv", subUrl: null },
  { fid: "a1080", season: null, epFrom: null, epTo: null, quality: 1080, hevc: true, sizeMb: 2355, bytes: null, lang: "Bengali", host: "r2", url: "https://pub-x.r2.dev/a%201080p.mkv", subUrl: "https://subtitle.yagaverse.net/s/1.srt" },
  { fid: "a720", season: null, epFrom: null, epTo: null, quality: 720, hevc: false, sizeMb: 1126, bytes: 1207206908, lang: "Bengali", host: "r2", url: "https://pub-x.r2.dev/a%20720p.mkv", subUrl: null },
  { fid: "old", season: null, epFrom: null, epTo: null, quality: 720, hevc: false, sizeMb: 900, bytes: null, lang: "Bengali", host: "gd", url: null, subUrl: null },
];

test("a film's files: 720p first, then 1080p, then 480p; a Drive-era file is not offered", () => {
  const s = lib.sourcesOf(files, null);
  assert.deepEqual(s.map((x) => x.height), [720, 1080, 480]);
  assert.equal(s[0].type, "mkv");
  assert.equal(s[0].mime, "video/x-matroska");
  assert.equal(s[0].bytes, 1207206908);
  assert.equal(s[1].codec, "hevc");
  assert.equal(s[0].codec, "h264");
  // one language edition: every copy carries the same label (the app's Quality sheet groups by it), the server number is the provider
  assert.deepEqual(s.map((x) => x.label), ["Bengali", "Bengali", "Bengali"]);
  assert.deepEqual(s.map((x) => x.provider), ["Server 1", "Server 2", "Server 3"]);
  assert.equal(s[1].subtitle, "https://subtitle.yagaverse.net/s/1.srt");
  assert.equal(s[2].bytes, Math.round(630 * 1048576), "the listed size stands in until the bytes are measured");
  assert.equal(s[0].headers["User-Agent"].includes("Mozilla"), true);
  assert.ok(s.every((x) => x.ok === null && x.verified === false), "unproven until prove() runs");
});

test("an episode: only its own files, and a pack that holds it is named as a pack", () => {
  const eps = [
    { fid: "e1", season: 1, epFrom: 1, epTo: 1, quality: 720, hevc: true, host: "r2", url: "https://pub-y.r2.dev/e1.mkv" },
    { fid: "e2", season: 1, epFrom: 2, epTo: 2, quality: 720, hevc: true, host: "r2", url: "https://pub-y.r2.dev/e2.mkv" },
    { fid: "p14", season: 1, epFrom: 1, epTo: 4, quality: 480, hevc: false, host: "r2", url: "https://pub-y.r2.dev/e1-4.mkv" },
  ];
  const s2 = lib.sourcesOf(eps, 2);
  assert.deepEqual(s2.map((x) => x.id), ["lib:cf:e2", "lib:cf:p14"]);
  assert.match(s2[1].label, /Ep 1–4 in one file/);
  assert.equal(lib.sourcesOf(eps, 5).length, 0);
});

test("prove keeps only the files that answered bytes", async () => {
  const realFetch = globalThis.fetch;
  globalThis.fetch = async (url) => {
    if (String(url).includes("720p")) return new Response(new Uint8Array(1024), { status: 206, headers: { "content-type": "video/x-matroska", "content-range": "bytes 0-1023/1207206908" } });
    if (String(url).includes("1080p")) return new Response("<html>", { status: 200, headers: { "content-type": "text/html" } });
    return new Response(null, { status: 404 });
  };
  try {
    const got = await lib.prove(lib.sourcesOf(files, null));
    assert.deepEqual(got.map((x) => x.height), [720]);
    assert.equal(got[0].verified, true);
    assert.equal(got[0].ok, true);
    assert.equal(got[0].depth, "media");
    assert.equal(got[0].reason, "media");
  } finally { globalThis.fetch = realFetch; }
});

test("shapes: card and detail from an index item", () => {
  const it = { num: 2000057194, type: 1, title: "Happily Married", year: 2026, poster: "p.jpg", overview: "o", genres: ["Romance", "Comedy"], language: "Bengali", country: "Bangladesh", ott: ["Chorki"], corner: "Chorki", imdbId: "tt1", seasonList: [] };
  const c = lib.card(it);
  assert.equal(c.id, 2000057194);
  assert.equal(c.type, "movie");
  assert.equal(c.source, "lib");
  assert.equal(c.corner, "Chorki");
  assert.deepEqual(c.mbGenres, ["Romance", "Comedy"]);
  const d = lib.detail({ ...it, type: 2, seasonList: [{ se: 2, maxEp: 13 }] });
  assert.equal(d.type, "tv");
  assert.equal(d.numberOfEpisodes, 13);
  assert.deepEqual(d.watchOn, ["Chorki"]);
  assert.deepEqual(d.networks, ["Chorki"]);
  assert.equal(d.imdbId, "tt1");
});

test("Library ids start at 2,000,000,000; TMDB and MovieBox ids never do", () => {
  assert.equal(lib.isLibId(2000000000), true);
  assert.equal(lib.isLibId("2000000123"), true);
  assert.equal(lib.isLibId(1999999999), false);
  assert.equal(lib.isLibId(550), false);
  assert.equal(lib.isLibId(-1000000), false);
});

test("router: the Library worker is asked with the key; play proves the files; subtitles come from the file", async () => {
  const realFetch = globalThis.fetch;
  const asked = [];
  globalThis.fetch = async (url, init) => {
    const u = String(url);
    asked.push(u);
    if (u.startsWith("https://lib.test/api/lib/title")) {
      assert.equal(init.headers["x-mh-lib-key"], "secret");
      return Response.json({ item: { num: 2000057194, type: 1, title: "Happily Married", year: 2026, seasonList: [] } });
    }
    if (u.startsWith("https://lib.test/api/lib/play")) return Response.json({ play: { files } });
    if (u.includes("720p")) return new Response(new Uint8Array(1024), { status: 206, headers: { "content-type": "video/x-matroska", "content-range": "bytes 0-1023/1207206908" } });
    if (u.includes("r2.dev")) return new Response(null, { status: 403 });
    throw new Error("unexpected " + u);
  };
  try {
    const env = { BEE_KEY: "k", LIB_BASE: "https://lib.test", LIB_KEY: "secret" };
    const ctx = { waitUntil() {} };
    const play = await worker.fetch(new Request("https://api.sourovstore.dev/v1/play/movie/2000057194", { headers: { "user-agent": "MovieHouse-Android/1.2.44" } }), env, ctx);
    assert.equal(play.status, 200);
    const b = await play.json();
    assert.equal(b.count, 1);
    assert.equal(b.sources[0].height, 720);
    assert.equal(b.skipped, 2, "two files did not answer");
    assert.equal(b.error, null);
    const subs = await worker.fetch(new Request("https://api.sourovstore.dev/v1/subtitles/movie/2000057194", { headers: { "user-agent": "MovieHouse-Android/1.2.44" } }), env, ctx);
    const sb = await subs.json();
    assert.equal(sb.count, 1);
    assert.equal(sb.subtitles[0].language, "English");
    assert.match(sb.subtitles[0].url, /\/v1\/subtitle\.vtt\?src=/);
    assert.ok(!asked.some((u) => u.includes("themoviedb")), "TMDB was never asked");
  } finally { globalThis.fetch = realFetch; }
});

test("router: a TMDB id still goes the TMDB way (no keys here, so it fails past the gate, never 404)", async () => {
  const req = new Request("https://api.sourovstore.dev/v1/title/movie/550", { headers: { "user-agent": "MovieHouse-Android/1.2.43" } });
  let where = "";
  try { const res = await worker.fetch(req, { BEE_KEY: "k" }, { waitUntil() {} }); where = String(res.status); }
  catch (e) { where = String(e && e.message); }
  assert.match(where, /tmdb_failed|^502$/);
});

test("Drive fallback: only for phone 1.2.45+, a direct copy wins, else the Drive stream and a copy is requested", async () => {
  const realFetch = globalThis.fetch;
  const asked = [];
  const dfiles = [
    { fid: "g720", season: null, epFrom: null, epTo: null, quality: 720, hevc: false, sizeMb: 1100, bytes: null, lang: null, host: "gu", url: null, subUrl: null },
    { fid: "g480", season: null, epFrom: null, epTo: null, quality: 480, hevc: false, sizeMb: 500, bytes: null, lang: null, host: "gu", url: null, subUrl: null },
  ];
  globalThis.fetch = async (url, init) => {
    const u = String(url);
    asked.push((init?.method || "GET") + " " + u + (u.includes("/api/lib/") ? "" : ""));
    if (u.startsWith("https://lib.test/api/lib/title")) return Response.json({ item: { num: 2000099001, type: 1, title: "Drive Film", year: 2025, seasonList: [] } });
    if (u.startsWith("https://lib.test/api/lib/play")) return Response.json({ play: { files: dfiles } });
    if (u === "https://new5.cinecloud.site/f/g480") return new Response('<a href="https://pub-abc.r2.dev/Drive%20Film%20480p.mkv">x</a>');
    if (u === "https://new5.cinecloud.site/f/g720") return new Response("<p>Instant Download</p>");
    if (u === "https://new5.cinecloud.site/w/g720") return new Response('<a href="https://video-downloads.googleusercontent.com/ADGP-abc&amp;x=1">Instant</a>');
    if (u === "https://new5.cinecloud.site/d/g720" && (init?.method || "GET") === "GET") return new Response('<meta name="X-CSRF-TOKEN" content="tok"><p>Generate</p>', { headers: { "set-cookie": "ci_session=s1; path=/" } });
    if (u === "https://new5.cinecloud.site/d/g720" && init?.method === "POST") { assert.equal(init.headers.cookie, "ci_session=s1"); return Response.json({ success: true }); }
    if (u.startsWith("https://video-downloads.googleusercontent.com/")) { assert.ok(u.endsWith("&x=1"), "entity decoded"); return new Response(new Uint8Array(10), { status: 200, headers: { "content-type": "video/mkv", "content-length": "1120534484" } }); }
    if (u.startsWith("https://pub-abc.r2.dev/")) return new Response(new Uint8Array(1024), { status: 206, headers: { "content-type": "video/x-matroska", "content-range": "bytes 0-1023/524288000" } });
    throw new Error("unexpected " + u);
  };
  try {
    const env = { BEE_KEY: "k", LIB_BASE: "https://lib.test", LIB_KEY: "secret" };
    const waits = [];
    const ctx = { waitUntil(p) { waits.push(p); } };
    const old = await (await worker.fetch(new Request("https://api.sourovstore.dev/v1/play/movie/2000099001", { headers: { "user-agent": "MovieHouse-Android/1.2.44" } }), env, ctx)).json();
    assert.equal(old.count, 0, "1.2.44 is never handed a Drive stream");
    assert.ok(!asked.some((u) => u.includes("cinecloud")), "and the host is not asked for it");
    assert.ok(!asked.some((u) => u.includes("pl=2")));
    const tv = await (await worker.fetch(new Request("https://api.sourovstore.dev/v1/play/movie/2000099001", { headers: { "user-agent": "MovieHouse-Android/1.2.45 TV/1.2.7" } }), env, ctx)).json();
    assert.equal(tv.count, 0, "the TV app neither");
    const neu = await (await worker.fetch(new Request("https://api.sourovstore.dev/v1/play/movie/2000099001", { headers: { "user-agent": "MovieHouse-Android/1.2.45" } }), env, ctx)).json();
    assert.ok(asked.some((u) => u.includes("/api/lib/play") && u.includes("pl=2")), "the new phone asks the index with pl=2");
    assert.equal(neu.count, 2);
    assert.equal(neu.sources[0].height, 480, "the seekable direct copy first");
    assert.equal(neu.sources[0].reason, "media");
    assert.equal(neu.sources[1].reason, "no-range");
    assert.match(neu.sources[1].provider, /Drive/);
    assert.equal(neu.sources[1].label, neu.sources[0].label, "the Drive copy is the same edition");
    assert.equal(neu.ttlMs, 20 * 60 * 1000, "a Drive answer is short-lived");
    await Promise.all(waits);
    assert.ok(asked.includes("POST https://new5.cinecloud.site/d/g720"), "a permanent copy was requested");
  } finally { globalThis.fetch = realFetch; }
});

test("a series whose files are numbered far from 1: the app's episodes 1..n map to the files' own numbers", async () => {
  const realFetch = globalThis.fetch;
  const efiles = [1279, 1280].map((e) => ({ fid: "x" + e, season: 13, epFrom: e, epTo: e, quality: 720, hevc: false, sizeMb: 200, bytes: null, lang: "Bengali", host: "r2", url: `https://pub-z.r2.dev/ep${e}-720p.mkv`, subUrl: null }));
  globalThis.fetch = async (url) => {
    const u = String(url);
    if (u.startsWith("https://lib.test/api/lib/title")) return Response.json({ item: { num: 2000056535, type: 2, title: "Gopal Bhar", year: 2015, seasonList: [{ se: 13, maxEp: 2, eps: [1279, 1280] }], episodes: [] } });
    if (u.startsWith("https://lib.test/api/lib/play")) return Response.json({ play: { files: efiles } });
    if (u.includes("ep1280-720p")) return new Response(new Uint8Array(1024), { status: 206, headers: { "content-type": "video/x-matroska", "content-range": "bytes 0-1023/209715200" } });
    if (u.includes("r2.dev")) return new Response(null, { status: 404 });
    throw new Error("unexpected " + u);
  };
  try {
    const env = { BEE_KEY: "k", LIB_BASE: "https://lib.test", LIB_KEY: "secret" };
    const h = { headers: { "user-agent": "MovieHouse-Android/1.2.44" } };
    const se = await (await worker.fetch(new Request("https://api.sourovstore.dev/v1/season/2000056535/13", h), env, {})).json();
    assert.deepEqual(se.episodes.map((e) => e.number), [1, 2]);
    assert.equal(se.episodes[1].name, "Episode 1280");
    const play = await (await worker.fetch(new Request("https://api.sourovstore.dev/v1/play/tv/2000056535?season=13&episode=2", h), env, {})).json();
    assert.equal(play.count, 1, "episode 2 of the app is the file of episode 1280");
    assert.match(play.sources[0].url, /ep1280/);
  } finally { globalThis.fetch = realFetch; }
});

test("a file that opens with the uploader's spoken advert starts past it; others carry no start", () => {
  const s = lib.sourcesOf([{ ...files[2], startMs: 3420 }, files[0]], null);
  assert.equal(s.find((x) => x.height === 720).startMs, 3420);
  assert.equal("startMs" in s.find((x) => x.height === 480), false);
});

test("AV1 and HEVC copies of one size come after the H.264 copy; the 4K AV1 copy is offered last (Saptadingar Guptodhon, 2026-10-10)", () => {
  const u = (n) => `https://pub-z.r2.dev/CINEFREAK.TOP%20-%20Saptadingar%20Guptodhon%20%282026%29%20WEB-DL%20%5BBengali%5D%20HC%20${n}.mkv`;
  const f = [
    { fid: "a720", quality: 720, hevc: false, lang: "Bengali", host: "r2", url: u("720p%20AV1%20ESub"), label: "Saptadingar Guptodhon (2026) [Bengali] HD 720p [1.1 GB] AV1" },
    { fid: "h720", quality: 720, hevc: false, lang: "Bengali", host: "r2", url: u("720p%20ESub"), label: "Saptadingar Guptodhon (2026) [Bengali] HD 720p [1.5 GB]" },
    { fid: "a1080", quality: 1080, hevc: false, lang: "Bengali", host: "r2", url: u("1080p%20AV1%20ESub") },
    { fid: "h1080", quality: 1080, hevc: false, lang: "Bengali", host: "r2", url: u("1080p%20ESub") },
    { fid: "a2160", quality: 2160, hevc: false, lang: "Bengali", host: "r2", url: u("4K-2160p%20AV1%20ESub") },
  ];
  const s = lib.sourcesOf(f, null);
  assert.deepEqual(s.map((x) => x.id), ["lib:cf:h720", "lib:cf:a720", "lib:cf:h1080", "lib:cf:a1080", "lib:cf:a2160"]);
  assert.deepEqual(s.map((x) => x.codec), ["h264", "av1", "h264", "av1", "av1"]);
  assert.ok(s.every((x) => x.label === "Bengali"));
  assert.equal(lib.editionLabel({ lang: "" }), "Original");
});

test("router: Midnight's /v1/lib/adult asks the Library worker's adult list; family mode gets nothing and asks nothing", async () => {
  const realFetch = globalThis.fetch;
  const asked = [];
  globalThis.fetch = async (url, init) => {
    const u = String(url);
    asked.push(u);
    if (u.startsWith("https://lib.test/api/lib/adult")) {
      assert.equal(init.headers["x-mh-lib-key"], "secret");
      const q = new URL(u).searchParams;
      assert.equal(q.get("page"), "2");
      return Response.json({ items: [{ num: 2100015088, type: 1, title: "Night", year: 2024, poster: "p", adult: true, playable: true }], page: 2, hasMore: true });
    }
    throw new Error("unexpected " + u);
  };
  try {
    const env = { BEE_KEY: "k", LIB_BASE: "https://lib.test", LIB_KEY: "secret" };
    const ctx = { waitUntil() {} };
    const ua = { headers: { "user-agent": "MovieHouse-Android/1.2.50" } };
    const r = await worker.fetch(new Request("https://api.sourovstore.dev/v1/lib/adult?page=2", ua), env, ctx);
    assert.equal(r.status, 200);
    const b = await r.json();
    assert.equal(b.id, "lib-adult");
    assert.equal(b.items.length, 1);
    assert.equal(b.items[0].id, 2100015088);
    assert.equal(b.items[0].adult, true);
    assert.equal(b.hasMore, true);
    const n = asked.length;
    const f = await worker.fetch(new Request("https://api.sourovstore.dev/v1/lib/adult?page=1&family=1", ua), env, ctx);
    assert.deepEqual((await f.json()).items, []);
    assert.equal(asked.length, n, "family mode never reaches the Library worker");
  } finally { globalThis.fetch = realFetch; }
});
