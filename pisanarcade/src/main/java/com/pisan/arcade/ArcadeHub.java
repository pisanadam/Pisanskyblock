package com.pisan.arcade;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/** Arcade sunucusunun bekleme lobisi: havada platform, oyun NPC'leri, liderler tablosu. */
final class ArcadeHub implements Listener {
   static final String WORLD = "pisan_hub";
   static final int Y = 100;
   static final int R = 44;
   static final String TAG = "pisan_hub";
   static final int BUILD_VERSION = 3;

   private final ArcadePlugin plugin;
   World world;
   private final List<Entity> spawned = new ArrayList<>();
   private final List<Station> stations = new ArrayList<>();
   private TextDisplay leaders;

   record Station(String key, Villager npc, TextDisplay label) {
   }

   ArcadeHub(ArcadePlugin plugin) {
      this.plugin = plugin;
   }

   Location spawn() {
      return new Location(this.world, 0.5, Y + 1, 6.5, 180.0F, 0.0F);
   }

   void setup() {
      WorldCreator c = new WorldCreator(WORLD);
      c.generator(new ChunkGenerator() {
      });
      c.generateStructures(false);
      this.world = c.createWorld();
      this.world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
      this.world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
      this.world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
      this.world.setGameRule(GameRule.DO_FIRE_TICK, false);
      this.world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
      this.world.setGameRule(GameRule.FALL_DAMAGE, false);
      this.world.setTime(6000L);
      this.world.setStorm(false);
      this.world.setSpawnLocation(this.spawn());
      for (int x = -4; x <= 3; x++) {
         for (int z = -4; z <= 3; z++) {
            this.world.getChunkAt(x, z).load();
            this.world.addPluginChunkTicket(x, z, this.plugin);
         }
      }
      if (this.plugin.getConfig().getInt("hub-built", 0) != BUILD_VERSION) {
         this.build();
         this.plugin.getConfig().set("hub-built", BUILD_VERSION);
         this.plugin.saveConfig();
      }
      for (Entity e : this.world.getEntities()) {
         if (e.getScoreboardTags().contains(TAG)) {
            e.remove();
         }
      }
      this.decorate();
      Bukkit.getScheduler().runTaskTimer(this.plugin, this::refresh, 20L, 40L);
   }

   void clear() {
      this.plugin.decor.clear();
      for (Entity e : this.spawned) {
         if (e.isValid()) {
            e.remove();
         }
      }
      this.spawned.clear();
   }

   private void build() {
      // eski (kucuk) platform dahil her seyi temizle
      for (int x = -R - 3; x <= R + 3; x++) {
         for (int z = -R - 3; z <= R + 3; z++) {
            for (int y = Y - 14; y <= Y + 14; y++) {
               this.world.getBlockAt(x, y, z).setType(Material.AIR, false);
            }
         }
      }
      for (int x = -R - 2; x <= R + 2; x++) {
         for (int z = -R - 2; z <= R + 2; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d > R + 0.5) {
               continue;
            }
            Material top;
            if (d > R - 0.7) {
               top = Material.MAGENTA_CONCRETE;
            } else if (d > R - 1.7) {
               top = Material.POLISHED_BLACKSTONE_BRICKS;
            } else if (d < 1.0) {
               top = Material.SEA_LANTERN;
            } else if (d < 3.0) {
               top = Material.AMETHYST_BLOCK;
            } else if (Math.abs(d - RING) < 3.2) {
               // NPC halkasinin yurume yolu
               top = Math.abs(d - RING) > 2.4 ? Material.PURPUR_PILLAR : Material.POLISHED_DEEPSLATE;
            } else if ((int) Math.floor(d) % 4 == 0) {
               top = Material.PURPUR_BLOCK;
            } else {
               top = Material.SMOOTH_QUARTZ;
            }
            this.world.getBlockAt(x, Y, z).setType(top, false);
            this.world.getBlockAt(x, Y - 1, z).setType(Material.BLACKSTONE, false);
            if (d > R - 0.7) {
               this.world.getBlockAt(x, Y + 1, z).setType(Material.MAGENTA_STAINED_GLASS, false);
            }
            if (d < R - 2) {
               // alt kisim: ada gibi asagi incelen kaya
               int depth = (int) ((R - d) / 4);
               for (int y = Y - 2; y >= Y - 2 - depth; y--) {
                  this.world.getBlockAt(x, y, z).setType((x * 7 + z * 3 + y) % 5 == 0 ? Material.DEEPSLATE : Material.STONE, false);
               }
            }
         }
      }
      // NPC kaideleri (her mod kendi renginde)
      for (int[] s : stationXZ()) {
         ArcadeMode m = MODES.get(s[2]);
         Material ped = pedestal(m.color);
         for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
               this.world.getBlockAt(s[0] + x, Y, s[1] + z).setType(x == 0 && z == 0 ? Material.POLISHED_BLACKSTONE_BRICKS : ped, false);
            }
         }
      }
   }

   static Material pedestal(String color) {
      switch (color) {
         case "§c": case "§4": return Material.RED_CONCRETE;
         case "§6": return Material.ORANGE_CONCRETE;
         case "§e": return Material.YELLOW_CONCRETE;
         case "§a": return Material.LIME_CONCRETE;
         case "§2": return Material.GREEN_CONCRETE;
         case "§b": return Material.LIGHT_BLUE_CONCRETE;
         case "§3": return Material.CYAN_CONCRETE;
         case "§9": return Material.BLUE_CONCRETE;
         case "§d": return Material.MAGENTA_CONCRETE;
         case "§5": return Material.PURPLE_CONCRETE;
         case "§7": return Material.GRAY_CONCRETE;
         default: return Material.WHITE_CONCRETE;
      }
   }

   /** Eski 4 oyunun 3D paket modelleri (halka, 3D ad, simge) bu anahtarlarla. */
   static final String[] KEYS = {"tntrun", "spleef", "blockparty", "kartopu"};
   static final List<ArcadeMode> MODES = Games.arcadeModes();
   static final double RING = 32.0;

   /** x, z, MODES sirasi. Tum modlar merkezin etrafinda tek halkada, spawn'in karsisindan baslayarak. */
   static int[][] stationXZ() {
      int n = MODES.size();
      int[][] out = new int[n][];
      for (int i = 0; i < n; i++) {
         double a = Math.PI * 2.0 * (i + 0.5) / n;
         out[i] = new int[]{(int) Math.round(Math.sin(a) * RING), (int) Math.round(-Math.cos(a) * RING), i};
      }
      return out;
   }

   /** 3D paket suslemeleri yalniz eski 4 oyunun NPC'leri icin (KEYS sirasi). */
   static int[][] decorXZ() {
      List<int[]> out = new ArrayList<>();
      for (int[] s : stationXZ()) {
         String fam = MODES.get(s[2]).family;
         for (int k = 0; k < KEYS.length; k++) {
            if (KEYS[k].equals(fam)) {
               out.add(new int[]{s[0], s[1], k});
            }
         }
      }
      return out.toArray(new int[0][]);
   }

   private void decorate() {
      Villager.Profession[] profs = {Villager.Profession.MASON, Villager.Profession.CARTOGRAPHER, Villager.Profession.CLERIC, Villager.Profession.FISHERMAN,
         Villager.Profession.ARMORER, Villager.Profession.BUTCHER, Villager.Profession.FARMER, Villager.Profession.FLETCHER, Villager.Profession.LIBRARIAN,
         Villager.Profession.TOOLSMITH, Villager.Profession.WEAPONSMITH, Villager.Profession.SHEPHERD, Villager.Profession.LEATHERWORKER};
      Location center = new Location(this.world, 0.5, Y + 1, 0.5);
      for (int[] st : stationXZ()) {
         ArcadeMode m = MODES.get(st[2]);
         String key = m.name().toLowerCase(java.util.Locale.ROOT);
         Location base = new Location(this.world, st[0] + 0.5, Y + 1, st[1] + 0.5);
         Location look = center.clone().subtract(base);
         base.setYaw((float) Math.toDegrees(Math.atan2(-look.getX(), look.getZ())));
         Villager v = (Villager) this.world.spawnEntity(base, EntityType.VILLAGER, CreatureSpawnEvent.SpawnReason.CUSTOM);
         v.setAI(false);
         v.setInvulnerable(true);
         v.setSilent(true);
         v.setCollidable(false);
         v.setPersistent(false);
         v.setRemoveWhenFarAway(false);
         v.setProfession(profs[st[2] % profs.length]);
         v.addScoreboardTag(TAG);
         v.addScoreboardTag("station:" + key);
         TextDisplay label = (TextDisplay) this.world.spawnEntity(base.clone().add(0.0, 2.3, 0.0), EntityType.TEXT_DISPLAY);
         label.setBillboard(Display.Billboard.CENTER);
         label.setPersistent(false);
         label.addScoreboardTag(TAG);
         label.setShadowed(true);
         label.setViewRange(0.6F);
         label.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(1.25F, 1.25F, 1.25F), new org.joml.Quaternionf()));
         this.spawned.add(v);
         this.spawned.add(label);
         this.stations.add(new Station(key, v, label));
         boolean has3d = java.util.Arrays.asList(KEYS).contains(m.family);
         if (!has3d) {
            // herkesin gordugu donen simge (eski 4 oyunun 3D paket simgesi var)
            org.bukkit.entity.ItemDisplay icon = this.world.spawn(base.clone().add(0.0, 3.9, 0.0), org.bukkit.entity.ItemDisplay.class, d -> {
               d.setItemStack(new ItemStack(m.icon));
               d.setBillboard(Display.Billboard.VERTICAL);
               d.setPersistent(false);
               d.addScoreboardTag(TAG);
               d.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(0.9F, 0.9F, 0.9F), new org.joml.Quaternionf()));
            });
            this.spawned.add(icon);
         }
      }
      Location lb = new Location(this.world, 0.5, Y + 3.2, 17.0, 180.0F, 0.0F);
      this.leaders = (TextDisplay) this.world.spawnEntity(lb, EntityType.TEXT_DISPLAY);
      this.leaders.setBillboard(Display.Billboard.FIXED);
      this.leaders.setRotation(180.0F, 0.0F);
      this.leaders.setPersistent(false);
      this.leaders.addScoreboardTag(TAG);
      this.leaders.setLineWidth(400);
      this.spawned.add(this.leaders);
      TextDisplay title = (TextDisplay) this.world.spawnEntity(new Location(this.world, 0.5, Y + 6.5, -12.0), EntityType.TEXT_DISPLAY);
      title.setBillboard(Display.Billboard.FIXED);
      title.setPersistent(false);
      title.addScoreboardTag(TAG);
      title.addScoreboardTag(ArcadeDecor.TITLE_TAG);
      title.setText("§d§lPISAN ARCADE\n§7" + MODES.size() + " oyun • bir NPC'ye tıkla!");
      title.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(3.0F, 3.0F, 3.0F), new org.joml.Quaternionf()));
      this.spawned.add(title);
      this.plugin.decor.setup(this.world, Y, decorXZ(), KEYS, new Location(this.world, 0.5, Y + 1, 0.5));
      this.refresh();
   }

   private void refresh() {
      Arcade a = this.plugin.arcade;
      if (a == null) {
         return;
      }
      for (Station s : this.stations) {
         if (!s.npc().isValid()) {
            continue;
         }
         ArcadeMode m = modeOf(s.key());
         int n = m == null ? 0 : a.waiting(m) + a.playing(m);
         String sub;
         switch (m != null && m.about != null ? "_about" : s.key()) {
            case "_about":
               sub = m.about;
               break;
            case "spleef":
               sub = "Karı kaz, rakibi düşür!";
               break;
            case "blockparty":
               sub = "Müzik durunca renge koş!";
               break;
            case "kartopu":
               sub = "Takım halinde kartopu savaşı";
               break;
            default:
               sub = "Bastığın blok düşer!";
         }
         String text = m == null ? s.key() : m.color + "§l" + m.title.toUpperCase(java.util.Locale.forLanguageTag("tr")) + "\n§7" + sub + "\n§f" + n + " §7oyuncu\n§e▶ Tıkla: katıl" + (m.bots ? " §8• §bSol tık: botlarla" : "");
         s.label().setText(text);
      }
      if (this.leaders != null && this.leaders.isValid()) {
         StringBuilder sb = new StringBuilder("§e§lLİDERLER §7(seviye)\n");
         int i = 1;
         for (UUID id : a.stats.top("xp", 10)) {
            int lv = a.stats.level(id);
            sb.append("\n§e").append(i++).append(". ").append(ArcadeStats.color(lv)).append("[").append(lv).append("✫] §f").append(a.stats.name(id))
               .append(" §8• §7").append(a.stats.get(id, "wins")).append(" galibiyet");
         }
         if (i == 1) {
            sb.append("\n§7Henüz kimse yok, ilk sen ol!");
         }
         this.leaders.setText(sb.toString());
      }
   }

   void hotbar(Player p) {
      p.getInventory().setItem(0, Menus.item(Material.EMERALD, "§a§lMİNİ OYUNLAR §7(sağ tık)", "§7" + this.plugin.arcade.modes.size() + " oyun • sağ tıkla botlarla oyna"));
      p.getInventory().setItem(2, Menus.item(Material.CAKE, "§d§lPARTİ & BOTLAR §7(sağ tık)", "§7Arkadaş davet et, partiye bot ekle"));
      p.getInventory().setItem(6, Menus.item(Material.TARGET, "§b§lANTRENMAN §7(sağ tık)", "§7Tüm modları tek başına ya da", "§7partinle dene • puan yazılmaz"));
      p.getInventory().setItem(4, Menus.item(Material.EXPERIENCE_BOTTLE, "§e§lSEVİYEN §7(sağ tık)", "§7İstatistiklerin"));
      if (!this.lobbyHost().isEmpty()) {
         p.getInventory().setItem(8, Menus.item(Material.COMPASS, "§d§lPISAN GAMES LOBİSİ §7(sağ tık)", "§7Ana lobiye dön"));
      }
      p.getInventory().setHeldItemSlot(0);
   }

   private String lobbyHost() {
      return this.plugin.getConfig().getString("lobby.host", "");
   }

   private boolean here(World w) {
      return w == this.world;
   }

   private boolean admin(Player p) {
      return p.hasPermission("pisanarcade.admin") && p.getGameMode() == GameMode.CREATIVE;
   }

   // ---------------------------------------------------------------- olaylar

   @EventHandler(priority = EventPriority.HIGH)
   public void interact(PlayerInteractEvent e) {
      Player p = e.getPlayer();
      if (!this.here(p.getWorld()) || this.admin(p)) {
         return;
      }
      e.setCancelled(true);
      if (e.getHand() != EquipmentSlot.HAND || e.getAction() == Action.PHYSICAL || e.getItem() == null) {
         return;
      }
      if (e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
         return;
      }
      switch (e.getItem().getType()) {
         case EMERALD -> this.plugin.arcade.menu(p);
         case CAKE -> this.plugin.arcade.party.menu(p);
         case TARGET -> this.plugin.arcade.trainingMenu(p);
         case EXPERIENCE_BOTTLE -> p.performCommand("seviye");
         case COMPASS -> {
            p.playSound(p.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 1.2F);
            this.plugin.tell(p, "Pisan Games lobisine gönderiliyorsun...");
            p.transfer(this.lobbyHost(), this.plugin.getConfig().getInt("lobby.port", 25565));
         }
         default -> {
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void npc(PlayerInteractEntityEvent e) {
      if (!this.here(e.getRightClicked().getWorld())) {
         return;
      }
      e.setCancelled(true);
      if (e.getHand() != EquipmentSlot.HAND) {
         return;
      }
      this.station(e.getPlayer(), e.getRightClicked(), false);
   }

   static ArcadeMode modeOf(String key) {
      try {
         return ArcadeMode.valueOf(key.toUpperCase(java.util.Locale.ROOT));
      } catch (IllegalArgumentException ex) {
         return ArcadeMode.parse(key);
      }
   }

   private void station(Player p, Entity clicked, boolean bots) {
      for (String t : clicked.getScoreboardTags()) {
         if (t.startsWith("station:")) {
            String key = t.substring(8);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0F, 1.0F);
            ArcadeMode m = modeOf(key);
            if (m != null && bots && m.bots) {
               this.plugin.arcade.party.playWithBots(p, m);
            } else if (m != null) {
               this.plugin.arcade.join(p, m);
            } else {
               this.plugin.arcade.menu(p);
            }
            return;
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void damage(EntityDamageEvent e) {
      if (!this.here(e.getEntity().getWorld())) {
         return;
      }
      e.setCancelled(true);
      if (e.getEntity() instanceof Player p && e.getCause() == EntityDamageEvent.DamageCause.VOID) {
         Bukkit.getScheduler().runTask(this.plugin, () -> this.plugin.teleport(p, this.spawn()));
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void hitNpc(EntityDamageByEntityEvent e) {
      if (this.here(e.getEntity().getWorld()) && e.getDamager() instanceof Player p) {
         e.setCancelled(true);
         this.station(p, e.getEntity(), true);
      }
   }

   @EventHandler
   public void move(PlayerMoveEvent e) {
      if (this.here(e.getTo().getWorld()) && e.getTo().getY() < Y - 20) {
         this.plugin.teleport(e.getPlayer(), this.spawn());
      }
   }

   @EventHandler(ignoreCancelled = true)
   public void food(FoodLevelChangeEvent e) {
      if (this.here(e.getEntity().getWorld())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void place(BlockPlaceEvent e) {
      if (this.here(e.getBlock().getWorld()) && !this.admin(e.getPlayer())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void breakBlock(BlockBreakEvent e) {
      if (this.here(e.getBlock().getWorld()) && !this.admin(e.getPlayer())) {
         e.setCancelled(true);
      }
   }

   @EventHandler
   public void drop(PlayerDropItemEvent e) {
      if (this.here(e.getPlayer().getWorld()) && !this.admin(e.getPlayer())) {
         e.setCancelled(true);
      }
   }

   @EventHandler
   public void swap(PlayerSwapHandItemsEvent e) {
      if (this.here(e.getPlayer().getWorld()) && !this.admin(e.getPlayer())) {
         e.setCancelled(true);
      }
   }

   @EventHandler
   public void click(InventoryClickEvent e) {
      if (e.getWhoClicked() instanceof Player p && this.here(p.getWorld()) && !this.admin(p) && !(e.getInventory().getHolder() instanceof Arcade.Menu)) {
         e.setCancelled(true);
      }
   }

   @EventHandler
   public void weather(WeatherChangeEvent e) {
      if (this.here(e.getWorld()) && e.toWeatherState()) {
         e.setCancelled(true);
      }
   }

   @EventHandler
   public void creature(CreatureSpawnEvent e) {
      if (this.here(e.getEntity().getWorld()) && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM) {
         e.setCancelled(true);
      }
   }

   static ItemStack none() {
      return new ItemStack(Material.AIR);
   }
}
