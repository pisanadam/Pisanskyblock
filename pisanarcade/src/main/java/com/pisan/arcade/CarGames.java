package com.pisan.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Araba Yarışı: görünmez zırh askısı araç gövdesi taşır; üstünde boyanmış 3D gövde ve dönen dört teker (ItemDisplay).
 * Sürüş oyuncunun tuş girdisinden (W/A/S/D, boşluk = el freni) hesaplanır. Spor / 4x4 / Ralli araba sınıfları.
 */
final class CarRaceGame extends RaceGame {
   // ------------------------------------------------------------------ araba sınıfları
   static final String[] KEYS = {"spor", "4x4", "ralli"};
   static final String[] TYPE_NAMES = {"§c§lSpor Araba", "§2§l4x4 Arazi", "§9§lRalli Arabası"};
   static final Material[] TYPE_ICONS = {Material.MINECART, Material.HOPPER_MINECART, Material.FURNACE_MINECART};
   static final double[] MAX = {1.30, 0.98, 1.14};
   static final double[] ACCEL = {0.030, 0.040, 0.036};
   static final double[] GRIP = {0.50, 0.38, 0.22};
   static final double[] TURN = {4.2, 3.8, 5.2};
   static final double[] OFFROAD = {0.45, 0.92, 0.78};
   static final double[] STEP = {0.6, 1.25, 0.9};
   static final float[] WHEEL_SCALE = {1.0F, 1.38F, 1.05F};
   static final float[] AXLE_F = {0.875F, 0.94F, 0.81F};
   static final float[] AXLE_R = {-0.875F, -1.0F, -0.94F};
   static final float[] TRACK = {0.86F, 0.9F, 0.86F};
   static final float[] BODY_UP = {0.95F, 0.95F, 0.92F};
   static final Color[] PAINT = {
      Color.fromRGB(220, 30, 30), Color.fromRGB(30, 90, 230), Color.fromRGB(40, 190, 60), Color.fromRGB(250, 200, 20),
      Color.fromRGB(20, 200, 220), Color.fromRGB(245, 245, 245), Color.fromRGB(230, 70, 200), Color.fromRGB(60, 60, 66),
      Color.fromRGB(255, 120, 20), Color.fromRGB(130, 50, 220), Color.fromRGB(20, 40, 120), Color.fromRGB(120, 20, 30)
   };
   static final Material[] FALLBACK_BODY = {
      Material.RED_CONCRETE, Material.BLUE_CONCRETE, Material.LIME_CONCRETE, Material.YELLOW_CONCRETE, Material.CYAN_CONCRETE, Material.WHITE_CONCRETE,
      Material.MAGENTA_CONCRETE, Material.GRAY_CONCRETE, Material.ORANGE_CONCRETE, Material.PURPLE_CONCRETE, Material.BLUE_CONCRETE, Material.BROWN_CONCRETE
   };
   static final float SEAT = 0.59F;
   /** 3D paketi yükleyen oyuncu mu (ArcadeDecor ayarlar; NexusPvP derlemesinde hep false). */
   static java.util.function.Predicate<UUID> PACK = id -> false;

   // ------------------------------------------------------------------ pistler
   static final double[][][] MAPS = {
      // Pisan Şehir GP
      {{0, -80}, {60, -82}, {100, -62}, {110, -22}, {80, -2}, {42, -12}, {22, 20}, {58, 48}, {100, 58}, {92, 96}, {30, 102}, {-30, 92}, {-62, 60}, {-100, 50}, {-112, 0}, {-92, -50}, {-50, -80}},
      // Ralli Kanyonu
      {{0, -92}, {50, -102}, {100, -82}, {112, -32}, {72, -10}, {102, 30}, {92, 82}, {42, 102}, {2, 72}, {-30, 102}, {-80, 92}, {-112, 42}, {-82, 2}, {-112, -40}, {-82, -92}, {-40, -72}},
      // Çöl Otoyolu
      {{0, -102}, {80, -102}, {116, -62}, {116, 40}, {80, 102}, {0, 112}, {-40, 82}, {-20, 42}, {-60, 12}, {-110, 30}, {-122, -30}, {-92, -92}}
   };
   static final String[] MAP_NAMES = {"Pisan Şehir GP", "Ralli Kanyonu", "Çöl Otoyolu"};
   static final int[] MAP_LAPS = {3, 2, 2};
   static final int HALF = 5;

   final class Car {
      final UUID id;
      final int idx;
      int type;
      ArmorStand stand;
      ItemDisplay body;
      final ItemDisplay[] wheels = new ItemDisplay[4];
      final List<Display> fallback = new ArrayList<>();
      double speed;
      float yaw;
      Vector vel = new Vector();
      double spin;
      float steerVis;
      float roll;
      double boost;
      int crashCd;
      int slow;
      int sneak;
      int pi;
      double vy;
      Location last;

      Car(UUID id, int idx, int type) {
         this.id = id;
         this.idx = idx;
         this.type = type;
      }

      List<Entity> parts() {
         List<Entity> l = new ArrayList<>();
         if (this.body != null) {
            l.add(this.body);
         }
         for (ItemDisplay w : this.wheels) {
            if (w != null) {
               l.add(w);
            }
         }
         l.addAll(this.fallback);
         return l;
      }

      void remove() {
         for (Entity e : this.parts()) {
            e.remove();
         }
         this.fallback.clear();
         this.body = null;
         java.util.Arrays.fill(this.wheels, null);
         if (this.stand != null) {
            CarRaceGame.this.eject(this.stand);
            this.stand.remove();
            this.stand = null;
         }
      }

      boolean ok() {
         return this.stand != null && this.stand.isValid();
      }
   }

   final Map<UUID, Car> cars = new HashMap<>();
   final Map<UUID, Integer> choice = new HashMap<>();
   final Set<Material> road = new HashSet<>();
   final Set<Material> slippery = new HashSet<>();
   int map;

   CarRaceGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
      this.map = this.rnd.nextInt(MAPS.length);
      this.laps = MAP_LAPS[this.map];
      this.cpRadius = 9;
      this.mapName = "§c" + MAP_NAMES[this.map];
   }

   int radius() {
      return 130;
   }

   int minY() {
      return BASE_Y - 8;
   }

   int maxY() {
      return BASE_Y + 40;
   }

   int limit() {
      return 540;
   }

   boolean frozen() {
      return this.liveTicks < 160;
   }

   Location spectateSpot() {
      Location l = this.at(0, BASE_Y + 70, 0);
      l.setPitch(80);
      return l;
   }

   // ------------------------------------------------------------------ harita
   void buildMap() {
      this.path = this.spline(MAPS[this.map], true);
      Material surface;
      Material stripe;
      Material wall;
      Material ground;
      switch (this.map) {
         case 1 -> {
            surface = Material.COARSE_DIRT;
            stripe = null;
            wall = Material.RED_TERRACOTTA;
            ground = Material.RED_SAND;
            this.road.addAll(List.of(Material.COARSE_DIRT, Material.DIRT_PATH, Material.PACKED_MUD, Material.ROOTED_DIRT, Material.GOLD_BLOCK,
               Material.MAGENTA_GLAZED_TERRACOTTA, Material.SMOOTH_RED_SANDSTONE, Material.RED_SANDSTONE_SLAB, Material.WHITE_CONCRETE, Material.BLACK_CONCRETE));
            this.slippery.addAll(List.of(Material.PACKED_MUD, Material.ROOTED_DIRT));
         }
         case 2 -> {
            surface = Material.BLACK_CONCRETE;
            stripe = Material.YELLOW_CONCRETE;
            wall = Material.CUT_SANDSTONE;
            ground = Material.SAND;
            this.road.addAll(List.of(Material.BLACK_CONCRETE, Material.YELLOW_CONCRETE, Material.GOLD_BLOCK, Material.MAGENTA_GLAZED_TERRACOTTA, Material.WHITE_CONCRETE));
         }
         default -> {
            surface = Material.GRAY_CONCRETE;
            stripe = Material.WHITE_CONCRETE;
            wall = Material.POLISHED_ANDESITE;
            ground = Material.GRASS_BLOCK;
            this.road.addAll(List.of(Material.GRAY_CONCRETE, Material.WHITE_CONCRETE, Material.GOLD_BLOCK, Material.MAGENTA_GLAZED_TERRACOTTA, Material.RED_CONCRETE, Material.BLACK_CONCRETE));
         }
      }
      this.pave(this.path, HALF, BASE_Y, surface, stripe, wall, 2, 22);
      // pistin çevresine zemin
      Set<Long> near = new HashSet<>();
      for (int i = 0; i < this.path.size(); i += 2) {
         double[] p = this.path.get(i);
         int cx = (int)Math.floor(p[0]);
         int cz = (int)Math.floor(p[1]);
         int r = HALF + 12;
         for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
               if (dx * dx + dz * dz <= r * r) {
                  near.add(((long)(cx + dx) << 32) | ((cz + dz) & 0xffffffffL));
               }
            }
         }
      }
      for (long k : near) {
         int x = (int)(k >> 32);
         int z = (int)k;
         if (this.block(x, BASE_Y, z).getType() == Material.AIR) {
            this.set(x, BASE_Y, z, ground);
            this.set(x, BASE_Y - 1, z, this.map == 0 ? Material.DIRT : Material.SANDSTONE);
         }
      }
      // yüzey varyasyonları
      for (int i = 0; i < this.path.size(); i++) {
         double[] p = this.path.get(i);
         int cx = (int)Math.floor(p[0]);
         int cz = (int)Math.floor(p[1]);
         if (this.map == 1 && this.rnd.nextInt(9) == 0) {
            Material patch = this.rnd.nextBoolean() ? Material.DIRT_PATH : (this.rnd.nextInt(3) == 0 ? Material.PACKED_MUD : Material.ROOTED_DIRT);
            for (int dx = -2; dx <= 2; dx++) {
               for (int dz = -2; dz <= 2; dz++) {
                  if (this.rnd.nextInt(3) > 0 && this.road.contains(this.block(cx + dx, BASE_Y, cz + dz).getType())) {
                     this.set(cx + dx, BASE_Y, cz + dz, patch);
                  }
               }
            }
         }
      }
      // başlangıç/bitiş çizgisi: dama deseni
      this.stripeAcross(0, (x, z, j) -> (x + z & 1) == 0 ? Material.WHITE_CONCRETE : Material.BLACK_CONCRETE);
      // hız pedleri
      int n = this.path.size();
      for (double f : new double[]{0.18, 0.47, 0.73}) {
         int at = (int)(n * f);
         for (int k = 0; k < 3; k++) {
            this.stripeAcross(at + k, (x, z, j) -> Math.abs(j) <= 2 ? Material.MAGENTA_GLAZED_TERRACOTTA : null);
         }
      }
      // ralli rampaları
      if (this.map == 1) {
         for (double f : new double[]{0.31, 0.62, 0.88}) {
            int at = (int)(n * f);
            this.ramp(at);
         }
      }
      this.decorate();
      this.arches(BASE_Y + 1, HALF, this.map == 0 ? Material.RED_CONCRETE : this.map == 1 ? Material.ORANGE_TERRACOTTA : Material.SMOOTH_SANDSTONE);
   }

   interface Cell {
      Material at(int x, int z, int j);
   }

   /** Yolun i. örneğinde, yola dik bir sıra boyunca bloklar. */
   void stripeAcross(int i, Cell cell) {
      int n = this.path.size();
      double[] a = this.path.get(Math.floorMod(i, n));
      double[] b = this.path.get(Math.floorMod(i + 2, n));
      double dx = b[0] - a[0];
      double dz = b[1] - a[1];
      double len = Math.hypot(dx, dz);
      if (len < 1e-6) {
         return;
      }
      dx /= len;
      dz /= len;
      Set<Long> done = new HashSet<>();
      for (double j = -HALF - 0.5; j <= HALF + 0.5; j += 0.5) {
         int x = (int)Math.floor(a[0] + 0.5 - dz * j);
         int z = (int)Math.floor(a[1] + 0.5 + dx * j);
         if (!done.add(((long)x << 32) | (z & 0xffffffffL))) {
            continue;
         }
         if (!this.road.contains(this.block(x, BASE_Y, z).getType()) && this.block(x, BASE_Y, z).getType() != Material.GRAY_CONCRETE) {
            continue;
         }
         Material m = cell.at(x, z, (int)Math.round(j));
         if (m != null) {
            this.set(x, BASE_Y, z, m);
         }
      }
   }

   void ramp(int at) {
      int[] h = {1, 2, 2, 2};
      for (int k = 0; k < h.length; k++) {
         int hh = h[k];
         int row = at + k;
         this.stripeAcross(row, (x, z, j) -> {
            if (hh == 1) {
               this.set(x, BASE_Y + 1, z, Material.RED_SANDSTONE_SLAB);
            } else {
               this.set(x, BASE_Y + 1, z, Material.SMOOTH_RED_SANDSTONE);
            }
            return null;
         });
      }
   }

   void decorate() {
      int n = this.path.size();
      for (int i = 0; i < n; i += 9) {
         double[] p = this.path.get(i);
         double[] q = this.path.get((i + 2) % n);
         double dx = q[0] - p[0];
         double dz = q[1] - p[1];
         double len = Math.hypot(dx, dz);
         if (len < 1e-6) {
            continue;
         }
         dx /= len;
         dz /= len;
         for (int s = -1; s <= 1; s += 2) {
            double off = HALF + 5 + this.rnd.nextInt(5);
            double x = p[0] - dz * off * s;
            double z = p[1] + dx * off * s;
            if (this.minDist(x, z) < HALF + 3.5) {
               continue;
            }
            int bx = (int)Math.floor(x);
            int bz = (int)Math.floor(z);
            switch (this.map) {
               case 0 -> {
                  if (this.rnd.nextInt(3) == 0) {
                     this.tree(bx, bz);
                  } else if (this.minDist(x, z) > HALF + 6) {
                     this.tower(bx, bz);
                  }
               }
               case 1 -> this.pillar(bx, bz);
               default -> {
                  if (this.rnd.nextBoolean()) {
                     int h = 2 + this.rnd.nextInt(3);
                     for (int y = 1; y <= h; y++) {
                        this.set(bx, BASE_Y + y, bz, Material.CACTUS);
                     }
                  } else {
                     this.set(bx, BASE_Y + 1, bz, Material.DEAD_BUSH);
                  }
               }
            }
         }
      }
   }

   double minDist(double x, double z) {
      double best = 1e9;
      for (int i = 0; i < this.path.size(); i += 2) {
         double[] p = this.path.get(i);
         best = Math.min(best, Math.hypot(p[0] - x, p[1] - z));
      }
      return best;
   }

   void tree(int x, int z) {
      for (int y = 1; y <= 4; y++) {
         this.set(x, BASE_Y + y, z, Material.OAK_LOG);
      }
      for (int dx = -2; dx <= 2; dx++) {
         for (int dz = -2; dz <= 2; dz++) {
            for (int y = 4; y <= 6; y++) {
               if (Math.abs(dx) + Math.abs(dz) + (y - 4) <= 3 && this.block(x + dx, BASE_Y + y, z + dz).getType() == Material.AIR) {
                  this.set(x + dx, BASE_Y + y, z + dz, Material.OAK_LEAVES);
               }
            }
         }
      }
   }

   void tower(int x, int z) {
      Material[] walls = {Material.WHITE_CONCRETE, Material.LIGHT_GRAY_CONCRETE, Material.CYAN_TERRACOTTA, Material.QUARTZ_BLOCK, Material.STONE_BRICKS};
      Material w = walls[this.rnd.nextInt(walls.length)];
      int h = 8 + this.rnd.nextInt(16);
      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            for (int y = 1; y <= h; y++) {
               boolean edge = Math.abs(dx) == 1 && Math.abs(dz) == 1;
               this.set(x + dx, BASE_Y + y, z + dz, edge || y % 3 == 1 ? w : Material.LIGHT_BLUE_STAINED_GLASS);
            }
         }
      }
      this.set(x, BASE_Y + h + 1, z, Material.SEA_LANTERN);
   }

   void pillar(int x, int z) {
      Material[] t = {Material.RED_TERRACOTTA, Material.ORANGE_TERRACOTTA, Material.TERRACOTTA, Material.YELLOW_TERRACOTTA, Material.BROWN_TERRACOTTA, Material.WHITE_TERRACOTTA};
      int h = 3 + this.rnd.nextInt(12);
      int r = this.rnd.nextInt(2);
      for (int y = 1; y <= h; y++) {
         Material m = t[Math.floorMod(y / 2 + x, t.length)];
         for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
               this.set(x + dx, BASE_Y + y, z + dz, m);
            }
         }
      }
   }

   Location spawn(int i, int n, UUID id) {
      return this.grid(this.path, i, n, HALF, BASE_Y);
   }

   // ------------------------------------------------------------------ akış
   void setup(UUID id) {
      ArcadeBot b = this.bot(id);
      if (b != null) {
         this.choice.put(id, b.skill >= 2 ? this.rnd.nextInt(3) : this.rnd.nextInt(3));
         return;
      }
      this.choice.put(id, 0);
      Player p = this.player(id);
      if (p != null) {
         for (int t = 0; t < 3; t++) {
            p.getInventory().setItem(t, named(TYPE_ICONS[t], TYPE_NAMES[t],
               "§7Azami hız: §f" + kmh(MAX[t]) + " km/h",
               "§7Yol tutuş: §f" + bar(GRIP[t] / 0.5),
               "§7Arazi: §f" + bar(OFFROAD[t]),
               "",
               "§eBu yuvayı seç = bu araba"));
         }
         p.getInventory().setItem(8, named(Material.COMPASS, "§e§lKontrol Noktasına Dön", "§7Takıldıysan: §fShift'e 1 sn bas"));
         p.getInventory().setHeldItemSlot(0);
      }
   }

   static String bar(double f) {
      int n = (int)Math.round(Math.max(0, Math.min(1, f)) * 8);
      return "§a" + "■".repeat(n) + "§8" + "■".repeat(8 - n);
   }

   static int kmh(double bpt) {
      return (int)Math.round(bpt * 20 * 3.6 * 1.6);
   }

   void start() {
      this.holdChunks();
      this.title("§e§lARABANI SEÇ", "§f1 §cSpor §8• §f2 §24x4 §8• §f3 §9Ralli");
      this.message("§e§lAraba Yarışı! §7Elindeki yuva = araban: §f1 §cSpor §7(hızlı), §f2 §24x4 §7(arazide güçlü), §f3 §9Ralli §7(drift).");
      this.message("§7Sürüş: §fW/S §7gaz/fren, §fFare ya da A/D §7direksiyon, §fBoşluk §7el freni (drift), §fShift (1 sn) §7kontrol noktasına dön. §dMor oklu pedler §7hız verir!");
      for (UUID id : this.actors()) {
         this.mount(id, this.loc(id));
      }
      for (int i = 3; i >= 1; i--) {
         int n = i;
         this.later(100 + (3 - i) * 20, () -> {
            this.title("§e§l" + n, "§7" + MAP_NAMES[this.map]);
            this.sound(Sound.BLOCK_NOTE_BLOCK_PLING, 1.0F);
         });
      }
      this.later(160, () -> {
         this.title("§a§lBAŞLA!", "§7" + this.laps + " tur");
         this.sound(Sound.BLOCK_NOTE_BLOCK_PLING, 2.0F);
         for (Car c : this.cars.values()) {
            Player p = this.player(c.id);
            if (p != null) {
               for (int t = 0; t < 3; t++) {
                  p.getInventory().setItem(t, null);
               }
               p.getInventory().setItem(0, named(TYPE_ICONS[c.type], TYPE_NAMES[c.type]));
            }
         }
      });
   }

   void mount(UUID id, Location at) {
      LivingEntity e = this.entity(id);
      if (e == null || this.finished.contains(id)) {
         return;
      }
      Car old = this.cars.get(id);
      int type = this.choice.getOrDefault(id, 0);
      int idx = old != null ? old.idx : this.participantsIndex(id);
      if (old != null) {
         old.remove();
      }
      Car c = new Car(id, idx, type);
      Location l = at.clone();
      l.setPitch(0);
      c.yaw = l.getYaw();
      c.stand = this.world.spawn(l, ArmorStand.class, s -> {
         s.setInvisible(true);
         s.setBasePlate(false);
         s.setPersistent(false);
         s.setSilent(true);
         s.setInvulnerable(true);
         s.setCollidable(false);
         s.setGravity(false);
         s.addScoreboardTag(ArcadeBot.TAG + "_car");
         attr(s, Attribute.SCALE, SEAT / 1.975);
         attr(s, Attribute.STEP_HEIGHT, STEP[type]);
      });
      this.build(c);
      c.stand.addPassenger(e);
      c.last = c.stand.getLocation();
      this.cars.put(id, c);
   }

   static void attr(LivingEntity e, Attribute a, double v) {
      AttributeInstance in = e.getAttribute(a);
      if (in != null) {
         in.setBaseValue(v);
      }
   }

   /** Gövde ve tekerleri (ve paketsiz oyuncular için blok yedeğini) oluştur. */
   void build(Car c) {
      for (Entity p : c.parts()) {
         p.remove();
      }
      c.fallback.clear();
      Location l = c.stand.getLocation();
      Color paint = PAINT[c.idx % PAINT.length];
      int t = c.type;
      c.body = this.world.spawn(l, ItemDisplay.class, d -> {
         ItemStack it = new ItemStack(Material.LEATHER_HORSE_ARMOR);
         it.editMeta(m -> {
            m.setItemModel(new NamespacedKey("pisanarcade", "car_" + KEYS[t]));
            if (m instanceof LeatherArmorMeta lm) {
               lm.setColor(paint);
            }
         });
         d.setItemStack(it);
         this.prep(d);
      });
      for (int w = 0; w < 4; w++) {
         c.wheels[w] = this.world.spawn(l, ItemDisplay.class, d -> {
            ItemStack it = new ItemStack(Material.BLACK_CONCRETE);
            it.editMeta(m -> m.setItemModel(new NamespacedKey("pisanarcade", "wheel_" + KEYS[t])));
            d.setItemStack(it);
            this.prep(d);
         });
      }
      // paketsiz yedek: renkli beton gövde, cam kabin, siyah tekerler
      float bodyH = t == 1 ? 0.55F : 0.42F;
      float bodyY = t == 1 ? 0.45F : 0.22F;
      c.fallback.add(this.blockPart(l, FALLBACK_BODY[c.idx % FALLBACK_BODY.length], 1.7F, bodyH, 3.0F, 0, bodyY, 0));
      c.fallback.add(this.blockPart(l, Material.GRAY_STAINED_GLASS, 1.4F, t == 1 ? 0.6F : 0.45F, 1.4F, 0, bodyY + bodyH, -0.1F));
      for (int w = 0; w < 4; w++) {
         float x = (w % 2 == 0 ? 1 : -1) * TRACK[t];
         float z = w < 2 ? AXLE_F[t] : AXLE_R[t];
         float s = 0.7F * WHEEL_SCALE[t];
         c.fallback.add(this.blockPart(l, Material.BLACK_CONCRETE, 0.3F, s, s, x, 0, z));
      }
      for (Entity p : c.parts()) {
         c.stand.addPassenger(p);
      }
      this.updateVisibility(c);
      this.pose(c, true);
   }

   void prep(Display d) {
      if (d instanceof ItemDisplay id) {
         id.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
      }
      d.setPersistent(false);
      d.setViewRange(3.0F);
      d.setTeleportDuration(2);
      d.setInterpolationDuration(2);
      d.setVisibleByDefault(false);
      d.addScoreboardTag(ArcadeBot.TAG + "_car");
   }

   BlockDisplay blockPart(Location l, Material m, float sx, float sy, float sz, float x, float y, float z) {
      BlockData data = m.createBlockData();
      return this.world.spawn(l, BlockDisplay.class, d -> {
         d.setBlock(data);
         this.prep(d);
         d.setTransformation(new Transformation(new Vector3f(x - sx / 2, y - SEAT, z - sz / 2), new AxisAngle4f(), new Vector3f(sx, sy, sz), new AxisAngle4f()));
      });
   }

   boolean has3d(Player p) {
      return PACK.test(p.getUniqueId());
   }

   void updateVisibility(Car c) {
      for (Player p : this.world.getPlayers()) {
         boolean m = this.has3d(p);
         if (c.body != null) {
            show(p, c.body, m);
         }
         for (ItemDisplay w : c.wheels) {
            if (w != null) {
               show(p, w, m);
            }
         }
         for (Display d : c.fallback) {
            show(p, d, !m);
         }
      }
   }

   void show(Player p, Entity e, boolean on) {
      if (on) {
         p.showEntity(this.plugin, e);
      } else {
         p.hideEntity(this.plugin, e);
      }
   }

   /** Gövde/tekerlerin dönüşünü ve tekerlerin dönme/direksiyon açısını güncelle. */
   void pose(Car c, boolean force) {
      int t = c.type;
      float y3 = c.yaw + 180.0F;
      if (c.body != null) {
         c.body.setRotation(y3, 0);
         Quaternionf lean = new Quaternionf().rotateZ((float)Math.toRadians(c.roll));
         c.body.setTransformation(new Transformation(new Vector3f(0, BODY_UP[t] - SEAT, 0), lean, new Vector3f(2, 2, 2), new Quaternionf()));
         c.body.setInterpolationDelay(0);
      }
      for (int w = 0; w < 4; w++) {
         ItemDisplay d = c.wheels[w];
         if (d == null) {
            continue;
         }
         d.setRotation(y3, 0);
         float x = (w % 2 == 0 ? 1 : -1) * TRACK[t];
         float z = w < 2 ? AXLE_F[t] : AXLE_R[t];
         float r = 0.3625F * WHEEL_SCALE[t];
         Quaternionf steer = new Quaternionf().rotateY(w < 2 ? (float)Math.toRadians(c.steerVis) : 0);
         Quaternionf spin = new Quaternionf().rotateX((float)c.spin);
         float s = WHEEL_SCALE[t];
         d.setTransformation(new Transformation(new Vector3f(x, r - SEAT, z), steer, new Vector3f(s, s, s), spin));
         d.setInterpolationDelay(0);
      }
      for (Display d : c.fallback) {
         d.setRotation(c.yaw, 0);
      }
   }

   void onOther(org.bukkit.event.Event e, Player p) {
      if (e instanceof org.bukkit.event.entity.EntityDismountEvent d && !this.finished.contains(p.getUniqueId())) {
         d.setCancelled(true);
      }
   }

   void onEntityDamage(EntityDamageEvent e) {
      e.setCancelled(true);
   }

   // ------------------------------------------------------------------ fizik
   void raceTick() {
      boolean picking = this.liveTicks < 160;
      for (UUID id : this.actors()) {
         if (this.finished.contains(id)) {
            continue;
         }
         Car c = this.cars.get(id);
         LivingEntity e = this.entity(id);
         if (c == null || !c.ok() || e == null || e.getVehicle() != c.stand) {
            if (this.liveTicks % 20 == 0) {
               this.mount(id, e == null ? this.respawnPoint(id) : e.getLocation());
            }
            continue;
         }
         Player p = this.player(id);
         if (picking && p != null) {
            int slot = p.getInventory().getHeldItemSlot();
            if (slot < 3 && slot != c.type) {
               c.type = slot;
               this.choice.put(id, slot);
               attr(c.stand, Attribute.STEP_HEIGHT, STEP[slot]);
               this.build(c);
               p.sendActionBar(net.kyori.adventure.text.Component.text(org.bukkit.ChatColor.stripColor(TYPE_NAMES[slot]) + " seçildi"));
               p.playSound(p.getLocation(), Sound.BLOCK_PISTON_EXTEND, 0.6F, 1.4F);
            }
         }
         int fwd = 0;
         double steer = 0;
         boolean hand = false;
         boolean sneak = false;
         if (p != null) {
            org.bukkit.Input in = p.getCurrentInput();
            fwd = in.isForward() ? 1 : in.isBackward() ? -1 : 0;
            steer = in.isLeft() ? 1 : in.isRight() ? -1 : 0;
            hand = in.isJump();
            sneak = in.isSneak();
            if (steer == 0 && !this.frozen()) {
               // fareyle sür: araba bakılan yöne döner
               double diff = wrap(p.getLocation().getYaw() - c.yaw);
               if (Math.abs(diff) > 1.5 && Math.abs(diff) < 150) {
                  steer = -Math.signum(diff) * Math.min(1.0, Math.abs(diff) / 20.0);
               }
            }
         } else {
            ArcadeBot b = this.bot(id);
            if (b != null) {
               double[] ai = this.drive(b, c);
               fwd = (int)ai[0];
               steer = ai[1];
               hand = ai[2] == 1;
            }
         }
         if (sneak && !this.frozen()) {
            if (++c.sneak == 20) {
               c.sneak = 0;
               this.reset(id);
               continue;
            }
         } else {
            c.sneak = 0;
         }
         this.physics(c, this.frozen() ? 0 : fwd, steer, hand && !this.frozen());
         if (c.stand.getLocation().getY() < BASE_Y - 3) {
            this.reset(id);
         }
      }
      this.bumps();
      if (this.liveTicks % 20 == 0) {
         for (Car c : this.cars.values()) {
            if (c.ok()) {
               this.updateVisibility(c);
            }
         }
      }
   }

   void physics(Car c, int fwd, double steer, boolean hand) {
      int t = c.type;
      Location l = c.stand.getLocation();
      Material under = l.clone().subtract(0, 0.3, 0).getBlock().getType();
      if (under == Material.AIR) {
         under = l.clone().subtract(0, 1.2, 0).getBlock().getType();
      }
      boolean onRoad = this.road.contains(under) || under == Material.AIR || under == Material.SMOOTH_RED_SANDSTONE || under == Material.RED_SANDSTONE_SLAB;
      boolean slip = this.slippery.contains(under);
      if (under == Material.MAGENTA_GLAZED_TERRACOTTA && c.boost < 10) {
         c.boost = 30;
         if (this.player(c.id) != null) {
            this.player(c.id).playSound(l, Sound.ENTITY_FIREWORK_ROCKET_LAUNCH, 0.8F, 1.2F);
         }
      }
      double max = MAX[t] * (onRoad ? 1.0 : OFFROAD[t]);
      if (this.map == 1 && t == 0) {
         max *= 0.9; // spor araba toprakta zorlanır
      }
      if (c.boost > 0) {
         max *= 1.45;
         c.boost--;
      }
      if (c.slow > 0) {
         c.slow--;
      }
      // hız
      if (fwd > 0) {
         if (c.speed < max) {
            c.speed = Math.min(max, c.speed + ACCEL[t] * (c.boost > 0 ? 2.5 : 1) * (1.15 - 0.5 * Math.max(0, c.speed) / MAX[t]));
         } else {
            c.speed = Math.max(max, c.speed - 0.03);
         }
      } else if (fwd < 0) {
         c.speed = c.speed > 0.02 ? c.speed - 0.07 : Math.max(-0.35, c.speed - 0.02);
      } else {
         c.speed *= 0.982;
         if (c.speed > max) {
            c.speed = Math.max(max, c.speed - 0.03);
         }
         if (Math.abs(c.speed) < 0.01) {
            c.speed = 0;
         }
      }
      if (hand) {
         c.speed *= 0.975;
      }
      // direksiyon
      double turnF = Math.min(1.0, Math.abs(c.speed) / 0.35) * (c.speed >= 0 ? 1 : -1);
      double turn = steer * TURN[t] * turnF * (hand ? 1.6 : 1.0) * (1.0 - 0.25 * Math.max(0, c.speed) / MAX[t]);
      c.yaw -= (float)turn;
      c.steerVis += (float)((steer * 24 - c.steerVis) * 0.4);
      c.roll += (float)((-steer * Math.min(1, Math.abs(c.speed)) * 4 - c.roll) * 0.3);
      double rad = Math.toRadians(c.yaw);
      Vector dir = new Vector(-Math.sin(rad), 0, Math.cos(rad));
      Vector want = dir.clone().multiply(c.speed);
      double grip = GRIP[t] * (hand ? 0.22 : 1.0) * (slip ? 0.45 : 1.0);
      Vector hv = c.vel.clone().setY(0);
      hv.add(want.clone().subtract(hv).multiply(grip));
      // hareket: fizik motoru yerine elle (uzaktaki varlıklar sunucuda tiklenmeyebilir)
      double feet = l.getY();
      double nx = l.getX() + hv.getX();
      double nz = l.getZ() + hv.getZ();
      double step = STEP[t];
      double g = this.probe(nx, nz, feet, step, dir);
      if (Double.isInfinite(g) && g > 0) {
         double gx = this.probe(nx, l.getZ(), feet, step, dir);
         double gz = this.probe(l.getX(), nz, feet, step, dir);
         boolean okX = !(Double.isInfinite(gx) && gx > 0);
         boolean okZ = !(Double.isInfinite(gz) && gz > 0);
         if (okX && (!okZ || Math.abs(hv.getX()) >= Math.abs(hv.getZ()))) {
            nz = l.getZ();
            hv.setZ(0);
            g = gx;
         } else if (okZ) {
            nx = l.getX();
            hv.setX(0);
            g = gz;
         } else {
            nx = l.getX();
            nz = l.getZ();
            hv.zero();
            g = this.probe(nx, nz, feet, 0.0, null);
         }
         if (c.crashCd == 0 && Math.abs(c.speed) > 0.3) {
            c.crashCd = 8;
            this.world.playSound(l, Sound.ENTITY_IRON_GOLEM_DAMAGE, 0.5F, 1.5F);
            this.world.spawnParticle(Particle.CRIT, l.clone().add(dir.clone().multiply(1.4)).add(0, 0.6, 0), 8, 0.3, 0.3, 0.3, 0.1);
         }
         c.speed *= okX || okZ ? 0.8 : 0.25;
      }
      if (c.crashCd > 0) {
         c.crashCd--;
      }
      if (Double.isInfinite(g) && g > 0) {
         g = feet;
      }
      if (g > feet) {
         if (g - feet > 0.3 && c.speed > 0.55) {
            c.vy = 0.12 + c.speed * 0.12; // rampadan sıçra
         }
         feet = g;
      }
      if (c.vy > 0 || feet > g + 1e-3) {
         c.vy = (c.vy - 0.08) * 0.98;
         feet += c.vy;
         if (feet <= g) {
            if (c.vy < -0.5) {
               this.world.playSound(l, Sound.BLOCK_ANVIL_LAND, 0.3F, 1.6F);
            }
            feet = g;
            c.vy = 0;
         }
      }
      c.last = l;
      c.vel = hv;
      c.stand.teleport(new Location(this.world, nx, feet, nz, c.yaw, 0), io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS);
      // tekerlek dönüşü (görsel; adım başı sınırlı)
      double ds = c.speed / (0.3625 * WHEEL_SCALE[t]);
      c.spin = (c.spin + Math.max(-1.4, Math.min(1.4, ds))) % (Math.PI * 2);
      this.pose(c, false);
      // efektler
      double slipAng = hv.lengthSquared() > 0.04 ? hv.clone().normalize().angle(dir) : 0;
      if ((slipAng > 0.3 || hand && Math.abs(c.speed) > 0.4) && this.liveTicks % 2 == 0) {
         Location rear = l.clone().subtract(dir.clone().multiply(1.0)).add(0, 0.1, 0);
         if (this.map == 1 || !onRoad) {
            this.world.spawnParticle(Particle.BLOCK, rear, 6, 0.5, 0.1, 0.5, 0, under == Material.AIR ? Material.DIRT.createBlockData() : under.createBlockData());
         } else {
            this.world.spawnParticle(Particle.CLOUD, rear, 2, 0.4, 0.05, 0.4, 0.01);
         }
      }
      if (c.boost > 0 && this.liveTicks % 2 == 0) {
         this.world.spawnParticle(Particle.FLAME, l.clone().subtract(dir.clone().multiply(1.6)).add(0, 0.3, 0), 3, 0.2, 0.05, 0.2, 0.01);
      }
      Player p = this.player(c.id);
      if (p != null && this.liveTicks % 4 == 0 && Math.abs(c.speed) > 0.05) {
         p.playSound(l, Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.12F, (float)Math.min(2.0, 0.5 + Math.abs(c.speed) / MAX[t] * 1.3));
      }
   }

   /**
    * Yeni konumda zemin yüksekliği: +sonsuz = duvar (geçilemez), -sonsuz = boşluk. Merkez ve burun noktası denenir.
    */
   double probe(double x, double z, double feet, double step, Vector dir) {
      double g = this.ground(x, z, feet, step);
      if (dir != null && !(Double.isInfinite(g) && g > 0)) {
         double f = this.ground(x + dir.getX() * 1.15, z + dir.getZ() * 1.15, feet, step);
         if (Double.isInfinite(f) && f > 0) {
            return f;
         }
      }
      return g;
   }

   double ground(double x, double z, double feet, double step) {
      int fx = (int)Math.floor(x);
      int fz = (int)Math.floor(z);
      int top = (int)Math.floor(feet + Math.max(step, 0.01) + 1.0);
      for (int by = top; by >= (int)Math.floor(feet) - 5; by--) {
         org.bukkit.block.Block b = this.world.getBlockAt(fx, by, fz);
         if (b.isPassable()) {
            continue;
         }
         double t = b.getBoundingBox().getMaxY();
         if (b.getType() == Material.BARRIER) {
            t = by + 1;
         }
         if (t > feet + step + 1e-6) {
            if (by - feet >= 1.4) {
               continue; // başın üstündeki blok (tavan/yaprak)
            }
            return Double.POSITIVE_INFINITY;
         }
         return t;
      }
      return Double.NEGATIVE_INFINITY;
   }

   @Override
   Location loc(UUID id) {
      Car c = this.cars.get(id);
      if (c != null && c.ok() && !this.finished.contains(id)) {
         return c.stand.getLocation();
      }
      return super.loc(id);
   }

   /** Arabalar birbirinin içinden geçmesin: yakınsa it. */
   void bumps() {
      List<Car> list = new ArrayList<>();
      for (Car c : this.cars.values()) {
         if (c.ok() && !this.finished.contains(c.id)) {
            list.add(c);
         }
      }
      for (int i = 0; i < list.size(); i++) {
         for (int j = i + 1; j < list.size(); j++) {
            Car a = list.get(i);
            Car b = list.get(j);
            Location la = a.stand.getLocation();
            Location lb = b.stand.getLocation();
            double dx = lb.getX() - la.getX();
            double dz = lb.getZ() - la.getZ();
            double d = Math.hypot(dx, dz);
            if (d < 1.8 && d > 1e-3 && Math.abs(la.getY() - lb.getY()) < 1.5) {
               Vector n = new Vector(dx / d, 0, dz / d).multiply((1.8 - d) * 0.25 + 0.05);
               a.vel.subtract(n);
               b.vel.add(n);
               a.speed *= 0.96;
               b.speed *= 0.96;
               if (this.liveTicks % 6 == 0) {
                  this.world.playSound(la, Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.3F, 1.6F);
               }
            }
         }
      }
   }

   /** Bot sürücü: önündeki kontrol noktasına yönel, keskin virajda yavaşla. */
   double[] drive(ArcadeBot b, Car c) {
      if (this.frozen()) {
         return new double[]{0, 0, 0};
      }
      Location l = c.stand.getLocation();
      // pist eğrisinde en yakın noktayı ileriye doğru izle
      int n = this.path.size();
      double best = 1e18;
      int bi = c.pi;
      for (int k = -6; k <= 45; k++) {
         int i = Math.floorMod(c.pi + k, n);
         double[] p = this.path.get(i);
         double d = sq(p[0] + this.center.getX() - l.getX()) + sq(p[1] + this.center.getZ() - l.getZ());
         if (d < best) {
            best = d;
            bi = i;
         }
      }
      if (best > 400) {
         for (int i = 0; i < n; i++) {
            double[] p = this.path.get(i);
            double d = sq(p[0] + this.center.getX() - l.getX()) + sq(p[1] + this.center.getZ() - l.getZ());
            if (d < best) {
               best = d;
               bi = i;
            }
         }
      }
      c.pi = bi;
      int look = (int)(5 + Math.max(0, c.speed) * 7);
      double[] tp = this.path.get((bi + look) % n);
      double lane = ((b.id.hashCode() >>> 5) % 5 - 2) * 0.6;
      double[] tq = this.path.get((bi + look + 2) % n);
      double tx = tq[0] - tp[0];
      double tz = tq[1] - tp[1];
      double tl = Math.max(1e-6, Math.hypot(tx, tz));
      double gx = tp[0] + 0.5 - tz / tl * lane + this.center.getX();
      double gz = tp[1] + 0.5 + tx / tl * lane + this.center.getZ();
      double want = Math.toDegrees(Math.atan2(-(gx - l.getX()), gz - l.getZ()));
      double diff = wrap(want - c.yaw);
      double steer = Math.max(-1, Math.min(1, -diff / 12.0));
      // ilerideki virajın keskinliğine göre hız sınırı
      double[] far = this.path.get((bi + 22) % n);
      double[] mid = this.path.get((bi + 6) % n);
      double a1 = Math.atan2(mid[1] - this.path.get(bi)[1], mid[0] - this.path.get(bi)[0]);
      double a2 = Math.atan2(far[1] - mid[1], far[0] - mid[0]);
      double bend = Math.abs(Math.toDegrees(wrapRad(a2 - a1)));
      double skillF = 0.84 + b.skill * 0.07 + ((b.id.hashCode() >>> 3) & 3) * 0.012;
      double cap = MAX[c.type] * skillF * Math.max(0.5, 1 - bend / 110.0) * (c.boost > 0 ? 1.45 : 1);
      int fwd = c.speed < cap ? 1 : 0;
      boolean hand = false;
      if (c.speed > cap + 0.12) {
         fwd = -1;
         hand = c.type == 2 && b.skill >= 1 && bend > 45;
      }
      if (Math.abs(diff) > 60 && c.speed > 0.5) {
         fwd = -1;
      }
      // takıldıysa geri çık
      Location last = c.last;
      if (b.data == null) {
         b.data = 0;
      }
      int stuck = (Integer)b.data;
      if (c.speed > 0.05 && l.distanceSquared(last) < 0.0009) {
         stuck++;
      } else if (stuck > 0 && c.speed > 0.2) {
         stuck = 0;
      }
      if (Math.abs(c.speed) < 0.03 && !this.frozen()) {
         stuck++;
      }
      if (stuck > 60) {
         stuck = 0;
         this.reset(b.id);
      }
      b.data = stuck;
      return new double[]{fwd, steer, hand ? 1 : 0};
   }

   static double sq(double v) {
      return v * v;
   }

   static double wrapRad(double a) {
      while (a > Math.PI) {
         a -= Math.PI * 2;
      }
      while (a < -Math.PI) {
         a += Math.PI * 2;
      }
      return a;
   }

   static double wrap(double a) {
      a %= 360;
      if (a > 180) {
         a -= 360;
      }
      if (a < -180) {
         a += 360;
      }
      return a;
   }

   String actionBar(Player p) {
      Car c = this.cars.get(p.getUniqueId());
      String sp = c == null ? "" : "§f§l" + kmh(Math.abs(c.speed)) + " §7km/h " + (c.boost > 0 ? "§d§lTURBO " : "") + "§8• ";
      if (this.liveTicks < 160 && c != null) {
         return "§7Araban: " + TYPE_NAMES[c.type] + " §8• §7değiştirmek için §f1/2/3";
      }
      return sp + super.actionBar(p);
   }

   void afterDone(UUID id) {
      Car c = this.cars.remove(id);
      if (c != null) {
         c.remove();
      }
   }

   void cleanup() {
      for (Car c : this.cars.values()) {
         c.remove();
      }
      this.cars.clear();
   }
}
