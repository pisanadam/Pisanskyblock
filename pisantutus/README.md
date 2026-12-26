# PisanTutus 1.0.0

Tactical Arsenal (Counter Craft) 2.2.0 için istemci eklentisi: silahlar CS2'deki yer ve açıyla, iki elle tutulur.

- Kurulum: Minecraft 26.3 + Fabric; `mods` klasörüne Tactical Arsenal 2.2.0 ve Fabric API'nin yanına konur. Tactical Arsenal olmadan açılmaz.
- Namlu, modun kendi tablosundaki CS2 namlu noktasına asılır; görüş açısı CS2 `viewmodel_fov 60` değerine çevrilir.
- Şarjör kayıtları göz uzayına çevrilir (modda eksenler ters); sol el şarjörü ve kurma kolunu izler, AWP/SSG sürgüsünü sağ el çeker.
- Koşma pozu kapalı, yürüme sallanması üçte bire iner.
- Modun jar'ı ya da dosyaları bu depoda yoktur.

Derleme: `CP=<minecraft+fabric+mixin yolları> TA=<tactical arsenal jar> JAVA_HOME=<java 25> bash build.sh`
