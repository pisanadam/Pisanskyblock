package com.pisan.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.ItemStack;

/** SkyWars Solo/İkili: her takım kendi adasında kafeste başlar, sandıkları yağmalar, son kalan kazanır. */
final class SkyWarsGame extends ArcadeGame {
   private static final int ISLAND_Y = BASE_Y + 6;
   private static final int[] EVENT_AT = new int[]{240, 480, 660, 720};
   private static final String[] EVENT_NAMES = new String[]{"Sandık yenileme", "Sandık yenileme", "Ölüm maçı", "Oyun sonu"};
   private final List<Block> chests = new ArrayList<>();
   private final List<Block> middleChests = new ArrayList<>();
   private final List<Block> cages = new ArrayList<>();
   private final Map<UUID, Location> spawns = new HashMap<>();
   private final Random random = new Random();
   private int r;
   private int eventIndex;
   private boolean cagesOpen;

   SkyWarsGame(Arcade arcade, ArcadeMode mode, int slot) {
      super(arcade, mode, slot);
   }

   int radius() {
      return (this.r == 0 ? 38 : this.r) + 12;
   }

   int minY() {
      return BASE_Y - 20;
   }

   int maxY() {
      return BASE_Y + 50;
   }

   boolean hunger() {
      return true;
   }

   void buildMap() {
      int n = this.teamCount;
      this.r = n <= 4 ? 26 : (n <= 8 ? 32 : 37);
      Random rnd = new Random(this.slot * 17L + n);

      for (int t = 0; t < n; t++) {
         double a = -Math.PI / 2.0 + Math.PI * 2.0 * t / n;
         int cx = (int)Math.round(Math.cos(a) * this.r);
         int cz = (int)Math.round(Math.sin(a) * this.r);
         this.island(cx, cz, 4, rnd, false);
         int fx = (int)Math.signum(Math.round(-Math.cos(a)));
         int fz = (int)Math.signum(Math.round(-Math.sin(a)));
         int rx = -fz;
         int rz = fx;
         if (fx == 0 && fz == 0) {
            fx = 1;
         }

         this.chest(cx - fx * 2 + rx * 2, cz - fz * 2 + rz * 2, false);
         this.chest(cx - fx * 2 - rx * 2, cz - fz * 2 - rz * 2, false);
         this.tree(cx - fx * 3, cz - fz * 3);
         this.set(cx + fx * 3, ISLAND_Y, cz + fz * 3, this.dyed(t, "WOOL"));
      }

      int mid = Math.max(2, n / 2);
      double mr = this.r * 0.55;

      for (int i = 0; i < mid; i++) {
         double a = -Math.PI / 2.0 + Math.PI * 2.0 * (i + 0.5) / mid;
         int x = (int)Math.round(Math.cos(a) * mr);
         int z = (int)Math.round(Math.sin(a) * mr);
         this.island(x, z, 3, rnd, true);
         this.chest(x, z, false);
      }

      this.island(0, 0, 7, rnd, true);

      for (int[] c : new int[][]{{-2, -2}, {2, -2}, {-2, 2}, {2, 2}}) {
         this.chest(c[0], c[1], true);
      }

      this.set(0, ISLAND_Y + 1, 0, Material.ENCHANTING_TABLE);
      this.set(0, ISLAND_Y, 0, Material.BOOKSHELF);
      this.set(3, ISLAND_Y + 1, 0, Material.ANVIL);
      this.set(-3, ISLAND_Y + 1, 0, Material.CRAFTING_TABLE);
      this.refill(true);
   }

   private void island(int cx, int cz, int radius, Random rnd, boolean stone) {
      for (int dx = -radius; dx <= radius; dx++) {
         for (int dz = -radius; dz <= radius; dz++) {
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d <= radius + 0.4) {
               this.set(cx + dx, ISLAND_Y, cz + dz, stone && rnd.nextInt(3) == 0 ? Material.MOSSY_COBBLESTONE : Material.GRASS_BLOCK);
               int depth = (int)Math.round((radius + 0.6 - d) * 1.1) + rnd.nextInt(2);

               for (int k = 1; k <= depth; k++) {
                  Material m = k <= 2 ? Material.DIRT : (rnd.nextInt(7) == 0 ? (rnd.nextBoolean() ? Material.IRON_ORE : Material.COAL_ORE) : Material.STONE);
                  this.set(cx + dx, ISLAND_Y - k, cz + dz, m);
               }
            }
         }
      }
   }

   private void tree(int x, int z) {
      for (int y = 1; y <= 4; y++) {
         this.set(x, ISLAND_Y + y, z, Material.OAK_LOG);
      }

      for (int dx = -2; dx <= 2; dx++) {
         for (int dz = -2; dz <= 2; dz++) {
            for (int y = 3; y <= 5; y++) {
               if ((dx != 0 || dz != 0 || y == 5) && Math.abs(dx) + Math.abs(dz) <= (y == 5 ? 1 : 3) && this.block(x + dx, ISLAND_Y + y, z + dz).getType() == Material.AIR) {
                  this.set(x + dx, ISLAND_Y + y, z + dz, Material.OAK_LEAVES);
               }
            }
         }
      }
   }

   private void chest(int x, int z, boolean middle) {
      Block b = this.block(x, ISLAND_Y + 1, z);
      b.setType(Material.CHEST, false);
      (middle ? this.middleChests : this.chests).add(b);
   }

   private void refill(boolean first) {
      for (Block b : this.chests) {
         if (b.getState() instanceof Chest) {
            SkywarsLoot.fill(((Chest)b.getState()).getBlockInventory(), false, this.random);
         }
      }

      for (Block b : this.middleChests) {
         if (b.getState() instanceof Chest) {
            SkywarsLoot.fill(((Chest)b.getState()).getBlockInventory(), true, this.random);
         }
      }

      if (!first) {
         this.title("§e§lSANDIKLAR YENİLENDİ", "");
         this.sound(Sound.BLOCK_CHEST_OPEN, 1.0F);
      }
   }

   void begin() {
      int n = this.teamCount;
      Map<Integer, Integer> used = new HashMap<>();

      for (Player p : this.online()) {
         int t = this.team.get(p.getUniqueId());
         int k = used.merge(t, 1, Integer::sum) - 1;
         double a = -Math.PI / 2.0 + Math.PI * 2.0 * t / n;
         double side = this.mode.teamSize > 1 ? (k == 0 ? -1.5 : 1.5) : 0.0;
         double px = Math.cos(a) * (this.r + 1) - Math.sin(a) * side;
         double pz = Math.sin(a) * (this.r + 1) + Math.cos(a) * side;
         Location spawn = this.at(Math.round(px), ISLAND_Y + 3, Math.round(pz));
         spawn.setYaw((float)Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a))) + 0.0F);
         spawn.setYaw(BedWarsGame.yaw((int)Math.signum(Math.round(-Math.cos(a))), (int)Math.signum(Math.round(-Math.sin(a)))));
         this.cage(spawn.getBlock());
         this.spawns.put(p.getUniqueId(), spawn);
         this.plugin.teleport(p, spawn);
         p.setGameMode(org.bukkit.GameMode.SURVIVAL);
      }

      this.message("§b§lSKYWARS §8» §7Sandıkları yağmala, köprü kur, son kalan " + (this.mode.teamSize > 1 ? "takım" : "oyuncu") + " kazanır!");
   }

   private void cage(Block feet) {
      for (int dx = -1; dx <= 1; dx++) {
         for (int dz = -1; dz <= 1; dz++) {
            for (int dy = -1; dy <= 3; dy++) {
               boolean wall = Math.abs(dx) == 1 || Math.abs(dz) == 1 || dy == -1 || dy == 3;
               if (wall) {
                  Block b = feet.getRelative(dx, dy, dz);
                  if (b.getType() == Material.AIR) {
                     b.setType(Material.GLASS, false);
                     this.cages.add(b);
                  }
               }
            }
         }
      }
   }

   void live() {
      long sec = this.liveTicks / 20L;
      if (!this.cagesOpen) {
         if (this.liveTicks % 20L == 0L && sec < 5L) {
            this.title("§e§l" + (5L - sec), "§7Kafesler açılıyor...");
            this.sound(Sound.BLOCK_NOTE_BLOCK_HAT, 1.2F);
         }

         if (sec >= 5L) {
            this.cagesOpen = true;

            for (Block b : this.cages) {
               if (b.getType() == Material.GLASS) {
                  b.setType(Material.AIR, false);
               }
            }

            this.title("§a§lBAŞLA!", "§7Sandıkları yağmala!");
            this.sound(Sound.ENTITY_ENDER_DRAGON_GROWL, 1.4F);
         }
      }

      if (this.liveTicks % 20L == 0L) {
         while (this.eventIndex < EVENT_AT.length && sec >= EVENT_AT[this.eventIndex]) {
            int i = this.eventIndex++;
            if (i <= 1) {
               this.refill(false);
            } else if (i == 2) {
               this.title("§c§lÖLÜM MAÇI", "§7Herkes yavaşça zayıflıyor!");
            } else {
               this.finish(-1);
               return;
            }
         }

         if (this.eventIndex >= 3) {
            for (Player p : this.online()) {
               if (this.alive.contains(p.getUniqueId())) {
                  p.damage(1.0);
               }
            }
         }
      }
   }

   boolean canPlace(Player p, Block b) {
      if (!this.cagesOpen) {
         return false;
      } else if (!this.insideBuild(b)) {
         p.sendMessage("§cHarita sınırı.");
         return false;
      } else {
         return true;
      }
   }

   boolean canBreak(Player p, Block b) {
      return this.cagesOpen && this.insideBuild(b) && b.getType() != Material.BARRIER;
   }

   void onBreak(BlockBreakEvent e) {
      if (!this.canBreak(e.getPlayer(), e.getBlock())) {
         e.setCancelled(true);
      }
   }

   void onExplode(EntityExplodeEvent e) {
      e.blockList().removeIf(b -> !this.insideBuild(b));
      e.setYield(0.3F);
   }

   boolean died(Player p, Player killer) {
      for (ItemStack i : p.getInventory().getContents()) {
         if (i != null && i.getType() != Material.AIR) {
            p.getWorld().dropItemNaturally(p.getLocation(), i);
         }
      }

      p.getInventory().clear();
      return true;
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      long sec = this.liveTicks / 20L;
      if (this.eventIndex < EVENT_AT.length) {
         out.add("§f" + EVENT_NAMES[this.eventIndex] + ": §a" + time(EVENT_AT[this.eventIndex] - sec));
      }

      out.add("§0");
      out.add("§fKalan oyuncu: §a" + this.alive.size());
      if (this.mode.teamSize > 1) {
         int teams = 0;

         for (int t = 0; t < this.teamCount; t++) {
            if (this.aliveIn(t) > 0) {
               teams++;
            }
         }

         out.add("§fKalan takım: §a" + teams);
      }

      out.add("§1");
      out.add("§fSüre: §7" + time(sec));
      return out;
   }

   String actionBar(Player p) {
      return this.participants.contains(p.getUniqueId()) ? "§fÖldürme §a" + this.kills.getOrDefault(p.getUniqueId(), 0) + " §8• §fKalan §a" + this.alive.size() : null;
   }
}
