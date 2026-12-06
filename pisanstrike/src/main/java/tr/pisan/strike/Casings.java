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
import org.bukkit.entity.ItemDisplay;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Ates edince silahin sagindan firlayan, havada donerek yere dusen, sekip yerde birkac saniye
 * kalan bos kovanlar (her silaha ozel model, CS2 gibi). Her kovan kucuk bir ItemDisplay; fizigi sunucu her tick hesaplar,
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

   /**
    * Kovan olculeri (gercek mm) -> oyundaki boyut. Kaynak paketteki modeller (strike-pack/tools/casings.py)
    * her silah icin ayri: kalibre sekli + renk. Model boyu 16 birim = 1 blok, eksen dikey.
    */
   record Spec(String model, float len, float w, boolean plastic) {
   }

   private static final java.util.Map<String, float[]> CAL = java.util.Map.ofEntries(
      java.util.Map.entry("9x19", new float[]{19.15F, 9.96F}),
      java.util.Map.entry("45acp", new float[]{22.8F, 12.0F}),
      java.util.Map.entry("357sig", new float[]{21.97F, 10.77F}),
      java.util.Map.entry("57x28", new float[]{28.9F, 7.95F}),
      java.util.Map.entry("50ae", new float[]{32.6F, 13.9F}),
      java.util.Map.entry("46x30", new float[]{30.5F, 8.0F}),
      java.util.Map.entry("556", new float[]{44.7F, 9.6F}),
      java.util.Map.entry("762x39", new float[]{38.7F, 11.35F}),
      java.util.Map.entry("308", new float[]{51.2F, 11.96F}),
      java.util.Map.entry("338lm", new float[]{69.2F, 14.93F}),
      java.util.Map.entry("12ga", new float[]{65.0F, 20.2F})
   );

   private static final java.util.Map<String, String> WEAPON_CAL = java.util.Map.ofEntries(
      java.util.Map.entry("glock", "9x19"), java.util.Map.entry("tec9", "9x19"), java.util.Map.entry("mp9", "9x19"),
      java.util.Map.entry("usp", "45acp"), java.util.Map.entry("mac10", "45acp"), java.util.Map.entry("ump", "45acp"),
      java.util.Map.entry("p250", "357sig"), java.util.Map.entry("fiveseven", "57x28"), java.util.Map.entry("p90", "57x28"),
      java.util.Map.entry("deagle", "50ae"), java.util.Map.entry("mp7", "46x30"),
      java.util.Map.entry("galil", "556"), java.util.Map.entry("famas", "556"), java.util.Map.entry("m4a4", "556"),
      java.util.Map.entry("m4a1s", "556"), java.util.Map.entry("sg553", "556"), java.util.Map.entry("aug", "556"),
      java.util.Map.entry("negev", "556"), java.util.Map.entry("m249", "556"),
      java.util.Map.entry("ak47", "762x39"), java.util.Map.entry("ssg08", "308"), java.util.Map.entry("awp", "338lm"),
      java.util.Map.entry("nova", "12ga"), java.util.Map.entry("xm1014", "12ga"), java.util.Map.entry("mag7", "12ga"),
      java.util.Map.entry("sawedoff", "12ga")
   );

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

   static Spec specOf(Weapon wpn) {
      String cal = WEAPON_CAL.get(wpn.id);
      if (cal == null) {
         cal = switch (wpn.kind) {
            case PISTOL -> "9x19";
            case SNIPER -> "308";
            case SHOTGUN -> "12ga";
            default -> "556";
         };
      }
      float[] c = CAL.get(cal);
      // gercek boy oyunda gorunmez: abartili ama oranli (python tarafiyla ayni formul)
      float len = 0.03F + c[0] * 0.0014F;
      String model = WEAPON_CAL.containsKey(wpn.id) ? wpn.id : "glock";
      return new Spec(model, len, len * c[1] / c[0], cal.equals("12ga"));
   }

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
      Spec type = specOf(wpn);
      Location e = port.clone();
      Vector d = dir.clone();
      if (delay <= 0) {
         this.spawn(e, d, type);
      } else {
         this.plugin.getServer().getScheduler().runTaskLater(this.plugin, () -> this.spawn(e, d, type), delay);
      }
   }

   private void spawn(Location port, Vector dir, Spec type) {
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
      org.bukkit.inventory.ItemStack stack = new org.bukkit.inventory.ItemStack(Material.GOLD_NUGGET);
      org.bukkit.inventory.meta.ItemMeta meta = stack.getItemMeta();
      meta.setItemModel(new org.bukkit.NamespacedKey("pisanstrike", "casing/" + type.model()));
      stack.setItemMeta(meta);
      ItemDisplay bd = w.spawn(spawnAt, ItemDisplay.class, ent -> {
         ent.setItemStack(stack);
         ent.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
         ent.setPersistent(false);
         ent.setTeleportDuration(1);
         ent.setInterpolationDuration(1);
         ent.setViewRange(0.35F);
         ent.setShadowRadius(0.0F);
         ent.setTransformation(transform(type, new Quaternionf().rotateY(-yaw).rotateX((float) Math.toRadians(-60))));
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

   /** Model merkezli (ItemDisplay ortalar); eksen dikey, boyu type.len blok. */
   private static Transformation transform(Spec t, Quaternionf rot) {
      return new Transformation(new Vector3f(), rot, new Vector3f(t.len()), new Quaternionf());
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
               pos.getWorld().playSound(next, c.type.plastic() ? Sound.BLOCK_BAMBOO_WOOD_HIT : Sound.BLOCK_CHAIN_HIT,
                  SoundCategory.PLAYERS, c.type.plastic() ? 0.35F : 0.3F, c.type.plastic() ? 1.4F : 1.9F + this.rnd.nextFloat() * 0.2F);
            }
            // sekme: carpilan yuzeye dik hizi tersine cevir ve sondur
            double dot = c.vel.dot(n);
            c.vel.subtract(n.clone().multiply(dot * 1.35)).multiply(0.45);
            if (n.getY() > 0.5 && c.vel.length() < 0.06) {
               c.resting = true;
               next.setY(p.getY() + c.type.w() * 0.5 + 0.004);
               // yere yan yatmis halde, rastgele bir yone bakarak dursun
               Quaternionf lie = new Quaternionf().rotateY(c.yaw + this.rnd.nextFloat() * 2.0F).rotateZ((float) (Math.PI / 2));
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
      final ItemDisplay ent;
      final Spec type;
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

      Casing(ItemDisplay ent, Spec type, Vector vel, float yaw) {
         this.ent = ent;
         this.type = type;
         this.vel = vel;
         this.yaw = yaw;
      }
   }
}
