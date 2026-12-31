package com.pisan.core;

import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.*;

/**
 * SMP dunyasinin haritasi ve bolgeleri. Dunya N x N adet duzensiz (Voronoi) bolgeye ayrilir:
 * her izgara hucresinde dunya tohumundan turetilen sabit bir merkez vardir, bir konum en yakin merkezin bolgesidir.
 * N, GRID ve SIZE degisirse kayitli krallik topraklari kayar - degistirme.
 * Arazi goruntusu biyomlardan hesaplanir (chunk yuklemeden) ve smp-map.png dosyasinda saklanir.
 */
public final class WorldMap {

    public static final int SIZE = 25000, HALF = SIZE / 2, GRID = 40, COUNT = GRID * GRID;
    static final int RES = 1024;                              // arazi goruntusu cozunurlugu
    private static final double CELL = SIZE / (double) GRID;  // 625 blok

    public enum Terrain {
        DENIZ("Deniz", 0x3f76b5, 15), OVA("Ova", 0x8dbb58, 40), ORMAN("Orman", 0x4f8a3a, 50), COL("Çöl", 0xdccb8a, 35),
        SAVAN("Savan", 0xb5ab55, 40), BATAKLIK("Bataklık", 0x5d6b3f, 35), KAR("Karlık", 0xe6eef2, 35), DAG("Dağ", 0x9b9b98, 70), MESA("Mesa", 0xc0693a, 65);
        final String title; final int rgb, income;
        Terrain(String t, int rgb, int income) { title = t; this.rgb = rgb; this.income = income; }
    }

    private final PisanCore plugin;
    private final double[] sx = new double[COUNT], sz = new double[COUNT];
    private final short[] grid = new short[RES * RES];          // piksel -> bolge
    private final int[] cx = new int[COUNT], cz = new int[COUNT]; // bolge agirlik merkezi (blok)
    private final List<Set<Integer>> near = new ArrayList<>();
    private final String[] names = new String[COUNT];
    private volatile Terrain[] terrain = new Terrain[COUNT];
    private volatile int[] image;                              // RES x RES RGB, hazir degilse null
    private boolean ready;

    public WorldMap(PisanCore plugin) { this.plugin = plugin; }

    public boolean ready() { return ready; }
    public int[] image() { return image; }
    public int centerX(int id) { return cx[id]; }
    public int centerZ(int id) { return cz[id]; }
    public Set<Integer> neighbours(int id) { return near.get(id); }
    public String name(int id) { return names[id]; }
    void rename(int id, String n) { names[id] = n; }
    public Terrain terrain(int id) { Terrain t = terrain[id]; return t == null ? Terrain.OVA : t; }

    public void init(World w) {
        long seed = w.getSeed();
        for (int i = 0; i < COUNT; i++) {
            Random r = new Random(seed * 31 + i * 7919L);
            r.nextInt();
            sx[i] = -HALF + CELL * (i % GRID + 0.12 + 0.76 * r.nextDouble());
            sz[i] = -HALF + CELL * (i / GRID + 0.12 + 0.76 * r.nextDouble());
            near.add(new TreeSet<>());
        }
        names(seed);
        long[] tx = new long[COUNT], tz = new long[COUNT]; int[] n = new int[COUNT];
        double bpp = SIZE / (double) RES;
        for (int y = 0; y < RES; y++) for (int x = 0; x < RES; x++) {
            int bx = (int) (-HALF + (x + 0.5) * bpp), bz = (int) (-HALF + (y + 0.5) * bpp), id = provinceAt(bx, bz);
            grid[y * RES + x] = (short) id;
            tx[id] += bx; tz[id] += bz; n[id]++;
            if (x > 0) link(id, grid[y * RES + x - 1]);
            if (y > 0) link(id, grid[(y - 1) * RES + x]);
        }
        for (int i = 0; i < COUNT; i++) { cx[i] = n[i] == 0 ? (int) sx[i] : (int) (tx[i] / n[i]); cz[i] = n[i] == 0 ? (int) sz[i] : (int) (tz[i] / n[i]); }
        ready = true;
        File f = new File(plugin.getDataFolder(), "smp-map-" + Long.toHexString(seed) + ".png");
        Thread t = new Thread(() -> terrain(w, f), "PisanCore-harita");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        t.start();
    }

    private void link(int a, int b) { if (a != b) { near.get(a).add(b); near.get(b).add(a); } }

    /** Konumun bolgesi; dunya sinirinin disinda -1. */
    public int provinceAt(int x, int z) {
        if (x < -HALF || z < -HALF || x >= HALF || z >= HALF) return -1;
        int gx = (int) ((x + HALF) / CELL), gz = (int) ((z + HALF) / CELL), best = -1;
        double bd = Double.MAX_VALUE;
        // merkezler hucrenin %12-%88 araliginda: en yakin merkez her zaman 2 hucre icindedir
        for (int j = Math.max(0, gz - 2); j <= Math.min(GRID - 1, gz + 2); j++)
            for (int i = Math.max(0, gx - 2); i <= Math.min(GRID - 1, gx + 2); i++) {
                int id = j * GRID + i;
                double dx = sx[id] - x, dz = sz[id] - z, d = dx * dx + dz * dz;
                if (d < bd) { bd = d; best = id; }
            }
        return best;
    }

    /** Noktanin, icinde bulundugu bolgenin sinirina yaklasik uzakligi (blok). */
    public double edge(int x, int z) {
        int gx = (int) ((x + HALF) / CELL), gz = (int) ((z + HALF) / CELL);
        double a = Double.MAX_VALUE, b = Double.MAX_VALUE; int ia = -1, ib = -1;
        for (int j = Math.max(0, gz - 2); j <= Math.min(GRID - 1, gz + 2); j++)
            for (int i = Math.max(0, gx - 2); i <= Math.min(GRID - 1, gx + 2); i++) {
                int id = j * GRID + i; double dx = sx[id] - x, dz = sz[id] - z, d = dx * dx + dz * dz;
                if (d < a) { b = a; ib = ia; a = d; ia = id; } else if (d < b) { b = d; ib = id; }
            }
        if (ia < 0 || ib < 0) return 0;
        return (b - a) / (2 * Math.hypot(sx[ia] - sx[ib], sz[ia] - sz[ib])); // orta dikmeye uzaklik
    }

    private void names(long seed) {
        String[] a = {"Kara", "Ak", "Gök", "Demir", "Kızıl", "Altın", "Boz", "Yeşil", "Taş", "Kurt", "Kartal", "Ejder", "Gümüş", "Yıldız", "Fırtına", "Sis",
                "Bulut", "Gece", "Güneş", "Ay", "Rüzgar", "Buz", "Ateş", "Orman", "Deniz", "Toprak", "Bakır", "Çelik", "Aslan", "Şahin", "Geyik", "Kuzgun",
                "Zümrüt", "Mercan", "Kehribar", "Yakut", "Çınar", "Meşe", "Doğu", "Batı"};
        String[] b = {"hisar", "kale", "ova", "dere", "tepe", "pınar", "köy", "vadi", "burç", "liman", "kent", "saray", "dağ", "göl", "kaya", "bayır",
                "ırmak", "bahçe", "yurt", "yol", "geçit", "konak", "su", "han", "çayır", "koru", "sırt", "ada", "kapı", "taht", "otağ", "belde", "kuyu",
                "köprü", "değirmen", "bağ", "kıyı", "obası", "eli", "meydan"};
        List<String> all = new ArrayList<>();
        for (String x : a) for (String y : b) all.add(x + y);
        Collections.shuffle(all, new Random(seed));
        for (int i = 0; i < COUNT; i++) names[i] = all.get(i);
    }

    // ======================= arazi goruntusu (arka planda, bir kez) =======================
    private void terrain(World w, File f) {
        try {
            int[] codes = new int[RES * RES];
            if (f.exists()) {
                BufferedImage img = ImageIO.read(f);
                img.getRGB(0, 0, RES, RES, codes, 0, RES);
                for (int i = 0; i < codes.length; i++) codes[i] = Math.min(Terrain.values().length - 1, codes[i] & 0xff);
            } else {
                long t0 = System.currentTimeMillis();
                BiomeProvider bp = w.vanillaBiomeProvider();
                Map<Biome, Integer> cache = new HashMap<>();
                double bpp = SIZE / (double) RES;
                for (int y = 0; y < RES; y++) for (int x = 0; x < RES; x++) {
                    Biome b = bp.getBiome(w, (int) (-HALF + (x + 0.5) * bpp), 200, (int) (-HALF + (y + 0.5) * bpp));
                    int c = cache.computeIfAbsent(b, k -> k.getKey().getKey().endsWith("river") ? -1 : classify(k.getKey().getKey()).ordinal());
                    if (c < 0) c = x > 0 ? codes[y * RES + x - 1] : Terrain.OVA.ordinal(); // nehirler haritayi bogmasin: yanindaki arazi sayilir
                    codes[y * RES + x] = c;
                }
                BufferedImage img = new BufferedImage(RES, RES, BufferedImage.TYPE_INT_RGB);
                img.setRGB(0, 0, RES, RES, codes, 0, RES);
                ImageIO.write(img, "png", f);
                plugin.getLogger().info("SMP haritasi olusturuldu (" + (System.currentTimeMillis() - t0) / 1000 + " sn)");
            }
            Terrain[] v = Terrain.values();
            int[][] hist = new int[COUNT][v.length];
            int[] rgb = new int[RES * RES];
            Random r = new Random(7);
            for (int y = 0; y < RES; y++) for (int x = 0; x < RES; x++) {
                int i = y * RES + x, c = codes[i];
                hist[grid[i]][c]++;
                double k = 0.95 + r.nextDouble() * 0.1; // hafif kagit dokusu
                boolean sea = c == 0;
                if (sea != (codes[y * RES + Math.min(RES - 1, x + 1)] == 0) || sea != (codes[Math.min(RES - 1, y + 1) * RES + x] == 0)) k *= 0.7; // kiyi cizgisi
                rgb[i] = scale(v[c].rgb, k);
            }
            Terrain[] t = new Terrain[COUNT];
            for (int i = 0; i < COUNT; i++) { int best = 0; for (int c = 1; c < v.length; c++) if (hist[i][c] > hist[i][best]) best = c; t[i] = v[best]; }
            terrain = t;
            image = rgb;
            if (plugin.isEnabled()) org.bukkit.Bukkit.getScheduler().runTask(plugin, () -> plugin.mapViewer().dirty());
        } catch (Exception ex) {
            plugin.getLogger().log(java.util.logging.Level.SEVERE, "SMP haritasi olusturulamadi", ex);
        }
    }

    static int scale(int rgb, double k) {
        int r = (int) Math.min(255, (rgb >> 16 & 255) * k), g = (int) Math.min(255, (rgb >> 8 & 255) * k), b = (int) Math.min(255, (rgb & 255) * k);
        return r << 16 | g << 8 | b;
    }

    private static Terrain classify(String k) {
        if (k.contains("ocean")) return Terrain.DENIZ;
        if (k.contains("badlands")) return Terrain.MESA;
        if (k.contains("desert") || k.contains("beach")) return Terrain.COL;
        if (k.contains("peaks") || k.contains("slopes") || k.contains("windswept") || k.contains("stony")) return Terrain.DAG;
        if (k.contains("snowy") || k.contains("ice") || k.contains("frozen")) return Terrain.KAR;
        if (k.contains("swamp")) return Terrain.BATAKLIK;
        if (k.contains("savanna")) return Terrain.SAVAN;
        if (k.contains("forest") || k.contains("taiga") || k.contains("jungle") || k.contains("grove") || k.contains("garden")) return Terrain.ORMAN;
        return Terrain.OVA;
    }
}
