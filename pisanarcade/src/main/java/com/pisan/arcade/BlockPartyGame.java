package com.pisan.arcade;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.ItemStack;

/** Blok Partisi: müzik çalarken dans et; durunca gösterilen renge koş, diğer renkler yok olur. */
final class BlockPartyGame extends ArcadeGame {
   private static final int HALF = 15;
   private static final int CELL = 3;
   private static final int FLOOR_Y = BASE_Y + 4;
   private static final int MAX_ROUNDS = 40;
   private static final String[] COLORS = new String[]{
      "WHITE", "ORANGE", "MAGENTA", "LIGHT_BLUE", "YELLOW", "LIME", "PINK", "GRAY", "CYAN", "PURPLE", "BLUE", "BROWN", "GREEN", "RED", "BLACK"
   };
   private static final String[] NAMES = new String[]{
      "§fBEYAZ", "§6TURUNCU", "§dMACENTA", "§bAÇIK MAVİ", "§eSARI", "§aAÇIK YEŞİL", "§dPEMBE", "§8GRİ", "§3TURKUAZ", "§5MOR", "§9MAVİ", "§6KAHVE",
      "§2YEŞİL", "§cKIRMIZI", "§0SİYAH"
   };
   private static final Sound[] NOTES = new Sound[]{
      Sound.BLOCK_NOTE_BLOCK_HARP, Sound.BLOCK_NOTE_BLOCK_BELL, Sound.BLOCK_NOTE_BLOCK_CHIME, Sound.BLOCK_NOTE_BLOCK_XYLOPHONE, Sound.BLOCK_NOTE_BLOCK_PLING
   };
   private static final float[] MELODY = new float[]{0.7F, 0.94F, 1.12F, 1.4F, 1.12F, 0.94F, 1.06F, 1.26F, 1.6F, 1.26F, 1.06F, 0.84F};
   private final Random random = new Random();

   private enum Phase {
      DANCE,
      RUSH,
      FALL
   }

   private Phase phase = Phase.DANCE;
   private long phaseEnd;
   private int round;
   private int color = -1;
   private long rushLength;

   BlockPartyGame(Arcade arcade, ArcadeMode mode, int slot) {
      super(arcade, mode, slot);
   }

   int radius() {
      return HALF + 3;
   }

   int minY() {
      return FLOOR_Y - 8;
   }

   int maxY() {
      return BASE_Y + 34;
   }

   Location spectateSpot() {
      Location l = this.at(0.0, FLOOR_Y + 14, 0.0);
      l.setPitch(80.0F);
      return l;
   }

   private Material concrete(int c) {
      return mat(COLORS[c] + "_CONCRETE", Material.WHITE_WOOL);
   }

   private void pattern() {
      int cells = (HALF * 2 + 1 + CELL - 1) / CELL;
      int[][] grid = new int[cells][cells];

      for (int cx = 0; cx < cells; cx++) {
         for (int cz = 0; cz < cells; cz++) {
            if (cx > 0 && this.random.nextInt(4) == 0) {
               grid[cx][cz] = grid[cx - 1][cz];
            } else if (cz > 0 && this.random.nextInt(4) == 0) {
               grid[cx][cz] = grid[cx][cz - 1];
            } else {
               grid[cx][cz] = this.random.nextInt(COLORS.length);
            }
         }
      }

      for (int dx = -HALF; dx <= HALF; dx++) {
         for (int dz = -HALF; dz <= HALF; dz++) {
            this.set(dx, FLOOR_Y, dz, this.concrete(grid[(dx + HALF) / CELL][(dz + HALF) / CELL]));
         }
      }
   }

   void buildMap() {
      this.pattern();

      for (int dx = -HALF - 1; dx <= HALF + 1; dx++) {
         for (int dz = -HALF - 1; dz <= HALF + 1; dz++) {
            if (Math.abs(dx) == HALF + 1 || Math.abs(dz) == HALF + 1) {
               for (int y = FLOOR_Y - 1; y <= FLOOR_Y + 4; y++) {
                  boolean light = (dx + dz & 3) == 0;
                  this.set(dx, y, dz, y == FLOOR_Y + 4 || light ? Material.SEA_LANTERN : mat("MAGENTA_STAINED_GLASS", Material.GLASS));
               }
            }
         }
      }
   }

   void begin() {
      List<Player> ps = this.online();
      int i = 0;

      for (Player p : ps) {
         double a = Math.PI * 2.0 * i++ / Math.max(1, ps.size());
         double d = ps.size() == 1 ? 0.0 : HALF * 0.6;
         Location spawn = this.at(Math.cos(a) * d, FLOOR_Y + 1, Math.sin(a) * d);
         this.plugin.teleport(p, spawn);
         p.setGameMode(org.bukkit.GameMode.ADVENTURE);
      }

      this.message("§d§lBLOK PARTİSİ §8» §7Müzik durunca gösterilen §frenge §7koş. Diğer renkler yok olur!");
      this.startDance(80L);
   }

   private void startDance(long length) {
      this.phase = Phase.DANCE;
      this.phaseEnd = this.liveTicks + length;
      this.color = -1;

      for (Player p : this.online()) {
         if (this.alive.contains(p.getUniqueId())) {
            p.getInventory().clear();
         }
      }
   }

   private void startRush() {
      Set<Integer> present = new LinkedHashSet<>();

      for (int dx = -HALF; dx <= HALF; dx += 2) {
         for (int dz = -HALF; dz <= HALF; dz += 2) {
            String n = this.block(dx, FLOOR_Y, dz).getType().name();

            for (int c = 0; c < COLORS.length; c++) {
               if (n.equals(COLORS[c] + "_CONCRETE")) {
                  present.add(c);
               }
            }
         }
      }

      List<Integer> list = new ArrayList<>(present);
      this.color = list.isEmpty() ? this.random.nextInt(COLORS.length) : list.get(this.random.nextInt(list.size()));
      this.round++;
      this.rushLength = Math.max(22L, 100L - this.round * 6L);
      this.phase = Phase.RUSH;
      this.phaseEnd = this.liveTicks + this.rushLength;
      ItemStack item = Menus.item(this.concrete(this.color), NAMES[this.color], "§7Bu renge koş!");

      for (Player p : this.online()) {
         if (this.alive.contains(p.getUniqueId())) {
            for (int s = 0; s < 9; s++) {
               p.getInventory().setItem(s, item);
            }
         }

         p.sendTitle(NAMES[this.color], "§7Tur " + this.round + " • koş!", 0, (int)this.rushLength, 5);
         p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASEDRUM, 1.0F, 0.6F);
      }
   }

   private void drop() {
      Material keep = this.concrete(this.color);

      for (int dx = -HALF; dx <= HALF; dx++) {
         for (int dz = -HALF; dz <= HALF; dz++) {
            Block b = this.block(dx, FLOOR_Y, dz);
            if (b.getType() != keep) {
               b.setType(Material.AIR, false);
            }
         }
      }

      this.phase = Phase.FALL;
      this.phaseEnd = this.liveTicks + 60L;
      this.sound(Sound.ENTITY_GENERIC_EXPLODE, 1.4F);
   }

   void live() {
      for (Player p : this.online()) {
         if (this.alive.contains(p.getUniqueId()) && p.getLocation().getY() < FLOOR_Y - 3) {
            this.kill(p, EntityDamageEvent.DamageCause.VOID);
         }
      }

      if (this.state != State.LIVE) {
         return;
      }

      switch (this.phase) {
         case DANCE:
            if (this.liveTicks % 5L == 0L) {
               float pitch = MELODY[(int)(this.liveTicks / 5L % MELODY.length)];
               Sound s = NOTES[(int)(this.liveTicks / 40L % NOTES.length)];

               for (Player p : this.online()) {
                  p.playSound(p.getLocation(), s, 0.8F, pitch);
               }
            }

            if (this.liveTicks >= this.phaseEnd) {
               this.startRush();
            }
            break;
         case RUSH:
            if (this.liveTicks % 10L == 0L) {
               this.sound(Sound.BLOCK_NOTE_BLOCK_HAT, 1.0F + (float)(this.phaseEnd - this.liveTicks) / this.rushLength);
            }

            if (this.liveTicks >= this.phaseEnd) {
               this.drop();
            }
            break;
         case FALL:
            if (this.liveTicks >= this.phaseEnd) {
               if (this.round >= MAX_ROUNDS) {
                  this.finish(-1);
                  return;
               }

               for (Player p : this.online()) {
                  if (this.alive.contains(p.getUniqueId())) {
                     this.arcade.stats.add(p.getUniqueId(), "xp", 2);
                  }
               }

               this.pattern();
               this.startDance(60L + this.random.nextInt(60));
            }
      }
   }

   void onDamage(EntityDamageEvent e, Player victim, Player attacker) {
      if (e.getCause() != EntityDamageEvent.DamageCause.VOID) {
         e.setCancelled(true);
      }
   }

   boolean died(Player p, Player killer) {
      return true;
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§fTur: §d" + this.round);
      out.add("§fKalan: §a" + this.alive.size());
      out.add("§0");
      out.add("§fRenk: " + (this.color < 0 ? "§7♪ müzik..." : NAMES[this.color]));
      out.add("§1");
      out.add("§7Müzik durunca koş!");
      return out;
   }

   String actionBar(Player p) {
      if (!this.alive.contains(p.getUniqueId())) {
         return null;
      } else if (this.phase == Phase.RUSH) {
         long left = Math.max(0L, this.phaseEnd - this.liveTicks);
         int bars = (int)(20L * left / Math.max(1L, this.rushLength));
         return NAMES[this.color] + " §8[§a" + "|".repeat(bars) + "§7" + "|".repeat(20 - bars) + "§8]";
      } else {
         return this.phase == Phase.DANCE ? "§d♪ §fDans et... §d♪" : "§7Tur " + this.round + " bitti";
      }
   }
}
