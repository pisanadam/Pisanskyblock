package com.pisan.arcade;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Vector;

/**
 * Botlarla oynanabilen yeni Arcade oyunlarının tabanı. Oyuncu ve botlar "aktör" (UUID) olarak aynı şekilde işlenir.
 */
abstract class BotGame extends ArcadeGame {
   final Random rnd = new Random();
   final Map<UUID, Integer> score = new HashMap<>();

   BotGame(Arcade arcade, ArcadeMode mode, int slot) {
      super(arcade, mode, slot);
   }

   // ---------------------------------------------------------------- ayarlar

   /** Süre sınırı (sn); 0 = yok. */
   int limit() {
      return 0;
   }

   /** Gerçek hasar (can azalır) mı, yoksa yalnız itilme mi. */
   boolean pvpDamage() {
      return false;
   }

   boolean fallDamage() {
      return false;
   }

   /** Puanlı oyun: süre bitince en yüksek puan kazanır, sidebar puanları gösterir. */
   boolean scoreGame() {
      return false;
   }

   String scoreName() {
      return "Puan";
   }

   abstract Location spawn(int i, int n, UUID id);

   /** Aktöre başlangıç eşyaları. */
   void setup(UUID id) {
   }

   void start() {
   }

   abstract void tickGame();

   /** Ölüm: true dönerse aktör elenir. */
   boolean onDeath(UUID id, UUID killer) {
      return true;
   }

   List<String> extraSidebar() {
      return null;
   }

   // ---------------------------------------------------------------- aktör yardımcıları

   List<UUID> actors() {
      List<UUID> out = new ArrayList<>();
      for (UUID id : this.participants) {
         if (this.alive.contains(id) && this.entity(id) != null) {
            out.add(id);
         }
      }
      return out;
   }

   ArcadeBot bot(UUID id) {
      return this.bots.get(id);
   }

   Player player(UUID id) {
      return this.isBot(id) ? null : Bukkit.getPlayer(id);
   }

   Location loc(UUID id) {
      LivingEntity e = this.entity(id);
      return e == null ? null : e.getLocation();
   }

   int teamOf(UUID id) {
      return this.team.getOrDefault(id, -1);
   }

   void tp(UUID id, Location l) {
      ArcadeBot b = this.bot(id);
      if (b != null) {
         b.tp(l);
      } else {
         Player p = this.player(id);
         if (p != null) {
            if (p.isInsideVehicle()) {
               p.leaveVehicle();
            }
            p.setFallDistance(0.0F);
            p.setVelocity(new Vector());
            this.plugin.teleport(p, l);
         }
      }
   }

   /** Oyuncuya yuvaya eşya verir; bota (yuva 0) eline verir. */
   void give(UUID id, int slot, ItemStack item) {
      ArcadeBot b = this.bot(id);
      if (b != null) {
         if (slot == 0) {
            b.hold(item == null ? null : item.getType());
         }
         return;
      }
      Player p = this.player(id);
      if (p != null) {
         p.getInventory().setItem(slot, item);
      }
   }

   void armor(UUID id, int t) {
      ItemStack[] set = {new ItemStack(Material.LEATHER_BOOTS), new ItemStack(Material.LEATHER_LEGGINGS), new ItemStack(Material.LEATHER_CHESTPLATE), new ItemStack(Material.LEATHER_HELMET)};
      for (ItemStack it : set) {
         LeatherArmorMeta m = (LeatherArmorMeta)it.getItemMeta();
         m.setColor(COLORS[Math.floorMod(t, COLORS.length)]);
         m.setUnbreakable(true);
         it.setItemMeta(m);
      }
      ArcadeBot b = this.bot(id);
      if (b != null) {
         b.wear(EquipmentSlot.FEET, set[0]);
         b.wear(EquipmentSlot.LEGS, set[1]);
         b.wear(EquipmentSlot.CHEST, set[2]);
         b.wear(EquipmentSlot.HEAD, set[3]);
      } else {
         Player p = this.player(id);
         if (p != null) {
            p.getInventory().setArmorContents(set);
         }
      }
   }

   void heal(UUID id) {
      ArcadeBot b = this.bot(id);
      if (b != null) {
         b.heal();
      } else {
         Player p = this.player(id);
         if (p != null) {
            p.setHealth(p.getMaxHealth());
            p.setFireTicks(0);
         }
      }
   }

   void addScore(UUID id, int n) {
      this.score.merge(id, n, Integer::sum);
   }

   int scoreOf(UUID id) {
      return this.score.getOrDefault(id, 0);
   }

   int teamScore(int t) {
      int sum = 0;
      for (Map.Entry<UUID, Integer> e : this.score.entrySet()) {
         if (this.teamOf(e.getKey()) == t) {
            sum += e.getValue();
         }
      }
      return sum;
   }

   int bestTeam() {
      int best = -1;
      int bestScore = Integer.MIN_VALUE;
      boolean tie = false;
      for (int t = 0; t < this.teamCount; t++) {
         boolean any = false;
         for (UUID id : this.participants) {
            any |= this.teamOf(id) == t && (this.entity(id) != null || this.score.containsKey(id));
         }
         if (!any) {
            continue;
         }
         int s = this.teamScore(t);
         if (s > bestScore) {
            bestScore = s;
            best = t;
            tie = false;
         } else if (s == bestScore) {
            tie = true;
         }
      }
      return tie ? -1 : best;
   }

   UUID nearestEnemy(UUID self, double maxDist) {
      Location l = this.loc(self);
      if (l == null) {
         return null;
      }
      UUID best = null;
      double bd = maxDist * maxDist;
      for (UUID id : this.actors()) {
         if (id.equals(self) || this.mode.teamSize > 1 && this.teamOf(id) == this.teamOf(self)) {
            continue;
         }
         Location o = this.loc(id);
         double d = o.distanceSquared(l);
         if (d < bd) {
            bd = d;
            best = id;
         }
      }
      return best;
   }

   UUID randomActor(UUID except) {
      List<UUID> list = this.actors();
      list.remove(except);
      return list.isEmpty() ? null : list.get(this.rnd.nextInt(list.size()));
   }

   void later(int ticks, Runnable r) {
      Bukkit.getScheduler().runTaskLater(this.plugin, () -> {
         if (this.state == State.LIVE) {
            r.run();
         }
      }, ticks);
   }

   Location ring(int i, int n, double r, double y) {
      double a = Math.PI * 2 * i / Math.max(1, n);
      Location l = this.at(Math.cos(a) * r, y, Math.sin(a) * r);
      l.setYaw((float)Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a))) + 180.0F);
      return faceCenter(l);
   }

   Location faceCenter(Location l) {
      double dx = this.center.getX() - l.getX();
      double dz = this.center.getZ() - l.getZ();
      l.setYaw((float)Math.toDegrees(Math.atan2(-dx, dz)));
      return l;
   }

   void disc(int y, int r, Material m) {
      for (int x = -r; x <= r; x++) {
         for (int z = -r; z <= r; z++) {
            if (x * x + z * z <= r * r + r) {
               this.set(x, y, z, m);
            }
         }
      }
   }

   void box(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
      for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++) {
         for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++) {
            for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++) {
               this.set(x, y, z, m);
            }
         }
      }
   }

   static ItemStack named(Material m, String name, String... lore) {
      return Menus.item(m, name, lore);
   }

   // ---------------------------------------------------------------- akış

   @Override
   void begin() {
      List<UUID> ids = new ArrayList<>(this.participants);
      for (int i = 0; i < ids.size(); i++) {
         UUID id = ids.get(i);
         Location s = this.spawn(i, ids.size(), id);
         this.tp(id, s);
         ArcadeBot b = this.bot(id);
         if (b != null) {
            b.color(TEAM_CODES[this.teamOf(id) % TEAM_CODES.length]);
            b.heal();
         }
         this.setup(id);
      }
      this.start();
   }

   @Override
   void live() {
      if (this.limit() > 0 && this.liveTicks >= this.limit() * 20L) {
         this.timeUp();
         return;
      }
      for (ArcadeBot b : new ArrayList<>(this.bots.values())) {
         b.tickTimers();
         if (this.alive.contains(b.id) && b.valid() && b.loc().getY() < this.minY()) {
            this.botKill(b, DamageCause.VOID);
         }
      }
      if (this.state == State.LIVE) {
         this.tickGame();
      }
   }

   void timeUp() {
      this.finish(this.bestTeam());
   }

   @Override
   boolean died(Player p, Player killer) {
      return this.onDeath(p.getUniqueId(), this.lastKiller);
   }

   @Override
   void botKill(ArcadeBot b, DamageCause cause) {
      if (this.state != State.LIVE || !this.alive.contains(b.id)) {
         return;
      }
      UUID killer = this.recentAttackerId(b.id);
      this.lastKiller = killer;
      this.lastHit.remove(b.id);
      this.lastHitAt.remove(b.id);
      if (killer != null) {
         this.kills.merge(killer, 1, Integer::sum);
         if (!this.isBot(killer)) {
            this.arcade.stats.add(killer, "kills", 1);
            this.arcade.stats.add(killer, "xp", 10);
            Player kp = Bukkit.getPlayer(killer);
            if (kp != null) {
               kp.playSound(kp.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1.0F, 1.6F);
            }
         }
      }
      b.heal();
      b.entity.setFallDistance(0.0F);
      boolean out = this.onDeath(b.id, killer);
      if (!this.quietDeaths()) {
         String how = killer == null ? (cause == DamageCause.VOID ? " §7düştü." : " §7öldü.") : (cause == DamageCause.VOID ? "§7, " + this.coloredId(killer) + " §7tarafından düşürüldü." : "§7, " + this.coloredId(killer) + " §7tarafından öldürüldü.");
         this.message(this.coloredId(b.id) + how);
      }
      if (out) {
         this.out(b.id);
      }
   }

   /** Aktörü eler (oyuncu izleyici olur, bot kaybolur). */
   void out(UUID id) {
      if (!this.alive.contains(id)) {
         return;
      }
      ArcadeBot b = this.bot(id);
      if (b != null) {
         this.alive.remove(id);
         b.despawn();
         this.checkWin();
      } else {
         Player p = this.player(id);
         if (p != null) {
            this.eliminate(p);
         } else {
            this.alive.remove(id);
            this.checkWin();
         }
      }
   }

   @Override
   void onDamage(EntityDamageEvent e, Player victim, Player attacker) {
      UUID by = this.hitter(e);
      if (by != null && !by.equals(victim.getUniqueId())) {
         this.onHit(victim.getUniqueId(), by, e);
      }
      if (!e.isCancelled()) {
         this.filterDamage(e);
      }
   }

   @Override
   void botDamage(EntityDamageEvent e, ArcadeBot b, UUID attacker) {
      if (attacker != null) {
         this.onHit(b.id, attacker, e);
      }
      if (!e.isCancelled()) {
         this.filterDamage(e);
      }
   }

   /** Bir aktör diğerine vurdu (yakın dövüş ya da mermi). */
   void onHit(UUID victim, UUID attacker, EntityDamageEvent e) {
   }

   UUID hitter(EntityDamageEvent e) {
      if (!(e instanceof org.bukkit.event.entity.EntityDamageByEntityEvent)) {
         return null;
      }
      org.bukkit.entity.Entity d = ((org.bukkit.event.entity.EntityDamageByEntityEvent)e).getDamager();
      ArcadeBot b = this.arcade.botOf(d);
      if (b != null) {
         return b.game == this ? b.id : null;
      }
      Player p = this.attacker(d);
      return p == null ? null : p.getUniqueId();
   }

   /** Hedefi kaynaktan uzağa iter. */
   static void push(LivingEntity t, Location from, double h, double v) {
      Vector d = t.getLocation().toVector().subtract(from.toVector());
      d.setY(0);
      if (d.lengthSquared() < 0.001) {
         d = new Vector(1, 0, 0);
      }
      d.normalize().multiply(h);
      d.setY(v);
      t.setVelocity(d);
   }

   void filterDamage(EntityDamageEvent e) {
      if (e.getCause() == DamageCause.VOID) {
         return;
      }
      if (e.getCause() == DamageCause.FALL && !this.fallDamage() || !this.pvpDamage() && e.getCause() != DamageCause.FALL) {
         e.setDamage(0.0);
      }
   }

   @Override
   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§8" + this.mode.title);
      out.add("§0");
      if (this.limit() > 0) {
         out.add("§fSüre: §a" + time(this.limit() - this.liveTicks / 20L));
      }
      List<String> extra = this.extraSidebar();
      if (extra != null) {
         out.addAll(extra);
      }
      if (this.scoreGame()) {
         out.add("§1");
         if (this.mode.teamSize > 1) {
            for (int t = 0; t < this.teamCount; t++) {
               out.add(this.teamName(t) + "§7: §f" + this.teamScore(t));
            }
         } else {
            List<UUID> ids = new ArrayList<>(this.participants);
            ids.sort(Comparator.comparingInt((UUID id) -> -this.scoreOf(id)));
            for (int i = 0; i < Math.min(8, ids.size()); i++) {
               out.add("§e" + (i + 1) + ". " + this.coloredId(ids.get(i)) + "§7: §f" + this.scoreOf(ids.get(i)));
            }
         }
      } else {
         out.add("§fKalan: §a" + this.alive.size());
      }
      return out;
   }

   /** Oyuncunun izleyiciye dönmesini engelle (yeniden doğma). */
   void respawn(UUID id, Location l) {
      Runnable r = () -> {
         this.heal(id);
         this.tp(id, l);
         Player p = this.player(id);
         if (p != null) {
            p.setGameMode(GameMode.SURVIVAL);
         }
      };
      if (this.isBot(id)) {
         r.run();
      } else {
         Bukkit.getScheduler().runTask(this.plugin, () -> {
            if (this.state == State.LIVE && this.alive.contains(id)) {
               r.run();
            }
         });
      }
   }

   /** Bizim yaptığımız indirme: iniş olayını iptal etme. */
   void eject(org.bukkit.entity.Entity vehicle) {
      this.ejecting = true;
      try {
         vehicle.eject();
      } finally {
         this.ejecting = false;
      }
   }

   static <T> T pick(Random r, List<T> list) {
      return list.get(r.nextInt(list.size()));
   }

   static void shuffle(List<?> l) {
      Collections.shuffle(l);
   }
}
