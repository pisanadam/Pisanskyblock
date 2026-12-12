package com.pisan.arcade;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.LinkedHashSet;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.stream.Stream;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFadeEvent;
import org.bukkit.event.block.BlockFormEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.block.BlockSpreadEvent;
import org.bukkit.event.block.LeavesDecayEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerBedEnterEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

/** Pisan Arcade: takımlı BedWars, SkyWars, TNT Run, otomatik sıra, otomatik etkinlik ve ortak seviye. */
final class Arcade implements Listener, CommandExecutor, TabCompleter {
   static final String WORLD = "pisan_arcade";
   static final int SLOTS = 8;
   final ArcadePlugin plugin;
   final ArcadeStats stats;
   final NamespacedKey cookie = new NamespacedKey("pisan", "arcade");
   final List<ArcadeGame> games = new ArrayList<>();
   final Map<UUID, ArcadeGame> byPlayer = new HashMap<>();
   /** Bot varlık kimliği -> bot */
   final Map<UUID, ArcadeBot> botByEntity = new HashMap<>();
   ArcadeParty party;
   private final boolean[] slotBusy = new boolean[SLOTS];
   private final Random random = new Random();
   private final List<int[]> clearing = new ArrayList<>();
   World world;
   /** Bu sunucuda açık olan oyunlar ve menü başlığı (PvP: Takım Oyunları, Arcade: Mini Oyunlar). */
   final List<ArcadeMode> modes;
   final String title;

   Arcade(ArcadePlugin plugin) {
      this.plugin = plugin;
      this.party = new ArcadeParty(this);
      this.stats = new ArcadeStats(plugin);
      this.modes = plugin.arcadeModes();
      this.title = plugin.arcadeTitle();
   }

   boolean enabled(String family) {
      for (ArcadeMode m : this.modes) {
         if (m.family.equals(family)) {
            return true;
         }
      }

      return false;
   }

   int familySize(String family) {
      int n = 0;

      for (ArcadeMode m : this.modes) {
         if (m.family.equals(family)) {
            n++;
         }
      }

      return n;
   }

   static String familyName(String family) {
      switch (family) {
         case "bedwars":
            return "Bed Wars";
         case "skywars":
            return "Sky Wars";
         case "tntrun":
            return "TNT Run";
         case "spleef":
            return "Spleef";
         case "blockparty":
            return "Blok Partisi";
         case "kartopu":
            return "Kartopu Savaşı";
         default:
            for (ArcadeMode m : ArcadeMode.values()) {
               if (m.family.equals(family)) {
                  return m.title;
               }
            }
            return family;
      }
   }

   // ---------------------------------------------------------------- kurulum

   void enable() {
      World old = Bukkit.getWorld(WORLD);
      if (old == null) {
         Path dir = new File(Bukkit.getWorldContainer(), WORLD).toPath();
         if (Files.isDirectory(dir)) {
            try (Stream<Path> walk = Files.walk(dir)) {
               walk.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
            } catch (IOException e) {
               this.plugin.getLogger().warning("Eski arcade dünyası silinemedi: " + e);
            }
         }

         WorldCreator creator = new WorldCreator(WORLD);
         creator.generator(new Arcade.Void());
         creator.generateStructures(false);
         this.world = creator.createWorld();
      } else {
         this.world = old;
      }

      if (this.world == null) {
         throw new IllegalStateException("Arcade dünyası oluşturulamadı");
      }

      this.rule(GameRule.DO_MOB_SPAWNING, false);
      this.rule(GameRule.DO_DAYLIGHT_CYCLE, false);
      this.rule(GameRule.DO_WEATHER_CYCLE, false);
      this.rule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
      this.rule(GameRule.DO_FIRE_TICK, false);
      this.rule(GameRule.SHOW_DEATH_MESSAGES, false);
      this.rule(GameRule.DO_IMMEDIATE_RESPAWN, true);
      this.rule(GameRule.MOB_GRIEFING, false);
      this.world.setTime(6000L);
      this.world.setStorm(false);
      this.world.setThundering(false);
      this.world.setAutoSave(false);
      this.plugin.getServer().getPluginManager().registerEvents(this, this.plugin);

      for (String name : Arrays.asList("oyunlar", "bedwars", "skywars", "tntrun", "spleef", "blockparty", "kartopu", "seviye", "parti")) {
         PluginCommand c = this.plugin.getCommand(name);
         if (c != null) {
            c.setExecutor(this);
            c.setTabCompleter(this);
         }
      }

      // önceki çalışmadan kalan (temizlenmemiş) arenalar
      for (int slot : this.dirtySlots()) {
         if (slot >= 0 && slot < SLOTS) {
            int r = 160;
            int cx = slot * 1000;
            this.slotBusy[slot] = true;
            this.clearing.add(new int[]{slot, cx - r, cx + r, -r, r, ArcadeGame.BASE_Y - 40, ArcadeGame.WAIT_Y + 8, cx - r});
         }
      }

      Bukkit.getScheduler().runTaskTimer(this.plugin, this::tick, 1L, 1L);
      Bukkit.getScheduler().runTaskTimer(this.plugin, this.stats::save, 1200L, 1200L);
      List<String> names = new ArrayList<>();

      for (ArcadeMode m : this.modes) {
         names.add(m.title);
      }

      this.plugin.getLogger().info("PISAN ARCADE READY • " + this.title + ": " + String.join(" • ", names));
   }

   private <T> void rule(GameRule<T> rule, T value) {
      try {
         this.world.setGameRule(rule, value);
      } catch (RuntimeException ignored) {
      }
   }

   void shutdown() {
      for (ArcadeGame g : new ArrayList<>(this.games)) {
         for (Player p : g.online()) {
            this.byPlayer.remove(p.getUniqueId());
            if (p.getScoreboard() == g.board) {
               p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
            }

            try {
               this.plugin.toLobby(p);
            } catch (RuntimeException ignored) {
            }
         }
      }

      this.games.clear();
      this.stats.save();
   }

   // ---------------------------------------------------------------- sorgular

   boolean owns(World w) {
      return w != null && w == this.world;
   }

   boolean busy(UUID id) {
      return this.byPlayer.containsKey(id);
   }

   boolean inGame(UUID id) {
      return this.byPlayer.containsKey(id);
   }

   ArcadeGame game(UUID id) {
      return this.byPlayer.get(id);
   }

   ArcadeGame gameAt(org.bukkit.Location l) {
      if (!this.owns(l.getWorld())) {
         return null;
      } else {
         for (ArcadeGame g : this.games) {
            if (g.inside(l)) {
               return g;
            }
         }

         return null;
      }
   }

   String chatTag(UUID id) {
      return this.stats.tag(id);
   }

   boolean allowsCommand(String message) {
      String raw = message.substring(1).toLowerCase(Locale.ROOT).split("\\s+")[0];
      if (raw.contains(":")) {
         raw = raw.substring(raw.indexOf(58) + 1);
      }

      return Arrays.asList("leave", "ayril", "hub", "lobby", "lobi", "spawn", "oyunlar", "arcade", "seviye", "level", "ping", "msg", "tell", "w", "r", "reply", "pc", "partychat", "bedwars", "skywars", "tntrun", "bw", "sw", "spleef", "blockparty", "blokpartisi", "kartopu", "takimoyunlari", "to", "miniyunlar")
         .contains(raw);
   }

   int waiting(ArcadeMode mode) {
      int n = 0;

      for (ArcadeGame g : this.games) {
         if (g.mode == mode && (g.state == ArcadeGame.State.WAITING || g.state == ArcadeGame.State.STARTING)) {
            n += g.players.size();
         }
      }

      return n;
   }

   int playing(ArcadeMode mode) {
      int n = 0;

      for (ArcadeGame g : this.games) {
         if (g.mode == mode && g.state == ArcadeGame.State.LIVE) {
            n += g.players.size();
         }
      }

      return n;
   }

   // ---------------------------------------------------------------- giriş / çıkış

   void join(Player p, ArcadeMode mode) {
      if (!this.modes.contains(mode)) {
         this.plugin.tell(p, mode.display() + " §7bu sunucuda yok.");
         return;
      }

      ArcadeGame current = this.byPlayer.get(p.getUniqueId());
      if (current != null) {
         if (current.mode == mode && current.joinable()) {
            this.plugin.tell(p, "Zaten " + mode.display() + " §7sırasındasın.");
            return;
         }

         if (current.state == ArcadeGame.State.LIVE && current.alive.contains(p.getUniqueId())) {
            this.plugin.tell(p, "Oyun sürerken başka oyuna geçemezsin. Önce §b/leave");
            return;
         }

         this.leave(p, false);
      }

      if (!this.plugin.partyReady(p)) {
         this.plugin.tell(p, "Şu an başka bir oyundasın ya da sıradasın. Önce §b/leave");
         return;
      }

      ArcadeParty.Party party = this.party.of(p.getUniqueId());
      if (party != null) {
         if (!party.leader.equals(p.getUniqueId())) {
            this.plugin.tell(p, "Partidesin; oyunu §eparti lideri §7seçer. §8(§b/parti ayril§8)");
            return;
         }
         if (party.members.size() > 1 || party.bots > 0) {
            this.party.start(p, mode);
            return;
         }
      }

      ArcadeGame target = null;

      for (ArcadeGame g : this.games) {
         if (g.mode == mode && g.joinable() && (target == null || g.players.size() > target.players.size())) {
            target = g;
         }
      }

      if (target == null) {
         int slot = -1;

         for (int i = 0; i < SLOTS; i++) {
            if (!this.slotBusy[i]) {
               slot = i;
               break;
            }
         }

         if (slot < 0) {
            this.plugin.tell(p, "Bütün arenalar dolu. Biraz sonra tekrar dene.");
            return;
         }

         try {
            this.slotBusy[slot] = true;
            this.markDirty(slot, true);
            target = this.create(mode, slot);
            this.games.add(target);
         } catch (RuntimeException e) {
            this.slotBusy[slot] = false;
            this.plugin.getLogger().log(Level.SEVERE, "Arcade oyunu kurulamadı", e);
            this.plugin.tell(p, "Oyun hazırlanamadı. Tekrar dene.");
            return;
         }
      }

      this.byPlayer.put(p.getUniqueId(), target);
      target.add(p);
   }

   /** Kullanılan arenaları dosyada tut: sunucu oyun ortasında kapanırsa açılışta temizlenir. */
   void markDirty(int slot, boolean on) {
      java.util.Set<Integer> d = this.dirtySlots();
      if (on ? d.add(slot) : d.remove(slot)) {
         try {
            StringBuilder sb = new StringBuilder();
            for (int i : d) {
               sb.append(i).append('\n');
            }
            Files.writeString(this.dirtyFile(), sb.toString());
         } catch (IOException ignored) {
         }
      }
   }

   private Path dirtyFile() {
      return new File(this.plugin.getDataFolder(), "dirty-slots.txt").toPath();
   }

   java.util.Set<Integer> dirtySlots() {
      java.util.Set<Integer> d = new java.util.TreeSet<>();
      try {
         if (Files.exists(this.dirtyFile())) {
            for (String l : Files.readAllLines(this.dirtyFile())) {
               if (!l.isBlank()) {
                  d.add(Integer.parseInt(l.trim()));
               }
            }
         }
      } catch (IOException | NumberFormatException ignored) {
      }
      return d;
   }

   int freeSlot() {
      for (int i = 0; i < SLOTS; i++) {
         if (!this.slotBusy[i]) {
            return i;
         }
      }
      return -1;
   }

   /** Özel (parti/bot) oyun kurar: üyeler + botlar. */
   ArcadeGame startPrivate(List<Player> members, ArcadeMode mode, int botCount, int skill) {
      return this.startPrivate(members, mode, botCount, skill, false);
   }

   ArcadeGame startPrivate(List<Player> members, ArcadeMode mode, int botCount, int skill, boolean training) {
      if (!this.modes.contains(mode)) {
         return null;
      }
      int want = Math.min(mode.maxPlayers, members.size() + (mode.bots ? botCount : 0));
      if (mode.bots && !training) {
         want = Math.max(want, Math.min(mode.maxPlayers, Math.max(mode.minPlayers, members.size() + botCount)));
      }
      int min = training ? 1 : mode.minPlayers;
      if (want < min || members.size() > mode.maxPlayers) {
         for (Player m : members) {
            this.plugin.tell(m, mode.display() + (mode.bots ? " §7için oyuncu sayısı uygun değil." : " §7botlarla oynanamaz; en az §f" + mode.minPlayers + " §7oyuncu gerekir."));
         }
         return null;
      }
      int slot = this.freeSlot();
      if (slot < 0) {
         for (Player m : members) {
            this.plugin.tell(m, "Bütün arenalar dolu. Biraz sonra tekrar dene.");
         }
         return null;
      }
      ArcadeGame g;
      try {
         this.slotBusy[slot] = true;
         this.markDirty(slot, true);
         g = this.create(mode, slot);
         g.privateGame = true;
         g.training = training;
         this.games.add(g);
      } catch (RuntimeException e) {
         this.slotBusy[slot] = false;
         this.plugin.getLogger().log(Level.SEVERE, "Arcade oyunu kurulamadı", e);
         return null;
      }
      for (Player m : members) {
         ArcadeGame cur = this.byPlayer.get(m.getUniqueId());
         if (cur != null) {
            this.leave(m, false);
         }
         this.byPlayer.put(m.getUniqueId(), g);
         g.add(m);
      }
      while (mode.bots && g.count() < want && g.addBot(skill) != null) {
      }
      return g;
   }

   private ArcadeGame create(ArcadeMode mode, int slot) {
      ArcadeGame extra = Games.create(this, mode, slot);
      if (extra != null) {
         return extra;
      }
      switch (mode.family) {
         case "bedwars":
            return new BedWarsGame(this, mode, slot);
         case "skywars":
            return new SkyWarsGame(this, mode, slot);
         case "spleef":
            return new SpleefGame(this, mode, slot);
         case "blockparty":
            return new BlockPartyGame(this, mode, slot);
         case "kartopu":
            return new SnowballGame(this, mode, slot);
         default:
            return new TntRunGame(this, mode, slot);
      }
   }

   /** Oyuncuyu oyundan çıkarır; ışınlamaz (çağıran ışınlar). */
   void leave(Player p, boolean disconnected) {
      ArcadeGame g = this.byPlayer.remove(p.getUniqueId());
      if (g != null) {
         g.remove(p, disconnected);
         if (!disconnected) {
            p.setGameMode(GameMode.ADVENTURE);
         }
      }
   }

   /** Arcade içinden lobiye dönüş. */
   void leaveToLobby(Player p) {
      this.leave(p, false);
      this.plugin.toLobby(p);
      this.plugin.tell(p, "Arcade lobisine döndün. Tekrar oynamak için zümrüde tıkla ya da §a/oyunlar");
   }

   void finished(ArcadeGame g) {
      for (ArcadeBot b : new ArrayList<>(g.bots.values())) {
         b.despawn();
      }
      if (this.games.remove(g)) {
         try {
            if (g instanceof RaceGame rg) {
               rg.releaseChunks();
            }
            Model3D.clear(g);
            g.cleanup();
         } catch (RuntimeException ignored) {
         }
         for (UUID id : new ArrayList<>(g.players)) {
            Player p = Bukkit.getPlayer(id);
            if (this.byPlayer.get(id) == g) {
               this.byPlayer.remove(id);
            }

            if (p != null && p.isOnline()) {
               if (p.getScoreboard() == g.board) {
                  p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
               }

               this.plugin.toLobby(p);
               this.plugin.tell(p, "Tekrar oynamak için §a/oyunlar §7ya da zümrüde tıkla.");
            }
         }

         for (Entity e : this.world.getEntities()) {
            if (!(e instanceof Player) && g.inside(e.getLocation())) {
               e.remove();
            }
         }

         int r = g.radius() + 22;
         this.clearing.add(new int[]{g.slot, g.center.getBlockX() - r, g.center.getBlockX() + r, g.center.getBlockZ() - r, g.center.getBlockZ() + r, g.minY() - 2, ArcadeGame.WAIT_Y + 8, g.center.getBlockX() - r});
         this.stats.save();
      }
   }

   private void clearStep() {
      if (!this.clearing.isEmpty()) {
         int[] c = this.clearing.get(0);
         int columns = 0;

         while (columns < 300) {
            int x = c[7];

            for (int z = c[3]; z <= c[4]; z++) {
               for (int y = c[5]; y <= c[6]; y++) {
                  Block b = this.world.getBlockAt(x, y, z);
                  if (b.getType() != Material.AIR) {
                     b.setType(Material.AIR, false);
                  }
               }

               columns++;
            }

            c[7]++;
            if (c[7] > c[2]) {
               this.clearing.remove(0);
               this.slotBusy[c[0]] = false;
               this.markDirty(c[0], false);
               return;
            }
         }
      }
   }

   private void tick() {
      for (ArcadeGame g : new ArrayList<>(this.games)) {
         try {
            g.tick();
         } catch (RuntimeException e) {
            this.plugin.getLogger().log(Level.SEVERE, "Arcade oyun hatası: " + g.mode, e);
            g.state = ArcadeGame.State.ENDING;
            g.message("§cOyunda bir hata oluştu; lobiye dönülüyor.");
            this.finished(g);
         }
      }

      this.clearStep();
   }

   // ---------------------------------------------------------------- lobi çerezi (lobi portalından gelen)

   void joined(Player p) {
      Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
         if (p.isOnline()) {
            try {
               p.retrieveCookie(this.cookie).whenComplete((data, error) -> {
                  if (error == null && data != null && data.length > 0 && data.length < 64) {
                     String wanted = new String(data, StandardCharsets.UTF_8);
                     Bukkit.getScheduler().runTask(this.plugin, () -> {
                        if (p.isOnline()) {
                           try {
                              p.storeCookie(this.cookie, new byte[0]);
                           } catch (RuntimeException ignored) {
                           }

                           this.portal(p, wanted);
                        }
                     });
                  }
               });
            } catch (RuntimeException | LinkageError ignored) {
            }
         }
      }, 20L);
   }

   private void portal(Player p, String wanted) {
      if ("menu".equals(wanted) || "minigames".equals(wanted)) {
         this.menu(p);
      } else if (this.familySize(wanted) > 1) {
         this.menu(p, wanted);
      } else {
         ArcadeMode m = ArcadeMode.parse(wanted);
         if (m != null) {
            this.join(p, m);
         }
      }
   }

   // ---------------------------------------------------------------- menüler

   static final class Menu implements InventoryHolder {
      final String kind;
      final ArcadeGame game;
      Inventory inventory;

      Menu(String kind, ArcadeGame game) {
         this.kind = kind;
         this.game = game;
      }

      public Inventory getInventory() {
         return this.inventory;
      }
   }

   /** Menude ek dugme (NexusPvP: Takimli PvP). Ayarli degilse gosterilmez. */
   static java.util.function.Function<Player, List<String>> EXTRA_LORE;
   static java.util.function.Consumer<Player> EXTRA_OPEN;
   static final int EXTRA_SLOT = 31;

   boolean ownsMenu(Inventory inv) {
      return inv != null && inv.getHolder() instanceof Arcade.Menu;
   }

   void menu(Player p) {
      this.menu(p, null);
   }

   void menu(Player p, String family) {
      Arcade.Menu holder = new Arcade.Menu(family == null ? "main" : "main:" + family, null);
      Inventory inv = Bukkit.createInventory(holder, 54, family == null ? "§8" + this.title : "§8" + this.title + " §7» §0" + familyName(family));
      holder.inventory = inv;
      ItemStack pane = Menus.item(Material.BLACK_STAINED_GLASS_PANE, " ");

      for (int i = 0; i < 54; i++) {
         inv.setItem(i, pane);
      }

      int[] slots = this.menuSlots();
      ArcadeMode[] modes = this.modes.toArray(new ArcadeMode[0]);

      for (int i = 0; i < modes.length; i++) {
         ArcadeMode m = modes[i];
         boolean highlight = family != null && family.equals(m.family);
         List<String> lore = new ArrayList<>();
         lore.add("§7" + this.about(m));
         lore.add("");
         lore.add("§7Takım: §f" + (m.teamSize == 1 ? "Tek başına" : m.teamSize + " kişilik takımlar"));
         lore.add("§7Bekleyen: §a" + this.waiting(m) + "§7/" + m.maxPlayers + " §8• §7Oynayan: §f" + this.playing(m));
         lore.add("");
         lore.add("§e▶ Sol tık: katıl");
         if (m.bots) {
            lore.add("§b▶ Sağ tık: botlarla hemen oyna");
         }
         ItemStack item = Menus.item(m.icon, m.display() + (highlight ? " §a§l★" : ""), lore.toArray(new String[0]));
         if (highlight) {
            org.bukkit.inventory.meta.ItemMeta meta = item.getItemMeta();
            meta.setEnchantmentGlintOverride(true);
            item.setItemMeta(meta);
         }

         inv.setItem(slots[i], item);
      }

      int lv = this.stats.level(p.getUniqueId());
      int xp = this.stats.get(p.getUniqueId(), "xp");
      inv.setItem(
         47,
         Menus.item(
            Material.EXPERIENCE_BOTTLE,
            "§a§lSEVİYEN: " + ArcadeStats.color(lv) + lv + "✫",
            "§7XP: §f" + xp + " §8/ §f" + ArcadeStats.levelFloor(lv + 1),
            "§7Galibiyet: §f" + this.stats.get(p.getUniqueId(), "wins") + " §8• §7Öldürme: §f" + this.stats.get(p.getUniqueId(), "kills"),
            "§7Final: §f" + this.stats.get(p.getUniqueId(), "finals") + " §8• §7Yatak: §f" + this.stats.get(p.getUniqueId(), "beds"),
            "",
            "§7Galibiyet §f+100 §7• Öldürme §f+10 §7• Final §f+20",
            "§7Yatak §f+30 §7• Her oyun §f+15"
         )
      );
      inv.setItem(51, Menus.item(Material.GOLD_BLOCK, "§e§lLİDERLER", "§7En yüksek seviyeler", "", "§e▶ Tıkla: listeyi gör"));
      inv.setItem(49, Menus.item(Material.CAKE, "§d§lPARTİ & BOTLAR", "§7Arkadaşlarını davet et, partiye bot ekle", "§7ve birlikte oyna.", "", "§e▶ Tıkla: parti menüsü"));
      inv.setItem(53, Menus.item(Material.BARRIER, "§cKapat"));
      if (EXTRA_OPEN != null && EXTRA_LORE != null && this.modes.size() <= 7) {
         inv.setItem(EXTRA_SLOT, Menus.item(Material.IRON_SWORD, "§c§lTAKIMLI PVP", EXTRA_LORE.apply(p).toArray(new String[0])));
      }
      p.openInventory(inv);
   }

   // ---------------------------------------------------------------- antrenman

   void trainingMenu(Player p) {
      Arcade.Menu holder = new Arcade.Menu("training", null);
      Inventory inv = Bukkit.createInventory(holder, 54, "§8Antrenman");
      holder.inventory = inv;
      ItemStack pane = Menus.item(Material.BLACK_STAINED_GLASS_PANE, " ");
      for (int i = 36; i < 54; i++) {
         inv.setItem(i, pane);
      }
      for (int i = 0; i < this.modes.size() && i < 36; i++) {
         ArcadeMode m = this.modes.get(i);
         List<String> lore = new ArrayList<>();
         lore.add("§7" + this.about(m));
         lore.add("");
         lore.add("§e▶ Sol tık: tek başına / partinle");
         if (m.bots) {
            lore.add("§b▶ Sağ tık: botlara karşı");
         }
         lore.add("§8İstatistik ve seviye etkilenmez.");
         inv.setItem(i, Menus.item(m.icon, m.display(), lore.toArray(new String[0])));
      }
      inv.setItem(49, Menus.item(Material.TARGET, "§b§lANTRENMAN", "§7Her modu istediğin kadar dene.", "§7Parti liderisen tüm parti gelir.", "§7Sıra beklemez, puan yazılmaz."));
      inv.setItem(53, Menus.item(Material.BARRIER, "§cKapat"));
      p.openInventory(inv);
   }

   void startTraining(Player p, ArcadeMode m, boolean withBots) {
      List<Player> members = new ArrayList<>();
      ArcadeParty.Party party = this.party.of(p.getUniqueId());
      if (party != null) {
         if (!party.leader.equals(p.getUniqueId())) {
            this.plugin.tell(p, "Partiyle antrenmanı parti lideri başlatır. Tek başına için önce §f/parti ayril");
            return;
         }
         for (UUID id : party.members) {
            Player mp = Bukkit.getPlayer(id);
            ArcadeGame cur = mp == null ? null : this.game(id);
            if (mp != null && (cur == null || cur.state != ArcadeGame.State.LIVE || !cur.alive.contains(id))) {
               members.add(mp);
            }
         }
      } else {
         ArcadeGame cur = this.game(p.getUniqueId());
         if (cur != null && cur.state == ArcadeGame.State.LIVE && cur.alive.contains(p.getUniqueId())) {
            this.plugin.tell(p, "Oyun sürerken antrenmana geçemezsin. Önce §b/leave");
            return;
         }
         members.add(p);
      }
      if (members.size() > m.maxPlayers) {
         this.plugin.tell(p, "Partin bu mod için kalabalık (en fazla " + m.maxPlayers + ").");
         return;
      }
      int bots = 0;
      if (m.bots) {
         if (withBots) {
            bots = Math.max(1, Math.min(m.maxPlayers, Math.max(m.botFill, m.minPlayers)) - members.size());
         } else if (m.minPlayers > 2) {
            // rol oyunlari (ebe, saklambac...) en az kadar botla calisir
            bots = Math.max(0, m.minPlayers - members.size());
         }
      }
      ArcadeGame g = this.startPrivate(members, m, bots, party == null ? 2 : party.skill, true);
      if (g != null) {
         for (Player mp : members) {
            this.plugin.tell(mp, "§b§lANTRENMAN §8• " + m.display() + (g.bots.isEmpty() ? "" : " §8• §7" + g.bots.size() + " bot") + " §7• puan yazılmaz. Çıkmak için §b/leave");
         }
      }
   }

   int[] menuSlots() {
      if (this.modes.size() > 7) {
         int[] out = new int[Math.min(36, this.modes.size())];
         for (int i = 0; i < out.length; i++) {
            out[i] = i;
         }
         return out;
      }
      int n = Math.min(7, this.modes.size());
      if (n == 4) {
         return new int[]{10, 12, 14, 16};
      } else {
         int[] out = new int[n];
         int start = 13 - (n - 1) / 2;

         for (int i = 0; i < n; i++) {
            out[i] = start + i;
         }

         return out;
      }
   }

   String about(ArcadeMode m) {
      if (m.about != null) {
         return m.about;
      }
      switch (m.family) {
         case "bedwars":
            return "Yatağını koru, rakip yatakları kır!";
         case "skywars":
            return "Adalarda sandıkları yağmala, son kalan kazanır!";
         case "spleef":
            return "Kürekle karı kaz, rakipleri aşağı düşür!";
         case "blockparty":
            return "Müzik durunca doğru renge koş!";
         case "kartopu":
            return "İki takım, kartopu ve yumurta savaşı!";
         default:
            return "Bastığın blok düşer; en son düşen kazanır!";
      }
   }

   @EventHandler(priority = EventPriority.LOW)
   public void menuClick(InventoryClickEvent e) {
      if (e.getInventory().getHolder() instanceof Arcade.Menu && e.getWhoClicked() instanceof Player) {
         e.setCancelled(true);
         Arcade.Menu holder = (Arcade.Menu)e.getInventory().getHolder();
         Player p = (Player)e.getWhoClicked();
         if (e.getClickedInventory() == e.getInventory()) {
            int slot = e.getRawSlot();
            if (holder.kind.startsWith("main")) {
               int[] slots = this.menuSlots();

               for (int i = 0; i < slots.length; i++) {
                  if (slots[i] == slot) {
                     p.closeInventory();
                     ArcadeMode m = this.modes.get(i);
                     if (e.getClick().isRightClick() && m.bots) {
                        this.party.playWithBots(p, m);
                     } else {
                        this.join(p, m);
                     }
                     return;
                  }
               }

               if (slot == EXTRA_SLOT && EXTRA_OPEN != null && this.modes.size() <= 7) {
                  EXTRA_OPEN.accept(p);
               } else if (slot == 51) {
                  p.closeInventory();
                  this.top(p);
               } else if (slot == 49) {
                  this.party.menu(p);
               } else if (slot == 53) {
                  p.closeInventory();
               }
            } else if (holder.kind.equals("training")) {
               if (slot >= 0 && slot < Math.min(36, this.modes.size())) {
                  p.closeInventory();
                  this.startTraining(p, this.modes.get(slot), e.getClick().isRightClick());
               } else if (slot == 53) {
                  p.closeInventory();
               }
            } else if (holder.kind.startsWith("party")) {
               this.party.click(p, holder.kind, slot, e.getClick());
            } else if (holder.game != null && this.byPlayer.get(p.getUniqueId()) == holder.game) {
               holder.game.menuClick(p, holder.kind, slot, e.getClick());
            }
         }
      }
   }

   @EventHandler(priority = EventPriority.LOW)
   public void menuDrag(InventoryDragEvent e) {
      if (e.getInventory().getHolder() instanceof Arcade.Menu) {
         e.setCancelled(true);
      }
   }

   // ---------------------------------------------------------------- komutlar

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      if ("oyunlar".equals(command.getName()) && args.length >= 3 && "test".equalsIgnoreCase(args[0]) && sender.hasPermission("pisanarcade.admin")) {
         // yönetici/konsol: /oyunlar test <oyuncu> <mod> [bot] [zorluk]
         Player t = Bukkit.getPlayerExact(args[1]);
         ArcadeMode m = ArcadeMode.parse(args[2]);
         if (t == null || m == null) {
            sender.sendMessage("oyuncu ya da mod yok");
            return true;
         }
         int n = args.length >= 4 ? Integer.parseInt(args[3]) : m.botFill - 1;
         int sk = args.length >= 5 ? Integer.parseInt(args[4]) : 1;
         ArcadeGame g = this.startPrivate(List.of(t), m, n, sk);
         sender.sendMessage(g == null ? "baslatilamadi" : "baslatildi: " + m + " bot=" + g.bots.size());
         return true;
      }
      if (!(sender instanceof Player)) {
         sender.sendMessage("Bu komut oyun içinden kullanılır.");
         return true;
      } else {
         Player p = (Player)sender;
         String name = command.getName();
         if ("parti".equals(name)) {
            this.party.command(p, args);
            return true;
         }
         if ("seviye".equals(name)) {
            if (args.length >= 1 && ("top".equalsIgnoreCase(args[0]) || "liderler".equalsIgnoreCase(args[0]))) {
               this.top(p);
            } else {
               UUID id = p.getUniqueId();
               String shown = p.getName();
               if (args.length >= 1) {
                  Player other = Bukkit.getPlayerExact(args[0]);
                  if (other == null) {
                     this.plugin.tell(p, "Oyuncu çevrim içi değil.");
                     return true;
                  }

                  id = other.getUniqueId();
                  shown = other.getName();
               }

               int lv = this.stats.level(id);
               this.plugin.tell(p, "§f" + shown + " §8» " + ArcadeStats.color(lv) + "Seviye " + lv + "✫ §8• §7XP §f" + this.stats.get(id, "xp"));
               this.plugin.tell(
                  p,
                  "§7Oyun §f" + this.stats.get(id, "games") + " §8• §7Galibiyet §f" + this.stats.get(id, "wins") + " §8• §7Öldürme §f" + this.stats.get(id, "kills")
                     + " §8• §7Final §f" + this.stats.get(id, "finals") + " §8• §7Yatak §f" + this.stats.get(id, "beds")
               );
               List<String> per = new ArrayList<>();
               Set<String> seen = new LinkedHashSet<>();

               for (ArcadeMode m : this.modes) {
                  if (seen.add(m.family)) {
                     per.add("§7" + familyName(m.family) + " §f" + this.stats.get(id, "wins_" + m.family));
                  }
               }

               this.plugin.tell(p, String.join(" §8• ", per) + " §7galibiyet");
            }

            return true;
         } else if ("oyunlar".equals(name)) {
            if (args.length >= 1) {
               ArcadeMode m = ArcadeMode.parse(args[0]);
               if (m != null) {
                  this.join(p, m);
                  return true;
               }

               if ("ayril".equalsIgnoreCase(args[0]) || "leave".equalsIgnoreCase(args[0])) {
                  if (this.inGame(p.getUniqueId())) {
                     this.leaveToLobby(p);
                  }

                  return true;
               }
            }

            this.menu(p);
            return true;
         } else {
            ArcadeMode m = null;
            if (!this.enabled(name)) {
               this.plugin.tell(p, familyName(name) + " §7bu sunucuda yok.");
               return true;
            }

            if ("bedwars".equals(name)) {
               m = ArcadeMode.parse(args.length == 0 ? "bwsolo" : "bw" + args[0]);
               if (m == null || !m.family.equals("bedwars")) {
                  this.menu(p, "bedwars");
                  return true;
               }
            } else if ("skywars".equals(name)) {
               m = ArcadeMode.parse(args.length == 0 ? "swsolo" : "sw" + args[0]);
               if (m == null || !m.family.equals("skywars")) {
                  this.menu(p, "skywars");
                  return true;
               }
            } else {
               m = ArcadeMode.parse(name);
            }

            if (m != null) {
               this.join(p, m);
            }

            return true;
         }
      }
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      if (args.length != 1) {
         return new ArrayList<>();
      } else {
         String name = command.getName();
         List<String> values;
         if ("bedwars".equals(name)) {
            values = Arrays.asList("solo", "ikili", "uclu");
         } else if ("skywars".equals(name)) {
            values = Arrays.asList("solo", "ikili");
         } else if ("oyunlar".equals(name)) {
            values = new ArrayList<>();

            for (ArcadeMode m : this.modes) {
               values.add(m.key());
            }

            values.add("ayril");
         } else {
            values = "seviye".equals(name) ? Arrays.asList("top") : "parti".equals(name) ? this.party.complete() : new ArrayList<>();
         }

         List<String> out = new ArrayList<>();

         for (String v : values) {
            if (v.startsWith(args[0].toLowerCase(Locale.ROOT))) {
               out.add(v);
            }
         }

         return out;
      }
   }

   void top(Player p) {
      p.sendMessage("§8§m              §r §e§lLİDERLER §8§m              ");
      int i = 1;

      for (UUID id : this.stats.top("xp", 10)) {
         int lv = this.stats.level(id);
         p.sendMessage("§e" + i++ + ". " + ArcadeStats.color(lv) + "[" + lv + "✫] §f" + this.stats.name(id) + " §8• §7" + this.stats.get(id, "wins") + " galibiyet");
      }
   }

   // ---------------------------------------------------------------- olaylar (yalnız arcade dünyası)

   private ArcadeGame of(Player p) {
      return this.owns(p.getWorld()) ? this.byPlayer.get(p.getUniqueId()) : null;
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void damage(EntityDamageEvent e) {
      if (this.owns(e.getEntity().getWorld())) {
         if (e.getEntity() instanceof Player) {
            Player p = (Player)e.getEntity();
            ArcadeGame g = this.byPlayer.get(p.getUniqueId());
            if (g == null) {
               e.setCancelled(true);
               if (e.getCause() == EntityDamageEvent.DamageCause.VOID) {
                  Bukkit.getScheduler().runTask(this.plugin, () -> this.plugin.toLobby(p));
               }
            } else {
               g.damage(e, p);
            }
         } else if (ArcadeBot.is(e.getEntity())) {
            ArcadeBot b = this.botByEntity.get(e.getEntity().getUniqueId());
            if (b == null || b.game.state != ArcadeGame.State.LIVE || !b.game.alive.contains(b.id)) {
               e.setCancelled(true);
               return;
            }
            UUID att = null;
            if (e instanceof org.bukkit.event.entity.EntityDamageByEntityEvent) {
               Entity d = ((org.bukkit.event.entity.EntityDamageByEntityEvent)e).getDamager();
               ArcadeBot ab = this.botOf(d);
               Player ap = b.game.attacker(d);
               att = ab != null ? ab.id : ap != null ? ap.getUniqueId() : null;
               if (att != null && (att.equals(b.id) || !b.game.alive.contains(att))) {
                  e.setCancelled(true);
                  return;
               }
               if (att != null && b.game.mode.teamSize > 1 && java.util.Objects.equals(b.game.team.get(att), b.game.team.get(b.id))) {
                  e.setCancelled(true);
                  return;
               }
               if (att != null) {
                  b.game.lastHit.put(b.id, att);
                  b.game.lastHitAt.put(b.id, System.currentTimeMillis());
               }
            }
            b.stun = Math.max(b.stun, 8);
            b.game.botDamage(e, b, att);
            if (!e.isCancelled() && (e.getCause() == EntityDamageEvent.DamageCause.VOID || e.getFinalDamage() >= b.entity.getHealth())) {
               e.setCancelled(true);
               b.game.botKill(b, e.getCause());
            }
         } else if (e.getEntity() instanceof org.bukkit.entity.Villager || e.getEntity() instanceof org.bukkit.entity.Display) {
            e.setCancelled(true);
         } else {
            ArcadeGame g = this.gameAt(e.getEntity().getLocation());
            if (g != null) {
               g.onEntityDamage(e);
            } else {
               e.setCancelled(true);
            }
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGHEST)
   public void death(PlayerDeathEvent e) {
      ArcadeGame g = this.of(e.getEntity());
      if (g != null || this.owns(e.getEntity().getWorld())) {
         e.setCancelled(true);
         e.getDrops().clear();
         e.setDeathMessage(null);
         Player p = e.getEntity();
         p.setHealth(p.getMaxHealth());
         if (g != null) {
            g.kill(p, EntityDamageEvent.DamageCause.CUSTOM);
         }
      }
   }

   @EventHandler
   public void respawn(PlayerRespawnEvent e) {
      ArcadeGame g = this.of(e.getPlayer());
      if (g != null) {
         e.setRespawnLocation(g.state == ArcadeGame.State.LIVE ? g.spectateSpot() : g.waitSpot());
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void food(FoodLevelChangeEvent e) {
      if (e.getEntity() instanceof Player) {
         ArcadeGame g = this.of((Player)e.getEntity());
         if (g != null && (!g.hunger() || g.state != ArcadeGame.State.LIVE) || g == null && this.owns(e.getEntity().getWorld())) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void move(PlayerMoveEvent e) {
      if (this.owns(e.getTo().getWorld())) {
         Player p = e.getPlayer();
         ArcadeGame g = this.byPlayer.get(p.getUniqueId());
         if (g == null) {
            if (!p.hasPermission("pisanarcade.admin")) {
               Bukkit.getScheduler().runTask(this.plugin, () -> this.plugin.toLobby(p));
            }
         } else if (e.getFrom().getBlockX() != e.getTo().getBlockX() || e.getFrom().getBlockY() != e.getTo().getBlockY() || e.getFrom().getBlockZ() != e.getTo().getBlockZ()) {
            if (g.state != ArcadeGame.State.LIVE) {
               if (e.getTo().getY() < ArcadeGame.WAIT_Y - 6) {
                  this.plugin.teleport(p, g.state == ArcadeGame.State.ENDING ? g.spectateSpot() : g.waitSpot());
               }
            } else if (!g.alive.contains(p.getUniqueId())) {
               if (!g.inside(e.getTo()) || e.getTo().getY() < g.minY() - 10 || e.getTo().getY() > ArcadeGame.WAIT_Y + 20) {
                  this.plugin.teleport(p, g.spectateSpot());
               }
            } else if (e.getTo().getY() < g.minY()) {
               g.kill(p, EntityDamageEvent.DamageCause.VOID);
            } else if (!g.inside(e.getTo())) {
               e.setTo(e.getFrom());
            } else {
               g.onMove(e);
            }
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void place(BlockPlaceEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         ArcadeGame g = this.of(e.getPlayer());
         if (g != null && g.state == ArcadeGame.State.LIVE && g.alive.contains(e.getPlayer().getUniqueId())) {
            e.setCancelled(false);
            g.onPlace(e);
         } else if (!e.getPlayer().hasPermission("pisanarcade.admin") || g != null) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void breakBlock(BlockBreakEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         ArcadeGame g = this.of(e.getPlayer());
         if (g != null && g.state == ArcadeGame.State.LIVE && g.alive.contains(e.getPlayer().getUniqueId())) {
            e.setCancelled(false);
            g.onBreak(e);
         } else if (!e.getPlayer().hasPermission("pisanarcade.admin") || g != null) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void bucket(PlayerBucketEmptyEvent e) {
      if (this.owns(e.getPlayer().getWorld())) {
         ArcadeGame g = this.of(e.getPlayer());
         Block target = e.getBlockClicked().getRelative(e.getBlockFace());
         if (g != null && g.state == ArcadeGame.State.LIVE && g.alive.contains(e.getPlayer().getUniqueId()) && g.canPlace(e.getPlayer(), target)) {
            g.placed.add(ArcadeGame.key(target));
         } else {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void interact(PlayerInteractEvent e) {
      Player p = e.getPlayer();
      if (this.owns(p.getWorld())) {
         ArcadeGame g = this.byPlayer.get(p.getUniqueId());
         ItemStack held = e.getItem();
         boolean right = e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK;
         if (g == null) {
            e.setCancelled(true);
         } else if (g.state != ArcadeGame.State.LIVE || !g.alive.contains(p.getUniqueId())) {
            e.setCancelled(true);
            if (right && held != null && e.getHand() == org.bukkit.inventory.EquipmentSlot.HAND) {
               if (held.getType() == Material.RED_BED) {
                  this.leaveToLobby(p);
               } else if (held.getType() == Material.EMERALD) {
                  this.menu(p);
               }
            }
         } else {
            if (e.getClickedBlock() != null && e.getClickedBlock().getType().name().endsWith("_BED") && right && !p.isSneaking()) {
               e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            }

            Block clicked = e.getClickedBlock();
            if (clicked != null && right && Arrays.asList("CRAFTING_TABLE", "FURNACE", "ANVIL", "ENCHANTING_TABLE", "BREWING_STAND", "SMITHING_TABLE", "LOOM", "GRINDSTONE", "STONECUTTER")
               .contains(clicked.getType().name()) && !g.mode.family.equals("skywars")) {
               e.setUseInteractedBlock(org.bukkit.event.Event.Result.DENY);
            }

            g.onInteract(e);
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void interactEntity(PlayerInteractEntityEvent e) {
      if (this.owns(e.getPlayer().getWorld())) {
         ArcadeGame g = this.of(e.getPlayer());
         e.setCancelled(true);
         if (g != null && g.state == ArcadeGame.State.LIVE && g.alive.contains(e.getPlayer().getUniqueId())) {
            g.onInteractEntity(e);
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void explode(EntityExplodeEvent e) {
      if (this.owns(e.getLocation().getWorld())) {
         ArcadeGame g = this.gameAt(e.getLocation());
         if (g == null) {
            e.blockList().clear();
         } else {
            g.onExplode(e);
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void blockExplode(BlockExplodeEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         e.blockList().clear();
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void creature(CreatureSpawnEvent e) {
      if (this.owns(e.getLocation().getWorld()) && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM) {
         e.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void flow(BlockFromToEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         ArcadeGame g = this.gameAt(e.getBlock().getLocation());
         if (g == null || !g.insideBuild(e.getToBlock())) {
            e.setCancelled(true);
         } else {
            g.placed.add(ArcadeGame.key(e.getToBlock()));
         }
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void form(BlockFormEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         ArcadeGame g = this.gameAt(e.getBlock().getLocation());
         if (g != null) {
            g.placed.add(ArcadeGame.key(e.getBlock()));
         }
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void fade(BlockFadeEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void spread(BlockSpreadEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void decay(LeavesDecayEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void ignite(BlockIgniteEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void burn(BlockBurnEvent e) {
      if (this.owns(e.getBlock().getWorld())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void changeBlock(EntityChangeBlockEvent e) {
      if (this.owns(e.getBlock().getWorld()) && !(e.getEntity() instanceof org.bukkit.entity.FallingBlock)) {
         e.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void weather(WeatherChangeEvent e) {
      if (this.owns(e.getWorld()) && e.toWeatherState()) {
         e.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void craft(CraftItemEvent e) {
      if (this.owns(e.getWhoClicked().getWorld())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void bed(PlayerBedEnterEvent e) {
      if (this.owns(e.getPlayer().getWorld())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void drop(PlayerDropItemEvent e) {
      ArcadeGame g = this.of(e.getPlayer());
      if (g != null || this.owns(e.getPlayer().getWorld())) {
         if (g == null || g.state != ArcadeGame.State.LIVE || !g.alive.contains(e.getPlayer().getUniqueId()) || !g.mode.family.equals("bedwars") && !g.mode.family.equals("skywars")) {
            e.setCancelled(true);
         } else {
            String type = e.getItemDrop().getItemStack().getType().name();
            if (g.mode.family.equals("bedwars") && (type.endsWith("_SWORD") || type.endsWith("_PICKAXE") || type.endsWith("_AXE") || type.equals("SHEARS"))) {
               e.setCancelled(true);
            } else {
               e.setCancelled(false);
            }
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void pickup(PlayerPickupItemEvent e) {
      ArcadeGame g = this.of(e.getPlayer());
      if (g != null || this.owns(e.getPlayer().getWorld())) {
         e.setCancelled(g == null || g.state != ArcadeGame.State.LIVE || !g.alive.contains(e.getPlayer().getUniqueId()));
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void click(InventoryClickEvent e) {
      if (e.getWhoClicked() instanceof Player && this.owns(e.getWhoClicked().getWorld()) && !(e.getInventory().getHolder() instanceof Arcade.Menu)) {
         Player p = (Player)e.getWhoClicked();
         ArcadeGame g = this.byPlayer.get(p.getUniqueId());
         if (g == null || g.state != ArcadeGame.State.LIVE || !g.alive.contains(p.getUniqueId())) {
            e.setCancelled(true);
         } else if (g.mode.family.equals("bedwars") && e.getSlotType() == InventoryType.SlotType.ARMOR) {
            e.setCancelled(true);
         } else {
            e.setCancelled(false);
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void drag(InventoryDragEvent e) {
      if (e.getWhoClicked() instanceof Player && this.owns(e.getWhoClicked().getWorld()) && !(e.getInventory().getHolder() instanceof Arcade.Menu)) {
         ArcadeGame g = this.byPlayer.get(e.getWhoClicked().getUniqueId());
         e.setCancelled(g == null || g.state != ArcadeGame.State.LIVE);
      }
   }

   ArcadeBot botOf(Entity e) {
      if (e instanceof org.bukkit.entity.Projectile && ((org.bukkit.entity.Projectile)e).getShooter() instanceof Entity) {
         e = (Entity)((org.bukkit.entity.Projectile)e).getShooter();
      }
      return e == null ? null : this.botByEntity.get(e.getUniqueId());
   }

   @EventHandler
   public void projectileHit(org.bukkit.event.entity.ProjectileHitEvent e) {
      ArcadeBot shooterBot = this.botOf(e.getEntity());
      if (shooterBot != null && shooterBot.game.state == ArcadeGame.State.LIVE) {
         shooterBot.game.onProjectileHit(e);
         return;
      }
      if (this.owns(e.getEntity().getWorld()) && e.getEntity().getShooter() instanceof Player) {
         ArcadeGame g = this.of((Player)e.getEntity().getShooter());
         if (g != null && g.state == ArcadeGame.State.LIVE) {
            g.onProjectileHit(e);
         }
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void flight(PlayerToggleFlightEvent e) {
      ArcadeGame g = this.of(e.getPlayer());
      if (g != null && e.getPlayer().getGameMode() != GameMode.SPECTATOR && e.getPlayer().getGameMode() != GameMode.CREATIVE) {
         g.onToggleFlight(e);
      }
   }

   /** Oyunlara yönlendirilen ek olaylar (araç, eğilme, sohbet...). */
   private void forward(Player p, org.bukkit.event.Event e) {
      if (p != null && this.owns(p.getWorld())) {
         ArcadeGame g = this.byPlayer.get(p.getUniqueId());
         if (g != null && g.state == ArcadeGame.State.LIVE && !(g.ejecting && e instanceof org.bukkit.event.entity.EntityDismountEvent)) {
            g.onOther(e, p);
         }
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void dismount(org.bukkit.event.entity.EntityDismountEvent e) {
      if (e.getEntity() instanceof Player) {
         this.forward((Player)e.getEntity(), e);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void sneak(org.bukkit.event.player.PlayerToggleSneakEvent e) {
      this.forward(e.getPlayer(), e);
   }

   @EventHandler(ignoreCancelled = true)
   public void swap(org.bukkit.event.player.PlayerSwapHandItemsEvent e) {
      if (this.owns(e.getPlayer().getWorld())) {
         e.setCancelled(true);
         this.forward(e.getPlayer(), e);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void shootBow(org.bukkit.event.entity.EntityShootBowEvent e) {
      if (e.getEntity() instanceof Player) {
         this.forward((Player)e.getEntity(), e);
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void glide(org.bukkit.event.entity.EntityToggleGlideEvent e) {
      if (e.getEntity() instanceof Player) {
         this.forward((Player)e.getEntity(), e);
      }
   }

   @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
   public void gameChat(AsyncPlayerChatEvent e) {
      Player p = e.getPlayer();
      ArcadeGame g = this.byPlayer.get(p.getUniqueId());
      if (g != null && g.state == ArcadeGame.State.LIVE && g.wantsChat()) {
         String msg = e.getMessage();
         if (g.hideChat(p, msg)) {
            e.setCancelled(true);
         }
         Bukkit.getScheduler().runTask(this.plugin, () -> {
            if (g.state == ArcadeGame.State.LIVE) {
               g.onChat(p, msg);
            }
         });
      }
   }

   static final class Void extends ChunkGenerator {
      public boolean shouldGenerateNoise() {
         return false;
      }

      public boolean shouldGenerateSurface() {
         return false;
      }

      public boolean shouldGenerateCaves() {
         return false;
      }

      public boolean shouldGenerateDecorations() {
         return false;
      }

      public boolean shouldGenerateMobs() {
         return false;
      }

      public boolean shouldGenerateStructures() {
         return false;
      }

      public org.bukkit.Location getFixedSpawnLocation(World world, Random random) {
         return new org.bukkit.Location(world, 0.5, ArcadeGame.WAIT_Y + 1, 0.5);
      }
   }
}
