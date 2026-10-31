#!/usr/bin/env bash
# Shared helpers for the on-device checks: boot, install the signed APK, get past onboarding, sign in.
set -uo pipefail
OUT=proof-out
mkdir -p "$OUT"
PKG=dev.sourovstore.moviehouse
ACT="$PKG/dev.sourovstore.moviehouse.MainActivity"
. ci/emulator/run.env

log() { echo "[$(date -u +%H:%M:%S)] $*" | tee -a "$OUT/probe.log"; }
claim() { printf '%-50s %-5s %s\n' "$1" "$2" "${3:-}" >> "$OUT/claims.txt"; log "CLAIM $1 = $2 ${3:-}"; }
shot() { adb exec-out screencap -p > "$OUT/shot-$1.png" 2>/dev/null; log "shot $1"; }
fetch_ui() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb shell cat /sdcard/ui.xml > /tmp/ui.xml 2>/dev/null; }
uidump() { fetch_ui; cp /tmp/ui.xml "$OUT/ui-$1.xml"; texts > "$OUT/text-$1.txt"; }
texts() { tr '>' '\n' < /tmp/ui.xml 2>/dev/null | grep -o 'text="[^"]*"' | sed -E 's/text="([^"]*)"/\1/' | grep -v '^$'; }
center_of() {  # center_of <needle> [attr] -> "x y" from /tmp/ui.xml
  local line b
  line=$(tr '>' '\n' < /tmp/ui.xml | grep -i "${2:-text}=\"[^\"]*$1[^\"]*\"" | head -1)
  [ -z "$line" ] && return 1
  b=$(echo "$line" | grep -o 'bounds="\[[0-9]*,[0-9]*\]\[[0-9]*,[0-9]*\]"' | head -1 | sed -E 's/bounds="\[([0-9]+),([0-9]+)\]\[([0-9]+),([0-9]+)\]"/\1 \2 \3 \4/')
  [ -z "$b" ] && return 1
  set -- $b; echo "$(( ($1+$3)/2 )) $(( ($2+$4)/2 ))"
}
tap_in_dump() { local c; c=$(center_of "$1" "${2:-text}") || return 1; adb shell input tap $c; log "tap '$1' at $c"; }
tap_text() { fetch_ui; tap_in_dump "$1" || tap_in_dump "$1" content-desc || { log "NOT FOUND: $1"; return 1; }; }
nudge() { fetch_ui; local t hit=0; for t in "Wait" "Not now" "Maybe later" "Got it" "Allow" "Later" "Skip" "No thanks"; do tap_in_dump "$t" && { hit=1; sleep 2; }; done; [ $hit = 1 ] && sleep 2; return 0; }
rotation() { adb shell dumpsys window 2>/dev/null | grep -m1 -oE 'mRotation=[A-Z0-9_]+'; }
audio_started() { adb shell dumpsys audio 2>/dev/null | grep -c 'state:started'; }
frames_moving() { local d=0 i; adb exec-out screencap -p > /tmp/f0.png; for i in 1 2 3; do sleep 2; adb exec-out screencap -p > /tmp/f$i.png; cmp -s /tmp/f$((i-1)).png /tmp/f$i.png || d=$((d+1)); done; echo $d; }

boot_and_install() {
  adb wait-for-device
  adb shell 'while [ -z "$(getprop sys.boot_completed)" ]; do sleep 1; done'
  log "android $(adb shell getprop ro.build.version.release | tr -d '\r') $(adb shell wm size | tr -d '\r')"
  local i
  for i in $(seq 1 60); do adb shell dumpsys connectivity 2>/dev/null | grep -q VALIDATED && break; sleep 5; done
  log "network validated after $((i*5))s"
  APK=$(ls apk/*.apk | head -1)
  log "apk $APK $(sha256sum "$APK" | cut -c1-16)"
  adb install -r "$APK" 2>&1 | tee -a "$OUT/probe.log"
  adb shell dumpsys package "$PKG" | grep -E 'versionName|versionCode' | head -2 | tee -a "$OUT/probe.log"
  adb shell settings put global window_animation_scale 1 >/dev/null 2>&1 || true
  adb logcat -c
}

start_recording() { ( for i in 1 2 3 4 5 6 7 8 9 10 11 12 13 14 15 16; do adb shell screenrecord --bit-rate 1500000 --time-limit 180 /sdcard/seg$i.mp4; done ) & REC_LOOP=$!; }
stop_recording() {
  adb shell pkill -INT screenrecord 2>/dev/null || true; kill $REC_LOOP 2>/dev/null || true; sleep 5
  local i; for i in $(seq 1 16); do adb pull /sdcard/seg$i.mp4 "$OUT/rec-$i.mp4" >/dev/null 2>&1 || break; done
}

# type_into <field label> <text> [secret]: clear the field, type, and wait until the emulator has typed it all —
# swiftshader types ~2 letters a second, so a fixed sleep cut "thesourovbd@gmail.com" to "thesourovbd@gm" and each
# retry appended to what was left (lab run 41157201077). A secret field shows dots, so it waits by length instead.
type_into() {
  local label="$1" txt="$2" secret="${3:-}" i esc
  fetch_ui; tap_in_dump "$label" || return 1; sleep 2
  adb shell input keyevent KEYCODE_MOVE_END
  adb shell input keyevent $(for i in $(seq 1 60); do printf 'KEYCODE_DEL '; done); sleep 2
  esc=$(printf '%s' "$txt" | sed 's/[@&()<>|;$`\\"'"'"' ]/\\&/g')
  adb shell input text "$esc"
  if [ -n "$secret" ]; then sleep $(( ${#txt} + 6 ))
  else for i in $(seq 1 60); do sleep 2; fetch_ui; grep -qF "text=\"$txt\"" /tmp/ui.xml && { log "typed into '$label' after $((i*2))s"; break; }; done; fi
  adb shell input keyevent KEYCODE_BACK; sleep 1
}

sign_in() {  # onboarding -> sign in with MH_EMAIL / MH_PASS; claims when the bottom bar is up
  adb shell am start -W -n "$ACT" >/dev/null 2>&1; sleep 15
  shot 00-launch; uidump 00-launch
  local round
  for round in $(seq 1 10); do
    nudge
    fetch_ui
    if grep -q 'text="Home"' /tmp/ui.xml && grep -q 'text="Downloads"' /tmp/ui.xml; then
      # signed in already? the account entry decides; we try the Sign in route below only if the app asks
      if ! grep -qi 'Sign in or create' /tmp/ui.xml; then claim "app shell up" PASS "round $round"; return 0; fi
    fi
    if tap_in_dump "Get Started"; then sleep 6; continue; fi
    if grep -qi 'Email address' /tmp/ui.xml && ! grep -qi 'text="Password"' /tmp/ui.xml; then
      type_into "Email address" "$MH_EMAIL"
      tap_text "Continue"; sleep 10; continue
    fi
    if grep -q 'text="Password"' /tmp/ui.xml; then
      type_into "Password" "$MH_PASS" secret
      tap_text "Sign in"; sleep 12; continue
    fi
    tap_in_dump "Sign in" || tap_in_dump "Account" content-desc || true
    sleep 5
  done
  shot 00-signin-failed; uidump 00-signin-failed
  claim "app shell up and signed in" FAIL "see shot 00-signin-failed"
  return 1
}

finish() {
  stop_recording
  adb logcat -d > "$OUT/logcat-full.txt" 2>&1
  grep -Ei 'moviehouse|exoplayer|media3|AndroidRuntime|FATAL' "$OUT/logcat-full.txt" | tail -3000 > "$OUT/logcat-app.txt" || true
  [ "$(wc -c < "$OUT/logcat-full.txt")" -gt 3000000 ] && { tail -c 3000000 "$OUT/logcat-full.txt" > "$OUT/logcat-tail.txt"; rm -f "$OUT/logcat-full.txt"; }
  log "==== claims ===="; cat "$OUT/claims.txt" 2>/dev/null | tee -a "$OUT/probe.log"
}
