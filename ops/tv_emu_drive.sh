#!/usr/bin/env bash
# TV emulator walk (owner asked 2026-11-25: TV app screenshots from the
# Homepage onward — until now only the phone app was ever walked).
# Runs inside reactivecircus/android-emulator-runner on an Android TV AVD.
# The TV UI is remote-driven, so this walk is DPAD keyevents, not taps:
#   UP 19  DOWN 20  LEFT 21  RIGHT 22  CENTER 23  BACK 4
# A screenshot lands after every step, so a focus miss is visible in the
# published shots instead of silently producing a wrong "pass".
# Login uses the same repo secrets as the phone walk (MH_EMU_EMAIL /
# MH_EMU_PASSWORD) — the TV app gates everything behind sign-in
# (Welcome -> Login -> Main), exactly like a real TV on first boot.
set -u
mkdir -p shots

shot() { adb exec-out screencap -p > "shots/$1.png" 2>/dev/null; echo "shot: $1"; }
dump() { adb shell uiautomator dump /sdcard/dump.xml >/dev/null 2>&1; adb exec-out cat /sdcard/dump.xml > "shots/$1.xml" 2>/dev/null || true; }
key() { adb shell input keyevent "$1"; sleep "${2:-1}"; }

APK=$(ls tv/build/outputs/apk/debug/tv-debug.apk 2>/dev/null || ls app/build/outputs/apk/debug/app-debug.apk 2>/dev/null)
PKG=dev.sourovstore.moviehouse.tv.test
echo "installing: $APK (package $PKG)"
adb install -r "$APK" || adb install -r -d "$APK"
adb shell am start -n "$PKG/dev.sourovstore.moviehouse.tv.TvActivity"
sleep 14
shot tv01-welcome; dump tv01-welcome

# Welcome -> Start (the screen auto-focuses its Start button) -> Login.
key 23 3
shot tv02-login-email; dump tv02-login-email

if [ -n "${MH_EMU_EMAIL:-}" ] && [ -n "${MH_EMU_PASSWORD:-}" ]; then
  echo "tv emu login: signing in"
  # Stage EMAIL: the field takes focus on its own; type, then DOWN moves
  # to the Continue button (the screen wires fieldFocus.down = submitFocus).
  adb shell input text "$MH_EMU_EMAIL"
  sleep 1
  shot tv02b-email-filled
  key 20 1
  key 23 5
  shot tv03-login-password; dump tv03-login-password
  # Stage PASSWORD: same shape — type, DOWN, CENTER on "Sign in".
  adb shell input text "$MH_EMU_PASSWORD"
  sleep 1
  key 20 1
  key 23 10
else
  echo "tv emu login: no secrets in this run, stopping at the login screen"
fi

# Home, from the top.
shot tv04-home; dump tv04-home
key 20 2
shot tv05-home-rail

# To the nav rail, then LIVE (second entry, right under HOME), then in.
key 21 1; key 21 1; key 21 1
key 20 1
shot tv06-nav-live; dump tv06-nav-live
key 23 6
shot tv07-live-sports; dump tv07-live-sports

# Hub: up to the chip row, RIGHT to the TV chip, in.
key 19 1; key 19 1; key 22 1
shot tv08-tv-chip
key 23 6
shot tv09-live-tv-pro; dump tv09-live-tv-pro

# Down past the source/category chips into the channel grid, open the
# first channel, let it settle, shoot the player twice.
key 20 1; key 20 1
shot tv10-grid-focus
key 23 18
shot tv11-tv-player; dump tv11-tv-player
sleep 10
shot tv12-tv-player-late

# Back to the hub, over to the Sports chip, into the first event's own
# channel panel, and play its first channel.
key 4 4
key 19 1; key 19 1; key 21 1; key 23 6
shot tv13-sports-again; dump tv13-sports-again
key 20 1; key 20 1; key 23 4
shot tv14-event-channels; dump tv14-event-channels
key 23 18
shot tv15-match-player
sleep 8
shot tv16-match-player-late

echo "tv walk done"
ls -la shots
