# MovieHouse - Project State

Last updated: 2026-08-19

Read this first. It is the single source of truth for where the project stands,
so any new session can continue without re-explaining anything.

## Product rules (non negotiable)

1. Fully native Android. No Capacitor, no WebView shell, no hybrid framework.
2. UI copies Netflix in look, motion, colour and rhythm. Never guess, always check the real thing.
3. App language is English only. No Bengali anywhere in the product.
4. No third party branding visible anywhere: no vendor URLs, logos or footers.
   Everything runs on sourovstore.dev. The app carries "POWERED BY SOUROVSTORE".
5. Everything happens inside the app. No browser redirects, no web admin panel.
6. Opening intro has no sound, ever.
7. Owner account is thesourovbd@gmail.com. Owner can grant admin to others.
8. Zero running cost.

## Colours and type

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

## Infrastructure

| Piece | Where | Status |
|---|---|---|
| Domain sourovstore.dev | Cloudflare account 2 (Snrgngbd@gmail.com), zone 314e2b6cbb29cb7b8f43e6fa1786c4f5 | live |
| API gateway | Cloudflare Worker `moviehouse-api`, custom domain api.sourovstore.dev | live |
| Metadata | TMDB, two API keys with rotation, no daily quota | live |
| Email | Brevo transactional, domain authenticated, sends from noreply@sourovstore.dev, 300/day, no branding | live |
| Stream resolvers | pvrplay.online and pvrplay.in (same origin), no auth needed | live, monitored twice daily |
| Cloudflare account 1 (Sourovstorebd@gmail.com) | no zones, used for cron, backups, staging only | reserved |

## Gateway endpoints (live)

```
GET /v1/config             app config, plans, resolver hosts, kill switch
GET /v1/home               hero + rows (Top 10, Trending, New, Netflix, Prime, Disney+, Series)
GET /v1/search?q=          multi search
GET /v1/title/{type}/{id}  full details: cast, crew, budget, keywords, logo, trailer, seasons
GET /v1/season/{id}/{n}    episode list with stills
GET /v1/health             resolver host health
GET /v1/play/...           NOT IMPLEMENTED yet (phase 3)
```

## Phases

- [x] Phase 1a: API gateway live on api.sourovstore.dev
- [x] Phase 0: repo, branding, theme, intro animation, welcome carousel, home screen, CI
- [ ] Phase 2: detail screen, instant search with highlight and typo tolerance, KV title index
- [ ] Phase 3: Media3 player, source race, subtitles, resume, host failover
- [ ] Phase 4: auth (sign up, sign in, OTP reset), invisible Turnstile, branded emails
- [ ] Phase 5: downloads and offline playback, plan based download resolution
- [ ] Phase 6: plans and server side entitlement enforcement
- [ ] Phase 7: hidden in-app admin panel, roles, audit log
- [ ] Phase 8: push notifications with images, nightly content availability sync
- [ ] Phase 9: in-app Google sign in, then SSLCommerz payments

## Known gaps

- Search has no typo tolerance yet. Plan: nightly cron builds a title index in Workers KV,
  gateway does trigram matching when TMDB returns nothing.
- Downloads run device side from the CDN, so they cost us nothing and stay unlimited.
  Only download resolution is plan gated. Streaming quality is never capped.
- redflix source returns a Cloudflare challenge outside a browser, so it is the last
  fallback for the native player. moviebox and cinemaos work directly with headers.
