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
- [ ] mh-account: ADC_BUDGET 1.5M→ paid-plan level; Brevo reserve 15→3; fix corrupted © in mail footer
- [ ] mh-account: Brevo slots 1–5 → 1–10 (owner can add free accounts as secrets without a deploy)
- [ ] mh-account: resend waste — 1,071 of 2,235 emails got ≥2 codes on 30 Oct
- [ ] cf2 D1 moviehouse-store: index auth_codes(ip, created); devices query → index (user_id, revoked, last_seen)
- [ ] Library move: D1 moviehouse-lib + worker mh-lib from cf3 (free) → cf2 (paid)
- [ ] Mark "18+"/Erotic titles adult; cache PLATFORM ott list
- [ ] Crawlers: cinefreak resolver (`wall:nobuttons`), mlbd backfill (~2,055) + mlbd /adult18plus, dedupe, HTML entities, Bengali Dubbed category, platform enrichment

### App 1.2.53 (75)
- [ ] Decoy reject in download size path (MovieBox 824,720-byte advert since 2026-10-10)
- [ ] Series downloads grouped in folders
- [ ] Local subtitle file picker + subtitle delay
- [ ] Bandwidth-based start quality; faster start
- [ ] Skip Intro (file chapters)
- [ ] mail_unavailable countdown message: ENGLISH (owner: no Bangla mixed in UI)
- [ ] Admin panel pages: live, source health, mail/Brevo, CF usage, versions, user search
- [ ] Emulator lab test of everything; test APK to owner; release only after OK; moviehouse.bond screenshots

## Done log (newest first; every production change lists its rollback)
- 2026-10-31 06:3x Branch viktor/1.2.53 created with the merge above.
