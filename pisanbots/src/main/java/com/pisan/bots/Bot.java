package com.pisan.bots;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;

import java.util.*;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * Oyundaki bir bot. Beyin kendi is parcaciginda sirali kod gibi yazilir ama sunucuyla ayni anda hic calismaz: ana is parcacigi beyni uyandirir ve
 * bir sonraki istegine kadar bekler. Dunyaya dokunan her sey until()/main() ile ana is parcaciginda yapilir.
 * Refleksler (dovusme, yemek) beyinden once calisir ve o tik beyni bekletir.
 */
final class Bot {

    static final class Quit extends RuntimeException { Quit() { super(null, null, false, false); } }
    /** Isten vazgecildi (yol yok, malzeme yok...). */
    static final class GiveUp extends RuntimeException { final boolean cut; GiveUp(String m) { this(m, false); } GiveUp(String m, boolean cut) { super(m, null, false, false); this.cut = cut; } }
    /** Surmekte olan isi keser (savas cikti, yonetici is verdi). */
    volatile boolean cut, working;

    final PisanBots plugin;
    final Persona who;
    final Memory mem;
    final Body body;
    final Hands hands;
    final Nav nav;
    final Life life;
    final Habits habits;
    final long joined = System.currentTimeMillis();
    long until; // oturum sonu
    volatile String doing = "geldi";

    private final Semaphore toBrain = new Semaphore(0), toMain = new Semaphore(0);
    private volatile Supplier<Object> poll;
    private volatile Object result; private volatile Throwable error;
    private volatile boolean quit, finished;
    private Thread thread;

    Bot(PisanBots plugin, Persona who, Memory mem, Body body) {
        this.plugin = plugin; this.who = who; this.mem = mem; this.body = body;
        hands = new Hands(body); nav = new Nav(body, hands); life = new Life(this); habits = new Habits(this);
        body.turnSpeed = 18 + (who.name.hashCode() & 15);
    }

    void start() {
        poll = () -> Boolean.TRUE;
        thread = Thread.ofPlatform().daemon().name("Bot-" + who.name).unstarted(() -> {
            try {
                toBrain.acquire();
                life.live();
            } catch (Quit | InterruptedException ignored) {
            } catch (Throwable t) { plugin.getLogger().log(java.util.logging.Level.WARNING, who.name + " beyni durdu (" + doing + ")", t); }
            finished = true;
            toMain.release();
        });
        thread.start();
    }

    boolean dead() { return finished; }
    /** SMP'de ve oynuyor (sohbet edebilir). */
    boolean settled() { return !body.gone() && body.isAlive() && player().getWorld().getName().startsWith("pisan_smp"); }

    // ======================= beyin tarafindan cagrilir =======================
    @SuppressWarnings("unchecked")
    <T> T until(Supplier<T> s) {
        if (Thread.currentThread() != thread) return s.get();
        if (quit) throw new Quit();
        if (cut && working) { cut = false; throw new GiveUp("kesildi", true); }
        error = null;
        poll = (Supplier<Object>) (Supplier<?>) s;
        toMain.release();
        try { toBrain.acquire(); } catch (InterruptedException e) { throw new Quit(); }
        if (quit) throw new Quit();
        Throwable t = error;
        if (t instanceof RuntimeException r) throw r;
        if (t != null) throw new RuntimeException(t);
        return (T) result;
    }
    /** Ana is parcaciginda hemen calistirir. */
    void main(Runnable r) { until(() -> { r.run(); return Boolean.TRUE; }); }
    void sleep(int ticks) { int[] n = {ticks}; if (ticks > 0) until(() -> n[0]-- <= 0 ? Boolean.TRUE : null); }

    // ======================= ana is parcacigi =======================
    private int deadFor;

    void tick() {
        body.begin();
        hands.tick();
        hear();
        if (!body.isAlive()) {
            if (deadFor == 0) { plugin.debug(this, "oldu: " + trail()); life.died(); deadFor = 1; }
            if (++deadFor > 30 + (who.name.hashCode() & 31)) {
                deadFor = 0;
                body.getBukkitEntity().spigot().respawn(); cut = true; // elindeki isi birak, duruma gore yeniden karar ver
            }
            return;
        }
        deadFor = 0;
        if (body.isSpectator()) { nav.stop(); foe = null; cut = true; return; } // savasta oldu: suresi dolana kadar yalniz izler
        if (body.tickCount % 100 == 0 && working && !doing.equals("savas") && settled() && plugin.realm.war(plugin.realm.of(who.id)) != null) cut = true;
        if (body.tickCount % 20 == 0) watch();
        if (nav.view.level != body.level()) nav.view = new Cells.View(body.level());
        if (reflex()) return;
        if (habits.before()) return;
        step();
        habits.after();
        if (nav.idle() && body.isInWater() && !body.jump) body.tread(); // suda beklerken batmaz
    }

    /** Takilma: is basindayken 40 sn ne yerinden oynadi ne blok kirdi/koydu; ya da 5 dk'dir ayni birkac blokta neredeyse hic is cikarmadi. */
    volatile boolean stuck;
    private net.minecraft.world.phys.Vec3 near = Vec3.ZERO, wide = Vec3.ZERO; private int nearT, wideT, nearW, wideW;
    private void watch() {
        Vec3 p = body.position(); int w = hands.work;
        boolean still = !working || life.still || foe != null || body.isUsingItem() || body.isSleeping() || !settled();
        if (still || p.distanceToSqr(near) > 9 || w - nearW > 1) { near = p; nearT = 0; nearW = w; } else nearT++;
        if (still || p.distanceToSqr(wide) > 100 || w - wideW > 25) { wide = p; wideT = 0; wideW = w; } else wideT++;
        if (nearT < 40 && wideT < 300) return;
        plugin.debug(this, "takildi: " + doing + " " + body.blockPosition().toShortString() + " " + nav.debug());
        nearT = wideT = 0; stuck = true; cut = true;
    }

    private void step() {
        for (int i = 0; i < 400; i++) {
            Supplier<Object> s = poll;
            if (finished || s == null) return;
            Object r = null; Throwable t = null;
            try { r = s.get(); } catch (Throwable x) { t = x; }
            if (r == null && t == null) return;
            result = r; error = t; poll = null;
            if (!wake(3000)) return;
        }
    }

    private boolean wake(long ms) {
        toBrain.release();
        try {
            if (toMain.tryAcquire(ms, TimeUnit.MILLISECONDS)) return true;
        } catch (InterruptedException ignored) { Thread.currentThread().interrupt(); }
        plugin.getLogger().warning(who.name + " beyni cevap vermiyor (" + doing + "), kapatiliyor: " + Arrays.toString(thread.getStackTrace()).replace(',', '\n'));
        finished = true; quit = true; thread.interrupt();
        return false;
    }

    /** Beyni kapatir (ana is parcaciginda). */
    void close() {
        if (!finished) { quit = true; poll = null; toBrain.release(); try { toMain.tryAcquire(1000, TimeUnit.MILLISECONDS); } catch (InterruptedException ignored) { } }
        mem.lastSeen = System.currentTimeMillis();
        mem.played += (System.currentTimeMillis() - joined) / 1000;
        mem.save();
    }

    private void hear() {
        String s;
        while ((s = body.link.lines.poll()) != null) try { life.saw(s); } catch (RuntimeException e) { plugin.getLogger().warning(who.name + " satir: " + e); }
    }

    // ======================= refleksler =======================
    LivingEntity foe; private int foeFor, blocked; private double foeDist; private final Map<Integer, Integer> ignore = new HashMap<>();
    private boolean fighting, eating, surfacing;
    private int strafe = 1, healFor;
    /** Bu oyuncu dusman mi (savas ya da kendini savunma). */
    final Map<UUID, Long> angry = new HashMap<>();

    double hp() { return body.getHealth() / body.getMaxHealth(); }

    /** Olumden onceki son saniyeler (ayrinti acikken yazilir): canavarlara karsi ne yaptigi boyle anlasilir. */
    private final ArrayDeque<String> trail = new ArrayDeque<>(); private String act = "";
    private void trace() {
        LivingEntity n = null; double nd = 99;
        for (Entity e : body.level().getEntities(body, body.getBoundingBox().inflate(16, 6, 16))) if (e instanceof LivingEntity l && l.isAlive() && (l instanceof Enemy || l == body.getLastHurtByMob()) && l.distanceTo(body) < nd) { n = l; nd = l.distanceTo(body); }
        trail.add(String.format(Locale.ROOT, "%.0f/%s%s", body.getHealth(), act, n == null ? "" : String.format(Locale.ROOT, "/%s%.1f%s%s%s%s", n.getType().toShortString(), nd, n instanceof Creeper c && c.getSwellDir() > 0 ? "!" : "", n == foe ? "" : "-hedefdegil", ignore.containsKey(n.getId()) ? "-yoksay" : "", body.hasLineOfSight(n) ? "" : "-gormuyor")));
        if (trail.size() > 24) trail.removeFirst();
    }
    String trail() { String s = doing + " " + body.blockPosition().toShortString() + " " + String.join(" ", trail); trail.clear(); return s; }

    private boolean reflex() {
        act = "is"; boolean r = reflex0();
        if (plugin.debugging() && body.tickCount % 5 == 0) trace();
        return r;
    }
    private boolean reflex0() {
        int now = body.tickCount;
        if (now % 4 == 0) scan();
        // yemek
        boolean near = foe != null && foe.distanceTo(body) < 7;
        boolean guard = body.isUsingItem() && body.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND;
        if (guard) { if (foe == null || !foe.isAlive()) body.stopUsingItem(); }
        else if (body.isUsingItem()) { act = "yemek"; if (near && !eating && (hp() > 0.5 || foe.distanceTo(body) < 4)) body.stopUsingItem(); else return true; }
        eating = false;
        int food = body.getFoodData().getFoodLevel();
        if (!near && !body.isInWater() && (food <= 14 || food < 20 && hp() < 0.65) && now % 10 == 0 && hands.eat()) { nav.hands.stop(); return true; }

        // bogulma: suda nefes azaldiysa yukari; kum/cakil altinda kaldiysa kendini kazip cikarir
        if (body.isUnderWater() && body.getAirSupply() < 110) surfacing = true;
        if (surfacing) {
            act = "su";
            if (!body.isUnderWater()) { if (body.getAirSupply() > 200) surfacing = false; if (surfacing && body.isInWater()) { body.jump = true; return true; } }
            else { body.jump = true; if (!air()) { BlockPos up = BlockPos.containing(body.getEyePosition()).above(); if ((nav.view.cell(up) & (Cells.PASS | Cells.WATER)) == 0) hands.dig(up); } return true; }
        }
        if (body.isInWall()) { act = "duvarda"; hands.dig(BlockPos.containing(body.getEyePosition())); return true; }

        if (foe == null) {
            fighting = false;
            // cani azken ise devam etmez, biraz toparlanir
            if (hp() < 0.45 && food > 17 && !body.isInWater() && !body.isOnFire() && body.getLastHurtByMobTimestamp() < now - 60 && healFor < 400) { act = "toparlan"; healFor++; nav.hands.stop(); return true; }
            if (hp() > 0.7) healFor = 0;
            return false;
        }
        if (!foe.isAlive() || foe.level() != body.level() || foe.distanceTo(body) > (foe instanceof Player ? 24 : 14)) {
            if (!foe.isAlive() && foe.getLastHurtByMob() == body) { mem.add(foe instanceof Player ? "oyuncu" : "yaratik", 1); if (foe instanceof Player p) { mem.event("oldurdu", p.getScoreboardName()); mem.bond(p.getScoreboardName(), -2); } }
            foe = null; fighting = false; return false;
        }
        act = "dovus"; return fight();
    }

    /** Gordugu butun canavarlar (en yakini foe). */
    private final List<LivingEntity> threats = new ArrayList<>();
    private void scan() {
        boolean duel = foe != null && foe.isAlive() && foe instanceof Player && foe.distanceTo(body) < 20;
        ignore.values().removeIf(t -> t < body.tickCount); threats.clear();
        LivingEntity hit = body.getLastHurtByMob(); boolean fresh = body.getLastHurtByMobTimestamp() > body.tickCount - 100;
        LivingEntity best = null; double bd = 1e9; int wide = foe instanceof Player ? 20 : 13; double care = hp() < 0.45 ? 13 : 8.5; // cani azken daha uzaktakinden de sakinir
        for (Entity e : body.level().getEntities(body, body.getBoundingBox().inflate(wide, 5, wide))) {
            if (!(e instanceof LivingEntity l) || !l.isAlive()) continue;
            double d = l.distanceTo(body); boolean bites = l == hit && fresh;
            boolean bad;
            if (l instanceof Player p) {
                if (p.isCreative() || p.isSpectator() || !life.enemy(p)) continue;
                bad = true;
            } else if (l.getType() == net.minecraft.world.entity.EntityTypes.ENDERMAN) bad = bites;
            else bad = l instanceof Enemy ? d < care || l == hit : bites && l instanceof net.minecraft.world.entity.Mob m && m.getTarget() == body; // kurt, ari gibi sonradan kizanlar
            if (bad && body.isInWater() && l instanceof net.minecraft.world.entity.monster.zombie.Drowned && d > 3) continue; // suda bogulanla ugrasmaz, yuzup gider
            if (!bad || !body.hasLineOfSight(l)) continue;
            boolean hiss = l instanceof Creeper c && c.getSwellDir() > 0;
            // ulasamadigini birakir; ama dibindekini, kendisini vurani ve fitili yanani asla
            if (ignore.containsKey(l.getId()) && !bites && !hiss && !(l instanceof Player) && !body.isWithinEntityInteractionRange(l.getBoundingBox(), 0)) continue;
            if (ignore.containsKey(l.getId()) && l instanceof Player && !bites && d > 5) continue; // vuran ya da dibindeki dusman yok sayilmaz
            if (!bites && !noticed(l, d)) continue;
            if (!bites && d > 7 && l instanceof net.minecraft.world.entity.monster.RangedAttackMob && body.getArmorValue() < 8) continue; // zirhsizken bulasmaz
            if (!(l instanceof Player)) threats.add(l);
            if (hiss) d -= 20; else if (l == foe) d -= 1; // fitili yanan once gelir; bosuna hedef degistirmez
            if (d < bd) { bd = d; best = l; }
        }
        if (duel) return;
        if (best != foe) { foe = best; foeFor = 0; blocked = 0; foeDist = 1e9; way.clear(); }
    }

    private final Map<Integer, Integer> seen = new HashMap<>();
    /** Insan tepkisi: arkasindakini ancak dibine gelince (ya da fitili yaninca) duyar, gordugune de hemen degil biraz sonra doner. */
    private boolean noticed(LivingEntity l, double d) {
        int now = body.tickCount; Integer t = seen.get(l.getId());
        if (t != null && now - t > 200) t = null;
        if (t == null) {
            Vec3 to = l.position().subtract(body.position()).normalize(); boolean behind = to.dot(Vec3.directionFromRotation(0, body.getYRot())) < -0.2;
            boolean hiss = l instanceof Creeper c && c.getSwellDir() > 0;
            if (behind && !hiss && d > 4.5) return false;
            if (seen.size() > 60) seen.values().removeIf(x -> now - x > 200);
            seen.put(l.getId(), t = now + (hiss ? 2 : (int) ((1 - who.skill) * 14) + body.getRandom().nextInt(7)));
        }
        return now >= t;
    }

    /** Kalkan: iskelet yayini gererken ve creeper patlarken kalkani kaldirip ona doner; ok gecince indirir. */
    private boolean shield(double d) {
        boolean has = body.getOffhandItem().is(net.minecraft.world.item.Items.SHIELD) && !body.getCooldowns().isOnCooldown(body.getOffhandItem());
        boolean draw = foe instanceof net.minecraft.world.entity.monster.RangedAttackMob && d > 2.2 && (foe.isUsingItem() && foe.getTicksUsingItem() > 7 || arrow());
        boolean boom = foe instanceof Creeper c && d < 7.5 && (c.getSwellDir() > 0 || c.isIgnited());
        boolean up = body.isUsingItem() && body.getUsedItemHand() == net.minecraft.world.InteractionHand.OFF_HAND;
        if (!has || !draw && !boom) { if (up) body.stopUsingItem(); return false; }
        body.look(foe.getEyePosition());
        if (!up) { nav.hands.stop(); body.gameMode.useItem(body, body.level(), body.getOffhandItem(), net.minecraft.world.InteractionHand.OFF_HAND); }
        double dx = body.getX() - foe.getX(), dz = body.getZ() - foe.getZ(), h = Math.max(0.01, Math.sqrt(dx * dx + dz * dz)); int k = boom ? 1 : -1;
        Vec3 a = flat(dx / h * k, dz / h * k); if (a != null) { body.goX = a.x; body.goZ = a.z; } // creeperdan geri, iskelete dogru
        if (boom && d > 7.5) { body.stopUsingItem(); return false; }
        return true;
    }
    /** Bana dogru gelen ok var mi. */
    private boolean arrow() {
        for (Entity e : body.level().getEntities(body, body.getBoundingBox().inflate(9), x -> x instanceof net.minecraft.world.entity.projectile.arrow.AbstractArrow))
            if (e.getDeltaMovement().lengthSqr() > 0.25 && e.getDeltaMovement().dot(body.position().subtract(e.position())) > 0) return true;
        return false;
    }

    private boolean fight() {
        double d = foe.distanceTo(body);
        boolean armed = Hands.swordRank(best()) >= 4;
        boolean pvp = foe instanceof Player;
        if (hp() < 0.45 && hands.apple()) { eating = true; fighting = false; return true; }
        if (!pvp && shield(d)) { act = "kalkan"; return true; }
        if (!fighting) { fighting = true; nav.hands.stop(); hands.weapon(); strafe = ThreadLocalRandom.current().nextBoolean() ? 1 : -1; }
        foeFor++;
        boolean reach = body.isWithinEntityInteractionRange(foe.getBoundingBox(), 0) && body.hasLineOfSight(foe);
        if (foeFor > 20 * (pvp ? 90 : 25) && (pvp || !reach)) { ignore.put(foe.getId(), body.tickCount + 200); foe = null; return false; }
        if (flees(d, armed, pvp)) { act = "kac"; if (run(pvp, d)) return true; }
        double dx = foe.getX() - body.getX(), dz = foe.getZ() - body.getZ(), h = Math.max(0.01, Math.sqrt(dx * dx + dz * dz)), dy = foe.getY() - body.getY();
        body.look(new Vec3(foe.getX(), foe.getY() + foe.getBbHeight() * 0.75, foe.getZ()));
        // vur, geri cekil: vurus dolana kadar canavarin kolunun uzagina cikar; creepera fitili yakacagi kadar sokulmaz
        boolean creeper = foe instanceof Creeper, back = creeper || !pvp && !(foe instanceof net.minecraft.world.entity.monster.RangedAttackMob) && (threats.size() > 1 || hp() < 0.7 || who.skill > 0.5);
        double keep = creeper ? hands.charged() ? 2.9 : 4.2 : back && !hands.charged() ? 2.9 : 2.3;
        if (d > keep + (back ? 0.3 : 0)) {
            Vec3 a = way.isEmpty() ? flat(dx / h, dz / h) : null;
            if (a == null && d > 3 || !way.isEmpty()) {
                if (!walk(false)) { if (++blocked > 25) { ignore.put(foe.getId(), body.tickCount + 200); foe = null; fighting = false; return false; } }
            } else if (a != null) { body.goX = a.x; body.goZ = a.z; body.sprint = d > 3.5; climb(); }
            if (d < foeDist - 0.2) { foeDist = d; blocked = 0; } else if (++blocked > 120 && !reach) { ignore.put(foe.getId(), body.tickCount + 200); foe = null; fighting = false; return false; }
        } else if (back && !hands.charged()) { Vec3 a = flat(-dx / h, -dz / h); if (a == null) a = flat(-dz / h * strafe, dx / h * strafe); if (a != null) { body.goX = a.x; body.goZ = a.z; climb(); } }
        else if (d < 1.6) { body.goX = -dx / h * 0.6; body.goZ = -dz / h * 0.6; }
        else if (pvp || body.tickCount % 40 < 20) { if (body.tickCount % 23 == 0) strafe = -strafe; Vec3 a = flat(-dz / h * strafe, dx / h * strafe); if (a != null) { body.goX = a.x * 0.8; body.goZ = a.z * 0.8; } }
        if (body.isInWater()) body.tread();
        if (reach && hands.charged() && body.facing(30)) {
            if (pvp && body.onGround() && who.skill > 0.6 && body.getRandom().nextInt(4) == 0) body.jump = true; // kritik denemesi
            if (body.getRandom().nextDouble() < (1 - who.skill) * 0.22) hands.miss(); else hands.hit(foe);
        }
        return Math.abs(dy) < 6;
    }

    private boolean flees(double d, boolean armed, boolean pvp) {
        if (pvp) return hp() < 0.28 && !who.brave;
        if (foe instanceof Creeper c && (c.getSwellDir() > 0 && d < 7.5 || c.getSwelling(1) > 0.35f && d < 5)) return true; // yedi blok acilmadan fitil sonmez
        if (foe instanceof net.minecraft.world.entity.animal.golem.IronGolem) return true;
        boolean low = hp() < (threats.size() > 2 ? 0.5 : 0.35) || !armed && hp() < 0.55 && !who.brave;
        if (!low) return false;
        // orumcekten kacilmaz, yakindaki iskelete sirt donulmez: dovusmek daha guvenli
        return !(foe instanceof net.minecraft.world.entity.monster.spider.Spider && d < 6) && !(foe instanceof net.minecraft.world.entity.monster.RangedAttackMob && d < 4.5);
    }

    /** Kacis: cevredeki yururluk haritasindan tehlikelerden en uzaga giden yolu izler. Yol yoksa false: koseye sikisan dovusur. */
    private boolean run(boolean pvp, double d) {
        if (!walk(true)) return false;
        body.sprint = true;
        if (!pvp && d < 2.4 && !(foe instanceof Creeper c && c.getSwellDir() > 0) && hands.charged()) { // ensesindekine bir tane vurur, sonra kosar
            body.look(foe.getEyePosition());
            if (body.facing(40) && body.isWithinEntityInteractionRange(foe.getBoundingBox(), 0)) hands.hit(foe);
        }
        if (d > 8 && hp() < 0.7 && body.getFoodData().getFoodLevel() < 20) hands.eat();
        return true;
    }

    // ---- yakin cevre yolu: kucuk genislik aramasi (en cok 9 blok), birkac tikte bir yenilenir
    private final List<BlockPos> way = new ArrayList<>(); private int wayAt; private boolean wayOut;
    private record Hop(int x, int y, int z, Hop from, int n) { }

    /** Haritadan bir adim atar. out: uzaklas, degilse foe'nin yanina git. */
    private boolean walk(boolean out) {
        if (way.isEmpty() || wayOut != out || body.tickCount - wayAt > (out ? 8 : 15)) { way.clear(); wayOut = out; wayAt = body.tickCount; plot(out); }
        while (!way.isEmpty()) { BlockPos p = way.get(0); if (Math.hypot(p.getX() + 0.5 - body.getX(), p.getZ() + 0.5 - body.getZ()) < 0.45 && Math.abs(p.getY() - body.getY()) < 1.1) way.remove(0); else break; }
        if (way.isEmpty()) return false;
        BlockPos p = way.get(0); double x = p.getX() + 0.5, z = p.getZ() + 0.5;
        body.toward(x, z, 1); body.sprint = true;
        BlockPos f = way.get(Math.min(2, way.size() - 1)); if (out) body.look(new Vec3(f.getX() + 0.5, f.getY() + 1.4, f.getZ() + 0.5));
        if (body.onGround() && (p.getY() > body.getY() + 0.55 || body.horizontalCollision) || body.isInWater()) body.jump = true;
        return true;
    }

    private void plot(boolean out) {
        BlockPos s = body.blockPosition(); if (body.getY() - s.getY() > 0.8) s = s.above();
        List<LivingEntity> bad = new ArrayList<>(threats); if (!bad.contains(foe)) bad.add(foe);
        boolean boom = foe instanceof Creeper c && c.getSwellDir() > 0; if (boom) { bad.clear(); bad.add(foe); }
        double here = gap(s.getX(), s.getY(), s.getZ(), bad);
        ArrayDeque<Hop> q = new ArrayDeque<>(); Set<Long> was = new HashSet<>(); List<Hop> all = new ArrayList<>();
        q.add(new Hop(s.getX(), s.getY(), s.getZ(), null, 0)); was.add(s.asLong());
        while (!q.isEmpty() && all.size() < 420) {
            Hop a = q.poll(); all.add(a); if (a.n >= 11) continue;
            for (int k = 0; k < 8; k++) {
                int ux = DX[k], uz = DZ[k], x = a.x + ux, z = a.z + uz;
                if (k > 3 && !(open(a.x + ux, a.y, a.z) && open(a.x, a.y, a.z + uz))) continue;
                for (int y = a.y + 1; y >= a.y - 3; y--) {
                    if (y > a.y && (!open(a.x, a.y + 1, a.z) || k > 3)) continue;
                    if (y <= a.y && !open(x, y, z)) break;
                    if (!open(x, y, z) || !floor(x, y, z)) continue;
                    if (out && gap(x, y, z, bad) < Math.min(1.6, here - 0.3)) break; // canavarin icinden gecmez
                    if (was.add(BlockPos.asLong(x, y, z))) q.add(new Hop(x, y, z, a, a.n + 1));
                    break;
                }
            }
        }
        Hop best = null; double top = out ? here + 1.5 : 1e9;
        for (Hop a : all) {
            if (a.from == null) continue;
            if (out) { double v = Math.min(gap(a.x, a.y, a.z, bad), boom ? 9 : 16) - a.n * 0.15 - ((nav.view.cell(a.x, a.y, a.z) & Cells.WATER) != 0 ? 2 : 0); if (v > top) { top = v; best = a; } }
            else { double v = Math.hypot(a.x + 0.5 - foe.getX(), a.z + 0.5 - foe.getZ()) + Math.abs(a.y - foe.getY()); if (v < 2.6 && a.n < top) { top = a.n; best = a; } }
        }
        for (Hop a = best; a != null && a.from != null; a = a.from) way.add(0, new BlockPos(a.x, a.y, a.z));
    }
    private static final int[] DX = {1, -1, 0, 0, 1, 1, -1, -1}, DZ = {0, 0, 1, -1, 1, -1, 1, -1};
    private static double gap(int x, int y, int z, List<LivingEntity> bad) { double m = 99; for (LivingEntity l : bad) m = Math.min(m, Math.sqrt(l.distanceToSqr(x + 0.5, y, z + 0.5))); return m; }
    private boolean open(int x, int y, int z) { return (nav.view.cell(x, y, z) & (Cells.PASS | Cells.WATER | Cells.HALF)) != 0 && (nav.view.cell(x, y + 1, z) & (Cells.PASS | Cells.WATER)) != 0; }
    private boolean floor(int x, int y, int z) { return (nav.view.cell(x, y - 1, z) & (Cells.FLOOR | Cells.HALF)) != 0 || (nav.view.cell(x, y, z) & (Cells.HALF | Cells.WATER)) != 0; }

    /** Su altinda en yakin havaya giden yol (magara, buz alti). Yoksa false: yukariyi kazar. */
    private boolean air() {
        BlockPos e = BlockPos.containing(body.getEyePosition());
        if (airWay.isEmpty() || body.tickCount - airAt > 30) {
            airWay.clear(); airAt = body.tickCount; ArrayDeque<Hop> q = new ArrayDeque<>(); Set<Long> was = new HashSet<>(); q.add(new Hop(e.getX(), e.getY(), e.getZ(), null, 0)); was.add(e.asLong()); int n = 0;
            while (!q.isEmpty() && n++ < 1500) {
                Hop a = q.poll(); int c = nav.view.cell(a.x, a.y, a.z);
                if ((c & Cells.PASS) != 0) { for (Hop b = a; b != null && b.from != null; b = b.from) airWay.add(0, new BlockPos(b.x, b.y, b.z)); break; }
                for (int[] v : SIX) { int x = a.x + v[0], y = a.y + v[1], z = a.z + v[2]; if ((nav.view.cell(x, y, z) & (Cells.PASS | Cells.WATER)) != 0 && was.add(BlockPos.asLong(x, y, z))) q.add(new Hop(x, y, z, a, a.n + 1)); }
            }
        }
        while (!airWay.isEmpty() && Vec3.atCenterOf(airWay.get(0)).distanceTo(body.getEyePosition()) < 0.8) airWay.remove(0);
        if (airWay.isEmpty()) return false;
        BlockPos p = airWay.get(0); double x = p.getX() + 0.5, z = p.getZ() + 0.5;
        if (Math.hypot(x - body.getX(), z - body.getZ()) > 0.15) body.toward(x, z, 1);
        body.jump = p.getY() + 0.5 > body.getEyeY() - 0.2; if (p.getY() + 0.5 < body.getEyeY() - 0.6) body.dive = true;
        return true;
    }
    private final List<BlockPos> airWay = new ArrayList<>(); private int airAt;
    private static final int[][] SIX = {{0, 1, 0}, {1, 0, 0}, {-1, 0, 0}, {0, 0, 1}, {0, 0, -1}, {0, -1, 0}};

    private void climb() { if (body.onGround() && body.horizontalCollision) body.jump = true; }

    /** Bu yonde bir adim guvenli mi (ucurum, lav, duvar degil). */
    private Vec3 flat(double ux, double uz) {
        for (double k = 0.7; k < 1.7; k += 0.8) {
            int x = net.minecraft.util.Mth.floor(body.getX() + ux * k), z = net.minecraft.util.Mth.floor(body.getZ() + uz * k), y = net.minecraft.util.Mth.floor(body.getY() + 0.1);
            boolean ok = false;
            for (int dy = 1; dy >= -3; dy--) {
                int f = nav.view.cell(x, y + dy, z), g = nav.view.cell(x, y + dy - 1, z), head = nav.view.cell(x, y + dy + 1, z);
                if ((f & (Cells.LAVA | Cells.BAD)) != 0) return null;
                if ((f & (Cells.PASS | Cells.WATER | Cells.HALF)) != 0 && (head & (Cells.PASS | Cells.WATER)) != 0 && ((g & Cells.FLOOR) != 0 || (f & (Cells.WATER | Cells.HALF)) != 0)) { ok = true; break; }
            }
            if (!ok) return null;
        }
        return new Vec3(ux, 0, uz);
    }

    private org.bukkit.Material best() {
        org.bukkit.Material m = org.bukkit.Material.AIR;
        for (int i = 0; i < 36; i++) { var it = hands.inv().getItem(i); if (it != null && Hands.swordRank(it.getType()) > Hands.swordRank(m)) m = it.getType(); }
        return m;
    }

    ServerLevel level() { return body.level(); }
    BlockPos at() { return body.blockPosition(); }
    String name() { return who.name; }
    org.bukkit.entity.Player player() { return body.getBukkitEntity(); }
}
