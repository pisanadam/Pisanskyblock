// Pisan Mobil — çekirdek: bayt okuma/yazma, NBT, metin bileşenleri, SHA-1, AES-CFB8, RSA.
// Hepsi bu projede yazıldı; dış kütüphane yok.
"use strict";

const TE = new TextEncoder(), TD = new TextDecoder();

class Reader {
  constructor(u8, off = 0, end) { this.b = u8; this.o = off; this.e = end ?? u8.length; this.dv = new DataView(u8.buffer, u8.byteOffset, u8.byteLength); }
  left() { return this.e - this.o; }
  u8() { if (this.o >= this.e) throw new Error("EOF"); return this.b[this.o++]; }
  i8() { const v = this.u8(); return v > 127 ? v - 256 : v; }
  bool() { return this.u8() !== 0; }
  u16() { const v = this.dv.getUint16(this.o); this.o += 2; return v; }
  i16() { const v = this.dv.getInt16(this.o); this.o += 2; return v; }
  i32() { const v = this.dv.getInt32(this.o); this.o += 4; return v; }
  u32() { const v = this.dv.getUint32(this.o); this.o += 4; return v; }
  i64() { const v = this.dv.getBigInt64(this.o); this.o += 8; return v; }
  i64n() { const hi = this.dv.getInt32(this.o), lo = this.dv.getUint32(this.o + 4); this.o += 8; return hi * 4294967296 + lo; }
  f32() { const v = this.dv.getFloat32(this.o); this.o += 4; return v; }
  f64() { const v = this.dv.getFloat64(this.o); this.o += 8; return v; }
  vi() { let v = 0, s = 0, b; do { b = this.u8(); v |= (b & 0x7f) << s; s += 7; if (s > 35) throw new Error("varint"); } while (b & 0x80); return v | 0; }
  vl() { let v = 0n, s = 0n, b; do { b = this.u8(); v |= BigInt(b & 0x7f) << s; s += 7n; } while (b & 0x80); return BigInt.asIntN(64, v); }
  bytes(n) { if (n > this.left()) throw new Error("EOF"); const v = this.b.subarray(this.o, this.o + n); this.o += n; return v; }
  str() { return TD.decode(this.bytes(this.vi())); }
  barr() { return this.bytes(this.vi()); }
  uuid() { let s = ""; for (let i = 0; i < 16; i++) s += this.u8().toString(16).padStart(2, "0"); return s.slice(0, 8) + "-" + s.slice(8, 12) + "-" + s.slice(12, 16) + "-" + s.slice(16, 20) + "-" + s.slice(20); }
  pos() { const v = this.i64(); return [Number(v >> 38n), Number(BigInt.asIntN(12, v)), Number(BigInt.asIntN(26, v >> 12n))]; }
  opt(fn) { return this.bool() ? fn() : null; }
  list(fn) { const n = this.vi(); const a = new Array(n); for (let i = 0; i < n; i++) a[i] = fn(i); return a; }
  rest() { return this.bytes(this.left()); }
  // Ağ NBT'si (isimsiz kök) ve metin bileşeni
  nbt() { const t = this.u8(); if (t === 0) return null; return nbtPayload(this, t); }
  text() { return this.nbt(); }
  optText() { return this.bool() ? this.nbt() : null; }
  lpvec() { // LpVec3
    const lo = this.u8(); if (lo === 0) return [0, 0, 0];
    const mid = this.u8(), hi = this.u32();
    const buf = BigInt(hi) << 16n | BigInt(mid << 8) | BigInt(lo);
    let scale = BigInt(lo & 3);
    if (lo & 4) scale |= (BigInt(this.vi() >>> 0) << 2n);
    const un = v => Math.min(Number(v & 32767n), 32766) * 2 / 32766 - 1, sc = Number(scale);
    return [un(buf >> 3n) * sc, un(buf >> 18n) * sc, un(buf >> 33n) * sc];
  }
}

class Writer {
  constructor(n = 64) { this.b = new Uint8Array(n); this.o = 0; }
  need(n) { if (this.o + n > this.b.length) { const nb = new Uint8Array(Math.max(this.b.length * 2, this.o + n)); nb.set(this.b); this.b = nb; } }
  u8(v) { this.need(1); this.b[this.o++] = v & 255; return this; }
  bool(v) { return this.u8(v ? 1 : 0); }
  i8(v) { return this.u8(v); }
  u16(v) { return this.i16(v); }
  i16(v) { this.need(2); this.b[this.o++] = v >> 8 & 255; this.b[this.o++] = v & 255; return this; }
  i32(v) { this.need(4); new DataView(this.b.buffer).setInt32(this.o, v); this.o += 4; return this; }
  i64(v) { this.need(8); new DataView(this.b.buffer).setBigInt64(this.o, BigInt(v)); this.o += 8; return this; }
  f32(v) { this.need(4); new DataView(this.b.buffer).setFloat32(this.o, v); this.o += 4; return this; }
  f64(v) { this.need(8); new DataView(this.b.buffer).setFloat64(this.o, v); this.o += 8; return this; }
  vi(v) { v >>>= 0; do { let b = v & 0x7f; v >>>= 7; if (v) b |= 0x80; this.u8(b); } while (v); return this; }
  vl(v) { v = BigInt.asUintN(64, BigInt(v)); do { let b = Number(v & 0x7fn); v >>= 7n; if (v) b |= 0x80; this.u8(b); } while (v); return this; }
  bytes(a) { this.need(a.length); this.b.set(a, this.o); this.o += a.length; return this; }
  barr(a) { return this.vi(a.length).bytes(a); }
  str(s) { return this.barr(TE.encode(s)); }
  uuid(s) { const h = s.replace(/-/g, ""); for (let i = 0; i < 16; i++) this.u8(parseInt(h.substr(i * 2, 2), 16)); return this; }
  pos(x, y, z) { return this.i64((BigInt(x & 0x3ffffff) << 38n) | (BigInt(z & 0x3ffffff) << 12n) | BigInt(y & 0xfff)); }
  lpvec(x, y, z) {
    const m = Math.max(Math.abs(x), Math.abs(y), Math.abs(z));
    if (m < 3.051944088384301e-5) return this.u8(0);
    const scale = Math.ceil(m), partial = (scale & 3) !== scale, markers = partial ? (scale & 3) | 4 : scale;
    const pk = v => BigInt(Math.round((v / scale * 0.5 + 0.5) * 32766));
    const buf = BigInt(markers) | pk(x) << 3n | pk(y) << 18n | pk(z) << 33n;
    this.u8(Number(buf & 255n)); this.u8(Number(buf >> 8n & 255n)); this.i32(Number(BigInt.asIntN(32, buf >> 16n)));
    if (partial) this.vi(scale >> 2);
    return this;
  }
  out() { return this.b.subarray(0, this.o); }
}

// ---------------------------------------------------------------- NBT
function nbtPayload(r, t) {
  switch (t) {
    case 1: return r.i8();
    case 2: return r.i16();
    case 3: return r.i32();
    case 4: return Number(r.i64());
    case 5: return r.f32();
    case 6: return r.f64();
    case 7: { const n = r.i32(); return Array.from(r.bytes(n), v => v > 127 ? v - 256 : v); }
    case 8: { const n = r.u16(); return TD.decode(r.bytes(n)); }
    case 9: { const et = r.u8(), n = r.i32(), a = []; for (let i = 0; i < n; i++) a.push(nbtPayload(r, et)); return a; }
    case 10: { const o = {}; for (;;) { const ct = r.u8(); if (ct === 0) return o; const kn = r.u16(); const k = TD.decode(r.bytes(kn)); o[k] = nbtPayload(r, ct); } }
    case 11: { const n = r.i32(), a = []; for (let i = 0; i < n; i++) a.push(r.i32()); return a; }
    case 12: { const n = r.i32(), a = []; for (let i = 0; i < n; i++) a.push(Number(r.i64())); return a; }
  }
  throw new Error("nbt tag " + t);
}

// ---------------------------------------------------------------- metin bileşenleri
const COLORS = { black: "#000000", dark_blue: "#0000AA", dark_green: "#00AA00", dark_aqua: "#00AAAA", dark_red: "#AA0000", dark_purple: "#AA00AA", gold: "#FFAA00", gray: "#AAAAAA", dark_gray: "#555555", blue: "#5555FF", green: "#55FF55", aqua: "#55FFFF", red: "#FF5555", light_purple: "#FF55FF", yellow: "#FFFF55", white: "#FFFFFF" };
const LEGACY = "0123456789abcdef".split("").reduce((o, c, i) => (o[c] = Object.values(COLORS)[i], o), {});
let LANG = {};
function setLang(l) { LANG = l || {}; }

function fmt(key, args) {
  let s = LANG[key] ?? key, i = 0;
  return s.replace(/%(?:(\d+)\$)?([sd%])/g, (m, n, t) => t === "%" ? "%" : (args[n ? +n - 1 : i++] ?? ""));
}

// Bileşeni [{t,c,b,i,u,s,o}] parçalarına çevir (renk/biçim miras alınır)
function textRuns(comp, inh = {}, out = []) {
  if (comp == null) return out;
  if (typeof comp === "string" || typeof comp === "number") { legacyRuns(String(comp), inh, out); return out; }
  if (Array.isArray(comp)) { comp.forEach((c, i) => textRuns(c, i === 0 ? inh : inh, out)); return out; }
  const st = { ...inh };
  if (comp.color) st.c = COLORS[comp.color] || (comp.color[0] === "#" ? comp.color : st.c);
  for (const [k, f] of [["bold", "b"], ["italic", "i"], ["underlined", "u"], ["strikethrough", "s"], ["obfuscated", "o"]]) if (comp[k] !== undefined) st[f] = !!comp[k];
  if (comp.font) st.f = comp.font;
  let own = comp.text ?? comp[""];
  if (own === undefined && comp.translate) {
    const args = (comp.with || []).map(a => textRuns(a, {}).map(r => r.t).join(""));
    own = fmt(comp.translate, args);
    if (LANG[comp.translate] === undefined && comp.fallback) own = comp.fallback;
  }
  if (own === undefined && comp.keybind) own = comp.keybind.replace(/^key\./, "");
  if (own === undefined && comp.score) own = String(comp.score.value ?? "");
  if (own === undefined && comp.selector) own = comp.selector;
  if (own !== undefined) legacyRuns(String(own), st, out);
  if (comp.extra) for (const e of comp.extra) textRuns(e, st, out);
  return out;
}
function legacyRuns(s, st, out) {
  if (s.indexOf("§") < 0) { if (s) out.push({ ...st, t: s }); return; }
  let cur = { ...st }, buf = "";
  for (let i = 0; i < s.length; i++) {
    if (s[i] === "§" && i + 1 < s.length) {
      if (buf) { out.push({ ...cur, t: buf }); buf = ""; }
      const c = s[++i].toLowerCase();
      if (LEGACY[c]) cur = { ...st, c: LEGACY[c], b: false, i: false, u: false, s: false, o: false };
      else if (c === "l") cur.b = true; else if (c === "o") cur.i = true; else if (c === "n") cur.u = true; else if (c === "m") cur.s = true; else if (c === "k") cur.o = true;
      else if (c === "r") cur = { ...st };
      continue;
    }
    buf += s[i];
  }
  if (buf) out.push({ ...cur, t: buf });
}
function plain(comp) { return textRuns(comp).map(r => r.t).join(""); }
function esc(s) { return s.replace(/[&<>"]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;" }[c])); }
function html(comp, def = "#FFFFFF") {
  return textRuns(comp).map(r => {
    let st = "color:" + (r.c || def);
    if (r.b) st += ";font-weight:bold"; if (r.i) st += ";font-style:italic";
    const d = [r.u && "underline", r.s && "line-through"].filter(Boolean).join(" "); if (d) st += ";text-decoration:" + d;
    return `<span style="${st}">${esc(r.t).replace(/\n/g, "<br>")}</span>`;
  }).join("");
}

// ---------------------------------------------------------------- SHA-1 (Minecraft sunucu özeti için)
function sha1(parts) {
  let len = 0; for (const p of parts) len += p.length;
  const ml = len * 8, padded = new Uint8Array(((len + 9 + 63) >> 6) << 6);
  let o = 0; for (const p of parts) { padded.set(p, o); o += p.length; }
  padded[len] = 0x80; const dv = new DataView(padded.buffer);
  dv.setUint32(padded.length - 4, ml >>> 0); dv.setUint32(padded.length - 8, Math.floor(ml / 4294967296));
  let h0 = 0x67452301, h1 = 0xEFCDAB89, h2 = 0x98BADCFE, h3 = 0x10325476, h4 = 0xC3D2E1F0; const w = new Int32Array(80);
  for (let c = 0; c < padded.length; c += 64) {
    for (let i = 0; i < 16; i++) w[i] = dv.getInt32(c + i * 4);
    for (let i = 16; i < 80; i++) { const x = w[i - 3] ^ w[i - 8] ^ w[i - 14] ^ w[i - 16]; w[i] = x << 1 | x >>> 31; }
    let a = h0, b = h1, cc = h2, d = h3, e = h4;
    for (let i = 0; i < 80; i++) {
      const f = i < 20 ? (b & cc | ~b & d) + 0x5A827999 : i < 40 ? (b ^ cc ^ d) + 0x6ED9EBA1 : i < 60 ? (b & cc | b & d | cc & d) + 0x8F1BBCDC : (b ^ cc ^ d) + 0xCA62C1D6;
      const t = ((a << 5 | a >>> 27) + f + e + w[i]) | 0; e = d; d = cc; cc = b << 30 | b >>> 2; b = a; a = t;
    }
    h0 = h0 + a | 0; h1 = h1 + b | 0; h2 = h2 + cc | 0; h3 = h3 + d | 0; h4 = h4 + e | 0;
  }
  const out = new Uint8Array(20), odv = new DataView(out.buffer);
  [h0, h1, h2, h3, h4].forEach((h, i) => odv.setInt32(i * 4, h)); return out;
}
// Minecraft'ın işaretli onaltılık özeti
function mcHexDigest(d) {
  const neg = d[0] & 0x80; let b = d;
  if (neg) { b = Uint8Array.from(d, x => ~x & 255); for (let i = b.length - 1; i >= 0; i--) { b[i] = b[i] + 1 & 255; if (b[i] !== 0) break; } }
  let s = Array.from(b, x => x.toString(16).padStart(2, "0")).join("").replace(/^0+/, "");
  return (neg ? "-" : "") + (s || "0");
}

// ---------------------------------------------------------------- AES-128 (yalnız şifreleme yönü; CFB8 iki yön için de onu kullanır)
const AES = (() => {
  const S = new Uint8Array(256), T0 = new Uint32Array(256), T1 = new Uint32Array(256), T2 = new Uint32Array(256), T3 = new Uint32Array(256);
  const x2 = a => (a << 1 ^ (a & 0x80 ? 0x1b : 0)) & 255;
  let p = 1, q = 1;
  do {
    p = p ^ (p << 1) ^ (p & 0x80 ? 0x1b : 0); p &= 255;
    q ^= q << 1; q ^= q << 2; q ^= q << 4; q &= 255; if (q & 0x80) q ^= 0x09;
    const x = q ^ (q << 1 | q >> 7) ^ (q << 2 | q >> 6) ^ (q << 3 | q >> 5) ^ (q << 4 | q >> 4);
    S[p] = (x ^ 0x63) & 255;
  } while (p !== 1);
  S[0] = 0x63;
  for (let i = 0; i < 256; i++) {
    const s = S[i], s2 = x2(s), s3 = s2 ^ s;
    T0[i] = (s2 << 24 | s << 16 | s << 8 | s3) >>> 0;
    T1[i] = (T0[i] >>> 8 | T0[i] << 24) >>> 0; T2[i] = (T0[i] >>> 16 | T0[i] << 16) >>> 0; T3[i] = (T0[i] >>> 24 | T0[i] << 8) >>> 0;
  }
  function expand(key) {
    const w = new Uint32Array(44); let rc = 1;
    for (let i = 0; i < 4; i++) w[i] = (key[4 * i] << 24 | key[4 * i + 1] << 16 | key[4 * i + 2] << 8 | key[4 * i + 3]) >>> 0;
    for (let i = 4; i < 44; i++) {
      let t = w[i - 1];
      if (i % 4 === 0) { t = (S[t >>> 16 & 255] << 24 | S[t >>> 8 & 255] << 16 | S[t & 255] << 8 | S[t >>> 24]) ^ (rc << 24); rc = x2(rc); }
      w[i] = (w[i - 4] ^ t) >>> 0;
    }
    return w;
  }
  function enc(w, inp, out) {
    let a = (inp[0] << 24 | inp[1] << 16 | inp[2] << 8 | inp[3]) ^ w[0], b = (inp[4] << 24 | inp[5] << 16 | inp[6] << 8 | inp[7]) ^ w[1],
      c = (inp[8] << 24 | inp[9] << 16 | inp[10] << 8 | inp[11]) ^ w[2], d = (inp[12] << 24 | inp[13] << 16 | inp[14] << 8 | inp[15]) ^ w[3];
    let k = 4;
    for (let r = 1; r < 10; r++) {
      const a2 = T0[a >>> 24] ^ T1[b >>> 16 & 255] ^ T2[c >>> 8 & 255] ^ T3[d & 255] ^ w[k++];
      const b2 = T0[b >>> 24] ^ T1[c >>> 16 & 255] ^ T2[d >>> 8 & 255] ^ T3[a & 255] ^ w[k++];
      const c2 = T0[c >>> 24] ^ T1[d >>> 16 & 255] ^ T2[a >>> 8 & 255] ^ T3[b & 255] ^ w[k++];
      const d2 = T0[d >>> 24] ^ T1[a >>> 16 & 255] ^ T2[b >>> 8 & 255] ^ T3[c & 255] ^ w[k++];
      a = a2; b = b2; c = c2; d = d2;
    }
    const f = (x0, x1, x2_, x3, kw) => [(S[x0 >>> 24] ^ kw >>> 24) & 255, (S[x1 >>> 16 & 255] ^ kw >>> 16) & 255, (S[x2_ >>> 8 & 255] ^ kw >>> 8) & 255, (S[x3 & 255] ^ kw) & 255];
    out.set(f(a, b, c, d, w[40]), 0); out.set(f(b, c, d, a, w[41]), 4); out.set(f(c, d, a, b, w[42]), 8); out.set(f(d, a, b, c, w[43]), 12);
  }
  return { expand, enc };
})();

class CFB8 {
  constructor(key, decrypt) { this.w = AES.expand(key); this.iv = Uint8Array.from(key); this.tmp = new Uint8Array(16); this.dec = decrypt; this.buf = new Uint8Array(32); this.buf.set(this.iv); this.p = 0; }
  update(data) {
    // kaydırma yazmacı: buf[p..p+16] = geçerli IV; tampon dolunca başa kopyala (bayt başı kopya yok)
    const out = new Uint8Array(data.length), w = this.w, tmp = this.tmp; let buf = this.buf, p = this.p;
    for (let i = 0; i < data.length; i++) {
      AES.enc(w, buf.subarray(p, p + 16), tmp);
      const c = data[i], o = c ^ tmp[0]; out[i] = o;
      if (p + 17 > buf.length) { const nb = new Uint8Array(4096); nb.set(buf.subarray(p + 1, p + 16)); buf = nb; p = -1; }
      buf[p + 16] = this.dec ? c : o; p++;
    }
    this.buf = buf; this.p = p; return out;
  }
}

// ---------------------------------------------------------------- RSA (PKCS#1 v1.5 şifreleme, sunucunun açık anahtarıyla)
function derPublicKey(der) {
  // SubjectPublicKeyInfo → (n, e)
  let o = 0;
  const len = () => { let l = der[o++]; if (l & 0x80) { let n = l & 0x7f; l = 0; while (n--) l = l * 256 + der[o++]; } return l; };
  const big = (n) => { let v = 0n; for (let i = 0; i < n; i++) v = v << 8n | BigInt(der[o++]); return v; };
  o++; len(); o++; const al = len(); o += al; o++; len(); o++; // SEQ, AlgId, BIT STRING + 0
  o++; len(); o++; const nl = len(); const n = big(nl); o++; const el = len(); const e = big(el);
  return { n, e, k: Math.ceil(n.toString(16).length / 2) };
}
function modpow(b, e, m) { let r = 1n; b %= m; while (e > 0n) { if (e & 1n) r = r * b % m; b = b * b % m; e >>= 1n; } return r; }
function rsaEncrypt(key, msg) {
  const k = key.k, ps = new Uint8Array(k - 3 - msg.length);
  crypto.getRandomValues(ps); for (let i = 0; i < ps.length; i++) while (ps[i] === 0) ps[i] = (Math.random() * 255 | 0) + 1;
  const em = new Uint8Array(k); em[1] = 2; em.set(ps, 2); em.set(msg, 3 + ps.length);
  let m = 0n; for (const x of em) m = m << 8n | BigInt(x);
  let c = modpow(m, key.e, key.n), out = new Uint8Array(k);
  for (let i = k - 1; i >= 0; i--) { out[i] = Number(c & 255n); c >>= 8n; }
  return out;
}

// İsimden çevrimdışı UUID (OfflinePlayer:İsim → MD5 v3)
function md5(bytes) {
  const K = new Uint32Array(64).map((_, i) => Math.floor(Math.abs(Math.sin(i + 1)) * 4294967296));
  const R = [7, 12, 17, 22, 5, 9, 14, 20, 4, 11, 16, 23, 6, 10, 15, 21];
  const l = bytes.length, n = ((l + 8 >> 6) + 1) * 64, m = new Uint8Array(n); m.set(bytes); m[l] = 0x80;
  const dv = new DataView(m.buffer); dv.setUint32(n - 8, l * 8 >>> 0, true); dv.setUint32(n - 4, Math.floor(l * 8 / 4294967296), true);
  let a0 = 0x67452301, b0 = 0xefcdab89, c0 = 0x98badcfe, d0 = 0x10325476;
  for (let c = 0; c < n; c += 64) {
    let a = a0, b = b0, cc = c0, d = d0;
    for (let i = 0; i < 64; i++) {
      let f, g;
      if (i < 16) { f = b & cc | ~b & d; g = i; } else if (i < 32) { f = d & b | ~d & cc; g = (5 * i + 1) % 16; } else if (i < 48) { f = b ^ cc ^ d; g = (3 * i + 5) % 16; } else { f = cc ^ (b | ~d); g = 7 * i % 16; }
      const s = R[(i >> 4) * 4 + (i & 3)], t = d; d = cc; cc = b;
      const x = (a + f + K[i] + dv.getUint32(c + g * 4, true)) | 0; b = b + (x << s | x >>> (32 - s)) | 0; a = t;
    }
    a0 = a0 + a | 0; b0 = b0 + b | 0; c0 = c0 + cc | 0; d0 = d0 + d | 0;
  }
  const out = new Uint8Array(16), o = new DataView(out.buffer); [a0, b0, c0, d0].forEach((v, i) => o.setInt32(i * 4, v, true)); return out;
}
function offlineUuid(name) {
  const h = md5(TE.encode("OfflinePlayer:" + name)); h[6] = h[6] & 0x0f | 0x30; h[8] = h[8] & 0x3f | 0x80;
  const s = Array.from(h, x => x.toString(16).padStart(2, "0")).join("");
  return s.slice(0, 8) + "-" + s.slice(8, 12) + "-" + s.slice(12, 16) + "-" + s.slice(16, 20) + "-" + s.slice(20);
}

// ağ NBT'si (adsız kök) — düz nesne: metin → TAG_String, true/false → TAG_Byte, sayı → TAG_Float
function nbtCompound(obj) {
  const a = [], u16 = n => a.push(n >> 8 & 255, n & 255), str = t => { const b = TE.encode(t); u16(b.length); for (const x of b) a.push(x); };
  a.push(10);
  for (const k in obj) {
    const v = obj[k];
    if (typeof v === "boolean") { a.push(1); str(k); a.push(v ? 1 : 0); }
    else if (typeof v === "number") { a.push(5); str(k); const f = new DataView(new ArrayBuffer(4)); f.setFloat32(0, v); for (let i = 0; i < 4; i++) a.push(f.getUint8(i)); }
    else { a.push(8); str(k); str(String(v)); }
  }
  a.push(0); return Uint8Array.from(a);
}
const Core = { nbtCompound, Reader, Writer, TE, TD, textRuns, plain, html, esc, setLang, sha1, mcHexDigest, CFB8, AES, derPublicKey, rsaEncrypt, offlineUuid, md5, COLORS };
if (typeof module !== "undefined") module.exports = Core; else window.Core = Core;
