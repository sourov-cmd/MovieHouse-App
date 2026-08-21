# MovieHouse — Requirements

Every rule the owner has stated, kept verbatim in meaning and never summarised away.
Each has an id so plans, commits and reviews can point at it. Nothing in this file may be
dropped without the owner saying so explicitly.

Owner: thesourovbd@gmail.com. This is the only owner account, regardless of which email
was used to sign in to any tool.

## A. Product identity

- **R-A1** Fully native Android. Kotlin, Jetpack Compose, Media3. No Capacitor, no WebView
  UI shell, no hybrid framework. The one permitted exception is an invisible off-screen
  WebView used solely to obtain a Cloudflare Turnstile token, because Cloudflare ships no
  native SDK. It renders nothing the user can see.
- **R-A2** The UI copies Netflix in look, motion, colour, typography and rhythm. Never
  approximate from memory. Before building any screen, look up how Netflix actually does
  it and match it. This rule has been repeated by the owner more than once.
- **R-A3** App language is English only. No Bengali anywhere in the product.
- **R-A4** No third-party branding anywhere, ever. No vendor URLs, logos, footers or
  service subdomains such as `xxxxx.supabase.co`. Everything is served under
  `sourovstore.dev`. The app carries "POWERED BY SOUROVSTORE".
- **R-A5** Everything happens inside the app. No browser redirect at any point, including
  Google sign-in. No web admin panel.
- **R-A6** The opening intro is a Netflix-style animated ident and has no sound, ever.
- **R-A7** Zero running cost. Free tiers only.
- **R-A8** Use the newest and best available tooling that still builds green.
- **R-A9** The Android application id is `dev.sourovstore.moviehouse`. An application id is
  only a unique identifier, never shown to users and never a domain that must be bought.
  `com.moviehouse.app` is not used and no such domain is needed.

## B. Launch experience

- **R-B1** App open plays the live intro ident first.
- **R-B2** After the intro, do **not** jump to sign in. Show a Netflix-style welcome
  carousel: 5 to 7 tall banners, each a trending or new title, with a collage of real
  poster thumbnails.
- **R-B3** The carousel auto-advances on a timer and can also be swiped by hand.
- **R-B4** A "Get Started" button is visible and functional from the very first banner,
  without scrolling, and stays visible on every banner.
- **R-B5** Where the design calls for it, real movie and series thumbnails appear in the
  background at low opacity.

## C. Accounts

- **R-C1** Sign Up, Sign In and Forgot Password, all in-app.
- **R-C2** Email delivery through Brevo on the free tier, from the authenticated domain
  `sourovstore.dev`. A Brevo mail setup already exists on that domain for another site and
  must not be disturbed.
- **R-C3** Email templates are professionally designed, carry only MovieHouse branding,
  and include real imagery appropriate to the app.
- **R-C4** A welcome email is sent after an account is created.
- **R-C5** Cloudflare Turnstile appears on Sign Up and Forgot Password only, nowhere else.
  If it proves impossible in a native app it may be dropped, but keeping it is preferred.
- **R-C6** Google Sign-In comes last, after everything else, and must complete inside the
  app with no redirect out and no third-party branding.

## D. Content and browsing

- **R-D1** Full Netflix-grade detail pages for every movie and series: design, font,
  colour and layout matching Netflix.
- **R-D2** Detail depth beyond what the large platforms show. If TMDB exposes it, show it.
- **R-D3** Search suggests titles as the user types, instantly.
- **R-D4** The part of each suggestion that matches what has been typed is colour
  highlighted so the user can see what to type next.
- **R-D5** Tapping a suggestion opens that title.
- **R-D6** Typo tolerance: suggest the correct title even when the query is misspelled,
  if it can be done.
- **R-D7** No invented numbers. A "% Match" figure would be fabricated, because MovieHouse
  has no personalisation signal to base one on. Show the real TMDB score out of ten with
  the real vote count instead, and show it in the rails, on the hero, in search results
  and beside Play and Download on the detail page.
- **R-D8** Show everyone genuinely involved: full cast with faces, characters and episode
  counts, and crew grouped by real job, including creators, writers, producers,
  composers, cinematographers, editors, production and costume designers and casting.
  Only what the data actually contains. Nothing estimated, nothing filled in.
- **R-D9** The home screen carries the full breadth of the catalogue, Netflix-deep:
  many rails across genres, providers, languages, decades and formats, plus Coming Soon,
  and it keeps scrolling rather than running out after a handful.
- **R-D10** Browsable categories: films, series and genre listings.

## D2. Safety and control

- **R-S1** Adult titles must be identifiable in the interface.
- **R-S2** A Family Mode switch in Settings. It is **off by default**; the user turns it
  on. With it on, no 18+ content plays and such artwork is blurred.
- **R-S3** Family Mode must work completely, not cosmetically. Enforced on the server so
  restricted titles are never sent, and again in the app so anything reached another way
  stays blurred, locked and unplayable.
- **R-S4** A full Settings area covering what any comparable app offers: playback,
  autoplay, quality, audio, subtitles, downloads, data use, notifications and account,
  including the controls a paid plan unlocks.

## D2b. Accuracy, restated

- **R-X1** Nothing invented, nothing estimated, nothing approximated. If a fact cannot be
  served correctly, it is left out rather than guessed at. Where a correct free source
  exists it must be used; where it does not, say so and drop the feature.
- **R-X2** Coming Soon means not yet released. A title already in cinemas must never
  appear there.
- **R-X3** Adult classification comes from a real certificate, never from genre, title or
  any other inference. Family Mode treats an unverifiable certificate as not allowed.

## D3. Navigation

- **R-N1** No bare text labels for navigation. Icons, as Netflix does.
- **R-N2** A place to find downloaded titles.
- **R-N3** A notifications inbox.
- **R-N4** Nothing may be crushed under the system bars. Every screen respects the real
  status and navigation insets on every device.
- **R-N5** The top bar is translucent over the hero and turns solid once scrolled past it.
  The Series, Films and Categories chips fold away when scrolling down and return when
  scrolling up. The bottom bar retreats while the list is moving and animates back when
  scrolling stops.
- **R-N6** Tapping Categories opens a category list; choosing one changes what the main
  page lists, in place, keeping the same shell and design.
- **R-N7** Hero and welcome banners are framed as inset cards with a hairline light edge
  and a masked gradient beneath, the way Netflix frames its own.
- **R-N8** Country-specific rows, driven by the viewer's real country.
- **R-N9** Every logo slot uses the real launcher icon artwork. Never redraw or retype
  the mark.

## E0. Player experience

- **R-P1** Playback must start almost immediately, closer to Netflix than to the old site,
  and must not stall mid-film.
- **R-P2** Whatever plays on the web must play natively, and the reverse. Every container
  and delivery format the sources hand back is expected to work.
- **R-P3** Never show the viewer an internal provider name. Servers are numbered.
- **R-P4** The phone's own status and navigation bars must not sit on top of the film.
- **R-P5b** The centre of the player carries previous, play or pause, and next. Skipping
  by ten seconds lives on the double tap, so it is not repeated as a button. Next means the
  next episode where there is one, and the next thing worth watching where there is not.
  Where a title has no episodes at all, neither control appears.
- **R-P16** Playback always starts on the best measured server, not on the first one that
  answered. The list the viewer can open is in that same order, best at the top.
- **R-P17** After the whole list has been tried twice, stop and tell the viewer to write to
  support@sourovstore.dev rather than looping.
- **R-P18** Moving between the small player on the detail page and the full screen player,
  in either direction, keeps the same server and the same position and starts playing
  again by itself, with no fresh search and no loading.
- **R-P19** Quality is read from the running stream. Only sizes the server really carries
  are offered, choosing one really changes the picture, and where a server sends a single
  fixed size the player says so instead of offering a choice that does nothing.
- **R-P20** With no connection the app goes to Downloads, where whatever the viewer already
  has still plays, and picks up by itself when the connection returns.
- **R-P5** YouTube-style controls: double tap either side to skip by an amount the user
  can change in Settings; press and hold to run at speed and return to normal on release;
  pinch to zoom; drag for brightness on one half and volume on the other; Zoom, Crop and
  Screen Fit; screen lock; mute; subtitle switching; quality switching; season and episode
  navigation from inside the player; previous and next episode.
- **R-P6** Controls must not clutter the picture. Tap-revealed controls fade on their own
  and hide again on another tap. Gesture read-outs appear only while that gesture is
  happening and disappear as soon as it stops.
- **R-P7** On a first install, the first time playback starts, walk the viewer through the
  gestures one at a time, over the running film, advancing on any tap, and never show it
  again.
- **R-P8** Pressing Play must not always take over the whole screen. From the detail page,
  tapping the artwork starts playback in place, without cropping the picture.
- **R-P9** Resume exactly where the viewer left off, and keep a watch history the way
  YouTube does, without putting load on our own infrastructure.
- **R-P10** Every server is to be checked, not guessed at, and the check for all of them
  must complete in about a second so the best one is already known when Play is pressed.
- **R-P11** Never mark a server dead on inference. If it is skipped automatically it must
  genuinely have failed a real request.
- **R-P12** The server list the viewer sees and the list the app fails over through are
  the same list.
- **R-P13** After exhausting every server, start again rather than stopping.
- **R-P14** Player controls are icons, with one exception the owner added on 2026-08-21:
  the things a viewer has to choose between are named in words, not left as a symbol to
  decode. Servers, Subtitles, Quality and Episodes or Seasons are text; play, pause,
  previous, next, lock, mute and fit stay as icons.
- **R-P15** Quality must never offer more than the running server actually carries.

## E. Playback and downloads

- **R-E1** Streaming quality is never capped for anyone, on any plan.
- **R-E2** Offline download and offline playback.
- **R-E3** Downloads are unlimited, because they consume the user's own phone storage and
  cost the project nothing. Verified: video bytes travel from the third-party CDN straight
  to the device and never touch our Worker. If that ever stops being true, the unlimited
  rule is revisited.
- **R-E4** Only the download *resolution* is gated by plan.

## F. Plans and payment

- **R-F1** Plan tiers with feature differences.
- **R-F2** Entitlement enforced server-side, not only in the app.
- **R-F3** Payment via SSLCommerz covering local and international methods. This is the
  very last thing built.

## G. Admin

- **R-G1** A hidden in-app admin panel. No web panel.
- **R-G2** Visible only to the owner account thesourovbd@gmail.com. Nobody else can even
  see that it exists.
- **R-G3** The owner can grant owner or admin access to any other account.

## H. Notifications

- **R-H1** Push notifications, including notifications carrying images.

## I. Ways of working

- **R-I1** Keep the TODO and project state continuously updated so a new chat or a new
  agent can resume exactly where the last one stopped, with nothing re-explained.
- **R-I2** Do the work end to end, then verify it personally. Provide screenshots as proof.
- **R-I3** Anything missing from the backups is to be recovered from the live
  pvrplay.online by inspection, documented, and committed into the MovieHouse,
  MovieHouse2 or MovieHouse-App repositories as appropriate.
- **R-I4** Never delete a stream source because it failed once. A source that fails from
  one network or on one day can work from another. Rank by live health, keep them all.

## J. Infrastructure the owner has provided

- **R-J1** Cloudflare account 2 (Snrgngbd@gmail.com) holds `sourovstore.dev` and also runs
  another site. Use it for the domain and for Turnstile, and keep the load light.
- **R-J2** Cloudflare account 1 (Sourovstorebd@gmail.com) is empty. Put everything else
  there.
- **R-J3** Brevo API key and Brevo SMTP key are both provided so the agent can do the mail
  work itself.
- **R-J4** Sentry and PostHog will be connected later.
