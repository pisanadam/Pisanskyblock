#!/usr/bin/env python3
"""Tek jar: ortak dosyalar disarida bir kez, her Minecraft araligi icin kucuk bir kod jar'i META-INF/jars icinde.
Fabric Loader calisan surume uyan kod jar'ini secer.
Kullanim: python3 -I paket.py <mod 26.3 jar'i> <kod dizini> <mod jar'lari dizini> <cikti jar> <surum>
Kod dizininde her aralik icin <aralik>/ altinda yamali .class dosyalari bulunur."""
import io, json, os, sys, zipfile

base, code, mods, out, version = sys.argv[1:]
RANGES = {  # aralik: (kaynak mod jar'i, minecraft kosulu)
    '1.21.11': ('1.21.11', '1.21.11'),
    '26.1': ('26.2', '>=26.1- <26.2-'),
    '26.2': ('26.2', '>=26.2- <26.3-'),
    '26.3': ('26.3', '>=26.3- <26.4-'),
    '26.4': ('26.3', '>=26.4- <26.5-'),
}
DATE = (2026, 1, 1, 0, 0, 0)
ADDON = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/pisan_tutus.mixins.json')

def put(z, name, data, stored=False):
    i = zipfile.ZipInfo(name, DATE); i.compress_type = zipfile.ZIP_STORED if stored else zipfile.ZIP_DEFLATED
    z.writestr(i, data)

nested = []
for r, (src, mc) in RANGES.items():
    buf = io.BytesIO()
    with zipfile.ZipFile(f'{mods}/{src}.jar') as a, zipfile.ZipFile(buf, 'w') as z:
        man = ['Manifest-Version: 1.0', 'Fabric-Mapping-Namespace: ' + ('intermediary' if r == '1.21.11' else 'official')]
        put(z, 'META-INF/MANIFEST.MF', '\r\n'.join(man) + '\r\n\r\n')
        mod = json.loads(a.read('fabric.mod.json'))
        mod.update(id='tactical_arsenal_code', name=f'Tactical Arsenal ({r})', version=f'{version}+mc{r}', description='Tactical Arsenal code for this Minecraft version.')
        mod['depends'].update({'minecraft': mc, 'tactical_arsenal': '*'})
        mod['mixins'].append({'config': 'pisan_tutus.mixins.json', 'environment': 'client'})
        mod['custom'] = {'modmenu': {'parent': 'tactical_arsenal', 'badges': ['library']}}
        put(z, 'fabric.mod.json', json.dumps(mod, indent=2, ensure_ascii=False))
        for n in ('tactical_arsenal.mixins.json', 'tactical_arsenal.client.mixins.json'): put(z, n, a.read(n))
        put(z, 'pisan_tutus.mixins.json', open(ADDON, 'rb').read())
        n = 0
        for d, _, fs in os.walk(f'{code}/{r}'):
            for f in sorted(fs):
                p = os.path.join(d, f); put(z, os.path.relpath(p, f'{code}/{r}'), open(p, 'rb').read()); n += 1
    print(r, mc, n, 'sinif', len(buf.getvalue()) // 1024, 'KB')
    nested.append((f'META-INF/jars/tactical-arsenal-code-{version}+mc{r}.jar', buf.getvalue()))

with zipfile.ZipFile(base) as a, zipfile.ZipFile(out, 'w') as z:
    put(z, 'META-INF/MANIFEST.MF', 'Manifest-Version: 1.0\r\nFabric-Mapping-Namespace: official\r\n\r\n')
    mod = json.loads(a.read('fabric.mod.json'))
    for k in ('entrypoints', 'mixins'): mod.pop(k)
    mod.update(version=version, breaks={'pisan_tutus': '*'}, jars=[{'file': n} for n, _ in nested],
               depends={'fabricloader': '>=0.17.3', 'minecraft': '>=1.21.11 <26.5-', 'fabric-api': '*', 'tactical_arsenal_code': '*'})
    put(z, 'fabric.mod.json', json.dumps(mod, indent=2, ensure_ascii=False))
    for n, d in nested: put(z, n, d, True)
    for i in a.infolist():
        if i.is_dir() or i.filename.endswith('.class') or i.filename.startswith('META-INF/') or i.filename in ('fabric.mod.json', 'pack.mcmeta', 'tactical_arsenal.mixins.json', 'tactical_arsenal.client.mixins.json'): continue
        z.writestr(i, a.read(i), compress_type=i.compress_type)
print(out, os.path.getsize(out) / 1e6, 'MB')
