# 11 - The 10 ms wall, and the bee fleet that answers it

Measured live on 2026-08-23 against the deployed worker. Every number here came from the
Workers GraphQL analytics API, the Cloudflare API, or a request made from an ordinary
host. Read this together with `GATEWAY-LIMITS-2026-08-22.md`: that one is the subrequest
ceiling, this one is the CPU ceiling, and they are the same lesson twice.

## The report

> Everything played earlier. After an update nothing plays at all. It was fixed once and
> played again, then it stopped again on its own, with nobody changing anything.

Two screenshots from the owner's handset, 2026-08-24 01:22-01:26 local:

- the player showing **"Could not reach MovieHouse"** with a Try again button
- the detail page showing **"We tried every server and none of them would play this"**

## What it was not

Not the sources, not the CDN, not the network, and not the resolvers.

- The same titles, resolved from another Cloudflare colo at the same minute, returned five
  and six servers measured down to real video bytes at 1080p HEVC.
- `sacdn2.hakunaymatata.com` opened in the handset's own browser and answered with
  CloudFront's `MissingKey` XML, which is a reachable host refusing an unsigned request.
  `holly.cinemaos.in` answered too. Neither is blocked on that network.
- `/v1/health` reported `d1: write-ok, kv: write-ok`, so no storage quota was exhausted.
- The deployed script was byte-identical to the repo HEAD, and CI was green.

## What it was

The Cloudflare Workers **free plan gives each invocation 10 ms of CPU**, and the gateway
was crossing it. Workers analytics, script `moviehouse-api`, 2026-08-23:

| hour (UTC) | status | requests | cpuTimeP50 |
|---|---|---|---|
| 09:00 | success | 79 | 2.3 ms |
| 10:00 | **exceededResources** | **87** | **10.00 ms** |
| 11:00 | **exceededResources** | **20** | **10.00 ms** |
| 12:00-17:00 | success | 859 | 1.3-6 ms |
| 18:00 | **exceededResources** | **177** | **10.00 ms** |
| 19:00 | **exceededResources** | **38** of 59 | **10.00 ms** |

`cpuTimeP50` pinned at exactly 10000 us is the platform killing the invocation, not a slow
upstream. Subrequests averaged 10 per request against a cap of 44, so this was CPU alone.

A killed invocation reaches the app as HTTP 5xx. `Api.get` retries once and then throws,
which the player renders as "Could not reach MovieHouse". When the kill lands after a thin
sheet has already been assembled, the app renders "none of them would play this". Both
screenshots are the same bug.

The two spikes line up exactly with the two deploys that made a resolve more expensive:

- `8359bbf` + `ad2624e` at 10:36 and 10:46, which added origin peeling and a deeper
  ranking pass over every route.
- `bc57d6a` at 18:11, the biggest one. Fixing the cinemaos `_ck` parameter revived our own
  independent resolver, so nine live scrapers and their AES-256-GCM decrypt came back into
  every tap. The path had been silently returning nothing, which is to say silently costing
  nothing.

Why it seemed to recover on its own for a while: a play answer is cached at the edge for
120 to 600 seconds. Immediately after a deploy some titles were still being served from
payloads built before it. When those expired, every resolve was cold and expensive again.

### Why the 18:30 rollback changed nothing

`7e5d9ca` guarded the origin swap with `if (prefer && prefer.url !== r.url)`. By then the
URL had already been peeled to the origin further upstream, inside `unwrap()` at
`normalise()` time, so `prefer.url === r.url` and the branch never ran. The rollback was a
no-op for exactly the sources it was written for, and it did not touch CPU at all.

## The fix: split the invocation, do not cut the work

The ceiling is **per invocation**, not per account and not per day. So nothing was removed
from the answer. `mh-bee-1` through `mh-bee-8` run **this same `gateway/worker.js`** with
`IS_BEE=1` and take the two expensive jobs, each inside its own fresh 10 ms and its own
fresh 50 subrequests:

| endpoint | job | why it is the expensive one |
|---|---|---|
| `POST /v1/bee/probe` | one route measured down to real video bytes | manifest, variant and segment fetches plus byte sniffing, up to 3 subrequests and all the parsing |
| `POST /v1/bee/cin` | a slice of the cinemaos scrapers | AES-256-GCM decrypt per scraper, then JSON parse of a large source list |

```text
phone -> api.sourovstore.dev  (moviehouse-api, the orchestrator)
             |   TMDB metadata, ranking, cache, D1 + KV. ~2-7 ms CPU.
             |   one subrequest per bee call, where doing the job itself cost up to three
             v
         mh-bee-1..4.snrgngbd.workers.dev      account 2   (same file, IS_BEE=1)
         mh-bee-5..8.sourovstore.workers.dev   account 1   (same file, IS_BEE=1)
             probe / cin, each with its own 10 ms and its own 50 subrequests.
             BEE_URLS interleaves the two accounts, so the next bee in the order is
             always the next daily-request pool.
```

Behaviour is identical by construction: the bees call the same `checkRouteLocal` and
`cinemaosGatherLocal` this file has always used. Every resolver, source and ranking rule
stays where it was.

### Switches and secrets

| name | where | meaning |
|---|---|---|
| `USE_BEES` | orchestrator | `1` fans out, `0` does everything locally. Flipping it needs no deploy. |
| `BEE_URLS` | orchestrator | comma separated bee origins, tried in a rotated order |
| `BEE_KEY` | orchestrator and every bee | shared secret, sent as `x-bee-key`. Without it a bee answers 403. |
| `IS_BEE` | bees only | `1` makes the bee endpoints live and stops a bee from fanning out again |

### Failure behaviour

1. A bee call that fails, 403s, times out or is refused moves to the **next bee in the
   order**, which is the next entry in `BEE_URLS`.
2. If that one fails too, the orchestrator does the job **locally**, exactly as before the
   fleet existed.
3. `USE_BEES=0` disables the whole thing in one API call.

So the fleet can be half deployed, mid-rotation or entirely gone and the gateway still
answers. Order `BEE_URLS` so consecutive entries sit on different Cloudflare accounts, and
step 1 also becomes automatic failover between daily-request pools.

## Result, measured 2026-08-23 20:40-20:50 UTC

| test | before | after |
|---|---|---|
| 16 cold films, quick pass | killed at ~64% in the worst hour | 16/16 HTTP 200 |
| 6 cold TV episodes | the classic failure | 6/6 HTTP 200 |
| 4 deep passes (`full=1`) | the most expensive path | 4/4 HTTP 200 |
| `exceededResources` after the switch | 177 and 38 per hour | **zero** |
| orchestrator CPU p50 | pinned at 10.00 ms | 2-7 ms |
| bee CPU p50 | - | 0.6-2.7 ms |
| Game of Thrones S01E04, deep | 8 sources on 1 host | 10 sources across **7 hosts** |

Host diversity was a second casualty worth naming. The sweep was being killed before it
could reach anything but the fastest family, so every playable entry in the sheet sat on
`hakunaymatata` with an empty `mirrors` array, which left `PlayerScreen`'s mirror failover
with nothing to walk. More budget restored the spread on its own.

## Runbook

**Deploying a gateway change.** `gateway/worker.js` now runs as five scripts. Upload it to
all of them or they drift:

```
account 2 (2a32b6fbe7428f1dda56286a26300bdf): moviehouse-api  mh-bee-1  mh-bee-2  mh-bee-3  mh-bee-4
account 1 (77563fc6ddc6972e535f97bfb5e123bc): mh-bee-5  mh-bee-6  mh-bee-7  mh-bee-8
```

Nine scripts, two accounts, one file. The account 1 workers.dev subdomain is
`sourovstore`, created 2026-08-23; that account was empty until then (R-J2).

Always upload with `keep_bindings`, or the secrets and the KV and D1 bindings are wiped:

```json
{"main_module":"worker.js","compatibility_date":"2026-08-01","compatibility_flags":[],
 "keep_bindings":["secret_text","kv_namespace","d1","plain_text"]}
```

```sh
curl -X PUT -H "Authorization: Bearer $CF_TOKEN" \
  -F 'metadata=@metadata.json;type=application/json' \
  -F 'worker.js=@gateway/worker.js;type=application/javascript+module' \
  "https://api.cloudflare.com/client/v4/accounts/$ACCOUNT/workers/scripts/$NAME"
```

Set or rotate a single secret without touching the others:

```sh
curl -X PUT -H "Authorization: Bearer $CF_TOKEN" -H "Content-Type: application/json" \
  -d '{"name":"USE_BEES","text":"1","type":"secret_text"}' \
  ".../accounts/$ACCOUNT/workers/scripts/moviehouse-api/secrets"
```

**Adding a bee, including on another account.** Upload the same file as `mh-bee-N`, set
`IS_BEE=1` and the same `BEE_KEY`, enable its workers.dev subdomain, then append its origin
to `BEE_URLS` interleaved with the other account's entries. Nothing else changes.

**Checking whether the wall is being hit again.**

```sh
# any hour with cpuTimeP50 at 10000 and status exceededResources is the CPU ceiling
curl -s -X POST -H "Authorization: Bearer $CF_TOKEN" -H "Content-Type: application/json" \
  -d '{"query":"query{viewer{accounts(filter:{accountTag:\"ACCOUNT\"}){workersInvocationsAdaptive(limit:100,filter:{datetime_geq:\"YYYY-MM-DDTHH:MM:SSZ\"}){sum{requests subrequests}quantiles{cpuTimeP50 cpuTimeP99}dimensions{datetimeHour scriptName status}}}}}"}' \
  https://api.cloudflare.com/client/v4/graphql
```

## What the free plan actually costs us

Per cold resolve, measured on 2026-08-23: **1 orchestrator invocation and about 13 bee
invocations**. Cached answers cost one invocation and no bees.

| limit | free | where it bites first |
|---|---|---|
| CPU per invocation | 10 ms | solved by the fleet, add bees to add headroom |
| Subrequests per invocation | 50 | 44 cap in `qfetch`, plus 50 more per bee |
| Requests per day, per account | 100,000 | two accounts, ~14,000 fully cold resolves a day in total |
| KV writes per day | 1,000 | why `storePut` sits behind a swappable store |
| KV reads per day | 100,000 | shared with everything else on the account |
| D1 rows written per day | 100,000 | health and cache writes |
| D1 rows read per day | 5,000,000 | not close |

### Where the remaining ceiling actually sits

Two accounts give 200,000 invocations a day. A cold resolve spends about 14 of them, a
cached tap spends one. So the fleet tops out near **14,000 fully cold resolves a day**, and
a great deal more taps than that, because a popular title is resolved once and served from
cache to everybody else.

Running out is not a crash and nothing is corrupted. Cloudflare answers `error code: 1027`
for the account that is spent, `beeCall` steps to the next pool, and if both pools are gone
the orchestrator does the job locally exactly as it did before the fleet existed. Only then
can the 10 ms wall return, and only until 00:00 UTC, when both pools reset.

The genuine single point of failure is that `api.sourovstore.dev` and the orchestrator both
live on account 2. After the split account 2 spends roughly seven invocations per cold
resolve and one per cached tap, so it is not the pool that runs out first.

Every one of these limits disappears on Workers Paid at 5 USD a month, which also raises CPU
to 5 minutes and subrequests to 10,000. The fleet is the right free answer and it is not a
substitute for that once there are real users. The signal to switch: cold resolves passing
about 10,000 a day, or D1 row writes approaching 100,000 a day.
