#!/usr/bin/env bash
# Runs inside the audio workflow: puts the app into each phase of a match and reads from the log which
# theme the real MediaPlayer started. It proves that files load, play, fade over and are freed; not how they sound.
set -uo pipefail
APP=com.obsidiangambit.chess
PREFS=chess_heroz_preferences.xml
failed=0
adb() { timeout 60 "$(type -P adb)" "$@"; }
note() { adb logcat -d -v time -s GameMusic:* | grep GameMusic; }
expect() { # description, pattern, seconds to wait
  for _ in $(seq 1 "$3"); do if note | grep -qE "$2"; then echo "OK      $1"; return; fi; sleep 1; done
  echo "FAILED  $1 (no \"$2\")"; note | tail -8; failed=1
}
begin() { # moves, my clock, rival's clock
  adb shell am force-stop $APP
  cat > "/tmp/$PREFS" <<XML
<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map>
  <boolean name="voice_announcements" value="false" />
  <string name="saved_game">$1</string>
  <string name="saved_seats">YOU,LYRA,$2,$3,false</string>
</map>
XML
  adb push "/tmp/$PREFS" "/data/local/tmp/$PREFS" >/dev/null
  adb shell chmod 644 "/data/local/tmp/$PREFS"
  adb shell run-as $APP mkdir -p shared_prefs
  adb shell run-as $APP cp "/data/local/tmp/$PREFS" "shared_prefs/$PREFS"
  adb logcat -c
  adb shell am start -W -n $APP/com.chessheroz.offline.MainActivity >/dev/null
  expect "menu theme starts" "MENU started at 0 ms, playing=true" 20
  sleep 6
  adb shell input tap $((w / 2)) $((h * 69 / 100))   # CONTINUE GAME
}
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
as_guest
adb shell setprop log.tag.GameMusic DEBUG
read -r w h < <(adb shell wm size | tail -1 | sed 's/.*: //; s/x/ /')

echo "== opening";  begin "e2e4 e7e5 g1f3 b8c6" 600000 600000; expect "opening theme" "OPENING started at 0 ms, playing=true" 15; expect "menu player is freed after the fade" "MENU released" 15
echo "== gameplay"; begin "a2a3 h7h6 b2b3 g7g6 h2h3 a7a6" 600000 600000; expect "gameplay theme" "GAME started at 0 ms, playing=true" 15; expect "menu player is freed after the fade" "MENU released" 15
sleep 6; adb logcat -c; adb emu gsm call 5551234; expect "a phone call silences the music" "GAME released at [0-9]{4,}" 15
adb logcat -c; adb emu gsm cancel 5551234; expect "it comes back after the call" "GAME started at [0-9]{4,} ms, playing=true" 20
sleep 4; adb logcat -c; adb shell input keyevent KEYCODE_HOME; expect "leaving the app frees the player" "GAME released at [0-9]{4,}" 10
adb logcat -c; sleep 4; [ -z "$(note)" ] && echo "OK      silent in the background" || { echo "FAILED  music in the background"; failed=1; }
adb shell am start -n $APP/com.chessheroz.offline.MainActivity >/dev/null; expect "the theme goes on where it was left" "GAME started at [0-9]{4,} ms, playing=true" 15
echo "== boss";     begin "h2h4 g7g5 h4g5 e7e6 h1h7 d8g5 h7f7 g5g2 f7d7 g2g1 d7c7 g1f2 e1f2 h8h3 c7c8 e8d7 c8b8 a8b8 f1h3 f8g7 h3e6 d7e6 c2c3 g7c3 d2c3 b7b6 d1e1 a7a5 b2b3 b8c8 c1b2 c8c3 e1c3 e6d5 c3a5 b6a5" 600000 600000; expect "boss theme" "BOSS started at 0 ms, playing=true" 15
echo "== low clock, then defeat"; begin "a2a3 h7h6 b2b3 g7g6 h2h3 a7a6" 11000 600000; expect "tension theme" "TENSION started at 0 ms, playing=true" 15; expect "defeat theme after the fanfare" "DEFEAT started at 0 ms, playing=true" 40; expect "tension player is freed" "TENSION released" 5
echo "== victory";  begin "a2a3 h7h6 b2b3 g7g6 h2h3" 600000 1; expect "victory theme after the fanfare" "VICTORY started at 0 ms, playing=true" 40
echo "== log of the last match"; note
adb logcat -d -s AndroidRuntime:E MediaPlayer:E | tail -20 | tee /tmp/crash.txt; grep -q FATAL /tmp/crash.txt && failed=1
exit $failed
