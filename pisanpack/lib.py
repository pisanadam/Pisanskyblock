"""Paket ureticisinin altyapisi: malzeme dokulari, kutu modelleri, parcali modeller (rig)."""
import json, os, random, math, zlib
from PIL import Image

OUT = None                      # assets koku (build.py ayarlar)
MODELS = []                     # (id, temel esya)
RIGS = []                       # (rig, parca, ebeveyn, pivot xyz, olcek)
TEX = {}
SCALE = {}
TINTED = ('boss_', 'yar_')

def hx(c): c = c.lstrip('#'); return tuple(int(c[i:i+2], 16) for i in (0, 2, 4))
def mix(a, b, t): return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))
def shade(c, f): return mix(c, (255, 255, 255), f) if f > 0 else mix(c, (0, 0, 0), -f)
def rnd(name): return random.Random(zlib.crc32(name.encode()))

def path(*p):
    f = os.path.join(OUT, *p); os.makedirs(os.path.dirname(f), exist_ok=True); return f
def put_json(p, o):
    with open(path(p), 'w', encoding='utf-8') as f: json.dump(o, f, ensure_ascii=False, separators=(',', ':'))

def save_tex(name, frames, time=4, interp=True):
    """frames: ayni boyda goruntu listesi; birden fazlaysa hareketli doku."""
    w, h = frames[0].size
    im = Image.new('RGBA', (w, h * len(frames)))
    for i, f in enumerate(frames): im.paste(f, (0, i * h))
    im.save(path('pisan/textures/item/%s.png' % name), optimize=True)
    if len(frames) > 1:
        put_json('pisan/textures/item/%s.png.mcmeta' % name, {'animation': {'frametime': time, 'interpolate': interp, 'width': w, 'height': h}})
    TEX[name] = frames[0].size

# ---------------------------------------------------------------- malzemeler
def mat(name, color, kind='noise', c2=None, alpha=255):
    """16x16 malzeme dokusu. kind: noise metal wood cloth gem scale feather stone glow leaf circuit"""
    b = hx(color); c2 = hx(c2) if c2 else None; r = rnd(name); frames = []
    n = 8 if kind == 'glow' else 1
    grid = [[r.random() for _ in range(16)] for _ in range(16)]
    for fr in range(n):
        im = Image.new('RGBA', (16, 16)); px = im.load()
        for y in range(16):
            for x in range(16):
                g = grid[y][x]
                if kind == 'noise': f = [-.12, -.05, 0, 0, .07][int(g * 5)]; c = shade(b, f)
                elif kind == 'metal':
                    d = (x + y) % 16; f = .28 if d in (3, 4) else .14 if d in (2, 5, 11) else -.10 if d in (8, 14) else 0
                    c = shade(b, f + (g - .5) * .06)
                elif kind == 'wood':
                    s = rnd(name + str(x)).random(); f = -.18 if s < .22 else .06 if s > .75 else 0
                    c = shade(b, f + (-.12 if g < .08 else (g - .5) * .06))
                elif kind == 'cloth': c = shade(b, (.06 if (x + y) % 2 else -.05) + (g - .5) * .08)
                elif kind == 'gem':
                    d = (x * 2 + y) % 11; f = .5 if d == 0 else .28 if d < 3 else -.18 if d > 8 else 0
                    c = shade(b, f)
                elif kind == 'scale':
                    o = 2 if (y // 4) % 2 else 0; u = (x + o) % 4; v = y % 4
                    f = -.28 if v == 3 or (u == 0 and v > 1) else .14 if v == 0 else 0
                    c = shade(b, f + (g - .5) * .08)
                elif kind == 'feather':
                    f = -.16 if y % 4 == 3 else .08 if y % 4 == 0 else 0
                    c = shade(b, f - (.08 if x % 4 == 3 else 0) + (g - .5) * .05)
                elif kind == 'stone':
                    cr = (x * 7 + y * 3 + int(g * 3)) % 19 == 0
                    c = shade(b, -.35 if cr else [-.16, -.07, 0, .05, .1][int(g * 5)])
                elif kind == 'leaf': c = shade(b, [-.3, -.15, 0, .1, .2][int(g * 5)])
                elif kind == 'circuit':
                    on = (x % 5 == 1 and y % 7 != 3) or (y % 5 == 2 and x % 7 > 2)
                    c = c2 if on else shade(b, (g - .5) * .1)
                elif kind == 'glow':
                    w = math.sin((x + y) * .55 + fr / n * 2 * math.pi) * .5 + math.sin((x - y * 1.7) * .4 - fr / n * 2 * math.pi) * .5
                    c = mix(b, c2 or shade(b, .55), max(0, min(1, .45 + .55 * w)))
                px[x, y] = (*c, alpha)
        frames.append(im)
    save_tex(name, frames, 3)

def pixels(name, rows, pal, size=None, frames=None, time=20, interp=False):
    """Karakter haritasindan doku. frames verilirse satir listeleri listesi. '.' = saydam."""
    out = []
    for rw in (frames or [rows]):
        w = max(len(x) for x in rw); im = Image.new('RGBA', (w, len(rw))); p = im.load()
        for y, l in enumerate(rw):
            for x, ch in enumerate(l):
                if ch != '.' and ch != ' ': p[x, y] = (*hx(pal[ch]), 255)
        if size: im = im.resize(size, Image.NEAREST)
        out.append(im)
    save_tex(name, out, time, interp)

# ---------------------------------------------------------------- kutu modelleri
FACES = ('north', 'south', 'east', 'west', 'up', 'down')
class Shape:
    """Kutular toplulugu; koordinatlar piksel. On yuz -Z (north)."""
    def __init__(s): s.b = []; s.off = (0, 0, 0)
    def box(s, x1, y1, z1, x2, y2, z2, m, rot=None, faces=None, glow=0, skip=()):
        s.b.append(dict(f=(min(x1, x2), min(y1, y2), min(z1, z2)), t=(max(x1, x2), max(y1, y2), max(z1, z2)), m=m, rot=rot, faces=faces or {}, glow=glow, skip=skip))
        return s
    def cube(s, cx, cy, cz, w, h, d, m, **k): return s.box(cx - w / 2, cy - h / 2, cz - d / 2, cx + w / 2, cy + h / 2, cz + d / 2, m, **k)
    def mirror(s, axis_x=0):
        """x ekseninde aynala (yeni Shape)."""
        n = Shape()
        for e in s.b:
            f = (2 * axis_x - e['t'][0], *e['f'][1:]); t = (2 * axis_x - e['f'][0], *e['t'][1:]); r = e['rot']
            if r: r = (r[0], r[1] if r[0] == 'x' else -r[1], (2 * axis_x - r[2][0], *r[2][1:]))
            fc = {{'east': 'west', 'west': 'east'}.get(k, k): v for k, v in e['faces'].items()}
            n.b.append({**e, 'f': f, 't': t, 'rot': r, 'faces': fc})
        return n
    def add(s, o, dx=0, dy=0, dz=0):
        for e in o.b:
            r = e['rot']; d = (dx, dy, dz)
            s.b.append({**e, 'f': tuple(a + b for a, b in zip(e['f'], d)), 't': tuple(a + b for a, b in zip(e['t'], d)),
                        'rot': (r[0], r[1], tuple(a + b for a, b in zip(r[2], d))) if r else None})
        return s
    def extent(s, p):
        m = 0
        for e in s.b:
            for i in range(3): m = max(m, abs(e['f'][i] - p[i]), abs(e['t'][i] - p[i]))
        return m

def dump(shape, center, scale, display, name):
    tex, els = {}, []
    def key(t):
        if t not in tex: assert t in TEX, t; tex[t] = 't%d' % len(tex)
        return '#' + tex[t]
    for i, e in enumerate(shape.b):
        conv = lambda v: [round((v[k] - center[k]) * scale + 8, 4) for k in range(3)]
        f, t = conv(e['f']), conv(e['t'])
        for v in f + t: assert -16.001 <= v <= 32.001, (name, f, t)
        d = [e['t'][k] - e['f'][k] for k in range(3)]; faces = {}
        for fc in FACES:
            if fc in e['skip']: continue
            w, h = (d[0], d[1]) if fc in ('north', 'south') else (d[2], d[1]) if fc in ('east', 'west') else (d[0], d[2])
            if w <= 0 or h <= 0: continue
            if fc in e['faces']: faces[fc] = {'uv': [0, 0, 16, 16], 'texture': key(e['faces'][fc])}; continue
            r = rnd('%s%d%s' % (name, i, fc)); w = min(16, max(.5, w)); h = min(16, max(.5, h))
            u, v = min(16 - w, int(r.random() * (17 - w))), min(16 - h, int(r.random() * (17 - h)))
            faces[fc] = {'uv': [u, v, round(u + w, 3), round(v + h, 3)], 'texture': key(e['m'])}
        el = {'from': f, 'to': t, 'faces': faces}
        if e['rot']:
            a, g, o = e['rot']; assert g in (-45, -22.5, 0, 22.5, 45), g
            el['rotation'] = {'angle': g, 'axis': a, 'origin': conv(o)}
        if name.startswith(TINTED):
            for v in faces.values(): v['tintindex'] = 0      # sunucu bu modeli boyayabilir (vurulunca / ofkelenince kizarir)
        if e['glow']: el['light_emission'] = e['glow']; el['shade'] = False
        els.append(el)
    m = {'gui_light': 'front' if 'firstperson_lefthand' in display else 'side', 'textures': {v: 'pisan:item/' + k for k, v in tex.items()}, 'elements': els, 'display': display}
    m['textures']['particle'] = m['textures']['t0']
    put_json('pisan/models/item/%s.json' % name, m)

def T(r=(0, 0, 0), t=(0, 0, 0), s=1):
    return {'rotation': list(r), 'translation': [max(-80, min(80, round(v, 3))) for v in t], 'scale': [round(min(4, s), 4)] * 3}

def model(name, shape, base='paper', kind='obj', gui=None, center=None, fit=None, disp=None):
    """Tek parca model. kind: tool (dik duran alet), hat (kafa pikseli; kafa x,z -4..4 y 0..8), obj (y=0 taban)."""
    lo = [min(e['f'][k] for e in shape.b) for k in range(3)]; hi = [max(e['t'][k] for e in shape.b) for k in range(3)]
    size = max(hi[k] - lo[k] for k in range(3)); mid = [(lo[k] + hi[k]) / 2 for k in range(3)]
    if kind in ('tool', 'key'):
        c, s = (0, 0, 0), 1
        d = {'thirdperson_righthand': T((0, -90, 10), (0, 4, .5), .85), 'thirdperson_lefthand': T((0, 90, -10), (0, 4, .5), .85),
             'firstperson_righthand': T((0, -90, -20), (2.2, 3.0, 0), .46), 'firstperson_lefthand': T((0, 90, 20), (2.2, 3.0, 0), .46),
             'ground': T((0, 0, 0), (0, 2, 0), .5), 'gui': T(*(gui or ((0, 0, -45), (0, 0, 0), .72))), 'fixed': T((0, 180, 45), (0, 0, 0), .8), 'head': T((0, 180, -45), (0, 13, 7), 1)}
        if kind == 'key':
            for k in ('firstperson_righthand', 'firstperson_lefthand'): d[k]['scale'] = [.26] * 3
            for k in ('thirdperson_righthand', 'thirdperson_lefthand'): d[k]['scale'] = [.5] * 3
    elif kind == 'hat':
        c, s = (0, 4, 0), 1
        k = min(1.5, 13 / size); gm = [mid[0], mid[1] - 4, mid[2]]
        d = {'head': T((0, 0, 0), (0, 0, 0), 1.6), 'ground': T((0, 0, 0), (0, 2, 0), .5), 'fixed': T((0, 180, 0), (0, 0, 0), 1),
             'gui': gui3d(gm, k, 160), 'thirdperson_righthand': T((75, 45, 0), (0, 2.5, 0), .4), 'firstperson_righthand': T((0, 45, 0), (0, 0, 0), .4)}
    else:
        c = center or (0, 8, 0); s = min(1, 23.9 / shape.extent(c))
        gm = [(mid[k] - c[k]) * s for k in range(3)]; k = 12.5 / (size * s) * (fit or 1)
        d = {'gui': gui3d(gm, k, 160), 'ground': T((0, 0, 0), (0, 2, 0), .4), 'fixed': T((0, 180, 0), (0, 0, 0), .5),
             'thirdperson_righthand': T((75, 45, 0), (0, 2.5, 0), .35), 'firstperson_righthand': T((0, 225, 0), (0, 1, 0), .22),
             'head': T((0, 0, 0), (0, 0, 0), 1)}
    d.update(disp or {}); dump(shape, c, s, d, name); MODELS.append((name, base)); SCALE[name] = 1 / s
    return 1 / s

def gui3d(gm, k, yaw):
    """Modeli menude ortalayan, hafif yandan gosteren donusum. (R = Rx*Ry)"""
    rx, ry = math.radians(25), math.radians(yaw)
    x, y, z = (v * k for v in gm)
    x2 = x * math.cos(ry) + z * math.sin(ry); z2 = -x * math.sin(ry) + z * math.cos(ry)
    y2 = y * math.cos(rx) - z2 * math.sin(rx); z3 = y * math.sin(rx) + z2 * math.cos(rx)
    return T((25, yaw, 0), (-x2, -y2, -z3), k)

class Rig:
    """Parcali model: taban (0,0,0), on yuz -Z. Parca pivotu etrafinda doner."""
    def __init__(s, name): s.name = name; s.p = []
    def part(s, name, pivot=(0, 0, 0), parent='-'):
        sh = Shape(); s.p.append((name, pivot, parent, sh)); return sh
    def done(s, icon=None, base='paper', fit=None):
        for n, pv, par, sh in s.p:
            sc = min(1, 23.9 / max(.01, sh.extent(pv)))
            dump(sh, pv, sc, {}, '%s_%s' % (s.name, n)); MODELS.append(('%s_%s' % (s.name, n), 'paper'))
            RIGS.append((s.name, n, par, pv, 1 / sc))
        if icon:
            al = Shape()
            for n, pv, par, sh in s.p: al.add(sh)
            lo = [min(e['f'][k] for e in al.b) for k in range(3)]; hi = [max(e['t'][k] for e in al.b) for k in range(3)]
            model(icon, al, base, 'obj', center=[(lo[k] + hi[k]) / 2 for k in range(3)], fit=fit)
