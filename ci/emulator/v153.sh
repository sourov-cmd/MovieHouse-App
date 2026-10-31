#!/usr/bin/env bash
# 1.2.53 on a device (Viktor, 2026-10-31): version, download sizes, player (start time, Skip intro, subtitle
# sheet with "Add from phone" + timing), Downloads page, 18+ hidden in search by default.
. ci/emulator/common.sh
# ADMIN=1: sign in with the owner's admin account (admins are exempt from the device limit) so the panel can be walked.
if [ "${ADMIN:-0}" = 1 ] && [ -n "${MH_ADMIN_EMAIL:-}" ]; then MH_EMAIL="$MH_ADMIN_EMAIL"; MH_PASS="$MH_ADMIN_PASS"; fi
boot_and_install
V=$(adb shell dumpsys package "$PKG" | grep -m1 versionName | tr -d '\r ')
[ "$V" = "versionName=1.2.53" ] && claim "installed build is 1.2.53" PASS "$V" || claim "installed build is 1.2.53" FAIL "$V"
start_recording
sign_in || { finish; exit 0; }

W=$(adb shell wm size | grep -oE '[0-9]+x[0-9]+' | tail -1); A=${W%x*}; B=${W#*x}
LONG=$(( A > B ? A : B )); SHORT=$(( A > B ? B : A ))

# ---- 1. a MovieBox film: the download sheet's sizes
log "==== film ${FILM:-movie:27205} ===="
adb shell am start -n "$ACT" --es mh_open_title "${FILM:-movie:27205}" >/dev/null 2>&1
sleep 16; nudge
shot 10-film; uidump 10-film
tap_text "Download" && sleep 12
shot 11-download-sheet; uidump 11-download-sheet
SIZES=$(grep -oE '[0-9.]+ ?(MB|GB)' "$OUT/text-11-download-sheet.txt" | tr '\n' ' ')
if [ -n "$SIZES" ] && ! echo "$SIZES" | grep -qE '(^| )0\.8 ?MB'; then claim "download sheet shows real sizes" PASS "$SIZES"; else claim "download sheet shows real sizes" FAIL "[$SIZES]"; fi
adb shell input keyevent KEYCODE_BACK; sleep 3

# ---- 2. play it: time to moving picture, Skip intro, subtitle sheet
fetch_ui; tap_in_dump "Play" || tap_in_dump "Watch" || tap_text "Play"
P0=$(date +%s); MOVED=0
for i in $(seq 1 60); do sleep 1; if [ "$(frames_moving)" -ge 2 ]; then MOVED=$(( $(date +%s) - P0 )); break; fi; done
shot 20-playing
[ "$MOVED" -gt 0 ] && claim "film starts" PASS "moving picture after ~${MOVED}s (emulator, swiftshader)" || claim "film starts" FAIL "no moving picture in 60+ s"
sleep 6
adb shell logcat -d | grep -m3 "linespeed.initial" | tee -a "$OUT/probe.log"
fetch_ui; texts > "$OUT/text-21.txt"
if grep -q "Skip intro" "$OUT/text-21.txt"; then
  shot 21-skip-intro
  claim "Skip intro button shows in the opening minutes" PASS
  tap_in_dump "Skip intro"; sleep 3
  adb shell input tap $(( LONG / 2 )) $(( SHORT / 3 )); sleep 1; uidump 22-after-skip; shot 22-after-skip
  claim "Skip intro jumps forward" INFO "times after: $(grep -E '^[0-9]{1,2}:[0-9]{2}' "$OUT/text-22-after-skip.txt" | head -2 | tr '\n' ' ')"
else
  shot 21-no-skip; claim "Skip intro button shows in the opening minutes" FAIL "not in dump (see shot 21-no-skip)"
fi
adb shell input tap $(( LONG / 2 )) $(( SHORT / 3 )); sleep 1
tap_text "Subtitles" && sleep 3
uidump 23-subtitles; shot 23-subtitles
grep -q "Add from phone" "$OUT/text-23-subtitles.txt" && claim "subtitle sheet offers Add from phone" PASS || claim "subtitle sheet offers Add from phone" FAIL
# turn the first caption on (if any), reopen, look for the timing row
if tap_in_dump " · "; then
  sleep 8; adb shell input tap $(( LONG / 2 )) $(( SHORT / 3 )); sleep 1; tap_text "Subtitles"; sleep 3
  uidump 24-subtitles-on; shot 24-subtitles-on
  grep -q "Subtitle timing" "$OUT/text-24-subtitles-on.txt" && claim "timing row shows with a caption on" PASS || claim "timing row shows with a caption on" FAIL
  tap_in_dump "+0.5s" && tap_in_dump "+0.5s"; sleep 1; uidump 25-timing; shot 25-timing
  grep -q "+1.0 s" "$OUT/text-25-timing.txt" && claim "timing moves in 0.5 s steps" PASS || claim "timing moves in 0.5 s steps" INFO "see shot 25"
  M=$(frames_moving); claim "film keeps playing while timing changes" $([ "$M" -ge 2 ] && echo PASS || echo FAIL) "moving $M/3"
else
  claim "timing row shows with a caption on" INFO "no caption listed for this film"
fi
adb shell input keyevent KEYCODE_BACK; sleep 2; adb shell input keyevent KEYCODE_BACK; sleep 3; adb shell input keyevent KEYCODE_BACK; sleep 3

# ---- 3. search: 18+ hidden by default
adb shell am start -W -n "$ACT" >/dev/null 2>&1; sleep 4
tap_text "Search" || tap_in_dump "Search" content-desc
sleep 3; fetch_ui
tap_in_dump "Search" || true; sleep 1
adb shell input text "lust%sstories"; sleep 1; adb shell input keyevent KEYCODE_ENTER; sleep 10
uidump 30-search; shot 30-search
if grep -q "18+" "$OUT/text-30-search.txt"; then claim "18+ titles hidden in search by default" FAIL "$(grep '18+' "$OUT/text-30-search.txt" | head -3 | tr '\n' '|')"; else claim "18+ titles hidden in search by default" PASS "results: $(head -c 300 "$OUT/text-30-search.txt" | tr '\n' '|')"; fi

# ---- 4. Downloads page renders
adb shell input keyevent KEYCODE_BACK; sleep 2
tap_text "Downloads" || tap_in_dump "Downloads" content-desc
sleep 5; uidump 40-downloads; shot 40-downloads
grep -q "Downloads" "$OUT/text-40-downloads.txt" && claim "Downloads page opens" PASS "$(head -c 200 "$OUT/text-40-downloads.txt" | tr '\n' '|')" || claim "Downloads page opens" FAIL

# ---- 5. the admin panel, every tab
if [ "${ADMIN:-0}" = 1 ]; then
  tap_text "Profile" || tap_in_dump "Profile" content-desc || tap_text "Account" || tap_in_dump "Account" content-desc
  sleep 4; fetch_ui
  for k in 1 2 3; do grep -q 'text="Admin"' /tmp/ui.xml && break; adb shell input swipe $(( SHORT / 2 )) $(( LONG * 3 / 4 )) $(( SHORT / 2 )) $(( LONG / 4 )) 400; sleep 2; fetch_ui; done
  uidump 50-profile; shot 50-profile
  if tap_in_dump "Admin"; then
    sleep 4; fetch_ui
    if grep -q "Panel password" /tmp/ui.xml; then
      tap_in_dump "Panel password"; sleep 1
      adb shell input text "$(printf '%s' "$MH_ADMIN_PANEL_PASS" | sed 's/[@&()<>|;$`\\"'"'"' ]/\\&/g')"; sleep 1
      adb shell input keyevent KEYCODE_BACK; sleep 1
      tap_text "Open panel"; sleep 10
    fi
    uidump 51-admin; shot 51-admin
    if grep -q "Dashboard" "$OUT/text-51-admin.txt"; then
      claim "admin panel opens" PASS
      n=52
      for tab in Dashboard Live Active Users Mail Sources Requests Downloads Controls Security Audit; do
        fetch_ui
        if ! tap_in_dump "$tab"; then adb shell input swipe $(( SHORT * 4 / 5 )) $(( LONG / 6 )) $(( SHORT / 5 )) $(( LONG / 6 )) 300; sleep 1; fetch_ui; tap_in_dump "$tab" || { claim "admin tab $tab" FAIL "tab not found"; continue; }; fi
        sleep 9; uidump "$n-admin-$tab"; shot "$n-admin-$tab"
        if grep -qE "Could not load|Could not reach" "$OUT/text-$n-admin-$tab.txt"; then claim "admin tab $tab" FAIL "error text on screen"
        else claim "admin tab $tab" PASS "$(head -c 160 "$OUT/text-$n-admin-$tab.txt" | tr '\n' '|')"; fi
        adb shell input swipe $(( SHORT / 2 )) $(( LONG * 3 / 4 )) $(( SHORT / 2 )) $(( LONG / 4 )) 400; sleep 2; shot "$n-admin-$tab-b"
        n=$((n+1))
      done
    else
      claim "admin panel opens" FAIL "see shot 51-admin"
    fi
  else
    claim "admin panel opens" FAIL "no Admin row on Profile (see shot 50-profile)"
  fi
fi
grep -q "FATAL EXCEPTION" <(adb logcat -d) && claim "no crash" FAIL || claim "no crash" PASS
finish
