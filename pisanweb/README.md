# Pisan Web (tarayıcı + Android istemcisi)

[minecraft-web-client](https://github.com/zardoy/minecraft-web-client) (MIT) tabanlı, Pisan Network'e hazır istemci.

| Dosya | Ne işe yarar |
|---|---|
| `PisanMinecraft.html` | Tek dosya istemci. Çift tıkla açılır (Chrome/Edge), kurulum gerekmez. |
| `PisanNetwork.apk` | Android uygulaması (WebView + gömülü HTML, yatay tam ekran, dokunmatik kontroller). |
| `client.patch` | Kaynak koda yapılan Pisan değişiklikleri (commit `a781948`). |
| `android/` | APK kaynak kodu + `build.sh` (Gradle gerekmez). |

## Pisan değişiklikleri
- **Ana menü yok** (`pisanStart.ts`): açılışta Pisan giriş ekranı — oyuncu kendi adını yazar (3-16, harf/rakam/_)
  ya da **Microsoft ile Giriş** seçer. Seçim kaydedilir, sonraki açılışlarda doğrudan sunucuya bağlanır.
  Duraklat menüsündeki "Çıkış / Hesap Değiştir" giriş ekranına döner. Eski menü için adrese `?menu` ekle.
- **Lobi girişi**: sohbetteki `/kayit` `/giris` istekleri ekranda şifre kutusu olarak açılır; istemci `pisan-web`
  markası gönderir, lobi bu oyunculara 3D model yerine düz portal yazıları gösterir.
- **Display varlıkları** (`renderer.patch`, minecraft-renderer): `block_display` ve `item_display` çizilir
  (SF League topu ve kaleleri). Oyuncu kafası eşyaları kendi derisiyle (top deseni) çizilir.
- APK: Microsoft giriş bağlantısı gibi dış adresler telefonun tarayıcısında açılır.
- **Transfer + cookie**: lobi → Strike/Arcade/PvP geçişleri (`pisanTransfer.ts`). Transfer paketinde sayfa yeni adrese
  yeniden bağlanır; `store_cookie`/`cookie_request` oturum boyunca saklanır (PisanHub bileti, `pisan:arcade`).
- **Kaynak paketleri**: soru sorulmaz. Lobi 3D paketi indirilir; büyük Strike paketleri "yüklendi" sayılır
  (telefon belleği için). Her paket UUID'si ayrı yanıtlanır.
- Varsayılan sunucu `Pisangames.exaroton.me`, sürüm **1.21.4** (1.21.6+ dialog penceresi web'de yok; 1.21.4'te lobi
  sohbetten `/kayit` `/giris` ister). Proxy: `proxy.mcraft.fun` (ücretsiz, herkese açık).

## Yeniden derleme
```
git clone https://github.com/zardoy/minecraft-web-client && cd minecraft-web-client
git checkout a781948 && git apply ../pisanweb/client.patch && cp ../pisanweb/pisanTransfer.ts ../pisanweb/pisanStart.ts src/
pnpm install && (cd node_modules/minecraft-renderer && patch -p1 < ../../../pisanweb/renderer.patch)
pnpm build-single-file        # -> dist/single/index.html
BT=<build-tools/35> PF=<platforms/android-35> HTML=dist/single/index.html ../pisanweb/android/build.sh
```
`android/pisan-web.keystore` (şifre `pisanweb`) güncellemelerin eski APK'nın üstüne kurulabilmesi için repoda tutulur.
