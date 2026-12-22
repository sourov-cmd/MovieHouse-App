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

shot() {
  adb exec-out screencap -p > "shots/$1.png" 2>/dev/null
  # 0-byte shots kept appearing (00-*, 01d2, 01e0, 01e6 on b54a9b19)
  # even with four exec-out tries. Retry exec-out twice, then fall
  # back to screencap-to-file + pull - a different transport path.
  local i
  for i in 1 2; do
    [ -s "shots/$1.png" ] && break
    sleep $i; adb exec-out screencap -p > "shots/$1.png" 2>/dev/null
  done
  if [ ! -s "shots/$1.png" ]; then
    adb shell screencap -p /sdcard/shot_tmp.png >/dev/null 2>&1
    adb pull /sdcard/shot_tmp.png "shots/$1.png" >/dev/null 2>&1
  fi
  echo "shot: $1 ($(stat -c%s "shots/$1.png" 2>/dev/null || echo 0) bytes)"
}
dump() { adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1; adb pull /sdcard/window_dump.xml "shots/$1.xml" >/dev/null 2>&1; }

# Is OUR package the one in front? (2026-12-19 fix: the walk used to launch
# with monkey, never verify, then blindly type the emulator credentials and
# fixed-coordinate taps into whatever was focused - the launcher Google
# search box and WebView Browser Tester shots proved it. Nothing is typed
# or fixed-tapped now unless this passes.)
infront() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/front.xml >/dev/null 2>&1
  grep -q "package=\"$PKG\"" /tmp/front.xml
}
# Does the current dump carry this exact text?
has_text() { grep -q "text=\"$1\"" /tmp/front.xml 2>/dev/null; }
# Is a keyboard up in the current dump? A Back meant to
# hide it exits the app when none is showing (e12fda7c
# walk: login Backs left for the launcher, tour lost).
keyboard_up() { grep -q "inputmethod" /tmp/front.xml 2>/dev/null; }
# Start MainActivity by name and verify we are in front, retrying.
launch_app() {
  local i
  for i in 1 2 3; do
    adb shell am start -n "$PKG/dev.sourovstore.moviehouse.MainActivity" >/dev/null 2>&1
    sleep 6
    if infront; then echo "launch: app in front (try $i)"; return 0; fi
    echo "launch: app NOT in front (try $i)"
    adb shell input keyevent 4; sleep 1
  done
  return 1
}

# Tap the centre of the first node whose text or content-desc contains $1
# (case-insensitive). Returns 1 when nothing matches.
tap_text() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  case "$1" in
    "Don't allow"|"DON'T ALLOW"|"Install"|"Allow from this source"|"GOT IT") ;;
    *) grep -q "package=\"$PKG\"" /tmp/dump.xml || { echo "tap_text '$1' SKIPPED - app not in front"; return 1; } ;;
  esac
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
# instead of the Install button - TV walk v18 photo-proved it.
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

tap_xy() {
  if infront; then echo "tap_xy $1 $2"; adb shell input tap "$1" "$2";
  else echo "tap_xy $1 $2 SKIPPED - app not in front"; return 1; fi
}

# Tap a tile whose LABEL text sits BELOW it (the mode picker's tiles: the
# clickable tile is above its name label, so tapping the label's centre
# hits dead background - proven by run 48494166898, whose 01c/01d shots
# never left the picker). Finds the node with exact text $1 and taps at
# its centre-x, a tile-height above its top edge.
tap_tile_above() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  grep -q "package=\"$PKG\"" /tmp/dump.xml || { echo "tap_tile_above '$1' SKIPPED - app not in front"; return 1; }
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
    if not t or t.group(1).strip().lower() != want:
        continue
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b:
        continue
    x1, y1, x2, y2 = (int(b.group(i)) for i in range(1, 5))
    # The tile is about as tall as ~7 label heights; tap well inside it.
    print((x1 + x2) // 2, y1 - (y2 - y1) * 5)
    sys.exit(0)
sys.exit(1)
PY
) || return 1
  echo "tap_tile_above '$1' -> $pt"
  adb shell input tap $pt
  return 0
}


# Tap the LOWEST node whose text or content-desc is exactly $1. The bottom
# navigation's labels repeat words the feed also carries ("Shorts" is a Home
# chip as well as a tab), and tap_text keeps the first exact match - the
# chip, near the top. The tab is the lowest exact match on screen.
tap_bottom_text() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  grep -q "package=\"$PKG\"" /tmp/dump.xml || { echo "tap_bottom_text '$1' SKIPPED - app not in front"; return 1; }
  local pt
  pt=$(python3 - "$1" <<'PYEOF'
import re, sys
try:
    xml = open('/tmp/dump.xml', encoding='utf-8', errors='replace').read()
except Exception:
    sys.exit(1)
want = sys.argv[1].lower()
best = None
for m in re.finditer(r'<node[^>]*>', xml):
    tag = m.group(0)
    t = re.search(r'text="([^"]*)"', tag)
    d = re.search(r'content-desc="([^"]*)"', tag)
    labels = [(t.group(1) if t else ''), (d.group(1) if d else '')]
    if want not in [x.strip().lower() for x in labels]:
        continue
    b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', tag)
    if not b:
        continue
    x1, y1, x2, y2 = map(int, b.groups())
    if best is None or y1 > best[2]:
        best = ((x1 + x2) // 2, (y1 + y2) // 2, y1)
if best:
    print(best[0], best[1])
    sys.exit(0)
sys.exit(1)
PYEOF
) || return 1
  echo "tap_bottom_text '$1' -> $pt"
  adb shell input tap $pt
  return 0
}

# Tap the centre of the first editable (text field) node on screen.
tap_editable() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  grep -q "package=\"$PKG\"" /tmp/dump.xml || { echo "tap_editable SKIPPED - app not in front"; return 1; }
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
  grep -q "package=\"$PKG\"" /tmp/dump.xml || { echo "tap_first_below $1 SKIPPED - app not in front"; return 1; }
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
adb install -r "$APK" || adb install -r -d "$APK" || echo "INSTALL-FAILED: $APK did not install"
# Local queue sheet proof (round 304): seed three real songs so Local
# media has files, Play all fills the queue, and the Queue button
# opens the UP NEXT sheet. Walk-only seeds on the emulator.
python3 - <<'PYEOF'
import math, struct, wave
for name, freq in [("mh-seed-one", 440), ("mh-seed-two", 554), ("mh-seed-three", 659)]:
    w = wave.open("/tmp/" + name + ".wav", "wb")
    w.setnchannels(1); w.setsampwidth(2); w.setframerate(8000)
    frames = b"".join(struct.pack("<h", int(6000 * math.sin(2 * math.pi * freq * i / 8000))) for i in range(8000 * 30))
    w.writeframes(frames); w.close()
PYEOF
adb shell mkdir -p /sdcard/Music
for f in mh-seed-one mh-seed-two mh-seed-three; do
  adb push "/tmp/$f.wav" "/sdcard/Music/$f.wav" >/dev/null 2>&1 || echo "seed push failed: $f"
  adb shell am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d "file:///sdcard/Music/$f.wav" >/dev/null 2>&1 || true
done
adb shell pm grant "$PKG" android.permission.READ_MEDIA_AUDIO 2>/dev/null || true
adb shell pm grant "$PKG" android.permission.READ_MEDIA_VIDEO 2>/dev/null || true
sleep 3
adb shell input keyevent 82
sleep 1
shot 00-before-launch; dump 00-before-launch
if launch_app; then APP_FRONT=1; else APP_FRONT=0; echo "WALK-ABORT: app never came to front; no typing, no fixed taps"; fi
sleep 6
shot 00-launched; dump 00-launched
if [ "$APP_FRONT" = "1" ] && infront; then
  tap_text "Don't allow" || tap_text "Not now" || tap_text "Skip" || true
fi
sleep 2

# Sign in when the run carries the owner's emulator credentials (repo
# secrets MH_EMU_EMAIL / MH_EMU_PASSWORD, given by him 2026-11-22 so the
# walk can finally pass the sign-in page — until now every walk stopped
# there and Home / Live were never verified in the emulator). The flow is
# the app's own: email first, Continue, then the password, then Sign in.
# Without the secrets this block is skipped and the walk behaves as before.
if [ "$APP_FRONT" = "1" ] && [ -n "${MH_EMU_EMAIL:-}" ] && [ -n "${MH_EMU_PASSWORD:-}" ]; then
  echo "emu login: signing in"
  infront || launch_app || true
  # A fresh install lands on the onboarding carousel first ("Get Started" /
  # a "Sign In" link at the top right) — the auth form is one tap behind it.
  # The first wired run typed into the carousel and only reached the form,
  # empty, at the very end; enter the form FIRST this time.
  tap_text "Get Started" || tap_text "Sign In" || true
  sleep 3
  tap_text "Email address" || tap_editable || true
  sleep 1
  if infront; then adb shell input text "$MH_EMU_EMAIL"; else echo "login: NOT typing email - app not in front"; fi
  # Hide the keyboard first: it covers the Continue button, and a tap
  # through it lands on keys instead (a544d74f shots: the walk never left
  # the email page and the password was typed into the email field).
  # Then verify the password page really stands before typing anything
  # more; retry Continue, and never type the password into the email page.
  if infront && keyboard_up; then adb shell input keyevent 4; fi
  sleep 1
  LOGIN_PAGE=0
  for i in 1 2 3; do
    tap_text "Continue" || true
    sleep 5
    if infront && has_text "Forgot your password?"; then LOGIN_PAGE=1; break; fi
    echo "login: password page not reached yet (try $i)"
    if infront; then
      if keyboard_up; then adb shell input keyevent 4; fi
    else
      echo "login: app not in front - relaunching, no Back"
      launch_app || true
    fi
    sleep 1
  done
  # The password field FIRST by its editable node: tap_text "Password"
  # substring-matches the clickable "Forgot your password?" link and taps
  # that instead, which emails a reset code and strands the walk on the
  # code page (proven by the 2026-12-10 runs' 01a/01b shots and dumps).
  if [ "$LOGIN_PAGE" = "1" ]; then
    tap_editable || tap_text "Password" || true
    sleep 1
    if infront; then adb shell input text "$MH_EMU_PASSWORD"; else echo "login: NOT typing password - app not in front"; fi
  else
    echo "login: ABORT password typing - still on the email page"
  fi
  adb shell input keyevent 4
  sleep 1
  shot 01a-login-filled; dump 01a-login-filled
  tap_text "Sign in" || true
  sleep 9
  shot 01b-after-login; dump 01b-after-login
  # My Space front-door detour (2026-12-10): 01b IS the door on the new
  # build (MovieHouse + MH Tube tiles on the animated backdrop). Step into
  # MH Tube for its intro and home feed, Back to the door, then MovieHouse
  # raises the profiles; entering Main plays the profile intro in full and
  # lands in the shell, so the rest of the walk runs exactly as before.
  infront && has_text "MH Tube" && echo "door: MH Tube label verified" || echo "door: MH Tube label NOT verified"
  if infront; then tap_tile_above "MH Tube" || true; else echo "door: skipped MH Tube tap - app not in front"; fi
  sleep 1
  shot 01c-mhtube-intro; dump 01c-mhtube-intro
  sleep 6
  shot 01d-mhtube-home; dump 01d-mhtube-home
  # Flow parity shots (owner, 2026-12-11): skip onboarding if it shows,
  # open the first video, and capture the small player with controls,
  # fullscreen with controls, and fullscreen with controls hidden.
  tap_text "Skip" || true
  sleep 4
  shot 01d2-mhtube-home; dump 01d2-mhtube-home
  if infront; then tap_xy 540 700; else echo "watch: skipped video tap - app not in front"; fi
  # 28s, not 8: the whole ladder plus BotGuard minting can
  # still be walking at 8s (5bdbc077 watch shot is a bare
  # spinner), which proves neither playback nor refusal.
  sleep 28
  shot 01d3-mhtube-watch; dump 01d3-mhtube-watch
  adb logcat -d -s MHDIAG > shots/01d3b-mhtube-diag.txt 2>/dev/null || true
  if infront; then tap_xy 540 350; fi
  sleep 1
  shot 01d4-mhtube-small-controls; dump 01d4-mhtube-small-controls
  tap_text "Fullscreen" || true
  sleep 3
  # The system "Viewing full screen" card covers the centre on a fresh
  # install and swallows Back (7b1530d5 shots: every later shot identical,
  # tour skipped). Dismiss it first, then wake the controls.
  tap_text "GOT IT" || true
  sleep 1
  if infront; then tap_xy 1200 540; fi
  sleep 1
  shot 01d5-mhtube-fullscreen-controls; dump 01d5-mhtube-fullscreen-controls
  sleep 6
  shot 01d6-mhtube-fullscreen-clean; dump 01d6-mhtube-fullscreen-clean
  # Back out of fullscreen, then off the watch page onto the shell.
  adb shell input keyevent 4
  sleep 2
  tap_text "GOT IT" || true
  dump 01e0-mhtube-shell-return
  if grep -q 'text="Subs"' shots/01e0-mhtube-shell-return.xml 2>/dev/null && grep -q 'text="Library"' shots/01e0-mhtube-shell-return.xml 2>/dev/null; then
    echo "tour: first Back already on the shell"
  elif grep -q 'text="Choose your world"' shots/01e0-mhtube-shell-return.xml 2>/dev/null; then
    echo "tour: Back left MH Tube for the door - re-entering"
    tap_tile_above "MH Tube" || true
    sleep 7
    tap_text "Skip" || true
    sleep 3
  else
    adb shell input keyevent 4
    sleep 3
  fi
  shot 01e0-mhtube-shell-return; dump 01e0-mhtube-shell-return
  # Night-screens tour (2026-12-11): the tabs and pages built after the
  # last screenshot proof - Shorts, Music, Recognize music (entry only;
  # listening itself is never tapped, so no microphone permission sheet),
  # Subscriptions, Library, back Home, then Settings and its Playback
  # sub-page. Guarded on the shell actually being in front (its tab labels
  # in the dump): if the watch page never opened or Back went elsewhere,
  # the tour is skipped and the old single Back to the door still runs, so
  # the rest of the walk is never stranded inside MH Tube.
  # The bar labels the tab "Subs" (Flow parity, 2026-12-11); Library beside
  # it keeps the guard from matching a stray "Subs" in feed text.
  if grep -q 'text="Subs"' shots/01e0-mhtube-shell-return.xml 2>/dev/null && grep -q 'text="Library"' shots/01e0-mhtube-shell-return.xml 2>/dev/null; then
    tap_bottom_text "Shorts" || true
    # 16s, not 6, for the same ladder-settling reason.
    sleep 16
    shot 01e1-mhtube-shorts; dump 01e1-mhtube-shorts
    adb logcat -d -s MHDIAG > shots/01e1b-mhtube-diag.txt 2>/dev/null || true
    tap_bottom_text "Music" || true
    sleep 8
    shot 01e2-mhtube-music; dump 01e2-mhtube-music
    adb logcat -d -s MHDIAG > shots/01e2b-mhtube-diag.txt 2>/dev/null || true
    tap_text "Recognize music" || true
    sleep 3
    shot 01e3-mhtube-recognition; dump 01e3-mhtube-recognition
    # Back only if recognition really opened ("Tap to listen" is its own
    # line): if the mic tap missed we are still on the Music tab, where a
    # Back would throw the tour to the Home tab for no reason.
    if grep -q 'text="Tap to listen"' shots/01e3-mhtube-recognition.xml 2>/dev/null; then
      adb shell input keyevent 4
      sleep 2
    fi
    tap_bottom_text "Subs" || true
    sleep 6
    shot 01e4-mhtube-subscriptions; dump 01e4-mhtube-subscriptions
    tap_bottom_text "Library" || true
    sleep 4
    shot 01e5-mhtube-library; dump 01e5-mhtube-library
    # Local media + queue sheet (round 304, seeded songs above).
    # Local media row sits under Settings & Data, below the fold on
    # an empty library: scroll until it appears, open it, Play all
    # (queue = the other two), tap the Queue button, photograph
    # the UP NEXT sheet only when its title proves it.
    for i in 1 2 3 4 5 6; do
      if tap_text "Local media"; then break; fi
      adb shell input swipe 540 1600 540 900 400; sleep 1
    done
    sleep 4
    shot 01e5a-mhtube-local-media; dump 01e5a-mhtube-local-media
    if grep -q 'text="Play all"' shots/01e5a-mhtube-local-media.xml 2>/dev/null || grep -q 'content-desc="Play all"' shots/01e5a-mhtube-local-media.xml 2>/dev/null; then
      tap_text "Play all" || true
      sleep 3
      # Play all leaves a mini player; Queue is a tab in the expanded
      # audio player (round 305). Tap the playing title to expand.
      tap_text "mh-seed-three" || tap_text "mh-seed-one" || true
      sleep 3
      tap_text "Queue" || true
      sleep 2
      dump 01e5b-mhtube-local-queue
      if grep -q 'text="Lyrics"' shots/01e5b-mhtube-local-queue.xml 2>/dev/null && grep -q 'text="Queue"' shots/01e5b-mhtube-local-queue.xml 2>/dev/null && grep -q 'mh-seed-' shots/01e5b-mhtube-local-queue.xml 2>/dev/null; then
        shot 01e5b-mhtube-local-queue; dump 01e5b-mhtube-local-queue
        echo "tour: local queue sheet photographed"
        adb shell input keyevent 4; sleep 2
      else
        echo "tour: local queue sheet NOT reached"
      fi
    else
      echo "tour: local media Play all NOT found (seeds or permission)"
    fi
    # Back to Library, then the shell tabs must stand again.
    for i in 1 2 3; do
      dump 01e5c-after-local-back
      if grep -q 'text="Subs"' shots/01e5c-after-local-back.xml 2>/dev/null && grep -q 'text="Library"' shots/01e5c-after-local-back.xml 2>/dev/null; then break; fi
      adb shell input keyevent 4; sleep 2
    done
    tap_bottom_text "Home" || true
    sleep 4
    shot 01e6-mhtube-home-again; dump 01e6-mhtube-home-again
    # Search screen (2026-12-19: never photographed before). The header
    # search mark carries a Search description; tap it only in front.
    if infront; then tap_text "Search" || true; fi
    sleep 3
    shot 01e6b-mhtube-search; dump 01e6b-mhtube-search
    # Search stands alone (no shell bars), so its dump has a Back mark
    # and NO "Subs" tab. The placeholder words never reach the dump
    # (a971b178: grep 'Search videos' failed, no Back ran, and the
    # Settings shots repeated Search). Back until the shell tabs are
    # back in the dump: first Back hides the keyboard, next closes
    # Search. At most three, so a missed Search tap cannot strand us.
    if ! grep -q 'text="Subs"' shots/01e6b-mhtube-search.xml 2>/dev/null; then
      for i in 1 2 3; do
        adb shell input keyevent 4; sleep 2
        dump 01e6c-after-search-back
        if grep -q 'text="Subs"' shots/01e6c-after-search-back.xml 2>/dev/null; then
          echo "tour: back on shell after $i Back(s) from Search"
          break
        fi
        echo "tour: still off shell after $i Back(s) from Search"
      done
    fi
    tap_text "Settings" || true
    sleep 3
    # The index retains its scroll; photograph it from the top so
    # the pair shows the same part Flow's shot shows.
    adb shell input swipe 540 700 540 1900 400; sleep 1
    adb shell input swipe 540 700 540 1900 400; sleep 1
    shot 01e7-mhtube-settings; dump 01e7-mhtube-settings
    # Settings sub-pages (round 282): Playback/Backup/Network/Wellbeing/
    # Security rows all sit below the fold on the index (a07bf63a: the
    # Playback tap never matched, 01e8 repeated the index, and the door
    # + Profiles shots never ran). Scroll the index down until the row
    # appears, open it, photograph it, Back to the index. Labels avoid
    # "&" (the dump escapes it as &amp;): "Playback", "Backup".
    # e867e756: Back from Network landed on shell Home, so the
    # Wellbeing/Security searches ran on Home/door. Before each page,
    # prove we are on the settings index; re-enter if we are not.
    ensure_settings_index() {
      local i
      for i in 1 2 3 4; do
        # 01909137: dump FIRST. Swiping before the dump scrolls shell
        # Home too and can hide the header gear the re-entry tap
        # needs; the retries then never leave Home. Scroll to the
        # top only when the dump already looks like the index
        # (9797bc0f: the search pill is only at the very top and the
        # index retains scroll, so prove it from the top).
        dump 01e7b-settings-index-check
        if grep -qE 'text="(Search settings|Deep Flow Mode|Your taste|MH Tube Engine)"' shots/01e7b-settings-index-check.xml 2>/dev/null; then
          return 0
        fi
        # 1ae11e9c: Back from a sub-page lands on the index retaining
        # its scroll, far below Deep Flow Mode; recognising only the
        # top sent the else-Back to shell Home and the tries then
        # oscillated Home<->scrolled index. Any index-only row proves
        # the index at any scroll; scroll to the top and prove there.
        if grep -qE 'text="(Deep Flow Mode|Your taste|MH Tube Engine|Look &amp; feel|Appearance &amp; navigation|Playback|Backup|Network|Wellbeing|Security|SponsorBlock|Scrobbling|DeArrow)"' shots/01e7b-settings-index-check.xml 2>/dev/null; then
          adb shell input swipe 540 700 540 1900 400; sleep 1
          adb shell input swipe 540 700 540 1900 400; sleep 1
          adb shell input swipe 540 700 540 1900 400; sleep 1
          adb shell input swipe 540 700 540 1900 400; sleep 1
          dump 01e7b-settings-index-check
          if grep -qE 'text="(Search settings|Deep Flow Mode|Your taste|MH Tube Engine)"' shots/01e7b-settings-index-check.xml 2>/dev/null; then
            return 0
          fi
        fi
        echo "tour: not on settings index (try $i), re-entering"
        if grep -q 'text="Reset the YouTube session"' shots/01e7b-settings-index-check.xml 2>/dev/null || \
           grep -q 'text="Open in YouTube"' shots/01e7b-settings-index-check.xml 2>/dev/null; then
          # e95286d7: Network notreached from the Watch page (small
          # player, no tabs). Back out of Watch first, re-dumping
          # each time, until tabs/door/index markers appear.
          local j
          for j in 1 2 3; do
            adb shell input keyevent 4; sleep 2
            dump 01e7b-settings-index-check
            if grep -qE 'text="(Search settings|Deep Flow Mode|Your taste|MH Tube Engine)"' shots/01e7b-settings-index-check.xml 2>/dev/null; then
              return 0
            fi
            if grep -q 'text="Library"' shots/01e7b-settings-index-check.xml 2>/dev/null || \
               grep -q 'text="Choose your world"' shots/01e7b-settings-index-check.xml 2>/dev/null; then
              break
            fi
          done
          tap_text "Settings" || true
          sleep 3
        elif grep -q 'text="Choose your world"' shots/01e7b-settings-index-check.xml 2>/dev/null; then
          tap_tile_above "MH Tube" || true
          sleep 4
          tap_text "Settings" || true
          sleep 3
        elif grep -q 'text="Library"' shots/01e7b-settings-index-check.xml 2>/dev/null && grep -q 'text="Subs"' shots/01e7b-settings-index-check.xml 2>/dev/null; then
          tap_text "Settings" || true
          sleep 3
        else
          # A settings sub-page: Back lands on the index.
          adb shell input keyevent 4
          sleep 2
        fi
      done
      adb shell input swipe 540 700 540 1900 400; sleep 1
      adb shell input swipe 540 700 540 1900 400; sleep 1
      adb shell input swipe 540 700 540 1900 400; sleep 1
      adb shell input swipe 540 700 540 1900 400; sleep 1
      dump 01e7b-settings-index-check
      grep -qE 'text="(Search settings|Deep Flow Mode|Your taste|MH Tube Engine)"' shots/01e7b-settings-index-check.xml 2>/dev/null
    }
    # $1 row label, $2 shot name, $3 page title that must be in the dump
    # before the shot counts (fa626ac3 photographed Home/door instead).
    open_settings_page() {
      local label="$1" name="$2" title="$3" attempt i
      for attempt in 1 2 3; do
        ensure_settings_index || echo "tour: settings index not regained before $label (attempt $attempt)"
        adb shell input swipe 540 700 540 1900 400; sleep 1
        for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
          if tap_text "$label"; then
            sleep 2
            # 01909137: the page retains its scroll, so its title can
            # sit off-screen and the proof fails on the right page.
            # Scroll to the top first, then prove by title.
            adb shell input swipe 540 800 540 1800 400; sleep 1
            adb shell input swipe 540 800 540 1800 400; sleep 1
            dump "$name"
            if grep -q "text=\"$title\"" "shots/$name.xml" 2>/dev/null; then
              shot "$name"; dump "$name"
              adb shell input keyevent 4
              sleep 2
              echo "tour: settings page $label photographed ($name, attempt $attempt)"
              return 0
            fi
            echo "tour: $label tap did not land on $title, retrying"
            break
          fi
          adb shell input swipe 540 1600 540 900 400
          sleep 1
        done
      done
      echo "tour: settings page $label NOT reached"
      # Never photograph a wrong screen under this page's name
      # (9797bc0f labelled Playback as Backup/Network/Wellbeing/
      # Security); the dump alone records where it stood.
      dump "$name-notreached"
      return 1
    }
    open_settings_page "Playback" 01e8-mhtube-settings-playback "Playback &amp; quality" || true
    open_settings_page "Backup" 01e9-mhtube-settings-backup "Backup &amp; restore" || true
    open_settings_page "Network" 01ea-mhtube-settings-network "Network" || true
    open_settings_page "Wellbeing" 01eb-mhtube-settings-wellbeing "Wellbeing" || true
    open_settings_page "Security" 01ec-mhtube-settings-security "Security" || true
  fi
  # Back until the door itself is in the dump (Settings index -> shell
  # Home -> door), at most four, so the Profiles shots below can run.
  # Check for the door BEFORE Back: e867e756 was already on the door
  # and the blind Backs exited to the launcher, losing Profiles.
  for i in 0 1 2 3 4; do
    dump 01e-door-return
    if grep -q 'text="Choose your world"' shots/01e-door-return.xml 2>/dev/null; then
      echo "tour: door reached after $i Back(s)"
      break
    fi
    echo "tour: door not yet after $i Back(s)"
    adb shell input keyevent 4
    sleep 2
  done
  shot 01e-door-return; dump 01e-door-return
  if tap_tile_above "MovieHouse"; then
    sleep 3
    shot 01f-profiles; dump 01f-profiles
    tap_tile_above "Main" || true
    sleep 1
    shot 01g-profile-intro; dump 01g-profile-intro
    sleep 5
    shot 01h-after-profile; dump 01h-after-profile
  else
    # The door is not on screen (an older build, or Back left the app):
    # relaunch - a signed-in cold start lands in the shell and the walk
    # carries on.
    echo "my space door not on screen - relaunching the app"
    launch_app || true
    sleep 2
  fi
  sleep 3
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
# (tap_first_below 850, not 500: the category tiles start at y~640 and the
# 1.2.62 walk tapped "All" instead of a channel — the player never opened.)
tap_text "Pro Server" || tap_text "Pro" || true
sleep 3
tap_first_below 850 || tap_xy 180 1000
sleep 8
shot 06-tv-player-early; dump 06-tv-player-early
sleep 15
shot 07-tv-player; dump 07-tv-player

# ---- 1.2.63 regression hunt (owner's phone test, 2026-11-23) ----
# His phone CRASHES leaving fullscreen on Live TV (to the small player or
# to PiP) and Home never floats a Live match at all. After each risky step
# the process is checked; a death leaves the crash stack in shots/, and the
# MHPERF lines (which include MainActivity's own leaveHint conditions) are
# saved either way.
alive() { adb shell pidof "$PKG" >/dev/null 2>&1; }
crashdump() { adb logcat -d 2>/dev/null | grep -A 45 "FATAL EXCEPTION" | tail -160 > "shots/$1.txt"; echo "crashdump: $1"; }

# Wake the controls, then fullscreen (last button of the centred row).
adb shell input tap 540 300; sleep 1
shot 07a-tv-controls; dump 07a-tv-controls
adb shell input tap 905 545; sleep 3
shot 07b-tv-fullscreen; dump 07b-tv-fullscreen
alive || crashdump 07b-crash
# Back to the small player — the step that kills his phone.
adb shell input keyevent 4; sleep 3
shot 07c-tv-small-again; dump 07c-tv-small-again
alive || crashdump 07c-crash
# Home: the channel should float into the system window over the launcher.
adb shell input keyevent 3; sleep 3
shot 07d-home-pip; dump 07d-home-pip
alive || crashdump 07d-crash
adb logcat -d -s MHPERF 2>/dev/null | tail -60 > shots/07d-perf.txt
# Bring the app back and leave the player for the grid.
launch_app || true
shot 07e-back-in-app; dump 07e-back-in-app
alive || crashdump 07e-crash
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
shot 11-match-player; dump 11-match-player

# Sports probes (same hunt): wake the controls — a "Go Live" pill while the
# match sits at its live edge is the owner's Preview Mode complaint — tap
# it once if it is there, then Home for the system window.
adb shell input tap 540 300; sleep 1
shot 11a-match-controls; dump 11a-match-controls
tap_text "Go Live" || true
sleep 3
adb shell input tap 540 300; sleep 1
shot 11b-match-after-golive; dump 11b-match-after-golive
adb shell input keyevent 3; sleep 3
shot 11c-home-pip-sports; dump 11c-home-pip-sports
alive || crashdump 11c-crash
adb logcat -d -s MHPERF 2>/dev/null | tail -80 > shots/11c-perf.txt
launch_app || true
adb shell input keyevent 4
# ── Film play probe (owner's phone crash, 2026-12-02) ────────────
# His phone dies within a second of pressing Play on ANY movie/series
# title (Library or MovieBox alike), while every walk so far only ever
# exercised the Live players — the film Play path was never pressed in
# CI. Go Home, open the Movies grid, open the first title, press Play
# on its page, and check the process after each step; a death leaves
# the FATAL EXCEPTION stack in shots/ for diagnosis.
# v2 (same day): the first run lost the app before this section even
# started — the monkey relaunch left the launcher in front, the grid
# tap opened the system Gallery, and the shared crashdump grep matched
# the emulator search app's own FATAL from boot. So: clear the log
# first, start MainActivity by name, verify OUR package is in front
# before every tap, and grep the crash dump for OUR process only.
adb logcat -c 2>/dev/null || true
filmcrash() { adb logcat -d 2>/dev/null | grep -B 2 -A 45 "Process: $PKG" | head -90 > "shots/$1.txt"; echo "filmcrash: $1"; }
infront() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/front.xml >/dev/null 2>&1
  grep -q "package=\"$PKG\"" /tmp/front.xml
}
adb shell input keyevent 3; sleep 2
adb shell am start -n "$PKG/dev.sourovstore.moviehouse.MainActivity" >/dev/null 2>&1
sleep 6
infront || { adb shell am start -n "$PKG/dev.sourovstore.moviehouse.MainActivity" >/dev/null 2>&1; sleep 5; }
infront && echo "probe: app in front" || echo "probe: APP NOT IN FRONT"
shot 11d-home-before-film; dump 11d-home-before-film
tap_text "Movies" || true
sleep 4
shot 11e-movies-grid; dump 11e-movies-grid
infront && tap_first_below 350 || echo "probe: skipped grid tap (app not in front)"
sleep 6
shot 11f-title-page; dump 11f-title-page
alive || filmcrash 11f-crash
# Press Play: the page's own play control first (text/content-desc),
# else the centre of the stage area at the top of the page.
infront && { tap_text "Play" || tap_xy 540 450; } || echo "probe: skipped Play tap (app not in front)"
sleep 5
shot 11g-play-pressed; dump 11g-play-pressed
alive || filmcrash 11g-play-crash
sleep 10
shot 11h-play-settled; dump 11h-play-settled
alive || filmcrash 11h-play-crash
adb logcat -d 2>/dev/null | grep -iE "sourovstore|FATAL" | tail -200 > shots/11h-logcat.txt
adb shell input keyevent 4; sleep 2
adb shell input keyevent 4; sleep 2

# ── Update dialog (debug seed) ─────────────────────────────────────
# Relaunch with the seed extra so the app's REAL update card can be
# photographed: the live server offers nothing newer than this build,
# so the card can never appear in the walk on its own. Only the
# release DATA is a stand-in; the card is the production one.
# Grant the notification permission first, or the system sheet
# covers the middle of the card on a fresh install (walk v1).
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS || true
# Same for installs: a fresh debug install has never been allowed to
# install unknown apps, and Android's blocker dialog ends the update
# cycle at the install step (TV walk v17 photo-proved the gate; real
# users granted this at their first install).
adb shell appops set --uid "$PKG" REQUEST_INSTALL_PACKAGES allow 2>/dev/null || adb shell appops set "$PKG" REQUEST_INSTALL_PACKAGES allow 2>/dev/null || true
echo "install appop for $PKG: $(adb shell appops get "$PKG" REQUEST_INSTALL_PACKAGES 2>/dev/null | head -1)"
# The REAL current release record: the cycle below downloads and
# installs exactly the file the server offers users today - only the
# version label is bumped so this build counts as older.
REC=$(curl -s -H "X-App-Version: 92" "https://account.sourovstore.dev/v1/app/latest")
eval "$(python3 - "$REC" <<'PY'
import json, sys, shlex
try:
    r = json.loads(sys.argv[1])
    print("U_URL=" + shlex.quote(r.get("url") or ""))
    print("U_SHA=" + shlex.quote(r.get("sha256") or ""))
    print("U_SIZE=" + str(r.get("sizeBytes") or 0))
    print("U_VC=" + str(r.get("versionCode") or 0))
except Exception:
    print("U_URL='' U_SHA='' U_SIZE=0 U_VC=0")
PY
)"
echo "live record for the cycle: url=$U_URL size=$U_SIZE vc=$U_VC"
adb shell am force-stop "$PKG"
adb shell am start -n "$PKG/dev.sourovstore.moviehouse.MainActivity" --ez mh_show_update true --es mh_update_url "$U_URL" --es mh_update_sha "$U_SHA" --el mh_update_size "$U_SIZE" >/dev/null 2>&1
sleep 10
tap_text "DON'T ALLOW" || true
sleep 1
shot 12-update-bn; dump 12-update-bn
if grep -qiE "is ready|NEW UPDATE" shots/12-update-bn.xml 2>/dev/null; then echo "CHECK-MU1 PASS: mobile update dialog showing"; else echo "CHECK-MU1 FAIL: dialog not in dump"; fi
tap_text "English" || true
sleep 2
shot 13-update-en; dump 13-update-en

# ── Full update cycle: download + install the REAL release ──
# The dialog's own Download button pulls the live file, the app
# verifies its hash, the system installer opens, and the freshly
# installed app is launched at the end.
# The dialog scrolls: its Download button is composed only once it is
# scrolled into view (off-screen nodes are absent from the hierarchy,
# so a blind tap can never land on it — v16 proved this: 36 nodes, the
# list ends at Telegram/Facebook, no Download node, download never
# started). Scroll first, then tap.
for s in 1 2 3; do
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  if grep -q "Download update" /tmp/dump.xml 2>/dev/null; then echo "Download button in view after $s scroll(s)"; break; fi
  adb shell input swipe 540 1900 540 700 400; sleep 1
done
tap_text "Download update" || true
SYS_INSTALLER=0
for i in $(seq 1 30); do
  sleep 5
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  if grep -q "packageinstaller" /tmp/dump.xml 2>/dev/null; then echo "system installer open (poll $i)"; SYS_INSTALLER=1; break; fi
  if grep -qi "Allow from this source" /tmp/dump.xml 2>/dev/null; then echo "install permission page - allowing"; tap_text "Allow from this source" || true; sleep 1; adb shell input keyevent 4; sleep 2; continue; fi
  if grep -qi "Install update" /tmp/dump.xml 2>/dev/null; then echo "download finished - pressing Install update"; shot 15-cycle-downloaded; dump 15-cycle-downloaded; tap_text "Install update" || true; sleep 3; continue; fi
  if [ "$i" = "3" ]; then shot 14-cycle-downloading; dump 14-cycle-downloading; fi
done
shot 16-cycle-installer; dump 16-cycle-installer
if [ "$SYS_INSTALLER" = "1" ]; then tap_text "Install" || true; fi
sleep 12
adb shell monkey -p dev.sourovstore.moviehouse -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 8
shot 17-cycle-newapp; dump 17-cycle-newapp
INSTALLED_VC=$(adb shell dumpsys package dev.sourovstore.moviehouse 2>/dev/null | grep -m1 "versionCode=" | sed "s/.*versionCode=\([0-9]*\).*/\1/")
echo "mobile cycle verdict: installed production versionCode=$INSTALLED_VC live record versionCode=$U_VC"
if [ -n "$U_VC" ] && [ "$U_VC" != "0" ] && [ "$INSTALLED_VC" = "$U_VC" ]; then echo "CHECK-CYCLE PASS: the downloaded update is installed (versionCode $INSTALLED_VC)"; else echo "CHECK-CYCLE FAIL: installed=$INSTALLED_VC record=$U_VC"; fi
adb logcat -d 2>/dev/null | tail -400 > shots/logcat-tail.txt
echo "drive done"
ls -lh shots/
