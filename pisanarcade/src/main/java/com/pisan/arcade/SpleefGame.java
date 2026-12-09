package com.pisan.arcade;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.entity.Snowball;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

/** Spleef: iki katlı kar zemin. Kürekle kaz, kartopuyla rakibin altını del; aşağı düşen elenir. */
final class SpleefGame extends ArcadeGame {
   private static final int RADIUS = 15;
   private static final int[] FLOORS = new int[]{BASE_Y + 12, BASE_Y + 2};
   private static final int MELT_AT = 180;
   private static final int LIMIT = 480;
   private final Random random = new Random();

   SpleefGame(Arcade arcade, ArcadeMode mode, int slot) {
      super(arcade, mode, slot);
   }

   int radius() {
      return RADIUS + 4;
   }

   int minY() {
      return FLOORS[1] - 6;
   }

   int maxY() {
      return BASE_Y + 34;
   }

   Location spectateSpot() {
      Location l = this.at(0.0, FLOORS[0] + 12, 0.0);
      l.setPitch(75.0F);
      return l;
   }

   void buildMap() {
      for (int f = 0; f < FLOORS.length; f++) {
         int y = FLOORS[f];

         for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
               double d = Math.sqrt(dx * dx + dz * dz);
               if (d <= RADIUS + 0.3) {
                  this.set(dx, y, dz, Material.SNOW_BLOCK);
               }
            }
         }
      }

      for (int a = 0; a < 360; a += 3) {
         double rad = Math.toRadians(a);
         int x = (int)Math.round(Math.cos(rad) * (RADIUS + 2));
         int z = (int)Math.round(Math.sin(rad) * (RADIUS + 2));

         for (int y = FLOORS[1] - 2; y <= FLOORS[0] + 6; y++) {
            this.set(x, y, z, y % 4 == 0 ? Material.SEA_LANTERN : mat("LIGHT_BLUE_STAINED_GLASS", Material.GLASS));
         }
      }
   }

   void begin() {
      List<Player> ps = this.online();
      int i = 0;

      for (Player p : ps) {
         double a = Math.PI * 2.0 * i++ / Math.max(1, ps.size());
         double d = ps.size() == 1 ? 0.0 : RADIUS * 0.6;
         Location spawn = this.at(Math.cos(a) * d, FLOORS[0] + 1, Math.sin(a) * d);
         spawn.setYaw((float)Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a))) + 90.0F);
         this.plugin.teleport(p, spawn);
         ItemStack shovel = new ItemStack(Material.NETHERITE_SHOVEL);
         ItemMeta meta = shovel.getItemMeta();
         meta.setDisplayName("§b§lSPLEEF KÜREĞİ");
         meta.setUnbreakable(true);
         meta.addEnchant(Enchantment.EFFICIENCY, 5, true);
         shovel.setItemMeta(meta);
         p.getInventory().setItem(0, shovel);
         p.getInventory().setHeldItemSlot(0);
      }

      this.message("§f§lSPLEEF §8» §7Karı kaz, rakibin altını boşalt! Kırdığın kar §fkartopu §7olur, fırlatınca blok deler.");
   }

   void live() {
      if (this.liveTicks < 60L) {
         if (this.liveTicks % 20L == 0L) {
            this.title("§e§l" + (3L - this.liveTicks / 20L), "§7Kürekler hazır!");
         }

         return;
      }

      if (this.liveTicks == 60L) {
         this.title("§b§lKAZ!", "");
         this.sound(Sound.BLOCK_SNOW_BREAK, 0.8F);
      }

      for (Player p : this.online()) {
         if (this.alive.contains(p.getUniqueId()) && p.getLocation().getY() < FLOORS[1] - 3) {
            this.kill(p, EntityDamageEvent.DamageCause.VOID);
         }
      }

      long sec = this.liveTicks / 20L;
      if (sec == MELT_AT && this.liveTicks % 20L == 0L) {
         this.message("§e§lKAR ERİYOR! §7Zemin rastgele kaybolmaya başladı.");
         this.sound(Sound.BLOCK_FIRE_EXTINGUISH, 1.0F);
      }

      if (sec >= MELT_AT && this.liveTicks % 4L == 0L) {
         for (int n = 0; n < 6; n++) {
            int dx = this.random.nextInt(RADIUS * 2 + 1) - RADIUS;
            int dz = this.random.nextInt(RADIUS * 2 + 1) - RADIUS;
            Block b = this.block(dx, FLOORS[this.random.nextInt(FLOORS.length)], dz);
            if (b.getType() == Material.SNOW_BLOCK) {
               b.setType(Material.AIR, false);
               this.world.spawnParticle(Particle.CLOUD, b.getX() + 0.5, b.getY() + 0.5, b.getZ() + 0.5, 1, 0.1, 0.1, 0.1, 0.01);
            }
         }
      }

      if (this.liveTicks % 20L == 0L && sec >= LIMIT) {
         this.finish(-1);
      }
   }

   private boolean floor(Block b) {
      return b.getType() == Material.SNOW_BLOCK && (b.getY() == FLOORS[0] || b.getY() == FLOORS[1]) && this.inside(b.getLocation());
   }

   boolean canBreak(Player p, Block b) {
      return this.liveTicks >= 60L && this.floor(b);
   }

   void onBreak(BlockBreakEvent e) {
      if (!this.canBreak(e.getPlayer(), e.getBlock())) {
         e.setCancelled(true);
      } else {
         e.setDropItems(false);
         e.setExpToDrop(0);
         Player p = e.getPlayer();
         int have = 0;

         for (ItemStack it : p.getInventory().getContents()) {
            if (it != null && it.getType() == Material.SNOWBALL) {
               have += it.getAmount();
            }
         }

         if (have < 16) {
            p.getInventory().addItem(new ItemStack(Material.SNOWBALL));
         }
      }
   }

   void onProjectileHit(ProjectileHitEvent e) {
      Block b = e.getHitBlock();
      if (e.getEntity() instanceof Snowball && b != null && this.floor(b) && this.liveTicks >= 60L) {
         b.setType(Material.AIR, false);
         this.world.playSound(b.getLocation(), Sound.BLOCK_SNOW_BREAK, 1.0F, 1.0F);
      }
   }

   void onDamage(EntityDamageEvent e, Player victim, Player attacker) {
      if (e.getCause() == EntityDamageEvent.DamageCause.VOID) {
         return;
      }

      if (e instanceof EntityDamageByEntityEvent && attacker != null) {
         e.setDamage(0.0);
      } else {
         e.setCancelled(true);
      }
   }

   boolean died(Player p, Player killer) {
      return true;
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§fKalan: §a" + this.alive.size());
      out.add("§0");
      out.add("§fSüre: §7" + time(this.liveTicks / 20L));
      long melt = MELT_AT - this.liveTicks / 20L;
      out.add(melt > 0L ? "§fErime: §e" + time(melt) : "§c§lKar eriyor!");
      out.add("§1");
      out.add("§7Altını oy, düşür!");
      return out;
   }

   String actionBar(Player p) {
      return this.alive.contains(p.getUniqueId()) ? "§fKalan oyuncu: §a" + this.alive.size() + " §8• §7Kartopu bloğu deler" : null;
   }
}
