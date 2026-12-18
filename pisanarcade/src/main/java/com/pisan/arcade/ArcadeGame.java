package com.pisan.arcade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.FireworkEffect;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Firework;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.FireworkMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;

/** Bütün Pisan Arcade oyunlarının ortak akışı: bekleme, geri sayım, takımlar, ölüm, kazanma. */
abstract class ArcadeGame {
   static final int BASE_Y = 64;
   static final int WAIT_Y = 150;
   static final String[] TEAM_NAMES = new String[]{"Kırmızı", "Mavi", "Yeşil", "Sarı", "Turkuaz", "Beyaz", "Pembe", "Gri", "Turuncu", "Mor", "Lacivert", "Kahve"};
   static final String[] TEAM_CODES = new String[]{"§c", "§9", "§a", "§e", "§b", "§f", "§d", "§8", "§6", "§5", "§1", "§4"};
   static final ChatColor[] TEAM_CHAT = new ChatColor[]{
      ChatColor.RED, ChatColor.BLUE, ChatColor.GREEN, ChatColor.YELLOW, ChatColor.AQUA, ChatColor.WHITE,
      ChatColor.LIGHT_PURPLE, ChatColor.DARK_GRAY, ChatColor.GOLD, ChatColor.DARK_PURPLE, ChatColor.DARK_BLUE, ChatColor.DARK_RED
   };
   static final String[] DYES = new String[]{"RED", "BLUE", "LIME", "YELLOW", "CYAN", "WHITE", "PINK", "GRAY", "ORANGE", "PURPLE", "BLUE", "BROWN"};
   static final Color[] COLORS = new Color[]{
      Color.RED, Color.BLUE, Color.LIME, Color.YELLOW, Color.AQUA, Color.WHITE, Color.FUCHSIA, Color.GRAY, Color.ORANGE, Color.PURPLE, Color.NAVY, Color.MAROON
   };

   enum State {
      WAITING,
      STARTING,
      LIVE,
      ENDING
   }

   final Arcade arcade;
   final ArcadePlugin plugin;
   final ArcadeMode mode;
   final int slot;
   final World world;
   final Location center;
   State state = State.WAITING;
   int countdown;
   long ticks;
   /** 3D paket modelleri (Model3D) */
   final java.util.List<Model3D> models = new java.util.ArrayList<>();
   long liveTicks;
   int teamCount;
   final List<UUID> players = new ArrayList<>();
   final Set<UUID> participants = new LinkedHashSet<>();
   final Map<UUID, Integer> team = new HashMap<>();
   final Set<UUID> alive = new HashSet<>();
   final Map<UUID, UUID> lastHit = new HashMap<>();
   final Map<UUID, Long> lastHitAt = new HashMap<>();
   final Map<UUID, Integer> kills = new HashMap<>();
   final Set<Long> placed = new HashSet<>();
   final Scoreboard board;
   final Objective side;
   private final List<String> lines = new ArrayList<>();
   int winner = -2;
   /** Bu oyundaki botlar (kimlik -> bot). Botlar players listesinde değildir. */
   final Map<UUID, ArcadeBot> bots = new java.util.LinkedHashMap<>();
   /** Parti oyunu: dışarıdan kimse katılamaz. */
   boolean privateGame;
   /** Antrenman: tek kisiyle de baslar, istatistik/XP yazilmaz. */
   boolean training;

   void stat(UUID id, String key, int value) {
      if (!this.training) {
         this.arcade.stats.add(id, key, value);
      }
   }

   int need() {
      return this.training ? 1 : this.mode.minPlayers;
   }
   int waitingTicks;
   /** Son öldürmede öldürenin kimliği (oyuncu ya da bot). */
   UUID lastKiller;
   /** Oyun kendi araçtan indiriyor (iniş olayı iptal edilmez). */
   boolean ejecting;

   ArcadeGame(Arcade arcade, ArcadeMode mode, int slot) {
      this.arcade = arcade;
      this.plugin = arcade.plugin;
      this.mode = mode;
      this.slot = slot;
      this.world = arcade.world;
      this.center = new Location(this.world, slot * 1000 + 0.5, BASE_Y, 0.5);
      this.board = Bukkit.getScoreboardManager().getNewScoreboard();
      this.side = this.board.registerNewObjective("arcade", "dummy");
      this.side.setDisplaySlot(DisplaySlot.SIDEBAR);
      this.side.setDisplayName(mode.color + "§l" + mode.title.toUpperCase(java.util.Locale.forLanguageTag("tr")));
      this.buildWaiting(true);
   }

   // ---------------------------------------------------------------- alt sınıfın dolduracakları

   /** Haritayı kurar (oyun başlarken). */
   abstract void buildMap();

   /** Oyuncular haritaya yerleştirildikten sonra. */
   abstract void begin();

   /** Her oyun tikinde. */
   abstract void live();

   /** Harita yarıçapı (temizlik ve sınırlar için). */
   abstract int radius();

   int minY() {
      return BASE_Y - 34;
   }

   int maxY() {
      return BASE_Y + 40;
   }

   /** Ölümü işler; true dönerse oyuncu elendi. */
   abstract boolean died(Player p, Player killer);

   abstract List<String> sidebar(Player viewer);

   String actionBar(Player p) {
      return null;
   }

   boolean canPlace(Player p, Block b) {
      return false;
   }

   boolean canBreak(Player p, Block b) {
      return this.placed.contains(key(b));
   }

   void onDamage(EntityDamageEvent e, Player victim, Player attacker) {
   }

   void onMove(PlayerMoveEvent e) {
   }

   void onInteract(PlayerInteractEvent e) {
   }

   void onInteractEntity(PlayerInteractEntityEvent e) {
   }

   void onExplode(EntityExplodeEvent e) {
      e.blockList().removeIf(b -> !this.placed.contains(key(b)));
      for (Block b : e.blockList()) {
         this.placed.remove(key(b));
      }

      e.setYield(0.0F);
   }

   void onBreak(BlockBreakEvent e) {
      if (!this.canBreak(e.getPlayer(), e.getBlock())) {
         e.setCancelled(true);
      } else {
         this.placed.remove(key(e.getBlock()));
      }
   }

   void onPlace(BlockPlaceEvent e) {
      if (this.canPlace(e.getPlayer(), e.getBlockPlaced())) {
         this.placed.add(key(e.getBlockPlaced()));
      } else {
         e.setCancelled(true);
      }
   }

   void onToggleFlight(PlayerToggleFlightEvent e) {
   }

   void onProjectileHit(org.bukkit.event.entity.ProjectileHitEvent e) {
   }

   void menuClick(Player p, String kind, int slot, org.bukkit.event.inventory.ClickType click) {
   }

   boolean hunger() {
      return false;
   }

   /** true: ölüm mesajını oyun kendisi yazar. */
   boolean quietDeaths() {
      return false;
   }

   int xpWin() {
      return 100;
   }

   /** Oyuncu ayrıldığında ya da çıktığında alt sınıf temizliği. */
   void forget(UUID id) {
   }

   void ended() {
   }

   /** Oyun kaldırılırken (normal bitiş ya da herkes çıktı). */
   void cleanup() {
   }

   /** Oyunun kendi canlıları (koyun, domuz, at...) hasar aldı. */
   void onEntityDamage(EntityDamageEvent e) {
      e.setCancelled(true);
   }

   /** Araç inme, eğilme, el değiştirme, yay, süzülme olayları. */
   void onOther(org.bukkit.event.Event e, Player p) {
   }

   boolean wantsChat() {
      return false;
   }

   /** true: sohbet mesajı herkese gösterilmez (ör. doğru tahmin). */
   boolean hideChat(Player p, String msg) {
      return false;
   }

   void onChat(Player p, String msg) {
   }

   /** Bot yapay zekası (her tik, yalnız canlı botlar). */
   void botTick(ArcadeBot b) {
   }

   /** Bot hasar aldı (varsayılan: hasar yok, yalnız itilme). */
   void botDamage(EntityDamageEvent e, ArcadeBot b, UUID attacker) {
      e.setDamage(0.0);
   }

   /** Bot boşluğa düştü / elendi. */
   void botKill(ArcadeBot b, DamageCause cause) {
      this.alive.remove(b.id);
      this.message(this.coloredId(b.id) + " §7elendi.");
      b.despawn();
      this.checkWin();
   }

   /** Botun attığı merminin çarpması. */
   void onBotProjectileHit(org.bukkit.event.entity.ProjectileHitEvent e, ArcadeBot b) {
   }

   // ---------------------------------------------------------------- ortak yardımcılar

   static long key(Block b) {
      return key(b.getX(), b.getY(), b.getZ());
   }

   static long key(int x, int y, int z) {
      return ((long)x & 67108863L) << 38 | ((long)z & 67108863L) << 12 | (long)(y + 2048 & 4095);
   }

   Location at(double dx, double y, double dz) {
      return new Location(this.world, this.center.getX() + dx, y, this.center.getZ() + dz);
   }

   Block block(int dx, int y, int dz) {
      return this.world.getBlockAt(this.center.getBlockX() + dx, y, this.center.getBlockZ() + dz);
   }

   void set(int dx, int y, int dz, Material m) {
      this.block(dx, y, dz).setType(m, false);
   }

   boolean inside(Location l) {
      if (l.getWorld() != this.world) {
         return false;
      } else {
         double dx = l.getX() - this.center.getX();
         double dz = l.getZ() - this.center.getZ();
         return Math.abs(dx) <= this.radius() + 20 && Math.abs(dz) <= this.radius() + 20;
      }
   }

   boolean insideBuild(Block b) {
      double dx = b.getX() + 0.5 - this.center.getX();
      double dz = b.getZ() + 0.5 - this.center.getZ();
      return dx * dx + dz * dz <= (double)((this.radius() + 8) * (this.radius() + 8)) && b.getY() >= this.minY() + 4 && b.getY() <= this.maxY() - 4;
   }

   static Material mat(String name, Material fallback) {
      Material m = Material.matchMaterial(name);
      return m == null ? fallback : m;
   }

   Material dyed(int t, String suffix) {
      return mat(DYES[t % DYES.length] + "_" + suffix, mat("WHITE_" + suffix, Material.WHITE_WOOL));
   }

   String teamName(int t) {
      return TEAM_CODES[t % TEAM_CODES.length] + TEAM_NAMES[t % TEAM_NAMES.length];
   }

   String colored(Player p) {
      Integer t = this.team.get(p.getUniqueId());
      return (t == null ? "§f" : TEAM_CODES[t % TEAM_CODES.length]) + p.getName();
   }

   List<Player> online() {
      List<Player> out = new ArrayList<>();

      for (UUID id : this.players) {
         Player p = Bukkit.getPlayer(id);
         if (p != null && p.isOnline()) {
            out.add(p);
         }
      }

      return out;
   }

   List<Player> teamPlayers(int t) {
      List<Player> out = new ArrayList<>();

      for (Player p : this.online()) {
         if (this.team.getOrDefault(p.getUniqueId(), -1) == t) {
            out.add(p);
         }
      }

      return out;
   }

   int aliveIn(int t) {
      int n = 0;

      for (UUID id : this.alive) {
         if (this.team.getOrDefault(id, -1) == t) {
            n++;
         }
      }

      return n;
   }

   void message(String text) {
      for (Player p : this.online()) {
         p.sendMessage(text);
      }
   }

   void title(String title, String sub) {
      for (Player p : this.online()) {
         p.sendTitle(title, sub, 5, 40, 10);
      }
   }

   void sound(Sound s, float pitch) {
      for (Player p : this.online()) {
         p.playSound(p.getLocation(), s, 1.0F, pitch);
      }
   }

   static String time(long seconds) {
      seconds = Math.max(0L, seconds);
      return seconds / 60L + ":" + (seconds % 60L < 10L ? "0" : "") + seconds % 60L;
   }

   int count() {
      return this.players.size() + this.bots.size();
   }

   boolean full() {
      return this.count() >= this.mode.maxPlayers;
   }

   boolean joinable() {
      return !this.privateGame && (this.state == State.WAITING || this.state == State.STARTING) && (!this.full() || !this.bots.isEmpty());
   }

   // ---------------------------------------------------------------- botlar

   boolean isBot(UUID id) {
      return this.bots.containsKey(id);
   }

   String nameOf(UUID id) {
      ArcadeBot b = this.bots.get(id);
      if (b != null) {
         return b.name;
      }
      Player p = Bukkit.getPlayer(id);
      return p != null ? p.getName() : this.arcade.stats.name(id);
   }

   String coloredId(UUID id) {
      Integer t = this.team.get(id);
      return (t == null ? "§f" : TEAM_CODES[t % TEAM_CODES.length]) + this.nameOf(id);
   }

   /** Oyuncu ya da botun canlı varlığı. */
   org.bukkit.entity.LivingEntity entity(UUID id) {
      ArcadeBot b = this.bots.get(id);
      if (b != null) {
         return b.valid() ? b.entity : null;
      }
      Player p = Bukkit.getPlayer(id);
      return p != null && p.isOnline() ? p : null;
   }

   /** Bot ekler (bekleme sırasında). */
   ArcadeBot addBot(int skill) {
      if (this.state != State.WAITING && this.state != State.STARTING || this.full()) {
         return null;
      }
      ArcadeBot b = new ArcadeBot(this, ArcadeBot.freeName(this), skill);
      this.bots.put(b.id, b);
      this.arcade.botByEntity.put(b.spawn(this.waitSpot().add((Math.random() - 0.5) * 8.0, 0.0, (Math.random() - 0.5) * 8.0)).getUniqueId(), b);
      this.message("§a+ §7[BOT] §f" + b.name + " §7katıldı §8(§e" + this.count() + "§8/§e" + this.mode.maxPlayers + "§8)");
      this.countdownCheck();
      this.refreshBoard();
      return b;
   }

   void removeBot(UUID id) {
      ArcadeBot b = this.bots.remove(id);
      if (b != null) {
         this.alive.remove(id);
         b.despawn();
      }
   }

   private void countdownCheck() {
      if (this.state == State.WAITING && this.count() >= this.need() && !this.players.isEmpty()) {
         this.state = State.STARTING;
         this.countdown = this.privateGame ? 6 : 30;
      }

      if (this.state == State.STARTING && this.full()) {
         this.countdown = Math.min(this.countdown, 10);
      }
   }

   Location waitSpot() {
      return this.at(0.0, WAIT_Y + 1, 0.0);
   }

   Location spectateSpot() {
      Location l = this.at(0.0, BASE_Y + 24, 0.0);
      l.setPitch(60.0F);
      return l;
   }

   private void buildWaiting(boolean build) {
      String glass;
      switch (this.mode.family) {
         case "bedwars":
            glass = "RED_STAINED_GLASS";
            break;
         case "skywars":
         case "kartopu":
            glass = "LIGHT_BLUE_STAINED_GLASS";
            break;
         case "spleef":
            glass = "WHITE_STAINED_GLASS";
            break;
         case "blockparty":
            glass = "MAGENTA_STAINED_GLASS";
            break;
         default:
            glass = "ORANGE_STAINED_GLASS";
      }

      Material floor = build ? mat(glass, Material.GLASS) : Material.AIR;
      Material wall = build ? Material.BARRIER : Material.AIR;

      for (int x = -8; x <= 8; x++) {
         for (int z = -8; z <= 8; z++) {
            boolean edge = Math.abs(x) == 8 || Math.abs(z) == 8;
            this.set(x, WAIT_Y, z, edge && build ? mat("SEA_LANTERN", Material.GLOWSTONE) : floor);

            for (int y = 1; y <= 5; y++) {
               this.set(x, WAIT_Y + y, z, edge ? wall : Material.AIR);
            }

            this.set(x, WAIT_Y + 6, z, wall);
         }
      }

      if (build) {
         this.set(0, WAIT_Y, 0, mat("BEACON", Material.GLOWSTONE));
      }
   }

   // ---------------------------------------------------------------- oyuncu giriş/çıkış

   void add(Player p) {
      if (this.full() && !this.bots.isEmpty()) {
         UUID last = null;
         for (UUID id : this.bots.keySet()) {
            last = id;
         }
         this.message("§7[BOT] " + this.nameOf(last) + " §7gerçek oyuncuya yer açtı.");
         this.removeBot(last);
      }
      this.players.add(p.getUniqueId());
      this.arcade.stats.name(p.getUniqueId(), p.getName());
      this.plugin.clean(p);
      p.setGameMode(GameMode.ADVENTURE);
      this.plugin.teleport(p, this.waitSpot());
      this.lobbyItems(p);
      p.setScoreboard(this.board);
      this.message("§a+ §f" + p.getName() + " §7katıldı §8(§e" + this.players.size() + "§8/§e" + this.mode.maxPlayers + "§8)");
      p.sendTitle(this.mode.display(), "§7Oyuncular bekleniyor...", 5, 40, 10);
      HowTo.send(p, this.mode);
      this.countdownCheck();
      this.refreshBoard();
   }

   void lobbyItems(Player p) {
      p.getInventory().clear();
      p.getInventory().setItem(8, Menus.item(Material.RED_BED, "§c§lAYRIL §7[Sağ tık]", "§7Lobiye dön"));
      p.getInventory().setItem(0, Menus.item(Material.EMERALD, "§a§l" + this.arcade.title.toUpperCase(java.util.Locale.forLanguageTag("tr")) + " §7[Sağ tık]", "§7Başka bir oyuna geç"));
      p.getInventory().setHeldItemSlot(4);
   }

   void remove(Player p, boolean disconnected) {
      UUID id = p.getUniqueId();
      boolean wasAlive = this.alive.contains(id);
      this.players.remove(id);
      this.forget(id);
      Team t = this.board.getEntryTeam(p.getName());
      if (t != null) {
         t.removeEntry(p.getName());
      }

      if (p.isOnline() && p.getScoreboard() == this.board) {
         p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
      }

      if (this.state != State.WAITING && this.state != State.STARTING) {
         if (this.state == State.LIVE && wasAlive) {
            this.alive.remove(id);
            this.message("§7" + this.colored(p) + " §7oyundan ayrıldı.");
            this.checkWin();
         }
      } else {
         this.message("§c- §f" + p.getName() + " §7ayrıldı §8(§e" + this.count() + "§8/§e" + this.mode.maxPlayers + "§8)");
         if (this.state == State.STARTING && this.count() < this.need()) {
            this.state = State.WAITING;
            this.message("§eYeterli oyuncu kalmadı, geri sayım durdu.");
         }
      }

      if (this.players.isEmpty() && this.state != State.ENDING) {
         this.state = State.ENDING;
         this.arcade.finished(this);
      }
   }

   // ---------------------------------------------------------------- akış

   void tick() {
      this.ticks++;
      Model3D.tick(this);
      if (this.state == State.WAITING && this.mode.bots && !this.players.isEmpty() && !this.privateGame) {
         this.waitingTicks++;
         if (this.waitingTicks == 20 * 20) {
            int want = Math.max(this.mode.minPlayers, Math.min(this.mode.botFill, this.mode.maxPlayers));
            this.message("§eOyuncu az; boş yerler §fbotlarla §edolduruluyor. §7(Gerçek oyuncu gelirse bot yer açar)");
            while (this.count() < want && this.addBot(1) != null) {
            }
         }
      } else if (this.state != State.WAITING) {
         this.waitingTicks = 0;
      }

      if (this.state == State.LIVE && !this.bots.isEmpty()) {
         for (ArcadeBot b : new ArrayList<>(this.bots.values())) {
            if (this.state != State.LIVE) {
               break;
            }
            if (this.alive.contains(b.id) && b.valid()) {
               this.botTick(b);
            }
         }
      }

      if (this.state == State.STARTING && this.ticks % 20L == 0L) {
         if (this.countdown <= 0) {
            this.start();
         } else {
            if (this.countdown <= 5 || this.countdown == 10 || this.countdown == 20 || this.countdown == 30) {
               for (Player p : this.online()) {
                  p.sendTitle("§e§l" + this.countdown, this.mode.display(), 0, 25, 5);
                  p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_HAT, 1.0F, 1.2F);
               }
            }

            this.countdown--;
         }
      } else if (this.state == State.LIVE) {
         this.liveTicks++;
         this.live();
         if (this.state == State.LIVE && this.liveTicks % 10L == 0L) {
            for (Player p : this.online()) {
               String bar = this.actionBar(p);
               if (bar != null) {
                  p.sendActionBar(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(bar));
               }

               if (!this.hunger() && p.getFoodLevel() < 20) {
                  p.setFoodLevel(20);
                  p.setSaturation(5.0F);
               }
            }
         }
      }

      if (this.ticks % 20L == 0L) {
         this.refreshBoard();
      }
   }

   private void start() {
      List<UUID> order = new ArrayList<>();

      for (Player p : this.online()) {
         order.add(p.getUniqueId());
      }

      for (ArcadeBot b : this.bots.values()) {
         order.add(b.id);
      }

      if (order.size() < this.need()) {
         this.state = State.WAITING;
         return;
      }

      Collections.shuffle(order);
      this.teamCount = this.mode.teamSize <= 1 ? order.size() : Math.max(2, (order.size() + this.mode.teamSize - 1) / this.mode.teamSize);
      this.teamCount = Math.min(this.teamCount, this.mode.maxTeams);

      for (int i = 0; i < order.size(); i++) {
         this.team.put(order.get(i), i % this.teamCount);
      }

      for (int t = 0; t < this.teamCount; t++) {
         Team st = this.board.registerNewTeam("t" + t);
         st.setColor(TEAM_CHAT[t % TEAM_CHAT.length]);
         st.setPrefix(TEAM_CODES[t % TEAM_CODES.length] + "§l" + TEAM_NAMES[t % TEAM_NAMES.length].charAt(0) + " ");
         st.setAllowFriendlyFire(false);
         st.setCanSeeFriendlyInvisibles(true);
      }

      for (UUID id : order) {
         Player p = Bukkit.getPlayer(id);
         ArcadeBot b = this.bots.get(id);
         if (p != null) {
            this.board.getTeam("t" + this.team.get(id)).addEntry(p.getName());
         } else if (b != null && b.valid()) {
            this.board.getTeam("t" + this.team.get(id)).addEntry(b.entity.getUniqueId().toString());
         }
      }

      this.buildWaiting(false);
      this.buildMap();
      this.alive.addAll(order);
      this.participants.addAll(order);
      this.state = State.LIVE;
      this.liveTicks = 0L;

      for (Player p : this.online()) {
         this.plugin.clean(p);
         p.setGameMode(GameMode.SURVIVAL);
         p.sendTitle(this.mode.display(), this.mode.teamSize > 1 ? "§7Takımın: " + this.teamName(this.team.get(p.getUniqueId())) : "§7İyi şanslar!", 5, 50, 10);
         p.playSound(p.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6F, 1.4F);
         String[] how = HowTo.lines(this.mode);
         if (how.length > 0 && !how[0].isEmpty()) p.sendMessage("§e§l» §f" + how[0]);
      }

      this.begin();
   }

   Player attacker(Entity damager) {
      if (damager instanceof Player) {
         return (Player)damager;
      } else if (damager instanceof Projectile && ((Projectile)damager).getShooter() instanceof Player) {
         return (Player)((Projectile)damager).getShooter();
      } else if (damager instanceof TNTPrimed && ((TNTPrimed)damager).getSource() instanceof Player) {
         return (Player)((TNTPrimed)damager).getSource();
      } else {
         return null;
      }
   }

   void damage(EntityDamageEvent e, Player victim) {
      UUID id = victim.getUniqueId();
      if (this.state != State.LIVE || !this.alive.contains(id) || victim.getGameMode() == GameMode.SPECTATOR) {
         e.setCancelled(true);
         if (e.getCause() == DamageCause.VOID) {
            this.plugin.teleport(victim, this.state == State.LIVE ? this.spectateSpot() : this.waitSpot());
         }

         return;
      }

      Player attacker = e instanceof EntityDamageByEntityEvent ? this.attacker(((EntityDamageByEntityEvent)e).getDamager()) : null;
      ArcadeBot botAttacker = e instanceof EntityDamageByEntityEvent ? this.arcade.botOf(((EntityDamageByEntityEvent)e).getDamager()) : null;
      if (botAttacker != null && botAttacker.game == this) {
         if (this.mode.teamSize > 1 && java.util.Objects.equals(this.team.get(botAttacker.id), this.team.get(id))) {
            e.setCancelled(true);
            return;
         }
         this.lastHit.put(id, botAttacker.id);
         this.lastHitAt.put(id, System.currentTimeMillis());
      }

      if (attacker != null && !attacker.equals(victim)) {
         if (!this.alive.contains(attacker.getUniqueId()) || this.arcade.game(attacker.getUniqueId()) != this) {
            e.setCancelled(true);
            return;
         }

         if (this.mode.teamSize > 1 && this.team.get(attacker.getUniqueId()).equals(this.team.get(id))) {
            e.setCancelled(true);
            return;
         }
      }

      this.onDamage(e, victim, attacker);
      if (!e.isCancelled()) {
         if (attacker != null && !attacker.equals(victim)) {
            this.lastHit.put(id, attacker.getUniqueId());
            this.lastHitAt.put(id, System.currentTimeMillis());
         }

         if (e.getCause() == DamageCause.VOID || e.getFinalDamage() >= victim.getHealth()) {
            e.setCancelled(true);
            this.kill(victim, e.getCause());
         }
      }
   }

   Player recentAttacker(UUID victim) {
      UUID by = this.recentAttackerId(victim);
      return by == null ? null : Bukkit.getPlayer(by);
   }

   UUID recentAttackerId(UUID victim) {
      UUID by = this.lastHit.get(victim);
      Long at = this.lastHitAt.get(victim);
      return by != null && at != null && System.currentTimeMillis() - at < 15000L ? by : null;
   }

   void kill(Player victim, DamageCause cause) {
      if (this.state == State.LIVE && this.alive.contains(victim.getUniqueId())) {
         UUID killerId = this.recentAttackerId(victim.getUniqueId());
         Player killer = killerId == null ? null : Bukkit.getPlayer(killerId);
         this.lastKiller = killerId;
         this.lastHit.remove(victim.getUniqueId());
         this.lastHitAt.remove(victim.getUniqueId());
         String how;
         if (killerId == null) {
            how = cause == DamageCause.VOID ? " §7boşluğa düştü." : " §7öldü.";
         } else {
            how = cause == DamageCause.VOID ? "§7, " + this.coloredId(killerId) + " §7tarafından boşluğa itildi." : "§7, " + this.coloredId(killerId) + " §7tarafından öldürüldü.";
         }

         victim.setFallDistance(0.0F);
         victim.setFireTicks(0);
         victim.setHealth(victim.getMaxHealth());

         for (PotionEffect effect : victim.getActivePotionEffects()) {
            victim.removePotionEffect(effect.getType());
         }

         if (killerId != null && killer == null) {
            this.kills.merge(killerId, 1, Integer::sum);
         }

         if (killer != null) {
            this.kills.merge(killer.getUniqueId(), 1, Integer::sum);
            this.stat(killer.getUniqueId(), "kills", 1);
            this.stat(killer.getUniqueId(), "xp", 10);
            killer.playSound(killer.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0F, 1.6F);
         }

         this.stat(victim.getUniqueId(), "deaths", 1);
         boolean eliminated = this.died(victim, killer);
         if (this.quietDeaths()) {
            how = null;
         }
         if (how != null) this.message(this.colored(victim) + how + (eliminated && this.mode.family.equals("bedwars") ? " §b§lFİNAL!" : ""));
         if (eliminated) {
            this.eliminate(victim);
         }
      }
   }

   void eliminate(Player p) {
      this.alive.remove(p.getUniqueId());
      this.spectate(p);
      p.sendTitle("§c§lELENDİN", "§7Oyunu izleyebilir ya da §b/leave §7ile çıkabilirsin", 5, 60, 10);
      this.checkWin();
   }

   void spectate(Player p) {
      p.getInventory().clear();
      p.getInventory().setArmorContents(new ItemStack[4]);
      p.setGameMode(GameMode.SPECTATOR);
      this.plugin.teleport(p, this.spectateSpot());
   }

   void checkWin() {
      if (this.state == State.LIVE) {
         Set<Integer> teams = new HashSet<>();

         for (UUID id : this.alive) {
            Player p = Bukkit.getPlayer(id);
            ArcadeBot b = this.bots.get(id);
            if (p != null && p.isOnline() || b != null && b.valid()) {
               teams.add(this.team.get(id));
            }
         }

         // antrenmanda tek takim baslarsa oyun, o takim tamamen elenene kadar surer
         boolean soloTraining = this.training && new HashSet<>(this.team.values()).size() <= 1;
         if (soloTraining ? teams.isEmpty() : teams.size() <= 1) {
            this.finish(teams.isEmpty() ? -1 : teams.iterator().next());
         }
      }
   }

   void finish(int winningTeam) {
      if (this.state == State.LIVE) {
         this.state = State.ENDING;
         this.winner = winningTeam;
         List<String> names = new ArrayList<>();

         for (UUID id : this.participants) {
            if (this.isBot(id)) {
               if (winningTeam >= 0 && this.team.getOrDefault(id, -1) == winningTeam) {
                  names.add("§7[BOT] " + this.nameOf(id));
               }
               continue;
            }
            this.stat(id, "games", 1);
            this.stat(id, "xp", 15);
            if (winningTeam >= 0 && this.team.getOrDefault(id, -1) == winningTeam) {
               this.stat(id, "wins", 1);
               this.stat(id, "wins_" + this.mode.family, 1);
               this.stat(id, "xp", this.xpWin());
               names.add(this.arcade.stats.name(id));
            }
         }

         String who = winningTeam < 0
            ? "§7Berabere"
            : (this.mode.teamSize > 1 ? this.teamName(winningTeam) + " §7takımı §8(§f" + String.join(", ", names) + "§8)" : TEAM_CODES[winningTeam % TEAM_CODES.length] + String.join(", ", names));
         this.message("§8§m                                        ");
         this.message("  " + this.mode.display() + " §7bitti!");
         this.message("  §6§lKAZANAN: " + who);
         this.message("§8§m                                        ");

         for (Player p : this.online()) {
            boolean won = winningTeam >= 0 && this.team.getOrDefault(p.getUniqueId(), -1) == winningTeam;
            p.sendTitle(won ? "§6§lKAZANDIN!" : (winningTeam < 0 ? "§7§lBERABERE" : "§c§lOYUN BİTTİ"), won ? "§e+" + this.xpWin() + " XP" : "§7Kazanan: " + who, 5, 80, 20);
            int before = ArcadeStats.level(this.arcade.stats.get(p.getUniqueId(), "xp") - (won ? this.xpWin() + 15 : 15));
            int after = this.arcade.stats.level(p.getUniqueId());
            if (after > before) {
               p.sendMessage("§a§lSEVİYE ATLADIN! §7Yeni seviyen: " + ArcadeStats.color(after) + after + "✫");
               p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0F, 1.0F);
            }

            if (won) {
               this.firework(p.getLocation(), this.team.getOrDefault(p.getUniqueId(), 0));
            }
         }

         this.ended();
         Bukkit.getScheduler().runTaskLater(this.plugin, () -> this.arcade.finished(this), 160L);
      }
   }

   void firework(Location at, int t) {
      try {
         Firework fw = this.world.spawn(at.clone().add(0.0, 1.0, 0.0), Firework.class);
         FireworkMeta meta = fw.getFireworkMeta();
         meta.addEffect(FireworkEffect.builder().withColor(COLORS[t % COLORS.length]).with(FireworkEffect.Type.BALL_LARGE).withFlicker().build());
         meta.setPower(1);
         fw.setFireworkMeta(meta);
      } catch (RuntimeException ignored) {
      }
   }

   // ---------------------------------------------------------------- skor tablosu

   void refreshBoard() {
      List<String> next = new ArrayList<>();
      if (this.state != State.WAITING && this.state != State.STARTING) {
         next.addAll(this.sidebar(null));
      } else {
         next.add("§8" + this.mode.title);
         next.add("§0");
         next.add("§fOyuncular: §a" + this.players.size() + "§7/" + this.mode.maxPlayers);
         next.add("§1");
         next.add(this.state == State.STARTING ? "§fBaşlıyor: §a" + this.countdown + " sn" : "§fOyuncu bekleniyor §7(" + this.mode.minPlayers + "+)");
         next.add("§2");
         next.add("§7Takım: §f" + (this.mode.teamSize == 1 ? "Tek" : this.mode.teamSize + " kişilik"));
      }

      next.add("§3 ");
      next.add("§e" + this.arcade.plugin.getName().replace("NexusPvP", "Pisan PvP").replace("PisanArcade", "Pisan Arcade"));
      next.add("§episangames.exaroton.me");
      while (next.size() > 15) {
         next.remove(next.size() - 4);
      }
      Set<String> unique = new LinkedHashSet<>();

      for (String line : next) {
         String l = line.length() > 40 ? line.substring(0, 40) : line;

         while (unique.contains(l)) {
            l = l + "§r";
         }

         unique.add(l);
      }

      List<String> fresh = new ArrayList<>(unique);

      for (String old : this.lines) {
         if (!fresh.contains(old)) {
            this.board.resetScores(old);
         }
      }

      int score = fresh.size();

      for (String line : fresh) {
         this.side.getScore(line).setScore(score--);
      }

      this.lines.clear();
      this.lines.addAll(fresh);
   }
}
