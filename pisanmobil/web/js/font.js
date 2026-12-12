// Pisan Mobil — Minecraft bitmap yazı tipi (varlıklardaki font/*.json sağlayıcıları) ile metin çizimi.
"use strict";
(function () {
const COL = { black: 0x000000, dark_blue: 0x0000aa, dark_green: 0x00aa00, dark_aqua: 0x00aaaa, dark_red: 0xaa0000, dark_purple: 0xaa00aa, gold: 0xffaa00, gray: 0xaaaaaa, dark_gray: 0x555555, blue: 0x5555ff, green: 0x55ff55, aqua: 0x55ffff, red: 0xff5555, light_purple: 0xff55ff, yellow: 0xffff55, white: 0xffffff };

class Font {
  constructor() { this.glyphs = new Map(); this.space = new Map([[" ", 4]]); this.fonts = new Map(); }
  // id: "minecraft:default" gibi; sağlayıcıları yükle
  async load(assets, renderer, id = "minecraft:default") {
    const g = new Map(), sp = new Map([[" ", 4]]);
    const add = async (fid, depth) => {
      if (depth > 4) return;
      const j = assets.json(assets.path(fid, "font", ".json")); if (!j) return;
      for (const p of j.providers || []) {
        const t = (p.type || "").replace("minecraft:", "");
        if (t === "reference") await add(p.id, depth + 1);
        else if (t === "space") { for (const k in p.advances || {}) if (!sp.has(k)) sp.set(k, p.advances[k]); }
        else if (t === "bitmap") {
          const img = await renderer.image(assets.path(p.file, "textures", ""));
          if (!img) continue;
          const rows = p.chars || [], nr = rows.length, nc = Math.max(...rows.map(r => [...r].length));
          const cw = img.width / nc, chh = img.height / nr, h = p.height ?? 8, asc = p.ascent ?? 7, sc = h / chh;
          const cv = new OffscreenCanvas(img.width, img.height); cv.getContext("2d").putImageData(img, 0, 0);
          rows.forEach((row, ri) => [...row].forEach((ch, ci) => {
            if (ch === "\u0000" || g.has(ch)) return;
            // genişlik: sağdan ilk dolu sütun
            let w = 0;
            for (let x = cw - 1; x >= 0 && !w; x--) for (let y = 0; y < chh; y++) if (img.data[((ri * chh + y) * img.width + ci * cw + x) * 4 + 3] > 0) { w = x + 1; break; }
            g.set(ch, { cv, sx: ci * cw, sy: ri * chh, sw: cw, sh: chh, adv: Math.floor(w * sc + 0.5) + 1, sc, asc, h });
          }));
        }
      }
    };
    await add(id, 0);
    this.fonts.set(id, { g, sp });
    if (id === "minecraft:default") { this.glyphs = g; this.space = sp; this.ready = true; }
  }
  font(id) { return this.fonts.get(id || "minecraft:default") || { g: this.glyphs, sp: this.space }; }
  charWidth(ch, bold, fid) {
    const f = this.font(fid);
    if (f.sp.has(ch)) return f.sp.get(ch);
    const gl = f.g.get(ch) || this.glyphs.get(ch); if (gl) return gl.adv + (bold ? 1 : 0);
    return this.fallbackWidth(ch) + (bold ? 1 : 0);
  }
  fallbackWidth(ch) { if (!this.mctx) { this.mctx = new OffscreenCanvas(16, 16).getContext("2d"); this.mctx.font = "8px sans-serif"; } return Math.ceil(this.mctx.measureText(ch).width) + 1; }
  // runs: Core.textRuns çıktısı [{t, color, bold, italic, ...}]
  width(runs) { let w = 0; for (const r of runs) for (const ch of r.t) w += this.charWidth(ch, r.b, r.f); return w; }
  widthText(s) { return this.width([{ t: s }]); }
  // ctx'e (ölçek s) çiz; renk: run.color (ad ya da #hex)
  draw(ctx, runs, x, y, s = 1, shadow = true, alpha = 1, defColor = 0xffffff) {
    const x0 = x;
    if (shadow) this.drawRuns(ctx, runs, x + s, y + s, s, true, alpha, defColor);
    return this.drawRuns(ctx, runs, x0, y, s, false, alpha, defColor) - x0;
  }
  drawRuns(ctx, runs, x, y, s, isShadow, alpha, defColor) {
    for (const r of runs) {
      let c = r.c === undefined || r.c === null ? defColor : typeof r.c === "number" ? r.c : r.c[0] === "#" ? parseInt(r.c.slice(1), 16) : (COL[r.c] ?? defColor);
      if (isShadow) c = ((c >> 16 & 255) >> 2) << 16 | ((c >> 8 & 255) >> 2) << 8 | ((c & 255) >> 2);
      const f = this.font(r.f);
      for (const ch of r.t) {
        if (f.sp.has(ch)) { x += f.sp.get(ch) * s; continue; }
        const gl = f.g.get(ch) || this.glyphs.get(ch);
        if (gl) {
          this.blit(ctx, gl, x, y, s, c, alpha, r.i);
          if (r.b) this.blit(ctx, gl, x + s, y, s, c, alpha, r.i);
          x += (gl.adv + (r.b ? 1 : 0)) * s;
        } else {
          ctx.save(); ctx.globalAlpha = alpha; ctx.fillStyle = "#" + c.toString(16).padStart(6, "0"); ctx.font = (r.b ? "bold " : "") + Math.round(8 * s) + "px sans-serif"; ctx.textBaseline = "top"; ctx.fillText(ch, x, y - s * 0.5); ctx.restore();
          x += (this.fallbackWidth(ch) + (r.b ? 1 : 0)) * s;
        }
        if (r.u || r.s) { ctx.fillStyle = "#" + c.toString(16).padStart(6, "0"); ctx.fillRect(x - this.charWidth(ch, r.b, r.f) * s, y + (r.u ? 8 : 3.5) * s, this.charWidth(ch, r.b, r.f) * s, s); }
      }
    }
    return x;
  }
  // Renkli glif: tint önbelleği (glif atlası × renk)
  blit(ctx, gl, x, y, s, c, alpha, italic) {
    const key = c; let tc = this.tinted.get(gl.cv); if (!tc) { tc = new Map(); this.tinted.set(gl.cv, tc); }
    let cv = tc.get(key);
    if (!cv) {
      cv = new OffscreenCanvas(gl.cv.width, gl.cv.height); const x2 = cv.getContext("2d");
      x2.drawImage(gl.cv, 0, 0); x2.globalCompositeOperation = "source-in"; x2.fillStyle = "#" + c.toString(16).padStart(6, "0"); x2.fillRect(0, 0, cv.width, cv.height);
      tc.set(key, cv);
    }
    const dy = (7 - gl.asc) * s, dh = gl.sh * gl.sc * s, dw = gl.sw * gl.sc * s;
    ctx.globalAlpha = alpha; ctx.imageSmoothingEnabled = false;
    if (italic) { ctx.save(); ctx.transform(1, 0, -0.25, 1, (y + dy) * 0.25, 0); ctx.drawImage(cv, gl.sx, gl.sy, gl.sw, gl.sh, x, y + dy, dw, dh); ctx.restore(); }
    else ctx.drawImage(cv, gl.sx, gl.sy, gl.sw, gl.sh, x, y + dy, dw, dh);
    ctx.globalAlpha = 1;
  }
  get tinted() { return this._t || (this._t = new Map()); }
}
// Metin bileşenini satırlara böl (\n)
function lines(runs) {
  const out = [[]];
  for (const r of runs) { const parts = r.t.split("\n"); parts.forEach((p, i) => { if (i > 0) out.push([]); if (p) out[out.length - 1].push(Object.assign({}, r, { t: p })); }); }
  return out;
}
window.FontMod = { Font, lines, COL };
})();
