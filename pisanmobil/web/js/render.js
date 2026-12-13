// Pisan Mobil — WebGL2 çizici: doku dizisi, chunk bölümü meshleme (yumuşak ışık + AO), sıvılar, gökyüzü, sis.
"use strict";
(function () {
const { DIRV, SHADE } = window.AssetsMod;

// ---------------------------------------------------------------- matris yardımcıları
const M4 = {
  persp(fov, asp, n, f) { const t = 1 / Math.tan(fov / 2), o = new Float32Array(16); o[0] = t / asp; o[5] = t; o[10] = (f + n) / (n - f); o[11] = -1; o[14] = 2 * f * n / (n - f); return o; },
  mul(a, b) { const o = new Float32Array(16); for (let c = 0; c < 4; c++) for (let r = 0; r < 4; r++) { let s = 0; for (let k = 0; k < 4; k++) s += a[k * 4 + r] * b[c * 4 + k]; o[c * 4 + r] = s; } return o; },
  ident() { const o = new Float32Array(16); o[0] = o[5] = o[10] = o[15] = 1; return o; },
  // Minecraft yönleri: yaw 0 = +Z, pitch + = aşağı
  view(yaw, pitch) {
    const y = yaw * Math.PI / 180, p = pitch * Math.PI / 180;
    const f = [-Math.sin(y) * Math.cos(p), -Math.sin(p), Math.cos(y) * Math.cos(p)];
    let r = [f[2], 0, -f[0]]; const rl = Math.hypot(r[0], r[2]) || 1; r = [-r[0] / rl, 0, -r[2] / rl];
    const u = [r[1] * f[2] - r[2] * f[1], r[2] * f[0] - r[0] * f[2], r[0] * f[1] - r[1] * f[0]];
    const o = new Float32Array(16);
    o[0] = r[0]; o[4] = r[1]; o[8] = r[2];
    o[1] = u[0]; o[5] = u[1]; o[9] = u[2];
    o[2] = -f[0]; o[6] = -f[1]; o[10] = -f[2]; o[15] = 1;
    return o;
  },
  translate(m, x, y, z) { const o = Float32Array.from(m); o[12] += m[0] * x + m[4] * y + m[8] * z; o[13] += m[1] * x + m[5] * y + m[9] * z; o[14] += m[2] * x + m[6] * y + m[10] * z; o[15] += m[3] * x + m[7] * y + m[11] * z; return o; },
  scale(m, x, y, z) { const o = Float32Array.from(m); for (let i = 0; i < 4; i++) { o[i] *= x; o[4 + i] *= y; o[8 + i] *= z; } return o; },
  rotY(m, a) { const c = Math.cos(a), s = Math.sin(a), r = M4.ident(); r[0] = c; r[2] = -s; r[8] = s; r[10] = c; return M4.mul(m, r); },
  rotX(m, a) { const c = Math.cos(a), s = Math.sin(a), r = M4.ident(); r[5] = c; r[6] = s; r[9] = -s; r[10] = c; return M4.mul(m, r); },
  rotZ(m, a) { const c = Math.cos(a), s = Math.sin(a), r = M4.ident(); r[0] = c; r[1] = s; r[4] = -s; r[5] = c; return M4.mul(m, r); },
  quat(m, q) { // [x,y,z,w]
    const [x, y, z, w] = q, r = M4.ident();
    r[0] = 1 - 2 * (y * y + z * z); r[1] = 2 * (x * y + z * w); r[2] = 2 * (x * z - y * w);
    r[4] = 2 * (x * y - z * w); r[5] = 1 - 2 * (x * x + z * z); r[6] = 2 * (y * z + x * w);
    r[8] = 2 * (x * z + y * w); r[9] = 2 * (y * z - x * w); r[10] = 1 - 2 * (x * x + y * y);
    return M4.mul(m, r);
  },
};

const VS = `#version 300 es
layout(location=0) in vec3 aPos; layout(location=1) in vec2 aUV; layout(location=2) in uint aLayer; layout(location=3) in vec2 aLight; layout(location=4) in vec4 aColor;
uniform mat4 uVP; uniform mat4 uModel; uniform vec3 uOrigin;
out vec2 vUV; flat out uint vLayer; out vec4 vColor; out vec2 vLight; out float vDist;
void main(){ vec3 p = (uModel * vec4(aPos, 1.0)).xyz + uOrigin; gl_Position = uVP * vec4(p, 1.0); vUV = aUV * 2.0; vLayer = aLayer; vColor = aColor; vLight = aLight; vDist = length(p.xz); }`;
const FS = `#version 300 es
precision highp float; precision highp sampler2DArray;
uniform sampler2DArray uTex; uniform float uSky; uniform vec3 uFog; uniform vec2 uFogRange; uniform float uAlphaTest; uniform float uGamma; uniform vec4 uTint; uniform float uFullBright;
in vec2 vUV; flat in uint vLayer; in vec4 vColor; in vec2 vLight; in float vDist; out vec4 o;
float br(float l){ return l / (4.0 - 3.0 * l); }
void main(){
  vec4 t = texture(uTex, vec3(vUV, float(vLayer)));
  if (t.a < uAlphaTest) discard;
  float s = br(vLight.x) * uSky, b = br(vLight.y);
  vec3 bl = vec3(b, b * ((b * 0.6 + 0.4) * 0.6 + 0.4), b * (b * b * 0.6 + 0.4));
  vec3 L = max(vec3(s), bl);
  L = mix(L, 1.0 - pow(1.0 - L, vec3(4.0)), uGamma);
  L = clamp(L * 0.96 + 0.03, 0.0, 1.0);
  L = mix(L, vec3(1.0), uFullBright);
  vec3 c = t.rgb * vColor.rgb * L * uTint.rgb;
  float f = clamp((vDist - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);
  o = vec4(mix(c, uFog, f), t.a * vColor.a * uTint.a);
}`;

const STRIDE = 24;
class Section { constructor() { this.vao = [null, null, null]; this.buf = [null, null, null]; this.n = [0, 0, 0]; } }

class Renderer {
  constructor(canvas, assets, reg, world, client) {
    this.canvas = canvas; this.A = assets; this.reg = reg; this.world = world; this.client = client;
    const gl = this.gl = canvas.getContext("webgl2", { antialias: false, alpha: false, powerPreference: "high-performance" });
    if (!gl) throw new Error("WebGL2 desteklenmiyor");
    this.sections = new Map(); this.dirty = new Set(); this.fov = 70; this.dist = 8; this.gamma = 0.5;
    this.prog = this.program(VS, FS);
    this.u = {}; for (const n of ["uVP", "uModel", "uOrigin", "uTex", "uSky", "uFog", "uFogRange", "uAlphaTest", "uGamma", "uTint", "uFullBright"]) this.u[n] = gl.getUniformLocation(this.prog, n);
    this.quadIdx = gl.createBuffer(); this.idxCap = 0; this.ensureIdx(16384);
    this.cullMask = new Map(); this.stats = { meshed: 0, quads: 0, ms: 0 };
    world.listeners.push(this);
    this.biomeCache = new Map();
  }
  program(vs, fs) {
    const gl = this.gl, sh = (t, s) => { const x = gl.createShader(t); gl.shaderSource(x, s); gl.compileShader(x); if (!gl.getShaderParameter(x, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(x)); return x; };
    const p = gl.createProgram(); gl.attachShader(p, sh(gl.VERTEX_SHADER, vs)); gl.attachShader(p, sh(gl.FRAGMENT_SHADER, fs)); gl.linkProgram(p);
    if (!gl.getProgramParameter(p, gl.LINK_STATUS)) throw new Error(gl.getProgramInfoLog(p)); return p;
  }
  ensureIdx(quads) {
    if (quads <= this.idxCap) return; const gl = this.gl; let cap = Math.max(quads, this.idxCap * 2);
    const a = new Uint32Array(cap * 6); for (let i = 0; i < cap; i++) { const v = i * 4, o = i * 6; a[o] = v; a[o + 1] = v + 1; a[o + 2] = v + 2; a[o + 3] = v; a[o + 4] = v + 2; a[o + 5] = v + 3; }
    gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.quadIdx); gl.bufferData(gl.ELEMENT_ARRAY_BUFFER, a, gl.STATIC_DRAW); this.idxCap = cap;
  }

  // -------------------------------------------------------------- dokular
  async decode(bytes) {
    const bmp = await createImageBitmap(new Blob([bytes], { type: "image/png" }));
    const c = new OffscreenCanvas(bmp.width, bmp.height), x = c.getContext("2d", { willReadFrequently: true });
    x.drawImage(bmp, 0, 0); const d = x.getImageData(0, 0, bmp.width, bmp.height); bmp.close && bmp.close(); return d;
  }
  async image(path) { const b = this.A.file(path); return b ? this.decode(b) : null; }
  // Tüm kayıtlı dokuları yükle; spare: sonradan eklenecek eşya dokuları için boş katman
  async buildTextures(progress) {
    const A = this.A, gl = this.gl, list = A.texList, imgs = new Array(list.length);
    let S = 16;
    for (let i = 0; i < list.length; i++) {
      const b = A.texBytes(list[i]); let img = null;
      if (b) try { img = await this.decode(b); } catch (e) { }
      imgs[i] = img; if (img) S = Math.max(S, Math.min(img.width, 64));
      if (progress && i % 64 === 0) progress(i / list.length);
    }
    this.S = S; const cap = Math.min(gl.getParameter(gl.MAX_ARRAY_TEXTURE_LAYERS), list.length + 768);
    this.texCap = cap; this.anim = [];
    const tex = this.tex = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D_ARRAY, tex);
    const levels = Math.floor(Math.log2(S)) + 1;
    gl.texStorage3D(gl.TEXTURE_2D_ARRAY, Math.min(levels, 5), gl.RGBA8, S, S, cap);
    this.uploaded = 0;
    for (let i = 0; i < list.length; i++) this.uploadLayer(i, imgs[i]);
    this.finishTextures();
  }
  uploadLayer(i, img) {
    const gl = this.gl, S = this.S, A = this.A; if (i >= this.texCap) return;
    let info = { trans: 0, frames: 1 };
    if (!img) { img = missing(S); }
    const meta = A.texMeta(A.texList[i]);
    let fw = img.width, fh = img.width; // kare kareler (animasyon dikey şerit)
    const frames = Math.max(1, Math.floor(img.height / fw));
    if (meta && meta.animation && frames > 1) {
      const order = meta.animation.frames ? meta.animation.frames.map(f => typeof f === "number" ? { i: f, t: meta.animation.frametime || 1 } : { i: f.index, t: f.time || meta.animation.frametime || 1 }) : Array.from({ length: frames }, (_, k) => ({ i: k, t: meta.animation.frametime || 1 }));
      const fr = []; for (let k = 0; k < frames; k++) fr.push(this.scaleTo(crop(img, 0, k * fw, fw, fw), S));
      this.anim.push({ layer: i, frames: fr, order, at: 0, tick: 0, interp: !!meta.animation.interpolate });
      info.frames = frames;
    } else if (img.height !== img.width) fh = img.height;
    const base = this.scaleTo(img.height === img.width || frames > 1 ? crop(img, 0, 0, fw, fw) : img, S);
    // saydamlık türü
    const d = base.data; let cut = false, tr = false;
    for (let k = 3; k < d.length; k += 4) { const a = d[k]; if (a === 0) cut = true; else if (a < 255) { tr = true; break; } }
    info.trans = tr || A.forceTrans.has(A.texList[i]) ? 2 : cut ? 1 : 0;
    // eşya kenarları için özgün çözünürlükte saydamlık maskesi (yalnızca küçük dokular)
    if (cut && fw <= 64) { const src = img.height === img.width || frames > 1 ? crop(img, 0, 0, fw, fw) : null; if (src) { const a = new Uint8Array(fw * fw); for (let k = 0; k < a.length; k++) a[k] = src.data[k * 4 + 3]; info.mask = { w: fw, a }; } }
    A.texInfo[i] = info;
    gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.tex);
    gl.texSubImage3D(gl.TEXTURE_2D_ARRAY, 0, 0, 0, i, S, S, 1, gl.RGBA, gl.UNSIGNED_BYTE, base.data);
    this.uploaded = Math.max(this.uploaded, i + 1);
  }
  finishTextures() {
    const gl = this.gl; gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.tex);
    gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_MAG_FILTER, gl.NEAREST);
    gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_MIN_FILTER, gl.NEAREST_MIPMAP_LINEAR);
    gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_WRAP_S, gl.REPEAT); gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_WRAP_T, gl.REPEAT);
    gl.texParameteri(gl.TEXTURE_2D_ARRAY, gl.TEXTURE_MAX_LEVEL, 4);
    gl.generateMipmap(gl.TEXTURE_2D_ARRAY);
    this.A.texDirty = false; this.mipDirty = false;
  }
  // Sonradan eklenen dokular (eşya modelleri, yeni sunucu paketi)
  async syncTextures() {
    const A = this.A; if (!A.texDirty || this.syncing) return; this.syncing = true;
    try {
      for (let i = this.uploaded; i < A.texList.length; i++) { const b = A.texBytes(A.texList[i]); let img = null; if (b) try { img = await this.decode(b); } catch (e) { } this.uploadLayer(i, img); }
      this.finishTextures(); this.redrawAll();
    } finally { this.syncing = false; }
  }
  scaleTo(img, S) {
    if (img.width === S && img.height === S) return img;
    const o = new ImageData(S, S), sx = img.width / S, sy = img.height / S;
    for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) { const si = ((Math.floor(y * sy)) * img.width + Math.floor(x * sx)) * 4, di = (y * S + x) * 4; o.data[di] = img.data[si]; o.data[di + 1] = img.data[si + 1]; o.data[di + 2] = img.data[si + 2]; o.data[di + 3] = img.data[si + 3]; }
    return o;
  }
  tickAnimations() {
    if (!this.anim || !this.anim.length) return; const gl = this.gl; gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.tex); let any = false;
    for (const a of this.anim) {
      if (++a.tick < a.order[a.at].t) continue; a.tick = 0; a.at = (a.at + 1) % a.order.length;
      const f = a.frames[a.order[a.at].i] || a.frames[0];
      gl.texSubImage3D(gl.TEXTURE_2D_ARRAY, 0, 0, 0, a.layer, this.S, this.S, 1, gl.RGBA, gl.UNSIGNED_BYTE, f.data); any = true;
    }
    if (any) { this.animMip = (this.animMip || 0) + 1; if (this.animMip % 4 === 0) gl.generateMipmap(gl.TEXTURE_2D_ARRAY); }
  }
  async loadColormaps() {
    this.grassMap = await this.image("assets/minecraft/textures/colormap/grass.png");
    this.foliageMap = await this.image("assets/minecraft/textures/colormap/foliage.png");
    this.dryMap = await this.image("assets/minecraft/textures/colormap/dry_foliage.png");
  }

  // -------------------------------------------------------------- biyom renkleri
  biome(idx) {
    let b = this.biomeCache.get(idx); if (b) return b;
    const e = ((this.client.regs || {})["minecraft:worldgen/biome"] || [])[idx], d = e && e.data || {};
    const fx = d.effects || {}, at = d.attributes || {};
    const hex = v => typeof v === "string" ? parseInt(v.replace("#", "").slice(-6), 16) : typeof v === "number" ? v & 0xffffff : null;
    const t = Math.min(1, Math.max(0, d.temperature ?? 0.8)), df = Math.min(1, Math.max(0, d.downfall ?? 0.4)) * t;
    const samp = (img, def) => { if (!img) return def; const x = Math.floor((1 - t) * 255), y = Math.floor((1 - df) * 255), i = (y * img.width + x) * 4; return img.data[i] << 16 | img.data[i + 1] << 8 | img.data[i + 2]; };
    b = {
      grass: hex(fx.grass_color) ?? samp(this.grassMap, 0x91bd59),
      foliage: hex(fx.foliage_color) ?? samp(this.foliageMap, 0x77ab2f),
      dry: hex(fx.dry_foliage_color) ?? samp(this.dryMap, 0x8f7a4d),
      water: hex(fx.water_color) ?? 0x3f76e4,
      sky: hex(at["minecraft:visual/sky_color"]) ?? hex(fx.sky_color) ?? 0x78a7ff,
      fog: hex(at["minecraft:visual/fog_color"]) ?? hex(fx.fog_color) ?? 0xc0d8ff,
      swamp: fx.grass_color_modifier === "swamp", dark: fx.grass_color_modifier === "dark_forest",
    };
    if (b.dark) b.grass = ((b.grass & 0xfefefe) + 0x28340a) >> 1;
    this.biomeCache.set(idx, b); return b;
  }
  tintFor(name, idx, props, biome) {
    if (name === "birch_leaves") return 0x80a755;
    if (name === "spruce_leaves") return 0x619961;
    if (name === "lily_pad") return 0x208030;
    if (name === "redstone_wire") { const p = +(props.power || 0) / 15; const r = p * 0.6 + (p > 0 ? 0.4 : 0.3), g = Math.max(0, p * p * 0.7 - 0.5), bb = Math.max(0, p * p * 0.6 - 0.7); return (r * 255 | 0) << 16 | (g * 255 | 0) << 8 | (bb * 255 | 0); }
    if (name === "attached_melon_stem" || name === "attached_pumpkin_stem") return 0xe0c71c;
    if (name === "melon_stem" || name === "pumpkin_stem") { const a = +(props.age || 0); return (a * 32) << 16 | (255 - a * 8) << 8 | a * 4; }
    if (name.includes("water") || name === "bubble_column") return biome.water;
    if (name === "leaf_litter") return biome.dry;
    if (name.endsWith("_leaves") || name === "vine" || name === "mangrove_leaves") return biome.foliage;
    if (name === "pink_petals" || name === "wildflowers") return idx === 1 ? biome.grass : 0xffffff;
    return biome.grass;
  }

  // -------------------------------------------------------------- dünya dinleyicisi
  changed(cx, cz, neighbours, sy) {
    const n = this.world.nSec;
    const mark = (x, z, y) => { if (y === undefined) { for (let s = 0; s < n; s++) this.dirty.add(key(x, s, z)); } else this.dirty.add(key(x, y, z)); };
    mark(cx, cz, sy);
    if (neighbours) { mark(cx - 1, cz, sy); mark(cx + 1, cz, sy); mark(cx, cz - 1, sy); mark(cx, cz + 1, sy); if (sy !== undefined) { if (sy > 0) mark(cx, cz, sy - 1); if (sy < n - 1) mark(cx, cz, sy + 1); } }
  }
  unload(ch) { for (let s = 0; s < this.world.nSec; s++) { const k = key(ch.x, s, ch.z); this.freeSection(k); this.dirty.delete(k); } }
  freeSection(k) { const s = this.sections.get(k); if (!s) return; const gl = this.gl; for (let i = 0; i < 3; i++) { if (s.buf[i]) gl.deleteBuffer(s.buf[i]); if (s.vao[i]) gl.deleteVertexArray(s.vao[i]); } this.sections.delete(k); }
  redrawAll() { for (const k of this.sections.keys()) this.dirty.add(k); for (const ch of this.world.chunks.values()) this.changed(ch.x, ch.z, false); }
  clearAll() { for (const k of [...this.sections.keys()]) this.freeSection(k); this.dirty.clear(); this.biomeCache.clear(); }

  // -------------------------------------------------------------- meshleme
  variant(parts, x, y, z) {
    const out = [];
    for (const vs of parts) {
      if (vs.length === 1) { out.push(vs[0].quads); continue; }
      let h = (x * 3129871) ^ (z * 116129781) ^ y; h = h * h * 42317861 + h * 11; h = (h >> 16) & 0xffff;
      let tot = 0; for (const v of vs) tot += v.weight; let r = h % tot;
      for (const v of vs) { r -= v.weight; if (r < 0) { out.push(v.quads); break; } }
    }
    return out;
  }
  // Komşu yüzü tam örtüyor mu (dir: komşuya bakan yön)
  occludes(state, dir) {
    if (!state) return false;
    const R = this.reg; if (R.solidRender(state)) return true;
    let m = this.cullMask.get(state);
    if (m === undefined) {
      m = 0;
      if (R.opaque(state)) { const b = this.A.blockModel(R, state); for (const vs of b.parts) for (const q of vs[0].quads) if (q.full && q.cull >= 0 && (this.A.texInfo[q.tex] || { trans: 0 }).trans === 0) m |= 1 << q.cull; }
      this.cullMask.set(state, m);
    }
    return (m >> (dir ^ 1) & 1) === 1;
  }
  fluidOf(state) {
    const R = this.reg, n = R.name(state);
    if (n === "water" || n === "lava") { const lv = +(R.props(state).level || 0); return { lava: n === "lava", level: lv }; }
    if (n === "bubble_column" || n === "kelp" || n === "kelp_plant" || n === "seagrass" || n === "tall_seagrass") return { lava: false, level: 0 };
    const p = R.props(state); if (p.waterlogged === "true") return { lava: false, level: 0 };
    return null;
  }
  meshSection(cx, sy, cz) {
    const W = this.world, R = this.reg, A = this.A, ch = W.chunk(cx, cz); if (!ch) return null;
    const sec = ch.sections[sy]; if (!sec || sec.count === 0 && !this.hasFluid(sec)) return [null, null, null];
    const out = [new VB(), new VB(), new VB()];
    const ox = cx * 16, oy = W.minY + sy * 16, oz = cz * 16;
    const biome = this.biome(sec.biome || 0);
    const blocks = sec.blocks;
    for (let i = 0; i < 4096; i++) {
      const st = blocks[i]; if (st === 0 || R.air(st)) continue;
      const lx = i & 15, lz = i >> 4 & 15, ly = i >> 8, x = ox + lx, y = oy + ly, z = oz + lz;
      const fl = this.fluidOf(st);
      if (fl) this.meshFluid(out, fl, x, y, z, lx, ly, lz, biome);
      const name = R.name(st); if (name === "water" || name === "lava" || name === "bubble_column") continue;
      const b = A.blockModel(R, st); if (!b.parts.length) continue;
      const props = R.props(st);
      for (const quads of this.variant(b.parts, x, y, z)) for (const q of quads) {
        if (q.edges) continue;
        if (q.cull >= 0) { const d = DIRV[q.cull], ns = W.get(x + d[0], y + d[1], z + d[2]); if (this.occludes(ns, q.cull)) continue; const ti = A.texInfo[q.tex]; if (ns === st && ti && ti.trans && !name.endsWith("_leaves")) continue; }
        const ti = A.texInfo[q.tex] || { trans: 0 };
        const layer = ti.trans === 2 ? 2 : ti.trans === 1 ? 1 : 0;
        const tint = q.tint >= 0 ? this.tintFor(name, q.tint, props, biome) : 0xffffff;
        this.emitQuad(out[layer], q, x, y, z, lx, ly, lz, tint);
      }
    }
    return out;
  }
  hasFluid(sec) { return false; }
  emitQuad(vb, q, x, y, z, lx, ly, lz, tint) {
    const W = this.world, R = this.reg, d = DIRV[q.dir] || [0, 1, 0], P = q.pos;
    const shade = q.shade ? SHADE[q.dir] ?? 1 : 1;
    const tr = (tint >> 16 & 255) * shade, tg = (tint >> 8 & 255) * shade, tb = (tint & 255) * shade;
    // yüz blok sınırında mı → komşu hücreden örnekle
    const ax = [1, 1, 2, 2, 0, 0][q.dir];
    const onEdge = q.dir >= 0 && P[ax] === P[3 + ax] && P[ax] === P[6 + ax] && (Math.abs(P[ax] - (q.dir & 1 ? 1 : 0)) < 1e-3);
    const bx = x + (onEdge ? d[0] : 0), by = y + (onEdge ? d[1] : 0), bz = z + (onEdge ? d[2] : 0);
    const a1 = ax === 0 ? 1 : 0, a2 = ax === 2 ? 1 : 2;
    const smooth = q.ao !== false;
    vb.need();
    for (let v = 0; v < 4; v++) {
      const px = P[v * 3], py = P[v * 3 + 1], pz = P[v * 3 + 2];
      let sky, blk, ao = 1;
      if (smooth) {
        const c = [px, py, pz], s1 = c[a1] >= 0.5 ? 1 : -1, s2 = c[a2] >= 0.5 ? 1 : -1;
        const e1 = [0, 0, 0], e2 = [0, 0, 0]; e1[a1] = s1; e2[a2] = s2;
        const p0 = [bx, by, bz], p1 = [bx + e1[0], by + e1[1], bz + e1[2]], p2 = [bx + e2[0], by + e2[1], bz + e2[2]], p3 = [bx + e1[0] + e2[0], by + e1[1] + e2[1], bz + e1[2] + e2[2]];
        const o1 = R.solidRender(W.get(p1[0], p1[1], p1[2])), o2 = R.solidRender(W.get(p2[0], p2[1], p2[2]));
        const o3 = (o1 && o2) || R.solidRender(W.get(p3[0], p3[1], p3[2]));
        const o0 = onEdge && R.solidRender(W.get(p0[0], p0[1], p0[2]));
        ao = ((o0 ? 0.2 : 1) + (o1 ? 0.2 : 1) + (o2 ? 0.2 : 1) + (o3 ? 0.2 : 1)) / 4;
        let ss = W.skyLight(p0[0], p0[1], p0[2]), bs = W.blockLight(p0[0], p0[1], p0[2]), n = 1;
        if (!o1) { ss += W.skyLight(p1[0], p1[1], p1[2]); bs += W.blockLight(p1[0], p1[1], p1[2]); n++; }
        if (!o2) { ss += W.skyLight(p2[0], p2[1], p2[2]); bs += W.blockLight(p2[0], p2[1], p2[2]); n++; }
        if (!o3) { ss += W.skyLight(p3[0], p3[1], p3[2]); bs += W.blockLight(p3[0], p3[1], p3[2]); n++; }
        sky = ss / n; blk = bs / n;
      } else { sky = W.skyLight(bx, by, bz); blk = W.blockLight(bx, by, bz); }
      if (q.emit) blk = Math.max(blk, q.emit);
      vb.v(lx + px, ly + py, lz + pz, q.uv[v * 2], q.uv[v * 2 + 1], q.tex, sky / 15, blk / 15, tr * ao, tg * ao, tb * ao, 255);
    }
    vb.quads++;
  }
  fluidH(x, y, z, lava) {
    const s = this.world.get(x, y, z), f = s && this.fluidOf(s);
    if (!f || f.lava !== lava) return this.reg.solidRender(s) ? -2 : -1;
    const a = this.world.get(x, y + 1, z), fa = a && this.fluidOf(a); if (fa && fa.lava === lava) return 1;
    return f.level >= 8 ? 8 / 9 : (8 - f.level) / 9;
  }
  meshFluid(out, fl, x, y, z, lx, ly, lz, biome) {
    const W = this.world, A = this.A, lava = fl.lava;
    const still = A.tex(lava ? "minecraft:block/lava_still" : "minecraft:block/water_still"), flow = A.tex(lava ? "minecraft:block/lava_flow" : "minecraft:block/water_flow");
    const col = lava ? 0xffffff : biome.water, vb = out[lava ? 0 : 2];
    const same = (dx, dy, dz) => { const s = W.get(x + dx, y + dy, z + dz), f = s && this.fluidOf(s); return f && f.lava === lava; };
    const solid = (dx, dy, dz) => this.reg.solidRender(W.get(x + dx, y + dy, z + dz));
    const corner = (dx, dz) => { // köşe yüksekliği: çevreleyen dört hücrenin ortalaması
      let s = 0, n = 0;
      for (const [ox, oz] of [[0, 0], [dx, 0], [0, dz], [dx, dz]]) { const h = this.fluidH(x + ox, y, z + oz, lava); if (h === 1) return 1; if (h >= 0) { s += h; n++; } }
      return n ? s / n : 8 / 9;
    };
    const top = same(0, 1, 0);
    const h00 = top ? 1 : corner(-1, -1), h01 = top ? 1 : corner(-1, 1), h11 = top ? 1 : corner(1, 1), h10 = top ? 1 : corner(1, -1);
    const sky = W.skyLight(x, y, z), blk = lava ? 15 : W.blockLight(x, y, z);
    const emit = (q, sh) => { vb.need(); for (let v = 0; v < 4; v++) vb.v(lx + q[v][0], ly + q[v][1], lz + q[v][2], q[v][3], q[v][4], q[v][5], sky / 15, blk / 15, (col >> 16 & 255) * sh, (col >> 8 & 255) * sh, (col & 255) * sh, 255); vb.quads++; };
    if (!top) {
      const L = [lx, ly, lz]; const skyU = W.skyLight(x, y + 1, z);
      emit([[0, h00, 0, 0, 0, still], [0, h01, 1, 0, 1, still], [1, h11, 1, 1, 1, still], [1, h10, 0, 1, 0, still]], 1);
      if (!lava) emit([[1, h10, 0, 1, 0, still], [1, h11, 1, 1, 1, still], [0, h01, 1, 0, 1, still], [0, h00, 0, 0, 0, still]], 1); // alttan görünüm
    }
    if (!same(0, -1, 0) && !solid(0, -1, 0)) emit([[0, 0, 1, 0, 1, still], [0, 0, 0, 0, 0, still], [1, 0, 0, 1, 0, still], [1, 0, 1, 1, 1, still]], 0.5);
    const sides = [[0, 0, -1, [[1, h10, 0], [1, 0, 0], [0, 0, 0], [0, h00, 0]], 0.8], [0, 0, 1, [[0, h01, 1], [0, 0, 1], [1, 0, 1], [1, h11, 1]], 0.8],
      [-1, 0, 0, [[0, h00, 0], [0, 0, 0], [0, 0, 1], [0, h01, 1]], 0.6], [1, 0, 0, [[1, h11, 1], [1, 0, 1], [1, 0, 0], [1, h10, 0]], 0.6]];
    for (const [dx, dy, dz, c, sh] of sides) {
      if (same(dx, dy, dz) || solid(dx, dy, dz)) continue;
      emit([[...c[0], 0, (1 - c[0][1]) * 0.5, flow], [...c[1], 0, 0.5, flow], [...c[2], 0.5, 0.5, flow], [...c[3], 0.5, (1 - c[3][1]) * 0.5, flow]], sh);
    }
  }
  upload(k, meshes) {
    const gl = this.gl; let s = this.sections.get(k);
    if (!s) { s = new Section(); this.sections.set(k, s); }
    for (let i = 0; i < 3; i++) {
      const vb = meshes && meshes[i];
      if (!vb || !vb.quads) { if (s.buf[i]) { gl.deleteBuffer(s.buf[i]); gl.deleteVertexArray(s.vao[i]); s.buf[i] = s.vao[i] = null; } s.n[i] = 0; continue; }
      this.ensureIdx(vb.quads);
      if (!s.vao[i]) { s.vao[i] = gl.createVertexArray(); s.buf[i] = gl.createBuffer(); }
      gl.bindVertexArray(s.vao[i]); gl.bindBuffer(gl.ARRAY_BUFFER, s.buf[i]); gl.bufferData(gl.ARRAY_BUFFER, vb.data(), gl.STATIC_DRAW);
      setupAttribs(gl); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.quadIdx);
      s.n[i] = vb.quads; this.stats.quads += vb.quads;
    }
    gl.bindVertexArray(null);
  }
  processDirty(budgetMs, cam) {
    if (!this.dirty.size || !this.tex) return;
    const t0 = performance.now(); const pcx = Math.floor(cam.x) >> 4, pcz = Math.floor(cam.z) >> 4, psy = (Math.floor(cam.y) - this.world.minY) >> 4;
    const list = [...this.dirty].map(k => { const [x, y, z] = unkey(k); return [k, x, y, z, (x - pcx) ** 2 + (z - pcz) ** 2 + ((y - psy) ** 2) * 0.5]; }).sort((a, b) => a[4] - b[4]);
    for (const [k, x, y, z, d] of list) {
      if (d > (this.dist + 1) ** 2 * 2) { this.dirty.delete(k); continue; }
      // komşuları yüklenmemişse bekle (kenar yüzleri doğru kesilsin)
      if (!this.world.chunk(x, z)) { this.dirty.delete(k); continue; }
      this.dirty.delete(k);
      const m = this.meshSection(x, y, z); if (m) this.upload(k, m); this.stats.meshed++;
      if (performance.now() - t0 > budgetMs) break;
    }
  }

  // -------------------------------------------------------------- kare
  dayLight() {
    const t = Number(this.client.time.day || 0) % 24000;
    let a = t / 24000 - 0.25; a -= Math.floor(a); const a2 = a; a = a + ((1 - (Math.cos(a * Math.PI) + 1) / 2) - a) / 3;
    this.celestial = a;
    return Math.min(1, Math.max(0, Math.cos(a * Math.PI * 2) * 2 + 0.5));
  }
  frame(cam, extraDraw) {
    const gl = this.gl, c = this.canvas;
    const dpr = Math.min(window.devicePixelRatio || 1, this.maxDpr || 2), w = Math.floor(c.clientWidth * dpr), h = Math.floor(c.clientHeight * dpr);
    if (c.width !== w || c.height !== h) { c.width = w; c.height = h; }
    gl.viewport(0, 0, w, h);
    const day = this.dayLight(), dim = this.client.dim || { type: { skylight: 1 } };
    const sec = this.world.chunk(Math.floor(cam.x) >> 4, Math.floor(cam.z) >> 4);
    const bi = this.biome(sec && sec.sections[(Math.floor(cam.y) - this.world.minY) >> 4] ? sec.sections[(Math.floor(cam.y) - this.world.minY) >> 4].biome || 0 : 0);
    const sk = rgb(bi.sky), fg = rgb(bi.fog);
    const sm = day * 0.95 + 0.05;
    let fog = [fg[0] * sm, fg[1] * sm, fg[2] * sm];
    if (cam.underwater) fog = [0.02, 0.1, 0.35];
    this.skyCol = [sk[0] * sm, sk[1] * sm, sk[2] * sm];
    gl.clearColor(fog[0], fog[1], fog[2], 1); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
    const far = (this.dist + 1) * 16;
    const proj = M4.persp(this.fov * Math.PI / 180, w / h, 0.05, far * 1.5);
    const view = M4.view(cam.yaw, cam.pitch);
    const vp = M4.mul(proj, view); this.vp = vp; this.proj = proj; this.view = view;
    this.drawSky(vp, day);
    gl.useProgram(this.prog); gl.enable(gl.DEPTH_TEST); gl.depthFunc(gl.LEQUAL);
    gl.enable(gl.CULL_FACE); gl.cullFace(gl.BACK); gl.frontFace(gl.CCW);
    gl.uniformMatrix4fv(this.u.uVP, false, vp); gl.uniformMatrix4fv(this.u.uModel, false, M4.ident());
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.tex); gl.uniform1i(this.u.uTex, 0);
    gl.uniform1f(this.u.uSky, dim.type.skylight ? 0.2 + 0.8 * day : 0.25); gl.uniform3fv(this.u.uFog, fog);
    gl.uniform2f(this.u.uFogRange, cam.underwater ? 2 : far * 0.75, cam.underwater ? 24 : far); gl.uniform1f(this.u.uGamma, this.gamma);
    gl.uniform4f(this.u.uTint, 1, 1, 1, 1); gl.uniform1f(this.u.uFullBright, 0);
    this.fogNow = fog; this.farNow = far;
    const planes = frustum(vp), vis = [];
    const minY = this.world.minY;
    for (const [k, s] of this.sections) {
      if (!s.n[0] && !s.n[1] && !s.n[2]) continue;
      const [x, y, z] = unkey(k); const ox = x * 16 - cam.x, oy = minY + y * 16 - cam.y, oz = z * 16 - cam.z;
      if (ox * ox + oz * oz > (far + 16) ** 2) continue;
      if (!boxVisible(planes, ox, oy, oz, ox + 16, oy + 16, oz + 16)) continue;
      vis.push([s, ox, oy, oz, ox * ox + oy * oy + oz * oz]);
    }
    this.visible = vis.length;
    gl.disable(gl.BLEND); gl.depthMask(true);
    gl.uniform1f(this.u.uAlphaTest, 0.0);
    for (const [s, ox, oy, oz] of vis) if (s.n[0]) { gl.uniform3f(this.u.uOrigin, ox, oy, oz); gl.bindVertexArray(s.vao[0]); gl.drawElements(gl.TRIANGLES, s.n[0] * 6, gl.UNSIGNED_INT, 0); }
    gl.uniform1f(this.u.uAlphaTest, 0.5); gl.disable(gl.CULL_FACE);
    for (const [s, ox, oy, oz] of vis) if (s.n[1]) { gl.uniform3f(this.u.uOrigin, ox, oy, oz); gl.bindVertexArray(s.vao[1]); gl.drawElements(gl.TRIANGLES, s.n[1] * 6, gl.UNSIGNED_INT, 0); }
    if (extraDraw) extraDraw(vp, cam, "opaque");
    // saydam katman: uzaktan yakına
    gl.useProgram(this.prog); gl.uniformMatrix4fv(this.u.uModel, false, M4.ident()); gl.uniform4f(this.u.uTint, 1, 1, 1, 1);
    gl.enable(gl.BLEND); gl.blendFuncSeparate(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA, gl.ONE, gl.ONE_MINUS_SRC_ALPHA); gl.depthMask(false); gl.uniform1f(this.u.uAlphaTest, 0.01);
    vis.sort((a, b) => b[4] - a[4]);
    for (const [s, ox, oy, oz] of vis) if (s.n[2]) { gl.uniform3f(this.u.uOrigin, ox, oy, oz); gl.bindVertexArray(s.vao[2]); gl.drawElements(gl.TRIANGLES, s.n[2] * 6, gl.UNSIGNED_INT, 0); }
    if (extraDraw) extraDraw(vp, cam, "translucent");
    gl.depthMask(true); gl.disable(gl.BLEND); gl.bindVertexArray(null);
  }
  // Basit gök kubbesi: üstte gök rengi, ufukta sis rengi, güneş/ay
  drawSky(vp, day) {
    const gl = this.gl;
    if (!this.skyProg) {
      this.skyProg = this.program(`#version 300 es
in vec2 aP; out vec2 vP; void main(){ vP = aP; gl_Position = vec4(aP, 0.9999, 1.0); }`, `#version 300 es
precision highp float; in vec2 vP; uniform mat4 uInvVP; uniform vec3 uSkyC; uniform vec3 uFogC; uniform vec3 uSun; out vec4 o;
void main(){ vec4 w = uInvVP * vec4(vP, 1.0, 1.0); vec3 d = normalize(w.xyz / w.w);
 float h = clamp(d.y * 2.5 + 0.1, 0.0, 1.0); vec3 c = mix(uFogC, uSkyC, h);
 float s = dot(d, normalize(uSun)); if (s > 0.9985) c = mix(c, vec3(1.0, 0.98, 0.85), 0.95); else if (-s > 0.9990) c = mix(c, vec3(0.85, 0.88, 0.95), 0.9);
 o = vec4(c, 1.0); }`);
      this.skyBuf = gl.createBuffer(); gl.bindBuffer(gl.ARRAY_BUFFER, this.skyBuf); gl.bufferData(gl.ARRAY_BUFFER, new Float32Array([-1, -1, 1, -1, -1, 1, 1, 1]), gl.STATIC_DRAW);
      this.skyVao = gl.createVertexArray(); gl.bindVertexArray(this.skyVao); const l = gl.getAttribLocation(this.skyProg, "aP"); gl.enableVertexAttribArray(l); gl.vertexAttribPointer(l, 2, gl.FLOAT, false, 0, 0); gl.bindVertexArray(null);
    }
    if (this.client.dim && !this.client.dim.type.skylight) return;
    gl.useProgram(this.skyProg); gl.disable(gl.DEPTH_TEST); gl.disable(gl.CULL_FACE);
    const inv = invert(vp); gl.uniformMatrix4fv(gl.getUniformLocation(this.skyProg, "uInvVP"), false, inv);
    gl.uniform3fv(gl.getUniformLocation(this.skyProg, "uSkyC"), this.skyCol); gl.uniform3fv(gl.getUniformLocation(this.skyProg, "uFogC"), this.fogNowGuess || this.skyCol.map(v => Math.min(1, v * 1.25)));
    const a = (this.celestial || 0) * Math.PI * 2; gl.uniform3f(gl.getUniformLocation(this.skyProg, "uSun"), -Math.sin(a), Math.cos(a), 0);
    gl.bindVertexArray(this.skyVao); gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4); gl.bindVertexArray(null); gl.enable(gl.DEPTH_TEST);
  }
}

// köşe tamponu
class VB {
  constructor() { this.cap = 256; this.buf = new ArrayBuffer(this.cap * 4 * STRIDE); this.f = new Float32Array(this.buf); this.u16 = new Uint16Array(this.buf); this.u8 = new Uint8Array(this.buf); this.n = 0; this.quads = 0; }
  need() { if ((this.quads + 1) * 4 > this.cap) { const nb = new ArrayBuffer(this.cap * 2 * 4 * STRIDE); new Uint8Array(nb).set(this.u8); this.buf = nb; this.cap *= 2; this.f = new Float32Array(nb); this.u16 = new Uint16Array(nb); this.u8 = new Uint8Array(nb); } }
  v(x, y, z, u, v, layer, sky, blk, r, g, b, a) {
    const o = this.n * STRIDE; this.f[o >> 2] = x; this.f[(o >> 2) + 1] = y; this.f[(o >> 2) + 2] = z;
    this.u16[(o + 12) >> 1] = Math.min(65535, Math.max(0, Math.round(u * 32768))); this.u16[(o + 14) >> 1] = Math.min(65535, Math.max(0, Math.round(v * 32768)));
    this.u16[(o + 16) >> 1] = layer; this.u8[o + 18] = sky * 255; this.u8[o + 19] = blk * 255;
    this.u8[o + 20] = r; this.u8[o + 21] = g; this.u8[o + 22] = b; this.u8[o + 23] = a; this.n++;
  }
  data() { return new Uint8Array(this.buf, 0, this.n * STRIDE); }
}
function setupAttribs(gl) {
  gl.enableVertexAttribArray(0); gl.vertexAttribPointer(0, 3, gl.FLOAT, false, STRIDE, 0);
  gl.enableVertexAttribArray(1); gl.vertexAttribPointer(1, 2, gl.UNSIGNED_SHORT, true, STRIDE, 12);
  gl.enableVertexAttribArray(2); gl.vertexAttribIPointer(2, 1, gl.UNSIGNED_SHORT, STRIDE, 16);
  gl.enableVertexAttribArray(3); gl.vertexAttribPointer(3, 2, gl.UNSIGNED_BYTE, true, STRIDE, 18);
  gl.enableVertexAttribArray(4); gl.vertexAttribPointer(4, 4, gl.UNSIGNED_BYTE, true, STRIDE, 20);
}
// UV 0..2 aralığı (32768 = 1.0); kabuk: vertex shader'da 2 ile çarpılır
const key = (x, y, z) => ((x + 32768) * 65536 + (z + 32768)) * 64 + y;
const unkey = k => { const y = k % 64, r = (k - y) / 64, z = r % 65536 - 32768, x = Math.floor(r / 65536) - 32768; return [x, y, z]; };
const rgb = c => [(c >> 16 & 255) / 255, (c >> 8 & 255) / 255, (c & 255) / 255];
function missing(S) { const d = new ImageData(S, S); for (let y = 0; y < S; y++) for (let x = 0; x < S; x++) { const i = (y * S + x) * 4, m = (x < S / 2) !== (y < S / 2); d.data[i] = m ? 248 : 0; d.data[i + 1] = 0; d.data[i + 2] = m ? 248 : 0; d.data[i + 3] = 255; } return d; }
function crop(img, x, y, w, h) { const o = new ImageData(w, h); for (let r = 0; r < h; r++) o.data.set(img.data.subarray(((y + r) * img.width + x) * 4, ((y + r) * img.width + x + w) * 4), r * w * 4); return o; }
function frustum(m) {
  const p = [];
  const row = i => [m[i], m[4 + i], m[8 + i], m[12 + i]];
  const r0 = row(0), r1 = row(1), r2 = row(2), r3 = row(3);
  for (const [a, s] of [[r0, 1], [r0, -1], [r1, 1], [r1, -1], [r2, 1], [r2, -1]]) p.push([r3[0] + s * a[0], r3[1] + s * a[1], r3[2] + s * a[2], r3[3] + s * a[3]]);
  return p;
}
function boxVisible(pl, x1, y1, z1, x2, y2, z2) {
  for (const p of pl) { const x = p[0] > 0 ? x2 : x1, y = p[1] > 0 ? y2 : y1, z = p[2] > 0 ? z2 : z1; if (p[0] * x + p[1] * y + p[2] * z + p[3] < 0) return false; }
  return true;
}
function invert(m) {
  const inv = new Float32Array(16), a = m;
  inv[0] = a[5] * a[10] * a[15] - a[5] * a[11] * a[14] - a[9] * a[6] * a[15] + a[9] * a[7] * a[14] + a[13] * a[6] * a[11] - a[13] * a[7] * a[10];
  inv[4] = -a[4] * a[10] * a[15] + a[4] * a[11] * a[14] + a[8] * a[6] * a[15] - a[8] * a[7] * a[14] - a[12] * a[6] * a[11] + a[12] * a[7] * a[10];
  inv[8] = a[4] * a[9] * a[15] - a[4] * a[11] * a[13] - a[8] * a[5] * a[15] + a[8] * a[7] * a[13] + a[12] * a[5] * a[11] - a[12] * a[7] * a[9];
  inv[12] = -a[4] * a[9] * a[14] + a[4] * a[10] * a[13] + a[8] * a[5] * a[14] - a[8] * a[6] * a[13] - a[12] * a[5] * a[10] + a[12] * a[6] * a[9];
  inv[1] = -a[1] * a[10] * a[15] + a[1] * a[11] * a[14] + a[9] * a[2] * a[15] - a[9] * a[3] * a[14] - a[13] * a[2] * a[11] + a[13] * a[3] * a[10];
  inv[5] = a[0] * a[10] * a[15] - a[0] * a[11] * a[14] - a[8] * a[2] * a[15] + a[8] * a[3] * a[14] + a[12] * a[2] * a[11] - a[12] * a[3] * a[10];
  inv[9] = -a[0] * a[9] * a[15] + a[0] * a[11] * a[13] + a[8] * a[1] * a[15] - a[8] * a[3] * a[13] - a[12] * a[1] * a[11] + a[12] * a[3] * a[9];
  inv[13] = a[0] * a[9] * a[14] - a[0] * a[10] * a[13] - a[8] * a[1] * a[14] + a[8] * a[2] * a[13] + a[12] * a[1] * a[10] - a[12] * a[2] * a[9];
  inv[2] = a[1] * a[6] * a[15] - a[1] * a[7] * a[14] - a[5] * a[2] * a[15] + a[5] * a[3] * a[14] + a[13] * a[2] * a[7] - a[13] * a[3] * a[6];
  inv[6] = -a[0] * a[6] * a[15] + a[0] * a[7] * a[14] + a[4] * a[2] * a[15] - a[4] * a[3] * a[14] - a[12] * a[2] * a[7] + a[12] * a[3] * a[6];
  inv[10] = a[0] * a[5] * a[15] - a[0] * a[7] * a[13] - a[4] * a[1] * a[15] + a[4] * a[3] * a[13] + a[12] * a[1] * a[7] - a[12] * a[3] * a[5];
  inv[14] = -a[0] * a[5] * a[14] + a[0] * a[6] * a[13] + a[4] * a[1] * a[14] - a[4] * a[2] * a[13] - a[12] * a[1] * a[6] + a[12] * a[2] * a[5];
  inv[3] = -a[1] * a[6] * a[11] + a[1] * a[7] * a[10] + a[5] * a[2] * a[11] - a[5] * a[3] * a[10] - a[9] * a[2] * a[7] + a[9] * a[3] * a[6];
  inv[7] = a[0] * a[6] * a[11] - a[0] * a[7] * a[10] - a[4] * a[2] * a[11] + a[4] * a[3] * a[10] + a[8] * a[2] * a[7] - a[8] * a[3] * a[6];
  inv[11] = -a[0] * a[5] * a[11] + a[0] * a[7] * a[9] + a[4] * a[1] * a[11] - a[4] * a[3] * a[9] - a[8] * a[1] * a[7] + a[8] * a[3] * a[5];
  inv[15] = a[0] * a[5] * a[10] - a[0] * a[6] * a[9] - a[4] * a[1] * a[10] + a[4] * a[2] * a[9] + a[8] * a[1] * a[6] - a[8] * a[2] * a[5];
  let det = a[0] * inv[0] + a[1] * inv[4] + a[2] * inv[8] + a[3] * inv[12]; det = det ? 1 / det : 0;
  for (let i = 0; i < 16; i++) inv[i] *= det; return inv;
}

window.Render = { VS_SOURCE: VS, Renderer, M4, VB, setupAttribs, key, unkey, rgb, STRIDE, invert };
})();
