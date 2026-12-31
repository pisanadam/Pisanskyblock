#!/usr/bin/env python3
"""Pisan 3D kaynak paketi: python3 build.py <minecraft client.jar>
Cikti: pisanpack.zip + pisancore/src/main/resources/pack/{modeller,parcalar,harfler}.txt
Client.jar'dan yalniz gecersiz kilinan esyalarin tanimlari okunur (oteki gorunumleri aynen kalsin diye)."""
import sys, shutil, zipfile, hashlib, tempfile
import lib; from lib import *
import esyalar, dunya, arayuz, bosslar, pisanseti
HERE = os.path.dirname(os.path.abspath(__file__)); root = tempfile.mkdtemp(); lib.OUT = os.path.join(root, 'assets')
esyalar.materials(); esyalar.tools(); esyalar.hats(); esyalar.wings(); esyalar.pets(); dunya.furniture(); dunya.crates(); dunya.minions(); dunya.bosses(); bosslar.all(); pisanseti.all(); arayuz.ui(); arayuz.sounds()

num = {id: 7000 + i for i, (id, b) in enumerate(MODELS)}
with zipfile.ZipFile(sys.argv[1]) as z:
    rd = lambda p: json.loads(z.read('assets/minecraft/' + p)) if 'assets/minecraft/' + p in z.namelist() else None
    for base in sorted({b for _, b in MODELS}):
        ids = [i for i, b in MODELS if b == base]; it = rd('items/%s.json' % base)
        # 1.21.4+: esya tanimi; custom_model_data yazisi bizimkiyse 3B model, degilse aynen vanilla
        it['model'] = {'type': 'minecraft:select', 'property': 'minecraft:custom_model_data', 'index': 0, 'cases': [{'when': 'pisan:' + i, 'model': pisanseti.BOW.get(i) or {'type': 'minecraft:model', 'model': 'pisan:item/' + i, **({'tints': [{'type': 'minecraft:custom_model_data', 'index': 0, 'default': 16777215}]} if i.startswith(lib.TINTED) else {})}} for i in ids], 'fallback': it['model']}
        put_json('minecraft/items/%s.json' % base, it)
        # 1.20 - 1.21.3: eski "overrides"
        m = rd('models/item/%s.json' % base) or {'parent': 'minecraft:block/' + {'flower_pot': 'flower_pot'}.get(base, base)}
        m['overrides'] = [{'predicate': {'custom_model_data': num[i]}, 'model': 'pisan:item/' + i} for i in ids]
        put_json('minecraft/models/item/%s.json' % base, m)

with open(os.path.join(root, 'pack.mcmeta'), 'w', encoding='utf-8') as f:
    json.dump({'pack': {'pack_format': 15, 'supported_formats': [15, 999], 'min_format': 15, 'max_format': 999, 'description': '§6§lPisan 3D §7- pisangames'}}, f, ensure_ascii=False)
ic = Image.new('RGBA', (64, 64), (30, 16, 54, 255)); g = Image.open(os.path.join(lib.OUT, 'pisan/textures/font/coin.png')).resize((54, 54), Image.NEAREST); ic.paste(g, (5, 5), g); ic.save(os.path.join(root, 'pack.png'))

out = os.path.join(HERE, 'pisanpack.zip'); files = sorted(os.path.relpath(os.path.join(d, f), root) for d, _, fs in os.walk(root) for f in fs)
with zipfile.ZipFile(out, 'w', zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for f in files:
        zi = zipfile.ZipInfo(f.replace(os.sep, '/'), (2020, 1, 1, 0, 0, 0)); zi.compress_type = zipfile.ZIP_DEFLATED; zi.external_attr = 0o644 << 16; z.writestr(zi, open(os.path.join(root, f), 'rb').read(), compresslevel=9)
if len(sys.argv) > 2: shutil.rmtree(sys.argv[2], ignore_errors=True); shutil.copytree(root, sys.argv[2])
shutil.rmtree(root)
res = os.path.join(HERE, '../pisancore/src/main/resources/pack'); os.makedirs(res, exist_ok=True)
open(res + '/modeller.txt', 'w').write(''.join('%s %d %s %.6g\n' % (i, num[i], b, SCALE.get(i, 1)) for i, b in MODELS))
open(res + '/parcalar.txt', 'w').write(''.join('%s %s %s %g %g %g %.6g\n' % (a, b, c, *p, s) for a, b, c, p, s in RIGS))
open(res + '/harfler.txt', 'w', encoding='utf-8').write(''.join('%s %x %d\n' % (k, ord(c), w) for k, (c, w) in arayuz.GLYPHS.items()))
print(len(MODELS), 'model,', len(files), 'dosya,', os.path.getsize(out) // 1024, 'KB, sha1', hashlib.sha1(open(out, 'rb').read()).hexdigest())
