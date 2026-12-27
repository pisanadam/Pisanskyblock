"""Tactical Arsenal silahlarini (CS2 orgusu + dokusu) modsuz istemcinin cizebilecegi esya modeline cevirir.

  python3 tools/gercek_model.py <TA jar'indan cikan assets/tactical_arsenal> <kareler.txt> <cikti> --faces 4500 --tex 1024

Orgu (.tam: govde/sarjor/mekanizma) hedef ucgen sayisina indirilir; her ucgen, disi saydam bir plaka olur
(smooth_model.py ile ayni yontem). Doku, ORIJINAL orgunun en yakin noktasindan alinir. Istemci esya
yuzeylerinin normalini 6 yone yuvarladigi icin isik lekeli olurdu: o yonun alacagi isik bilindiginden dokuya
(istenen isik / verilecek isik) orani pisirilir, tutus pozunda sonuc yumusak normalli orguyle ayni olur.
Cikti: <ad>.json (parcalarin elemanlari + model->orgu matrisi), <ad>.png
"""
import argparse, json, math, os, struct, sys
import numpy as np
from concurrent.futures import ProcessPoolExecutor
from PIL import Image
from scipy.spatial import cKDTree

HERE = os.path.dirname(os.path.abspath(__file__))
L0 = np.array([0.2, 1.0, -0.7]); L0 /= np.linalg.norm(L0)
L1 = np.array([-0.2, 1.0, 0.7]); L1 /= np.linalg.norm(L1)
DIRS = np.array([[0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0]], float)

def light(n):
    return np.minimum(1.0, (np.maximum(0, n @ L0) + np.maximum(0, n @ L1)) * 0.6 + 0.4)

def read_tam(path):
    b = open(path, "rb").read()
    assert b[:4] == b"TAM2"
    c = struct.unpack(">3i", b[4:16]); v = np.frombuffer(b, ">f4", offset=16).astype(np.float64).reshape(-1, 8)
    out = []; o = 0
    for n in c:
        out.append(v[o:o + n]); o += n
    return out

def frames(path, arm="RIGHT", clip="idle"):
    """ad -> [govde, sarjor, mekanizma, sag el, sol el] 4x4 (goz uzayi)."""
    out = {}
    for l in open(path):
        p = l.split()
        if p[1] == arm and p[2] == clip:
            out[p[0]] = np.array(p[4:], float).reshape(5, 4, 4).transpose(0, 2, 1)
    return out

def old_bounds(name):
    import parts as P
    els = json.load(open(os.path.join(HERE, "..", "countercraft-hq", "models", "item", "hq", name + ".json")))["elements"]
    a = np.array([p for e in els for p in P.world_points(e)])
    return a.min(0), a.max(0)

def simplify(U, F, want):
    """Acik kenarlari ve yuzey yonunu koruyan kenar cokertme (pymeshlab; libopengl0 ister)."""
    import pymeshlab
    m = pymeshlab.MeshSet(verbose=False); m.add_mesh(pymeshlab.Mesh(U, F))
    m.meshing_decimation_quadric_edge_collapse(targetfacenum=want, qualitythr=0.3, preserveboundary=True, boundaryweight=2.0, preservenormal=True,
                                               optimalplacement=True, planarquadric=True, planarweight=0.002, autoclean=True)
    V, G = m.current_mesh().vertex_matrix(), m.current_mesh().face_matrix()
    # "optimal" kose, duzleme yakin yerlerde yuzeyden disari firlayabilir: asil yuzeye geri oturtulur
    T = U[F]; c = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]); ar = np.linalg.norm(c, axis=1); rng = np.random.default_rng(2)
    i = rng.choice(len(F), 400000, p=ar / ar.sum()); r = np.sqrt(rng.random(400000)); q = rng.random(400000)
    S = np.concatenate([U, T[i, 0] * (1 - r)[:, None] + T[i, 1] * (r * (1 - q))[:, None] + T[i, 2] * (r * q)[:, None]])
    d, j = cKDTree(S).query(V); far = d > np.ptp(U, 0).max() * 0.003; V = V.copy(); V[far] = S[j[far]]
    simplify.far = int(far.sum())
    return V, G

def flats(V, F, eps=0.015):
    """Ayni duzlemdeki komsu ucgenleri toplar: tek plaka olurlar, aralarinda dikis kalmaz. -> [(normal, ucgenler)]"""
    T = V[F]; n = np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]); a = np.linalg.norm(n, axis=1); good = a > 1e-5; n = n / np.maximum(a, 1e-12)[:, None]
    ed = {}
    for i in np.where(good)[0]:
        f = F[i]
        for x, y in ((0, 1), (1, 2), (2, 0)):
            ed.setdefault((min(f[x], f[y]), max(f[x], f[y])), []).append(i)
    nb = [[] for _ in F]
    for l in ed.values():
        for i in l:
            nb[i] += [j for j in l if j != i]
    seen = ~good; out = []
    for i in np.argsort(-a):
        if seen[i]:
            continue
        seen[i] = True; grp = [i]; st = [i]
        while st:
            for j in nb[st.pop()]:
                if not seen[j] and n[j] @ n[i] > 0.985 and np.abs((T[j] - T[i][0]) @ n[i]).max() < eps:
                    seen[j] = True; grp.append(j); st.append(j)
        out.append((n[i], T[grp]))
    return out

def tight(n, T):
    """Duzlemde en az alan kaplayan dikdortgenin eksenleri (dokuda bosa giden yer azalir)."""
    h = np.array([1.0, 0, 0]) if abs(n[0]) < 0.8 else np.array([0, 1.0, 0]); a = np.cross(h, n); a /= np.linalg.norm(a); b = np.cross(n, a)
    P = T.reshape(-1, 3); P2 = np.stack([P @ a, P @ b], 1); D = np.concatenate([T[:, 1] - T[:, 0], T[:, 2] - T[:, 1], T[:, 0] - T[:, 2]]); th = np.unique(np.round(np.arctan2(D @ b, D @ a) % (np.pi / 2), 3))
    c, s = np.cos(th), np.sin(th); X = np.outer(P2[:, 0], c) + np.outer(P2[:, 1], s); Y = np.outer(P2[:, 1], c) - np.outer(P2[:, 0], s)
    i = np.argmin((np.ptp(X, 0) + 0.04) * (np.ptp(Y, 0) + 0.04)); u = c[i] * a + s[i] * b
    return u, np.cross(n, u)

def angles(u, v, n):
    """u, v, n = donusun sutunlari; istemci Rz*Ry*Rx kurar. Y tam 90 dereceyken X ve Z ayrilmaz: Z = 0 alinir."""
    y = math.asin(max(-1, min(1, -u[2])))
    x, z = (math.atan2(-n[1], v[1]), 0.0) if math.hypot(v[2], n[2]) < 1e-5 else (math.atan2(v[2], n[2]), math.atan2(u[1], u[0]))
    cx, sx, cy, sy, cz, sz = math.cos(x), math.sin(x), math.cos(y), math.sin(y), math.cos(z), math.sin(z)
    M = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
    assert np.abs(M - np.stack([u, v, n], 1)).max() < 1e-3, (u, v, n)
    return x, y, z

def convert(args):
    name, src, idle, out, faces, W = args
    sys.path.insert(0, HERE)
    secs = read_tam(os.path.join(src, "cs2_meshes", name + ".tam"))
    img = Image.open(os.path.join(src, "textures", "cs2", name + ".png")).convert("RGB")
    if img.width > 2 * W:
        img = img.resize((W * 2, W * 2 * img.height // img.width), Image.BOX)
    im = np.asarray(img, float)
    allp = np.concatenate([s[:, :3] for s in secs]); lo, hi = allp.min(0), allp.max(0)
    blo, bhi = old_bounds(name)
    s = (bhi[0] - blo[0]) / (hi[2] - lo[2]); yc = (blo[1] + bhi[1]) / 2; ym = (lo[1] + hi[1]) / 2
    # model birimi (0..16) = R*orgu + t : X=-z (namlu x=0), Y=y, Z=x
    R = np.array([[0, 0, -s], [0, s, 0], [s, 0, 0]], float); t = np.array([blo[0] + hi[2] * s, yc - ym * s, 8.0])
    to_mesh = np.eye(4); inv = np.linalg.inv(R); to_mesh[:3, :3] = inv * 16; to_mesh[:3, 3] = -inv @ t
    Nm = np.linalg.inv(idle[0][:3, :3]).T                       # orgu normali -> goz
    Ne = np.linalg.inv(idle[0][:3, :3] @ inv).T                 # model normali -> goz
    total = sum(len(x) // 3 for x in secs); faces = min(int(faces * 1.4), max(faces, total * 7 // 25))   # ayrintili silaha daha cok
    tri = []                                                    # (parca, kose3x3)
    trees = []
    rng = np.random.default_rng(1)
    for k, sec in enumerate(secs):
        if len(sec) == 0:
            trees.append(None); continue
        P = sec[:, :3] @ R.T + t; T = P.reshape(-1, 3, 3)
        ar = np.linalg.norm(np.cross(T[:, 1] - T[:, 0], T[:, 2] - T[:, 0]), axis=1) / 2
        # ornekleme: yuzeyde rastgele noktalar (doku + yumusak normal)
        ns = int(max(30000, 700000 * len(T) / total)); idx = rng.choice(len(T), ns, p=ar / ar.sum())
        r1 = np.sqrt(rng.random(ns)); r2 = rng.random(ns); bc = np.stack([1 - r1, r1 * (1 - r2), r1 * r2], 1)
        sv = sec.reshape(-1, 3, 8)[idx]; sv = (sv * bc[..., None]).sum(1)
        pos = sv[:, :3] @ R.T + t; nm = sv[:, 5:] / np.maximum(np.linalg.norm(sv[:, 5:], axis=1), 1e-9)[:, None]
        nx = nm @ (R / s).T
        u = np.floor((sv[:, 3] % 1.0) * im.shape[1]).astype(int) % im.shape[1]; v = np.floor((sv[:, 4] % 1.0) * im.shape[0]).astype(int) % im.shape[0]
        e = nm @ Nm.T; e /= np.linalg.norm(e, axis=1)[:, None]
        trees.append((cKDTree(np.concatenate([pos, nx * 0.25], 1)), im[v, u] * light(e)[:, None]))
        # sadelestirme (konumlari kaynaklanmis orgu)
        U, F = np.unique(np.round(P, 5), axis=0, return_inverse=True); F = F.reshape(-1, 3)
        F = F[(F[:, 0] != F[:, 1]) & (F[:, 1] != F[:, 2]) & (F[:, 0] != F[:, 2])]
        want = max(120, int(faces * len(sec) / 3 / total)) if len(sec) < len(allp) else faces
        if len(F) > want:
            U, F = simplify(U.astype(float), F, want)
        for n, T in flats(np.asarray(U, float), F):
            tri.append((k, T, n) + tight(n, T))
    # yerlestirme
    rows = tri; tot = 0
    for k, T, n, u, v in tri:
        tot += np.ptp(T.reshape(-1, 3) @ u) * np.ptp(T.reshape(-1, 3) @ v)
    def layout(ppu):
        rc = []
        for k, T, n, u, v in rows:
            q = T.reshape(-1, 3); p2 = np.stack([(q - q[0]) @ u, (q - q[0]) @ v], 1); mn, mx = p2.min(0) - 0.5 / ppu, p2.max(0) + 0.5 / ppu
            wh = np.maximum(1, np.ceil((mx - mn) * ppu)).astype(int); mx = mn + wh / ppu
            rc.append((k, q, n, None, None, u, v, p2, mn, mx, wh))
        x = y = h = 0; pos = {}
        for i in sorted(range(len(rc)), key=lambda i: (-rc[i][10][1], -rc[i][10][0])):
            w_, h_ = rc[i][10]
            if x + w_ > W:
                x = 0; y += h; h = 0
            pos[i] = (x, y); x += w_; h = max(h, h_)
        return rc, pos, y + h
    ppu = math.sqrt(W * W * 0.95 / tot)
    while True:
        rc, pos, used = layout(ppu)
        if used <= W:
            break
        ppu *= 0.96
    col = np.zeros((W, W, 3)); alpha = np.zeros((W, W), bool); q6 = [[], [], []]; where = [[], [], []]; div = np.ones((W, W))
    els = [[], [], []]
    for i, (k, q, n, _, _, u, v, p2, mn, mx, wh) in enumerate(rc):
        px, py = pos[i]
        S, T = np.meshgrid(mn[0] + (np.arange(wh[0]) + 0.5) / ppu, mx[1] - (np.arange(wh[1]) + 0.5) / ppu)
        ok = np.zeros(S.shape, bool)
        for a, b, c in p2.reshape(-1, 3, 2):
            # ucgenin ici ya da kenarina 0.55 pikselden yakin (yarim duzlem kaydirmak ince ucgenin ucunu uzatirdi)
            o = np.ones(S.shape, bool); near = np.full(S.shape, 1e9); g = np.sign((b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0]))
            for A, B in ((a, b), (b, c), (c, a)):
                d = B - A; x, y = S - A[0], T - A[1]; o &= g * (d[0] * y - d[1] * x) >= 0
                w = np.clip((x * d[0] + y * d[1]) / max(d @ d, 1e-12), 0, 1); near = np.minimum(near, np.hypot(x - w * d[0], y - w * d[1]))
            o |= near <= 0.55 / ppu
            ok |= o
        pts = q[0] + S[..., None] * u + T[..., None] * v
        yy, xx = np.mgrid[py:py + wh[1], px:px + wh[0]]
        q6[k].append(np.concatenate([pts.reshape(-1, 3), np.broadcast_to(n * 0.25, (pts.size // 3, 3))], 1)); where[k].append(np.stack([yy.ravel(), xx.ravel()], 1))
        alpha[py:py + wh[1], px:px + wh[0]] = ok
        D = Ne @ DIRS[np.argmax(DIRS @ n)]; div[py:py + wh[1], px:px + wh[0]] = light(D / np.linalg.norm(D))
        fr = [q[0][0] + mn[0], q[0][1] + mn[1], q[0][2]]; to = [q[0][0] + mx[0], q[0][1] + mx[1], q[0][2]]
        rx, ry, rz = angles(u, v, n)
        els[k].append({"from": [round(float(z), 4) for z in fr], "to": [round(float(z), 4) for z in to],
                       "rotation": {"origin": [round(float(z), 4) for z in q[0]], "x": round(math.degrees(rx), 3), "y": round(math.degrees(ry), 3), "z": round(math.degrees(rz), 3)},
                       "faces": {"south": {"uv": [round(float(z), 5) for z in (px / W * 16, py / W * 16, (px + wh[0]) / W * 16, (py + wh[1]) / W * 16)], "texture": "#t"}}})
    for k in range(3):
        if q6[k]:
            tree, c = trees[k]; w = np.concatenate(where[k]); _, j = tree.query(np.concatenate(q6[k]), k=3, workers=1)
            col[w[:, 0], w[:, 1]] = c[j].mean(1)
    rgb = np.clip(col / div[..., None], 0, 255).astype(np.uint8)
    Image.fromarray(np.dstack([rgb * alpha[..., None], alpha.astype(np.uint8) * 255]), "RGBA").save(os.path.join(out, name + ".png"), optimize=True)
    json.dump({"parts": els, "to_mesh": to_mesh.tolist()}, open(os.path.join(out, name + ".json"), "w"), separators=(",", ":"))
    return f"{name}: {simplify.far} kose duzeltildi, {total} -> {sum(len(x[1]) // 3 for x in rc)} ucgen, {len(rc)} plaka, {ppu:.1f} piksel/birim"

if __name__ == "__main__":
    ap = argparse.ArgumentParser(); ap.add_argument("src"); ap.add_argument("frames"); ap.add_argument("out")
    ap.add_argument("--faces", type=int, default=4500); ap.add_argument("--tex", type=int, default=1024); ap.add_argument("--names", default="")
    a = ap.parse_args(); os.makedirs(a.out, exist_ok=True); I = frames(a.frames)
    names = a.names.split(",") if a.names else sorted(I)
    with ProcessPoolExecutor(4) as ex:
        for r in ex.map(convert, [(n, a.src, I[n], a.out, a.faces, a.tex) for n in names]):
            print(r, flush=True)
