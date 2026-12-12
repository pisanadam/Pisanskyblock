package dev.nexuspvp;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.Function;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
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
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

/**
 * Legacy (1.8.8) Pisan PvP icin ayri Takim Oyunlari: Bed Wars ve Sky Wars.
 * Modern sunucudaki Arcade'den bagimsizdir; kendi bos dunyasinda ("pisan_takim") her oyun ayri bir yuvada kurulur.
 * NexusPlugin bu dunyadaki olaylari bu sinifa birakir (inArcade kancalari).
 */
final class Arcade implements Listener {
   static Function<Player, List<String>> EXTRA_LORE;
   static Consumer<Player> EXTRA_OPEN;
   static final int EXTRA_SLOT = 31;
   static final String WORLD = "pisan_takim";
   static final int BASE = 100;

   enum Mode {
      BW_SOLO("bedwars", "§c§lBED WARS §7• Solo", 1, 4, Material.BED),
      BW_DUO("bedwars", "§c§lBED WARS §7• İkili", 2, 4, Material.BED),
      BW_SQUAD("bedwars", "§c§lBED WARS §7• 4'lü", 4, 4, Material.BED),
      SW_SOLO("skywars", "§e§lSKY WARS §7• Solo", 1, 8, Material.EYE_OF_ENDER),
      SW_DUO("skywars", "§e§lSKY WARS §7• İkili", 2, 4, Material.EYE_OF_ENDER);

      final String family;
      final String display;
      final int teamSize;
      final int teams;
      final Material icon;

      Mode(String family, String display, int teamSize, int teams, Material icon) {
         this.family = family;
         this.display = display;
         this.teamSize = teamSize;
         this.teams = teams;
         this.icon = icon;
      }

      int max() {
         return this.teamSize * this.teams;
      }

      boolean bedwars() {
         return "bedwars".equals(this.family);
      }
   }

   static final String[] TEAM_NAME = {"Kırmızı", "Mavi", "Yeşil", "Sarı", "Turkuaz", "Beyaz", "Pembe", "Gri"};
   static final String[] TEAM_CHAT = {"§c", "§9", "§a", "§e", "§b", "§f", "§d", "§7"};
   static final byte[] TEAM_DATA = {14, 11, 5, 4, 9, 0, 6, 7};
   static final Color[] TEAM_COLOR = {Color.RED, Color.BLUE, Color.LIME, Color.YELLOW, Color.AQUA, Color.WHITE, Color.FUCHSIA, Color.GRAY};

   final NexusPlugin plugin;
   World world;
   final Map<UUID, Game> byPlayer = new HashMap<UUID, Game>();
   final List<Game> games = new ArrayList<Game>();
   final boolean[] slots = new boolean[48];
   final Random random = new Random();

   Arcade(NexusPlugin plugin) {
      this.plugin = plugin;
   }

   // ================================================================ yasam dongusu

   void enable() {
      File folder = new File(Bukkit.getWorldContainer(), WORLD);
      if (Bukkit.getWorld(WORLD) == null && folder.exists()) {
         deleteDir(folder);
      }
      WorldCreator wc = new WorldCreator(WORLD);
      wc.generator(new ChunkGenerator() {
         @Override
         public byte[][] generateBlockSections(World w, Random r, int x, int z, ChunkGenerator.BiomeGrid biomes) {
            return new byte[16][];
         }

         @Override
         public Location getFixedSpawnLocation(World w, Random r) {
            return new Location(w, 0.5, BASE + 5, 0.5);
         }
      });
      wc.generateStructures(false);
      this.world = wc.createWorld();
      this.world.setGameRuleValue("doMobSpawning", "false");
      this.world.setGameRuleValue("doDaylightCycle", "false");
      this.world.setGameRuleValue("doFireTick", "false");
      this.world.setGameRuleValue("mobGriefing", "false");
      this.world.setGameRuleValue("keepInventory", "true");
      this.world.setTime(6000L);
      this.world.setStorm(false);
      this.world.setKeepSpawnInMemory(false);
      Bukkit.getPluginManager().registerEvents(this, this.plugin);
      Bukkit.getScheduler().runTaskTimer(this.plugin, new Runnable() {
         public void run() {
            Arcade.this.tick();
         }
      }, 20L, 20L);
      Bukkit.getScheduler().runTaskTimer(this.plugin, new Runnable() {
         public void run() {
            Arcade.this.fastTick();
         }
      }, 5L, 5L);
   }

   private static void deleteDir(File f) {
      File[] kids = f.listFiles();
      if (kids != null) {
         for (File k : kids) {
            deleteDir(k);
         }
      }
      f.delete();
   }

   void shutdown() {
      for (Game g : new ArrayList<Game>(this.games)) {
         for (UUID id : new ArrayList<UUID>(g.players)) {
            Player p = Bukkit.getPlayer(id);
            this.byPlayer.remove(id);
            if (p != null) {
               p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
               this.plugin.toPractice(p);
            }
         }
      }
      this.games.clear();
   }

   boolean owns(World w) {
      return w != null && w.getName().equals(WORLD);
   }

   boolean busy(UUID id) {
      return this.byPlayer.containsKey(id);
   }

   boolean inGame(UUID id) {
      return this.byPlayer.containsKey(id);
   }

   boolean ownsMenu(Inventory inv) {
      return inv != null && (inv.getHolder() instanceof Menu);
   }

   String chatTag(UUID id) {
      Game g = this.byPlayer.get(id);
      if (g != null && g.team.containsKey(id)) {
         return TEAM_CHAT[g.team.get(id)] + "[" + TEAM_NAME[g.team.get(id)] + "] ";
      }
      return "";
   }

   boolean allowsCommand(String msg) {
      String c = msg.toLowerCase(Locale.ROOT).split(" ")[0];
      return Arrays.asList("/leave", "/ayril", "/ayrıl", "/lobi", "/spawn", "/msg", "/r", "/tell", "/w", "/party", "/p", "/parti", "/pc", "/partychat", "/ping").contains(c);
   }

   void joined(Player p) {
      if (this.owns(p.getWorld()) && !this.byPlayer.containsKey(p.getUniqueId())) {
         Bukkit.getScheduler().runTask(this.plugin, () -> this.plugin.toPractice(p));
      }
   }

   void leave(Player p, boolean disconnected) {
      Game g = this.byPlayer.remove(p.getUniqueId());
      if (g == null) {
         return;
      }
      g.remove(p, disconnected);
      p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
   }

   // ================================================================ menu & katilma

   static final class Menu implements InventoryHolder {
      final String kind;
      final Game game;
      Inventory inventory;

      Menu(String kind, Game game) {
         this.kind = kind;
         this.game = game;
      }

      public Inventory getInventory() {
         return this.inventory;
      }
   }

   static ItemStack item(Material m, String name, String... lore) {
      return PlayerMenus.item(m, name, lore);
   }

   static ItemStack item(Material m, int amount, int data, String name, String... lore) {
      ItemStack it = new ItemStack(m, amount, (short)data);
      ItemMeta meta = it.getItemMeta();
      if (name != null) {
         meta.setDisplayName(name);
      }
      if (lore.length > 0) {
         meta.setLore(Arrays.asList(lore));
      }
      it.setItemMeta(meta);
      return it;
   }

   private static final int[] MODE_SLOTS = {11, 12, 13, 14, 15};

   void menu(Player p) {
      Menu holder = new Menu("main", null);
      Inventory inv = Bukkit.createInventory(holder, 54, "§8Takım Oyunları");
      holder.inventory = inv;
      ItemStack pane = item(Material.STAINED_GLASS_PANE, 1, 15, " ");
      for (int i = 0; i < 54; i++) {
         inv.setItem(i, pane);
      }
      Mode[] modes = Mode.values();
      for (int i = 0; i < modes.length; i++) {
         Mode m = modes[i];
         inv.setItem(MODE_SLOTS[i], item(m.icon, m.display,
            m.bedwars() ? "§7Yatağını koru, rakip yatakları kır!" : "§7Adalarda sandıkları yağmala, son kalan kazanır!",
            "",
            "§7Takım: §f" + (m.teamSize == 1 ? "Tek başına" : m.teamSize + " kişilik") + " §8• §f" + m.teams + " takım",
            "§7Bekleyen: §a" + this.waiting(m) + " §8• §7Oynayan: §f" + this.playing(m),
            "",
            "§e▶ Tıkla: katıl §7(parti liderisen partinle)"));
      }
      inv.setItem(4, item(Material.EMERALD, "§a§lLEGACY TAKIM OYUNLARI", "§71.8 savaşıyla Bed Wars ve Sky Wars.", "§7Modern sunucudakilerden ayrıdır."));
      if (EXTRA_OPEN != null && EXTRA_LORE != null) {
         inv.setItem(EXTRA_SLOT, item(Material.IRON_SWORD, "§c§lTAKIMLI PVP", EXTRA_LORE.apply(p).toArray(new String[0])));
      }
      if (this.byPlayer.containsKey(p.getUniqueId())) {
         inv.setItem(49, item(Material.BARRIER, "§c§lOyundan ayrıl"));
      }
      inv.setItem(53, item(Material.BARRIER, "§cKapat"));
      p.openInventory(inv);
   }

   int waiting(Mode m) {
      int n = 0;
      for (Game g : this.games) {
         if (g.mode == m && g.state == State.WAITING) {
            n += g.players.size();
         }
      }
      return n;
   }

   int playing(Mode m) {
      int n = 0;
      for (Game g : this.games) {
         if (g.mode == m && g.state != State.WAITING) {
            n += g.players.size();
         }
      }
      return n;
   }

   @EventHandler(priority = EventPriority.LOW)
   public void menuClick(InventoryClickEvent e) {
      if (!(e.getInventory().getHolder() instanceof Menu) || !(e.getWhoClicked() instanceof Player)) {
         return;
      }
      e.setCancelled(true);
      Player p = (Player)e.getWhoClicked();
      Menu m = (Menu)e.getInventory().getHolder();
      int slot = e.getRawSlot();
      if (slot < 0 || slot >= e.getInventory().getSize()) {
         return;
      }
      if ("main".equals(m.kind)) {
         for (int i = 0; i < MODE_SLOTS.length; i++) {
            if (MODE_SLOTS[i] == slot) {
               p.closeInventory();
               this.join(p, Mode.values()[i]);
               return;
            }
         }
         if (slot == EXTRA_SLOT && EXTRA_OPEN != null) {
            EXTRA_OPEN.accept(p);
         } else if (slot == 49 && this.byPlayer.containsKey(p.getUniqueId())) {
            p.closeInventory();
            this.leave(p, false);
            this.plugin.toPractice(p);
         } else if (slot == 53) {
            p.closeInventory();
         }
      } else if ("shop".equals(m.kind) && m.game instanceof BedWars && this.byPlayer.get(p.getUniqueId()) == m.game) {
         ((BedWars)m.game).shopClick(p, slot);
      }
   }

   @EventHandler(priority = EventPriority.LOW)
   public void menuDrag(InventoryDragEvent e) {
      if (e.getInventory().getHolder() instanceof Menu) {
         e.setCancelled(true);
      }
   }

   private PartyManager parties() {
      try {
         java.lang.reflect.Field f = NexusPlugin.class.getDeclaredField("parties");
         f.setAccessible(true);
         return (PartyManager)f.get(this.plugin);
      } catch (Exception e) {
         return null;
      }
   }

   void join(Player p, Mode mode) {
      if (this.byPlayer.containsKey(p.getUniqueId())) {
         this.plugin.tell(p, "§cZaten bir takım oyunundasın. §7Çıkmak için §b/leave");
         return;
      }
      List<Player> group = new ArrayList<Player>();
      PartyManager pm = this.parties();
      PartyRegistry.Party party = pm == null ? null : pm.registry.get(p.getUniqueId());
      if (party != null && party.members.size() > 1 && party.leader.equals(p.getUniqueId())) {
         for (UUID id : party.members) {
            Player mp = Bukkit.getPlayer(id);
            if (mp != null && !this.byPlayer.containsKey(id) && this.plugin.partyReady(mp)) {
               group.add(mp);
            }
         }
         if (group.size() > mode.teamSize) {
            this.plugin.tell(p, "§cPartin bu mod için kalabalık (takım " + mode.teamSize + " kişilik). Daha büyük bir mod seç.");
            return;
         }
      } else {
         if (!this.plugin.partyReady(p)) {
            this.plugin.tell(p, "§cŞu an katılamazsın (maçta ya da sıradasın).");
            return;
         }
         group.add(p);
      }
      Game g = null;
      for (Game x : this.games) {
         if (x.mode == mode && x.state == State.WAITING && x.players.size() + group.size() <= mode.max() && x.fits(group.size())) {
            g = x;
            break;
         }
      }
      if (g == null) {
         int slot = -1;
         for (int i = 0; i < this.slots.length; i++) {
            if (!this.slots[i]) {
               slot = i;
               break;
            }
         }
         if (slot < 0) {
            this.plugin.tell(p, "§cTüm arenalar dolu, biraz sonra tekrar dene.");
            return;
         }
         this.slots[slot] = true;
         g = mode.bedwars() ? new BedWars(this, mode, slot) : new SkyWars(this, mode, slot);
         this.games.add(g);
         g.build();
      }
      g.addGroup(group);
   }

   /** Yalniz konsol/rcon: "takimtest <oyuncu> <mod>" tek kisiyle oyunu acar (kazanma kontrolu kapali). */
   @EventHandler
   public void rcon(org.bukkit.event.server.RemoteServerCommandEvent e) {
      this.console(e);
   }

   @EventHandler
   public void console(org.bukkit.event.server.ServerCommandEvent e) {
      String[] a = e.getCommand().trim().split("\\s+");
      if (a.length < 3 || !a[0].equalsIgnoreCase("takimtest")) {
         return;
      }
      e.setCommand("list");
      Player p = Bukkit.getPlayerExact(a[1]);
      Mode m;
      try {
         m = Mode.valueOf(a[2].toUpperCase(Locale.ROOT));
      } catch (IllegalArgumentException ex) {
         e.getSender().sendMessage("Modlar: " + Arrays.toString(Mode.values()));
         return;
      }
      if (p == null) {
         e.getSender().sendMessage("Oyuncu yok.");
         return;
      }
      this.join(p, m);
      Game g = this.byPlayer.get(p.getUniqueId());
      if (g != null) {
         g.test = true;
         g.countdown = 2;
         e.getSender().sendMessage("Test oyunu: " + m + " yuva " + g.slot);
      }
   }

   // ================================================================ zamanlayicilar

   private void tick() {
      for (Game g : new ArrayList<Game>(this.games)) {
         try {
            g.second();
         } catch (RuntimeException ex) {
            this.plugin.getLogger().warning("Takim oyunu hatasi: " + ex);
            ex.printStackTrace();
         }
      }
   }

   private void fastTick() {
      for (Game g : new ArrayList<Game>(this.games)) {
         if (g.state == State.RUNNING) {
            for (UUID id : new ArrayList<UUID>(g.alive)) {
               Player p = Bukkit.getPlayer(id);
               if (p != null && p.getLocation().getY() < BASE - 30 && p.getGameMode() != GameMode.SPECTATOR) {
                  g.died(p, g.lastHitter(id), true);
               }
            }
         } else if (g.state == State.WAITING) {
            for (UUID id : g.players) {
               Player p = Bukkit.getPlayer(id);
               if (p != null && p.getLocation().getY() < BASE + 20) {
                  p.teleport(g.waitSpot());
               }
            }
         }
      }
   }

   void finished(Game g) {
      this.games.remove(g);
      g.clearMap(() -> this.slots[g.slot] = false);
   }

   Game gameAt(Location l) {
      if (l == null || !this.owns(l.getWorld())) {
         return null;
      }
      int slot = (int)Math.floor((l.getX() + 500.0) / 1000.0);
      for (Game g : this.games) {
         if (g.slot == slot) {
            return g;
         }
      }
      return null;
   }

   // ================================================================ olaylar

   @EventHandler(priority = EventPriority.HIGH)
   public void damage(EntityDamageEvent e) {
      if (!this.owns(e.getEntity().getWorld())) {
         return;
      }
      if (e.getEntity() instanceof Villager) {
         e.setCancelled(true);
         return;
      }
      if (!(e.getEntity() instanceof Player)) {
         return;
      }
      Player p = (Player)e.getEntity();
      Game g = this.byPlayer.get(p.getUniqueId());
      if (g == null || g.state != State.RUNNING || !g.alive.contains(p.getUniqueId()) || g.ticks < g.graceUntil) {
         e.setCancelled(true);
         return;
      }
      Player attacker = null;
      if (e instanceof EntityDamageByEntityEvent) {
         Entity d = ((EntityDamageByEntityEvent)e).getDamager();
         if (d instanceof Player) {
            attacker = (Player)d;
         } else if (d instanceof Projectile && ((Projectile)d).getShooter() instanceof Player) {
            attacker = (Player)((Projectile)d).getShooter();
         } else if (d instanceof TNTPrimed && ((TNTPrimed)d).getSource() instanceof Player) {
            attacker = (Player)((TNTPrimed)d).getSource();
         }
         if (attacker != null && attacker != p) {
            if (!g.alive.contains(attacker.getUniqueId()) || g.friendly(p.getUniqueId(), attacker.getUniqueId())) {
               e.setCancelled(true);
               return;
            }
            g.lastHit.put(p.getUniqueId(), attacker.getUniqueId());
            g.lastHitAt.put(p.getUniqueId(), System.currentTimeMillis());
         }
         if (d instanceof Fireball || d instanceof TNTPrimed) {
            e.setDamage(Math.min(e.getDamage(), 4.0));
         }
      }
      if (e.getCause() == EntityDamageEvent.DamageCause.VOID) {
         e.setCancelled(true);
         g.died(p, g.lastHitter(p.getUniqueId()), true);
         return;
      }
      if (p.getHealth() - e.getFinalDamage() <= 0.0) {
         e.setCancelled(true);
         g.died(p, attacker != null && attacker != p ? attacker.getUniqueId() : g.lastHitter(p.getUniqueId()), false);
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void food(FoodLevelChangeEvent e) {
      if (this.owns(e.getEntity().getWorld())) {
         e.setCancelled(true);
         ((Player)e.getEntity()).setFoodLevel(20);
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void spawn(CreatureSpawnEvent e) {
      if (this.owns(e.getLocation().getWorld()) && e.getSpawnReason() != CreatureSpawnEvent.SpawnReason.CUSTOM) {
         e.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void place(BlockPlaceEvent e) {
      if (!this.owns(e.getBlock().getWorld())) {
         return;
      }
      Player p = e.getPlayer();
      Game g = this.byPlayer.get(p.getUniqueId());
      if (g == null || g.state != State.RUNNING || !g.alive.contains(p.getUniqueId()) || !g.inside(e.getBlock().getLocation())) {
         e.setCancelled(true);
         return;
      }
      if (!g.canPlace(p, e.getBlock())) {
         e.setCancelled(true);
         return;
      }
      if (e.getBlock().getType() == Material.TNT) {
         e.setCancelled(true);
         ItemStack hand = p.getItemInHand();
         if (hand.getAmount() <= 1) {
            p.setItemInHand(null);
         } else {
            hand.setAmount(hand.getAmount() - 1);
         }
         TNTPrimed tnt = (TNTPrimed)e.getBlock().getWorld().spawn(e.getBlock().getLocation().add(0.5, 0.0, 0.5), TNTPrimed.class);
         tnt.setFuseTicks(50);
         tnt.setYield(3.0F);
         return;
      }
      g.placed.add(key(e.getBlock()));
      g.track(e.getBlock());
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void breakBlock(BlockBreakEvent e) {
      if (!this.owns(e.getBlock().getWorld())) {
         return;
      }
      Player p = e.getPlayer();
      Game g = this.byPlayer.get(p.getUniqueId());
      if (g == null || g.state != State.RUNNING || !g.alive.contains(p.getUniqueId())) {
         e.setCancelled(true);
         return;
      }
      if (!g.canBreak(p, e.getBlock())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void explode(EntityExplodeEvent e) {
      Game g = this.gameAt(e.getLocation());
      if (g == null) {
         if (this.owns(e.getLocation().getWorld())) {
            e.blockList().clear();
         }
         return;
      }
      Iterator<Block> it = e.blockList().iterator();
      while (it.hasNext()) {
         Block b = it.next();
         Material t = b.getType();
         if (!g.placed.contains(key(b)) || t == Material.OBSIDIAN || t == Material.GLASS || t == Material.STAINED_GLASS || t == Material.ENDER_STONE && e.getEntity() instanceof Fireball) {
            it.remove();
         } else {
            g.placed.remove(key(b));
         }
      }
      e.setYield(0.0F);
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void interact(PlayerInteractEvent e) {
      Player p = e.getPlayer();
      if (!this.owns(p.getWorld())) {
         return;
      }
      Game g = this.byPlayer.get(p.getUniqueId());
      ItemStack hand = e.getItem();
      if (g == null || hand == null) {
         return;
      }
      boolean right = e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK;
      if (g.state == State.WAITING && right && hand.getType() == Material.BED) {
         e.setCancelled(true);
         this.leave(p, false);
         this.plugin.toPractice(p);
         return;
      }
      if (g.state == State.RUNNING && right && hand.getType() == Material.FIREBALL && g.alive.contains(p.getUniqueId())) {
         e.setCancelled(true);
         Long last = g.fireballAt.get(p.getUniqueId());
         if (last != null && System.currentTimeMillis() - last < 500L) {
            return;
         }
         g.fireballAt.put(p.getUniqueId(), System.currentTimeMillis());
         if (hand.getAmount() <= 1) {
            p.setItemInHand(null);
         } else {
            hand.setAmount(hand.getAmount() - 1);
         }
         Fireball fb = p.launchProjectile(Fireball.class);
         fb.setYield(2.0F);
         fb.setIsIncendiary(false);
         fb.setVelocity(p.getLocation().getDirection().multiply(1.2));
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void interactEntity(PlayerInteractEntityEvent e) {
      if (!this.owns(e.getPlayer().getWorld())) {
         return;
      }
      if (e.getRightClicked() instanceof Villager) {
         e.setCancelled(true);
         Game g = this.byPlayer.get(e.getPlayer().getUniqueId());
         if (g instanceof BedWars && g.state == State.RUNNING && g.alive.contains(e.getPlayer().getUniqueId())) {
            ((BedWars)g).openShop(e.getPlayer());
         }
      }
   }

   @EventHandler(priority = EventPriority.HIGH)
   public void drop(PlayerDropItemEvent e) {
      if (!this.owns(e.getPlayer().getWorld())) {
         return;
      }
      Game g = this.byPlayer.get(e.getPlayer().getUniqueId());
      if (g == null || g.state != State.RUNNING) {
         e.setCancelled(true);
         return;
      }
      Material t = e.getItemDrop().getItemStack().getType();
      if (g instanceof BedWars && (t == Material.WOOD_SWORD || t.name().startsWith("LEATHER_"))) {
         e.setCancelled(true);
      }
   }

   static long key(Block b) {
      return ((long)(b.getX() + 30000000) & 0x3FFFFFFL) << 38 | ((long)(b.getZ() + 30000000) & 0x3FFFFFFL) << 12 | (long)(b.getY() & 0xFFF);
   }

   // ================================================================ oyun tabani

   enum State {
      WAITING,
      RUNNING,
      ENDING
   }

   abstract static class Game {
      final Arcade arcade;
      final Mode mode;
      final int slot;
      final int cx;
      final World world;
      final LinkedHashSet<UUID> players = new LinkedHashSet<UUID>();
      final List<List<UUID>> groups = new ArrayList<List<UUID>>();
      final Map<UUID, Integer> team = new HashMap<UUID, Integer>();
      final LinkedHashSet<UUID> alive = new LinkedHashSet<UUID>();
      final Set<Long> placed = new HashSet<Long>();
      final List<Block> touched = new ArrayList<Block>();
      final Set<Long> touchedKeys = new HashSet<Long>();
      final Map<UUID, UUID> lastHit = new HashMap<UUID, UUID>();
      final Map<UUID, Long> lastHitAt = new HashMap<UUID, Long>();
      final Map<UUID, Integer> kills = new HashMap<UUID, Integer>();
      final Map<UUID, Long> fireballAt = new HashMap<UUID, Long>();
      final List<Entity> entities = new ArrayList<Entity>();
      State state = State.WAITING;
      boolean test;
      int countdown = -1;
      int ticks;
      int graceUntil;
      int endTimer;
      final Scoreboard board;
      Objective side;

      Game(Arcade arcade, Mode mode, int slot) {
         this.arcade = arcade;
         this.mode = mode;
         this.slot = slot;
         this.cx = slot * 1000;
         this.world = arcade.world;
         this.board = Bukkit.getScoreboardManager().getNewScoreboard();
         for (int t = 0; t < mode.teams; t++) {
            Team st = this.board.registerNewTeam("t" + t);
            st.setPrefix(TEAM_CHAT[t]);
            st.setAllowFriendlyFire(false);
            st.setCanSeeFriendlyInvisibles(true);
         }
      }

      Location at(double x, double y, double z) {
         return new Location(this.world, this.cx + x, y, z);
      }

      Location waitSpot() {
         return this.at(0.5, BASE + 31, 0.5);
      }

      boolean inside(Location l) {
         double dx = l.getX() - this.cx;
         return Math.abs(dx) <= 75.0 && Math.abs(l.getZ()) <= 75.0 && l.getY() >= BASE - 20 && l.getY() <= BASE + 28;
      }

      void set(int x, int y, int z, Material m, int data) {
         Block b = this.world.getBlockAt(this.cx + x, y, z);
         b.setTypeIdAndData(m.getId(), (byte)data, false);
         this.track(b);
      }

      void track(Block b) {
         if (this.touchedKeys.add(key(b))) {
            this.touched.add(b);
         }
      }

      boolean fits(int groupSize) {
         if (this.mode.teamSize == 1) {
            return groupSize == 1;
         }
         // en az bir takimda bu grup icin yer olmali
         int[] fill = this.plannedFill(null);
         for (int f : fill) {
            if (f + groupSize <= this.mode.teamSize) {
               return true;
            }
         }
         return false;
      }

      /** Gruplari bolmeden takimlara dagitir (buyukten kucuge, en bos takima). */
      int[] plannedFill(Map<UUID, Integer> out) {
         int[] fill = new int[this.mode.teams];
         List<List<UUID>> sorted = new ArrayList<List<UUID>>(this.groups);
         Collections.sort(sorted, (a, b) -> b.size() - a.size());
         for (List<UUID> g : sorted) {
            int best = -1;
            for (int t = 0; t < fill.length; t++) {
               if (fill[t] + g.size() <= this.mode.teamSize && (best < 0 || fill[t] < fill[best])) {
                  best = t;
               }
            }
            if (best < 0) {
               best = 0;
            }
            fill[best] += g.size();
            if (out != null) {
               for (UUID id : g) {
                  out.put(id, best);
               }
            }
         }
         return fill;
      }

      void addGroup(List<Player> group) {
         List<UUID> ids = new ArrayList<UUID>();
         for (Player p : group) {
            this.arcade.plugin.preparePracticeAction(p, false);
            ids.add(p.getUniqueId());
            this.players.add(p.getUniqueId());
            this.arcade.byPlayer.put(p.getUniqueId(), this);
            this.arcade.plugin.clean(p);
            p.setGameMode(GameMode.ADVENTURE);
            p.teleport(this.waitSpot());
            p.getInventory().setItem(8, item(Material.BED, "§c§lAyrıl §7[Sağ tık]"));
            p.setScoreboard(this.board);
         }
         this.groups.add(ids);
         this.message("§a+ §f" + group.get(0).getName() + (group.size() > 1 ? " §7partisi (" + group.size() + ")" : "") + " §7katıldı §8(" + this.players.size() + "/" + this.mode.max() + ")");
         if (this.players.size() >= this.mode.max() && this.countdown > 5) {
            this.countdown = 5;
         }
      }

      void remove(Player p, boolean disconnected) {
         UUID id = p.getUniqueId();
         this.players.remove(id);
         for (List<UUID> g : this.groups) {
            g.remove(id);
         }
         this.groups.removeIf(List::isEmpty);
         Team t = this.board.getEntryTeam(p.getName());
         if (t != null) {
            t.removeEntry(p.getName());
         }
         if (this.state == State.WAITING) {
            this.message("§c- §f" + p.getName() + " §7ayrıldı §8(" + this.players.size() + "/" + this.mode.max() + ")");
            if (this.players.isEmpty()) {
               this.state = State.ENDING;
               this.arcade.finished(this);
            }
         } else if (this.state == State.RUNNING) {
            if (this.alive.remove(id)) {
               this.message(this.color(id) + p.getName() + " §7oyundan ayrıldı.");
               this.eliminated(id);
               this.checkWin();
            }
         }
         if (this.players.isEmpty() && this.state != State.WAITING && this.arcade.games.contains(this)) {
            this.state = State.ENDING;
            this.arcade.finished(this);
         }
      }

      boolean friendly(UUID a, UUID b) {
         Integer ta = this.team.get(a);
         return ta != null && ta.equals(this.team.get(b));
      }

      UUID lastHitter(UUID id) {
         Long at = this.lastHitAt.get(id);
         return at != null && System.currentTimeMillis() - at < 12000L ? this.lastHit.get(id) : null;
      }

      String color(UUID id) {
         Integer t = this.team.get(id);
         return t == null ? "§7" : TEAM_CHAT[t];
      }

      String name(UUID id) {
         Player p = Bukkit.getPlayer(id);
         return p == null ? "?" : p.getName();
      }

      void message(String msg) {
         for (UUID id : this.players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
               p.sendMessage(msg);
            }
         }
      }

      void title(String a, String b) {
         for (UUID id : this.players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
               p.sendTitle(a, b);
            }
         }
      }

      void sound(Sound s, float pitch) {
         for (UUID id : this.players) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
               p.playSound(p.getLocation(), s, 1.0F, pitch);
            }
         }
      }

      Set<Integer> aliveTeams() {
         Set<Integer> out = new LinkedHashSet<Integer>();
         for (UUID id : this.alive) {
            out.add(this.team.get(id));
         }
         return out;
      }

      void second() {
         this.ticks++;
         if (this.state == State.WAITING) {
            int min = 2;
            if (this.test || this.players.size() >= min && this.groups.size() >= 2) {
               if (this.countdown < 0) {
                  this.countdown = 20;
               }
               if (this.countdown == 20 || this.countdown == 10 || this.countdown <= 5) {
                  this.message("§eOyun §f" + this.countdown + " §esaniye içinde başlıyor!");
                  this.sound(Sound.NOTE_PLING, 1.0F);
               }
               if (this.countdown-- <= 0) {
                  this.begin();
               }
            } else {
               if (this.countdown >= 0) {
                  this.message("§cYeterli oyuncu kalmadı, geri sayım durdu.");
               }
               this.countdown = -1;
               if (this.ticks % 15 == 0) {
                  this.message("§7Oyuncu bekleniyor... §f" + this.players.size() + "/" + this.mode.max() + " §8• §7en az 2 farklı oyuncu/parti gerekir");
               }
            }
         } else if (this.state == State.RUNNING) {
            this.running();
         } else if (this.state == State.ENDING) {
            if (--this.endTimer <= 0) {
               for (UUID id : new ArrayList<UUID>(this.players)) {
                  Player p = Bukkit.getPlayer(id);
                  this.arcade.byPlayer.remove(id);
                  if (p != null) {
                     p.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
                     this.arcade.plugin.toPractice(p);
                  }
               }
               this.players.clear();
               if (this.arcade.games.contains(this)) {
                  this.arcade.finished(this);
               }
               return;
            }
         }
         this.sidebar();
      }

      void begin() {
         this.state = State.RUNNING;
         this.ticks = 0;
         this.plannedFill(this.team);
         for (UUID id : this.players) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) {
               continue;
            }
            int t = this.team.get(id);
            this.board.getTeam("t" + t).addEntry(p.getName());
            this.alive.add(id);
         }
         this.started();
         this.sound(Sound.ENDERDRAGON_GROWL, 1.2F);
      }

      void eliminated(UUID id) {
      }

      void checkWin() {
         if (this.state != State.RUNNING || this.test && !this.alive.isEmpty()) {
            return;
         }
         Set<Integer> teams = this.aliveTeams();
         if (teams.size() <= 1) {
            this.state = State.ENDING;
            this.endTimer = 7;
            if (teams.isEmpty()) {
               this.title("§7§lBERABERE", "");
               return;
            }
            int t = teams.iterator().next();
            List<String> names = new ArrayList<String>();
            for (Map.Entry<UUID, Integer> en : this.team.entrySet()) {
               if (en.getValue() == t) {
                  names.add(this.name(en.getKey()));
               }
            }
            this.message("");
            this.message("§6§l★ KAZANAN: " + TEAM_CHAT[t] + "§l" + TEAM_NAME[t] + " takım §8• §f" + String.join("§7, §f", names));
            UUID best = null;
            for (Map.Entry<UUID, Integer> k : this.kills.entrySet()) {
               if (best == null || k.getValue() > this.kills.get(best)) {
                  best = k.getKey();
               }
            }
            if (best != null) {
               this.message("§7En çok öldüren: " + this.color(best) + this.name(best) + " §8(" + this.kills.get(best) + ")");
            }
            this.message("");
            for (UUID id : this.players) {
               Player p = Bukkit.getPlayer(id);
               if (p == null) {
                  continue;
               }
               boolean won = Integer.valueOf(t).equals(this.team.get(id));
               p.sendTitle(won ? "§6§lKAZANDIN!" : "§c§lKAYBETTİN", TEAM_CHAT[t] + TEAM_NAME[t] + " takım kazandı");
               p.playSound(p.getLocation(), won ? Sound.LEVEL_UP : Sound.WITHER_DEATH, 1.0F, 1.0F);
            }
         }
      }

      void spectate(Player p) {
         p.setGameMode(GameMode.SPECTATOR);
         p.teleport(this.at(0.5, BASE + 20, 0.5));
      }

      void sidebar() {
         if (this.side != null) {
            this.side.unregister();
         }
         this.side = this.board.registerNewObjective("p" + (this.ticks % 2), "dummy");
         this.side.setDisplayName(this.mode.bedwars() ? "§c§lBED WARS" : "§e§lSKY WARS");
         this.side.setDisplaySlot(DisplaySlot.SIDEBAR);
         List<String> lines = this.lines();
         int score = lines.size();
         Set<String> used = new HashSet<String>();
         for (String l : lines) {
            String s = l;
            while (!used.add(s)) {
               s = s + "§r";
            }
            if (s.length() > 40) {
               s = s.substring(0, 40);
            }
            this.side.getScore(s).setScore(score--);
         }
      }

      List<String> lines() {
         List<String> l = new ArrayList<String>();
         l.add("§7" + this.mode.display.replace("§l", "").replace("§c", "").replace("§e", ""));
         l.add(" ");
         if (this.state == State.WAITING) {
            l.add("§fOyuncu: §a" + this.players.size() + "/" + this.mode.max());
            l.add(this.countdown >= 0 ? "§fBaşlıyor: §a" + (this.countdown + 1) + " sn" : "§7Bekleniyor...");
         } else {
            this.gameLines(l);
         }
         l.add("  ");
         l.add("§bPisan PvP §7Legacy");
         return l;
      }

      void clearMap(Runnable done) {
         for (Entity e : this.entities) {
            e.remove();
         }
         for (Entity e : this.world.getEntities()) {
            if (!(e instanceof Player) && Math.abs(e.getLocation().getX() - this.cx) < 120.0) {
               e.remove();
            }
         }
         final List<Block> list = new ArrayList<Block>(this.touched);
         final int[] index = {0};
         new org.bukkit.scheduler.BukkitRunnable() {
            public void run() {
               int end = Math.min(list.size(), index[0] + 4000);
               for (int i = index[0]; i < end; i++) {
                  Block b = list.get(i);
                  if (b.getType() != Material.AIR) {
                     if (b.getState() instanceof InventoryHolder) {
                        ((InventoryHolder)b.getState()).getInventory().clear();
                     }
                     b.setTypeIdAndData(0, (byte)0, false);
                  }
               }
               index[0] = end;
               if (end >= list.size()) {
                  // yerlestirilmis ama izlenmemis kalan bloklar (su, ates vb.) icin genis tarama
                  this.cancel();
                  Game.this.sweep(done);
               }
            }
         }.runTaskTimer(this.arcade.plugin, 1L, 1L);
      }

      void sweep(Runnable done) {
         final int[] x = {-75};
         new org.bukkit.scheduler.BukkitRunnable() {
            public void run() {
               for (int n = 0; n < 6 && x[0] <= 75; n++, x[0]++) {
                  for (int z = -75; z <= 75; z++) {
                     for (int y = BASE - 20; y <= BASE + 35; y++) {
                        Block b = Game.this.world.getBlockAt(Game.this.cx + x[0], y, z);
                        if (b.getType() != Material.AIR) {
                           b.setTypeIdAndData(0, (byte)0, false);
                        }
                     }
                  }
               }
               if (x[0] > 75) {
                  this.cancel();
                  done.run();
               }
            }
         }.runTaskTimer(this.arcade.plugin, 1L, 1L);
      }

      abstract void build();

      abstract void started();

      abstract void running();

      abstract void gameLines(List<String> l);

      abstract boolean canPlace(Player p, Block b);

      abstract boolean canBreak(Player p, Block b);

      abstract void died(Player p, UUID killer, boolean voidDeath);

      void credit(Player p, UUID killer, boolean fin) {
         if (killer != null && !killer.equals(p.getUniqueId())) {
            this.kills.merge(killer, 1, Integer::sum);
            Player k = Bukkit.getPlayer(killer);
            if (k != null) {
               k.playSound(k.getLocation(), Sound.ORB_PICKUP, 1.0F, 1.0F);
            }
            this.message(this.color(p.getUniqueId()) + p.getName() + " §7" + (fin ? "§b§lFİNAL §7" : "") + "öldürüldü: " + this.color(killer) + this.name(killer));
         } else {
            this.message(this.color(p.getUniqueId()) + p.getName() + " §7" + (fin ? "§b§lFİNAL §7" : "") + "öldü.");
         }
         this.lastHit.remove(p.getUniqueId());
      }

      void reset(Player p) {
         this.arcade.plugin.clean(p);
         p.setGameMode(GameMode.SURVIVAL);
      }

      static ItemStack colored(Material m, int t) {
         ItemStack it = new ItemStack(m);
         LeatherArmorMeta meta = (LeatherArmorMeta)it.getItemMeta();
         meta.setColor(TEAM_COLOR[t]);
         meta.spigot().setUnbreakable(true);
         it.setItemMeta(meta);
         return it;
      }

      static ItemStack unbreakable(ItemStack it) {
         ItemMeta meta = it.getItemMeta();
         meta.spigot().setUnbreakable(true);
         it.setItemMeta(meta);
         return it;
      }
   }

   // ================================================================ BED WARS

   static final class BedWars extends Game {
      static final int D = 40;
      final Location[] spawn = new Location[4];
      final Location[] gen = new Location[4];
      final Block[][] bed = new Block[4][2];
      final boolean[] bedAlive = new boolean[4];
      final Map<UUID, Integer> armor = new HashMap<UUID, Integer>();
      final Map<UUID, Integer> pickaxe = new HashMap<UUID, Integer>();
      final Map<UUID, Boolean> shears = new HashMap<UUID, Boolean>();
      final Map<UUID, Integer> respawnAt = new HashMap<UUID, Integer>();
      final List<Location> diamonds = new ArrayList<Location>();
      final List<Location> emeralds = new ArrayList<Location>();
      final List<Villager> shops = new ArrayList<Villager>();
      final List<Location> shopSpots = new ArrayList<Location>();

      BedWars(Arcade a, Mode m, int slot) {
         super(a, m, slot);
      }

      static int[] dir(int t) {
         // takimdan merkeze dogru birim vektor
         switch (t) {
            case 0:
               return new int[]{0, 1};
            case 1:
               return new int[]{-1, 0};
            case 2:
               return new int[]{0, -1};
            default:
               return new int[]{1, 0};
         }
      }

      @Override
      void build() {
         // bekleme kutusu
         this.waitBox();
         for (int t = 0; t < 4; t++) {
            int[] d = dir(t);
            int ix = -d[0] * D;
            int iz = -d[1] * D;
            for (int x = -4; x <= 4; x++) {
               for (int z = -4; z <= 4; z++) {
                  this.set(ix + x, BASE, iz + z, Material.WOOL, TEAM_DATA[t]);
                  if (Math.abs(x) < 4 && Math.abs(z) < 4) {
                     this.set(ix + x, BASE - 1, iz + z, Material.STAINED_CLAY, TEAM_DATA[t]);
                  }
               }
            }
            // yatak (merkeze dogru): ayak 3, bas 4
            int bedData = d[1] == 1 ? 0 : (d[0] == -1 ? 1 : (d[1] == -1 ? 2 : 3));
            int fx = ix + d[0] * 3;
            int fz = iz + d[1] * 3;
            this.set(fx, BASE + 1, fz, Material.BED_BLOCK, bedData);
            this.set(fx + d[0], BASE + 1, fz + d[1], Material.BED_BLOCK, bedData | 8);
            this.bed[t][0] = this.world.getBlockAt(this.cx + fx, BASE + 1, fz);
            this.bed[t][1] = this.world.getBlockAt(this.cx + fx + d[0], BASE + 1, fz + d[1]);
            this.spawn[t] = this.at(ix + 0.5, BASE + 1, iz + 0.5);
            this.spawn[t].setYaw(d[1] == 1 ? 0.0F : (d[0] == -1 ? 90.0F : (d[1] == -1 ? 180.0F : -90.0F)));
            this.gen[t] = this.at(ix - d[0] * 3 + 0.5, BASE + 1.2, iz - d[1] * 3 + 0.5);
            this.set(ix - d[0] * 3, BASE, iz - d[1] * 3, Material.IRON_BLOCK, 0);
            // dukkan (yanda)
            int px = d[1];
            int pz = -d[0];
            this.shopSpots.add(this.at(ix + px * 3 + 0.5, BASE + 1, iz + pz * 3 + 0.5));
            this.set(ix + px * 3, BASE, iz + pz * 3, Material.EMERALD_BLOCK, 0);
         }
         // elmas adalari (capraz)
         int[][] diag = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
         for (int[] g : diag) {
            int ix = g[0] * 26;
            int iz = g[1] * 26;
            for (int x = -2; x <= 2; x++) {
               for (int z = -2; z <= 2; z++) {
                  this.set(ix + x, BASE, iz + z, Material.STONE, 0);
               }
            }
            this.set(ix, BASE, iz, Material.DIAMOND_BLOCK, 0);
            this.diamonds.add(this.at(ix + 0.5, BASE + 1.2, iz + 0.5));
         }
         // merkez (zumrut)
         for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
               if (Math.abs(x) + Math.abs(z) <= 8) {
                  this.set(x, BASE, z, (x + z & 1) == 0 ? Material.QUARTZ_BLOCK : Material.SMOOTH_BRICK, 0);
               }
            }
         }
         this.set(0, BASE, 0, Material.EMERALD_BLOCK, 0);
         this.emeralds.add(this.at(0.5, BASE + 1.2, 0.5));
         this.set(3, BASE + 1, 3, Material.GLOWSTONE, 0);
         this.set(-3, BASE + 1, -3, Material.GLOWSTONE, 0);
         this.set(3, BASE + 1, -3, Material.GLOWSTONE, 0);
         this.set(-3, BASE + 1, 3, Material.GLOWSTONE, 0);
      }

      void waitBox() {
         for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
               this.set(x, BASE + 30, z, Material.STAINED_GLASS, (x + z & 1) == 0 ? 0 : 3);
               if (Math.abs(x) == 5 || Math.abs(z) == 5) {
                  for (int y = 1; y <= 3; y++) {
                     this.set(x, BASE + 30 + y, z, Material.GLASS, 0);
                  }
               }
            }
         }
      }

      void removeWaitBox() {
         for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
               for (int y = 0; y <= 3; y++) {
                  this.world.getBlockAt(this.cx + x, BASE + 30 + y, z).setTypeIdAndData(0, (byte)0, false);
               }
            }
         }
      }

      @Override
      void started() {
         this.removeWaitBox();
         this.graceUntil = 0;
         Set<Integer> used = new HashSet<Integer>(this.team.values());
         for (int t = 0; t < 4; t++) {
            this.bedAlive[t] = used.contains(t);
            if (!this.bedAlive[t]) {
               this.bed[t][0].setTypeIdAndData(0, (byte)0, false);
               this.bed[t][1].setTypeIdAndData(0, (byte)0, false);
            }
         }
         for (Location l : this.shopSpots) {
            Villager v = (Villager)this.world.spawn(l, Villager.class);
            v.setProfession(Villager.Profession.LIBRARIAN);
            v.setCustomName("§e§lMAĞAZA §7(sağ tık)");
            v.setCustomNameVisible(true);
            v.addPotionEffect(new PotionEffect(PotionEffectType.SLOW, Integer.MAX_VALUE, 20, false, false));
            this.shops.add(v);
            this.entities.add(v);
         }
         for (UUID id : this.alive) {
            Player p = Bukkit.getPlayer(id);
            if (p != null) {
               this.respawn(p);
            }
         }
         this.title("§c§lBED WARS", "§7Yatağını koru, diğerlerini kır!");
         this.message("§c§lBED WARS §8• §7Demir/altın adanda, §belmas §7çapraz adalarda, §azümrüt §7ortada.");
         this.message("§7Mağaza: adandaki köylüye sağ tıkla. Yatağın kırılırsa bir daha doğamazsın!");
      }

      void respawn(Player p) {
         UUID id = p.getUniqueId();
         int t = this.team.get(id);
         this.reset(p);
         p.teleport(this.spawn[t]);
         this.kit(p);
      }

      void kit(Player p) {
         UUID id = p.getUniqueId();
         int t = this.team.get(id);
         PlayerInventory inv = p.getInventory();
         inv.setItem(0, unbreakable(new ItemStack(Material.WOOD_SWORD)));
         int pick = this.pickaxe.getOrDefault(id, 0);
         if (pick > 0) {
            inv.addItem(unbreakable(new ItemStack(pick == 1 ? Material.WOOD_PICKAXE : (pick == 2 ? Material.IRON_PICKAXE : Material.DIAMOND_PICKAXE))));
         }
         if (this.shears.getOrDefault(id, false)) {
            inv.addItem(unbreakable(new ItemStack(Material.SHEARS)));
         }
         int a = this.armor.getOrDefault(id, 0);
         inv.setHelmet(colored(Material.LEATHER_HELMET, t));
         inv.setChestplate(colored(Material.LEATHER_CHESTPLATE, t));
         if (a == 0) {
            inv.setLeggings(colored(Material.LEATHER_LEGGINGS, t));
            inv.setBoots(colored(Material.LEATHER_BOOTS, t));
         } else {
            Material[] legs = {null, Material.CHAINMAIL_LEGGINGS, Material.IRON_LEGGINGS, Material.DIAMOND_LEGGINGS};
            Material[] boots = {null, Material.CHAINMAIL_BOOTS, Material.IRON_BOOTS, Material.DIAMOND_BOOTS};
            inv.setLeggings(unbreakable(new ItemStack(legs[a])));
            inv.setBoots(unbreakable(new ItemStack(boots[a])));
         }
      }

      @Override
      void running() {
         // jeneratorler
         for (int t = 0; t < 4; t++) {
            if (!this.teamHasPlayers(t)) {
               continue;
            }
            this.drop(this.gen[t], Material.IRON_INGOT, 48);
            if (this.ticks % 6 == 0) {
               this.drop(this.gen[t], Material.GOLD_INGOT, 16);
            }
         }
         if (this.ticks % 30 == 0) {
            for (Location l : this.diamonds) {
               this.drop(l, Material.DIAMOND, 6);
            }
         }
         if (this.ticks % 50 == 0) {
            for (Location l : this.emeralds) {
               this.drop(l, Material.EMERALD, 4);
            }
         }
         for (int i = 0; i < this.shops.size(); i++) {
            Villager v = this.shops.get(i);
            if (v.isValid() && v.getLocation().distanceSquared(this.shopSpots.get(i)) > 0.5) {
               v.teleport(this.shopSpots.get(i));
            }
         }
         // yeniden dogma
         for (Map.Entry<UUID, Integer> en : new ArrayList<Map.Entry<UUID, Integer>>(this.respawnAt.entrySet())) {
            Player p = Bukkit.getPlayer(en.getKey());
            if (p == null || !this.alive.contains(en.getKey())) {
               this.respawnAt.remove(en.getKey());
               continue;
            }
            int left = en.getValue() - this.ticks;
            if (left <= 0) {
               this.respawnAt.remove(en.getKey());
               this.respawn(p);
               p.sendTitle("§a§lYENİDEN DOĞDUN", "");
            } else {
               p.sendTitle("§c§lÖLDÜN", "§e" + left + " §7saniye sonra doğacaksın");
            }
         }
         // yatak yok olma: 20. dakika
         if (this.ticks == 20 * 60) {
            for (int t = 0; t < 4; t++) {
               if (this.bedAlive[t]) {
                  this.destroyBed(t, null);
               }
            }
            this.message("§c§lTÜM YATAKLAR YOK OLDU! §7Artık kimse yeniden doğamaz.");
         }
         if (this.ticks == 30 * 60) {
            this.message("§7Süre doldu.");
            for (UUID id : new ArrayList<UUID>(this.alive)) {
               Player p = Bukkit.getPlayer(id);
               if (p != null) {
                  this.spectate(p);
               }
            }
            this.alive.clear();
            this.checkWin();
         }
      }

      boolean teamHasPlayers(int t) {
         for (UUID id : this.alive) {
            if (Integer.valueOf(t).equals(this.team.get(id))) {
               return true;
            }
         }
         return false;
      }

      void drop(Location l, Material m, int cap) {
         int n = 0;
         for (Entity e : this.world.getNearbyEntities(l, 2.0, 2.0, 2.0)) {
            if (e instanceof Item && ((Item)e).getItemStack().getType() == m) {
               n += ((Item)e).getItemStack().getAmount();
            }
         }
         if (n < cap) {
            Item it = this.world.dropItem(l, new ItemStack(m));
            it.setVelocity(new Vector(0, 0, 0));
         }
      }

      @Override
      void gameLines(List<String> l) {
         for (int t = 0; t < 4; t++) {
            int count = 0;
            for (UUID id : this.alive) {
               if (Integer.valueOf(t).equals(this.team.get(id))) {
                  count++;
               }
            }
            boolean any = this.team.containsValue(t);
            if (!any) {
               continue;
            }
            String status = this.bedAlive[t] ? "§a✔" : (count > 0 ? "§e" + count : "§c✘");
            l.add(TEAM_CHAT[t] + TEAM_NAME[t] + " §f" + status);
         }
         l.add("   ");
         int left = 20 * 60 - this.ticks;
         if (left > 0) {
            l.add("§fYatak yok olma: §e" + left / 60 + ":" + String.format("%02d", left % 60));
         }
      }

      @Override
      boolean canPlace(Player p, Block b) {
         // jenerator ve dogma noktalarinin hemen ustune blok koyma
         for (int t = 0; t < 4; t++) {
            if (this.spawn[t].getBlock().equals(b) || this.spawn[t].clone().add(0, 1, 0).getBlock().equals(b)) {
               return false;
            }
         }
         return b.getY() <= BASE + 25;
      }

      @Override
      boolean canBreak(Player p, Block b) {
         if (b.getType() == Material.BED_BLOCK) {
            for (int t = 0; t < 4; t++) {
               if (b.equals(this.bed[t][0]) || b.equals(this.bed[t][1])) {
                  if (Integer.valueOf(t).equals(this.team.get(p.getUniqueId()))) {
                     p.sendMessage("§cKendi yatağını kıramazsın!");
                     return false;
                  }
                  if (this.bedAlive[t]) {
                     this.destroyBed(t, p);
                  }
                  return false;
               }
            }
            return false;
         }
         if (!this.placed.contains(key(b))) {
            p.sendMessage("§cSadece oyuncuların koyduğu blokları kırabilirsin.");
            return false;
         }
         this.placed.remove(key(b));
         return true;
      }

      void destroyBed(int t, Player by) {
         this.bedAlive[t] = false;
         this.bed[t][0].setTypeIdAndData(0, (byte)0, false);
         this.bed[t][1].setTypeIdAndData(0, (byte)0, false);
         this.message("");
         this.message("§f§lYATAK KIRILDI! " + TEAM_CHAT[t] + "§l" + TEAM_NAME[t] + " §7takımın yatağı " + (by == null ? "yok oldu" : this.color(by.getUniqueId()) + by.getName() + " §7tarafından kırıldı") + "!");
         this.message("");
         for (UUID id : this.players) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) {
               continue;
            }
            if (Integer.valueOf(t).equals(this.team.get(id))) {
               p.sendTitle("§c§lYATAĞIN KIRILDI!", "§7Artık yeniden doğamazsın");
               p.playSound(p.getLocation(), Sound.WITHER_DEATH, 1.0F, 1.0F);
            } else {
               p.playSound(p.getLocation(), Sound.ENDERDRAGON_GROWL, 0.6F, 1.5F);
            }
         }
         if (by != null) {
            this.kills.merge(by.getUniqueId(), 0, Integer::sum);
         }
      }

      @Override
      void died(Player p, UUID killer, boolean voidDeath) {
         UUID id = p.getUniqueId();
         if (!this.alive.contains(id) || this.respawnAt.containsKey(id)) {
            return;
         }
         int t = this.team.get(id);
         boolean fin = !this.bedAlive[t];
         // kaynaklari katile ver
         Player k = killer == null ? null : Bukkit.getPlayer(killer);
         if (k != null) {
            for (ItemStack it : p.getInventory().getContents()) {
               if (it != null && (it.getType() == Material.IRON_INGOT || it.getType() == Material.GOLD_INGOT || it.getType() == Material.DIAMOND || it.getType() == Material.EMERALD)) {
                  k.getInventory().addItem(it.clone());
               }
            }
         }
         // aleti bir kademe dusur
         int pick = this.pickaxe.getOrDefault(id, 0);
         if (pick > 1) {
            this.pickaxe.put(id, pick - 1);
         }
         this.credit(p, killer, fin);
         this.arcade.plugin.clean(p);
         if (fin) {
            this.alive.remove(id);
            this.spectate(p);
            p.sendTitle("§c§lELENDİN", "§7Takımını izleyebilirsin");
            this.checkWin();
         } else {
            this.spectate(p);
            this.respawnAt.put(id, this.ticks + 5);
         }
      }

      @Override
      void eliminated(UUID id) {
         this.respawnAt.remove(id);
      }

      // ------------------------------------------------ magaza

      static final class Offer {
         final ItemStack item;
         final Material cost;
         final int price;
         final String kind;

         Offer(ItemStack item, Material cost, int price, String kind) {
            this.item = item;
            this.cost = cost;
            this.price = price;
            this.kind = kind;
         }
      }

      final Map<Integer, Offer> offers = new LinkedHashMap<Integer, Offer>();

      void offers(int t) {
         this.offers.clear();
         Material I = Material.IRON_INGOT;
         Material G = Material.GOLD_INGOT;
         Material E = Material.EMERALD;
         this.offers.put(10, new Offer(new ItemStack(Material.WOOL, 16, TEAM_DATA[t]), I, 4, null));
         this.offers.put(11, new Offer(new ItemStack(Material.STAINED_CLAY, 16, TEAM_DATA[t]), I, 12, null));
         this.offers.put(12, new Offer(new ItemStack(Material.ENDER_STONE, 12), I, 24, null));
         this.offers.put(13, new Offer(new ItemStack(Material.WOOD, 16), G, 4, null));
         this.offers.put(14, new Offer(new ItemStack(Material.OBSIDIAN, 4), E, 4, null));
         this.offers.put(15, new Offer(new ItemStack(Material.LADDER, 8), I, 4, null));
         this.offers.put(16, new Offer(new ItemStack(Material.STAINED_GLASS, 4, TEAM_DATA[t]), I, 12, null));
         this.offers.put(19, new Offer(new ItemStack(Material.STONE_SWORD), I, 10, "sword"));
         this.offers.put(20, new Offer(new ItemStack(Material.IRON_SWORD), G, 7, "sword"));
         this.offers.put(21, new Offer(new ItemStack(Material.DIAMOND_SWORD), E, 4, "sword"));
         ItemStack kb = new ItemStack(Material.STICK);
         kb.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
         this.offers.put(22, new Offer(kb, G, 5, null));
         this.offers.put(23, new Offer(new ItemStack(Material.BOW), G, 12, null));
         ItemStack pbow = new ItemStack(Material.BOW);
         pbow.addEnchantment(Enchantment.ARROW_DAMAGE, 1);
         this.offers.put(24, new Offer(pbow, G, 24, null));
         this.offers.put(25, new Offer(new ItemStack(Material.ARROW, 8), G, 2, null));
         this.offers.put(28, new Offer(item(Material.CHAINMAIL_BOOTS, 1, 0, "§fZincir zırh §7(kalıcı)"), I, 40, "armor1"));
         this.offers.put(29, new Offer(item(Material.IRON_BOOTS, 1, 0, "§fDemir zırh §7(kalıcı)"), G, 12, "armor2"));
         this.offers.put(30, new Offer(item(Material.DIAMOND_BOOTS, 1, 0, "§bElmas zırh §7(kalıcı)"), E, 6, "armor3"));
         this.offers.put(31, new Offer(item(Material.SHEARS, 1, 0, "§fMakas §7(kalıcı)"), I, 20, "shears"));
         this.offers.put(32, new Offer(item(Material.WOOD_PICKAXE, 1, 0, "§fKazma §7(yükselt)"), I, 10, "pick"));
         this.offers.put(33, new Offer(new ItemStack(Material.WOOD_AXE), I, 10, null));
         this.offers.put(34, new Offer(new ItemStack(Material.GOLDEN_APPLE), G, 3, null));
         this.offers.put(37, new Offer(new ItemStack(Material.TNT), G, 4, null));
         this.offers.put(38, new Offer(item(Material.FIREBALL, 1, 0, "§6Ateş Topu §7(sağ tık)"), I, 40, null));
         this.offers.put(39, new Offer(new ItemStack(Material.ENDER_PEARL), E, 4, null));
         this.offers.put(40, new Offer(item(Material.POTION, 1, 8194, null), E, 1, null));
         this.offers.put(41, new Offer(item(Material.POTION, 1, 8203, null), E, 1, null));
         this.offers.put(42, new Offer(new ItemStack(Material.SNOW_BALL, 8), I, 8, null));
         this.offers.put(43, new Offer(new ItemStack(Material.COOKED_BEEF, 4), I, 4, null));
      }

      static String costName(Material m) {
         return m == Material.IRON_INGOT ? "§fDemir" : (m == Material.GOLD_INGOT ? "§6Altın" : (m == Material.DIAMOND ? "§bElmas" : "§aZümrüt"));
      }

      void openShop(Player p) {
         int t = this.team.get(p.getUniqueId());
         this.offers(t);
         Menu holder = new Menu("shop", this);
         Inventory inv = Bukkit.createInventory(holder, 54, "§8Bed Wars Mağazası");
         holder.inventory = inv;
         ItemStack pane = item(Material.STAINED_GLASS_PANE, 1, 15, " ");
         for (int i = 0; i < 54; i++) {
            inv.setItem(i, pane);
         }
         for (Map.Entry<Integer, Offer> en : this.offers.entrySet()) {
            Offer o = en.getValue();
            ItemStack show = o.item.clone();
            ItemMeta meta = show.getItemMeta();
            List<String> lore = new ArrayList<String>();
            lore.add("§7Fiyat: " + o.price + " " + costName(o.cost));
            if ("pick".equals(o.kind)) {
               int lvl = this.pickaxe.getOrDefault(p.getUniqueId(), 0);
               lore.add("§7Seviye: §f" + lvl + "/3");
            }
            lore.add("");
            lore.add(count(p, o.cost) >= o.price ? "§a▶ Tıkla: satın al" : "§cYeterli kaynağın yok");
            meta.setLore(lore);
            show.setItemMeta(meta);
            inv.setItem(en.getKey(), show);
         }
         inv.setItem(4, item(Material.EMERALD, "§a§lMAĞAZA", "§7Demir/altın: adandaki jeneratör", "§bElmas: §7çapraz adalar • §aZümrüt: §7orta ada"));
         p.openInventory(inv);
      }

      static int count(Player p, Material m) {
         int n = 0;
         for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() == m) {
               n += it.getAmount();
            }
         }
         return n;
      }

      static void take(Player p, Material m, int amount) {
         PlayerInventory inv = p.getInventory();
         for (int i = 0; i < inv.getSize() && amount > 0; i++) {
            ItemStack it = inv.getItem(i);
            if (it != null && it.getType() == m) {
               int use = Math.min(amount, it.getAmount());
               amount -= use;
               if (use >= it.getAmount()) {
                  inv.setItem(i, null);
               } else {
                  it.setAmount(it.getAmount() - use);
               }
            }
         }
      }

      void shopClick(Player p, int slot) {
         Offer o = this.offers.get(slot);
         if (o == null) {
            return;
         }
         UUID id = p.getUniqueId();
         if (count(p, o.cost) < o.price) {
            p.playSound(p.getLocation(), Sound.VILLAGER_NO, 1.0F, 1.0F);
            return;
         }
         if (o.kind != null && o.kind.startsWith("armor")) {
            int lvl = o.kind.charAt(5) - '0';
            if (this.armor.getOrDefault(id, 0) >= lvl) {
               p.sendMessage("§cBu zırha zaten sahipsin.");
               return;
            }
            this.armor.put(id, lvl);
         } else if ("shears".equals(o.kind)) {
            if (this.shears.getOrDefault(id, false)) {
               p.sendMessage("§cMakasın zaten var.");
               return;
            }
            this.shears.put(id, true);
         } else if ("pick".equals(o.kind)) {
            int lvl = this.pickaxe.getOrDefault(id, 0);
            if (lvl >= 3) {
               p.sendMessage("§cKazman zaten en üst seviyede.");
               return;
            }
            this.pickaxe.put(id, lvl + 1);
         }
         take(p, o.cost, o.price);
         p.playSound(p.getLocation(), Sound.NOTE_PLING, 1.0F, 1.5F);
         if (o.kind == null) {
            ItemStack give = o.item.clone();
            p.getInventory().addItem(give);
         } else if ("sword".equals(o.kind)) {
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
               ItemStack it = inv.getItem(i);
               if (it != null && it.getType() == Material.WOOD_SWORD) {
                  inv.setItem(i, null);
               }
            }
            inv.addItem(unbreakable(o.item.clone()));
         } else {
            // kalici esyalar: kiti yeniden kur, kaynaklari ve bloklari koru
            PlayerInventory inv = p.getInventory();
            for (int i = 0; i < inv.getSize(); i++) {
               ItemStack it = inv.getItem(i);
               if (it != null && (it.getType().name().endsWith("_PICKAXE") || it.getType() == Material.SHEARS)) {
                  inv.setItem(i, null);
               }
            }
            int pick = this.pickaxe.getOrDefault(id, 0);
            if (pick > 0) {
               inv.addItem(unbreakable(new ItemStack(pick == 1 ? Material.WOOD_PICKAXE : (pick == 2 ? Material.IRON_PICKAXE : Material.DIAMOND_PICKAXE))));
            }
            if (this.shears.getOrDefault(id, false)) {
               inv.addItem(unbreakable(new ItemStack(Material.SHEARS)));
            }
            int a = this.armor.getOrDefault(id, 0);
            if (a > 0) {
               Material[] legs = {null, Material.CHAINMAIL_LEGGINGS, Material.IRON_LEGGINGS, Material.DIAMOND_LEGGINGS};
               Material[] boots = {null, Material.CHAINMAIL_BOOTS, Material.IRON_BOOTS, Material.DIAMOND_BOOTS};
               inv.setLeggings(unbreakable(new ItemStack(legs[a])));
               inv.setBoots(unbreakable(new ItemStack(boots[a])));
            }
         }
         this.openShop(p);
      }
   }

   // ================================================================ SKY WARS

   static final class SkyWars extends Game {
      final List<Location> cages = new ArrayList<Location>();
      final List<Block> chests = new ArrayList<Block>();
      final List<Block> midChests = new ArrayList<Block>();
      boolean refilled;

      SkyWars(Arcade a, Mode m, int slot) {
         super(a, m, slot);
      }

      @Override
      void build() {
         int n = this.mode.teams;
         double r = n > 4 ? 34.0 : 30.0;
         for (int i = 0; i < n; i++) {
            double ang = Math.PI * 2.0 * i / n;
            int ix = (int)Math.round(Math.cos(ang) * r);
            int iz = (int)Math.round(Math.sin(ang) * r);
            // ada: cimen ust, toprak/tas alt (koni)
            for (int x = -3; x <= 3; x++) {
               for (int z = -3; z <= 3; z++) {
                  double d = Math.sqrt(x * x + z * z);
                  if (d > 3.4) {
                     continue;
                  }
                  this.set(ix + x, BASE, iz + z, Material.GRASS, 0);
                  int depth = (int)(4 - d);
                  for (int y = 1; y <= depth; y++) {
                     this.set(ix + x, BASE - y, iz + z, y == 1 ? Material.DIRT : Material.STONE, 0);
                  }
               }
            }
            // agac
            int tx = ix + (ix > 0 ? 2 : -2);
            int tz = iz + (iz > 0 ? 2 : -2);
            for (int y = 1; y <= 4; y++) {
               this.set(tx, BASE + y, tz, Material.LOG, 0);
            }
            for (int x = -1; x <= 1; x++) {
               for (int z = -1; z <= 1; z++) {
                  for (int y = 4; y <= 5; y++) {
                     if (x != 0 || z != 0 || y == 5) {
                        this.set(tx + x, BASE + y, tz + z, Material.LEAVES, 0);
                     }
                  }
               }
            }
            // sandiklar
            int[][] spots = {{-2, 0}, {0, -2}};
            for (int[] s : spots) {
               int bx = ix + (ix > 0 ? -s[0] : s[0]);
               int bz = iz + (iz > 0 ? -s[1] : s[1]);
               this.set(bx, BASE + 1, bz, Material.CHEST, 0);
               this.chests.add(this.world.getBlockAt(this.cx + bx, BASE + 1, bz));
            }
            // kafes (havada)
            Location c = this.at(ix + 0.5, BASE + 4, iz + 0.5);
            c.setYaw((float)Math.toDegrees(Math.atan2(ix, -iz)));
            this.cages.add(c);
            this.cage(ix, iz, true);
         }
         // orta ada
         for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
               double d = Math.sqrt(x * x + z * z);
               if (d > 6.4) {
                  continue;
               }
               this.set(x, BASE, z, Material.GRASS, 0);
               int depth = (int)(6 - d);
               for (int y = 1; y <= depth; y++) {
                  this.set(x, BASE - y, z, y == 1 ? Material.DIRT : Material.STONE, 0);
               }
            }
         }
         int[][] mid = {{2, 2}, {-2, -2}, {2, -2}, {-2, 2}};
         for (int[] m : mid) {
            this.set(m[0], BASE + 1, m[1], Material.CHEST, 0);
            this.midChests.add(this.world.getBlockAt(this.cx + m[0], BASE + 1, m[1]));
         }
         this.set(0, BASE + 1, 0, Material.ENCHANTMENT_TABLE, 0);
         // bekleme kutusu
         for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
               this.set(x, BASE + 30, z, Material.STAINED_GLASS, (x + z & 1) == 0 ? 0 : 4);
               if (Math.abs(x) == 5 || Math.abs(z) == 5) {
                  for (int y = 1; y <= 3; y++) {
                     this.set(x, BASE + 30 + y, z, Material.GLASS, 0);
                  }
               }
            }
         }
      }

      void cage(int ix, int iz, boolean on) {
         for (int x = -1; x <= 1; x++) {
            for (int z = -1; z <= 1; z++) {
               for (int y = 3; y <= 7; y++) {
                  boolean wall = Math.abs(x) == 1 || Math.abs(z) == 1 || y == 3 || y == 7;
                  if (!wall) {
                     continue;
                  }
                  if (on) {
                     this.set(ix + x, BASE + y, iz + z, Material.GLASS, 0);
                  } else {
                     this.world.getBlockAt(this.cx + ix + x, BASE + y, iz + z).setTypeIdAndData(0, (byte)0, false);
                  }
               }
            }
         }
      }

      @Override
      void started() {
         for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
               for (int y = 0; y <= 3; y++) {
                  this.world.getBlockAt(this.cx + x, BASE + 30 + y, z).setTypeIdAndData(0, (byte)0, false);
               }
            }
         }
         this.fill(false);
         for (UUID id : this.alive) {
            Player p = Bukkit.getPlayer(id);
            if (p == null) {
               continue;
            }
            this.reset(p);
            p.teleport(this.cages.get(this.team.get(id)));
         }
         this.graceUntil = 6;
         this.title("§e§lSKY WARS", "§75 saniye sonra kafesler açılıyor!");
         this.message("§e§lSKY WARS §8• §7Sandıkları yağmala, son kalan takım kazanır. §f5 §7sn sonra kafesler açılır.");
      }

      void fill(boolean refill) {
         Random rnd = this.arcade.random;
         for (Block b : this.chests) {
            this.loot(b, rnd, false, refill);
         }
         for (Block b : this.midChests) {
            this.loot(b, rnd, true, refill);
         }
      }

      void loot(Block b, Random rnd, boolean mid, boolean refill) {
         BlockState st = b.getState();
         if (!(st instanceof Chest)) {
            return;
         }
         Inventory inv = ((Chest)st).getBlockInventory();
         if (!refill) {
            inv.clear();
         }
         List<ItemStack> items = new ArrayList<ItemStack>();
         // her sandikta: bir silah, bir zirh, bloklar, yiyecek, rastgele
         Material[] swords = mid ? new Material[]{Material.IRON_SWORD, Material.DIAMOND_SWORD} : new Material[]{Material.STONE_SWORD, Material.IRON_SWORD, Material.WOOD_SWORD};
         items.add(new ItemStack(swords[rnd.nextInt(swords.length)]));
         Material[][] armors = mid
            ? new Material[][]{{Material.DIAMOND_HELMET, Material.DIAMOND_CHESTPLATE, Material.IRON_LEGGINGS, Material.DIAMOND_BOOTS}}
            : new Material[][]{{Material.IRON_HELMET, Material.CHAINMAIL_CHESTPLATE, Material.IRON_LEGGINGS, Material.GOLD_BOOTS}, {Material.LEATHER_HELMET, Material.IRON_CHESTPLATE, Material.CHAINMAIL_LEGGINGS, Material.IRON_BOOTS}};
         Material[] set = armors[rnd.nextInt(armors.length)];
         items.add(new ItemStack(set[rnd.nextInt(4)]));
         items.add(new ItemStack(set[rnd.nextInt(4)]));
         items.add(new ItemStack(rnd.nextBoolean() ? Material.WOOD : Material.COBBLESTONE, 16 + rnd.nextInt(17)));
         items.add(new ItemStack(Material.COOKED_BEEF, 2 + rnd.nextInt(4)));
         Object[][] extras = {
            {Material.BOW, 1}, {Material.ARROW, 8}, {Material.SNOW_BALL, 8}, {Material.EGG, 8}, {Material.GOLDEN_APPLE, 1},
            {Material.ENDER_PEARL, 1}, {Material.WATER_BUCKET, 1}, {Material.FLINT_AND_STEEL, 1}, {Material.IRON_AXE, 1},
            {Material.STONE_PICKAXE, 1}, {Material.FISHING_ROD, 1}, {Material.TNT, 2}, {Material.EXP_BOTTLE, 8}
         };
         for (int i = 0; i < (mid ? 4 : 3); i++) {
            Object[] e = extras[rnd.nextInt(extras.length)];
            items.add(new ItemStack((Material)e[0], (Integer)e[1]));
         }
         if (mid) {
            ItemStack sharp = new ItemStack(Material.DIAMOND_SWORD);
            sharp.addEnchantment(Enchantment.DAMAGE_ALL, 1);
            if (rnd.nextInt(3) == 0) {
               items.add(sharp);
            }
            ItemStack pow = new ItemStack(Material.BOW);
            pow.addEnchantment(Enchantment.ARROW_DAMAGE, 2);
            if (rnd.nextInt(3) == 0) {
               items.add(pow);
            }
            items.add(new ItemStack(Material.ENDER_PEARL, 1 + rnd.nextInt(2)));
         }
         if (refill) {
            items = items.subList(0, Math.min(items.size(), 4));
         }
         for (ItemStack it : items) {
            for (int tries = 0; tries < 10; tries++) {
               int s = rnd.nextInt(inv.getSize());
               if (inv.getItem(s) == null) {
                  inv.setItem(s, it);
                  break;
               }
            }
         }
      }

      @Override
      void running() {
         if (this.ticks == 5) {
            for (int i = 0; i < this.mode.teams; i++) {
               Location c = this.cages.get(i);
               this.cage(c.getBlockX() - this.cx, c.getBlockZ(), false);
            }
            this.title("§a§lBAŞLA!", "§7Sandıkları yağmala");
            this.sound(Sound.ENDERDRAGON_GROWL, 1.4F);
         } else if (this.ticks < 5) {
            this.title("§e" + (5 - this.ticks), "");
            this.sound(Sound.NOTE_PLING, 1.0F);
         }
         if (this.ticks == 5 * 60 && !this.refilled) {
            this.refilled = true;
            this.fill(true);
            this.message("§6§lSANDIKLAR YENİLENDİ!");
            this.sound(Sound.CHEST_OPEN, 1.0F);
         }
         if (this.ticks == 12 * 60) {
            this.message("§c§lSüre doldu: ölüm kalım! §7Herkese Wither etkisi.");
         }
         if (this.ticks >= 12 * 60) {
            for (UUID id : this.alive) {
               Player p = Bukkit.getPlayer(id);
               if (p != null) {
                  p.addPotionEffect(new PotionEffect(PotionEffectType.WITHER, 60, 1), true);
               }
            }
         }
      }

      @Override
      void gameLines(List<String> l) {
         l.add("§fKalan oyuncu: §a" + this.alive.size());
         l.add("§fKalan takım: §a" + this.aliveTeams().size());
         if (!this.refilled) {
            int left = 5 * 60 - this.ticks;
            l.add("§fYenileme: §e" + left / 60 + ":" + String.format("%02d", Math.max(0, left % 60)));
         }
      }

      @Override
      boolean canPlace(Player p, Block b) {
         return this.ticks > 5 && b.getY() <= BASE + 25;
      }

      @Override
      boolean canBreak(Player p, Block b) {
         if (this.ticks <= 5) {
            return false;
         }
         this.track(b);
         return true;
      }

      @Override
      void died(Player p, UUID killer, boolean voidDeath) {
         UUID id = p.getUniqueId();
         if (!this.alive.contains(id)) {
            return;
         }
         Location at = p.getLocation();
         if (!voidDeath) {
            for (ItemStack it : p.getInventory().getContents()) {
               if (it != null && it.getType() != Material.AIR) {
                  this.world.dropItemNaturally(at, it);
               }
            }
            for (ItemStack it : p.getInventory().getArmorContents()) {
               if (it != null && it.getType() != Material.AIR) {
                  this.world.dropItemNaturally(at, it);
               }
            }
         }
         this.credit(p, killer, true);
         this.alive.remove(id);
         this.arcade.plugin.clean(p);
         this.spectate(p);
         p.sendTitle("§c§lELENDİN", "§7Oyunu izleyebilirsin");
         this.checkWin();
      }
   }
}
