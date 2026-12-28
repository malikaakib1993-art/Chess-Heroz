"""Renders the chess pieces of the game into app/src/main/res/drawable-nodpi. Needs gcc and Pillow."""
import os, subprocess, tempfile
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../../app/src/main/res/drawable-nodpi')
W, H = 320, 448
# Black gets more contrast: dark body, bright highlights.
DEEPER = [round(255 * (v / 255) ** 1.38) for v in range(256)]

with tempfile.TemporaryDirectory() as tmp:
    tool, raw = os.path.join(tmp, 'render'), os.path.join(tmp, 'raw')
    subprocess.run(['gcc', '-O3', '-ffast-math', '-fopenmp', os.path.join(HERE, 'render.c'), '-o', tool, '-lm'], check=True)
    for dark, side in enumerate('wb'):
        for kind in 'PNBRQK':
            subprocess.run([tool, kind, str(dark), str(W), str(H), raw], check=True)
            with open(raw, 'rb') as f: r, g, b, a = Image.frombytes('RGBA', (W, H), f.read()).split()
            if dark: r, g, b = (x.point(DEEPER) for x in (r, g, b))
            Image.merge('RGBA', (r, g, b, a)).save(os.path.join(OUT, f'piece_{side}_{kind.lower()}.webp'), quality=92, method=6)
