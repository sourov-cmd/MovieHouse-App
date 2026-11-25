#!/usr/bin/env bash
# TV emulator walk v3 (owner ordered 2026-11-25: fix the Live row on TV
# Home, then the FULL TV test — hero + Live hub + grid + player shots).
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

# Print the merged label (text + content-desc) of the node that holds
# focus in the dump file $1. Compose merges a clickable Surface's
# children into one node, so a focused card's label carries its texts.
focus_label() {
  python3 - "$1" <<'PY'
import re, sys
try:
    xml = open(sys.argv[1], encoding='utf-8', errors='replace').read()
except Exception:
    sys.exit(0)
for m in re.finditer(r'<node[^>]*>', xml):
    tag = m.group(0)
    if 'focused="true"' not in tag:
        continue
    t = re.search(r'text="([^"]*)"', tag)
    d = re.search(r'content-desc="([^"]*)"', tag)
    print(((t.group(1) if t else '') + ' ' + (d.group(1) if d else '')).strip())
    sys.exit(0)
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

# Wait for Home data: the hero's Play button (text "Play") appears only
# when the billboard/shelf cards have actually arrived — in runs 5-6 the
# walk rushed on and shot an empty Home. Up to ~90 s.
if wait_text '"Play"' 18; then echo "hero data arrived"; else echo "hero data did NOT arrive in 90s — continuing anyway"; fi
shot tv06-home-hero; dump tv06-home-hero

# --- Down to the Live shelf ---------------------------------------------
# Shelf order on Home: Platforms, then the Live shelf (the fix under
# test). Focus starts on the hero's Play (or on Platforms when there is
# no hero). Step DOWN, reading the focused label after each step, until
# it looks like a Live card; at most 4 steps.
on_live=0
for i in 1 2 3 4; do
  key 20 1
  dump step
  lbl=$(focus_label shots/step.xml)
  echo "after DOWN $i focus: [$lbl]"
  if echo "$lbl" | grep -qE 'Live|LIVE| vs '; then on_live=1; echo "on the Live shelf (step $i)"; break; fi
done
shot tv07-live-rail; dump tv07-live-rail
if [ "$on_live" != 1 ]; then echo "WARNING: Live shelf focus not confirmed — opening anyway from here"; fi
key 23 6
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
key 23 18
shot tv10-tv-player; dump tv10-tv-player
sleep 10
shot tv11-tv-player-late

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
sleep 8
shot tv15-match-player-late

echo "tv walk v3 done"
ls -la shots
