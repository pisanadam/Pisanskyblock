package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.time.ZoneId;
import java.util.*;

/** Ortak kucuk yardimcilar. */
final class Util {
    private Util() { }

    static final ZoneId TZ = ZoneId.of("Europe/Istanbul");

    static ItemStack icon(Material m, String name, String... lore) { return icon(m, name, Arrays.asList(lore)); }

    static ItemStack icon(Material m, String name, List<String> lore) {
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(PisanCore.color(name));
        List<String> l = new ArrayList<>();
        for (String x : lore) l.add(PisanCore.color(x));
        meta.setLore(l);
        meta.addItemFlags(ItemFlag.values());
        it.setItemMeta(meta);
        return it;
    }

    /** Oyuncunun acik menusu yok mu. */
    static boolean noMenu(org.bukkit.entity.Player p) { var t = p.getOpenInventory().getType(); return t == org.bukkit.event.inventory.InventoryType.CRAFTING || t == org.bukkit.event.inventory.InventoryType.CREATIVE; }

    static String itemName(ItemStack it) {
        ItemMeta m = it.getItemMeta();
        if (m != null && m.hasDisplayName()) return m.getDisplayName();
        return CrateManager.pretty(it.getType().name());
    }

    /** Once gecici dosyaya yazar, sonra tek hamlede yerine koyar: kayit sirasinda sunucu cokerse eski dosya saglam kalir. */
    static synchronized void save(org.bukkit.configuration.file.YamlConfiguration y, java.io.File f) throws java.io.IOException {
        java.io.File tmp = new java.io.File(f.getPath() + ".tmp");
        y.save(tmp);
        try { java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING, java.nio.file.StandardCopyOption.ATOMIC_MOVE); }
        catch (java.nio.file.AtomicMoveNotSupportedException e) { java.nio.file.Files.move(tmp.toPath(), f.toPath(), java.nio.file.StandardCopyOption.REPLACE_EXISTING); }
    }

    /** Esyayi verir, sigmayani yere birakir. Olum aninda envanter birazdan silinecegi icin dogrudan yere duser. */
    static void give(org.bukkit.entity.Player p, ItemStack it) {
        if (p.isDead()) { p.getWorld().dropItemNaturally(p.getLocation(), it); return; }
        for (ItemStack left : p.getInventory().addItem(it).values()) p.getWorld().dropItemNaturally(p.getLocation(), left);
    }

    static String encode(ItemStack it) { return Base64.getEncoder().encodeToString(it.serializeAsBytes()); }

    static ItemStack decode(String s) {
        try { return s == null || s.isEmpty() ? null : ItemStack.deserializeBytes(Base64.getDecoder().decode(s)); }
        catch (Throwable t) { return null; }
    }

    /** Derlenen API'de henuz olmayan yeni esya; sunucuda da yoksa yedegi. */
    static Material mat(String n, Material or) { Material m = Material.matchMaterial(n); return m == null ? or : m; }

    static void writeLoc(ConfigurationSection y, String k, Location l) {
        y.set(k + ".world", l.getWorld().getName());
        y.set(k + ".x", l.getX()); y.set(k + ".y", l.getY()); y.set(k + ".z", l.getZ());
        y.set(k + ".yaw", (double) l.getYaw()); y.set(k + ".pitch", (double) l.getPitch());
    }

    static Location readLoc(ConfigurationSection y, String k) {
        World w = Bukkit.getWorld(y.getString(k + ".world", ""));
        if (w == null) return null;
        return new Location(w, y.getDouble(k + ".x"), y.getDouble(k + ".y"), y.getDouble(k + ".z"),
                (float) y.getDouble(k + ".yaw"), (float) y.getDouble(k + ".pitch"));
    }

    static String time(long seconds) {
        long h = seconds / 3600, m = seconds % 3600 / 60;
        if (h > 0) return h + "sa " + m + "dk";
        if (m > 0) return m + "dk " + (seconds % 60) + "sn";
        return seconds + "sn";
    }
}
