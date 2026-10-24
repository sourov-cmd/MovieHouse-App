# mh-account, exactly as deployed 2026-10-25 ~23:05 UTC (build: lastseen)

This folder is the live source of the Cloudflare Worker `mh-account` (account
2a32b6fb…) at this build, including the 2026-10-25 D1 write-budget fix. Modules were
fetched from Cloudflare immediately before the deploy (byte-identical across two fetches
an hour apart), only `auth.js` was changed, deployed, fetched back and verified.

## The one change (auth.js `ahMe`)
`/v1/auth/me` no longer rewrites `sessions.last_seen` on every call. It refreshes only
when the stored value is older than 15 minutes (`now - Number(s.last_seen || 0) >
15 * 60_000`; ahNow is ms). Before this, every /me call — the app makes several a day
per phone — rewrote the row plus indexes (≈3 rows), which with the fleet's traffic
pushed the free D1 write budget (`moviehouse-store`, 100k rows/day) past the edge twice
in a row (109,359 on 2026-10-24; 108,479 by 22:00Z on 2026-10-25), and sign-ins failed
with the quota "busy" 503 until the 00:00 UTC reset. Admin "last active" display
granularity becomes 15 minutes (cosmetic only).

## Why the threshold is what it is
`me_last_seen.test.mjs` (10 checks, passing) pins the rule: stale → refreshed + exactly
one session write; fresh → zero writes; 16 min stale → refreshed; 5 min stale → zero
writes. The first draft used `> 900` (0.9 s — ahNow is ms); the test caught it before
deploy. `auth.test.mjs` 112/112 still pass with the patched module.

## Deploy method (proven pattern from deploy-modular.sh)
Multipart PUT with `keep_bindings` for secret_text/kv_namespace/d1/plain_text/
ratelimit/r2_bucket; module content-type `application/javascript+module`. Live after
deploy: /v1/auth/me 401 (session lookup OK), login unknown account 404 no_account,
/v1/app/latest?app=tv 200. Evidence: /mnt/documents
moviehouse-evidence/d1_write_quota_fix_2026-10-25.md (also roadmap.md).

## Known test failures that are NOT this change
Running the repo's account tests against the LIVE modules fails admin/app/downloads/
downloads.sync/hardening identically with and without the patch — the live worker is
ahead of `gateway/account-live` (downloads `mb_ref` column, admin changes, build
string). Reconcile `gateway/account-live` on purpose later; this folder is the truth
until then.

## Follow-up if growth keeps pushing writes up
Next measured candidates: gateway `mbdiag` ingest dedupe and `searches` upserts.
Measure first, change after.
