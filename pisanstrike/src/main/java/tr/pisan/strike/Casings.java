package tr.pisan.strike;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.Random;
import org.bukkit.FluidCollisionMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.SoundCategory;
import org.bukkit.World;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Ates edince silahin sagindan firlayan, havada donerek yere dusen, sekip yerde birkac saniye
 * kalan bos kovanlar. Her kovan kucuk bir BlockDisplay; fizigi sunucu her tick hesaplar,
 * istemci 1 tick'lik interpolasyonla akici gosterir. Pompalida kovan pompalaninca,
 * surgulu keskin nisancida surgu cekilince atilir.
 */
final class Casings {
   private static final int MAX = 160;
   private static final int GROUND_TICKS = 80;
   private static final double GRAVITY = 0.04;
   private static final double DRAG = 0.97;

   private final StrikePlugin plugin;
   private final ArrayDeque<Casing> live = new ArrayDeque<>();
   private final Random rnd = new Random();
   private BukkitTask task;

   Casings(StrikePlugin plugin) {
      this.plugin = plugin;
   }

   /** Kovan tipi: boyut (blok), malzeme, yere dusunce cikan ses. */
   enum Type {
      PISTOL(0.028F, 0.06F, Material.GOLD_BLOCK, false),
      RIFLE(0.030F, 0.095F, Material.GOLD_BLOCK, false),
      SNIPER(0.036F, 0.13F, Material.GOLD_BLOCK, false),
      SHELL(0.05F, 0.12F, Material.RED_CONCRETE, true);

      final float w;
      final float len;
      final Material mat;
      final boolean plastic;

      Type(float w, float len, Material mat, boolean plastic) {
         this.w = w;
         this.len = len;
         this.mat = mat;
         this.plastic = plastic;
      }
   }

   /** Oyuncunun gozune gore kovan yuvasi: 1. sahis silah modelinin sag-alt hizasi (70 FOV, 16:9). */
   static Location portOf(Location eye) {
      Vector dir = eye.getDirection();
      Vector flat = dir.clone().setY(0);
      if (flat.lengthSquared() < 1.0E-6) {
         flat = new Vector(0, 0, 1);
      }
      flat.normalize();
      Vector right = new Vector(-flat.getZ(), 0, flat.getX());
      Vector up = right.clone().crossProduct(dir).normalize();
      return eye.clone().add(dir.clone().multiply(0.5)).add(right.multiply(0.36)).add(up.multiply(-0.19));
   }

   static Type typeOf(Weapon wpn) {
      return switch (wpn.kind) {
         case PISTOL -> Type.PISTOL;
         case SNIPER -> Type.SNIPER;
         case SHOTGUN -> Type.SHELL;
         default -> Type.RIFLE;
      };
   }

   /** Silahin kovani ne kadar gecikmeyle atilir (tick): pompali/surgulu silahlar elle cekilir. */
   static int delayOf(Weapon wpn) {
      if (wpn.kind == Weapon.Kind.SHOTGUN && !wpn.auto) {
         return wpn.id.equals("sawedoff") ? 0 : 8;
      }
      if (wpn.kind == Weapon.Kind.SNIPER && !wpn.auto) {
         return 12;
      }
      return 0;
   }

   /**
    * Kovan at. {@code port}: silahin kovan atma yeri (namlunun ~0.35 blok gerisi), {@code dir}: bakis yonu.
    * Konum tick gecikmesi sonunda yeniden hesaplanmaz (oyuncu donse de kovan silahin oldugu yerden cikar).
    */
   void eject(Location port, Vector dir, Weapon wpn) {
      if (wpn.kind == Weapon.Kind.KNIFE || port.getWorld() == null) {
         return;
      }
      int delay = delayOf(wpn);
      Type type = typeOf(wpn);
      Location e = port.clone();
      Vector d = dir.clone();
      if (delay <= 0) {
         this.spawn(e, d, type);
      } else {
         this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> this.spawn(e, d, type), delay);
      }
   }

   private void spawn(Location port, Vector dir, Type type) {
      World w = port.getWorld();
      if (w == null) {
         return;
      }
      Vector flat = dir.clone().setY(0);
      if (flat.lengthSquared() < 1.0E-6) {
         flat = new Vector(0, 0, 1);
      }
      flat.normalize();
      // bakis yonunun saginda (Minecraft'ta sag = (-z, x))
      Vector right = new Vector(-flat.getZ(), 0, flat.getX());
      Location at = port.clone().add(right.clone().multiply(0.04)).add(0.0, 0.04, 0.0);
      if (!at.getBlock().isPassable()) {
         at = port.clone().subtract(dir.clone().multiply(0.4));
      }
      Vector vel = right.clone().multiply(0.08 + this.rnd.nextDouble() * 0.04)
         .add(new Vector(0.0, 0.15 + this.rnd.nextDouble() * 0.05, 0.0))
         .add(flat.clone().multiply(-0.03 + this.rnd.nextDouble() * 0.04));

      float yaw = (float) Math.atan2(-flat.getX(), flat.getZ());
      Location spawnAt = at.clone();
      spawnAt.setYaw(0.0F);
      spawnAt.setPitch(0.0F);
      BlockDisplay bd = w.spawn(spawnAt, BlockDisplay.class, ent -> {
         ent.setBlock(type.mat.createBlockData());
         ent.setPersistent(false);
         ent.setTeleportDuration(1);
         ent.setInterpolationDuration(1);
         ent.setViewRange(0.35F);
         ent.setShadowRadius(0.0F);
         ent.setTransformation(transform(type, new Quaternionf().rotateY(-yaw)));
      });
      Casing c = new Casing(bd, type, vel, yaw);
      c.spinX = 0.5F + this.rnd.nextFloat() * 0.5F;
      c.spinY = (this.rnd.nextFloat() - 0.5F) * 0.6F;
      this.live.addLast(c);
      while (this.live.size() > MAX) {
         this.live.pollFirst().ent.remove();
      }
      if (this.task == null) {
         this.task = this.plugin.getServer().getScheduler().runTaskTimer(this.plugin, this::tick, 1L, 1L);
      }
   }

   /** Kutuyu merkezine gore ortalayip dondurur (blok ekranin koseden olcekleniyor). */
   private static Transformation transform(Type t, Quaternionf rot) {
      Vector3f size = new Vector3f(t.w, t.w, t.len);
      Vector3f half = new Vector3f(size).mul(-0.5F);
      Vector3f trans = rot.transform(new Vector3f(half));
      return new Transformation(trans, rot, size, new Quaternionf());
   }

   private void tick() {
      Iterator<Casing> it = this.live.iterator();
      while (it.hasNext()) {
         Casing c = it.next();
         if (!c.ent.isValid()) {
            it.remove();
            continue;
         }
         if (c.resting) {
            if (++c.restTicks > GROUND_TICKS) {
               c.ent.remove();
               it.remove();
            }
            continue;
         }
         if (++c.age > 100) {
            c.ent.remove();
            it.remove();
            continue;
         }
         Location pos = c.ent.getLocation();
         c.vel.setY(c.vel.getY() - GRAVITY).multiply(DRAG);
         double len = c.vel.length();
         Location next = pos.clone().add(c.vel);
         RayTraceResult hit = len < 1.0E-4 ? null
            : pos.getWorld().rayTraceBlocks(pos, c.vel.clone().normalize(), len + 0.02, FluidCollisionMode.ALWAYS, true);
         if (hit != null && hit.getHitBlockFace() != null) {
            Vector p = hit.getHitPosition();
            Vector n = hit.getHitBlockFace().getDirection();
            next = new Location(pos.getWorld(), p.getX(), p.getY(), p.getZ()).add(n.clone().multiply(0.02));
            if (!c.bounced) {
               c.bounced = true;
               pos.getWorld().playSound(next, c.type.plastic ? Sound.BLOCK_BAMBOO_WOOD_HIT : Sound.BLOCK_CHAIN_HIT,
                  SoundCategory.PLAYERS, c.type.plastic ? 0.35F : 0.3F, c.type.plastic ? 1.4F : 1.9F + this.rnd.nextFloat() * 0.2F);
            }
            // sekme: carpilan yuzeye dik hizi tersine cevir ve sondur
            double dot = c.vel.dot(n);
            c.vel.subtract(n.clone().multiply(dot * 1.35)).multiply(0.45);
            if (n.getY() > 0.5 && c.vel.length() < 0.06) {
               c.resting = true;
               next.setY(p.getY() + c.type.w * 0.5 + 0.005);
               // yere yan yatmis halde, rastgele bir yone bakarak dursun
               Quaternionf lie = new Quaternionf().rotateY(c.yaw + this.rnd.nextFloat() * 2.0F);
               c.ent.setInterpolationDelay(0);
               c.ent.setTransformation(transform(c.type, lie));
               c.ent.teleport(next);
               continue;
            }
         }
         c.rx += c.spinX;
         c.ry += c.spinY;
         Quaternionf rot = new Quaternionf().rotateY(-c.yaw + c.ry).rotateX(c.rx);
         c.ent.setInterpolationDelay(0);
         c.ent.setTransformation(transform(c.type, rot));
         c.ent.teleport(next);
      }
      if (this.live.isEmpty() && this.task != null) {
         this.task.cancel();
         this.task = null;
      }
   }

   /** Tum kovanlari sil (oyun bitisi / eklenti kapanisi). */
   void clear(World w) {
      Iterator<Casing> it = this.live.iterator();
      while (it.hasNext()) {
         Casing c = it.next();
         if (w == null || c.ent.getWorld().equals(w)) {
            c.ent.remove();
            it.remove();
         }
      }
   }

   private static final class Casing {
      final BlockDisplay ent;
      final Type type;
      final Vector vel;
      final float yaw;
      float rx;
      float ry;
      float spinX;
      float spinY;
      int age;
      int restTicks;
      boolean bounced;
      boolean resting;

      Casing(BlockDisplay ent, Type type, Vector vel, float yaw) {
         this.ent = ent;
         this.type = type;
         this.vel = vel;
         this.yaw = yaw;
      }
   }
}
