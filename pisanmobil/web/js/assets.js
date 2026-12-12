// Pisan Mobil — varlıklar: zip okuyucu, katmanlı paketler (Mojang istemci jar'ı + sunucu paketleri),
// blok durumu → model pişirme, eşya model tanımları, doku dizisi.
"use strict";
(function () {
const isNode = typeof module !== "undefined";
const Net = isNode ? require("./net.js") : window.Net;
const TD = new TextDecoder();

// ---------------------------------------------------------------- zip
class Zip {
  constructor(buf) {
    this.b = buf; this.dv = new DataView(buf.buffer, buf.byteOffset, buf.byteLength); this.files = new Map();
    let e = buf.length - 22; while (e >= 0 && this.dv.getUint32(e, true) !== 0x06054b50) e--;
    if (e < 0) throw new Error("zip değil");
    let n = this.dv.getUint16(e + 10, true), p = this.dv.getUint32(e + 16, true);
    for (let i = 0; i < n; i++) {
      if (this.dv.getUint32(p, true) !== 0x02014b50) break;
      const method = this.dv.getUint16(p + 10, true), csize = this.dv.getUint32(p + 20, true), usize = this.dv.getUint32(p + 24, true);
      const nl = this.dv.getUint16(p + 28, true), xl = this.dv.getUint16(p + 30, true), cl = this.dv.getUint16(p + 32, true), lo = this.dv.getUint32(p + 42, true);
      const name = TD.decode(buf.subarray(p + 46, p + 46 + nl));
      if (!name.endsWith("/")) this.files.set(name, { method, csize, usize, lo });
      p += 46 + nl + xl + cl;
    }
  }
  has(n) { return this.files.has(n); }
  get(n) {
    const f = this.files.get(n); if (!f) return null;
    const nl = this.dv.getUint16(f.lo + 26, true), xl = this.dv.getUint16(f.lo + 28, true), s = f.lo + 30 + nl + xl;
    const data = this.b.subarray(s, s + f.csize);
    if (f.method === 0) return data;
    if (f.method === 8) return Net.inflate(data, f.usize, true).subarray(0, f.usize);
    throw new Error("zip yöntemi " + f.method);
  }
  list(prefix) { const a = []; for (const k of this.files.keys()) if (k.startsWith(prefix)) a.push(k); return a; }
}

const DIRS = ["down", "up", "north", "south", "west", "east"];
const DIRV = [[0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0]];
const SHADE = [0.5, 1, 0.8, 0.8, 0.6, 0.6];
const ns = id => id.includes(":") ? id : "minecraft:" + id;
const split = id => { id = ns(id); const i = id.indexOf(":"); return [id.slice(0, i), id.slice(i + 1)]; };

// Yön döndürme (blok durumu x/y dönüşü): vektörü 90° adımlarla döndürür
function rotX(v, a) { // x ekseni etrafında (vanilla: x dönüşü yukarıdan kuzeye doğru)
  let [x, y, z] = v; for (let i = 0; i < a / 90; i++) { const ny = z, nz = -y; y = ny; z = nz; } return [x, y, z];
}
function rotY(v, a) { let [x, y, z] = v; for (let i = 0; i < a / 90; i++) { const nx = -z, nz = x; x = nx; z = nz; } return [x, y, z]; }
function dirOf(v) { for (let i = 0; i < 6; i++) { const d = DIRV[i]; if (Math.abs(d[0] - v[0]) < 1e-3 && Math.abs(d[1] - v[1]) < 1e-3 && Math.abs(d[2] - v[2]) < 1e-3) return i; } return -1; }

class Assets {
  constructor() { this.packs = []; this.jsonCache = new Map(); this.models = new Map(); this.texIndex = new Map(); this.texList = []; this.texInfo = []; this.baked = new Map(); this.itemDefs = new Map(); this.version = 0; this.forceTrans = new Set(); }
  addPack(zip, name) { this.packs.push({ zip, name }); this.jsonCache.clear(); this.models.clear(); this.baked.clear(); this.itemDefs.clear(); this.version++; }
  removePack(name) { this.packs = this.packs.filter(p => p.name !== name); this.jsonCache.clear(); this.models.clear(); this.baked.clear(); this.itemDefs.clear(); this.version++; }
  file(path) { for (let i = this.packs.length - 1; i >= 0; i--) { const b = this.packs[i].zip.get(path); if (b) return b; } return null; }
  path(id, dir, ext) { const [n, p] = split(id); return "assets/" + n + "/" + dir + "/" + p + ext; }
  json(path) {
    if (this.jsonCache.has(path)) return this.jsonCache.get(path);
    const b = this.file(path); let v = null;
    if (b) try { v = JSON.parse(TD.decode(b).replace(/^﻿/, "")); } catch (e) { console.warn("json", path, e.message); }
    this.jsonCache.set(path, v); return v;
  }

  // -------------------------------------------------------------- modeller
  model(id) {
    id = ns(id); if (this.models.has(id)) return this.models.get(id);
    this.models.set(id, null);
    const j = this.json(this.path(id, "models", ".json"));
    let m = { textures: {}, elements: null, display: {}, ao: true, generated: false, gui_light: "side" };
    if (j) {
      if (j.parent) {
        const pid = ns(j.parent);
        if (pid === "minecraft:builtin/generated") m.generated = true;
        else if (pid !== "minecraft:builtin/entity") { const p = this.model(pid); if (p) m = { textures: { ...p.textures }, elements: p.elements, display: { ...p.display }, ao: p.ao, generated: p.generated, gui_light: p.gui_light }; }
      }
      Object.assign(m.textures, j.textures || {});
      if (j.elements) m.elements = j.elements;
      if (j.display) Object.assign(m.display, j.display);
      if (j.ambientocclusion === false) m.ao = false;
      if (j.gui_light) m.gui_light = j.gui_light;
    }
    this.models.set(id, m); return m;
  }
  resolveTex(m, ref, depth = 0) {
    if (!ref) return "minecraft:missingno";
    if (typeof ref === "object") { const n = ns(ref.sprite || "missingno"); if (ref.force_translucent) this.forceTrans.add(n); return n; }
    if (ref[0] === "#") { if (depth > 10) return "minecraft:missingno"; return this.resolveTex(m, m.textures[ref.slice(1)], depth + 1); }
    return ns(ref);
  }
  // Doku kaydı: ad → dizi katmanı (çizici yükler)
  tex(id) {
    let i = this.texIndex.get(id); if (i !== undefined) return i;
    i = this.texList.length; this.texList.push(id); this.texIndex.set(id, i); this.texInfo.push(null); this.texDirty = true; return i;
  }
  texBytes(id) { return this.file(this.path(id, "textures", ".png")); }
  texMeta(id) { return this.json(this.path(id, "textures", ".png.mcmeta")); }

  // Bir modeli dörtgen listesine pişir: { pos[12], uv[8], tex, tint, cull, shade, dir, ao }
  bakeModel(id, xr = 0, yr = 0, uvlock = false) {
    const m = this.model(id); if (!m) return [];
    if (m.generated && !m.elements) return this.bakeGenerated(m);
    const out = [];
    for (const el of m.elements || []) {
      const [x1, y1, z1] = el.from, [x2, y2, z2] = el.to;
      for (const dn in el.faces) {
        const f = el.faces[dn], d = DIRS.indexOf(dn); if (d < 0) continue;
        let uv = f.uv;
        if (!uv) uv = defaultUV(d, x1, y1, z1, x2, y2, z2);
        let c = faceCorners(d, x1, y1, z1, x2, y2, z2);
        // eleman dönüşü
        if (el.rotation && el.rotation.angle) c = c.map(p => rotElem(p, el.rotation));
        // blok durumu dönüşü (8,8,8 etrafında)
        let nd = DIRV[d];
        if (xr || yr) {
          c = c.map(p => { let q = [p[0] - 8, p[1] - 8, p[2] - 8]; q = rotX(q, xr); q = rotY(q, yr); return [q[0] + 8, q[1] + 8, q[2] + 8]; });
          nd = rotY(rotX(nd, xr), yr);
        }
        const dir = dirOf(nd);
        let rot = f.rotation || 0;
        if (uvlock && (xr || yr)) { uv = lockUV(dir, c); rot = 0; }
        const uvc = uvCorners(uv, rot);
        let cull = f.cullface ? DIRS.indexOf(f.cullface === "bottom" ? "down" : f.cullface) : -1;
        if (cull >= 0 && (xr || yr)) cull = dirOf(rotY(rotX(DIRV[cull], xr), yr));
        const pos = new Float32Array(12); for (let i = 0; i < 4; i++) { pos[i * 3] = c[i][0] / 16; pos[i * 3 + 1] = c[i][1] / 16; pos[i * 3 + 2] = c[i][2] / 16; }
        const tname = this.resolveTex(m, f.texture);
        out.push({ pos, uv: new Float32Array(uvc), tex: this.tex(tname), tname, tint: f.tintindex ?? -1, cull, dir, shade: el.shade !== false, ao: m.ao, emit: el.light_emission || 0,
          full: isFullFace(dir, c) });
      }
    }
    return out;
  }
  // builtin/generated: katman dokularından kalınlığı 1 piksel olan model (ön/arka yüz + kenar pikselleri)
  bakeGenerated(m) {
    const out = [];
    for (let l = 0; l < 8; l++) {
      const t = m.textures["layer" + l]; if (!t) break;
      const tname = this.resolveTex(m, t), ti = this.tex(tname), z1 = 7.5 / 16, z2 = 8.5 / 16;
      out.push({ pos: new Float32Array([0, 1, z2, 0, 0, z2, 1, 0, z2, 1, 1, z2]), uv: new Float32Array([0, 0, 0, 1, 1, 1, 1, 0]), tex: ti, tname, tint: l, cull: -1, dir: 3, shade: true, ao: false, emit: 0, gen: true });
      out.push({ pos: new Float32Array([1, 1, z1, 1, 0, z1, 0, 0, z1, 0, 1, z1]), uv: new Float32Array([1, 0, 1, 1, 0, 1, 0, 0]), tex: ti, tname, tint: l, cull: -1, dir: 2, shade: true, ao: false, emit: 0, gen: true });
      out.push({ edges: true, tex: ti, tname, tint: l });
    }
    return out;
  }

  // -------------------------------------------------------------- blok durumları
  // durum kimliği → pişmiş dörtgenler (çoklu parça birleşik); rastgele varyantta ilkini seçer (konuma göre seçim çizicide)
  blockModel(reg, state) {
    let b = this.baked.get(state); if (b) return b;
    const name = reg.name(state), props = reg.props(state);
    const bs = this.json(this.path(name, "blockstates", ".json"));
    const parts = []; // [{ variants:[ {quads, weight} ] }]
    const bake = v => ({ quads: this.bakeModel(v.model, v.x || 0, v.y || 0, !!v.uvlock), weight: v.weight || 1 });
    if (bs && bs.variants) {
      let best = null;
      for (const key in bs.variants) {
        if (key === "" || key === "normal") { if (!best) best = bs.variants[key]; continue; }
        const ok = key.split(",").every(kv => { const [k, v] = kv.split("="); return props[k] === v; });
        if (ok) { best = bs.variants[key]; break; }
      }
      if (best) parts.push((Array.isArray(best) ? best : [best]).map(bake));
    } else if (bs && bs.multipart) {
      for (const p of bs.multipart) {
        if (p.when && !matchWhen(p.when, props)) continue;
        parts.push((Array.isArray(p.apply) ? p.apply : [p.apply]).map(bake));
      }
    }
    b = { parts, name, fluid: null };
    this.baked.set(state, b); return b;
  }

  // -------------------------------------------------------------- eşya modelleri
  itemDef(id) {
    id = ns(id); if (this.itemDefs.has(id)) return this.itemDefs.get(id);
    const j = this.json(this.path(id, "items", ".json")); const d = j ? j.model : null;
    this.itemDefs.set(id, d); return d;
  }
  // Eşya için model kimliği ve renk tonları seç: ctx { display, cmd (custom_model_data), using, damage }
  pickItemModel(item, ctx = {}) {
    const c = item.comp || {};
    const defId = c.item_model || item.name;
    let node = this.itemDef(defId), res = [];
    const cmd = c.custom_model_data || {};
    const walk = (n, tr) => {
      if (!n) return;
      const t = ns(n.type || "minecraft:model");
      switch (t) {
        case "minecraft:model": res.push({ model: n.model, tints: n.tints || [], tr }); break;
        case "minecraft:composite": for (const s of n.models || []) walk(s, tr); break;
        case "minecraft:condition": {
          let v = false; const p = ns(n.property || "");
          if (p === "minecraft:custom_model_data") v = !!(cmd.flags && cmd.flags[n.index || 0]);
          else if (p === "minecraft:using_item") v = !!ctx.using;
          else if (p === "minecraft:damaged") v = (c.damage || 0) > 0;
          else if (p === "minecraft:has_component") v = c[n.component && n.component.replace("minecraft:", "")] !== undefined;
          else if (p === "minecraft:view_entity") v = !!ctx.self;
          walk(v ? n.on_true : n.on_false, n.transformation || tr); break;
        }
        case "minecraft:select": {
          const p = ns(n.property || ""); let v;
          if (p === "minecraft:custom_model_data") v = cmd.strings ? cmd.strings[n.index || 0] : undefined;
          else if (p === "minecraft:display_context") v = ctx.display || "gui";
          else if (p === "minecraft:charge_type") v = "none";
          else if (p === "minecraft:trim_material") v = c.trim ? c.trim.material : undefined;
          else if (p === "minecraft:block_state") v = c.block_state ? c.block_state[n.block_state_property] : undefined;
          else if (p === "minecraft:main_hand") v = "right";
          let hit = null;
          if (v !== undefined) for (const cs of n.cases || []) { const w = Array.isArray(cs.when) ? cs.when : [cs.when]; if (w.some(x => String(x) === String(v) || ns(String(x)) === ns(String(v)))) { hit = cs.model; break; } }
          walk(hit || n.fallback, n.transformation || tr); break;
        }
        case "minecraft:range_dispatch": {
          const p = ns(n.property || ""); let v = 0;
          if (p === "minecraft:custom_model_data") v = cmd.floats ? (cmd.floats[n.index || 0] || 0) : 0;
          else if (p === "minecraft:damage") v = c.max_damage ? (c.damage || 0) / c.max_damage : 0;
          else if (p === "minecraft:count") v = (item.count || 1) / (c.max_stack_size || 64);
          else if (p === "minecraft:time") v = ctx.time || 0;
          v *= n.scale ?? 1;
          let hit = null; for (const e of n.entries || []) if (v >= e.threshold) hit = e.model;
          walk(hit || n.fallback, n.transformation || tr); break;
        }
        case "minecraft:special": if (n.base) res.push({ model: n.base, tints: [], tr: n.transformation || tr, special: n.model && n.model.type }); break;
        case "minecraft:bundle/selected_item": case "minecraft:empty": break;
        default: if (n.model && typeof n.model === "string") res.push({ model: n.model, tints: n.tints || [], tr });
      }
    };
    walk(node, null);
    if (!res.length) res.push({ model: "minecraft:item/" + split(defId)[1], tints: [], tr: null });
    return res;
  }
}

function matchWhen(w, props) {
  if (w.OR) return w.OR.some(x => matchWhen(x, props));
  if (w.AND) return w.AND.every(x => matchWhen(x, props));
  for (const k in w) { const vals = String(w[k]).split("|"); let neg = false; if (vals[0][0] === "!") { neg = true; vals[0] = vals[0].slice(1); } const m = vals.includes(props[k]); if (m === neg) return false; }
  return true;
}
function defaultUV(d, x1, y1, z1, x2, y2, z2) {
  switch (d) {
    case 0: return [x1, 16 - z2, x2, 16 - z1];
    case 1: return [x1, z1, x2, z2];
    case 2: return [16 - x2, 16 - y2, 16 - x1, 16 - y1];
    case 3: return [x1, 16 - y2, x2, 16 - y1];
    case 4: return [z1, 16 - y2, z2, 16 - y1];
    default: return [16 - z2, 16 - y2, 16 - z1, 16 - y1];
  }
}
// köşe sırası: (u0,v0) (u0,v1) (u1,v1) (u1,v0) — saat yönü tersine, dışa bakan
function faceCorners(d, x1, y1, z1, x2, y2, z2) {
  switch (d) {
    case 0: return [[x1, y1, z2], [x1, y1, z1], [x2, y1, z1], [x2, y1, z2]];
    case 1: return [[x1, y2, z1], [x1, y2, z2], [x2, y2, z2], [x2, y2, z1]];
    case 2: return [[x2, y2, z1], [x2, y1, z1], [x1, y1, z1], [x1, y2, z1]];
    case 3: return [[x1, y2, z2], [x1, y1, z2], [x2, y1, z2], [x2, y2, z2]];
    case 4: return [[x1, y2, z1], [x1, y1, z1], [x1, y1, z2], [x1, y2, z2]];
    default: return [[x2, y2, z2], [x2, y1, z2], [x2, y1, z1], [x2, y2, z1]];
  }
}
function uvCorners(uv, rot) {
  const [u0, v0, u1, v1] = uv.map(v => v / 16);
  const c = [[u0, v0], [u0, v1], [u1, v1], [u1, v0]];
  const s = ((rot / 90) | 0) & 3; const r = [];
  for (let i = 0; i < 4; i++) r.push(...c[(i + s) & 3]);
  return r;
}
function lockUV(dir, c) { // dünya hizalı UV (uvlock)
  const xs = c.map(p => p[0]), ys = c.map(p => p[1]), zs = c.map(p => p[2]);
  const x1 = Math.min(...xs), x2 = Math.max(...xs), y1 = Math.min(...ys), y2 = Math.max(...ys), z1 = Math.min(...zs), z2 = Math.max(...zs);
  return defaultUV(dir, x1, y1, z1, x2, y2, z2);
}
function rotElem(p, r) {
  const o = r.origin || [8, 8, 8], a = r.angle * Math.PI / 180, cs = Math.cos(a), sn = Math.sin(a);
  let x = p[0] - o[0], y = p[1] - o[1], z = p[2] - o[2];
  let sc = r.rescale ? 1 / Math.cos(Math.abs(a)) : 1;
  if (r.axis === "x") { const ny = y * cs - z * sn, nz = y * sn + z * cs; y = ny * sc; z = nz * sc; }
  else if (r.axis === "y") { const nx = x * cs + z * sn, nz = -x * sn + z * cs; x = nx * sc; z = nz * sc; }
  else { const nx = x * cs - y * sn, ny = x * sn + y * cs; x = nx * sc; y = ny * sc; }
  return [x + o[0], y + o[1], z + o[2]];
}
function isFullFace(dir, c) {
  const ax = [1, 1, 2, 2, 0, 0][dir], val = dir & 1 ? 16 : 0;
  if (!c.every(p => Math.abs(p[ax] - val) < 1e-3)) return false;
  const o = [0, 1, 2].filter(a => a !== ax);
  const lo0 = Math.min(...c.map(p => p[o[0]])), hi0 = Math.max(...c.map(p => p[o[0]])), lo1 = Math.min(...c.map(p => p[o[1]])), hi1 = Math.max(...c.map(p => p[o[1]]));
  return lo0 <= 1e-3 && hi0 >= 16 - 1e-3 && lo1 <= 1e-3 && hi1 >= 16 - 1e-3;
}

const AssetsMod = { Zip, Assets, DIRS, DIRV, SHADE, ns, split };
if (isNode) module.exports = AssetsMod; else window.AssetsMod = AssetsMod;
})();
