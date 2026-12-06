"""Silah modellerinde hareketli parcalari bulur (namlu x=0 ucunda, boy X ekseninde, yukari +Y).

Bolgeler (x araligi, y araligi) olarak dondurulur; kutular bolge sinirlarinda bolunup kaydirilir.
  mag    : sarjor (tufek/SMG: on alt cikinti; tabanca: kabzanin alt kismi)
  pump   : pompali tufek on kabzasi (namlu alti, on yari)
  bolt   : mekanizma / kurma kolu (govdenin ust bandi, orta-arka)
  slide  : tabanca surgusu (ust %36)
"""
KIND = {
    "glock": "pistol", "usp_silencer": "pistol", "p250": "pistol", "fiveseven": "pistol", "desert_eagle": "pistol",
    "tec9": "smg", "mac10": "smg", "mp9": "smg", "mp7": "smg", "ump45": "smg", "p90": "bullpup",
    "galilar": "rifle", "ak47": "rifle", "m4a4": "rifle", "m4a1_silencer": "rifle", "sg556": "rifle",
    "famas": "bullpup", "aug": "bullpup",
    "ssg08": "bolt", "awp": "bolt",
    "nova": "pump", "mag7": "pump", "sawedoff": "pump", "xm1014": "rifle",
    "negev": "lmg", "m249": "lmg",
}

# Elle olculen bolgeler (yandan gorunus cizimlerinden, model birimi): (x0, x1, y0, y1)
MANUAL = {
    "ak47": {"mag": (6.2, 8.9, 5.2, 8.6), "bolt": (8.6, 11.0, 9.6, 10.4)},
    "aug": {"mag": (9.8, 11.8, 4.1, 7.6), "bolt": (11.0, 13.6, 9.5, 10.3)},
    "awp": {"mag": (10.3, 12.3, 6.0, 7.3), "bolt": (12.2, 14.0, 7.2, 8.7)},
    "desert_eagle": {"slide": (0, 16.5, 9.3, 13.0), "mag": (10.5, 15.0, 2.9, 5.6)},
    "famas": {"mag": (10.8, 12.1, 4.8, 7.7), "bolt": (11.5, 13.5, 9.3, 10.2)},
    "fiveseven": {"slide": (0, 16.5, 9.7, 14.0), "mag": (11.2, 15.6, 2.2, 5.2)},
    "galilar": {"mag": (6.5, 8.7, 4.9, 8.6), "bolt": (8.6, 11.0, 9.7, 10.7)},
    "glock": {"slide": (0, 16.5, 9.7, 13.3), "mag": (10.9, 14.1, 2.7, 5.2)},
    "m249": {"mag": (8.2, 9.7, 5.9, 7.5), "bolt": (9.6, 12.2, 8.8, 10.1)},
    "m4a1_silencer": {"mag": (8.6, 10.1, 5.7, 8.3), "bolt": (10.2, 11.6, 9.4, 10.1)},
    "m4a4": {"mag": (5.9, 7.7, 5.1, 8.3), "bolt": (8.2, 10.9, 9.5, 10.6)},
    "mac10": {"mag": (8.4, 10.9, 0.1, 4.2), "bolt": (4.0, 8.0, 14.6, 15.5)},
    "mag7": {"mag": (11.1, 13.6, 4.6, 7.1), "pump": (3.2, 7.6, 7.3, 9.2)},
    "mp7": {"mag": (8.1, 10.6, 1.9, 5.6), "bolt": (11.8, 13.1, 12.2, 13.8)},
    "mp9": {"mag": (4.9, 6.7, 3.9, 7.2), "bolt": (2.5, 5.0, 11.3, 11.9)},
    "negev": {"mag": (6.7, 8.5, 5.4, 7.4), "bolt": (4.7, 7.1, 9.6, 10.6)},
    "nova": {"pump": (1.8, 6.9, 7.8, 8.6)},
    "p250": {"slide": (0, 16.5, 9.7, 14.0), "mag": (10.7, 15.1, 2.1, 5.2)},
    "p90": {"mag": (1.5, 7.2, 9.1, 11.6)},
    "sawedoff": {"pump": (0.8, 6.2, 7.5, 8.3)},
    "sg556": {"mag": (8.1, 9.7, 4.9, 7.8), "bolt": (11.0, 13.0, 8.8, 9.4)},
    "ssg08": {"mag": (10.7, 12.1, 6.1, 7.3), "bolt": (12.0, 14.2, 7.4, 8.8)},
    "tec9": {"mag": (6.3, 8.9, 1.9, 6.6), "bolt": (8.5, 11.2, 13.2, 14.2)},
    "ump45": {"mag": (3.5, 5.1, 3.9, 7.3), "bolt": (7.0, 11.0, 11.0, 11.5)},
    "usp_silencer": {"slide": (7.4, 16.5, 9.3, 11.6), "mag": (13.3, 15.9, 4.6, 6.6)},
    "xm1014": {"bolt": (7.2, 10.2, 9.8, 10.4)},
}
MAG_UP = {"p90"}          # sarjoru ustten cikan

def _cols(E, L, step=0.25):
    n = int(L / step) + 1
    bot = [None] * n; top = [None] * n
    for e in E:
        a, b = int(e["from"][0] / step), int(e["to"][0] / step)
        for i in range(max(0, a), min(n, b + 1)):
            bot[i] = e["from"][1] if bot[i] is None else min(bot[i], e["from"][1])
            top[i] = e["to"][1] if top[i] is None else max(top[i], e["to"][1])
    return bot, top, step

def regions(name, E):
    if name in MANUAL:
        return dict(MANUAL[name])
    kind = KIND.get(name)
    if not kind or not E:
        return {}
    L = max(e["to"][0] for e in E)
    lo = min(e["from"][1] for e in E); hi = max(e["to"][1] for e in E)
    bot, top, st = _cols(E, L)
    front = [b for b in bot[: max(1, int(0.18 * L / st))] if b is not None]
    yb_bottom = min(front) if front else lo          # namlu/el kundagi alti
    R = {}
    if kind == "pistol":
        cut = hi - 0.36 * (hi - lo)
        R["slide"] = (0, L + 1, cut, hi + 1)
        # kabza: arka yarida en alcak kisim; sarjor = kabzanin alt %40'i
        R["mag"] = (0.35 * L, L + 1, lo - 1, lo + 0.40 * (cut - lo))
        return R
    # alt cikintilar (namlu altinin belirgin altinda kalan sutunlar)
    thr = yb_bottom - 0.6
    runs, cur = [], None
    for i, b in enumerate(bot):
        low = b is not None and b < thr
        if low and cur is None:
            cur = i
        if not low and cur is not None:
            runs.append((cur * st, i * st)); cur = None
    if cur is not None:
        runs.append((cur * st, len(bot) * st))
    runs = [r for r in runs if r[1] - r[0] >= 0.6]
    body_top = max(t for t in top if t is not None)
    if kind in ("rifle", "smg", "lmg", "bolt"):
        mid = [r for r in runs if r[0] > 0.12 * L and r[1] < 0.85 * L]
        if mid:
            m = mid[0] if kind != "smg" or len(mid) == 1 else mid[0]
            R["mag"] = (m[0] - 0.05, m[1] + 0.05, lo - 1, thr)
        R["bolt"] = (0.42 * L, 0.68 * L, body_top - 0.30 * (body_top - yb_bottom), body_top + 1)
    elif kind == "bullpup":
        rear = [r for r in runs if r[0] > 0.45 * L]
        if rear:
            R["mag"] = (rear[-1][0] - 0.05, rear[-1][1] + 0.05, lo - 1, thr)
        R["bolt"] = (0.25 * L, 0.45 * L, body_top - 0.30 * (body_top - yb_bottom), body_top + 1)
    elif kind == "pump":
        R["pump"] = (0.08 * L, 0.48 * L, lo - 1, yb_bottom + 0.35 * (body_top - yb_bottom))
        mid = [r for r in runs if r[0] > 0.35 * L and r[1] < 0.8 * L]
        if name == "mag7" and mid:
            R["mag"] = (mid[0][0] - 0.05, mid[0][1] + 0.05, lo - 1, thr)
    return R

import math

def world_points(e):
    """Elemanin dunyadaki kose noktalari (puruzsuz modellerde donuk plakalar: once X, sonra Y)."""
    f, t = e["from"], e["to"]
    pts = [[x, y, z] for x in (f[0], t[0]) for y in (f[1], t[1]) for z in (f[2], t[2])]
    r = e.get("rotation")
    if not r or not ("x" in r or "y" in r):
        return pts
    o = r["origin"]; a = math.radians(r.get("x", 0)); b = math.radians(r.get("y", 0))
    out = []
    for x, y, z in pts:
        x, y, z = x - o[0], y - o[1], z - o[2]
        y, z = y * math.cos(a) - z * math.sin(a), y * math.sin(a) + z * math.cos(a)
        x, z = x * math.cos(b) + z * math.sin(b), -x * math.sin(b) + z * math.cos(b)
        out.append([x + o[0], y + o[1], z + o[2]])
    return out

def split_shift(E, region, dx=0.0, dy=0.0):
    """Bolgeye giren kutu parcalarini (dx, dy) kadar kaydirir; sinira denk gelen kutulari boler."""
    if not region:
        return E
    x0, x1, y0, y1 = region
    out = []
    for e in E:
        r = e.get("rotation")
        if r and ("x" in r or "y" in r):
            # donuk plaka: merkezi bolgedeyse tamami kayar (bolunmez)
            P = world_points(e)
            cx = sum(p[0] for p in P) / len(P); cy = sum(p[1] for p in P) / len(P)
            if x0 <= cx <= x1 and y0 <= cy <= y1:
                e = dict(e, **{"from": [e["from"][0] + dx, e["from"][1] + dy, e["from"][2]], "to": [e["to"][0] + dx, e["to"][1] + dy, e["to"][2]],
                                "rotation": dict(r, origin=[r["origin"][0] + dx, r["origin"][1] + dy, r["origin"][2]])})
            out.append(e); continue
        f, t = e["from"], e["to"]
        if t[0] <= x0 or f[0] >= x1 or t[1] <= y0 or f[1] >= y1:
            out.append(e); continue
        ix0, ix1, iy0, iy1 = max(f[0], x0), min(t[0], x1), max(f[1], y0), min(t[1], y1)
        # disaridaki parcalar (en fazla 4) yerinde kalir
        if f[0] < ix0: out.append(dict(e, **{"to": [ix0, t[1], t[2]]}))
        if t[0] > ix1: out.append(dict(e, **{"from": [ix1, f[1], f[2]]}))
        if f[1] < iy0: out.append(dict(e, **{"from": [ix0, f[1], f[2]], "to": [ix1, iy0, t[2]]}))
        if t[1] > iy1: out.append(dict(e, **{"from": [ix0, iy1, f[2]], "to": [ix1, t[1], t[2]]}))
        out.append(dict(e, **{"from": [ix0 + dx, iy0 + dy, f[2]], "to": [ix1 + dx, iy1 + dy, t[2]]}))
    return out
