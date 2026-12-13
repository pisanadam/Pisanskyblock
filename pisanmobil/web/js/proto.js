// Pisan Mobil — Minecraft 26.3 (protokol 777) istemci oturumu: giriş, yapılandırma, oyun paketleri.
// Röle yok: bu kod cihazda çalışır, köprü yalnızca ham TCP baytlarını taşır.
"use strict";
(function () {
const isNode = typeof module !== "undefined";
const Core = isNode ? require("./core.js") : window.Core;
const Net = isNode ? require("./net.js") : window.Net;
const Items = isNode ? require("./items.js") : window.Items;
const { Writer } = Core;

const PROTOCOL = 777;
// Oyun (play) paket kimlikleri
const CB = { bundle: 0, add_entity: 1, animate: 2, block_changed_ack: 4, block_destruction: 5, block_entity_data: 6, block_event: 7, block_update: 8, boss_event: 9,
  chunk_batch_finished: 11, chunk_batch_start: 12, clear_titles: 14, commands: 16, container_close: 17, container_set_content: 18, container_set_data: 19, container_set_slot: 20,
  cookie_request: 21, cooldown: 22, custom_payload: 24, damage_event: 25, delete_chat: 31, disconnect: 32, disguised_chat: 33, entity_event: 34, entity_position_sync: 35,
  explode: 36, forget_level_chunk: 38, game_event: 39, hurt_animation: 43, initialize_border: 44, keep_alive: 45, level_chunk_with_light: 46, level_event: 47, level_particles: 48,
  light_update: 49, login: 50, move_entity_pos: 54, move_entity_pos_rot: 55, move_entity_rot: 57, open_screen: 60, ping: 62, player_abilities: 65, player_chat: 66,
  player_combat_kill: 69, player_info_remove: 70, player_info_update: 71, player_look_at: 72, player_position: 73, player_rotation: 74, remove_entities: 78, remove_mob_effect: 79,
  reset_score: 80, resource_pack_pop: 81, resource_pack_push: 82, respawn: 84, rotate_head: 85, section_blocks_update: 86, set_action_bar_text: 89, set_camera: 95,
  set_chunk_cache_center: 96, set_chunk_cache_radius: 97, set_cursor_item: 98, set_default_spawn_position: 99, set_display_objective: 100, set_entity_data: 101,
  set_entity_link: 102, set_entity_motion: 103, set_equipment: 104, set_experience: 105, set_health: 106, set_held_slot: 107, set_objective: 108, set_passengers: 109,
  set_player_inventory: 110, set_player_team: 111, set_score: 112, set_subtitle_text: 114, set_time: 115, set_title_text: 116, set_titles_animation: 117,
  sound_entity: 118, sound: 119, start_configuration: 120, stop_sound: 121, store_cookie: 122, swing_animation: 123, system_chat: 124, tab_list: 125, take_item_entity: 127,
  teleport_entity: 128, transfer: 132, update_tags: 137, update_attributes: 134, update_mob_effect: 135, show_dialog: 143, clear_dialog: 142 };
const SB = { accept_teleportation: 0, attack: 1, chat_ack: 6, chat_command: 7, chat: 9, chunk_batch_received: 11, client_command: 12, client_tick_end: 13,
  client_information: 14, command_suggestion: 15, configuration_acknowledged: 16, container_button_click: 17, container_click: 18, container_close: 19, cookie_response: 21,
  custom_payload: 22, interact: 26, keep_alive: 28, move_player_pos: 30, move_player_pos_rot: 31, move_player_rot: 32, move_player_status_only: 33, move_vehicle: 34,
  pick_item_from_block: 36, ping_request: 38, player_abilities: 40, player_action: 41, player_command: 42, player_input: 43, player_loaded: 44, pong: 45, punch: 46,
  resource_pack: 50, set_carried_item: 54, set_creative_mode_slot: 57, sign_update: 62, use_item_on: 66, use_item: 67, custom_click_action: 68 };

class Client {
  // o: { reg, world, openTcp(host,port)→Promise<tcp>, name, uuid, accessToken, joinSession(hash)→Promise, loadPack(url,hash,uuid)→Promise<bool>, viewDistance }
  constructor(o) {
    this.o = o; this.reg = o.reg; this.world = o.world; this.on = {}; this.cookies = new Map();
    Items.init(o.reg.d);
    this.reset();
  }
  reset() {
    this.p = { id: 0, x: 0, y: 0, z: 0, yaw: 0, pitch: 0, vx: 0, vy: 0, vz: 0, onGround: false, health: 20, food: 20, sat: 5, xpBar: 0, level: 0, gameMode: 0,
      flying: false, canFly: false, instabuild: false, flySpeed: 0.05, walkSpeed: 0.1, attrs: {}, effects: new Map(), dead: false };
    this.entities = new Map(); this.players = new Map(); this.inv = new Array(46).fill(null); this.held = 0; this.cursor = null;
    this.screen = null; this.stateId = 0; this.seq = 0; this.objectives = new Map(); this.display = {}; this.teams = new Map(); this.bossbars = new Map();
    this.tabHeader = null; this.tabFooter = null; this.regs = {}; this.registryIds = {}; this.dimTypes = []; this.chatPending = 0; this.loaded = false; this.time = { game: 0n, day: 6000 };
    this.title = null; this.actionbar = null; this.border = null; this.spawn = null; this.cooldowns = new Map(); this.ready = false;
  }
  emit(ev, ...a) { const f = this.on[ev]; if (f) try { f(...a); } catch (e) { console.error("olay " + ev, e); } }
  log(...a) { this.emit("log", a.join(" ")); }

  // ------------------------------------------------------------ bağlantı
  async connect(host, port, transfer) {
    this.host = host; this.port = port;
    const tcp = await this.o.openTcp(host, port);
    const c = this.conn = new Net.Connection(tcp);
    c.onClose = why => { this.emit("closed", why || this.kickReason || "Bağlantı kapandı"); };
    c.onError = e => this.log("paket hatası: " + e.message);
    c.handlers.login = (id, r) => this.onLogin(id, r);
    c.handlers.config = (id, r) => this.onConfig(id, r);
    c.handlers.play = (id, r) => this.onPlay(id, r);
    c.send(0, w => w.vi(PROTOCOL).str(host).u16(port).vi(transfer ? 3 : 2));
    c.state = "login";
    c.send(0, w => w.str(this.o.name).uuid(this.o.uuid));
  }
  disconnect() { if (this.conn) this.conn.close(); }
  send(id, fill) { if (this.conn && !this.conn.closed) this.conn.send(id, fill); }

  async onLogin(id, r) {
    const c = this.conn;
    switch (id) {
      case 0: this.kickReason = Core.plain(JSON.parse(r.str())); this.emit("kick", this.kickReason); c.close(); break;
      case 1: { // şifreleme isteği
        const serverId = r.str(), pub = r.barr().slice(), challenge = r.barr().slice(), auth = r.bool();
        const secret = new Uint8Array(16); crypto.getRandomValues(secret);
        if (auth) {
          if (!this.o.accessToken) { this.kickReason = "Bu sunucu Microsoft hesabı ister. Lütfen Microsoft ile giriş yap."; c.close(); return; }
          const all = new Uint8Array(serverId.length + 16 + pub.length);
          all.set(Core.TE.encode(serverId)); all.set(secret, serverId.length); all.set(pub, serverId.length + 16);
          try { await this.o.joinSession(Core.mcHexDigest(Core.sha1([all]))); }
          catch (e) { this.kickReason = "Oturum doğrulanamadı: " + e.message; c.close(); return; }
        }
        const key = Core.derPublicKey(pub);
        const ek = Core.rsaEncrypt(key, secret), ec = Core.rsaEncrypt(key, challenge);
        c.send(1, w => w.barr(ek).barr(ec));
        c.enableEncryption(secret);
        break;
      }
      case 2: { // giriş tamam
        const uuid = r.uuid(), name = r.str(); r.list(() => { r.str(); r.str(); r.opt(() => r.str()); });
        this.uuid = uuid; this.name = name; this.log("giriş tamam " + name);
        c.send(3); c.state = "config"; this.sendClientInfo(0);
        c.send(2, w => w.str("minecraft:brand").str("vanilla"));
        this.emit("status", "Sunucu yapılandırılıyor…");
        break;
      }
      case 3: c.threshold = r.vi(); break;
      case 4: { const tid = r.vi(); r.str(); c.send(2, w => w.vi(tid).bool(false)); break; }
      case 5: { const k = r.str(); this.cookieReply(4, k); break; }
    }
  }
  cookieReply(pid, k) { const v = this.cookies.get(k); this.send(pid, w => { w.str(k); if (v) { w.bool(true); w.barr(v); } else w.bool(false); }); }
  sendClientInfo(pid) {
    const w = this.o.viewDistance || 8;
    this.send(pid, x => x.str(this.o.lang || "tr_tr").i8(w).vi(0).bool(true).u8(0x7f).vi(1).bool(false).bool(true).vi(0));
  }

  async onConfig(id, r) {
    const c = this.conn;
    switch (id) {
      case 0: this.cookieReply(1, r.str()); break;
      case 1: { const ch = r.str(); this.emit("payload", ch, r.rest()); break; }
      case 2: this.kickReason = Core.plain(r.nbt()); this.emit("kick", this.kickReason); c.close(); break;
      case 3: c.send(3); c.state = "play"; this.emit("status", "Dünya yükleniyor…"); break;
      case 4: { const v = r.i64(); c.send(4, w => w.i64(v)); break; }
      case 5: { const v = r.i32(); c.send(5, w => w.i32(v)); break; }
      case 7: { // kayıt verisi
        const reg = r.str(); const ents = r.list(() => ({ id: r.str(), data: r.opt(() => r.nbt()) }));
        this.regs[reg] = ents; this.registryIds[reg] = ents.map(e => e.id);
        break;
      }
      case 8: this.emit("packPop", r.opt(() => r.uuid())); break;
      case 9: this.onPackPush(r, 6); break;
      case 11: { const k = r.str(); this.cookies.set(k, r.barr().slice()); break; }
      case 12: { const h = r.str(), p = r.vi(); this.doTransfer(h, p); break; }
      case 14: this.readTags(r); break; // etiketler
      case 15: { r.list(() => [r.str(), r.str(), r.str()]); c.send(7, w => w.vi(0)); break; } // bilinen paket yok → tam kayıt verisi
      case 18: this.emit("dialogClear"); break;
      case 19: this.emit("dialog", r.nbt(), "config"); break;
      case 20: { const t = r.str(); this.emit("codeOfConduct", t, () => c.send(9)); if (!this.on.codeOfConduct) c.send(9); break; }
    }
  }
  async onPackPush(r, pid) {
    const uuid = r.uuid(), url = r.str(), hash = r.str(), required = r.bool(); r.opt(() => r.nbt());
    const st = s => this.send(pid, w => w.uuid(uuid).vi(s));
    if (!this.o.loadPack) { st(3); st(0); return; }
    st(3); // kabul
    try { const ok = await this.o.loadPack(url, hash, uuid); st(4); st(ok ? 0 : 2); }
    catch (e) { this.log("paket yüklenemedi: " + e.message); st(2); }
  }
  async doTransfer(host, port) {
    this.log("aktarım → " + host + ":" + port); this.transferring = true;
    this.conn.onClose = null; this.conn.close();
    const w = this.world; w.chunks.clear(); this.reset(); this.emit("transfer", host, port);
    await this.connect(host, port, true); this.transferring = false;
  }

  // ------------------------------------------------------------ oyun
  dimType(id) {
    const e = (this.regs["minecraft:dimension_type"] || [])[id];
    const d = e && e.data || {};
    return { name: e ? e.id : "minecraft:overworld", minY: d.min_y ?? -64, height: d.height ?? 384, skylight: d.has_skylight ?? 1, ceiling: d.has_ceiling ?? 0, ambient: d.ambient_light ?? 0 };
  }
  spawnInfo(r) {
    const t = r.vi(), dim = r.str(); r.i64(); const gm = r.vi(); r.vi(); r.bool(); r.bool(); r.opt(() => { r.str(); r.pos(); }); r.vi(); const sea = r.vi();
    return { type: this.dimType(t), dim, gm, sea };
  }
  setDim(si) {
    this.dim = si; this.p.gameMode = si.gm;
    this.world.setDimension(si.type.minY, si.type.height); this.entities.clear();
    this.emit("dimension", si);
  }
  onPlay(id, r) {
    const p = this.p, c = this.conn;
    switch (id) {
      case CB.bundle: break;
      case CB.login: {
        p.id = r.i32(); r.bool(); r.list(() => r.str()); r.vi(); this.viewDist = r.vi(); r.vi(); r.bool(); r.bool(); r.bool();
        const si = this.spawnInfo(r); this.setDim(si); this.ready = true;
        this.sendClientInfo(SB.client_information);
        this.send(SB.custom_payload, w => w.str("minecraft:brand").str("vanilla"));
        this.emit("joined"); break;
      }
      case CB.respawn: { const si = this.spawnInfo(r); r.i8(); this.world.chunks.clear(); this.setDim(si); p.dead = false; this.loaded = false; this.emit("respawn"); break; }
      case CB.keep_alive: { const v = r.i64(); this.send(SB.keep_alive, w => w.i64(v)); break; }
      case CB.ping: { const v = r.i32(); this.send(SB.pong, w => w.i32(v)); break; }
      case CB.disconnect: this.kickReason = Core.plain(r.nbt()); this.emit("kick", this.kickReason); c.close(); break;
      case CB.start_configuration: c.state = "config"; this.loaded = false; this.send(SB.configuration_acknowledged); this.emit("status", "Sunucu değiştiriliyor…"); this.world.chunks.clear(); this.entities.clear(); this.emit("reconfig"); break;
      case CB.transfer: { const h = r.str(), pt = r.vi(); this.doTransfer(h, pt); break; }
      case CB.store_cookie: { const k = r.str(); this.cookies.set(k, r.barr().slice()); break; }
      case CB.cookie_request: this.cookieReply(SB.cookie_response, r.str()); break;
      case CB.resource_pack_push: this.onPackPush(r, SB.resource_pack); break;
      case CB.resource_pack_pop: this.emit("packPop", r.opt(() => r.uuid())); break;
      case CB.custom_payload: { const ch = r.str(); this.emit("payload", ch, r.rest()); break; }

      // dünya
      case CB.chunk_batch_start: this.batchT = performance.now(); break;
      case CB.chunk_batch_finished: { const n = r.vi(); const ms = Math.max(1, performance.now() - (this.batchT || 0)); const per = Math.min(64, Math.max(2, n / (ms / 50) * 0.9)); this.send(SB.chunk_batch_received, w => w.f32(n ? per : 20)); break; }
      case CB.level_chunk_with_light: this.world.readChunk(r); break;
      case CB.light_update: this.world.lightUpdate(r); break;
      case CB.forget_level_chunk: { const z = r.i32(), x = r.i32(); this.world.unload(x, z); break; }
      case CB.block_update: { const [x, y, z] = r.pos(); this.world.set(x, y, z, r.vi()); break; }
      case CB.section_blocks_update: {
        const sp = r.i64(); const sx = Number(sp >> 42n), sy = Number(BigInt.asIntN(20, sp)), sz = Number(BigInt.asIntN(22, sp >> 20n));
        const n = r.vi();
        for (let i = 0; i < n; i++) { const v = r.vl(); const st = Number(v >> 12n), lp = Number(v & 0xfffn); this.world.set(sx * 16 + (lp >> 8 & 15), sy * 16 + (lp & 15), sz * 16 + (lp >> 4 & 15), st); }
        break;
      }
      case CB.block_entity_data: { const pos = r.pos(), t = r.vi(), nbt = r.nbt(); this.emit("blockEntity", pos, t, nbt); break; }
      case CB.block_changed_ack: this.emit("blockAck", r.vi()); break;
      case CB.block_destruction: { const eid = r.vi(), pos = r.pos(), st = r.i8(); this.emit("destroyStage", eid, pos, st); break; }
      case CB.set_chunk_cache_center: this.center = [r.vi(), r.vi()]; break;
      case CB.set_chunk_cache_radius: this.viewDist = r.vi(); break;
      case CB.set_time: {
        this.time.game = r.i64(); const n = r.vi();
        for (let i = 0; i < n; i++) { const clk = r.vi(); const total = r.vl(); r.f32(); const rate = r.f32(); const nm = (this.registryIds["minecraft:world_clock"] || [])[clk]; if (!nm || nm.endsWith("overworld") || n === 1) { this.time.day = Number(total % 24000n); this.time.rate = rate; } }
        break;
      }
      case CB.game_event: { const e = r.u8(), v = r.f32(); if (e === 3) { p.gameMode = v | 0; this.emit("gameMode", p.gameMode); } else if (e === 1) this.raining = true; else if (e === 2) this.raining = false; else if (e === 7) this.rain = v; else if (e === 13) this.emit("levelReady"); this.emit("gameEvent", e, v); break; }
      case CB.initialize_border: { this.border = { x: r.f64(), z: r.f64(), old: r.f64(), size: r.f64() }; break; }
      case CB.set_default_spawn_position: break;

      // oyuncu
      case CB.player_position: {
        const tid = r.vi(), x = r.f64(), y = r.f64(), z = r.f64(), dx = r.f64(), dy = r.f64(), dz = r.f64(), yaw = r.f32(), pitch = r.f32(), rel = r.i32();
        p.x = (rel & 1 ? p.x : 0) + x; p.y = (rel & 2 ? p.y : 0) + y; p.z = (rel & 4 ? p.z : 0) + z;
        p.yaw = (rel & 8 ? p.yaw : 0) + yaw; p.pitch = (rel & 16 ? p.pitch : 0) + pitch;
        p.vx = (rel & 32 ? p.vx : 0) + dx; p.vy = (rel & 64 ? p.vy : 0) + dy; p.vz = (rel & 128 ? p.vz : 0) + dz;
        this.send(SB.accept_teleportation, w => w.vi(tid).f64(p.x).f64(p.y).f64(p.z).f32(p.yaw).f32(p.pitch));
        this.lx = NaN; // sunucu tick başına tek konum paketi kabul eder: bir sonraki tick'te gönderilir
        if (!this.loaded) { this.loaded = true; this.send(SB.player_loaded); this.emit("spawned"); }
        this.emit("teleport"); break;
      }
      case CB.player_rotation: { const y = r.f32(), yr = r.bool(), x = r.f32(), xr = r.bool(); p.yaw = (yr ? p.yaw : 0) + y; p.pitch = (xr ? p.pitch : 0) + x; break; }
      case CB.player_look_at: break;
      case CB.set_health: { p.health = r.f32(); p.food = r.vi(); p.sat = r.f32(); if (p.health <= 0 && !p.dead) { p.dead = true; this.emit("death"); } this.emit("hud"); break; }
      case CB.set_experience: { p.xpBar = r.f32(); p.level = r.vi(); r.vi(); this.emit("hud"); break; }
      case CB.player_abilities: { const f = r.i8(); p.flying = !!(f & 2); p.canFly = !!(f & 4); p.instabuild = !!(f & 8); p.flySpeed = r.f32(); p.walkSpeed = r.f32(); break; }
      case CB.player_combat_kill: { r.vi(); this.deathMsg = r.nbt(); p.dead = true; this.emit("death", this.deathMsg); break; }
      case CB.update_attributes: {
        const eid = r.vi(); const list = r.list(() => ({ attr: r.vi(), base: r.f64(), mods: r.list(() => ({ id: r.str(), amount: r.f64(), op: r.vi() })) }));
        if (eid === p.id) for (const a of list) p.attrs[this.reg.d.attributes[a.attr]] = a;
        break;
      }
      case CB.update_mob_effect: { const eid = r.vi(), eff = r.vi(), amp = r.vi(), dur = r.vi(), fl = r.u8(); if (eid === p.id) { p.effects.set(eff, { amp, dur, fl }); this.emit("effects"); } break; }
      case CB.remove_mob_effect: { const eid = r.vi(), eff = r.vi(); if (eid === p.id) { p.effects.delete(eff); this.emit("effects"); } break; }
      case CB.set_camera: this.camera = r.vi(); break;
      case CB.cooldown: { const g = r.str(), t = r.vi(); this.cooldowns.set(g, { t, start: performance.now() }); break; }

      // envanter
      case CB.container_set_content: {
        const cid = r.vi(); this.stateId = r.vi(); const items = r.list(() => Items.readItem(r)); this.cursor = Items.readItem(r);
        if (cid === 0) { for (let i = 0; i < items.length && i < 46; i++) this.inv[i] = items[i]; }
        else if (this.screen && this.screen.id === cid) { this.screen.slots = items; const n = items.length - 36; for (let i = 0; i < 36; i++) this.inv[9 + i] = items[n + i]; }
        this.emit("inventory", cid); break;
      }
      case CB.container_set_slot: {
        const cid = r.vi(); this.stateId = r.vi(); const slot = r.i16(), it = Items.readItem(r);
        if (cid === 0) { if (slot >= 0 && slot < 46) this.inv[slot] = it; }
        else if (this.screen && this.screen.id === cid && this.screen.slots) { this.screen.slots[slot] = it; const n = this.screen.slots.length - 36; if (slot >= n) this.inv[9 + slot - n] = it; }
        this.emit("inventory", cid); break;
      }
      case CB.set_player_inventory: { const s = r.vi(), it = Items.readItem(r); const slot = s < 9 ? 36 + s : s < 36 ? s : s === 40 ? 45 : s >= 36 && s < 40 ? 8 - (s - 36) : -1; if (slot >= 0) this.inv[slot] = it; this.emit("inventory", 0); break; }
      case CB.set_cursor_item: this.cursor = Items.readItem(r); this.emit("inventory", -1); break;
      case CB.set_held_slot: this.held = r.vi(); this.emit("held"); break;
      case CB.open_screen: { const cid = r.vi(), type = r.vi(), title = r.nbt(); this.screen = { id: cid, type: this.reg.d.menus[type], title, slots: null, data: {} }; this.emit("screen", this.screen); break; }
      case CB.container_close: { r.vi(); this.screen = null; this.emit("screen", null); break; }
      case CB.container_set_data: { const cid = r.vi(), prop = r.i16(), v = r.i16(); if (this.screen && this.screen.id === cid) this.screen.data[prop] = v; break; }

      // sohbet ve arayüz
      case CB.system_chat: { const t = r.nbt(), overlay = r.bool(); if (overlay) { this.actionbar = { t, at: performance.now() }; this.emit("actionbar", t); } else this.emit("chat", t); break; }
      case CB.player_chat: this.onPlayerChat(r); break;
      case CB.disguised_chat: { const msg = r.nbt(); const b = this.boundChat(r); this.emit("chat", this.decorate(b, msg)); break; }
      case CB.delete_chat: break;
      case CB.set_action_bar_text: this.actionbar = { t: r.nbt(), at: performance.now() }; this.emit("actionbar", this.actionbar.t); break;
      case CB.set_title_text: this.title = Object.assign(this.title || {}, { title: r.nbt(), sub: this.title && this.title.at > performance.now() - 200 ? this.title.sub : null, at: performance.now() }); this.emit("title"); break;
      case CB.set_subtitle_text: this.title = Object.assign(this.title || { at: performance.now() }, { sub: r.nbt() }); this.emit("title"); break;
      case CB.set_titles_animation: this.titleAnim = [r.i32(), r.i32(), r.i32()]; break;
      case CB.clear_titles: r.bool(); this.title = null; this.emit("title"); break;
      case CB.tab_list: this.tabHeader = r.nbt(); this.tabFooter = r.nbt(); this.emit("tab"); break;
      case CB.player_info_update: this.onInfoUpdate(r); break;
      case CB.player_info_remove: { r.list(() => r.uuid()).forEach(u => this.players.delete(u)); this.emit("tab"); break; }
      case CB.boss_event: this.onBoss(r); break;
      case CB.set_objective: {
        const name = r.str(), m = r.i8();
        if (m === 1) this.objectives.delete(name);
        else { const o = this.objectives.get(name) || { name, scores: new Map() }; o.title = r.nbt(); o.render = r.vi(); o.fmt = this.numFmt(r); this.objectives.set(name, o); }
        this.emit("score"); break;
      }
      case CB.set_display_objective: { const slot = r.vi(), name = r.str(); this.display[slot] = name; this.emit("score"); break; }
      case CB.set_score: {
        const owner = r.str(), obj = r.str(), v = r.vi(), disp = r.opt(() => r.nbt()), fmt = this.numFmt(r);
        const o = this.objectives.get(obj); if (o) o.scores.set(owner, { v, disp, fmt }); this.emit("score"); break;
      }
      case CB.reset_score: { const owner = r.str(), obj = r.opt(() => r.str()); for (const o of this.objectives.values()) if (!obj || o.name === obj) o.scores.delete(owner); this.emit("score"); break; }
      case CB.set_player_team: {
        const name = r.str(), m = r.i8(); let t = this.teams.get(name);
        if (m === 1) { this.teams.delete(name); this.emit("score"); break; }
        if (!t) { t = { name, players: new Set() }; this.teams.set(name, t); }
        if (m === 0 || m === 2) { t.display = r.nbt(); t.prefix = r.nbt(); t.suffix = r.nbt(); t.nametag = r.vi(); t.collision = r.vi(); t.color = r.opt(() => r.vi()); t.opts = r.i8(); }
        if (m === 0 || m === 3) r.list(() => r.str()).forEach(s => t.players.add(s));
        if (m === 4) r.list(() => r.str()).forEach(s => t.players.delete(s));
        this.emit("score"); break;
      }

      // varlıklar
      case CB.add_entity: {
        const eid = r.vi(), uuid = r.uuid(), type = r.vi(), x = r.f64(), y = r.f64(), z = r.f64(), mv = r.lpvec(), pitch = r.i8() * 360 / 256, yaw = r.i8() * 360 / 256, head = r.i8() * 360 / 256, data = r.vi();
        const et = this.reg.d.entities[type] || ["?", 0.6, 1.8, 1.6];
        const e = { id: eid, uuid, type: et[0], w: et[1], h: et[2], x, y, z, px: x, py: y, pz: z, tx: x, ty: y, tz: z, yaw, pitch, head, data, meta: {}, equip: {}, lerp: 0, vx: mv[0], vy: mv[1], vz: mv[2], born: performance.now() };
        this.entities.set(eid, e); this.emit("entityAdd", e); break;
      }
      case CB.remove_entities: { r.list(() => r.vi()).forEach(id => { const e = this.entities.get(id); if (e) { this.entities.delete(id); this.emit("entityRemove", e); } }); break; }
      case CB.move_entity_pos: case CB.move_entity_pos_rot: {
        const eid = r.vi(), props = r.vi(), steps = props >> 1; let dx = 0, dy = 0, dz = 0;
        if (steps <= 0) { dx = r.i16(); dy = r.i16(); dz = r.i16(); }
        else for (let i = 0; i < steps; i++) { r.vi(); dx += r.i16(); dy += r.i16(); dz += r.i16(); }
        const e = this.entities.get(eid);
        let yaw, pitch; if (id === CB.move_entity_pos_rot) { yaw = r.i8() * 360 / 256; pitch = r.i8() * 360 / 256; }
        if (e) { this.moveTo(e, e.tx + dx / 4096, e.ty + dy / 4096, e.tz + dz / 4096); if (yaw !== undefined) { e.yaw = yaw; e.pitch = pitch; } e.onGround = props & 1; }
        break;
      }
      case CB.move_entity_rot: { const eid = r.vi(); r.bool(); const yaw = r.i8() * 360 / 256, pitch = r.i8() * 360 / 256; const e = this.entities.get(eid); if (e) { e.yaw = yaw; e.pitch = pitch; } break; }
      case CB.rotate_head: { const eid = r.vi(), h = r.i8() * 360 / 256; const e = this.entities.get(eid); if (e) e.head = h; break; }
      case CB.teleport_entity: {
        const eid = r.vi(), x = r.f64(), y = r.f64(), z = r.f64(); r.f64(); r.f64(); r.f64(); const yaw = r.f32(), pitch = r.f32(), rel = r.i32();
        const e = this.entities.get(eid); if (e) { this.moveTo(e, (rel & 1 ? e.tx : 0) + x, (rel & 2 ? e.ty : 0) + y, (rel & 4 ? e.tz : 0) + z); e.yaw = (rel & 8 ? e.yaw : 0) + yaw; e.pitch = (rel & 16 ? e.pitch : 0) + pitch; }
        break;
      }
      case CB.entity_position_sync: {
        const eid = r.vi(), pt = r.vi(); let x, y, z;
        if (pt === 0) { x = r.f64(); y = r.f64(); z = r.f64(); }
        else { const st = r.list(() => { const v = [r.f64(), r.f64(), r.f64()]; r.vi(); return v; }); const l = st[st.length - 1] || [0, 0, 0]; [x, y, z] = l; }
        const yaw = r.f32(), pitch = r.f32(); r.bool();
        const e = this.entities.get(eid); if (e) { this.moveTo(e, x, y, z); e.yaw = yaw; e.pitch = pitch; }
        break;
      }
      case CB.update_tags: this.readTags(r); break;
      case CB.set_entity_motion: { const eid = r.vi(), v = r.lpvec(); if (eid === p.id) { p.vx = v[0]; p.vy = v[1]; p.vz = v[2]; this.emit("knockback", v); } else { const e = this.entities.get(eid); if (e) { e.vx = v[0]; e.vy = v[1]; e.vz = v[2]; } } break; }
      case CB.set_entity_data: { const eid = r.vi(); const vals = this.readMeta(r); const e = eid === p.id ? (this.self || (this.self = { id: eid, meta: {}, equip: {} })) : this.entities.get(eid); if (e) { Object.assign(e.meta, vals); this.emit("entityMeta", e, vals); } break; }
      case CB.set_equipment: {
        const eid = r.vi(), e = this.entities.get(eid); let b;
        do { b = r.i8(); const it = Items.readItem(r); if (e) e.equip[b & 127] = it; } while (b & 0x80);
        if (e) this.emit("entityEquip", e); break;
      }
      case CB.set_passengers: { const v = r.vi(), ps = r.list(() => r.vi()); const e = this.entities.get(v); if (e) { e.passengers = ps; ps.forEach(id => { const q = this.entities.get(id); if (q) q.vehicle = v; }); } if (ps.includes(p.id)) this.vehicle = v; else if (this.vehicle === v) this.vehicle = null; break; }
      case CB.set_entity_link: break;
      case CB.animate: { const eid = r.vi(), a = r.u8(); const e = this.entities.get(eid); if (e) { e.anim = { a, at: performance.now() }; this.emit("animate", e, a); } break; }
      case CB.hurt_animation: { const eid = r.vi(); r.f32(); const e = this.entities.get(eid); if (e) e.hurtAt = performance.now(); if (eid === p.id) this.emit("hurt"); break; }
      case CB.damage_event: { const eid = r.vi(); const e = this.entities.get(eid); if (e) e.hurtAt = performance.now(); if (eid === p.id) this.emit("hurt"); break; }
      case CB.entity_event: { const eid = r.i32(), ev = r.i8(); this.emit("entityEvent", eid, ev); break; }
      case CB.take_item_entity: { const it = r.vi(); r.vi(); r.vi(); const e = this.entities.get(it); if (e) { this.entities.delete(it); this.emit("entityRemove", e); } break; }
      case CB.sound: case CB.sound_entity: this.emit("sound", id, r); break;
      case CB.explode: { const x = r.f64(), y = r.f64(), z = r.f64(), rad = r.f32(); r.i32(); if (r.bool()) { p.vx += r.f64(); p.vy += r.f64(); p.vz += r.f64(); } this.emit("explode", x, y, z, rad, r); break; }
      case CB.level_event: { const ev = r.i32(), pos = r.pos(), data = r.i32(); this.emit("levelEvent", ev, pos, data); break; }
      case CB.level_particles: break;
      case CB.show_dialog: { const id = r.vi(); let d = null; if (id === 0) d = r.nbt(); else { const e = (this.regs["minecraft:dialog"] || [])[id - 1]; d = e && e.data; } if (d) this.emit("dialog", d, "play"); break; }
      case CB.clear_dialog: this.emit("dialogClear"); break;
    }
  }
  readTags(r) { if (!this.tags) this.tags = {}; r.list(() => { const reg = r.str().replace("minecraft:", ""); const m = this.tags[reg] = {}; r.list(() => { const n = r.str(); m[n.replace("minecraft:", "")] = r.list(() => r.vi()); }); }); this.emit("tags"); }
  moveTo(e, x, y, z) { e.px = e.x; e.py = e.y; e.pz = e.z; e.tx = x; e.ty = y; e.tz = z; e.lerp = 3; }
  numFmt(r) { return r.opt(() => { const t = r.vi(); if (t === 0) return { blank: true }; if (t === 1) return { style: r.nbt() }; return { fixed: r.nbt() }; }); }
  boundChat(r) {
    const ct = r.vi(); let type = null;
    if (ct === 0) { // satır içi sohbet türü
      const dec = () => ({ key: r.str(), params: r.list(() => r.vi()), style: r.nbt() }); type = { chat: dec(), narration: dec() };
    } else { const e = (this.regs["minecraft:chat_type"] || [])[ct - 1]; type = e && e.data ? { chat: { key: e.data.chat.translation_key, params: e.data.chat.parameters, style: e.data.chat.style } } : null; }
    return { type, name: r.nbt(), target: r.opt(() => r.nbt()) };
  }
  decorate(b, content) {
    if (!b.type || !b.type.chat) return content;
    const ch = b.type.chat, names = ["sender", "target", "content"];
    const params = (ch.params || []).map(pp => { const n = typeof pp === "number" ? names[pp] : pp; return n === "sender" ? b.name : n === "target" ? (b.target || "") : content; });
    return Object.assign({ translate: ch.key, with: params }, ch.style || {});
  }
  onPlayerChat(r) {
    r.vi(); const sender = r.uuid(); r.vi(); const sig = r.opt(() => r.bytes(256));
    const content = r.str(); r.i64(); r.i64(); r.list(() => { const i = r.vi(); if (i === 0) r.bytes(256); });
    const unsigned = r.opt(() => r.nbt()); const fm = r.vi(); if (fm === 2) r.list(() => r.i64());
    const b = this.boundChat(r);
    if (sig) { this.chatPending++; if (this.chatPending > 64) { const n = this.chatPending; this.chatPending = 0; this.send(SB.chat_ack, w => w.vi(n)); } }
    this.emit("chat", this.decorate(b, unsigned || content));
  }
  onInfoUpdate(r) {
    const acts = r.u8();
    r.list(() => {
      const u = r.uuid(); let e = this.players.get(u); if (!e) { e = { uuid: u, name: "?", props: [], gm: 0, listed: false, ping: 0, display: null, order: 0 }; this.players.set(u, e); }
      if (acts & 1) { e.name = r.str(); e.props = r.list(() => ({ name: r.str(), value: r.str(), sig: r.opt(() => r.str()) })); }
      if (acts & 2) r.opt(() => { r.uuid(); r.i64(); r.barr(); r.barr(); });
      if (acts & 4) e.gm = r.vi();
      if (acts & 8) e.listed = r.bool();
      if (acts & 16) e.ping = r.vi();
      if (acts & 32) e.display = r.opt(() => r.nbt());
      if (acts & 64) e.order = r.vi();
      if (acts & 128) e.hat = r.bool();
    });
    this.emit("tab");
  }
  onBoss(r) {
    const u = r.uuid(), op = r.vi(); let b = this.bossbars.get(u);
    if (op === 0) { b = { name: r.nbt(), progress: r.f32(), color: r.vi(), overlay: r.vi(), flags: r.u8() }; this.bossbars.set(u, b); }
    else if (op === 1) this.bossbars.delete(u);
    else if (b) { if (op === 2) b.progress = r.f32(); else if (op === 3) b.name = r.nbt(); else if (op === 4) { b.color = r.vi(); b.overlay = r.vi(); } else if (op === 5) b.flags = r.u8(); }
    this.emit("boss");
  }
  readMeta(r) {
    const out = {};
    for (;;) {
      const idx = r.u8(); if (idx === 0xff) break;
      const t = r.vi(); let v;
      switch (t) {
        case 0: v = r.i8(); break; case 1: v = r.vi(); break; case 2: v = r.vl(); break; case 3: v = r.f32(); break; case 4: v = r.str(); break;
        case 5: v = r.nbt(); break; case 6: v = r.opt(() => r.nbt()); break; case 7: v = Items.readItem(r); break; case 8: v = r.bool(); break;
        case 9: v = [r.f32(), r.f32(), r.f32()]; break; case 10: v = r.pos(); break; case 11: v = r.opt(() => r.pos()); break; case 12: v = r.vi(); break;
        case 13: v = r.opt(() => r.uuid()); break; case 14: v = r.vi(); break; case 15: v = r.vi(); break;
        case 16: v = this.readParticle(r); break; case 17: v = r.list(() => this.readParticle(r)); break;
        case 18: v = [r.vi(), r.vi(), r.vi()]; break; case 19: v = r.vi(); break; case 20: v = r.vi(); break;
        case 21: case 22: case 23: case 24: case 25: case 26: case 27: case 28: case 29: case 30: case 31: case 32: v = r.vi(); break;
        case 33: v = r.opt(() => [r.str(), r.pos()]); break;
        case 34: v = r.vi(); if (v === 0) throw new Error("satır içi tablo"); break;
        case 35: case 36: case 37: case 38: v = r.vi(); break;
        case 39: v = [r.f32(), r.f32(), r.f32()]; break; case 40: v = [r.f32(), r.f32(), r.f32(), r.f32()]; break;
        case 41: v = Items.C.profile(r); break; case 42: case 43: v = r.vi(); break;
        default: throw new Error("bilinmeyen varlık verisi " + t);
      }
      out[idx] = v;
    }
    return out;
  }
  readParticle(r) {
    const t = r.vi(), name = this.reg.d.particles[t];
    switch (name) { // seçenekli parçacıklar
      case "block": case "block_marker": case "falling_dust": case "dust_pillar": case "block_crumble": return { name, state: r.vi() };
      case "dust": return { name, color: r.i32(), scale: r.f32() };
      case "dust_color_transition": return { name, from: r.i32(), to: r.i32(), scale: r.f32() };
      case "entity_effect": case "tinted_leaves": return { name, color: r.i32() };
      case "item": return { name, item: Items.readItem(r) };
      case "sculk_charge": return { name, roll: r.f32() };
      case "shriek": return { name, delay: r.vi() };
      case "flash": return { name, color: r.i32() };
      case "dragon_breath": case "effect": case "instant_effect": return { name, color: r.i32(), power: r.f32() };
      case "vibration": case "trail": throw new Error("parçacık " + name);
    }
    return { name };
  }

  // ------------------------------------------------------------ gönderimler
  chat(text) {
    text = text.trim(); if (!text) return;
    if (text[0] === "/") { this.send(SB.chat_command, w => w.str(text.slice(1))); return; }
    this.send(SB.chat, w => { w.str(text.slice(0, 256)).i64(BigInt(Date.now())).i64(0n).bool(false).vi(this.chatPending); w.u8(0).u8(0).u8(0).u8(0); });
    this.chatPending = 0;
  }
  movement(onGround, hcoll) {
    const p = this.p, f = (onGround ? 1 : 0) | (hcoll ? 2 : 0);
    const moved = this.lx !== p.x || this.ly !== p.y || this.lz !== p.z || ++this.posTick >= 20, rot = this.lyaw !== p.yaw || this.lpitch !== p.pitch;
    if (moved && rot) this.send(SB.move_player_pos_rot, w => w.f64(p.x).f64(p.y).f64(p.z).f32(p.yaw).f32(p.pitch).u8(f));
    else if (moved) this.send(SB.move_player_pos, w => w.f64(p.x).f64(p.y).f64(p.z).u8(f));
    else if (rot) this.send(SB.move_player_rot, w => w.f32(p.yaw).f32(p.pitch).u8(f));
    else if (this.lground !== onGround) this.send(SB.move_player_status_only, w => w.u8(f));
    if (moved) { this.lx = p.x; this.ly = p.y; this.lz = p.z; this.posTick = 0; }
    if (!isFinite(p.x + p.y + p.z)) console.error("NaN konum", p);
    this.lyaw = p.yaw; this.lpitch = p.pitch; this.lground = onGround;
  }
  input(flags) { if (flags !== this.lastInput) { this.lastInput = flags; this.send(SB.player_input, w => w.u8(flags)); } }
  sprint(on) { if (on !== this.sprinting) { this.sprinting = on; this.send(SB.player_command, w => w.vi(this.p.id).vi(on ? 1 : 2).vi(0)); } }
  // diyalog düğmesi (minecraft:dynamic/custom): kimlik + giriş alanlarının değerleri (NBT bileşik)
  clickAction(id, payload) {
    const c = this.conn; if (!c || c.closed) return;
    const pid = c.state === "config" ? 8 : SB.custom_click_action;
    const tag = payload ? Core.nbtCompound(payload) : new Uint8Array([0]);
    this.send(pid, w => { w.str(id); w.vi(tag.length); w.bytes(tag); });
  }
  tickEnd() { this.send(SB.client_tick_end); }
  setHeld(s) { this.held = s; this.send(SB.set_carried_item, w => w.i16(s)); this.emit("held"); }
  respawn() { this.send(SB.client_command, w => w.vi(0)); }
  attack(eid) { this.send(SB.attack, w => w.vi(eid)); }
  punch() { this.send(SB.punch); }
  interact(eid, hand, loc, sneak) { this.send(SB.interact, w => w.vi(eid).vi(hand).lpvec(loc[0], loc[1], loc[2]).bool(!!sneak)); }
  useItem(hand) { this.send(SB.use_item, w => w.vi(hand).vi(++this.seq).f32(this.p.yaw).f32(this.p.pitch)); }
  useItemOn(hand, x, y, z, face, cx, cy, cz) { this.send(SB.use_item_on, w => w.vi(hand).pos(x, y, z).vi(face).f32(cx).f32(cy).f32(cz).bool(false).bool(false).vi(++this.seq)); }
  digging(action, x, y, z, face) { this.send(SB.player_action, w => w.vi(action).pos(x, y, z).u8(face).vi(++this.seq)); }
  dropItem(all) { this.digging(all ? 3 : 4, 0, 0, 0, 0); }
  swapHands() { this.digging(6, 0, 0, 0, 0); }
  releaseUse() { this.digging(5, 0, 0, 0, 0); }
  closeScreen() { if (this.screen) { this.send(SB.container_close, w => w.vi(this.screen.id)); this.screen = null; this.emit("screen", null); } }
  openInventory() { this.send(SB.player_command, w => w.vi(this.p.id).vi(5).vi(0)); }
  // mode: 0 tıklama (btn 0 sol / 1 sağ), 1 shift, 2 sayı tuşu, 4 at, 6 çift
  click(cid, slot, btn, mode) {
    this.send(SB.container_click, w => { w.vi(cid).vi(this.stateId).i16(slot).i8(btn).vi(mode).vi(0); Items.writeHashed(w, null); });
  }
}

const Proto = { Client, CB, SB, PROTOCOL };
if (isNode) module.exports = Proto; else window.Proto = Proto;
})();
