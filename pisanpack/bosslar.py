"""Boss topraklari: 4 elementin bossu ve cevrelerindeki yaratiklar."""
from lib import *

def cracks(name, c, hot, seed, n=5):
    """Saydam zemin ustunde parlayan catlaklar (kutunun ustune gecirilir)."""
    r = rnd(seed); cells = {}
    for _ in range(n):
        x, y = r.randrange(16), r.randrange(16); dx, dy = r.choice([(1, 1), (1, -1), (0, 1), (1, 0)])
        for i in range(r.randrange(5, 11)):
            cells[(x % 16, y % 16)] = i
            if r.random() < .45: dx, dy = r.choice([(1, 1), (1, -1), (0, 1), (1, 0), (-1, 1)])
            if r.random() < .5: x += dx
            else: y += dy
    fr = []
    for f in range(8):
        im = Image.new('RGBA', (16, 16)); p = im.load()
        for (x, y), i in cells.items(): p[x, y] = (*mix(hx(c), hx(hot), .5 + .5 * math.sin(f / 8 * 2 * math.pi + i * .7)), 255)
        fr.append(im)
    save_tex(name, fr, 4)

def brick(name, c, edge, dark):
    """Yontulmus tas: acik ust kenar, koyu alt kenar, 8x8 bloklar."""
    r = rnd(name); im = Image.new('RGBA', (16, 16)); p = im.load()
    for y in range(16):
        for x in range(16):
            u, v = (x + (4 if y // 8 % 2 else 0)) % 8, y % 8
            k = hx(edge) if v == 0 or u == 0 else hx(dark) if v == 7 or u == 7 else hx(c)
            p[x, y] = (*shade(k, (r.random() - .5) * .16), 255)
    save_tex(name, [im])

def materials():
    brick('b_lavtas', '#35303c', '#4b4553', '#1f1b25'); mat('b_kor', '#211c26', 'stone'); cracks('b_lavcatlak', '#ff5a0c', '#ffd24a', 'lavc'); mat('b_kordis', '#ffb648', 'noise')
    brick('b_buztas', '#6ea3cf', '#a9d6f2', '#41719c'); mat('b_derinbuz', '#345f91', 'stone'); cracks('b_buzcatlak', '#7fe3ff', '#ffffff', 'buzc'); mat('b_kristal', '#bdf0ff', 'gem'); mat('b_kar', '#f4fbff', 'noise')
    brick('b_yosuntas', '#6d6a58', '#8d8a70', '#45432f'); mat('b_yosun', '#5a8f35', 'leaf'); mat('b_kok', '#5a3a20', 'wood'); mat('b_kabuk', '#3d2816', 'wood'); cracks('b_yosuncatlak', '#7dff4a', '#eaffb0', 'yosc', 4); mat('b_mantar', '#c7372f', 'noise'); mat('b_cicek', '#ffd84a', 'noise')
    brick('b_firtinatas', '#4a4a78', '#7676ad', '#2b2b4e'); mat('b_bulut', '#8f95bd', 'cloth'); mat('b_bulutacik', '#cfd6f2', 'cloth'); cracks('b_simsek', '#a8f4ff', '#ffffff', 'simc', 6); mat('b_simsekisik', '#6bd8ff', 'glow', '#ffffff'); mat('b_pirinc', '#d9a441', 'metal')
    def face(n, rows, pal): pixels(n, rows, pal)
    face('y_lav', ['KKKKKKKKKKKK', 'YYYKKKKKKYYY', 'KYYYYKKYYYYK', 'KKYWYKKYWYKK', 'KKKYKKKKYKKK', 'KKKKKLLKKKKK', 'KKKKKLLKKKKK', 'KLKLKLKLKLKL'], {'K': '#2a2530', 'Y': '#ff9a1f', 'W': '#fff3b0', 'L': '#ff5a0c'})
    face('y_buz', ['KKKKKKKKKKKK', 'KKKKKKKKKKKK', 'WWKKKKKKKKWW', 'KWWWKKKKWWWK', 'KKCWWKKWWCKK', 'KKKKKKKKKKKK', 'KKKKLLLLKKKK', 'KKKLLLLLLKKK'], {'K': '#3f6f9f', 'W': '#e9fdff', 'C': '#7fe3ff', 'L': '#a9d6f2'})
    face('y_kok', ['KKKKKKKKKKKK', 'BBBKKKKKKBBB', 'KBBBKKKKBBBK', 'KKGGBKKBGGKK', 'KKGWGKKGWGKK', 'KKKGKKKKGKKK', 'KKKKKBBKKKKK', 'KKKKBBBBKKKK'], {'K': '#5a3a20', 'B': '#2e1c0e', 'G': '#7dff4a', 'W': '#f4ffd0'})
    face('y_firtina', ['KKKKKKKKKKKK', 'KKKKKKKKKKKK', 'CCKKKKKKKKCC', 'KCWCKKKKCWCK', 'KKCWWCCWWCKK', 'KKKCCKKCCKKK', 'KKKKKKKKKKKK', 'KKKKKKKKKKKK'], {'K': '#20203c', 'C': '#4fc8ff', 'W': '#ffffff'})

def rk(s, x1, y1, z1, x2, y2, z2, m, cr=None, e=.12, **k):
    """Kutu + ustune parlayan catlak kilifi."""
    s.box(x1, y1, z1, x2, y2, z2, m, **k)
    if cr: s.box(min(x1, x2) - e, min(y1, y2) - e, min(z1, z2) - e, max(x1, x2) + e, max(y1, y2) + e, max(z1, z2) + e, cr, glow=15, skip=('down',), **{a: b for a, b in k.items() if a == 'rot'})

def horn(s, x, y, z, k, ms, w=2.2, lean=22.5, axis='z'):
    """Yukari incelen boynuz/kristal: ms = alt, orta, uc malzemesi."""
    o = (x, y, z); a = -lean * k
    s.box(x - w / 2, y, z - w / 2, x + w / 2, y + 4 * w / 2.2, z + w / 2, ms[0], rot=(axis, a, o)); w2 = w * .72
    s.box(x - w2 / 2, y + 3.6 * w / 2.2, z - w2 / 2, x + w2 / 2, y + 7 * w / 2.2, z + w2 / 2, ms[1], rot=(axis, a, o)); w3 = w * .42
    s.box(x - w3 / 2, y + 6.6 * w / 2.2, z - w3 / 2, x + w3 / 2, y + 9.6 * w / 2.2, z + w3 / 2, ms[2], rot=(axis, a, o), glow=14)

# ================================================================ ATES: Lav Muhafizi
def lav():
    r = Rig('boss_lav'); T, K, C, L, H = 'b_lavtas', 'b_kor', 'b_lavcatlak', 'lav', 'b_kordis'
    b = r.part('govde', (0, 20, 0))
    rk(b, -7, 17, -5, 7, 25, 5, K, C); rk(b, -11, 24, -6.5, 11, 39, 7, T, C); b.box(-13, 33, -7.4, 13, 40, 8, T); b.box(-9, 39, -5, 9, 42, 9, K)
    for i, x in enumerate((-6, -3, 0, 3, 6)): b.box(x - .9, 25.5, -7.2, x + .9, 32.4, -6.2, L, glow=15)            # izgara gogus
    b.box(-7.6, 24.6, -7.6, 7.6, 26, -6.2, K); b.box(-7.6, 32, -7.8, 7.6, 33.6, -6.2, K); b.box(-8, 16.4, -5.8, 8, 19.6, 5.8, T); b.cube(0, 18, -6, 4, 3.4, 1.2, L, glow=15)
    for x, z in ((-9, 3), (9, 3), (-4.6, 7), (4.6, 7)): horn(b, x, 38, z, (x > 0) - (x < 0), (K, K, L), 3.2)               # bacalar
    b.box(-1.6, 24, 6.6, 1.6, 38, 8.4, L, glow=14)
    h = r.part('kafa', (0, 38, -5)); rk(h, -6, 37, -13, 6, 47, -1, T, None, faces={'north': 'y_lav'}, glow=4); h.box(-6.6, 45, -13.6, 6.6, 48, -.6, K); h.box(-2, 47.6, -12, 2, 50.4, -8, T); h.box(-1.2, 50, -11.2, 1.2, 51.6, -8.8, L, glow=15)
    for k in (1, -1): h.box(k * 6, 42, -9.4, k * 9.6, 45, -5.4, K); h.box(k * 8.2, 43, -9, k * 10.6, 50, -6, K, rot=('z', -22.5 * k, (k * 9.4, 44, -7.5))); h.box(k * 10.8, 49, -8.4, k * 12.4, 54, -6.6, H, glow=10)
    j = r.part('cene', (0, 38.6, -4)); rk(j, -5.6, 33.6, -13.4, 5.6, 37.4, -3, K)
    for x in (-4.4, -1.5, 1.5, 4.4): j.box(x - .8, 37, -13.2, x + .8, 39.6, -11.8, H, glow=6)
    a = r.part('kolsag', (13, 36, 0)); rk(a, 11, 31, -5.6, 20, 41, 5.6, T, C); a.box(10.8, 39.4, -6, 20.6, 42, 6, K); horn(a, 17, 41.6, 0, 1, (K, K, L), 2.6)
    a.box(12.4, 21, -3.8, 18.6, 31.6, 3.8, K); a.box(12, 24, -4.2, 19, 25.6, 4.2, L, glow=14)
    rk(a, 8.6, 4, -9.4, 22.6, 20.6, 9.4, T, C); a.box(8, 2.4, -10, 23.2, 6, 10, K); a.box(8, 18.6, -10, 23.2, 22, 10, K); a.box(12.4, 9.4, -10.2, 18.8, 15.6, -9, L, glow=15); a.box(12.4, 9.4, 9, 18.8, 15.6, 10.2, L, glow=15)  # cekic yumruk
    a = r.part('kolsol', (-13, 36, 0)); rk(a, -20, 31, -5.6, -11, 41, 5.6, T, C); a.box(-20.6, 39.4, -6, -10.8, 42, 6, K); horn(a, -17, 41.6, 0, -1, (K, K, L), 2.6)
    a.box(-18.6, 21, -3.8, -12.4, 31.6, 3.8, K); a.box(-19, 24, -4.2, -12, 25.6, 4.2, L, glow=14); rk(a, -20, 13, -5.4, -11, 22, 5.4, T, C)
    for z in (-3.8, 0, 3.8): a.box(-19.6, 9.4, z - 1.5, -16.8, 13.6, z + 1.5, K); a.box(-19.2, 7.6, z - 1, -17.2, 9.6, z + 1, H, glow=8)
    a.box(-13, 10.4, -2, -10.6, 14.6, 1.6, K)
    for k, n in ((1, 'sag'), (-1, 'sol')):
        l = r.part('bacak' + n, (k * 5, 18, 0)); rk(l, k * 1.2, 8, -4, k * 8.8, 18.6, 4, K, C); rk(l, k * .8, 0, -5, k * 9.6, 9, 5, T, C); l.box(k * .4, 0, -7.4, k * 10, 3.4, 5.4, K)
        for x in (2, 5, 8): l.box(k * (x - .9), 0, -8.8, k * (x + .9), 2.2, -7, H, glow=6)
        l.box(k * 2.4, 9.6, -5.4, k * 7.8, 12.4, -4, L, glow=14)
    r.done('ikon_boss_lav')

# ================================================================ BUZ: Buzul Krali
def buz():
    r = Rig('boss_buz'); T, K, C, G, W = 'b_buztas', 'b_derinbuz', 'b_buzcatlak', 'b_kristal', 'b_kar'
    b = r.part('govde', (0, 22, 0)); rk(b, -5.6, 19, -4, 5.6, 27, 4, K, C); rk(b, -9, 26, -5.6, 9, 40, 6, T, C); b.box(-10.4, 35, -6.4, 10.4, 41, 7, K); b.box(-11, 39.6, -7, 11, 43, 7.6, W)
    b.cube(0, 32, -5.8, 6, 6, 2, G, rot=('z', 45, (0, 32, -5.8)), glow=12); b.cube(0, 32, -6.6, 3, 3, 1.6, 'buzisik', rot=('z', 45, (0, 32, -6.6)), glow=15)
    b.box(-7, 17.6, -5, 7, 20.6, 5, W)
    for x in (-5.6, -2.8, 0, 2.8, 5.6): b.box(x - 1, 13.6 - abs(x) * .3, -5.2, x + 1, 18, -4, G, glow=4)              # buz sacagi etek
    for x, z, w, k in ((0, 7, 4.4, 0), (-5, 6.4, 3.6, -1), (5, 6.4, 3.6, 1), (-9, 5, 2.8, -1), (9, 5, 2.8, 1)): horn(b, x, 33, z, k, (K, G, 'buzisik'), w)
    b.box(-7, 8, 5.4, 7, 39, 6.8, 'mavi'); b.box(-7.4, 6.4, 5.2, 7.4, 9, 7, W)                                          # pelerin
    h = r.part('kafa', (0, 41, -2)); h.box(-5.4, 41, -8.6, 5.4, 51, 2.4, T, faces={'north': 'y_buz'}, glow=4); h.box(-5.8, 47.4, -9, 5.8, 49.4, 2.8, 'b_pirinc')
    for x, y in ((-5, 4), (-2.5, 6), (0, 9), (2.5, 6), (5, 4)): h.box(x - 1.1, 49, -9, x + 1.1, 49 + y, -7, G, glow=9)
    for z in (-4.6, -1, 2): [h.box(k * 4.2, 49, z - 1, k * 6, 53.4, z + 1, G, glow=9) for k in (1, -1)]
    for x, y in ((-4, 7), (-2, 10), (0, 12.6), (2, 10), (4, 7)): h.box(x - 1.05, 44 - y, -9.8, x + 1.05, 44.6, -8.2, W)            # sakal
    j = r.part('cene', (0, 42, -2)); j.box(-4.4, 39.4, -8.4, 4.4, 41.2, -1, K)
    a = r.part('kolsag', (11, 38, 0)); rk(a, 9.4, 33, -5, 18, 42, 5, T, C); a.box(9, 40.4, -5.6, 18.6, 43.6, 5.6, W); [horn(a, x, 42, z, 1, (K, G, 'buzisik'), 2.6) for x, z in ((13, -2.6), (16, 2))]
    a.box(11, 22, -3.4, 16.6, 33.6, 3.4, K); a.box(10.4, 20.4, -4, 17.2, 26, 4, W); a.box(11.4, 16, -3, 16.4, 21, 3, T)
    a.box(12.8, 16.8, -9, 15, 19.4, 5, 'b_pirinc'); a.box(12.4, 14.4, -11.4, 15.4, 21.8, -9, 'b_pirinc'); a.box(13, 14.8, -28, 14.8, 21.4, -11, G, glow=9); a.box(13.2, 16, -33.5, 14.6, 20.2, -28, G, glow=11); a.box(13.5, 17.2, -13, 14.3, 19, -34.6, 'buzisik', glow=15)  # buz kilici
    a = r.part('kolsol', (-11, 38, 0)); rk(a, -18, 33, -5, -9.4, 42, 5, T, C); a.box(-18.6, 40.4, -5.6, -9, 43.6, 5.6, W); [horn(a, x, 42, z, -1, (K, G, 'buzisik'), 2.6) for x, z in ((-13, -2.6), (-16, 2))]
    a.box(-16.6, 22, -3.4, -11, 33.6, 3.4, K); a.box(-17.2, 20.4, -4, -10.4, 26, 4, W); rk(a, -17.6, 13, -4.4, -10.4, 21, 4.4, T, C)
    for z in (-3.2, 0, 3.2): a.box(-17.4, 8, z - 1.1, -15.4, 13.6, z + 1.1, G, glow=7)
    for k, n in ((1, 'sag'), (-1, 'sol')):
        l = r.part('bacak' + n, (k * 4, 19, 0)); l.box(k * .8, 9, -3.4, k * 7, 19.6, 3.4, K); rk(l, k * .4, 0, -4.2, k * 7.8, 10, 4.2, T, C); l.box(k * .2, 0, -6.6, k * 8, 3, 4.6, K); l.box(k * .2, 9, -4.6, k * 8, 11.8, 4.6, W); l.box(k * 2.6, 11, -5, k * 5.4, 15.4, -3.6, G, glow=9)
    r.done('ikon_boss_buz')

# ================================================================ TOPRAK: Kadim Kok
def kok():
    r = Rig('boss_kok'); T, K, B, Y, C = 'b_yosuntas', 'b_kok', 'b_kabuk', 'b_yosun', 'b_yosuncatlak'
    b = r.part('govde', (0, 19, 0)); b.box(-7, 16, -5, 7, 25, 5.4, K); rk(b, -10.6, 24, -6.6, 10.6, 39, 7.6, T, C); b.box(-12, 37, -7.4, 12, 41, 9, Y); b.box(-8, 40, -4, 8, 42.6, 8, Y)
    b.cube(0, 31, -6.8, 7, 8, 1.6, B); b.cube(0, 31, -7.4, 4.4, 5.4, 1.6, 'yesilisik', glow=15)
    for k in (1, -1): b.box(k * 3, 25, -7.8, k * 5, 38, -6.4, K, rot=('z', 22.5 * k, (k * 4, 31, -7))); b.box(k * 7, 24, -7.4, k * 8.8, 36, -6.2, K); b.box(k * 8.6, 19, 5, k * 6.4, 34, 8.4, K)
    b.box(-7.8, 15, -5.8, 7.8, 18, 6, Y); [b.box(x - .7, 8 + abs(x) * .6, -6, x + .7, 16, -5, Y) for x in (-6, -3.4, -.6, 2.2, 5.4)]
    for x, z, w, t in ((-7, 5, 5, 5), (6, 6, 6.4, 7), (0, 8, 4, 3.6)): b.box(x - .9, 41, z - .9, x + .9, 41 + t, z + .9, 'krem'); b.box(x - w / 2, 41 + t, z - w / 2, x + w / 2, 43.6 + t, z + w / 2, 'b_mantar'); b.box(x - w / 4, 43.5 + t, z - w / 4, x + w / 4, 44.6 + t, z + w / 4, 'krem')
    h = r.part('kafa', (0, 37, -5)); h.box(-6, 36, -13, 6, 46, -2, K, faces={'north': 'y_kok'}, glow=3); h.box(-6.6, 44, -13.8, 6.6, 47.6, -1.4, Y); h.box(-1.2, 38.4, -14.4, 1.2, 42, -12.8, B)
    for k in (1, -1):
        h.box(k * 4, 46, -8.6, k * 6.6, 54, -6, B, rot=('z', -22.5 * k, (k * 5, 46, -7.3))); h.box(k * 7.4, 51, -8.4, k * 9.6, 60, -6.2, B); h.box(k * 9, 53, -8.2, k * 14, 55, -6.4, B); h.box(k * 12.4, 54, -8.2, k * 14.2, 59.6, -6.4, B); h.box(k * 3.6, 55, -8.2, k * 8, 56.8, -6.4, B)
        h.box(k * 6.4, 58.6, -9.4, k * 11, 62, -5.2, Y); h.box(k * 11, 58, -9, k * 15.6, 61, -5.4, Y); h.box(k * 2, 55.4, -9, k * 5, 58, -5.6, Y); h.cube(k * 13.4, 61.4, -7.2, 1.6, 1.4, 1.6, 'b_cicek', glow=9); h.cube(k * 8.6, 62.6, -7.2, 1.8, 1.6, 1.8, 'b_cicek', glow=9)
        h.box(k * 6, 40, -9, k * 9.4, 42, -7, Y, rot=('z', 22.5 * k, (k * 6, 41, -8)))
    j = r.part('cene', (0, 37.4, -4)); j.box(-5, 32.4, -13.2, 5, 36.4, -4, K)
    for x, y in ((-4, 27), (-2, 24), (0, 21.6), (2, 24), (4, 27)): j.box(x - .9, y, -13.6, x + .9, 34, -12.2, Y)
    a = r.part('kolsag', (12, 35, 0)); rk(a, 10.4, 30, -5.6, 19.6, 40.4, 5.8, T, C); a.box(9.8, 38.6, -6.4, 20.2, 41.6, 6.6, Y); a.box(12, 19, -3.6, 18, 30.6, 3.6, K); a.box(11.4, 12.4, -4.4, 18.8, 20, 4.4, B)
    a.box(11.8, 4, -8, 18.4, 26, -4.2, B); a.box(10.2, .2, -12.4, 20, 9, -1.4, K); a.box(9.6, 2, -13, 20.6, 4.4, -.8, B); [a.box(x - .9, y, z - .9, x + .9, y + 1.8, z + .9, 'kemik') for x, y, z in ((9.4, 5.6, -7), (20.8, 0, -5), (20.8, 6, -9), (15, 3, -13.6), (12, 7, -13.4))]; a.box(10, 8.4, -12.6, 15, 10, -6, Y)   # kutuk
    a = r.part('kolsol', (-12, 35, 0)); rk(a, -19.6, 30, -5.6, -10.4, 40.4, 5.8, T, C); a.box(-20.2, 38.6, -6.4, -9.8, 41.6, 6.6, Y); a.box(-18, 18, -3.6, -12, 30.6, 3.6, K); rk(a, -20, 9.6, -5.4, -10.6, 19, 5.4, T, C); a.box(-20.4, 17, -5.8, -10.2, 19.6, 5.8, Y)
    for z in (-3.8, 0, 3.8): a.box(-19.6, 5.4, z - 1.4, -16.8, 10, z + 1.4, B)
    for k, n in ((1, 'sag'), (-1, 'sol')):
        l = r.part('bacak' + n, (k * 5, 17, 0)); l.box(k * 1.4, 6, -4, k * 8.6, 17.6, 4.4, K); rk(l, k * .8, 0, -5, k * 9.4, 8, 5.4, T, C); l.box(k * .6, 6.8, -5.4, k * 9.6, 8.8, 5.8, Y)
        for x, z in ((1.6, -7), (5, -8), (8.4, -7), (10, 0)): l.box(k * (x - 1.1), 0, z - 1, k * (x + 1.1), 2.4, z + 4, B)
    r.done('ikon_boss_kok')

# ================================================================ FIRTINA: Firtina Efendisi (ayaksiz, hortum ustunde)
def firtina():
    r = Rig('boss_firtina'); T, K, C, S, P = 'b_firtinatas', 'b_bulut', 'b_simsek', 'b_simsekisik', 'b_pirinc'
    b = r.part('govde', (0, 30, 0)); b.box(-5, 23, -3.6, 5, 30, 3.6, K); rk(b, -9.4, 29, -5.4, 9.4, 42, 6, T, C); b.box(-11, 38, -6.2, 11, 43, 6.8, P); b.box(-9, 42, -5, 9, 44.4, 6, T)
    b.cube(0, 35, -5.8, 6.6, 6.6, 1.8, P, rot=('z', 45, (0, 35, -5.8))); b.cube(0, 35, -6.6, 4, 4, 1.8, S, rot=('z', 45, (0, 35, -6.6)), glow=15); b.box(-6.4, 26.8, -4.6, 6.4, 29.4, 4.8, P)
    h = r.part('kafa', (0, 43, -1)); h.box(-5.4, 43, -7.6, 5.4, 53, 3.4, T, faces={'north': 'y_firtina'}, glow=5); h.box(-6, 49, -8.2, 6, 51.2, 4, P); h.box(-1.4, 50, -8.8, 1.4, 57, 3, P); h.box(-.8, 56, -7.6, .8, 61, 2, S, glow=15)
    for k in (1, -1):                                                                               # simsek boynuz: zikzak
        h.box(k * 5, 47, -3.6, k * 9, 49.4, -1.2, P); h.box(k * 7.4, 48, -3.4, k * 9.6, 54, -1.4, S, glow=15); h.box(k * 9, 52, -3.4, k * 12.6, 54.2, -1.4, S, glow=15); h.box(k * 11, 53, -3.4, k * 13, 60, -1.4, S, glow=15); h.box(k * 5.2, 41, -7, k * 6.6, 47, -2, P)
    for k, n in ((1, 'sag'), (-1, 'sol')):
        a = r.part('kol' + n, (k * 13, 38, 0)); rk(a, k * 11, 34, -5, k * 19, 42.4, 5, T, C); a.box(k * 10.6, 41, -5.6, k * 19.6, 44, 5.6, P); a.box(k * 14, 43.6, -1.4, k * 16.8, 50, 1.4, S, rot=('z', -22.5 * k, (k * 15, 44, 0)), glow=14)
        a.cube(k * 15, 29.6, 0, 3, 3, 3, S, glow=15, rot=('y', 45, (k * 15, 29.6, 0))); rk(a, k * 10.6, 14.4, -5.2, k * 19.6, 26.4, 5.2, T, C); a.box(k * 10.2, 23.4, -5.8, k * 20, 26.8, 5.8, P)        # kopuk eldiven, arada kivilcim
        for z in (-3.6, 0, 3.6): a.box(k * 16.6, 9.6, z - 1.4, k * 19.4, 15, z + 1.4, T)
        a.box(k * 10.2, 11, -3, k * 13, 16, 1, T)
        w = r.part('kanat' + n, (k * 6, 38, 6)); w.box(k * 6, 37, 6, k * 12, 40, 8, P)
        for i, (x, y, L) in enumerate(((9, 40, 15), (13, 41, 19), (17, 42, 15), (21, 42, 10))): w.box(k * (x - 1.7), y - L * .55, 6.6, k * (x + 1.7), y + L * .45, 7.4, 'b_bulutacik', rot=('z', -22.5 * k, (k * x, y, 7))); w.box(k * (x - .5), y - L * .5, 6.3, k * (x + .5), y + L * .4, 7.7, S, rot=('z', -22.5 * k, (k * x, y, 7)), glow=15)
    for i, (y, w, hh) in enumerate(((19, 9, 5), (12.6, 7, 5), (6, 4.6, 6))):                           # hortum halkalari
        q = r.part('halka%d' % (i + 1), (0, y, 0))
        for a in (0, 45): q.box(-w, y - hh / 2, -w * .62, w, y + hh / 2, w * .62, (K, 'b_bulutacik')[i % 2], rot=('y', a, (0, y, 0))); q.box(-w * .62, y - hh / 2 + .01, -w, w * .62, y + hh / 2 - .01, w, (K, 'b_bulutacik')[i % 2], rot=('y', a, (0, y, 0)))
        for a, b2 in ((w * 1.18, 0), (-w * 1.18, 0), (0, w * 1.18), (0, -w * 1.18)): q.cube(a, y + 1 - i, b2, 2.2, 1.4, 2.2, S, glow=15)
    r.done('ikon_boss_firtina')

# ================================================================ yaratiklar
def quad(r, m, dark, hoof, x=3, zf=-5, zb=6, h=8, w=2.6, cr=None):
    for i, (k, z) in enumerate(((1, zf), (-1, zf), (1, zb), (-1, zb))):
        l = r.part('bacak%d' % (i + 1), (k * x, h, z)); l.box(k * x - w / 2, h * .4, z - w / 2, k * x + w / 2, h + .8, z + w / 2, m); l.box(k * x - w * .42, 0, z - w * .42, k * x + w * .42, h * .45, z + w * .42, dark); l.box(k * x - w * .55, 0, z - w * .75, k * x + w * .55, 1.4, z + w * .5, hoof)

def creatures():
    # --- ates: koz akrebi
    r = Rig('yar_akrep'); T, K, C, L = 'b_lavtas', 'b_kor', 'b_lavcatlak', 'lav'
    b = r.part('govde', (0, 5, 0)); rk(b, -5, 3.4, -7, 5, 8.4, 5, K, C); b.box(-4, 7.8, -5.6, 4, 9.6, -1.6, T); b.box(-4.4, 7.8, -.8, 4.4, 9.4, 3.4, T); b.box(-3.6, 4, 4.6, 3.6, 7.8, 8, T); [b.cube(k * 2, 7.6, -7.2, 1.3, 1.3, .8, 'ates', glow=15) for k in (1, -1)]; [b.cube(k * .8, 3.6, -7.6, .9, 2, 1.4, 'b_kordis') for k in (1, -1)]
    q = r.part('kuyruk', (0, 6.4, 7)); q.box(-2, 5, 7, 2, 8.6, 11.6, K); q.box(-1.8, 7, 10.4, 1.8, 13, 13.8, T); q.box(-1.6, 12, 9.4, 1.6, 17, 12.4, K); q.box(-1.6, 15.4, 5, 1.6, 18.4, 10.4, T); q.box(-1.3, 13.6, 3.4, 1.3, 17.4, 5.6, L, glow=15); q.box(-.6, 10.4, 3.2, .6, 14, 4.4, 'b_kordis', glow=10)
    for k, n in ((1, 'sag'), (-1, 'sol')):
        a = r.part('kiskac' + n, (k * 4.4, 5.6, -5.6)); a.box(k * 4, 4.6, -9, k * 7, 7, -5, K); rk(a, k * 5, 3.8, -13.4, k * 9.4, 8, -8.6, T, C); a.box(k * 7.4, 4.6, -18, k * 9.2, 7, -13, T); a.box(k * 4.8, 4.8, -17, k * 6.4, 6.8, -13, 'b_kordis')
        l = r.part('ayak' + n, (k * 4.6, 5, 0))
        for z in (-4.4, -.6, 3.2): l.box(k * 4.6, 4.8, z - .7, k * 8.4, 6.4, z + .7, K); l.box(k * 7.6, 0, z - .6, k * 9, 6, z + .6, T); l.box(k * 7.7, 0, z - .7, k * 8.9, 1, z + .7, L, glow=12)
    r.done('ikon_yar_akrep')
    # --- ates: alev ruhu
    r = Rig('yar_alev'); b = r.part('govde', (0, 12, 0)); b.box(-3.6, 10, -3.6, 3.6, 17, 3.6, 'ates', glow=15); rk(b, -4.4, 15, -4.4, 4.4, 18.6, 4.4, K); b.box(-4, 11, -4, 4, 15, -3.4, K); [b.cube(k * 1.9, 13.4, -4, 1.7, 1.5, .8, 'b_kordis', glow=15) for k in (1, -1)]; b.box(-2.6, 10, -4, 2.6, 11.2, -3.4, 'b_kordis', glow=12)
    for x, z, y in ((0, 0, 7), (-2.6, 1, 4.6), (2.6, 1, 5), (0, 3, 4)): b.box(x - 1.3, 18.4, z - 1.3, x + 1.3, 18.4 + y, z + 1.3, 'ates', glow=15); b.box(x - .7, 18 + y, z - .7, x + .7, 20.4 + y, z + .7, 'b_kordis', glow=15)
    b.box(-2.4, 5, -2.4, 2.4, 10.4, 2.4, 'lav', glow=15); b.box(-1.3, 1, -1.3, 1.3, 5.4, 1.3, 'ates', glow=15)
    q = r.part('halka', (0, 11, 0)); [q.cube(x, 11, z, 2.6, 7, 2.6, K) for x, z in ((8, 0), (-8, 0), (0, 8), (0, -8))]; [q.cube(x, 11, z, 1.2, 7.6, 3, 'lav', glow=14) for x, z in ((8, 0), (-8, 0))]; [q.cube(x, 11, z, 3, 7.6, 1.2, 'lav', glow=14) for x, z in ((0, 8), (0, -8))]
    r.done('ikon_yar_alev')
    # --- buz: buz kurdu
    r = Rig('yar_kurt'); W, G, D = 'b_kar', 'b_kristal', 'b_derinbuz'
    b = r.part('govde', (0, 9, 0)); b.box(-3.8, 7, -7, 3.8, 14, 1, W); b.box(-3.2, 7.4, 0, 3.2, 13, 8, 'gokmavi'); b.box(-4.6, 8, -8, 4.6, 15.4, -3, W)
    for z, h in ((-5, 6), (-1.6, 5), (1.8, 4), (5, 3)): b.box(-.9, 13, z - .9, .9, 13 + h, z + .9, G, rot=('x', 22.5, (0, 13, z)), glow=10)
    h = r.part('kafa', (0, 13, -7)); h.box(-3.2, 11, -13, 3.2, 17, -7, W); h.box(-1.7, 11, -17.4, 1.7, 14, -12.6, 'gokmavi'); h.box(-1, 13.4, -17.8, 1, 14.6, -16.4, 'siyah'); [h.cube(k * 1.9, 14.9, -13.1, 1.4, 1, .6, 'buzisik', glow=15) for k in (1, -1)]; [h.box(k * 1.4, 16.6, -10, k * 3.2, 20, -8.4, G, glow=6) for k in (1, -1)]; [h.box(k * .8, 9.4, -16.8, k * 1.5, 11.2, -16, G, glow=8) for k in (1, -1)]
    q = r.part('kuyruk', (0, 12, 8)); q.box(-1.6, 10.6, 7.6, 1.6, 13.8, 13, W); q.box(-1.1, 11, 12.6, 1.1, 13.4, 17, G, glow=8)
    quad(r, W, 'gokmavi', D, 2.6, -5, 6, 8, 2.6); r.done('ikon_yar_kurt')
    # --- buz: kar devi (yeti)
    r = Rig('yar_yeti'); b = r.part('govde', (0, 10, 0)); b.box(-6, 9, -4, 6, 22, 5, W); b.box(-4, 10, -4.6, 4, 18, -3.8, 'buztas'); b.box(-7, 18, -4.4, 7, 24, 6, W); [horn(b, x, 22, 3, k, (D, G, 'buzisik'), 2) for x, k in ((-4, -1), (0, 0), (4, 1))]
    h = r.part('kafa', (0, 21, -3)); h.box(-4, 20, -9, 4, 28, -1, W); h.box(-3, 20.6, -9.6, 3, 25.6, -8.8, 'buztas'); [h.cube(k * 1.6, 24, -9.8, 1.4, 1.2, .6, 'buzisik', glow=15) for k in (1, -1)]; h.box(-2, 21, -9.9, 2, 22.2, -9.2, 'siyah'); [h.box(k * 1, 21.4, -10.1, k * 1.8, 23, -9.5, G) for k in (1, -1)]; [h.box(k * 4, 25, -6.4, k * 7, 27, -4.4, D) or h.box(k * 6, 26, -6.2, k * 7.6, 31, -4.6, G, glow=6) for k in (1, -1)]
    for k, n in ((1, 'sag'), (-1, 'sol')):
        a = r.part('kol' + n, (k * 7.4, 21, 0)); a.box(k * 6.4, 10, -3, k * 11.6, 23, 3, W); a.box(k * 6, 4.4, -3.6, k * 12, 11, 3.6, 'gokmavi'); [a.box(k * 7, 2.4, z - .7, k * 11, 4.6, z + .7, G, glow=6) for z in (-2.4, 0, 2.4)]
        l = r.part('bacak' + n, (k * 3.2, 9, 0)); l.box(k * .6, 2, -3, k * 6, 10, 3, W); l.box(k * .4, 0, -4.4, k * 6.4, 2.8, 3.4, 'gokmavi')
    r.done('ikon_yar_yeti')
    # --- toprak: tas bocegi
    r = Rig('yar_bocek'); T, Y, K, C = 'b_yosuntas', 'b_yosun', 'b_kabuk', 'b_yosuncatlak'
    b = r.part('govde', (0, 5, 0)); b.box(-5, 3, -6, 5, 7, 7, K); rk(b, -6, 5.4, -5, 6, 11, 8, T, C); b.box(-5, 10.4, -4, 5, 13, 6.6, T); b.box(-4, 12.6, -2.4, 3, 14, 5, Y); b.box(-.7, 6, -5.6, .7, 13.6, 8.6, K); b.box(-3, 14, 0, -1.8, 16.4, 1.2, 'krem'); b.box(-4.2, 16, -1.2, -.6, 17.6, 2.4, 'b_mantar'); b.cube(2, 14.6, 3.4, 1.6, 1.6, 1.6, 'b_cicek')
    h = r.part('kafa', (0, 5.4, -6)); h.box(-3.4, 3.4, -10, 3.4, 8, -5.6, K); [h.cube(k * 2.4, 6.6, -10.2, 1.5, 1.5, .8, 'yesilisik', glow=15) for k in (1, -1)]; h.box(-1, 7, -13, 1, 9, -8, T); h.box(-.8, 8.6, -15.4, .8, 13.6, -12.6, 'kemik'); [h.box(k * 1.4, 3, -13, k * 2.8, 4.6, -9.6, 'kemik') for k in (1, -1)]
    for k, n in ((1, 'sag'), (-1, 'sol')):
        l = r.part('ayak' + n, (k * 5, 5, 0))
        for z in (-4, .8, 5.4): l.box(k * 4.6, 4.2, z - .9, k * 8.6, 6, z + .9, K); l.box(k * 7.6, 0, z - .8, k * 9.2, 5.6, z + .8, T)
    r.done('ikon_yar_bocek')
    # --- toprak: mantar adam
    r = Rig('yar_mantar'); b = r.part('govde', (0, 8, 0)); b.box(-3.8, 6.4, -3, 3.8, 16, 3, 'krem'); b.box(-4.2, 6, -3.4, 4.2, 8.6, 3.4, Y); b.box(-4.4, 12, -3.4, -1, 14, 3.4, 'b_kok', rot=('z', 22.5, (-2, 13, 0)))
    h = r.part('kafa', (0, 16, 0)); h.box(-3.4, 15.6, -3.4, 3.4, 20.6, 3.4, 'krem'); [h.cube(k * 1.6, 18.2, -3.6, 1.3, 1.7, .6, 'yesilisik', glow=15) for k in (1, -1)]; h.box(-1.2, 16.4, -3.7, 1.2, 17.1, -3.2, 'siyah'); h.box(-8, 20, -8, 8, 23.4, 8, 'b_mantar'); h.box(-6.4, 23, -6.4, 6.4, 26, 6.4, 'b_mantar'); h.box(-3.6, 25.6, -3.6, 3.6, 28, 3.6, 'b_mantar'); h.box(-7, 19.2, -7, 7, 20.2, 7, 'krem')
    for x, y, z, w in ((-4, 26, -3, 3), (4, 26, 2, 3.4), (0, 28, 0, 2.6)): h.cube(x, y, z, w, .8, w, 'beyaz')
    for x, y, z in ((-8, 21.6, -3), (8, 21.8, 2)): h.cube(x, y, z, .7, 2.2, 3, 'beyaz')
    for x, z in ((-3, -8), (4, -8), (1, 8)): h.cube(x, 21.8, z, 3, 2, .7, 'beyaz')
    for k, n in ((1, 'sag'), (-1, 'sol')):
        a = r.part('kol' + n, (k * 4.4, 14.4, 0)); a.box(k * 3.8, 6, -1.3, k * 6.4, 15.4, 1.3, 'krem'); a.box(k * 3.5, 4.6, -1.7, k * 6.7, 7.4, 1.7, 'b_kok')
        if k > 0: a.box(4.4, 5, -11, 5.8, 6.6, 5, 'b_kabuk'); a.box(3.4, 3.6, -14.4, 6.8, 8, -10.4, T); a.box(4.4, 8, -13, 5.8, 9.4, -11.6, Y)
        l = r.part('bacak' + n, (k * 2, 7, 0)); l.box(k * .5, 0, -1.6, k * 3.6, 7.4, 1.6, 'krem'); l.box(k * .3, 0, -2.6, k * 4, 1.8, 2, 'b_kok')
    r.done('ikon_yar_mantar')
    # --- firtina: gok vatozu
    r = Rig('yar_vatoz'); T, S, P = 'b_firtinatas', 'b_simsekisik', 'b_pirinc'
    b = r.part('govde', (0, 8, 0)); b.box(-3.6, 6.6, -8, 3.6, 10, 6, T); b.box(-2.6, 9.6, -5, 2.6, 11, 4, 'b_bulut'); b.box(-.6, 10.8, -4, .6, 11.8, 4, S, glow=15); b.box(-2.6, 6.2, -6, 2.6, 6.8, 4, 'b_bulutacik'); [b.cube(k * 3.4, 8.8, -7, .8, 1.3, 1.6, S, glow=15) for k in (1, -1)]; [b.box(k * 2, 7.4, -11.4, k * 3.6, 9, -7.6, P) for k in (1, -1)]
    for k, n in ((1, 'sag'), (-1, 'sol')):
        w = r.part('kanat' + n, (k * 3.4, 8.4, 0)); w.box(k * 3.2, 7.4, -7, k * 9, 9.4, 5, T); w.box(k * 9, 7.6, -5.4, k * 14.6, 9, 3, 'b_bulut'); w.box(k * 14.4, 7.8, -3.4, k * 19, 8.8, .6, 'b_bulutacik'); w.box(k * 4, 9.2, -1.4, k * 17, 9.8, -.4, S, glow=15); w.box(k * 8, 9, -4.4, k * 9, 9.8, 3, S, glow=15)
    q = r.part('kuyruk', (0, 8.2, 6)); q.box(-1.2, 7.4, 5.6, 1.2, 9.2, 12, T); q.box(-.7, 7.8, 11.6, .7, 8.8, 19, 'b_bulut'); q.box(-1.8, 7.6, 18.4, 1.8, 9, 21.4, S, glow=15)
    r.done('ikon_yar_vatoz')
    # --- firtina: simsek kocu
    r = Rig('yar_koc'); b = r.part('govde', (0, 9, 0)); b.box(-5, 7.4, -7, 5, 16.4, 8, 'b_bulut'); b.box(-5.8, 9, -6, 5.8, 15.4, 0, 'b_bulutacik'); b.box(-5.6, 8.6, 1, 5.6, 15.6, 7, 'b_bulutacik'); b.box(-3.6, 15.8, -5, 3.6, 17.8, 6, 'b_bulutacik'); [b.cube(x, 17.8, z, 2, 1.6, 2, S, glow=15) for x, z in ((0, -3), (-1.4, 1), (1, 4.4))]
    h = r.part('kafa', (0, 14, -7)); h.box(-3, 11, -14, 3, 18, -7, T); h.box(-2.2, 10, -16.6, 2.2, 14, -13, T); [h.cube(k * 3, 15.6, -12, .6, 1.4, 1.6, S, glow=15) for k in (1, -1)]
    for k in (1, -1): h.box(k * 2.6, 16, -11.6, k * 7, 19, -8.4, P); h.box(k * 6, 11, -11.8, k * 9, 19, -8.2, P); h.box(k * 6.2, 9.6, -15, k * 8.8, 12.4, -10, P); h.box(k * 6.6, 10, -17.4, k * 8.4, 13.4, -14.6, S, glow=15)
    q = r.part('kuyruk', (0, 14, 8)); q.box(-1.2, 11, 7.6, 1.2, 15, 10.6, 'b_bulutacik')
    quad(r, 'b_bulut', T, P, 3.2, -4.6, 5.6, 8, 3); r.done('ikon_yar_koc')

def anahtarlik():
    """Menu ikonlari: element taslari."""
    for n, a, c in (('ates', 'b_lavtas', 'lav'), ('buz', 'b_buztas', 'buzisik'), ('toprak', 'b_yosuntas', 'yesilisik'), ('firtina', 'b_firtinatas', 'b_simsekisik')):
        s = Shape(); s.cube(0, 8, 0, 9, 9, 3, a, rot=('z', 45, (0, 8, 0))); s.cube(0, 8, 0, 5.6, 5.6, 4, c, rot=('z', 45, (0, 8, 0)), glow=15); [s.cube(x, y, 0, 2.4, 2.4, 3.6, 'b_pirinc') for x, y in ((6.6, 8), (-6.6, 8), (0, 14.6), (0, 1.4))]; model('ikon_element_' + n, s)

def all():
    materials(); lav(); buz(); kok(); firtina(); creatures(); anahtarlik()
