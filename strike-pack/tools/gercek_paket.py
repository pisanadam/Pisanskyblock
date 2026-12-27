"""Modsuz 26.1+ istemciler icin 'gercek' paket: Tactical Arsenal'in silahlari, elleri ve kayitli sarjor hareketi.

  PISAN_ANIM_FPS=60 python3 tools/gercek_paket.py <gercek_model ciktisi> <kareler.txt> <cikti.zip>

Temel paket build_pack.py ile kurulur (sesler, menuler, HUD, bicak, bombalar), silahlarin eski modelleri cikarilir.
1. sahista her parca (govde, sarjor, mekanizma, sag el, sol el) items/*.json icindeki "transformation" matrisiyle
modun kare kare disa aktarilan yerine konur; geometri kareler arasinda paylasilir. Diger gorunumler (3. sahis, envanter,
yer) temel paketteki durus degerlerini kullanir. "transformation" 26.1'de geldi: eski istemcilere bu paket gonderilmez.
"""
import collections, hashlib, io, json, os, sys, zipfile
import numpy as np
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__)); sys.path.insert(0, os.path.join(HERE, ".."))
import build_pack as B

NS = B.NS; PARTS5 = ("body", "mag", "act", "hr", "hl")
MAP = json.load(open(os.path.join(B.CC_DIR, "weapon_map.json")))

def load(path):
    D = collections.defaultdict(list)
    for l in open(path):
        p = l.split(); D[p[0], p[1], p[2]].append(np.array(p[4:], float).reshape(5, 4, 4).transpose(0, 2, 1))
    return D

def T(x, y, z):
    m = np.eye(4); m[:3, 3] = (x, y, z); return m

def arm_png():
    """Asker kolu: haki kumas, bilekte kayis, siyah eldiven. Her yuz 4x12 birim, birim basina 8 piksel."""
    rnd = np.random.default_rng(3); W, H = 32, 96
    im = Image.new("RGB", (64, 128)); a = np.zeros((H, W, 3))
    a[:] = (150, 146, 112); a += rnd.normal(0, 5, (H, W, 1))
    for y in range(0, 62, 13): a[y:y + 2] *= 0.82                     # kumas kivrimlari
    a[60:66] = (74, 70, 60); a[62:64, 12:20] = (120, 118, 108)        # kayis + toka
    a[66:] = (70, 71, 76); a[66:] += rnd.normal(0, 3, (H - 66, W, 1)); a[70:72] = (104, 105, 112)
    for x in (7, 15, 23): a[80:, x:x + 2] *= 0.6                       # parmak araliklari
    a[76:80, 3:29] = (98, 99, 106)                                      # eklem korumasi
    im.paste(Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)), (0, 0))
    ImageDraw.Draw(im).rectangle([32, 0, 63, 31], fill=(60, 61, 66))
    b = io.BytesIO(); im.save(b, "PNG"); return b.getvalue()

def arm_model(x0):
    side = {"uv": [0, 0, 8, 12], "texture": "#a", "rotation": 180}; cap = {"uv": [8, 0, 16, 4], "texture": "#a"}
    f = {k: side for k in ("north", "south", "east", "west")}; f.update(up=cap, down={"uv": [0, 0, 8, 2], "texture": "#a"})
    return {"textures": {"a": f"{NS}:item/kol", "particle": f"{NS}:item/kol"}, "elements": [{"from": [x0, -2, -2], "to": [x0 + 4, 10, 2], "faces": f}]}

def main(mdir, frames, out):
    D = load(frames); base = out + ".temel"; files = B.build(base); os.remove(base)
    itemf = f"assets/minecraft/items/{B.GUN_ITEM}.json"; old = json.loads(files[itemf]); ents = old["model"]["entries"]
    ours = {cmd: (name, MAP[name]) for cmd, (name, _) in B.GUNS.items() if name in MAP and (MAP[name], "RIGHT", "idle") in D}
    disp = {n: json.loads(files[f"assets/{NS}/models/item/{n}.json"]) for n, _ in ours.values()}
    ndisp = {n: json.loads(files[f"assets/{NS}/models/item/n/{n}.json"])["display"] for n, _ in ours.values()}
    for n, cc in ours.values():                                        # eski silah modelleri
        for p in list(files):
            if p in (f"assets/{NS}/models/item/{n}.json",) or p.startswith(tuple(f"assets/{NS}/models/item/{d}/{n}" + s for d in ("n", "r", "rn", "lod") for s in (".json", "__"))) \
               or p.startswith((f"assets/{NS}/models/item/sm/{n}/", f"assets/{NS}/models/item/a/{n}/")) or p in (f"assets/{B.CC_NS}/textures/item/hq/{cc}.png", f"assets/{B.CC_NS}/textures/item/hq_anim/{cc}.png"):
                del files[p]
    js = lambda o: json.dumps(o, separators=(",", ":")).encode()
    files[f"assets/{NS}/textures/item/kol.png"] = arm_png()
    for k, x0 in (("hr", -3), ("hl", -1)):
        files[f"assets/{NS}/models/item/g/{k}.json"] = js(arm_model(x0))
    right, left, other = [], [], []
    owned = lambda c: c in ours or c - B.RELOAD_OFFSET in ours or (c >= 1_000_000 and c % 1_000_000 // 100 in ours)
    for e in ents:                                                      # zeus vb. aynen kalir
        if not owned(e["threshold"]):
            for l in (right, left, other): l.append(e)
    fps = B.ANIM_FPS
    for cmd, (name, cc) in ours.items():
        m = json.load(open(os.path.join(mdir, cc + ".json"))); G = np.array(m["to_mesh"])
        files[f"assets/{NS}/textures/item/g/{cc}.png"] = open(os.path.join(mdir, cc + ".png"), "rb").read()
        d = {k: v for k, v in disp[name]["display"].items() if not k.startswith(("first", "third"))}
        d.update({k: v for k, v in ndisp[name].items() if k.startswith("third")})
        tex = {"t": f"{NS}:item/g/{cc}", "particle": f"{NS}:item/g/{cc}"}; have = []
        for k, els in zip(PARTS5, m["parts"]):
            if els:
                have.append(k); files[f"assets/{NS}/models/item/g/{cc}_{k}.json"] = js({"gui_light": "front", "textures": tex, "elements": els, "display": d})
        alls = sum(m["parts"], [])
        for i in (0, 1):
            files[f"assets/{NS}/models/item/g/{cc}_f{i}.json"] = js({"textures": {"flash": B.FLASH_TEX, "particle": B.FLASH_TEX}, "elements": B.flash_elements(alls, (1.0, 0.6)[i]), "display": d})
        ref = lambda k: f"{NS}:item/g/{k if k in ('hr', 'hl') else cc + '_' + k}"
        mdl = lambda k: {"type": "minecraft:model", "model": ref(k)}
        static = {"type": "minecraft:composite", "models": [mdl(k) for k in have]}
        def comp(M, side, A=None, extra=()):
            """M: 5 matris (goz uzayi). Esya, elin (+-0.56,-0.52,-0.72) yerine cizilir ve (-0.5) kayar: ikisi geri alinir."""
            pre = T(.5, .5, .5) @ T(-.56 * side, .52, .72) @ (A if A is not None else np.eye(4)); L = []
            for k in list(have) + ["hr", "hl"] + list(extra):
                i = PARTS5.index(k) if k in PARTS5 else 0
                X = pre @ M[i] if k in ("hr", "hl") else pre @ M[i] @ G
                L.append({**mdl(k), "transformation": [float(f"{v:.4g}") if abs(v) > 1e-5 else 0 for v in X.ravel()]})
            return {"type": "minecraft:composite", "models": L}
        for arm, side, dst, rate in (("RIGHT", 1, right, fps), ("LEFT", -1, left, 20)):
            idle = D[cc, arm, "idle"][0]; I = comp(idle, side)
            dst += [{"threshold": cmd, "model": I}, {"threshold": cmd + B.RELOAD_OFFSET, "model": I}]
            fire = D[cc, arm, "fire"]
            for f in range(B.recoil_frames(cc)):
                fl = (f"f{f}",) if cc not in B.SILENCED and f < 2 else ()
                dst.append({"threshold": B.ANIM_CMD(B.ANIM_RECOIL, cmd, f), "model": comp(fire[min(len(fire) - 1, int((0.03 + 0.05 * f) * 120))], side, extra=fl)})
            piv = idle[3][:3, 3] * 0 + (idle[3] @ np.array([0, 10 / 16, 0, 1]))[:3]   # inceleme: sag elin cevresinde doner
            n = B.anim_frames(B.ANIM_INSPECT, cmd)
            for f in range(n):
                dx, dy, dz, yaw, pitch = B.anim_pose(B.ANIM_INSPECT, f / (n - 1)); y, p = np.radians(yaw * 0.8 * side), np.radians(-pitch)
                Ry = np.array([[np.cos(y), 0, np.sin(y)], [0, 1, 0], [-np.sin(y), 0, np.cos(y)]]); Rx = np.array([[1, 0, 0], [0, np.cos(p), -np.sin(p)], [0, np.sin(p), np.cos(p)]])
                A = np.eye(4); A[:3, :3] = Ry @ Rx; A = T(dx * side / 16, dy / 16, dz / 16) @ T(*piv) @ A @ T(*-piv)
                dst.append({"threshold": B.ANIM_CMD(B.ANIM_INSPECT, cmd, f), "model": comp(idle, side, A)})
            for cd, clip, sec in ((B.ANIM_CD_DRAW, "equip", B.DRAW_SECONDS), (B.ANIM_CD_RELOAD, "reload", B.RELOAD_TIMES.get(cmd, 2.5))):
                F = D[cc, arm, clip]; n = max(4, round(sec * rate)); E = []
                for k in range(n):
                    E.append({"threshold": round((n - 1 - k) / n, 6), "model": comp(F[round(k / (n - 1) * (len(F) - 1))], side)})
                E.sort(key=lambda e: e["threshold"])
                dst.append({"threshold": B.ANIM_CMD(cd, cmd, 0), "model": {"type": "minecraft:range_dispatch", "property": "minecraft:cooldown", "entries": E, "fallback": I}})
        other += [{"threshold": c, "model": static} for c in [cmd, cmd + B.RELOAD_OFFSET] + [B.ANIM_CMD(a, cmd, 0) for a in range(1, 7)]]
        if cc not in B.SILENCED:                                        # baskalari namlu alevini gorur
            for f in (0, 1, 2):
                other = [e for e in other if e["threshold"] != B.ANIM_CMD(B.ANIM_RECOIL, cmd, f)]
                other.append({"threshold": B.ANIM_CMD(B.ANIM_RECOIL, cmd, f), "model": {**static, "models": static["models"] + ([mdl(f"f{f}")] if f < 2 else [])}})
    def table(l):
        l = sorted(l, key=lambda e: e["threshold"]); return {**{k: v for k, v in old["model"].items() if k != "entries"}, "entries": l}
    files[itemf] = js({**old, "model": {"type": "minecraft:select", "property": "minecraft:display_context", "cases": [
        {"when": "firstperson_righthand", "model": table(right)}, {"when": "firstperson_lefthand", "model": table(left)}], "fallback": table(other)}})
    files["pack.mcmeta"] = json.dumps({"pack": {"pack_format": 84, "supported_formats": [84, B.PACK_MAX], "min_format": 84, "max_format": B.PACK_MAX, "description": "§6§lPISAN STRIKE §fgerçek silahlar"}}, indent=1).encode()
    with zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
        for p in sorted(files):
            zi = zipfile.ZipInfo(p, date_time=(2026, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED; z.writestr(zi, files[p])
    data = open(out, "rb").read(); print(os.path.basename(out), len(ours), "silah", len(data) // 1024, "KB sha1", hashlib.sha1(data).hexdigest(), "esya json", len(files[itemf]) // 1024, "KB")

if __name__ == "__main__":
    main(*sys.argv[1:4])
