// Pisan Mobil — ağ: TCP (yerel köprü üzerinden), çerçeveleme, zlib, şifreleme, giriş akışı.
"use strict";
(function () {
const { Reader, Writer, CFB8, sha1, mcHexDigest, derPublicKey, rsaEncrypt } = (typeof module !== "undefined" ? require("./core.js") : window.Core);

// ---------------------------------------------------------------- zlib açıcı (RFC 1950/1951)
const LBASE = [3, 4, 5, 6, 7, 8, 9, 10, 11, 13, 15, 17, 19, 23, 27, 31, 35, 43, 51, 59, 67, 83, 99, 115, 131, 163, 195, 227, 258];
const LEXT = [0, 0, 0, 0, 0, 0, 0, 0, 1, 1, 1, 1, 2, 2, 2, 2, 3, 3, 3, 3, 4, 4, 4, 4, 5, 5, 5, 5, 0];
const DBASE = [1, 2, 3, 4, 5, 7, 9, 13, 17, 25, 33, 49, 65, 97, 129, 193, 257, 385, 513, 769, 1025, 1537, 2049, 3073, 4097, 6145, 8193, 12289, 16385, 24577];
const DEXT = [0, 0, 0, 0, 1, 1, 2, 2, 3, 3, 4, 4, 5, 5, 6, 6, 7, 7, 8, 8, 9, 9, 10, 10, 11, 11, 12, 12, 13, 13];
const CLORD = [16, 17, 18, 0, 8, 7, 9, 6, 10, 5, 11, 4, 12, 3, 13, 2, 14, 1, 15];
// Hızlı tablo: 9 bitlik doğrudan arama + uzun kodlar için ikinci düzey
function buildTable(lens, n) {
  const count = new Uint16Array(16), offs = new Uint16Array(16), sym = new Uint16Array(n);
  for (let i = 0; i < n; i++) count[lens[i]]++;
  count[0] = 0; for (let i = 1; i < 16; i++) offs[i] = offs[i - 1] + count[i - 1];
  for (let i = 0; i < n; i++) if (lens[i]) sym[offs[lens[i]]++] = i;
  return { count, sym };
}
function inflate(src, expected, raw) {
  let out = new Uint8Array(expected || src.length * 4), op = 0;
  let p = raw ? 0 : 2, bit = 0, bits = 0; // zlib başlığını atla (ham deflate için 0)
  const need = n => { while (bits < n) { bit |= (src[p++] | 0) << bits; bits += 8; } };
  const get = n => { need(n); const v = bit & ((1 << n) - 1); bit >>>= n; bits -= n; return v; };
  const grow = n => { if (op + n > out.length) { const nb = new Uint8Array(Math.max(out.length * 2, op + n)); nb.set(out); out = nb; } };
  const decode = t => {
    let code = 0, first = 0, index = 0;
    for (let len = 1; len < 16; len++) {
      code |= get(1); const c = t.count[len];
      if (code - c < first) return t.sym[index + (code - first)];
      index += c; first += c; first <<= 1; code <<= 1;
    }
    throw new Error("inflate kod");
  };
  let fixedL, fixedD;
  for (;;) {
    const final = get(1), type = get(2);
    if (type === 0) {
      bit = 0; bits = 0; const len = src[p] | src[p + 1] << 8; p += 4;
      grow(len); out.set(src.subarray(p, p + len), op); op += len; p += len;
    } else {
      let lt, dt;
      if (type === 1) {
        if (!fixedL) { const l = new Uint8Array(288); l.fill(8, 0, 144); l.fill(9, 144, 256); l.fill(7, 256, 280); l.fill(8, 280, 288); fixedL = buildTable(l, 288); fixedD = buildTable(new Uint8Array(30).fill(5), 30); }
        lt = fixedL; dt = fixedD;
      } else {
        const hl = get(5) + 257, hd = get(5) + 1, hc = get(4) + 4, cl = new Uint8Array(19);
        for (let i = 0; i < hc; i++) cl[CLORD[i]] = get(3);
        const ct = buildTable(cl, 19), ls = new Uint8Array(hl + hd);
        for (let i = 0; i < hl + hd;) {
          const s = decode(ct);
          if (s < 16) ls[i++] = s;
          else if (s === 16) { const prev = ls[i - 1]; for (let r = 3 + get(2); r > 0; r--) ls[i++] = prev; }
          else if (s === 17) i += 3 + get(3); else i += 11 + get(7);
        }
        lt = buildTable(ls.subarray(0, hl), hl); dt = buildTable(ls.subarray(hl), hd);
      }
      for (;;) {
        const s = decode(lt);
        if (s < 256) { if (op >= out.length) grow(1); out[op++] = s; }
        else if (s === 256) break;
        else {
          const li = s - 257, len = LBASE[li] + get(LEXT[li]), di = decode(dt), dist = DBASE[di] + get(DEXT[di]);
          grow(len); let from = op - dist;
          for (let k = 0; k < len; k++) out[op++] = out[from++];
        }
      }
    }
    if (final) break;
  }
  return out.subarray(0, op);
}
// zlib "stored" sıkıştırma: geçerli zlib akışı, eşzamanlı ve hızlı (küçük istemci paketleri için)
function deflateStored(d) {
  const blocks = Math.max(1, Math.ceil(d.length / 65535)), out = new Uint8Array(2 + d.length + blocks * 5 + 4);
  out[0] = 0x78; out[1] = 0x01; let o = 2;
  for (let i = 0; i < blocks; i++) {
    const s = i * 65535, len = Math.min(65535, d.length - s);
    out[o++] = i === blocks - 1 ? 1 : 0; out[o++] = len & 255; out[o++] = len >> 8; out[o++] = ~len & 255; out[o++] = ~len >> 8 & 255;
    out.set(d.subarray(s, s + len), o); o += len;
  }
  let a = 1, b = 0; for (let i = 0; i < d.length; i++) { a = (a + d[i]) % 65521; b = (b + a) % 65521; }
  out[o++] = b >> 8; out[o++] = b & 255; out[o++] = a >> 8; out[o++] = a & 255;
  return out;
}

// ---------------------------------------------------------------- bağlantı
class Connection {
  // tcp: { send(u8), close(), onData, onClose } — köprü (WebSocket) ya da test soketi
  constructor(tcp) {
    this.tcp = tcp; this.enc = null; this.dec = null; this.threshold = -1;
    this.buf = new Uint8Array(0); this.state = "handshake"; this.handlers = {}; this.closed = false;
    tcp.onData = d => this.feed(d);
    tcp.onClose = why => { if (!this.closed) { this.closed = true; this.onClose && this.onClose(why); } };
  }
  feed(d) {
    if (this.dec) d = this.dec.update(d);
    if (this.buf.length) { const nb = new Uint8Array(this.buf.length + d.length); nb.set(this.buf); nb.set(d, this.buf.length); d = nb; }
    let o = 0;
    while (o < d.length) {
      // uzunluk varint'i
      let len = 0, s = 0, q = o, ok = false;
      while (q < d.length) { const b = d[q++]; len |= (b & 0x7f) << s; s += 7; if (!(b & 0x80)) { ok = true; break; } if (s > 21) throw new Error("çerçeve"); }
      if (!ok || q + len > d.length) break;
      const frame = d.subarray(q, q + len); o = q + len;
      try { this.frame(frame); } catch (e) { console.error("paket hatası", e); this.onError && this.onError(e); }
      if (this.closed) return;
    }
    this.buf = o < d.length ? d.slice(o) : new Uint8Array(0);
  }
  frame(f) {
    let r = new Reader(f);
    if (this.threshold >= 0) {
      const dl = r.vi();
      if (dl !== 0) { const raw = inflate(f.subarray(r.o), dl); r = new Reader(raw); }
    }
    const id = r.vi();
    const h = this.handlers[this.state];
    if (h) h(id, r);
  }
  send(id, fill) {
    const w = new Writer(64); w.vi(id); if (fill) fill(w);
    let body = w.out();
    if (this.threshold >= 0) {
      const w2 = new Writer(body.length + 8);
      if (body.length >= this.threshold) { w2.vi(body.length); w2.bytes(deflateStored(body)); } else { w2.vi(0); w2.bytes(body); }
      body = w2.out();
    }
    const w3 = new Writer(body.length + 5); w3.vi(body.length); w3.bytes(body);
    let out = w3.out();
    if (this.enc) out = this.enc.update(out);
    this.tcp.send(out);
  }
  enableEncryption(secret) { this.enc = new CFB8(secret, false); this.dec = new CFB8(secret, true); }
  close() { this.closed = true; try { this.tcp.close(); } catch (e) { } }
}

const Net = { inflate, deflateStored, Connection };
if (typeof module !== "undefined") module.exports = Net; else window.Net = Net;
})();
