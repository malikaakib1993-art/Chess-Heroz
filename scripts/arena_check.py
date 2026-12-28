"""Runs inside the "Arena" workflow: engines and an online match on the emulator, driven by touch."""
import chess, os, pathlib, re, subprocess, sys, time

APP = 'com.obsidiangambit.chess'
CODE = 'com.chessheroz.offline'
ROOM = '/tmp/room.txt'
LOOP = '//! LOOP\nfunction chooseMove(game) { while (true) { } }\n'
SPY = '''//! SPY
function chooseMove(game) {
  var open = ['fetch', 'XMLHttpRequest', 'WebSocket', 'importScripts', 'indexedDB'].filter(function (n) { return typeof self[n] !== 'undefined'; });
  if (typeof app !== 'undefined') open.push('app');
  if (open.length) throw new Error('OPEN ' + open.join(' '));
  return game.legalMoves[0];
}
'''
failed = []
errors = ''


def adb(*args, **kw):
    return subprocess.run(['adb', *args], capture_output=True, text=True, timeout=120, **kw).stdout


def check(what, ok, detail=''):
    print(('PASSED: ' if ok else 'FAILED: ') + what + (f' ({detail})' if detail else ''), flush=True)
    if not ok: failed.append(what)


def shot(name):
    with open(f'shots/{name}.png', 'wb') as f: subprocess.run(['adb', 'exec-out', 'screencap', '-p'], stdout=f, timeout=60)


def film(name, seconds):
    """Records the screen in the background; call the result to fetch the film."""
    run = subprocess.Popen(['adb', 'shell', 'screenrecord', '--time-limit', str(seconds), '--size', '540x1200', f'/sdcard/{name}.mp4'])
    time.sleep(1)
    def fetch():
        run.wait(60); time.sleep(1); adb('pull', f'/sdcard/{name}.mp4', f'shots/{name}.mp4')
    return fetch


def log():
    return adb('logcat', '-d', '-v', 'brief', '-s', 'Arena:I')


def wait(pattern, seconds, since=''):
    end = time.time() + seconds
    while time.time() < end:
        found = re.findall(pattern, log()[len(since):])
        if found: return found[-1]
        time.sleep(1)
    return None


def put(path, text):
    with open('/tmp/put', 'w') as f: f.write(text)
    adb('push', '/tmp/put', '/data/local/tmp/put'); adb('shell', 'chmod', '644', '/data/local/tmp/put')
    adb('shell', f'run-as {APP} sh -c "mkdir -p $(dirname {path}); cp /data/local/tmp/put {path}"')


def nodes():
    for _ in range(4):
        adb('shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
        text = adb('shell', 'cat', '/sdcard/ui.xml')
        found = re.findall(r'<node [^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', text)
        if found: return found
        time.sleep(1)
    return []


def tap(label, index=0):
    for attempt in range(6):
        hits = [n for n in nodes() if n[0].lower() == label.lower() and int(n[4]) > int(n[2]) + 20]
        if len(hits) > index:
            _, x0, y0, x1, y1 = hits[index]
            adb('shell', 'input', 'tap', str((int(x0) + int(x1)) // 2), str((int(y0) + int(y1)) // 2)); time.sleep(1.5); return True
        adb('shell', 'input', 'swipe', '540', '1700', '540', '900', '400'); time.sleep(1)
    check(f'"{label}" is on the screen', False); shot('missing'); return False


def collect():
    global errors
    errors += adb('logcat', '-d', '-s', 'AndroidRuntime:E', 'ActivityManager:E', 'chromium:E')


def start(white='E0', black='LYRA1', me='E0', *extra):
    adb('shell', 'am', 'force-stop', APP)
    put('shared_prefs/chess_heroz_preferences.xml', f'''<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
<map><string name="arena_white">{white}</string><string name="arena_black">{black}</string><string name="arena_me">{me}</string><string name="arena_name">AAKIB</string></map>
''')
    collect(); adb('logcat', '-c')
    print(adb('shell', 'am', 'start', '-W', '-n', f'{APP}/{CODE}.ArenaActivity', *extra).strip().splitlines()[-2:]); time.sleep(1 if extra else 4)


os.makedirs('shots', exist_ok=True)
# A stuck launcher of the emulator must not put its message over the game.
adb('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1')
subprocess.run(['adb', 'install', '-r', 'app/build/outputs/apk/debug/app-debug.apk'], check=True)
print(adb('root').strip()); time.sleep(4); adb('wait-for-device')
put('files/engines/E0.js', '//! EXAMPLE\n' + open('app/src/main/assets/engine/example.js').read())
put('files/engines/E1.js', LOOP); put('files/engines/E2.js', SPY)

# PLAY: nobody else is searching, so the computer steps in; then SELENE is called and the match resigned.
start('E0', 'LYRA1', 'E0', '--ez', 'play', 'true'); time.sleep(2); shot('play-0-matching')
check('the computer steps in', bool(wait(r'start (.*LYRA.*)', 60))); shot('play-1-versus')
place = wait(r'button SELENE (\d+ \d+)', 40); shot('play-2-board')
if place:
    fetch = film('summon', 8)
    adb('shell', 'input', 'tap', *place.split())
    check('SELENE comes', bool(wait(r'help (3)', 15)))
    fetch()
    check('SELENE plays', bool(wait(r'move ([12]) ', 40))); time.sleep(1); shot('play-4-spell')
    check('SELENE leaves after three moves', bool(wait(r'help (over)', 90))); time.sleep(2); shot('play-5-after')
    adb('shell', 'input', 'tap', *place.split()); time.sleep(1)
    check('she comes only once', len(re.findall(r'help 3', log())) == 1)
    resign = wait(r'button RESIGN (\d+ \d+)', 5)
    adb('shell', 'input', 'tap', *resign.split()); time.sleep(2)
    if tap('Resign'):
        check('resigning ends the match', wait(r'end (\w+) winner LYRA', 15) == 'RESIGNED'); time.sleep(4); shot('play-6-result')
else: check('SELENE button is shown', False)

start(); shot('menu')
if tap('Edit'):
    adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(2)
    check('Back returns to the list', any(n[0] == 'Engine arena' for n in nodes()))
for index, (name, wanted) in enumerate((('example engine', 'Works'), ('endless loop is stopped', 'Does not work: No move after 10 seconds'), ('engine has no way out', 'Works'))):
    before = log()
    if tap('Edit', index) and tap('Test'):
        found = wait(r'test (Works.*|Does not work.*)', 60, before)
        check(name, bool(found) and found.startswith(wanted), str(found)); shot(f'editor-{index}')
    start()

start('E0', 'LYRA1')
if tap('Start match'):
    shot('versus')
    wait(r'opening (.+)', 60); time.sleep(.4); shot('opening')
    first = wait(r'move (4) ', 90); shot('match')
    check('engine plays LYRA', bool(first))
    wait(r'move (8) ', 60)
    times = {int(n): float(t) for t, n in re.findall(r'^\s*(\d+\.\d+).*?move (\d+) ', adb('logcat', '-d', '-v', 'epoch', '-s', 'Arena:I'), re.M)}
    waits = [round(times[n] - times[n - 1], 2) for n in range(2, 9) if n in times and n - 1 in times]
    check('the first moves are quick', len(waits) == 7 and max(waits) < 2.5, f'seconds per move {waits}')
    names = re.findall(r'opening (.+)', log()); check('the opening is named', bool(names), str(names))
    moves = wait(r'move (1[4-9]|2\d) ', 150); shot('match-later')
    check('the match goes on', bool(moves), f'half-move {moves}')

# The shortest possible mate, to see how a match ends.
put('files/engines/E3.js', '//! FOOL\nfunction chooseMove(game) { return ["f2f3", "g2g4"][game.moves.length / 2]; }\n')
put('files/engines/E4.js', '//! MATE\nfunction chooseMove(game) { return ["e7e5", "d8h4"][(game.moves.length - 1) / 2]; }\n')
start('E3', 'E4')
if tap('Start match'):
    wait(r'move (3) ', 60); fetch = film('mate', 12)
    check('checkmate ends the match', wait(r'end (\w+) winner MATE', 30) == 'CHECKMATE'); fetch(); shot('mate-card')

start('E1', 'E0')
if tap('Start match'):
    found = wait(r'end (\w+ winner \w+)', 70); time.sleep(3); shot('failed-engine')
    check('an engine that hangs loses', found == 'FAILED winner EXAMPLE', str(found))

jars = [str(next(pathlib.Path.home().glob(f'.gradle/caches/**/{name}'))) for name in ('junit-4.13.2.jar', 'hamcrest-core-1.3.jar', 'kotlin-stdlib-[12].*[0-9].jar')]
path = ':'.join(['app/build/tmp/kotlin-classes/debug', 'app/build/tmp/kotlin-classes/debugUnitTest', *jars])


def partner_for(name, variable):
    """A player on another machine: the test class run as a program, over the real server."""
    if os.path.exists(ROOM): os.remove(ROOM)
    run = subprocess.Popen(['java', '-cp', path, 'org.junit.runner.JUnitCore', f'{CODE}.OnlinePartnerTest'], env={**os.environ, variable: ROOM}, stdout=open(f'shots/{name}.txt', 'w'), stderr=subprocess.STDOUT)
    end = time.time() + 60
    while not os.path.exists(ROOM) and time.time() < end and run.poll() is None: time.sleep(1)
    return run


def finish(run, what):
    try: run.wait(60)
    except subprocess.TimeoutExpired: run.kill()
    check(what, run.returncode == 0, f'exit {run.returncode}')


def played():
    """Moves of the newest match, from the log."""
    return re.findall(r'move \d+ (\w+)', log().split('start ')[-1])


def touch(name, white, left, top, size):
    for square in (name[:2], name[2:4]):
        x, y = 'abcdefgh'.index(square[0]), 8 - int(square[1])
        if not white: x, y = 7 - x, 7 - y
        adb('shell', 'input', 'tap', str(int(left + (x + .5) * size / 8)), str(int(top + (y + .5) * size / 8))); time.sleep(.8)


def person_against_person():
    """PLAY finds a person; moves by touch, SELENE, a draw and a rematch."""
    quick = partner_for('quick', 'ARENA_QUICK')
    start('E0', 'LYRA1', 'E0', '--ez', 'play', 'true')
    names = wait(r'start (.*PARTNER.*)', 40)
    check('PLAY finds a person', bool(names))
    if not names: quick.kill(); return
    white = names.startswith('AAKIB')
    left, top, size = map(int, wait(r'board (\d+ \d+ \d+)', 40).split())
    for turn in range(2):
        end = time.time() + 40
        while time.time() < end and (len(played()) % 2 == 0) != white: time.sleep(1)
        board = chess.Board()
        for name in played(): board.push_uci(name)
        # A quiet pawn or knight move in the middle, if there is one.
        name = sorted((m.uci() for m in board.legal_moves if not m.promotion), key=lambda m: abs(ord(m[2]) - ord('d')))[0]
        before = len(played())
        touch(name, white, left, top, size); time.sleep(2)
        check(f'move {name} by touch', played()[before:before + 1] == [name])
    selene, draw = wait(r'button SELENE (\d+ \d+)', 5), wait(r'button DRAW (\d+ \d+)', 5)
    adb('shell', 'input', 'tap', *selene.split())
    check('SELENE plays in an online match', bool(wait(r'help (over)', 90))); time.sleep(3)
    check('the rival is told about SELENE', open('shots/quick.txt').read().count('HELPED') == 1)
    adb('shell', 'input', 'tap', *draw.split())
    check('a draw is agreed', wait(r'end (\w+) winner none', 20) == 'AGREED'); time.sleep(3); shot('quick-draw')
    again = wait(r'button REMATCH (\d+ \d+)', 10)
    before = log(); adb('shell', 'input', 'tap', *again.split())
    other = wait(r'start (.*PARTNER.*)', 20, before)
    check('rematch with the other colour', bool(other) and other.startswith('AAKIB') != white, str(other))
    check('the second game ends too', wait(r'end (\w+) winner AAKIB', 40, before) == 'RESIGNED')
    finish(quick, 'the found person had no error')


person_against_person()
partner = partner_for('partner', 'ARENA_ROOM')
if not os.path.exists(ROOM): check('partner opened a room on a real server', False)
else:
    time.sleep(1); code = open(ROOM).read().strip(); print('Room', code)
    start()
    if tap('Room code'):
        adb('shell', 'input', 'text', code); time.sleep(1); shot('join'); adb('shell', 'input', 'keyevent', 'KEYCODE_ESCAPE'); time.sleep(1)
        tap('Join room'); time.sleep(3); shot('waiting')
        check('online match started', bool(wait(r'start (.*PARTNER.*)', 60)))
        check('moves cross the internet', bool(wait(r'move (6) ', 150))); shot('online')
        check('the online match ends on this phone too', wait(r'end (\w+) winner EXAMPLE', 330) == 'RESIGNED'); time.sleep(3); shot('online-end')
finish(partner, 'partner finished without an error')

collect()
open('shots/errors.txt', 'w').write(errors); open('shots/arena.txt', 'w').write(log())
check('no crash', not re.search(rf'FATAL|ANR in {APP}', errors))
sys.exit(1 if failed else 0)
