// Pisan Mobil — dünya: blok durumu kayıtları, chunk ayrıştırma, ışık, blok sorgu.
"use strict";
(function () {
const { Reader } = (typeof module !== "undefined" ? require("./core.js") : window.Core);

// ---------------------------------------------------------------- kayıtlar (reg.json)
class Registry {
  constructor(d) {
    this.d = d;
    this.blocks = d.blocks; // [ad, ilkId, durumSayısı, [[özellik,[değerler]]], varsayılanOfset]
    this.firsts = Int32Array.from(this.blocks, b => b[1]);
    const raw = atob(d.stateIdx); this.stateIdx = new Uint16Array(raw.length / 2);
    for (let i = 0; i < this.stateIdx.length; i++) this.stateIdx[i] = raw.charCodeAt(i * 2) | raw.charCodeAt(i * 2 + 1) << 8;
    this.pal = d.statePal; this.nStates = this.stateIdx.length;
    this.flags = new Uint8Array(this.nStates); this.light = new Uint8Array(this.nStates);
    for (let i = 0; i < this.nStates; i++) { const p = this.pal[this.stateIdx[i]]; this.flags[i] = p[0]; this.light[i] = p[1]; }
    this.byName = {}; this.blocks.forEach((b, i) => this.byName[b[0]] = i);
    this.blockOf = new Uint16Array(this.nStates);
    this.blocks.forEach((b, i) => this.blockOf.fill(i, b[1], b[1] + b[2]));
    this.itemIds = {}; d.items.forEach((n, i) => this.itemIds[n] = i);
    this._props = new Map();
    this.globalBits = Math.ceil(Math.log2(this.nStates));
  }
  name(state) { return this.blocks[this.blockOf[state]][0]; }
  props(state) { // {facing:"north", ...}
    let p = this._props.get(state); if (p) return p;
    const b = this.blocks[this.blockOf[state]]; let off = state - b[1]; p = {};
    // Minecraft durum sırası: son özellik en hızlı değişir
    for (let i = b[3].length - 1; i >= 0; i--) { const [k, vals] = b[3][i]; p[k] = vals[off % vals.length]; off = Math.floor(off / vals.length); }
    this._props.set(state, p); return p;
  }
  state(name, props) {
    const b = this.blocks[this.byName[name]]; if (!b) return 0;
    let off = 0;
    for (const [k, vals] of b[3]) { let vi = props && props[k] !== undefined ? vals.indexOf(String(props[k])) : -1; if (vi < 0) vi = vals.indexOf(this.props(b[1] + b[4])[k]); off = off * vals.length + vi; }
    return b[1] + off;
  }
  boxes(state) { return this.pal[this.stateIdx[state]][2]; }
  opaque(state) { return (this.flags[state] & 1) !== 0; }
  air(state) { return (this.flags[state] & 2) !== 0; }
  fluid(state) { return (this.flags[state] & 4) !== 0; }
  lava(state) { return (this.flags[state] & 8) !== 0; }
  solidRender(state) { return (this.flags[state] & 16) !== 0; }
  item(id) { return this.d.items[id]; }
  entity(id) { return this.d.entities[id]; }
}

// ---------------------------------------------------------------- paletli kap okuma
function readContainer(r, entries, maxLinearBits, linearMin, globalBits, out) {
  const bits = r.u8();
  if (bits === 0) { const v = r.vi(); out.fill(v); return true; }
  let palette = null;
  if (bits <= maxLinearBits) { palette = r.list(() => r.vi()); }
  const vpl = Math.floor(64 / bits), n = Math.ceil(entries / vpl), mask = (1 << bits) - 1;
  let i = 0;
  for (let l = 0; l < n; l++) {
    // 64 bit uzun: iki 32 bitlik yarı (büyük uçlu)
    const hi = r.u32(), lo = r.u32();
    for (let k = 0; k < vpl && i < entries; k++, i++) {
      const sh = k * bits; let v;
      if (sh + bits <= 32) v = lo >>> sh & mask;
      else if (sh >= 32) v = hi >>> (sh - 32) & mask;
      else v = (lo >>> sh | hi << (32 - sh)) & mask;
      out[i] = palette ? (palette[v] ?? 0) : v;
    }
  }
  return false;
}

class Section {
  constructor() { this.blocks = new Uint16Array(4096); this.count = 0; this.sky = null; this.bl = null; }
}

class Chunk {
  constructor(x, z, n) { this.x = x; this.z = z; this.sections = new Array(n).fill(null); this.blockEntities = new Map(); this.dirty = new Set(); this.mesh = null; }
}

class World {
  constructor(reg) { this.reg = reg; this.chunks = new Map(); this.minY = -64; this.height = 384; this.nSec = 24; this.listeners = []; this.biomeIds = null; }
  setDimension(minY, height) { this.minY = minY; this.height = height; this.nSec = height >> 4; this.chunks.clear(); }
  key(x, z) { return x * 65536 + z; } // x,z ∈ ±30000 chunk aralığı içinde benzersiz
  chunk(x, z) { return this.chunks.get(x * 65536 + z); }
  readChunk(r) {
    const cx = r.i32(), cz = r.i32();
    // ısı haritaları
    const hm = r.vi(); for (let i = 0; i < hm; i++) { r.vi(); const n = r.vi(); r.o += n * 8; }
    const data = r.barr(); const dr = new Reader(data);
    const ch = new Chunk(cx, cz, this.nSec);
    const tmpBiome = new Uint16Array(64);
    for (let s = 0; s < this.nSec; s++) {
      const sec = new Section();
      sec.count = dr.i16(); dr.i16(); // blok sayısı, sıvı sayısı
      readContainer(dr, 4096, 8, 4, this.reg.globalBits, sec.blocks);
      readContainer(dr, 64, 3, 1, 0, tmpBiome);
      sec.biome = tmpBiome[0];
      ch.sections[s] = sec;
    }
    // blok varlıkları
    const nbe = r.vi();
    for (let i = 0; i < nbe; i++) { const xz = r.u8(), y = r.i16(), type = r.vi(), nbt = r.nbt(); ch.blockEntities.set(((xz >> 4) & 15) + "," + y + "," + (xz & 15), { type, nbt }); }
    this.readLight(r, ch);
    this.chunks.set(this.key(cx, cz), ch);
    this.changed(cx, cz, true);
    return ch;
  }
  readLight(r, ch) {
    const bits = () => { const n = r.vi(), a = []; for (let i = 0; i < n; i++) a.push([r.u32(), r.u32()]); return a; };
    const has = (bs, i) => { const w = bs[i >> 6]; if (!w) return false; const b = i & 63; return b < 32 ? (w[1] >>> b & 1) === 1 : (w[0] >>> (b - 32) & 1) === 1; };
    const sky = bits(), blk = bits(); bits(); bits();
    const skyArr = r.list(() => r.barr().slice()), blkArr = r.list(() => r.barr().slice());
    let si = 0, bi = 0;
    for (let i = 0; i < this.nSec + 2; i++) {
      const sec = ch.sections[i - 1];
      if (has(sky, i)) { const a = skyArr[si++]; if (sec) sec.sky = a; }
      if (has(blk, i)) { const a = blkArr[bi++]; if (sec) sec.bl = a; }
    }
  }
  lightUpdate(r) {
    const cx = r.vi(), cz = r.vi(), ch = this.chunk(cx, cz);
    if (!ch) return; this.readLight(r, ch); this.changed(cx, cz, true);
  }
  unload(cx, cz) { const k = this.key(cx, cz), ch = this.chunks.get(k); if (ch) { this.chunks.delete(k); this.listeners.forEach(l => l.unload && l.unload(ch)); } }
  changed(cx, cz, neighbours, sy) { this.listeners.forEach(l => l.changed && l.changed(cx, cz, neighbours, sy)); }
  get(x, y, z) {
    const ch = this.chunks.get((x >> 4) * 65536 + (z >> 4)); if (!ch) return 0;
    const sy = (y - this.minY) >> 4; if (sy < 0 || sy >= this.nSec) return 0;
    const s = ch.sections[sy]; if (!s) return 0;
    return s.blocks[((y - this.minY) & 15) << 8 | (z & 15) << 4 | (x & 15)];
  }
  loaded(x, z) { return this.chunks.has((x >> 4) * 65536 + (z >> 4)); }
  set(x, y, z, state) {
    const ch = this.chunks.get((x >> 4) * 65536 + (z >> 4)); if (!ch) return;
    const sy = (y - this.minY) >> 4; if (sy < 0 || sy >= this.nSec) return;
    let s = ch.sections[sy]; if (!s) s = ch.sections[sy] = new Section();
    s.blocks[((y - this.minY) & 15) << 8 | (z & 15) << 4 | (x & 15)] = state;
    this.changed(x >> 4, z >> 4, (x & 15) === 0 || (x & 15) === 15 || (z & 15) === 0 || (z & 15) === 15, sy);
  }
  skyLight(x, y, z) {
    const ch = this.chunks.get((x >> 4) * 65536 + (z >> 4)); if (!ch) return 15;
    const sy = (y - this.minY) >> 4; if (sy >= this.nSec) return 15; if (sy < 0) return 0;
    const s = ch.sections[sy]; if (!s || !s.sky) return 15;
    const i = ((y - this.minY) & 15) << 8 | (z & 15) << 4 | (x & 15); return s.sky[i >> 1] >> ((i & 1) * 4) & 15;
  }
  blockLight(x, y, z) {
    const ch = this.chunks.get((x >> 4) * 65536 + (z >> 4)); if (!ch) return 0;
    const sy = (y - this.minY) >> 4; if (sy < 0 || sy >= this.nSec) return 0;
    const s = ch.sections[sy]; if (!s || !s.bl) return 0;
    const i = ((y - this.minY) & 15) << 8 | (z & 15) << 4 | (x & 15); return s.bl[i >> 1] >> ((i & 1) * 4) & 15;
  }
  // Işın: göz konumundan bakış yönünde ilk katı blok
  raycast(ox, oy, oz, dx, dy, dz, maxDist) {
    let x = Math.floor(ox), y = Math.floor(oy), z = Math.floor(oz);
    const sx = Math.sign(dx), sy = Math.sign(dy), sz = Math.sign(dz);
    const tdx = Math.abs(1 / dx), tdy = Math.abs(1 / dy), tdz = Math.abs(1 / dz);
    let tx = (sx > 0 ? x + 1 - ox : ox - x) * tdx, ty = (sy > 0 ? y + 1 - oy : oy - y) * tdy, tz = (sz > 0 ? z + 1 - oz : oz - z) * tdz;
    let face = -1, t = 0;
    while (t <= maxDist) {
      const st = this.get(x, y, z);
      if (st && !this.reg.air(st) && !this.reg.fluid(st)) {
        // modelin kutularıyla ince test
        const hit = this.boxHit(st, x, y, z, ox, oy, oz, dx, dy, dz);
        if (hit) return { x, y, z, face: hit.face >= 0 ? hit.face : face, state: st, t: hit.t, px: ox + dx * hit.t, py: oy + dy * hit.t, pz: oz + dz * hit.t };
      }
      if (tx < ty && tx < tz) { x += sx; t = tx; tx += tdx; face = sx > 0 ? 4 : 5; }
      else if (ty < tz) { y += sy; t = ty; ty += tdy; face = sy > 0 ? 0 : 1; }
      else { z += sz; t = tz; tz += tdz; face = sz > 0 ? 2 : 3; }
    }
    return null;
  }
  boxHit(st, bx, by, bz, ox, oy, oz, dx, dy, dz) {
    let boxes = this.outline ? this.outline(st) : null;
    if (!boxes || !boxes.length) { boxes = this.reg.boxes(st); if (!boxes.length) boxes = [0, 0, 0, 1, 1, 1]; }
    let best = null;
    for (let i = 0; i < boxes.length; i += 6) {
      let tmin = -1e9, tmax = 1e9, f = -1;
      const lo = [bx + boxes[i], by + boxes[i + 1], bz + boxes[i + 2]], hi = [bx + boxes[i + 3], by + boxes[i + 4], bz + boxes[i + 5]], o = [ox, oy, oz], d = [dx, dy, dz];
      let ok = true;
      for (let a = 0; a < 3; a++) {
        if (Math.abs(d[a]) < 1e-9) { if (o[a] < lo[a] || o[a] > hi[a]) { ok = false; break; } continue; }
        let t1 = (lo[a] - o[a]) / d[a], t2 = (hi[a] - o[a]) / d[a], f1 = [4, 0, 2][a], f2 = [5, 1, 3][a];
        if (t1 > t2) { [t1, t2] = [t2, t1]; [f1, f2] = [f2, f1]; }
        if (t1 > tmin) { tmin = t1; f = f1; } if (t2 < tmax) tmax = t2;
        if (tmin > tmax) { ok = false; break; }
      }
      // yüz: ışının girdiği yüzün dışa bakan yönü (0 aşağı,1 yukarı,2 kuzey,3 güney,4 batı,5 doğu)
      if (ok && tmax >= 0 && (!best || tmin < best.t)) best = { t: Math.max(0, tmin), face: f === 4 ? 4 : f === 5 ? 5 : f === 0 ? 0 : f === 1 ? 1 : f === 2 ? 2 : 3 };
    }
    if (best) { // girilen yüz, ışının o eksendeki yönünün tersidir
      const axis = [1, 1, 2, 2, 0, 0][best.face]; const comp = [dx, dy, dz][axis];
      best.face = axis === 1 ? (comp > 0 ? 0 : 1) : axis === 2 ? (comp > 0 ? 2 : 3) : (comp > 0 ? 4 : 5);
    }
    return best;
  }
}

const WorldMod = { Registry, World, Chunk, Section, readContainer };
if (typeof module !== "undefined") module.exports = WorldMod; else window.WorldMod = WorldMod;
})();
