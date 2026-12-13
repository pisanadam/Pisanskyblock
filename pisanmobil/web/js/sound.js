// Pisan Mobil — ses: Mojang sounds.json + .ogg (köprü /mc/asset, sunucu paketleri öncelikli), WebAudio ile 3B konumlu çalma.
// Vanilla kuralları: menzil = 16 × max(ses, 1) blok, doğrusal azalma; perde 0.5–2; olay seçimi ağırlıklı rastgele.
"use strict";
(function () {
const CATS = ["master", "music", "record", "weather", "block", "hostile", "neutral", "player", "ambient", "voice", "ui"];

class Sound {
  constructor(app) {
    this.app = app; this.ctx = null; this.defs = null; this.bufs = new Map(); this.live = 0;
    this.volume = +(localStorage.getItem("pisanmobil.ses") || 1);
    this.packVer = -1;
    const unlock = () => { this.init(); if (this.ctx && this.ctx.state === "suspended") this.ctx.resume(); };
    ["pointerdown", "touchstart", "keydown"].forEach(e => window.addEventListener(e, unlock, { passive: true }));
  }
  init() {
    if (this.ctx) return;
    try { const AC = window.AudioContext || window.webkitAudioContext; this.ctx = new AC(); } catch (e) { return; }
    this.out = this.ctx.createGain(); this.out.gain.value = this.volume; this.out.connect(this.ctx.destination);
    this.load();
  }
  setVolume(v) { this.volume = v; try { localStorage.setItem("pisanmobil.ses", v); } catch (e) { } if (this.out) this.out.gain.value = v; }
  async load() {
    try {
      const r = await fetch(Bridge.base() + "/mc/asset?p=minecraft/sounds.json");
      this.base = r.ok ? await r.json() : {};
    } catch (e) { this.base = {}; }
    this.merge();
  }
  // Sunucu paketlerindeki sounds.json'ları vanilla üstüne birleştir ("replace": true ise değiştir)
  merge() {
    const A = this.app.assets; if (!this.base) return;
    const defs = {}; for (const k in this.base) defs["minecraft:" + k] = this.base[k];
    if (A) for (const p of A.packs) {
      if (p.name === "minecraft") continue;
      for (const path of p.zip.list("assets/")) {
        const m = /^assets\/([^/]+)\/sounds\.json$/.exec(path); if (!m) continue;
        try {
          const j = JSON.parse(new TextDecoder().decode(p.zip.get(path)));
          for (const k in j) { const id = m[1] + ":" + k, e = j[k]; if (e.replace || !defs[id]) defs[id] = { ...e, ns: m[1] }; else defs[id] = { ...defs[id], sounds: [...(defs[id].sounds || []), ...(e.sounds || []).map(s => typeof s === "string" ? { name: s, ns: m[1] } : { ...s, ns: s.ns || m[1] })] }; }
        } catch (e) { }
      }
    }
    this.defs = defs; this.packVer = A ? A.version : 0;
  }
  pick(id, depth = 0) {
    if (!this.defs || depth > 4) return null;
    if (this.app.assets && this.app.assets.version !== this.packVer) this.merge();
    if (id.indexOf(":") < 0) id = "minecraft:" + id;
    const e = this.defs[id]; if (!e || !e.sounds || !e.sounds.length) return null;
    const list = e.sounds.map(s => typeof s === "string" ? { name: s } : s);
    let tot = 0; for (const s of list) tot += s.weight || 1;
    let r = Math.random() * tot, s = list[0];
    for (const x of list) { r -= x.weight || 1; if (r < 0) { s = x; break; } }
    if (s.type === "event") { const sub = this.pick(s.name, depth + 1); if (!sub) return null; return { ...sub, vol: sub.vol * (s.volume || 1), pitch: sub.pitch * (s.pitch || 1) }; }
    let name = s.name, ns = s.ns || e.ns || id.split(":")[0];
    if (name.indexOf(":") >= 0) { ns = name.split(":")[0]; name = name.split(":")[1]; }
    return { file: ns + ":" + name, vol: s.volume || 1, pitch: s.pitch || 1, dist: s.attenuation_distance || 16, stream: !!s.stream };
  }
  buffer(file) {
    let p = this.bufs.get(file); if (p) return p;
    const [ns, name] = file.split(":"), path = "assets/" + ns + "/sounds/" + name + ".ogg";
    p = (async () => {
      let b = null; const A = this.app.assets;
      if (A) for (let i = A.packs.length - 1; i >= 0; i--) { if (A.packs[i].name === "minecraft") continue; b = A.packs[i].zip.get(path); if (b) break; }
      if (!b && ns === "minecraft") { const r = await fetch(Bridge.base() + "/mc/asset?p=minecraft/sounds/" + name + ".ogg"); if (!r.ok) return null; b = new Uint8Array(await r.arrayBuffer()); }
      if (!b) return null;
      const ab = b.buffer.slice(b.byteOffset, b.byteOffset + b.byteLength);
      return await new Promise(ok => { try { const pr = this.ctx.decodeAudioData(ab, ok, () => ok(null)); if (pr && pr.catch) pr.catch(() => ok(null)); } catch (e) { ok(null); } });
    })();
    this.bufs.set(file, p);
    if (this.bufs.size > 600) this.bufs.delete(this.bufs.keys().next().value);
    return p;
  }
  // id: "minecraft:block.stone.break" | "block.stone.break"; x/y/z null → konumsuz (arayüz/kendi)
  play(id, x, y, z, volume = 1, pitch = 1, cat = "master", range) {
    if (!this.ctx || this.ctx.state !== "running" || this.live > 40) return;
    if (cat === "music") return; // arka plan müziği şimdilik kapalı
    const s = this.pick(id); if (!s) return;
    const vol = volume * s.vol, dist = (range || s.dist) * Math.max(volume, 1);
    let gainVal = Math.min(Math.max(vol, 0), 1);
    const cam = this.cam;
    if (x != null && cam) { const d = Math.hypot(x - cam.x, y - cam.y, z - cam.z); if (d > dist) return; }
    if (gainVal <= 0.001) return;
    this.buffer(s.file).then(buf => {
      if (!buf || this.live > 40) return;
      const src = this.ctx.createBufferSource(); src.buffer = buf;
      src.playbackRate.value = Math.min(2, Math.max(0.5, pitch * s.pitch));
      const g = this.ctx.createGain(); g.gain.value = gainVal; src.connect(g);
      if (x != null) {
        const pn = this.ctx.createPanner(); pn.panningModel = "equalpower"; pn.distanceModel = "linear"; pn.refDistance = 0.0001; pn.maxDistance = dist; pn.rolloffFactor = 1;
        if (pn.positionX) { pn.positionX.value = x; pn.positionY.value = y; pn.positionZ.value = z; } else pn.setPosition(x, y, z);
        g.connect(pn); pn.connect(this.out);
      } else g.connect(this.out);
      this.live++; src.onended = () => { this.live--; try { g.disconnect(); } catch (e) { } };
      src.start();
    });
  }
  // her karede dinleyici konumu/yönü (Minecraft: yaw 0 → +z, x = -sin(yaw))
  listen(cam) {
    this.cam = cam; if (!this.ctx) return;
    const L = this.ctx.listener, y = cam.yaw * Math.PI / 180, p = cam.pitch * Math.PI / 180;
    const fx = -Math.sin(y) * Math.cos(p), fy = -Math.sin(p), fz = Math.cos(y) * Math.cos(p);
    const ux = -Math.sin(y) * -Math.sin(p) * 1, uy = Math.cos(p), uz = Math.cos(y) * -Math.sin(p);
    if (L.positionX) { L.positionX.value = cam.x; L.positionY.value = cam.y; L.positionZ.value = cam.z; L.forwardX.value = fx; L.forwardY.value = fy; L.forwardZ.value = fz; L.upX.value = ux; L.upY.value = uy; L.upZ.value = uz; }
    else { L.setPosition(cam.x, cam.y, cam.z); L.setOrientation(fx, fy, fz, ux, uy, uz); }
  }
  // ---------------------------------------------------------------- blok sesleri
  blockType(state) { const R = this.app.reg, d = R.d; if (!d.blockSound) return null; return d.soundTypes[d.blockSound[R.blockOf[state]]]; }
  block(kind, state, x, y, z) {
    const t = this.blockType(state); if (!t) return;
    const [v, p] = t, n = { break: 2, step: 3, place: 4, hit: 5, fall: 6 }[kind];
    if (kind === "break" || kind === "place") this.play(t[n], x + 0.5, y + 0.5, z + 0.5, (v + 1) / 2, p * 0.8, "block");
    else if (kind === "hit") this.play(t[n], x + 0.5, y + 0.5, z + 0.5, (v + 1) / 8, p * 0.5, "block");
    else this.play(t[n], x, y, z, v * 0.15, p, "player");
  }
  // sunucu paketleri: sound (119) / sound_entity (118)
  packet(id, r) {
    const c = this.app.client, hid = r.vi();
    let name, range;
    if (hid === 0) { name = r.str(); if (r.bool()) range = r.f32(); }
    else name = (this.app.reg.d.sounds || [])[hid - 1];
    const cat = CATS[r.vi()] || "master";
    let x, y, z;
    if (id === Proto.CB.sound) { x = r.i32() / 8; y = r.i32() / 8; z = r.i32() / 8; }
    else { const e = c.entities && c.entities.get(r.vi()); if (!e) return; x = e.x; y = e.y; z = e.z; }
    const vol = r.f32(), pitch = r.f32();
    if (name) this.play(name, x, y, z, vol, pitch, cat, range);
  }
}
window.SoundMod = { Sound };
})();
