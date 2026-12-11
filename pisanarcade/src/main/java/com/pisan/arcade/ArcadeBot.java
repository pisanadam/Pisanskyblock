package com.pisan.arcade;

import java.util.Random;
import java.util.UUID;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;

/** Arcade botu: oyuncu görünümlü Mannequin + basit hareket/saldırı yardımcıları. */
final class ArcadeBot {
   static final String TAG = "pisan_bot";
   static final String[] NAMES = {
      "Ahmet", "Mehmet", "Ayse", "Zeynep", "Emre", "Can", "Elif", "Burak", "Deniz", "Kerem", "Selin", "Mert",
      "Ece", "Baris", "Yusuf", "Defne", "Arda", "Irmak", "Kaan", "Nehir", "Ozan", "Tuna", "Ela", "Efe"
   };
   static final String[] SKINS = {"Notch", "jeb_", "Technoblade", "Dream", "Grian", "MumboJumbo", "Ph1LzA", "TommyInnit", "Sapnap", "GeorgeNotFound", "Skeppy", "BadBoyHalo"};
   static final Random R = new Random();

   final UUID id = UUID.randomUUID();
   final ArcadeGame game;
   final String name;
   /** 0 kolay, 1 orta, 2 zor */
   final int skill;
   Mannequin entity;

   // yapay zekâ durumu (oyunlar serbestçe kullanır)
   int cooldown;
   int stun;
   int think;
   int index;
   int timer;
   UUID target;
   Location goal;
   Location lastPos;
   int stuck;
   Object data;

   ArcadeBot(ArcadeGame game, String name, int skill) {
      this.game = game;
      this.name = name;
      this.skill = Math.max(0, Math.min(2, skill));
   }

   static String freeName(ArcadeGame g) {
      for (int i = 0; i < 50; i++) {
         String n = NAMES[R.nextInt(NAMES.length)];
         boolean used = false;
         for (ArcadeBot b : g.bots.values()) {
            used |= b.name.equals(n);
         }
         if (!used) {
            return n;
         }
      }
      return "Bot" + (R.nextInt(900) + 100);
   }

   Mannequin spawn(Location l) {
      if (this.valid()) {
         this.entity.teleport(l);
         return this.entity;
      }
      this.entity = l.getWorld().spawn(l, Mannequin.class, m -> {
         m.customName(Component.text(this.name, NamedTextColor.WHITE));
         m.setCustomNameVisible(true);
         m.setDescription(Component.text("BOT", NamedTextColor.GRAY));
         m.addScoreboardTag(TAG);
         m.setPersistent(false);
         m.setRemoveWhenFarAway(false);
         m.setImmovable(false);
         try {
            m.setProfile(io.papermc.paper.datacomponent.item.ResolvableProfile.resolvableProfile().name(SKINS[R.nextInt(SKINS.length)]).build());
         } catch (Throwable ignored) {
         }
      });
      this.game.arcade.botByEntity.put(this.entity.getUniqueId(), this);
      return this.entity;
   }

   void despawn() {
      if (this.entity != null) {
         this.game.arcade.botByEntity.remove(this.entity.getUniqueId());
         if (this.entity.isValid()) {
            this.entity.remove();
         }
      }
   }

   boolean valid() {
      return this.entity != null && this.entity.isValid() && !this.entity.isDead();
   }

   Location loc() {
      return this.entity.getLocation();
   }

   void tp(Location l) {
      if (this.valid()) {
         this.entity.teleport(l);
         this.entity.setVelocity(new Vector());
         this.entity.setFallDistance(0.0F);
      } else {
         this.spawn(l);
      }
   }

   void color(String code) {
      if (this.valid()) {
         this.entity.customName(net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer.legacySection().deserialize(code + this.name));
      }
   }

   void hold(Material m) {
      if (this.valid()) {
         this.entity.getEquipment().setItem(EquipmentSlot.HAND, m == null ? null : new ItemStack(m));
      }
   }

   void wear(EquipmentSlot slot, ItemStack item) {
      if (this.valid()) {
         this.entity.getEquipment().setItem(slot, item);
      }
   }

   void heal() {
      if (this.valid()) {
         this.entity.setHealth(this.entity.getAttribute(Attribute.MAX_HEALTH).getValue());
         this.entity.setFireTicks(0);
      }
   }

   double speed() {
      return 0.2 + this.skill * 0.035;
   }

   boolean onGround() {
      return this.entity.isOnGround();
   }

   /** Her tik çağrılır: sayaçları azaltır. */
   void tickTimers() {
      if (this.cooldown > 0) {
         this.cooldown--;
      }
      if (this.stun > 0) {
         this.stun--;
      }
      if (this.think > 0) {
         this.think--;
      }
   }

   void face(Location t) {
      Location l = this.loc();
      double dx = t.getX() - l.getX();
      double dz = t.getZ() - l.getZ();
      double dy = t.getY() - l.getY();
      float yaw = (float)Math.toDegrees(Math.atan2(-dx, dz));
      float pitch = (float)-Math.toDegrees(Math.atan2(dy, Math.sqrt(dx * dx + dz * dz)));
      this.entity.setRotation(yaw, pitch);
      this.entity.setBodyYaw(yaw);
   }

   void stop() {
      if (this.valid() && this.onGround()) {
         Vector v = this.entity.getVelocity();
         this.entity.setVelocity(new Vector(0.0, v.getY(), 0.0));
      }
   }

   /** Hedefe doğru yürür; engel varsa zıplar. Darbe yemişse bir süre kontrolü bırakır. */
   void walk(Location target, double speed) {
      if (!this.valid() || this.stun > 0) {
         return;
      }
      Location l = this.loc();
      Vector d = target.toVector().subtract(l.toVector());
      d.setY(0);
      double len = d.length();
      if (len < 0.2) {
         this.stop();
         return;
      }
      d.multiply(Math.min(speed, len) / len);
      Vector v = this.entity.getVelocity();
      double vy = v.getY();
      boolean ground = this.onGround();
      if (ground) {
         Vector dir = d.clone().normalize().multiply(0.7);
         Block ahead = l.clone().add(dir).getBlock();
         Block aheadUp = ahead.getRelative(0, 1, 0);
         if (ahead.getType().isSolid() && !aheadUp.getType().isSolid() || target.getY() - l.getY() > 0.8 && len < 2.5) {
            vy = 0.42;
         }
         // takılma: aynı yerde duruyorsa zıpla
         if (this.lastPos != null && this.lastPos.getWorld() == l.getWorld() && this.lastPos.distanceSquared(l) < 0.0004) {
            if (++this.stuck > 6) {
               vy = 0.42;
               this.stuck = 0;
            }
         } else {
            this.stuck = 0;
         }
      }
      this.lastPos = l;
      if (ground) {
         this.entity.setVelocity(new Vector(d.getX(), vy, d.getZ()));
      } else {
         this.entity.setVelocity(new Vector(v.getX() * 0.8 + d.getX() * 0.2, vy, v.getZ() * 0.8 + d.getZ() * 0.2));
      }
      Location look = target.clone();
      look.setY(l.getY() + 1.5);
      this.face(look);
   }

   void walk(Location target) {
      this.walk(target, this.speed());
   }

   /** Tehlikeden kaçış: verilen noktanın tersine yürür (merkeze yakın kalmaya çalışır). */
   void flee(Location from, Location center, double maxR) {
      Location l = this.loc();
      Vector away = l.toVector().subtract(from.toVector());
      away.setY(0);
      if (away.lengthSquared() < 0.01) {
         away = new Vector(R.nextDouble() - 0.5, 0, R.nextDouble() - 0.5);
      }
      away.normalize().multiply(4.0);
      Location to = l.clone().add(away);
      Vector fromC = to.toVector().subtract(center.toVector());
      fromC.setY(0);
      if (fromC.length() > maxR) {
         // köşeye sıkışma: yana kay
         to = l.clone().add(new Vector(-away.getZ(), 0, away.getX()));
         Vector c2 = to.toVector().subtract(center.toVector());
         c2.setY(0);
         if (c2.length() > maxR) {
            to = center.clone();
         }
      }
      to.setY(l.getY());
      this.walk(to);
   }

   void jump() {
      if (this.valid() && this.onGround()) {
         Vector v = this.entity.getVelocity();
         this.entity.setVelocity(new Vector(v.getX(), 0.42, v.getZ()));
      }
   }

   /** Yakındaki hedefe vurur. */
   boolean attack(LivingEntity t, double damage, double reach) {
      if (!this.valid() || t == null || this.cooldown > 0) {
         return false;
      }
      if (t.getLocation().distanceSquared(this.loc()) > reach * reach) {
         return false;
      }
      this.face(t.getEyeLocation());
      this.entity.swingMainHand();
      this.cooldown = 12 - this.skill * 2 + R.nextInt(4);
      if (R.nextInt(10) < 7 + this.skill) {
         t.damage(damage, this.entity);
         return true;
      }
      return false;
   }

   /** Hedefe mermi atar (kartopu, yumurta, ok...). */
   <T extends Projectile> T shoot(Class<T> type, Location at, double power, double spread) {
      if (!this.valid()) {
         return null;
      }
      Location eye = this.entity.getEyeLocation();
      Vector d = at.toVector().subtract(eye.toVector());
      double dist = d.length();
      d.setY(d.getY() + dist * dist * 0.0035 * (1.6 / power) * (1.6 / power));
      d.normalize();
      double sp = spread * (3 - this.skill) * 0.03;
      d.add(new Vector(R.nextGaussian() * sp, R.nextGaussian() * sp, R.nextGaussian() * sp)).normalize().multiply(power);
      this.face(at);
      this.entity.swingMainHand();
      return this.entity.launchProjectile(type, d);
   }

   static boolean is(Entity e) {
      return e != null && e.getScoreboardTags().contains(TAG);
   }
}
