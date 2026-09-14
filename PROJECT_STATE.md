> # ℹ️ 2026-08-21-এর পরিকল্পনা — বর্তমান অবস্থা নয় (নোট যোগ 2026-09-14)
> লক্ষ্য ও প্রয়োজনীয়তা বোঝার জন্য ভালো, কিন্তু লাইভ অবস্থা/ভার্সন/পদ্ধতির জন্য
> **`docs/HANDOFF.md`-র "CURRENT STATE — 2026-09-14" ব্লক** পড়ুন।

# MovieHouse — Project State and Plan

Last updated: 2026-08-21 (second pass)

Read this first, then `REQUIREMENTS.md`, then `GATEWAY-BEES-2026-08-23.md` for how the
gateway is deployed today (it runs as five scripts, not one) and why. Between them, a new session can continue without
anything being re-explained. Requirement ids like **R-D4** point into `REQUIREMENTS.md`.

## 1. Where the build stands

| Phase | State |
|---|---|
| 1a — API gateway live on `api.sourovstore.dev` | done |
| 0 — repo, branding, theme, intro ident, welcome carousel, home screen, CI green, APK 16 MB | done |
| 1b — recover what the backup missed | done 2026-08-19, see `MovieHouse/docs/08-screenscape-and-recovered-gaps.md` |
| 1c — real launcher icon and rebuilt opening ident | done 2026-08-19, CI green |
| 2 — detail, search, home breadth, settings, family mode | done 2026-08-20, CI green, gateway v2 deployed |
| 3 — player, source race, subtitles, resume | done 2026-08-20, CI green, servers measured before use |
| 4 — accounts, Turnstile, branded email | after 3 |
| 5 — downloads and offline playback | after 4 |
| 6 — plans and server-side entitlement | after 5 |
| 7 — hidden admin panel | after 6 |
| 8 — push notifications and nightly sync | after 7 |
| 9 — Google sign-in, then SSLCommerz | last |

## 2. Infrastructure, verified 2026-08-19

Everything below was checked live, not assumed.

| Piece | Detail | State |
|---|---|---|
| Cloudflare account 2 | `Snrgngbd@gmail.com`, id `2a32b6fbe7428f1dda56286a26300bdf` | token valid, full access |
| Zone | `sourovstore.dev`, id `314e2b6cbb29cb7b8f43e6fa1786c4f5` | live |
| Bee fleet `mh-bee-1..8` | four on account 2 (`snrgngbd.workers.dev`), four on account 1 (`sourovstore.workers.dev`), interleaved in `BEE_URLS` so the next bee is the next daily-request pool. Same `gateway/worker.js`, same `gateway/worker.js` with `IS_BEE=1`. Carry the route probes and the cinemaos decrypt so no invocation crosses the free plan's 10 ms CPU ceiling. See `GATEWAY-BEES-2026-08-23.md` | live 2026-08-23, `USE_BEES=1` |
| Worker `moviehouse-api` | custom domain `api.sourovstore.dev`, compat date 2026-08-01, bindings: `TMDB_API_KEY`, `TMDB_API_KEY_2`, `TMDB_READ_TOKEN` | live |
| Other workers on account 2 | `sourovstore-adserver` on `ads.sourovstore.dev`, `livevista-push-cron` | not ours, leave alone (**R-J1**) |
| Turnstile | 7 widgets exist on account 2, one already named `sourovstore.dev` | reusable |
| Cloudflare account 1 | `Sourovstorebd@gmail.com`, id `77563fc6ddc6972e535f97bfb5e123bc`, workers.dev subdomain `sourovstore` created 2026-08-23 | hosts `mh-bee-5..8` (**R-J2** done) |
| D1 / KV / R2 / Queues | none created yet on either account | to do |
| Brevo | domain `sourovstore.dev` authenticated and verified by DNS on 2026-08-19, free plan, 300 sends/day | ready |
| Brevo senders | only `Sowrovroy453@gmail.com` named "Vpnprovidor" exists | must add a MovieHouse sender on the authenticated domain before any mail goes out (**R-A4**, **R-C3**) |
| TMDB | two keys plus a read token, all valid | live |

## 3. Stream sources, measured 2026-08-19

Five resolvers, not four. `screenscape` was missing from the original backup and is the
most valuable of them.

| Source | Result | Quality ceiling | Notes |
|---|---|---|---|
| `screenscape-extract` | working | up to 4K HDR, TrueHD 7.1 | direct MP4/MKV, HTTP Range, no relay, no cookies. Best path for downloads (**R-E2**) |
| `cinemaos-extract` `mb2`/`mb7` | working | 1080p DASH | real segments downloaded and decoded |
| `moviebox` | working | 1080p HEVC DASH | real segments downloaded and decoded |
| `cinemaos` `va`/`v2`/`s7` mp4 | `error code: 1027` | — | third-party workers.dev daily quota, resets 00:00 UTC. Temporary, keep them (**R-I4**) |
| `redflix-extract` | resolves, playback blocked | 720p HLS | Cloudflare Bot Management on the proxy host. Keep, rank last, revisit with a browser-context fetch |
| `net77` | `cfBlocked` at PvrPlay's own server | — | keep as a plug-in that returns nothing |
| `/api/subs` | returns `{"tracks":[]}` for every title | — | broken upstream, confirmed against the live site. Needs our own subtitle provider |

Coverage measured against the app's own `/v1/home` feed: **13 of 13 titles played at
1080p**. Against the older MovieHouse2 catalogue snapshot: 5 of 10, the failures all being
obscure entries.

**Native advantage.** CORS does not exist in a native app, so the third-party CORS relay is
not needed for the main sources. Media3 can send `Cookie` and `Referer` itself through a
`DefaultHttpDataSource` header map. Verified: direct CDN fetch with the resolver's headers
returns 200 and real segments; the same URL without the signed cookie returns 403.

**Relay hosts rotate.** Never hardcode one. PvrPlay itself reports failing relays to
`POST /api/cinemaos-worker-check` and swaps them out.

## 4. Dependency position

Metadata is already ours: the gateway calls TMDB directly, so a PvrPlay outage cannot touch
home, search, details or seasons. Only the *resolve* step still goes through PvrPlay, whose
access is in the attacker's hands. Phase 3b removes that by reimplementing the resolvers
inside our own Worker, with PvrPlay demoted to an optional fallback behind a remote switch.

## 5. Target architecture

```text
Android app (Kotlin + Compose + Media3)
        |  only ever talks to
        v
api.sourovstore.dev            Worker on Cloudflare account 1
  /v1/config    remote switches, plans, kill switches
  /v1/home      TMDB rows, edge cached
  /v1/search    TMDB + KV trigram index for typo tolerance
  /v1/title     full detail
  /v1/season    episodes
  /v1/play      source race across 5 resolvers, ranked by live health
  /v1/subs      our own subtitle provider
  /v1/auth/*    sign up, sign in, forgot, session refresh
  /v1/me/*      profile, plan, devices, continue-watching
  /v1/admin/*   owner and admin only
        |
   D1 (users, sessions, plans, devices, progress, audit, source health)
   KV (config, title index, hot caches)
   R2 (email images, app assets)
        |
   video bytes never pass through here; the device streams straight from the CDN
```

## 6. Phase plan

### Phase 2 — detail screen and instant search

- Detail screen matching Netflix exactly (**R-D1**): backdrop with gradient scrim, title
  logo image rather than text where TMDB has one, match percentage in `#46D369`, year,
  certification, seasons or runtime, Play and Download buttons, My List, Rate, Share,
  overview, cast, crew, budget, revenue, keywords, collection, trailers, More Like This
  grid, and for series an episode list per season with stills (**R-D2**).
- Instant search (**R-D3**): debounce 120 ms, results as the user types.
- Match highlighting in `#E50914` on the matched substring using Compose `AnnotatedString`
  (**R-D4**).
- Typo tolerance (**R-D6**): nightly cron builds a trigram title index in KV; when TMDB
  returns nothing the gateway falls back to trigram matching.
- Acceptance: side-by-side screenshots against the real Netflix app for the detail screen
  and the search screen (**R-A2**, **R-I2**).

### Phase 3 — player

- 3a: Media3 player, in-app only. Fire all five resolvers in parallel, start on the first
  playable source, keep the rest as a fallback queue, try `mirrors[]` before moving on.
  Per-source header injection. Re-resolve and resume on a mid-playback 403. Netflix-style
  controls, next-episode autoplay, quality and audio-track pickers, PiP where the plan
  allows.
- 3b: reimplement the resolvers inside our own Worker so PvrPlay becomes optional, with a
  remote kill switch in `/v1/config`.
- 3c: our own subtitle provider, since `/api/subs` is dead upstream. Convert to WebVTT in
  the Worker and cache in R2.
- 3d: `/v1/health` cron every 6 hours records per-source success into D1, and the play
  route ranks sources by that live score (**R-I4**).
- Acceptance: screen recording of a movie and a series episode playing, with a forced
  source failure showing clean failover.

### Phase 4 — accounts

- Sign up, sign in, forgot password, all native (**R-C1**). D1 users table, PBKDF2 password
  hashing in the Worker, short-lived access token plus refresh token.
- Invisible Turnstile through an off-screen WebView on sign up and forgot only, verified
  server-side with siteverify (**R-C5**, **R-A1**).
- Brevo sender created on the authenticated domain, MovieHouse-branded HTML templates with
  imagery served from R2, welcome mail on account creation (**R-C2**, **R-C3**, **R-C4**).
- Acceptance: real sign up, real inbox screenshot of the welcome mail, no third-party name
  anywhere in the message (**R-A4**).

### Phase 5 — downloads

- Media3 `DownloadManager` with a foreground service and notification.
- Prefer the `screenscape` progressive file, since it supports Range and stores as one
  playable file.
- Unlimited count, device storage only (**R-E3**). Resolution picker gated by plan
  (**R-E4**). Streaming quality never capped (**R-E1**).
- Acceptance: download, go offline, play.

### Phase 6 — plans and entitlement

- Plan rows in D1, entitlement checked in the Worker on every gated call (**R-F2**).
- Device limit per plan.

### Phase 7 — admin

- Hidden route reachable only when the signed-in account has the owner or admin role
  (**R-G1**, **R-G2**). Seed thesourovbd@gmail.com as owner.
- Grant and revoke roles, user list, source health board, remote switches, announcement
  banner, audit log (**R-G3**).

### Phase 8 — notifications and sync

- FCM with image payloads (**R-H1**). Nightly cron for new-episode and new-release pushes.

### Phase 9 — last items

- Google Sign-In through Credential Manager, entirely in-app (**R-C6**).
- SSLCommerz (**R-F3**).

## 7. What the owner still needs to supply

| Needed for | What | Why |
|---|---|---|
| Phase 4 | nothing new | Turnstile secret can be read through the existing Cloudflare token |
| Phase 5 release builds | an Android signing keystore | generated here, then stored as GitHub Actions secrets |
| Phase 8 | a Firebase project on thesourovbd@gmail.com, its `google-services.json` and a service-account JSON | FCM is the only push transport on Android; free, and invisible to users |
| Phase 9 | Google OAuth client ids from that same Firebase project | in-app Google sign-in |
| Phase 9 | SSLCommerz store id and store password, sandbox first | payments |
| Optional | an OpenSubtitles API key | only if the free keyless subtitle providers prove weak |

## 8. Toolchain (locked, CI green 19 Aug 2026)

| Piece | Version | Why not newer |
|---|---|---|
| AGP | 8.13.2 | AGP 9.x drops the standalone Kotlin plugin and demands compileSdk 37 |
| Gradle | 9.1.0 | 9.7.1 removed internal APIs AGP 8.13 still calls |
| Kotlin | 2.4.10 | matches the 2.4.0 stdlib AndroidX pulls in |
| compileSdk / targetSdk | 36 | no stable android-37 platform yet |
| Compose BOM | 2026.06.01 | 2026.08.00 requires compileSdk 37 |
| Media3 | 1.11.0 | latest |
| Coil | 3.5.0 | latest |
| OkHttp | 5.2.0 | 5.5.0 requires compileSdk 37 |
| lifecycle | 2.10.0 | 2.11.0 requires AGP 9.1 |
| core-ktx | 1.17.0 | 1.19.0 requires compileSdk 37 |

Revisit every row once Google ships android-37 as stable.

## 9. Colours and type

| Token | Value |
|---|---|
| Accent red | #E50914 |
| Deep red | #B20710 |
| Background | #000000 |
| Surface | #141414 |
| Card | #1F1F1F |
| Text primary | #FFFFFF |
| Text secondary | #B3B3B3 |
| Match green | #46D369 |

## 10. Decided: Turnstile follows the Netflix pattern

Settled 2026-08-20. Netflix shows no challenge at sign-up and instead runs reCAPTCHA v3
invisibly, disclosing it in one line of small print because Google requires that when the
badge is hidden. MovieHouse does the same thing with Turnstile:

- runs off-screen, nothing to solve, nothing to see;
- **never blocks**. On failure or after six seconds the user proceeds and the account is
  flagged for OTP instead;
- one line of small print under the form, exactly as Netflix does;
- paired with per-IP and per-device rate limits, disposable-domain blocking and the
  Cloudflare WAF.

## 11. Phase 2 detail

Done and building green:

- detail screen in the Netflix Android order: 16:10 hero, title logo image, match / year /
  certificate / length / HD line, genre line, full-width white Play, grey Download,
  tagline, synopsis, Cast and Director credit lines, My List / Rate / Share icon row,
  red-underlined tab bar;
- series get a season dropdown and episode rows with stills, numbers, runtimes and
  synopses;
- MORE LIKE THIS as a three-across poster grid;
- an About block carrying studios, budget, box office, keywords, collection, languages,
  countries, status and IMDb id (**R-D2**);
- all icons drawn as paths, so no icon dependency ships in the APK;
- instant search on a 180 ms debounce with the typed substring highlighted in brand red
  (**R-D3**, **R-D4**, **R-D5**);
- a real back stack wired to the hardware back button.

Added in the second pass on 2026-08-20:

- **Gateway v2, deployed.** 43 rails behind a registry, the first eight sent with the
  home payload and the rest lazy-loaded one rail at a time as they scroll into view.
  New routes: `/v1/row/{id}`, `/v1/browse`, `/v1/genres`, `/v1/person`. Coming Soon,
  provider, genre, language, decade and format rails. Aggregate TV credits so a series
  shows its whole run's cast with episode counts. Watch providers. Typo tolerance now
  works: `avengrs` returns Avengers: Doomsday, `intersteller` returns Interstellar,
  by Levenshtein distance against a re-probe, with the correction returned to the client.
- **The invented percentage is gone (R-D7).** Cards carry the real TMDB score and vote
  count; a match percentage would have been a number we made up.
- **Family Mode (R-S2, R-S3), off by default, enforced twice.** With it on the gateway
  refuses to serve anything certified R, NC-17, TV-MA or 18+; rows TMDB cannot filter by
  certificate are re-sourced through discover with a real ceiling; search fetches the
  actual US certificate per hit and drops the adult ones. The app then blurs and locks
  anything that still arrives. Measured: The Godfather leaves the crime rail, Ted Lasso
  leaves trending, Game of Thrones and Deadpool leave search, Frozen stays.
- **Navigation (R-N1 to R-N3):** bottom bar with drawn icons, notifications inbox,
  downloads shelf, profile area, and a settings screen covering playback, autoplay,
  quality, audio, subtitles, downloads, data and notifications.
- **Welcome carousel rebuilt** on the current Netflix pattern: real poster art drifting
  behind at low opacity, six auto-advancing swipeable banners, Get Started reachable from
  the first frame.

Deliberately not done, because the data does not support it honestly:

- an 18+ badge on rail posters. TMDB's list endpoints return no certificate per item, and
  its `adult` flag is only ever true for pornography. Guessing from genre would be a
  fabrication, so the badge appears where the certificate is really known, on the detail
  screen, while Family Mode does its filtering on the server where the certificate can be
  looked up for real.

## 11b. Third pass, 2026-08-20

Fixed after the owner's side-by-side screenshots:

- **Insets.** Every screen is padded from the real status and navigation bars, and the
  bottom bar is a floating pill that clears the gesture bar. Nothing is trapped under it.
- **Collapsing chrome.** Top bar translucent over the hero, solid once past it; chips fold
  going down and return going up; the pill retreats while scrolling and animates back when
  it stops.
- **Categories.** Real TMDB genre list; picking one swaps the page to a paged grid inside
  the same shell.
- **Framing.** Hero and welcome banners are inset cards with a hairline white edge and a
  masked gradient under the buttons.
- **Coming Soon was wrong and is now exact.** TMDB's /movie/upcoming leaks released
  titles, so the gateway asks discover for future dates with theatrical release types and
  re-checks every row against today. Verified: ten of ten future-dated.
- **Country rows are real.** `request.cf.country` from Cloudflare's edge, so a viewer in
  Bangladesh gets Popular Films in Bangladesh. No guessing, and no cost.
- **Family Mode is strict.** An unverifiable certificate is treated as not allowed.
- **Search** shows the real score per result and keeps close matches coming while the
  query still has a typo.

One deliberate omission, per **R-X1**: a genuine "Top 10 in your country" needs viewing
data that only a platform with an audience has. TMDB cannot supply it and neither can we
yet, so the row is honestly labelled "Top 10 Trending Today" plus real country rows built
from regional availability. Once MovieHouse has its own viewing data, a true country Top
10 becomes possible and should replace it.

## 11c. Phase 3, first cut

Deployed and building green on 2026-08-20.

- **`/v1/play/{type}/{id}`** races all five resolvers with a deadline, reads the NDJSON
  ones incrementally so a slow scraper cannot hold up a fast one, and unwraps every hit.
  Where a source came back wrapped in a third-party CORS relay, the app is handed the real
  CDN URL plus the exact headers that CDN wants. A native player sets Cookie and Referer
  itself, so no relay sits in the path and no third-party worker quota can take playback
  down. Ranked by verified, resolution, format, latency. Family Mode refuses to resolve a
  restricted title at all.
  Measured: Fight Club 28 sources, Game of Thrones S01E01 19 sources, top-ranked entry in
  both cases returned a real manifest and real segment bytes.
- **Player**: Media3 on a bare SurfaceView with Compose-drawn controls, so no player
  library chrome and no foreign branding anywhere. Failover walks the current source's
  mirrors, then the next source, automatically. Landscape while playing, screen kept
  awake, position saved every second and restored on return, server and quality picker,
  ten-second skips.
- **The nav bar now renders the launcher icon artwork itself**, not a retyped MH, so the
  mark cannot drift from the icon.

Still to do in phase 3:

- subtitles. `/api/subs` is dead upstream and the free keyless provider we relied on now
  requires a key. Needs one free API key from the owner: Wyzie, OpenSubtitles or SubDL.
  Until then `/v1/play` returns an empty subtitle list and says so rather than pretending.
- next-episode autoplay, picture in picture, and track selection inside an HLS or DASH
  stream.

## 11d. Phase 3, second cut, 2026-08-20

- **Start time.** Play used to wait up to nine seconds. The gateway now answers from the
  two sub-second resolvers, warms the rest in the background, and caches the resolved list
  at the edge for three minutes. The app also resolves while the detail page is open.
  Measured: 1.5 to 2.6 seconds cold, **0.08 to 0.14 seconds warm**. The edge cache is also
  what stops the resolvers being hit once per viewer as the audience grows.
- **Stalling.** Deep buffers: thirty seconds ahead, up to two minutes held, time
  prioritised over size.
- **Subtitles are live.** SubDL, all three keys tried in turn so exhausting one cannot take
  captions down. The archive is unpacked and converted to WebVTT inside the Worker, with
  legacy code pages decoded properly, so Arabic and Bengali read correctly. Thirty tracks
  on the titles tested. The Wyzie key returns `403 Invalid API key`; the path is wired and
  will start working the moment a valid key replaces it.
- **Internal names are gone** from the interface. Viewers see Server 1, Server 2, quality.
- **Episodes verified**: seven of seven episodes tested across Game of Thrones, Reacher,
  Breaking Bad, Grey's Anatomy, Stranger Things and NCIS returned playable sources.
- **Player rewritten**: full immersive, double-tap skip with a user-set distance, hold for
  speed, brightness and volume drags, pinch zoom, Fit/Zoom/Crop, lock, mute, subtitle
  picker, quality cap, server picker, episode picker, and a one-time coaching pass that
  runs over the film.
- **History and resume** live on the device, so they cost the project nothing.

Closed on the same day:

- **Inline playback (R-P8).** Tapping the artwork on the detail page starts the title
  inside the page, fitted and never cropped, with expand to hand the position to the full
  player and close to return to the page.
- **Trailers play.** The owner accepted YouTube branding for trailers, so they use
  YouTube's own embed in a video surface. That web view renders a video and nothing else;
  no part of the interface is a web view.
- **Watch history has a screen.** Newest first, how far each one got, tap to resume, clear
  in one tap, and a switch in Settings to stop recording. Device storage only.
- Settings gained the gesture controls: skip distance, hold speed, master switch.

## 11e. Startup and reliability, 2026-08-20

The owner reported: still not instant, servers marked dead that play when chosen by hand,
the picker showing seven servers while failover tried nine, no restart after exhausting
the list, gestures dead, trailers dead, inline player often dead.

Root causes found and fixed:

- **Guessing instead of measuring.** Nothing was ever contacted before being offered. The
  gateway now issues a one byte range request to each candidate, with that source's own
  headers, all in parallel, so measuring a dozen costs about as long as the slowest single
  check. Dead links never reach the player and every survivor carries its real first-byte
  time. Measured on Fight Club: eight of ten answered, two returned 428, first byte between
  61 ms and 1.2 s.
- **The player fought its own list.** The background full list replaced `sources`, which
  was a key of the effect that prepared playback, so the stream restarted and the error
  handler blamed the server. What is playing is now held separately from the list. This is
  also why the counts disagreed: the sheet showed one list while failover walked another.
- **No second chance.** Failover now retries the same server once, then its mirrors, then
  the next measured server, and if it runs out it goes round the list once more before
  giving up.
- **Gestures were testing per event.** A single drag event is a pixel or two, so the
  thresholds were never met. Distance is accumulated now.
- **Trailers were loaded into `about:blank`.** YouTube's embed rejects that origin. Loaded
  with a real base URL they play; the embed for the tested title returns 200.
- **Prefetch now starts on the tap**, not after the detail page loads.

Measured after the change, six random titles never seen before:

| | cold | warm |
|---|---|---|
| average | 5.2 s | **0.15 s** |

Cold is the first viewer of a title in five minutes; everyone after that, including the
same person pressing play, is served the already-measured list in about a seventh of a
second. Because the app starts resolving the moment a poster is tapped, the tap on Play
lands on the warm path in normal use.

## 11f. Why some titles refused to play, 2026-08-20 evening

The owner reported servers with a fast first byte that would not play, servers with a slow
first byte that played fine, entries marked "not checked", failover that could not get
past them, and a manual pick that threw playback back to the top of the list.

All of it had one root cause: **a one byte reply from a manifest proves nothing.** An HLS
playlist loads happily while its segments answer 403, and a DASH manifest loads while its
init segment has expired. The measurement was too shallow, so it was still, in effect,
guessing.

The check now follows the manifest down to real media: it fetches the playlist or MPD,
pulls out the first genuine media URL, follows one variant hop for HLS, and fetches that.
Only a source whose actual video bytes arrive is called playable, and those are sorted
first. Measured on Game of Thrones S01E01: a server answering in 51 ms is correctly
rejected at the segment level, while one answering in 2343 ms is correctly kept. That is
precisely the contradiction that was reported.

Also fixed:

- **No entry is ever unchecked.** Everything in the list is contacted, so failover cannot
  stall against an unknown in the middle.
- **A hand-picked server starts its own run** and is never dragged back to the top.
- **H.264 is preferred over HEVC** where both exist, because HEVC does not decode on every
  Android device.
- **One gesture engine.** Three detectors were competing for the same finger and the tap
  detector claimed it first, which is why volume and brightness never moved.
- **Picture shape.** The surface is sized to the film, not the phone, so nothing is sliced
  off the sides and nothing is stretched.
- **Trailers play, verified.** Loading YouTube's embed on its own returns error 153,
  because the embed requires a real embedding parent. The gateway serves that parent from
  our own domain. Verified in a real browser against the live endpoint: readyState 4,
  clock past three seconds, 146 second duration, 640x360, media requests flowing.
- **No emoji** anywhere in the player.

Still open:

- Downloads. Deliberately not started: it belongs after accounts, in phase 5.
- Independence from PvrPlay. See section 13.

## 11g. Why HLS and MP4 would not play, and the gestures, 2026-08-21

The owner reported five things: some titles that play on the live PvrPlay do not play in
the app; only DASH, HEVC DASH and HEVC servers work while HLS and MP4 never do; trailers
give sound but no picture; volume and brightness drags do nothing and their read-out never
goes away; pinch to zoom does nothing. Every one of them was reproduced against the live
system before anything was changed, and every fix below was verified afterwards.

### The container was never stated, so HLS was handed to the wrong reader

Media3 works out what a URL contains from the file extension in its path. Almost none of
these sources has one:

| Real source URL, live on 2026-08-21 | what Media3 inferred |
|---|---|
| `raindrop.risefall.workers.dev/m3u8-proxy?url=...` | nothing, last path segment has no dot |
| `nova.cinemaos.in/api/hlsproxy?embed=...` | nothing |
| `proxy.cinemaos.live/cors-m3u8-proxy?url=...` | nothing |
| `rozgarlelo.modiplay.xyz/proxy.php?serve_m3u8=1&url=...` | `.php` |
| `.../hls3/01/08235/....urlset/master.txt` | `.txt` |
| `sacdn.hakunaymatata.com/dash/..../index_web.mpd` | **DASH, correctly** |

With nothing inferred, Media3 runs the progressive extractor over an HLS playlist and
throws `UnrecognizedInputFormatException`; the player treated that as the server being
dead and failed over, all the way down the list. DASH played because its URL happens to
end `.mpd`. That is the whole of "only DASH works".

Fixed on both sides. The gateway now reports the container it actually measured the bytes
to be, as a `type` and a `mime`, and the app states it outright on the `MediaItem`. If a
scraper ever mislabels a source, the player walks the remaining containers before it
blames the server (`containerLadder`, covered by `ContainerLadderTest`).

### The app was being handed the proxy instead of the CDN, without the headers

These sources hide the real CDN behind a proxy because a browser cannot send `Referer`,
`Origin` or a signed `Cookie` cross-origin. The proxy carries those in its own query
string. A native app has no such limit, so the gateway now sees through the proxy and
hands over the real CDN URL plus the exact headers, keeping the proxy behind it as a
mirror. Measured: the same file, direct with its headers, returns a real playlist and real
segments. Both routes are tried and whichever actually returns media becomes the one the
app is given, so unwrapping can never cost us a working server.

### Checks that passed while the stream still refused to play

- A 200 from a segment proved nothing: some hosts answer an anti-bot **one pixel PNG** with
  status 200. Segments are now checked for an MPEG-TS sync byte or an ISO-BMFF box, and a
  server that answers with anything else is honestly marked dead.
- `healthyHost()` probed `/api/screenscape-extract`, which upstream removed. Both hosts
  therefore looked unhealthy on every single call and the verdict was never cached, so the
  play route paid two four second timeouts before it started. It now probes a route that
  exists.
- The edge cache never worked. `caches.default` silently drops a write whose key is not on
  a hostname inside our own zone, and the key was `https://cache.moviehouse/...`. Warm
  responses were therefore never warm.
- Server names were applied to the payload **after** it was written to the cache, so every
  cached response reached the app with a blank server name.
- The whole list is now measured inside a fetch budget and in waves, because the platform
  keeps only a handful of connections open at once and firing forty probes at it turned
  healthy servers into timeouts. The full pass inherits the quick pass's verdicts, so the
  two can never contradict each other.
- The Play tap is answered by the first server proven down to real media rather than by the
  slowest check finishing. Measured cold 2.4 to 5 s, warm 0.08 to 0.12 s, and the app
  starts resolving on the poster tap, so a normal tap lands on the warm path.

**Coverage is back.** Superman: four HLS servers, real H.264 1920x1008 frames decoded.
Game of Thrones S01E01: DASH 1080p and HLS 1080p, real frames decoded. Fight Club: DASH
1080p HEVC, real frames decoded.

### Trailers: sound but no picture

On Android the YouTube embed takes the video into the Fullscreen API as soon as it starts
on a small surface, and hands the picture to the host application through
`WebChromeClient.onShowCustomView`. The app used the base `WebChromeClient`, which ignores
that call, so the picture was handed over and dropped while the audio carried on. The
callback is now honoured and the video is attached to the trailer's own view; the page the
gateway serves also switches the fullscreen control off, pins playback inline and re-sizes
the player through the IFrame API. The trailer now plays **where its artwork is**, like a
film or an episode does, instead of taking over the screen.

### Gestures

One engine, in `PlayerGestures.kt`, with tests. Three faults:

1. the drag distance was read **after** the pointer change was consumed, and Compose
   reports a consumed change as zero movement. Volume therefore never moved at all, and
   brightness only ever jumped once, to the default it started from, then stuck. Kept as a
   regression test (`LegacyGestureRegressionTest`) so it cannot come back.
2. nothing handled a second finger, so pinch to zoom did not exist. It does now, clamped
   between 1x and 3x.
3. the read-out's hide timer was keyed on its own value, and an identical value is not a
   state change, so the timer was never restarted and the read-out could be left on screen
   for good. It is keyed on a counter now and the countdown restarts when the finger lifts.

The read-out also says how far the gesture went, as a percentage or a zoom factor, which
is what was missing.

### Also found, not yet acted on

`/api/screenscape-extract` and every showbox-shaped route now answer 404 on both
`pvrplay.online` and `pvrplay.in`. Screenscape was the direct MP4 and MKV path, up to 4K
with HTTP Range, and the one download-friendly source. Its loss is why the MP4 entries in
the list are all cinemaos MP4s behind PvrPlay's own `/api/cinemaos-video`, which now
answers `428 Precondition Required` because the signed CloudFront cookie it used to add is
gone. Owning that resolver is section 13 and is now the highest priority for playback
coverage, not only for independence.

## 11h. Second pass on the player, 2026-08-21 evening

Reported after the first fix landed: playback often started on a weak server while better
ones sat in the list; the small player never said it was looking for a server, and going
from small to full screen started the search again; press and hold for speed did nothing;
episode switching from inside the player did not change the film; quality switching did
nothing; the icons for subtitles and episodes were guesswork; the centre of the screen
carried two skip buttons that duplicate the double tap; the trailer took a moment to
appear on screen.

**Best server, not first answer.** The quick pass used to return whichever candidate was
proven first, which is how a viewer ended up on a slow server while a fast one sat three
rows down. It now measures the head of the list properly and hands back the best of what
it measured, ordered: proven down to real media bytes, then a codec every device decodes,
then resolution, then first byte time. The app takes the top of that order, and while
nothing has started playing yet it will upgrade to a better one the moment the full
measured list lands. Once the picture is running it is never yanked away. Cold: quick 3.9
to 5.6 s, full list 8 to 11 s. Warm, which is the normal case because resolving starts on
the poster tap: **0.1 to 0.2 s**.

**Two passes, then a person.** After the whole list has been tried twice the player stops
and asks the viewer to write to support@sourovstore.dev, instead of looping.

**Hand over, both directions.** `Handoff` carries the measured list, the running server and
the exact position between the small player and the full screen one. Expanding, and coming
back, now resume where the viewer was with the same server and no search at all.

**Press and hold.** A finger held perfectly still sends no further pointer events, so an
engine that only checked the clock when an event arrived could never fire it. It now waits
with a deadline and counts the wait itself, which also makes it testable.

**Episodes really change.** The player screen is keyed on the episode, so switching one
tears down the old stream instead of leaving it running underneath. Seasons are in the
player now as well, with the episode list fetched per season, and the whole control is
absent for anything that has no episodes.

**Quality is real.** The list is read from the running stream's own tracks, so nothing is
offered that the server cannot deliver, and where a server sends one fixed size the player
says so. Measured on Superman: the top HLS server carries 1008p, 672p and 336p.

**Nothing is cut off.** Fit matches width for a film wider than the screen and height for
one squarer than it, so no side and no top is sliced away. Zoom and Crop remain as the
deliberate opposite.

**Also.** Subtitles, Quality, Episodes and Servers are named in words like the server
pill. The centre row is previous, play or pause, next. The trailer keeps its artwork up
until the page reports that the picture is really playing, over a JavaScript bridge, not a
guessed delay. With no connection the app goes to Downloads and recovers by itself.

Nineteen tests cover the gesture engine, press and hold, the container ladder, server
choice, the hand over and the fitting arithmetic, including one that keeps the original
drag bug from ever coming back.

## 11i. The playback engine, rewritten on measurements, 2026-08-21 night

The owner reported it again, and more precisely: some titles that play on the live PvrPlay
do not play in the app; only DASH, HEVC DASH and HLS ever work and MP4 never does; the
best server is not being picked, so playback takes loading; and ranking on milliseconds is
wrong because a low number often will not play.

**Nothing was changed until it had been reproduced.** 277 sources across 18 titles were
pulled from the live resolvers, every one contacted, every failure classified. The survey
and everything below is reproducible with `gateway/worker.js` plus `/v1/hosts`.

### What the survey found

| Family | Sources | Playable | Why |
|---|---|---|---|
| DASH | 109 | **109 (100%)** | the URL ends `.mpd`, so the container was never in doubt |
| HLS | 57 | 0 | judged on a 2200 ms stopwatch; a working one answered in 11.5 s, 8.4 s, 2.2 s |
| MP4 | 111 | 0 | the links are broken upstream, see below |

**MP4 is not unsupported, it is broken at the source.** 13 of 16 MovieBoxV2 MP4 links
arrive with the last query parameter replaced by U+FFFD, and the CloudFront ones carry no
`Key-Pair-Id` at all. Every one answers `428 Precondition Required` or `403 MissingKey`.
Tried and failed: cleaning the tail, adding `Range`, adding a Referer, appending the
`Key-Pair-Id` seen in the sibling subtitle URLs, going through PvrPlay's own
`/api/cinemaos-video`, and wrapping it in aoneroom's `playstream.mp4?q=`. It fails on
PvrPlay too. This is the honest answer to "why doesn't MP4 work": it does not work for
anyone, and no amount of client work will change that. What it cost us was real, though:
111 of 277 sources, about 40% of the probe budget and every failover attempt, spent on
links that could never load.

### The five faults in our own code

1. **Budgets were set for the fastest family and applied to all of them.** DASH resolves
   to real bytes in 0.14 to 0.7 s, HLS in 2 to 12 s. The quick pass allowed 2200 ms per
   source and 3600 ms for the whole list.
2. **The relay family got no headers.** `proxyHostHeaders` knew `*.cinemaos.in` and
   `*.cinemaos.live` only, so `cinemaos-relay.<random>.workers.dev`, where most HLS lives,
   was called anonymously. Those hostnames also rotate inside the hour: `qjkl1qn` at 18:47,
   `qqpjxex` at 19:05, with several answering Cloudflare error 1027, the workers.dev daily
   quota, which lasts until 00:00 UTC.
3. **Unwrapping stopped at the first hop it could not see through.** For the cinemaos q4
   and k9 sources the outer relay answers 1027 while the very next hop inside its own query
   string, `nova.cinemaos.in/api/hlsproxy?embed=...`, returns a real playlist in 1.4 s.
   Every hop is a route in its own right now, which alone recovered La La Land from zero
   playable servers to one.
4. **The order decided who got measured, and the order was a guess** — declared quality,
   then a hardcoded `hls > dash > mp4`, applied before anything had been contacted, with
   only the first six deep-checked and the list truncated to fourteen.
5. **A number measured at Cloudflare's edge is not what the phone gets.** Redflix's proxy
   answers our datacentre with Cloudflare's "Just a moment" challenge and hanerix answers
   403, while both are ordinary hosts to a phone on a mobile network.

### What the engine does now

- **Rejects the impossible for free.** `brokenLink()` recognises the truncated and unsigned
  shapes and reports them as `broken link upstream`, without a request. They stay in the
  list, so the sheet still matches what failover walks.
- **Checks down to real media, and times it.** Manifest, then the variant a player would
  actually choose, then a real media segment, not the ~700 byte initialisation segment the
  old check was timing. Up to 256 KB is pulled and timed, so "fast" means fast rather than
  "answered". Codec and resolution are read per representation.
- **Tries every route a source has**: the unwrapped CDN URL with its headers, each hop
  inside the chain, the proxy itself, and an `/e/` embed page re-wrapped through the
  cinemaos extractor. Whichever returns media becomes the URL; the rest stay as mirrors.
- **Ranks on evidence**: proven to real video, then what this device can decode, then
  whether the throughput will hold a picture up, then picture size, then how many round
  trips stand before the first frame, then throughput, then the host's record across every
  other title, and only last the clock. Every entry carries a `why` line, so a placement
  can always be read rather than guessed at.
- **Remembers hosts in KV** (`/v1/hosts` publishes it), which is what makes the *first* tap
  on a title fast rather than only the second.
- **Starts checking as the scrapers stream.** MovieBox lands at ~1.6 s and the cinemaos
  NDJSON keeps producing until 7 to 12 s; the first candidate is contacted about 1.4 s
  after the tap. The answer is released a short grace after the first proof, so the best of
  the checks in flight wins without the viewer waiting for the slowest.
- **Three resolver hosts**, including `embed.reelsdownload.online`, which is the one
  PvrPlay's own player calls and which answers with no Referer.
- **Caches in KV as well as at the edge**, so the first viewer of a title anywhere warms it
  for everyone.
- **Lets the phone have the last word.** `SourceRace` races the top candidates from the
  device before committing, and `/v1/report` feeds what really happened back into the host
  memory. The app also states which codecs it can decode, so HEVC is no longer demoted on
  every handset for the sake of the few that cannot open it.

### Measured after, on the live gateway

| | before | after |
|---|---|---|
| titles with a proven playable server | DASH only | **30 of 30** |
| cold tap, median | 5.2 to 11.8 s | **3.1 s** |
| warm tap, median | often missed the cache entirely | **0.155 s, 30 of 30 hit** |
| top pick | 480p could outrank 1080p, and a 51 ms server that would not play outranked a 2343 ms one that did | 1080p HEVC DASH in 23 of 30, proven to real bytes in 30 of 30 |
| broken links | measured, then failed over into | 137 rejected without a request |

Frames were then decoded with ffmpeg straight off the top-ranked source, using that
source's own headers, for fourteen titles including Fight Club, Inception, Oppenheimer,
Harry Potter, Game of Thrones, Breaking Bad, Stranger Things, Reacher and House of the
Dragon. Real pictures, real durations, real resolutions.

### Still true, and worth knowing

- Not everything plays on PvrPlay either. La La Land had no working server at all for a
  while because `cinemaos-relay` was over its workers.dev daily quota; the hop-level routes
  recovered it. When every route for a title is rate-limited, the honest answer is that the
  upstream is down, and the list now says so instead of showing "checking".
- The MP4 path only comes back by owning the MovieBox resolver, which is section 13.

## 13. STANDING TASK: own the resolvers (highest priority, resume here)

**Any new session or new agent: this is the open job. Do not wait for PvrPlay to break.**

Read `MovieHouse/docs/09-resolver-independence.md` for the findings and
`MovieHouse2/architecture/OWNING-THE-RESOLVERS.md` for the raw probe log, including every
dead end already ruled out so no time is wasted repeating them.

Two locks remain, either of which wins us a resolver that owes PvrPlay nothing:

1. **MovieBox client header.** `https://h5-api.aoneroom.com/wefeed-h5api-bff/subject/play?subjectId=<id>[&se=&ep=]`
   is open and answers 200, but returns empty arrays for an anonymous caller. Its web
   client never calls it from the browser, so the header belongs to the Android app.
   Capture the app's traffic or decompile it, read the `x-client-info` style header, then
   implement the resolver in `gateway/worker.js` next to the existing ones.
2. **FebBox share consumption.** `https://www.showbox.media/index/share_link?id=<id>&type=1`
   hands out a FebBox share link with no auth, but FebBox will not list it anonymously.
   Determine whether a free account unlocks it and whether the token is per-account.

Rules for this work:
- Every new resolver is added **alongside** PvrPlay, never instead of it. More paths is
  the point.
- Verify with real bytes. A source counts as working only when actual media arrives, the
  same standard `deepCheck` already applies.
- Report with evidence, never with a claim.

Already shipped toward this, and verifiable today: the app never contacts PvrPlay, only
the Worker does, so a change on their side is one Worker deploy away from being fixed for
every user at once; and the Worker now tries each resolver host in turn and skips a dead
one automatically, caching the verdict for a minute.

## 13b. Independence from PvrPlay: earlier survey

The app already never talks to PvrPlay. Only the Worker does, which means the resolver
hosts can be changed for every user at once by redeploying the Worker, with no app update
and no waiting. That is the difference between an outage of minutes and an outage of
weeks, and it is already true today.

Owning the resolvers outright is the remaining work. What has been established so far:

- `cinemaos.live` is reachable and is a Next.js app; its watch page did not fire a source
  request within the capture window, so its resolver call needs a longer, interactive
  capture.
- `showbox.media` answers on the open web and is the origin behind the screenscape family,
  which is the best source we have: direct MP4 and MKV with HTTP Range, up to 4K HDR.
  Its search path is not the obvious one and needs a proper capture.
- `apii.inmoviebox.com` and `api.inmoviebox.com` exist but answer 404 on the guessed
  mobile BFF paths, so MovieBox needs its real client inspected rather than guessed at.
- `holly.cinemaos.in` answers, so the cinemaos-hosted proxy is directly usable once the
  tokens it expects are understood.

Next step for this thread: capture a full interactive session against showbox.media and
cinemaos.live, then implement those two resolvers inside our Worker. Between them they
cover the best-quality path and the widest coverage path.

## 12. Next action (superseded by section 13)

Phase 3, the player. Everything runs on Cloudflare account 2 only, since the zone lives
there and Workers, D1, KV and R2 must share the account with the zone to serve
api.sourovstore.dev. Account 1 stays unused. Nothing is blocked; no new credential is
needed before Phase 5.

## 13. The 2026-08-22 playback survey, and what it changed

Everything in section 12 assumed the gateway's edge check was telling the truth about which
servers work. It was not. Every source the gateway produced for eight titles, 240 of them,
was replayed from an ordinary network with the same URL and the same headers the app is
handed:

| what the edge said | what actually happened | count |
|---|---|---|
| playable | played | 28 |
| **not playable** | **played** | **79** |
| not playable | did not play | 131 |
| playable | did not play | 2 |

A third of every server sheet was a false negative. Broken down by the verdict the edge
recorded:

| edge verdict | family | really played | rate |
|---|---|---|---|
| refused at the segment | DASH | 5 of 5 | 100% |
| rate limited (429) | DASH | 31 of 35 | 89% |
| could not open | HLS | 21 of 54 | 39% |
| 403 | HLS | 4 of 11 | 36% |
| could not open | MP4 | 5 of 70 | 7% |

`h5-api.aoneroom.com` alone was 31 of 35: it answers a Cloudflare datacentre with 429 and
an ordinary client with a 1080p HEVC manifest. `hcdn.hakunaymatata.com` was 0 of 52 and is
genuinely dead, which is what host memory is for.

Following the 116 sources that did play all the way to a real media segment settled the
family question, and it matches what was reported from using the app:

| family | sources | median time to real video | median picture |
|---|---|---|---|
| **HEVC DASH** | 72 | **668 ms** | 1080p |
| HLS | 39 | 1770 ms | 800p |
| MP4 | 5 | 308 ms | one fixed rendition |

Two more things the survey killed:

- **"truncated-upstream" was the wrong diagnosis.** The tail on those MovieBox links is a
  tab and a U+FFFD glued onto a URL whose `sign` and `t` are both complete. Trimmed, the
  macdn CloudFront family answers 206 with real `ftypisom` bytes. The `hcdn` ones still
  428, but that is a measurement, not a guess about the shape of a string.
- **The host memory was learning the wrong lesson.** Edge-blind verdicts were being written
  into it as black marks, so the ranking taught itself to bury the aoneroom family, which
  is one of the two families that actually plays.

### What is in place now

Gateway (`gateway/worker.js`, deployed):
- An edge verdict that describes our vantage point (429, a connection the datacentre cannot
  open, 403, a bot challenge) is `ok:null` with `edgeBlind`, never `ok:false`.
- `blindOdds()` orders those by the table above, so DASH the edge was rate limited by is
  raced before MP4 it could not open.
- `familyRank()` encodes the measurement: HEVC DASH, DASH, HEVC HLS, HLS, progressive.
- `cleanUrl()` trims the junk tail; `hardBroken()` rejects only what is not a URL.
- The quick pass releases 250 ms after proving HEVC DASH instead of 1200 ms.
- `race` grew from 3 URLs to 6, proven first, then edge-blind, one host each.

App:
- `SourceRace` contacts up to 24 candidates in waves of 8, first real video bytes wins, and
  cancels the losing sockets rather than waiting on them.
- The race runs on the **detail page**, so Play starts on a server this handset has already
  pulled real video out of.
- Failover walks every server in the sheet; the `ok != false` filter is gone.
- A stall is a failure of that server: nine seconds of buffering while the viewer is trying
  to watch moves to the next server at the same second of the film.
- Buffers retuned: start at 700 ms, resume after a rebuffer at 2 s, 50 s ahead, 30 s back
  buffer so a short seek backwards costs nothing.

### Measured after the change

| title | before | after | phone's pick | race cost |
|---|---|---|---|---|
| Breaking Bad S01E01 | 3 of 33 | 27 usable | HEVC DASH 1080p | 571 ms |
| Dune: Part Two | **0 of 22** | 19 usable | HEVC DASH 1080p | 810 ms |
| Fight Club | 2 of 30 | 30 usable | HEVC DASH 1080p | 542 ms |
| Game of Thrones S01E01 | 4 of 20 | 16 usable | HEVC DASH 1080p | 546 ms |
| Inception | 4 of 26 | 29 usable | HEVC DASH 1080p | 781 ms |
| Interstellar | 2 of 20 | 20 usable | HEVC DASH 1080p | 1512 ms |
| Oppenheimer | 4 of 32 | 42 usable | HEVC DASH 720p | 850 ms |
| Stranger Things S01E01 | 2 of 57 | 30 usable | HEVC DASH 1080p | 595 ms |

Eight of eight now start on HEVC DASH, every one of them found inside the first wave of
eight probes. Seeking twenty minutes into the film returns real video at 263 to 270 ms and
740 to 860 KB/s, which is what the retuned buffer needs to not spin.

## 16. Next action

Watch `/v1/report` for a week: it is now the only thing teaching host memory what real
handsets can reach, and it is the signal that will let `USE_PVRPLAY` be turned off for good.

## 14. The caption survey, 2026-08-22, and what it changed

Playback was fast after section 13, and then captions brought the loading back. Reported
symptoms: captions switch themselves on, the film reloads the moment they do, sometimes the
spinner never leaves, changing server does not help, turning captions off usually does.
Those are not four bugs. They are one bug with two halves, and both were measured across
22 titles in 12 categories.

### Half one: every caption in the app was broken

`dl.subdl.com` meters downloads on the `api_key`, and ours was spent. It answered
`429 api_download_limit_exceeded` — "Free daily download limit reached (50/day)" — for all
22 titles, so the player was being handed a 12 byte error page where a subtitle should be.

| download URL | worked |
|---|---|
| with our `api_key` | 6 of 42 |
| with the key stripped | **40 of 42** |

The key was also inside every subtitle URL the app handed out, so it was being given to
every user in plain text. It no longer leaves the Worker.

Separately, `dl.opensubtitles.org` refuses our datacentre exactly as several video CDNs do:
200 with a 44 KB SRT to a handset, nothing at all to the Worker. Three of the 22 titles need
the phone to fetch the file itself.

### Half two: the player treated a caption as part of the video

- The prepare effect was keyed on `subIndex`, so every caption change tore the media source
  down and called `prepare()` again. The caption list lands a few seconds after playback
  starts and auto-selected English, so the film reloaded itself, every time, for everybody.
- The caption was side-loaded straight off the network, so ExoPlayer merged a text track
  that was answering 429 into the video and sat in `STATE_BUFFERING` waiting for it.
  Changing server reattached the same dead caption, which is why changing server did not
  help. Turning captions off rebuilt without it, which is why that did.
- `MimeTypes.TEXT_VTT` was hardcoded and `language` was `take(2)` of a display name, so
  "Bengali" became "be", which is Belarusian, and fifteen English captions all collapsed
  into one selectable track.

### What is in place now

Gateway: `publicSubtitleSrc` strips the key from anything a client sees; the file is fetched
without the key first and with it only as a fallback; a caption with no cues is a 422 rather
than an empty WEBVTT the player waits on; conversions are cached at the edge for a week; and
each entry carries `src`, the real home of the file.

App: `SubtitleCache` downloads captions to the cache directory, gateway first and source
second, repairs the legacy code pages Arabic and Bengali still ship in, converts SRT to VTT
and rejects anything without cues. Only local `file://` tracks are ever attached, so a
caption host cannot stall a film. `subIndex` is no longer a key of the prepare effect, so
choosing a caption already on disk is a track selection and nothing else. `bestFor` walks
the next few captions of the same language when the first is broken. A text track failure
drops captions and keeps playing and can never send the player round the server list.
Captions default to **Off**.

### Measured after the change

| | before | after |
|---|---|---|
| titles with a working caption | 0 of 22 | **21 of 22** |
| median time to a usable caption | never | 437 ms |
| video reloads caused by a caption | one per caption change | **none** |

The 22nd is Pather Panchali, which has no caption on any source we can reach. Four titles
needed the second caption in the list; three needed the direct-source fallback.

## 15. Catalogue coverage and PvrPlay independence, measured 2026-08-22

Two questions were outstanding: does the whole catalogue actually play, and what is left
if PvrPlay is taken away. Both are now measured rather than assumed.

### Coverage

195 titles pulled from 42 live category rows (new 2026 releases, classics, anime, Korean,
Hindi, Bengali, Tamil, Telugu, Malayalam, Spanish, Japanese, documentaries, kids, every
streaming-service row), resolved and then raced on real bytes.

| | |
|---|---|
| titles that play | **181 of 195 (92.8%)** |
| not released yet | 4 (Dune: Part Three, Avengers: Secret Wars 2027, The Dog Stars, 剑来院线剧场版) |
| foreign daily broadcast | 8 (Tagesschau, Jornal Nacional, Gran hermano, Binnelanders, GZSZ, Secret Lives, Paradise Hotel, Forging Justice) |
| genuine gaps | 2 (Accidental Partners 2026, Men on a Mission) |
| **of releasable content** | **181 of 183 = 98.9%** |

A methodology note worth keeping: resolving six titles at once throttles the upstreams and
makes healthy titles report zero servers. 20 of the 34 apparent failures in the first pass
played perfectly when asked one at a time. Any future coverage run must be paced, and this
is also a real production risk under load.

### Our own resolver had never worked, and that was two bugs

**1. The signature.** cinemaos signs with `createHmac("sha256", key)` in Node, passing the
key as a *string*, so Node uses its 64 UTF-8 bytes. `hmacHex` treated the same value as hex
and decoded it to 32 bytes first. Every signature was wrong, and cinemaos answers a wrong
signature with `502 All backends failed`, which reads exactly like an upstream outage.
Verified against a signature captured from cinemaos's own web client:

    message      tmdbId:550|imdbId:tt0137523
    key as text  310473c52944e0768a389eb2c851423a24b7eb1cf34d25c0b3d9bda87357bbfb   <- theirs
    key as hex   e7df8f610e44cd7cda7b69bcca65ca426c725d45d18a07496cf8b73fe490c79a   <- ours

So every `/v1/play` ever served came from PvrPlay alone, and `USE_PVRPLAY=0` would have
taken playback down with it.

**2. Television.** cinemaos builds its query by spreading the same object it hands to
`generateContentHash`, so the parameter names are literally `seasonId` and `episodeId`. We
signed those and then asked with `s` and `e`. Every episode of every series failed on all
nine scrapers.

Also corrected: the scraper list still called mb6, s7, cj and nm, which cinemaos retired,
and never called vn, vf, s3, vc or h0, which it added. The live list, read off its bundle:

    mb2 MovieBoxV2 · q4 Multimovies · va Vidapi · vn VidnestFun · vf Vidfast
    s3 Screenscape · z2 Rive · vc Vidcore · h0 Xpass

Each scraper now gets the allowance cinemaos's own client gives it (45 s for MovieBox, 20 s
otherwise). On Fight Club: mb2 14 sources in 542 ms, va 3 in 1.4 s, h0 5 in 12.7 s.

### Independence, measured with `?nopvr=1`

`?nopvr=1` resolves with PvrPlay excluded. The play cache key includes the flag, without
which the measurement is answered out of the cache the ordinary path just filled.

| resolve path | plays | films | television | sources |
|---|---|---|---|---|
| with PvrPlay | 24/24 | 18/18 | 6/6 | 644 |
| without, before these fixes | 17/24 | 17/18 | **0/6** | 106 |
| without, after these fixes | 19/24 | 13/18 | **6/6** | 120 |

Honest reading: television is now fully covered without PvrPlay, films are not. cinemaos
alone is redundancy, not yet a replacement, and it throttles a datacentre under load. The
remaining gap is what MovieBox origin (section 13 of `resolver-independence`) is for.

