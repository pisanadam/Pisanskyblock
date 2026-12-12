// Node ile başsız istemci denemesi: node test/run.js host port isim [saniye]
const net = require("net"), path = require("path"), fs = require("fs");
global.atob = global.atob || (s => Buffer.from(s, "base64").toString("binary"));
const Core = require("../web/js/core.js"), W = require("../web/js/world.js"), { Client } = require("../web/js/proto.js");
const [host = "127.0.0.1", port = "25599", name = "PisanBot", secs = "20"] = process.argv.slice(2);
const regData = JSON.parse(fs.readFileSync(path.join(__dirname, "../web/data/reg.json")));
const reg = new W.Registry(regData), world = new W.World(reg);
const openTcp = (h, p) => new Promise((res, rej) => {
  const s = net.connect(+p, h, () => res(tcp)); s.setNoDelay(true);
  const tcp = { send: d => s.write(Buffer.from(d.buffer, d.byteOffset, d.length)), close: () => s.destroy(), onData: null, onClose: null };
  s.on("data", d => tcp.onData && tcp.onData(new Uint8Array(d.buffer, d.byteOffset, d.length)));
  s.on("close", () => tcp.onClose && tcp.onClose("soket kapandı")); s.on("error", rej);
});
const c = new Client({ reg, world, openTcp, name, uuid: Core.offlineUuid(name), viewDistance: 6 });
const stats = { chunks: 0, ents: 0, chat: [] };
world.listeners.push({ changed: () => { } });
c.on.log = m => console.log("[log]", m);
c.on.status = m => console.log("[durum]", m);
c.on.kick = m => console.log("[atıldı]", m);
c.on.closed = m => { console.log("[kapandı]", m); report(); process.exit(0); };
c.on.joined = () => console.log("[katıldı] eid", c.p.id, "boyut", c.dim.dim, c.dim.type);
c.on.spawned = () => console.log("[doğdu]", c.p.x.toFixed(2), c.p.y.toFixed(2), c.p.z.toFixed(2));
c.on.chat = t => { const s = Core.plain(t); stats.chat.push(s); console.log("[sohbet]", s); };
c.on.actionbar = t => console.log("[aksiyon]", Core.plain(t));
c.on.title = () => c.title && console.log("[başlık]", Core.plain(c.title.title || ""), "/", Core.plain(c.title.sub || ""));
c.on.entityAdd = e => stats.ents++;
c.on.screen = s => console.log("[ekran]", s && s.type, s && Core.plain(s.title));
c.on.inventory = () => { };
c.conn && 0;
c.connect(host, +port).catch(e => { console.log("bağlanamadı", e.message); process.exit(1); });
// oyun döngüsü: yerinde dur ama tick'leri gönder
setInterval(() => { if (c.loaded) { c.movement(true, false); c.tickEnd(); } }, 50);
let said = false;
setInterval(() => { if (c.loaded && !said) { said = true; c.chat("/list"); c.chat("merhaba pisan mobil"); } }, 3000);
function report() {
  let sec = 0, nonAir = 0; for (const ch of world.chunks.values()) for (const s of ch.sections) if (s) { sec++; }
  const px = Math.floor(c.p.x), py = Math.floor(c.p.y), pz = Math.floor(c.p.z);
  const below = []; for (let y = py; y > py - 4; y--) below.push(reg.name(world.get(px, y - 1, pz)));
  console.log("RAPOR chunk", world.chunks.size, "varlık", c.entities.size, "oyuncu", c.players.size, "envanter", c.inv.filter(Boolean).map(i => i.name + "x" + i.count).join(","));
  console.log("ayak altı", below.join(" > "), "can", c.p.health, "skor", [...c.objectives.values()].map(o => Core.plain(o.title) + ":" + o.scores.size).join(" "));
  console.log("takımlar", c.teams.size, "boss", c.bossbars.size, "tab", c.tabHeader ? Core.plain(c.tabHeader).slice(0, 60) : "-");
  const types = {}; for (const e of c.entities.values()) types[e.type] = (types[e.type] || 0) + 1; console.log("varlık türleri", JSON.stringify(types));
}
setTimeout(() => { report(); c.disconnect(); process.exit(0); }, +secs * 1000);
