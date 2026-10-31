# Live state, 2026-10-14 (read this first; newer than HANDOFF.md)

This branch (`viktor/live-2026-10-14`, based on `viktor/admin-audit-2026-10-13`) holds the code that is
**actually deployed on Cloudflare** on 2026-10-14. `main` is behind (last 1.2.47 commit, 10-11).
Rule of the owner: never trust a repo blindly; before a change, download the live code
(`ops/fetch_live.py`) and diff it with the repo.

## Workers (account 2, Snrgngbd, zone sourovstore.dev)
| Worker | Live version | Code here | Rollback |
|---|---|---|---|
| moviehouse-api (api.sourovstore.dev) | 8682789e (2026-10-14 02:13Z) | `gateway/worker.js`, `gateway/lib.js`, `gateway/mb_adult_snapshot.js` | 80d818f0 (= `gateway/worker.js` of `viktor/admin-audit-2026-10-13`) |
| mh-account (account.sourovstore.dev) | BUILD failover1 (2026-10-13) | `gateway/account-live/*` (adds `store-remote.js`) | 23aafa9f |
| mh-lib (account 3, lib.moviehouse.bond) | 974eb721 (2026-10-14 14:55Z, BUILD mh-lib-2026-10-14-reads) | branch `viktor/lib-reads` `gateway/lib-worker/lib-worker.js` | 062af814 |

Deploy: `ops/deploy_worker.py <cf_n> <account_id> <script> <dir> worker.js <meta.json>` with
meta `{"compatibility_date":"2026-08-01","keep_bindings":["secret_text","plain_text","kv_namespace","d1","ratelimit"]}`
(keep_bindings MUST include `ratelimit`, or RL_API/RL_PLAY/RL_SEARCH are dropped). Upload every .js of the dir.

## What the 2026-10-14 moviehouse-api change does (incident 2026-10-13)
On 10-13 the primary D1 hit the free 5M-reads/day limit. Two amplifiers then burned the Workers and KV limits:
1. `/v1/mb-adult` answered an EMPTY list when D1 failed; app 1.2.43 refetches it per card (up to 5.4k/hour,
   ~31k of 74k account-2 requests that day). Now `routeMbAdult` never answers empty: memory, then the edge cache
   key `https://mh-internal.sourovstore.dev/lastgood/mb-adult` (30 days), then the baked `MB_ADULT_SNAPSHOT` (v6, 5,655 ids).
   A failed D1 read is retried after 60 s. `routeMbRecipe` reads its rows at most every 60 s and keeps last-good.
2. `storePut` fell back to the HEALTH KV for every write (537 KV writes; KV free = 1k writes/day). Now mbdiag
   and the play cache never fall back to KV; health falls back at most once per 15 min per isolate.
`apiAuthMode` is deliberately unchanged (D1 failure = auth off, safer than locking users out).
Tested: old vs new identical with D1 up; D1-down scenarios on a real canary (account 5); KV writes 125 -> 8 per 2 h.

## Accounts' user store
- `store_mode=local` since 2026-10-14 00:14Z: all users in primary D1 `moviehouse-store` (903 users after merge-back).
- Account 5 (Clipnetpro) failover D1 is STALE. Re-seed it from a fresh primary export before ever setting `store_mode=remote`.
- Admin panel numbers are cached 5 min with a 1.5M rows/day budget (past it, last numbers with `paused:true`).

## Free-tier limits (reset 00:00 UTC)
D1 5M rows read / 100k written per day per account; Workers 100k requests/day per account; KV 100k reads / 1k writes per day.
Account 4 `moviehouse-web` `*/30` cron reads >1M D1 rows/hour (website deferred by the owner until the app is perfect).

## Users and releases
Users stay on 1.2.43 (65). The Library (cinefreak) and movielinkbd are for the owner's test accounts first;
never remove a feature users already have.

## Library pipeline (since 2026-10-14 15:00Z, owner-approved)
Repo `sourov-cmd/moviehouse-lib-index` (public, free Actions minutes), branch `main`:
- `sync.yml` = Cinefreak (cinefreak.py, browser pass with 3 tabs, 45k D1 rows/day). Chains itself hourly (repo variable `LIB_SYNC_CHAIN=1`).
- `mlbd.yml` = movielinkbd (mlbd/, 40k D1 rows/day). Hourly schedule + self-chain (`LIB_MLBD_CHAIN=1`).
- `flags.yml` = MovieBox matcher every 6 h (shelves show only what MovieBox lacks; a title shows after it is checked).
- State: encrypted assets of the `state` release (index.sqlite.enc, mlbd.sqlite.enc). Logs print counts only.
- To stop: set the variable(s) to 0 and disable the workflow. Nothing here needs an AI to keep running.
- Progress log: `docs/VIKTOR-WORKLOG.md` on this branch (newest at the bottom).

## Open work (2026-10-14)
- movielinkbd: proven reachable from GitHub Actions (patchright chromium + xvfb, one Turnstile click);
  site index `/search-suggest/manifest` + `/assets/search-suggest/v<v>/<xx>.json` (~15.4k titles);
  playable link chain: title `a[data-dl]` (LCG-XOR encoded) -> `/file/A` -> `a[data-host=fsl]` -> `/file/B` -> `fsldownload.com/d/...`
  (works from any IP, Range 206, lived >= 6 h). Probe code: branch `viktor-mlbd-probe` of moviehouse-lib-index.
- cinefreak (moviehouse-lib-index `sync.yml`): Turnstile since 10-11 blocks new file codes; daily run only.
