"""Makes the icon and the feature graphic for the store from the pictures of the game. Needs Pillow and cairosvg."""
import io, os, sys
import xml.etree.ElementTree as ET
import cairosvg
from PIL import Image, ImageDraw, ImageEnhance, ImageFilter, ImageFont

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..')
RES, OUT = os.path.join(ROOT, 'app/src/main/res'), os.path.join(ROOT, 'docs/store')
A, X = '{http://schemas.android.com/apk/res/android}', '{http://schemas.android.com/aapt}'


def color(value):
    value = value.lstrip('#')
    return ('#' + value, 1) if len(value) == 6 else ('#' + value[2:], int(value[:2], 16) / 255)


def svg(name):
    """Android vector drawing as SVG."""
    defs, body = [], []
    def walk(node):
        for e in node:
            if e.tag == 'group':
                g = lambda k, d: float(e.get(A + k, d))
                px, py = g('pivotX', 0), g('pivotY', 0)
                body.append(f'<g transform="translate({g("translateX", 0) + px} {g("translateY", 0) + py}) rotate({g("rotation", 0)}) scale({g("scaleX", 1)} {g("scaleY", 1)}) translate({-px} {-py})">'); walk(e); body.append('</g>')
            if e.tag != 'path': continue
            look = {'fill': 'none'}
            for key, out in (('fillColor', 'fill'), ('strokeColor', 'stroke')):
                if e.get(A + key): look[out], look[out + '-opacity'] = color(e.get(A + key))
            if e.get(A + 'strokeWidth'): look['stroke-width'] = e.get(A + 'strokeWidth')
            for key in ('strokeLineCap', 'strokeLineJoin'):
                if e.get(A + key): look['stroke-' + key[6:].lower()] = e.get(A + key)
            if e.get(A + 'fillAlpha'): look['fill-opacity'] = e.get(A + 'fillAlpha')
            if e.get(A + 'fillType') == 'evenOdd': look['fill-rule'] = 'evenodd'
            for attr in e.findall(X + 'attr'):
                g, n = attr.find('gradient'), f'g{len(defs)}'
                v = lambda k: g.get(A + k)
                stops = ''.join('<stop offset="%s" stop-color="%s" stop-opacity="%s"/>' % (i.get(A + 'offset'), *color(i.get(A + 'color'))) for i in g)
                box = 'gradientUnits="userSpaceOnUse"'
                defs.append(f'<radialGradient id="{n}" {box} cx="{v("centerX")}" cy="{v("centerY")}" r="{v("gradientRadius")}">{stops}</radialGradient>' if v('type') == 'radial' else
                            f'<linearGradient id="{n}" {box} x1="{v("startX")}" y1="{v("startY")}" x2="{v("endX")}" y2="{v("endY")}">{stops}</linearGradient>')
                look['fill' if 'fill' in attr.get('name') else 'stroke'] = f'url(#{n})'
            body.append('<path d="%s" %s/>' % (e.get(A + 'pathData'), ' '.join(f'{k}="{v}"' for k, v in look.items())))
    walk(ET.parse(os.path.join(RES, 'drawable', name)).getroot())
    return f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 108 108"><defs>{"".join(defs)}</defs>{"".join(body)}</svg>'


def picture(name): return Image.open(os.path.join(RES, 'drawable-nodpi', name + '.webp')).convert('RGBA')


Image.open(io.BytesIO(cairosvg.svg2png(svg('ic_launcher.xml').encode(), output_width=512, output_height=512))).convert('RGB').save(os.path.join(OUT, 'icon-512.png'))

W, H = 1024, 500
hall = picture('bg_home'); scale = W / hall.width
hall = hall.resize((W, int(hall.height * scale)), Image.LANCZOS)
art = ImageEnhance.Brightness(hall.crop((0, int(hall.height * .10), W, int(hall.height * .10) + H))).enhance(.62)
def place(name, height, centre, top, flip=False):
    i = picture(name); i = i.resize((int(i.width * height / i.height), height), Image.LANCZOS)
    if flip: i = i.transpose(Image.FLIP_LEFT_RIGHT)
    layer = Image.new('RGBA', (W, H)); layer.paste(i, (centre - i.width // 2, top)); art.alpha_composite(layer)
place('char_orion', 640, 150, 8, True); place('char_lyra', 640, 874, 8)
fade = Image.new('L', (1, H)); fade.putdata([int(235 * max(0, (y - 300) / 200)) for y in range(H)])
dark = Image.new('RGBA', (W, H), (8, 4, 5, 255)); dark.putalpha(fade.resize((W, H))); art.alpha_composite(dark)
row = ['piece_w_r', 'piece_w_n', 'piece_w_q', 'piece_w_k', 'piece_b_k', 'piece_b_q', 'piece_b_n', 'piece_b_r']
for n, name in enumerate(row): place(name, 150, 512 + int((n - 3.5) * 74), 338)
font = ImageFont.truetype(next(p for p in ('/usr/share/fonts/truetype/dejavu/DejaVuSerif-Bold.ttf', '/usr/share/fonts/truetype/liberation/LiberationSerif-Bold.ttf') if os.path.exists(p)), 66)
for n, line in enumerate(('OBSIDIAN', 'GAMBIT')):
    mask = Image.new('L', (W, H)); ImageDraw.Draw(mask).text((512, 120 + n * 78), line, 255, font, anchor='mm')
    glow = Image.new('RGBA', (W, H), (4, 1, 2, 255)); glow.putalpha(mask.filter(ImageFilter.GaussianBlur(9)).point(lambda v: min(255, v * 3))); art.alpha_composite(glow)
    gold = Image.new('RGB', (1, H)); top = 90 + n * 78
    gold.putdata([tuple(int(a + (b - a) * min(1, max(0, (y - top) / 60))) for a, b in zip((255, 236, 170), (190, 116, 40))) for y in range(H)])
    metal = gold.resize((W, H)).convert('RGBA'); metal.putalpha(mask); art.alpha_composite(metal)
art.convert('RGB').save(os.path.join(OUT, 'feature-1024x500.png'))

# Screenshots of the emulator, without the system bars, as the store wants at most 2:1.
if len(sys.argv) > 1:
    for n, path in enumerate(sys.argv[1:], 1):
        i = Image.open(path).convert('RGB')
        i.crop((0, 128, i.width, 128 + min(i.height - 254, i.width * 2))).save(os.path.join(OUT, f'screenshot-{n}.png'))
