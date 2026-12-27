#!/usr/bin/env bash
# Runs inside the emulator workflow: resumes a prepared game against each engine and waits for its reply.
set -uo pipefail
APP=com.chessheroz.offline
PREFS=chess_heroz_preferences.xml
mkdir -p shots
adb() { timeout 60 "$(type -P adb)" "$@"; }   # never hang when the emulator goes away
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
failed=0
for engine in berserk clover stockfish; do
  adb get-state >/dev/null || { echo "The emulator is gone"; free -m; exit 1; }
  adb shell am force-stop $APP
  cat > "/tmp/$PREFS" <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
  <string name="opponent">$engine</string>
  <int name="difficulty" value="2" />
  <boolean name="voice_announcements" value="false" />
  <string name="saved_game">e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1</string>
  <string name="saved_seats">YOU,$engine,600000,600000,false</string>
</map>
XML
  adb push "/tmp/$PREFS" "/data/local/tmp/$PREFS" >/dev/null
  adb shell chmod 644 "/data/local/tmp/$PREFS"
  adb shell run-as $APP mkdir -p shared_prefs
  adb shell run-as $APP cp "/data/local/tmp/$PREFS" "shared_prefs/$PREFS"
  adb shell am start -W -n $APP/.MainActivity >/dev/null
  sleep 6
  read -r w h < <(adb shell wm size | tail -1 | sed 's/.*: //; s/x/ /')
  adb exec-out screencap -p > "shots/$engine-1-home.png"
  adb shell input tap $((w / 2)) $((h * 69 / 100))   # CONTINUE GAME
  sleep 5
  adb exec-out screencap -p > "shots/$engine-2-thinking.png"
  adb shell ps -A | grep -i "lib$engine" || true
  moves=9
  for _ in $(seq 1 30); do
    sleep 1
    moves=$(adb shell run-as $APP cat "shared_prefs/$PREFS" | grep 'saved_game' | sed 's/.*">//; s/<.*//' | wc -w)
    [ "$moves" -ge 10 ] && break
  done
  sleep 1
  adb exec-out screencap -p > "shots/$engine-3-reply.png"
  if [ "$moves" -ge 10 ]; then echo "$engine: replied, $(adb shell run-as $APP cat "shared_prefs/$PREFS" | grep saved_game)"; else echo "$engine: NO REPLY"; failed=1; fi
done
# A tournament between engines, for the pictures.
tap() { adb shell input tap $((w * $1 / 100)) $((h * $2 / 100)); sleep 3; }
adb shell am force-stop $APP; adb shell am start -W -n $APP/.MainActivity >/dev/null; sleep 6
tap 38 79; tap 50 49; adb exec-out screencap -p > shots/tournament-1.png
tap 50 77; tap 50 74; sleep 12; adb exec-out screencap -p > shots/tournament-2.png
# Leaving the app must end the engine program.
adb shell input keyevent KEYCODE_HOME
sleep 2
if adb shell ps -A | grep -E 'lib(berserk|clover|stockfish)'; then echo "An engine still runs in the background"; failed=1; else echo "No engine runs in the background"; fi
adb logcat -d -s AndroidRuntime:E | tail -40 | tee shots/crashes.txt
grep -q FATAL shots/crashes.txt && failed=1
exit $failed
