package com.pisan.arcade;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Bed;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.TNTPrimed;
import org.bukkit.entity.TextDisplay;
import org.bukkit.entity.Villager;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Takımlı BedWars: 2-8 takım, ada jeneratörleri, elmas/zümrüt adaları, mağaza, takım yükseltmeleri. */
final class BedWarsGame extends ArcadeGame {
   private static final Material[] PICKAXES = new Material[]{null, Material.WOODEN_PICKAXE, Material.IRON_PICKAXE, Material.GOLDEN_PICKAXE, Material.DIAMOND_PICKAXE};
   private static final Material[] AXES = new Material[]{null, Material.WOODEN_AXE, Material.STONE_AXE, Material.IRON_AXE, Material.DIAMOND_AXE};
   private static final int[] PICK_EFF = new int[]{0, 1, 2, 3, 3};
   private static final int[] AXE_EFF = new int[]{0, 1, 1, 2, 3};
   private static final int[] PROT_COST = new int[]{2, 4, 8, 16};
   private static final int[] HASTE_COST = new int[]{2, 4};
   private static final int[] FORGE_COST = new int[]{2, 4, 6, 8};
   private static final double[] FORGE_SPEED = new double[]{1.0, 1.5, 2.0, 2.0, 3.0};
   private static final int[] DIAMOND_TICKS = new int[]{0, 600, 460, 300};
   private static final int[] EMERALD_TICKS = new int[]{0, 1300, 1000, 700};
   private static final String[] EVENT_NAMES = new String[]{"Elmas II", "Zümrüt II", "Elmas III", "Zümrüt III", "Yatak yok olma", "Oyun sonu"};
   private static final int[] EVENT_AT = new int[]{360, 720, 1080, 1440, 1800, 2700};

   private final List<Base> bases = new ArrayList<>();
   private final List<Gen> gens = new ArrayList<>();
   private final Map<UUID, int[]> gear = new HashMap<>();
   private final Map<UUID, Long> respawnAt = new HashMap<>();
   private final Map<UUID, Integer> finals = new HashMap<>();
   private final Map<UUID, Integer> bedsBroken = new HashMap<>();
   private final Map<UUID, Long> fireballCooldown = new HashMap<>();
   private final Set<UUID> shops = new HashSet<>();
   private final Set<UUID> upgraders = new HashSet<>();
   private final List<Location> protectedSpots = new ArrayList<>();
   private boolean[] sharp;
   private int[] prot;
   private int[] haste;
   private int[] forge;
   private boolean[] heal;
   private boolean[] trap;
   private int diamondTier = 1;
   private int emeraldTier = 1;
   private int eventIndex;
   private int r;

   static final class Base {
      int t;
      int cx;
      int cz;
      int fx;
      int fz;
      Block foot;
      Block head;
      Location spawn;
      boolean bed = true;
   }

   static final class Gen {
      Location at;
      Material item;
      int team;
      int timer;
      int cap;
      String kind;
      TextDisplay label;
   }

   BedWarsGame(Arcade arcade, ArcadeMode mode, int slot) {
      super(arcade, mode, slot);
   }

   int radius() {
      return (this.r == 0 ? 50 : this.r) + 14;
   }

   int minY() {
      return BASE_Y - 30;
   }

   int maxY() {
      return BASE_Y + 32;
   }

   // ---------------------------------------------------------------- harita

   void buildMap() {
      int n = this.teamCount;
      this.r = n <= 2 ? 34 : (n <= 4 ? 40 : (n <= 6 ? 46 : 50));
      this.sharp = new boolean[n];
      this.prot = new int[n];
      this.haste = new int[n];
      this.forge = new int[n];
      this.heal = new boolean[n];
      this.trap = new boolean[n];
      Random random = new Random(this.slot * 31L + n);

      for (int t = 0; t < n; t++) {
         double a = -Math.PI / 2.0 + Math.PI * 2.0 * t / n;
         Base b = new Base();
         b.t = t;
         b.cx = (int)Math.round(Math.cos(a) * this.r);
         b.cz = (int)Math.round(Math.sin(a) * this.r);
         double vx = -Math.cos(a);
         double vz = -Math.sin(a);
         if (Math.abs(vx) >= Math.abs(vz)) {
            b.fx = (int)Math.signum(vx);
            b.fz = 0;
         } else {
            b.fx = 0;
            b.fz = (int)Math.signum(vz);
         }

         int rx = -b.fz;
         int rz = b.fx;
         Material ring = this.dyed(t, "CONCRETE");
         this.island(b.cx, b.cz, 8, ring, Material.STONE_BRICKS, Material.POLISHED_ANDESITE, random);

         for (int k = -1; k <= 1; k++) {
            this.set(b.cx + b.fx * 7 + rx * k, BASE_Y, b.cz + b.fz * 7 + rz * k, ring);
         }

         b.foot = this.block(b.cx + b.fx * 5, BASE_Y + 1, b.cz + b.fz * 5);
         b.head = this.block(b.cx + b.fx * 6, BASE_Y + 1, b.cz + b.fz * 6);
         this.bed(b, t);
         this.set(b.cx - b.fx * 5, BASE_Y, b.cz - b.fz * 5, Material.IRON_BLOCK);
         Location genAt = this.at(b.cx - b.fx * 5, BASE_Y + 1.1, b.cz - b.fz * 5);
         this.gen(genAt, Material.IRON_INGOT, t, 48, "iron", false);
         this.gen(genAt, Material.GOLD_INGOT, t, 12, "gold", false);
         this.gen(genAt, Material.EMERALD, t, 2, "temerald", false);
         b.spawn = this.at(b.cx, BASE_Y + 1, b.cz);
         b.spawn.setYaw(yaw(b.fx, b.fz));
         this.protectedSpots.add(b.spawn);
         this.protectedSpots.add(genAt);
         Location shop = this.at(b.cx + rx * 5, BASE_Y + 1, b.cz + rz * 5);
         Location upg = this.at(b.cx - rx * 5, BASE_Y + 1, b.cz - rz * 5);
         shop.setYaw(yaw(-rx, -rz));
         upg.setYaw(yaw(rx, rz));
         this.set(b.cx + rx * 5, BASE_Y, b.cz + rz * 5, ring);
         this.set(b.cx - rx * 5, BASE_Y, b.cz - rz * 5, ring);
         this.villager(shop, "§a§lMAĞAZA", Villager.Profession.WEAPONSMITH, this.shops);
         this.villager(upg, "§d§lYÜKSELTMELER", Villager.Profession.LIBRARIAN, this.upgraders);
         this.protectedSpots.add(shop);
         this.protectedSpots.add(upg);
         this.label(this.at(b.cx + b.fx * 5.5, BASE_Y + 2.6, b.cz + b.fz * 5.5), this.teamName(t) + " §7yatağı");
         this.bases.add(b);
      }

      int dCount = Math.max(2, Math.min(n, 4));
      double dr = this.r * 0.62;

      for (int i = 0; i < dCount; i++) {
         double a = -Math.PI / 2.0 + Math.PI * 2.0 * (i + 0.5) / dCount;
         int x = (int)Math.round(Math.cos(a) * dr);
         int z = (int)Math.round(Math.sin(a) * dr);
         this.island(x, z, 4, Material.POLISHED_DIORITE, Material.SMOOTH_STONE, Material.SMOOTH_STONE, random);
         this.set(x, BASE_Y, z, Material.DIAMOND_BLOCK);
         Location at = this.at(x, BASE_Y + 1.1, z);
         this.gen(at, Material.DIAMOND, -1, 4, "diamond", true);
         this.protectedSpots.add(at);
      }

      this.island(0, 0, 10, Material.QUARTZ_BRICKS, Material.SMOOTH_QUARTZ, Material.CHISELED_QUARTZ_BLOCK, random);

      for (int s : new int[]{-3, 3}) {
         this.set(s, BASE_Y, 0, Material.EMERALD_BLOCK);
         Location at = this.at(s, BASE_Y + 1.1, 0.0);
         this.gen(at, Material.EMERALD, -1, 2, "emerald", true);
         this.protectedSpots.add(at);
      }

      for (int[] p : new int[][]{{-7, -7}, {7, -7}, {-7, 7}, {7, 7}}) {
         for (int y = 1; y <= 4; y++) {
            this.set(p[0], BASE_Y + y, p[1], y == 4 ? Material.SEA_LANTERN : Material.QUARTZ_PILLAR);
         }
      }
   }

   static float yaw(int fx, int fz) {
      return (float)Math.toDegrees(Math.atan2(-fx, fz));
   }

   private void island(int cx, int cz, int radius, Material ring, Material inner, Material accent, Random random) {
      for (int dx = -radius; dx <= radius; dx++) {
         for (int dz = -radius; dz <= radius; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d <= radius + 0.3) {
               Material top = d > radius - 1.1 ? ring : ((dx + dz & 3) == 0 ? accent : inner);
               this.set(cx + dx, BASE_Y, cz + dz, top);
               int depth = (int)Math.round((radius + 0.5 - d) * 0.9) + random.nextInt(2);

               for (int k = 1; k <= depth; k++) {
                  Material m = k == 1 ? Material.DIRT : (random.nextInt(5) == 0 ? Material.ANDESITE : (random.nextInt(6) == 0 ? Material.COBBLESTONE : Material.STONE));
                  this.set(cx + dx, BASE_Y - k, cz + dz, m);
               }
            }
         }
      }
   }

   private void bed(Base b, int t) {
      Material m = this.dyed(t, "BED");
      BlockFace face = b.fx == 1 ? BlockFace.EAST : (b.fx == -1 ? BlockFace.WEST : (b.fz == 1 ? BlockFace.SOUTH : BlockFace.NORTH));
      Bed foot = (Bed)Bukkit.createBlockData(m);
      foot.setPart(Bed.Part.FOOT);
      foot.setFacing(face);
      Bed head = (Bed)Bukkit.createBlockData(m);
      head.setPart(Bed.Part.HEAD);
      head.setFacing(face);
      b.foot.setBlockData(foot, false);
      b.head.setBlockData(head, false);
   }

   private void gen(Location at, Material item, int t, int cap, String kind, boolean label) {
      Gen g = new Gen();
      g.at = at;
      g.item = item;
      g.team = t;
      g.cap = cap;
      g.kind = kind;
      g.timer = 40;
      if (label) {
         g.label = this.label(at.clone().add(0.0, 2.2, 0.0), "");
      }

      this.gens.add(g);
   }

   private TextDisplay label(Location at, String text) {
      return this.world.spawn(at, TextDisplay.class, d -> {
         d.setBillboard(Display.Billboard.CENTER);
         d.setText(text);
         d.setPersistent(false);
         d.setShadowed(true);
         d.setViewRange(0.5F);
      });
   }

   private void villager(Location at, String name, Villager.Profession profession, Set<UUID> into) {
      Villager v = this.world.spawn(at, Villager.class, e -> {
         e.setAI(false);
         e.setInvulnerable(true);
         e.setSilent(true);
         e.setCustomName(name);
         e.setCustomNameVisible(true);
         e.setPersistent(false);
         e.setRemoveWhenFarAway(false);
         e.setCollidable(false);
         e.setProfession(profession);
      });
      into.add(v.getUniqueId());
   }

   // ---------------------------------------------------------------- başlangıç ve tik

   void begin() {
      for (Player p : this.online()) {
         this.gear.put(p.getUniqueId(), new int[4]);
         this.respawn(p);
      }

      this.message("§c§lBEDWARS §8» §7Yatağını koru, diğer takımların yataklarını kır!");
      this.message("§7Demir ve altın adanda çıkar. §aMağaza §7ve §dYükseltmeler §7köylülerine sağ tıkla.");
      this.message("§7Ortadaki adalarda §bElmas §7(takım yükseltmesi) ve §2Zümrüt §7çıkar.");
   }

   Base base(int t) {
      return this.bases.get(t);
   }

   private void respawn(Player p) {
      UUID id = p.getUniqueId();
      this.respawnAt.remove(id);
      Base b = this.base(this.team.get(id));
      this.plugin.clean(p);
      p.setGameMode(org.bukkit.GameMode.SURVIVAL);
      this.plugin.teleport(p, b.spawn);
      this.equip(p);
      p.setNoDamageTicks(60);
   }

   private void equip(Player p) {
      int t = this.team.get(p.getUniqueId());
      int[] g = this.gear.computeIfAbsent(p.getUniqueId(), k -> new int[4]);
      p.getInventory().addItem(this.weapon(Material.WOODEN_SWORD, t));
      if (g[1] > 0) {
         p.getInventory().addItem(this.tool(PICKAXES[g[1]], PICK_EFF[g[1]], "§fKazma"));
      }

      if (g[2] > 0) {
         p.getInventory().addItem(this.weapon(AXES[g[2]], t));
      }

      if (g[3] > 0) {
         p.getInventory().addItem(this.tool(Material.SHEARS, 0, "§fMakas"));
      }

      this.armor(p);
      this.effects(p);
   }

   private void armor(Player p) {
      int t = this.team.get(p.getUniqueId());
      int tier = this.gear.get(p.getUniqueId())[0];
      ItemStack[] set = new ItemStack[]{
         tier == 0 ? this.leather(Material.LEATHER_BOOTS, t) : this.plain(tier == 1 ? Material.CHAINMAIL_BOOTS : (tier == 2 ? Material.IRON_BOOTS : Material.DIAMOND_BOOTS)),
         tier == 0 ? this.leather(Material.LEATHER_LEGGINGS, t) : this.plain(tier == 1 ? Material.CHAINMAIL_LEGGINGS : (tier == 2 ? Material.IRON_LEGGINGS : Material.DIAMOND_LEGGINGS)),
         this.leather(Material.LEATHER_CHESTPLATE, t),
         this.leather(Material.LEATHER_HELMET, t)
      };

      for (ItemStack i : set) {
         if (this.prot[t] > 0) {
            i.addUnsafeEnchantment(Enchantment.PROTECTION, this.prot[t]);
         }
      }

      p.getInventory().setArmorContents(set);
   }

   private void effects(Player p) {
      int t = this.team.get(p.getUniqueId());
      if (this.haste[t] > 0) {
         p.addPotionEffect(new PotionEffect(PotionEffectType.HASTE, 200, this.haste[t] - 1, true, false));
      }
   }

   private ItemStack plain(Material m) {
      ItemStack i = new ItemStack(m);
      ItemMeta meta = i.getItemMeta();
      meta.setUnbreakable(true);
      i.setItemMeta(meta);
      return i;
   }

   private ItemStack leather(Material m, int t) {
      ItemStack i = this.plain(m);
      LeatherArmorMeta meta = (LeatherArmorMeta)i.getItemMeta();
      meta.setColor(COLORS[t % COLORS.length]);
      i.setItemMeta(meta);
      return i;
   }

   private ItemStack weapon(Material m, int t) {
      ItemStack i = this.plain(m);
      if (this.sharp[t]) {
         i.addUnsafeEnchantment(Enchantment.SHARPNESS, 1);
      }

      if (m.name().endsWith("_AXE")) {
         i.addUnsafeEnchantment(Enchantment.EFFICIENCY, AXE_EFF[Math.max(1, Arrays.asList(AXES).indexOf(m))]);
      }

      return i;
   }

   private ItemStack tool(Material m, int eff, String name) {
      ItemStack i = this.plain(m);
      if (eff > 0) {
         i.addUnsafeEnchantment(Enchantment.EFFICIENCY, eff);
      }

      return i;
   }

   void live() {
      long sec = this.liveTicks / 20L;

      for (Gen g : this.gens) {
         if (g.team >= 0 && "temerald".equals(g.kind) && this.forge[g.team] < 3) {
            continue;
         }

         if (--g.timer <= 0) {
            g.timer = this.interval(g);
            if (this.near(g) < g.cap) {
               Item it = this.world.dropItem(g.at, new ItemStack(g.item));
               it.setVelocity(new Vector(0, 0, 0));
               if (g.team < 0) {
                  it.setUnlimitedLifetime(true);
               }
            }
         }

         if (g.label != null && this.liveTicks % 20L == 0L) {
            boolean dia = g.item == Material.DIAMOND;
            int tier = dia ? this.diamondTier : this.emeraldTier;
            g.label.setText((dia ? "§b§lELMAS" : "§2§lZÜMRÜT") + " §e" + "I".repeat(tier) + "\n§7" + (g.timer + 19) / 20 + " sn");
         }
      }

      if (this.liveTicks % 20L == 0L) {
         while (this.eventIndex < EVENT_AT.length && sec >= EVENT_AT[this.eventIndex]) {
            this.event(this.eventIndex++);
         }

         for (Map.Entry<UUID, Long> e : new ArrayList<>(this.respawnAt.entrySet())) {
            Player p = Bukkit.getPlayer(e.getKey());
            if (p == null) {
               this.respawnAt.remove(e.getKey());
            } else {
               long left = (e.getValue() - this.liveTicks + 19L) / 20L;
               if (left <= 0L) {
                  this.respawn(p);
                  p.sendTitle("§a§lYENİDEN DOĞDUN", "", 0, 20, 5);
               } else {
                  p.sendTitle("§c§lÖLDÜN", "§e" + left + " §7saniye sonra yeniden doğacaksın", 0, 25, 0);
               }
            }
         }
      }

      if (this.liveTicks % 40L == 0L) {
         for (Player p : this.online()) {
            if (this.alive.contains(p.getUniqueId()) && !this.respawnAt.containsKey(p.getUniqueId())) {
               int t = this.team.get(p.getUniqueId());
               this.effects(p);
               Base b = this.base(t);
               if (this.heal[t] && this.flat(p.getLocation(), b.cx, b.cz) < 12.0) {
                  p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 60, 0, true, false));
               }
            }
         }
      }

      if (this.liveTicks % 10L == 0L) {
         this.traps();
      }
   }

   private int interval(Gen g) {
      switch (g.kind) {
         case "iron":
            return (int)Math.round(16.0 / FORGE_SPEED[this.forge[g.team]]);
         case "gold":
            return (int)Math.round(120.0 / FORGE_SPEED[this.forge[g.team]]);
         case "temerald":
            return this.forge[g.team] >= 4 ? 600 : 1000;
         case "diamond":
            return DIAMOND_TICKS[this.diamondTier];
         default:
            return EMERALD_TICKS[this.emeraldTier];
      }
   }

   private int near(Gen g) {
      int n = 0;

      for (Entity e : this.world.getNearbyEntities(g.at, 1.6, 1.6, 1.6)) {
         if (e instanceof Item && ((Item)e).getItemStack().getType() == g.item) {
            n += ((Item)e).getItemStack().getAmount();
         }
      }

      return n;
   }

   private double flat(Location l, int dx, int dz) {
      double x = l.getX() - (this.center.getX() + dx);
      double z = l.getZ() - (this.center.getZ() + dz);
      return Math.sqrt(x * x + z * z);
   }

   private void event(int i) {
      switch (i) {
         case 0:
         case 2:
            this.diamondTier = i == 0 ? 2 : 3;
            this.message("§b§lELMAS JENERATÖRLERİ §7seviye §e" + "I".repeat(this.diamondTier) + " §7oldu!");
            break;
         case 1:
         case 3:
            this.emeraldTier = i == 1 ? 2 : 3;
            this.message("§2§lZÜMRÜT JENERATÖRLERİ §7seviye §e" + "I".repeat(this.emeraldTier) + " §7oldu!");
            break;
         case 4:
            for (Base b : this.bases) {
               if (b.bed) {
                  this.destroyBed(b, null);
               }
            }

            this.title("§c§lYATAKLAR YOK OLDU", "§7Artık kimse yeniden doğamaz!");
            break;
         default:
            int best = -1;
            int bestAlive = 0;
            boolean tie = false;

            for (int t = 0; t < this.teamCount; t++) {
               int a = this.aliveIn(t);
               if (a > bestAlive) {
                  best = t;
                  bestAlive = a;
                  tie = false;
               } else if (a == bestAlive && a > 0) {
                  tie = true;
               }
            }

            this.finish(tie ? -1 : best);
      }

      this.sound(Sound.BLOCK_NOTE_BLOCK_PLING, 1.4F);
   }

   private void traps() {
      for (Player p : this.online()) {
         UUID id = p.getUniqueId();
         if (this.alive.contains(id) && !this.respawnAt.containsKey(id)) {
            int mine = this.team.get(id);

            for (Base b : this.bases) {
               if (b.t != mine && this.trap[b.t] && this.flat(p.getLocation(), b.cx, b.cz) < 10.0) {
                  this.trap[b.t] = false;
                  p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 160, 0));
                  p.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 160, 1));
                  p.sendMessage("§c§lTUZAĞA DÜŞTÜN!");

                  for (Player m : this.teamPlayers(b.t)) {
                     m.sendTitle("§c§lTUZAK TETİKLENDİ!", this.colored(p) + " §7adana girdi", 0, 40, 10);
                     m.playSound(m.getLocation(), Sound.ENTITY_ENDERMAN_TELEPORT, 1.0F, 0.6F);
                  }
               }
            }
         }
      }
   }

   // ---------------------------------------------------------------- ölüm ve yatak

   boolean died(Player p, Player killer) {
      UUID id = p.getUniqueId();
      int t = this.team.get(id);
      int[] g = this.gear.get(id);
      if (g != null) {
         g[1] = g[1] > 1 ? g[1] - 1 : g[1];
         g[2] = g[2] > 1 ? g[2] - 1 : g[2];
      }

      if (killer != null && this.alive.contains(killer.getUniqueId())) {
         int[] counts = new int[4];
         Material[] cur = new Material[]{Material.IRON_INGOT, Material.GOLD_INGOT, Material.DIAMOND, Material.EMERALD};

         for (ItemStack i : p.getInventory().getContents()) {
            if (i != null) {
               for (int c = 0; c < 4; c++) {
                  if (i.getType() == cur[c]) {
                     counts[c] += i.getAmount();
                  }
               }
            }
         }

         StringBuilder got = new StringBuilder();
         String[] names = new String[]{"§f+%d Demir", "§6+%d Altın", "§b+%d Elmas", "§2+%d Zümrüt"};

         for (int c = 0; c < 4; c++) {
            if (counts[c] > 0) {
               killer.getInventory().addItem(new ItemStack(cur[c], counts[c]));
               got.append(String.format(names[c], counts[c])).append(" ");
            }
         }

         if (got.length() > 0) {
            killer.sendMessage(got.toString().trim());
         }
      }

      p.getInventory().clear();
      boolean finalKill = !this.base(t).bed;
      if (finalKill) {
         if (killer != null) {
            this.finals.merge(killer.getUniqueId(), 1, Integer::sum);
            this.arcade.stats.add(killer.getUniqueId(), "finals", 1);
            this.arcade.stats.add(killer.getUniqueId(), "xp", 20);
         }

         Bukkit.getScheduler().runTask(this.plugin, () -> {
            if (this.state == State.LIVE && this.aliveIn(t) == 0) {
               this.message("§c§lTAKIM ELENDİ §8» " + this.teamName(t) + " §7takımı oyundan çıktı!");
            }
         });
         return true;
      } else {
         this.spectate(p);
         this.respawnAt.put(id, this.liveTicks + 100L);
         p.sendTitle("§c§lÖLDÜN", "§e5 §7saniye sonra yeniden doğacaksın", 0, 25, 0);
         return false;
      }
   }

   void onBreak(BlockBreakEvent e) {
      Block b = e.getBlock();
      if (b.getType().name().endsWith("_BED")) {
         for (Base base : this.bases) {
            if (base.bed && (b.equals(base.foot) || b.equals(base.head))) {
               e.setCancelled(true);
               if (this.team.get(e.getPlayer().getUniqueId()) == base.t) {
                  e.getPlayer().sendMessage("§cKendi yatağını kıramazsın!");
               } else {
                  this.destroyBed(base, e.getPlayer());
               }

               return;
            }
         }

         e.setCancelled(true);
      } else {
         super.onBreak(e);
         if (!e.isCancelled()) {
            e.setDropItems(true);
         }
      }
   }

   private void destroyBed(Base base, Player by) {
      base.bed = false;
      base.foot.setType(Material.AIR, false);
      base.head.setType(Material.AIR, false);
      if (by != null) {
         this.bedsBroken.merge(by.getUniqueId(), 1, Integer::sum);
         this.arcade.stats.add(by.getUniqueId(), "beds", 1);
         this.arcade.stats.add(by.getUniqueId(), "xp", 30);
         this.message("§f§lYATAK YOK EDİLDİ §8» " + this.teamName(base.t) + " §7yatağı " + this.colored(by) + " §7tarafından kırıldı!");
      }

      for (Player m : this.teamPlayers(base.t)) {
         m.sendTitle("§c§lYATAĞIN YOK EDİLDİ!", "§7Artık yeniden doğamazsın", 5, 60, 10);
         m.playSound(m.getLocation(), Sound.ENTITY_WITHER_DEATH, 0.7F, 1.0F);
      }

      for (Player o : this.online()) {
         if (this.team.getOrDefault(o.getUniqueId(), -1) != base.t) {
            o.playSound(o.getLocation(), Sound.ENTITY_ENDER_DRAGON_GROWL, 0.6F, 1.2F);
         }
      }
   }

   boolean canPlace(Player p, Block b) {
      if (!this.insideBuild(b)) {
         p.sendMessage("§cBuraya blok koyamazsın (harita sınırı).");
         return false;
      } else {
         for (Location l : this.protectedSpots) {
            double dx = b.getX() + 0.5 - l.getX();
            double dz = b.getZ() + 0.5 - l.getZ();
            if (dx * dx + dz * dz < 2.3 && b.getY() >= BASE_Y && b.getY() <= BASE_Y + 3) {
               p.sendMessage("§cBu alan korumalı.");
               return false;
            }
         }

         return true;
      }
   }

   void onPlace(BlockPlaceEvent e) {
      Block b = e.getBlockPlaced();
      if (b.getType() == Material.TNT) {
         e.setCancelled(true);
         if (this.canPlace(e.getPlayer(), b)) {
            this.take(e.getPlayer(), e.getHand(), Material.TNT);
            Player owner = e.getPlayer();
            this.world.spawn(b.getLocation().add(0.5, 0.0, 0.5), TNTPrimed.class, t -> {
               t.setFuseTicks(52);
               t.setSource(owner);
            });
         }
      } else {
         super.onPlace(e);
      }
   }

   private void take(Player p, EquipmentSlot hand, Material type) {
      ItemStack held = hand == EquipmentSlot.OFF_HAND ? p.getInventory().getItemInOffHand() : p.getInventory().getItemInMainHand();
      if (held != null && held.getType() == type) {
         held.setAmount(held.getAmount() - 1);
      }
   }

   void onExplode(EntityExplodeEvent e) {
      boolean fireball = e.getEntity() instanceof Fireball;
      e.blockList().removeIf(b -> {
         String n = b.getType().name();
         return !this.placed.contains(key(b)) || n.contains("GLASS") || n.equals("OBSIDIAN") || fireball && n.equals("END_STONE");
      });

      for (Block b : e.blockList()) {
         this.placed.remove(key(b));
      }

      e.setYield(0.0F);
   }

   void onDamage(EntityDamageEvent e, Player victim, Player attacker) {
      if (e.getCause() == DamageCause.ENTITY_EXPLOSION || e.getCause() == DamageCause.BLOCK_EXPLOSION) {
         e.setDamage(e.getDamage() * (victim.equals(attacker) ? 0.15 : 0.35));
      }
   }

   void onInteract(PlayerInteractEvent e) {
      ItemStack held = e.getItem();
      if (held != null && held.getType() == Material.FIRE_CHARGE && (e.getAction().name().startsWith("RIGHT"))) {
         e.setCancelled(true);
         Player p = e.getPlayer();
         long now = System.currentTimeMillis();
         Long last = this.fireballCooldown.get(p.getUniqueId());
         if (last == null || now - last >= 500L) {
            this.fireballCooldown.put(p.getUniqueId(), now);
            this.take(p, e.getHand(), Material.FIRE_CHARGE);
            Fireball f = p.launchProjectile(Fireball.class, p.getLocation().getDirection().multiply(1.6));
            f.setYield(2.2F);
            f.setIsIncendiary(false);
            p.playSound(p.getLocation(), Sound.ENTITY_GHAST_SHOOT, 0.8F, 1.2F);
         }
      }
   }

   void onInteractEntity(PlayerInteractEntityEvent e) {
      UUID id = e.getRightClicked().getUniqueId();
      if (this.shops.contains(id)) {
         this.openShop(e.getPlayer());
      } else if (this.upgraders.contains(id)) {
         this.openUpgrades(e.getPlayer());
      }
   }

   void onMove(PlayerMoveEvent e) {
   }

   void forget(UUID id) {
      this.respawnAt.remove(id);
   }

   void ended() {
      for (Gen g : this.gens) {
         if (g.label != null) {
            g.label.remove();
         }
      }
   }

   // ---------------------------------------------------------------- mağaza

   private static final class Offer {
      final int slot;
      final String id;
      final ItemStack icon;
      final Material currency;
      final int price;

      Offer(int slot, String id, ItemStack icon, Material currency, int price) {
         this.slot = slot;
         this.id = id;
         this.icon = icon;
         this.currency = currency;
         this.price = price;
      }
   }

   private static String currency(Material m, int n) {
      if (m == Material.IRON_INGOT) {
         return "§f" + n + " Demir";
      } else if (m == Material.GOLD_INGOT) {
         return "§6" + n + " Altın";
      } else {
         return m == Material.DIAMOND ? "§b" + n + " Elmas" : "§2" + n + " Zümrüt";
      }
   }

   private static int count(Player p, Material m) {
      int n = 0;

      for (ItemStack i : p.getInventory().getContents()) {
         if (i != null && i.getType() == m) {
            n += i.getAmount();
         }
      }

      return n;
   }

   private static void pay(Player p, Material m, int n) {
      ItemStack[] contents = p.getInventory().getContents();

      for (int s = 0; s < contents.length && n > 0; s++) {
         ItemStack i = contents[s];
         if (i != null && i.getType() == m) {
            int take = Math.min(n, i.getAmount());
            i.setAmount(i.getAmount() - take);
            n -= take;
         }
      }
   }

   private ItemStack named(Material m, int amount, String name) {
      ItemStack i = new ItemStack(m, amount);
      ItemMeta meta = i.getItemMeta();
      if (name != null) {
         meta.setDisplayName(name);
      }

      i.setItemMeta(meta);
      return i;
   }

   private ItemStack potion(String name, PotionEffectType type, int seconds, int amp, org.bukkit.Color color) {
      ItemStack i = new ItemStack(Material.POTION);
      PotionMeta meta = (PotionMeta)i.getItemMeta();
      meta.addCustomEffect(new PotionEffect(type, seconds * 20, amp), true);
      meta.setColor(color);
      meta.setDisplayName(name);
      i.setItemMeta(meta);
      return i;
   }

   private List<Offer> offers(Player p) {
      int t = this.team.get(p.getUniqueId());
      int[] g = this.gear.get(p.getUniqueId());
      List<Offer> o = new ArrayList<>();
      o.add(new Offer(10, "wool", this.named(this.dyed(t, "WOOL"), 16, "§fYün"), Material.IRON_INGOT, 4));
      o.add(new Offer(11, "clay", this.named(this.dyed(t, "TERRACOTTA"), 16, "§fSertleştirilmiş Kil"), Material.IRON_INGOT, 12));
      o.add(new Offer(12, "glass", this.named(this.dyed(t, "STAINED_GLASS"), 4, "§fPatlamaya Dayanıklı Cam"), Material.IRON_INGOT, 12));
      o.add(new Offer(13, "endstone", this.named(Material.END_STONE, 12, "§fEnd Taşı"), Material.IRON_INGOT, 24));
      o.add(new Offer(14, "wood", this.named(Material.OAK_PLANKS, 16, "§fTahta"), Material.GOLD_INGOT, 4));
      o.add(new Offer(15, "ladder", this.named(Material.LADDER, 8, "§fMerdiven"), Material.IRON_INGOT, 4));
      o.add(new Offer(16, "obsidian", this.named(Material.OBSIDIAN, 4, "§fObsidyen"), Material.EMERALD, 4));
      o.add(new Offer(19, "stone_sword", this.named(Material.STONE_SWORD, 1, "§fTaş Kılıç"), Material.IRON_INGOT, 10));
      o.add(new Offer(20, "iron_sword", this.named(Material.IRON_SWORD, 1, "§fDemir Kılıç"), Material.GOLD_INGOT, 7));
      o.add(new Offer(21, "diamond_sword", this.named(Material.DIAMOND_SWORD, 1, "§fElmas Kılıç"), Material.EMERALD, 4));
      o.add(new Offer(22, "kb_stick", this.named(Material.STICK, 1, "§fGeri İtme Çubuğu"), Material.GOLD_INGOT, 5));
      o.add(new Offer(23, "bow", this.named(Material.BOW, 1, "§fYay"), Material.GOLD_INGOT, 12));
      o.add(new Offer(24, "power_bow", this.named(Material.BOW, 1, "§fGüçlü Yay §7(Güç I)"), Material.GOLD_INGOT, 20));
      o.add(new Offer(25, "arrows", this.named(Material.ARROW, 8, "§fOk"), Material.GOLD_INGOT, 2));
      o.add(new Offer(28, "chain", this.named(Material.CHAINMAIL_BOOTS, 1, "§fKalıcı Zincir Zırh"), Material.IRON_INGOT, 24));
      o.add(new Offer(29, "iron_armor", this.named(Material.IRON_BOOTS, 1, "§fKalıcı Demir Zırh"), Material.GOLD_INGOT, 12));
      o.add(new Offer(30, "diamond_armor", this.named(Material.DIAMOND_BOOTS, 1, "§fKalıcı Elmas Zırh"), Material.EMERALD, 6));
      o.add(new Offer(31, "shears", this.named(Material.SHEARS, 1, "§fKalıcı Makas"), Material.IRON_INGOT, 20));
      int pick = Math.min(4, g[1] + 1);
      int[] pickCost = new int[]{0, 10, 10, 3, 6};
      Material[] pickCur = new Material[]{null, Material.IRON_INGOT, Material.IRON_INGOT, Material.GOLD_INGOT, Material.GOLD_INGOT};
      o.add(new Offer(32, "pickaxe", this.named(PICKAXES[pick], 1, g[1] >= 4 ? "§aKazma (en üst seviye)" : "§fKazma §7(seviye " + pick + ")"), pickCur[pick], g[1] >= 4 ? 0 : pickCost[pick]));
      int axe = Math.min(4, g[2] + 1);
      o.add(new Offer(33, "axe", this.named(AXES[axe], 1, g[2] >= 4 ? "§aBalta (en üst seviye)" : "§fBalta §7(seviye " + axe + ")"), pickCur[axe], g[2] >= 4 ? 0 : pickCost[axe]));
      o.add(new Offer(34, "invis", this.potion("§fGörünmezlik İksiri §7(30 sn)", PotionEffectType.INVISIBILITY, 30, 0, org.bukkit.Color.SILVER), Material.EMERALD, 2));
      o.add(new Offer(37, "gapple", this.named(Material.GOLDEN_APPLE, 1, "§fAltın Elma"), Material.GOLD_INGOT, 3));
      o.add(new Offer(38, "fireball", this.named(Material.FIRE_CHARGE, 1, "§6Ateş Topu §7[Sağ tık]"), Material.IRON_INGOT, 40));
      o.add(new Offer(39, "tnt", this.named(Material.TNT, 1, "§cTNT §7(kendiliğinden yanar)"), Material.GOLD_INGOT, 4));
      o.add(new Offer(40, "pearl", this.named(Material.ENDER_PEARL, 1, "§fEnder İncisi"), Material.EMERALD, 4));
      o.add(new Offer(41, "water", this.named(Material.WATER_BUCKET, 1, "§fSu Kovası"), Material.GOLD_INGOT, 3));
      o.add(new Offer(42, "speed", this.potion("§fHız İksiri II §7(45 sn)", PotionEffectType.SPEED, 45, 1, org.bukkit.Color.AQUA), Material.EMERALD, 1));
      o.add(new Offer(43, "jump", this.potion("§fZıplama İksiri V §7(45 sn)", PotionEffectType.JUMP_BOOST, 45, 4, org.bukkit.Color.LIME), Material.EMERALD, 1));
      return o;
   }

   private void openShop(Player p) {
      Arcade.Menu holder = new Arcade.Menu("shop", this);
      Inventory inv = Bukkit.createInventory(holder, 54, "§8BedWars Mağazası");
      holder.inventory = inv;
      ItemStack pane = Menus.item(Material.GRAY_STAINED_GLASS_PANE, " ");

      for (int i = 0; i < 54; i++) {
         inv.setItem(i, pane);
      }

      inv.setItem(1, Menus.item(Material.WHITE_WOOL, "§e§lBLOKLAR"));
      inv.setItem(2, Menus.item(Material.GOLDEN_SWORD, "§e§lSİLAHLAR"));
      inv.setItem(3, Menus.item(Material.CHAINMAIL_CHESTPLATE, "§e§lZIRH & ALETLER"));
      inv.setItem(4, Menus.item(Material.TNT, "§e§lARAÇLAR"));
      inv.setItem(6, Menus.item(Material.IRON_INGOT, "§fDemir: §f" + count(p, Material.IRON_INGOT), "§6Altın: " + count(p, Material.GOLD_INGOT), "§bElmas: " + count(p, Material.DIAMOND), "§2Zümrüt: " + count(p, Material.EMERALD)));

      for (Offer o : this.offers(p)) {
         ItemStack icon = o.icon.clone();
         ItemMeta meta = icon.getItemMeta();
         List<String> lore = new ArrayList<>();
         if (o.price <= 0) {
            lore.add("§aEn üst seviyedesin");
         } else {
            lore.add("§7Fiyat: " + currency(o.currency, o.price));
            lore.add("");
            lore.add(count(p, o.currency) >= o.price ? "§e▶ Satın almak için tıkla" : "§cYeterli kaynağın yok");
         }

         meta.setLore(lore);
         icon.setItemMeta(meta);
         inv.setItem(o.slot, icon);
      }

      inv.setItem(49, Menus.item(Material.BARRIER, "§cKapat"));
      p.openInventory(inv);
   }

   private void openUpgrades(Player p) {
      int t = this.team.get(p.getUniqueId());
      Arcade.Menu holder = new Arcade.Menu("upgrades", this);
      Inventory inv = Bukkit.createInventory(holder, 36, "§8Takım Yükseltmeleri");
      holder.inventory = inv;
      ItemStack pane = Menus.item(Material.GRAY_STAINED_GLASS_PANE, " ");

      for (int i = 0; i < 36; i++) {
         inv.setItem(i, pane);
      }

      int dia = count(p, Material.DIAMOND);
      inv.setItem(10, this.upgradeIcon(Material.IRON_SWORD, "Keskin Kılıçlar", "Takımın kılıç ve baltaları Keskinlik I alır.", this.sharp[t] ? -1 : 4, dia));
      inv.setItem(11, this.upgradeIcon(Material.IRON_CHESTPLATE, "Güçlendirilmiş Zırh " + roman(this.prot[t] + 1), "Takımın zırhı Koruma alır. (" + this.prot[t] + "/4)", this.prot[t] >= 4 ? -1 : PROT_COST[this.prot[t]], dia));
      inv.setItem(12, this.upgradeIcon(Material.GOLDEN_PICKAXE, "Çılgın Madenci " + roman(this.haste[t] + 1), "Takımına kalıcı Hız (Haste) verir. (" + this.haste[t] + "/2)", this.haste[t] >= 2 ? -1 : HASTE_COST[this.haste[t]], dia));
      inv.setItem(13, this.upgradeIcon(Material.FURNACE, "Demir Ocağı " + roman(this.forge[t] + 1), "Ada jeneratörü hızlanır. III: zümrüt de çıkar. (" + this.forge[t] + "/4)", this.forge[t] >= 4 ? -1 : FORGE_COST[this.forge[t]], dia));
      inv.setItem(14, this.upgradeIcon(Material.BEACON, "İyileşme Havuzu", "Adanızdayken can yenilenmesi.", this.heal[t] ? -1 : 1, dia));
      inv.setItem(16, this.upgradeIcon(Material.TRIPWIRE_HOOK, "Tuzak: Bu bir tuzak!", "Adana giren ilk rakip kör ve yavaş olur.", this.trap[t] ? -1 : 1, dia));
      inv.setItem(31, Menus.item(Material.BARRIER, "§cKapat"));
      p.openInventory(inv);
   }

   private static String roman(int n) {
      return new String[]{"", "I", "II", "III", "IV", "V"}[Math.min(5, Math.max(0, n))];
   }

   private ItemStack upgradeIcon(Material m, String name, String about, int cost, int have) {
      return cost < 0
         ? Menus.item(m, "§a§l" + name.replaceAll(" [IV]+$", ""), "§7" + about, "", "§aSatın alındı")
         : Menus.item(m, (have >= cost ? "§e§l" : "§c§l") + name, "§7" + about, "", "§7Fiyat: §b" + cost + " Elmas", "", have >= cost ? "§e▶ Tıkla" : "§cYeterli elmas yok");
   }

   void menuClick(Player p, String kind, int slot, ClickType click) {
      if (!this.alive.contains(p.getUniqueId()) || this.respawnAt.containsKey(p.getUniqueId())) {
         p.closeInventory();
      } else if (slot == 49 && "shop".equals(kind) || slot == 31 && "upgrades".equals(kind)) {
         p.closeInventory();
      } else if ("shop".equals(kind)) {
         for (Offer o : this.offers(p)) {
            if (o.slot == slot) {
               this.buy(p, o);
               this.openShop(p);
               return;
            }
         }
      } else {
         this.upgrade(p, slot);
      }
   }

   private void deny(Player p, String why) {
      p.sendMessage("§c" + why);
      p.playSound(p.getLocation(), Sound.ENTITY_VILLAGER_NO, 1.0F, 1.0F);
   }

   private void buy(Player p, Offer o) {
      int t = this.team.get(p.getUniqueId());
      int[] g = this.gear.get(p.getUniqueId());
      if (o.price <= 0) {
         this.deny(p, "Zaten en üst seviyedesin.");
      } else if (count(p, o.currency) < o.price) {
         this.deny(p, "Yeterli kaynağın yok: " + currency(o.currency, o.price) + " §cgerekli.");
      } else {
         int armorTier = "chain".equals(o.id) ? 1 : ("iron_armor".equals(o.id) ? 2 : ("diamond_armor".equals(o.id) ? 3 : 0));
         if (armorTier > 0 && g[0] >= armorTier) {
            this.deny(p, "Bu zırha ya da daha iyisine zaten sahipsin.");
         } else if ("shears".equals(o.id) && g[3] > 0) {
            this.deny(p, "Makasın zaten var.");
         } else {
            pay(p, o.currency, o.price);
            switch (o.id) {
               case "stone_sword":
               case "iron_sword":
               case "diamond_sword":
                  p.getInventory().remove(Material.WOODEN_SWORD);
                  p.getInventory().addItem(this.weapon(o.icon.getType(), t));
                  break;
               case "kb_stick":
                  ItemStack stick = this.named(Material.STICK, 1, "§fGeri İtme Çubuğu");
                  stick.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
                  p.getInventory().addItem(stick);
                  break;
               case "power_bow":
                  ItemStack bow = this.plain(Material.BOW);
                  bow.addUnsafeEnchantment(Enchantment.POWER, 1);
                  p.getInventory().addItem(bow);
                  break;
               case "bow":
                  p.getInventory().addItem(this.plain(Material.BOW));
                  break;
               case "chain":
               case "iron_armor":
               case "diamond_armor":
                  g[0] = armorTier;
                  this.armor(p);
                  break;
               case "shears":
                  g[3] = 1;
                  p.getInventory().addItem(this.tool(Material.SHEARS, 0, "§fMakas"));
                  break;
               case "pickaxe":
                  if (g[1] > 0) {
                     p.getInventory().remove(PICKAXES[g[1]]);
                  }

                  g[1]++;
                  p.getInventory().addItem(this.tool(PICKAXES[g[1]], PICK_EFF[g[1]], "§fKazma"));
                  break;
               case "axe":
                  if (g[2] > 0) {
                     p.getInventory().remove(AXES[g[2]]);
                  }

                  g[2]++;
                  p.getInventory().addItem(this.weapon(AXES[g[2]], t));
                  break;
               default:
                  ItemStack give = o.icon.clone();
                  if (give.getType().name().endsWith("_WOOL") || give.getType().name().endsWith("_TERRACOTTA") || give.getType().name().endsWith("_STAINED_GLASS")
                     || give.getType() == Material.END_STONE || give.getType() == Material.OAK_PLANKS || give.getType() == Material.LADDER
                     || give.getType() == Material.OBSIDIAN || give.getType() == Material.ARROW || give.getType() == Material.GOLDEN_APPLE) {
                     give = new ItemStack(give.getType(), give.getAmount());
                  }

                  for (ItemStack left : p.getInventory().addItem(give).values()) {
                     p.getWorld().dropItem(p.getLocation(), left);
                  }
            }

            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0F, 1.4F);
            p.sendMessage("§aSatın aldın: §f" + (o.icon.getItemMeta().hasDisplayName() ? o.icon.getItemMeta().getDisplayName() : o.id));
         }
      }
   }

   private void upgrade(Player p, int slot) {
      int t = this.team.get(p.getUniqueId());
      int cost;
      String name;
      switch (slot) {
         case 10:
            cost = this.sharp[t] ? -1 : 4;
            name = "Keskin Kılıçlar";
            break;
         case 11:
            cost = this.prot[t] >= 4 ? -1 : PROT_COST[this.prot[t]];
            name = "Güçlendirilmiş Zırh " + roman(this.prot[t] + 1);
            break;
         case 12:
            cost = this.haste[t] >= 2 ? -1 : HASTE_COST[this.haste[t]];
            name = "Çılgın Madenci " + roman(this.haste[t] + 1);
            break;
         case 13:
            cost = this.forge[t] >= 4 ? -1 : FORGE_COST[this.forge[t]];
            name = "Demir Ocağı " + roman(this.forge[t] + 1);
            break;
         case 14:
            cost = this.heal[t] ? -1 : 1;
            name = "İyileşme Havuzu";
            break;
         case 16:
            cost = this.trap[t] ? -1 : 1;
            name = "Tuzak";
            break;
         default:
            return;
      }

      if (cost < 0) {
         this.deny(p, "Bu yükseltme zaten alınmış.");
      } else if (count(p, Material.DIAMOND) < cost) {
         this.deny(p, "Yeterli elmasın yok: §b" + cost + " Elmas §cgerekli.");
      } else {
         pay(p, Material.DIAMOND, cost);
         switch (slot) {
            case 10:
               this.sharp[t] = true;
               break;
            case 11:
               this.prot[t]++;
               break;
            case 12:
               this.haste[t]++;
               break;
            case 13:
               this.forge[t]++;
               break;
            case 14:
               this.heal[t] = true;
               break;
            default:
               this.trap[t] = true;
         }

         for (Player m : this.teamPlayers(t)) {
            m.sendMessage("§d§lYÜKSELTME §8» " + this.colored(p) + " §7satın aldı: §f" + name);
            m.playSound(m.getLocation(), Sound.BLOCK_NOTE_BLOCK_PLING, 1.0F, 1.6F);
            if (this.alive.contains(m.getUniqueId()) && !this.respawnAt.containsKey(m.getUniqueId())) {
               if (slot == 11) {
                  this.armor(m);
               } else if (slot == 10) {
                  for (ItemStack i : m.getInventory().getContents()) {
                     if (i != null && (i.getType().name().endsWith("_SWORD") || i.getType().name().endsWith("_AXE"))) {
                        i.addUnsafeEnchantment(Enchantment.SHARPNESS, 1);
                     }
                  }
               } else if (slot == 12) {
                  this.effects(m);
               }
            }
         }

         this.openUpgrades(p);
      }
   }

   // ---------------------------------------------------------------- ekran

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      long sec = this.liveTicks / 20L;
      if (this.eventIndex < EVENT_AT.length) {
         out.add("§f" + EVENT_NAMES[this.eventIndex] + ": §a" + time(EVENT_AT[this.eventIndex] - sec));
      } else {
         out.add("§fSüre: §a" + time(sec));
      }

      out.add("§0");

      for (int t = 0; t < this.teamCount; t++) {
         Base b = this.base(t);
         int a = this.aliveIn(t);
         String status = b.bed ? "§a✔" : (a > 0 ? "§e" + a : "§c✘");
         out.add(TEAM_CODES[t % TEAM_CODES.length] + "§l" + TEAM_NAMES[t % TEAM_NAMES.length].charAt(0) + " §f" + TEAM_NAMES[t % TEAM_NAMES.length] + ": " + status);
      }

      return out;
   }

   String actionBar(Player p) {
      UUID id = p.getUniqueId();
      return this.alive.contains(id) || this.participants.contains(id)
         ? "§fÖldürme §a" + this.kills.getOrDefault(id, 0) + " §8• §fFinal §a" + this.finals.getOrDefault(id, 0) + " §8• §fYatak §a" + this.bedsBroken.getOrDefault(id, 0)
         : null;
   }
}
