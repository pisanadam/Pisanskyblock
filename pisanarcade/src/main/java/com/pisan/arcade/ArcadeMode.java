package com.pisan.arcade;

import org.bukkit.Material;

/** Pisan Arcade oyun türleri. */
enum ArcadeMode {
   BW_SOLO("bedwars", "BedWars Solo", "§c", Material.RED_BED, 8, 1, 2, 8),
   BW_DUO("bedwars", "BedWars İkili", "§c", Material.ORANGE_BED, 6, 2, 2, 12),
   BW_TRIO("bedwars", "BedWars Üçlü", "§c", Material.YELLOW_BED, 4, 3, 2, 12),
   SW_SOLO("skywars", "SkyWars Solo", "§b", Material.ENDER_EYE, 12, 1, 2, 12),
   SW_DUO("skywars", "SkyWars İkili", "§b", Material.ENDER_PEARL, 6, 2, 2, 12),
   TNTRUN("tntrun", "TNT Run", "§6", Material.TNT, 12, 1, 2, 12),
   SPLEEF("spleef", "Spleef", "§f", Material.DIAMOND_SHOVEL, 12, 1, 2, 12),
   BLOCKPARTY("blockparty", "Blok Partisi", "§d", Material.JUKEBOX, 16, 1, 2, 16),
   KARTOPU("kartopu", "Kartopu Savaşı", "§b", Material.SNOWBALL, 2, 6, 2, 12),
   // ---- botlu yeni oyunlar (family, başlık, renk, simge, takım, takım boyu, min, max, bot doldurma)
   YUMURTA("yumurta", "Yumurta Savaşları", "§e", Material.EGG, 4, 2, 2, 8, 8, "Adalarda yumurtayla rakibi aşağı at!"),
   SUMO("sumo", "Sumo", "§6", Material.SLIME_BALL, 8, 1, 2, 8, 4, "Platformda itiş kakış, düşen elenir!"),
   SAKLAMBAC("saklambac", "Saklambaç", "§2", Material.OAK_LEAVES, 12, 1, 3, 10, 6, "Bloğa dönüş, ebeden saklan!"),
   PARKUR("parkur", "Parkur Yarışı", "§a", Material.LEATHER_BOOTS, 12, 1, 2, 12, 4, "Engelli parkuru ilk bitiren kazanır!"),
   TEKNE("tekne", "Buz Tekne Yarışı", "§b", Material.OAK_BOAT, 12, 1, 2, 10, 6, "Buz pistlerde 3 tur tekne yarışı!"),
   ARABA("araba", "Araba Yarışı", "§c", Material.MINECART, 8, 1, 2, 8, 6, "Spor, 4x4 ve ralli arabalarıyla yarış!"),
   EBE("ebe", "TNT Ebe", "§c", Material.FLINT_AND_STEEL, 12, 1, 2, 12, 6, "TNT'yi başkasına vur, patlama!"),
   ZOMBI("zombi", "Zombi Salgını", "§2", Material.ZOMBIE_HEAD, 12, 1, 3, 12, 6, "Zombiler herkesi çevirmeye çalışır!"),
   ORS("ors", "Örs Yağmuru", "§7", Material.ANVIL, 12, 1, 2, 12, 6, "Düşen örslerden kaç!"),
   LAV("lav", "Yükselen Lav", "§6", Material.LAVA_BUCKET, 12, 1, 2, 12, 6, "Lav yükselir, yukarı tırman!"),
   ZEMIN("zemin", "Kayıp Zemin", "§5", Material.PURPLE_CONCRETE, 12, 1, 2, 12, 6, "Zemin kaybolur, düşmeyen kazanır!"),
   SANDALYE("sandalye", "Sandalye Kapmaca", "§d", Material.OAK_STAIRS, 12, 1, 3, 12, 6, "Müzik durunca sandalyeye otur!"),
   KRAL("kral", "Kral Tepesi", "§6", Material.GOLDEN_HELMET, 12, 1, 2, 12, 6, "Tepede en uzun kalan kazanır!"),
   BAYRAK("bayrak", "Bayrak Kapmaca", "§9", Material.WHITE_BANNER, 2, 4, 2, 8, 6, "Rakibin bayrağını üssüne getir!"),
   ROKET("roket", "Roket Lig", "§9", Material.FIREWORK_ROCKET, 2, 3, 2, 6, 6, "Roketli arabalarla dev topu kaleye sok!"),
   FUTBOL("futbol", "Pisan Futbol", "§a", Material.SLIME_BLOCK, 2, 4, 2, 8, 6, "Dev topu rakip kaleye sok!"),
   ALTIN("altin", "Altın Avı", "§e", Material.GOLD_NUGGET, 12, 1, 2, 12, 6, "En çok altını toplayan kazanır!"),
   BOYA("boya", "Boya Savaşı", "§d", Material.PINK_DYE, 2, 4, 2, 8, 6, "Zemini kendi renginle boya!"),
   KOYUN("koyun", "Koyun Topla", "§f", Material.WHITE_WOOL, 4, 2, 2, 8, 8, "Koyunları kendi ağılına sür!"),
   OKCU("okcu", "Okçu Spleef", "§f", Material.BOW, 12, 1, 2, 12, 6, "Alevli okla rakibin altını yok et!"),
   HEDEF("hedef", "Hedef Atış", "§c", Material.TARGET, 12, 1, 2, 12, 4, "Beliren hedefleri vur, puan topla!"),
   TEKVURUS("tekvurus", "Tek Vuruş", "§4", Material.ARROW, 12, 1, 2, 12, 6, "Tek ok, tek vuruş, 20 öldürme!"),
   SILAH("silah", "Silah Oyunu", "§6", Material.IRON_SWORD, 12, 1, 2, 12, 6, "Her öldürmede silahın değişir!"),
   KAZMA("kazma", "Kazma Düellosu", "§7", Material.IRON_PICKAXE, 4, 1, 2, 4, 4, "Rakibin kulesini kaz, yık!"),
   DOMUZ("domuz", "Domuz Yarışı", "§d", Material.CARROT_ON_A_STICK, 8, 1, 2, 8, 6, "Domuzla pistte yarış!"),
   HALKA("halka", "Halka Uçuşu", "§b", Material.ELYTRA, 12, 1, 2, 12, 4, "Elytra ile halkalardan geç!"),
   DUSUS("dusus", "Düşüş", "§3", Material.WATER_BUCKET, 12, 1, 2, 12, 4, "Engellere çarpmadan suya düş!"),
   AT("at", "At Yarışı", "§6", Material.SADDLE, 8, 1, 2, 8, 6, "Atlarla engelli pistte yarış!"),
   MIZRAK("mizrak", "Mızrak Turnuvası", "§e", Material.TRIDENT, 8, 1, 2, 8, 4, "Atlı mızrak düellosu!"),
   YAPTAHMIN("yaptahmin", "Yap ve Tahmin Et", "§b", Material.BRICKS, 12, 1, 2, 10, 4, "Kelimeyi inşa et, diğerleri bilsin!"),
   KARMA("karma", "Mini Oyun Karması", "§d", Material.NOTE_BLOCK, 12, 1, 2, 12, 6, "Her dakika yeni bir mini görev!");

   final String family;
   final String title;
   final String color;
   final Material icon;
   final int maxTeams;
   final int teamSize;
   final int minPlayers;
   final int maxPlayers;
   /** Botlarla oynanabilir mi; boş sırayı kaç kişiye kadar botla doldurur. */
   final boolean bots;
   final int botFill;
   final String about;

   ArcadeMode(String family, String title, String color, Material icon, int maxTeams, int teamSize, int minPlayers, int maxPlayers) {
      this(family, title, color, icon, maxTeams, teamSize, minPlayers, maxPlayers, 0, null);
   }

   ArcadeMode(String family, String title, String color, Material icon, int maxTeams, int teamSize, int minPlayers, int maxPlayers, int botFill, String about) {
      this.bots = botFill > 0;
      this.botFill = botFill;
      this.about = about;
      this.family = family;
      this.title = title;
      this.color = color;
      this.icon = icon;
      this.maxTeams = maxTeams;
      this.teamSize = teamSize;
      this.minPlayers = minPlayers;
      this.maxPlayers = Math.min(maxPlayers, maxTeams * teamSize);
   }

   String key() {
      switch (this) {
         case BW_SOLO:
            return "bwsolo";
         case BW_DUO:
            return "bwikili";
         case BW_TRIO:
            return "bwuclu";
         case SW_SOLO:
            return "swsolo";
         case SW_DUO:
            return "swikili";
         default:
            return this.family;
      }
   }

   String display() {
      return this.color + "§l" + this.title;
   }

   static ArcadeMode parse(String raw) {
      if (raw == null) {
         return null;
      }

      switch (raw.toLowerCase(java.util.Locale.ROOT).replace("_", "").replace("-", "")) {
         case "bedwars":
         case "bw":
         case "bwsolo":
         case "bedwarssolo":
            return BW_SOLO;
         case "bwduo":
         case "bwikili":
         case "bedwarsduo":
         case "bedwarsikili":
            return BW_DUO;
         case "bwtrio":
         case "bwuclu":
         case "bedwarstrio":
         case "bedwarsuclu":
            return BW_TRIO;
         case "skywars":
         case "sw":
         case "swsolo":
         case "skywarssolo":
            return SW_SOLO;
         case "swduo":
         case "swikili":
         case "skywarsduo":
         case "skywarsikili":
            return SW_DUO;
         case "tntrun":
         case "tnt":
            return TNTRUN;
         case "spleef":
            return SPLEEF;
         case "blockparty":
         case "blokpartisi":
         case "blok":
            return BLOCKPARTY;
         case "kartopu":
         case "kartopusavasi":
         case "snowball":
            return KARTOPU;
         default:
            String n = norm(raw);
            for (ArcadeMode m : values()) {
               if (m.name().equalsIgnoreCase(raw) || m.family.equals(n) || norm(m.title).equals(n)) {
                  return m;
               }
            }

            return null;
      }
   }

   static String norm(String raw) {
      String s = raw.toLowerCase(java.util.Locale.forLanguageTag("tr"));
      s = s.replace("ı", "i").replace("ş", "s").replace("ğ", "g").replace("ü", "u").replace("ö", "o").replace("ç", "c").replace("â", "a");
      return s.replaceAll("[^a-z0-9]", "");
   }
}
