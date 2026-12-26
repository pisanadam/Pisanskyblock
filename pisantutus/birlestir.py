#!/usr/bin/env python3
"""PisanTutus'u Tactical Arsenal'in icine koyup yeni surum jar'i yapar.
Kullanim: python3 -I birlestir.py <tactical arsenal 2.2.0 jar> <PisanTutus jar> <cikti jar> <yeni surum>"""
import json, sys, zipfile

src, addon, out, version = sys.argv[1:]
with zipfile.ZipFile(src) as a, zipfile.ZipFile(addon) as b, zipfile.ZipFile(out, "w", zipfile.ZIP_DEFLATED) as z:
    for i in a.infolist():
        data = a.read(i)
        if i.filename == "fabric.mod.json":
            mod = json.loads(data)
            assert mod["version"] == "2.2.0", mod["version"]
            mod["version"] = version
            mod["mixins"].append({"config": "pisan_tutus.mixins.json", "environment": "client"})
            mod["breaks"] = {"pisan_tutus": "*"}
            data = json.dumps(mod, indent=2, ensure_ascii=False).encode()
        z.writestr(i, data, compress_type=i.compress_type)
    names = set(a.namelist())
    for i in b.infolist():
        if i.filename.startswith("tr/") or i.filename == "pisan_tutus.mixins.json":
            assert i.filename not in names
            z.writestr(i, b.read(i))
