# Viktor worklog — MovieHouse Library (Cinefreak fix + movielinkbd)

Read this first if you are the next AI on this work. It is kept current while the work runs, so an AI that
takes over can continue from here without redoing anything. Newest entry at the top of "Log".
Owner rules (2026-10-14): no subagents; verify against LIVE systems, never trust a repo or an older note; no
change to the app/website/workers before ONE approval with a full report + proof; ship to users in ONE update;
optimize for GitHub/Cloudflare free limits. Website moviehouse.cyou (CF account 4) and rtally are PARKED.

## Verified live state (2026-10-14 ~11:00 UTC)
- Deployed code == branch `viktor/live-2026-10-14` of this repo, byte for byte: moviehouse-api (worker.js, lib.js),
  mh-account (all 14 modules, vs gateway/account-live/), mh-lib (gateway/lib-worker/lib-worker.js).
  Deployments: moviehouse-api 8682789e (10-14 02:13Z), mh-account 2dcd3589 (10-13 17:36Z), mh-lib 062af814 (10-12 17:56Z).
- Users: app_config latest = 1.2.43 (65); 644 phones active in 7 days are on 65. 71/72 = test phones.
  1.2.43 has no Library UI (Library arrived in 1.2.44+), so Library data changes reach test phones only.
- Library D1 `moviehouse-lib` (CF3): 10,623 titles; playable=1 (direct R2) 6,108; playable=2 (Drive-only, hidden
  since 10-13 via LIB_DRIVE gate) 3,748; playable=0 767. Files: r2 13,152 (all with url), gu 20,005, gdid 890, unknown 2,360.
  Newest title first_seen 2026-10-11 16:03Z -> nothing new since the source's file host added Turnstile.
  Sample of 8 random R2 files: all answer 206 (old titles still play).
- Cinefreak home (2026-10-14): 17 of 37 newest posts are missing from our index; most series on it are playable=0.
  Platform pages vs our index (site / ours): Prime 1118/~1030, Netflix 760/~655, Hotstar 306/335, ZEE5 192/181,
  Hoichoi 128/124, Chorki 51/51, SonyLIV 57/49, Bongo 52/46, AppleTV 32/24, Klikk 22/21.
- cinecloud `/f/`, `/w/`, `/x/` = Cloudflare managed challenge (403 "Just a moment") for plain HTTP.

## movielinkbd findings (verified from the Viktor sandbox, 2026-10-14)
- Domain moved: movielinkbd.com now links to `movielinkbd.tv` (not *.movielinkbd.li). Host detection must accept any
  movielinkbd TLD except .com/.one. Patchright chromium (headful under xvfb) passes the challenge in ~20 s.
- Enumeration: search shards `/assets/search-suggest/v<v>/<xx>.json` (1,296 two-char shards) = 13,271 slugs;
  `/sitemap_post1..9.xml` = 4,483 newest with lastmod; union 13,524 of manifest count 15,375. Listing `/new/page/N`
  cards carry title + poster URL (poster URL is a stable key) -> finds the rest. `mKs_` tokens are per-request (NOT stable).
- Title page: canonical slug, `data-content-id`/`data-fid` (stable numeric id), h1 title (+ " / aka"), sub line
  "[ORG Bengali Dubbed]", Type/Language/Quality, IMDb, Genre, Released, Storyline; movie buttons `a[data-dl]` (label
  "Download [720p • 1.8 GB]"); episodes in `.ep-card` with data-season-number / data-episode-number / data-range-*.
- Chain: dec(data-dl, data-ds, data-dr) -> `/file/A` -> `a[data-host=fsl]` -> `/file/B` -> `https://fsldownload.com/d/...`.
  The /d/ link is IDENTICAL across separate browser sessions (deterministic), answers 206 video/x-matroska with
  Content-Disposition filename, from: Viktor sandbox, a Cloudflare Worker (mh-probe, EWR), and a Bangladesh IP.
- Nilar Baba = /movie/deiva-thirumagal-nilar-baba-2011 (content id 16260), 480p/720p/1080p all resolve.

## Plan
1. Cinefreak: resolve new file codes through the browser (Turnstile once per session), keep only permanent direct
   links (R2 / FSL); no expiring links in the index.
2. movielinkbd crawler `mlbd.py` (repo moviehouse-lib-index), same /ingest as cinefreak, num = 2,100,000,000 + content id,
   so the existing Library routes, search, shelf flags (mbmatch) and app need no new code.
3. Report + proof to owner -> ONE approval -> ingest/deploy -> owner tests -> ONE user update.

## Log
- 2026-10-14 11:00Z: live verification done (above); movielinkbd chain re-proven; worklog started.
- 2026-10-14 11:30Z: ROOT CAUSE of the broken Cinefreak titles: cinefreak.py `_FID = cinecloud\.site/([fxwd])/([a-z0-9]+)`
  cut the host's new ~62-char mixed-case file codes to their first lowercase run ("utr", "2", "x"). Live D1: 2,309
  lib_files rows with cut codes (host unknown) in 543 titles; cut codes collide across titles (fid is the PK).
  Fix on branch viktor/cf-browser: `[A-Za-z0-9_-]+` + a one-time re-read (meta key `fidfix`) of every title holding
  cut/unknown/wall files; mh-lib ingest drops a title's files that are no longer sent, so the push cleans D1.
- 2026-10-14 12:30Z: GitHub test 1 (copy of the state, no push): fidfix re-read 1,032 titles; ~10.4k real files now
  wait for resolution (they had collapsed onto the cut codes). Plain /f/ = 403 Turnstile for all 3,000 tried.
  Browser pass got 0/6: the click came before the in-page Turnstile box drew. Diagnosis run on the runner with the
  probe click pattern (wait for the frame, click at ~6 s / 20 s / 40 s): 6/6 pages passed, 24 s first page, 10 s after.
  _br_page rewritten to that pattern; plain resolve now stops after 5 wall hits (no 3,000 wasted requests).
- 2026-10-14 12:36Z: mlbd GitHub test: challenge passed on the runner, index 13,220 posts, 200 pages read, 385/386
  files resolved to FSL direct links (1 page had no FSL). 1,284 x 429 during the 1,296 search shards (48 at once) ->
  now 12 at a time with a 1 s pause. ~10 files/post, mostly series episodes -> an episode keeps ONE file (720p first).
- 2026-10-14 12:50Z: D1 READ COST of Library search: the planner scans every playable title (6,112 rows per search)
  because `playable=1` picks the playable index; `+playable=1` drives the query from FTS -> 5 rows per search.
  Needed before Library search reaches all users (5M reads/day free cap on account 3). Not deployed yet.
