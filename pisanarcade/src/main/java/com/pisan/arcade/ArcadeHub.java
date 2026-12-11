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
   static final int R = 20;
   static final String TAG = "pisan_hub";
   static final int BUILD_VERSION = 2;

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
      for (int x = -3; x <= 3; x++) {
         for (int z = -3; z <= 3; z++) {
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
      for (int x = -R - 2; x <= R + 2; x++) {
         for (int z = -R - 2; z <= R + 2; z++) {
            double d = Math.sqrt(x * x + z * z);
            for (int y = Y - 3; y <= Y + 12; y++) {
               this.world.getBlockAt(x, y, z).setType(Material.AIR, false);
            }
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
            if (d < R - 4 && d > R - 9 && x * x + z * z > 0) {
               // alt kisim: ada gibi asagi incelen kaya
               int depth = (int) ((R - d) / 2);
               for (int y = Y - 2; y >= Y - 2 - depth; y--) {
                  this.world.getBlockAt(x, y, z).setType((x + z) % 3 == 0 ? Material.DEEPSLATE : Material.STONE, false);
               }
            }
         }
      }
      // NPC kaideleri
      for (int[] s : stationXZ()) {
         for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
               this.world.getBlockAt(s[0] + x, Y, s[1] + z).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
            }
         }
         Material[] tops = {Material.TNT, Material.SNOW_BLOCK, Material.MAGENTA_GLAZED_TERRACOTTA, Material.BLUE_ICE};
         this.world.getBlockAt(s[0], Y, s[1]).setType(tops[s[2]], false);
      }
   }

   static final String[] KEYS = {"tntrun", "spleef", "blockparty", "kartopu"};

   /** x, z, tur (KEYS sirasi) */
   static int[][] stationXZ() {
      return new int[][]{{-9, -6, 0}, {-3, -10, 1}, {3, -10, 2}, {9, -6, 3}};
   }

   private void decorate() {
      String[] keys = KEYS;
      Villager.Profession[] profs = {Villager.Profession.MASON, Villager.Profession.CARTOGRAPHER, Villager.Profession.CLERIC, Villager.Profession.FISHERMAN};
      int[][] xz = stationXZ();
      for (int i = 0; i < keys.length; i++) {
         Location base = new Location(this.world, xz[i][0] + 0.5, Y + 1, xz[i][1] + 0.5);
         Location look = this.spawn().clone().subtract(base);
         base.setYaw((float) Math.toDegrees(Math.atan2(-look.getX(), look.getZ())));
         Villager v = (Villager) this.world.spawnEntity(base, EntityType.VILLAGER, CreatureSpawnEvent.SpawnReason.CUSTOM);
         v.setAI(false);
         v.setInvulnerable(true);
         v.setSilent(true);
         v.setCollidable(false);
         v.setPersistent(false);
         v.setRemoveWhenFarAway(false);
         v.setProfession(profs[i]);
         v.addScoreboardTag(TAG);
         v.addScoreboardTag("station:" + keys[i]);
         TextDisplay label = (TextDisplay) this.world.spawnEntity(base.clone().add(0.0, 2.3, 0.0), EntityType.TEXT_DISPLAY);
         label.setBillboard(Display.Billboard.CENTER);
         label.setPersistent(false);
         label.addScoreboardTag(TAG);
         label.setShadowed(true);
         label.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(1.6F, 1.6F, 1.6F), new org.joml.Quaternionf()));
         this.spawned.add(v);
         this.spawned.add(label);
         this.stations.add(new Station(keys[i], v, label));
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
      title.setText("§d§lPISAN ARCADE\n§7Bir NPC'ye tıkla!");
      title.setTransformation(new org.bukkit.util.Transformation(new org.joml.Vector3f(), new org.joml.Quaternionf(), new org.joml.Vector3f(3.0F, 3.0F, 3.0F), new org.joml.Quaternionf()));
      this.spawned.add(title);
      this.plugin.decor.setup(this.world, Y, stationXZ(), KEYS, this.spawn());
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
         ArcadeMode m = ArcadeMode.parse(s.key());
         int n = m == null ? 0 : a.waiting(m) + a.playing(m);
         String sub;
         switch (s.key()) {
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
         String text = m == null ? s.key() : m.color + "§l" + m.title.toUpperCase(java.util.Locale.forLanguageTag("tr")) + "\n§7" + sub + "\n§f" + n + " §7oyuncu\n§e▶ Tıkla";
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
      this.station(e.getPlayer(), e.getRightClicked());
   }

   private void station(Player p, Entity clicked) {
      for (String t : clicked.getScoreboardTags()) {
         if (t.startsWith("station:")) {
            String key = t.substring(8);
            p.playSound(p.getLocation(), Sound.UI_BUTTON_CLICK, 1.0F, 1.0F);
            ArcadeMode m = ArcadeMode.parse(key);
            if (m != null) {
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
         this.station(p, e.getEntity());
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
