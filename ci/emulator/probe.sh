#!/usr/bin/env bash
# MovieHouse on-device probe v2 — এমুলেটরে অ্যাপ ইনস্টল করে, onboarding পার
# করে, হোমে স্ক্রল করে, একটা টাইটেল খুলে ভিডিও চালায়, তারপর Back/Home দিয়ে
# PIP ও স্ক্রল-পজিশন যাচাই করে। প্রতিটা ধাপের স্ক্রিনশট, UI ডাম্প ও ভিডিও থাকে।
set -uo pipefail

OUT=proof-out
mkdir -p "$OUT"
log() { echo "[$(date -u +%H:%M:%S)] $*" | tee -a "$OUT/probe.log"; }

PKG=dev.sourovstore.moviehouse.test
ACT="$PKG/dev.sourovstore.moviehouse.MainActivity"

dump() {  # dump <label>
  {
    echo "=================== $1 @ $(date -u +%H:%M:%S) ==================="
    echo "--- focus ---";        adb shell dumpsys window 2>/dev/null | grep -Ei 'mCurrentFocus|mFocusedApp|mPinned|pinned'
    echo "--- top activity ---"; adb shell dumpsys activity activities 2>/dev/null | grep -Ei 'topResumedActivity|ResumedActivity|mResumed=|pictureInPicture|PinnedTask|WindowingMode|supportsPip'
  } >> "$OUT/window-states.txt" 2>&1
  log "state dumped: $1"
}

shot() {  # shot <name>
  adb exec-out screencap -p > "$OUT/shot-$1.png" 2>/dev/null
  log "screenshot: $1 ($(wc -c < "$OUT/shot-$1.png" 2>/dev/null || echo 0) bytes)"
}

uidump() {  # uidump <name> — স্ক্রিনে আসলে কী আছে তার প্রমাণ
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > "$OUT/ui-$1.xml" 2>/dev/null
  log "ui dumped: $1 ($(wc -c < "$OUT/ui-$1.xml" 2>/dev/null || echo 0) bytes)"
}

# tap_text <substring> — স্ক্রিনে ওই লেখাটা খুঁজে তার মাঝখানে ট্যাপ করে
tap_text() {
  local needle="$1" line b x1 y1 x2 y2
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null
  line=$(tr '>' '\n' < /tmp/ui.xml | grep -i "text=\"[^\"]*${needle}[^\"]*\"" | head -1)
  if [ -z "$line" ]; then
    line=$(tr '>' '\n' < /tmp/ui.xml | grep -i "content-desc=\"[^\"]*${needle}[^\"]*\"" | head -1)
  fi
  if [ -z "$line" ]; then log "tap_text: NOT FOUND -> $needle"; return 1; fi
  b=$(echo "$line" | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | head -1 \
      | sed -E 's/bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]"/\1 \2 \3 \4/')
  if [ -z "$b" ]; then log "tap_text: no bounds -> $needle"; return 1; fi
  set -- $b; x1=$1; y1=$2; x2=$3; y2=$4
  adb shell input tap $(( (x1+x2)/2 )) $(( (y1+y2)/2 ))
  log "tap_text: '$needle' at $(( (x1+x2)/2 )),$(( (y1+y2)/2 ))"
  return 0
}

in_pip() {  # PIP-এ আছে কি না — হ্যাঁ/না লগে
  local p
  p=$(adb shell dumpsys activity activities 2>/dev/null | grep -Eic 'PinnedTask|windowingMode=pinned|WINDOWING_MODE_PINNED')
  log "PIP check ($1): pinned-matches=$p"
  echo "[$1] pinned-matches=$p" >> "$OUT/pip-report.txt"
}

log "==== device ===="
adb wait-for-device
adb shell 'while [ -z "$(getprop sys.boot_completed)" ]; do sleep 1; done'
log "android $(adb shell getprop ro.build.version.release | tr -d '\r') · api $(adb shell getprop ro.build.version.sdk | tr -d '\r') · $(adb shell wm size | tr -d '\r')"
adb shell getprop > "$OUT/device-props.txt" 2>&1
adb shell pm list features | grep -i picture > "$OUT/pip-feature.txt" 2>&1 || true
adb shell getprop | grep -i -E 'drm|widevine' > "$OUT/widevine.txt" 2>&1 || true

log "==== install ===="
APK=$(ls app/build/outputs/apk/debug/*.apk 2>/dev/null | head -1)
if [ -z "$APK" ]; then log "FATAL: no debug APK found"; exit 1; fi
log "apk: $APK ($(wc -c < "$APK") bytes)"
adb install -r -t "$APK" 2>&1 | tee -a "$OUT/probe.log"
adb shell dumpsys package "$PKG" 2>/dev/null | grep -E 'versionName|versionCode|firstInstallTime' | tee -a "$OUT/probe.log"
adb shell settings put global window_animation_scale 1 >/dev/null 2>&1
adb shell curl -s -m 8 -o /dev/null -w 'backend:%{http_code}\n' https://account.sourovstore.dev/ > "$OUT/net.txt" 2>&1 || echo "curl unavailable on device" > "$OUT/net.txt"

log "==== record + launch ===="
adb logcat -c
( for i in 1 2 3; do adb shell screenrecord --bit-rate 4000000 --time-limit 180 /sdcard/seg$i.mp4; done ) &
REC_LOOP=$!
sleep 2

adb shell am start -W -n "$ACT" 2>&1 | tee -a "$OUT/probe.log"
sleep 14
shot 01-launch
uidump 01-launch
dump "after launch"

log "==== onboarding পার করা ===="
for t in "Get Started" "GET STARTED" "Continue" "Skip" "Start"; do
  if tap_text "$t"; then sleep 6; break; fi
done
shot 02-after-onboarding
uidump 02-after-onboarding
dump "after onboarding tap"
# যদি sign-in দেয়াল আসে, স্কিপ করার চেষ্টা
for t in "Later" "Skip" "Maybe later" "Not now" "Browse"; do tap_text "$t" && { sleep 5; break; }; done
shot 03-home
uidump 03-home
dump "home"

log "==== হোমে স্ক্রল + সারি swipe (স্ক্রল-পজিশনের প্রমাণ) ===="
adb shell input swipe 540 1800 540 700 350; sleep 2
adb shell input swipe 540 1800 540 700 350; sleep 3
shot 04-home-scrolled
uidump 04-home-scrolled          # <= BACK-এর পরে এটার সাথে মিলিয়ে দেখবো
adb shell input swipe 900 1300 200 1300 350; sleep 2
adb shell input swipe 900 1300 200 1300 350; sleep 3
shot 05-row-swiped
uidump 05-row-swiped
dump "home scrolled + row swiped"

log "==== একটা পোস্টারে ট্যাপ করে টাইটেল খোলা ===="
adb shell input tap 300 1300     # সারির প্রথম দৃশ্যমান পোস্টার
sleep 8
shot 06-detail
uidump 06-detail
dump "title detail"

log "==== ভিডিও চালানো ===="
PLAYED=0
for t in "Play" "PLAY" "Watch" "Resume"; do
  if tap_text "$t"; then PLAYED=1; sleep 20; break; fi
done
if [ "$PLAYED" = "0" ]; then
  log "Play বাটন পাওয়া যায়নি — স্ক্রিনের উপরের অংশে ট্যাপ করে দেখছি"
  adb shell input tap 540 900; sleep 15
fi
shot 07-player
uidump 07-player
dump "player (small screen)"
adb shell input tap 540 700      # কন্ট্রোল বার দেখানোর জন্য
sleep 2
shot 08-player-controls
uidump 08-player-controls        # <= Audio/Subtitle/Quality কী কী আছে তার প্রমাণ
dump "player controls visible"

log "==== ফুলস্ক্রিনে যাওয়া ===="
for t in "Fullscreen" "fullscreen" "Full screen" "Expand"; do tap_text "$t" && { sleep 6; break; }; done
shot 09-fullscreen
uidump 09-fullscreen
dump "fullscreen"
adb shell input tap 1170 540 2>/dev/null; sleep 2   # ল্যান্ডস্কেপে কন্ট্রোল
shot 10-fullscreen-controls
uidump 10-fullscreen-controls
dump "fullscreen controls"

log "==== ফুলস্ক্রিন থেকে BACK (PIP হওয়া উচিত নয়) ===="
adb shell input keyevent KEYCODE_BACK
sleep 5
shot 11-after-back-from-fullscreen
uidump 11-after-back-from-fullscreen
dump "after BACK from fullscreen"
in_pip "after BACK from fullscreen"

log "==== ফুলস্ক্রিনে ফিরে HOME (PIP হওয়া উচিত) ===="
for t in "Fullscreen" "fullscreen" "Full screen" "Expand"; do tap_text "$t" && { sleep 5; break; }; done
adb shell input keyevent KEYCODE_HOME
sleep 6
shot 12-after-home-key
dump "after HOME key"
in_pip "after HOME key"

log "==== অ্যাপে ফিরে আসা + হোমে BACK (স্ক্রল-পজিশন পরীক্ষা) ===="
adb shell am start -W -n "$ACT" 2>&1 | tee -a "$OUT/probe.log"
sleep 8
adb shell input keyevent KEYCODE_BACK; sleep 4
adb shell input keyevent KEYCODE_BACK; sleep 5
shot 13-back-to-home
uidump 13-back-to-home           # <= 04/05-এর সাথে মিলিয়ে স্ক্রল-পজিশন যাচাই
dump "back to home (scroll position?)"

log "==== stop recording ===="
adb shell pkill -INT screenrecord 2>/dev/null || true
kill $REC_LOOP 2>/dev/null || true
sleep 6
for i in 1 2 3; do adb pull /sdcard/seg$i.mp4 "$OUT/session-$i.mp4" >/dev/null 2>&1 && log "pulled seg$i ($(wc -c < "$OUT/session-$i.mp4") bytes)"; done

log "==== logs ===="
adb logcat -d > "$OUT/logcat-full.txt" 2>&1
grep -Ei 'moviehouse|exoplayer|media3|AndroidRuntime|FATAL|pictureInPicture|Audio|Subtitle|track' "$OUT/logcat-full.txt" \
  > "$OUT/logcat-app.txt" 2>/dev/null || true
adb shell dumpsys activity activities > "$OUT/activities-final.txt" 2>&1
adb shell dumpsys window > "$OUT/window-final.txt" 2>&1
if [ -f "$OUT/logcat-full.txt" ] && [ "$(wc -c < "$OUT/logcat-full.txt")" -gt 3000000 ]; then
  tail -c 3000000 "$OUT/logcat-full.txt" > "$OUT/logcat-tail.txt" && rm -f "$OUT/logcat-full.txt"
fi

log "==== done ===="
ls -la "$OUT" | tee -a "$OUT/probe.log"
