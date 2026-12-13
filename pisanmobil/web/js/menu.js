// Pisan Mobil — ana menü: bizim sunucular (canlı durum), çevrimdışı ad / Microsoft hesabı, ayarlar.
"use strict";
(function () {
const SERVERS = [
  { name: "Pisan Games", host: "Pisangames.exaroton.me", port: 25565, desc: "Lobi • Arcade • PvP • Strike • Roket Lig" },
];
if (/[?&]dev=1/.test(location.search)) SERVERS.push({ name: "Yerel test (Arcade)", host: "127.0.0.1", port: 25599, desc: "Geliştirme sunucusu" });
const CSS = `
#menu { position: fixed; inset: 0; z-index: 40; display: none; flex-direction: column; align-items: center; overflow-y: auto; padding: 18px 12px 30px; box-sizing: border-box;
  background: #2a2117 url() repeat; background-size: 64px; image-rendering: pixelated; font-family: system-ui, sans-serif; color: #fff; }
#menu.open { display: flex; }
#menu .logo { font: 900 clamp(30px, 8vw, 54px)/1 system-ui; letter-spacing: 4px; color: #ffcf3a; text-shadow: 4px 4px 0 #5a3d00, 0 0 24px rgba(255,200,60,.35); margin: 8px 0 2px; }
#menu .sub { color: #e8d9b0; margin-bottom: 16px; font-size: 14px; }
#menu .card { width: min(560px, 100%); background: rgba(0,0,0,.55); border: 2px solid #000; box-shadow: inset 0 0 0 2px #5b5b5b; padding: 12px; margin-bottom: 12px; box-sizing: border-box; }
#menu .srv { display: flex; gap: 12px; align-items: center; padding: 8px; cursor: pointer; border: 2px solid transparent; }
#menu .srv:hover, #menu .srv.sel { border-color: #fff; background: rgba(255,255,255,.06); }
#menu .srv img, #menu .srv .ic { width: 56px; height: 56px; image-rendering: pixelated; background: #333; flex: none; }
#menu .srv .t { flex: 1; min-width: 0; }
#menu .srv .n { font-weight: 800; font-size: 17px; }
#menu .srv .m { font-size: 13px; line-height: 1.35; color: #aaa; margin-top: 3px; white-space: pre-wrap; overflow: hidden; }
#menu .srv .p { font-size: 13px; color: #aaa; text-align: right; flex: none; }
#menu .row { display: flex; gap: 8px; align-items: center; flex-wrap: wrap; }
#menu input[type=text] { flex: 1; min-width: 140px; font: 16px system-ui; padding: 10px; background: #000; color: #fff; border: 2px solid #a0a0a0; }
#menu button { font: 700 15px system-ui; padding: 11px 16px; border: 2px solid #000; background: #6b6b6b; color: #fff; box-shadow: inset -2px -3px 0 #3c3c3c, inset 2px 2px 0 #a5a5a5; cursor: pointer; }
#menu button.go { background: #3f8f2f; box-shadow: inset -2px -3px 0 #1f5a14, inset 2px 2px 0 #73c75e; min-width: 160px; font-size: 17px; }
#menu .acc { display: flex; align-items: center; gap: 10px; }
#menu .acc canvas { width: 40px; height: 40px; image-rendering: pixelated; background: #333; }
#menu .code { font: 800 30px monospace; letter-spacing: 4px; color: #ffcf3a; user-select: text; -webkit-user-select: text; }
#menu .note { font-size: 13px; color: #bbb; }
#menu .err { color: #ff7b7b; font-size: 14px; }
#menu label { font-size: 14px; }
`;
const $ = (t, cls, html) => { const e = document.createElement(t); if (cls) e.className = cls; if (html !== undefined) e.innerHTML = html; return e; };
const esc = s => String(s).replace(/[&<>]/g, c => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;" })[c]);
const store = { get(k, d) { try { const v = localStorage.getItem("pisanmobil." + k); return v === null ? d : JSON.parse(v); } catch (e) { return d; } }, set(k, v) { try { localStorage.setItem("pisanmobil." + k, JSON.stringify(v)); } catch (e) { } } };

// Sunucu durumu (liste pingi): el sıkışma → durum isteği → JSON
async function ping(host, port) {
  const tcp = await Bridge.openTcp(host, port), c = new Net.Connection(tcp), t0 = performance.now();
  return new Promise((res, rej) => {
    const to = setTimeout(() => { c.close(); rej(new Error("zaman aşımı")); }, 6000);
    c.handlers.status = (id, r) => {
      if (id === 0) { const j = JSON.parse(r.str()); j.ms = Math.round(performance.now() - t0); clearTimeout(to); c.close(); res(j); }
    };
    c.onClose = why => { clearTimeout(to); rej(new Error(why || "kapandı")); };
    c.send(0, w => w.vi(Proto.PROTOCOL).str(host).u16(port).vi(1)); c.state = "status"; c.send(0);
  });
}

const Menu = {
  el: null, sel: 0,
  build() {
    if (this.el) return;
    const st = $("style"); st.textContent = CSS; document.head.appendChild(st);
    const m = this.el = $("div"); m.id = "menu";
    m.innerHTML = `<div class="logo">PISAN MOBİL</div><div class="sub">Pisan sunucuları için kendi Minecraft istemcimiz • 26.3</div>
      <div class="card" id="mSrv"></div>
      <div class="card"><div class="row" style="justify-content:space-between"><b>Hesap</b><span class="note" id="mMode"></span></div>
        <div id="mAcc" style="margin-top:8px"></div></div>
      <div class="card"><div class="row"><input type="text" id="mHost" placeholder="Başka adres (host:port)"><button id="mDirect">Bağlan</button></div>
        <div class="row" style="margin-top:10px"><label><input type="checkbox" id="mDesk"> Klavye/fare</label><label>Hassasiyet <input type="range" id="mSens" min="10" max="80"></label><label>Görüş <input type="range" id="mView" min="4" max="16"></label><label>Ses <input type="range" id="mVol" min="0" max="100"></label></div></div>
      <div class="err" id="mErr"></div>`;
    document.getElementById("ui").appendChild(m);
    m.querySelector("#mDirect").onclick = () => { const v = m.querySelector("#mHost").value.trim(); if (!v) return; const [h, p] = v.split(":"); this.join({ name: h, host: h, port: +(p || 25565) }); };
    const sens = m.querySelector("#mSens"), view = m.querySelector("#mView"), desk = m.querySelector("#mDesk");
    sens.value = Math.round(store.get("sens", 0.28) * 100); view.value = store.get("view", 8); desk.checked = store.get("desk", !("ontouchstart" in window));
    const vol = m.querySelector("#mVol"); vol.value = Math.round((App.sound ? App.sound.volume : 1) * 100);
    vol.oninput = () => { if (App.sound) App.sound.setVolume(vol.value / 100); };
    sens.oninput = () => { store.set("sens", sens.value / 100); if (App.input) App.input.sens = sens.value / 100; };
    view.oninput = () => { store.set("view", +view.value); App.client.o.viewDistance = +view.value; };
    desk.onchange = () => { store.set("desk", desk.checked); document.body.classList.toggle("desk", desk.checked); if (App.input) App.input.desk = desk.checked; };
    if (App.input) { App.input.sens = store.get("sens", 0.28); App.input.desk = desk.checked; document.body.classList.toggle("desk", desk.checked); }
    App.client.o.viewDistance = store.get("view", 8);
  },
  show(err) {
    this.build(); document.body.classList.remove("ingame", "connecting");
    document.getElementById("load").style.display = "none";
    this.el.classList.add("open"); this.err(err || "");
    this.renderServers(); this.renderAccount();
  },
  hide() { if (this.el) this.el.classList.remove("open"); document.getElementById("load").style.display = ""; },
  err(t) { this.el.querySelector("#mErr").textContent = t || ""; },
  renderServers() {
    const box = this.el.querySelector("#mSrv"); box.innerHTML = "";
    const list = SERVERS.concat(store.get("extra", []));
    list.forEach((s, i) => {
      const row = $("div", "srv" + (i === this.sel ? " sel" : ""));
      row.innerHTML = `<div class="ic"></div><div class="t"><div class="n">${esc(s.name)}</div><div class="m">${esc(s.desc || s.host)}</div></div><div class="p">…</div>`;
      row.onclick = () => { if (this.sel === i) this.join(s); else { this.sel = i; this.renderServers(); } };
      box.appendChild(row);
      ping(s.host, s.port).then(j => {
        const motd = j.description ? Input.runsHtml(j.description) : "";
        if (motd) row.querySelector(".m").innerHTML = motd;
        row.querySelector(".p").innerHTML = (j.players ? `<b style="color:#fff">${j.players.online}</b>/${j.players.max}` : "") + `<br>${j.ms} ms`;
        if (j.favicon) { const im = new Image(); im.src = j.favicon; row.querySelector(".ic").replaceWith(im); }
      }).catch(e => { row.querySelector(".p").innerHTML = '<span style="color:#f66">Kapalı</span>'; });
    });
    const go = $("div", "row"); go.style.marginTop = "10px"; go.style.justifyContent = "flex-end";
    const b = $("button", "go", "Oyna"); b.onclick = () => this.join(list[this.sel]); go.appendChild(b); box.appendChild(go);
  },
  renderAccount() {
    const box = this.el.querySelector("#mAcc"), a = Auth.account, mode = this.el.querySelector("#mMode");
    if (a) {
      mode.textContent = "Microsoft";
      box.innerHTML = `<div class="acc"><canvas width="8" height="8"></canvas><div style="flex:1"><b>${esc(a.name)}</b><div class="note">Microsoft hesabı • çevrim içi sunucular</div></div><button id="mOut">Çıkış</button></div>`;
      box.querySelector("#mOut").onclick = () => { Auth.logout(); this.renderAccount(); };
      if (a.skin) this.face(box.querySelector("canvas"), a.skin);
      return;
    }
    mode.textContent = "Çevrimdışı";
    box.innerHTML = `<div class="row"><input type="text" id="mName" maxlength="16" placeholder="Oyuncu adı"><button id="mMs">Microsoft ile giriş</button></div>
      <div class="note" style="margin-top:6px">Çevrim içi (online) sunucular için Microsoft girişi gerekir. Giriş tamamen bu cihazda yapılır.</div><div id="mCode"></div>`;
    const name = box.querySelector("#mName"); name.value = store.get("name", "");
    name.oninput = () => store.set("name", name.value.replace(/[^A-Za-z0-9_]/g, "").slice(0, 16));
    box.querySelector("#mMs").onclick = () => this.msLogin();
  },
  async face(cv, url) {
    try { const r = await Bridge.http(url); const b = await r.blob(); const im = await createImageBitmap(b); const x = cv.getContext("2d"); x.imageSmoothingEnabled = false; x.drawImage(im, 8, 8, 8, 8, 0, 0, 8, 8); x.drawImage(im, 40, 8, 8, 8, 0, 0, 8, 8); } catch (e) { }
  },
  async msLogin() {
    const out = this.el.querySelector("#mCode"); this.cancel = { stop: false };
    out.innerHTML = '<div class="note" style="margin-top:8px">Kod alınıyor…</div>';
    try {
      await Auth.login(d => {
        out.innerHTML = `<div style="margin-top:10px">1) <a href="${esc(d.url)}" target="_blank" style="color:#7fd3ff">${esc(d.url)}</a> adresini aç<br>2) Bu kodu gir: <span class="code">${esc(d.code)}</span></div><div class="row" style="margin-top:8px"><button id="mCopy">Kodu kopyala</button><button id="mCancel">İptal</button></div><div class="note">Onayladıktan sonra burası kendiliğinden devam eder.</div>`;
        out.querySelector("#mCopy").onclick = () => { try { navigator.clipboard.writeText(d.code); } catch (e) { } };
        out.querySelector("#mCancel").onclick = () => { this.cancel.stop = true; };
        try { window.open(d.url, "_blank"); } catch (e) { }
      }, this.cancel);
      this.renderAccount();
    } catch (e) { out.innerHTML = '<div class="err" style="margin-top:8px">' + esc(e.message) + "</div>"; }
  },
  async join(s) {
    if (!s) return; this.err("");
    let name, auth = null;
    try {
      if (Auth.account) { const a = await Auth.ensure(); name = a.name; auth = { uuid: a.uuid, token: a.mc }; }
      else { name = store.get("name", "").replace(/[^A-Za-z0-9_]/g, "").slice(0, 16); if (name.length < 3) { this.err("En az 3 harfli bir oyuncu adı yaz (ya da Microsoft ile giriş yap)."); return; } }
    } catch (e) { this.err(e.message); return; }
    this.hide();
    App.play(s.host, s.port, name, auth).catch(e => this.show(e.message));
  },
};
window.Menu = Menu;
})();
