package com.pisan.arcade;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerToggleFlightEvent;
import org.bukkit.util.Vector;

/** TNT Run: bastığın blok kısa süre sonra yok olur; en son düşen kazanır. Üç kat, çift zıplama. */
final class TntRunGame extends ArcadeGame {
   private static final int RADIUS = 16;
   private static final int[] FLOORS = new int[]{BASE_Y + 24, BASE_Y + 14, BASE_Y + 4};
   private static final int DELAY = 7;
   private final Map<Long, Long> falling = new LinkedHashMap<>();
   private final Map<UUID, Integer> jumps = new HashMap<>();
   private final List<UUID> outOrder = new ArrayList<>();

   TntRunGame(Arcade arcade, ArcadeMode mode, int slot) {
      super(arcade, mode, slot);
   }

   int radius() {
      return RADIUS + 6;
   }

   int minY() {
      return FLOORS[2] - 6;
   }

   int maxY() {
      return BASE_Y + 40;
   }

   Location spectateSpot() {
      Location l = this.at(0.0, FLOORS[0] + 12, 0.0);
      l.setPitch(70.0F);
      return l;
   }

   void buildMap() {
      Material[] tops = new Material[]{Material.SAND, Material.RED_SAND, Material.GRAVEL};

      for (int f = 0; f < FLOORS.length; f++) {
         int y = FLOORS[f];

         for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
               double d = Math.sqrt(dx * dx + dz * dz);
               if (d <= RADIUS + 0.3) {
                  boolean ring = d > RADIUS - 1.2 && (dx + dz & 1) == 0;
                  this.set(dx, y, dz, ring ? mat("ORANGE_CONCRETE_POWDER", Material.SAND) : tops[f]);
                  this.set(dx, y - 1, dz, Material.TNT);
               }
            }
         }
      }

      for (int a = 0; a < 360; a += 3) {
         double rad = Math.toRadians(a);
         int x = (int)Math.round(Math.cos(rad) * (RADIUS + 2));
         int z = (int)Math.round(Math.sin(rad) * (RADIUS + 2));

         for (int y = FLOORS[2] - 2; y <= FLOORS[0] + 5; y++) {
            this.set(x, y, z, y % 5 == 0 ? Material.SEA_LANTERN : mat("ORANGE_STAINED_GLASS", Material.GLASS));
         }
      }
   }

   void begin() {
      List<Player> ps = this.online();
      int i = 0;

      for (Player p : ps) {
         double a = Math.PI * 2.0 * i++ / Math.max(1, ps.size());
         double d = ps.size() == 1 ? 0.0 : RADIUS * 0.55;
         Location spawn = this.at(Math.cos(a) * d, FLOORS[0] + 1, Math.sin(a) * d);
         spawn.setYaw((float)Math.toDegrees(Math.atan2(Math.cos(a), -Math.sin(a))) + 90.0F);
         this.plugin.teleport(p, spawn);
         p.setGameMode(GameMode.ADVENTURE);
         this.jumps.put(p.getUniqueId(), 3);
         p.setAllowFlight(true);
         p.getInventory().setItem(4, Menus.item(Material.FEATHER, "§f§lÇİFT ZIPLAMA §7(boşluk ×2)", "§73 hakkın var"));
         p.getInventory().getItem(4).setAmount(3);
      }

      this.message("§6§lTNT RUN §8» §7Durma! Bastığın blok düşer. §fBoşluğa iki kez bas: §ççift zıplama §7(3 hak).");
   }

   void live() {
      if (this.liveTicks < 60L) {
         if (this.liveTicks % 20L == 0L) {
            this.title("§e§l" + (3L - this.liveTicks / 20L), "§7Koşmaya hazırlan!");
         }

         return;
      }

      if (this.liveTicks == 60L) {
         this.title("§a§lKOŞ!", "");
         this.sound(Sound.ENTITY_TNT_PRIMED, 1.0F);
      }

      for (Player p : this.online()) {
         if (this.alive.contains(p.getUniqueId())) {
            Location l = p.getLocation();
            double[][] corners = new double[][]{{-0.3, -0.3}, {0.3, -0.3}, {-0.3, 0.3}, {0.3, 0.3}};

            for (double[] c : corners) {
               Block under = this.world.getBlockAt((int)Math.floor(l.getX() + c[0]), (int)Math.floor(l.getY() - 0.2), (int)Math.floor(l.getZ() + c[1]));
               if (this.floorBlock(under)) {
                  this.falling.putIfAbsent(key(under), this.liveTicks + DELAY);
               }
            }

            if (p.isOnGround() && !p.getAllowFlight() && this.jumps.getOrDefault(p.getUniqueId(), 0) > 0) {
               p.setAllowFlight(true);
            }

            if (l.getY() < FLOORS[2] - 3) {
               this.kill(p, EntityDamageEvent.DamageCause.VOID);
            }
         }
      }

      Iterator<Map.Entry<Long, Long>> it = this.falling.entrySet().iterator();

      while (it.hasNext()) {
         Map.Entry<Long, Long> e = it.next();
         if (e.getValue() > this.liveTicks) {
            break;
         }

         it.remove();
         long k = e.getKey();
         int x = (int)(k >> 38);
         if (x >= 33554432) {
            x -= 67108864;
         }

         int z = (int)(k >> 12 & 67108863L);
         if (z >= 33554432) {
            z -= 67108864;
         }

         int y = (int)(k & 4095L) - 2048;
         Block top = this.world.getBlockAt(x, y, z);
         if (this.floorBlock(top)) {
            top.setType(Material.AIR, false);
            Block tnt = top.getRelative(0, -1, 0);
            if (tnt.getType() == Material.TNT) {
               tnt.setType(Material.AIR, false);
            }

            if ((x + z & 3) == 0) {
               this.world.spawnParticle(Particle.CLOUD, x + 0.5, y + 0.5, z + 0.5, 1, 0.1, 0.1, 0.1, 0.01);
            }
         }
      }

      if (this.liveTicks % 20L == 0L && this.liveTicks / 20L >= 600L) {
         this.finish(-1);
      }
   }

   private boolean floorBlock(Block b) {
      String n = b.getType().name();
      return (n.equals("SAND") || n.equals("RED_SAND") || n.equals("GRAVEL") || n.endsWith("CONCRETE_POWDER")) && this.inside(b.getLocation());
   }

   void onToggleFlight(PlayerToggleFlightEvent e) {
      Player p = e.getPlayer();
      if (this.state == State.LIVE && this.alive.contains(p.getUniqueId())) {
         e.setCancelled(true);
         p.setFlying(false);
         p.setAllowFlight(false);
         int left = this.jumps.getOrDefault(p.getUniqueId(), 0);
         if (left > 0 && this.liveTicks >= 60L) {
            this.jumps.put(p.getUniqueId(), left - 1);
            Vector v = p.getLocation().getDirection().setY(0).normalize().multiply(0.9).setY(0.85);
            p.setVelocity(v);
            p.playSound(p.getLocation(), Sound.ENTITY_BAT_TAKEOFF, 1.0F, 1.2F);
            if (left - 1 > 0) {
               p.getInventory().getItem(4).setAmount(left - 1);
            } else {
               p.getInventory().setItem(4, null);
            }
         }
      }
   }

   void onDamage(EntityDamageEvent e, Player victim, Player attacker) {
      if (e.getCause() != EntityDamageEvent.DamageCause.VOID) {
         e.setCancelled(true);
      }
   }

   boolean died(Player p, Player killer) {
      this.outOrder.add(p.getUniqueId());
      p.setAllowFlight(false);
      return true;
   }

   List<String> sidebar(Player viewer) {
      List<String> out = new ArrayList<>();
      out.add("§fKalan: §a" + this.alive.size());
      out.add("§0");
      out.add("§fSüre: §7" + time(this.liveTicks / 20L));
      out.add("§1");
      out.add("§7Durma, koş!");
      return out;
   }

   String actionBar(Player p) {
      return this.alive.contains(p.getUniqueId()) ? "§fÇift zıplama: §a" + this.jumps.getOrDefault(p.getUniqueId(), 0) + " §8• §fKalan: §a" + this.alive.size() : null;
   }

   void forget(UUID id) {
      this.jumps.remove(id);
   }
}
