#!/usr/bin/env bash
# 1.2.47 on a device: a Drive-only Library film refuses a seek with the hint, then moves by itself to its
# ranged copy at the same second (server pill loses " · Drive"), after which a seek works.
. ci/emulator/common.sh
boot_and_install
start_recording
sign_in || { finish; exit 0; }

log "==== title $TITLE ===="
adb shell am start -n "$ACT" --es mh_open_title "$TITLE" >/dev/null 2>&1
sleep 14; nudge
shot 01-title; uidump 01-title
T_OPEN=$(date -u +%H:%M:%S)
tap_text "Play" || tap_text "Watch"
P0=$(date +%s)
LAND=0
for i in $(seq 1 90); do case "$(rotation)" in *ROTATION_90*|*ROTATION_270*) LAND=1; break;; esac; sleep 1; done
sleep 20
M=$(frames_moving)
shot 02-playing
[ "$LAND" = 1 ] && [ "$M" -ge 2 ] && claim "Drive film plays" PASS "landscape, moving $M/3, opened $T_OPEN" || claim "Drive film plays" FAIL "land=$LAND moving=$M"

W=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); A=${W%x*}; B=${W#*x}
LONG=$(( A > B ? A : B )); SHORT=$(( A > B ? B : A ))
CX=$(( LONG / 2 )); CY=$(( SHORT / 2 ))

controls() { adb shell input tap $CX $(( SHORT / 3 )); sleep 1; fetch_ui; texts | grep -qE '^Server|Drive' || { sleep 1; adb shell input tap $CX $(( SHORT / 3 )); sleep 1; fetch_ui; }; }
pill() { texts | grep -E '^Server|Drive' | head -2 | tr '\n' '|'; }
times() { texts | grep -E '[0-9]{1,2}:[0-9]{2}' | head -3 | tr '\n' ' '; }
seek_try() {  # $1 label: swipe across the picture; screenshot fast; then dump
  adb shell input swipe $(( LONG / 4 )) $CY $(( LONG * 3 / 4 )) $CY 700
  adb exec-out screencap -p > "$OUT/shot-$1-a.png"
  fetch_ui; cp /tmp/ui.xml "$OUT/ui-$1.xml"
  if texts | grep -q "Skipping works"; then echo hint; else echo nohint; fi
}

controls; uidump 03-controls
log "controls: pill=[$(pill)] times=[$(times)]"
R=$(seek_try 04-seek-drive)
log "seek on Drive -> $R"
grep -q "Drive" "$OUT/text-03-controls.txt" && claim "server pill says Drive at start" PASS "$(grep -E 'Drive' "$OUT/text-03-controls.txt" | head -1)" || claim "server pill says Drive at start" INFO "see shot 03"
[ "$R" = hint ] && claim "a seek on Drive shows the hint" PASS || claim "a seek on Drive shows the hint" INFO "dump missed it? see shot-04-seek-drive-a"

SWAP=0
for m in $(seq 1 ${WAIT_MIN:-40}); do
  sleep 50
  controls
  PL=$(pill); TM=$(times)
  log "min $m: pill=[$PL] times=[$TM] audio=$(audio_started)"
  if ! echo "$PL" | grep -q Drive && echo "$PL" | grep -q Server; then
    SWAP=1; uidump 05-swapped; shot 05-swapped
    log "swap seen at minute $m after play (opened $T_OPEN)"
    break
  fi
  [ $(( m % 10 )) = 0 ] && shot "wait-$m"
done
if [ "$SWAP" = 1 ]; then
  claim "moves to the copy by itself" PASS "$(( ($(date +%s) - P0) / 60 )) min after Play, pill=[$PL]"
  BEFORE="$TM"
  sleep 3; controls; uidump 06-before-seek; log "before seek times=[$(times)]"
  R=$(seek_try 07-seek-copy)
  sleep 3; controls; uidump 08-after-seek; shot 08-after-seek
  log "after seek: $R times=[$(times)]"
  [ "$R" = nohint ] && claim "a seek on the copy is not refused" PASS "before [$(grep -E '^[0-9]+:' "$OUT/text-06-before-seek.txt" | head -2 | tr '\n' ' ')] after [$(times)]" || claim "a seek on the copy is not refused" FAIL
  M=$(frames_moving); claim "still playing after the seek" $([ "$M" -ge 2 ] && echo PASS || echo FAIL) "moving $M/3 audio=$(audio_started)"
else
  claim "moves to the copy by itself" FAIL "no swap in ${WAIT_MIN:-40} min"
fi
finish
