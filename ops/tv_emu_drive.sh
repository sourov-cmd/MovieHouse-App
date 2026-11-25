#!/usr/bin/env bash
# TV emulator walk v5 (owner, 2026-11-25 evening: fix the three TV Live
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

# Home settles — and the hero gets its timed test (owner's hypothesis,
# 2026-11-25 22:51: maybe the billboard only loads SLOWLY here). Sit on
# Home without touching the remote and shoot at ~10 s, 60 s, 120 s,
# 180 s and 240 s, logging each time whether the hero's Play button
# has appeared in the dump. If it ever arrives, the shots show when.
shot tv06a-hero-10s; dump tv06a-hero-10s
grep -qi '"Play"\|text="Play"' shots/tv06a-hero-10s.xml 2>/dev/null && echo "HERO: Play present at 10s" || echo "HERO: no Play at 10s"
sleep 50
shot tv06b-hero-60s; dump tv06b-hero-60s
grep -qi 'text="Play"' shots/tv06b-hero-60s.xml 2>/dev/null && echo "HERO: Play present at 60s" || echo "HERO: no Play at 60s"
sleep 60
shot tv06c-hero-120s; dump tv06c-hero-120s
grep -qi 'text="Play"' shots/tv06c-hero-120s.xml 2>/dev/null && echo "HERO: Play present at 120s" || echo "HERO: no Play at 120s"
sleep 60
shot tv06d-hero-180s; dump tv06d-hero-180s
grep -qi 'text="Play"' shots/tv06d-hero-180s.xml 2>/dev/null && echo "HERO: Play present at 180s" || echo "HERO: no Play at 180s"
sleep 60
shot tv06-home-hero; dump tv06-home-hero
grep -qi 'text="Play"' shots/tv06-home-hero.xml 2>/dev/null && echo "HERO: Play present at 240s" || echo "HERO: no Play at 240s"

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
key 23 6
# Controls-visible shot first (owner: show the player WITH its controls),
# while the control bar is still up and the channel is resolving/starting.
shot tv10-tv-player-controls; dump tv10-tv-player-controls
sleep 12
shot tv11-tv-player-late
sleep 15
# Late shot: the picture must be playing with NO spinner over it (the
# first-frame gate fix) and the controls gone.
shot tv11b-tv-player-playing; dump tv11b-tv-player-playing
# CENTER pauses and brings the controls back — the paused control bar.
key 23 3
shot tv11c-tv-player-paused; dump tv11c-tv-player-paused
key 23 2

# --- Back to the hub, Sports tab, first event ---------------------------
key 4 4
for i in 1 2 3 4; do
  dump step
  lbl=$(focus_label shots/step.xml)
  echo "sports hunt $i focus: [$lbl]"
  case "$lbl" in
    Sports) key 23 3; break ;;
    TV) key 21 1; key 23 3; break ;;
    *) key 19 1 ;;
  esac
done
if wait_text 'Live now|Upcoming|Highlights' 6; then echo "Sports tab reached"; else echo "WARNING: Sports tab not confirmed"; fi
shot tv12-sports; dump tv12-sports

key 20 1
dump step; echo "event focus: [$(focus_label shots/step.xml)]"
key 23 4
if wait_text 'Pick a channel' 4; then echo "channel panel reached"; else echo "WARNING: channel panel not seen"; fi
shot tv13-event-channels; dump tv13-event-channels
key 23 18
shot tv14-match-player; dump tv14-match-player
# MENU opens the in-player channel dial — its focused row must be
# readable too, then BACK closes it.
key 82 3
shot tv14b-match-dial; dump tv14b-match-dial
key 4 2
sleep 10
shot tv15-match-player-late

echo "tv walk v5 done"
ls -la shots
