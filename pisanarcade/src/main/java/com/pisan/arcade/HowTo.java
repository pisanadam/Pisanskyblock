package com.pisan.arcade;

import org.bukkit.entity.Player;

/** Moda girince (bekleme alanında) ve oyun başlarken gösterilen kısa "Nasıl oynanır?" açıklamaları. */
final class HowTo {
   private HowTo() {
   }

   static String[] lines(ArcadeMode m) {
      switch (m) {
         case BW_SOLO: case BW_DUO: case BW_TRIO:
            return new String[]{"Adandaki jeneratörden demir/altın topla, köylüden blok, silah ve zırh al.",
               "Rakiplerin yatağını kır: yatağı olmayan ölünce elenir. Kendi yatağını bloklarla koru!"};
         case SW_SOLO: case SW_DUO:
            return new String[]{"Kendi adandaki sandıklardan eşya topla, köprü kurup orta adaya geç.",
               "Rakipleri boşluğa düşür ya da öldür; en son ayakta kalan kazanır."};
         case TNTRUN:
            return new String[]{"Bastığın blok kısa süre sonra düşer: hiç durmadan koş ve zıpla.",
               "Aşağı katlara düşersen oyun sürer; en alttan da düşersen elenirsin."};
         case SPLEEF:
            return new String[]{"Küreğinle rakiplerin altındaki karı kaz (sol tık), onları aşağı düşür.",
               "Düşen elenir; en son kalan kazanır."};
         case BLOCKPARTY:
            return new String[]{"Müzik durunca elinde gösterilen renge koş: diğer renkler yok olur.",
               "Her tur süre kısalır; düşmeyen son kişi kazanır."};
         case KARTOPU:
            return new String[]{"Kartopu fırlat (sağ tık), vurulan rakip geri savrulur.",
               "Rakip takımı arenadan düşür; ayakta kalan takım kazanır."};
         case YUMURTA:
            return new String[]{"Yumurta fırlat (sağ tık): çarptığı yerde patlar ve rakibi uçurur. Sopa da iter.",
               "Yünle köprü kur, rakipleri adadan aşağı at; son kalan takım kazanır."};
         case SUMO:
            return new String[]{"Rakibe vurarak onu platformdan it; düşen elenir.",
               "Platform zamanla küçülür, kenardan uzak dur!"};
         case SAKLAMBAC:
            return new String[]{"Saklanan: 3 sn kıpırdamazsan katı bloğa dönüşürsün, haritaya karış.",
               "Ebe: şüpheli bloklara vur. Bulunan da ebe olur; süre bitince saklananlar kazanır."};
         case PARKUR:
            return new String[]{"Engelli parkuru koşarak ve zıplayarak geç; düşersen son kontrol noktasına dönersin.",
               "Bitişe ilk varan kazanır."};
         case TEKNE:
            return new String[]{"Teknede W ile hızlan, A/D ile dön. Buz pistte virajları erken al.",
               "3 turu ilk bitiren kazanır."};
         case ARABA:
            return new String[]{"Başta arabanı seç (1 Spor, 2 4x4, 3 Ralli). W/S gaz/fren, A/D veya fare direksiyon.",
               "Boşluk el freni (drift). Turları ilk tamamlayan kazanır."};
         case EBE:
            return new String[]{"Elinde TNT varsa birine vurarak devret; süre bitince TNT'li olan patlar.",
               "TNT'li değilsen kaç! En son kalan kazanır."};
         case ZOMBI:
            return new String[]{"İnsansan sopa ve yayla zombileri uzak tut, süre bitene kadar hayatta kal.",
               "Zombiysen insanlara vur: yakaladığın da zombi olur."};
         case ORS:
            return new String[]{"Gökten örsler yağar: yere düşen gölgelerden uzak dur.",
               "Örs çarpan elenir; en son kalan kazanır."};
         case LAV:
            return new String[]{"Lav sürekli yükselir: bloklardan tırmanarak yukarı çık.",
               "Lava değen elenir; en son kalan kazanır."};
         case ZEMIN:
            return new String[]{"Zeminin parçaları sırayla kaybolur: sağlam bloklara geç.",
               "Düşen elenir; en son kalan kazanır."};
         case SANDALYE:
            return new String[]{"Müzik çalarken çemberde dolaş. Müzik durunca boş bir sandalyeye sağ tıkla.",
               "Her tur bir sandalye eksilir; sandalyesiz kalan elenir."};
         case KRAL:
            return new String[]{"Tepedeki alanda dur, durduğun her saniye puan kazanırsın.",
               "Sopayla diğerlerini tepeden it; süre bitince en çok puanı olan kazanır."};
         case BAYRAK:
            return new String[]{"Rakip üsteki bayrağa git, üzerinden geçerek al.",
               "Bayrağı kendi üssüne getir; taşıyan ölürse bayrak düşer. En çok bayrak getiren takım kazanır."};
         case ROKET:
            return new String[]{"W/S gaz/fren, A/D veya fare direksiyon, Boşluk zıplama/takla. Sarı pedler turbo doldurur.",
               "Dev topu rakip kaleye sok. Turboyla rakibe çarpmak onu patlatır!"};
         case FUTBOL:
            return new String[]{"Topa vurarak (sol tık) ya da çarparak sür.",
               "Topu rakip kaleye sok; süre sonunda çok gol atan takım kazanır."};
         case ALTIN:
            return new String[]{"Arenaya düşen altınları üzerinden geçerek topla; altın blok daha değerli.",
               "Sopayla rakibe vurup altınını düşürebilirsin; süre bitince en çok altını olan kazanır."};
         case BOYA:
            return new String[]{"Boya topu fırlat (sağ tık): düştüğü yerdeki zemin takımının rengine boyanır.",
               "Süre bitince zeminin en çok yerini boyayan takım kazanır."};
         case KOYUN:
            return new String[]{"Koyunlara sopayla vurarak onları kendi takımının ağılına doğru it.",
               "Ağıla giren koyun puan olur; en çok koyun toplayan takım kazanır."};
         case OKCU:
            return new String[]{"Alevli okları rakiplerin altındaki bloklara at, blokları yok et.",
               "Düşen elenir; en son kalan kazanır."};
         case HEDEF:
            return new String[]{"Beliren hedef bloklarını yayınla vur (oklar bitmez). Altın hedef daha çok puan.",
               "Süre bitince en çok puanı olan kazanır."};
         case TEKVURUS:
            return new String[]{"Tek okun var ve her ok tek atışta öldürür. Okun bitince kılıçla dövüş.",
               "Her öldürme bir ok kazandırır; 20 öldürmeye ilk ulaşan kazanır."};
         case SILAH:
            return new String[]{"Her öldürmede silahın değişir (bir sonraki silaha geçersin).",
               "Son silah sopadır: sopayla da öldürmeyi ilk başaran kazanır."};
         case KAZMA:
            return new String[]{"Kazmanla rakip kuleleri ve çekirdeği kaz; yünle kendi kuleni onar.",
               "Çekirdeği ilk yıkılan takım kaybeder."};
         case DOMUZ:
            return new String[]{"Domuza bin; havuçlu çubuğu elinde tut, domuz baktığın yöne koşar. Sağ tık hızlandırır.",
               "Pisti ilk bitiren kazanır."};
         case HALKA:
            return new String[]{"Platformdan atla, Boşluk ile süzül, havai fişekle (sağ tık) hızlan.",
               "Halkalardan sırayla geç; en çok puanı toplayan kazanır."};
         case DUSUS:
            return new String[]{"Kuyuya atla, düşerken engellere değmeden dipteki suya in.",
               "3 kuleyi ilk bitiren kazanır."};
         case AT:
            return new String[]{"Ata bin; W ile koş, Boşluk ile engellerin üstünden zıpla.",
               "Pisti ilk bitiren kazanır."};
         case MIZRAK:
            return new String[]{"Atının üstünde rakibe doğru koş ve mızrakla vur.",
               "Atından düşen elenir; en son kalan kazanır."};
         case YAPTAHMIN:
            return new String[]{"Sıra sende ise sana verilen kelimeyi alana bloklarla inşa et (kelimeyi yazamazsın).",
               "Diğerleri kelimeyi sohbete yazarak tahmin eder; erken bilen daha çok puan alır."};
         case KARMA:
            return new String[]{"Her dakika yeni bir mini görev gelir; görevi sohbet ve ekranın üstünde görürsün.",
               "Görevi yapınca puan alırsın; en çok puanı olan kazanır."};
         default:
            return new String[]{m.about == null ? "" : m.about};
      }
   }

   static void send(Player p, ArcadeMode m) {
      p.sendMessage("§8§m                    §r §e§lNASIL OYNANIR? §8§m                    ");
      p.sendMessage(m.display());
      for (String l : lines(m)) {
         if (!l.isEmpty()) p.sendMessage("§7» §f" + l);
      }
      p.sendMessage("§8§m                                                            ");
   }
}
