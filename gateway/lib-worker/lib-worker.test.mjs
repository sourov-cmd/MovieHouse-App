/**
 * MovieHouse Library worker (lib-worker.js) without the network: D1 = node:sqlite, the crawler's payload shape
 * from ops/lib/cinefreak.py. Run: node --experimental-sqlite --test lib-worker.test.mjs
 */
import test from "node:test";
import assert from "node:assert/strict";
import { DatabaseSync } from "node:sqlite";
import { readFileSync } from "node:fs";
import worker, { ingestTitle, libAdult, libSearch, libMatch, libPlay, libTitle, libNew, libOtt, libBrowse, libMore, ftsQuery, normTitle } from "./lib-worker.js";

const db = new DatabaseSync(":memory:");
db.exec(readFileSync(new URL("./schema.sql", import.meta.url), "utf8"));
const LIB = {
  prepare(sql, a = []) {
    return {
      bind(...x) { return LIB.prepare(sql, x); },
      first() { return db.prepare(sql).get(...a) ?? null; },
      all() { return { results: db.prepare(sql).all(...a) }; },
      run() { const r = db.prepare(sql).run(...a); return { success: true, meta: { rows_written: Number(r.changes) || 0 } }; },
    };
  },
  batch(stmts) { db.exec("BEGIN"); try { const o = stmts.map((x) => x.run()); db.exec("COMMIT"); return o; } catch (e) { db.exec("ROLLBACK"); throw e; } },
};
const env = { LIB, LIB_KEY: "k", INGEST_KEY: "ik" };
// 2026-10-14: a title reaches the shelves only once the matcher has asked MovieBox about it (lib_flags.checked > 0)
const asked = (...nums) => { for (const n of nums) db.prepare("INSERT INTO lib_flags(num, mb, checked) VALUES(?, 0, 1) ON CONFLICT(num) DO UPDATE SET checked=MAX(checked, 1)").run(n); };

const film = {
  num: 2000057194, slug: "happily-married-2026-full-movie-download", type: "movie", title: "Happily Married", year: 2026,
  poster: "https://image.tmdb.org/t/p/w600_and_h900_bestv2/trZfVnicDWkFedO3Ikgk4UOYtS6.jpg", overview: "Two people from different worlds.",
  genres: "Romance, Comedy", language: "Bengali", country: "Bangladesh", rating: null, releaseDate: "2026-10-08", runtime: null, tmdbId: null, imdbId: null,
  status: null, cats: "", ott: "Chorki", badges: "WEB-DL,Bangla Movies", published: "2026-10-08T00:00:08+06:00", modified: null, hash: "h1", episodes: [],
  files: [
    { fid: "cca06c13", season: null, ep_from: null, ep_to: null, quality: 480, hevc: 0, size_mb: 630, label: "SD 480p [630 MB]", lang: "Bengali", watch: 0, host: "r2", url: "https://pub-x.r2.dev/a480.mkv", sub_url: null, bytes: 660000000 },
    { fid: "902bbee0", season: null, ep_from: null, ep_to: null, quality: 720, hevc: 0, size_mb: 1126.4, label: "HD 720p [1.1 GB]", lang: "Bengali", watch: 1, host: "r2", url: "https://pub-x.r2.dev/a720.mkv", sub_url: "https://subtitle.yagaverse.net/s/1.srt", bytes: 1207206908 },
    { fid: "c94788ef", season: null, ep_from: null, ep_to: null, quality: 1080, hevc: 0, size_mb: 2355.2, label: "HD 1080p [2.3 GB]", lang: "Bengali", watch: 1, host: "gd", url: null, sub_url: null, bytes: null },
  ],
};
const series = {
  num: 2000057201, slug: "hana-kimi-2026-full-series-download-2", type: "tv", title: "Hana-Kimi", year: 2026, poster: "p", overview: "o", genres: "Animation, Comedy",
  language: "Hindi & English (Dual Audio)", country: null, rating: 7.7, releaseDate: "2026-01-04", runtime: null, tmdbId: 254492, imdbId: null, status: "All Episodes Added",
  cats: "", ott: "", badges: "WEB-DL,Web Series,Anime", published: "2026-10-08T00:21:42+06:00", modified: null, hash: "s1",
  episodes: [{ season: 2, ep: 1, name: "Definitely Weird", aired: "2026-07-02", runtime: 24, lang: "Hindi & English" }, { season: 2, ep: 2, name: "Please Make Me Stronger!", aired: "2026-07-09", runtime: 24, lang: "Hindi & English" }],
  files: [
    { fid: "ba9a6795", season: 2, ep_from: 1, ep_to: 1, quality: 720, hevc: 1, size_mb: 110, label: "720p HEVC", lang: "Hindi & English", watch: 1, host: "r2", url: "https://pub-y.r2.dev/e1-720.mkv", sub_url: null, bytes: 115000000 },
    { fid: "45a43830", season: 2, ep_from: 1, ep_to: 1, quality: 1080, hevc: 1, size_mb: 230, label: "1080p HEVC", lang: "Hindi & English", watch: 1, host: "r2", url: "https://pub-y.r2.dev/e1-1080.mkv", sub_url: null, bytes: 241000000 },
    { fid: "b19c6e72", season: 2, ep_from: 2, ep_to: 2, quality: 720, hevc: 1, size_mb: 110, label: "720p HEVC", lang: "Hindi & English", watch: 1, host: "r2", url: "https://pub-y.r2.dev/e2-720.mkv", sub_url: null, bytes: 115000000 },
  ],
};
const adult = { ...film, num: 2000000001, slug: "x-2020-full-movie-download", title: "Secret Night", year: 2020, badges: "WEB-DL,Adult", ott: "", hash: "a1", files: [{ ...film.files[0], fid: "ad1", url: "https://pub-x.r2.dev/ad.mkv" }] };

test("ingest writes a film, its files, and nothing again for the same payload", async () => {
  const r1 = await ingestTitle(LIB, film, 1000);
  assert.equal(r1.written, 4, "1 title + 3 files");
  const r2 = await ingestTitle(LIB, film, 1001);
  assert.equal(r2.written, 0);
  assert.equal(r2.skipped, "same");
  const row = db.prepare("SELECT playable, adult, cats, first_seen FROM lib_titles WHERE num=?").get(2000057194);
  assert.equal(row.playable, 1);
  assert.equal(row.adult, 0);
  assert.equal(row.cats, "Bangla Movies", "release-format badges are not categories");
  assert.equal(row.first_seen, Math.floor(Date.parse(film.published) / 1000), "first_seen is the source's publish time");
});

test("a changed file writes only that row; a dropped file is deleted", async () => {
  const changed = { ...film, hash: "h1", files: [film.files[0], { ...film.files[1], bytes: 1207206909 }] };
  const r = await ingestTitle(LIB, changed, 1002);
  assert.equal(r.written, 3, "title + 1 changed file + 1 deleted file");
  assert.equal(db.prepare("SELECT COUNT(*) n FROM lib_files WHERE num=?").get(2000057194).n, 2);
  await ingestTitle(LIB, film, 1003); // back to the original three
  assert.equal(db.prepare("SELECT COUNT(*) n FROM lib_files WHERE num=?").get(2000057194).n, 3);
});

test("ingest writes a series with its episodes", async () => {
  const r = await ingestTitle(LIB, series, 1004);
  assert.equal(r.written, 1 + 3 + 2);
  const t = await libTitle(LIB, 2000057201);
  assert.deepEqual(t.seasonList, [{ se: 2, maxEp: 2, eps: [1, 2] }], "seasons are what the files cover");
  assert.equal(t.episodes.length, 2);
  assert.equal(t.episodes[0].name, "Definitely Weird");
  // a new episode arrives: 1 title row + 1 episode + 1 file
  const more = { ...series, episodes: [...series.episodes, { season: 2, ep: 3, name: "How Did You Know?!", aired: "2026-07-16", runtime: 24, lang: "Hindi & English" }], files: [...series.files, { ...series.files[2], fid: "e3", ep_from: 3, ep_to: 3, url: "https://pub-y.r2.dev/e3-720.mkv" }] };
  const r2 = await ingestTitle(LIB, more, 1005);
  assert.equal(r2.written, 3);
});

test("adult category marks the title; no consent flag, no adult title — in search either", async () => {
  await ingestTitle(LIB, adult, 1006);
  assert.equal(db.prepare("SELECT adult FROM lib_titles WHERE num=?").get(2000000001).adult, 1);
  assert.equal((await libSearch(LIB, "secret night", 10, true)).length, 0, "family mode hides it");
  assert.equal((await libSearch(LIB, "secret night", 10, false)).length, 0, "owner 2026-10-24: without the app's adult=1 the index refuses adult rows even with Family Mode off");
  assert.equal((await libSearch(LIB, "secret night", 10, false, 1, true)).length, 1, "adult=1 — the 18+ locks are open — shows it");
  assert.equal((await libSearch(LIB, "secret night", 10, true, 1, true)).length, 0, "family mode still wins over adult=1");
  assert.ok((await libNew(LIB, 10)).every((x) => x.num !== 2000000001));
});

test("search finds by prefix words, in any order, with diacritics folded", async () => {
  assert.equal(ftsQuery("Happily Married"), '"happily"* AND "married"*');
  assert.equal(normTitle("Hana-Kimi"), "hana kimi");
  const a = await libSearch(LIB, "married happ");
  assert.equal(a[0].num, 2000057194);
  const b = await libSearch(LIB, "hana kimi");
  assert.equal(b[0].num, 2000057201);
  assert.equal(b[0].type, 2);
  const c = await libSearch(LIB, "Hana-Kimi");
  assert.equal(c[0].num, 2000057201);
  assert.equal((await libSearch(LIB, "zzz nothing")).length, 0);
  assert.equal((await libSearch(LIB, "h")).length, 0, "one letter is no search");
});

test("match: the one same work, else nothing", async () => {
  const m = await libMatch(LIB, "Happily Married", 1, 2026, "Bangla");
  assert.equal(m?.num, 2000057194);
  assert.equal(await libMatch(LIB, "Happily Married", 2, 2026, null), null, "a series is not a film");
  assert.equal(await libMatch(LIB, "Happily Married", 1, 2019, null), null, "year too far");
  assert.equal(await libMatch(LIB, "Happily Married", 1, 2026, "Hindi"), null, "another language");
  assert.equal(await libMatch(LIB, "Happily", 1, 2026, null), null, "a prefix is not the same name");
});

test("play lists the files of a film (season 0) and of one season of a series", async () => {
  const f = await libPlay(LIB, 2000057194, 0);
  assert.equal(f.files.length, 3);
  assert.equal(f.files.filter((x) => x.host === "r2" && x.url).length, 2);
  assert.equal(f.files[1].subUrl, "https://subtitle.yagaverse.net/s/1.srt");
  const s = await libPlay(LIB, 2000057201, 2);
  assert.equal(s.files.length, 4);
  assert.deepEqual(s.files.map((x) => x.epFrom), [1, 1, 2, 3]);
  assert.equal((await libPlay(LIB, 2000057201, 1)).files.length, 0, "a season the source has not got");
  assert.equal(await libPlay(LIB, 2000000000, 0), null);
});

test("ott and browse", async () => {
  asked(2000057194, 2000057201);
  const o = await libOtt(LIB);
  assert.deepEqual(o, [{ slug: "chorki", name: "Chorki", n: 1, p: 1 }]);
  const b = await libBrowse(LIB, { ott: "chorki", page: 1, limit: 10 });
  assert.equal(b.items.length, 1);
  assert.equal(b.items[0].corner, "Chorki");
  const c = await libBrowse(LIB, { cat: "web-series", page: 1, limit: 10 });
  assert.equal(c.items[0]?.num, 2000057201);
  const l = await libBrowse(LIB, { lang: "Bengali", type: "movie", page: 1, limit: 10 });
  assert.equal(l.items.length, 1);
});

test("Drive-only titles: playable 2, seen only by readers that pass pl=2; For you", async () => {
  const drive = { ...film, num: 2000099001, slug: "drive-only-2025", title: "Drive Only Film", year: 2025, ott: "Hoichoi", genres: "Romance, Drama", hash: "d1",
    files: [{ fid: "dd1", season: null, ep_from: null, ep_to: null, quality: 720, hevc: 0, size_mb: 900, label: "720p", lang: null, host: "gu", url: null, sub_url: null, bytes: null }] };
  const dead = { ...drive, num: 2000099002, slug: "dead-2019", title: "Dead Film", hash: "d2", files: [{ ...drive.files[0], fid: "dd2", host: "gdid" }] };
  await ingestTitle(LIB, drive, 1791600000);
  await ingestTitle(LIB, dead, 1791600000);
  asked(2000099001, 2000099002);
  assert.equal(db.prepare("SELECT playable FROM lib_titles WHERE num=2000099001").get().playable, 2);
  assert.equal(db.prepare("SELECT playable FROM lib_titles WHERE num=2000099002").get().playable, 0);
  assert.equal((await libSearch(LIB, "Drive Only")).length, 0, "old apps never see it");
  assert.equal((await libSearch(LIB, "Drive Only", 30, false, 2))[0]?.num, 2000099001);
  assert.equal((await libSearch(LIB, "Dead Film", 30, false, 2)).some((x) => x.num === 2000099002), false, "a title with nothing that plays is never listed");
  assert.equal((await libOtt(LIB)).some((x) => x.slug === "hoichoi"), false, "an empty platform is left out");
  assert.equal((await libOtt(LIB, 2)).find((x) => x.slug === "hoichoi")?.n, 1);
  assert.equal((await libBrowse(LIB, { ott: "hoichoi", pl: 2 })).items.length, 1);
  assert.equal((await libNew(LIB, 24, "", 1)).some((x) => x.num === 2000099001), false);
  const more = await libMore(LIB, 2000057194, 2);
  assert.equal(more[0]?.num, 2000099001, "same kind and language, shared genre");
  assert.equal(more.some((x) => x.num === 2000057194), false, "never the title itself");
  db.exec("DELETE FROM lib_titles WHERE num IN (2000099001, 2000099002); DELETE FROM lib_files WHERE fid IN ('dd1','dd2')");
});

test("the router: keys, ingest, health", async () => {
  const req = (p, init) => worker.fetch(new Request("https://lib.example" + p, init), env);
  assert.equal((await req("/api/lib/search?q=hana")).status, 403, "no key");
  const ok = await req("/api/lib/search?q=hana", { headers: { "x-mh-lib-key": "k" } });
  assert.equal(ok.status, 200);
  assert.equal((await ok.json()).items[0].num, 2000057201);
  assert.equal((await req("/ingest", { method: "POST", body: "{}" })).status, 403);
  const ing = await req("/ingest", { method: "POST", headers: { "x-lib-key": "ik", "content-type": "application/json" }, body: JSON.stringify({ titles: [film, series] }) });
  const body = await ing.json();
  assert.equal(body.ok, true);
  assert.equal(body.changed, 1, "the series changed back to two episodes; the film is unchanged");
  const h = await (await req("/health")).json();
  assert.equal(h.titles, 3);
  assert.equal(h.playable, 3);
  assert.equal((await req("/api/lib/title?num=5", { headers: { "x-mh-lib-key": "k" } })).status, 400);
  assert.equal((await req("/api/lib/title?num=2000000009", { headers: { "x-mh-lib-key": "k" } })).status, 404);
});

test("a logo is stored with the key and served to anyone", async () => {
  const req = (p, init) => worker.fetch(new Request("https://lib.example" + p, init), env);
  const png = new Uint8Array([0x89, 0x50, 0x4e, 0x47, 1, 2, 3]);
  assert.equal((await req("/asset/logo/chorki.png", { method: "PUT", body: png })).status, 403);
  const put = await req("/asset/logo/chorki.png", { method: "PUT", headers: { "x-lib-key": "ik", "content-type": "image/png" }, body: png });
  assert.equal(put.status, 200);
  const got = await req("/logo/chorki.png");
  assert.equal(got.status, 200);
  assert.equal(got.headers.get("content-type"), "image/png");
  assert.deepEqual(new Uint8Array(await got.arrayBuffer()), png);
  assert.equal((await req("/logo/nope.png")).status, 404);
});

test("start_ms: stored from the crawler, bounded to 15 s, returned by play, and a change alone is written", async () => {
  const t = JSON.parse(JSON.stringify(film));
  t.num = 2000059001; t.slug = "start-ms-test"; t.hash = "sm1";
  t.files = t.files.map((f, i) => ({ ...f, fid: "sm" + i, start_ms: i === 0 ? 3420 : i === 1 ? 99999 : undefined }));
  await ingestTitle(LIB, t, 1000);
  const p = await libPlay(LIB, t.num, 0);
  const by = Object.fromEntries(p.files.map((f) => [f.fid, f.startMs]));
  assert.equal(by.sm0, 3420);
  assert.equal(by.sm1, 0);          // out of bounds: ignored
  assert.equal(by.sm2, 0);
  t.files[1].start_ms = 4000;
  const r = await ingestTitle(LIB, t, 1001);
  assert.ok(r.written >= 2);
  assert.equal((await libPlay(LIB, t.num, 0)).files.find((f) => f.fid === "sm1").startMs, 4000);
});

test("one platform, one name: the source's second spellings fold into the first", async () => {
  const { ottOf } = await import("./lib-worker.js");
  assert.equal(ottOf("Amazon Prime Video, prime video"), "Amazon Prime Video");
  assert.equal(ottOf("Lions Gate play"), "LionsgatePlay");
  assert.equal(ottOf("Netflix"), "Netflix");
  assert.equal(ottOf(""), "");
});

test("a poster the source hosts itself goes through /img/; TMDB and others stay as they are (2026-10-11)", async () => {
  const { posterOf } = await import("./lib-worker.js");
  const own = "https://cinefreak.net/wp-content/uploads/2025/07/deyaler-desh.webp";
  const p = posterOf(own);
  assert.match(p, /^https:\/\/lib\.moviehouse\.bond\/img\/[A-Za-z0-9_-]+$/);
  const code = p.split("/img/")[1].replace(/-/g, "+").replace(/_/g, "/");
  assert.equal(Buffer.from(code, "base64").toString(), own);
  assert.equal(posterOf("https://image.tmdb.org/t/p/w600_and_h900_bestv2/x.jpg"), "https://image.tmdb.org/t/p/w600_and_h900_bestv2/x.jpg");
  assert.equal(posterOf(null), null);
});

test("spelling pass: a Bangla name typed another way still finds the title, an unrelated word does not", async () => {
  const { wordSim } = await import("./lib-worker.js");
  assert.ok(wordSim("saptadinger", "saptadingar") >= 0.72);
  assert.ok(wordSim("opekkha", "opekkhay") >= 0.72);
  assert.ok(wordSim("richie", "richard") < 0.72);
});

// ---------------------------------------------------------------- 2026-10-12 audit fixes
test("a query of 50+ letters searches instead of failing (D1 refuses LIKE patterns over 50 bytes)", async () => {
  const q = "Kamen Rider Zero-One Others: Kamen Rider Vulcan & Valkyrie extended";
  assert.ok(q.length > 49);
  const r = await libSearch(LIB, q, 10, false, 2);
  assert.ok(Array.isArray(r));
});

test("aka: the post's other name is stored, searchable, matched, and the name is cleaned", async () => {
  const dub = { ...film, num: 2000057245, slug: "deiva-thirumagal-2011-full-movie-download", title: "Nilar Baba", aka: "Deiva Thirumagal", year: 2011, ott: "", hash: "nb1",
    language: "Bengali Dubbed", files: [{ ...film.files[0], fid: "nb480", url: "https://pub-x.r2.dev/nb.mkv" }] };
  await ingestTitle(LIB, dub, 2000);
  const byAlias = await libSearch(LIB, "nilar baba", 10, false, 1);
  assert.equal(byAlias[0]?.num, 2000057245);
  assert.equal(byAlias[0].aka, "Deiva Thirumagal");
  const byOriginal = await libSearch(LIB, "deiva thirumagal", 10, false, 1);
  assert.ok(byOriginal.some((x) => x.num === 2000057245));
  const m = await libMatch(LIB, "Deiva Thirumagal", 1, 2011, "Bengali", 1);
  assert.equal(m?.num, 2000057245, "MovieBox's name finds the Library copy for Watch from Library");
  // aka change alone rewrites the search row (trigger on aka) and the old aka stops matching
  await ingestTitle(LIB, { ...dub, aka: "Deiva Magal", hash: "nb2" }, 2001);
  assert.ok(!(await libSearch(LIB, "thirumagal", 10, false, 1)).some((x) => x.num === 2000057245 && x.aka === "Deiva Thirumagal"));
  assert.ok((await libSearch(LIB, "deiva magal", 10, false, 1)).some((x) => x.num === 2000057245));
  await ingestTitle(LIB, { ...dub, hash: "nb3" }, 2002);
});

test("cleanTitle: headline junk and empty () go, real names stay", async () => {
  const { cleanTitle } = await import("./lib-worker.js");
  assert.equal(cleanTitle("Jinn 2023 WEB-DL [Bengali ] Full Movie Download | GDrive Link"), "Jinn");
  assert.equal(cleanTitle("18+ Choices 2024 WEB-DL [Hindi] Full Movie Download | CineFreak"), "Choices");
  assert.equal(cleanTitle("Chokro 2024 WEB-DL S01 Bengali iScreen Download & Watch Online | Audio Problem Solved"), "Chokro");
  assert.equal(cleanTitle("Kata 2024 WEB-DL [Bengali] BongoBD Short Flim Download | GDrive Link"), "Kata");
  assert.equal(cleanTitle("Snake 4: The Lost World 2023 WEB-DL [Dual Audio] Full Movie Download | GDrive Link"), "Snake 4: The Lost World");
  assert.equal(cleanTitle("Maiin Haan ()"), "Maiin Haan");
  assert.equal(cleanTitle("Beinteha – Ek Anokhi Dastaan ()"), "Beinteha – Ek Anokhi Dastaan");
  assert.equal(cleanTitle("2012"), "2012");
  assert.equal(cleanTitle("Blade Runner 2049"), "Blade Runner 2049");
  assert.equal(cleanTitle("1917"), "1917");
  assert.equal(cleanTitle("The Download"), "The Download", "a word alone is not a headline… unless it is release junk");
});

test("shelf flags: a MovieBox copy leaves the shelves (not its platform page) but stays in search; a second copy leaves all", async () => {
  const { writeFlags, flagTitles } = await import("./lib-worker.js");
  const a = { ...film, num: 2000070001, slug: "same-work-a", title: "Same Work", ott: "Hoichoi", hash: "sa", published: "2026-10-12T00:00:00+06:00", files: [{ ...film.files[0], fid: "sa1", url: "https://pub-x.r2.dev/sa.mkv" }] };
  const b = { ...a, num: 2000070002, slug: "same-work-b", hash: "sb", files: [{ ...film.files[0], fid: "sb1", url: "https://pub-x.r2.dev/sb.mkv" }] };
  const c = { ...a, num: 2000070003, slug: "on-moviebox", title: "On MovieBox", hash: "sc", files: [{ ...film.files[0], fid: "sc1", url: "https://pub-x.r2.dev/sc.mkv" }] };
  for (const t of [a, b, c]) await ingestTitle(LIB, t, 3000);
  asked(2000070001, 2000070002, 2000070003);
  const before = (await libOtt(LIB, 1)).find((x) => x.name === "Hoichoi")?.n || 0;
  const w = await writeFlags(LIB, [{ num: 2000070002, mb: 0, dup_of: 2000070001, checked: 1 }, { num: 2000070003, mb: 1, mb_hit: "On MovieBox", checked: 1 }]);
  assert.equal(w.written, 2);
  assert.equal((await writeFlags(LIB, [{ num: 2000070003, mb: 1, mb_hit: "On MovieBox", checked: 1 }])).written, 0, "an unchanged flag is not written");
  const shelf = (await libNew(LIB, 60, "", 1)).map((x) => x.num);
  assert.ok(shelf.includes(2000070001));
  assert.ok(!shelf.includes(2000070002) && !shelf.includes(2000070003));
  const grid = (await libBrowse(LIB, { ott: "hoichoi", page: 1, limit: 30, pl: 1 })).items.map((x) => x.num);
  // 2026-10-15: a platform page keeps the MovieBox-covered copy (it is on that platform and plays); only the second copy leaves
  assert.ok(grid.includes(2000070001) && !grid.includes(2000070002) && grid.includes(2000070003));
  assert.equal((await libOtt(LIB, 1)).find((x) => x.name === "Hoichoi")?.n, before - 1, "the count drops only by the second copy");
  const cat = (await libBrowse(LIB, { ott: "hoichoi", cat: "web-series", page: 1, limit: 30, pl: 1 })).items.map((x) => x.num);
  assert.ok(!cat.includes(2000070003), "a category grid still leaves MovieBox copies out");
  const s1 = (await libSearch(LIB, "on moviebox", 10, false, 1)).map((x) => x.num);
  assert.ok(s1.includes(2000070003), "search still finds a MovieBox-covered copy (the phone merges)");
  const s2 = (await libSearch(LIB, "same work", 10, false, 1)).map((x) => x.num);
  assert.deepEqual(s2, [2000070001], "the second copy is gone from search");
  const all = await flagTitles(LIB);
  assert.equal(all.find((x) => x.num === 2000070003).mb, 1);
  assert.ok(all.find((x) => x.num === 2000057201).seasons.includes(2));
});

test("JioHotstar: Disney+ Hotstar and JioCinema fold into it", async () => {
  const j = { ...film, num: 2000070010, slug: "jio-a", title: "Jio A", ott: "Disney+ Hotstar, JioCinema", hash: "j1", files: [{ ...film.files[0], fid: "j1", url: "https://pub-x.r2.dev/j1.mkv" }] };
  await ingestTitle(LIB, j, 3100);
  asked(2000070010);
  assert.equal(db.prepare("SELECT ott FROM lib_titles WHERE num=?").get(2000070010).ott, "JioHotstar");
  const names = (await libOtt(LIB, 1)).map((x) => x.name);
  assert.ok(names.includes("JioHotstar") && !names.includes("Disney+ Hotstar") && !names.includes("JioCinema"));
});

test("the flags routes need their own key", async () => {
  const e2 = { ...env, FLAGS_KEY: "fk" };
  let r = await worker.fetch(new Request("https://lib.test/flags/titles"), e2);
  assert.equal(r.status, 403);
  r = await worker.fetch(new Request("https://lib.test/flags/titles", { headers: { "x-flags-key": "fk" } }), e2);
  assert.equal(r.status, 200);
  assert.ok((await r.json()).items.length > 3);
  r = await worker.fetch(new Request("https://lib.test/flags", { method: "POST", headers: { "x-flags-key": "fk" }, body: JSON.stringify({ flags: [{ num: 2000070010, mb: 1, checked: 5 }] }) }), e2);
  assert.equal((await r.json()).written, 1);
  r = await worker.fetch(new Request("https://lib.test/flags", { method: "POST", headers: { "x-flags-key": "nope" }, body: "{}" }), e2);
  assert.equal(r.status, 403);
});

test("a show posted season by season is one card with every season, each played from its own post", async () => {
  const s1 = { ...series, num: 2000080001, slug: "sweet-home-2020-full-series-download", title: "Sweet Home", hash: "sh1",
    episodes: [{ season: 1, ep: 1, name: "Main S1E1", aired: null, runtime: null, lang: "x" }],
    files: [{ ...series.files[0], fid: "sh1a", season: 1, ep_from: 1, ep_to: 1, url: "https://pub-y.r2.dev/sh1.mkv" }] };
  const s2 = { ...series, num: 2000080002, slug: "sweet-home-2023-season-2", title: "Sweet Home", hash: "sh2",
    episodes: [{ season: 2, ep: 1, name: "Post S2E1", aired: null, runtime: null, lang: "x" }, { season: 1, ep: 1, name: "Post's copy of S1E1", aired: null, runtime: null, lang: "x" }],
    files: [{ ...series.files[0], fid: "sh2a", season: 2, ep_from: 1, ep_to: 2, url: "https://pub-y.r2.dev/sh2.mkv" },
            { ...series.files[0], fid: "sh2b", season: 1, ep_from: 1, ep_to: 1, url: "https://pub-y.r2.dev/sh2-s1copy.mkv" }] };
  await ingestTitle(LIB, s1, 3000);
  await ingestTitle(LIB, s2, 3001);
  // before the matcher points the season-2 post at the main card, each is its own card, as before
  assert.deepEqual((await libTitle(LIB, 2000080001)).seasonList.map((s) => s.se), [1]);
  LIB.prepare("INSERT INTO lib_flags(num, mb, dup_of, checked) VALUES(?,?,?,?)").bind(2000080002, 0, 2000080001, 1).run();
  const t = await libTitle(LIB, 2000080001);
  assert.deepEqual(t.seasonList.map((s) => [s.se, s.maxEp]), [[1, 1], [2, 2]]);
  assert.deepEqual(t.episodes.map((e) => e.name), ["Main S1E1", "Post S2E1"]);          // names from the post that plays the season
  assert.deepEqual((await libPlay(LIB, 2000080001, 1)).files.map((f) => f.fid), ["sh1a"]); // the main card's own copy wins
  assert.deepEqual((await libPlay(LIB, 2000080001, 2)).files.map((f) => f.fid), ["sh2a"]);
  assert.equal((await libSearch(LIB, "sweet home")).filter((x) => x.num >= 2000080001).length, 1); // search shows one card
});

test("a title the matcher has not asked about yet stays off the shelves, platforms and For you, but search finds it", async () => {
  const n = { ...film, num: 2000090001, slug: "not-asked-yet", title: "Not Asked Yet", ott: "Chorki", hash: "na1", files: [{ ...film.files[0], fid: "na1", url: "https://pub-x.r2.dev/na.mkv" }] };
  const chorki = (await libOtt(LIB, 1)).find((x) => x.slug === "chorki")?.n || 0;
  await ingestTitle(LIB, n, 3200);
  assert.equal((await libNew(LIB, 60, "", 1)).some((x) => x.num === 2000090001), false);
  assert.equal((await libBrowse(LIB, { ott: "chorki", page: 1, limit: 30, pl: 1 })).items.some((x) => x.num === 2000090001), false);
  assert.equal((await libOtt(LIB, 1)).find((x) => x.slug === "chorki")?.n || 0, chorki);
  assert.equal((await libMore(LIB, 2000057194, 1)).some((x) => x.num === 2000090001), false);
  assert.ok((await libSearch(LIB, "not asked yet", 10, false, 1)).some((x) => x.num === 2000090001));
  asked(2000090001);
  assert.ok((await libNew(LIB, 60, "", 1)).some((x) => x.num === 2000090001), "once asked and missing on MovieBox it shows");
  db.exec("DELETE FROM lib_titles WHERE num=2000090001; DELETE FROM lib_files WHERE fid='na1'; DELETE FROM lib_flags WHERE num=2000090001");
});

test("Midnight: /api/lib/adult lists only playable 18+ titles, newest first, paged; MovieBox copies and second copies stay out", async () => {
  const mk = (n, extra = {}) => ({ ...film, num: n, slug: `adult-${n}`, title: `Adult ${n}`, badges: "WEB-DL,Adult", ott: "", hash: `ah${n}`,
    files: [{ ...film.files[0], fid: `adf${n}`, url: `https://pub-x.r2.dev/${n}.mkv` }], ...extra });
  for (let i = 0; i < 5; i++) await ingestTitle(LIB, mk(2100090001 + i), 5000 + i);
  await ingestTitle(LIB, mk(2100090010, { files: [{ ...film.files[0], fid: "adnone", host: "none", url: null }] }), 6000);   // nothing plays
  db.prepare("INSERT INTO lib_flags(num, mb, checked) VALUES(?, 1, 1)").run(2100090004);                                  // MovieBox has it
  db.prepare("INSERT INTO lib_flags(num, mb, dup_of, checked) VALUES(?, 0, ?, 1)").run(2100090003, 2100090001);           // a second copy
  const p1 = await libAdult(LIB, { page: 1, limit: 2 });
  assert.deepEqual(p1.items.map((x) => x.num), [2100090005, 2100090002]);
  assert.equal(p1.hasMore, true);
  assert.ok(p1.items.every((x) => x.adult === true));
  const p2 = await libAdult(LIB, { page: 2, limit: 2 });
  const all = [...p1.items, ...p2.items].map((x) => x.num);
  assert.ok(all.includes(2100090001) && !all.includes(2100090003) && !all.includes(2100090004) && !all.includes(2100090010));
  assert.ok(!all.includes(2000057194), "a normal film is never in Midnight");
  // through the router, with the key
  const r = await worker.fetch(new Request("https://lib/api/lib/adult?page=1&limit=30", { headers: { "x-mh-lib-key": "k" } }), env);
  assert.equal(r.status, 200);
  const j = await r.json();
  assert.ok(j.items.length >= 3 && j.items.every((x) => x.adult === true));
  const no = await worker.fetch(new Request("https://lib/api/lib/adult"), env);
  assert.equal(no.status, 403);
  // the other lists still never show them
  assert.ok(!(await libNew(LIB, 60)).some((x) => x.adult));
});
