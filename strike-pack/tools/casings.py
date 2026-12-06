"""Her silaha ozel bos kovan modelleri (CS2'deki gibi kalibreye gore sekil + renk).

Model ekseni dikey (y): taban y=0, agiz y=16. Her kesit, z ekseni etrafinda degil y ekseni
etrafinda 0/22.5/45/67.5 derece dondurulmus 4 kutudan olusur -> 16 kenarli, puruzsuz silindir.
Boyut gercek mm olculerinden oranlanir; plugin ItemDisplay'i silaha gore olcekler
(Casings.java: SPECS tablosu ile ayni olculer).

Esya model tanimi: assets/pisanstrike/items/casing/<silah>.json  (item_model = pisanstrike:casing/<silah>)
"""
import io, json
from PIL import Image

NS = "pisanstrike"

COLORS = {
    "brass": (200, 158, 66), "brass_d": (150, 112, 42), "brass_l": (226, 190, 104),
    "nickel": (200, 202, 206), "nickel_d": (140, 142, 146),
    "steel": (104, 110, 88), "steel_d": (72, 76, 60),
    "copper": (186, 114, 56), "copper_d": (134, 78, 36),
    "primer": (176, 176, 172), "hole": (34, 26, 18),
    "red": (172, 30, 30), "red_d": (118, 20, 20),
    "black": (38, 38, 42), "black_d": (22, 22, 24),
    "green": (40, 112, 62), "green_d": (26, 76, 42),
    "blue": (40, 80, 160), "blue_d": (26, 52, 110),
    "tan": (196, 170, 116), "tan_d": (150, 126, 80),
    "link": (66, 66, 70),
}
CNAMES = list(COLORS)


def palette_png():
    img = Image.new("RGBA", (32, 32))
    for i, n in enumerate(CNAMES):
        x0, y0 = (i % 8) * 4, (i // 8) * 4
        for x in range(4):
            for y in range(4):
                img.putpixel((x0 + x, y0 + y), COLORS[n] + (255,))
    buf = io.BytesIO(); img.save(buf, "PNG"); return buf.getvalue()


def _uv(c):
    i = CNAMES.index(c)
    x0, y0 = (i % 8) * 4 / 2, (i // 8) * 4 / 2  # 32px doku -> 16 birimlik uv
    return [x0 + 0.5, y0 + 0.5, x0 + 1.5, y0 + 1.5]


def _cyl(y0, y1, d, side, top=None, bottom=None):
    """y0..y1 arasi, d capinda 16 kenarli silindir (4 donuk kutu)."""
    out = []
    r = d / 2
    for a in (0, 22.5, 45, 67.5):
        faces = {f: {"uv": _uv(side), "texture": "#c"} for f in ("north", "south", "east", "west")}
        faces["up"] = {"uv": _uv(top or side), "texture": "#c"}
        faces["down"] = {"uv": _uv(bottom or side), "texture": "#c"}
        e = {"from": [round(8 - r, 4), round(y0, 4), round(8 - r, 4)],
             "to": [round(8 + r, 4), round(y1, 4), round(8 + r, 4)], "faces": faces}
        if a:
            e["rotation"] = {"origin": [8, 8, 8], "y": a}
        out.append(e)
    return out


# kalibre olculeri (mm): (boy, govde capi, tip, ek)
#   tip: "straight" (duz tabanca), "bottle" (dar boyunlu), "shell" (pompali fisegi)
CAL = {
    "9x19":   (19.15, 9.96, "straight", {}),
    "45acp":  (22.8, 12.0, "straight", {}),
    "357sig": (21.97, 10.77, "bottle", {"neck": 9.6, "shoulder": 0.72}),
    "57x28":  (28.9, 7.95, "bottle", {"neck": 6.35, "shoulder": 0.72}),
    "50ae":   (32.6, 13.9, "straight", {"rebated": 13.0}),
    "46x30":  (30.5, 8.0, "bottle", {"neck": 5.3, "shoulder": 0.7}),
    "556":    (44.7, 9.6, "bottle", {"neck": 6.43, "shoulder": 0.8}),
    "762x39": (38.7, 11.35, "bottle", {"neck": 8.6, "shoulder": 0.7, "taper": 10.07}),
    "308":    (51.2, 11.96, "bottle", {"neck": 8.7, "shoulder": 0.78}),
    "338lm":  (69.2, 14.93, "bottle", {"neck": 9.4, "shoulder": 0.79}),
    "12ga":   (65.0, 20.2, "shell", {}),
}

# silah -> (kalibre, renk, ek)  (CS2'deki gibi her silahin kovani farkli gorunsun)
WEAPONS = {
    "glock": ("9x19", "brass", {}),
    "tec9": ("9x19", "nickel", {}),
    "mp9": ("9x19", "steel", {}),
    "usp": ("45acp", "brass", {}),
    "mac10": ("45acp", "copper", {}),
    "ump": ("45acp", "nickel", {}),
    "p250": ("357sig", "nickel", {}),
    "fiveseven": ("57x28", "brass", {}),
    "p90": ("57x28", "copper", {}),
    "deagle": ("50ae", "brass", {}),
    "mp7": ("46x30", "brass", {}),
    "galil": ("556", "brass", {}),
    "famas": ("556", "steel", {}),
    "m4a4": ("556", "brass", {}),
    "m4a1s": ("556", "nickel", {}),
    "sg553": ("556", "copper", {}),
    "aug": ("556", "brass", {"dark": True}),
    "negev": ("556", "brass", {"link": True}),
    "m249": ("556", "copper", {"link": True}),
    "ak47": ("762x39", "steel", {}),
    "ssg08": ("308", "brass", {}),
    "awp": ("338lm", "brass", {"dark": True}),
    "nova": ("12ga", "red", {"base": "brass", "high": False}),
    "xm1014": ("12ga", "black", {"base": "nickel", "high": True}),
    "mag7": ("12ga", "green", {"base": "brass", "high": True}),
    "sawedoff": ("12ga", "tan", {"base": "brass", "high": False}),
}


def casing_model(wid):
    cal, col, opt = WEAPONS[wid]
    L, D, kind, ex = CAL[cal]
    k = 16.0 / L  # mm -> model birimi (boy hep 16)
    d = D * k
    E = []
    if kind == "shell":
        base = opt["base"]
        bh = (16 if opt["high"] else 8) * k
        # metal taban (kenarli), primer, plastik govde, kivrik agiz
        E += _cyl(0, 1.2 * k, d * 1.04, base + "_d" if base + "_d" in COLORS else base, bottom=base)
        E += _cyl(1.2 * k, bh, d, base)
        E += _cyl(bh, 16 - 2.5 * k, d * 0.985, col)
        E += _cyl(16 - 2.5 * k, 16, d * 0.93, col, top=col + "_d")
        E += _cyl(-0.12, 0.05, 5.5 * k, "primer")
        return E
    side = col + "_d" if opt.get("dark") else col
    dark = col + "_d" if col + "_d" in COLORS else col
    rim_h = 1.3 * k
    groove = 1.0 * k
    # tirnak (rim), cekici yivi, govde
    rim_d = ex.get("rebated", D) * k
    E += _cyl(0, rim_h, rim_d, dark, bottom=dark)
    E += _cyl(rim_h, rim_h + groove, d * 0.86, dark)
    y = rim_h + groove
    if kind == "straight":
        E += _cyl(y, 16, d * 0.985, side, top="hole")
    else:
        sh = ex["shoulder"] * 16
        neck = ex["neck"] * k
        body_top = ex.get("taper", D) * k
        # konik govde: iki kademe
        mid = (y + sh) / 2
        E += _cyl(y, mid, d, side)
        E += _cyl(mid, sh, (d + body_top) / 2 if "taper" in ex else d * 0.985, side)
        # omuz: 2 kademe ile daralma
        s1 = sh + (16 - sh) * 0.12
        s2 = sh + (16 - sh) * 0.24
        E += _cyl(sh, s1, body_top * 0.8 + neck * 0.2 if "taper" in ex else d * 0.8 + neck * 0.2, side)
        E += _cyl(s1, s2, (body_top + neck) / 2 if "taper" in ex else (d + neck) / 2 * 0.95, side)
        E += _cyl(s2, 16, neck, side, top="hole")
    # primer
    E += _cyl(-0.12, 0.05, d * 0.42, "primer")
    if opt.get("link"):
        # makineli fisek bagi: govdeyi saran ince celik serit
        w = d * 1.18
        E.append({"from": [round(8 - w / 2, 4), round(7.0, 4), round(8 - w / 2, 4)],
                  "to": [round(8 + w / 2, 4), round(9.6, 4), round(8 + w * 0.2, 4)],
                  "faces": {f: {"uv": _uv("link"), "texture": "#c"} for f in ("north", "south", "east", "west", "up", "down")}})
    return E


def scale_of(wid):
    """Bloklarda kovan boyu (oyunda gorunsun diye abartilmis): plugin ile ayni formul."""
    L = CAL[WEAPONS[wid][0]][0]
    return round(0.03 + L * 0.0014, 4)


def add_casings(files):
    files[f"assets/{NS}/textures/item/casing.png"] = palette_png()
    for wid in WEAPONS:
        m = {"textures": {"c": f"{NS}:item/casing", "particle": f"{NS}:item/casing"},
             "elements": casing_model(wid)}
        files[f"assets/{NS}/models/item/casing/{wid}.json"] = json.dumps(m, separators=(",", ":")).encode()
        files[f"assets/{NS}/items/casing/{wid}.json"] = json.dumps(
            {"model": {"type": "minecraft:model", "model": f"{NS}:item/casing/{wid}"}}).encode()


if __name__ == "__main__":
    for w in WEAPONS:
        c = CAL[WEAPONS[w][0]]
        print(w, WEAPONS[w][0], "boy", scale_of(w), "cap", round(scale_of(w) * c[1] / c[0], 4))
