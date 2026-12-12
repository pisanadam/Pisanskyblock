package com.pisan.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.attribute.Attribute;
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
 * Roket Lig: takımlar roketli arabalarla dev topu rakip kaleye sokar. W/S gaz-fren, fare ya da A/D direksiyon,
 * Boşluk zıpla (havada tekrar = takla), Shift turbo. Turbo pedlerden dolar; turbolu çarpışma rakibi patlatır.
 * Top ve arabalar elle hesaplanan fizikle hareket eder (bloklara değil sahanın ölçülerine göre).
 */
final class RocketGame extends BotGame {
   // saha (merkeze göre)
   static final int L = 34;
   static final int W = 22;
   static final int GOAL_W = 6;
   static final int GOAL_H = 6;
   static final int GOAL_D = 5;
   static final int CEIL = 16;
   static final int GOALS = 0; // 0 = süre sonunda çok gol atan kazanır
   // top
   static final double BR = 1.6;
   static final double B_GRAV = 0.042;
   static final double B_MAX = 2.0;
   // araba
   static final double CR = 1.15;
   static final double MAX = 1.05;
   static final double BOOST_MAX = 1.75;
   static final double SUPER = 1.45;
   static final double ACCEL = 0.034;
   static final double TURN = 4.6;
   static final double GRIP = 0.42;
   static final int T = 0; // spor araba modeli
   static final Color[] PAINT = {Color.fromRGB(235, 70, 20), Color.fromRGB(30, 100, 240)};
   static final Material[] FALLBACK = {Material.ORANGE_CONCRETE, Material.BLUE_CONCRETE};
   static final double[][] PADS = {{-L + 4, -W + 4}, {-L + 4, W - 4}, {L - 4, -W + 4}, {L - 4, W - 4}, {0, -W + 3}, {0, W - 3}};

   final class Car {
      final UUID id;
      final int team;
      ArmorStand stand;
      ItemDisplay body;
      final ItemDisplay[] wheels = new ItemDisplay[4];
      final List<Display> fallback = new ArrayList<>();
      double x;
      double y;
      double z;
      float yaw;
      double speed;
      Vector vel = new Vector();
      double vy;
      boolean ground = true;
      int jumps;
      boolean lastJump;
      double boost = 33;
      int demo;
      int flip;
      double spin;
      float steerVis;
      float roll;
      float pitchVis;
      int stuck;

      Car(UUID id, int team) {
         this.id = id;
         this.team = team;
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
            RocketGame.this.eject(this.stand);
            this.stand.remove();
            this.stand = null;
         }
      }

      boolean ok() {
         return this.stand != null && this.stand.isValid();
      }

      Vector dir() {
         double rad = Math.toRadians(this.yaw);
         return new Vector(-Math.sin(rad), 0, Math.cos(rad));
      }
   }

   final Map<UUID, Car> cars = new HashMap<>();
   final int[] padCd = new int[PADS.length];
   final UUID[] lastTouch = new UUID[2];
   ItemDisplay ballPlain;
   Model3D ballModel;
   Quaternionf ballRot = new Quaternionf();
   Vector bpos = new Vector();
   Vector bvel = new Vector();
   int pause;
   int freeze;
   boolean overtime;
   double floorY;

   RocketGame(Arcade a, ArcadeMode m, int s) {
      super(a, m, s);
   }

   int radius() {
      return L + GOAL_D + 6;
   }

   int minY() {
      return BASE_Y - 8;
   }

   int maxY() {
      return BASE_Y + CEIL + 12;
   }

   int limit() {
      return this.overtime ? 0 : 300;
   }

   boolean scoreGame() {
      return true;
   }

   String scoreName() {
      return "Gol";
   }

   Location spectateSpot() {
      Location l = this.at(0, BASE_Y + 30, -W - 8);
      l.setPitch(45);
      return l;
   }

   // ------------------------------------------------------------------ saha
   void buildMap() {
      this.floorY = BASE_Y + 1;
      for (int x = -L - GOAL_D - 1; x <= L + GOAL_D + 1; x++) {
         for (int z = -W - 1; z <= W + 1; z++) {
            boolean inField = Math.abs(x) <= L && Math.abs(z) <= W;
            boolean inGoal = Math.abs(x) > L && Math.abs(x) <= L + GOAL_D && Math.abs(z) <= GOAL_W;
            if (inField) {
               boolean line = x == 0 || Math.abs(x) == L || x * x + z * z >= 42 && x * x + z * z <= 50
                  || Math.abs(x) == L - 8 && Math.abs(z) <= GOAL_W + 4 || Math.abs(z) == GOAL_W + 4 && Math.abs(x) >= L - 8;
               Material m = line ? Material.WHITE_CONCRETE
                  : x < 0 ? ((x / 4 & 1) == 0 ? Material.ORANGE_TERRACOTTA : Material.BROWN_TERRACOTTA)
                  : ((x / 4 & 1) == 0 ? Material.LIGHT_BLUE_TERRACOTTA : Material.CYAN_TERRACOTTA);
               this.set(x, BASE_Y, z, m);
            } else if (inGoal) {
               this.set(x, BASE_Y, z, x < 0 ? Material.ORANGE_CONCRETE : Material.BLUE_CONCRETE);
               for (int y = 1; y <= GOAL_H; y++) {
                  if (Math.abs(x) == L + GOAL_D || Math.abs(z) == GOAL_W) {
                     this.set(x, BASE_Y + y, z, x < 0 ? Material.ORANGE_STAINED_GLASS : Material.BLUE_STAINED_GLASS);
                  }
               }
               this.set(x, BASE_Y + GOAL_H + 1, z, Material.WHITE_STAINED_GLASS);
            }
         }
      }
      // yan duvarlar ve arka duvarlar (cam), üstte görünmez tavan
      for (int x = -L - 1; x <= L + 1; x++) {
         for (int y = 1; y <= CEIL; y++) {
            Material m = y <= 2 ? Material.WHITE_CONCRETE : y <= 10 ? Material.LIGHT_GRAY_STAINED_GLASS : Material.BARRIER;
            this.set(x, BASE_Y + y, -W - 1, m);
            this.set(x, BASE_Y + y, W + 1, m);
         }
      }
      for (int s = -1; s <= 1; s += 2) {
         int gx = s * (L + 1);
         for (int z = -W - 1; z <= W + 1; z++) {
            for (int y = 1; y <= CEIL; y++) {
               boolean mouth = Math.abs(z) < GOAL_W && y <= GOAL_H;
               if (mouth) {
                  continue;
               }
               boolean frame = Math.abs(z) == GOAL_W && y <= GOAL_H + 1 || y == GOAL_H + 1 && Math.abs(z) <= GOAL_W;
               Material m = frame ? (s < 0 ? Material.ORANGE_CONCRETE : Material.BLUE_CONCRETE)
                  : y <= 2 ? Material.WHITE_CONCRETE : y <= 10 ? Material.LIGHT_GRAY_STAINED_GLASS : Material.BARRIER;
               this.set(gx, BASE_Y + y, z, m);
            }
         }
      }
      for (int x = -L; x <= L; x++) {
         for (int z = -W; z <= W; z++) {
            if (((x + z) & 7) == 0) {
               this.set(x, BASE_Y + CEIL + 1, z, Material.BARRIER);
            }
         }
      }
      // köşelerde ışık, turbo pedleri
      for (int sx = -1; sx <= 1; sx += 2) {
         for (int sz = -1; sz <= 1; sz += 2) {
            this.set(sx * (L + 1), BASE_Y + 11, sz * (W + 1), Material.SEA_LANTERN);
         }
      }
      for (double[] p : PADS) {
         int px = (int)p[0];
         int pz = (int)p[1];
         for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
               this.set(px + dx, BASE_Y, pz + dz, dx == 0 && dz == 0 ? Material.GLOWSTONE : Material.YELLOW_CONCRETE);
            }
         }
      }
   }

   Location spawn(int i, int n, UUID id) {
      int t = Math.max(0, Math.min(1, this.teamOf(id)));
      int k = this.indexInTeam(id);
      double[][] spots = {{-L + 8, 0}, {-L + 12, -10}, {-L + 12, 10}, {-L + 3, 0}};
      double[] s = spots[k % spots.length];
      double sx = t == 0 ? s[0] : -s[0];
      Location l = this.at(sx + 0.5, BASE_Y + 1, s[1] + 0.5);
      l.setYaw(t == 0 ? -90 : 90);
      return l;
   }

   int indexInTeam(UUID id) {
      int t = this.teamOf(id);
      int k = 0;
      for (UUID o : this.participants) {
         if (o.equals(id)) {
            return k;
         }
         if (this.teamOf(o) == t) {
            k++;
         }
      }
      return k;
   }

   // ------------------------------------------------------------------ akış
   void start() {
      this.holdChunks();
      this.message("§9§lRoket Lig! §7Topu rakip kaleye sok. §fW/S §7gaz/fren, §ffare ya da A/D §7direksiyon, §fBoşluk §7zıpla (havada tekrar = takla), §fShift §7turbo.");
      this.message("§7Sarı pedler turbo doldurur. §cTurboyla rakibe çarpmak onu patlatır!");
      for (UUID id : this.actors()) {
         this.mount(id);
      }
      this.kickoff(true);
   }

   final List<long[]> tickets = new ArrayList<>();

   void holdChunks() {
      int r = this.radius() + 8;
      for (int x = (this.center.getBlockX() - r) >> 4; x <= (this.center.getBlockX() + r) >> 4; x++) {
         for (int z = (this.center.getBlockZ() - r) >> 4; z <= (this.center.getBlockZ() + r) >> 4; z++) {
            this.world.addPluginChunkTicket(x, z, this.plugin);
            this.tickets.add(new long[]{x, z});
         }
      }
   }

   void kickoff(boolean first) {
      this.bpos = this.at(0.5, this.floorY + BR + (first ? 0 : 4), 0.5).toVector();
      this.bvel = new Vector();
      this.lastTouch[0] = null;
      this.lastTouch[1] = null;
      if (this.ballPlain == null || !this.ballPlain.isValid()) {
         this.spawnBall();
      }
      for (Car c : this.cars.values()) {
         this.place(c, this.spawn(0, 0, c.id));
         c.boost = Math.max(c.boost, 33);
         c.demo = 0;
      }
      this.freeze = 60;
      for (int i = 3; i >= 1; i--) {
         int n = i;
         this.later((3 - i) * 20, () -> {
            this.title("§e§l" + n, this.teamName(0) + " §f" + this.teamScore(0) + " §7- §f" + this.teamScore(1) + " " + this.teamName(1));
            this.sound(Sound.BLOCK_NOTE_BLOCK_PLING, 1.0F);
         });
      }
      this.later(60, () -> {
         this.title("§a§lBAŞLA!", this.overtime ? "§6Uzatma: altın gol" : "");
         this.sound(Sound.BLOCK_NOTE_BLOCK_PLING, 2.0F);
      });
   }

   void spawnBall() {
      Location c = this.at(0.5, this.floorY + BR, 0.5);
      this.ballPlain = this.world.spawn(c, ItemDisplay.class, d -> {
         d.setItemStack(new ItemStack(Material.SLIME_BLOCK));
         d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
         d.setTransformation(new Transformation(new Vector3f(), new Quaternionf(), new Vector3f(2.7F, 2.7F, 2.7F), new Quaternionf()));
         d.setPersistent(false);
         d.setTeleportDuration(1);
         d.setViewRange(4.0F);
         d.setBrightness(Model3D.bright());
      });
      this.ballModel = Model3D.attach(this, this.ballPlain, c, "ball", null, 4.65F, 0, 0);
      this.ballModel.pack.setViewRange(4.0F);
      this.ballModel.pack.setTeleportDuration(1);
      this.ballModel.interp(1);
      this.ballRot = new Quaternionf();
   }

   void mount(UUID id) {
      LivingEntity e = this.entity(id);
      if (e == null) {
         return;
      }
      Car old = this.cars.remove(id);
      if (old != null) {
         old.remove();
      }
      Car c = new Car(id, Math.max(0, Math.min(1, this.teamOf(id))));
      Location l = this.spawn(0, 0, id);
      c.stand = this.world.spawn(l, ArmorStand.class, s -> {
         s.setInvisible(true);
         s.setBasePlate(false);
         s.setPersistent(false);
         s.setSilent(true);
         s.setInvulnerable(true);
         s.setCollidable(false);
         s.setGravity(false);
         s.addScoreboardTag(ArcadeBot.TAG + "_car");
         CarRaceGame.attr(s, Attribute.SCALE, CarRaceGame.SEAT / 1.975);
      });
      this.build(c);
      this.place(c, l);
      if (e.isInsideVehicle()) {
         e.leaveVehicle();
      }
      e.teleport(l);
      c.stand.addPassenger(e);
      this.cars.put(id, c);
      Player p = this.player(id);
      if (p != null) {
         p.getInventory().clear();
         p.getInventory().setItem(0, named(Material.FIREWORK_ROCKET, "§6§lTURBO §7[Shift]", "§7Sarı pedler turbo doldurur", "§7Turboyla rakibe çarp: patlar!"));
         p.getInventory().setItem(1, named(Material.SLIME_BALL, "§a§lZIPLA §7[Boşluk]", "§7Havada tekrar bas: takla atar,", "§7topa sert vurursun."));
      }
   }

   void place(Car c, Location l) {
      c.x = l.getX();
      c.y = this.floorY;
      c.z = l.getZ();
      c.yaw = l.getYaw();
      c.speed = 0;
      c.vel = new Vector();
      c.vy = 0;
      c.ground = true;
      c.jumps = 0;
      c.flip = 0;
      if (c.ok()) {
         c.stand.teleport(new Location(this.world, c.x, c.y, c.z, c.yaw, 0), io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS);
         this.pose(c);
      }
   }

   void build(Car c) {
      for (Entity p : c.parts()) {
         p.remove();
      }
      c.fallback.clear();
      Location l = c.stand.getLocation();
      Color paint = PAINT[c.team];
      c.body = this.world.spawn(l, ItemDisplay.class, d -> {
         ItemStack it = new ItemStack(Material.LEATHER_HORSE_ARMOR);
         it.editMeta(m -> {
            m.setItemModel(new NamespacedKey("pisanarcade", "car_" + CarRaceGame.KEYS[T]));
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
            it.editMeta(m -> m.setItemModel(new NamespacedKey("pisanarcade", "wheel_" + CarRaceGame.KEYS[T])));
            d.setItemStack(it);
            this.prep(d);
         });
      }
      c.fallback.add(this.blockPart(l, FALLBACK[c.team], 1.7F, 0.42F, 3.0F, 0, 0.22F, 0));
      c.fallback.add(this.blockPart(l, Material.GRAY_STAINED_GLASS, 1.4F, 0.45F, 1.4F, 0, 0.64F, -0.1F));
      for (int w = 0; w < 4; w++) {
         float x = (w % 2 == 0 ? 1 : -1) * CarRaceGame.TRACK[T];
         float z = w < 2 ? CarRaceGame.AXLE_F[T] : CarRaceGame.AXLE_R[T];
         c.fallback.add(this.blockPart(l, Material.BLACK_CONCRETE, 0.3F, 0.7F, 0.7F, x, 0, z));
      }
      for (Entity p : c.parts()) {
         c.stand.addPassenger(p);
      }
      this.updateVisibility(c);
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
         d.setTransformation(new Transformation(new Vector3f(x - sx / 2, y - CarRaceGame.SEAT, z - sz / 2), new AxisAngle4f(), new Vector3f(sx, sy, sz), new AxisAngle4f()));
      });
   }

   void updateVisibility(Car c) {
      for (Player p : this.world.getPlayers()) {
         boolean m = Model3D.PACK.test(p.getUniqueId());
         if (c.body != null) {
            this.show(p, c.body, m);
         }
         for (ItemDisplay w : c.wheels) {
            if (w != null) {
               this.show(p, w, m);
            }
         }
         for (Display d : c.fallback) {
            this.show(p, d, !m);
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

   void pose(Car c) {
      float y3 = c.yaw + 180.0F;
      Quaternionf tilt = new Quaternionf().rotateZ((float)Math.toRadians(c.roll)).rotateX((float)Math.toRadians(c.pitchVis));
      if (c.body != null) {
         c.body.setRotation(y3, 0);
         c.body.setTransformation(new Transformation(new Vector3f(0, CarRaceGame.BODY_UP[T] - CarRaceGame.SEAT, 0), tilt, new Vector3f(2, 2, 2), new Quaternionf()));
         c.body.setInterpolationDelay(0);
      }
      for (int w = 0; w < 4; w++) {
         ItemDisplay d = c.wheels[w];
         if (d == null) {
            continue;
         }
         d.setRotation(y3, 0);
         float x = (w % 2 == 0 ? 1 : -1) * CarRaceGame.TRACK[T];
         float z = w < 2 ? CarRaceGame.AXLE_F[T] : CarRaceGame.AXLE_R[T];
         float r = 0.3625F * CarRaceGame.WHEEL_SCALE[T];
         Quaternionf steer = new Quaternionf().rotateY(w < 2 ? (float)Math.toRadians(c.steerVis) : 0);
         Quaternionf spin = new Quaternionf().rotateX((float)c.spin);
         Vector3f pos = new Vector3f(x, r - CarRaceGame.SEAT, z);
         if (c.flip > 0) {
            pos.add(0, (float)Math.sin(Math.toRadians(c.pitchVis)) * z * 0.5F, 0);
         }
         d.setTransformation(new Transformation(pos, steer, new Vector3f(1, 1, 1), spin));
         d.setInterpolationDelay(0);
      }
      for (Display d : c.fallback) {
         d.setRotation(c.yaw, 0);
      }
   }

   void onOther(org.bukkit.event.Event e, Player p) {
      if (e instanceof org.bukkit.event.entity.EntityDismountEvent d) {
         d.setCancelled(true);
      }
   }

   void onEntityDamage(EntityDamageEvent e) {
      e.setCancelled(true);
   }

   // ------------------------------------------------------------------ tik
   void tickGame() {
      if (this.freeze > 0) {
         this.freeze--;
      }
      this.cars.entrySet().removeIf(en -> {
         if (this.alive.contains(en.getKey()) && this.entity(en.getKey()) != null) {
            return false;
         }
         en.getValue().remove();
         return true;
      });
      for (int i = 0; i < this.padCd.length; i++) {
         if (this.padCd[i] > 0 && --this.padCd[i] == 0) {
            Location pl = this.at(PADS[i][0] + 0.5, BASE_Y + 1.2, PADS[i][1] + 0.5);
            this.world.spawnParticle(Particle.WAX_ON, pl, 12, 0.6, 0.2, 0.6, 0.0);
         }
      }
      for (UUID id : this.actors()) {
         Car c = this.cars.get(id);
         LivingEntity e = this.entity(id);
         if (c == null || !c.ok() || e == null || e.getVehicle() != c.stand) {
            if (this.liveTicks % 20 == 0) {
               this.mount(id);
            }
            continue;
         }
         if (c.demo > 0) {
            if (--c.demo == 0) {
               this.place(c, this.spawn(0, 0, id));
               c.boost = 33;
               this.world.spawnParticle(Particle.CLOUD, c.stand.getLocation().add(0, 0.6, 0), 20, 0.6, 0.4, 0.6, 0.02);
            }
            continue;
         }
         int fwd = 0;
         double steer = 0;
         boolean jump = false;
         boolean boost = false;
         Player p = this.player(id);
         if (p != null) {
            org.bukkit.Input in = p.getCurrentInput();
            fwd = in.isForward() ? 1 : in.isBackward() ? -1 : 0;
            steer = in.isLeft() ? 1 : in.isRight() ? -1 : 0;
            jump = in.isJump();
            boost = in.isSneak();
            if (steer == 0) {
               double diff = CarRaceGame.wrap(p.getLocation().getYaw() - c.yaw);
               if (Math.abs(diff) > 1.5 && Math.abs(diff) < 150) {
                  steer = -Math.signum(diff) * Math.min(1.0, Math.abs(diff) / 18.0);
               }
            }
         } else {
            ArcadeBot b = this.bot(id);
            if (b != null) {
               double[] ai = this.drive(b, c);
               fwd = (int)ai[0];
               steer = ai[1];
               jump = ai[2] == 1;
               boost = ai[3] == 1;
            }
         }
         if (this.freeze > 0 || this.pause > 0) {
            fwd = 0;
            jump = false;
            boost = false;
            if (this.freeze > 0) {
               steer = 0;
            }
         }
         this.physics(c, fwd, steer, jump, boost);
      }
      this.bumps();
      if (this.pause > 0) {
         if (--this.pause == 0) {
            this.kickoff(false);
         }
      } else if (this.freeze == 0) {
         this.ballTick();
      }
      this.drawBall();
      if (this.liveTicks % 20 == 0) {
         for (Car c : this.cars.values()) {
            if (c.ok()) {
               this.updateVisibility(c);
            }
         }
      }
   }

   void physics(Car c, int fwd, double steer, boolean jump, boolean boostKey) {
      // turbo pedi
      if (c.ground) {
         for (int i = 0; i < PADS.length; i++) {
            if (this.padCd[i] == 0 && sq(c.x - this.cx(PADS[i][0] + 0.5)) + sq(c.z - this.cz(PADS[i][1] + 0.5)) < 4.0) {
               this.padCd[i] = 200;
               c.boost = 100;
               this.world.playSound(this.at(PADS[i][0], BASE_Y + 1, PADS[i][1]), Sound.ENTITY_PLAYER_LEVELUP, 0.6F, 1.8F);
            }
         }
      }
      boolean boosting = boostKey && c.boost > 0;
      if (boosting) {
         c.boost = Math.max(0, c.boost - 1.1);
      }
      // hız
      double cap = boosting ? BOOST_MAX : MAX;
      if (boosting) {
         c.speed = Math.min(BOOST_MAX, c.speed + ACCEL * 2.2);
      } else if (fwd > 0) {
         c.speed = c.speed < MAX ? Math.min(MAX, c.speed + ACCEL * (1.15 - 0.5 * Math.max(0, c.speed) / MAX)) : Math.max(MAX, c.speed - 0.02);
      } else if (fwd < 0) {
         c.speed = c.speed > 0.02 ? c.speed - 0.07 : Math.max(-0.5, c.speed - 0.025);
      } else {
         c.speed *= c.ground ? 0.985 : 0.998;
         if (c.speed > cap) {
            c.speed = Math.max(cap, c.speed - 0.02);
         }
         if (Math.abs(c.speed) < 0.01) {
            c.speed = 0;
         }
      }
      // direksiyon (havada da döner)
      double turnF = c.ground ? Math.min(1.0, Math.abs(c.speed) / 0.3) * (c.speed >= 0 ? 1 : -1) : 0.8;
      c.yaw -= (float)(steer * TURN * turnF * (1.0 - 0.3 * Math.max(0, c.speed) / BOOST_MAX));
      c.steerVis += (float)((steer * 24 - c.steerVis) * 0.4);
      c.roll += (float)((-steer * Math.min(1, Math.abs(c.speed)) * 4 - c.roll) * 0.3);
      Vector dir = c.dir();
      // zıplama + takla
      if (jump && !c.lastJump) {
         if (c.ground) {
            c.vy = 0.62;
            c.ground = false;
            c.jumps = 1;
            this.world.playSound(c.stand.getLocation(), Sound.ENTITY_SLIME_JUMP, 0.6F, 1.4F);
         } else if (c.jumps == 1) {
            c.jumps = 2;
            c.vy = Math.max(c.vy, 0.32);
            c.flip = 12;
            double fs = Math.max(0.55, Math.abs(c.speed) * 0.5 + 0.45) * (fwd < 0 ? -1 : 1);
            c.vel.add(dir.clone().multiply(fs));
            c.speed = Math.min(BOOST_MAX, c.speed + fs * 0.6);
            this.world.playSound(c.stand.getLocation(), Sound.ENTITY_PLAYER_ATTACK_SWEEP, 0.8F, 1.2F);
         }
      }
      c.lastJump = jump;
      if (c.flip > 0) {
         c.flip--;
         c.pitchVis = (12 - c.flip) * 30.0F;
      } else {
         c.pitchVis = 0;
      }
      // yatay hareket
      Vector want = dir.clone().multiply(c.speed);
      Vector hv = c.vel.clone().setY(0);
      double grip = c.ground ? GRIP : 0.04;
      hv.add(want.clone().subtract(hv).multiply(grip));
      if (boosting && !c.ground) {
         hv.add(dir.clone().multiply(0.05));
         c.vy += 0.045; // havada turbo hafif kaldırır
      }
      double nx = c.x + hv.getX();
      double nz = c.z + hv.getZ();
      // saha sınırları (kale ağzı açık)
      double lx = this.lx(nx);
      double lz = this.lz(nz);
      double limZ = W - 1.1;
      boolean mouth = Math.abs(lz) < GOAL_W - 1.2 && c.y < this.floorY + GOAL_H - 1.5;
      double limX = mouth ? L + GOAL_D - 2.0 : L - 1.1;
      if (Math.abs(lz) > limZ) {
         lz = Math.signum(lz) * limZ;
         hv.setZ(-hv.getZ() * 0.2);
         c.speed *= 0.85;
      }
      if (Math.abs(lx) > limX) {
         lx = Math.signum(lx) * limX;
         hv.setX(-hv.getX() * 0.2);
         c.speed *= 0.7;
      }
      if (Math.abs(this.lx(c.x)) > L - 1.1 && Math.abs(lz) > GOAL_W - 1.2) {
         // kale içinden yana kaçma
         lz = Math.signum(lz) * (GOAL_W - 1.2);
         hv.setZ(0);
      }
      nx = this.cx(lx);
      nz = this.cz(lz);
      // dikey
      if (!c.ground) {
         c.vy -= 0.06;
         c.vy *= 0.99;
         c.y += c.vy;
         if (c.y <= this.floorY) {
            c.y = this.floorY;
            c.vy = 0;
            c.ground = true;
            c.jumps = 0;
            c.flip = 0;
         }
         if (c.y > this.floorY + CEIL - 2) {
            c.y = this.floorY + CEIL - 2;
            c.vy = Math.min(0, c.vy);
         }
      }
      c.x = nx;
      c.z = nz;
      c.vel = hv;
      c.stand.teleport(new Location(this.world, c.x, c.y, c.z, c.yaw, 0), io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS);
      c.spin = (c.spin + Math.max(-1.4, Math.min(1.4, c.speed / 0.3625))) % (Math.PI * 2);
      this.pose(c);
      Location l = c.stand.getLocation();
      if (boosting && this.liveTicks % 1 == 0) {
         Location rear = l.clone().subtract(dir.clone().multiply(1.6 + Math.max(0, c.speed) * 3)).add(0, 0.4, 0);
         this.world.spawnParticle(Particle.FLAME, rear, 3, 0.15, 0.1, 0.15, 0.02);
         if (c.speed > SUPER) {
            this.world.spawnParticle(Particle.FIREWORK, rear, 1, 0.1, 0.1, 0.1, 0.01);
         }
      }
      Player p = this.player(c.id);
      if (p != null && this.liveTicks % 4 == 0 && Math.abs(c.speed) > 0.05) {
         p.playSound(l, Sound.BLOCK_NOTE_BLOCK_DIDGERIDOO, 0.12F, (float)Math.min(2.0, 0.5 + Math.abs(c.speed) / BOOST_MAX * 1.4));
      }
   }

   double lx(double wx) {
      return wx - this.center.getX();
   }

   double lz(double wz) {
      return wz - this.center.getZ();
   }

   double cx(double lx) {
      return lx + this.center.getX();
   }

   double cz(double lz) {
      return lz + this.center.getZ();
   }

   static double sq(double v) {
      return v * v;
   }

   /** Arabalar iç içe geçmesin; turbolu çarpışma rakibi patlatır. */
   void bumps() {
      List<Car> list = new ArrayList<>();
      for (Car c : this.cars.values()) {
         if (c.ok() && c.demo == 0 && this.alive.contains(c.id)) {
            list.add(c);
         }
      }
      for (int i = 0; i < list.size(); i++) {
         for (int j = i + 1; j < list.size(); j++) {
            Car a = list.get(i);
            Car b = list.get(j);
            double dx = b.x - a.x;
            double dz = b.z - a.z;
            double d = Math.hypot(dx, dz);
            if (d >= 2.0 || d < 1e-3 || Math.abs(a.y - b.y) > 1.6) {
               continue;
            }
            Vector n = new Vector(dx / d, 0, dz / d);
            if (a.team != b.team && this.pause == 0 && this.freeze == 0) {
               double av = a.vel.dot(n);
               double bv = -b.vel.dot(n);
               if (av > SUPER && av > bv) {
                  this.demolish(b, a);
                  continue;
               }
               if (bv > SUPER) {
                  this.demolish(a, b);
                  continue;
               }
            }
            Vector push = n.clone().multiply((2.0 - d) * 0.3 + 0.08);
            a.vel.subtract(push);
            b.vel.add(push);
            a.speed *= 0.95;
            b.speed *= 0.95;
            if (this.liveTicks % 6 == 0) {
               this.world.playSound(a.stand.getLocation(), Sound.ENTITY_ZOMBIE_ATTACK_IRON_DOOR, 0.3F, 1.6F);
            }
         }
      }
   }

   void demolish(Car victim, Car by) {
      Location l = victim.stand.getLocation().add(0, 0.6, 0);
      this.world.spawnParticle(Particle.EXPLOSION_EMITTER, l, 1);
      this.world.spawnParticle(Particle.FLAME, l, 30, 0.6, 0.5, 0.6, 0.08);
      this.world.playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 1.0F, 1.1F);
      if (Boolean.getBoolean("pisan.rldebug")) {
         this.plugin.getLogger().info("RL demo " + this.nameOf(by.id) + " t" + by.team + "/" + this.teamOf(by.id) + " -> " + this.nameOf(victim.id) + " t" + victim.team + "/" + this.teamOf(victim.id));
      }
      victim.demo = 60;
      victim.speed = 0;
      victim.vel = new Vector();
      // görünmeden bekle: sahanın altına taşı
      victim.y = this.floorY - 3;
      victim.stand.teleport(new Location(this.world, victim.x, victim.y, victim.z, victim.yaw, 0), io.papermc.paper.entity.TeleportFlag.EntityState.RETAIN_PASSENGERS);
      this.message("§c💥 " + this.coloredId(by.id) + " §7→ " + this.coloredId(victim.id) + " §7patlattı!");
   }

   // ------------------------------------------------------------------ top
   void ballTick() {
      Vector v = this.bvel;
      v.setY(v.getY() - B_GRAV);
      v.multiply(0.991);
      Vector p = this.bpos.add(v);
      double lx = this.lx(p.getX());
      double lz = this.lz(p.getZ());
      double fy = this.floorY + BR;
      if (p.getY() < fy) {
         p.setY(fy);
         if (v.getY() < -0.1) {
            v.setY(-v.getY() * 0.62);
            if (v.getY() > 0.25) {
               this.world.playSound(this.ballLoc(), Sound.BLOCK_SLIME_BLOCK_FALL, 0.8F, 0.8F);
            }
         } else {
            v.setY(0);
         }
         v.setX(v.getX() * 0.986);
         v.setZ(v.getZ() * 0.986);
      }
      double top = this.floorY + CEIL - BR;
      if (p.getY() > top) {
         p.setY(top);
         v.setY(-Math.abs(v.getY()) * 0.6);
      }
      boolean inGoalZ = Math.abs(lz) < GOAL_W - 0.3 && p.getY() < this.floorY + GOAL_H - 0.4;
      if (Math.abs(lx) > L - BR && !(inGoalZ && Math.abs(lz) < GOAL_W - BR * 0.6)) {
         if (Math.abs(lx) <= L + 0.5 || !inGoalZ) {
            lx = Math.signum(lx) * (L - BR);
            v.setX(-v.getX() * 0.5);
            this.wallHit(v);
         }
      }
      if (Math.abs(lx) > L) {
         // kale içinde
         double gz = GOAL_W - BR;
         if (Math.abs(lz) > gz) {
            lz = Math.signum(lz) * gz;
            v.setZ(-v.getZ() * 0.5);
         }
         double gtop = this.floorY + GOAL_H - BR;
         if (p.getY() > gtop) {
            p.setY(gtop);
            v.setY(-Math.abs(v.getY()) * 0.5);
         }
         if (Math.abs(lx) > L + GOAL_D - BR) {
            lx = Math.signum(lx) * (L + GOAL_D - BR);
            v.setX(-v.getX() * 0.3);
         }
      }
      if (Math.abs(lz) > W - BR) {
         lz = Math.signum(lz) * (W - BR);
         v.setZ(-v.getZ() * 0.55);
         this.wallHit(v);
      }
      p.setX(this.cx(lx));
      p.setZ(this.cz(lz));
      // arabalarla çarpışma
      for (Car c : this.cars.values()) {
         if (!c.ok() || c.demo > 0) {
            continue;
         }
         Vector cc = new Vector(c.x, c.y + 0.7, c.z);
         Vector d = p.clone().subtract(cc);
         double dist = d.length();
         double min = BR + CR;
         if (dist >= min || dist < 1e-4) {
            continue;
         }
         Vector n = d.multiply(1.0 / dist);
         Vector carV = c.vel.clone().setY(c.ground ? 0 : c.vy);
         double vn = v.clone().subtract(carV).dot(n);
         if (vn < 0) {
            double carN = Math.max(0, carV.dot(n));
            v.subtract(n.clone().multiply(vn * 1.3));
            v.add(n.clone().multiply(0.12 + carN * 0.38 + (c.flip > 0 ? 0.5 : 0)));
            if (c.ground && n.getY() < 0.5) {
               v.setY(v.getY() + 0.1 + carN * 0.08);
            }
            double sp = v.length();
            if (sp > B_MAX) {
               v.multiply(B_MAX / sp);
            }
            c.speed *= 0.9;
            this.lastTouch[c.team] = c.id;
            if (Boolean.getBoolean("pisan.rldebug")) {
               this.plugin.getLogger().info("RL dokunus team=" + c.team + " car=" + (int)this.lx(c.x) + "," + (int)this.lz(c.z) + " ball=" + (int)this.lx(p.getX()) + "," + (int)this.lz(p.getZ()) + " n=" + n + " v=" + v + " tick=" + this.liveTicks);
            }
            this.lastTouchTeam = c.team;
            float pitch = (float)Math.max(0.6, 1.6 - carN * 0.5);
            this.world.playSound(this.ballLoc(), Sound.BLOCK_SLIME_BLOCK_HIT, 1.0F, pitch);
            if (carN > 1.0) {
               this.world.playSound(this.ballLoc(), Sound.ENTITY_GENERIC_EXPLODE, 0.35F, 1.8F);
               this.world.spawnParticle(Particle.CRIT, this.ballLoc(), 16, 0.6, 0.6, 0.6, 0.3);
            }
         }
         p.copy(cc.add(n.multiply(min)));
         if (p.getY() < fy) {
            p.setY(fy);
         }
      }
      // gol
      double gx = this.lx(p.getX());
      if (Math.abs(gx) > L + BR * 0.9) {
         this.goal(gx > 0 ? 0 : 1);
      }
   }

   int lastTouchTeam = -1;

   void wallHit(Vector v) {
      if (v.length() > 0.5) {
         this.world.playSound(this.ballLoc(), Sound.BLOCK_SLIME_BLOCK_FALL, 0.8F, 1.0F);
      }
   }

   void goal(int scorer) {
      UUID by = this.lastTouch[scorer];
      Location bl = this.ballLoc();
      if (Boolean.getBoolean("pisan.rldebug")) {
         this.plugin.getLogger().info("RL gol t=" + scorer + " x=" + this.lx(bl.getX()) + " y=" + (bl.getY() - this.floorY) + " z=" + this.lz(bl.getZ()) + " v=" + this.bvel + " by=" + by + " tick=" + this.liveTicks);
      }
      if (by != null) {
         this.addScore(by, 1);
      } else {
         this.score.merge(new UUID(0, scorer), 1, Integer::sum);
         this.team.put(new UUID(0, scorer), scorer);
      }
      boolean own = by == null && this.lastTouchTeam == 1 - scorer;
      this.title("§6§lGOL!", (by != null ? this.coloredId(by) + " §7• " : own ? "§7Kendi kalesine! • " : "") + this.teamName(0) + " §f" + this.teamScore(0) + " §7- §f" + this.teamScore(1) + " " + this.teamName(1));
      this.sound(Sound.ENTITY_FIREWORK_ROCKET_LARGE_BLAST, 1.0F);
      this.world.spawnParticle(Particle.EXPLOSION_EMITTER, bl, 2, 1, 1, 1);
      this.firework(bl, scorer);
      this.firework(bl.clone().add(0, 3, 0), scorer);
      // patlama dalgası: yakındaki arabaları savur
      for (Car c : this.cars.values()) {
         double d = Math.hypot(c.x - bl.getX(), c.z - bl.getZ());
         if (d < 14 && d > 0.1) {
            c.vel.add(new Vector(c.x - bl.getX(), 0, c.z - bl.getZ()).multiply(1.0 / d * (14 - d) * 0.08));
            c.vy = 0.5;
            c.ground = false;
         }
      }
      this.bpos = this.at(0.5, this.floorY + 40, 0.5).toVector(); // topu sakla
      this.bvel = new Vector();
      this.pause = 70;
      if (this.overtime || GOALS > 0 && this.teamScore(scorer) >= GOALS) {
         this.later(40, () -> this.finish(scorer));
      }
   }

   Location ballLoc() {
      return this.bpos.toLocation(this.world);
   }

   void drawBall() {
      if (this.ballPlain == null || !this.ballPlain.isValid() || this.ballModel == null || !this.ballModel.pack.isValid()) {
         this.spawnBall();
      }
      Location l = this.ballLoc();
      this.ballPlain.teleport(l);
      Location ml = l.clone();
      ml.setYaw(180);
      this.ballModel.pack.teleport(ml);
      Vector v = this.bvel.clone().setY(0);
      double sp = v.length();
      if (sp > 0.02 && this.bpos.getY() < this.floorY + BR + 0.3) {
         Vector3f axis = new Vector3f((float)-v.getZ(), 0, (float)v.getX()).normalize().negate();
         this.ballRot.premul(new Quaternionf().rotateAxis((float)(sp / BR), axis));
      }
      if (this.liveTicks % 2 == 0) {
         this.ballModel.rotate(new Quaternionf(this.ballRot));
         this.ballPlain.setInterpolationDelay(0);
         this.ballPlain.setTransformation(new Transformation(new Vector3f(), new Quaternionf(this.ballRot), new Vector3f(2.7F, 2.7F, 2.7F), new Quaternionf()));
      }
      if (this.bvel.length() > 1.3 && this.pause == 0) {
         this.world.spawnParticle(Particle.FLAME, l, 2, 0.3, 0.3, 0.3, 0.0);
      }
   }

   // ------------------------------------------------------------------ bot
   /** {gaz, direksiyon, zıpla, turbo}. */
   double[] drive(ArcadeBot b, Car c) {
      int t = c.team;
      double atk = t == 0 ? 1 : -1; // hücum yönü (+x / -x)
      double bx = this.lx(this.bpos.getX());
      double bz = this.lz(this.bpos.getZ());
      double by = this.bpos.getY() - this.floorY;
      double mx = this.lx(c.x);
      double mz = this.lz(c.z);
      double lead = 4 + b.skill * 3;
      double px = bx + this.bvel.getX() * lead;
      double pz = bz + this.bvel.getZ() * lead;
      double tx;
      double tz;
      boolean keeper = this.indexInTeam(c.id) == 1 && this.teamSize(t) > 2;
      boolean ballOwnHalf = bx * atk < 0;
      if (keeper && !ballOwnHalf) {
         tx = -atk * (L - 6);
         tz = Math.max(-GOAL_W, Math.min(GOAL_W, bz * 0.4));
      } else {
         // topun arkasına geç: top ile rakip kale arasında dur
         double gx = atk * (L + 2);
         double dx = gx - px;
         double dz = -pz;
         double dl = Math.max(1e-3, Math.hypot(dx, dz));
         boolean behind = (px - mx) * atk > 1.0;
         double off = behind ? 0.3 : 4.0;
         tx = px - dx / dl * off;
         tz = pz - dz / dl * off;
         if (!behind && Math.abs(mz - pz) < 3) {
            tz += mz > pz ? 4 : -4; // topun yanından dolaş
         }
      }
      double want = Math.toDegrees(Math.atan2(-(tx - mx), tz - mz));
      double diff = CarRaceGame.wrap(want - c.yaw);
      double dist = Math.hypot(tx - mx, tz - mz);
      double steer = Math.max(-1, Math.min(1, -diff / 14.0));
      int fwd = 1;
      if (Math.abs(diff) > 120 && dist < 8) {
         fwd = -1;
         steer = -steer;
      }
      if (keeper && !ballOwnHalf && dist < 2.5) {
         fwd = 0;
      }
      double ballD = Math.hypot(bx - mx, bz - mz);
      boolean boost = c.ground && Math.abs(diff) < 20 && (dist > 18 || ballD < 10 && b.skill >= 1) && c.boost > 10;
      boolean jump = false;
      if (b.skill >= 1 && ballD < 4.5 && by > 2.6 && by < 6.5 && Math.abs(diff) < 40) {
         jump = c.ground || c.jumps == 1 && c.vy < 0.15;
      }
      // takılma
      if (Math.abs(c.speed) < 0.05 && this.freeze == 0 && this.pause == 0) {
         if (++c.stuck > 60) {
            c.stuck = 0;
            c.speed = -0.4;
         }
      } else {
         c.stuck = 0;
      }
      return new double[]{fwd, steer, jump ? 1 : 0, boost ? 1 : 0};
   }

   int teamSize(int t) {
      int n = 0;
      for (UUID id : this.participants) {
         if (this.teamOf(id) == t) {
            n++;
         }
      }
      return n;
   }

   @Override
   Location loc(UUID id) {
      Car c = this.cars.get(id);
      if (c != null && c.ok()) {
         return c.stand.getLocation();
      }
      return super.loc(id);
   }

   @Override
   void timeUp() {
      if (this.teamScore(0) == this.teamScore(1) && !this.overtime) {
         this.overtime = true;
         this.title("§6§lUZATMA!", "§7İlk gol kazanır");
         this.message("§6§lUZATMA! §7Skor eşit, ilk golü atan kazanır.");
         this.sound(Sound.EVENT_RAID_HORN, 1.0F);
         return;
      }
      super.timeUp();
   }

   String actionBar(Player p) {
      Car c = this.cars.get(p.getUniqueId());
      if (c == null) {
         return null;
      }
      if (c.demo > 0) {
         return "§c§lPATLADIN! §7" + (c.demo / 20 + 1) + " sn sonra dönüyorsun";
      }
      int n = (int)Math.round(c.boost / 10);
      String bar = (c.boost > 0 ? "§6" : "§8") + "▮".repeat(n) + "§8" + "▮".repeat(10 - n);
      String sp = Math.abs(c.speed) > SUPER ? "§d§lSÜPERSONİK" : "§f" + CarRaceGame.kmh(Math.abs(c.speed)) + " §7km/h";
      return "§6§lTURBO " + bar + " §f" + (int)c.boost + " §8• " + sp;
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§8" + this.mode.title);
      out.add("§0");
      out.add(this.overtime ? "§6§lUZATMA §7(altın gol)" : "§fSüre: §a" + time(Math.max(0, 300 - this.liveTicks / 20L)));
      out.add("§1");
      out.add(this.teamName(0) + " §f§l" + this.teamScore(0) + " §7- §f§l" + this.teamScore(1) + " " + this.teamName(1));
      if (viewer != null) {
         out.add("§2");
         out.add("§7Gol: §f" + this.scoreOf(viewer.getUniqueId()));
      }
      return out;
   }

   void cleanup() {
      for (Car c : this.cars.values()) {
         c.remove();
      }
      this.cars.clear();
      if (this.ballPlain != null) {
         this.ballPlain.remove();
      }
      for (long[] t : this.tickets) {
         this.world.removePluginChunkTicket((int)t[0], (int)t[1], this.plugin);
      }
      this.tickets.clear();
   }
}
