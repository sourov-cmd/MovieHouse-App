#!/usr/bin/env bash
# Emulator drive for the MovieHouse app (run by .github/workflows/emulator-check.yml
# inside reactivecircus/android-emulator-runner, emulator already booted).
# Installs the staged APK, walks Home -> Live hub (Sports) -> Live TV (Pro/VIP)
# -> a TV channel player -> a sports match player, screenshotting every stop.
# Hierarchy dumps land next to the screenshots so a missed tap can be diagnosed
# and the coordinates/labels refined on the next run.
set -u
PKG=dev.sourovstore.moviehouse
mkdir -p shots

shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null; echo "shot: $1"; }
dump() { adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1; adb pull /sdcard/window_dump.xml "shots/$1.xml" >/dev/null 2>&1; }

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

tap_xy() { echo "tap_xy $1 $2"; adb shell input tap "$1" "$2"; }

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


# Tap the topmost sizeable clickable node that starts below y=$1
# (first card of a list / first cell of a grid).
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

# The emulator is x86_64 and the release APK is ARM-only, so the DEBUG APK
# goes in first (it carries every architecture). It runs as the .test package.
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

# Sign in when the run carries the owner's emulator credentials (repo
# secrets MH_EMU_EMAIL / MH_EMU_PASSWORD, given by him 2026-11-22 so the
# walk can finally pass the sign-in page — until now every walk stopped
# there and Home / Live were never verified in the emulator). The flow is
# the app's own: email first, Continue, then the password, then Sign in.
# Without the secrets this block is skipped and the walk behaves as before.
if [ -n "${MH_EMU_EMAIL:-}" ] && [ -n "${MH_EMU_PASSWORD:-}" ]; then
  echo "emu login: signing in"
  # A fresh install lands on the onboarding carousel first ("Get Started" /
  # a "Sign In" link at the top right) — the auth form is one tap behind it.
  # The first wired run typed into the carousel and only reached the form,
  # empty, at the very end; enter the form FIRST this time.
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
  shot 01a-login-filled; dump 01a-login-filled
  tap_text "Sign in" || true
  sleep 9
  shot 01b-after-login; dump 01b-after-login
fi
# Home's first-visit widget promo ("Keep MovieHouse one tap away") covers
# the screen right after sign-in and swallows the walk's taps; the run of
# 2026-11-22 21:0x lost its hub entry to it. Dismiss it before anything else.
tap_text "Not now" || true
sleep 1
shot 01-home; dump 01-home

# Reveal the Live rail under the hero, then go back up.
adb shell input swipe 540 1800 540 900 400; sleep 2
shot 02-home-scrolled; dump 02-home-scrolled
adb shell input swipe 540 900 540 1800 400; sleep 1

# Into the Live hub: label first, else the top-bar flipping badge (top right).
tap_text "See All" || tap_xy 1000 195 || tap_text "LIVE SPORTS"
sleep 5
shot 03-hub-sports; dump 03-hub-sports

# Live TV section: label first, else the hub's bottom-nav third icon.
tap_text "Live TV" || tap_xy 900 2290
sleep 5
shot 04-tv-pro; dump 04-tv-pro

# VIP tab.
tap_text "VIP Server" || tap_text "VIP" || true
sleep 4
shot 05-tv-vip; dump 05-tv-vip

# Back to Pro, open the first channel, watch the player settle.
tap_text "Pro Server" || tap_text "Pro" || true
sleep 3
tap_first_below 500 || tap_xy 180 800
sleep 8
shot 06-tv-player-early; dump 06-tv-player-early
sleep 15
shot 07-tv-player
adb shell input keyevent 4
sleep 2
shot 08-tv-grid-back; dump 08-tv-grid-back

# Sports section again (bottom-nav first icon), open the first match card.
tap_xy 180 2290 || true
sleep 4
shot 09-hub-sports-again; dump 09-hub-sports-again
tap_first_below 400 || true
sleep 8
shot 10-match-early; dump 10-match-early
sleep 15
shot 11-match-player
adb shell input keyevent 4
echo "drive done"
ls -lh shots/
