#!/usr/bin/env python3
"""Sunucu raporlarından (blocks.json, registries.json) + dump çıktılarından istemci verisi üretir: web/data/reg.json"""
import json, sys, base64, struct
rep, dump, out = sys.argv[1], sys.argv[2], sys.argv[3]
blocks = json.load(open(f"{rep}/blocks.json"))
regs = json.load(open(f"{rep}/registries.json"))
bdata = json.load(open(f"{dump}/blockdata.json"))
ents = json.load(open(f"{dump}/entities.json"))
mining = json.load(open(f"{dump}/mining.json"))  # DumpMining.java

def reg(name):
    e = regs["minecraft:" + name]["entries"]
    a = [None] * len(e)
    for k, v in e.items(): a[v["protocol_id"]] = k.split(":", 1)[1]
    return a

blist = []
for name, b in blocks.items():
    props = b.get("properties", {})
    states = b["states"]
    first = min(s["id"] for s in states)
    default = next(s["id"] for s in states if s.get("default"))
    blist.append([name.split(":", 1)[1], first, len(states), [[k, v] for k, v in props.items()], default - first])
blist.sort(key=lambda x: x[1])
# durum verisi paleti
pal, idx = [], []
seen = {}
for d in bdata:
    k = json.dumps(d, separators=(",", ":"))
    if k not in seen: seen[k] = len(pal); pal.append(d)
    idx.append(seen[k])
assert len(pal) < 65536
data = {
    "protocol": 777, "version": "26.3",
    "blocks": blist,
    "statePal": pal,
    "stateIdx": base64.b64encode(struct.pack(f"<{len(idx)}H", *idx)).decode(),
    "items": reg("item"),
    "entities": [[e[1], e[2], e[3], e[4]] for e in sorted(ents)],
    "menus": reg("menu"),
    "components": reg("data_component_type"),
    "particles": reg("particle_type"),
    "attributes": reg("attribute"),
    "mobEffects": reg("mob_effect"),
    "consumeEffects": reg("consume_effect_type"),
    "blockEntities": reg("block_entity_type"),
    "sounds": reg("sound_event"),
    "villagerTypes": reg("villager_type"),
    "professions": reg("villager_profession"),
    "hardness": mining["blocks"],
    "tools": mining["tools"],
    "soundTypes": mining["soundTypes"],
    "blockSound": mining["blockSound"],
}
json.dump(data, open(out, "w"), separators=(",", ":"))
print("blocks", len(blist), "states", len(idx), "pal", len(pal), "items", len(data["items"]))
