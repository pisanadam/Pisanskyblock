"""Menu arka planlari, ikonlar, rutbe rozetleri, sesler."""
from lib import *
import numpy as np, subprocess, tempfile

F = {  # 3x5 kucuk harfler
 'A':'.#.#.#####.##.#','B':'##.#.###.#.###.','C':'.###..#..#...##','Ç':'.###..#...##.#.','D':'##.#.##.##.###.','E':'####..##.#..###','F':'####..##.#..#..','G':'.###..#.##.#.##','H':'#.##.#####.##.#','I':'###.#..#..#.###',
 'İ':'.#.....#..#..#.','K':'#.##.###.#.##.#','L':'#..#..#..#..###','M':'#.#####.##.##.#','N':'##.#.##.##.##.#','O':'####.##.##.####','P':'####.#####..#..','R':'##.#.###.#.##.#','S':'.###...#...###.','T':'###.#..#..#..#.','U':'#.##.##.##.####','V':'#.##.##.##.#.#.','Y':'#.##.#.#..#..#.','Z':'###..#.#.#..###','Ş':'.###...#.##..#.'}
def word(im, x, y, w, c):
    for ch in w:
        g = F[ch].ljust(15, '.')
        for i, v in enumerate(g):
            if v == '#': im.putpixel((x + i % 3, y + i // 3), (*c, 255))
        x += 4
    return x

GLYPHS = {}
def glyph(prov, ch, name, im, ascent):
    im.save(path('pisan/textures/font/%s.png' % name), optimize=True)
    prov.append({'type': 'bitmap', 'file': 'pisan:font/%s.png' % name, 'ascent': ascent, 'height': im.size[1], 'chars': [ch]}); GLYPHS[name] = (ch, im.size[0])

RANKS = [('caylak', 'ÇAYLAK', '#8b9099'), ('oyuncu', 'OYUNCU', '#3fae4a'), ('usta', 'USTA', '#2ba7c9'), ('elit', 'ELİT', '#c04bd6'), ('efsane', 'EFSANE', '#e59a1c')]

def badge(w, c, star):
    c = hx(c); W = len(w) * 4 + 5 + (6 if star else 0); im = Image.new('RGBA', (W, 9))
    for x in range(W):
        for y in range(9):
            if (x in (0, W - 1)) and (y in (0, 8)): continue
            e = x in (0, W - 1) or y in (0, 8); im.putpixel((x, y), (*shade(c, -.45 if e else .22 if y == 1 else -.12 if y == 7 else 0), 255))
    x = 3
    if star:
        for dx, dy in ((2, 0), (1, 1), (2, 1), (3, 1), (0, 2), (1, 2), (2, 2), (3, 2), (4, 2), (1, 3), (2, 3), (3, 3), (2, 4)): im.putpixel((x + dx - 1, 2 + dy), (255, 240, 150, 255))
        x += 6
    word(im, x + 0, 3, w, shade(c, -.6)); word(im, x + 0, 2, w, (255, 255, 255)); return im

def menu(rows, c1, c2, accent):
    """Sandik menusu arka plani (176 x 114+18*rows); alt envanter dahil."""
    W, H = 176, 114 + 18 * rows; im = Image.new('RGBA', (W, H)); a, b, ac = hx(c1), hx(c2), hx(accent); r = rnd(c1 + str(rows))
    stars = {(r.randrange(W), r.randrange(H)) for _ in range(rows * 14)}
    for y in range(H):
        for x in range(W):
            if (x < 2 or x >= W - 2) and (y < 2 or y >= H - 2) and (x in (0, W - 1) or y in (0, H - 1)): continue
            d = min(x, y, W - 1 - x, H - 1 - y); c = shade(mix(a, b, y / H), (r.random() - .5) * .05)
            if (x, y) in stars: c = shade(c, .3)
            if d == 0: c = shade(ac, -.6)
            elif d == 1: c = shade(ac, .2)
            elif d == 2: c = ac
            elif d == 3: c = shade(ac, -.5)
            im.putpixel((x, y), (*c, 255))
    def slot(x, y, dark):
        for i in range(18):
            for j in range(18):
                e = i == 0 or j == 0; f = i == 17 or j == 17
                im.putpixel((x + i, y + j), (*(shade(ac, -.55) if e else shade(ac, -.05) if f else shade(dark, (.05 if (i + j) % 2 else 0))), 255))
    dk = shade(mix(a, b, .5), -.45)
    for q in range(rows):
        for i in range(9): slot(7 + 18 * i, 17 + 18 * q, dk)
    for q in range(3):
        for i in range(9): slot(7 + 18 * i, H - 83 + 18 * q, dk)
    for i in range(9): slot(7 + 18 * i, H - 25, dk)
    for cx, cy in ((5, 5), (W - 6, 5), (5, H - 6), (W - 6, H - 6)):   # kose taslari
        for i in range(-3, 4):
            for j in range(-3, 4):
                if abs(i) + abs(j) <= 3: im.putpixel((cx + i, cy + j), (*shade(ac, .5 if i + j < 0 else -.1), 255))
    for x in range(8, W - 8): im.putpixel((x, H - 96), (*shade(ac, -.3), 255))
    # "Envanter" yazisi koyu gri cizilir: altina acik serit
    for y in range(H - 95, H - 84):
        for x in range(6, 72): im.putpixel((x, y), (*mix(im.getpixel((x, y))[:3], (235, 235, 235), .55), 255))
    return im

def ui():
    prov = [{'type': 'space', 'advances': {'\uf801': -8, '\uf802': -169, '\uf803': 1}}]
    k = {'K': '#7a4a08', 'O': '#c9861a', 'Y': '#f2b92c', 'L': '#ffe88f', 'W': '#fffbe0'}
    coin = Image.new('RGBA', (9, 9))
    for y, l in enumerate(['..KKKKK..', '.KLLLYYK.', 'KLYYYYYOK', 'KLYLLYOOK', 'KLYLYOYOK', 'KYYLLYOOK', 'KYYLYYOOK', '.KYOOOOK.', '..KKKKK..']):
        for x, ch in enumerate(l):
            if ch != '.': coin.putpixel((x, y), (*hx(k[ch]), 255))
    glyph(prov, '\ue001', 'coin', coin, 8)
    for i, (id, w, c) in enumerate(RANKS): glyph(prov, chr(0xe010 + i), 'rutbe_' + id, badge(w, c, id == 'efsane'), 8)
    glyph(prov, '\ue020', 'etiket_kral', badge('KRAL', '#c9861a', True), 8)
    themes = {'kasa': (4, '#2a1a4a', '#120a26', '#b06be8'), 'aksesuar': (6, '#3a1530', '#170a1c', '#f08ac0'), 'mobilya': (6, '#3b2716', '#1a100a', '#d9a25a'), 'kazma': (3, '#2b1450', '#10081f', '#c77bff'), 'mod': (3, '#12304f', '#0a1524', '#5fc2ff')}
    for i, (n, t) in enumerate(themes.items()): glyph(prov, chr(0xe100 + i), 'menu_' + n, menu(*t), 13)
    put_json('minecraft/font/default.json', {'providers': prov})

# ================================================================ sesler
R = 32000
def env(n, a=.01, d=3.): t = np.arange(n) / R; return np.minimum(1, t / a) * np.exp(-t * d)
def tone(f, s, d=4., wave='sin', a=.005):
    n = int(R * s); t = np.arange(n) / R; f = np.asarray(f(t) if callable(f) else np.full(n, float(f))); ph = 2 * np.pi * np.cumsum(f) / R
    w = np.sin(ph) if wave == 'sin' else np.sign(np.sin(ph)) * .5 if wave == 'kare' else 2 * ((ph / 2 / np.pi) % 1) - 1
    return w * env(n, a, d)
def noise(s, d=6., lo=0, hi=8000, a=.003, seed=1):
    n = int(R * s); x = np.random.default_rng(seed).standard_normal(n); f = np.fft.rfft(x); q = np.fft.rfftfreq(n, 1 / R); f[(q < lo) | (q > hi)] = 0; x = np.fft.irfft(f, n); return x / np.abs(x).max() * env(n, a, d)
def put(b, x, at, g=1.):
    i = int(at * R); n = min(len(x), len(b) - i); b[i:i + n] += x[:n] * g; return b

def sounds():
    S = {}; Z = lambda s: np.zeros(int(R * s))
    b = Z(2.6); put(b, noise(.5, 9, 200, 1500), 0, .5)
    for i in range(6): put(b, noise(.05, 60, 800, 5000, seed=i), .1 + i * .11, .25)
    for i, f in enumerate((523, 659, 784, 1047, 1319, 1568)): put(b, tone(f, 1.2, 4) + .4 * tone(f * 2, 1.2, 6), .85 + i * .09, .4)
    S['kasa_ac'] = b
    b = Z(2.2); put(b, tone(lambda t: 70 + 40 * np.sin(t * 9) - 14 * t, 2.1, 1.3, 'testere', .12), 0, .7); put(b, noise(2.1, 1.5, 60, 900, .15), 0, .9); S['dev_kukreme'] = b
    b = Z(1.6); put(b, tone(lambda t: 55 + 90 * np.exp(-t * 14), 1.5, 3.4), 0, 1.); put(b, noise(1.2, 5, 20, 1400), 0, .9); S['dev_yumruk'] = b
    b = Z(1.8); put(b, tone(lambda t: 48 + 160 * np.exp(-t * 22), 1.4, 3.6), 0, 1.); put(b, noise(1.6, 4.2, 30, 3500, .001, 3), 0, .9); S['top_atis'] = b
    b = Z(.5); put(b, tone(880, .12, 14, 'kare'), 0, .4); put(b, tone(1320, .2, 12, 'kare'), .11, .4); S['robot_bip'] = b
    b = Z(.7); put(b, noise(.6, 7, 300, 2600, .1), 0, .8); S['kanat'] = b
    b = Z(1.4); [put(b, tone(f, 1., 5) + .3 * tone(f * 2.76, 1., 9), i * .07, .5) for i, f in enumerate((1175, 1480, 1760, 2349))]; S['kristal'] = b
    b = Z(2.4); [put(b, tone(f, .9, 3, 'testere', .03) * .5 + tone(f * 2, .9, 3, 'sin', .03) * .5, at, .5) for f, at in ((392, 0), (392, .22), (392, .36), (523, .5), (659, .8), (784, 1.1))]; S['kral_boru'] = b
    js = {}
    for n, x in S.items():
        x = np.tanh(x * 1.2); x = x / np.abs(x).max() * .85; x[-400:] *= np.linspace(1, 0, 400); out = path('pisan/sounds/%s.ogg' % n)
        subprocess.run(['ffmpeg', '-v', 'error', '-y', '-f', 's16le', '-ar', str(R), '-ac', '1', '-i', '-', '-map_metadata', '-1', '-fflags', '+bitexact', '-flags:a', '+bitexact', '-c:a', 'libvorbis', '-q:a', '2', out], input=(x * 32767).astype('<i2').tobytes(), check=True)
        js[n] = {'sounds': ['pisan:' + n]}
    put_json('pisan/sounds.json', js)
