# Viktor progress log — 2026-10-31 → (1.2.53)

**Read this first if you are a new AI picking up MovieHouse.** Owner: thesourovbd (replies in Bangla).
Owner rules: verify every claim against LIVE systems (Worker code, D1, logs) — the repo lags production;
no guessing; one app update containing everything; test APK to the owner first, users only after his OK;
nothing may depend on any AI service. Owner approved the whole plan below on 2026-10-31 06:10 (Dhaka).

## Branch
`viktor/1.2.53` = main (1.2.47, 7c8380cb) + merge of `viktor/midnight-2026-10-15` (1.2.52 test build).
Conflicts resolved: DownloadsScreen (main's Delete all + midnight's de-duplicated "other phones");
gateway/lib.js + gateway/lib-worker/lib-worker.js = exact LIVE production code dumped 2026-10-31.

## Plan (owner-approved) and status
Legend: [ ] todo · [~] in progress · [x] done (with proof + rollback id)

### Server (no app update needed)
- [x] mh-account: ADC_BUDGET 1.5M→20M, SLOW_AT 750k→10M (paid plan); Brevo reserve 15→5 with 8 s credit recount when <40 left; © fixed (was U+FFFD)
- [x] mh-account: Brevo slots 1–10; POST /v1/admin/mail/account {slot 2–10, key, from | remove} stores key encrypted in app_secrets (checked against Brevo first)
- [x] mh-account: progressive resend wait 60 s → 3 min → 10 min (29–30 Oct: 1,303 of 1,645 resends came <10 min with the first code unused)
- [x] cf2 D1 moviehouse-store: ix_auth_codes_ip(ip, created), ix_devices_user_seen(user_id, revoked, last_seen) — EXPLAIN verified
- [x] PR #64 server part ported (retryInMs/retryAtMs on mail_unavailable, signups_closed, rate limits; per-email limits count status='sent' only; send from any account with >0 before declaring an outage)
- [x] Brevo refill times are LEARNED per account (D1 table brevo_state; jump <60 → ≥250 records time of day). mail_unavailable countdown = next refill of any account. Measured: slot 3 refilled ~00:16 UTC 31 Oct, others not by 00:25 UTC
- [x] App side of PR #64 (English countdown UI) → in 1.2.53 (e34cb93)
- [x] Library move cf3 → cf2 complete (no delta needed: in-flight runs cancelled, cf3 unchanged since export). cf3 mh-lib is now a forwarder to lib.sourovstore.dev (old /img/ and /logo/ URLs keep working). Crawlers re-enabled + dispatched with paid-plan write caps (sync 400k/day, mlbd 400k/day, relink 200k).
- [x] 18+ rule in ingest (source adult/18+ category, "18+" in name, Erotic genre) + 7 existing titles flipped to adult=1 on cf2 (list: /work… adult_flip: 2000049951 2100006689 2100012239 2100013461 2100015019 2100015136 2100015366)
- [x] PLATFORM (ott) list cached 30 min at the edge (was ~21.7k D1 rows per call)
- [ ] Crawlers: cinefreak resolver (`wall:nobuttons`), mlbd backfill (~2,055) + mlbd /adult18plus, dedupe, HTML entities, Bengali Dubbed category, platform enrichment

### App 1.2.53 (75)
- [x] Decoy reject in download size path (MovieBox 824,720-byte advert since 2026-10-10) — catalogueRungsFrom drops <3 MB / reject-list links (e34cb93)
- [x] Series downloads grouped in folders — download/ShelfGroups.kt + FolderRow (e34cb93, chevron fix 4b40005)
- [x] Local subtitle file picker (.srt/.vtt/.ass, SAF, player paused first so it never floats to PiP) + timing shift ±0.5 s drawn from the file's own cues, no reload — data/LocalSubs.kt (29861b1)
- [x] Bandwidth-based start quality — one app-wide DefaultBandwidthMeter (LineSpeed) whose initial estimate is this line's last measurement per Wi-Fi/mobile (StartRate, 3-day trust, 0.6–12 Mbit/s); buffers unchanged (measured history in PlaybackHost) (be5af23)
- [x] Skip Intro — no source has intro marks and Media3 reads no chapters, so: button in opening minutes, typical jump, learns each show's length from the viewer's correction (data/IntroSkip.kt, 4b40005)
- [x] mail_unavailable countdown message: ENGLISH; app resend ladder raised to match server (60/180/600/600/900 s)
- [~] Admin panel: new Mail tab (slots, credits, learned refill time on phone clock, add/replace/remove, on/off) + Sources tab (lib /health?detail=1) (7edef37); every existing admin endpoint re-checked live 200; user search total fixed server-side. CF usage page: not yet
- [ ] Emulator lab test of everything; test APK to owner; release only after OK; moviehouse.bond screenshots

## Owner's full request list (users asked for these — none may be dropped)
1 real download size (not 0.8MB) · 2 series downloads as folders · 3 platforms complete from cf+mlbd, no dupes ·
4 own subtitle file + delay · 5 faster start / quality by bandwidth · 6 no 18+ anywhere (search too) unless enabled; Family Mode ·
7 screen-off in small window + Clips · 8 Music search + type-ahead suggestions · 9 Clips gesture coach repeating ·
10 movielinkbd text/sound branding · 11 Skip Intro · 12 Cloudflare/code cost optimisation · 13 admin panel full test + live monitoring pages ·
14 all cf+mlbd titles incl. 18+, dedupe, right categories, NEW categories (Bengali Dubbed + more with enough titles) [categories DONE 2026-10-31 08:25] ·
15 Library → snrgngbd · 16 cf/mlbd in search + downloadable · 17 MovieBox unaffected · 18 Brevo mail, English countdown ·
19 moviehouse.bond screenshots after release · 20 one update, test APK to owner first

## Done log (newest first; every production change lists its rollback)
- 2026-11-03 09:45Z EMULATOR (server, AVD moviehouse_api35, debug build of viktor/1.2.53 + WIP):
  * #14 categories: WIP merged into viktor/1.2.53 (25e3809c). Home has no "Categories" chip row; after "New in MovieHouse Library" come poster shelves Bangla Dubbed, Bangla Web Series, Dual Audio, Chinese, Japanese, Indonesian, Animation; matching categories poured into existing shelves. TODO: WWE Raw episodes land in "Dual Audio"; Bengali tab should list the Bangla shelves higher.
  * #8 Music search: typing "kesariya" gives type-ahead suggestions instantly and results on Enter — WORKS in 1.2.53.
  * #9 gesture tour: Clips coach already plays twice then closes for good (2026-10-24). The PLAYER tour (small player + full screen) restarted on every film when the viewer left mid-tour → fixed 679d5477 (leaving counts as seen). Verified: tour on film 1, back out, film 2 none, coach_inline_done=true.
  * #1 download size: Inception 360P sheet shows 741.3MB (decoy dropped).
  * Tools: data/moviehouse/tools/commit_from_server.py (Viktor sandbox) pushes server files to a branch; emulator must be started with `setsid nohup … & disown` or it dies with the SSH session.
- 2026-11-03 09:10Z NEW SESSION (new Viktor workspace; owner rule: NO subagents, all by hand). Handoff state found:
  * Previous AI worked until ~07:50Z today on the owner's Japan test server (/root/mhlab: src = viktor/1.2.53 + uncommitted category work; emulator + Android SDK in /opt/android-sdk; patchright venv /root/pw). Server trial ends ~5 Nov.
  * RESCUED its uncommitted work to branch `viktor/1.2.53-libmerge-wip` (commit 4d897099): LibMerge.kt + MbHome.kt + MovieBoxRail.kt — Library categories poured into the matching MovieBox shelf / own poster shelves instead of the "Categories" chip row (owner correction 2026-11-03). Built OK on the server; NOT yet emulator-tested; not merged into viktor/1.2.53.
  * Live lib /health 08:43Z: cinefreak 11,107 titles, 2,120 playable, newest ~24 Oct, 0 new in 24 h; movielinkbd 13,372 / 11,880 playable, 24 new in 24 h, adult 82 (crawler found 292 18+ posts).
  * CINEFREAK PROBE (server, 09:00Z): file pages open in ~5 s (no Turnstile from this IP). Visible buttons now: Login To DL [10GBPS], FAST CLOUD [V2], Instant Download, Instant Download [V2], Cloud [Resumable] (FSL only inside the hidden decoy block). Every relay — via page.request, via real mouse clicks in patchright, and via plain google-chrome (no CDP) + xdotool — answers 307 to the decoy `pub-10da0f41…/CINEFREAK.NET - Watch Online (HD).mp4` (itself 403), or the click only opens the ad pop-under. R2 key = file title (proven on stored rows) but the 3 newest titles' keys are on none of the 15 known pub buckets (all 404/403) → new uploads sit in buckets we have never seen. Conclusion: cinefreak's new files are not reachable by any automated client we have; old playable files keep working.
- 2026-10-31 08:25 #14 NEW LIBRARY CATEGORIES. mh-lib cf2 version 7c28cbd4 (BUILD mh-lib-2026-10-31b-cf2): LIB_CATS (16 rules over language + source cats, one category per kind however it is spelled: Bangla Dubbed 354, Bangla Movies 366, Bangla Web Series 163, Natok 10, Hindi Dubbed 241, Hindi 393, Dual Audio 763, English 193, South Indian 207, Korean 71, Anime 68, Chinese 53, Japanese 42, Indonesian 35, Turkish 19, Animation 96; min 6 titles), GET /api/lib/cats, /api/lib/browse?lc=. Same titles as the Home shelf (SHELF: playable, adult=0, not on MovieBox, no second copies); read from the cached shelfPool (now carries cats). ROLLBACK e8fbad41-de6e-4554-b98e-8c18236dbfd5. moviehouse-api version 2a261f67: /v1/lib/cats + lc pass-through in /v1/lib/browse. ROLLBACK 515eea52-c637-4b95-923a-79ee3ae3b6d0. Tested: node:sqlite harness over the real 2,526-row shelf (every category pages to exactly its count, newest first, no repeats, MovieBox/18+/dead/dup rows never leak, old ott/cat browse + libMore + search unchanged); live via gateway with app session: counts + pages (bangla-dubbed 11×30+24 = 354). App (viktor/1.2.53 2039f94): Api.libCats, libBrowse(lc), LibraryCategoryRow chips under Platforms (Home + Bengali tabs), LibraryBrowseScreen "lc:<slug>". Repo copies of live mh-lib + gateway updated in the same commit.
- 2026-10-31 08:05 Emulator lab: run 41157201077 installed 1.2.53 OK but sign-in failed in the SCRIPT (swiftshader types slowly; BACK pressed after 2 s cut the email). ci/emulator/common.sh type_into(): clear, type, poll the UI dump until the field holds the full text, then BACK. Rerun 41158279453.
- 2026-10-31 07:58 #10/#3 mlbd has NO platform data: /tag/netflix, /tag/hoichoi, /tag/chorki, /tag/zee5 return the identical list; /category/* and unknown tags return "Recently Updated"; post pages carry no platform field. Platforms therefore come only from cinefreak; nothing is guessed.
- 2026-10-31 07:50 SEARCH "&": mh-lib e8fbad41: "and" is never a required FTS word ("Ki & Ka" answered 30 unrelated "... and ..." titles). ROLLBACK acb665f2-b906-441e-9a14-8084580d5d3e. Harness + live verified (Ki & Ka, Tom & Jerry, Fast & Furious, Pride & Prejudice; adult stays locked).
- 2026-10-31 07:40 HTML ENTITIES: lib-index 4924798 mlbd.py _unent() (titles/aka/overview unescaped until clean). D1 one-time fix 63 rows (backup data entity-fix-backup-2026-10-31.json kept by Viktor). Live: "It's Okay to Not Be Okay", "Schindler's List", "Once Upon a Time… in Hollywood".
- 2026-10-31 07:30 MLBD 18+: sitemap had 75 of 310 18+ posts; lib-index 92bcdb7 walks movielinkbd's 18+ listing (test: 4,673 posts, 292 download18plus with titles, 250 s; rerun +0). Badge "Adult" → adult=1 → Midnight only.
- 2026-10-31 07:10 RELINK ROOT CAUSE: mh-lib relink skipped host='dead' rows, so of 2,813 relinked files only 11 revived after the 410 sweep. Fix acb665f2 (dead rows revive when a fresh proven link arrives); crawler 5d7b613 one-shot reset of links proven alive in the last 20 h, relink limit 8000. (Earlier claim "the crawler restores them by itself" was wrong until this fix.)
- 2026-10-31 08:15 CHECKED #10 movielinkbd branding: 2 real files probed (film "Radioactive"-era Hollywood remux + Bangla series "21.4"): frames at 2–30 s show only the film's own studio/partner cards — mlbd adds NO video intro/watermark/sound. Their branding is metadata only: container title, track titles ("English | MovieLinkBD.one", "ReMuXed by rAsYaK | MovieLinkBD.com") and an embedded ASS track. App already hides it: AudioTracks drops site-named track titles (CueClean.isSiteName), caption lines naming movielinkbd are dropped (CueClean.text). Nothing to change.
- 2026-10-31 08:05 moviehouse-api version 515eea52-c637-4b95-923a-79ee3ae3b6d0: Library search now receives adult=1 when the phone sends it (all 3 locks open); before, Library 18+ titles were unsearchable even with 18+ on. ROLLBACK 4ac7c681-ccf1-479a-ba6c-d33d726c2004. Verified via gateway (app UA + app session): "lust stories" → none 0 adult / adult=1 → 1 adult / adult=1&family=1 → 0 adult; "18+" → 0 / 11 / 0. Code: gateway/lib.js = gateway/api-live-2026-10-31/lib.js.
- 2026-10-31 07:55 mh-account version a8758b7d-a978-4366-a7e1-2168d745d537: admin users search reports matching total. ROLLBACK 093ecd99-cd99-4c73-a0d0-7c6b784f0156. Tests: auth 118/118; admin 69/70 (the 1 failure 'via:web' fails identically on the previous admin.js — pre-existing, abuse.js). All 11 admin GET endpoints re-checked live: 200.
- 2026-10-31 07:50 mh-lib cf2 version 80681132-65ff-4094-9a7e-9d7732efead1: GET /health?detail=1 (per-source titles/playable/hidden/dead/adult/new24h/newest, files by host; edge-cached 5 min). ROLLBACK 6fe9bb05-ab5d-4f9b-baf7-b5a8a1d6c850. Live: cinefreak newest title 6 days old (cinecloud blocker), mlbd 22 new in 24 h.
- 2026-10-31 07:45 App draft PR #65 (viktor/1.2.53 → main) opened for CI builds. Do NOT merge before owner OK.
- 2026-10-31 07:40 LIBRARY HONESTY PASS. Live play sample through the gateway BEFORE: cf 7/12 ok, Drive-only 0/8, mlbd 6/12. AFTER: cf 12/12, mlbd 12/12.
  * cf2 D1: 5,489 files on the 4 dead cinefreak buckets → host='dead'; 20,518 mlbd links answering 410 (full sweep of 56,562; 403s were the sweep's own rate limit, re-verified 23/25 = 206) → host='dead'; playable recomputed for affected titles. Crawler relink/re-resolve restores them (push rewrites file rows).
  * mh-lib cf2 version 6fe9bb05-ab5d-4f9b-baf7-b5a8a1d6c850: PL() always 1 (Drive-only titles hidden: cinecloud.top answers 404 on /w/ and /x/). ROLLBACK 76cf8e71-2e7b-47ff-8a27-19b41ed51d49.
  * cinefreak crawler (lib-index d9b6091): file host moved to cinecloud.top; the old _FID regex matched only cinecloud.site → every title since ~24 Oct had NO files (root cause of "no new cinefreak titles"). Remaining blocker: buttons need a Turnstile token (POST /f/<fid>/unlock) and the relays return a decoy ("CINEFREAK.NET - Watch Online (HD).mp4" on a dead bucket) to automated browsers (seen even from Browserbase). Stored file codes expire daily ("Link expired").
- 2026-10-31 06:55 cf3 mh-lib → forwarder (proxy.js, version 6ac0ad5e-738b-4b69-a25f-da2f65271fad; ROLLBACK 4a02b9d1-4bea-4bab-aa7b-3b671e9a206c = old full worker with the new LIB_KEY). lib-index main: sync.yml 91ed76ac, mlbd.yml 5975d4ba (budgets). NOTE: the Viktor GitHub App cannot push workflow files; workflow edits go through the classic token contents API (data/moviehouse/tools/ghput.py).
- FOUND (to fix in crawler phase): 4 cinefreak R2 buckets answer 403 (pub-eb0dd3d4…, pub-10da0f41…, pub-8b46bbc5…, pub-40da3f36… ≈ 5,489 stored files); ~26% of random mlbd fsldownload links answer 410 (expired) while the newest 40 are all 206 → relink must keep up (write cap lifted).
- 2026-10-31 06:33 LIBRARY ON CF2. New: worker mh-lib (cf2, BUILD mh-lib-2026-10-31-cf2, code gateway/lib-worker-cf2-2026-10-31/), custom domain lib.sourovstore.dev, D1 moviehouse-lib ec7e4602-d4de-4500-95c5-f03f69cd35c2 (APAC).
  Copy verified: identical row counts (titles 24,433 / episodes 58,768 / files 93,731 / flags 24,012 / assets 39) and identical checksums (SUM bytes, start_ms, flags, playable, adult). FTS rebuilt from lib_titles + triggers + indexes recreated.
  Keys rotated (new values only in Cloudflare secrets + GitHub secrets): mh-lib LIB_KEY/INGEST_KEY/FLAGS_KEY; moviehouse-api LIB_KEY; GitHub LIB_INGEST_BASE=https://lib.sourovstore.dev, LIB_INGEST_KEY, LIB_FLAGS_KEY. cf3 mh-lib LIB_KEY set to the same new value.
  moviehouse-api LIB_BASE → https://lib.sourovstore.dev (version 4ac7c681-ccf1-479a-ba6c-d33d726c2004). ROLLBACK: redeploy moviehouse-api version e9037f38-1bfc-4972-9f36-9fb3ca3d1f41 (old LIB_BASE + old LIB_KEY are in that version) — cf3 LIB_KEY would then need the old value, which is unknown → instead roll forward: set LIB_BASE back to https://lib.moviehouse.bond (cf3 accepts the new LIB_KEY).
  Verified through the app gateway with an app session: lib search / new / ott / title / play all 200, logos from lib.sourovstore.dev.
- 2026-10-31 06:24 mh-account version 093ecd99-cd99-4c73-a0d0-7c6b784f0156 (PR #64 server port + learned refill). ROLLBACK to 3bb5a64b-5e88-4e36-b0e5-980c4b2b2dcf (or original 2aa0082d-88ca-4a76-848c-db0cf12c715f). auth tests 118/118 (gateway/account-live-2026-10-31/auth.test.mjs), admin 66/66. Live: sign-ins succeed after deploy (5 used codes, 5 new sessions in 15 min).
- 2026-10-31 06:21 Library migration started: crawler workflows sync/mlbd/chain/flags/one DISABLED (re-enable + dispatch after move!). New D1 on cf2: moviehouse-lib ec7e4602-d4de-4500-95c5-f03f69cd35c2 (APAC). Old cf3 D1 bef15648-3b2a-4a88-b679-2beed65010ce kept untouched as backup.
- 2026-10-31 06:17 mh-account deployed version 3bb5a64b-5e88-4e36-b0e5-980c4b2b2dcf (code: gateway/account-live-2026-10-31/).
  ROLLBACK: POST /accounts/<cf2>/workers/scripts/mh-account/deployments {"strategy":"percentage","versions":[{"version_id":"2aa0082d-88ca-4a76-848c-db0cf12c715f","percentage":100}]}
  Verified: health 200, app/latest 200, admin mail/overview/active/stats 200, 24 bindings intact. Tests: admin 66/66; auth 106/108
  (1 fails on baseline too; 1 is the intended progressive-wait change in "5 codes/hour" test).
- 2026-10-31 06:12 D1 indexes (rollback: DROP INDEX ix_auth_codes_ip; DROP INDEX ix_devices_user_seen).
- 2026-10-31 06:3x Branch viktor/1.2.53 created with the merge above.
