// Pisan Mobil — oyuncu hareketi: vanilla LivingEntity/LocalPlayer kurallarının sadeleştirilmiş, Grim ile uyumlu kopyası.
// Her tick (50 ms): girdi → hız → çarpışmalı hareket → sürtünme/yerçekimi → sunucuya konum.
"use strict";
(function () {
const SLIP = { ice: 0.98, packed_ice: 0.98, frosted_ice: 0.98, blue_ice: 0.989, slime_block: 0.8 };
const SPEED_FACTOR = { soul_sand: 0.4, honey_block: 0.4 };
const JUMP_FACTOR = { honey_block: 0.5 };
const CLIMB = new Set(["ladder", "vine", "scaffolding", "twisting_vines", "twisting_vines_plant", "weeping_vines", "weeping_vines_plant", "cave_vines", "cave_vines_plant"]);
const EPS = 1e-7;

class Player {
  constructor(world, reg, client) {
    this.w = world; this.reg = reg; this.c = client;
    this.px = 0; this.py = 0; this.pz = 0; this.onGround = false; this.hcoll = false; this.vcoll = false;
    this.sneaking = false; this.sprinting = false; this.jumpDelay = 0; this.fallDist = 0; this.inWater = false; this.inLava = false;
    this.lastJumpPress = 0; this.flyToggle = 0; this.eye = 1.62;
    client.on.teleport = () => { const p = client.p; this.px = p.x; this.py = p.y; this.pz = p.z; this.fallDist = 0; };
  }
  attr(name, def) {
    const a = this.c.p.attrs[name]; if (!a) return def;
    let base = a.base; const mods = a.mods.filter(m => m.id !== "minecraft:sprinting");
    for (const m of mods) if (m.op === 0) base += m.amount;
    let v = base; for (const m of mods) if (m.op === 1) v += base * m.amount;
    for (const m of mods) if (m.op === 2) v *= 1 + m.amount;
    return v;
  }
  eyeHeight() { return this.eye; }
  height() { return this.sneaking && !this.c.p.flying ? 1.5 : 1.8; }
  blockName(x, y, z) { const st = this.w.get(x, y, z); return st ? this.reg.blocks[this.reg.blockOf[st]][0] : "air"; }
  // çarpışma kutuları (dünya koordinatı) — bölge içindeki tüm blok kutuları
  collect(x0, y0, z0, x1, y1, z1) {
    const out = [];
    for (let x = Math.floor(x0); x <= Math.floor(x1); x++) for (let z = Math.floor(z0); z <= Math.floor(z1); z++) {
      if (!this.w.loaded(x, z)) { out.push([x, -1e4, z, x + 1, 1e4, z + 1]); continue; } // yüklenmemiş: duvar
      for (let y = Math.floor(y0) - 1; y <= Math.floor(y1); y++) {
        const st = this.w.get(x, y, z); if (!st) continue;
        const b = this.reg.boxes(st); if (!b || !b.length) continue;
        for (let i = 0; i < b.length; i += 6) out.push([x + b[i], y + b[i + 1], z + b[i + 2], x + b[i + 3], y + b[i + 4], z + b[i + 5]]);
      }
    }
    return out;
  }
  // vanilla Shapes.collide: tek eksende izin verilen hareket
  static clip(boxes, bb, axis, d) {
    if (Math.abs(d) < EPS) return 0;
    const a1 = (axis + 1) % 3, a2 = (axis + 2) % 3;
    for (const b of boxes) {
      if (b[a1 + 3] <= bb[a1] + EPS || b[a1] >= bb[a1 + 3] - EPS || b[a2 + 3] <= bb[a2] + EPS || b[a2] >= bb[a2 + 3] - EPS) continue;
      if (d > 0 && b[axis] >= bb[axis + 3] - EPS) d = Math.min(d, b[axis] - bb[axis + 3]);
      else if (d < 0 && b[axis + 3] <= bb[axis] + EPS) d = Math.max(d, b[axis + 3] - bb[axis]);
    }
    return d;
  }
  static move(bb, axis, d) { bb[axis] += d; bb[axis + 3] += d; }
  collideAll(bb, dx, dy, dz) {
    const boxes = this.collect(Math.min(bb[0], bb[0] + dx) - 0.01, Math.min(bb[1], bb[1] + dy) - 0.01, Math.min(bb[2], bb[2] + dz) - 0.01,
      Math.max(bb[3], bb[3] + dx) + 0.01, Math.max(bb[4], bb[4] + dy) + 0.01, Math.max(bb[5], bb[5] + dz) + 0.01);
    const b = bb.slice();
    dy = Player.clip(boxes, b, 1, dy); Player.move(b, 1, dy);
    if (Math.abs(dx) < Math.abs(dz)) { dz = Player.clip(boxes, b, 2, dz); Player.move(b, 2, dz); dx = Player.clip(boxes, b, 0, dx); Player.move(b, 0, dx); }
    else { dx = Player.clip(boxes, b, 0, dx); Player.move(b, 0, dx); dz = Player.clip(boxes, b, 2, dz); Player.move(b, 2, dz); }
    return [dx, dy, dz, b];
  }
  bbox(x, y, z) { const h = this.height(); return [x - 0.3, y, z - 0.3, x + 0.3, y + h, z + 0.3]; }
  // Entity.move: basamak çıkma dahil
  moveEntity(dx, dy, dz) {
    const p = this.c.p; let bb = this.bbox(p.x, p.y, p.z);
    // eğilirken kenardan düşmeme (maybeBackOffFromEdge)
    if (this.sneaking && this.onGround && dy <= 0 && !p.flying) {
      const free = (ox, oz) => this.collect(bb[0] + ox, bb[1] - 0.6, bb[2] + oz, bb[3] + ox, bb[1], bb[5] + oz).every(b => !(b[3] > bb[0] + ox && b[0] < bb[3] + ox && b[5] > bb[2] + oz && b[2] < bb[5] + oz && b[4] > bb[1] - 0.6 && b[1] < bb[1]));
      const st = 0.05;
      while (dx !== 0 && free(dx, 0)) dx = Math.abs(dx) < st ? 0 : dx - Math.sign(dx) * st;
      while (dz !== 0 && free(0, dz)) dz = Math.abs(dz) < st ? 0 : dz - Math.sign(dz) * st;
      while (dx !== 0 && dz !== 0 && free(dx, dz)) { dx = Math.abs(dx) < st ? 0 : dx - Math.sign(dx) * st; dz = Math.abs(dz) < st ? 0 : dz - Math.sign(dz) * st; }
    }
    let [mx, my, mz, nb] = this.collideAll(bb, dx, dy, dz);
    const step = this.attr("step_height", 0.6);
    const groundish = this.onGround || (my !== dy && dy < 0);
    let stepped = false;
    if (step > 0 && groundish && (Math.abs(mx - dx) > EPS || Math.abs(mz - dz) > EPS)) {
      // vanilla: yukarı → yatay → aşağı; daha uzağa gidiyorsa onu kullan
      const up = this.collideAll(bb, 0, step, 0), h = this.collideAll(up[3], dx, 0, dz), down = this.collideAll(h[3], 0, -up[1] + Math.min(0, dy), 0);
      if (h[0] * h[0] + h[2] * h[2] > mx * mx + mz * mz + EPS) { mx = h[0]; mz = h[2]; my = up[1] + down[1]; nb = down[3]; stepped = true; }
    }
    this.hcoll = Math.abs(mx - dx) > EPS || Math.abs(mz - dz) > EPS;
    this.vcoll = stepped || Math.abs(my - dy) > EPS;
    this.onGround = stepped || (this.vcoll && dy < 0);
    p.x = (nb[0] + nb[3]) / 2; p.y = nb[1]; p.z = (nb[2] + nb[5]) / 2;
    if (Math.abs(mx - dx) > EPS) p.vx = 0;
    if (Math.abs(mz - dz) > EPS) p.vz = 0;
    if (this.vcoll) {
      const below = this.blockName(Math.floor(p.x), Math.floor(p.y - 0.2), Math.floor(p.z));
      if (below === "slime_block" && dy < 0 && !this.sneaking) p.vy = -p.vy; else p.vy = 0;
    }
    if (this.onGround) { if (this.fallDist > 0) this.fallDist = 0; } else if (my < 0) this.fallDist -= my;
  }
  fluidAt(bb) {
    let water = false, lava = false;
    for (let x = Math.floor(bb[0]); x <= Math.floor(bb[3] - EPS); x++) for (let y = Math.floor(bb[1]); y <= Math.floor(bb[4] - EPS); y++) for (let z = Math.floor(bb[2]); z <= Math.floor(bb[5] - EPS); z++) {
      const st = this.w.get(x, y, z); if (!st) continue;
      const n = this.reg.blocks[this.reg.blockOf[st]][0];
      if (this.reg.lava(st)) lava = true;
      else if (this.reg.fluid(st) || n === "bubble_column" || this.reg.props(st).waterlogged === "true" || n === "kelp" || n === "kelp_plant" || n === "seagrass" || n === "tall_seagrass") water = true;
    }
    return { water, lava };
  }
  moveRelative(speed, fx, fz) {
    const p = this.c.p; let l = fx * fx + fz * fz; if (l < EPS) return;
    if (l > 1) { l = Math.sqrt(l); fx /= l; fz /= l; }
    fx *= speed; fz *= speed;
    const s = Math.sin(p.yaw * Math.PI / 180), c = Math.cos(p.yaw * Math.PI / 180);
    // Minecraft: x = strafe*cos - forward*sin ; z = forward*cos + strafe*sin  (strafe: sol = +)
    p.vx += fx * c - fz * s; p.vz += fz * c + fx * s;
  }
  // in: {fwd: -1..1, strafe: -1..1 (sol +), jump, sneak, sprint}
  tick(inp) {
    const c = this.c, p = c.p;
    this.px = p.x; this.py = p.y; this.pz = p.z;
    if (!c.loaded || p.dead) { c.movement(this.onGround, false); return; }
    if (!this.w.loaded(Math.floor(p.x), Math.floor(p.z))) { c.movement(this.onGround, false); return; }
    const wasGround = this.onGround;
    let fwd = inp.fwd || 0, strafe = inp.strafe || 0;
    const sneakWanted = !!inp.sneak && !p.flying;
    // eğilme: tavan varsa kalk(a)ma
    if (!sneakWanted && this.sneaking) { const bb = this.bbox(p.x, p.y, p.z); bb[4] = bb[1] + 1.8; if (this.collect(bb[0], bb[1], bb[2], bb[3], bb[4], bb[5]).some(b => b[3] > bb[0] && b[0] < bb[3] && b[5] > bb[2] && b[2] < bb[5] && b[4] > bb[1] + 1.5 && b[1] < bb[4])) { } else this.sneaking = false; }
    else this.sneaking = sneakWanted;
    this.eye += ((this.sneaking ? 1.27 : 1.62) - this.eye) * 0.5;
    // girdi: LocalPlayer -> 0.98 ve eğilme yavaşlatması
    if (this.sneaking) { const f = this.attr("sneaking_speed", 0.3); fwd *= f; strafe *= f; }
    const using = !!inp.using; if (using) { fwd *= 0.2; strafe *= 0.2; }
    fwd *= 0.98; strafe *= 0.98;
    // koşma
    const canSprint = p.food > 6 || p.canFly;
    if (inp.sprint && fwd > 0.8 * 0.98 * (this.sneaking ? 0.3 : 1) && canSprint && !this.sneaking && !using && !this.hcoll) this.sprinting = true;
    if (this.sprinting && (fwd <= 0.0001 || this.hcoll || !canSprint || this.sneaking || using)) this.sprinting = false;
    c.sprint(this.sprinting);
    // uçma: zıplamaya çift dokunma
    if (inp.jumpPressed && p.canFly) { const now = performance.now(); if (now - this.lastJumpPress < 300) { p.flying = !p.flying; c.send(Proto.SB.player_abilities, w => w.i8(p.flying ? 2 : 0)); } this.lastJumpPress = now; }
    if (p.flying && this.onGround && p.gameMode !== 3) { /* yere değince creative'de uçma devam eder */ }
    // player_input bayrakları
    c.input((inp.fwd > 0 ? 1 : 0) | (inp.fwd < 0 ? 2 : 0) | (inp.strafe > 0 ? 4 : 0) | (inp.strafe < 0 ? 8 : 0) | (inp.jump ? 16 : 0) | (inp.sneak ? 32 : 0) | (inp.sprint ? 64 : 0));

    const bb = this.bbox(p.x, p.y, p.z), fl = this.fluidAt([bb[0] + 0.001, bb[1] + 0.001, bb[2] + 0.001, bb[3] - 0.001, bb[4] - 0.001, bb[5] - 0.001]);
    this.inWater = fl.water; this.inLava = fl.lava;
    if (this.jumpDelay > 0) this.jumpDelay--;
    const grav = this.attr("gravity", 0.08);
    const feet = this.blockName(Math.floor(p.x), Math.floor(p.y), Math.floor(p.z));
    if (feet === "cobweb") { fwd *= 0.25; strafe *= 0.25; }

    if (p.flying) {
      const fs = (p.flySpeed || 0.05) * (this.sprinting || inp.sprint ? 2 : 1);
      if (inp.jump) p.vy += fs * 3; if (inp.sneak) p.vy -= fs * 3;
      this.moveRelative(fs, strafe, fwd);
      this.moveEntity(p.vx, p.vy, p.vz);
      p.vx *= 0.91; p.vz *= 0.91; p.vy *= 0.6;
      if (this.onGround && p.gameMode !== 3) { p.flying = false; c.send(Proto.SB.player_abilities, w => w.i8(0)); }
    } else if (this.inWater || this.inLava) {
      if (inp.jump) p.vy += 0.04;
      const y0 = p.y;
      if (this.inWater) {
        let drag = this.sprinting ? 0.9 : 0.8, sp = 0.02;
        const ds = Math.min(3, this.attr("water_movement_efficiency", 0)); if (ds > 0) { drag += (0.546 - drag) * ds; sp += (this.attr("movement_speed", 0.1) - sp) * ds; }
        this.moveRelative(sp, strafe, fwd); this.moveEntity(p.vx, p.vy, p.vz);
        if (this.hcoll && this.onClimbable()) p.vy = 0.2;
        p.vx *= drag; p.vy *= 0.8; p.vz *= drag; p.vy -= grav / 16;
      } else {
        this.moveRelative(0.02, strafe, fwd); this.moveEntity(p.vx, p.vy, p.vz);
        p.vx *= 0.5; p.vy *= 0.5; p.vz *= 0.5; p.vy -= grav / 4;
      }
      // kenardan çıkma
      if (this.hcoll && this.free(p.vx, p.vy + 0.6 - p.y + y0, p.vz)) p.vy = 0.3;
      this.fallDist = 0;
    } else {
      // zıplama
      if (inp.jump && this.onGround && this.jumpDelay === 0) {
        const jf = JUMP_FACTOR[feet] || JUMP_FACTOR[this.blockName(Math.floor(p.x), Math.floor(p.y - 0.5), Math.floor(p.z))] || 1;
        let j = this.attr("jump_strength", 0.42) * jf;
        const jb = this.effect("jump_boost"); if (jb) j += 0.1 * (jb.amp + 1);
        p.vy = Math.max(j, p.vy);
        if (this.sprinting) { const r = p.yaw * Math.PI / 180; p.vx -= Math.sin(r) * 0.2; p.vz += Math.cos(r) * 0.2; }
        this.jumpDelay = 10;
      }
      if (!inp.jump) this.jumpDelay = 0;
      const under = this.blockName(Math.floor(p.x), Math.floor(p.y - 0.5000001), Math.floor(p.z));
      const slip = this.onGround ? (SLIP[under] || 0.6) : 1;
      const fr = slip * 0.91;
      let speed;
      if (this.onGround) { speed = this.attr("movement_speed", 0.1) * (this.sprinting ? 1.3 : 1) * (0.21600002 / (slip * slip * slip)); }
      else speed = this.sprinting ? 0.025999999 : 0.02;
      this.moveRelative(speed, strafe, fwd);
      // merdiven
      const climb = this.onClimbable();
      if (climb) {
        p.vx = Math.max(-0.15, Math.min(0.15, p.vx)); p.vz = Math.max(-0.15, Math.min(0.15, p.vz));
        p.vy = Math.max(p.vy, -0.15); if (p.vy < 0 && this.sneaking && feet !== "scaffolding") p.vy = 0;
        this.fallDist = 0;
      }
      const sf = SPEED_FACTOR[under] || SPEED_FACTOR[feet] || 1;
      let vx = p.vx, vz = p.vz;
      if (feet === "cobweb") { vx *= 0.25; vz *= 0.25; p.vy *= 0.05; }
      this.moveEntity(vx, p.vy, vz);
      if (feet === "cobweb") { p.vx = 0; p.vy = 0; p.vz = 0; }
      if ((this.hcoll || inp.jump) && climb) p.vy = 0.2;
      // yerçekimi + sürtünme
      const lev = this.effect("levitation");
      if (lev) p.vy += (0.05 * (lev.amp + 1) - p.vy) * 0.2;
      else { const sl = this.effect("slow_falling"); p.vy -= sl && p.vy <= 0 ? Math.min(grav, 0.01) : grav; }
      p.vy *= 0.98; p.vx *= fr * sf; p.vz *= fr * sf;
    }
    if (Math.abs(p.vx) < 0.003) p.vx = 0; if (Math.abs(p.vy) < 0.003) p.vy = 0; if (Math.abs(p.vz) < 0.003) p.vz = 0;
    this.stepSounds(wasGround);
    c.movement(this.onGround, this.hcoll);
  }
  // vanilla: yürünen yol × 0.6 her 1 birimde bir adım sesi; düşüşte iniş sesi
  stepSounds(wasGround) {
    const S = window.App && App.sound, p = this.c.p; if (!S || p.flying || this.inWater || this.inLava) { this.lastFall = this.fallDist; return; }
    const under = () => { let st = this.w.get(Math.floor(p.x), Math.floor(p.y - 0.2), Math.floor(p.z)); if (!st) st = this.w.get(Math.floor(p.x), Math.floor(p.y - 1.2), Math.floor(p.z)); return st; };
    if (this.onGround && !wasGround && (this.lastFall || 0) > 1.5) { const st = under(); if (st) S.block("fall", st, p.x, p.y, p.z); }
    this.lastFall = this.fallDist;
    const d = Math.hypot(p.x - this.px, p.z - this.pz);
    this.walkDist = (this.walkDist || 0) + d * 0.6; if (this.nextStep === undefined) this.nextStep = 1;
    if (this.walkDist > this.nextStep && this.onGround) { const st = under(); if (st) { this.nextStep = this.walkDist + 1; S.block("step", st, p.x, p.y, p.z); } }
  }
  free(dx, dy, dz) { const p = this.c.p, bb = this.bbox(p.x + dx, p.y + dy, p.z + dz); return !this.collect(bb[0], bb[1], bb[2], bb[3], bb[4], bb[5]).some(b => b[3] > bb[0] && b[0] < bb[3] && b[4] > bb[1] && b[1] < bb[4] && b[5] > bb[2] && b[2] < bb[5]); }
  onClimbable() { const p = this.c.p; return CLIMB.has(this.blockName(Math.floor(p.x), Math.floor(p.y), Math.floor(p.z))); }
  effect(name) { const id = this.reg.d.mobEffects.indexOf(name); return id >= 0 ? this.c.p.effects.get(id) : null; }
}
window.Physics = { Player };
})();
