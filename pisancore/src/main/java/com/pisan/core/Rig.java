package com.pisan.core;

import org.bukkit.Location;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.ItemDisplay;
import org.bukkit.util.Transformation;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.*;

/**
 * Parcalardan olusan hareketli 3B model (kanat, evcil hayvan, minyon, kasa, boss). Her parca bir ItemDisplay'dir ve
 * yalniz kaynak paketi olanlara gosterilir. Parca listesi pisanpack tarafindan uretilen pack/parcalar.txt'den gelir.
 */
final class Rig {
    private record Part(String name, String parent, Vector3f pivot, float scale) { }
    /** Bir parcanin durusu: derece cinsinden donus + piksel cinsinden kayma. */
    record Pose(float rx, float ry, float rz, float dx, float dy, float dz) { static final Pose ZERO = new Pose(0, 0, 0, 0, 0, 0); }
    interface Anim { Pose pose(String part); }

    private static final Map<String, List<Part>> TYPES = new HashMap<>();
    static PackManager pack;

    static void load(PackManager pm) {
        pack = pm;
        TYPES.clear();
        pm.lines("pack/parcalar.txt", a -> TYPES.computeIfAbsent(a[0], x -> new ArrayList<>()).add(new Part(a[1], a[2],
                new Vector3f(Float.parseFloat(a[3]), Float.parseFloat(a[4]), Float.parseFloat(a[5])), Float.parseFloat(a[6]))));
    }
    static boolean exists(String type) { return TYPES.containsKey(type); }

    static Pose rot(double x, double y, double z) { return new Pose((float) x, (float) y, (float) z, 0, 0, 0); }
    static Pose rot(double x, double y, double z, double dx, double dy, double dz) { return new Pose((float) x, (float) y, (float) z, (float) dx, (float) dy, (float) dz); }

    final String type;
    final float scale;
    /** Modelin tabani, varligin konumuna gore blok cinsinden kayma (yukari / geri). */
    float lift, back;
    private final Map<String, ItemDisplay> parts = new LinkedHashMap<>();

    Rig(String type, Location at, float scale, int teleportTicks) {
        this.type = type; this.scale = scale;
        for (Part p : TYPES.getOrDefault(type, List.of())) {
            ItemDisplay d = at.getWorld().spawn(at, ItemDisplay.class, x -> {
                x.setVisibleByDefault(false);
                x.setPersistent(false);
                x.setItemStack(PackManager.item(type + "_" + p.name()));
                x.setTeleportDuration(teleportTicks);
                x.setViewRange(1.2f);
                x.setTransformation(transform(p, k -> Pose.ZERO));
            });
            parts.put(p.name(), d);
            pack.only3d(d);
        }
    }

    Collection<ItemDisplay> displays() { return parts.values(); }
    ItemDisplay any() { return parts.isEmpty() ? null : parts.values().iterator().next(); }
    boolean valid() { for (ItemDisplay d : parts.values()) if (!d.isValid()) return false; return !parts.isEmpty(); }
    void remove() { for (ItemDisplay d : parts.values()) d.remove(); }
    private org.bukkit.Color tint = org.bukkit.Color.WHITE;
    /** Modeli boyar (yalniz pakette 'tints' tanimli boss_ / yar_ modelleri); beyaz = kendi rengi. */
    void tint(org.bukkit.Color c) {
        if (c.equals(tint)) return;
        tint = c;
        for (ItemDisplay d : parts.values()) {
            var it = d.getItemStack(); var m = it.getItemMeta(); var x = m.getCustomModelDataComponent();
            x.setColors(List.of(c)); m.setCustomModelDataComponent(x); it.setItemMeta(m); d.setItemStack(it);
        }
    }
    void light(int level) { for (ItemDisplay d : parts.values()) d.setBrightness(level < 0 ? null : new Display.Brightness(level, level)); }
    void move(Location l) { for (ItemDisplay d : parts.values()) d.teleport(l); }
    void yaw(float yaw) { for (ItemDisplay d : parts.values()) d.setRotation(yaw, 0); }
    void ride(Entity host) { for (ItemDisplay d : parts.values()) host.addPassenger(d); }
    boolean riding(Entity host) { for (ItemDisplay d : parts.values()) if (!host.equals(d.getVehicle())) return false; return true; }

    /** Durusu 'ticks' surede yumusakca uygular. */
    void pose(Anim a, int ticks) {
        for (Part p : TYPES.getOrDefault(type, List.of())) {
            ItemDisplay d = parts.get(p.name());
            Transformation t = transform(p, a);
            if (d == null || t.equals(d.getTransformation())) continue;
            d.setInterpolationDelay(0);
            d.setInterpolationDuration(ticks);
            d.setTransformation(t);
        }
    }

    private Part part(String name) { for (Part p : TYPES.get(type)) if (p.name().equals(name)) return p; return null; }

    private Transformation transform(Part p, Anim a) {
        Vector3f pos = new Vector3f();
        Quaternionf q = new Quaternionf();
        place(p, a, pos, q);
        // Model on yuzu -Z'dir; ItemDisplay esyayi 180 derece cevirip cizer: konum ve donus ekseni buna gore cevrilir
        Vector3f t = new Vector3f(-pos.x, pos.y, -pos.z).mul(scale / 16f).add(0, lift, -back);
        float s = scale * p.scale();
        return new Transformation(t, new Quaternionf(-q.x, q.y, -q.z, q.w), new Vector3f(s, s, s), new Quaternionf());
    }

    private void place(Part p, Anim a, Vector3f pos, Quaternionf q) {
        Vector3f from = new Vector3f();
        if (!p.parent().equals("-")) { Part up = part(p.parent()); place(up, a, pos, q); from.set(up.pivot()); }
        Pose o = a.pose(p.name());
        if (o == null) o = Pose.ZERO;
        pos.add(q.transform(new Vector3f(p.pivot()).sub(from).add(o.dx(), o.dy(), o.dz())));
        q.mul(new Quaternionf().rotateXYZ((float) Math.toRadians(o.rx()), (float) Math.toRadians(o.ry()), (float) Math.toRadians(o.rz())));
    }
}
