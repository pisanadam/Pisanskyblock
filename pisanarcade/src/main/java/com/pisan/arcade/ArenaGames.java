package com.pisan.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Yardımcı: geri tepme çubuğu. */
final class Kit {
   private Kit() {
   }

   static ItemStack kbStick(int level) {
      ItemStack it = BotGame.named(Material.STICK, "§6§lİTME ÇUBUĞU", "§7Vur, rakibi uçur!");
      ItemMeta m = it.getItemMeta();
      m.addEnchant(Enchantment.KNOCKBACK, level, true);
      it.setItemMeta(m);
      return it;
   }

   static ItemStack ench(Material mat, String name, Enchantment e, int lvl) {
      ItemStack it = BotGame.named(mat, name);
      ItemMeta m = it.getItemMeta();
      m.addEnchant(e, lvl, true);
      m.setUnbreakable(true);
      it.setItemMeta(m);
      return it;
   }
}

// =====================================================================================================================
/** Sumo: küçük platformda itişme; düşen elenir. Süre geçtikçe platform küçülür. */
final class SumoGame extends BotGame {
   int r = 8;

   SumoGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 14;
   }

   int minY() {
      return BASE_Y - 10;
   }

   void buildMap() {
      this.disc(BASE_Y, this.r, Material.SMOOTH_SANDSTONE);
      this.disc(BASE_Y, this.r - 1, Material.CUT_RED_SANDSTONE);
      this.disc(BASE_Y, 2, Material.RED_TERRACOTTA);
      this.disc(BASE_Y - 1, this.r, Material.STRIPPED_SPRUCE_WOOD);
      for (int y = BASE_Y - 8; y < BASE_Y - 1; y++) {
         this.disc(y, 3, Material.STRIPPED_SPRUCE_WOOD);
      }
      for (int a = 0; a < 360; a += 30) {
         int x = (int)Math.round(Math.cos(Math.toRadians(a)) * (this.r + 3));
         int z = (int)Math.round(Math.sin(Math.toRadians(a)) * (this.r + 3));
         this.set(x, BASE_Y - 2, z, Material.LANTERN);
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 4.5, BASE_Y + 1);
   }

   void setup(UUID id) {
      this.give(id, 0, Kit.kbStick(1));
   }

   void tickGame() {
      if (this.liveTicks > 20 * 45 && this.liveTicks % (20 * 12) == 0 && this.r > 3) {
         for (int x = -this.r; x <= this.r; x++) {
            for (int z = -this.r; z <= this.r; z++) {
               int d = x * x + z * z;
               if (d <= this.r * this.r + this.r && d > (this.r - 1) * (this.r - 1) + this.r - 1) {
                  this.set(x, BASE_Y, z, Material.AIR);
                  this.set(x, BASE_Y - 1, z, Material.AIR);
               }
            }
         }
         this.r--;
         this.message("§6Platform küçülüyor!");
         this.sound(Sound.BLOCK_STONE_BREAK, 0.7F);
      }
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      double fromC = Math.hypot(l.getX() - this.center.getX(), l.getZ() - this.center.getZ());
      if (fromC > this.r - 2.0) {
         b.walk(this.center.clone().add(0, 1, 0), b.speed() * 1.2);
         return;
      }
      UUID t = this.nearestEnemy(b.id, 30);
      if (t == null) {
         return;
      }
      LivingEntity te = this.entity(t);
      b.walk(te.getLocation(), b.speed() * 1.25);
      if (b.attack(te, 1.0, 3.2)) {
         push(te, l, 0.55 + b.skill * 0.08, 0.36);
      }
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      LivingEntity v = this.entity(victim);
      LivingEntity a = this.entity(attacker);
      if (v != null && a != null && !this.isBot(attacker)) {
         this.later(1, () -> push(v, a.getLocation(), 0.75, 0.38));
      }
   }
}

// =====================================================================================================================
/** Örs Yağmuru: gökten düşen örslerden kaç. */
final class AnvilGame extends BotGame {
   static final int H = 11;
   final List<FallingBlock> falling = new ArrayList<>();
   final Map<Long, Long> landed = new HashMap<>();

   AnvilGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return H + 4;
   }

   int minY() {
      return BASE_Y - 6;
   }

   boolean quietDeaths() {
      return true;
   }

   void buildMap() {
      for (int x = -H - 1; x <= H + 1; x++) {
         for (int z = -H - 1; z <= H + 1; z++) {
            boolean edge = Math.abs(x) == H + 1 || Math.abs(z) == H + 1;
            this.set(x, BASE_Y, z, (x + z & 1) == 0 ? Material.POLISHED_ANDESITE : Material.STONE_BRICKS);
            if (edge) {
               for (int y = 1; y <= 3; y++) {
                  this.set(x, BASE_Y + y, z, y == 3 ? Material.IRON_BARS : Material.STONE_BRICK_WALL);
               }
            }
         }
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 6, BASE_Y + 1);
   }

   int rate() {
      int s = (int)(this.liveTicks / 20);
      return Math.min(14, 1 + s / 8);
   }

   void tickGame() {
      if (this.liveTicks > 60 && this.liveTicks % 10 == 0) {
         int n = this.rate();
         List<UUID> acts = this.actors();
         for (int i = 0; i < n; i++) {
            int x;
            int z;
            if (!acts.isEmpty() && this.rnd.nextInt(3) == 0) {
               Location t = this.loc(pick(this.rnd, acts));
               x = t.getBlockX() - this.center.getBlockX() + this.rnd.nextInt(3) - 1;
               z = t.getBlockZ() - this.center.getBlockZ() + this.rnd.nextInt(3) - 1;
            } else {
               x = this.rnd.nextInt(2 * H + 1) - H;
               z = this.rnd.nextInt(2 * H + 1) - H;
            }
            x = Math.max(-H, Math.min(H, x));
            z = Math.max(-H, Math.min(H, z));
            Location at = this.at(x + 0.5, BASE_Y + 22, z + 0.5);
            FallingBlock fb = this.world.spawn(at, FallingBlock.class, f -> {
               f.setBlockData(Material.ANVIL.createBlockData());
               f.setDropItem(false);
               f.setHurtEntities(false);
               f.setCancelDrop(true);
            });
            this.falling.add(fb);
            this.world.spawnParticle(Particle.SMOKE, this.at(x + 0.5, BASE_Y + 1.1, z + 0.5), 4, 0.2, 0.0, 0.2, 0.0);
         }
      }
      Iterator<FallingBlock> it = this.falling.iterator();
      while (it.hasNext()) {
         FallingBlock fb = it.next();
         if (!fb.isValid()) {
            it.remove();
            Location l = fb.getLocation();
            this.world.playSound(l, Sound.BLOCK_ANVIL_LAND, 0.5F, 1.0F);
            this.world.spawnParticle(Particle.BLOCK, l, 10, 0.3, 0.1, 0.3, Material.ANVIL.createBlockData());
            continue;
         }
         Location fl = fb.getLocation();
         for (UUID id : this.actors()) {
            Location l = this.loc(id);
            if (Math.abs(l.getX() - fl.getX()) < 0.8 && Math.abs(l.getZ() - fl.getZ()) < 0.8 && fl.getY() - l.getY() < 1.9 && fl.getY() - l.getY() > -0.3) {
               this.message(this.coloredId(id) + " §7örsün altında kaldı!");
               this.world.playSound(l, Sound.BLOCK_ANVIL_LAND, 1.0F, 0.6F);
               fb.remove();
               this.out(id);
               break;
            }
         }
      }
      // yere düşen örsleri kaldır
      if (this.liveTicks % 10 == 0) {
         for (int x = -H; x <= H; x++) {
            for (int z = -H; z <= H; z++) {
               Block b = this.block(x, BASE_Y + 1, z);
               if (b.getType().name().endsWith("ANVIL")) {
                  long k = key(b);
                  Long t = this.landed.get(k);
                  if (t == null) {
                     this.landed.put(k, this.liveTicks);
                  } else if (this.liveTicks - t > 30) {
                     b.setType(Material.AIR, false);
                     this.landed.remove(k);
                  }
               }
            }
         }
      }
      if (this.liveTicks % 20 == 0) {
         for (UUID id : this.actors()) {
            this.addScore(id, 1);
         }
      }
   }

   List<String> extraSidebar() {
      return List.of("§fYoğunluk: §c" + this.rate());
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      FallingBlock danger = null;
      double best = 99;
      for (FallingBlock fb : this.falling) {
         if (!fb.isValid()) {
            continue;
         }
         Location fl = fb.getLocation();
         double h = Math.hypot(fl.getX() - l.getX(), fl.getZ() - l.getZ());
         if (h < 2.2 && fl.getY() > l.getY() && h < best) {
            best = h;
            danger = fb;
         }
      }
      if (danger != null && this.rnd.nextInt(10) < 6 + b.skill * 2) {
         b.flee(danger.getLocation(), this.center, H - 1);
      } else if (b.goal == null || b.goal.distanceSquared(l) < 1.5 || b.think == 0) {
         b.goal = this.at(this.rnd.nextInt(2 * H - 2) - H + 1.5, BASE_Y + 1, this.rnd.nextInt(2 * H - 2) - H + 1.5);
         b.think = 40 + this.rnd.nextInt(40);
      } else {
         b.walk(b.goal, b.speed() * 0.8);
      }
   }

   void cleanup() {
      for (FallingBlock fb : this.falling) {
         fb.remove();
      }
   }
}

// =====================================================================================================================
/** Yükselen Lav: lav yükselir, tırman! */
final class LavaGame extends BotGame {
   static final int H = 8;
   static final int TOP = 46;
   final List<Location> path = new ArrayList<>();
   int lava = BASE_Y - 1;

   LavaGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return H + 4;
   }

   int minY() {
      return BASE_Y - 4;
   }

   int maxY() {
      return BASE_Y + TOP + 10;
   }

   boolean quietDeaths() {
      return true;
   }

   Location spectateSpot() {
      Location l = this.at(0, BASE_Y + TOP + 8, 0);
      l.setPitch(80);
      return l;
   }

   void buildMap() {
      Material[] walls = {Material.BLACKSTONE, Material.POLISHED_BLACKSTONE_BRICKS, Material.BASALT};
      for (int x = -H - 1; x <= H + 1; x++) {
         for (int z = -H - 1; z <= H + 1; z++) {
            this.set(x, BASE_Y - 1, z, Material.MAGMA_BLOCK);
            if (Math.abs(x) == H + 1 || Math.abs(z) == H + 1) {
               for (int y = BASE_Y - 1; y <= BASE_Y + TOP + 4; y++) {
                  this.set(x, y, z, y % 6 == 0 ? Material.SHROOMLIGHT : walls[(x * 7 + z * 3 + y) & 1]);
               }
            }
         }
      }
      // spiral merdiven (botların yolu): duvar boyunca, her 2 blokta 1 yükselir
      List<int[]> perim = new ArrayList<>();
      int r = H - 1;
      for (int x = -r; x < r; x++) {
         perim.add(new int[]{x, -r});
      }
      for (int z = -r; z < r; z++) {
         perim.add(new int[]{r, z});
      }
      for (int x = r; x > -r; x--) {
         perim.add(new int[]{x, r});
      }
      for (int z = r; z > -r; z--) {
         perim.add(new int[]{-r, z});
      }
      int y = BASE_Y;
      int i = 0;
      Material[] steps = {Material.NETHER_BRICKS, Material.RED_NETHER_BRICKS, Material.CRIMSON_PLANKS};
      while (y < BASE_Y + TOP) {
         int[] c = perim.get(i % perim.size());
         if (i % 2 == 0) {
            y++;
         }
         this.set(c[0], y - 1, c[1], steps[(y / 5) % steps.length]);
         this.path.add(this.at(c[0] + 0.5, y, c[1] + 0.5));
         i++;
      }
      // rastgele ara platformlar (oyuncular için kestirme)
      for (int k = 0; k < 60; k++) {
         int px = this.rnd.nextInt(2 * H - 5) - H + 3;
         int pz = this.rnd.nextInt(2 * H - 5) - H + 3;
         int py = BASE_Y + 2 + this.rnd.nextInt(TOP - 4);
         this.set(px, py, pz, this.rnd.nextBoolean() ? Material.GLOWSTONE : Material.OBSIDIAN);
      }
      this.disc(BASE_Y + TOP, 2, Material.GOLD_BLOCK);
      for (int x = -2; x <= 2; x++) {
         this.set(x, BASE_Y + TOP, -r + 1, Material.GOLD_BLOCK);
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 3, BASE_Y);
   }

   void tickGame() {
      int every = this.liveTicks < 20 * 60 ? 34 : 24;
      if (this.liveTicks > 20 * 8 && this.liveTicks % every == 0 && this.lava < BASE_Y + TOP + 2) {
         this.lava++;
         for (int x = -H; x <= H; x++) {
            for (int z = -H; z <= H; z++) {
               Block b = this.block(x, this.lava, z);
               if (b.getType() == Material.AIR) {
                  b.setType(Material.LAVA, false);
               }
            }
         }
         if (this.lava % 5 == 0) {
            this.sound(Sound.BLOCK_LAVA_POP, 0.6F);
         }
      }
      if (this.liveTicks % 20 == 0) {
         for (UUID id : this.actors()) {
            this.addScore(id, 1);
         }
      }
      for (UUID id : this.actors()) {
         if (this.loc(id).getY() < this.lava + 0.4) {
            this.message(this.coloredId(id) + " §6lavda eridi!");
            this.out(id);
         }
      }
   }

   List<String> extraSidebar() {
      return List.of("§fLav: §c" + Math.max(0, this.lava - BASE_Y) + "§7/" + TOP);
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      // yolda en yakın ve biraz yukarıdaki basamağı bul
      if (b.think == 0) {
         int best = b.index;
         double bd = 999;
         for (int i = 0; i < this.path.size(); i++) {
            double d = this.path.get(i).distanceSquared(l);
            if (d < bd) {
               bd = d;
               best = i;
            }
         }
         b.index = best;
         b.think = 20;
      }
      Location here = this.path.get(Math.min(b.index, this.path.size() - 1));
      if (here.distanceSquared(l) < 1.2 && b.index < this.path.size() - 1) {
         b.index++;
      }
      Location next = this.path.get(Math.min(b.index, this.path.size() - 1));
      double margin = 3 + (2 - b.skill) * 2 + this.rnd.nextInt(3);
      if (l.getY() - this.lava > margin + 6 && b.index < this.path.size() - 1 && this.rnd.nextInt(4) == 0) {
         b.stop();
         return;
      }
      b.walk(next, b.speed() * 0.9);
   }
}

// =====================================================================================================================
/** Kayıp Zemin: renkli karolar uyarı verip kaybolur. */
final class FloorGame extends BotGame {
   static final int T = 9;
   static final int S = 3;
   final Map<Integer, Integer> warn = new HashMap<>();
   final Set<Integer> gone = new HashSet<>();
   static final Material[] COLS = {Material.PURPLE_CONCRETE, Material.MAGENTA_CONCRETE, Material.PINK_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.CYAN_CONCRETE};

   FloorGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return T * S / 2 + 4;
   }

   int minY() {
      return BASE_Y - 8;
   }

   int off() {
      return -(T * S) / 2;
   }

   void tile(int tx, int tz, Material m) {
      for (int x = 0; x < S; x++) {
         for (int z = 0; z < S; z++) {
            this.set(this.off() + tx * S + x, BASE_Y, this.off() + tz * S + z, m);
         }
      }
   }

   void buildMap() {
      for (int tx = 0; tx < T; tx++) {
         for (int tz = 0; tz < T; tz++) {
            this.tile(tx, tz, COLS[(tx * 3 + tz * 5) % COLS.length]);
         }
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 8, BASE_Y + 1);
   }

   int tileAt(Location l) {
      int tx = (int)Math.floor((l.getX() - this.center.getBlockX() - this.off()) / S);
      int tz = (int)Math.floor((l.getZ() - this.center.getBlockZ() - this.off()) / S);
      return tx < 0 || tz < 0 || tx >= T || tz >= T ? -1 : tx * T + tz;
   }

   Location tileCenter(int t) {
      return this.at(this.off() + (t / T) * S + S / 2.0, BASE_Y + 1, this.off() + (t % T) * S + S / 2.0);
   }

   void tickGame() {
      int every = Math.max(8, 30 - (int)(this.liveTicks / 200));
      if (this.liveTicks > 60 && this.liveTicks % every == 0) {
         List<Integer> free = new ArrayList<>();
         for (int t = 0; t < T * T; t++) {
            if (!this.gone.contains(t) && !this.warn.containsKey(t)) {
               free.add(t);
            }
         }
         if (free.size() > 1) {
            int t = pick(this.rnd, free);
            this.warn.put(t, 30);
            this.tile(t / T, t % T, Material.RED_CONCRETE);
         }
      }
      for (Integer t : new ArrayList<>(this.warn.keySet())) {
         int left = this.warn.get(t) - 1;
         if (left == 15) {
            this.tile(t / T, t % T, Material.ORANGE_STAINED_GLASS);
         }
         if (left <= 0) {
            this.warn.remove(t);
            this.gone.add(t);
            this.tile(t / T, t % T, Material.AIR);
            this.world.playSound(this.tileCenter(t), Sound.BLOCK_GLASS_BREAK, 0.6F, 1.2F);
         } else {
            this.warn.put(t, left);
         }
      }
      if (this.liveTicks % 20 == 0) {
         for (UUID id : this.actors()) {
            this.addScore(id, 1);
         }
      }
   }

   void botTick(ArcadeBot b) {
      int here = this.tileAt(b.loc());
      boolean danger = here < 0 || this.warn.containsKey(here) || this.gone.contains(here);
      if (danger && this.rnd.nextInt(10) < 7 + b.skill || b.goal == null || b.think == 0) {
         int best = -1;
         double bd = 1e9;
         for (int t = 0; t < T * T; t++) {
            if (this.gone.contains(t) || this.warn.containsKey(t)) {
               continue;
            }
            double d = this.tileCenter(t).distanceSquared(b.loc()) + this.rnd.nextInt(30);
            if (d < bd) {
               bd = d;
               best = t;
            }
         }
         if (best >= 0) {
            b.goal = this.tileCenter(best);
         }
         b.think = 30;
      }
      if (b.goal != null) {
         b.walk(b.goal);
      }
   }
}

// =====================================================================================================================
/** Okçu Spleef: alevli ok bloğu yok eder. */
final class BowSpleefGame extends BotGame {
   static final int R = 15;
   static final int[] FLOORS = {BASE_Y + 10, BASE_Y};

   BowSpleefGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return R + 4;
   }

   int minY() {
      return BASE_Y - 6;
   }

   Location spectateSpot() {
      Location l = this.at(0, FLOORS[0] + 14, 0);
      l.setPitch(80);
      return l;
   }

   void buildMap() {
      this.disc(FLOORS[0], R, Material.WHITE_TERRACOTTA);
      this.disc(FLOORS[1], R, Material.LIGHT_GRAY_TERRACOTTA);
      for (int a = 0; a < 360; a += 4) {
         int x = (int)Math.round(Math.cos(Math.toRadians(a)) * (R + 2));
         int z = (int)Math.round(Math.sin(Math.toRadians(a)) * (R + 2));
         for (int y = FLOORS[1]; y <= FLOORS[0] + 5; y++) {
            this.set(x, y, z, y % 5 == 0 ? Material.SEA_LANTERN : Material.WHITE_STAINED_GLASS);
         }
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, R - 4, FLOORS[0] + 1);
   }

   void setup(UUID id) {
      ItemStack bow = Kit.ench(Material.BOW, "§f§lALEVLİ YAY", Enchantment.INFINITY, 1);
      ItemMeta m = bow.getItemMeta();
      m.addEnchant(Enchantment.FLAME, 1, true);
      m.addEnchant(Enchantment.PUNCH, 1, true);
      bow.setItemMeta(m);
      this.give(id, 0, bow);
      this.give(id, 9, new ItemStack(Material.ARROW));
   }

   void tickGame() {
      if (this.liveTicks % 20 == 0) {
         for (UUID id : this.actors()) {
            this.addScore(id, 1);
         }
      }
   }

   void onProjectileHit(ProjectileHitEvent e) {
      Block hit = e.getHitBlock();
      if (hit != null && this.inside(hit.getLocation()) && (hit.getY() == FLOORS[0] || hit.getY() == FLOORS[1])) {
         for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
               if (Math.abs(dx) + Math.abs(dz) <= 1) {
                  Block b = hit.getRelative(dx, 0, dz);
                  if (b.getType().name().endsWith("TERRACOTTA")) {
                     b.setType(Material.AIR, false);
                  }
               }
            }
         }
         this.world.spawnParticle(Particle.FLAME, hit.getLocation().add(0.5, 1, 0.5), 8, 0.4, 0.1, 0.4, 0.01);
      }
      if (e.getEntity() instanceof Arrow) {
         e.getEntity().remove();
      }
   }

   void botTick(ArcadeBot b) {
      UUID t = this.nearestEnemy(b.id, 40);
      Location l = b.loc();
      Block under = l.clone().add(0, -0.5, 0).getBlock();
      if (under.getType() == Material.AIR && b.onGround()) {
         b.jump();
      }
      if (b.goal == null || b.think == 0 || b.goal.distanceSquared(l) < 2) {
         // sağlam zemine doğru dolaş
         for (int k = 0; k < 10; k++) {
            Location g = this.at(this.rnd.nextInt(2 * R - 6) - R + 3, l.getY(), this.rnd.nextInt(2 * R - 6) - R + 3);
            if (g.clone().add(0, -1, 0).getBlock().getType() != Material.AIR) {
               b.goal = g;
               break;
            }
         }
         b.think = 40;
      }
      if (b.goal != null) {
         b.walk(b.goal, b.speed() * 0.7);
      }
      if (t != null && b.cooldown == 0) {
         Location tl = this.loc(t).clone().add(0, -0.6, 0);
         b.shoot(Arrow.class, tl, 2.2, 1.0);
         b.cooldown = 30 - b.skill * 6 + this.rnd.nextInt(10);
      }
   }
}

// =====================================================================================================================
/** TNT Ebe: TNT taşıyan vurduğuna geçirir; süre bitince TNT'liler patlar. */
final class TntTagGame extends BotGame {
   final Set<UUID> it = new HashSet<>();
   int round;
   int left;
   final Map<UUID, Long> tagged = new HashMap<>();

   TntTagGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 18;
   }

   int minY() {
      return BASE_Y - 5;
   }

   boolean quietDeaths() {
      return true;
   }

   void buildMap() {
      for (int x = -16; x <= 16; x++) {
         for (int z = -16; z <= 16; z++) {
            boolean edge = Math.abs(x) == 16 || Math.abs(z) == 16;
            this.set(x, BASE_Y, z, (x / 4 + z / 4 & 1) == 0 ? Material.RED_SANDSTONE : Material.SMOOTH_RED_SANDSTONE);
            if (edge) {
               for (int y = 1; y <= 4; y++) {
                  this.set(x, BASE_Y + y, z, Material.BARRIER);
               }
               this.set(x, BASE_Y + 1, z, Material.RED_SANDSTONE_WALL);
            }
         }
      }
      int[][] pillars = {{-8, -8}, {8, -8}, {-8, 8}, {8, 8}, {0, 0}, {0, -11}, {0, 11}, {-11, 0}, {11, 0}};
      for (int[] p : pillars) {
         this.box(p[0], BASE_Y + 1, p[1], p[0] + 1, BASE_Y + 3, p[1] + 1, Material.CHISELED_RED_SANDSTONE);
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 10, BASE_Y + 1);
   }

   void start() {
      this.newRound();
   }

   void newRound() {
      this.round++;
      for (UUID id : this.it) {
         this.untag(id);
      }
      this.it.clear();
      List<UUID> acts = this.actors();
      shuffle(acts);
      int n = Math.max(1, acts.size() / 3);
      for (int i = 0; i < n && i < acts.size() - 1; i++) {
         this.tag(acts.get(i));
      }
      this.left = 20 * (acts.size() > 6 ? 30 : 22);
      this.message("§c§lTUR " + this.round + " §7• TNT'liler: §f" + this.it.size());
   }

   void tag(UUID id) {
      this.it.add(id);
      this.tagged.put(id, this.liveTicks);
      this.give(id, 0, named(Material.TNT, "§c§lTNT! §7Birine vur!"));
      ArcadeBot b = this.bot(id);
      if (b != null) {
         b.wear(EquipmentSlot.HEAD, new ItemStack(Material.TNT));
      } else {
         Player p = this.player(id);
         if (p != null) {
            p.getInventory().setHelmet(new ItemStack(Material.TNT));
            for (int i = 0; i < 9; i++) {
               p.getInventory().setItem(i, new ItemStack(Material.TNT));
            }
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 60, 1, false, false));
            p.sendTitle("§c§lEBE SENSİN!", "§7TNT'yi birine vur", 0, 30, 5);
         }
      }
      LivingEntity e = this.entity(id);
      if (e != null) {
         e.setGlowing(true);
      }
   }

   void untag(UUID id) {
      this.it.remove(id);
      ArcadeBot b = this.bot(id);
      if (b != null) {
         b.wear(EquipmentSlot.HEAD, null);
         b.hold(null);
      } else {
         Player p = this.player(id);
         if (p != null) {
            p.getInventory().clear();
            p.removePotionEffect(PotionEffectType.SPEED);
            p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 60, 0, false, false));
         }
      }
      LivingEntity e = this.entity(id);
      if (e != null) {
         e.setGlowing(false);
      }
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      if (this.it.contains(attacker) && !this.it.contains(victim) && this.liveTicks - this.tagged.getOrDefault(attacker, 0L) > 8) {
         this.untag(attacker);
         this.tag(victim);
         this.message(this.coloredId(attacker) + " §7TNT'yi " + this.coloredId(victim) + " §7oyuncusuna geçirdi!");
         this.world.playSound(this.loc(victim), Sound.ENTITY_TNT_PRIMED, 1.0F, 1.4F);
      }
   }

   void tickGame() {
      this.left--;
      if (this.left % 20 == 0) {
         for (UUID id : this.it) {
            LivingEntity en = this.entity(id);
            if (en != null) {
               this.world.spawnParticle(Particle.SMOKE, en.getLocation().add(0, 2.2, 0), 5, 0.1, 0.1, 0.1, 0.02);
            }
         }
         if (this.left <= 100) {
            this.sound(Sound.BLOCK_NOTE_BLOCK_HAT, 2.0F);
         }
      }
      if (this.left <= 0) {
         for (UUID id : new ArrayList<>(this.it)) {
            LivingEntity en = this.entity(id);
            if (en != null) {
               this.world.spawnParticle(Particle.EXPLOSION_EMITTER, en.getLocation(), 1);
               this.world.playSound(en.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1.0F, 1.0F);
            }
            this.message(this.coloredId(id) + " §c§lPATLADI!");
            this.untag(id);
            this.out(id);
         }
         if (this.state == State.LIVE) {
            for (UUID id : this.actors()) {
               this.addScore(id, 1);
            }
            this.newRound();
         }
      }
   }

   List<String> extraSidebar() {
      return List.of("§fTur: §e" + this.round, "§fPatlama: §c" + Math.max(0, this.left / 20) + " sn");
   }

   String actionBar(Player p) {
      return this.it.contains(p.getUniqueId()) ? "§c§lTNT SENDE! §7" + this.left / 20 + " sn" : "§aKaç! §7TNT'liler parlıyor";
   }

   void botTick(ArcadeBot b) {
      if (this.it.contains(b.id)) {
         UUID t = null;
         double bd = 1e9;
         for (UUID id : this.actors()) {
            if (!this.it.contains(id)) {
               double d = this.loc(id).distanceSquared(b.loc());
               if (d < bd) {
                  bd = d;
                  t = id;
               }
            }
         }
         if (t != null) {
            LivingEntity te = this.entity(t);
            b.walk(te.getLocation(), b.speed() * 1.35);
            b.attack(te, 0.5, 3.0);
         }
      } else {
         UUID danger = null;
         double bd = 1e9;
         for (UUID id : this.it) {
            Location o = this.loc(id);
            if (o != null) {
               double d = o.distanceSquared(b.loc());
               if (d < bd) {
                  bd = d;
                  danger = id;
               }
            }
         }
         if (danger != null && bd < 100) {
            b.flee(this.loc(danger), this.center, 14);
         } else if (b.goal == null || b.think == 0) {
            b.goal = this.at(this.rnd.nextInt(26) - 13, BASE_Y + 1, this.rnd.nextInt(26) - 13);
            b.think = 40;
         } else {
            b.walk(b.goal, b.speed() * 0.7);
         }
      }
   }
}

// =====================================================================================================================
/** Sandalye Kapmaca: müzik durunca vagona otur; açıkta kalan elenir. */
final class ChairsGame extends BotGame {
   final List<Minecart> chairs = new ArrayList<>();
   boolean music;
   int phase;
   int sitLeft;
   static final Sound[] NOTES = {Sound.BLOCK_NOTE_BLOCK_HARP, Sound.BLOCK_NOTE_BLOCK_BELL, Sound.BLOCK_NOTE_BLOCK_FLUTE, Sound.BLOCK_NOTE_BLOCK_BIT};

   ChairsGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 16;
   }

   int minY() {
      return BASE_Y - 5;
   }

   boolean quietDeaths() {
      return true;
   }

   void buildMap() {
      for (int x = -13; x <= 13; x++) {
         for (int z = -13; z <= 13; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d <= 13.4) {
               this.set(x, BASE_Y, z, d > 12.5 ? Material.PURPLE_WOOL : (int)d % 2 == 0 ? Material.PINK_CONCRETE : Material.WHITE_CONCRETE);
            }
            if (d > 12.5 && d <= 13.4) {
               this.set(x, BASE_Y + 1, z, Material.PINK_STAINED_GLASS);
               this.set(x, BASE_Y + 2, z, Material.BARRIER);
            }
         }
      }
      this.set(0, BASE_Y, 0, Material.JUKEBOX);
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 9, BASE_Y + 1);
   }

   void start() {
      this.placeChairs(this.actors().size() - 1);
      this.startMusic();
   }

   void placeChairs(int n) {
      for (Minecart c : this.chairs) {
         this.eject(c);
         c.remove();
      }
      this.chairs.clear();
      for (int i = 0; i < n; i++) {
         Location l = this.ring(i, n, 4.5, BASE_Y + 1);
         Minecart c = this.world.spawn(l, Minecart.class, m -> {
            m.setMaxSpeed(0.0);
            m.setSlowWhenEmpty(true);
            m.setPersistent(false);
         });
         this.chairs.add(c);
      }
   }

   void startMusic() {
      this.music = true;
      this.phase = 20 * (5 + this.rnd.nextInt(9));
      for (Minecart c : this.chairs) {
         this.eject(c);
      }
      this.message("§d♫ Müzik çalıyor... §7çemberde dolaş!");
   }

   void tickGame() {
      // sandalyeleri yerinde tut
      if (this.liveTicks % 10 == 0) {
         for (int i = 0; i < this.chairs.size(); i++) {
            Minecart c = this.chairs.get(i);
            Location want = this.ring(i, this.chairs.size(), 4.5, BASE_Y + 1);
            if (c.isValid() && c.getLocation().distanceSquared(want) > 0.5) {
               List<Entity> riders = c.getPassengers();
               this.eject(c);
               c.teleport(want);
               for (Entity r : riders) {
                  c.addPassenger(r);
               }
            }
         }
      }
      if (this.music) {
         if (this.liveTicks % 5 == 0) {
            float pitch = (float)Math.pow(2, (new int[]{0, 4, 7, 12, 7, 4, 2, 5})[(int)(this.liveTicks / 5 % 8)] / 12.0 - 0.5);
            this.sound(NOTES[(int)(this.liveTicks / 40 % NOTES.length)], pitch);
         }
         // içerideki çemberden dışarı kaçmasın, sandalyelere yaslanmasın
         for (UUID id : this.actors()) {
            Location l = this.loc(id);
            double d = Math.hypot(l.getX() - this.center.getX(), l.getZ() - this.center.getZ());
            if (d < 6.5 && !this.isBot(id) && this.liveTicks % 10 == 0) {
               push(this.entity(id), this.center, 0.5, 0.1);
            }
         }
         if (--this.phase <= 0) {
            this.music = false;
            this.sitLeft = 20 * 4;
            this.title("§c§lOTUR!", "§7Bir vagona sağ tıkla!");
            this.sound(Sound.BLOCK_NOTE_BLOCK_BASS, 0.5F);
         }
      } else {
         if (--this.sitLeft <= 0) {
            Set<UUID> seated = new HashSet<>();
            for (Minecart c : this.chairs) {
               for (Entity r : c.getPassengers()) {
                  seated.add(this.idOf(r));
               }
            }
            for (UUID id : this.actors()) {
               if (!seated.contains(id)) {
                  this.message(this.coloredId(id) + " §7ayakta kaldı ve elendi!");
                  this.out(id);
               } else {
                  this.addScore(id, 1);
               }
            }
            if (this.state == State.LIVE) {
               this.placeChairs(Math.max(1, this.actors().size() - 1));
               this.startMusic();
            }
         }
      }
   }

   UUID idOf(Entity e) {
      if (e instanceof Player) {
         return e.getUniqueId();
      }
      ArcadeBot b = this.arcade.botByEntity.get(e.getUniqueId());
      return b == null ? null : b.id;
   }

   void onInteractEntity(PlayerInteractEntityEvent e) {
      if (!this.music && e.getRightClicked() instanceof Minecart c && this.chairs.contains(c) && c.getPassengers().isEmpty() && !e.getPlayer().isInsideVehicle()) {
         c.addPassenger(e.getPlayer());
         e.getPlayer().playSound(e.getPlayer().getLocation(), Sound.ENTITY_ITEM_PICKUP, 1.0F, 1.0F);
      }
   }

   void onOther(org.bukkit.event.Event e, Player p) {
      if (e instanceof org.bukkit.event.entity.EntityDismountEvent d && !this.music && this.sitLeft > 0) {
         d.setCancelled(true);
      }
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      if (this.music) {
         if (b.entity.isInsideVehicle()) {
            return;
         }
         // çember boyunca saat yönünde yürü
         double a = Math.atan2(l.getZ() - this.center.getZ(), l.getX() - this.center.getX()) + 0.5;
         b.walk(this.at(Math.cos(a) * 9, BASE_Y + 1, Math.sin(a) * 9), b.speed() * 0.7);
         b.timer = 6 + (2 - b.skill) * 6 + this.rnd.nextInt(8);
      } else if (!b.entity.isInsideVehicle()) {
         if (b.timer > 0) {
            b.timer--;
            return;
         }
         Minecart best = null;
         double bd = 1e9;
         for (Minecart c : this.chairs) {
            if (c.getPassengers().isEmpty()) {
               double d = c.getLocation().distanceSquared(l);
               if (d < bd) {
                  bd = d;
                  best = c;
               }
            }
         }
         if (best != null) {
            b.walk(best.getLocation(), b.speed() * 1.3);
            if (bd < 3.0) {
               best.addPassenger(b.entity);
            }
         }
      }
   }

   void cleanup() {
      for (Minecart c : this.chairs) {
         this.eject(c);
         c.remove();
      }
   }
}

// =====================================================================================================================
/** Kral Tepesi: tepede kalan puan toplar. */
final class KingGame extends BotGame {
   KingGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 18;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 150;
   }

   boolean scoreGame() {
      return true;
   }

   void buildMap() {
      this.disc(BASE_Y, 16, Material.GRASS_BLOCK);
      for (int a = 0; a < 360; a += 3) {
         int x = (int)Math.round(Math.cos(Math.toRadians(a)) * 16.5);
         int z = (int)Math.round(Math.sin(Math.toRadians(a)) * 16.5);
         this.set(x, BASE_Y + 1, z, Material.OAK_FENCE);
         this.set(x, BASE_Y + 2, z, Material.BARRIER);
      }
      Material[] layers = {Material.STONE_BRICKS, Material.MOSSY_STONE_BRICKS, Material.POLISHED_ANDESITE, Material.QUARTZ_BLOCK};
      for (int lvl = 0; lvl < 4; lvl++) {
         int r = 7 - lvl * 2;
         this.disc(BASE_Y + 1 + lvl, r, layers[lvl]);
      }
      this.disc(BASE_Y + 4, 1, Material.GOLD_BLOCK);
      this.set(0, BASE_Y + 5, 0, Material.AIR);
      Model3D.attach(this, null, this.at(0.5, BASE_Y + 8, 0.5), "crown", null, 2.0F, 0, 15.0F);
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 13, BASE_Y + 1);
   }

   void setup(UUID id) {
      this.give(id, 0, Kit.kbStick(1));
   }

   boolean onDeath(UUID id, UUID killer) {
      this.respawn(id, this.ring(this.rnd.nextInt(8), 8, 13, BASE_Y + 1));
      return false;
   }

   boolean onTop(Location l) {
      return l.getY() >= BASE_Y + 4.9 && Math.hypot(l.getX() - this.center.getX(), l.getZ() - this.center.getZ()) <= 2.1;
   }

   void tickGame() {
      if (this.liveTicks % 20 == 0) {
         List<UUID> top = new ArrayList<>();
         for (UUID id : this.actors()) {
            if (this.onTop(this.loc(id))) {
               top.add(id);
            }
         }
         for (UUID id : top) {
            this.addScore(id, top.size() == 1 ? 2 : 1);
            Player p = this.player(id);
            if (p != null) {
               p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.4F, 1.8F);
            }
         }
         this.world.spawnParticle(Particle.HAPPY_VILLAGER, this.at(0, BASE_Y + 5.5, 0), 6, 1.0, 0.3, 1.0, 0);
      }
   }

   String actionBar(Player p) {
      return this.onTop(p.getLocation()) ? "§6§l👑 TEPEDESİN! §7Puan: §f" + this.scoreOf(p.getUniqueId()) : "§7Tepeye çık! Puan: §f" + this.scoreOf(p.getUniqueId());
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      UUID t = this.nearestEnemy(b.id, 3.5);
      if (t != null) {
         LivingEntity te = this.entity(t);
         if (b.attack(te, 1.0, 3.2)) {
            push(te, l, 0.55 + b.skill * 0.1, 0.35);
         }
      }
      if (!this.onTop(l)) {
         b.walk(this.at(0, BASE_Y + 5, 0), b.speed() * 1.1);
      } else if (t != null) {
         b.walk(this.loc(t), b.speed() * 0.6);
      } else {
         b.stop();
      }
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      LivingEntity v = this.entity(victim);
      LivingEntity a = this.entity(attacker);
      if (v != null && a != null && !this.isBot(attacker)) {
         this.later(1, () -> push(v, a.getLocation(), 0.6, 0.35));
      }
   }
}
