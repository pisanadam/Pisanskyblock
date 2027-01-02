package com.pisan.core;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Consumer;

/**
 * SMP'de sabit dogma yeri yoktur: ilk giren ve yatagi olmadan olen herkes rastgele guvenli bir yerde baslar.
 * Birkac yer onceden hazir tutulur (dogma aninda arazi uretmek sunucuyu dondurur). Her dogus yeni bir yere olur;
 * toplam smp.random-spawn-spots yere ulasinca eskiler yeniden kullanilir, yoksa dunya dosyasi her olumde buyurdu.
 */
final class RandomSpawn {
    private static final int READY = 4;
    private final PisanCore plugin;
    private final File file;
    private final Deque<int[]> fresh = new ArrayDeque<>();
    private final List<int[]> used = new ArrayList<>();
    private boolean searching;

    RandomSpawn(PisanCore plugin) { this.plugin = plugin; file = new File(plugin.getDataFolder(), "dogma-yerleri.yml"); }

    void start() {
        YamlConfiguration y = YamlConfiguration.loadConfiguration(file);
        read(y.getStringList("hazir"), fresh); read(y.getStringList("kullanilan"), used);
        Bukkit.getScheduler().runTaskTimer(plugin, this::fill, 100L, 100L);
    }
    private static void read(List<String> l, Collection<int[]> to) {
        for (String s : l) try { String[] a = s.split(","); to.add(new int[]{Integer.parseInt(a[0]), Integer.parseInt(a[1])}); } catch (RuntimeException ignored) { }
    }
    private void save() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("hazir", fresh.stream().map(a -> a[0] + "," + a[1]).toList()); y.set("kullanilan", used.stream().map(a -> a[0] + "," + a[1]).toList());
        try { y.save(file); } catch (IOException e) { plugin.getLogger().severe("dogma-yerleri.yml: " + e.getMessage()); }
    }

    private World world() { return plugin.smp().world(); }

    private void fill() {
        if (searching || world() == null || fresh.size() >= READY || fresh.size() + used.size() >= plugin.getConfig().getInt("smp.random-spawn-spots", 100)) return;
        searching = true;
        find(0, true, l -> { searching = false; if (l != null && free(l)) { fresh.add(new int[]{l.getBlockX(), l.getBlockZ()}); save(); } });
    }

    /** Agaci olan biyomlar: colde, karda ya da okyanusta baslayan oyuncu alet bile yapamaz. Arazi uretmeden bakar. */
    private static boolean wooded(World w, int x, int z) {
        String b = w.getComputedBiome(x, 90, z).getKey().getKey();
        return b.contains("forest") || b.contains("taiga") && !b.contains("snowy") || b.contains("savanna") || b.contains("jungle") || b.equals("cherry_grove") || b.equals("swamp");
    }

    /** Rastgele guvenli bir yer arar (arazi arkada uretilir); 12 denemede bulamazsa null verir. start: dogma yeri, agacli olsun. */
    void find(int tries, boolean start, Consumer<Location> done) {
        World w = world();
        if (w == null || tries >= 12) { done.accept(null); return; }
        double half = w.getWorldBorder().getSize() / 2.0 - 200; int min = plugin.getConfig().getInt("homes.rtp-min-distance", 500);
        ThreadLocalRandom r = ThreadLocalRandom.current(); int x, z;
        do { x = (int) r.nextDouble(-half, half); z = (int) r.nextDouble(-half, half); } while (Math.abs(x) < min && Math.abs(z) < min || boss(new Location(w, x, 0, z)) || start && !wooded(w, x, z));
        int fx = x, fz = z;
        w.getChunkAtAsync(fx >> 4, fz >> 4).whenComplete((c, err) -> { Location l = err != null ? null : safe(w, fx, fz); if (l == null) find(tries + 1, start, done); else done.accept(l); });
    }

    private boolean boss(Location l) { return plugin.bossLands() != null && plugin.bossLands().isLand(l); }
    /** Birinin kralligi degil mi. */
    private boolean free(Location l) { KingdomManager k = plugin.kingdoms(); return !boss(l) && (k == null || k.ownerOf(k.provinceAt(l)) == null); }

    private static Location safe(World w, int x, int z) {
        Block top = w.getHighestBlockAt(x, z); Material m = top.getType();
        if (!m.isSolid() || top.isLiquid() || m.name().contains("LEAVES") || m == Material.MAGMA_BLOCK || m == Material.CACTUS
                || top.getY() < w.getSeaLevel() - 2 || !top.getRelative(0, 1, 0).isPassable() || !top.getRelative(0, 2, 0).isPassable()) return null;
        return top.getLocation().add(0.5, 1, 0.5);
    }

    /** Siradaki dogma yeri; hic yer yoksa dunyanin ortasi. */
    Location next() {
        World w = world(); boolean changed = false; Location out = null;
        for (int i = 0; i < 12 && out == null && !(fresh.isEmpty() && used.isEmpty()); i++) {
            boolean first = !fresh.isEmpty(); int[] a = first ? fresh.poll() : used.get(ThreadLocalRandom.current().nextInt(used.size()));
            Location at = new Location(w, a[0], 0, a[1]), l = free(at) && wooded(w, a[0], a[1]) ? safe(w, a[0], a[1]) : null; // alinmis ya da ustune yapi yapilmis yer listeden cikar
            if (l == null) { if (!first) used.remove(a); changed = true; continue; }
            if (first) { used.add(a); changed = true; }
            out = l;
        }
        if (changed) save();
        if (out == null) return plugin.smp().center();
        out.setYaw(ThreadLocalRandom.current().nextInt(360) - 180); return out;
    }
}
