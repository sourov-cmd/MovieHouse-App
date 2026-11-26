#!/usr/bin/env bash
# TV emulator walk v11 (owner, 2026-11-25 23:32: check EVERYTHING again
# from the root, with detail on Live Sports + Live TV). Full pass:
# login -> Home -> Live Sports hub -> match picker -> match player
# (pause icon, controls, scrub-back, GO LIVE, dial) -> highlights ->
# Live TV tab -> channel player (all checks + channel zap) -> Search ->
# Library -> Categories -> My List -> Settings -> film detail + player.
# player defects, then PROVE them — plus his own hero hypothesis: maybe
# the Home hero banner only loads slowly in the emulator, so v5 sits on
# Home for four minutes taking timed shots instead of assuming).
# v3 was DUMP-DRIVEN (see below); v4 fixed the focus reader; v5 keeps
# both and adds: hero timed shots, player controls-visible shots (the
# owner asked to SEE the control overlay), a MENU dial shot, and late
# player shots that must show NO spinner over playing video.
# Runs inside reactivecircus/android-emulator-runner on an AVD.
# The TV UI is remote-driven, so this walk is DPAD keyevents, not taps:
#   UP 19  DOWN 20  LEFT 21  RIGHT 22  CENTER 23  BACK 4
#
# v3 is DUMP-DRIVEN: after every navigation step the hierarchy dump is
# checked for the expected text / focused node before the next key goes
# in. Runs 5-6 drifted because blind LEFT/DOWN counts land wherever
# focus happens to be (run 6 opened SEARCH instead of LIVE); v3 reads
# the focused node's label and steps until the label matches the stage.
#
# Login stages (proven runs 5-6): the TV login opens on the PHONE-LINK
# stage; "Use e-mail and password" auto-focuses there, DPAD CENTER
# switches to the e-mail form; each field auto-focuses on its stage;
# DOWN then CENTER submits. TAPS DO NOT ACTIVATE on this TV-shaped AVD.
# Login uses repo secrets MH_EMU_EMAIL / MH_EMU_PASSWORD — never files.
set -u
mkdir -p shots

shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null; echo "shot: $1"; }
dump() { adb shell uiautomator dump /sdcard/dump.xml >/dev/null 2>&1; adb exec-out cat /sdcard/dump.xml > "shots/$1.xml" 2>/dev/null || true; }
key() { adb shell input keyevent "$1"; sleep "${2:-1}"; }

# Print the texts inside the node that holds focus in the dump file
# $1. v3 read only the focused node's own text attribute — always empty
# for Compose containers, so the whole walk was blind (run 45605795856:
# every focus label came back []). v4 takes the focused node's bounds
# and collects the texts of every node inside those bounds: a focused
# card's title/category/status, a rail item's label, a chip's label.
# Tap the centre of the first node whose text or content-desc
# contains $1 (case-insensitive) - for the system installer's
# touch buttons during the update cycle. Returns 1 on no match.
tap_text() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  local pt
  pt=$(python3 - "$1" <<'PY'
import re, sys
try:
    xml = open('/tmp/dump.xml', encoding='utf-8', errors='replace').read()
except Exception:
    sys.exit(1)
want = sys.argv[1].lower()
# Ranked: exact text + clickable first, then substring + clickable,
# then exact any, then substring any. The old first-substring-match
# tapped the installer question ("Do you want to install this app?")
# instead of the Install button - walk v18 photo-proved it.
best = None
for m in re.finditer(r'<node[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag)
    d = re.search(r'content-desc="([^"]*)"', tag)
    label = ((t.group(1) if t else '') + ' ' + (d.group(1) if d else '')).strip()
    if not want or want not in label.lower():
        continue
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b:
        continue
    clickable = 'clickable="true"' in tag
    exact = label.lower().strip() == want
    rank = (0 if exact and clickable else 1 if clickable else 2 if exact else 3)
    if best is None or rank < best[0]:
        best = (rank, (int(b.group(1)) + int(b.group(3))) // 2, (int(b.group(2)) + int(b.group(4))) // 2)
if best:
    print(best[1], best[2])
    sys.exit(0)
sys.exit(1)
PY
) || return 1
  echo "tap_text '$1' -> $pt"
  adb shell input tap $pt
  return 0
}

focus_label() {
  python3 - "$1" <<'PY'
import re, sys
try:
    xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
except Exception:
    sys.exit(0)
nodes = []
for m in re.finditer(r'<node[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag)
    d = re.search(r'content-desc="([^"]*)"', tag)
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    nodes.append((
        (t.group(1) if t else '') + ' ' + (d.group(1) if d else ''),
        tuple(map(int, b.groups())) if b else None,
        'focused="true"' in tag,
    ))
focus = next((n for n in nodes if n[2]), None)
if not focus or not focus[1]:
    sys.exit(0)
fx0, fy0, fx1, fy1 = focus[1]
seen, out = set(), []
for s, b, _ in nodes:
    if not b:
        continue
    x0, y0, x1, y1 = b
    if x0 >= fx0 - 4 and y0 >= fy0 - 4 and x1 <= fx1 + 4 and y1 <= fy1 + 4:
        s = s.strip()
        if s and s not in seen:
            seen.add(s)
            out.append(s)
print(' | '.join(out))
PY
}

# wait_text <pattern> <tries>: poll the dump until the pattern (grep -i)
# shows; returns 1 after <tries> x 5s.
wait_text() {
  local pat="$1" tries="$2" i
  for i in $(seq 1 "$tries"); do
    dump wait
    if grep -qi "$pat" shots/wait.xml 2>/dev/null; then echo "wait_text '$pat': found (try $i)"; return 0; fi
    sleep 5
  done
  echo "wait_text '$pat': NOT found after $tries tries"
  return 1
}

APK=$(ls tv/build/outputs/apk/debug/tv-debug.apk 2>/dev/null || ls app/build/outputs/apk/debug/app-debug.apk 2>/dev/null)
PKG=dev.sourovstore.moviehouse.tv.test
echo "installing: $APK (package $PKG)"
adb install -r "$APK" || adb install -r -d "$APK"
adb shell am start -n "$PKG/dev.sourovstore.moviehouse.tv.TvActivity"
sleep 14
shot tv01-welcome; dump tv01-welcome

# --- Login (proven flow, runs 5-6) -------------------------------------
key 23 3
shot tv02-login-phone; dump tv02-login-phone
for i in 1 2 3; do
  key 23 2
  dump tv02-check
  if grep -q 'E-mail' shots/tv02-check.xml 2>/dev/null; then echo "e-mail stage reached (try $i)"; break; fi
  echo "e-mail stage not reached (try $i) — moving focus down and retrying"
  key 20 1
done
shot tv03-login-email; dump tv03-login-email

if [ -n "${MH_EMU_EMAIL:-}" ] && [ -n "${MH_EMU_PASSWORD:-}" ]; then
  echo "tv emu login: signing in"
  adb shell input text "$MH_EMU_EMAIL"
  sleep 1
  shot tv03b-email-filled
  for i in 1 2; do
    key 20 1
    key 23 5
    dump tv04-check
    if grep -q 'Password' shots/tv04-check.xml 2>/dev/null; then echo "password stage reached (try $i)"; break; fi
    echo "password stage not reached (try $i)"
  done
  shot tv04-login-password; dump tv04-login-password
  adb shell input text "$MH_EMU_PASSWORD"
  sleep 1
  key 20 1
  key 23 10
else
  echo "tv emu login: no secrets in this run, stopping at the login screen"
fi

# --- What's new -> Home -------------------------------------------------
shot tv05-home; dump tv05-home
if grep -qi "Sign in to MovieHouse" shots/tv05-home.xml 2>/dev/null; then echo "WARNING: still on the login screen after sign-in"; fi
if grep -qi "Start watching" shots/tv05-home.xml 2>/dev/null; then
  echo "whatsnew showing — dismissing with CENTER"
  key 23 3
fi

# Home settles briefly (the hero question is ANSWERED — walk v5 sat
# here four minutes, timed shots at 10/60/120/180/240 s, and the
# billboard's Play button never appeared: not slow loading, the data
# simply never reaches this emulator).
sleep 8
shot tv06-home-hero; dump tv06-home-hero

# --- The update page (seeded, debug only) -------------------------------
# The live server has no TV release line, so a real check can never show
# the update page here; the debug build seeds one when launched with
# this extra (TvActivity, BuildConfig.DEBUG only). Cold relaunch so the
# launch intent is the one read. Focus starts on the Download button.
# The REAL current TV release record: the cycle below downloads and
# installs exactly the file the server offers TV users today - only
# the version label is bumped so this build counts as older.
REC=$(curl -s "https://account.sourovstore.dev/v1/app/latest?app=tv")
eval "$(python3 - "$REC" <<'PY'
import json, sys, shlex
try:
    r = json.loads(sys.argv[1])
    print("U_URL=" + shlex.quote(r.get("url") or ""))
    print("U_SIZE=" + str(r.get("sizeBytes") or 0))
    print("U_SHA=" + shlex.quote(r.get("sha256") or ""))
    print("U_VC=" + str(r.get("versionCode") or 0))
except Exception:
    print("U_URL='' U_SIZE=0")
PY
)"
echo "live TV record for the cycle: url=$U_URL size=$U_SIZE vc=$U_VC sha=${U_SHA:0:12}..."
adb shell am force-stop "$PKG"
adb shell am start -n "$PKG/dev.sourovstore.moviehouse.tv.TvActivity" --ez mh_show_update true --es mh_update_url "$U_URL" --el mh_update_size "$U_SIZE" --es mh_update_sha "$U_SHA"
sleep 6
shot tv40-update-a; dump tv40-update-a
if grep -qi "Start watching" shots/tv40-update-a.xml 2>/dev/null; then
  echo "whatsnew over the update page - dismissing"
  key 23 3
  shot tv40-update-a; dump tv40-update-a
fi
if grep -qi "is ready" shots/tv40-update-a.xml 2>/dev/null; then echo "CHECK-U1 PASS: update page showing"; else echo "CHECK-U1: update page not confirmed (see dump)"; fi
# UP to the tabs, RIGHT to English, CENTER selects it (Bangla is first).
key 19 1; key 22 1; key 23 2
shot tv41-update-en; dump tv41-update-en
# Prove the scroll: DOWN from the tabs to the Download button.
key 20 1
sleep 2
shot tv44-update-scrolled; dump tv44-update-scrolled
if grep -qi "Download update" shots/tv44-update-scrolled.xml 2>/dev/null; then echo "CHECK-U2 PASS: Download button reachable by scroll"; else echo "CHECK-U2: button not in dump"; fi
# ── Full update cycle (TV): download + install the REAL TV release ──
# Focus is already on the Download button (the tv44 scroll proof put
# it there). The page's own button pulls the live file; the system
# installer opens; the freshly installed TV app is launched at the end.
# Grant the install permission up front: a fresh debug install has
# never been allowed to install unknown apps, and Android's blocker
# dialog (Cancel / Settings only) otherwise ends the cycle here -
# walk v17 photo-proved that gate. Real users granted this at their
# first install, so the cycle must start from the same state.
adb shell appops set --uid "$PKG" REQUEST_INSTALL_PACKAGES allow 2>/dev/null || adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES allow 2>/dev/null || true
echo "install appop for $PKG: $(adb shell appops get "$PKG" REQUEST_INSTALL_PACKAGES 2>/dev/null | head -1)"
key 23 3
sleep 3
shot tv45-cycle-start; dump tv45-cycle-start
SYS_INSTALLER=0
for i in $(seq 1 30); do
  sleep 5
  dump step
  if grep -qi "Try again" shots/step.xml 2>/dev/null; then echo "tv: download FAILED - update page shows Try again (poll $i)"; break; fi
  if grep -q "packageinstaller" shots/step.xml 2>/dev/null; then echo "tv: system installer open (poll $i)"; SYS_INSTALLER=1; break; fi
  if grep -qi "Allow from this source" shots/step.xml 2>/dev/null; then echo "tv: install permission page - allowing"; tap_text "Allow from this source" || true; sleep 1; key 4 2; sleep 2; continue; fi
  if grep -qi "Install update" shots/step.xml 2>/dev/null; then echo "tv: download finished - pressing Install update"; shot tv46-cycle-downloaded; dump tv46-cycle-downloaded; key 23 3; sleep 3; continue; fi
  if [ "$i" = "3" ]; then shot tv45-cycle-downloading; dump tv45-cycle-downloading; fi
done
shot tv47-cycle-installer; dump tv47-cycle-installer
if [ "$SYS_INSTALLER" = "1" ]; then tap_text "Install" || true; fi
sleep 12
adb shell monkey -p dev.sourovstore.moviehouse.tv -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 8
shot tv48-cycle-newapp; dump tv48-cycle-newapp
adb logcat -d -t 2000 > shots/tv-logcat.txt 2>/dev/null || true
INSTALLED_VC=$(adb shell dumpsys package dev.sourovstore.moviehouse.tv 2>/dev/null | grep -m1 "versionCode=" | sed "s/.*versionCode=\([0-9]*\).*/\1/")
echo "tv cycle verdict: installed production versionCode=$INSTALLED_VC live record versionCode=$U_VC"
if [ -n "$U_VC" ] && [ "$U_VC" != "0" ] && [ "$INSTALLED_VC" = "$U_VC" ]; then echo "CHECK-TVCYCLE PASS: the downloaded TV update is installed (versionCode $INSTALLED_VC)"; else echo "CHECK-TVCYCLE FAIL: installed=$INSTALLED_VC record=$U_VC"; fi
key 4 2
adb shell am force-stop "$PKG"
adb shell am start -n "$PKG/dev.sourovstore.moviehouse.tv.TvActivity"
sleep 6

# --- Down to the Live shelf ---------------------------------------------
# Shelf order on Home: Platforms, then the Live shelf (the fix under
# test). Step DOWN, reading the focused label after each step, until it
# looks like a Live card. If the initial focus was already below the
# Live shelf (first content shelf / My List), DOWN only walks further
# away — so after 4 misses, step UP twice and re-check on the way.
on_live=0
for i in 1 2 3 4; do
  key 20 1
  dump step
  lbl=$(focus_label shots/step.xml)
  echo "after DOWN $i focus: [$lbl]"
  if echo "$lbl" | grep -qE 'Live|LIVE| vs '; then on_live=1; echo "on the Live shelf (step $i)"; break; fi
done
if [ "$on_live" != 1 ]; then
  echo "Live shelf not found going down — trying UP"
  for i in 1 2; do
    key 19 1
    dump step
    lbl=$(focus_label shots/step.xml)
    echo "after UP $i focus: [$lbl]"
    if echo "$lbl" | grep -qE 'Live|LIVE| vs '; then on_live=1; echo "on the Live shelf (UP $i)"; break; fi
  done
fi
shot tv07-live-rail; dump tv07-live-rail
if [ "$on_live" != 1 ]; then echo "WARNING: Live shelf focus not confirmed — opening anyway from here"; fi
key 23 6
# A wrong CENTER lands on a title's detail page ("In My List" button):
# go back to Home and retry the shelf hunt once instead of drifting on.
dump step
if grep -qi "In My List" shots/step.xml 2>/dev/null; then
  echo "landed on a detail page, not the hub — BACK to Home and retry"
  key 4 4
  for i in 1 2 3 4; do
    key 20 1
    dump step
    lbl=$(focus_label shots/step.xml)
    echo "retry DOWN $i focus: [$lbl]"
    if echo "$lbl" | grep -qE 'Live|LIVE| vs '; then on_live=1; echo "on the Live shelf (retry step $i)"; break; fi
  done
  key 23 6
fi
if wait_text 'Sports' 6; then echo "Live hub reached"; else echo "WARNING: Live hub text not seen"; fi
shot tv08-live-hub; dump tv08-live-hub

# --- Live Sports: into a live event, channel picker, match player -------
# Step DOWN from the hub header into the event cards until the focused
# label looks like a match, then CENTER opens the channel picker.
ev=0
for i in 1 2 3 4 5 6; do
  key 20 1
  dump step
  lbl=$(focus_label shots/step.xml)
  echo "event hunt DOWN $i focus: [$lbl]"
  if echo "$lbl" | grep -qE ' vs |LIVE'; then ev=1; echo "on a live event (step $i)"; break; fi
done
shot tv08a-event-focus; dump tv08a-event-focus
if [ "$ev" = 1 ]; then
  # Some events show "Channels open closer to the start" — CENTER there
  # opens nothing (v12 drifted fatally on exactly this). Try up to 4
  # events; only continue when the picker really opened.
  picked=0
  for try in 1 2 3 4; do
    key 23 4
    dump step
    if grep -qi "Pick a channel" shots/step.xml 2>/dev/null; then echo "picker dialog open (try $try)"; picked=1; break; fi
    echo "no picker on this event (try $try) — moving to the next event"
    key 22 1
  done
  shot tv08b-picker; dump tv08b-picker
fi
in_player=0
if [ "${picked:-0}" = 1 ]; then
  key 23 14
  dump step
  if grep -qi "MENU" shots/step.xml 2>/dev/null; then in_player=1; echo "match player entered"; else echo "WARNING: match player not confirmed after the pick"; fi
fi
if [ "$in_player" = 1 ]; then
  # Paused shot FIRST, then the dump (the dump takes seconds; v10's
  # paused photograph missed its moment when the order was reversed).
  key 23 1
  shot tv08c-match-paused; dump tv08c-check
  if grep -qi "Paused" shots/tv08c-check.xml 2>/dev/null; then echo "CHECK-S1 PASS: match player paused"; else echo "CHECK-S1 FAIL: match player did not pause"; fi
  dump tv08c-match-paused
  key 23 1
  # Resuming pokes the bar: photograph it while playing (Pause badge).
  shot tv08d-match-controls; dump tv08d-match-controls
  # Scrub back into the window; a GO LIVE pill must appear if the
  # stream carries a window (the CricZ window was ~5 min).
  key 21 1; key 21 1; key 21 1
  dump tv08e-check
  if grep -qi "GO LIVE" shots/tv08e-check.xml 2>/dev/null; then echo "CHECK-S2 PASS: GO LIVE pill in the match player"; else echo "CHECK-S2: no GO LIVE pill in the match player (see dump)"; fi
  shot tv08e-match-behind; dump tv08e-match-behind
  key 82 3
  shot tv08f-match-dial; dump tv08f-match-dial
  key 4 2
  key 4 5
  if wait_text 'Sports' 4; then echo "back at the hub after the match"; else echo "WARNING: hub not confirmed after the match"; key 4 3; fi
else
  echo "WARNING: match player section skipped (no event with open channels)"
fi

# --- Highlights (best effort): hunt below the events --------------------
# Highlights sit under the live/upcoming rows. Walk DOWN past the
# events; when the focused card no longer reads as a live event, open
# it — a highlight plays as VOD, so its bar carries a progress track
# with position AND duration.
for i in 1 2 3 4 5 6 7 8; do
  key 20 1
  dump step
  lbl=$(focus_label shots/step.xml)
  echo "highlight hunt DOWN $i focus: [$lbl]"
done
shot tv08g-highlights; dump tv08g-highlights
lbl=$(focus_label shots/tv08g-highlights.xml)
if echo "$lbl" | grep -q 'LIVE'; then
  echo "CHECK-H1 SKIP: still on a live event after 8 DOWNs"
else
  key 23 10
  dump tv08h-check
  if grep -qE 'text="[0-9]+:[0-9]{2} / [0-9]+:[0-9]{2}"' shots/tv08h-check.xml 2>/dev/null; then echo "CHECK-H1 PASS: highlight plays as VOD with a progress bar"; else echo "CHECK-H1: no VOD progress bar seen (see dump)"; fi
  shot tv08h-highlight-player; dump tv08h-highlight-player
  # The gear's panel in this player too (owner, 2026-11-26: a shot of
  # the panel the gear opens — MENU opens the same panel).
  key 82 3
  shot tv08i-highlight-menu; dump tv08i-highlight-menu
  key 4 2
  key 4 3
fi

# --- Hub: switch to the TV tab ------------------------------------------
# Step UP until a header chip holds focus, then pick the TV chip.
for i in 1 2 3 4; do
  dump step
  lbl=$(focus_label shots/step.xml)
  echo "chip hunt $i focus: [$lbl]"
  case "$lbl" in
    TV) key 23 3; break ;;
    Sports) key 22 1; key 23 3; break ;;
    *) key 19 1 ;;
  esac
done
if wait_text 'Pro' 6; then echo "TV tab reached"; else echo "WARNING: TV tab not confirmed"; fi
shot tv09-live-tv; dump tv09-live-tv

# --- Into the channel grid, play the first channel ----------------------
key 20 1
key 20 1
dump step; echo "grid focus: [$(focus_label shots/step.xml)]"
key 23 3
# Verify the player really opened before running the player checks —
# v12 drifted into the Library when the entry quietly failed, and every
# later check then measured the wrong screen.
dump tv10-entry
in_player2=0
if grep -q 'text="Live"' shots/tv10-entry.xml 2>/dev/null; then in_player2=1; echo "TV player entered"; else echo "WARNING: TV player not confirmed — player checks skipped"; fi
if [ "$in_player2" = 1 ]; then
# Controls-visible shot (owner: show the player WITH its controls).
# At 3 s the bar is still up; at 6 s it has already auto-hidden (v7).
shot tv10-tv-player-controls; dump tv10-tv-player-controls
sleep 12
# CHECK 1: twelve seconds after the last key the control bar must be
# GONE (walk v5 caught it still up at 27 s — the phase-keyed timer).
dump tv11-check
if grep -qi "MENU Channels" shots/tv11-check.xml 2>/dev/null; then echo "CHECK1 FAIL: controls still visible after 12s"; else echo "CHECK1 PASS: controls hidden after 12s"; fi
shot tv11-controls-hidden
# CHECK 2: CENTER must pause — photograph FIRST, then dump (v10's
# paused shot missed its moment behind the slow dump).
key 23 1
shot tv12-paused
dump tv12-check
echo "CHECK2 PHOTO: the bar carries no Paused text anymore (owner 2026-11-26) — pause is judged from tv12-paused.png by eye"
dump tv12-paused
key 23 3
# CHECK 2b: scrub back into the live window (Left x3 = -30 s). If the
# stream carries a window, the bar must now show the GO LIVE pill and
# the MENU dial must carry a GO LIVE row (phone parity, owner
# 2026-11-25). If the dump shows no position/duration at all, this
# channel simply has no window and the check is not applicable.
key 21 1; key 21 1; key 21 1
dump tv16-check
if grep -qi "GO LIVE" shots/tv16-check.xml 2>/dev/null; then echo "CHECK2b PASS: GO LIVE pill shown after scrub-back"; else echo "CHECK2b: no GO LIVE pill (window? see tv16 dump texts)"; fi
shot tv16-behind-live; dump tv16-behind-live
# Hold-to-seek (owner, 2026-11-26): a long-press on Right must advance
# MORE than one 10 s step if remote key-repeat reaches the seek. The
# pair of positions is logged for the report; no threshold is guessed.
pos_before=$(grep -oE 'text="[0-9]+:[0-9]{2} / ' shots/tv16-behind-live.xml 2>/dev/null | head -1)
adb shell input keyevent --longpress 22
sleep 1
shot tv16b-hold; dump tv16b-hold
pos_after=$(grep -oE 'text="[0-9]+:[0-9]{2} / ' shots/tv16b-hold.xml 2>/dev/null | head -1)
echo "hold-seek positions: before [$pos_before] after [$pos_after]"
key 82 3
shot tv17-dial-golive; dump tv17-dial-golive
if grep -qi "GO LIVE" shots/tv17-dial-golive.xml 2>/dev/null; then echo "CHECK2c PASS: dial carries the GO LIVE row"; else echo "CHECK2c: no GO LIVE row in dial"; fi
key 4 3
# CHECK 3: MENU opens the dial; BACK must close it again (walk v5's
# late shot still showed the dial open after BACK).
key 82 3
shot tv13-dial; dump tv13-dial
key 4 3
dump tv14-check
if grep -qi 'text="Channels"' shots/tv14-check.xml 2>/dev/null; then echo "CHECK3 FAIL: dial still open after BACK"; else echo "CHECK3 PASS: dial closed after BACK"; fi
shot tv14-after-back
sleep 8
# Late shot: playing picture, no spinner, no controls, no dial.
shot tv15-player-late; dump tv15-player-late
# Channel zap proof: UP moves to the next channel; the name must change.
key 19 8
shot tv18-zap; dump tv18-zap

# --- Offline proof 1: the player must fall to the GLITCH screen -------
# Radios off mid-play: the stream errors, every server has its turn,
# then the phone's rule — COULD NOT PLAY on the glitch screen, not
# plain text. Radios back on + OK (Retry) must bring the channel back.
adb shell svc wifi disable; adb shell svc data disable
echo "radios off — waiting for the player to exhaust its servers"
sleep 55
shot tv30-glitch-player; dump tv30-check
if grep -qi "COULD NOT PLAY" shots/tv30-check.xml 2>/dev/null; then echo "CHECK-G1 PASS: player glitch screen shown offline"; else echo "CHECK-G1: no player glitch (see tv30 dump)"; fi
adb shell svc wifi enable; adb shell svc data enable
sleep 5
key 23 15
shot tv31-player-recovered; dump tv31-player-recovered
key 4 4
fi

# --- Back Home, then the rest of the app, section by section ------------
if wait_text 'Platforms' 4; then echo "Home reached"; else echo "WARNING: Home not confirmed after the player"; key 4 4; fi

# --- Offline proof 2: a COLD app start offline must glitch, then heal --
# (v12's re-entry version measured a kept-alive hub with the feed
# already in memory — no reload ever happened. A cold start is the
# real user scenario: open the app with no internet.)
adb shell svc wifi disable; adb shell svc data disable; sleep 4
adb shell am force-stop "$PKG"
adb shell am start -n "$PKG/dev.sourovstore.moviehouse.tv.TvActivity"
sleep 12
on_live=0
for i in 1 2 3 4; do
  key 20 1
  dump step
  lbl=$(focus_label shots/step.xml)
  echo "offline cold-start DOWN $i focus: [$lbl]"
  if echo "$lbl" | grep -qE 'Live|LIVE| vs '; then on_live=1; break; fi
done
key 23 8
shot tv32-glitch-hub; dump tv32-check
if grep -qi "NO INTERNET" shots/tv32-check.xml 2>/dev/null; then echo "CHECK-G2 PASS: hub glitch screen shown offline"; else echo "CHECK-G2: no hub glitch (see tv32 dump)"; fi
adb shell svc wifi enable; adb shell svc data enable
if wait_text ' vs ' 8; then echo "CHECK-G3 PASS: hub recovered on its own after the radios returned"; else echo "CHECK-G3: hub did not recover in time (see dumps)"; fi
shot tv33-hub-recovered; dump tv33-hub-recovered
key 4 4
if wait_text 'Platforms' 4; then echo "Home again after the offline proofs"; else echo "WARNING: Home not confirmed after the offline proofs"; fi

nav_to() {
  # $1 = exact top-nav label. Rise to the bar, then walk RIGHT, then
  # LEFT, reading the focused label until it matches; CENTER on match.
  local target="$1" i lbl
  key 19 1; key 19 1
  for i in $(seq 1 7); do
    dump step; lbl=$(focus_label shots/step.xml)
    echo "nav_to $target RIGHT-walk $i focus: [$lbl]"
    if [ "$lbl" = "$target" ]; then key 23 4; return 0; fi
    key 22 1
  done
  for i in $(seq 1 14); do
    dump step; lbl=$(focus_label shots/step.xml)
    echo "nav_to $target LEFT-walk $i focus: [$lbl]"
    if [ "$lbl" = "$target" ]; then key 23 4; return 0; fi
    key 21 1
  done
  echo "WARNING: nav_to $target failed"
  return 1
}

rail_to() {
  # $1 = rail index in Route.Section menu order (0 Search, 1 Home, 2 Live,
  # 3 Movies, 4 Series, 5 Categories, 6 Clips, 7 Music, 8 Library,
  # 9 My List, 10 History, 11 New, 12 Settings). The rail carries icons
  # only — no text in the dump and no focus label to read — so navigation
  # counts: LEFT onto the rail, UP to its top, DOWN to the item, CENTER.
  local target="$1" i
  key 21 3
  for i in $(seq 1 15); do key 19 1; done
  # One extra DOWN: the first press is swallowed by the rail's expand
  # (proven in walk v27 — 8 landed on Music, 7 on Clips, 1 on Search).
  for i in $(seq 1 $((target + 1))); do key 20 1; done
  key 23 4
}

SPEED_OK=0
speed_hunt() {
  # Film Speed menu (owner, 2026-11-26): walk the button row to Speed.
  for i in $(seq 1 10); do
    key 22 1
    dump step; lbl=$(focus_label shots/step.xml)
    echo "speed hunt $i focus: [$lbl]"
    if echo "$lbl" | grep -qi 'Speed'; then
      key 23 3; shot tv29-film-speed; dump tv29-film-speed; echo "film speed menu photographed"
      # Pick 1.5x (owner, 2026-11-26: the pick persists like the phone's).
      for j in $(seq 1 6); do
        dump step; lbl2=$(focus_label shots/step.xml)
        echo "speed row $j focus: [$lbl2]"
        if echo "$lbl2" | grep -q '1.5'; then key 23 2; echo "speed 1.5x picked"; break; fi
        key 20 1
      done
      key 23 2
      shot tv30-speed-label; dump tv30-speed-label
      if grep -q "Speed: 1.5x" shots/tv30-speed-label.xml 2>/dev/null; then echo "CHECK-F2 PASS: control bar shows Speed: 1.5x"; SPEED_OK=1; else echo "CHECK-F2: speed label not confirmed (see dump)"; fi
      key 4 1; break
    fi
  done
}

if rail_to 0; then
  adb shell input text "Mirzapur"
  # Results arrive slowly in this emulator (the MovieBox data gap);
  # wait until the title shows up as a result card as well as in the box.
  for i in $(seq 1 6); do
    dump step
    if [ "$(grep -o 'Mirzapur' shots/step.xml | wc -l)" -ge 2 ]; then echo "search results arrived (try $i)"; break; fi
    sleep 4
  done
  shot tv20-search; dump tv20-search
  # Select the first result by TAPPING its card. After `input text`
  # the focus still sits on the search field / on-screen keyboard, so
  # DPAD + CENTER presses land on keys, not results (walks v13/v17:
  # detail never opened). The result card is an exact-title node
  # BELOW the search box - tap the lowest exact match.
  dump step
  pt=$(python3 - <<'PY'
import re
try:
    xml = open('shots/step.xml', encoding='utf-8', errors='replace').read()
except Exception:
    xml = ''
best = None
for m in re.finditer(r'<node[^>]*>', xml):
    tag = m.group(0)
    tt = re.search(r'text="([^"]*)"', tag)
    if not tt or tt.group(1).strip().lower() != 'mirzapur':
        continue
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b:
        continue
    cx = (int(b.group(1)) + int(b.group(3))) // 2
    cy = (int(b.group(2)) + int(b.group(4))) // 2
    if best is None or cy > best[1]:
        best = (cx, cy)
if best:
    print(best[0], best[1])
PY
)
  if [ -n "$pt" ]; then echo "tapping first search result at $pt"; adb shell input tap $pt; sleep 4; else echo "no result card node - falling back to keys"; key 20 2; key 23 6; fi
  dump step; echo "search result focus: [$(focus_label shots/step.xml)]"
  if grep -qiE 'Play|Resume' shots/step.xml 2>/dev/null; then echo "detail reached from search"; else echo "WARNING: detail not confirmed from search"; fi
  shot tv25-detail; dump tv25-detail
  key 23 12
  shot tv26-film-playing; dump tv26-film-playing
  key 23 2
  dump tv27-check
  if grep -qi "Paused" shots/tv27-check.xml 2>/dev/null; then echo "CHECK-F1 PASS: film player paused"; else echo "CHECK-F1: film player pause not confirmed (see dump)"; fi
  shot tv27-film-paused; dump tv27-film-paused
  if grep -qi "Paused" shots/tv27-check.xml 2>/dev/null; then speed_hunt; else echo "CHECK-F2 skipped: no film player open"; fi
  key 4 3
  key 4 3
fi
# If the search path never reached a player (results never arrived),
# try the same Speed proof from the Library — its catalogue is served
# by our own gateway, so it loads here.
if [ "$SPEED_OK" != "1" ]; then
  if rail_to 8; then
    sleep 5
    shot tv28b-lib; dump tv28b-lib
    # Hunt DOWN for a focusable platform (v13's blind DOWN x2 landed
    # on nothing readable), open it, then a title inside it.
    for i in $(seq 1 8); do
      dump step; lbl=$(focus_label shots/step.xml)
      echo "library hunt $i focus: [$lbl]"
      if [ -n "$lbl" ]; then key 23 4; break; fi
      key 20 1
    done
    sleep 4
    shot tv28c-lib-titles; dump tv28c-lib-titles
    key 20 2
    for attempt in 1 2 3 4 5 6; do
      if [ "$SPEED_OK" = "1" ]; then break; fi
      dump step; echo "library attempt $attempt title focus: [$(focus_label shots/step.xml)]"
      key 23 6
      dump step
      if grep -qiE 'Play|Resume' shots/step.xml 2>/dev/null; then
        echo "detail reached from library (attempt $attempt)"
        shot tv25b-detail; dump tv25b-detail
        key 23 12
        shot tv26b-film-playing; dump tv26b-film-playing
        key 23 2
        dump tv27b-check
        if grep -qi "Paused" shots/tv27b-check.xml 2>/dev/null; then speed_hunt; else echo "CHECK-F2 attempt $attempt: player did not open (dead file?)"; fi
        key 4 3
        key 4 3
      else
        echo "library attempt $attempt: detail not reached"
      fi
      key 22 2
    done
  fi
fi
if rail_to 8; then shot tv21-library; dump tv21-library; fi
if rail_to 7; then
  shot tv34-music; dump tv34-music
  # The section's own search: focus starts on its Search chip.
  key 23 3
  shot tv35-music-search; dump tv35-music-search
  if grep -qi "Search music" shots/tv35-music-search.xml 2>/dev/null; then echo "CHECK-M1 PASS: music search opened"; else echo "CHECK-M1: music search not confirmed (see dump)"; fi
  key 4 2
fi
if rail_to 5; then shot tv22-categories; dump tv22-categories; fi
if rail_to 9; then shot tv23-mylist; dump tv23-mylist; fi
if rail_to 12; then
  shot tv24-settings; dump tv24-settings
  for i in 1 2 3 4 5 6 7 8; do
    key 20 1
    dump step; lbl=$(focus_label shots/step.xml)
    echo "settings hunt $i focus: [$lbl]"
    if echo "$lbl" | grep -qi 'update'; then key 23 5; shot tv28-update; dump tv28-update; echo "update screen photographed"; break; fi
  done
fi
if rail_to 1; then shot tv29-home-final; dump tv29-home-final; fi

# --- Live hub scroll memory (owner, 2026-11-26) --------------------------
# Into the hub, down the Sports list and along a row - a place worth
# keeping - then out and back in: the return shot must show the list
# where it was left, not the top.
if rail_to 2; then
  sleep 3
  # The film section can leave a player error screen on top; the
  # scroll pair is worthless on it (v14 shot the error, not the hub).
  dump step
  if grep -qi "can not be played" shots/step.xml 2>/dev/null; then
    echo "error screen over hub - backing out and re-entering"
    key 4 2; sleep 2
    rail_to 2; sleep 3
  fi
  key 20 2; key 20 2; key 22 1; key 22 1; key 22 1
  shot tv42-scroll-left; dump tv42-scroll-left
  key 4 3
  if rail_to 2; then
    sleep 3
    shot tv43-scroll-returned; dump tv43-scroll-returned
  fi
fi

echo "tv walk v11 done"
ls -la shots
