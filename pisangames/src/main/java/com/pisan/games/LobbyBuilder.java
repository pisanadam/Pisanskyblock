package com.pisan.games;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;

/**
 * Spawn etrafina havada duran lobi platformunu (bloklar) kurar. Portallar, 3D isimler ve diger
 * susler blok degil varliktir; onlari {@link LobbyDecor} kurar ve surekli yerinde tutar.
 * Zemin bloklarinin gorunumunu lobi kaynak paketi degistirir (mermer, neon cizgili mor karo vb.).
 */
public final class LobbyBuilder {
    /** Lobi duzeni degistikce artir: canli sunucuda eski lobi acilista otomatik yeniden kurulur. */
    public static final int VERSION = 2;
    private static final int R = 16;
    private final PisanGames plugin;

    public LobbyBuilder(PisanGames plugin) { this.plugin = plugin; }

    public void build(Location spawn) {
        World w = spawn.getWorld();
        int cx = spawn.getBlockX(), cy = spawn.getBlockY() - 1, cz = spawn.getBlockZ();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) w.getChunkAt((cx >> 4) + x, (cz >> 4) + z).load();

        for (int dx = -R - 4; dx <= R + 4; dx++) for (int dz = -R - 8; dz <= R + 4; dz++) {
            for (int dy = -2; dy <= 20; dy++) set(w, cx + dx, cy + dy, cz + dz, Material.AIR);
            double d = Math.sqrt(dx * dx + dz * dz);
            if (d > R + 0.5) continue;
            Material m;
            if (d > R - 0.7) m = Material.PURPLE_CONCRETE;                       // neon kenar
            else if (d > R - 1.7) m = Material.POLISHED_BLACKSTONE_BRICKS;        // koyu metal bant
            else if (d < 1) m = Material.SEA_LANTERN;                             // ortada parlayan amblem
            else if (d < 2.5) m = Material.AMETHYST_BLOCK;
            else if (Math.abs(d - LobbyDecor.PORTAL_RING) < 1.6 && dz < -3) m = Material.POLISHED_BLACKSTONE_BRICKS; // portal yolu
            else if (((int) Math.floor(d)) % 4 == 0) m = Material.PURPUR_BLOCK;   // mor neon karolar
            else m = Material.SMOOTH_QUARTZ;                                      // beyaz mermer
            set(w, cx + dx, cy, cz + dz, m);
            set(w, cx + dx, cy - 1, cz + dz, Material.BLACKSTONE);
            if (d > R - 0.7) set(w, cx + dx, cy + 1, cz + dz, Material.PURPLE_STAINED_GLASS);
        }
        // eski plaka kayitlari artik kullanilmiyor
        plugin.getConfig().set("plates", null);
        plugin.getConfig().set("spawn.yaw", 180.0);
        plugin.getConfig().set("lobby-version", VERSION);
        plugin.getConfig().set("built", true);
        plugin.saveConfig();
    }

    private static void set(World w, int x, int y, int z, Material m) {
        Block b = w.getBlockAt(x, y, z);
        if (b.getType() != m) b.setType(m, false);
    }
}
