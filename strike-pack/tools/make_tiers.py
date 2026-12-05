"""Uc kalite seviyesi icin HQ modelleri indirger (bicak dahil, silahlarla ayni yontem).

  python3 strike-pack/tools/make_tiers.py <hq_kaynak>

Cikti: strike-pack/countercraft-hq (dusuk, varsayilan), -orta, -yuksek, -ekstra, -ultra ve -anim (animasyon kareleri).
Izgara: grids.json'daki dusuk deger x carpan (orta 1.5, yuksek 2), renk sayisi 24 / 40 / 64.
"""
import json, os, sys, subprocess
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = os.path.dirname(HERE)
GRIDS = json.load(open(os.path.join(ROOT, "countercraft-hq", "grids.json")))
GRIDS.setdefault("knife", 40)
GRIDS.pop("elite", None)  # Dual Berettas oyundan kaldirildi
TIERS = {"countercraft-hq": (1.0, 24, 64), "countercraft-hq-orta": (1.5, 40, 96), "countercraft-hq-yuksek": (2.0, 64, 128),
         "countercraft-hq-ekstra": (2.5, 96, 160), "countercraft-hq-ultra": (3.0, 128, 192),
         # animasyon kareleri icin hafif kopya (dusugun yarisi): her kare geometriyi ayrica bellekte tutar
         "countercraft-hq-anim": (0.5, 24, 64)}
src = sys.argv[1]
only = sys.argv[2:]  # istege bagli: sadece bu seviyeler
for out, (mul, colors, cap) in TIERS.items():
    if only and out not in only: continue
    dst = os.path.join(ROOT, out)
    by_grid = {}
    for name, g in GRIDS.items():
        by_grid.setdefault(max(12, min(cap, int(round(g * mul / 4.0) * 4))), []).append(name)
    for g, names in sorted(by_grid.items()):
        subprocess.run([sys.executable, os.path.join(HERE, "hq_reduce.py"), src, dst, "--grid", str(g), "--colors", str(colors),
                        "--names", ",".join(names)], check=True, stdout=subprocess.DEVNULL)
    if out != "countercraft-hq":
        json.dump({k: max(12, min(cap, int(round(v * mul / 4.0) * 4))) for k, v in GRIDS.items()}, open(os.path.join(dst, "grids.json"), "w"))
    else:
        json.dump(GRIDS, open(os.path.join(dst, "grids.json"), "w"))
    els = faces = 0
    for f in os.listdir(os.path.join(dst, "models", "item", "hq")):
        d = json.load(open(os.path.join(dst, "models", "item", "hq", f)))
        els += len(d["elements"]); faces += sum(len(e["faces"]) for e in d["elements"])
    print(f"{out}: {els} kutu, {faces} yuz")
