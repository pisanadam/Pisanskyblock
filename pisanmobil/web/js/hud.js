// Pisan Mobil — oyun içi arayüz (HUD): hotbar, can/açlık/xp, sohbet, skor tablosu, başlıklar, boss barları,
// eşya simgeleri (WebGL ile vanilla "gui" dönüşümünden çizilir).
"use strict";
(function () {
const { M4 } = window.Render;

class IconRenderer {
  constructor(app) {
    this.app = app; this.cache = new Map(); this.queue = []; const gl = app.r.gl; this.gl = gl; this.N = 64;
    this.fb = gl.createFramebuffer(); this.ct = gl.createTexture(); gl.bindTexture(gl.TEXTURE_2D, this.ct);
    gl.texImage2D(gl.TEXTURE_2D, 0, gl.RGBA, this.N, this.N, 0, gl.RGBA, gl.UNSIGNED_BYTE, null);
    this.db = gl.createRenderbuffer(); gl.bindRenderbuffer(gl.RENDERBUFFER, this.db); gl.renderbufferStorage(gl.RENDERBUFFER, gl.DEPTH_COMPONENT16, this.N, this.N);
    gl.bindFramebuffer(gl.FRAMEBUFFER, this.fb); gl.framebufferTexture2D(gl.FRAMEBUFFER, gl.COLOR_ATTACHMENT0, gl.TEXTURE_2D, this.ct, 0); gl.framebufferRenderbuffer(gl.FRAMEBUFFER, gl.DEPTH_ATTACHMENT, gl.RENDERBUFFER, this.db);
    gl.bindFramebuffer(gl.FRAMEBUFFER, null); this.px = new Uint8Array(this.N * this.N * 4);
  }
  key(it) { const c = it.comp || {}; return it.name + "|" + JSON.stringify([c.item_model, c.custom_model_data, c.dyed_color, c.potion_contents && c.potion_contents.color, c.enchantment_glint_override, !!(c.enchantments && c.enchantments.length)]) + "|" + this.app.assets.version; }
  get(it) {
    if (!it) return null; const k = this.key(it); const c = this.cache.get(k);
    if (c !== undefined) return c;
    if (!this.queue.find(q => q[0] === k)) this.queue.push([k, it]);
    return null;
  }
  process(max = 6) {
    const E = this.app.ents; if (!E || !this.queue.length) return;
    const gl = this.gl, r = this.app.r, N = this.N;
    gl.bindFramebuffer(gl.FRAMEBUFFER, this.fb); gl.viewport(0, 0, N, N);
    for (let i = 0; i < max && this.queue.length; i++) {
      const [k, it] = this.queue.shift();
      const m = E.itemMesh(it, "gui"); if (!m) { this.cache.set(k, false); continue; }
      gl.clearColor(0, 0, 0, 0); gl.clear(gl.COLOR_BUFFER_BIT | gl.DEPTH_BUFFER_BIT);
      gl.useProgram(r.prog); gl.enable(gl.DEPTH_TEST); gl.disable(gl.CULL_FACE); gl.disable(gl.BLEND);
      const P = M4.ident(); P[0] = 2; P[5] = 2; P[10] = -0.2; // ortografik: ±0.5 → ±1
      gl.uniformMatrix4fv(r.u.uVP, false, P); gl.uniform3f(r.u.uOrigin, 0, 0, 0);
      gl.activeTexture(gl.TEXTURE0); gl.bindTexture(gl.TEXTURE_2D_ARRAY, r.tex); gl.uniform1i(r.u.uTex, 0);
      gl.uniform1f(r.u.uSky, 1); gl.uniform3f(r.u.uFog, 0, 0, 0); gl.uniform2f(r.u.uFogRange, 1e6, 2e6); gl.uniform1f(r.u.uGamma, 0); gl.uniform4f(r.u.uTint, 1, 1, 1, 1); gl.uniform1f(r.u.uFullBright, 1); gl.uniform1f(r.u.uAlphaTest, 0.1);
      gl.vertexAttrib2f(3, 1, 1);
      let M = E.applyDisplay(M4.ident(), m.display.gui, false);
      E.drawMesh(m, M4.translate(M, -0.5, -0.5, -0.5));
      gl.readPixels(0, 0, N, N, gl.RGBA, gl.UNSIGNED_BYTE, this.px);
      const img = new ImageData(N, N); for (let y = 0; y < N; y++) img.data.set(this.px.subarray((N - 1 - y) * N * 4, (N - y) * N * 4), y * N * 4);
      const cv = new OffscreenCanvas(N, N); cv.getContext("2d").putImageData(img, 0, 0);
      const c = it.comp || {}; cv.glint = c.enchantment_glint_override ?? !!(c.enchantments && c.enchantments.length);
      this.cache.set(k, cv);
    }
    gl.bindFramebuffer(gl.FRAMEBUFFER, null); gl.uniform1f(r.u.uFullBright, 0);
  }
}

class HUD {
  constructor(app) {
    this.app = app; this.cv = document.getElementById("hud"); this.ctx = this.cv.getContext("2d");
    this.font = new FontMod.Font(); this.sprites = new Map(); this.chat = []; this.icons = new IconRenderer(app);
    this.font.load(app.assets, app.r);
    this.loadLang();
    this.titleT = 0;
  }
  async loadLang() {
    // Türkçe çeviri: Mojang varlık dizininden (köprü önbelleği); yoksa jar içindeki en_us
    let lang = null;
    try { const r = await fetch(Bridge.base() + "/mc/lang/tr_tr.json"); if (r.ok) lang = await r.json(); } catch (e) { }
    const en = this.app.assets.json("assets/minecraft/lang/en_us.json") || {};
    Core.setLang(Object.assign({}, en, lang || {}));
  }
  sprite(path) {
    let s = this.sprites.get(path); if (s !== undefined) return s;
    this.sprites.set(path, null);
    this.app.r.image("assets/minecraft/textures/gui/sprites/" + path + ".png").then(img => { if (!img) return; const c = new OffscreenCanvas(img.width, img.height); c.getContext("2d").putImageData(img, 0, 0); this.sprites.set(path, c); });
    return null;
  }
  attach(c) {
    this.c = c;
    c.on.chat = t => this.addChat(t);
    c.on.title = () => { this.titleT = performance.now(); };
    c.on.death = msg => this.app.input && this.app.input.showDeath(msg);
    c.on.respawn = () => this.app.input && this.app.input.hideDeath();
    c.on.screen = s => this.app.input && this.app.input.onScreen(s);
    c.on.dialog = d => this.app.input && this.app.input.showDialog(d);
    c.on.dialogClear = () => this.app.input && this.app.input.hideDialog();
    c.on.inventory = () => this.app.input && this.app.input.onInventory();
  }
  addChat(t) { this.chat.push({ t, at: performance.now() }); if (this.chat.length > 100) this.chat.shift(); if (this.app.input) this.app.input.onChat(t); }
  disconnected(t) { if (this.app.input) this.app.input.showDisconnected(t); else alert(t); }
  scale() { const w = this.cv.width, h = this.cv.height; let s = Math.max(1, Math.min(Math.floor(w / 320), Math.floor(h / 240))); if (this.app.guiScale) s = Math.min(s, this.app.guiScale); return s; }
  tick() { }
  draw3d() { }
  frame(dt) {
    const cv = this.cv, dpr = Math.min(window.devicePixelRatio || 1, 2), W = Math.floor(cv.clientWidth * dpr), H = Math.floor(cv.clientHeight * dpr);
    if (cv.width !== W || cv.height !== H) { cv.width = W; cv.height = H; }
    const x = this.ctx; x.setTransform(1, 0, 0, 1, 0, 0); x.clearRect(0, 0, W, H); this.app.portrait = null;
    this.icons.process();
    const c = this.c; if (!c || !c.loaded) return;
    const s = this.scale(); x.setTransform(s, 0, 0, s, 0, 0); x.imageSmoothingEnabled = false;
    const w = W / s, h = H / s; this.gw = w; this.gh = h; this.gs = s;
    const p = c.p, survival = p.gameMode === 0 || p.gameMode === 2;
    // nişangah
    const ch = this.sprite("hud/crosshair"); if (ch && !(this.app.input && this.app.input.screenOpen)) { x.globalCompositeOperation = "difference"; x.drawImage(ch, Math.floor(w / 2 - 7.5), Math.floor(h / 2 - 7.5)); x.globalCompositeOperation = "source-over"; }
    // hotbar
    const hb = this.sprite("hud/hotbar"), sel = this.sprite("hud/hotbar_selection"), hx = Math.floor(w / 2 - 91), hy = h - 22;
    this.hotbarRect = [hx, hy, 182, 22];
    if (hb) x.drawImage(hb, hx, hy); if (sel) x.drawImage(sel, hx - 1 + c.held * 20, hy - 1);
    for (let i = 0; i < 9; i++) this.drawItem(c.inv[36 + i], hx + 3 + i * 20, hy + 3);
    const off = c.inv[45]; if (off) { const o = this.sprite("hud/hotbar_offhand_left"); if (o) x.drawImage(o, hx - 29, hy - 1); this.drawItem(off, hx - 26, hy + 3); }
    if (survival) {
      // xp
      const xb = this.sprite("hud/experience_bar_background"), xpp = this.sprite("hud/experience_bar_progress"), xy = h - 29;
      if (xb) x.drawImage(xb, hx, xy);
      if (xpp && p.xpBar > 0) x.drawImage(xpp, 0, 0, Math.floor(182 * p.xpBar), 5, hx, xy, Math.floor(182 * p.xpBar), 5);
      if (p.level > 0) { const t = String(p.level), tw = this.font.widthText(t), tx = Math.floor(w / 2 - tw / 2), ty = xy - 6; for (const [dx, dy] of [[1, 0], [-1, 0], [0, 1], [0, -1]]) this.font.draw(x, [{ t }], tx + dx, ty + dy, 1, false, 1, 0); this.font.draw(x, [{ t }], tx, ty, 1, false, 1, 0x80ff20); }
      // can
      const hp = Math.ceil(p.health), maxHp = Math.max(20, Math.ceil((p.attrs["minecraft:max_health"] || { base: 20 }).base || 20)), rows = Math.ceil(maxHp / 20);
      const blink = performance.now() - (this.lastHurt || 0) < 500 && Math.floor(performance.now() / 150) % 2;
      const poison = [...p.effects.keys()].some(k => this.app.reg.d.mobEffects[k] === "poison"), wither = [...p.effects.keys()].some(k => this.app.reg.d.mobEffects[k] === "wither");
      const kind = wither ? "withered_" : poison ? "poisoned_" : "";
      const cont = this.sprite("hud/heart/container" + (blink ? "_blinking" : "")), full = this.sprite("hud/heart/" + kind + "full"), half = this.sprite("hud/heart/" + kind + "half");
      const shake = hp <= 4 ? () => Math.round(Math.random() * 2 - 1) : () => 0;
      for (let i = 0; i < maxHp / 2; i++) {
        const row = Math.floor(i / 10), xx = hx + (i % 10) * 8, yy = h - 39 - row * Math.max(10 - (rows - 2), 3) + shake();
        if (cont) x.drawImage(cont, xx, yy);
        if (hp >= i * 2 + 2) { if (full) x.drawImage(full, xx, yy); } else if (hp === i * 2 + 1 && half) x.drawImage(half, xx, yy);
      }
      // açlık
      const ff = this.sprite("hud/food_full"), fh = this.sprite("hud/food_half"), fe = this.sprite("hud/food_empty");
      if (!c.vehicle) for (let i = 0; i < 10; i++) { const xx = hx + 182 - 9 - i * 8, yy = h - 39 + (p.sat <= 0 && this.app.r.client.time && (Math.random() < 0.02) ? 1 : 0); if (fe) x.drawImage(fe, xx, yy); if (p.food >= i * 2 + 2) { if (ff) x.drawImage(ff, xx, yy); } else if (p.food === i * 2 + 1 && fh) x.drawImage(fh, xx, yy); }
      // zırh
      const armor = p.attrs["minecraft:armor"]; const av = armor ? armor.base + armor.mods.reduce((a, m) => a + (m.op === 0 ? m.amount : 0), 0) : 0;
      if (av > 0) { const af = this.sprite("hud/armor_full"), ah = this.sprite("hud/armor_half"), ae = this.sprite("hud/armor_empty"); for (let i = 0; i < 10; i++) { const xx = hx + i * 8, yy = h - 49 - (rows - 1) * 10; if (av >= i * 2 + 2) { if (af) x.drawImage(af, xx, yy); } else if (av === i * 2 + 1) { if (ah) x.drawImage(ah, xx, yy); } else if (ae) x.drawImage(ae, xx, yy); } }
    }
    // aksiyon çubuğu
    if (c.actionbar && performance.now() - c.actionbar.at < 3000) {
      const a = Math.min(1, (3000 - (performance.now() - c.actionbar.at)) / 500), runs = Core.textRuns(c.actionbar.t), tw = this.font.width(runs);
      this.font.draw(x, runs, Math.floor(w / 2 - tw / 2), h - 59 - (survival ? 9 : 0), 1, true, a);
    }
    this.drawChat(x, w, h);
    this.drawSidebar(x, w, h);
    this.drawBoss(x, w);
    this.drawTitle(x, w, h);
    if (this.app.input && this.app.input.tabOpen) this.drawTab(x, w, h);
    if (this.app.input && this.app.input.screenOpen) this.app.input.drawScreen(x, w, h);
  }
  drawItem(it, x0, y0, sz = 16) {
    if (!it) return; const x = this.ctx, ic = this.icons.get(it);
    if (ic) { x.imageSmoothingEnabled = true; x.drawImage(ic, x0, y0, sz, sz); x.imageSmoothingEnabled = false; if (ic.glint) { x.globalCompositeOperation = "lighter"; x.globalAlpha = 0.25 + 0.15 * Math.sin(performance.now() / 300); x.fillStyle = "#8040cc"; x.fillRect(x0, y0, sz, sz); x.globalAlpha = 1; x.globalCompositeOperation = "source-over"; } }
    const c = it.comp || {};
    if (c.damage && c.max_damage) { const f = 1 - c.damage / c.max_damage, bw = Math.round(13 * f); x.fillStyle = "#000"; x.fillRect(x0 + 2, y0 + 13, 13, 2); x.fillStyle = "hsl(" + Math.round(f * 120) + ",100%,50%)"; x.fillRect(x0 + 2, y0 + 13, bw, 1); }
    if (it.count > 1) { const t = String(it.count), tw = this.font.widthText(t); this.font.draw(x, [{ t }], x0 + 17 - tw, y0 + 9, 1, true); }
  }
  drawChat(x, w, h) {
    const open = this.app.input && this.app.input.chatOpen; if (open) return; // açıkken DOM listesi gösterilir
    const now = performance.now(), maxW = Math.min(320, w - 8); let y = h - 48;
    const list = this.chat.filter(m => now - m.at < 10000).slice(-10);
    const lines = [];
    for (const m of list) { const runs = Core.textRuns(m.t); for (const l of this.wrap(runs, maxW)) lines.push({ l, a: Math.min(1, (10000 - (now - m.at)) / 1000) }); }
    for (const ln of lines.slice(-10).reverse()) {
      y -= 9; x.globalAlpha = ln.a * 0.5; x.fillStyle = "#000"; x.fillRect(2, y, maxW + 4, 9); x.globalAlpha = 1;
      this.font.draw(x, ln.l, 4, y + 1, 1, true, ln.a);
    }
  }
  wrap(runs, maxW) {
    const out = []; for (const line of FontMod.lines(runs)) {
      let cur = [], w = 0;
      for (const r of line) for (const word of r.t.split(/(?<= )/)) { const ww = this.font.width([{ ...r, t: word }]); if (w + ww > maxW && cur.length) { out.push(cur); cur = []; w = 0; } cur.push({ ...r, t: word }); w += ww; }
      out.push(cur);
    }
    return out;
  }
  drawSidebar(x, w, h) {
    const c = this.c, name = c.display[1]; if (!name) return; const o = c.objectives.get(name); if (!o) return;
    const teamOf = n => { for (const t of c.teams.values()) if (t.players.has(n)) return t; return null; };
    const rows = [...o.scores.entries()].filter(([n]) => !n.startsWith("#")).sort((a, b) => b[1].v - a[1].v || (a[0] < b[0] ? -1 : 1)).slice(0, 15).map(([n, s]) => {
      const t = teamOf(n); const runs = s.disp ? Core.textRuns(s.disp) : Core.textRuns([t ? t.prefix || "" : "", n, t ? t.suffix || "" : ""]);
      const fmt = s.fmt || o.fmt; const num = fmt && fmt.blank ? [] : fmt && fmt.fixed ? Core.textRuns(fmt.fixed) : [{ t: String(s.v), c: "#FF5555" }];
      return { runs, num };
    });
    const title = Core.textRuns(o.title);
    let mw = this.font.width(title); for (const r of rows) mw = Math.max(mw, this.font.width(r.runs) + (r.num.length ? this.font.width(r.num) + 8 : 0));
    const lh = 9, total = rows.length * lh + lh + 1, x1 = w - mw - 3, y0 = Math.floor(h / 2 - total / 3);
    x.fillStyle = "rgba(0,0,0,0.4)"; x.fillRect(x1 - 2, y0, mw + 4, lh + 1);
    x.fillStyle = "rgba(0,0,0,0.3)"; x.fillRect(x1 - 2, y0 + lh + 1, mw + 4, rows.length * lh);
    this.font.draw(x, title, Math.floor(x1 + mw / 2 - this.font.width(title) / 2), y0 + 1, 1, false);
    rows.forEach((r, i) => { const yy = y0 + lh + 1 + i * lh; this.font.draw(x, r.runs, x1, yy, 1, false); if (r.num.length) this.font.draw(x, r.num, x1 + mw - this.font.width(r.num), yy, 1, false); });
  }
  drawBoss(x, w) {
    let y = 12; const cols = ["pink", "blue", "red", "green", "yellow", "purple", "white"];
    for (const b of this.c.bossbars.values()) {
      const col = cols[b.color] || "white", bg = this.sprite("boss_bar/" + col + "_background"), pr = this.sprite("boss_bar/" + col + "_progress"), bx = Math.floor(w / 2 - 91);
      if (bg) x.drawImage(bg, bx, y); if (pr) { const pw = Math.floor(182 * b.progress); if (pw > 0) x.drawImage(pr, 0, 0, pw, 5, bx, y, pw, 5); }
      if (b.overlay > 0) { const n = [0, 6, 10, 12, 20][b.overlay], ob = this.sprite("boss_bar/notched_" + n + "_progress"); if (ob) x.drawImage(ob, bx, y); }
      const runs = Core.textRuns(b.name), tw = this.font.width(runs); this.font.draw(x, runs, Math.floor(w / 2 - tw / 2), y - 9, 1, true);
      y += 19; if (y > 120) break;
    }
  }
  drawTitle(x, w, h) {
    const c = this.c, t = c.title; if (!t) return;
    const [fi, st, fo] = c.titleAnim || [10, 70, 20], el = (performance.now() - this.titleT) / 50, tot = fi + st + fo;
    if (el > tot) return;
    const a = el < fi ? el / fi : el > fi + st ? (tot - el) / fo : 1;
    if (t.title) { const r = Core.textRuns(t.title), tw = this.font.width(r) * 4; this.font.draw(x, r, Math.floor(w / 2 - tw / 2), Math.floor(h / 2 - 30), 4, true, a); }
    if (t.sub) { const r = Core.textRuns(t.sub), tw = this.font.width(r) * 2; this.font.draw(x, r, Math.floor(w / 2 - tw / 2), Math.floor(h / 2 + 4), 2, true, a); }
  }
  drawTab(x, w, h) {
    const c = this.c, list = [...c.players.values()].filter(p => p.listed !== false).sort((a, b) => (b.order || 0) - (a.order || 0) || (a.gm === 3) - (b.gm === 3) || (a.name < b.name ? -1 : 1)).slice(0, 80);
    const teamOf = n => { for (const t of c.teams.values()) if (t.players.has(n)) return t; return null; };
    const ent = list.map(p => { const t = teamOf(p.name); return { runs: Core.textRuns(p.display || [t ? t.prefix || "" : "", p.name, t ? t.suffix || "" : ""]), ping: p.ping }; });
    const cols = Math.ceil(list.length / 20) || 1, perCol = Math.ceil(list.length / cols) || 1;
    let cw = 60; for (const e of ent) cw = Math.max(cw, this.font.width(e.runs) + 14);
    const header = c.tabHeader ? this.wrap(Core.textRuns(c.tabHeader), w - 20) : [], footer = c.tabFooter ? this.wrap(Core.textRuns(c.tabFooter), w - 20) : [];
    let tw = Math.max(cols * (cw + 1), ...header.map(l => this.font.width(l)), ...footer.map(l => this.font.width(l)));
    const th = header.length * 9 + perCol * 9 + footer.length * 9 + 4, x0 = Math.floor(w / 2 - tw / 2), y0 = 10;
    x.fillStyle = "rgba(0,0,0,0.5)"; x.fillRect(x0 - 2, y0 - 2, tw + 4, th + 4);
    let y = y0; for (const l of header) { this.font.draw(x, l, Math.floor(w / 2 - this.font.width(l) / 2), y, 1, true); y += 9; }
    ent.forEach((e, i) => { const col = Math.floor(i / perCol), row = i % perCol, xx = x0 + col * (cw + 1), yy = y + row * 9; x.fillStyle = "rgba(255,255,255,0.13)"; x.fillRect(xx, yy, cw, 8); this.font.draw(x, e.runs, xx + 1, yy, 1, true); x.fillStyle = e.ping < 150 ? "#3f3" : e.ping < 300 ? "#ff3" : "#f33"; x.fillRect(xx + cw - 10, yy + 2, 8, 4); });
    y += perCol * 9 + 2; for (const l of footer) { this.font.draw(x, l, Math.floor(w / 2 - this.font.width(l) / 2), y, 1, true); y += 9; }
  }
}
window.Hud = { HUD, IconRenderer };
})();
