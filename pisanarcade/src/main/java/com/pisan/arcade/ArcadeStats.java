package com.pisan.arcade;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

/** Bütün mini oyunlarda ortak seviye ve istatistik kaydı. */
final class ArcadeStats {
   static final String[] KEYS = new String[]{"games", "wins", "kills", "finals", "beds", "deaths", "xp"};
   private final ArcadePlugin plugin;
   private final File file;
   private final Map<UUID, Map<String, Integer>> data = new ConcurrentHashMap<>();
   private final Map<UUID, String> names = new ConcurrentHashMap<>();
   private boolean dirty;

   ArcadeStats(ArcadePlugin plugin) {
      this.plugin = plugin;
      this.file = new File(plugin.getDataFolder(), "arcade-stats.yml");
      YamlConfiguration yml = YamlConfiguration.loadConfiguration(this.file);
      ConfigurationSection players = yml.getConfigurationSection("players");
      if (players != null) {
         for (String key : players.getKeys(false)) {
            try {
               UUID id = UUID.fromString(key);
               ConfigurationSection s = players.getConfigurationSection(key);
               Map<String, Integer> m = new ConcurrentHashMap<>();

               for (String k : s.getKeys(false)) {
                  if (s.isInt(k)) {
                     m.put(k, s.getInt(k));
                  }
               }

               this.data.put(id, m);
               this.names.put(id, s.getString("name", "?"));
            } catch (IllegalArgumentException ignored) {
            }
         }
      }
   }

   void name(UUID id, String name) {
      this.names.put(id, name);
   }

   int get(UUID id, String key) {
      Map<String, Integer> m = this.data.get(id);
      return m == null ? 0 : m.getOrDefault(key, 0);
   }

   void add(UUID id, String key, int amount) {
      this.data.computeIfAbsent(id, k -> new ConcurrentHashMap<>()).merge(key, amount, Integer::sum);
      this.dirty = true;
   }

   static int level(int xp) {
      // Seviye n için gereken toplam XP: 50*n*(n-1). 1→0, 2→100, 3→300, 4→600 ...
      int n = 1;

      while (50 * (n + 1) * n <= xp && n < 500) {
         n++;
      }

      return n;
   }

   static int levelFloor(int level) {
      return 50 * level * (level - 1);
   }

   int level(UUID id) {
      return level(this.get(id, "xp"));
   }

   static String color(int level) {
      if (level >= 50) {
         return "§d";
      } else if (level >= 30) {
         return "§c";
      } else if (level >= 20) {
         return "§6";
      } else if (level >= 10) {
         return "§b";
      } else {
         return level >= 5 ? "§a" : "§7";
      }
   }

   String tag(UUID id) {
      int lv = this.level(id);
      return color(lv) + "[" + lv + "✫] ";
   }

   List<UUID> top(String key, int limit) {
      List<UUID> ids = new ArrayList<>(this.data.keySet());
      ids.sort((a, b) -> Integer.compare(this.get(b, key), this.get(a, key)));
      return ids.size() > limit ? ids.subList(0, limit) : ids;
   }

   String name(UUID id) {
      return this.names.getOrDefault(id, "?");
   }

   void save() {
      if (this.dirty) {
         this.dirty = false;
         YamlConfiguration yml = new YamlConfiguration();

         for (Map.Entry<UUID, Map<String, Integer>> e : this.data.entrySet()) {
            String base = "players." + e.getKey();
            yml.set(base + ".name", this.names.getOrDefault(e.getKey(), "?"));

            for (Map.Entry<String, Integer> v : e.getValue().entrySet()) {
               yml.set(base + "." + v.getKey(), v.getValue());
            }
         }

         try {
            this.plugin.getDataFolder().mkdirs();
            yml.save(this.file);
         } catch (IOException ex) {
            this.plugin.getLogger().log(Level.WARNING, "arcade-stats.yml kaydedilemedi", ex);
         }
      }
   }
}
