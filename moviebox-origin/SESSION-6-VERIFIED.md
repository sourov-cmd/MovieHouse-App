# Session 6 — what is now PROVEN, and what is still open

Written 2026-09-03. Every claim below was produced by a run in this session.
Anything not verified is marked as such, because the earlier handoff documents
contained confident statements that turned out to be wrong.

## 1. Proven on the user's own handset (Rangpur, BD, AS23688 Link3)

A test APK (`MovieBoxTestActivity`, separate launcher icon) ran the full chain
on the phone and PLAYED VIDEO — 44:57 of Lucifer S6E1, screenshotted:

    X-Client-Token   keyless, md5(reverse(unix_seconds))
    Guest JWT        HTTP 200, length 199, exp-iat = 90.0 days, atp=3
    search           HTTP 200, 14 results
    play             HTTP 200, hasResource=true
    streams          MP4 360/480 free, 720/1080 VIP-locked (no url)
                     DASH 1080,720,480 hevc, 619 MB, signCookie present

This is the proof that was missing: MovieBox serves a Bangladeshi residential
IP directly, with no VPS and no proxy.

## 2. Cloudflare Workers CANNOT reach MovieBox

Tested from a deployed Worker, all four known hosts, same minute:

    movie-box.co          429
    h5-api.aoneroom.com   429
    moviebox.ng           530
    moviebox.ph           403

The analysis sandbox got 200 from the same host at the same time, so this is
the Cloudflare IP range being blocked, not rate limiting.

**Consequence: the session-5 plan to wire resolveMovieBox() into worker.js as
PRIMARY would have failed in production.** Do not do it. Either the phone calls
MovieBox itself, or a non-Cloudflare relay does.

## 3. Corrections to earlier handoff documents

| Earlier claim | Reality, verified |
|---|---|
| `Referer: https://movie-box.co/` is enough | NO. Must be the full detail-page URL. Without it: hasResource:false, 0 streams |
| `se=0&ep=0` works | Only for movies. A series needs se>=1 & ep>=1 |
| Free MP4 is a working path | Now answers HTTP 426. DASH is the primary path |
| X-Client-Token needed for play | Not once the JWT is present |
| CF edge should be fine | Wrong — see section 2 |

## 4. The season is a FIELD, not something to parse

The first version of the probe read the season out of the title ("Squid Game
S3" -> se=3). That was unnecessary: `/subject/search` returns a `season`
integer per row. It also returns `subtitles`, `dubs`, `hasResource`,
`countryName`, `duration`, `genre`, `imdbRatingValue`.

One `subjectId` == one language edition, and its seasons arrive as separate
search rows sharing that subjectId:

    Squid Game  sid=3089349649006742360  [Original] seasons 1,2,3  18 subtitle langs
    Squid Game  sid=765625015365780944   [English]  seasons 1,2,3   1 subtitle lang

Episode limits are real and match reality: Squid Game S1 resolves ep 1..9 and
returns hasResource:false from ep 12, which is the true episode count.

## 5. resolver-reference.py

Verified live, 5/5 on a mixed movie/series run, plus Squid Game (2 languages),
Money Heist (2 languages), Lucifer S3E2, RRR (7 sources).

Two bugs found and fixed by testing, both of which would have shipped broken:

  1. Year gating threw away EVERY series. TMDB reports a show's first air year
     (Squid Game 2021); MovieBox reports the newest season's year (2025). Year
     is now only applied to movies.
  2. `countryName` was being shown as the language, so the viewer saw
     "United States". A country is not a language; only the edition tag is used.

Nothing about language, season count, episode count or quality is hardcoded —
all of it comes from what MovieBox returns for that title, so new languages or
resolutions appear on their own.

The Nigerian-"LUCIFER" trap (8 unrelated films sharing the name) is rejected by
matching title exactly, plus type, plus year for movies.

## 6. Naming: the viewer never sees a provider name

The live gateway already answers with `provider: "Server 1..11"` and puts the
human-readable text in `label`. MovieBox follows that convention and continues
the numbering. Verified against api.sourovstore.dev/v1/play/movie/550.

## 7. Still open

- Whether the mobile BFF (`api.inmoviebox.com/wefeed-mobile-bff/`) really holds
  more content than the web BFF. Asserted in earlier docs, never measured.
- `x-tr-signature` / ByteDance Argus (`lib/arm64-v8a/libnms.so`, present in the
  62 MB APK the user supplied). Recovering it needs a rooted emulator with KVM,
  which this sandbox does not have.
- Production route: phone-direct (free, breaks the single-host principle) vs a
  non-Cloudflare relay (~$5/mo, keeps it). User is obtaining a trial VPS.
