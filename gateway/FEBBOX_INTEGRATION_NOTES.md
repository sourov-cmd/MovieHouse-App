# FebBox / ShowBox integration — moviehouse-api gateway

**Date:** 2026-08-28
**Build:** `febbox-2026-08-28`
**Deployed worker sha256:** `cd51d880ad0bac14158b82f4339aaf6083c4d499b1308190ffaa18a0c55eb5d6`
**Live:** account 2 `2a32b6fbe7428f1dda56286a26300bdf`, script `moviehouse-api` (api.sourovstore.dev)

## What was added
A new resolver family, **FebBox/ShowBox (`s3d`)**, added *alongside* every existing
resolver (nothing removed, nothing modified except two function signatures). Highest
quality family in the system: direct MKV/MP4 up to 2160p, HTTP Range, streams direct from
the CDN (video bytes never pass through the Worker).

Added functions (between vidnestGather and gather):
`febSize`, `febIsDir`, `febJson`, `febHtml`, `febboxShare`, `febboxWalk`, `sleep`,
`febboxDownload`, `febboxPick`, `febboxGather`.

Wiring:
- `gather()` — a `useFebbox = env.USE_FEBBOX === "1" || febboxForce` block on the SLOW
  bucket with its own generous AbortSignal, so it never delays the fast families.
- `playCacheKey()` / `routePlay()` — `?febbox=1` (febboxForce) is part of the cache key,
  exactly like `?nopvr=1`, so it can be measured per-request without a deploy.
- health — reports `useFebbox` and `febboxKeyed`.

## The chain (learned live)
1. `GET showbox.media/search?keyword=` -> movie/tv slugs
2. slug page -> `/detail/<id>`
3. `GET showbox.media/index/share_link?id=<id>&type=<1 movie|2 tv>` -> febbox share key
4. `GET febbox.com/file/file_share_list?share_key=<key>&pwd=` -> file_list (ANONYMOUS)
5. `GET febbox.com/file/file_download?fid=<fid>&share_key=<key>` with cookie `ui=<JWT>`
   -> direct CDN url. **Only this step needs the token.**

## The bug that was fixed (why v1 emitted 0 sources)
`file_download` returns:
```json
{ "code":1, "data":[ { "download_url":"https://...", "quality_list":[{"download_url":"..."}] } ] }
```
`data` is an **array**. The first `febboxDownload` read `j.data.download_url` (undefined on
an array) so it always returned null. Fixed to walk `data[]`, each item's `download_url`,
then its `quality_list[].download_url`.

## Live proof (2026-08-28)
- Fight Club 4K url: `HTTP 206`, `Content-Range: .../40606601521` (40.6 GB), CORS `*` -> streamable.
- Inception full pass (no flag): febbox-direct active, 2160p MKV + 1080p.
- Interstellar: 3 FebBox (2x 2160p MKV + 1080p). Breaking Bad S1E1: 2160p MKV + 1080p.
- Instant play unchanged: first released working source is still `mb2` (MovieBox), not febbox;
  fresh quick-tap gatherMs 1489-3246ms, same as the flag-OFF baseline. FebBox rides the slow
  bucket and never blocks the tap.

## Gotchas
- FebBox rate-limits an impatient folder walk into a false empty -> `febboxWalk` paces
  (sleep 250/dir) and retries once. TV needs season-folder recursion via parent_id/fid.
- Some ShowBox entries carry a dead share (`code:-1`) -> `febboxShare` tries up to 4 search
  candidates before giving up; another resolver still covers the title.
- `file_size` arrives as a string like "3.19 GB" -> `febSize` parses KB/MB/GB/TB to bytes.

## Config
- Secret `FEBBOX_UI` = the febbox `ui` JWT cookie (set on the live worker).
- `USE_FEBBOX` = "1" (default ON as of 2026-08-28, after live proof).
- Per-request override `?febbox=1` still forces it on for measurement.
- Rollback: redeploy `/home/user/cf-backup/LIVE_BASELINE_worker.js`
  (sha `69112e5f0d8fb641cbc0e1064438517b0620a5db591a8558427ddd0d6e1ada18`).
