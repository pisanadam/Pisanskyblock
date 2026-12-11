package com.pisan.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Sheep;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Rol değiştirmeli oyunlar: takım 0 / takım 1 (ör. saklanan / ebe). Bir takım kalınca biter. */
abstract class RoleGame extends BotGame {
   RoleGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   /** Başta kaç kişi takım 1 (ebe/zombi). */
   int firstHunters(int n) {
      return Math.max(1, n / 5);
   }

   void assignRoles() {
      List<UUID> ids = new ArrayList<>(this.participants);
      shuffle(ids);
      int h = this.firstHunters(ids.size());
      for (int i = 0; i < ids.size(); i++) {
         this.team.put(ids.get(i), i < h ? 1 : 0);
      }
      this.teamCount = 2;
      // skor tablosu takımlarını yeniden düzenle
      for (UUID id : ids) {
         this.setTeamEntry(id, this.team.get(id));
      }
   }

   void setTeamEntry(UUID id, int t) {
      String entry = this.isBot(id) ? (this.bot(id).valid() ? this.bot(id).entity.getUniqueId().toString() : null) : this.nameOf(id);
      if (entry == null) {
         return;
      }
      org.bukkit.scoreboard.Team old = this.board.getEntryTeam(entry);
      if (old != null) {
         old.removeEntry(entry);
      }
      org.bukkit.scoreboard.Team st = this.board.getTeam("t" + t);
      if (st != null) {
         st.addEntry(entry);
      }
      ArcadeBot b = this.bot(id);
      if (b != null) {
         b.color(TEAM_CODES[t]);
      }
   }

   void convert(UUID id) {
      this.team.put(id, 1);
      this.setTeamEntry(id, 1);
      this.becameHunter(id);
      this.checkWin();
   }

   abstract void becameHunter(UUID id);

   String teamName(int t) {
      return t == 1 ? this.hunterName() : this.runnerName();
   }

   abstract String hunterName();

   abstract String runnerName();

   void timeUp() {
      this.finish(0);
   }

   List<String> extraSidebar() {
      int a = 0;
      int b = 0;
      for (UUID id : this.actors()) {
         if (this.teamOf(id) == 1) {
            b++;
         } else {
            a++;
         }
      }
      return List.of("§a" + this.runnerName() + ": §f" + a, "§c" + this.hunterName() + ": §f" + b);
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§8" + this.mode.title);
      out.add("§0");
      out.add("§fSüre: §a" + time(this.limit() - this.liveTicks / 20L));
      out.addAll(this.extraSidebar());
      if (viewer != null) {
         out.add("§1");
         out.add("§7Rolün: " + (this.teamOf(viewer.getUniqueId()) == 1 ? "§c" + this.hunterName() : "§a" + this.runnerName()));
      }
      return out;
   }
}

// =====================================================================================================================
/** Saklambaç: saklananlar bloğa dönüşür; ebe bulup vurur. Bulunan ebe olur. */
final class HideSeekGame extends RoleGame {
   static final Material[] DISGUISES = {
      Material.OAK_LOG, Material.HAY_BLOCK, Material.BOOKSHELF, Material.MOSSY_COBBLESTONE, Material.OAK_LEAVES, Material.CRAFTING_TABLE,
      Material.PUMPKIN, Material.MELON, Material.BARREL, Material.STONE_BRICKS, Material.COBBLESTONE, Material.OAK_PLANKS
   };
   final Map<UUID, Material> disguise = new HashMap<>();
   final Map<UUID, BlockDisplay> shells = new HashMap<>();
   final Map<UUID, Interaction> boxes = new HashMap<>();
   final Map<UUID, Location> still = new HashMap<>();
   final Map<UUID, Integer> stillTicks = new HashMap<>();
   final Map<UUID, Block> solid = new HashMap<>();
   static final int R = 24;
   int release = 20 * 25;

   HideSeekGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return R + 3;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 25 + 180;
   }

   boolean quietDeaths() {
      return true;
   }

   String hunterName() {
      return "Ebe";
   }

   String runnerName() {
      return "Saklanan";
   }

   void buildMap() {
      // küçük köy: çim, yollar, evler, saman ve kütük yığınları (kılık blokları her yerde)
      for (int x = -R; x <= R; x++) {
         for (int z = -R; z <= R; z++) {
            boolean edge = Math.abs(x) == R || Math.abs(z) == R;
            this.set(x, BASE_Y, z, Math.abs(x) <= 1 || Math.abs(z) <= 1 ? Material.DIRT_PATH : Material.GRASS_BLOCK);
            if (edge) {
               for (int y = 1; y <= 4; y++) {
                  this.set(x, BASE_Y + y, z, y == 1 ? Material.OAK_FENCE : Material.BARRIER);
               }
            }
         }
      }
      java.util.Random r = new java.util.Random(this.slot * 31L + 5);
      int[][] houses = {{-15, -15}, {8, -16}, {-16, 8}, {9, 9}, {-5, 15}, {16, -4}};
      for (int[] h : houses) {
         int hx = h[0];
         int hz = h[1];
         this.box(hx, BASE_Y + 1, hz, hx + 6, BASE_Y + 4, hz + 6, Material.OAK_PLANKS);
         this.box(hx + 1, BASE_Y + 1, hz + 1, hx + 5, BASE_Y + 3, hz + 5, Material.AIR);
         this.box(hx, BASE_Y + 5, hz, hx + 6, BASE_Y + 5, hz + 6, Material.SPRUCE_PLANKS);
         this.box(hx + 3, BASE_Y + 1, hz, hx + 3, BASE_Y + 2, hz, Material.AIR);
         this.set(hx + 1, BASE_Y + 2, hz, Material.GLASS_PANE);
         this.set(hx + 5, BASE_Y + 2, hz, Material.GLASS_PANE);
         for (int k = 0; k < 4; k++) {
            this.set(hx + 1 + r.nextInt(5), BASE_Y + 1, hz + 1 + r.nextInt(5), DISGUISES[r.nextInt(DISGUISES.length)]);
         }
      }
      for (int i = 0; i < 90; i++) {
         int x = r.nextInt(2 * R - 4) - R + 2;
         int z = r.nextInt(2 * R - 4) - R + 2;
         if (Math.abs(x) <= 2 || Math.abs(z) <= 2) {
            continue;
         }
         Block b = this.block(x, BASE_Y + 1, z);
         if (b.getType() == Material.AIR) {
            b.setType(DISGUISES[r.nextInt(DISGUISES.length)], false);
            if (r.nextInt(3) == 0) {
               this.block(x, BASE_Y + 2, z).setType(DISGUISES[r.nextInt(DISGUISES.length)], false);
            }
         }
      }
      // ebe bekleme kafesi
      this.box(-2, BASE_Y + 12, -2, 2, BASE_Y + 12, 2, Material.GLASS);
      this.box(-2, BASE_Y + 13, -2, 2, BASE_Y + 15, 2, Material.BARRIER);
      this.box(-1, BASE_Y + 13, -1, 1, BASE_Y + 15, 1, Material.AIR);
   }

   Location cage() {
      return this.at(0.5, BASE_Y + 13, 0.5);
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 6, BASE_Y + 1);
   }

   void start() {
      this.assignRoles();
      for (UUID id : this.actors()) {
         if (this.teamOf(id) == 1) {
            this.tp(id, this.cage());
            this.hunterKit(id);
            Player p = this.player(id);
            if (p != null) {
               p.sendTitle("§c§lEBESİN", "§725 sn sonra serbest kalacaksın", 5, 60, 10);
               p.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, this.release, 0, false, false));
            }
         } else {
            Material m = DISGUISES[this.rnd.nextInt(DISGUISES.length)];
            this.disguise.put(id, m);
            this.hide(id, m);
            Player p = this.player(id);
            if (p != null) {
               p.sendTitle("§a§lSAKLAN!", "§7Kılığın: §f" + m.name().toLowerCase(Locale.ROOT).replace('_', ' '), 5, 60, 10);
               p.sendMessage("§a▶ §73 sn kıpırdamazsan §fkatı bloğa §7dönüşürsün. Ebe sana vurursa ebe olursun!");
            }
         }
      }
   }

   void hide(UUID id, Material m) {
      LivingEntity e = this.entity(id);
      if (e == null) {
         return;
      }
      e.addPotionEffect(new PotionEffect(PotionEffectType.INVISIBILITY, 20 * 600, 0, false, false));
      ArcadeBot b = this.bot(id);
      if (b != null) {
         b.entity.setCustomNameVisible(false);
         b.entity.setInvisible(true);
      }
      BlockData data = m.createBlockData();
      BlockDisplay d = this.world.spawn(e.getLocation(), BlockDisplay.class, s -> {
         s.setBlock(data);
         s.setTransformation(new Transformation(new Vector3f(-0.5F, 0, -0.5F), new Quaternionf(), new Vector3f(1, 1, 1), new Quaternionf()));
         s.setTeleportDuration(2);
         s.setPersistent(false);
      });
      Interaction box = this.world.spawn(e.getLocation(), Interaction.class, s -> {
         s.setInteractionWidth(1.05F);
         s.setInteractionHeight(1.05F);
         s.setResponsive(true);
         s.setPersistent(false);
      });
      this.shells.put(id, d);
      this.boxes.put(id, box);
      Player p = this.player(id);
      if (p != null) {
         for (Player o : this.online()) {
            if (!o.equals(p)) {
               o.hideEntity(this.plugin, p);
            }
         }
      }
   }

   void unhide(UUID id) {
      this.unsolid(id);
      BlockDisplay d = this.shells.remove(id);
      if (d != null) {
         d.remove();
      }
      Interaction box = this.boxes.remove(id);
      if (box != null) {
         box.remove();
      }
      LivingEntity e = this.entity(id);
      if (e != null) {
         e.removePotionEffect(PotionEffectType.INVISIBILITY);
         e.setInvisible(false);
         e.setCustomNameVisible(true);
      }
      Player p = this.player(id);
      if (p != null) {
         for (Player o : this.online()) {
            o.showEntity(this.plugin, p);
         }
      }
   }

   void solidify(UUID id) {
      Location l = this.loc(id);
      Block b = l.getBlock();
      if (b.getType() != Material.AIR) {
         return;
      }
      b.setType(this.disguise.get(id), false);
      this.solid.put(id, b);
      BlockDisplay d = this.shells.get(id);
      if (d != null) {
         d.setViewRange(0);
      }
      Player p = this.player(id);
      if (p != null) {
         p.sendActionBar(net.kyori.adventure.text.Component.text("§a■ Katı bloğa dönüştün!"));
         p.playSound(l, Sound.BLOCK_STONE_PLACE, 0.6F, 1.4F);
         p.setGameMode(GameMode.SPECTATOR);
         this.plugin.teleport(p, b.getLocation().add(0.5, 0, 0.5));
      }
   }

   void unsolid(UUID id) {
      Block b = this.solid.remove(id);
      if (b != null) {
         b.setType(Material.AIR, false);
         BlockDisplay d = this.shells.get(id);
         if (d != null) {
            d.setViewRange(1.0F);
         }
         Player p = this.player(id);
         if (p != null && this.alive.contains(id)) {
            p.setGameMode(GameMode.ADVENTURE);
            p.setFlying(false);
         }
      }
   }

   void hunterKit(UUID id) {
      this.give(id, 0, Kit.ench(Material.IRON_SWORD, "§c§lEBE KILICI", Enchantment.UNBREAKING, 3));
      this.armor(id, 0);
      LivingEntity e = this.entity(id);
      if (e != null) {
         e.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 600, 0, false, false));
      }
   }

   void becameHunter(UUID id) {
      this.unhide(id);
      this.hunterKit(id);
      this.message(this.coloredId(id) + " §7bulundu ve §cebe §7oldu!");
      Player p = this.player(id);
      if (p != null) {
         p.setGameMode(GameMode.SURVIVAL);
         p.sendTitle("§c§lBULUNDUN!", "§7Artık sen de ebesin", 5, 40, 10);
      }
      this.addScoreToHunter();
   }

   void addScoreToHunter() {
   }

   void found(UUID hider, UUID by) {
      if (this.teamOf(hider) != 0 || by == null || this.teamOf(by) != 1 || this.liveTicks < this.release) {
         return;
      }
      this.addScore(by, 1);
      Location l = this.loc(hider);
      if (l != null) {
         this.world.spawnParticle(Particle.POOF, l.clone().add(0, 0.5, 0), 15, 0.3, 0.3, 0.3, 0.02);
         this.world.playSound(l, Sound.ENTITY_PLAYER_HURT, 1.0F, 1.2F);
      }
      this.convert(hider);
   }

   void tickGame() {
      if (this.liveTicks == this.release) {
         this.message("§c§lEBELER SERBEST!");
         this.sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 1.0F);
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == 1) {
               this.tp(id, this.at(0.5, BASE_Y + 1, 0.5));
            }
         }
      } else if (this.liveTicks < this.release && this.liveTicks % 20 == 0) {
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == 1 && this.loc(id).getY() < BASE_Y + 12) {
               this.tp(id, this.cage());
            }
         }
      }
      for (UUID id : this.actors()) {
         if (this.teamOf(id) != 0) {
            continue;
         }
         LivingEntity e = this.entity(id);
         Location l = e.getLocation();
         BlockDisplay d = this.shells.get(id);
         Interaction box = this.boxes.get(id);
         Block sb = this.solid.get(id);
         Location prev = this.still.get(id);
         Player p = this.player(id);
         boolean moved = prev == null || prev.getWorld() != l.getWorld() || prev.distanceSquared(l) > 0.01;
         if (sb != null) {
            // katı blok: oyuncu (izleyici) bloğun içinde kalmalı; uzaklaşırsa çöz
            if (p != null && p.getLocation().distanceSquared(sb.getLocation().add(0.5, 0, 0.5)) > 0.6 || sb.getType() == Material.AIR) {
               this.unsolid(id);
               this.stillTicks.put(id, 0);
            }
            continue;
         }
         if (moved) {
            this.still.put(id, l.clone());
            this.stillTicks.put(id, 0);
         } else {
            int st = this.stillTicks.merge(id, 1, Integer::sum);
            if (st == 60) {
               this.solidify(id);
            } else if (p != null && st > 0 && st < 60 && st % 20 == 0) {
               p.sendActionBar(net.kyori.adventure.text.Component.text("§7Katılaşma: " + "■".repeat(st / 20) + "□".repeat(3 - st / 20)));
            }
         }
         if (d != null) {
            Location bl = l.getBlock().getLocation().add(0.5, 0, 0.5);
            d.teleport(moved ? l : bl);
         }
         if (box != null) {
            box.teleport(l);
         }
      }
      if (this.liveTicks % 20 == 0) {
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == 0) {
               this.addScore(id, 1);
            }
         }
      }
      // zaman yaklaşırken ipucu: saklananlar ara ara ses çıkarır
      if (this.liveTicks > this.release && this.liveTicks % (20 * 15) == 0) {
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == 0) {
               this.world.playSound(this.loc(id), Sound.ENTITY_CAT_AMBIENT, 1.2F, 1.4F);
            }
         }
      }
   }

   UUID hiderAt(Location l) {
      for (UUID id : this.actors()) {
         if (this.teamOf(id) == 0) {
            Block sb = this.solid.get(id);
            if (sb != null && sb.getLocation().equals(l.getBlock().getLocation())) {
               return id;
            }
         }
      }
      return null;
   }

   void onInteract(PlayerInteractEvent e) {
      if (e.getClickedBlock() != null && this.teamOf(e.getPlayer().getUniqueId()) == 1) {
         UUID h = this.hiderAt(e.getClickedBlock().getLocation());
         if (h != null) {
            this.found(h, e.getPlayer().getUniqueId());
         }
      }
   }

   void onEntityDamage(EntityDamageEvent e) {
      e.setCancelled(true);
      if (e instanceof EntityDamageByEntityEvent ed && e.getEntity() instanceof Interaction box) {
         UUID by = this.hitter(e);
         for (Map.Entry<UUID, Interaction> en : this.boxes.entrySet()) {
            if (en.getValue().equals(box)) {
               this.found(en.getKey(), by);
               return;
            }
         }
      }
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      e.setCancelled(true);
      this.found(victim, attacker);
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      if (this.teamOf(b.id) == 1) {
         if (this.liveTicks < this.release) {
            return;
         }
         // en yakın saklananı belirli bir şansla "fark et"
         UUID seen = null;
         double bd = 1e9;
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == 0) {
               double d = this.loc(id).distanceSquared(l);
               boolean solidHider = this.solid.containsKey(id);
               double sight = solidHider ? 5 + b.skill * 2 : 9 + b.skill * 3;
               if (d < sight * sight && d < bd && (this.rnd.nextInt(30) < 2 + b.skill * 2 || id.equals(b.target))) {
                  bd = d;
                  seen = id;
               }
            }
         }
         if (seen != null) {
            b.target = seen;
            Location tl = this.loc(seen);
            b.walk(tl, b.speed() * 1.15);
            if (tl.distanceSquared(l) < 6 && b.cooldown == 0) {
               b.face(tl);
               b.entity.swingMainHand();
               b.cooldown = 10;
               this.found(seen, b.id);
            }
         } else {
            b.target = null;
            if (b.goal == null || b.think == 0 || b.goal.distanceSquared(l) < 2) {
               b.goal = this.at(this.rnd.nextInt(2 * R - 6) - R + 3, BASE_Y + 1, this.rnd.nextInt(2 * R - 6) - R + 3);
               b.think = 100;
            }
            b.walk(b.goal, b.speed());
         }
      } else {
         // saklanan: aynı tür blokların yanına git ve dur
         if (this.solid.containsKey(b.id)) {
            return;
         }
         if (b.goal == null) {
            Material m = this.disguise.get(b.id);
            for (int k = 0; k < 200; k++) {
               int x = this.rnd.nextInt(2 * R - 4) - R + 2;
               int z = this.rnd.nextInt(2 * R - 4) - R + 2;
               Block blk = this.block(x, BASE_Y + 1, z);
               if (blk.getType() == m || k > 150 && blk.getType() != Material.AIR) {
                  for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                     Block n = blk.getRelative(d[0], 0, d[1]);
                     if (n.getType() == Material.AIR && n.getRelative(0, 1, 0).getType() == Material.AIR) {
                        b.goal = n.getLocation().add(0.5, 0, 0.5);
                        break;
                     }
                  }
                  if (b.goal != null) {
                     break;
                  }
               }
            }
            if (b.goal == null) {
               b.goal = l.clone();
            }
         }
         if (b.goal.distanceSquared(l) > 0.3) {
            b.walk(b.goal, b.speed());
         } else {
            b.stop();
         }
         // ebe çok yaklaşırsa kaç
         UUID hunter = null;
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == 1 && this.loc(id).distanceSquared(l) < 16 && this.liveTicks > this.release && !this.solid.containsKey(b.id)) {
               hunter = id;
            }
         }
         if (hunter != null && this.rnd.nextInt(3) == 0) {
            b.flee(this.loc(hunter), this.center, R - 3);
            b.goal = null;
         }
      }
   }

   void out(UUID id) {
      this.unhide(id);
      super.out(id);
   }

   void cleanup() {
      for (UUID id : new ArrayList<>(this.shells.keySet())) {
         this.unhide(id);
      }
      for (Block b : this.solid.values()) {
         b.setType(Material.AIR, false);
      }
   }

   void ended() {
      for (UUID id : new ArrayList<>(this.shells.keySet())) {
         this.unhide(id);
      }
   }
}

// =====================================================================================================================
/** Zombi Salgını: zombiler insanlara vurarak onları zombiye çevirir. */
final class ZombieGame extends RoleGame {
   ZombieGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 24;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 150;
   }

   boolean quietDeaths() {
      return true;
   }

   String hunterName() {
      return "Zombi";
   }

   String runnerName() {
      return "İnsan";
   }

   void buildMap() {
      ArenaMaps.ruins(this, 22);
      this.world.setTime(18000);
   }

   Location spawn(int i, int n, UUID id) {
      return ArenaMaps.randomSpot(this, 20);
   }

   void start() {
      this.assignRoles();
      for (UUID id : this.actors()) {
         if (this.teamOf(id) == 1) {
            this.becameHunter(id);
         } else {
            this.give(id, 0, Kit.ench(Material.WOODEN_SWORD, "§aSopa", Enchantment.KNOCKBACK, 1));
            this.give(id, 1, Kit.ench(Material.BOW, "§aYay", Enchantment.PUNCH, 1));
            Player p = this.player(id);
            if (p != null) {
               p.getInventory().setItem(9, new ItemStack(Material.ARROW, 24));
               p.sendTitle("§a§lİNSANSIN", "§7" + this.limit() / 60 + " dakika hayatta kal!", 5, 60, 10);
            }
         }
      }
   }

   void becameHunter(UUID id) {
      LivingEntity e = this.entity(id);
      ArcadeBot b = this.bot(id);
      Player p = this.player(id);
      if (p != null) {
         p.getInventory().clear();
         p.getInventory().setHelmet(new ItemStack(Material.ZOMBIE_HEAD));
         p.sendTitle("§2§lZOMBİSİN", "§7İnsanlara vur, onları da çevir!", 5, 50, 10);
      }
      if (b != null) {
         b.wear(EquipmentSlot.HEAD, new ItemStack(Material.ZOMBIE_HEAD));
         b.hold(null);
      }
      if (e != null) {
         e.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 600, 0, false, false));
         this.world.playSound(e.getLocation(), Sound.ENTITY_ZOMBIE_INFECT, 1.0F, 1.0F);
      }
   }

   void tickGame() {
      if (this.liveTicks % 20 == 0) {
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == 0) {
               this.addScore(id, 1);
            }
         }
      }
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      if (this.teamOf(attacker) == 1 && this.teamOf(victim) == 0 && !(e instanceof EntityDamageByEntityEvent ed && ed.getDamager() instanceof Arrow)) {
         e.setCancelled(true);
         this.addScore(attacker, 3);
         this.message(this.coloredId(victim) + " §2zombiye dönüştü! §8(" + this.coloredId(attacker) + "§8)");
         this.convert(victim);
      } else if (this.teamOf(attacker) == this.teamOf(victim)) {
         e.setCancelled(true);
      }
   }

   boolean onDeath(UUID id, UUID killer) {
      this.respawn(id, ArenaMaps.randomSpot(this, 20));
      return false;
   }

   void botTick(ArcadeBot b) {
      Location l = b.loc();
      if (this.teamOf(b.id) == 1) {
         UUID t = null;
         double bd = 1e9;
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == 0) {
               double d = this.loc(id).distanceSquared(l);
               if (d < bd) {
                  bd = d;
                  t = id;
               }
            }
         }
         if (t != null) {
            LivingEntity te = this.entity(t);
            b.walk(te.getLocation(), b.speed() * 1.05);
            b.attack(te, 1.0, 3.0);
         }
      } else {
         UUID z = null;
         double bd = 1e9;
         for (UUID id : this.actors()) {
            if (this.teamOf(id) == 1) {
               double d = this.loc(id).distanceSquared(l);
               if (d < bd) {
                  bd = d;
                  z = id;
               }
            }
         }
         if (z == null) {
            return;
         }
         Location zl = this.loc(z);
         if (bd < 9 && this.rnd.nextBoolean()) {
            b.hold(Material.WOODEN_SWORD);
            if (b.attack(this.entity(z), 1.0, 3.0)) {
               push(this.entity(z), l, 0.7, 0.3);
            }
         }
         if (bd > 49 && bd < 400 && b.cooldown == 0) {
            b.hold(Material.BOW);
            b.shoot(Arrow.class, zl.clone().add(0, 1, 0), 2.6, 0.8);
            b.cooldown = 25;
         }
         if (bd < 144) {
            b.flee(zl, this.center, 19);
         } else {
            b.stop();
         }
      }
   }

   void onProjectileHit(org.bukkit.event.entity.ProjectileHitEvent e) {
      if (e.getHitBlock() != null) {
         e.getEntity().remove();
      }
   }

   void ended() {
      this.world.setTime(6000);
   }
}

// =====================================================================================================================
/** Mızrak Turnuvası: atlı mızrak düellosu; rakibi attan düşüren puan alır. */
final class JoustGame extends BotGame {
   static final int R = 26;
   final Map<UUID, Horse> horses = new HashMap<>();
   final Map<UUID, Long> downUntil = new HashMap<>();

   JoustGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return R + 4;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int limit() {
      return 180;
   }

   boolean scoreGame() {
      return true;
   }

   boolean quietDeaths() {
      return true;
   }

   static Material lance() {
      Material m = Material.matchMaterial("IRON_SPEAR");
      return m == null ? Material.TRIDENT : m;
   }

   void buildMap() {
      for (int x = -R; x <= R; x++) {
         for (int z = -R; z <= R; z++) {
            double d = Math.sqrt(x * x + z * z);
            if (d <= R + 0.4) {
               this.set(x, BASE_Y, z, d > R - 1.5 ? Material.STRIPPED_OAK_WOOD : Material.SAND);
            }
            if (d > R - 0.6 && d <= R + 0.4) {
               this.set(x, BASE_Y + 1, z, Material.OAK_FENCE);
               this.set(x, BASE_Y + 2, z, Material.BARRIER);
               this.set(x, BASE_Y + 3, z, Material.BARRIER);
            }
         }
      }
      // orta çit (klasik turnuva hattı)
      for (int x = -12; x <= 12; x++) {
         this.set(x, BASE_Y + 1, 0, Material.SPRUCE_FENCE);
      }
      for (int a = 0; a < 360; a += 30) {
         int x = (int)Math.round(Math.cos(Math.toRadians(a)) * (R - 1));
         int z = (int)Math.round(Math.sin(Math.toRadians(a)) * (R - 1));
         this.set(x, BASE_Y + 2, z, this.dyed(a / 30, "BANNER"));
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, R - 6, BASE_Y + 1);
   }

   void setup(UUID id) {
      this.armor(id, this.teamOf(id));
      Player p = this.player(id);
      ItemStack l = Kit.ench(lance(), "§e§lMIZRAK", Enchantment.UNBREAKING, 3);
      if (p != null) {
         p.getInventory().setItem(0, l);
         p.getInventory().setHeldItemSlot(0);
      } else {
         this.give(id, 0, l);
      }
   }

   void start() {
      for (UUID id : this.actors()) {
         this.mount(id);
      }
   }

   void mount(UUID id) {
      LivingEntity e = this.entity(id);
      if (e == null) {
         return;
      }
      Horse old = this.horses.remove(id);
      if (old != null) {
         this.eject(old);
         old.remove();
      }
      Horse h = this.world.spawn(e.getLocation(), Horse.class, x -> {
         x.setTamed(true);
         x.setAdult();
         x.setPersistent(false);
         x.setInvulnerable(true);
         x.getInventory().setSaddle(new ItemStack(Material.SADDLE));
         x.setColor(Horse.Color.values()[this.rnd.nextInt(Horse.Color.values().length)]);
         try {
            x.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).setBaseValue(0.28);
         } catch (RuntimeException ignored) {
         }
      });
      h.addPassenger(e);
      this.horses.put(id, h);
   }

   void unhorse(UUID victim, UUID by) {
      Long until = this.downUntil.get(victim);
      if (until != null && until > this.liveTicks) {
         return;
      }
      Horse h = this.horses.remove(victim);
      if (h == null) {
         return;
      }
      this.eject(h);
      h.remove();
      this.downUntil.put(victim, this.liveTicks + 60);
      this.addScore(by, 1);
      LivingEntity v = this.entity(victim);
      LivingEntity a = this.entity(by);
      if (v != null && a != null) {
         push(v, a.getLocation(), 0.9, 0.5);
         this.world.playSound(v.getLocation(), Sound.ITEM_SHIELD_BREAK, 1.0F, 0.8F);
      }
      this.message(this.coloredId(by) + " §7mızrağıyla " + this.coloredId(victim) + " §7oyuncusunu attan düşürdü!");
      this.later(60, () -> {
         if (this.alive.contains(victim)) {
            this.tp(victim, this.ring(this.rnd.nextInt(8), 8, R - 6, BASE_Y + 1));
            this.later(1, () -> this.mount(victim));
         }
      });
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      e.setDamage(0);
      LivingEntity a = this.entity(attacker);
      if (a != null && a.getVehicle() instanceof Horse && this.horses.containsKey(victim)) {
         this.unhorse(victim, attacker);
      }
   }

   void onEntityDamage(EntityDamageEvent e) {
      e.setCancelled(true);
      // ata vurmak da sürücüyü düşürür
      if (e.getEntity() instanceof Horse h) {
         UUID by = this.hitter(e);
         for (Map.Entry<UUID, Horse> en : new ArrayList<>(this.horses.entrySet())) {
            if (en.getValue().equals(h) && by != null && !by.equals(en.getKey())) {
               LivingEntity a = this.entity(by);
               if (a != null && a.getVehicle() instanceof Horse) {
                  this.unhorse(en.getKey(), by);
               }
            }
         }
      }
   }

   void onOther(org.bukkit.event.Event e, Player p) {
      if (e instanceof org.bukkit.event.entity.EntityDismountEvent d && this.horses.containsKey(p.getUniqueId())) {
         d.setCancelled(true);
      }
   }

   boolean onDeath(UUID id, UUID killer) {
      this.later(1, () -> {
         this.tp(id, this.ring(this.rnd.nextInt(8), 8, R - 6, BASE_Y + 1));
         this.later(1, () -> this.mount(id));
      });
      return false;
   }

   void tickGame() {
   }

   void botTick(ArcadeBot b) {
      Horse h = this.horses.get(b.id);
      if (h == null || !h.isValid()) {
         return;
      }
      UUID t = null;
      double bd = 1e9;
      for (UUID id : this.actors()) {
         if (!id.equals(b.id) && this.horses.containsKey(id)) {
            double d = this.loc(id).distanceSquared(b.loc());
            if (d < bd) {
               bd = d;
               t = id;
            }
         }
      }
      if (t == null) {
         h.getPathfinder().moveTo(this.at(0, BASE_Y + 1, 0), 1.2);
         return;
      }
      LivingEntity te = this.entity(t);
      if (b.think == 0) {
         h.getPathfinder().moveTo(te.getLocation(), 1.6 + b.skill * 0.2);
         b.think = 6;
      }
      if (bd < 10 && b.cooldown == 0) {
         b.face(te.getEyeLocation());
         b.entity.swingMainHand();
         b.cooldown = 16 - b.skill * 3;
         if (this.rnd.nextInt(10) < 5 + b.skill * 2) {
            this.unhorse(t, b.id);
         }
      }
   }

   void cleanup() {
      for (Horse h : this.horses.values()) {
         h.remove();
      }
   }
}

// =====================================================================================================================
/** Yap ve Tahmin Et: kurucu kelimeyi inşa eder, diğerleri sohbetten tahmin eder. */
final class BuildGuessGame extends BotGame {
   static final String[] WORDS = {"ev", "agac", "kule", "kopru", "kalp", "kilic", "araba", "gemi", "cicek", "kardan adam", "piramit", "masa", "merdiven", "mantar", "roket", "balik"};
   static final String[] SHOWN = {"ev", "ağaç", "kule", "köprü", "kalp", "kılıç", "araba", "gemi", "çiçek", "kardan adam", "piramit", "masa", "merdiven", "mantar", "roket", "balık"};
   final List<UUID> order = new ArrayList<>();
   final Set<UUID> guessed = new HashSet<>();
   int round = -1;
   int word;
   int left;
   int pause;
   UUID builder;
   static final int PLOT = 7;
   static final int ROUND = 20 * 75;

   BuildGuessGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 18;
   }

   int minY() {
      return BASE_Y - 6;
   }

   boolean scoreGame() {
      return true;
   }

   boolean wantsChat() {
      return true;
   }

   void buildMap() {
      this.box(-16, BASE_Y, -16, 16, BASE_Y, 16, Material.SMOOTH_QUARTZ);
      this.box(-PLOT, BASE_Y, -PLOT, PLOT, BASE_Y, PLOT, Material.WHITE_CONCRETE);
      for (int x = -16; x <= 16; x++) {
         for (int z = -16; z <= 16; z++) {
            if (Math.abs(x) == 16 || Math.abs(z) == 16) {
               for (int y = 1; y <= 4; y++) {
                  this.set(x, BASE_Y + y, z, y == 1 ? Material.QUARTZ_SLAB : Material.BARRIER);
               }
            }
         }
      }
      // tribün halkası (izleyenler kurulum alanına giremesin)
      for (int x = -PLOT - 1; x <= PLOT + 1; x++) {
         for (int z = -PLOT - 1; z <= PLOT + 1; z++) {
            if (Math.abs(x) == PLOT + 1 || Math.abs(z) == PLOT + 1) {
               this.set(x, BASE_Y + 1, z, Material.LIGHT_BLUE_STAINED_GLASS);
               for (int y = 2; y <= 14; y++) {
                  this.set(x, BASE_Y + y, z, Material.BARRIER);
               }
            }
         }
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 12, BASE_Y + 1);
   }

   void start() {
      this.order.addAll(this.actors());
      shuffle(this.order);
      while (this.order.size() > 8) {
         this.order.remove(this.order.size() - 1);
      }
      this.nextRound();
   }

   void clearPlot() {
      this.box(-PLOT, BASE_Y + 1, -PLOT, PLOT, BASE_Y + 13, PLOT, Material.AIR);
   }

   void nextRound() {
      if (this.builder != null) {
         Player op = this.player(this.builder);
         if (op != null) {
            op.getInventory().clear();
            op.setGameMode(GameMode.ADVENTURE);
            this.plugin.teleport(op, this.spawn(this.rnd.nextInt(8), 8, this.builder));
         } else {
            ArcadeBot ob = this.bot(this.builder);
            if (ob != null) {
               ob.tp(this.spawn(this.rnd.nextInt(8), 8, this.builder));
            }
         }
      }
      this.round++;
      while (this.round < this.order.size() && this.entity(this.order.get(this.round)) == null) {
         this.round++;
      }
      if (this.round >= this.order.size()) {
         this.finish(this.bestTeam());
         return;
      }
      this.clearPlot();
      this.guessed.clear();
      this.builder = this.order.get(this.round);
      this.word = this.rnd.nextInt(WORDS.length);
      this.left = ROUND;
      this.tp(this.builder, this.at(0.5, BASE_Y + 1, 0.5));
      Player bp = this.player(this.builder);
      if (bp != null) {
         bp.setGameMode(GameMode.CREATIVE);
         bp.getInventory().clear();
         Material[] palette = {Material.OAK_PLANKS, Material.STONE_BRICKS, Material.RED_CONCRETE, Material.WHITE_WOOL, Material.GLASS, Material.OAK_LOG, Material.OAK_LEAVES, Material.YELLOW_CONCRETE, Material.BLUE_CONCRETE};
         for (int i = 0; i < palette.length; i++) {
            bp.getInventory().setItem(i, new ItemStack(palette[i], 64));
         }
         bp.sendTitle("§b§l" + SHOWN[this.word].toUpperCase(java.util.Locale.forLanguageTag("tr")), "§7Bunu inşa et! (yazma)", 5, 80, 10);
      } else {
         ArcadeBot b = this.bot(this.builder);
         if (b != null) {
            b.timer = 0;
            b.index = 0;
         }
      }
      this.message("§b§lTUR " + (this.round + 1) + "/" + this.order.size() + " §7• Kurucu: " + this.coloredId(this.builder) + " §7• §f" + "_ ".repeat(SHOWN[this.word].length()).trim());
   }

   boolean canPlace(Player p, Block b) {
      return p.getUniqueId().equals(this.builder) && Math.abs(b.getX() - this.center.getBlockX()) <= PLOT && Math.abs(b.getZ() - this.center.getBlockZ()) <= PLOT && b.getY() > BASE_Y;
   }

   boolean canBreak(Player p, Block b) {
      return this.canPlace(p, b);
   }

   boolean hideChat(Player p, String msg) {
      if (p.getUniqueId().equals(this.builder)) {
         return true;
      }
      return ArcadeMode.norm(msg).equals(ArcadeMode.norm(WORDS[this.word]));
   }

   void onChat(Player p, String msg) {
      this.guess(p.getUniqueId(), msg);
   }

   void guess(UUID id, String msg) {
      if (this.builder == null || id.equals(this.builder) || this.guessed.contains(id) || this.pause > 0) {
         return;
      }
      if (ArcadeMode.norm(msg).equals(ArcadeMode.norm(WORDS[this.word]))) {
         this.guessed.add(id);
         int pts = Math.max(1, 4 - this.guessed.size() + 1);
         this.addScore(id, pts);
         this.addScore(this.builder, 1);
         this.message("§a✔ " + this.coloredId(id) + " §akelimeyi bildi! §7(+" + pts + ")");
         this.sound(Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.6F);
         int guessers = this.actors().size() - 1;
         if (this.guessed.size() >= guessers) {
            this.endRound();
         } else if (this.left > 20 * 15) {
            this.left = 20 * 15;
         }
      }
   }

   void endRound() {
      this.message("§7Kelime: §b§l" + SHOWN[this.word]);
      this.pause = 60;
      this.left = 0;
   }

   void tickGame() {
      if (this.pause > 0) {
         if (--this.pause == 0) {
            this.nextRound();
         }
         return;
      }
      this.left--;
      if (this.left == ROUND - 20 * 30) {
         String w = SHOWN[this.word];
         this.message("§eİpucu: §f" + w.charAt(0) + " _".repeat(w.length() - 1) + " §7(" + w.length() + " harf)");
      }
      if (this.left <= 0) {
         this.endRound();
      }
   }

   List<String> extraSidebar() {
      return List.of("§fTur: §e" + (this.round + 1) + "/" + this.order.size(), "§fSüre: §a" + Math.max(0, this.left / 20) + " sn");
   }

   String actionBar(Player p) {
      if (p.getUniqueId().equals(this.builder)) {
         return "§b§lİnşa et: §f" + SHOWN[this.word];
      }
      return this.guessed.contains(p.getUniqueId()) ? "§a✔ Bildin!" : "§7Sohbete tahminini yaz!";
   }

   /** Bot kurucu: kelimeye göre basit şekiller çizer; bot tahminci: zamanla doğru tahmin eder. */
   void botTick(ArcadeBot b) {
      if (b.id.equals(this.builder) && this.pause == 0) {
         if (++b.timer % 6 == 0) {
            List<int[]> shape = this.shape(this.word);
            if (b.index < shape.size()) {
               int[] c = shape.get(b.index++);
               this.set(c[0], BASE_Y + 1 + c[1], c[2], Material.values()[c[3]]);
               b.entity.swingMainHand();
               b.face(this.at(c[0], BASE_Y + 1 + c[1], c[2]));
            }
         }
         return;
      }
      if (this.builder != null && !this.guessed.contains(b.id) && this.pause == 0) {
         int elapsed = ROUND - this.left;
         if (elapsed > 20 * 10 && this.rnd.nextInt(20 * (20 - b.skill * 5)) == 0) {
            boolean right = this.rnd.nextInt(10) < 3 + b.skill * 2 + elapsed / (20 * 15);
            String w = right ? SHOWN[this.word] : SHOWN[this.rnd.nextInt(SHOWN.length)];
            if (!right || !ArcadeMode.norm(w).equals(ArcadeMode.norm(WORDS[this.word]))) {
               this.message("§7[BOT] §f" + b.name + "§8: §7" + w);
            }
            this.guess(b.id, w);
         }
      }
   }

   List<int[]> shape(int w) {
      List<int[]> out = new ArrayList<>();
      switch (WORDS[w]) {
         case "ev" -> {
            for (int y = 0; y < 3; y++) {
               for (int x = -2; x <= 2; x++) {
                  out.add(new int[]{x, y, -2, Material.OAK_PLANKS.ordinal()});
                  out.add(new int[]{x, y, 2, Material.OAK_PLANKS.ordinal()});
                  out.add(new int[]{-2, y, x, Material.OAK_PLANKS.ordinal()});
                  out.add(new int[]{2, y, x, Material.OAK_PLANKS.ordinal()});
               }
            }
            for (int y = 3; y <= 5; y++) {
               int r = 5 - y;
               for (int x = -r; x <= r; x++) {
                  for (int z = -2; z <= 2; z++) {
                     out.add(new int[]{x, y, z, Material.RED_CONCRETE.ordinal()});
                  }
               }
            }
         }
         case "agac" -> {
            for (int y = 0; y < 4; y++) {
               out.add(new int[]{0, y, 0, Material.OAK_LOG.ordinal()});
            }
            for (int x = -2; x <= 2; x++) {
               for (int z = -2; z <= 2; z++) {
                  for (int y = 4; y <= 6; y++) {
                     if (Math.abs(x) + Math.abs(z) + (y - 4) <= 4) {
                        out.add(new int[]{x, y, z, Material.OAK_LEAVES.ordinal()});
                     }
                  }
               }
            }
         }
         case "kule", "roket" -> {
            for (int y = 0; y < 10; y++) {
               for (int[] d : new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}}) {
                  out.add(new int[]{d[0], y, d[1], (y < 8 ? Material.STONE_BRICKS : Material.RED_CONCRETE).ordinal()});
               }
            }
         }
         case "kalp" -> {
            int[][] px = {{-1, 4}, {1, 4}, {-2, 3}, {0, 3}, {2, 3}, {-2, 2}, {2, 2}, {-1, 1}, {1, 1}, {0, 0}, {-1, 3}, {1, 3}, {-1, 2}, {0, 2}, {1, 2}, {0, 1}};
            for (int[] p : px) {
               out.add(new int[]{p[0], p[1], 0, Material.RED_CONCRETE.ordinal()});
            }
         }
         case "kardan adam" -> {
            for (int y = 0; y < 3; y++) {
               out.add(new int[]{0, y, 0, Material.SNOW_BLOCK.ordinal()});
            }
            out.add(new int[]{0, 3, 0, Material.CARVED_PUMPKIN.ordinal()});
         }
         case "piramit" -> {
            for (int y = 0; y < 5; y++) {
               int r = 4 - y;
               for (int x = -r; x <= r; x++) {
                  for (int z = -r; z <= r; z++) {
                     out.add(new int[]{x, y, z, Material.SANDSTONE.ordinal()});
                  }
               }
            }
         }
         default -> {
            // genel: kelimenin uzunluğu kadar renkli sütun + taban
            for (int x = -3; x <= 3; x++) {
               out.add(new int[]{x, 0, 0, Material.BLUE_CONCRETE.ordinal()});
            }
            for (int y = 1; y < 4; y++) {
               out.add(new int[]{0, y, 0, Material.YELLOW_CONCRETE.ordinal()});
            }
         }
      }
      return out;
   }
}

// =====================================================================================================================
/** Mini Oyun Karması: her turda farklı bir mini görev. */
final class MixGame extends BotGame {
   static final String[] TASKS = {"Altın platforma çık!", "Karşıya ilk koş!", "En yükseğe çık!", "Koyun kırk!", "Halkada kal!", "Hedefi yumurtayla vur!"};
   int task = -1;
   int left;
   int roundNo;
   int pause = 40;
   final Map<UUID, Integer> roundScore = new HashMap<>();
   final List<Entity> temp = new ArrayList<>();
   final Set<UUID> doneThis = new HashSet<>();
   static final int ROUNDS = 6;
   int ringR;

   MixGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return 22;
   }

   int minY() {
      return BASE_Y - 8;
   }

   boolean scoreGame() {
      return true;
   }

   boolean quietDeaths() {
      return true;
   }

   void buildMap() {
      this.base();
   }

   void base() {
      this.box(-20, BASE_Y + 1, -20, 20, BASE_Y + 20, 20, Material.AIR);
      for (int x = -20; x <= 20; x++) {
         for (int z = -20; z <= 20; z++) {
            boolean edge = Math.abs(x) == 20 || Math.abs(z) == 20;
            this.set(x, BASE_Y, z, ((x + 20) / 5 + (z + 20) / 5 & 1) == 0 ? Material.LIME_CONCRETE : Material.YELLOW_CONCRETE);
            if (edge) {
               for (int y = 1; y <= 3; y++) {
                  this.set(x, BASE_Y + y, z, y == 1 ? Material.WHITE_CONCRETE : Material.BARRIER);
               }
            }
         }
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.ring(i, n, 6, BASE_Y + 1);
   }

   void clearTemp() {
      for (Entity e : this.temp) {
         e.remove();
      }
      this.temp.clear();
   }

   void nextTask() {
      this.clearTemp();
      this.base();
      this.doneThis.clear();
      this.roundNo++;
      if (this.roundNo > ROUNDS) {
         this.finish(this.bestTeam());
         return;
      }
      this.task = (this.task + 1 + this.rnd.nextInt(TASKS.length - 1)) % TASKS.length;
      this.left = 20 * 30;
      for (UUID id : this.actors()) {
         Player p = this.player(id);
         if (p != null) {
            p.getInventory().clear();
            p.setGameMode(GameMode.SURVIVAL);
         }
         this.give(id, 0, null);
      }
      List<UUID> acts = this.actors();
      for (int i = 0; i < acts.size(); i++) {
         this.tp(acts.get(i), this.ring(i, acts.size(), 6, BASE_Y + 1));
      }
      switch (this.task) {
         case 0 -> {
            int x = this.rnd.nextInt(30) - 15;
            int z = this.rnd.nextInt(30) - 15;
            this.box(x - 1, BASE_Y + 3, z - 1, x + 1, BASE_Y + 3, z + 1, Material.GOLD_BLOCK);
            for (int s = 0; s < 3; s++) {
               this.set(x + 2 + s, BASE_Y + s, z, Material.OAK_PLANKS);
            }
            this.goal = this.at(x + 0.5, BASE_Y + 4, z + 0.5);
         }
         case 1 -> {
            for (int i = 0; i < acts.size(); i++) {
               Location l = this.at(-18, BASE_Y + 1, -14 + 28.0 * i / Math.max(1, acts.size() - 1));
               l.setYaw(-90);
               this.tp(acts.get(i), l);
            }
            this.box(18, BASE_Y, -19, 19, BASE_Y, 19, Material.EMERALD_BLOCK);
            for (int i = 0; i < 25; i++) {
               int x = this.rnd.nextInt(30) - 14;
               int z = this.rnd.nextInt(38) - 19;
               this.set(x, BASE_Y + 1, z, Material.HAY_BLOCK);
            }
            this.goal = this.at(18.5, BASE_Y + 1, 0);
         }
         case 2 -> {
            for (UUID id : acts) {
               Player p = this.player(id);
               if (p != null) {
                  p.getInventory().setItem(0, new ItemStack(this.dyed(this.teamOf(id), "WOOL"), 32));
               }
            }
         }
         case 3 -> {
            for (int i = 0; i < Math.max(6, acts.size() * 3); i++) {
               Sheep s = this.world.spawn(this.at(this.rnd.nextInt(30) - 15, BASE_Y + 1, this.rnd.nextInt(30) - 15), Sheep.class, x -> x.setPersistent(false));
               this.temp.add(s);
            }
            for (UUID id : acts) {
               this.give(id, 0, new ItemStack(Material.SHEARS));
            }
         }
         case 4 -> {
            this.ringR = 9;
            this.drawRing();
            for (UUID id : acts) {
               this.give(id, 0, Kit.kbStick(1));
            }
         }
         case 5 -> {
            for (UUID id : acts) {
               Player p = this.player(id);
               if (p != null) {
                  p.getInventory().setItem(0, new ItemStack(Material.EGG, 16));
               }
               this.give(id, 0, new ItemStack(Material.EGG));
            }
            this.newTarget();
         }
         default -> {
         }
      }
      this.title("§d§l" + TASKS[this.task], "§7Tur " + this.roundNo + "/" + ROUNDS);
      this.sound(Sound.BLOCK_NOTE_BLOCK_PLING, 1.5F);
   }

   Location goal;
   Location target;

   void newTarget() {
      if (this.target != null) {
         this.target.getBlock().setType(Material.AIR, false);
      }
      this.target = this.at(this.rnd.nextInt(30) - 15, BASE_Y + 1 + this.rnd.nextInt(3), this.rnd.nextInt(30) - 15);
      this.target.getBlock().setType(Material.TARGET, false);
   }

   void drawRing() {
      for (int x = -19; x <= 19; x++) {
         for (int z = -19; z <= 19; z++) {
            double d = Math.sqrt(x * x + z * z);
            this.set(x, BASE_Y, z, d <= this.ringR ? Material.LIGHT_BLUE_CONCRETE : Material.RED_CONCRETE);
         }
      }
   }

   void win(UUID id, int pts, String why) {
      this.addScore(id, pts);
      this.roundScore.merge(id, pts, Integer::sum);
      Player p = this.player(id);
      if (p != null) {
         p.playSound(p.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 0.6F, 1.6F);
         p.sendActionBar(net.kyori.adventure.text.Component.text("§a+" + pts + " " + why));
      }
   }

   void tickGame() {
      if (this.pause > 0) {
         if (--this.pause == 0) {
            this.nextTask();
         }
         return;
      }
      this.left--;
      List<UUID> acts = this.actors();
      switch (this.task) {
         case 0, 1 -> {
            for (UUID id : acts) {
               Location l = this.loc(id);
               boolean ok = this.task == 0 ? l.getY() >= BASE_Y + 3.9 && l.distanceSquared(this.goal) < 4 : l.getX() - this.center.getX() >= 17.5;
               if (ok && this.doneThis.add(id)) {
                  int pts = Math.max(1, 4 - this.doneThis.size());
                  this.win(id, pts, this.doneThis.size() + ". oldun");
                  this.message("§d" + this.doneThis.size() + ". §r" + this.coloredId(id));
               }
            }
            if (this.doneThis.size() >= Math.min(3, acts.size())) {
               this.left = Math.min(this.left, 1);
            }
         }
         case 4 -> {
            if (this.left % 100 == 0 && this.ringR > 2) {
               this.ringR--;
               this.drawRing();
            }
            for (UUID id : acts) {
               Location l = this.loc(id);
               double d = Math.hypot(l.getX() - this.center.getX(), l.getZ() - this.center.getZ());
               if (d > this.ringR + 0.5 && this.liveTicks % 10 == 0) {
                  this.addScore(id, 0);
               } else if (d <= this.ringR + 0.5 && this.liveTicks % 20 == 0) {
                  this.addScore(id, 0);
                  this.roundScore.merge(id, 1, Integer::sum);
               }
            }
         }
         default -> {
         }
      }
      if (this.left <= 0) {
         this.endTask();
      }
   }

   void endTask() {
      List<UUID> acts = this.actors();
      if (this.task == 2) {
         UUID best = null;
         double by = -1;
         for (UUID id : acts) {
            double y = this.loc(id).getY();
            if (y > by) {
               by = y;
               best = id;
            }
         }
         if (best != null) {
            this.win(best, 3, "en yüksek");
            this.message("§d👑 " + this.coloredId(best) + " §7en yüksekteydi!");
         }
      } else if (this.task == 4) {
         UUID best = null;
         int bs = -1;
         for (UUID id : acts) {
            int s = this.roundScore.getOrDefault(id, 0);
            if (s > bs) {
               bs = s;
               best = id;
            }
         }
         if (best != null) {
            this.win(best, 3, "halkada en uzun");
         }
      } else if (this.task == 3 || this.task == 5) {
         UUID best = null;
         int bs = 0;
         for (UUID id : acts) {
            int s = this.roundScore.getOrDefault(id, 0);
            if (s > bs) {
               bs = s;
               best = id;
            }
         }
         if (best != null) {
            this.win(best, 2, "tur birincisi");
            this.message("§d👑 " + this.coloredId(best) + " §7turu kazandı!");
         }
      }
      if (this.target != null) {
         this.target.getBlock().setType(Material.AIR, false);
         this.target = null;
      }
      this.roundScore.clear();
      this.pause = 60;
   }

   boolean canPlace(Player p, Block b) {
      return this.task == 2 && this.pause == 0 && this.insideBuild(b);
   }

   void onInteractEntity(org.bukkit.event.player.PlayerInteractEntityEvent e) {
      if (this.task == 3 && e.getRightClicked() instanceof Sheep s && !s.isSheared()) {
         s.setSheared(true);
         this.win(e.getPlayer().getUniqueId(), 0, "kırktın");
         this.roundScore.merge(e.getPlayer().getUniqueId(), 1, Integer::sum);
         this.world.playSound(s.getLocation(), Sound.ENTITY_SHEEP_SHEAR, 1.0F, 1.0F);
      }
   }

   void onProjectileHit(org.bukkit.event.entity.ProjectileHitEvent e) {
      if (this.task == 5 && this.target != null && e.getHitBlock() != null && e.getHitBlock().getLocation().equals(this.target.getBlock().getLocation())) {
         UUID s = null;
         ArcadeBot b = this.arcade.botOf(e.getEntity());
         if (b != null) {
            s = b.id;
         } else if (e.getEntity().getShooter() instanceof Player p) {
            s = p.getUniqueId();
         }
         if (s != null) {
            this.roundScore.merge(s, 1, Integer::sum);
            this.win(s, 0, "isabet");
            this.newTarget();
         }
      }
   }

   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
      if (this.task != 4) {
         e.setCancelled(true);
      } else {
         LivingEntity v = this.entity(victim);
         LivingEntity a = this.entity(attacker);
         if (v != null && a != null && !this.isBot(attacker)) {
            this.later(1, () -> push(v, a.getLocation(), 0.6, 0.3));
         }
      }
   }

   boolean onDeath(UUID id, UUID killer) {
      this.respawn(id, this.ring(this.rnd.nextInt(8), 8, 6, BASE_Y + 1));
      return false;
   }

   List<String> extraSidebar() {
      return List.of("§fTur: §e" + Math.max(0, this.roundNo) + "/" + ROUNDS, "§fGörev: §d" + (this.task < 0 ? "-" : TASKS[this.task]));
   }

   void botTick(ArcadeBot b) {
      if (this.pause > 0) {
         b.stop();
         return;
      }
      Location l = b.loc();
      switch (this.task) {
         case 0 -> b.walk(l.distanceSquared(this.goal) > 30 ? this.goal.clone().add(3, -3, 0) : this.goal, b.speed());
         case 1 -> b.walk(this.at(19, BASE_Y + 1, l.getZ() - this.center.getZ()), b.speed() * 1.2);
         case 2 -> {
            // kendi altına blok koyarak yüksel
            if (b.onGround() && b.cooldown == 0) {
               b.jump();
               b.cooldown = 12 - b.skill * 2;
               this.later(5, () -> {
                  if (b.valid()) {
                     Block under = b.loc().getBlock();
                     if (under.getType() == Material.AIR && b.loc().getY() < BASE_Y + 18) {
                        under.setType(this.dyed(this.teamOf(b.id), "WOOL"), false);
                     }
                  }
               });
            }
         }
         case 3 -> {
            Sheep best = null;
            double bd = 1e9;
            for (Entity e : this.temp) {
               if (e instanceof Sheep s && !s.isSheared() && s.isValid()) {
                  double d = s.getLocation().distanceSquared(l);
                  if (d < bd) {
                     bd = d;
                     best = s;
                  }
               }
            }
            if (best != null) {
               b.walk(best.getLocation(), b.speed());
               if (bd < 5 && b.cooldown == 0) {
                  best.setSheared(true);
                  this.roundScore.merge(b.id, 1, Integer::sum);
                  b.entity.swingMainHand();
                  b.cooldown = 10;
               }
            }
         }
         case 4 -> {
            double d = Math.hypot(l.getX() - this.center.getX(), l.getZ() - this.center.getZ());
            UUID t = this.nearestEnemy(b.id, 3.2);
            if (t != null && b.attack(this.entity(t), 1.0, 3.2)) {
               push(this.entity(t), l, 0.55, 0.3);
            }
            b.walk(d > this.ringR - 1.5 ? this.at(0, BASE_Y + 1, 0) : t != null ? this.loc(t) : l, b.speed());
         }
         case 5 -> {
            if (this.target != null && b.cooldown == 0) {
               b.shoot(org.bukkit.entity.Egg.class, this.target.clone().add(0.5, 0.5, 0.5), 1.5, 0.7);
               b.cooldown = 15 - b.skill * 3;
            }
         }
         default -> {
         }
      }
   }

   void cleanup() {
      this.clearTemp();
   }
}
