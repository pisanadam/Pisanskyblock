// Pisan Mobil — Microsoft hesabıyla giriş (cihaz kodu), tamamen cihazda: login.live.com → Xbox Live → XSTS →
// Minecraft servisleri. İstekler CORS yüzünden yerel köprünün /proxy ucundan geçer (internet sunucusu yok).
// Yenileme belirteci yalnızca bu cihazda (localStorage) saklanır.
"use strict";
(function () {
const CLIENT_ID = "00000000441cc96b"; // Minecraft (Nintendo Switch) Live başlığı — cihaz kodu akışına izinli
const SCOPE = "service::user.auth.xboxlive.com::MBI_SSL";
const KEY = "pisanmobil.msa";
const form = o => Object.entries(o).map(([k, v]) => encodeURIComponent(k) + "=" + encodeURIComponent(v)).join("&");
const post = async (url, body, json, headers = {}) => {
  const r = await Bridge.http(url, { method: "POST", headers: Object.assign({ "Content-Type": json ? "application/json" : "application/x-www-form-urlencoded", Accept: "application/json" }, headers), body: json ? JSON.stringify(body) : form(body) });
  const t = await r.text(); let j = null; try { j = JSON.parse(t); } catch (e) { }
  return { ok: r.ok, status: r.status, j, t };
};
const load = () => { try { return JSON.parse(localStorage.getItem(KEY) || "null"); } catch (e) { return null; } };
const save = v => { try { if (v) localStorage.setItem(KEY, JSON.stringify(v)); else localStorage.removeItem(KEY); } catch (e) { } };
const dash = u => u.length === 32 ? u.replace(/^(.{8})(.{4})(.{4})(.{4})(.{12})$/, "$1-$2-$3-$4-$5") : u;

const Auth = {
  account: load(), // {name, uuid, mc, mcExp, refresh, skin}
  // cihaz kodu: onCode({code, url, text}) çağrılır; kullanıcı onaylayana kadar bekler
  async login(onCode, cancel) {
    const dc = await post("https://login.live.com/oauth20_connect.srf", { client_id: CLIENT_ID, scope: SCOPE, response_type: "device_code" });
    if (!dc.ok || !dc.j) throw new Error("Microsoft cihaz kodu alınamadı (" + dc.status + ")");
    const d = dc.j; onCode({ code: d.user_code, url: d.verification_uri || "https://www.microsoft.com/link", text: d.message, expires: d.expires_in });
    const until = Date.now() + (d.expires_in || 900) * 1000; let wait = (d.interval || 5) * 1000;
    for (;;) {
      if (cancel && cancel.stop) throw new Error("İptal edildi");
      if (Date.now() > until) throw new Error("Kodun süresi doldu");
      await new Promise(r => setTimeout(r, wait));
      const t = await post("https://login.live.com/oauth20_token.srf", { client_id: CLIENT_ID, grant_type: "urn:ietf:params:oauth:grant-type:device_code", device_code: d.device_code });
      if (t.ok && t.j && t.j.access_token) return this.finish(t.j);
      const e = t.j && t.j.error;
      if (e === "authorization_pending") continue;
      if (e === "slow_down") { wait += 5000; continue; }
      throw new Error("Microsoft girişi başarısız: " + (e || t.status));
    }
  },
  async refresh() {
    const a = this.account; if (!a || !a.refresh) throw new Error("Hesap yok");
    const t = await post("https://login.live.com/oauth20_token.srf", { client_id: CLIENT_ID, grant_type: "refresh_token", refresh_token: a.refresh, scope: SCOPE });
    if (!t.ok || !t.j || !t.j.access_token) { throw new Error("Oturum yenilenemedi, tekrar giriş yap"); }
    return this.finish(t.j);
  },
  async finish(live) {
    // Xbox Live kullanıcı belirteci
    const xbl = await post("https://user.auth.xboxlive.com/user/authenticate", { Properties: { AuthMethod: "RPS", SiteName: "user.auth.xboxlive.com", RpsTicket: live.access_token }, RelyingParty: "http://auth.xboxlive.com", TokenType: "JWT" }, true, { "x-xbl-contract-version": "1" });
    if (!xbl.ok) throw new Error("Xbox Live girişi başarısız (" + xbl.status + ")");
    const uhs = xbl.j.DisplayClaims.xui[0].uhs;
    const xsts = await post("https://xsts.auth.xboxlive.com/xsts/authorize", { Properties: { SandboxId: "RETAIL", UserTokens: [xbl.j.Token] }, RelyingParty: "rp://api.minecraftservices.com/", TokenType: "JWT" }, true, { "x-xbl-contract-version": "1" });
    if (!xsts.ok) {
      const x = xsts.j && xsts.j.XErr;
      throw new Error(x === 2148916233 ? "Bu Microsoft hesabının Xbox profili yok (xbox.com'da oluştur)" : x === 2148916238 ? "Çocuk hesabı: bir aileye eklenmeli" : x === 2148916235 ? "Xbox Live bu ülkede yok" : "XSTS hatası (" + (x || xsts.status) + ")");
    }
    const mc = await post("https://api.minecraftservices.com/authentication/login_with_xbox", { identityToken: "XBL3.0 x=" + uhs + ";" + xsts.j.Token }, true);
    if (!mc.ok || !mc.j || !mc.j.access_token) throw new Error("Minecraft girişi başarısız (" + mc.status + ")");
    const pr = await Bridge.http("https://api.minecraftservices.com/minecraft/profile", { headers: { Authorization: "Bearer " + mc.j.access_token, Accept: "application/json" } });
    if (pr.status === 404) throw new Error("Bu hesapta Minecraft Java yok");
    if (!pr.ok) throw new Error("Profil alınamadı (" + pr.status + ")");
    const p = await pr.json();
    const skin = (p.skins || []).find(s => s.state === "ACTIVE");
    this.account = { name: p.name, uuid: dash(p.id), mc: mc.j.access_token, mcExp: Date.now() + (mc.j.expires_in || 86400) * 1000 - 60000, refresh: live.refresh_token || (this.account && this.account.refresh), skin: skin ? skin.url : null, slim: skin ? skin.variant === "SLIM" : false };
    save(this.account);
    return this.account;
  },
  // oyuna girmeden önce geçerli belirteç
  async ensure() { if (!this.account) return null; if (Date.now() > (this.account.mcExp || 0)) await this.refresh(); return this.account; },
  logout() { this.account = null; save(null); },
  // şifreli girişte sunucu karması ile oturum sunucusuna katıl
  async join(serverHash) {
    const a = this.account; if (!a) throw new Error("Bu sunucu Microsoft hesabı istiyor: menüden giriş yap");
    const r = await Bridge.http("https://sessionserver.mojang.com/session/minecraft/join", { method: "POST", headers: { "Content-Type": "application/json" }, body: JSON.stringify({ accessToken: a.mc, selectedProfile: a.uuid.replace(/-/g, ""), serverId: serverHash }) });
    if (r.status !== 204 && !r.ok) { const t = await r.text(); throw new Error("Oturum doğrulanamadı (" + r.status + "): " + t.slice(0, 120)); }
    return true;
  },
};
window.Auth = Auth;
})();
