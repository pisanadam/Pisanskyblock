"""Canli sunuculardan indirilen dosyalardan yerel PisanGames zip'ini kurar.

  python3 yerel/paketle.py <ham klasor> <cikti klasoru> <cikti.zip>

Gizli degerler yer tutucuyla degistirilir (@BILET@, @KORUMA@); baslatici her bilgisayarda yenisini uretir.
Eklenti jar'larindaki exaroton adresi baslaticinin 127.0.0.1:25580 adresiyle degisir. Ayni dosyalar bir kez durur.
"""
import collections, hashlib, io, os, re, shutil, struct, subprocess, sys, zipfile
HERE = os.path.dirname(os.path.abspath(__file__)); HAM, OUT, ZIP = sys.argv[1:4]
AD = dict(lobi="lobi", velocity="pvp", modern="modern", legacy="legacy", strike="strike", arcade="arcade", skyblock="skyblock", lig="lig")
ESKI, YENI = b"https://api.exaroton.com/v1/", b"http://127.0.0.1:25580/v1/"

def sinif(b):
    """Sabit havuzundaki adres metinlerini degistirir (uzunluk alanlariyla)."""
    n = struct.unpack(">H", b[8:10])[0]; o = bytearray(b[:10]); p = 10; i = 1
    boy = {3: 5, 4: 5, 5: 9, 6: 9, 7: 3, 8: 3, 9: 5, 10: 5, 11: 5, 12: 5, 15: 4, 16: 3, 17: 5, 18: 5, 19: 3, 20: 3}
    while i < n:
        t = b[p]
        if t == 1:
            l = struct.unpack(">H", b[p + 1:p + 3])[0]; s = b[p + 3:p + 3 + l].replace(ESKI, YENI); o += b"\1" + struct.pack(">H", len(s)) + s; p += 3 + l
        else:
            o += b[p:p + boy[t]]; p += boy[t]; i += t in (5, 6)
        i += 1
    return bytes(o + b[p:])

def jar(yol):
    z = zipfile.ZipFile(yol)
    if not any(ESKI in z.read(n) for n in z.namelist() if n.endswith(".class")): return open(yol, "rb").read()
    o = io.BytesIO()
    with zipfile.ZipFile(o, "w", zipfile.ZIP_DEFLATED) as w:
        for i in z.infolist():
            d = z.read(i); w.writestr(i, sinif(d) if i.filename.endswith(".class") and ESKI in d else d)
    return o.getvalue()

def metin(yol, s):
    r = lambda a, b, f=re.M: re.sub(a, b, s, flags=f)
    s = r(r"^(\s*exaroton-token\s*[:=]).*", r'\1 yerel' if yol.endswith("yml") else r"\1yerel")
    s = r(r"^(\s*(?:auth-secret|ticket-secret)\s*:).*", r'\1 "@BILET@"'); s = r(r"^(ticket-secret=).*", r"\1@BILET@")
    s = r(r"^(\s*web-relay-key\s*:).*", r'\1 ""')
    s = r(r"^((?:rcon\.password|management-server-secret)=).*", r"\1")
    s = r(r"^(lobby-address\s*[:=]\s*).*", r"\1localhost")
    if yol.endswith("BungeeGuard/config.yml"): s = r(r'(allowed-tokens:\s*\n)(?:\s+- .*\n?)+', r'\1  - "@KORUMA@"' + "\n")
    if yol.endswith("PisanArcade/config.yml"): s = r(r"host: .*", "host: localhost"); s = re.sub(r"^hub-built:.*\n", "", s, flags=re.M)
    if yol.endswith("velocity.toml"): s = s.replace("pisan-legacy.exaroton.me", "127.0.0.1:25568").replace("pisan-modern.exaroton.me", "127.0.0.1:25567"); s = re.sub(r"(\[query\]\s*enabled = )true", r"\1false", s)
    if yol.endswith("server.properties"): s = r(r"^enable-query=.*", "enable-query=false"); s = r(r"^(?:server-ip|management-server-[\w-]+)=.*\n", ""); s += ("" if s.endswith("\n") else "\n") + "server-ip=127.0.0.1\n"
    return s

shutil.rmtree(OUT, ignore_errors=True); os.makedirs(OUT + "/motor/ortak"); hepsi = {}
gizli = set()                                                   # canli gizli degerler: sonda hicbiri kalmamis olmali
for k, ad in AD.items():
    for d, _, fs in os.walk(os.path.join(HAM, k)):
        for f in fs:
            y = os.path.join(d, f); q = os.path.relpath(y, os.path.join(HAM, k)); b = open(y, "rb").read()
            if q in ("plugins/PisanStrike.jar", "forwarding.secret") or q.startswith("plugins/GrimAC/data"): 
                if q == "forwarding.secret": gizli.add(b.strip()); b = b"@KORUMA@"
                else: continue
            q = q.replace("plugins/update/", "plugins/")
            if q.endswith(".jar"): b = jar(y)
            elif q.endswith((".yml", ".properties", ".toml", ".json", ".conf")) and not q.startswith("world"):
                try: s = b.decode()
                except UnicodeDecodeError: s = None
                if s is not None:
                    for m in re.finditer(r"(?im)^[ \t]*[\w.-]*(?:token|secret|password|key)[\w.-]*[ \t]*[:=][ \t]*[\"']?([A-Za-z0-9_\-+/=]{20,})|^\s+- \"([0-9a-f]{40,})\"", s): gizli.add((m[1] or m[2]).encode())
                    b = metin(q, s).encode()
            hepsi["sunucular/" + ad + "/" + q] = b
lobi = "sunucular/lobi/plugins/"
for p in [p for p in hepsi if p.startswith(lobi + "PisanGames-")]: del hepsi[p]
yeni = sorted(f for f in os.listdir(HERE + "/../pisangames/target") if re.fullmatch(r"PisanGames-[\d.]+\.jar", f))[-1]
hepsi[lobi + yeni] = jar(HERE + "/../pisangames/target/" + yeni)     # repodaki guncel lobi eklentisi
ex = f'[credentials]\napiToken = "yerel"\n'.encode(); hepsi["sunucular/pvp/plugins/exaroton/config.toml"] = ex
kalan = [(p, g[:3]) for p, b in hepsi.items() for g in gizli if g in b]
assert not kalan, ("GIZLI DEGER KALDI", kalan)
print(len(gizli), "gizli deger arandi, hicbiri kalmadi")
grup = collections.defaultdict(list)
for p, b in hepsi.items():
    if len(b) > 100_000: grup[hashlib.sha1(b).hexdigest()].append(p)
ortak = []
for h, ps in grup.items():
    if len(ps) > 1:
        hepsi["motor/ortak/" + h[:16]] = hepsi[ps[0]]
        for p in ps: ortak.append(h[:16] + " " + p); del hepsi[p]
hepsi["motor/ortak.txt"] = "\n".join(ortak).encode()
hepsi["motor/anahtarli.txt"] = "\n".join(p for p, b in hepsi.items() if b"@BILET@" in b or b"@KORUMA@" in b).encode()
s = os.path.join(OUT, "sinif"); subprocess.run(["/usr/lib/jvm/java-25-openjdk-amd64/bin/javac", "--release", "25", "-encoding", "UTF-8", "-d", s, HERE + "/src/PisanYerel.java"], check=True)
o = io.BytesIO()
with zipfile.ZipFile(o, "w") as z:
    for f in sorted(os.listdir(s)): z.write(os.path.join(s, f), f)
hepsi["motor/PisanYerel.jar"] = o.getvalue(); shutil.rmtree(s)
for f in ("BASLAT-Windows.bat", "baslat-mac-linux.command", "ayar.txt", "OKU-BENI.txt"): hepsi[f] = open(os.path.join(HERE, f), "rb").read()
with zipfile.ZipFile(ZIP, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as z:
    for p in sorted(hepsi):
        i = zipfile.ZipInfo("PisanGames/" + p, (2026, 12, 27, 12, 0, 0)); i.compress_type = zipfile.ZIP_DEFLATED; i.external_attr = (0o755 if p.endswith(".command") else 0o644) << 16; z.writestr(i, hepsi[p])
print(len(hepsi), "dosya", os.path.getsize(ZIP) // 1000, "KB")
for p, b in sorted(hepsi.items(), key=lambda x: -len(x[1]))[:14]: print(len(b) // 1000, p)
