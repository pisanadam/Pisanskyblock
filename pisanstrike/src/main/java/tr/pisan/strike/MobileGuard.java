package tr.pisan.strike;

import java.lang.reflect.Method;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

/**
 * Canli sunucudaki jar'a sonradan eklenmis Pisan Mobil korumasi (tr.pisan.mobile.Guard, kaynagi depoda yok;
 * derlenmis sinifi src/main/resources altinda). Pisan Mobil oyuncularini dereceli siradan uzak tutar.
 * Sinif yoksa hicbir sey yapmaz.
 */
final class MobileGuard {
   private static Class<?> guard;
   private static boolean missing;

   private MobileGuard() {
   }

   private static Class<?> cls() {
      if (guard == null && !missing) {
         try {
            guard = Class.forName("tr.pisan.mobile.Guard");
         } catch (Throwable t) {
            missing = true;
         }
      }

      return guard;
   }

   static void install(Plugin plugin) {
      try {
         Class<?> c = cls();
         if (c != null) {
            c.getMethod("install", Plugin.class).invoke(null, plugin);
         }
      } catch (Throwable t) {
         plugin.getLogger().warning("Pisan Mobil korumasi yuklenemedi: " + t);
      }
   }

   /** true: oyuncu dereceli siraya alinmamali (Guard mesaji kendisi gosterir). */
   static boolean blockRanked(Player p, int key) {
      try {
         Class<?> c = cls();
         if (c != null) {
            Method m = c.getMethod("strike", Player.class, int.class);
            return (Boolean) m.invoke(null, p, key);
         }
      } catch (Throwable ignored) {
      }

      return false;
   }
}
