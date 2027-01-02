package com.pisan.bots;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.inventory.ItemStack;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;

/** Botun gunluk hayati. Kod sirali okunur: git, kes, topla, uret, insa et. Her adim gercek oyuncu isidir; hicbir esya ya da blok yoktan gelmez. */
final class Life {

    private final Bot b;
    private final Persona who;
    private final Memory mem;
    private final Body me;
    private final Hands hands;
    private final Nav nav;
    final Craft craft;
    private final Random rnd = new Random();
    private final Realm realm;
    private final Shop shop;
    private final Map<String, Long> cool = new HashMap<>();
    private final Set<BlockPos> scaffold = new LinkedHashSet<>();
    private final Set<Long> badTrees = new HashSet<>();
    private Plans plan; private BlockPos origin;
    volatile boolean biting;

    Life(Bot b) {
        this.b = b; who = b.who; mem = b.mem; me = b.body; hands = b.hands; nav = b.nav; craft = new Craft(b);
        realm = b.plugin.realm; shop = b.plugin.shop;
        nav.mayDig = this::mayDig; nav.placed = p -> scaffold.add(p.immutable());
        nav.own = p -> plan != null && origin != null && inPlan(p); nav.built = this::built;
    }

    // ======================= dongu =======================
    void live() {
        enter();
        while (true) {
            b.cut = false; b.working = true;
            try { chores(); treat(); } catch (Bot.GiveUp g) { b.plugin.debug(b, "duzen: " + g.getMessage()); }
            b.working = false; still = false; if (b.stuck) unstick();
            String f = want = force; force = null; Job j = f == null ? pick() : forced(f);
            b.doing = j.name;
            long t = System.currentTimeMillis();
            b.cut = false; b.working = true;
            try { j.run.run(); if (System.currentTimeMillis() - t < 4000) cool.put(j.name, System.currentTimeMillis() + 60_000); }
            catch (Bot.GiveUp g) { if (!g.cut) cool.put(j.name, System.currentTimeMillis() + 90_000 + rnd.nextInt(120_000)); b.plugin.debug(b, j.name + " birakildi: " + g.getMessage()); }
            b.working = false; plan = null; hands.wide = null; wood = null; b.main(() -> { nav.stop(); me.stopUsingItem(); });
            still = false;
            if (b.stuck) { cool.put(j.name, System.currentTimeMillis() + 120_000); unstick(); }
            b.sleep(10 + rnd.nextInt(50));
        }
    }

    // ======================= takilinca kurtulma =======================
    /** Bilerek yerinde duruyor (firin, balik, dinlenme...): takilma sayilmaz. */
    volatile boolean still;
    private final Deque<Long> jams = new ArrayDeque<>();
    /** Once kazip/ziplayip kendisi cikar; yine takilirsa oyuncu gibi /home, /rtp ya da bir arkadasina /tpa ile kurtulur. */
    private void unstick() {
        b.stuck = false; b.cut = false; long now = System.currentTimeMillis(); jams.addLast(now);
        while (jams.peekFirst() < now - 600_000) jams.pollFirst();
        try {
            BlockPos a = b.at(); b.main(() -> { nav.stop(); me.stopUsingItem(); b.player().closeInventory(); });
            if (jams.size() == 1 && go(Nav.away(a, 8), true, true, 25)) return;
            b.plugin.debug(b, "kurtuluyor (" + jams.size() + ")");
            if (jams.size() < 4 && mem.home && dist(mem.hx, mem.hz) > 3 && goHome()) return;
            if (jams.size() < 4 && camp()) return;
            if (rtp(true)) { jams.clear(); return; }
            for (Bot o : b.plugin.bots()) if (o != b && o.settled() && o.foe == null) {
                double x = me.getX(), z = me.getZ(); cmd("tpa " + o.name());
                for (int i = 0; i < 24; i++) { b.sleep(10); if (dist(x, z) > 12) { jams.clear(); return; } }
                break;
            }
            surfaceUp();
        } catch (Bot.GiveUp g) { b.plugin.debug(b, "kurtulamadi: " + g.getMessage()); }
    }
    /** Evi olmayan, madene inmeden once oldugu yeri "kamp" diye kaydeder; cukurda kalirsa buraya doner. */
    private BlockPos camp;
    private void setCamp() { if (mem.home || !smp() || nav.view.ground(b.at().getX(), b.at().getZ()) > b.at().getY() + 3 || me.isInWater()) return; cmd("sethome kamp"); BlockPos p = b.at(); b.main(() -> mem.stats.put("kamp", 1L)); camp = p; }
    /** Isi bitince siler: kayitli ev o bolgede krallik kurulmasini engeller. */
    private void dropCamp() { camp = null; if (mem.stat("kamp") > 0) { cmd("delhome kamp"); b.main(() -> mem.stats.remove("kamp")); } }
    private boolean camp() {
        BlockPos c = camp; if (mem.home || c == null || !smp() || b.at().closerThan(c, 6)) return false;
        for (int i = 0; i < 2; i++) {
            b.main(nav::stop); cmd("home kamp");
            for (int t = 0; t < 14; t++) { b.sleep(10); if (b.at().closerThan(c, 5)) { b.sleep(10); return true; } }
            b.sleep(60 + rnd.nextInt(60));
        }
        return false;
    }

    record Job(String name, double w, Runnable run) { }
    private String focus = ""; private long focusEnd;

    private Job pick() {
        long now = System.currentTimeMillis();
        Realm.K k = kingdom(); Realm.W war = realm.war(k);
        if (war != null) return new Job("savas", 1, () -> war(k, war));
        if (mem.home && rnd.nextInt(3) == 0) { // evim baska kralligin sinirinda kaldiysa orada artik blok koyamam: tasinirim
            Realm.K o = realm.owner(realm.province(new Location(Bukkit.getWorld("pisan_smp"), mem.hx, mem.hy, mem.hz)));
            if (o != null && !o.members().contains(who.id)) return new Job("tasinma", 1, () -> { cmd("delhome ev"); b.main(() -> { mem.home = false; mem.works.clear(); mem.save(); }); b.sleep(40); });
        }
        boolean bare = night() && !armoured(); // gece zirhsiz: disarida gezilmez
        if (!smp()) return new Job("giris", 1, this::lobbyWait);
        if (mem.home && dist(mem.hx, mem.hz) > 350 && !cooling("don")) return new Job("don", 1, this::goHome);
        if (deadAt > now - 240_000 && (!bare || who.brave || dist(deadX, deadZ) < 25) && smp() && (dist(deadX, deadZ) < 500 || mem.home && Math.hypot(mem.hx - deadX, mem.hz - deadZ) < 400) && b.player().getWorld().getName().equals("pisan_smp")) return new Job("esya", 1, this::recover);
        if (bare && smp() && hands.count(m -> m.name().endsWith("_PICKAXE")) == 0) return new Job("dinlen", 1, this::rest); // sabahi spawnda ya da evde bekler
        if (tier("PICKAXE") == 0 || tier("AXE") == 0) return new Job("alet", 1, this::tools);
        if (me.getFoodData().getFoodLevel() < 12 && foodStock() < 3) return new Job("yemek", 1, this::getFood);
        if (bare && !mem.home) return new Job("maden", 1, this::mineTrip);
        if (!mem.home) return new Job("yurt", 1, this::settle);
        List<Job> l = new ArrayList<>();
        Map<String, Double> q = new HashMap<>();
        for (Realm.Quest x : realm.quests(who.id)) q.merge(x.kind(), x.weekly() ? 0.4 : 1.6, Double::sum); // gorevi olan ise daha istekli
        boolean night = night();
        int iron = hands.count(Material.IRON_INGOT) + hands.count(Material.RAW_IRON);
        add(l, "maden", (2.2 * who.like("maden") + q.getOrDefault("KAZ", 0.0) + q.getOrDefault("CEVHER", 0.0) + (geared() ? 0 : 3) + (hands.rented() ? 6 : 0)) * (night ? 1.5 : 1), this::mineTrip);
        add(l, "odun", (0.8 * who.like("odun") + q.getOrDefault("ODUN", 0.0) + (logs() < 16 ? 0.8 : 0)) * (night ? 0.4 : 1), () -> chopSome(24 + rnd.nextInt(40)));
        add(l, "insaat", (work("ev") == null ? 9 : 2.4 * who.like("insaat")) * (night ? 0.6 : 1), this::buildJob);
        add(l, "tarla", (0.9 * who.like("ciftlik") + q.getOrDefault("HASAT", 0.0)) * (work("ciftlik") == null ? 0 : 1), this::farmWork);
        add(l, "balik", 0.5 * who.like("balik") + q.getOrDefault("BALIK", 0.0), this::fish);
        add(l, "av", (night ? 1.3 : 0.4) * who.like("av") + q.getOrDefault("OLDUR", 0.0) * (night ? 1.5 : 0.3), this::hunt);
        add(l, "gezi", 0.5 * who.like("gezi") * (night ? 0.3 : 1), this::explore);
        add(l, "ziyaret", 0.7 * who.like("sohbet"), this::visit);
        add(l, "krallik", 1.4 * (who.king() || k != null && k.leads(who.id) ? 2 : k != null ? 0.7 : 0), this::politics);
        int full = 36 - hands.free();
        if (mem.home && dist(mem.hx, mem.hz) < 350) add(l, "depo", full > 20 ? 1.6 : full > 12 ? 0.5 : 0, this::depot);
        add(l, "misafir", guest() == null ? 0 : 0.9 * who.like("sohbet"), this::drop);
        add(l, "afk", since("afkzamani", 50 * 60_000L) && System.currentTimeMillis() - b.joined > 20 * 60_000L ? 0.35 : 0, this::away);
        add(l, "dinlen", 0.35 * who.like("sohbet") + (night ? 0.5 : 0), this::rest);
        if (night && !cooling("uyku")) add(l, "uyku", 0.7, this::sleepNight);
        if (bare) l.removeIf(j -> Set.of("odun", "tarla", "balik", "av", "gezi", "ziyaret", "misafir").contains(j.name) || j.name.equals("insaat") && rnd.nextInt(4) > 0);
        l.removeIf(j -> cooling(j.name) || j.w <= 0);
        if (l.isEmpty()) return new Job("dinlen", 1, this::rest);
        if (now < focusEnd) { List<Job> f = new ArrayList<>(); for (Job j : l) f.add(j.name.equals(focus) ? new Job(j.name, j.w * 4, j.run) : j); l = f; } // bir ise takilinca bir sure onu surdurur
        double sum = 0; for (Job j : l) sum += j.w;
        double r = rnd.nextDouble() * sum;
        Job c = l.get(l.size() - 1); for (Job j : l) if ((r -= j.w) <= 0) { c = j; break; }
        if (now >= focusEnd && Set.of("maden", "odun", "insaat", "tarla", "balik", "av").contains(c.name)) { focus = c.name; focusEnd = now + (12 + rnd.nextInt(25)) * 60_000L; }
        return c;
    }
    private Job forced(String f) {
        return new Job(f, 1, switch (f) { case "maden" -> this::mineTrip; case "odun" -> () -> chopSome(24); case "tarla" -> this::farmWork; case "balik" -> this::fish; case "av" -> this::hunt; case "gezi", "uzak" -> this::explore; case "kazma" -> this::mineTrip; case "aksesuar" -> this::treat; case "pazar" -> this::market; case "depo" -> this::depot; case "misafir" -> this::drop; case "afk" -> this::away; case "alim" -> this::bargain; case "zengin" -> this::chores; case "kasa" -> this::crates; case "ziyaret" -> this::visit; case "krallik", "savasac" -> this::politics; case "dinlen" -> this::rest; case "don" -> this::goHome; case "uyku" -> this::sleepNight; default -> this::buildJob; });
    }
    private void add(List<Job> l, String n, double w, Runnable r) { l.add(new Job(n, w, r)); }
    private boolean cooling(String n) { return cool.getOrDefault(n, 0L) > System.currentTimeMillis(); }
    /** Yonetici komutu: siradaki is bu olsun. */
    volatile String force; private String want;

    // ======================= temel hareketler =======================
    private boolean smp() { return b.player().getWorld().getName().equals("pisan_smp"); }
    boolean night() { Location sp = b.plugin.spawn; long t = (sp == null ? b.player().getWorld() : sp.getWorld()).getTime(); return t > 12800 && t < 23200; }
    private double dist(double x, double z) { return Math.hypot(me.getX() - x, me.getZ() - z); }
    void cmd(String c) { b.main(() -> b.player().performCommand(c)); }
    private static Bot.GiveUp give(String m) { return new Bot.GiveUp(m); }
    private Realm.K kingdom() { return realm.of(who.id); }
    /** Yalniz yuklu parcadan okur: bu is parcaciginda parca yuklemek sunucuyla kilitlenmek olur. */
    private BlockState at(BlockPos p) { BlockState s = nav.view.state(p); return s == null ? Blocks.VOID_AIR.defaultBlockState() : s; }
    Location loc() { return b.player().getLocation(); }

    private void enter() {
        b.doing = "giris";
        b.sleep(50 + rnd.nextInt(60));
        for (int i = 0; i < 6 && !smp(); i++) {
            b.main(() -> b.player().closeInventory());
            b.sleep(10 + rnd.nextInt(20));
            cmd("smp");
            for (int t = 0; t < 12 && !smp(); t++) b.sleep(10);
        }
        if (!smp()) throw give("smp'ye girilemedi");
        b.plugin.talk.arrived(b);
        b.sleep(20 + rnd.nextInt(40));
        cmd("odul");
        b.main(() -> b.player().closeInventory());
        b.sleep(20 + rnd.nextInt(40));
        if (rnd.nextInt(3) == 0) { cmd("gorevler"); b.sleep(40 + rnd.nextInt(60)); b.main(() -> b.player().closeInventory()); }
    }

    /** Hedefe yurur. Olmazsa false. */
    boolean go(Nav.Goal g, boolean dig, boolean put, int secs) {
        BlockPos p = b.at();
        if (g.at(p.getX(), p.getY(), p.getZ())) return true;
        if (dig && plan != null && origin != null) { // once ordugu duvara dokunmadan; cikisi kalmadiysa bir iki yerden delip sonra kapatir
            if (walk(g, true, put, secs, true)) return true;
            if (!inPlan(b.at()) || ++breach > 6) return false;
        }
        return walk(g, dig, put, secs, false);
    }
    private int breach;
    private boolean walk(Nav.Goal g, boolean dig, boolean put, int secs, boolean strict) {
        int[] t = {secs * 20};
        b.main(() -> { nav.whole = whole; nav.strict = strict; nav.go(g, dig, put); });
        boolean ok = b.until(() -> {
            Nav.S s = nav.tick();
            if (s == Nav.S.DONE) return true;
            if (s == Nav.S.FAIL || s == Nav.S.IDLE || --t[0] <= 0) return false;
            return null;
        });
        if (!ok) b.main(nav::stop);
        return ok;
    }
    private boolean whole;
    private boolean near(BlockPos p, double r) { return go(Nav.near(p, r), true, true, 60); }

    /** Uzun yol: yuklu alanin icinde, yuzeyde ara hedefler secerek yurur. */
    boolean travel(int x, int z, double r, int secs) {
        long end = System.currentTimeMillis() + secs * 1000L;
        double bestD = 1e9; int bad = 0; double turn = 0;
        while (dist(x, z) > r) {
            if (System.currentTimeMillis() > end || bad > 7) return false;
            if (!surfaceUp()) bad++;
            if (night() && !armoured() && dist(x, z) > 60 && !"savas".equals(b.doing)) return false;
            double d = dist(x, z), dir = Math.atan2(z - me.getZ(), x - me.getX());
            BlockPos best = null; double bs = -1e9;
            if (d < 38) { int y = nav.view.ground(x, z); if (y != Integer.MIN_VALUE && bad < 2) best = new BlockPos(x, y, z); }
            if (best == null) for (int i = 0; i < 22; i++) {
                double a = dir + turn + (rnd.nextDouble() - 0.5) * (bad > 2 ? 3.6 : 1.7), len = 18 + rnd.nextInt(24);
                int px = (int) (me.getX() + Math.cos(a) * len), pz = (int) (me.getZ() + Math.sin(a) * len), y = nav.view.ground(px, pz);
                if (y == Integer.MIN_VALUE) continue;
                int c = nav.view.cell(px, y - 1, pz);
                if ((c & Cells.LAVA) != 0) continue;
                double s = d - Math.hypot(px - x, pz - z) - Math.abs(y - me.getY()) * 0.7 - ((c & Cells.WATER) != 0 ? 14 : 0) + rnd.nextDouble() * 3;
                if (s > bs) { bs = s; best = new BlockPos(px, y, pz); }
            }
            if (best == null) { bad++; b.sleep(30); continue; }
            if ((nav.view.cell(best.below()) & Cells.WATER) != 0) best = best.below();
            whole = bad < 4; boolean ok = go(Nav.near(best, 3.5), bad > 1, bad > 2, 30); whole = false;
            double nd = dist(x, z);
            if (nd < bestD - 6) { bestD = nd; bad = 0; turn = 0; } else { bad++; turn = (rnd.nextDouble() - 0.5) * 2.4 * Math.min(3, bad); }
            if (!ok) b.sleep(5);
            if (rnd.nextInt(25) == 0) lookAround(20 + rnd.nextInt(40));
        }
        return true;
    }

    /** Magaradaysa once yuzeye cikar. */
    private boolean surfaceUp() {
        BlockPos p = b.at(); int g = nav.view.ground(p.getX(), p.getZ());
        if (g == Integer.MIN_VALUE || g < p.getY() + 5) return true;
        for (int r = 0; r < 3; r++) { int[] d = dir(); BlockPos t = new BlockPos(p.getX() + d[0] * r * 8, 0, p.getZ() + d[1] * r * 8); int y = nav.view.ground(t.getX(), t.getZ()); if (y == Integer.MIN_VALUE || (nav.view.cell(t.getX(), y - 1, t.getZ()) & Cells.WATER) != 0) continue; if (go(Nav.near(t.atY(y), 3), true, true, 90)) return true; }
        return false;
    }
    /** Dort parcasi da (kirilmak uzere olmayan) uzerinde mi. */
    private boolean suited() { for (int i = 36; i < 40; i++) { ItemStack c = b.player().getInventory().getItem(i); if (c == null || c.getType().isAir() || worn(c)) return false; } return true; }
    /** Kirilmak uzere: omrunun yuzde sekizi kalmis. */
    private static boolean worn(ItemStack i) { int max = i == null ? 0 : i.getType().getMaxDurability(); return max > 0 && i.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable d && !d.isUnbreakable() && !d.hasMaxDamage() && d.getDamage() > max * 0.92; }
    boolean armoured() { ItemStack c = b.player().getInventory().getChestplate(); return c != null && !c.getType().isAir(); }

    void lookAround(int ticks) {
        for (int i = 0; i < ticks; i += 18) { float y = me.getYRot() + rnd.nextInt(140) - 70, p = rnd.nextInt(40) - 15; b.main(() -> me.look(y, p)); b.sleep(12 + rnd.nextInt(12)); }
    }

    private boolean goHome() {
        if (!mem.home) return false;
        if (dist(mem.hx, mem.hz) < 40 && Math.abs(me.getY() - mem.hy) < 25 && go(Nav.near(new BlockPos(mem.hx, mem.hy, mem.hz), 3), true, true, 60)) return true; // yurunemiyorsa /home
        for (int i = 0; i < 3; i++) {
            b.main(nav::stop);
            if (me.isInWater()) go(Nav.away(b.at(), 4), false, false, 5);
            noHome = false; cmd("home ev");
            for (int t = 0; t < 14; t++) { b.sleep(10); if (dist(mem.hx, mem.hz) < 6 && Math.abs(me.getY() - mem.hy) < 4) { homeOk = true; b.sleep(10); return true; } if (noHome) break; }
            if (noHome) break;
            b.sleep(60 + rnd.nextInt(80));
        }
        if (dist(mem.hx, mem.hz) > 900 && !noHome) return false; // o kadar yol yurunmez, birazdan yine /home dener
        if (night() && !armoured()) { rest0(); return false; } // gece zirhsiz uzun yola cikilmaz
        if (!travel(mem.hx, mem.hz, 5, 400)) return false;
        if (noHome) { noHome = false; cmd("sethome ev"); homeOk = true; }
        return true;
    }

    /** Kazabilir miyim: baskasinin topragi, yapilarimiz ve gercek oyuncularin insaat cevresi haric. */
    private boolean mayDig(BlockPos p) {
        if (plan != null && origin != null && inPlan(p)) return true;
        if (scaffold.contains(p)) return true;
        if (b.plugin.worksAt(p.getX(), p.getY(), p.getZ()) != null) return false;
        int pr = realm.province(new Location(b.player().getWorld(), p.getX(), p.getY(), p.getZ())); if (realm.boss(pr)) return false;
        Realm.K o = realm.owner(pr);
        return o == null || o.members().contains(who.id);
    }
    private boolean inPlan(BlockPos p) { return p.getX() >= origin.getX() - 1 && p.getZ() >= origin.getZ() - 1 && p.getX() <= origin.getX() + plan.w && p.getZ() <= origin.getZ() + plan.d && p.getY() >= origin.getY() - 4 && p.getY() <= origin.getY() + plan.h + 1; }

    /** Su an yaptigim yapinin yerine oturmus bir parcasi mi (agac ya da iskele sanilip sokulmesin). */
    private boolean built(BlockPos p) {
        if (plan == null || origin == null || !inPlan(p)) return false;
        Plans.Cell c = needAt.get(p); return c != null && c.m != Material.AIR && c.m != Material.STRUCTURE_VOID && !at(p).canBeReplaced() && done(c);
    }

    String digInfo(BlockPos p) {
        Plans pl = plan; if (pl == null || origin == null) return "plan-yok";
        Plans.Cell o = pl.first(p.getX() - origin.getX(), p.getY() - origin.getY(), p.getZ() - origin.getZ()), n = null; for (Plans.Cell c : need) if (o != null && c.x == o.x && c.y == o.y && c.z == o.z) n = c;
        return "ilk=" + (o == null ? null : o.m) + " simdi=" + (n == null ? null : n.m) + (n != null && done(n) ? " YANLIS-YIKIM" : "") + (scaffold.contains(p) ? " iskele" : "");
    }

    /** Blogu kirar (yaklasir, dogru aleti alir, dusenler toplanir). */
    boolean mine(BlockPos p) {
        BlockState s = at(p);
        if (s.isAir()) return true;
        if (!hands.reach(p) || !sees(p)) if (!go(Nav.reach(p), true, true, 25)) { hands.err = "yol yok " + nav.debug(); return false; }
        int[] t = {500};
        boolean ok = b.until(() -> { Hands.R r = hands.dig(p); return r == Hands.R.DONE ? Boolean.TRUE : r == Hands.R.FAIL || --t[0] < 0 ? Boolean.FALSE : null; });
        if (!ok) { b.main(hands::stop); if (t[0] < 0) hands.err = "sure"; }
        return ok;
    }
    private boolean sees(BlockPos p) {
        if (me.distanceToSqr(Vec3.atCenterOf(p)) < 5) return true;
        var h = b.until(() -> me.level().clip(new net.minecraft.world.level.ClipContext(me.getEyePosition(), Vec3.atCenterOf(p), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, me)));
        return h.getType() == net.minecraft.world.phys.HitResult.Type.MISS || h.getBlockPos().equals(p);
    }

    /** Yerdeki esyalari toplar. */
    void collect(double r, int secs) {
        long end = System.currentTimeMillis() + secs * 1000L; Set<Integer> skip = new HashSet<>();
        while (System.currentTimeMillis() < end && hands.free() > 0) {
            ItemEntity it = b.until(() -> {
                ItemEntity best = null; double bd = 1e9;
                for (ItemEntity e : me.level().getEntitiesOfClass(ItemEntity.class, me.getBoundingBox().inflate(r, 5, r))) {
                    if (skip.contains(e.getId()) || e.getAge() < 3) continue;
                    double d = e.distanceToSqr(me); if (d < bd) { bd = d; best = e; }
                }
                return Optional.ofNullable(best);
            }).orElse(null);
            if (it == null) return;
            skip.add(it.getId());
            BlockPos p = it.blockPosition();
            if (!go(Nav.near(p, 1.1), true, false, 8)) continue;
            b.sleep(4);
        }
    }

    // ======================= agac =======================
    private static boolean log(Material m) { return Tag.LOGS.isTagged(m) && !m.name().startsWith("STRIPPED"); }

    /** Insaat surerken yalniz o yapinin agaci (OAK, SPRUCE...) sayilir ve kesilir. */
    private String wood;
    private int logs() { return hands.count(m -> log(m) && (wood == null || m.name().startsWith(wood + "_"))); }

    private BlockPos findTree(int r) {
        BlockPos at = b.at(), best = null; double bd = 1e9;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) {
            int x = at.getX() + dx, z = at.getZ() + dz;
            BlockState t = nav.view.state(x, 64, z); if (t == null) continue;
            var ch = me.level().getChunkIfLoaded(x >> 4, z >> 4); if (ch == null) continue;
            int y = ch.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x & 15, z & 15);
            BlockState lg = nav.view.state(x, y, z); if (!Cells.log(lg)) continue;
            if (wood != null && !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(lg.getBlock()).getPath().startsWith(wood.toLowerCase(Locale.ROOT) + "_")) continue;
            while (Cells.log(nav.view.state(x, y - 1, z))) y--;
            double d = dx * dx + dz * dz + (y - at.getY()) * (y - at.getY()) * 3.0;
            if (d < bd && !badTrees.contains(BlockPos.asLong(x, 0, z)) && mayDig(new BlockPos(x, y, z)) && !built(new BlockPos(x, y, z)) && b.plugin.claimTree(b, x, z)) { bd = d; best = new BlockPos(x, y, z); }
        }
        return best;
    }

    /** En az n odun olana kadar agac keser. */
    void chopSome(int n) {
        int miss = 0;
        while (logs() < n) {
            if (hands.free() < 2) return;
            BlockPos t = findTree(miss == 0 ? 24 : 44);
            if (t == null) {
                if (++miss > 6) throw give("agac yok");
                if (miss == 4 && !mem.home && rtp(true)) { b.sleep(40); continue; } // evsizse agacsiz yerde kalmaz
                double a = rnd.nextDouble() * 6.28; travel((int) (me.getX() + Math.cos(a) * 60), (int) (me.getZ() + Math.sin(a) * 60), 8, 40);
                continue;
            }
            chop(t);
        }
        mem.add("odun", n);
    }

    private void chop(BlockPos base) {
        badTrees.add(BlockPos.asLong(base.getX(), 0, base.getZ()));
        List<BlockPos> logs = new ArrayList<>(); Deque<BlockPos> q = new ArrayDeque<>(List.of(base)); Set<BlockPos> seen = new HashSet<>(q);
        while (!q.isEmpty() && logs.size() < 48) {
            BlockPos p = q.poll(); logs.add(p);
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                BlockPos n = p.offset(dx, dy, dz);
                if (Math.abs(n.getX() - base.getX()) > 5 || Math.abs(n.getZ() - base.getZ()) > 5 || !seen.add(n)) continue;
                BlockState s = nav.view.state(n); if (s != null && Cells.log(s) && !built(n) && (plan != null && inPlan(n) || b.plugin.worksAt(n.getX(), n.getY(), n.getZ()) == null)) q.add(n);
            }
        }
        logs.sort(Comparator.comparingInt(p -> p.getY()));
        BlockState type = at(base);
        int fail = 0;
        for (BlockPos p : logs) { if (hands.free() < 1) break; if (!mine(p) && ++fail > 3) break; }
        collect(7, 10);
        clearScaffold();
        if (rnd.nextInt(3) > 0) { // yerine fidan
            String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(type.getBlock()).getPath().replace("_log", "_sapling");
            Material s = Material.matchMaterial(n);
            int slot = s == null ? -1 : hands.find(i -> i.getType() == s);
            if (slot >= 0 && at(base).canBeReplaced() && at(base.below()).is(BlockTags.DIRT) && go(Nav.reach(base), true, false, 10)) place(base, s, Direction.UP, false, Float.NaN);
        }
    }

    private void clearScaffold() {
        if (scaffold.isEmpty()) return;
        List<BlockPos> l = new ArrayList<>(scaffold); l.sort(Comparator.comparingInt(p -> -p.getY()));
        for (BlockPos p : l) { BlockState s = at(p); if (!s.isAir() && !built(p) && Nav.junk(org.bukkit.craftbukkit.block.CraftBlockType.minecraftToBukkit(s.getBlock())) && dist(p.getX(), p.getZ()) < 24) mine(p); scaffold.remove(p); }
        scaffold.clear();
    }

    // ======================= koyma ve tezgah =======================
    /** Elindeki malzemeden bir blok koyar; menzilde olmali. */
    boolean place(BlockPos p, Material m, Direction face, boolean top, float yaw) {
        int[] t = {30};
        return b.until(() -> {
            int s = hands.find(i -> i.getType() == m && Craft.plain(i));
            if (s < 0 || --t[0] < 0) return false;
            if (!hands.placeReady()) return null;
            return hands.place(p, s, face, top, Float.isNaN(yaw) ? null : yaw) ? Boolean.TRUE : null;
        });
    }

    private BlockPos find(net.minecraft.world.level.block.Block bl, int r) {
        BlockPos a = b.at(), best = null; double bd = 1e9;
        for (BlockPos p : BlockPos.betweenClosed(a.offset(-r, -3, -r), a.offset(r, 4, r))) { BlockState s = nav.view.state(p); if (s != null && s.is(bl)) { double d = p.distSqr(a); if (d < bd) { bd = d; best = p.immutable(); } } }
        return best;
    }

    /** Yanimda tezgah olsun: varsa git, yoksa koy. */
    boolean table() { return station(Blocks.CRAFTING_TABLE, Material.CRAFTING_TABLE) != null; }
    private BlockPos station(net.minecraft.world.level.block.Block bl, Material m) {
        BlockPos p = find(bl, 5);
        if (p != null && (hands.reach(p) || go(Nav.reach(p), true, false, 15))) return p;
        if (hands.count(m) == 0 && !craft.make(m, 1)) return null;
        for (int tries = 0; tries < 3; tries++) {
            BlockPos a = b.at(); List<BlockPos> c = new ArrayList<>();
            for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 1; dy >= -1; dy--) { BlockPos x = a.offset(dx, dy, dz); if (Math.abs(dx) + Math.abs(dz) < 1) continue; if (at(x).canBeReplaced() && at(x).getFluidState().isEmpty() && (nav.view.cell(x.below()) & Cells.FLOOR) != 0 && !(plan != null && inPlan(x))) c.add(x); }
            Collections.shuffle(c, rnd);
            for (BlockPos x : c.subList(0, Math.min(4, c.size()))) if (place(x, m, Direction.UP, false, Float.NaN)) { temp.add(x); return x; }
            // dar tunel: yandan yer ac
            BlockPos s = a.relative(Direction.Plane.HORIZONTAL.getRandomDirection(me.getRandom())); if (mayDig(s) && mine(s) && (nav.view.cell(s.below()) & Cells.FLOOR) != 0 && place(s, m, Direction.UP, false, Float.NaN)) { temp.add(s); return s; }
            go(Nav.away(a, 5), true, true, 10);
        }
        return null;
    }
    private final List<BlockPos> temp = new ArrayList<>();
    /** Yolda koydugum tezgah/firini geri al. */
    private void pickUp() {
        for (BlockPos p : new ArrayList<>(temp)) { BlockState s = at(p); if ((s.is(Blocks.CRAFTING_TABLE) || s.is(Blocks.FURNACE)) && dist(p.getX(), p.getZ()) < 12) { mineOwn(p); collect(4, 4); } }
        temp.clear();
    }
    private boolean mineOwn(BlockPos p) {
        if (!hands.reach(p) && !go(Nav.reach(p), true, false, 12)) return false;
        int[] t = {200};
        return b.until(() -> { Hands.R r = hands.dig(p); return r == Hands.R.DONE ? Boolean.TRUE : r == Hands.R.FAIL || --t[0] < 0 ? Boolean.FALSE : null; });
    }

    // ======================= alet ve zirh =======================
    private static final String[] TIER = {"DIAMOND", "IRON", "STONE", "WOODEN"};
    /** Ise yarar en iyi aletin derecesi (kirilmak uzere diye kullanilmayan alet sayilmaz, yoksa eliyle tas kazar). */
    private int tier(String tool) { for (int i = 0; i < 4; i++) if (usable(Material.valueOf(TIER[i] + "_" + tool)) || i == 0 && usable(Material.valueOf("NETHERITE_" + tool))) return 4 - i; return 0; }
    private boolean usable(Material m) { return hands.find(i -> i.getType() == m && !Hands.worn(org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(i))) >= 0; }
    private boolean geared() { return tier("PICKAXE") >= 3 && armoured(); }

    /** Dukkana ne zaman bakar: her gidiste birkac parca alir, sonra isine doner. Olunce hemen kosup takim dizmez. */
    private long nextShop;
    /** Parasi varsa eksik aletini ve zirhini herkes gibi dukkandan, agir agir tamamlar; o arada elindekiyle ya da yaptigiyla idare eder. */
    private void outfit() {
        long now = System.currentTimeMillis(); if (realm.coins(who.id) < 700 || now < nextShop) return;
        List<Runnable> want = new ArrayList<>();
        for (String t : List.of("PICKAXE", "SWORD")) if (tier(t) < 3) want.add(() -> { if (!(afford(Material.valueOf("DIAMOND_" + t)) && buy(Material.valueOf("DIAMOND_" + t), 1))) buy(Material.valueOf("IRON_" + t), 1); });
        for (String part : List.of("CHESTPLATE", "HELMET", "LEGGINGS", "BOOTS")) {
            ItemStack cur = b.player().getInventory().getItem(slotOf(part)); if (cur != null && !cur.getType().isAir() && !worn(cur)) continue;
            Material d = Material.valueOf("DIAMOND_" + part), m = spare(d) || afford(d) ? d : Material.valueOf("IRON_" + part); want.add(() -> { if (spare(m) || buy(m, 1)) put(m, part); });
        }
        if (b.player().getInventory().getItemInOffHand().getType().isAir()) want.add(() -> { if (hands.count(Material.SHIELD) > 0 || buy(Material.SHIELD, 1)) b.main(() -> { var v = b.player().getInventory(); int s = hands.find(i -> i.getType() == Material.SHIELD); if (s >= 0) { v.setItemInOffHand(v.getItem(s)); v.setItem(s, null); } }); });
        if (tier("AXE") < 3) want.add(() -> { if (!(afford(Material.DIAMOND_AXE) && buy(Material.DIAMOND_AXE, 1))) buy(Material.IRON_AXE, 1); });
        if (tier("SHOVEL") < 2) want.add(() -> buy(Material.STONE_SHOVEL, 1));
        if (foodStock() < 4) want.add(() -> buy(Material.COOKED_BEEF, 8));
        if (hands.count(Material.TORCH) < 8) want.add(() -> buy(Material.TORCH, 16));
        if (want.isEmpty()) return;
        int n = (suited() ? 1 : 2) + rnd.nextInt(3); for (Runnable r : want.subList(0, Math.min(n, want.size()))) { r.run(); b.sleep(10 + rnd.nextInt(30)); }
        nextShop = System.currentTimeMillis() + 60_000 + rnd.nextInt(130_000);
    }
    private static int slotOf(String part) { return 36 + List.of("BOOTS", "LEGGINGS", "CHESTPLATE", "HELMET").indexOf(part); }
    private boolean spare(Material m) { return hands.find(x -> x.getType() == m && !worn(x)) >= 0; }
    private void put(Material m, String part) {
        b.sleep(8); var inv = b.player().getInventory();
        b.main(() -> { int s = hands.find(x -> x.getType() == m && !worn(x)); if (s < 0) return; ItemStack old = inv.getItem(slotOf(part)); inv.setItem(slotOf(part), inv.getItem(s)); inv.setItem(s, old); b.player().getWorld().playSound(b.player().getLocation(), org.bukkit.Sound.ITEM_ARMOR_EQUIP_IRON, 1f, 1f); });
    }
    /** Kesesine gore ucuz mu: paranin sekizde birinden azsa luks sayilmaz. */
    private boolean afford(Material m) { double p = shop.price(m); return p > 0 && p < (realm.coins(who.id) - 1500) * 0.125; }
    private long nextBetter;
    /** Parasi cok olan demirle yetinmez: aletini, silahini, zirhini birer ikiser elmasa cevirir, altin elma tasir. */
    private void better() {
        long now = System.currentTimeMillis(); boolean f = force("zengin"); if (!smp() || b.foe != null || hands.free() < 2 || !f && now < nextBetter) return;
        nextBetter = now + 5 * 60_000L + rnd.nextInt(10 * 60_000);
        List<Runnable> l = new ArrayList<>();
        for (String t : List.of("SWORD", "PICKAXE", "AXE")) { Material m = Material.valueOf("DIAMOND_" + t); if (tier(t) < 4 && afford(m)) l.add(() -> { if (buy(m, 1)) mem.event("elmasset", Talk.item(1, m)); }); }
        for (String part : List.of("CHESTPLATE", "LEGGINGS", "HELMET", "BOOTS")) {
            Material m = Material.valueOf("DIAMOND_" + part); ItemStack cur = b.player().getInventory().getItem(slotOf(part));
            if (rank(cur) < rank(new ItemStack(m)) && afford(m)) l.add(() -> { if (buy(m, 1)) { put(m, part); mem.event("elmasset", Talk.item(1, m)); } });
        }
        if (hands.count(Material.GOLDEN_APPLE) < 2 && afford(Material.GOLDEN_APPLE)) l.add(() -> buy(Material.GOLDEN_APPLE, 2));
        if (!f) Collections.shuffle(l, rnd);
        int n = f ? l.size() : 1 + rnd.nextInt(2); for (Runnable x : l.subList(0, Math.min(n, l.size()))) { x.run(); b.sleep(10 + rnd.nextInt(30)); }
        if (!l.isEmpty()) b.plugin.debug(b, "guclendi: " + Math.min(n, l.size()) + " parca, coin " + (long) realm.coins(who.id));
    }
    /** /pisan: cok zengin olan Pisan setini ya da kilicini bir saatligine alir; savasta daha kolay kiyar. */
    private void luxury(boolean war) {
        double coins = realm.coins(who.id), set = realm.core.getConfig().getDouble("pisan-set.prices.set", 30000), sword = realm.core.getConfig().getDouble("pisan-set.prices.kilic", 10000), k = war ? 1.3 : 4; boolean f = force("zengin");
        if (!smp() || b.foe != null || hands.free() < 5 || coins < sword * k || who.king() && kingdom() == null || !war && !f && (!since("pisanzamani", 6 * 3_600_000L) || rnd.nextInt(4) > 0) || !since("pisanzamani", 50 * 60_000L) || b.until - System.currentTimeMillis() < 30 * 60_000L) return;
        boolean full = coins >= set * k; cmd("pisan"); b.sleep(30 + rnd.nextInt(60));
        if (!click(i -> label(i).equals(full ? "Tüm Zırh Seti" : "Pisan Kılıç"))) { close(); return; }
        b.sleep(10); close(); if (realm.coins(who.id) > coins - 1000) return;
        mark("pisanzamani"); mem.event("elmasset", full ? "Pisan seti" : "Pisan kılıç"); dress(); b.plugin.debug(b, "pisan aldi: " + (full ? "set" : "kilic"));
    }
    private static boolean timed(ItemStack it) { return lore(it).contains("Bitiş: "); }

    private volatile String win;
    /** /kasa: biriken anahtarlariyla kasa acar, cikani kusanir. */
    private void crates() {
        boolean f = force("kasa"); int keys = b.until(() -> { int n = 0; for (ItemStack i : b.player().getInventory().getStorageContents()) if (i != null && realm.core.crates().keyId(i) != null) n += i.getAmount(); return n; });
        if (keys == 0 || !smp() || b.foe != null || hands.free() < 2 || !f && cooling("kasa")) return;
        cool.put("kasa", System.currentTimeMillis() + 15 * 60_000L + rnd.nextInt(25 * 60_000));
        cmd("kasa"); b.sleep(30 + rnd.nextInt(50)); int n = 0; double rare = 101; String best = null; StringBuilder all = new StringBuilder();
        for (; n < 12 && hands.free() > 1 && b.foe == null; n++) {
            win = null; if (!click(i -> java.util.regex.Pattern.compile("Anahtarın: [1-9]").matcher(lore(i)).find())) break;
            b.sleep(25 + rnd.nextInt(40)); String w = win; if (w == null) continue;
            var m = java.util.regex.Pattern.compile(".*» (.+) \\(%([\\d.]+)\\)$").matcher(w.trim()); if (!m.find()) continue;
            all.append(m.group(1)).append(", "); String t = b.until(() -> Optional.ofNullable(prize(m.group(1)))).orElse(null); double c = Double.parseDouble(m.group(2));
            if (t != null && c < rare) { rare = c; best = t; }
        }
        close(); if (n == 0) return;
        if (best != null) mem.event("kasa", best); dress(); b.plugin.debug(b, "kasa acti: " + n + "/" + keys + " " + all);
    }
    private String prize(String name) {
        for (var c : realm.core.crates().crates()) for (var x : c.rewards()) if (bare(realm.core.crates().rewardName(x)).equals(name)) return x.item() != null ? Talk.item(x.item().getAmount(), x.item().getType()) : x.coins() > 0 ? (long) x.coins() + " coin" : null;
        return null;
    }
    private void tools() {
        outfit();
        if (tier("PICKAXE") >= 2 && tier("AXE") > 0) { pickUp(); return; }
        if (tier("PICKAXE") == 0 && hands.count(Material.COBBLESTONE) < 3 && logs() < 3 && hands.count(Tag.PLANKS::isTagged) < 8) chopSome(5 + rnd.nextInt(4));
        if (tier("PICKAXE") == 0 && !upgrade("PICKAXE")) { chopSome(logs() + 4); if (!craft.make(Material.WOODEN_PICKAXE, 1)) throw give("kazma yapilamadi"); }
        if (tier("PICKAXE") < 2) { gatherStone(14); upgrade("PICKAXE"); }
        for (String t : List.of("AXE", "SWORD", "SHOVEL")) if (tier(t) < 2) upgrade(t);
        if (tier("AXE") == 0) { chopSome(logs() + 3); if (hands.count(Material.COBBLESTONE) < 3) gatherStone(6); upgrade("AXE"); }
        pickUp();
    }
    /** Elindeki malzemeyle yapilabilecek en iyi aleti yapar. */
    private boolean upgrade(String tool) {
        int now = tier(tool);
        for (int i = 0; i < 4 - now; i++) if (craft.make(Material.valueOf(TIER[i] + "_" + tool), 1)) return true;
        return false;
    }

    /** Yuzeyden kazip tas toplar. */
    private void gatherStone(int n) {
        if (tier("PICKAXE") == 0) throw give("kazma yok");
        Predicate<Material> stone = m -> m == Material.COBBLESTONE || m == Material.COBBLED_DEEPSLATE;
        int start = hands.count(stone);
        BlockPos s = exposedStone(20);
        if (s != null && go(Nav.reach(s), true, true, 40)) {
            for (int i = 0; i < 60 && hands.count(stone) - start < n; i++) { if (tier("PICKAXE") == 0) throw give("kazma kirildi"); BlockPos p = exposedStone(5); if (p == null || !mine(p)) break; }
            collect(5, 6);
        }
        if (hands.count(stone) - start < n) { stairs(b.at().getY() - 14, () -> hands.count(stone) - start >= n); int[] d = dir(); for (int i = 0; i < 20 && hands.count(stone) - start < n && tier("PICKAXE") > 0; i++) if (!tunnelStep(d)) d = dir(); collect(4, 5); climbOut(); }
    }
    private BlockPos exposedStone(int r) {
        BlockPos a = b.at(), best = null; double bd = 1e9;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int dy = -4; dy <= 5; dy++) {
            BlockState s = nav.view.state(a.getX() + dx, a.getY() + dy, a.getZ() + dz);
            if (s == null || !(s.is(Blocks.STONE) || s.is(Blocks.DEEPSLATE)) || dx == 0 && dz == 0 && dy < 0) continue;
            double d = dx * dx + dz * dz + dy * dy * 1.5; if (d >= bd) continue;
            BlockPos p = a.offset(dx, dy, dz);
            if (exposed(p) && mayDig(p) && !wetAround(p)) { bd = d; best = p; }
        }
        return best;
    }
    private boolean exposed(BlockPos p) { for (Direction d : Direction.values()) if ((nav.view.cell(p.relative(d)) & Cells.PASS) != 0) return true; return false; }
    private boolean wetAround(BlockPos p) { for (Direction d : Direction.values()) if ((nav.view.cell(p.relative(d)) & (Cells.LAVA | Cells.WATER)) != 0) return true; return false; }

    // ======================= maden =======================
    private int[] dir() { Direction d = Direction.Plane.HORIZONTAL.getRandomDirection(me.getRandom()); return new int[]{d.getStepX(), d.getStepZ()}; }
    private BlockPos surface;

    /** Basamak basamak iner. */
    private boolean stairs(int toY, BooleanSupplier enough) {
        setCamp(); surface = b.at(); int[] d = dir(); int bad = 0, steps = 0; long end = System.currentTimeMillis() + 420_000;
        while (b.at().getY() > toY && !enough.getAsBoolean() && tier("PICKAXE") > 0) {
            if (System.currentTimeMillis() > end || bad > 9 || hands.free() < 2) return false;
            BlockPos a = b.at(), n = a.offset(d[0], -1, d[1]);
            boolean wet = wetAround(n) || wetAround(n.above()) || wetAround(n.above(2)) || !mayDig(n) || (nav.view.cell(n) & Cells.BAD) != 0;
            if (wet || !go(Nav.near(n, 0.3), true, true, 14)) { bad++; int[] o = d; d = rnd.nextBoolean() ? new int[]{o[1], o[0]} : new int[]{-o[1], -o[0]}; if (bad % 3 == 0) go(Nav.away(a, 6), true, true, 15); continue; }
            if (bad > 0) bad--;
            if (++steps % 6 == 0) torch(a);
            if (steps == 6 && night()) { Material m = hands.count(Material.COBBLESTONE) > 1 ? Material.COBBLESTONE : Material.DIRT; for (int i = 1; i >= 0; i--) if (hands.count(m) > 0) place(a.above(i + 1), m, null, false, Float.NaN); } // gece agzini kapat
            ores(3);
        }
        return true;
    }
    private void torch(BlockPos p) {
        if (hands.count(Material.TORCH) == 0 && hands.count(m -> m == Material.COAL || m == Material.CHARCOAL) > 0) craft.make(Material.TORCH, 8);
        if (hands.count(Material.TORCH) == 0 || me.level().getMaxLocalRawBrightness(p) > 6) return;
        if (at(p).isAir() && (nav.view.cell(p.below()) & Cells.FLOOR) != 0 && !p.equals(b.at())) place(p, Material.TORCH, Direction.UP, false, Float.NaN);
    }
    private boolean tunnelStep(int[] d) {
        BlockPos a = b.at(), n = a.offset(d[0], 0, d[1]);
        if (wetAround(n) || wetAround(n.above()) || !mayDig(n) || (nav.view.cell(n.below()) & (Cells.LAVA | Cells.WATER)) != 0) return false;
        return go(Nav.near(n, 0.3), true, true, 14);
    }

    private static int oreWorth(BlockState s) {
        String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
        return n.contains("diamond") ? 9 : n.contains("emerald") ? 8 : n.contains("gold") ? 6 : n.contains("iron") ? 7 : n.contains("lapis") || n.contains("redstone") ? 4 : n.contains("coal") ? 3 : 2;
    }
    /** Gorunen (acikta duran) cevherleri kazar. Duvarin arkasini gormez. */
    private int ores(int r) {
        int got = 0; Set<BlockPos> skip = new HashSet<>();
        for (int k = 0; k < 12; k++) {
            if (hands.free() < 2) return got;
            BlockPos a = b.at(), best = null; double bs = -1e9;
            for (int dx = -r; dx <= r; dx++) for (int dy = -r; dy <= r; dy++) for (int dz = -r; dz <= r; dz++) {
                BlockState s = nav.view.state(a.getX() + dx, a.getY() + dy, a.getZ() + dz);
                if (s == null || !Cells.ore(s)) continue;
                BlockPos p = a.offset(dx, dy, dz);
                if (skip.contains(p) || !exposed(p) || !hands.canHarvest(s) || !mayDig(p)) continue;
                double sc = oreWorth(s) * 2 - Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (sc > bs) { bs = sc; best = p; }
            }
            if (best == null) break;
            skip.add(best);
            BlockState s = at(best);
            if (!mine(best)) continue;
            got++; mem.add("cevher", 1);
            String n = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
            if (n.contains("diamond")) { mem.add("elmas", 1); if (mem.last("elmas", 600_000) == null) { mem.event("elmas", ""); b.plugin.talk.moment(b, "elmas"); } }
        }
        if (got > 0) collect(4, 6);
        return got;
    }

    private void mineTrip() {
        if (tier("PICKAXE") < 2) { tools(); }
        if (hands.free() < 8) sell();
        rent();
        if (hands.count(Material.TORCH) < 8) craft.make(Material.TORCH, 8);
        int t = tier("PICKAXE");
        int top = b.at().getY();
        int y = top > 95 && (t < 3 || rnd.nextBoolean()) ? top - 20 - rnd.nextInt(16) : t >= 3 ? (rnd.nextInt(3) > 0 ? -52 + rnd.nextInt(6) : 14 + rnd.nextInt(6)) : 14 + rnd.nextInt(30);
        // eskiden actigim madene donmek yerine evden biraz uzakta yeni bir giris
        double a = rnd.nextDouble() * 6.28; int far = 22 + rnd.nextInt(30);
        if (b.at().getY() > 50 && !(night() && !armoured())) travel((int) (me.getX() + Math.cos(a) * far), (int) (me.getZ() + Math.sin(a) * far), 5, 40);
        long end = System.currentTimeMillis() + (5 + rnd.nextInt(7)) * 60_000L;
        hands.wide = this::mayDig;
        stairs(y, () -> false);
        int before = hands.count(Material.RAW_IRON), dia = hands.count(Material.DIAMOND);
        int[] d = dir(); int len = 0, bad = 0;
        while (System.currentTimeMillis() < end && (hands.free() > 3 || hands.rented() && emptied()) && tier("PICKAXE") > 0 && bad < 8) {
            BlockPos p = b.at();
            if (!tunnelStep(d)) { bad++; int[] o = d; d = rnd.nextBoolean() ? new int[]{o[1], o[0]} : new int[]{-o[1], -o[0]}; continue; }
            if (++len % 7 == 0) torch(p);
            ores(4);
            if (len % 28 == 0) { int[] o = d; d = rnd.nextBoolean() ? new int[]{o[1], o[0]} : new int[]{-o[1], -o[0]}; }
            if (rnd.nextInt(60) == 0) lookAround(20);
            if (tier("PICKAXE") < 2) { if (!upgrade("PICKAXE")) break; pickUp(); }
            if (me.getFoodData().getFoodLevel() < 8 && foodStock() == 0) break;
        }
        int iron = hands.count(Material.RAW_IRON) - before, di = hands.count(Material.DIAMOND) - dia;
        hands.wide = null; mem.add("maden", 1);
        if (di > 0) mem.event("maden", di + " elmas"); else if (iron > 3) mem.event("maden", iron + " demir");
        climbOut();
        smelt(); gear();
    }
    /** Yeraltindan cikis: ev varsa /home, yoksa kazarak yukari. */
    private void climbOut() {
        if (mem.home) { goHome(); return; }
        if (surface != null && b.at().getY() < surface.getY() - 3 && !(b.at().getY() < surface.getY() - 8 && camp())) go(Nav.near(surface, 3), true, true, 90);
        if (surface == null || b.at().getY() >= surface.getY() - 3) dropCamp();
    }

    // ======================= firin =======================
    private static Material smelted(Material m) {
        return switch (m) { case RAW_IRON -> Material.IRON_INGOT; case RAW_GOLD -> Material.GOLD_INGOT; case RAW_COPPER -> Material.COPPER_INGOT; case BEEF -> Material.COOKED_BEEF; case PORKCHOP -> Material.COOKED_PORKCHOP; case MUTTON -> Material.COOKED_MUTTON; case CHICKEN -> Material.COOKED_CHICKEN; case COD -> Material.COOKED_COD; case SALMON -> Material.COOKED_SALMON; case POTATO -> Material.BAKED_POTATO; case RABBIT -> Material.COOKED_RABBIT; default -> null; };
    }
    void smelt() {
        for (int round = 0; round < 3; round++) {
            Material in = null; int n = 0;
            for (int i = 0; i < 36; i++) { ItemStack it = hands.inv().getItem(i); if (it != null && smelted(it.getType()) != null && it.getType() != Material.RAW_COPPER && hands.count(it.getType()) > n) { in = it.getType(); n = hands.count(in); } }
            if (in == null || n < 2 || !bake(in, Math.min(n, 48))) return;
        }
    }
    /** Yakittan hangisi: {tur, parca basina kac esya}. */
    private Object[] fuel() {
        for (Material f : List.of(Material.COAL, Material.CHARCOAL)) if (hands.count(f) > 1) return new Object[]{f, 8.0};
        for (int i = 0; i < 36; i++) { ItemStack it = hands.inv().getItem(i); if (it != null && (Tag.PLANKS.isTagged(it.getType()) || log(it.getType())) && hands.count(it.getType()) > 3) return new Object[]{it.getType(), 1.5}; }
        return null;
    }
    /** n parcayi bir ya da birkac firinda eritir ve basinda bekler. */
    boolean bake(Material in, int n) {
        n = Math.min(n, hands.count(in)); if (n < 1) return false;
        Object[] fu = fuel(); if (fu == null || (Material) fu[0] != Material.COAL && hands.count((Material) fu[0]) * (double) fu[1] < n) { if (fu == null || n > 12) { chopSome(logs() + Math.min(24, n / 2 + 3)); fu = fuel(); } if (fu == null) return false; }
        Material f = (Material) fu[0]; double per = (double) fu[1]; int want = n > 36 ? 3 : n > 14 ? 2 : 1;
        List<BlockPos> ov = new ArrayList<>(); BlockPos first = station(Blocks.FURNACE, Material.FURNACE); if (first == null) return false; ov.add(first);
        while (ov.size() < want) { if (hands.count(Material.FURNACE) == 0 && (hands.count(Material.COBBLESTONE) < 8 + (in == Material.COBBLESTONE ? n : 0) || !craft.make(Material.FURNACE, 1))) break; BlockPos q = putNear(Material.FURNACE, first); if (q == null) break; ov.add(q); }
        int left = Math.min(n, (int) (hands.count(f) * per)), longest = 0; Map<BlockPos, Integer> load = new LinkedHashMap<>();
        for (int i = 0; i < ov.size() && left > 0; i++) {
            BlockPos o = ov.get(i); int k = Math.min(64, (left + ov.size() - i - 1) / (ov.size() - i)), c = Math.min(hands.count(f), (int) Math.ceil(k / per)); if (c < 1) break;
            if (!hands.reach(o)) go(Nav.reach(o), true, false, 12);
            b.main(() -> { me.look(Vec3.atCenterOf(o)); hands.use(o); }); b.sleep(10);
            boolean put = b.until(() -> {
                if (!(b.player().getWorld().getBlockAt(o.getX(), o.getY(), o.getZ()).getState() instanceof org.bukkit.block.Furnace fs)) return false;
                var v = fs.getInventory(); if (v.getResult() != null) { craft.give(v.getResult()); v.setResult(null); }
                if (v.getSmelting() != null || v.getFuel() != null && v.getFuel().getType() != f) return false;
                craft.remove(in, k); craft.remove(f, c); v.setSmelting(new ItemStack(in, k)); v.setFuel(new ItemStack(f, c + (v.getFuel() == null ? 0 : v.getFuel().getAmount()))); return true;
            });
            b.main(() -> b.player().closeInventory());
            if (put) { left -= k; load.put(o, k); longest = Math.max(longest, k); }
        }
        if (load.isEmpty()) return false;
        long end = me.level().getGameTime() + longest * 202L + 40;
        still = true; while (me.level().getGameTime() < end) { idle(60); if (dist(first.getX(), first.getZ()) > 8) go(Nav.reach(first), true, true, 20); }
        still = false;
        for (BlockPos o : load.keySet()) {
            go(Nav.reach(o), true, true, 20); b.main(() -> { me.look(Vec3.atCenterOf(o)); hands.use(o); }); b.sleep(10);
            b.main(() -> { if (b.player().getWorld().getBlockAt(o.getX(), o.getY(), o.getZ()).getState() instanceof org.bukkit.block.Furnace fs) { var v = fs.getInventory(); if (v.getResult() != null) { craft.give(v.getResult()); v.setResult(null); } if (v.getSmelting() != null) { craft.give(v.getSmelting()); v.setSmelting(null); } if (v.getFuel() != null) { craft.give(v.getFuel()); v.setFuel(null); } } b.player().closeInventory(); });
        }
        return true;
    }
    private BlockPos putNear(Material m, BlockPos by) {
        for (int k = 0; k < 14; k++) { BlockPos x = by.offset(rnd.nextInt(5) - 2, rnd.nextInt(2), rnd.nextInt(5) - 2); if (x.equals(b.at()) || x.equals(b.at().above()) || !at(x).canBeReplaced() || (nav.view.cell(x.below()) & Cells.FLOOR) == 0 || plan != null && inPlan(x) || !hands.reach(x)) continue; if (place(x, m, Direction.UP, false, Float.NaN)) { temp.add(x); return x; } }
        return null;
    }
    private void idle(int ticks) {
        switch (rnd.nextInt(7)) { case 5 -> { int s = b.player().getInventory().getHeldItemSlot(); for (int i = 1 + rnd.nextInt(5); i > 0; i--) { int q = rnd.nextInt(9); b.main(() -> b.player().getInventory().setHeldItemSlot(q)); b.sleep(4 + rnd.nextInt(9)); } b.main(() -> b.player().getInventory().setHeldItemSlot(s)); b.sleep(ticks / 2); } case 6 -> { int n = 1 + rnd.nextInt(3); for (int i = 0; i < n; i++) { b.until(new Repeat(2, () -> me.jump = me.onGround())); b.sleep(12 + rnd.nextInt(8)); } b.sleep(ticks / 2); } case 0 -> lookAround(ticks); case 1 -> { for (int i = 0; i < 6; i++) { boolean s = i % 2 == 0; b.until(new Repeat(4, () -> me.sneak = s)); } b.sleep(ticks / 2); } default -> { if (rnd.nextInt(3) == 0) lookAround(ticks); else b.sleep(ticks); } }
    }
    /** n tik boyunca her tik ayni istegi verir (egilme gibi tutulan tuslar icin). */
    static final class Repeat implements java.util.function.Supplier<Boolean> { int n; final Runnable r; Repeat(int n, Runnable r) { this.n = n; this.r = r; } public Boolean get() { r.run(); return n-- <= 0 ? Boolean.TRUE : null; } }

    /** Demir varsa alet, zirh. */
    private void gear() {
        int iron = hands.count(Material.IRON_INGOT);
        if (iron < 1 && hands.count(Material.DIAMOND) < 1) return;
        for (String t : List.of("PICKAXE", "SWORD", "AXE")) if (tier(t) < (hands.count(Material.DIAMOND) >= 3 ? 4 : 3)) upgrade(t);
        var inv = b.player().getInventory();
        record A(String part, int slot, int cost) { }
        for (A x : List.of(new A("CHESTPLATE", 38, 8), new A("LEGGINGS", 37, 7), new A("HELMET", 39, 5), new A("BOOTS", 36, 4))) {
            ItemStack cur = inv.getItem(x.slot);
            for (String m : List.of("DIAMOND", "IRON")) {
                if (cur != null && (cur.getType().name().startsWith(m) || cur.getType().name().startsWith("DIAMOND") || cur.getType().name().startsWith("NETHERITE"))) break;
                Material mat = Material.valueOf(m + "_" + x.part);
                if (hands.count(m.equals("IRON") ? Material.IRON_INGOT : Material.DIAMOND) < x.cost && hands.count(mat) == 0) continue;
                if (hands.count(mat) > 0 || craft.make(mat, 1)) { b.main(() -> { int s = hands.find(i -> i.getType() == mat); if (s < 0) return; ItemStack old = inv.getItem(x.slot), nw = inv.getItem(s); inv.setItem(x.slot, nw); inv.setItem(s, old); b.player().getWorld().playSound(b.player().getLocation(), org.bukkit.Sound.ITEM_ARMOR_EQUIP_IRON, 1, 1); }); mem.event("zirh", ""); break; }
            }
        }
        if (inv.getItemInOffHand().getType() == Material.AIR && hands.count(Material.IRON_INGOT) > 1 && craft.make(Material.SHIELD, 1)) b.main(() -> { int s = hands.find(i -> i.getType() == Material.SHIELD); if (s >= 0) { inv.setItemInOffHand(inv.getItem(s)); inv.setItem(s, null); } });
        pickUp();
    }

    // ======================= para =======================
    private boolean keep(ItemStack it, Map<Material, Integer> seen) {
        Material m = it.getType(); String n = m.name(); int k = seen.merge(m, it.getAmount(), Integer::sum);
        if (!Craft.plain(it)) return true;
        if (plan != null || k <= 64 && unfinished()) for (Plans.Cell c : need) if (c.m == m) return true;
        if (gear(it, false) > 0) { if (rank(it) < bestOf(n.substring(n.lastIndexOf('_') + 1))) { seen.merge(m, -it.getAmount(), Integer::sum); return false; } return k <= 1; }
        if (n.endsWith("_HOE")) return k <= 1;
        if (Hands.food(m) > 0 || smelted(m) != null) return k <= 32;
        return switch (m) {
            case DIRT -> k <= 48; case COBBLESTONE -> k <= 192; case COBBLED_DEEPSLATE -> k <= 32; case ANDESITE, DIORITE, GRANITE, SAND, GRAVEL, STONE, GLASS, SHEARS, WHITE_WOOL -> k <= 64; case COAL -> k <= 48; case IRON_INGOT, RAW_IRON, DIAMOND, STICK, TORCH, CRAFTING_TABLE, FURNACE, FISHING_ROD, WHEAT_SEEDS, WHEAT, WATER_BUCKET, BUCKET, SHIELD, BOW, GOLDEN_APPLE, ENCHANTED_GOLDEN_APPLE -> k <= 64; case STRING -> k <= 16;
            default -> log(m) ? k <= 128 : Tag.PLANKS.isTagged(m) ? k <= 128 : Tag.SAPLINGS.isTagged(m) && k <= 12;
        };
    }
    /** Cantadaki ve sirtindaki en iyinin gucu; suresi dolacak kiraliklar sayilmaz. */
    private int bestOf(String kind) {
        int r = 0; var v = b.player().getInventory();
        for (int i = 0; i < 40; i++) { ItemStack x = v.getItem(i); if (x != null && x.getType().name().endsWith("_" + kind) && !timed(x) && !(i < 36 && !Craft.plain(x)) && !Hands.worn(org.bukkit.craftbukkit.inventory.CraftItemStack.asNMSCopy(x))) r = Math.max(r, rank(x) + (i >= 36 ? 1 : 0)); }
        return r;
    }
    void sell() {
        market();
        double before = realm.coins(who.id);
        for (int pass = 0; pass < 2; pass++) {
            Map<Material, Integer> seen = new HashMap<>();
            for (int i = 0; i < 36; i++) {
                ItemStack it = hands.inv().getItem(i); if (it == null || keep(it, seen)) continue;
                int s = i; double v = b.until(() -> realm.price(it));
                if (v > 0) { b.main(() -> { hands.hold(s); b.player().performCommand("sat el"); hands.work++; }); b.sleep(6 + rnd.nextInt(10)); }
                else { b.main(() -> { hands.hold(s); b.player().dropItem(true); }); b.sleep(6); }
            }
        }
        double got = realm.coins(who.id) - before;
        if (got > 50) { mem.event("satti", "" + (long) got); mem.add("kazanc", (long) got); }
    }
    /** Dukkandan alir; param yetmezse false. Krallik parasi biriktiren kral elini siki tutar. */
    private boolean buy(Material m, int n) {
        double p = shop.price(m); if (p <= 0) return false;
        double cost = p * n, have = realm.coins(who.id), reserve = who.king() && kingdom() == null ? Math.min(have * 0.8, 5200) : 300;
        if (have - cost < reserve) return false;
        if (hands.free() < 1) return false;
        b.sleep(20 + rnd.nextInt(30));
        return b.until(() -> { if (!realm.core.store().withdraw(who.id, "smp", cost)) return false; craft.give(new ItemStack(m, n)); return true; });
    }

    // ======================= menuler, pazar, luks =======================
    /** Acik menude uygun esyaya tiklar (sunucu eklentileri bunu gercek tiklama gibi gorur). */
    private boolean click(Predicate<ItemStack> f) {
        return b.until(() -> {
            var v = b.player().getOpenInventory(); var top = v.getTopInventory();
            if (top.getType() == org.bukkit.event.inventory.InventoryType.CRAFTING) return false;
            for (int i = 0; i < top.getSize(); i++) {
                ItemStack it = top.getItem(i); if (it == null || !f.test(it)) continue;
                Bukkit.getPluginManager().callEvent(new org.bukkit.event.inventory.InventoryClickEvent(v, org.bukkit.event.inventory.InventoryType.SlotType.CONTAINER, i, org.bukkit.event.inventory.ClickType.LEFT, org.bukkit.event.inventory.InventoryAction.PICKUP_ALL));
                return true;
            }
            return false;
        });
    }
    private void close() { b.main(() -> b.player().closeInventory()); }
    private static String bare(String s) { return s == null ? "" : s.replaceAll("§.", ""); }
    private static String label(ItemStack it) { return it.hasItemMeta() && it.getItemMeta().hasDisplayName() ? bare(it.getItemMeta().getDisplayName()) : ""; }
    @SuppressWarnings("deprecation") private static String lore(ItemStack it) { return it.hasItemMeta() && it.getItemMeta().hasLore() ? bare(String.join("\n", it.getItemMeta().getLore())) : ""; }
    private boolean since(String k, long ms) { return System.currentTimeMillis() - mem.stat(k) > ms; }
    private void mark(String k) { b.main(() -> mem.stats.put(k, System.currentTimeMillis())); }

    private boolean homeOk; private volatile boolean rtpNo, box; private static volatile long lastRtp;
    /** /rtp: rastgele uzak bir yere isinlanir. Dunya bosuna buyumesin diye seyrek (bot basina 2 saat, sunucuda 20 dakika). */
    private boolean rtp() { return rtp(false); }
    private boolean rtp(boolean must) {
        long now = System.currentTimeMillis();
        if (!must && !force("uzak") && (!since("rtpzamani", 2 * 3_600_000L) || now - lastRtp < 20 * 60_000L)) return false;
        if (!must && night() && !armoured() || b.foe != null || !smp()) return false;
        b.main(nav::stop); double x = me.getX(), z = me.getZ(); rtpNo = false; lastRtp = now;
        cmd("rtp");
        for (int i = 0; i < 80 && !rtpNo; i++) {
            b.sleep(10);
            if (dist(x, z) > 200) { mark("rtpzamani"); mem.event("uzak", (int) me.getX() + " " + (int) me.getZ()); b.sleep(60); return true; }
        }
        return false;
    }

    /** /pisankazma: parasi bol olan madene inmeden once bir saatligine kiralar. */
    private void rent() {
        double coins = realm.coins(who.id), price = realm.core.getConfig().getDouble("pisan-kazma.price", 10000);
        if (hands.rented() || coins < price + 2000 || who.king() && kingdom() == null || !force("kazma") && (b.until - System.currentTimeMillis() < 35 * 60_000L || rnd.nextDouble() > 0.3 * who.like("maden"))) return;
        if (hands.free() < 1) return;
        cmd("pisankazma"); b.sleep(30 + rnd.nextInt(50));
        if (!click(i -> lore(i).contains("Tıkla ve al"))) { close(); return; }
        b.sleep(10); close();
        if (hands.rented()) { mem.event("kazma", ""); b.main(() -> hands.hold(hands.find(i -> i.getType() == Material.NETHERITE_PICKAXE))); }
    }
    private boolean force(String k) { return k.equals(want); }
    /** Pisan Kazma'yla canta cabuk dolar: madende satip devam eder. */
    private boolean emptied() { sell(); return hands.free() > 6; }

    /** /aksesuar ve /evcil: birikimi olan kendi zevkine gore bir sey alir, bazen elindekini degistirir. */
    private void treat() {
        if (box) { box = false; cmd("ah kutu"); b.sleep(30 + rnd.nextInt(40)); click(i -> label(i).equals("Hepsini al")); b.sleep(10); close(); }
        bargain();
        double coins = realm.coins(who.id) - 1500;
        boolean f = force("aksesuar");
        if (!smp() || b.foe != null || coins < 10000 || who.king() && kingdom() == null || !f && (cooling("aksesuar") || rnd.nextInt(4) > 0)) return;
        cool.put("aksesuar", System.currentTimeMillis() + 3_600_000L + rnd.nextInt(3_600_000));
        int r = rnd.nextInt(10); String c = r < 5 || coins < 40000 ? "aksesuar" : r < 8 || coins < 60000 ? "evcil" : "aksesuar kanat";
        cmd(c); b.sleep(60 + rnd.nextInt(120));
        boolean buy = f || since("aksesuarzamani", 20 * 3_600_000L);
        String pick = b.until(() -> {
            var top = b.player().getOpenInventory().getTopInventory(); String best = ""; int bs = -1;
            if (top.getType() != org.bukkit.event.inventory.InventoryType.CRAFTING) for (ItemStack it : top.getContents()) {
                if (it == null) continue; String l = lore(it); var m = java.util.regex.Pattern.compile("Fiyat: ([\\d.]+)").matcher(l);
                boolean sale = m.find() && buy && Double.parseDouble(m.group(1).replace(".", "")) <= coins;
                if (!sale && !l.contains("Tıkla » Tak")) continue;
                int s = ((who.name + label(it)).hashCode() * 31 >>> 7 & 1023) + (sale ? 400 : rnd.nextInt(500)); if (s > bs) { bs = s; best = label(it); }
            }
            return best;
        });
        if (!pick.isEmpty()) {
            double before = realm.coins(who.id); click(i -> label(i).equals(pick)); b.sleep(20 + rnd.nextInt(30));
            if (realm.coins(who.id) < before - 1000) { mark("aksesuarzamani"); mem.event(c.equals("evcil") ? "evcil" : "aksesuar", pick.toLowerCase(Locale.forLanguageTag("tr"))); }
        }
        close();
    }

    private boolean unfinished() { synchronized (mem) { for (Memory.Work w : mem.works) if (!w.done() && here(w)) return true; } return false; }

    /** /ah: pazara goz atar, isine yarayan bir seyi fiyati uygunsa alir. Bir bakista tek esya, kesesinin ucte birinden fazlasini harcamaz. */
    private record Deal(ItemStack shown, ItemStack item, double price, double score) { }
    private void bargain() {
        boolean f = force("alim");
        if (!smp() || b.foe != null || hands.free() < 4 || !f && (who.king() && kingdom() == null || cooling("ahalim") || rnd.nextInt(3) > 0)) return;
        cool.put("ahalim", System.currentTimeMillis() + 35 * 60_000L + rnd.nextInt(50 * 60_000));
        double coins = realm.coins(who.id), purse = Math.min(coins - 800, coins * 0.35); if (purse < 50) return;
        cmd("ah"); b.sleep(50 + rnd.nextInt(90));
        for (int page = 0; page < 4; page++) {
            Deal d = b.until(() -> Optional.ofNullable(deal(purse))).orElse(null);
            if (d == null) { if (!click(i -> label(i).startsWith("Sonraki sayfa"))) break; b.sleep(40 + rnd.nextInt(70)); continue; }
            if (!click(d.shown::equals)) break;
            b.sleep(25 + rnd.nextInt(40));
            boolean same = b.until(() -> { ItemStack x = b.player().getOpenInventory().getTopInventory().getItem(13); return x != null && x.getType() == d.item.getType() && price(x) == d.price; });
            if (!same || !click(i -> label(i).equals("SATIN AL"))) break;
            b.sleep(15 + rnd.nextInt(20));
            if (realm.coins(who.id) > coins - d.price * 0.9) break;
            b.plugin.debug(b, "pazardan aldi: " + d.item.getType() + " x" + d.item.getAmount() + " " + (long) d.price);
            mem.event("ahaldi", Talk.item(d.item.getAmount(), d.item.getType())); mem.add("ahalim", 1); wear(d.item); break;
        }
        close();
    }
    private static double price(ItemStack shown) {
        var m = java.util.regex.Pattern.compile("Fiyat: ([\\d.,]+)").matcher(lore(shown)); if (!m.find()) return -1;
        String s = m.group(1); String cents = ""; if (s.matches(".*[.,]\\d\\d")) { cents = "." + s.substring(s.length() - 2); s = s.substring(0, s.length() - 3); }
        return Double.parseDouble(s.replaceAll("[.,]", "") + cents);
    }
    /** Acik pazar sayfasindaki en mantikli ilan. */
    @SuppressWarnings("deprecation") private Deal deal(double purse) {
        Deal best = null; var top = b.player().getOpenInventory().getTopInventory(); if (top.getSize() != 54) return null;
        for (int i = 0; i < 45; i++) {
            ItemStack x = top.getItem(i); if (x == null || !lore(x).contains("Tıkla » Satın al")) continue;
            double p = price(x); if (p <= 0 || p > purse) continue;
            ItemStack it = x.clone(); var meta = it.getItemMeta(); List<String> l = new ArrayList<>(meta.getLore()); int cut = l.size(); // pazarin ekledigi satirlar cikarilir
            for (int k = l.size() - 1; k >= 0; k--) if (bare(l.get(k)).startsWith("----")) { cut = k; break; }
            if (cut > 0) continue; // aciklamali ozel esya: ne ettigini bilemez
            meta.setLore(null); it.setItemMeta(meta);
            double[] w = worth(it); if (p > w[0]) continue;
            double s = w[1] * (1 + (w[0] - p) / w[0]); if (best == null || s > best.score) best = new Deal(x.clone(), it, p, s);
        }
        return best;
    }
    private double base(Material m) { double p = shop.price(m); return p > 0 ? p : realm.price(new ItemStack(m)) * 4; }
    /** {en cok verecegi para, ne kadar isine yaradigi}. */
    private double[] worth(ItemStack it) {
        Material m = it.getType(); int n = it.getAmount(); double[] no = {0, 0}; if (!Craft.plain(it)) return no;
        double fancy = 0.8 + ((who.name + m).hashCode() & 15) / 100.0; // herkes ayni esyaya ayni degeri bicmez
        double back = realm.price(it) / 1.12; // dukkana satinca bile kar
        int mine = gear(it, true), his = gear(it, false);
        if (his > 0) {
            if (his > mine) { int lv = it.getEnchantments().values().stream().mapToInt(Integer::intValue).sum(); double wear = it.getItemMeta() instanceof org.bukkit.inventory.meta.Damageable d && m.getMaxDurability() > 0 ? 1 - d.getDamage() / (double) m.getMaxDurability() : 1;
                if (wear > 0.4) return new double[]{base(m) * wear * (1 + 0.12 * lv) * fancy, 3}; }
            return new double[]{back, 1};
        }
        if (Hands.food(m) > 3 && foodStock() < 12) return new double[]{base(m) * n * fancy, 3};
        if (keep(it, new HashMap<>()) && hands.count(m) < 24) {
            if (unfinished()) for (Plans.Cell c : need) if (c.m == m) return new double[]{base(m) * n * fancy, 2};
            if (Set.of(Material.DIAMOND, Material.IRON_INGOT, Material.COAL, Material.TORCH).contains(m)) return new double[]{base(m) * n * fancy, 1.5};
        }
        return new double[]{back, 1};
    }
    private static final List<String> RANK = List.of("WOODEN", "LEATHER", "GOLDEN", "STONE", "CHAINMAIL", "IRON", "DIAMOND", "NETHERITE");
    private static int rank(ItemStack i) { if (i == null) return 0; if (worn(i)) return 1; String n = i.getType().name(); int u = n.indexOf('_'), r = u < 0 ? -1 : RANK.indexOf(n.substring(0, u)); return r < 0 ? 0 : 1 + r * 10 + i.getEnchantments().values().stream().mapToInt(Integer::intValue).sum() * 2; }
    /** Alet ya da zirhin gucu; own ise ayni turden elimdekinin en iyisi. Ekipman degilse 0. */
    private int gear(ItemStack it, boolean own) {
        String n = it.getType().name(), k = n.substring(n.lastIndexOf('_') + 1);
        if (!Set.of("PICKAXE", "AXE", "SWORD", "SHOVEL", "HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS").contains(k)) return 0;
        if (!own) return rank(it);
        int r = 0; for (ItemStack x : b.player().getInventory().getContents()) if (x != null && x.getType().name().endsWith("_" + k)) r = Math.max(r, rank(x));
        return r;
    }
    private void wear(ItemStack it) {
        int slot = 36 + List.of("BOOTS", "LEGGINGS", "CHESTPLATE", "HELMET").indexOf(it.getType().name().substring(it.getType().name().lastIndexOf('_') + 1)); if (slot < 36) return;
        b.sleep(10); b.main(() -> { var inv = b.player().getInventory(); int s = hands.find(x -> x.isSimilar(it)); if (s < 0 || rank(inv.getItem(slot)) >= rank(it)) return; ItemStack old = inv.getItem(slot); inv.setItem(slot, inv.getItem(s)); inv.setItem(s, old); b.player().getWorld().playSound(b.player().getLocation(), org.bukkit.Sound.ITEM_ARMOR_EQUIP_GENERIC, 1f, 1f); });
    }

    /** /ah sat: fazlasinin en degerlisini dukkan satis fiyatiyla alis fiyati arasinda bir fiyata pazara koyar. */
    private void market() {
        boolean f = force("pazar"); if (!smp() || !f && (rnd.nextInt(3) > 0 || !since("pazarzamani", 50 * 60_000L))) return;
        long now = System.currentTimeMillis(); int open = 0; synchronized (mem) { for (Memory.Event e : mem.events) if (e.kind().equals("pazar") && now - e.at() < 48 * 3_600_000L) open++; }
        if (open >= 4) return;
        Map<Material, Integer> seen = new HashMap<>(); int slot = -1; double top = 40;
        for (int i = 0; i < 36; i++) {
            ItemStack it = hands.inv().getItem(i); if (it == null || keep(it, seen) && !(Craft.plain(it) && spare(it, seen))) continue;
            double v = b.until(() -> realm.price(it)); if (v > top) { top = v; slot = i; }
        }
        if (slot < 0) return;
        ItemStack it = hands.inv().getItem(slot).clone(); double cost = shop.price(it.getType()) * it.getAmount();
        double ask = cost > top * 1.2 ? top + (cost - top) * (0.25 + rnd.nextDouble() * 0.35) : top * (1.2 + rnd.nextDouble() * 0.4);
        int step = ask < 200 ? 10 : ask < 2000 ? 50 : 250; long price = (long) Math.ceil(ask / step) * step; int s = slot;
        b.main(() -> hands.hold(s)); b.sleep(20 + rnd.nextInt(40)); cmd("ah sat " + price); b.sleep(10);
        ItemStack left = b.player().getInventory().getItemInMainHand();
        if (left.getType().isAir()) { mark("pazarzamani"); mem.event("pazar", Talk.item(it.getAmount(), it.getType())); }
    }
    /** Kendine lazim olandan fazla elmas, demir, altin. */
    private boolean spare(ItemStack it, Map<Material, Integer> seen) { return switch (it.getType()) { case DIAMOND -> geared() && seen.get(Material.DIAMOND) > 12; case IRON_INGOT -> geared() && seen.get(Material.IRON_INGOT) > 40; default -> false; }; }

    // ======================= yemek =======================
    private int foodStock() { return hands.count(m -> Hands.food(m) > 1); }
    private void getFood() {
        LivingEntity a = animal(28);
        if (a != null) { for (int i = 0; i < 3 && a != null; i++) { kill(a); collect(6, 5); a = animal(20); } smelt(); return; }
        if (buy(Material.COOKED_BEEF, 8) || buy(Material.BREAD, 8)) return;
        double k = rnd.nextDouble() * 6.28; travel((int) (me.getX() + Math.cos(k) * 70), (int) (me.getZ() + Math.sin(k) * 70), 8, 50);
        a = animal(32); if (a == null) throw give("hayvan yok");
        kill(a); collect(6, 5); smelt();
    }
    private LivingEntity animal(int r) {
        return b.until(() -> {
            LivingEntity best = null; double bd = 1e9;
            for (Animal a : me.level().getEntitiesOfClass(Animal.class, me.getBoundingBox().inflate(r, 10, r))) {
                if (a.isBaby() || a.isLeashed() || a.hasCustomName() || a instanceof net.minecraft.world.entity.TamableAnimal t && t.isTame() || !mayDig(a.blockPosition())) continue;
                String n = a.getBukkitEntity().getType().name();
                if (!Set.of("COW", "PIG", "SHEEP", "CHICKEN", "RABBIT").contains(n)) continue;
                double d = a.distanceToSqr(me); if (d < bd) { bd = d; best = a; }
            }
            return Optional.ofNullable(best);
        }).orElse(null);
    }
    /** Hedefe yaklasip olene kadar vurur. */
    private boolean kill(LivingEntity e) {
        long end = System.currentTimeMillis() + 40_000;
        b.main(hands::weapon);
        while (e.isAlive() && System.currentTimeMillis() < end) {
            if (e.distanceTo(me) > 2.6 && !go(Nav.near(e.blockPosition(), 1.8), false, false, 10)) return false;
            int[] t = {40};
            b.until(() -> {
                if (!e.isAlive() || --t[0] <= 0 || e.distanceTo(me) > 3.4) return true;
                me.look(new Vec3(e.getX(), e.getY() + e.getBbHeight() * 0.6, e.getZ()));
                if (e.distanceTo(me) > 2) me.toward(e.getX(), e.getZ(), 1);
                if (me.onGround() && me.horizontalCollision) me.jump = true;
                if (hands.charged() && me.facing(25) && me.isWithinEntityInteractionRange(e.getBoundingBox(), 0)) { hands.hit(e); return true; }
                return null;
            });
        }
        return !e.isAlive();
    }

    private void hunt() {
        if (tier("SWORD") == 0 && !upgrade("SWORD")) throw give("kilic yok");
        long end = System.currentTimeMillis() + (3 + rnd.nextInt(5)) * 60_000L, k0 = mem.stat("yaratik"); int bad = 0;
        while (System.currentTimeMillis() < end && bad < 4 && b.hp() > 0.35 && hands.free() > 2) { // asil dovusme reflekste
            double a = rnd.nextDouble() * 6.28; int r = 20 + rnd.nextInt(35), x = mem.home ? mem.hx : (int) me.getX(), z = mem.home ? mem.hz : (int) me.getZ();
            if (!travel((int) (x + Math.cos(a) * r), (int) (z + Math.sin(a) * r), 6, 40)) bad++;
            collect(8, 5); b.sleep(20);
        }
        long n = mem.stat("yaratik") - k0; if (n > 2) mem.event("av", "" + n);
    }

    // ======================= balik =======================
    private void fish() {
        still = true;
        if (hands.count(Material.FISHING_ROD) == 0 && !craft.make(Material.FISHING_ROD, 1)) { if (hands.count(Material.STRING) >= 2 || !buy(Material.FISHING_ROD, 1) && !(buy(Material.STRING, 2) && craft.make(Material.FISHING_ROD, 1))) throw give("olta yok"); }
        BlockPos w = water(40); if (w == null) throw give("su yok");
        if (!go(Nav.near(w, 4), true, false, 60)) throw give("suya gidilemedi");
        long end = System.currentTimeMillis() + (3 + rnd.nextInt(5)) * 60_000L; int got = 0, miss = 0;
        while (System.currentTimeMillis() < end && miss < 5 && hands.free() > 1 && hands.count(Material.FISHING_ROD) > 0) {
            BlockPos t = water(8); if (t == null) break;
            Vec3 aim = Vec3.atCenterOf(t).add(rnd.nextDouble() - 0.5, 1.2, rnd.nextDouble() - 0.5);
            b.main(() -> hands.hold(Material.FISHING_ROD)); b.until(new Repeat(14, () -> me.look(aim)));
            biting = false;
            b.main(() -> { if (me.fishing == null) cast(); });
            int[] n = {20 * 45};
            boolean hit = b.until(() -> { me.look(aim); if (me.fishing == null) return false; if (biting) return true; return --n[0] <= 0 ? Boolean.FALSE : null; });
            if (hit) { b.sleep(4 + rnd.nextInt(8)); b.main(this::cast); got++; mem.add("balik", 1); miss = 0; } else { b.main(() -> { if (me.fishing != null) cast(); }); miss++; }
            b.sleep(15 + rnd.nextInt(30));
        }
        if (got > 2) mem.event("balik", "" + got);
        smelt();
    }
    private void cast() { me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND); b.player().swingMainHand(); }
    /** Yakindaki acik su yuzeyi. */
    private BlockPos water(int r) {
        BlockPos a = b.at(), best = null; double bd = 1e9;
        for (int dx = -r; dx <= r; dx += r > 10 ? 2 : 1) for (int dz = -r; dz <= r; dz += r > 10 ? 2 : 1) {
            var ch = me.level().getChunkIfLoaded(a.getX() + dx >> 4, a.getZ() + dz >> 4); if (ch == null) continue;
            int x = a.getX() + dx, z = a.getZ() + dz, y = ch.getHeight(Heightmap.Types.MOTION_BLOCKING, x & 15, z & 15);
            if ((nav.view.cell(x, y, z) & Cells.WATER) == 0 || (nav.view.cell(x, y - 1, z) & Cells.WATER) == 0 || (nav.view.cell(x + 1, y, z) & Cells.WATER) == 0 || (nav.view.cell(x, y, z + 1) & Cells.WATER) == 0) continue;
            double d = dx * dx + dz * dz + (y - a.getY()) * (y - a.getY()) * 2.0; if (d < bd && (r > 10 || d > 9)) { bd = d; best = new BlockPos(x, y, z); }
        }
        return best;
    }

    // ======================= yurt =======================
    /** Ev yeri bulamiyorsa israr etmez: ikinci denemeden sonra /rtp atip orada yer arar, uygun yeri bulunca /sethome yapar. */
    private int noSite;
    private void settle() {
        try { settle0(); noSite = 0; } catch (Bot.GiveUp g) { if (!g.cut || b.stuck) noSite++; throw g; }
    }
    private void settle0() {
        BlockPos first = null;
        // cevresinden biri yerlesmisse onun yanina; kralligi olan kendi bolgesini secer
        Realm.K k = kingdom();
        if (k != null && k.center() != null) { cmd("krallik merkez"); b.sleep(100); }
        else if (noSite >= 1 && rtp(true)) {
            b.sleep(40); int id = b.plugin.province(b); if (realm.owner(id) != null || realm.boss(id) || who.king() && realm.homes(id)) throw give("burasi baskasinin");
        }
        else if (who.king()) {
            int id = b.plugin.freeProvince(b); if (id < 0) throw give("bos bolge yok");
            if (!travel(realm.cx(id), realm.cz(id), 90, 420) && b.plugin.province(b) != id) throw give("bolgeye varilamadi");
        } else if (realm.owner(b.plugin.province(b)) == null && !realm.boss(b.plugin.province(b)) && nav.view.ground(b.at().getX(), b.at().getZ()) <= b.at().getY() + 3 && (first = site(12, 12, 0, 40)) != null) { } // burasi uygunsa bosuna yurumez
        else { // dogdugu yerin yakininda bir yere yerlesir
            Location sp = loc(); double a = rnd.nextDouble() * 6.28, r = 110 + rnd.nextInt(150);
            if (who.like("gezi") > 1.1 && rnd.nextInt(2) == 0 && rtp()) { // gezgin olan uzaga yerlesir
                b.sleep(40); int id = b.plugin.province(b); if (realm.owner(id) != null || realm.boss(id)) throw give("burasi baskasinin");
            } else if (!travel((int) (sp.getX() + Math.cos(a) * r), (int) (sp.getZ() + Math.sin(a) * r), 25, 150)) b.plugin.debug(b, "yerlesim noktasina tam varamadi");
        }
        BlockPos s = first; for (int i = 0; i < 6 && s == null; i++) { s = site(12, 12, 4, 34 + i * 6); if (s == null) { double a = rnd.nextDouble() * 6.28; travel((int) (me.getX() + Math.cos(a) * 60), (int) (me.getZ() + Math.sin(a) * 60), 8, 45); } }
        if (s == null || !near(s.offset(6, 1, 6), 4)) throw give("ev yeri yok");
        b.main(() -> { mem.hx = b.at().getX(); mem.hy = b.at().getY(); mem.hz = b.at().getZ(); mem.home = true; });
        cmd("sethome ev"); homeOk = true; dropCamp(); mem.event("yurt", ""); mem.save();
        if (who.king() && kingdom() == null) b.main(() -> b.plugin.support(b));
    }

    /** Evin cevresinde w x d duz, kuru, bos bir yer; donus: zemin blogu yuksekliginde alt kose. */
    private BlockPos site(int w, int d, int from, int to) {
        BlockPos c = mem.home ? new BlockPos(mem.hx, mem.hy, mem.hz) : b.at(), best = null; double bs = 1e9; int prov = b.plugin.province(b);
        Location l = loc();
        for (int i = 0; i < 260; i++) {
            double a = rnd.nextDouble() * 6.28, r = from + rnd.nextDouble() * (to - from);
            int x = (int) (c.getX() + Math.cos(a) * r) - w / 2, z = (int) (c.getZ() + Math.sin(a) * r) - d / 2;
            int lo = 999, hi = -999; boolean ok = true; List<Integer> hs = new ArrayList<>(); int trees = 0;
            for (int dx = -1; dx <= w && ok; dx += 2) for (int dz = -1; dz <= d && ok; dz += 2) {
                int g = nav.view.ground(x + dx, z + dz); if (g == Integer.MIN_VALUE) { ok = false; break; }
                BlockState s = nav.view.state(x + dx, g - 1, z + dz); if (!s.getFluidState().isEmpty() || !Cells.natural(s)) { ok = false; break; }
                if (Cells.log(nav.view.state(x + dx, g + 1, z + dz))) trees++;
                lo = Math.min(lo, g); hi = Math.max(hi, g); hs.add(g);
                if (hi - lo > (w * d > 200 ? 5 : 4)) ok = false;
            }
            if (!ok || b.plugin.overlaps(x - 2, z - 2, w + 4, d + 4)) continue;
            l.setX(x + w / 2.0); l.setZ(z + d / 2.0); int pr = realm.province(l); if (mem.home && pr != prov && kingdom() != null) { Realm.K o = realm.owner(pr); if (o == null || !o.members().contains(who.id)) continue; }
            if (realm.boss(pr)) continue;
            Realm.K o = realm.owner(pr); if (o != null && !o.members().contains(who.id)) continue;
            double sc = (hi - lo) * 3 + trees * 7 + r * 0.12 + rnd.nextDouble() * 2;
            if (sc < bs) { Collections.sort(hs); bs = sc; best = new BlockPos(x, hs.get(hs.size() / 2) - 1, z); }
        }
        return best;
    }

    // ======================= insaat =======================
    private Memory.Work work(String kind) { for (Memory.Work w : mem.works) if (w.kind().equals(kind) && w.done() && here(w)) return w; return null; }
    /** Yapi su anki yurdumda mi (kralliga katilinca tasinilir, eskisi durur). */
    private boolean here(Memory.Work w) { return mem.home && Math.hypot(w.x() - mem.hx, w.z() - mem.hz) < 170; }
    private String woodHere() {
        Map<String, Integer> n = new HashMap<>();
        for (int i = 0; i < 36; i++) { ItemStack it = hands.inv().getItem(i); if (it != null && log(it.getType()) && it.getType().name().endsWith("_LOG")) n.merge(it.getType().name().replace("_LOG", ""), it.getAmount(), Integer::sum); }
        String best = n.entrySet().stream().max(Map.Entry.comparingByValue()).map(Map.Entry::getKey).orElse("OAK");
        return Set.of("OAK", "SPRUCE", "BIRCH", "JUNGLE", "ACACIA", "DARK_OAK", "MANGROVE", "CHERRY", "PALE_OAK").contains(best) ? best : "OAK";
    }

    private String choose() {
        List<String> done = new ArrayList<>(); for (Memory.Work w : mem.works) if (w.done() && here(w)) done.add(w.kind());
        if (!done.contains("ev")) return "ev";
        if (!done.contains("ciftlik") && rnd.nextInt(3) > 0) return "ciftlik";
        Realm.K k = kingdom(); boolean king = k != null && k.leads(who.id);
        List<String> c = new ArrayList<>();
        for (String x : Plans.ALL) {
            int w = switch (x) { case "ev" -> 3; case "ciftlik" -> done.contains(x) ? 0 : 3; case "sur", "kale" -> king && done.size() > 2 ? 4 : 0; case "arma" -> k != null ? 3 : 0; case "gemi", "degirmen", "fener", "piramit" -> done.size() > 3 ? 1 : 0; default -> 2; };
            if (done.contains(x)) w = Math.max(x.equals("ev") ? 1 : 0, w - 1);
            for (int i = 0; i < w; i++) c.add(x);
        }
        return c.get(rnd.nextInt(c.size()));
    }

    private void buildJob() {
        if (!mem.home) return;
        if (dist(mem.hx, mem.hz) > 45 || Math.abs(me.getY() - mem.hy) > 20) if (!goHome()) throw give("eve donulemedi");
        Memory.Work w = null; for (Memory.Work x : mem.works) if (!x.done() && here(x)) w = x;
        if (w == null) {
            if (logs() < 12) chopSome(28);
            String kind = want != null && Plans.ALL.contains(want) ? want : choose(); long seed = rnd.nextLong() >>> 16; String wood = woodHere();
            Realm.K k = kingdom();
            Plans p = b.until(() -> Plans.make(kind, seed, who.taste, wood, k == null ? null : k.tag()));
            BlockPos s = null; for (int r = 40; r <= 100 && s == null; r += 20) s = site(p.w, p.d, 7, r);
            if (s == null) throw give(kind + " icin yer yok");
            w = new Memory.Work(kind, s.getX(), s.getY(), s.getZ(), p.w, p.d, seed, wood + (k == null ? "" : ":" + k.tag()), false, System.currentTimeMillis());
            Memory.Work fw = w; b.main(() -> { mem.works.add(fw); mem.save(); });
            b.plugin.talk.moment(b, "basladi:" + kind);
        }
        raise(w);
    }

    private void raise(Memory.Work w) {
        String[] wt = w.wood().split(":");
        Plans p = b.until(() -> Plans.make(w.kind(), w.seed(), who.taste, wt[0], wt.length > 1 && !wt[1].startsWith("~") ? wt[1] : null));
        plan = p; wood = wt[0]; for (String x : wt) if (x.startsWith("~" + wt[0] + "_PLANKS>")) wood = x.substring(x.indexOf('>') + 1).replace("_PLANKS", ""); origin = new BlockPos(w.x(), w.y(), w.z());
        subs.clear(); Map<Material, Material> sub = subs; for (String x : wt) if (x.startsWith("~")) { String[] y = x.substring(1).split(">"); sub.put(Material.valueOf(y[0]), Material.valueOf(y[1])); }
        List<Plans.Cell> all = swapped(p, sub); needed(all);
        b.doing = "insaat:" + w.kind(); breach = 0;
        if (!toSite()) throw give("insaat alanina gidilemedi");
        Map<Plans.Cell, Integer> fails = new HashMap<>(); Map<BlockPos, Integer> times = new HashMap<>(); boolean tried = false; long end = System.currentTimeMillis() + 32 * 60_000L; int noStuff = 0, n1 = 0, n2 = 0; long ticks1 = 0;
        for (int x = -3; x < p.w + 3; x++) for (int z = -3; z < p.d + 3; z++) { // arsadaki agaclar once kesilir, yapraklar kendiliginden dokulur
            int g = nav.view.ground(origin.getX() + x, origin.getZ() + z); if (g == Integer.MIN_VALUE) continue;
            for (int y = Math.min(g, origin.getY() + 1); y < origin.getY() + 6; y++) { BlockPos q = new BlockPos(origin.getX() + x, y, origin.getZ() + z); BlockState s0 = at(q); if (Cells.log(s0) && !built(q) && at(q.below()).is(BlockTags.DIRT)) { chop(q); break; } }
        }
        lightUp();
        dry(p);
        while (System.currentTimeMillis() < end) {
            Plans.Cell c = nextCell(all, fails);
            if (c == null) { tried = true; break; }
            BlockPos at = origin.offset(c.x, c.y, c.z);
            long t0 = me.level().getGameTime(); int r = work(c, at, all); n1++; if (r == 1) n2++; ticks1 += me.level().getGameTime() - t0;
            if (r != 1 && b.plugin.debugging() || n1 % 40 == 0) b.plugin.debug(b, "insaat " + w.kind() + " " + n2 + "/" + n1 + " ort " + ticks1 / n1 + " tik; " + r + " " + c.m + "@" + c.x + "," + c.y + "," + c.z + " su an " + at(at).getBlock() + " why=" + why + " " + hands.err);
            if (r == 1 && times.merge(at, 1, Integer::sum) > 2) fails.put(c, 9); // konuyor ama durmuyor: ayni yeri bir daha ugrasma
            else if (r == 0 || r == 1 && !done(c)) fails.merge(c, 1, Integer::sum);
            else if (r < 0) { // bulunamadi: elde edilebilir bir seyle degistir ve unutma
                Material alt = Plans.fallback(c.m, wood);
                if (alt == null && (woodPart(c.m) || log(c.m))) { // bu agactan yok: cevrede ne varsa onunla devam
                    String old = wood; wood = null; try { chopSome(logs() + 10); } catch (Bot.GiveUp g) { if (g.cut) throw g; } String nw = woodHere(); wood = old;
                    if (!nw.equals(old)) { for (String part : new String[]{"PLANKS", "LOG", "STAIRS", "SLAB", "FENCE", "FENCE_GATE", "DOOR", "LEAVES"}) { Material x = Material.matchMaterial(old + "_" + part), y = Material.matchMaterial(nw + "_" + part); if (x != null && y != null) sub.put(x, y); } alt = sub.get(c.m); wood = nw; }
                }
                if (alt == null && !woodPart(c.m) && !log(c.m) && c.m != Material.COBBLESTONE) alt = Material.AIR; // olmazsa olmaz degil
                if (++noStuff > 18 || alt == null || alt == c.m) { if (noStuff > 3) throw give("malzeme yok: " + c.m); fails.merge(c, 1, Integer::sum); continue; }
                if (alt == Material.TORCH && c.face == Direction.DOWN) alt = Material.AIR; // tavandan mesale sarkmaz
                b.plugin.debug(b, c.m + " yerine " + alt); sub.put(c.m, alt); all = swapped(p, sub); needed(all); fails.clear();
                StringBuilder ws = new StringBuilder(wt[0]); for (int i = 1; i < wt.length; i++) if (!wt[i].startsWith("~")) ws.append(":").append(wt[i]); for (var e : sub.entrySet()) ws.append(":~").append(e.getKey()).append(">").append(e.getValue());
                b.main(() -> { for (int i = 0; i < mem.works.size(); i++) { Memory.Work o = mem.works.get(i); if (o.seed() == w.seed()) mem.works.set(i, new Memory.Work(o.kind(), o.x(), o.y(), o.z(), o.w(), o.d(), o.seed(), ws.toString(), o.done(), o.at())); } mem.save(); });
            }
            if (rnd.nextInt(90) == 0) { if (rnd.nextBoolean()) lookAround(20 + rnd.nextInt(30)); else { BlockPos mid = origin.offset(p.w / 2, Math.min(4, p.h / 2), p.d / 2); b.until(new Repeat(30 + rnd.nextInt(40), () -> me.look(mid))); } }
            if (hands.free() < 2) sell();
        }
        int left = 0; for (Plans.Cell c : all) if (!done(c) && !(tried && (c.m == Material.FARMLAND || c.m == Material.WHEAT))) left++;
        clearScaffold();
        if (left > Math.max(6, all.size() / (tried ? 8 : 12))) throw give(w.kind() + " yarim, kalan " + left);
        b.main(() -> { for (int i = 0; i < mem.works.size(); i++) { Memory.Work o = mem.works.get(i); if (o.seed() == w.seed()) mem.works.set(i, new Memory.Work(w.kind(), w.x(), w.y(), w.z(), p.w, p.d, w.seed(), o.wood(), true, System.currentTimeMillis())); } mem.event("yapti", w.kind()); mem.add("yapi", 1); mem.save(); });
        plan = null;
        near(origin.offset(p.w / 2, 1, -4), 4); BlockPos mid = origin.offset(p.w / 2, Math.min(4, p.h / 2), p.d / 2); b.until(new Repeat(50, () -> me.look(mid)));
        b.plugin.talk.moment(b, "bitti:" + w.kind());
    }

    /** Arsanin cevresine mesale diker: karanlikta dibinde yaratik dogmasin. */
    private void lightUp() {
        if (hands.count(Material.TORCH) < 16) buy(Material.TORCH, 24);
        int cx = origin.getX() + plan.w / 2, cz = origin.getZ() + plan.d / 2, rx = plan.w / 2 + 4, rz = plan.d / 2 + 4, bad = 0;
        for (int ring = 0; ring < 2; ring++) for (int dx = -rx - ring * 7; dx <= rx + ring * 7; dx += 7) for (int dz = -rz - ring * 7; dz <= rz + ring * 7; dz += 7) {
            if (Math.max(Math.abs(dx) - rx, Math.abs(dz) - rz) < ring * 7 - 6 || ring == 0 && Math.abs(dx) < plan.w / 2 + 1 && Math.abs(dz) < plan.d / 2 + 1) continue;
            if (hands.count(Material.TORCH) < 3 || bad > 4) return;
            int x = cx + dx, z = cz + dz, y = nav.view.ground(x, z); if (y == Integer.MIN_VALUE || Math.abs(y - origin.getY()) > 7) continue;
            BlockPos p = new BlockPos(x, y, z); if (inPlan(p) || !at(p).isAir() || !Cells.natural(at(p.below())) || !mayDig(p) || (nav.view.cell(p.below()) & Cells.FLOOR) == 0) continue;
            if (me.level().getBrightness(net.minecraft.world.level.LightLayer.BLOCK, p) > 5) continue;
            if (!go(Nav.reach(p), true, false, 15) || !place(p, Material.TORCH, Direction.UP, false, Float.NaN)) bad++;
        }
    }

    private volatile List<Plans.Cell> need = List.of(); private volatile Map<BlockPos, Plans.Cell> needAt = Map.of(); private final Map<Material, Material> subs = new java.util.concurrent.ConcurrentHashMap<>();
    private void needed(List<Plans.Cell> l) { Map<BlockPos, Plans.Cell> m = new HashMap<>(); for (Plans.Cell c : l) m.put(origin.offset(c.x, c.y, c.z), c); need = l; needAt = m; }
    private static List<Plans.Cell> swapped(Plans p, Map<Material, Material> sub) {
        List<Plans.Cell> l = new ArrayList<>(p.cells.size());
        for (Plans.Cell c : p.cells.values()) { Material m = c.m; for (int i = 0; i < 4 && sub.containsKey(m); i++) m = sub.get(m); l.add(m == c.m ? c : new Plans.Cell(c.x, c.y, c.z, m, c.face, c.top, c.yaw, c.late)); }
        return l;
    }

    /** Agac turu disinda ne oldugu: OAK_PLANKS ve JUNGLE_PLANKS ayni sayilir. */
    private static String woodKind(Material m) {
        if (!woodPart(m) && !log(m)) return null;
        return m.name().replace("STRIPPED_", "").replaceFirst("^(OAK|SPRUCE|BIRCH|JUNGLE|ACACIA|DARK_OAK|MANGROVE|CHERRY|PALE_OAK|BAMBOO|CRIMSON|WARPED)_", "");
    }
    private boolean done(Plans.Cell c) {
        BlockState s = at(origin.offset(c.x, c.y, c.z));
        if (c.m == Material.STRUCTURE_VOID) return true;
        // malzeme yolda degistiyse once konanlar kalir: kendi duvarini sokup yeniden ormez
        Material is = org.bukkit.craftbukkit.block.CraftBlockType.minecraftToBukkit(s.getBlock()); Plans.Cell o = plan.first(c.x, c.y, c.z);
        if (!s.isAir() && o != null && o.m != c.m) { Material x = o.m; for (int i = 0; i < 5 && x != null; i++, x = subs.get(x)) if (x != Material.AIR && is == x) return true; }
        if (woodKind(c.m) != null && woodKind(c.m).equals(woodKind(is))) return true;
        if (c.m == Material.AIR && !s.getFluidState().isEmpty()) return true; // su kazilmaz, sonsuza dek ugrasmasin
        if (c.m == Material.AIR) return (Cells.of(s) & Cells.PASS) != 0 && !Cells.log(s);
        if (c.m == Material.WATER) return s.is(Blocks.WATER);
        if (c.m == Material.WHEAT) return s.is(Blocks.WHEAT);
        Material m = org.bukkit.craftbukkit.block.CraftBlockType.minecraftToBukkit(s.getBlock());
        if (c.m == Material.FARMLAND) return m == Material.FARMLAND;
        if (c.m == Material.TORCH || c.m == Material.GRASS_BLOCK) return m == c.m || m == Material.WALL_TORCH || c.m == Material.GRASS_BLOCK && m == Material.DIRT;
        return m == c.m;
    }

    /** Siradaki hucre: once alttakiler, sonra bana yakin olanlar; asili seyler en son. */
    private Plans.Cell nextCell(List<Plans.Cell> all, Map<Plans.Cell, Integer> fails) {
        Plans.Cell best = null; double bs = 1e18; boolean junk = false;
        for (Plans.Cell c : all) {
            int f = fails.getOrDefault(c, 0); if (f > 3 || done(c)) continue;
            BlockPos p = origin.offset(c.x, c.y, c.z);
            double layer = c.m == Material.AIR ? -1000 - c.y * 30.0 : c.late > 1 ? 4000 + c.late * 400 + c.y * 5 : c.y * 100.0;
            if (c.m != Material.AIR && c.m != Material.WATER && c.m != Material.FARMLAND && hands.support(p) == null) layer += 900;
            if (c.m == Material.WHEAT && at(p.below()).is(Blocks.FARMLAND)) layer = -50; // ekili toprak susuz da bozulmaz
            double s = layer + f * 1500 + Math.sqrt(p.distToCenterSqr(me.getX(), me.getY() + 1, me.getZ())) * 6;
            if (s < bs) { bs = s; best = c; }
        }
        return best;
    }

    /** 1: oldu, 0: olmadi, -1: malzeme yok. */
    private int work(Plans.Cell c, BlockPos p, List<Plans.Cell> all) {
        BlockState now = at(p);
        if (c.m == Material.FARMLAND) {
            if (hands.count(m -> m.name().endsWith("_HOE")) == 0 && !upgrade("HOE")) { if (hands.count(Material.COBBLESTONE) < 2) gatherStone(4); if (logs() < 2) chopSome(3); if (!upgrade("HOE")) return -1; }
            if (!now.is(BlockTags.DIRT) && !now.is(Blocks.GRASS_BLOCK)) { if (!now.canBeReplaced() && !mine(p)) return no(1); if (obtain(Material.DIRT, 1) && go(Nav.reach(p), true, true, 20)) place(p, Material.DIRT, null, false, Float.NaN); }
            BlockState up = at(p.above()); if (!up.isAir() && !mine(p.above())) return no(2);
            if (!go(Nav.reach(p), true, false, 20)) return no(3);
            return useOn(p, i -> i.getType().name().endsWith("_HOE")) && at(p).is(Blocks.FARMLAND) ? 1 : no(99);
        }
        if (c.m == Material.WHEAT) { if (hands.count(Material.WHEAT_SEEDS) == 0 && !seeds()) return -1; if (!go(Nav.reach(p), false, false, 20)) return no(4); return useOn(p.below(), i -> i.getType() == Material.WHEAT_SEEDS) && at(p).is(Blocks.WHEAT) ? 1 : no(99); }
        // yanlis blok varsa once kir
        if (!now.canBeReplaced() || c.m == Material.AIR || !now.isAir() && now.getFluidState().isEmpty() && c.m != Material.AIR && !now.canBeReplaced()) {
            if (!now.isAir() && !Cells.natural(now) && !scaffold.contains(p) && Cells.of(now) != 0 && !b.plugin.mine(p, mem)) return no(5);
            if (!mine(p)) return no(6);
            if (c.m == Material.AIR) return 1;
        }
        if (c.m == Material.WATER) { if (hands.count(Material.WATER_BUCKET) == 0 && !fillBucket()) return -1; if (!go(Nav.reach(p), true, true, 20)) return no(7); return pour(p) ? 1 : no(99); }
        Material put = c.m == Material.GRASS_BLOCK ? Material.DIRT : c.m;
        if (hands.count(put) == 0 && woodKind(put) != null) { // birkac parca icin uzaga gitmez, elindeki baska agaci kullanir
            String k = woodKind(put); int n = 0; for (Plans.Cell x : all) if (x.m == c.m && !done(x)) n++;
            int s = n > 16 ? -1 : hands.find(i -> k.equals(woodKind(i.getType()))); String w = woodHere(); Material o = Material.matchMaterial(w + "_" + k), lg = Material.matchMaterial(w + "_LOG");
            if (s >= 0) put = hands.inv().getItem(s).getType();
            else if (n <= 16 && o != null && o != put && hands.count(lg) > 0 && craft.make(o, n)) put = o;
        }
        if (hands.count(put) == 0) { int n = 0; for (Plans.Cell x : all) if (x.m == c.m && !done(x)) n++; if (!obtain(put, n)) return -1; if (!toSite()) return no(8); }
        if (me.getBoundingBox().intersects(new net.minecraft.world.phys.AABB(p))) go(standFor(p), true, true, 12);
        else if (!hands.reach(p)) if (!go(standFor(p), true, true, 25)) return no(9);
        if (hands.support(p) == null) { // bosluga: gecici destek yerine sirayi beklesin, son carede iskele
            BlockPos under = p.below(); int s = hands.find(i -> Nav.junk(i.getType()));
            if (s < 0 || !place(under, hands.inv().getItem(s).getType(), null, false, Float.NaN)) return no(10);
            scaffold.add(under);
        }
        if (!place(p, put, c.face, c.top, c.yaw) || !done(c)) return no(99);
        scaffold.remove(p); return 1;
    }
    private boolean toSite() {
        BlockPos c = origin.offset(plan.w / 2, 1, plan.d / 2); double r = Math.max(plan.w, plan.d) / 2.0 + 4;
        if (Math.abs(me.getY() - origin.getY()) < 9 && near(c, r)) return true;
        return goHome() && near(c, r);
    }
    private int why; private int no(int k) { why = k; return 0; }
    private Nav.Goal standFor(BlockPos p) {
        Nav.Goal r = Nav.reach(p);
        return new Nav.Goal() { public boolean at(int x, int y, int z) { return r.at(x, y, z) && y >= p.getY() - 3; } public double h(int x, int y, int z) { return r.h(x, y, z); } };
    }
    private boolean useOn(BlockPos p, Predicate<ItemStack> f) {
        int[] t = {30};
        return b.until(() -> {
            int s = hands.find(f); if (s < 0 || --t[0] < 0) return false;
            hands.hold(s); Vec3 top = Vec3.atCenterOf(p).add(0, 0.5, 0); me.look(top); if (!me.facing(20)) return null;
            var hit = new net.minecraft.world.phys.BlockHitResult(top, Direction.UP, p, false);
            boolean sh = me.isShiftKeyDown(); me.setShiftKeyDown(sh || b.player().getInventory().getItemInMainHand().getType().name().endsWith("_HOE")); // solda kalkan varken capa ancak egilince calisir
            var r = me.gameMode.useItemOn(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND, hit);
            me.setShiftKeyDown(sh);
            if (!r.consumesAction()) { me.setXRot(90); me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND); }
            b.player().swingMainHand(); return true;
        });
    }
    /** Kovayi tam p cukuruna bosaltir; cukuru goremiyorsa hic bosaltmaz (tarlayi su basmasin). */
    private boolean pour(BlockPos p) {
        int[] t = {30};
        b.until(() -> {
            int s = hands.find(i -> i.getType() == Material.WATER_BUCKET); if (s < 0 || --t[0] < 0) return false;
            hands.hold(s); Vec3 eye = me.getEyePosition(), to = Vec3.atBottomCenterOf(p).add(0, 0.02, 0); me.look(to); if (!me.facing(12)) return null;
            var h = me.level().clip(new net.minecraft.world.level.ClipContext(eye, eye.add(to.subtract(eye).scale(1.05)), net.minecraft.world.level.ClipContext.Block.OUTLINE, net.minecraft.world.level.ClipContext.Fluid.NONE, me));
            if (h.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || !h.getBlockPos().relative(h.getDirection()).equals(p)) return t[0] < 10 ? Boolean.FALSE : null;
            Vec3 d = to.subtract(eye); me.setYRot((float) Math.toDegrees(Math.atan2(-d.x, d.z))); me.setXRot((float) -Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))));
            me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND); b.player().swingMainHand(); return true;
        });
        return at(p).is(Blocks.WATER);
    }
    /** Yanlis yere dokulmus su kaynagini toprakla kapatir; toprak sonra iskele gibi sokulur. Deniz kenarina karismaz. */
    private void dry(Plans p) {
        List<BlockPos> l = new ArrayList<>();
        for (Plans.Cell c : p.cells.values()) { BlockPos q = origin.offset(c.x, c.y, c.z); if (c.y >= 1 && c.m != Material.WATER && at(q).is(Blocks.WATER) && at(q).getFluidState().isSource()) l.add(q); }
        if (l.isEmpty() || l.size() > 6) return;
        for (BlockPos q : l) { Material m = hands.count(Material.DIRT) > 0 ? Material.DIRT : Material.COBBLESTONE; if (hands.count(m) == 0 && !obtain(Material.DIRT, 4)) return; if (go(Nav.reach(q), true, true, 20) && place(q, m, null, false, Float.NaN)) scaffold.add(q); }
        b.sleep(60);
    }
    private boolean seeds() {
        for (int i = 0; i < 25 && hands.count(Material.WHEAT_SEEDS) < 12; i++) {
            BlockPos a = b.at(), best = null; double bd = 1e9;
            for (int dx = -14; dx <= 14; dx++) for (int dz = -14; dz <= 14; dz++) { int g = nav.view.ground(a.getX() + dx, a.getZ() + dz); if (g == Integer.MIN_VALUE) continue; BlockState s = nav.view.state(a.getX() + dx, g, a.getZ() + dz); if (s != null && (s.is(Blocks.SHORT_GRASS) || s.is(Blocks.TALL_GRASS))) { double d = dx * dx + dz * dz; if (d < bd) { bd = d; best = new BlockPos(a.getX() + dx, g, a.getZ() + dz); } } }
            if (best == null || !mine(best)) break;
            if (i % 4 == 3) collect(5, 4);
        }
        collect(6, 4);
        return hands.count(Material.WHEAT_SEEDS) > 0;
    }

    /** Malzemeyi kendisi edinir: keser, kazar, eritir, uretir. Insaat malzemesi dukkandan alinmaz. */
    private boolean obtain(Material m, int need) {
        if (hands.count(m) >= 1) return true;
        String s = m.name(); int n = Math.max(1, need); Plans keep = plan; List<BlockPos> sc = new ArrayList<>(scaffold); scaffold.clear(); // yapinin iskelesi yolda sokulmesin
        b.plugin.debug(b, "topluyor: " + m + " x" + need);
        try {
            if (fetch(m, n)) return true;
            if (s.endsWith("_LOG")) { chopSome(logs() + Math.min(n, 48)); return hands.count(m) > 0; }
            if (woodPart(m)) {
                double per = s.endsWith("_PLANKS") ? 4 : s.endsWith("_SLAB") ? 8 : s.endsWith("_STAIRS") ? 2.6 : s.endsWith("_DOOR") ? 2 : 2; int logs = (int) Math.ceil(Math.min(n, 128) / per) + 1;
                if (logs() < logs && hands.count(Tag.PLANKS::isTagged) < n) chopSome(Math.min(56, logs));
                craft.make(m, Math.min(n, 128)); if (hands.count(m) > 0) return true;
                chopSome(logs() + 6); return craft.make(m, 1);
            }
            switch (m) {
                case COBBLESTONE -> { gatherStone(Math.min(n, 110)); return hands.count(m) > 0; }
                case DIRT -> { return gather(m, x -> x.is(Blocks.GRASS_BLOCK) || x.is(Blocks.DIRT), Math.min(n, 48)); }
                case GRAVEL -> { return gather(m, x -> x.is(Blocks.GRAVEL), Math.min(n, 40)); }
                case SAND -> { return gather(m, x -> x.is(Blocks.SAND), Math.min(n, 48)); }
                case ANDESITE, DIORITE, GRANITE -> { var bl = org.bukkit.craftbukkit.block.CraftBlockType.bukkitToMinecraft(m); return gather(m, x -> x.is(bl), Math.min(n, 48)); }
                case POLISHED_ANDESITE, POLISHED_DIORITE, POLISHED_GRANITE -> { Material raw = Material.valueOf(s.substring(9)); if (hands.count(raw) < 4 && !(obtain(raw, Math.min(n + 4, 64)) && hands.count(raw) >= 4)) return false; craft.make(m, Math.min(n, hands.count(raw) / 4 * 4)); return hands.count(m) > 0; }
                case COARSE_DIRT -> { if (hands.count(Material.DIRT) < 2) obtain(Material.DIRT, 8); if (hands.count(Material.GRAVEL) < 2 && !obtain(Material.GRAVEL, Math.min(n, 16))) return false; return craft.make(m, Math.min(n, 16)); }
                case STONE -> { int k = Math.min(n, 48); if (hands.count(Material.COBBLESTONE) < k) gatherStone(k + 12); bake(Material.COBBLESTONE, k); return hands.count(m) > 0; }
                case STONE_BRICKS, STONE_BRICK_STAIRS, STONE_BRICK_SLAB -> { if (craft.can(m) && craft.make(m, Math.min(n, 16))) return true; int k = Math.min(64, m == Material.STONE_BRICK_STAIRS ? n * 3 / 2 + 6 : n + 4); if (hands.count(Material.STONE) < 4 && !obtain(Material.STONE, k)) return false; craft.make(m, Math.min(n, 48)); return hands.count(m) > 0; }
                case GLASS -> { int k = Math.min(n, 48); if (hands.count(Material.SAND) < k && !obtain(Material.SAND, k)) return false; bake(Material.SAND, Math.min(k, hands.count(Material.SAND))); return hands.count(m) > 0; }
                case GLASS_PANE -> { int k = (Math.min(n, 48) + 15) / 16 * 6; if (hands.count(Material.GLASS) < 6) { if (hands.count(Material.SAND) < k && !obtain(Material.SAND, k)) return false; bake(Material.SAND, Math.min(k, hands.count(Material.SAND))); } return craft.make(m, Math.min(n, hands.count(Material.GLASS) / 6 * 16)) || hands.count(m) > 0; }
                case TORCH -> { if (hands.count(x -> x == Material.COAL || x == Material.CHARCOAL) == 0 && !coal()) return false; if (logs() + hands.count(Tag.PLANKS::isTagged) == 0) chopSome(4); return craft.make(m, Math.min(12, n)) || hands.count(m) > 0; }
                case LANTERN, CHEST, BARREL, CRAFTING_TABLE, CAMPFIRE, FURNACE, LADDER, COBBLESTONE_STAIRS, COBBLESTONE_SLAB -> {
                    int k = Math.min(n, 32); if (craft.can(m)) { craft.make(m, k); return hands.count(m) > 0; }
                    if (m == Material.LANTERN) { if (hands.count(Material.IRON_INGOT) == 0) return false; if (hands.count(Material.TORCH) == 0 && !obtain(Material.TORCH, 8)) return false; }
                    else if (s.startsWith("COBBLE") || m == Material.FURNACE) gatherStone(Math.min(100, m == Material.COBBLESTONE_STAIRS ? k * 3 / 2 + 6 : m == Material.FURNACE ? 8 : k / 2 + 3));
                    else { if (m == Material.CAMPFIRE && hands.count(Material.COAL) == 0 && !coal()) return false; chopSome(logs() + (m == Material.LADDER ? k / 3 + 2 : 5)); }
                    craft.make(m, k); return hands.count(m) > 0;
                }
                case WHITE_WOOL -> { return wool(Math.min(n, 8)); }
                case RED_WOOL, YELLOW_WOOL, BLUE_WOOL -> { if (hands.count(Material.WHITE_WOOL) == 0 && !wool(Math.min(n, 8))) return false; Material f = m == Material.RED_WOOL ? Material.POPPY : m == Material.YELLOW_WOOL ? Material.DANDELION : Material.CORNFLOWER; if (hands.count(f) == 0 && !flower(f, Math.min(n, 6))) return false; craft.make(m, Math.min(n, hands.count(Material.WHITE_WOOL))); return hands.count(m) > 0; }
                case WHITE_BED -> { if (hands.count(Material.WHITE_WOOL) < 3 && !(wool(3) && hands.count(Material.WHITE_WOOL) >= 3)) return false; if (hands.count(Tag.PLANKS::isTagged) < 3 && logs() == 0) chopSome(3); return craft.make(m, 1); }
                case POPPY, DANDELION, AZURE_BLUET, OXEYE_DAISY, CORNFLOWER, ALLIUM, RED_TULIP, PINK_TULIP, FERN -> { return flower(m, Math.min(n, 12)); }
                default -> {
                    if (s.endsWith("_LEAVES")) { if (hands.count(Material.SHEARS) == 0 && !craft.make(Material.SHEARS, 1)) return false; var bl = org.bukkit.craftbukkit.block.CraftBlockType.bukkitToMinecraft(m); return gather(m, x -> x.is(bl), Math.min(n, 60)); }
                    return craft.make(m, 1);
                }
            }
        } catch (Bot.GiveUp g) { if (g.cut) throw g; return hands.count(m) > 0; }
        finally { plan = keep; scaffold.addAll(sc); }
    }
    private static boolean woodPart(Material m) { String s = m.name(); return Tag.PLANKS.isTagged(m) || Tag.WOODEN_SLABS.isTagged(m) || Tag.WOODEN_STAIRS.isTagged(m) || Tag.WOODEN_DOORS.isTagged(m) || Tag.WOODEN_FENCES.isTagged(m) || s.endsWith("_FENCE_GATE"); }

    /** Cevrede acikta duran uygun bloklari kazar; yoksa birkac kez baska yere yurur. */
    private boolean gather(Material want, Predicate<BlockState> src, int n) {
        int start = hands.count(want), dry = 0, bad = 0; Set<BlockPos> skip = new HashSet<>(); BlockPos base = b.at();
        for (int i = 0; i < n * 2 + 20 && hands.count(want) - start < n && hands.free() > 0; i++) {
            BlockPos p = scan(src, i > 0 && dry == 0 ? 7 : 26, skip); if (p == null) p = scan(src, 26, skip);
            if (p == null) { if (hands.count(want) - start >= Math.min(n, 6) || ++dry > 3) break; double a = rnd.nextDouble() * 6.28; travel((int) (base.getX() + Math.cos(a) * 55), (int) (base.getZ() + Math.sin(a) * 55), 8, 40); continue; }
            if (!mine(p)) { skip.add(p); if (++bad > 6) break; } else if (i % 6 == 5) collect(5, 4);
        }
        collect(6, 6); clearScaffold();
        return hands.count(want) > start;
    }
    private BlockPos scan(Predicate<BlockState> src, int r, Set<BlockPos> skip) {
        BlockPos a = b.at(), best = null; double bd = 1e9;
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) for (int dy = -8; dy <= 9; dy++) {
            double d = dx * dx + dz * dz + dy * dy * 2.0; if (d >= bd || dx == 0 && dz == 0 && dy == -1) continue;
            BlockState s = nav.view.state(a.getX() + dx, a.getY() + dy, a.getZ() + dz); if (s == null || !src.test(s)) continue;
            BlockPos p = a.offset(dx, dy, dz);
            if (skip.contains(p) || plan != null && inPlan(p) || !mayDig(p) || !exposed(p) && !s.canBeReplaced() || (nav.view.cell(p.above()) & (Cells.WATER | Cells.LAVA)) != 0) continue;
            bd = d; best = p;
        }
        return best;
    }
    private boolean flower(Material f, int n) { var bl = org.bukkit.craftbukkit.block.CraftBlockType.bukkitToMinecraft(f); return gather(f, x -> x.is(bl), n); }
    private boolean coal() {
        if (gather(Material.COAL, x -> x.is(Blocks.COAL_ORE), 4)) return true;
        if (logs() < 9) chopSome(9); // odun komuru
        Material l = null; for (int i = 0; i < 36; i++) { ItemStack it = hands.inv().getItem(i); if (it != null && log(it.getType()) && (l == null || hands.count(it.getType()) > hands.count(l))) l = it.getType(); }
        if (l != null && hands.count(l) > 4) bake(l, Math.min(6, hands.count(l) / 2));
        return hands.count(Material.CHARCOAL) > 0;
    }
    private boolean wool(int n) {
        for (int i = 0; i < n + 3 && hands.count(Material.WHITE_WOOL) < n; i++) {
            LivingEntity e = b.until(() -> { LivingEntity x = null; double bd = 1e9; for (Animal q : me.level().getEntitiesOfClass(Animal.class, me.getBoundingBox().inflate(40, 14, 40))) if (q.getBukkitEntity() instanceof org.bukkit.entity.Sheep sh && sh.isAdult() && !sh.isSheared() && sh.getColor() == org.bukkit.DyeColor.WHITE && !q.isLeashed() && mayDig(q.blockPosition()) && q.distanceToSqr(me) < bd) { bd = q.distanceToSqr(me); x = q; } return Optional.ofNullable(x); }).orElse(null);
            if (e == null) { if (i > 2) break; double a = rnd.nextDouble() * 6.28; travel((int) (me.getX() + Math.cos(a) * 60), (int) (me.getZ() + Math.sin(a) * 60), 8, 40); continue; }
            kill(e); collect(6, 5);
        }
        return hands.count(Material.WHITE_WOOL) > 0;
    }
    /** Demirden kova yapar, en yakin sudan doldurur. */
    private boolean fillBucket() {
        if (hands.count(Material.BUCKET) == 0 && !craft.make(Material.BUCKET, 1) && !buy(Material.BUCKET, 1)) return false;
        BlockPos w = water(48); if (w == null) w = water(90); BlockPos src = w; if (w == null || !go(Nav.reach(w), true, true, 60)) return false;
        int[] t = {40};
        boolean ok = b.until(() -> { if (hands.count(Material.WATER_BUCKET) > 0) return true; if (--t[0] < 0) return false; hands.hold(Material.BUCKET); me.look(Vec3.atCenterOf(src).add(0, 0.3, 0)); if (!me.facing(8)) return null; me.gameMode.useItem(me, me.level(), me.getMainHandItem(), InteractionHand.MAIN_HAND); b.player().swingMainHand(); return hands.count(Material.WATER_BUCKET) > 0 ? Boolean.TRUE : null; });
        return ok;
    }

    // ======================= tarla =======================
    private void farmWork() {
        Memory.Work w = work("ciftlik"); if (w == null) throw give("tarla yok");
        if (dist(w.x(), w.z()) > 60 && !goHome()) throw give("tarlaya gidilemedi");
        if (!near(new BlockPos(w.x() + w.w() / 2, w.y() + 1, w.z() + 2), 2)) throw give("tarlaya girilemedi");
        int n = 0;
        for (int x = 1; x < w.w() - 1; x++) for (int k = 1; k < w.d() - 1; k++) {
            int z = x % 2 == 0 ? k : w.d() - 1 - k; BlockPos p = new BlockPos(w.x() + x, w.y() + 1, w.z() + z); BlockState s = at(p);
            boolean ripe = s.getBlock() instanceof net.minecraft.world.level.block.CropBlock c && c.isMaxAge(s);
            if (ripe) { if (!go(Nav.reach(p), false, false, 15)) continue; mineOwn(p); n++; s = at(p); }
            if (s.isAir() && at(p.below()).is(Blocks.FARMLAND) && hands.count(Material.WHEAT_SEEDS) > 0 && go(Nav.reach(p), false, false, 15)) useOn(p.below(), i -> i.getType() == Material.WHEAT_SEEDS);
            if (n % 12 == 11) collect(6, 6);
        }
        collect(8, 8); mem.add("hasat", n);
        if (n > 5) mem.event("hasat", "" + n);
        if (hands.count(Material.WHEAT) >= 3) craft.make(Material.BREAD, hands.count(Material.BREAD) + hands.count(Material.WHEAT) / 3);
        if (n == 0) throw give("ekin olmamis");
    }

    // ======================= sosyal =======================
    private void visit() {
        still = true;
        Bot o = b.plugin.friendOf(b); if (o == null) throw give("arkadas yok");
        if (o.body.distanceTo(me) > 150) { cmd("tpa " + o.name()); for (int i = 0; i < 26 && o.body.distanceTo(me) > 20; i++) b.sleep(10); }
        if (o.body.distanceTo(me) > 200) throw give("yanina gidilemedi");
        b.plugin.talk.meet(b, o);
        long end = System.currentTimeMillis() + 60_000 + rnd.nextInt(120_000);
        while (System.currentTimeMillis() < end) {
            if (o.dead() || o.body.gone() || o.body.level() != me.level()) break;
            if (o.body.distanceTo(me) > 7) { if (!go(Nav.near(o.at(), 4), false, false, 25)) break; }
            else { b.until(new Repeat(30, () -> me.look(o.body.getEyePosition()))); idle(40); }
        }
        if (rnd.nextInt(3) == 0 && !o.dead() && !o.body.gone() && o.body.distanceTo(me) < 8 && present(o.body)) b.main(() -> b.plugin.talk.line(b, "hediye", o.name()));
        mem.bond(o.name(), 1); mem.event("ziyaret", o.name());
        if (mem.home && rnd.nextBoolean()) goHome();
    }
    /** Bilgisayar basindan kalkar: haber verir, hic kipirdamadan durur, donunce yazar. */
    volatile boolean afk;
    private void away() {
        still = true; if (b.foe != null || night() && !armoured()) return;
        if (mem.home && dist(mem.hx, mem.hz) < 200) goHome();
        if (me.isInWater() || !me.onGround()) return;
        mark("afkzamani"); b.main(() -> b.plugin.talk.line(b, "an.afk", null)); b.sleep(60);
        afk = true;
        try { long end = System.currentTimeMillis() + 90_000 + rnd.nextInt(240_000); while (System.currentTimeMillis() < end && b.foe == null && b.hp() > 0.5) b.sleep(20); }
        finally { afk = false; }
        b.sleep(20); lookAround(20); b.main(() -> b.plugin.talk.line(b, "an.dondu", null));
    }

    /** Yakindaki gercek oyuncu (dusman degilse). */
    private static volatile long lastGuest;
    private org.bukkit.entity.Player guest() {
        long now = System.currentTimeMillis(); if (!smp() || !force("misafir") && (now - lastGuest < 8 * 60_000L || !since("misafirzamani", 40 * 60_000L))) return null;
        return b.until(() -> {
            org.bukkit.entity.Player best = null; double bd = 170; // null donerse until sonsuza dek bekler: kutuya konur
            for (org.bukkit.entity.Player p : b.player().getWorld().getPlayers()) {
                if (!PisanBots.real(p) || p.getGameMode() != org.bukkit.GameMode.SURVIVAL || p.isDead() || enemy(((org.bukkit.craftbukkit.entity.CraftPlayer) p).getHandle()) || mem.bond(p.getName()) < -2 || Math.abs(p.getLocation().getY() - me.getY()) > 30) continue;
                double d = p.getLocation().distance(b.player().getLocation()); if (d < bd) { bd = d; best = p; }
            }
            return Optional.ofNullable(best);
        }).orElse(null);
    }
    /** Gecerken bir oyuncuya ugrar: iki laf eder, biraz izler, fazlasi varsa bir sey birakir. */
    private void drop() {
        org.bukkit.entity.Player p = guest(); if (p == null) return;
        lastGuest = System.currentTimeMillis(); mark("misafirzamani"); still = true; var h = ((org.bukkit.craftbukkit.entity.CraftPlayer) p).getHandle();
        if (!go(Nav.near(h.blockPosition(), 5), false, false, 45) && h.distanceTo(me) > 9) throw give("yanina varilamadi");
        b.main(() -> b.plugin.talk.line(b, "misafir", p.getName()));
        boolean gift = rnd.nextInt(5) < 2; long end = System.currentTimeMillis() + 15_000 + rnd.nextInt(25_000);
        while (System.currentTimeMillis() < end && p.isOnline() && h.level() == me.level() && h.distanceTo(me) < 20) {
            if (h.distanceTo(me) > 7 && !go(Nav.near(h.blockPosition(), 4), false, false, 15)) break;
            b.until(new Repeat(30, () -> me.look(h.getEyePosition()))); idle(30);
            if (gift) { gift = false; if (present(h)) b.main(() -> b.plugin.talk.line(b, "hediye", p.getName())); }
        }
        mem.bond(p.getName(), 1); mem.event("ziyaret", p.getName());
    }
    /** Fazlasindan bir avuc onune atar. */
    private boolean present(net.minecraft.world.entity.LivingEntity to) {
        record G(Predicate<ItemStack> f, int min, int n) { }
        for (G g : List.of(new G(i -> Hands.food(i.getType()) > 4, 9, 4), new G(i -> i.getType() == Material.TORCH, 20, 8), new G(i -> i.getType() == Material.IRON_INGOT, 14, 3), new G(i -> i.getType() == Material.COAL, 20, 8))) {
            int s = hands.find(g.f); if (s < 0 || hands.inv().getItem(s).getAmount() < g.min || !Craft.plain(hands.inv().getItem(s))) continue;
            if (to.distanceTo(me) > 3.5) go(Nav.near(to.blockPosition(), 2.6), false, false, 10); if (to.distanceTo(me) > 6) return false;
            b.main(() -> hands.hold(s)); b.until(new Repeat(14, () -> me.look(to.getEyePosition())));
            return b.until(() -> {
                ItemStack it = b.player().getInventory().getItemInMainHand(); if (!g.f.test(it) || it.getAmount() < g.min) return false;
                ItemStack part = it.clone(); part.setAmount(g.n); it.setAmount(it.getAmount() - g.n); b.player().getInventory().setItemInMainHand(it);
                org.bukkit.entity.Player q = b.player(); var d = q.getWorld().dropItem(q.getEyeLocation().subtract(0, 0.3, 0), part); d.setVelocity(q.getLocation().getDirection().multiply(0.3).add(new org.bukkit.util.Vector(0, 0.1, 0))); d.setThrower(q.getUniqueId()); d.setPickupDelay(40); b.player().swingMainHand(); return true;
            });
        }
        return false;
    }

    /** Evdeki sandik (yapinin parcasi olarak konan). */
    private BlockPos chest() {
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(mem.hx - 24, mem.hy - 6, mem.hz - 24), new BlockPos(mem.hx + 24, mem.hy + 10, mem.hz + 24))) { BlockState s = nav.view.state(p); if (s != null && s.is(Blocks.CHEST) && b.plugin.mine(p, mem)) return p.immutable(); }
        return null;
    }
    /** Evdeki sandikta ne oldugunu en son actiginda gordugu kadariyla bilir. */
    private final Map<Material, Integer> stock = new EnumMap<>(Material.class);
    private org.bukkit.inventory.Inventory open() {
        BlockPos c = chest(); if (c == null || !go(Nav.near(c, 2.6), true, true, 30)) return null;
        b.until(new Repeat(8, () -> me.look(Vec3.atCenterOf(c)))); b.main(() -> hands.use(c)); b.sleep(12 + rnd.nextInt(15));
        return b.until(() -> { var t = b.player().getOpenInventory().getTopInventory(); return Optional.ofNullable(t.getType() == org.bukkit.event.inventory.InventoryType.CHEST && t.getLocation() != null ? t : null); }).orElse(null);
    }
    private void shut(org.bukkit.inventory.Inventory t) { b.main(() -> { stock.clear(); for (ItemStack i : t.getContents()) if (i != null) stock.merge(i.getType(), i.getAmount(), Integer::sum); }); b.sleep(5); close(); }
    /** Cantayi eve bosaltir: fazla malzeme sandiga, gerisi satisa. */
    private void depot() {
        if (!goHome()) throw give("eve donulemedi");
        var top = open(); cool.put("depo", System.currentTimeMillis() + 15 * 60_000L + rnd.nextInt(25 * 60_000)); if (top == null) throw give("sandik yok");
        Map<Material, Integer> seen = new HashMap<>(); int moved = 0;
        for (int i = 35; i >= 0 && moved < 14; i--) {
            ItemStack it = hands.inv().getItem(i); if (it == null || !Craft.plain(it) || it.getType().getMaxDurability() > 0) continue; Material m = it.getType();
            int have = seen.merge(m, it.getAmount(), Integer::sum), lim = switch (m) { case COBBLESTONE -> 64; case IRON_INGOT, TORCH, STICK -> 24; case COAL -> 32; case DIAMOND -> 6; case DIRT -> 16; case CRAFTING_TABLE, FURNACE, BUCKET, WATER_BUCKET -> 64; default -> Hands.food(m) > 0 ? 16 : log(m) ? 16 : 12; };
            if (have <= lim) continue; boolean req = false; if (unfinished()) for (Plans.Cell c : need) if (c.m == m) { req = true; break; } if (req) continue;
            int s = i; if (!b.until(() -> { if (b.player().getOpenInventory().getTopInventory() != top && !top.equals(b.player().getOpenInventory().getTopInventory())) return false; ItemStack x = hands.inv().getItem(s); if (x == null) return true; var rest = top.addItem(x.clone()); hands.inv().setItem(s, rest.isEmpty() ? null : rest.get(0)); return rest.isEmpty(); })) break;
            moved++; b.sleep(4 + rnd.nextInt(8));
        }
        shut(top); if (moved > 0) mem.event("depo", ""); b.plugin.debug(b, "sandiga koydu: " + moved + " yigin " + stock);
    }
    /** Sandikta oldugunu bildigi malzemeyi yeniden toplamak yerine gidip alir. */
    private boolean fetch(Material m, int n) {
        if (stock.getOrDefault(m, 0) < Math.min(n, 4) || !mem.home || dist(mem.hx, mem.hz) > 60 || hands.free() < 2) return false;
        var top = open(); if (top == null) { stock.clear(); return false; }
        int left = Math.min(n, 64);
        for (int i = 0; i < top.getSize() && left > 0; i++) {
            int s = i, want = left; ItemStack it = top.getItem(i); if (it == null || it.getType() != m) continue; int k = Math.min(want, it.getAmount());
            b.main(() -> { ItemStack x = top.getItem(s); if (x == null || x.getType() != m || x.getAmount() < k) return; ItemStack a = x.clone(); a.setAmount(k); x.setAmount(x.getAmount() - k); top.setItem(s, x.getAmount() <= 0 ? null : x); craft.give(a); });
            left -= k; b.sleep(5 + rnd.nextInt(6));
        }
        shut(top); b.plugin.debug(b, "sandiktan aldi: " + m + " x" + (Math.min(n, 64) - left)); return hands.count(m) > 0;
    }
    private void rest() {
        still = true;
        if (mem.home && dist(mem.hx, mem.hz) < 200 && dist(mem.hx, mem.hz) > 15) goHome();
        rest0();
    }
    /** Gece siginagi: uc blok kazip ustunu kapatir, sabaha kadar icinde bekler. */
    private boolean shelter() {
        BlockPos a = b.at();
        if (nav.view.ground(a.getX(), a.getZ()) > a.getY() + 4) { quiet(40); return true; } // zaten yer altinda
        for (int i = 1; i <= 4; i++) {
            BlockPos p = a.below(i); BlockState s = at(p); boolean ok = Cells.natural(s) && s.getFluidState().isEmpty() && (Cells.of(s) & Cells.FLOOR) != 0 && mayDig(p);
            for (Direction d : Direction.Plane.HORIZONTAL) if (i < 4 && (Cells.of(at(p.relative(d))) & Cells.FLOOR) == 0) ok = false;
            if (!ok) { go(Nav.near(a.offset(rnd.nextInt(17) - 8, 0, rnd.nextInt(17) - 8), 3), false, false, 8); return false; }
        }
        for (int i = 1; i <= 3; i++) { if (!mine(a.below(i))) return false; b.sleep(8); }
        int s = hands.find(i -> Nav.junk(i.getType())); if (s < 0) { collect(2, 3); s = hands.find(i -> Nav.junk(i.getType())); }
        if (s >= 0 && b.at().getY() <= a.getY() - 3) place(a.below(), hands.inv().getItem(s).getType(), null, false, Float.NaN);
        quiet(240);
        if (b.at().getY() < a.getY()) { if (!at(a.below()).isAir()) mine(a.below()); go(Nav.near(a, 1.5), true, true, 20); }
        return true;
    }
    /** Gece eli bos kalan lobiye gecer, sabah olunca doner. */
    private void lobbyWait() {
        still = true;
        b.main(nav::stop); cmd("lobi"); for (int t = 0; t < 12 && smp(); t++) b.sleep(10);
        if (smp()) return;
        long end = System.currentTimeMillis() + 600_000;
        while (System.currentTimeMillis() < end && night()) { idle(50); if (rnd.nextInt(5) == 0) go(Nav.near(b.at().offset(rnd.nextInt(13) - 6, 0, rnd.nextInt(13) - 6), 2.5), false, false, 8); b.sleep(20 + rnd.nextInt(60)); }
        for (int i = 0; i < 6 && !smp(); i++) { cmd("smp"); for (int t = 0; t < 12 && !smp(); t++) b.sleep(10); }
        if (!smp()) throw give("smp'ye donulemedi");
    }
    private void quiet(int secs) {
        still = true; long end = System.currentTimeMillis() + secs * 1000L;
        while (System.currentTimeMillis() < end && night()) { lookAround(30); b.sleep(40 + rnd.nextInt(80)); }
    }
    private void rest0() {
        if (night() && !armoured() && smp()) {
            if (!shelter()) lobbyWait();
            return;
        }
        long end = System.currentTimeMillis() + 20_000 + rnd.nextInt(70_000);
        while (System.currentTimeMillis() < end) { idle(50); if (rnd.nextInt(4) == 0) { BlockPos a = b.at(); go(Nav.near(a.offset(rnd.nextInt(13) - 6, 0, rnd.nextInt(13) - 6), 2.5), false, false, 8); } }
    }
    private void explore() {
        boolean far = mem.home && (force("uzak") || rnd.nextInt(5) < 2);
        if (far && !homeOk && goHome() && dist(mem.hx, mem.hz) < 8) { cmd("sethome ev"); homeOk = true; } // donecegi ev kayitli olmadan uzaga gitmez
        far = far && homeOk && rtp();
        double a = rnd.nextDouble() * 6.28; int r = far ? 60 + rnd.nextInt(90) : 180 + rnd.nextInt(260);
        if (far) lookAround(60 + rnd.nextInt(60));
        travel((int) (me.getX() + Math.cos(a) * r), (int) (me.getZ() + Math.sin(a) * r), 15, 200);
        lookAround(60); collect(8, 5);
        mem.event("gezdi", realm.map().name(Math.max(0, b.plugin.province(b))));
        ores(6);
        if (mem.home) goHome();
    }
    private void sleepNight() {
        still = true;
        if (!goHome()) throw give("eve donulemedi");
        BlockPos bed = null; BlockPos a = b.at();
        for (BlockPos p : BlockPos.betweenClosed(a.offset(-24, -4, -24), a.offset(24, 8, 24))) { BlockState s = nav.view.state(p); if (s != null && s.is(BlockTags.BEDS) && b.plugin.mine(p, mem)) { bed = p.immutable(); break; } }
        cool.put("uyku", System.currentTimeMillis() + 900_000);
        if (bed == null) throw give("yatak yok");
        if (!go(Nav.near(bed, 2.2), false, false, 40)) throw give("yataga gidilemedi");
        BlockPos fb = bed; b.main(() -> hands.use(fb)); b.sleep(20); b.main(() -> hands.use(fb));
        for (int i = 0; i < 200 && me.isSleeping(); i++) b.sleep(20);
        b.main(() -> { if (me.isSleeping()) me.stopSleepInBed(false, true); });
    }

    // ======================= krallik =======================
    private void politics() {
        Realm.K k = kingdom(); double coins = realm.coins(who.id);
        if (k == null) {
            if (!who.king()) return;
            if (coins < 5000) throw give("krallik parasi yok " + (int) coins);
            if (!goHome()) throw give("eve donulemedi");
            cmd("krallik kur " + who.kingdom + " " + who.tag); b.sleep(20);
            if (kingdom() == null) { // yer dolu ya da ad alinmis: baska bolge
                b.main(() -> { mem.home = false; mem.save(); }); cmd("delhome ev"); throw give("krallik kurulamadi");
            }
            b.main(() -> { mem.kingdomName = who.kingdom; mem.event("kralkurdu", who.kingdom); }); b.plugin.talk.moment(b, "krallik");
            return;
        }
        boolean lead = k.leads(who.id);
        if (coins > 900 && rnd.nextInt(2) == 0) { int give = (int) (coins * (lead ? 0.45 : 0.2) / 50) * 50; if (give >= 100) { cmd("krallik yatir " + give); mem.event("yatirdi", "" + give); b.sleep(40); } }
        if (!lead) return;
        if (k.members().size() < 10) for (Bot o : b.plugin.bots()) if (o != b && !o.who.king() && realm.of(o.who.id) == null && (o.who.circle.equals(who.circle) || o.mem.bond(who.name) > 6) && o.life.smp()) { cmd("krallik davet " + o.name()); b.sleep(60); break; }
        if (k.officers().isEmpty() && k.members().size() > 2) for (UUID u : k.members()) { Persona p = b.plugin.persona(u); if (p != null && !u.equals(who.id)) { cmd("krallik bakan " + p.name); b.sleep(30); break; } }
        k = kingdom(); if (k == null) return;
        boolean must = "savasac".equals(b.doing); // yonetici istedi
        if (!must && k.treasury() > realm.claimCost(k) * 1.6 && k.land().size() < 24) { // komsu bolge al
            List<Integer> c = new ArrayList<>(); for (int l : k.land()) for (int n : realm.map().neighbours(l)) if (realm.owner(n) == null && !realm.homes(n) && realm.map().terrain(n) != com.pisan.core.WorldMap.Terrain.DENIZ) c.add(n);
            if (!c.isEmpty()) { int id = c.get(rnd.nextInt(c.size())); if (travel(realm.cx(id), realm.cz(id), 60, 420) || b.plugin.province(b) == id) { cmd("krallik al"); b.sleep(20); if (realm.owner(id) != null) mem.event("bolge", realm.map().name(id)); } goHome(); return; }
        }
        // savas: yalniz bot kralliklarina, hazine yetiyorsa, kralin huyuna gore
        if (k.treasury() > 6500 && (must || rnd.nextDouble() < 0.35 * who.like("savas"))) for (Realm.K e : realm.all()) {
            if (e.name().equals(k.name()) || e.allies().contains(k.name().toLowerCase(Locale.ROOT)) || !b.plugin.allBots(e) || !b.plugin.anyOnline(e) || e.shield() > System.currentTimeMillis() || realm.war(e) != null || !must && !borders(k, e, 8)) continue;
            b.plugin.talk.moment(b, "savasilan:" + e.name()); b.sleep(60); cmd("krallik savas " + e.name()); return;
        }
        if (rnd.nextDouble() < 0.12 * (2 - who.like("savas"))) for (Realm.K e : realm.all()) if (!e.name().equals(k.name()) && b.plugin.allBots(e) && b.plugin.anyOnline(e) && k.allies().size() < 2 && realm.war(e) == null) { cmd("krallik ittifak " + e.name()); return; }
    }
    private boolean borders(Realm.K a, Realm.K c, int hops) {
        Set<Integer> s = new HashSet<>(a.land());
        for (int i = 0; i < hops; i++) { for (int x : new ArrayList<>(s)) s.addAll(realm.map().neighbours(x)); for (int x : c.land()) if (s.contains(x)) return true; }
        return false;
    }

    private boolean mine(Realm.K k, Location l) { return l != null && l.getWorld() != null && l.getWorld().getName().equals("pisan_smp") && k.land().contains(realm.province(l)); }
    /** Krallik merkezine isinlanir (yuruyerek binlerce blok gelinmez); isinlanamazsa kendi topragindaki evine doner. */
    private boolean muster(Realm.K k) {
        Location c = k.center(); if (mine(k, c) && dist(c.getX(), c.getZ()) < 50) return true;
        for (int i = 0; i < 2; i++) {
            b.main(nav::stop); double x = me.getX(), z = me.getZ(); cmd("krallik merkez");
            for (int t = 0; t < 12; t++) { b.sleep(10); if (dist(x, z) > 30 && mine(k, loc())) { b.sleep(10); return true; } }
            b.sleep(40 + rnd.nextInt(60));
        }
        return mem.home && mine(k, new Location(Bukkit.getWorld("pisan_smp"), mem.hx, mem.hy, mem.hz)) && goHome();
    }
    /** Topragima girmis dusman; yoksa sinirimin dibine gelmis olan. Bana ya da merkezime en yakini. */
    private org.bukkit.entity.Player invader(Realm.K k, Realm.K e) {
        org.bukkit.entity.Player best = null; double bd = 1e9; Location c = mine(k, k.center()) ? k.center() : null;
        for (org.bukkit.entity.Player p : Bukkit.getOnlinePlayers()) {
            if (!e.members().contains(p.getUniqueId()) || p.isDead() || !p.getWorld().getName().equals("pisan_smp") || p.getGameMode() == org.bukkit.GameMode.SPECTATOR) continue;
            Location l = p.getLocation(); int pr = realm.province(l); boolean in = k.land().contains(pr), near = in;
            if (!in && pr >= 0) for (int n : realm.map().neighbours(pr)) near |= k.land().contains(n);
            if (!near) continue;
            double d = Math.min(dist(l.getX(), l.getZ()), c == null ? 1e9 : Math.hypot(c.getX() - l.getX(), c.getZ() - l.getZ())) + (in ? 0 : 400);
            if (d < bd) { bd = d; best = p; }
        }
        return best;
    }
    /** Hedefe merkezden gitmek belirgin sekilde kisaysa once merkeze isinlanir. */
    private void approach(Realm.K k, double x, double z) {
        double d = dist(x, z); Location c = k.center();
        if (d > 160 && (c == null || !mine(k, c) ? !mine(k, loc()) : Math.hypot(c.getX() - x, c.getZ() - z) + 120 < d)) muster(k);
    }
    private Player foeNear() {
        return b.until(() -> { Player best = null; double d = 1e9; for (ServerPlayer p : me.level().players()) if (p != me && !p.isSpectator() && enemy(p) && p.isAlive() && p.distanceTo(me) < d && p.distanceTo(me) < 90) { d = p.distanceTo(me); best = p; } return Optional.ofNullable(best); }).orElse(null);
    }

    /** Savas: hazirlikta silahlanip merkezde toplanir. Baslayinca topraga giren dusmanin ustune gider; dusman yoksa sinirdaki dusman bolgesini almaya calisir. */
    private void war(Realm.K k, Realm.W w) {
        Realm.K e = w.att().name().equals(k.name()) ? w.def() : w.att(); boolean att = w.att().name().equals(k.name());
        if (!smp()) { lobbyWait(); return; }
        b.doing = "savas"; nextShop = Math.min(nextShop, System.currentTimeMillis() + 8_000 + rnd.nextInt(12_000)); // savasta yeni takim icin oyalanmaz
        if (!suited() || tier("SWORD") < 2) outfit();
        dress(); luxury(true);
        if (tier("SWORD") < 2) upgrade("SWORD");
        gear();
        if (hands.count(Material.BREAD) + foodStock() < 6) buy(Material.BREAD, 8);
        if (!mine(k, k.center()) && k.leads(who.id) && mine(k, loc()) && me.onGround() && !me.isInWater() && nav.view.ground(b.at().getX(), b.at().getZ()) <= b.at().getY() + 2) cmd("krallik merkezayarla");
        if (!w.active()) { muster(k); still = true; for (int i = 0; i < 5 && !w.active(); i++) lookAround(60 + rnd.nextInt(60)); return; }
        org.bukkit.entity.Player in = invader(k, e);
        if (in != null) { // savunma oncelikli
            Location l = in.getLocation(); approach(k, l.getX(), l.getZ());
            long end = System.currentTimeMillis() + 120_000;
            while (System.currentTimeMillis() < end && realm.war(kingdom()) != null) {
                Player foe = foeNear();
                if (foe != null) { if (!go(Nav.near(foe.blockPosition(), 3), foe.distanceTo(me) < 20, true, 10) && !surfaceUp()) muster(k); b.sleep(5); continue; }
                Realm.K now = kingdom(); in = now == null ? null : invader(now, e); if (in == null) return;
                l = in.getLocation(); if (dist(l.getX(), l.getZ()) > 300) { approach(now, l.getX(), l.getZ()); }
                travel(l.getBlockX() + rnd.nextInt(11) - 5, l.getBlockZ() + rnd.nextInt(11) - 5, 20, 25);
            }
            return;
        }
        int id = -1; double bd = 1e9; Location c = mine(k, k.center()) ? k.center() : null;
        if (att || who.brave || who.like("savas") > 1 || rnd.nextInt(3) > 0) for (int i : e.land()) {
            boolean edge = false; for (int n : realm.map().neighbours(i)) { Realm.K o = realm.owner(n); if (o == null || !o.name().equals(e.name())) edge = true; }
            double d = Math.min(dist(realm.cx(i), realm.cz(i)), c == null ? 1e9 : Math.hypot(realm.cx(i) - c.getX(), realm.cz(i) - c.getZ())); if (edge && d < bd) { bd = d; id = i; }
        }
        if (id < 0) { muster(k); still = true; for (int i = 0; i < 6 && invader(k, e) == null; i++) { lookAround(40); go(Nav.near(b.at().offset(rnd.nextInt(31) - 15, 0, rnd.nextInt(31) - 15), 4), false, false, 10); } return; } // merkezde nobet
        if (b.plugin.province(b) != id) {
            approach(k, realm.cx(id), realm.cz(id));
            for (int i = 0; i < 6 && b.plugin.province(b) != id; i++) { travel(realm.cx(id) + rnd.nextInt(60) - 30, realm.cz(id) + rnd.nextInt(60) - 30, 25, 40); if (!att && invader(k, e) != null || realm.war(kingdom()) == null) return; }
            if (b.plugin.province(b) != id) return;
        }
        if (!surfaceUp()) { muster(k); return; }
        still = true; long end = System.currentTimeMillis() + 150_000; // bolgeyi tutar
        while (System.currentTimeMillis() < end && realm.war(kingdom()) != null) {
            Realm.K o = realm.owner(id); if (o == null || !o.name().equals(e.name()) || !att && invader(k, e) != null) return; // alindi ya da evde dusman var
            Player foe = foeNear();
            if (foe != null) { if (!go(Nav.near(foe.blockPosition(), 3), foe.distanceTo(me) < 20, true, 10) && !surfaceUp()) { muster(k); return; } b.sleep(5); }
            else if (b.plugin.province(b) != id) travel(realm.cx(id), realm.cz(id), 25, 30);
            else { lookAround(40); if (rnd.nextInt(3) == 0) go(Nav.near(b.at().offset(rnd.nextInt(21) - 10, 0, rnd.nextInt(21) - 10), 4), false, false, 10); }
        }
    }

    /** Bu oyuncu su an dusmanim mi: ikimizin kralligi savasta, ya da az once bana vurdu. */
    boolean enemy(Player p) {
        org.bukkit.entity.HumanEntity bp = p.getBukkitEntity(); if (!bp.getWorld().getName().startsWith("pisan_smp")) return false; // lobide dovus yok
        Long t = b.angry.get(p.getUUID());
        if (t != null && t > System.currentTimeMillis()) return true;
        Realm.K k = kingdom(); if (k == null) return false;
        Realm.W w = realm.war(k); if (w == null || !w.active()) return false;
        Realm.K o = realm.of(p.getUUID());
        return o != null && !o.name().equals(k.name()) && (o.name().equals(w.att().name()) || o.name().equals(w.def().name()));
    }

    // ======================= duzen =======================
    private void chores() {
        if (hands.free() < 9) sell();
        if (hands.count(Material.RAW_IRON) >= 3) { smelt(); }
        if (tier("PICKAXE") >= 2) { // yiyecek yoksa ekmek (tarla kurulana kadar)
            if (foodStock() < 3 && !buy(Material.COOKED_BEEF, 8)) buy(Material.BREAD, 8);
        }
        if (smp() && (!suited() || tier("SWORD") < 2 || b.player().getInventory().getItemInOffHand().getType().isAir())) outfit();
        gear(); crates(); dress(); better(); luxury(false);
        if (!temp.isEmpty()) pickUp();
        for (int i = 0; i < 25 && b.hp() < 0.8 && me.getFoodData().getFoodLevel() > 16; i++) b.sleep(20);
    }

    private long deadAt; private int deadX, deadY, deadZ;
    /** Olunen yere donup esyalari toplar: yakinsa kosar, evi daha yakinsa once /home. Yetisemezse bastan baslar. */
    private void recover() {
        long t = deadAt; deadAt = 0; if (t == 0) return;
        if (night() && dist(deadX, deadZ) > (who.brave ? 160 : 70)) { nextShop = System.currentTimeMillis() + 30_000 + rnd.nextInt(60_000); return; }
        int before = goods();
        if (mem.home && Math.hypot(mem.hx - deadX, mem.hz - deadZ) + 40 < dist(deadX, deadZ)) goHome();
        travel(deadX, deadZ, 6, 150);
        if (dist(deadX, deadZ) < 30) { BlockPos d = new BlockPos(deadX, deadY, deadZ); if (Math.abs(me.getY() - deadY) > 5) go(Nav.near(d, 2), true, true, 90); else near(d, 2.5); collect(9, 15); }
        boolean got = goods() > before + 8; b.plugin.debug(b, "esyalarina dondu: " + before + " -> " + goods());
        b.plugin.talk.moment(b, got ? "kurtardi" : "gitti");
        if (got) dress(); else nextShop = Math.min(nextShop, System.currentTimeMillis() + 5_000 + rnd.nextInt(30_000)); // esyasi gitti: yenisini almaya bakar
    }
    private int goods() { int n = 0; for (int i = 0; i < 36; i++) { ItemStack it = hands.inv().getItem(i); if (it != null) n += it.getAmount(); } return n; }
    /** Cantadaki zirh giydiginden iyiyse degistirir (kasadan cikan, yerden toplanan, suresi dolan kiraligin yerine eskisi). */
    private void dress() {
        for (String part : List.of("HELMET", "CHESTPLATE", "LEGGINGS", "BOOTS")) {
            int best = -1, top = rank(b.player().getInventory().getItem(slotOf(part)));
            for (int i = 0; i < 36; i++) { ItemStack it = hands.inv().getItem(i); if (it != null && it.getType().name().endsWith("_" + part) && rank(it) > top) { top = rank(it); best = i; } }
            if (best >= 0) wear(hands.inv().getItem(best).clone());
        }
        if (hands.count(Material.SHIELD) > 0 && b.player().getInventory().getItemInOffHand().getType().isAir()) b.main(() -> { var v = b.player().getInventory(); int s = hands.find(i -> i.getType() == Material.SHIELD); v.setItemInOffHand(v.getItem(s)); v.setItem(s, null); });
    }

    void died() {
        nextShop = System.currentTimeMillis() + (rnd.nextInt(8) == 0 ? 60_000 : 200_000 + rnd.nextInt(280_000)); // once esyasinin pesine duser
        deadAt = System.currentTimeMillis(); deadX = me.getBlockX(); deadY = me.getBlockY(); deadZ = me.getBlockZ();
        LivingEntity k = me.getLastHurtByMob();
        mem.event("oldu", k instanceof Player p ? p.getScoreboardName() : k == null ? "" : b.plugin.talk.mob(k));
        mem.add("olum", 1);
        Bot kb = k instanceof Player ? b.plugin.bot(k.getUUID()) : null;
        if (kb != null && rnd.nextInt(3) > 0) b.plugin.talk.moment(kb, "oldurdu:" + who.name); else b.plugin.talk.moment(b, "oldu");
        nav.stop();
    }

    // ======================= sunucudan gelen satirlar (ana is parcacigi) =======================
    private volatile boolean noHome; // sunucuda ev kaydi yok: eve varinca yeniden kaydeder
    void saw(String s) {
        if (s.contains("evin yok")) noHome = true;
        if (s.contains("beklemelisin") || s.contains("Güvenli yer bulunamadı") || s.contains("Savaştayken ışınlanamazsın")) rtpNo = true;
        if (s.contains("Teslim kutunda")) box = true;
        if (s.contains(" » ") && s.matches("(?s).* \\(%[\\d.]+\\)\\s*")) win = s;
        if (s.contains("krallığına davet etti") && kingdom() == null) {
            boolean ok = !who.king() && rnd.nextInt(10) < 9; b.plugin.later(60 + rnd.nextInt(120), () -> { if (!b.body.gone()) { b.player().performCommand(ok ? "krallik kabul" : "krallik red"); if (ok) { Realm.K k = kingdom(); if (k != null) { mem.event("katildi", k.name()); mem.home = false; b.player().performCommand("delhome ev"); b.plugin.talk.moment(b, "katildi"); } } } });
        } else if (s.contains("sana ışınlanmak istiyor") || s.contains("seni yanına çağırıyor")) {
            String n = s.replaceAll(".*» ", "").split(" ")[0]; org.bukkit.entity.Player p = Bukkit.getPlayerExact(n);
            boolean hostile = p != null && enemy(((org.bukkit.craftbukkit.entity.CraftPlayer) p).getHandle()) || mem.bond(n) < -4;
            boolean busy = realm.war(kingdom()) != null || s.contains("yanına çağırıyor") && b.plugin.persona(p == null ? null : p.getUniqueId()) == null && rnd.nextInt(3) == 0;
            b.plugin.later(40 + rnd.nextInt(80), () -> { if (!b.body.gone()) b.player().performCommand(hostile || busy ? "tpred" : "tpkabul"); });
        } else if (s.contains("barış teklif ediyor") && rnd.nextInt(10) < 6) b.plugin.later(100 + rnd.nextInt(300), () -> { if (!b.body.gone()) b.player().performCommand("krallik baris"); });
        else if (s.contains("ittifak teklif ediyor") && !s.contains(who.name)) { String n = s.replaceAll(".*» ", "").split(" ")[0]; if (rnd.nextInt(10) < 6) b.plugin.later(100 + rnd.nextInt(300), () -> { if (!b.body.gone()) b.player().performCommand("krallik ittifak " + n); }); }
        else if (s.contains("görev tamamlandı")) { mem.event("gorev", s.replaceAll(".*tamamlandı: ", "").replaceAll(" ?\\(.*| ?\\+.*", "")); mem.add("gorev", 1); b.plugin.talk.moment(b, "gorev"); }
    }
}
