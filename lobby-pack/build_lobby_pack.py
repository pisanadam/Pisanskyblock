"""Pisan Games lobisi icin zorunlu kaynak paketi.

Icerik:
  * 3D portal cerceveleri (her oyun icin kendi renginde parlayan taslar) + donen, parlayan portal yuzeyi
  * 3D (kalinligi olan, kenarlikli) sunucu isimleri ve buyuk "PISAN GAMES" logosu
  * dekor: fener direkleri, havada donen kristaller
  * lobi zeminindeki bloklarin yuksek cozunurluklu (64x64) yeni dokulari

Esya modelleri ItemDisplay ile gosterilir (item_model = pisangames:<ad>), 1.21.4+ istemci ister.
Cikti: lobby-pack/PisanLobby.zip ve sha1 (stdout).
"""
import hashlib, io, json, math, os, random, zipfile
from PIL import Image, ImageDraw, ImageFilter

NS = "pisangames"
HERE = os.path.dirname(os.path.abspath(__file__))

# oyun -> (ana renk, acik renk, koyu renk, 3D isim)
GAMES = {
    "pvp":      ((235, 52, 52), (255, 150, 120), (110, 10, 20), "PvP"),
    "skyblock": ((70, 220, 90), (190, 255, 160), (20, 90, 30), "Skyblock|& SMP"),
    "sfleague": ((60, 200, 255), (170, 240, 255), (10, 70, 120), "Sports"),
    "strike":   ((255, 150, 30), (255, 220, 120), (120, 55, 0), "Strike"),
    "bedwars":  ((255, 70, 140), (255, 175, 210), (120, 10, 60), "Bed Wars"),
    "skywars":  ((255, 230, 60), (255, 250, 180), (130, 100, 0), "Sky Wars"),
    "arcade":   ((255, 120, 40), (255, 200, 140), (130, 40, 0), "Arcade"),
}
LOGO = ((190, 90, 255), (255, 170, 250), (70, 20, 120))
GOLD = ((255, 205, 80), (255, 240, 170), (150, 95, 10))

files = {}


def png(img):
    b = io.BytesIO(); img.save(b, "PNG"); return b.getvalue()


def lerp(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(len(a)))


def add_tex(path, img, mcmeta=None):
    files[f"assets/{path}.png"] = png(img)
    if mcmeta:
        files[f"assets/{path}.png.mcmeta"] = json.dumps(mcmeta).encode()


def add_item(name, elements, textures, display=None):
    m = {"textures": dict(textures, particle=list(textures.values())[0]), "elements": elements}
    if display:
        m["display"] = display
    files[f"assets/{NS}/models/item/{name}.json"] = json.dumps(m, separators=(",", ":")).encode()
    files[f"assets/{NS}/items/{name}.json"] = json.dumps(
        {"model": {"type": "minecraft:model", "model": f"{NS}:item/{name}"}}).encode()


def r3(v):
    return [round(x, 3) for x in v]


def box(fr, to, faces, shade=True, emit=0, rot=None):
    e = {"from": r3(fr), "to": r3(to), "faces": faces}
    if not shade:
        e["shade"] = False
    if emit:
        e["light_emission"] = emit
    if rot:
        e["rotation"] = rot
    return e


ALL = ("north", "south", "east", "west", "up", "down")

# ------------------------------------------------------------------ 3D yazi
FONT = {
    "A": ["01110", "10001", "10001", "11111", "10001", "10001", "10001"],
    "B": ["11110", "10001", "10001", "11110", "10001", "10001", "11110"],
    "C": ["01111", "10000", "10000", "10000", "10000", "10000", "01111"],
    "D": ["11110", "10001", "10001", "10001", "10001", "10001", "11110"],
    "E": ["11111", "10000", "10000", "11110", "10000", "10000", "11111"],
    "F": ["11111", "10000", "10000", "11110", "10000", "10000", "10000"],
    "G": ["01111", "10000", "10000", "10011", "10001", "10001", "01111"],
    "I": ["11111", "00100", "00100", "00100", "00100", "00100", "11111"],
    "K": ["10001", "10010", "10100", "11000", "10100", "10010", "10001"],
    "L": ["10000", "10000", "10000", "10000", "10000", "10000", "11111"],
    "M": ["10001", "11011", "10101", "10101", "10001", "10001", "10001"],
    "N": ["10001", "11001", "10101", "10011", "10001", "10001", "10001"],
    "O": ["01110", "10001", "10001", "10001", "10001", "10001", "01110"],
    "P": ["11110", "10001", "10001", "11110", "10000", "10000", "10000"],
    "R": ["11110", "10001", "10001", "11110", "10100", "10010", "10001"],
    "S": ["01111", "10000", "10000", "01110", "00001", "00001", "11110"],
    "T": ["11111", "00100", "00100", "00100", "00100", "00100", "00100"],
    "U": ["10001", "10001", "10001", "10001", "10001", "10001", "01110"],
    "V": ["10001", "10001", "10001", "10001", "10001", "01010", "00100"],
    "W": ["10001", "10001", "10001", "10101", "10101", "11011", "10001"],
    "Y": ["10001", "10001", "01010", "00100", "00100", "00100", "00100"],
    "&": ["01100", "10010", "10100", "01000", "10101", "10010", "01101"],
    " ": ["000", "000", "000", "000", "000", "000", "000"],
}

# kucuk harfler (9 satir: 0-6 govde, 7-8 alt uzanti g/p/y icin)
LOWER = {
    "a": [".....", ".....", ".111.", "....1", ".1111", "1...1", ".1111"],
    "b": ["1....", "1....", "1111.", "1...1", "1...1", "1...1", "1111."],
    "c": [".....", ".....", ".1111", "1....", "1....", "1....", ".1111"],
    "d": ["....1", "....1", ".1111", "1...1", "1...1", "1...1", ".1111"],
    "e": [".....", ".....", ".111.", "1...1", "11111", "1....", ".1111"],
    "g": [".....", ".....", ".1111", "1...1", "1...1", "1...1", ".1111", "....1", ".111."],
    "i": [".1.", "...", "11.", ".1.", ".1.", ".1.", "111"],
    "k": ["1...", "1...", "1..1", "1.1.", "11..", "1.1.", "1..1"],
    "l": ["11.", ".1.", ".1.", ".1.", ".1.", ".1.", "111"],
    "m": [".....", ".....", "11.1.", "1.1.1", "1.1.1", "1.1.1", "1.1.1"],
    "n": [".....", ".....", "1111.", "1...1", "1...1", "1...1", "1...1"],
    "o": [".....", ".....", ".111.", "1...1", "1...1", "1...1", ".111."],
    "p": [".....", ".....", "1111.", "1...1", "1...1", "1...1", "1111.", "1....", "1...."],
    "r": ["....", "....", "1.11", "11..", "1...", "1...", "1..."],
    "s": [".....", ".....", ".1111", "1....", ".111.", "....1", "1111."],
    "t": [".1..", ".1..", "1111", ".1..", ".1..", ".1..", "..11"],
    "u": [".....", ".....", "1...1", "1...1", "1...1", "1...1", ".1111"],
    "v": [".....", ".....", "1...1", "1...1", "1...1", ".1.1.", "..1.."],
    "w": [".....", ".....", "1...1", "1...1", "1.1.1", "1.1.1", ".1.1."],
    "y": [".....", ".....", "1...1", "1...1", "1...1", "1...1", ".1111", "....1", ".111."],
}
for _k, _g in LOWER.items():
    FONT[_k] = [r.replace(".", "0") for r in _g]
ROWS = 9
for _k in FONT:
    FONT[_k] = FONT[_k] + ["0" * len(FONT[_k][0])] * (ROWS - len(FONT[_k]))


def text_mask(text):
    rows = [""] * ROWS
    for i, ch in enumerate(text):
        g = FONT[ch]
        for r in range(ROWS):
            rows[r] += g[r] + ("0" if i < len(text) - 1 else "")
    return [[c == "1" for c in row] for row in rows]


def rects(mask):
    """Piksel maskesini az sayida dikdortgene bol (yatay kosular + ayni kosulari dikey birlestir)."""
    H, W = len(mask), len(mask[0])
    runs = {}
    for y in range(H):
        x = 0
        while x < W:
            if mask[y][x]:
                x0 = x
                while x < W and mask[y][x]:
                    x += 1
                runs.setdefault((x0, x), []).append(y)
            else:
                x += 1
    out = []
    for (x0, x1), ys in runs.items():
        ys.sort()
        start = prev = ys[0]
        for y in ys[1:]:
            if y == prev + 1:
                prev = y
                continue
            out.append((x0, start, x1, prev + 1))
            start = prev = y
        out.append((x0, start, x1, prev + 1))
    return out


def dilate(mask):
    H, W = len(mask), len(mask[0])
    out = [[False] * (W + 2) for _ in range(H + 2)]
    for y in range(H):
        for x in range(W):
            if mask[y][x]:
                for dy in (-1, 0, 1):
                    for dx in (-1, 0, 1):
                        out[y + 1 + dy][x + 1 + dx] = True
    return out


def text_texture(scheme):
    """Sutun 0-3: on yuz dikey gradyan, 4-7: yan yuzler, 8-11: kenarlik, 12-15: kenarlik yani."""
    main, light, dark = scheme[:3]
    img = Image.new("RGBA", (16, 64))
    for y in range(64):
        t = y / 63
        c = lerp(light, main, min(1, t * 1.6)) if t < 0.6 else lerp(main, lerp(main, dark, 0.45), (t - 0.6) / 0.4)
        for x in range(4):
            img.putpixel((x, y), c + (255,))
        for x in range(4, 8):
            img.putpixel((x, y), lerp(main, dark, 0.55) + (255,))
        for x in range(8, 12):
            img.putpixel((x, y), lerp((18, 14, 26), dark, 0.25 + 0.2 * t) + (255,))
        for x in range(12, 16):
            img.putpixel((x, y), (10, 8, 16, 255))
    return img


def text_model(name, lines, scheme, max_w=44.0, max_h=None, depth=3.0, cy=8.0):
    """lines: [(metin, goreli yukseklik)]. Merkez (8,8,8); on yuz +z (guney)."""
    tex = f"{NS}:item/text_{name}"
    add_tex(f"{NS}/textures/item/text_{name}", text_texture(scheme))
    masks = [(text_mask(t), h) for t, h in lines]
    gap = 2.0
    # piksel boyu: her satir genislige sigsin
    unit = min(max_w / (len(m[0]) + 2) / h for m, h in masks)
    total_h = sum(ROWS * unit * h for _, h in masks) + gap * (len(masks) - 1)
    if max_h and total_h > max_h:
        unit *= max_h / total_h
        total_h = max_h
    els = []
    y_top = cy + total_h / 2
    for m, h in masks:
        u = unit * h
        W = len(m[0])
        x_left = 8 - W * u / 2
        zf = 8 + depth / 2
        lh = ROWS * u
        for (x0, y0, x1, y1) in rects(m):
            fx0, fx1 = x_left + x0 * u, x_left + x1 * u
            fy1, fy0 = y_top - y0 * u, y_top - y1 * u
            v0 = min(15.5, y0 / 7 * 16); v1 = min(16, max(v0 + 0.5, y1 / 7 * 16))
            front = {"uv": [0.5, round(v0, 3), 3.5, round(v1, 3)], "texture": "#t"}
            side = {"uv": [4.5, round(v0, 3), 7.5, round(v1, 3)], "texture": "#t"}
            els.append(box([fx0, fy0, zf - depth], [fx1, fy1, zf],
                           {"south": front, "north": dict(front), "east": side, "west": side,
                            "up": {"uv": [4.5, 0.5, 7.5, 1], "texture": "#t"},
                            "down": {"uv": [4.5, 15, 7.5, 15.5], "texture": "#t"}}))
        # kenarlik: bir piksel genisletilmis koyu katman, harflerin biraz arkasinda
        d = dilate(m)
        for (x0, y0, x1, y1) in rects(d):
            fx0, fx1 = x_left + (x0 - 1) * u, x_left + (x1 - 1) * u
            fy1, fy0 = y_top - (y0 - 1) * u, y_top - (y1 - 1) * u
            f = {"uv": [8.5, 4, 11.5, 12], "texture": "#t"}
            s = {"uv": [12.5, 4, 15.5, 12], "texture": "#t"}
            els.append(box([fx0, fy0, zf - depth - 1.0], [fx1, fy1, zf - depth * 0.55],
                           {"south": f, "north": f, "east": s, "west": s, "up": s, "down": s}))
        y_top -= lh + gap
    add_item(name, els, {"t": tex})
    return els


# ------------------------------------------------------------------ portal
def noise_tex(size, base, var, seed, spots=None):
    rnd = random.Random(seed)
    img = Image.new("RGB", (size, size), base)
    px = img.load()
    for y in range(size):
        for x in range(size):
            n = rnd.uniform(-var, var)
            px[x, y] = tuple(max(0, min(255, int(c + n))) for c in base)
    return img.filter(ImageFilter.GaussianBlur(0.6))


def frame_texture(game_col):
    """64x64: [0-32]x[0-32] koyu tas, [32-64]x[0-32] altin, [0-32]x[32-64] parlak tas, [32-64]x[32-64] koyu metal."""
    img = Image.new("RGBA", (64, 64))
    stone = noise_tex(32, (46, 40, 60), 9, 1)
    # tas uzerine ince oyma cizgileri
    d = ImageDraw.Draw(stone)
    for i in range(0, 32, 8):
        d.line([(0, i), (31, i)], fill=(36, 31, 48))
    d.rectangle([0, 0, 31, 31], outline=(70, 62, 92))
    img.paste(stone, (0, 0))
    gold = Image.new("RGB", (32, 32))
    for y in range(32):
        for x in range(32):
            t = (math.sin((x + y) * 0.35) + 1) / 2
            gold.putpixel((x, y), lerp(GOLD[2], GOLD[1], 0.35 + 0.5 * t))
    img.paste(gold, (32, 0))
    gem = Image.new("RGB", (32, 32))
    main, light, dark = game_col[:3]
    for y in range(32):
        for x in range(32):
            r = math.hypot(x - 15.5, y - 15.5) / 22
            gem.putpixel((x, y), lerp(light, main, min(1, r * 1.4)))
    img.paste(gem, (0, 32))
    metal = noise_tex(32, (28, 26, 36), 5, 7)
    dm = ImageDraw.Draw(metal)
    dm.rectangle([0, 0, 31, 31], outline=(60, 56, 78))
    for (x, y) in ((3, 3), (28, 3), (3, 28), (28, 28)):
        dm.ellipse([x - 1, y - 1, x + 1, y + 1], fill=(120, 116, 140))
    img.paste(metal, (32, 32))
    return img


STONE = [0.5, 0.5, 7.5, 7.5]
GOLDUV = [8.5, 0.5, 15.5, 7.5]
GEM = [0.5, 8.5, 7.5, 15.5]
METAL = [8.5, 8.5, 15.5, 15.5]


def fx(uv, shade=True, emit=0):
    return {f: {"uv": uv, "texture": "#f"} for f in ALL}


def frame_model(key, col):
    add_tex(f"{NS}/textures/item/frame_{key}", frame_texture(col))
    E = []
    st = fx(STONE); gd = fx(GOLDUV); gm = fx(GEM); mt = fx(METAL)
    # kaideler
    E.append(box([-16, -16, 3], [-3, -13, 13], mt))
    E.append(box([19, -16, 3], [32, -13, 13], mt))
    # sutunlar
    E.append(box([-14, -13, 4], [-5, 22, 12], st))
    E.append(box([21, -13, 4], [30, 22, 12], st))
    # sutun altin seritleri (on + arka)
    for zf, zb in ((12, 12.6), (3.4, 4)):
        E.append(box([-13, -12, zf], [-12, 21, zb], gd))
        E.append(box([-7, -12, zf], [-6, 21, zb], gd))
        E.append(box([22, -12, zf], [23, 21, zb], gd))
        E.append(box([28, -12, zf], [29, 21, zb], gd))
    # ust kemer + kademeler
    E.append(box([-16, 22, 3], [32, 29, 13], st))
    E.append(box([-16, 29, 3.5], [32, 31, 12.5], gd))
    E.append(box([-5, 17, 4.5], [0, 22, 11.5], st))
    E.append(box([16, 17, 4.5], [21, 22, 11.5], st))
    # tepe tasi (parlayan oyun rengi tas)
    E.append(box([4, 23, 2.4], [12, 31.5, 13.6], gd))
    E.append(box([5.5, 24.5, 2], [10.5, 30, 14], {f: {"uv": GEM, "texture": "#f"} for f in ALL}, shade=False, emit=15))
    # sutunlardaki parlayan rune taslari
    for x0 in (-11, 24):
        for y0 in (-6, 4, 14):
            E.append(box([x0, y0, 3.5], [x0 + 3, y0 + 3, 12.5], {f: {"uv": GEM, "texture": "#f"} for f in ALL},
                         shade=False, emit=12))
    # portal yuzeyi (donen, parlayan, yari saydam)
    p = {"uv": [0, 0, 16, 16], "texture": "#p"}
    E.append(box([-5, -13, 8], [21, 17, 8], {"north": p, "south": dict(p)}, shade=False, emit=15))
    p2 = {"uv": [3, 0, 13, 3], "texture": "#p"}
    E.append(box([0, 17, 8], [16, 22, 8], {"north": p2, "south": dict(p2)}, shade=False, emit=15))
    add_item(f"portal_{key}", E, {"f": f"{NS}:item/frame_{key}", "p": f"{NS}:item/swirl_{key}"})


def swirl_texture(col, frames=32, S=64):
    main, light, dark = col[:3]
    sheet = Image.new("RGBA", (S, S * frames))
    rnd = random.Random(5)
    stars = [(rnd.uniform(0, 1), rnd.uniform(0, 2 * math.pi), rnd.uniform(0.4, 1)) for _ in range(40)]
    for f in range(frames):
        ph = f / frames * 2 * math.pi
        img = Image.new("RGBA", (S, S))
        px = img.load()
        for y in range(S):
            for x in range(S):
                dx, dy = (x - S / 2 + 0.5) / (S / 2), (y - S / 2 + 0.5) / (S / 2)
                r = math.hypot(dx, dy)
                a = math.atan2(dy, dx)
                band = (math.sin(a * 3 + r * 9 - ph * 3) + 1) / 2
                band2 = (math.sin(a * 5 - r * 13 + ph * 2) + 1) / 2
                v = 0.55 * band + 0.45 * band2
                core = max(0, 1 - r * 1.25)
                c = lerp(dark, main, v)
                c = lerp(c, light, min(1, core * 1.2 + 0.25 * v * v))
                alpha = int(150 + 90 * v + 15 * core)
                px[x, y] = c + (min(255, alpha),)
        d = ImageDraw.Draw(img)
        for (rr, aa, br) in stars:
            rad = (rr + f / frames) % 1
            ang = aa - rad * 4
            sx, sy = S / 2 + math.cos(ang) * rad * S * 0.55, S / 2 + math.sin(ang) * rad * S * 0.55
            c = lerp(light, (255, 255, 255), br)
            d.point((sx, sy), fill=c + (255,))
        sheet.paste(img, (0, f * S))
    return sheet


# ------------------------------------------------------------------ dekor
def lamp_model():
    add_tex(f"{NS}/textures/item/lamp", frame_texture(LOGO))
    st = {f: {"uv": METAL, "texture": "#f"} for f in ALL}
    gd = {f: {"uv": GOLDUV, "texture": "#f"} for f in ALL}
    gm = {f: {"uv": GEM, "texture": "#f"} for f in ALL}
    E = [
        box([3, -16, 3], [13, -13, 13], st),
        box([4.5, -13, 4.5], [11.5, -11, 11.5], gd),
        box([6.5, -11, 6.5], [9.5, 22, 9.5], st),
        box([6, 0, 6], [10, 1.2, 10], gd),
        box([6, 12, 6], [10, 13.2, 10], gd),
        box([4, 22, 4], [12, 23.5, 12], gd),
        box([5, 23.5, 5], [11, 30, 11], gm, shade=False, emit=15),
        box([4, 30, 4], [12, 31.5, 12], gd),
        box([7, 31.5, 7], [9, 32, 9], gd),
    ]
    add_item("lamp", E, {"f": f"{NS}:item/lamp"})


def crystal_model(key, col):
    add_tex(f"{NS}/textures/item/crystal_{key}", frame_texture(col))
    gm = {f: {"uv": GEM, "texture": "#f"} for f in ALL}
    E = []
    # ucgen prizma gorunumu icin y ekseni etrafinda donuk 3 ince kutu, ust/alt sivri
    for ang in (-45, 0, 45):
        E.append(box([5, 2, 5], [11, 14, 11], gm, shade=False, emit=14,
                     rot={"angle": ang if ang else 0, "axis": "y", "origin": [8, 8, 8]}))
    for ang in (-45, 0, 45):
        E.append(box([6, 14, 6], [10, 18, 10], gm, shade=False, emit=14, rot={"angle": ang, "axis": "y", "origin": [8, 8, 8]}))
        E.append(box([6, -2, 6], [10, 2, 10], gm, shade=False, emit=14, rot={"angle": ang, "axis": "y", "origin": [8, 8, 8]}))
    E.append(box([7, 18, 7], [9, 21, 9], gm, shade=False, emit=14))
    E.append(box([7, -5, 7], [9, -2, 9], gm, shade=False, emit=14))
    add_item(f"crystal_{key}", E, {"f": f"{NS}:item/crystal_{key}"})


# ------------------------------------------------------------------ blok dokulari (64x64)
def marble():
    rnd = random.Random(11)
    img = Image.new("RGB", (64, 64), (236, 234, 240))
    px = img.load()
    for y in range(64):
        for x in range(64):
            v = math.sin(x * 0.11 + math.sin(y * 0.07) * 3 + rnd.uniform(-0.2, 0.2)) * 0.5 + 0.5
            c = lerp((242, 240, 246), (214, 210, 224), v ** 6)
            px[x, y] = c
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 63, 63], outline=(196, 190, 210))
    d.line([(1, 1), (62, 1)], fill=(252, 252, 255)); d.line([(1, 1), (1, 62)], fill=(252, 252, 255))
    return img


def purpur():
    img = Image.new("RGB", (64, 64))
    px = img.load()
    for y in range(64):
        for x in range(64):
            px[x, y] = lerp((52, 26, 84), (34, 16, 58), (x + y) / 126)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 63, 63], outline=(22, 10, 38))
    d.rectangle([6, 6, 57, 57], outline=(196, 96, 255))
    d.rectangle([7, 7, 56, 56], outline=(120, 50, 180))
    for (x, y) in ((6, 6), (57, 6), (6, 57), (57, 57)):
        d.rectangle([x - 2, y - 2, x + 2, y + 2], fill=(255, 190, 255))
    return img


def dark_panel():
    img = noise_tex(64, (34, 32, 42), 4, 3)
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 63, 63], outline=(18, 16, 24))
    d.line([(0, 31), (63, 31)], fill=(20, 18, 26)); d.line([(31, 0), (31, 63)], fill=(20, 18, 26))
    d.line([(0, 32), (63, 32)], fill=(62, 58, 76)); d.line([(32, 0), (32, 63)], fill=(62, 58, 76))
    for (x, y) in ((4, 4), (59, 4), (4, 59), (59, 59), (27, 27), (36, 36), (27, 36), (36, 27)):
        d.ellipse([x - 1.5, y - 1.5, x + 1.5, y + 1.5], fill=(110, 104, 130))
    return img


def neon_trim():
    img = Image.new("RGB", (64, 64))
    for y in range(64):
        for x in range(64):
            e = min(x, y, 63 - x, 63 - y)
            t = max(0, 1 - e / 10)
            img.putpixel((x, y), lerp((72, 22, 120), (230, 140, 255), t ** 2))
    return img


def amethyst():
    img = Image.new("RGB", (64, 64))
    px = img.load()
    rnd = random.Random(4)
    pts = [(rnd.uniform(0, 64), rnd.uniform(0, 64)) for _ in range(14)]
    cols = [lerp((120, 70, 200), (220, 170, 255), rnd.random()) for _ in pts]
    for y in range(64):
        for x in range(64):
            ds = sorted((math.hypot(x - a, y - b), i) for i, (a, b) in enumerate(pts))
            c = cols[ds[0][1]]
            if ds[1][0] - ds[0][0] < 1.2:
                c = (250, 220, 255)
            px[x, y] = c
    return img


def emblem():
    img = Image.new("RGB", (64, 64))
    for y in range(64):
        for x in range(64):
            r = math.hypot(x - 31.5, y - 31.5) / 45
            img.putpixel((x, y), lerp((255, 240, 255), (150, 70, 230), min(1, r)))
    d = ImageDraw.Draw(img)
    d.ellipse([6, 6, 57, 57], outline=(255, 255, 255), width=2)
    m = text_mask("P")
    for y in range(7):
        for x in range(5):
            if m[y][x]:
                d.rectangle([17 + x * 6, 11 + y * 6, 22 + x * 6, 16 + y * 6], fill=(90, 20, 160))
    return img


def glass():
    img = Image.new("RGBA", (64, 64), (160, 90, 230, 50))
    d = ImageDraw.Draw(img)
    d.rectangle([0, 0, 63, 63], outline=(230, 150, 255, 255), width=3)
    d.line([(10, 54), (54, 10)], fill=(255, 255, 255, 70), width=2)
    return img


# ------------------------------------------------------------------ portal ustu 3D simgeler
ICOL = {
    "steel": (205, 214, 226), "steel_d": (130, 140, 156), "edge": (245, 250, 255),
    "gold": (250, 196, 64), "gold_d": (176, 120, 24), "grip": (92, 54, 30), "ruby": (230, 40, 60),
    "grass": (96, 196, 70), "grass_d": (60, 140, 44), "dirt": (134, 92, 58), "dirt_d": (96, 64, 40),
    "stone": (120, 118, 128), "stone_d": (84, 82, 92), "log": (110, 76, 44), "leaf": (54, 160, 60), "leaf_l": (110, 210, 90),
    "white": (240, 240, 244), "black": (30, 30, 36), "gun": (52, 54, 62), "gun_d": (34, 35, 42),
    "wood": (150, 92, 48), "lens": (90, 200, 255),
    "w1": (252, 252, 255), "w2": (232, 234, 240), "w3": (206, 208, 218), "w4": (176, 178, 190),
    "b1": (58, 58, 66), "b2": (34, 34, 40), "b3": (18, 18, 22),
    "red": (220, 40, 50), "red_d": (150, 20, 30), "red_l": (250, 90, 90), "wool": (245, 245, 250),
    "chest": (170, 112, 50), "chest_d": (110, 70, 30), "lock": (220, 220, 230), "cloud": (235, 245, 255),
    "tnt": (210, 50, 40), "tnt_d": (150, 30, 25), "tnt_w": (235, 235, 230), "fuse": (60, 60, 60), "spark": (255, 230, 90),
    "snow": (245, 250, 255), "snow_d": (200, 215, 230),
}
INAMES = list(ICOL)


def icon_texture():
    img = Image.new("RGBA", (32, 32))
    for i, n in enumerate(INAMES):
        x0, y0 = (i % 8) * 4, (i // 8) * 4
        for x in range(4):
            for y in range(4):
                img.putpixel((x0 + x, y0 + y), ICOL[n] + (255,))
    return img


def iuv(c):
    i = INAMES.index(c)
    x0, y0 = (i % 8) * 2, (i // 8) * 2
    return [x0 + 0.5, y0 + 0.5, x0 + 1.5, y0 + 1.5]


def ib(fr, to, c, top=None, rot=None, emit=0):
    f = {k: {"uv": iuv(c), "texture": "#i"} for k in ALL}
    if top:
        f["up"] = {"uv": iuv(top), "texture": "#i"}
    return box(fr, to, f, rot=rot, emit=emit, shade=not emit)


def icon_sword():
    E = [
        ib([7, 4, 7], [9, 30, 9], "steel"),               # bicak
        ib([6.5, 6, 7.5], [9.5, 28, 8.5], "steel_d"),     # bicak yanlari
        ib([7.5, 4, 6.6], [8.5, 29, 9.4], "edge"),        # orta cizgi
        ib([7.5, 30, 7.5], [8.5, 31.5, 8.5], "edge"),     # uc
        ib([2, 2, 6.5], [14, 4, 9.5], "gold", top="gold_d"),   # balcak
        ib([1, 1.5, 7], [3, 4.5, 9], "gold_d"), ib([13, 1.5, 7], [15, 4.5, 9], "gold_d"),
        ib([7, -8, 7], [9, 2, 9], "grip"),                # kabza
        ib([6.5, -6, 6.5], [9.5, -5, 9.5], "gold"), ib([6.5, -2, 6.5], [9.5, -1, 9.5], "gold"),
        ib([6, -11, 6], [10, -8, 10], "gold_d"),          # topuz
        ib([6.8, -10.6, 5.6], [9.2, -8.4, 10.4], "ruby", emit=10),
    ]
    return E


def icon_island():
    E = [
        ib([-6, 8, -6], [22, 12, -6 + 28], "dirt", top="grass"),
        ib([-6, 11, -6], [22, 12.6, 22], "grass"),
        ib([-3, 3, -3], [19, 8, 19], "dirt_d"),
        ib([1, -2, 1], [15, 3, 15], "stone"),
        ib([4, -7, 4], [12, -2, 12], "stone_d"),
        ib([6.5, -11, 6.5], [9.5, -7, 9.5], "stone_d"),
        # agac
        ib([10, 12.6, 0], [13, 22, 3], "log"),
        ib([5, 20, -5], [18, 26, 8], "leaf", top="leaf_l"),
        ib([7.5, 26, -2.5], [15.5, 29, 5.5], "leaf_l"),
        # cimen ustunde kucuk ev/blok
        ib([-3, 12.6, 12], [3, 16.6, 18], "wood", top="grass_d"),
    ]
    return E


def icon_ball():
    """Futbol topu: 7 dilimli, her dilim 16 kenarli (y etrafinda 0/22.5/45/67.5 donuk 4 kutu).
    Isik modele islenir (shade kapali): beyaz kalir, yuvarlak gorunur. Siyah yamalar dilimler
    arasinda kaydirilarak klasik siyah-beyaz top deseni verir."""
    E = []
    R = 7.5
    n = 7
    h = 2 * R / n
    black_rows = {1: 0, 3: 2, 5: 0}
    faces = {"north": (0, -1), "east": (1, 0), "south": (0, 1), "west": (-1, 0)}
    L = (-0.3, 0.55, 0.78)          # isik: ust-on (top donmez, on yuzu (+z) izleyiciye bakar)
    ln = math.sqrt(sum(c * c for c in L)); L = tuple(c / ln for c in L)

    def tone(nx, ny, nz, blk):
        d = max(0.0, nx * L[0] + ny * L[1] + nz * L[2])
        lv = 0.42 + 0.58 * d
        if blk:
            return "b1" if lv > 0.75 else "b2" if lv > 0.5 else "b3"
        return "w1" if lv > 0.8 else "w2" if lv > 0.6 else "w3" if lv > 0.42 else "w4"

    for k in range(n):
        y0 = 8 - R + k * h
        y1 = y0 + h
        ym = (y0 + y1) / 2
        r = math.sqrt(max(0.0, R * R - (ym - 8) ** 2)) * 1.02
        ny = (ym - 8) / R
        nh = math.sqrt(max(0.0, 1 - ny * ny))
        for j, ang in enumerate((0, 22.5, 45, 67.5)):
            f = {}
            for fi, (fn, (fx_, fz_)) in enumerate(faces.items()):
                t = math.radians(ang)
                # Minecraft y-donusu: (x,z) -> (x cos + z sin, -x sin + z cos)
                rx, rz = fx_ * math.cos(t) + fz_ * math.sin(t), -fx_ * math.sin(t) + fz_ * math.cos(t)
                facet = j + 4 * fi
                blk = k in black_rows and (facet + black_rows[k]) % 4 == 0
                f[fn] = {"uv": iuv(tone(rx * nh, ny, rz * nh, blk)), "texture": "#i"}
            cap = (k in (0, n - 1) and j == 0)
            f["up"] = {"uv": iuv(tone(0, 1, 0, cap and k == n - 1)), "texture": "#i"}
            f["down"] = {"uv": iuv(tone(0, -1, 0, cap and k == 0)), "texture": "#i"}
            e = box([8 - r, y0, 8 - r], [8 + r, y1, 8 + r], f, shade=False)
            if ang:
                e["rotation"] = {"angle": ang, "axis": "y", "origin": [8, 8, 8]}
            E.append(e)
    return E


def icon_rifle():
    # namlu +x yonunde, yandan bakildiginda (+z on yuz) tanitici siluet
    E = [
        ib([-14, 4, 6], [-4, 9, 10], "wood"),            # dipcik
        ib([-14, 2, 6.5], [-11, 9, 9.5], "wood"),
        ib([-4, 6, 6], [12, 12, 10], "gun", top="gun_d"),  # govde
        ib([12, 8.5, 7], [30, 10.5, 9], "gun_d"),         # namlu
        ib([27, 8, 6.5], [31, 11, 9.5], "gun"),           # namlu agzi
        ib([12, 6, 6.5], [22, 8.5, 9.5], "wood"),         # el kundagi
        ib([4, -4, 6.8], [8, 6, 9.2], "gun_d", rot={"angle": 22.5, "axis": "z", "origin": [6, 6, 8]}),  # sarjor
        ib([-3, 1, 7], [0, 6, 9], "gun_d"),               # tabanca kabzasi
        ib([0, 3, 7.4], [3, 4, 8.6], "gun_d"),            # tetik korkulugu
        ib([0, 12, 7], [10, 15, 9], "gun_d"),             # durbun
        ib([-1, 12.5, 7.2], [0, 14.5, 8.8], "lens", emit=12), ib([10, 12.5, 7.2], [11, 14.5, 8.8], "lens", emit=12),
        ib([3, 11.8, 7.5], [6, 12.2, 8.5], "gun"),
    ]
    return E


def icon_bed():
    # yandan bakilan yatak: sol yastik, sag kirmizi yorgan, ahsap ayaklar
    return [
        ib([-6, 2, 3], [22, 6, 13], "wood", top="chest"),          # govde
        ib([-6, -2, 3], [-3, 2, 6], "chest_d"), ib([19, -2, 3], [22, 2, 6], "chest_d"),
        ib([-6, -2, 10], [-3, 2, 13], "chest_d"), ib([19, -2, 10], [22, 2, 13], "chest_d"),
        ib([-6, 6, 3], [22, 9, 13], "wool"),                        # silte
        ib([3, 6.2, 2.6], [22.4, 10, 13.4], "red", top="red_l"),    # yorgan
        ib([3, 6.2, 2.4], [22.6, 7.2, 13.6], "red_d"),
        ib([-4, 9, 4.5], [2, 12, 11.5], "wool", top="w1"),          # yastik
        ib([-7, 2, 2.5], [-5, 16, 13.5], "chest_d", top="chest"),   # bas tahtasi
    ]


def icon_sky():
    # havada kucuk ada + sandik + saplanmis altin kilic + bulut
    return [
        ib([-2, 6, 0], [18, 10, 16], "dirt", top="grass"),
        ib([2, 1, 4], [14, 6, 12], "stone"),
        ib([5, -4, 6], [11, 1, 10], "stone_d"),
        ib([1, 10, 3], [9, 16, 11], "chest", top="chest_d"),         # sandik
        ib([1, 13.5, 2.6], [9, 14.2, 11.4], "chest_d"),
        ib([4.3, 11.8, 2.4], [5.7, 14, 3.2], "lock", emit=8),
        ib([13, 10, 7], [14.6, 24, 8.6], "gold"),                    # kilic bicagi
        ib([10.5, 14, 6.5], [17, 15.5, 9], "gold_d"),                # balcak
        ib([13.2, 10, 6.6], [14.4, 13.5, 9], "grip"),
        ib([-10, 18, 2], [-2, 21, 10], "cloud", emit=6), ib([-12, 17, 4], [-6, 19.5, 8], "cloud", emit=6),
        ib([20, -2, 4], [27, 1, 11], "cloud", emit=6),
    ]


def icon_arcade():
    # TNT blogu (beyaz bant) + yanan fitil + yaninda kartopu
    return [
        ib([-2, 0, 2], [12, 14, 16], "tnt", top="tnt_d"),
        ib([-2.2, 5, 1.8], [12.2, 9, 16.2], "tnt_w"),
        ib([4, 14, 8], [6, 18, 10], "fuse"),
        ib([3.5, 18, 7.5], [6.5, 21, 10.5], "spark", emit=15),
        ib([14, 0, 6], [20, 6, 12], "snow", top="snow"),
        ib([14.5, 0.5, 5.6], [19.5, 5.5, 12.4], "snow_d"),
    ]


def icon_models():
    add_tex(f"{NS}/textures/item/icons", icon_texture())
    for key, fn in (("pvp", icon_sword), ("skyblock", icon_island), ("sfleague", icon_ball), ("strike", icon_rifle),
                    ("bedwars", icon_bed), ("skywars", icon_sky), ("arcade", icon_arcade)):
        add_item(f"icon_{key}", fn(), {"i": f"{NS}:item/icons"})


def build():
    for key, col in GAMES.items():
        frame_model(key, col)
        add_tex(f"{NS}/textures/item/swirl_{key}", swirl_texture(col),
                {"animation": {"frametime": 2, "interpolate": True}})
        parts = col[3].split("|")
        if len(parts) == 1:
            text_model(f"name_{key}", [(parts[0], 1.0)], col, max_w=46, max_h=17)
        else:
            # iki satir: ust satir buyuk, alt satir kucuk; alt kenar tek satirli isimlerle ayni hizada
            text_model(f"name_{key}", [(parts[0], 1.0), (parts[1], 0.75)], col, max_w=46, max_h=28, cy=12.0)
        crystal_model(key, col)
    text_model("logo", [("Pisan", 1.0), ("Games", 0.7)], LOGO, max_w=46, depth=4.0)
    lamp_model()
    icon_models()
    crystal_model("logo", LOGO)
    blk = "minecraft/textures/block/"
    add_tex(blk + "quartz_block_bottom", marble())
    add_tex(blk + "purpur_block", purpur())
    add_tex(blk + "polished_blackstone_bricks", dark_panel())
    add_tex(blk + "purple_concrete", neon_trim())
    add_tex(blk + "amethyst_block", amethyst())
    add_tex(blk + "sea_lantern", emblem(), {"animation": {"frametime": 100}})
    add_tex(blk + "purple_stained_glass", glass())
    files["pack.mcmeta"] = json.dumps({"pack": {
        "pack_format": 46, "supported_formats": [46, 120], "min_format": 46, "max_format": 120,
        "description": "§d§lPISAN GAMES §f3D lobi"}}, indent=1).encode()
    icon = Image.new("RGB", (64, 64))
    icon.paste(emblem())
    files["pack.png"] = png(icon)
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        for p in sorted(files):
            zi = zipfile.ZipInfo(p, (2024, 1, 1, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, files[p])
    data = buf.getvalue()
    out = os.path.join(HERE, "PisanLobby.zip")
    open(out, "wb").write(data)
    sha = hashlib.sha1(data).hexdigest()
    open(os.path.join(HERE, "sha1.txt"), "w").write(sha + "\n")
    print(out, len(data), sha)


if __name__ == "__main__":
    build()
