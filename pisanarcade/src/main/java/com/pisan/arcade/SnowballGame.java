package com.pisan.arcade;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Egg;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.LeatherArmorMeta;

/** Kartopu Savaşı: iki takım, karşılıklı kaleler. Kartopu ve yumurtalar hasar verir; son kalan takım kazanır. */
final class SnowballGame extends ArcadeGame {
   private static final int LEN = 22;
   private static final int WID = 13;
   private static final int FLOOR_Y = BASE_Y + 2;
   private static final int LIMIT = 420;
   private static final double SNOW_DMG = 4.0;
   private static final double EGG_DMG = 6.0;

   SnowballGame(Arcade arcade, ArcadeMode mode, int slot) {
      super(arcade, mode, slot);
   }

   int radius() {
      return LEN + 3;
   }

   int minY() {
      return FLOOR_Y - 8;
   }

   int maxY() {
      return BASE_Y + 30;
   }

   boolean hunger() {
      return true;
   }

   Location spectateSpot() {
      Location l = this.at(0.0, FLOOR_Y + 16, -WID - 6);
      l.setPitch(45.0F);
      return l;
   }

   void buildMap() {
      for (int dx = -LEN - 1; dx <= LEN + 1; dx++) {
         for (int dz = -WID - 1; dz <= WID + 1; dz++) {
            boolean edge = Math.abs(dx) == LEN + 1 || Math.abs(dz) == WID + 1;
            Material floor;
            if (edge) {
               floor = Material.PACKED_ICE;
            } else if (dx == 0) {
               floor = Material.BLUE_ICE;
            } else if (Math.abs(dx) >= LEN - 3) {
               floor = mat(dx < 0 ? "RED_CONCRETE" : "BLUE_CONCRETE", Material.SNOW_BLOCK);
            } else {
               floor = Material.SNOW_BLOCK;
            }

            this.set(dx, FLOOR_Y, dz, floor);
            this.set(dx, FLOOR_Y - 1, dz, Material.PACKED_ICE);
            if (edge) {
               this.set(dx, FLOOR_Y + 1, dz, Material.PACKED_ICE);

               for (int y = 2; y <= 6; y++) {
                  this.set(dx, FLOOR_Y + y, dz, Material.BARRIER);
               }
            }
         }
      }

      // simetrik siperler (her iki yarıda aynı)
      int[][] covers = new int[][]{{6, -8, 3}, {6, 0, 4}, {6, 8, 3}, {11, -4, 3}, {11, 4, 3}, {16, -9, 2}, {16, 0, 3}, {16, 9, 2}};

      for (int[] c : covers) {
         for (int side = -1; side <= 1; side += 2) {
            int x = c[0] * side;

            for (int dz = -c[2] / 2; dz <= c[2] / 2; dz++) {
               for (int y = 1; y <= 2; y++) {
                  this.set(x, FLOOR_Y + y, c[1] + dz, y == 2 && (dz & 1) != 0 ? Material.AIR : Material.SNOW_BLOCK);
               }
            }
         }
      }

      // kale direkleri
      for (int side = -1; side <= 1; side += 2) {
         for (int dz = -WID; dz <= WID; dz += WID) {
            for (int y = 1; y <= 4; y++) {
               this.set((LEN - 1) * side, FLOOR_Y + y, dz, y == 4 ? Material.SEA_LANTERN : Material.PACKED_ICE);
            }
         }
      }
   }

   private Location spawnOf(int t, int index, int count) {
      int side = t == 0 ? -1 : 1;
      double z = count <= 1 ? 0.0 : -WID * 0.6 + WID * 1.2 * index / (count - 1);
      Location l = this.at((LEN - 2) * side, FLOOR_Y + 1, z);
      l.setYaw(side < 0 ? -90.0F : 90.0F);
      return l;
   }

   private ItemStack armor(Material m, int t) {
      ItemStack it = new ItemStack(m);
      LeatherArmorMeta meta = (LeatherArmorMeta)it.getItemMeta();
      meta.setColor(COLORS[t % COLORS.length]);
      meta.setUnbreakable(true);
      it.setItemMeta(meta);
      return it;
   }

   void begin() {
      for (int t = 0; t < this.teamCount; t++) {
         List<Player> ps = this.teamPlayers(t);

         for (int i = 0; i < ps.size(); i++) {
            Player p = ps.get(i);
            this.plugin.teleport(p, this.spawnOf(t, i, ps.size()));
            p.getInventory().setHelmet(this.armor(Material.LEATHER_HELMET, t));
            p.getInventory().setChestplate(this.armor(Material.LEATHER_CHESTPLATE, t));
            p.getInventory().setLeggings(this.armor(Material.LEATHER_LEGGINGS, t));
            p.getInventory().setBoots(this.armor(Material.LEATHER_BOOTS, t));
            p.getInventory().setItem(0, new ItemStack(Material.SNOWBALL, 16));
            p.getInventory().setItem(1, new ItemStack(Material.EGG, 4));
            p.getInventory().setHeldItemSlot(0);
            p.setFoodLevel(17);
            p.setSaturation(0.0F);
         }
      }

      this.message("§b§lKARTOPU SAVAŞI §8» §7Kartopu §f2❤§7, yumurta §f3❤ §7vurur. Mermiler kendiliğinden dolar. Son kalan takım kazanır!");
   }

   private int count(Player p, Material m) {
      int n = 0;

      for (ItemStack it : p.getInventory().getContents()) {
         if (it != null && it.getType() == m) {
            n += it.getAmount();
         }
      }

      return n;
   }

   void live() {
      if (this.liveTicks < 60L) {
         if (this.liveTicks % 20L == 0L) {
            this.title("§e§l" + (3L - this.liveTicks / 20L), "§7Siperine geç!");
         }

         return;
      }

      if (this.liveTicks == 60L) {
         this.title("§b§lSAVAŞ!", "");
         this.sound(Sound.ENTITY_SNOW_GOLEM_SHOOT, 1.0F);
      }

      for (Player p : this.online()) {
         if (this.alive.contains(p.getUniqueId())) {
            if (this.liveTicks % 15L == 0L && this.count(p, Material.SNOWBALL) < 16) {
               p.getInventory().addItem(new ItemStack(Material.SNOWBALL));
            }

            if (this.liveTicks % 70L == 0L && this.count(p, Material.EGG) < 4) {
               p.getInventory().addItem(new ItemStack(Material.EGG));
            }

            if (this.liveTicks % 20L == 0L) {
               p.setFoodLevel(17);
               p.setSaturation(0.0F);
            }

            if (p.getLocation().getY() < FLOOR_Y - 3) {
               this.kill(p, EntityDamageEvent.DamageCause.VOID);
            }
         }
      }

      if (this.liveTicks % 20L == 0L && this.liveTicks / 20L >= LIMIT) {
         int best = -1;
         int most = -1;
         boolean tie = false;

         for (int t = 0; t < this.teamCount; t++) {
            int n = this.aliveIn(t);
            if (n > most) {
               most = n;
               best = t;
               tie = false;
            } else if (n == most) {
               tie = true;
            }
         }

         this.finish(tie ? -1 : best);
      }
   }

   void onDamage(EntityDamageEvent e, Player victim, Player attacker) {
      EntityDamageEvent.DamageCause cause = e.getCause();
      if (cause == EntityDamageEvent.DamageCause.VOID) {
         return;
      }

      if (this.liveTicks < 60L) {
         e.setCancelled(true);
      } else if (e instanceof EntityDamageByEntityEvent) {
         Object src = ((EntityDamageByEntityEvent)e).getDamager();
         if (src instanceof Snowball) {
            e.setDamage(SNOW_DMG);
         } else if (src instanceof Egg) {
            e.setDamage(EGG_DMG);
         } else {
            e.setDamage(1.0);
         }

         victim.playSound(victim.getLocation(), Sound.BLOCK_SNOW_HIT, 1.0F, 1.0F);
      } else {
         e.setCancelled(true);
      }
   }

   boolean died(Player p, Player killer) {
      return true;
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();

      for (int t = 0; t < this.teamCount; t++) {
         int n = this.aliveIn(t);
         out.add(this.teamName(t) + "§7: " + (n > 0 ? "§a" + n + " kişi" : "§c✗"));
      }

      out.add("§0");
      out.add("§fSüre: §7" + time(Math.max(0L, LIMIT - this.liveTicks / 20L)));
      out.add("§1");
      out.add("§7Siper al, nişan al!");
      return out;
   }

   String actionBar(Player p) {
      UUID id = p.getUniqueId();
      if (!this.alive.contains(id)) {
         return null;
      } else {
         int k = this.kills.getOrDefault(id, 0);
         return "§fKartopu: §b" + this.count(p, Material.SNOWBALL) + " §8• §fYumurta: §e" + this.count(p, Material.EGG) + " §8• §fÖldürme: §c" + k;
      }
   }
}
