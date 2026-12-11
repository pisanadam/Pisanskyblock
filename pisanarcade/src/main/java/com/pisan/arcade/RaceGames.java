package com.pisan.arcade;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.AbstractHorse;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Horse;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;

/** Yarış tabanı: kontrol noktaları, tur, sıralama, düşünce son noktaya dönüş. */
abstract class RaceGame extends BotGame {
   final List<Location> cps = new ArrayList<>();
   final Map<UUID, Integer> next = new HashMap<>();
   final Map<UUID, Long> doneAt = new HashMap<>();
   final List<UUID> finished = new ArrayList<>();
   double cpRadius = 6;
   int laps = 1;
   long firstFinish = -1;
   String mapName = "";

   RaceGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   boolean loop() {
      return true;
   }

   int total() {
      return this.loop() ? this.laps * this.cps.size() : this.cps.size();
   }

   Location cpAt(int abs) {
      return this.cps.get(Math.floorMod(abs, this.cps.size()));
   }

   int lap(UUID id) {
      return Math.min(this.laps, this.next.getOrDefault(id, 0) / Math.max(1, this.cps.size()) + 1);
   }

   boolean quietDeaths() {
      return true;
   }

   int limit() {
      return 420;
   }

   /** Başlangıç (geri sayım bitince) kilidi: ilk 3 sn yerinde say. */
   boolean frozen() {
      return this.liveTicks < 60;
   }

   final List<long[]> tickets = new ArrayList<>();
   /** Pist eğrisi (merkeze göre dx, dz); botlar bunu izler. Parkur gibi eğrisiz yarışlarda null. */
   List<double[]> path;
   final Map<UUID, Integer> pathIdx = new HashMap<>();
   final Map<UUID, Location> stuckPos = new HashMap<>();
   final Map<UUID, Integer> stuckCnt = new HashMap<>();

   /** Botun pist üzerindeki en yakın noktasından `look` örnek ilerisi (dünya koordinatı). */
   Location follow(UUID id, Location l, int look, double lane) {
      if (this.path == null || this.path.isEmpty() || l == null) {
         return this.aim(id, 10);
      }
      int n = this.path.size();
      int pi = this.pathIdx.getOrDefault(id, -1);
      double best = 1e18;
      int bi = Math.max(0, pi);
      double cx = this.center.getX();
      double cz = this.center.getZ();
      if (pi >= 0) {
         for (int k = -6; k <= 45; k++) {
            int i = Math.floorMod(pi + k, n);
            double[] p = this.path.get(i);
            double d = (p[0] + cx - l.getX()) * (p[0] + cx - l.getX()) + (p[1] + cz - l.getZ()) * (p[1] + cz - l.getZ());
            if (d < best) {
               best = d;
               bi = i;
            }
         }
      }
      if (best > 400) {
         for (int i = 0; i < n; i++) {
            double[] p = this.path.get(i);
            double d = (p[0] + cx - l.getX()) * (p[0] + cx - l.getX()) + (p[1] + cz - l.getZ()) * (p[1] + cz - l.getZ());
            if (d < best) {
               best = d;
               bi = i;
            }
         }
      }
      this.pathIdx.put(id, bi);
      double[] a = this.path.get((bi + look) % n);
      double[] b = this.path.get((bi + look + 2) % n);
      double tx = b[0] - a[0];
      double tz = b[1] - a[1];
      double tl = Math.max(1e-6, Math.hypot(tx, tz));
      return new Location(this.world, a[0] + 0.5 - tz / tl * lane + cx, l.getY(), a[1] + 0.5 + tx / tl * lane + cz);
   }

   /** Önümüzdeki virajın keskinliği (derece). */
   double bendAhead(UUID id) {
      if (this.path == null || this.path.isEmpty()) {
         return 0;
      }
      int n = this.path.size();
      int bi = this.pathIdx.getOrDefault(id, 0);
      double[] p0 = this.path.get(bi);
      double[] mid = this.path.get((bi + 6) % n);
      double[] far = this.path.get((bi + 22) % n);
      double a1 = Math.atan2(mid[1] - p0[1], mid[0] - p0[0]);
      double a2 = Math.atan2(far[1] - mid[1], far[0] - mid[0]);
      double d = a2 - a1;
      while (d > Math.PI) {
         d -= Math.PI * 2;
      }
      while (d < -Math.PI) {
         d += Math.PI * 2;
      }
      return Math.abs(Math.toDegrees(d));
   }

   /** Takılan botu son kontrol noktasına geri koy (3 sn'de 1 bloktan az ilerlediyse). */
   void unstickBots() {
      if (this.frozen() || this.liveTicks % 20 != 0) {
         return;
      }
      for (UUID id : this.actors()) {
         if (!this.isBot(id) || this.finished.contains(id)) {
            continue;
         }
         Location l = this.loc(id);
         Location o = this.stuckPos.put(id, l);
         if (l == null || o == null || o.getWorld() != l.getWorld()) {
            continue;
         }
         if (o.distanceSquared(l) < 1.0) {
            int c = this.stuckCnt.merge(id, 1, Integer::sum);
            if (c >= 3) {
               this.stuckCnt.remove(id);
               this.pathIdx.remove(id);
               this.reset(id);
            }
         } else {
            this.stuckCnt.remove(id);
         }
      }
   }

   /** Pist boyunca chunk'ları yüklü/tikli tut: oyuncudan uzaktaki botlar da hareket etsin. */
   void holdChunks() {
      if (!this.tickets.isEmpty()) {
         return;
      }
      int r = this.radius() + 16;
      int cx0 = (this.center.getBlockX() - r) >> 4;
      int cx1 = (this.center.getBlockX() + r) >> 4;
      int cz0 = (this.center.getBlockZ() - r) >> 4;
      int cz1 = (this.center.getBlockZ() + r) >> 4;
      for (int x = cx0; x <= cx1; x++) {
         for (int z = cz0; z <= cz1; z++) {
            this.world.addPluginChunkTicket(x, z, this.plugin);
            this.tickets.add(new long[]{x, z});
         }
      }
   }

   void releaseChunks() {
      for (long[] t : this.tickets) {
         this.world.removePluginChunkTicket((int)t[0], (int)t[1], this.plugin);
      }
      this.tickets.clear();
   }

   void start() {
      this.holdChunks();
      for (int i = 3; i >= 1; i--) {
         int n = i;
         this.later((3 - i) * 20 + 1, () -> {
            this.title("§e§l" + n, "§7Hazır ol!");
            this.sound(Sound.BLOCK_NOTE_BLOCK_PLING, 1.0F);
         });
      }
      this.later(60, () -> {
         this.title("§a§lBAŞLA!", this.mapName);
         this.sound(Sound.BLOCK_NOTE_BLOCK_PLING, 2.0F);
      });
   }

   void onCheckpoint(UUID id, int abs) {
   }

   void tickGame() {
      for (UUID id : this.actors()) {
         if (this.finished.contains(id)) {
            continue;
         }
         int n = this.next.getOrDefault(id, 0);
         Location l = this.loc(id);
         Location c = this.cpAt(n);
         if (Math.hypot(l.getX() - c.getX(), l.getZ() - c.getZ()) < this.cpRadius && Math.abs(l.getY() - c.getY()) < 8) {
            n++;
            this.next.put(id, n);
            this.onCheckpoint(id, n);
            Player p = this.player(id);
            if (n >= this.total()) {
               this.done(id);
            } else if (p != null) {
               boolean newLap = this.loop() && n % this.cps.size() == 0;
               p.playSound(p.getLocation(), newLap ? Sound.UI_TOAST_IN : Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.6F, 1.6F);
               if (newLap) {
                  p.sendTitle("", "§e" + this.lap(id) + ". tur §7/ " + this.laps, 0, 30, 5);
               }
            }
         }
      }
      this.raceTick();
      this.unstickBots();
      if (this.firstFinish >= 0 && this.liveTicks - this.firstFinish > 20 * 30) {
         this.endRace();
      }
   }

   void raceTick() {
   }

   void done(UUID id) {
      this.finished.add(id);
      this.doneAt.put(id, this.liveTicks);
      int place = this.finished.size();
      this.addScore(id, 100 - place);
      this.message("§6§l🏁 " + place + ". §r" + this.coloredId(id) + " §7bitirdi! §8(" + time(this.liveTicks / 20) + ")");
      Player p = this.player(id);
      if (p != null) {
         p.sendTitle("§6§l" + place + ". OLDUN!", "§7Süre: " + time(this.liveTicks / 20), 5, 60, 10);
         p.playSound(p.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0F, 1.0F);
      }
      this.firework(this.loc(id), this.teamOf(id));
      this.afterDone(id);
      if (place == 1) {
         this.firstFinish = this.liveTicks;
         this.message("§7Diğer yarışçıların bitirmek için §f30 sn§7'si var.");
      }
      boolean all = true;
      for (UUID a : this.actors()) {
         all &= this.finished.contains(a);
      }
      if (all) {
         this.endRace();
      }
   }

   /** Bitiren aktör: varsayılan olarak aracından iner, olduğu yerde bekler. */
   void afterDone(UUID id) {
      LivingEntity e = this.entity(id);
      if (e != null) {
         Entity v = e.getVehicle();
         if (v != null) {
            this.eject(v);
            if (!(v instanceof Player)) {
               v.remove();
            }
         }
      }
   }

   void endRace() {
      if (this.state != State.LIVE) {
         return;
      }
      this.finish(this.finished.isEmpty() ? this.bestByProgress() : this.teamOf(this.finished.get(0)));
   }

   void timeUp() {
      this.endRace();
   }

   int bestByProgress() {
      List<UUID> r = this.ranking();
      return r.isEmpty() ? -1 : this.teamOf(r.get(0));
   }

   @Override
   void checkWin() {
      if (this.state == State.LIVE && this.actors().isEmpty()) {
         this.endRace();
      }
   }

   double progress(UUID id) {
      if (this.finished.contains(id)) {
         return 1e9 - this.finished.indexOf(id);
      }
      int n = this.next.getOrDefault(id, 0);
      Location l = this.loc(id);
      Location cp = this.cpAt(n);
      double d = l == null || l.getWorld() != cp.getWorld() ? 999 : l.distance(cp);
      return n * 1000.0 - d;
   }

   List<UUID> ranking() {
      List<UUID> ids = new ArrayList<>(this.participants);
      ids.removeIf(id -> !this.finished.contains(id) && this.entity(id) == null);
      ids.sort(Comparator.comparingDouble((UUID id) -> -this.progress(id)));
      return ids;
   }

   Location respawnPoint(UUID id) {
      int n = this.next.getOrDefault(id, 0);
      if (n == 0) {
         return this.spawn(this.participantsIndex(id), this.participants.size(), id);
      }
      Location c = this.cpAt(n - 1).clone();
      Location to = this.cpAt(n);
      c.setDirection(to.toVector().subtract(c.toVector()));
      c.setPitch(0);
      return c;
   }

   int participantsIndex(UUID id) {
      int i = 0;
      for (UUID p : this.participants) {
         if (p.equals(id)) {
            return i;
         }
         i++;
      }
      return 0;
   }

   /** Aktörü son kontrol noktasına geri koy (araç gerekiyorsa yeniden bindir). */
   void reset(UUID id) {
      LivingEntity e = this.entity(id);
      if (e != null && e.getVehicle() != null) {
         Entity v = e.getVehicle();
         this.eject(v);
         if (!(v instanceof Player)) {
            v.remove();
         }
      }
      Location at = this.respawnPoint(id);
      this.tp(id, at);
      this.heal(id);
      this.later(1, () -> this.mount(id, at));
   }

   /** Araçlı yarışlar burada aracı verir. */
   void mount(UUID id, Location at) {
   }

   boolean onDeath(UUID id, UUID killer) {
      if (this.isBot(id)) {
         this.reset(id);
      } else {
         this.later(1, () -> this.reset(id));
      }
      return false;
   }

   @Override
   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§8" + this.mapName);
      out.add("§0");
      out.add("§fSüre: §a" + time(this.liveTicks / 20));
      if (this.loop() && this.laps > 1) {
         out.add("§fTur: §e" + this.laps);
      }
      out.add("§1");
      List<UUID> r = this.ranking();
      for (int i = 0; i < Math.min(9, r.size()); i++) {
         UUID id = r.get(i);
         String s = this.finished.contains(id) ? " §6🏁" : this.loop() && this.laps > 1 ? " §7" + this.lap(id) + "/" + this.laps : " §7" + Math.min(100, this.next.getOrDefault(id, 0) * 100 / Math.max(1, this.total())) + "%";
         out.add("§e" + (i + 1) + ". " + this.coloredId(id) + s);
      }
      return out;
   }

   String actionBar(Player p) {
      UUID id = p.getUniqueId();
      if (this.finished.contains(id)) {
         return "§6Bitirdin! §7Sıra: §f" + (this.finished.indexOf(id) + 1);
      }
      List<UUID> r = this.ranking();
      return "§eSıra: §f" + (r.indexOf(id) + 1) + "§7/" + r.size() + (this.loop() && this.laps > 1 ? " §8• §eTur: §f" + this.lap(id) + "§7/" + this.laps : "") + " §8• §7Kontrol: §f" + this.next.getOrDefault(id, 0) + "§7/" + this.total();
   }

   // ---------------------------------------------------------------- pist yardımcıları

   /** Catmull-Rom ile kapalı (ya da açık) eğri; adım ~1 blok. Noktalar merkeze göre (dx, dz). */
   List<double[]> spline(double[][] pts, boolean closed) {
      List<double[]> out = new ArrayList<>();
      int n = pts.length;
      int segs = closed ? n : n - 1;
      for (int i = 0; i < segs; i++) {
         double[] p0 = pts[closed ? Math.floorMod(i - 1, n) : Math.max(0, i - 1)];
         double[] p1 = pts[i % n];
         double[] p2 = pts[(i + 1) % n];
         double[] p3 = pts[closed ? (i + 2) % n : Math.min(n - 1, i + 2)];
         double len = Math.hypot(p2[0] - p1[0], p2[1] - p1[1]);
         int steps = Math.max(2, (int)Math.ceil(len));
         for (int s = 0; s < steps; s++) {
            double t = (double)s / steps;
            double t2 = t * t;
            double t3 = t2 * t;
            double x = 0.5 * (2 * p1[0] + (-p0[0] + p2[0]) * t + (2 * p0[0] - 5 * p1[0] + 4 * p2[0] - p3[0]) * t2 + (-p0[0] + 3 * p1[0] - 3 * p2[0] + p3[0]) * t3);
            double z = 0.5 * (2 * p1[1] + (-p0[1] + p2[1]) * t + (2 * p0[1] - 5 * p1[1] + 4 * p2[1] - p3[1]) * t2 + (-p0[1] + 3 * p1[1] - 3 * p2[1] + p3[1]) * t3);
            out.add(new double[]{x, z});
         }
      }
      if (!closed) {
         out.add(pts[n - 1]);
      }
      return out;
   }

   /** Pisti döşer: yüzey, kenar duvarı; her `every` örnekte kontrol noktası ekler. */
   void pave(List<double[]> path, int half, int y, Material surface, Material stripe, Material wall, int wallH, int every) {
      Set<Long> paved = new HashSet<>();
      for (double[] p : path) {
         int cx = (int)Math.floor(p[0]);
         int cz = (int)Math.floor(p[1]);
         for (int dx = -half; dx <= half; dx++) {
            for (int dz = -half; dz <= half; dz++) {
               if (dx * dx + dz * dz <= half * half + half) {
                  paved.add(((long)(cx + dx) << 32) | ((cz + dz) & 0xffffffffL));
               }
            }
         }
      }
      for (long k : paved) {
         int x = (int)(k >> 32);
         int z = (int)k;
         this.set(x, y, z, surface);
         this.set(x, y - 1, z, Material.STONE);
         for (int h = 1; h <= 4; h++) {
            this.set(x, y + h, z, Material.AIR);
         }
      }
      if (stripe != null) {
         for (int i = 0; i < path.size(); i += 3) {
            double[] p = path.get(i);
            this.set((int)Math.floor(p[0]), y, (int)Math.floor(p[1]), stripe);
         }
      }
      for (long k : paved) {
         int x = (int)(k >> 32);
         int z = (int)k;
         for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            long nk = ((long)(x + d[0]) << 32) | ((z + d[1]) & 0xffffffffL);
            if (!paved.contains(nk)) {
               this.set(x + d[0], y, z + d[1], wall);
               for (int h = 1; h <= wallH; h++) {
                  this.set(x + d[0], y + h, z + d[1], h == 1 ? wall : Material.BARRIER);
               }
            }
         }
      }
      this.cps.clear();
      for (int i = every; i < path.size(); i += every) {
         double[] p = path.get(i);
         this.cps.add(this.at(p[0] + 0.5, y + 1, p[1] + 0.5));
      }
      double[] s = path.get(0);
      this.cps.add(this.at(s[0] + 0.5, y + 1, s[1] + 0.5));
   }

   /** Başlangıç çizgisi: yolun ilk noktasında, yön ikinci noktaya. */
   Location grid(List<double[]> path, int i, int n, int half, int y) {
      double[] a = path.get(0);
      double[] b = path.get(Math.min(path.size() - 1, 4));
      double dx = b[0] - a[0];
      double dz = b[1] - a[1];
      double len = Math.hypot(dx, dz);
      dx /= len;
      dz /= len;
      int row = i / 4;
      int col = i % 4;
      double side = (col - 1.5) * Math.max(1.5, half * 0.45);
      double back = 3 + row * 4;
      Location l = this.at(a[0] + 0.5 - dx * back + -dz * side, y + 1, a[1] + 0.5 - dz * back + dx * side);
      l.setDirection(new Vector(dx, 0, dz));
      return l;
   }

   /** Kontrol noktası işaretleri (takı kemerleri). */
   void arches(int y, int half, Material m) {
      for (int i = 0; i < this.cps.size(); i++) {
         Location c = this.cps.get(i);
         Location n = this.cps.get((i + 1) % this.cps.size());
         Vector d = n.toVector().subtract(c.toVector()).setY(0);
         if (d.lengthSquared() < 0.01) {
            continue;
         }
         d.normalize();
         Vector side = new Vector(-d.getZ(), 0, d.getX());
         for (int s = -1; s <= 1; s += 2) {
            Location post = c.clone().add(side.clone().multiply(s * (half + 1)));
            for (int h = 0; h < 4; h++) {
               Block b = post.clone().add(0, h, 0).getBlock();
               if (b.getType() == Material.AIR || b.getType() == Material.BARRIER) {
                  b.setType(i == this.cps.size() - 1 ? Material.GOLD_BLOCK : m, false);
               }
            }
         }
      }
   }

   /** Bot: yoldaki bir sonraki noktaya bakan hedef. */
   Location aim(UUID id, double look) {
      int n = this.next.getOrDefault(id, 0);
      Location c = this.cpAt(n);
      Location l = this.loc(id);
      if (l != null && l.distance(c) < look && n + 1 < this.total()) {
         Location c2 = this.cpAt(n + 1);
         double f = 1 - l.distance(c) / look;
         return c.clone().add(c2.clone().subtract(c).multiply(f * 0.6));
      }
      return c;
   }
}

// =====================================================================================================================
/** Parkur Yarışı: zıplamalı parkur, kontrol noktaları. */
final class ParkourGame extends RaceGame {
   final List<Location> pads = new ArrayList<>();
   static final Material[] BLOCKS = {Material.LIME_CONCRETE, Material.LIGHT_BLUE_CONCRETE, Material.YELLOW_CONCRETE, Material.PINK_CONCRETE, Material.ORANGE_CONCRETE};

   ParkourGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
      this.cpRadius = 1.6;
      this.mapName = "Gökyüzü Parkuru";
   }

   boolean loop() {
      return false;
   }

   int radius() {
      return 130;
   }

   int minY() {
      return BASE_Y - 12;
   }

   int limit() {
      return 360;
   }

   Location spectateSpot() {
      Location l = this.at(0, BASE_Y + 30, 40);
      l.setPitch(50);
      return l;
   }

   void buildMap() {
      // başlangıç platformu
      this.box(-6, BASE_Y, -4, 6, BASE_Y, 4, Material.QUARTZ_BLOCK);
      double x = 0;
      double y = BASE_Y;
      double z = 4;
      double dir = 0;
      int jumps = 70;
      for (int i = 0; i < jumps; i++) {
         int dy = this.rnd.nextInt(5) == 0 ? -1 : this.rnd.nextInt(3) == 0 ? 1 : 0;
         double dist = dy == 1 ? 2.6 + this.rnd.nextDouble() * 0.6 : 2.8 + this.rnd.nextDouble() * 1.1;
         double nx = x;
         double nz = z;
         for (int tries = 0; tries < 12; tries++) {
            double d = dir + (this.rnd.nextDouble() - 0.5) * 0.9 + (tries == 0 ? 0 : (tries % 2 == 0 ? 1 : -1) * 0.35 * tries);
            if (Math.hypot(x, z) > 80) {
               // merkeze doğru kıvrıl: parkur arena sınırında kalsın
               double toC = Math.atan2(-x, -z);
               double diff = toC - d;
               while (diff > Math.PI) {
                  diff -= Math.PI * 2;
               }
               while (diff < -Math.PI) {
                  diff += Math.PI * 2;
               }
               d += Math.max(-0.45, Math.min(0.45, diff));
            }
            nx = x + Math.sin(d) * dist;
            nz = z + Math.cos(d) * dist;
            boolean clash = Math.abs(nx) < 7.5 && nz > -5.5 && nz < 5.5;
            for (int k = 0; k < this.pads.size() - 1 && !clash; k++) {
               Location o = this.pads.get(k);
               double ox = o.getX() - this.center.getX();
               double oz = o.getZ() - this.center.getZ();
               clash = Math.hypot(ox - nx, oz - nz) < 3.5 && Math.abs(o.getY() - 1 - (y + dy)) < 4;
            }
            if (!clash || tries == 11) {
               dir = d;
               break;
            }
         }
         x = nx;
         z = nz;
         y += dy;
         int bx = (int)Math.floor(x);
         int bz = (int)Math.floor(z);
         int by = (int)y;
         boolean cp = i % 10 == 9;
         int size = cp ? 1 : this.rnd.nextInt(4) == 0 ? 1 : 0;
         for (int dx = -size; dx <= size; dx++) {
            for (int dz = -size; dz <= size; dz++) {
               this.set(bx + dx, by, bz + dz, cp ? Material.GOLD_BLOCK : BLOCKS[(i / 10) % BLOCKS.length]);
            }
         }
         if (cp) {
            this.set(bx, by + 1, bz, Material.LIGHT_WEIGHTED_PRESSURE_PLATE);
         }
         Location pad = this.at(bx + 0.5, by + 1, bz + 0.5);
         this.pads.add(pad);
         if (cp) {
            this.cps.add(pad);
         }
      }
      Location last = this.pads.get(this.pads.size() - 1);
      int lx = last.getBlockX() - this.center.getBlockX();
      int lz = last.getBlockZ() - this.center.getBlockZ();
      this.box(lx - 3, last.getBlockY() - 1, lz + 2, lx + 3, last.getBlockY() - 1, lz + 8, Material.EMERALD_BLOCK);
      Location fin = this.at(lx + 0.5, last.getBlockY(), lz + 5.5);
      this.pads.add(fin);
      this.cps.add(fin);
      // bitiş yolu bağlantısı
      this.set(lx, last.getBlockY() - 1, lz + 1, Material.EMERALD_BLOCK);
   }

   Location spawn(int i, int n, UUID id) {
      Location l = this.at(-4.5 + 9.0 * i / Math.max(1, n - 1), BASE_Y + 1, -2);
      l.setYaw(0);
      return l;
   }

   void setup(UUID id) {
      Player p = this.player(id);
      if (p != null) {
         p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 20 * 600, 0, false, false));
         p.getInventory().setItem(8, named(Material.RED_DYE, "§c§lSON NOKTAYA DÖN §7[Sağ tık]"));
      }
   }

   void onInteract(org.bukkit.event.player.PlayerInteractEvent e) {
      if (e.getItem() != null && e.getItem().getType() == Material.RED_DYE) {
         this.reset(e.getPlayer().getUniqueId());
      }
   }

   void raceTick() {
      if (this.frozen()) {
         for (UUID id : this.actors()) {
            Location l = this.loc(id);
            if (l.getZ() - this.center.getZ() > 3) {
               this.tp(id, this.spawn(this.participantsIndex(id), this.participants.size(), id));
            }
         }
      }
   }

   void botTick(ArcadeBot b) {
      if (this.frozen() || this.finished.contains(b.id)) {
         b.stop();
         return;
      }
      Location l = b.loc();
      // bulunduğu pad'i ve sonrakini bul
      if (b.think == 0 || b.index >= this.pads.size()) {
         int best = 0;
         double bd = 1e9;
         for (int i = 0; i < this.pads.size(); i++) {
            double d = this.pads.get(i).distanceSquared(l);
            if (d < bd) {
               bd = d;
               best = i;
            }
         }
         b.index = bd < 2.5 ? best : Math.max(0, best - 1);
         b.think = 10;
         if (l.getZ() - this.center.getZ() < 3.5 && bd > 4) {
            b.index = -1;
         }
      }
      Location target = this.pads.get(Math.min(this.pads.size() - 1, b.index + 1));
      if (!b.onGround()) {
         // havada: ilk tikte kalan uçuş süresine göre yatay hızı düzelt (zemin sürtünmesi ilk tikte hızı keser)
         if (b.goal != null && b.timer > 1) {
            int rem = b.timer - 1;
            double air = (1 - Math.pow(0.91, rem)) / 0.09;
            Vector v = b.entity.getVelocity();
            b.entity.setVelocity(new Vector((b.goal.getX() - l.getX()) / air, v.getY(), (b.goal.getZ() - l.getZ()) / air));
            b.goal = null;
         }
         return;
      }
      b.goal = null;
      double h = Math.hypot(target.getX() - l.getX(), target.getZ() - l.getZ());
      if (h < 1.2) {
         b.walk(target, b.speed());
         return;
      }
      if (b.cooldown > 0) {
         b.stop();
         return;
      }
      if (h > 4.3) {
         // önce platformun kenarına yürü
         Vector dir = target.toVector().subtract(l.toVector()).setY(0).normalize();
         Block ahead = l.clone().add(dir.clone().multiply(0.7)).add(0, -0.5, 0).getBlock();
         if (ahead.getType().isSolid() || h > 5.2) {
            b.walk(target, b.speed());
            return;
         }
      }
      // zıpla: balistik hız
      double dy = target.getY() - l.getY();
      int airT = dy > 0.5 ? 7 : dy < -0.5 ? 13 : 11;
      double air = 1 + 0.546 * (1 - Math.pow(0.91, airT - 1)) / 0.09;
      double err = (2 - b.skill) * 0.08 + 0.02;
      if (this.rnd.nextDouble() < 0.05 + (2 - b.skill) * 0.06) {
         err *= 6;
      }
      double vx = (target.getX() - l.getX()) / air * (1 + (this.rnd.nextDouble() - 0.5) * err);
      double vz = (target.getZ() - l.getZ()) / air * (1 + (this.rnd.nextDouble() - 0.5) * err);
      b.face(target);
      b.entity.setVelocity(new Vector(vx, 0.42 + Math.max(0, dy) * 0.02, vz));
      // hedef (beceriye göre küçük sapmayla) ve kalan uçuş süresi: havadaki ilk tikte düzeltilir
      double miss = err * 0.6;
      b.goal = target.clone().add((this.rnd.nextDouble() - 0.5) * miss * 2, 0, (this.rnd.nextDouble() - 0.5) * miss * 2);
      b.timer = airT;
      b.cooldown = 6 + (2 - b.skill) * 4 + this.rnd.nextInt(6);
      b.index++;
   }
}

// =====================================================================================================================
/** Buz Tekne Yarışı: uzun buz pistlerinde tekneyle 3 tur. */
final class BoatRaceGame extends RaceGame {
   static final double[][][] MAPS = {
      // Kutup Ovalı
      {{0, -70}, {60, -70}, {95, -40}, {95, 20}, {70, 60}, {20, 70}, {-30, 50}, {-50, 10}, {-90, 0}, {-95, -45}, {-60, -70}},
      // Yılan Vadisi
      {{0, -80}, {50, -85}, {90, -60}, {60, -30}, {95, 0}, {60, 30}, {95, 60}, {40, 90}, {-10, 60}, {-40, 90}, {-90, 60}, {-60, 10}, {-95, -30}, {-50, -60}},
      // Kristal Sekiz
      {{0, 0}, {40, -40}, {80, -60}, {100, -20}, {70, 20}, {30, 10}, {0, 0}, {-30, -10}, {-70, -20}, {-100, 20}, {-80, 60}, {-40, 40}}
   };
   static final String[] NAMES = {"Kutup Ovalı", "Yılan Vadisi", "Kristal Sekiz"};
   final Map<UUID, Boat> boats = new HashMap<>();
   int map;

   BoatRaceGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
      this.laps = 3;
      this.cpRadius = 8;
      this.map = this.rnd.nextInt(MAPS.length);
      this.mapName = "Buz Pisti: " + NAMES[this.map];
   }

   int radius() {
      return 115;
   }

   int minY() {
      return BASE_Y - 8;
   }

   int maxY() {
      return BASE_Y + 20;
   }

   int limit() {
      return 480;
   }

   Location spectateSpot() {
      Location l = this.at(0, BASE_Y + 60, 0);
      l.setPitch(80);
      return l;
   }

   void buildMap() {
      this.path = this.spline(MAPS[this.map], true);
      this.pave(this.path, 4, BASE_Y, Material.PACKED_ICE, Material.BLUE_ICE, Material.SNOW_BLOCK, 2, 18);
      this.arches(BASE_Y + 1, 4, Material.LIGHT_BLUE_STAINED_GLASS);
      // başlangıç çizgisi
      double[] a = this.path.get(0);
      for (int dx = -4; dx <= 4; dx++) {
         for (int dz = -4; dz <= 4; dz++) {
            if (Math.abs(dz) <= 0 || Math.abs(dx) <= 0) {
               continue;
            }
         }
      }
      this.set((int)a[0], BASE_Y, (int)a[1], Material.GOLD_BLOCK);
   }

   Location spawn(int i, int n, UUID id) {
      return this.grid(this.path, i, n, 4, BASE_Y);
   }

   void start() {
      super.start();
      for (UUID id : this.actors()) {
         this.mount(id, this.loc(id));
      }
   }

   void mount(UUID id, Location at) {
      LivingEntity e = this.entity(id);
      if (e == null || this.finished.contains(id)) {
         return;
      }
      Boat old = this.boats.remove(id);
      if (old != null && old.isValid()) {
         this.eject(old);
         old.remove();
      }
      Location l = at.clone();
      l.setPitch(0);
      Class<? extends Boat> type = new Class[]{org.bukkit.entity.boat.OakBoat.class, org.bukkit.entity.boat.SpruceBoat.class, org.bukkit.entity.boat.BirchBoat.class,
         org.bukkit.entity.boat.CherryBoat.class, org.bukkit.entity.boat.AcaciaBoat.class, org.bukkit.entity.boat.DarkOakBoat.class, org.bukkit.entity.boat.MangroveBoat.class,
         org.bukkit.entity.boat.JungleBoat.class}[this.teamOf(id) % 8];
      Boat boat = this.world.spawn(l, type, bt -> bt.setPersistent(false));
      boat.addPassenger(e);
      this.boats.put(id, boat);
   }

   void onOther(org.bukkit.event.Event e, Player p) {
      if (e instanceof org.bukkit.event.entity.EntityDismountEvent d && !this.finished.contains(p.getUniqueId())) {
         d.setCancelled(true);
      }
   }

   void raceTick() {
      for (UUID id : this.actors()) {
         Boat b = this.boats.get(id);
         LivingEntity e = this.entity(id);
         if (this.finished.contains(id)) {
            continue;
         }
         if (b == null || !b.isValid() || e == null || e.getVehicle() != b) {
            if (this.liveTicks % 20 == 0) {
               this.mount(id, e == null ? this.respawnPoint(id) : e.getLocation());
            }
            continue;
         }
         if (this.frozen()) {
            b.setVelocity(new Vector());
         }
         if (b.getLocation().getY() < BASE_Y - 3) {
            this.reset(id);
         }
      }
   }

   void botTick(ArcadeBot bot) {
      Boat b = this.boats.get(bot.id);
      if (b == null || !b.isValid() || this.frozen() || this.finished.contains(bot.id)) {
         return;
      }
      Location l = b.getLocation();
      double spd = b.getVelocity().clone().setY(0).length();
      Location t = this.follow(bot.id, l, (int)(5 + spd * 6), ((bot.id.hashCode() >>> 5) % 5 - 2) * 0.5);
      Vector d = t.toVector().subtract(l.toVector()).setY(0);
      if (d.lengthSquared() < 0.01) {
         return;
      }
      d.normalize();
      double max = (0.95 + bot.skill * 0.22 + (bot.id.hashCode() & 7) * 0.02) * Math.max(0.55, 1 - this.bendAhead(bot.id) / 120.0);
      Vector v = b.getVelocity();
      Vector hv = v.clone().setY(0);
      double sp = Math.min(max, hv.length() + 0.04);
      Vector nv = hv.multiply(0.75).add(d.multiply(sp * 0.25 + sp * 0.75)).normalize().multiply(sp);
      b.setVelocity(new Vector(nv.getX(), v.getY(), nv.getZ()));
      float yaw = (float)Math.toDegrees(Math.atan2(-nv.getX(), nv.getZ()));
      b.setRotation(yaw, 0);
   }

   void afterDone(UUID id) {
      Boat b = this.boats.remove(id);
      if (b != null) {
         this.eject(b);
         b.remove();
      }
   }

   void cleanup() {
      for (Boat b : this.boats.values()) {
         b.remove();
      }
   }
}

// =====================================================================================================================
/** Hayvan yarışları için ortak: domuz ya da at; botların hayvanları pathfinder ile koşar. */
abstract class AnimalRaceGame extends RaceGame {
   final Map<UUID, Mob> mounts = new HashMap<>();

   AnimalRaceGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   abstract Mob spawnMount(Location l, UUID rider);

   double botSpeed(ArcadeBot b) {
      return 1.0 + b.skill * 0.15;
   }

   Location spawn(int i, int n, UUID id) {
      return this.grid(this.path, i, n, 4, BASE_Y);
   }

   void start() {
      super.start();
      for (UUID id : this.actors()) {
         this.mount(id, this.loc(id));
      }
   }

   void mount(UUID id, Location at) {
      LivingEntity e = this.entity(id);
      if (e == null || this.finished.contains(id)) {
         return;
      }
      Mob old = this.mounts.remove(id);
      if (old != null && old.isValid()) {
         this.eject(old);
         old.remove();
      }
      Mob m = this.spawnMount(at, id);
      m.addPassenger(e);
      this.mounts.put(id, m);
   }

   void onOther(org.bukkit.event.Event e, Player p) {
      if (e instanceof org.bukkit.event.entity.EntityDismountEvent d && !this.finished.contains(p.getUniqueId())) {
         d.setCancelled(true);
      }
   }

   void onEntityDamage(EntityDamageEvent e) {
      e.setCancelled(true);
   }

   void raceTick() {
      for (UUID id : this.actors()) {
         if (this.finished.contains(id)) {
            continue;
         }
         Mob m = this.mounts.get(id);
         LivingEntity e = this.entity(id);
         if (m == null || !m.isValid() || e == null || e.getVehicle() != m) {
            if (this.liveTicks % 20 == 0) {
               this.mount(id, e == null ? this.respawnPoint(id) : e.getLocation());
            }
            continue;
         }
         if (this.frozen()) {
            m.setVelocity(new Vector());
            m.getPathfinder().stopPathfinding();
         }
      }
   }

   void botTick(ArcadeBot bot) {
      Mob m = this.mounts.get(bot.id);
      if (m == null || !m.isValid() || this.frozen() || this.finished.contains(bot.id)) {
         return;
      }
      if (bot.think == 0) {
         m.getPathfinder().moveTo(this.follow(bot.id, m.getLocation(), 8, ((bot.id.hashCode() >>> 5) % 5 - 2) * 0.5), this.botSpeed(bot));
         bot.think = 8;
      }
   }

   void afterDone(UUID id) {
      Mob m = this.mounts.remove(id);
      if (m != null) {
         this.eject(m);
         m.remove();
      }
   }

   void cleanup() {
      for (Mob m : this.mounts.values()) {
         m.remove();
      }
   }
}

/** Domuz Yarışı: havuçlu çubukla domuz sür. */
final class PigRaceGame extends AnimalRaceGame {
   static final double[][] TRACK = {{0, -45}, {35, -45}, {50, -20}, {35, 5}, {50, 30}, {25, 50}, {-10, 40}, {-25, 50}, {-50, 30}, {-40, 0}, {-50, -30}, {-30, -45}};

   PigRaceGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
      this.laps = 2;
      this.cpRadius = 7;
      this.mapName = "Çamurlu Çiftlik";
   }

   int radius() {
      return 65;
   }

   int minY() {
      return BASE_Y - 8;
   }

   void buildMap() {
      this.path = this.spline(TRACK, true);
      this.pave(this.path, 4, BASE_Y, Material.DIRT_PATH, Material.MUD, Material.HAY_BLOCK, 2, 12);
      this.arches(BASE_Y + 1, 4, Material.OAK_FENCE);
   }

   Mob spawnMount(Location l, UUID rider) {
      return this.world.spawn(l, Pig.class, p -> {
         p.setSaddle(true);
         p.setPersistent(false);
         p.setAdult();
         p.setInvulnerable(true);
      });
   }

   double botSpeed(ArcadeBot b) {
      return 1.6 + b.skill * 0.25;
   }

   void setup(UUID id) {
      Player p = this.player(id);
      if (p != null) {
         ItemStack stick = named(Material.CARROT_ON_A_STICK, "§d§lHAVUÇLU ÇUBUK", "§7Elinde tut: domuz baktığın yöne koşar", "§7Sağ tık: hızlan!");
         org.bukkit.inventory.meta.ItemMeta meta = stick.getItemMeta();
         meta.setUnbreakable(true);
         stick.setItemMeta(meta);
         p.getInventory().setItem(0, stick);
         p.getInventory().setHeldItemSlot(0);
      } else {
         this.give(id, 0, new ItemStack(Material.CARROT_ON_A_STICK));
      }
   }
}

/** At Yarışı: engelli pistte at sür. */
final class HorseRaceGame extends AnimalRaceGame {
   static final double[][] TRACK = {{0, -70}, {55, -70}, {80, -40}, {80, 30}, {55, 65}, {0, 65}, {-55, 65}, {-80, 30}, {-80, -40}, {-55, -70}};

   HorseRaceGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
      this.laps = 2;
      this.cpRadius = 8;
      this.mapName = "Pisan Hipodromu";
   }

   int radius() {
      return 95;
   }

   int minY() {
      return BASE_Y - 8;
   }

   void buildMap() {
      this.path = this.spline(TRACK, true);
      this.pave(this.path, 5, BASE_Y, Material.COARSE_DIRT, null, Material.WHITE_CONCRETE, 2, 16);
      this.arches(BASE_Y + 1, 5, Material.WHITE_CONCRETE);
      // engeller: düz kısımlarda saman balyaları (1 blok, at üstünden atlar)
      for (int i = 30; i < this.path.size() - 10; i += 45) {
         double[] p = this.path.get(i);
         double[] q = this.path.get(i + 1);
         double dx = q[0] - p[0];
         double dz = q[1] - p[1];
         double len = Math.hypot(dx, dz);
         for (int s = -4; s <= 4; s++) {
            int x = (int)Math.floor(p[0] - dz / len * s);
            int z = (int)Math.floor(p[1] + dx / len * s);
            this.set(x, BASE_Y + 1, z, Material.HAY_BLOCK);
         }
      }
      // iç çim
      this.box(-60, BASE_Y - 1, -45, 60, BASE_Y - 1, 45, Material.GRASS_BLOCK);
   }

   Mob spawnMount(Location l, UUID rider) {
      return this.world.spawn(l, Horse.class, h -> {
         h.setTamed(true);
         h.setAdult();
         h.setPersistent(false);
         h.setInvulnerable(true);
         h.getInventory().setSaddle(new ItemStack(Material.SADDLE));
         h.setJumpStrength(0.8);
         h.setColor(Horse.Color.values()[this.rnd.nextInt(Horse.Color.values().length)]);
         try {
            h.getAttribute(org.bukkit.attribute.Attribute.MOVEMENT_SPEED).setBaseValue(0.3);
         } catch (RuntimeException ignored) {
         }
      });
   }

   double botSpeed(ArcadeBot b) {
      return 1.9 + b.skill * 0.25;
   }
}

// =====================================================================================================================
/** Halka Uçuşu: elytra ile halkalardan geç. */
final class RingsGame extends RaceGame {
   RingsGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
      this.cpRadius = 3.6;
      this.mapName = "Bulut Halkaları";
   }

   boolean loop() {
      return false;
   }

   int radius() {
      return 160;
   }

   int minY() {
      return BASE_Y - 20;
   }

   int maxY() {
      return BASE_Y + 90;
   }

   int limit() {
      return 240;
   }

   Location spectateSpot() {
      Location l = this.at(0, BASE_Y + 80, -10);
      l.setPitch(40);
      return l;
   }

   void buildMap() {
      int top = BASE_Y + 70;
      this.box(-5, top, -5, 5, top, 5, Material.WHITE_CONCRETE);
      this.box(-5, top + 1, -5, 5, top + 1, -5, Material.BARRIER);
      double x = 0;
      double y = top - 4;
      double z = 12;
      double dir = 0;
      for (int i = 0; i < 24; i++) {
         dir += (this.rnd.nextDouble() - 0.5) * 0.8;
         dir = Math.max(-1.0, Math.min(1.0, dir));
         double step = 9 + this.rnd.nextDouble() * 4;
         x += Math.sin(dir) * step;
         z += Math.cos(dir) * step;
         y -= 1.8 + this.rnd.nextDouble() * 1.2;
         Location c = this.at(x, y, z);
         this.cps.add(c);
         this.ring(c, dir, i);
      }
      // iniş alanı
      Location last = this.cps.get(this.cps.size() - 1);
      int lx = last.getBlockX() - this.center.getBlockX();
      int lz = last.getBlockZ() - this.center.getBlockZ();
      int ly = Math.max(BASE_Y - 10, last.getBlockY() - 14);
      for (int dx = -10; dx <= 10; dx++) {
         for (int dz = -10; dz <= 10; dz++) {
            this.set(lx + dx, ly, lz + dz + 14, Material.GREEN_CONCRETE);
         }
      }
   }

   void ring(Location c, double dir, int i) {
      Material m = i % 5 == 4 ? Material.GOLD_BLOCK : i % 2 == 0 ? Material.LIGHT_BLUE_CONCRETE : Material.WHITE_CONCRETE;
      double r = 4.0;
      for (int a = 0; a < 360; a += 8) {
         double rad = Math.toRadians(a);
         double ox = Math.cos(rad) * r;
         double oy = Math.sin(rad) * r;
         // halka düzlemi yönüne dik
         double px = ox * Math.cos(dir);
         double pz = -ox * Math.sin(dir);
         c.clone().add(px, oy, pz).getBlock().setType(m, false);
      }
   }

   Location spawn(int i, int n, UUID id) {
      Location l = this.at(-3.5 + 7.0 * (i % 4) / 3.0, BASE_Y + 71, -3 + (i / 4) * 2);
      l.setYaw(0);
      return l;
   }

   void setup(UUID id) {
      ItemStack ely = new ItemStack(Material.ELYTRA);
      ArcadeBot b = this.bot(id);
      if (b != null) {
         b.wear(EquipmentSlot.CHEST, ely);
      } else {
         Player p = this.player(id);
         if (p != null) {
            p.getInventory().setChestplate(ely);
            p.getInventory().setItem(0, new ItemStack(Material.FIREWORK_ROCKET, 3));
            p.sendMessage("§b✈ §7Platformdan atla, §fboşluk §7ile süzül; havai fişekle hızlan. Halkalardan sırayla geç!");
         }
      }
   }

   void raceTick() {
      if (this.frozen()) {
         for (UUID id : this.actors()) {
            Location l = this.loc(id);
            if (l.getY() < BASE_Y + 70) {
               this.tp(id, this.spawn(this.participantsIndex(id), this.participants.size(), id));
            }
         }
      }
      // halkayı kaçırıp yere inen (çok alçak) son halkaya döner
      for (UUID id : this.actors()) {
         if (this.finished.contains(id)) {
            continue;
         }
         LivingEntity e = this.entity(id);
         int n = this.next.getOrDefault(id, 0);
         Location target = this.cpAt(n);
         if (e != null && !this.frozen() && (e.isOnGround() && n > 0 || e.getLocation().getY() < target.getY() - 14)) {
            this.reset(id);
            Player p = this.player(id);
            if (p != null) {
               p.getInventory().setItem(0, new ItemStack(Material.FIREWORK_ROCKET, 2));
            }
         }
      }
   }

   Location respawnPoint(UUID id) {
      int n = this.next.getOrDefault(id, 0);
      if (n == 0) {
         return this.spawn(this.participantsIndex(id), this.participants.size(), id);
      }
      Location c = this.cpAt(n - 1).clone().add(0, 3, 0);
      c.setDirection(this.cpAt(n).toVector().subtract(c.toVector()));
      return c;
   }

   void reset(UUID id) {
      super.reset(id);
      LivingEntity e = this.entity(id);
      if (e != null && this.next.getOrDefault(id, 0) > 0) {
         Vector d = this.cpAt(this.next.getOrDefault(id, 0)).toVector().subtract(e.getLocation().toVector()).normalize().multiply(0.8);
         this.later(2, () -> {
            e.setVelocity(d);
            e.setGliding(true);
         });
      }
   }

   void botTick(ArcadeBot b) {
      if (this.frozen() || this.finished.contains(b.id)) {
         b.stop();
         return;
      }
      Location l = b.loc();
      Location t = this.cpAt(this.next.getOrDefault(b.id, 0));
      Vector d = t.toVector().subtract(l.toVector());
      double dist = d.length();
      d.normalize();
      double sp = 0.85 + b.skill * 0.18;
      double wobble = (2 - b.skill) * 0.06;
      d.add(new Vector(this.rnd.nextGaussian() * wobble, this.rnd.nextGaussian() * wobble * 0.5, this.rnd.nextGaussian() * wobble));
      if (dist < 2) {
         d = d.multiply(0.5);
      }
      b.entity.setVelocity(d.normalize().multiply(sp));
      b.entity.setGliding(true);
      b.face(t);
   }
}

// =====================================================================================================================
/** Düşüş: 3 kuyu; engellere değmeden dipteki suya düş. */
final class DropperGame extends RaceGame {
   static final int TOP = 70;
   static final int SHAFT = 6;
   final Map<UUID, Integer> level = new HashMap<>();
   final List<List<int[]>> holes = new ArrayList<>();
   static final int LEVELS = 3;
   static final int GAP = 40;
   static final Material[][] THEMES = {
      {Material.PRISMARINE_BRICKS, Material.SEA_LANTERN, Material.DARK_PRISMARINE},
      {Material.NETHER_BRICKS, Material.SHROOMLIGHT, Material.CRIMSON_HYPHAE},
      {Material.PURPUR_BLOCK, Material.END_ROD, Material.END_STONE_BRICKS}
   };

   DropperGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
      this.cpRadius = SHAFT + 1;
      this.mapName = "Düşüş Kuleleri";
   }

   boolean loop() {
      return false;
   }

   int radius() {
      return GAP * 2 + 12;
   }

   int minY() {
      return BASE_Y - 6;
   }

   int maxY() {
      return BASE_Y + TOP + 10;
   }

   int limit() {
      return 300;
   }

   int sx(int lvl) {
      return (lvl - 1) * GAP;
   }

   void buildMap() {
      for (int lvl = 0; lvl < LEVELS; lvl++) {
         int ox = this.sx(lvl);
         Material[] th = THEMES[lvl];
         List<int[]> lh = new ArrayList<>();
         for (int y = BASE_Y; y <= BASE_Y + TOP; y++) {
            for (int x = -SHAFT - 1; x <= SHAFT + 1; x++) {
               for (int z = -SHAFT - 1; z <= SHAFT + 1; z++) {
                  boolean edge = Math.abs(x) == SHAFT + 1 || Math.abs(z) == SHAFT + 1;
                  if (edge) {
                     this.set(ox + x, y, z, y % 8 == 0 ? th[1] : th[0]);
                  }
               }
            }
         }
         // dip: su havuzu
         for (int x = -SHAFT; x <= SHAFT; x++) {
            for (int z = -SHAFT; z <= SHAFT; z++) {
               this.set(ox + x, BASE_Y, z, th[0]);
               this.set(ox + x, BASE_Y + 1, z, Material.WATER);
               this.set(ox + x, BASE_Y + 2, z, Material.WATER);
            }
         }
         // engel katları: her katta tek delik (2x2)
         for (int y = BASE_Y + TOP - 8; y > BASE_Y + 10; y -= 7 + this.rnd.nextInt(3)) {
            int hx = this.rnd.nextInt(2 * SHAFT - 2) - SHAFT + 1;
            int hz = this.rnd.nextInt(2 * SHAFT - 2) - SHAFT + 1;
            lh.add(new int[]{hx, y, hz});
            for (int x = -SHAFT; x <= SHAFT; x++) {
               for (int z = -SHAFT; z <= SHAFT; z++) {
                  boolean hole = x >= hx - 1 && x <= hx + 1 && z >= hz - 1 && z <= hz + 1;
                  if (!hole) {
                     this.set(ox + x, y, z, (x + z & 1) == 0 ? th[2] : th[0]);
                  }
               }
            }
         }
         this.holes.add(lh);
         // tepe platformu
         this.box(ox - 2, BASE_Y + TOP + 1, -SHAFT - 5, ox + 2, BASE_Y + TOP + 1, -SHAFT - 2, Material.QUARTZ_BLOCK);
         this.set(ox, BASE_Y + TOP + 1, -SHAFT - 1, Material.QUARTZ_BLOCK);
         this.cps.add(this.at(ox + 0.5, BASE_Y + 1.5, 0.5));
      }
   }

   Location top(int lvl, int i) {
      Location l = this.at(this.sx(lvl) - 1.5 + (i % 4), BASE_Y + TOP + 2, -SHAFT - 3.5);
      l.setYaw(0);
      l.setPitch(30);
      return l;
   }

   Location spawn(int i, int n, UUID id) {
      return this.top(0, i);
   }

   Location respawnPoint(UUID id) {
      return this.top(Math.min(LEVELS - 1, this.next.getOrDefault(id, 0)), this.participantsIndex(id));
   }

   void onCheckpoint(UUID id, int abs) {
      if (abs < LEVELS) {
         this.message(this.coloredId(id) + " §7" + abs + ". kuleyi geçti!");
         this.later(10, () -> this.tp(id, this.top(abs, this.participantsIndex(id))));
      }
   }

   void raceTick() {
      for (UUID id : this.actors()) {
         if (this.finished.contains(id)) {
            continue;
         }
         LivingEntity e = this.entity(id);
         Location l = e.getLocation();
         int lvl = Math.min(LEVELS - 1, this.next.getOrDefault(id, 0));
         boolean inShaft = Math.abs(l.getX() - (this.center.getX() + this.sx(lvl))) <= SHAFT + 0.5 && Math.abs(l.getZ() - this.center.getZ()) <= SHAFT + 0.5;
         if (inShaft && e.isOnGround() && l.getY() > BASE_Y + 3 && l.getY() < BASE_Y + TOP) {
            Player p = this.player(id);
            if (p != null) {
               p.playSound(l, Sound.ENTITY_PLAYER_HURT, 1.0F, 1.0F);
               p.sendTitle("", "§cÇarptın! Tekrar dene", 0, 20, 5);
            }
            this.tp(id, this.top(lvl, this.participantsIndex(id)));
         }
         if (this.frozen() && l.getZ() - this.center.getZ() > -SHAFT - 1) {
            this.tp(id, this.top(lvl, this.participantsIndex(id)));
         }
      }
   }

   void botTick(ArcadeBot b) {
      if (this.frozen() || this.finished.contains(b.id)) {
         return;
      }
      Location l = b.loc();
      int lvl = Math.min(LEVELS - 1, this.next.getOrDefault(b.id, 0));
      int ox = this.sx(lvl);
      if (l.getY() > BASE_Y + TOP) {
         // platformdan kuyuya yürü
         b.walk(this.at(ox + 0.5, l.getY(), 0.5), b.speed());
         return;
      }
      // altındaki ilk deliğe yönel
      int[] hole = null;
      for (int[] h : this.holes.get(lvl)) {
         if (h[1] < l.getY() - 0.5) {
            hole = h;
            break;
         }
      }
      Location target = hole == null ? this.at(ox + 0.5, BASE_Y + 1, 0.5) : this.at(ox + hole[0] + 0.5, hole[1], hole[2] + 0.5);
      double miss = this.rnd.nextDouble() < 0.004 * (3 - b.skill) ? 3.0 : 0.0;
      Vector d = target.toVector().subtract(l.toVector()).setY(0);
      double len = d.length();
      Vector v = b.entity.getVelocity();
      double sp = Math.min(0.25, len * 0.25) + miss * 0.1;
      if (len > 0.05) {
         d.normalize().multiply(sp);
      }
      b.entity.setVelocity(new Vector(d.getX(), v.getY(), d.getZ()));
   }

   void setup(UUID id) {
      Player p = this.player(id);
      if (p != null) {
         p.sendMessage("§3⬇ §7Kuyuya atla, engellere değmeden dipteki suya düş! 3 kule var.");
      }
   }
}
