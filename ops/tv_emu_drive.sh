#!/usr/bin/env bash
# TV emulator walk (owner asked 2026-11-25: TV app screenshots from the
# Homepage onward — until now only the phone app was ever walked).
# Runs inside reactivecircus/android-emulator-runner on an AVD.
# The TV UI is remote-driven, so this walk is DPAD keyevents, not taps:
#   UP 19  DOWN 20  LEFT 21  RIGHT 22  CENTER 23  BACK 4
# A screenshot lands after every step, so a focus miss is visible in the
# published shots instead of silently producing a wrong "pass".
# Login uses the same repo secrets as the phone walk (MH_EMU_EMAIL /
# MH_EMU_PASSWORD) — the TV app gates everything behind sign-in
# (Welcome -> Login -> Main), exactly like a real TV on first boot.
#
# LOGIN STAGES (learned the hard way, run 45580052695): the TV login opens
# on the PHONE-LINK stage (QR code + link code), NOT on the e-mail form —
# "Use e-mail and password" is one tap behind it. The first version of this
# script typed the e-mail blind into the phone stage (nowhere), then typed
# the PASSWORD into the e-mail field, and every later shot was the same
# stuck e-mail screen ("Enter your e-mail address."). So: switch stages
# FIRST with a tap on the button, then type each credential into its own
# field, and check the post-login dump for the login screen still showing.
set -u
mkdir -p shots

shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null; echo "shot: $1"; }
dump() { adb shell uiautomator dump /sdcard/dump.xml >/dev/null 2>&1; adb exec-out cat /sdcard/dump.xml > "shots/$1.xml" 2>/dev/null || true; }
key() { adb shell input keyevent "$1"; sleep "${2:-1}"; }

# Tap the centre of the first node whose text or content-desc contains $1
# (case-insensitive). Returns 1 when nothing matches.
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
for m in re.finditer(r'<node[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag)
    d = re.search(r'content-desc="([^"]*)"', tag)
    label = ((t.group(1) if t else '') + ' ' + (d.group(1) if d else '')).strip()
    if want and want in label.lower():
        b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
        if b:
            print((int(b.group(1)) + int(b.group(3))) // 2, (int(b.group(2)) + int(b.group(4))) // 2)
            sys.exit(0)
sys.exit(1)
PY
) || return 1
  echo "tap_text '$1' -> $pt"
  adb shell input tap $pt
  return 0
}

# Tap the centre of the first editable (text field) node on screen.
tap_editable() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  local pt
  pt=$(python3 - <<'PY'
import re, sys
try:
    xml = open('/tmp/dump.xml', encoding='utf-8', errors='replace').read()
except Exception:
    sys.exit(1)
for m in re.finditer(r'<node[^>]*>', xml):
    tag = m.group(0)
    if 'EditText' not in tag:
        continue
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if b:
        print((int(b.group(1)) + int(b.group(3))) // 2, (int(b.group(2)) + int(b.group(4))) // 2)
        sys.exit(0)
sys.exit(1)
PY
) || return 1
  echo "tap_editable -> $pt"
  adb shell input tap $pt
  return 0
}

APK=$(ls tv/build/outputs/apk/debug/tv-debug.apk 2>/dev/null || ls app/build/outputs/apk/debug/app-debug.apk 2>/dev/null)
PKG=dev.sourovstore.moviehouse.tv.test
echo "installing: $APK (package $PKG)"
adb install -r "$APK" || adb install -r -d "$APK"
adb shell am start -n "$PKG/dev.sourovstore.moviehouse.tv.TvActivity"
sleep 14
shot tv01-welcome; dump tv01-welcome

# Welcome -> Start (auto-focused) -> PHONE-LINK stage. The "Use e-mail and
# password" button auto-focuses there (LoginScreen: LaunchedEffect focuses
# emailFr on the PHONE stage), so DPAD CENTER switches to the e-mail form.
# TAPS DO NOT ACTIVATE on this TV-shaped AVD (TV profiles have no touch
# screen): run 4's tap only moved focus, the stage switch lagged one step
# behind, and the password landed in the e-mail field. So: DPAD only, and
# verify each stage in the hierarchy dump BEFORE typing anything.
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
  # Stage EMAIL: the field auto-focuses (LaunchedEffect on stage change,
  # keyboard opens). Type, then DOWN moves to Continue
  # (the screen wires fieldFocus.down = submitFocus).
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
  # Stage PASSWORD: same shape — type, DOWN, CENTER on "Sign in".
  adb shell input text "$MH_EMU_PASSWORD"
  sleep 1
  key 20 1
  key 23 10
else
  echo "tv emu login: no secrets in this run, stopping at the login screen"
fi

# After sign-in the app shows a "What's new" screen with one button,
# "Start watching" — it must be CENTER-pressed to reach Home. Run 5
# skipped this: its DOWN did nothing on that screen, so the CENTER meant
# for LIVE dismissed the whatsnew instead and every later step landed one
# screen behind (Home instead of the Live hub, a Library page instead of
# the TV grid). Dismiss it first, then drive.
shot tv05-home; dump tv05-home
if grep -qi "Sign in to MovieHouse" shots/tv05-home.xml 2>/dev/null; then echo "WARNING: still on the login screen after sign-in"; fi
key 23 3
shot tv06-home-rail; dump tv06-home-rail

# To the nav rail, then LIVE (second entry, right under HOME), then in.
key 21 1; key 21 1; key 21 1
key 20 1
shot tv07-nav-live; dump tv07-nav-live
key 23 6
shot tv08-live-sports; dump tv08-live-sports

# Hub: up to the chip row, RIGHT to the TV chip, in.
key 19 1; key 19 1; key 22 1
shot tv09-tv-chip
key 23 6
shot tv10-live-tv-pro; dump tv10-live-tv-pro

# Down past the source/category chips into the channel grid, open the
# first channel, let it settle, shoot the player twice.
key 20 1; key 20 1
shot tv11-grid-focus
key 23 18
shot tv12-tv-player; dump tv12-tv-player
sleep 10
shot tv13-tv-player-late

# Back to the hub, over to the Sports chip, into the first event's own
# channel panel, and play its first channel.
key 4 4
key 19 1; key 19 1; key 21 1; key 23 6
shot tv14-sports-again; dump tv14-sports-again
key 20 1; key 20 1; key 23 4
shot tv15-event-channels; dump tv15-event-channels
key 23 18
shot tv16-match-player
sleep 8
shot tv17-match-player-late

echo "tv walk done"
ls -la shots
