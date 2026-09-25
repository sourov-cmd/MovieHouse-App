#!/usr/bin/env bash
# MovieHouse on-device probe — এই স্ক্রিপ্টটা এমুলেটরের ভিতরে অ্যাপটা ইনস্টল
# করে, চালায়, স্ক্রিন রেকর্ড করে এবং প্রতিটা ধাপে window/activity-র অবস্থা
# ডাম্প করে। কোনো দাবি অনুমান করে নয় — যা ঘটেছে তার ভিডিও ও ডাম্প থাকে।
#
# সব ফল যায় proof-out/ ফোল্ডারে, যেটা ওয়ার্কফ্লো ci-emulator-proof ব্রাঞ্চে
# push করে দেয়।
set -uo pipefail

OUT=proof-out
mkdir -p "$OUT"
log() { echo "[$(date -u +%H:%M:%S)] $*" | tee -a "$OUT/probe.log"; }

PKG=dev.sourovstore.moviehouse.test          # debug build-এ applicationIdSuffix=".test"
ACT="$PKG/dev.sourovstore.moviehouse.MainActivity"

dump() {  # dump <label>
  {
    echo "=================== $1 @ $(date -u +%H:%M:%S) ==================="
    echo "--- focus ---";        adb shell dumpsys window 2>/dev/null | grep -Ei 'mCurrentFocus|mFocusedApp|mPinned|pinned'
    echo "--- top activity ---"; adb shell dumpsys activity activities 2>/dev/null | grep -Ei 'topResumedActivity|ResumedActivity|mResumed=|pictureInPicture|PinnedTask|WindowingMode'
  } >> "$OUT/window-states.txt" 2>&1
  log "state dumped: $1"
}

shot() {  # shot <name>
  adb exec-out screencap -p > "$OUT/shot-$1.png" 2>/dev/null
  log "screenshot: $1 ($(wc -c < "$OUT/shot-$1.png" 2>/dev/null || echo 0) bytes)"
}

log "==== device ===="
adb wait-for-device
adb shell 'while [ -z "$(getprop sys.boot_completed)" ]; do sleep 1; done'
log "android $(adb shell getprop ro.build.version.release | tr -d '\r') · api $(adb shell getprop ro.build.version.sdk | tr -d '\r') · $(adb shell wm size | tr -d '\r')"
adb shell getprop > "$OUT/device-props.txt" 2>&1
adb shell dumpsys media.drm > "$OUT/widevine.txt" 2>&1 || true
adb shell pm list features | grep -i picture > "$OUT/pip-feature.txt" 2>&1 || true

log "==== install ===="
APK=$(ls app/build/outputs/apk/debug/*.apk 2>/dev/null | head -1)
if [ -z "$APK" ]; then log "FATAL: no debug APK found"; exit 1; fi
log "apk: $APK ($(wc -c < "$APK") bytes)"
adb install -r -t "$APK" 2>&1 | tee -a "$OUT/probe.log"
adb shell dumpsys package "$PKG" 2>/dev/null | grep -E 'versionName|versionCode|firstInstallTime' | tee -a "$OUT/probe.log"

# নেটওয়ার্ক আছে কি না — অ্যাপ ব্যাকএন্ডে পৌঁছাতে পারে কি না সেটাও প্রমাণ
adb shell ping -c 2 8.8.8.8 > "$OUT/net.txt" 2>&1 || true

log "==== record + launch ===="
adb logcat -c
adb shell screenrecord --bit-rate 6000000 --time-limit 180 /sdcard/session.mp4 &
sleep 2

adb shell am start -W -n "$ACT" 2>&1 | tee -a "$OUT/probe.log"
sleep 12
shot 01-home
dump "after launch (home)"

log "==== home scroll ===="
adb shell input swipe 540 1600 540 600 400   # নিচে নামা
sleep 2
shot 02-home-scrolled
adb shell input swipe 900 1100 200 1100 400  # একটা সারি পাশে সরানো
sleep 2
shot 03-row-swiped
dump "after home scroll"

log "==== back from home ===="
adb shell input keyevent KEYCODE_BACK
sleep 3
shot 04-after-back
dump "after BACK on home"

log "==== relaunch + HOME key (PIP check) ===="
adb shell am start -W -n "$ACT" 2>&1 | tee -a "$OUT/probe.log"
sleep 8
adb shell input keyevent KEYCODE_HOME
sleep 4
shot 05-after-home-key
dump "after HOME key (is anything in PIP?)"

log "==== back into the app ===="
adb shell am start -W -n "$ACT" 2>&1 | tee -a "$OUT/probe.log"
sleep 6
shot 06-resumed
dump "after resume"

log "==== stop recording ===="
adb shell pkill -INT screenrecord 2>/dev/null || true
sleep 5
adb pull /sdcard/session.mp4 "$OUT/session.mp4" 2>&1 | tee -a "$OUT/probe.log"

log "==== logs ===="
adb logcat -d > "$OUT/logcat-full.txt" 2>&1
grep -Ei 'moviehouse|exoplayer|media3|AndroidRuntime|FATAL|pictureInPicture' "$OUT/logcat-full.txt" \
  > "$OUT/logcat-app.txt" 2>/dev/null || true
adb shell dumpsys activity activities > "$OUT/activities-final.txt" 2>&1
adb shell dumpsys window > "$OUT/window-final.txt" 2>&1

# logcat বিশাল হতে পারে; ব্রাঞ্চে ঠেলার আগে ছোট করে রাখি
if [ -f "$OUT/logcat-full.txt" ] && [ "$(wc -c < "$OUT/logcat-full.txt")" -gt 4000000 ]; then
  tail -c 4000000 "$OUT/logcat-full.txt" > "$OUT/logcat-tail.txt" && rm -f "$OUT/logcat-full.txt"
fi

log "==== done ===="
ls -la "$OUT" | tee -a "$OUT/probe.log"
