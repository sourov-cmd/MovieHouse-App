#!/usr/bin/env bash
# TV app emulator walk (owner, 2026-11-24: he asked how the TV app turned
# out, with screenshots and a detailed report - the TV APK had been handed
# over with neither). The emu job builds only :app, so this walk builds
# the TV DEBUG APK itself, installs it on the booted emulator, signs in
# with the owner's emulator account (repo secrets, the mobile walk's own
# arrangement) and walks Welcome -> Login -> Home -> Categories ->
# Library -> Search -> Settings -> a title's Detail, screenshotting every
# stop. Hierarchy dumps land beside the shots so a missed tap is visible.
# It NEVER removes a device: if sign-in lands on the "Too many devices"
# stage, it screenshots that stage and stops there.
set -u
PKG=dev.sourovstore.moviehouse.tv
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
    if 'class="android.widget.EditText"' in tag or 'editable="true"' in tag:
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

echo "=== building TV debug APK ==="
gradle :tv:assembleDebug --stacktrace 2>&1 | tail -4
APK=tv/build/outputs/apk/debug/tv-debug.apk
ls -lh "$APK" || { echo "TV APK MISSING"; exit 1; }

echo "=== installing $APK ==="
adb install -r "$APK" || adb install -r -d "$APK"
adb shell am start -n "$PKG/.TvActivity"
sleep 9
shot tv_01_welcome; dump tv_01_welcome

# ---- Sign in (two stages, like the phone: e-mail -> Continue -> password
# ---- -> Sign in). The credentials are the owner's emulator account from
# ---- the repo secrets; they are never printed here.
if [ -n "${MH_EMU_EMAIL:-}" ] && [ -n "${MH_EMU_PASSWORD:-}" ]; then
  echo "emu login: signing in"
  tap_text "Get Started" || tap_text "Start" || tap_text "Sign in" || true
  sleep 3
  shot tv_02_login_email; dump tv_02_login_email
  tap_editable || true
  sleep 1
  adb shell input text "$MH_EMU_EMAIL"
  sleep 1
  tap_text "Continue" || true
  sleep 3
  shot tv_03_login_password; dump tv_03_login_password
  tap_editable || true
  sleep 1
  adb shell input text "$MH_EMU_PASSWORD"
  sleep 1
  tap_text "Sign in" || true
  sleep 7
  shot tv_04_after_login; dump tv_04_after_login
else
  echo "emu login: no credentials in this run; stopping at the login page"
fi

# If the account is at its device limit the app shows a "Too many devices"
# stage with the signed-in devices. Screenshot it and STOP - a device is
# never removed from a walk.
if adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1; then
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  if grep -qi "Too many devices" /tmp/dump.xml; then
    echo "DEVICE LIMIT STAGE REACHED - screenshotting and stopping"
    shot tv_05_device_limit; dump tv_05_device_limit
    adb logcat -d 2>/dev/null | grep -i "fatal\|AndroidRuntime" | tail -20 > shots/logcat.txt
    exit 0
  fi
fi

# ---- Home and its shelves
sleep 3
shot tv_05_home; dump tv_05_home
adb shell input keyevent 20; sleep 1   # DPAD_DOWN into the shelves
adb shell input keyevent 20; sleep 2
shot tv_06_home_shelves; dump tv_06_home_shelves

# ---- The side/top nav destinations, by their labels
for label in Categories Library Search "My List" Settings; do
  low=$(echo "$label" | tr 'A-Z ' 'a-z_')
  if tap_text "$label"; then
    sleep 4
    shot "tv_nav_$low"; dump "tv_nav_$low"
    adb shell input keyevent 4; sleep 2   # BACK to Home
  else
    echo "nav label not found on this screen: $label"
  fi
done

# ---- A title's detail page: focus a poster and open it
adb shell input keyevent 20; sleep 1
adb shell input keyevent 20; sleep 1
adb shell input keyevent 21; sleep 1   # DPAD_LEFT to the row start
adb shell input keyevent 23; sleep 5   # DPAD_CENTER opens the focused card
shot tv_07_detail; dump tv_07_detail

adb logcat -d 2>/dev/null | grep -i "fatal\|AndroidRuntime" | tail -20 > shots/logcat.txt
echo "=== TV walk done ==="
ls -la shots/
