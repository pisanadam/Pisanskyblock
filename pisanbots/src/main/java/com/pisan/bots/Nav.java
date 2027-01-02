package com.pisan.bots;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/** Yol bulma (A*) ve yolu yuruyen ayaklar: yurur, ziplar, iner, yuzer, tirmanir, kapi acar; izin varsa kazar, kopru ve merdiven sutunu koyar. */
final class Nav {

    interface Goal {
        boolean at(int x, int y, int z);
        double h(int x, int y, int z);
    }

    static Goal near(BlockPos p, double r) {
        return new Goal() {
            public boolean at(int x, int y, int z) { double a = x - p.getX(), b = y - p.getY(), c = z - p.getZ(); return a * a + b * b + c * c <= r * r; }
            public double h(int x, int y, int z) { return Math.max(0, dist(x - p.getX(), y - p.getY(), z - p.getZ()) - r); }
            public String toString() { return "near" + p.toShortString(); }
        };
    }
    /** Blogu uzanip kirabilecegi / koyabilecegi, ama kendisinin icinde durmadigi yer. */
    static Goal reach(BlockPos p) {
        return new Goal() {
            public boolean at(int x, int y, int z) {
                if (x == p.getX() && z == p.getZ() && (y == p.getY() || y + 1 == p.getY())) return false;
                double a = x - p.getX(), b = y + 1.1 - p.getY(), c = z - p.getZ(); return a * a + b * b + c * c <= 3.9 * 3.9;
            }
            public double h(int x, int y, int z) { return Math.max(0, dist(x - p.getX(), y + 1 - p.getY(), z - p.getZ()) - 3.5); }
            public String toString() { return "reach" + p.toShortString(); }
        };
    }
    static Goal column(int gx, int gz, double r) {
        return new Goal() {
            public boolean at(int x, int y, int z) { double a = x - gx, c = z - gz; return a * a + c * c <= r * r; }
            public double h(int x, int y, int z) { return Math.max(0, dist(x - gx, 0, z - gz) - r); }
            public String toString() { return "col" + gx + "," + gz; }
        };
    }
    static Goal away(BlockPos p, double r) {
        return new Goal() {
            public boolean at(int x, int y, int z) { return dist(x - p.getX(), 0, z - p.getZ()) >= r; }
            public double h(int x, int y, int z) { return Math.max(0, r - dist(x - p.getX(), 0, z - p.getZ())); }
        };
    }
    private static double dist(double a, double b, double c) {
        a = Math.abs(a); b = Math.abs(b); c = Math.abs(c);
        return Math.max(a, c) + 0.41 * Math.min(a, c) + b * 0.8;
    }

    private static final class Node {
        final int x, y, z; double g = 1e18, f; Node from; Step step; boolean closed;
        Node(int x, int y, int z) { this.x = x; this.y = y; this.z = z; }
    }
    static final class Step {
        final int x, y, z; final List<BlockPos> dig; final BlockPos put; final boolean pillar;
        Step(int x, int y, int z, List<BlockPos> dig, BlockPos put, boolean pillar) { this.x = x; this.y = y; this.z = z; this.dig = dig; this.put = put; this.pillar = pillar; }
    }
    enum S { IDLE, SEARCH, GO, DONE, FAIL }

    private static final double WALK = 4, INF = 1e9;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    final Body me; final Hands hands; Cells.View view;
    /** Bu blogu kazabilir miyim (baskasinin topragi / yapisi degilse). */
    java.util.function.Predicate<BlockPos> mayDig = p -> true;
    /** Dogal olmasa da sokebilecegim kendi bloklarim (insaatta sikisinca). */
    java.util.function.Predicate<BlockPos> own = p -> false;
    /** Kendi yapisinin bitmis parcasi: ancak baska yol yoksa delinir. */
    java.util.function.Predicate<BlockPos> built = p -> false;
    boolean strict;
    /** Iskele olarak koydugum bloklar buraya bildirilir (sonra toplanir). */
    java.util.function.Consumer<BlockPos> placed = p -> { };

    private Goal goal; private boolean dig, put;
    S state = S.IDLE;
    boolean sprint = true;
    /** Duz yolda ziplayarak kosma huyu (0: hic). */
    double hop; private int hopFor, hopWait; private boolean flying;
    // arama
    private Long2ObjectOpenHashMap<Node> nodes; private PriorityQueue<Node> open; private Node best, start; private double bestScore; private int expanded, max; private int blocksLeft;
    private final Map<BlockState, Integer> digCost = new IdentityHashMap<>();
    // yurume
    private List<Step> path = List.of(); private int idx; private int still, retries, partials; private double lastDist; private boolean partial;
    private double lastGoalDist; private BlockPos openedDoor;
    static long nanos; // olcum

    Nav(Body me, Hands hands) { this.me = me; this.hands = hands; this.view = new Cells.View(me.level()); }

    void stop() { state = S.IDLE; goal = null; path = List.of(); nodes = null; open = null; hands.stop(); }

    /** Hedefi verir; her tik tick() cagrilir. */
    /** Yalniz tam yol kabul et (yari yola kadar gidip magaraya girme). */
    boolean whole;
    void go(Goal g, boolean mayDig, boolean mayPut) {
        goal = g; dig = mayDig; put = mayPut; retries = 0; partials = 0; lastGoalDist = 1e9; max = 5000; path = List.of(); begin();
    }
    boolean busy() { return state == S.SEARCH || state == S.GO; }

    private BlockPos feet() {
        BlockPos p = BlockPos.containing(me.getX(), me.getY() + 0.01, me.getZ());
        if (view.level != me.level()) view = new Cells.View(me.level());
        int c = view.cell(p.getX(), p.getY(), p.getZ());
        if (me.getY() - Math.floor(me.getY()) > 0.8 && (c & (Cells.FLOOR)) != 0) p = p.above(); // toprak yol, sandik ustu
        // kenarda duruyorsa altinda zemin olan komsuyu esas al
        if (me.onGround() && !stand(p.getX(), p.getY(), p.getZ())) {
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
                double ox = p.getX() + dx + 0.5 - me.getX(), oz = p.getZ() + dz + 0.5 - me.getZ();
                if (Math.abs(ox) < 0.82 && Math.abs(oz) < 0.82 && stand(p.getX() + dx, p.getY(), p.getZ() + dz)) return p.offset(dx, 0, dz);
            }
        }
        return p;
    }

    private boolean stand(int x, int y, int z) {
        int f = view.cell(x, y, z);
        return (f & (Cells.PASS | Cells.HALF | Cells.WATER | Cells.DOOR)) != 0 && ((f & (Cells.HALF | Cells.WATER | Cells.CLIMB)) != 0 || (view.cell(x, y - 1, z) & Cells.FLOOR) != 0);
    }

    // ======================= arama =======================
    private void begin() {
        view.forget(); digCost.clear();
        nodes = new Long2ObjectOpenHashMap<>(1024); open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.f));
        BlockPos p = feet();
        start = node(p.getX(), p.getY(), p.getZ()); start.g = 0; start.f = goal.h(start.x, start.y, start.z) * WALK; open.add(start);
        best = start; bestScore = goal.h(start.x, start.y, start.z); expanded = 0; state = S.SEARCH;
        blocksLeft = hands.count(Nav::junk);
        still = 0;
    }

    /** Iskele / kopru icin harcanabilir bloklar. */
    static boolean junk(org.bukkit.Material m) {
        return switch (m) { case DIRT, COBBLESTONE, COBBLED_DEEPSLATE, NETHERRACK, GRANITE, DIORITE, ANDESITE, TUFF -> true; default -> false; };
    }

    private Node node(int x, int y, int z) {
        long k = BlockPos.asLong(x, y, z);
        Node n = nodes.get(k);
        if (n == null) nodes.put(k, n = new Node(x, y, z));
        return n;
    }

    private void search(int budget) {
        while (budget-- > 0) {
            Node n = open.poll();
            if (n == null || expanded++ > max) { finish(best, true); return; }
            if (n.closed) continue;
            n.closed = true;
            if (goal.at(n.x, n.y, n.z)) { finish(n, false); return; }
            double h = goal.h(n.x, n.y, n.z), sc = h + n.g / WALK * 0.08;
            if (sc < bestScore) { bestScore = sc; best = n; }
            expand(n);
        }
    }

    private void finish(Node end, boolean part) {
        nodes = null; open = null;
        ArrayList<Step> l = new ArrayList<>();
        for (Node n = end; n != null && n.from != null; n = n.from) l.add(n.step);
        Collections.reverse(l);
        partial = part;
        if (part && whole) { state = S.FAIL; return; }
        if (part) {
            double d = goal.h(end.x, end.y, end.z);
            if (l.isEmpty() || d > lastGoalDist - 3 && ++partials > 2) { state = S.FAIL; return; }
            lastGoalDist = Math.min(lastGoalDist, d);
        }
        path = l; idx = 0; lastDist = 1e9; still = 0; state = S.GO;
    }

    private List<BlockPos> tmp;
    /** Hucrenin gecilebilir olma bedeli; kazilacaksa tmp'ye ekler. */
    private double clear(int x, int y, int z) {
        BlockState s = view.state(x, y, z);
        if (s == null) return INF;
        int c = Cells.of(s);
        if ((c & Cells.PASS) != 0) return 0;
        if ((c & Cells.WATER) != 0) return 3;
        if ((c & Cells.DOOR) != 0) return 3;
        if (!dig || (c & Cells.BAD) != 0) return INF;
        double extra = 0;
        if ((c & Cells.NATURAL) == 0) { if (!own.test(new BlockPos(x, y, z))) return INF; if (built.test(new BlockPos(x, y, z))) { if (strict) return INF; extra = 240; } else extra = 60; }
        // yanindan / ustunden sivi akacaksa kazma
        for (Direction d : Direction.values()) {
            if (d == Direction.DOWN) continue;
            int n = view.cell(x + d.getStepX(), y + d.getStepY(), z + d.getStepZ());
            if ((n & (Cells.LAVA | Cells.WATER)) != 0) return INF;
        }
        BlockPos p = new BlockPos(x, y, z);
        if (!mayDig.test(p)) return INF;
        double t = digCost.computeIfAbsent(s, hands::digTicks) + 4 + extra;
        if ((view.cell(x, y + 1, z) & Cells.FALLS) != 0) t += 25;
        tmp.add(p);
        return t;
    }

    private void relax(Node from, int x, int y, int z, double cost, BlockPos putAt, boolean pillar) {
        if (cost >= INF) return;
        Node n = node(x, y, z);
        double g = from.g + cost;
        if (n.closed || g >= n.g) return;
        n.g = g; n.f = g + goal.h(x, y, z) * WALK * 1.15; n.from = from;
        n.step = new Step(x, y, z, tmp.isEmpty() ? List.of() : tmp, putAt, pillar);
        open.add(n);
    }

    private void expand(Node n) {
        int x = n.x, y = n.y, z = n.z;
        int here = view.cell(x, y, z), under = view.cell(x, y - 1, z);
        boolean swim = (here & Cells.WATER) != 0;
        boolean firm = (under & Cells.FLOOR) != 0 || (here & Cells.HALF) != 0;
        for (int i = 0; i < 8; i++) {
            int dx = DIRS[i][0], dz = DIRS[i][1], tx = x + dx, tz = z + dz;
            if (i >= 4) { // capraz: yalniz duz ve engelsiz
                if (pass(tx, y, tz) && pass(tx, y + 1, tz) && pass(x + dx, y, z) && pass(x + dx, y + 1, z) && pass(x, y, z + dz) && pass(x, y + 1, z + dz) && walkable(tx, y, tz) && ((here | view.cell(tx, y, tz)) & Cells.DOOR) == 0) {
                    tmp = new ArrayList<>(0);
                    relax(n, tx, y, tz, WALK * 1.42 * (swim ? 2 : 1), null, false);
                }
                continue;
            }
            int tf = view.cell(tx, y, tz);
            if (tf == Cells.UNKNOWN) continue;
            // duz
            if ((tf & (Cells.HALF)) != 0) {
                tmp = new ArrayList<>(2);
                relax(n, tx, y, tz, WALK * 1.2 + clear(tx, y + 1, tz), null, false);
            } else {
                tmp = new ArrayList<>(3);
                double c = clear(tx, y, tz) + clear(tx, y + 1, tz);
                if (c < INF) {
                    int tu = view.cell(tx, y - 1, tz);
                    boolean wet = (tf & Cells.WATER) != 0;
                    if ((tu & (Cells.FLOOR)) != 0 || wet || (tf & Cells.CLIMB) != 0) relax(n, tx, y, tz, c + WALK * (wet || swim ? 2 : 1) + (wet && (view.cell(tx, y + 2, tz) & Cells.WATER) != 0 ? 6 : 0), null, false);
                    else if ((tu & (Cells.PASS | Cells.WATER | Cells.HALF)) != 0) { // asagi in
                        List<BlockPos> keep = tmp;
                        for (int d = 1; d <= 24; d++) {
                            int f = view.cell(tx, y - d, tz), g = view.cell(tx, y - d - 1, tz);
                            if ((f & (Cells.PASS | Cells.WATER | Cells.HALF)) == 0) break;
                            boolean w = (f & Cells.WATER) != 0;
                            if (w || (f & (Cells.HALF | Cells.CLIMB)) != 0 || (g & Cells.FLOOR) != 0) {
                                if (d <= 3 || w && view.cell(tx, y - d - 1, tz) != 0) relax(n, tx, y - d, tz, c + WALK * 1.3 + d * 2 + (d == 3 ? 4 : 0), null, false);
                                break;
                            }
                        }
                        tmp = keep;
                        if (put && blocksLeft > 0 && firm && !swim && (tu & Cells.REPL) != 0) // kopru
                            relax(n, tx, y, tz, c + WALK + 16, new BlockPos(tx, y - 1, tz), false);
                    } else if (put && blocksLeft > 0 && firm && (tu & Cells.LAVA) != 0) relax(n, tx, y, tz, c + WALK + 40, new BlockPos(tx, y - 1, tz), false);
                }
            }
            // yukari basamak
            int step = view.cell(tx, y, tz);
            if ((firm || swim) && (step & Cells.FLOOR) != 0) {
                tmp = new ArrayList<>(3);
                double c = clear(x, y + 2, z) + clear(tx, y + 1, tz) + clear(tx, y + 2, tz);
                relax(n, tx, y + 1, tz, c + WALK * 1.8 + (swim ? 6 : 0), null, false);
            }
        }
        // dikey
        if (swim || (here & Cells.CLIMB) != 0) {
            int up = view.cell(x, y + 1, z);
            tmp = new ArrayList<>(0);
            if ((up & (Cells.WATER | Cells.CLIMB)) != 0) relax(n, x, y + 1, z, 8, null, false);
            else if ((here & Cells.CLIMB) != 0 && (up & Cells.PASS) != 0) relax(n, x, y + 1, z, 8, null, false);
            if ((under & (Cells.WATER | Cells.CLIMB)) != 0) relax(n, x, y - 1, z, 8, null, false);
        } else if ((under & Cells.CLIMB) != 0) { tmp = new ArrayList<>(0); relax(n, x, y - 1, z, 8, null, false); }
        if (put && blocksLeft > 0 && firm && !swim && (here & Cells.CLIMB) == 0 && (here & Cells.HALF) == 0) {
            tmp = new ArrayList<>(1);
            relax(n, x, y + 1, z, clear(x, y + 2, z) + 22, new BlockPos(x, y, z), true);
        }
        if (dig && (under & Cells.FLOOR) != 0) {
            int b2 = view.cell(x, y - 2, z);
            if ((b2 & Cells.FLOOR) != 0) { tmp = new ArrayList<>(1); relax(n, x, y - 1, z, clear(x, y - 1, z) + 6, null, false); }
        }
    }

    private boolean pass(int x, int y, int z) { return (view.cell(x, y, z) & (Cells.PASS | Cells.WATER)) != 0; }
    private boolean walkable(int x, int y, int z) { return (view.cell(x, y - 1, z) & Cells.FLOOR) != 0 || (view.cell(x, y, z) & Cells.WATER) != 0; }

    // ======================= yurume =======================
    S tick() {
        long t0 = System.nanoTime();
        if (state == S.SEARCH) {
            search(350);
            if (state == S.SEARCH) { nanos += System.nanoTime() - t0; if (me.isInWater()) me.tread(); return state; }
        }
        if (state == S.GO) follow();
        nanos += System.nanoTime() - t0;
        return state;
    }

    private void again() {
        if (++retries > 6) { state = S.FAIL; return; }
        hands.stop();
        begin();
    }

    private void follow() {
        if (view.level != me.level()) { again(); return; }
        BlockPos f = feet();
        if (idx >= path.size()) {
            if (partial) { retries = 0; begin(); return; }
            if (goal.at(f.getX(), f.getY(), f.getZ()) || path.isEmpty()) state = S.DONE; else again();
            return;
        }
        // ileride zaten vardigimiz bir adim varsa atla (vurulup savrulma, kose kesme)
        for (int k = Math.min(path.size() - 1, idx + 3); k > idx; k--) {
            Step s = path.get(k);
            boolean clean = true;
            for (int j = idx; j <= k; j++) if (path.get(j).put != null || !path.get(j).dig.isEmpty()) clean = false;
            if (clean && s.x == f.getX() && s.y == f.getY() && s.z == f.getZ()) { idx = k; break; }
        }
        Step s = path.get(idx);
        double cx = s.x + 0.5, cz = s.z + 0.5, dx = cx - me.getX(), dz = cz - me.getZ(), h = Math.sqrt(dx * dx + dz * dz), dy = s.y - me.getY();
        boolean wet = me.isInWater(), last = idx == path.size() - 1;
        if (me.onGround() || wet) flying = false;

        // 1) onundeki bloklari kaz
        for (BlockPos b : s.dig) {
            BlockState st = Cells.at(me.level(), b);
            if ((Cells.of(st) & (Cells.PASS | Cells.WATER)) != 0) continue;
            if (wet) me.tread();
            Hands.R r = hands.dig(b);
            if (r == Hands.R.FAIL) { if (h > 1.6) me.toward(cx, cz, 0.6); if (++still > 25) again(); }
            return;
        }
        // 2) sutun: zipla, altina koy
        if (s.pillar) {
            if (me.getY() > s.y - 0.05 && me.onGround()) { next(); return; }
            BlockPos base = s.put;
            if (Math.abs(me.getX() - cx) > 0.2 || Math.abs(me.getZ() - cz) > 0.2) me.toward(cx, cz, 0.35);
            int slot = hands.find(i -> junk(i.getType()));
            if (slot < 0) { again(); return; }
            hands.hold(slot);
            me.look(Vec3.atBottomCenterOf(base));
            if (me.onGround()) me.jump = me.getXRot() > 60;
            else if (me.getY() > base.getY() + 1.0 && hands.place(base, slot, null, false, null)) placed.accept(base);
            if (++still > 60) again();
            return;
        }
        // 3) kopru
        if (s.put != null && (view.cell(s.put) & Cells.FLOOR) == 0) {
            me.sneak = true;
            int slot = hands.find(i -> junk(i.getType()));
            if (slot < 0) { again(); return; }
            if (hands.place(s.put, slot, null, false, null)) placed.accept(s.put);
            else { me.toward(cx, cz, h > 0.8 ? 0.5 : 0); if (++still > 60) again(); }
            return;
        }
        // 4) kapi
        BlockState at = Cells.at(me.level(), new BlockPos(s.x, s.y, s.z));
        if ((Cells.of(at) & Cells.DOOR) != 0 && !at.getValue(BlockStateProperties.OPEN) && doorBlocks(at, dx, dz)) {
            if (h < 2.5) { if (hands.use(new BlockPos(s.x, s.y, s.z))) openedDoor = new BlockPos(s.x, s.y, s.z); if (++still > 40) again(); return; }
        }
        if (openedDoor != null && me.distanceToSqr(Vec3.atCenterOf(openedDoor)) > 2.6) {
            BlockState d = Cells.at(me.level(), openedDoor);
            if ((Cells.of(d) & Cells.DOOR) == 0 || !d.getValue(BlockStateProperties.OPEN) || me.distanceToSqr(Vec3.atCenterOf(openedDoor)) > 14 || hands.use(openedDoor)) openedDoor = null;
        }
        // 5) var mi
        double tol = last ? 0.35 : 0.5;
        // merdivenden yana cikilacaksa once tam o kata inilir: erken donen, kafasini tavana dayayip geri tirmanir
        boolean turn = !wet && me.onClimbable() && !last && (path.get(idx + 1).x != s.x || path.get(idx + 1).z != s.z);
        boolean yok = wet || me.onClimbable() ? dy < 0.9 && dy > (wet && water(idx) ? -1.9 : turn ? -0.25 : -0.9) : dy < 0.6 && dy > (flying ? -1.45 : -0.6) && (me.onGround() || flying || h < 0.3);
        if (h < tol && yok) { next(); return; }

        // 6) yuru
        me.toward(cx, cz, last && h < 0.6 ? 0.5 : 1);
        Step peek = path.get(Math.min(path.size() - 1, idx + 3));
        boolean straight = !last && Math.abs(peek.y - s.y) <= 1 && s.dig.isEmpty() && path.get(idx + 1).dig.isEmpty() && path.get(idx + 1).put == null;
        me.sprint = sprint && straight;
        boolean climb = (view.cell(s.x, s.y, s.z) & Cells.CLIMB) != 0 || me.onClimbable();
        if (wet) water(s, dy);
        else if (climb) { me.jump = dy > 0.1; if (dy < -0.1 && h < 0.8) shaft(s, cx, cz); }
        else if (dy > 0.55 && me.onGround() && h < 1.45 && (view.cell(f.getX(), f.getY(), f.getZ()) & Cells.HALF) == 0) me.jump = true;
        else if (dy > 0.55 && me.onGround() && me.horizontalCollision) me.jump = true;
        else if (me.sprint && hop > 0 && hopNow(s)) { me.jump = true; flying = true; }
        // bakis: yolun biraz ilerisine
        if (!me.isUsingItem() || true) {
            Step far = path.get(Math.min(path.size() - 1, idx + 4));
            double lx = far.x + 0.5, lz = far.z + 0.5;
            if (wet && me.isSwimming()) { if (swimming) me.swim(lx, lz); }
            else if (Math.abs(lx - me.getX()) + Math.abs(lz - me.getZ()) > 1.2) me.look(new Vec3(lx, far.y + 1.35 + 0.25 * Math.sin(me.tickCount * 0.05 + me.getId()), lz));
        }
        double d = h + Math.abs(dy) * 0.5;
        if (d < lastDist - 0.03) { lastDist = d; still = 0; } else if (++still > 45) { if (still > 46 || !me.onGround() && !wet) { still = 0; again(); } else { me.jump = true; } }
        if (h > 3.5 || dy > 2.5 || dy < -6 && me.onGround()) again();
    }

    /** Uzun duz yolda bir sure ziplayarak kosar: onundeki alti adim ayni dogrultuda, ayni yukseklikte ve ustu acik olmali. */
    private boolean hopNow(Step s) {
        if (hopWait > 0) { hopWait--; return false; }
        if (hopFor <= 0) { hopWait = 60 + me.getRandom().nextInt(200); if (me.getRandom().nextDouble() < hop) { hopFor = 40 + me.getRandom().nextInt(120); hopWait = 0; } return false; }
        hopFor--;
        if (!me.onGround() || me.getFoodData().getFoodLevel() < 12 || idx + 6 >= path.size()) return false;
        Step n = path.get(idx + 1); int dx = n.x - s.x, dz = n.z - s.z;
        for (int i = 0; i < 6; i++) {
            Step a = path.get(idx + i); if (i > 0 && (a.x - path.get(idx + i - 1).x != dx || a.z - path.get(idx + i - 1).z != dz)) return false;
            if (a.y != s.y || a.put != null || !a.dig.isEmpty() || (view.cell(a.x, a.y + 2, a.z) & Cells.PASS) == 0 || (view.cell(a.x, a.y - 1, a.z) & Cells.FLOOR) == 0) return false;
        }
        return Math.abs(Math.hypot(me.getDeltaMovement().x, me.getDeltaMovement().z)) > 0.1;
    }

    /** Merdiven boslugundan inis: delik bir blok, govde 0.6; tam ortalanmazsa kenara takilip inemez. */
    private void shaft(Step s, double cx, double cz) {
        BlockState l = Cells.at(me.level(), new BlockPos(s.x, s.y, s.z));
        if (l.getBlock() instanceof net.minecraft.world.level.block.LadderBlock) { Direction d = l.getValue(BlockStateProperties.HORIZONTAL_FACING); cx += d.getStepX() * 0.09; cz += d.getStepZ() * 0.09; }
        double e = Math.hypot(cx - me.getX(), cz - me.getZ());
        if (e < 0.05) me.goX = me.goZ = 0; else me.toward(cx, cz, Math.min(1, e * 2.5 + 0.12));
    }

    boolean idle() { return state != S.GO && state != S.SEARCH; }
    private boolean swimming;
    private boolean water(int i) { return i < path.size() && (view.cell(path.get(i).x, path.get(i).y, path.get(i).z) & Cells.WATER) != 0; }
    /** Suda ilerleme: sigda dipte yurur, derinde yuzer, kiyida ziplayip cikar. */
    private void water(Step s, double dy) {
        swimming = false;
        if (me.getAirSupply() < 120 || !water(idx) || dy > 1) { me.jump = true; return; } // kiyiya cik ya da nefes al
        boolean under = (view.cell(s.x, s.y + 2, s.z) & Cells.WATER) != 0, two = (view.cell(s.x, s.y + 1, s.z) & Cells.WATER) != 0, floor = (view.cell(s.x, s.y - 1, s.z) & Cells.FLOOR) != 0;
        if (under) { if (dy > 0.2) me.jump = true; else if (dy < -0.4) me.dive = true; return; }
        if (floor && !two) { if (dy > (me.horizontalCollision ? 0.01 : 0.3)) me.jump = true; return; } // su altindaki basamagin kenarina dayaninca da cikar
        int run = 0; while (run < 5 && water(idx + run)) run++;
        swimming = me.getFoodData().getFoodLevel() > 6 && (run >= 5 || me.isSwimming() && run >= 2) && (two || (view.cell(s.x, s.y - 1, s.z) & Cells.WATER) != 0);
        if (swimming) { Step far = path.get(Math.min(path.size() - 1, idx + 2)); me.swim(far.x + 0.5, far.z + 0.5); }
        else me.tread();
    }

    private boolean doorBlocks(BlockState s, double dx, double dz) {
        if (s.getBlock() instanceof FenceGateBlock) return true;
        if (!(s.getBlock() instanceof DoorBlock)) return false;
        return true;
    }

    private void next() { idx++; if ((idx & 7) == 0 && retries > 0) retries--; lastDist = 1e9; still = 0; }

    String debug() { return state + " " + idx + "/" + path.size() + " exp=" + expanded + " tekrar=" + retries + (partial ? " kismi" : ""); }
}
