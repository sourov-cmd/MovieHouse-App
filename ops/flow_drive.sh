#!/usr/bin/env bash
# Control test (owner, 2026-12-11): does Flow itself play video on this
# same emulator network? If Flow plays and MH Tube does not, our play
# path is at fault; if Flow also fails, the network is. Installs Flow's
# official release APK (downloaded by the workflow), walks onboarding ->
# Home -> first video -> fullscreen, screenshotting every stop. These
# shots are also the Flow side of the side-by-side parity comparison.
set -u
PKG=io.github.aedev.flow
mkdir -p shots

shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null; echo "shot: $1"; }
dump() { adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1; adb pull /sdcard/window_dump.xml "shots/$1.xml" >/dev/null 2>&1; }

tap_text() {
  adb shell uiautomator dump /sdcard/window_dump.xml >/dev/null 2>&1
  adb pull /sdcard/window_dump.xml /tmp/dump.xml >/dev/null 2>&1
  local pt
  pt=$(python3 - "$1" "${2:-}" <<'PY'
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
    label = ((t.group(1) if t else '') + ' ' + (d.group(1) if d else '')).strip()
    if not want or want not in label.lower():
        continue
    if len(sys.argv) > 2 and sys.argv[2] == 'exact' and label.lower().strip() != want:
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

tap_xy() { echo "tap_xy $1 $2"; adb shell input tap "$1" "$2"; }

adb shell cmd uimode night yes; adb install -r flow.apk || { echo "FLOW INSTALL FAILED"; shot 00-install-failed; exit 0; }
# Local queue pair (round 305): same three seed songs as our walk.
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
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 8
shot 01-flow-start; dump 01-flow-start

# Onboarding: skip whatever steps appear (Skip / Get started / Continue /
# Next / Done / Not now), a few rounds, screenshotting along the way.
for i in 1 2 3 4 5 6 7 8 9 10; do
  tap_text "Skip" || tap_text "Get started" || tap_text "Not now" || \
  tap_text "Continue" || tap_text "Next" || tap_text "Done" || tap_text "Start watching" || break
  sleep 3
  shot 02-flow-onboarding-$i; dump 02-flow-onboarding-$i
done
sleep 6
shot 03-flow-home; dump 03-flow-home

# Open the first video (upper-middle of the feed).
tap_xy 540 700
sleep 10
shot 04-flow-watch; dump 04-flow-watch
tap_xy 540 350
sleep 1
shot 05-flow-small-controls; dump 05-flow-small-controls

# Fullscreen if the button is there.
tap_text "Fullscreen" || tap_xy 980 560
sleep 3
tap_xy 1200 540
sleep 1
shot 06-flow-fullscreen-controls; dump 06-flow-fullscreen-controls
sleep 6
shot 07-flow-fullscreen-clean; dump 07-flow-fullscreen-clean
adb shell input keyevent 4
sleep 2
shot 08-flow-after-fullscreen; dump 08-flow-after-fullscreen
echo "flow drive done"

# --- Full option tour (owner, 2026-12-11): every tab + settings pages ---
for i in 1 2 3 4 5; do tap_text "Skip" || tap_text "Start watching" || tap_text "Continue" || break; sleep 3; done
sleep 6
shot 10-flow-home; dump 10-flow-home
tap_xy 540 700
sleep 10
shot 11-flow-watch; dump 11-flow-watch
tap_xy 540 350
sleep 1
shot 12-flow-small-controls; dump 12-flow-small-controls
tap_text "Fullscreen" || tap_xy 980 560
sleep 3
tap_xy 1200 540
sleep 1
shot 13-flow-fullscreen-controls; dump 13-flow-fullscreen-controls
sleep 6
shot 14-flow-fullscreen-clean; dump 14-flow-fullscreen-clean
# Monkey relaunch without force-stop restores the open watch page
# (run 50651394888 tab shots were all the watch page, and substring
# matching tapped Subscribe for Subs). Force-stop first so Flow
# opens on Home, and tap tabs by exact label only.
adb shell am force-stop "$PKG"
sleep 2
adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
sleep 8
shot 15-flow-before-tabs; dump 15-flow-before-tabs
# Flow's bar labels the tab "Subs" (paired screenshot, 2026-12-11).
for tab in Shorts Music Subs Library Home; do
  if ! tap_text "$tab" exact; then
    adb shell am force-stop "$PKG"
    sleep 2
    adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
    sleep 8
    tap_text "$tab" exact || true
  fi
  sleep 6
  shot "15-flow-tab-$tab"; dump "15-flow-tab-$tab"
done
tap_text "Settings" exact || tap_xy 810 210
sleep 4
shot 16-flow-settings; dump 16-flow-settings
adb shell input swipe 540 1800 540 600 400
sleep 2
shot 17-flow-settings-scrolled; dump 17-flow-settings-scrolled
# Settings sub-pages (round 283, verified round 289): the Flow side
# of the Backup/Network/Wellbeing/Security pairs.
# flow-2026-12-22: 18 was the Home feed, 19-21 the launcher -- the
# old proof grep 'text="Search settings' never matches Flow's dump,
# so a substring tap photographed whatever stood there and Back
# exited the app. Prove the index by "Deep Flow Mode"/"Your taste",
# prove each page by its exact title (Flow strings), re-enter
# Settings if lost, tap only rows centred on screen, and never
# photograph a wrong screen under a page name (notreached dump only).
flow_dump_has() { grep -q "text=\"$1\"" "shots/$2.xml" 2>/dev/null; }
ensure_flow_settings_index() {
  local i
  for i in 1 2 3 4; do
    dump 17b-flow-settings-index-check
    if flow_dump_has "Deep Flow Mode" 17b-flow-settings-index-check || \
       flow_dump_has "Your taste" 17b-flow-settings-index-check; then
      return 0
    fi
    echo "flow tour: not on settings index (try $i), re-entering"
    if flow_dump_has "Search apps" 17b-flow-settings-index-check; then
      adb shell monkey -p "$PKG" -c android.intent.category.LAUNCHER 1
      sleep 8
    fi
    tap_text "Settings" exact || tap_xy 810 210
    sleep 4
  done
  dump 17b-flow-settings-index-check
  flow_dump_has "Deep Flow Mode" 17b-flow-settings-index-check || \
    flow_dump_has "Your taste" 17b-flow-settings-index-check
}
# $1 row label (exact), $2 shot name, $3 page title that must be in
# the dump before the shot counts.
open_flow_settings_page() {
  local label="$1" name="$2" title="$3" attempt i
  for attempt in 1 2 3; do
    ensure_flow_settings_index || echo "flow tour: index not regained before $label (attempt $attempt)"
    adb shell input swipe 540 700 540 1900 400; sleep 1
    adb shell input swipe 540 700 540 1900 400; sleep 1
    for i in 1 2 3 4 5 6 7 8 9 10 11 12; do
      dump "$name-index"
      if flow_dump_has "$label" "$name-index" && tap_text "$label" exact; then
        sleep 2
        adb shell input swipe 540 800 540 1800 400; sleep 1
        dump "$name"
        if flow_dump_has "$title" "$name" && \
           ! flow_dump_has "Deep Flow Mode" "$name" && \
           ! flow_dump_has "Your taste" "$name" && \
           ! flow_dump_has "Your data" "$name" && \
           ! flow_dump_has "System" "$name"; then
          shot "$name"; dump "$name"
          adb shell input keyevent 4
          sleep 2
          echo "flow tour: settings page $label photographed ($name, attempt $attempt)"
          return 0
        fi
        echo "flow tour: $label tap did not land on $title, retrying"
        break
      fi
      adb shell input swipe 540 1600 540 900 400
      sleep 1
    done
  done
  echo "flow tour: settings page $label NOT reached"
  dump "$name-notreached"
  return 1
}
open_flow_settings_page "Backup &amp; restore" 18-flow-settings-backup "Backup &amp; restore" || true
open_flow_settings_page "Network" 19-flow-settings-network "Network" || true
open_flow_settings_page "Wellbeing" 20-flow-settings-wellbeing "Wellbeing" || true
open_flow_settings_page "Security" 21-flow-settings-security "Security" || true
# Local media + queue (round 305): Library tab, Local media row,
# Play all, expand the mini player, Up next tab; photograph only
# when the dump proves the screen.
tap_text "Library" exact || true
sleep 4
for i in 1 2 3 4 5 6; do
  if tap_text "Local media" exact; then break; fi
  adb shell input swipe 540 1600 540 900 400; sleep 1
done
sleep 4
shot 22-flow-local-media; dump 22-flow-local-media
if grep -q 'text="Play all"' shots/22-flow-local-media.xml 2>/dev/null || grep -q 'content-desc="Play all"' shots/22-flow-local-media.xml 2>/dev/null; then
  tap_text "Play all" || true
  sleep 3
  tap_text "mh-seed-three" || tap_text "mh-seed-one" || true
  sleep 3
  tap_text "Up next" exact || tap_text "UP NEXT" exact || true
  sleep 2
  dump 23-flow-local-queue
  if grep -qi 'up next' shots/23-flow-local-queue.xml 2>/dev/null && grep -q 'mh-seed-' shots/23-flow-local-queue.xml 2>/dev/null; then
    shot 23-flow-local-queue; dump 23-flow-local-queue
    echo "flow tour: local queue photographed"
  else
    echo "flow tour: local queue NOT reached"
  fi
else
  echo "flow tour: local media Play all NOT found (seeds or permission)"
fi
echo "flow tour done"
