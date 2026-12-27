# PisanTutus 1.0.0

Tactical Arsenal (Counter Craft) 2.2.0 için istemci eklentisi: silahlar CS2'deki yer ve açıyla, iki elle tutulur.

- Kurulum: Minecraft 26.3 + Fabric; `mods` klasörüne Tactical Arsenal 2.2.0 ve Fabric API'nin yanına konur. Tactical Arsenal olmadan açılmaz.
- Namlu, modun kendi tablosundaki CS2 namlu noktasına asılır; görüş açısı CS2 `viewmodel_fov 60` değerine çevrilir.
- Şarjör kayıtları göz uzayına çevrilir (modda eksenler ters); sol el şarjörü ve kurma kolunu izler, AWP/SSG sürgüsünü sağ el çeker.
- Koşma pozu kapalı, yürüme sallanması üçte bire iner.
- Modun jar'ı ya da dosyaları bu depoda yoktur.

Derleme: `CP=<minecraft+fabric+mixin yolları> TA=<tactical arsenal jar> JAVA_HOME=<java 25> bash build.sh`

## Modun içine eklenmiş sürüm

Mod sahibinin isteğiyle tutuş, Tactical Arsenal 2.2.1'in içine de konur; o sürümde bu eklenti ayrıca kurulmaz (`breaks`):

`python3 -I birlestir.py <2.2.0 jar> target/PisanTutus-1.0.0.jar target/Tactical-Arsenal-2.2.1+mc26.3.jar 2.2.1`

## Tek jar, 1.21.11 – 26.4.1 (Tactical Arsenal 2.2.2)

- `surumler/hepsi.sh`: modun kodunu her aralığa (1.21.11, 26.1.x, 26.2, 26.3, 26.4.x) uyarlar, `surumler/paket.py` hepsini tek jar'a koyar. Model, doku ve sesler dışarıda bir kez durur; kod jar'ları `META-INF/jars` içindedir ve Fabric Loader uygun olanı seçer.
- 26.1 için modun 26.2 kodu, 26.4 için 26.3 kodu `surumler/arac/Yama.java` ile yamalanır; eksik çağrıların karşılığı `surumler/<aralık>/` altındadır.
- 1.21.11 kodu Fabric ara adlarıyla çalışır; tutuş kodu tiny-remapper ile çevrilir.
- Minecraft 26.3 tuş numaralarını değiştirdi: 2.2.0/2.2.1'de 26.3'te şarjör tuşu yukarı oka düşüyordu, 2.2.2'de R.
- 2.2.3: el çizimi kamera dönüşüyle başladığı için sallanma azaltması bazı yönlerde kamera dönüşünü de azaltıyordu (silah kayıyor, ışınlanıyor, kol uzuyordu). Kamera dönüşü artık oyuncunun bakışından alınır (`Tutus.calm`).
