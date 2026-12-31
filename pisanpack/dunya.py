"""Mobilya, krallik esyalari, kasalar, anahtarlar, minyonlar, boss."""
from lib import *

PAINT = [('kirmizi', '#d32f2f'), ('mavi', '#2f5fd3'), ('sari', '#f2c81e'), ('mor', '#8e35c9'), ('turuncu', '#f07a1a'), ('turkuaz', '#17b3b3'),
         ('pembe', '#ee6fb4'), ('yesil', '#1e7a2e'), ('bordo', '#7a1230'), ('lacivert', '#1b2a6b'), ('siyah', '#2b2b2b'), ('beyaz', '#f5f5f5')]

def legs(s, w, d, h, t, m, y=0):
    for x in (-w, w - t):
        for z in (-d, d - t): s.box(x, y, z, x + t, y + h, z + t, m)

def furniture():
    s = Shape(); legs(s, 5.5, 5.5, 7, 1.6, 'koyukahve'); s.box(-6, 7, -6, 6, 8.4, 6, 'mese'); s.box(-5, 8.4, -5, 5, 9.2, 4.4, 'kirmizi')
    s.box(-6, 8.4, 4.4, -4.4, 20, 6, 'koyukahve'); s.box(4.4, 8.4, 4.4, 6, 20, 6, 'koyukahve'); s.box(-4.4, 11, 4.8, 4.4, 13, 5.6, 'mese'); s.box(-4.4, 15, 4.8, 4.4, 19.4, 5.6, 'mese'); model('sandalye', s, 'oak_stairs')

    s = Shape(); s.box(-7.6, 1.6, -7, 7.6, 6, 7.4, 'mavi'); legs(s, 7.2, 6.6, 1.6, 1.6, 'koyukahve'); s.box(-5.4, 6, -7.4, 5.4, 8.6, 4, 'mavi'); s.box(-7.6, 6, 3.6, 7.6, 18, 7.6, 'mavi'); s.box(-5.2, 8.6, 2.8, 5.2, 16.6, 4, 'gokmavi')
    for k in (1, -1): s.box(k * 5.4, 6, -7.4, k * 8, 11, 4, 'mavi')
    s.box(-2.6, 8.6, -.6, 2.6, 13, 2.6, 'sari', rot=('x', 22.5, (0, 9, 2))); model('koltuk', s, 'blue_wool')

    s = Shape(); s.box(-8, 13.4, -8, 8, 15.4, 8, 'mese'); s.box(-7, 12, -7, 7, 13.4, 7, 'koyukahve'); legs(s, 7.2, 7.2, 12, 2, 'koyukahve'); s.box(-3, 15.4, -8.1, 3, 15.6, 8.1, 'kirmizi')
    s.box(1, 15.6, -5, 5, 16, -1, 'beyaz'); s.cube(3, 17, -3, 1.8, 1.8, 1.8, 'yakut'); s.cube(3.1, 18.2, -3, .4, .8, .4, 'koyukahve'); s.box(-4, 15.6, 2, -2, 18.2, 4, 'gokmavi'); model('masa', s, 'oak_planks')

    s = Shape(); s.box(-3.4, 0, -3.4, 3.4, 1.4, 3.4, 'koyucelik'); s.box(-.8, 1.4, -.8, .8, 20, .8, 'altin2'); s.box(-1.4, 9, -1.4, 1.4, 10, 1.4, 'altin'); s.box(-4.4, 18, -4.4, 4.4, 23, 4.4, 'nur', glow=15); s.box(-3.2, 23, -3.2, 3.2, 25.6, 3.2, 'nur', glow=15); s.box(-4.7, 17.4, -4.7, 4.7, 18.2, 4.7, 'altin'); s.box(-3.4, 25.4, -3.4, 3.4, 26.2, 3.4, 'altin'); model('lamba', s, 'lantern')

    pal = {'K': '#0d1420', 'B': '#4fb0ff', 'G': '#48b04c', 'D': '#7a5230', 'Y': '#ffe14a', 'W': '#ffffff', 'S': '#e8b98a', 'R': '#d23c3c'}
    def scr(px): return ['BBBBBBBBBBBBBBBB', 'BYYBBBBBBWWWBBBB', 'BYYBBBBBWWWWWBBB', 'BBBBBBBBBBBBBBBB', 'B' * px + 'SS' + 'B' * (14 - px), 'B' * px + 'RR' + 'B' * (14 - px), 'B' * px + 'RR' + 'B' * (14 - px), 'GGGGGGGGGGGGGGGG', 'DDDDDDDDDDDDDDDD']
    pixels('ekran', None, pal, frames=[scr(i) for i in (1, 3, 5, 7, 9, 11, 13, 11, 9, 7, 5, 3)], time=6)
    s = Shape(); s.box(-8, 0, -4, 8, 6, 5, 'koyukahve'); s.box(-7.4, 1, -4.3, -.4, 5, -3.9, 'mese'); s.box(.4, 1, -4.3, 7.4, 5, -3.9, 'mese'); s.cube(-1.4, 3, -4.5, .6, 1.4, .5, 'altin'); s.cube(1.4, 3, -4.5, .6, 1.4, .5, 'altin')
    s.box(-3, 6, -1.4, 3, 6.8, 2.4, 'siyah'); s.box(-.8, 6.8, 0, .8, 8.4, 1, 'siyah'); s.box(-9.6, 8.2, -.6, 9.6, 19.8, 1.2, 'siyah'); s.box(-8.8, 9, -.8, 8.8, 19, -.5, 'siyah', faces={'north': 'ekran'}, glow=14); s.cube(8.4, 8.6, -.8, .5, .4, .4, 'yakut', glow=12); model('televizyon', s, 'black_concrete')

    s = Shape(); s.box(-7, 0, -7, 7, 3, 7, 'tas'); s.box(-6, 3, -6, 6, 5, 6, 'tas'); s.box(-3.8, 5, -1.9, -.1, 14, 1.9, 'tas'); s.box(.1, 5, -1.9, 3.8, 14, 1.9, 'tas'); s.box(-4, 14, -2.2, 4, 24, 2.2, 'tas'); s.box(-3.4, 24.4, -3.4, 3.4, 31.2, 3.4, 'tas'); s.box(-3.9, 29.4, -3.9, 3.9, 32, 3.9, 'altin'); s.cube(0, 33, -3.6, 1.2, 2.2, .7, 'altin'); s.cube(-2.6, 32.8, -3.6, 1, 1.6, .7, 'altin'); s.cube(2.6, 32.8, -3.6, 1, 1.6, .7, 'altin')
    for x in (-1.6, 1.6): s.cube(x, 27.6, -3.5, 1.2, 1, .4, 'koyutas')
    s.box(-7.4, 14, -2, -4.2, 23.6, 2, 'tas'); s.box(4.2, 18, -2, 7.4, 23.6, 2, 'tas'); s.box(4.4, 15.6, -7, 7.2, 18.6, 1.4, 'tas'); s.box(5.2, 5, -7.6, 6.4, 25, -6.4, 'demir'); s.box(3.4, 19.4, -7.8, 8.2, 20.6, -6.2, 'altin'); model('heykel', s, 'stone_bricks')

    s = Shape(); s.box(-3.6, 0, -3.6, 3.6, 5.4, 3.6, 'kiremit'); s.box(-4.4, 5, -4.4, 4.4, 7, 4.4, 'kiremit'); s.box(-3.6, 6.8, -3.6, 3.6, 7.2, 3.6, 'toprak'); s.box(-.8, 7, -.8, .8, 13, .8, 'kahve'); s.box(-4.6, 12, -4.6, 4.6, 18, 4.6, 'yaprak'); s.box(-3.2, 18, -3.2, 3.2, 21, 3.2, 'yaprak'); s.box(-5.6, 13.4, -2.6, 5.6, 16.4, 2.6, 'yaprak'); s.box(-2.6, 13.4, -5.6, 2.6, 16.4, 5.6, 'yaprak')
    for x, y, z in ((-4.8, 15, -4.2), (3.4, 17.6, -4.8), (4.8, 13.4, 2.4), (-2, 20.8, 1), (0, 14, -5.8), (-5.7, 14.6, 1.6)): s.cube(x, y, z, 1.4, 1.4, 1.4, 'yakut')
    model('saksi', s, 'flower_pot')

    s = Shape(); s.box(-7, .6, -5.6, 7, 28, 7, 'beyaz'); s.box(-7, 0, -5, 7, .6, 7, 'siyah'); s.box(-6.8, 1, -7, 6.8, 17.4, -5.6, 'beyaz'); s.box(-6.8, 18, -7, 6.8, 27.8, -5.6, 'beyaz'); s.box(5, 10, -7.8, 6, 16.6, -7, 'celik'); s.box(5, 19, -7.8, 6, 24, -7, 'celik'); s.box(-4.6, 21, -7.2, -1.4, 24.6, -7, 'siyah'); s.box(-4, 22, -7.4, -2, 23.6, -7.1, 'enerji', glow=12)
    s.cube(1, 14, -7.2, 1.6, 1.6, .3, 'sari'); s.cube(-3, 12, -7.2, 2, 2.4, .3, 'gokmavi'); model('buzdolabi', s, 'iron_block')

    s = Shape(); s.box(-8, 0, -4, 8, 2, 6, 'koyukahve'); s.box(-8, 2, -4, -6.6, 30, 6, 'koyukahve'); s.box(6.6, 2, -4, 8, 30, 6, 'koyukahve'); s.box(-6.6, 2, 5, 6.6, 30, 6, 'mese'); s.box(-8, 30, -4.4, 8, 32, 6, 'koyukahve')
    r = rnd('kitap')
    for i, y in enumerate((2, 11.4, 20.8)):
        if i: s.box(-6.6, y - 1, -3.6, 6.6, y, 5, 'mese')
        x = -6.4
        while x < 5.4:
            w = r.choice((1.2, 1.5, 1.8)); h = r.uniform(5.4, 7.6)
            if r.random() < .12: s.cube(x + 1, y + 1.4, 0, 1.8, 2.8, 1.8, r.choice(('altin', 'elmas'))); x += 2.6; continue
            s.box(x, y, -2.8 + r.random(), x + w, y + h, 4, r.choice(('kirmizi', 'mavi', 'yesil', 'mor', 'krem', 'turuncu', 'lacivert'))); x += w + .08
    model('kitaplik', s, 'bookshelf')

    # ---- krallik esyalari
    pixels('arma', ['..Y..Y..Y..', '..YY.Y.YY..', '..YYYYYYY..', '..YRYRYRY..', '..YYYYYYY..', '...........', '.D.......D.', '..D.....D..', '...D...D...', '....D.D....', '.....D.....', '....D.D....', '...Y...Y...', '..Y.....Y..'], {'Y': '#ffd34a', 'R': '#e0304a', 'D': '#e9edf3'})
    for n, c in PAINT:
        mat('boya_' + n, c, 'cloth')
        s = Shape(); s.box(-7.4, 0, -7.4, 7.4, 2, 7.6, 'koyutas'); s.box(-6.8, 2, -6, 6.8, 8, 7, 'altin2'); s.box(-6, 8, -6.4, 6, 9.6, 4.6, 'boya_' + n)
        for k in (1, -1):
            s.box(k * 5.8, 8, -5.8, k * 8, 14, 5, 'altin'); s.box(k * 5.6, 14, -6.4, k * 8.2, 15.4, 5, 'altin'); s.cube(k * 6.9, 16.2, -5.4, 1.8, 1.8, 1.8, 'yakut', glow=6); s.box(k * 5.6, 8, 4.4, k * 7.8, 32, 7.2, 'altin'); s.cube(k * 6.7, 33.4, 5.8, 1.9, 3, 1.9, 'altin'); s.cube(k * 6.7, 35.4, 5.8, 1.5, 1.5, 1.5, 'safir', glow=6)
        s.box(-5.6, 9.6, 5, 5.6, 28, 6.8, 'altin2'); s.box(-4.8, 10, 4, 4.8, 27, 5.2, 'boya_' + n); s.box(-5.6, 28, 4.6, 5.6, 31, 7, 'altin'); s.box(-3, 31, 4.8, 3, 34, 6.8, 'altin'); s.cube(0, 31, 4.6, 2.6, 2.6, .8, 'yakut', glow=6); s.box(-1, 34, 5, 1, 36.4, 6.6, 'altin'); s.box(-4, 0, -9.4, 4, 1, -7.4, 'boya_' + n); model('taht_' + n, s, 'red_wool')
        s = Shape(); s.box(-4, 0, -4, 4, 2, 4, 'koyutas'); s.box(-2.6, 2, -2.6, 2.6, 3.6, 2.6, 'koyutas'); s.box(-.8, 3.6, -.8, .8, 45, .8, 'koyukahve'); s.cube(0, 46, 0, 2, 2, 2, 'altin'); s.box(-.6, 47, -.6, .6, 50, .6, 'altin'); s.box(-9, 42.4, -.9, 9, 43.6, .9, 'altin'); s.cube(-9, 43, 0, 1.6, 2, 2, 'altin'); s.cube(9, 43, 0, 1.6, 2, 2, 'altin')
        s.box(-8, 18, -1.6, 8, 42.6, -1, 'boya_' + n); s.box(-8, 14, -1.6, -3.6, 18, -1, 'boya_' + n); s.box(3.6, 14, -1.6, 8, 18, -1, 'boya_' + n); s.box(-8.3, 41.4, -1.8, 8.3, 42.6, -.8, 'altin'); s.box(-8, 13.2, -1.7, -3.6, 14, -.9, 'altin'); s.box(3.6, 13.2, -1.7, 8, 14, -.9, 'altin'); s.box(-3.6, 17.2, -1.7, 3.6, 18, -.9, 'altin')
        s.box(-6, 23, -1.9, 6, 39, -1.65, 'altin', faces={'north': 'arma'}, skip=('south', 'east', 'west', 'up', 'down')); s.box(-6, 23, -.95, 6, 39, -.7, 'altin', faces={'south': 'arma'}, skip=('north', 'east', 'west', 'up', 'down')); model('sancak_' + n, s, 'red_wool')

    s = Shape(); s.box(-4, 3, -5, 4, 6.4, 9, 'koyukahve')
    for k in (1, -1):
        s.box(k * 4, 3, -6, k * 5.6, 11, 4, 'kahve'); x = k * 6.6
        s.box(x - 1, -.2, -4.2, x + 1, 8.2, 4.2, 'koyukahve'); s.box(x - .9, 1, -5.2, x + .9, 7, 5.2, 'koyukahve'); s.box(x - 1.2, 2.6, -1.4, x + 1.2, 5.4, 1.4, 'demir'); s.box(x - 1.1, -.6, -2.4, x + 1.1, .4, 2.4, 'celik'); s.box(x - 1.1, 7.6, -2.4, x + 1.1, 8.6, 2.4, 'celik')
    rt = ('x', -22.5, (0, 11, 0)); s.box(-3.2, 8, -9, 3.2, 14.4, 7, 'koyucelik', rot=rt); s.box(-3.8, 7.4, -10.4, 3.8, 15, -8.4, 'celik', rot=rt); s.box(-3.7, 7.5, -2, 3.7, 14.9, -.4, 'altin2', rot=rt); s.box(-3.7, 7.5, 4.4, 3.7, 14.9, 6, 'altin2', rot=rt); s.box(-2, 9.2, -10.6, 2, 13.2, -10.35, 'siyah', rot=rt); s.box(-1.2, 10, 7, 1.2, 12.4, 9, 'koyucelik', rot=rt); s.box(-.3, 14.2, 4.8, .3, 16.6, 5.4, 'krem', rot=rt)
    s.cube(-2.2, 1.4, 7.6, 2.8, 2.8, 2.8, 'siyah'); s.cube(1, 1.4, 8.2, 2.8, 2.8, 2.8, 'siyah'); model('top', s, 'dispenser')
    s = Shape(); s.cube(0, 8, 0, 6, 6, 6, 'siyah'); s.cube(0, 8, 0, 7, 4, 4, 'siyah'); s.cube(0, 8, 0, 4, 7, 4, 'siyah'); s.cube(0, 8, 0, 4, 4, 7, 'siyah'); s.cube(0, 11.8, 0, 1, 1.2, 1, 'ates', glow=15); model('gulle', s, 'coal_block')

# ================================================================ kasalar + anahtarlar
CRATES = [  # id, govde, kenar, kilit, isik, seviye
    ('caylak', 'mese', 'yesil', 'demir', 'yesilisik', 0), ('tasci', 'tas', 'gri', 'demir', 'enerji', 0), ('madenci', 'kahve', 'sari', 'altin', 'nur', 1), ('demirci', 'celik', 'demir', 'altin', 'lav', 1), ('kasif', 'mavi', 'gokmavi', 'demir', 'enerji', 1),
    ('sovalye', 'lacivert', 'demir', 'safir', 'buzisik', 2), ('usta', 'mor', 'altin', 'ametist', 'ametistisik', 2), ('ejder', 'ejderpul', 'siyah', 'yakut', 'lav', 3), ('efsane', 'koyukirmizi', 'altin', 'yakut', 'nur', 3), ('kozmik', 'kozmik', 'acikametist', 'ametist', 'kozmik', 3)]

def crates():
    for id, body, edge, lock, light, lv in CRATES:
        r = Rig('kasa_' + id); b = r.part('govde', (0, 0, 0)); g = 7 if body == 'kozmik' else 0
        b.box(-7, 0, -5.4, 7, 8, 5.4, body, glow=g); b.box(-7.4, 0, -5.8, 7.4, 1.6, 5.8, edge); b.box(-7.4, 7, -5.8, 7.4, 8.4, 5.8, edge); b.box(-6, 8.3, -4.4, 6, 8.5, 4.4, light, glow=14)
        for x in (-7.4, 5.6):
            for z in (-5.8, 4): b.box(x, 1.6, z, x + 1.8, 7, z + 1.8, edge)
        b.box(-3.6, 2.4, -5.8, 3.6, 6.2, -5.3, edge); b.cube(0, 4.3, -5.9, 2.4, 2.4, .8, light, glow=11)
        l = r.part('kapak', (0, 8.4, 5.4)); l.box(-7, 8.4, -5.4, 7, 11.6, 5.4, body, glow=g); l.box(-6.2, 11.6, -4, 6.2, 13, 4, body, glow=g)
        for x in (-7.5, -1, 5.5): l.box(x, 8.25, -5.9, x + 2, 11.9, 5.9, edge); l.box(x, 11.9, -4.4, x + 2, 13.4, 4.4, edge)
        l.box(-1.8, 6.4, -6.6, 1.8, 10.4, -5.6, lock); l.cube(0, 8, -6.7, .9, 1.6, .5, 'siyah')
        if lv >= 2:
            for k in (1, -1): b.box(k * 7.2, 3, -1.6, k * 8.4, 6, 1.6, lock); l.cube(k * 6.5, 12.9, -5, 1.5, 1.5, 1.5, lock, glow=5)
        if lv >= 3:
            for k in (1, -1): l.box(k * 5, 11.6, -3.8, k * 6.6, 15.4, -2.2, lock, rot=('z', -22.5 * k, (k * 5.6, 12, -3)), glow=5); l.box(k * 5, 11.6, 2.2, k * 6.6, 15.4, 3.8, lock, rot=('z', -22.5 * k, (k * 5.6, 12, 3)), glow=5)
            l.cube(0, 14.2, 0, 3, 2.4, 3, light, glow=14)
            for x in (-6.4, 6.4):
                for z in (-4.8, 4.8): b.cube(x, -.6, z, 2.2, 1.4, 2.2, lock)
        r.done('ikon_kasa_' + id)
        s = Shape(); s.box(-.9, -9, -.9, .9, 5, .9, edge); s.box(-4, 4.4, -1, 4, 6.4, 1, edge); s.box(-4, 10, -1, 4, 12, 1, edge); s.box(-4, 6, -1, -2.2, 10.4, 1, edge); s.box(2.2, 6, -1, 4, 10.4, 1, edge); s.cube(0, 8.2, 0, 2.8, 2.8, 1.4, light, glow=12)
        s.box(.9, -9, -.7, 4, -7.2, .7, edge); s.box(.9, -5.8, -.7, 3.2, -4.2, .7, edge); s.box(-1.5, 2.4, -1.5, 1.5, 3.8, 1.5, lock); s.box(-1.4, -9.8, -1.2, 1.4, -8.8, 1.2, lock)
        if lv >= 2: s.cube(0, 12.6, 0, 1.8, 1.8, 1.8, lock, glow=5); s.cube(-4.4, 8.2, 0, 1.4, 1.8, 1.4, lock); s.cube(4.4, 8.2, 0, 1.4, 1.8, 1.4, lock)
        model('anahtar_' + id, s, 'tripwire_hook', 'key')

# ================================================================ minyonlar: kucuk robot
MINIONS = {'tas': ('#8a8a8a', 'cobblestone', 'kazma'), 'odun': ('#8b5a2b', 'oak_log', 'balta'), 'bugday': ('#e6c84a', 'hay_block', 'capa'), 'seker': ('#6fcf4a', 'sugar_cane', 'capa'), 'komur': ('#33343a', 'coal_block', 'kazma'), 'demir': ('#dfe2e6', 'iron_block', 'kazma'),
           'lapis': ('#2546b3', 'lapis_block', 'kazma'), 'redstone': ('#b52020', 'redstone_block', 'kazma'), 'altin': ('#f2c230', 'gold_block', 'kazma'), 'kazici': ('#2f6f8f', 'observer', 'matkap'), 'elmas': ('#4ee6e0', 'diamond_block', 'kazma')}

def minions():
    f = lambda e: ['KKKKKKKK', 'KKKKKKKK', e, e, 'KKKKKKKK', 'KKCCCCKK']
    pixels('goz_minyon', None, {'K': '#12171f', 'C': '#ffe9a0'}, frames=[f('KCCKKCCK')] * 7 + [f('KKKKKKKK')], time=6)
    for id, (c, base, tool) in MINIONS.items():
        m = 'min_' + id; mat(m, c, 'metal'); d = 'mink_' + id; mat(d, '#%02x%02x%02x' % shade(hx(c), -.35), 'metal')
        r = Rig('minyon_' + id); b = r.part('govde', (0, 0, 0))
        for k in (1, -1): b.box(k * 1.6, 0, -4, k * 4.4, 3, 4, 'siyah'); b.box(k * 1.4, .5, -4.4, k * 4.6, 2.5, 4.4, 'koyucelik'); b.cube(k * 4.6, 1.5, 0, .5, 1.6, 1.6, 'celik')
        b.box(-3.4, 2.4, -3, 3.4, 4, 3, 'koyucelik'); b.box(-3.8, 4, -3, 3.8, 9.4, 3, m); b.box(-4.1, 8.4, -3.3, 4.1, 9.6, 3.3, d); b.box(-2, 5, -3.4, 2, 7.8, -2.9, 'devre'); b.box(-2.4, 5, 3, 2.4, 9, 5, d); b.box(-1.6, 9, 3.4, -.6, 11, 4.4, 'siyah')
        h = r.part('kafa', (0, 9.6, 0)); h.box(-1.4, 9.4, -1.4, 1.4, 10.4, 1.4, 'celik'); h.box(-3.8, 10.4, -3.6, 3.8, 16, 3.6, m); h.box(-3.1, 11.2, -3.9, 3.1, 15.2, -3.5, 'siyah', faces={'north': 'goz_minyon'}, glow=12); h.box(-4, 15.4, -3.8, 4, 16.6, 3.8, d); h.box(-.3, 16.6, -.3, .3, 18.6, .3, 'celik'); h.cube(0, 19, 0, 1.4, 1.4, 1.4, 'nur', glow=14)
        for k in (1, -1): h.box(k * 3.8, 12, -1.2, k * 4.8, 14.4, 1.2, 'celik')
        for k, n in ((1, 'sag'), (-1, 'sol')):
            a = r.part(n, (k * 4.6, 8.4, 0)); a.box(k * 3.8, 7.4, -1.1, k * 5.9, 9.5, 1.1, 'celik'); a.box(k * 4, 3.6, -1, k * 5.8, 7.6, 1, d); a.box(k * 3.8, 2.6, -1.2, k * 6, 4, 1.2, 'siyah')
            if k > 0:
                x = 4.9
                if tool == 'matkap': a.box(x - 1.4, 2, -5, x + 1.4, 4.6, -1, 'turuncu'); a.box(x - 1, 2.4, -7, x + 1, 4.2, -5, 'demir'); a.box(x - .5, 2.8, -9, x + .5, 3.8, -7, 'demir')
                else:
                    a.box(x - .5, 2.8, -7.6, x + .5, 3.8, 1.6, 'kahve')
                    if tool == 'kazma': a.box(x - .6, .4, -7.6, x + .6, 6.4, -6.2, 'demir'); a.box(x - .5, -.8, -7, x + .5, .6, -5.6, 'demir'); a.box(x - .5, 6.2, -7, x + .5, 7.6, -5.6, 'demir')
                    elif tool == 'balta': a.box(x - .5, 2, -8, x + .5, 6.8, -4.6, 'demir')
                    else: a.box(x - .6, -.2, -7.8, x + .6, 3.4, -6.4, 'demir')
        r.done('ikon_minyon_' + id, base)

# ================================================================ boss: iki devin ortak iskeleti
def bosses():
    pixels('yuz_dev', ['KKKKKKKKKKKK', 'KKKKKKKKKKKK', 'LLKKKKKKKKLL', 'LYLLKKKKLLYL', 'KLYYLKKLYYLK', 'KKLLKKKKLLKK', 'KKKKKKKKKKKK', 'KKKKKKKKKKKK'], {'K': '#26242c', 'L': '#ff5a12', 'Y': '#ffe36b'})
    pixels('yuz_buzdev', ['KKKKKKKKKKKK', 'KKKKKKKKKKKK', 'LLKKKKKKKKLL', 'LYLLKKKKLLYL', 'KLYYLKKLYYLK', 'KKLLKKKKLLKK', 'KKKKKKKKKKKK', 'KKKKKKKKKKKK'], {'K': '#5b88ad', 'L': '#8fe4ff', 'Y': '#ffffff'})
    for name, rock, core, horn, plate, face, spike in (('dev', 'koyutas', 'lav', 'kemik', 'koyucelik', 'yuz_dev', 'lav'), ('buzdev', 'buztas', 'buzisik', 'buz', 'demir', 'yuz_buzdev', 'buz')):
        r = Rig('boss_' + name)                                      # ~48 px (3 blok) boy
        b = r.part('govde', (0, 20, 0)); b.box(-6, 18, -4, 6, 24, 4, rock); b.box(-9, 23, -5.4, 9, 37, 6, rock); b.box(-10.4, 30, -6, 10.4, 37.4, 7, rock); b.box(-3.6, 26, -6.4, 3.6, 33, -5, core, glow=14); b.box(-5, 25, -6.1, 5, 26.2, -5.2, plate); b.box(-5, 33, -6.4, 5, 34.2, -5.4, plate)
        b.box(-6.6, 17, -4.6, 6.6, 19.6, 4.6, plate); b.cube(0, 18.4, -4.9, 3, 2.6, .8, core, glow=12); b.box(-8, 27, -5.7, -5, 28, -5, core, glow=13); b.box(5, 24.6, -5.7, 8, 25.6, -5, core, glow=13); b.box(-1, 24, 5.8, 1, 36, 7.2, core, glow=13)
        for x, z, h, a in ((-5, 5, 8, 22.5), (0, 6, 11, 22.5), (5, 5, 8, 22.5), (-8, 3, 6, 22.5), (8, 3, 6, 22.5)): b.box(x - 1.2, 35, z - 1.2, x + 1.2, 35 + h, z + 1.2, spike, rot=('x', a, (x, 36, z)), glow=8 if spike != 'buz' else 4)
        h = r.part('kafa', (0, 37, -3)); h.box(-5, 36, -9, 5, 45, 1, rock, faces={'north': face}, glow=3); h.box(-5.4, 43.6, -9.6, 5.4, 46, 1.4, plate)
        for k in (1, -1): h.box(k * 5, 41, -6, k * 8, 43.6, -3, horn); h.box(k * 7, 42, -6.2, k * 9.4, 48, -3.2, horn, rot=('z', -22.5 * k, (k * 8, 43, -5))); h.box(k * 9.6, 46.4, -5.6, k * 11, 51.4, -3.8, horn)
        j = r.part('cene', (0, 37.4, -2)); j.box(-4.6, 33.6, -9.6, 4.6, 36.4, -1.6, rock)
        for x in (-3.6, -1.2, 1.2, 3.6): j.box(x - .6, 36.2, -9.4, x + .6, 38, -8.4, horn)
        for k, n in ((1, 'sag'), (-1, 'sol')):
            a = r.part('kol' + n, (k * 11, 34, 0)); a.box(k * 9.6, 30, -4.4, k * 17, 38, 4.4, rock); a.box(k * 9.4, 36.6, -4.8, k * 17.4, 39.4, 4.8, plate); a.box(k * 12, 39.2, -1.2, k * 14.6, 44, 1.2, spike, rot=('z', -22.5 * k, (k * 13, 39, 0)), glow=6)
            a.box(k * 10.8, 21, -3.4, k * 16.4, 30.4, 3.4, rock); a.box(k * 10.6, 24, -3.6, k * 16.6, 25.2, 3.6, core, glow=13); a.box(k * 10, 12, -4.8, k * 17.4, 21.4, 4.8, rock); a.box(k * 9.8, 18, -5, k * 17.6, 20, 5, plate)
            for z in (-3.6, 0, 3.6): a.box(k * 10.6, 10.4, z - 1.2, k * 13, 13, z + 1.2, rock)
            l = r.part('bacak' + n, (k * 4, 18, 0)); l.box(k * 1, 8, -3.2, k * 7, 18.4, 3.2, rock); l.box(k * .6, 1.4, -3.8, k * 7.6, 9, 3.8, rock); l.box(k * .8, 7.6, -4.1, k * 7.4, 9.4, 4.1, plate); l.box(k * .4, 0, -6, k * 7.8, 3, 4.2, rock); l.box(k * 2, 4, -4.1, k * 6, 5, -3.6, core, glow=13)
        r.done('ikon_boss_' + name)
