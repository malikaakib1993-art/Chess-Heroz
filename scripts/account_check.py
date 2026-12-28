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


def owner(method, path, body=None):
    """Changes the test server as its owner, past the rules."""
    request = urllib.request.Request(f'http://127.0.0.1:8080/v1/projects/demo-obsidian/databases/(default)/documents/{path}', method=method,
                                     data=json.dumps(body).encode() if body else None, headers={'Authorization': 'Bearer owner', 'Content-Type': 'application/json'})
    with urllib.request.urlopen(request) as answer: return json.load(answer)


def line(week, uid, name, points, wins, draws, losses):
    fields = {'name': {'stringValue': name}, 'last': {'stringValue': 'seed'}, 'updated': {'timestampValue': '2026-01-01T00:00:00Z'}}
    fields.update({k: {'integerValue': str(v)} for k, v in (('points', points), ('wins', wins), ('draws', draws), ('losses', losses))})
    owner('PATCH', f'weeks/{week}/scores/{uid}', {'fields': fields})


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

# The weekly ranking: other players are there already, and this phone has results waiting.
day = int(time.time() // 86400); week = day - (day - 4) % 7
uid = owner('GET', 'players')['documents'][0]['name'].split('/')[-1]
for index, (name, points, wins, draws, losses) in enumerate((('NIGHT RIDER', 41, 8, 2, 3), ('QUEEN MAYA', 33, 7, 1, 4), ('KOFI', 12, 3, 1, 6), ('BLACK KNIGHT', 9, 2, 0, 1), ('ZARA-7', 4, 1, 0, 5))):
    line(week, f'rival{index}', name, points, wins, draws, losses)
line(week - 7, 'rival0', 'NIGHT RIDER', 60, 12, 0, 2); line(week - 7, uid, 'AAKIB', 25, 5, 0, 3)
adb('shell', 'am', 'force-stop', APP)
waiting = stored().replace('</map>', f'<string name="rank_waiting">{week},17,3,1,2</string></map>')
with open('/tmp/prefs', 'w') as f: f.write(waiting)
adb('push', '/tmp/prefs', '/data/local/tmp/prefs'); adb('shell', 'chmod', '644', '/data/local/tmp/prefs'); adb('shell', f'run-as {APP} cp /data/local/tmp/prefs {PREFS}')
adb('logcat', '-c'); start('RankingActivity')
check('results reach the ranking', logged(r'ranked \+17')); time.sleep(3)
found = [n[0] for n in nodes()]; shot('6-ranking')
check('the ranking is in order', [n for n in found if n in ('NIGHT RIDER', 'QUEEN MAYA', 'AAKIB', 'KOFI', 'ZARA-7')] == ['NIGHT RIDER', 'QUEEN MAYA', 'AAKIB', 'KOFI', 'ZARA-7'], str(found)[:300])
tap('Last week'); check('the prize for last week is paid', logged('prize 300') and bool(seen('You win 300 crowns'))); shot('7-prize'); tap('Thank you')
tap('This week'); tap('Last week'); time.sleep(3)
check('the prize is paid only once', 'name="crowns" value="550"' in stored() and players()[0]['crowns'] == 550, str(players()[0]['crowns']))

# The profile: another name, an avatar and a photo.
from PIL import Image, ImageDraw
photo = Image.new('RGB', (900, 1300), (40, 90, 160)); pen = ImageDraw.Draw(photo); pen.ellipse((250, 350, 650, 850), fill=(230, 180, 140)); pen.ellipse((350, 520, 400, 570), fill=0); pen.ellipse((500, 520, 550, 570), fill=0); pen.arc((350, 600, 550, 760), 20, 160, fill=0, width=14)
photo.save('/tmp/face.jpg'); adb('push', '/tmp/face.jpg', '/sdcard/Pictures/face.jpg')
adb('shell', 'content', 'call', '--uri', 'content://media', '--method', 'scan_file', '--arg', '/sdcard/Pictures/face.jpg'); time.sleep(2)


def touch(pattern, swipe=False):
    """Presses the first thing whose description fits."""
    for _ in range(6):
        adb('shell', 'uiautomator', 'dump', '/sdcard/ui.xml')
        hit = re.search(rf'content-desc="({pattern})[^"]*"[^>]*?bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', adb('shell', 'cat', '/sdcard/ui.xml'))
        if hit and int(hit[5]) > int(hit[3]) + 60:
            adb('shell', 'input', 'tap', str((int(hit[2]) + int(hit[4])) // 2), str((int(hit[3]) + int(hit[5])) // 2)); time.sleep(2); return True
        if swipe: adb('shell', 'input', 'swipe', '540', '1700', '540', '900', '400')
        time.sleep(1.5)
    return False


start('ProfileActivity'); shot('8-profile-new')
check('the player has an ID', any(re.fullmatch(r'Player ID  OG-[2-9A-Z]{4}-[2-9A-Z]{4}', n[0]) for n in nodes()))
check('an avatar is chosen', touch('Wolf', True) and 'name="me_avatar" value="11"' in stored()); shot('9-avatars')
adb('shell', 'input', 'swipe', '540', '700', '540', '2000', '300'); time.sleep(1)
tap('Choose a photo'); time.sleep(4); shot('10-picker')
if touch('Photo taken|face|Photo') or touch('face.jpg'):
    time.sleep(1); shot('11-crop')
    if not seen('Use photo', 6): tap('Done') if seen('Done', 3) else tap('Add')
    tap('Use photo')
time.sleep(4); check('a photo is chosen', 'name="me_photo"' in stored()); shot('12-profile')
adb('shell', 'input', 'keyevent', 'KEYCODE_BACK'); time.sleep(5)
kept = players()[0]; mine = owner('GET', f'weeks/{week}/scores/{uid}')['fields']
check('avatar and photo are in the account', kept.get('avatar') == 11 and len(kept.get('photo', '')) > 500, str(kept)[:200])
check('others get the avatar and no photo', mine['last']['stringValue'].endswith('.11') and sorted(mine) == ['draws', 'last', 'losses', 'name', 'points', 'updated', 'wins'], str(sorted(mine)))
start('RankingActivity'); time.sleep(3); shot('13-ranking')
start(); shot('14-home')
adb('shell', 'am', 'start', '-W', '-n', f'{APP}/{CODE}.ArenaActivity', '--ez', 'play', 'true')
for _ in range(40):
    if 'start ' in adb('logcat', '-d', '-s', 'Arena:I'): break
    time.sleep(1)
time.sleep(1); shot('15-versus'); time.sleep(5); shot('16-match')
# Begin with the home screen again: Android only brings a task to the front if it was begun with the same screen.
adb('shell', 'am', 'force-stop', APP); start()

start('ArenaActivity')
if tap('Account: Google'):
    time.sleep(2); shot('3-account')
    tap('Save now'); check('saving by hand', bool(seen('Your progress is saved')))
    tap('Sign out'); time.sleep(5)
    check('signing out empties this phone', 'crowns" value="550"' not in stored() and len(players()) == 1); shot('4-signed-out')
adb('logcat', '-c'); tap('Continue with Facebook')
check('Facebook sign-in', logged('signed in with Facebook')); time.sleep(5)
check('it is another account', sorted(p['crowns'] for p in players()) == [0, 550], str([p['crowns'] for p in players()]))

start('ArenaActivity')
if tap('Account: Facebook') and tap('Delete account'):
    shot('5-delete'); tap('Delete for good'); check('the account is deleted', logged('deleted')); time.sleep(5)
    check('nothing of it is left on the server', [p['crowns'] for p in players()] == [550])
tap('Play as guest'); time.sleep(2)
adb('shell', 'am', 'force-stop', APP); start()
check('a guest is not asked again', 'MainActivity' in top())

errors = adb('logcat', '-d', '-s', 'AndroidRuntime:E', 'ActivityManager:E'); open('shots/errors.txt', 'w').write(errors)
check('no crash', not re.search(rf'FATAL|ANR in {APP}', errors))
sys.exit(1 if failed else 0)
