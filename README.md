# Pisan Skyblock/SMP

Tek sunucuda iki mod (Exaroton `Pisanskyblock`, Paper 26.3, 1.20.1+ istemci desteği):
- **Skyblock** – Hypixel Skyblock'tan ilham alan ada modu.
- **SMP** – 25.000 x 25.000 sınırlı hayatta kalma dünyası (`pisan_smp`, kendi nether'ı (sınır 3.125) ve end'i ile).

Girişte **Mod Seçimi** lobisine gelinir ve menü açılır: Skyblock → Sky Lobi, SMP → SMP Lobi
(kapılardan yürüyerek de geçilir). **İki mod iki ayrı sunucu gibidir, oyuncu ilerlemesi ortak değildir:** para, pazar, kasa anahtarları, rütbe
(oynama süresiyle), skill, günlük ödül, görevler, klanlar, arkadaşlar, etkinlikler, boss, başarımlar ve yatak noktası
ayrıdır. Eski kayıtlar Skyblock'ta kalır, SMP sıfırdan başlar. Diğer moddayken verilen anahtar o moda geçince teslim edilir. **Envanter de ayrıdır**: envanter, zırh, ender sandığı, XP, can/açlık ve efektler
Skyblock ve SMP için ayrı tutulur (SMP Lobi = SMP envanteri, Sky Lobi = Skyblock envanteri, Mod Seçimi ve duel
dünyası tarafsız). Farklı moddaki oyuncular duel/takas yapamaz; lobide eşya atılamaz/toplanamaz.
Diğer modun envanteri `plugins/PisanCore/inventories/<uuid>.yml` dosyasında durur. Minyonlar iki modda da çalışır; hakları ayrı sayılır.
SMP'den çıkınca son konum saklanır, `/smp` ile kaldığın yere dönersin.

## Klasörler
- `pisancore/` – Sunucuya özel plugin (Maven): coin ekonomisi (Vault), taş jeneratörü ödülleri, 10 kademe kasa sistemi.
- `pisanbots/` – SMP'de oynayan bot oyuncular (50 sabit hesap, aynı anda en fazla 10). Ayar: `plugins/PisanBots/config.yml`; yönetici komutu `/pisanbot durum|ac [dakika]|kapat|gir|cik|is|ayrinti` (`ac 120` = oyuncu olmasa da 120 dakika oynarlar). PisanCore'a bağlıdır.
- `server-config/` – Sunucuya yüklenen düzenlenmiş config dosyaları (market, pazar, BentoBox).
- `design/` – Tasarım dokümanı.
- `tools/` – Yardımcı scriptler (`exa.sh`: Exaroton API, `EXAROTON_TOKEN` ortam değişkeni ister).

## Sunucudaki pluginler
ViaVersion + ViaBackwards, BentoBox + BSkyBlock, LuckPerms, VaultUnlocked, PlaceholderAPI,
EconomyShopGUI (market), GrimAC (anti-hile), PisanCore (oyuncu pazarı `/ah` dahil; eski AuctionHouse eklentisi kaldırıldı).

Ada koruma alanı: 500x500 (protection-range 250).

## Oyuncu komutları
| Komut | İş |
|---|---|
| `/is` | Ada menüsü (ilk girişte ada otomatik açılır) |
| `/shop` (`/magaza`) | Sistem market (büyü kitabı satmaz; kitaplar sadece kasalardan/büyü masasından, `/sat` ile markete satılabilir) |
| (fiyatlar) | Dükkan fiyatları **Skyblock ve SMP'de ayrı**: dosyadaki fiyat × `plugins/PisanCore/mod-fiyat.yml` çarpanı (`/shop`, `/market`, `/sat`, `/sellall` ve botlar). Skyblock'ta toprak/kum/ağaç/Nether-End blokları, SMP'de elmas/netherite/altın/ekin/yaratık ganimeti daha değerli. Çarpan ya da fiyat değişince `tools/shop_acik.py` ile "al, üret, sat" açığı ara |
| `/sat` (`/sell`) | Satış penceresi (büyülü eşya/kitaplar dahil). `/sat el`: elindekini sat, `/sat fiyat`: değerine bak |
| `/sellall <inventory\|hand\|eşya>` (`/hepsinisat`) | Toplu satış |
| `/market <eşya>` | O eşyanın satın alma ekranını direkt açar (ör. `/market elmas`, `/market hopper`, `/market efficiency`) |
| `/ah` (`/pazar`) | Oyuncu pazarı. **Skyblock ve SMP pazarları ayrı.** `/ah sat <fiyat>` elindekini satışa koyar, `/ah ilanlarim`, `/ah kutu` (teslim kutusu). Vergi %3, 48 saat, mod başına 10 ilan |
| `/kasa` | Kasa menüsü (sol tık aç, sağ tık içerik) |
| `/kasa anahtar` | Anahtarlarını listeler |
| `/duel <oyuncu>` | Eşyalı duel isteği (`/duel kabul`, `/duel red`, `/duel pes`). Kazanan kaybedenin tüm eşyalarını alır |
| `/takas <oyuncu>` | Takas isteği (`/takas kabul`, `/takas red`). Eşya + Coin, iki taraf onaylayınca 3 sn sonra tamamlanır |
| `/minyon` | Minyon marketi. Minyonu adanda ya da SMP'de (boş arazi veya kendi krallığının toprağı; boss toprağı hariç) bir bloğa sağ tıklayarak koy, sağ tıkla menüsünü aç (topla / yükselt / al) |
| `/skill [oyuncu]` | Bulunduğun modun skill menüsü (Madencilik, Çiftçilik, Odunculuk, Savaş, Balıkçılık) |
| `/siralama [para\|ada\|skill]` | Sıralamalar |
| `/is level`, `/is top` | Ada puanını hesapla / ada sıralaması (BentoBox Level) |
| `/sb` | Scoreboard aç/kapat |
| `/arkadas` | Arkadaş menüsü (`ekle`, `kabul`, `red`, `git`, `sil`, `liste`, `izinler`). Sol tık: adasına git, sağ tık: senin adandaki yetkisi |
| `/menu` (`/hub`) | Mod seçimi (Skyblock / SMP) |
| `/smp` | SMP dünyasına gir (kaldığın yer, ilk seferde rastgele bir yer). Sabit spawn bölgesi yoktur; yatağı olmadan ölen de rastgele bir yerde doğar (`smp.random-spawn-spots`) |
| `/lobi` (`/spawn`) | Bulunduğun modun lobisine ışınlan (`/skylobi`, `/smplobi`). Lobideki kasalara sol tık: anahtarla aç, sağ tık: içerik ve şanslar |
| `/pisankazma` (`/kazma`) | Pisan Kazma: baktığın yüzde 3x3 = 9 blok kırar, 10.000 Coin'e 1 saat (tekrar alınca süresi uzar). SHIFT ile tek blok. Ayar: `pisan-kazma` |
| `/pisan` | Pisan seti: özel güçlü zırh (4 parça), kılıç, yay, balta, kürek, çapa (1 saatlik, tekrar alınca uzar) ve silinmeyen, ölünce düşmeyen Sonsuz Pisan Kazma. Ayar: `pisan-set` (`minutes: 0` = hepsi kalıcı) Hızlı Mutlu Ghast: normalinden 2 kat hızlı uçan binek, 35.000 Coin, kalıcı; Usta Sandığı'ndan da çıkar (`pisan-set.ghast-speed`). Sahibi ve kralı sürer, herkes yolcu olur; sahibi SHIFT + sağ tıkla envanterine alır. Şimşek At (hızlı, 7 blok zıplar) yalnız Şövalye Sandığı'ndan çıkar (`horse-speed`, `horse-jump`). |
| `/3d` | 3B kaynak paketini yükler (girişte bir kez sorulur, zorunlu değil) |
| `/aksesuar` (`/kanat`, `/sapka`) | Şapka, maske, kanat: yalnız görünüş. Rütbe şapkaları ve kral tacı ücretsiz, kral tacı kendiliğinden takılır |
| `/evcil` (`/pet`) | Seni takip eden evcil hayvanlar |
| `/mobilya` | 3B mobilya mağazası (sandalyeye sağ tık: otur, lambaya sağ tık: aç/kapat, sol tık: sök). SMP'de krallık üyelerine taht, sancak ve ateş eden savaş topu (atış: 3 barut + 1 demir) |
| `/bal`, `/pay <oyuncu> <miktar>`, `/baltop [sky\|smp]` | Coin. **Skyblock ve SMP cüzdanları ayrı**; market, pazar ve ödüller bulunduğun modun cüzdanını kullanır |
| `/harita` veya **SHIFT + F** | SMP dünya haritası (6400 bölge) |
| `/rehber` | SMP yönlendirmesi: sıradaki adımlar (ödül, ev, 5.000 Coin, krallık, ilk toprak). SMP'ye girişte ve 10 dakikada bir sohbete de yazılır; `/rehber kapat`, `/rehber ac` |
| `/krallik` (`/kr`) | SMP krallığı: kur, bölge al, hazine, ittifak, savaş |
| `/rutbe` | Bulunduğun modun rütbeleri (Çaylak → Oyuncu → Usta → Elit → Efsane): oynama süresi + coin. Sohbet etiketi, günlük ödül çarpanı, daha çok ve daha değerli anahtar (`key-mult`, `key-up`); ikisi de ek minyon, SMP rütbesi ayrıca ev hakkı verir |
| `/klan` | Klan: `kur <isim> <etiket>` (10.000 Coin), `davet`, `kabul`, `red`, `ayril`, `at`, `lider`, `sil`, `sohbet`, `liste`, `sira`, `bilgi`. `/kc <mesaj>` klan sohbeti. Klan üyeleri birbirine vuramaz |
| `/sethome [ad]`, `/home [ad]`, `/delhome`, `/homes` | SMP evleri (rütbeye göre 3–8) |
| `/tpa`, `/tpahere`, `/tpkabul`, `/tpred` | SMP'de oyuncuya ışınlanma isteği |
| `/rtp` | SMP'de rastgele güvenli yere ışınlan (5 dk bekleme) |
| `/adayukselt` | Ada yükseltmeleri: sınır (500→800), jeneratör cevher şansı (x2'ye kadar), minyon limiti (+6), ekip boyutu (10) |
| `/gorevler` | Günlük (3) ve haftalık (3) görevler, ödül coin + anahtar |
| `/boss` | Boss etkinliği (3 saatte bir, 5 dk kala arena açılır; Skyblock ve SMP'nin arenası ve saati ayrı). Arenada eşya düşmez, en çok hasar verenler ödül alır. `/boss ayril` |
| `/odul` | Günlük giriş ödülü, Skyblock ve SMP için ayrı (7 günlük seri, 7. gün anahtar) |
| `/siralama smp`, `/siralama klan` | (bulunduğun modun sıralaması) SMP öldürme / kazılan blok / en uzun hayatta kalma, klan sıralaması |

## SMP krallıkları
Dünya yaklaşık 310 blokluk 6400 bölgeye ayrılır (her eski büyük bölge 4 parça; krallık kurunca 4'ü birden gelir). Harita açıkken bölgeye bak: **sol tık** seçer, ikinci sol tık onaylar
(boş bölgeyi al / düşmana savaş aç), **F** hedef işareti koyar, **fare tekerleği** yakınlaştırır, **SHIFT** kapatır.
Yerin yanıp sönen kırmızı ok ve `SEN` yazısıyla gösterilir (koordinatın haritanın üstünde yazar); ekran dışındaysa kenardaki ok yönünü gösterir.
Nether'da üst dünyadaki karşılığı, SMP lobisinde kaldığın yer işaretlenir. Mavi noktalar krallık üyelerindir.

- Kurma: `/krallik kur <isim> <etiket>`. Para hazineye konur (`yatir`, `cek`). Sadece komşu bölgeler alınır; sınır 20 + üye başına 20. Birim alan fiyatı eskisiyle aynı: 4 bölge = eski 1 bölge.
- Topraklarda yabancılar blok kıramaz/koyamaz, sandık açamaz. Bölgeler araziye göre 30 dakikada bir vergi getirir.
- Oyuncu öldürme ödülü (SMP): oyuncu 100, bakan 250, kral 500 Coin; iki krallık savaştaysa 2 katı. Araya başka oyuncu girmeden aynı oyuncu ikinci kez ödül vermez. Öldüren ayrıca ölenin XP'sinin yarısı kadar XP alır (en çok 16.000); ölenin XP'si azalmaz, SMP'de ölünce XP düşmez, yalnız canavar öldürürse %10'u gider. Ayar: `kingdoms.kill-coins*`, `kill-xp-*`, `keep-xp`, `mob-death-xp-loss`.
- Savaş: `/krallik savas <krallık>` (düşmandan biri çevrimiçi olmalı), 5 dk hazırlık + 45 dk. Düşman bölgesinde 30 sn duran alır;
  başkent 240 sn sürer, düşerse savaş biter ve hazinenin %30'u yağmalanır. Toprağı kalmayan krallık yıkılır.
- Kendi toprağında krala +2 kalp ve Hız I, bakanlara Hız I (`king-bonus-hearts`, `leader-speed`).
- Koruma: yeni krallığa 48 saat, savaş sonrası 24 saat. Ayarlar `config.yml` içindeki `kingdoms:` bölümünde.
- `WorldMap` içindeki SIZE/GRID/PARTS/RES sabitleri değiştirilmemeli: kayıtlı topraklar kayar.

**Mod ayrımı:** Oyuncu listesi, çevrimiçi sayısı, sohbet, `/msg`, giriş/çıkış, ölüm, başarım mesajları ve duyurular sadece
aynı moddakilere gider; oyuncu diğer moddakini çevrimdışı görür. Diğer modun komutları kapalıdır (SMP'de `/is`, Skyblock'ta `/sethome`, `/krallik`...).
Yetkili `!` ile başlayan mesajla herkese yazabilir. SMP dosyaları: `clans-smp.yml`, `friends-smp.yml`, `quests.yml` içinde `<uuid>.smp`,
`advancements/<uuid>-smp.json`. Ayrılamayanlar: sunucu adresi, 12 kişilik kontenjan, Minecraft'ın istatistik ekranı ve tarif defteri.

**Savaş kilidi:** Oyuncuya vuran ve vurulan 15 sn boyunca ışınlanma komutlarını kullanamaz; bu sürede çıkan ölür.
**SMP End:** Her pazar 20:00 (İstanbul) sıfırlanır; ejderhayı kesenler coin + anahtar, klanı puan alır.
**Sandık dükkanı (SMP):** Sandığa duvar tabelası as: 1. satır `[Sat]` veya `[Al]`, 2. satır adet, 3. satır fiyat. Eşya = sandıktaki ilk eşya. Dükkan sandığını sadece sahibi açıp kırabilir.

## SMP boss toprakları

`/harita`da element renginde taralı 4 bölge vardır; `/bosslar` (ya da `/bosslar <ates|buz|toprak|firtina>`) durumu gösterir ve arena yolunun başına ışınlar.

| Toprak | Boss | Yaratıklar | Merkez |
|---|---|---|---|
| Kor Diyarı (ateş) | Lav Muhafızı | Köz Akrebi, Alev Ruhu | 2826, -2070 |
| Ebedi Kış (buz) | Buzul Kralı | Buz Kurdu, Kar Devi | -2855, -1373 |
| Kadim Orman (toprak) | Kadim Kök | Taş Böceği, Mantar Muhafız | 852, 3385 |
| Fırtına Yaylası (fırtına) | Fırtına Efendisi | Gök Vatozu, Şimşek Koçu | -3436, 1395 |

- Boss, arenaya biri yaklaşınca yerden çıkar; saldırıları önce yerde kırmızı daireyle gösterir. Can kalabalığa göre artar, %30'un altında öfkelenir. Ölünce 3 saat sonra yeniden doğar.
- Yaratıklar toprağın kenarında 1. seviyedir, merkeze yaklaştıkça 5. seviyeye çıkar: can, hasar ve boy artar. Öldürünce seviye x 8 Coin ve seviye x %0,8 ihtimalle anahtar (sırayla Taşçı, Madenci, Demirci, Kaşif, Şövalye) verir. Bossun çağırdıkları ödül vermez.
- Ödül: 40.000 Coin (hasar payına göre bölünür), 3 anahtar çekilişi (Usta ya da Ejderha) ve 1/30 ihtimalle Pisan Kazma. Çekilişte çok hasar verenin şansı yüksektir. Ayar: `boss-lands`.
- Bu bölgelerde blok kırılmaz/konmaz, ev ve krallık kurulmaz, `/rtp` düşmez. Canavara ölen oyuncunun eşyaları gitmez; arenada oyuncular birbirine vuramaz.
- Biyomlar `world/datapacks/pisan_boss` veri paketinden gelir (plugin yoksa yazar, bir sonraki açılışta yüklenir). Arazi bir kez `/bosslar kur <element>` ile kurulur; `plugins/PisanCore/bosslar.yml`'de `ready` yazmayan toprak kapalıdır.
- Kod: `BossLands` (toprak, yaratık, ödül), `LandBoss` (dövüş), `BossTerrain` (arazi); modeller `pisanpack/bosslar.py`.

## 3B kaynak paketi (`pisanpack/`)
Bütün modeller, dokular, menü arka planları ve sesler `pisanpack/*.py` ile üretilir (Python, Pillow, numpy, ffmpeg):

    python3 pisanpack/build.py <minecraft istemci.jar>

Çıktı: `pisanpack/pisanpack.zip` ve `pisancore/src/main/resources/pack/{modeller,parcalar,harfler}.txt`. Oyuncular paketi GitHub'dan indirir (depo herkese açık kalmalı). Adres ve SHA-1 `pisancore/src/main/resources/pack/paket.txt` içindedir. Paket değişince: zip'i gönder, `paket.txt`'ye o commit'in raw adresini ve yeni `sha1sum` değerini yaz, plugini derle. Başka yerden yayınlamak için config'te `texture-pack.url` ve `sha1`. Paketi yüklemeyen oyuncu her şeyi normal blok/eşya olarak görür.

## Admin komutları
`/mobilya ver <id> [oyuncu]`, `/3d goster [model]` (model galerisi),
`/kasa ver <oyuncu> <kasa> [adet] [sky|smp]`, `/minyon ver <oyuncu> <tür> [seviye] [adet]`, `/event satis|kazma|anahtar <değer> <dk>`, `/event gorev <kaz|oldur|hasat> <adet> <dk>` (ödül: eldeki eşya), `/event huni <kat> <gün>` (spigot.yml, yeniden başlatınca), `/event maden <kırma hızı> <cevher çarpanı> <süre>` (ör. `/event maden 1.75 1.5 30gun sky`; süre: `ay`, `gun`, `saat`, `dk`), `/event durdur` (sona `sky` veya `smp` eklenebilir, yazılmazsa bulunduğun mod), `/boss baslat|durdur|yenidenkur [sky|smp]`, `/bosslar kur|cagir|bitir|yaratik <element>`, `/pisan ver <oyuncu> <set|kask|kilic|sonsuz...>`, `/rutbe ver <oyuncu> <rutbe> [sky|smp]`, `/lobi spawnayarla` (bulunduğun lobi alanı), `/lobi yenidenkur [sky|smp|hub]`, `/lobi kasaayarla <kasa>`, `/smp spawnayarla|spawn|bilgi`, `/eco give|take|set <oyuncu> <miktar> [sky|smp]`, `/harita png`, `/pisancore reload`

## PisanCore derleme
```
cd pisancore && mvn package   # target/PisanCore-1.0.0.jar
```
Ayarlar: `plugins/PisanCore/config.yml` (jeneratör şansları), `plugins/PisanCore/crates.yml` (kasa içerikleri; ödüle `mode: smp` / `mode: sky` yazılırsa yalnız o modda çıkar).
