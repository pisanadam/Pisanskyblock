package com.pisan.core;

import org.bukkit.*;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/** 3B kasalar: lobideki kasalarin modeli ve acilis animasyonu (yalniz kaynak paketi olanlar gorur). */
final class CrateShow {
    private final PisanCore plugin;
    private final Map<String, Rig> fixed = new HashMap<>(); // "x;y;z" -> lobideki kasa
    private final List<Entity> flat = new ArrayList<>();
    private final Set<Rig> busy = new HashSet<>();

    CrateShow(PisanCore plugin) { this.plugin = plugin; }

    void clear() { for (Rig r : fixed.values()) r.remove(); fixed.clear(); for (Entity e : flat) e.remove(); flat.clear(); }

    /** Lobideki kasa blogu: tiklanabilir bariyer + paketi olana 3B model, olmayana normal sandik gorunumu. */
    void place(String key, Location block, String crate, Location look) {
        if (!Rig.exists("kasa_" + crate)) return;
        block.getBlock().setType(Material.BARRIER, false);
        Location at = block.clone().add(.5, 0, .5);
        at.setYaw((float) Math.toDegrees(Math.atan2(-(look.getX() - at.getX()), look.getZ() - at.getZ())));
        Rig r = new Rig("kasa_" + crate, at, 1.15f, 0);
        fixed.put(key, r);
        flat.add(at.getWorld().spawn(at.clone().add(0, .5, 0), ItemDisplay.class, d -> { d.setPersistent(false); d.setItemStack(new ItemStack(Material.CHEST)); d.setRotation(at.getYaw() + 180, 0); }));
        plugin.pack().onlyFlat(flat.get(flat.size() - 1));
    }

    /** Oyuncunun onunde (ya da lobideki kasada) acilis gosterisi; bitince 'end'. */
    void play(Player p, String crate, ItemStack prize, String key, Runnable end) {
        Rig own = key == null ? null : fixed.get(key);
        if (own != null && (!own.valid() || busy.contains(own))) { end.run(); return; }
        Rig r = own;
        Location at;
        if (r == null) {
            Location l = p.getLocation();
            var dir = l.getDirection().setY(0);
            if (dir.lengthSquared() < 1e-4) dir.setX(1);
            at = l.clone().add(dir.normalize().multiply(2.2));
            at.setYaw(l.getYaw() + 180); at.setPitch(0);
            r = new Rig("kasa_" + crate, at, 1.1f, 0);
        } else at = r.any().getLocation();
        Rig rig = r;
        busy.add(rig);
        plugin.pack().sound(at, "kasa_ac", Sound.BLOCK_ENDER_CHEST_OPEN, 1f, 1f);
        ItemDisplay item = at.getWorld().spawn(at.clone().add(0, .55, 0), ItemDisplay.class, d -> {
            d.setVisibleByDefault(false); d.setPersistent(false); d.setItemStack(prize); d.setBillboard(org.bukkit.entity.Display.Billboard.VERTICAL);
            d.setTransformation(size(0, 0)); d.setItemDisplayTransform(ItemDisplay.ItemDisplayTransform.GUI); d.setBrightness(new org.bukkit.entity.Display.Brightness(15, 15));
        });
        plugin.pack().only3d(item);
        new BukkitRunnable() {
            int t;
            @Override public void run() {
                if (!rig.valid() || !p.isOnline()) { finish(); return; }
                if (t <= 14) { double s = Math.sin(t * 1.6) * (2 + t * .45); rig.pose(k -> Rig.rot(0, 0, 0, s * .12, 0, 0), 1); } // titreme
                if (t == 16) { rig.pose(k -> k.equals("kapak") ? Rig.rot(105, 0, 0) : Rig.Pose.ZERO, 7); at.getWorld().spawnParticle(Particle.END_ROD, at.clone().add(0, .8, 0), 24, .2, .2, .2, .08); }
                if (t == 18) { item.setInterpolationDelay(0); item.setInterpolationDuration(12); item.setTransformation(size(.55f, .75f)); }
                if (t == 24) at.getWorld().spawnParticle(Particle.TOTEM_OF_UNDYING, at.clone().add(0, 1.1, 0), 30, .2, .3, .2, .25);
                if (t == 62) { rig.pose(k -> Rig.Pose.ZERO, 6); item.remove(); }
                if (t >= 69) finish();
                t++;
            }
            private void finish() { cancel(); item.remove(); busy.remove(rig); if (own == null) rig.remove(); else if (rig.valid()) rig.pose(k -> Rig.Pose.ZERO, 0); end.run(); }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private static Transformation size(float s, float up) { return new Transformation(new Vector3f(0, up, 0), new Quaternionf(), new Vector3f(s, s, s), new Quaternionf()); }
}
