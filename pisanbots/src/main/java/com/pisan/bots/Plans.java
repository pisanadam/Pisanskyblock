package com.pisan.bots;

import net.minecraft.core.Direction;
import org.bukkit.Material;

import java.util.*;

import static org.bukkit.Material.*;

/**
 * Yapi tasarimcisi: her tohumdan baska bir yapi cikar. Bicim (taban), kat, cati, malzeme, pencere, suslerin hepsi bota ve tohuma gore secilir;
 * hazir sema yoktur. y=0 zemin blogunun kendisidir (cimenin yerine doseme gelir).
 */
final class Plans {

    /** face: yaslandigi komsudan bu hucreye yon (null: farketmez); yaw: koyarken bakilacak yon (NaN: farketmez). */
    static final class Cell {
        final int x, y, z; final Material m; final Direction face; final boolean top; final float yaw; final int late;
        Cell(int x, int y, int z, Material m, Direction face, boolean top, float yaw, int late) { this.x = x; this.y = y; this.z = z; this.m = m; this.face = face; this.top = top; this.yaw = yaw; this.late = late; }
    }

    final String kind; int w, d, h;
    final Map<Integer, Cell> cells = new LinkedHashMap<>();
    private final Random r;
    private final String taste;
    private final String wood;
    // palet
    private Material[] wall, floor; private Material corner, roof, roofFull, glass, trim, light, fence, slab, accent;

    private static int key(int x, int y, int z) { return (x + 64) | (y + 64) << 8 | (z + 64) << 16; }

    private Plans(String kind, long seed, String taste, String wood) { this.kind = kind; this.r = new Random(seed); this.taste = taste; this.wood = wood; palette(); }

    static final List<String> ALL = List.of("ev", "kule", "ciftlik", "kuyu", "heykel", "bahce", "agil", "pazar", "sera", "fener", "degirmen", "piramit", "agacev", "kubbe", "kamelya",
            "kampalani", "kapi", "sur", "kale", "gemi", "anit", "lamba", "arma", "ambar", "cesme");

    static Plans make(String kind, long seed, String taste, String wood, String tag) {
        Plans p = new Plans(kind, seed, taste, wood);
        switch (kind) {
            case "ev" -> p.house(); case "kule" -> p.tower(); case "ciftlik" -> p.farm(); case "kuyu" -> p.well(); case "heykel" -> p.statue();
            case "bahce" -> p.garden(); case "agil" -> p.pen(); case "pazar" -> p.stall(); case "sera" -> p.greenhouse(); case "fener" -> p.lighthouse();
            case "degirmen" -> p.windmill(); case "piramit" -> p.pyramid(); case "agacev" -> p.treehouse(); case "kubbe" -> p.dome(); case "kamelya" -> p.gazebo();
            case "kampalani" -> p.camp(); case "kapi" -> p.gate(); case "sur" -> p.walls(); case "kale" -> p.castle(); case "gemi" -> p.ship();
            case "anit" -> p.obelisk(); case "lamba" -> p.lamps(); case "arma" -> p.banner(tag == null || tag.isEmpty() ? "PSN" : tag); case "ambar" -> p.barn(); default -> p.fountain();
        }
        p.gatherable(kind.equals("arma"));
        p.bounds();
        return p;
    }

    // ======================= palet =======================
    private Material mat(String n) { Material m = Material.matchMaterial(n); return m == null ? Material.OAK_PLANKS : m; }
    private Material w(String part) { return mat(wood + "_" + part); }
    @SafeVarargs private final <T> T any(T... a) { return a[r.nextInt(a.length)]; }
    private boolean p(double c) { return r.nextDouble() < c; }

    private void palette() {
        String other = any("SPRUCE", "DARK_OAK", "OAK", "BIRCH");
        light = any(LANTERN, LANTERN, TORCH, GLOWSTONE); glass = any(GLASS, GLASS_PANE, GLASS_PANE); fence = w("FENCE");
        switch (taste) {
            case "tas" -> { wall = any(new Material[]{COBBLESTONE, COBBLESTONE, STONE}, new Material[]{STONE_BRICKS}, new Material[]{COBBLESTONE, ANDESITE}, new Material[]{STONE_BRICKS, STONE_BRICKS, STONE_BRICKS, CRACKED_STONE_BRICKS});
                corner = any(w("LOG"), STONE_BRICKS, POLISHED_ANDESITE); floor = any(new Material[]{w("PLANKS")}, new Material[]{STONE}); roof = any(COBBLESTONE_STAIRS, w("STAIRS"), STONE_BRICK_STAIRS); }
            case "kale" -> { wall = any(new Material[]{STONE_BRICKS, STONE_BRICKS, STONE_BRICKS, STONE_BRICKS, MOSSY_STONE_BRICKS, CRACKED_STONE_BRICKS}, new Material[]{DEEPSLATE_BRICKS, DEEPSLATE_BRICKS, DEEPSLATE_TILES}, new Material[]{POLISHED_ANDESITE, STONE_BRICKS});
                corner = any(CHISELED_STONE_BRICKS, STONE_BRICKS, mat("DARK_OAK_LOG")); floor = new Material[]{any(mat("DARK_OAK_PLANKS"), STONE_BRICKS)}; roof = any(STONE_BRICK_STAIRS, DEEPSLATE_TILE_STAIRS, DARK_OAK_STAIRS); }
            case "renkli" -> { String c = any("RED", "BLUE", "LIME", "YELLOW", "ORANGE", "PINK", "CYAN", "PURPLE", "LIGHT_BLUE"), c2 = any("WHITE", "YELLOW", "BLACK", "WHITE");
                String t = any("CONCRETE", "TERRACOTTA", "CONCRETE"); wall = p(0.4) ? new Material[]{mat(c + "_" + t), mat(c2 + "_" + t)} : new Material[]{mat(c + "_" + t)}; corner = any(mat(c2 + "_CONCRETE"), w("LOG")); floor = new Material[]{mat(c2 + "_CONCRETE")}; roof = any(w("STAIRS"), mat(other + "_STAIRS"), BRICK_STAIRS);
                if (p(0.4)) glass = mat(c2 + "_STAINED_GLASS"); }
            case "dogal" -> { wall = any(new Material[]{MUD_BRICKS}, new Material[]{w("LOG")}, new Material[]{w("PLANKS"), w("PLANKS"), w("LOG")}, new Material[]{COBBLESTONE, MOSSY_COBBLESTONE}); corner = w("LOG"); floor = any(new Material[]{w("PLANKS")}, new Material[]{COARSE_DIRT}, new Material[]{MOSS_BLOCK}); roof = any(w("STAIRS"), mat(other + "_STAIRS"), MUD_BRICK_STAIRS); fence = w("FENCE"); }
            case "modern" -> { wall = any(new Material[]{WHITE_CONCRETE}, new Material[]{LIGHT_GRAY_CONCRETE}, new Material[]{SMOOTH_STONE}, new Material[]{WHITE_CONCRETE, WHITE_CONCRETE, GRAY_CONCRETE}); corner = any(GRAY_CONCRETE, BLACK_CONCRETE, QUARTZ_PILLAR); floor = any(new Material[]{mat("BIRCH_PLANKS")}, new Material[]{POLISHED_ANDESITE}); roof = STONE_BRICK_STAIRS; glass = any(GLASS, LIGHT_BLUE_STAINED_GLASS, GRAY_STAINED_GLASS); light = any(GLOWSTONE, SEA_LANTERN, LANTERN); }
            default -> { wall = any(new Material[]{w("PLANKS")}, new Material[]{mat("STRIPPED_" + wood + "_LOG")}, new Material[]{w("PLANKS"), mat(other + "_PLANKS")}, new Material[]{w("LOG")}); corner = any(w("LOG"), mat(other + "_LOG"), COBBLESTONE); floor = any(new Material[]{mat(other + "_PLANKS")}, new Material[]{w("PLANKS")}, new Material[]{COBBLESTONE}); roof = any(mat(other + "_STAIRS"), COBBLESTONE_STAIRS, w("STAIRS")); }
        }
        String rn = roof.name().replace("_STAIRS", "");
        slab = mat(rn + "_SLAB");
        Material f = Material.matchMaterial(rn + "_PLANKS"); if (f == null) f = Material.matchMaterial(rn); if (f == null) f = Material.matchMaterial(rn + "S"); // STONE_BRICK -> STONE_BRICKS
        roofFull = f == null ? COBBLESTONE : f;
        trim = any(corner, w("PLANKS"), roofFull); accent = mat(any("RED", "WHITE", "BLUE", "YELLOW", "GREEN", "ORANGE") + "_WOOL");
    }
    private Material pick(Material[] a) { return a[r.nextInt(a.length)]; }

    // ======================= tuval =======================
    private void put(int x, int y, int z, Material m) { put(x, y, z, m, null, false, Float.NaN, 0); }
    private void put(int x, int y, int z, Material m, Direction face, boolean top, float yaw, int late) { cells.put(key(x, y, z), new Cell(x, y, z, m, face, top, yaw, late)); }
    private void air(int x, int y, int z) { put(x, y, z, AIR); }
    /** Plandaki ilk hali (malzeme degisse bile). */
    Cell first(int x, int y, int z) { return get(x, y, z); }
    private Cell get(int x, int y, int z) { return cells.get(key(x, y, z)); }
    private boolean solid(int x, int y, int z) { Cell c = get(x, y, z); return c != null && c.m != AIR && c.m.isSolid(); }
    private void light(int x, int y, int z, Direction hang) {
        if (hang == Direction.DOWN && light == TORCH) return;
        put(x, y, z, light == GLOWSTONE || light == SEA_LANTERN ? LANTERN : light, hang, false, Float.NaN, 3);
    }
    private static float yaw(Direction d) { return d.toYRot(); }
    private void stair(int x, int y, int z, Material m, Direction high, boolean upside) { put(x, y, z, m, null, upside, yaw(high), 1); }
    private void bounds() { for (Cell c : cells.values()) { w = Math.max(w, c.x + 1); d = Math.max(d, c.z + 1); h = Math.max(h, c.y + 1); } }

    // ======================= taban bicimleri =======================
    private boolean[][] mask(int w, int d, String s) {
        boolean[][] m = new boolean[w + 2][d + 2]; // cevrede 1 bos
        double cx = (w - 1) / 2.0, cz = (d - 1) / 2.0;
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean in = switch (s) {
                case "L" -> x < (w + 1) / 2 + 0 || z >= d - Math.max(4, (d + 1) / 2);
                case "T" -> z < Math.max(4, d / 2) || Math.abs(x - cx) <= Math.max(2, w / 5);
                case "arti" -> Math.abs(x - cx) <= w / 4.0 + 0.5 || Math.abs(z - cz) <= d / 4.0 + 0.5;
                case "daire" -> { double a = (x - cx) / (w / 2.0), b = (z - cz) / (d / 2.0); yield a * a + b * b <= 1.02; }
                case "sekizgen" -> Math.min(x, w - 1 - x) + Math.min(z, d - 1 - z) >= Math.max(1, Math.min(w, d) / 4);
                default -> true;
            };
            m[x + 1][z + 1] = in;
        }
        return m;
    }
    private static boolean in(boolean[][] m, int x, int z) { return x >= 0 && z >= 0 && x < m.length && z < m[0].length && m[x][z]; }
    private static boolean edge(boolean[][] m, int x, int z) {
        if (!in(m, x, z)) return false;
        for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) if (!in(m, x + a, z + b)) return true;
        return false;
    }
    private static boolean cornerAt(boolean[][] m, int x, int z) {
        boolean e = in(m, x + 1, z), w = in(m, x - 1, z), s = in(m, x, z + 1), n = in(m, x, z - 1);
        return !(e && w) && !(s && n) || e && w && s && n && (!in(m, x + 1, z + 1) || !in(m, x - 1, z - 1) || !in(m, x + 1, z - 1) || !in(m, x - 1, z + 1));
    }
    private static Direction out(boolean[][] m, int x, int z) { for (Direction d : Direction.Plane.HORIZONTAL) if (!in(m, x + d.getStepX(), z + d.getStepZ()) && in(m, x - d.getStepX(), z - d.getStepZ())) return d; return null; }

    /** Duvarlar, dosemeler, pencereler, kapi; donus: catinin baslayacagi y. */
    private int shell(boolean[][] m, int floors, int fh, boolean furnish) {
        int W = m.length, D = m[0].length, off = 0;
        int win = r.nextInt(4), sp = 2 + r.nextInt(3); boolean base = p(0.5), band = p(0.4);
        Material foot = any(COBBLESTONE, STONE_BRICKS, wall[0]);
        for (int f = 0; f < floors; f++) {
            int y0 = f * fh;
            for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
                if (!in(m, x, z)) continue;
                boolean e = edge(m, x, z), c = e && cornerAt(m, x, z);
                put(x + off, y0, z + off, f > 0 && e ? band ? trim : pick(wall) : e ? foot : pick(floor));
                for (int y = 1; y < fh; y++) {
                    if (!e) { air(x, y0 + y, z); continue; }
                    Material mm = c ? corner : base && f == 0 && y == 1 ? foot : pick(wall);
                    Direction o = out(m, x, z);
                    int along = o == null ? 0 : o.getAxis() == Direction.Axis.X ? z : x;
                    if (!c && o != null && fh > 3) {
                        boolean hole = switch (win) { case 0 -> y == 2 && along % sp == 0; case 1 -> (y == 2 || y == 3 && fh > 4) && along % (sp + 1) != 0; case 2 -> y == 2 && along % (sp + 1) < 2; default -> (y == 2 || y == 3) && along % sp == 0; };
                        if (hole && !(fh <= 4 && y == 3)) mm = glass;
                    }
                    put(x, y0 + y, z, mm);
                }
            }
        }
        int top = floors * fh;
        for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) if (in(m, x, z)) put(x, top, z, edge(m, x, z) ? trim : pick(floor));
        // kapi: on yuzde, koseye uzak
        door(m);
        // merdiven (el merdiveni) ve katlar arasi delik
        if (floors > 1) ladder(m, floors * fh);
        if (furnish) furnish(m, floors, fh);
        return top;
    }

    private int dx, dz; private Direction doorOut = Direction.NORTH;
    private void door(boolean[][] m) {
        List<int[]> c = new ArrayList<>();
        for (int x = 0; x < m.length; x++) for (int z = 0; z < m[0].length; z++) if (edge(m, x, z) && !cornerAt(m, x, z)) { Direction o = out(m, x, z); if (o != null && in(m, x - o.getStepX(), z - o.getStepZ()) && !edge(m, x - o.getStepX(), z - o.getStepZ())) c.add(new int[]{x, z, o.get2DDataValue()}); }
        if (c.isEmpty()) return;
        c.sort(Comparator.comparingInt(a -> a[1] * 100 + Math.abs(a[0] - m.length / 2)));
        int[] s = c.get(r.nextInt(Math.min(3, c.size())));
        dx = s[0]; dz = s[1]; doorOut = Direction.from2DDataValue(s[2]);
        put(dx, 1, dz, w("DOOR"), Direction.UP, false, yaw(doorOut.getOpposite()), 2);
        cells.put(key(dx, 2, dz), new Cell(dx, 2, dz, STRUCTURE_VOID, null, false, Float.NaN, 9)); // kapinin ust yarisi
        for (int k = 1; k <= 2; k++) { air(dx + doorOut.getStepX() * k, 1, dz + doorOut.getStepZ() * k); air(dx + doorOut.getStepX() * k, 2, dz + doorOut.getStepZ() * k); }
        if (solid(dx, 3, dz)) light(dx + doorOut.getStepX(), 3, dz + doorOut.getStepZ(), null);
        Direction side = doorOut.getClockWise();
        if (light == TORCH || p(0.5)) put(dx + doorOut.getStepX() + side.getStepX(), 2, dz + doorOut.getStepZ() + side.getStepZ(), TORCH, doorOut, false, Float.NaN, 3);
        Cell l = get(dx + doorOut.getStepX(), 3, dz + doorOut.getStepZ()); if (l != null) cells.remove(key(l.x, l.y, l.z));
    }
    private void ladder(boolean[][] m, int top) {
        for (int x = m.length - 1; x >= 0; x--) for (int z = m[0].length - 1; z >= 0; z--) {
            if (!in(m, x, z) || edge(m, x, z) || Math.abs(x - dx) + Math.abs(z - dz) < 3) continue;
            for (Direction s : Direction.Plane.HORIZONTAL) {
                int wx = x + s.getStepX(), wz = z + s.getStepZ();
                if (!edge(m, wx, wz)) continue;
                for (int y = 1; y < top; y++) { Material old = Optional.ofNullable(get(wx, y, wz)).map(c -> c.m).orElse(AIR); if (!old.isOccluding()) put(wx, y, wz, pick(wall)); put(x, y, z, LADDER, s.getOpposite(), false, Float.NaN, 2); }
                lx = x; lz = z;
                return;
            }
        }
    }
    private int lx = -9, lz = -9;

    private void furnish(boolean[][] m, int floors, int fh) {
        List<int[]> spots = new ArrayList<>();
        for (int x = 0; x < m.length; x++) for (int z = 0; z < m[0].length; z++) if (in(m, x, z) && !edge(m, x, z)) {
            boolean wallNear = edge(m, x + 1, z) || edge(m, x - 1, z) || edge(m, x, z + 1) || edge(m, x, z - 1);
            if (wallNear && Math.abs(x - dx) + Math.abs(z - dz) > 1 && !(x == lx && z == lz) && !(Math.abs(x - lx) + Math.abs(z - lz) == 1)) spots.add(new int[]{x, z});
        }
        Collections.shuffle(spots, r);
        List<Material> things = new ArrayList<>(List.of(CRAFTING_TABLE, FURNACE, CHEST));
        if (p(0.5)) things.add(CHEST); if (p(0.4)) things.add(BOOKSHELF); if (p(0.3)) things.add(BARREL); if (p(0.25)) things.add(FLOWER_POT); if (p(0.2)) things.add(ANVIL); if (p(0.3)) things.add(FURNACE);
        int f = 0;
        for (Material t : things) { if (spots.size() < 4) break; int[] s = spots.remove(0); put(s[0], 1, s[1], t, Direction.UP, false, Float.NaN, 4); }
        // yatak: iki bos hucre
        for (int[] s : spots) {
            for (Direction k : Direction.Plane.HORIZONTAL) {
                int hx = s[0] + k.getStepX(), hz = s[1] + k.getStepZ();
                if (!in(m, hx, hz) || edge(m, hx, hz) || hx == lx && hz == lz || Math.abs(hx - dx) + Math.abs(hz - dz) < 2) continue;
                Cell a = get(hx, 1, hz); if (a != null && a.m != AIR) continue;
                put(s[0], 1, s[1], mat(any("RED", "BLUE", "WHITE", "GREEN", "YELLOW", "BLACK", "CYAN") + "_BED"), Direction.UP, false, yaw(k), 5);
                cells.put(key(hx, 1, hz), new Cell(hx, 1, hz, STRUCTURE_VOID, null, false, Float.NaN, 9));
                f = 1; break;
            }
            if (f == 1) break;
        }
        for (int i = 0; i < floors; i++) { // isik
            int n = 0;
            for (int x = 0; x < m.length && n < 4; x++) for (int z = 0; z < m[0].length && n < 4; z++) if (in(m, x, z) && !edge(m, x, z) && (x * 7 + z * 13) % 11 == 0 && !(x == lx && z == lz)) {
                if (light == TORCH) { Cell c = get(x, i * fh + 1, z); if (c == null || c.m == AIR) put(x, i * fh + 1, z, TORCH, Direction.UP, false, Float.NaN, 4); }
                else light(x, (i + 1) * fh - 1, z, Direction.DOWN);
                n++;
            }
        }
    }

    // ======================= catilar =======================
    private void roof(boolean[][] m, int y, String style) {
        int W = m.length, D = m[0].length;
        switch (style) {
            case "duz" -> { for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) if (edge(m, x, z) && (x + z) % 2 == 0) put(x, y + 1, z, slab, Direction.UP, false, Float.NaN, 1); }
            case "mazgal" -> { for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) if (edge(m, x, z)) { put(x, y + 1, z, pick(wall)); if ((x + z) % 2 == 0) put(x, y + 2, z, pick(wall)); } }
            case "besik" -> { // iki yana egimli
                boolean alongX = W >= D; int span = alongX ? D : W, len = alongX ? W : D;
                for (int i = 0; i * 2 < span; i++) for (int l = 0; l < len; l++) for (int side = 0; side < 2; side++) {
                    int a = side == 0 ? i : span - 1 - i;
                    int x = alongX ? l : a, z = alongX ? a : l;
                    boolean any = false; for (int k = 0; k < span; k++) if (in(m, alongX ? l : k, alongX ? k : l)) any = true;
                    boolean eave = l == 0 || l == len - 1;
                    if (!any && !eave) continue;
                    if (i * 2 == span - 1) { put(x, y + i, z, slab, null, false, Float.NaN, 1); if (in(m, x, z)) put(x, y + i, z, roofFull); continue; }
                    Direction hi = alongX ? side == 0 ? Direction.SOUTH : Direction.NORTH : side == 0 ? Direction.EAST : Direction.WEST;
                    stair(x, y + i, z, roof, hi, false);
                    if (l == 1 || l == len - 2) for (int k = i + 1; k < span - 1 - i; k++) { int gx = alongX ? l : k, gz = alongX ? k : l; if (in(m, gx, gz) && i > 0) put(gx, y + i, gz, pick(wall)); }
                }
            }
            default -> { // kirma cati: kenardan ice dogru yukselir, her tabana uyar
                int[][] dist = new int[W][D]; int max = 0;
                for (int k = 1; k < 20; k++) { boolean ch = false; for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) { if (dist[x][z] != 0) continue; boolean ok = in(m, x, z); if (!ok) { continue; }
                    boolean near = false; for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) { int X = x + a, Z = z + b; if (!in(m, X, Z) ? k == 1 : dist[X][Z] == k - 1 && k > 1) near = true; }
                    if (near) { dist[x][z] = -k; ch = true; } }
                    for (int[] q : dist) for (int i = 0; i < q.length; i++) if (q[i] < 0) { q[i] = -q[i]; max = Math.max(max, q[i]); }
                    if (!ch) break; }
                for (int x = 0; x < W; x++) for (int z = 0; z < D; z++) {
                    int k = dist[x][z]; if (k == 0) continue;
                    Direction hi = null; int up = 0;
                    for (Direction q : Direction.Plane.HORIZONTAL) { int X = x + q.getStepX(), Z = z + q.getStepZ(); int o = in(m, X, Z) ? dist[X][Z] : 0; int back = in(m, x - q.getStepX(), z - q.getStepZ()) ? dist[x - q.getStepX()][z - q.getStepZ()] : 0; if (o > k && back < k) { hi = q; up++; } }
                    if (up == 1) stair(x, y + k, z, roof, hi, false); else if (k == max) put(x, y + k, z, slab, null, false, Float.NaN, 1); else put(x, y + k, z, roofFull);
                }
                // sacak: gecersiz bosluklar kalmasin diye ust kati dolu birak
            }
        }
    }
    private String roofStyle() { return switch (taste) { case "modern" -> "duz"; case "kale" -> any("mazgal", "mazgal", "kirma"); default -> any("besik", "besik", "kirma", "kirma", "duz"); }; }
    private String shape() { return any("kare", "kare", "L", "T", "arti", "sekizgen", "daire", "L"); }

    // ======================= yapilar =======================
    private void house() {
        int w = 6 + r.nextInt(7), d = 6 + r.nextInt(6); String s = shape();
        if (!s.equals("kare")) { w = Math.max(w, 9); d = Math.max(d, 9); }
        boolean[][] m = mask(w, d, s);
        int fl = p(0.35) ? 2 : 1; int top = shell(m, fl, 4 + (p(0.25) ? 1 : 0), true);
        String rs = roofStyle(); if (!s.equals("kare") && rs.equals("besik")) rs = "kirma";
        roof(m, top, rs);
        if (p(0.4)) chimney(m, top);
        if (p(0.45)) porch();
    }
    private void chimney(boolean[][] m, int top) {
        for (int x = m.length - 1; x >= 0; x--) for (int z = 0; z < m[0].length; z++) if (edge(m, x, z) && cornerAt(m, x, z) && Math.abs(x - dx) + Math.abs(z - dz) > 4) { for (int y = 1; y < top + 4; y++) put(x, y, z, any(BRICKS, COBBLESTONE, COBBLESTONE)); return; }
    }
    private void porch() {
        Direction s = doorOut.getClockWise();
        for (int k = 1; k <= 2; k++) for (int a = -1; a <= 1; a++) { int x = dx + doorOut.getStepX() * k + s.getStepX() * a, z = dz + doorOut.getStepZ() * k + s.getStepZ() * a; if (x < 0 || z < 0) return; }
        for (int k = 1; k <= 2; k++) for (int a = -1; a <= 1; a++) {
            int x = dx + doorOut.getStepX() * k + s.getStepX() * a, z = dz + doorOut.getStepZ() * k + s.getStepZ() * a;
            put(x, 0, z, pick(floor));
            if (k == 2 && a != 0) { put(x, 1, z, fence); put(x, 2, z, fence); }
            put(x, 3, z, slab, null, false, Float.NaN, 1);
        }
    }
    private void tower() {
        int s = 5 + 2 * r.nextInt(2); boolean[][] m = mask(s, s, any("kare", "daire", "sekizgen")); if (s == 5) m = mask(5, 5, any("kare", "sekizgen"));
        int top = shell(m, 3 + r.nextInt(3), 4, false);
        crown(m, top);
    }
    private void crown(boolean[][] m, int top) {
        if (p(0.6)) roof(m, top, "mazgal"); else { for (int x = 0; x < m.length; x++) for (int z = 0; z < m[0].length; z++) if (edge(m, x, z) && cornerAt(m, x, z)) for (int y = 1; y <= 3; y++) put(x, top + y, z, fence); for (int x = 0; x < m.length; x++) for (int z = 0; z < m[0].length; z++) if (in(m, x, z)) put(x, top + 4, z, slab, null, false, Float.NaN, 1); }
        if (lx >= 0) put(lx, top, lz, LADDER, get(lx, top - 1, lz) == null ? null : get(lx, top - 1, lz).face, false, Float.NaN, 2);
    }
    private void lighthouse() {
        boolean[][] m = mask(7, 7, "daire"); Material a = mat(any("RED", "BLACK", "BLUE") + "_CONCRETE"); Material[] keep = wall;
        wall = new Material[]{WHITE_CONCRETE}; corner = WHITE_CONCRETE; trim = a;
        int fl = 4 + r.nextInt(2); int top = shell(m, fl, 4, false);
        for (Cell c : new ArrayList<>(cells.values())) if (c.m == WHITE_CONCRETE && (c.y / 4) % 2 == 1) put(c.x, c.y, c.z, a);
        wall = keep;
        for (int x = 0; x < 9; x++) for (int z = 0; z < 9; z++) { if (!in(m, x, z)) continue; if (edge(m, x, z)) { put(x, top + 1, z, GLASS); put(x, top + 2, z, GLASS); } else if (!(x == lx && z == lz)) { if (x == 4 && z == 4) { put(x, top + 1, z, GLOWSTONE); put(x, top + 2, z, GLOWSTONE); } } put(x, top + 3, z, a); }
        if (lx >= 0) put(lx, top, lz, LADDER, get(lx, top - 1, lz).face, false, Float.NaN, 2);
    }
    private void windmill() {
        boolean[][] m = mask(7, 7, any("sekizgen", "kare")); int top = shell(m, 3, 4, true); roof(m, top, "kirma");
        int cx = 4, cy = top - 2, z = 0; // kanatlar on yuzde
        for (int[] q : new int[][]{{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) for (int k = 1; k <= 4; k++) { put(cx + q[0] * k, cy + q[1] * k, z, fence); if (k > 1) put(cx + q[0] * k + q[1], cy + q[1] * k + q[0], z, WHITE_WOOL); }
        put(cx, cy, z, w("LOG"));
    }
    private void farm() {
        int w = 9 + 2 * r.nextInt(3), d = 9 + r.nextInt(3);
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean e = x == 0 || z == 0 || x == w - 1 || z == d - 1;
            if (e) { put(x, 0, z, any(w("LOG"), COBBLESTONE, w("LOG"))); if (x == w / 2 && z == 0) put(x, 1, z, w("FENCE_GATE"), Direction.UP, false, yaw(Direction.SOUTH), 1); else put(x, 1, z, fence); if ((x == 0 || x == w - 1) && (z == 0 || z == d - 1)) put(x, 2, z, TORCH, Direction.UP, false, Float.NaN, 3); }
            else if (x % 5 == 4 && z % 4 == 2) put(x, 0, z, WATER, null, false, Float.NaN, 5);
            else { put(x, 0, z, FARMLAND, null, false, Float.NaN, 6); put(x, 1, z, WHEAT, null, false, Float.NaN, 7); air(x, 2, z); }
        }
    }
    private void well() {
        for (int x = 0; x < 5; x++) for (int z = 0; z < 5; z++) put(x, 0, z, pick(wall));
        for (int x = 1; x < 4; x++) for (int z = 1; z < 4; z++) if (x != 2 || z != 2) put(x, 1, z, any(COBBLESTONE, STONE_BRICKS)); 
        put(2, 1, 2, WATER, null, false, Float.NaN, 5);
        for (int x : new int[]{1, 3}) for (int z : new int[]{1, 3}) { put(x, 2, z, fence); put(x, 3, z, fence); }
        for (int x = 1; x < 4; x++) for (int z = 1; z < 4; z++) put(x, 4, z, slab, null, false, Float.NaN, 1);
        put(2, 3, 2, LANTERN, Direction.DOWN, false, Float.NaN, 3);
    }
    private void fountain() {
        int n = 7 + 2 * r.nextInt(2); boolean[][] m = mask(n, n, any("daire", "sekizgen", "kare")); int c = (n + 1) / 2;
        for (int x = 0; x < n + 2; x++) for (int z = 0; z < n + 2; z++) if (in(m, x, z)) { put(x, 0, z, pick(wall)); if (edge(m, x, z)) put(x, 1, z, any(slab, wall[0]), Direction.UP, false, Float.NaN, 1); }
        for (int y = 1; y <= 3; y++) put(c, y, c, corner);
        put(c, 4, c, WATER, null, false, Float.NaN, 6);
        for (int[] q : new int[][]{{2, 0}, {-2, 0}, {0, 2}, {0, -2}}) if (get(c + q[0], 1, c + q[1]) == null) put(c + q[0], 0, c + q[1], GLOWSTONE);
    }
    private void garden() {
        int w = 7 + r.nextInt(6), d = 7 + r.nextInt(6); Material leaf = w("LEAVES"); Material[] fl = {POPPY, DANDELION, AZURE_BLUET, OXEYE_DAISY, CORNFLOWER, ALLIUM, RED_TULIP, PINK_TULIP};
        boolean hedge = p(0.6);
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) {
            boolean e = x == 0 || z == 0 || x == w - 1 || z == d - 1, path = x == w / 2 || z == d / 2;
            if (path) put(x, 0, z, any(GRAVEL, COBBLESTONE, STONE_BRICKS)); else put(x, 0, z, GRASS_BLOCK);
            if (e && !path) put(x, 1, z, hedge ? leaf : fence); else if (!path && !e && p(0.45)) put(x, 1, z, fl[(x / 2 + z / 3 + r.nextInt(2)) % fl.length], Direction.UP, false, Float.NaN, 4);
        }
        put(w / 2, 1, d / 2, fence); put(w / 2, 2, d / 2, LANTERN, Direction.UP, false, Float.NaN, 3);
    }
    private void pen() {
        int w = 7 + r.nextInt(5), d = 7 + r.nextInt(4);
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) { boolean e = x == 0 || z == 0 || x == w - 1 || z == d - 1; if (!e) { air(x, 1, z); air(x, 2, z); continue; } if (x == w / 2 && z == 0) put(x, 1, z, w("FENCE_GATE"), Direction.UP, false, yaw(Direction.SOUTH), 1); else put(x, 1, z, fence); if ((x + z) % 6 == 0) put(x, 2, z, TORCH, Direction.UP, false, Float.NaN, 3); }
        for (int x = 1; x < 4; x++) for (int z = d - 4; z < d - 1; z++) { put(x, 4, z, slab, null, false, Float.NaN, 1); if ((x == 1 || x == 3) && (z == d - 4 || z == d - 2)) { put(x, 1, z, fence); put(x, 2, z, fence); put(x, 3, z, fence); } }
        if (p(0.6)) put(2, 1, d - 3, HAY_BLOCK);
    }
    private void stall() {
        int n = 1 + r.nextInt(3); Material c2 = WHITE_WOOL;
        for (int i = 0; i < n; i++) { int ox = i * 6; Material a = mat(any("RED", "BLUE", "LIME", "ORANGE", "YELLOW", "PURPLE") + "_WOOL");
            for (int x = 0; x < 5; x++) for (int z = 0; z < 4; z++) { put(ox + x, 0, z, pick(floor)); put(ox + x, 4, z, x % 2 == 0 ? a : c2); if ((x == 0 || x == 4) && (z == 0 || z == 3)) for (int y = 1; y < 4; y++) put(ox + x, y, z, fence); else if (z == 0 && x > 0 && x < 4) put(ox + x, 1, z, any(BARREL, w("PLANKS"), slab), Direction.UP, false, Float.NaN, 1); }
            put(ox + 2, 1, 2, any(CHEST, BARREL, CRAFTING_TABLE), Direction.UP, false, Float.NaN, 4); put(ox + 2, 3, 1, LANTERN, Direction.DOWN, false, Float.NaN, 3); }
    }
    private void greenhouse() {
        int w = 7 + r.nextInt(3), d = 7 + r.nextInt(5); boolean[][] m = mask(w, d, "kare"); Material[] k = wall; wall = new Material[]{GLASS}; corner = w("LOG"); glass = GLASS; trim = w("PLANKS"); floor = new Material[]{GRASS_BLOCK};
        int top = shell(m, 1, 4, false); wall = k;
        for (int x = 0; x < w + 2; x++) for (int z = 0; z < d + 2; z++) if (in(m, x, z) && !edge(m, x, z)) { put(x, top, z, GLASS); if ((x + z) % 2 == 0 && Math.abs(x - dx) + Math.abs(z - dz) > 1) put(x, 1, z, any(POPPY, DANDELION, FERN, CORNFLOWER, ALLIUM), Direction.UP, false, Float.NaN, 4); }
    }
    private void pyramid() {
        int n = 11 + 2 * r.nextInt(3); Material a = any(SANDSTONE, SMOOTH_SANDSTONE, wall[0], CUT_SANDSTONE), cap = any(GOLD_BLOCK, GLOWSTONE, a);
        for (int k = 0; k * 2 < n; k++) for (int x = k; x < n - k; x++) for (int z = k; z < n - k; z++) { boolean e = x == k || z == k || x == n - 1 - k || z == n - 1 - k; if (n - 1 - 2 * k <= 0) put(x, k + 1, z, cap); else if (e) put(x, k + 1, z, a); else if (k == 0) put(x, 0, z, a); }
        int c = n / 2; put(c, 1, 0, AIR); put(c, 2, 0, AIR); put(c, 2, 1, AIR); air(c, 1, 1); put(c, 1, c, TORCH, Direction.UP, false, Float.NaN, 4);
    }
    private void treehouse() {
        int h = 7 + r.nextInt(4); Material log = w("LOG"), leaf = w("LEAVES");
        for (int y = 0; y < h + 6; y++) for (int x = 5; x < 7; x++) for (int z = 5; z < 7; z++) put(x, y, z, log);
        for (int x = 1; x < 11; x++) for (int z = 1; z < 11; z++) { if (x >= 5 && x < 7 && z >= 5 && z < 7) continue; put(x, h, z, pick(floor)); boolean e = x == 1 || z == 1 || x == 10 || z == 10; if (e) put(x, h + 1, z, fence); }
        for (int y = 1; y <= h; y++) put(5, y, 4, LADDER, Direction.NORTH, false, Float.NaN, 2);
        for (int x = 0; x < 12; x++) for (int y = 0; y < 5; y++) for (int z = 0; z < 12; z++) { double a = x - 5.5, b = (y - 1) * 1.5, c = z - 5.5, q = a * a + b * b + c * c; if (q < 34 && q > 14 && p(0.85) && get(x, h + 4 + y, z) == null) put(x, h + 4 + y, z, leaf, null, false, Float.NaN, 1); }
        put(3, h + 1, 3, LANTERN, Direction.UP, false, Float.NaN, 3); put(8, h + 1, 8, CHEST, Direction.UP, false, Float.NaN, 4);
    }
    private void dome() {
        int R = 4 + r.nextInt(3), n = R * 2 + 1; Material a = any(SNOW_BLOCK, wall[0], GLASS, WHITE_CONCRETE);
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) { double q = Math.hypot(x - R, z - R); if (q <= R + 0.3) put(x, 0, z, pick(floor)); for (int y = 1; y <= R; y++) { double t = Math.sqrt(q * q + y * y); if (t <= R + 0.4 && t > R - 0.8) put(x, y, z, a); else if (t <= R - 0.8) air(x, y, z); } }
        put(R, 1, 0, AIR); put(R, 2, 0, AIR); put(R, 1, 1, AIR); put(R, 2, 1, AIR); put(R, 1, R, any(CAMPFIRE, LANTERN), Direction.UP, false, Float.NaN, 4);
    }
    private void gazebo() {
        int n = 7 + 2 * r.nextInt(2); boolean[][] m = mask(n, n, any("sekizgen", "kare")); for (int x = 0; x < n + 2; x++) for (int z = 0; z < n + 2; z++) if (in(m, x, z)) { put(x, 0, z, pick(floor)); if (edge(m, x, z)) { if (cornerAt(m, x, z)) { put(x, 1, z, corner); put(x, 2, z, corner); put(x, 3, z, corner); } else if (x != (n + 1) / 2 && z != (n + 1) / 2) put(x, 1, z, fence); put(x, 4, z, trim); } }
        roof(m, 4, "kirma"); for (Cell c : new ArrayList<>(cells.values())) if (c.y == 5 && edge(m, c.x, c.z)) stair(c.x, 5, c.z, roof, Optional.ofNullable(out(m, c.x, c.z)).orElse(Direction.NORTH).getOpposite(), false);
    }
    private void camp() {
        put(4, 0, 4, any(COBBLESTONE, GRAVEL)); put(4, 1, 4, CAMPFIRE, Direction.UP, false, Float.NaN, 4);
        for (Direction q : Direction.Plane.HORIZONTAL) if (p(0.85)) for (int a = -1; a <= 1; a++) { Direction s = q.getClockWise(); int x = 4 + q.getStepX() * 3 + s.getStepX() * a, z = 4 + q.getStepZ() * 3 + s.getStepZ() * a; if (p(0.5) || a == 0) stair(x, 1, z, w("STAIRS"), q, false); else put(x, 1, z, w("LOG")); }
        for (int[] c : new int[][]{{0, 0}, {8, 8}, {0, 8}, {8, 0}}) if (p(0.6)) { put(c[0], 1, c[1], fence); put(c[0], 2, c[1], LANTERN, Direction.UP, false, Float.NaN, 3); }
    }
    private void gate() {
        int w = 7 + 2 * r.nextInt(2), h = 6 + r.nextInt(3);
        for (int z = 0; z < 2; z++) for (int x = 0; x < w; x++) for (int y = 0; y < h; y++) { double a = Math.abs(x - (w - 1) / 2.0), in = (w - 1) / 2.0 - 2; boolean hole = y > 0 && a <= in && (y < h - 3 || a <= in - (y - (h - 3)) - 0.5 && y < h - 1); put(x, y, z, y == 0 ? pick(floor) : hole ? AIR : pick(wall)); }
        for (int x = 0; x < w; x += 2) for (int z = 0; z < 2; z++) put(x, h, z, pick(wall));
        put(w / 2, h - 2, 0, LANTERN, Direction.DOWN, false, Float.NaN, 3);
    }
    private void walls() { ring(19 + 2 * r.nextInt(6), 4 + r.nextInt(2)); }
    private void ring(int n, int h) {
        int g = n / 2;
        for (int x = 0; x < n; x++) for (int z = 0; z < n; z++) {
            boolean e = x == 0 || z == 0 || x == n - 1 || z == n - 1; if (!e) continue;
            boolean door = (z == 0 || z == n - 1 && p(1)) && Math.abs(x - g) <= 1;
            for (int y = 0; y <= h; y++) { if (door && y > 0 && y < h - 0) { air(x, y, z); continue; } put(x, y, z, pick(wall)); }
            if ((x + z) % 2 == 0) put(x, h + 1, z, pick(wall)); else if ((x + z) % 9 == 0) put(x, h + 1, z, TORCH, Direction.UP, false, Float.NaN, 3);
        }
        for (int cx : new int[]{0, n - 1}) for (int cz : new int[]{0, n - 1}) for (int y = 0; y <= h + 2; y++) put(cx, y, cz, corner);
    }
    private void castle() {
        int n = 21 + 2 * r.nextInt(3); ring(n, 5); Map<Integer, Cell> outer = new LinkedHashMap<>(cells); cells.clear();
        boolean[][] m = mask(9 + 2 * r.nextInt(2), 9, any("kare", "sekizgen")); int top = shell(m, 2, 5, true); roof(m, top, "mazgal"); if (lx >= 0) put(lx, top, lz, LADDER, get(lx, top - 1, lz).face, false, Float.NaN, 2);
        List<Cell> in = new ArrayList<>(cells.values()); cells.clear(); cells.putAll(outer); int o = (n - m.length) / 2, oz = n - m[0].length - 3;
        for (Cell c : in) put(c.x + o, c.y, c.z + oz, c.m, c.face, c.top, c.yaw, c.late);
    }
    private void barn() {
        int w = 9 + r.nextInt(3), d = 11 + r.nextInt(3); wall = new Material[]{any(RED_CONCRETE, w("PLANKS"), mat("SPRUCE_PLANKS"))}; corner = any(WHITE_CONCRETE, w("LOG")); boolean[][] m = mask(w, d, "kare");
        int top = shell(m, 1, 5, false); roof(m, top, "besik"); for (int i = 0; i < 8; i++) { int x = 2 + r.nextInt(w - 3), z = d - 1 - r.nextInt(3); if (Math.abs(x - dx) + Math.abs(z - dz) > 2) put(x, 1, z, HAY_BLOCK); }
    }
    private void ship() {
        int L = 17 + 2 * r.nextInt(3), W = 7; Material hull = any(w("PLANKS"), mat("DARK_OAK_PLANKS"), mat("SPRUCE_PLANKS"));
        for (int z = 0; z < L; z++) for (int y = 1; y <= 4; y++) { double t = Math.min(1, Math.min(z + 1, L - z + 2) / 5.0); double half = (W / 2.0) * t * (0.55 + 0.15 * y); for (int x = 0; x < W; x++) { double a = Math.abs(x - 3); if (a > half) continue; boolean e = a > half - 1 || z == 0 || z == L - 1 || y == 1; if (e) put(x, y, z, hull); else if (y == 4) { } else if (y == 3) put(x, y, z, pick(floor)); } }
        for (int mz : new int[]{L / 3, 2 * L / 3}) { for (int y = 4; y < 13; y++) put(3, y, mz, w("LOG")); for (int y = 7; y < 12; y++) for (int x = 0; x < W; x++) if (x != 3) put(x, y, mz, y == 9 && p(0.7) ? accent : WHITE_WOOL); }
    }
    private void obelisk() {
        int h = 8 + r.nextInt(7); for (int x = 0; x < 7; x++) for (int z = 0; z < 7; z++) { int k = Math.max(Math.abs(x - 3), Math.abs(z - 3)); put(x, 0, z, pick(wall)); if (k == 2) put(x, 1, z, slab, Direction.UP, false, Float.NaN, 1); if (k <= 1) for (int y = 1; y < h; y++) if (k == 0 || y < h - 3) put(x, y, z, y % 4 == 3 && k == 1 ? trim : pick(wall)); }
        put(3, h, 3, any(GLOWSTONE, GOLD_BLOCK, SEA_LANTERN, LANTERN));
    }
    private void lamps() {
        int n = 3 + r.nextInt(3); for (int i = 0; i < n * 6 - 3; i++) for (int z = 0; z < 3; z++) put(i, 0, z, any(GRAVEL, COBBLESTONE, STONE, COARSE_DIRT)); for (int i = 0; i < n; i++) { int z = i % 2 == 0 ? 3 : 4 - 4 + 3; int x = i * 6; put(x, 0, z, wall[0]); for (int y = 1; y < 4; y++) put(x, y, z, fence); put(x, 4, z, w("PLANKS")); put(x, 5, z, LANTERN, Direction.UP, false, Float.NaN, 3); }
    }

    // ======================= heykel ve arma =======================
    private static final String[][] ART = {
            {"GGGGGGGG", "GGGGGGGG", "GKKGGKKG", "GKKGGKKG", "GGGKKGGG", "GGKKKKGG", "GGKKKKGG", "GGKGGKGG"},              // creeper
            {".RR...RR.", "RRRR.RRRR", "RRRRRRRRR", "RRRRRRRRR", ".RRRRRRR.", "..RRRRR..", "...RRR...", "....R...."},         // kalp
            {"..YYYYY..", ".YYYYYYY.", "YYKYYYKYY", "YYKYYYKYY", "YYYYYYYYY", "YKYYYYYKY", ".YKKKKKY.", "..YYYYY.."},         // gulen yuz
            {"........C", ".......CC", "......CC.", ".....CC..", "B...CC...", "BB.CC....", ".BBC.....", "..BB.....", ".BBBB....", "BB..B...."}, // kilic
            {"Y..Y..Y", "Y..Y..Y", "YY.Y.YY", "YYYYYYY", "YRYBYRY", "YYYYYYY"},                                           // tac
            {"..OO....OO..", ".OWWO..OWWO.", "OWWWWOOWWWWO", "OWKWWOOWKWWO", ".OWWO..OWWO.", "..OOOOOOOO..", "...O.OO.O..."}, // baykus/kurbaga
            {"...WWWW...", "..WWWWWW..", ".WWWWWWWW.", ".WKKWWKKW.", ".WKKWWKKW.", ".WWWKKWWW.", "..WWWWWW..", "..WKWKWK.."}, // kurukafa
            {"RRRRRRRRRRRR", "RRRRWWRRRRRR", "RRRWRRRRWRRR", "RRWRRRRWWWRR", "RRWRRRRWWRRR", "RRRWRRRRWRRR", "RRRRWWRRRRRR", "RRRRRRRRRRRR"}, // bayrak
    };
    private Material ink(char c, String t) { return mat(switch (c) { case 'G' -> "LIME"; case 'K' -> "BLACK"; case 'R' -> "RED"; case 'Y' -> "YELLOW"; case 'C' -> "CYAN"; case 'B' -> "BROWN"; case 'O' -> "ORANGE"; default -> "WHITE"; } + "_" + t); }
    private void statue() {
        if (p(0.35)) { golem(); return; }
        String[] a = ART[r.nextInt(ART.length)]; String t = any("CONCRETE", "WOOL", "TERRACOTTA", "CONCRETE"); art(a, t);
    }
    private void art(String[] a, String t) {
        int W = a[0].length(), H = a.length;
        for (int x = 0; x < W; x++) { put(x, 0, 1, pick(wall)); put(x, 1, 1, pick(wall)); }
        for (int y = 0; y < H; y++) for (int x = 0; x < W; x++) { char c = a[H - 1 - y].charAt(x); if (c != '.') put(x, y + 2, 1, ink(c, t)); }
    }
    private void golem() { // insan bicimli heykel
        Material skin = any(COPPER_BLOCK, GOLD_BLOCK, STONE, wall[0], IRON_BLOCK), cl = pick(wall);
        if (skin == GOLD_BLOCK || skin == IRON_BLOCK) skin = any(SMOOTH_STONE, ORANGE_TERRACOTTA);
        for (int x = 0; x < 8; x++) for (int z = 0; z < 4; z++) put(x, 0, z, pick(wall));
        for (int y = 1; y <= 4; y++) for (int x : new int[]{2, 3, 4, 5}) for (int z = 1; z < 3; z++) if (x != 3 || y > 0) put(x, y, z, cl);
        for (int y = 5; y <= 9; y++) for (int x = 2; x < 6; x++) for (int z = 1; z < 3; z++) put(x, y, z, trim);
        for (int y = p(0.5) ? 6 : 9; y <= 9; y++) for (int z = 1; z < 3; z++) { put(1, y, z, skin); put(6, y, z, skin); }
        for (int y = 10; y <= 13; y++) for (int x = 2; x < 6; x++) for (int z = 0; z < 4; z++) put(x, y, z, skin);
        put(3 - 1 + 0, 12, 0, BLACK_CONCRETE); put(5, 12, 0, BLACK_CONCRETE);
        if (p(0.5)) for (int y = 5; y < 13; y++) put(7, y, 1, y < 7 ? w("LOG") : LIGHT_BLUE_CONCRETE);
    }
    private static final Map<Character, String> FONT = new HashMap<>();
    static {
        String[] f = {"A01110100011111110001", "B11110111101000111110", "C01111100001000001111", "D11110100011000111110", "E11111111001000011111", "F11111111001000010000", "G01111100111000101111", "H10001111111000110001", "I11111001000010011111", "J00111000101001001100",
                "K10010111001001010001", "L10000100001000011111", "M11011101011000110001", "N11001101011001110001", "O01110100011000101110", "P11110100011111010000", "R11110100011111010001", "S01111111000001111110", "T11111001000010000100", "U10001100011000101110", "V10001100010101000100", "Y10001010100010000100", "Z11111000100010011111", "X10001010100101010001", "W10001101011101110001", "Q01110100011001001101",
                "001110110011010101110", "101100001000010001110", "211110001101100011111", "311111001100000111110", "400110010101111100010", "511111111000001111110", "601111111101000101110", "711111000100010000100", "801110011101000101110", "901110100010111111110"};
        for (String s : f) FONT.put(s.charAt(0), s.substring(1));
    }
    private void banner(String tag) {
        String t = any("CONCRETE", "WOOL"); char ink = any('R', 'Y', 'W', 'C', 'G', 'O'), bg = ink == 'W' ? 'K' : any('K', 'W', 'K'); int n = tag.length(), W = n * 6 + 1; String[] rows = new String[6]; Arrays.fill(rows, "");
        for (int y = 0; y < 6; y++) { StringBuilder s = new StringBuilder().append(bg); for (char c : tag.toCharArray()) { String g = FONT.getOrDefault(c, FONT.get('X')); for (int x = 0; x < 5; x++) s.append(y == 0 || y == 5 ? bg : g.charAt((y - 1) * 5 + x) == '1' ? ink : bg); s.append(bg); } rows[y] = s.toString(); }
        art(rows, t);
    }

    // ======================= toplanabilir malzeme =======================
    /** Tasarimdaki her blogu, oyuncunun kendi kesip kazip uretebilecegi bir bloga cevirir. Renkler: beyaz diyorit, pembemsi granit, gri andezit, ahsap. */
    private void gatherable(boolean sign) {
        Map<Material, Material> to = new LinkedHashMap<>(); Map<Material, Integer> n = new HashMap<>();
        if (sign) { int k = 0; Map<Material, Integer> c = needs(); List<Material> l = new ArrayList<>(c.keySet()); l.sort(Comparator.comparingInt(x -> -c.get(x))); for (Material x : l) to.put(x, k++ == 0 ? COBBLESTONE : k == 2 ? w("PLANKS") : w("LOG")); }
        else for (Cell c : cells.values()) to.computeIfAbsent(c.m, this::natural);
        for (Cell c : cells.values()) n.merge(to.getOrDefault(c.m, c.m), 1, Integer::sum);
        for (var e : to.entrySet()) { // cok isteyen pahali malzeme yerine kolay olani
            Material x = e.getValue(); int k = n.getOrDefault(x, 0); String s = x.name();
            int cap = s.startsWith("STONE") || s.equals("SMOOTH_STONE") ? 96 : s.startsWith("POLISHED") || s.equals("ANDESITE") || s.equals("DIORITE") || s.equals("GRANITE") ? 80 : s.endsWith("_WOOL") ? 10 : s.equals("GLASS") ? 18 : s.endsWith("_LEAVES") ? 160 : 1 << 20;
            if (k > cap) e.setValue(x == GLASS ? GLASS_PANE : fallback(x, wood));
        }
        for (var e : new ArrayList<>(cells.entrySet())) { Cell c = e.getValue(); Material m = to.getOrDefault(c.m, c.m); if (m != c.m) e.setValue(new Cell(c.x, c.y, c.z, m, c.face, c.top, c.yaw, c.late)); }
    }
    private Material natural(Material m) {
        String s = m.name();
        if (m == AIR || m == STRUCTURE_VOID || m == FARMLAND || m == WHEAT || m == WATER) return m;
        for (String t : new String[]{"SPRUCE", "DARK_OAK", "OAK", "BIRCH", "STRIPPED"}) if (s.startsWith(t + "_") && !s.startsWith(wood + "_")) { String part = s.replace("STRIPPED_", ""); for (String q : new String[]{"PLANKS", "LOG", "STAIRS", "SLAB", "FENCE_GATE", "FENCE", "DOOR", "LEAVES"}) if (part.endsWith("_" + q)) return t.equals("STRIPPED") ? w("PLANKS") : w(q); }
        if (s.endsWith("_BED")) return WHITE_BED;
        if (s.endsWith("GLASS_PANE")) return GLASS_PANE; if (s.endsWith("GLASS")) return GLASS;
        if (s.endsWith("_WOOL")) return s.startsWith("RED") || s.startsWith("ORANGE") || s.startsWith("PINK") ? RED_WOOL : s.startsWith("YELLOW") || s.startsWith("LIME") ? YELLOW_WOOL : s.startsWith("BLUE") || s.startsWith("CYAN") || s.startsWith("PURPLE") ? BLUE_WOOL : s.startsWith("WHITE") ? WHITE_WOOL : w("PLANKS");
        if (s.endsWith("_CONCRETE") || s.endsWith("_TERRACOTTA")) return s.startsWith("WHITE") || s.startsWith("LIGHT_GRAY") || s.startsWith("LIGHT_BLUE") ? POLISHED_DIORITE : s.startsWith("RED") || s.startsWith("ORANGE") || s.startsWith("PINK") || s.startsWith("PURPLE") ? POLISHED_GRANITE : s.startsWith("BLACK") || s.startsWith("GRAY") ? COBBLESTONE : s.startsWith("BLUE") || s.startsWith("CYAN") ? POLISHED_ANDESITE : s.startsWith("BROWN") ? w("LOG") : w("PLANKS");
        if (s.endsWith("_STAIRS") && !s.startsWith(wood)) return s.startsWith("STONE_BRICK") ? STONE_BRICK_STAIRS : s.contains("BRICK_") && !s.contains("DEEP") ? w("STAIRS") : COBBLESTONE_STAIRS;
        if (s.endsWith("_SLAB") && !s.startsWith(wood)) return s.startsWith("STONE_BRICK") ? STONE_BRICK_SLAB : s.contains("BRICK_") && !s.contains("DEEP") ? w("SLAB") : COBBLESTONE_SLAB;
        return switch (m) {
            case CRACKED_STONE_BRICKS, MOSSY_STONE_BRICKS, CHISELED_STONE_BRICKS -> STONE_BRICKS;
            case MOSSY_COBBLESTONE, DEEPSLATE_BRICKS, DEEPSLATE_TILES, SANDSTONE, SMOOTH_SANDSTONE, CUT_SANDSTONE, SNOW_BLOCK -> COBBLESTONE;
            case SMOOTH_STONE, COPPER_BLOCK, IRON_BLOCK -> POLISHED_ANDESITE; case QUARTZ_PILLAR -> POLISHED_DIORITE; case BRICKS, GOLD_BLOCK -> POLISHED_GRANITE; case MUD_BRICKS, MOSS_BLOCK -> w("PLANKS");
            case GLOWSTONE, SEA_LANTERN -> LANTERN; case BOOKSHELF, ANVIL, HAY_BLOCK -> BARREL; case FLOWER_POT -> TORCH; default -> m;
        };
    }
    /** Bulunamayan malzemenin yerine ne konur; null: yerine konacak sey yok, AIR: bos birak. */
    static Material fallback(Material m, String wood) {
        String s = m.name();
        if (m == STONE_BRICK_STAIRS) return COBBLESTONE_STAIRS; if (m == STONE_BRICK_SLAB) return COBBLESTONE_SLAB;
        if (s.endsWith("_BED") || Set.of(POPPY, DANDELION, AZURE_BLUET, OXEYE_DAISY, CORNFLOWER, ALLIUM, RED_TULIP, PINK_TULIP, FERN, WATER, CAMPFIRE).contains(m)) return AIR;
        if (s.endsWith("_WOOL") || m == POLISHED_DIORITE || m == POLISHED_GRANITE || m == DIORITE || m == GRANITE || m == BARREL) return material(wood + "_PLANKS");
        if (m == GLASS || m == GLASS_PANE || s.endsWith("_LEAVES")) return material(wood + "_FENCE");
        if (m == LANTERN) return TORCH;
        if (m == STONE || m == STONE_BRICKS || m == POLISHED_ANDESITE || m == ANDESITE || m == GRAVEL || m == COARSE_DIRT) return COBBLESTONE;
        return null;
    }
    private static Material material(String n) { Material m = Material.matchMaterial(n); return m == null ? OAK_PLANKS : m; }

    /** Malzeme listesi (ozel hucreler haric). */
    Map<Material, Integer> needs() { Map<Material, Integer> n = new LinkedHashMap<>(); for (Cell c : cells.values()) if (c.m != AIR && c.m != STRUCTURE_VOID && c.m != FARMLAND && c.m != WHEAT && c.m != WATER) n.merge(c.m, 1, Integer::sum); return n; }
    int solidCount() { int n = 0; for (Cell c : cells.values()) if (c.m != AIR && c.m != STRUCTURE_VOID) n++; return n; }
}
