// Pisan Mobil — varlık çizimi: vanilla model geometrisi (istemciden dökülen), oyuncu derileri,
// item/block/text display, eşya varlıkları, isim etiketleri.
"use strict";
(function () {
const { M4, VB, setupAttribs, STRIDE } = window.Render;
const { SHADE, DIRV } = window.AssetsMod;

const FS2 = `#version 300 es
precision highp float;
uniform sampler2D uTex2; uniform float uSky; uniform vec3 uFog; uniform vec2 uFogRange; uniform float uGamma; uniform vec4 uTint; uniform float uFullBright;
in vec2 vUV; flat in uint vLayer; in vec4 vColor; in vec2 vLight; in float vDist; out vec4 o;
float br(float l){ return l / (4.0 - 3.0 * l); }
void main(){
  vec4 t = texture(uTex2, vUV);
  if (t.a < 0.1) discard;
  float s = br(vLight.x) * uSky, b = br(vLight.y);
  vec3 L = max(vec3(s), vec3(b, b * ((b * 0.6 + 0.4) * 0.6 + 0.4), b * (b * b * 0.6 + 0.4)));
  L = mix(L, 1.0 - pow(1.0 - L, vec3(4.0)), uGamma); L = clamp(L * 0.96 + 0.03, 0.0, 1.0); L = mix(L, vec3(1.0), uFullBright);
  vec3 c = t.rgb * vColor.rgb * L * uTint.rgb;
  float f = clamp((vDist - uFogRange.x) / (uFogRange.y - uFogRange.x), 0.0, 1.0);
  o = vec4(mix(c, uFog, f), t.a * vColor.a * uTint.a);
}`;
// Doku eşlemesi: varlık türü → [model katmanı, doku yolu]
const MOBS = {
  villager: ["minecraft:villager#main", "entity/villager/villager"], wandering_trader: ["minecraft:wandering_trader#main", "entity/wandering_trader"],
  zombie: ["minecraft:zombie#main", "entity/zombie/zombie"], husk: ["minecraft:husk#main", "entity/zombie/husk"], drowned: ["minecraft:drowned#main", "entity/zombie/drowned"],
  skeleton: ["minecraft:skeleton#main", "entity/skeleton/skeleton"], stray: ["minecraft:stray#main", "entity/skeleton/stray"], wither_skeleton: ["minecraft:wither_skeleton#main", "entity/skeleton/wither_skeleton"],
  creeper: ["minecraft:creeper#main", "entity/creeper/creeper"], spider: ["minecraft:spider#main", "entity/spider/spider"], enderman: ["minecraft:enderman#main", "entity/enderman/enderman"],
  pig: ["minecraft:pig#main", "entity/pig/temperate_pig"], cow: ["minecraft:cow#main", "entity/cow/temperate_cow"], sheep: ["minecraft:sheep#main", "entity/sheep/sheep"], chicken: ["minecraft:chicken#main", "entity/chicken/temperate_chicken"],
  wolf: ["minecraft:wolf#main", "entity/wolf/wolf"], horse: ["minecraft:horse#main", "entity/horse/horse_brown"], iron_golem: ["minecraft:iron_golem#main", "entity/iron_golem/iron_golem"],
  armor_stand: ["minecraft:armor_stand#main", "entity/armorstand/armorstand"], slime: ["minecraft:slime#main", "entity/slime/slime"], blaze: ["minecraft:blaze#main", "entity/blaze"],
  witch: ["minecraft:witch#main", "entity/witch"], piglin: ["minecraft:piglin#main", "entity/piglin/piglin"], zombified_piglin: ["minecraft:zombified_piglin#main", "entity/piglin/zombified_piglin"],
  cat: ["minecraft:cat#main", "entity/cat/tabby"], fox: ["minecraft:fox#main", "entity/fox/fox"], bee: ["minecraft:bee#main", "entity/bee/bee"], rabbit: ["minecraft:rabbit#main", "entity/rabbit/brown"],
  zombie_villager: ["minecraft:zombie_villager#main", "entity/zombie_villager/zombie_villager"], pillager: ["minecraft:pillager#main", "entity/illager/pillager"], vindicator: ["minecraft:vindicator#main", "entity/illager/vindicator"],
  boat: ["minecraft:boat/oak#main", "entity/boat/oak"], oak_boat: ["minecraft:boat/oak#main", "entity/boat/oak"], minecart: ["minecraft:minecart#main", "entity/minecart"],
  mannequin: ["minecraft:player#main", "entity/player/wide/steve"],
};
const SCALE = { villager: 0.9375, wandering_trader: 0.9375, zombie_villager: 0.9375, witch: 0.9375, player: 0.9375, mannequin: 0.9375, pillager: 0.9375, vindicator: 0.9375 };

class EntityRenderer {
  constructor(r, assets, reg, client) {
    this.r = r; this.A = assets; this.reg = reg; this.c = client; this.gl = r.gl;
    this.prog2 = r.program(window.Render.VS_SOURCE, FS2);
    this.u2 = {}; for (const n of ["uVP", "uModel", "uOrigin", "uTex2", "uSky", "uFog", "uFogRange", "uGamma", "uTint", "uFullBright"]) this.u2[n] = this.gl.getUniformLocation(this.prog2, n);
    this.models = null; this.partMeshes = new Map(); this.textures = new Map(); this.itemMeshes = new Map(); this.textCache = new Map(); this.blockMeshes = new Map();
    this.anim = new Map(); this.time = 0;
    fetch("data/models.json").then(r => r.json()).then(j => this.models = j);
  }
  clear() { this.anim.clear(); }
  clearCache() { for (const m of this.itemMeshes.values()) this.freeMesh(m); this.itemMeshes.clear(); for (const m of this.blockMeshes.values()) this.freeMesh(m); this.blockMeshes.clear(); }
  freeMesh(m) { if (!m) return; if (m.buf) this.gl.deleteBuffer(m.buf); if (m.vao) this.gl.deleteVertexArray(m.vao); }

  tick() {
    this.time++;
    for (const e of this.c.entities.values()) {
      e.ox = e.x; e.oy = e.y; e.oz = e.z; e.oyaw = e.ryaw ?? e.yaw; e.ohead = e.rhead ?? e.head;
      if (e.lerp > 0) { e.x += (e.tx - e.x) / e.lerp; e.y += (e.ty - e.y) / e.lerp; e.z += (e.tz - e.z) / e.lerp; e.lerp--; }
      else { e.x = e.tx; e.y = e.ty; e.z = e.tz; }
      e.ryaw = lerpAngle(e.ryaw ?? e.yaw, e.yaw, 0.5); e.rhead = lerpAngle(e.rhead ?? e.head, e.head ?? e.yaw, 0.5);
      const d = Math.hypot(e.x - e.ox, e.z - e.oz);
      const a = this.anim.get(e.id) || { pos: 0, speed: 0, ospeed: 0 }; a.ospeed = a.speed; a.speed += (Math.min(d * 4, 1) - a.speed) * 0.4; a.pos += a.speed; this.anim.set(e.id, a);
    }
  }

  // -------------------------------------------------------------- dokular
  texture(path, loader) {
    let t = this.textures.get(path); if (t) return t.tex;
    t = { tex: null, loading: true }; this.textures.set(path, t);
    (loader ? loader() : this.r.image(path)).then(img => {
      if (!img) return; const gl = this.gl, tex = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, tex);
      gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, img.width, img.height, 0, gl.RGBA, gl.UNSIGNED_BYTE, img.data);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.NEAREST);
      gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
      t.tex = tex; t.w = img.width; t.h = img.height;
    }).catch(() => { });
    return null;
  }
  skinTexture(e) {
    const info = e.uuid && this.c.players.get(e.uuid);
    let url = null, slim = false;
    const prop = info && info.props && info.props.find(p => p.name === "textures");
    if (prop) try { const j = JSON.parse(atob(prop.value)); const s = j.textures && j.textures.SKIN; if (s) { url = s.url.replace("http://", "https://"); slim = s.metadata && s.metadata.model === "slim"; } } catch (x) { }
    if (e.type === "mannequin" && e.meta[17] && e.meta[17].props) { const p = e.meta[17].props.find(p => p.name === "textures"); if (p) try { const j = JSON.parse(atob(p.value)); url = j.textures.SKIN.url.replace("http://", "https://"); slim = j.textures.SKIN.metadata && j.textures.SKIN.metadata.model === "slim"; } catch (x) { } }
    if (!url) return { tex: this.texture("assets/minecraft/textures/entity/player/wide/steve.png"), slim: false };
    const tex = this.texture("skin:" + url, async () => { const res = await Bridge.http(url); if (!res.ok) return null; return fixSkin(await this.r.decode(new Uint8Array(await res.arrayBuffer()))); });
    return { tex: tex || this.texture("assets/minecraft/textures/entity/player/wide/steve.png"), slim };
  }

  // -------------------------------------------------------------- model parçaları
  partMesh(layer, path, part) {
    const k = layer + "/" + path; let m = this.partMeshes.get(k); if (m !== undefined) return m;
    m = null;
    if (part.q && part.q.length) {
      const vb = new VB();
      for (const q of part.q) { vb.need(); for (let i = 0; i < 4; i++) { const o = i * 5; vb.v(q[o] / 16, q[o + 1] / 16, q[o + 2] / 16, q[o + 3], q[o + 4], 0, 1, 1, 255, 255, 255, 255); } vb.quads++; }
      m = this.upload(vb);
    }
    this.partMeshes.set(k, m); return m;
  }
  upload(vb, constLight = true) {
    const gl = this.gl; const vao = gl.createVertexArray(), buf = gl.createBuffer();
    gl.bindVertexArray(vao); gl.bindBuffer(gl.ARRAY_BUFFER, buf); gl.bufferData(gl.ARRAY_BUFFER, vb.data(), gl.STATIC_DRAW); setupAttribs(gl);
    if (constLight) gl.disableVertexAttribArray(3);
    this.r.ensureIdx(vb.quads); gl.bindBuffer(gl.ELEMENT_ARRAY_BUFFER, this.r.quadIdx); gl.bindVertexArray(null);
    return { vao, buf, n: vb.quads };
  }
  drawPart(layer, path, part, m, pose) {
    const gl = this.gl;
    const p = pose && pose[path] ? pose[path] : null;
    const P = part.p; let x = P[0], y = P[1], z = P[2], xr = P[3], yr = P[4], zr = P[5];
    if (p) { if (p.x !== undefined) x = p.x; if (p.y !== undefined) y = p.y; if (p.z !== undefined) z = p.z; xr += p.xr || 0; yr += p.yr || 0; zr += p.zr || 0; if (p.hide) return; }
    let mm = M4.translate(m, x / 16, y / 16, z / 16);
    if (zr) mm = M4.rotZ(mm, zr); if (yr) mm = M4.rotY(mm, yr); if (xr) mm = M4.rotX(mm, xr);
    if (P[6] !== 1 || P[7] !== 1 || P[8] !== 1) mm = M4.scale(mm, P[6], P[7], P[8]);
    const mesh = this.partMesh(layer, path, part);
    if (mesh) { gl.uniformMatrix4fv(this.u2.uModel, false, mm); gl.bindVertexArray(mesh.vao); gl.drawElements(gl.TRIANGLES, mesh.n * 6, gl.UNSIGNED_INT, 0); }
    if (part.c) for (const k in part.c) this.drawPart(layer, path + "." + k, part.c[k], mm, pose);
  }
  drawModel(layer, tex, base, pose) {
    if (!this.models || !tex) return; const L = this.models[layer]; if (!L) return;
    const gl = this.gl; gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, tex); gl.uniform1i(this.u2.uTex2, 1);
    this.drawPart(layer, "", L.root, base, pose);
  }

  // -------------------------------------------------------------- eşya / blok modelleri (blok doku dizisiyle)
  itemMesh(item, display) {
    const k = item.name + "|" + JSON.stringify(item.comp && [item.comp.item_model, item.comp.custom_model_data, item.comp.dyed_color, item.comp.potion_contents && item.comp.potion_contents.color]) + "|" + display + "|" + this.A.version;
    let m = this.itemMeshes.get(k); if (m !== undefined) return m;
    const picks = this.A.pickItemModel(item, { display });
    const vb = new VB(); let disp = null, gen = false;
    for (const pk of picks) {
      const quads = this.A.bakeModel(pk.model); const mdl = this.A.model(pk.model);
      if (mdl && !disp) { disp = mdl.display; gen = mdl.generated; }
      for (const q of quads) {
        let tint = 0xffffff;
        if (q.tint >= 0 && pk.tints[q.tint]) tint = tintColor(pk.tints[q.tint], item);
        if (q.edges) { this.itemEdges(vb, q.tex, tint); continue; }
        const sh = SHADE[q.dir] ?? 1;
        vb.need(); for (let v = 0; v < 4; v++) vb.v(q.pos[v * 3], q.pos[v * 3 + 1], q.pos[v * 3 + 2], q.uv[v * 2], q.uv[v * 2 + 1], q.tex, 1, 1, (tint >> 16 & 255) * sh, (tint >> 8 & 255) * sh, (tint & 255) * sh, 255); vb.quads++;
      }
    }
    if (this.A.texDirty) this.r.syncTextures();
    m = vb.quads ? Object.assign(this.upload(vb), { display: disp || {}, gen }) : null;
    this.itemMeshes.set(k, m); return m;
  }
  // vanilla ItemModelGenerator: 1 piksel kalınlık — opak pikselin saydam komşusuna bakan kenar yüzleri
  itemEdges(vb, tex, tint) {
    const info = this.A.texInfo[tex], mk = info && info.mask; if (!mk) return;
    const w = mk.w, a = mk.a, z1 = 7.5 / 16, z2 = 8.5 / 16, op = (x, y) => x >= 0 && y >= 0 && x < w && y < w && a[y * w + x] > 0;
    const col = sh => [(tint >> 16 & 255) * sh, (tint >> 8 & 255) * sh, (tint & 255) * sh];
    const quad = (pts, u, v, sh) => { const c = col(sh); vb.need(); for (const p of pts) vb.v(p[0], p[1], p[2], u, v, tex, 1, 1, c[0], c[1], c[2], 255); vb.quads++; };
    for (let y = 0; y < w; y++) for (let x = 0; x < w; x++) {
      if (!op(x, y)) continue;
      const x0 = x / w, x1 = (x + 1) / w, y0 = 1 - (y + 1) / w, y1 = 1 - y / w, u = (x + 0.5) / w, v = (y + 0.5) / w;
      if (!op(x - 1, y)) quad([[x0, y1, z1], [x0, y0, z1], [x0, y0, z2], [x0, y1, z2]], u, v, 0.6);
      if (!op(x + 1, y)) quad([[x1, y1, z2], [x1, y0, z2], [x1, y0, z1], [x1, y1, z1]], u, v, 0.6);
      if (!op(x, y - 1)) quad([[x0, y1, z1], [x0, y1, z2], [x1, y1, z2], [x1, y1, z1]], u, v, 1);
      if (!op(x, y + 1)) quad([[x0, y0, z2], [x0, y0, z1], [x1, y0, z1], [x1, y0, z2]], u, v, 0.5);
    }
  }
  blockMesh(state) {
    let m = this.blockMeshes.get(state); if (m !== undefined) return m;
    const b = this.A.blockModel(this.reg, state), vb = new VB();
    const name = this.reg.name(state), props = this.reg.props(state), bi = this.r.biome(0);
    for (const vs of b.parts) for (const q of vs[0].quads) {
      if (q.edges) continue; const sh = SHADE[q.dir] ?? 1; const t = q.tint >= 0 ? this.r.tintFor(name, q.tint, props, bi) : 0xffffff;
      vb.need(); for (let v = 0; v < 4; v++) vb.v(q.pos[v * 3], q.pos[v * 3 + 1], q.pos[v * 3 + 2], q.uv[v * 2], q.uv[v * 2 + 1], q.tex, 1, 1, (t >> 16 & 255) * sh, (t >> 8 & 255) * sh, (t & 255) * sh, 255); vb.quads++;
    }
    m = vb.quads ? this.upload(vb) : null; this.blockMeshes.set(state, m); return m;
  }
  drawMesh(m, M) { if (!m) return; const gl = this.gl; gl.uniformMatrix4fv(this.r.u.uModel, false, M); gl.bindVertexArray(m.vao); gl.drawElements(gl.TRIANGLES, m.n * 6, gl.UNSIGNED_INT, 0); }
  // ItemTransform (model "display" bölümü)
  applyDisplay(M, t, left) {
    if (!t) return M;
    const tr = t.translation || [0, 0, 0], ro = t.rotation || [0, 0, 0], sc = t.scale || [1, 1, 1];
    M = M4.translate(M, (left ? -1 : 1) * clamp(tr[0], -80, 80) / 16, clamp(tr[1], -80, 80) / 16, clamp(tr[2], -80, 80) / 16);
    const d = Math.PI / 180;
    M = M4.rotX(M, ro[0] * d); M = M4.rotY(M, (left ? -1 : 1) * ro[1] * d); M = M4.rotZ(M, (left ? -1 : 1) * ro[2] * d);
    return M4.scale(M, sc[0], sc[1], sc[2]);
  }
  drawItem(item, M, display) {
    const m = this.itemMesh(item, display); if (!m) return;
    M = this.applyDisplay(M, m.display[display], display.includes("left"));
    this.drawMesh(m, M4.translate(M, -0.5, -0.5, -0.5));
  }

  // -------------------------------------------------------------- metin (text display, isim etiketi)
  textTex(key, comp, opts) {
    let t = this.textCache.get(key); if (t) { t.used = this.time; return t; }
    const hud = window.App && App.hud; const font = hud && hud.font; if (!font || !font.ready) return null;
    const runs = Core.textRuns(comp), lines = FontMod.lines(runs);
    const lw = opts.lineWidth || 200;
    // satır kaydırma
    const wrapped = [];
    for (const l of lines) {
      let cur = [], w = 0;
      for (const r of l) for (const word of r.t.split(/(?<= )/)) { const ww = font.width([{ ...r, t: word }]); if (w + ww > lw && cur.length) { wrapped.push(cur); cur = []; w = 0; } cur.push({ ...r, t: word }); w += ww; }
      wrapped.push(cur);
    }
    const widths = wrapped.map(l => font.width(l)), W = Math.max(1, ...widths) + 2, H = wrapped.length * 10 + 1, S = 4;
    const cv = new OffscreenCanvas(W * S, H * S), ctx = cv.getContext("2d"); ctx.imageSmoothingEnabled = false;
    const bg = opts.bg ?? 0x40000000; if ((bg >>> 24) & 255) { ctx.fillStyle = "rgba(" + (bg >> 16 & 255) + "," + (bg >> 8 & 255) + "," + (bg & 255) + "," + ((bg >>> 24) / 255) + ")"; ctx.fillRect(0, 0, W * S, H * S); }
    wrapped.forEach((l, i) => { const x = opts.align === 1 ? 1 : opts.align === 2 ? W - 1 - widths[i] : (W - widths[i]) / 2; font.draw(ctx, l, x * S, (1 + i * 10) * S, S, !!opts.shadow, (opts.opacity ?? 255) / 255); });
    const gl = this.gl, tex = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, tex);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, W * S, H * S, 0, gl.RGBA, gl.UNSIGNED_BYTE, new Uint8Array(ctx.getImageData(0, 0, W * S, H * S).data.buffer));
    gl.generateMipmap(gl.TEXTURE_2D);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MAG_FILTER, gl.NEAREST); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_MIN_FILTER, gl.LINEAR_MIPMAP_LINEAR);
    gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_S, gl.CLAMP_TO_EDGE); gl.texParameteri(gl.TEXTURE_2D, gl.TEXTURE_WRAP_T, gl.CLAMP_TO_EDGE);
    t = { tex, w: W, h: H, used: this.time };
    if (this.textCache.size > 400) for (const [k, v] of this.textCache) if (this.time - v.used > 200) { gl.deleteTexture(v.tex); this.textCache.delete(k); }
    this.textCache.set(key, t); return t;
  }
  quadMesh() {
    if (this._quad) return this._quad;
    const vb = new VB(); vb.need(); vb.v(-0.5, 1, 0, 1, 0, 0, 1, 1, 255, 255, 255, 255); vb.v(-0.5, 0, 0, 1, 1, 0, 1, 1, 255, 255, 255, 255); vb.v(0.5, 0, 0, 0, 1, 0, 1, 1, 255, 255, 255, 255); vb.v(0.5, 1, 0, 0, 0, 0, 1, 1, 255, 255, 255, 255); vb.quads++;
    return this._quad = this.upload(vb);
  }
  drawText(t, M) { // t.w × t.h piksel; 1 piksel = 0.025 blok
    const gl = this.gl; gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, t.tex); gl.uniform1i(this.u2.uTex2, 1);
    M = M4.scale(M, t.w * 0.025, t.h * 0.025, 1);
    gl.uniformMatrix4fv(this.u2.uModel, false, M); const q = this.quadMesh(); gl.bindVertexArray(q.vao); gl.drawElements(gl.TRIANGLES, 6, gl.UNSIGNED_INT, 0);
  }

  // -------------------------------------------------------------- kare
  light(x, y, z) { const W = this.r.world; const bx = Math.floor(x), by = Math.floor(y), bz = Math.floor(z); return [W.skyLight(bx, by, bz) / 15, W.blockLight(bx, by, bz) / 15]; }
  common(prog, u, cam) {
    const gl = this.gl, r = this.r; gl.useProgram(prog);
    gl.uniformMatrix4fv(u.uVP, false, r.vp); gl.uniform3f(u.uOrigin, 0, 0, 0);
    gl.uniform1f(u.uSky, r.client.dim && !r.client.dim.type.skylight ? 0.25 : 0.2 + 0.8 * r.dayLight()); gl.uniform3fv(u.uFog, r.fogNow);
    gl.uniform2f(u.uFogRange, r.farNow * 0.75, r.farNow); gl.uniform1f(u.uGamma, r.gamma); gl.uniform4f(u.uTint, 1, 1, 1, 1); gl.uniform1f(u.uFullBright, 0);
  }
  draw(vp, cam, pass, alpha) {
    const gl = this.gl;
    if (pass !== "opaque") { this.drawTexts(cam, alpha); return; }
    gl.disable(gl.CULL_FACE);
    const list = [];
    for (const e of this.c.entities.values()) {
      const x = lerp(e.ox ?? e.x, e.x, alpha), y = lerp(e.oy ?? e.y, e.y, alpha), z = lerp(e.oz ?? e.z, e.z, alpha);
      if ((x - cam.x) ** 2 + (z - cam.z) ** 2 > (this.r.farNow + 8) ** 2) continue;
      list.push([e, x, y, z]);
    }
    this.vis = list;
    // 1) doku dizili modeller (item/block display, eşya varlıkları)
    this.common(this.r.prog, this.r.u, cam); gl.uniform1f(this.r.u.uAlphaTest, 0.5);
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.r.tex); gl.uniform1i(this.r.u.uTex, 0);
    for (const [e, x, y, z] of list) {
      if (e.type === "item_display" || e.type === "block_display") this.drawDisplay(e, x, y, z, cam);
      else if (e.type === "item") this.drawItemEntity(e, x, y, z, cam);
      else if (e.equip && Object.keys(e.equip).length && (e.type === "armor_stand" || e.type === "player" || e.type === "zombie" || e.type === "mannequin")) this.held = true;
    }
    // 2) dokulu varlık modelleri
    this.heldQueue = [];
    this.common(this.prog2, this.u2, cam);
    for (const [e, x, y, z] of list) this.drawLiving(e, x, y, z, cam, alpha);
    // 3) elde/kafada eşyalar (doku dizisi)
    if (this.heldQueue.length) {
      this.common(this.r.prog, this.r.u, cam); gl.uniform1f(this.r.u.uAlphaTest, 0.5);
      gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.r.tex); gl.uniform1i(this.r.u.uTex, 0);
      for (const [it, M, ctx, L] of this.heldQueue) { gl.vertexAttrib2f(3, L[0], L[1]); this.drawItem(it, M, ctx); }
    }
    gl.vertexAttrib2f(3, 1, 1); gl.bindVertexArray(null);
    this.drawCrack(cam);
  }
  baseMatrix(x, y, z, cam) { return M4.translate(M4.ident(), x - cam.x, y - cam.y, z - cam.z); }
  dispLight(e, x, y, z) {
    const b = e.meta[16]; if (b !== undefined && b !== -1) return [((b >> 20) & 15) / 15, ((b >> 4) & 15) / 15];
    return this.light(x, y + 0.5, z);
  }
  displayMatrix(e, x, y, z, cam) {
    let M = this.baseMatrix(x, y, z, cam);
    const bb = e.meta[15] || 0, d = Math.PI / 180;
    if (bb === 0) { M = M4.rotY(M, -e.yaw * d); M = M4.rotX(M, e.pitch * d); }
    else if (bb === 3) { M = M4.rotY(M, -cam.yaw * d + Math.PI); M = M4.rotX(M, -cam.pitch * d); }
    else if (bb === 1) M = M4.rotY(M, -cam.yaw * d + Math.PI);
    else if (bb === 2) { M = M4.rotY(M, -e.yaw * d); M = M4.rotX(M, -cam.pitch * d); }
    const t = e.meta[11] || [0, 0, 0], l = e.meta[13] || [0, 0, 0, 1], s = e.meta[12] || [1, 1, 1], rr = e.meta[14] || [0, 0, 0, 1];
    M = M4.translate(M, t[0], t[1], t[2]); M = M4.quat(M, l); M = M4.scale(M, s[0], s[1], s[2]); M = M4.quat(M, rr);
    return M;
  }
  drawDisplay(e, x, y, z, cam) {
    const gl = this.gl, L = this.dispLight(e, x, y, z); gl.vertexAttrib2f(3, L[0], L[1]);
    let M = this.displayMatrix(e, x, y, z, cam);
    if (e.type === "block_display") { const st = e.meta[23]; if (st) this.drawMesh(this.blockMesh(st), M); return; }
    const it = e.meta[23]; if (!it) return;
    const ctx = ["none", "thirdperson_lefthand", "thirdperson_righthand", "firstperson_lefthand", "firstperson_righthand", "head", "gui", "ground", "fixed", "on_shelf"][e.meta[24] || 0];
    M = M4.rotY(M, Math.PI);
    this.drawItem(it, M, ctx);
  }
  drawItemEntity(e, x, y, z, cam) {
    const it = e.meta[8]; if (!it) return;
    const gl = this.gl, L = this.light(x, y + 0.25, z); gl.vertexAttrib2f(3, L[0], L[1]);
    const t = this.time + (e.id % 100);
    let M = this.baseMatrix(x, y + Math.sin(t / 10) * 0.1 + 0.1, z, cam); M = M4.rotY(M, t / 20);
    this.drawItem(it, M, "ground");
  }
  drawLiving(e, x, y, z, cam, alpha) {
    const gl = this.gl, d = Math.PI / 180;
    if (e.meta[0] & 0x20) return; // görünmez
    let layer, tex, pose = {};
    const a = this.anim.get(e.id) || { pos: 0, speed: 0, ospeed: 0 };
    const sw = a.pos, amt = Math.min(1, lerp(a.ospeed, a.speed, alpha));
    const yaw = lerpAngle(e.oyaw ?? e.yaw, e.ryaw ?? e.yaw, alpha), head = lerpAngle(e.ohead ?? e.head, e.rhead ?? e.head, alpha);
    const hy = clampAngle(head - yaw) * d, hp = (e.pitch || 0) * d;
    if (e.type === "player" || e.type === "mannequin") {
      const s = this.skinTexture(e); tex = s.tex; layer = s.slim ? "minecraft:player_slim#main" : "minecraft:player#main";
      pose = humanoid(sw, amt, hy, hp, e);
    } else {
      const mob = MOBS[e.type]; if (!mob) return;
      layer = mob[0]; tex = this.texture("assets/minecraft/textures/" + mob[1] + ".png");
      if (e.type === "villager" || e.type === "wandering_trader" || e.type === "zombie_villager") pose = { ".head": { yr: hy, xr: hp }, ".right_leg": { xr: Math.cos(sw * 0.6662) * 1.4 * amt * 0.5 }, ".left_leg": { xr: Math.cos(sw * 0.6662 + Math.PI) * 1.4 * amt * 0.5 } };
      else if (["zombie", "husk", "drowned", "skeleton", "stray", "wither_skeleton", "piglin", "zombified_piglin", "armor_stand", "pillager", "vindicator", "witch"].includes(e.type)) pose = humanoid(sw, amt, hy, hp, e, e.type.includes("zombie") || e.type === "husk" || e.type === "drowned");
      else pose = { ".head": { yr: hy, xr: hp }, ".right_hind_leg": { xr: Math.cos(sw * 0.6662) * 1.4 * amt }, ".left_hind_leg": { xr: Math.cos(sw * 0.6662 + Math.PI) * 1.4 * amt }, ".right_front_leg": { xr: Math.cos(sw * 0.6662 + Math.PI) * 1.4 * amt }, ".left_front_leg": { xr: Math.cos(sw * 0.6662) * 1.4 * amt } };
    }
    if (!tex || !this.models || !this.models[layer]) return;
    const L = e.guiLight ? [1, 1] : this.light(x, y + e.h * 0.5, z); gl.vertexAttrib2f(3, L[0], L[1]);
    const hurt = e.hurtAt && performance.now() - e.hurtAt < 500;
    gl.uniform4f(this.u2.uTint, 1, hurt ? 0.6 : 1, hurt ? 0.6 : 1, 1);
    let M = this.baseMatrix(x, y, z, cam);
    M = M4.rotY(M, (180 - yaw) * d);
    const sc = SCALE[e.type] || 1; M = M4.scale(M, -sc, -sc, sc); M = M4.translate(M, 0, -1.501, 0);
    this.drawModel(layer, tex, M, pose);
    gl.uniform4f(this.u2.uTint, 1, 1, 1, 1);
    // elde ve kafada taşınan eşyalar (vanilla ItemInHandLayer / CustomHeadLayer)
    const eq = e.equip, root = this.models[layer].root;
    if (eq && root.c && root.c.right_arm && !/villager|trader/.test(e.type)) {
      const leftMain = (e.type === "player" || e.type === "mannequin") && e.meta[16] === 0;
      for (const [slot, armName] of [[0, leftMain ? "left_arm" : "right_arm"], [1, leftMain ? "right_arm" : "left_arm"]]) {
        const it = eq[slot]; if (!it) continue; const left = armName === "left_arm";
        let A = this.partMatrix(root, [armName], M, pose); A = M4.rotX(A, -Math.PI / 2); A = M4.rotY(A, Math.PI); A = M4.translate(A, (left ? -1 : 1) / 16, 0.125, -0.625);
        this.heldQueue.push([it, A, left ? "thirdperson_lefthand" : "thirdperson_righthand", L]);
      }
      const hd = eq[5];
      if (hd && root.c.head && !/helmet|_cap$|turtle_scute/.test(hd.name)) {
        let H = this.partMatrix(root, ["head"], M, pose); H = M4.translate(H, 0, -0.25, 0); H = M4.rotY(H, Math.PI); H = M4.scale(H, 0.625, -0.625, -0.625);
        this.heldQueue.push([hd, H, "head", L]);
      }
    }
  }
  // model parçasının dünya matrisi (drawPart ile aynı dönüşüm sırası)
  partMatrix(root, names, m, pose) {
    let part = root, path = "";
    for (const n of names) {
      part = part.c && part.c[n]; if (!part) return m; path += "." + n;
      const p = pose && pose[path], P = part.p; let x = P[0], y = P[1], z = P[2], xr = P[3], yr = P[4], zr = P[5];
      if (p) { if (p.x !== undefined) x = p.x; if (p.y !== undefined) y = p.y; if (p.z !== undefined) z = p.z; xr += p.xr || 0; yr += p.yr || 0; zr += p.zr || 0; }
      m = M4.translate(m, x / 16, y / 16, z / 16); if (zr) m = M4.rotZ(m, zr); if (yr) m = M4.rotY(m, yr); if (xr) m = M4.rotX(m, xr);
    }
    return m;
  }
  // -------------------------------------------------------------- blok kırma çatlağı
  crackMesh(layer) {
    this.crackMeshes = this.crackMeshes || new Map(); let m = this.crackMeshes.get(layer); if (m) return m;
    const vb = new VB(), F = [[[0,0,0],[1,0,0],[1,0,1],[0,0,1]],[[0,1,1],[1,1,1],[1,1,0],[0,1,0]],[[1,1,0],[1,0,0],[0,0,0],[0,1,0]],[[0,1,1],[0,0,1],[1,0,1],[1,1,1]],[[0,1,0],[0,0,0],[0,0,1],[0,1,1]],[[1,1,1],[1,0,1],[1,0,0],[1,1,0]]], UV = [[0,0],[0,1],[1,1],[1,0]];
    for (const f of F) { vb.need(); f.forEach((v, i) => vb.v(v[0], v[1], v[2], UV[i][0], UV[i][1], layer, 1, 1, 255, 255, 255, 255)); vb.quads++; }
    m = this.upload(vb); this.crackMeshes.set(layer, m); return m;
  }
  drawCrack(cam) {
    const d = window.App && App.digProgress; if (!d) return;
    const k = Math.max(0, Math.min(9, Math.floor(d.prog * 10))), layer = this.A.texIndex.get("minecraft:block/destroy_stage_" + k); if (layer === undefined) return;
    const gl = this.gl; this.common(this.r.prog, this.r.u, cam); gl.uniform1f(this.r.u.uAlphaTest, 0.01); gl.uniform1f(this.r.u.uFullBright, 1);
    gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.r.tex); gl.uniform1i(this.r.u.uTex, 0);
    gl.enable(gl.BLEND); gl.blendFunc(gl.DST_COLOR, gl.SRC_COLOR); gl.enable(gl.POLYGON_OFFSET_FILL); gl.polygonOffset(-1, -1); gl.depthMask(false);
    let M = this.baseMatrix(d.x - 0.001, d.y - 0.001, d.z - 0.001, cam); M = M4.scale(M, 1.002, 1.002, 1.002);
    gl.vertexAttrib2f(3, 1, 1); this.drawMesh(this.crackMesh(layer), M);
    gl.depthMask(true); gl.disable(gl.POLYGON_OFFSET_FILL); gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA); gl.uniform1f(this.r.u.uFullBright, 0); gl.bindVertexArray(null);
  }
  // -------------------------------------------------------------- birinci şahıs el (vanilla ItemInHandRenderer)
  drawHand(cam, alpha) {
    const app = window.App, c = this.c, p = c.p; if (!app || !c.loaded || p.dead || p.gameMode === 3 || (app.input && app.input.thirdPerson) || !this.models) return;
    const gl = this.gl, now = performance.now(), it = c.inv[36 + c.held];
    const key = it ? it.name + JSON.stringify(it.comp && it.comp.item_model) : "";
    if (key !== this.handKey) { this.handKey = key; this.equipAt = now; }
    const swing = app.swingAt && now - app.swingAt < 300 ? (now - app.swingAt) / 300 : 0;
    const equip = Math.max(0, 1 - (now - (this.equipAt || 0)) / 200), side = 1, PI = Math.PI, rad = Math.PI / 180;
    const sq = Math.sqrt(swing);
    gl.clear(gl.DEPTH_BUFFER_BIT); gl.enable(gl.DEPTH_TEST); gl.disable(gl.CULL_FACE);
    const W = gl.drawingBufferWidth, H = gl.drawingBufferHeight, proj = M4.persp(70 * rad, W / H, 0.05, 16);
    const Lp = this.light(p.x, p.y + 1.62, p.z);
    if (it) {
      this.common(this.r.prog, this.r.u, cam); gl.uniformMatrix4fv(this.r.u.uVP, false, proj); gl.uniform1f(this.r.u.uAlphaTest, 0.1);
      gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.r.tex); gl.uniform1i(this.r.u.uTex, 0);
      let M = M4.ident();
      M = M4.translate(M, side * -0.4 * Math.sin(sq * PI), 0.2 * Math.sin(sq * PI * 2), -0.2 * Math.sin(swing * PI));
      M = M4.translate(M, side * 0.56, -0.52 + equip * -0.6, -0.72);
      const f = Math.sin(swing * swing * PI), g = Math.sin(sq * PI);
      M = M4.rotY(M, side * (45 + f * -20) * rad); M = M4.rotZ(M, side * g * -20 * rad); M = M4.rotX(M, g * -80 * rad); M = M4.rotY(M, side * -45 * rad);
      gl.vertexAttrib2f(3, Lp[0], Lp[1]); this.drawItem(it, M, "firstperson_righthand");
    } else {
      const pe = [...this.c.entities.values()].find(e => e.id === p.id) || { uuid: c.o.uuid, type: "player", meta: {} };
      const sk = this.skinTexture(pe.uuid ? pe : { uuid: c.o.uuid, meta: {} }); if (!sk || !sk.tex) return;
      const layer = sk.slim ? "minecraft:player_slim#main" : "minecraft:player#main", L = this.models[layer]; if (!L || !L.root.c.right_arm) return;
      this.common(this.prog2, this.u2, cam); gl.uniformMatrix4fv(this.u2.uVP, false, proj);
      const h = -0.3 * Math.sin(sq * PI), i = 0.4 * Math.sin(sq * PI * 2), j = -0.4 * Math.sin(swing * PI);
      let M = M4.translate(M4.ident(), side * (h + 0.64000005), i - 0.6 + equip * -0.6, j - 0.71999997);
      M = M4.rotY(M, side * 45 * rad);
      const k = Math.sin(swing * swing * PI), l = Math.sin(sq * PI);
      M = M4.rotY(M, side * l * 70 * rad); M = M4.rotZ(M, side * k * -20 * rad);
      M = M4.translate(M, side * -1, 3.6, 3.5); M = M4.rotZ(M, side * 120 * rad); M = M4.rotX(M, 200 * rad); M = M4.rotY(M, side * -135 * rad); M = M4.translate(M, side * 5.6, 0, 0);
      gl.vertexAttrib2f(3, Lp[0], Lp[1]);
      gl.activeTexture(gl.TEXTURE1); gl.bindTexture(gl.TEXTURE_2D, sk.tex); gl.uniform1i(this.u2.uTex2, 1);
      this.drawPart(layer, ".right_arm", L.root.c.right_arm, M, null);
    }
    gl.vertexAttrib2f(3, 1, 1); gl.bindVertexArray(null);
  }
  // envanterdeki oyuncu (vanilla InventoryScreen: kutu 49×70, 30 px/blok, fareyi takip eder)
  drawPortrait() {
    const P = window.App && App.portrait, c = this.c, p = c.p; if (!P || !this.models || !c.loaded) return;
    const gl = this.gl, W = gl.drawingBufferWidth, H = gl.drawingBufferHeight, d = Math.PI / 180;
    const rx = Math.round(P.fx * W), rw = Math.round(P.fw * W), rh = Math.round(P.fh * H), ry = H - Math.round(P.fy * H) - rh;
    gl.enable(gl.SCISSOR_TEST); gl.scissor(rx, ry, rw, rh); gl.viewport(rx, ry, rw, rh);
    gl.clearColor(0, 0, 0, 1); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT); gl.enable(gl.DEPTH_TEST); gl.disable(gl.CULL_FACE);
    const bw = P.bw / 30, bh = P.bh / 30, proj = new Float32Array(16);
    proj[0] = 2 / bw; proj[5] = 2 / bh; proj[10] = -0.2; proj[15] = 1;
    const xa = Math.atan(P.mx / 40), ya = Math.atan(P.my / 40), inv = c.inv;
    const e = this.portraitEnt = this.portraitEnt || { id: -0x7fff, type: "player", h: 1.8 };
    const pe = [...c.entities.values()].find(x => x.id === p.id);
    Object.assign(e, { uuid: c.o.uuid, meta: { 0: App.phys && App.phys.sneaking ? 2 : 0, 16: pe ? pe.meta[16] : 1, 17: pe ? pe.meta[17] : 0x7f }, guiLight: true,
      yaw: xa * 20, head: xa * 40, pitch: -ya * 20, oyaw: undefined, ryaw: undefined, ohead: undefined, rhead: undefined,
      equip: { 0: inv[36 + c.held], 1: inv[45], 2: inv[8], 3: inv[7], 4: inv[6], 5: inv[5] } });
    const cam0 = { x: 0, y: 0, z: 0 };
    this.heldQueue = [];
    this.common(this.prog2, this.u2, cam0); gl.uniformMatrix4fv(this.u2.uVP, false, proj);
    this.drawLiving(e, 0, -(0.9 + 0.0625), 0, cam0, 1);
    if (this.heldQueue.length) {
      this.common(this.r.prog, this.r.u, cam0); gl.uniformMatrix4fv(this.r.u.uVP, false, proj); gl.uniform1f(this.r.u.uAlphaTest, 0.5);
      gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D_ARRAY, this.r.tex); gl.uniform1i(this.r.u.uTex, 0);
      for (const [it, M, ctx] of this.heldQueue) { gl.vertexAttrib2f(3, 1, 1); this.drawItem(it, M, ctx); }
    }
    this.heldQueue = [];
    gl.vertexAttrib2f(3, 1, 1); gl.bindVertexArray(null);
    gl.disable(gl.SCISSOR_TEST); gl.viewport(0, 0, W, H);
  }
  drawTexts(cam, alpha) {
    const gl = this.gl; if (!this.vis) return;
    this.common(this.prog2, this.u2, cam); gl.enable(gl.BLEND); gl.disable(gl.CULL_FACE);
    const d = Math.PI / 180;
    for (const [e, x, y, z] of this.vis) {
      let comp = null, M = null, opts = {}, see = false;
      if (e.type === "text_display") {
        comp = e.meta[23]; if (!comp) continue;
        const fl = e.meta[27] || 0; opts = { lineWidth: e.meta[24] ?? 200, bg: fl & 4 ? 0x40000000 : (e.meta[25] ?? 0x40000000), opacity: e.meta[26] ?? 255, shadow: !!(fl & 1), align: fl & 8 ? 1 : fl & 16 ? 2 : 0 };
        if (opts.opacity < 0) opts.opacity += 256;
        M = this.displayMatrix(e, x, y, z, cam); M = M4.rotY(M, Math.PI); see = !!(fl & 2);
        const L = this.dispLight(e, x, y, z); gl.vertexAttrib2f(3, L[0], L[1]); gl.uniform1f(this.u2.uFullBright, 0);
      } else {
        // isim etiketi
        let name = null;
        if (e.type === "player") { const inf = this.c.players.get(e.uuid); if (inf) { const team = [...this.c.teams.values()].find(t => t.players.has(inf.name)); if (team && team.nametag === 1) continue; name = team ? [team.prefix || "", { text: inf.name, color: team.color !== null && team.color !== undefined ? COLOR_IDS[team.color] : undefined }, team.suffix || ""] : inf.name; } }
        else if (e.meta[2] && e.meta[3]) name = e.meta[2];
        if (!name) continue;
        if ((x - cam.x) ** 2 + (y - cam.y) ** 2 + (z - cam.z) ** 2 > 64 * 64) continue;
        comp = name; opts = { bg: 0x40000000 };
        M = this.baseMatrix(x, y + e.h + 0.5, z, cam); M = M4.rotY(M, -cam.yaw * d + Math.PI); M = M4.rotX(M, -cam.pitch * d); M = M4.rotY(M, Math.PI);
        gl.vertexAttrib2f(3, 1, 1); gl.uniform1f(this.u2.uFullBright, 1);
      }
      const t = this.textTex(JSON.stringify([comp, opts]), comp, opts); if (!t) continue;
      if (see) gl.disable(gl.DEPTH_TEST);
      this.drawText(t, M4.rotY(M, Math.PI));
      if (see) gl.enable(gl.DEPTH_TEST);
    }
    gl.uniform1f(this.u2.uFullBright, 0); gl.vertexAttrib2f(3, 1, 1); gl.bindVertexArray(null);
  }
}
const COLOR_IDS = ["black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray", "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"];
function humanoid(sw, amt, hy, hp, e, zombie) {
  const sneak = e.meta && e.meta[6] === 5;
  const swing = e.anim && e.anim.a === 0 ? Math.max(0, 1 - (performance.now() - e.anim.at) / 300) : 0;
  const p = {
    ".head": { yr: hy, xr: hp }, ".hat": { yr: hy, xr: hp },
    ".right_arm": { xr: zombie ? -Math.PI / 2 : Math.cos(sw * 0.6662 + Math.PI) * 2 * amt * 0.5 - Math.sin(swing * Math.PI) * 1.2 },
    ".left_arm": { xr: zombie ? -Math.PI / 2 : Math.cos(sw * 0.6662) * 2 * amt * 0.5 },
    ".right_leg": { xr: Math.cos(sw * 0.6662) * 1.4 * amt }, ".left_leg": { xr: Math.cos(sw * 0.6662 + Math.PI) * 1.4 * amt },
  };
  if (sneak) { p[".body"] = { xr: 0.5 }; p[".head"].y = 4.2; p[".right_leg"].z = 4; p[".left_leg"].z = 4; p[".right_leg"].y = 12.2; p[".left_leg"].y = 12.2; }
  return p;
}
function tintColor(t, item) {
  const ty = (t.type || "").replace("minecraft:", ""), c = item.comp || {};
  if (ty === "constant") return t.value & 0xffffff;
  if (ty === "dye") return (c.dyed_color ?? t.default ?? -1) & 0xffffff;
  if (ty === "potion") return c.potion_contents && c.potion_contents.color !== null && c.potion_contents.color !== undefined ? c.potion_contents.color & 0xffffff : (t.default ?? 0xf800f8) & 0xffffff;
  if (ty === "grass") return 0x7cbd6b;
  if (ty === "custom_model_data") { const cm = c.custom_model_data; return cm && cm.colors && cm.colors[t.index || 0] !== undefined ? cm.colors[t.index || 0] & 0xffffff : (t.default ?? -1) & 0xffffff; }
  if (ty === "firework") return (t.default ?? 0x8a8a8a) & 0xffffff;
  if (ty === "map_color") return 0x46402e;
  return (t.default ?? -1) & 0xffffff;
}
function fixSkin(img) { // 64×32 eski deri → 64×64
  if (img.height === 64) return img;
  const o = new ImageData(64, 64); o.data.set(img.data); return o;
}
const lerp = (a, b, t) => a + (b - a) * t;
const clamp = (v, a, b) => Math.max(a, Math.min(b, v));
function clampAngle(a) { a = ((a % 360) + 540) % 360 - 180; return Math.max(-75, Math.min(75, a)); }
function lerpAngle(a, b, t) { let d = ((b - a) % 360 + 540) % 360 - 180; return a + d * t; }
function VS_SRC() { return window.Render.VS_SOURCE; }
window.Entities = { EntityRenderer };
})();
