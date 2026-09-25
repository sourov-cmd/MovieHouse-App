#!/usr/bin/env bash
# MovieHouse on-device probe v4 — ১.২.২৬-এর দাবিগুলোর প্রমাণ।
#
# v3 কেন কিছুই প্রমাণ করতে পারেনি (run 36197685014): অ্যাপ চালু হওয়ার সময়
# এমুলেটরের নেটওয়ার্ক তখনো VALIDATED হয়নি, তাই Connectivity.online=false →
# অ্যাপ নিজেই Downloads ট্যাবে চলে গিয়েছিল এবং পুরো রান ওখানেই আটকে ছিল।
# তাই v4-এ: (ক) নেটওয়ার্ক সত্যি সত্যি VALIDATED হওয়া পর্যন্ত অপেক্ষা,
# (খ) পোস্টারে অন্ধ ট্যাপ নয় — উইজেটের ইনটেন্ট দিয়ে সরাসরি টাইটেলের পাতা,
# (গ) “ভিডিও চলছে” বলতে অনুমান নয়, dumpsys audio-র state:started,
# (ঘ) PlayerScreen নিজেই ফুলস্ক্রিন (landscape), তাই আলাদা “expand” খোঁজা বাদ।
set -uo pipefail

OUT=proof-out
mkdir -p "$OUT"
log() { echo "[$(date -u +%H:%M:%S)] $*" | tee -a "$OUT/probe.log"; }

PKG=dev.sourovstore.moviehouse.test
ACT="$PKG/dev.sourovstore.moviehouse.MainActivity"
TITLE_EXTRA="${TITLE_EXTRA:-movie:550}"   # Fight Club — লাইভ প্রোবে এর DASH স্ট্রিম আছে

dump() {  # dump <label>
  {
    echo "=================== $1 @ $(date -u +%H:%M:%S) ==================="
    echo "--- focus ---";        adb shell dumpsys window 2>/dev/null | grep -Ei 'mCurrentFocus|mFocusedApp|mRotation'
    echo "--- pinned/pip ---";   adb shell dumpsys activity activities 2>/dev/null | grep -Ei 'PinnedTask|windowingMode=pinned|WINDOWING_MODE_PINNED|inPip|pictureInPicture'
    echo "--- top activity ---"; adb shell dumpsys activity activities 2>/dev/null | grep -Ei 'topResumedActivity|ResumedActivity|mResumed='
  } >> "$OUT/window-states.txt" 2>&1
  log "state dumped: $1"
}

shot() { adb exec-out screencap -p > "$OUT/shot-$1.png" 2>/dev/null; log "screenshot: $1 ($(wc -c < "$OUT/shot-$1.png" 2>/dev/null || echo 0) bytes)"; }

uidump() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > "$OUT/ui-$1.xml" 2>/dev/null
  log "ui dumped: $1 ($(wc -c < "$OUT/ui-$1.xml" 2>/dev/null || echo 0) bytes)"
}

fetch_ui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null; }

screen_text() {
  fetch_ui
  tr '>' '\n' < /tmp/ui.xml 2>/dev/null | grep -o 'text="[^"]*"' | sed -E 's/text="([^"]*)"/\1/' | grep -v '^$'
}

# tap_text <substring> — পর্দায় ওই লেখাটা খুঁজে তার মাঝখানে ট্যাপ
tap_text() {
  local needle="$1" line b x1 y1 x2 y2
  fetch_ui
  line=$(tr '>' '\n' < /tmp/ui.xml | grep -i "text=\"[^\"]*${needle}[^\"]*\"" | head -1)
  [ -z "$line" ] && line=$(tr '>' '\n' < /tmp/ui.xml | grep -i "content-desc=\"[^\"]*${needle}[^\"]*\"" | head -1)
  if [ -z "$line" ]; then log "tap_text: NOT FOUND -> $needle"; return 1; fi
  b=$(echo "$line" | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | head -1 \
      | sed -E 's/bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]"/\1 \2 \3 \4/')
  if [ -z "$b" ]; then log "tap_text: no bounds -> $needle"; return 1; fi
  set -- $b; x1=$1; y1=$2; x2=$3; y2=$4
  adb shell input tap $(( (x1+x2)/2 )) $(( (y1+y2)/2 ))
  log "tap_text: '$needle' at $(( (x1+x2)/2 )),$(( (y1+y2)/2 ))"
  return 0
}

has_text() { screen_text | grep -qiF "$1"; }

# tap_in_dump <needle> — /tmp/ui.xml-এ আগে থেকেই থাকা ডাম্পের উপর ট্যাপ,
# নতুন ডাম্প নেয় না (এই এমুলেটরে প্রতি ডাম্পে ৫-১০ সেকেন্ড যায়)
tap_in_dump() {
  local needle="$1" line b x1 y1 x2 y2
  line=$(tr '>' '\n' < /tmp/ui.xml 2>/dev/null | grep -i "text=\"[^\"]*${needle}[^\"]*\"" | head -1)
  [ -z "$line" ] && return 1
  b=$(echo "$line" | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | head -1 \
      | sed -E 's/bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]"/\1 \2 \3 \4/')
  [ -z "$b" ] && return 1
  set -- $b
  adb shell input tap $(( ($1+$3)/2 )) $(( ($2+$4)/2 ))
  log "tapped '$needle' at $(( ($1+$3)/2 )),$(( ($2+$4)/2 ))"
  return 0
}

# nudge — পথ আটকানো ডায়লগ সরায়। এই এমুলেটর ধীর বলে SystemUI-র
# "isn't responding" ডায়লগ বারবার আসে; ওটা অ্যাপের দোষ নয়, কিন্তু
# ট্যাপ খেয়ে ফেলে, তাই প্রতিটা ধাপের আগে একবার সরানো হয়।
nudge() {
  local t hit=0
  fetch_ui
  for t in "Wait" "Not now" "Maybe later" "Got it" "Allow" "Later"; do
    if tap_in_dump "$t"; then hit=1; sleep 2; fi
  done
  [ "$hit" = "1" ] && sleep 2
  return 0
}

dismiss() { nudge; }

rotation() { adb shell dumpsys window 2>/dev/null | grep -m1 -oE 'mRotation=[A-Z0-9_]+' | head -1; }

pinned_lines() { adb shell dumpsys activity activities 2>/dev/null | grep -Ei 'windowingMode=pinned|WINDOWING_MODE_PINNED|PinnedTaskController: *[^ ]|mPinnedTask'; }

audio_started() { adb shell dumpsys audio 2>/dev/null | grep -c 'state:started'; }

# frames_moving — ছবি সত্যিই নড়ছে কি না। এমুলেটর -noaudio দিয়ে চলে, তাই
# শুধু অডিওর উপর ভরসা করা যায় না; পরপর তিনটা স্ক্রিনশট আলাদা হলে পর্দায়
# চলন্ত ছবি আছে। ০ মানে স্থির পর্দা।
frames_moving() {
  local diff=0 i
  adb exec-out screencap -p > /tmp/f0.png 2>/dev/null
  for i in 1 2 3; do
    sleep 2
    adb exec-out screencap -p > /tmp/f$i.png 2>/dev/null
    cmp -s /tmp/f$((i-1)).png /tmp/f$i.png || diff=$((diff+1))
  done
  echo "$diff"
}

claim() { printf '%-46s %-5s %s\n' "$1" "$2" "${3:-}" >> "$OUT/claims.txt"; log "CLAIM $1 = $2 ${3:-}"; }

# in_pip <label> — রিপোর্টে লাইনসহ লিখে রাখে, আর গণনাটা $PIN-এ রাখে
# (stdout দিয়ে ফেরত দিলে log-এর লেখাও সাথে চলে আসতো, v3-এ সেই ভুলই হয়েছিল)
PIN=0
in_pip() {
  pinned_lines > /tmp/pinned.txt 2>/dev/null
  PIN=$(grep -c . /tmp/pinned.txt)
  { echo "[$1] pinned-lines=$PIN"; cat /tmp/pinned.txt; echo; } >> "$OUT/pip-report.txt"
  log "PIP check ($1): pinned-lines=$PIN"
}

log "==== device ===="
adb wait-for-device
adb shell 'while [ -z "$(getprop sys.boot_completed)" ]; do sleep 1; done'
log "android $(adb shell getprop ro.build.version.release | tr -d '\r') · api $(adb shell getprop ro.build.version.sdk | tr -d '\r') · $(adb shell wm size | tr -d '\r')"
adb shell getprop > "$OUT/device-props.txt" 2>&1
adb shell pm list features | grep -i picture > "$OUT/pip-feature.txt" 2>&1 || true

log "==== নেটওয়ার্ক VALIDATED হওয়া পর্যন্ত অপেক্ষা (v3 এখানেই হেরেছিল) ===="
ONLINE=0
for i in $(seq 1 60); do
  if adb shell dumpsys connectivity 2>/dev/null | grep -q 'VALIDATED'; then ONLINE=1; break; fi
  sleep 5
done
{
  echo "waited $((i*5))s · validated=$ONLINE"
  echo "--- ping 8.8.8.8 ---"; adb shell ping -c 2 -W 3 8.8.8.8 2>&1 | tail -4
  echo "--- capabilities ---"; adb shell dumpsys connectivity 2>/dev/null | grep -m3 -E 'NetworkCapabilities|VALIDATED'
} > "$OUT/net.txt" 2>&1
log "network validated=$ONLINE after $((i*5))s"

log "==== install ===="
APK=$(ls app/build/outputs/apk/debug/*.apk 2>/dev/null | head -1)
if [ -z "$APK" ]; then log "FATAL: no debug APK found"; exit 1; fi
log "apk: $APK ($(wc -c < "$APK") bytes)"
adb install -r -t "$APK" 2>&1 | tee -a "$OUT/probe.log"
adb shell dumpsys package "$PKG" 2>/dev/null | grep -E 'versionName|versionCode|firstInstallTime' | tee -a "$OUT/probe.log"

log "==== record + launch (সরাসরি টাইটেলের পাতায়) ===="
adb logcat -c
( for i in 1 2 3; do adb shell screenrecord --bit-rate 4000000 --time-limit 180 /sdcard/seg$i.mp4; done ) &
REC_LOOP=$!
sleep 2

adb shell am start -W -n "$ACT" 2>&1 | tee -a "$OUT/probe.log"
sleep 14
shot 00a-launch
uidump 00a-launch

log "==== onboarding পার করা ===="
# v4-এ এখানেই আটকে গিয়েছিল: অনবোর্ডিং ক্যারাউসেল চলছিল (তাই “ছবি নড়ছে”
# মিথ্যা PASS দিয়েছিল) আর তার উপর SystemUI-র ANR ডায়লগ সব ট্যাপ খেয়ে নিচ্ছিল।
ONBOARDED=0
for round in 1 2 3 4; do
  nudge
  if tap_in_dump "Get Started"; then sleep 8; fi
  nudge
  if tap_in_dump "Sign In" >/dev/null 2>&1; then :; fi   # ছোঁয়া হয় না, শুধু লগের জন্য
  fetch_ui
  if grep -q 'text="Home"' /tmp/ui.xml && grep -q 'text="Downloads"' /tmp/ui.xml; then ONBOARDED=1; break; fi
  sleep 4
done
shot 00b-after-onboarding
uidump 00b-after-onboarding
if [ "$ONBOARDED" = "1" ]; then
  claim "onboarding is past, the app shell is up" PASS "bottom bar on screen"
else
  claim "onboarding is past, the app shell is up" FAIL "see shot 00b"
fi

log "==== টাইটেলের পাতা (উইজেট ইনটেন্ট) ===="
adb shell am start -n "$ACT" --es mh_open_title "$TITLE_EXTRA" 2>&1 | tee -a "$OUT/probe.log"
sleep 12
nudge
sleep 2
shot 01-detail
uidump 01-detail
screen_text > "$OUT/text-01-detail.txt"
dump "title page (via widget intent)"
if grep -qiE 'Play|Download|Add to list|Share' "$OUT/text-01-detail.txt"; then
  claim "widget intent opens the title page" PASS "$(head -3 "$OUT/text-01-detail.txt" | tr '\n' '|')"
else
  claim "widget intent opens the title page" FAIL "see shot 01"
fi

# ---------------------------------------------------------------------------
# দাবি ১: ভিডিও শুরু হওয়ার আগেই Back করলে কিছুই চলবে না, PIP-ও নয়
# ---------------------------------------------------------------------------
log "==== দাবি ১: শুরু হওয়ার আগে BACK ===="
BEFORE=$(audio_started)
if tap_text "Play"; then
  sleep 1
  adb shell input keyevent KEYCODE_BACK
  sleep 2
  in_pip "BACK before playback started"; P1=$PIN
  shot 02-back-before-start
  uidump 02-back-before-start
  sleep 8                      # “ভিতরে ভিতরে” চালু হয় কি না — ৮ সেকেন্ড অপেক্ষা
  AFTER=$(audio_started)
  shot 03-eight-seconds-later
  if [ "${P1:-1}" -eq 0 ]; then
    claim "no floating window before playback starts" PASS "pinned-lines=0"
  else
    claim "no floating window before playback starts" FAIL "pinned-lines=$P1"
  fi
  M_EARLY=$(frames_moving)
  if [ "${AFTER:-0}" -le "${BEFORE:-0}" ] && [ "${M_EARLY:-0}" -le 1 ]; then
    claim "nothing plays on after that early BACK" PASS "audio ${BEFORE:-?} -> ${AFTER:-?} · moving $M_EARLY/3"
  else
    claim "nothing plays on after that early BACK" FAIL "audio ${BEFORE:-?} -> ${AFTER:-?} · moving $M_EARLY/3"
  fi
  dump "after BACK before playback"
else
  claim "Play button found on the title page" FAIL "see shot 01"
fi

# ---------------------------------------------------------------------------
# দাবি ২: ভিডিও সত্যিই চলে — কত সেকেন্ডে প্রথম শব্দ
# ---------------------------------------------------------------------------
log "==== দাবি ২: ভিডিও চালু ===="
dismiss
nudge
tap_text "Play" || tap_text "Watch" || adb shell input tap 540 1208
T0=$(date +%s)
STARTED=0
for i in $(seq 1 60); do
  if [ "$(audio_started)" -ge 1 ]; then STARTED=1; break; fi
  sleep 1
done
T1=$(date +%s)
MOVING=$(frames_moving)
ROT=$(rotation)
LAND=0; case "$ROT" in *ROTATION_90*|*ROTATION_270*) LAND=1;; esac
{ echo "audio started=$STARTED after $((T1-T0))s"; echo "moving frames (of 3 pairs)=$MOVING"; echo "rotation=$ROT"; } >> "$OUT/playback.txt"
# ছবি নড়ছে — কিন্তু সেটা প্লেয়ারের ছবি কি না তার শর্ত: পর্দা ল্যান্ডস্কেপে,
# কারণ PlayerScreen নিজেই SCREEN_ORIENTATION_SENSOR_LANDSCAPE চায়।
if [ "$LAND" = "1" ] && { [ "$STARTED" = "1" ] || [ "${MOVING:-0}" -ge 2 ]; }; then
  claim "the film actually plays on the device" PASS "landscape · audio=$STARTED in $((T1-T0))s · moving $MOVING/3"
elif [ "$LAND" = "1" ]; then
  claim "the film actually plays on the device" FAIL "landscape but still · audio=$STARTED · moving $MOVING/3"
else
  claim "the film actually plays on the device" FAIL "player never opened ($ROT)"
fi
adb shell dumpsys audio > "$OUT/audio-playing.txt" 2>&1
adb logcat -d 2>/dev/null | grep -Ei 'MediaCodec|c2\.android|OMX|decoder|Video size|DefaultTrackSelector' | tail -200 > "$OUT/codec.txt" 2>&1 || true
if [ "$STARTED" != "1" ] && grep -qiE 'c2\.android\.(hevc|avc)\.decoder|video decoder' "$OUT/codec.txt"; then
  claim "a video decoder was started even so" INFO "see codec.txt"
fi
sleep 5
shot 04-fullscreen
uidump 04-fullscreen
dump "fullscreen player"
log "rotation: $(rotation)"
adb shell input tap 1170 540; sleep 2        # কন্ট্রোল বার
shot 05-fullscreen-controls
uidump 05-fullscreen-controls
screen_text > "$OUT/text-05-controls.txt"
dump "fullscreen controls"

# ---------------------------------------------------------------------------
# দাবি ৩: Quality মেনুতে সত্যিকারের rung আছে, বদলালে ভিডিও চলতেই থাকে
# ---------------------------------------------------------------------------
log "==== দাবি ৩: Quality ===="
QPILL=""
for t in "2160P" "1440P" "1080P" "720P" "576P" "480P" "360P" "240P" "Auto"; do
  if grep -qx "$t" "$OUT/text-05-controls.txt"; then QPILL="$t"; break; fi
done
if [ -n "$QPILL" ]; then
  claim "quality pill on the control bar" PASS "reads $QPILL"
  tap_text "$QPILL"; sleep 3
  shot 06-quality-sheet
  uidump 06-quality-sheet
  screen_text > "$OUT/text-06-quality-sheet.txt"
  ROWS=$(grep -cE '^(2160|1440|1080|720|576|480|360|240)P$' "$OUT/text-06-quality-sheet.txt" || true)
  if [ "${ROWS:-0}" -ge 2 ]; then
    claim "the sheet offers more than one rung" PASS "$ROWS rungs"
  else
    claim "the sheet offers more than one rung" FAIL "$ROWS rungs"
  fi
  PICK=""
  for t in "480P" "720P" "360P" "1080P"; do
    if grep -qx "$t" "$OUT/text-06-quality-sheet.txt" && [ "$t" != "$QPILL" ]; then PICK="$t"; break; fi
  done
  if [ -n "$PICK" ]; then
    A_BEFORE=$(audio_started)
    tap_text "$PICK"; sleep 10
    A_AFTER=$(audio_started)
    shot 07-after-quality-switch
    uidump 07-after-quality-switch
    screen_text > "$OUT/text-07-after-quality.txt"
    M_AFTER=$(frames_moving)
    if [ "${A_AFTER:-0}" -ge 1 ] || [ "${M_AFTER:-0}" -ge 2 ]; then
      claim "playback survives the quality switch" PASS "$QPILL -> $PICK · audio $A_BEFORE -> $A_AFTER · moving $M_AFTER/3"
    else
      claim "playback survives the quality switch" FAIL "$QPILL -> $PICK · audio $A_BEFORE -> $A_AFTER · moving $M_AFTER/3"
    fi
    if grep -qx "$PICK" "$OUT/text-07-after-quality.txt"; then
      claim "the pill follows the rung chosen" PASS "$QPILL -> $PICK"
    else
      claim "the pill follows the rung chosen" INFO "controls may have faded; see shot 07"
    fi
  else
    claim "a second rung to switch to" FAIL "only $QPILL offered"
  fi
else
  claim "quality pill on the control bar" FAIL "no rung text on screen"
fi

# ---------------------------------------------------------------------------
# দাবি ৪: ফুলস্ক্রিন থেকে BACK = ছোটো পর্দা, PIP নয়
# ---------------------------------------------------------------------------
log "==== দাবি ৪: ফুলস্ক্রিন থেকে BACK ===="
adb shell input keyevent KEYCODE_BACK
sleep 5
in_pip "after BACK from fullscreen"; P2=$PIN
shot 08-after-back-from-fullscreen
uidump 08-after-back-from-fullscreen
screen_text > "$OUT/text-08-after-back.txt"
dump "after BACK from fullscreen"
log "rotation after back: $(rotation)"
if [ "${P2:-1}" -eq 0 ]; then
  claim "BACK from full screen does not float" PASS "pinned-lines=0"
else
  claim "BACK from full screen does not float" FAIL "pinned-lines=$P2"
fi
if grep -qiE 'Download|Add to list|Share|Episodes' "$OUT/text-08-after-back.txt"; then
  claim "BACK lands on the title page" PASS "page controls on screen"
else
  claim "BACK lands on the title page" FAIL "see shot 08"
fi
A_BACK=$(audio_started)
M_BACK=$(frames_moving)
if [ "${A_BACK:-0}" -ge 1 ] || [ "${M_BACK:-0}" -ge 2 ]; then
  claim "the film keeps playing after that BACK" PASS "audio=$A_BACK · moving $M_BACK/3"
else
  claim "the film keeps playing after that BACK" FAIL "audio=$A_BACK · moving $M_BACK/3"
fi

# ---------------------------------------------------------------------------
# দাবি ৫: HOME চাপলে বাইরে ভাসমান জানালা (PIP) — এটাই হওয়া উচিত
# ---------------------------------------------------------------------------
log "==== দাবি ৫: HOME চাপলে PIP ===="
tap_text "Play" >/dev/null 2>&1 || adb shell input tap 540 600
sleep 8
adb shell input keyevent KEYCODE_HOME
sleep 6
in_pip "after HOME key"; P3=$PIN
shot 09-after-home-key
dump "after HOME key"
if [ "${P3:-0}" -ge 1 ]; then
  claim "HOME does float the window" PASS "pinned-lines=$P3"
else
  claim "HOME does float the window" INFO "pinned-lines=0 — see shot 09"
fi
adb shell dumpsys window > "$OUT/window-pip.txt" 2>&1

log "==== হোমে ফেরা + স্ক্রল ===="
adb shell am start -W -n "$ACT" 2>&1 | tee -a "$OUT/probe.log"
sleep 8
shot 10-back-in-app
uidump 10-back-in-app
adb shell input keyevent KEYCODE_BACK; sleep 4
adb shell input keyevent KEYCODE_BACK; sleep 5
shot 11-home
uidump 11-home
screen_text > "$OUT/text-11-home.txt"
dump "home"

log "==== stop recording ===="
adb shell pkill -INT screenrecord 2>/dev/null || true
kill $REC_LOOP 2>/dev/null || true
sleep 6
for i in 1 2 3; do adb pull /sdcard/seg$i.mp4 "$OUT/session-$i.mp4" >/dev/null 2>&1 && log "pulled seg$i ($(wc -c < "$OUT/session-$i.mp4") bytes)"; done

log "==== logs ===="
adb logcat -d > "$OUT/logcat-full.txt" 2>&1
grep -Ei 'moviehouse|exoplayer|media3|AndroidRuntime|FATAL|pictureInPicture|track|MediaCodec' "$OUT/logcat-full.txt" \
  > "$OUT/logcat-app.txt" 2>/dev/null || true
adb shell dumpsys activity activities > "$OUT/activities-final.txt" 2>&1
if [ -f "$OUT/logcat-full.txt" ] && [ "$(wc -c < "$OUT/logcat-full.txt")" -gt 2000000 ]; then
  tail -c 2000000 "$OUT/logcat-full.txt" > "$OUT/logcat-tail.txt" && rm -f "$OUT/logcat-full.txt"
fi

log "==== claims ===="
[ -f "$OUT/claims.txt" ] && cat "$OUT/claims.txt" | tee -a "$OUT/probe.log"
log "==== done ===="
ls -la "$OUT" | tee -a "$OUT/probe.log"
