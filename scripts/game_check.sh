#!/usr/bin/env bash
# Runs inside the "Whole game" workflow: one long game, then leaving and reopening the app many times.
set -uo pipefail
APP=com.obsidiangambit.chess
PREFS=chess_heroz_preferences.xml
failed=0
login_failed=""
mkdir -p shots
# A stuck launcher of the emulator must not put its message over the game.
adb shell settings put global hide_error_dialogs 1
adb install -r app/build/outputs/apk/debug/app-debug.apk
# The first start asks how to play; this check goes on as a guest.
as_guest() {
  adb shell am force-stop $APP
  echo '<map><boolean name="guest" value="true" /></map>' > /tmp/account.xml
  adb push /tmp/account.xml /data/local/tmp/account.xml >/dev/null; adb shell chmod 644 /data/local/tmp/account.xml
  adb shell "run-as $APP sh -c 'mkdir -p shared_prefs; cp /data/local/tmp/account.xml shared_prefs/account.xml'"
}
adb shell am start -W -n $APP/com.chessheroz.offline.MainActivity >/dev/null; sleep 8
adb exec-out screencap -p > shots/login.png
adb shell uiautomator dump /sdcard/ui.xml >/dev/null; adb shell cat /sdcard/ui.xml > /tmp/ui.xml
if grep -q 'Continue with Google' /tmp/ui.xml && grep -q 'Play as guest' /tmp/ui.xml; then echo "The first start offers Google and guest"; else echo "FAILED: no login screen at the first start"; login_failed=1; fi
as_guest
adb logcat -c
cat > "/tmp/$PREFS" <<'XML'
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
  <boolean name="voice_announcements" value="false" />
  <int name="difficulty" value="2" />
  <string name="saved_game">e2e4 e7e5</string>
  <string name="saved_seats">YOU,LYRA,600000,600000,false</string>
</map>
XML
adb push "/tmp/$PREFS" "/data/local/tmp/$PREFS" >/dev/null
adb shell chmod 644 "/data/local/tmp/$PREFS"
adb shell run-as $APP mkdir -p shared_prefs
adb shell run-as $APP cp "/data/local/tmp/$PREFS" "shared_prefs/$PREFS"
adb shell am start -W -n $APP/com.chessheroz.offline.MainActivity >/dev/null; sleep 7
read -r w h < <(adb shell wm size | tail -1 | sed 's/.*: //; s/x/ /')
adb exec-out screencap -p > shots/home.png
adb shell input tap $((w / 2)) $((h * 69 / 100)); sleep 3        # CONTINUE GAME
adb shell dumpsys gfxinfo $APP reset >/dev/null
python3 scripts/play_game.py 25 || failed=1
adb shell dumpsys gfxinfo $APP | grep -E 'Total frames|Janky frames|50th|90th|99th' | head -5
memory() { adb shell dumpsys meminfo $APP | grep -E 'TOTAL PSS|TOTAL ' | head -1 | grep -oE '[0-9]+' | head -1; }
before=$(memory)
for _ in $(seq 1 12); do adb shell input keyevent KEYCODE_HOME; sleep 1; adb shell am start -n $APP/com.chessheroz.offline.MainActivity >/dev/null; sleep 2; done
after=$(memory)
echo "Leaving and reopening 12 times: $((before / 1024)) MB before, $((after / 1024)) MB after"
[ "$after" -gt $((before + 60000)) ] && { echo "FAILED: memory grows with every visit"; failed=1; }
# PLAY on the home screen opens the match screen.
adb shell am force-stop $APP; adb shell am start -W -n $APP/com.chessheroz.offline.MainActivity >/dev/null; sleep 7
adb shell input tap $((w / 2)) $((h * 62 / 100)); sleep 5
adb exec-out screencap -p > shots/play.png
if adb shell dumpsys activity activities | grep -E 'ResumedActivity' | grep -q ArenaActivity; then echo "PLAY opens the match screen"; else echo "FAILED: PLAY does not open the match screen"; failed=1; fi
adb logcat -d -s AndroidRuntime:E ActivityManager:E | tee shots/errors.txt | tail -20
grep -qE "FATAL|ANR in $APP" shots/errors.txt && failed=1
[ -z "$login_failed" ] || failed=1
exit $failed
