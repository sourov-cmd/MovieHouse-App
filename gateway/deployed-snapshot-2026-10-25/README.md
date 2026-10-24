# Deployed snapshot — 2026-10-25 (LIVE modules, NOT repo source)

## What this is

Byte-exact copies of the **live deployed** Cloudflare Workers, downloaded via
`GET /workers/scripts/{script}` (multipart body, one part per module):

| File | Worker | Account | Module |
| --- | --- | --- | --- |
| `worker.js` | `moviehouse-api` (api.sourovstore.dev) | acct2 (Snrgngbd — API, account, store) | main module |
| `lib.js` | `moviehouse-api` | acct2 | imported module |
| `mb_adult_snapshot.js` | `moviehouse-api` | acct2 | imported module |
| `lib-worker.js` | `mh-lib` (lib.moviehouse.bond) | acct3 (Sourovpranta — mh-lib, moviehouse.bond) | main (single) module |

These are the versions running in production as of 2026-10-25, **after** the
18+ consent-search fix below was deployed.

## CRITICAL: repo source was behind production

The gateway `worker.js`/`lib.js` in this repo on 2026-10-25 was **behind** the
live deployment. The live gateway already contained, and the repo lacked:

- X-MH-Sig session-signature verification (money path / `/v1/mb-recipe`,
  `/v1/mb-adult` want a real session; verifier is the account worker)
- `authMode` strict/soft/off config from `app_config`
- `/v1/lib/adult` (routeLibAdult, Midnight tab row) + `mb_adult_snapshot.js`
- MLBD id base `2100000000` (`MLBD_BASE`), `siteSoft` (empty rows on index
  errors instead of 500s), `aka` on cards, blocked-IP config
- `mh-lib` live `libSearch` uses FTS (`lib_fts MATCH`) with the 40-char prefix
  guard — the repo copy still walks LIKE patterns

**Rule for every future deploy: build the bundle from this snapshot (or a repo
updated to it), never from the stale repo src. Deploying the old repo
`worker.js` would delete live signature verification, the adult-snapshot
route, and other production behavior.**

## 18+ consent-search fix deployed 2026-10-25 (owner rule)

> "Adult কন্টেন্ট ইউজার চালু না করলেও সার্চ থেকে শুরু করে যেকোনো যায়গায় দেখাবে না"

Both `patches/*.patch` implement: `libSearch`/`routeLibSearch` take
`adultOk` (gateway reads `adult=1`); Family Mode always overrides; **every
caller without the flag gets adult rows refused (fail closed)**. The gateway
also filters `adult` cards itself, so the rule held even before `mh-lib`
learned the flag (defense in depth). Cache keys include the consent flag, so a
consenting and a non-consenting phone never share a cached answer.

Live proof (2026-10-25, real API, `q=hot`):

| caller | before | after |
| --- | --- | --- |
| no flag (old build, any bot) | 30 results, **1 adult card** (leak) | 29 results, **0 adult** |
| `family=1` | 30 results, 0 adult | 30 results, 0 adult |
| `adult=1` (all three consent locks) | 30 results, 1 adult | 30 results, 1 adult |

App side: `Api.fam()` sends `adult=1` only when `Settings.adultOnHome()` opens
(family off + 18+ consent + age confirm); commit `e973d232` + Robolectric test
`app/src/test/java/.../AdultConsentQueryTest.kt`. Gateway/index patches are the
server-side halves; the repo's older `lib.js`/`lib-worker.js` copies carry the
same idea but need re-merging into the live-source snapshot at next repo sync.

## Verified deploy procedure (use `gateway/deploy-modular.sh`)

1. `GET /workers/scripts/{name}` → multipart body; split on the boundary from
   line 1 (`--<hex>\n`); part format
   `\nContent-Disposition: form-data; name="X.js"\n\n<body>\n`.
2. Edit module(s) in place, `node --check` each.
3. `PUT /workers/scripts/{name}` multipart:
   - field name **must equal the module file name** (`lib.js`, `worker.js`,
     `mb_adult_snapshot.js`) — curl `-F 'name=@file;type=application/javascript+module'`
     uses the *file name* as module name, so files must be named exactly
   - `metadata.json`:
     `{"main_module":"worker.js","compatibility_date":"2026-08-01","compatibility_flags":[],"keep_bindings":["secret_text","kv_namespace","d1","plain_text","ratelimit"]}`
     (mh-lib: main `lib-worker.js`, compat `2025-09-01`, keep `secret_text,d1`)
4. Verify after deploy: `/v1/health` 200; `GET /v1/mb-recipe` with the old-UA
   recipe byte-count unchanged; then the probe table above.

Deploy log 2026-10-25: `moviehouse-api` PUT success (3 modules), `mh-lib` PUT
success; health 200 before/after; recipe 8565 bytes before == after.
