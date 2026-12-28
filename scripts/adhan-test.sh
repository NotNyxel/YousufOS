#!/bin/bash
# A channel is on when it's time for a prayer: does it carry on by itself after the Adhan and the dua?
# scripts/adhan-test.sh app.apk out/
set -u
APK=$1; OUT=$2; P=com.nyxel.yousufos; mkdir -p "$OUT" /tmp/hls; BAD=0
shot() { adb exec-out screencap -p > "$OUT/$1.png"; }
key() { for k in "$@"; do adb shell input keyevent "$k"; sleep 0.4; done; }
top() { adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -1 | grep -oE "[A-Za-z]+Activity" | tail -1; }
(ffmpeg -loglevel error -re -f lavfi -i testsrc2=size=1280x720:rate=25 -f lavfi -i sine=440 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -g 50 -c:a aac -f hls -hls_time 2 -hls_list_size 6 -hls_flags delete_segments /tmp/hls/a.m3u8 > /dev/null 2>&1 &)
(cd /tmp/hls && python3 -m http.server 8099 > /dev/null 2>&1 &)
adb install -r -g "$APK" > /dev/null
# The clock can't be set here, so it's a place where it's noon in a moment (4 minutes for each degree).
place() { python3 -c "
import time; t=time.gmtime(time.time()+${1}); m=t.tm_hour*60+t.tm_min+t.tm_sec/60; print(round((724.9-m)/4,3))"; }
C='{"language":"en","layout":"classic","setup":{"done":true},"updates":{"auto":false},"screensaver":{"timeout":0},"experimental":{"falcon":true},"adhan":{"enabled":true,"voice":"'${VOICE:-dubai}'","dua":true,"duaStay":10},"location":{"mode":"manual","country":"AE","city":"Sharjah","lat":25.3463,"lng":LNG,"label":"Noon"},"iptv":{"v13":true,"source":"fav","preview":"picture","favorites":[{"name":"Alpha","url":"http://10.0.2.2:8099/a.m3u8","logo":""},{"name":"Bravo","url":"http://10.0.2.2:8099/a.m3u8?b","logo":""}]}}'
round() { # name, what's pressed during the Adhan
  adb shell am force-stop $P; printf '%s' "${C/LNG/$(place 80)}" | adb shell "run-as $P sh -c 'cat > config.json'"
  adb logcat -c
  adb shell am start -W -n $P/.MainActivity | grep -E "Error"; sleep 16
  key DPAD_LEFT DPAD_DOWN DPAD_RIGHT; sleep 7; shot "$1-list"; key DPAD_CENTER; sleep 7; shot "$1-channel"; echo "$1: watching in $(top) at $(adb shell date +%T)"
  local i; for i in $(seq 1 40); do [ "$(top)" = MainActivity ] && break; sleep 3; done
  [ "$(top)" = MainActivity ] || { echo "$1: NO ADHAN"; BAD=1; }
  sleep 5; shot "$1-adhan"; echo "$1: the Adhan in $(top) at $(adb shell date +%T)"
  if [ -n "$2" ]; then key $2; fi
  for i in $(seq 1 60); do [ "$(top)" != MainActivity ] && break; sleep 6; [ $((i % 12)) = 0 ] && shot "$1-wait$i"; done
  sleep 6; shot "$1-after"; echo "$1: afterwards in $(top) at $(adb shell date +%T)"; [ "$(top)" = TunerActivity ] || BAD=1
  key BACK; sleep 5; shot "$1-back"; echo "$1: Back leads to $(top)"
  adb logcat -d | grep -E "FATAL|AndroidRuntime|Trail|YousufOS:" | tail -20
}
round stopped DPAD_CENTER
round itself ""
adb logcat -d | grep -E "FATAL EXCEPTION" -A 12 && BAD=1
exit $BAD
