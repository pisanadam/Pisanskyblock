"""Malzemeler, aletler, sapkalar, kanatlar, evcil hayvanlar."""
from lib import *

def materials():
    for n, c, k in [('altin', '#f2b92c', 'metal'), ('altin2', '#c9861a', 'metal'), ('demir', '#c9ced6', 'metal'), ('celik', '#7d8694', 'metal'), ('koyucelik', '#3f4652', 'metal'),
                    ('siyah', '#23232b', 'noise'), ('gri', '#6b6f78', 'noise'), ('beyaz', '#f1f1f4', 'noise'), ('krem', '#ead9b5', 'noise'),
                    ('kirmizi', '#c62f33', 'cloth'), ('koyukirmizi', '#7e1a22', 'cloth'), ('mavi', '#2f62c9', 'cloth'), ('lacivert', '#1d2b5c', 'cloth'), ('mor', '#6b34a8', 'cloth'),
                    ('yesil', '#3c8f3f', 'cloth'), ('pembe', '#f19ac0', 'cloth'), ('turuncu', '#ee7d25', 'noise'), ('sari', '#f5cf3a', 'noise'), ('kahve', '#7a4c2a', 'wood'), ('koyukahve', '#4c2d1a', 'wood'),
                    ('mese', '#b18a53', 'wood'), ('hasir', '#d9b56b', 'cloth'), ('deri', '#8a5a34', 'noise'), ('yaprak', '#3f8f36', 'leaf'), ('toprak', '#5d4030', 'noise'), ('kiremit', '#b5603c', 'noise'),
                    ('kurk', '#f7f7fa', 'cloth'), ('kemik', '#e6dfc8', 'noise'), ('tilki', '#e07a2c', 'cloth'), ('gokmavi', '#6fc4ee', 'noise'), ('tas', '#8b8d92', 'stone'), ('koyutas', '#3b3a44', 'stone'),
                    ('ametist', '#a24be0', 'gem'), ('acikametist', '#d59bff', 'gem'), ('elmas', '#4fe3dc', 'gem'), ('yakut', '#e0304a', 'gem'), ('zumrut', '#2fcf62', 'gem'), ('safir', '#3d7bff', 'gem'),
                    ('ejderpul', '#8c1f2b', 'scale'), ('ejderkarin', '#e2b36a', 'scale'), ('ejderzar', '#c93f3a', 'cloth'), ('yesilpul', '#3b9a55', 'scale'), ('yesilzar', '#8fdc7a', 'cloth'),
                    ('tuy', '#f6f7fb', 'feather'), ('tuyuc', '#cfd8ea', 'feather'), ('penguen', '#27303f', 'cloth'), ('buz', '#a8dcf7', 'gem'), ('buztas', '#6f9fc4', 'stone')]: mat(n, c, k)
    mat('lav', '#d8400f', 'glow', '#ffd34a'); mat('ates', '#ff6a12', 'glow', '#ffe36b'); mat('enerji', '#2bd9ff', 'glow', '#e8fdff'); mat('ametistisik', '#8d2fe6', 'glow', '#f2b8ff')
    mat('kozmik', '#2a0f57', 'glow', '#d23bff'); mat('nur', '#ffdf6b', 'glow', '#fffbe0'); mat('buzisik', '#4fb4ff', 'glow', '#effbff'); mat('hayalet', '#cfe9ff', 'glow', '#ffffff')
    mat('devre', '#1d3b33', 'circuit', '#37e0a0'); mat('yesilisik', '#28d466', 'glow', '#d9ffe0')

# ================================================================ aletler (dik durur, merkez 0,0,0)
def handle(s, m, y1, y2, w=1.6, grip=None, band=None):
    s.cube(0, (y1 + y2) / 2, 0, w, y2 - y1, w, m)
    if grip:
        for i in range(4): s.cube(0, y1 + 2 + i * 1.7, 0, w + .5, .8, w + .5, grip)
    if band: s.cube(0, y1, 0, w + 1, 1.4, w + 1, band); s.cube(0, y2 - .6, 0, w + .9, 1.2, w + .9, band)

def pick(name, base, hand, grip, metal, edge, core, spikes):
    s = Shape(); handle(s, hand, -11, 8, 1.7, grip, metal)
    s.cube(0, 7.2, 0, 4, 4, 3.4, metal); s.cube(0, 7.2, 0, 2.6, 2.6, 4.2, core, glow=10)
    half = Shape()
    half.box(1.8, 5.9, -1.1, 6, 8.7, 1.1, metal); half.box(5.4, 5, -.9, 8.4, 8, .9, metal, rot=('z', -22.5, (5.4, 7, 0)))
    half.box(7.8, 2.6, -.7, 10.2, 6.3, .7, edge, rot=('z', -22.5, (8, 6, 0))); half.box(9.6, .6, -.45, 11, 3.4, .45, edge, rot=('z', -22.5, (9.4, 4, 0)))
    half.box(2.2, 8.6, -.7, 5.6, 9.4, .7, edge)
    s.add(half); s.add(half.mirror())
    s.box(-1.1, 9, -.9, 1.1, 11, .9, edge); s.box(-.6, 11, -.5, .6, 12.4, .5, edge)
    if spikes:
        for x, h, a in ((3.4, 3, -22.5), (-3.4, 3.4, 22.5), (6.2, 2, -22.5), (-6.2, 2.2, 22.5)):
            s.box(x - .6, 8.6, -.6, x + .6, 8.6 + h, .6, spikes, rot=('z', a, (x, 8.6, 0)), glow=6)
    model(name, s, base, 'tool')

def sword(name, base, hand, grip, guard, blade, core, gem, wide=1.0, teeth=False):
    s = Shape(); handle(s, hand, -11, -5.4, 1.5, grip); s.cube(0, -11.6, 0, 2.6, 2.2, 2.6, guard); s.cube(0, -11.6, 0, 1.4, 1.4, 3.1, gem, glow=8)
    s.cube(0, -4.7, 0, 4, 1.8, 2.6, guard); s.cube(0, -4.7, 0, 1.7, 1.7, 3.2, gem, glow=8)
    g = Shape(); g.box(1.6, -5.4, -.9, 5, -4, .9, guard); g.box(4.4, -5.2, -.8, 6.6, -3.8, .8, guard, rot=('z', 45, (4.6, -4.6, 0))); s.add(g); s.add(g.mirror())
    w = 1.7 * wide
    s.box(-w, -3.8, -.45, w, 9, .45, blade); s.box(-w * .72, 9, -.42, w * .72, 11, .42, blade); s.box(-w * .4, 11, -.38, w * .4, 12.8, .38, blade)
    s.box(-.5, -3.6, -.7, .5, 8.6, .7, core, glow=12)
    if teeth:
        for i in range(4):
            y = -1.5 + i * 2.9
            for k in (1, -1): s.box(k * w, y, -.35, k * (w + 1.5), y + 1.2, .35, blade, rot=('z', 22.5 * k, (k * w, y, 0)))
    model(name, s, base, 'tool')

def tools():
    pick('pisan_kazma', 'netherite_pickaxe', 'koyucelik', 'pembe', 'mor', 'ametist', 'ametistisik', 'ametistisik')
    pick('usta_kazma', 'diamond_pickaxe', 'koyukahve', 'mavi', 'celik', 'elmas', 'enerji', None)
    pick('efsane_kazma', 'diamond_pickaxe', 'koyukirmizi', 'altin2', 'altin', 'demir', 'ates', None)
    pick('kozmik_kazma', 'netherite_pickaxe', 'siyah', 'pembe', 'lacivert', 'acikametist', 'kozmik', 'kozmik')
    sword('usta_kilic', 'diamond_sword', 'koyukahve', 'mavi', 'celik', 'elmas', 'enerji', 'enerji')
    sword('efsane_kilic', 'diamond_sword', 'koyukirmizi', 'altin2', 'altin', 'demir', 'ates', 'yakut', 1.25)
    sword('kozmik_kilic', 'netherite_sword', 'siyah', 'pembe', 'lacivert', 'acikametist', 'kozmik', 'kozmik', 1.2, True)

# ================================================================ sapkalar (kafa: x,z -4..4, y 0..8, on -Z)
def ring(s, r, y1, y2, t, m, glow=0):
    """Kare halka."""
    s.box(-r, y1, -r, r, y2, -r + t, m, glow=glow); s.box(-r, y1, r - t, r, y2, r, m, glow=glow)
    s.box(-r, y1, -r + t, -r + t, y2, r - t, m, glow=glow); s.box(r - t, y1, -r + t, r, y2, r - t, m, glow=glow)

HATS = []
def hat(id, s): model('sapka_' + id, s, 'paper', 'hat'); HATS.append(id)

def hats():
    s = Shape(); ring(s, 4.8, 6.6, 8.6, .8, 'altin'); ring(s, 5, 6.3, 6.9, 1, 'altin2')
    for x, z in ((0, -4.5), (0, 4.5), (-4.5, 0), (4.5, 0)): s.cube(x, 9.9, z, 1.5 if x == 0 else .8, 3.2, 1.5 if z == 0 else .8, 'altin'); s.cube(x, 11.8, z, 1, 1, 1, 'yakut', glow=5)
    for x in (-4.4, 4.4):
        for z in (-4.4, 4.4): s.cube(x, 9.5, z, .9, 2.2, .9, 'altin'); s.cube(x, 10.9, z, .8, .8, .8, 'safir', glow=5)
    s.cube(0, 7.6, -4.9, 1.6, 1.4, .5, 'yakut', glow=5); s.cube(-2.6, 7.6, -4.9, 1, 1, .4, 'zumrut', glow=4); s.cube(2.6, 7.6, -4.9, 1, 1, .4, 'zumrut', glow=4)
    s.box(-4, 6.8, -4, 4, 8, 4, 'koyukirmizi'); hat('tac', s)

    s = Shape(); s.box(-6.3, 7.6, -6.3, 6.3, 8.4, 6.3, 'siyah'); s.box(-4.2, 8.4, -4.2, 4.2, 15, 4.2, 'siyah'); s.box(-4.4, 8.4, -4.4, 4.4, 10, 4.4, 'kirmizi'); s.box(-4.5, 14.4, -4.5, 4.5, 15.2, 4.5, 'siyah')
    s.cube(2.6, 9.2, -4.6, 1.8, 1.8, .4, 'altin'); hat('silindir', s)

    s = Shape(); s.box(-5, 7.6, -7.2, 5, 8.3, 7.2, 'deri'); s.box(-7.4, 7.8, -6.2, -4.8, 8.4, 6.2, 'deri', rot=('z', -22.5, (-5, 8, 0))); s.box(7.4, 7.8, -6.2, 4.8, 8.4, 6.2, 'deri', rot=('z', 22.5, (5, 8, 0)))
    s.box(-4.1, 8.3, -4.3, 4.1, 11, 4.3, 'deri'); s.box(-3.6, 11, -3.8, -.6, 12.3, 3.8, 'deri'); s.box(.6, 11, -3.8, 3.6, 12.3, 3.8, 'deri'); s.box(-4.3, 8.3, -4.5, 4.3, 9.3, 4.5, 'koyukahve'); s.cube(0, 8.9, -4.7, 1.6, 1.4, .4, 'altin'); hat('kovboy', s)

    s = Shape(); s.box(-6.6, 7.4, -6.6, 6.6, 8.1, 6.6, 'mor'); s.box(-4.2, 8.1, -4.2, 4.2, 11, 4.2, 'mor'); s.box(-4.4, 8.1, -4.4, 4.4, 9.2, 4.4, 'altin2'); s.box(-3.1, 11, -3, 3.1, 13.6, 3.1, 'mor')
    s.box(-2, 13.6, -1.6, 2, 16, 2.4, 'mor', rot=('x', 22.5, (0, 13.6, 0))); s.box(-1.1, 15.4, -.1, 1.1, 18.4, 2.1, 'mor', rot=('x', 45, (0, 15.6, 1)))
    for x, y, z in ((-2.4, 10, -4.4), (2.2, 10.2, -4.4), (0, 12.4, -3.2), (4.3, 10, 1), (-4.3, 9.9, -1)): s.cube(x, y, z, .9, .9, .5 if abs(z) > 3 else .9, 'nur', glow=12)
    hat('buyucu', s)

    s = Shape(); ring(s, 5, 6.6, 8.8, 1.2, 'kurk'); s.box(-4.2, 7.6, -4.2, 4.2, 11, 4.2, 'kirmizi'); s.box(-3.3, 11, -3.3, 3.3, 13, 3.3, 'kirmizi'); s.box(-1.4, 12.2, -2, 4, 14.2, 2, 'kirmizi', rot=('z', -22.5, (0, 13, 0)))
    s.box(3.2, 9.6, -1.2, 5.4, 13, 1.2, 'kirmizi'); s.cube(4.4, 8.7, 0, 2.8, 2.8, 2.8, 'kurk'); hat('noel', s)

    s = Shape(); s.box(-4.4, 7.4, -4.4, 4.4, 9.4, 4.4, 'siyah'); s.box(-6.4, 7.6, -5.6, 6.4, 11.6, -4.4, 'siyah'); s.box(-6.4, 7.6, 4.4, 6.4, 10.6, 5.4, 'siyah'); s.box(-3.8, 11.4, -5.6, 3.8, 12.8, -4.5, 'siyah')
    s.box(-6.6, 11.4, -5.8, -3.8, 12, -4.2, 'altin'); s.box(6.6, 11.4, -5.8, 3.8, 12, -4.2, 'altin'); s.box(-3.8, 12.6, -5.8, 3.8, 13.2, -4.3, 'altin')
    pixels('kurukafa', ['.WWWWW.', 'WWWWWWW', 'WKKWKKW', 'WKKWKKW', 'WWWKWWW', '.WWWWW.', '.WKWKW.'], {'W': '#f4f1e6', 'K': '#16161c'})
    s.box(-1.8, 8.4, -5.9, 1.8, 12, -5.65, 'siyah', faces={'north': 'kurukafa'}, skip=('south', 'east', 'west', 'up', 'down')); hat('korsan', s)

    s = Shape(); s.box(-4.9, 8.4, -1, 4.9, 9.4, 1, 'siyah')
    for k in (1, -1): s.box(k * 4.3, 4, -.8, k * 5.2, 9, .8, 'siyah'); s.box(k * 4.1, 1.8, -2.1, k * 5.6, 6, 2.1, 'koyucelik'); s.box(k * 5.6, 2.6, -1.3, k * 6, 5.2, 1.3, 'enerji', glow=13)
    s.box(-5.4, 1.6, -5, -4.8, 2.2, -1, 'siyah'); s.box(-5.4, 1.4, -5.4, -2.4, 2.2, -4.8, 'siyah'); hat('kulaklik', s)

    s = Shape(); h = Shape(); h.box(2, 7.4, -3, 4.2, 9.4, -1, 'koyukirmizi'); h.box(3, 8.8, -2.9, 4.8, 11.4, -1.1, 'kirmizi', rot=('z', -22.5, (3.6, 9, -2))); h.box(4.2, 11, -2.6, 5.4, 13.6, -1.4, 'ates', rot=('z', 22.5, (4.8, 11.4, -2)), glow=10)
    s.add(h); s.add(h.mirror()); hat('boynuz', s)

    s = Shape(); ring(s, 4.4, 10.6, 11.6, 1.2, 'nur', glow=15); hat('hale', s)

    s = Shape(); e = Shape(); e.box(1, 7.6, -.8, 3.6, 15, .6, 'beyaz', rot=('z', -22.5 / 1, (2, 8, 0))); e.box(1.6, 8.6, -1, 3, 14, -.7, 'pembe', rot=('z', -22.5, (2, 8, 0))); s.add(e)
    s.box(-3.6, 7.6, -.8, -1, 12.4, .6, 'beyaz'); s.box(-3, 8.6, -1, -1.6, 12.4, -.7, 'pembe'); s.box(-3.6, 11.6, -.8, -1, 15, .6, 'beyaz', rot=('x', -45, (-2, 12, 0))); s.box(-4.6, 7.6, -1, 4.6, 8.5, .8, 'pembe'); hat('tavsan', s)

    # ---- maskeler
    pixels('yuz_kurukafa', ['KKWWWWWWKK', 'KWWWWWWWWK', 'WWWWWWWWWW', 'WKKKWWKKKW', 'WKRKWWKRKW', 'WKKKWWKKKW', 'WWWWKKWWWW', 'KWWWWWWWWK', 'KWKWKWKWWK', 'KKWKWKWKKK'], {'W': '#e9e2cc', 'K': '#1b1a20', 'R': '#ff3322'})
    s = Shape(); s.box(-4.7, -.4, -5.2, 4.7, 8.7, 4.7, 'kemik', faces={'north': 'yuz_kurukafa'}); s.box(-3.4, -1.6, -5, 3.4, -.4, -1, 'kemik'); hat('kurukafa', s)

    pixels('yuz_tilki', ['OOOOOOOOOO', 'OOOOOOOOOO', 'OOOOOOOOOO', 'OWWOOOOWWO', 'OWKOOOOKWO', 'WWWOOOOWWW', 'WWWWWWWWWW', 'WWWWWWWWWW', 'WWWWWWWWWW', '.WWWWWWWW.'], {'O': '#e07a2c', 'W': '#fbf4ea', 'K': '#1d1512'})
    s = Shape(); s.box(-4.7, -.3, -4.9, 4.7, 8.7, 4.7, 'tilki', faces={'north': 'yuz_tilki'}); s.box(-2, 1, -8, 2, 4, -4.9, 'kurk'); s.box(-2, 3, -7.6, 2, 4.3, -4.8, 'tilki'); s.cube(0, 3.8, -8.2, 1.4, 1.2, .9, 'siyah')
    for k in (1, -1): s.box(k * 1.8, 8.6, -2, k * 4.6, 11, 0, 'tilki'); s.box(k * 2.6, 11, -1.8, k * 4.2, 12.6, -.2, 'siyah'); s.box(k * 2.4, 8.8, -2.2, k * 4, 10.6, -1.9, 'pembe')
    hat('tilki', s)

    pixels('yuz_robot', ['SSSSSSSSSS', 'SKKKKKKKKS', 'SKCCKKCCKS', 'SKCCKKCCKS', 'SKKKKKKKKS', 'SSSSSSSSSS', 'SKDKDKDKDS', 'SDKDKDKDKS', 'SSSSSSSSSS', 'SSSSSSSSSS'], {'S': '#aeb6c2', 'K': '#1a2029', 'C': '#35e6ff', 'D': '#4a5261'})
    s = Shape(); s.box(-4.7, -.3, -4.9, 4.7, 8.7, 4.7, 'demir', faces={'north': 'yuz_robot'}); s.box(-.5, 8.7, -.5, .5, 11.6, .5, 'celik'); s.cube(0, 12.2, 0, 1.6, 1.6, 1.6, 'yakut', glow=14)
    for k in (1, -1): s.box(k * 4.7, 2.6, -1.6, k * 5.9, 5.8, 1.6, 'celik')
    hat('robot', s)

    # ---- rutbe aksesuarlari
    s = Shape(); s.box(-4.6, 6.4, -4.6, 4.6, 9.2, 4.6, 'yesil'); s.box(-3.9, 9.2, -3.9, 3.9, 9.9, 3.9, 'yesil'); s.box(-4.2, 6.4, -8.4, 4.2, 7.1, -4.5, 'beyaz'); s.cube(0, 10.1, 0, 1, .6, 1, 'beyaz'); s.cube(0, 8, -4.75, 2.6, 1.8, .3, 'beyaz'); hat('kasket', s)

    s = Shape(); s.box(-4.8, 6.2, -4.8, 4.8, 9.2, 4.8, 'sari'); s.box(-3.8, 9.2, -3.8, 3.8, 10.2, 3.8, 'sari'); s.box(-.9, 9.2, -4.9, .9, 10.7, 4.9, 'turuncu'); s.box(-5.2, 6, -6.4, 5.2, 6.8, 5, 'sari')
    s.cube(0, 8, -5.4, 3, 2.4, 1.2, 'celik'); s.cube(0, 8, -6.1, 2.2, 1.7, .4, 'nur', glow=15); hat('baret', s)

    s = Shape(); ring(s, 4.7, 6, 7, .5, 'demir'); s.box(-2, 7, -4.8, 2, 8.4, -4.2, 'demir'); s.box(-1, 8.4, -4.8, 1, 9.8, -4.2, 'demir'); s.cube(0, 7.9, -4.95, 1.5, 1.9, .6, 'elmas', glow=8)
    for x in (-3, 3): s.cube(x, 7.2, -4.9, .9, 1.2, .5, 'elmas', glow=8); s.cube(x, 8, -4.5, .8, 1.4, .5, 'demir')
    hat('tiara', s)

    s = Shape(); ring(s, 4.9, 6.2, 7, .7, 'altin')
    for i in range(5):
        for k in (1, -1):
            z = -4 + i * 2; a = 22.5 if i % 2 else 45
            s.box(k * 4.7, 6.4 + i * .35, z, k * 5.3, 9.4 + i * .3, z + 1.3, 'altin', rot=('x', a, (k * 5, 7, z)))
    s.cube(0, 7, -5, 1.6, 1.6, .5, 'ates', glow=12); hat('defne', s)

# ================================================================ kanatlar: sol/sag; sirtta (0,0,0), arkaya dogru +Z
def wings():
    def wing(name, right):
        r = Rig('kanat_' + name); r.part('sag', (1, 0, 0)).add(right); r.part('sol', (-1, 0, 0)).add(right.mirror()); r.done('ikon_kanat_' + name)
    s = Shape()                                                     # melek: tuy siralari
    s.box(1, 0, 0, 5, 2.4, 1.4, 'tuy', rot=('z', 22.5, (1, 1, 0))); s.box(4.4, 1.6, 0, 11, 4, 1.3, 'tuy', rot=('z', 22.5, (4.4, 2.6, 0))); s.box(10, 4.6, .1, 16, 6.6, 1.2, 'tuy')
    for i in range(9):
        x = 1.6 + i * 1.7; top = 1.6 + min(4.6, i * .62); ln = 6.5 + i * 1.15 if i < 7 else 13.5 - (i - 6) * 1.6
        s.box(x, top - ln, .4 + (i % 2) * .25, x + 1.6, top + .6, .9 + (i % 2) * .25, 'tuyuc' if i % 2 else 'tuy', rot=('z', 22.5 if i > 5 else 0, (x, top, 0)))
        s.box(x, top - ln * .5, .1, x + 1.6, top + .8, .5, 'tuy')
    wing('melek', s)
    def bat(name, bone, skin, tip, glow=0):
        s = Shape(); s.box(1, 0, 0, 8, 1.8, 1.6, bone, rot=('z', 45, (1, .5, 0))); s.box(5.6, 5, .1, 18, 6.6, 1.5, bone); s.box(5, 5.6, -.2, 6.8, 8.6, 1.4, tip, rot=('z', 22.5, (6, 6, 0)))
        for i, (x, ln) in enumerate(((6, 14), (10, 13), (14, 11), (17.4, 9))): s.box(x - .5, 6 - ln, .4, x + .5, 6, 1.3, bone); s.box(x - .4, 4.6 - ln, .5, x + .4, 6 - ln, 1.1, tip)
        for x1, x2, ln in ((1.4, 6, 9), (6, 10, 11.4), (10, 14, 10), (14, 17.4, 8)):
            s.box(x1, 5.4 - ln + (1.5 if x1 < 2 else 0), .7, x2, 5.4 if x1 > 2 else 3.4, 1, skin, glow=glow); m = (x1 + x2) / 2
            if x1 > 2: s.box(x1 + .4, 4.2 - ln, .7, m - .7, 5.4 - ln, 1, skin, glow=glow); s.box(m + .7, 4.2 - ln, .7, x2 - .4, 5.4 - ln, 1, skin, glow=glow)
        wing(name, s)
    bat('ejder', 'ejderpul', 'ejderzar', 'kemik'); bat('alev', 'siyah', 'ates', 'lav', 12)
    s = Shape()                                                     # kelebek
    s.box(1, -1, .4, 6, 6, .9, 'mor'); s.box(3, 1, .4, 13, 11, .9, 'mor'); s.box(5, 10.6, .4, 11, 12.4, .9, 'mor'); s.box(12.6, 3, .4, 14.2, 9, .9, 'mor'); s.box(4.6, 2.6, .2, 11.4, 9.4, 1.1, 'pembe'); s.box(6.4, 4.4, .1, 9.6, 7.6, 1.2, 'nur', glow=8)
    s.box(2, -8, .4, 9, -.6, .9, 'mor'); s.box(8.6, -6.4, .4, 10, -2, .9, 'mor'); s.box(3.4, -6.6, .2, 7.6, -2, 1.1, 'gokmavi'); s.box(3.6, -9, .4, 6.4, -8, .9, 'mor'); wing('kelebek', s)
    s = Shape()                                                     # mekanik
    s.box(.6, -1, 0, 3.4, 2.4, 2, 'koyucelik'); s.cube(2, .7, 2, 1.6, 1.6, .8, 'enerji', glow=14); s.box(2.6, .4, .3, 10, 2.4, 1.5, 'celik', rot=('z', 22.5, (2.6, 1.4, 0))); s.box(9, 3.6, .3, 18, 5.4, 1.4, 'celik')
    for i in range(6): x = 4.4 + i * 2.3; t = 2 + min(2.4, i * .8); s.box(x, t - 9 - i * .5, .5, x + 1.9, t + .6, 1, 'demir'); s.box(x + .6, t - 10.4 - i * .5, .6, x + 1.3, t - 1, 1.2, 'enerji', glow=13)
    wing('mekanik', s)

# ================================================================ evcil hayvanlar
PETS = []
def pets():
    pixels('goz_robot', ['KKKKKKKK', 'KCCKKCCK', 'KCCKKCCK', 'KKKKKKKK', 'KKCKKCKK', 'KKKCCKKK'], {'K': '#141a22', 'C': '#35e6ff'}, frames=[
        ['KKKKKKKK', 'KCCKKCCK', 'KCCKKCCK', 'KKKKKKKK', 'KKCKKCKK', 'KKKCCKKK']] * 5 + [['KKKKKKKK', 'KKKKKKKK', 'KCCKKCCK', 'KKKKKKKK', 'KKCKKCKK', 'KKKCCKKK']], time=8)
    r = Rig('pet_robot'); b = r.part('govde', (0, 4, 0)); b.box(-3, 1.6, -2.4, 3, 6.4, 2.4, 'demir'); b.cube(0, 4, -2.6, 3, 2.4, .5, 'devre'); b.box(-3.4, 1, -2.8, 3.4, 2, 2.8, 'celik'); b.box(-1.4, -.6, -1.4, 1.4, 1, 1.4, 'enerji', glow=14); b.box(-2, 2.6, 2.4, 2, 6, 3.6, 'celik')
    h = r.part('kafa', (0, 6.6, 0)); h.box(-4, 6.8, -3.4, 4, 12.4, 3.4, 'demir'); h.box(-3.4, 7.4, -3.7, 3.4, 11.8, -3.3, 'siyah', faces={'north': 'goz_robot'}, glow=10); h.box(-.4, 12.4, -.4, .4, 15, .4, 'celik'); h.cube(0, 15.4, 0, 1.4, 1.4, 1.4, 'yakut', glow=14)
    for k in (1, -1): h.box(k * 4, 8.4, -1.2, k * 5, 11, 1.2, 'celik')
    for k, n in ((1, 'sag'), (-1, 'sol')): a = r.part(n, (k * 3.6, 5.6, 0)); a.box(k * 3, 1.6, -1, k * 4.8, 6.2, 1, 'celik'); a.box(k * 2.9, .6, -1.2, k * 4.9, 2, 1.2, 'turuncu')
    r.done('ikon_pet_robot'); PETS.append('robot')

    pixels('goz_ejder', ['GGGGGG', 'GYKGGG', 'GYKGGG', 'GGGGGG'], {'G': '#3b9a55', 'Y': '#ffe14a', 'K': '#151515'}); pixels('goz_ejder2', ['GGGGGG', 'GGGKYG', 'GGGKYG', 'GGGGGG'], {'G': '#3b9a55', 'Y': '#ffe14a', 'K': '#151515'})
    r = Rig('pet_ejder'); b = r.part('govde', (0, 4, 0)); b.box(-2.6, 1.6, -3.4, 2.6, 6.4, 3.6, 'yesilpul'); b.box(-2, 1.2, -3.2, 2, 2.2, 3.2, 'ejderkarin')
    for k in (1, -1): b.box(k * 1.2, 0, -3, k * 2.8, 2, -1.2, 'yesilpul'); b.box(k * 1.2, 0, 1.2, k * 2.8, 2, 3, 'yesilpul')
    for i in range(3): b.box(-.5, 6.2, -2.4 + i * 2.2, .5, 7.8, -1.2 + i * 2.2, 'ejderkarin')
    t = r.part('kuyruk', (0, 3.4, 3.2)); t.box(-1.4, 2.4, 3.2, 1.4, 4.8, 6.6, 'yesilpul'); t.box(-.9, 2.8, 6.4, .9, 4.4, 9.6, 'yesilpul'); t.box(-1.6, 2.6, 9.4, 1.6, 4.6, 11, 'ejderkarin')
    h = r.part('kafa', (0, 6, -3)); h.box(-1.5, 4.6, -5, 1.5, 7.6, -2.4, 'yesilpul'); h.box(-2.7, 6, -9, 2.7, 11, -3.8, 'yesilpul', faces={'east': 'goz_ejder', 'west': 'goz_ejder2'}); h.box(-1.9, 6.2, -11.6, 1.9, 8.8, -9, 'yesilpul'); h.box(-1.7, 5.6, -11, 1.7, 6.3, -5, 'ejderkarin')
    for k in (1, -1): h.box(k * 1.2, 10.8, -5.6, k * 2.2, 13, -4.6, 'kemik', rot=('x', 22.5, (k * 1.7, 11, -5))); h.cube(k * 1, 9, -11.2, .7, .7, .7, 'siyah')
    for k, n in ((1, 'sag'), (-1, 'sol')): w = r.part(n, (k * 2.4, 6, -1)); w.box(k * 2.2, 5.6, -1.8, k * 10, 6.5, -.8, 'yesilpul'); w.box(k * 2.4, 5.8, -.9, k * 9.4, 6.2, 3.6, 'yesilzar'); w.box(k * 5, 5.8, 3.6, k * 8.6, 6.2, 5, 'yesilzar')
    r.done('ikon_pet_ejder'); PETS.append('ejder')

    pixels('yuz_hayalet', ['WWWWWWWW', 'WWWWWWWW', 'WWKWWKWW', 'WWKWWKWW', 'WPWWWWPW', 'WWWKKWWW', 'WWWKKWWW', 'WWWWWWWW'], {'W': '#e9f4ff', 'K': '#26304a', 'P': '#ffb3cc'})
    r = Rig('pet_hayalet'); b = r.part('govde', (0, 6, 0)); b.box(-4, 3, -4, 4, 11, 4, 'hayalet', faces={'north': 'yuz_hayalet'}, glow=9); b.box(-3, 11, -3, 3, 12, 3, 'hayalet', glow=9)
    t = r.part('etek', (0, 3.4, 0))
    for i, (x, z) in enumerate(((-3, -3), (0, -3), (3, -3), (-3, 0), (3, 0), (-3, 3), (0, 3), (3, 3))): t.box(x - 1, .6 + (i % 3) * .7, z - 1, x + 1, 3.4, z + 1, 'hayalet', glow=9)
    for k, n in ((1, 'sag'), (-1, 'sol')): a = r.part(n, (k * 4, 7, 0)); a.box(k * 4, 6, -1, k * 6.6, 8, 1, 'hayalet', glow=9)
    r.done('ikon_pet_hayalet'); PETS.append('hayalet')

    pixels('yuz_ari', ['YYYYYYYY', 'YYYYYYYY', 'YKKYYKKY', 'YKWYYKWY', 'YKKYYKKY', 'YPYKKYPY', 'YYYYYYYY'], {'Y': '#f5cf3a', 'K': '#201812', 'W': '#ffffff', 'P': '#ff9d6b'})
    r = Rig('pet_ari'); b = r.part('govde', (0, 5, 0)); b.box(-3.4, 2, -4.6, 3.4, 8, 4, 'sari', faces={'north': 'yuz_ari'}); b.box(-3.6, 1.8, -1.8, 3.6, 8.2, -.2, 'siyah'); b.box(-3.6, 1.8, 1.4, 3.6, 8.2, 3, 'siyah'); b.box(-2.4, 3, 4, 2.4, 7, 5, 'sari'); b.box(-.4, 4.4, 5, .4, 5.2, 7, 'siyah')
    for k in (1, -1): b.box(k * 1.2, 8, -4.2, k * 1.8, 10.6, -3.6, 'siyah', rot=('x', 22.5, (k * 1.5, 8, -4))); b.cube(k * 1.5, 10.8, -5, 1, 1, 1, 'siyah'); b.box(k * 1, .8, -2, k * 1.6, 2, -1.4, 'siyah'); b.box(k * 1, .8, 1.4, k * 1.6, 2, 2, 'siyah')
    for k, n in ((1, 'sag'), (-1, 'sol')): w = r.part(n, (k * 1, 8, -.6)); w.box(k * 1, 8, -2.6, k * 7.4, 8.4, 2, 'buz'); w.box(k * 7.4, 8, -1.8, k * 8.4, 8.4, 1.2, 'buz')
    r.done('ikon_pet_ari'); PETS.append('ari')

    pixels('yuz_penguen', ['DDDDDDDD', 'DWWDDWWD', 'DWWWWWWD', 'DWKWWKWD', 'DWWWWWWD', 'DWWWWWWD'], {'D': '#27303f', 'W': '#f5f6f8', 'K': '#10131a'})
    r = Rig('pet_penguen'); b = r.part('govde', (0, 1, 0)); b.box(-3.2, .8, -2.8, 3.2, 7, 2.8, 'penguen'); b.box(-2.5, 1, -3.1, 2.5, 6.6, -2.6, 'beyaz'); b.box(-1, 1, 2.6, 1, 2.6, 4, 'penguen')
    h = r.part('kafa', (0, 7, 0)); h.box(-3, 7, -2.8, 3, 11.8, 2.6, 'penguen', faces={'north': 'yuz_penguen'}); h.box(-1, 8, -4.4, 1, 9.2, -2.8, 'turuncu'); h.box(-3.3, 6.4, -3.1, 3.3, 7.6, 2.9, 'kirmizi'); h.box(1.2, 3.6, -3.5, 2.8, 7, -2.9, 'kirmizi')
    for k, n in ((1, 'sag'), (-1, 'sol')):
        w = r.part(n, (k * 3.2, 6.4, 0)); w.box(k * 3.2, 1.8, -1.4, k * 4.1, 6.6, 1.4, 'penguen')
        f = r.part('ayak' + n, (k * 1.6, 1, 0)); f.box(k * .5, 0, -4, k * 2.8, .9, 1, 'turuncu')
    r.done('ikon_pet_penguen'); PETS.append('penguen')
