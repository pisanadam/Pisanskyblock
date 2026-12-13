// Pisan Mobil — uygulama: yükleme, bağlantı, oyun döngüsü.
"use strict";
(function () {
const $ = s => document.querySelector(s);
const Q = new URLSearchParams(location.search);

const App = window.App = {
  reg: null, assets: null, world: null, client: null, r: null, ents: null, hud: null, phys: null, input: null,
  status(t, p) { const el = $("#loadText"); if (el) el.textContent = t; if (p !== undefined) { const b = $("#loadBar"); if (b) b.style.width = Math.round(p * 100) + "%"; } },

  async boot() {
    this.status("Köprü aranıyor…", 0);
    await Bridge.find();
    this.status("Veriler yükleniyor…", 0);
    const regData = await (await fetch("data/reg.json")).json();
    this.reg = new WorldMod.Registry(regData);
    this.world = new WorldMod.World(this.reg);
    this.assets = new AssetsMod.Assets();
    this.status("Minecraft dosyaları açılıyor…", 0.05);
    const jar = await this.fetchBytes(this.jarUrl(), p => this.status("Minecraft dosyaları indiriliyor… %" + Math.round(p * 100), 0.05 + p * 0.4));
    this.assets.addPack(new AssetsMod.Zip(jar), "minecraft");
    this.status("Bloklar hazırlanıyor…", 0.5);
    await this.bakeAll();
    this.client = new Proto.Client({ reg: this.reg, world: this.world, openTcp: (h, p) => Bridge.openTcp(h, p), name: "Pisan", uuid: Core.offlineUuid("Pisan"), viewDistance: 8,
      loadPack: (url, hash) => this.loadServerPack(url, hash), joinSession: h => Auth.join(h) });
    this.r = new Render.Renderer($("#gl"), this.assets, this.reg, this.world, this.client);
    this.status("Dokular yükleniyor…", 0.7);
    await this.r.buildTextures(p => this.status("Dokular yükleniyor…", 0.7 + p * 0.25));
    await this.r.loadColormaps();
    if (window.Entities) this.ents = new Entities.EntityRenderer(this.r, this.assets, this.reg, this.client);
    if (window.Hud) this.hud = new Hud.HUD(this);
    if (window.SoundMod) this.sound = new SoundMod.Sound(this);
    if (window.Physics) this.phys = new Physics.Player(this.world, this.reg, this.client);
    if (window.Input) this.input = new Input.Controls(this);
    this.status("Hazır", 1);
    this.loop();
  },
  jarUrl() { return Q.get("jar") || Bridge.base() + "/mc/client.jar"; },
  async fetchBytes(url, prog) {
    const res = await fetch(url); if (!res.ok) throw new Error(url + " " + res.status);
    const total = +res.headers.get("content-length") || 0; const rd = res.body.getReader(); const parts = []; let got = 0;
    for (;;) { const { done, value } = await rd.read(); if (done) break; parts.push(value); got += value.length; if (prog && total) prog(got / total); }
    const out = new Uint8Array(got); let o = 0; for (const p of parts) { out.set(p, o); o += p.length; } return out;
  },
  async bakeAll() {
    const n = this.reg.nStates; let t = performance.now();
    for (let s = 0; s < n; s++) { this.assets.blockModel(this.reg, s); if (performance.now() - t > 40) { this.status("Bloklar hazırlanıyor…", 0.5 + 0.2 * s / n); await new Promise(r => setTimeout(r, 0)); t = performance.now(); } }
    // sıvı dokuları
    for (const t of ["water_still", "water_flow", "lava_still", "lava_flow", ...Array.from({ length: 10 }, (_, i) => "destroy_stage_" + i)]) this.assets.tex("minecraft:block/" + t);
  },
  async loadServerPack(url, hash) {
    this.status("Sunucu paketi indiriliyor…");
    const bytes = await Bridge.fetchPack(url, hash);
    this.assets.removePack("server:" + hash); this.assets.addPack(new AssetsMod.Zip(bytes), "server:" + hash);
    this.r.cullMask.clear(); await this.bakeAll(); await this.r.syncTextures(); this.r.redrawAll(); if (this.ents) this.ents.clearCache();
    return true;
  },

  async play(host, port, name, auth) {
    const c = this.client; this.last = [host, port, name, auth];
    c.o.name = name; c.o.uuid = auth ? auth.uuid : Core.offlineUuid(name); c.o.accessToken = auth ? auth.token : null;
    c.on.closed = why => this.onClosed(why); c.on.kick = why => { this.kick = why; };
    c.on.transfer = () => this.r.clearAll();
    c.on.dimension = () => { this.r.clearAll(); if (this.ents) this.ents.clear(); };
    c.on.reconfig = () => { this.r.clearAll(); if (this.ents) this.ents.clear(); };
    c.on.status = t => this.status(t);
    c.on.spawned = () => { document.body.classList.add("ingame"); };
    const S = this.sound;
    if (S) {
      c.on.sound = (id, r) => S.packet(id, r);
      c.on.explode = (x, y, z) => S.play("entity.generic.explode", x, y, z, 4, (1 + (Math.random() - Math.random()) * 0.2) * 0.7, "block");
      c.on.levelEvent = (ev, pos, data) => { if (ev === 2001) S.block("break", data, pos[0], pos[1], pos[2]); };
    }
    if (this.hud) this.hud.attach(c);
    this.kick = null; this.status("Bağlanılıyor…");
    document.body.classList.add("connecting");
    await c.connect(host, port);
  },
  onClosed(why) {
    document.body.classList.remove("ingame", "connecting");
    const t = this.kick || why || "Bağlantı koptu";
    if (this.hud) this.hud.disconnected(t); else alert(t);
    this.world.chunks.clear(); this.r.clearAll(); if (this.ents) this.ents.clear(); this.client.reset();
  },

  loop() {
    let last = performance.now(), acc = 0;
    const step = () => {
      requestAnimationFrame(step);
      const now = performance.now(); let dt = now - last; last = now; if (dt > 250) dt = 250;
      const c = this.client;
      if (c.loaded && c.conn && !c.conn.closed && c.conn.state === "play") {
        acc += dt;
        while (acc >= 50) { acc -= 50; this.tick(); }
      }
      const alpha = acc / 50;
      const cam = this.camera(alpha);
      this.r.processDirty(c.loaded ? 8 : 2, cam);
      this.r.frame(cam, (vp, cam, pass) => { if (this.ents) this.ents.draw(vp, cam, pass, alpha); if (this.hud) this.hud.draw3d(vp, cam, pass); });
      if (this.ents && c.loaded) this.ents.drawHand(cam, alpha);
      if (this.sound) this.sound.listen(cam);
      if (this.ents) this.ents.drawPortrait();
      if (this.hud) this.hud.frame(dt, alpha);
    };
    requestAnimationFrame(step);
  },
  tick() {
    const c = this.client;
    if (this.input) this.input.tick();
    if (this.phys) this.phys.tick(this.input ? this.input.state : {});
    else c.movement(true, false);
    c.tickEnd();
    if (this.ents) this.ents.tick();
    this.r.tickAnimations();
    if (this.hud) this.hud.tick();
  },
  camera(alpha) {
    const p = this.client.p, ph = this.phys;
    let x = p.x, y = p.y, z = p.z;
    if (ph) { x = ph.px + (p.x - ph.px) * alpha; y = ph.py + (p.y - ph.py) * alpha; z = ph.pz + (p.z - ph.pz) * alpha; }
    const eye = ph ? ph.eyeHeight() : 1.62;
    const cam = { x, y: y + eye, z, yaw: p.yaw, pitch: p.pitch };
    if (Q.get('pitch')) { cam.pitch = +Q.get('pitch'); cam.yaw = +(Q.get('yaw') || cam.yaw); cam.y += +(Q.get('dy') || 0); cam.x += +(Q.get('dx') || 0); cam.z += +(Q.get('dz') || 0); }
    const st = this.world.get(Math.floor(cam.x), Math.floor(cam.y), Math.floor(cam.z));
    cam.underwater = st && this.r.fluidOf(st) && !this.r.fluidOf(st).lava;
    if (this.input && this.input.thirdPerson) { const y0 = p.yaw * Math.PI / 180, p0 = p.pitch * Math.PI / 180, d = 4; cam.x += Math.sin(y0) * Math.cos(p0) * d; cam.z -= Math.cos(y0) * Math.cos(p0) * d; cam.y += Math.sin(p0) * d; }
    return cam;
  },
};

// Köprü: APK içinde yerel sunucu, masaüstünde geliştirme köprüsü — aynı arayüz
// Tek dosya HTML (PisanMobil.html) dosyadan ya da başka bir siteden açılınca: telefonda Pisan Mobil uygulamasının,
// bilgisayarda PisanKopru.jar'ın yerel köprüsüne (127.0.0.1:47731-47733) bağlanır.
window.Bridge = {
  url: null,
  base() { return this.url || location.origin; },
  async find() {
    const own = location.protocol.startsWith("http") && !window.PISAN_SINGLE;
    if (own || /^(127\.0\.0\.1|localhost)$/.test(location.hostname) && +location.port >= 47731 && +location.port <= 47733) { this.url = location.origin; return; }
    // köprünün kendisinden sunulan sayfa (APK/PisanKopru) — tek dosya sürümü olsa bile
    if (location.protocol.startsWith("http")) { try { const r = await fetch(location.origin + "/mc/ping"); if (r.ok && (await r.text()) === "pisan") { this.url = location.origin; return; } } catch (e) { } }
    for (;;) {
      for (const p of [47731, 47732, 47733]) {
        try { const c = new AbortController(); const t = setTimeout(() => c.abort(), 1500); await fetch("http://127.0.0.1:" + p + "/mc/ping", { signal: c.signal }); clearTimeout(t); this.url = "http://127.0.0.1:" + p; return; } catch (e) { }
      }
      App.status("Köprü bulunamadı. Telefonda Pisan Mobil uygulamasını bir kez aç (bildirimde \"köprü açık\" yazmalı) ya da bilgisayarda PisanKopru.jar'ı çalıştır; sayfa kendiliğinden bağlanacak.");
      await new Promise(r => setTimeout(r, 3000));
    }
  },
  openTcp(host, port) {
    return new Promise((res, rej) => {
      const ws = new WebSocket(this.base().replace(/^http/, "ws") + "/tcp?host=" + encodeURIComponent(host) + "&port=" + port);
      ws.binaryType = "arraybuffer";
      const tcp = { send: d => ws.readyState === 1 && ws.send(d), close: () => ws.close(), onData: null, onClose: null };
      let opened = false;
      ws.onopen = () => { opened = true; res(tcp); };
      ws.onmessage = e => tcp.onData && tcp.onData(new Uint8Array(e.data));
      ws.onclose = e => { if (!opened) rej(new Error("Sunucuya ulaşılamadı")); else tcp.onClose && tcp.onClose(e.reason || "Bağlantı kapandı"); };
      ws.onerror = () => { };
    });
  },
  async fetchPack(url, hash) {
    const r = await fetch(this.base() + "/pack?url=" + encodeURIComponent(url) + "&hash=" + encodeURIComponent(hash || ""));
    if (!r.ok) throw new Error("paket " + r.status);
    return new Uint8Array(await r.arrayBuffer());
  },
  http(url, opts = {}) { return fetch(this.base() + "/proxy?url=" + encodeURIComponent(url), opts); },
};

window.addEventListener("load", () => App.boot().then(() => {
  if (Q.get("host")) App.play(Q.get("host"), +(Q.get("port") || 25565), Q.get("name") || "Pisan");
  else if (window.Menu) Menu.show();
}).catch(e => { console.error(e); App.status("Hata: " + e.message); }));
})();
