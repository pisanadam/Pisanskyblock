package com.pisan.core;

import org.bukkit.*;
import org.bukkit.block.Biome;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.block.data.type.Snow;
import org.bukkit.util.noise.SimplexOctaveGenerator;

import java.util.*;

import static org.bukkit.Material.*;

/**
 * Boss topragini kurar: bolgenin tamaminin yuzeyini elementine gore yeniden yapar, ortaya dovus alani koyar ve biyomunu degistirir.
 * Yonetici islemidir (/bosslar kur); canli dunya icin arazi onceden hazirlanip yuklenir.
 */
final class BossTerrain {

    static final int ARENA = 27;
    private final PisanCore plugin;
    private final BossLands.Land land;
    private final World w;
    private final WorldMap map;
    private final int id, cx, cz;
    private final Random r;
    private final SimplexOctaveGenerator big, mid, fine;
    private final List<int[]> chunks = new ArrayList<>();
    private final List<int[]> cones = new ArrayList<>(); // x, z, yaricap, yukseklik
    private Biome biome;
    private int cy, step, phase, asked;
    private final List<Chunk> held = new ArrayList<>();
    private org.bukkit.scheduler.BukkitTask task;

    BossTerrain(PisanCore plugin, BossLands.Land land) {
        this.plugin = plugin; this.land = land; this.w = plugin.smp().world(); this.map = plugin.worldMap();
        this.id = land.province; this.cx = land.x; this.cz = land.z;
        long s = w.getSeed() * 31 + id;
        r = new Random(s);
        big = noise(s, 0.006, 3); mid = noise(s + 1, 0.03, 3); fine = noise(s + 2, 0.11, 2);
    }

    private static SimplexOctaveGenerator noise(long s, double scale, int oct) { SimplexOctaveGenerator g = new SimplexOctaveGenerator(new Random(s), oct); g.setScale(scale); return g; }
    private static double n(SimplexOctaveGenerator g, double x, double z) { return g.noise(x, z, 0.5, 0.5, true); }
    private boolean in(int x, int z) { return map.provinceAt(x, z) == id; }
    private static double smooth(double t) { t = Math.max(0, Math.min(1, t)); return t * t * (3 - 2 * t); }

    // ======================= akis =======================
    void start(java.util.function.Consumer<String> log, int budgetMs, Runnable done) {
        biome = Registry.BIOME.get(new NamespacedKey("pisan", land.el.id));
        if (biome == null) { log.accept("§cBiyom yok: pisan:" + land.el.id + " (veri paketi yüklenmemiş, sunucuyu bir kez yeniden başlat)"); return; }
        for (int x = (cx >> 4) - 45; x <= (cx >> 4) + 45; x++) for (int z = (cz >> 4) - 45; z <= (cz >> 4) + 45; z++) {
            boolean any = false;
            for (int i = 0; i <= 15 && !any; i += 5) for (int j = 0; j <= 15; j += 5) if (in((x << 4) + i, (z << 4) + j)) { any = true; break; }
            if (any) chunks.add(new int[]{x, z});
        }
        chunks.sort(Comparator.comparingInt(c -> c[0] * 4096 + c[1]));
        List<Integer> hs = new ArrayList<>();
        for (int x = -28; x <= 28; x += 4) for (int z = -28; z <= 28; z += 4) hs.add(w.getHighestBlockYAt(cx + x, cz + z, HeightMap.OCEAN_FLOOR));
        Collections.sort(hs);
        cy = Math.max(w.getSeaLevel() + 3, hs.get(hs.size() / 2));
        for (int i = 0, t = 0; i < (land.el == BossLands.Element.FIRTINA ? 2 : 4) && t < 400; t++) {
            int x = cx + r.nextInt(560) - 280, z = cz + r.nextInt(560) - 280, rad = 26 + r.nextInt(20);
            if (!in(x, z) || map.edge(x, z) < rad + 14 || Math.hypot(x - cx, z - cz) < rad + 62 || cones.stream().anyMatch(c -> Math.hypot(c[0] - x, c[1] - z) < c[2] + rad)) continue;
            cones.add(new int[]{x, z, rad, (int) (rad * (0.65 + r.nextDouble() * 0.35))}); i++;
        }
        log.accept("§7" + land.el.place + ": " + chunks.size() + " chunk, merkez " + cx + " " + cy + " " + cz);
        long t0 = System.currentTimeMillis();
        task = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            long end = System.currentTimeMillis() + budgetMs;
            while (System.currentTimeMillis() < end) {
                if (step >= (phase == 0 ? chunks.size() : phase == 1 ? cells() : 1)) {
                    step = 0; phase++;
                    log.accept("§7" + land.el.place + " aşama " + phase + "/3 bitti (" + (System.currentTimeMillis() - t0) / 1000 + " sn)");
                    if (phase == 3) { task.cancel(); for (Chunk x : held) x.removePluginChunkTicket(plugin); land.y = cy; land.ready = true; done.run(); return; }
                }
                if (phase == 0) {
                    for (; asked < chunks.size() && asked < step + 120; asked++) { int[] q = chunks.get(asked); w.getChunkAtAsync(q[0], q[1]).thenAccept(x -> { x.addPluginChunkTicket(plugin); held.add(x); }); } // onden, paralel uretilsin
                    int[] c = chunks.get(step);
                    if (!w.isChunkLoaded(c[0], c[1])) return;
                    shape(c[0], c[1]);
                }
                else if (phase == 1) feature(step);
                else arena();
                step++;
            }
        }, 1L, 1L);
    }

    // ======================= zemin =======================
    private static final Set<Material> GROUND = EnumSet.noneOf(Material.class);
    static {
        for (Material m : Material.values()) {
            if (m.isLegacy() || !m.isBlock()) continue;
            String s = m.name();
            if (Tag.BASE_STONE_OVERWORLD.isTagged(m) || Tag.DIRT.isTagged(m) || Tag.SAND.isTagged(m) || Tag.TERRACOTTA.isTagged(m) || s.endsWith("_ORE")) GROUND.add(m);
        }
        GROUND.addAll(List.of(GRASS_BLOCK, PODZOL, MYCELIUM, DIRT, COARSE_DIRT, ROOTED_DIRT, MUD, CLAY, GRAVEL, SANDSTONE, RED_SANDSTONE, CALCITE, DRIPSTONE_BLOCK, PACKED_ICE, SNOW_BLOCK, BEDROCK, STONE, DEEPSLATE, SUSPICIOUS_SAND, SUSPICIOUS_GRAVEL, OBSIDIAN, MOSS_BLOCK, PALE_MOSS_BLOCK));
    }

    private void set(int x, int y, int z, Material m) { w.getBlockAt(x, y, z).setType(m, false); }

    private void shape(int chx, int chz) {
        w.getChunkAt(chx, chz);
        int sea = w.getSeaLevel();
        for (int i = 0; i < 16; i++) for (int j = 0; j < 16; j++) {
            int x = (chx << 4) + i, z = (chz << 4) + j;
            if (!in(x, z)) continue;
            double edge = map.edge(x, z), dc = Math.hypot(x - cx, z - cz), ef = smooth(edge / 26);
            int y = w.getHighestBlockYAt(x, z, HeightMap.WORLD_SURFACE), water = Integer.MIN_VALUE;
            while (y > w.getMinHeight() + 5) { // agac, bitki, yapi: hepsi gider, dogal zemine kadar inilir
                Block b = w.getBlockAt(x, y, z); Material m = b.getType();
                if (GROUND.contains(m)) break;
                if (m == WATER || m == ICE || m == KELP || m == KELP_PLANT || m == SEAGRASS || m == TALL_SEAGRASS || m == LILY_PAD && w.getBlockAt(x, y - 1, z).getType() == WATER) { if (m != LILY_PAD && water == Integer.MIN_VALUE) water = y; if (m != WATER) b.setType(m == LILY_PAD ? AIR : WATER, false); }
                else if (!m.isAir()) b.setType(water == Integer.MIN_VALUE ? AIR : WATER, false);
                y--;
            }
            double add = land.el == BossLands.Element.BUZ ? 5 * n(big, x, z) + 2 * n(mid, x, z) : land.el == BossLands.Element.ATES ? 4 * n(big, x, z) + 5 * Math.pow(1 - Math.abs(n(mid, x, z)), 3) - 1.5 : land.el == BossLands.Element.TOPRAK ? 6 * n(big, x, z) + 2.5 * n(mid, x, z) : 7 * Math.signum(n(big, x, z)) * Math.pow(Math.abs(n(big, x, z)), .6) + 1.5 * n(mid, x, z);
            boolean crater = false, cone = false; double lavaTop = 0;
            for (int[] c : cones) {
                double d = Math.hypot(x - c[0], z - c[1]) + n(mid, x, z) * 3.5; if (d >= c[2]) continue;
                double up = c[3] * Math.pow(1 - d / c[2], land.el == BossLands.Element.ATES ? 1.25 : .9);
                if (land.el == BossLands.Element.ATES && d < c[2] * .2) { up = c[3] * Math.pow(.8, 1.25) - 5; crater = true; }
                add += up; cone = true;
            }
            int g = y; double want = water != Integer.MIN_VALUE && !cone ? g : g + add * ef;
            if (dc < 74) { double t = smooth((dc - ARENA - 3) / 42); want = cy + (want - cy) * t; if (dc < 60) water = Integer.MIN_VALUE; }
            int h = (int) Math.round(want);
            if (water != Integer.MIN_VALUE && h >= water) water = Integer.MIN_VALUE;
            for (int q = Math.max(g, water) + (water == Integer.MIN_VALUE ? 0 : 1); q > h && q > water; q--) set(x, q, z, AIR);
            Material fill = land.el.fill;
            for (int q = Math.min(g, h) - 3; q < h; q++) set(x, q, z, q >= h - 3 ? sub(x, q, z) : fill);
            double dither = edge + r.nextDouble() * 9 - 3;
            if (water != Integer.MIN_VALUE) water(x, z, h, water, edge);
            else if (dither > 0) {
                Material top = crater ? LAVA : top(x, z, cone, h);
                if (top == LAVA && (edge < 16 || dc < 46)) top = MAGMA_BLOCK;
                if (top == LAVA) { set(x, h - 1, z, MAGMA_BLOCK); if (crater) for (int k = 0; k < 2; k++) set(x, h + k - 1, z, LAVA); else open(x, h, z); }
                else { set(x, h, z, top); if (dc > ARENA + 2) plant(x, h, z, top, edge, dc); }
            }
            if ((x & 3) == 0 && (z & 3) == 0) for (int q = 40; q < w.getMaxHeight(); q += 4) w.setBiome(x, q, z, biome);
        }
    }

    /** Yuzey catlagindaki lav: ancak cevresi doluysa lav, yoksa magma (akip tasmasin). */
    private void open(int x, int h, int z) {
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) { Block b = w.getBlockAt(x + d[0], h, z + d[1]); if (!b.getType().isSolid() && b.getType() != LAVA) { set(x, h, z, MAGMA_BLOCK); return; } }
        set(x, h, z, LAVA);
    }

    private void water(int x, int z, int h, int water, double edge) {
        switch (land.el) {
            case ATES -> { for (int q = h; q <= water; q++) set(x, q, z, q == water && edge > 16 ? (n(mid, x, z) > .35 ? BLACKSTONE : n(fine, x, z) > .4 ? MAGMA_BLOCK : LAVA) : q == water - 1 ? MAGMA_BLOCK : OBSIDIAN); }
            case BUZ -> { for (int q = Math.max(h, water - 2); q <= water; q++) set(x, q, z, Math.abs(n(mid, x, z)) < .07 ? BLUE_ICE : PACKED_ICE); }
            case TOPRAK -> { set(x, h, z, n(fine, x, z) > 0 ? MUD : CLAY); if (r.nextInt(14) == 0 && edge > 4) set(x, water + 1, z, LILY_PAD); }
            default -> set(x, h, z, n(fine, x, z) > .2 ? CALCITE : TUFF);
        }
    }

    private Material sub(int x, int y, int z) {
        double a = n(fine, x + y * 3, z);
        return switch (land.el) {
            case ATES -> a > .3 ? BLACKSTONE : a < -.45 ? MAGMA_BLOCK : BASALT;
            case BUZ -> a > .2 ? PACKED_ICE : a < -.5 ? BLUE_ICE : SNOW_BLOCK;
            case TOPRAK -> a > .3 ? ROOTED_DIRT : a < -.45 ? MOSSY_COBBLESTONE : DIRT;
            default -> a > .3 ? TUFF : a < -.4 ? CALCITE : DIRT;
        };
    }

    private Material top(int x, int z, boolean cone, int h) {
        double a = n(mid, x, z), b = n(fine, x, z), c = n(big, x + 900, z);
        return switch (land.el) {
            case ATES -> Math.abs(a) < .045 ? LAVA : Math.abs(a) < .1 ? MAGMA_BLOCK : cone ? (b > .1 ? BLACKSTONE : BASALT) : c > .25 ? (b > 0 ? NETHERRACK : CRIMSON_NYLIUM) : b > .3 ? BLACKSTONE : b < -.35 ? SMOOTH_BASALT : b < -.1 ? COBBLED_DEEPSLATE : BASALT;
            case BUZ -> Math.abs(a) < .05 ? BLUE_ICE : a > .45 ? PACKED_ICE : SNOW_BLOCK;
            case TOPRAK -> a > .35 ? MOSS_BLOCK : a < -.45 ? PODZOL : b > .55 ? ROOTED_DIRT : cone && b < -.2 ? MOSSY_COBBLESTONE : GRASS_BLOCK;
            default -> Math.abs(a) < .05 ? AMETHYST_BLOCK : a > .5 ? CALCITE : b < -.55 ? TUFF : cone && b > .1 ? DEEPSLATE : GRASS_BLOCK;
        };
    }

    private void plant(int x, int h, int z, Material top, double edge, double dc) {
        int k = r.nextInt(100); Block b = w.getBlockAt(x, h + 1, z);
        if (!b.getType().isAir()) return;
        switch (land.el) {
            case ATES -> { if (top == NETHERRACK && k < 3) b.setType(FIRE, false); else if (top == CRIMSON_NYLIUM && k < 22) b.setType(k < 5 ? CRIMSON_FUNGUS : CRIMSON_ROOTS, false); }
            case BUZ -> { if (top == SNOW_BLOCK && k < 45) { Snow s = (Snow) SNOW.createBlockData(); s.setLayers(1 + r.nextInt(3)); b.setBlockData(s, false); } }
            case TOPRAK -> {
                if (top == GRASS_BLOCK || top == MOSS_BLOCK || top == PODZOL) {
                    Material m = k < 24 ? SHORT_GRASS : k < 34 ? FERN : k < 38 ? MOSS_CARPET : k < 40 ? AZALEA : k < 41 ? FLOWERING_AZALEA : k < 42 ? RED_MUSHROOM : k < 43 ? BROWN_MUSHROOM : k < 44 ? DANDELION : k < 45 ? OXEYE_DAISY : null;
                    if (m != null) b.setType(m, false);
                }
            }
            default -> {
                if (top == GRASS_BLOCK) { Material m = k < 22 ? SHORT_GRASS : k < 25 ? ALLIUM : k < 27 ? BLUE_ORCHID : k < 28 ? CORNFLOWER : null; if (m != null) b.setType(m, false); }
                else if (top == AMETHYST_BLOCK && k < 30) b.setType(k < 14 ? AMETHYST_CLUSTER : k < 22 ? LARGE_AMETHYST_BUD : SMALL_AMETHYST_BUD, false);
            }
        }
    }

    // ======================= sekiller =======================
    private static final int CELL = 17, SPAN = 760 / CELL;
    private int cells() { return SPAN * SPAN; }

    private void feature(int i) {
        int x = cx - 380 + i % SPAN * CELL + r.nextInt(CELL - 5), z = cz - 380 + i / SPAN * CELL + r.nextInt(CELL - 5), t = r.nextInt(100);
        if (!in(x, z) || map.edge(x, z) < 11) return;
        double dc = Math.hypot(x - cx, z - cz); if (dc < ARENA + 13) return;
        int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES);
        Material g = w.getBlockAt(x, y, z).getType();
        if (g == LAVA || g == WATER || g == LILY_PAD) return;
        for (int[] c : cones) if (land.el == BossLands.Element.ATES && Math.hypot(x - c[0], z - c[1]) < c[2] * .45) return;
        switch (land.el) {
            case ATES -> { if (t < 26) burnt(x, y, z); else if (t < 50) columns(x, y, z); else if (t < 60) geyser(x, y, z); else if (t < 66) ribs(x, y, z); else if (t < 80) shard(x, y, z, 5 + r.nextInt(8), 1.7, OBSIDIAN, CRYING_OBSIDIAN); }
            case BUZ -> { if (t < 40) shard(x, y, z, 8 + r.nextInt(17), 2 + r.nextDouble() * 1.8, PACKED_ICE, BLUE_ICE); else if (t < 62) frozenTree(x, y, z); else if (t < 74) crystals(x, y, z, BLUE_ICE, SEA_LANTERN); else if (t < 78) arch(x, y, z, PACKED_ICE, BLUE_ICE); }
            case TOPRAK -> { if (t < 34) giantTree(x, y, z); else if (t < 54) mushroom(x, y, z); else if (t < 70) boulder(x, y, z, MOSSY_COBBLESTONE, MOSS_BLOCK); else if (t < 78) arch(x, y, z, MUDDY_MANGROVE_ROOTS, MOSS_BLOCK); else if (t < 88) crystals(x, y, z, MOSS_BLOCK, VERDANT_FROGLIGHT); }
            default -> { if (t < 20 && dc > 60) island(x, y + 20 + r.nextInt(18), z, 4 + r.nextInt(6)); else if (t < 44) shard(x, y, z, 6 + r.nextInt(12), 1.6 + r.nextDouble(), AMETHYST_BLOCK, CALCITE); else if (t < 58) rod(x, y, z); else if (t < 70) boulder(x, y, z, DEEPSLATE, TUFF); else if (t < 80) skyTree(x, y, z); else if (t < 84) arch(x, y, z, DEEPSLATE, AMETHYST_BLOCK); }
        }
    }

    private void put(int x, int y, int z, Material m) { Block b = w.getBlockAt(x, y, z); if (!b.getType().isSolid() || Tag.LEAVES.isTagged(b.getType())) b.setType(m, false); }
    private void leaf(int x, int y, int z, Material m) {
        Block b = w.getBlockAt(x, y, z); if (!b.isEmpty() && !b.isReplaceable()) return;
        BlockData d = m.createBlockData(); if (d instanceof Leaves l) l.setPersistent(true); b.setBlockData(d, false);
    }
    private void blob(int x, int y, int z, double rx, double ry, Material a, Material b, int bPct, boolean leaves) {
        for (int i = (int) -rx - 1; i <= rx + 1; i++) for (int j = (int) -ry - 1; j <= ry + 1; j++) for (int k = (int) -rx - 1; k <= rx + 1; k++)
            if (i * i / (rx * rx) + j * j / (ry * ry) + k * k / (rx * rx) <= 1 - r.nextDouble() * .22) { Material m = r.nextInt(100) < bPct ? b : a; if (leaves) leaf(x + i, y + j, z + k, m); else put(x + i, y + j, z + k, m); }
    }
    /** Egik, yukari incelen sivri kaya/buz. */
    private void shard(int x, int y, int z, int h, double rad, Material a, Material b) {
        double lx = (r.nextDouble() - .5) * .6, lz = (r.nextDouble() - .5) * .6;
        for (int q = -3; q < h; q++) { double k = rad * (1 - Math.max(0, q) / (double) h); int R = (int) Math.ceil(k); for (int i = -R; i <= R; i++) for (int j = -R; j <= R; j++) if (i * i + j * j <= k * k + .4) put((int) Math.round(x + lx * q + i), y + q, (int) Math.round(z + lz * q + j), r.nextInt(5) == 0 ? b : a); }
    }
    private void crystals(int x, int y, int z, Material a, Material light) { for (int i = 0; i < 6; i++) shard(x + r.nextInt(7) - 3, y, z + r.nextInt(7) - 3, 2 + r.nextInt(5), .8, a, a); put(x, y + 1, z, light); }
    private void burnt(int x, int y, int z) {
        int h = 6 + r.nextInt(6);
        for (int q = 1; q <= h; q++) put(x, y + q, z, q % 4 == 0 ? POLISHED_BASALT : BASALT);
        for (int b = 0; b < 4; b++) { int[] d = {b < 2 ? 1 - 2 * b : 0, b < 2 ? 0 : 5 - 2 * b}; int q = h - 1 - r.nextInt(4), len = 2 + r.nextInt(3); for (int k = 1; k <= len; k++) put(x + d[0] * k, y + q + k / 2, z + d[1] * k, BASALT); if (r.nextInt(3) == 0) put(x + d[0] * len, y + q + len / 2 + 1, z + d[1] * len, SHROOMLIGHT); }
        for (int i = 0; i < 3; i++) put(x + r.nextInt(3) - 1, y + 1, z + r.nextInt(3) - 1, BASALT);
    }
    private void columns(int x, int y, int z) { for (int i = -3; i <= 3; i++) for (int j = -3; j <= 3; j++) { double d = Math.hypot(i, j); if (d > 3.3) continue; int h = (int) ((3.6 - d) * (1.4 + r.nextDouble() * 1.8)); for (int q = -2; q <= h; q++) put(x + i, y + q, z + j, q == h && r.nextInt(6) == 0 ? MAGMA_BLOCK : BASALT); } }
    private void geyser(int x, int y, int z) {
        for (int q = -2; q <= 4; q++) { double R = 4.4 - Math.max(0, q) * .75; for (int i = -5; i <= 5; i++) for (int j = -5; j <= 5; j++) { double d = Math.hypot(i, j); if (d <= R) set(x + i, y + q, z + j, d < 1.1 && q >= 0 ? LAVA : r.nextInt(4) == 0 ? MAGMA_BLOCK : BLACKSTONE); } }
        set(x, y + 4, z, AIR);
    }
    private void ribs(int x, int y, int z) { for (int s = -1; s <= 4; s++) { int H = 5 - Math.abs(s - 1); for (int a = -1; a <= 1; a += 2) { for (int q = -1; q <= H; q++) put(x + a * (q == H ? 2 : 3), y + q, z + s * 2, BONE_BLOCK); put(x + a, y + H + 1, z + s * 2, BONE_BLOCK); } } for (int k = -2; k <= 8; k++) put(x, y + 6 - Math.abs(k - 3) / 3, z + k, BONE_BLOCK); }
    private void frozenTree(int x, int y, int z) {
        int h = 9 + r.nextInt(8);
        for (int q = -1; q < h; q++) put(x, y + q, z, STRIPPED_SPRUCE_LOG);
        for (int q = 3; q <= h + 1; q++) { double R = (h + 2 - q) * .42 * (q % 3 == 0 ? 1.25 : .7); int c = (int) Math.ceil(R); for (int i = -c; i <= c; i++) for (int j = -c; j <= c; j++) if (i * i + j * j <= R * R + .3) leaf(x + i, y + q, z + j, r.nextInt(4) == 0 ? LIGHT_BLUE_STAINED_GLASS : r.nextInt(3) == 0 ? ICE : SNOW_BLOCK); }
        put(x, y + h + 2, z, SEA_LANTERN);
    }
    private void arch(int x, int y, int z, Material a, Material b) {
        boolean ax = r.nextBoolean(); int R = 6 + r.nextInt(6);
        for (int d = 0; d <= 180; d += 4) { int u = (int) Math.round(R * Math.cos(Math.toRadians(d))), v = (int) Math.round(R * 1.1 * Math.sin(Math.toRadians(d))) - 1; for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int k = 0; k <= 1; k++) put(x + (ax ? u + i : i), y + v + k, z + (ax ? j : u + j), r.nextInt(5) == 0 ? b : a); }
    }
    private void giantTree(int x, int y, int z) {
        int h = 12 + r.nextInt(9); boolean thick = r.nextInt(3) > 0;
        for (int q = -3; q < h; q++) for (int i = 0; i <= (thick ? 1 : 0); i++) for (int j = 0; j <= (thick ? 1 : 0); j++) put(x + i, y + q, z + j, DARK_OAK_LOG);
        for (int b = 0; b < 5; b++) { double a = b * 1.256 + r.nextDouble(); for (int k = 1; k <= 4; k++) put(x + (int) Math.round(Math.cos(a) * k), y + Math.max(0, 3 - k), z + (int) Math.round(Math.sin(a) * k), DARK_OAK_WOOD); }
        for (int b = 0; b < 4; b++) { double a = b * 1.57 + r.nextDouble(), q = h - 5 + r.nextInt(4); int bx = 0, bz = 0; for (int k = 1; k <= 5; k++) put(bx = x + (int) Math.round(Math.cos(a) * k), (int) (y + q + k / 3.0), bz = z + (int) Math.round(Math.sin(a) * k), DARK_OAK_WOOD); blob(bx, (int) (y + q + 2), bz, 3.6, 2.2, AZALEA_LEAVES, FLOWERING_AZALEA_LEAVES, 18, true); }
        blob(x, y + h, z, 5, 3, OAK_LEAVES, FLOWERING_AZALEA_LEAVES, 12, true); put(x + 2, y + h - 3, z, SHROOMLIGHT);
    }
    private void mushroom(int x, int y, int z) {
        int h = 5 + r.nextInt(7), R = 3 + r.nextInt(3); Material cap = r.nextInt(3) > 0 ? RED_MUSHROOM_BLOCK : BROWN_MUSHROOM_BLOCK;
        for (int q = 0; q <= h; q++) put(x, y + q, z, MUSHROOM_STEM);
        for (int i = -R; i <= R; i++) for (int j = -R; j <= R; j++) { double d = Math.hypot(i, j); if (d > R + .3) continue; int top = (int) Math.round(Math.sqrt(Math.max(0, R * R - d * d)) * .7); for (int q = Math.max(0, top - 1); q <= top; q++) put(x + i, y + h + q, z + j, cap); }
        put(x + 1, y + h, z, OCHRE_FROGLIGHT); put(x - 1, y + h, z, OCHRE_FROGLIGHT);
    }
    private void boulder(int x, int y, int z, Material a, Material b) { double R = 2 + r.nextDouble() * 2.6; blob(x, y + 1, z, R, R * .9, a, b, 30, false); blob(x + 2, y, z + 2, R * .6, R * .6, a, b, 30, false); }
    private void island(int x, int y, int z, int R) {
        for (int i = -R; i <= R; i++) for (int j = -R; j <= R; j++) {
            double d = Math.hypot(i, j) + n(fine, x + i, z + j) * 1.4; if (d > R) continue;
            int depth = (int) (Math.pow(1 - d / R, .7) * R * 1.3) + 1;
            for (int q = 0; q <= depth; q++) put(x + i, y - q, z + j, q == 0 ? GRASS_BLOCK : q < 2 ? DIRT : r.nextInt(6) == 0 ? AMETHYST_BLOCK : r.nextInt(3) == 0 ? DEEPSLATE : TUFF);
            if (d < 1) for (int q = 1; q <= 5 + r.nextInt(6); q++) put(x + i, y - depth - q, z + j, CHAIN());
            int k = r.nextInt(10); if (k < 4) leaf(x + i, y + 1, z + j, k == 0 ? ALLIUM : SHORT_GRASS);
        }
        if (R > 5) skyTree(x + 1, y, z + 1);
    }
    /** Yeni surumde zincirin adi IRON_CHAIN oldu. */
    private static Material CHAIN() { Material m = Material.matchMaterial("iron_chain"); return m != null ? m : Material.matchMaterial("chain"); }
    private void skyTree(int x, int y, int z) { int h = 5 + r.nextInt(5); for (int q = 1; q <= h; q++) put(x, y + q, z, STRIPPED_WARPED_STEM); blob(x, y + h + 1, z, 3.2, 2.2, CHERRY_LEAVES, PURPLE_STAINED_GLASS, 14, true); put(x, y + h, z, PEARLESCENT_FROGLIGHT); }
    private void rod(int x, int y, int z) {
        int h = 7 + r.nextInt(9);
        for (int i = -1; i <= 1; i++) for (int j = -1; j <= 1; j++) for (int q = -2; q <= 1; q++) put(x + i, y + q, z + j, DEEPSLATE_BRICKS);
        for (int q = 2; q < h; q++) put(x, y + q, z, q % 3 == 0 ? OXIDIZED_COPPER : WAXED_WEATHERED_CUT_COPPER);
        put(x, y + h, z, SEA_LANTERN); put(x, y + h + 1, z, LIGHTNING_ROD);
    }

    // ======================= dovus alani =======================
    private void arena() {
        Material[] f = land.el.floor; // zemin, desen, isik, kolon, duvar
        for (int x = -ARENA - 3; x <= ARENA + 3; x++) for (int z = -ARENA - 3; z <= ARENA + 3; z++) {
            double d = Math.hypot(x, z), a = Math.atan2(z, x); if (d > ARENA + 2.4) continue;
            for (int q = 1; q < 24; q++) set(cx + x, cy + q, cz + z, AIR);
            for (int q = 1; q <= 4; q++) if (!w.getBlockAt(cx + x, cy - q, cz + z).getType().isSolid()) set(cx + x, cy - q, cz + z, land.el.fill);
            boolean ring = Math.abs(d - 9) < .6 || Math.abs(d - 18) < .6 || d > ARENA - 1.2 && d < ARENA + .3, ray = d > 9 && d < 26 && Math.abs(Math.sin(a * 4)) < 1.1 / d * 2;
            Material m = d < 2.4 ? f[2] : d < 3.6 ? f[1] : ring || ray ? f[1] : (x * 7 + z * 13 & 7) == 0 ? f[4] : f[0];
            if (d > ARENA + .3 && r.nextInt(3) == 0) continue;
            set(cx + x, cy, cz + z, m);
        }
        for (int i = 0; i < 12; i++) {
            double a = Math.toRadians(i * 30 + 15); int x = cx + (int) Math.round(Math.cos(a) * (ARENA - 1)), z = cz + (int) Math.round(Math.sin(a) * (ARENA - 1)); int h = i % 3 == 1 ? 11 : 6 + r.nextInt(3);
            for (int q = 1; q <= h; q++) { int k = q < 3 ? 1 : 0; for (int p = -k; p <= k; p++) for (int s = -k; s <= k; s++) set(x + p, cy + q, z + s, q % 4 == 0 ? f[1] : f[3]); }
            set(x, cy + h + 1, z, f[2]);
            if (h == 11) for (int p = -1; p <= 1; p++) for (int s = -1; s <= 1; s++) if (p != 0 || s != 0) { set(x + p, cy + 10, z + s, f[4]); }
        }
        for (int[] d : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int k = ARENA; k < 66; k++) for (int s = -2; s <= 2; s++) { // dort yol
            int x = cx + d[0] * k + d[1] * s, z = cz + d[1] * k + d[0] * s; if (!in(x, z)) continue;
            int y = w.getHighestBlockYAt(x, z, HeightMap.MOTION_BLOCKING_NO_LEAVES); Material t = w.getBlockAt(x, y, z).getType();
            for (int q = 0; q < 14; q++) { Material u = w.getBlockAt(x, y, z).getType(); if (GROUND.contains(u) || u == f[0] || u == f[1] || u == land.el.fill || u == MAGMA_BLOCK || u == LAVA || u == NETHERRACK || u == CRIMSON_NYLIUM || u == BLUE_ICE || u == AMETHYST_BLOCK || u == MOSSY_COBBLESTONE || u == SMOOTH_BASALT || u == COBBLED_DEEPSLATE) break; set(x, y--, z, AIR); }
            if (r.nextInt(12) == 0 && Math.abs(s) == 2) continue;
            set(x, y, z, Math.abs(s) == 2 ? f[1] : r.nextInt(5) == 0 ? f[4] : f[0]); set(x, y + 1, z, AIR);
            if (Math.abs(s) == 2 && k % 9 == 3) { set(x, y + 1, z, f[3]); set(x, y + 2, z, f[3]); set(x, y + 3, z, f[2]); }
        }
    }
}
