"""Strike paketini jsDelivr'in 20 MB dosya sinirina sigan parcalara boler.

Parcalar ayni anda (ust uste) yuklenen ayri kaynak paketleridir; her dosya tek bir parcada oldugu
icin birlesimleri orijinal paketle aynidir. raw.githubusercontent.com bazi aglarda inmiyor; jsDelivr
(cdn.jsdelivr.net/gh/...) iniyor ama 20 MB ustu dosya vermiyor.

Kullanim: python3 strike-pack/tools/split_pack.py dusuk-20 [cikti_klasoru]
Cikti: PisanStrike-ses.zip (tum kalitelerde ayni), PisanStrike-doku-<kalite>.zip, PisanStrike-model-<kalite>-<fps>.zip
"""
import hashlib, os, sys, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
PACKS = os.path.join(HERE, "..", "packs")
LIMIT = 20 * 1000 * 1000


def part_of(name):
    if name.startswith("assets/tactical_arsenal/sounds"):
        return "ses"
    if name.startswith("assets/tactical_arsenal/textures/"):
        return "doku"
    return "model"


def main():
    key = sys.argv[1]
    out = sys.argv[2] if len(sys.argv) > 2 else os.path.join(HERE, "..", "split")
    quality = key.split("-")[0]
    names = {"ses": "PisanStrike-ses.zip", "doku": f"PisanStrike-doku-{quality}.zip", "model": f"PisanStrike-model-{key}.zip"}
    src = zipfile.ZipFile(os.path.join(PACKS, f"PisanStrike-{key}.zip"))
    os.makedirs(out, exist_ok=True)
    zips = {k: zipfile.ZipFile(os.path.join(out, v), "w", zipfile.ZIP_DEFLATED, compresslevel=9) for k, v in names.items()}
    infos = sorted((i for i in src.infolist() if not i.is_dir()), key=lambda i: i.filename)
    for i in infos:
        data = src.read(i.filename)
        if i.filename == "pack.mcmeta":
            targets = list(zips)
        elif i.filename == "pack.png":
            targets = ["model"]
        else:
            targets = [part_of(i.filename)]
        for t in targets:
            zi = zipfile.ZipInfo(i.filename, date_time=(2026, 1, 1, 0, 0, 0))
            zi.compress_type = zipfile.ZIP_DEFLATED
            zips[t].writestr(zi, data)
    for z in zips.values():
        z.close()
    for k, v in names.items():
        p = os.path.join(out, v)
        size = os.path.getsize(p)
        sha = hashlib.sha1(open(p, "rb").read()).hexdigest()
        print(f"{k} {v} {size} {sha}" + ("  !!! 20MB USTU" if size >= LIMIT else ""))


if __name__ == "__main__":
    main()
