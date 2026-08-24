# 12 - Peeling to the origin: what was tried, what broke, what shipped

Everything here is measured. It includes the attempt that failed in production, because
that failure is the reason the shipped version is shaped the way it is.

## The problem

On the independent path (`?nopvr=1`), most proven-playable streams were running through
third-party `*.workers.dev` relays. None of those hosts belong to us. When one hits its own
quota it answers 429 and the viewer is told the server will not play, while the file behind
it is perfectly available.

Seven relay-only sources were taken apart and each origin was called directly: all seven
answered 200 with a real playlist, and with no headers at all. The variants inside are
relative paths, so they resolve against the origin on their own.

Three reasons the peeler could not see them:

1. `unwrap()` refused to peel unless the inner URL already "looked like media". These
   origins are shaped `https://host/<id>/pl/<gzip blob>`: no extension, no `/hls/`.
2. Two wrapper shapes carry no query string at all: `https://relay/https://origin/...`
   and `/hls/<base64 of the origin URL>`.
3. `routesFor()` health-sorted every route, so a relay measured a hundred times outranked
   an origin never seen. `measure()` is given `maxRoutes` 2, so the origin was never tried,
   which taught the health table to prefer the relay even harder.

## Attempt 1, deployed and rolled back in six minutes

The deep peel was put inside `unwrap()` and the origin was promoted ahead of `direct`.
Lab evidence looked good: 24 of 29 first routes returned media against 22 before.

In production, 25 of 28 titles fell to 8. Two causes, neither visible in the lab:

- **mb2 went 403 everywhere.** `unwrap(s.raw)` rebuilds headers from the URL alone, so it
  dropped the headers the scraper had attached to the source object. Without the CloudFront
  cookie, `sacdn`/`hakunaymatata` refuse everything.
- **`va` answered `segment-400` and `segment-414`.** For that family the wrapper is doing
  real work one layer *below* the manifest, shortening segment URLs. The origin serves the
  master playlist perfectly, which is exactly why a manifest-only probe called it healthy.

Rolled back in six minutes, all nine scripts restored to
`ca0d6b50b3fd4990c2e20e0484283667486bb7887f5dee2492fd0e6a19754ffd`, all 13 bindings intact.

Two lessons, both now baked in:

- `unwrap()` is not a peeler you can change freely. `normalise()` builds `s.url` from it,
  and `s.url` is the `direct` route, so changing it changes what every source **is**.
- A probe that stops at the manifest cannot tell you whether a route plays. `mh-probe` now
  follows manifest to variant to first segment and asks for real bytes.

## What shipped

- `unwrap()` untouched. `direct` is byte-identical to before for every source.
  **Verified on 37 live sources: route #1 unchanged, 37 of 37.** A regression on the first
  attempt is therefore not possible.
- New `unwrapDeep()`, used only to **append** routes. It peels through wrappers whose
  target does not look like media, and through both query-less shapes.
- The origin takes slot 2, the slot `measure()` would otherwise spend on another wrapper of
  the same file. `direct` is pinned to slot 1 regardless of the health table.
- Origin headers are everything the source carries **plus** everything peeling revealed.
  Never less, never invented. A guessed Referer 404s vidapi-sabrina; a dropped CloudFront
  cookie 403s every mb2 source.
- Bare is only tried when nothing was harvested. Against a signed origin it is a guaranteed
  403 that would waste the source's last attempt.
- `?embed=` is never peeled. That value is a player page and cinemaos ships an extractor
  for it; peeling it turns a working route into HTML. Caught on q4/hanerix.
- Route list grew from 6 to 8. Nothing was removed.

## Measured

**Segment depth, from Cloudflare ORD, over 18 live sources**, following manifest to variant
to first segment, counting only routes 1 and 2 because that is all `measure()` tries:

| | reached real video bytes |
|---|---|
| before | 7 / 18 |
| after | **12 / 18** |
| lost | **0** |

All five gains are `vf`/Vidfast, where route 1 fails and the peeled origin behind it serves
a segment.

**Live A/B, 28 titles from the captured PvrPlay catalogue, `?nopvr=1`, same titles both
runs, minutes apart:**

| | before | after |
|---|---|---|
| proven-playable sources | 99 | **116** |
| sources found | 239 | 206 |
| proven per source found | 41% | **56%** |
| on a third-party Worker | 48 | **42** |
| titles playable only via a third party | 11 | **9** |

Biggest movers: The WONDERfools 4 to 13, Our Sticky Love 3 to 10, Michael 2 to 7.

## An honest caveat about those numbers

The A/B runs four resolves at a time, and each cold resolve fans out to about a dozen bees.
That load is enough to make the `.site` origins throttle, so both runs undercount. Two
titles read as "lost" in the after run, Lucky Strike and The Gangster the Cop the Devil.
Both were checked independently: every one of their sources answers **200 with a real
playlist and a 200 segment** from the same Cloudflare edge, right now. The gateway had
marked them `forbidden`, which it reports as `maybe` and the app treats as a live candidate
to settle on the device. They were never lost.

The stable evidence is the pair that does not depend on load: route #1 unchanged 37 of 37,
and segment depth 7 to 12 of 18.

## Reproduce

```sh
curl -s -X POST https://mh-probe.sourovstore.workers.dev \
  -H 'content-type: application/json' \
  -d '{"urls":[{"url":"https://example/master.m3u8","headers":{}}]}'
```
Returns status, container, and how deep it got: `manifest`, `variant`, `SEGMENT-OK`, or
`segment-<status>`. `mh-probe` has no bindings and no secrets; delete it when this work is
finished.

## Still not done

Our own relay is not deployed. It is still wanted, for the sources that genuinely need a
proxy and for any future browser client. Its source is ready in
`MovieHouse/docs/03-proxy-and-cors.md`. This change removes the dependency where no proxy
was ever needed. It does not remove the need for one where it is.
