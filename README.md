# Pisanskyblock

Hypixel Skyblock'tan ilham alan Java skyblock sunucusu (Exaroton, Paper 26.3, 1.20.1+ istemci desteği).

## Klasörler
- `pisancore/` – Sunucuya özel plugin (Maven): coin ekonomisi (Vault), taş jeneratörü ödülleri, 10 kademe kasa sistemi.
- `server-config/` – Sunucuya yüklenen düzenlenmiş config dosyaları (market, pazar, BentoBox).
- `design/` – Tasarım dokümanı.
- `pisangames/` – **Pisan Games lobisi** plugini (Exaroton `Pisangames` sunucusu, Paper 26.3). Pusula menüsü veya plakalarla PisanPvP / Pisanskyblock / Pisan SF League / Pisan Strike'a transfer eder; hedef sunucu kapalıysa Exaroton API ile başlatıp açılınca otomatik gönderir.
- `tools/` – Yardımcı scriptler (`exa.sh`: Exaroton API, `EXAROTON_TOKEN` ortam değişkeni ister).

## Sunucudaki pluginler
ViaVersion + ViaBackwards, BentoBox + BSkyBlock, LuckPerms, VaultUnlocked, PlaceholderAPI,
EconomyShopGUI (market), AuctionHouse (oyuncu pazarı), GrimAC (anti-hile), PisanCore.

Ada koruma alanı: 500x500 (protection-range 250).

## Oyuncu komutları
| Komut | İş |
|---|---|
| `/is` | Ada menüsü (ilk girişte ada otomatik açılır) |
| `/shop` | Sistem market |
| `/market <eşya>` | O eşyanın satın alma ekranını direkt açar (ör. `/market elmas`, `/market hopper`, `/market efficiency`) |
| `/ah` | Oyuncu pazarı (`/ah sell <fiyat>` elindekini satışa koyar) |
| `/kasa` | Kasa menüsü (sol tık aç, sağ tık içerik) |
| `/kasa anahtar` | Anahtarlarını listeler |
| `/duel <oyuncu>` | Eşyalı duel isteği (`/duel kabul`, `/duel red`, `/duel pes`). Kazanan kaybedenin tüm eşyalarını alır |
| `/takas <oyuncu>` | Takas isteği (`/takas kabul`, `/takas red`). Eşya + Coin, iki taraf onaylayınca 3 sn sonra tamamlanır |
| `/minyon` | Minyon marketi. Minyonu adanda bir bloğa sağ tıklayarak koy, sağ tıkla menüsünü aç (topla / yükselt / al) |
| `/skill [oyuncu]` | Skill menüsü (Madencilik, Çiftçilik, Odunculuk, Savaş, Balıkçılık) |
| `/siralama [para\|ada\|skill]` | Sıralamalar |
| `/is level`, `/is top` | Ada puanını hesapla / ada sıralaması (BentoBox Level) |
| `/sb` | Scoreboard aç/kapat |
| `/arkadas` | Arkadaş menüsü (`ekle`, `kabul`, `red`, `git`, `sil`, `liste`, `izinler`). Sol tık: adasına git, sağ tık: senin adandaki yetkisi |
| `/lobi` (`/spawn`) | Lobiye ışınlan. Lobideki kasalara sol tık: anahtarla aç, sağ tık: içerik ve şanslar |
| `/bal`, `/pay <oyuncu> <miktar>`, `/baltop` | Coin |

## Admin komutları
`/kasa ver <oyuncu> <kasa> [adet]`, `/minyon ver <oyuncu> <tür> [seviye] [adet]`, `/lobi spawnayarla|yenidenkur|kasaayarla <kasa>`, `/eco give|take|set <oyuncu> <miktar>`, `/pisancore reload`

## PisanCore derleme
```
cd pisancore && mvn package   # target/PisanCore-1.0.0.jar
```
Ayarlar: `plugins/PisanCore/config.yml` (jeneratör şansları), `plugins/PisanCore/crates.yml` (kasa içerikleri).

## Pisan Games lobisi (`Pisangames.exaroton.me`)
Oyuncu lobiye girer → pusula (`/oyun`) veya lobideki 4 plakadan birini seçer → sunucu uyuyorsa başlatılır (bossbar ile ilerleme), açılınca 1.20.5+ istemciler transfer paketiyle otomatik geçer. Daha eski istemcilere adres tıkla-kopyala olarak verilir.

### 3D lobi (PisanGames 2.1)
- Lobi zorunlu bir kaynak paketi kullanir: `lobby-pack/PisanLobby.zip` (`python3 lobby-pack/build_lobby_pack.py` ile uretilir, sha1 `lobby-pack/sha1.txt`). Giris penceresinden hemen sonra, dunyaya girmeden gonderilir; reddeden lobiye alinmaz. Ayar: `resource-pack.url/sha1/required`.
- Pakette: her oyun icin kendi renginde 3D portal (donen parlayan yuzey), 3D sunucu isimleri ve "PISAN GAMES" logosu, fenerler, donen kristaller, zemin bloklarinin 64x64 yeni dokulari.
- Oyuna gecmek icin portala yurumek yeterli (plakalar kaldirildi). Portalin ustunde canli durum: Acik / Uyuyor / Aciliyor.
- Susler lobi chunk'lari yuklu tutularak korunur ve 2 sn'de bir kontrol edilip eksilen yeniden konur (eskiden son oyuncu cikinca isimler kayboluyordu).
- 1.21.4'ten eski istemcilere paket gonderilmez; onlar 3D susler yerine duz yazili isimleri gorur.

Komutlar: `/oyun [pvp|skyblock|sfleague|strike]`, `/pvp`, `/skyblock`, `/sfleague`, `/strike`, `/lobi`. Admin: `/pisangames reload|setspawn|rebuild`.

Kurulum: `cd pisangames && mvn package`, jar'ı `plugins/` içine at. `plugins/PisanGames/config.yml` içinde `exaroton-token` ayarla (git'e koyma). Hedef sunucularda transfer açık olmalı: Paper'da `accepts-transfers=true`, Velocity'de `accepts-transfers = true`.

### Crack giriş, şifre ekranı ve biletli geçiş (PisanGames 2.0)
- Lobi `online-mode=false`. 1.21.6+ istemcilere oyuna girmeden **Kayıt / Giriş penceresi** (dialog) çıkar; eski sürümlerde sohbetten `/kayit <şifre> <şifre>`, `/giris <şifre>`. `/sifredegistir <eski> <yeni>`. Hesaplar `plugins/PisanGames/accounts.yml` (PBKDF2). Şifre 2 haftada bir sorulur; IP adresi değişirse hemen tekrar sorulur.
- Transferden önce lobi istemciye imzalı bir **bilet** çerezi (`pisan:ticket`, HMAC-SHA256, 2 dk) yazar. Hedefte şifre sorulmaz:
  - Pisanskyblock: `online-mode=false` + PisanHub `require-ticket: true` → biletsiz giriş reddedilir; eski oyuncuların UUID'leri `uuids.yml` ile korunur (ilk açılışta `usercache.json`'dan).
  - pisanpvp (Velocity): online-mode açık kalır (doğrudan gelen premium/1.8 oyuncular eskisi gibi); lobiden **transfer** ile gelen bağlantı Mojang doğrulaması olmadan alınır ve bilet zorunludur.
  - SF League / Strike zaten offline.
  - Gizli anahtar: lobide `auth-secret`, PisanHub'da `ticket-secret` (aynı değer, git'e koyma).
- **Giriş testi:** oyuncu gönderilmeden önce lobi hedefe `PisanTest` adlı test oyuncusuyla gerçekten bağlanır (proxy'de arka sunucuya kadar). Test oyuncusu girebilirse oyuncular gönderilir, atılırsa beklemeye devam edilir. Böylece "Ağ kısa süreli bakımda" gibi kesilmeler oyuncuya yansımaz.
- Not: Exaroton `server.properties` dosyasını kendi ayarından geri yazar; `online-mode` paneldeki **Korsan** ayarından (veya API: `POST servers/{id}/files/config/server.properties` `{"online-mode": false}`) değiştirilmeli.
- Lobideki yazılar her açılışta silinip yeniden oluşturulur (eski/üst üste yazılar kalmaz).

## SkinsRestorer
Tüm sunucularda SkinsRestorer 15.12.6 var (lobi, Skyblock, SF League, Strike, pisanpvp proxy'si ve pisan-legacy/pisan-modern; arka sunucular proxy modunda). Crack oyuncuların skini isimden otomatik gelir; `/skin <isim>` ile değiştirilebilir.

## `/analobi` (diğer sunuculardan Pisan Games lobisine dönüş)
- `pisanhub/paper/` – Paper plugini (PisanHub). Pisanskyblock (26.3), Pisan SF League (1.20.1) ve Pisan Strike (1.20.1) üzerinde. 26.3'te Paper'ın transfer metodunu, 1.20.1'de transfer paketini ViaVersion üzerinden gönderir. Ayar: `plugins/PisanHub/config.yml`.
- `pisanhub/velocity/` – Velocity 4.3 plugini (pisanpvp proxy'si, legacy + modern dahil). Ayar: `plugins/pisanhub/config.properties`. Derleme JDK 25 ister: `JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 mvn package`.

Lobi kapalıysa komut Exaroton API ile başlatır, açılınca oyuncuyu gönderir. 1.20.5 altı istemcilere adres verilir. Komut takma adları: `/anamenu`, `/pisangames`.

## Pisan Strike (`pisanstrike/`, Exaroton `Pisanstrike`, Paper 26.3)
CS2 tarzı oyun plugini. Kaynak, sunucudaki jar'dan geri çevrildi (Vineflower) ve buradan derleniyor: `cd pisanstrike && mvn package` → `target/PisanStrike.jar`.
- 7 harita: Çöl, Liman, Köy, **Fabrika**, **Kar Üssü**, **Tapınak** (bomba) + Düello Arenası. Yeni haritalar `pisanstrike/tools/maps.py` ile tasarlanıp doğrulanır (bağlantı, CT/T mesafeleri) ve Java kodu üretilir; önizleme `pisanstrike/tools/maps-preview.png`.
- Bıçak her vuruşta tek atar.
- **Özel alım menüsü (modsuz):** Zümrüt / `/market`. Arka plan kaynak paketindeki özel yazı tipiyle sandık başlığına çizilir (`assets/pisanstrike/font/menu.json`, `textures/font/buy_menu.png`); satırlar tabanca, SMG, tüfek, keskin/pompalı/ağır, ekipman. 1.20.1 ve 26.3'te test edildi.
- **Pikselsiz silah modelleri (2.3.0):** `strike-pack/tools/smooth_model.py` küp tabanlı kaynak modelleri pürüzsüz yüzeye çevirir (ince ızgara → yumuşatma → marching cubes → üçgen azaltma). Her üçgen, 26.x'in serbest açılı eleman dönüşüyle (önce X sonra Y; oyunda ölçüldü) yerine oturtulan kalınlıksız bir plakadır; renk ve yumuşak ışık silah başına bir dokuya pişirilir (`"shade": false`). Ara veri `strike-pack/smooth-src/*.npz` (716 KB) repoda; kaliteler `build_all.sh` ile üretilir: düşük 1.200, orta 2.000, yüksek 3.000, ekstra 4.500, ultra 6.000 üçgen; animasyon kareleri 500 üçgenlik hafif kopyayı kullanır. Animasyonlar birleşik modellerle (`minecraft:composite`: gövde + şarjör/sürgü/mekanizma/pompa + alev) kurulur, geometri kopyalanmaz.
- **Paper 26.3 (2.0.0+):** Strike 26.3'te çalışır; her silahın kendi bekleme grubu (`use_cooldown`) var, sunucuda `accepts-transfers=true` gerekli. Kontroller: sağ tık ateş, sol tık dürbün, F/Q şarjör (sol tıkla ateş denendi, koşmayı durdurduğu için geri alındı).
- **Tactical Arsenal mod desteği (2.7.0):** İstemcisinde MC 26.3 + Fabric Loader + Fabric API + [Tactical Arsenal 2.2.0](https://modrinth.com/mod/counter-craft-cs-mod/versions) olan oyuncu otomatik tanınır; 26 silah ve bıçak onun ekranında modun modeli, eli, dürbünü ve animasyonuyla görünür. Modsuz oyuncuda hiçbir şey değişmez, ikisi aynı maçta oynar. Hasar, mermi, para ve isabet yine Strike'ta hesaplanır. Kontroller (modlu): sol tık ateş, sağ tık dürbün, F/Q şarjör; modun kendi şarjör tuşu 26.3'te yanlışlıkla Yukarı Ok'a atanmış, Tuş Atamaları'ndan R yapılmalı. Bomba imhası: çömelip bombaya bakmak. `/modsilah` mod görünümünü kapatır/açar, sunucu ayarı `mod-guns`. Eşya kimlikleri istemcideki kayıt sırasından hesaplanır; eşya ekleyen başka modlar silahları kaydırabilir. Modun dosyaları sunucuda ya da repoda dağıtılmaz (`ModGuns.java`). 2.7.1: modu olmayan Java oyuncusuna girişte, yardımda ve `/modsilah`'ta tıklanabilir Modrinth linki gösterilir.
- **Kalite x animasyon paketleri (1.9.0):** `/3dkalite dusuk|orta|yuksek|ekstra|ultra` (model detayı) ve `/animkalite dusuk|orta|yuksek` (çekme/şarjör animasyonu 20/60/120 kare, varsayılan 60). Çekme ve şarjör değiştirme istemcide oynar: eklenti silaha bekleme süresi (cooldown) verir, paketteki `minecraft:cooldown` karelerini oyun her ekran karesinde kendisi seçer. Her kombinasyon ayrı paket: `strike-pack/packs/PisanStrike-<model>-<kare>.zip` (`strike-pack/tools/build_all.sh`), ayar `packs-url` + `packs-sha1`. Animasyon kareleri hafif model kopyasını (`countercraft-hq-anim`) kullanır; ölçülen bellek: düşük/60 455 MB, ultra/120 650 MB. Girişte oyunculara kasma olursa kaliteyi düşürmeleri söylenir.
- **Silah animasyonları (1.21.4+/26.x istemciler):** çekme, şarjör değiştirme (silahın kendi süresi kadar), inceleme (F, şarjör doluyken ya da bıçakta) ve her atışta geri tepme. Eklenti her tick (saniyede 20 kare) elindeki silahın CustomModelData'sını kare numarasına ayarlar; paketteki her kare sadece 1. şahıs duruşunu değiştiren küçük bir alt modeldir (`models/item/a/<silah>/<anim>_<kare>.json`, yumuşak geçişli anahtar kareler). `items/*.json` içindeki `hand_animation_on_swap: false` el inip kalkmasını kapatır. Eski istemciler tek pozlu şarjör değiştirmeyi görür.
- **Özel menüler:** bütün Strike menüleri (parti, takımlar, harita, botlar, dereceli, hızlı maç, davet) satır sayısına göre özel arka planla açılır (`textures/font/menu_<satır>.png`).
- **HUD:** aksiyon çubuğunda solda can/zırh, sağda para/silah/mermi kutuları; üstte silah simgeli ölüm akışı (öldüren · silah · duvar arkası · kafadan · ölen). Simgeler `pisanstrike:hud` yazı tipinde.
- **3D kalite (`/3dkalite [dusuk|orta|yuksek]`):** oyuncu başına seçilir ve kaydedilir. Düşük varsayılan (eski cihazlar), orta ve yüksek daha detaylı modeller (`countercraft-hq-orta`, `countercraft-hq-yuksek`; `strike-pack/tools/make_tiers.py` ile üretilir). Bıçak da silahlarla aynı yöntemle indirgenir. Yüz sayısı: düşük ~31 bin, orta ~59 bin, yüksek ~98 bin (orijinal ~1,1 milyon). Ayar: `resource-pack-url[-orta|-yuksek]` + `resource-pack-sha1[-orta|-yuksek]`.
- **Duvar delme:** tüfek 2 blok taşı, AWP 3 blok taşı delebilir; 1 blok taş hasarın ~%40'ını, 2 blok ~%70'ini alır. Tahta/cam daha kolay, demir zor. Test: `/strikeadmin ates [silah]` (bakılan yöne sapmasız tek mermi, `-Dstrike.debug=true` ile günlüğe yazar).
- **Bıçak:** vuruş göstergesi doluyken tek atar, dolmadan vurulursa normalin %25'i (25 hasar).
- **Dürbün:** AWP ve SSG 08'de ikinci yakınlaştırma kademesi (sağ tık: 1. kademe → 2. kademe → kapalı).
- Yeni raunda sağ çıkan oyuncunun elindeki tüm silahların şarjörü ve yedek mermisi dolar.
- Atış efektleri: namlu alevi (susturucuda sadece duman), kıvılcım, sağdan fırlayan kovan; şarjör değiştirirken silah iner ve namlu kalkar (paketteki `CustomModelData + 500` pozu).
- Kaynak paketi hem 1.20.1 hem 1.21.4+/26.x istemcilerde test edildi: yeni sürümler el tutma açısını 180° ters uyguladığı için `items/` tanımları ayrı açılı alt modellere (`item/n/…`, şarjör pozu `item/rn/…`) gider. `pack.mcmeta`'da `max_format` 999 olunca 26.3 paketi tamamen reddediyordu; 120 kullanılıyor.
- Parti en fazla 10 kişi. Parti Menüsü → **Takımlar**: lider herkesi Takım 1 / Takım 2'ye koyar (1v1'den 5v5'e, 1v5 gibi dengesiz düzenler de olur), "rastgele ve dengeli dağıt", "takımları değiştir".
- **Dereceli** (lobide elmas, `/dereceli [1v1..5v5|ayril|sira]`): tek kişilik kuyruk, dolunca ELO'ya göre dengeli takımlarla otomatik maç (1v1 düello arenası 5 tur, diğerleri rastgele bomba haritası 9 tur). ELO K=32, rütbeler Demir → Bronz → Gümüş → Altın → Platin → Elmas → Usta → Efsane. Kayıt: `plugins/PisanStrike/ranked.yml`.
- **Botlarla oyna** (`/botstrike` ya da Parti Menüsü → Botlarla oyna): seçilen derecesiz modu (Rekabetçi, Düello, Ölüm maçı) ve haritayı botlarla oynar. Kadro 1v1–5v5; partideki oyuncular yerleşir, boşluklar botla dolar. Zorluk: Kolay, Orta, Zor, Uzman (tepki süresi, isabet, kafadan vurma, görüş mesafesi). Botlar silah/zırh satın alır, bomba kurar ve imha eder, ölüm maçında yeniden doğar.
- 3D silahlar ve sesler: `strike-pack/` kaynak paketi (`python3 strike-pack/build_pack.py`). Plugin paketi her oyuncuya girişte gönderir (`resource-pack-url` / `resource-pack-sha1` config'te).
- Silah modelleri ve sesleri **Counter Craft (Tactical Arsenal)** paketinden: `strike-pack/countercraft/` (bkz. `NOTICE.md`, lisans: MIT).
- Sunucuda ViaVersion + ViaBackwards var (1.20.1 ve sonrası tam, eski sürümler ViaBackwards ile).

## Pisan Arcade (`pisanarcade/`, ayrı Exaroton sunucusu, Paper 26.3)
Mini oyun sunucusu: **TNT Run**, **Spleef**, **Blok Partisi**, **Kartopu Savaşı**. Haritalar kodla, boş `pisan_arcade` dünyasında 8 ayrı slotta kurulur, oyun bitince temizlenir.
- TNT Run (12): basılan blok düşer, 3 kat, 3 çift zıplama. Spleef (12): 2 kat kar, verimlilik V kürek, kırılan kar kartopu olur ve kartopu bloğu deler; 3. dakikada kar erimeye başlar.
- Blok Partisi (16): müzik → renk gösterilir → süre (5 sn'den 1,1 sn'ye) bitince diğer renkler yok olur; 40 tur.
- Kartopu Savaşı (2 takım × 6): siperli arena, kartopu 2❤ / yumurta 3❤, mermiler kendiliğinden dolar, 7 dk sonunda çok kalan takım kazanır.
- Hub (`pisan_hub`): 4 NPC (canlı oyuncu sayılı), liderler tablosu, seviye paneli. Zümrüt = menü, şişe = seviye, pusula = Pisan Games lobisine dön (`lobby.host`).
- Komutlar: `/oyunlar`, `/tntrun`, `/spleef`, `/blockparty`, `/kartopu`, `/seviye [oyuncu|top]`, `/leave`.
- Ortak seviye (`arcade-stats.yml`): oyun +15, galibiyet +100, öldürme +10 XP. Sohbette `[N✫]` etiketi.
- Lobi portalı `arcade: menu` → `pisan:arcade` çerezi; arcade girişte çerezi okuyup menüyü açar ya da doğrudan sıraya sokar.
- **Ortak kaynak:** BedWars/SkyWars sınıfları da burada durur ama bu sunucuda kapalıdır (`ArcadePlugin.arcadeModes()`); PvP'de "Takım Oyunları" olarak derlenir.
- Derleme: `cd pisanarcade && JAVA_HOME=/usr/lib/jvm/java-25-openjdk-amd64 mvn package`.
- Sunucu: `online-mode=false`, `accepts-transfers=true`, PisanHub (bilet) + ViaVersion/ViaBackwards + PisanArcade.

## Pisan PvP › Takım Oyunları (BedWars + SkyWars)
NexusPvP modern sunucusunun içinde: **BedWars** (Solo 8 takım, İkili 6×2, Üçlü 4×3) ve **SkyWars** (Solo 12, İkili 6×2).
`nexuspvp-patch/build.sh`, `pisanarcade/` kaynaklarını paket adını `dev.nexuspvp` yaparak NexusPvP'nin içine derler (tek kod, iki sunucu).
Ana lobide zümrüt (slot 6) "Takım Oyunları" menüsü; `/oyunlar` (`/takimoyunlari`), `/bedwars [solo|ikili|uclu]`, `/skywars [solo|ikili]`, `/seviye`, `/leave`.
Lobi portalları Bed Wars / Sky Wars → Pisan PvP (`arcade: bedwars|skywars` çerezi ilgili menüyü açar).

## NexusPvP / NexusRouter yamaları
Kaynakları yalnız Exaroton'daki jar'larda; Vineflower ile açılıp sadece değişen sınıflar derlenerek orijinal jar'ın üstüne yazılır.
- `nexuspvp-patch/`: `NexusPlugin` (Takım Oyunları kancaları) + `AutoEvents` → PvP ana lobisinde en az 4 boş oyuncu varken 8 dakikada bir sırayla otomatik etkinlik (sumo, spleef, son kalan, tek mermi, tepe, ok yağmuru, rüzgâr, mızrak, takım). `./build.sh NexusPvP-modern.jar <paper-api classpath>`.
- `nexusrouter/`: `BackendAvailability` → exaroton `extend-time` 400 cevabı (kapanma sayacı yokken) artık uyarı basmaz. `./build.sh NexusRouter.jar velocity.jar`.
