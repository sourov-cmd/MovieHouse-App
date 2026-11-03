# MovieHouse verification handoff — 2026-11-04 (Dhaka)

## Owner constraints
- No subagents. Work directly.
- Owner-only Mobile and TV test builds first; no public release, merge to main, or production deployment without explicit approval.
- moviehouse.cyou redesign deferred. moviehouse.bond screenshots/metrics work after app readiness.
- Retain poster shelves (Hollywood, Bollywood, Bengali Movies, Bengali Natok, etc.); no separate generic Categories section.
- Desired source scope: MovieBox, MovieLinkBD, Cinefreak; exclude pvrplay and cinemaos. Source access must be authorized; do not bypass access controls or remove third-party branding without rights. Do not implement pornographic-content collection/enrichment. Family safety and filtering can be audited.
- Persist work and evidence in GitHub; do not assume prior reports describe current live state.

## Verified this session (read-only checks)
- Custom skill GitHub authentication succeeded (HTTP 200), login sourov-cmd.
- All five Cloudflare token slots successfully listed their respective accounts (HTTP 200, success:true). Slot 2 is the snrgngbd account identified by owner as paid. Billing credits, expiry, entitlements and usage are NOT verified.
- GitHub /user/repos returned 13 entries including unrelated repos; do not treat all as MovieHouse scope.
- MovieHouse-App PR #65: open, draft, unmerged; head viktor/1.2.53 at dc58d4b3845debe2d0072895f59ecf964504c574.
- Read docs/VIKTOR-PROGRESS-2026-10-31.md on that branch. This is prior-agent evidence, NOT independently validated runtime behavior.
- Latest head CI run 41613814034 failed in Unit tests. Debug build, signed release build, signing verification and APK uploads were skipped. Older successful builds do not validate this head.
- ci-logs RUN.txt identifies run 41613814034 on merge SHA 8e565d03a5d48cc193f49d6f78b815da4df301ba (65/merge).
- ci-logs/build-tests.log shows NoSourceNameInUiTest failure: LibMerge.kt string "only what MovieBox does not play, one copy per title, never 18+". Need inspect test/source to determine whether scanner is matching a comment or actual UI; do not weaken tests or hide attribution to force green.
- Release bot fetch workflow specifies every five minutes, but recent successful runs were separated by hours: Nov 3 UTC 01:11, 07:55, 15:48, 21:18. Run 41720539278 succeeded. This establishes scheduling gaps, not the cause of delayed heartbeat; inspect worker heartbeat/logs and GitHub scheduling before changing anything. Workflow success does not establish Telegram delivery or successful data ingestion.

## Still not verified
Live deployed Worker versions vs repo, actual device playback/download/brightness/subtitles, shelf dedupe, Music behavior, Family Mode coverage, admin analytics correctness, watching stats, Cloudflare billing/costs, bot heartbeat internals.
Previous progress log reports Cinefreak recent-file access blockers and unfinished admin/CF usage work; do not claim full ingestion or all features completed.

## Test environment constraint
Owner offered a temporary dedicated server but this execution environment cannot connect over SSH/raw TCP. No server login or emulator test was performed. Do not store the plaintext credentials the owner pasted into chat. Owner should rotate them and use secure credential storage for any future supported access route.

## Next safe steps
1. Inspect CI failure and workflow release triggers before code changes/build dispatch.
2. Compare deployed Worker metadata and safe health responses against relevant source snapshots.
3. Establish supported emulator/device testing route; report untested Mobile and TV behavior clearly.
4. Implement scoped changes on a test branch, run meaningful regression checks, record commit SHA and evidence. Never release to users without owner's express approval.

Evidence:
- https://github.com/sourov-cmd/MovieHouse-App/pull/65
- https://github.com/sourov-cmd/MovieHouse-App/actions/runs/41613814034
- https://github.com/sourov-cmd/MovieHouse-App/blob/viktor/1.2.53/docs/VIKTOR-PROGRESS-2026-10-31.md
- https://github.com/sourov-cmd/moviehouse-release-bot/actions/runs/41720539278
