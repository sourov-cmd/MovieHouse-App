# 10 — Why every episode after the first would not play, and what it really was

Measured live on 2026-08-22 against the deployed worker. Nothing here is inferred from
reading code; every number came from `wrangler tail`, the Workers GraphQL analytics API,
or a request made from an ordinary host.

## The report

> Series do not play. The first episode plays, the ones after it do not, whether the
> episode is changed from the player, from the details page or from search. Plenty of
> titles play on pvrplay.online and not in our app.

## What it was

Not the resolvers, not the app's episode handling, and not the sources. The gateway was
being killed by the Cloudflare Workers per-invocation limits, and the app reads that as
"this episode has no server".

`wrangler tail` on `moviehouse-api`, eight cold television episodes, 2026-08-22:

| outcome | count | what the app received |
|---|---|---|
| `exceededCpu` — "Worker exceeded CPU time limit." | 4 | HTTP 503 `error code: 1102` |
| `ok` but zero sources | 1 | HTTP 404 |
| `ok` | 3 | a truncated list |

**Seven of the eight** also threw `Too many subrequests by single Worker invocation`
inside the resolve. Every one of those throws was swallowed by a `catch` in `gather()` or
`measure()`, so the answer came back looking merely thin rather than broken. That is why
one episode would report two servers here and fifteen on the site the resolvers came from.

Workers analytics for the 25 hours to 2026-08-22T18:00Z, script `moviehouse-api`:

| status | requests | subrequests/req | CPU p50 |
|---|---|---|---|
| success | 4093 | 9.9 | 1.4 ms |
| exceededResources | 188 | 21.9 | 13.4 ms |
| clientDisconnected | 52 | 26.6 | 60.9 ms |
| scriptThrewException | 18 | 15.3 | 7.0 ms |

## Why the *first* episode always played

A cached play answer costs one lookup and about 1.4 ms of CPU. Episode 1 is always the
cached one:

- `MainActivity.warm()` resolves `season 1, episode 1` the moment a card is tapped.
- `DetailScreen` resolves `season, episode 1` again while the page is being read.
- Every viewer of a series watches episode 1, so it stays warm in the edge cache and KV.

Every other episode is resolved cold, and a cold resolve was:

- 3 resolver hosts x 5 endpoints = 15 subrequests, two of those endpoints dead
  (`/api/net77` answers `{"found":false,"cfBlocked":true}` on all three hosts,
  `/api/screenscape-extract` answers HTTP 404 on all three — checked 2026-08-22),
- plus 9 cinemaos scrapers, six of which return nothing,
- plus a measurement pass over up to 60 sources, each up to 5 routes, each route up to 3
  fetches,
- plus **the entire deep pass again inside `ctx.waitUntil` of the same invocation**, which
  spends the same invocation's CPU and the same invocation's subrequest allowance.

The free-tier ceiling is 50 subrequests per invocation. The tap could not fit inside it.

Films mostly escaped it because a film is one cache entry and the detail page warms
exactly the thing the Play button will ask for. A series has one warm entry and dozens of
cold ones, which is the whole of "the first one plays and the rest do not".

## The fix, gateway side (no app update needed)

1. **A subrequest quota per invocation.** Every outbound call goes through `qfetch()`
   against a budget of 44. When it runs out, `measure()` returns the source as
   "not measured yet" (`ok: null`, edge-blind), which the app already treats as a live
   candidate and races on the device. The platform never gets to kill the invocation.
2. **The dead endpoints are gone.** `net77` and `screenscape-extract` were six subrequests
   per resolve for something that cannot return a source.
3. **One resolver host on the tap, all three on the deep pass.** The three hosts are the
   same software answering with the same sources.
4. **Three cinemaos scrapers on the tap** (`mb2`, `va`, `h0` — the only three that
   produce), all nine on the deep pass.
5. **No self-recursion.** The deep pass is no longer started from inside `ctx.waitUntil` of
   the tap. The app asks for `full=1` itself, one line after the quick call, on its own
   invocation with its own budget.
6. **Smaller reads.** Manifests are parsed from 120 KB instead of 400 KB, and a segment
   sample is 64 KB instead of 256 KB. Same verdict, a fraction of the CPU.
7. **An empty result is HTTP 200 with `count: 0`,** never 404. A 404 became
   `IllegalStateException("HTTP 404")` in the app and surfaced as "Could not reach
   MovieHouse".
8. **A good answer is cached for 600 s** instead of 240 s.
9. `budgetUsed` and `budgetDenied` are in every play payload, so this can never go
   unnoticed again.

## The fix, app side (in the next build)

- `Api.get()` retries once on a 5xx. A 5xx from this gateway is the resolve being cut off,
  not a verdict about the title.
- The player never refuses to start when every source is marked `ok == false`. Of 240
  sources surveyed on 2026-08-22, 79 that the edge recorded as dead served real video from
  an ordinary network.

## Measured, before and after

Same cold episodes, same client, disjoint episode numbers so neither side warmed the
other's cache:

| | HTTP 503 on a cold episode | median answer |
|---|---|---|
| before | 4 of 13 | 6-10 s |
| after | 0 of 13 | 1.7-4 s |

Playback was then confirmed by decoding a real video frame with ffmpeg from the first
source each answer offered.

## If it ever comes back

    GET /v1/play/...            budgetUsed / budgetDenied in the payload
    GET /v1/health              build id and the subrequest cap in force
    wrangler tail moviehouse-api   outcome exceededCpu / "Too many subrequests"
    GraphQL workersInvocationsAdaptive, dimension status

`budgetDenied > 0` means the invocation ran into its own ceiling and stopped measuring.
That is survivable. `exceededCpu` in the tail is not: it means the platform stopped us
mid-answer and the viewer got nothing.
