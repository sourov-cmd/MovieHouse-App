# Round 3 handoff — 2026-09-26 (MovieBox parity: language, start time, DASH, quality)

Everything below was **measured**, not assumed. Where a number appears, it came out of the
app's own log on a running device. Read this file before touching the player.

Owner's standing rules for this work:

* the reference app (`movie-box.co`, package `com.community.oneroom`) is the specification —
  whatever it shows and however it behaves is what we copy, exactly;
* nothing approximate: verify on the device, then state the evidence;
* one update, not many: the owner tests a Release-version build first and only then says
  "release for everyone";
* the repo can be behind reality — read the **live** gateway, never only `gateway/worker.js`.

---

## 1. The instrument (use it, it is how everything here was proved)

`app/src/main/java/dev/sourovstore/moviehouse/data/Perf.kt` — `Perf.begin/mark/list`, writes
`Log.i("MHPERF", …)` and is `BuildConfig.DEBUG`-gated, so it costs a release build nothing.

```
adb logcat -c ; <open a title> ; adb logcat -d -s MHPERF:I
```

**Trap that cost hours:** the small player on the watch page is `ui/player/PlaybackHost.kt`,
**not** `ui/player/PlayerScreen.kt`. `PlayerScreen` is the full-screen player only.
Instrumenting only `PlayerScreen` produces an empty log. Both are instrumented now.

## 2. Three root causes found and fixed

### 2.1 The player walked out of the chosen language (worst of the three)

`resolve()` returns every language edition of a title side by side (each dub is its own
subjectId and its own file). Failover walked that list in order, so a failing Hindi copy led
straight into the English copy while the bar still read `Hindi dub`.

Measured, `Don't Be Shy [Hindi]`, resuming at 1:42:56:

```
 1685 prepare Server 1 dash 1080p "Hindi dub"
10404 watchdog.swap -> Server 2 mp4
13053 ERROR 4003 -> Server 3
19547 Server 4 "Original Audio"     <- left the edition
19757 Server 7 "English dub"
37742 READY Server 8 mp4 1080p "English dub"
```

Fix: `data/EditionLock.kt` (`siblingsOf`, `multiEdition`, `exhaustedMessage`), wired into
`PlaybackHost.onPlayerError`, `PlaybackHost.startWatchdog`, `PlayerScreen.onPlayerError` and
the `PlayerScreen` stall watchdog. Failover now stays inside the edition and, when the
edition is exhausted, says so on screen instead of switching language silently.

Re-measured: `host.edition.exhausted "Hindi dub" tried=3`, then with the last-hope retry
`38933 host.READY Server 1 dash 1080p "Hindi dub"`.

**Do not "improve" this back into silent switching.** An honest message plus the Audio menu
is the intended behaviour.

### 2.2 The same title was resolved three times per open

The watch page, the detail page and the full-screen player each called
`MovieBoxClient.resolve` for the same title:

```
 779 mb.app n=15
1462 mb.app n=15
1481 mb.app n=15
```

Fix: `MovieBoxClient.resolve` is now a single-flight wrapper over `resolveOnce`, with an
`inflight` map of Deferreds and a `recent` cache, `RESOLVE_TTL = 60_000L` (short on purpose —
the URLs are signed and expire).

Re-measured: one `mb.app`; `host.origin.resolve` **1504 ms → 894 ms** on the same title.

### 2.3 DASH was killed before it could start

The stall watchdog was a 9-second stopwatch. A DASH start is manifest → init segments →
media, and a resume adds a seek on top, so DASH lost that race almost every time and the app
fell back to MP4 — which is also why 720P was missing (720P exists only in the DASH ladder).

Fix, in `PlaybackHost.kt`: progress resets the stall count (`val moving = buffered >
lastBuffered`), `Models.stallGraceSec` returns **14** for `type == "dash"`, and a copy that
only ever stalled (never errored) is retried last via the `errored` set + `lastHope` flag.

Re-measured: the same title now ends on `host.READY Server 1 dash 1080p "Hindi dub"`.
`Unabomber [Hindi]` cold open: `1928 prepare` → `4660 READY` (4.66 s).

## 3. Quality menu

`ui/player/QualityMenu.kt` — `buildQualityMenu` rebuilt:

* the running copy's own ladder = in-stream Representations **+** `PlaySource.rungs`.
  `rungs` is new (`data/Models.kt`, filled in `MovieBoxMobile.kt` / `MovieBoxClient.kt`) and
  carries the whole `resolutions: "1080,720,480"` field. Only the first number used to
  survive the resolve — that is why 720P was missing;
* sibling files of the same subject/season/episode **and the same language edition** only;
* exactly one row marked. With no explicit cap the marked row is the rung actually playing
  (`playingRung` when known, else the running copy's declared height) — never a guess;
* **no `Auto` row**, and `qualityPillLabel` never returns the word `Auto`;
* rows are ordered **smallest first — 480P, 720P, 1080P**. This was read frame by frame from
  the owner's own recording of the reference app (2026-09-26, `Don't Be Shy [Hindi]`, its
  panel reads 480P / 720P👑 / 1080P👑 top to bottom). The earlier largest-first expectation in
  `OwnerRound1225Test` is superseded and the test now asserts the new order, with the reason
  written beside it.

## 4. Checked and deliberately NOT changed

* `esla dub` / `ptbr dub` are the reference app's **own** `lanName` values — verified against
  their SSR payload for `Unabomber [Hindi]`. Renaming them would break parity.
* The Servers sheet stays visible. Owner, 2026-09-26: it goes away only when the ad/plan
  system exists.
* `fix/dash-throttle-1227` (issue #39) is refuted by measurement — 4,255 KB/s on a single
  connection, 3,628 KB/s over six sequential segments, no gain from parallel range splitting.
  Do not merge it.
* The DASH manifest is ~36 KB with 1,410 `<S>` entries — manifest size is not a cause of slow
  starts. Do not chase it.

## 5. Known environment facts (save yourself the time)

* The reference APK is ijiami-packed and will not run in an emulator, and arm64 AVDs do not
  run on an x86_64 host. Five approaches were exhausted. Compare against their **web** and
  **mobile** APIs instead.
* On an emulator, every MP4 audio track from the library raises
  `ERROR_CODE_DECODING_FAILED … MediaCodecAudioRenderer … mp4a.40.2 … format_supported=YES`
  on `c2.android.aac.decoder`. **This is an emulator artefact. DASH plays. Never report it as
  a phone bug.**
* The owner's Bright Data BD residential proxy is ~335 KB/s. Playback timings taken through
  it are not representative — measure without it and say which path was used.

## 6. Still open (next round)

1. **One Language panel** replacing the separate `Subtitles` and `Audio` pills, laid out the
   way theirs is (read off the owner's recording, 2026-09-26):
   left column `Audio` — their `dubs`, their order, their exact `lanName`, a green check on
   the edition actually playing, no `· Server N · 1080p` suffix;
   right column `Subtitle` — an on/off toggle, a `Bilingual` toggle, the list, `Download >`,
   and `Style` and `Delay` at the foot of the bar.
   Planned implementations: Bilingual by merging two local VTTs into one; Delay by shifting
   the local VTT timestamps; Style through the existing custom `cueText` Text, saved in
   Settings.
2. **Subtitles**: the library's own captions in the main list only; gateway/SubDL results
   only inside `Download subtitle`; never a raw release-filename as a label. Keep the
   download search — the owner requires everything theirs has.
3. **One PIP**: move the player (and the watch/detail page) into its own Activity with its
   own `taskAffinity` and `supportsPictureInPicture="true"`, delete `MiniWindow`
   (`ui/player/Stages.kt`) and the `MainActivity.pop()` path that raises it. Their app has
   exactly one PIP window — confirmed from the owner's recording (the same system window
   floats over their own home tab **and** over the launcher) and from their manifest
   (8 of 275 activities declare PIP; the player activity has its own `taskAffinity`).
   A screen recording of our PIP, in-app and over the launcher, is still owed to the owner.
4. **Servers sheet**: duplicate rows, and rows stuck on `checking`.
5. **Referer**: `play.refererTemplate` in the live `mb_recipe` (v4, in D1 `app_config`) is
   `https://movie-box.co/detail/{detailPath}?id={subjectId}` and returns `hasResource:false`
   18/18. `https://movie-box.co/movies/{detailPath}` returns `hasResource:true` 13/18 in
   434–509 ms (the other 5 are series and need se/ep). Fix it live **and** in
   `gateway/worker.js` `MB_RECIPE`. Note: the app tries the mobile API first, so this only
   affects the fallback path — do not overstate it.
6. **Source ordering**: `data/SourceRace.kt` `order` puts `Server 2 mp4 1080p` ahead of
   `Server 1 dash 1080p` because the probe's `rank` outranks `shapeRank`. Their own
   `codecPriority` is `["hevc","h264"]`. Risky — verify before changing.
7. Close issue #39 with the numbers in §4.

## 7. How to build and verify

```
gradle :app:testDebugUnitTest :app:assembleDebug -x lint    # 668 tests must pass
adb install -r -d app/build/outputs/apk/debug/app-debug.apk
adb logcat -c ; <drive the app> ; adb logcat -d -s MHPERF:I
adb shell screenrecord --bit-rate 6000000 --time-limit 60 /sdcard/x.mp4
```

CI (`.github/workflows/android.yml`) runs the unit tests **first**, so a push with a failing
test produces no APK. It then signs a release from `main` and keeps it forever as the GitHub
Release `v<versionName>+<versionCode>`. Phones only receive it when
`ops/publish_release.py` uploads it and updates `app_config` — that step is the owner's call,
after he has tested.
