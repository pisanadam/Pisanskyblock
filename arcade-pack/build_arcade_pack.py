"""Pisan Arcade bekleme lobisi icin 3D kaynak paketi (istege bagli).

Icerik (esya modelleri, ad alani pisanarcade, ItemDisplay + item_model ile gosterilir, 1.21.4+):
  * 3D "Pisan Arcade" logosu
  * her mini oyun icin 3D isim (TNT Run, Spleef, Blok Partisi, Kartopu) ve donen 3D simge
  * oyun renginde kristaller, fenerler, NPC kaidelerinin uzerinde parlayan halka

Lobi paketinin (lobby-pack/build_lobby_pack.py) yazi/model yardimcilarini kullanir.
Cikti: arcade-pack/PisanArcade.zip ve sha1 (stdout).
"""
import hashlib, importlib.util, io, json, os, zipfile
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
_spec = importlib.util.spec_from_file_location("lobbypack", os.path.join(HERE, "..", "lobby-pack", "build_lobby_pack.py"))
L = importlib.util.module_from_spec(_spec)
_spec.loader.exec_module(L)

L.NS = NS = "pisanarcade"
L.files.clear()
files = L.files
box, ib, ALL = L.box, L.ib, L.ALL

# eksik kucuk harfler (Spleef, Kartopu)
for k, g in {
    "p": [".....", ".....", "1111.", "1...1", "1...1", "1...1", "1111.", "1....", "1...."],
    "f": ["..11", ".1..", "1111", ".1..", ".1..", ".1..", ".1.."],
    "h": ["1....", "1....", "1111.", "1...1", "1...1", "1...1", "1...1"],
}.items():
    rows = [r.replace(".", "0") for r in g]
    L.FONT[k] = rows + ["0" * len(rows[0])] * (L.ROWS - len(rows))

# oyun -> (ana, acik, koyu, isim satirlari)
GAMES = {
    "tntrun":     ((235, 60, 45), (255, 170, 130), (110, 15, 10), ["TNT Run"]),
    "spleef":     ((90, 200, 255), (215, 245, 255), (20, 80, 140), ["Spleef"]),
    "blockparty": ((235, 80, 220), (255, 180, 245), (100, 20, 110), ["Blok", "Partisi"]),
    "kartopu":    ((120, 230, 255), (235, 252, 255), (30, 110, 150), ["Kartopu"]),
}
LOGO = ((255, 140, 40), (255, 215, 140), (130, 45, 0))

# simge renk paleti: lobi paletine disko renkleri ekle
for n, c in {"pink": (255, 80, 200), "lime": (120, 240, 60), "cyan": (40, 220, 240), "yellow": (255, 230, 60),
             "orange": (255, 140, 30), "purple": (150, 70, 240), "shovel": (90, 220, 230), "shovel_d": (40, 150, 170),
             "note": (255, 255, 255)}.items():
    L.ICOL[n] = c
L.INAMES[:] = list(L.ICOL)


def icon_tntrun():
    # TNT blogu + yanan fitil + kirilan zemin parcalari
    return [
        ib([1, 2, 1], [15, 16, 15], "tnt", top="tnt_d"),
        ib([0.8, 7, 0.8], [15.2, 11, 15.2], "tnt_w"),
        ib([7, 16, 7], [9, 21, 9], "fuse"),
        ib([6.5, 21, 6.5], [9.5, 24, 9.5], "spark", emit=15),
        ib([-6, -2, 3], [-1, 1, 8], "stone", top="grass"),
        ib([17, -4, 9], [22, -1, 14], "stone", top="grass"),
        ib([-3, -7, 10], [1, -4, 14], "dirt_d"),
    ]


def icon_spleef():
    # kar blogu + capraz elmas kurek
    rot = {"angle": 45, "axis": "z", "origin": [8, 8, 8]}
    return [
        ib([0, -2, 2], [12, 10, 14], "snow", top="snow"),
        ib([-0.2, -2, 1.8], [12.2, 2, 14.2], "snow_d"),
        ib([7.2, 0, 7.2], [8.8, 22, 8.8], "grip", rot=rot),           # sap
        ib([5.5, 20, 6.5], [10.5, 28, 9.5], "shovel", rot=rot),       # kurek
        ib([6.3, 26, 6.6], [9.7, 29.5, 9.4], "shovel_d", rot=rot),
    ]


def icon_blockparty():
    # renkli 3x3 dans zemini + uzerinde nota
    cols = ["pink", "lime", "cyan", "yellow", "orange", "purple", "red", "lime", "cyan"]
    E = []
    for i, c in enumerate(cols):
        x, z = (i % 3) * 6 - 1, (i // 3) * 6 - 1
        E.append(ib([x, 0, z], [x + 5.6, 3, z + 5.6], c, emit=10))
    E += [
        ib([9, 4, 7], [10.4, 20, 8.4], "note", emit=12),               # nota sapi
        ib([5, 3.5, 6.2], [10.4, 7.5, 9.2], "note", emit=12),          # nota basi
        ib([10.4, 16, 7], [14.5, 20, 8.4], "note", emit=12),           # bayrak
    ]
    return E


def icon_kartopu():
    # kartopu yigini (kutulardan yuvarlak)
    def ball(cx, cy, cz, r):
        return [ib([cx - r, cy - r * 0.7, cz - r * 0.7], [cx + r, cy + r * 0.7, cz + r * 0.7], "snow"),
                ib([cx - r * 0.7, cy - r, cz - r * 0.7], [cx + r * 0.7, cy + r, cz + r * 0.7], "snow"),
                ib([cx - r * 0.7, cy - r * 0.7, cz - r], [cx + r * 0.7, cy + r * 0.7, cz + r], "snow_d")]
    return ball(3, 3, 8, 4) + ball(12, 3, 8, 4) + ball(7.5, 10, 8, 4) + [
        ib([16, 14, 7], [19, 17, 10], "snow", emit=6), ib([20, 17, 7.5], [22, 19, 9.5], "snow_d")]  # ucan kartopu


def ring_model(key, col):
    # NPC kaidesi etrafinda parlayan halka (ust yuzde ince kenar)
    L.add_tex(f"{NS}/textures/item/ring_{key}", L.frame_texture(col))
    gm = {f: {"uv": L.GEM, "texture": "#f"} for f in ALL}
    gd = {f: {"uv": L.GOLDUV, "texture": "#f"} for f in ALL}
    E = [
        box([-8, 0, -8], [24, 1.2, -6.5], gd), box([-8, 0, 22.5], [24, 1.2, 24], gd),
        box([-8, 0, -6.5], [-6.5, 1.2, 22.5], gd), box([22.5, 0, -6.5], [24, 1.2, 22.5], gd),
        box([-6.5, 0.2, -6.5], [22.5, 0.8, -5.5], gm, shade=False, emit=15),
        box([-6.5, 0.2, 21.5], [22.5, 0.8, 22.5], gm, shade=False, emit=15),
        box([-6.5, 0.2, -5.5], [-5.5, 0.8, 21.5], gm, shade=False, emit=15),
        box([21.5, 0.2, -5.5], [22.5, 0.8, 21.5], gm, shade=False, emit=15),
    ]
    L.add_item(f"ring_{key}", E, {"f": f"{NS}:item/ring_{key}"})


# ------------------------------------------------------------------ araba yarisi: govde (boyanabilir) + teker
CCOL = {
    "body": (255, 255, 255), "body_d": (200, 200, 200), "glass": (40, 60, 85), "black": (22, 22, 26),
    "chrome": (210, 215, 222), "light": (255, 250, 215), "tail": (235, 30, 30), "inside": (55, 55, 60),
    "tire": (30, 30, 32), "rim": (185, 190, 198), "amber": (255, 160, 30), "white": (245, 245, 245),
    "mud": (110, 80, 50), "carbon": (45, 45, 50), "plate": (250, 215, 60), "hub": (220, 40, 40),
}
CNAMES = list(CCOL)
TINTED = {"body", "body_d"}


def car_texture():
    img = Image.new("RGBA", (16, 16))
    for i, n in enumerate(CNAMES):
        x0, y0 = (i % 4) * 4, (i // 4) * 4
        for x in range(4):
            for y in range(4):
                img.putpixel((x0 + x, y0 + y), CCOL[n] + (255,))
    return img


def cuv(c):
    i = CNAMES.index(c)
    x0, y0 = (i % 4) * 4, (i // 4) * 4
    return [x0 + 1, y0 + 1, x0 + 3, y0 + 3]


def cb(fr, to, c, top=None, rot=None, emit=0):
    def face(col):
        f = {"uv": cuv(col), "texture": "#c"}
        if col in TINTED:
            f["tintindex"] = 0
        return f
    f = {k: face(c) for k in ALL}
    if top:
        f["up"] = face(top)
    return box(fr, to, f, rot=rot, emit=emit, shade=not emit)


def lights(z0, z1, y0, y1, xs, c, emit=12):
    return [cb([x, y0, z0], [x + 2.5, y1, z1], c, emit=emit) for x in xs]


def car_spor():
    # alcak spor araba; olcek 2 ile gosterilir (1 birim = 1/8 blok). on yuz +z
    E = [
        cb([1, 2, -4], [15, 5.5, 20], "body", top="body"),                 # sasi/govde
        cb([1.4, 5.5, 11], [14.6, 6.6, 20], "body", top="body"),             # kaput
        cb([1.4, 5.5, -4], [14.6, 6.2, 1], "body"),                          # bagaj
        cb([2.6, 5.5, 1], [13.4, 9.6, 10.5], "glass"),                       # kabin camlari
        cb([3, 9.4, 1.8], [13, 10.2, 9.6], "body", top="body"),              # tavan
        cb([2.2, 5.5, 10.2], [13.8, 9.0, 11.4], "glass",
           rot={"angle": -45, "axis": "x", "origin": [8, 5.5, 10.8]}),       # on cam (egik)
        cb([1, 1.2, 18.5], [15, 3, 20.6], "carbon"),                         # on tampon
        cb([1, 1.2, -4.6], [15, 3, -2.5], "carbon"),                         # arka difuzor
        cb([0.6, 8.6, -4.2], [15.4, 9.2, -1.8], "carbon"),                   # spoyler kanadi
        cb([3, 5.5, -3.4], [4, 8.6, -2.6], "carbon"), cb([12, 5.5, -3.4], [13, 8.6, -2.6], "carbon"),
        cb([7.2, 5.6, -4.05], [8.8, 6.6, 20.05], "white"),                   # orta yaris seridi
        cb([0.9, 3, 4], [1.1, 5, 8], "black"), cb([14.9, 3, 4], [15.1, 5, 8], "black"),  # yan hava girisi
        cb([6, 2.2, 20.4], [10, 3.4, 20.7], "plate"),
    ]
    E += lights(19.6, 20.3, 4, 5.2, [1.6, 11.9], "light")
    E += lights(-4.3, -3.6, 4, 5.2, [1.6, 11.9], "tail")
    E += [cb([1.2, 1, 1.5], [14.8, 2, 14.5], "black")]                  # alt
    return E


def car_4x4():
    # yuksek, koseli arazi araci
    E = [
        cb([1, 4, -4], [15, 8.5, 20], "body", top="body"),
        cb([1.2, 8.5, 12], [14.8, 9.2, 20], "body", top="body"),             # kaput
        cb([1.6, 8.5, -3.6], [14.4, 13.4, 11.4], "glass"),                   # kabin
        cb([1.4, 13.2, -3.8], [14.6, 14.2, 11.2], "body", top="body"),       # tavan
        cb([1.4, 8.5, -3.8], [2.2, 13.2, 11.2], "body"), cb([13.8, 8.5, -3.8], [14.6, 13.2, 11.2], "body"),
        cb([1.4, 8.5, 3], [14.6, 13.2, 4], "body"),                           # orta direk
        cb([2.5, 14.2, -2.5], [13.5, 15, 9.5], "black"),                      # tavan bagaji
        cb([2.5, 15, -2.5], [3.3, 16, 9.5], "black"), cb([12.7, 15, -2.5], [13.5, 16, 9.5], "black"),
        cb([0.5, 3, 20], [15.5, 5, 21.5], "black"),                           # tampon
        cb([2, 5, 20.5], [14, 8.8, 21.4], "chrome"),                          # bullbar
        cb([3, 5.6, 20.3], [13, 8, 20.6], "black"),
        cb([0.5, 3, -5.4], [15.5, 5, -4], "black"),
        cb([5, 5.4, -5.6], [11, 10.4, -4], "tire"), cb([6.3, 6.7, -5.9], [9.7, 9.1, -5.5], "rim"),  # yedek teker
        cb([0.2, 7.6, 1], [1, 8.4, 15], "black"), cb([15, 7.6, 1], [15.8, 8.4, 15], "black"),     # basamak
        cb([1, 2.5, -1], [15, 4, 15], "black"),
    ]
    E += lights(19.7, 20.4, 6.6, 8.2, [1.6, 11.9], "light")
    E += lights(-4.4, -3.7, 6.2, 8.2, [1.3, 12.2], "tail")
    E += [cb([2, 9.6, 20.0], [4, 10.4, 20.5], "amber", emit=10), cb([12, 9.6, 20.0], [14, 10.4, 20.5], "amber", emit=10)]
    return E


def car_ralli():
    # hatchback ralli araci: serit desen, tavan kepcesi, camurluklar, sis farlari
    E = [
        cb([1, 2.5, -3], [15, 6.5, 19], "body", top="body"),
        cb([1.3, 6.5, 11], [14.7, 7.4, 19], "body", top="body"),
        cb([2, 6.5, -2.6], [14, 11, 10.6], "glass"),
        cb([2.2, 10.8, -2.4], [13.8, 11.8, 9.8], "body", top="body"),
        cb([2.2, 6.5, 10.4], [13.8, 10.4, 11.6], "glass",
           rot={"angle": -22.5, "axis": "x", "origin": [8, 6.5, 11]}),
        cb([6.5, 11.8, 4], [9.5, 12.8, 8], "carbon"),                        # tavan hava kepcesi
        cb([1, 6.6, -3.05], [15, 7.4, 19.05], "white"),                      # kemer seridi
        cb([0.95, 3.5, 2], [1.05, 6, 8], "white"), cb([14.95, 3.5, 2], [15.05, 6, 8], "white"),  # yaris no paneli
        cb([0.9, 4, 3.5], [1.1, 5.4, 4.3], "black"), cb([0.9, 4, 5.5], [1.1, 5.4, 6.3], "black"),
        cb([14.9, 4, 3.5], [15.1, 5.4, 4.3], "black"), cb([14.9, 4, 5.5], [15.1, 5.4, 6.3], "black"),
        cb([0.5, 1.5, 18.5], [15.5, 3.2, 20], "black"),
        cb([0.5, 1.5, -4], [15.5, 3.2, -2.5], "black"),
        cb([1, 0.6, -2.4], [3, 2.6, -2], "mud"), cb([13, 0.6, -2.4], [15, 2.6, -2], "mud"),       # camurluk
        cb([1.4, 11.8, -2.9], [14.6, 12.3, -1], "body"),                      # tavan spoyleri
        cb([1, 1.4, 0], [15, 2.5, 15], "black"),
        cb([5.5, 2.4, 19.9], [10.5, 3.6, 20.2], "plate"),
    ]
    E += lights(18.7, 19.4, 4.4, 5.8, [1.6, 11.9], "light")
    E += lights(19.9, 20.4, 2.2, 3.0, [3.0, 10.5], "light", emit=15)       # sis farlari
    E += lights(-3.4, -2.8, 4.4, 5.8, [1.6, 11.9], "tail")
    return E


def wheel(kind):
    # 8,8,8 merkezli teker, aks x ekseni; kirmizi gobek isareti donusu gosterir
    E = []
    for rot in (None, {"angle": 45, "axis": "x", "origin": [8, 8, 8]}):
        E.append(cb([5.5, 2.2, 5.5], [10.5, 13.8, 10.5], "tire", rot=rot))
        E.append(cb([5.5, 5.5, 2.2], [10.5, 10.5, 13.8], "tire", rot=rot))
    for rot in ({"angle": 22.5, "axis": "x", "origin": [8, 8, 8]}, {"angle": -22.5, "axis": "x", "origin": [8, 8, 8]}):
        E.append(cb([5.6, 2.4, 5.6], [10.4, 13.6, 10.4], "tire", rot=rot))
    rim = "rim" if kind != "ralli" else "white"
    E += [cb([5.2, 4.6, 7], [10.8, 11.4, 9], rim), cb([5.2, 7, 4.6], [10.8, 9, 11.4], rim),
          cb([5.2, 4.6, 7], [10.8, 11.4, 9], rim, rot={"angle": 45, "axis": "x", "origin": [8, 8, 8]}),
          cb([5.2, 4.6, 7], [10.8, 11.4, 9], rim, rot={"angle": -45, "axis": "x", "origin": [8, 8, 8]}),
          cb([5.0, 6.8, 6.8], [11.0, 9.2, 9.2], "chrome"),
          cb([4.9, 10.2, 7.3], [11.1, 11.8, 8.7], "hub")]
    if kind == "4x4":
        # kalin arazi disleri
        for a in (0, 22.5, 45, -22.5, -45):
            r = {"angle": a, "axis": "x", "origin": [8, 8, 8]} if a else None
            E.append(cb([5.2, 1.6, 7.2], [10.8, 14.4, 8.8], "tire", rot=r))
    return E


def car_models():
    L.add_tex(f"{NS}/textures/item/car", car_texture())
    tex = {"c": f"{NS}:item/car"}
    for name, fn in (("car_spor", car_spor), ("car_4x4", car_4x4), ("car_ralli", car_ralli)):
        L.add_item(name, fn(), tex)
        # govde rengi DYED_COLOR (deri at zirhi rengi) ile boyanir
        files[f"assets/{NS}/items/{name}.json"] = json.dumps({"model": {
            "type": "minecraft:model", "model": f"{NS}:item/{name}",
            "tints": [{"type": "minecraft:dye", "default": -1}]}}).encode()
    for k in ("spor", "4x4", "ralli"):
        L.add_item(f"wheel_{k}", wheel(k), tex)


# ------------------------------------------------------------------ mini oyun nesneleri (top, bayrak, altin, yumurta, tac)
PCOL = {
    "white": (245, 245, 245), "black": (25, 25, 28), "tint": (255, 255, 255), "tint_d": (205, 205, 205),
    "gold": (255, 200, 40), "gold_l": (255, 235, 140), "gold_d": (190, 120, 10), "silver": (200, 205, 215),
    "silver_d": (130, 135, 145), "ruby": (220, 20, 50), "sapph": (40, 90, 230), "emer": (30, 200, 90),
    "wood": (120, 80, 45), "spot": (250, 250, 235), "shadow": (60, 60, 64), "velvet": (150, 20, 40),
}
PNAMES = list(PCOL)
PTINT = {"tint", "tint_d"}


def props_texture():
    img = Image.new("RGBA", (16, 16))
    for i, n in enumerate(PNAMES):
        x0, y0 = (i % 4) * 4, (i // 4) * 4
        for x in range(4):
            for y in range(4):
                img.putpixel((x0 + x, y0 + y), PCOL[n] + (255,))
    return img


def puv(c):
    i = PNAMES.index(c)
    x0, y0 = (i % 4) * 4, (i // 4) * 4
    return [x0 + 1, y0 + 1, x0 + 3, y0 + 3]


def pb(fr, to, c, top=None, rot=None, emit=0):
    def face(col):
        f = {"uv": puv(col), "texture": "#p"}
        if col in PTINT:
            f["tintindex"] = 0
        return f
    f = {k: face(c) for k in ALL}
    if top:
        f["up"] = face(top)
    return box(fr, to, f, rot=rot, emit=emit, shade=not emit)


def ball_texture():
    # beyaz zemin, ortada siyah besgen, koselerde yama parcalari
    img = Image.new("RGBA", (16, 16), (245, 245, 245, 255))
    pent = ["..XXXX..", ".XXXXXX.", "XXXXXXXX", "XXXXXXXX", ".XXXXXX.", "..XXXX.."]
    for y, row in enumerate(pent):
        for x, ch in enumerate(row):
            if ch == "X":
                img.putpixel((4 + x, 5 + y), (25, 25, 28, 255))
    for cx, cy in ((0, 0), (15, 0), (0, 15), (15, 15)):
        for dx in range(2):
            for dy in range(2):
                img.putpixel((abs(cx - dx), abs(cy - dy)), (25, 25, 28, 255))
    for x in range(16):
        for y in range(16):
            if x in (0, 15) or y in (0, 15):
                r, g, b, _ = img.getpixel((x, y))
                if r > 200:
                    img.putpixel((x, y), (215, 215, 220, 255))
    return img


def ball_model():
    # 8,8,8 merkezli yuvarlak top: uc eksende arti seklinde kutular + ic kup (cakisan yuz yok)
    full = {k: {"uv": [0, 0, 16, 16], "texture": "#b"} for k in ALL}
    return [
        box([2.5, 4.6, 4.6], [13.5, 11.4, 11.4], full),
        box([4.6, 2.5, 4.6], [11.4, 13.5, 11.4], full),
        box([4.6, 4.6, 2.5], [11.4, 11.4, 13.5], full),
        box([3.4, 3.4, 3.4], [12.6, 12.6, 12.6], full),
    ]


def flag_model():
    # kaide + direk + dalgali bez (takim renginde boyanir); 0..48 yukseklik = 3 blok
    E = [
        pb([3, -16, 3], [13, -14, 13], "gold_d", top="gold"),
        pb([5, -14, 5], [11, -12.5, 11], "gold"),
        pb([7.2, -12.5, 7.2], [8.8, 30, 8.8], "silver", top="silver_d"),
        pb([6.5, 30, 6.5], [9.5, 32, 9.5], "gold", emit=8),
    ]
    # bez: 5 dilim, z'de hafif dalga
    wave = [0, 0.8, 1.2, 0.8, 0]
    for i, w in enumerate(wave):
        x0 = 8.8 + i * 4.6
        x1 = x0 + 4.6
        if x1 > 32:
            x1 = 32
        E.append(pb([x0, 14, 7.4 + w], [x1, 29, 8.6 + w], "tint", top="tint_d"))
        E.append(pb([x0, 14, 7.3 + w], [x1, 15.2, 8.7 + w], "tint_d"))
    E.append(pb([18.4, 19.5, 7.0 + 1.2], [22.6, 23.5, 9.0 + 1.2], "white"))   # bezde amblem
    return E


def coin_model():
    # dik duran altin para (z ekseni etrafinda yuvarlatilmis), ortada yildiz
    E = []
    for a in (0, 22.5, 45, -22.5, -45):
        rot = {"angle": a, "axis": "z", "origin": [8, 8, 8]} if a else None
        E.append(pb([5, 1, 7], [11, 15, 9], "gold", rot=rot))
    E.append(pb([3.2, 3.2, 6.8], [12.8, 12.8, 9.2], "gold_d"))
    E += [pb([7, 4.5, 6.4], [9, 11.5, 9.6], "gold_l", emit=6), pb([4.5, 7, 6.4], [11.5, 9, 9.6], "gold_l", emit=6),
          pb([6, 6, 6.3], [10, 10, 9.7], "gold_l", emit=6)]
    return E


def goldbar_model():
    # uc kulceden piramit
    def bar(x, y, z):
        return [pb([x, y, z], [x + 6, y + 3, z + 10], "gold", top="gold_l"),
                pb([x + 0.6, y + 3, z + 0.6], [x + 5.4, y + 3.6, z + 9.4], "gold_l", emit=4)]
    return bar(1.5, 0, 3) + bar(8.5, 0, 3) + bar(5, 3.6, 3)


def egg_model():
    # takim renginde dev yumurta: ust uste daralan katmanlar + benekler
    E = []
    layers = [(0, 2, 4), (2, 5, 6), (5, 10, 7), (10, 14, 6.5), (14, 17, 5.5), (17, 19.5, 4), (19.5, 21, 2.2)]
    for y0, y1, r in layers:
        E.append(pb([8 - r, y0, 8 - r], [8 + r, y1, 8 + r], "tint", top="tint_d"))
        E.append(pb([8 - r * 0.72, y0, 8 - r * 0.72], [8 + r * 0.72, y1, 8 + r * 0.72], "tint",
                    rot={"angle": 45, "axis": "y", "origin": [8, 8, 8]}))
    for x, y, z in ((1.0, 7, 6), (14.6, 9, 9), (7, 12, 1.4), (9, 6, 14.7), (3.0, 13, 10), (12, 15, 3.6)):
        E.append(pb([x, y, z], [x + 0.6 if x > 13 or x < 2 else x + 2, y + 2, z + 0.6 if z > 13 or z < 2 else z + 2], "spot"))
    E.append(pb([4, -1.5, 4], [12, 0, 12], "gold_d", top="gold"))       # altin kaide
    return E


def crown_model():
    # altin tac, mucevherli
    E = [pb([2, 0, 2], [14, 4, 14], "gold", top="velvet"),
         pb([1.6, 0.5, 1.6], [14.4, 1.5, 14.4], "gold_d")]
    for x, z in ((2, 2), (12, 2), (2, 12), (12, 12), (7, 2), (7, 12.4), (2, 7), (12.4, 7)):
        E.append(pb([x, 4, z], [x + 1.6, 8, z + 1.6], "gold"))
        E.append(pb([x + 0.2, 8, z + 0.2], [x + 1.4, 9.2, z + 1.4], "gold_l", emit=8))
    for x, z, c in ((7.2, 1.7, "ruby"), (7.2, 13.7, "sapph"), (1.7, 7.2, "emer"), (13.7, 7.2, "ruby")):
        E.append(pb([x, 1.5, z], [x + 1.6 if x > 2 and x < 13 else x + 0.6, 3, z + 0.6 if z < 2 or z > 13 else z + 1.6], c, emit=10))
    E.append(pb([7, 4, 7], [9, 10, 9], "velvet"))
    E.append(pb([6.8, 10, 6.8], [9.2, 12, 9.2], "gold", emit=6))
    return E


def prop_models():
    L.add_tex(f"{NS}/textures/item/props", props_texture())
    L.add_tex(f"{NS}/textures/item/ball", ball_texture())
    L.add_item("ball", ball_model(), {"b": f"{NS}:item/ball"})
    ptex = {"p": f"{NS}:item/props"}
    for name, fn in (("flag", flag_model), ("coin", coin_model), ("goldbar", goldbar_model), ("egg", egg_model), ("crown", crown_model)):
        L.add_item(name, fn(), ptex)
        files[f"assets/{NS}/items/{name}.json"] = json.dumps({"model": {
            "type": "minecraft:model", "model": f"{NS}:item/{name}",
            "tints": [{"type": "minecraft:dye", "default": -1}]}}).encode()


def build():
    for key, (main, light, dark, lines) in GAMES.items():
        col = (main, light, dark)
        if len(lines) == 1:
            L.text_model(f"name_{key}", [(lines[0], 1.0)], col, max_w=46, max_h=17)
        else:
            L.text_model(f"name_{key}", [(lines[0], 1.0), (lines[1], 1.0)], col, max_w=46, max_h=28, cy=12.0)
        L.crystal_model(key, col)
        ring_model(key, col)
    L.text_model("logo", [("Pisan", 0.7), ("Arcade", 1.0)], LOGO, max_w=46, depth=4.0)
    L.crystal_model("logo", LOGO)
    L.LOGO = LOGO
    L.lamp_model()
    car_models()
    prop_models()
    L.add_tex(f"{NS}/textures/item/icons", L.icon_texture())
    for key, fn in (("tntrun", icon_tntrun), ("spleef", icon_spleef), ("blockparty", icon_blockparty), ("kartopu", icon_kartopu)):
        L.add_item(f"icon_{key}", fn(), {"i": f"{NS}:item/icons"})
    files["pack.mcmeta"] = json.dumps({"pack": {
        "pack_format": 46, "supported_formats": [46, 120], "min_format": 46, "max_format": 120,
        "description": "§6§lPISAN ARCADE §f3D lobi"}}, indent=1).encode()
    icon = Image.new("RGB", (64, 64), (40, 20, 10))
    files["pack.png"] = L.png(icon)
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED) as z:
        for p in sorted(files):
            zi = zipfile.ZipInfo(p, (2024, 1, 1, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            z.writestr(zi, files[p])
    data = buf.getvalue()
    out = os.path.join(HERE, "PisanArcade.zip")
    open(out, "wb").write(data)
    sha = hashlib.sha1(data).hexdigest()
    open(os.path.join(HERE, "sha1.txt"), "w").write(sha + "\n")
    print(out, len(data), sha)


if __name__ == "__main__":
    build()
