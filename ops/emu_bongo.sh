# Bongo Live TV grid walk: installs the owner's Bongo APK in the emulator and
# screenshots its first screens and channel grid — the side-by-side card proof
# for the Live TV logo tiles. No login: whatever gate the app shows is itself
# photographed as evidence.
set +e
mkdir -p shots
adb install -r -g ops/bongo_live_tv_2.0.8.apk
adb shell monkey -p tv.bongolive -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
sleep 10
adb exec-out screencap -p > shots/b1-first.png
# dismiss common first-run affordances if present
for t in "Skip" "SKIP" "Later" "Guest" "Continue as guest" "Not now" "Got it" "Allow"; do
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > shots/ui.xml 2>/dev/null
  Y=$(python3 -c "
import re,sys
x=open('shots/ui.xml').read()
m=re.search(r'text=\"$t\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"', x) or re.search(r'content-desc=\"$t\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"', x)
print((int(m.group(2))+int(m.group(4)))//2 if m else '')" 2>/dev/null)
  X=$(python3 -c "
import re,sys
x=open('shots/ui.xml').read()
m=re.search(r'text=\"$t\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"', x) or re.search(r'content-desc=\"$t\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"', x)
print((int(m.group(1))+int(m.group(3)))//2 if m else '')" 2>/dev/null)
  if [ -n "$X" ] && [ -n "$Y" ]; then adb shell input tap $X $Y; sleep 3; fi
done
adb exec-out screencap -p > shots/b2-after-gate.png
# try to reach a channel grid: tap Live TV / Channels / TV entries if labelled
for t in "Live TV" "Channels" "TV" "Live" "All Channels"; do
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb shell cat /sdcard/ui.xml > shots/ui.xml 2>/dev/null
  Y=$(python3 -c "
import re,sys
x=open('shots/ui.xml').read()
m=re.search(r'text=\"$t\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"', x)
print((int(m.group(2))+int(m.group(4)))//2 if m else '')" 2>/dev/null)
  X=$(python3 -c "
import re,sys
x=open('shots/ui.xml').read()
m=re.search(r'text=\"$t\"[^>]*bounds=\"\[(\d+),(\d+)\]\[(\d+),(\d+)\]\"', x)
print((int(m.group(1))+int(m.group(3)))//2 if m else '')" 2>/dev/null)
  if [ -n "$X" ] && [ -n "$Y" ]; then adb shell input tap $X $Y; sleep 4; break; fi
done
adb exec-out screencap -p > shots/b3-grid.png
adb shell input swipe 540 1500 540 700 600; sleep 2
adb exec-out screencap -p > shots/b4-grid-scrolled.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
adb shell cat /sdcard/ui.xml > shots/b-ui.xml 2>/dev/null
adb shell pidof tv.bongolive > shots/b-pid.txt 2>/dev/null
echo DONE
