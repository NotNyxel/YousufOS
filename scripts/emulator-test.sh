#!/bin/bash
# Starts YousufOS on a running Android TV emulator (built with YOUSUFOS_TRY=1: like a release, but this script may look inside), once as the web version and
# once in Falcon Mode, goes through the pages, plays a game and keeps pictures and numbers.
# scripts/emulator-test.sh app.apk out/
set -u
APK=$1; OUT=$2; P=com.nyxel.yousufos; mkdir -p "$OUT"; BAD=0
shot() { adb exec-out screencap -p > "$OUT/$1.png"; [ "$(stat -c %s "$OUT/$1.png")" -gt 40000 ] || { echo "$1: EMPTY SCREEN"; BAD=1; }; }
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.35; done; }
alive() { sleep "$2"; local p; p=$(adb shell pidof $P | tr -d '\r'); echo "$1: pid ${p:-GONE}"; [ -n "$p" ] || BAD=1; }
mem() { echo "$1: $(adb shell dumpsys meminfo $P | grep -E 'TOTAL PSS' | tr -s ' ')"; adb shell ps -A -o RSS,NAME | grep -iE "$P|webview|sandboxed" | sed "s/^/  $1 /"; }
conf() { adb shell am force-stop $P; printf '%s' "$1" | adb shell "run-as $P sh -c 'cat > config.json'"; }
start() { adb logcat -c; adb shell am start -W -n $P/.MainActivity | grep -E "TotalTime|Error"; }
adb shell setprop log.tag.YousufOS DEBUG
unzip -l "$APK" | grep -E "dexopt|classes"
adb install -r -g "$APK" > /dev/null; adb shell settings put global window_animation_scale 1 > /dev/null
echo "--- the first start, as the web version"
start; alive web 25; shot web-first; adb shell run-as $P ls falcon.on 2>&1 | head -1
conf '{"language":"en","layout":"classic","setup":{"done":true},"updates":{"auto":false}}'
start; alive web 100; shot web-home; mem web; adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -20
echo "--- Falcon Mode"
conf '{"language":"en","layout":"cinema","setup":{"done":true},"updates":{"auto":false},"screensaver":{"timeout":0},"experimental":{"falcon":true}}'
start; alive falcon 12; shot falcon-home; adb shell run-as $P ls falcon.on; mem falcon
key DPAD_UP DPAD_UP; sleep 0.5; key DPAD_RIGHT; sleep 2; shot falcon-livetv
key DPAD_RIGHT; sleep 1; shot falcon-apps; key DPAD_RIGHT DPAD_DOWN; sleep 4; shot falcon-games
adb forward tcp:8687 tcp:8687 > /dev/null
CODE=$(adb logcat -d -s YousufOS | grep -oE "games [0-9]{4}" | tail -1 | cut -d' ' -f2); echo "code ${CODE:-none}"
HERE=$(adb shell ip -4 -o addr show | grep -vE " lo |127\.0" | grep -oE "inet [0-9.]+" | head -1 | cut -d' ' -f2)
echo "the page at $HERE: $(adb shell "printf 'GET / HTTP/1.1\r\nHost: tv\r\n\r\n' | nc -w 4 $HERE 8687" | grep -iE "^HTTP|^Connection|<title>" | tr -d '\r' | tr '\n' ' ')"; sleep 1; shot falcon-knocked
if [ -n "$CODE" ]; then
  adb shell dumpsys gfxinfo $P reset > /dev/null
  (T=32 OUT=$OUT timeout 60 python3 "$(dirname "$0")/play-test.py" "$CODE" football 3 1) & sleep 14; shot falcon-football; sleep 8; shot falcon-football2; wait
  adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky frames|percentile" | head -8; mem playing; alive playing 1
fi
adb logcat -d -s YousufOS | grep "from before"; key BACK BACK; sleep 1; key BACK BACK; sleep 1; key HOME; adb shell am start -n $P/.MainActivity > /dev/null; sleep 2; shot falcon-back
echo "--- recording"
conf '{"language":"en","layout":"classic","setup":{"done":true},"updates":{"auto":false},"screensaver":{"timeout":0},"experimental":{"falcon":true}}'
start; alive recording 14; R=/sdcard/Android/data/$P/files/Recordings
key DPAD_LEFT DPAD_DOWN DPAD_RIGHT; sleep 6; shot live-list; key 185; sleep 1; shot live-menu; key DPAD_DOWN DPAD_CENTER; sleep 1; shot live-times; key DPAD_CENTER; sleep 3; shot live-said; sleep 45
adb shell "ls -la $R/*; cat $R/*/rec.json"; adb shell dumpsys activity services $P | grep -E "RecService|isForeground" | head -4
key DPAD_LEFT; key DPAD_UP; sleep 2; shot live-recordings; key DPAD_RIGHT 185; sleep 1; shot live-recmenu; key DPAD_DOWN DPAD_CENTER; sleep 6; adb shell "cat $R/*/rec.json"; key DPAD_CENTER; sleep 7; shot live-playing; key BACK; sleep 4; shot live-after
adb logcat -d | grep -E "FATAL|AndroidRuntime" | head -20; adb shell am force-stop $P
echo "--- switched off again, by its own switch"
conf '{"language":"en","layout":"classic","setup":{"done":true},"updates":{"auto":false},"screensaver":{"timeout":0},"experimental":{"falcon":true}}'
start; alive falcon 10; shot falcon-classic; A=$(adb shell pidof $P)
# The news goes by along the bottom: two pictures of it, and how much work that is.
sleep 5; adb shell dumpsys gfxinfo $P reset > /dev/null; sleep 6; echo "the news:"; adb shell dumpsys gfxinfo $P | grep -E "Total frames|percentile" | head -5; shot falcon-news
adb shell dumpsys gfxinfo $P reset > /dev/null; key DPAD_LEFT; sleep 1
# Down the menu quickly: every page is there with the highlight.
for i in livetv apps games prayer quran cameras news; do adb shell input keyevent DPAD_DOWN; adb exec-out screencap -p > "$OUT/menu-$i.png"; done
for i in 1 2 3 4 5 6 7; do adb shell input keyevent DPAD_UP; done; for i in 1 2 3 4 5 6 7; do adb shell input keyevent DPAD_DOWN; done; for i in 1 2 3 4 5 6 7; do adb shell input keyevent DPAD_UP; done
echo "the menu:"; adb shell dumpsys gfxinfo $P | grep -E "Total frames|Janky frames|percentile" | head -6
sleep 1; for i in 1 2 3 4 5; do key DPAD_DOWN; sleep 0.5; done; sleep 2; shot falcon-quran
key DPAD_RIGHT; sleep 1; adb shell dumpsys gfxinfo $P reset > /dev/null
for i in 1 2 3 4 5 6 7 8 9; do adb shell input keyevent DPAD_DOWN; done; for i in 1 2 3 4 5 6 7 8 9; do adb shell input keyevent DPAD_UP; done
echo "a long list:"; adb shell dumpsys gfxinfo $P | grep -E "Total frames|percentile" | head -5
key BACK; sleep 1; key DPAD_CENTER; sleep 2; key DPAD_CENTER; sleep 4; shot falcon-reader; key BACK; sleep 1; key BACK; sleep 1; for i in 1 2 3 4; do key DPAD_DOWN; done; sleep 1; key DPAD_CENTER; sleep 1; shot falcon-settings; for i in $(seq 1 24); do key DPAD_DOWN; done; sleep 1; key DPAD_RIGHT; shot falcon-switch; key DPAD_CENTER
alive switched 18; B=$(adb shell pidof $P); echo "before $A after $B"; shot switched; adb shell run-as $P sh -c "'grep -o \"falcon.:[a-z]*\" config.json; ls falcon.on'" 2>&1
adb logcat -d > "$OUT/logcat.txt"; adb logcat -d -s YousufOS | tail -30; echo "--- crashes"; grep -E "FATAL EXCEPTION|Fatal signal" -A 12 "$OUT/logcat.txt" | head -60
grep -qE "FATAL EXCEPTION|Fatal signal" "$OUT/logcat.txt" && BAD=1
exit $BAD
