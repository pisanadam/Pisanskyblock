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
