// Tek dosya istemci: web/index.html + tüm JS/CSS + data/*.json → dist/PisanMobil.html
// Kullanım: node tools/build-html.js
const fs = require("fs"), path = require("path");
const W = path.join(__dirname, "../web"), OUT = path.join(__dirname, "../dist/PisanMobil.html");
let html = fs.readFileSync(path.join(W, "index.html"), "utf8");
const safe = s => s.replace(/<\/(script)/gi, "<\\/$1");
const data = {};
for (const f of fs.readdirSync(path.join(W, "data"))) data["data/" + f] = JSON.parse(fs.readFileSync(path.join(W, "data", f), "utf8"));
const shim = `window.PISAN_SINGLE = true; window.PISAN_DATA = ${safe(JSON.stringify(data))};
(function () { const f = window.fetch.bind(window); window.fetch = (u, o) => { const k = typeof u === "string" ? u.replace(/^\\.\\//, "") : ""; if (window.PISAN_DATA[k]) return Promise.resolve(new Response(JSON.stringify(window.PISAN_DATA[k]), { headers: { "Content-Type": "application/json" } })); return f(u, o); }; })();`;
html = html.replace(/<link rel="stylesheet" href="([^"]+)">/g, (m, h) => "<style>\n" + fs.readFileSync(path.join(W, h), "utf8") + "\n</style>");
let first = true;
html = html.replace(/<script src="([^"]+)"><\/script>/g, (m, s) => { const js = "<script>\n" + safe(fs.readFileSync(path.join(W, s), "utf8")) + "\n</script>"; if (first) { first = false; return "<script>\n" + shim + "\n</script>\n" + js; } return js; });
fs.mkdirSync(path.dirname(OUT), { recursive: true }); fs.writeFileSync(OUT, html);
console.log("dist/PisanMobil.html", (fs.statSync(OUT).size / 1048576).toFixed(2) + " MB");
