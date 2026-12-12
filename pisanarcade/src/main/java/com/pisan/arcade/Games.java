package com.pisan.arcade;

import java.util.ArrayList;
import java.util.List;

/** Yeni (botlu) Arcade oyunlarının fabrikası. */
final class Games {
   private Games() {
   }

   static ArcadeGame create(Arcade a, ArcadeMode m, int slot) {
      switch (m) {
         case SUMO:
            return new SumoGame(a, m, slot);
         case ORS:
            return new AnvilGame(a, m, slot);
         case LAV:
            return new LavaGame(a, m, slot);
         case ZEMIN:
            return new FloorGame(a, m, slot);
         case OKCU:
            return new BowSpleefGame(a, m, slot);
         case EBE:
            return new TntTagGame(a, m, slot);
         case SANDALYE:
            return new ChairsGame(a, m, slot);
         case KRAL:
            return new KingGame(a, m, slot);
         case ALTIN:
            return new GoldGame(a, m, slot);
         case HEDEF:
            return new TargetGame(a, m, slot);
         case TEKVURUS:
            return new OitcGame(a, m, slot);
         case SILAH:
            return new GunGame(a, m, slot);
         case BAYRAK:
            return new FlagGame(a, m, slot);
         case ROKET:
            return new RocketGame(a, m, slot);
         case FUTBOL:
            return new FootballGame(a, m, slot);
         case BOYA:
            return new PaintGame(a, m, slot);
         case KOYUN:
            return new SheepGame(a, m, slot);
         case KAZMA:
            return new PickaxeGame(a, m, slot);
         case YUMURTA:
            return new EggWarsGame(a, m, slot);
         case PARKUR:
            return new ParkourGame(a, m, slot);
         case ARABA:
            return new CarRaceGame(a, m, slot);
         case TEKNE:
            return new BoatRaceGame(a, m, slot);
         case DOMUZ:
            return new PigRaceGame(a, m, slot);
         case AT:
            return new HorseRaceGame(a, m, slot);
         case HALKA:
            return new RingsGame(a, m, slot);
         case DUSUS:
            return new DropperGame(a, m, slot);
         case SAKLAMBAC:
            return new HideSeekGame(a, m, slot);
         case ZOMBI:
            return new ZombieGame(a, m, slot);
         case MIZRAK:
            return new JoustGame(a, m, slot);
         case YAPTAHMIN:
            return new BuildGuessGame(a, m, slot);
         case KARMA:
            return new MixGame(a, m, slot);
         default:
            return null;
      }
   }

   /** Arcade sunucusunda açık modlar: eski 4 + yazılmış yeni modlar. */
   static final java.util.Set<ArcadeMode> READY = java.util.EnumSet.of(
      ArcadeMode.SUMO, ArcadeMode.ORS, ArcadeMode.LAV, ArcadeMode.ZEMIN, ArcadeMode.OKCU, ArcadeMode.EBE, ArcadeMode.SANDALYE, ArcadeMode.KRAL,
      ArcadeMode.ALTIN, ArcadeMode.HEDEF, ArcadeMode.TEKVURUS, ArcadeMode.SILAH, ArcadeMode.BAYRAK, ArcadeMode.FUTBOL, ArcadeMode.ROKET, ArcadeMode.BOYA, ArcadeMode.KOYUN,
      ArcadeMode.KAZMA, ArcadeMode.YUMURTA, ArcadeMode.PARKUR, ArcadeMode.TEKNE, ArcadeMode.ARABA, ArcadeMode.DOMUZ, ArcadeMode.AT, ArcadeMode.HALKA, ArcadeMode.DUSUS,
      ArcadeMode.SAKLAMBAC, ArcadeMode.ZOMBI, ArcadeMode.MIZRAK, ArcadeMode.YAPTAHMIN, ArcadeMode.KARMA
   );

   static List<ArcadeMode> arcadeModes() {
      List<ArcadeMode> out = new ArrayList<>(List.of(ArcadeMode.TNTRUN, ArcadeMode.SPLEEF, ArcadeMode.BLOCKPARTY, ArcadeMode.KARTOPU));
      for (ArcadeMode m : ArcadeMode.values()) {
         if (READY.contains(m)) {
            out.add(m);
         }
      }
      return out;
   }
}
