"""Runs inside the "Accounts" workflow: the login screen on the emulator, against the test server of Firebase."""
import json, os, re, subprocess, sys, time, urllib.request

APP, CODE = 'com.obsidiangambit.chess', 'com.chessheroz.offline'
PREFS = 'shared_prefs/chess_heroz_preferences.xml'
failed = []


def adb(*args): return subprocess.run(['adb', *args], capture_output=True, text=True, timeout=120).stdout


def check(what, ok, detail=''):
    print(('PASSED: ' if ok else 'FAILED: ') + what + (f' ({detail})' if detail else ''), flush=True)
    if not ok: failed.append(what)


def shot(name):
    with open(f'shots/{name}.png', 'wb') as f: subprocess.run(['adb', 'exec-out', 'screencap', '-p'], stdout=f, timeout=60)


def nodes():
    adb('shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
    return re.findall(r'<node [^>]*?text="([^"]*)"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', adb('shell', 'cat', '/sdcard/ui.xml'))


def seen(label, seconds=25):
    end = time.time() + seconds
    while time.time() < end:
        for n in nodes():
            if n[0].lower().startswith(label.lower()): return n
        time.sleep(1)
    return None


def tap(label):
    n = seen(label)
    if not n: check(f'"{label}" is on the screen', False); shot('missing'); return False
    adb('shell', 'input', 'tap', str((int(n[1]) + int(n[3])) // 2), str((int(n[2]) + int(n[4])) // 2)); time.sleep(1.5); return True


def logged(pattern, seconds=30):
    end = time.time() + seconds
    while time.time() < end:
        if re.search(pattern, adb('logcat', '-d', '-s', 'Account:I')): return True
        time.sleep(1)
    return False


def players():
    """All stored players, asked as the owner of the test server."""
    request = urllib.request.Request('http://127.0.0.1:8080/v1/projects/demo-obsidian/databases/(default)/documents/players', headers={'Authorization': 'Bearer owner'})
    with urllib.request.urlopen(request) as answer: found = json.load(answer).get('documents', [])
    return [json.loads(d['fields']['data']['stringValue']) for d in found]


def progress():
    with open('/tmp/prefs', 'w') as f:
        f.write('<?xml version="1.0" encoding="utf-8" standalone="yes" ?>\n<map><string name="arena_name">AAKIB</string><string name="arena_YOU">1540,2,5,1,2</string><int name="crowns" value="250" /><boolean name="voice_announcements" value="false" /></map>\n')
    adb('push', '/tmp/prefs', '/data/local/tmp/prefs'); adb('shell', 'chmod', '644', '/data/local/tmp/prefs')
    adb('shell', f'run-as {APP} sh -c "mkdir -p shared_prefs; cp /data/local/tmp/prefs {PREFS}"')


def stored(): return adb('shell', 'run-as', APP, 'cat', PREFS)
def start(name='MainActivity'): adb('shell', 'am', 'start', '-W', '-n', f'{APP}/{CODE}.{name}'); time.sleep(5)
def top(): return adb('shell', 'dumpsys', 'activity', 'activities').split('ResumedActivity')[1][:200]


os.makedirs('shots', exist_ok=True)
# A stuck launcher of the emulator must not put its message over the game.
adb('shell', 'settings', 'put', 'global', 'hide_error_dialogs', '1')
subprocess.run(['adb', 'install', '-r', 'app/build/outputs/apk/debug/app-debug.apk'], check=True)
adb('root'); time.sleep(4); adb('wait-for-device'); adb('logcat', '-c')

# The test of the account code ran before and left its players behind.
for address in ('8080/emulator/v1/projects/demo-obsidian/databases/(default)/documents', '9099/emulator/v1/projects/demo-obsidian/accounts'):
    urllib.request.urlopen(urllib.request.Request(f'http://127.0.0.1:{address}', method='DELETE', headers={'Authorization': 'Bearer owner'})).close()
progress(); start()
check('the first start asks how to play', bool(seen('Continue with Google')) and bool(seen('Continue with Facebook')) and bool(seen('Play as guest'))); shot('1-login')
tap('Continue with Google')
check('Google sign-in', logged('signed in with Google')); time.sleep(6)
check('the game goes on', 'MainActivity' in top(), top().strip()[:90]); shot('2-home')
now = players()
check("the guest's progress is in the account", len(now) == 1 and now[0]['crowns'] == 250 and now[0]['name'] == 'AAKIB' and now[0]['record'] == '1540,2,5,1,2', str(now)[:160])

adb('shell', 'pm', 'clear', APP); adb('logcat', '-c'); start()
tap('Continue with Google'); logged('signed in with Google'); time.sleep(4)
check('a new phone gets everything back', 'name="crowns" value="250"' in stored() and '1540,2,5,1,2' in stored())

start('ArenaActivity')
if tap('Account: Google'):
    time.sleep(2); shot('3-account')
    tap('Save now'); check('saving by hand', bool(seen('Your progress is saved')))
    tap('Sign out'); time.sleep(5)
    check('signing out empties this phone', 'crowns" value="250"' not in stored() and len(players()) == 1); shot('4-signed-out')
adb('logcat', '-c'); tap('Continue with Facebook')
check('Facebook sign-in', logged('signed in with Facebook')); time.sleep(5)
check('it is another account', sorted(p['crowns'] for p in players()) == [0, 250], str([p['crowns'] for p in players()]))

start('ArenaActivity')
if tap('Account: Facebook') and tap('Delete account'):
    shot('5-delete'); tap('Delete for good'); check('the account is deleted', logged('deleted')); time.sleep(5)
    check('nothing of it is left on the server', [p['crowns'] for p in players()] == [250])
tap('Play as guest'); time.sleep(2)
adb('shell', 'am', 'force-stop', APP); start()
check('a guest is not asked again', 'MainActivity' in top())

errors = adb('logcat', '-d', '-s', 'AndroidRuntime:E', 'ActivityManager:E'); open('shots/errors.txt', 'w').write(errors)
check('no crash', not re.search(rf'FATAL|ANR in {APP}', errors))
sys.exit(1 if failed else 0)
