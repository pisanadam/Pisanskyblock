package tr.pisan.strike;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/**
 * 1. sahis silah animasyonlari (cekme, sarjor degistirme, inceleme, geri tepme).
 * Kaynak paketinde her kare ayri bir alt modeldir; burada her tick elindeki silahin
 * CustomModelData'si o karenin numarasina ayarlanir (saniyede 20 kare, yumusak gecisli egriler).
 * Sadece 1.21.4+ istemciler (paketteki hand_animation_on_swap=false sayesinde titremeden);
 * eski istemcilerde eski tek pozlu sarjor degistirme kullanilir.
 */
final class Anim {
   static final int DRAW = 1, RELOAD = 2, INSPECT = 3, RECOIL = 4;
   static final int NEW_CLIENT_PROTOCOL = 769; // 1.21.4

   private record State(String uid, int anim, int frames, int model, long startTick) {}

   private final StrikePlugin plugin;
   private final Map<UUID, State> playing = new HashMap<>();
   private final Map<UUID, Integer> protocol = new HashMap<>();
   private long tick;

   Anim(StrikePlugin plugin) {
      this.plugin = plugin;
      Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1L, 1L);
   }

   static int cmd(int anim, int model, int frame) {
      return anim * 1_000_000 + model * 100 + frame;
   }

   static boolean isAnimCmd(int c) {
      return c >= 1_000_000;
   }

   boolean supported(Player p) {
      return this.protocol.computeIfAbsent(p.getUniqueId(), k -> clientProtocol(p)) >= NEW_CLIENT_PROTOCOL;
   }

   void forget(UUID id) {
      this.playing.remove(id);
      this.protocol.remove(id);
   }

   static int frames(int anim, Weapon w) {
      return switch (anim) {
         case DRAW -> 10;
         case RELOAD -> Math.max(10, Math.min(99, (int) Math.round(w.reload * 20.0)));
         case INSPECT -> 64;
         default -> 3;
      };
   }

   /** Animasyonu baslatir; daha onemli bir animasyon (sarjor) oynarken geri tepme/inceleme baslamaz. */
   boolean play(Player p, int anim) {
      if (!this.supported(p)) {
         return false;
      }

      ItemStack it = p.getInventory().getItemInMainHand();
      Weapon w = this.plugin.weaponOf(it);
      if (w == null || !(w.gun() || w.kind == Weapon.Kind.KNIFE) || (w.kind == Weapon.Kind.KNIFE && (anim == RELOAD || anim == RECOIL))) {
         return false;
      }

      if (it.hasItemMeta() && it.getItemMeta().hasCustomModelData() && it.getItemMeta().getCustomModelData() == 1098) {
         return false; // durbunluyken silah gorunmez
      }

      String uid = this.plugin.uidOf(it);
      String key = uid == null ? "knife" : uid;
      State cur = this.playing.get(p.getUniqueId());
      if (cur != null && cur.uid.equals(key) && cur.anim == RELOAD && anim != RELOAD) {
         return false;
      }

      if (cur != null && cur.uid.equals(key) && cur.anim == INSPECT && anim == INSPECT) {
         return false;
      }

      this.playing.put(p.getUniqueId(), new State(key, anim, frames(anim, w), w.model, this.tick));
      this.apply(p, it, cmd(anim, w.model, 0));
      return true;
   }

   boolean playing(Player p, int anim) {
      State s = this.playing.get(p.getUniqueId());
      return s != null && s.anim == anim;
   }

   /** Animasyonu keser ve elindeki silahi normal (ya da durbun) modeline dondurur. */
   void stop(Player p) {
      if (this.playing.remove(p.getUniqueId()) != null) {
         this.restore(p);
      }
   }

   private void restore(Player p) {
      for (ItemStack it : p.getInventory().getContents()) {
         if (it != null && it.hasItemMeta() && it.getItemMeta().hasCustomModelData() && isAnimCmd(it.getItemMeta().getCustomModelData())) {
            Weapon w = this.plugin.weaponOf(it);
            this.apply(p, it, w == null ? 0 : w.model);
         }
      }
   }

   private void tick() {
      this.tick++;
      Iterator<Map.Entry<UUID, State>> i = this.playing.entrySet().iterator();
      while (i.hasNext()) {
         Map.Entry<UUID, State> e = i.next();
         Player p = Bukkit.getPlayer(e.getKey());
         State s = e.getValue();
         if (p == null) {
            i.remove();
            continue;
         }

         ItemStack it = p.getInventory().getItemInMainHand();
         String uid = this.plugin.uidOf(it);
         Weapon w = this.plugin.weaponOf(it);
         boolean same = w != null && w.model == s.model && (uid == null ? "knife" : uid).equals(s.uid);
         int f = (int) (this.tick - s.startTick);
         if (!same || f >= s.frames) {
            i.remove();
            this.restore(p);
            continue;
         }

         this.apply(p, it, cmd(s.anim, s.model, f));
      }
   }

   private void apply(Player p, ItemStack it, int model) {
      if (it != null && it.hasItemMeta()) {
         org.bukkit.inventory.meta.ItemMeta m = it.getItemMeta();
         Integer cur = m.hasCustomModelData() ? m.getCustomModelData() : null;
         if (cur != null && cur == 1098 && !isAnimCmd(model)) {
            return; // durbun modeli acikken dokunma
         }

         m.setCustomModelData(model == 0 ? null : model);
         it.setItemMeta(m);
      }
   }

   static int clientProtocol(Player p) {
      try {
         Class<?> via = Class.forName("com.viaversion.viaversion.api.Via");
         Object api = via.getMethod("getAPI").invoke(null);
         int v = (int) api.getClass().getMethod("getPlayerVersion", UUID.class).invoke(api, p.getUniqueId());
         if (v > 0) {
            return v;
         }
      } catch (Throwable ignored) {
      }

      return 0;
   }
}
