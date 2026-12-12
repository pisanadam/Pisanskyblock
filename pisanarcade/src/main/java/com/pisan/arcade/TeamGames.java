package com.pisan.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Sheep;
import org.bukkit.entity.Snowball;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

// =====================================================================================================================
/** Altın Avı: beliren altınları topla; vurulan altın düşürür. */
final class GoldGame extends BotGame {
   static final int R = 17;
   final List<ItemDisplay> gold = new ArrayList<>();

   GoldGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return R + 3;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 120;
   }

   boolean scoreGame() {
      return true;
   }

   String scoreName() {
      return "Altın";
   }

   void buildMap() {
      this.disc(BASE_Y, R, Material.SAND);
      this.disc(BASE_Y, R - 2, Material.SMOOTH_SANDSTONE);
      for (int a = 0; a < 360; a += 3) {
         int x = (int)Math.round(Math.cos(Math.toRadians(a)) * (R + 0.5));
         int z = (int)Math.round(Math.sin(Math.toRadians(a)) * (R + 0.5));
         this.set(x, BASE_Y + 1, z, Material.SANDSTONE_WALL);
         this.set(x, BASE_Y + 2, z, Material.BARRIER);
      }
      for (int i = 0; i < 14; i++) {
         int x = this.rnd.nextInt(2 * R - 8) - R + 4;
         int z = this.rnd.nextInt(2 * R - 8) - R + 4;
         if (Math.abs(x) + Math.abs(z) > 4) {
            this.set(x, BASE_Y + 1, z, Material.CACTUS);
            this.set(x, BASE_Y, z, Material.SAND);
         }
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, R - 4, BASE_Y + 1);
   }

   void setup(UUID id) {
      this.give(id, 0, Kit.kbStick(1));
   }

   void drop(Location at, boolean big) {
      ItemDisplay d = this.world.spawn(at.clone().add(0, 0.6, 0), ItemDisplay.class, e -> {
         e.setItemStack(new ItemStack(big ? Material.GOLD_BLOCK : Material.GOLD_NUGGET));
         float s = big ? 0.6F : 0.9F;
         e.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()));
         e.setBillboard(org.bukkit.entity.Display.Billboard.VERTICAL);
         e.setGlowing(big);
         e.setPersistent(false);
         e.addScoreboardTag(big ? "big" : "small");
      });
      this.gold.add(d);
      Model3D.attach(this, d, d.getLocation(), big ? "goldbar" : "coin", null, big ? 1.1F : 0.75F, big ? 0.15F : 0.0F, big ? 15.0F : 40.0F);
   }

   void tickGame() {
      if (this.liveTicks % 12 == 0 && this.gold.size() < 40) {
         for (int k = 0; k < 6; k++) {
            int x = this.rnd.nextInt(2 * R - 4) - R + 2;
            int z = this.rnd.nextInt(2 * R - 4) - R + 2;
            if (x * x + z * z < (R - 2) * (R - 2) && this.block(x, BASE_Y + 1, z).getType() == Material.AIR) {
               this.drop(this.at(x + 0.5, BASE_Y + 1, z + 0.5), this.rnd.nextInt(12) == 0);
               break;
            }
         }
      }
      Iterator<ItemDisplay> it = this.gold.iterator();
      while (it.hasNext()) {
         ItemDisplay d = it.next();
         if (!d.isValid()) {
            it.remove();
            continue;
         }
         Location dl = d.getLocation();
         for (UUID id : this.actors()) {
            Location l = this.loc(id);
            if (Math.abs(l.getX() - dl.getX()) < 1.0 && Math.abs(l.getZ() - dl.getZ()) < 1.0 && Math.abs(l.getY() + 0.6 - dl.getY()) < 1.5) {
               boolean big = d.getScoreboardTags().contains("big");
               this.addScore(id, big ? 5 : 1);
               Player p = this.player(id);
               if (p != null) {
                  p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6F, big ? 0.8F : 1.6F);
               }
               d.remove();
               it.remove();
               break;
            }
         }
      }
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      int s = this.scoreOf(victim);
      int lose = Math.min(3, s / 4);
      if (lose > 0) {
         this.addScore(victim, -lose);
         Location l = this.loc(victim);
         for (int i = 0; i < lose; i++) {
            this.drop(l.clone().add(this.rnd.nextDouble() * 3 - 1.5, 0, this.rnd.nextDouble() * 3 - 1.5), false);
         }
      }
      LivingEntity v = this.entity(victim);
      LivingEntity a = this.entity(attacker);
      if (v != null && a != null && !this.isBot(attacker)) {
         this.later(1, () -> push(v, a.getLocation(), 0.5, 0.3));
      }
   }

   boolean onDeath(UUID id, UUID killer) {
      this.respawn(id, this.ring(this.rnd.nextInt(8), 8, R - 4, BASE_Y + 1));
      return false;
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      UUID enemy = this.nearestEnemy(b.id, 3.2);
      if (enemy != null && this.rnd.nextInt(3) == 0) {
         LivingEntity te = this.entity(enemy);
         if (b.attack(te, 1.0, 3.2)) {
            push(te, l, 0.5, 0.3);
         }
      }
      ItemDisplay best = null;
      double bd = 1e9;
      for (ItemDisplay d : this.gold) {
         if (d.isValid()) {
            double dist = d.getLocation().distanceSquared(l) - (d.getScoreboardTags().contains("big") ? 60 : 0) + this.rnd.nextInt(4);
            if (dist < bd) {
               bd = dist;
               best = d;
            }
         }
      }
      if (best != null) {
         b.walk(best.getLocation(), b.speed() * 1.1);
      }
   }

   void cleanup() {
      for (ItemDisplay d : this.gold) {
         d.remove();
      }
   }
}

// =====================================================================================================================
/** Hedef Atış: duvarda beliren hedefleri vur. */
final class TargetGame extends BotGame {
   static final int WALL_Z = 22;
   final Map<Long, Integer> targets = new HashMap<>();
   final Map<Long, Integer> value = new HashMap<>();

   TargetGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 26;
   }

   int minY() {
      return BASE_Y - 4;
   }

   int limit() {
      return 90;
   }

   boolean scoreGame() {
      return true;
   }

   void buildMap() {
      this.box(-16, BASE_Y, -6, 16, BASE_Y, WALL_Z, Material.GRASS_BLOCK);
      this.box(-14, BASE_Y, -6, 14, BASE_Y, -1, Material.SPRUCE_PLANKS);
      this.box(-15, BASE_Y + 1, 0, 15, BASE_Y + 1, 0, Material.SPRUCE_FENCE);
      this.box(-16, BASE_Y + 1, WALL_Z, 16, BASE_Y + 14, WALL_Z, Material.WHITE_CONCRETE);
      this.box(-16, BASE_Y + 1, WALL_Z + 1, 16, BASE_Y + 14, WALL_Z + 1, Material.STONE_BRICKS);
      this.box(-16, BASE_Y + 1, -6, -16, BASE_Y + 4, WALL_Z, Material.BARRIER);
      this.box(16, BASE_Y + 1, -6, 16, BASE_Y + 4, WALL_Z, Material.BARRIER);
      this.box(-16, BASE_Y + 1, -6, 16, BASE_Y + 4, -6, Material.BARRIER);
      this.box(-15, BASE_Y + 1, 1, 15, BASE_Y + 3, 1, Material.BARRIER);
   }

   Location spawn(int i, int n, UUID id) {
      Location l = this.at(-12 + 24.0 * (i + 0.5) / n, BASE_Y + 1, -3);
      l.setYaw(0);
      return l;
   }

   void setup(UUID id) {
      this.give(id, 0, Kit.ench(Material.BOW, "§c§lHEDEF YAYI", Enchantment.INFINITY, 1));
      this.give(id, 9, new ItemStack(Material.ARROW));
   }

   void tickGame() {
      if (this.liveTicks % 15 == 0 && this.targets.size() < 6) {
         int x = this.rnd.nextInt(29) - 14;
         int y = BASE_Y + 2 + this.rnd.nextInt(11);
         Block b = this.block(x, y, WALL_Z - 1);
         if (b.getType() == Material.AIR) {
            boolean gold = this.rnd.nextInt(6) == 0;
            b.setType(gold ? Material.GOLD_BLOCK : Material.TARGET, false);
            this.targets.put(key(b), 20 * (gold ? 3 : 5));
            this.value.put(key(b), gold ? 3 : 1);
         }
      }
      for (Long k : new ArrayList<>(this.targets.keySet())) {
         int left = this.targets.get(k) - 1;
         if (left <= 0) {
            this.removeTarget(k);
         } else {
            this.targets.put(k, left);
         }
      }
   }

   Block blockOf(long k) {
      for (int x = -14; x <= 14; x++) {
         for (int y = BASE_Y + 2; y <= BASE_Y + 13; y++) {
            Block b = this.block(x, y, WALL_Z - 1);
            if (key(b) == k) {
               return b;
            }
         }
      }
      return null;
   }

   void removeTarget(long k) {
      this.targets.remove(k);
      this.value.remove(k);
      Block b = this.blockOf(k);
      if (b != null) {
         b.setType(Material.AIR, false);
      }
   }

   void onProjectileHit(ProjectileHitEvent e) {
      Block b = e.getHitBlock();
      e.getEntity().remove();
      if (b == null || !this.targets.containsKey(key(b))) {
         return;
      }
      UUID shooter = this.shooter(e.getEntity());
      if (shooter == null) {
         return;
      }
      int v = this.value.getOrDefault(key(b), 1);
      this.addScore(shooter, v);
      this.targets.remove(key(b));
      this.value.remove(key(b));
      b.setType(Material.AIR, false);
      this.world.spawnParticle(Particle.FIREWORK, b.getLocation().add(0.5, 0.5, 0.5), 10, 0.2, 0.2, 0.2, 0.05);
      Player p = this.player(shooter);
      if (p != null) {
         p.playSound(p.getLocation(), Sound.ENTITY_ARROW_HIT_PLAYER, 1.0F, v > 1 ? 0.8F : 1.4F);
         p.sendActionBar(net.kyori.adventure.text.Component.text("+" + v));
      }
   }

   UUID shooter(Projectile pr) {
      ArcadeBot b = this.arcade.botOf(pr);
      if (b != null) {
         return b.id;
      }
      return pr.getShooter() instanceof Player p ? p.getUniqueId() : null;
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      e.setCancelled(true);
   }

   void botTick(ArcadeBot b) {
      if (b.cooldown > 0 || this.targets.isEmpty()) {
         return;
      }
      List<Long> ks = new ArrayList<>(this.targets.keySet());
      Block t = this.blockOf(pick(this.rnd, ks));
      if (t != null) {
         b.shoot(Arrow.class, t.getLocation().add(0.5, 0.5, 0.5), 3.0, 0.45);
         b.cooldown = 28 - b.skill * 6 + this.rnd.nextInt(12);
      }
   }
}

// =====================================================================================================================
/** Tek Vuruş (OITC): ok tek vuruşta öldürür, öldürünce ok kazanırsın. 20 öldürme. */
final class OitcGame extends BotGame {
   static final int GOAL = 20;
   final Map<UUID, Integer> arrows = new HashMap<>();

   OitcGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 22;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 240;
   }

   boolean pvpDamage() {
      return true;
   }

   boolean scoreGame() {
      return true;
   }

   boolean quietDeaths() {
      return false;
   }

   void buildMap() {
      ArenaMaps.ruins(this, 20);
   }

   Location spawn(int i, int n, UUID id) {
      return ArenaMaps.randomSpot(this, 18);
   }

   void setup(UUID id) {
      this.arrows.put(id, 1);
      this.give(id, 0, Kit.ench(Material.STONE_SWORD, "§7Kılıç", Enchantment.UNBREAKING, 3));
      this.give(id, 1, Kit.ench(Material.BOW, "§4§lTEK VURUŞ", Enchantment.UNBREAKING, 3));
      this.refill(id);
      ArcadeBot b = this.bot(id);
      if (b != null) {
         b.hold(Material.BOW);
      }
   }

   void refill(UUID id) {
      Player p = this.player(id);
      if (p != null) {
         int n = this.arrows.getOrDefault(id, 0);
         p.getInventory().setItem(8, n > 0 ? new ItemStack(Material.ARROW, n) : null);
      }
   }

   void onDamage(EntityDamageEvent e, Player victim, Player attacker) {
      if (e instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof Arrow) {
         e.setDamage(1000);
         ed.getDamager().remove();
      }
      super.onDamage(e, victim, attacker);
   }

   void botDamage(EntityDamageEvent e, ArcadeBot b, UUID attacker) {
      if (e instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof Arrow) {
         e.setDamage(1000);
         ed.getDamager().remove();
      }
      super.botDamage(e, b, attacker);
   }

   void onProjectileHit(ProjectileHitEvent e) {
      if (e.getHitBlock() != null) {
         e.getEntity().remove();
      }
   }

   void onOther(org.bukkit.event.Event e, Player p) {
      if (e instanceof org.bukkit.event.entity.EntityShootBowEvent s) {
         s.setConsumeItem(true);
         this.arrows.merge(p.getUniqueId(), -1, Integer::sum);
         if (s.getProjectile() instanceof Arrow a) {
            a.setPickupStatus(Arrow.PickupStatus.DISALLOWED);
         }
      }
   }

   boolean onDeath(UUID id, UUID killer) {
      if (killer != null && this.alive.contains(killer)) {
         this.addScore(killer, 1);
         this.arrows.merge(killer, 1, Integer::sum);
         this.refill(killer);
         this.heal(killer);
         if (this.scoreOf(killer) >= GOAL) {
            this.later(1, () -> this.finish(this.teamOf(killer)));
         }
      }
      this.arrows.put(id, 1);
      Location at = ArenaMaps.randomSpot(this, 18);
      this.respawn(id, at);
      this.later(2, () -> this.refill(id));
      return false;
   }

   void botTick(ArcadeBot b) {
      UUID t = this.nearestEnemy(b.id, 40);
      if (t == null) {
         return;
      }
      LivingEntity te = this.entity(t);
      double d = te.getLocation().distance(b.loc());
      int ar = this.arrows.getOrDefault(b.id, 0);
      if (ar > 0 && d > 5 && d < 28 && b.cooldown == 0 && this.rnd.nextInt(20) < 2 + b.skill) {
         b.hold(Material.BOW);
         b.shoot(Arrow.class, te.getLocation().add(0, 1.1, 0), 2.8, 0.7);
         this.arrows.merge(b.id, -1, Integer::sum);
         b.cooldown = 20;
         b.hold(Material.STONE_SWORD);
      }
      b.walk(te.getLocation(), b.speed() * 1.1);
      b.attack(te, 3.0 + b.skill, 3.0);
   }

   void tickGame() {
   }

   List<String> extraSidebar() {
      return List.of("§7Hedef: §f" + GOAL + " öldürme");
   }
}

// =====================================================================================================================
/** Silah Oyunu: her öldürmede silah değişir; son silahla öldüren kazanır. */
final class GunGame extends BotGame {
   static final Material[] TIERS = {
      Material.WOODEN_AXE, Material.STONE_SWORD, Material.BOW, Material.IRON_AXE, Material.GOLDEN_SWORD, Material.CROSSBOW,
      Material.IRON_SWORD, Material.TRIDENT, Material.DIAMOND_AXE, Material.DIAMOND_SWORD, Material.NETHERITE_SWORD, Material.STICK
   };
   static final double[] DMG = {4, 5, 5, 6, 4, 6, 6, 7, 7, 7, 8, 3};

   GunGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 22;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 300;
   }

   boolean pvpDamage() {
      return true;
   }

   boolean scoreGame() {
      return true;
   }

   String scoreName() {
      return "Seviye";
   }

   void buildMap() {
      ArenaMaps.ruins(this, 20);
   }

   Location spawn(int i, int n, UUID id) {
      return ArenaMaps.randomSpot(this, 18);
   }

   void setup(UUID id) {
      int lvl = Math.min(TIERS.length - 1, this.scoreOf(id));
      Material w = TIERS[lvl];
      Player p = this.player(id);
      ArcadeBot b = this.bot(id);
      this.armor(id, this.teamOf(id));
      if (b != null) {
         b.hold(w);
         return;
      }
      if (p != null) {
         p.getInventory().clear();
         this.armor(id, this.teamOf(id));
         ItemStack it = Kit.ench(w, "§6§l" + (lvl + 1) + ". SİLAH", Enchantment.UNBREAKING, 3);
         if (w == Material.BOW || w == Material.CROSSBOW) {
            it.addUnsafeEnchantment(Enchantment.INFINITY, 1);
            p.getInventory().setItem(9, new ItemStack(Material.ARROW));
         }
         if (w == Material.TRIDENT) {
            it.addUnsafeEnchantment(Enchantment.LOYALTY, 3);
         }
         if (w == Material.STICK) {
            it.addUnsafeEnchantment(Enchantment.KNOCKBACK, 1);
         }
         p.getInventory().setItem(0, it);
         p.getInventory().setHeldItemSlot(0);
      }
   }

   boolean onDeath(UUID id, UUID killer) {
      if (killer != null && this.alive.contains(killer)) {
         if (this.scoreOf(killer) >= TIERS.length - 1) {
            this.addScore(killer, 1);
            this.later(1, () -> this.finish(this.teamOf(killer)));
            return false;
         }
         this.addScore(killer, 1);
         this.heal(killer);
         this.later(1, () -> this.setup(killer));
         Player kp = this.player(killer);
         if (kp != null) {
            kp.playSound(kp.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6F, 1.6F);
         }
      }
      this.respawn(id, ArenaMaps.randomSpot(this, 18));
      this.later(2, () -> this.setup(id));
      return false;
   }

   void botTick(ArcadeBot b) {
      UUID t = this.nearestEnemy(b.id, 40);
      if (t == null) {
         return;
      }
      LivingEntity te = this.entity(t);
      int lvl = Math.min(TIERS.length - 1, this.scoreOf(b.id));
      Material w = TIERS[lvl];
      double d = te.getLocation().distance(b.loc());
      if ((w == Material.BOW || w == Material.CROSSBOW || w == Material.TRIDENT) && d > 4) {
         if (d > 16) {
            b.walk(te.getLocation());
         } else {
            b.stop();
         }
         if (b.cooldown == 0) {
            if (w == Material.TRIDENT) {
               b.shoot(org.bukkit.entity.Trident.class, te.getLocation().add(0, 1, 0), 2.5, 0.8);
            } else {
               b.shoot(Arrow.class, te.getLocation().add(0, 1, 0), 2.8, 0.8);
            }
            b.cooldown = 22 - b.skill * 4;
         }
      } else {
         b.walk(te.getLocation(), b.speed() * 1.1);
         b.attack(te, DMG[lvl] * (0.6 + b.skill * 0.15), 3.0);
      }
   }

   void onProjectileHit(ProjectileHitEvent e) {
      if (e.getHitBlock() != null && !(e.getEntity() instanceof org.bukkit.entity.Trident && e.getEntity().getShooter() instanceof Player)) {
         e.getEntity().remove();
      }
   }

   void tickGame() {
   }

   List<String> extraSidebar() {
      return List.of("§7Son silah: §f" + TIERS.length + ". seviye");
   }
}

// =====================================================================================================================
/** Bayrak Kapmaca: rakibin bayrağını kendi üssüne getir. */
final class FlagGame extends BotGame {
   static final int X = 24;
   static final int GOAL = 3;
   final UUID[] carrier = new UUID[2];
   final ArmorStand[] flags = new ArmorStand[2];

   FlagGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return X + 6;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 300;
   }

   boolean pvpDamage() {
      return true;
   }

   boolean scoreGame() {
      return true;
   }

   Location base(int t) {
      return this.at(t == 0 ? -X + 0.5 : X + 0.5, BASE_Y + 1, 0.5);
   }

   void buildMap() {
      this.box(-X - 4, BASE_Y, -12, X + 4, BASE_Y, 12, Material.GRASS_BLOCK);
      this.box(-X - 4, BASE_Y + 1, -12, X + 4, BASE_Y + 1, -12, Material.OAK_FENCE);
      this.box(-X - 4, BASE_Y + 1, 12, X + 4, BASE_Y + 1, 12, Material.OAK_FENCE);
      this.box(-X - 4, BASE_Y + 1, -12, -X - 4, BASE_Y + 1, 12, Material.OAK_FENCE);
      this.box(X + 4, BASE_Y + 1, -12, X + 4, BASE_Y + 1, 12, Material.OAK_FENCE);
      this.box(-X - 4, BASE_Y + 2, -12, X + 4, BASE_Y + 3, 12, Material.AIR);
      for (int t = 0; t < 2; t++) {
         int bx = t == 0 ? -X : X;
         Material c = this.dyed(t, "CONCRETE");
         this.box(bx - 3, BASE_Y, -3, bx + 3, BASE_Y, 3, c);
         this.box(bx - 1, BASE_Y, -1, bx + 1, BASE_Y, 1, Material.BEACON);
      }
      for (int i = 0; i < 12; i++) {
         int x = this.rnd.nextInt(2 * X - 16) - X + 8;
         int z = this.rnd.nextInt(20) - 10;
         int h = 1 + this.rnd.nextInt(2);
         this.box(x, BASE_Y + 1, z, x + this.rnd.nextInt(2), BASE_Y + h, z + this.rnd.nextInt(2), Material.MOSSY_COBBLESTONE);
      }
   }

   Location spawn(int i, int n, UUID id) {
      Location b = this.base(this.teamOf(id)).add(this.rnd.nextInt(5) - 2, 0, this.rnd.nextInt(5) - 2);
      return this.faceCenter(b);
   }

   void setup(UUID id) {
      this.armor(id, this.teamOf(id));
      this.give(id, 0, Kit.ench(Material.STONE_SWORD, "§fKılıç", Enchantment.UNBREAKING, 3));
   }

   void start() {
      for (int t = 0; t < 2; t++) {
         this.placeFlag(t, this.base(t));
      }
   }

   void placeFlag(int t, Location at) {
      if (this.flags[t] != null) {
         this.flags[t].remove();
      }
      this.carrier[t] = null;
      this.flags[t] = this.world.spawn(at, ArmorStand.class, s -> {
         s.setInvisible(true);
         s.setGravity(false);
         s.setMarker(true);
         s.setPersistent(false);
         s.getEquipment().setHelmet(new ItemStack(this.dyed(t, "BANNER")));
         s.setGlowing(true);
      });
      Model3D.attach(this, this.flags[t], at, "flag", COLORS[t], 1.0F, 1.5F, 0);
   }

   /** t takımının bayrağı. */
   void tickGame() {
      for (int t = 0; t < 2; t++) {
         UUID c = this.carrier[t];
         if (c != null) {
            LivingEntity e = this.entity(c);
            if (e == null || !this.alive.contains(c)) {
               this.message(this.teamName(t) + " §7bayrağı üsse döndü.");
               this.placeFlag(t, this.base(t));
               continue;
            }
            if (this.liveTicks % 4 == 0) {
               this.world.spawnParticle(Particle.DUST, e.getLocation().add(0, 2.4, 0), 3, 0.1, 0.1, 0.1, new Particle.DustOptions(COLORS[t], 1.5F));
            }
            int own = this.teamOf(c);
            if (this.carrier[own] == null && e.getLocation().distanceSquared(this.base(own)) < 4.0) {
               this.addScore(c, 1);
               this.message("§6§l⚑ " + this.coloredId(c) + " §7bayrağı getirdi! " + this.teamName(own) + " §f" + this.teamScore(own));
               this.sound(Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.2F);
               e.setGlowing(false);
               this.placeFlag(t, this.base(t));
               if (this.teamScore(own) >= GOAL) {
                  this.finish(own);
                  return;
               }
            }
         } else if (this.flags[t] != null) {
            Location fl = this.flags[t].getLocation();
            for (UUID id : this.actors()) {
               int tt = this.teamOf(id);
               Location l = this.loc(id);
               if (l.distanceSquared(fl) < 2.6) {
                  if (tt != t) {
                     this.carrier[t] = id;
                     this.flags[t].remove();
                     this.flags[t] = null;
                     this.entity(id).setGlowing(true);
                     this.message(this.coloredId(id) + " §7" + this.teamName(t) + " §7bayrağını kaptı!");
                     this.sound(Sound.ENTITY_ENDER_DRAGON_FLAP, 1.4F);
                     break;
                  } else if (fl.distanceSquared(this.base(t)) > 4) {
                     this.message(this.coloredId(id) + " §7bayrağını üsse geri götürdü.");
                     this.placeFlag(t, this.base(t));
                     break;
                  }
               }
            }
         }
      }
   }

   boolean onDeath(UUID id, UUID killer) {
      for (int t = 0; t < 2; t++) {
         if (id.equals(this.carrier[t])) {
            LivingEntity e = this.entity(id);
            this.placeFlag(t, e == null || e.getLocation().getY() < BASE_Y ? this.base(t) : e.getLocation());
            if (e != null) {
               e.setGlowing(false);
            }
            this.message(this.teamName(t) + " §7bayrağı düştü!");
         }
      }
      Location sp = this.spawn(0, 0, id);
      this.respawn(id, sp);
      return false;
   }

   void botTick(ArcadeBot b) {
      int t = this.teamOf(b.id);
      int enemy = 1 - t;
      LivingEntity near = null;
      UUID nid = this.nearestEnemy(b.id, 6);
      if (nid != null) {
         near = this.entity(nid);
         b.attack(near, 3.0 + b.skill, 3.0);
      }
      Location goal;
      if (b.id.equals(this.carrier[enemy])) {
         goal = this.base(t);
      } else if (this.carrier[t] != null && this.entity(this.carrier[t]) != null) {
         goal = this.entity(this.carrier[t]).getLocation();
      } else if (this.flags[t] != null && this.flags[t].getLocation().distanceSquared(this.base(t)) > 4) {
         goal = this.flags[t].getLocation();
      } else if (b.id.hashCode() % 3 == 0 && near == null) {
         goal = this.base(t).add(t == 0 ? 6 : -6, 0, 0);
      } else if (near != null && this.rnd.nextBoolean()) {
         goal = near.getLocation();
      } else {
         goal = this.flags[enemy] != null ? this.flags[enemy].getLocation() : this.base(enemy);
      }
      b.walk(goal, b.speed() * 1.05);
   }

   List<String> extraSidebar() {
      return List.of("§7Hedef: §f" + GOAL + " bayrak");
   }

   void cleanup() {
      for (ArmorStand s : this.flags) {
         if (s != null) {
            s.remove();
         }
      }
   }
}

// =====================================================================================================================
/** Pisan Futbol: dev topu rakip kaleye sok. */
final class FootballGame extends BotGame {
   static final int L = 22;
   static final int W = 13;
   static final int GOAL_W = 3;
   static final int GOAL = 5;
   ArmorStand ball;
   ItemDisplay look;
   Model3D ballModel;
   Quaternionf ballRot = new Quaternionf();
   int pause;

   FootballGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return L + 6;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 300;
   }

   boolean scoreGame() {
      return true;
   }

   String scoreName() {
      return "Gol";
   }

   void buildMap() {
      for (int x = -L - 3; x <= L + 3; x++) {
         for (int z = -W - 1; z <= W + 1; z++) {
            boolean line = x == 0 || Math.abs(x) == L || Math.abs(z) == W || x * x + z * z >= 15 && x * x + z * z <= 18;
            this.set(x, BASE_Y, z, line ? Material.WHITE_CONCRETE : (x / 3 & 1) == 0 ? Material.LIME_CONCRETE : Material.GREEN_CONCRETE);
            boolean edge = Math.abs(z) == W + 1 || Math.abs(x) == L + 3;
            if (edge) {
               for (int y = 1; y <= 4; y++) {
                  this.set(x, BASE_Y + y, z, y == 1 ? Material.WHITE_CONCRETE : Material.BARRIER);
               }
            }
         }
      }
      for (int s = -1; s <= 1; s += 2) {
         int gx = s * (L + 1);
         for (int z = -GOAL_W - 1; z <= GOAL_W + 1; z++) {
            for (int y = 1; y <= 4; y++) {
               boolean frame = Math.abs(z) == GOAL_W + 1 || y == 4;
               if (frame) {
                  this.set(gx, BASE_Y + y, z, Material.WHITE_CONCRETE);
               }
            }
            this.set(gx + s * 2, BASE_Y + 1, z, Material.WHITE_STAINED_GLASS);
            this.set(gx + s * 2, BASE_Y + 2, z, Material.WHITE_STAINED_GLASS);
            this.set(gx + s * 2, BASE_Y + 3, z, Material.WHITE_STAINED_GLASS);
         }
         // kale dışını kapat
         for (int z = -W; z <= W; z++) {
            if (Math.abs(z) > GOAL_W) {
               for (int y = 1; y <= 4; y++) {
                  this.set(s * (L + 1), BASE_Y + y, z, y == 1 ? Material.WHITE_CONCRETE : Material.BARRIER);
               }
            }
         }
      }
   }

   Location spawn(int i, int n, UUID id) {
      int t = this.teamOf(id);
      Location l = this.at((t == 0 ? -1 : 1) * (6 + this.rnd.nextInt(10)), BASE_Y + 1, this.rnd.nextInt(17) - 8);
      return this.faceCenter(l);
   }

   void start() {
      this.resetBall();
   }

   void resetBall() {
      if (this.ball != null) {
         this.ball.remove();
      }
      if (this.look != null) {
         this.look.remove();
      }
      Location c = this.at(0.5, BASE_Y + 1.5, 0.5);
      this.ball = this.world.spawn(c, ArmorStand.class, s -> {
         s.setInvisible(true);
         s.setSmall(true);
         s.setPersistent(false);
         s.setBasePlate(false);
         s.setSilent(true);
      });
      this.look = this.world.spawn(c, ItemDisplay.class, d -> {
         d.setItemStack(new ItemStack(Material.SLIME_BLOCK));
         d.setTransformation(new Transformation(new Vector3f(0, 0.35F, 0), new Quaternionf(), new Vector3f(1.1F, 1.1F, 1.1F), new Quaternionf()));
         d.setPersistent(false);
         d.setTeleportDuration(2);
      });
      this.ball.addPassenger(this.look);
      this.ballModel = Model3D.attach(this, this.look, c, "ball", null, 1.5F, 0.4F, 0);
      this.ballModel.interp(2);
      this.ball.addPassenger(this.ballModel.pack);
      this.ballRot = new Quaternionf();
   }

   /** Top yuvarlansın: hız yönüne dik eksende döndür. */
   void rollBall() {
      if (this.ballModel == null || this.ball == null || !this.ball.isValid() || this.liveTicks % 2 != 0) {
         return;
      }
      Vector v = this.ball.getVelocity().setY(0);
      double sp = v.length() * 2;
      if (sp < 0.02) {
         return;
      }
      // görüntü 180° döndürülmüş çizildiği için eksen ters
      Vector3f axis = new Vector3f((float)-v.getZ(), 0, (float)v.getX()).normalize().negate();
      this.ballRot.premul(new Quaternionf().rotateAxis((float)Math.min(1.2, sp / 0.47), axis));
      this.ballModel.rotate(new Quaternionf(this.ballRot));
   }

   void kick(Location from, double power, double lift) {
      if (this.ball == null || !this.ball.isValid()) {
         return;
      }
      Vector d = this.ball.getLocation().toVector().subtract(from.toVector());
      d.setY(0);
      if (d.lengthSquared() < 0.001) {
         d = new Vector(1, 0, 0);
      }
      d.normalize().multiply(power);
      d.setY(lift);
      this.ball.setVelocity(d);
      this.world.playSound(this.ball.getLocation(), Sound.BLOCK_SLIME_BLOCK_HIT, 1.0F, 1.0F);
   }

   void onEntityDamage(EntityDamageEvent e) {
      e.setCancelled(true);
      if (e.getEntity().equals(this.ball) && e instanceof EntityDamageByEntityEvent ed) {
         Entity d = ed.getDamager();
         Location from = d.getLocation();
         if (d instanceof Player p) {
            Vector dir = p.getLocation().getDirection();
            from = this.ball.getLocation().clone().subtract(dir);
         }
         this.kick(from, 1.1, 0.35);
      }
   }

   void tickGame() {
      this.rollBall();
      if (this.ball == null || !this.ball.isValid()) {
         this.resetBall();
         return;
      }
      if (this.pause > 0) {
         if (--this.pause == 0) {
            this.resetBall();
            for (UUID id : this.actors()) {
               this.tp(id, this.spawn(0, 0, id));
            }
         }
         return;
      }
      Location bl = this.ball.getLocation();
      // sürme: yakın oyuncu topu hafifçe iter
      for (UUID id : this.actors()) {
         Location l = this.loc(id);
         if (l.distanceSquared(bl) < 1.1) {
            Vector v = this.ball.getVelocity();
            if (v.lengthSquared() < 0.06) {
               this.kick(l, 0.35, 0.1);
            }
         }
      }
      double bx = bl.getX() - this.center.getX();
      double bz = bl.getZ() - this.center.getZ();
      if (Math.abs(bx) > L + 1.2 && Math.abs(bz) <= GOAL_W + 0.5 && bl.getY() < BASE_Y + 4) {
         int scorer = bx > 0 ? 0 : 1;
         UUID last = this.lastToucher(scorer);
         if (last != null) {
            this.addScore(last, 1);
         } else {
            this.score.merge(new UUID(0, scorer), 1, Integer::sum);
            this.team.put(new UUID(0, scorer), scorer);
         }
         this.title("§6§lGOL!", this.teamName(scorer) + " §f" + this.teamScore(scorer) + " §7- §f" + this.teamScore(1 - scorer));
         this.sound(Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.0F);
         this.firework(bl, scorer);
         this.ball.setVelocity(new Vector());
         this.pause = 60;
         if (this.teamScore(scorer) >= GOAL) {
            this.finish(scorer);
         }
      }
   }

   UUID lastToucher(int team) {
      UUID best = null;
      double bd = 1e9;
      Location bl = this.ball.getLocation();
      for (UUID id : this.actors()) {
         if (this.teamOf(id) == team) {
            double d = this.loc(id).distanceSquared(bl);
            if (d < bd) {
               bd = d;
               best = id;
            }
         }
      }
      return best;
   }

   void botTick(ArcadeBot b) {
      if (this.ball == null || !this.ball.isValid() || this.pause > 0) {
         b.stop();
         return;
      }
      int t = this.teamOf(b.id);
      Location goal = this.at(t == 0 ? L + 2 : -L - 2, BASE_Y + 1, 0);
      Location bl = this.ball.getLocation();
      Vector toGoal = goal.toVector().subtract(bl.toVector()).setY(0).normalize();
      Location behind = bl.clone().subtract(toGoal.clone().multiply(1.3));
      Location l = b.loc();
      // savunmacı: kendi yarısında kal
      boolean defender = Math.abs(b.id.hashCode()) % 3 == 0;
      double myHalf = t == 0 ? -1 : 1;
      if (defender && (bl.getX() - this.center.getX()) * myHalf < -4) {
         b.walk(this.at(myHalf * (L - 6), BASE_Y + 1, (bl.getZ() - this.center.getZ()) * 0.5), b.speed());
         return;
      }
      if (l.distanceSquared(behind) > 1.0 && l.distanceSquared(bl) > 2.2) {
         b.walk(behind, b.speed() * 1.15);
      } else {
         b.walk(bl, b.speed() * 1.15);
         if (l.distanceSquared(bl) < 3.5 && b.cooldown == 0) {
            b.entity.swingMainHand();
            Location from = bl.clone().subtract(toGoal.clone().multiply(1.0 + (this.rnd.nextDouble() - 0.5) * (0.6 - b.skill * 0.2)));
            this.kick(from, 0.8 + b.skill * 0.15, 0.25);
            b.cooldown = 12;
         }
      }
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§8" + this.mode.title);
      out.add("§0");
      out.add("§fSüre: §a" + time(this.limit() - this.liveTicks / 20L));
      out.add("§1");
      out.add(this.teamName(0) + " §f" + this.teamScore(0) + " §7- §f" + this.teamScore(1) + " " + this.teamName(1));
      out.add("§7İlk §f" + GOAL + " §7gol kazanır");
      return out;
   }

   void cleanup() {
      if (this.ball != null) {
         this.ball.remove();
      }
      if (this.look != null) {
         this.look.remove();
      }
   }
}

// =====================================================================================================================
/** Boya Savaşı: zemini kendi renginle boya. */
final class PaintGame extends BotGame {
   static final int R = 16;
   final Map<Long, Integer> owner = new HashMap<>();

   PaintGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return R + 3;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 120;
   }

   boolean scoreGame() {
      return true;
   }

   void buildMap() {
      for (int x = -R; x <= R; x++) {
         for (int z = -R; z <= R; z++) {
            boolean edge = Math.abs(x) == R || Math.abs(z) == R;
            this.set(x, BASE_Y, z, edge ? Material.QUARTZ_BLOCK : Material.WHITE_WOOL);
            if (edge) {
               this.set(x, BASE_Y + 1, z, Material.QUARTZ_SLAB);
               this.set(x, BASE_Y + 2, z, Material.BARRIER);
               this.set(x, BASE_Y + 3, z, Material.BARRIER);
            }
         }
      }
      for (int i = 0; i < 8; i++) {
         int x = this.rnd.nextInt(2 * R - 8) - R + 4;
         int z = this.rnd.nextInt(2 * R - 8) - R + 4;
         this.box(x, BASE_Y + 1, z, x + 1, BASE_Y + 2, z + 1, Material.QUARTZ_PILLAR);
      }
   }

   Location spawn(int i, int n, UUID id) {
      int t = this.teamOf(id);
      return this.faceCenter(this.at((t == 0 ? -1 : 1) * (R - 3), BASE_Y + 1, this.rnd.nextInt(2 * R - 8) - R + 4));
   }

   void setup(UUID id) {
      this.armor(id, this.teamOf(id));
      this.give(id, 0, named(Material.SNOWBALL, "§d§lBOYA TOPU", "§7Fırlat, zemini boya"));
      Player p = this.player(id);
      if (p != null) {
         p.getInventory().setItem(0, new ItemStack(Material.SNOWBALL, 16));
      }
   }

   void paint(Block b, int t) {
      if (b.getY() != BASE_Y || !b.getType().name().endsWith("_WOOL")) {
         return;
      }
      Integer old = this.owner.get(key(b));
      if (old != null && old == t) {
         return;
      }
      this.owner.put(key(b), t);
      b.setType(this.dyed(t, "WOOL"), false);
   }

   void splash(Location at, int t, int r) {
      for (int dx = -r; dx <= r; dx++) {
         for (int dz = -r; dz <= r; dz++) {
            if (dx * dx + dz * dz <= r * r + 1) {
               this.paint(this.world.getBlockAt(at.getBlockX() + dx, BASE_Y, at.getBlockZ() + dz), t);
            }
         }
      }
   }

   void tickGame() {
      for (UUID id : this.actors()) {
         this.paint(this.loc(id).clone().add(0, -0.5, 0).getBlock(), this.teamOf(id));
         Player p = this.player(id);
         if (p != null && this.liveTicks % 20 == 0) {
            ItemStack it = p.getInventory().getItem(0);
            if (it == null || it.getType() != Material.SNOWBALL || it.getAmount() < 16) {
               p.getInventory().setItem(0, new ItemStack(Material.SNOWBALL, Math.min(16, (it == null || it.getType() != Material.SNOWBALL ? 0 : it.getAmount()) + 2)));
            }
         }
      }
      if (this.liveTicks % 20 == 0) {
         // takım puanı = boyalı blok sayısı (puanlar takım başına sanal kimlikte)
         int[] cnt = new int[this.teamCount];
         for (int v : this.owner.values()) {
            cnt[v]++;
         }
         for (int t = 0; t < this.teamCount; t++) {
            UUID tid = new UUID(1, t);
            this.team.put(tid, t);
            this.score.put(tid, cnt[t]);
         }
      }
   }

   void onProjectileHit(ProjectileHitEvent e) {
      if (!(e.getEntity() instanceof Snowball)) {
         return;
      }
      UUID s = null;
      ArcadeBot b = this.arcade.botOf(e.getEntity());
      if (b != null) {
         s = b.id;
      } else if (e.getEntity().getShooter() instanceof Player p) {
         s = p.getUniqueId();
      }
      if (s == null) {
         return;
      }
      Location at = e.getHitBlock() != null ? e.getHitBlock().getLocation() : e.getEntity().getLocation();
      this.splash(at, this.teamOf(s), 2);
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      LivingEntity v = this.entity(victim);
      if (v != null) {
         this.splash(v.getLocation(), this.teamOf(attacker), 1);
      }
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§8" + this.mode.title);
      out.add("§0");
      out.add("§fSüre: §a" + time(this.limit() - this.liveTicks / 20L));
      out.add("§1");
      for (int t = 0; t < this.teamCount; t++) {
         out.add(this.teamName(t) + "§7: §f" + this.teamScore(t) + " blok");
      }
      return out;
   }

   void botTick(ArcadeBot b) {
      int t = this.teamOf(b.id);
      Location l = b.loc();
      if (b.goal == null || b.think == 0 || b.goal.distanceSquared(l) < 2) {
         Location best = null;
         for (int k = 0; k < 12; k++) {
            Location g = this.at(this.rnd.nextInt(2 * R - 4) - R + 2, BASE_Y + 1, this.rnd.nextInt(2 * R - 4) - R + 2);
            Integer o = this.owner.get(key(g.clone().add(0, -1, 0).getBlock()));
            if (o == null || o != t) {
               best = g;
               break;
            }
         }
         b.goal = best == null ? this.at(0, BASE_Y + 1, 0) : best;
         b.think = 60;
      }
      b.walk(b.goal, b.speed());
      if (b.cooldown == 0) {
         Location target = b.goal.clone().add(this.rnd.nextInt(9) - 4, -1, this.rnd.nextInt(9) - 4);
         UUID enemy = this.nearestEnemy(b.id, 12);
         if (enemy != null && this.rnd.nextBoolean()) {
            target = this.loc(enemy);
         }
         b.shoot(Snowball.class, target, 1.5, 0.6);
         b.cooldown = 10 - b.skill * 2;
      }
   }
}

// =====================================================================================================================
/** Koyun Topla: koyunları kendi ağılına taşı. */
final class SheepGame extends BotGame {
   static final int R = 20;
   final List<Sheep> sheep = new ArrayList<>();
   final Map<UUID, Sheep> carrying = new HashMap<>();

   SheepGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return R + 3;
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

   String scoreName() {
      return "Koyun";
   }

   Location pen(int t) {
      int[][] c = {{-1, -1}, {1, 1}, {1, -1}, {-1, 1}};
      return this.at(c[t % 4][0] * (R - 4) + 0.5, BASE_Y + 1, c[t % 4][1] * (R - 4) + 0.5);
   }

   void buildMap() {
      for (int x = -R; x <= R; x++) {
         for (int z = -R; z <= R; z++) {
            boolean edge = Math.abs(x) == R || Math.abs(z) == R;
            this.set(x, BASE_Y, z, Material.GRASS_BLOCK);
            if (edge) {
               this.set(x, BASE_Y + 1, z, Material.OAK_FENCE);
               this.set(x, BASE_Y + 2, z, Material.BARRIER);
            }
         }
      }
      for (int t = 0; t < 4; t++) {
         Location p = this.pen(t);
         int px = p.getBlockX() - this.center.getBlockX();
         int pz = p.getBlockZ() - this.center.getBlockZ();
         this.box(px - 2, BASE_Y, pz - 2, px + 2, BASE_Y, pz + 2, this.dyed(t, "CONCRETE"));
         this.set(px, BASE_Y + 1, pz, Material.HAY_BLOCK);
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.faceCenter(this.pen(this.teamOf(id)).add(this.rnd.nextInt(3) - 1, 1, this.rnd.nextInt(3) - 1));
   }

   void setup(UUID id) {
      this.armor(id, this.teamOf(id));
      this.give(id, 0, Kit.kbStick(1));
   }

   void tickGame() {
      this.sheep.removeIf(s -> !s.isValid());
      if (this.liveTicks % 40 == 0 && this.sheep.size() < 10) {
         Location l = this.at(this.rnd.nextInt(13) - 6, BASE_Y + 1, this.rnd.nextInt(13) - 6);
         this.sheep.add(this.world.spawn(l, Sheep.class, s -> {
            s.setPersistent(false);
            s.setColor(org.bukkit.DyeColor.WHITE);
         }));
      }
      for (Map.Entry<UUID, Sheep> e : new ArrayList<>(this.carrying.entrySet())) {
         UUID id = e.getKey();
         LivingEntity en = this.entity(id);
         Sheep s = e.getValue();
         if (en == null || !this.alive.contains(id) || !s.isValid()) {
            this.carrying.remove(id);
            if (s.isValid()) {
               s.leaveVehicle();
            }
            continue;
         }
         if (en.getLocation().distanceSquared(this.pen(this.teamOf(id))) < 7) {
            this.carrying.remove(id);
            s.remove();
            this.addScore(id, 1);
            this.message(this.coloredId(id) + " §7bir koyun getirdi! §8(" + this.teamName(this.teamOf(id)) + " §f" + this.teamScore(this.teamOf(id)) + "§8)");
            this.world.playSound(en.getLocation(), Sound.ENTITY_SHEEP_AMBIENT, 1.0F, 1.2F);
         }
      }
   }

   void grab(UUID id, Sheep s) {
      if (this.carrying.containsKey(id) || this.carrying.containsValue(s) || !s.getPassengers().isEmpty() || s.isInsideVehicle()) {
         return;
      }
      LivingEntity en = this.entity(id);
      if (en != null && en.addPassenger(s)) {
         this.carrying.put(id, s);
         s.setColor(org.bukkit.DyeColor.valueOf(DYES[this.teamOf(id) % DYES.length].equals("LIME") ? "LIME" : DYES[this.teamOf(id) % DYES.length]));
      }
   }

   void onInteractEntity(PlayerInteractEntityEvent e) {
      if (e.getRightClicked() instanceof Sheep s && this.sheep.contains(s)) {
         this.grab(e.getPlayer().getUniqueId(), s);
      }
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      Sheep s = this.carrying.remove(victim);
      if (s != null) {
         s.leaveVehicle();
         s.setColor(org.bukkit.DyeColor.WHITE);
      }
      LivingEntity v = this.entity(victim);
      LivingEntity a = this.entity(attacker);
      if (v != null && a != null && !this.isBot(attacker)) {
         this.later(1, () -> push(v, a.getLocation(), 0.5, 0.3));
      }
   }

   boolean onDeath(UUID id, UUID killer) {
      Sheep s = this.carrying.remove(id);
      if (s != null) {
         s.leaveVehicle();
      }
      this.respawn(id, this.spawn(0, 0, id));
      return false;
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      if (this.carrying.containsKey(b.id)) {
         b.walk(this.pen(this.teamOf(b.id)), b.speed());
         return;
      }
      UUID enemy = this.nearestEnemy(b.id, 3);
      if (enemy != null && this.carrying.containsKey(enemy)) {
         LivingEntity te = this.entity(enemy);
         b.walk(te.getLocation(), b.speed() * 1.2);
         if (b.attack(te, 1.0, 3.2)) {
            push(te, l, 0.5, 0.3);
         }
         return;
      }
      Sheep best = null;
      double bd = 1e9;
      for (Sheep s : this.sheep) {
         if (s.isValid() && !this.carrying.containsValue(s)) {
            double d = s.getLocation().distanceSquared(l);
            if (d < bd) {
               bd = d;
               best = s;
            }
         }
      }
      if (best != null) {
         b.walk(best.getLocation(), b.speed() * 1.1);
         if (bd < 4) {
            this.grab(b.id, best);
         }
      }
   }

   void cleanup() {
      for (Sheep s : this.sheep) {
         s.remove();
      }
   }
}

// =====================================================================================================================
/** Kazma Düellosu: kulendeki elmas çekirdeği koru, rakibinkini kaz. */
final class PickaxeGame extends BotGame {
   static final int D = 14;
   static final int H = 9;
   final Map<Integer, Boolean> core = new HashMap<>();

   PickaxeGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return D + 6;
   }

   int minY() {
      return BASE_Y - 8;
   }

   Location tower(int t) {
      int[][] c = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
      return this.at(c[t % 4][0] * D + 0.5, BASE_Y + H + 1, c[t % 4][1] * D + 0.5);
   }

   Location corePos(int t) {
      return this.tower(t).add(0, -H + 1, 0);
   }

   void buildMap() {
      int n = Math.max(2, this.teamCount);
      for (int t = 0; t < n; t++) {
         Location tw = this.tower(t);
         int tx = tw.getBlockX() - this.center.getBlockX();
         int tz = tw.getBlockZ() - this.center.getBlockZ();
         Material wool = this.dyed(t, "WOOL");
         this.box(tx - 2, BASE_Y, tz - 2, tx + 2, BASE_Y + H, tz + 2, wool);
         this.set(tx, BASE_Y + 1, tz, Material.DIAMOND_BLOCK);
         this.core.put(t, true);
         // merkeze köprü
         int steps = D - 3;
         for (int i = 0; i <= steps; i++) {
            double f = (double)i / steps;
            int bx = (int)Math.round(tx * (1 - f) + 0 * f);
            int bz = (int)Math.round(tz * (1 - f) + 0 * f);
            this.set(bx, BASE_Y + H, bz, Material.OAK_PLANKS);
         }
      }
      this.disc(BASE_Y + H, 3, Material.SMOOTH_STONE);
   }

   Location spawn(int i, int n, UUID id) {
      return this.faceCenter(this.tower(this.teamOf(id)));
   }

   boolean canBreak(Player p, Block b) {
      return b.getType().name().endsWith("_WOOL") || b.getType() == Material.DIAMOND_BLOCK || b.getType() == Material.OAK_PLANKS;
   }

   boolean canPlace(Player p, Block b) {
      return this.insideBuild(b);
   }

   void setup(UUID id) {
      this.give(id, 0, Kit.ench(Material.IRON_PICKAXE, "§7§lKAZMA", Enchantment.EFFICIENCY, 3));
      this.give(id, 1, Kit.kbStick(1));
      Player p = this.player(id);
      if (p != null) {
         p.getInventory().setItem(2, new ItemStack(this.dyed(this.teamOf(id), "WOOL"), 32));
      }
   }

   void onBreak(BlockBreakEvent e) {
      Block b = e.getBlock();
      if (!this.canBreak(e.getPlayer(), b)) {
         e.setCancelled(true);
         return;
      }
      e.setDropItems(false);
      if (b.getType() == Material.DIAMOND_BLOCK) {
         int owner = this.coreOwner(b);
         if (owner == this.teamOf(e.getPlayer().getUniqueId())) {
            e.setCancelled(true);
            return;
         }
         this.coreBroken(owner, e.getPlayer().getUniqueId());
      }
   }

   int coreOwner(Block b) {
      for (int t = 0; t < 4; t++) {
         if (this.corePos(t).getBlock().equals(b)) {
            return t;
         }
      }
      return -1;
   }

   void coreBroken(int owner, UUID by) {
      if (owner < 0 || !this.core.getOrDefault(owner, false)) {
         return;
      }
      this.core.put(owner, false);
      this.addScore(by, 5);
      this.message("§b§l💎 " + this.teamName(owner) + " §7çekirdeği " + this.coloredId(by) + " §7tarafından kırıldı!");
      this.sound(Sound.ENTITY_WITHER_BREAK_BLOCK, 1.0F);
      for (UUID id : this.actors()) {
         if (this.teamOf(id) == owner) {
            this.out(id);
         }
      }
   }

   boolean onDeath(UUID id, UUID killer) {
      if (this.core.getOrDefault(this.teamOf(id), false)) {
         this.respawn(id, this.tower(this.teamOf(id)));
         return false;
      }
      return true;
   }

   void tickGame() {
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      LivingEntity v = this.entity(victim);
      LivingEntity a = this.entity(attacker);
      if (v != null && a != null && !this.isBot(attacker)) {
         this.later(1, () -> push(v, a.getLocation(), 0.5, 0.3));
      }
   }

   void botTick(ArcadeBot b) {
      int t = this.teamOf(b.id);
      Location l = b.loc();
      UUID enemy = this.nearestEnemy(b.id, 3.5);
      if (enemy != null) {
         LivingEntity te = this.entity(enemy);
         if (b.attack(te, 1.0, 3.2)) {
            push(te, l, 0.5, 0.3);
         }
      }
      // hedef: en yakın sağlam rakip çekirdek
      int target = -1;
      double bd = 1e9;
      for (int o = 0; o < this.teamCount; o++) {
         if (o != t && this.core.getOrDefault(o, false)) {
            double d = this.tower(o).distanceSquared(l);
            if (d < bd) {
               bd = d;
               target = o;
            }
         }
      }
      if (target < 0) {
         return;
      }
      Location tw = this.tower(target);
      Location cp = this.corePos(target);
      double h = Math.hypot(l.getX() - tw.getX(), l.getZ() - tw.getZ());
      if (h > 1.5) {
         b.walk(tw, b.speed());
         return;
      }
      // kulenin üstündeyiz: aşağı kaz
      b.hold(Material.IRON_PICKAXE);
      if (b.cooldown == 0) {
         Block below = l.clone().add(0, -0.5, 0).getBlock();
         if (below.getType() == Material.DIAMOND_BLOCK) {
            below.setType(Material.AIR, false);
            this.coreBroken(target, b.id);
         } else if (below.getType().name().endsWith("_WOOL")) {
            below.setType(Material.AIR, false);
            this.world.playSound(below.getLocation(), Sound.BLOCK_WOOL_BREAK, 1.0F, 1.0F);
         }
         b.entity.swingMainHand();
         b.cooldown = 14 - b.skill * 3;
      }
      b.walk(cp, 0.08);
   }
}

// =====================================================================================================================
/** Yumurta Savaşları: adalarda yumurtayla rakibi aşağı at. Her aktörün 3 canı var. */
final class EggWarsGame extends BotGame {
   static final int D = 16;
   final Map<UUID, Integer> lives = new HashMap<>();

   EggWarsGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return D + 8;
   }

   int minY() {
      return BASE_Y - 12;
   }

   Location island(int t) {
      int[][] c = {{-1, -1}, {1, 1}, {1, -1}, {-1, 1}};
      return this.at(c[t % 4][0] * D + 0.5, BASE_Y + 1, c[t % 4][1] * D + 0.5);
   }

   void buildMap() {
      int n = Math.max(2, this.teamCount);
      for (int t = 0; t < n; t++) {
         Location il = this.island(t);
         int ix = il.getBlockX() - this.center.getBlockX();
         int iz = il.getBlockZ() - this.center.getBlockZ();
         for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
               if (x * x + z * z <= 18) {
                  this.set(ix + x, BASE_Y, iz + z, Material.GRASS_BLOCK);
                  this.set(ix + x, BASE_Y - 1, iz + z, Material.DIRT);
                  if (x * x + z * z <= 8) {
                     this.set(ix + x, BASE_Y - 2, iz + z, Material.STONE);
                  }
               }
            }
         }
         this.set(ix, BASE_Y, iz, this.dyed(t, "WOOL"));
         // merkeze ince köprü
         int steps = D;
         for (int i = 4; i <= steps - 4; i++) {
            double f = (double)i / steps;
            this.set((int)Math.round(ix * (1 - f)), BASE_Y, (int)Math.round(iz * (1 - f)), this.dyed(t, "WOOL"));
         }
      }
      this.disc(BASE_Y, 5, Material.MOSS_BLOCK);
      this.disc(BASE_Y + 1, 2, Material.MOSS_CARPET);
      this.set(0, BASE_Y + 1, 0, Material.DRAGON_EGG);
      // 3D takım yumurtaları (paketi olanlara; ada merkezinin üstünde döner)
      for (int t = 0; t < n; t++) {
         Model3D.attach(this, null, this.island(t).add(0, 2.4, 0), "egg", COLORS[t % COLORS.length], 1.6F, 0, 12.0F);
      }
      Model3D.attach(this, null, this.at(0.5, BASE_Y + 3.2, 0.5), "egg", org.bukkit.Color.fromRGB(255, 200, 40), 1.2F, 0, 12.0F);
   }

   Location spawn(int i, int n, UUID id) {
      return this.faceCenter(this.island(this.teamOf(id)).add(this.rnd.nextInt(3) - 1, 0, this.rnd.nextInt(3) - 1));
   }

   void setup(UUID id) {
      this.lives.putIfAbsent(id, 3);
      this.armor(id, this.teamOf(id));
      this.give(id, 0, named(Material.EGG, "§e§lPATLAYAN YUMURTA", "§7Fırlat, rakibi uçur!"));
      Player p = this.player(id);
      if (p != null) {
         p.getInventory().setItem(0, new ItemStack(Material.EGG, 16));
         p.getInventory().setItem(1, Kit.kbStick(1));
         p.getInventory().setItem(2, new ItemStack(this.dyed(this.teamOf(id), "WOOL"), 16));
      }
   }

   boolean canPlace(Player p, Block b) {
      return b.getType() == Material.AIR && b.getY() <= BASE_Y + 3 && this.insideBuild(b);
   }

   void tickGame() {
      if (this.liveTicks % 30 == 0) {
         for (UUID id : this.actors()) {
            Player p = this.player(id);
            if (p != null) {
               ItemStack it = p.getInventory().getItem(0);
               int have = it != null && it.getType() == Material.EGG ? it.getAmount() : 0;
               if (have < 16) {
                  p.getInventory().setItem(0, new ItemStack(Material.EGG, have + 1));
               }
            }
         }
      }
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      LivingEntity v = this.entity(victim);
      LivingEntity a = this.entity(attacker);
      if (v == null || a == null) {
         return;
      }
      boolean egg = e instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof Egg;
      Location from = egg ? ((EntityDamageByEntityEvent)e).getDamager().getLocation().subtract(((EntityDamageByEntityEvent)e).getDamager().getVelocity()) : a.getLocation();
      double h = egg ? 1.05 : 0.6;
      this.later(1, () -> push(v, from, h, 0.42));
   }

   boolean onDeath(UUID id, UUID killer) {
      int left = this.lives.getOrDefault(id, 3) - 1;
      this.lives.put(id, left);
      if (killer != null) {
         this.addScore(killer, 1);
      }
      if (left <= 0) {
         return true;
      }
      Player p = this.player(id);
      if (p != null) {
         p.sendTitle("§c" + left + " ❤", "§7can kaldı", 0, 30, 5);
      }
      this.respawn(id, this.spawn(0, 0, id));
      return false;
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§8" + this.mode.title);
      out.add("§0");
      for (int t = 0; t < this.teamCount; t++) {
         int sum = 0;
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == t) {
               sum += this.lives.getOrDefault(id, 0);
            }
         }
         out.add(this.teamName(t) + "§7: " + (sum > 0 ? "§c" + sum + " ❤" : "§8elendi"));
      }
      return out;
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      Location home = this.island(this.teamOf(b.id));
      UUID t = this.nearestEnemy(b.id, 28);
      if (t != null && b.cooldown == 0) {
         b.shoot(Egg.class, this.loc(t).add(0, 1.0, 0), 1.5, 0.7);
         b.cooldown = 14 - b.skill * 3 + this.rnd.nextInt(6);
      }
      UUID close = this.nearestEnemy(b.id, 3.2);
      if (close != null) {
         LivingEntity te = this.entity(close);
         if (b.attack(te, 1.0, 3.2)) {
            push(te, l, 0.6, 0.38);
         }
      }
      // genelde kendi adasında, bazen merkeze yürür
      if (b.goal == null || b.think == 0) {
         b.goal = this.rnd.nextInt(4) == 0 ? this.at(0.5, BASE_Y + 1, 0.5) : home.clone().add(this.rnd.nextInt(5) - 2, 0, this.rnd.nextInt(5) - 2);
         b.think = 80 + this.rnd.nextInt(60);
      }
      // kenardan uzak dur
      Block under = l.clone().add(b.entity.getVelocity().clone().setY(0).multiply(4)).add(0, -1, 0).getBlock();
      if (under.getType() == Material.AIR && b.onGround()) {
         b.walk(home, b.speed());
      } else {
         b.walk(b.goal, b.speed() * 0.8);
      }
   }
}

// =====================================================================================================================
/** Ortak arena haritaları. */
final class ArenaMaps {
   private ArenaMaps() {
   }

   /** Taş harabeler: dövüş oyunları için siperli düz arena. */
   static void ruins(BotGame g, int r) {
      for (int x = -r; x <= r; x++) {
         for (int z = -r; z <= r; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d <= r + 0.4) {
               g.set(x, ArcadeGame.BASE_Y, z, (x * 31 + z * 17 & 7) == 0 ? Material.MOSSY_STONE_BRICKS : (x * 13 + z * 7 & 3) == 0 ? Material.CRACKED_STONE_BRICKS : Material.STONE_BRICKS);
            }
            if (d > r - 0.6 && d <= r + 0.4) {
               for (int y = 1; y <= 4; y++) {
                  g.set(x, ArcadeGame.BASE_Y + y, z, y <= 2 ? Material.STONE_BRICK_WALL : Material.BARRIER);
               }
            }
         }
      }
      java.util.Random rnd = new java.util.Random(g.slot * 7L + 3);
      for (int i = 0; i < 22; i++) {
         int x = rnd.nextInt(2 * r - 8) - r + 4;
         int z = rnd.nextInt(2 * r - 8) - r + 4;
         int h = 1 + rnd.nextInt(3);
         int w = rnd.nextInt(3);
         for (int dx = 0; dx <= w; dx++) {
            for (int y = 1; y <= h; y++) {
               g.set(x + dx, ArcadeGame.BASE_Y + y, z, rnd.nextInt(4) == 0 ? Material.MOSSY_COBBLESTONE : Material.COBBLESTONE);
            }
         }
      }
      for (int i = 0; i < 6; i++) {
         int x = rnd.nextInt(2 * r - 8) - r + 4;
         int z = rnd.nextInt(2 * r - 8) - r + 4;
         g.set(x, ArcadeGame.BASE_Y + 1, z, Material.LANTERN);
      }
   }

   static Location randomSpot(BotGame g, int r) {
      for (int k = 0; k < 30; k++) {
         int x = g.rnd.nextInt(2 * r) - r;
         int z = g.rnd.nextInt(2 * r) - r;
         if (x * x + z * z < r * r && g.block(x, ArcadeGame.BASE_Y + 1, z).getType() == Material.AIR && g.block(x, ArcadeGame.BASE_Y + 2, z).getType() == Material.AIR) {
            return g.faceCenter(g.at(x + 0.5, ArcadeGame.BASE_Y + 1, z + 0.5));
         }
      }
      return g.at(0.5, ArcadeGame.BASE_Y + 1, 0.5);
   }
}
