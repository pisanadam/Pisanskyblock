package tr.pisan.strike;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.HoverEvent;
import net.md_5.bungee.api.chat.TextComponent;
import net.md_5.bungee.api.chat.ClickEvent.Action;
import net.md_5.bungee.api.chat.hover.content.Content;
import net.md_5.bungee.api.chat.hover.content.Text;
import org.bukkit.Bukkit;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.GameRule;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.FoodLevelChangeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.InventoryType.SlotType;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.event.weather.WeatherChangeEvent;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;

public final class StrikePlugin extends JavaPlugin implements Listener {
   World world;
   Location lobby;
   NamespacedKey KEY_W;
   NamespacedKey KEY_UID;
   NamespacedKey KEY_UI;
   final Map<UUID, StrikePlugin.Party> partyOf = new HashMap<>();
   final Map<UUID, Set<UUID>> invites = new HashMap<>();
   final Map<UUID, Game> gameOf = new HashMap<>();
   final List<Game> games = new ArrayList<>();
   final Set<Integer> slots = new HashSet<>();
   Ranked ranked;
   static final int MAX_PARTY = 10;
   final Set<UUID> webVerified = new HashSet<>();
   static final List<Material> ITEMS = new ArrayList<>();

   public void onEnable() {
      MobileGuard.install(this);
      this.saveDefaultConfig();
      if (PackHttp.install(this)) {
         this.getLogger().info("Paket HTTP sunucusu oyun portunda hazir (plugins/PisanStrike/packs/).");
      }
      this.KEY_W = new NamespacedKey(this, "weapon");
      this.KEY_UID = new NamespacedKey(this, "uid");
      this.KEY_UI = new NamespacedKey(this, "ui");
      this.anim = new Anim(this);
      this.casings = new Casings(this);
      this.modGuns = new ModGuns(this);
      this.world = new WorldCreator("pisan_strike").generator(new ChunkGenerator() {
      }).createWorld();
      this.world.setGameRule(GameRule.DO_DAYLIGHT_CYCLE, false);
      this.world.setGameRule(GameRule.DO_WEATHER_CYCLE, false);
      this.world.setGameRule(GameRule.DO_MOB_SPAWNING, false);
      this.world.setGameRule(GameRule.NATURAL_REGENERATION, false);
      this.world.setGameRule(GameRule.DO_FIRE_TICK, false);
      this.world.setGameRule(GameRule.ANNOUNCE_ADVANCEMENTS, false);
      this.world.setGameRule(GameRule.DO_IMMEDIATE_RESPAWN, true);
      this.world.setGameRule(GameRule.SHOW_DEATH_MESSAGES, false);
      this.world.setGameRule(GameRule.KEEP_INVENTORY, true);
      this.world.setGameRule(GameRule.FALL_DAMAGE, true);
      this.world.setTime(6000L);
      this.world.setDifficulty(Difficulty.EASY);
      this.world.setPVP(true);
      this.lobby = new Location(this.world, 0.5, 65.0, 0.5, 180.0F, 0.0F);
      this.buildLobby();
      Bukkit.getPluginManager().registerEvents(this, this);
      Bukkit.getScheduler().runTaskTimer(this, () -> {
         for (Game var2x : new ArrayList<>(this.games)) {
            var2x.tick();
         }
      }, 1L, 1L);
      this.ranked = new Ranked(this);
      Bukkit.getScheduler().runTaskTimer(this, () -> {
         this.lobbyHud();
         this.ranked.hud();
      }, 20L, 40L);
      this.startWebChannel();

      for (Player var2 : Bukkit.getOnlinePlayers()) {
         this.toLobby(var2);
      }

      this.getLogger().info("Pisan Strike hazır: " + StrikeMap.ALL.size() + " harita, " + Weapon.ALL.size() + " silah ve ekipman.");
   }

   public void onDisable() {
      PackHttp.uninstall();
      for (Game var2 : new ArrayList<>(this.games)) {
         var2.end("sunucu kapanıyor");
      }
      if (this.casings != null) {
         this.casings.clear(null);
      }
   }

   void buildLobby() {
      byte var1 = 12;
      byte var2 = 64;

      for (int var3 = -var1; var3 <= var1; var3++) {
         for (int var4 = -var1; var4 <= var1; var4++) {
            boolean var5 = Math.abs(var3) == var1 || Math.abs(var4) == var1;
            this.world.getBlockAt(var3, var2, var4).setType((var3 + var4) % 2 == 0 ? Material.POLISHED_BLACKSTONE : Material.POLISHED_DEEPSLATE, false);

            for (int var6 = 1; var6 <= 5; var6++) {
               this.world
                  .getBlockAt(var3, var2 + var6, var4)
                  .setType(var5 ? (var6 == 1 ? Material.ORANGE_CONCRETE : (var6 == 5 ? Material.CYAN_CONCRETE : Material.TINTED_GLASS)) : Material.AIR, false);
            }

            this.world.getBlockAt(var3, var2 + 6, var4).setType(Material.BARRIER, false);
         }
      }

      for (int var7 = -2; var7 <= 2; var7++) {
         for (int var8 = -2; var8 <= 2; var8++) {
            this.world
               .getBlockAt(var7, var2, var8)
               .setType(Math.abs(var7) != 2 && Math.abs(var8) != 2 ? Material.SEA_LANTERN : Material.ORANGE_CONCRETE, false);
         }
      }

      this.world.setSpawnLocation(0, 65, 0);
   }

   void toLobby(Player var1) {
      Game var2 = this.gameOf.remove(var1.getUniqueId());
      if (var2 != null) {
         var2.leave(var1);
      }

      this.resetPlayer(var1);
      var1.teleport(this.lobby);
      var1.setGameMode(GameMode.ADVENTURE);
      var1.setScoreboard(Bukkit.getScoreboardManager().getMainScoreboard());
      var1.getInventory()
         .setItem(
            0,
            this.ui(Material.NETHER_STAR, "party", "§6§lParti Menüsü §7(sağ tık)", "§7Parti kur, arkadaşlarını davet et,", "§7harita ve mod seçip maçı başlat.")
         );
      var1.getInventory().setItem(2, this.ui(Material.DIAMOND, "ranked", "§b§lDereceli §7(sağ tık)", "§71v1 · 2v2 · 3v3 · 4v4 · 5v5", "§7Kuyruğa gir, ELO kazan, rütbe atla."));
      var1.getInventory().setItem(4, this.ui(Material.BOOK, "help", "§e§lNasıl oynanır §7(sağ tık)"));
      var1.getInventory().setItem(8, this.ui(Material.DIAMOND_SWORD, "quick", "§b§lHızlı Maç §7(sağ tık)", "§71v1 · 2v2 · 3v3 · 4v4 · 5v5", "§7Dereceliyle aynı kuyruk, ELO değişmez."));
   }

   void resetPlayer(Player var1) {
      var1.getInventory().clear();

      for (PotionEffect var3 : var1.getActivePotionEffects()) {
         var1.removePotionEffect(var3.getType());
      }

      var1.setHealth(20.0);
      var1.setFoodLevel(20);
      var1.setSaturation(20.0F);
      var1.setFireTicks(0);
      var1.setFallDistance(0.0F);
      var1.setWalkSpeed(0.2F);
      for (org.bukkit.attribute.Attribute a : new org.bukkit.attribute.Attribute[]{org.bukkit.attribute.Attribute.BLOCK_INTERACTION_RANGE, org.bukkit.attribute.Attribute.BLOCK_BREAK_SPEED}) {
         org.bukkit.attribute.AttributeInstance r = var1.getAttribute(a);
         if (r != null) {
            r.setBaseValue(r.getDefaultValue());
         }
      }
      var1.setExp(0.0F);
      var1.setLevel(0);
   }

   void lobbyHud() {
      for (Player var2 : Bukkit.getOnlinePlayers()) {
         if (!this.gameOf.containsKey(var2.getUniqueId())) {
            StrikePlugin.Party var3 = this.partyOf.get(var2.getUniqueId());
            String var4 = var3 == null
               ? "§7Partin yok · §fParti Menüsü§7 ile kur"
               : "§6Parti §f"
                  + var3.members.size()
                  + " kişi §7· "
                  + modeName(var3.mode)
                  + " · "
                  + StrikeMap.ALL.get(var3.map).name
                  + (var3.leader.equals(var2.getUniqueId()) ? " §a(lider)" : "");
            var2.spigot().sendMessage(ChatMessageType.ACTION_BAR, TextComponent.fromLegacyText(var4));
            if (var2.getLocation().getY() < 50.0 && var2.getWorld() == this.world) {
               var2.teleport(this.lobby);
            }
         }
      }
   }

   static String modeName(Game.Mode var0) {
      return switch (var0) {
         case COMP -> "Rekabetçi (bomba)";
         case DUEL -> "1v1 Düello";
         case DM -> "Ölüm maçı";
      };
   }

   ItemStack item(Weapon var1, String var2) {
      ItemStack var3 = new ItemStack(var1.item);
      ItemMeta var4 = var3.getItemMeta();
      var4.setDisplayName("§f" + var1.name);
      ArrayList var5 = new ArrayList();
      if (var1.gun()) {
         var5.add("§7Hasar §f" + (int)var1.damage + (var1.pellets > 1 ? "×" + var1.pellets : "") + "  §7Şarjör §f" + var1.mag + "/" + var1.reserve);
         var5.add("§7Atış hızı §f" + var1.rpm + "/dk  §7Zırh delme §f%" + Math.round(var1.armorPen * 100.0));
         var5.add("§8Sağ tık: ateş · F ya da Q: şarjör" + (var1.scope ? " · Sol tık: dürbün" : ""));
      } else if (var1.grenade()) {
         var5.add("§8Sağ tık: fırlat");
      } else if (var1.kind == Weapon.Kind.KNIFE) {
         var5.add("§8Sol tık: kes · Sağ tık: sapla (arkadan öldürür)");
      } else if (var1.kind == Weapon.Kind.BOMB) {
         var5.add("§8Bölgede sağ tıkı basılı tut: kur");
      } else if (var1.kind == Weapon.Kind.TASER) {
         var5.add("§8Sağ tık: yakın mesafede tek atış");
      }

      var4.setLore(var5);
      var4.setCustomModelData(var1.model);
      var4.setUnbreakable(true);
      var4.addItemFlags(new ItemFlag[]{ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_UNBREAKABLE, ItemFlag.HIDE_ENCHANTS});
      var4.getPersistentDataContainer().set(this.KEY_W, PersistentDataType.STRING, var1.id);
      if (var2 != null) {
         var4.getPersistentDataContainer().set(this.KEY_UID, PersistentDataType.STRING, var2);
      }

      var3.setItemMeta(var4);
      if (var1.gun() || var1.kind == Weapon.Kind.KNIFE) {
         // bekleme suresi (sarjor/cekme animasyonu) sadece bu esyada gorunsun, diger silahlarda degil
         var3.setData(io.papermc.paper.datacomponent.DataComponentTypes.USE_COOLDOWN,
            io.papermc.paper.datacomponent.item.UseCooldown.useCooldown(0.05F)
               .cooldownGroup(net.kyori.adventure.key.Key.key("pisanstrike", var2 == null ? "knife" : "w" + var2.replace("-", ""))).build());
      }
      if (var1.gun()) {
         // vanilla vurus sallamasi gercek paketteki elleri ekranin ortasina savururdu (1.21.11+ istemciler uyar)
         noSwing(var3);
      }

      return var3;
   }

   private static void noSwing(ItemStack it) {
      var none = io.papermc.paper.datacomponent.item.SwingAnimation.swingAnimation().type(io.papermc.paper.datacomponent.item.SwingAnimation.Animation.NONE).build();
      it.setData(io.papermc.paper.datacomponent.DataComponentTypes.ATTACK_ANIMATION, none);
      it.setData(io.papermc.paper.datacomponent.DataComponentTypes.INTERACT_ANIMATION, none);
   }

   ItemStack shopItem() {
      return this.ui(Material.EMERALD, "shop", "§a§lMarket §7(sağ tık)", "§7Silah, zırh ve bomba al.");
   }

   ItemStack ui(Material var1, String var2, String var3, String... var4) {
      ItemStack var5 = new ItemStack(var1);
      ItemMeta var6 = var5.getItemMeta();
      var6.setDisplayName(var3);
      var6.setLore(Arrays.asList(var4));
      var6.addItemFlags(new ItemFlag[]{ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_ADDITIONAL_TOOLTIP});
      var6.getPersistentDataContainer().set(this.KEY_UI, PersistentDataType.STRING, var2);
      var5.setItemMeta(var6);
      return var5;
   }

   Weapon weaponOf(ItemStack var1) {
      return var1 != null && var1.hasItemMeta()
         ? Weapon.get((String)var1.getItemMeta().getPersistentDataContainer().get(this.KEY_W, PersistentDataType.STRING))
         : null;
   }

   String uidOf(ItemStack var1) {
      return var1 != null && var1.hasItemMeta() ? (String)var1.getItemMeta().getPersistentDataContainer().get(this.KEY_UID, PersistentDataType.STRING) : null;
   }

   String uiOf(ItemStack var1) {
      return var1 != null && var1.hasItemMeta() ? (String)var1.getItemMeta().getPersistentDataContainer().get(this.KEY_UI, PersistentDataType.STRING) : null;
   }

   static boolean bothTeams(Map<UUID, Integer> m) {
      return m.containsValue(0) && m.containsValue(1);
   }

   void startGame(Player var1, StrikePlugin.Party var2) {
      if (var2.game != null) {
         var1.sendMessage("§cPartin zaten oyunda.");
      } else {
         ArrayList<Player> var3 = new ArrayList<>();

         for (UUID var5 : var2.members) {
            Player var6 = Bukkit.getPlayer(var5);
            if (var6 != null && !this.gameOf.containsKey(var5)) {
               var3.add(var6);
            }
         }

         Game.Mode var10 = var2.mode;
         if (var2.bots && var3.isEmpty()) {
            var1.sendMessage("§cMaç için çevrimiçi oyuncu yok.");
         } else if (!var2.bots && var3.size() < 2) {
            var1.sendMessage("§cMaç için en az 2 kişi gerekli. §7Parti Menüsü → Davet et. §7(ya da §e/botstrike §7ile botlarla oyna)");
         } else if (!var2.bots && var10 != Game.Mode.DM && !bothTeams(this.resolveTeams(var2, var3))) {
            var1.sendMessage("§cHer takımda en az 1 kişi olmalı. §7Parti Menüsü → Takımlar.");
         } else {
            StrikeMap var11 = StrikeMap.ALL.get(var2.map);
            if (var11 == null) {
               var11 = StrikeMap.ALL.get("col");
            }

            if (var11.duel && var10 == Game.Mode.COMP) {
               var11 = StrikeMap.ALL.get("col");
            }

            int var12 = 0;

            while (this.slots.contains(var12)) {
               var12++;
            }

            this.slots.add(var12);
            Game var7 = new Game(this, var2, var10, var11, var12);
            var7.preset = var10 == Game.Mode.DM ? null : this.resolveTeams(var2, var3);
            if (var2.bots && var7.preset != null) {
               int var13x = var2.botSize;
               int[] var14x = new int[2];
               for (Map.Entry<UUID, Integer> var15x : var7.preset.entrySet()) {
                  int var16x = var15x.getValue();
                  if (var14x[var16x] >= var13x && var14x[1 - var16x] < var13x) {
                     var16x = 1 - var16x;
                     var15x.setValue(var16x);
                  }

                  var14x[var16x]++;
               }
            }
            for (Player var9x : var3) {
               this.ranked.remove(var9x.getUniqueId());
            }

            if (var2.ranked > 0) {
               var2.team.clear();
               var2.team.putAll(var7.preset);
            }
            var2.game = var7;
            this.games.add(var7);

            for (Player var9 : var3) {
               this.gameOf.put(var9.getUniqueId(), var7);
            }

            var7.start(var3);
         }
      }
   }

   void gameOver(Game var1) {
      this.games.remove(var1);
      this.slots.remove(var1.slot);
      if (var1.party.game == var1) {
         var1.party.game = null;
      }

      this.gameOf.values().removeIf(var1x -> var1x == var1);
   }

   StrikePlugin.Party create(Player var1) {
      StrikePlugin.Party var2 = this.partyOf.get(var1.getUniqueId());
      if (var2 != null) {
         return var2;
      } else {
         var2 = new StrikePlugin.Party(var1.getUniqueId());
         this.partyOf.put(var1.getUniqueId(), var2);
         var1.sendMessage("§aParti kuruldu. §7Parti Menüsü → §fDavet et §7ile arkadaşlarını çağır.");
         return var2;
      }
   }

   void invite(Player var1, Player var2) {
      StrikePlugin.Party var3 = this.create(var1);
      if (!var3.leader.equals(var1.getUniqueId())) {
         var1.sendMessage("§cSadece parti lideri davet edebilir.");
      } else if (var3.members.size() >= MAX_PARTY) {
         var1.sendMessage("§cParti dolu (en fazla " + MAX_PARTY + " kişi).");
      } else if (!var2.equals(var1) && !var3.members.contains(var2.getUniqueId())) {
         this.invites.computeIfAbsent(var2.getUniqueId(), var0 -> new LinkedHashSet<>()).add(var1.getUniqueId());
         var1.sendMessage("§a" + var2.getName() + " davet edildi.");
         TextComponent var4 = new TextComponent("§6" + var1.getName() + " §eseni partisine çağırıyor. ");
         TextComponent var5 = new TextComponent("§a§l[KATIL]");
         var5.setClickEvent(new ClickEvent(Action.RUN_COMMAND, "/parti kabul " + var1.getName()));
         var5.setHoverEvent(new HoverEvent(net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT, new Content[]{new Text("Partiye katıl")}));
         var4.addExtra(var5);
         var2.spigot().sendMessage(var4);
         var2.sendMessage("§7(ya da Parti Menüsü → Davetler)");
         var2.playSound(var2.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0F, 1.5F);
      }
   }

   void accept(Player var1, Player var2) {
      Set var3 = this.invites.get(var1.getUniqueId());
      if (var3 != null && var3.contains(var2.getUniqueId())) {
         StrikePlugin.Party var4 = this.partyOf.get(var2.getUniqueId());
         if (var4 != null && var4.leader.equals(var2.getUniqueId()) && var4.members.size() >= MAX_PARTY) {
            var1.sendMessage("§cParti dolu (en fazla " + MAX_PARTY + " kişi).");
         } else if (var4 != null && var4.leader.equals(var2.getUniqueId())) {
            this.ranked.remove(var1.getUniqueId());
            this.leaveParty(var1, false);
            var3.remove(var2.getUniqueId());
            var4.members.add(var1.getUniqueId());
            this.partyOf.put(var1.getUniqueId(), var4);
            this.partySay(var4, "§a" + var1.getName() + " partiye katıldı.");
         } else {
            var1.sendMessage("§cO parti artık yok.");
            var3.remove(var2.getUniqueId());
         }
      } else {
         var1.sendMessage("§cBu kişiden davetin yok.");
      }
   }

   void leaveParty(Player var1, boolean var2) {
      StrikePlugin.Party var3 = this.partyOf.remove(var1.getUniqueId());
      if (var3 != null) {
         var3.members.remove(var1.getUniqueId());
         var3.team.remove(var1.getUniqueId());
         if (var2) {
            var1.sendMessage("§7Partiden ayrıldın.");
         }

         if (!var3.members.isEmpty()) {
            if (var3.leader.equals(var1.getUniqueId())) {
               var3.leader = var3.members.iterator().next();
               Player var4 = Bukkit.getPlayer(var3.leader);
               this.partySay(var3, "§e" + (var4 != null ? var4.getName() : "?") + " artık parti lideri.");
            }

            this.partySay(var3, "§7" + var1.getName() + " partiden ayrıldı.");
         }
      }
   }

   void partySay(StrikePlugin.Party var1, String var2) {
      for (UUID var4 : var1.members) {
         Player var5 = Bukkit.getPlayer(var4);
         if (var5 != null) {
            var5.sendMessage("§6[Parti] §r" + var2);
         }
      }
   }

   Inventory menu(String var1, int var2, int var3, String var4) {
      // Kaynak paketindeki ozel arka plan (satir sayisina gore) + renkli baslik. Paket yoksa
      // ozel karakterler gorunmez, sadece baslik kalir.
      int rows = Math.max(3, Math.min(6, var3 / 9));
      String glyph = String.valueOf((char) ('\ue000' + (rows - 2)));
      // arka plan ve baslik kardes bilesen: baslik ozel yazi tipini miras almasin
      net.kyori.adventure.text.Component title = net.kyori.adventure.text.Component.text()
         .append(net.kyori.adventure.text.Component.text("\uf808" + glyph + "\uf8b1")
            .font(net.kyori.adventure.key.Key.key("pisanstrike", "menu"))
            .color(net.kyori.adventure.text.format.NamedTextColor.WHITE))
         .append(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(" " + var4)
            .font(net.kyori.adventure.key.Key.key("minecraft", "default")))
         .build();
      return this.menuC(var1, var2, var3, title);
   }

   static String teamTag(StrikePlugin.Party p, UUID id) {
      Integer t = p.team.get(id);
      return t == null ? "§7[Oto] " : (t == 0 ? "§6[Takım 1] " : "§b[Takım 2] ");
   }

   /** Partideki cevrimici uyeleri takimlara dagitir. Secilmeyenler kalabaligi az olan takima gider. */
   Map<UUID, Integer> resolveTeams(StrikePlugin.Party p, List<Player> players) {
      Map<UUID, Integer> out = new HashMap<>();
      int[] cnt = new int[2];
      List<Player> auto = new ArrayList<>();
      for (Player pl : players) {
         Integer t = p.team.get(pl.getUniqueId());
         if (t == null) {
            auto.add(pl);
         } else {
            out.put(pl.getUniqueId(), t);
            cnt[t]++;
         }
      }

      Collections.shuffle(auto);
      for (Player pl : auto) {
         int t = cnt[0] <= cnt[1] ? 0 : 1;
         out.put(pl.getUniqueId(), t);
         cnt[t]++;
      }

      return out;
   }

   List<Player> onlineMembers(StrikePlugin.Party p) {
      List<Player> l = new ArrayList<>();
      for (UUID id : p.members) {
         Player pl = Bukkit.getPlayer(id);
         if (pl != null && !this.gameOf.containsKey(id)) {
            l.add(pl);
         }
      }

      return l;
   }

   String lineup(StrikePlugin.Party p) {
      if (p.mode == Game.Mode.DM) {
         return p.members.size() + " kişi herkes herkese";
      }

      Map<UUID, Integer> r = this.resolveTeams(p, this.onlineMembers(p));
      int a = 0;
      int b = 0;
      for (int t : r.values()) {
         if (t == 0) {
            a++;
         } else {
            b++;
         }
      }

      return a + "v" + b;
   }

   void openTeams(Player pl) {
      StrikePlugin.Party p = this.partyOf.get(pl.getUniqueId());
      if (p == null) {
         this.openParty(pl);
         return;
      }

      boolean lead = p.leader.equals(pl.getUniqueId());
      Inventory inv = this.menu("teams", 0, 36, "§6Takımlar · " + this.lineup(p));
      int i = 0;
      for (UUID id : p.members) {
         Player m = Bukkit.getPlayer(id);
         ItemStack head = new ItemStack(Material.PLAYER_HEAD);
         SkullMeta sm = (SkullMeta) head.getItemMeta();
         sm.setOwningPlayer(Bukkit.getOfflinePlayer(id));
         sm.setDisplayName(teamTag(p, id) + "§f" + (m != null ? m.getName() : "?"));
         sm.setLore(lead ? List.of("§7Sol tık: Takım 1 ↔ Takım 2", "§7Sağ tık: otomatik") : List.of("§8Sadece lider değiştirebilir"));
         sm.getPersistentDataContainer().set(this.KEY_UI, PersistentDataType.STRING, "t:cycle:" + id);
         head.setItemMeta(sm);
         inv.setItem(i++, head);
      }

      inv.setItem(27, this.ui(Material.ORANGE_BANNER, "t:legend", "§6Takım 1 §7ilk yarıda §6Terörist", "§bTakım 2 §7ilk yarıda §bAnti-Terörist", "§7Devre arasında taraflar değişir.", "§7[Oto] seçilmeyenler kalabalığı az olan takıma gider."));
      inv.setItem(29, this.ui(Material.HOPPER, "t:auto", "§e§lHerkes otomatik", "§7Bütün seçimleri sıfırla."));
      inv.setItem(30, this.ui(Material.COMPASS, "t:balance", "§e§lRastgele ve dengeli dağıt", "§7Herkesi iki takıma eşit böler."));
      inv.setItem(31, this.ui(Material.ENDER_PEARL, "t:swap", "§e§lTakımları değiştir", "§7Takım 1 ile Takım 2'yi yer değiştir."));
      inv.setItem(35, this.ui(Material.ARROW, "t:back", "§f§lGeri", "§7Parti menüsüne dön."));
      pl.openInventory(inv);
   }

   void teamClick(Player pl, StrikePlugin.Party p, String key, boolean right) {
      if (key.equals("t:back")) {
         this.openParty(pl);
         return;
      }

      if (!p.leader.equals(pl.getUniqueId())) {
         this.openTeams(pl);
         return;
      }

      switch (key) {
         case "t:auto":
            p.team.clear();
            break;
         case "t:balance":
            p.team.clear();
            p.team.putAll(this.resolveTeams(p, this.onlineMembers(p)));
            break;
         case "t:swap":
            p.team.replaceAll((k, v) -> 1 - v);
            break;
         default:
            if (key.startsWith("t:cycle:")) {
               UUID id = UUID.fromString(key.substring(8));
               if (p.members.contains(id)) {
                  if (right) {
                     p.team.remove(id);
                  } else {
                     Integer t = p.team.get(id);
                     p.team.put(id, t == null ? 0 : 1 - t);
                  }
               }
            }
      }

      this.partySay(p, "§eTakımlar: §f" + this.lineup(p));
      this.openTeams(pl);
   }

   void openBots(Player pl) {
      StrikePlugin.Party p = this.create(pl);
      p.botMenu = true;
      boolean lead = p.leader.equals(pl.getUniqueId());
      String who = lead ? "§eTıkla: değiştir" : "§8Sadece lider değiştirebilir";
      Inventory inv = this.menu("bots", 0, 27, "§6Botlarla Oyna");
      StrikeMap map = StrikeMap.ALL.get(p.map);
      int humans = this.onlineMembers(p).size();
      String size = p.mode == Game.Mode.DM ? (p.botSize * 2) + " kişi" : p.botSize + "v" + p.botSize;
      inv.setItem(10, this.ui(Material.IRON_SWORD, "b:mode", "§f§lMod: §e" + modeName(p.mode), "§7Rekabetçi: bomba kur/imha et.", "§7Düello: bomba yok, 1v1-5v5 tur tur.", "§7Ölüm maçı: herkes herkese.", who));
      inv.setItem(11, this.ui(Material.FILLED_MAP, "b:map", "§f§lHarita: §e" + map.name, "§7" + map.desc, who));
      inv.setItem(12, this.ui(Material.PLAYER_HEAD, "b:size", "§f§lKadro: §e" + size,
         "§71v1, 2v2, 3v3, 4v4, 5v5.", "§7Partideki oyuncular yerleşir,", "§7boş yerler botlarla dolar (şu an " + humans + " oyuncu).", "§7Takımını Parti Menüsü → Takımlar'dan seç.", who));
      inv.setItem(13, this.ui(p.botDiff == 0 ? Material.WOODEN_SWORD : (p.botDiff == 1 ? Material.STONE_SWORD : (p.botDiff == 2 ? Material.DIAMOND_SWORD : Material.NETHERITE_SWORD)),
         "b:diff", "§f§lZorluk: " + Bot.DIFF_COLORS[p.botDiff] + Bot.DIFF_NAMES[p.botDiff],
         "§aKolay§7: geç tepki, az isabet", "§eOrta§7: dengeli", "§6Zor§7: hızlı, isabetli", "§cUzman§7: çok hızlı, kafadan vurur, AWP alır", who));
      inv.setItem(14, this.ui(Material.CLOCK, "b:rounds", "§f§lKazanmak için tur: §e" + p.toWin, "§75, 9 ya da 13.", who));
      inv.setItem(15, this.ui(p.unlimited ? Material.GOLD_BLOCK : Material.GOLD_NUGGET, "b:money", "§f§lSınırsız para: " + (p.unlimited ? "§aAÇIK" : "§cKAPALI"), who));
      if (lead) {
         inv.setItem(16, this.ui(Material.LIME_CONCRETE, "b:start", "§a§lBOTLARLA BAŞLAT", "§7" + size + " · " + modeName(p.mode) + " · " + map.name + " · " + Bot.DIFF_COLORS[p.botDiff] + Bot.DIFF_NAMES[p.botDiff]));
      }

      inv.setItem(22, this.ui(Material.NETHER_STAR, "b:party", "§6§lParti Menüsü", "§7Arkadaş davet et, takımları ayarla."));
      pl.openInventory(inv);
   }

   void botsClick(Player pl, String key) {
      StrikePlugin.Party p = this.create(pl);
      boolean lead = p.leader.equals(pl.getUniqueId());
      switch (key) {
         case "b:party":
            p.botMenu = false;
            this.openParty(pl);
            return;
         case "b:map":
            if (lead) {
               this.openMaps(pl);
               return;
            }
            break;
         case "b:start":
            pl.closeInventory();
            if (lead) {
               p.bots = true;
               try {
                  this.startGame(pl, p);
               } finally {
                  p.bots = false;
               }
            }
            return;
         default:
            if (lead) {
               switch (key) {
                  case "b:mode":
                     p.mode = Game.Mode.values()[(p.mode.ordinal() + 1) % 3];
                     if (p.mode == Game.Mode.DUEL) {
                        p.map = "arena";
                     } else if ("arena".equals(p.map) && p.mode == Game.Mode.COMP) {
                        p.map = "col";
                     }
                     break;
                  case "b:size":
                     p.botSize = p.botSize % 5 + 1;
                     break;
                  case "b:diff":
                     p.botDiff = (p.botDiff + 1) % 4;
                     break;
                  case "b:rounds":
                     p.toWin = p.toWin == 5 ? 9 : (p.toWin == 9 ? 13 : 5);
                     break;
                  case "b:money":
                     p.unlimited = !p.unlimited;
               }
            }
      }

      this.openBots(pl);
   }

   void openParty(Player var1) {
      StrikePlugin.Party var2 = this.partyOf.get(var1.getUniqueId());
      Inventory var3 = this.menu("party", 0, 45, "§6Parti");
      if (var2 == null) {
         var3.setItem(11, this.ui(Material.LIME_CONCRETE, "p:create", "§a§lParti Kur", "§7Kendi partini kur, sonra arkadaşlarını davet et."));
         Set<UUID> var11 = this.invites.getOrDefault(var1.getUniqueId(), Set.of());
         ArrayList<String> var12 = new ArrayList<>();

         for (UUID var16 : var11) {
            Player var17 = Bukkit.getPlayer(var16);
            if (var17 != null) {
               var12.add("§f" + var17.getName() + " §7— tıkla, katıl");
            }
         }

         var3.setItem(
            15,
            this.ui(
               Material.WRITABLE_BOOK,
               "p:invites",
               "§e§lDavetler §7(" + var12.size() + ")",
               var12.isEmpty() ? new String[]{"§7Davetin yok."} : var12.toArray(new String[0])
            )
         );
         var1.openInventory(var3);
      } else {
         boolean var4 = var2.leader.equals(var1.getUniqueId());
         int var5 = 0;

         for (UUID var7 : var2.members) {
            if (var5 >= MAX_PARTY) {
               break;
            }

            Player var8 = Bukkit.getPlayer(var7);
            ItemStack var9 = new ItemStack(Material.PLAYER_HEAD);
            SkullMeta var10 = (SkullMeta)var9.getItemMeta();
            var10.setOwningPlayer(Bukkit.getOfflinePlayer(var7));
            var10.setDisplayName(teamTag(var2, var7) + (var7.equals(var2.leader) ? "§6★ " : "§f") + (var8 != null ? var8.getName() : "?"));
            if (var4 && !var7.equals(var2.leader)) {
               var10.setLore(List.of("§cTıkla: partiden çıkar"));
            }

            var10.getPersistentDataContainer().set(this.KEY_UI, PersistentDataType.STRING, "p:kick:" + var7);
            var9.setItemMeta(var10);
            var3.setItem(var5++, var9);
         }

         String var13 = var4 ? "§eTıkla: değiştir" : "§8Sadece lider değiştirebilir";
         var3.setItem(
            27,
            this.ui(
               Material.IRON_SWORD,
               "p:mode",
               "§f§lMod: §e" + modeName(var2.mode),
               "§7Rekabetçi: bomba kur/imha et, iki devre.",
               "§7Düello: bomba yok, takım elenene kadar tur tur.",
               "§7Ölüm maçı: herkes herkese, 30 öldüren kazanır.",
               var13
            )
         );
         StrikeMap var15 = StrikeMap.ALL.get(var2.map);
         var3.setItem(
            28,
            this.ui(
               Material.FILLED_MAP, "p:map", "§f§lHarita: §e" + var15.name, "§7" + var15.desc, var4 ? "§eTıkla: harita seç" : "§8Sadece lider değiştirebilir"
            )
         );
         var3.setItem(
            29,
            this.ui(
               var2.unlimited ? Material.GOLD_BLOCK : Material.GOLD_NUGGET,
               "p:money",
               "§f§lSınırsız para: " + (var2.unlimited ? "§aAÇIK" : "§cKAPALI"),
               "§7Açıkken herkesin parası hep $16000.",
               var13
            )
         );
         var3.setItem(
            30,
            this.ui(
               var2.anyItem ? Material.ENDER_CHEST : Material.CHEST,
               "p:any",
               "§f§lİstediğin item: " + (var2.anyItem ? "§aAÇIK" : "§cKAPALI"),
               "§7Açıkken markette Minecraft'ın",
               "§7bütün eşyaları da olur.",
               var13
            )
         );
         var3.setItem(31, this.ui(Material.CLOCK, "p:rounds", "§f§lKazanmak için tur: §e" + var2.toWin, "§75, 9 ya da 13 (CS2: 13).", var13));
         var3.setItem(
            32,
            this.ui(
               Material.RED_BANNER,
               "p:teams",
               "§f§lTakımlar: §e" + this.lineup(var2),
               "§7Kimin hangi takımda oynayacağını seç.",
               "§7Örn. 1v5 için 1 kişiyi Takım 1'e, 5 kişiyi Takım 2'ye koy.",
               var4 ? "§eTıkla: takımları düzenle" : "§8Sadece lider değiştirebilir"
            )
         );
         var3.setItem(33, this.ui(Material.WRITABLE_BOOK, "p:invite", "§a§lDavet et", "§7Lobideki oyuncuları partiye çağır.", "§7En fazla " + MAX_PARTY + " kişi."));
         if (var4) {
            var3.setItem(
               34,
               this.ui(Material.LIME_CONCRETE, "p:start", "§a§lMAÇI BAŞLAT", "§7" + this.lineup(var2) + " · " + modeName(var2.mode) + " · " + var15.name)
            );
         }

         var3.setItem(35, this.ui(Material.ZOMBIE_HEAD, "p:bots", "§b§lBotlarla oyna", "§7Boş yerleri botlarla doldur,", "§7zorluğu seç (Kolay, Orta, Zor, Uzman).", "§7Kısayol: §e/botstrike"));
         var3.setItem(40, this.ui(Material.BARRIER, "p:leave", "§c§lPartiden ayrıl"));
         var1.openInventory(var3);
      }
   }

   void openMaps(Player var1) {
      Inventory var2 = this.menu("maps", 0, 27, "§6Harita seç");
      int var3 = 10;

      for (StrikeMap var5 : StrikeMap.ALL.values()) {
         var2.setItem(
            var3++,
            this.ui(
               var5.icon,
               "map:" + var5.id,
               "§e§l" + var5.name,
               "§7" + var5.desc,
               var5.duel ? "§8(düello ve ölüm maçı için)" : "§8Bomba bölgeleri: A ve B",
               "§aTıkla: seç"
            )
         );
      }

      var1.openInventory(var2);
   }

   void openInvite(Player var1) {
      Inventory var2 = this.menu("invite", 0, 54, "§6Davet et");
      int var3 = 0;

      for (Player var5 : Bukkit.getOnlinePlayers()) {
         if (!var5.equals(var1) && !this.gameOf.containsKey(var5.getUniqueId()) && var3 < 54) {
            StrikePlugin.Party var6 = this.partyOf.get(var5.getUniqueId());
            if (var6 == null || var6 != this.partyOf.get(var1.getUniqueId())) {
               ItemStack var7 = new ItemStack(Material.PLAYER_HEAD);
               SkullMeta var8 = (SkullMeta)var7.getItemMeta();
               var8.setOwningPlayer(var5);
               var8.setDisplayName("§f" + var5.getName());
               var8.setLore(List.of(var6 != null ? "§7(başka bir partide)" : "§aTıkla: davet et"));
               var8.getPersistentDataContainer().set(this.KEY_UI, PersistentDataType.STRING, "inv:" + var5.getUniqueId());
               var7.setItemMeta(var8);
               var2.setItem(var3++, var7);
            }
         }
      }

      if (var3 == 0) {
         var2.setItem(22, this.ui(Material.GRAY_DYE, "none", "§7Lobide davet edilecek kimse yok."));
      }

      var1.openInventory(var2);
   }

   /** Menu (Adventure basligiyla): ozel yazi tipindeki arka plan icin. */
   Inventory menuC(String kind, int page, int size, net.kyori.adventure.text.Component title) {
      StrikePlugin.Menu m = new StrikePlugin.Menu(kind, page);
      m.inv = Bukkit.createInventory(m, size, title);
      return m.inv;
   }

   /**
    * CS2 tarzi alim menusu. Arka plan kaynak paketindeki ozel yazi tipiyle basliga cizilir
    * (strike-pack: assets/pisanstrike/font/menu.json, textures/font/buy_menu.png).
    * Satirlar: 0 tabanca, 1 SMG, 2 tufek, 3 keskin/pompali/agir, 4 ekipman ve bombalar;
    * her satirin ilk kutusu kategori simgesi (arka planda), silahlar 2-9. kutularda.
    */
   void openShop(Player var1) {
      Game var2 = this.gameOf.get(var1.getUniqueId());
      if (var2 == null) {
         var1.sendMessage("§7Market sadece maçta açılır.");
         return;
      }

      Game.PS var3 = var2.players.get(var1.getUniqueId());
      if (!var2.canBuy(var1, var3, true)) {
         return;
      }

      int side = var2.sideOf(var3);
      String money = var2.unlimited ? "∞" : String.valueOf(var3.money);
      net.kyori.adventure.text.Component title = net.kyori.adventure.text.Component.text("\uf808\ue000\uf8b1")
         .font(net.kyori.adventure.key.Key.key("pisanstrike", "menu"))
         .color(net.kyori.adventure.text.format.NamedTextColor.WHITE)
         .append(net.kyori.adventure.text.Component.text("  ALIŞ-VERİŞ").font(net.kyori.adventure.key.Key.key("minecraft", "default"))
            .color(net.kyori.adventure.text.format.TextColor.color(0xF0A040)).decorate(net.kyori.adventure.text.format.TextDecoration.BOLD))
         .append(net.kyori.adventure.text.Component.text("  " + (side == 1 ? "CT" : "T") + "  ").font(net.kyori.adventure.key.Key.key("minecraft", "default"))
            .color(side == 1 ? net.kyori.adventure.text.format.TextColor.color(0x5AA0E0) : net.kyori.adventure.text.format.TextColor.color(0xE09A3C)))
         .append(net.kyori.adventure.text.Component.text("$" + money).font(net.kyori.adventure.key.Key.key("minecraft", "default"))
            .color(net.kyori.adventure.text.format.TextColor.color(0x7CE07C)));
      Inventory inv = this.menuC("shop", 0, 54, title);
      String[] rowNames = {"§6§lTabancalar", "§b§lHafif makineli", "§c§lTüfekler", "§d§lKeskin nişancı · Pompalı · Ağır", "§a§lEkipman · Bombalar"};
      int[] col = new int[5];
      for (Weapon w : Weapon.SHOP) {
         if (w.side == Weapon.Side.T && side == 1 || w.side == Weapon.Side.CT && side == 0) {
            continue;
         }

         int row = switch (w.kind) {
            case PISTOL -> 0;
            case SMG -> 1;
            case RIFLE -> 2;
            case SNIPER, SHOTGUN, HEAVY -> 3;
            case KNIFE, BOMB -> -1;
            default -> 4;
         };
         if (row < 0 || col[row] >= 8) {
            continue;
         }

         ItemStack it = this.item(w, null);
         ItemMeta meta = it.getItemMeta();
         boolean afford = var2.unlimited || var3.money >= w.price;
         List<String> lore = new ArrayList<>();
         lore.add(rowNames[row]);
         lore.add((afford ? "§a" : "§c") + "§l$" + w.price + (afford ? "" : " §7(paran yetmiyor)"));
         if (w.gun()) {
            lore.add("§7Hasar §f" + (int) w.damage + (w.pellets > 1 ? " ×" + w.pellets : "") + "  §7Şarjör §f" + w.mag + "/" + w.reserve);
            lore.add("§7Atış hızı §f" + w.rpm + "/dk  §7Zırh delme §f%" + Math.round(w.armorPen * 100));
            if (w.reward != 300) {
               lore.add("§7Öldürme ödülü §e$" + w.reward);
            }
         }

         lore.add(afford ? "§eTıkla: satın al" : "§8Satın alınamaz");
         meta.setLore(lore);
         meta.getPersistentDataContainer().set(this.KEY_UI, PersistentDataType.STRING, "buy:" + w.id);
         it.setItemMeta(meta);
         inv.setItem(row * 9 + 1 + col[row]++, it);
      }

      inv.setItem(45, this.ui(Material.GOLD_NUGGET, "shopinfo", "§a§lParan: $" + money,
         "§7Satın alma sadece tur başında ve", "§7doğduğun bölgede yapılabilir.", "§7Kısayol: §e/market"));
      if (var2.anyItem) {
         inv.setItem(53, this.ui(Material.ENDER_CHEST, "allitems", "§d§lBütün eşyalar", "§7Minecraft'ın her eşyası (bedava)."));
      }

      var1.openInventory(inv);
   }

   void openAllItems(Player var1, int var2) {
      int var3 = (ITEMS.size() + 44) / 45;
      var2 = Math.max(0, Math.min(var3 - 1, var2));
      Inventory var4 = this.menu("all", var2, 54, "§dBütün eşyalar §7" + (var2 + 1) + "/" + var3);

      for (int var5 = 0; var5 < 45 && var2 * 45 + var5 < ITEMS.size(); var5++) {
         var4.setItem(var5, new ItemStack(ITEMS.get(var2 * 45 + var5)));
      }

      var4.setItem(45, this.ui(Material.ARROW, "all:prev", "§f« Önceki"));
      var4.setItem(49, this.ui(Material.BARRIER, "all:close", "§cKapat", "§7Tık: 1 tane · Shift+tık: deste"));
      var4.setItem(53, this.ui(Material.ARROW, "all:next", "§fSonraki »"));
      var1.openInventory(var4);
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void click(InventoryClickEvent var1) {
      if (var1.getWhoClicked() instanceof Player var2) {
         Game var15 = this.gameOf.get(var2.getUniqueId());
         if (!(var1.getInventory().getHolder() instanceof StrikePlugin.Menu var4)) {
            if (var15 != null && var1.getSlotType() == SlotType.ARMOR) {
               var1.setCancelled(true);
            }

            if (var15 == null && var2.getGameMode() != GameMode.CREATIVE) {
               var1.setCancelled(true);
            }
         } else {
            var1.setCancelled(true);
            if (var1.getClickedInventory() != null && var1.getClickedInventory() == var1.getInventory()) {
               ItemStack var16 = var1.getCurrentItem();
               if (var16 != null) {
                  String var6 = this.uiOf(var16);
                  StrikePlugin.Party var7 = this.partyOf.get(var2.getUniqueId());
                  boolean var8 = var7 != null && var7.leader.equals(var2.getUniqueId());
                  if (var4.kind.equals("all")) {
                     if ("all:prev".equals(var6)) {
                        this.openAllItems(var2, var4.page - 1);
                     } else if ("all:next".equals(var6)) {
                        this.openAllItems(var2, var4.page + 1);
                     } else if ("all:close".equals(var6)) {
                        var2.closeInventory();
                     } else if (var15 != null && var15.anyItem) {
                        ItemStack var17 = new ItemStack(var16.getType(), var1.isShiftClick() ? var16.getType().getMaxStackSize() : 1);
                        var2.getInventory().addItem(new ItemStack[]{var17});
                        var2.playSound(var2.getLocation(), Sound.ENTITY_ITEM_PICKUP, 0.6F, 1.3F);
                     }
                  } else if (var6 != null && var4.kind.equals("bots")) {
                     this.botsClick(var2, var6);
                  } else if (var6 != null && var4.kind.equals("teams")) {
                     if (var7 != null) {
                        this.teamClick(var2, var7, var6, var1.isRightClick());
                     } else {
                        var2.closeInventory();
                     }
                  } else if (var6 != null && var4.kind.equals("quick")) {
                     if (var6.equals("q:leave")) {
                        this.ranked.leave(var2, true);
                        this.ranked.openQuick(var2);
                     } else if (var6.startsWith("q:") && var6.length() == 3 && Character.isDigit(var6.charAt(2))) {
                        this.ranked.join(var2, Ranked.CASUAL + (var6.charAt(2) - '0'));
                        if (!this.gameOf.containsKey(var2.getUniqueId())) {
                           this.ranked.openQuick(var2);
                        } else {
                           var2.closeInventory();
                        }
                     }
                  } else if (var6 != null && var4.kind.equals("ranked")) {
                     if (var6.equals("r:leave")) {
                        this.ranked.leave(var2, true);
                        this.ranked.open(var2);
                     } else if (var6.startsWith("r:") && var6.length() == 3 && Character.isDigit(var6.charAt(2))) {
                        this.ranked.join(var2, var6.charAt(2) - '0');
                        if (!this.gameOf.containsKey(var2.getUniqueId())) {
                           this.ranked.open(var2);
                        } else {
                           var2.closeInventory();
                        }
                     }
                  } else if (var6 != null) {
                     if (var6.startsWith("buy:")) {
                        if (var15 != null) {
                           var15.buy(var2, Weapon.get(var6.substring(4)));
                           this.openShop(var2);
                        }
                     } else if (var6.equals("allitems")) {
                        this.openAllItems(var2, 0);
                     } else if (var6.startsWith("map:")) {
                        if (var8) {
                           var7.map = var6.substring(4);
                           this.partySay(var7, "§eHarita: §f" + StrikeMap.ALL.get(var7.map).name);
                        }

                        if (var7 != null && var7.botMenu) {
                           this.openBots(var2);
                        } else {
                           this.openParty(var2);
                        }
                     } else if (var6.startsWith("inv:")) {
                        Player var9 = Bukkit.getPlayer(UUID.fromString(var6.substring(4)));
                        if (var9 != null) {
                           this.invite(var2, var9);
                        }

                        this.openInvite(var2);
                     } else {
                        switch (var6) {
                           case "p:create":
                              this.create(var2);
                              this.openParty(var2);
                              break;
                           case "p:invites":
                              Set<UUID> var18 = this.invites.getOrDefault(var2.getUniqueId(), Set.of());

                              for (UUID var13 : new ArrayList<>(var18)) {
                                 Player var14 = Bukkit.getPlayer(var13);
                                 if (var14 != null) {
                                    this.accept(var2, var14);
                                    break;
                                 }
                              }

                              this.openParty(var2);
                              break;
                           case "p:mode":
                              if (var8) {
                                 var7.mode = Game.Mode.values()[(var7.mode.ordinal() + 1) % 3];
                                 if (var7.mode == Game.Mode.DUEL && !"arena".equals(var7.map)) {
                                    var7.map = "arena";
                                 } else if (var7.mode == Game.Mode.COMP && "arena".equals(var7.map)) {
                                    var7.map = "col";
                                 }
                              }

                              this.openParty(var2);
                              break;
                           case "p:map":
                              if (var8) {
                                 this.openMaps(var2);
                              }
                              break;
                           case "p:money":
                              if (var8) {
                                 var7.unlimited = !var7.unlimited;
                              }

                              this.openParty(var2);
                              break;
                           case "p:any":
                              if (var8) {
                                 var7.anyItem = !var7.anyItem;
                              }

                              this.openParty(var2);
                              break;
                           case "p:rounds":
                              if (var8) {
                                 var7.toWin = var7.toWin == 5 ? 9 : (var7.toWin == 9 ? 13 : 5);
                              }

                              this.openParty(var2);
                              break;
                           case "p:teams":
                              this.openTeams(var2);
                              break;
                           case "p:bots":
                              this.openBots(var2);
                              break;
                           case "p:invite":
                              if (var7 == null) {
                                 this.create(var2);
                              }

                              this.openInvite(var2);
                              break;
                           case "p:start":
                              var2.closeInventory();
                              if (var8) {
                                 this.startGame(var2, var7);
                              }
                              break;
                           case "p:leave":
                              var2.closeInventory();
                              this.leaveParty(var2, true);
                              break;
                           default:
                              if (var6.startsWith("p:kick:") && var8) {
                                 UUID var11 = UUID.fromString(var6.substring(7));
                                 if (!var11.equals(var7.leader)) {
                                    Player var12 = Bukkit.getPlayer(var11);
                                    var7.members.remove(var11);
                                    var7.team.remove(var11);
                                    this.partyOf.remove(var11);
                                    if (var12 != null) {
                                       var12.sendMessage("§cPartiden çıkarıldın.");
                                    }

                                    this.openParty(var2);
                                 }
                              }
                        }
                     }
                  }
               }
            }
         }
      }
   }

   @EventHandler
   public void drag(InventoryDragEvent var1) {
      if (var1.getInventory().getHolder() instanceof StrikePlugin.Menu) {
         var1.setCancelled(true);
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void interact(PlayerInteractEvent var1) {
      if (var1.getHand() == EquipmentSlot.OFF_HAND) {
         var1.setCancelled(true);
      } else {
         Player var2 = var1.getPlayer();
         ItemStack var3 = var2.getInventory().getItemInMainHand();
         String var4 = this.uiOf(var3);
         boolean var5 = var1.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_AIR
            || var1.getAction() == org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK;
         Game var6 = this.gameOf.get(var2.getUniqueId());
         if (var4 == null) {
            if (var6 == null) {
               if (var2.getGameMode() != GameMode.CREATIVE) {
                  var1.setCancelled(true);
               }
            } else {
               Weapon var7 = this.weaponOf(var3);
               if (var5 && var1.getClickedBlock() != null && var6.bomb != null && var1.getClickedBlock().getLocation().equals(var6.bomb)) {
                  var1.setCancelled(true);
                  var6.defusePress(var2, var1.getClickedBlock());
               } else if (var7 == null) {
                  if (!var6.anyItem || var1.getAction() != org.bukkit.event.block.Action.RIGHT_CLICK_BLOCK) {
                     var1.setCancelled(true);
                     if (var5 && var6.bomb != null && var6.players.get(var2.getUniqueId()) != null) {
                        var6.defusePress(var2, null);
                     }
                  }
               } else {
                  var1.setCancelled(true);
                  if (var5) {
                     if (var7.gun()) {
                        var6.trigger(var2);
                     } else if (var7.grenade()) {
                        var6.throwGrenade(var2, var3, var7);
                     } else if (var7.kind == Weapon.Kind.KNIFE) {
                        var6.stab(var2);
                     } else if (var7.kind == Weapon.Kind.BOMB) {
                        var6.plantPress(var2);
                     } else if (var7.kind == Weapon.Kind.TASER) {
                        var6.zeus(var2);
                     } else if (var7.id.equals("kit") && var6.bomb != null) {
                        var6.defusePress(var2, null);
                     }
                  } else if (var7.scope) {
                     var6.toggleScope(var2);
                  }
               }
            }
         } else {
            var1.setCancelled(true);
            if (var5) {
               switch (var4) {
                  case "party":
                     StrikePlugin.Party var20x = this.partyOf.get(var2.getUniqueId());
                     if (var20x != null) {
                        var20x.botMenu = false;
                     }

                     this.openParty(var2);
                     break;
                  case "ranked":
                     this.ranked.open(var2);
                     break;
                  case "help":
                     this.help(var2);
                     break;
                  case "quick":
                     this.ranked.openQuick(var2);
                     break;
                  case "shop":
                     this.openShop(var2);
               }
            }
         }
      }
   }

   Anim anim;
   Casings casings;
   ModGuns modGuns;

   /** Q (birakma) da kol sallatir; o sallama ates sayilmasin. */
   final Map<UUID, Long> lastDrop = new HashMap<>();

   /** Saldiri anindaki vurus gostergesi (vanilla sifirlamadan once okunur). */
   final Map<UUID, Float> swingCharge = new HashMap<>();

   @EventHandler(priority = EventPriority.LOWEST)
   public void preAttack(io.papermc.paper.event.player.PrePlayerAttackEntityEvent e) {
      this.swingCharge.put(e.getPlayer().getUniqueId(), e.getPlayer().getAttackCooldown());
      if (Boolean.getBoolean("strike.debug")) {
         this.getLogger().info("attack " + e.getPlayer().getName() + " -> " + e.getAttacked().getName() + " charge " + e.getPlayer().getAttackCooldown() + " willAttack " + e.willAttack());
      }
   }

   @EventHandler
   public void interactEntity(PlayerInteractEntityEvent var1) {
      Game var2 = this.gameOf.get(var1.getPlayer().getUniqueId());
      if (var2 != null) {
         var1.setCancelled(true);
         if (var1.getHand() == EquipmentSlot.HAND) {
            Weapon var3 = this.weaponOf(var1.getPlayer().getInventory().getItemInMainHand());
            if (var3 != null && var3.gun()) {
               var2.trigger(var1.getPlayer());
            } else if (var3 != null && var3.kind == Weapon.Kind.KNIFE && var1.getRightClicked() instanceof Player var4) {
               var2.knife(var1.getPlayer(), var4, true);
            }
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void hit(EntityDamageByEntityEvent var1) {
      if (Bot.isBot(var1.getEntity())) {
         var1.setCancelled(true);
         if (var1.getDamager() instanceof Player var9) {
            Game var10 = this.gameOf.get(var9.getUniqueId());
            Weapon var11 = this.weaponOf(var9.getInventory().getItemInMainHand());
            Bot var12 = var10 == null ? null : var10.botOf(var1.getEntity());
            if (var12 != null && var11 != null && var11.kind == Weapon.Kind.KNIFE) {
               var10.knifeBot(var9, var12);
            } else if (var12 != null && var11 != null && var11.scope) {
               var10.toggleScope(var9);
            }
         }

         return;
      }

      if (var1.getDamager() != null && Bot.isBot(var1.getDamager())) {
         var1.setCancelled(true);
         return;
      }

      if (var1.getEntity() instanceof Player var2) {
         var1.setCancelled(true);
         if (var1.getDamager() instanceof Player var6) {
            Game var7 = this.gameOf.get(var6.getUniqueId());
            if (var7 != null && var7 == this.gameOf.get(var2.getUniqueId())) {
               Weapon var5 = this.weaponOf(var6.getInventory().getItemInMainHand());
               if (var5 != null && var5.kind == Weapon.Kind.KNIFE) {
                  var7.knife(var6, var2, false);
               } else if (var5 != null && var5.scope) {
                  var7.toggleScope(var6);
               }
            }
         }
      }
   }

   @EventHandler(
      priority = EventPriority.HIGH
   )
   public void damage(EntityDamageEvent var1) {
      if (Bot.isBot(var1.getEntity())) {
         var1.setCancelled(true);
         return;
      }

      if (var1.getEntity() instanceof Player var2 && !(var1 instanceof EntityDamageByEntityEvent)) {
         var1.setCancelled(true);
         Game var5 = this.gameOf.get(var2.getUniqueId());
         if (var5 == null) {
            if (var1.getCause() == DamageCause.VOID) {
               var2.teleport(this.lobby);
            }

            return;
         }

         Game.PS var4 = var5.players.get(var2.getUniqueId());
         if (var4 == null) {
            return;
         }

         switch (var1.getCause()) {
            case FALL:
               if (var1.getDamage() > 2.0) {
                  var5.damage(var2, var4, null, null, (var1.getDamage() - 2.0) * 6.0, false, 1.0);
               }
               break;
            case VOID:
               var5.damage(var2, var4, null, null, 1000.0, false, 1.0);
               break;
            case LAVA:
            case FIRE:
            case FIRE_TICK:
               var2.setFireTicks(0);
               var5.damage(var2, var4, null, null, 4.0, false, 1.0);
               break;
            case DROWNING:
            case SUFFOCATION:
               var5.damage(var2, var4, null, null, 5.0, false, 1.0);
         }

         return;
      }
   }

   @EventHandler
   public void death(PlayerDeathEvent var1) {
      var1.setDeathMessage(null);
      var1.getDrops().clear();
   }

   @EventHandler
   public void respawn(PlayerRespawnEvent var1) {
      if (!this.gameOf.containsKey(var1.getPlayer().getUniqueId())) {
         var1.setRespawnLocation(this.lobby);
      }
   }

   @EventHandler
   public void swap(PlayerSwapHandItemsEvent var1) {
      var1.setCancelled(true);
      // F: sarjor dolu (ya da bicak) ise inceleme animasyonu, degilse sarjor degistir
      Player p = var1.getPlayer();
      Game g = this.gameOf.get(p.getUniqueId());
      ItemStack it = p.getInventory().getItemInMainHand();
      Weapon w = this.weaponOf(it);
      if (g != null && w != null) {
         int[] a = this.uidOf(it) == null ? null : g.ammo.get(this.uidOf(it));
         if (w.kind == Weapon.Kind.KNIFE || (w.gun() && a != null && (a[0] >= w.mag || a[1] <= 0))) {
            this.anim.play(p, Anim.INSPECT);
            return;
         }
      }

      this.reloadKey(p);
   }

   @EventHandler
   public void drop(PlayerDropItemEvent var1) {
      Player var2 = var1.getPlayer();
      this.lastDrop.put(var2.getUniqueId(), System.currentTimeMillis());
      Game var3 = this.gameOf.get(var2.getUniqueId());
      if (var3 == null) {
         var1.setCancelled(true);
      } else {
         Weapon var4 = this.weaponOf(var1.getItemDrop().getItemStack());
         if (var4 == null
            || var4.kind != Weapon.Kind.BOMB
               && !var4.grenade()
               && (var4.kind != Weapon.Kind.PISTOL || !var2.isSneaking())
               && (var4.slot != Weapon.Slot.PRIMARY || !var2.isSneaking())) {
            var1.setCancelled(true);
            if (var4 == null && this.uiOf(var1.getItemDrop().getItemStack()) == null && var3.anyItem) {
               var1.setCancelled(false);
            } else {
               this.reloadKey(var2);
               // istemci Q'ya basinca esyayi elden siler (tahmin); iptal edildigini hemen bildir
               Bukkit.getScheduler().runTask(this, var2::updateInventory);
            }
         }
      }
   }

   void reloadKey(Player var1) {
      Game var2 = this.gameOf.get(var1.getUniqueId());
      if (var2 != null) {
         Game.PS var3 = var2.players.get(var1.getUniqueId());
         ItemStack var4 = var1.getInventory().getItemInMainHand();
         Weapon var5 = this.weaponOf(var4);
         String var6 = this.uidOf(var4);
         if (var3 != null && var3.alive && var5 != null && var5.gun() && var6 != null) {
            if (var3.reloadingItem == null) {
               var3.modReload = false;
            }

            var2.reload(var1, var3, var5, var6);
         }
      }
   }

   @EventHandler
   public void held(PlayerItemHeldEvent var1) {
      Game var2 = this.gameOf.get(var1.getPlayer().getUniqueId());
      if (var2 != null) {
         Bukkit.getScheduler().runTask(this, () -> {
            var2.speed(var1.getPlayer());
            this.anim.play(var1.getPlayer(), Anim.DRAW);
         });
      }
   }

   @EventHandler
   public void pickup(EntityPickupItemEvent var1) {
      if (!(var1.getEntity() instanceof Player var2)) {
         var1.setCancelled(true);
      } else {
         Game var7 = this.gameOf.get(var2.getUniqueId());
         Item var4 = var1.getItem();
         if (var7 == null) {
            var1.setCancelled(true);
         } else {
            Game.PS var5 = var7.players.get(var2.getUniqueId());
            Weapon var6 = this.weaponOf(var4.getItemStack());
            if (var5 != null && var5.alive && var6 != null) {
               var1.setCancelled(true);
               if (var6.kind == Weapon.Kind.BOMB) {
                  if (var7.sideOf(var5) == 0) {
                     var2.getInventory().setItem(4, var4.getItemStack());
                     var4.remove();
                     var2.sendMessage("§6Bombayı aldın.");
                  }
               } else if (var6.slot == Weapon.Slot.PRIMARY || var6.slot == Weapon.Slot.SECONDARY) {
                  if (var7.firstOf(var2.getInventory(), var6.slot) == null) {
                     var2.getInventory().setItem(var6.slot == Weapon.Slot.PRIMARY ? 0 : 1, var4.getItemStack());
                     var4.remove();
                     var2.playSound(var2.getLocation(), Sound.ITEM_ARMOR_EQUIP_CHAIN, 1.0F, 1.2F);
                  }
               }
            } else {
               if (var6 != null || !var7.anyItem) {
                  var1.setCancelled(true);
               }
            }
         }
      }
   }

   @EventHandler
   public void move(PlayerMoveEvent var1) {
      Game var2 = this.gameOf.get(var1.getPlayer().getUniqueId());
      if (var2 != null && var1.getTo() != null) {
         Game.PS var3 = var2.players.get(var1.getPlayer().getUniqueId());
         boolean var4 = var2.frozen() && var3 != null && var3.alive || var3 != null && (var3.plantTicks > 0 || var3.defuseTicks > 0);
         if (var4 && (var1.getFrom().getX() != var1.getTo().getX() || var1.getFrom().getZ() != var1.getTo().getZ())) {
            Location var5 = var1.getFrom().clone();
            var5.setYaw(var1.getTo().getYaw());
            var5.setPitch(var1.getTo().getPitch());
            var1.setTo(var5);
         }
      }
   }

   @EventHandler
   public void place(BlockPlaceEvent var1) {
      Game var2 = this.gameOf.get(var1.getPlayer().getUniqueId());
      if (var1.getPlayer().getGameMode() != GameMode.CREATIVE && (var2 == null || !var2.anyItem)) {
         var1.setCancelled(true);
      }
   }

   @EventHandler
   public void brk(BlockBreakEvent var1) {
      if (var1.getPlayer().getGameMode() != GameMode.CREATIVE) {
         var1.setCancelled(true);
      }
   }

   @EventHandler
   public void food(FoodLevelChangeEvent var1) {
      var1.setCancelled(true);
      var1.getEntity().setFoodLevel(20);
   }

   @EventHandler
   public void weather(WeatherChangeEvent var1) {
      if (var1.toWeatherState()) {
         var1.setCancelled(true);
      }
   }

   @EventHandler
   public void join(PlayerJoinEvent var1) {
      var1.setJoinMessage("§7» §f" + var1.getPlayer().getName() + " §7Pisan Strike'a geldi");
      Player var2 = var1.getPlayer();
      Bukkit.getScheduler().runTask(this, () -> {
         this.toLobby(var2);
         var2.sendTitle("§6§lPISAN §f§lSTRIKE", "§7Parti Menüsü ile maç kur", 10, 60, 20);
      });
      Bukkit.getScheduler().runTaskLater(this, () -> this.sendPack(var2), 20L);
      Bukkit.getScheduler().runTaskLater(this, () -> {
         if (var2.isOnline()) {
            var2.sendMessage("§8» §7Oyun kasarsa: §e/3dkalite dusuk §7(silah modelleri) ve §e/animkalite dusuk §7(animasyonlar). Güçlü bilgisayarda §e/animkalite yuksek §7ile 120 kare.");
            this.modGuns.suggest(var2);
         }
      }, 200L);
      if (var2.getName().startsWith("(mobil)")) {
         Bukkit.getScheduler().runTaskLater(this, () -> {
            if (var2.isOnline() && !this.webVerified.contains(var2.getUniqueId())) {
               var2.kickPlayer("Bu ad sadece tarayıcıdan girenler için.");
            }
         }, 200L);
      }
   }

   /** 3D silah paketini oyuncuya gonderir (server.properties'e bagli kalmadan). */
   static final String[] QUALITIES = {"dusuk", "orta", "yuksek", "ekstra", "ultra"};
   static final String[] QUALITY_NAMES = {"Düşük", "Orta", "Yüksek", "Ekstra Yüksek", "Ultra"};
   static final int[] ANIM_FPS = {20, 60, 120};

   /** Oyuncunun sectigi 3D model kalitesi (0 dusuk/varsayilan, 1 orta, 2 yuksek). */
   int quality(Player p) {
      Integer q = p.getPersistentDataContainer().get(new NamespacedKey(this, "kalite"), org.bukkit.persistence.PersistentDataType.INTEGER);
      return q == null ? 0 : Math.max(0, Math.min(QUALITIES.length - 1, q));
   }

   /**
    * Kalite degisince: once eski paketi kaldir, istemci onu bosaltinca yenisini gonder. Ikisi ayni anda
    * yuklenirse (eski + yeni modeller) 2GB bellekli istemcide yetmeyip paket hic yuklenmeyebiliyor.
    */
   void swapPack(Player p) {
      p.removeResourcePacks();
      Bukkit.getScheduler().runTaskLater(this, () -> {
         if (p.isOnline()) {
            this.sendPack(p);
         }
      }, 60L);
   }

   /** Oyuncuya en son hangi kaynaktan paket gonderildi: "raw" (tek parca) veya "cdn" (jsDelivr parcalari). */
   private final java.util.Map<UUID, String> packSource = new java.util.concurrent.ConcurrentHashMap<>();
   private final java.util.Map<UUID, Long> packSwitchAt = new java.util.concurrent.ConcurrentHashMap<>();
   /** Parcali paketlerin kimlikleri: ayni oyuncuya tekrar gonderildiginde istemci onbellegi kullanir. */
   static UUID partId(String file) {
      return UUID.nameUUIDFromBytes(("pisanstrike:" + file).getBytes(java.nio.charset.StandardCharsets.UTF_8));
   }

   /** 1.20.3 (765) ve ustu istemciler ayni anda birden fazla sunucu paketi yukleyebilir. */
   static final int MULTI_PACK_PROTOCOL = 765;

   /** Esya tanimindaki "transformation" 26.1'de (775) geldi; gercek paket ondan eski istemcide acilmaz. */
   static final int REAL_PACK_PROTOCOL = 775;

   /** Gercek paket (Tactical Arsenal'in silahlari, elleri ve hareketleri) bu oyuncuya gidebilir mi. */
   boolean realPackFits(Player p) {
      String brand = p.getClientBrandName();
      return Anim.clientProtocol(p) >= REAL_PACK_PROTOCOL && !p.getName().startsWith("(mobil)") && !this.webVerified.contains(p.getUniqueId())
         && (brand == null || !brand.toLowerCase(java.util.Locale.ROOT).matches(".*(pisanmobil|pisan-web|web-client).*"))
         && !this.getConfig().getStringList("cdn-packs.gercek-" + ANIM_FPS[this.anim.tier(p)]).isEmpty();
   }

   /** Varsayilan gercek gorunumdur; /3dkalite dusuk..ultra eski modellere doner. */
   boolean realPack(Player p) {
      Integer off = p.getPersistentDataContainer().get(new NamespacedKey(this, "eskimodel"), org.bukkit.persistence.PersistentDataType.INTEGER);
      return off == null && this.realPackFits(p);
   }

   private String packKey(Player p) {
      return (this.realPack(p) ? "gercek" : QUALITIES[this.quality(p)]) + "-" + ANIM_FPS[this.anim.tier(p)];
   }

   void sendPack(Player p) {
      int q = this.quality(p);
      String key = this.packKey(p);
      // once secilen kalitenin parcali (jsDelivr) surumu; yoksa tek parca paket (raw.githubusercontent)
      // once oyuncunun baglandigi adres (Strike'in kendi portu): bazi aglarda jsDelivr indirmesi takiliyor ve
      // Minecraft'in indirme sirasi (zaman asimi yok) oyunu kapatana kadar kilitleniyor
      if (this.sendCdn(p, key, this.selfBase(p), "self")) {
         return;
      }
      if (this.sendCdn(p, key)) {
         return;
      }
      this.sendRaw(p, key, q);
   }

   /** Oyuncunun baglandigi adres + port uzerinden plugins/PisanStrike/packs/ adresi; uygun degilse null. */
   String selfBase(Player p) {
      if (!this.getConfig().getBoolean("self-host", true)) {
         return null;
      }
      String brand = p.getClientBrandName();
      if (brand == null || p.getName().startsWith("(mobil)") || brand.toLowerCase(java.util.Locale.ROOT).matches(".*(pisan-web|web-client).*")) {
         return null;
      }
      java.net.InetSocketAddress vh = p.getVirtualHost();
      if (vh == null || vh.getHostString() == null || vh.getHostString().isBlank()) {
         return null;
      }
      String host = vh.getHostString();
      while (host.endsWith(".")) {
         host = host.substring(0, host.length() - 1);
      }
      if (host.contains("\u0000")) {
         host = host.substring(0, host.indexOf('\u0000'));
      }
      int port = vh.getPort() > 0 ? vh.getPort() : this.getServer().getPort();
      return "http://" + host + ":" + port + "/";
   }

   private boolean sendCdn(Player p, String key) {
      return this.sendCdn(p, key, this.getConfig().getString("cdn-url", ""), "cdn");
   }

   private boolean sendCdn(Player p, String key, String base, String source) {
      List<String> parts = this.getConfig().getStringList("cdn-packs." + key);
      if ("self".equals(source) && base != null) {
         for (String part : parts) {
            if (!new java.io.File(this.getDataFolder(), "packs/" + part.trim().split("\\s+")[0]).isFile()) {
               return false;
            }
         }
      }
      if (base == null || base.isBlank() || parts.isEmpty() || !p.isOnline()) {
         return false;
      }
      int proto = Anim.clientProtocol(p);
      if (proto >= 0 && proto < MULTI_PACK_PROTOCOL) {
         return false;
      }
      p.removeResourcePacks();
      String prompt = this.getConfig().getString("resource-pack-prompt", "§63D silah modelleri için paketi kabul et!");
      for (String part : parts) {
         String[] f = part.trim().split("\\s+");
         p.addResourcePack(partId(f[0]), base + f[0], f.length > 1 ? hex(f[1]) : null, prompt, false);
      }
      this.packSource.put(p.getUniqueId(), source);
      this.getLogger().info(p.getName() + " silah paketi gonderiliyor: " + key + " (" + parts.size() + " parca, " + source + " " + base + ", protokol " + proto + ", istemci " + p.getClientBrandName() + ")");
      return true;
   }

   private void sendRaw(Player p, String key, int q) {
      if (key.startsWith("gercek-")) {
         key = QUALITIES[q] + key.substring(6); // gercek paketin tek parca surumu yok: eski modeller
      }
      String url, sha;
      String base = this.getConfig().getString("packs-url", "");
      if (base != null && !base.isBlank()) {
         // her model kalitesi x animasyon kalitesi icin ayri paket (sadece secilen kare seti yuklenir)
         url = base + "PisanStrike-" + key + ".zip";
         sha = this.getConfig().getString("packs-sha1." + key, "");
      } else {
         String suffix = q == 0 ? "" : "-" + QUALITIES[q];
         url = this.getConfig().getString("resource-pack-url" + suffix, "");
         sha = this.getConfig().getString("resource-pack-sha1" + suffix, "");
      }

      if (url == null || url.isBlank()) {
         url = this.getConfig().getString("resource-pack-url", "");
         sha = this.getConfig().getString("resource-pack-sha1", "");
      }

      if (!p.isOnline() || url == null || url.isBlank()) {
         return;
      }

      // baska sunucudan (lobi) kalmis paketleri temizle: transferle gelen istemci onlari hala tutuyor
      p.removeResourcePacks();
      p.setResourcePack(url, hex(sha), this.getConfig().getString("resource-pack-prompt", "§63D silah modelleri için paketi kabul et!"), false);
      this.packSource.put(p.getUniqueId(), "raw");
   }

   static byte[] hex(String sha) {
      if (sha == null || !sha.matches("[0-9a-fA-F]{40}")) {
         return null;
      }
      byte[] hash = new byte[20];
      for (int i = 0; i < 20; i++) {
         hash[i] = (byte) Integer.parseInt(sha.substring(i * 2, i * 2 + 2), 16);
      }
      return hash;
   }

   /** /animkalite [dusuk|orta|yuksek]: cekme/sarjor animasyonunun kare sayisi (istemcide oynar). */
   void animQualityCommand(Player p, String[] a) {
      int cur = this.anim.tier(p);
      if (a.length == 0) {
         p.sendMessage("§6Animasyon kalitesi: §e" + Anim.TIER_NAMES[cur]);
         net.md_5.bungee.api.chat.TextComponent line = new net.md_5.bungee.api.chat.TextComponent("§7Seç: ");
         for (int i = 0; i < 3; i++) {
            net.md_5.bungee.api.chat.TextComponent b = new net.md_5.bungee.api.chat.TextComponent((i == cur ? "§a§l" : "§b") + "[" + Anim.TIER_NAMES[i] + "] ");
            b.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/animkalite " + QUALITIES[i]));
            line.addExtra(b);
         }
         p.spigot().sendMessage(line);
         if (!this.anim.supported(p)) {
            p.sendMessage("§7(Animasyonlar 1.21.4 ve üstü sürümlerde görünür.)");
         }
         return;
      }

      String arg = a[0].toLowerCase(Locale.ROOT).replace("ü", "u").replace("ş", "s");
      int q = -1;
      for (int i = 0; i < 3; i++) {
         if (arg.equals(QUALITIES[i]) || arg.equals(String.valueOf(i + 1)) || arg.equals(String.valueOf(new int[]{20, 60, 120}[i]))) {
            q = i;
         }
      }

      if (q < 0) {
         p.sendMessage("§cKullanım: /animkalite dusuk|orta|yuksek");
         return;
      }

      if (q == cur) {
         p.sendMessage("§7Zaten §e" + Anim.TIER_NAMES[q] + "§7 animasyondasın.");
         return;
      }

      this.anim.setTier(p, q);
      p.sendMessage("§aAnimasyon kalitesi: §e" + Anim.TIER_NAMES[q] + "§a. Yeni paket yükleniyor...");
      if (q == 2) {
         p.sendMessage("§7Kasma olursa §e/animkalite orta§7 ya da §edusuk§7 yaz.");
      }
      this.swapPack(p);
   }

   /** /3dkalite [dusuk|orta|yuksek] */
   void qualityCommand(Player p, String[] a) {
      boolean fits = this.realPackFits(p);
      int cur = this.realPack(p) ? -1 : this.quality(p);
      if (a.length == 0) {
         p.sendMessage("§63D model kalitesi: §e" + (cur < 0 ? "Gerçek" : QUALITY_NAMES[cur]));
         net.md_5.bungee.api.chat.TextComponent line = new net.md_5.bungee.api.chat.TextComponent("§7Seç: ");
         if (fits) {
            net.md_5.bungee.api.chat.TextComponent b = new net.md_5.bungee.api.chat.TextComponent((cur < 0 ? "§a§l" : "§b") + "[Gerçek] ");
            b.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/3dkalite gercek"));
            b.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
               new net.md_5.bungee.api.chat.hover.content.Text("Varsayılan: moddakiyle aynı silahlar, eller ve hareketler")));
            line.addExtra(b);
         }
         String[] info = {"Eski/zayıf cihazlar için", "Daha düzgün modeller, çoğu bilgisayar için", "Detaylı modeller, iyi bilgisayarlar için",
            "Çok detaylı modeller, güçlü bilgisayarlar için", "En detaylı modeller, çok güçlü bilgisayarlar için"};
         for (int i = 0; i < QUALITIES.length; i++) {
            net.md_5.bungee.api.chat.TextComponent b = new net.md_5.bungee.api.chat.TextComponent((i == cur ? "§a§l" : "§b") + "[" + QUALITY_NAMES[i] + "] ");
            b.setClickEvent(new net.md_5.bungee.api.chat.ClickEvent(net.md_5.bungee.api.chat.ClickEvent.Action.RUN_COMMAND, "/3dkalite " + QUALITIES[i]));
            b.setHoverEvent(new net.md_5.bungee.api.chat.HoverEvent(net.md_5.bungee.api.chat.HoverEvent.Action.SHOW_TEXT,
               new net.md_5.bungee.api.chat.hover.content.Text(info[i])));
            line.addExtra(b);
         }
         p.spigot().sendMessage(line);
         return;
      }

      String arg = a[0].toLowerCase(Locale.ROOT).replace("ü", "u").replace("ş", "s").replace("ç", "c");
      NamespacedKey old = new NamespacedKey(this, "eskimodel");
      if (arg.equals("gercek")) {
         if (!fits) {
            p.sendMessage("§cGerçek silahlar için §eMinecraft 26.1§c ya da üstü gerekir.");
         } else if (cur < 0) {
            p.sendMessage("§7Zaten §eGerçek§7 kalitedesin.");
         } else {
            p.getPersistentDataContainer().remove(old);
            p.sendMessage("§a3D kalite: §eGerçek§a. Yeni paket yükleniyor...");
            this.swapPack(p);
         }
         return;
      }

      int q = -1;
      for (int i = 0; i < QUALITIES.length; i++) {
         if (arg.equals(QUALITIES[i]) || arg.equals(String.valueOf(i + 1)) || arg.replace(" ", "").equals("ekstrayuksek") && i == 3) {
            q = i;
         }
      }

      if (q < 0) {
         p.sendMessage("§cKullanım: /3dkalite " + (fits ? "gercek|" : "") + "dusuk|orta|yuksek|ekstra|ultra");
         return;
      }

      if (q == cur) {
         p.sendMessage("§7Zaten §e" + QUALITY_NAMES[q] + "§7 kalitedesin.");
         return;
      }

      p.getPersistentDataContainer().set(new NamespacedKey(this, "kalite"), org.bukkit.persistence.PersistentDataType.INTEGER, q);
      p.getPersistentDataContainer().set(old, org.bukkit.persistence.PersistentDataType.INTEGER, 1);
      p.sendMessage("§a3D kalite: §e" + QUALITY_NAMES[q] + "§a. Yeni paket yükleniyor...");
      if (q >= 2) {
         p.sendMessage("§7Kasma olursa daha düşük bir kalite seç: §e/3dkalite orta§7 ya da §edusuk");
      }
      if (q >= 3) {
         // ekstra/ultra modeller yuklenirken 2GB bellek yetmeyebilir; yetmezse oyun paketi kaldirir
         p.sendMessage("§6⚠ §e" + QUALITY_NAMES[q] + "§7 için Minecraft'a en az §e4GB bellek §7ayır (Başlatıcı → Kurulumlar → Düzenle → Diğer seçenekler → §f-Xmx4G§7). Silahlar normal Minecraft eşyası olarak görünürse bellek yetmemiştir: §e/3dkalite yuksek");
      }
      this.swapPack(p);
   }

   @EventHandler
   public void resourcePackStatus(org.bukkit.event.player.PlayerResourcePackStatusEvent e) {
      if (e.getStatus() != org.bukkit.event.player.PlayerResourcePackStatusEvent.Status.ACCEPTED) {
         this.getLogger().info(e.getPlayer().getName() + " paket " + e.getStatus() + " " + e.getID().toString().substring(0, 8) + " (" + this.packSource.get(e.getPlayer().getUniqueId()) + ")");
      }
      switch (e.getStatus()) {
         case DECLINED:
            e.getPlayer().sendMessage("§eSilah paketini reddettin; silahlar arbalet görünecek. §7Sunucu listesinde Strike → Düzenle → Sunucu kaynak paketleri: Açık yapıp tekrar gir.");
            break;
         case FAILED_DOWNLOAD:
         case INVALID_URL: {
            Player p = e.getPlayer();
            String src = this.packSource.get(p.getUniqueId());
            Long switched = this.packSwitchAt.get(p.getUniqueId());
            if (switched != null && System.currentTimeMillis() - switched < 3000L) {
               break; // ayni toplu indirmenin diger parcalari: yedek adres zaten gonderildi
            }
            this.getLogger().warning(p.getName() + " kaynak paketini indiremedi (" + src + ", " + e.getStatus() + ").");
            int q = this.quality(p);
            String key = this.packKey(p);
            if ("self".equals(src)) {
               // oyun portundan inmediyse jsDelivr parcalarini dene (yine ayni paket kimlikleri)
               this.packSource.put(p.getUniqueId(), "deneniyor");
               this.packSwitchAt.put(p.getUniqueId(), System.currentTimeMillis());
               if (!this.sendCdn(p, key)) {
                  this.sendRaw(p, key, q);
               }
            } else if ("cdn".equals(src)) {
               // jsDelivr inmediyse tek parca paketi GitHub'dan dene (parcalarin hepsi icin bir kez)
               this.packSource.put(p.getUniqueId(), "deneniyor");
               this.sendRaw(p, key, q);
               this.packSource.put(p.getUniqueId(), "raw-son");
            } else if ("raw".equals(src)) {
               this.packSource.put(p.getUniqueId(), "deneniyor");
               if (this.sendCdn(p, key)) {
                  this.packSource.put(p.getUniqueId(), "cdn-son");
               } else {
                  this.packSource.put(p.getUniqueId(), "bitti");
                  p.sendMessage("§cSilah paketi indirilemedi. §7Tekrar girmeyi dene.");
               }
            } else if ("raw-son".equals(src) || "cdn-son".equals(src)) {
               this.packSource.put(p.getUniqueId(), "bitti");
               p.sendMessage("§cSilah paketi indirilemedi. §7Tekrar girmeyi dene.");
            }
            break;
         }
         default:
      }
   }

   @EventHandler
   public void quit(PlayerQuitEvent var1) {
      this.packSource.remove(var1.getPlayer().getUniqueId());
      this.anim.forget(var1.getPlayer().getUniqueId());
      Player var2 = var1.getPlayer();
      var1.setQuitMessage(null);
      Game var3 = this.gameOf.remove(var2.getUniqueId());
      if (var3 != null) {
         var3.leave(var2);
      }

      this.leaveParty(var2, false);
      this.ranked.remove(var2.getUniqueId());
      this.invites.remove(var2.getUniqueId());
      this.webVerified.remove(var2.getUniqueId());
   }

   @EventHandler
   public void botTarget(org.bukkit.event.entity.EntityTargetEvent var1) {
      if (Bot.isBot(var1.getEntity())) {
         var1.setCancelled(true);
      }
   }

   @EventHandler
   public void botBurn(org.bukkit.event.entity.EntityCombustEvent var1) {
      if (Bot.isBot(var1.getEntity())) {
         var1.setCancelled(true);
      }
   }

   void help(Player var1) {
      var1.sendMessage("§6§lPISAN STRIKE §7— CS2 tarzı oyun");
      var1.sendMessage("§e1. §fParti Menüsü (yıldız) → Parti kur → Davet et.");
      var1.sendMessage("§e2. §fMod, harita, sınırsız para, istediğin item ve tur sayısını seç; §aMAÇI BAŞLAT§f.");
      var1.sendMessage("§e3. §fMaçta: §eSağ tık§f ateş (basılı tut: otomatik), §eSol tık§f dürbün, §eF§f ya da §eQ§f şarjör.");
      var1.sendMessage("§e4. §fMarket: zümrüt (9. slot) ya da §e/market§f — sadece doğduğun yerde ve tur başında.");
      var1.sendMessage("§e5. §fTeröristler bombayı A ya da B'ye kurar (sağ tık basılı), Anti-Teröristler bombaya sağ tıkı basılı tutarak imha eder.");
      if (this.modGuns.active(var1)) {
         var1.sendMessage("§e★ §fMod silahların açık: §eSol tık§f ateş, §eSağ tık§f dürbün / 3'lü atış, §eF§f şarjör. Silah elindeyken bombaya §eeğilerek bak§f: imha. Kapat: §f/modsilah");
      } else {
         this.modGuns.suggest(var1);
      }

      var1.sendMessage("§e6. §fParti Menüsü → Takımlar: kimin hangi takımda olacağını seç (1v1'den 5v5'e, 1v5 gibi).");
      var1.sendMessage("§e7. §fDereceli (elmas): 1v1-5v5 kuyruğu, ELO ve rütbe.");
      var1.sendMessage("§e8. §fHızlı Maç (elmas kılıç): dereceliyle aynı 1v1-5v5 kuyruğu, derecesiz.");
      var1.sendMessage("§e9. §f/botstrike: seçtiğin modu botlarla oyna, zorluğu seç.");
      var1.sendMessage("§7Komutlar: /parti, /market, /hizli, /dereceli, /botstrike, /ayril");
   }

   public boolean onCommand(CommandSender var1, Command var2, String var3, String[] var4) {
      if (var1 instanceof Player var5) {
         String var6 = var2.getName().toLowerCase(Locale.ROOT);
         switch (var6) {
            case "3dkalite":
               this.qualityCommand(var5, var4);
               break;
            case "animkalite":
               this.animQualityCommand(var5, var4);
               break;
            case "modsilah":
               this.modGuns.toggle(var5);
               break;
            case "market":
               this.openShop(var5);
               break;
            case "strikeadmin":
               if (!var5.hasPermission("pisanstrike.admin")) {
                  var5.sendMessage("§cYetkin yok.");
               } else if (var4.length >= 2 && var4[0].equalsIgnoreCase("ver") && Weapon.get(var4[1]) != null) {
                  Player var30x = var4.length >= 3 ? Bukkit.getPlayerExact(var4[2]) : var5;
                  if (var30x != null) {
                     Game var31x = this.gameOf.get(var30x.getUniqueId());
                     var30x.getInventory().addItem(new ItemStack[]{var31x != null ? var31x.newWeapon(Weapon.get(var4[1])) : this.item(Weapon.get(var4[1]), null)});
                     var5.sendMessage("§a" + Weapon.get(var4[1]).name + " verildi: " + var30x.getName());
                  }
               } else if (var4.length >= 1 && var4[0].equalsIgnoreCase("ates")) {
                  // test: baktigin yone sapmasiz tek mermi (duvar delme denemesi icin)
                  Game g = this.gameOf.get(var5.getUniqueId());
                  Weapon w = Weapon.get(var4.length >= 2 ? var4[1] : "ak47");
                  if (g == null || w == null || !w.gun()) {
                     var5.sendMessage("§cMacta degilsin ya da silah yok.");
                  } else {
                     g.bullet(var5, g.players.get(var5.getUniqueId()), w, var5.getEyeLocation(), var5.getEyeLocation().getDirection());
                  }
               } else {
                  var5.sendMessage("§7/strikeadmin ver <silah> [oyuncu] | ates [silah] · silahlar: " + String.join(", ", Weapon.ALL.keySet()));
               }
               break;
            case "hizli":
               if (var4.length > 0 && var4[0].matches("[1-5](v[1-5])?")) {
                  this.ranked.join(var5, Ranked.CASUAL + (var4[0].charAt(0) - '0'));
               } else if (var4.length > 0 && (var4[0].equalsIgnoreCase("ayril") || var4[0].equalsIgnoreCase("cik"))) {
                  this.ranked.leave(var5, true);
               } else {
                  this.ranked.openQuick(var5);
               }
               break;
            case "botstrike":
               if (this.gameOf.containsKey(var5.getUniqueId())) {
                  var5.sendMessage("§cZaten maçtasın.");
               } else {
                  this.ranked.remove(var5.getUniqueId());
                  this.openBots(var5);
               }
               break;
            case "dereceli":
               if (var4.length == 0) {
                  this.ranked.open(var5);
               } else if (var4[0].matches("[1-5](v[1-5])?")) {
                  this.ranked.join(var5, var4[0].charAt(0) - '0');
               } else if (var4[0].equalsIgnoreCase("ayril") || var4[0].equalsIgnoreCase("cik")) {
                  this.ranked.leave(var5, true);
               } else if (var4[0].equalsIgnoreCase("sira") || var4[0].equalsIgnoreCase("top")) {
                  int i = 1;
                  var5.sendMessage("§6§lDereceli sıralama");
                  for (Ranked.Stats st : this.ranked.top(10)) {
                     var5.sendMessage("§7" + i++ + ". §f" + st.name + " §7— §f" + st.elo + " " + Ranked.tier(st.elo) + " §7(" + st.wins + "G " + st.losses + "M)");
                  }
               } else {
                  Ranked.Stats st = this.ranked.of(var5.getUniqueId(), var5.getName());
                  var5.sendMessage("§7/dereceli [1v1..5v5|ayril|sira] · Senin ELO: §f" + st.elo + " " + Ranked.tier(st.elo));
               }
               break;
            case "ayril":
               if (this.gameOf.containsKey(var5.getUniqueId())) {
                  this.toLobby(var5);
               } else {
                  var5.sendMessage("§7Maçta değilsin.");
               }
               break;
            case "parti":
               if (var4.length == 0 || var4[0].equalsIgnoreCase("menu")) {
                  this.openParty(var5);
                  return true;
               }

               StrikePlugin.Party var8 = this.partyOf.get(var5.getUniqueId());
               String var9 = var4[0].toLowerCase(Locale.ROOT);
               switch (var9) {
                  case "kur":
                     this.create(var5);
                     return true;
                  case "davet":
                     Player var12 = var4.length > 1 ? Bukkit.getPlayerExact(var4[1]) : null;
                     if (var12 == null) {
                        var5.sendMessage("§cOyuncu bulunamadı.");
                     } else {
                        this.invite(var5, var12);
                     }

                     return true;
                  case "kabul":
                     Player var11 = var4.length > 1 ? Bukkit.getPlayerExact(var4[1]) : null;
                     if (var11 == null) {
                        var5.sendMessage("§cOyuncu bulunamadı.");
                     } else {
                        this.accept(var5, var11);
                     }

                     return true;
                  case "ayril":
                     this.leaveParty(var5, true);
                     return true;
                  case "baslat":
                     if (var8 != null && var8.leader.equals(var5.getUniqueId())) {
                        this.startGame(var5, var8);
                     } else {
                        var5.sendMessage("§cParti lideri değilsin.");
                     }

                     return true;
                  default:
                     var5.sendMessage("§7/parti [kur|davet <oyuncu>|kabul <lider>|ayril|baslat]");
                     return true;
               }
            default:
               return false;
         }

         return true;
      } else {
         var1.sendMessage("Sadece oyuncular.");
         return true;
      }
   }

   void startWebChannel() {
      Bukkit.getMessenger().registerIncomingPluginChannel(this, "pisan:web", (var1, var2, var3) -> {
         try {
            String var4 = new String(var3, StandardCharsets.UTF_8);
            JsonObject var5 = JsonParser.parseString(var4).getAsJsonObject();
            String var6 = this.getConfig().getString("web-relay-key", "").trim();
            if (var6.length() < 8 || !var5.has("key") || !var6.equals(var5.get("key").getAsString()) || !var2.getName().startsWith("(mobil)")) {
               var2.kickPlayer("Tarayıcı girişi doğrulanamadı.");
               return;
            }

            this.webVerified.add(var2.getUniqueId());
            this.getLogger().info("Tarayıcı oyuncusu doğrulandı: " + var2.getName());
         } catch (RuntimeException var7) {
            var2.kickPlayer("Tarayıcı girişi doğrulanamadı.");
         }
      });
   }

   static Block blockOf(Entity var0) {
      return var0.getLocation().getBlock();
   }

   static {
      for (Material var3 : Material.values()) {
         if (!var3.isLegacy() && var3.isItem() && !var3.isAir()) {
            ITEMS.add(var3);
         }
      }
   }

   static final class Menu implements InventoryHolder {
      final String kind;
      final int page;
      Inventory inv;

      Menu(String var1, int var2) {
         this.kind = var1;
         this.page = var2;
      }

      public Inventory getInventory() {
         return this.inv;
      }
   }

   static final class Party {
      UUID leader;
      final LinkedHashSet<UUID> members = new LinkedHashSet<>();
      Game.Mode mode = Game.Mode.COMP;
      String map = "col";
      boolean unlimited = false;
      boolean anyItem = false;
      int toWin = 9;
      Game game;
      /** lider tarafindan secilen takimlar: 0 = Takim 1 (T baslar), 1 = Takim 2 (CT baslar); olmayan = otomatik */
      final Map<UUID, Integer> team = new HashMap<>();
      /** 0 = normal parti mac, 1..5 = dereceli NvN */
      int ranked = 0;
      /** bot maci: bos yerler botlarla doldurulur */
      boolean bots = false;
      /** takim basina kisi (1..5); 2 = 2v2 */
      int botSize = 5;
      /** 0 Kolay, 1 Orta, 2 Zor, 3 Uzman */
      int botDiff = 1;
      /** harita secince hangi menuye donulecek */
      boolean botMenu = false;

      Party(UUID var1) {
         this.leader = var1;
         this.members.add(var1);
      }
   }
}
