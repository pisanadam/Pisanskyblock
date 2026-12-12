package com.pisan.arcade;

import java.util.Iterator;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * Arcade paketindeki 3D model + paketi olmayanlar için düz (vanilya) görünüm.
 * Paketi yükleyen oyuncu yalnız modeli, diğerleri yalnız düz görünümü görür.
 */
final class Model3D {
   /** 3D paketi yükleyen oyuncu mu (ArcadeDecor ayarlar; NexusPvP derlemesinde hep false). */
   static Predicate<UUID> PACK = id -> false;

   final ItemDisplay pack;
   final Entity plain;
   final float scale;
   final float lift;
   float spin;
   float spinStep;

   private Model3D(ItemDisplay pack, Entity plain, float scale, float lift) {
      this.pack = pack;
      this.plain = plain;
      this.scale = scale;
      this.lift = lift;
   }

   static ItemStack item(String model, Color tint) {
      ItemStack it = new ItemStack(tint != null ? Material.LEATHER_HORSE_ARMOR : Material.PAPER);
      it.editMeta(m -> {
         m.setItemModel(new NamespacedKey("pisanarcade", model));
         if (tint != null && m instanceof LeatherArmorMeta lm) {
            lm.setColor(tint);
         }
      });
      return it;
   }

   /**
    * `plain` için 3D eşini `at` konumunda oluşturur ve oyuna kaydeder. `spinStep` > 0 ise model yavaşça döner
    * (derece / 10 tik). `lift`: modelin konuma göre yüksekliği.
    */
   static Model3D attach(ArcadeGame g, Entity plain, Location at, String model, Color tint, float scale, float lift, float spinStep) {
      Location l = at.clone();
      l.setYaw(at.getYaw() + 180.0F); // ItemDisplay modeli 180 derece döndürülmüş çizer
      l.setPitch(0);
      ItemDisplay d = at.getWorld().spawn(l, ItemDisplay.class, e -> {
         e.setItemStack(item(model, tint));
         e.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.NONE);
         e.setTransformation(new Transformation(new Vector3f(0, lift, 0), new Quaternionf(), new Vector3f(scale, scale, scale), new Quaternionf()));
         e.setInterpolationDuration(10);
         e.setTeleportDuration(2);
         e.setPersistent(false);
         e.setVisibleByDefault(false);
         e.setViewRange(2.0F);
      });
      Model3D m = new Model3D(d, plain, scale, lift);
      m.spinStep = spinStep;
      g.models.add(m);
      m.apply(g);
      return m;
   }

   boolean valid() {
      return this.pack.isValid() && (this.plain == null || this.plain.isValid());
   }

   void remove() {
      this.pack.remove();
      if (this.plain != null) {
         this.plain.remove();
      }
   }

   void apply(ArcadeGame g) {
      for (Player p : g.world.getPlayers()) {
         boolean has = PACK.test(p.getUniqueId());
         if (has) {
            p.showEntity(g.plugin, this.pack);
            if (this.plain != null) {
               p.hideEntity(g.plugin, this.plain);
            }
         } else {
            p.hideEntity(g.plugin, this.pack);
            if (this.plain != null) {
               p.showEntity(g.plugin, this.plain);
            }
         }
      }
   }

   /** Modeli verilen dönüşle (ek olarak) çiz. */
   void rotate(Quaternionf q) {
      this.pack.setInterpolationDelay(0);
      this.pack.setTransformation(new Transformation(new Vector3f(0, this.lift, 0), q, new Vector3f(this.scale, this.scale, this.scale), new Quaternionf()));
   }

   /** Her 10 tikte: görünürlük, dönme, düz eşi silinmiş modelleri temizleme. */
   static void tick(ArcadeGame g) {
      if (g.models.isEmpty() || g.ticks % 2 != 0) {
         return;
      }
      Iterator<Model3D> it = g.models.iterator();
      while (it.hasNext()) {
         Model3D m = it.next();
         if (!m.valid()) {
            m.remove();
            it.remove();
            continue;
         }
         if (g.ticks % 20 == 0) {
            m.apply(g);
         }
         if (m.spinStep != 0 && g.ticks % 10 == 0) {
            m.spin += m.spinStep;
            m.rotate(new Quaternionf().rotateY((float)Math.toRadians(m.spin)));
         }
      }
   }

   static void clear(ArcadeGame g) {
      for (Model3D m : g.models) {
         m.pack.remove();
      }
      g.models.clear();
   }

   void interp(int ticks) {
      this.pack.setInterpolationDuration(ticks);
   }

   static Display.Brightness bright() {
      return new Display.Brightness(15, 15);
   }
}
