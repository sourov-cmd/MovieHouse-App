# Live Worker source snapshot — 2026-10-30

Every file here was downloaded **from the Cloudflare API** (the deployed script, not from git) on
2026-10-30, so this directory is the authoritative record of what is actually running.

Why it exists: the repo had drifted behind production. `gateway/account-live/` on `main` was
several weeks old (e.g. `auth.js` 71,039 bytes in git vs 114,629 bytes live), and the
`mh-account` build string in production was `mh-account-2026-10-30-mailguard1` while the newest
snapshot in git was `mh-account-2026-10-13-failover1`. A redeploy from the repo would have
silently rolled production back.

## How it was captured

```
GET /client/v4/accounts/{account_id}/workers/scripts/{script}
Authorization: Bearer <API token>
```

The response is `multipart/form-data`; each part is one module of the Worker. The parts were
written out verbatim (no reformatting, no trailing-newline normalisation).

## What is in here

| Directory | Account | Worker | Modules |
|---|---|---|---|
| `mh-account/` | CF-2 `2a32b6fbe7428f1dda56286a26300bdf` | `mh-account` | 14 |
| `moviehouse-api/` | CF-2 `2a32b6fbe7428f1dda56286a26300bdf` | `moviehouse-api` | 3 |
| `mh-lib/` | CF-3 `294bd2d053e6bb42ea36f5b4f459bad6` | `mh-lib` | 1 |
| `mh-share/` | CF-2 `2a32b6fbe7428f1dda56286a26300bdf` | `mh-share` | 1 |
| `mh-tg-stats/` | CF-2 `2a32b6fbe7428f1dda56286a26300bdf` | `mh-tg-stats` | 1 |
| `moviehouse-web/` | CF-4 `a5147a70d100de7c5018584ec8cda80a` | `moviehouse-web` | 1 |
| `mh-lane/` | CF-4 `a5147a70d100de7c5018584ec8cda80a` | `mh-lane` | 1 |
| `mh-store-bridge/` | CF-5 `7a4a24687b847849c010e2466c16b816` | `mh-store-bridge` | 1 |
| `mh-tg-release/` | CF-1 `77563fc6ddc6972e535f97bfb5e123bc` | `mh-tg-release` | 1 (bundled) |

`mh-tg-release/worker.js` is the deployed bundle; its readable source is
`moviehouse-telegram/worker.js` + `card.js`.

## Deployed build strings (proof of drift)

| Worker | Live build / modified | Newest in git before this snapshot |
|---|---|---|
| `mh-account` | `mh-account-2026-10-30-mailguard1`, modified 2026-10-30T16:21:50Z | `mh-account-2026-10-13-failover1` |
| `mh-lib` | modified 2026-10-24T21:47:04Z | `gateway/lib-worker/lib-worker.js` 32,798 B vs 49,366 B live |
| `moviehouse-api` | modified 2026-10-24T21:46:25Z | `gateway/worker.js` 336,826 B vs 357,417 B live |
| `moviehouse-web` | modified 2026-10-24T22:15:29Z | `moviehouse-web` repo HEAD 2026-10-08 |

## Rule from now on

Before deploying any Worker, diff the file you are about to push against the matching file in
this directory. If they differ and you did not intend the difference, stop — the repo is behind
production again.
