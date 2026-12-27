"""Strike paketlerini jsDelivr'den verilebilecek parcalara ayirir (her dosya < 20 MB).

raw.githubusercontent.com bazi aglarda inmiyor; jsDelivr (cdn.jsdelivr.net/gh/...) iniyor ama 20 MB
ustu dosya vermiyor. 15 paketteki her dosya, onu (ayni icerikle) iceren paket kumesine gore gruplanir;
her grup 18 MB'lik parcalara bolunur. Bir oyuncuya, sectigi paketin gruplarina ait parcalar ayni anda
(ust uste) gonderilir: her dosya tek bir parcada oldugu icin birlesimleri orijinal paketle aynidir,
ortak dosyalar da depoda bir kez durur. Parca adi icerigin SHA1'idir (ayni icerik = ayni dosya).

Kullanim: python3 strike-pack/tools/build_cdn.py
          python3 strike-pack/tools/build_cdn.py <gercek_paket ciktilari>   -> cdn/config-gercek.yml
Cikti: strike-pack/cdn/*.zip ve strike-pack/cdn/config.yml (PisanStrike config'ine eklenecek cdn-packs)
"""
import collections, glob, hashlib, io, os, sys, zipfile

HERE = os.path.dirname(os.path.abspath(__file__))
PACKS = os.path.join(HERE, "..", "packs")
OUT = os.path.join(HERE, "..", "cdn")
REAL = len(sys.argv) > 1          # "gercek" paketler ayri gruplanir: eski parcalarin adi (istemci onbellegi) degismez
if REAL:
    PACKS = sys.argv[1]
CHUNK = 18 * 1000 * 1000
LIMIT = 20 * 1000 * 1000
META = ("pack.mcmeta", "pack.png")


def main():
    packs = {}
    for p in sorted(glob.glob(os.path.join(PACKS, "PisanStrike-*.zip"))):
        packs[os.path.basename(p)[len("PisanStrike-"):-4]] = zipfile.ZipFile(p)
    ref = next(iter(packs.values()))
    meta = {m: ref.read(m) for m in META}

    owners = collections.defaultdict(set)
    where = {}
    for key, z in packs.items():
        for i in z.infolist():
            if i.is_dir() or i.filename in META:
                continue
            fid = (i.filename, i.CRC)
            owners[fid].add(key)
            where.setdefault(fid, (z, i))

    groups = collections.defaultdict(list)
    for fid, keys in owners.items():
        groups[tuple(sorted(keys))].append(fid)

    os.makedirs(OUT, exist_ok=True)
    for old in [] if REAL else glob.glob(os.path.join(OUT, "*.zip")):
        os.remove(old)
    parts_of = collections.defaultdict(list)
    # buyuk gruplar once: paket listesinde temel parcalar basta olsun
    for keys, fids in sorted(groups.items(), key=lambda g: -sum(where[f][1].compress_size for f in g[1])):
        fids.sort()
        chunk, size = [], 0
        chunks = []
        for f in fids:
            s = where[f][1].compress_size
            if chunk and size + s > CHUNK:
                chunks.append(chunk)
                chunk, size = [], 0
            chunk.append(f)
            size += s
        if chunk:
            chunks.append(chunk)
        for c in chunks:
            buf = io.BytesIO()
            with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as out:
                for m in META:
                    out.writestr(zipfile.ZipInfo(m, date_time=(2026, 1, 1, 0, 0, 0)), meta[m], zipfile.ZIP_DEFLATED)
                for f in c:
                    z, info = where[f]
                    out.writestr(zipfile.ZipInfo(f[0], date_time=(2026, 1, 1, 0, 0, 0)), z.read(info), zipfile.ZIP_DEFLATED)
            data = buf.getvalue()
            if len(data) >= LIMIT:
                raise SystemExit(f"parca 20MB ustu: {len(data)}")
            sha = hashlib.sha1(data).hexdigest()
            name = f"PS-{sha[:12]}.zip"
            with open(os.path.join(OUT, name), "wb") as fh:
                fh.write(data)
            for k in keys:
                parts_of[k].append((name, sha))

    lines = ["cdn-packs:"]
    for k in packs:
        lines.append(f"  {k}:")
        for name, sha in parts_of[k]:
            lines.append(f'    - "{name} {sha}"')
    with open(os.path.join(OUT, "config-gercek.yml" if REAL else "config.yml"), "w") as fh:
        fh.write("\n".join(lines) + "\n")
    total = sum(os.path.getsize(p) for p in glob.glob(os.path.join(OUT, "*.zip")))
    print(f"{len(glob.glob(os.path.join(OUT, '*.zip')))} parca, toplam {total / 1e6:.1f} MB")
    for k in packs:
        print(k, len(parts_of[k]), "parca")


if __name__ == "__main__":
    main()
