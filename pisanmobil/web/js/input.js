// Pisan Mobil — kontroller: dokunmatik (joystick, bakış, butonlar) + klavye/fare, hedefleme, kazma, sohbet,
// envanter/sandık ekranları (Mojang GUI dokuları), ölüm ve bağlantı ekranları.
"use strict";
(function () {
const $ = (t, cls, html) => { const e = document.createElement(t); if (cls) e.className = cls; if (html !== undefined) e.innerHTML = html; return e; };
const COLORS = FontModColors();
function FontModColors() { return { black: "#000", dark_blue: "#00a", dark_green: "#0a0", dark_aqua: "#0aa", dark_red: "#a00", dark_purple: "#a0a", gold: "#fa0", gray: "#aaa", dark_gray: "#555", blue: "#55f", green: "#5f5", aqua: "#5ff", red: "#f55", light_purple: "#f5f", yellow: "#ff5", white: "#fff" }; }
const esc = s => s.replace(/[&<>]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;" })[c]);
function runsHtml(comp) {
  return Core.textRuns(comp).map(r => { const c = r.c ? (r.c[0] === "#" ? r.c : COLORS[r.c] || "#fff") : "#fff"; let st = "color:" + c; if (r.b) st += ";font-weight:700"; if (r.i) st += ";font-style:italic"; if (r.u || r.s) st += ";text-decoration:" + (r.u ? "underline " : "") + (r.s ? "line-through" : ""); return '<span style="' + st + '">' + esc(r.t).replace(/\n/g, "<br>") + "</span>"; }).join("");
}

const CSS = `
#ctl { position: fixed; inset: 0; pointer-events: none; z-index: 5; font-family: system-ui, sans-serif; }
#ctl .b { position: absolute; pointer-events: auto; width: 62px; height: 62px; border-radius: 14px; background: rgba(20,20,20,.38); border: 2px solid rgba(255,255,255,.35); color: #fff; font: 700 13px system-ui; display: flex; align-items: center; justify-content: center; text-align: center; touch-action: none; }
#ctl .b.on { background: rgba(255,207,58,.45); border-color: #ffcf3a; }
#ctl .b:active { background: rgba(255,255,255,.3); }
#ctl .s { width: 44px; height: 44px; border-radius: 10px; font-size: 18px; }
#joy { position: absolute; left: 4vw; bottom: 6vh; width: 150px; height: 150px; border-radius: 50%; background: rgba(0,0,0,.18); border: 2px solid rgba(255,255,255,.25); pointer-events: auto; touch-action: none; }
#joy i { position: absolute; left: 50%; top: 50%; width: 62px; height: 62px; margin: -31px 0 0 -31px; border-radius: 50%; background: rgba(255,255,255,.35); }
#look { position: absolute; inset: 0; pointer-events: auto; touch-action: none; }
body:not(.ingame) #ctl, body.desk #ctl .touch { display: none; }
#chat { position: fixed; left: 0; right: 0; bottom: 0; top: 0; display: none; flex-direction: column; justify-content: flex-end; z-index: 20; pointer-events: auto; background: linear-gradient(transparent 40%, rgba(0,0,0,.35)); }
#chat.open { display: flex; }
#chatLog { max-height: 55vh; overflow-y: auto; padding: 6px 10px; font: 15px/1.35 system-ui; text-shadow: 1px 1px 0 #000; }
#chatLog div { padding: 1px 4px; background: rgba(0,0,0,.45); word-wrap: break-word; }
#chatRow { display: flex; gap: 6px; padding: 8px; background: rgba(0,0,0,.6); }
#chatIn { flex: 1; font: 16px system-ui; padding: 10px; border: 0; border-radius: 6px; background: rgba(0,0,0,.6); color: #fff; outline: 1px solid #888; }
#chatRow button, .scr button { font: 700 15px system-ui; padding: 10px 16px; border-radius: 6px; border: 2px solid #000; background: #6b6b6b; color: #fff; box-shadow: inset -2px -3px 0 #3c3c3c, inset 2px 2px 0 #a5a5a5; }
.scr { position: fixed; inset: 0; z-index: 30; display: none; flex-direction: column; align-items: center; justify-content: center; gap: 14px; pointer-events: auto; text-align: center; padding: 20px; }
.scr.open { display: flex; }
#death { background: rgba(120,0,0,.45); }
#death h1 { font: 800 40px system-ui; margin: 0; text-shadow: 3px 3px 0 #300; }
#disc { background: #1b1b1b; }
#dlg { position: fixed; inset: 0; z-index: 60; display: none; align-items: center; justify-content: center; background: rgba(10,10,10,.9); pointer-events: auto; padding: 12px; }
#dlg.open { display: flex; }
#dlg .box { width: min(520px, 100%); max-height: 100%; overflow-y: auto; display: flex; flex-direction: column; gap: 10px; align-items: stretch; text-align: center; font: 15px/1.4 system-ui; color: #fff; text-shadow: 1px 1px 0 #000; }
#dlg .ttl { font: 700 19px system-ui; margin-bottom: 4px; }
#dlg label { display: flex; flex-direction: column; gap: 4px; text-align: left; align-self: center; width: min(360px, 100%); }
#dlg input[type=text], #dlg input[type=password], #dlg textarea, #dlg select { font: 16px system-ui; padding: 10px; border: 2px solid #a0a0a0; background: #000; color: #fff; border-radius: 0; outline: none; }
#dlg input:focus { border-color: #fff; }
#dlg .chk { flex-direction: row; align-items: center; gap: 8px; }
#dlg .btns { display: flex; flex-wrap: wrap; gap: 8px; justify-content: center; margin-top: 6px; }
#dlg button { font: 700 15px system-ui; padding: 11px 18px; min-width: 130px; border-radius: 0; border: 2px solid #000; background: #6b6b6b; color: #fff; box-shadow: inset -2px -3px 0 #3c3c3c, inset 2px 2px 0 #a5a5a5; }
#dlg .wait { color: #aaa; }
#disc .why { max-width: 640px; font-size: 16px; line-height: 1.4; }
#invBar { position: fixed; top: 10px; right: 10px; z-index: 25; display: none; gap: 8px; pointer-events: auto; }
#invBar.open { display: flex; }
#invBar button { font: 700 14px system-ui; padding: 10px 14px; border-radius: 6px; border: 2px solid #000; background: #6b6b6b; color: #fff; }
#invBar button.on { background: #b58b1e; }
`;

const DIRS = [[0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0]];

class Controls {
  constructor(app) {
    this.app = app; this.c = app.client;
    this.state = { fwd: 0, strafe: 0, jump: false, jumpPressed: false, sneak: false, sprint: false, using: false };
    this.keys = new Set(); this.joy = { x: 0, y: 0 }; this.sneakToggle = false; this.sprintToggle = false;
    this.thirdPerson = false; this.tabOpen = false; this.chatOpen = false; this.screenOpen = false; this.invOpen = false;
    this.dig = null; this.digHeld = false; this.useHeld = false; this.digDelay = 0; this.useDelay = 0; this.attackHeld = false;
    this.sens = 0.28; this.history = []; this.histIdx = -1; this.shiftClick = false;
    this.desk = !("ontouchstart" in window) || /[?&]desk=1/.test(location.search);
    if (this.desk) document.body.classList.add("desk");
    this.buildDom(); this.bindKeys(); this.bindTouch();
    this.guiTex = new Map();
  }
  // ------------------------------------------------------------------ DOM
  buildDom() {
    const st = $("style"); st.textContent = CSS; document.head.appendChild(st);
    const ui = document.getElementById("ui");
    const ctl = this.ctl = $("div"); ctl.id = "ctl";
    const look = this.lookEl = $("div"); look.id = "look"; ctl.appendChild(look);
    const joy = this.joyEl = $("div", "touch"); joy.id = "joy"; joy.appendChild($("i")); ctl.appendChild(joy);
    const btn = (label, css, cls, down, up) => { const b = $("div", "b touch " + (cls || ""), label); b.style.cssText = css; b.addEventListener("pointerdown", e => { e.preventDefault(); e.stopPropagation(); b.setPointerCapture(e.pointerId); down && down(b); }); const u = e => { e.preventDefault(); up && up(b); }; b.addEventListener("pointerup", u); b.addEventListener("pointercancel", u); ctl.appendChild(b); return b; };
    btn("⤒", "right:4vw;bottom:8vh;width:76px;height:76px;font-size:30px", "", () => { this.state.jump = true; this.state.jumpPressed = true; }, () => { this.state.jump = false; });
    this.sneakBtn = btn("⇩", "right:calc(4vw + 88px);bottom:6vh;font-size:26px", "", b => { this.sneakToggle = !this.sneakToggle; b.classList.toggle("on", this.sneakToggle); });
    this.sprintBtn = btn("»", "right:calc(4vw + 88px);bottom:calc(6vh + 74px);font-size:28px", "", b => { this.sprintToggle = !this.sprintToggle; b.classList.toggle("on", this.sprintToggle); });
    btn("⚔", "right:4vw;bottom:calc(8vh + 90px);font-size:28px", "", () => { this.attackHeld = true; this.attackOnce(); }, () => { this.attackHeld = false; this.stopDig(); });
    btn("✋", "right:calc(4vw + 74px);bottom:calc(8vh + 160px);font-size:24px", "", () => { this.useHeld = true; this.useOnce(); }, () => { this.useHeld = false; this.releaseUse(); });
    btn("💬", "left:10px;top:10px", "s", () => this.openChat(""));
    btn("🎒", "left:60px;top:10px", "s", () => this.toggleInventory());
    btn("👥", "left:110px;top:10px", "s", b => { this.tabOpen = !this.tabOpen; b.classList.toggle("on", this.tabOpen); });
    btn("👁", "left:160px;top:10px", "s", () => { this.thirdPerson = !this.thirdPerson; });
    btn("⇄", "left:210px;top:10px", "s", () => this.c.swapHands());
    btn("⏏", "left:260px;top:10px", "s", () => this.c.dropItem(false));
    ui.appendChild(ctl);
    // sohbet
    const chat = this.chatEl = $("div"); chat.id = "chat";
    chat.innerHTML = '<div id="chatLog"></div><div id="chatRow"><input id="chatIn" maxlength="256" autocomplete="off" autocapitalize="off" spellcheck="false" placeholder="Mesaj veya /komut"><button id="chatSend">Gönder</button><button id="chatClose">✕</button></div>';
    ui.appendChild(chat);
    this.chatLog = chat.querySelector("#chatLog"); this.chatIn = chat.querySelector("#chatIn");
    chat.querySelector("#chatSend").onclick = () => this.sendChat();
    chat.querySelector("#chatClose").onclick = () => this.closeChat();
    chat.addEventListener("pointerdown", e => { if (e.target === chat) this.closeChat(); });
    this.chatIn.addEventListener("keydown", e => {
      e.stopPropagation();
      if (e.key === "Enter") this.sendChat();
      else if (e.key === "Escape") this.closeChat();
      else if (e.key === "ArrowUp" && this.history.length) { this.histIdx = Math.min(this.history.length - 1, this.histIdx + 1); this.chatIn.value = this.history[this.history.length - 1 - this.histIdx]; e.preventDefault(); }
      else if (e.key === "ArrowDown") { this.histIdx = Math.max(-1, this.histIdx - 1); this.chatIn.value = this.histIdx < 0 ? "" : this.history[this.history.length - 1 - this.histIdx]; e.preventDefault(); }
    });
    // ölüm
    const death = this.deathEl = $("div", "scr"); death.id = "death";
    death.innerHTML = '<h1>Öldün!</h1><div class="msg"></div><button>Yeniden Doğ</button>';
    death.querySelector("button").onclick = () => { this.c.respawn(); };
    ui.appendChild(death);
    // sunucu diyalogları (giriş/kayıt vb.)
    const dlg = this.dlgEl = $("div", ""); dlg.id = "dlg"; document.body.appendChild(dlg); // yükleme ekranının (#load) da üstünde
    // bağlantı koptu
    const disc = this.discEl = $("div", "scr"); disc.id = "disc";
    disc.innerHTML = '<h2>Bağlantı kesildi</h2><div class="why"></div><div style="display:flex;gap:10px"><button class="re">Tekrar Bağlan</button><button class="menu">Sunucu Listesi</button></div>';
    disc.querySelector(".re").onclick = () => { disc.classList.remove("open"); if (this.app.last) this.app.play(...this.app.last); };
    disc.querySelector(".menu").onclick = () => { disc.classList.remove("open"); if (window.Menu) Menu.show(); };
    ui.appendChild(disc);
    // envanter çubuğu (ekran açıkken)
    const ib = this.invBar = $("div"); ib.id = "invBar";
    ib.innerHTML = '<button class="sh">⇧ Hızlı taşı</button><button class="cl">✕ Kapat</button>';
    ib.querySelector(".sh").onclick = e => { this.shiftClick = !this.shiftClick; e.target.classList.toggle("on", this.shiftClick); };
    ib.querySelector(".cl").onclick = () => this.closeScreen();
    ui.appendChild(ib);
  }
  // ------------------------------------------------------------------ klavye/fare
  bindKeys() {
    const gl = document.getElementById("gl");
    window.addEventListener("keydown", e => {
      if (this.dlgOpen) { if (e.code === "Escape" && this.dlgEsc) this.dlgEsc(); return; }
      if (this.chatOpen || !this.c.loaded) return;
      const k = e.code; if (k === "Tab" || k === "Space" || k === "F5") e.preventDefault();
      if (this.screenOpen) { if (k === "Escape" || k === "KeyE") this.closeScreen(); else if (/^Digit[1-9]$/.test(k) && this.hover !== undefined && this.hover >= 0) this.c.click(this.screenId(), this.hover, +k.slice(5) - 1, 2); else if (k === "KeyQ" && this.hover >= 0) this.c.click(this.screenId(), this.hover, e.ctrlKey ? 1 : 0, 4); return; }
      if (e.repeat && k !== "KeyW") return;
      this.keys.add(k);
      if (k === "Space") this.state.jumpPressed = true;
      if (/^Digit[1-9]$/.test(k)) this.c.setHeld(+k.slice(5) - 1);
      else if (k === "KeyT" || k === "Enter") { e.preventDefault(); this.openChat(""); }
      else if (k === "Slash") { e.preventDefault(); this.openChat("/"); }
      else if (k === "KeyE") this.toggleInventory();
      else if (k === "KeyQ") this.c.dropItem(e.ctrlKey);
      else if (k === "KeyF") this.c.swapHands();
      else if (k === "F5") this.thirdPerson = !this.thirdPerson;
      else if (k === "Tab") this.tabOpen = true;
    });
    window.addEventListener("keyup", e => { this.keys.delete(e.code); if (e.code === "Tab") this.tabOpen = false; });
    window.addEventListener("blur", () => this.keys.clear());
    gl.addEventListener("mousedown", e => {
      if (!this.c.loaded) return;
      if (document.pointerLockElement !== gl) { gl.requestPointerLock && gl.requestPointerLock(); return; }
      if (e.button === 0) { this.attackHeld = true; this.attackOnce(); } else if (e.button === 2) { this.useHeld = true; this.useOnce(); }
    });
    window.addEventListener("mouseup", e => { if (e.button === 0) { this.attackHeld = false; this.stopDig(); } else if (e.button === 2) { this.useHeld = false; this.releaseUse(); } });
    gl.addEventListener("contextmenu", e => e.preventDefault());
    document.addEventListener("mousemove", e => { if (document.pointerLockElement === gl && !this.screenOpen) this.look(e.movementX * 0.6, e.movementY * 0.6); });
    window.addEventListener("wheel", e => { if (!this.c.loaded || this.screenOpen || this.chatOpen) return; this.c.setHeld(((this.c.held + Math.sign(e.deltaY)) % 9 + 9) % 9); }, { passive: true });
    // ekran (envanter) tıklamaları: hud tuvali olayları almaz, look katmanı/gl alır
    const scrDown = e => { if (!this.screenOpen) return false; e.preventDefault(); this.screenPointer(e, true); return true; };
    gl.addEventListener("pointerdown", scrDown);
    document.addEventListener("pointermove", e => { if (this.screenOpen) this.screenPointer(e, false); });
    document.addEventListener("pointerup", e => { if (this.screenOpen) this.screenUp(e); });
  }
  look(dx, dy) {
    const p = this.c.p;
    p.yaw = (p.yaw + dx * this.sens) % 360; p.pitch = Math.max(-90, Math.min(90, p.pitch + dy * this.sens));
  }
  // ------------------------------------------------------------------ dokunmatik
  bindTouch() {
    // joystick
    let jid = null, jx = 0, jy = 0; const knob = this.joyEl.firstChild;
    const jmove = e => { const r = this.joyEl.getBoundingClientRect(), R = r.width / 2; let dx = e.clientX - (r.left + R), dy = e.clientY - (r.top + R); const l = Math.hypot(dx, dy); if (l > R) { dx *= R / l; dy *= R / l; } knob.style.transform = `translate(${dx}px,${dy}px)`; this.joy.x = dx / R; this.joy.y = dy / R; };
    this.joyEl.addEventListener("pointerdown", e => { e.preventDefault(); jid = e.pointerId; this.joyEl.setPointerCapture(jid); jmove(e); });
    this.joyEl.addEventListener("pointermove", e => { if (e.pointerId === jid) jmove(e); });
    const jend = e => { if (e.pointerId !== jid) return; jid = null; this.joy.x = this.joy.y = 0; knob.style.transform = ""; };
    this.joyEl.addEventListener("pointerup", jend); this.joyEl.addEventListener("pointercancel", jend);
    // bakış + dokun (kullan/vur) + basılı tut (kaz)
    const touches = new Map();
    this.lookEl.addEventListener("pointerdown", e => {
      if (this.screenOpen) { this.screenPointer(e, true); return; }
      if (this.desk && e.pointerType === "mouse") { document.getElementById("gl").dispatchEvent(new MouseEvent("mousedown", { button: e.button })); return; }
      e.preventDefault(); this.lookEl.setPointerCapture(e.pointerId);
      // hotbar dokunuşu
      const slot = this.hotbarAt(e.clientX, e.clientY); if (slot >= 0) { this.c.setHeld(slot); touches.set(e.pointerId, { hotbar: true, t0: performance.now(), slot }); return; }
      touches.set(e.pointerId, { x: e.clientX, y: e.clientY, lx: e.clientX, ly: e.clientY, t0: performance.now(), moved: 0, digging: false });
    });
    this.lookEl.addEventListener("pointermove", e => {
      if (this.screenOpen) { this.screenPointer(e, false); return; }
      const t = touches.get(e.pointerId); if (!t || t.hotbar) return;
      const dx = e.clientX - t.lx, dy = e.clientY - t.ly; t.lx = e.clientX; t.ly = e.clientY; t.moved += Math.abs(dx) + Math.abs(dy);
      this.look(dx * 1.1, dy * 1.1);
    });
    const end = e => {
      if (this.screenOpen) { this.screenUp(e); return; }
      const t = touches.get(e.pointerId); if (!t) return; touches.delete(e.pointerId);
      if (t.hotbar) { if (performance.now() - t.t0 > 600) this.c.dropItem(false); return; }
      if (t.digging) { this.attackHeld = false; this.stopDig(); return; }
      if (performance.now() - t.t0 < 300 && t.moved < 14) { // kısa dokunuş: varlığa vur, yoksa kullan/koy
        const hit = this.target(); if (hit && hit.entity) this.attackOnce(); else { this.useOnce(); this.releaseUse(); }
      }
    };
    this.lookEl.addEventListener("pointerup", end); this.lookEl.addEventListener("pointercancel", end);
    this.touchCheck = () => { for (const t of touches.values()) if (!t.hotbar && !t.digging && t.moved < 14 && performance.now() - t.t0 > 300) { t.digging = true; this.attackHeld = true; this.attackOnce(); } };
  }
  hotbarAt(cx, cy) {
    const h = this.app.hud; if (!h || !h.hotbarRect) return -1;
    const dpr = Math.min(window.devicePixelRatio || 1, 2), s = h.gs, gx = cx * dpr / s, gy = cy * dpr / s, [x, y, w, hh] = h.hotbarRect;
    if (gx < x || gx > x + w || gy < y - 4 || gy > y + hh) return -1;
    return Math.max(0, Math.min(8, Math.floor((gx - x - 1) / 20)));
  }
  // ------------------------------------------------------------------ tick
  tick() {
    const s = this.state, k = this.keys;
    if (this.touchCheck) this.touchCheck();
    let fwd = (k.has("KeyW") ? 1 : 0) - (k.has("KeyS") ? 1 : 0), strafe = (k.has("KeyA") ? 1 : 0) - (k.has("KeyD") ? 1 : 0);
    const jl = Math.hypot(this.joy.x, this.joy.y);
    if (jl > 0.15) { fwd = -this.joy.y; strafe = -this.joy.x; const m = Math.min(1, (jl - 0.15) / 0.7); const l = Math.hypot(fwd, strafe) || 1; fwd = fwd / l * m; strafe = strafe / l * m; }
    if (this.chatOpen || this.screenOpen) { fwd = 0; strafe = 0; }
    s.fwd = fwd; s.strafe = strafe;
    if (!this.desk) s.jump = s.jump && !this.chatOpen; else s.jump = k.has("Space") && !this.chatOpen && !this.screenOpen;
    s.sneak = k.has("ShiftLeft") || k.has("ShiftRight") || this.sneakToggle;
    s.sprint = k.has("ControlLeft") || this.sprintToggle || jl > 0.95 && fwd > 0.85;
    s.using = !!this.usingItem;
    // kazma / sürekli vurma
    if (this.digDelay > 0) this.digDelay--;
    if (this.useDelay > 0) this.useDelay--;
    if (this.attackHeld) this.continueDig();
    if (this.useHeld && this.useDelay === 0 && !this.usingItem) this.useOnce();
    queueMicrotask(() => { s.jumpPressed = false; });
  }
  // ------------------------------------------------------------------ hedefleme
  eye() { const cam = this.app.camera(1); const p = this.c.p, d = Math.PI / 180; return { x: p.x, y: p.y + (this.app.phys ? this.app.phys.eyeHeight() : 1.62), z: p.z, dx: -Math.sin(p.yaw * d) * Math.cos(p.pitch * d), dy: -Math.sin(p.pitch * d), dz: Math.cos(p.yaw * d) * Math.cos(p.pitch * d), cam }; }
  attr(n, d) { return this.app.phys ? this.app.phys.attr(n, d) : d; }
  target() {
    const e = this.eye(), br = this.attr("block_interaction_range", 4.5), er = this.attr("entity_interaction_range", 3);
    const b = this.app.world.raycast(e.x, e.y, e.z, e.dx, e.dy, e.dz, br);
    let best = null, bt = b ? Math.min(b.t, er) : er;
    for (const en of this.c.entities.values()) {
      if (en.id === this.c.p.id || ["item", "experience_orb", "arrow", "text_display", "item_display", "block_display", "marker", "area_effect_cloud"].includes(en.type)) continue;
      if (en.type === "armor_stand" && en.meta[15] & 16) continue; // marker armor stand
      const w = (en.type === "interaction" ? (en.meta[8] ?? 1) : en.w) / 2, h = en.type === "interaction" ? (en.meta[9] ?? 1) : en.h;
      const lo = [en.x - w, en.y, en.z - w], hi = [en.x + w, en.y + h, en.z + w], o = [e.x, e.y, e.z], d = [e.dx, e.dy, e.dz];
      let t0 = 0, t1 = bt, ok = true;
      for (let a = 0; a < 3 && ok; a++) { if (Math.abs(d[a]) < 1e-9) { if (o[a] < lo[a] || o[a] > hi[a]) ok = false; continue; } let ta = (lo[a] - o[a]) / d[a], tb = (hi[a] - o[a]) / d[a]; if (ta > tb) [ta, tb] = [tb, ta]; t0 = Math.max(t0, ta); t1 = Math.min(t1, tb); if (t0 > t1) ok = false; }
      if (ok && t0 <= bt) { bt = t0; best = { entity: en, t: t0, loc: [e.x + e.dx * t0 - en.x, e.y + e.dy * t0 - en.y, e.z + e.dz * t0 - en.z] }; }
    }
    if (best) return best;
    return b;
  }
  // ------------------------------------------------------------------ eylemler
  attackOnce() {
    if (this.screenOpen || this.chatOpen || !this.c.loaded) return;
    const hit = this.target();
    if (hit && hit.entity) { this.c.attack(hit.entity.id); this.c.punch(); this.swing(); return; }
    if (hit) { this.startDig(hit); return; }
    this.c.punch(); this.swing();
  }
  swing() { this.app.swingAt = performance.now(); }
  held() { return this.c.inv[36 + this.c.held]; }
  breakSpeed(state) {
    const reg = this.app.reg, bi = reg.blockOf[state], name = reg.blocks[bi][0], [hard, needTool] = reg.d.hardness[bi] || [1, 0];
    if (hard < 0) return 0;
    const it = this.held(), tool = it ? (it.comp && it.comp.tool) || reg.d.tools[it.name] : null;
    let speed = 1, correct = !needTool;
    if (tool) {
      const tags = (this.c.tags && this.c.tags.block) || {};
      const has = b => typeof b === "string" ? (b[0] === "#" ? (tags[b.slice(1)] || []).includes(bi) : b === name) : Array.isArray(b) ? b.some(x => x.replace("minecraft:", "") === name) : false;
      speed = tool.d ?? tool.default_mining_speed ?? 1;
      let sp = null, cf = null;
      for (const r of tool.r || tool.rules || []) { const m = has(r.b ?? r.blocks); if (!m) continue; if (sp === null && (r.s ?? r.speed) !== undefined) sp = r.s ?? r.speed; if (cf === null && (r.c ?? r.correct_for_drops) !== undefined) cf = !!(r.c ?? r.correct_for_drops); }
      if (sp !== null) speed = sp; if (cf !== null && needTool) correct = cf;
    }
    if (speed > 1) speed += this.attr("mining_efficiency", 0);
    const fx = n => { const id = reg.d.mobEffects.indexOf(n); return id >= 0 ? this.c.p.effects.get(id) : null; };
    const haste = fx("haste"), cond = fx("conduit_power"); const hl = Math.max(haste ? haste.amp + 1 : 0, cond ? cond.amp + 1 : 0);
    if (hl) speed *= 1 + hl * 0.2;
    const fat = fx("mining_fatigue"); if (fat) speed *= [0.3, 0.09, 0.0027, 8.1e-4][Math.min(fat.amp, 3)];
    speed *= this.attr("block_break_speed", 1);
    const ph = this.app.phys;
    if (ph && ph.inWater) speed *= this.attr("submerged_mining_speed", 0.2);
    if (ph && !ph.onGround && !this.c.p.flying) speed /= 5;
    return speed / hard / (correct ? 30 : 100);
  }
  startDig(hit) {
    if (this.digDelay > 0) return;
    const p = this.c.p;
    if (p.gameMode === 3) return;
    if (p.gameMode === 2) { this.c.punch(); this.swing(); return; } // macera: kırma yok (sunucu yine de reddeder)
    this.c.digging(0, hit.x, hit.y, hit.z, hit.face); this.c.punch(); this.swing();
    if (p.gameMode === 1) { this.digDelay = 5; this.app.world.set(hit.x, hit.y, hit.z, 0); this.app.world.changed(hit.x >> 4, hit.z >> 4, true, (hit.y - this.app.world.minY) >> 4); return; }
    const sp = this.breakSpeed(hit.state);
    if (sp >= 1) { this.predictBreak(hit); this.digDelay = 5; return; }
    this.dig = { x: hit.x, y: hit.y, z: hit.z, face: hit.face, state: hit.state, prog: sp, speed: sp };
    this.app.digProgress = this.dig;
  }
  predictBreak(h) { const W = this.app.world; if (this.app.sound) this.app.sound.block("break", W.get(h.x, h.y, h.z), h.x, h.y, h.z); W.set(h.x, h.y, h.z, 0); W.changed(h.x >> 4, h.z >> 4, true, (h.y - W.minY) >> 4); }
  continueDig() {
    const hit = this.target();
    if (!this.dig) { if (hit && !hit.entity && this.digDelay === 0) this.startDig(hit); return; }
    const d = this.dig;
    if (!hit || hit.entity || hit.x !== d.x || hit.y !== d.y || hit.z !== d.z) { this.stopDig(); if (hit && !hit.entity) this.startDig(hit); return; }
    d.speed = this.breakSpeed(hit.state); d.prog += d.speed; this.c.punch(); this.swing();
    if (this.app.sound && (d.ticks = (d.ticks || 0) + 1) % 4 === 0) this.app.sound.block("hit", hit.state, d.x, d.y, d.z);
    if (d.prog >= 1) { this.c.digging(2, d.x, d.y, d.z, d.face); this.predictBreak(d); this.dig = null; this.app.digProgress = null; this.digDelay = 5; }
  }
  stopDig() { if (this.dig) { this.c.digging(1, this.dig.x, this.dig.y, this.dig.z, this.dig.face); this.dig = null; this.app.digProgress = null; } }
  useOnce() {
    if (this.screenOpen || this.chatOpen || !this.c.loaded || this.useDelay > 0) return;
    this.useDelay = 4;
    const hit = this.target(), sneak = this.state.sneak;
    if (hit && hit.entity) { this.c.interact(hit.entity.id, 0, hit.loc, sneak); this.c.punch(); this.swing(); return; }
    if (hit) {
      const cx = hit.px - hit.x, cy = hit.py - hit.y, cz = hit.pz - hit.z;
      this.c.useItemOn(0, hit.x, hit.y, hit.z, hit.face, cx, cy, cz); this.c.punch(); this.swing();
      this.placeSound(hit, sneak);
      return;
    }
    this.c.useItem(0);
    const it = this.held(); if (it && it.comp && (it.comp.consumable || it.comp.food) || it && /bow|crossbow|trident|shield|spyglass|goat_horn/.test(it.name)) this.usingItem = true;
  }
  // Yerleştirme sesi istemcide çalınır (sunucu yerleştirene göndermez); etkileşimli bloğa tıklamada çalmaz
  placeSound(hit, sneak) {
    const S = this.app.sound, it = this.held(), R = this.app.reg; if (!S || !it) return;
    const bi = R.byName[it.name]; if (bi === undefined) return;
    const tn = R.name(hit.state);
    if (!sneak && /chest|barrel|door|gate|button|lever|table|furnace|smoker|anvil|shulker|bed$|hopper|dispenser|dropper|brewing|beacon|enchant|loom|grindstone|stonecutter|cartography|smithing|repeater|comparator|note_block|jukebox|lectern|sign|crafter|bell|cake|campfire|composter|cauldron|respawn|daylight/.test(tn)) return;
    const D = [[0, -1, 0], [0, 1, 0], [0, 0, -1], [0, 0, 1], [-1, 0, 0], [1, 0, 0]][hit.face] || [0, 0, 0];
    S.block("place", R.blocks[bi][1] + R.blocks[bi][4], hit.x + D[0], hit.y + D[1], hit.z + D[2]);
  }
  releaseUse() { if (this.usingItem) { this.c.releaseUse(); this.usingItem = false; } }
  // ------------------------------------------------------------------ sohbet
  openChat(prefix) {
    if (!this.c.loaded) return;
    this.chatOpen = true; this.chatEl.classList.add("open"); this.chatIn.value = prefix || ""; this.histIdx = -1;
    if (document.pointerLockElement) document.exitPointerLock();
    this.renderChat(); setTimeout(() => this.chatIn.focus(), 30);
  }
  closeChat() { this.chatOpen = false; this.chatEl.classList.remove("open"); this.chatIn.blur(); }
  sendChat() {
    const t = this.chatIn.value.trim(); if (t) { this.c.chat(t); this.history.push(t); if (this.history.length > 50) this.history.shift(); }
    this.closeChat();
  }
  renderChat() {
    const h = this.app.hud; if (!h) return;
    this.chatLog.innerHTML = h.chat.slice(-100).map(m => "<div>" + runsHtml(m.t) + "</div>").join("");
    this.chatLog.scrollTop = 1e9;
  }
  onChat() { if (this.chatOpen) this.renderChat(); }
  // ------------------------------------------------------------------ ölüm / bağlantı
  showDeath(msg) { this.deathEl.querySelector(".msg").innerHTML = msg ? runsHtml(msg) : ""; this.deathEl.classList.add("open"); this.stopDig(); if (document.pointerLockElement) document.exitPointerLock(); }
  hideDeath() { this.deathEl.classList.remove("open"); }
  // ------------------------------------------------------------------ diyaloglar (vanilla Dialog: notice / confirmation / multi_action …)
  showDialog(d) {
    if (!d || typeof d !== "object") return;
    const el = this.dlgEl, c = this.c, ty = String(d.type || "").replace("minecraft:", ""), T = x => x == null ? "" : runsHtml(x);
    const list = x => x == null ? [] : Array.isArray(x) ? x : [x];
    this.dlgOpen = true; this.closeChat(); if (document.pointerLockElement) document.exitPointerLock();
    el.innerHTML = ""; const box = $("div", "box"); el.appendChild(box);
    const ttl = $("div", "ttl"); ttl.innerHTML = T(d.title); box.appendChild(ttl);
    for (const b of list(d.body)) {
      const bt = String(b.type || "plain_message").replace("minecraft:", "");
      if (bt === "plain_message") { const m = $("div", ""); m.innerHTML = T(b.contents); box.appendChild(m); }
      else if (bt === "item" && b.description) { const m = $("div", ""); m.innerHTML = T(b.description.contents || b.description); box.appendChild(m); }
    }
    const vals = {};
    for (const inp of list(d.inputs)) {
      const it = String(inp.type || "").replace("minecraft:", ""), key = inp.key, lab = $("label", "");
      if (it === "text") {
        const secret = /pw|pass|sifre|şifre/i.test(key + " " + Core.plain(inp.label || ""));
        const f = inp.multiline ? document.createElement("textarea") : document.createElement("input");
        if (!inp.multiline) f.type = secret ? "password" : "text";
        f.maxLength = +inp.max_length || 32; f.value = inp.initial || ""; f.autocomplete = "off"; f.autocapitalize = "off"; f.spellcheck = false;
        if (inp.label_visible !== 0 && inp.label_visible !== false) { const sp = $("span", ""); sp.innerHTML = T(inp.label); lab.appendChild(sp); }
        lab.appendChild(f); vals[key] = () => f.value;
        f.addEventListener("keydown", e => { if (e.key === "Enter" && !inp.multiline) { e.preventDefault(); const nx = [...box.querySelectorAll("input,textarea")]; const i = nx.indexOf(f); if (i >= 0 && i < nx.length - 1) nx[i + 1].focus(); else if (this.dlgDefault) this.dlgDefault(); } });
      } else if (it === "boolean") {
        lab.className = "chk"; const f = document.createElement("input"); f.type = "checkbox"; f.checked = !!inp.initial;
        const sp = $("span", ""); sp.innerHTML = T(inp.label); lab.append(f, sp);
        vals[key] = () => f.checked;
      } else if (it === "single_option") {
        const sp = $("span", ""); sp.innerHTML = T(inp.label); const f = document.createElement("select");
        for (const o of list(inp.options)) { const op = document.createElement("option"); const id = typeof o === "string" ? o : o.id; op.value = id; op.textContent = typeof o === "string" ? o : Core.plain(o.display || id); if (o.initial) op.selected = true; f.appendChild(op); }
        lab.append(sp, f); vals[key] = () => f.value;
      } else if (it === "number_range") {
        const sp = $("span", ""), f = document.createElement("input"); f.type = "range"; f.min = inp.start; f.max = inp.end; f.step = inp.step || "any"; f.value = inp.initial ?? inp.start;
        const upd = () => { sp.textContent = Core.plain(inp.label || "") + ": " + f.value; }; f.oninput = upd; upd(); lab.append(sp, f);
        vals[key] = () => +f.value;
      } else continue;
      box.appendChild(lab);
    }
    const read = () => { const o = {}; for (const k in vals) o[k] = vals[k](); return o; };
    const after = String(d.after_action || "close").replace("minecraft:", "");
    const run = btn => {
      const a = btn && btn.action;
      if (a) {
        const at = String(a.type || "").replace("minecraft:", "");
        if (at === "dynamic/custom") c.clickAction(a.id, Object.assign({}, a.additions || {}, read()));
        else if (at === "custom") c.clickAction(a.id, a.payload && typeof a.payload === "object" ? a.payload : null);
        else if (at === "dynamic/run_command") { const v = read(); c.chat("/" + String(a.template || "").replace(/\$\((\w+)\)/g, (m, k) => v[k] ?? "").replace(/^\//, "")); }
        else if (at === "run_command") c.chat("/" + String(a.command || "").replace(/^\//, ""));
        else if (at === "suggest_command") { this.hideDialog(); this.openChat(a.command || ""); return; }
        else if (at === "open_url") { try { window.open(a.url, "_blank"); } catch (e) { } }
        else if (at === "copy_to_clipboard") { try { navigator.clipboard.writeText(a.value); } catch (e) { } }
        else if (at === "show_dialog") { this.showDialog(a.dialog); return; }
      }
      if (after === "wait_for_response") { box.querySelectorAll("button,input,select,textarea").forEach(x => x.disabled = true); const w = $("div", "wait"); w.textContent = "Sunucunun yanıtı bekleniyor…"; box.appendChild(w); }
      else if (after === "close") this.hideDialog();
    };
    const btns = $("div", "btns"); box.appendChild(btns);
    const mk = (b, def) => { if (!b) return; const e = $("button", ""); e.innerHTML = T(b.label) || "Tamam"; if (b.tooltip) e.title = Core.plain(b.tooltip); e.onclick = () => run(b); btns.appendChild(e); return e; };
    let exit = null;
    if (ty === "confirmation") { mk(d.yes); mk(d.no); exit = d.no; this.dlgDefault = () => run(d.yes); }
    else if (ty === "notice") { const a = d.action || { label: { translate: "gui.ok" } }; mk(a); exit = a; this.dlgDefault = () => run(a); }
    else if (ty === "multi_action") { for (const a of list(d.actions)) mk(a); if (d.exit_action) mk(d.exit_action); exit = d.exit_action; this.dlgDefault = null; }
    else { if (d.exit_action) mk(d.exit_action); else mk({ label: { translate: "gui.back" } }); exit = d.exit_action; this.dlgDefault = null; }
    this.dlgEsc = d.can_close_with_escape === 0 || d.can_close_with_escape === false ? null : () => { if (exit && exit.action) run(exit); else this.hideDialog(); };
    el.classList.add("open");
    const first = box.querySelector("input,textarea"); if (first) setTimeout(() => first.focus(), 50);
  }
  hideDialog() { this.dlgOpen = false; this.dlgEl.classList.remove("open"); this.dlgEl.innerHTML = ""; }
  showDisconnected(t) { this.hideDialog(); this.hideDeath(); this.closeChat(); this.screenOpen = false; this.invBar.classList.remove("open"); this.discEl.querySelector(".why").innerHTML = typeof t === "string" ? esc(t) : runsHtml(t); this.discEl.classList.add("open"); if (document.pointerLockElement) document.exitPointerLock(); }
  // ------------------------------------------------------------------ envanter / ekranlar
  toggleInventory() { if (this.screenOpen) this.closeScreen(); else { this.invOpen = true; this.openScreenUi(); } }
  onScreen(s) { if (s) { this.invOpen = false; this.openScreenUi(); } else { this.screenOpen = false; this.invOpen = false; this.invBar.classList.remove("open"); this.cursorPos = null; } }
  onInventory() { }
  openScreenUi() { this.screenOpen = true; this.invBar.classList.add("open"); this.stopDig(); this.attackHeld = false; this.useHeld = false; if (document.pointerLockElement) document.exitPointerLock(); }
  closeScreen() {
    if (this.c.screen) this.c.closeScreen(); else if (this.invOpen) this.c.send(Proto.SB.container_close, w => w.vi(0));
    this.screenOpen = false; this.invOpen = false; this.invBar.classList.remove("open"); this.cursorPos = null;
  }
  screenId() { return this.c.screen ? this.c.screen.id : 0; }
  gui(path) {
    let t = this.guiTex.get(path); if (t !== undefined) return t; this.guiTex.set(path, null);
    this.app.r.image("assets/minecraft/textures/gui/container/" + path + ".png").then(img => { if (!img) return; const c = new OffscreenCanvas(img.width, img.height); c.getContext("2d").putImageData(img, 0, 0); this.guiTex.set(path, c); });
    return null;
  }
  // ekran yerleşimi: {tex, tw, th, w, h, slots:[[x,y]...], title:[x,y], invTitle:[x,y]}
  layout() {
    const s = this.c.screen;
    const inv = (x0, y0, base) => { const a = []; for (let r = 0; r < 3; r++) for (let c = 0; c < 9; c++) a[base + r * 9 + c] = [x0 + c * 18, y0 + r * 18]; for (let c = 0; c < 9; c++) a[base + 27 + c] = [x0 + c * 18, y0 + 58]; return a; };
    if (!s) {
      const sl = inv(8, 84, 9); sl[0] = [154, 28]; sl[1] = [98, 18]; sl[2] = [116, 18]; sl[3] = [98, 36]; sl[4] = [116, 36];
      for (let i = 0; i < 4; i++) sl[5 + i] = [8, 8 + i * 18]; sl[45] = [77, 62];
      return { draw: x => { const t = this.gui("inventory"); if (t) x.drawImage(t, 0, 0, 176, 166, 0, 0, 176, 166); }, w: 176, h: 166, slots: sl, items: i => this.c.inv[i], title: null, portrait: [26, 8, 49, 70] };
    }
    const items = i => s.slots ? s.slots[i] : null;
    const m = /^generic_9x(\d)$/.exec(s.type || "");
    if (m || s.type === "shulker_box") {
      const rows = m ? +m[1] : 3, sl = []; for (let r = 0; r < rows; r++) for (let c = 0; c < 9; c++) sl.push([8 + c * 18, 18 + r * 18]);
      const n = rows * 9, iv = inv(8, rows * 18 + 31, n);
      for (let i = n; i < n + 36; i++) sl[i] = iv[i];
      const tex = s.type === "shulker_box" ? "shulker_box" : "generic_54";
      return { draw: x => { const t = this.gui(tex); if (!t) return; if (tex === "generic_54") { x.drawImage(t, 0, 0, 176, rows * 18 + 17, 0, 0, 176, rows * 18 + 17); x.drawImage(t, 0, 126, 176, 96, 0, rows * 18 + 17, 176, 96); } else x.drawImage(t, 0, 0, 176, 166, 0, 0, 176, 166); }, w: 176, h: rows * 18 + 113, slots: sl, items, title: [8, 6], invTitle: [8, rows * 18 + 20] };
    }
    if (s.type === "generic_3x3" || s.type === "crafter_3x3") {
      const sl = []; for (let r = 0; r < 3; r++) for (let c = 0; c < 3; c++) sl.push([62 + c * 18, 17 + r * 18]); const iv = inv(8, 84, 9); for (let i = 9; i < 45; i++) sl[i] = iv[i];
      return { draw: x => { const t = this.gui("dispenser"); if (t) x.drawImage(t, 0, 0, 176, 166, 0, 0, 176, 166); }, w: 176, h: 166, slots: sl, items, title: [8, 6], invTitle: [8, 72] };
    }
    if (s.type === "hopper") {
      const sl = []; for (let c = 0; c < 5; c++) sl.push([44 + c * 18, 20]); const iv = inv(8, 51, 5); for (let i = 5; i < 41; i++) sl[i] = iv[i];
      return { draw: x => { const t = this.gui("hopper"); if (t) x.drawImage(t, 0, 0, 176, 133, 0, 0, 176, 133); }, w: 176, h: 133, slots: sl, items, title: [8, 6], invTitle: [8, 39] };
    }
    // bilinmeyen tür: düz ızgara (kutu + slot çerçeveleri)
    const n = s.slots ? Math.max(0, s.slots.length - 36) : 0, rows = Math.ceil(n / 9), sl = [];
    for (let i = 0; i < n; i++) sl.push([8 + (i % 9) * 18, 18 + Math.floor(i / 9) * 18]);
    const iv = inv(8, rows * 18 + 31, n); for (let i = n; i < n + 36; i++) sl[i] = iv[i];
    return { draw: x => { x.fillStyle = "#c6c6c6"; x.fillRect(0, 0, 176, rows * 18 + 113); x.fillStyle = "#8b8b8b"; for (const p of sl) if (p) x.fillRect(p[0] - 1, p[1] - 1, 18, 18); }, w: 176, h: rows * 18 + 113, slots: sl, items, title: [8, 6], invTitle: [8, rows * 18 + 20] };
  }
  drawScreen(x, w, h) {
    if (!this.screenOpen) return;
    const L = this.layout(), hud = this.app.hud; this.L = L;
    x.fillStyle = "rgba(16,16,16,0.75)"; x.fillRect(0, 0, w, h);
    const x0 = Math.floor(w / 2 - L.w / 2), y0 = Math.max(0, Math.floor(h / 2 - L.h / 2)); this.L.x0 = x0; this.L.y0 = y0;
    x.save(); x.translate(x0, y0); L.draw(x);
    if (L.portrait) { // oyuncu modeli GL tuvalinde çizilir: kutuyu bu katmanda saydam bırak
      const [bx, by, bw, bh] = L.portrait, s = hud.gs, cw = x.canvas.width, chh = x.canvas.height, cp = this.cursorPos || [x0 + 51, y0 + 25];
      x.clearRect(bx, by, bw, bh);
      this.app.portrait = { fx: (x0 + bx) * s / cw, fy: (y0 + by) * s / chh, fw: bw * s / cw, fh: bh * s / chh, bw, bh, mx: x0 + bx + bw / 2 - cp[0], my: y0 + by + bh / 2 - 25 - cp[1] };
    }
    if (L.title && this.c.screen) hud.font.draw(x, Core.textRuns(this.c.screen.title), L.title[0], L.title[1], 1, false, 1, 0x404040);
    if (L.invTitle) hud.font.draw(x, Core.textRuns({ translate: "container.inventory" }), L.invTitle[0], L.invTitle[1], 1, false, 1, 0x404040);
    L.slots.forEach((p, i) => { if (!p) return; const it = L.items(i); if (it) hud.drawItem(it, p[0], p[1]); if (i === this.hover) { x.fillStyle = "rgba(255,255,255,0.5)"; x.fillRect(p[0], p[1], 16, 16); } });
    x.restore();
    // imleçteki eşya
    if (this.c.cursor && this.cursorPos) hud.drawItem(this.c.cursor, this.cursorPos[0] - 8, this.cursorPos[1] - 8);
    // üzerine gelinen eşyanın adı
    const hi = this.hover >= 0 ? L.items(this.hover) : null;
    if (hi && !this.c.cursor && this.cursorPos) { const runs = Core.textRuns(Items.displayName ? Items.displayName(hi) : hi.name); const tw = hud.font.width(runs); const tx = Math.min(w - tw - 6, this.cursorPos[0] + 10), ty = Math.max(4, this.cursorPos[1] - 16); x.fillStyle = "rgba(16,0,16,0.94)"; x.fillRect(tx - 3, ty - 3, tw + 6, 14); x.strokeStyle = "#2a0b5e"; x.strokeRect(tx - 2.5, ty - 2.5, tw + 5, 13); hud.font.draw(x, runs, tx, ty, 1, true); }
  }
  guiPos(e) { const h = this.app.hud, dpr = Math.min(window.devicePixelRatio || 1, 2); return [e.clientX * dpr / h.gs, e.clientY * dpr / h.gs]; }
  slotAt(gx, gy) {
    const L = this.L; if (!L) return -2;
    const lx = gx - L.x0, ly = gy - L.y0;
    for (let i = 0; i < L.slots.length; i++) { const p = L.slots[i]; if (p && lx >= p[0] - 1 && lx < p[0] + 17 && ly >= p[1] - 1 && ly < p[1] + 17) return i; }
    return lx >= 0 && ly >= 0 && lx < L.w && ly < L.h ? -1 : -999;
  }
  screenPointer(e, down) {
    const [gx, gy] = this.guiPos(e); this.cursorPos = [gx, gy]; this.hover = this.slotAt(gx, gy);
    if (down) { this.pdown = { t: performance.now(), slot: this.hover, btn: e.button === 2 ? 1 : 0 }; e.preventDefault && e.preventDefault(); }
  }
  screenUp(e) {
    const d = this.pdown; this.pdown = null; if (!d) return;
    const slot = d.slot; if (slot === -2) return;
    const long = performance.now() - d.t > 450, btn = d.btn || (long ? 1 : 0);
    if (slot === -999) { if (this.c.cursor) this.c.click(this.screenId(), -999, btn, 0); else if (!this.desk) this.closeScreen(); return; }
    if (slot < 0) return;
    if (this.app.sound) this.app.sound.play("ui.button.click", null, null, null, 0.25, 1, "ui");
    if (this.shiftClick) this.c.click(this.screenId(), slot, 0, 1);
    else this.c.click(this.screenId(), slot, btn, 0);
    if (!this.desk) this.hover = -1;
  }
}
window.Input = { Controls, runsHtml };
})();
