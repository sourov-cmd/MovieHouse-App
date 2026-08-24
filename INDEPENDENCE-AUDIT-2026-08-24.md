# 19 - Independence audit, 2026-08-24 evening

Asked by the owner: is the app really running on our own recovered sources now, and has
anything been left behind from PvrPlay or cinemaos. Everything below was executed live
against the running system on 2026-08-24. Nothing here is inferred from an earlier
document; where an earlier document was checked, it was re-measured.

## Verdict in one line

The recovery work is real and the deployed system is ours, but **"we depend on nobody" is
not true yet**: PvrPlay is still enabled in production, and with PvrPlay excluded the app
falls back to being 100% dependent on cinemaos.live.

## What was proven true

| Claim | Evidence, 2026-08-24 |
|---|---|
| The running gateway is the repo | Downloaded `moviehouse-api` from Cloudflare and compared: byte-identical to `MovieHouse-App/gateway/worker.js` (199,129 bytes), only the multipart boundary differs |
| The app talks to nobody but us | The only host in `app/src` and `app/build.gradle.kts` is `API_BASE = https://api.sourovstore.dev`. A resolver change is a Worker deploy, not an app release |
| Metadata, artwork, Tamil and subtitles are ours | `/v1/artwork?items=movie:550` returns TMDB art; `/v1/tamil?page=1` reports 293 pages / 7,032 titles against PvrPlay's 110; `/v1/subtitles/movie/550` returns 30 tracks and `tv/1396` returns 100 |
| Our own relay fleet is live and signed | `mh-relay-1` and `mh-relay-3` `/health` -> `{"ok":true,"keyed":true,"colo":"ORD"}`; a gateway-minted URL returns the manifest, the same URL without `&s=` returns 403 |
| The cinemaos protocol is genuinely ours | Signed and decrypted from an ordinary host with no PvrPlay in the path: movie 550 mb2 14 sources, va 3, vf 1; tv 1396 S01E01 mb2 12, va 3, vf 2 |
| The peeler works | A `sbcdn2.hakunaymatata.com` DASH source, called direct with its own headers: manifest 200, first segment 206 with `ftypiso5` bytes, no relay in the path |

## What was proven not true

`/v1/health` reports `usePvrplay: true`, `useCinemaos: true`, `useVidnest: false`.

15 titles resolved twice, `full=1`, paced one at a time with a 4 s gap. 8 films taken from
the live `/v1/home` feed, 5 series from the same feed, plus Fight Club and Game of Thrones
as anchors comparable with the 2026-08-22 run.

| | with PvrPlay | with `?nopvr=1` |
|---|---|---|
| titles that play | **15 / 15** | **13 / 15** |
| sources returned | 206 | 151 |
| proven down to real video bytes | 103 | 61 |
| resolvers that contributed | moviebox, redflix, cinemaos-direct | **cinemaos-direct only** |

Failures without PvrPlay: Breaking Bad S01E01 (0 sources) and Spider-Man: Brand New Day
(3 sources, 0 proven). Mutiny fell from 7 proven to 1. Breaking Bad had returned 12 mb2
sources to a direct cinemaos call minutes earlier, so that zero is cinemaos throttling a
datacentre under a paced load, which is itself the point.

Where the proven-playable sources actually live:

| host | with PvrPlay | with `?nopvr=1` |
|---|---|---|
| `*.hakunaymatata.com` (MovieBox's own CDN) | 96 | 55 |
| `*.streamflixserver.site` | 2 | 3 |
| third-party `*.workers.dev` | 5 | 3 |

So the honest shape of the system today is: **cinemaos.live -> MovieBox's CDN**. Ours are
the gateway, the measurement and ranking, the metadata, the peeler and the relays. The
media origin is not ours, and the ability to mint a signed MovieBox URL is not ours.

## The third-party Worker question, answered

The peeler did most of this job: only 5 of 103 proven-playable sources still sit on a
third-party `workers.dev`, and route 1 is a direct origin for almost everything.

What is left: cinemaos `va` (Vidapi) still arrives wrapped in strangers' Workers. Measured
today across two titles: `flowersaint.mashlestream.workers.dev`,
`video-proxy.parlascent.workers.dev`, `video-proxy.proxy-cinemaos.workers.dev`,
`m3u8video.mashstream.workers.dev`, `video-proxy.stormstream.workers.dev`,
`cinemaos.scrapeworker.workers.dev`, `cinemaos.storystream.workers.dev`. They are peeled
at runtime, but the upstream behind them (vidapi.xyz) has never been captured as a
resolver of our own.

## What is still missing, with the exact blocker

| Source | State today, measured | Blocker |
|---|---|---|
| MovieBox origin | `h5-api.aoneroom.com` answers a Worker **429**; web BFF auth is ours but returns no streams to a datacentre; mobile BFF wants `x-tr-signature` | non-Cloudflare egress, or the key inside `libnms.so` |
| ShowBox / FebBox (`s3`, 4K) | every step anonymous; `file_download` -> `{"code":0,"msg":"Please log in first"}` | one free FebBox account's `ui` cookie. **No egress needed** |
| VidNest (`vn`) | cipher ours; ordinary host returns 2 goodstream.cc streams; Worker gets **403** | egress. Code is written and gated off behind `USE_VIDNEST` |
| Vidfast (`vf`) | Worker gets **403** | egress |
| redflix / hanerix / q4 Nebula | `tools/hanerix.py` produced fresh HLS plus English VTT today | not wired into `gateway/worker.js`, and there is still no tmdb -> embed-id path that does not go through PvrPlay |
| Vidapi (`va`) | reachable, but only ever consumed through cinemaos | capture vidapi.xyz as our own resolver |
| Vidcore (`vc`), Xpass (`h0`) | located inside vidapi.xyz; `vc` folds back to vnest | same egress |
| Rive (`z2`) | upstream never located, returns nothing | find it, lowest priority |
| Bangla OTT | Bongo's API base URL still unknown, Hoichoi and Bioscope not started | Bongo `base.apk` from the owner |
| `sub.vdrk.site` subtitles | live, carries a Bengali track, found during the VidNest capture | not wired in. Cheap win |
| net77, `/api/screenscape-extract` | dead upstream on all three PvrPlay hosts: `found:false` and HTTP 404 | nothing to recover |
| `/api/live-matches` | deliberately not rebuilt, the owner does not want sports | decision, not a gap |

## Three risks found in the backups themselves

1. **The backup repos were stale, and silently so.** `MovieHouse` and `MovieHouse2` carried
   a 2717-line `gateway/worker.js` against the live 4126, missing the `_ck` parameter
   cinemaos began requiring on 2026-08-23. Proven live on Fight Club: `_gt` alone -> 403
   `{"error":"Forbidden"}`, `_ck` alone -> 200, both -> 200, neither -> 403. Deploying the
   backup would have produced zero cinemaos sources and looked like an upstream outage.
   Fixed on 2026-08-24: all three repos now carry the byte-identical live gateway, plus
   `relay/` and `tools/`.
2. **`resolver-independence/tools/cinres.py` still carried both 2026-08-22 bugs**, keys
   decoded as hex and TV asked with `s`/`e`, and had no `_ck`. Rewritten and verified live.
3. **`RUNBOOK-PORTABILITY.md` never mentioned the bees or the relays**, so a move would
   have carried the gateway and left `BEE_URLS`, `BEE_KEY`, `RELAY_URLS`, `RELAY_KEY` and
   `USE_BEES` behind. Section added, with the interleaving rule and a sha256 check for
   confirming a repo copy really is the live script.

## Order of work agreed with the owner

1. Bongo, then Hoichoi, then Bioscope.
2. FebBox account, which needs no egress and unlocks the 4K family.
3. An egress that is not a Cloudflare Worker: `vn`, `vf`, redflix/hanerix, q4 Nebula and
   the MovieBox web BFF test all fall out of one small box.
4. MovieBox origin, the real prize.
5. `va` as our own resolver, `sub.vdrk.site`, then `z2`.
