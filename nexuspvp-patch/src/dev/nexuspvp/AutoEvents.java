package dev.nexuspvp;

import java.lang.reflect.Field;
import java.util.Collection;
import java.util.UUID;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

/** Ana lobide yeterli bos oyuncu varken her 8 dakikada bir sirayla etkinlik (/etkinlik) acar. */
final class AutoEvents {
   static final String[] TYPES = new String[]{"sumo", "spleef", "sonkalan", "oitc", "tepe", "okyagmuru", "ruzgar", "mizrak", "takim"};
   static final long INTERVAL_MS = 480000L;
   static final int MIN_IDLE = 4;
   private final NexusPlugin plugin;
   private long last = System.currentTimeMillis();
   private int index;

   AutoEvents(NexusPlugin plugin) {
      this.plugin = plugin;
   }

   void start() {
      // Takimli PvP siralari (canli NexusPlugin'e dokunmadan burada baslatilir)
      if (TeamQueues.INSTANCE == null) {
         new TeamQueues(this.plugin).enable();
      }
      Bukkit.getScheduler().runTaskTimer(this.plugin, this::tick, 400L, 200L);
   }

   private void tick() {
      try {
         if (!this.plugin.modernMode() || this.plugin.botDuels() == null) {
            return;
         }
         long now = System.currentTimeMillis();
         if (now - this.last < INTERVAL_MS) {
            return;
         }
         EventGames events = this.plugin.botDuels().events();
         Field stageField = EventGames.class.getDeclaredField("stage");
         stageField.setAccessible(true);
         Object stage = stageField.get(events);
         if (!"NONE".equals(((Enum<?>) stage).name())) {
            return;
         }
         Field cooldown = EventGames.class.getDeclaredField("cooldownUntil");
         cooldown.setAccessible(true);
         if (now < cooldown.getLong(events)) {
            return;
         }
         int idle = 0;
         for (Player p : Bukkit.getOnlinePlayers()) {
            if (this.plugin.partyReady(p)) {
               idle++;
            }
         }
         if (idle < MIN_IDLE) {
            return;
         }
         String type = TYPES[this.index++ % TYPES.length];
         BotDuels bots = this.plugin.botDuels();
         String kit = null;
         if ("sonkalan".equals(type) || "takim".equals(type) || "tepe".equals(type)) {
            kit = bots.pickKit("sword", "vanilla", "axe");
         }
         String style = "ruzgar".equals(type) || "mizrak".equals(type) ? bots.pickKit("mace", "spearmace") : (kit != null ? kit : bots.pickKit("sword", "vanilla"));
         set(events, "type", type);
         set(events, "kit", kit);
         set(events, "style", style);
         set(events, "host", UUID.randomUUID());
         set(events, "count", 60);
         Field waitingField = EventGames.class.getDeclaredField("waiting");
         waitingField.setAccessible(true);
         ((Collection<?>) waitingField.get(events)).clear();
         @SuppressWarnings({"unchecked", "rawtypes"})
         Object lobby = Enum.valueOf((Class) stage.getClass(), "LOBBY");
         stageField.set(events, lobby);
         this.last = now;
         Bukkit.broadcastMessage("§8§m------------------------------");
         Bukkit.broadcastMessage("§6§lOTOMATİK ETKİNLİK §8» " + EventGames.title(type) + (kit != null ? " §8• §f" + this.plugin.kitRegistry().displayName(kit) : ""));
         Bukkit.broadcastMessage("§7" + EventGames.about(type));
         Bukkit.broadcastMessage("§7Katılmak için: §a§l/etkinlik katil §8• §e60 sn");
         Bukkit.broadcastMessage("§8§m------------------------------");
      } catch (ReflectiveOperationException | RuntimeException e) {
         this.plugin.getLogger().log(Level.FINE, "Otomatik etkinlik açılamadı", e);
         this.last = System.currentTimeMillis();
      }
   }

   private static void set(Object target, String name, Object value) throws ReflectiveOperationException {
      Field f = EventGames.class.getDeclaredField(name);
      f.setAccessible(true);
      f.set(target, value);
   }
}
