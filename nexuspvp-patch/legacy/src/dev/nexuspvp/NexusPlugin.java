package dev.nexuspvp;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.RemoteConsoleCommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.Event.Result;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockBurnEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockFromToEvent;
import org.bukkit.event.block.BlockIgniteEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.EntityRegainHealthEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.PotionSplashEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityRegainHealthEvent.RegainReason;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerBucketEmptyEvent;
import org.bukkit.event.player.PlayerBucketFillEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerPickupItemEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.scoreboard.DisplaySlot;
import org.bukkit.scoreboard.Objective;
import org.bukkit.scoreboard.Score;
import org.bukkit.scoreboard.Scoreboard;
import org.bukkit.scoreboard.Team;
import org.bukkit.util.Vector;

public final class NexusPlugin extends JavaPlugin implements Listener, CommandExecutor, TabCompleter {
   private WorldFactory worlds;
   private KitRegistry kits;
   private ProfileStore profiles;
   private PlayerPreferences preferences;
   private MatchManager matches;
   private DuelGames games;
   private FfaManager ffa;
   private TournamentManager tournaments;
   private KitEditor editor;
   private PlayerMenus menus;
   private LobbyNpcs npcs;
   private PartyManager parties;
   Arcade arcade;
   private BotDuels bots;
   private CombatFx fx;
   private ParkourDuels parkour;
   private RadioManager radio;
   private TierTests tiers;
   private LobbyBoard lobbyBoard;
   private LobbyHolograms holograms;
   private World world;
   private boolean ready;
   private boolean modern;
   private String brand;
   private final Set<UUID> practicePlayers = new HashSet<>();
   private final Set<UUID> internalTeleports = new HashSet<>();
   private final Map<UUID, Long> lastChat = new ConcurrentHashMap<>();
   private final Map<UUID, Long> lastItemUse = new HashMap<>();
   private final Map<UUID, Scoreboard> playerBoards = new HashMap<>();
   private final Map<UUID, List<String>> boardLines = new HashMap<>();
   private final Map<UUID, Scoreboard> plainBoards = new HashMap<>();
   private static final Set<String> COMMANDS = new LinkedHashSet<>(
      Arrays.asList(
         "pvp",
         "queue",
         "leave",
         "duel",
         "accept",
         "decline",
         "spectate",
         "stats",
         "top",
         "hub",
         "practice",
         "rematch",
         "ffa",
         "tournament",
         "kit",
         "settings",
         "ranks",
         "nexusadmin",
         "party",
         "partychat",
         "partyannounce",
         "bot",
         "ping",
         "radyo",
         "tiertest",
         "tierlist"
      )
   );
   private static final Set<String> COMBAT_COMMANDS = new HashSet<>(
      Arrays.asList("leave", "ayril", "hub", "lobby", "lobi", "spawn", "practice", "antrenman", "stats", "istatistik")
   );
   private static Method pingMethod;
   private static Method handleMethod;
   private static Field pingField;
   private static boolean pingLooked;
   private static final Set<String> TOTEM_KITS = new HashSet<>(Arrays.asList("crystal"));
   private final Map<String, Integer> kitTotems = new HashMap<>();
   private final Map<UUID, long[]> launches = new HashMap<>();

   public void onEnable() {
      try {
         this.getServer().getMessenger().registerOutgoingPluginChannel(this, "BungeeCord");
         this.getServer().getMessenger().registerOutgoingPluginChannel(this, "pisan:menus");
         this.getServer().getMessenger().registerIncomingPluginChannel(this, "pisan:menus", (channel, player, data) -> {
            try {
               DataInputStream in = new DataInputStream(new ByteArrayInputStream(data));
               if (!"open".equals(in.readUTF())) {
                  return;
               }

               String action = in.readUTF();
               Bukkit.getScheduler().runTask(this, () -> {
                  if (this.ready && player.isOnline()) {
                     this.openModeMenu(player, action);
                  }
               });
            } catch (IOException var6x) {
            }
         });
         this.saveDefaultConfig();
         String mode = this.getConfig().getString("mode", "legacy");
         if (!"legacy".equals(mode) && !"modern".equals(mode)) {
            throw new IllegalArgumentException("mode must be legacy or modern");
         }

         this.modern = "modern".equals(mode);
         String configuredBrand = this.getConfig().getString("brand", "Pisan PvP");
         if ("NexusPvP".equals(configuredBrand)) {
            configuredBrand = "Pisan PvP";
            this.getConfig().set("brand", configuredBrand);
            this.saveConfig();
         }

         this.brand = ChatColor.translateAlternateColorCodes('&', configuredBrand);
         this.profiles = new ProfileStore(this);
         this.preferences = new PlayerPreferences(this);
         this.kits = new KitRegistry(this, this.modern);
         this.kits.setPreferences(this.preferences);

         for (String kit : this.kits.ids()) {
            this.kits.preview(kit);
            this.kits.previewArmor(kit);
         }

         this.getLogger().info("KIT VALIDATION READY: " + this.kits.ids().size() + " kits");
         this.worlds = new WorldFactory(this, this.modern);
         this.world = this.worlds.prepare();
         this.matches = new MatchManager(this, this.kits, this.worlds, this.profiles);
         this.games = new DuelGames(this, this.kits, this.worlds, this.matches);
         this.matches.setGames(this.games);
         this.ffa = new FfaManager(this, this.kits, this.worlds, this.profiles);
         this.ffa.startCrystalResets(this.getConfig().getInt("crystal-ffa-reset-minutes", 30));
         this.tournaments = new TournamentManager(
            this,
            this.kits,
            this.matches,
            id -> this.ffa.contains(id)
                  || this.editor != null && this.editor.isEditing(id)
                  || this.parties != null && this.parties.battles.contains(id)
                  || this.bots != null && this.bots.contains(id)
                  || this.arcadeBusy(id)
         );
         this.editor = new KitEditor(
            this,
            this.kits,
            this.preferences,
            id -> this.matches.available(id)
                  && !this.ffa.contains(id)
                  && !this.tournaments.contains(id)
                  && (this.parties == null || !this.parties.battles.contains(id))
                  && (this.bots == null || !this.bots.contains(id))
                  && !this.arcadeBusy(id)
         );
         this.matches
            .setActivityGuard(
               id -> this.games.isValidating()
                     || this.ffa.contains(id)
                     || this.tournaments.contains(id)
                     || this.editor.isEditing(id)
                     || this.parties != null && (this.parties.battles.contains(id) || this.parties.queued(id))
                     || this.bots != null && this.bots.contains(id)
                     || this.arcadeBusy(id)
            );
         this.matches.setInviteGuard(this.preferences::duelRequests);
         this.matches.setSpectateGuard(this.preferences::spectators);
         this.ffa
            .setEntryGuard(
               id -> !this.games.isValidating()
                     && this.matches.available(id)
                     && !this.tournaments.contains(id)
                     && !this.editor.isEditing(id)
                     && (this.parties == null || !this.parties.battles.contains(id))
                     && (this.bots == null || !this.bots.contains(id))
                     && !this.arcadeBusy(id)
            );
         this.menus = new PlayerMenus(this, this.kits, this.profiles, this.matches, this.ffa, this.tournaments, this.editor);
         this.parties = new PartyManager(this, this.kits, this.worlds, this.matches, this.games.fireballs);
         BotDuels.removeLeftovers();
         this.bots = new BotDuels(this, this.kits, this.worlds, this.matches, this.modern);
         this.getServer().getPluginManager().registerEvents(this, this);
         this.getServer().getPluginManager().registerEvents(this.bots, this);
         MlgDuels mlg = new MlgDuels(this, this.worlds, this.matches);
         this.matches.setMlg(mlg);
         this.getServer().getPluginManager().registerEvents(mlg, this);
         this.parkour = new ParkourDuels(this, this.worlds, this.matches);
         this.matches.setParkour(this.parkour);
         this.getServer().getPluginManager().registerEvents(this.parkour, this);
         StrikeDuels strike = new StrikeDuels(this, this.worlds, this.matches);
         this.matches.setStrike(strike);
         this.getServer().getPluginManager().registerEvents(strike, this);
         this.radio = new RadioManager(this, this.modern);
         this.tiers = new TierTests(this, this.bots, this.kits, this.matches);
         this.menus.setTiers(this.tiers);
         this.lobbyBoard = new LobbyBoard(this.profiles, this.kits, this.tiers, this.kits.menuIds());
         this.lobbyBoard.rotate();
         this.holograms = new LobbyHolograms(this.lobbyBoard, this.worlds);
         this.holograms.update();
         Bukkit.getScheduler().runTaskTimer(this, () -> {
            this.lobbyBoard.rotate();
            this.holograms.update();
         }, 100L, 100L);
         this.fx = new CombatFx(this);
         this.getServer().getPluginManager().registerEvents(this.fx, this);
         this.menus.setBots(this.bots);
         this.npcs = new LobbyNpcs(this, this.worlds, this::enterMode);
         this.npcs.spawn();
         this.arcade = new Arcade(this);
         this.arcade.enable();
         new TeamQueues(this).enable();

         for (String command : COMMANDS) {
            this.getCommand(command).setExecutor(this);
            this.getCommand(command).setTabCompleter(this);
         }

         this.ready = true;

         for (Player p : Bukkit.getOnlinePlayers()) {
            this.profiles.remember(p);
            this.toLobby(p);
         }

         Bukkit.getScheduler().runTaskTimer(this, this::landings, 5L, 5L);
         Bukkit.getScheduler().runTaskTimer(this, () -> {
            for (Player px : Bukkit.getOnlinePlayers()) {
               if (this.inArcade(px)) {
                  continue;
               }

               this.board(px);
               this.healthTags(px);
               this.totemTags(px);
               this.swordHunger(px);
            }
         }, 1L, 1L);
         Bukkit.getScheduler().runTaskTimer(this, () -> {
            this.profiles.save();
            this.preferences.save();
            this.worlds.saveCrystalChanges();
         }, 1200L, 1200L);
         Bukkit.getScheduler()
            .runTaskTimer(this, () -> this.worlds.cleanupGroundItems(at -> this.games.allowsGroundItems(at) || this.parties.battles.ground(at)), 200L, 200L);
         this.getLogger().info("PISAN READY • " + mode + " • " + this.worlds.arenaCount() + " duel arenas • FFA + tournaments + kit editor + parties");
      } catch (Throwable var7) {
         this.getLogger().log(Level.SEVERE, "Pisan PvP başlatılamadı. Korumasız oyun sunucusu kapatılıyor.", var7);
         this.getServer().shutdown();
      }
   }

   public void onDisable() {
      this.ready = false;
      if (this.arcade != null) {
         this.arcade.shutdown();
      }

      if (this.radio != null) {
         this.radio.shutdown();
      }

      if (this.tiers != null) {
         this.tiers.shutdown();
      }

      if (this.holograms != null) {
         this.holograms.remove();
      }

      if (this.bots != null) {
         this.bots.shutdown();
      }

      if (this.parkour != null) {
         this.parkour.shutdown();
      }

      if (this.parties != null) {
         this.parties.shutdown();
      }

      if (this.games != null && this.games.fireballs != null) {
         this.games.fireballs.shutdown();
      }

      if (this.tournaments != null) {
         this.tournaments.shutdown();
      }

      if (this.ffa != null) {
         this.ffa.shutdown();
      }

      if (this.editor != null) {
         this.editor.shutdown();
      }

      if (this.npcs != null) {
         this.npcs.shutdown();
      }

      if (this.matches != null) {
         this.matches.shutdown();
      }

      if (this.profiles != null) {
         this.profiles.save();
      }

      if (this.preferences != null) {
         this.preferences.save();
      }

      if (this.worlds != null) {
         this.worlds.saveCrystalChanges();
      }

      this.practicePlayers.clear();
      this.playerBoards.clear();
      this.boardLines.clear();
   }

   void tell(CommandSender sender, String message) {
      sender.sendMessage("§b" + this.brand + " §8» §7" + message);
   }

   void clean(Player p) {
      p.closeInventory();
      p.setGameMode(GameMode.SURVIVAL);
      p.setAllowFlight(false);
      p.setFlying(false);
      p.getInventory().clear();
      p.getInventory().setArmorContents(new ItemStack[4]);
      if (this.modern) {
         try {
            p.getInventory().getClass().getMethod("setItemInOffHand", ItemStack.class).invoke(p.getInventory(), new ItemStack(Material.AIR));
         } catch (ReflectiveOperationException var4) {
            throw new IllegalStateException("Yan el temizlenemedi", var4);
         }
      }

      for (PotionEffect effect : p.getActivePotionEffects()) {
         p.removePotionEffect(effect.getType());
      }

      p.setMaximumNoDamageTicks(20);
      p.setFireTicks(0);
      p.setFallDistance(0.0F);
      p.setNoDamageTicks(0);
      p.setFoodLevel(20);
      p.setSaturation(20.0F);
      p.setExhaustion(0.0F);
      p.setLevel(0);
      p.setExp(0.0F);
      p.setHealth(p.getMaxHealth());
      p.setWalkSpeed(0.2F);
      p.setItemOnCursor(new ItemStack(Material.AIR));
      if (p.isInsideVehicle()) {
         p.leaveVehicle();
      }
   }

   void teleport(Player p, Location location) {
      this.internalTeleports.add(p.getUniqueId());

      try {
         if (!p.teleport(location)) {
            throw new IllegalStateException("Oyuncu ışınlanamadı: " + p.getName());
         }
      } finally {
         this.internalTeleports.remove(p.getUniqueId());
      }
   }

   boolean inArcade(Entity e) {
      return this.arcade != null && e != null && this.arcade.owns(e.getWorld());
   }

   boolean inArcade(Location l) {
      return this.arcade != null && l != null && this.arcade.owns(l.getWorld());
   }

   boolean arcadeBusy(UUID id) {
      return this.arcade != null && this.arcade.busy(id);
   }

   KitRegistry kitRegistry() {
      return this.kits;
   }

   void toLobby(Player p) {
      this.practicePlayers.remove(p.getUniqueId());
      if (p.isOnline() && !p.isDead()) {
         this.clean(p);
         p.setGameMode(GameMode.ADVENTURE);
         this.teleport(p, this.worlds.lobby());
         this.hotbar(p, false);
      }
   }

   void toPractice(Player p) {
      this.practicePlayers.add(p.getUniqueId());
      if (p.isOnline() && !p.isDead()) {
         this.clean(p);
         p.setGameMode(GameMode.ADVENTURE);
         this.teleport(p, this.worlds.practiceLobby());
         this.hotbar(p, true);
      }
   }

   private void hotbar(Player p, boolean practice) {
      if (practice) {
         p.getInventory().setItem(0, PlayerMenus.item(Material.DIAMOND_SWORD, "§b§lDÜELLO §7[Sağ tık]", "§7Normal eşleşmeye katıl"));
         p.getInventory().setItem(1, PlayerMenus.item(Material.IRON_SWORD, "§6§lDERECELİ §7[Sağ tık]", "§7Elo ve rütbe için eşleş"));
         p.getInventory()
            .setItem(
               2,
               PlayerMenus.item(Material.NAME_TAG, "§d§lPARTİ §7[Sağ tık]", "§7Parti kur, arkadaşlarını davet et", "§7Parti FFA, takım savaşı, parti vs parti")
            );
         p.getInventory().setItem(8, PlayerMenus.item(Material.NETHER_STAR, "§e§lOYUNLAR §7[Sağ tık]", "§7FFA ve turnuvalar"));
      }

      p.getInventory().setItem(4, PlayerMenus.item(Material.COMPASS, "§d§lRÜTBE & ELO §7[Sağ tık]", "§7Rütbelerin, puanların ve liderler"));
      p.getInventory().setItem(7, PlayerMenus.item(Material.BOOK, "§b§lKİTLER & AYARLAR §7[Sağ tık]", "§7Kişisel kit düzeni ve tercihler"));
      p.getInventory().setItem(6, PlayerMenus.item(Material.EMERALD, "§a§lTAKIM OYUNLARI §7[Sağ tık]", "§7Bed Wars • Sky Wars • Takımlı PvP", "§7Legacy (1.8) takım oyunları"));
      p.getInventory().setHeldItemSlot(practice ? 0 : 4);
      p.updateInventory();
   }

   void openParty(Player p) {
      if (this.parties != null) {
         this.parties.open(p);
      }
   }

   boolean partyReady(Player p) {
      UUID id = p.getUniqueId();
      return p.isOnline()
         && !p.isDead()
         && this.matches.available(id)
         && !this.ffa.contains(id)
         && !this.tournaments.contains(id)
         && !this.editor.isEditing(id)
         && (this.parties == null || !this.parties.battles.contains(id))
         && (this.bots == null || !this.bots.contains(id))
         && !this.arcadeBusy(id);
   }

   boolean modernMode() {
      return this.modern;
   }

   private void enterMode(Player p, boolean requestedModern) {
      this.selectModeMenu(p, requestedModern, "practice");
   }

   void selectModeMenu(Player p, boolean requestedModern, String action) {
      if (this.canBrowse(p)) {
         if (requestedModern == this.modern && "ranks".equals(action)) {
            this.menus.modeRanks(p);
         } else if (requestedModern == this.modern && "book".equals(action)) {
            this.editor.openBook(p);
         } else {
            this.preparePracticeAction(p, false);
            if (requestedModern != this.modern) {
               try {
                  ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                  DataOutputStream out = new DataOutputStream(bytes);
                  out.writeUTF("connect");
                  out.writeUTF(requestedModern ? "modern" : "legacy");
                  out.writeUTF(action);
                  p.sendPluginMessage(this, "pisan:menus", bytes.toByteArray());
                  this.tell(p, "Bölüme bağlanılıyor. Modern için Java 1.21.11 veya üzeri gerekir.");
               } catch (IOException var61) {
                  this.tell(p, "Bağlantı hazırlanamadı. Tekrar dene.");
               }
            } else {
               this.openModeMenu(p, action);
            }
         }
      }
   }

   private void openModeMenu(Player p, String action) {
      if (Arrays.asList("practice", "ranks", "book").contains(action) && this.canBrowse(p)) {
         this.toPractice(p);
         if ("ranks".equals(action)) {
            this.menus.modeRanks(p);
         } else if ("book".equals(action)) {
            this.editor.openBook(p);
         } else {
            this.tell(
               p,
               (this.modern ? "§6Modern PvP" : "§bLegacy PvP") + " §7bölümüne hoş geldin! Kılıçlardan eşleş, pusuladan rütbeni gör, kitaptan kitini düzenle."
            );
         }
      }
   }

   boolean canBrowse(Player p) {
      return p.isOnline() && !p.isDead();
   }

   boolean canUsePractice(Player p) {
      return this.canBrowse(p);
   }

   void preparePracticeAction(Player p, boolean preserveQueues) {
      if (this.arcade != null) {
         this.arcade.leave(p, false);
      }

      if (this.bots != null) {
         this.bots.leave(p);
      }

      if (this.parties != null) {
         this.parties.cancelQueue(p.getUniqueId());
         this.parties.battles.leave(p);
      }

      this.editor.forget(p.getUniqueId());
      this.tournaments.leave(p, false);
      this.ffa.leave(p, false);
      if (!preserveQueues || this.matches.view(p.getUniqueId()) != null) {
         this.matches.leave(p, false);
      }
   }

   boolean jennyFound(UUID id) {
      return this.preferences.jennyFound(id);
   }

   void discoverJenny(Player p) {
      if (this.canBrowse(p) && !this.practicePlayers.contains(p.getUniqueId())) {
         boolean first = this.preferences.discoverJenny(p.getUniqueId());
         this.tell(p, "§dJenny §8» §fŞelalenin arkasına bakmayı akıl ettin demek...");
         if (first) {
            this.tell(p, "§d✿ Şelale Kâşifi §7keşif rozeti açıldı! Pusulandaki profilinde görebilirsin.");
         } else {
            this.tell(p, "§dJenny §8» §fSırrımızı saklıyorsun, değil mi? Arenada bol şans!");
         }

         for (String name : Arrays.asList("ENTITY_EXPERIENCE_ORB_PICKUP", "ORB_PICKUP")) {
            try {
               p.playSound(p.getLocation(), Sound.valueOf(name), 0.6F, 1.4F);
               break;
            } catch (IllegalArgumentException var6) {
            }
         }
      }
   }

   void leaveActivity(Player p, boolean disconnected) {
      if (this.arcade != null) {
         this.arcade.leave(p, disconnected);
      }

      if (this.bots != null) {
         this.bots.leave(p);
      }

      if (this.parties != null) {
         if (disconnected) {
            this.parties.leave(p, true);
         } else {
            this.parties.cancelQueue(p.getUniqueId());
            this.parties.battles.leave(p);
         }
      }

      UUID id = p.getUniqueId();
      this.editor.forget(id);
      this.tournaments.leave(p, disconnected);
      this.ffa.leave(p, disconnected);
      this.matches.leave(p, disconnected);
   }

   public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
      String cmd = command.getName();
      if (!this.ready) {
         this.tell(sender, "Sunucu hazırlanıyor.");
         return true;
      } else if ("nexusadmin".equals(cmd)) {
         if (!sender.hasPermission("nexuspvp.admin")) {
            this.tell(sender, "Yetkin yok.");
            return true;
         } else if (args.length != 1
            || !"ffavalidate".equalsIgnoreCase(args[0])
            || !(sender instanceof ConsoleCommandSender) && !(sender instanceof RemoteConsoleCommandSender)) {
            if (args.length == 1
               && "validate".equalsIgnoreCase(args[0])
               && (sender instanceof ConsoleCommandSender || sender instanceof RemoteConsoleCommandSender)) {
               if (this.ffa.count() != 0 || this.parties != null && this.parties.battles.running() != 0) {
                  this.tell(sender, "Önce FFA ve parti arenalarını boşalt.");
                  return true;
               }

               this.games.validateTemplates();
               this.tell(sender, "Harita, sıfırlama ve eşya kontrolleri başlatıldı; sonuçlar konsola yazılacak.");
            } else if (args.length == 1 && "save".equalsIgnoreCase(args[0])) {
               this.profiles.save();
               this.preferences.save();
               this.world.save();
               this.tell(sender, "Oyuncu kayıtları, ayarlar ve dünya kaydedildi.");
            } else {
               this.tell(sender, "/pisanadmin save • Ayar değişiklikleri için sunucuyu yeniden başlat.");
            }

            return true;
         } else if (this.ffa.count() != 0) {
            this.tell(sender, "Önce FFA arenalarını boşalt.");
            return true;
         } else {
            try {
               this.getLogger().info("FFA VERIFIED: " + this.worlds.verifyFfa());
            } catch (RuntimeException var15) {
               this.getLogger().log(Level.SEVERE, "FFA verification failed", (Throwable)var15);
            }

            return true;
         }
      } else if (!(sender instanceof Player)) {
         this.tell(sender, "Bu komut oyun içinden kullanılır.");
         return true;
      } else {
         Player p = (Player)sender;
         if ("radyo".equals(cmd)) {
            return this.radio.command(p, args);
         } else if ("tiertest".equals(cmd)) {
            return this.tiers.command(p, args);
         } else if ("tierlist".equals(cmd)) {
            String[] a = new String[args.length + 1];
            a[0] = "liste";
            System.arraycopy(args, 0, a, 1, args.length);
            return this.tiers.command(p, a);
         } else if ("party".equals(cmd)) {
            return this.parties.command(p, args);
         } else if ("partychat".equals(cmd)) {
            String[] a = new String[args.length + 1];
            a[0] = "chat";
            System.arraycopy(args, 0, a, 1, args.length);
            return this.parties.command(p, a);
         } else if ("partyannounce".equals(cmd)) {
            return this.parties.command(p, new String[]{"announce"});
         } else {
            switch (cmd) {
               case "ping":
                  Player whose = args.length == 0 ? p : Bukkit.getPlayerExact(args[0]);
                  if (whose == null) {
                     this.tell(p, "Oyuncu bu sunucuda çevrim içi değil.");
                  } else {
                     this.tell(p, (whose == p ? "Pingin" : "§f" + whose.getName() + " §7pingi") + ": " + pingLabel(whose));
                  }
                  break;
               case "bot":
                  if (this.canUsePractice(p)) {
                     if (args.length == 0) {
                        this.menus.bot(p, 0);
                     } else {
                        this.bots.command(p, args);
                     }
                  }
                  break;
               case "pvp":
                  this.menus.games(p);
                  break;
               case "practice":
                  this.leaveActivity(p, false);
                  this.toPractice(p);
                  break;
               case "queue":
                  if (this.canUsePractice(p)) {
                     if (args.length >= 1 && args.length <= 2 && (args.length != 2 || "ranked".equalsIgnoreCase(args[1]))) {
                        this.matches.join(p, this.kits.resolveId(args[0].toLowerCase(Locale.ROOT)), args.length == 2);
                     } else {
                        this.tell(p, "/queue <" + String.join("|", this.kits.commandIds()) + "> [ranked]");
                     }
                  }
                  break;
               case "leave":
                  boolean wasArcade = this.inArcade(p);
                  this.leaveActivity(p, false);
                  if (wasArcade) {
                     this.toPractice(p);
                     this.tell(p, "Takım oyunundan ayrıldın.");
                     break;
                  }

                  this.tell(p, "Oyun bölümüne döndün.");
                  break;
               case "hub":
                  this.leaveActivity(p, false);
                  this.toLobby(p);
                  this.tell(p, "Ana lobiye döndün.");
                  break;
               case "duel":
                  if (this.canUsePractice(p)) {
                     if (args.length == 1) {
                        this.menus.duel(p, Bukkit.getPlayerExact(args[0]));
                     } else if (args.length == 2) {
                        Player opponent = Bukkit.getPlayerExact(args[0]);
                        String selected = this.kits.resolveId(args[1].toLowerCase(Locale.ROOT));
                        if (opponent != null && this.kits.has(selected)) {
                           this.menus.duelOptions(p, opponent.getUniqueId(), selected, 1, 600);
                        } else {
                           this.tell(p, "Oyuncu veya mod bulunamadı.");
                        }
                     } else {
                        this.tell(p, "/duel <oyuncu> [kit] • Mod seçerek davet gönder.");
                     }
                  }
                  break;
               case "accept":
                  if (this.canUsePractice(p)) {
                     if (args.length != 1) {
                        this.tell(p, "/accept <oyuncu>");
                     } else {
                        this.matches.accept(p, Bukkit.getPlayerExact(args[0]));
                     }
                  }
                  break;
               case "decline":
                  if (args.length != 1) {
                     this.tell(p, "/decline <oyuncu>");
                  } else {
                     this.matches.decline(p, Bukkit.getPlayerExact(args[0]));
                  }
                  break;
               case "spectate":
                  if (this.canUsePractice(p)) {
                     if (args.length != 1) {
                        this.tell(p, "/spectate <oyuncu>");
                     } else {
                        this.matches.spectate(p, Bukkit.getPlayerExact(args[0]));
                     }
                  }
                  break;
               case "rematch":
                  if (this.canUsePractice(p)) {
                     this.matches.rematch(p);
                  }
                  break;
               case "ffa":
                  if (args.length != 1 || !"leave".equalsIgnoreCase(args[0]) && !"ayril".equalsIgnoreCase(args[0])) {
                     if (this.canUsePractice(p)) {
                        if (args.length != 0 && !"menu".equalsIgnoreCase(args[0])) {
                           if (args.length == 1) {
                              String selected = this.kits.resolveId(args[0].toLowerCase(Locale.ROOT));
                              if (this.ffa.kits().contains(selected)) {
                                 this.preparePracticeAction(p, false);
                                 this.ffa.join(p, selected);
                              } else {
                                 this.tell(p, "FFA kitleri: " + String.join(", ", this.ffa.kits()));
                              }
                           } else {
                              this.tell(p, "/ffa [kit|leave]");
                           }
                        } else {
                           this.menus.ffa(p);
                        }
                     }
                  } else {
                     this.leaveActivity(p, false);
                  }
                  break;
               case "tournament":
                  this.tournaments.command(p, args);
                  break;
               case "kit":
                  if (args.length == 0) {
                     this.menus.books(p);
                  } else if (args.length == 1) {
                     this.editor.open(p, this.kits.resolveId(args[0].toLowerCase(Locale.ROOT)));
                  } else {
                     this.tell(p, "/kit [kit]");
                  }
                  break;
               case "settings":
                  this.menus.books(p);
                  break;
               case "ranks":
                  this.menus.ranks(p);
                  break;
               case "stats":
                  Player target = args.length == 0 ? p : Bukkit.getPlayerExact(args[0]);
                  if (target == null) {
                     this.tell(p, "Oyuncu bu sunucuda çevrim içi değil.");
                  } else {
                     this.stats(p, target);
                  }
                  break;
               case "top":
                  String kit = args.length == 0 ? this.kits.ids().iterator().next() : this.kits.resolveId(args[0].toLowerCase(Locale.ROOT));
                  if (!this.kits.has(kit)) {
                     this.tell(p, "Kitler: " + String.join(", ", this.kits.commandIds()));
                  } else {
                     this.tell(p, "§6" + this.kits.displayName(kit) + " §7• Elo sıralaması");
                     List<String> top = this.profiles.top(kit, 10);
                     if (top.isEmpty()) {
                        this.tell(p, "Henüz dereceli maç kaydı yok.");
                     } else {
                        for (String line : top) {
                           p.sendMessage(line);
                        }
                     }
                  }
                  break;
               default:
                  return false;
            }

            return true;
         }
      }
   }

   static int ping(Player p) {
      try {
         if (!pingLooked) {
            pingLooked = true;

            try {
               pingMethod = Player.class.getMethod("getPing");
            } catch (NoSuchMethodException var2) {
               handleMethod = p.getClass().getMethod("getHandle");
               pingField = handleMethod.getReturnType().getField("ping");
            }
         }

         if (pingMethod != null) {
            return (Integer)pingMethod.invoke(p);
         } else {
            return pingField == null ? -1 : pingField.getInt(handleMethod.invoke(p));
         }
      } catch (RuntimeException | ReflectiveOperationException var3) {
         return -1;
      }
   }

   static String pingLabel(Player p) {
      int ms = ping(p);
      return ms < 0 ? "§7?" : (ms <= 80 ? "§a" : (ms <= 150 ? "§e" : "§c")) + ms + " ms";
   }

   private void stats(Player viewer, Player target) {
      UUID id = target.getUniqueId();
      this.tell(viewer, "§f" + target.getName() + " §7• Oyuncu profili");
      this.tell(
         viewer, "§a" + this.profiles.wins(id) + " galibiyet §8/ §c" + this.profiles.losses(id) + " mağlubiyet §8• §e" + this.profiles.streak(id) + " seri"
      );
      this.tell(
         viewer,
         "FFA: §a" + this.profiles.ffaKills(id) + " öldürme §8/ §c" + this.profiles.ffaDeaths(id) + " ölüm §8• §6" + this.tournaments.wins(id) + " kupa"
      );

      for (String kit : this.kits.ids()) {
         int elo = this.profiles.rating(id, kit);
         Rank rank = Rank.of(elo);
         this.tell(viewer, this.kits.displayName(kit) + ": §6" + elo + " §8• " + rank.color() + rank.displayName());
      }
   }

   PlayerMenus menus() {
      return this.menus;
   }

   public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
      List<String> values = new ArrayList<>();
      String cmd = command.getName();
      if ("radyo".equals(cmd) && this.radio != null) {
         return this.radio.complete(args);
      } else if ("tiertest".equals(cmd) && this.tiers != null) {
         return this.tiers.complete(args);
      } else if ("tierlist".equals(cmd) && this.bots != null) {
         List<String> out = new ArrayList<>(this.bots.kitIds());
         String last = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
         out.removeIf(x -> args.length != 1 || !x.startsWith(last));
         return out;
      } else if ("party".equals(cmd) && this.parties != null) {
         return this.parties.complete(args);
      } else {
         if ((args.length != 1 || !Arrays.asList("queue", "top", "kit").contains(cmd))
            && (args.length != 2 || !cmd.equals("duel"))
            && (args.length != 2 || !cmd.equals("tournament") || !"create".equalsIgnoreCase(args[0]))) {
            if (args.length == 2 && cmd.equals("queue")) {
               values.add("ranked");
            } else if (args.length == 1 && cmd.equals("ffa")) {
               for (String id : this.ffa.kits()) {
                  values.add(this.modern && "crystal".equals(id) ? "vanilla" : id);
               }

               values.add("leave");
            } else if (args.length == 1 && cmd.equals("bot")) {
               values.addAll(this.bots.kitIds());
            } else if (args.length == 2 && cmd.equals("bot")) {
               for (BotDuels.Level level : BotDuels.Level.values()) {
                  values.add(level.label.toLowerCase(Locale.ROOT));
               }

               values.add("kukla");
            } else if (args.length == 1 && cmd.equals("tournament")) {
               values.addAll(Arrays.asList("join", "leave", "status"));
               if (sender.hasPermission("nexuspvp.tournament.admin") || sender.hasPermission("nexuspvp.admin")) {
                  values.addAll(Arrays.asList("create", "start", "cancel"));
               }
            } else if (args.length == 3 && cmd.equals("tournament") && "create".equalsIgnoreCase(args[0])) {
               values.addAll(Arrays.asList("2", "4", "8", "16"));
            } else if (args.length == 1 && Arrays.asList("duel", "accept", "decline", "spectate", "stats", "ping").contains(cmd)) {
               for (Player p : Bukkit.getOnlinePlayers()) {
                  values.add(p.getName());
               }
            } else if (args.length == 1 && cmd.equals("nexusadmin") && sender.hasPermission("nexuspvp.admin")) {
               values.add("save");
            }
         } else {
            values.addAll(this.kits.commandIds());
         }

         String prefix = args.length == 0 ? "" : args[args.length - 1].toLowerCase(Locale.ROOT);
         values.removeIf(s -> !s.toLowerCase(Locale.ROOT).startsWith(prefix));
         return values;
      }
   }

   private boolean healthShown(UUID id) {
      if (this.parties != null && this.parties.battles.contains(id)) {
         return this.parties.battles.healthIndicator(id);
      } else {
         MatchManager.Match m = this.matches.view(id);
         return m != null ? this.kits.healthIndicator(m.kit) : this.ffa.contains(id) && this.kits.healthIndicator(this.ffa.kit(id));
      }
   }

   private void healthTags(Player p) {
      if (p.isOnline()) {
         boolean show = this.healthShown(p.getUniqueId());
         Scoreboard sb = p.getScoreboard();
         if (show && sb == Bukkit.getScoreboardManager().getMainScoreboard()) {
            sb = this.plainBoards.get(p.getUniqueId());
            if (sb == null) {
               sb = Bukkit.getScoreboardManager().getNewScoreboard();
               this.plainBoards.put(p.getUniqueId(), sb);
            }

            p.setScoreboard(sb);
         }

         Objective hp = sb.getObjective("pisanhp");
         if (!show) {
            if (hp != null && sb != Bukkit.getScoreboardManager().getMainScoreboard()) {
               hp.unregister();
            }
         } else {
            if (hp == null) {
               hp = sb.registerNewObjective("pisanhp", "dummy");
               hp.setDisplaySlot(DisplaySlot.BELOW_NAME);
               hp.setDisplayName("§c❤");
            }

            for (Player other : p.getWorld().getPlayers()) {
               int value = (int)Math.ceil(other.getHealth());
               Score score = hp.getScore(other.getName());
               if (score.getScore() != value) {
                  score.setScore(value);
               }
            }
         }
      }
   }

   private void swordHunger(Player p) {
      if ("sword".equals(this.fightKit(p.getUniqueId()))) {
         if (p.getFoodLevel() != 20) {
            p.setFoodLevel(20);
         }

         if (p.getSaturation() != 0.0F) {
            p.setSaturation(0.0F);
         }

         p.setExhaustion(0.0F);
      }
   }

   String fightKit(UUID id) {
      if (this.parties != null && this.parties.battles.contains(id)) {
         return this.parties.battles.kit(id);
      } else if (this.bots != null && this.bots.contains(id)) {
         return this.bots.kit(id);
      } else if (this.ffa.contains(id)) {
         return this.ffa.kit(id);
      } else {
         MatchManager.Match m = this.matches.match(id);
         return m == null ? null : m.kit;
      }
   }

   private static int totems(ItemStack... items) {
      int n = 0;

      for (ItemStack item : items) {
         if (item != null && item.getType().name().equals("TOTEM_OF_UNDYING")) {
            n += item.getAmount();
         }
      }

      return n;
   }

   private int kitTotems(String kit) {
      Integer n = this.kitTotems.get(kit);
      if (n == null) {
         n = totems(this.kits.preview(kit)) + totems(this.kits.previewOffhand(kit));
         this.kitTotems.put(kit, n);
      }

      return n;
   }

   private int carriedTotems(Player p) {
      ItemStack[] storage;
      try {
         storage = (ItemStack[])p.getInventory().getClass().getMethod("getStorageContents").invoke(p.getInventory());
      } catch (RuntimeException | ReflectiveOperationException var6) {
         storage = p.getInventory().getContents();
      }

      int n = totems(storage);

      try {
         n += totems((ItemStack)p.getInventory().getClass().getMethod("getItemInOffHand").invoke(p.getInventory()));
      } catch (RuntimeException | ReflectiveOperationException var5) {
      }

      return n;
   }

   private void totemTags(Player viewer) {
      Scoreboard sb = viewer.getScoreboard();
      if (viewer.isOnline() && sb != Bukkit.getScoreboardManager().getMainScoreboard()) {
         for (Player other : viewer.getWorld().getPlayers()) {
            String kit = this.fightKit(other.getUniqueId());
            String name = "ptot" + other.getUniqueId().toString().substring(0, 8);
            Team team = sb.getTeam(name);
            if (kit != null && TOTEM_KITS.contains(kit) && this.kitTotems(kit) > 0) {
               int left = this.carriedTotems(other);
               String suffix = " " + (left == 0 ? "§c" : (left * 3 <= this.kitTotems(kit) ? "§e" : "§6")) + "⛨" + left + "§7/" + this.kitTotems(kit);
               if (team == null) {
                  team = sb.registerNewTeam(name);
               }

               if (!team.hasEntry(other.getName())) {
                  team.addEntry(other.getName());
               }

               if (!suffix.equals(team.getSuffix())) {
                  team.setSuffix(suffix);
               }
            } else if (team != null) {
               team.unregister();
            }
         }
      }
   }

   private void board(Player p) {
      if (p.isOnline() && !p.isDead()) {
         if (!this.preferences.scoreboard(p.getUniqueId())) {
            if (this.playerBoards.remove(p.getUniqueId()) != null) {
               this.boardLines.remove(p.getUniqueId());
               p.setScoreboard(Bukkit.getScoreboardManager().getNewScoreboard());
            }
         } else {
            Scoreboard sb = this.playerBoards.get(p.getUniqueId());
            if (sb == null) {
               sb = Bukkit.getScoreboardManager().getNewScoreboard();
               Objective created = sb.registerNewObjective("pisan", "dummy");
               created.setDisplaySlot(DisplaySlot.SIDEBAR);
               created.setDisplayName("§b§l" + this.shorten(ChatColor.stripColor(this.brand), 24));
               this.playerBoards.put(p.getUniqueId(), sb);
            }

            Objective obj = sb.getObjective("pisan");
            UUID id = p.getUniqueId();
            MatchManager.Match m = this.matches.view(id);
            boolean selected = this.practicePlayers.contains(id)
               || m != null
               || this.ffa.contains(id)
               || this.matches.isQueued(id)
               || this.tournaments.contains(id);
            List<String> lines = new ArrayList<>();
            boolean rotating = false;
            lines.add(selected ? "§8" + (this.modern ? "MODERN PvP" : "LEGACY PvP") : "§8ANA LOBİ");
            lines.add("§0 ");
            if (this.parties != null && this.parties.battles.contains(id)) {
               lines.add(this.parties.battles.status(p));
               lines.add("§7/party §8• §7/leave");
            } else if (m != null) {
               lines.add("§7Kit: §f" + this.kits.displayName(m.kit));
               lines.add(m.tournament() ? "§dTurnuva maçı" : (m.ranked ? "§6Dereceli maç" : "§bNormal düello"));
               if (this.matches.isWatching(id)) {
                  lines.add("§dİzleyici");
               } else {
                  Player rival = Bukkit.getPlayer(m.opponent(id));
                  lines.add("§7Rakip: §f" + (rival == null ? "—" : rival.getName()));
                  if (rival != null) {
                     lines.add("§7Rakip ping " + pingLabel(rival));
                  }
               }

               if (this.games != null && this.games.handles(p)) {
                  lines.add(this.games.status(p));
               }

               if ("boxing".equals(m.kit)) {
                  lines.add("§7Vuruş: §b" + m.hits(id) + " §8/ §f100");
               }

               if (m.series != null) {
                  lines.add("§7Skor §f" + m.series.label());
                  lines.add(m.series.seconds == 0 ? "§7Süre: §fSüresiz" : "§7Kalan §f" + m.series.remaining(System.currentTimeMillis()) + " sn");
               }

               lines.add(m.active ? "§7Süre: §f" + (System.currentTimeMillis() - m.started) / 1000L + " sn" : "§eHazırlan...");
            } else if (this.ffa.contains(id)) {
               lines.add("§cFFA §8• §f" + this.kits.displayName(this.ffa.kit(id)));
               lines.add("§7Arenada §f" + this.ffa.count(this.ffa.kit(id)));
               lines.add("§7Öldürme §a" + this.profiles.ffaKills(id));
               lines.add("§7Ölüm §c" + this.profiles.ffaDeaths(id));
               lines.add("§7Seri §e" + this.ffa.sessionStreak(id));
            } else if (this.lobbyBoard != null && !this.tournaments.contains(id) && !this.matches.isQueued(id) && this.lobbyBoard.lines(id) != null) {
               rotating = true;
               lines.remove(1);
               lines.addAll(this.lobbyBoard.lines(id));
               lines.add("§7Ping " + pingLabel(p));
            } else {
               lines.add(this.practicePlayers.contains(id) ? "§aPvP bölümü" : "§eNPC'lerden bölüm seç");
               lines.add("§7Galibiyet §a" + this.profiles.wins(id));
               lines.add("§7Mağlubiyet §c" + this.profiles.losses(id));
               lines.add("§7Kupa §6" + this.tournaments.wins(id));
               if (this.tiers != null) {
                  lines.add(this.tiers.boardLine(id));
               }

               lines.add("§1 ");
               lines.add("§7Maç §f" + this.matches.running() + " §8• §7FFA §f" + this.ffa.count());
               if (this.tournaments.contains(id)) {
                  lines.add(this.tournaments.label(id));
               } else if (this.matches.isQueued(id)) {
                  lines.add("§eRakip aranıyor...");
                  lines.add("§7" + this.matches.queueLabel(id));
               }
            }

            if (!rotating) {
               lines.add("§7Ping " + pingLabel(p));
               lines.add("§2 ");
               lines.add("§b/ranks §8• §7/leave");
            }

            for (int i = 0; i < lines.size(); i++) {
               lines.set(i, this.shorten(lines.get(i), 40));
            }

            List<String> previous = this.boardLines.get(id);
            if (!lines.equals(previous)) {
               if (previous != null) {
                  for (String old : previous) {
                     if (!lines.contains(old)) {
                        sb.resetScores(old);
                     }
                  }
               }

               int score = lines.size();

               for (String line : lines) {
                  obj.getScore(line).setScore(score--);
               }

               this.boardLines.put(id, lines);
            }

            if (p.getScoreboard() != sb) {
               p.setScoreboard(sb);
            }
         }
      }
   }

   private String shorten(String value, int max) {
      return value.length() <= max ? value : value.substring(0, max - 2);
   }

   @EventHandler
   public void join(PlayerJoinEvent e) {
      this.profiles.remember(e.getPlayer());
      e.setJoinMessage(null);
      this.toLobby(e.getPlayer());
      if (this.arcade != null) {
         this.arcade.joined(e.getPlayer());
      }
      this.tell(e.getPlayer(), "§fPisan PvP'ye hoş geldin! §7Legacy veya Modern PvP NPC'sine tıklayarak bölümünü seç.");
      this.tell(e.getPlayer(), "§dPusula: rütbe ve Elo §8• §bKitap: kitler ve ayarlar");
   }

   @EventHandler
   public void quit(PlayerQuitEvent e) {
      e.setQuitMessage(null);
      Player p = e.getPlayer();
      this.leaveActivity(p, true);
      this.practicePlayers.remove(p.getUniqueId());
      this.lastChat.remove(p.getUniqueId());
      this.lastItemUse.remove(p.getUniqueId());
      this.npcs.forget(p.getUniqueId());
      this.playerBoards.remove(p.getUniqueId());
      this.boardLines.remove(p.getUniqueId());
      this.plainBoards.remove(p.getUniqueId());
      this.launches.remove(p.getUniqueId());
      if (this.fx != null) {
         this.fx.forget(p.getUniqueId());
      }

      if (this.radio != null) {
         this.radio.quit(p.getUniqueId());
      }

      if (this.tiers != null) {
         this.tiers.quit(p);
      }
   }

   @EventHandler
   public void death(PlayerDeathEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      e.setDeathMessage(null);
      e.setKeepInventory(true);
      e.getDrops().clear();
      e.setDroppedExp(0);
      if (this.fx != null && this.fightKit(e.getEntity().getUniqueId()) != null) {
         try {
            this.fx.deathBurst(e.getEntity());
         } catch (RuntimeException var3) {
            this.getLogger().warning("Ölüm efekti çalışmadı: " + var3);
         }
      }

      if (this.bots == null || !this.bots.death(e.getEntity())) {
         if ((this.parties == null || !this.parties.battles.death(e.getEntity())) && (this.games == null || !this.games.death(e.getEntity()))) {
            if (this.ffa.contains(e.getEntity().getUniqueId())) {
               this.ffa.death(e.getEntity());
            } else {
               this.matches.death(e.getEntity());
            }
         }
      }
   }

   @EventHandler
   public void respawn(PlayerRespawnEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      if (this.parties == null || !this.parties.battles.respawn(e)) {
         Player p = e.getPlayer();
         if (this.games == null || !this.games.respawn(e)) {
            if (this.ffa.contains(p.getUniqueId())) {
               e.setRespawnLocation(this.ffa.respawnLocation(p));
               Bukkit.getScheduler().runTask(this, () -> this.ffa.respawn(p));
            } else {
               boolean practice = this.practicePlayers.contains(p.getUniqueId());
               e.setRespawnLocation(practice ? this.worlds.practiceLobby() : this.worlds.lobby());
               Bukkit.getScheduler().runTask(this, () -> {
                  if (practice) {
                     this.toPractice(p);
                  } else {
                     this.toLobby(p);
                  }
               });
            }
         }
      }
   }

   private Player attacker(Entity entity) {
      if (entity instanceof Player) {
         return (Player)entity;
      } else if (entity instanceof Projectile && ((Projectile)entity).getShooter() instanceof Player) {
         return (Player)((Projectile)entity).getShooter();
      } else if (entity instanceof EnderCrystal) {
         Player partySource = this.parties == null ? null : this.parties.battles.crystalAttacker(entity);
         return partySource != null ? partySource : this.ffa.crystalAttacker(entity);
      } else {
         return null;
      }
   }

   @EventHandler(
      priority = EventPriority.LOWEST,
      ignoreCancelled = false
   )
   public void npcAttack(EntityDamageByEntityEvent event) {
      if (this.npcs != null && this.npcs.contains(event.getEntity())) {
         event.setCancelled(true);
         if (event.getDamager() instanceof Player) {
            this.npcs.click((Player)event.getDamager(), event.getEntity());
         }
      }
   }

   void launched(Player p) {
      this.launches.put(p.getUniqueId(), new long[]{System.currentTimeMillis(), 0L});
   }

   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void launchLanding(PlayerMoveEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      this.landing(e.getPlayer());
   }

   private void landings() {
      for (UUID id : new ArrayList<>(this.launches.keySet())) {
         Player p = Bukkit.getPlayer(id);
         if (p == null) {
            this.launches.remove(id);
         } else {
            this.landing(p);
         }
      }
   }

   private void landing(Player p) {
      long[] l = this.launches.get(p.getUniqueId());
      if (l != null) {
         long now = System.currentTimeMillis();
         if (now - l[0] > 15000L) {
            this.launches.remove(p.getUniqueId());
         } else if (now - l[0] > 500L && p.isOnGround()) {
            if (l[1] == 0L) {
               l[1] = now;
            } else if (now - l[1] >= 1000L) {
               this.launches.remove(p.getUniqueId());
            }
         } else {
            l[1] = 0L;
         }
      }
   }

   @EventHandler(
      priority = EventPriority.LOWEST
   )
   public void launchFall(EntityDamageEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      if (e.getCause() == DamageCause.FALL && this.launches.remove(e.getEntity().getUniqueId()) != null) {
         e.setCancelled(true);
      }
   }

   private boolean ownTrident(PlayerPickupItemEvent e) {
      if (!e.getClass().getSimpleName().equals("PlayerPickupArrowEvent")) {
         return false;
      } else {
         try {
            Object arrow = e.getClass().getMethod("getArrow").invoke(e);
            return arrow instanceof Projectile && ((Entity)arrow).getType().name().equals("TRIDENT") && e.getPlayer().equals(((Projectile)arrow).getShooter());
         } catch (ReflectiveOperationException var31) {
            return false;
         }
      }
   }

   @EventHandler(
      priority = EventPriority.LOWEST
   )
   public void tntJump(EntityDamageByEntityEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      if (e.getEntity() instanceof Player && e.getDamager() instanceof TNTPrimed) {
         UUID tnt = e.getDamager().getUniqueId();
         String kit = this.games == null ? null : this.games.explosiveKit(tnt);
         if (kit == null && this.parties != null) {
            kit = this.parties.battles.explosiveKit(tnt);
         }

         if ("fireball".equals(kit) || "bedrush".equals(kit)) {
            e.setCancelled(true);
            Player p = (Player)e.getEntity();
            Location c = e.getDamager().getLocation();
            Location feet = p.getLocation();
            if (feet.getWorld().equals(c.getWorld())) {
               double ratio = feet.distance(c) / 8.0;
               if (ratio < 1.0) {
                  double seen = FireballExposure.seen(
                     (x, y, z) -> c.getWorld().getBlockAt(x, y, z).getType().isSolid(),
                     feet.getX(),
                     feet.getY(),
                     feet.getZ(),
                     0.6,
                     1.8,
                     c.getX(),
                     c.getY(),
                     c.getZ()
                  );
                  Vector away = new Vector(feet.getX() - c.getX(), feet.getY() + p.getEyeHeight() - c.getY(), feet.getZ() - c.getZ());
                  if (seen > 0.0 && away.lengthSquared() > 1.0E-8) {
                     Vector push = away.normalize().multiply((1.0 - ratio) * seen * this.getConfig().getDouble("tnt-jump-power", 2.0));
                     p.setVelocity(p.getVelocity().add(push));
                     this.launched(p);
                  }
               }
            }
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void damage(EntityDamageEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      Entity damager = e instanceof EntityDamageByEntityEvent ? ((EntityDamageByEntityEvent)e).getDamager() : null;
      Player source = damager == null ? null : this.attacker(damager);
      if (this.games != null && this.games.shopEntity(e.getEntity())) {
         e.setCancelled(true);
      } else if (this.npcs != null && this.npcs.contains(e.getEntity())) {
         e.setCancelled(true);
         if (damager instanceof Player) {
            this.npcs.click((Player)damager, e.getEntity());
         }
      } else if (e.getEntity() instanceof EnderCrystal && source != null) {
         if (this.parties != null && this.parties.battles.contains(source.getUniqueId())) {
            if (!this.parties.battles.crystal(e.getEntity(), source)) {
               e.setCancelled(true);
            }
         } else if (this.bots != null && this.bots.contains(source.getUniqueId())) {
            if (!this.bots.active(source) || !this.bots.inside(source.getUniqueId(), e.getEntity().getLocation())) {
               e.setCancelled(true);
            }
         } else {
            MatchManager.Match m = this.matches.match(source.getUniqueId());
            if (this.ffa.contains(source.getUniqueId())) {
               if (!this.ffa.recordCrystalAttack(e.getEntity(), source)) {
                  e.setCancelled(true);
               }
            } else if (m == null || !m.active || m.ended || !this.kits.crystalKit(m.kit) || !this.worlds.insideArena(e.getEntity().getLocation(), m.arena)) {
               e.setCancelled(true);
            }
         }
      } else if (e.getEntity() instanceof Player) {
         Player victim = (Player)e.getEntity();
         UUID id = victim.getUniqueId();
         Boolean botDuel = this.bots == null ? null : this.bots.damage(victim, damager);
         if (botDuel != null) {
            if (!botDuel) {
               e.setCancelled(true);
            }
         } else if (this.parties == null || !this.parties.battles.damage(victim, source, e)) {
            if (this.games == null || !this.games.objectiveDamage(victim, e.getCause()) && !this.games.protectedDamage(victim, source)) {
               if (this.ffa.contains(id)) {
                  if (damager != null && source == null && !this.ffa.containsLocation(id, damager.getLocation()) || !this.ffa.damage(victim, source)) {
                     e.setCancelled(true);
                  }
               } else {
                  MatchManager.Match m = this.matches.match(id);
                  if (m != null && m.active && !m.ended) {
                     if (source != null && this.matches.match(source.getUniqueId()) != m) {
                        e.setCancelled(true);
                     } else if (damager == null
                        || source != null
                        || (
                           this.games != null && this.games.handles(victim)
                              ? this.games.teleport(victim, damager.getLocation())
                              : this.worlds.insideArena(damager.getLocation(), m.arena)
                        )) {
                        if (this.games != null
                           && this.games.handles(victim)
                           && "fireball".equals(m.kit)
                           && damager instanceof Fireball
                           && e.getCause() == DamageCause.ENTITY_EXPLOSION) {
                           e.setDamage(e.getDamage() * 0.05);
                        }

                        if ("sumo".equals(m.kit) || "stickfight".equals(m.kit)) {
                           e.setDamage(0.0);
                           victim.setFireTicks(0);
                           victim.setFoodLevel(20);
                        }

                        if ("boxing".equals(m.kit)) {
                           if (source != null && !source.equals(victim)) {
                              this.matches.boxingHit(source, victim);
                           }

                           e.setDamage(0.0);
                           victim.setFireTicks(0);
                           victim.setFoodLevel(20);
                        }
                     } else {
                        e.setCancelled(true);
                     }
                  } else {
                     e.setCancelled(true);
                  }
               }
            } else {
               e.setCancelled(true);
            }
         }
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void regain(EntityRegainHealthEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      if (this.parties != null
         && this.parties.battles.contains(e.getEntity().getUniqueId())
         && (e.getRegainReason() == RegainReason.SATIATED || e.getRegainReason() == RegainReason.REGEN)
         && !this.parties.battles.regen(e.getEntity().getUniqueId())) {
         e.setCancelled(true);
      } else if (this.parties != null
         && this.parties.battles.contains(e.getEntity().getUniqueId())
         && e.getRegainReason() == RegainReason.SATIATED
         && Arrays.asList("uhc", "shieldlessuhc", "builduhc", "ironuhc", "finaluhc", "hoplite", "uhcnoheal")
            .contains(this.parties.battles.kit(e.getEntity().getUniqueId()))) {
         e.setCancelled(true);
      } else if (e.getEntity() instanceof Player && e.getRegainReason() == RegainReason.SATIATED) {
         MatchManager.Match m = this.matches.match(e.getEntity().getUniqueId());
         String kit = m != null ? m.kit : (this.bots == null ? null : this.bots.kit(e.getEntity().getUniqueId()));
         if (kit != null
            && (
               "uhc".equals(kit)
                  || "shieldlessuhc".equals(kit)
                  || "builduhc".equals(kit)
                  || "ironuhc".equals(kit)
                  || "finaluhc".equals(kit)
                  || "hoplite".equals(kit)
                  || "uhcnoheal".equals(kit)
            )) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void food(FoodLevelChangeEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      if (this.parties != null && this.parties.battles.contains(e.getEntity().getUniqueId())) {
         if (!this.parties.battles.hunger(e.getEntity().getUniqueId())) {
            e.setCancelled(true);
         }
      } else if (this.bots != null && this.bots.contains(e.getEntity().getUniqueId())) {
         if (!(e.getEntity() instanceof Player) || !this.bots.active((Player)e.getEntity())) {
            e.setCancelled(true);
         }
      } else if (!this.ffa.contains(e.getEntity().getUniqueId())) {
         MatchManager.Match m = this.matches.match(e.getEntity().getUniqueId());
         if (m == null || !m.active || "boxing".equals(m.kit) || "sumo".equals(m.kit) || "stickfight".equals(m.kit)) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void move(PlayerMoveEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      if (!(e instanceof PlayerTeleportEvent)
         && e.getTo() != null
         && (e.getFrom().getX() != e.getTo().getX() || e.getFrom().getY() != e.getTo().getY() || e.getFrom().getZ() != e.getTo().getZ())) {
         UUID id = e.getPlayer().getUniqueId();
         if (this.bots != null && this.bots.move(e)) {
            return;
         }

         if ((this.parties == null || !this.parties.battles.move(e)) && (this.games == null || this.matches.isWatching(id) || !this.games.move(e))) {
            MatchManager.Match m = this.matches.view(id);
            if (m != null) {
               if (m.active && !this.matches.isWatching(id) && ("sumo".equals(m.kit) || "stickfight".equals(m.kit)) && e.getTo().getY() < 65.0) {
                  this.matches.ringOut(e.getPlayer());
                  return;
               }

               if (!m.active && !this.matches.isWatching(id) || !this.worlds.insideArena(e.getTo(), m.arena)) {
                  Location stop = e.getFrom().clone();
                  stop.setYaw(e.getTo().getYaw());
                  stop.setPitch(e.getTo().getPitch());
                  e.setTo(stop);
               }
            } else if (this.ffa.contains(id)) {
               if (this.worlds.ffaFell(this.ffa.kit(id), e.getTo())) {
                  this.ffa.fell(e.getPlayer());
                  e.setTo(e.getPlayer().getLocation());
                  return;
               }

               if (!this.ffa.containsLocation(id, e.getTo())) {
                  Location stop = e.getFrom().clone();
                  stop.setYaw(e.getTo().getYaw());
                  stop.setPitch(e.getTo().getPitch());
                  e.setTo(stop);
               }
            } else if (this.practicePlayers.contains(id)) {
               if (!this.worlds.insidePractice(e.getTo())) {
                  e.setTo(this.worlds.practiceLobby());
               }
            } else if (!this.worlds.insideLobby(e.getTo())) {
               e.setTo(this.worlds.lobby());
            }
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGHEST,
      ignoreCancelled = true
   )
   public void teleportEvent(PlayerTeleportEvent e) {
      if (this.inArcade(e.getTo()) || this.inArcade(e.getPlayer())) {
         return;
      }

      UUID id = e.getPlayer().getUniqueId();
      if (!this.internalTeleports.contains(id)) {
         if (this.parties != null && this.parties.battles.contains(id)) {
            if (!this.parties.battles.inside(id, e.getTo())) {
               e.setCancelled(true);
            }
         } else if (this.bots != null && this.bots.contains(id)) {
            if (!this.bots.inside(id, e.getTo()) || !this.bots.active(e.getPlayer())) {
               e.setCancelled(true);
            }
         } else {
            MatchManager.Match m = this.matches.view(id);
            if (m != null) {
               if ((
                     this.games != null && this.games.handles(e.getPlayer())
                        ? !this.games.teleport(e.getPlayer(), e.getTo())
                        : !this.worlds.insideArena(e.getTo(), m.arena)
                  )
                  || !m.active && e.getCause() == TeleportCause.ENDER_PEARL) {
                  e.setCancelled(true);
               }
            } else if (this.ffa.contains(id)) {
               if (!this.ffa.containsLocation(id, e.getTo())) {
                  e.setCancelled(true);
               }
            } else if (this.practicePlayers.contains(id)) {
               if (!this.worlds.insidePractice(e.getTo())) {
                  e.setCancelled(true);
               }
            } else if (!this.worlds.insideLobby(e.getTo())) {
               e.setCancelled(true);
            }
         }
      }
   }

   private boolean building(Player p, Location location) {
      if (this.parties != null && this.parties.battles.contains(p.getUniqueId())) {
         return this.parties.battles.build(p, location);
      } else if (this.bots != null && this.bots.contains(p.getUniqueId())) {
         return this.bots.build(p, location);
      } else if (this.ffa.contains(p.getUniqueId())) {
         return this.ffa.building(p, location);
      } else if (this.games != null && this.games.handles(p)) {
         return this.games.canBuild(p, location);
      } else {
         MatchManager.Match m = this.matches.match(p.getUniqueId());
         return m != null && m.active && !m.ended && this.kits.allowsBuild(m.kit) && this.worlds.insideArena(location, m.arena);
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void place(BlockPlaceEvent e) {
      if (this.inArcade(e.getBlock().getLocation())) {
         return;
      }

      this.worlds.recordArenaChange(e.getBlock().getLocation());
      if (e.getBlock().getType().isSolid() && BridgePlacement.occupied(e.getBlock())) {
         e.setCancelled(true);
      } else if (this.parties == null || !this.parties.battles.place(e)) {
         if (this.ffa.contains(e.getPlayer().getUniqueId())) {
            if (!this.ffa.building(e.getPlayer(), e.getBlock().getLocation())) {
               e.setCancelled(true);
            } else {
               this.worlds.recordCrystalChange(e.getBlock().getLocation());
            }
         } else if ((this.games == null || !this.games.place(e)) && !this.building(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void breakBlock(BlockBreakEvent e) {
      if (this.inArcade(e.getBlock().getLocation())) {
         return;
      }

      this.worlds.recordArenaChange(e.getBlock().getLocation());
      if (this.parties == null || !this.parties.battles.breakBlock(e)) {
         if (this.ffa.contains(e.getPlayer().getUniqueId())) {
            if (!this.ffa.building(e.getPlayer(), e.getBlock().getLocation())) {
               e.setCancelled(true);
            } else {
               this.worlds.recordCrystalChange(e.getBlock().getLocation());
            }
         } else if ((this.games == null || !this.games.breakBlock(e)) && !this.building(e.getPlayer(), e.getBlock().getLocation())) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(
      priority = EventPriority.MONITOR
   )
   public void placementResult(BlockPlaceEvent e) {
      if (this.inArcade(e.getBlock().getLocation())) {
         return;
      }

      if (e.isCancelled() && this.games != null) {
         this.games.syncRejectedPlacement(e.getPlayer(), e.getBlock().getLocation());
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void emptyBucket(PlayerBucketEmptyEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      this.worlds.recordArenaChange(e.getBlockClicked().getRelative(e.getBlockFace()).getLocation());
      if (this.games != null) {
         this.games.bucket(e.getPlayer(), e.getBlockClicked().getRelative(e.getBlockFace()).getLocation());
      }

      if (!this.building(e.getPlayer(), e.getBlockClicked().getRelative(e.getBlockFace()).getLocation())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void fillBucket(PlayerBucketFillEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      this.worlds.recordArenaChange(e.getBlockClicked().getLocation());
      if (this.games != null) {
         this.games.bucket(e.getPlayer(), e.getBlockClicked().getLocation());
      }

      if (!this.building(e.getPlayer(), e.getBlockClicked().getLocation())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void flow(BlockFromToEvent e) {
      if (this.inArcade(e.getBlock().getLocation())) {
         return;
      }

      if (this.parties != null && this.parties.battles.maps.roomAt(e.getBlock().getLocation()) != null) {
         if (!this.parties.battles.flow(e.getBlock().getLocation(), e.getToBlock().getLocation())) {
            e.setCancelled(true);
         }
      } else {
         if (this.worlds.crystalFfaBlock(e.getBlock().getLocation()) && this.worlds.crystalFfaBlock(e.getToBlock().getLocation())) {
            this.worlds.recordCrystalChange(e.getToBlock().getLocation());
         } else {
            if (this.games != null) {
               this.games.flow(e);
            }

            this.worlds.recordArenaChange(e.getToBlock().getLocation());
            boolean allow = false;

            for (int i = 0; i < this.worlds.arenaCount(); i++) {
               if (this.worlds.insideArena(e.getBlock().getLocation(), i) && this.worlds.insideArena(e.getToBlock().getLocation(), i)) {
                  allow = true;
                  break;
               }
            }

            if (!allow) {
               e.setCancelled(true);
            }
         }
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void ignite(BlockIgniteEvent e) {
      if (this.inArcade(e.getBlock().getLocation())) {
         return;
      }

      if (e.getPlayer() == null || !this.worlds.cartArena(e.getBlock().getLocation()) || !this.building(e.getPlayer(), e.getBlock().getLocation())) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void burn(BlockBurnEvent e) {
      if (this.inArcade(e.getBlock().getLocation())) {
         return;
      }

      e.setCancelled(true);
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void explode(EntityExplodeEvent e) {
      if (this.inArcade(e.getLocation())) {
         return;
      }

      for (Block block : e.blockList()) {
         this.worlds.recordArenaChange(block.getLocation());
      }

      if ((this.games == null || !this.games.explode(e)) && (this.parties == null || !this.parties.battles.explode(e))) {
         for (String kit : this.ffa.kits()) {
            if (this.worlds.insideFfa(e.getLocation(), kit)) {
               if ("crystal".equals(kit)) {
                  e.blockList().removeIf(blockx -> !this.worlds.crystalFfaBlock(blockx.getLocation()));

                  for (Block block : e.blockList()) {
                     this.worlds.recordCrystalChange(block.getLocation());
                  }
               } else {
                  e.blockList().clear();
               }

               e.setYield(0.0F);
               return;
            }
         }

         int arena = -1;

         for (int i = 0; i < this.worlds.arenaCount(); i++) {
            if (this.worlds.insideArena(e.getLocation(), i)) {
               arena = i;
               break;
            }
         }

         if (arena < 0) {
            e.setCancelled(true);
         } else {
            int index = arena;
            e.blockList().removeIf(blockx -> !this.worlds.insideArena(blockx.getLocation(), index));
            e.setYield(0.0F);
         }
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void blockExplosion(BlockExplodeEvent e) {
      if (this.inArcade(e.getBlock().getLocation())) {
         return;
      }

      this.worlds.recordArenaChange(e.getBlock().getLocation());

      for (Block block : e.blockList()) {
         this.worlds.recordArenaChange(block.getLocation());
      }

      Location at = e.getBlock().getLocation();
      if (!this.worlds.crystalFfaBlock(at)) {
         for (int i = 0; i < this.worlds.arenaCount(); i++) {
            if (this.worlds.insideArena(at, i)) {
               int arena = i;
               e.blockList().removeIf(blockx -> !this.worlds.insideArena(blockx.getLocation(), arena));
               e.setYield(0.0F);
               return;
            }
         }

         e.setCancelled(true);
      } else {
         e.blockList().removeIf(blockx -> !this.worlds.crystalFfaBlock(blockx.getLocation()));
         this.worlds.recordCrystalChange(at);

         for (Block block : e.blockList()) {
            this.worlds.recordCrystalChange(block.getLocation());
         }

         e.setYield(0.0F);
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void fallingBlock(EntityChangeBlockEvent e) {
      if (this.inArcade(e.getBlock().getLocation())) {
         return;
      }

      if (this.worlds.crystalFfaBlock(e.getBlock().getLocation())) {
         this.worlds.recordCrystalChange(e.getBlock().getLocation());
      }

      if (e.getEntity() instanceof FallingBlock) {
         this.worlds.recordArenaChange(e.getBlock().getLocation());
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void weather(WeatherChangeEvent e) {
      if (e.toWeatherState()) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void creatures(CreatureSpawnEvent e) {
      if (this.inArcade(e.getLocation())) {
         return;
      }

      if ((this.games == null || !this.games.isSpawning() || e.getSpawnReason() != SpawnReason.CUSTOM)
         && (
            (this.npcs == null || !this.npcs.isSpawning()) && (this.bots == null || !this.bots.isSpawning()) && !LobbyHolograms.spawning
               || e.getSpawnReason() != SpawnReason.CUSTOM
         )) {
         e.setCancelled(true);
      }
   }

   @EventHandler(
      priority = EventPriority.MONITOR,
      ignoreCancelled = true
   )
   public void groundItem(ItemSpawnEvent e) {
      if (this.inArcade(e.getLocation())) {
         return;
      }

      if (this.worlds != null) {
         this.worlds.trackGroundItem(e.getEntity());
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void drop(PlayerDropItemEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      e.setCancelled(true);
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void pickup(PlayerPickupItemEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      if (!this.ownTrident(e)) {
         if ((this.parties == null || !this.parties.battles.pickup(e)) && (this.games == null || !this.games.pickup(e))) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void dig(BlockDamageEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      if (this.games != null) {
         this.games.dig(e);
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void shoot(EntityShootBowEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      if (this.games != null) {
         this.games.shoot(e);
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void projectileHit(ProjectileHitEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      if (this.games != null) {
         this.games.projectileHit(e);
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void projectile(ProjectileLaunchEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      if (e.getEntity().getShooter() instanceof Player) {
         Player p = (Player)e.getEntity().getShooter();
         MatchManager.Match m = this.matches.match(p.getUniqueId());
         if ((this.parties == null || !this.parties.battles.active(p))
            && (this.bots == null || !this.bots.active(p))
            && !this.ffa.contains(p.getUniqueId())
            && (m == null || !m.active || m.ended)) {
            e.setCancelled(true);
         }
      }
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void splash(PotionSplashEvent e) {
      if (this.inArcade(e.getEntity())) {
         return;
      }

      Player source = this.attacker(e.getPotion());

      for (LivingEntity entity : e.getAffectedEntities()) {
         if (source != null && this.bots != null && this.bots.contains(source.getUniqueId())) {
            if (!this.bots.splash(source, entity)) {
               e.setIntensity(entity, 0.0);
            }
         } else if (entity instanceof Player && source != null) {
            MatchManager.Match m = this.matches.match(source.getUniqueId());
            boolean allowed = m != null && m.active && this.matches.match(entity.getUniqueId()) == m;
            if (this.parties != null && this.parties.battles.splash(source, (Player)entity)) {
               allowed = true;
            }

            if (this.ffa.contains(source.getUniqueId()) && this.ffa.contains(entity.getUniqueId())) {
               allowed = Objects.equals(this.ffa.kit(source.getUniqueId()), this.ffa.kit(entity.getUniqueId()));
            }

            if (!allowed) {
               e.setIntensity(entity, 0.0);
            }
         } else {
            e.setIntensity(entity, 0.0);
         }
      }
   }

   @EventHandler
   public void interact(PlayerInteractEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      if ((this.parties == null || !this.parties.battles.interact(e)) && (this.games == null || !this.games.interact(e))) {
         Player p = e.getPlayer();
         UUID id = p.getUniqueId();
         MatchManager.Match m = this.matches.match(id);
         boolean botDuel = this.bots != null && this.bots.contains(id);
         String fightKit = m != null ? m.kit : (botDuel ? this.bots.kit(id) : null);
         if (botDuel && !this.bots.active(p)) {
            e.setCancelled(true);
         } else if (m == null && !this.ffa.contains(id) && !botDuel) {
            e.setCancelled(true);
            if (!this.matches.isWatching(id) && (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK)) {
               ItemStack held = e.getItem();
               if (held != null) {
                  long now = System.currentTimeMillis();
                  Long last = this.lastItemUse.get(id);
                  if (last == null || now - last >= 250L) {
                     this.lastItemUse.put(id, now);
                     if (held.getType() == Material.COMPASS) {
                        this.menus.ranks(p);
                     } else if (held.getType() == Material.BOOK) {
                        this.menus.books(p);
                     } else if (held.getType() == Material.DIAMOND_SWORD) {
                        this.menus.queue(p, false);
                     } else if (held.getType() == Material.IRON_SWORD) {
                        this.menus.queue(p, true);
                     } else if (held.getType() == Material.NETHER_STAR) {
                        this.menus.games(p);
                     } else if (held.getType() == Material.NAME_TAG) {
                        this.openParty(p);
                     } else if (held.getType() == Material.EMERALD && this.arcade != null) {
                        this.arcade.menu(p);
                     }
                  }
               }
            }
         } else if (m == null || m.active && !m.ended) {
            ItemStack soup = e.getItem();
            if (fightKit == null
               || !"soup".equals(fightKit)
               || soup == null
               || soup.getType() != KitRegistry.material("MUSHROOM_STEW", "MUSHROOM_SOUP")
               || e.getAction() != Action.RIGHT_CLICK_AIR && e.getAction() != Action.RIGHT_CLICK_BLOCK) {
               ItemStack held = e.getItem();
               Location target = e.getClickedBlock() == null ? null : e.getClickedBlock().getRelative(e.getBlockFace()).getLocation();
               if (held != null && held.getType().name().equals("END_CRYSTAL")) {
                  boolean allowed = target != null
                     && (
                        this.ffa.contains(id)
                           ? this.ffa.allowsCrystal(p, target)
                           : fightKit != null && this.kits.crystalKit(fightKit) && this.building(p, target)
                     );
                  if (!allowed) {
                     e.setCancelled(true);
                  }
               } else if (e.getClickedBlock() != null && !this.building(p, target)) {
                  e.setUseInteractedBlock(Result.DENY);
                  if (held != null
                     && this.usableCombatItem(held.getType())
                     && (e.getAction() == Action.RIGHT_CLICK_AIR || e.getAction() == Action.RIGHT_CLICK_BLOCK)) {
                     e.setUseItemInHand(Result.ALLOW);
                  }
               }
            } else {
               e.setCancelled(true);
               if (p.getHealth() < p.getMaxHealth()) {
                  p.setHealth(Math.min(p.getMaxHealth(), p.getHealth() + 7.0));
                  p.setItemInHand(new ItemStack(Material.BOWL));
               }
            }
         } else {
            e.setCancelled(true);
         }
      }
   }

   private boolean usableCombatItem(Material type) {
      String name = type.name();
      return name.endsWith("SWORD")
         || name.contains("POTION")
         || Arrays.asList(
               "BOW",
               "CROSSBOW",
               "TRIDENT",
               "SHIELD",
               "FISHING_ROD",
               "ENDER_PEARL",
               "EXPERIENCE_BOTTLE",
               "EXP_BOTTLE",
               "GOLDEN_APPLE",
               "ENCHANTED_GOLDEN_APPLE",
               "COOKED_BEEF",
               "COOKED_PORKCHOP",
               "GRILLED_PORK"
            )
            .contains(name);
   }

   @EventHandler
   public void interactEntity(PlayerInteractEntityEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      if (this.games != null && this.games.interactEntity(e.getPlayer(), e.getRightClicked())) {
         e.setCancelled(true);
      } else if (this.npcs != null && this.npcs.click(e.getPlayer(), e.getRightClicked())) {
         e.setCancelled(true);
      }
   }

   @EventHandler
   public void interactAtEntity(PlayerInteractAtEntityEvent e) {
      if (this.inArcade(e.getPlayer())) {
         return;
      }

      this.interactEntity(e);
   }

   @EventHandler(
      ignoreCancelled = true
   )
   public void npcChunkUnload(ChunkUnloadEvent e) {
      if (this.npcs != null && this.npcs.anchorsChunk(e.getChunk()) && e instanceof Cancellable) {
         e.setCancelled(true);
      }
   }

   @EventHandler
   public void click(InventoryClickEvent e) {
      if (this.inArcade(e.getWhoClicked()) || this.arcade != null && this.arcade.ownsMenu(e.getInventory()) || e.getInventory().getHolder() instanceof TeamQueues.Menu) {
         return;
      }

      if (e.getWhoClicked() instanceof Player
         && (this.games == null || !this.games.click(e))
         && !this.editor.handleClick(e)
         && !this.menus.click(e)
         && (this.parties == null || !this.parties.battles.active((Player)e.getWhoClicked()))
         && (this.bots == null || !(e.getWhoClicked() instanceof Player) || !this.bots.active((Player)e.getWhoClicked()))) {
         UUID id = e.getWhoClicked().getUniqueId();
         if (!this.ffa.contains(id)) {
            MatchManager.Match m = this.matches.match(id);
            if (m == null || !m.active || m.ended) {
               e.setCancelled(true);
            }
         }
      }
   }

   @EventHandler
   public void drag(InventoryDragEvent e) {
      if (this.inArcade(e.getWhoClicked()) || this.arcade != null && this.arcade.ownsMenu(e.getInventory()) || e.getInventory().getHolder() instanceof TeamQueues.Menu) {
         return;
      }

      if ((this.parties == null || !(e.getWhoClicked() instanceof Player) || !this.parties.battles.active((Player)e.getWhoClicked()))
         && (this.games == null || !this.games.drag(e))
         && !this.editor.handleDrag(e)
         && !this.menus.drag(e)
         && (this.bots == null || !(e.getWhoClicked() instanceof Player) || !this.bots.active((Player)e.getWhoClicked()))) {
         UUID id = e.getWhoClicked().getUniqueId();
         if (!this.ffa.contains(id)) {
            MatchManager.Match m = this.matches.match(id);
            if (m == null || !m.active || m.ended) {
               e.setCancelled(true);
            }
         }
      }
   }

   @EventHandler
   public void close(InventoryCloseEvent e) {
      this.editor.close(e);
   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void command(PlayerCommandPreprocessEvent e) {
      UUID id = e.getPlayer().getUniqueId();
      if (this.arcade != null && this.arcade.inGame(id) && !e.getPlayer().hasPermission("nexuspvp.command.bypass")) {
         if (!this.arcade.allowsCommand(e.getMessage())) {
            e.setCancelled(true);
            this.tell(e.getPlayer(), "Oyun sırasında bu komut kullanılamaz. Çıkmak için §b/leave");
         }

         return;
      }

      if ((this.matches.view(id) != null || this.ffa.contains(id) || this.parties != null && this.parties.battles.contains(id))
         && !e.getPlayer().hasPermission("nexuspvp.command.bypass")) {
         String[] parts = e.getMessage().substring(1).toLowerCase(Locale.ROOT).split("\\s+");
         String raw = parts[0];
         if (raw.contains(":")) {
            raw = raw.substring(raw.indexOf(58) + 1);
         }

         boolean allowed = COMBAT_COMMANDS.contains(raw);
         PluginCommand managed = this.getServer().getPluginCommand(raw);
         if (managed != null && managed.getPlugin() == this && COMMANDS.contains(managed.getName())) {
            allowed = true;
         }

         if (Arrays.asList("tournament", "turnuva", "ffa").contains(raw)
            && parts.length == 2
            && Arrays.asList("leave", "ayril", "status", "durum").contains(parts[1])) {
            allowed = true;
         }

         if (!allowed) {
            e.setCancelled(true);
            this.tell(e.getPlayer(), "Bu komut maç sırasında kullanılamaz. Oyun değiştirmek için /pvp veya /ffa kullanabilirsin.");
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH,
      ignoreCancelled = true
   )
   public void chat(AsyncPlayerChatEvent e) {
      if (this.menus != null && this.menus.roundChat(e.getPlayer(), e.getMessage())) {
         e.setCancelled(true);
      } else if (this.parties != null && this.parties.chat(e.getPlayer(), e.getMessage())) {
         e.setCancelled(true);
      } else {
         long now = System.currentTimeMillis();
         Long last = this.lastChat.put(e.getPlayer().getUniqueId(), now);
         if (last != null && now - last < 1500L) {
            e.setCancelled(true);
         } else {
            e.setMessage(ChatColor.stripColor(e.getMessage()));
            String level = this.arcade == null ? "" : this.arcade.chatTag(e.getPlayer().getUniqueId());
            e.setFormat("§8[§b" + (this.modern ? "Modern" : "Legacy") + "§8] " + level + "§f%1$s §8» §7%2$s");
         }
      }
   }
}
