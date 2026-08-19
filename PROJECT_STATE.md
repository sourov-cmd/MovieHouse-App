# MovieHouse — Project State and Plan

Last updated: 2026-08-19

Read this first, then `REQUIREMENTS.md`. Between them, a new session can continue without
anything being re-explained. Requirement ids like **R-D4** point into `REQUIREMENTS.md`.

## 1. Where the build stands

| Phase | State |
|---|---|
| 1a — API gateway live on `api.sourovstore.dev` | done |
| 0 — repo, branding, theme, intro ident, welcome carousel, home screen, CI green, APK 16 MB | done |
| 1b — recover what the backup missed | done 2026-08-19, see `MovieHouse/docs/08-screenscape-and-recovered-gaps.md` |
| 1c — real launcher icon and rebuilt opening ident | done 2026-08-19, CI green |
| 2 — detail screen and instant search | next |
| 3 — player, source race, subtitles, resume, downloads groundwork | after 2 |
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
| Worker `moviehouse-api` | custom domain `api.sourovstore.dev`, compat date 2026-08-01, bindings: `TMDB_API_KEY`, `TMDB_API_KEY_2`, `TMDB_READ_TOKEN` | live |
| Other workers on account 2 | `sourovstore-adserver` on `ads.sourovstore.dev`, `livevista-push-cron` | not ours, leave alone (**R-J1**) |
| Turnstile | 7 widgets exist on account 2, one already named `sourovstore.dev` | reusable |
| Cloudflare account 1 | `Sourovstorebd@gmail.com`, id `77563fc6ddc6972e535f97bfb5e123bc` | token valid, completely empty, ours to fill (**R-J2**) |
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

## 10. Open decision: Turnstile

The owner asked for Turnstile to be visible, so a user who fails it understands why rather
than blaming the app. Two facts collide here:

- A visible Turnstile widget always renders Cloudflare's name and its Privacy/Terms links.
  That is third-party branding inside our sign-up form, which **R-A4** forbids.
- Cloudflare ships no native Android SDK at all (their own docs, 5 May 2026), so any
  Turnstile is a WebView.

Three ways out, owner to pick:

1. **Drop Turnstile.** Protect sign-up with email OTP, which the flow needs anyway, plus
   per-IP and per-device rate limits in the Worker, disposable-domain blocking, and the
   Cloudflare WAF at the edge. All invisible, no foreign branding, nobody ever stuck.
2. **Our own native challenge.** A small Compose slide-to-verify built by us. Visible,
   fully native, MovieHouse branding only. Weaker on its own, strong combined with 1.
3. **Invisible Turnstile that can never block.** Runs off-screen; if it fails or takes
   longer than six seconds the user proceeds anyway and the account is simply marked for
   OTP. Keeps Cloudflare's signal without the branding or the dead end.

Recommendation: 1, with 2 added if a visible step is wanted.

## 11. Next action

Phase 2, starting with the detail screen, worked against the real Netflix Android app
rather than the website, because the two differ (**R-A2**). Nothing is blocked; no new
credential is needed before Phase 5.
