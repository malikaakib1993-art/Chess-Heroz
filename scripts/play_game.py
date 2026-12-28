#!/usr/bin/env python3
"""Plays a whole game on an emulator by touching the board, like a person would.

Reads the app's own saved game to know the position, so every reply of the computer is checked
against the rules by an independent library (python-chess). Also measures reply time and memory.
"""
import re, subprocess, sys, time
import chess

APP = 'com.obsidiangambit.chess'
PREFS = 'shared_prefs/chess_heroz_preferences.xml'
MOVES = int(sys.argv[1]) if len(sys.argv) > 1 else 25
# Moves of a player who develops pieces and then takes what is offered; any legal move would do.
WISHES = 'e2e4 d2d4 g1f3 b1c3 f1c4 f1e2 e1g1 c1f4 c1g5 d1d2 f1e1 a1d1'.split()

def adb(*args, binary=False):
    out = subprocess.run(('adb',) + args, capture_output=True, timeout=60).stdout
    return out if binary else out.decode(errors='replace')

def saved(key):
    found = re.search(rf'name="{key}">([^<]*)<', adb('shell', 'run-as', APP, 'cat', PREFS))
    return found.group(1).split() if found else []

def picture(name):
    with open(f'shots/{name}.png', 'wb') as f: f.write(adb('exec-out', 'screencap', '-p', binary=True))

def memory():
    found = re.search(r'TOTAL PSS:\s+(\d+)|TOTAL\s+(\d+)', adb('shell', 'dumpsys', 'meminfo', APP))
    return int(found.group(1) or found.group(2)) // 1024 if found else 0

def view():
    """Place of the game's view on the screen, without needing the screen to stand still."""
    lines = adb('shell', 'dumpsys', 'activity', 'top').splitlines()
    box = re.compile(r'^(\s*)\S+\{\S+ \S+ \S+ (-?\d+),(-?\d+)-(-?\d+),(-?\d+)')
    at = [i for i, line in enumerate(lines) if '.ChessView{' in line and box.match(line)]
    if not at: sys.exit('FAILED: the game view is not on the screen')
    indent, x0, y0, x1, y1 = (lambda m: (len(m[1]), *map(int, m.groups()[1:])))(box.match(lines[at[-1]]))
    # Android prints places relative to the parent, so add those of all parents.
    for line in reversed(lines[:at[-1]]):
        m = box.match(line)
        if m and len(m[1]) < indent:
            indent = len(m[1]); dx, dy = int(m[2]), int(m[3])
            x0 += dx; x1 += dx; y0 += dy; y1 += dy
    print(f'Game view: {x0},{y0} to {x1},{y1}')
    return x0, y0, x1, y1

def tap(x, y): adb('shell', 'input', 'tap', str(round(x)), str(round(y)))

x0, y0, x1, y1 = view(); w, h = x1 - x0, y1 - y0
# Board geometry of MainActivity.drawBoardScreen; change both together.
size = max(min(w * .89, h - w * .76), w * .5); offset = max((h - size - w * .76) / 2, 0)
left, top = x0 + (w - size) / 2, y0 + offset + w * .215 + w * .085
def touch(square): tap(left + (chess.square_file(square) + .5) * size / 8, top + (7.5 - chess.square_rank(square)) * size / 8)

def board_now():
    board = chess.Board()
    for name in saved('saved_game'):
        move = chess.Move.from_uci(name)
        if move not in board.legal_moves: sys.exit(f'FAILED: illegal move {name} in {board.fen()}')
        board.push(move)
    return board

begin = memory(); slowest = 0
picture('game-00')
board = board_now()
for number in range(1, MOVES + 1):
    if board.is_game_over() or board.is_repetition(5): break
    quiet = [m for m in board.legal_moves if not m.promotion]
    if not quiet: break
    wish = [m for m in quiet if m.uci() in WISHES] if number <= 10 else []
    move = wish[0] if wish else max(quiet, key=lambda m: (board.is_capture(m) and not board.is_attacked_by(chess.BLACK, m.to_square), board.is_capture(m), -m.from_square))
    count = len(board.move_stack)
    for _ in range(5):                      # a tap can meet an "opening unlocked" card first
        touch(move.from_square); time.sleep(.4); touch(move.to_square); time.sleep(1.2)
        if len(saved('saved_game')) > count or not saved('saved_game'): break
    else: picture('stuck'); sys.exit(f'FAILED: {move} could not be played; is the board where this script expects it?')
    start = time.time(); board.push(move)
    if board.is_game_over(): break
    while time.time() - start < 25:
        names = saved('saved_game')
        if len(names) >= count + 2 or not names: break
        time.sleep(.3)
    else: picture('stuck'); sys.exit(f'FAILED: no reply to {move} within 25 seconds')
    slowest = max(slowest, time.time() - start)
    if not names: print('The game is over'); break
    board = board_now()
    if number % 8 == 0: picture(f'game-{number:02}')
picture('game-end'); end = memory()
print(f'Played {len(board.move_stack)} half-moves, all legal: ' + ' '.join(m.uci() for m in board.move_stack))
print(f'Slowest reply {slowest:.1f} s including animations; memory {begin} MB at the start, {end} MB at the end')
if end > begin + 80: sys.exit('FAILED: memory grew by more than 80 MB')
