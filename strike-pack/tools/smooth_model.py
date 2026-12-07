"""Kup tabanli silah modelini puruzsuz (pikselsiz) modele cevirir.

  python3 smooth_model.py <hq_kaynak> <cikti> [--faces 1500] [--names ak47,glock] [--res 0.1] [--ppu 18]

1. Orijinal model (binlerce kucuk kup + doku) ince bir izgaraya dokulur, her hucreye renk verilir.
2. Doluluk alani yumusatilir, marching cubes ile puruzsuz yuzey cikarilir.
3. Yuzey hedef ucgen sayisina indirilir (pyfqmr). Yumusatma hafif tutulur (sigma 0.6) ki kenarlar keskin kalsin.
4. Her ucgen, 26.x'in serbest acili donusuyle (once X, sonra Y; Minecraft'ta olculdu) yerine
   oturtulan kalinliksiz bir plaka olur; ucgen disi saydam, ici renk + yumusak isikla boyanir
   ("shade": false, isik dokuya pisirilir). Isik "keskin kenar" normalleriyle hesaplanir: 40 dereceden
   keskin donen kenarlarda normaller ortalanmaz, kenar net gorunur. Dokular silah basina tek bir atlasta toplanir.
Cikti, countercraft-hq ile ayni duzende: models/item/hq/<ad>.json, textures/item/hq/<ad>.png
"""
import argparse, json, math, os
import numpy as np
from PIL import Image
from scipy import ndimage
from skimage import measure
import pyfqmr

def element_color(img, e):
    cs = []
    W, H = img.size
    for f in e.get("faces", {}).values():
        if "uv" not in f:
            continue
        x0, y0, x1, y1 = f["uv"]
        a, b = sorted((x0, x1)); c, d = sorted((y0, y1))
        box = (int(a / 16 * W), int(c / 16 * H), max(int(a / 16 * W) + 1, int(math.ceil(b / 16 * W))), max(int(c / 16 * H) + 1, int(math.ceil(d / 16 * H))))
        reg = np.asarray(img.crop(box), dtype=np.float32).reshape(-1, 4)
        reg = reg[reg[:, 3] > 10] if (reg[:, 3] > 10).any() else reg
        if len(reg):
            cs.append(reg[:, :3].mean(axis=0))
    return np.mean(cs, axis=0) if cs else None

def voxelize(model, img, res):
    n = int(round(18.0 / res))            # -1..17 araligi
    off = -1.0
    occ = np.zeros((n, n, n), np.float32)
    col = np.zeros((n, n, n, 3), np.float32)
    for e in model["elements"]:
        c = element_color(img, e)
        if c is None:
            continue
        lo = [int(math.floor((v - off) / res)) for v in e["from"]]
        hi = [int(math.ceil((v - off) / res)) for v in e["to"]]
        lo = [max(0, min(n - 1, v)) for v in lo]; hi = [max(lo[i] + 1, min(n, hi[i])) for i, v in enumerate(hi)]
        occ[lo[0]:hi[0], lo[1]:hi[1], lo[2]:hi[2]] = 1.0
        col[lo[0]:hi[0], lo[1]:hi[1], lo[2]:hi[2]] = c
    return occ, col, off

def save_cache(path, occ, col, off, res):
    idx = np.argwhere(occ > 0).astype(np.int16)
    c = col[occ > 0].clip(0, 255).astype(np.uint8)
    np.savez_compressed(path, idx=idx, col=c, shape=np.array(occ.shape), off=np.array([off]), res=np.array([res]))

def load_cache(path):
    d = np.load(path)
    shape = tuple(d["shape"]); occ = np.zeros(shape, np.float32); col = np.zeros(shape + (3,), np.float32)
    i = d["idx"].astype(np.int64)
    occ[i[:, 0], i[:, 1], i[:, 2]] = 1.0; col[i[:, 0], i[:, 1], i[:, 2]] = d["col"]
    return occ, col, float(d["off"][0]), float(d["res"][0])

def build(vox, faces, budget, light=(0.35, 0.85, 0.45), sigma=0.6, csig=0.7, crease=40, amb=0.45, edge=0.0, aggr=6, preview=None, hard=True, colors=8, niters=8, sig_r=0.22):
    """vox: (occ, col, off, res). budget: (genislik, yukseklik) doku siniri; ppu buna gore secilir."""
    occ, col, off, res = vox
    sm = ndimage.gaussian_filter(occ, sigma)
    # renk alani: dolu hucrelerin rengini cevreye yay (yuzeye yakin noktalar renk bulsun)
    w = ndimage.gaussian_filter(occ, csig)
    cf = np.stack([ndimage.gaussian_filter(col[..., i] * occ, csig) for i in range(3)], -1) / np.maximum(w, 1e-4)[..., None]
    verts, tris, _, _ = measure.marching_cubes(sm, 0.5)
    if hard:
        # duz paneller + keskin kenarlar (tools/hardsurface.py)
        import hardsurface as HS
        verts = HS.denoise(verts, tris, normal_iters=niters, vertex_iters=12, sigma_r=sig_r)
    simp = pyfqmr.Simplify()
    simp.setMesh(verts.astype(np.float64), tris.astype(np.int32))
    simp.simplify_mesh(target_count=faces, aggressiveness=aggr, preserve_border=True, verbose=0)
    V, F, _ = simp.getMesh()
    Vw = V * res + off                     # model birimi
    # yumusak kose normalleri (isik icin)
    fn = np.cross(Vw[F[:, 1]] - Vw[F[:, 0]], Vw[F[:, 2]] - Vw[F[:, 0]])
    area = np.linalg.norm(fn, axis=1)
    keep = area > 1e-6
    F, fn, area = F[keep], fn[keep], area[keep]
    fn = fn / area[:, None]
    # disa bakan normal: yogunluk gradyaninin tersi yonunde olmali
    cen = Vw[F].mean(axis=1)
    def dens(p):
        g = (p - off) / res
        return ndimage.map_coordinates(sm, g.T, order=1, mode="nearest")
    flip = dens(cen + fn * 0.15) > dens(cen - fn * 0.15)
    F[flip] = F[flip][:, ::-1]; fn[flip] = -fn[flip]
    vn = np.zeros_like(Vw)
    for k in range(3):
        np.add.at(vn, F[:, k], fn * area[:, None])
    vn /= np.maximum(np.linalg.norm(vn, axis=1), 1e-9)[:, None]
    # keskin kenarlar: kose normali yalniz yuz normaline "crease" dereceden yakin komsulardan ortalanir
    if crease is not None:
        cosT = math.cos(math.radians(crease))
        vf = [[] for _ in range(len(Vw))]
        for ti in range(len(F)):
            for k in range(3):
                vf[F[ti, k]].append(ti)
        cn = np.zeros((len(F), 3, 3))
        for ti in range(len(F)):
            for k in range(3):
                acc = np.zeros(3)
                for tj in vf[F[ti, k]]:
                    if fn[tj] @ fn[ti] >= cosT:
                        acc += fn[tj] * area[tj]
                cn[ti, k] = acc / max(np.linalg.norm(acc), 1e-9)
    # dis bukey kenar parlakligi: yuzey egriligi (normallerin yayilimi) ile kenarlari belirginlestir
    L = np.array(light) / np.linalg.norm(light)

    facecol = None
    if hard:
        # yuz basina tek renk: yuzeyin biraz icinden bulanik olmayan renk, sonra birkac duz renge indir
        import hardsurface as HS
        g = ((cen - fn * 0.12 - off) / res).T
        raw = np.stack([ndimage.map_coordinates(cf[..., i], g, order=1, mode="nearest") for i in range(3)], -1)
        PAL, _ = HS.kmeans_palette(raw, area, k=colors)
        facecol = PAL

    def colour(p):
        g = ((p - off) / res).T
        return np.stack([ndimage.map_coordinates(cf[..., i], g, order=1, mode="nearest") for i in range(3)], -1)

    # doku yogunlugu: tum ucgenlerin dikdortgen alanina gore butceye sigacak sekilde
    tot = 0.0
    for ia, ib, ic in F:
        A, B, C = Vw[ia], Vw[ib], Vw[ic]
        e1, e2 = B - A, C - A
        tot += np.linalg.norm(np.cross(e1, e2))          # ucgen alani x2 ~ dikdortgen alani
    ppu = max(4.0, min(40.0, math.sqrt(budget[0] * budget[1] * 0.80 / max(tot, 1e-6))))
    rects = []
    for ti, (ia, ib, ic) in enumerate(F):
        A, B, C = Vw[ia], Vw[ib], Vw[ic]
        n = fn[ti]
        alpha = math.asin(max(-1.0, min(1.0, -n[1])))          # once X
        beta = math.atan2(n[0], n[2])                           # sonra Y
        u = np.array([math.cos(beta), 0.0, -math.sin(beta)])
        v = np.array([math.sin(alpha) * math.sin(beta), math.cos(alpha), math.sin(alpha) * math.cos(beta)])
        P = np.array([[np.dot(X - A, u), np.dot(X - A, v)] for X in (A, B, C)])
        smin, tmin = P.min(axis=0); smax, tmax = P.max(axis=0)
        pad = 0.6 / ppu                                         # komsu ucgenlerle aralik kalmasin
        smin -= pad; tmin -= pad; smax += pad; tmax += pad
        wpx = max(1, int(math.ceil((smax - smin) * ppu))); hpx = max(1, int(math.ceil((tmax - tmin) * ppu)))
        rects.append((ti, A, u, v, n, P, smin, tmin, smax, tmax, wpx, hpx, alpha, beta))
    # raf yerlestirme
    order = sorted(range(len(rects)), key=lambda i: -rects[i][11])
    W = budget[0]
    x = y = rowh = 0
    pos = {}
    for i in order:
        wpx, hpx = rects[i][10], rects[i][11]
        if x + wpx > W:
            x = 0; y += rowh; rowh = 0
        pos[i] = (x, y); x += wpx; rowh = max(rowh, hpx)
    H = 1
    while H < y + rowh:
        H *= 2
    tex = np.zeros((H, W, 4), np.uint8)
    elements = []
    for i, (ti, A, u, v, n, P, smin, tmin, smax, tmax, wpx, hpx, alpha, beta) in enumerate(rects):
        px, py = pos[i]
        # doku pikselleri: satir 0 = tmax (south yuzu: ust kenar +Y)
        ss = smin + (np.arange(wpx) + 0.5) / ppu
        tt = tmax - (np.arange(hpx) + 0.5) / ppu
        S, T = np.meshgrid(ss, tt)
        pts = A[None, None, :] + S[..., None] * u + T[..., None] * v
        # barisentrik (genisletilmis kenar payi ile)
        a2, b2, c2 = P
        d = (b2[1] - c2[1]) * (a2[0] - c2[0]) + (c2[0] - b2[0]) * (a2[1] - c2[1])
        l1 = ((b2[1] - c2[1]) * (S - c2[0]) + (c2[0] - b2[0]) * (T - c2[1])) / d
        l2 = ((c2[1] - a2[1]) * (S - c2[0]) + (a2[0] - c2[0]) * (T - c2[1])) / d
        l3 = 1 - l1 - l2
        e = 0.9 / ppu / max(1e-6, math.sqrt(abs(d)))            # kenar payi (yaklasik)
        inside = (l1 >= -e) & (l2 >= -e) & (l3 >= -e)
        ia, ib, ic = F[ti]
        na, nb, nc = (cn[ti, 0], cn[ti, 1], cn[ti, 2]) if crease is not None else (vn[ia], vn[ib], vn[ic])
        nn = l1[..., None] * na + l2[..., None] * nb + l3[..., None] * nc
        nn /= np.maximum(np.linalg.norm(nn, axis=-1), 1e-9)[..., None]
        lam = np.clip(nn @ L, 0, 1)
        shade = amb + (1 - amb) * lam                            # ortam + yonlu isik
        if edge:
            # kenara yakin yerde (yuz normali ile kose normali farkli) ince parlak/koyu cizgi
            dev = 1 - np.clip(nn @ n, -1, 1)
            shade = shade * (1 + edge * np.clip(dev * 6, 0, 1) * np.sign(lam - 0.5 + 1e-3))
        if facecol is not None:
            # piksel basina en yakin duz renk: renk sinirlari ucgenlere degil gercek sinira gore keskin
            raw = colour(pts.reshape(-1, 3))
            lab = np.argmin(((raw[:, None, :] - facecol[None]) ** 2).sum(-1), axis=1)
            rgb = facecol[lab].reshape(hpx, wpx, 3) * shade[..., None]
        else:
            rgb = colour(pts.reshape(-1, 3)).reshape(hpx, wpx, 3) * shade[..., None]
        block = np.zeros((hpx, wpx, 4), np.uint8)
        block[..., :3] = np.clip(rgb, 0, 255).astype(np.uint8)
        block[..., 3] = np.where(inside, 255, 0)
        tex[py:py + hpx, px:px + wpx] = block
        if preview is not None:
            preview.append((pts[inside].reshape(-1, 3), block[..., :3][inside].reshape(-1, 3)))
        fr = [A[0] + smin, A[1] + tmin, A[2]]; to = [A[0] + smax, A[1] + tmax, A[2]]
        uv = [px / W * 16, py / H * 16, (px + wpx) / W * 16, (py + hpx) / H * 16]
        elements.append({"from": [round(c, 4) for c in fr], "to": [round(c, 4) for c in to], "shade": False,
                         "rotation": {"origin": [round(c, 4) for c in A], "x": round(math.degrees(alpha), 3), "y": round(math.degrees(beta), 3)},
                         "faces": {"south": {"uv": [round(c, 5) for c in uv], "texture": "#tex"}}})
    return elements, Image.fromarray(tex, "RGBA")

TIERS = {  # ad: (ucgen, doku butcesi)
    "dusuk": (2500, (512, 512)), "orta": (4000, (1024, 512)), "yuksek": (6000, (1024, 1024)),
    "ekstra": (9000, (2048, 1024)), "ultra": (14000, (2048, 2048)), "anim": (500, (256, 256)),
}

def convert_dir(cache_dir, out, faces, budget, names=None):
    os.makedirs(os.path.join(out, "models", "item", "hq"), exist_ok=True); os.makedirs(os.path.join(out, "textures", "item", "hq"), exist_ok=True)
    for f in sorted(os.listdir(cache_dir)):
        nm = f[:-4]
        if not f.endswith(".npz") or (names and nm not in names):
            continue
        els, tex = build(load_cache(os.path.join(cache_dir, f)), faces, budget)
        tex.save(os.path.join(out, "textures", "item", "hq", nm + ".png"))
        t = f"tactical_arsenal:item/hq/{nm}"
        json.dump({"textures": {"particle": t, "tex": t}, "elements": els}, open(os.path.join(out, "models", "item", "hq", nm + ".json"), "w"), separators=(",", ":"))
        print(nm, len(els), "ucgen", tex.size, flush=True)

if __name__ == "__main__":
    ap = argparse.ArgumentParser()
    sub = ap.add_subparsers(dest="cmd", required=True)
    c1 = sub.add_parser("cache", help="orijinal HQ modellerden ara veri (smooth-src/*.npz) uret")
    c1.add_argument("src"); c1.add_argument("cache"); c1.add_argument("--names", default=""); c1.add_argument("--res", type=float, default=0.1)
    c2 = sub.add_parser("build", help="ara veriden puruzsuz model uret")
    c2.add_argument("cache"); c2.add_argument("out"); c2.add_argument("--tier", default="dusuk"); c2.add_argument("--names", default="")
    c2.add_argument("--faces", type=int, default=0, help="ucgen sayisi (tier yerine)")
    a = ap.parse_args()
    if a.cmd == "cache":
        os.makedirs(a.cache, exist_ok=True)
        for nm in a.names.split(","):
            mp = os.path.join(a.src, "models", "item", "hq", nm + ".json"); tp = os.path.join(a.src, "textures", "item", "hq", nm + ".png")
            occ, col, off = voxelize(json.load(open(mp)), Image.open(tp).convert("RGBA"), a.res)
            save_cache(os.path.join(a.cache, nm + ".npz"), occ, col, off, a.res)
            print(nm, os.path.getsize(os.path.join(a.cache, nm + ".npz")) // 1024, "KB")
    else:
        faces, budget = TIERS[a.tier]
        if a.faces:
            # animasyon kareleri icin serbest ucgen sayisi; doku butcesi ucgenle birlikte buyur
            faces = a.faces
            budget = (256, 256) if faces <= 600 else (512, 256) if faces <= 900 else (512, 512) if faces <= 1600 else (1024, 512)
        convert_dir(a.cache, a.out, faces, budget, set(a.names.split(",")) if a.names else None)
