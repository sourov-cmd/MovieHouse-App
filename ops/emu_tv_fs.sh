#!/usr/bin/env bash
# TV fullscreen-exit hunt (owner's phone, 1.2.63 + 1.2.64): leaving fullscreen
# on Live TV crashes his RELEASE build; Sports does not. The standard walk's
# fullscreen tap kept missing its button, so the exit was never exercised in
# the emulator. This walk enters fullscreen by trying candidate points and
# CHECKING the display actually turned landscape (screenshot width > height)
# before it dares the exit, then tries both exits: the phone Back key and,
# on a second entry, the player's own back arrow. Any death leaves its
# FATAL EXCEPTION stack in shots/.
set -u
PKG=dev.sourovstore.moviehouse
mkdir -p shots

shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null; echo "shot: $1"; }
dump() { adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1; adb pull /sdcard/window_dump.xml "shots/$1.xml" >/dev/null 2>&1; }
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
tap_first_below() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  local pt
  pt=$(python3 - "$1" <<'PY'
import re, sys
ymin = int(sys.argv[1])
xml = open('/tmp/dump.xml', encoding='utf-8', errors='replace').read()
best = None
for m in re.finditer(r'<node[^>]*>', xml):
    tag = m.group(0)
    if 'clickable="true"' not in tag:
        continue
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b:
        continue
    x1, y1, x2, y2 = map(int, b.groups())
    if y1 < ymin or x2 - x1 < 60 or y2 - y1 < 60:
        continue
    if best is None or y1 < best[2]:
        best = ((x1 + x2) // 2, (y1 + y2) // 2, y1)
if best is None:
    sys.exit(1)
print(best[0], best[1])
PY
) || return 1
  echo "tap_first_below $1 -> $pt"
  adb shell input tap $pt
  return 0
}
alive() { adb shell pidof "$PKG" >/dev/null 2>&1; }
crashdump() { adb logcat -d 2>/dev/null | grep -A 45 "FATAL EXCEPTION" | tail -160 > "shots/$1.txt"; echo "crashdump: $1"; }
landscape() {
  adb exec-out screencap -p > /tmp/fs-check.png 2>/dev/null
  python3 - <<'PY'
import struct, sys
try:
    d = open('/tmp/fs-check.png', 'rb').read()
    w, h = struct.unpack('>II', d[16:24])
    sys.exit(0 if w > h else 1)
except Exception:
    sys.exit(1)
PY
}

APK=$(ls out/MovieHouse-debug.apk 2>/dev/null || ls app/build/outputs/apk/debug/app-debug.apk 2>/dev/null || ls out/MovieHouse-release.apk 2>/dev/null || ls app/build/outputs/apk/release/app-release.apk)
case "$APK" in
  *debug*) PKG=dev.sourovstore.moviehouse.test ;;
  *) PKG=dev.sourovstore.moviehouse ;;
esac
echo "installing: $APK (package $PKG)"
adb install -r "$APK" || adb install -r -d "$APK"
adb shell input keyevent 82
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 12
tap_text "Don't allow" || tap_text "Not now" || tap_text "Skip" || true
sleep 2

if [ -n "${MH_EMU_EMAIL:-}" ] && [ -n "${MH_EMU_PASSWORD:-}" ]; then
  echo "emu login: signing in"
  tap_text "Get Started" || tap_text "Sign In" || true
  sleep 3
  tap_text "Email address" || tap_editable || true
  sleep 1
  adb shell input text "$MH_EMU_EMAIL"
  adb shell input keyevent 111
  sleep 1
  tap_text "Continue" || true
  sleep 5
  tap_text "Password" || tap_editable || true
  sleep 1
  adb shell input text "$MH_EMU_PASSWORD"
  adb shell input keyevent 111
  sleep 1
  tap_text "Sign in" || true
  sleep 9
fi
tap_text "Not now" || true
sleep 1
shot t0-home

# Into the Live hub, then the TV section, then the first Pro channel.
adb shell input swipe 540 1800 540 900 400; sleep 2
adb shell input swipe 540 900 540 1800 400; sleep 1
tap_text "See All" || adb shell input tap 1000 195 || tap_text "LIVE SPORTS"
sleep 5
tap_text "Live TV" || adb shell input tap 900 2290
sleep 5
shot t1-tv-grid; dump t1-tv-grid
tap_first_below 850 || adb shell input tap 180 1000
sleep 10
shot t2-player; dump t2-player
sleep 12
shot t3-player-settled

# Dismiss the first-visit coach if it is up (a tap on the picture wakes the
# controls either way; the coach eats taps until it is done or dismissed).
adb shell input tap 540 300; sleep 1
shot t4-controls; dump t4-controls

enter_fullscreen() {
  # The fullscreen button is the LAST button of the centred bottom row,
  # just above the timer bar at the picture's lower edge. Try candidates,
  # waking the controls before each, until the display truly turns.
  for pt in "920 640" "950 665" "900 615" "985 645" "875 690"; do
    adb shell input tap 540 300; sleep 1
    adb shell input tap $pt; sleep 3
    if landscape; then echo "fullscreen reached via $pt"; return 0; fi
  done
  echo "FULLSCREEN NEVER REACHED"
  return 1
}

# ---- exit path 1: phone Back from fullscreen ----
if enter_fullscreen; then
  shot t5-fullscreen
  adb shell input keyevent 4; sleep 3
  shot t6-after-back-key
  alive || crashdump t6-crash
  if landscape; then echo "STILL LANDSCAPE AFTER BACK"; else echo "portrait again after Back"; fi
else
  shot t5-no-fullscreen
fi
adb logcat -d -s MHPERF 2>/dev/null | tail -40 > shots/t6-perf.txt

# ---- exit path 2: the player's own back arrow from fullscreen ----
if enter_fullscreen; then
  shot t7-fullscreen-again
  # Wake controls, then the back arrow at the top-left of the landscape stage.
  adb shell input tap 1200 300; sleep 1
  shot t8-fs-controls; dump t8-fs-controls
  adb shell input tap 105 105; sleep 3
  shot t9-after-arrow
  alive || crashdump t9-crash
  if landscape; then echo "STILL LANDSCAPE AFTER ARROW"; else echo "portrait again after arrow"; fi
else
  shot t7-no-fullscreen
fi

adb logcat -d 2>/dev/null | tail -400 > shots/logcat-tail.txt
echo "tv fs drive done"
ls -lh shots/
