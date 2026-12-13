// Geliştirme köprüsü: APK'daki yerel köprünün Node eşi.
//  GET /...            → web/ altındaki dosyalar
//  WS  /tcp?host=&port= → ham TCP (Minecraft sunucusuna)
//  GET /mc/client.jar  → Mojang istemci jar'ı (önbellekten / indirilerek)
//  POST/GET /proxy?url= → HTTP vekil (Microsoft/Mojang uç noktaları, CORS olmadan)
// Kullanım: node test/devserver.js [port] [jarYolu]
const http = require("http"), net = require("net"), fs = require("fs"), path = require("path"), crypto = require("crypto"), https = require("https");
const PORT = +(process.argv[2] || 8765), JAR = process.argv[3] || path.join(__dirname, "../.cache/client.jar");
const ROOT = path.join(__dirname, "../web");
const MIME = { ".html": "text/html; charset=utf-8", ".js": "text/javascript; charset=utf-8", ".json": "application/json", ".png": "image/png", ".css": "text/css", ".jar": "application/java-archive", ".zip": "application/zip" };

const srv = http.createServer(async (req, res) => {
  const u = new URL(req.url, "http://x");
  try {
    if (u.pathname === "/mc/client.jar") {
      if (!fs.existsSync(JAR)) { res.writeHead(404); return res.end("jar yok"); }
      res.writeHead(200, { "Content-Type": MIME[".jar"], "Content-Length": fs.statSync(JAR).size }); return fs.createReadStream(JAR).pipe(res);
    }
    if (u.pathname === "/proxy") return proxy(req, res, u.searchParams.get("url"));
    if (u.pathname === "/mc/asset") return mcAsset(res, u.searchParams.get("p"));
    if (u.pathname === "/pack") return pack(res, u.searchParams.get("url"), u.searchParams.get("hash"));
    let f = path.normalize(path.join(ROOT, decodeURIComponent(u.pathname === "/" ? "/index.html" : u.pathname)));
    if (!f.startsWith(ROOT) || !fs.existsSync(f) || fs.statSync(f).isDirectory()) { res.writeHead(404); return res.end("yok"); }
    res.writeHead(200, { "Content-Type": MIME[path.extname(f)] || "application/octet-stream", "Cache-Control": "no-store" }); fs.createReadStream(f).pipe(res);
  } catch (e) { res.writeHead(500); res.end(String(e)); }
});
function proxy(req, res, url) {
  if (!/^https:\/\//.test(url || "")) { res.writeHead(400); return res.end("url"); }
  const chunks = []; req.on("data", c => chunks.push(c)); req.on("end", () => {
    const body = Buffer.concat(chunks), h = {};
    for (const k of ["content-type", "authorization", "accept", "x-xbl-contract-version"]) if (req.headers[k]) h[k] = req.headers[k];
    if (body.length) h["content-length"] = body.length;
    const go = (target, n) => {
      const r = https.request(target, { method: req.method, headers: h }, pr => {
        if ([301, 302, 307, 308].includes(pr.statusCode) && pr.headers.location && n < 5) { pr.resume(); return go(new URL(pr.headers.location, target).toString(), n + 1); }
        res.writeHead(pr.statusCode, { "Content-Type": pr.headers["content-type"] || "application/octet-stream", "Access-Control-Allow-Origin": "*" }); pr.pipe(res);
      });
      r.on("error", e => { res.writeHead(502); res.end(String(e)); }); if (body.length) r.write(body); r.end();
    };
    go(url, 0);
  });
}
// Mojang varlık dizini (sesler): sürüm json → asset index → resources.download.minecraft.net
const fetchBuf = (url, n = 0) => new Promise((ok, no) => https.get(url, r => {
  if ([301, 302, 307, 308].includes(r.statusCode) && n < 5) { r.resume(); return ok(fetchBuf(new URL(r.headers.location, url).toString(), n + 1)); }
  if (r.statusCode !== 200) { r.resume(); return no(new Error("HTTP " + r.statusCode)); }
  const p = []; r.on("data", c => p.push(c)); r.on("end", () => ok(Buffer.concat(p)));
}).on("error", no));
let assetIdx = null;
async function assetObjects() {
  if (assetIdx) return assetIdx;
  const dir = path.join(__dirname, "../.cache"); fs.mkdirSync(dir, { recursive: true });
  const fi = path.join(dir, "assets-26.3.json");
  if (!fs.existsSync(fi)) {
    const man = JSON.parse(await fetchBuf("https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"));
    const v = JSON.parse(await fetchBuf(man.versions.find(x => x.id === "26.3").url));
    fs.writeFileSync(fi, await fetchBuf(v.assetIndex.url));
  }
  return assetIdx = JSON.parse(fs.readFileSync(fi)).objects;
}
async function mcAsset(res, name) {
  try {
    if (!/^[a-z0-9_./-]+$/.test(name || "") || name.includes("..")) { res.writeHead(400); return res.end("ad"); }
    const o = (await assetObjects())[name]; if (!o) { res.writeHead(404); return res.end("yok"); }
    const dir = path.join(__dirname, "../.cache/objects"); fs.mkdirSync(dir, { recursive: true });
    const f = path.join(dir, o.hash);
    if (!fs.existsSync(f)) { const b = await fetchBuf("https://resources.download.minecraft.net/" + o.hash.slice(0, 2) + "/" + o.hash); if (crypto.createHash("sha1").update(b).digest("hex") !== o.hash) throw new Error("bozuk"); fs.writeFileSync(f, b); }
    res.writeHead(200, { "Content-Type": name.endsWith(".ogg") ? "audio/ogg" : "application/json", "Access-Control-Allow-Origin": "*" }); res.end(fs.readFileSync(f));
  } catch (e) { res.writeHead(502); res.end(String(e)); }
}
// Sunucu kaynak paketi: indir + sha1 ile önbellekle
function pack(res, url, hash) {
  const dir = path.join(__dirname, "../.cache/packs"); fs.mkdirSync(dir, { recursive: true });
  const f = path.join(dir, (hash && /^[0-9a-f]{40}$/.test(hash) ? hash : crypto.createHash("sha1").update(url).digest("hex")) + ".zip");
  if (fs.existsSync(f)) { res.writeHead(200, { "Content-Type": "application/zip" }); return fs.createReadStream(f).pipe(res); }
  const get = (target, n) => (target.startsWith("https") ? https : http).get(target, pr => {
    if ([301, 302, 307, 308].includes(pr.statusCode) && n < 5) { pr.resume(); return get(new URL(pr.headers.location, target).toString(), n + 1); }
    if (pr.statusCode !== 200) { res.writeHead(502); pr.resume(); return res.end("paket " + pr.statusCode); }
    const parts = []; pr.on("data", c => parts.push(c)); pr.on("end", () => { const b = Buffer.concat(parts); fs.writeFileSync(f, b); res.writeHead(200, { "Content-Type": "application/zip" }); res.end(b); });
  }).on("error", e => { res.writeHead(502); res.end(String(e)); });
  get(url, 0);
}
// ---------------------------------------------------------------- en küçük WebSocket sunucusu
srv.on("upgrade", (req, sock) => {
  const u = new URL(req.url, "http://x");
  if (u.pathname !== "/tcp") return sock.destroy();
  const k = req.headers["sec-websocket-key"]; const acc = crypto.createHash("sha1").update(k + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").digest("base64");
  sock.write("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + acc + "\r\n\r\n");
  sock.setNoDelay(true);
  const host = u.searchParams.get("host"), port = +u.searchParams.get("port");
  const tcp = new net.Socket(); tcp.setNoDelay(true); let open = false, pend = [];
  // Minecraft SRV kaydı (_minecraft._tcp.host) — yalnızca varsayılan portta ve alan adında
  const dial = (h, p) => tcp.connect(p, h);
  if (port === 25565 && !net.isIP(host)) { let done = false; const t = setTimeout(() => { if (!done) { done = true; dial(host, port); } }, 1500);
    require("dns").resolveSrv("_minecraft._tcp." + host, (e, r) => { if (done) return; done = true; clearTimeout(t); if (!e && r && r.length) dial(r[0].name, r[0].port); else dial(host, port); }); }
  else dial(host, port);
  tcp.on("connect", () => { open = true; pend.forEach(b => tcp.write(b)); pend = []; });
  const send = (op, data) => { const n = data.length; let h; if (n < 126) h = Buffer.from([0x80 | op, n]); else if (n < 65536) { h = Buffer.alloc(4); h[0] = 0x80 | op; h[1] = 126; h.writeUInt16BE(n, 2); } else { h = Buffer.alloc(10); h[0] = 0x80 | op; h[1] = 127; h.writeBigUInt64BE(BigInt(n), 2); } sock.write(Buffer.concat([h, data])); };
  tcp.on("data", d => send(2, d));
  tcp.on("close", () => { try { send(8, Buffer.alloc(0)); sock.end(); } catch (e) { } });
  tcp.on("error", e => { try { send(8, Buffer.from([0x03, 0xe8, ...Buffer.from(String(e.message).slice(0, 100))])); sock.end(); } catch (x) { } });
  let buf = Buffer.alloc(0);
  sock.on("data", d => {
    buf = Buffer.concat([buf, d]);
    while (buf.length >= 2) {
      const op = buf[0] & 15, masked = buf[1] & 0x80; let len = buf[1] & 127, o = 2;
      if (len === 126) { if (buf.length < 4) return; len = buf.readUInt16BE(2); o = 4; } else if (len === 127) { if (buf.length < 10) return; len = Number(buf.readBigUInt64BE(2)); o = 10; }
      const mk = masked ? buf.subarray(o, o + 4) : null; if (masked) o += 4;
      if (buf.length < o + len) return;
      const p = Buffer.from(buf.subarray(o, o + len)); if (mk) for (let i = 0; i < p.length; i++) p[i] ^= mk[i & 3];
      buf = buf.subarray(o + len);
      if (op === 8) { tcp.destroy(); sock.end(); return; }
      if (op === 9) { send(10, p); continue; }
      if (op === 2 || op === 0) { if (open) tcp.write(p); else pend.push(p); }
    }
  });
  sock.on("close", () => tcp.destroy()); sock.on("error", () => tcp.destroy());
});
srv.listen(PORT, "127.0.0.1", () => console.log("Pisan Mobil geliştirme köprüsü http://127.0.0.1:" + PORT));
