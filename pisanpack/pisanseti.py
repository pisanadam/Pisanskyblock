"""Pisan seti: zirh (3B kask + giyilen doku), kilic, yay, balta, kurek, capa ve Sonsuz Pisan Kazma."""
from lib import *
import lib
from esyalar import handle, pick, sword

BOW = {}   # yay cekilme modelleri: build.py esya tanimina koyar
H, G, M, E, C = 'koyucelik', 'pembe', 'mor', 'ametist', 'ametistisik'

def tools():
    pick('pisan_sonsuz', 'netherite_pickaxe', 'siyah', 'altin', 'altin', 'elmas', 'ametistisik', 'ametistisik')
    sword('pisan_kilic', 'netherite_sword', H, G, M, E, C, C, 1.2, True)

    gerecler('pisan', 'netherite', H, G, M, E, C, C)

def gerecler(id, base, H, G, M, E, C, K):
    """Balta, kurek, capa. H sap, G tutamak, M metal, E agiz, C isikli cekirdek, K diken (None: yok)."""
    def shards(s, pts):
        for x, y, h, a in pts if K else (): s.box(x - .6, y, -.6, x + .6, y + h, .6, K, rot=('z', a, (x, y, 0)), glow=6)
    s = Shape(); handle(s, H, -11, 10, 1.7, G, M); s.cube(0, 6, 0, 3.6, 5.6, 3, M); s.cube(0, 6, 0, 2.2, 2.2, 3.8, C, glow=10)     # balta
    s.box(-5, 3.4, -.9, -1.8, 8.6, .9, M); s.box(-7.4, 1.8, -.7, -4.8, 10.2, .7, E); s.box(-8.6, .6, -.45, -7.2, 11.4, .45, E); s.box(-9.3, 2.2, -.3, -8.5, 9.8, .3, C, glow=8)
    s.box(1.8, 4.4, -.9, 4.6, 7.6, .9, M); s.box(4.4, 5, -.5, 7, 7, .5, E, rot=('z', 22.5, (4.4, 6, 0))); shards(s, [(-2.8, 8.4, 3, 22.5), (2.4, 7.6, 2.6, -22.5)])
    s.box(-.6, 10, -.5, .6, 12.6, .5, E); model(id + '_balta', s, base + '_axe', 'tool')

    s = Shape(); handle(s, H, -11, 3, 1.7, G, M); s.cube(0, 3.6, 0, 3.6, 2.6, 2.8, M); s.cube(0, 3.6, 0, 1.8, 1.8, 3.4, C, glow=10)   # kurek
    s.box(-3.4, 4.6, -.6, 3.4, 10.4, .6, E); s.box(-2.4, 10.4, -.5, 2.4, 12, .5, E); s.box(-1.2, 12, -.4, 1.2, 13.2, .4, E); s.box(-3.9, 4.4, -.8, -3, 9.4, .8, M); s.box(3, 4.4, -.8, 3.9, 9.4, .8, M)
    s.box(-.5, 5, -.9, .5, 10.6, .9, C, glow=10); shards(s, [(-3.4, 9, 2, 22.5), (3.4, 9, 2, -22.5)]); model(id + '_kurek', s, base + '_shovel', 'tool')

    s = Shape(); handle(s, H, -11, 9, 1.7, G, M); s.cube(0, 8.4, 0, 3.4, 3.4, 3, M); s.cube(0, 8.4, 0, 2, 2, 3.8, C, glow=10)       # capa
    s.box(-6.4, 7.6, -.9, -1.6, 9.8, .9, M); s.box(-9.4, 5.4, -.7, -5.8, 9.4, .7, E, rot=('z', 22.5, (-6, 8.6, 0))); s.box(-10.4, 3.4, -.4, -7.6, 6, .4, E, rot=('z', 22.5, (-6, 8.6, 0)))
    s.box(1.6, 7.8, -.7, 3.8, 9.2, .7, M); shards(s, [(-3.6, 9.6, 2.6, 22.5), (2.8, 9, 2, -22.5), (0, 10, 2.6, 0)]); model(id + '_capa', s, base + '_hoe', 'tool')

def kasa():
    """Kasa odulu balta, kurek ve capalar: renkleri esyalar.tools() icindeki kilic ve kazmalarla ayni. Numaralar kaymasin diye en sona eklenir."""
    gerecler('usta', 'diamond', 'koyukahve', 'mavi', 'celik', 'elmas', 'enerji', None)
    gerecler('efsane', 'diamond', 'koyukirmizi', 'altin2', 'altin', 'demir', 'ates', None)
    gerecler('kozmik', 'netherite', 'siyah', 'pembe', 'lacivert', 'acikametist', 'kozmik', 'kozmik')

def bow(d):
    """d: kirisin cekilme miktari (piksel). Yay -x'e bakar, kiris +x tarafinda."""
    s = Shape(); s.box(-3.4, -2.6, -.9, -1.6, 2.6, .9, H)
    for i in range(3): s.cube(-2.5, -1.7 + i * 1.7, 0, 2.3, .8, 2.3, G)
    b = min(1.6, d * .22)                                       # gerilince kollar biraz bukulur
    for k in (1, -1):
        def B(x1, y1, z, x2, y2, m, **kw): s.box(x1, k * y1, -z, x2, k * y2, z, m, **kw)
        B(-4, 2.4, 1, -1.4, 4.2, M); B(-3.4 + b * .2, 4, .8, -1 + b * .2, 7, E); B(-2.4 + b * .5, 6.8, .7, .2 + b * .5, 9, M); B(-.8 + b, 8.8, .6, 1.6 + b, 10.6, E); B(.9 + b, 10.2, .5, 2.4 + b, 11.8, M)
        B(-4.3 + b * .2, 4.4, .4, -3.3 + b * .2, 6.6, C, glow=10); s.box(-5.6, k * 3, -.5, -3.8, k * 4.2, .5, C, rot=('z', -22.5 * k, (-3.8, k * 3.4, 0)), glow=8)
        n = 10; x0 = 1.7 + b
        for i in range(n):
            y1, y2 = 10.6 * i / n, 10.6 * (i + 1) / n; x = x0 + (d - b) * (1 - (i + .5) / n) if d else x0
            s.box(x - .22, k * y1, -.22, x + .22, k * y2, .22, 'acikametist', glow=8)
    s.cube(-3.6, 0, 0, 1.2, 1.6, 1.6, C, glow=10)
    if d:
        x = 1.7 + d; s.box(x - 13.5, -.3, -.3, x, .3, .3, 'kahve'); s.box(x - 15.4, -.8, -.8, x - 13.5, .8, .8, E); s.box(x - 16.6, -.4, -.4, x - 15.4, .4, .4, C, glow=10)
        s.box(x - 2.6, -1, -.15, x - .2, 1, .15, G); s.box(x - 2.6, -.15, -1, x - .2, .15, 1, G)
    return s

def bows():
    disp = {'thirdperson_righthand': T((-80, 260, -85), (-1, -2, 2.5), .9), 'thirdperson_lefthand': T((-80, -280, -5), (-1, -2, 2.5), .9),
            'firstperson_righthand': T((0, -90, -20), (1.13, 3.2, 1.13), .62), 'firstperson_lefthand': T((0, 90, 20), (1.13, 3.2, 1.13), .62),
            'ground': T((0, 0, 0), (0, 2, 0), .5), 'gui': T((0, 0, -45), (0, 0, 0), .74), 'fixed': T((0, 180, 45), (0, 0, 0), .8)}
    dump(bow(0), (0, 0, 0), 1, disp, 'pisan_yay'); MODELS.append(('pisan_yay', 'bow')); SCALE['pisan_yay'] = 1
    for i, d in enumerate((2.5, 5.5, 8)): dump(bow(d), (0, 0, 0), 1, disp, 'pisan_yay_%d' % i)
    m = lambda n: {'type': 'minecraft:model', 'model': 'pisan:item/' + n}
    BOW['pisan_yay'] = {'type': 'minecraft:condition', 'property': 'minecraft:using_item', 'on_false': m('pisan_yay'), 'on_true': {'type': 'minecraft:range_dispatch', 'property': 'minecraft:use_duration', 'scale': .05,
                        'entries': [{'threshold': .65, 'model': m('pisan_yay_1')}, {'threshold': .9, 'model': m('pisan_yay_2')}], 'fallback': m('pisan_yay_0')}}

def armor():
    s = Shape(); o, i = 5.4, 4.6                                                              # kask: kafa x,z -4..4 y 0..8
    s.box(-o, 8.4, -o, o, 9.4, o, M); s.box(-o, 1.2, i, o, 8.4, o, M)
    for k in (1, -1):
        s.box(k * i, 2.2, -2.6, k * o, 8.4, i, M); s.box(k * i, .4, -o, k * o, 5.6, -2.6, M); s.box(k * 2.8, .4, -o, k * i, 4, -i, M); s.box(k * i, 5.6, -o, k * o, 8.4, -2.6, M)
        s.box(k * 5.3, 3, -1.4, k * 6.1, 6.4, 2.6, E); s.box(k * 5.6, 5, -.6, k * 7.4, 6.8, 1.4, E)                    # yan plaka ve boynuz
        s.box(k * 6.4, 6.2, -.4, k * 7.8, 10.4, 1.2, E, rot=('z', -22.5 * k, (k * 6.8, 6.4, 0))); s.box(k * 8.2, 9.8, -.2, k * 9.2, 13, .9, C, glow=10)
    s.box(-o, 6.6, -o, o, 8.4, -i, M); s.box(-.7, 3, -5.7, .7, 7, -i, E); s.box(-5.6, 6.2, -5.7, 5.6, 7, -5.2, E); s.cube(0, 8, -5.7, 2.2, 2.2, 1, C, glow=12)
    for z, h in ((-4.2, 3.4), (-1.6, 4.4), (1, 3.6), (3.4, 2.6)): s.box(-.6, 9.2, z - .9, .6, 9.2 + h, z + .9, E, rot=('x', 22.5, (0, 9.2, z)))
    for x in (-3, 3): s.box(x - .5, 9.2, -3, x + .5, 11, -2, C, glow=8)
    model('pisan_kask', s, 'netherite_helmet', 'hat')

    s = Shape(); s.box(-4.4, 0, -2.4, 4.4, 11, 2.4, M); s.box(-3.8, 5.6, -3, -.3, 10.4, -2.3, E); s.box(.3, 5.6, -3, 3.8, 10.4, -2.3, E); s.box(-2.6, 1, -2.8, 2.6, 5, -2.3, H); s.cube(0, 7.8, -3, 2.4, 2.4, 1.2, C, glow=12)      # gogusluk
    s.box(-4.6, 0, -2.7, 4.6, 1.2, 2.7, H)
    for k in (1, -1):
        s.box(k * 4.2, 4.6, -2.2, k * 8.2, 11, 2.2, M); s.box(k * 4, 9.6, -2.8, k * 9, 12, 2.8, E); s.box(k * 6, 11.8, -.7, k * 7.4, 15, .7, C, rot=('z', -22.5 * k, (k * 6.6, 11.8, 0)), glow=8); s.box(k * 8, 11.4, -.5, k * 9, 13.4, .5, C, rot=('z', -45 * k, (k * 8.4, 11.4, 0)), glow=8)
    model('pisan_gogusluk', s, 'netherite_chestplate')

    s = Shape(); s.box(-4.4, 8.6, -2.4, 4.4, 12, 2.4, M); s.box(-4.6, 10, -2.7, 4.6, 11.4, 2.7, E); s.cube(0, 10.7, -2.8, 2, 2, .8, C, glow=12)                                                                                  # pantolon
    for k in (1, -1): s.box(k * .2, 0, -2.2, k * 4.2, 8.6, 2.2, M); s.box(k * .8, 2.4, -2.8, k * 3.6, 5.6, -2.1, E); s.box(k * 4, 4, -1.4, k * 4.8, 8.4, 1.4, E); s.box(k * 1.7, 3.2, -3, k * 2.7, 4.8, -2.7, C, glow=10)
    model('pisan_pantolon', s, 'netherite_leggings')

    s = Shape()                                                                                                                                                                                                                  # bot
    for k in (1, -1): s.box(k * .6, 1, -2.2, k * 5, 8, 2.2, M); s.box(k * .4, 0, -4.6, k * 5.2, 3, 2.4, M); s.box(k * .4, 0, -4.8, k * 5.2, 1, 2.6, H); s.box(k * .4, 6.8, -2.5, k * 5.2, 8.2, 2.5, E); s.box(k * 2.2, 3, -4, k * 3.4, 4, -1.8, C, glow=10); s.box(k * 5, 3.6, 0, k * 6, 7.6, 1.6, C, rot=('z', -22.5 * k, (k * 5, 3.6, 0)), glow=8)
    model('pisan_bot', s, 'netherite_boots')

# ================================================================ giyilen zirh dokusu (64x32 duzeni, 4 kat cozunurluk)
Z = 4
PAL = {'k': '#1d1030', 'd': '#3a1c63', 'm': '#5b2f96', 'l': '#7f4cc4', 'e': '#a24be0', 'a': '#d59bff', 'w': '#f6dcff', 'g': '#ff9be8'}
def worn():
    def plate(im, x, y, w, h, seed):
        """Koyu cerceveli, isik alan mor plaka."""
        p = im.load(); r = rnd(seed); X, Y, W, Hh = (int(v * Z) for v in (x, y, w, h))
        for j in range(Hh):
            for i in range(W):
                c = hx(PAL['m']); f = .16 if j < 2 or i < 1 else -.3 if j >= Hh - 2 or i >= W - 1 else [-.08, -.03, 0, 0, .04][int(r.random() * 5)] + (.1 if (i + j) % 17 in (0, 1) else 0) - j / Hh * .22
                p[X + i, Y + j] = (*shade(c, f), 255)
    def fill(im, x, y, w, h, c):
        for j in range(int(h * Z)):
            for i in range(int(w * Z)): im.putpixel((int(x * Z) + i, int(y * Z) + j), (*hx(PAL[c]), 255))
    def gem(im, cx, cy, r):
        X, Y, R = cx * Z, cy * Z, r * Z
        for j in range(int(-R), int(R) + 1):
            for i in range(int(-R), int(R) + 1):
                d = abs(i) + abs(j)
                if d <= R: im.putpixel((int(X + i), int(Y + j)), (*hx(PAL['k' if d > R - 1 else 'w' if i + j < -R * .5 else 'a' if j < 0 else 'e']), 255))
    def box(im, u, v, w, h, d, y1, y2, seed, top=False):
        """Kutunun dort yani, y1..y2 arasi (piksel)."""
        for n, (x, ww) in enumerate(((u, d), (u + d, w), (u + d + w, d), (u + 2 * d + w, w))): plate(im, x, v + d + y1, ww, y2 - y1, seed + str(n))
        if top: plate(im, u + d, v, w, d, seed + 't')
    a = Image.new('RGBA', (64 * Z, 32 * Z)); b = Image.new('RGBA', (64 * Z, 32 * Z))
    box(a, 0, 0, 8, 8, 8, 0, 8, 'kask', True); fill(a, 9.5, 11.5, 5, 1.5, 'k'); fill(a, 8, 10, 8, .75, 'e'); gem(a, 12, 9.5, 1.2)                                   # kask (3B modeli olmayan surumlerde)
    box(a, 16, 16, 8, 12, 4, 0, 11, 'govde', True)                                                                                                                   # gogus: on 20..28,20..32
    for x in (20.5, 24.5): fill(a, x, 21, 3, 4, 'l'); fill(a, x, 21, 3, .5, 'a'); fill(a, x, 24.5, 3, .5, 'd')
    for y in (26, 27.5, 29): fill(a, 21.5, y, 5, .5, 'd'); fill(a, 21.5, y + .5, 5, .25, 'e')
    fill(a, 20, 30, 8, 1, 'k'); gem(a, 24, 23.5, 1.75)
    fill(a, 35.5, 20.5, 1, 9, 'e'); fill(a, 35.75, 20.5, .5, 9, 'a')                                                                                                 # sirt cizgisi (32..40)
    for i in range(3): fill(a, 33 + i * .75, 21.5 + i * 2, 2 - i * .25, .5, 'e'); fill(a, 37 , 21.5 + i * 2, 2 - i * .25, .5, 'e')
    box(a, 40, 16, 4, 12, 4, 0, 5, 'omuz', True); box(a, 40, 16, 4, 12, 4, 7, 11, 'kol')
    for x in range(40, 56, 4): fill(a, x, 24, 4, .5, 'a'); fill(a, x, 24.5, 4, .5, 'e'); fill(a, x, 27, 4, .5, 'e'); fill(a, x, 20, 4, .5, 'a')
    gem(a, 42, 22, 1.1); gem(a, 50, 22, 1.1); gem(a, 46, 22, 1.1); gem(a, 54, 22, 1.1); gem(a, 46, 18, 1.4)
    box(a, 0, 16, 4, 12, 4, 6.5, 12, 'bot')
    plate(a, 8, 16, 4, 4, 'taban')
    for x in range(0, 16, 4): fill(a, x, 26.5, 4, .5, 'a'); fill(a, x, 27, 4, .5, 'e'); fill(a, x, 31, 4, 1, 'k')
    gem(a, 6, 29, 1); gem(a, 2, 28.8, .8); gem(a, 10, 28.8, .8)
    box(b, 16, 16, 8, 12, 4, 7, 12, 'kemer')
    for x, w in ((16, 4), (20, 8), (28, 4), (32, 8)): fill(b, x, 28, w, 1.5, 'd'); fill(b, x, 28, w, .25, 'e'); fill(b, x, 29.25, w, .25, 'e')
    gem(b, 24, 28.75, 1.2)
    box(b, 0, 16, 4, 12, 4, 0, 9, 'bacak', True)
    fill(b, 4.5, 23, 3, 3, 'l'); fill(b, 4.5, 23, 3, .5, 'a'); gem(b, 6, 24.7, 1)                                                                                    # diz
    for x in (2, 10): fill(b, x - .25, 20.5, .5, 8, 'e')
    for n, im in (('humanoid', a), ('humanoid_leggings', b)): im.save(path('pisan/textures/entity/equipment/%s/pisan.png' % n), optimize=True)
    eq = {'layers': {'humanoid': [{'texture': 'pisan:pisan'}], 'humanoid_leggings': [{'texture': 'pisan:pisan'}]}}
    put_json('pisan/equipment/pisan.json', eq); put_json('pisan/models/equipment/pisan.json', eq)       # 1.21.4+ / 1.21.2-3

def toplar():
    """At Tasima Topu: eyer derisi kure, altin kusak, onunde at nali. Dolu olunca nal altinlasir, ici parlar, ustunde at kulaklari ve yele cikar."""
    mat('eyer', '#9a5a2c', 'noise'); mat('koyueyer', '#5a3118', 'noise'); mat('yele', '#2a1a14', 'cloth')
    for dolu in (False, True):
        s = Shape(); ust, alt = ('eyer', 'koyueyer'); nal, ic = ('altin', 'enerji') if dolu else ('demir', 'siyah')
        for w, h, d in ((12, 5, 5), (5, 12, 5), (5, 5, 12), (11, 8.4, 5), (11, 5, 8.4), (8.4, 11, 5), (5, 11, 8.4), (8.4, 5, 11), (5, 8.4, 11), (9.6, 7.6, 7.6), (7.6, 9.6, 7.6), (7.6, 7.6, 9.6)):
            s.box(-w / 2, 0, -d / 2, w / 2, h / 2, d / 2, ust, skip=('down',)); s.box(-w / 2, -h / 2, -d / 2, w / 2, 0, d / 2, alt, skip=('up',))
        for w, d in ((12.7, 5.6), (5.6, 12.7), (11.7, 9), (9, 11.7), (10.3, 10.3)): s.box(-w / 2, -.9, -d / 2, w / 2, .9, d / 2, 'altin2')                     # kusak
        s.box(-3, -3.4, -6.6, 3, 3.4, -5.2, 'koyueyer'); s.box(-2.4, -2.9, -6.8, 2.4, 2.9, -6.2, ic, glow=14 if dolu else 0)                                 # nalin ici
        for k in (1, -1):
            s.box(k * 2.3, -2, -7.5, k * 4, 2.1, -6.3, nal); s.box(k * 1.5, -4.1, -7.5, k * 3.3, -2, -6.3, nal); s.box(k * 1.4, 2.1, -7.5, k * 3.4, 3.5, -6.3, nal)   # nal kollari
            for x, y in ((2.8, -1.4), (2.8, .7), (2, -3.2), (2, 2.4)): s.box(k * x, y, -7.7, k * (x + .7), y + .7, -7.3, 'siyah')                            # civiler
        s.box(-1.4, 2.8, -7.5, 1.4, 4.4, -6.3, nal)
        for k in (1, -1): s.box(k * 6, -1.6, -1.6, k * 6.9, 1.6, 1.6, 'altin')                                                                               # yan tokalar
        if dolu:
            for k in (1, -1): s.box(k * 1.5, 4.6, -3, k * 3.9, 8.6, -1.4, 'eyer', rot=('z', -22.5 * k, (k * 2.7, 5, 0))); s.box(k * 2, 5, -3.3, k * 3.4, 7.8, -2.9, 'pembe', rot=('z', -22.5 * k, (k * 2.7, 5, 0)))
            for z, h in ((-3.6, 7), (-1.6, 8.4), (.4, 8), (2.4, 7.2), (4.2, 6.2)): s.box(-.9, 2, z - 1.1, .9, h, z + 1, 'yele')
            s.box(-.8, 5, -5.2, .8, 6.6, -4.2, 'yele')
        else: s.box(-1.2, 5.6, -1.2, 1.2, 6.9, 1.2, 'altin')                                                                                                 # bos: tepe dugmesi
        model('at_topu_dolu' if dolu else 'at_topu', s, 'heart_of_the_sea', center=(0, 0, 0), disp={'firstperson_righthand': T((0, 170, 0), (-1.5, 4.2, 0), .34), 'firstperson_lefthand': T((0, 190, 0), (-1.5, 4.2, 0), .34)})

def all(): tools(); bows(); armor(); worn(); kasa(); toplar()
