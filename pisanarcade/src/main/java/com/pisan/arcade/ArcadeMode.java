package com.pisan.arcade;

import org.bukkit.Material;

/** Pisan Arcade oyun türleri. */
enum ArcadeMode {
   BW_SOLO("bedwars", "BedWars Solo", "§c", Material.RED_BED, 8, 1, 2, 8),
   BW_DUO("bedwars", "BedWars İkili", "§c", Material.ORANGE_BED, 6, 2, 2, 12),
   BW_TRIO("bedwars", "BedWars Üçlü", "§c", Material.YELLOW_BED, 4, 3, 2, 12),
   SW_SOLO("skywars", "SkyWars Solo", "§b", Material.ENDER_EYE, 12, 1, 2, 12),
   SW_DUO("skywars", "SkyWars İkili", "§b", Material.ENDER_PEARL, 6, 2, 2, 12),
   TNTRUN("tntrun", "TNT Run", "§6", Material.TNT, 12, 1, 2, 12);

   final String family;
   final String title;
   final String color;
   final Material icon;
   final int maxTeams;
   final int teamSize;
   final int minPlayers;
   final int maxPlayers;

   ArcadeMode(String family, String title, String color, Material icon, int maxTeams, int teamSize, int minPlayers, int maxPlayers) {
      this.family = family;
      this.title = title;
      this.color = color;
      this.icon = icon;
      this.maxTeams = maxTeams;
      this.teamSize = teamSize;
      this.minPlayers = minPlayers;
      this.maxPlayers = Math.min(maxPlayers, maxTeams * teamSize);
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
         default:
            for (ArcadeMode m : values()) {
               if (m.name().equalsIgnoreCase(raw)) {
                  return m;
               }
            }

            return null;
      }
   }
}
